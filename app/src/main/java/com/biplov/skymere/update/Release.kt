package com.biplov.skymere.update

import org.json.JSONObject
import java.net.URI
import java.net.URISyntaxException

/** A published version of the app that can be installed. [sum] is the SHA-256 of the file as GitHub states it, [sumAt] a small file that says the same. */
class Release(val version: String, val notes: String, val page: String, val apk: String, val size: Long, val sum: String?, val sumAt: String?) {
    companion object {
        private val SUM = Regex("\\b[0-9a-fA-F]{64}\\b")
        private val HOSTS = setOf("api.github.com", "github.com", "objects.githubusercontent.com", "release-assets.githubusercontent.com")

        /** Reads GitHub's answer. Null when it is a draft, a trial version, or holds nothing to install. Throws when it is not such an answer. */
        fun of(text: String): Release? {
            val o = JSONObject(text); if (o.optBoolean("draft") || o.optBoolean("prerelease")) return null
            val version = o.getString("tag_name").trim().removePrefix("v"); if (!Regex("[0-9][0-9A-Za-z.+-]{0,40}").matches(version)) return null
            val files = o.getJSONArray("assets").let { a -> List(a.length()) { a.getJSONObject(it) } }.filter { trusted(it.optString("browser_download_url")) }
            val apk = files.firstOrNull { it.optString("name").endsWith(".apk") } ?: return null
            return Release(version, if (o.isNull("body")) "" else o.optString("body").trim(), o.optString("html_url"), apk.getString("browser_download_url"), apk.optLong("size"),
                apk.optString("digest").takeIf { it.startsWith("sha256:") }?.let(::sum), files.firstOrNull { it.optString("name") == apk.optString("name") + ".sha256" }?.getString("browser_download_url"))
        }
        fun sum(text: String): String? = SUM.find(text)?.value?.lowercase()

        /** True when version [a] comes after [b]. 1.10 comes after 1.9, 1.0 is the same as 1, and 1.1 comes after 1.1-beta. */
        fun newer(a: String, b: String): Boolean {
            fun parts(v: String) = v.substringBefore('-').substringBefore('+').split('.').map { p -> p.filter(Char::isDigit).toLongOrNull() ?: 0 }
            val x = parts(a); val y = parts(b)
            for (i in 0 until maxOf(x.size, y.size)) { val d = (x.getOrNull(i) ?: 0).compareTo(y.getOrNull(i) ?: 0); if (d != 0) return d > 0 }
            return '-' in b && '-' !in a
        }
        /** Only GitHub itself, and only encrypted. */
        fun trusted(url: String): Boolean = try { val u = URI(url); u.scheme == "https" && u.userInfo == null && u.host?.lowercase() in HOSTS } catch (e: URISyntaxException) { false }
    }
}
