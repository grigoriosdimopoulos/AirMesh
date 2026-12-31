package com.airmesh.tools

import com.airmesh.agents.Aside
import com.airmesh.agents.Deed
import com.airmesh.agents.ToolException
import java.text.Normalizer

/**
 * What services answer in, read with nothing but what the language has. The app brings no library for
 * it: a phone app that is installed from a file should be small, and this is all it needs.
 */
internal object Json {
    /**
     * [text] as maps with words as keys, lists, words, numbers, true, false and null.
     *
     * @throws ToolException when it is something else
     */
    fun read(text: String): Any? = Reader(text).whole()

    private class Reader(private val text: String) {
        private var at = 0

        fun whole(): Any? {
            val value = value(0)
            space()
            if (at != text.length) bad()
            return value
        }

        private fun bad(): Nothing = throw ToolException(Deed.Outcome.FAILED, "The answer could not be read.")

        private fun space() {
            while (at < text.length && text[at].isWhitespace()) at++
        }

        private fun peek(): Char = if (at < text.length) text[at] else bad()

        private fun value(depth: Int): Any? {
            // Nothing that is worth reading is nested this deep, and something else might be.
            if (depth > 64) bad()
            space()
            return when (peek()) {
                '{' -> {
                    at++
                    val map = LinkedHashMap<String, Any?>()
                    space()
                    if (peek() == '}') {
                        at++
                        return map
                    }
                    while (true) {
                        space()
                        val key = string()
                        space()
                        if (peek() != ':') bad()
                        at++
                        map[key] = value(depth + 1)
                        space()
                        when (peek()) {
                            ',' -> at++
                            '}' -> {
                                at++
                                return map
                            }
                            else -> bad()
                        }
                    }
                    @Suppress("UNREACHABLE_CODE")
                    map
                }
                '[' -> {
                    at++
                    val list = ArrayList<Any?>()
                    space()
                    if (peek() == ']') {
                        at++
                        return list
                    }
                    while (true) {
                        list += value(depth + 1)
                        space()
                        when (peek()) {
                            ',' -> at++
                            ']' -> {
                                at++
                                return list
                            }
                            else -> bad()
                        }
                    }
                    @Suppress("UNREACHABLE_CODE")
                    list
                }
                '"' -> string()
                't' -> word("true", true)
                'f' -> word("false", false)
                'n' -> word("null", null)
                else -> number()
            }
        }

        private fun word(word: String, value: Any?): Any? {
            if (!text.startsWith(word, at)) bad()
            at += word.length
            return value
        }

        private fun number(): Double {
            val start = at
            while (at < text.length && (text[at].isDigit() || text[at] in "+-.eE")) at++
            return text.substring(start, at).toDoubleOrNull() ?: bad()
        }

        private fun string(): String {
            if (peek() != '"') bad()
            at++
            val out = StringBuilder()
            while (true) {
                val char = peek()
                at++
                when (char) {
                    '"' -> return out.toString()
                    '\\' -> {
                        val escaped = peek()
                        at++
                        when (escaped) {
                            'n' -> out.append('\n')
                            't' -> out.append('\t')
                            'r' -> out.append('\r')
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'u' -> {
                                if (at + 4 > text.length) bad()
                                out.append(text.substring(at, at + 4).toIntOrNull(16)?.toChar() ?: bad())
                                at += 4
                            }
                            else -> out.append(escaped)
                        }
                    }
                    else -> out.append(char)
                }
            }
        }
    }
}

/** What is under [key], when this is a map that has it. */
internal fun Any?.of(key: String): Any? = (this as? Map<*, *>)?.get(key)

internal fun Any?.items(): List<Any?> = this as? List<Any?> ?: emptyList()

internal fun Any?.word(): String? = (this as? String)?.takeIf { it.isNotBlank() }

internal fun Any?.number(): Double? = this as? Double

/** Pages of the internet as text that a small model can read. */
internal object Html {
    private const val FLAGS = "(?is)"

    /**
     * The rest of a mark after its name, to where it closes. What a mark gives a value to can hold
     * anything between its quotes, also the sign that closes marks: encyclopedias keep whole tables
     * there. Nothing in it is tried a second way and it is read in as few steps as it has values, so
     * that no page takes long or more memory than a phone gives, however it is written.
     */
    private const val REST = "(?:[^>=]++|=\\s*+(?:\"[^\"]*+\"|'[^']*+'|[^\\s>]*+))*+>"

