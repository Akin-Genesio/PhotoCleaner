// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

/** Two sharpness scores closer than this (as a fraction of the highest) count as a tie. */
private const val TIE = 0.05

/**
 * How sharp a picture is: the variance of its Laplacian (each pixel against its four neighbours). A
 * focused photo has strong edges and a high value; a blurred one is smooth and low. [luma] holds the
 * brightness of each pixel, row by row. The border is ignored.
 */
fun laplacianVariance(luma: IntArray, width: Int, height: Int): Double {
    if (width < 3 || height < 3) return 0.0
    var sum = 0.0
    var sumOfSquares = 0.0
    var count = 0
    for (y in 1 until height - 1) {
        for (x in 1 until width - 1) {
            val i = y * width + x
            val laplacian = 4 * luma[i] - luma[i - 1] - luma[i + 1] - luma[i - width] - luma[i + width]
            sum += laplacian
            sumOfSquares += laplacian.toDouble() * laplacian
            count++
        }
    }
    val mean = sum / count
    return sumOfSquares / count - mean * mean
}

/**
 * The photo of a burst to keep. The sharpest wins; photos whose sharpness is within 5% of it are tied,
 * and among those the one with more pixels wins, then the bigger file, then the one in an app's own media
 * folder (`Android/media/...`, which is the copy that app reads, so deleting the other cannot break it), then
 * the newer one. A photo with no score never beats one with a score. With no scores at all, size decides.
 */
fun bestOf(items: List<MediaItem>, scores: Map<Long, Double>): MediaItem {
    require(items.isNotEmpty()) { "a burst has photos" }
    val scored = items.filter { it.id in scores }
    val pool = if (scored.isEmpty()) {
        items
    } else {
        val top = scored.maxOf { scores.getValue(it.id) }
        scored.filter { scores.getValue(it.id) >= top * (1 - TIE) }
    }
    return pool.maxWith(compareBy<MediaItem>({ it.pixels }, { it.sizeBytes }, { it.isInAppMediaFolder() }, { it.dateTakenMillis }, { it.id }))
}

/**
 * The best photo of [group] for this kind of similar photos, or null while it cannot be told yet.
 * Camera bursts go by sharpness, so the best is known only once every photo has been looked at ([looked];
 * a photo that cannot be read has no score but counts as looked at). General groups are copies and lookalikes of
 * one picture, where sharpness misleads (the noise of recompression makes a worse copy look sharper), so only
 * resolution and size decide, and the best is known at once.
 */
fun SimilarKind.bestOf(group: SimilarGroup, scores: Map<Long, Double>, looked: Set<Long>): MediaItem? = when (this) {
    SimilarKind.Camera -> if (group.items.all { it.id in looked }) bestOf(group.items, scores) else null
    SimilarKind.General -> bestOf(group.items, emptyMap())
}

/**
 * The photos "Selecionar" ticks for a burst: every photo but the best one, leaving out what the user
 * already kept (a ✓ is a decision made earlier, never undone by a bulk tick).
 */
fun markableInGroup(group: SimilarGroup, best: MediaItem, decisions: Map<Long, Decision>): Set<Long> =
    group.items.filter { it.id != best.id && decisions[it.id] == null }.mapTo(HashSet()) { it.id }

private fun MediaItem.isInAppMediaFolder() = relativePath.orEmpty().startsWith("Android/media/", ignoreCase = true)
