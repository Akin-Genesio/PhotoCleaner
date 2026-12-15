package dev.photocleaner.domain.repository

import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.NonPhotoResult

/** Which pictures are not photographs. Reading them takes minutes, so what is learned is remembered between runs. */
interface NonPhotoRepository {
    /** The remembered verdicts among [items], without reading anything: what is absent has not been analysed. */
    suspend fun cachedOf(items: List<MediaItem>): Map<Long, NonPhotoResult>

    /**
     * The verdict of each of [items], reading the ones not remembered yet. A picture that cannot be read counts as a
     * photo (and is remembered). One whose text could not be read right now is left out of the answer, so it is tried again.
     */
    suspend fun analyze(items: List<MediaItem>): Map<Long, NonPhotoResult>
}
