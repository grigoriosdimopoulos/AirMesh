package com.airmesh.tools

import java.time.LocalDate

/**
 * What the owner of a phone tells the agent to do, and not to look up: remind me, switch the light on, call
 * Maria. Such a task begins by saying so, and then it is for the one tool that does that and for no tool
 * that reads: whoever wants a message written does not want the old ones read out.
 *
 * A tool that does something does it for a task that says so in so many words, and never because a model
 * thought that it might be meant. So these words are read here, by rule, the same every time.
 */
internal object Orders {
    enum class Kind {
        /** Something to be told again later, or no longer. */
        REMIND,

        /** An alarm clock or a timer. */
        CLOCK,

        /** The light of the phone. */
        LAMP,

        /** How loud the phone is, and what it plays. */
        SOUND,

        /** Something for the calendar. */
        DIARY,

        /** Somebody to be rung. */
        CALL,

        /** Something to be written to somebody. */
        SEND,

        /** The way to somewhere. */
        ROUTE,

        /** Something of the phone that only its owner may switch: its Wi-Fi, its Bluetooth. */
        SWITCH,
    }

    /** An order, with where in the task, read flat, it is given: after when it is to be done, and in which words. */
    class Given(val kind: Kind, val words: IntRange)

    private const val E = "(?![\\p{L}\\p{N}_])"

    /** How somebody begins who tells somebody else to do something. */
    const val BEGIN = "(?:(?:ρε(?: συ| φιλε| μαν)?|ελα|λοιπον|οκ|ok|okay|hey|ει),? )?(?:μηπωσ )?" +
        "(?:παρακαλω,? |σε παρακαλω,? |please,? |μπορεισ να |θα μπορουσεσ να |θελω να |θα ηθελα να |can you |could you |would you |will you |i want you to |i need you to |i'd like you to )?" +
        "(?:please )?(?:να )?(?:μου |μασ )?"

    private fun order(words: String) = Regex("(?iu)$BEGIN(?:$words)")

    private const val LIGHT = "(?:φακο|φακοσ|φωσ|φλασ)$E"
    private const val LIGHTS = "(?:flash ?light|torch|flash|light)$E"
    private const val LOUD = "(?:ενταση|ηχο|ηχοσ|μουσικη|φωνη|τραγουδι|κουδουνισμα|volume|sound|music)"
    private const val NOTE = "(?:sms|μηνυμα|μηνυματακι|γραπτο μηνυμα|απαντηση|e-?mail|mail)$E"
    private const val LETTER = "(?:sms|text message|text|message|reply|e-?mail|mail)$E"

    /** How loud something is to be, said after what it is: "the alarm to the full" sets no alarm. */
    private const val LEVEL = "(?:στο|στα|στη|σε) (?:τερμα|μεγιστο|ελαχιστο|μισο|μεση|φουλ|αθορυβο|σιγαση|[0-9]{1,3} ?(?:%|τοισ εκατο))$E"
    private const val LEVELS = "(?:volume|sound|to (?:the )?(?:max|maximum|full|half|minimum|lowest|[0-9]{1,3} ?(?:%|percent))$E)"

    /** "Remind me who wrote Hamlet" asks for something to be said again, and for nothing to be set. */
    private const val ASKED = "(?! (?:ποιοσ|ποια|ποιο|ποιοι|ποιεσ|ποιον|ποιουσ|ποιανου|τι|γιατι|πωσ|που|ποσο|ποση|ποσα|ποσοι|ποσεσ|ποτε (?:εγινε|ηταν|ειναι|γεννηθηκε|πεθανε|ξεκινησε|τελειωσε)|" +
        "who|whom|whose|what|which|why|how|where|when (?:did|was|were|is|are|does|do)|again)$E)"

    /** What a thing is written on that is not somebody. */
    private const val PAPER = "(?!λιστα|λιστεσ|σημειωσ|ημερολογι|ψωνια|χαρτι|τοιχο|εκκρεμοτητ|σουπερ|τετραδι|πινακα)"
    private const val TO = "(?:στον|στην|στη|στο|στουσ|στισ|σε)"