    /** What nobody reads: programs, looks, and what a page has around what it is about. */
    private val unread = Regex("$FLAGS<(script|style|noscript|svg|template|iframe|head|nav|footer|aside|form|button|select|figure)\\b$REST.*?</\\1\\s*>")
    private val comment = Regex("$FLAGS<!--.*?-->")

    /** A program or a look that does not say where it ends is one to the end of the page. */
    private val open = Regex("$FLAGS<(script|style)\\b$REST.*")
    private val title = Regex("$FLAGS<title\\b$REST(.*?)</title\\s*>")
    private val article = Regex("$FLAGS<article\\b$REST(.*?)</article\\s*>")
    private val main = Regex("$FLAGS<main\\b$REST(.*?)</main\\s*>")
    private val body = Regex("$FLAGS<body\\b$REST(.*)")
    private val paragraph = Regex("$FLAGS<p\\b$REST(.*?)</p\\s*>")
    private val heading = Regex("$FLAGS<h[1-3]\\b$REST(.*?)</h[1-3]\\s*>")
    private val table = Regex("$FLAGS<table\\b$REST.*?</table\\s*>")
    private val item = Regex("(?i)<li\\b$REST")
    private val breaks = Regex("(?i)<br\\b$REST|</(p|div|li|h[1-6]|tr|section|article|title|blockquote|pre|ul|ol|table|dd|dt|header)\\s*>")
    private val tag = Regex("<[a-zA-Z/!?]$REST")

    /** What stands in the middle of a sentence, and of a word: a link, a word in bold. */
    private val inline = Regex("(?i)</?(a|b|i|u|em|strong|span|small|sup|sub|mark|abbr|cite|code|font|time|q|s|del|ins|bdi|bdo|wbr)\\b$REST")
    private val entity = Regex("&(#[0-9]{1,7}|#[xX][0-9a-fA-F]{1,6}|[a-zA-Z][a-zA-Z0-9]{1,10});")
    private val blank = Regex("[ \\t\\u00A0\\u200B\\u200C\\uFEFF]+")

