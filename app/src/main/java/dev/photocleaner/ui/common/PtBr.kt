package dev.photocleaner.ui.common

import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Numbers and month names in Brazilian Portuguese regardless of the phone's language. The app's
 * texts are all Portuguese, so "Dezembro de 2026" and "11.451" must not turn into "11,451" next
 * to them just because the phone is set to English.
 */
object PtBr {
    private val locale: Locale = Locale.forLanguageTag("pt-BR")
    private val monthYearFormat = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", locale)
    private val dayFormat = DateTimeFormatter.ofPattern("d 'de' MMMM · EEEE", locale)
    private val monthFormat = DateTimeFormatter.ofPattern("MMMM", locale)

    /** 11451 -> "11.451". */
    fun number(value: Int): String = NumberFormat.getIntegerInstance(locale).format(value)

    /**
     * File size the way Android shows it (units of 1000): 999 B, 1,5 MB, 45,3 MB, 123 MB, 1,2 GB.
     * One decimal below 100, none above.
     */
    fun size(bytes: Long): String {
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

    /** Length of a video: 0:07, 1:05, 12:34, 1:02:03. Rounded down to the second. */
    fun duration(millis: Long): String {
        val total = (millis / 1000).coerceAtLeast(0)
        val hours = total / 3600
        val minutes = total % 3600 / 60
        val seconds = (total % 60).toString().padStart(2, '0')
        return if (hours > 0) "$hours:${minutes.toString().padStart(2, '0')}:$seconds" else "$minutes:$seconds"
    }

    /** "Dezembro de 2026". */
    fun monthYear(month: YearMonth): String = month.format(monthYearFormat).capitalized()

    /** "Dezembro", for lists already grouped under their year. */
    fun monthName(month: YearMonth): String = month.format(monthFormat).capitalized()

    /** "8 de dezembro · segunda-feira". */
    fun day(date: LocalDate): String = date.format(dayFormat)

    private fun String.capitalized() = replaceFirstChar { it.titlecase(locale) }
}
