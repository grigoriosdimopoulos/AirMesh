package com.airmesh.tools

import com.airmesh.agents.Deed
import com.airmesh.agents.Places
import com.airmesh.agents.Tool
import com.airmesh.agents.ToolException
import java.net.URLDecoder
import java.security.SecureRandom
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import java.util.Random

/** What newspapers write today, as Google News collects it for the country and the language of the phone. */
class News(
    private val web: Web,
    private val locale: () -> Locale = Locale::getDefault,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val clock: () -> Instant = Instant::now,
) : Tool {
    override val name = "news"
    override val searches = true
    override val about = "what is in the news today. Give a subject, or the word today for all the news."
    override val shown = listOf("What is in the news today?" to "today", "Τι νέα έχουμε για τις εκλογές στη Γαλλία;" to "εκλογές Γαλλία")
    override val online = true

    override fun ready(): Boolean = web.open()

    override suspend fun use(input: String): String {
        val subject = filler.replace(input, " ").split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ").trim('.', '?', '!', ':', ';', ',', '"', '\'', ' ')
        val edition = edition(input, locale())
        val feed = web.read(
            if (subject.isEmpty()) "https://news.google.com/rss?$edition" else "https://news.google.com/rss/search?q=${Web.asked(subject)}&$edition",
            most = 400_000,
        ).text
        val items = Feed.items(feed, MOST)
        if (items.isEmpty()) {
            throw ToolException(Deed.Outcome.NOTHING, if (subject.isEmpty()) "No news was found." else "No news about \"$subject\" was found.")
        }
        val today = clock().atZone(zone()).toLocalDate()
        return items.mapIndexed { index, item ->
            // "What happened - The Paper" is how every one of them is called.
            val title = if (item.source.isNotEmpty()) item.title.removeSuffix(" - ${item.source}") else item.title
            val time = try {
                ZonedDateTime.parse(item.date, DateTimeFormatter.RFC_1123_DATE_TIME).withZoneSameInstant(zone())
                    .let { it.format(if (it.toLocalDate() == today) hour else date) }
            } catch (e: DateTimeParseException) {
                null
            }
            "${index + 1}. ${clipped(title, 160)}" + listOfNotNull(item.source.ifEmpty { null }, time).joinToString(", ").let { if (it.isEmpty()) "" else " ($it)" }
        }.joinToString("\n")
    }

    companion object {
        private const val MOST = 8
        private val hour = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
        private val date = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)

        /** What says "the news" and names nothing that they are about. */
        private val filler = wholeWords(
            "the|news|headlines?|today['’]s|todays|today|latest|top|all|of|from|about|what|is|in|" +
                "ειδήσεις|ειδησεις|νέα|νεα|σήμερα|σημερα|τίτλοι|τελευταία|επικαιρότητα|όλα|τα|οι|της|για|τι",
        )

        private val countries = mapOf(
            "el" to "GR", "en" to "US", "de" to "DE", "fr" to "FR", "es" to "ES", "it" to "IT", "pt" to "PT", "nl" to "NL", "tr" to "TR",
            "bg" to "BG", "ro" to "RO", "sr" to "RS", "sq" to "AL", "ru" to "RU", "uk" to "UA", "pl" to "PL", "sv" to "SE",
        )

        /** Whose news: those of the country of the phone in its language, and the Greek ones for whoever asks in Greek. */
        internal fun edition(input: String, locale: Locale): String {
            // Whoever reads the app in the Greek of Homer reads the news in that of today.
            val spoken = locale.language.lowercase().let { if (it == "grc") "el" else it }
            val language = if (isGreek(input)) "el" else spoken.takeIf { it in countries } ?: "en"
            val country = locale.country.uppercase().takeIf { it.length == 2 && language == spoken } ?: countries.getValue(language)
            return "hl=$language&gl=$country&ceid=$country:$language"
        }
    }
}

/** Looks something up, wherever it is written. */
class Search(private val web: Web) : Tool {
    override val name = "search"
    override val searches = true
    override val about = "searches the internet for anything else: facts, prices, people, places, events. Give what to search for."
    override val shown = listOf(
        "When does the last ferry from Piraeus to Naxos leave?" to "last ferry Piraeus to Naxos",
        "Πόσο κοστίζει το εισιτήριο του μετρό στην Αθήνα;" to "τιμή εισιτηρίου μετρό Αθήνα",
    )
    override val online = true
    override val leads = true

    override fun ready(): Boolean = web.open()

    private class Hit(val title: String, val address: String, val text: String)

