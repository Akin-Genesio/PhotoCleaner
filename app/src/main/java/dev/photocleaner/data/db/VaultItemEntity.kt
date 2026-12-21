// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import dev.photocleaner.domain.model.MediaType
import dev.photocleaner.domain.model.VaultItem

/** A vault item's row. The file lives in the app's private folder under [uuid]. */
@Entity(tableName = "vault_item")
data class VaultItemEntity(
    @PrimaryKey val uuid: String,
    val originalId: Long,
    val type: MediaType,
    val name: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val dateTakenMillis: Long,
    val width: Int,
    val height: Int,
    val durationMillis: Long,
    val originalPath: String?,
    val addedAt: Long,
    val sha256: String,
    val committed: Boolean,
) {
    fun toItem() = VaultItem(
        uuid, originalId, type, name, mimeType, sizeBytes, dateTakenMillis, width, height, durationMillis,
        originalPath, addedAt, sha256, committed,
    )
}
