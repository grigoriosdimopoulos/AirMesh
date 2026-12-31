package com.airmesh.tools

import com.airmesh.agents.Tool
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * A tool for one kind of question: what is in the calendar, how full the battery is, how many days
 * are left until Easter.
 *
 * A phone has dozens of these, and a small model that is told of all of them takes the wrong one. So
 * each of them says by itself which tasks it could be for, from the words of the task, and a model
 * only hears of those. And what it needs to know it reads in the task as well, as its owner wrote
 * it: a model that is asked for "the day" writes one, and not always the one that was asked about.
 * The model decides one thing, whether the task takes the tool, and says in its own words what came of it.
 */
abstract class Sense : Tool {
    final override val narrow: Boolean get() = true

    /**
     * Whether a task that is read [flat] is for this tool alone, also where it has words of others in it: what somebody
     * wants to put on for an appointment is no question about their appointments.
     */
    internal open fun alone(flat: String): Boolean = false

    /** What it is called where people read it, in English and in Greek. */
    abstract val title: Pair<String, String>

    /** What points to it in a task that is read [flat]. */
    protected abstract val hints: Regex

    /**
     * What begins with "remember" or "note" is to be kept, whatever it goes on to say: an appointment at
     * five is then nothing to look up in the calendar. So such a task is for the tool that [keeps] it. What
     * begins by telling the agent to do something is for the tool that [does] it, see [Orders]: whoever wants
     * somebody rung does not want to hear who rang. And every other task is for the tools that it [fits].
     */
    final override fun suits(task: String): Boolean = flat(task).let {
        when {
            bidden(it) -> keeps(it)
            Orders.given(it) -> does(task)
            else -> fits(task)
        }
    }

    /** Whether it is this tool that does what [task] begins by ordering. */
    protected open fun does(task: String): Boolean = false

    /**
     * Whether [task], which does not ask for something to be kept, could be for this tool: it names what the
     * tool is about, and either speaks of its owner or of next to nothing else. How much battery a car of some
     * make has is neither.
     */
    protected open fun fits(task: String): Boolean = flat(task).let { hints.containsMatchIn(it) && !general(it) && (mine(it) || loose(task)) }

    /**
     * Whether [task] has next to nothing in it that this tool does not know: one word may be one that nobody
     * thought of, and then a model says what it is. Not a name, which is of something else: of a mountain
     * whose height is asked, and not that of the phone.
     */
    protected fun loose(task: String, vararg more: Regex, places: Boolean = false): Boolean =
        left(task, *more, places = places).let { left -> left.size <= STRAY && Flat(task).let { read -> left.none { Names.capital(it, read, person = false) } } }

    /**
     * What begins by asking for something to be kept is for the tool that keeps it, and that is beyond doubt. So is
     * what begins with an order, for the tool that does it: no model is asked whether to do what its owner said.
     */
    final override suspend fun sure(words: String): Boolean = suits(words) && flat(words).let { bidden(it) || Orders.given(it) || certain(words) }

    /**
     * Whether a task that this tool [fits] is about nothing else: whether the tool knows what every word of it
     * is there for. Why the battery of the owner drains is about their battery and still no question for a gauge.
     */
    protected open suspend fun certain(task: String): Boolean = left(task).isEmpty()

    /**
     * What asks for something to be made of what this tool reads is for it beyond doubt as well, where it names
     * nothing else: "work out rules from my calendar of the last three weeks". The tool reads, and a model answers.
     */
    final override suspend fun feeds(words: String): Boolean {
        val flat = flat(words)
        // Never for what it is sure of: that is answered by what it reads, and by nobody else.
        return suits(words) && !bidden(flat) && !Orders.given(flat) && (weighs(flat) && wanted(words) || founded(words) && !certain(words))
    }