    override suspend fun use(input: String): String {
        val wanted = input.trim().trim('"', '\'', '«', '»')
        if (wanted.length < 2) throw ToolException(Deed.Outcome.REFUSED, "Give what to search for.")
        // Search engines turn programs away when they feel like it. One of the three usually answers.
        var trouble: ToolException? = null
        for (engine in listOf<suspend (String) -> List<Hit>>(::duck, ::bing, ::encyclopedia)) {
            val hits = try {
                engine(wanted)
            } catch (e: ToolException) {
                // Without a way to the internet the others would not get further either.
                if (e.outcome == Deed.Outcome.OFFLINE) throw e
                trouble = e
                emptyList()
            }
            if (hits.isNotEmpty()) {
                return hits.take(MOST).mapIndexed { index, hit ->
                    "${index + 1}. ${clipped(hit.title, 120)}" + (if (hit.text.isEmpty()) "" else " — ${clipped(hit.text, 220)}") + " (${hit.address})"
                }.joinToString("\n")
            }
        }
        throw trouble?.let { ToolException(Deed.Outcome.FAILED, "The search did not work right now.") }
            ?: ToolException(Deed.Outcome.NOTHING, "Nothing was found for \"$wanted\".")
    }

    private suspend fun duck(wanted: String): List<Hit> {
        val page = web.read("https://html.duckduckgo.com/html/?q=${Web.asked(wanted)}" + if (isGreek(wanted)) "&kl=gr-el" else "", most = 400_000).text
        val hits = ArrayList<Hit>()
        // Every result is a link with its title, and further down a link with what the page says.
        for (match in link.findAll(page)) {
            val marks = match.groupValues[1]
            val kinds = kind.find(marks)?.groupValues?.get(1)?.split(' ').orEmpty()
            when {
                "result__a" in kinds -> {
                    val address = target(Html.decoded(to.find(marks)?.groupValues?.get(1).orEmpty())) ?: continue
                    val title = Html.plain(match.groupValues[2])
                    if (title.isNotEmpty()) hits += Hit(title, address, "")
                }
                "result__snippet" in kinds -> hits.lastOrNull()?.takeIf { it.text.isEmpty() }?.let {
                    hits[hits.lastIndex] = Hit(it.title, it.address, Html.plain(match.groupValues[2]))
                }
            }
        }
        return hits
    }

    /** Where a result leads. The search engine writes its own address in front of it, to count who goes there. */
    private fun target(link: String): String? {
        val wrapped = Regex("[?&]uddg=([^&]+)").find(link)?.groupValues?.get(1)
        val address = if (wrapped != null) URLDecoder.decode(wrapped, "UTF-8") else link
        // Advertisements lead to the search engine itself and nowhere else.
        return address.takeIf { it.startsWith("https://") && Places.host(it)?.endsWith("duckduckgo.com") == false }
    }

    private suspend fun bing(wanted: String): List<Hit> {
        val feed = web.read("https://www.bing.com/search?q=${Web.asked(wanted)}&format=rss" + if (isGreek(wanted)) "&mkt=el-GR" else "", most = 400_000).text
        return Feed.items(feed, MOST).filter { it.link.startsWith("https://") }.map { Hit(it.title, it.link, it.text) }
    }

    private suspend fun encyclopedia(wanted: String): List<Hit> {
        val site = if (isGreek(wanted)) "el" else "en"
        val found = Json.read(
            web.read("https://$site.wikipedia.org/w/api.php?action=query&list=search&srsearch=${Web.asked(wanted)}&srlimit=$MOST&format=json&formatversion=2", most = 200_000).text,
        )
        return found.of("query").of("search").items().mapNotNull { hit ->
            val title = hit.of("title").word() ?: return@mapNotNull null
            Hit(title, Encyclopedia.address(site, title), Html.plain(hit.of("snippet").word().orEmpty()))
        }
    }

    companion object {
        private const val MOST = 5
        private val link = Regex("(?is)<a\\b([^>]*)>(.*?)</a\\s*>")
        private val kind = Regex("(?i)\\bclass\\s*=\\s*\"([^\"]*)\"")
        private val to = Regex("(?i)\\bhref\\s*=\\s*\"([^\"]*)\"")
    }
}

/** What the encyclopedia that everybody writes says about somebody or something. */
class Encyclopedia(private val web: Web) : Tool {
    override val name = "wikipedia"
    override val searches = true
    override val about = "the encyclopedia: who somebody is or was, what something is, history, countries and places. Give its name."
    override val shown = listOf("Who was Ioannis Kapodistrias?" to "Ioannis Kapodistrias", "Ποιος ήταν ο Οδυσσέας Ελύτης;" to "Οδυσσέας Ελύτης")
    override val online = true

