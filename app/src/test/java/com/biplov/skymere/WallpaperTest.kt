package com.biplov.skymere

import android.app.Application
import android.app.WallpaperManager
import android.app.job.JobScheduler
import android.content.ComponentName
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.*
import com.biplov.skymere.data.*
import com.biplov.skymere.data.Settings
import com.biplov.skymere.scene.*
import com.biplov.skymere.ui.LocalPainter
import com.biplov.skymere.wallpaper.*
import com.biplov.skymere.widget.Widgets
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt

/** The live wallpaper: what it shows, where it gets that from, and the two pages that ask for it. Saves a picture of each. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [35], qualifiers = PHONE)
class WallpaperTest : ScreenTest() {
    private val c: Application get() = RuntimeEnvironment.getApplication(); private val store get() = Store(File(c.filesDir, "weather")); private val jobs get() = c.getSystemService(JobScheduler::class.java)
    /** As on a phone with gestures. */
    private val BARS = Insets(top = 118, bottom = 63); private val mumbai = FAMOUS[0].place; private val delhi = FAMOUS[1].place; private var used = true; private var now = NOW; private val asks = AtomicInteger()
    @Before fun start() {
        shadowOf(c.getSystemService(android.app.NotificationManager::class.java)).setNotificationsEnabled(false) // they need weather too, which is tested elsewhere
        Wallpapers.inUse = { used }; Widgets.clock = { now }; Widgets.service = Service { u -> if ("forecast" in u) { asks.incrementAndGet(); read("mumbai") } else throw ServiceException(Trouble.FAULT) } }
    @After fun end() { runBlocking { Widgets.rest() }; Wallpapers.shown.clear(); Widgets.clock = System::currentTimeMillis }
    /** Until nothing is being read or written in the background. Unlike Android, Windows does not let a file be replaced while it is read. */
    private fun quiet() { runBlocking { Widgets.scope.coroutineContext.job.children.toList().forEach { it.join() } }; shadowOf(android.os.Looper.getMainLooper()).idle() }
    private fun until(what: String, ok: () -> Boolean) { val by = System.currentTimeMillis() + 4000; while (!ok() && System.currentTimeMillis() < by) { shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(10) }; assertTrue(what, ok()) }

    @Test fun itKeepsItsOwnCityAndColours() {
        assertNull("nothing chosen anywhere", Wallpapers.look(c).city); store.save(listOf(mumbai, delhi), mumbai.id); store.save(Settings(grey = true)); store.save(mumbai.id, read("mumbai"), now)
        Wallpapers.look(c).let { assertEquals("until it is set it follows the app", mumbai.id, it.city); assertTrue(it.grey); assertFalse("no bars and no temperature", it.scene.known); assertEquals(12.0, it.hour(), 0.0) }
        Wallpapers.begin(c); until("remembered") { store.wallpaper() == Wall(null, true) }; store.save(Wall(mumbai, true)); store.save(listOf(delhi), delhi.id); store.save(Settings(grey = false)); store.forget(mumbai.id); store.tidy(setOf(delhi.id))
        Wallpapers.look(c).let { assertEquals(mumbai.id, it.city); assertTrue(it.grey) }; assertNotNull("its weather stays when the city leaves the list", store.forecast(mumbai.id))
        Wallpapers.choose(c, Wall(delhi, false)); Wallpapers.look(c).let { assertEquals(delhi.id, it.city); assertFalse(it.grey) }; Wallpapers.begin(c); quiet(); assertEquals("setting it again changes nothing", Wall(delhi, false), store.wallpaper())
        store.tidy(setOf(delhi.id)); assertNull(store.forecast(mumbai.id)); File(c.filesDir, "weather/wallpaper.json").writeText("{\"place\":3}"); assertNull("an unreadable choice is none", store.wallpaper())
    }
    @Test fun itFollowsTheAppWhenAsked() = runBlocking {
        store.save(Wall(null, true)); store.save(listOf(mumbai, delhi), mumbai.id); assertEquals(Wall(null, true), store.wallpaper()); assertEquals(mumbai.id, Wallpapers.look(c).city)
        store.save(listOf(mumbai, delhi), delhi.id); store.save(Settings(grey = false)); Wallpapers.look(c).let { assertEquals("the city now open in the app", delhi.id, it.city); assertTrue("its colours stay its own", it.grey) }
        // A place out in the country: the app looks up its surroundings, the wallpaper only its weather, and not over and over.
        val far = Place(77L, "Faraway", "Meghalaya", "India", 25.5, 91.8); store.save(listOf(far), far.id); Widgets.fetch(c, -1); assertEquals(1, asks.get()); assertNotNull(store.forecast(far.id)); Widgets.freshWallpaper(c); assertNull(jobs.getPendingJob(2))
        store.save(Wall(far, true)); Widgets.freshWallpaper(c); assertNotNull("its own city still needs them", jobs.getPendingJob(2))
    }
    @Test fun itsWeatherStaysFresh() = runBlocking {
        store.save(Wall(mumbai, false)); Widgets.fetch(c, 0); assertEquals("fetched with the widgets", 1, asks.get()); assertNotNull(store.forecast(mumbai.id)); Widgets.fetch(c, 0); assertEquals("not twice within the hour", 1, asks.get())
        now += 2 * 3_600_000L; Widgets.fetch(c, -1); assertEquals(2, asks.get()); Widgets.keepFresh(c); assertNotNull("every half hour", jobs.getPendingJob(1)); used = false; now += 2 * 3_600_000L; Widgets.fetch(c, 0); assertEquals("nobody shows it", 2, asks.get()); assertNull(jobs.getPendingJob(1))
        // A scene that comes into view asks for weather itself, but not again and again.
        used = true; Widgets.freshWallpaper(c); assertNotNull(jobs.getPendingJob(2)); jobs.cancel(2); Widgets.freshWallpaper(c); assertNull(jobs.getPendingJob(2)); now += 11 * 60_000L; Widgets.freshWallpaper(c); assertNotNull(jobs.getPendingJob(2))
    }
    @Test fun aSceneFollowsTheClockAndTheChoice() {
        store.save(Wall(mumbai, false)); store.save(mumbai.id, read("mumbai"), now); val service = Robolectric.buildService(SkyWallpaper::class.java).create().get(); val s = service.onCreateEngine() as SkyWallpaper.Scene
        Wallpapers.shown += s; fun hour(): Double { s.motion.step(.0); return s.motion.hour }; assertEquals(12.0, hour(), 0.0); assertTrue("no lightning on a home screen", s.motion.calm)
        now += 3_600_000L; s.reload(); until("glides to the next hour") { s.motion.target == 13.0 }; assertTrue(hour() < 13); repeat(400) { s.motion.step(.03) }; assertEquals(13.0, hour(), .01)
        now += 5 * 3_600_000L; s.reload(leap = true); until("is there at once") { s.motion.target == 18.0 }; assertEquals(18.0, hour(), 0.0)
        val day = s.motion.place; store.save(delhi.id, read("tromso"), now); Wallpapers.choose(c, Wall(delhi, true)); until("the new city, in grey") { s.motion.grey && s.motion.place !== day }; assertEquals("Delhi", s.motion.place.name)
        // Following the app, it changes as soon as another city is open there.
        store.save(listOf(mumbai, delhi), delhi.id); store.save(Wall(null, true)); val m = WeatherModel(store, Service { throw ServiceException(Trouble.FAULT) }, { now }, Dispatchers.Main, saved = Wallpapers::changed); m.open(mumbai); until("the city of the app") { s.motion.place.name == "Mumbai" }; assertTrue(s.motion.grey)
        android.provider.Settings.Global.putFloat(c.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f); s.reload(); until("stands still without animations") { s.motion.still }
        val inks = s.onComputeColors(); assertEquals("grey menus too", inks.primaryColor.red(), inks.primaryColor.blue(), .01f); service.onDestroy()
    }
    /** Two updates at once: the one that started first has read the old choice and takes longer. */
    @Test fun aSlowUpdateDoesNotUndoTheLatestChoice() {
        store.save(Wall(mumbai, false)); store.save(mumbai.id, read("mumbai"), now); val service = Robolectric.buildService(SkyWallpaper::class.java).create().get(); val s = service.onCreateEngine() as SkyWallpaper.Scene; Wallpapers.shown += s
        val here = Thread.currentThread(); val first = AtomicInteger(); val held = CountDownLatch(1); val go = CountDownLatch(1)
        Widgets.clock = { if (Thread.currentThread() !== here && Throwable().stackTrace.any { it.methodName == "look" } && first.getAndIncrement() == 0) { held.countDown(); go.await(5, TimeUnit.SECONDS) }; now }
        s.reload(); assertTrue(held.await(5, TimeUnit.SECONDS)); Wallpapers.choose(c, Wall(mumbai, true)); until("the new choice") { s.motion.grey }
        go.countDown(); quiet(); assertTrue("and it stays", s.motion.grey); service.onDestroy()
    }
    /** The temperature is only for the home screen: it leaves when the screen goes dark, stays away while the phone is locked and comes back once it is open. */
    @Test fun theTemperatureStaysOffTheLockScreen() {
        val keys = shadowOf(c.getSystemService(android.app.KeyguardManager::class.java)); fun tell(what: String) { c.sendBroadcast(android.content.Intent(what)); shadowOf(android.os.Looper.getMainLooper()).idle() }
        store.save(Settings(fahrenheit = true)); store.save(Wall(mumbai, false)); store.save(mumbai.id, read("mumbai"), now); val service = Robolectric.buildService(SkyWallpaper::class.java).create().get(); val s = service.onCreateEngine() as SkyWallpaper.Scene
        fun gone(): Double { s.motion.step(.0); return s.motion.faded }; val m = s.motion; Wallpapers.shown += s; s.onVisibilityChanged(true); assertEquals("off at first", 1.0, gone(), 0.0); quiet(); Wallpapers.choose(c, Wall(mumbai, false, degrees = true)); until("chosen") { m.place.known }; assertEquals("in the unit chosen in the app", sceneOf(mumbai, store.forecast(mumbai.id), now, fahrenheit = true).day.hours[12].temp, m.place.day.hours[12].temp)
        keys.setKeyguardLocked(true); s.onVisibilityChanged(true); assertEquals("locked", 1.0, gone(), 0.0); repeat(20) { m.step(.05) }; assertEquals(1.0, m.faded, 0.0)
        keys.setKeyguardLocked(false); tell(android.content.Intent.ACTION_USER_PRESENT); assertTrue(m.busy); m.step(.06); assertTrue("dissolves in", m.faded in .5..<1.0); repeat(6) { m.step(.06) }; assertEquals(0.0, m.faded, 0.0)
        s.onVisibilityChanged(false); s.onVisibilityChanged(true); assertEquals("back from an app it is simply there", 0.0, gone(), 0.0)
        tell(android.content.Intent.ACTION_SCREEN_OFF); assertEquals("gone at once", 1.0, gone(), 0.0); s.onVisibilityChanged(false); keys.setKeyguardLocked(true); s.onVisibilityChanged(true); assertEquals(1.0, gone(), 0.0)
        // Switched off again, it is gone from the home screen too and Android is no longer asked to tell.
        keys.setKeyguardLocked(false); s.onVisibilityChanged(true); quiet(); Wallpapers.choose(c, Wall(mumbai, false)); until("without it") { !s.motion.place.known }; repeat(9) { m.step(.06) }; assertEquals(1.0, m.faded, 0.0); tell(android.content.Intent.ACTION_USER_PRESENT); assertEquals(1.0, gone(), 0.0)
        // A wallpaper that is only for the lock screen never has it.
        quiet(); Wallpapers.choose(c, Wall(mumbai, false, degrees = true)); until("on again") { m.place.known }; repeat(9) { m.step(.06) }; assertEquals(0.0, m.faded, 0.0); s.onWallpaperFlagsChanged(WallpaperManager.FLAG_LOCK); repeat(9) { m.step(.06) }; assertEquals(1.0, m.faded, 0.0); s.onWallpaperFlagsChanged(WallpaperManager.FLAG_LOCK or WallpaperManager.FLAG_SYSTEM); repeat(9) { m.step(.06) }; assertEquals(0.0, m.faded, 0.0); s.onDestroy(); service.onDestroy()
    }
    /** Only the numbers come and go. Everything else is the same picture as without them. */
    @Test fun nothingMovesWhenTheTemperatureComes() {
        val p = sceneOf(mumbai, Forecast(read("mumbai"), now), now); for ((w, h) in listOf(1080 to 2400, 1080 to 1920, 2400 to 1080, 1600 to 2560, 2560 to 1600)) {
            val with = SceneLayout.wallpaper(w, h, 2.625f, BARS, degrees = true); val app = SceneLayout.of(w, h, 2.625f, BARS); assertEquals(app.digitsRight, with.digitsRight); assertEquals(app.digitsY, with.digitsY); assertEquals(app.digitScale, with.digitScale, 0.0); val map = com.biplov.skymere.art.drawLand(with, p.seed, p.look)
            assertArrayEquals("the same land", map.rgba, com.biplov.skymere.art.drawLand(SceneLayout.wallpaper(w, h, 2.625f, BARS), p.seed, p.look).rgba)
            for (hour in listOf(7.0, 12.0, 17.0, 21.0)) { fun cells(on: Boolean): Pair<ByteArray, FloatArray> { val m = SceneMotion(p, hour).apply { calm = true; hush = 1f; numbers(on, atOnce = true); step(.0) }; return Frame(with, map, p.seed, p.look).let { it.draw(m); it.cells.copyOf() to it.values.copyOf() } }
                val (a, va) = cells(true); val (b, vb) = cells(false); assertArrayEquals("sun, moon and clouds", va, vb, 0f); val moved = (a.indices step 4).filter { a[it + 3] != b[it + 3] }.map { it / 4 }; assertTrue(moved.size > 200)
                for (i in moved) { val x = i % with.w; val y = i / with.w; assertTrue("$x $y", x >= with.digitsLeft && x <= with.digitsRight + 2 && y >= with.digitsY - 2 && y <= with.digitsBottom + 2) } } }
    }
    @Test fun bothPagesAskAboutTheTemperature() {
        for (full in listOf(true, false)) { val a = page(model(3), full); ui.onNodeWithText("Temperature").assertIsOff(); ui.onNodeWithText("On the home screen only", useUnmergedTree = true).assertExists(); tap(ui.onNodeWithText("Temperature")); repeat(3) { again() }; ui.onNodeWithText("Temperature").assertIsOn(); save(if (full) "wallpage-full-degrees" else "wallpage-list-degrees", a)
            button("Set wallpaper").performClick(); assertEquals(Wall(null, false, true), done); close(); shown = null
            page(model(3), full, degrees = true); ui.onNodeWithText("Temperature").assertIsOn(); button("Set wallpaper").performClick(); assertTrue(done!!.degrees); close(); shown = null }
    }
    @Test fun androidIsAskedToSetIt() {
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get(); assertTrue(Wallpapers.set(a)); val i = shadowOf(a).nextStartedActivity; assertEquals(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER, i.action)
        assertEquals(ComponentName(c, SkyWallpaper::class.java), i.getParcelableExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName::class.java)); shadowOf(c).checkActivities(true); assertFalse("a phone without live wallpapers", Wallpapers.set(a))
    }

    /** The scene as it fills phones, tablets and the small pictures. */
    @Test fun scenes() {
        val book = BookPainter(true)
        fun shot(name: String, p: ScenePlace, hour: Double, w: Int = 1080, h: Int = 2400, grey: Boolean = false) {
            val l = SceneLayout.wallpaper(w, h, 2.625f, BARS); val m = SceneMotion(Wallpapers.bare(p), 12.0).apply { calm = true; this.grey = grey; leapTo(hour) }; repeat(240) { m.step(.03) }; val b = book.draw(l, m).bitmap
            File("build/screens").mkdirs(); File("build/screens/wall-$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; assertTrue(l.bank > l.horizon + 20)
        }
        val s = Sample.places; shot("phone", s[3], 17.9); shot("rain", s[7], 13.0); shot("snow", s[6], 11.0); shot("night", s[8], 22.0); shot("grey", s[1], 17.9, grey = true); shot("storm", s[4], 13.0); shot("lake", Sample.greeting, 7.0)
        shot("short", s[5], 12.0, 1080, 1920); shot("side", s[3], 17.9, 2400, 1080); shot("tablet", s[1], 12.0, 1600, 2560); shot("tablet-side", s[8], 17.5, 2560, 1600)
    }

    /** Waterline and shore are those of the app, whatever the screen and its bars, and the small picture shows the same. */
    @Test fun everythingStandsWhereTheAppHasIt() {
        for ((w, h) in listOf(1080 to 2400, 1080 to 1920, 2400 to 1080, 1600 to 2560, 2560 to 1600)) for (below in listOf(0, 63, 126)) {
            val bars = BARS.copy(bottom = below); val app = SceneLayout.of(w, h, 2.625f, bars, nameWidth = 300, tempRoom = 90); val wall = SceneLayout.wallpaper(w, h, 2.625f, bars)
            assertEquals(app.horizon, wall.horizon); assertEquals(app.bank, wall.bank); assertEquals(app.floor, wall.floor); assertEquals(app.originX, wall.originX); val small = wall.shrunk(w * 2 / 5, h * 2 / 5); assertEquals(wall.bank / wall.h.toDouble(), small.bank / small.h.toDouble(), .004); assertEquals(wall.horizon / wall.h.toDouble(), small.horizon / small.h.toDouble(), .004)
        }
        println("SHORE " + SceneLayout.wallpaper(1080, 2400, 2.625f, BARS).let { it.bank / it.h.toDouble() })
    }

    private var done: Wall? = null; private var left = false; private var book = BookPainter()
    /** Lets the picture on the page catch up with what was chosen. */
    private fun again() { book.most = 2; book.more.also { book.more = CompletableDeferred() }.complete(Unit); repeat(3) { ui.mainClock.advanceTimeBy(200); settle() } }
    private fun page(m: WeatherModel, full: Boolean, window: String = PHONE, act: String = "Set wallpaper", grey: Boolean = false, same: Boolean = true, home: Place? = m.current, degrees: Boolean = false): ComponentActivity {
        RuntimeEnvironment.setQualifiers(window); val s = Robolectric.buildActivity(ComponentActivity::class.java).setup(); shown = s; done = null; left = false; book = BookPainter(true).apply { most = 1; more = CompletableDeferred() }
        s.get().setContent { CompositionLocalProvider(LocalInspectionMode provides true, LocalPainter provides book) { WallpaperPage(m, home, same, grey, degrees, full, act, { left = true }) { done = it } } }; ui.waitForIdle(); settle(); return s.get()
    }
    private fun tap(n: SemanticsNodeInteraction) { n.performScrollTo(); n.performClick(); settle() }
    private fun button(t: String) = ui.onNode(hasText(t) and hasClickAction())

    @Test fun choosesOnTheFullPicture() {
        val a = page(model(4), true); save("wallpage-full", a); ui.onNodeWithText("Same as the app").assertIsSelected(); ui.onNodeWithText("Mumbai").assertIsNotSelected(); tap(ui.onNodeWithText("Delhi")); ui.onNodeWithText("Same as the app").assertIsNotSelected(); ui.onNodeWithText("Delhi").assertIsSelected(); tap(ui.onNodeWithText("Black and white")); again(); save("wallpage-full-grey", a); button("Set wallpaper").performClick(); assertEquals("Delhi", done?.place?.name); assertTrue(done!!.grey)
    }
    /** The first choice follows the app, and going back to it brings the app's city back to the picture. */
    @Test fun eitherPageCanFollowTheApp() {
        for (full in listOf(true, false)) {
            val m = model(3); page(m, full); button("Set wallpaper").performClick(); assertEquals("nothing touched", Wall(null, false), done); val same = { ui.onNodeWithText("Same as the app", useUnmergedTree = false) }
            tap(ui.onNodeWithText("Bangalore")); same().assertIsNotSelected(); assertEquals("Bangalore", m.current?.name); button("Set wallpaper").performClick(); assertEquals("Bangalore", done?.place?.name)
            tap(same()); same().assertIsSelected(); ui.onNodeWithText("Bangalore").assertIsNotSelected(); assertEquals("Mumbai", m.current?.name); button("Set wallpaper").performClick(); assertNull(done!!.place); close(); shown = null
        }
        page(model(3).also { it.open(delhi) }, false, same = false, home = mumbai); ui.onNodeWithText("Delhi").assertIsSelected(); ui.onNodeWithText("Same as the app").assertIsNotSelected(); close(); shown = null
        page(model(0), false); ui.onAllNodesWithText("Same as the app").assertCountEquals(0) // the app has no city yet
    }
    @Test fun choosesFromTheList() {
        val m = model(4); val a = page(m, false); save("wallpage-list", a); tap(ui.onNodeWithText("Delhi")); tap(ui.onNodeWithText("Black and white")); again(); save("wallpage-list-grey", a); button("Set wallpaper").performClick(); assertEquals("Delhi", done?.place?.name); assertTrue(done!!.grey); assertFalse("the app keeps its colours", m.settings.grey)
        ui.onNodeWithContentDescription("Back").performClick(); assertTrue(left)
    }
    /** Any city can be found and used, not only the saved ones. */
    @Test fun bothPagesFindOtherCities() {
        for (full in listOf(true, false)) {
            val a = page(model(2), full); tap(ui.onNodeWithText("Add a city")); ui.onNodeWithText("Which city should the wallpaper show?").assertExists(); ui.onNodeWithText("City I'm in", substring = true).assertExists(); if (full) save("wallpage-search", a)
            a.onBackPressedDispatcher.onBackPressed(); settle(); ui.onAllNodesWithText("Which city should the wallpaper show?").assertCountEquals(0); tap(ui.onNodeWithText("Add a city"))
            ui.onNode(hasSetTextAction()).performTextInput("Leh"); ui.waitUntil(5000) { ui.onAllNodesWithText("Ladakh, India").fetchSemanticsNodes().isNotEmpty() }; settle(); if (full) save("wallpage-found", a); ui.onNodeWithText("Ladakh, India").performClick(); settle()
            ui.onNodeWithText("Leh").assertIsSelected(); button("Set wallpaper").performClick(); assertEquals("Leh", done?.place?.name); close(); shown = null
        }
        page(model(0), true); button("Choose a city").performClick(); settle(); assertNull(done); ui.onNodeWithText("Which city should the wallpaper show?").assertExists()
    }
    @Test fun pagesOnOtherScreens() {
        for ((n, w) in listOf("side" to SIDE, "tablet" to "w800dp-h1280dp-port-xhdpi", "small" to "w360dp-h640dp-port-xhdpi")) for (full in listOf(true, false)) { val a = page(model(5), full, w); save("wallpage-${if (full) "full" else "list"}-$n", a); button("Set wallpaper").assertIsDisplayed(); close(); shown = null }
        for (full in listOf(true, false)) { RuntimeEnvironment.setFontScale(2f); val a = page(model(5), full); save("wallpage-${if (full) "full" else "list"}-large-text", a); close(); shown = null }
    }
}
