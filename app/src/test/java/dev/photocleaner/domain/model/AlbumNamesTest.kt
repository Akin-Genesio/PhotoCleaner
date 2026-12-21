// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlbumNamesTest {

    @Test
    fun `a good name has no problem`() {
        assertNull(albumNameProblem("Viagem 2026", emptyList()))
        assertNull(albumNameProblem("Á ç ã é — ok / com barra", emptyList())) // albums are not folders: any character will do
    }

    @Test
    fun `a name needs letters and fits in the limit`() {
        assertEquals(AlbumNameProblem.Empty, albumNameProblem("   ", emptyList()))
        assertEquals(AlbumNameProblem.TooLong, albumNameProblem("a".repeat(MAX_ALBUM_NAME + 1), emptyList()))
        assertNull(albumNameProblem("a".repeat(MAX_ALBUM_NAME), emptyList()))
    }

    @Test
    fun `a name that exists is taken, whatever its letter case`() {
        assertEquals(AlbumNameProblem.Taken, albumNameProblem("viagem", listOf("Viagem")))
    }

    @Test
    fun `an album being renamed may keep its own name, but not take another's`() {
        assertNull(albumNameProblem("VIAGEM", listOf("Viagem", "Festa"), except = "Viagem"))
        assertEquals(AlbumNameProblem.Taken, albumNameProblem("festa", listOf("Viagem", "Festa"), except = "Viagem"))
    }
}
