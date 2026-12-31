package com.airmesh.tools

import com.airmesh.agents.Deed
import com.airmesh.agents.ToolException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * What a word means, from Wiktionary, the dictionary that everybody writes: free, and without an account. All it
 * gets to know is the word.
 *
 * Whoever asks in Greek is answered from the Greek one, which explains the words of other languages in Greek as
 * well. Whoever asks in English is answered from the English one, which does the same the other way round.
 */
class Dictionary(private val web: Web) : Sense() {
    override val name = "dictionary"
    override val title = "Dictionary" to "Λεξικό"
    override val about = "what a word means, from a dictionary. Give the word."
    override val shown = listOf("What does serendipity mean?" to "serendipity", "Τι σημαίνει η λέξη ευδαιμονία;" to "ευδαιμονία")
    override val online = true

    override fun ready(): Boolean = web.open()

    override val hints = beginnings("τι σημαινει|τι θα πει|τι παει να πει|σημασια τησ|εννοια τησ|ορισμοσ τησ|λεξικο|what does|meaning of|definition of|define(?![\\p{L}])|dictionary")

    /** A task for a dictionary is a question about one word, and nothing else. */
    override fun fits(task: String): Boolean = word(task) != null

    override suspend fun certain(task: String): Boolean = true

    override suspend fun use(input: String): String {
        val word = word(input)
        // The language of whoever asks, and not that of the word: an English word is asked about in Greek as well.
        val greek = isGreek(if (word == null) input else input.replace(word, " "))
        word ?: return aside(greek, "Which word? Ask me like this: what does serendipity mean?", "Ποια λέξη; Ρώτα με έτσι: τι σημαίνει η λέξη ευδαιμονία;")
        // The word as it is written, and as dictionaries list it: small.
        val forms = listOf(word, word.lowercase()).distinct()
        var source = say(greek, "From Wiktionary.", "Από το Βικιλεξικό.")
        val entry = if (!greek) {
            forms.firstNotNullOfOrNull { inEnglish(it) }
        } else {
            forms.firstNotNullOfOrNull { inGreek(it) } ?: sought(word)
                // A word of another language that the Greek one does not have is at least explained in English.
                ?: forms.takeIf { !isGreek(word) }?.firstNotNullOfOrNull { inEnglish(it) }?.also { source = "Από το αγγλικό Βικιλεξικό." }
        } ?: throw ToolException(Deed.Outcome.NOTHING, "The dictionary has no entry for \"$word\".")
        return buildString {
            // The word that the one asked about is a form of, and not the word itself: that is said, before what it means.
            if (flat(entry.word) != flat(word)) append("Το «$word» δεν έχει δικό του λήμμα. Το πιο κοντινό είναι το «${entry.word}»:\n")
            entry.kinds.forEach { (kind, meanings) ->
                append(entry.word)
                if (kind.isNotBlank()) append(" (${kind.lowercase()})")
                append(":\n")
                meanings.forEachIndexed { index, meaning -> append("${index + 1}. $meaning\n") }
            }
            append(source)
        }
    }

    /** A word as a dictionary lists it, and what it means as each part of speech. */
    internal class Entry(val word: String, val kinds: List<Pair<String, List<String>>>)

    /** The entry of the Greek dictionary for [word], written exactly so. */
    private suspend fun inGreek(word: String): Entry? = page("$GREEK&titles=${Web.asked(word)}")?.let { (title, text) -> entry(title, text) }

    /**
     * The entry for a word that is not listed the way it was written. The dictionary is asked to look for it, and
     * what it finds counts where it is the same word, letter by letter: written without its accent, mostly. Or where
     * it is the word that the one asked about is a form of, as "τρέχω" is for "τρέχει", which has no page of its own.
     */
    private suspend fun sought(word: String): Entry? =
        page("$GREEK&generator=search&gsrlimit=1&gsrsearch=${Web.asked(word)}")?.takeIf { (title, _) -> title != word && (flat(title) == flat(word) || akin(word, title)) }
            ?.let { (title, text) -> entry(title, text) }

    /** The first page that the Greek dictionary answers with, by its name and what it says. */
    private suspend fun page(asked: String): Pair<String, String>? {
        val page = try {
            Json.read(web.read(asked, most = 200_000).text).of("query").of("pages").items().firstOrNull()
        } catch (e: ToolException) {
            if (e.outcome != Deed.Outcome.NOTHING) throw e
            null
        }
        val title = page.of("title").word() ?: return null
        return page.of("extract").word()?.let { title to it }
    }

