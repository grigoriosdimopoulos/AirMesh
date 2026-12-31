package com.airmesh.tools

import com.airmesh.agents.Tool

/**
 * The things that a task asks for, where it asks for more than one: "what do I have tomorrow, and
 * what will the weather be in Athens". Each of them may be for another tool, and a tool that reads
 * what it is asked in the words of the task reads the wrong town when it is given all of them.
 *
 * A task is only taken apart where something new is asked: after a comma, a full stop or an "and",
 * and in front of a word that begins a request. "Add milk and bread to the list" is one thing, and so
 * is everything that stands after a colon or in quotes, which is what a task is about and not what
 * it asks.
 */
internal object Clauses {
    /** More than this is a text and not a list of requests. */
    private const val MOST = 4

    /** Where one request may end: at a sign, or at an "and". */
    private val joint = Regex("(?iu)(?:[,;.!?·]+\\s+|\\s+(?=(?:και|κι|and)\\s)|\\s*&\\s*)(?:(?:και|κι|and)\\s+)?(?:(?:επισησ|ακομα|μετα|also|then),?\\s+)?")

    /** How somebody begins who wants something done. */
    private val bidding = Regex(
        "(?iu)(?:πεσ|πειτε|δειξε|βρεσ|ψαξε|ελεγξε|κοιτα|δωσε|υπολογισε|μετρησε|μεταφρασε|γραψε|στειλε|προσθεσε|βαλε|σβησε|βγαλε|θυμησου|θυμισε|σημειωσε|ριξε|διαλεξε|" +
            "ανοιξε|εξηγησε|περιγραψε|διαβασε|μετατρεψε|κανε|προτεινε|συνοψισε|αναλυσε|συγκρινε|σχολιασε|summari[sz]e|analy[sz]e|compare|work out|figure out|tell|show|find|search|look up|check|give|calculate|compute|count|translate|write|send|add|put|" +
            "remove|delete|remember|remind|note|roll|flip|pick|open|convert|explain|describe|read|make|set|suggest|recommend|let me know)(?![\\p{L}\\p{N}_])",
    )

    /** How somebody begins who asks. Part of what is to be remembered may begin like this as well, and stays with it. */
    private val asking = Regex(
        "(?iu)(?:τι|ποιοσ|ποια|ποιο|ποιοι|ποιεσ|ποιον|ποιουσ|ποιανου|ποτε|ποσο|ποση|ποσα|ποσοι|ποσεσ|ποσων|γιατι|εχω|εχει|εχουμε|ειναι|ειμαι|ειμαστε|υπαρχει|υπαρχουν|μπορω|" +
            // And what to do about what was asked before: "…and should I sell", "…and is it worth buying now".
            "αξιζει|συμφερει|πρεπει|χρειαζεται|μηπωσ|να|θα|" +
            "what|what's|which|who|who's|whom|whose|when|where|why|how|is|are|am|do|does|did|can|could|will|would|should|shall|must|have|has)(?![\\p{L}\\p{N}_])",
    )

    /**
     * What somebody has, told and not asked: "my mum has her birthday, what shall I get her". That is what the question
     * after it is about, and no question by itself: when her birthday is, nobody wants to hear.
     */
    private val telling = Regex("(?iu)^(?:(?:ο|η|οι|το|τα|my|our|the) )?(?:[\\p{L}'’]+ ){1,3}?(?:εχει|εχουν|has|have) (?!(?:ο|η|οι|το|τα) )(?:[\\p{L}'’]+ ?){1,4}$")
    private val questioning = Regex(
        "(?iu)(?<![\\p{L}])(?:τι|ποιοσ|ποια|ποιο|ποιοι|ποιεσ|ποιον|ποτε|ποσο|ποση|ποσα|ποσοι|ποσεσ|γιατι|εχω|εχουμε|ειχα|what|which|who|when|where|why|how|do|does|did|is|are|i|we)(?![\\p{L}])",
    )

    /** "Where" and "how" of Greek, which without their accent are "that": only the accent tells them apart. */
    private val accented = Regex("^(?:πού|πώς)(?![\\p{L}\\p{N}_])", RegexOption.IGNORE_CASE)
    private val quotes = Regex("«[^»]*»|“[^”]*”|\"[^\"]*\"")