    private val named = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ", "laquo" to "«", "raquo" to "»",
        "ndash" to "–", "mdash" to "—", "hellip" to "…", "euro" to "€", "pound" to "£", "copy" to "©", "reg" to "®", "deg" to "°",
        "middot" to "·", "bull" to "•", "rsquo" to "’", "lsquo" to "‘", "ldquo" to "“", "rdquo" to "”", "times" to "×", "trade" to "™",
        "shy" to "", "zwnj" to "", "zwj" to "", "ensp" to " ", "emsp" to " ", "thinsp" to " ", "minus" to "−", "plusmn" to "±",
        "frac12" to "½", "sect" to "§", "lsaquo" to "‹", "rsaquo" to "›", "sup2" to "²", "micro" to "µ",
    )

    /** What a page is called. */
    fun title(html: String): String = title.find(html)?.groupValues?.get(1)?.let { plain(it) }.orEmpty()

    /** [html] without its marks: the words of one piece of a page, on one line. */
    fun plain(html: String): String =
        blank.replace(decoded(tag.replace(inline.replace(html, ""), " ")).replace('\n', ' ').replace('\r', ' '), " ").trim()

    /**
     * What a page says. Where it marks what it is about, as most pages of newspapers and
     * encyclopedias do, it is that, and the whole of it otherwise.
     */
    fun text(html: String): String {
        val clean = open.replace(unread.replace(comment.replace(html, " "), " "), " ")
        val articles = article.findAll(clean).joinToString("\n") { it.groupValues[1] }
        if (lines(articles).length >= ENOUGH) return told(articles)
        val middle = main.find(clean)?.groupValues?.get(1).orEmpty()
        if (lines(middle).length >= ENOUGH) return told(middle)
        return told(body.find(clean)?.groupValues?.get(1) ?: clean)
    }

    /**
     * The words of [html] from where it gets to the point. Pages begin with what leads elsewhere:
     * menus, the same in other languages, tables of numbers. What a page tells begins with its first
     * sentences, and what stands above them is what it is called. Whoever reads only the beginning
     * of a page, as a small model does, has to begin there.
     */
    private fun told(html: String): String {
        val start = sentences(html)
        if (start <= 0) return lines(html)
        val before = html.substring(0, start)
        // What a page has in tables waits until it has said what it tells: whoever reads only its beginning
        // is to get sentences and not rows of numbers. A table with sentences in it is how old pages are laid out.
        val tables = ArrayList<String>()
        val telling = table.replace(html.substring(start)) { found ->
            if (paragraph.findAll(found.value).any { plain(it.groupValues[1]).length >= SENTENCE }) found.value else " ".also { tables += found.value }
        }
        val after = listOf(lines(telling), lines(tables.joinToString("\n"))).filter { it.isNotEmpty() }.joinToString("\n")
        // Where nearly everything stands above the sentences, as on the first page of a newspaper, that is the page.
        if (after.length * 4 < lines(before).length) return lines(html)
        val name = heading.findAll(before).lastOrNull() ?: return after
        // Who wrote it and when is worth a line. Lists of what else there is to read are not, and neither is a long text of any kind.
        val between = lines(before.substring(name.range.last + 1)).lines().filterNot { it.startsWith(ITEM) }.joinToString("\n").takeIf { it.length <= BYLINE }.orEmpty()
        return listOf(plain(name.groupValues[1]), between, after).filter { it.isNotEmpty() }.joinToString("\n")
    }

    /** Where the sentences of [html] begin: at the first paragraph that is some, with more close by. Below zero without any. */
    private fun sentences(html: String): Int {
        val all = paragraph.findAll(html).map { it.range.first to plain(it.groupValues[1]).length }.toList()
        val first = all.indices.firstOrNull { at ->
            all[at].second >= SENTENCE && all.subList(at, minOf(all.size, at + NEAR)).sumOf { if (it.second >= SENTENCE) it.second else 0 } >= PROSE
        }
        return first?.let { all[it].first } ?: -1
    }

    private fun lines(html: String): String {
        val marked = breaks.replace(item.replace(html.replace('\n', ' ').replace('\r', ' '), "\n$ITEM"), "\n")
        val text = decoded(tag.replace(inline.replace(marked, ""), " "))
        val out = ArrayList<String>()
        text.lineSequence().map { blank.replace(it, " ").trim() }.forEach { line ->
            // Menus say the same thing in two places, and a list without words is not worth a line.
            if (line.isNotEmpty() && line != "-" && line != out.lastOrNull()) out += line
        }
        return out.joinToString("\n")
    }

    /** With letters where a page has written their names. */
    fun decoded(text: String): String = entity.replace(text) { match ->
        val name = match.groupValues[1]
        when {
            name.startsWith("#x") || name.startsWith("#X") -> letter(name.drop(2).toIntOrNull(16))
            name.startsWith("#") -> letter(name.drop(1).toIntOrNull())
            else -> named[name]
        } ?: match.value
    }

    private fun letter(code: Int?): String? =
        code?.takeIf { Character.isValidCodePoint(it) && it != 0 && it !in 0xD800..0xDFFF }?.let { String(Character.toChars(it)) }

    /** What a line of a list begins with. */
    private const val ITEM = "- "

    /** So much text makes a piece of a page the piece that the page is about. */
    private const val ENOUGH = 400

    /** A paragraph of this length says something, and so much of that in paragraphs that follow each other is what a page tells. */
    private const val SENTENCE = 100
    private const val NEAR = 4
    private const val PROSE = 300
    private const val BYLINE = 200
}

/** News and search results as services hand them out to programs. */
internal object Feed {
    class Item(val title: String, val link: String, val text: String, val source: String, val date: String)

    private val item = Regex("(?is)<item\\b[^>]*>(.*?)</item\\s*>")

    fun items(xml: String, most: Int): List<Item> = item.findAll(xml).take(most).map { match ->
        val inside = match.groupValues[1]
        Item(piece(inside, "title"), piece(inside, "link"), piece(inside, "description"), piece(inside, "source"), piece(inside, "pubDate"))
    }.filter { it.title.isNotEmpty() }.toList()

