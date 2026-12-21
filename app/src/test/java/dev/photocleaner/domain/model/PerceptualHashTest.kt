// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class PerceptualHashTest {

    /** A smooth picture with structure, sampled on a [width] x [height] grid (so the same picture can be "resized"). */
    private fun picture(width: Int, height: Int, noise: Int = 0, shift: Int = 0, kind: Int = 0): IntArray {
        val random = java.util.Random(7)
        return IntArray(width * height) { i ->
            val u = (i % width).toDouble() / width
            val v = (i / width).toDouble() / height
            val base = when (kind) {
                0 -> sin(u * 9) + cos(v * 7) + sin((u + v) * 5)
                else -> cos(u * 23) * sin(v * 17) + sin((u - v) * 11)
            }
            (128 + base * 40 + shift + if (noise > 0) random.nextInt(2 * noise + 1) - noise else 0).toInt().coerceIn(0, 255)
        }
    }

    private fun hashOf(luma: IntArray, width: Int, height: Int) = perceptualHash(luma, width, height)

    @Test
    fun `the same picture always gives the same hash`() {
        val a = hashOf(picture(200, 150), 200, 150)
        val b = hashOf(picture(200, 150), 200, 150)

        assertEquals(a, b)
        assertEquals(0, a.distanceTo(b))
        assertTrue(a.usable)
    }

    @Test
    fun `a change of brightness does not change the hash`() {
        val plain = hashOf(picture(200, 150), 200, 150)
        val brighter = hashOf(picture(200, 150, shift = 25), 200, 150)

        assertEquals(0, plain.distanceTo(brighter))
    }

    @Test
    fun `a resized picture is close to the original`() {
        val big = hashOf(picture(256, 192), 256, 192)
        val small = hashOf(picture(128, 96), 128, 96)

        assertTrue("distance was ${big.distanceTo(small)}", big.distanceTo(small) <= 8)
    }

    @Test
    fun `a little noise, like recompression, moves the hash only a few bits`() {
        val clean = hashOf(picture(200, 150), 200, 150)
        val noisy = hashOf(picture(200, 150, noise = 3), 200, 150)

        assertTrue("distance was ${clean.distanceTo(noisy)}", clean.distanceTo(noisy) <= HASH_MAX_DISTANCE / 2)
    }

    @Test
    fun `different pictures are far apart`() {
        val a = hashOf(picture(200, 150, kind = 0), 200, 150)
        val b = hashOf(picture(200, 150, kind = 1), 200, 150)

        assertTrue("distance was ${a.distanceTo(b)}", a.distanceTo(b) > 2 * HASH_MAX_DISTANCE)
    }

    @Test
    fun `a plain picture has the empty hash and is not usable`() {
        val plain = hashOf(IntArray(100 * 80) { 200 }, 100, 80)

        assertEquals(PerceptualHash.ZERO, plain)
        assertFalse(plain.usable)
    }

    @Test
    fun `a picture smaller than the grid has the empty hash`() {
        assertEquals(PerceptualHash.ZERO, hashOf(IntArray(10 * 10) { it }, 10, 10))
    }

    @Test
    fun `a hash that is all ones is not usable either`() {
        // Every row brighter on the left than on the right sets every bit.
        val luma = IntArray(17 * 16) { 255 - (it % 17) * 10 }

        val hash = hashOf(luma, 17, 16)

        assertEquals(PerceptualHash(-1, -1, -1, -1), hash)
        assertFalse(hash.usable)
    }

    @Test
    fun `bits go to the word and position of their row and column`() {
        // One cell per pixel. Row 5 gets brighter to the left (every comparison sets its bit); the others do not.
        val luma = IntArray(17 * 16) { i -> if (i / 17 == 5) 200 - (i % 17) * 10 else (i % 17) * 10 }

        val hash = hashOf(luma, 17, 16)

        // Row 5 is in word 1, at bits (5 % 4) * 16 .. +15.
        assertEquals(PerceptualHash(0, 0xFFFF0000L, 0, 0), hash)
    }

    @Test
    fun `distance counts differing bits across all four words, and isWithin agrees`() {
        val a = PerceptualHash(0b1111, 0, 0, 0)
        val b = PerceptualHash(0, 0b11, 0, 0b1)

        assertEquals(7, a.distanceTo(b))
        assertEquals(a.distanceTo(b), b.distanceTo(a))
        assertTrue(a.isWithin(b, 7))
        assertFalse(a.isWithin(b, 6))
        assertTrue(a.isWithin(a, 0))
    }

    @Test
    fun `analysing a picture gives its sharpness and its hash`() {
        val luma = picture(200, 150)

        val analysis = analyzeLuma(luma, 200, 150)

        assertEquals(laplacianVariance(luma, 200, 150), analysis.sharpness, 0.0)
        assertEquals(hashOf(luma, 200, 150), analysis.hash)
    }
}