    /** "There", of a place that was named before. Not "is there", which names none. */
    private val there = Regex(
        "(?iu)(?<![\\p{L}'’])(?:εκεί|εκει|(?<!(?:is|are|was|were|will|be) )there(?! (?:is|are|was|were|will|be|a|an|any|some|no|much|many|enough|anything|something)(?![\\p{L}])))(?![\\p{L}'’])",
    )

    /** A place as a task names it, with what stands in front of it: "in Tokyo". Names begin with a capital. */
    private val where = Regex(
        "(?<![\\p{L}])(?i:στον|στην|στη|στο|στα|στις|στους|σε|in|at|near)\\s+(?:(?i:the|τον|την|τη|το|τα|τις|τους)\\s+)?\\p{Lu}[\\p{L}'’.-]*(?:\\s+\\p{Lu}[\\p{L}'’.-]*){0,2}",
    )

    /** The same in front of a town that was written small. */
    private val leading = Regex("(?iu)(?<![\\p{L}])(?:στον|στην|στη|στο|στα|στις|στους|σε|in|at|near)\\s+(?:the\\s+)?$")

    /** How long or how far a way is, asked in few words that do not say which way. */
    private val length = Regex(
        "(?iu)^(?:σε |περιπου )?(?:ποση ωρα|ποσεσ ωρεσ|ποσο χρονο|ποσα χιλιομετρα|ποσα χλμ|ποσο μακρια|ποσο δρομο|ποση αποσταση|ποσο απεχει|how long|how far|how many (?:km|kilomet(?:er|re)s|miles|hours))" +
            "(?: (?:θελω|θελει|θελουμε|ειναι|κανω|κανει|κανουμε|χρειαζομαι|χρειαζεται|χρειαζομαστε|παιρνει|εχει|διαρκει|κραταει|θα|παρει|φτανω|φτανουμε|φτασω|φτασουμε|μου|μασ|χρειαστω|χρειαστει|περιπου|ο|η|το|δρομοσ|διαδρομη|" +
            "is|it|does|do|will|would|take|takes|i|we|need|me|us|the|that|trip|drive|way|away|about|there|to|get))*$",
    )

    /**
     * What [asked] asks about the way that [before] wants to be shown, saying which way that is: whoever is asked only
     * "and how long does it take" has not heard from where to where. Nothing where it asks something else.
     */
    private fun along(before: String, asked: String): String? {
        if (!length.matches(flat(asked))) return null
        val (from, to) = Navigate.ends(before) ?: return null
        val greek = isGreek(asked)
        return asked + (if (from.isEmpty()) "" else say(greek, " from $from", " από $from")) + say(greek, " to $to", " μέχρι $to")
    }

    /** The place that [text] names last, as it names it. */
    private fun place(text: String): String? {
        where.findAll(text).lastOrNull()?.let { return it.value.trimEnd('.', '-', '\'', '’') }
        val read = Flat(text)
        val named = Atlas.found(read.flat).lastOrNull()?.first ?: return null
        return leading.find(text.substring(0, read.place(named.first)))?.value.orEmpty() + read.cut(named)
    }

    /**
     * The things that [task] asks for, as the tools called [narrow] read them: what could be for one of them is a
     * thing even where it is said in small words, and what only says what to make of the thing before it is none.
     */
    fun of(task: String, narrow: List<Tool>): List<String> =
        of(task, { thing -> narrow.any { it.suits(thing) } }) { before, after -> Pondering.goesOn(before, after, narrow) }