    /** A place in a few words, with nothing about when in them. */
    private const val SOMEWHERE = "(?!(?:[^ ]+ ){0,3}(?:αυριο|μεθαυριο|σημερα|αποψε|χθεσ|φετοσ|περσι|καποτε|συντομα|το (?:πρωι|μεσημερι|απογευμα|βραδυ|καλοκαιρι|φθινοπωρο|σαββατο|σαββατοκυριακο)|" +
        "τη[ν]? (?:δευτερα|τριτη|τεταρτη|πεμπτη|παρασκευη|κυριακη|ανοιξη|ερχομενη|αλλη)|το[ν]? (?:χειμωνα|ιανουαριο|φεβρουαριο|μαρτιο|απριλιο|μαιο|ιουνιο|ιουλιο|αυγουστο|σεπτεμβριο|οκτωβριο|νοεμβριο|δεκεμβριο)|" +
        "του χρονου|μια μερα|καποια|στισ [0-9])$E)[\\p{L}\\p{N}'’.-]+(?: [\\p{L}\\p{N}'’.-]+){0,3}"

    /** How soon, said between an order and what it is about. */
    private const val SOON = "(?: (?:αμεσωσ|τωρα|γρηγορα|λιγο))?"

    private val orders: List<Pair<Kind, Regex>> = listOf(
        Kind.REMIND to order(
            "(?:θυμισε(?:ισ)?|θυμιζε|υπενθυμισε(?:ισ)?)(?: μου| μασ)?$E$ASKED|" +
                "(?:βαλε(?:ισ)?|φτιαξε(?:ισ)?|δημιουργησε(?:ισ)?|ορισε(?:ισ)?|προσθεσε(?:ισ)?)(?: μου)? (?:μια |μια νεα |νεα )?υπενθυμιση$E|" +
                "(?:νεα )?υπενθυμιση(?= ?:| σε | στισ | στη | για | αυριο| μεθαυριο| σημερα| αποψε| τη[ν]? | το[ν]? | να )|" +
                "ειδοποιησε(?:ισ)? με$E|με ειδοποιησεισ$E|μην? (?:με αφησεισ|μ'? ?αφησεισ) να ξεχασω$E|" +
                // Said to oneself, aloud: "I must not forget to…".
                "(?:δεν πρεπει να |δεν θελω να |μην? )(?:το |τα )?ξεχασ(?:ω|ουμε)(?= (?:να|το|τον|τη|την|τα|τουσ|τισ|οτι|πωσ) )|" +
                "(?:ακυρωσε(?:ισ)?|σβησε(?:ισ)?|διεγραψε|διαγραψεισ|βγαλε(?:ισ)?|αφαιρεσε(?:ισ)?|καταργησε(?:ισ)?)(?: μου)? (?:ολεσ )?(?:την |τη |τισ )?υπενθυμισ|" +
                "remind (?:me|us)$E$ASKED|(?:set|create|add|make)(?: me)? (?:a |an |up a |another )?(?:new )?reminder$E|reminder(?= ?:| to | for | at | in | on | about )|" +
                "(?:alert|notify) me(?= in | at | on | when | tomorrow| to )|don'?t let me forget$E|" +
                "i (?:must not|mustn'?t|should not|shouldn'?t|can'?t|cannot|do not want to|don'?t want to) forget(?= (?:to|that|the|my|about) )|" +
                "(?:cancel|delete|remove|clear|drop)(?: all)?(?: of)?(?: the| my)? reminders?$E",
        ),
        Kind.CLOCK to order(
            "(?:βαλε(?:ισ)?|ρυθμισε(?:ισ)?|ορισε(?:ισ)?|φτιαξε(?:ισ)?|προσθεσε(?:ισ)?|κανε(?:ισ)?)(?: μου)? (?:ενα |το |νεο |ενα νεο )?ξυπνητηρι$E(?! $LEVEL)|" +
                "ξυπνα με$E|ξυπνησε(?:ισ)? με$E|με ξυπνησεισ$E|ξυπνητηρι(?= ?:| στισ | στη | για | σε | το | αυριο| μεθαυριο)|" +
                // Whoever says when they want to be up wants to be woken then.
                "(?:θελω|πρεπει|χρειαζεται|χρειαζομαι|θα ηθελα|εχω) να (?:ξυπνησω|σηκωθω|ξυπνησουμε|σηκωθουμε)(?= (?:στισ|στη|κατα|γυρω|αυριο|μεθαυριο|το πρωι|νωρισ|πριν|μεχρι|σε) )|" +
                "(?:βαλε(?:ισ)?|ξεκινα|ξεκινησε(?:ισ)?|αρχισε|ρυθμισε(?:ισ)?|ορισε(?:ισ)?|φτιαξε(?:ισ)?)(?: μου)? (?:ενα |το |μια )?(?:χρονομετρο|αντιστροφη μετρηση|timer)$E|" +
                "(?:χρονομετρο|αντιστροφη μετρηση)(?= ?:| [0-9\\p{L}])|χρονομετρησε(?:ισ)?$E|" +
                "(?:ακυρωσε(?:ισ)?|σβησε(?:ισ)?|κλεισε(?:ισ)?|απενεργοποιησε(?:ισ)?|βγαλε(?:ισ)?|σταματα|σταματησε(?:ισ)?)(?: μου)? (?:το |τα |ολα τα )?(?:ξυπνητηρι|χρονομετρ)|" +
                "(?:set|create|add|make)(?: me)? (?:a |an |the |another )?(?:new )?alarm$E(?! $LEVELS)|wake me(?: up)?$E|alarm(?= ?:| at | for | in )|" +
                "i (?:want|need|have|would like|'d like|must|should|ought)(?: to)? (?:wake up|get up|be up|be awake)(?= (?:at|by|before|around|tomorrow|early|in) )|" +
                "(?:set|start|create|make|begin)(?: me)? (?:a |an |the )?(?:[0-9a-z-]+ ){0,3}(?:timer|countdown)$E|(?:timer|countdown)(?= ?:| for | of | [0-9])|" +
                "(?:cancel|delete|remove|turn off|switch off|stop|dismiss|disable)(?: the| my| all)?(?: my)? (?:alarms?|timers?)$E",
        ),
        Kind.LAMP to order(
            "(?:αναψε(?:ισ)?|ανοιξε(?:ισ)?|ενεργοποιησε(?:ισ)?|βαλε(?:ισ)?|σβησε(?:ισ)?|κλεισε(?:ισ)?|απενεργοποιησε(?:ισ)?)(?: μου)? (?:τον |το |ενα )?$LIGHT|" +
                "(?:turn|switch|put) (?:on|off) (?:the |my )?$LIGHTS|(?:turn|switch) (?:the |my )?$LIGHTS (?:on|off)$E|(?:flash ?light|torch) (?:on|off)$E|" +
                "(?:enable|disable|light) (?:the |my )?(?:flash ?light|torch)$E",
        ),
        Kind.SOUND to order(
            "(?:δυναμωσε(?:ισ)?|χαμηλωσε(?:ισ)?)(?! (?:το φωσ|τη[ν]? φωτεινοτητα|τη[ν]? οθονη|τη[ν]? φωτια|το ματι))$E|" +
                "(?:ανεβασε(?:ισ)?|κατεβασε(?:ισ)?|αυξησε(?:ισ)?|μειωσε(?:ισ)?|βαλε(?:ισ)?|ρυθμισε(?:ισ)?|κανε(?:ισ)?|φερε(?:ισ)?|κλεισε(?:ισ)?|κοψε(?:ισ)?|σβησε(?:ισ)?)(?: μου)? (?:την |τη |τον |το )?(?:ενταση|ηχο)$E|" +
                "(?:βαλε(?:ισ)?|ρυθμισε(?:ισ)?|κανε(?:ισ)?|φερε(?:ισ)?)(?: μου)? (?:το |τη[ν]? |τον )?(?:ξυπνητηρι|κουδουνισμα|ηχο κλησησ)(?= $LEVEL)|" +
                "(?:set|put|turn)(?: the| my)? (?:alarm|ringtone|ringer)(?= $LEVELS)|" +
                "(?:ενταση|ηχοσ)(?= στο | στα | σε | [0-9])|(?:κανε(?:ισ)? )?σιγαση$E|βαλε(?:ισ)?(?: το)? (?:στο |σε )(?:αθορυβο|σιγαση)$E|" +
                "(?:κλεισε(?:ισ)?|κοψε(?:ισ)?|σταματα|σταματησε(?:ισ)?|παυσε|παγωσε|συνεχισε|ξαναπαιξε|παιξε|βαλε(?:ισ)?|ξεκινα)(?: μου)? (?:τη[ν]? |λιγη |το |καμια )?(?:μουσικη|τραγουδι)$E|" +
                "παυση$E|(?:(?:παιξε|βαλε(?:ισ)?|πηγαινε(?: στο)?)(?: μου)? (?:το )?)?(?:επομενο|προηγουμενο)(?: τραγουδι| κομματι)?$E(?! (?:μηνυμα|ραντεβου|ξυπνητηρι|γεγονοσ))|" +
                "(?:αλλαξε|παρακαμψε|προσπερασε)(?: το)? (?:τραγουδι|κομματι)$E|" +
                "(?:turn|crank) (?:it |the $LOUD |my $LOUD )?(?:up|down)$E|(?:turn|crank) (?:up|down) (?:the |my )?$LOUD$E|volume (?:up|down)$E|(?:louder|quieter)$E|" +
                "(?:raise|increase|lower|decrease|reduce|set|put|change) (?:the |my )?(?:[a-z]+ )?volume$E|volume(?= to | at | [0-9])|" +
                "mute$E(?! (?:[a-z]+ )?(?:chat|group|notifications?))|unmute$E|silence (?:the |my )?(?:phone|music|media|sound)$E|" +
                "turn off (?:the |my )?(?:sound|music|volume)$E|(?:pause|resume|stop|continue|play)(?: the| my| some)? (?:music|song|track|playback)$E|pause$E(?! for)|" +
                "(?:next|previous|skip)(?: the| this)? (?:song|track)$E",
        ),
        Kind.DIARY to order(
            "(?:βαλε(?:ισ)?|προσθεσε(?:ισ)?|γραψε(?:ισ)?|καταχωρ[ηι]σε(?:ισ)?|περασε(?:ισ)?)(?: μου)?(?= )[^.;!?:]{0,80}? (?:στο|σ?το) (?:ημερολογιο|calendar)$E|" +
                "(?:φτιαξε(?:ισ)?|δημιουργησε(?:ισ)?|προσθεσε(?:ισ)?|βαλε(?:ισ)?|κανονισε(?:ισ)?|προγραμματισε(?:ισ)?|καταχωρ[ηι]σε(?:ισ)?|κλεισε(?:ισ)?)(?: μου)? " +
                "(?:ενα |μια |νεο |νεα |ενα νεο |μια νεα )?(?:γεγονοσ|εκδηλωση|ραντεβου|συναντηση|καταχωρηση)$E|" +
                "(?:νεο γεγονοσ|νεα εκδηλωση|νεο ραντεβου|νεα συναντηση)(?= |:)|" +
                "(?:add|put|schedule|create|make|book|set up|plan|enter)(?: me)?(?= )[^.;!?:]{0,80}? (?:to|in|on|into) (?:my |the )?(?:calendar|diary|agenda)$E|" +
                "(?:add|create|make|schedule|set up|plan|book)(?: me)? (?:an? |the |another )?(?:new )?(?:event|appointment|meeting|calendar entry)$E|" +
                "new (?:event|appointment|meeting)(?= |:)|schedule(?= (?!for |of |today|tomorrow|this |next |on |is |looks?)[\\p{L}])",
        ),
        Kind.CALL to order(
            "(?:παρε(?:ισ)?|κανε(?:ισ)?)(?: μου)? (?:ενα )?τηλεφωνο$E|παρε(?:ισ)? (?:τον|την|τη|το(?= \\+?[0-9]))(?= )|(?:καλεσε(?:ισ)?|τηλεφωνησε(?:ισ)?)(?= )|" +
                // Whoever says that they have a call to make is given the number to tap.
                "(?:θελω|πρεπει|χρειαζεται|εχω|θα ηθελα) να (?:(?:παρω|κανω)(?: ενα)? τηλεφωνο|τηλεφωνησω)(?= (?:τον|την|τη|το|στον|στην|στη|στο|σε) )|" +
                "i (?:want|need|have|would like|'d like|must|should|ought)(?: to)? (?:call|ring|phone)(?= )(?! (?:log|logs|history|list|number|numbers|book|of|for|it|me|us|off|out|in|on|up|back|this|that|a|an)$E)|" +
                "(?:call|dial|ring|phone)(?= )(?! (?:log|logs|history|list|number|numbers|book|of|for|it|me|us|off|out|in|on|up|back|upon|into|this|that|these|those|is|was|are|a|an)$E)|(?:make|place) a (?:phone )?call$E|give [\\p{L}]+(?: [\\p{L}]+)? a (?:call|ring)$E",
        ),
        Kind.SEND to order(
            "(?:στειλε(?:ισ)?|γραψε(?:ισ)?|ετοιμασε(?:ισ)?|συνταξε(?:ισ)?)(?: μου)?$SOON (?:ενα |μια |το |νεο |ενα νεο )?$NOTE|" +
                "(?:στειλε(?:ισ)?|γραψε(?:ισ)?|απαντησε(?:ισ)?)(?: του| τησ)?$SOON $TO (?:τον |την |τη |το )?$PAPER(?=[\\p{L}+0-9])|" +
                "(?:στειλε(?:ισ)?|γραψε(?:ισ)?) (?:τησ|του) (?:ενα |μια )?$NOTE|" +
                "πεσ $TO (?:τον |την |τη |το )?$PAPER[\\p{L}]+(?: [\\p{L}]+)?(?= οτι | πωσ | να | ?:)|" +
                "(?:send|write|compose|draft)(?: [\\p{L}]+){0,2} (?:an? |the )?$LETTER|(?:text|message|sms)(?= (?!from |about |with |of |that |i |me |sent |received |is |was )[\\p{L}+0-9])|" +
                "tell (?!me |us |you )[\\p{L}]+(?: [\\p{L}]+)?(?= that | to | ?:)|reply to$E",
        ),
        Kind.ROUTE to order(
            "(?:πηγαινε(?: με| μασ)?|πανε με|πηγαινε|οδηγησε(?:ισ)? με|με πασ|μασ πασ|με οδηγησεισ)(?= (?:στ|σε |προσ |για |μεχρι |ωσ |σπιτι|εκει))|" +
                "πλοηγηση(?= ?:| προσ | για | στ| σε | μεχρι )|πλοηγησου$E|(?:ξεκινα|βαλε(?:ισ)?|αρχισε|ανοιξε(?:ισ)?)(?: την)? πλοηγηση$E|" +
                "(?:οδηγιεσ|δρομολογιο)(?= για | προσ | μεχρι | ωσ | στ)|" +
                "δειξε(?:ισ)?(?: μου| μασ)? (?:τον δρομο|το δρομο|τη[ν]? διαδρομη|πωσ να παω|πωσ παω|πωσ θα παω)$E|" +
                "πωσ (?:θα )?(?:παω|πανε|παμε|πηγαινω|φτανω|φτασω)(?= (?:στ|σε |προσ |για |απο |μεχρι |σπιτι))|" +
                // Whoever says where they want to go, and nothing else, is shown the way there. Said with a day or with more
                // than that, it is a plan to talk about and no order.
                "(?:θελω|πρεπει|χρειαζεται|θα ηθελα) να (?:παω|παμε|φτασω|φτασουμε)(?= (?:σπιτι|(?:στον|στην|στη|στο|στα|στουσ|στισ|μεχρι) $SOMEWHERE)[.!]?\$)|" +
                "(?:navigate|directions|route)(?= to | toward| home| for )|(?:take|bring|guide|get|drive|walk) (?:me|us)(?= to | home| there)|(?:drive|walk)(?= to | home)|" +
                "how (?:do|can|would|should) (?:i|we) get(?= to | home| there)|how to get(?= to )|show me the way$E|start navigation$E",
        ),
        Kind.SWITCH to order(
            "(?:ανοιξε(?:ισ)?|κλεισε(?:ισ)?|ενεργοποιησε(?:ισ)?|απενεργοποιησε(?:ισ)?|βαλε(?:ισ)?|βγαλε(?:ισ)?|αναψε(?:ισ)?|σβησε(?:ισ)?)(?: μου)? (?:το |τα |τη[ν]? |τον )?$SWITCHED$E|" +
                "(?:turn|switch) (?:on|off) (?:the |my )?$SWITCHED$E|(?:turn|switch) (?:the |my )?$SWITCHED (?:on|off)$E|(?:enable|disable) (?:the |my )?$SWITCHED$E",
        ),
    )

