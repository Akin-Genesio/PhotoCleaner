// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

const val MAX_ALBUM_NAME = 60

/** Why a name cannot be used for an album. */
enum class AlbumNameProblem { Empty, TooLong, Taken }

/**
 * Checks a name typed for an album against the albums that already exist (names are compared ignoring case, so
 * "Viagem" and "viagem" would be the same album). Null when the name is fine. [except] is the album being renamed,
 * which may keep its own name apart from letter case.
 */
fun albumNameProblem(name: String, existing: Collection<String>, except: String? = null): AlbumNameProblem? {
    val trimmed = name.trim()
    return when {
        trimmed.isEmpty() -> AlbumNameProblem.Empty
        trimmed.length > MAX_ALBUM_NAME -> AlbumNameProblem.TooLong
        existing.any { it.equals(trimmed, ignoreCase = true) && !it.equals(except, ignoreCase = true) } -> AlbumNameProblem.Taken
        else -> null
    }
}
