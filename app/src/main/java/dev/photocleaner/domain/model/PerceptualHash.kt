// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

/** Columns and rows of the grid a picture is shrunk to; one row has 16 comparisons, so 16 x 16 = 256 bits. */
private const val GRID_COLUMNS = 17
private const val GRID_ROWS = 16

/** A hash with fewer 1-bits than this belongs to a picture too plain to tell from any other plain one. */
private const val MIN_ONES = 32

/** The mirror image of [MIN_ONES]. */
private const val MAX_ONES = 224

/**
 * A 256-bit fingerprint of how a picture looks (a "difference hash"): it survives recompression, resizing and
 * small changes of brightness, so copies of one picture land a few bits apart and different pictures far apart.
 * The bits are stored in four words.
 */
data class PerceptualHash(val w0: Long, val w1: Long, val w2: Long, val w3: Long) {

    private val ones: Int
        get() = java.lang.Long.bitCount(w0) + java.lang.Long.bitCount(w1) + java.lang.Long.bitCount(w2) + java.lang.Long.bitCount(w3)

    /**
     * False for the hash of a plain picture (a white screenshot, a solid colour) or of one that could not be
     * read. Plain pictures all hash alike, so they must never be grouped.
     */
    val usable: Boolean get() = ones in MIN_ONES..MAX_ONES

    /** How many of the 256 bits differ. */
    fun distanceTo(other: PerceptualHash): Int =
        java.lang.Long.bitCount(w0 xor other.w0) + java.lang.Long.bitCount(w1 xor other.w1) +
            java.lang.Long.bitCount(w2 xor other.w2) + java.lang.Long.bitCount(w3 xor other.w3)

    /** [distanceTo] `<= max`, giving up early on the first word that already differs too much. */
    fun isWithin(other: PerceptualHash, max: Int): Boolean {
        var distance = java.lang.Long.bitCount(w0 xor other.w0)
        if (distance > max) return false
        distance += java.lang.Long.bitCount(w1 xor other.w1)
        if (distance > max) return false
        distance += java.lang.Long.bitCount(w2 xor other.w2)
        if (distance > max) return false
        return distance + java.lang.Long.bitCount(w3 xor other.w3) <= max
    }

    companion object {
        /** What a picture that could not be read gets: not [usable], so it never joins a group. */
        val ZERO = PerceptualHash(0, 0, 0, 0)
    }
}

/**
 * The difference hash of a picture. [luma] holds the brightness of each pixel, row by row. The picture is
 * shrunk to 17 x 16 cells by averaging the pixels of each; bit (row, column) is set when a cell is brighter
 * than the one to its right, and goes to word `row / 4`, bit `(row % 4) * 16 + column`.
 * A picture smaller than the grid gets [PerceptualHash.ZERO].
 */
fun perceptualHash(luma: IntArray, width: Int, height: Int): PerceptualHash {
    if (width < GRID_COLUMNS || height < GRID_ROWS) return PerceptualHash.ZERO
    val cells = DoubleArray(GRID_ROWS * GRID_COLUMNS)
    for (row in 0 until GRID_ROWS) {
        val y0 = row * height / GRID_ROWS
        val y1 = maxOf(y0 + 1, (row + 1) * height / GRID_ROWS)
        for (column in 0 until GRID_COLUMNS) {
            val x0 = column * width / GRID_COLUMNS
            val x1 = maxOf(x0 + 1, (column + 1) * width / GRID_COLUMNS)
            var sum = 0L
            for (y in y0 until y1) for (x in x0 until x1) sum += luma[y * width + x]
            cells[row * GRID_COLUMNS + column] = sum.toDouble() / ((y1 - y0) * (x1 - x0))
        }
    }
    val words = LongArray(4)
    for (row in 0 until GRID_ROWS) {
        for (column in 0 until GRID_COLUMNS - 1) {
            if (cells[row * GRID_COLUMNS + column] > cells[row * GRID_COLUMNS + column + 1]) {
                words[row / 4] = words[row / 4] or (1L shl ((row % 4) * 16 + column))
            }
        }
    }
    return PerceptualHash(words[0], words[1], words[2], words[3])
}

/** Everything learned from decoding a photo once: how sharp it is and what it looks like. */
data class PhotoAnalysis(val sharpness: Double, val hash: PerceptualHash)

/** Both measures of a picture given as brightness values, row by row. */
fun analyzeLuma(luma: IntArray, width: Int, height: Int): PhotoAnalysis =
    PhotoAnalysis(laplacianVariance(luma, width, height), perceptualHash(luma, width, height))