    /** What a phone has that is switched on and off, and that no app may switch. */
    const val SWITCHED = "(?:wi-?fi|wlan|bluetooth|μπλουτουθ|gps|nfc|hotspot|δεδομενα(?: κινητησ)?|ιντερνετ|internet|τοποθεσια|εντοπισμο|λειτουργια πτησησ|" +
        "εξοικονομηση(?: μπαταριασ| ενεργειασ)?|μην ενοχλειτε|mobile data|data|location|airplane mode|flight mode|battery saver|do not disturb)"

    /** Any day, for whoever looks where a day stands in a text and not which day it is. */
    private val anyDay: LocalDate = LocalDate.of(2024, 1, 1)
    private val gap = Regex("[\\s,]*")

    /**
     * Where a task that is read [flat] begins to say what it wants, after when it wants it: "in ten minutes,
     * remind me…", "at seven wake me".
     */
    fun start(flat: String): Int {
        val spans = Days.placed(flat, anyDay).map { it.range } + Hours.all(flat).map { it.range } + listOfNotNull(Hours.part(flat)?.range, Moments.span(flat)?.range)
        var at = 0
        while (true) {
            // The longest of what stands here: "tomorrow morning" and not "tomorrow".
            val next = spans.filter { it.first == at }.maxByOrNull { it.last } ?: return at
            at = next.last + 1
            at += gap.matchAt(flat, at)?.value?.length ?: 0
        }
    }

