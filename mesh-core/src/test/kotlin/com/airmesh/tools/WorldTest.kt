package com.airmesh.tools

import com.airmesh.agents.Aside
import com.airmesh.agents.Deed
import com.airmesh.agents.Tool
import com.airmesh.agents.ToolException
import kotlinx.coroutines.runBlocking
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The tools that look one kind of thing up on the internet, with an internet that answers what the real
 * services answered one morning: which tasks each of them is for, what it asks, and what it says.
 */
class WorldTest {
    private val pocket = Pocket()
    private val web = World.web()
    private val tools = pocket.hands(web).filter { it.narrow && it.online }

    private fun tool(name: String): Tool = tools.first { it.name == name }

    private fun suited(task: String): List<String> = tools.filter { it.suits(task) }.map { it.name }

    private fun sure(task: String): List<String> = runBlocking { tools.filter { it.sure(task) }.map { it.name } }

    private fun said(name: String, task: String): String {
        val tool = tool(name)
        assertTrue(tool.suits(task), "$name is not for: $task")
        return Aside.bare(runBlocking { tool.use(tool.asked("", task)) })
    }

    /** Whether what a tool says to a task stands as it is, and no model makes an answer of it. */
    private fun stands(name: String, task: String): Boolean = tool(name).let { tool ->
        runBlocking { tool.use(tool.asked("", task)) }.let { Aside.marks(it) || tool.stands(Aside.bare(it)) }
    }

    private fun refused(name: String, task: String): ToolException = assertFailsWith<ToolException> { said(name, task) }

    /** The addresses that were asked for since the last look. */
    private fun asked(): List<String> = web.asked.toList().also { web.asked.clear() }

    @Test
    fun `the tools that look something up, each with tasks that it is for`() {
        assertEquals(listOf("currency", "crypto", "air", "sea", "quakes", "place", "route", "dictionary", "onthisday", "around", "outside"), tools.map { it.name })
        // What only the internet has at this moment, and what a model may know something of by itself.
        assertEquals(listOf("currency", "crypto", "air", "sea", "quakes", "route", "onthisday", "around", "outside"), tools.filter { it.live }.map { it.name })
        // The two that say where the phone is work for its owner alone, and each has a switch for that.
        assertEquals(listOf("around", "outside"), tools.filter { it.personal }.map { it.name })
        tools.forEach { tool ->
            assertTrue(tool.name.length <= Deed.MAX_NAME && tool.name.all { it in 'a'..'z' }, tool.name)
            assertTrue(tool.answers && tool.quoted && !tool.leads && !tool.fetches, tool.name)
            assertTrue(tool.ready(), "${tool.name} has a way to the internet")
            assertEquals(2, tool.shown.size, tool.name)
            tool.shown.forEach { (task, _) -> assertEquals(listOf(tool.name), sure(task), task) }
            assertTrue("«Ίντερνετ για τον πράκτορα»" in tool.away(true) && "\"Internet for the agent\"" in tool.away(false), tool.name)
        }
        // Without a way there, none of those that anybody may use is ready, and the owner's own waits for its switch alone.
        web.there = false
        assertEquals(listOf("around", "outside"), tools.filter { it.ready() }.map { it.name })
        web.there = true
        val shut = Pocket(hashSetOf("around")).hands(World.web()).first { it.name == "around" }
        assertFalse(shut.ready())
        assertEquals("Το εργαλείο «Κοντά μου» είναι κλειστό. Άνοιξέ το από τα εργαλεία του πράκτορα και ρώτα με ξανά.", shut.closed(true))
        // A phone that cannot say where it is has no such tool at all.
        assertEquals(emptyList(), Hands.all(World.web(), phone = Phone()).filter { it.name == "around" })
    }

    @Test
    fun `what a task is about decides who looks it up, and what is about something else is nobody's`() {
        Asking.clear.filter { (_, names) -> names.isNotEmpty() && names.split(' ').all { name -> tools.any { it.name == name } } }.also { assertTrue(it.size >= 24) }
            .forEach { (task, names) -> assertEquals(names.split(' '), sure(task), task) }
        listOf(
            // Money that is no rate of a currency.
            "Πόσο κάνουν 3 κιλά μήλα προς 2 ευρώ το κιλό;", "Πόσο κάνει η χρυσή λίρα;", "Γιατί ανεβαίνει το δολάριο;", "Να αγοράσω bitcoin;", "Τι είναι το bitcoin;",
            "Έχω 50 ευρώ, τι δώρο να πάρω;", "How much does a coffee cost in dollars in New York?",
            // The air and the sea as words.
            "Γράψε ένα ποίημα για τη θάλασσα", "Γιατί η θάλασσα είναι αλμυρή;", "Τι είναι το όζον;", "Πώς σχηματίζονται τα κύματα;", "Write a poem about the sea.",
            // The earth as a lesson, and long ago.
            "Τι είναι ο σεισμός;", "Πώς γίνονται οι σεισμοί;", "Τι να κάνω σε περίπτωση σεισμού;", "Πότε έγινε ο σεισμός της Λισαβόνας;", "Ο σεισμός του 1999 στην Αθήνα", "When was the big earthquake in Lisbon?",
            // People and things are in no atlas.
            "Πού είναι η Μαρία;", "Πού είναι ο Νίκος;", "Where is mom?", "Πού είναι τα κλειδιά μου;", "Πού είναι το κινητό μου;", "Πού είναι το πάρτι;",
            // No road leads there, and what keeps a timetable is on no map of roads.
            "Πόσο απέχει ο ήλιος από τη γη;", "Πόση ώρα θέλει το κοτόπουλο στον φούρνο;", "Πόση ώρα κάνει το πλοίο από τον Πειραιά στη Νάξο;", "How long is the flight from Athens to London?",
            // Near something else than the phone.
            "Είναι η Θεσσαλονίκη κοντά στην Αθήνα;", "Τι ώρα ανοίγουν οι τράπεζες;", "Τι είναι το φαρμακείο;",
        ).forEach { task -> assertEquals(emptyList(), suited(task), task) }
        // When the earth last shook somewhere is of these days all the same.
        assertEquals(listOf("quakes"), sure("Πότε έγινε ο τελευταίος σεισμός στην Κρήτη;"))
        // What needs a second look goes to a model, with the tool that may be meant.
        assertEquals(listOf("place"), suited("Πού είναι το Λιτόχωρο;"))
        assertEquals(emptyList(), sure("Πού είναι το Λιτόχωρο;"), "A name that this phone has never heard of may be that of a person")
        assertEquals(listOf("route") to emptyList(), suited("Πόσο απέχει το Λιτόχωρο από τον Βόλο;") to sure("Πόσο απέχει το Λιτόχωρο από τον Βόλο τελικά;"))
    }

    @Test
    fun `what a currency is worth is taken from the table of the central bank`() {
        assertEquals(
            "100 δολάρια ΗΠΑ = 95,75 ευρώ.\n1 δολάριο ΗΠΑ = 0,9575 ευρώ · 1 ευρώ = 1,0444 δολάρια ΗΠΑ.\n" +
                "Ισοτιμίες αναφοράς της Ευρωπαϊκής Κεντρικής Τράπεζας, χθες, Δευτέρα 28 Δεκεμβρίου. Σε τράπεζα ή ανταλλακτήριο η τιμή είναι λίγο χειρότερη.",
            said("currency", "Πόσα ευρώ είναι 100 δολάρια;"),
        )
        assertEquals(listOf("https://www.ecb.europa.eu/stats/eurofxref/eurofxref-daily.xml"), asked(), "It asks for the table, and says nothing of what it wants from it")
        assertEquals(
            "250 British pounds = 301.57 euros.\n1 British pound = 1.2063 euros · 1 euro = 0.829 British pounds.\n" +
                "Reference rates of the European Central Bank, yesterday, Monday 28 December. A bank or an exchange office gives a little less.",
            said("currency", "How much is 250 pounds in euros?"),
        )
        // Neither of the two is the euro: across it.
        assertTrue(said("currency", "100 dollars in yen").startsWith("100 US dollars = 15,626 Japanese yen.\n1 US dollar = 156.26 Japanese yen"))
        assertTrue(said("currency", "Πόσο έχει το δολάριο;").startsWith("1 δολάριο ΗΠΑ = 0,9575 ευρώ · 1 ευρώ = 1,0444 δολάρια ΗΠΑ.\nΙσοτιμίες αναφοράς"))
        assertTrue(said("currency", "Τι ισοτιμίες έχουμε σήμερα;").startsWith("1 ευρώ = 1,0444 δολάρια ΗΠΑ · 0,829 λίρες Αγγλίας · 0,941 ελβετικά φράγκα · 36,74 τουρκικές λίρες · 163,2 γιεν Ιαπωνίας.\n"))
        // What the answer has to say is the sum, whatever else a model adds.
        val found = said("currency", "Πόσα ευρώ είναι 100 δολάρια;")
        assertTrue(tool("currency").says("Είναι 95,75 ευρώ.", found, "") && !tool("currency").says("Περίπου 92 ευρώ.", found, ""))
        // A table that cannot be read is no answer.
        val broken = Currency(CannedWeb("eurofxref" to "<html>Service unavailable</html>"), { pocket.now }, { pocket.zone })
        assertEquals(Deed.Outcome.FAILED, assertFailsWith<ToolException> { runBlocking { broken.use("Πόσα ευρώ είναι 100 δολάρια;") } }.outcome)
        // And one without the currency that was asked for says so.
        val few = Currency(CannedWeb("eurofxref" to "<Cube time='2026-12-28'><Cube currency='USD' rate='1.0444'/></Cube>"), { pocket.now }, { pocket.zone })
        assertTrue("no rate for" in runBlocking { few.use("How much is 250 pounds in euros?") })
    }

