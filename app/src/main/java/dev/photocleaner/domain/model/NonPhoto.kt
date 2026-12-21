// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** What kind of picture that is not a photograph a [nonPhotoScore] points to. */
enum class NonPhotoKind { SCREENSHOT, TEXT, GRAPHIC }

/** What the file's own metadata says about it, before any pixel is looked at. */
enum class MetadataHint { SCREENSHOT, GRAPHIC_FORMAT, CAMERA, NONE }

/**
 * Numbers that tell a photograph from a drawn picture (meme, sticker, screenshot, flyer), measured on a small
 * thumbnail. A photo has sensor noise and soft gradients; a drawn picture has flat areas, few colors and hard edges.
 */
data class NonPhotoSignals(
    /** Share of neighbouring pixel pairs with (almost) the same color: flat areas. */
    val flatFraction: Double,
    /** How many colors (4 bits per channel) cover at least 0.5% of the image each. */
    val distinctColors: Int,
    /** Share of the image taken by its most common color. */
    val dominantShare: Double,
    /** Among the pairs that do differ, the share that differ a lot: hard edges, as in text and drawings. */
    val edgeHardness: Double,
    /** Average saturation, 0..1. */
    val saturation: Double,
    /** Share of rows that are a single color from side to side: bars, margins, backgrounds. */
    val uniformRows: Double,
) {
    companion object {
        /** What an image too small to measure reads as: nothing drawn about it. */
        val EMPTY = NonPhotoSignals(0.0, 99, 0.0, 0.0, 0.0, 0.0)
    }
}

private const val FLAT_TOLERANCE = 3
private const val EDGE_MIN = 9
private const val EDGE_HARD = 64
private const val ROW_RANGE = 6
private const val COLOR_BINS = 4096
private const val COLOR_SHARE_PERMILLE = 5

private fun channelDistance(a: Int, b: Int): Int = max(
    abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)),
    max(abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)), abs((a and 0xFF) - (b and 0xFF))),
)

