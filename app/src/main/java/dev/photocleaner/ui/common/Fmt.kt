// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.ui.common

import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Numbers, sizes and dates the way the app's language writes them, so they match the translated texts around them:
 * "11.451" and "Dezembro de 2026" in Portuguese, "11,451" and "December 2026" in English. The app speaks Portuguese
 * when the phone does (any Portuguese) and English otherwise, so a phone in Spanish gets English texts and English
 * dates. Every function takes the [Locale] last, defaulting to [appLocale]; tests pass it explicitly.
 */
object Fmt {

    /** 11451 -> "11.451" (Portuguese) or "11,451" (English). */
    fun number(value: Int, locale: Locale = appLocale()): String = NumberFormat.getIntegerInstance(locale).format(value)

    /**
     * File size the way Android shows it (units of 1000): 999 B, 1,5 MB, 45,3 MB, 123 MB, 1,2 GB. One decimal below
     * 100, none above; the decimal mark follows [locale].
     */
    fun size(bytes: Long, locale: Locale = appLocale()): String {
        val units = arrayOf("B", "kB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unit = 0
        while (value >= 1000 && unit < units.lastIndex) {
            value /= 1000
            unit++
        }
        val format = NumberFormat.getNumberInstance(locale).apply {
            maximumFractionDigits = if (unit == 0 || value >= 100) 0 else 1
            minimumFractionDigits = 0
        }
        return "${format.format(value)} ${units[unit]}"
    }

    /** Length of a video: 0:07, 1:05, 12:34, 1:02:03. Rounded down to the second. The same in every language. */
    fun duration(millis: Long): String {
        val total = (millis / 1000).coerceAtLeast(0)
        val hours = total / 3600
        val minutes = total % 3600 / 60
        val seconds = (total % 60).toString().padStart(2, '0')
        return if (hours > 0) "$hours:${minutes.toString().padStart(2, '0')}:$seconds" else "$minutes:$seconds"
    }

    /** "Dezembro de 2026" or "December 2026". */
    fun monthYear(month: YearMonth, locale: Locale = appLocale()): String =
        month.format(DateTimeFormatter.ofPattern(if (locale.isPortuguese()) "MMMM 'de' yyyy" else "MMMM yyyy", locale)).capitalized(locale)

    /** "Dezembro" or "December", for lists already grouped under their year. */
    fun monthName(month: YearMonth, locale: Locale = appLocale()): String =
        month.format(DateTimeFormatter.ofPattern("MMMM", locale)).capitalized(locale)

    /** "8 de dezembro · segunda-feira" or "December 8 · Monday". */
    fun day(date: LocalDate, locale: Locale = appLocale()): String =
        date.format(DateTimeFormatter.ofPattern(if (locale.isPortuguese()) "d 'de' MMMM · EEEE" else "MMMM d · EEEE", locale))

    /** The phone's locale when the app is translated into its language (Portuguese or English), English for any other. */
    fun appLocale(phone: Locale = Locale.getDefault()): Locale = if (phone.language == "pt" || phone.language == "en") phone else Locale.ENGLISH

    /** "Sat, Dec 19, 2026" or "sáb., 19 de dez. de 2026": the date written out with its year, for a single item. */
    fun shortDate(date: LocalDate, locale: Locale = appLocale()): String =
        date.format(DateTimeFormatter.ofPattern(if (locale.isPortuguese()) "EEE, d 'de' MMM 'de' yyyy" else "EEE, MMM d, yyyy", locale))

    private fun Locale.isPortuguese() = language == "pt"

    private fun String.capitalized(locale: Locale) = replaceFirstChar { it.titlecase(locale) }
}