    @Test
    fun `what a coin of the internet costs is asked where it is traded`() {
        assertEquals(
            "Bitcoin (BTC): 88.012 € τώρα. Τελευταίο 24ωρο: +1,2%, από 86.501 έως 89.100 €.\nΤιμές από το Coinbase. Αλλάζουν από λεπτό σε λεπτό.",
            said("crypto", "Πόσο κάνει το bitcoin;"),
        )
        assertEquals(listOf("https://api.coinbase.com/v2/prices/BTC-EUR/spot", "https://api.exchange.coinbase.com/products/BTC-EUR/stats"), asked())
        assertEquals(
            "Bitcoin (BTC): 0.5 BTC = €44,006, at €88,012 each. Last 24 hours: +1.2%, between €86,501 and €89,100.\nPrices from Coinbase. They change by the minute.",
            said("crypto", "How much is 0.5 BTC?"),
        )
        // In the money that was named, and without the day where the exchange does not tell it.
        assertEquals("Ethereum (ETH): 2 ETH = 6.894 \$, με 3.447 \$ το ένα.\nΤιμές από το Coinbase. Αλλάζουν από λεπτό σε λεπτό.", said("crypto", "Πόσα δολάρια είναι 2 ether;"))
        // All of them is the best known ones, as far as they are traded.
        assertEquals("Bitcoin (BTC): 88.012 € τώρα.\nEthereum (ETH): 3.300 € τώρα.\nΤιμές από το Coinbase. Αλλάζουν από λεπτό σε λεπτό.", said("crypto", "Πώς πάνε τα κρύπτο;"))
        // Where people do not pay in euros, in dollars.
        val abroad = Crypto(World.web()) { ZoneId.of("America/New_York") }
        assertEquals("Coinbase has no price for BTC in USD.", assertFailsWith<ToolException> { runBlocking { abroad.use("bitcoin price") } }.message)
        val nothing = refused("crypto", "Πόσο έχει το solana;")
        assertEquals(Deed.Outcome.NOTHING to "Coinbase has no price for SOL in EUR.", nothing.outcome to nothing.message)
        // Money of the internet is none of the central bank.
        assertEquals(listOf("crypto"), suited("Πόσα δολάρια είναι 2 ether;"))
    }

    @Test
    fun `the air over a town`() {
        assertEquals(
            "Σκόνη από την έρημο: αρκετή (85).\n" +
                "Ποιότητα αέρα, Αθήνα, τώρα (09:00): μέτρια, δείκτης 52 στην ευρωπαϊκή κλίμακα (έως 20 καλή, πάνω από 100 εξαιρετικά κακή).\n" +
                "Μικροσωματίδια PM2,5: 18 · PM10: 31 · διοξείδιο του αζώτου: 25 · όζον: 48 · διοξείδιο του θείου: 3 (μικρογραμμάρια στο κυβικό μέτρο).\n" +
                "Δείκτης UV τώρα: 1 (χαμηλός), σήμερα έως 2 (χαμηλός).",
            said("air", "Έχει αφρικανική σκόνη σήμερα στην Αθήνα;"),
        )
        val address = asked().single()
        assertTrue(address.startsWith("https://air-quality-api.open-meteo.com/v1/air-quality?latitude=37.98") && "&current=european_aqi,pm10,pm2_5," in address, address)
        assertEquals(
            "Air quality in Milan now (09:00): moderate, index 52 on the European scale (up to 20 good, over 100 extremely poor).\n" +
                "Fine particles PM2.5: 18 · PM10: 31 · nitrogen dioxide: 25 · ozone: 48 · sulphur dioxide: 3 (micrograms in a cubic metre).\n" +
                "Dust from the desert: a lot (85).\nUV index now: 1 (low), up to 2 (low) today.",
            said("air", "How is the air quality in Milan today?"),
        )
        assertTrue(said("air", "UV index in Athens").startsWith("UV index now: 1 (low), up to 2 (low) today.\nAir quality in Athens now"))
        // Where the phone is, is not for this tool to say: without a town it asks for one.
        asked()
        assertEquals("Για ποια πόλη; Ρώτα με έτσι: πόσο καθαρός είναι ο αέρας στη Θεσσαλονίκη;", said("air", "Ποιότητα αέρα"))
        assertEquals(emptyList(), asked())
        // A village that the phone has never heard of is looked up by its name, and by nothing else.
        assertTrue(said("air", "Ποιότητα αέρα στο Λιτόχωρο").startsWith("Ποιότητα αέρα, Λιτόχωρο (Πιερία, Κεντρική Μακεδονία, Ελλάδα), τώρα (09:00): μέτρια"))
        assertEquals("https://geocoding-api.open-meteo.com/v1/search?name=Λιτόχωρο&count=8&language=el&format=json", asked().first())
        // How windy it is, is the weather.
        assertEquals(emptyList(), suited("Πώς είναι ο αέρας στη Θεσσαλονίκη;"))
        val found = said("air", "How is the air quality in Milan today?")
        assertTrue(tool("air").says("It is moderate, the index is 52.", found, "") && !tool("air").says("The air is good.", found, ""))
    }

    @Test
    fun `the sea in front of a place, and the wind where there is none`() {
        assertEquals(
            "Θάλασσα, Ραφήνα (Ανατολική Αττική, Αττική, Ελλάδα), τώρα (09:00): λίγο ταραγμένη, κύμα 0,8 μ. από βορειοανατολικά κάθε 4 δευτερόλεπτα. " +
                "Άνεμος βορειοανατολικός 5 μποφόρ (32 χλμ/ώρα), ριπές έως 49. Νερό 17 °C.\n" +
                "Σήμερα, Τρίτη 29 Δεκεμβρίου: κύμα έως 1,2 μ., άνεμος βορειοανατολικός έως 6 μποφόρ.\n" +
                "Αύριο, Τετάρτη 30 Δεκεμβρίου: κύμα έως 0,6 μ., άνεμος βόρειος έως 4 μποφόρ.\n" +
                "Μεθαύριο, Πέμπτη 31 Δεκεμβρίου: κύμα έως 2,1 μ., άνεμος βόρειος έως 7 μποφόρ.\n" +
                "Πρόγνωση για ανοιχτή θάλασσα: κοντά στην ακτή και μέσα σε κόλπους είναι πιο ήρεμη.",
            said("sea", "Πώς είναι η θάλασσα στη Ραφήνα;"),
        )
        assertEquals(listOf("geocoding-api.open-meteo.com", "marine-api.open-meteo.com", "api.open-meteo.com"), asked().map { it.substringAfter("https://").substringBefore('/') })
        assertEquals(
            "The sea at Mykonos now (09:00): slight, waves of 0.8 m from the north-east every 4 seconds. North-east wind, force 5 (32 km/h), gusts up to 49. Water 17 °C.\n" +
                "Today, Tuesday 29 December: waves up to 1.2 m, north-east wind up to force 6.\n" +
                "Tomorrow, Wednesday 30 December: waves up to 0.6 m, north wind up to force 4.\n" +
                "The day after tomorrow, Thursday 31 December: waves up to 2.1 m, north wind up to force 7.\n" +
                "A forecast for open water: close to the shore and in bays the sea is calmer.",
            said("sea", "How rough is the sea at Mykonos today?"),
        )
        // In the middle of a plain there is wind, and no sea: both are said.
        assertEquals(
            "Η πρόγνωση δεν γνωρίζει θάλασσα κοντά στο μέρος «Λάρισα». Ο άνεμος εκεί:\n" +
                "Τώρα (09:15): άνεμος βορειοανατολικός 5 μποφόρ (32 χλμ/ώρα), ριπές έως 49.\n" +
                "Σήμερα, Τρίτη 29 Δεκεμβρίου: άνεμος βορειοανατολικός έως 6 μποφόρ.\n" +
                "Αύριο, Τετάρτη 30 Δεκεμβρίου: άνεμος βόρειος έως 4 μποφόρ.\n" +
                "Μεθαύριο, Πέμπτη 31 Δεκεμβρίου: άνεμος βόρειος έως 7 μποφόρ.",
            said("sea", "Πόσα μποφόρ έχει στη Λάρισα;"),
        )
        assertEquals("Για ποιο μέρος; Ρώτα με έτσι: πώς είναι η θάλασσα αύριο στη Ραφήνα;", said("sea", "Θάλασσα"))
        // How strong a wind is, as sailors count.
        assertEquals(listOf(0, 1, 3, 5, 7, 8, 12), listOf(0.5, 3.0, 15.0, 32.4, 58.9, 62.0, 130.0).map { Told.beaufort(it) })
        assertEquals(listOf("βόρειος", "βορειοανατολικός", "νότιος", "βόρειος"), listOf(5.0, 41.0, 180.0, 350.0).map { Told.wind(it, true) })
    }

