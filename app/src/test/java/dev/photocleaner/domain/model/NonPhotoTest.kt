// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NonPhotoTest {

    private val w = 64
    private val h = 64

    private fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    /** A smooth gradient with sensor-like noise: what a photograph looks like at thumbnail size. */
    private fun photoLike(seed: Long = 1): IntArray {
        val rnd = Random(seed)
        return IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            val n = rnd.nextInt(25) - 12
            argb(x * 3 + n, y * 3 + rnd.nextInt(25) - 12, 128 + (x + y) + rnd.nextInt(25) - 12)
        }
    }

    /** A white page with a few hard black lines of "text". */
    private fun textPage(): IntArray = IntArray(w * h) { i ->
        val y = i / w
        if (y % 8 in 2..3 && i % w in 6..56) argb(0, 0, 0) else argb(255, 255, 255)
    }

    private fun signalsOf(pixels: IntArray) = nonPhotoSignals(pixels, w, h)

    @Test
    fun `a flat page with text has flat areas, few colors and hard edges`() {
        val s = signalsOf(textPage())

        assertTrue("flat ${s.flatFraction}", s.flatFraction > 0.85)
        assertTrue("colors ${s.distinctColors}", s.distinctColors <= 3)
        assertTrue("hard ${s.edgeHardness}", s.edgeHardness > 0.9)
        assertTrue("rows ${s.uniformRows}", s.uniformRows > 0.5)
    }

    @Test
    fun `a noisy gradient has no flat areas, many colors and soft edges`() {
        val s = signalsOf(photoLike())

        assertTrue("flat ${s.flatFraction}", s.flatFraction < 0.2)
        assertTrue("colors ${s.distinctColors}", s.distinctColors > 15)
        assertTrue("hard ${s.edgeHardness}", s.edgeHardness < 0.1)
        assertEquals(0.0, s.uniformRows, 0.0)
    }

    @Test
    fun `an image too small to measure reads as not drawn`() {
        assertEquals(NonPhotoSignals.EMPTY, nonPhotoSignals(IntArray(1), 1, 1))
        assertEquals(NonPhotoSignals.EMPTY, nonPhotoSignals(IntArray(3), 4, 4))
    }

    @Test
    fun `a page with text scores as not a photo and a noisy gradient as a photo`() {
        assertTrue(nonPhotoScore(signalsOf(textPage()), 0.0, MetadataHint.NONE) >= 0.5)
        assertTrue(nonPhotoScore(signalsOf(photoLike()), 0.0, MetadataHint.NONE) < 0.2)
    }

    @Test
    fun `text on the image pushes the score up`() {
        val s = signalsOf(photoLike())

        assertTrue(nonPhotoScore(s, 0.2, MetadataHint.NONE) > nonPhotoScore(s, 0.0, MetadataHint.NONE))
    }

    @Test
    fun `the folder and name tell a screenshot without looking at pixels`() {
        val shot = item(path = "DCIM/Screenshots/", name = "Screenshot_20261201.jpg")
        val captura = item(path = "Pictures/", name = "Captura de tela 1.png")
        val photo = item(path = "DCIM/Camera/", name = "IMG_0001.jpg")

        assertEquals(MetadataHint.SCREENSHOT, metadataHint(shot, hasCameraExif = false))
        assertEquals(MetadataHint.SCREENSHOT, metadataHint(captura, hasCameraExif = false))
        assertEquals(MetadataHint.NONE, metadataHint(photo, hasCameraExif = false))
        assertEquals(1.0, nonPhotoScore(signalsOf(photoLike()), 0.0, MetadataHint.SCREENSHOT), 0.06)
    }

    @Test
    fun `a camera maker in the file says photo, a png says graphic`() {
        val png = item(mime = "image/png")

        assertEquals(MetadataHint.CAMERA, metadataHint(item(), hasCameraExif = true))
        assertEquals(MetadataHint.GRAPHIC_FORMAT, metadataHint(png, hasCameraExif = false))
        val s = signalsOf(textPage())
        assertTrue(nonPhotoScore(s, 0.0, MetadataHint.CAMERA) < nonPhotoScore(s, 0.0, MetadataHint.NONE))
    }

    @Test
    fun `the kind follows the hint, the score and the text`() {
        assertEquals(NonPhotoKind.SCREENSHOT, nonPhotoKind(0.1, 0.0, MetadataHint.SCREENSHOT))
        assertNull(nonPhotoKind(0.39, 0.5, MetadataHint.NONE))
        assertEquals(NonPhotoKind.TEXT, nonPhotoKind(0.6, 0.1, MetadataHint.NONE))
        assertEquals(NonPhotoKind.GRAPHIC, nonPhotoKind(0.6, 0.01, MetadataHint.NONE))
    }

    private fun item(path: String = "DCIM/Camera/", name: String = "IMG_0001.jpg", mime: String = "image/jpeg") =
        MediaItem(id = 1, dateTakenMillis = 0, sizeBytes = 0, mimeType = mime, bucketName = null, relativePath = path, displayName = name)

    @Test
    fun `text is only read when it can change the verdict`() {
        val drawn = signalsOf(textPage())
        // What a real photo measures: many colors, soft edges, little flat area.
        val photo = NonPhotoSignals(flatFraction = 0.1, distinctColors = 80, dominantShare = 0.01, edgeHardness = 0.02, saturation = 0.3, uniformRows = 0.0)

        assertTrue(textCanMatter(drawn, MetadataHint.NONE))
        assertTrue(!textCanMatter(photo, MetadataHint.NONE)) // even a page of text would not lift it to "not a photo"
        assertTrue(!textCanMatter(drawn, MetadataHint.SCREENSHOT)) // the folder already decided
        assertTrue(!textCanMatter(drawn, MetadataHint.CAMERA)) // a camera maker already says photo
    }

    @Test
    fun `the result carries the score and the kind`() {
        val result = nonPhotoResult(signalsOf(textPage()), 0.2, MetadataHint.NONE)

        assertEquals(nonPhotoScore(signalsOf(textPage()), 0.2, MetadataHint.NONE), result.score, 0.0)
        assertEquals(NonPhotoKind.TEXT, result.kind)
        assertNull(nonPhotoResult(signalsOf(photoLike()), 0.0, MetadataHint.NONE).kind)
    }

    @Test
    fun `only images nobody decided about are worth looking at`() {
        val image = item()
        val video = item().copy(id = 2, type = MediaType.VIDEO)
        val kept = item().copy(id = 3)
        val fresh = item().copy(id = 4)

        val found = nonPhotoCandidates(listOf(image, video, kept, fresh), mapOf(3L to Decision.KEEP))

        assertEquals(listOf(1L, 4L), found.map { it.id })
    }

    @Test
    fun `the pictures still to analyse go lowest id first and skip the known ones`() {
        val all = listOf(7L, 3L, 9L, 1L, 5L).map { item().copy(id = it) }
        val known = mapOf(3L to NonPhotoResult(0.1, null), 7L to NonPhotoResult(0.9, NonPhotoKind.TEXT))

        assertEquals(listOf(1L, 5L, 9L), pendingInOrder(all, known).map { it.id })
    }
}