    /**
     * Whether a task says outright that it is to be answered from what this tool reads, whatever else it asks: "what
     * can I cook with what is on my shopping list", "going by my calendar, when shall I go". Then it is read, and a
     * model answers from it: a small model does not have to find out first that the list is needed.
     */
    protected open suspend fun founded(task: String): Boolean = flat(task).let { flat ->
        basis.findAll(flat).any { hints.containsMatchIn(flat.substring(it.range.last + 1).take(NEAR)) }
    }

    /** Whether a task that is read [flat] asks for something to be made of what this tool reads, and not for what it reads. */
    protected open fun weighs(flat: String): Boolean = pondering(flat)

    /**
     * Whether a task that this tool [fits], and that asks for something to be made of what it reads, is about
     * nothing else: the tool knows every other word of it.
     */
    protected open suspend fun wanted(task: String): Boolean = left(task, *Pondering.words).isEmpty()

    /** What a task for this tool is made of, besides its [hints]. */
    protected open val terms: List<Regex> get() = emptyList()

    /**
     * Where in a task, read [flat], something stands that this tool reads as a whole, whatever words it is said
     * in: a stretch of days, for one that looks at days.
     */
    protected open fun apart(flat: String): List<IntRange> = emptyList()

    /**
     * The words of [task] that this tool has no use for, read flat: not its own, not those of [more], not the
     * names of [places] for a tool that knows where towns are, and not the small ones that every question is made of.
     */
    protected fun left(task: String, vararg more: Regex, places: Boolean = false): List<String> = flat(task).let { flat ->
        // "Going by my calendar" says what to answer from, and where the tool knows that, nothing else.
        Rest.of(flat, vocabulary + more + basis, (if (places) Atlas.found(flat).map { it.first } else emptyList()) + apart(flat))
    }

    private val vocabulary: List<Regex> by lazy { listOf(hints) + terms }

    /** Every word that this tool knows, for one that reads its tasks in a way of its own. */
    protected open val knows: List<Regex> get() = vocabulary

    /** Whether a task that is read [flat] names what this tool is about, among other things that it may name. */
    internal open fun hinted(flat: String): Boolean = hints.containsMatchIn(flat)

    /** Where the words stand in [flat] that this tool has no use for. */
    internal fun strange(flat: String): List<IntRange> = Rest.spans(flat, knows, apart(flat))

    /** Whether the [word] of [flat] is one of this tool's own. */
    internal fun owns(flat: String, word: IntRange): Boolean =
        knows.any { known -> known.findAll(flat).any { it.range.first <= word.last && word.first <= it.range.last } }


    /** Whether it is this tool that keeps what a task, read [flat], asks to be remembered. */
    protected open fun keeps(flat: String): Boolean = false

    /** The task itself, which says more than what a model made of it. */
    override fun asked(input: String, task: String): String = task.trim()

    /** Whether what it reads is of a day, so that a thing which names none takes the day that the task named before it. */
    protected open val daily: Boolean get() = false

    override fun whole(thing: String, task: String): String = if (daily) dated(thing, task) else thing

    /** A long task is not shown again in full as what the tool was given. */
    override fun put(text: String, task: String): String = if (text.length > BRIEF && task.contains(text)) clipped(text, BRIEF) else text

    /** It says what it found in whole sentences, in Greek to whoever asked in Greek. */
    override val answers: Boolean get() = true

    /** Next to what other tools found, a model answers. Then this is put under an answer that leaves a number of it out, or has one wrong. */
    override val quoted: Boolean get() = true

    override fun says(answer: String, found: String, task: String): Boolean = Facts.said(answer, found)

    /** The first sentence of what it found says what was looked at, or done. The rest is in the answer. */
    override fun noted(input: String, found: String): String =
        firstSentence(found.lineSequence().firstOrNull().orEmpty().trim()).trimEnd(':', '.').ifEmpty { input }