    @Test
    fun `where the earth shook, and where it was quiet`() {
        assertEquals(
            "Οι τελευταίοι σεισμοί στην Ελλάδα και γύρω της, τις τελευταίες 7 μέρες, από 2 Ρίχτερ και πάνω:\n" +
                "- σήμερα 08:50 (πριν από 24 λεπτά): 3,4 Ρίχτερ, 29 χλμ. νοτιοανατολικά από: Ηράκλειο, βάθος 10 χλμ.\n" +
                "- χθες 23:10: 2,6 Ρίχτερ, στην περιοχή: Αίγιο, βάθος 8 χλμ.\n" +
                "- 27/12 14:02: 4,1 Ρίχτερ, στην περιοχή: Κως, βάθος 12 χλμ.\n" +
                "Από το Ευρωμεσογειακό Σεισμολογικό Κέντρο. Τα πρώτα στοιχεία μετά από έναν σεισμό είναι εκτιμήσεις και αλλάζουν.",
            said("quakes", "Έγινε σεισμός πριν από λίγο;"),
        )
        assertEquals(
            listOf("https://www.seismicportal.eu/fdsnws/event/1/query?format=json&limit=6&minmag=2.0&minlat=33.5&maxlat=42.0&minlon=18.5&maxlon=30.5&start=2026-12-22T07:15:00&orderby=time&nodata=404"),
            asked(),
        )
        assertEquals(
            "The latest earthquakes in Crete, in the last 7 days, of magnitude 2 and more:\n" +
                "- today 08:50 (24 minutes ago): magnitude 3.4, 29 km south-east of Heraklion (Crete, Greece), 10 km deep\n" +
                "- yesterday 23:10: magnitude 2.6, at Aigio (Greece), 8 km deep\n" +
                "- 27/12 14:02: magnitude 4.1, at Kos (Dodecanese Is.-Turkey Border Reg), 12 km deep\n" +
                "From the European-Mediterranean Seismological Centre. The first numbers after an earthquake are estimates, and change.",
            said("quakes", "Was there an earthquake in Crete just now?"),
        )
        assertTrue("&minlat=34.3&maxlat=36.2&minlon=22.8&maxlon=27.0&" in asked().single())
        // Around a town, on the day that was asked about.
        assertTrue(said("quakes", "Σεισμός στη Λάρισα χθες").startsWith("Οι τελευταίοι σεισμοί σε ακτίνα 167 χλμ. από: Λάρισα, χθες, Δευτέρα 28 Δεκεμβρίου, από 2 Ρίχτερ και πάνω:\n"))
        asked().single().let { assertTrue(Regex("&lat=39\\.6\\d+&lon=22\\.4\\d+&maxradius=1\\.5&start=2026-12-27T22:00:00&end=2026-12-28T22:00:00&orderby=time").containsMatchIn(it), it) }
        // A town says more than the land around it.
        assertTrue(said("quakes", "Σεισμός στο Ηράκλειο Κρήτης").startsWith("Οι τελευταίοι σεισμοί σε ακτίνα 167 χλμ. από: Ηράκλειο,"))
        // A country that it knows by its borders, and one that it knows by its capital only.
        assertTrue(said("quakes", "Σεισμός στην Τουρκία").startsWith("Οι τελευταίοι σεισμοί στην Τουρκία, τις τελευταίες 7 μέρες, από 3 Ρίχτερ και πάνω:"))
        assertTrue(said("quakes", "Σεισμός στην Ελβετία").startsWith("Οι τελευταίοι σεισμοί σε ακτίνα 888 χλμ. από: Ζυρίχη, τις τελευταίες 7 μέρες, από 4 Ρίχτερ και πάνω:"))
        // The whole world, the strongest first, since this week began. The service says that there was none with a page that is not there.
        asked()
        assertEquals(
            "Κανένας σεισμός από 4,5 Ρίχτερ και πάνω στον κόσμο, από Δευτέρα 28 Δεκεμβρίου μέχρι σήμερα. " +
                "Από το Ευρωμεσογειακό Σεισμολογικό Κέντρο. Τα πρώτα στοιχεία μετά από έναν σεισμό είναι εκτιμήσεις και αλλάζουν.",
            said("quakes", "Ποιος ήταν ο μεγαλύτερος σεισμός στον κόσμο αυτή την εβδομάδα;"),
        )
        assertEquals(listOf("https://www.seismicportal.eu/fdsnws/event/1/query?format=json&limit=6&minmag=4.5&start=2026-12-27T22:00:00&orderby=magnitude&nodata=404"), asked())
        // Somebody who asks in English from a phone that is elsewhere is told of the world.
        val abroad = Quakes(World.web(), { pocket.now }, { ZoneId.of("America/New_York") })
        assertTrue(Aside.bare(runBlocking { abroad.use("Any earthquakes today?") }).startsWith("No earthquake of magnitude 4.5 or more in the world, today, Tuesday 29 December."))
        // The first line with a number in it is what an answer has to say.
        val found = said("quakes", "Έγινε σεισμός πριν από λίγο;")
        assertTrue(tool("quakes").says("Ναι, 3,4 Ρίχτερ κοντά στο Ηράκλειο.", found, "") && !tool("quakes").says("Όχι, κανένας.", found, ""))
    }

    @Test
    fun `where a place lies`() {
        assertEquals(
            "Λιτόχωρο (Πιερία, Κεντρική Μακεδονία, Ελλάδα).\nΣυντεταγμένες 40,1° Β, 22,51° Α · υψόμετρο 293 μ. · 7011 κάτοικοι.\nΣε ευθεία γραμμή 18,6 χλμ. νότια από: Κατερίνη.",
            said("place", "Πού είναι το Λιτόχωρο;"),
        )
        assertEquals(listOf("https://geocoding-api.open-meteo.com/v1/search?name=Λιτόχωρο&count=8&language=el&format=json"), asked())
        assertEquals(
            "Zermatt (Visp District, Valais, Switzerland).\nCoordinates 46.02° N, 7.75° E · 1620 m above the sea · 5802 people.\nAs the crow flies 126 km east of Geneva.",
            said("place", "Where is Zermatt?"),
        )
        // A town that the phone knows is the one that was meant, and needs nobody to say where it is near. What was asked about it comes first.
        assertEquals("Καλαμάτα (Μεσσηνία, Πελοπόννησος, Ελλάδα): 54.100 κάτοικοι.\nΣυντεταγμένες 37,04° Β, 22,11° Α · υψόμετρο 21 μ.", said("place", "Πόσους κατοίκους έχει η Καλαμάτα;"))
        assertEquals("Καλαμάτα (Μεσσηνία, Πελοπόννησος, Ελλάδα): υψόμετρο 21 μ.\nΣυντεταγμένες 37,04° Β, 22,11° Α · 54.100 κάτοικοι.", said("place", "Τι υψόμετρο έχει η Καλαμάτα;"))
        assertTrue(said("place", "What is the population of Zermatt?").startsWith("Zermatt (Visp District, Valais, Switzerland): 5802 people.\nCoordinates 46.02° N, 7.75° E · 1620 m above the sea.\n"))
        // Where the list of places is silent, what the phone knows itself, and that it does not know what was asked.
        assertEquals("Πάτρα.\nΣυντεταγμένες 38,25° Β, 21,73° Α.", said("place", "Πού είναι η Πάτρα;"))
        assertEquals("Πάτρα.\nΠόσους κατοίκους έχει, δεν το βρήκα.\nΣυντεταγμένες 38,25° Β, 21,73° Α.", said("place", "Πόσους κατοίκους έχει η Πάτρα;"))
        assertEquals("Patras.\nI did not find how high it lies.\nCoordinates 38.25° N, 21.73° E.", said("place", "What is the elevation of Patras?"))
        val nowhere = refused("place", "Where is Atlantis?")
        assertEquals(Deed.Outcome.NOTHING to "No place called \"Atlantis\" was found. Give the name of a town, a village, an island or a mountain.", nowhere.outcome to nowhere.message)
    }

    @Test
    fun `how far it is from one place to another`() {
        assertEquals(
            "Αθήνα → Πάτρα με αυτοκίνητο: 211 χλμ., περίπου 2 ώρες και 15 λεπτά χωρίς κίνηση και στάσεις.\nΣε ευθεία γραμμή 178 χλμ.\n" +
                "Υπολογισμένο στους δρόμους του χάρτη OpenStreetMap. Όπου η διαδρομή έχει πλοίο, μετρά όπως το γράφει ο χάρτης.",
            said("route", "Πόσο απέχει η Πάτρα από την Αθήνα;"),
        )
        asked().single().let { assertTrue(Regex("^https://routing\\.openstreetmap\\.de/routed-car/route/v1/driving/23\\.7\\d+,37\\.9\\d+;21\\.7\\d+,38\\.2\\d+\\?overview=false$").matches(it), it) }
        assertEquals(
            "Athens → Patras by car: 211 km (131 miles), about 2 hours and 15 minutes without traffic or stops.\n178 km as the crow flies.\n" +
                "Counted over the roads of OpenStreetMap. A stretch by ferry is counted as the map has it.",
            said("route", "How far is it from Athens to Patras by car?"),
        )
        // Whichever stands behind "from" is where the way begins.
        assertTrue(said("route", "Πόση ώρα είναι η Θεσσαλονίκη από την Καβάλα;").startsWith("Καβάλα → Θεσσαλονίκη με αυτοκίνητο:"))
        // Beyond an ocean there is no way by road, whatever road the service puts the far end on: both of them were asked.
        asked()
        assertEquals("Νέα Υόρκη → Αθήνα: δεν βρήκα δρόμο ανάμεσά τους. Σε ευθεία γραμμή 7926 χλμ.", said("route", "Πόσο απέχει η Αθήνα από τη Νέα Υόρκη;"))
        assertEquals(2, asked().size)
        // On foot, as the map counts a walk.
        asked()
        assertTrue(said("route", "Αθήνα Πάτρα με τα πόδια πόση ώρα;").startsWith("Αθήνα → Πάτρα με τα πόδια: 205 χλμ., περίπου 42 ώρες και 35 λεπτά.\n"))
        assertTrue("/routed-foot/" in asked().single())
        // Where no road is found, how far it is in a straight line is still true.
        assertEquals("Αθήνα → Πάτρα: δεν βρήκα δρόμο ανάμεσά τους. Σε ευθεία γραμμή 178 χλμ.", said("route", "Αθήνα Πάτρα με ποδήλατο πόσα χιλιόμετρα;"))
        // With one place only it asks from where: where the phone is, is not for this tool to say.
        asked()
        assertEquals("Από πού μέχρι πού; Ρώτα με έτσι: πόσο απέχει η Πάτρα από την Αθήνα;", said("route", "Πόσο απέχει η Πάτρα;"))
        assertEquals(emptyList(), asked())
        // Somebody who writes without capitals is understood, as far as the list of places knows the word.
        assertTrue(said("route", "πόσο απέχει το λιτόχωρο από την κατερίνη").startsWith("Κατερίνη → Λιτόχωρο (Πιερία, Κεντρική Μακεδονία, Ελλάδα) με αυτοκίνητο:"))
        assertEquals("Από πού μέχρι πού; Ρώτα με έτσι: πόσο απέχει η Πάτρα από την Αθήνα;", said("route", "Πόσο απέχει η Πάτρα τελικά;"))
        assertEquals("That is one and the same place.", said("route", "How far is Athens from Athens?"))
        assertEquals(listOf("850 m", "2.4 km", "211 km", "10 m"), listOf(0.85, 2.44, 211.4, 0.002).map { Told.far(it, false) })
        assertEquals(listOf("850 μ.", "2,4 χλμ.", "211 χλμ."), listOf(0.85, 2.44, 211.4).map { Told.far(it, true) })
    }

