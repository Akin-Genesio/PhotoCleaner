// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import dev.photocleaner.domain.model.NonPhotoKind
import dev.photocleaner.domain.model.NonPhotoResult

/** The verdict on one picture, so it is not read again. [kind] is null for a photo. Added in database version 8. */
@Entity(tableName = "non_photo")
data class NonPhotoEntity(
    @PrimaryKey val mediaId: Long,
    val score: Double,
    val kind: String?,
    val analyzedAt: Long,
) {
    fun result() = NonPhotoResult(score, kind?.let { runCatching { NonPhotoKind.valueOf(it) }.getOrNull() })

    companion object {
        fun of(mediaId: Long, result: NonPhotoResult, analyzedAt: Long) = NonPhotoEntity(mediaId, result.score, result.kind?.name, analyzedAt)
    }
}