    /**
     * Up to the first full stop that ends a sentence: one outside of what is quoted, with a new sentence after
     * it. Where what is quoted ends with one, the sentence ends with the quotation.
     */
    private fun firstSentence(line: String): String {
        var quoted = 0
        var straight = false
        fun begins(at: Int) = at + 1 < line.length && line[at] == ' ' && line[at + 1].isUpperCase()
        fun ended(at: Int) = quoted == 0 && !straight && at > 0 && line[at - 1] in ".!;?…" && begins(at + 1)
        for (at in line.indices) {
            when (line[at]) {
                '«', '“' -> quoted++
                '»', '”' -> {
                    if (quoted > 0) quoted--
                    if (ended(at)) return line.substring(0, at + 1)
                }
                '"' -> {
                    straight = !straight
                    if (ended(at)) return line.substring(0, at + 1)
                }
                '.' -> if (quoted == 0 && !straight && begins(at + 1)) return line.substring(0, at)
            }
        }
        return line
    }

    override fun closed(greek: Boolean): String = say(
        greek,
        "The tool \"${title.first}\" is switched off. Switch it on in the tools of the agent and ask me again.",
        "Το εργαλείο «${title.second}» είναι κλειστό. Άνοιξέ το από τα εργαλεία του πράκτορα και ρώτα με ξανά.",
    )
}

/**
 * The tools that are sure of one thing that a task asks, each with what it is sure of.
 *
 * Mostly that is all of it. But one verb may ask for what several tools have: "do I have missed calls or
 * unread messages from Maria". None of them knows every word of that. Each knows its own, and what is said
 * for all of them: from whom, and since when. So each is asked about the thing as it reads without the words
 * of the others, and where they are sure of that, they share it between them.
 */
internal object Sure {
    /** What stands where a word of another tool stood. */
    private const val GONE = '\u0001'
    private const val AND = "(?:και|κι|ή|and|or|&)"

    /** An "and" that is left with nothing to join: what it joined is gone, in front of it or behind it. */
    private val joining = Regex("(?iu)(?:$GONE[\\s,]*)+$AND(?![\\p{L}])\\s*|[\\s,]*(?<![\\p{L}])$AND[\\s,]+(?:$GONE[\\s,]*)+")
    private val gone = Regex("[\\s,]*$GONE")
    private val dangling = Regex("(?iu)^$AND\\s+|[\\s,]+$AND?(?=[\\s,;.!?·]*$)")
    private val gaps = Regex("\\s{2,}")
    private val commas = Regex("\\s+,|,(?:\\s*,)+")

    suspend fun of(thing: String, tools: List<Tool>): List<Pair<Tool, String>> {
        val whole = tools.filter { it.sure(thing) }
        if (whole.isNotEmpty()) return whole.map { it to thing }
        val read = Flat(thing)
        val flat = read.flat
        // Whatever is to be remembered is one thing, and of whoever keeps it.
        if (bidden(flat)) return emptyList()
        var sharing = tools.filterIsInstance<Sense>().filter { it.hinted(flat) }
        if (sharing.any { it.alone(flat) }) return emptyList()
        while (sharing.size >= 2) {
            val shares = sharing.map { sense ->
                val theirs = sense.strange(flat).filter { word -> sharing.any { it !== sense && it.owns(flat, word) } }
                sense to tidy(read.without(theirs, GONE))
            }
            // Whoever is not sure of its own share has none, and its words are for somebody else to know.
            val unsure = shares.filter { (sense, share) -> share.isBlank() || !sense.sure(share) }.map { it.first }
            if (unsure.isEmpty()) return shares
            sharing = sharing - unsure.toSet()
        }
        return emptyList()
    }

    private val beforeSign = Regex("[\\s,]+(?=[;.!?·])")

    private fun tidy(text: String): String =
        text.replace(joining, " ").replace(gone, "").replace(commas, ",").replace(dangling, "").replace(beforeSign, "").replace(gaps, " ").trim().trim(',').trim()
}

/**
 * Whether a task that is read [flat] asks what a thing is or how something is done: about batteries,
 * and not about the battery of this phone. Such a task names a tool without being for it.
 */