    @Test
    fun `what is around the phone, asked of a map that is told roughly where that is`() {
        assertEquals(
            "Φαρμακεία σε ακτίνα 1,5 χλμ. από εκεί που είσαι, από το πιο κοντινό:\n" +
                "- Φαρμακείο Παπαδάκη: 220 μ. βορειοανατολικά, Βουλής 12\n" +
                "- Φαρμακείο Συντάγματος: 290 μ. νοτιοδυτικά, ανοιχτά όλο το 24ωρο\n" +
                "- χωρίς όνομα στον χάρτη: 700 μ. βορειοανατολικά\n" +
                "Από τον χάρτη OpenStreetMap, που τον φτιάχνουν εθελοντές: μπορεί να του λείπει κάποιο μαγαζί, και τα ωράρια δεν τα ξέρει με σιγουριά.",
            said("around", "Πού είναι το πιο κοντινό φαρμακείο;"),
        )
        // The phone is at 37.9755, 23.7348. The map hears of a point a hundred metres or so from there, and of nothing else.
        assertEquals(listOf("https://overpass-api.de/api/interpreter?data=[out:json][timeout:10];(nwr[amenity~\"^(pharmacy)$\"](around:1500,37.976,23.735););out center tags 60;"), asked())
        assertEquals(
            "Pharmacies within 1.5 km of where you are, the nearest first:\n- Φαρμακείο Παπαδάκη: 220 m north-east, Βουλής 12\n" +
                "- Φαρμακείο Συντάγματος: 290 m south-west, open around the clock\n- without a name on the map: 700 m north-east\n" +
                "From the map of OpenStreetMap, which volunteers draw: it may miss a shop, and knows no opening hours for sure.",
            said("around", "Where is the nearest pharmacy?"),
        )
        // Nothing near: it looks further once, and says how far it looked.
        asked()
        assertTrue(said("around", "Βρες μου ένα βενζινάδικο εδώ κοντά").startsWith("Ο χάρτης δεν δείχνει βενζινάδικα σε ακτίνα 8 χλμ. από εκεί που είσαι. "))
        assertEquals(listOf("around:1500,37.976,23.735", "around:8000,37.976,23.735"), asked().map { it.substringAfter("](").substringBefore(")") })
        // Within what was said, counted from where the phone really is.
        assertEquals(
            listOf("Φαρμακεία σε ακτίνα 300 μ. από εκεί που είσαι, από το πιο κοντινό:", "- Φαρμακείο Παπαδάκη: 220 μ. βορειοανατολικά, Βουλής 12", "- Φαρμακείο Συντάγματος: 290 μ. νοτιοδυτικά, ανοιχτά όλο το 24ωρο"),
            said("around", "Φαρμακείο κοντά μου σε ακτίνα 300 μέτρα").lines().dropLast(1),
        )
        // Asked what there is, the things that people look for most, one of each.
        asked()
        assertTrue(said("around", "Τι έχει εδώ γύρω;").startsWith("Τι υπάρχει σε ακτίνα 800 μ. από εκεί που είσαι, το πιο κοντινό από κάθε είδος:\n- Φαρμακείο: Φαρμακείο Παπαδάκη: 220 μ. βορειοανατολικά, Βουλής 12\n"))
        assertTrue("nwr[amenity~\"^(pharmacy|atm|fuel|cafe|restaurant)$\"](around:800,37.976,23.735);nwr[shop~\"^(supermarket|bakery)$\"](around:800,37.976,23.735);" in asked().single())
        // A phone that does not know where it is says so, and asks nobody.
        pocket.spot = null
        assertEquals("Το κινητό δεν ξέρει πού βρίσκεται αυτή τη στιγμή. Άνοιξε την τοποθεσία του ή βγες κάπου που να βλέπει ουρανό.", said("around", "Υπάρχει ΑΤΜ κοντά μου;"))
        assertEquals(emptyList(), asked())
        // And without a way to the internet there is nothing to look at.
        web.there = false
        assertEquals(Deed.Outcome.OFFLINE, refused("around", "Υπάρχει ΑΤΜ κοντά μου;").outcome)
    }

