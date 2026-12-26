package com.biplov.skymere.update

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * Finds, fetches and checks new versions of the app on GitHub. It never installs anything itself: Android does, after asking.
 * [memory] keeps what was found between starts, [shelf] holds the download, and [fits] says whether a file is a newer build of this very app.
 */
class Updates(memory: File, private val shelf: File, private val installed: String, repo: String, private val fits: (File) -> Boolean, private val web: Web = GitHub(),
              private val clock: () -> Long = System::currentTimeMillis, private val io: CoroutineDispatcher = Dispatchers.IO) : ViewModel() {
    sealed interface State {
        data object Idle : State; data object Looking : State; data object Newest : State
        class Failed(val says: String) : State
        /** There is a new version. [says] tells why the last try to get it did not work. */
        class Found(val release: Release, val says: String? = null) : State
        class Loading(val release: Release, val part: Float) : State
        class Ready(val release: Release, val file: File) : State
    }
    var state by mutableStateOf<State>(State.Idle); private set
    /** Something new to point out. */
    val news get() = release != null
    private val release get() = when (val s = state) { is State.Found -> s.release; is State.Loading -> s.release; is State.Ready -> s.release; else -> null }
    /** Something new that the app has not pointed out by itself yet. It does so once for each version. */
    val calls get() = release.let { it != null && it.version != known.told }
    /** True while it looks without having been asked. */
    var quietly by mutableStateOf(false); private set

    private val latest = "https://api.github.com/repos/$repo/releases/latest"
    private val memory = Memory(memory); private var known by mutableStateOf(this.memory.read()); private var triedAt = 0L
    private var job: Job? = null; private var tries = 0; private var looking: Job? = null

    init {
        val r = known.release?.let(::read)?.takeIf(::isNew); if (r != null && r.version != known.skipped) state = State.Found(r)
        viewModelScope.launch(io) { shelf.listFiles()?.forEach { if (r == null || it.name != name(r)) it.delete() } } // what is left of older updates
    }

    private fun read(text: String): Release? = try { Release.of(text) } catch (e: JSONException) { null }
    private fun isNew(r: Release) = Release.newer(r.version, installed)
    private fun name(r: Release) = "Skymere-${r.version}.apk"
    private fun remember(how: (Known) -> Known) { known = how(known); viewModelScope.launch(io) { memory.change(how) } }
    /** Takes over what was found, or skipped in the notification, while the app was closed. */
    fun reload() {
        val now = memory.read(); if (now == known || state is State.Looking || state is State.Loading || state is State.Ready) return
        known = now; val r = now.release?.let(::read)?.takeIf { isNew(it) && it.version != now.skipped }
        if (r == null) { if (state is State.Found) state = State.Idle } else if (release?.version != r.version) state = State.Found(r)
    }
    /** The new version has been pointed out. The red dot stays. */
    fun heard() { val v = release?.version ?: return; if (known.told != v) remember { it.copy(told = v) } }
    /** True once, when it is time to ask for notifications. */
    fun mayAsk(): Boolean { if (known.asked) return false; remember { it.copy(asked = true) }; return true }

    /** The app is at the front. Looks once a day at most, and tells only when there is something new. */
    fun daily() { val now = clock(); if (now - known.checkedAt in 0 until DAY || now - triedAt in 0 until HOUR) return; triedAt = now; look(false) }

    /** [asked] by the user, who then hears about every outcome, also about a version they skipped. */
    fun look(asked: Boolean) {
        if (state is State.Looking || state is State.Loading || state is State.Ready || !asked && looking?.isActive == true) return
        looking?.cancel()
        val before = state; if (asked) state = State.Looking
        quietly = !asked
        looking = viewModelScope.launch {
            val since = clock(); val after = try {
                val a = withContext(io) { web.read(latest) }
                when (a.code) { 200 -> a.text to Release.of(a.text); 404 -> null to null; 403, 429 -> throw Busy(); else -> throw IOException("Answer ${a.code}") }
                    .let { (text, r) -> val at = clock(); remember { it.copy(checkedAt = at, release = text, skipped = if (asked) null else it.skipped) }; if (r != null && isNew(r)) (if (r.version == known.skipped) State.Idle else State.Found(r)) else State.Newest }
            } catch (e: Busy) { State.Failed("GitHub is busy. Try again later.") } catch (e: IOException) { State.Failed("Can't reach GitHub.") } catch (e: JSONException) { State.Failed("Couldn't check. Try again later.") }
            if (!asked) { delay(SHOWN - (clock() - since).coerceIn(0, SHOWN)); quietly = false } // long enough to be read
            state = if (before is State.Found && after is State.Failed) State.Found(before.release, if (asked) after.says else before.says) else if (asked || after is State.Found && after.release.version != known.skipped) after else if (after is State.Failed) before else State.Idle
        }
    }
    private class Busy : Exception()

    /** Gets the new version and checks it. A file from an earlier try is used again if it is whole. */
    fun fetch() {
        val r = (state as? State.Found)?.release ?: return; looking?.cancel(); quietly = false; state = State.Loading(r, 0f)
        job = viewModelScope.launch {
            state = try { withContext(io) { val file = File(shelf, name(r)); get(r, file); State.Ready(r, file) } }
            catch (e: CancellationException) { throw e }
            catch (e: Unsafe) { State.Found(r, "The download did not pass its safety check, so it was deleted.") }
            catch (e: IOException) { State.Found(r, "The download stopped. Check your connection and try again.") }
        }
    }
    private class Unsafe : Exception()
    private suspend fun get(r: Release, file: File) {
        val sum = r.sum ?: r.sumAt?.let { web.read(it) }?.takeIf { it.code == 200 }?.let { Release.sum(it.text) } ?: throw Unsafe()
        if (file.exists()) { if (sumOf(file) == sum && fits(file)) return; file.delete() }
        shelf.mkdirs(); val part = File(shelf, "${file.name}.${++tries}.part"); val scope = kotlin.coroutines.coroutineContext; var shown = 0
        try { // a stopped try may still be waiting for the network, so each one has a file of its own
            web.save(r.apk, part) { n ->
                scope.ensureActive(); val percent = if (r.size > 0) (n * 100 / r.size).toInt().coerceAtMost(100) else 0
                if (percent != shown) { shown = percent; viewModelScope.launch { if (scope.isActive && state is State.Loading) state = State.Loading(r, percent / 100f) } }
            }
            if (sumOf(part) != sum || !fits(part)) throw Unsafe()
            if (!part.renameTo(file)) throw IOException("Could not keep the file")
        } finally { part.delete() }
    }
    private fun sumOf(f: File): String { val d = MessageDigest.getInstance("SHA-256"); f.inputStream().use { s -> val b = ByteArray(65_536); while (true) { val n = s.read(b); if (n < 0) break; d.update(b, 0, n) } }
        return d.digest().joinToString("") { "%02x".format(it) } }

    /** Whether the download is still there. Android may clear it away when space runs short, and then it has to be fetched again. */
    fun whole(): Boolean { val s = state as? State.Ready ?: return false; if (s.file.exists()) return true; state = State.Found(s.release, "Android has cleared the download away. Please get it again."); return false }
    fun stop() { val r = (state as? State.Loading)?.release ?: return; job?.cancel(); state = State.Found(r) }
    /** Says no more about this version, unless the user asks again. */
    fun skip() { val r = (state as? State.Found)?.release ?: return; state = State.Idle; remember { it.copy(skipped = r.version) } }

    companion object { const val DAY = 24 * 3_600_000L; private const val HOUR = 3_600_000L; private const val SHOWN = 1800L }
}
