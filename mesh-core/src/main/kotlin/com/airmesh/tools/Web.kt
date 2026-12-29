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
     * What is at [address], as text of [most] bytes at most.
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
        val bytes = ByteArrayOutputStream()
        connection.inputStream.let { if (connection.contentEncoding.equals("gzip", ignoreCase = true)) GZIPInputStream(it) else it }.use { stream ->
            val buffer = ByteArray(16_384)
            while (bytes.size() < most) {
                // A server that sends a letter every few seconds would keep the phone busy for hours.
                if (System.nanoTime() > deadline) throw ToolException(Deed.Outcome.FAILED, "${url.host} took too long to answer.")
                val count = stream.read(buffer, 0, minOf(buffer.size, most - bytes.size()))
                if (count < 0) break
                bytes.write(buffer, 0, count)
            }
        }
        val raw = bytes.toByteArray()
        return Page(url.toString(), kind, String(raw, charset(said, raw)))
    }

    companion object {
        private const val MAX_HOPS = 5
        private const val CONNECT_MS = 8_000
        private const val READ_MS = 8_000
        private const val TOTAL_MS = 20_000L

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