    @Test
    fun `the weather where the phone is, for a task that names no place`() {
        assertEquals(
            "Ο καιρός εκεί που είσαι (Αθήνα):\n" +
                "Τώρα, εκεί η ώρα είναι 09:15: 12 °C (αίσθηση 10 °C), λίγα σύννεφα, άνεμος 14 χλμ/ώρα, υγρασία 71%.\n" +
                "Σήμερα: από 8 έως 14 °C, ασθενής βροχή, 3,4 χιλιοστά βροχής (πιθανότητα 80%).\n" +
                "Αύριο, Τετάρτη 30 Δεκεμβρίου: από 8 έως 15 °C, συννεφιά, χωρίς βροχή.",
            said("outside", "Τι καιρό κάνει;"),
        )
        // The phone is at 37.9755, 23.7348. The weather service hears of a point a kilometre or so from there, and of nothing else.
        assertEquals(
            listOf(
                "https://api.open-meteo.com/v1/forecast?latitude=37.98&longitude=23.73&current=temperature_2m,apparent_temperature,relative_humidity_2m,precipitation,weather_code,wind_speed_10m" +
                    "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max,wind_speed_10m_max&timezone=auto&forecast_days=7",
            ),
            asked(),
        )
        // The day that was asked about, and nothing else.
        assertEquals("Ο καιρός εκεί που είσαι (Αθήνα):\nΑύριο, Τετάρτη 30 Δεκεμβρίου: από 8 έως 15 °C, συννεφιά, χωρίς βροχή.", said("outside", "Θα βρέξει αύριο;"))
        assertEquals(
            "The weather where you are (Athens):\nSaturday 2 January: 9 to 13 °C, light rain showers, 6.2 mm of rain (chance 85%), wind up to 35 km/h.",
            said("outside", "Will it rain on Saturday?"),
        )
        // Of a week that the forecast only reaches the first day of, that day, and where the forecast ends.
        assertEquals(
            "Ο καιρός εκεί που είσαι (Αθήνα):\nΔευτέρα 4 Ιανουαρίου: από 5 έως 13 °C, καθαρός ουρανός, χωρίς βροχή.\nΗ πρόγνωση φτάνει έως Δευτέρα 4 Ιανουαρίου 2027, όχι πιο μακριά.",
            said("outside", "Τι καιρό θα κάνει την επόμενη εβδομάδα;"),
        )
        assertEquals("Η πρόγνωση φτάνει από σήμερα έως Δευτέρα 4 Ιανουαρίου 2027, όχι πιο μακριά.", said("outside", "Τι καιρό θα κάνει στις 20 Ιανουαρίου;"))
        // The question from a phone that was told where it is for an answer: what to wear is asked of the weather, and not of a map.
        val wear = "Τι ρούχα να βάλω σήμερα εδώ που είμαι"
        assertEquals(listOf("outside"), suited(wear))
        assertEquals(listOf("outside"), sure(wear), "What to put on follows from how warm it is, and no model is asked")
        assertFalse(runBlocking { tool("outside").feeds(wear) })
        assertEquals(
            "Μπουφάν με πουλόβερ ή φούτερ από μέσα: η μέρα έχει από 8 έως 14 °C. Πάρε και ομπρέλα: έρχεται βροχή.\n" +
                "Ο καιρός εκεί που είσαι (Αθήνα):\nΤώρα, εκεί η ώρα είναι 09:15: 12 °C (αίσθηση 10 °C), λίγα σύννεφα, άνεμος 14 χλμ/ώρα, υγρασία 71%.\n" +
                "Σήμερα: από 8 έως 14 °C, ασθενής βροχή, 3,4 χιλιοστά βροχής (πιθανότητα 80%).",
            said("outside", wear),
        )
        assertEquals(
            "A jacket with a sweater under it: the day has 8 to 15 °C.\nThe weather where you are (Athens):\nTomorrow, Wednesday 30 December: 8 to 15 °C, overcast, dry.",
            said("outside", "What should I wear tomorrow?"),
        )
        // For something, a model says what to put on, and reads the same for it. The weather stands below what it makes of that.
        val wedding = "Τι να φορέσω στον γάμο αύριο;"
        assertEquals(emptyList(), sure(wedding))
        assertTrue(runBlocking { tool("outside").feeds(wedding) })
        assertTrue(said("outside", wedding).startsWith("Μπουφάν με πουλόβερ ή φούτερ από μέσα: η μέρα έχει από 8 έως 15 °C.\n"), said("outside", wedding))
        assertFalse(tool("outside").says("Βάλε κοστούμι.", said("outside", wedding), wedding), "The weather stands below what a model makes of it")
        // Whether to take an umbrella is said by the rain of the day, today where no day is said, and nobody has to weigh that.
        val here = "Ο καιρός εκεί που είσαι (Αθήνα):"
        listOf("Να πάρω ομπρέλα;", "Πρέπει να πάρω ομπρέλα σήμερα;", "Χρειάζεται ομπρέλα;").forEach { umbrella ->
            assertEquals(listOf("outside"), sure(umbrella), umbrella)
            assertFalse(runBlocking { tool("outside").feeds(umbrella) }, umbrella)
            assertEquals("Ναι, θα χρειαστεί: έρχεται βροχή.\n$here\nΣήμερα: από 8 έως 14 °C, ασθενής βροχή, 3,4 χιλιοστά βροχής (πιθανότητα 80%).", said("outside", umbrella), umbrella)
        }
        assertEquals("Όχι, δεν θα χρειαστεί: δεν φαίνεται βροχή.\n$here\nΑύριο, Τετάρτη 30 Δεκεμβρίου: από 8 έως 15 °C, συννεφιά, χωρίς βροχή.", said("outside", "Χρειάζομαι ομπρέλα αύριο;"))
        assertEquals(
            "Yes, you will need it: rain is expected.\nThe weather where you are (Athens):\nSaturday 2 January: 9 to 13 °C, light rain showers, 6.2 mm of rain (chance 85%), wind up to 35 km/h.",
            said("outside", "Should I take a raincoat on Saturday?"),
        )
        // A day that may or may not be wet: two tenths of a millimetre, with a chance of forty in a hundred.
        said("outside", "Do I need an umbrella on Sunday?").let { said ->
            assertTrue(said.startsWith("To be safe, yes: it may rain.\nThe weather where you are (Athens):\nSunday 3 January: ") && said.endsWith("0.2 mm of rain (chance 40%)."), said)
        }
        // How much falls and how likely that is need not agree. Three days as the service really told them on 31 December
        // 2026: 2.4 millimetres with a chance of 24 in a hundred, two tenths with 8, and none with 49.
        fun umbrella(falls: String, chance: String) = Forecast.wet(Json.read("""{"daily":{"time":["2027-01-03"],"weather_code":[80],"temperature_2m_min":[13.0],"temperature_2m_max":[16.0],"precipitation_sum":[$falls],"precipitation_probability_max":[$chance]}}"""), false, 0)
        assertEquals("To be safe, yes: it may rain.", umbrella("2.4", "24"))
        assertEquals("Probably not: there is only a small chance of a little rain.", umbrella("0.2", "8"))
        assertEquals("To be safe, yes: it may rain.", umbrella("0.0", "49"))
        assertEquals("Yes, you will need it: rain is expected.", umbrella("11.9", "100"))
        assertEquals("No, you will not need it: no rain is expected.", umbrella("0.0", "10"))
        // Without a chance the millimetres decide, and without either nobody says anything.
        assertEquals("Yes, you will need it: rain is expected.", umbrella("3.0", "null"))
        assertEquals("To be safe, yes: it may rain.", umbrella("0.4", "null"))
        assertEquals(null, umbrella("null", "null"))
        // Over two days each is told as it is, and the reader sees which is wet.
        said("outside", "Να πάρω ομπρέλα το Σαββατοκύριακο;").let { said ->
            assertTrue(said.startsWith("$here\nΣάββατο 2 Ιανουαρίου: ") && "\nΚυριακή 3 Ιανουαρίου: " in said && "θα χρειαστεί" !in said, said)
        }
        // With what for, it is for a model again, which reads the weather for it.
        listOf("Να πάρω ομπρέλα για το γήπεδο;", "Γιατί να πάρω ομπρέλα;").forEach { more -> assertEquals(emptyList(), sure(more), more) }
        assertTrue(runBlocking { tool("outside").feeds("Να πάρω ομπρέλα για το γήπεδο;") })
        // What is asked about by name is answered with yes or no first, and the umbrella with it where that was asked as well.
        fun first(task: String) = said("outside", task).lines().first()
        assertEquals("Ναι. Μπουφάν με πουλόβερ ή φούτερ από μέσα: η μέρα έχει από 8 έως 14 °C. Πάρε και ομπρέλα: έρχεται βροχή.", first("Να πάρω ομπρέλα και μπουφάν;"))
        assertEquals("Yes. A jacket with a sweater under it: the day has 8 to 15 °C. An umbrella you will not need: no rain is expected.", first("Should I take an umbrella and a jacket tomorrow?"))
        assertEquals("Όχι, δεν θα χρειαστεί. Μπουφάν με πουλόβερ ή φούτερ από μέσα: η μέρα έχει από 8 έως 15 °C.", first("Χρειάζομαι κασκόλ αύριο;"))
        assertEquals("Μάλλον όχι. Μπουφάν με πουλόβερ ή φούτερ από μέσα: η μέρα έχει από 8 έως 15 °C.", first("Να βάλω κοντομάνικο αύριο;"))
        assertEquals("Καλύτερα όχι: έρχεται βροχή.", first("Να απλώσω μπουγάδα σήμερα;"))
        assertEquals("Ναι: δεν φαίνεται βροχή.", first("Να απλώσω μπουγάδα αύριο;"))
        // Over more days than one, for all of them.
        assertTrue(first("Τι να φορέσω το Σαββατοκύριακο;").let { ": οι μέρες έχουν από " in it && it.endsWith(" Πάρε και ομπρέλα: έρχεται βροχή.") }, first("Τι να φορέσω το Σαββατοκύριακο;"))
        // How strong the sun is, is not in this forecast. A model says whether to take something against it.
        assertEquals(emptyList(), sure("Χρειάζομαι αντηλιακό σήμερα;"))
        // From the coldest day to the warmest, with the wind and with what a day changes.
        fun dressed(low: Int, high: Int, wind: Int = 10, falls: Double = 0.0, chance: Int = 0, cool: Boolean = false) = Forecast.dressed(
            Json.read("""{"daily":{"time":["2027-01-03"],"weather_code":[3],"temperature_2m_min":[$low],"temperature_2m_max":[$high],"precipitation_sum":[$falls],"precipitation_probability_max":[$chance],"wind_speed_10m_max":[$wind]}}"""),
            false, 0..0, cool, "", umbrella = false,
        )
        assertEquals("A heavy coat with a thick sweater under it, a hat, a scarf and gloves: the day has -8 to -1 °C. Rain or snow is expected: take an umbrella, and shoes that keep the water out.", dressed(-8, -1, falls = 4.0, chance = 90))
        assertEquals("A warm coat with a sweater under it, and a scarf: the day has 1 to 6 °C.", dressed(1, 6))
        // Athens on the day that this was written, by day and before the sun is up.
        assertEquals("A jacket with a sweater under it: the day has 4 to 15 °C. Better in layers, as that is a wide range.", dressed(4, 15))
        assertEquals("A warm coat with a sweater under it, and a scarf: the day has 2 to 12 °C. Better in layers, as that is a wide range.", dressed(2, 12, cool = true))
        assertEquals("A light jacket or a cardigan over long sleeves: the day has 11 to 18 °C. It is windy, up to 55 km/h: something that keeps the wind out.", dressed(11, 18, wind = 55))
        assertEquals("Long sleeves, or a T-shirt with a cardigan over it: the day has 15 to 23 °C. To be safe, take an umbrella as well: it may rain.", dressed(15, 23, falls = 2.4, chance = 24))
        assertEquals("A T-shirt, and something thin for the evening: the day has 18 to 28 °C.", dressed(18, 28))
        assertEquals("Light clothes, and a hat against the sun: the day has 25 to 38 °C.", dressed(25, 38, wind = 60))
        assertEquals(null, Forecast.dressed(Json.read("""{"daily":{"time":["2027-01-03"],"temperature_2m_min":[null],"temperature_2m_max":[null]}}"""), false, 0..0, false, "", umbrella = false))
        // A place that is named is for the tool that looks the weather of places up, and so are the clothes for a journey.
        listOf("Τι καιρό έχει στην Αθήνα;", "Θα βρέξει αύριο στην Πάτρα;", "What's the weather in London?", "Τι να φορέσω αύριο στη Θεσσαλονίκη;", "Τι καιρό έχει στην Ελάτη;").forEach {
            assertEquals(emptyList(), suited(it), it)
        }
        // Some way out of a town it says which one it knows nearby, and far from any it names none.
        pocket.spot = Spot(38.0145, 23.676, pocket.now, within = 12.0)
        asked()
        assertTrue(said("outside", "Τι καιρό κάνει;").startsWith("Ο καιρός εκεί που είσαι (πιο κοντινή πόλη που ξέρω: Αθήνα):\nΤώρα"))
        assertTrue("latitude=38.01&longitude=23.68&" in asked().single())
        pocket.spot = Spot(-45.0, -30.0, pocket.now)
        assertTrue(said("outside", "What is the weather like?").startsWith("The weather where you are:\nNow"))
        // A phone that does not know where it is says so, and asks nobody.
        pocket.spot = null
        asked()
        assertEquals("Το κινητό δεν ξέρει πού βρίσκεται αυτή τη στιγμή. Άνοιξε την τοποθεσία του ή γράψε μου το μέρος.", said("outside", "Τι καιρό κάνει;"))
        assertEquals(emptyList(), asked())
        web.there = false
        assertEquals(Deed.Outcome.OFFLINE, refused("outside", "Τι καιρό κάνει;").outcome)
        // Closed, as it is until its owner opens it, it says how to ask without it.
        val shut = Pocket(hashSetOf("outside")).hands(World.web()).first { it.name == "outside" }
        assertFalse(shut.ready())
        assertEquals(
            "Το εργαλείο «Καιρός εδώ» είναι κλειστό. Άνοιξέ το από τα εργαλεία του πράκτορα και ρώτα με ξανά. Ή γράψε μου και το μέρος, για παράδειγμα «στην Αθήνα».",
            shut.closed(true),
        )
        assertEquals(
            "The tool \"Weather here\" is switched off. Switch it on in the tools of the agent and ask me again. Or name the place as well, for example \"in Athens\".",
            shut.closed(false),
        )
        assertEquals(emptyList(), Hands.all(World.web(), phone = Phone()).filter { it.name == "outside" })
    }

