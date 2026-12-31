package com.airmesh.language

import com.airmesh.tools.Pocket
import com.airmesh.tools.Sense
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.text.Normalizer
import javax.xml.parsers.DocumentBuilderFactory

/** What the app says, in all of its languages. */
class TextsTest {
    private val folders = mapOf(Language.ENGLISH to "values", Language.GREEK to "values-el", Language.ANCIENT to "values-b+grc")

    /** By name, one entry for each item. The only texts that need no translation are marked as such. */
    private fun textsOf(language: Language): Map<String, List<String>> {
        val file = File("src/main/res/${folders.getValue(language)}/strings.xml")
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
        return List(root.childNodes.length) { root.childNodes.item(it) }.filterIsInstance<Element>()
            .filter { it.getAttribute("translatable") != "false" }
            .associate { element ->
                val items = element.getElementsByTagName("item")
                val texts = if (items.length == 0) listOf(element.textContent) else List(items.length) { items.item(it).textContent }
                "${element.tagName} ${element.getAttribute("name")}" to texts
            }
    }

    private val texts = Language.entries.associateWith(::textsOf)

    @Test
    fun `everything is said in every language`() {
        val expected = texts.getValue(Language.ENGLISH).keys
        for ((language, own) in texts) {
            assertEquals("$language", expected, own.keys)
            assertTrue("$language", own.values.flatten().none { it.isBlank() })
        }
        assertEquals("One name for each rank", 1, texts.values.map { it.getValue("string-array ranks").size }.distinct().size)
    }

    @Test
    fun `names and numbers have their place in every language`() {
        fun placesIn(text: String) = Regex("%\\d\\$[sd]").findAll(text).map { it.value }.toSortedSet().toList()
        for ((name, english) in texts.getValue(Language.ENGLISH)) for ((language, own) in texts) {
            for (text in own.getValue(name)) assertEquals("$language $name", placesIn(english.last()), placesIn(text))
            assertTrue("$language $name", own.getValue(name).none { Regex("%(?!\\d\\$[sd])").containsMatchIn(it) })
        }
    }

    /**
     * An agent that may not use a tool says which one is switched off, and its owner looks for that name on
     * the sheet with the switches. So the two are the same name, in the language of whoever asked.
     */
    @Test
    fun `a tool that is switched off is called what its switch is called`() {
        val tools = Pocket().hands().filterIsInstance<Sense>()
        assertTrue("${tools.size} tools", tools.size >= 37)
        for (tool in tools) {
            assertEquals(tool.name, texts.getValue(Language.ENGLISH).getValue("string tool_${tool.name}").single(), tool.title.first)
            assertEquals(tool.name, texts.getValue(Language.GREEK).getValue("string tool_${tool.name}").single(), tool.title.second)
            assertTrue(tool.name, "\"${tool.title.first}\"" in tool.closed(false) && "«${tool.title.second}»" in tool.closed(true))
        }
    }

    /** The name of the app sounds like somebody, and that is as far as it goes. */
    @Test
    fun `nobody says who the messenger is`() {
        fun plain(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()
        val names = Regex("ερμη|ερμου|hermes|mercur|μερκουρ")
        for ((language, own) in texts) for ((name, texts) in own) for (text in texts) {
            assertTrue("$language $name: $text", !names.containsMatchIn(plain(text)))
        }
    }

    /** Android would take a letter that is missing from another font, which looks out of place. */
    @Test
    fun `the fonts have all the letters`() {
        val display = listOf("display_medium", "display_semibold")
        val fonts = mapOf(
            Language.ENGLISH to display + listOf("body_regular", "body_medium", "body_semibold"),
            Language.GREEK to display + listOf("body_regular", "body_medium", "body_semibold"),
            Language.ANCIENT to display + listOf("ancient_regular", "ancient_bold"),
        )
        for ((language, names) in fonts) {
            val letters = (texts.getValue(language).values.flatten().joinToString("") + language.ownName)
                .replace("\\n", "").filterNot { it.isWhitespace() || it == '\\' }.toSortedSet()
            for (name in names) {
                val font = FontFile(name)
                assertEquals("$language $name", emptyList<Char>(), letters.filterNot(font::has))
            }
        }
    }

    /** Java can look into fonts. Android has no such class, so it takes a detour to get there. */
    private class FontFile(name: String) {
        private val type = Class.forName("java.awt.Font")
        private val font = type.getMethod("createFont", Int::class.java, File::class.java).invoke(null, 0, File("src/main/res/font/$name.ttf"))
        private val canDisplay = type.getMethod("canDisplay", Char::class.java)

        fun has(letter: Char) = canDisplay.invoke(font, letter) as Boolean
    }
}
