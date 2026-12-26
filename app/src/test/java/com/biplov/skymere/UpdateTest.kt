package com.biplov.skymere

import com.biplov.skymere.ui.plain
import com.biplov.skymere.update.Release
import com.biplov.skymere.update.Updates
import com.biplov.skymere.update.Updates.State
import com.biplov.skymere.update.Web
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateTest {
    private val queue = StandardTestDispatcher(); private val dir = Files.createTempDirectory("update").toFile(); private val shelf = File(dir, "shelf")
    private var time = 1_798_097_000_000L; private var asks = 0; private var loads = 0; private var fits = true; private var bytes = "the app"
    private var answer: () -> Web.Answer = { Web.Answer(200, release("v1.1")) }
    private fun sum(t: String) = MessageDigest.getInstance("SHA-256").digest(t.toByteArray()).joinToString("") { "%02x".format(it) }
    private fun release(tag: String, digest: String? = "sha256:" + sum("the app"), at: String = "https://github.com/a/b/releases/download/$tag/x.apk", more: String = "") =
        """{"tag_name":"$tag","body":"Better","html_url":"https://github.com/a/b/releases/tag/$tag",$more"assets":[{"name":"x.apk","size":7,"browser_download_url":"$at","digest":${digest?.let { "\"$it\"" }}},{"name":"x.apk.sha256","size":70,"browser_download_url":"https://github.com/a/b/x.apk.sha256"}]}"""
    private var onSave: (File) -> Unit = {}
    private val web = object : Web {
        override fun read(url: String): Web.Answer { if (url.endsWith(".sha256")) return Web.Answer(200, sum("the app").uppercase() + "  x.apk\n"); asks++; assertEquals("https://api.github.com/repos/a/b/releases/latest", url); return answer() }
        override fun save(url: String, to: File, done: (Long) -> Unit) { loads++; onSave(to); to.writeText(bytes); done(3); done(7) }
    }
    private fun updates(installed: String = "1.0") = Updates(File(dir, "update.json"), shelf, installed, "a/b", { fits }, web, { time }, queue).also { settle() }
    private fun settle() = queue.scheduler.advanceUntilIdle()
    private fun Updates.check() { look(true); assertTrue(state is State.Looking); settle() }
    @Before fun start() = Dispatchers.setMain(queue)
    @After fun end() { Dispatchers.resetMain(); dir.deleteRecursively() }

    @Test fun versionsAreOrderedByNumber() {
        for ((a, b) in listOf("1.1" to "1.0", "1.10" to "1.9", "2.0" to "1.9.9", "1.0.1" to "1.0", "1.1.0" to "1.0.1", "1.0" to "0.1", "1.1" to "1.1-beta", "1.1-beta" to "1.0")) { assertTrue("$a $b", Release.newer(a, b)); assertFalse("$b $a", Release.newer(b, a)) }
        assertFalse(Release.newer("1.0", "1")); assertFalse(Release.newer("1", "1.0"))
    }
    @Test fun onlyGitHubIsTrusted() {
        for (u in listOf("https://github.com/x", "https://api.github.com/x", "https://release-assets.githubusercontent.com/x?a=b")) assertTrue(u, Release.trusted(u))
        for (u in listOf("http://github.com/x", "https://github.com.evil.net/x", "https://evil.net/github.com", "https://me@github.com/x", "https://raw.githubusercontent.com/x", "file:///x", "", "https://exa mple")) assertFalse(u, Release.trusted(u))
    }
    @Test fun unusableReleasesAreNone() {
        assertNotNull(Release.of(release("v1.1"))); for (t in listOf(release("v1.1", more = "\"draft\":true,"), release("v1.1", more = "\"prerelease\":true,"), release("v1.1", at = "https://evil.net/x.apk"), release("nightly"), """{"tag_name":"v2","assets":[]}""")) assertNull(t, Release.of(t))
        assertEquals("", Release.of(release("v1.1").replace("\"Better\"", "null"))!!.notes)
    }
    @Test fun looksOnceADayAndKeepsWhatItFound() {
        val u = updates(); u.daily(); settle(); assertTrue(u.news); assertEquals(1, asks); u.daily(); settle(); assertEquals(1, asks); time += Updates.DAY - 1; assertTrue(updates().news); updates().daily(); settle(); assertEquals(1, asks)
        time += 1; updates().daily(); settle(); assertEquals(2, asks); val after = updates("1.1"); assertFalse("once installed it is no news", after.news)
    }
    @Test fun aQuietLookStaysQuiet() {
        answer = { throw IOException() }; val u = updates(); u.daily(); settle(); assertEquals(State.Idle, u.state); u.daily(); settle(); assertEquals("not again at once", 1, asks); time += 3_600_000; u.daily(); settle(); assertEquals(2, asks)
        answer = { Web.Answer(200, release("v1.0")) }; time += 3_600_000; u.daily(); settle(); assertEquals(State.Idle, u.state)
    }
    @Test fun aNewVersionCallsOnceAndALookByItselfIsSeen() {
        val u = updates(); u.daily(); assertTrue(u.quietly); assertEquals(State.Idle, u.state); settle(); assertFalse(u.quietly); assertTrue(u.calls); u.heard(); settle(); assertFalse(u.calls); assertTrue(u.news); assertFalse(updates().calls)
        answer = { Web.Answer(200, release("v1.2")) }; time += Updates.DAY; u.daily(); settle(); assertTrue("the next one calls again", u.calls); u.check(); assertFalse(u.quietly)
    }
    @Test fun askingAlwaysGetsAnAnswer() {
        val u = updates(); for ((a, says) in listOf<Pair<() -> Web.Answer, String>>({ throw IOException() } to "Can't reach GitHub.", { Web.Answer(403, "") } to "GitHub is busy. Try again later.", { Web.Answer(200, "<html>") } to "Couldn't check. Try again later.")) { answer = a; u.check(); assertEquals(says, (u.state as State.Failed).says) }
        answer = { Web.Answer(404, "") }; u.check(); assertEquals(State.Newest, u.state); answer = { Web.Answer(200, release("v1.0")) }; u.check(); assertEquals(State.Newest, u.state)
    }
    @Test fun aSkippedVersionReturnsOnlyWhenAsked() {
        val u = updates(); u.check(); u.skip(); settle(); assertFalse(u.news); time += Updates.DAY; u.daily(); settle(); assertFalse(u.news); assertFalse(updates().news)
        answer = { Web.Answer(200, release("v1.2")) }; time += Updates.DAY; u.daily(); settle(); assertTrue(u.news); u.skip(); u.check(); assertTrue(u.news)
    }
    @Test fun fetchesChecksAndReusesTheFile() {
        val u = updates(); u.check(); u.fetch(); settle(); val r = u.state as State.Ready; assertEquals("the app", r.file.readText()); assertEquals(listOf("Skymere-1.1.apk"), shelf.list()!!.toList())
        val again = updates(); again.fetch(); settle(); assertTrue(again.state is State.Ready); assertEquals(1, loads); updates("1.1"); assertEquals(0, shelf.list()!!.size)
    }
    @Test fun aWrongFileIsThrownAway() {
        bytes = "not the app"; val u = updates(); u.check(); u.fetch(); settle(); assertNotNull((u.state as State.Found).says); assertEquals(0, shelf.list()!!.size)
        bytes = "the app"; fits = false; u.fetch(); settle(); assertNotNull((u.state as State.Found).says); assertEquals(0, shelf.list()!!.size); fits = true; u.fetch(); settle(); assertTrue(u.state is State.Ready)
    }
    @Test fun theSumFileStandsInForAMissingDigest() { answer = { Web.Answer(200, release("v1.1", digest = null)) }; val u = updates(); u.check(); u.fetch(); settle(); assertTrue(u.state is State.Ready) }
    @Test fun stoppingLeavesTheOffer() { val u = updates(); u.check(); u.fetch(); u.stop(); settle(); assertNull((u.state as State.Found).says); u.fetch(); settle(); assertTrue(u.state is State.Ready) }
    /** A stopped try can hang in the network for a while. It must not touch what the next one fetches. */
    @Test fun aStoppedTryLeavesTheNextOneAlone() {
        val u = updates(); u.check(); val parts = ArrayList<File>(); onSave = { parts += it }; u.fetch(); queue.scheduler.runCurrent(); u.stop(); u.fetch(); settle(); assertTrue(u.state is State.Ready); assertEquals(parts.size, parts.toSet().size)
        assertEquals(listOf("Skymere-1.1.apk"), shelf.list()!!.toList())
    }
    @Test fun aKnownVersionSurvivesAFailedLook() { val u = updates(); u.check(); answer = { throw IOException() }; u.check(); assertEquals("Can't reach GitHub.", (u.state as State.Found).says); u.fetch(); settle(); assertTrue(u.state is State.Ready) }
    @Test fun aClearedDownloadIsFetchedAgain() { val u = updates(); assertFalse(u.whole()); u.check(); u.fetch(); settle(); assertTrue(u.whole()); (u.state as State.Ready).file.delete(); assertFalse(u.whole()); assertTrue(u.state is State.Found); u.fetch(); settle(); assertTrue(u.whole()) }
    @Test fun notesLoseTheirMarkup() = assertEquals("New\n• Bold and link\nEnd", plain("## New\r\n\r\n- **Bold** and [link](https://x.y)\r\n<!-- x -->\r\n```text\r\nabc\r\n```\r\nEnd\r\n\r\n---\r\n\r\nInstall"))
}
