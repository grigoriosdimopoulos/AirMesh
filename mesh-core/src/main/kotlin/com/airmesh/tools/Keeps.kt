package com.airmesh.tools

import com.airmesh.agents.Aside
import com.airmesh.agents.Deed
import com.airmesh.agents.ToolException
import java.time.Instant
import java.time.ZoneId

/** The words of a text that say what it is about, as they begin: Greek words end differently in every sentence. */
internal object Gist {
    private val word = Regex("[\\p{L}\\p{N}]+")

    /** Words that are in every sentence and say nothing about any. */
    private val common = (
        "ειναι ηταν εχω εχει εχουμε ειχα ειχε μου σου του τησ των μασ σασ τουσ στο στη στην στον στα στισ στουσ για που πωσ οτι και την τον τη το τα οι ενα μια ενασ απο με σε θα να τι " +
            "ποιοσ ποια ποιο ποιοι ποιεσ ποτε ποσο ποσα ποσεσ αυτο αυτη αυτοσ εκει εδω πει ειπα ειπεσ πεσ θυμασαι θυμησου ξερεισ σημειωση σημειωσεισ σημειωσα λιστα " +
            "the a an of to in on at for is are was were what which who when where did do does you me my tell told about that this it and or have has had i know remember note notes list"
        ).split(' ').toSet()

    /** How a word begins, with what its case does to its end cut off. */
    fun stem(word: String): String = if (word.length > 5) word.dropLast(2) else if (word.length == 5) word.dropLast(1) else word

    fun stems(text: String): Set<String> = word.findAll(flat(text)).map { it.value }.filter { it.length >= 3 && it !in common }.mapTo(LinkedHashSet()) { stem(it) }

    /** How many of [wanted] are words of [text], as they begin. */
    fun shared(wanted: Set<String>, text: String): Int {
        if (wanted.isEmpty()) return 0
        val words = word.findAll(flat(text)).map { it.value }.toList()
        return wanted.count { stem -> words.any { it.startsWith(stem) } }
    }
}

/**
 * What the owner of the phone tells the agent to remember, and what it tells them again when they ask.
 * It is written down on the phone, and nothing else knows of it.
 */