    /** The same of the English dictionary, whose answer is a list of meanings by language and by part of speech. */
    private suspend fun inEnglish(word: String): Entry? {
        val found = try {
            Json.read(web.read("https://en.wiktionary.org/api/rest_v1/page/definition/${Web.asked(word).replace("+", "%20")}", most = 200_000).text)
        } catch (e: ToolException) {
            if (e.outcome != Deed.Outcome.NOTHING) throw e
            return null
        }
        // By language: English first, and otherwise the language that the word is of.
        val entries = found.of("en").items().ifEmpty { (found as? Map<*, *>)?.values?.firstOrNull().items() }
        val kinds = entries.mapNotNull { entry ->
            val meanings = entry.of("definitions").items().mapNotNull { it.of("definition").word()?.let { html -> Html.plain(html) }?.takeIf { text -> text.length > 1 } }
            if (meanings.isEmpty()) null else entry.of("partOfSpeech").word().orEmpty() to meanings.take(MEANINGS).map { clipped(it, LENGTH) }
        }
        return kinds.take(KINDS).takeIf { it.isNotEmpty() }?.let { Entry(word, it) }
    }

    internal companion object {
        private const val MEANINGS = 4
        private const val KINDS = 3
        private const val WORDS = 2
        private const val LONGEST = 40
        private const val LENGTH = 240
        // The page as it is laid out, and not as plain text: only its lists tell a meaning from an example below it.
        private const val GREEK = "https://el.wiktionary.org/w/api.php?action=query&prop=extracts&redirects=1&format=json&formatversion=2"

        private const val NOUN = "η λεξη |ο οροσ |η φραση |η εκφραση |το ρημα |το επιθετο |το ονομα "
        private const val OF_NOUN = "τησ λεξησ |του ορου |τησ φρασησ |τησ εκφρασησ |του ρηματοσ |του επιθετου "
        private const val WORD = "the word |the term |the phrase |the expression |the verb "
        private val asking = listOf(
            Regex("(?iu)^(?:και |πεσ μου |ξερεισ |μπορεισ να μου πεισ )?τι σημαινει (?:$NOUN|το |η |ο |τα |οι )?(.+)$"),
            // What somebody will say is asked with the same words: only a word that is called one is looked up.
            Regex("(?iu)^(?:και |πεσ μου |ξερεισ )?τι (?:θα πει|παει να πει) (?:$NOUN)?(.+)$"),
            // What something is good for is its "meaning" in Greek as well: again, only what is called a word.
            Regex("(?iu)^(?:ποια ειναι |ποιοσ ειναι |πεσ μου |δωσε μου )?(?:η |τη[ν]? |ο |το[ν]? )?(?:σημασια|εννοια|ορισμο[σ]?) (?:$OF_NOUN)(.+)$"),
            Regex("(?iu)^(?:λεξικο|dictionary): ?(.+)$"),
            Regex("(?iu)^what does (?:$WORD)?(.+) mean$"),
            Regex("(?iu)^what(?: is|'s) the (?:meaning|definition) of (?:$WORD)?(.+)$"),
            Regex("(?iu)^(?:the )?(?:meaning|definition) of (?:$WORD)?(.+)$"),
            Regex("(?iu)^define (?:$WORD)?(.+)$"),
        )

        /** In which language a word is to be explained, which whoever asks in that language need not say. */
        private val inWords = Regex("(?iu) (?:στα ελληνικα|στην ελληνικη|σε απλα ελληνικα|in english|in plain english)$")

        /** What stands for something else, or begins a sentence and not a word. */
        private val small = Regex(
            "(?iu)αυτο|αυτη|αυτοσ|αυτα|εκεινο|τουτο|που|οτι|πωσ|να|για|με|σε|και|μου|σου|του|τησ|μασ|σασ|οταν|αν|εδω|ολα|κατι|τιποτα|ζωη|ζωησ|λεξη|" +
                "ο|η|το|οι|τα|τον|την|τη|τουσ|τισ|των|ενα|ενασ|μια|στο|στη|στην|στον|" +
                "it|this|that|these|those|to|when|if|my|your|his|her|our|their|i|you|we|they|me|all|everything|anything|something|life|word|the|a|an|in|on|for|of",
        )

        /** The parts of an entry that are not a meaning. */
        private val other = beginnings(
            "ετυμολογ|προφορ|αναφορ|πηγεσ|πηγη|σημειωσ|συνδεσμ|δειτε|βλεπε|βιβλιογραφ|κλιση|συγγενικ|συνωνυμ|αντιθετ|αντωνυμ|μεταφρασ|εκφρασεισ|παραγωγ|συνθετ|πολυλεκτικ|παροιμι|" +
                "αλλεσ μορφεσ|αλλεσ γραφεσ|αλλη γραφη|συμφραστικ|ομορριζ|υπωνυμ|υπερωνυμ|ταυτοσημ|μεταγραφ|συλλαβισμ|υποκοριστικ|μεγεθυντικ|διαλεκτικ|απογον",
        )

        /** A part of speech begins with the word itself, in bold and in a paragraph of its own, before anything is listed. */
        private val headed = Regex("(?is)^\\s*<p\\b[^>]*>(?:(?!</p\\b).)*?<b\\b")

        /** How many letters two forms of a word begin alike with at the least, and how many the one that is listed ends with besides. */
        private const val STEM = 3
        private const val ENDING = 2

        /** And how many the one that was asked about may end with: "-ουμε", "-ονται". */
        private const val INFLECTED = 5

        /**
         * Whether [listed] may be the word that [asked] is a form of: they begin alike, almost as far as the shorter of
         * them goes, and differ in how they end. Greek words are told apart by their endings, and listed by one of them.
         */
        fun akin(asked: String, listed: String): Boolean {
            val form = flat(asked)
            val entry = flat(listed)
            if (' ' in form || ' ' in entry) return false
            val alike = form.commonPrefixWith(entry).length
            return alike >= maxOf(STEM, minOf(form.length, entry.length) - ENDING) && entry.length - alike <= ENDING && form.length - alike <= INFLECTED
        }
        private val heading = Regex("(?is)<h([2-6])\\b[^>]*>(.*?)</h\\1\\s*>")
        private val numbered = Regex("(?i)<ol\\b[^>]*>")
        private val bulleted = Regex("(?i)<ul\\b[^>]*>")
        private val lists = Regex("(?i)<(/?)(ol|ul|dl|li)\\b[^>]*>")
        private val edited = Regex("\\[[^\\]]*\\]")
        private val spaces = Regex("\\s+")

        /** The word that [task] asks about, as it writes it, where it asks about one. */
        fun word(task: String): String? {
            val read = Flat(task.trim().trimEnd(';', '?', '.', '!', ' '))
            val found = asking.firstNotNullOfOrNull { it.find(read.flat) } ?: return null
            var range = found.groups[1]!!.range
            inWords.find(read.flat.substring(range.first, range.last + 1))?.let { range = range.first until range.first + it.range.first }
            val word = read.cut(range).trim().trim('"', '\'', '«', '»', '“', '”', '‘', '’').trim()
            val parts = word.split(' ').filter { it.isNotEmpty() }
            // One word, or a saying of two. Not what stands for something that was said before: "what does it mean".
            if (parts.isEmpty() || parts.size > WORDS || word.length > LONGEST || word.any { it.isDigit() } || parts.any { small.matches(flat(it)) }) return null
            return word
        }

        /**
         * What a page of the Greek dictionary says a word means, read off the page as it is laid out: below each part
         * of speech of the first language that the page has the word in, the numbered list of its meanings. What stands
         * further in below a meaning is none: an example, a quotation, a pointer to somewhere else. In plain text those
         * are lines like the meanings themselves, and "run and call an ambulance!" was listed as what running means.
         */
        fun entry(title: String, html: String): Entry? {
            val heads = heading.findAll(html).map { Triple(it.range, it.groupValues[1].toInt(), Html.plain(it.groupValues[2]).replace(edited, "").replace(spaces, " ").trim()) }.toList()
            val kinds = ArrayList<Pair<String, List<String>>>()
            var languages = 0
            for ((index, head) in heads.withIndex()) {
                val (range, level, name) = head
                if (level == 2 && ++languages > 1) break
                // A part of speech stands one or two steps below its language: two where a word has more than one origin.
                if (level !in 3..4 || name.isEmpty() || other.containsMatchIn(flat(name))) continue
                val meanings = listed(html.substring(range.last + 1, heads.getOrNull(index + 1)?.first?.first ?: html.length))
                if (meanings.isNotEmpty()) kinds += name to meanings.take(MEANINGS).map { clipped(it, LENGTH) }
            }
            return kinds.take(KINDS).takeIf { it.isNotEmpty() }?.let { Entry(title, it) }
        }

        /**
         * The lines of the first numbered list in [html], each without the lists that stand further in below it. Where
         * none is numbered, those of the first list that is not, below the word itself: many pages list what a word
         * means so, and the page of a form of a word says in one such line which form it is, and of which word. Other
         * lists of that kind are the diminutives of a word, or other ways to write it, and those begin with no word.
         */
        private fun listed(html: String): List<String> {
            val opening = numbered.find(html) ?: bulleted.find(html)?.takeIf { headed.containsMatchIn(html.substring(0, it.range.first)) } ?: return emptyList()
            val items = ArrayList<StringBuilder>()
            var inside = 0
            var at = opening.range.last + 1
            for (tag in lists.findAll(html, at)) {
                if (inside == 0) items.lastOrNull()?.append(html, at, tag.range.first)
                at = tag.range.last + 1
                val closes = tag.groupValues[1].isNotEmpty()
                when (tag.groupValues[2].lowercase()) {
                    "li" -> if (!closes && inside == 0) items += StringBuilder()
                    else -> if (!closes) inside++ else if (inside == 0) break else inside--
                }
            }
            return items.map { Html.plain(it.toString()).replace(spaces, " ").trim().trimEnd(':', ';', ',').trim() }.filter { it.length > 1 }
        }
    }
}

