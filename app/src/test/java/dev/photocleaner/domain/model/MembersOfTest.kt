// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MembersOfTest {

    private val albums = listOf(AlbumRecord("Viagem", coverId = null, members = setOf(1L, 2L)))

    @Test
    fun `favourites are the marked ids`() {
        assertEquals(setOf(9L), MediaFilter.Favorites.membersOf(setOf(9L), albums))
    }

    @Test
    fun `an album is found by name ignoring case, and one that is gone has no members`() {
        assertEquals(setOf(1L, 2L), MediaFilter.InAlbum("viagem").membersOf(emptySet(), albums))
        assertEquals(emptySet<Long>(), MediaFilter.InAlbum("Outro").membersOf(emptySet(), albums))
    }

    @Test
    fun `a choice decided by the item itself has no member list`() {
        assertNull(MediaFilter.All.membersOf(setOf(1L), albums))
    }
}