class Notes(
    private val jotter: Jotter,
    private val open: () -> Boolean = { true },
    private val clock: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : Sense() {
    override val name = "notes"
    override val title = "Notes" to "Σημειώσεις"
    override val about = "writes down what the owner of this phone wants remembered, and finds it again. Give what to remember, or what to look for."
    override val shown = listOf(
        "Remember that the bins are collected on Tuesdays." to "the bins are collected on Tuesdays",
        "Τι σου είχα πει για το πάρκινγκ;" to "πάρκινγκ",
    )
    override val personal = true

    override fun ready(): Boolean = open()

    override val hints = beginnings(
        "θυμησου|να θυμασαι|θυμασαι|κρατα σημειωση|κρατησε σημειωση|σημειωση|σημειωσεισ|σου ειχα πει|σου ειπα|τι σου εχω πει|" +
            "remember|make a note|take a note|note that|note down|my notes|what did i tell you|did i tell you|what have i told you|i told you",
        words = "σημειωσε|σημειωσεισ|ξεχνα|ξεχασε|forget",
    )

    /**
     * Also what was noted once and is asked about now, in other words than "remember". And not everything with
     * such a word in it: whoever cannot remember a password has noted nothing.
     */
    override fun fits(task: String): Boolean {
        val flat = flat(task)
        if (general(flat)) return false
        if (told.containsMatchIn(flat) || dropping.containsMatchIn(flat) || listing.containsMatchIn(flat)) return true
        if (hints.containsMatchIn(flat) && (mine(flat) || loose(task))) return true
        if (!open()) return false
        val wanted = Gist.stems(task)
        return wanted.size >= 2 && notes().any { Gist.shared(wanted, it.text) >= 2 } || misplaced(flat, wanted)
    }

    /** Whether somebody asks where they left something of theirs, and a note has the one word for it: "where did I park". */
    private fun misplaced(flat: String, wanted: Set<String>): Boolean =
        putting.containsMatchIn(flat) && wanted.size == 1 && wanted.single().length >= 4 && notes().any { Gist.shared(wanted, it.text) == 1 }

    /**
     * What the owner asks about what they said, which only the notes know; a note that is to go; and all of
     * them. What the notes might have something about, in whatever words, is for a model to say.
     */
    override suspend fun certain(task: String): Boolean = flat(task).let { flat ->
        told.containsMatchIn(flat) || dropping.containsMatchIn(flat) || listing.containsMatchIn(flat) && left(task, listing).isEmpty() ||
            // And what one note says all of, for whoever asks about what is theirs: where they left the car. What
            // the weather is in a town is not asked of a note that has both words in it.
            open() && Gist.stems(task).let { wanted -> mine(flat) && wanted.size >= 2 && notes().any { Gist.shared(wanted, it.text) == wanted.size } || misplaced(flat, wanted) }
    }
    override val terms = listOf(beginnings("ολεσ|ολα|εχω|γραμμεν|κρατησ|all|have|written|kept|saved"))

    /** What is to be remembered is a note, unless it is to go on a list, or into the calendar. */
    override fun keeps(flat: String): Boolean = !listed(flat) && !Orders.diary(flat)

    /** A note that was found is said as it was written, whatever else the answer says. */
    override fun says(answer: String, found: String, task: String): Boolean = !found.contains("\n- ")

    private fun notes(): List<Jot> = jotter.all().filter { it.list.isEmpty() }

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val read = Flat(input)
        val all = notes().sortedByDescending { it.at }
        fun quoted(text: String) = if (greek) "«$text»" else "\"$text\""
        fun listed(found: List<Jot>): String {
            val today = clock().atZone(zone()).toLocalDate()
            return found.joinToString("\n") { "- ${it.text} (${Days.brief(it.at.atZone(zone()).toLocalDate(), today, greek)})" }
        }

        // Only for whoever begins with it: a note does not go because somebody does not want to forget something.
        dropping.find(read.flat)?.let { match ->
            val wanted = Gist.stems(read.after(match.range))
            val meant = if (wanted.isEmpty()) emptyList() else all.filter { Gist.shared(wanted, it.text) >= minOf(2, wanted.size) }.take(MOST_FORGOTTEN)
            if (meant.isEmpty()) return aside(greek, "There is no note like that to forget.", "Δεν βρήκα τέτοια σημείωση για να τη σβήσω.")
            jotter.remove(meant.map { it.id })
            return aside(greek, "Forgotten: ", "Έσβησα τη σημείωση: ") + meant.joinToString("; ") { quoted(clipped(it.text, 120)) } + "."
        }
        if (listing.containsMatchIn(read.flat)) {
            if (all.isEmpty()) return aside(greek, "There are no notes yet.", "Δεν υπάρχει καμία σημείωση ακόμη.")
            return say(greek, "Your notes (${all.size}):", "Οι σημειώσεις σου (${all.size}):") + "\n" + listed(all.take(MOST_SHOWN))
        }
        // And only for whoever begins with it is something written: whoever cannot remember a word has nothing to be noted.
        val keeping = if (bidden(read.flat)) keeping.find(read.flat) else null
        if (keeping != null && !recalling.containsMatchIn(read.flat)) {
            val text = read.after(keeping.range).trim().trimStart(':', ',', '-', ' ').let { said.replace(it, "") }.trim().trim('"', '«', '»', '“', '”').trim()
                .let { if (it.count { char -> char == '.' } == 1) it.removeSuffix(".") else it }
            if (text.length < 3) throw ToolException(Deed.Outcome.REFUSED, "There is nothing to note in that.")
            val same = all.firstOrNull { flat(it.text) == flat(text) }
            if (same != null) return aside(greek, "That is noted already: ", "Το έχω ήδη σημειωμένο: ") + quoted(same.text) + "."
            if (all.size >= MOST_KEPT) {
                return aside(greek, "There are $MOST_KEPT notes already. Have some forgotten first.", "Υπάρχουν ήδη $MOST_KEPT σημειώσεις. Πες μου πρώτα να σβήσω μερικές.")
            }
            val kept = clipped(text, LONGEST)
            jotter.add("", kept, clock())
            return aside(greek, "Noted: ", "Το σημείωσα: ") + quoted(kept) + "."
        }

        // Everything else asks for what was noted.
        if (all.isEmpty()) return aside(greek, "There are no notes yet, so nothing was noted about this.", "Δεν υπάρχει καμία σημείωση ακόμη, άρα ούτε γι' αυτό.")
        val wanted = Gist.stems(input)
        val found = all.map { it to Gist.shared(wanted, it.text) }.filter { it.second > 0 }.sortedByDescending { it.second }
        val best = found.firstOrNull()?.second ?: 0
        val meant = found.filter { it.second >= maxOf(1, best - 1) }.map { it.first }.take(MOST_FOUND)
        if (meant.isEmpty()) {
            // With other words than it was noted in, perhaps. Where the notes are few, whoever answers reads them all.
            if (all.size <= FEW) return say(greek, "No note has these words. All your notes:", "Καμία σημείωση δεν έχει αυτές τις λέξεις. Όλες οι σημειώσεις σου:") + "\n" + listed(all)
            return aside(greek, "Nothing was noted about this. There are ${all.size} notes about other things.", "Δεν έχω σημείωση γι' αυτό. Υπάρχουν ${all.size} σημειώσεις για άλλα πράγματα.")
        }
        return say(greek, "From your notes:", "Από τις σημειώσεις σου:") + "\n" + listed(meant)
    }

    private companion object {
        const val LONGEST = 500
        const val MOST_KEPT = 300
        const val MOST_SHOWN = 20
        const val MOST_FOUND = 5
        const val FEW = 6
        const val MOST_FORGOTTEN = 3

        val keeping = beginnings(
            "θυμησου|να θυμασαι|θυμασαι οτι|κρατα σημειωση|κρατησε σημειωση|κρατησεισ σημειωση|γραψε στισ σημειωσεισ(?: μου)?|remember|please note|make a note|take a note|note down|note that|write down",
            words = "σημειωσε το|σημειωσε|σημειωσεισ",
        )

        /** What the owner once said, asked about in words that mean nothing else. */
        val told = beginnings(
            "τι σου ειχα πει|τι σου ειπα|τι σου εχω πει|θυμασαι τι σου|τι ειχα σημειωσει|τι εχω σημειωσει|τι σημειωσα(?![\\p{L}])|" +
                "what did i tell you|did i tell you|what have i told you|do you remember what i told|what did i note(?![\\p{L}])|what have i noted|what did i ask you to remember",
        )

        /** Where the owner left something. */
        val putting = beginnings(
            "που (?:εχω|ειχα|το |την |τον |τα )?(?: ?(?:εχω|ειχα) )?(?:αφησ|βαλει|εβαλα|παρκαρ|κρυψ|εκρυψα)|που ειναι (?:ο|η|το|τα|οι) [\\p{L}]+ μου(?![\\p{L}])|" +
                "where (?:did i|have i) (?:park|put|leave|left|hid)|where(?: i|')?s my|where are my",
        )

        /** A note that is to go, said first. */
        val dropping = Regex(
            "(?iu)^$POLITE(?:ξεχνα|ξεχασε|ξεχασεισ|σβησε τη[ν]? σημειωση|σβησεισ τη[ν]? σημειωση|διεγραψε τη[ν]? σημειωση|forget about|forget|delete the note|remove the note|delete my note)(?![\\p{L}\\p{N}_])",
        )

        /** What stands between "remember" and what to remember. */
        val said = Regex("(?iu)^(?:ότι|οτι|πως|πώς|that|of|this|the following|το εξής|το εξης)(?![\\p{L}\\p{N}_])[:, ]*")
        val listing = beginnings(
            "δειξε (?:μου )?(?:ολεσ )?τισ σημειωσεισ|διαβασε (?:μου )?(?:ολεσ )?τισ σημειωσεισ|ποιεσ σημειωσεισ|τι σημειωσεισ|ολεσ οι σημειωσεισ|ολεσ τισ σημειωσεισ|" +
                "οι σημειωσεισ μου|τι εχω στισ σημειωσεισ|" +
                "show (?:me )?(?:all )?(?:my |the )?notes|list (?:all )?(?:my |the )?notes|read (?:me )?(?:all )?(?:my |the )?notes|all (?:my |the )?notes|what notes|which notes|" +
                "what are my notes|what is in my notes",
        )

        /** A question about what was noted, even where it has the word for noting in it: "do you remember that…". */
        val recalling = beginnings(
            "(?<!να )θυμασαι|τι σου ειχα πει|τι σου ειπα|τι σου εχω πει|σου ειχα πει|τι ειχα σημειωσει|τι εχω σημειωσει|τι σημειωσα(?![\\p{L}])|" +
                "what did i tell you|did i tell you|do you remember|what do you remember|can you remember|what did i note(?![\\p{L}])|what have i noted|what did i ask you to remember",
        )
    }
}

