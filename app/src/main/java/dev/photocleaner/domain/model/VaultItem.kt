// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

/**
 * A photo or video kept in the vault: a copy in the app's private storage, with what the gallery knew about the
 * original so it can go back. The file itself is addressed by [uuid] and has no name on the disk.
 *
 * @property originalId the gallery id of the file it was copied from; the copy only counts once that file is gone.
 * @property committed false while the original has not been deleted yet; such a row is a copy in progress.
 */
data class VaultItem(
    val uuid: String,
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
)
