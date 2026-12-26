package com.biplov.skymere

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.job.JobScheduler
import androidx.compose.ui.test.*
import com.biplov.skymere.data.Settings
import com.biplov.skymere.data.Store
import com.biplov.skymere.update.*
import com.biplov.skymere.wallpaper.WallpaperSetup
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.IOException
import java.nio.file.Files

/** How a new version is pointed out: the toast while the app looks, the card over the scene, and the notification. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [35])
class AnnounceTest : ScreenTest() {
    private val c: Application get() = RuntimeEnvironment.getApplication(); private val notes get() = c.getSystemService(NotificationManager::class.java)
    private fun release(v: String) = """{"tag_name":"v$v","html_url":"https://github.com/a/b/releases/tag/v$v","body":"- Live wallpaper with its own city\n- A new version is pointed out as soon as it is there","assets":[{"name":"x.apk","size":2600000,"browser_download_url":"https://github.com/a/b/x.apk","digest":"sha256:${sum("apk")}"}]}"""
    private fun sum(t: String) = java.security.MessageDigest.getInstance("SHA-256").digest(t.toByteArray()).joinToString("") { "%02x".format(it) }
    private var answer: () -> Web.Answer = { Web.Answer(200, release("9.0")) }; private var asks = 0
    private val web = object : Web { override fun read(url: String): Web.Answer { asks++; return answer() }; override fun save(url: String, to: File, done: (Long) -> Unit) { to.writeText("apk"); done(3) } }
    private fun updates(dir: File = Files.createTempDirectory("up").toFile()) = Updates(File(dir, "update.json"), File(dir, "shelf"), "1.0", "a/b", { true }, web, { NOW }, Dispatchers.Main)
    private fun long(times: Int = 6) = repeat(times) { ui.mainClock.advanceTimeBy(400); settle() }
    private fun tap(n: SemanticsNodeInteraction) { n.performTouchInput { click() }; settle() }
    private val title get() = ui.onAllNodesWithText("Skymere 9.0 is here"); private val toast get() = ui.onAllNodesWithText("Checking for updates")
    private fun until(what: String, ok: () -> Boolean) { repeat(30) { if (ok()) return; ui.mainClock.advanceTimeBy(100); settle() }; fail(what) }
    private fun there(n: SemanticsNodeInteractionCollection) = n.fetchSemanticsNodes().isNotEmpty()
    @After fun end() { Notice.web = GitHub(); Notice.front = false }

    @Test fun itLooksByItselfSaysSoAndShowsTheCardOnce() {
        val dir = Files.createTempDirectory("up").toFile(); val u = updates(dir); val a = app(model(2), open = false, updates = u); until("the toast") { there(toast) }; settle(); save("announce-toast", a); title.assertCountEquals(0)
        until("the card") { there(title) }; long(1); toast.assertCountEquals(0); save("announce-card", a); assertEquals(1, asks); tap(ui.onNodeWithText("Later")); long(2); title.assertCountEquals(0); assertTrue("the red dot stays", u.news)
        ui.onNodeWithContentDescription("Settings. A new version is available.").assertExists(); close(); shown = null
        val v = updates(dir); app(model(2), open = false, updates = v); long(); title.assertCountEquals(0); assertTrue(v.news); assertEquals("once a day", 1, asks)
    }
    @Test fun theCardWaitsAndATapBesideItClosesIt() {
        val u = updates(); app(model(2), open = true, updates = u); long(12); title.assertCountEquals(0); assertTrue("the menu is open", u.calls); shown!!.get().let { (it as androidx.activity.ComponentActivity).onBackPressedDispatcher.onBackPressed() }; until("after the menu") { there(title) }; long(1)
        ui.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(centerX, height * .3f)) }; long(2); title.assertCountEquals(0); assertFalse(u.calls); assertTrue(u.news)
    }
    @Test fun theCardDownloadsAndOffersToInstall() {
        shadowOf(notes).setNotificationsEnabled(false); val u = updates(); val a = app(model(1), open = false, updates = u); until("the card") { there(title) }; long(1); tap(ui.onNodeWithText("Download")); long(2); assertTrue(u.state is Updates.State.Ready); long(12); assertNull("nothing is asked over the card", shadowOf(a).lastRequestedPermission)
        title.assertCountEquals(1); save("announce-ready", a); a.onBackPressedDispatcher.onBackPressed(); long(2); title.assertCountEquals(0); assertFalse(a.isFinishing)
    }
    @Test fun nothingIsSaidWhenThereIsNothingNew() {
        answer = { Web.Answer(404, "") }; val u = updates(); val a = app(model(1), open = false, updates = u); until("the toast") { there(toast) }; until("gone") { !there(toast) }; title.assertCountEquals(0); assertEquals(Updates.State.Idle, u.state); assertFalse(u.quietly); close(); shown = null; assertFalse(a.isFinishing && u.news)
        val m = model(1); m.choose(m.settings.copy(updates = false)); val n = asks; app(m, open = false, updates = updates()); long(); assertEquals("switched off", n, asks); toast.assertCountEquals(0); close(); shown = null
        // The welcome page never rests, so it is moved on by hand.
        ui.mainClock.autoAdvance = false; app(model(0, new = true), open = false, updates = updates(), painter = BookPainter()); repeat(40) { ui.mainClock.advanceTimeBy(100); shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100)) }; assertEquals("not on the welcome page", n, asks)
    }
    @Test fun cardsOnOtherScreens() {
        for ((n, w) in listOf("side" to SIDE, "tablet" to "w1280dp-h800dp-land-xhdpi")) { val a = app(model(1), w, open = false, updates = updates()); until("toast") { there(toast) }; save("announce-toast-$n", a); until("card") { there(title) }; long(1); save("announce-$n", a); ui.onNodeWithText("Later").assertIsDisplayed(); close(); shown = null }
        RuntimeEnvironment.setFontScale(2f); val a = app(model(1), open = false, updates = updates()); until("card") { there(title) }; long(1); save("announce-large-text", a); close(); shown = null; RuntimeEnvironment.setFontScale(1f)
        val m = model(1); m.choose(Settings(grey = true, welcomed = true, seen = Settings.NEWS)); val b = app(m, open = false, updates = updates()); until("toast") { there(toast) }; save("announce-toast-grey", b); until("card") { there(title) }; long(1); save("announce-grey", b)
    }

    private val memory get() = Memory(File(c.filesDir, "update.json"))
    private val posted get() = shadowOf(notes).allNotifications
    @Test fun aNotificationComesOnceForEachVersion() {
        Notice.web = web; Notice.look(c, NOW); val n = posted.single(); assertEquals("Skymere 9.0 is here", n.extras.getString(Notification.EXTRA_TITLE)); assertEquals("Live wallpaper with its own city", n.extras.getCharSequence(Notification.EXTRA_TEXT).toString()); assertEquals(listOf("Download", "Skip this version"), n.actions.map { it.title.toString() })
        val go = shadowOf(n.actions[0].actionIntent).savedIntent; assertTrue(go.getBooleanExtra(Notice.FETCH, false)); assertEquals(MainActivity::class.java.name, go.component!!.className)
        notes.cancelAll(); Notice.look(c, NOW + 25 * 3_600_000L); assertEquals(2, asks); assertTrue("not twice", posted.isEmpty()); answer = { Web.Answer(200, release("9.1")) }; Notice.look(c, NOW + 50 * 3_600_000L); assertEquals(1, posted.size); Notice.skip(c, "9.1"); assertTrue(posted.isEmpty()); assertEquals("9.1", memory.read().skipped)
    }
    @Test fun itStaysSilentWhenItShould() {
        Notice.web = web; Notice.front = true; Notice.look(c, NOW); assertEquals("the app is open", 0, asks); Notice.front = false; memory.change { it.copy(told = "9.0") }; Notice.look(c, NOW); assertTrue("already seen in the app", posted.isEmpty())
        memory.change { Known() }; answer = { throw IOException() }; Notice.look(c, NOW); assertTrue(posted.isEmpty()); assertEquals("tries again next time", 0L, memory.read().checkedAt); answer = { Web.Answer(200, release("0.9")) }; Notice.look(c, NOW); assertTrue("older than this one", posted.isEmpty())
        answer = { Web.Answer(200, release("9.0")) }; memory.change { Known() }; val s = Store(File(c.filesDir, "weather")); s.save(Settings(notices = false)); Notice.look(c, NOW); assertTrue(posted.isEmpty()); s.save(Settings()); shadowOf(notes).setNotificationsEnabled(false); Notice.look(c, NOW); assertTrue(posted.isEmpty())
    }
    @Test fun theDailyLookIsPlannedOnlyWhenWanted() {
        val jobs = c.getSystemService(JobScheduler::class.java); val on = { jobs.getPendingJob(3) != null }; Notice.plan(c, Settings()); assertTrue(on()); assertTrue(jobs.getPendingJob(3)!!.isPersisted); Notice.plan(c, Settings(notices = false)); assertFalse(on()); Notice.plan(c, Settings()); Notice.plan(c, Settings(updates = false)); assertFalse(on())
        shadowOf(notes).setNotificationsEnabled(false); Notice.plan(c, Settings()); assertFalse(on())
    }
    /** What happened in the notification while the app was closed counts in the app too. */
    @Test fun theAppAndTheNotificationShareWhatTheyKnow() {
        val dir = Files.createTempDirectory("up").toFile(); val file = Memory(File(dir, "update.json")); val u = updates(dir); assertFalse(u.news); file.change { it.copy(checkedAt = NOW, release = release("9.0"), notified = "9.0") }; u.reload(); assertTrue(u.calls); u.daily(); settle(); assertEquals(0, asks)
        file.change { it.copy(skipped = "9.0") }; u.reload(); assertFalse(u.news); assertEquals("9.0", file.read().notified); assertTrue(u.mayAsk()); settle(); assertEquals("nothing is lost", "9.0", file.read().skipped); assertTrue(file.read().asked)
    }
    @Test fun theSettingsHaveTheSwitchAndTheWayToTheWallpaper() {
        val m = model(1); answer = { Web.Answer(404, "") }; val a = app(m, open = false, updates = updates()); long(); tap(ui.onNode(hasClickLabel("Open the settings"))); save("settings-new", a); tap(ui.onNodeWithText("Live wallpaper")); assertEquals(WallpaperSetup::class.java.name, shadowOf(a).nextStartedActivity.component!!.className)
        ui.onNodeWithText("Notification").performScrollTo(); save("settings-updates", a); ui.onNodeWithText("Notification").performClick(); settle(); assertFalse(m.settings.notices); ui.onNodeWithText("Look for new versions").performClick(); settle(); ui.onAllNodesWithText("Notification").assertCountEquals(0)
    }
    @Test fun theSettingsHaveThePrecipitationAlerts() {
        val m = model(1); val a = app(m, open = false, updates = null); long(); val gear = { tap(ui.onNode(hasClickLabel("Open the settings"))) }; gear(); fun flip(t: String) = ui.onNode(hasText(t) and isToggleable())
        flip("Precipitation alerts").performScrollTo().assertIsOff(); ui.onAllNodesWithText("Weather notification").assertCountEquals(0); save("settings-notices-off", a); flip("Precipitation alerts").performClick(); settle(); assertTrue(m.settings.rain); flip("Precipitation alerts").assertIsOn(); save("settings-notices", a); close(); shown = null
        // Android asks first. Once that is allowed the work begins, without leaving the app.
        val jobs = c.getSystemService(JobScheduler::class.java); shadowOf(notes).setNotificationsEnabled(false); m.choose(m.settings.copy(rain = false)); Thread.sleep(100); jobs.cancelAll(); val d = app(m, open = false, updates = null); long(); gear(); flip("Precipitation alerts").performScrollTo().performClick(); settle(); assertTrue(m.settings.rain); flip("Precipitation alerts").assertIsOff(); assertNull(jobs.getPendingJob(1))
        answered(d); flip("Precipitation alerts").assertIsOn(); until("planned") { Thread.sleep(20); jobs.getPendingJob(1) != null }; close(); shown = null
        // Only this kind was turned off on Android's own page, so that page opens.
        notes.createNotificationChannel(android.app.NotificationChannel("rain", "Precipitation alerts", NotificationManager.IMPORTANCE_NONE)); val b = app(m, open = false, updates = null); long(); gear(); flip("Precipitation alerts").performScrollTo().assertIsOff(); flip("Precipitation alerts").performClick(); settle(); assertEquals(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, shadowOf(b).nextStartedActivity.action)
    }
    /** Somebody allows what Android has just asked. */
    private fun answered(a: androidx.activity.ComponentActivity) {
        val q = shadowOf(a).lastRequestedPermission; assertEquals(listOf(android.Manifest.permission.POST_NOTIFICATIONS), q.requestedPermissions.toList()); shadowOf(notes).setNotificationsEnabled(true); @Suppress("DEPRECATION") a.onRequestPermissionsResult(q.requestCode, q.requestedPermissions, intArrayOf(0)); settle()
    }
    @Test fun notificationsAreAskedForOnce() {
        answer = { Web.Answer(404, "") }; val dir = Files.createTempDirectory("up").toFile(); val jobs = c.getSystemService(JobScheduler::class.java); shadowOf(notes).setNotificationsEnabled(false); jobs.cancelAll()
        val o = app(model(1), open = true, updates = updates(dir)); long(12); assertNull("the menu is open", shadowOf(o).lastRequestedPermission); close(); shown = null
        val u = updates(dir); val a = app(model(1), open = false, updates = u); assertNull("not at once", shadowOf(a).lastRequestedPermission); long(12); assertNull(jobs.getPendingJob(1)); answered(a); until("the weather is kept fresh") { Thread.sleep(20); jobs.getPendingJob(1) != null && jobs.getPendingJob(3) != null }; close(); shown = null
        shadowOf(notes).setNotificationsEnabled(false); val b = app(model(1), open = false, updates = updates(dir)); long(12); assertNull("only once", shadowOf(b).lastRequestedPermission); close(); shown = null
        shadowOf(notes).setNotificationsEnabled(true); val v = updates(); val d = app(model(1), open = false, updates = v); long(12); assertNull("allowed already", shadowOf(d).lastRequestedPermission); assertTrue(v.mayAsk())
    }
}