    override fun ready(): Boolean = web.open()

    override suspend fun use(input: String): String {
        val wanted = input.trim().trim('"', '\'', '«', '»', '?', '.')
        if (wanted.length < 2) throw ToolException(Deed.Outcome.REFUSED, "Give the name of what to look up.")
        // In the language of whoever asks, and in the one that has an article about nearly everything.
        for (site in if (isGreek(wanted)) listOf("el", "en") else listOf("en")) {
            val found = Json.read(
                web.read(
                    "https://$site.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch=${Web.asked(wanted)}&gsrlimit=3" +
                        "&prop=extracts&exintro=1&explaintext=1&exchars=$LENGTH&redirects=1&format=json&formatversion=2",
                    most = 200_000,
                ).text,
            )
            val pages = found.of("query").of("pages").items().sortedBy { it.of("index").number() ?: Double.MAX_VALUE }
            val page = pages.firstOrNull { it.of("extract").word() != null } ?: continue
            val title = page.of("title").word() ?: continue
            return buildString {
                append("$title (${address(site, title)})\n")
                append(page.of("extract").word().orEmpty().trim())
                val others = pages.filter { it !== page }.mapNotNull { it.of("title").word() }
                if (others.isNotEmpty()) append("\n\nOther articles: ${others.joinToString("; ")}.")
            }
        }
        throw ToolException(Deed.Outcome.NOTHING, "The encyclopedia has nothing about \"$wanted\".")
    }

    companion object {
        private const val LENGTH = 1_200

        internal fun address(site: String, title: String): String =
            "https://$site.wikipedia.org/wiki/" + Web.asked(title.replace(' ', '_')).replace("+", "%20")
    }
}

/** Reads a page of the internet: what it says, without what it looks like. */
class Reader(private val web: Web) : Tool {
    override val name = "page"
    override val about = "reads a page of the internet. Give its address."
    override val shown = listOf("What does example.org/news say today?" to "example.org/news", "Τι γράφει η σελίδα example.gr/nea;" to "example.gr/nea")
    override val online = true
    override val fetches = true

    override fun ready(): Boolean = web.open()

    override suspend fun use(input: String): String {
        val written = input.trim().trimStart('<', '"', '\'', '(', '[', ' ').trimEnd('>', '"', '\'', ')', ']', ' ', '.', ',', ';')
        if (Places.host(written) == null) throw ToolException(Deed.Outcome.REFUSED, "This is not an address. Give one like example.org/news.")
        // Whoever leaves out how an address begins means the way that is encrypted, and so does this.
        val address = "https://" + written.substringAfter("://")
        val page = web.read(address)
        val text = when {
            page.kind.contains("html") || (page.kind.isEmpty() && page.text.contains("<html", ignoreCase = true)) -> {
                val title = Html.title(page.text)
                val said = Html.text(page.text)
                if (title.isNotEmpty() && !said.startsWith(title)) "$title\n$said" else said
            }
            page.kind.endsWith("xml") && page.text.contains("<item", ignoreCase = true) ->
                Feed.items(page.text, 12).joinToString("\n") { "- ${it.title}" + if (it.text.isEmpty() || it.text == it.title) "" else ": ${clipped(it.text, 200)}" }
            else -> page.text.trim()
        }
        if (text.isBlank()) throw ToolException(Deed.Outcome.NOTHING, "The page at ${Places.host(address)} has no text that can be read.")
        return clipped(text, LENGTH)
    }

    companion object {
        private const val LENGTH = 1_700
    }
}

/** Everything an agent can do besides thinking. */
object Hands {
    /**
     * In the order in which a model is told of them: what is asked for most comes first. After the
     * tools that every task hears of come those for one kind of question each, see [Sense]: what is
     * about the owner of the [phone] first, then what is about the phone, then what is only computed.
     */
    fun all(
        web: Web,
        locale: () -> Locale = Locale::getDefault,
        zone: () -> ZoneId = ZoneId::systemDefault,
        clock: () -> Instant = Instant::now,
        phone: Phone = Phone(),
        chance: Random = SecureRandom(),
    ): List<Tool> = listOf(Weather(web), News(web, locale, zone), Search(web), Encyclopedia(web), Reader(web), Calculator()) + senses(zone, clock, phone, chance) + looking(web, zone, clock, phone)