internal fun general(flat: String): Boolean = foreign.containsMatchIn(flat) || craft.containsMatchIn(flat) || lesson.containsMatchIn(flat) && !owned(flat)

/**
 * What is left of a text when the words that somebody knows are taken out of it. A tool that is left with
 * nothing knows what the whole of a task is about.
 */
internal object Rest {
    private val word = Regex("[\\p{L}\\p{N}]+")

    /** Words that are in every question and say nothing about what it asks for. */
    private val small = (
        "ο η το οι τα τον την τη του τησ των τουσ τισ ενα ενασ ενοσ μια μιασ σε με για απο προσ στο στη στην στον στα στουσ στισ στου στησ ωσ εωσ και κι να θα δεν δε μην μη που οτι αν πω " +
            "τι ποιο ποια ποιοσ ποιοι ποιεσ ποιον ποιουσ ποιανου ποτε ποσο ποση ποσα ποσοι ποσεσ ποσουσ ποσων ειναι ειμαι εχω εχει εχουν εχουμε ειχα ειχε υπαρχει υπαρχουν ηταν " +
            "μου μασ σου αυτο αυτη αυτοσ αυτα αυτον αυτην εδω τωρα στιγμη παρακαλω πεσ πειτε δειξε δωσε δεσ κοιτα ελεγξε θελω ηθελα μπορεισ μπορειτε ξερεισ μαθω δω δεισ πεισ πω " +
            "λιγο κατι τιποτα κανενα κανενασ καμια καποιο καποια ακομα ακομη ακριβωσ περιπου μηπωσ αραγε λοιπον ρε φιλε γρηγορα ολα ολεσ ολοι ολων ολουσ " +
            "the a an is are was were am be been it its this that these those of in on at to for from with by about and or not no do does did have has had i me my mine we our you your " +
            "what whats which who whom whose when where there here any some all please tell show give check get see know can could would will now currently right just still so far yet " +
            // What stands for "what it says" of whatever was just asked for: what the dice showed, what came of it.
            "if up us ok go as oh hi says say said shows showed came got λεει γραφει ειπε δειχνει εδειξε εφερε βγηκε βγαζει"
        ).split(' ').toSet()

    private val whose = Regex("(?<=[\\p{L}])['’]s(?![\\p{L}])")

    /** "How much", "how many": asked of everything. "How" alone asks for an explanation. */
    private val asking = Regex("(?iu)(?<![\\p{L}])(?:how (?:much|many|long|far|full|often)|what'?s|is there|are there|αυτη τη στιγμη|right now)(?![\\p{L}])")

    /**
     * The words of [flat] that none of [known] finds. What one of them finds is known to the end of its word:
     * they find words by how they begin.
     */
    fun of(flat: String, known: List<Regex>, gone: List<IntRange> = emptyList()): List<String> =
        spans(flat, known, gone).map { flat.substring(it.first, it.last + 1) }

    /** The same words, by where they stand in [flat]. */
    fun spans(flat: String, known: List<Regex>, gone: List<IntRange> = emptyList()): List<IntRange> {
        val text = StringBuilder(flat)
        // "Anna's": whose something is, is a word of its own.
        whose.findAll(flat).forEach { for (index in it.range) text[index] = ' ' }
        ((known + asking).flatMap { it.findAll(flat).map { match -> match.range }.toList() } + gone).forEach { range ->
            var end = range.last + 1
            while (end < text.length && (text[end].isLetterOrDigit() || text[end] == '_')) end++
            for (index in range.first until end) text[index] = ' '
        }
        // Two letters are a word as well: what kind of battery, which game console.
        return word.findAll(text).filter { it.value.length > 1 && it.value !in small }.map { it.range }.toList()
    }
}

/**
 * Whether a task that is read [flat] speaks of whoever asks, or of this phone: "my", "I have", "the phone".
 * Not of today or of what comes next, which a question about anything may.
 */
