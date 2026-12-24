package com.biplov.skymere.update

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/** What the update checker needs from the network. Calls block. */
interface Web {
    class Answer(val code: Int, val text: String)
    fun read(url: String): Answer
    /** Saves a file and reports how much has arrived. [done] may throw to stop it. */
    fun save(url: String, to: File, done: (Long) -> Unit)
}

/** GitHub, and nothing but GitHub: every redirect is checked before it is followed. */
class GitHub : Web {
    override fun read(url: String): Web.Answer = open(url) { c ->
        val code = c.responseCode; if (code != 200) return@open Web.Answer(code, "")
        val out = ByteArrayOutputStream(); copy(c, 1_000_000, {}) { b, n -> out.write(b, 0, n) }; Web.Answer(code, out.toString("UTF-8"))
    }
    override fun save(url: String, to: File, done: (Long) -> Unit) = open(url) { c ->
        if (c.responseCode != 200) throw IOException("Answer ${c.responseCode}")
        to.outputStream().use { out -> copy(c, 100_000_000, done) { b, n -> out.write(b, 0, n) } }
    }

    private inline fun copy(c: HttpURLConnection, most: Long, done: (Long) -> Unit, put: (ByteArray, Int) -> Unit) {
        val part = ByteArray(32_768); var sum = 0L
        c.inputStream.use { s -> while (true) { val n = s.read(part); if (n < 0) break; sum += n; if (sum > most) throw IOException("Too large"); put(part, n); done(sum) } }
    }
    private inline fun <A> open(url: String, use: (HttpURLConnection) -> A): A {
        var at = url
        repeat(6) {
            if (!Release.trusted(at)) throw IOException("Not GitHub: $at")
            val c = URL(at).openConnection() as HttpURLConnection
            try {
                c.instanceFollowRedirects = false; c.connectTimeout = 10_000; c.readTimeout = 20_000; c.setRequestProperty("User-Agent", "Skymere")
                if (c.url.host == "api.github.com") c.setRequestProperty("Accept", "application/vnd.github+json")
                if (c.responseCode !in setOf(301, 302, 303, 307, 308)) return use(c)
                at = URI(at).resolve(c.getHeaderField("Location") ?: throw IOException("Redirect to nowhere")).toString()
            } catch (e: IllegalArgumentException) { throw IOException(e) } finally { c.disconnect() }
        }
        throw IOException("Too many redirects")
    }
}