    /**
     * The tools that look one kind of thing up on the internet: what a currency is worth, how the sea is, where
     * the earth shook. Only the last of them is told where the phone is, see [Around], and that one works for
     * its owner alone.
     */
    private fun looking(web: Web, zone: () -> ZoneId, clock: () -> Instant, phone: Phone): List<Tool> = listOfNotNull(
        Currency(web, clock, zone),
        Crypto(web, zone),
        Air(web),
        Sea(web, clock),
        Quakes(web, clock, zone),
        Place(web),
        Route(web),
        Dictionary(web),
        OnThisDay(web, clock, zone),
        phone.whereabouts?.let { Around(web, it) { phone.open("around") } },
        phone.whereabouts?.let { Outside(web, it, { phone.open("outside") }, clock, zone) },
    )

    private fun senses(zone: () -> ZoneId, clock: () -> Instant, phone: Phone, chance: Random): List<Tool> = reading(zone, clock, phone, chance) + doing(zone, clock, phone)

    /**
     * The tools that do something: at once what stays on the phone, like a reminder or its light. What reaches
     * somebody else, or opens another app, they get ready for the owner to set going, see [Phone.buttons].
     */
    private fun doing(zone: () -> ZoneId, clock: () -> Instant, phone: Phone): List<Tool> {
        val texting = Compose(phone.people, { phone.open("text") }).takeIf { phone.buttons }
        return listOfNotNull(
            phone.reminders?.let { Remind(it, { phone.open("remind") }, clock, zone) },
            phone.lamp?.let { Torch(it) { phone.open("torch") } },
            phone.speaker?.let { Volume(it) { phone.open("sound") } },
            Timer({ phone.open("timer") }, clock, zone).takeIf { phone.buttons },
            Dial(phone.people, { phone.open("dial") }).takeIf { phone.buttons },
            texting,
            phone.mates?.takeIf { phone.buttons }?.let { mates -> MeshMessage(mates, { phone.open("message") }) { task -> texting?.takes(task) == true } },
            Appointment({ phone.open("event") }, clock, zone).takeIf { phone.buttons },
            Launch(phone.programs, { phone.open("open") }).takeIf { phone.buttons },
            Navigate { phone.open("navigate") }.takeIf { phone.buttons },
        )
    }

    private fun reading(zone: () -> ZoneId, clock: () -> Instant, phone: Phone, chance: Random): List<Tool> = listOfNotNull(
        phone.diary?.let { Agenda(it, { phone.open("calendar") }, clock, zone) },
        phone.inbox?.let { Texts(it, { phone.open("sms") }, clock, zone) } ?: Texts(null, { false }, clock, zone).takeIf { "sms" in phone.leftOut },
        phone.callLog?.let { CallList(it, { phone.open("calls") }, clock, zone) },
        phone.people?.let { Contacts(it, { phone.open("contacts") }, clock, zone) },
        phone.notices?.let { Notifications(it, { phone.open("notifications") }, clock, zone) } ?: Notifications(null, { false }, clock, zone).takeIf { "notifications" in phone.leftOut },
        phone.chats?.let { Conversations(it, { phone.open("chats") }, clock, zone) },
        phone.neighbours?.let { Nearby(it) { phone.open("nearby") } },
        phone.ledger?.let { MeshNumbers(it) { phone.open("mesh") } },
        phone.whereabouts?.let { Location(it, { phone.open("location") }, clock, zone) },
        phone.battery?.let { BatteryLevel(it) { phone.open("battery") } },
        phone.pedometer?.let { Steps(it, { phone.open("steps") }, zone) },
        phone.sensors?.let { Compass(it) { phone.open("compass") } },
        phone.sensors?.let { Surroundings(it) { phone.open("sensors") } },
        phone.device?.let { Gadget(it, { phone.open("device") }, clock) },
        phone.radios?.let { Connections(it) { phone.open("network") } },
        phone.alarms?.let { AlarmClock(it, { phone.open("alarm") }, clock, zone, alone = !phone.buttons) },
        phone.programs?.let { Apps(it) { phone.open("apps") } },
        phone.jotter?.let { Notes(it, { phone.open("notes") }, clock, zone) },
        phone.jotter?.let { Lists(it, { phone.open("lists") }, clock) },
        Holidays(clock, zone),
        Sky(clock, zone),
        WorldClock(clock, zone),
        Dates(clock, zone),
        Units(),
        Loan(),
        Luck(chance),
        Letters(),
    )
}