internal fun mine(flat: String): Boolean = me.containsMatchIn(flat.replace(telling, " "))

private val me = beginnings(
    "μου(?![\\p{L}])|εχω|ειχα|ειμαι|ημουν|εκανα|εχουμε|ειμαστε|το κινητο|του κινητου|στο κινητο|εδω(?![\\p{L}])|" +
        "my(?![\\p{L}])|mine|do i|am i|did i|have i|i have|i am|i'm|i've|this phone|the phone|here(?![\\p{L}])",
)

/**
 * Whether a task that is read [flat] wants something explained, or wants advice: why the battery runs out
 * so fast. What a tool reads on the phone helps with that and is no answer to it.
 */
internal fun wondering(flat: String): Boolean = wonder.containsMatchIn(flat)

private val wonder = beginnings(
    "γιατι|τι φταιει|τι να κανω|τι πρεπει|τι μπορω να|πωσ να|πωσ μπορω|πωσ γινεται|πωσ θα|ειναι φυσιολογικ|ειναι κανονικ|να ανησυχ|συμβουλ|προτειν|εξηγησ|αξιζει|" +
        "χρειαζεται να|πρεπει να|why|how come|what's wrong|what is wrong|whats wrong|should i|what should|what can i|how do i|how can i|how could i|how to|" +
        "is it normal|is that normal|is this normal|explain|advice|advise|recommend|suggest|worth|how do you",
)

/** The [thing], one of several that a [task] asks, with the day that the task named before it, where it names none itself. */
internal fun dated(thing: String, task: String): String {
    if (Days.names(thing)) return thing
    val read = Flat(task)
    val at = read.flat.indexOf(flat(thing)).takeIf { it > 0 } ?: return thing
    val day = Days.said.findAll(read.flat.substring(0, at)).lastOrNull() ?: return thing
    // What was yesterday says nothing about what is now, or is still to come.
    if (gone.containsMatchIn(day.value) && !was.containsMatchIn(flat(thing))) return thing
    return thing.trim() + " " + read.cut(day.range)
}

private val gone = beginnings("χθεσ|χτεσ|προχθεσ|προχτεσ|yesterday")

/** Whoever asks what they had asks about a day that is over. */
internal val was = beginnings("ειχα|ειχαμε|ηταν|εκανα|εκανε|εκαναμε|πηγα|πηγαμε|did i|did we|was|were")

/** That an answer is to be short, which the answer of a tool is. */
internal const val SHORTLY = "με λιγα λογια|με δυο λογια|με δυο κουβεντεσ|συντομα|εν συντομια|περιληπτικα|επιγραμματικα|in short|in brief|briefly|in a few words|in a nutshell"

/** How a task says what it is to be answered from: "with what I have on…", "based on…", "according to…". */
internal val basis = Regex(
    "(?<![\\p{L}])(?:(?:με|απο) (?:ο,? ?τι|οσα) (?:εχω|εχει|εχουμε|υπαρχει|υπαρχουν|γραφει|λεει)|με βαση|βασει|συμφωνα με|κοιτωντασ|βλεποντασ|" +
        "based on|according to|going by|judging by|judging from|looking at|given what|with what|from what|using what|using my)(?![\\p{L}])",
)

/** How far behind those words the thing stands that they mean. */
private const val NEAR = 40

/**
 * Whether [thing], which a task asks after another thing, only asks what to do about that one: "…and should I
 * sell", "…and is it worth buying now". It names nothing of its own, so there is nothing to look up for it, and a
 * small model that is asked which tool "should I sell" needs searches the internet for those words. Nobody is
 * asked that: a model answers it, knowing what was found for the thing before it.
 */
internal fun leaning(thing: String): Boolean {
    val flat = flat(thing)
    if (!leans.containsMatchIn(flat)) return false
    val own = Rest.of(flat, listOf(wonder))
    // What somebody says of themselves, in Greek, ends like it: "να πουλήσω", and not "θα κερδίσει ο Ολυμπιακός".
    return own.size <= LEANS && (!isGreek(thing) || own.all { ofOneself.matches(it) })
}

