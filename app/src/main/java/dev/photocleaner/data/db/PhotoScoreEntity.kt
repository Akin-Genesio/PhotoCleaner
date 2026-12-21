// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/** The sharpness worked out for one photo, so it is not decoded again. Added in database version 3. */
@Entity(tableName = "photo_score")
data class PhotoScoreEntity(
    @PrimaryKey val mediaId: Long,
    val sharpness: Double,
    val computedAt: Long,
)
