// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

// 20260131 inside IMG-20260131-WA0004.jpg, PXL_20260131_101500.jpg, Screenshot_20260131-101500.png, VID_20260131...
private val COMPACT_DATE = Regex("(?<!\\d)(\\d{4})(\\d{2})(\\d{2})(?!\\d)")

// 2026-01-31 or 2026.01.31, as in "WhatsApp Image 2026-01-31 at 10.15.00.jpeg".
private val SEPARATED_DATE = Regex("(?<!\\d)(\\d{4})[-.](\\d{2})[-.](\\d{2})(?!\\d)")

/**
 * The day a file's name says it is from, as noon of that day in [zone], or null when the name has no believable date.
 * Many files carry no capture date (WhatsApp strips it), but their names do, and "added to this phone" says nothing
 * about the photo: a phone restored from a backup would put every old photo in the month of the restore. A date in the
 * future (after [now]) or before 2000 is taken for a number that only looks like a date.
 */
fun dateFromFileName(name: String?, zone: ZoneId, now: Long = System.currentTimeMillis()): Long? {
    if (name == null) return null
    for (pattern in listOf(COMPACT_DATE, SEPARATED_DATE)) {
        for (match in pattern.findAll(name)) {
            val (year, month, day) = match.destructured
            val date = try {
                LocalDate.of(year.toInt(), month.toInt(), day.toInt())
            } catch (e: DateTimeException) {
                continue
            }
            if (date.year < 2000) continue
            val millis = date.atTime(LocalTime.NOON).atZone(zone).toInstant().toEpochMilli()
            if (millis <= now + DAY_MILLIS) return millis
        }
    }
    return null
}

/**
 * The date that stands for an item: its capture date when it has one, else the date in its file name, else the moment
 * it was added to the phone ([addedSeconds], as the gallery stores it). The last one is the weakest: after a restore it
 * is the day of the restore for every old file.
 */
fun itemDateMillis(takenMillis: Long, name: String?, addedSeconds: Long, zone: ZoneId, now: Long = System.currentTimeMillis()): Long =
    if (takenMillis > 0) takenMillis else dateFromFileName(name, zone, now) ?: (addedSeconds * 1000)

private const val DAY_MILLIS = 24 * 60 * 60 * 1000L