/** Whether [thing] begins the way somebody does who asks what to do: "should I…", "να…". */
internal fun advising(thing: String): Boolean = leans.containsMatchIn(flat(thing))

private val leans = Regex(
    "^(?:να|θα|μηπωσ να|αξιζει|συμφερει|πρεπει|χρειαζεται|ειναι καλη|ειναι καλο|ειναι ωρα|should i|shall i|must i|do i need|do i have to|is it worth|is it a good|is it time|is this a good)(?![\\p{L}])",
)
private val ofOneself = Regex("\\p{L}+(?:ω|ουμε|αμε)")
private const val LEANS = 2

/**
 * Whether a task that is read [flat] asks for something to be made of what a tool reads: advice, an
 * explanation, a summary, rules. What the tool reads is needed for that, and is no answer to it.
 */
internal fun pondering(flat: String): Boolean = wonder.containsMatchIn(flat) || Pondering.made.containsMatchIn(flat)

/** The words of a task that asks for something to be made of what was read. */
internal object Pondering {
    /** What is to be made: a summary, a conclusion, rules, habits. */
    val made: Regex = beginnings(
        "συνοψ|περιληψ|αναλυσ|συμπερασμ|μοτιβ|συνηθει|συνηθωσ|συγκρι|αξιολογ|σχολια|παρατηρησ|ερμηνευ|βελτιω|" +
            "τι λεσ|τι πιστευεισ|τι νομιζεισ|τι βλεπεισ|τι παρατηρεισ|τι καταλαβαινεισ|πωσ σου φαινεται|πωσ τα βλεπεισ|τη γνωμη σου|" +
            "summar|analy[sz]|conclu|pattern|habit|trend|insight|usually|typical|compar|evaluat|interpret|improv|optimi[sz]|" +
            "what (?:do )?you (?:think|make|see|notice)|your (?:opinion|view|take)|infer|deduce|derive|" +
            // And what to look out for in it, which is said of what was read and of nothing new.
            "να προσεξ|πεφτουν μαζι|πεφτει πανω|συμπιπτ|επικαλυπτ|watch out|look out for|overlap|clash",
        words = "κανονεσ|κανονα|κανονασ|κανονων|ταση|τασεισ|rule|rules",
    )

    /** What goes with those words, and with the ones of somebody who wants advice: "work out", "from", "based on". */
    private val around: Regex = beginnings(
        "βγαζ|βγαιν|προκυπτ|βαση|βασει|συμφωνα|σχετικα|γενικ|χρησιμ|καποι|μερικ|βασικ|κυρι|απλ|σιγουρ|καλυτερ|" +
            "work out|figure out|draw|based|according|general|useful|simple|main|basic|better|best",
        words = "βγαλε|βγαλεισ|κανε|κανεισ|φτιαξε|φτιαξεισ|γραψε|γραψεισ|βρεσ|βρεισ|δεισ|δω|πω|πεισ|δωσεισ|ετσι|ωστε|οπωσ|αρα|τοσο|πολυ|παρα|κατα|μεσα|" +
            "make|write|find|some|few|from|out|them|it|me|then|so|think|look|take|over|during|across|too|very|really|quite",
    )

    /** Every word of them, for whoever wants to know what else a task says. */
    val words: Array<Regex> by lazy { arrayOf(made, wonder, around) }

    /**
     * Whether [after], one of the things that a task asks for, only says what to make of the thing [before] it:
     * "look at my calendar of the last weeks and work out rules for my schedule". Then the two are one thing, which
     * a model answers from what a tool reads for it. It is that where it names nothing of its own to make something
     * of: nothing at all, or only what the tools among [narrow] that it could be for read in the thing before it as well.
     */
    fun goesOn(before: String, after: String, narrow: List<Tool>): Boolean {
        val flat = flat(after)
        if (!pondering(flat) || bidden(flat) || Orders.given(flat)) return false
        val own = narrow.filter { it.suits(after) }
        return if (own.isEmpty()) Rest.of(flat, words.toList()).isEmpty() else own.all { it.suits(before) }
    }
}

