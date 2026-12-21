// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

/**
 * A photo or video in the trash. Its picture is loaded from the gallery by id; only the facts needed
 * here are kept. The [type] is needed to address it: photos and videos live in different collections.
 */
data class TrashItem(
    val mediaId: Long,
    val sizeBytes: Long,
    val decidedAt: Long,
    val type: MediaType = MediaType.IMAGE,
)
