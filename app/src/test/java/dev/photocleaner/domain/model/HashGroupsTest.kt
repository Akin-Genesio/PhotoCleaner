// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import dev.photocleaner.testing.burstPhoto
import dev.photocleaner.testing.photo
import dev.photocleaner.testing.video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HashGroupsTest {

    /**
     * A usable hash at position ([a], [b]) of a little map: the base pattern with the lowest [a] bits of the first
     * word and the lowest [b] bits of the second flipped. The distance between two of them is |a1-a2| + |b1-b2|.
     */
    private fun at(a: Int, b: Int = 0) = PerceptualHash(
        0x5555555555555555L xor ((1L shl a) - 1),
        0x5555555555555555L xor ((1L shl b) - 1),
        0x5555555555555555L,
        0x5555555555555555L,
    )

    private fun shot(id: Long, taken: Long = id) = photo(id, "WhatsApp/Media/WhatsApp Images/", takenMillis = taken)

    private fun ids(groups: List<SimilarGroup>) = groups.map { g -> g.items.map { it.id } }

    @Test
    fun `photos whose hashes are close form a group, far ones do not`() {
        val items = listOf(shot(1), shot(2), shot(3))
        val hashes = mapOf(1L to at(0), 2L to at(10), 3L to at(60))

        assertEquals(listOf(listOf(1L, 2L)), ids(findSimilarByHash(items, hashes, emptyMap())))
    }

    @Test
    fun `the limit is inclusive`() {
        val items = listOf(shot(1), shot(2))

        assertEquals(1, findSimilarByHash(items, mapOf(1L to at(0), 2L to at(24)), emptyMap(), maxDistance = 24).size)
        assertTrue(findSimilarByHash(items, mapOf(1L to at(0), 2L to at(25)), emptyMap(), maxDistance = 24).isEmpty())
    }

    @Test
    fun `a chain of close photos is one group even when its ends are far apart`() {
        val items = listOf(shot(1), shot(2), shot(3))
        val hashes = mapOf(1L to at(0), 2L to at(20), 3L to at(40))

        assertEquals(listOf(listOf(1L, 2L, 3L)), ids(findSimilarByHash(items, hashes, emptyMap())))
    }

    @Test
    fun `the camera's photos, videos, the trash and photos with no usable hash are left out`() {
        val items = listOf(
            burstPhoto(1, 1000), // camera shot: grouped by date, not by looks
            video(2, "WhatsApp/Media/WhatsApp Video/"),
            shot(3),
            shot(4),
            shot(5),
            shot(6),
        )
        val same = at(0)
        val hashes = mapOf(1L to same, 2L to same, 3L to same, 4L to same, 5L to PerceptualHash.ZERO, 6L to PerceptualHash.ZERO)

        assertEquals(listOf(listOf(3L, 4L)), ids(findSimilarByHash(items, hashes, mapOf(4L to Decision.KEEP))))
        assertTrue(findSimilarByHash(items, hashes, mapOf(4L to Decision.TRASH)).isEmpty()) // 3 is then alone
    }

    @Test
    fun `a photo with no hash yet is left out`() {
        val items = listOf(shot(1), shot(2), shot(3))

        assertEquals(listOf(listOf(1L, 2L)), ids(findSimilarByHash(items, mapOf(1L to at(0), 2L to at(1)), emptyMap())))
    }

    @Test
    fun `a photo kept before stays in the group so it can be compared`() {
        val items = listOf(shot(1), shot(2))
        val hashes = mapOf(1L to at(0), 2L to at(1))

        assertEquals(listOf(listOf(1L, 2L)), ids(findSimilarByHash(items, hashes, mapOf(1L to Decision.KEEP))))
    }

    @Test
    fun `a chain that is too long is split with a stricter distance, so the parts fit`() {
        // Two tight triples (within 2 bits each) joined by one link of 22 bits.
        val items = (1L..6L).map { shot(it) }
        val hashes = mapOf(
            1L to at(0, 0), 2L to at(1, 0), 3L to at(2, 0),
            4L to at(14, 10), 5L to at(15, 10), 6L to at(16, 10),
        )

        val groups = findSimilarByHash(items, hashes, emptyMap(), maxDistance = 24, maxGroupSize = 3)

        assertEquals(setOf(listOf(1L, 2L, 3L), listOf(4L, 5L, 6L)), ids(groups).toSet())
    }

    @Test
    fun `identical hashes beyond the limit are cut in blocks by date`() {
        val items = (1L..7L).map { shot(it) }
        val hashes = items.associate { it.id to at(0) }

        val groups = findSimilarByHash(items, hashes, emptyMap(), maxGroupSize = 3)

        assertEquals(setOf(listOf(1L, 2L, 3L), listOf(4L, 5L, 6L)), ids(groups).toSet()) // the lone 7th is dropped
    }

    @Test
    fun `groups come newest first, with their photos oldest first`() {
        val items = listOf(shot(1, taken = 500), shot(2, taken = 100), shot(3, taken = 900), shot(4, taken = 800))
        val hashes = mapOf(1L to at(0), 2L to at(1), 3L to at(0, 30), 4L to at(1, 30))

        assertEquals(listOf(listOf(4L, 3L), listOf(2L, 1L)), ids(findSimilarByHash(items, hashes, emptyMap())))
    }

    @Test
    fun `nothing to compare, no groups`() {
        assertTrue(findSimilarByHash(emptyList(), emptyMap(), emptyMap()).isEmpty())
    }

    @Test
    fun `only the camera's photos with a real date are camera shots, every other photo is a general candidate`() {
        val cameraShot = burstPhoto(1, 1000)
        val cameraNoDate = cameraShot.copy(id = 2, hasRealDateTaken = false)
        val whatsapp = shot(3)
        val datedElsewhere = whatsapp.copy(id = 4, hasRealDateTaken = true)
        val clip = video(5, "DCIM/Camera/")
        val trashed = shot(6)
        val items = listOf(cameraShot, cameraNoDate, whatsapp, datedElsewhere, clip, trashed)

        assertTrue(isCameraShot(cameraShot))
        assertTrue(!isCameraShot(cameraNoDate) && !isCameraShot(whatsapp) && !isCameraShot(datedElsewhere))
        assertEquals(listOf(2L, 3L, 4L), generalCandidates(items, mapOf(6L to Decision.TRASH)).map { it.id })
    }

    @Test
    fun `the general stat counts no groups until every candidate has a hash`() {
        val items = listOf(shot(1), shot(2), shot(3), burstPhoto(9, 1_000_000))
        val some = mapOf(1L to at(0), 2L to at(1))
        val all = some + (3L to at(60))

        assertEquals(GeneralSimilarStat(candidates = 3, analyzed = 2, groups = SimilarStat(0, 0)), generalSimilarStat(items, emptyMap(), some))
        assertEquals(GeneralSimilarStat(candidates = 3, analyzed = 3, groups = SimilarStat(1, 2)), generalSimilarStat(items, emptyMap(), all))
        assertTrue(generalSimilarStat(items, emptyMap(), all).complete)
    }

    @Test
    fun `the photos in the trash are neither candidates nor counted`() {
        val items = listOf(shot(1), shot(2), shot(3))
        val hashes = mapOf(1L to at(0), 2L to at(1))

        val stat = generalSimilarStat(items, mapOf(3L to Decision.TRASH), hashes)

        assertEquals(GeneralSimilarStat(candidates = 2, analyzed = 2, groups = SimilarStat(1, 2)), stat)
    }
}
