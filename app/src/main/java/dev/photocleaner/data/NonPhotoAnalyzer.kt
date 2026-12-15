package dev.photocleaner.data

import android.content.ContentResolver
import android.media.ExifInterface
import android.util.Size
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.MediaType
import dev.photocleaner.domain.model.MetadataHint
import dev.photocleaner.domain.model.NonPhotoResult
import dev.photocleaner.domain.model.metadataHint
import dev.photocleaner.domain.model.nonPhotoResult
import dev.photocleaner.domain.model.nonPhotoSignals
import dev.photocleaner.domain.model.textCanMatter
import dev.photocleaner.platform.mediaUri
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Judges one picture from the gallery's small thumbnail of it: pixel measures on a 256 px one, and, only when the text
 * can change the verdict, the share of the picture covered by text, read on a 640 px one by the text recognition of
 * Google Play Services (on the phone, offline).
 */
class NonPhotoAnalyzer(private val resolver: ContentResolver) {

    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    /** The verdict on [item]; null when it cannot be decoded. Throws when the text could not be read (see [NonPhotoRepositoryImpl]). */
    suspend fun analyze(item: MediaItem): NonPhotoResult? {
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
        val text = if (textCanMatter(signals, hint)) textFraction(item) else 0.0
        return nonPhotoResult(signals, text, hint)
    }

    private fun hasCameraMaker(uri: android.net.Uri): Boolean = try {
        resolver.openInputStream(uri)?.use { ExifInterface(it).getAttribute(ExifInterface.TAG_MAKE) != null } ?: false
    } catch (e: Exception) {
        false
    }

    private suspend fun textFraction(item: MediaItem): Double {
        val bitmap = try {
            resolver.loadThumbnail(mediaUri(MediaType.IMAGE, item.id), Size(TEXT_PX, TEXT_PX), null)
        } catch (e: Exception) {
            return 0.0
        }
        try {
            val text = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
            val area = text.textBlocks.sumOf { block -> block.boundingBox?.let { it.width().toLong() * it.height() } ?: 0L }
            return (area.toDouble() / (bitmap.width.toLong() * bitmap.height)).coerceIn(0.0, 1.0)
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
