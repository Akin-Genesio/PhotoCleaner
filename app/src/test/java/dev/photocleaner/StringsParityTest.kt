// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Keeps the translation complete, like the dashboard's `lingui:check`: English (`values/`, the default language) is the
 * source and the Portuguese file (`values-pt/`, used for any Portuguese) must have every string and plural, with the
 * same placeholders, and no empty text. Write new text in English first, then translate it in the same change.
 */
class StringsParityTest {

    private class Entry(val name: String, val texts: List<String>)

    private fun read(path: String): Map<String, Entry> {
        val file = File("src/main/res/$path")
        assertTrue("missing ${file.absolutePath}", file.isFile)
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val entries = LinkedHashMap<String, Entry>()
        val nodes = doc.documentElement.childNodes
        for (i in 0 until nodes.length) {
            val node = nodes.item(i)
            when (node.nodeName) {
                "string" -> {
                    val name = node.attributes.getNamedItem("name").nodeValue
                    entries[name] = Entry(name, listOf(node.textContent))
                }
                "plurals" -> {
                    val name = node.attributes.getNamedItem("name").nodeValue
                    val items = node.childNodes
                    val texts = (0 until items.length).map { items.item(it) }.filter { it.nodeName == "item" }.map { it.textContent }
                    entries[name] = Entry(name, texts)
                }
            }
        }
        return entries
    }

    private val english = read("values/strings.xml")
    private val portuguese = read("values-pt/strings.xml")

    /** `%1$s`, `%2$d`, `%s`, `%d` and `\n` in the order they appear. */
    private fun markers(text: String) = Regex("%(\\d+\\$)?[sd]|\\\\n").findAll(text).map { it.value }.toList().sorted()

    @Test
    fun `every English text has a Portuguese one, and no Portuguese text is left over`() {
        assertEquals("missing in Portuguese", emptyList<String>(), (english.keys - portuguese.keys).sorted())
        assertEquals("not in English", emptyList<String>(), (portuguese.keys - english.keys).sorted())
    }

    @Test
    fun `placeholders match, so a translation cannot lose or invent a value`() {
        val mismatched = portuguese.filter { (name, pt) ->
            val en = english[name] ?: return@filter false
            pt.texts.map(::markers).flatten().distinct().sorted() != en.texts.map(::markers).flatten().distinct().sorted()
        }.keys
        assertEquals("placeholders differ", emptyList<String>(), mismatched.sorted())
    }

    @Test
    fun `Portuguese texts are filled in and plurals have their one and other`() {
        val empty = (english + portuguese).filter { (_, entry) -> entry.texts.any { it.isBlank() } }.keys
        assertEquals("empty text", emptyList<String>(), empty.sorted())
        val shortPlurals = portuguese.filter { (name, entry) -> english[name]?.texts?.size?.let { it > 1 } == true && entry.texts.size != 2 }.keys
        assertEquals("plurals must have one and other", emptyList<String>(), shortPlurals.sorted())
    }

    @Test
    fun `a Portuguese text identical to the English one is on purpose`() {
        // Names of products and words that are the same in both languages; anything else is probably an untranslated copy.
        val allowed = setOf(
            "app_name", "category_whatsapp", "category_instagram", "category_screenshots", "category_downloads", "reviewer_level_master", "review_counter",
        )
        val untranslated = portuguese.filter { (name, pt) ->
            val en = english[name] ?: return@filter false
            name !in allowed && pt.texts == en.texts && pt.texts.any { text -> text.any { it.isLetter() } }
        }.keys
        assertEquals("same as English", emptyList<String>(), untranslated.sorted())
    }
}