/**
 * What happened on a day of the year, in other years: from Wikipedia, free and without an account. All it gets to
 * know is the day.
 *
 * In Greek from the page that the Greek encyclopedia keeps for every day of the year, which also lists who was born
 * and who died on it. In English from the events that the English one chooses for the day.
 */
class OnThisDay(private val web: Web, private val clock: () -> Instant = Instant::now, private val zone: () -> ZoneId = ZoneId::systemDefault) : Sense() {
    override val name = "onthisday"
    override val title = "On this day" to "Σαν σήμερα"
    override val about = "what happened on this day of the year in history, or on another day of the year. Give the day, or nothing for today."
    override val shown = listOf("What happened on this day in history?" to "today", "Τι έγινε σαν σήμερα;" to "σήμερα")
    override val online = true

    // No model knows what happened on each day of the year: without a way to the encyclopedia, that is said.
    override val live = true

    override fun ready(): Boolean = web.open()

    override val hints = beginnings(
        "σαν σημερα|σαν αυριο|σαν χθεσ|σαν χτεσ|σαν τισ (?=[0-9])|σαν τη[ν]? (?=[0-9])|on this day(?= in history| in [0-9]|[\\s?.!]*$)|this day in history|today in history|tomorrow in history|" +
            "this date in history|happened on this day|happened on this date",
    )
    private val born = beginnings("γεννηθηκ|γεννησ|born|births?(?![\\p{L}])")
    private val died = beginnings("πεθαν|θανατ|died|deaths?(?![\\p{L}])")
    private val more = beginnings(
        "εγινε|εγιναν|συνεβη|συνεβησαν|ιστορι|γεγονοτ|παλια|χρονια|διασημ|γνωστ|σημαντικ|ανθρωπ|προσωπ|happen|history|historic|events?(?![\\p{L}])|years ago|past(?![\\p{L}])|famous|important|notable|people",
    )
    override val terms: List<Regex> get() = listOf(more, born, died, Days.vocabulary)