    @Test
    fun `where the phone is, is told to nobody but the two tools that have a switch for it`() {
        // Somewhere that no town of the phone's own table lies, so that nothing looks like it by chance.
        pocket.spot = Spot(38.4321, 22.8765, pocket.now, within = 12.0)
        val exact = listOf("38.4321", "22.8765")
        // To a hundred metres or so, which the map of what is around hears, and to a kilometre or so, which the weather hears.
        val near = listOf("38.432", "22.877", "22.876")
        val rough = listOf("38.43", "22.88", "22.87")
        var maps = 0
        var skies = 0
        (Asking.clear.map { it.first } + Asking.all + Asking.traps + Asking.fed.map { it.first }).forEach { task ->
            tools.filter { it.suits(task) }.forEach { tool ->
                try {
                    runBlocking { tool.use(tool.asked("", task)) }
                } catch (e: ToolException) {
                    // Nothing found is an answer as well.
                }
                val addresses = asked()
                assertTrue(addresses.none { address -> exact.any { it in address } }, "${tool.name} / $task: $addresses")
                when (tool.name) {
                    "around" -> maps += addresses.size
                    "outside" -> {
                        skies += addresses.size
                        assertTrue(addresses.all { "latitude=38.43&longitude=22.88&" in it } && addresses.none { address -> near.any { it in address } }, "$task: $addresses")
                    }
                    else -> assertTrue(addresses.none { address -> rough.any { it in address } }, "${tool.name} / $task: $addresses")
                }
            }
        }
        assertTrue(maps > 0 && skies > 0, "Both of them were asked something: $maps, $skies")
    }

    @Test
    fun `what a word means, from the dictionary of whoever asks`() {
        val greek = "https://el.wiktionary.org/w/api.php?action=query&prop=extracts&redirects=1&format=json&formatversion=2"
        val eudaimonia = "ευδαιμονία (ουσιαστικό):\n1. η έντονη ευτυχία\n2. η κατάσταση άνθισης, καλής τύχης, επιτυχημένης κοινωνικής κατάστασης\nΑπό το Βικιλεξικό."
        assertEquals(eudaimonia, said("dictionary", "Τι σημαίνει η λέξη ευδαιμονία;"))
        // The dictionary hears of the word, and of nothing else.
        assertEquals(listOf("$greek&titles=ευδαιμονία"), asked())
        // A word of every day, with an example below some of its meanings: the examples are none, and neither is what
        // the page lists further down, or what the word meant in an older Greek. Of many meanings the first four are told.
        val runs = "τρέχω (ρήμα):\n1. χρησιμοποιώ τα πόδια μου για να κινηθώ γρήγορα\n2. συμμετέχω σε αγώνα δρόμου ή ταχύτητας\n" +
            "3. ενεργώ με ταχύτητα για να αντιμετωπίσω κάτι επείγον, σπεύδω\n4. (μεταφορικά) κινούμαι, μεταβάλλομαι με ταχύτητα\nΑπό το Βικιλεξικό."
        assertEquals(runs, said("dictionary", "Τι σημαίνει η λέξη τρέχω;"))
        assertEquals(listOf("$greek&titles=τρέχω"), asked())
        // A form of that verb has no page of its own. The dictionary is asked to look for it, and what it finds is the
        // verb: that is told, as the nearest that there is.
        assertEquals("Το «τρέχει» δεν έχει δικό του λήμμα. Το πιο κοντινό είναι το «τρέχω»:\n$runs", said("dictionary", "Τι σημαίνει η λέξη τρέχει;"))
        assertEquals(listOf("$greek&titles=τρέχει", "$greek&generator=search&gsrlimit=1&gsrsearch=τρέχει"), asked())
        // But not whatever a search finds first: a word that does not begin like the one asked about is another word.
        assertEquals(Deed.Outcome.NOTHING, refused("dictionary", "Τι σημαίνει η λέξη τραπεζάκι;").outcome)
        assertEquals(listOf("$greek&titles=τραπεζάκι", "$greek&generator=search&gsrlimit=1&gsrsearch=τραπεζάκι"), asked())
        listOf("τρέχει" to "τρέχω", "τρέχουμε" to "τρέχω", "παιδιά" to "παιδί", "όμορφη" to "όμορφος", "γάτες" to "γάτα", "θάλασσες" to "θάλασσα", "ανθρώπων" to "άνθρωπος")
            .forEach { (form, listed) -> assertTrue(Dictionary.akin(form, listed), "$form is a form of $listed") }
        listOf("και" to "καιρός", "τραπεζάκι" to "τρέχω", "μήλο" to "μηλόπιτα", "ευδεμονία" to "ευδαιμονία", "καλή μέρα" to "καλή", "τρέχω" to "τρεχαντήρι")
            .forEach { (asked, found) -> assertFalse(Dictionary.akin(asked, found), "$found is not what $asked is a form of") }
        // A word that was written without its accent is looked for, and what is found is the same word letter by letter.
        assertEquals(eudaimonia, said("dictionary", "τι σημαινει ευδαιμονια"))
        assertEquals(listOf("$greek&titles=ευδαιμονια", "$greek&generator=search&gsrlimit=1&gsrsearch=ευδαιμονια"), asked())
        // A word of another language, asked about in Greek, is explained in Greek.
        assertEquals(
            "serendipity (ουσιαστικό):\n1. σερεντίπιτι, απρόσμενη τυχαία ανακάλυψη\n2. (κυρίως στους επιστημονικούς τομείς) τύχη, καλοτυχία, τυχαιότητα για αναπάντεχες ανακαλύψεις\n" +
                "3. το ταλέντο, η φυσική ικανότητα κάποιου να κάνει τέτοιες ανακαλύψεις\nΑπό το Βικιλεξικό.",
            said("dictionary", "Τι θα πει Serendipity;"),
        )
        assertEquals(listOf("$greek&titles=Serendipity", "$greek&titles=serendipity"), asked())
        // Asked about in English, from the English one: its meanings come as pieces of a page, and are told as plain words.
        assertEquals(
            "serendipity (noun):\n1. The phenomenon of making an unplanned, fortunate discovery through a combination of unexpected circumstances and insightful recognition.\n" +
                "2. An unsought, unintended or unexpected, but fortunate, discovery or learning experience that occurs by accident.\n" +
                "3. The occurrence and development of events by chance in a happy or beneficial way.\nFrom Wiktionary.",
            said("dictionary", "What does serendipity mean?"),
        )
        assertEquals(listOf("https://en.wiktionary.org/api/rest_v1/page/definition/serendipity"), asked())
        // A Greek word that is asked about in English is explained in English, by the same dictionary.
        assertEquals("φιλότιμο (noun):\n1. sense of honour, pride in doing what is right\nFrom Wiktionary.", said("dictionary", "What does φιλότιμο mean?"))
        // And a foreign word that the Greek one does not have is at least explained in its own language, and that is said.
        assertEquals(
            "petrichor (noun):\n1. The distinctive scent, usually pleasant, that accompanies the first rain after a long dry spell.\nΑπό το αγγλικό Βικιλεξικό.",
            said("dictionary", "Τι σημαίνει petrichor;"),
        )
        asked()
        // A word that it does not have: a model may know it, and is told that the dictionary does not.
        refused("dictionary", "Τι σημαίνει η λέξη κουραφέξαλα;").let {
            assertEquals(Deed.Outcome.NOTHING, it.outcome)
            assertEquals("The dictionary has no entry for \"κουραφέξαλα\".", it.message)
        }
        assertEquals(2, asked().size, "As it was written, and looked for once")
        // Which word a task asks about: as it writes it, without what it is called and without the language to explain it in.
        assertEquals(
            listOf("ημερολόγιο", "φιλότιμο", "μεράκι", "μεράκι", "ubiquitous", "petrichor", "carpe diem", "ευδαιμονία", "hello", "Γρηγόρης", "SMS", "schadenfreude"),
            listOf(
                "Τι σημαίνει η λέξη ημερολόγιο;", "Τι θα πει η λέξη φιλότιμο;", "Τι θα πει μεράκι;", "Ποια είναι η σημασία της λέξης «μεράκι»;", "Define ubiquitous",
                "What is the meaning of the word petrichor?", "Τι σημαίνει carpe diem;", "Λεξικό: ευδαιμονία", "Τι σημαίνει hello στα ελληνικά;", "Τι σημαίνει το όνομα Γρηγόρης;",
                "Τι σημαίνει SMS;", "what's the definition of schadenfreude",
            ).map { task -> assertEquals(listOf("dictionary"), sure(task), task).let { Dictionary.word(task) } },
        )
        // And which tasks are for nobody to look up: what "it" means, what people will say, what something is good for.
        listOf(
            "Τι σημαίνει αυτό;", "What does it mean?", "Τι σημαίνει το όνειρο που είδα χθες;", "Τι σημαίνει να είσαι καλός άνθρωπος;", "What does this error mean when I start the car?",
            "Ποιο είναι το νόημα της ζωής;", "What is the meaning of life?", "Γράψε μου ένα λεξικό όρων για τη φυσική", "Τι θα πει ο κόσμος;", "Τι θα πει η μαμά σου;",
            "Ποια είναι η σημασία του ύπνου;", "Ποια είναι η σημασία της φιλίας;", "Dictionary attack", "Τι σημαίνει 404;", "Τι σημαίνει αυτή η λέξη;", "What does my dream mean?",
        ).forEach { assertEquals(emptyList(), suited(it).filter { name -> name == "dictionary" }, it) }
        // Whoever opens it with nothing to look up is told how to ask.
        assertEquals("Ποια λέξη; Ρώτα με έτσι: τι σημαίνει η λέξη ευδαιμονία;", Aside.bare(runBlocking { tool("dictionary").use("Τι σημαίνει αυτό;") }))
    }