/** Whether a task that is read [flat] begins by asking for something to be remembered. */
internal fun bidden(flat: String): Boolean = bidding.containsMatchIn(flat)

private val bidding = Regex(
    "(?iu)^$POLITE(?:θυμησου|να θυμασαι|θυμασαι οτι|σημειωσε|σημειωσεισ|κρατα σημειωση|κρατησε σημειωση|κρατησεισ σημειωση|γραψε στισ σημειωσεισ|" +
        // Not what was, which is asked about: "remember when we…".
        "remember(?! when| the time| how| who| what| why| if| whether)|make a note|take a note|note that|note down|write down that|please note)(?![\\p{L}\\p{N}_])",
)

/** How somebody begins who asks nicely, in a text that is flat. */
internal const val POLITE = "(?:παρακαλω,? |σε παρακαλω,? |please,? |μπορεισ να |θελω να |θα ηθελα να |can you |could you |would you |i want you to |i need you to )?(?:please )?"

/** Whether what is to be remembered goes on a list: "note on the shopping list…". */
internal fun listed(flat: String): Boolean = ontoList.containsMatchIn(flat)

private val ontoList = beginnings(
    "στη[ν]? λιστα|στα ψωνια|στισ εκκρεμοτητεσ|στο σουπερ ?μαρκετ|(?:to|on|in) (?:the |my )?(?:[a-z-]+ )?list(?![\\p{L}])|(?:to|on) (?:the |my )?(?:shopping|groceries|to-?do)",
)

/** Whether a task is about its owner, this phone, or this moment. */
internal fun owned(flat: String): Boolean = own.containsMatchIn(flat.replace(telling, " "))

/** Words of the task are what it is about, and not what it says. */
private val foreign = beginnings("μεταφρασ|translate|translation|πωσ λεμε|πωσ λεγεται|how do you say|συνωνυμ|synonym|ορθογραφ|spell")
/** Something to be written, about whatever: a message for a birthday is not looked up among the birthdays. */
private val craft = Regex(
    "(?iu)^(?:παρακαλω |σε παρακαλω |please |can you |could you |μπορεισ να )?(?:γραψε|γραψτε|συνταξε|συνθεσε|ετοιμασε|φτιαξε|write|compose|draft|prepare|create|make)(?: μου| μασ| me| us)? " +
        "(?:ενα[ν]? |μια |a |an |some |the )?(?:(?!στ|to |on |in )[\\p{L}]+ )?" +
        "(?:μηνυμα|email|e-mail|mail|γραμμα|επιστολη|ποιημα|ιστορια|κειμενο|εκθεση|παραγραφο|ευχη|ευχεσ|λογο|ομιλια|αρθρο|περιληψη|σημειωσεισ|" +
        "message|text|letter|poem|story|essay|paragraph|speech|article|summary|notes)(?![\\p{L}])",
)
private val lesson = beginnings(
    "τι ειναι (?:ο|η|το|οι|τα|ενα|ενασ|μια)(?![\\p{L}])|τι σημαινει|τι θα πει|πωσ λειτουργ|πωσ δουλευ|πωσ γινεται|πωσ φτιαχνεται|" +
        "πωσ (?:να |μπορω να |μπορει να |γινεται να )?[\\p{L}]+ω(?![\\p{L}])|εξηγησ|γιατι|ποιοσ εφηυρε|ποιοσ ανακαλυψε|ιστορια τ|τι εγινε|τι συνεβη|ποσο κοστιζ|τι τιμη|" +
        "what is an?(?![\\p{L}])|what are(?! the| my)|what does|what's an?(?![\\p{L}])|how does|how do(?![\\p{L}])|how can|how to|explain|why|who invented|define|meaning of|history of|" +
        "what happened|how much does|how much do|the price of|the cost of|διαφορα (?:αναμεσα|μεταξυ)|difference between",
)
private val own = beginnings(
    "μου(?![\\p{L}])|εχω|ειχα|ειμαι|ημουν|εκανα|εχουμε|ειμαστε|το κινητο|του κινητου|στο κινητο|επομεν|σημερα|χθεσ|αυριο|τωρα|εδω(?![\\p{L}])|" +
        "my(?![\\p{L}])|mine|do i|am i|did i|have i|i have|i am|i'm|i've|this phone|the phone|next|today|yesterday|tomorrow|right now|here(?![\\p{L}])",
)

