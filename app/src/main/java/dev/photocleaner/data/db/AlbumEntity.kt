// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/** An album the user made: its name, and the item chosen as its cover. [albumKey] is the name in lower case. Added in database version 5. */
@Entity(tableName = "album")
data class AlbumEntity(
    @PrimaryKey val albumKey: String,
    val name: String,
    val coverId: Long?,
)

/** An item put in an album. The same item can be in several albums. Added in database version 5. */
@Entity(tableName = "album_item", primaryKeys = ["albumKey", "mediaId"])
data class AlbumItemEntity(
    val albumKey: String,
    val mediaId: Long,
)
