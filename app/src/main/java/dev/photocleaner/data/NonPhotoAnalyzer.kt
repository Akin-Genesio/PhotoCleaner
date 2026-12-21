// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import android.content.ContentResolver
import android.media.ExifInterface
import android.net.Uri
import android.util.Size
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dev.photocleaner.domain.model.Judgement
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.MediaType
import dev.photocleaner.domain.model.MetadataHint
import dev.photocleaner.domain.model.NonPhotoMeasure
import dev.photocleaner.domain.model.metadataHint
import dev.photocleaner.domain.model.nonPhotoResult
import dev.photocleaner.domain.model.nonPhotoSignals
import dev.photocleaner.domain.model.textCanMatter
import dev.photocleaner.platform.mediaUri
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Judges one picture from the gallery's small thumbnail of it: pixel measures on a 256 px one, and, only when the text
 * can change the verdict, the share of the picture covered by text, read on a 640 px one by the text recognition of
 * Google Play Services (on the phone, offline).
 */
class NonPhotoAnalyzer(private val resolver: ContentResolver) {

    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    /** The verdict on [item]; a failure of the text recognition postpones it instead of throwing. */
    suspend fun analyze(item: MediaItem): Judgement = try {
        measure(item, alwaysReadText = false)
            ?.let { Judgement.Done(nonPhotoResult(it.signals, it.textFraction, it.hint)) }
            ?: Judgement.Unreadable
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Judgement.Postponed
    }

    /**
     * What was measured on [item], or null when it cannot be decoded. The text is read only where it can change the
     * verdict, unless [alwaysReadText] (the debug lab collects it everywhere to tune the weights). Throws when the text
     * recognition fails.
     */
    suspend fun measure(item: MediaItem, alwaysReadText: Boolean): NonPhotoMeasure? {
        val uri = mediaUri(MediaType.IMAGE, item.id)
        val signals = try {
            val bitmap = resolver.loadThumbnail(uri, Size(SIGNAL_PX, SIGNAL_PX), null)
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            val measured = nonPhotoSignals(pixels, bitmap.width, bitmap.height)
            bitmap.recycle()
            measured
        } catch (e: Exception) {
            return null // a picture that cannot be read has no verdict
        }
        val named = metadataHint(item, hasCameraExif = false)
        val hint = if (named == MetadataHint.SCREENSHOT) named else metadataHint(item, hasCameraMaker(uri))
        if (!alwaysReadText && !textCanMatter(signals, hint)) return NonPhotoMeasure(signals, hint, textFraction = 0.0)
        val text = readText(uri)
        return NonPhotoMeasure(signals, hint, text.fraction, text.chars)
    }

    private fun hasCameraMaker(uri: Uri): Boolean = try {
        resolver.openInputStream(uri)?.use { ExifInterface(it).getAttribute(ExifInterface.TAG_MAKE) != null } ?: false
    } catch (e: Exception) {
        false
    }

    private class Text(val fraction: Double, val chars: Int)

    private suspend fun readText(uri: Uri): Text {
        val bitmap = try {
            resolver.loadThumbnail(uri, Size(TEXT_PX, TEXT_PX), null)
        } catch (e: Exception) {
            return Text(0.0, 0)
        }
        try {
            val text = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
            val area = text.textBlocks.sumOf { block -> block.boundingBox?.let { it.width().toLong() * it.height() } ?: 0L }
            return Text((area.toDouble() / (bitmap.width.toLong() * bitmap.height)).coerceIn(0.0, 1.0), text.text.length)
        } finally {
            bitmap.recycle()
        }
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { continuation.resume(it) }.addOnFailureListener { continuation.resumeWithException(it) }
}

private const val SIGNAL_PX = 256
private const val TEXT_PX = 640