/** "Tell me", "how do I": the one who asks, and nothing that is theirs. */
private val telling = Regex(
    "(?iu)(?<![\\p{L}])(?:(?:εξηγησε|πεσ|πειτε|γραψε|δειξε|φτιαξε|δωσε|βρεσ|περιγραψε|αναλυσε|μιλησε|μαθε|θυμισε) μου|how (?:do|can|could|should|would) (?:i|you|we))(?![\\p{L}])",
)

/** How much of a task is shown as what one of these tools was given. */
private const val BRIEF = 100

/** How many words that a tool does not know a task may have and still be offered to a model as one for that tool. */
internal const val STRAY = 1

/** Whether an answer says what was found. */
internal object Facts {
    /** A number, a time, a date: 67, 28,5, 10:45, 5/1. */
    private val figure = Regex("[0-9]+(?:[.,:/][0-9]+)*")

    /** The same figure however it is written: 07:40 and 7:40, 28,5 and 28.5. */
    private fun key(figure: String): List<String> = figure.split('.', ',', ':', '/').map { it.trimStart('0').ifEmpty { "0" } }

    fun figures(text: String): List<String> = figure.findAll(text).map { it.value }.toList()

    /** Whether every figure of [found] is in [answer]. */
    fun said(answer: String, found: String): Boolean {
        val there = figure.findAll(answer).mapTo(HashSet()) { key(it.value) }
        return figure.findAll(found).all { key(it.value) in there }
    }

    /** Whether [answer] has the [number], or as much of it as an answer cares to say: 8,05 for 8,04672. */
    fun said(answer: String, number: BigDecimal, greek: Boolean): Boolean = Figures.number.findAll(answer).mapNotNull { Figures.worth(it.value, greek) }.any { said ->
        said.compareTo(number) == 0 || (said.scale() < number.scale() && number.setScale(said.scale(), RoundingMode.HALF_UP).compareTo(said) == 0)
    }

    /** A number as people write it: with a comma for what is less than one in Greek, and without digits that say nothing. */
    fun written(number: BigDecimal, greek: Boolean, places: Int = 2, apart: Int = 5): String {
        val rounded = number.setScale(places, RoundingMode.HALF_UP).stripTrailingZeros().let { if (it.scale() < 0) it.setScale(0) else it }
        val plain = rounded.toPlainString()
        val whole = plain.substringBefore('.').let { digits ->
            val sign = if (digits.startsWith("-")) "-" else ""
            val bare = digits.removePrefix("-")
            // Thousands are set apart from five digits on, as in a newspaper: 1500 and 15.000. Money from four.
            sign + if (bare.length < apart) bare else bare.reversed().chunked(3).joinToString(if (greek) "." else ",").reversed()
        }
        val rest = plain.substringAfter('.', "")
        return if (rest.isEmpty()) whole else whole + (if (greek) "," else ".") + rest
    }

    fun written(number: Double, greek: Boolean, places: Int = 2): String = written(BigDecimal(number.toString()), greek, places)

    fun written(number: Long, greek: Boolean): String = written(BigDecimal(number), greek, 0)
}
