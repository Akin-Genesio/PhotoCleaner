package dev.photocleaner.domain.repository

import dev.photocleaner.domain.model.MediaItem

/** How sharp photos are, remembered between runs because working it out means decoding each picture. */
interface SharpnessRepository {
    /** The score of each of [items]; a photo that cannot be read has none and is simply absent. */
    suspend fun scoresOf(items: List<MediaItem>): Map<Long, Double>
}