    /**
     * The things that [task] asks for, as it writes them. One, for most tasks. A piece that says nothing by
     * itself is none: "tell me", "and what does it say". Whether a piece that is made of small words only is
     * [meant] for something all the same, like "where am I", whoever has the tools knows. And so do they know
     * whether one thing [goesOn] with the one before it: "…and work out rules from that" asks nothing new.
     */
    fun of(task: String, meant: (String) -> Boolean = { false }, goesOn: (String, String) -> Boolean = { _, _ -> false }): List<String> {
        val read = Flat(task)
        val flat = read.flat
        // What stands after a colon is what the task is about.
        val end = flat.indexOf(':').let { if (it < 0) flat.length else it }
        val quoted = quotes.findAll(flat).map { it.range }.toList()
        // Whoever has something remembered says what, and that may be a question.
        val keeping = bidden(flat)
        // And whoever has something written to somebody, or is to be reminded of something, says what in words of
        // their own: "tell Maria that I am late and that she should not wait". Only a new sentence is something new there.
        val carrying = Orders.carries(flat)
        val starts = ArrayList<Pair<Int, Int>>()
        joint.findAll(flat).forEach { match ->
            val next = match.range.last + 1
            if (match.range.first == 0 || next >= end || quoted.any { match.range.first in it }) return@forEach
            // Something that the phone is told to do is something new wherever it stands. In what is carried only in Greek,
            // which tells "πάρε" from "να πάρω": "remind me to buy bread and call the bank" is one reminder.
            val order = Orders.at(flat, next)
            val told = order != null && (!carrying || flat[order.words.last] in 'α'..'ω')
            if (carrying && !told && flat[match.range.first] !in ".;!?·") return@forEach
            val before = flat.substring(starts.lastOrNull()?.second ?: 0, match.range.first).trim()
            val background = flat[match.range.first] == ',' && telling.containsMatchIn(before) && !questioning.containsMatchIn(before) && !bidding.matchesAt(before, 0)
            // "Going by my calendar, when shall I go": what something is to be answered from is no thing by itself.
            val based = flat[match.range.first] == ',' && basis.containsMatchIn(before) && !questioning.containsMatchIn(basis.replace(before, " "))
            val begins = told || !based && (bidding.matchesAt(flat, next) || !keeping && !background && (asking.matchesAt(flat, next) || accented.containsMatchIn(read.text.substring(read.place(next)))))
            if (begins) starts += match.range.first to next
        }
        if (starts.isEmpty()) return listOf(task.trim())
        fun text(range: IntRange) = read.cut(range).trim().trim(',', ';', '.', '!', '?', '·').trim()
        fun empty(range: IntRange) = Rest.of(flat.substring(range.first, range.last + 1), emptyList()).isEmpty() && !meant(text(range))
        val parts = ArrayList<IntRange>()
        var from = 0
        (starts + (flat.length to flat.length)).forEach { (until, next) ->
            val part = from until until
            when {
                part.isEmpty() -> Unit
                // What says nothing by itself belongs to what stands before it: "…and tell me what it says". Unless it asks
                // how long the way is that stands before it.
                parts.isNotEmpty() && empty(part) && along(text(parts.last()), text(part)) == null -> parts[parts.size - 1] = parts.last().first..part.last
                else -> parts += part
            }
            from = next
        }
        // The first of them may say nothing by itself as well: "tell me, what…".
        if (parts.size >= 2 && empty(parts[0])) {
            parts[1] = parts[0].first..parts[1].last
            parts.removeAt(0)
        }
        // "…and what is the weather like there": a thing that is asked about a place which was named before it names it
        // from here on, because whoever is asked about it alone has not heard of the place. Where none was named, the
        // two stay one thing.
        val things = ArrayList<Pair<IntRange, String>>()
        parts.forEach { part ->
            val words = text(part)
            val last = things.lastOrNull()
            last?.let { along(it.second, words) }?.let { whole ->
                things += part to whole
                return@forEach
            }
            if (last == null || !there.containsMatchIn(words)) {
                things += part to words
                return@forEach
            }
            when (val place = place(read.text.substring(0, read.place(part.first)))) {
                null -> things[things.size - 1] = (last.first.first..part.last).let { it to text(it) }
                else -> things += part to there.replace(words) { place }
            }
        }
        // What only says what to make of the thing before it belongs to that thing.
        val whole = ArrayList<Pair<IntRange, String>>()
        things.forEach { thing ->
            val last = whole.lastOrNull()
            if (last != null && goesOn(last.second, thing.second)) whole[whole.size - 1] = (last.first.first..thing.first.last).let { it to text(it) } else whole += thing
        }
        return if (whole.size in 2..MOST) whole.map { it.second } else listOf(task.trim())
    }
}