    @Volatile
    private var last: Pair<String, Given?>? = null

    /** The order that a task which is read [flat] begins with, if it does. */
    fun of(flat: String): Given? {
        last?.let { if (it.first == flat) return it.second }
        val start = start(flat)
        val given = orders.firstNotNullOfOrNull { (kind, pattern) -> pattern.matchAt(flat, start)?.let { Given(kind, it.range) } }
            // The same words after when they are to be done, or without it: a day at the beginning may be the name of somebody.
            ?: if (start > 0) orders.firstNotNullOfOrNull { (kind, pattern) -> pattern.matchAt(flat, 0)?.let { Given(kind, it.range) } } else null
        last = flat to given
        return given
    }

    fun given(flat: String): Boolean = of(flat) != null

    /** The order that begins at [at] in a task which is read [flat]: for whoever looks where one request ends and the next begins. */
    fun at(flat: String, at: Int): Given? = orders.firstNotNullOfOrNull { (kind, pattern) -> pattern.matchAt(flat, at)?.let { Given(kind, it.range) } }

    fun given(flat: String, kind: Kind): Given? = of(flat)?.takeIf { it.kind == kind }

    /**
     * Whether what a task that is read [flat] orders comes with words of its own, which are no order: what to
     * be reminded of, what to write to somebody. An "and" in those begins nothing new.
     */
    fun carries(flat: String): Boolean = of(flat)?.kind.let { it == Kind.REMIND || it == Kind.SEND || it == Kind.DIARY }

    /** Whether a task that is read [flat] has something noted in the calendar: "note in my calendar that…". */
    fun diary(flat: String): Boolean = bidden(flat) && noted.containsMatchIn(flat)

    private val noted = Regex("(?iu)(?<![\\p{L}])(?:στο|σ?το|in|on|to|into) (?:my |the )?(?:ημερολογιο|calendar|diary)(?: μου)?$E")
}