/** Measures [pixels] (ARGB, row by row, [width] x [height]). */
fun nonPhotoSignals(pixels: IntArray, width: Int, height: Int): NonPhotoSignals {
    if (width < 2 || height < 2 || pixels.size < width * height) return NonPhotoSignals.EMPTY
    var pairs = 0
    var flat = 0
    var edges = 0
    var hard = 0
    val histogram = IntArray(COLOR_BINS)
    var saturationSum = 0.0
    var uniformRows = 0

    fun pair(a: Int, b: Int) {
        val d = channelDistance(a, b)
        pairs++
        if (d <= FLAT_TOLERANCE) flat++
        if (d >= EDGE_MIN) {
            edges++
            if (d >= EDGE_HARD) hard++
        }
    }

    for (y in 0 until height) {
        var rowMin = 255
        var rowMax = 0
        for (x in 0 until width) {
            val i = y * width + x
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            histogram[((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)]++
            val top = max(r, max(g, b))
            val bottom = min(r, min(g, b))
            if (top > 0) saturationSum += (top - bottom).toDouble() / top
            val luma = (r * 299 + g * 587 + b * 114) / 1000
            rowMin = min(rowMin, luma)
            rowMax = max(rowMax, luma)
            if (x + 1 < width) pair(p, pixels[i + 1])
            if (y + 1 < height) pair(p, pixels[i + width])
        }
        if (rowMax - rowMin <= ROW_RANGE) uniformRows++
    }

    val total = width * height
    return NonPhotoSignals(
        flatFraction = flat.toDouble() / pairs,
        distinctColors = histogram.count { it * 1000 >= total * COLOR_SHARE_PERMILLE },
        dominantShare = histogram.max().toDouble() / total,
        edgeHardness = if (edges == 0) 0.0 else hard.toDouble() / edges,
        saturation = saturationSum / total,
        uniformRows = uniformRows.toDouble() / height,
    )
}

/** What the folder, name and format of [item] say; [hasCameraExif] is true when the file names a camera maker. */
fun metadataHint(item: MediaItem, hasCameraExif: Boolean): MetadataHint {
    val path = item.relativePath.orEmpty().lowercase()
    val name = item.displayName.orEmpty().lowercase()
    val mime = item.mimeType.orEmpty().lowercase()
    return when {
        "screenshot" in path || name.startsWith("screenshot") || name.startsWith("captura") -> MetadataHint.SCREENSHOT
        hasCameraExif -> MetadataHint.CAMERA
        mime in setOf("image/png", "image/webp", "image/gif") -> MetadataHint.GRAPHIC_FORMAT
        else -> MetadataHint.NONE
    }
}

/** 0 at or below [low], 1 at or above [high], a straight line between. */
private fun ramp(value: Double, low: Double, high: Double): Double = ((value - low) / (high - low)).coerceIn(0.0, 1.0)

/** Where a score becomes "not a photo": set high on purpose, so a real photo is rarely shown (99% precision on the first labeled sample). */
private const val NON_PHOTO_AT = 0.4
private const val TEXT_KIND_AT = 0.06

/**
 * How much [signals] look like a picture that is not a photograph, 0 (a photo) to 1 (drawn). [textFraction] is the
 * share of the image covered by text, 0 when unknown. Text and hard edges weigh most: flat areas and few colors alone also
 * describe sky, studio backgrounds and blurred portraits. Weights tuned on 428 labeled images from one phone (round 1).
 */
fun nonPhotoScore(signals: NonPhotoSignals, textFraction: Double, hint: MetadataHint): Double {
    val pixels = 0.25 * ramp(signals.flatFraction, 0.25, 0.75) +
        0.10 * (1.0 - ramp(signals.distinctColors.toDouble(), 10.0, 60.0)) +
        0.30 * ramp(signals.edgeHardness, 0.10, 0.40) +
        0.35 * ramp(textFraction, 0.02, 0.15)
    return when (hint) {
        MetadataHint.SCREENSHOT -> max(pixels, 0.95)
        MetadataHint.GRAPHIC_FORMAT -> pixels + 0.15
        MetadataHint.CAMERA -> pixels * 0.5
        MetadataHint.NONE -> pixels
    }.coerceIn(0.0, 1.0)
}

/** The kind of picture a score of [score] points to, or null when it reads as a photograph. */
fun nonPhotoKind(score: Double, textFraction: Double, hint: MetadataHint): NonPhotoKind? = when {
    hint == MetadataHint.SCREENSHOT -> NonPhotoKind.SCREENSHOT
    score < NON_PHOTO_AT -> null
    textFraction >= TEXT_KIND_AT -> NonPhotoKind.TEXT
    else -> NonPhotoKind.GRAPHIC
}

/** What was learned about one picture: how much it looks drawn, and the kind when it passes as "not a photo". */
data class NonPhotoResult(val score: Double, val kind: NonPhotoKind?)

/**
 * Whether reading the text of the picture can change the verdict. It cannot for a screenshot (the folder decides) or for
 * a file with a camera maker (a photo), nor when even a page full of text would leave the score below the line. Skipping
 * the text there is most of the saving: reading text is the slow part.
 */
fun textCanMatter(signals: NonPhotoSignals, hint: MetadataHint): Boolean =
    hint != MetadataHint.SCREENSHOT && hint != MetadataHint.CAMERA && nonPhotoScore(signals, 1.0, hint) >= NON_PHOTO_AT

/** The verdict for a picture: its score and kind. */
fun nonPhotoResult(signals: NonPhotoSignals, textFraction: Double, hint: MetadataHint): NonPhotoResult {
    val score = nonPhotoScore(signals, textFraction, hint)
    return NonPhotoResult(score, nonPhotoKind(score, textFraction, hint))
}

/** The pictures worth looking at: images nobody decided about yet (kept ones, trashed ones and deleted ones are settled). */
fun nonPhotoCandidates(items: List<MediaItem>, decisions: Map<Long, Decision>): List<MediaItem> =
    items.filter { it.type == MediaType.IMAGE && it.id !in decisions }

/**
 * The pictures still to analyse, in the order to do it: lowest id first. A media id only grows, so what was added to the
 * phone after the last visit has a higher id and comes last, and an interrupted analysis resumes right where it stopped.
 */
fun pendingInOrder(candidates: List<MediaItem>, known: Map<Long, NonPhotoResult>): List<MediaItem> =
    candidates.filter { it.id !in known }.sortedBy { it.id }

/** Everything measured about one picture before the verdict: pixel signals, what the file's metadata says, and the text. */
data class NonPhotoMeasure(
    val signals: NonPhotoSignals,
    val hint: MetadataHint,
    /** Share of the picture covered by text; 0 when the text was not read. */
    val textFraction: Double,
    val textChars: Int = 0,
)

/** How the judging of one picture ended. */
sealed interface Judgement {
    data class Done(val result: NonPhotoResult) : Judgement

    /** The picture cannot be decoded: it counts as a photo, and is not tried again. */
    data object Unreadable : Judgement

    /** It could not be judged right now (the text recognition is not available): nothing is remembered, so it is tried again. */
    data object Postponed : Judgement
}

/** The outcome of analysing a block: the verdicts known for it, and how many pictures were left for later. */
data class NonPhotoBatch(val results: Map<Long, NonPhotoResult>, val postponed: Int)