    @Test
    fun `what a page of the dictionary says is read the way it is laid out`() {
        // The line that repeats the word, the examples further in, and what stands under the smaller headings are no meanings.
        // Examples are written in two ways, as a line that is set in and as a list in the list, and are left out in both.
        val page = "<h2><span id=\"Νέα_ελληνικά_(el)\">Νέα ελληνικά (el)</span></h2>\n<h3><span id=\"Ετυμολογία\">Ετυμολογία</span></h3>\n<dl><dd><b>θάλασσα</b> &lt; αρχαία ελληνική θάλασσα</dd></dl>\n" +
            "<h3><span id=\"Ουσιαστικό\">Ουσιαστικό</span></h3>\n<p><b>θάλασσα</b> <i>θηλυκό</i></p>\n" +
            "<ol><li>το <a href=\"/wiki/σύνολο\">σύνολο</a> του αλμυρού νερού που καλύπτει την επιφάνεια της Γης\n<dl><dd>Το καλοκαίρι πάμε στη θάλασσα.</dd></dl></li>\n" +
            "<li>(<i>γεωγραφία</i>) θαλάσσιο τμήμα που συνδέεται με έναν ωκεανό\n<dl><dd>Κατηγορία:Θάλασσες (νέα ελληνικά) στο Βικιλεξικό</dd></dl></li>\n" +
            "<li>η θαλασσοταραχή\n<ul><li><i>βρήκαμε πολύ <b>θάλασσα</b> και γυρίσαμε πίσω</i></li></ul></li>\n<li></li></ol>\n" +
            "<h4><span id=\"Συνώνυμα\">Συνώνυμα</span></h4>\n<ol><li>πέλαγος</li></ol>\n<h4><span id=\"Εκφράσεις\">Εκφράσεις</span></h4>\n<ul><li>τα κάνω θάλασσα</li></ul>\n" +
            "<h3><span id=\"Ρήμα\">Ρήμα</span> <span>[επεξεργασία]</span></h3>\n<ol><li>θαλασσώνω</li></ol>\n" +
            "<h2><span id=\"Αρχαία_ελληνικά_(grc)\">Αρχαία ελληνικά (grc)</span></h2>\n<h3><span id=\"Ουσιαστικό_2\">Ουσιαστικό</span></h3>\n<ol><li>η θάλασσα</li></ol>"
        val entry = Dictionary.entry("θάλασσα", page)!!
        assertEquals("θάλασσα", entry.word)
        assertEquals(
            listOf(
                "Ουσιαστικό" to listOf("το σύνολο του αλμυρού νερού που καλύπτει την επιφάνεια της Γης", "(γεωγραφία) θαλάσσιο τμήμα που συνδέεται με έναν ωκεανό", "η θαλασσοταραχή"),
                "Ρήμα" to listOf("θαλασσώνω"),
            ),
            entry.kinds,
        )
        // Headings as the newer pages of such a site write them, each in a box of its own.
        val boxed = "<div class=\"mw-heading mw-heading2\"><h2 id=\"Νέα_ελληνικά_(el)\">Νέα ελληνικά (el)</h2></div><div class=\"mw-heading mw-heading3\"><h3 id=\"Ετυμολογία_1\">Ετυμολογία 1</h3></div>" +
            "<div class=\"mw-heading mw-heading4\"><h4 id=\"Ουσιαστικό\">Ουσιαστικό</h4></div><p><b>λίμα</b> <i>θηλυκό</i></p><OL><LI>εργαλείο για λείανση</LI></OL>"
        assertEquals(listOf("Ουσιαστικό" to listOf("εργαλείο για λείανση")), Dictionary.entry("λίμα", boxed)!!.kinds, "A word with two origins has its parts of speech one step further down")
        // An adjective as the dictionary really lists it: what it means in a list that is not numbered, below the word
        // itself. The lists further down are other ways to say it, its opposites, its diminutives, and none of them is a meaning.
        val handsome = "<h2 data-mw-anchor=\"Νέα_ελληνικά_(el)\" data-mw-wikitext=\"\"><span title=\"Από το 1700 ως σήμερα\">Νέα ελληνικά</span> (<span>el</span>)</h2>\n\n" +
            "<h3 data-mw-anchor=\"Ετυμολογία\" data-mw-wikitext=\"\"><span title=\"Προέλευση και ιστορία της λέξης\"><span typeof=\"mw:File\"><span></span></span> Ετυμολογία </span></h3>\n" +
            "<dl><dd><b>όμορφος</b> &lt; (κληρονομημένο) <span>μεσαιωνική ελληνική</span>  ὄμορφος</dd></dl>\n" +
            "<h3 data-mw-anchor=\"Επίθετο\" data-mw-wikitext=\"\"><span id=\"elεπίθετο\"></span><span><span typeof=\"mw:File\"><span></span></span> Επίθετο</span></h3>\n" +
            "<p><b>όμορφος, -η, -ο</b>, <span title=\"συγκριτικός βαθμός\"><i>συγκριτικός</i></span> <i>:</i>  ομορφότερος\n</p>\n" +
            "<ul><li>που ευχαριστεί τις αισθήσεις μας με το παρουσιαστικό του</li></ul>\n" +
            "<h4 data-mw-anchor=\"Άλλες_μορφές\" data-mw-wikitext=\"\"><span>Άλλες μορφές</span></h4>\n<ul><li>έμορφος (<i>λαϊκότροπο</i>)</li>\n<li>εύμορφος (<i>αρχαιοπρεπές</i>)</li></ul>\n" +
            "<h4 data-mw-anchor=\"Αντώνυμα\" data-mw-wikitext=\"\"><span title=\"Τα αντίθετα\">Αντώνυμα</span></h4>\n<ul><li>άσχημος</li>\n<li>δύσμορφος</li></ul>\n" +
            "<h4 data-mw-anchor=\"Υποκοριστικά\" data-mw-wikitext=\"\"><span>Υποκοριστικά</span></h4>\n<ul><li>ομορφούλα</li>\n<li>ομορφούλικος</li></ul>\n" +
            "<h4 data-mw-anchor=\"Κοντινές_λέξεις\" data-mw-wikitext=\"\"><span>Κοντινές λέξεις</span></h4>\n<ul><li>ωραίος</li></ul>\n" +
            "<h4 data-mw-anchor=\"Συγγενικά\" data-mw-wikitext=\"\"><span>Συγγενικά</span></h4>\n\n<p>→ <i>και</i> <i>δείτε</i> <i>τις λέξεις</i> ευ<i> και</i> μορφή\n</p>\n" +
            "<h4 data-mw-anchor=\"Δείτε_επίσης\" data-mw-wikitext=\"\"><span>Δείτε επίσης</span></h4>\n<ul><li>έμμορφος</li></ul>"
        assertEquals(listOf("Επίθετο" to listOf("που ευχαριστεί τις αισθήσεις μας με το παρουσιαστικό του")), Dictionary.entry("όμορφος", handsome)?.kinds)
        // The page of a form of a word has no numbered list either: one line says which form it is, and of which word.
        assertEquals(
            listOf("Κλιτικός τύπος ουσιαστικού" to listOf("ονομαστική, αιτιατική και κλητική πληθυντικού του παιδί")),
            Dictionary.entry(
                "παιδιά",
                "<h2>Νέα ελληνικά (el)</h2><h3>Προφορά</h3><dl><dd>ΔΦΑ : /peˈðʝa/</dd></dl><h3>Κλιτικός τύπος ουσιαστικού</h3><p><b>παιδιά</b> <i>ουδέτερο</i></p>" +
                    "<ul><li>ονομαστική, αιτιατική και κλητική πληθυντικού του <i>παιδί</i><ul><li>τα παιδιά παίζουν</li></ul></li></ul>",
            )?.kinds,
        )
        // A page with no meanings in it is no entry, and neither is one whose meanings stand in no list.
        assertEquals(null, Dictionary.entry("θάλασσα", "<h2>Νέα ελληνικά (el)</h2><h3>Ετυμολογία</h3><dl><dd>άγνωστη</dd></dl>"))
        assertEquals(null, Dictionary.entry("θάλασσα", "\n== Νέα ελληνικά (el) ==\n\n=== Ουσιαστικό ===\nθάλασσα θηλυκό\n\nη θάλασσα\n"))
        assertEquals(null, Dictionary.entry("θάλασσα", ""))
    }

