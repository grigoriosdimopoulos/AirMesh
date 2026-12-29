package com.airmesh.tools

import com.airmesh.agents.Deed
import com.airmesh.agents.ToolException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URISyntaxException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.nio.charset.Charset
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.GZIPInputStream
import javax.net.ssl.SSLException

/** What was at an address: its text, and what kind of thing it says it is, like "text/html". */
class Page(val address: String, val kind: String, val text: String)

/** A way to the internet, as the tools of an agent need it. */
interface Web {
    /** Whether there is one, and whether the owner of the phone lets the agent take it. */
    fun open(): Boolean

    /**
     * What is at [address], as text of [most] bytes at most. Of a page, that is what it says: the
     * programs, looks and comments that it comes with are no part of it.
     *
     * @throws ToolException
     */
    suspend fun read(address: String, most: Int = MOST): Page

    companion object {
        /** More than any tool makes use of. A phone does not load what it then throws away. */
        const val MOST = 600_000

        const val NO_WAY = "There is no way to the internet right now."

        /** [text] as it stands in an address after a question mark. */
        fun asked(text: String): String = URLEncoder.encode(text, "UTF-8")
    }
}

/**
 * The internet as the phone has it.
 *
 * It reads what is public and encrypted, and nothing else: no address in the network that the phone
 * itself is in, where routers and printers answer to anybody who is inside, and no address without
 * encryption, where nobody knows who answers. A model decides what is read, and a model can be talked
 * into things by what it has read before.
 */