    /** Not what its owner did a year ago, which is in their calendar. And who was born or died, only the Greek page lists. */
    override fun fits(task: String): Boolean =
        flat(task).let { hints.containsMatchIn(it) && !mine(it) && loose(task) && (isGreek(task) || !(born.containsMatchIn(it) || died.containsMatchIn(it))) }

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val flat = flat(input)
        val today = clock().atZone(zone()).toLocalDate()
        val day = Days.find(input, today, past = true)?.takeIf { it.single }?.from ?: Days.find(input, today)?.takeIf { it.single }?.from ?: today
        val named = Days.day(day, greek, day).substringAfter(' ')
        val kind = when {
            greek && born.containsMatchIn(flat) -> Kind.BORN
            greek && died.containsMatchIn(flat) -> Kind.DIED
            else -> Kind.HAPPENED
        }
        val listed = (if (greek) inGreek(day, kind) else emptyList()).ifEmpty { if (kind == Kind.HAPPENED) inEnglish(day) else emptyList() }
        if (listed.isEmpty()) throw ToolException(Deed.Outcome.NOTHING, "The encyclopedia lists nothing of that kind for ${Days.day(day, false, day).substringAfter(' ')}.")
        // A year that the task names: what is listed for it, and all of it.
        val year = years.find(flat)?.value
        val ofYear = year?.let { wanted -> listed.filter { it.first.substringBefore(' ') == wanted } }.orEmpty()
        // Otherwise a few, from the oldest to the newest: evenly out of all that are listed.
        val chosen = when {
            ofYear.isNotEmpty() -> ofYear.take(MOST)
            listed.size <= MOST -> listed
            else -> (0 until MOST).map { listed[it * (listed.size - 1) / (MOST - 1)] }
        }
        val head = when (kind) {
            Kind.BORN -> if (day == today) "Γεννήθηκαν σαν σήμερα, $named:" else "Γεννήσεις, $named:"
            Kind.DIED -> if (day == today) "Πέθαναν σαν σήμερα, $named:" else "Θάνατοι, $named:"
            Kind.HAPPENED -> if (day == today) say(greek, "On this day, $named:", "Σαν σήμερα, $named:") else say(greek, "$named in history:", "$named στην ιστορία:")
        }
        return listOfNotNull(
            year?.takeIf { ofYear.isEmpty() }?.let { say(greek, "Nothing is listed for $it. From other years:", "Για το $it δεν γράφει κάτι. Από άλλες χρονιές:") },
            head,
            chosen.joinToString("\n") { (year, what) -> "- $year: $what" },
            say(greek, "From Wikipedia.", "Από τη Βικιπαίδεια."),
        ).joinToString("\n")
    }

    private enum class Kind(val heading: String) { HAPPENED("γεγονοτ"), BORN("γεννησ"), DIED("θανατ") }

    /** What the page of the Greek encyclopedia about the [day] lists of one [kind], by year. */
    private suspend fun inGreek(day: LocalDate, kind: Kind): List<Pair<String, String>> {
        val title = Days.day(day, true, day).substringAfter(' ')
        val text = try {
            Json.read(
                web.read("https://el.wikipedia.org/w/api.php?action=query&prop=extracts&explaintext=1&redirects=1&format=json&formatversion=2&titles=${Web.asked(title.replace(' ', '_'))}", most = 400_000).text,
            ).of("query").of("pages").items().firstOrNull().of("extract").word()
        } catch (e: ToolException) {
            // Without a way to it nothing is to be had. Whatever else goes wrong there, the English one may still answer.
            if (e.outcome == Deed.Outcome.OFFLINE) throw e
            null
        } ?: return emptyList()
        return listed(text, kind.heading)
    }

    /** What the English encyclopedia chose for the [day], from the oldest to the newest. */
    private val stranded = Regex("\\s+([,.;:])")

    private suspend fun inEnglish(day: LocalDate): List<Pair<String, String>> {
        val month = day.monthValue.toString().padStart(2, '0')
        val date = day.dayOfMonth.toString().padStart(2, '0')
        return Json.read(web.read("https://en.wikipedia.org/api/rest_v1/feed/onthisday/selected/$month/$date", most = Web.MOST).text).of("selected").items()
            .mapNotNull { event ->
                val year = event.of("year").number()?.toInt() ?: return@mapNotNull null
                // A name that the encyclopedia links to is followed by a space there, also in front of a comma: "Ottawa , then".
                val text = event.of("text").word()?.replace(stranded, "$1")?.trim() ?: return@mapNotNull null
                year to clipped(text, LENGTH)
            }
            .sortedBy { it.first }
            .map { (year, text) -> (if (year < 0) "${-year} BC" else year.toString()) to text }
    }

    internal companion object {
        private const val MOST = 7
        private const val SHORTEST = 8
        private const val LENGTH = 260

        /** A year in a task: three or four digits, which no day of a month has. */
        private val years = Regex("(?<![0-9:./-])(?:1[0-9]{3}|20[0-9]{2}|[1-9][0-9]{2})(?![0-9:./-])")
        private val heading = Regex("^(={2,5})\\s*(.+?)\\s*=+\\s*$")

        /** A line of such a page: the year, a dash or a colon, and what happened. */
        private val line = Regex("^(\\d{1,4})\\s*(π\\.\\s?Χ\\.)?\\s*[–—:-]\\s*(.+)$")

        /**
         * What a day's page lists below the heading that begins with [heading], read flat: a line for each, with its
         * year in front. Lines of several years, and what stands under other headings, are none of it.
         */
        fun listed(text: String, heading: String): List<Pair<String, String>> {
            val found = ArrayList<Pair<String, String>>()
            var reading = false
            for (row in text.lineSequence()) {
                val mark = this.heading.find(row)
                if (mark != null) {
                    if (mark.groupValues[1].length == 2) reading = flat(mark.groupValues[2]).startsWith(heading)
                    continue
                }
                if (!reading) continue
                val one = line.find(row.trim()) ?: continue
                val told = one.groupValues[3].trim()
                if (told.length >= SHORTEST) found += (one.groupValues[1] + if (one.groupValues[2].isNotBlank()) " π.Χ." else "") to clipped(told, LENGTH)
            }
            return found
        }
    }
}