/**
 * The lists of the owner of the phone: what to buy, what is still to be done. The agent adds to
 * them, reads them out and takes things off, and they stay on the phone.
 */
class Lists(
    private val jotter: Jotter,
    private val open: () -> Boolean = { true },
    private val clock: () -> Instant = Instant::now,
) : Sense() {
    override val name = "lists"
    override val title = "Lists" to "Λίστες"
    override val about = "keeps the lists of the owner of this phone, like the shopping list and the to-do list: adds things, shows a list, takes things off. Give the list and the things."
    override val shown = listOf("Add milk and bread to the shopping list." to "shopping: milk, bread", "Τι έχει η λίστα με τα ψώνια;" to "ψώνια")
    override val personal = true

    override fun ready(): Boolean = open()

    override val hints = beginnings("λιστα|λιστεσ|ψωνια|εκκρεμοτητ|lists?(?![\\p{L}])|shopping|groceries|to-?do|todo")

    /** What is still to be bought is on a list, also for whoever does not say the word. What might be bought is not. */
    private val due = beginnings(
        "εχω να παρω|εχω να αγορασω|εχω να ψωνισω|εχουμε να παρουμε|μενει να παρω|εχω να κανω|" +
            "do i (?:still )?(?:need|have) to (?:buy|get)|have i got to buy|is left to buy|do i have to do|is left to do",
    )

    /** Not for whoever wants a list made up: five films to see are no list that is kept. */
    private val making = beginnings(
        "(?:φτιαξε|γραψε|δωσε|προτεινε|ετοιμασε|πεσ|make|write|give|create|suggest|draw up)(?: μου| μασ| me| us)? (?:μια |μια νεα |a |an |up a )?" +
            // "A packing list for a week away" is made up as well. Not what is put on the shopping list.
            "(?:(?!shopping|grocer|to-?do|todo|new )[a-z]+ )?(?:λιστα|list)(?![\\p{L}]) (?:με|of|απο|για|for)(?! τα ψωνια| το σουπερ| τισ εκκρεμ| the shopping| shopping| the groceries| groceries)",
    )

    /**
     * For whoever says what to do with a list, and for whoever asks what is on one. Not for everything with
     * such a word in it: whether to shop online is no question about a list.
     */
    override fun fits(task: String): Boolean = flat(task).let {
        (hints.containsMatchIn(it) || due.containsMatchIn(it)) && !making.containsMatchIn(it) && (bid(it) || !general(it) && (mine(it) || loose(task, *naming)))
    }

    /** "Note on the shopping list: milk". */
    override fun keeps(flat: String): Boolean = listed(flat)

    /**
     * Somebody says what to do with a list, and says that first. Only then is anything put on one or taken
     * off. What is put somewhere may be put on many things: on a list only where the task says so.
     */
    private val acting = Regex(
        "(?iu)^$POLITE(?:προσθεσε|προσθεσεισ|σβησε|σβησεισ|βγαλε|βγαλεισ|διεγραψε|διαγραψεισ|αφαιρεσε|αφαιρεσεισ|αδειασε|αδειασεισ|καθαρισε|καθαρισεισ|" +
            "add|remove|delete|clear|empty|cross)(?![\\p{L}])",
    )
    private val putting = Regex("(?iu)^$POLITE(?:βαλε|βαλεισ|γραψε|γραψεισ|put|write|note)(?![\\p{L}])")

    private fun bid(flat: String): Boolean = bidden(flat) || acting.containsMatchIn(flat) || putting.containsMatchIn(flat) && listed(flat)

    private val naming get() = (fixed.map { it.first } + other + bare + which).toTypedArray()
    override val terms = listOf(
        due,
        beginnings(
            "εχει|δειξε|διαβασε|γραμμεν|περιεχ|μεσα|πανω|πραγματα|ψωνισω|αγορασω|παρω|κανω|μενει|εμεινε|αδεια|σουπερ ?μαρκετ|μαγαζι|" +
                "show|read|contents?|items?|things?|buy|get|left|empty|supermarket|store|shop",
        ),
    )

    /** With something to do with a list, said first, and with nothing in it but which list is asked about. */
    override suspend fun certain(task: String): Boolean = bid(flat(task)) || left(task, *naming).isEmpty()

    /** A list is said as it is, line by line. */
    override fun says(answer: String, found: String, task: String): Boolean = !found.contains("\n- ")

    private class Named(val key: String, val english: String, val greek: String) {
        fun title(greek: Boolean) = if (greek) this.greek else english
    }

    /** The list that a task names, with the words of the task that name it cut out of what is left. */
    private fun named(read: Flat, known: Set<String>): Pair<Named?, List<IntRange>> {
        fixed.forEach { (pattern, list) -> pattern.find(read.flat)?.let { return list to listOf(it.range) } }
        // "The list for the trip", "the trip list".
        other.find(read.flat)?.let { match ->
            val group = match.groups[2] ?: match.groups[3]!!
            // "Βάλε στη λίστα γάλα" names no list that is called milk: a name comes after "για", "με", "του", or is one already.
            val named = match.groups[2] == null || match.groups[1]?.value?.isNotEmpty() == true || known.any { flat(it) == group.value }
            if (named && group.value !in common) {
                // As it was written, and as it was written the first time.
                val name = read.cut(group.range).lowercase().let { said -> known.firstOrNull { flat(it) == flat(said) } ?: said }
                return Named(name, name, name) to listOf(match.range)
            }
        }
        return null to listOfNotNull(bare.find(read.flat)?.range)
    }

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val read = Flat(input)
        val all = jotter.all().filter { it.list.isNotEmpty() }
        val lists = all.groupBy { it.list }
        fun shown(key: String): String = fixed.map { it.second }.firstOrNull { it.key == key }?.title(greek) ?: key
        fun quoted(text: String) = if (greek) "«$text»" else "\"$text\""
        fun lines(items: List<Jot>) = items.sortedBy { it.at }.joinToString("\n") { "- ${it.text}" }

        if (which.containsMatchIn(read.flat)) {
            if (lists.isEmpty()) return aside(greek, "There are no lists yet.", "Δεν υπάρχει καμία λίστα ακόμη.")
            return say(greek, "Your lists:", "Οι λίστες σου:") + "\n" + lists.entries.joinToString("\n") { (key, items) ->
                "- ${shown(key)} (${items.size})"
            }
        }
        val (said, cut) = named(read, lists.keys)
        // Without a name it is the list that was used last, and the shopping list for whoever has none.
        val key = said?.key ?: all.maxByOrNull { it.at }?.list ?: SHOPPING.key
        val title = quoted(shown(key))
        val there = lists[key].orEmpty()

        /** What the task says besides the list and what to do with it, and besides how nicely it asks. */
        fun things(said: IntRange): List<String> {
            val verb = if (polite.matches(read.flat.substring(0, said.first))) 0..said.last else said
            val colon = input.indexOf(':')
            val rest = if (colon >= 0 && colon < input.length - 1) input.substring(colon + 1) else {
                val gone = (cut + listOf(verb)).sortedBy { it.first }
                buildString {
                    var from = 0
                    gone.forEach { range ->
                        if (range.first > from) append(read.text, read.place(from), read.place(range.first))
                        append(" , ")
                        from = maxOf(from, range.last + 1)
                    }
                    append(read.text.substring(read.place(from)))
                }
            }
            return rest.split(separators).map { it.trim().trim('.', ';', '!', '?', ';', '"', '«', '»').replace(leading, "").trim() }.filter { it.length in 2..80 && flat(it) !in fillers }
        }

        // Nothing is put on a list or taken off it for whoever asks about one.
        val bid = bid(read.flat)
        clearing.find(read.flat)?.takeIf { bid }?.let {
            if (there.isEmpty()) return aside(greek, "The list $title is empty already.", "Η λίστα $title είναι ήδη άδεια.")
            jotter.remove(there.map { it.id })
            return aside(greek, "The list $title is empty now: ${there.size} taken off.", "Άδειασα τη λίστα $title: έσβησα ${there.size}.")
        }
        removing.find(read.flat)?.takeIf { bid }?.let { verb ->
            val wanted = things(verb.range)
            val gone = there.filter { jot -> wanted.any { thing -> Gist.stems(thing).let { stems -> stems.isNotEmpty() && Gist.shared(stems, jot.text) == stems.size } } }
            if (gone.isEmpty()) {
                return aside(greek, "Nothing like that is on the list $title.", "Δεν βρήκα κάτι τέτοιο στη λίστα $title.") + if (there.isEmpty()) "" else "\n" + lines(there)
            }
            jotter.remove(gone.map { it.id })
            val left = there - gone.toSet()
            return aside(greek, "Taken off the list $title: ", "Έσβησα από τη λίστα $title: ") + gone.joinToString(", ") { it.text } + ". " +
                if (left.isEmpty()) say(greek, "It is empty now.", "Τώρα είναι άδεια.") else say(greek, "Left on it:", "Έμειναν:") + "\n" + lines(left)
        }
        adding.find(read.flat)?.takeIf { bid }?.let { verb ->
            val wanted = things(verb.range)
            if (wanted.isEmpty()) return aside(greek, "What shall I put on the list $title?", "Τι να βάλω στη λίστα $title;")
            val had = wanted.filter { thing -> there.any { flat(it.text) == flat(thing) } }
            val fresh = (wanted - had.toSet()).distinctBy { flat(it) }.take(MOST_ADDED)
            if (there.size + fresh.size > MOST_KEPT) return aside(greek, "The list $title is full.", "Η λίστα $title είναι γεμάτη.")
            val now = clock()
            // In the order in which they were said.
            fresh.forEachIndexed { index, thing -> jotter.add(key, thing, now.plusMillis(index.toLong())) }
            val count = there.size + fresh.size
            return Aside.of(listOfNotNull(
                if (fresh.isEmpty()) null else say(greek, "Put on the list $title: ", "Έβαλα στη λίστα $title: ") + fresh.joinToString(", ") + ".",
                if (had.isEmpty()) null else say(greek, "Already on it: ", "Υπήρχαν ήδη: ") + had.joinToString(", ") + ".",
                say(greek, "It has $count ${if (count == 1) "thing" else "things"} now.", "Τώρα έχει $count."),
            ).joinToString(" "))
        }
        if (there.isEmpty()) {
            return aside(greek, "The list $title is empty.", "Η λίστα $title είναι άδεια.") +
                (lists.keys.takeIf { said != null && it.isNotEmpty() }?.let { " " + say(greek, "Your lists: ", "Οι λίστες σου: ") + it.joinToString(", ") { key -> shown(key) } + "." }.orEmpty())
        }
        return say(greek, "The list $title (${there.size}):", "Η λίστα $title (${there.size}):") + "\n" + lines(there)
    }

    private companion object {
        const val MOST_KEPT = 200
        const val MOST_ADDED = 30
        val SHOPPING = Named("ψώνια", "shopping", "ψώνια")
        val TODO = Named("εκκρεμότητες", "to-do", "εκκρεμότητες")
        private const val LIST = "(?:στη[ν]? |τη[ν]? |η |απο τη[ν]? |σε |to (?:the |my )?|on (?:the |my )?|from (?:the |my )?|the |my )?"

        /** The two lists that everybody has, however they are called. */
        val fixed = listOf(
            Regex("(?iu)(?<![\\p{L}])$LIST(?:λιστα[σ]? )?(?:για |με |των |του |στα |στο )?(?:τα |το )?(?:ψωνια|ψωνιων|σουπερ ?μαρκετ)(?![\\p{L}])|(?<![\\p{L}])$LIST(?:shopping|grocery|groceries)(?: list)?(?![\\p{L}])") to SHOPPING,
            Regex("(?iu)(?<![\\p{L}])$LIST(?:λιστα[σ]? )?(?:για |με |των |στισ )?(?:τισ |τα )?(?:εκκρεμοτητ(?:εσ|ων)|δουλει(?:εσ|ων))(?![\\p{L}])|(?<![\\p{L}])$LIST(?:to-?do|todo|tasks?)(?: list)?(?![\\p{L}])") to TODO,
        )
        val other = Regex("(?iu)(?<![\\p{L}])${LIST}λιστα[σ]? ((?:για |με |των |του |τησ )?)(?:τα |το |τισ |τουσ |την? )?([\\p{L}]{3,30})|(?<![\\p{L}])$LIST([\\p{L}]{3,30}) list(?![\\p{L}])")
        val bare = Regex("(?iu)(?<![\\p{L}])${LIST}(?:λιστα[σ]?|list)(?![\\p{L}])")

        /** Words that stand after "list" and are no name of one. */
        val common = setOf("μου", "σου", "μασ", "ειναι", "εχει", "εχω", "που", "και", "αυτη", "the", "my", "this", "that", "have", "has", "with", "for", "please")
        val which = beginnings("ποιεσ λιστεσ|τι λιστεσ|ποσεσ λιστεσ|οι λιστεσ μου|ολεσ τισ λιστεσ|ολεσ οι λιστεσ|what lists|which lists|my lists|all (?:my |the )?lists|how many lists")
        val clearing = beginnings("αδειασε|καθαρισε|σβησε ολα|σβησε ολη|σβησε τη λιστα|διεγραψε τη λιστα|διεγραψε ολα|clear|empty|delete everything|remove everything|delete the list")
        val removing = beginnings("σβησε|βγαλε|διεγραψε|διαγραψ|αφαιρεσε|ξεχνα|remove|delete|take off|cross off|cross out|cross")
        val polite = Regex("(?iu)$POLITE")
        val adding = beginnings(
            "προσθεσε|προσθεσεισ|βαλε|βαλεισ|γραψε|γραψεισ|σημειωσε|σημειωσεισ|θυμησου να παρω|θυμησου|πρεπει να παρω|θελω να παρω|χρειαζομαι|χρειαζομαστε|" +
                "add|put|write|note down|note|remember to buy|remember|i need|need to buy|we need",
        )
        val separators = Regex("(?iu)\\s*(?:,|;|\\n|(?<![\\p{L}])(?:και|and|plus|συν)(?![\\p{L}]))\\s*")

        /** What stands in front of a thing and is not part of it. */
        val leading = Regex("(?iu)^(?:και|and|ακομα|ακόμα|also|επίσης|επισης|το|τα|τη|την|τον|τους|τις|the|some|λίγο|λιγο|λίγη|λιγη|λίγα|λιγα)\\s+(?=\\p{L})")
        val fillers = setOf("μου", "σου", "παρακαλω", "please", "σε παρακαλω", "κι", "επισησ", "also", "αυτα", "it", "them", "τα", "το")
    }
}
