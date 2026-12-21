// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.repository

import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.NonPhotoBatch
import dev.photocleaner.domain.model.NonPhotoResult

/** Which pictures are not photographs. Reading them takes minutes, so what is learned is remembered between runs. */
interface NonPhotoRepository {
    /** The remembered verdicts among [items], without reading anything: what is absent has not been analysed. */
    suspend fun cachedOf(items: List<MediaItem>): Map<Long, NonPhotoResult>

    /**
     * The verdict of each of [items], reading the ones not remembered yet. A picture that cannot be read counts as a
     * photo (and is remembered). One that could not be judged right now is not in the results and is counted in
     * [NonPhotoBatch.postponed], so it is tried again next time.
     */
    suspend fun analyze(items: List<MediaItem>): NonPhotoBatch
}
