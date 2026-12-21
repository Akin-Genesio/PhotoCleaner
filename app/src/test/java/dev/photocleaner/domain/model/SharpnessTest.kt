// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import dev.photocleaner.testing.burstPhoto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SharpnessTest {

    private fun checker(size: Int, cell: Int) = IntArray(size * size) { i ->
        val x = i % size
        val y = i / size
        if ((x / cell + y / cell) % 2 == 0) 0 else 255
    }

    /** Averages each pixel with its neighbours, as a blur does. */
    private fun blurred(luma: IntArray, size: Int): IntArray = IntArray(size * size) { i ->
        val x = i % size
        val y = i / size
        var sum = 0
        var n = 0
        for (dy in -2..2) for (dx in -2..2) {
            val nx = x + dx
            val ny = y + dy
            if (nx in 0 until size && ny in 0 until size) { sum += luma[ny * size + nx]; n++ }
        }
        sum / n
    }

    @Test
    fun `a flat picture has no sharpness`() {
        assertEquals(0.0, laplacianVariance(IntArray(64 * 64) { 128 }, 64, 64), 1e-9)
    }

    @Test
    fun `a sharp picture scores higher than the same picture blurred`() {
        val sharp = checker(64, cell = 2)

        assertTrue(laplacianVariance(sharp, 64, 64) > laplacianVariance(blurred(sharp, 64), 64, 64))
    }

    @Test
    fun `a blurrier picture scores lower still`() {
        val sharp = checker(64, cell = 2)
        val once = blurred(sharp, 64)
        val twice = blurred(once, 64)

        assertTrue(laplacianVariance(once, 64, 64) > laplacianVariance(twice, 64, 64))
    }

    @Test
    fun `a picture too small to have an inside scores zero`() {
        assertEquals(0.0, laplacianVariance(IntArray(4) { it * 50 }, 2, 2), 0.0)
    }

    private fun shot(id: Long, pixels: Int, size: Long = 100, taken: Long = id) =
        burstPhoto(id, taken, width = pixels, height = 1, sizeBytes = size)

    @Test
    fun `the sharpest photo is the best`() {
        val items = listOf(shot(1, 1000), shot(2, 1000), shot(3, 1000))

        assertEquals(2L, bestOf(items, mapOf(1L to 10.0, 2L to 90.0, 3L to 40.0)).id)
    }

    @Test
    fun `sharpness beats resolution when it is clearly higher`() {
        val items = listOf(shot(1, pixels = 4000), shot(2, pixels = 1000))

        assertEquals(2L, bestOf(items, mapOf(1L to 20.0, 2L to 100.0)).id)
    }

    @Test
    fun `within five percent it is a tie, and more pixels win`() {
        val items = listOf(shot(1, pixels = 1000), shot(2, pixels = 2000))

        // 96 is within 5% of 100
        assertEquals(2L, bestOf(items, mapOf(1L to 100.0, 2L to 96.0)).id)
        // 94 is not
        assertEquals(1L, bestOf(items, mapOf(1L to 100.0, 2L to 94.0)).id)
    }

    @Test
    fun `a tie on pixels goes to the bigger file, then to the newer photo`() {
        assertEquals(2L, bestOf(listOf(shot(1, 1000, size = 100), shot(2, 1000, size = 300)), mapOf(1L to 50.0, 2L to 50.0)).id)
        assertEquals(2L, bestOf(listOf(shot(1, 1000, 100, taken = 5), shot(2, 1000, 100, taken = 9)), mapOf(1L to 50.0, 2L to 50.0)).id)
    }

    @Test
    fun `a photo without a score never beats one that has a score`() {
        val items = listOf(shot(1, pixels = 9000), shot(2, pixels = 100))

        assertEquals(2L, bestOf(items, mapOf(2L to 1.0)).id)
    }

    @Test
    fun `with no scores at all, pixels and size decide`() {
        assertEquals(1L, bestOf(listOf(shot(1, 3000), shot(2, 1000)), emptyMap()).id)
    }

    @Test
    fun `the group tick covers everything but the best, except what the user already decided`() {
        val group = SimilarGroup(listOf(shot(1, 1000), shot(2, 1000), shot(3, 1000), shot(4, 1000)))
        val best = group.items[1]

        val ticked = markableInGroup(group, best, mapOf(3L to Decision.KEEP))

        assertEquals(setOf(1L, 4L), ticked) // 2 is the best, 3 was kept by the user
    }

    @Test
    fun `of identical copies, the one in an app's own media folder is kept`() {
        val legacy = shot(5, 1000).copy(relativePath = "WhatsApp/Media/WhatsApp Images/")
        val live = shot(2, 1000).copy(relativePath = "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/")

        // The legacy copy has the higher id and the later date; neither beats the app's own folder.
        assertEquals(2L, bestOf(listOf(legacy, live), emptyMap()).id)
        assertEquals(2L, bestOf(listOf(legacy, live), mapOf(5L to 50.0, 2L to 50.0)).id)
    }

    @Test
    fun `the app's folder only breaks a tie, a sharper copy elsewhere still wins`() {
        val sharp = shot(5, 1000).copy(relativePath = "Pictures/")
        val live = shot(2, 1000).copy(relativePath = "Android/media/com.whatsapp/WhatsApp/Media/")

        assertEquals(5L, bestOf(listOf(sharp, live), mapOf(5L to 500.0, 2L to 50.0)).id)
    }

    @Test
    fun `a camera burst has no best photo until every photo has been looked at`() {
        val group = SimilarGroup(listOf(shot(1, 1000), shot(2, 1000)))

        assertEquals(null, SimilarKind.Camera.bestOf(group, mapOf(1L to 10.0), looked = setOf(1L)))
        assertEquals(1L, SimilarKind.Camera.bestOf(group, mapOf(1L to 10.0), looked = setOf(1L, 2L))?.id) // 2 could not be read
    }

    @Test
    fun `a camera burst goes by sharpness, a general group by size alone`() {
        val sharp = shot(1, 1000, size = 100)
        val big = shot(2, 1000, size = 900)
        val group = SimilarGroup(listOf(sharp, big))
        val scores = mapOf(1L to 500.0, 2L to 50.0)

        assertEquals(1L, SimilarKind.Camera.bestOf(group, scores, looked = setOf(1L, 2L))?.id)
        assertEquals(2L, SimilarKind.General.bestOf(group, scores, looked = emptySet())?.id)
    }
}