    private fun piece(xml: String, name: String): String {
        val found = Regex("(?is)<$name\\b[^>]*>(.*?)</$name\\s*>").find(xml)?.groupValues?.get(1) ?: return ""
        val text = found.trim().removePrefix("<![CDATA[").removeSuffix("]]>")
        // What is in there is often a piece of a page, written with the names of its marks.
        return Html.plain(Html.decoded(text))
    }
}

/**
 * Any of [alternatives] as whole words, in capitals or not, in any alphabet.
 *
 * Android reads patterns with another program than the machines that the tests run on, and the two
 * agree on less than it seems. Where a word of letters that are not Latin ends, each of them decides
 * by itself, and the sign that makes one of them look at all alphabets is one that the other refuses
 * to read. Said like this, both read the same.
 */
internal fun wholeWords(alternatives: String): Regex = Regex("(?iu)(?<![\\p{L}\\p{N}_])(?:$alternatives)(?![\\p{L}\\p{N}_])")

/** Words without what makes the same word look different: accents and capitals. */
internal fun folded(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }.lowercase()

internal fun isGreek(text: String): Boolean = text.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.GREEK }

/**
 * [text] as flat as a word can be made: without accents, in small letters, and with one sigma. Greek
 * words change their ends with what they do in a sentence, so whoever looks for one looks for how it
 * begins: [beginnings].
 */
internal fun flat(text: String): String = folded(text).replace('ς', 'σ')

/**
 * Finds words by how they begin, in a text that is [flat]: of "ημερολογι" also "ημερολόγιό". What is
 * a word as a whole goes into [words]. See [wholeWords] for why this is said in so many signs.
 */
internal fun beginnings(alternatives: String, words: String = ""): Regex = Regex(
    "(?iu)(?<![\\p{L}\\p{N}_])(?:(?:$alternatives)" + (if (words.isEmpty()) "" else "|(?:$words)(?![\\p{L}\\p{N}_])") + ")",
)

/**
 * A text read [flat], which still knows where in the text every one of its letters stands: what is
 * found in the one can be cut out of the other, with its accents and its capitals.
 */
internal class Flat(val text: String) {
    private val places = ArrayList<Int>(text.length)

    val flat: String = buildString(text.length) {
        text.forEachIndexed { index, char ->
            flat(char.toString()).forEach {
                append(it)
                places += index
            }
        }
    }

    /** Where in the text the letter stands that is at [index] of what is flat. The end of the one is the end of the other. */
    fun place(index: Int): Int = if (index >= places.size) text.length else places[index]

    /** The text from where [range] of what is flat ends. */
    fun after(range: IntRange): String = text.substring(place(range.last + 1))

    /** The text that [range] of what is flat is made of. */
    fun cut(range: IntRange): String = if (range.isEmpty()) "" else text.substring(place(range.first), place(range.last + 1))

    /** The text with a [mark] in the place of what each of those [ranges] of what is flat is made of. */
    fun without(ranges: List<IntRange>, mark: Char): String {
        if (ranges.isEmpty()) return text
        val out = StringBuilder(text)
        ranges.sortedByDescending { it.first }.forEach { range -> out.replace(place(range.first), place(range.last + 1), mark.toString()) }
        return out.toString()
    }
}

/** Whichever of the two the language of whoever asked takes. */
internal fun say(greek: Boolean, english: String, inGreek: String): String = if (greek) inGreek else english

/**
 * Like [say], for what a tool says in place of a finding: what it has to be told first, or that there is nothing of
 * the kind. That is told as it is, and no model makes an answer of it: see [Aside].
 */
internal fun aside(greek: Boolean, english: String, inGreek: String): String = Aside.of(say(greek, english, inGreek))

/** [text] in [most] characters at most, cut at the end of a word. */
internal fun clipped(text: String, most: Int): String {
    if (text.length <= most) return text
    val cut = text.take(most - 1).trimEnd { it.isHighSurrogate() }
    val word = cut.indexOfLast { it.isWhitespace() }
    return (if (word >= cut.length * 2 / 3) cut.take(word) else cut).trimEnd { it.isWhitespace() || it in ",:;(-–" } + "…"
}
