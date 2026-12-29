package com.airmesh.tools

import com.airmesh.agents.Deed
import com.airmesh.agents.ToolException
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.charset.Charset
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.zip.GZIPOutputStream
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The way to the internet, with a server on this machine in the place of the internet. */
class HttpWebTest {
    private lateinit var server: HttpServer
    private val pool = Executors.newCachedThreadPool()
    private val seen = ArrayList<Pair<String, Map<String, String>>>()
    private val release = CountDownLatch(1)
    private val home get() = "http://127.0.0.1:${server.address.port}"

    /** Reads what tests need read: also from this machine and without encryption, which the real one refuses. */
    private val web = HttpWeb("AirMesh/test", { "el,en;q=0.7" }, anywhere = true)

    private fun HttpExchange.send(status: Int, body: ByteArray, type: String? = "text/html; charset=utf-8", headers: Map<String, String> = emptyMap()) {
        type?.let { responseHeaders.add("Content-Type", it) }
        headers.forEach { (name, value) -> responseHeaders.add(name, value) }
        sendResponseHeaders(status, if (body.isEmpty()) -1 else body.size.toLong())
        if (body.isNotEmpty()) responseBody.use { it.write(body) }
        close()
    }

    @BeforeTest
    fun start() {
        server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
        server.executor = pool
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.toString()
            synchronized(seen) { seen += path to exchange.requestHeaders.entries.associate { it.key.lowercase() to it.value.joinToString(",") } }
            when {
                path.startsWith("/hello") -> exchange.send(200, "<html><body>Γεια σου</body></html>".toByteArray())
                path == "/zipped" -> exchange.send(
                    200,
                    ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write("Συμπιεσμένο ".repeat(500).toByteArray()) } }.toByteArray(),
                    "text/plain; charset=UTF-8", mapOf("Content-Encoding" to "gzip"),
                )
                path == "/greek" -> exchange.send(200, "Καλημέρα".toByteArray(Charset.forName("windows-1253")), "text/html; charset=windows-1253")
                path == "/meta" -> exchange.send(200, "<html><head><meta charset=\"ISO-8859-7\"></head>Καλησπέρα".toByteArray(Charset.forName("ISO-8859-7")), "text/html")
                path == "/untyped" -> exchange.send(200, "plain".toByteArray(), type = null)
                path == "/big" -> exchange.send(200, ByteArray(700_000) { 'a'.code.toByte() }, "text/plain")
                path == "/heavy" -> exchange.send(200, HEAVY.toByteArray())
                path == "/heavy-greek" -> exchange.send(200, HEAVY.toByteArray(Charset.forName("windows-1253")), "text/html; charset=windows-1253")
                path == "/wide" -> exchange.send(200, HEAVY.toByteArray(Charsets.UTF_16LE), "text/html; charset=UTF-16LE")
                path == "/long" -> exchange.send(200, ("<p>" + "λόγια ".repeat(150_000) + "</p>").toByteArray())
                path == "/endless" -> exchange.send(200, ("<html><script>" + "x = 1;".repeat(900_000) + "</script><p>late</p></html>").toByteArray())
                path == "/data" -> exchange.send(200, "{\"a\":\"<script>x</script><!-- y -->\"}".toByteArray(), "application/json")
                path == "/picture" -> exchange.send(200, byteArrayOf(1, 2, 3), "image/png")
                path == "/json" -> exchange.send(200, "{\"a\":1}".toByteArray(), "application/json")
                path == "/feed" -> exchange.send(200, "<rss/>".toByteArray(), "application/rss+xml; charset=utf-8")
                path == "/moved" -> exchange.send(301, ByteArray(0), headers = mapOf("Location" to "/hello?from=moved"))
                path == "/far" -> exchange.send(302, ByteArray(0), headers = mapOf("Location" to "$home/moved"))
                path == "/circle" -> exchange.send(307, ByteArray(0), headers = mapOf("Location" to "/circle"))
                path == "/nowhere" -> exchange.send(302, ByteArray(0))
                path == "/elsewhere" -> exchange.send(302, ByteArray(0), headers = mapOf("Location" to "ftp://127.0.0.1/file"))
                path == "/gone" -> exchange.send(404, "no".toByteArray())
                path == "/broken" -> exchange.send(500, "no".toByteArray())
                path == "/often" -> exchange.send(429, "no".toByteArray())
                path == "/slow" -> {
                    release.await()
                    exchange.send(200, "late".toByteArray())
                }
                else -> exchange.send(404, ByteArray(0))
            }
        }
        server.start()
    }

    @AfterTest
    fun stop() {
        release.countDown()
        server.stop(0)
        pool.shutdownNow()
    }

    private fun read(path: String, most: Int = Web.MOST): Page = runBlocking { web.read(home + path, most) }

    private fun refused(address: String, web: Web = this.web): ToolException = assertFailsWith<ToolException> { runBlocking { web.read(address) } }

    @Test
    fun `a page is read as the text it is`() {
        val page = read("/hello?q=Ελάτη Τρικάλων")
        assertEquals("<html><body>Γεια σου</body></html>", page.text)
        assertEquals("text/html", page.kind)
        val (path, headers) = seen.single()
        assertEquals("/hello?q=%CE%95%CE%BB%CE%AC%CF%84%CE%B7%20%CE%A4%CF%81%CE%B9%CE%BA%CE%AC%CE%BB%CF%89%CE%BD", path, "Greek letters go over the line as numbers")
        assertEquals("AirMesh/test", headers["user-agent"])
        assertEquals("el,en;q=0.7", headers["accept-language"])
        assertEquals("gzip", headers["accept-encoding"])

        assertEquals("Συμπιεσμένο ".repeat(500), read("/zipped").text)
        assertEquals("Καλημέρα", read("/greek").text, "In the letters that the server names")
        assertTrue(read("/meta").text.endsWith("Καλησπέρα"), "In the letters that the page names itself")
        assertEquals("plain", read("/untyped").text)
        assertEquals("application/json", read("/json").kind)
        assertEquals("application/rss+xml", read("/feed").kind)
    }

    @Test
    fun `only as much as was asked for is loaded`() {
        assertEquals(10_000, read("/big", most = 10_000).text.length)
        assertEquals(Web.MOST, read("/big").text.length)
        assertEquals(Web.MOST, read("/big", most = Int.MAX_VALUE).text.length, "Never more than the most, whoever asks")
    }

    @Test
    fun `of a page, what it says is read and not what it runs`() {
        // A first page as newspapers send them: 800,000 letters before the first word.
        assertTrue(HEAVY.indexOf("<body>") > Web.MOST)
        val said = "<html><head><title>Η Εφημερίδα</title>   </head><body><p>Το πρώτο νέο.</p> <p>Το δεύτερο.</p></body></html>"
        assertEquals(said, read("/heavy").text)
        assertEquals(said, read("/heavy-greek").text, "Whatever letters it is written in")
        // Written with two bytes for every letter, nothing is found in it and nothing is lost of it.
        assertEquals(HEAVY.take(Web.MOST / 2), read("/wide").text)

        // The most is the most of what is kept, and not of what came.
        assertEquals(said, read("/heavy", most = 1_000).text)
        assertEquals("<html><head><title>Η Εφημερίδα", read("/heavy", most = 40).text)
        assertTrue(read("/long").text.toByteArray().size in Web.MOST - 3..Web.MOST + 3)

        // Nobody looks for words without end.
        assertEquals("<html>", read("/endless").text)
        // What is no page is what it is.
        assertEquals("{\"a\":\"<script>x</script><!-- y -->\"}", read("/data").text)
    }

    @Test
    fun `programs, looks and comments are held back as browsers know them`() {
        fun sieved(page: String, piece: Int = page.length.coerceAtLeast(1)): String {
            val sieve = Sieve()
            page.toByteArray().toList().chunked(piece).forEach { sieve.take(it.toByteArray()) }
            return String(sieve.kept())
        }
        val cases = listOf(
            "plain words" to "plain words",
            "a <b>bold</b> word" to "a <b>bold</b> word",
            "one<script>var a = '<p>no</p>';</script>two" to "one two",
            "one<SCRIPT type=\"text/javascript\" src=x.js></ScRiPt >two" to "one two",
            "one<style media=all>p > b { color: red }</style\n>two" to "one two",
            "one<!-- <script> -->two<!-- </script> -->three" to "one two three",
            // A comment ends where browsers end it, also right where it began.
            "one<!-->two<!--->three<!---->four<!-- a -- b --->five" to "one two three four five",
            "one<!- two" to "one<!- two",
            // Only the names that browsers know.
            "<scripts>one</scripts><style-guide>two</style-guide><stylish>" to "<scripts>one</scripts><style-guide>two</style-guide><stylish>",
            // A program is over at the first mark that says so, whatever stands around it.
            "<script>a = \"</script>\"; b</script>c" to " \"; b</script>c",
            "<script>a = '</scripts>' + '</scrip' + '<</script>'</script>b" to " '</script>b",
            "<script>if (a </script) b" to "",
            "<script/>one</script>two" to " two",
            // One that never ends is one to the end of the page.
            "one<script>two" to "one",
            "one<style>two</styl" to "one",
            "one<!-- two --" to "one",
            // What only begins like one is kept as it is.
            "one<" to "one<", "one<s" to "one<s", "one<scrip" to "one<scrip", "one<script" to "one<script", "one<<<script>x</script>two" to "one<< two",
            "a < b and b <s c <st d <!x" to "a < b and b <s c <st d <!x",
            "" to "",
        )
        for ((page, said) in cases) {
            assertEquals(said, sieved(page), page)
            // However it is cut into pieces on its way.
            for (piece in 1..9) assertEquals(said, sieved(page, piece), "$page in pieces of $piece")
        }
        // And it counts what it keeps.
        val sieve = Sieve()
        sieve.take("one<script>".toByteArray())
        assertEquals(3, sieve.size)
        sieve.take("x</script>two<sc".toByteArray())
        assertEquals(10, sieve.size)
        assertEquals("one two<sc", String(sieve.kept()))
    }

    @Test
    fun `where a page leads is followed step by step`() {
        assertEquals("<html><body>Γεια σου</body></html>", read("/moved").text)
        assertEquals(listOf("/moved", "/hello?from=moved"), seen.map { it.first })
        seen.clear()
        assertTrue(read("/far").address.endsWith("/hello?from=moved"), "The page says where it was in the end")
        assertEquals(3, seen.size)

        assertTrue("leads in circles" in refused("$home/circle").message!!)
        assertTrue("leads nowhere" in refused("$home/nowhere").message!!)
        // Not to something that is no page, wherever it is.
        val error = refused("$home/elsewhere")
        assertEquals(Deed.Outcome.REFUSED, error.outcome)
        assertEquals("Only addresses that begin with https:// can be read.", error.message)
    }

    @Test
    fun `what goes wrong is said in words for a model`() {
        assertEquals(Deed.Outcome.NOTHING, refused("$home/gone").outcome)
        assertEquals("There is no such page at 127.0.0.1.", refused("$home/gone").message)
        assertEquals("127.0.0.1 answered with an error (500).", refused("$home/broken").message)
        assertEquals("127.0.0.1 is asked too often right now. Try again later.", refused("$home/often").message)
        assertEquals(Deed.Outcome.REFUSED, refused("$home/picture").outcome)
        assertEquals("What is at 127.0.0.1 is not text (image/png).", refused("$home/picture").message)
        // Nobody listens there.
        val closed = java.net.ServerSocket(0).use { it.localPort }
        assertEquals("127.0.0.1 could not be reached.", refused("http://127.0.0.1:$closed/").message)
        assertEquals(Deed.Outcome.REFUSED, refused("not an address at all").outcome)
        assertEquals(Deed.Outcome.REFUSED, refused("").outcome)
        assertEquals(Deed.Outcome.REFUSED, refused("https://").outcome)
        assertEquals(Deed.Outcome.REFUSED, refused("file:///etc/passwd").outcome)
        assertEquals(Deed.Outcome.REFUSED, refused("http://user:word@127.0.0.1:${server.address.port}/hello").outcome)
    }

    @Test
    fun `the real one reads nothing that is not public and encrypted`() {
        val real = HttpWeb("AirMesh/test")
        assertEquals("Only addresses that begin with https:// can be read.", refused("$home/hello", real).message)
        assertEquals("Only addresses that begin with https:// can be read.", refused("http://example.org/", real).message)
        // The phone itself, the router, the printer, and what carriers and companies have inside.
        listOf(
            "https://127.0.0.1/", "https://localhost/", "https://192.168.1.1/admin", "https://10.0.0.1/", "https://172.16.0.1/", "https://169.254.169.254/latest",
            "https://[::1]/", "https://0.0.0.0/", "https://100.64.0.1/", "https://[fd00::1]/", "https://[fe80::1]/", "https://2130706433/", "https://0x7f.1/",
        ).forEach {
            val error = refused(it, real)
            assertTrue(error.outcome == Deed.Outcome.REFUSED || "could not be found" in error.message!!, "$it: ${error.message}")
        }
        assertEquals("127.0.0.1 cannot be read at this port.", refused("https://127.0.0.1:8443/", real).message)
        assertTrue(seen.isEmpty(), "Nothing of it was asked for")

        // What is public and what is not, by its number.
        fun public(address: String) = HttpWeb.isPublic(InetAddress.getByName(address))
        listOf("1.1.1.1", "8.8.8.8", "93.184.216.34", "172.15.0.1", "172.32.0.1", "100.63.0.1", "100.128.0.1", "2606:4700::1111").forEach { assertTrue(public(it), it) }
        listOf(
            "0.0.0.0", "10.1.2.3", "127.0.0.53", "169.254.1.1", "172.16.0.1", "172.31.255.255", "192.168.0.1", "192.0.0.8", "198.18.0.1", "100.64.0.1", "100.127.255.255",
            "224.0.0.1", "255.255.255.255", "::1", "::", "fc00::1", "fd12:3456::1", "fe80::1", "ff02::1", "::ffff:192.168.0.1",
        ).forEach { assertFalse(public(it), it) }
    }

    @Test
    fun `without leave there is no way, and nothing is asked for`() {
        var allowed = false
        val web = HttpWeb("AirMesh/test", allowed = { allowed }, anywhere = true)
        assertFalse(web.open())
        val error = refused("$home/hello", web)
        assertEquals(Deed.Outcome.OFFLINE, error.outcome)
        assertEquals("There is no way to the internet right now.", error.message)
        assertTrue(seen.isEmpty())
        allowed = true
        assertTrue(web.open())
        assertEquals("<html><body>Γεια σου</body></html>", runBlocking { web.read("$home/hello") }.text)
    }

    @Test
    fun `whoever stops waiting is not kept waiting`() = runBlocking {
        val started = System.nanoTime()
        val reading = async { runCatching { web.read("$home/slow") } }
        delay(300)
        reading.cancel()
        withTimeout(3_000) { reading.join() }
        assertTrue(reading.isCancelled)
        assertTrue((System.nanoTime() - started) / 1_000_000 < 3_000, "The line was cut, and nobody waited for the server")
    }

    private companion object {
        /** A first page as newspapers send them. */
        val HEAVY = "<html><head><title>Η Εφημερίδα</title><style>" + "p { margin: 0 } ".repeat(18_000) + "</style><script>" +
            "var a = '<b>όχι</b>'; ".repeat(22_000) + "</script><!-- " + "σχόλιο ".repeat(9_000) + "--></head><body><p>Το πρώτο νέο.</p>" +
            "<script type=\"application/json\">{\"a\":\"<p>\"}</script><p>Το δεύτερο.</p></body></html>"
    }
}
