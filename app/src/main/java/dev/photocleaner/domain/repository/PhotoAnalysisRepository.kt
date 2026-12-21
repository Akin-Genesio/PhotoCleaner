// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.repository

import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.PerceptualHash

/**
 * What is learned by decoding photos: how sharp each is and what it looks like. Both come from one decode
 * and are remembered between runs, because decoding thousands of pictures takes minutes.
 */
interface PhotoAnalysisRepository {
    /** The sharpness of each of [items]; a photo that cannot be read has none and is simply absent. */
    suspend fun scoresOf(items: List<MediaItem>): Map<Long, Double>

    /**
     * The hash of each of [items], working out the ones not remembered yet. A photo that cannot be read gets
     * [PerceptualHash.ZERO] (remembered too, so it is not tried again).
     */
    suspend fun hashesOf(items: List<MediaItem>): Map<Long, PerceptualHash>

    /** The remembered hashes among [items], without decoding anything: what is absent has not been analysed. */
    suspend fun cachedHashesOf(items: List<MediaItem>): Map<Long, PerceptualHash>
}
