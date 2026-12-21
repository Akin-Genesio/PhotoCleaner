// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import dev.photocleaner.domain.model.PerceptualHash

/** The 256-bit hash of one photo (four words), so it is not decoded again. Added in database version 4. */
@Entity(tableName = "photo_hash")
data class PhotoHashEntity(
    @PrimaryKey val mediaId: Long,
    val h0: Long,
    val h1: Long,
    val h2: Long,
    val h3: Long,
    val computedAt: Long,
) {
    fun hash() = PerceptualHash(h0, h1, h2, h3)

    companion object {
        fun of(mediaId: Long, hash: PerceptualHash, computedAt: Long) =
            PhotoHashEntity(mediaId, hash.w0, hash.w1, hash.w2, hash.w3, computedAt)
    }
}
