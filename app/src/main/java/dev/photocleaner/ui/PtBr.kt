package dev.photocleaner.ui

import java.text.NumberFormat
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
    private val monthFormat = DateTimeFormatter.ofPattern("MMMM", locale)

    /** 11451 -> "11.451". */
    fun number(value: Int): String = NumberFormat.getIntegerInstance(locale).format(value)

    /** "Dezembro de 2026". */
    fun monthYear(month: YearMonth): String = month.format(monthYearFormat).capitalized()

    /** "Dezembro", for lists already grouped under their year. */
    fun monthName(month: YearMonth): String = month.format(monthFormat).capitalized()

    private fun String.capitalized() = replaceFirstChar { it.titlecase(locale) }
}
