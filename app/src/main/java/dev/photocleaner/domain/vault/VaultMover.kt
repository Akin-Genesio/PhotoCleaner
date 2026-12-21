// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.vault

import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.repository.VaultRepository
import dev.photocleaner.domain.write.MediaWrite
import dev.photocleaner.domain.write.WriteCoordinator
import dev.photocleaner.domain.write.WriteItem
import kotlinx.coroutines.flow.first

/**
 * Putting items in the vault: copy first, then delete the originals through the system's request (the screen shows its
 * dialog for [writes]), and keep each copy only once its original is really gone. A refused or interrupted deletion
 * leaves no duplicate behind: [recover] throws away the copies whose originals are still there.
 */
class VaultMover(private val vault: VaultRepository) {

    /** The deletion of the originals; its requests are shown by the screen like the trash's. */
    val writes = WriteCoordinator(
        settle = { _, batch ->
            val gone = vault.settle(batch.map { it.id })
            batch.filter { it.id in gone }
        },
    )

    private var before = 0

    /** Copies [items] and asks for their originals to be deleted. Returns how many were copied. */
    suspend fun moveIn(items: List<MediaItem>): Int {
        before = vault.items.first().size
        val copied = vault.copyIn(items)
        writes.start(MediaWrite.Delete, copied.map { WriteItem(it.id, it.type, it.sizeBytes) })
        return copied.size
    }

    /** Settles copies a stopped or refused move left unfinished (also at start-up). Do not call while [writes] is active. */
    suspend fun recover() = vault.recover()

    /** Ends the move that [moveIn] started, whatever the deletion did, and says how many items it added to the vault. */
    suspend fun finish(): Int {
        vault.recover()
        return vault.items.first().size - before
    }
}