class HttpWeb(
    /** What the app calls itself to those it asks. */
    private val agent: String,
    /** The languages that the owner of the phone reads, as a browser says it: "el,en;q=0.7". */
    private val tongues: () -> String = { "en" },
    private val allowed: () -> Boolean = { true },
    /** For tests only: also what is not out in the world, and without encryption. */
    private val anywhere: Boolean = false,
) : Web {
    override fun open(): Boolean = allowed()

    override suspend fun read(address: String, most: Int): Page {
        if (!allowed()) throw ToolException(Deed.Outcome.OFFLINE, Web.NO_WAY)
        return coroutineScope {
            val line = AtomicReference<HttpURLConnection?>()
            val over = AtomicBoolean(false)
            // Whoever waits for a server cannot be told to stop. The line can be cut.
            val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    if (!over.get()) line.get()?.disconnect()
                }
            }
            try {
                withContext(Dispatchers.IO) { fetched(address, most.coerceIn(1, Web.MOST), line) }
            } finally {
                over.set(true)
                watcher.cancel()
            }
        }
    }

    private fun fetched(address: String, most: Int, line: AtomicReference<HttpURLConnection?>): Page {
        var url = parsed(address)
        val deadline = System.nanoTime() + TOTAL_MS * 1_000_000L
        repeat(MAX_HOPS) {
            val host = url.host
            checked(host)
            val connection = url.openConnection() as HttpURLConnection
            line.set(connection)
            try {
                // Every step is looked at here, so that none of them leads where nothing may be read.
                connection.instanceFollowRedirects = false
                connection.connectTimeout = CONNECT_MS
                connection.readTimeout = READ_MS
                connection.useCaches = false
                connection.setRequestProperty("User-Agent", agent)
                connection.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/json,application/xml;q=0.9,text/plain;q=0.8,*/*;q=0.5")
                connection.setRequestProperty("Accept-Language", tongues())
                connection.setRequestProperty("Accept-Encoding", "gzip")
                when (val status = connection.responseCode) {
                    200 -> return page(url, connection, most, deadline)
                    in 300..399 -> {
                        val to = connection.getHeaderField("Location") ?: throw ToolException(Deed.Outcome.FAILED, "$host leads nowhere.")
                        url = parsed(url.toURI().resolve(to.trim().replace(" ", "%20")).toString())
                    }
                    404, 410 -> throw ToolException(Deed.Outcome.NOTHING, "There is no such page at $host.")
                    429 -> throw ToolException(Deed.Outcome.FAILED, "$host is asked too often right now. Try again later.")
                    else -> throw ToolException(Deed.Outcome.FAILED, "$host answered with an error ($status).")
                }
            } catch (e: ToolException) {
                throw e
            } catch (e: UnknownHostException) {
                throw ToolException(Deed.Outcome.FAILED, "The address $host could not be found.")
            } catch (e: SocketTimeoutException) {
                throw ToolException(Deed.Outcome.FAILED, "$host took too long to answer.")
            } catch (e: SSLException) {
                throw ToolException(Deed.Outcome.FAILED, "$host could not be read safely.")
            } catch (e: IOException) {
                throw ToolException(Deed.Outcome.FAILED, "$host could not be reached.")
            } catch (e: RuntimeException) {
                // What an address can do to the classes that read it is more than anybody has listed.
                throw ToolException(Deed.Outcome.FAILED, "$host could not be read.")
            } finally {
                connection.disconnect()
            }
        }
        throw ToolException(Deed.Outcome.FAILED, "${url.host} leads in circles.")
    }

    private fun parsed(address: String): URL {
        val uri = try {
            URI(address.trim().replace(" ", "%20"))
        } catch (e: URISyntaxException) {
            throw ToolException(Deed.Outcome.REFUSED, "This is not an address.")
        }
        val scheme = uri.scheme?.lowercase()
        if (scheme != "https" && !(anywhere && scheme == "http")) {
            throw ToolException(Deed.Outcome.REFUSED, "Only addresses that begin with https:// can be read.")
        }
        // A name, and nothing that only looks like one to whoever reads it.
        val host = uri.host?.takeIf { it.isNotEmpty() && uri.userInfo == null } ?: throw ToolException(Deed.Outcome.REFUSED, "This is not an address.")
        if (!anywhere && uri.port != -1 && uri.port != 443) throw ToolException(Deed.Outcome.REFUSED, "$host cannot be read at this port.")
        return try {
            // Letters that are not Latin go over the line as the numbers they are.
            URI(uri.toASCIIString()).toURL()
        } catch (e: IOException) {
            throw ToolException(Deed.Outcome.REFUSED, "This is not an address.")
        } catch (e: IllegalArgumentException) {
            throw ToolException(Deed.Outcome.REFUSED, "This is not an address.")
        } catch (e: URISyntaxException) {
            throw ToolException(Deed.Outcome.REFUSED, "This is not an address.")
        }
    }

    /** Only what the whole world can reach is read: the same for everybody, and nobody's own. */
    private fun checked(host: String) {
        if (anywhere) return
        val places = try {
            InetAddress.getAllByName(host)
        } catch (e: UnknownHostException) {
            throw ToolException(Deed.Outcome.FAILED, "The address $host could not be found.")
        } catch (e: SecurityException) {
            throw ToolException(Deed.Outcome.FAILED, "The address $host could not be found.")
        }
        if (places.isEmpty() || places.any { !isPublic(it) }) throw ToolException(Deed.Outcome.REFUSED, "$host is not a place on the internet.")
    }

    private fun page(url: URL, connection: HttpURLConnection, most: Int, deadline: Long): Page {
        val said = connection.contentType.orEmpty()
        val kind = said.substringBefore(';').trim().lowercase()
        if (!readable(kind)) throw ToolException(Deed.Outcome.REFUSED, "What is at ${url.host} is not text ($kind).")
        // Of a page, only what it says is kept. Many begin with more programs than a phone would read at all.
        val sieve = if (kind == "text/html" || kind == "application/xhtml+xml") Sieve() else null
        val bytes = ByteArrayOutputStream()
        var came = 0
        connection.inputStream.let { if (connection.contentEncoding.equals("gzip", ignoreCase = true)) GZIPInputStream(it) else it }.use { stream ->
            val buffer = ByteArray(16_384)
            while ((sieve?.size ?: bytes.size()) < most && came < LOOKED_THROUGH) {
                // A server that sends a letter every few seconds would keep the phone busy for hours.
                if (System.nanoTime() > deadline) throw ToolException(Deed.Outcome.FAILED, "${url.host} took too long to answer.")
                val count = stream.read(buffer, 0, if (sieve == null) minOf(buffer.size, most - bytes.size()) else buffer.size)
                if (count < 0) break
                came += count
                if (sieve == null) bytes.write(buffer, 0, count) else sieve.take(buffer, count)
            }
        }
        val raw = sieve?.kept()?.let { if (it.size > most) it.copyOf(most) else it } ?: bytes.toByteArray()
        return Page(url.toString(), kind, String(raw, charset(said, raw)))
    }

    companion object {
        private const val MAX_HOPS = 5
        private const val CONNECT_MS = 8_000
        private const val READ_MS = 8_000
        private const val TOTAL_MS = 20_000L

        /** So much of a page is looked through for what it says. Sent, it is a fraction of that: pages travel packed. */
        private const val LOOKED_THROUGH = 4_000_000

        private fun readable(kind: String) = kind.isEmpty() || kind.startsWith("text/") || kind.endsWith("json") || kind.endsWith("xml")

        private val declared = Regex("(?i)charset\\s*=\\s*[\"']?([\\w.:-]+)")
        private val encoding = Regex("(?i)<\\?xml[^>]*encoding\\s*=\\s*[\"']([\\w.:-]+)")

        /** The letters that [raw] is written in: as the server says, as the text says itself, or as almost everything is. */
        internal fun charset(said: String, raw: ByteArray): Charset {
            fun named(name: String?): Charset? = try {
                name?.let { Charset.forName(it) }
            } catch (e: IllegalArgumentException) {
                null
            }
            named(declared.find(said)?.groupValues?.get(1))?.let { return it }
            if (raw.size >= 3 && raw[0] == 0xEF.toByte() && raw[1] == 0xBB.toByte() && raw[2] == 0xBF.toByte()) return Charsets.UTF_8
            if (raw.size >= 2 && raw[0] == 0xFE.toByte() && raw[1] == 0xFF.toByte()) return Charsets.UTF_16BE
            if (raw.size >= 2 && raw[0] == 0xFF.toByte() && raw[1] == 0xFE.toByte()) return Charsets.UTF_16LE
            val head = String(raw, 0, minOf(raw.size, 2_048), Charsets.ISO_8859_1)
            return named((encoding.find(head) ?: declared.find(head))?.groupValues?.get(1)) ?: Charsets.UTF_8
        }

        /** Whether [place] is out in the world, and not in a network of somebody's own or in the phone itself. */
        internal fun isPublic(place: InetAddress): Boolean {
            if (place.isAnyLocalAddress || place.isLoopbackAddress || place.isLinkLocalAddress || place.isSiteLocalAddress || place.isMulticastAddress) return false
            val bytes = place.address.map { it.toInt() and 0xFF }
            if (bytes.size == 4) {
                val (a, b, c) = bytes
                return when {
                    a == 0 || a == 10 || a == 127 || a >= 224 -> false
                    // What carriers put their customers behind.
                    a == 100 && b in 64..127 -> false
                    a == 169 && b == 254 -> false
                    a == 172 && b in 16..31 -> false
                    a == 192 && b == 168 -> false
                    a == 192 && b == 0 && c == 0 -> false
                    a == 198 && b in 18..19 -> false
                    else -> true
                }
            }
            return when {
                // Networks of somebody's own, in the newer way of writing addresses.
                bytes[0] and 0xFE == 0xFC -> false
                bytes[0] == 0xFE && bytes[1] and 0xC0 == 0x80 -> false
                bytes.dropLast(1).all { it == 0 } -> false
                else -> true
            }
        }
    }
}

/**
 * Lets through what a page says and holds back what only a browser has a use for: its programs, its
 * looks and its comments. Newspapers send half a million letters of those before their first word,
 * and whoever stops reading after so many, as a phone has to, would never get to it.
 *
 * A page goes through as it arrives, before anybody knows which letters it is written in: the marks
 * that are looked for are the same bytes in every way of writing that pages are written in.
 */
internal class Sieve {
    private val through = ByteArrayOutputStream()
    private var state = SAYING

    /** What may turn out to be the beginning of something that is held back. */
    private val maybe = ByteArray(LONGEST)
    private var held = 0

    /** How much of the mark that ends what is held back has come. */
    private var ending = 0

    /** How much has been let through. */
    val size: Int get() = through.size() + held

    fun take(bytes: ByteArray, count: Int = bytes.size) {
        for (at in 0 until count) take(bytes[at])
    }

    /** What was let through. A program that never ended is one to the end of the page, as it is for browsers. */
    fun kept(): ByteArray {
        if (state == SAYING) through.write(maybe, 0, held)
        held = 0
        return through.toByteArray()
    }

    private fun take(byte: Byte) {
        when (state) {
            SAYING -> say(byte)
            COMMENT -> when {
                byte == DASH -> ending++
                byte == CLOSE && ending >= 2 -> back()
                else -> ending = 0
            }
            LEAVING -> if (byte == CLOSE) back()
            else -> {
                val end = if (state == PROGRAM) PROGRAM_ENDS else LOOK_ENDS
                when {
                    ending == end.size && byte == CLOSE -> back()
                    ending == end.size && apart(byte) -> state = LEAVING
                    ending < end.size && lower(byte) == end[ending] -> ending++
                    else -> ending = if (byte == OPEN) 1 else 0
                }
            }
        }
    }

    private fun say(byte: Byte) {
        if (held == 0) {
            if (byte == OPEN) maybe[held++] = byte else through.write(byte.toInt())
            return
        }
        maybe[held++] = byte
        when {
            begins(COMMENT_BEGINS) -> if (held == COMMENT_BEGINS.size) {
                // Two dashes are behind it already: a comment may end right where it began.
                hold(COMMENT, 2)
            }
            begins(PROGRAM_BEGINS) || begins(LOOK_BEGINS) -> Unit
            // A name goes on until something else comes: <scripts> is nothing that browsers know.
            held == PROGRAM_BEGINS.size + 1 && apart(byte) && begins(PROGRAM_BEGINS, held - 1) -> hold(PROGRAM, 0)
            held == LOOK_BEGINS.size + 1 && apart(byte) && begins(LOOK_BEGINS, held - 1) -> hold(LOOK, 0)
            else -> {
                // It was nothing. Only its last letter can be the beginning of something else.
                through.write(maybe, 0, held - 1)
                held = 0
                say(byte)
            }
        }
    }

    private fun begins(mark: ByteArray, count: Int = held): Boolean {
        if (count > mark.size) return false
        for (at in 0 until count) if (lower(maybe[at]) != mark[at]) return false
        return true
    }

    private fun hold(what: Int, behind: Int) {
        held = 0
        state = what
        ending = behind
    }

    private fun back() {
        state = SAYING
        ending = 0
        // Words on both sides of what was taken out stay two words.
        through.write(' '.code)
    }

    private fun lower(byte: Byte): Byte = if (byte in UPPER_A..UPPER_Z) (byte + 32).toByte() else byte

    /** What a name of a mark ends with. */
    private fun apart(byte: Byte) = byte == CLOSE || byte == SLASH || byte == SPACE || byte in TAB..RETURN

    private companion object {
        const val SAYING = 0
        const val COMMENT = 1
        const val PROGRAM = 2
        const val LOOK = 3

        /** Behind the name of the mark that ends a program or a look, before the mark itself is over. */
        const val LEAVING = 4

        const val OPEN = '<'.code.toByte()
        const val CLOSE = '>'.code.toByte()
        const val DASH = '-'.code.toByte()
        const val SLASH = '/'.code.toByte()
        const val SPACE = ' '.code.toByte()
        const val TAB = '\t'.code.toByte()
        const val RETURN = '\r'.code.toByte()
        const val UPPER_A = 'A'.code.toByte()
        const val UPPER_Z = 'Z'.code.toByte()

        val COMMENT_BEGINS = "<!--".toByteArray(Charsets.US_ASCII)
        val PROGRAM_BEGINS = "<script".toByteArray(Charsets.US_ASCII)
        val LOOK_BEGINS = "<style".toByteArray(Charsets.US_ASCII)
        val PROGRAM_ENDS = "</script".toByteArray(Charsets.US_ASCII)
        val LOOK_ENDS = "</style".toByteArray(Charsets.US_ASCII)

        /** The longest beginning, and what shows that it is one. */
        val LONGEST = PROGRAM_BEGINS.size + 1
    }
}
