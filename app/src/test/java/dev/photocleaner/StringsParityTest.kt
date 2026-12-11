package dev.photocleaner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Keeps the translation complete, like the dashboard's `lingui:check`: Portuguese (`values/`) is the source and the
 * English file (`values-en/`) must have every string and plural, with the same placeholders, and no empty text.
 * Write new text in Portuguese first, then translate it in the same change.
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

    private val portuguese = read("values/strings.xml")
    private val english = read("values-en/strings.xml")

    /** `%1$s`, `%2$d`, `%s`, `%d` and `\n` in the order they appear. */
    private fun markers(text: String) = Regex("%(\\d+\\$)?[sd]|\\\\n").findAll(text).map { it.value }.toList().sorted()

    @Test
    fun `every Portuguese text has an English one, and no English text is left over`() {
        assertEquals("missing in English", emptyList<String>(), (portuguese.keys - english.keys).sorted())
        assertEquals("not in Portuguese", emptyList<String>(), (english.keys - portuguese.keys).sorted())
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
    fun `English texts are filled in and plurals have their one and other`() {
        val empty = english.filter { (_, entry) -> entry.texts.any { it.isBlank() } }.keys
        assertEquals("empty English text", emptyList<String>(), empty.sorted())
        val shortPlurals = english.filter { (name, entry) -> portuguese[name]?.texts?.size?.let { it > 1 } == true && entry.texts.size != 2 }.keys
        assertEquals("plurals must have one and other", emptyList<String>(), shortPlurals.sorted())
    }

    @Test
    fun `an English text identical to the Portuguese one is on purpose`() {
        // Names of products and words that are the same in both languages; anything else is probably an untranslated copy.
        val allowed = setOf(
            "app_name", "category_whatsapp", "category_instagram", "category_screenshots", "category_downloads",
        )
        val untranslated = portuguese.filter { (name, pt) ->
            val en = english[name] ?: return@filter false
            name !in allowed && pt.texts == en.texts && pt.texts.any { text -> text.any { it.isLetter() } }
        }.keys
        assertEquals("same as Portuguese", emptyList<String>(), untranslated.sorted())
    }
}
