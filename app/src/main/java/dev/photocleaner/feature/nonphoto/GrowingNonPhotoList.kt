// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.nonphoto

import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.NonPhotoBatch
import dev.photocleaner.domain.model.NonPhotoResult
import dev.photocleaner.domain.model.pendingInOrder

/** What the screen shows at one moment: the phase, the list, how far the analysis has got and whether some pictures were left for later. */
internal class NonPhotoSource(
    val phase: NonPhotoPhase,
    val entries: List<NonPhotoEntry> = emptyList(),
    val progress: AnalysisProgress? = null,
    val incomplete: Boolean = false,
)

/**
 * The list of not-photos while the analysis is still going on. What was saved by earlier visits comes first, most
 * "drawn" first; what is found now joins at the end, so the grid does not shift. Nothing is listed until [firstResultsAt]
 * pictures have been analysed; the list then appears sorted once, as the best of what is known so far.
 */
internal class GrowingNonPhotoList(candidates: List<MediaItem>, known: Map<Long, NonPhotoResult>, firstResultsAt: Int) {

    /** The pictures still to analyse, in the order to do it. */
    val queue: List<MediaItem> = pendingInOrder(candidates, known)

    private val total = candidates.size
    private val target = minOf(firstResultsAt, total)
    private var done = known.size
    private var postponed = 0
    private var listed = false
    private val shown = candidates.mapNotNull { item -> known[item.id]?.let { entryOf(item, it) } }
        .sortedByDescending { it.score }
        .toMutableList()

    /** Takes in the verdicts found for [block]. */
    fun add(block: List<MediaItem>, batch: NonPhotoBatch) {
        done += batch.results.size
        postponed += batch.postponed
        shown += block.mapNotNull { item -> batch.results[item.id]?.let { entryOf(item, it) } }.sortedByDescending { it.score }
    }

    /** What to show now. [finished] is true once nothing is left in the [queue]. */
    fun snapshot(finished: Boolean): NonPhotoSource {
        val count = done + postponed
        if (!listed && count < target) return NonPhotoSource(NonPhotoPhase.Analyzing(count, target))
        if (!listed) shown.sortByDescending { it.score }
        listed = true
        return NonPhotoSource(
            NonPhotoPhase.Ready,
            shown.toList(),
            progress = if (finished) null else AnalysisProgress(count, total),
            incomplete = postponed > 0,
        )
    }

    private fun entryOf(item: MediaItem, result: NonPhotoResult): NonPhotoEntry? =
        result.kind?.let { NonPhotoEntry(item, result.score, it) }
}