    @Test
    fun `what happened on this day, in other years`() {
        val page = "https://el.wikipedia.org/w/api.php?action=query&prop=extracts&explaintext=1&redirects=1&format=json&formatversion=2&titles="
        // Seven of what the page lists, from the oldest to the newest, and nobody who was born or died that day.
        assertEquals(
            "Σαν σήμερα, 29 Δεκεμβρίου:\n" +
                "- 1170: Ο Αρχιεπίσκοπος του Καντέρμπερι Τόμας Μπέκετ δολοφονείται μέσα στον καθεδρικό ναό του.\n" +
                "- 1845: Το Τέξας γίνεται η 28η πολιτεία των ΗΠΑ.\n" +
                "- 1890: Σφαγή στο Γούντεντ Νι: ο αμερικανικός στρατός σκοτώνει περισσότερους από 150 Λακότα.\n" +
                "- 1937: Το Ιρλανδικό Ελεύθερο Κράτος μετονομάζεται σε Ιρλανδία, με νέο σύνταγμα.\n" +
                "- 1949: Στο Μπρίτζπορτ του Κονέκτικατ εκπέμπει ο πρώτος τηλεοπτικός σταθμός UHF με τακτικό πρόγραμμα.\n" +
                "- 1989: Ο Βάτσλαβ Χάβελ εκλέγεται πρόεδρος της Τσεχοσλοβακίας.\n" +
                "- 2006: Το Ηνωμένο Βασίλειο εξοφλεί τα τελευταία δάνεια του Β΄ Παγκοσμίου Πολέμου.\n" +
                "Από τη Βικιπαίδεια.",
            said("onthisday", "Τι έγινε σαν σήμερα;"),
        )
        // The encyclopedia hears of the day, and of nothing else.
        assertEquals(listOf(page + "29_Δεκεμβρίου"), asked())
        // A year that the task names: what the page lists for it. And where it lists nothing for it, that is said.
        assertEquals("Σαν σήμερα, 29 Δεκεμβρίου:\n- 1989: Ο Βάτσλαβ Χάβελ εκλέγεται πρόεδρος της Τσεχοσλοβακίας.\nΑπό τη Βικιπαίδεια.", said("onthisday", "Τι έγινε σαν σήμερα το 1989;"))
        assertTrue(said("onthisday", "Τι έγινε σαν σήμερα το 1821;").startsWith("Για το 1821 δεν γράφει κάτι. Από άλλες χρονιές:\nΣαν σήμερα, 29 Δεκεμβρίου:\n- 1170: "))
        // Who was born that day, and who died: from the same page.
        assertEquals(
            "Γεννήθηκαν σαν σήμερα, 29 Δεκεμβρίου:\n- 1809: Ουίλιαμ Γκλάντστοουν, Βρετανός πολιτικός\n- 1946: Μάριαν Φέιθφουλ, Αγγλίδα τραγουδίστρια\nΑπό τη Βικιπαίδεια.",
            said("onthisday", "Ποιος γεννήθηκε σαν σήμερα;"),
        )
        assertEquals("Πέθαναν σαν σήμερα, 29 Δεκεμβρίου:\n- 1926: Ράινερ Μαρία Ρίλκε, Αυστριακός ποιητής\nΑπό τη Βικιπαίδεια.", said("onthisday", "Ποιος πέθανε σαν σήμερα;"))
        asked()
        // Another day of the year, and a page that writes its years with another dash.
        assertEquals(
            "25 Μαρτίου στην ιστορία:\n- 421: Ιδρύεται, κατά την παράδοση, η Βενετία.\n- 1821: Ημέρα που γιορτάζεται ως έναρξη της Ελληνικής Επανάστασης.\n" +
                "- 1957: Υπογράφεται η Συνθήκη της Ρώμης, που ιδρύει την Ευρωπαϊκή Οικονομική Κοινότητα.\nΑπό τη Βικιπαίδεια.",
            said("onthisday", "Τι έγινε σαν τις 25 Μαρτίου;"),
        )
        assertEquals(listOf(page + "25_Μαρτίου"), asked())
        // In English from what the English encyclopedia chose for the day, which it lists the other way round.
        assertEquals(
            "On this day, 29 December:\n" +
                "- 1170: Archbishop Thomas Becket was murdered in Canterbury Cathedral by four knights of King Henry II.\n" +
                "- 1845: The Republic of Texas was admitted to the United States as the 28th state.\n" +
                "- 1890: The U.S. 7th Cavalry Regiment killed more than 150 Lakota at Wounded Knee, South Dakota.\n" +
                "- 1911: Sun Yat-sen was elected the first provisional president of the Republic of China.\n" +
                "- 1937: The Constitution of Ireland came into force, replacing the Irish Free State with Ireland.\n" +
                "- 1989: Playwright and dissident Václav Havel, once jailed for it, was elected president of Czechoslovakia.\n" +
                "- 2006: The United Kingdom settled its Anglo-American loan, the last of its debts from World War II.\n" +
                "From Wikipedia.",
            said("onthisday", "What happened on this day in history?"),
        )
        assertEquals(listOf("https://en.wikipedia.org/api/rest_v1/feed/onthisday/selected/12/29"), asked())
        // A day whose Greek page is not there is told from the English one, as that has it.
        assertTrue(said("onthisday", "Τι έγινε σαν αύριο;").startsWith("30 Δεκεμβρίου στην ιστορία:\n- 1170: Archbishop"))
        assertEquals(listOf(page + "30_Δεκεμβρίου", "https://en.wikipedia.org/api/rest_v1/feed/onthisday/selected/12/30"), asked())
        // But who was born then, only the Greek page lists: a model is told that there is nothing.
        assertEquals("The encyclopedia lists nothing of that kind for 30 December.", refused("onthisday", "Ποιος γεννήθηκε σαν αύριο;").message)
        // Which tasks are for it. What happened in one year is history, and for whoever knows history; what its owner did is in their calendar.
        listOf("Τι έγινε σαν σήμερα;", "Σαν σήμερα", "What happened on this day in history?", "Τι έγινε σαν σήμερα στην ιστορία;", "Today in history", "On this day", "Ποιοι διάσημοι γεννήθηκαν σαν σήμερα;")
            .forEach { assertEquals(listOf("onthisday"), sure(it), it) }
        listOf(
            "Τι έγινε την 28η Οκτωβρίου 1940;", "Τι έγινε σήμερα;", "Σαν σήμερα πέρσι ήμασταν στο Παρίσι, θυμάσαι;", "What happened today?", "Is today a holiday?",
            "Τι έκανα σαν σήμερα πέρσι;", "What do I have on this day next week?", "Who was born on this day in history?", "Είναι σαν την Κρήτη", "Σαν τη μαμά δεν έχει",
        ).forEach { assertEquals(emptyList(), suited(it).filter { name -> name == "onthisday" }, it) }
    }

    @Test
    fun `what a page about a day lists is read line by line, under its own heading`() {
        val page = "Η 1η Ιανουαρίου είναι η πρώτη ημέρα του έτους.\n\n\n== Γεγονότα ==\n45 π.Χ. – Τίθεται σε ισχύ το Ιουλιανό ημερολόγιο.\n1822: Ψηφίζεται το Προσωρινό Πολίτευμα της Ελλάδος.\n" +
            "1901 - Ιδρύεται η Κοινοπολιτεία της Αυστραλίας.\n2002 — Κυκλοφορεί το ευρώ σε δώδεκα χώρες.\n1999\nΚαθιερώνεται το ευρώ ως λογιστικό νόμισμα.\n\n\n" +
            "=== 21ος αιώνας ===\n2007 – Η Βουλγαρία και η Ρουμανία μπαίνουν στην Ευρωπαϊκή Ένωση.\n\n\n== Γεννήσεις ==\n1863 – Πιερ ντε Κουμπερτέν, Γάλλος παιδαγωγός\n\n\n== Θάνατοι ==\n1953 – Χανκ Γουίλιαμς\n"
        assertEquals(
            listOf(
                "45 π.Χ." to "Τίθεται σε ισχύ το Ιουλιανό ημερολόγιο.", "1822" to "Ψηφίζεται το Προσωρινό Πολίτευμα της Ελλάδος.", "1901" to "Ιδρύεται η Κοινοπολιτεία της Αυστραλίας.",
                "2002" to "Κυκλοφορεί το ευρώ σε δώδεκα χώρες.", "2007" to "Η Βουλγαρία και η Ρουμανία μπαίνουν στην Ευρωπαϊκή Ένωση.",
            ),
            OnThisDay.listed(page, "γεγονοτ"),
        )
        assertEquals(listOf("1863" to "Πιερ ντε Κουμπερτέν, Γάλλος παιδαγωγός"), OnThisDay.listed(page, "γεννησ"))
        assertEquals(listOf("1953" to "Χανκ Γουίλιαμς"), OnThisDay.listed(page, "θανατ"))
        assertEquals(emptyList(), OnThisDay.listed("", "γεγονοτ"))
    }
}
