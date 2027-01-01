package com.biplov.skymere

import android.Manifest.permission.POST_NOTIFICATIONS
import android.graphics.BitmapFactory
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import com.biplov.skymere.art.Facts
import com.biplov.skymere.data.News
import com.biplov.skymere.data.Place
import com.biplov.skymere.data.Settings
import com.biplov.skymere.data.Store
import com.biplov.skymere.wallpaper.WallpaperSetup
import com.biplov.skymere.wallpaper.Wallpapers
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What new versions tell people who had an older one, and only them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WhatsNewTest : ScreenTest() {
    private val book = BookPainter()
    @Before fun noWallpaper() { Wallpapers.inUse = { false } }
    private fun pass(ms: Long) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); ui.mainClock.advanceTimeBy(ms); shadowOf(Looper.getMainLooper()).idle() }
    private fun snap(name: String, a: ComponentActivity) { book.writing = true; pass(120); saveTrue(name, a); book.writing = false }
    private fun open(m: WeatherModel, window: String = PHONE): ComponentActivity { ui.mainClock.autoAdvance = false; return app(m, window, open = false, painter = book).also { pass(50) } }
    private fun tap(text: String) { ui.onNode(hasText(text, substring = true) and hasClickAction()).performTouchInput { click() }; pass(40) }
    /** What stands still is painted once, so the pictures have to be written down from the start. */
    private fun arrive() { book.writing = true; pass(1000); repeat(4) { pass(60) }; book.writing = false; pass(900) }
    /** Scrolls with a finger until this can be touched above the button at the bottom. */
    private fun bring(text: String) {
        repeat(30) { val h = ui.onNodeWithText("Got it").fetchSemanticsNode().positionInRoot.y; val b = ui.onNode(hasText(text, substring = true) and hasClickAction()).fetchSemanticsNode().let { it.positionInRoot.y + it.size.height }
            if (b <= h) return; ui.onRoot().performTouchInput { swipe(androidx.compose.ui.geometry.Offset(width * .5f, height * .6f), androidx.compose.ui.geometry.Offset(width * .5f, height * .35f), 400) }; pass(900) }
        fail("$text cannot be reached")
    }
    /** Scrolls until the words under the page that is pulled down can be read. */
    private fun bringPull() {
        repeat(30) { val h = ui.onNodeWithText("Got it").fetchSemanticsNode().positionInRoot.y; val b = ui.onNodeWithText("Pull down on the main page", substring = true).fetchSemanticsNode().let { it.positionInRoot.y + it.size.height }
            if (b <= h) return; ui.onRoot().performTouchInput { swipe(androidx.compose.ui.geometry.Offset(width * .5f, height * .6f), androidx.compose.ui.geometry.Offset(width * .5f, height * .35f), 400) }; pass(300) }
        fail("the words cannot be read")
    }
    private fun there(on: Boolean) = ui.onAllNodesWithText("What's new in", substring = true).assertCountEquals(if (on) 1 else 0)
    /** The parts of the page, by their titles. */
    private fun parts() = listOf("Change scene", "Fresher weather", "Temperature on your wallpaper", "Live wallpaper", "Rain and snow alerts", "More variety for towns", "Fixes and improvements").filter { ui.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }
    private fun coast(seen: Int) = model(1, seen = seen).also { it.open(Place(77, "Margao", "Goa", "India", 15.27, 73.96, 87_650, Facts(10, 140, 5, 2900, 26, 29))) }
    private val repaired = News.ALL + News(3, listOf("The live wallpaper always shows your latest choice.", "Widgets update faster when you resize them.")) + News(4, listOf("Small improvements under the hood."))

    @Test fun fromTheVersionBefore() {
        val m = coast(1); assertTrue(m.news); val a = open(m); there(false); arrive(); there(true); snap("news", a); pass(2000)
        assertEquals(listOf("Change scene", "Fresher weather", "Temperature on your wallpaper", "More variety for towns"), parts()); ui.onAllNodesWithText("Try it").assertCountEquals(0); ui.onAllNodes(hasClickLabel("Choose a city")).assertCountEquals(0)
        assertTrue("not before it is closed", m.news); tap("Got it"); pass(100); assertEquals("nothing changes while it leaves", 0, ui.onAllNodesWithText("Rain and snow alerts").fetchSemanticsNodes().size); pass(1200); there(false); assertFalse(m.news); assertEquals(Settings.NEWS, m.settings.seen); ui.onNode(hasClickLabel("Choose a city")).assertExists(); pass(4000); there(false)
    }
    @Test fun fromTheFirstVersion() {
        val m = coast(0); val a = open(m); arrive(); there(true); assertEquals(listOf("Change scene", "Fresher weather", "Live wallpaper", "Rain and snow alerts", "More variety for towns"), parts()); ui.onNodeWithText("80% in Margao, until about 9 pm").assertExists(); ui.onNodeWithText("Skymere, an example").assertExists()
        ui.onAllNodesWithText("Wallpaper settings").assertCountEquals(0)
        bring("Set wallpaper"); snap("news-first-wallpaper", a); tap("Set wallpaper"); assertEquals(WallpaperSetup::class.java.name, shadowOf(a).nextStartedActivity.component!!.className)
        shadowOf(a.application).grantPermissions(POST_NOTIFICATIONS); bring("Precipitation alerts"); snap("news-first-alert", a); tap("Precipitation alerts"); assertTrue(m.settings.rain)
        bring("Ask for your city"); snap("news-first-end", a); tap("Got it"); pass(1200); assertTrue("the choice stays", m.settings.rain); assertEquals(Settings.NEWS, m.settings.seen)
    }
    @Test fun someoneNewDoesNotSeeIt() { val m = model(0, new = true); open(m); assertFalse(m.news); pass(3000); tap("Skip, make a good guess"); pass(6000); there(false); assertEquals(Settings.NEWS, m.settings.seen) }
    @Test fun nobodyIsInterrupted() {
        val m = model(2, seen = 1); val a = open(m); ui.onNode(hasClickLabel("Choose a city")).performTouchInput { click() }; pass(5000); there(false); a.onBackPressedDispatcher.onBackPressed(); pass(3500); there(true)
    }
    /** From the settings everybody gets the newest, also those who came with the first version. */
    @Test fun backClosesItAndTheSettingsHaveItAgain() {
        val m = model(1, seen = 0); val a = open(m); arrive(); there(true); a.onBackPressedDispatcher.onBackPressed(); pass(1200); there(false); assertFalse(m.news); assertFalse(a.isFinishing)
        fromTheSettings(); there(true); ui.onAllNodesWithText("Settings").assertCountEquals(0); assertEquals(listOf("Change scene", "Fresher weather", "Temperature on your wallpaper", "More variety for towns"), parts())
        a.onBackPressedDispatcher.onBackPressed(); pass(1200); there(false); ui.onNode(hasClickLabel("Choose a city")).assertExists()
    }
    private fun fromTheSettings() { ui.mainClock.autoAdvance = true; ui.onNode(hasClickLabel("Open the settings")).performTouchInput { click() }; settle(); ui.onNodeWithText("What's new", substring = true).performScrollTo(); settle(); ui.mainClock.autoAdvance = false; tap("What's new"); pass(1500) }

    /** The small phone goes through the scenes of the open city by itself. Nothing is chosen by that, and nothing in it can be pressed. */
    @Test fun theScenesPlay() {
        val m = coast(1); val a = open(m); arrive(); val phone = ui.onNodeWithContentDescription("A small phone where one scene after the other is chosen"); phone.assertIsDisplayed(); ui.onAllNodesWithContentDescription("Scene 1 of 4").assertCountEquals(0)
        val shots = (1..12).map { repeat(8) { pass(40) }; book.writing = true; repeat(3) { pass(40) }; book.writing = false; saveTrue("news-scene-$it", a); java.io.File("build/screens/news-scene-$it.png").readBytes().contentHashCode() }; assertTrue("$shots", shots.toSet().size >= 6)
        for (y in listOf(.5f, .85f, .95f)) { phone.performTouchInput { click(androidx.compose.ui.geometry.Offset(width * .4f, height * y)) }; pass(300) }; there(true); assertEquals(0, m.current!!.scene)
    }
    /** Once it can be seen it is unlocked, shows the temperature, and is locked again. */
    @Test fun theWallpaperPlays() {
        val a = open(coast(1)); arrive(); bring("Wallpaper settings"); for (i in 1..14) { repeat(8) { pass(40) }; book.writing = true; repeat(3) { pass(40) }; book.writing = false; saveTrue("news-front-$i", a) }
        tap("Wallpaper settings"); assertEquals(WallpaperSetup::class.java.name, shadowOf(a).nextStartedActivity.component!!.className); assertNull("nothing is changed here", Store(java.io.File(a.filesDir, "weather")).wallpaper())
    }
    /** It starts once it has been scrolled to, and plays again and again. */
    @Test fun thePullPlays() {
        val a = open(coast(1)); arrive(); bringPull(); ui.onNodeWithContentDescription("The main page pulled down to check the weather").assertIsDisplayed()
        for (i in 1..14) { repeat(4) { pass(40) }; book.writing = true; repeat(3) { pass(40) }; book.writing = false; saveTrue("news-pull-${i + 10}", a); repeat(3) { pass(40) } }
    }
    @Test fun yourCityCanBeAskedFor() {
        val a = open(coast(1)); arrive(); bring("Ask for your city"); snap("news-end", a); ui.onNodeWithText("Ask for your city").performTouchInput { click() }; pass(50)
        assertEquals("https://github.com/${BuildConfig.REPO}/issues/new?template=city_request.yml", shadowOf(a).nextStartedActivity.dataString); assertTrue(java.io.File("../.github/ISSUE_TEMPLATE/city_request.yml").exists())
    }
    @Test fun withoutACity() { val m = model(0, seen = 1); val a = open(m); if (m.current == null) { arrive(); there(true); assertTrue("Change scene" in parts()); snap("news-nocity", a) } else fail("a city was found") }

    /** A version that only puts things right has a few lines over the scene, which goes on behind them. */
    @Test fun onlyFixes() {
        val m = model(1, versions = repaired, seen = 2); val a = open(m); arrive(); there(true); assertEquals(emptyList<String>(), parts()); snap("news-fixes", a); for (t in repaired.flatMap { it.fixes }) ui.onNodeWithText(t).assertExists()
        ui.onAllNodes(hasClickLabel("Choose a city")).assertCountEquals(0); tap("Got it"); pass(1200); there(false); assertEquals(4, m.settings.seen); assertFalse(m.news); ui.onNode(hasClickLabel("Choose a city")).assertExists(); ui.onNodeWithContentDescription("Hour of day").assertExists()
        // The settings show the newest again, which can be left with a tap beside it or the way back.
        fromTheSettings(); there(true); ui.onNodeWithText("Small improvements under the hood.").assertExists(); ui.onAllNodesWithText("The live wallpaper", substring = true).assertCountEquals(0); ui.onRoot().performTouchInput { click(percentOffset(.5f, .3f)) }; pass(1200); there(false)
        fromTheSettings(); there(true); a.onBackPressedDispatcher.onBackPressed(); pass(1200); there(false); assertFalse(a.isFinishing)
    }
    /** Somebody who skipped a version with a page gets that page, and the fixes at its end. */
    @Test fun fixesAtTheEndOfAPage() { val a = open(model(1, versions = repaired, seen = 1)); arrive(); assertEquals(listOf("Change scene", "Fresher weather", "Temperature on your wallpaper", "More variety for towns", "Fixes and improvements"), parts()); bring("Ask for your city"); repeat(3) { ui.onRoot().performTouchInput { swipeUp() }; pass(900) }; snap("news-fixes-end", a) }
    @Test fun whatEverybodyGets() {
        fun numbers(seen: Int, all: List<News> = News.ALL) = News.since(seen, all).map { it.number }
        assertEquals(listOf(1, 2), numbers(0)); assertEquals(listOf(2), numbers(1)); assertEquals("again", listOf(2), numbers(2)); assertEquals(listOf(3, 4), numbers(2, repaired)); assertEquals(listOf(4), numbers(4, repaired)); assertEquals(News.ALL.indices.map { it + 1 }, News.ALL.map { it.number })
    }

    @Test fun onOtherScreens() {
        for ((n, w) in listOf("side" to SIDE, "tablet" to "w1280dp-h800dp-land-xhdpi", "small" to "w320dp-h568dp-port-xhdpi")) { val a = open(coast(1), w); arrive(); there(true); snap("news-$n", a); bringPull(); snap("news-$n-pull", a); bring("Wallpaper settings"); snap("news-$n-wallpaper", a); bring("Ask for your city"); snap("news-$n-end", a); close(); shown = null }
    }
    @Test fun inLargeLetters() { RuntimeEnvironment.setFontScale(2f); val a = open(coast(0)); arrive(); there(true); snap("news-bigtext", a); bringPull(); snap("news-bigtext-pull", a); bring("Set wallpaper"); snap("news-bigtext-wallpaper", a); bring("Precipitation alerts"); snap("news-bigtext-alert", a) }
    @Test fun fixesOnOtherScreens() {
        for ((n, w, scale) in listOf(Triple("side", SIDE, 1f), Triple("tablet", "w1280dp-h800dp-land-xhdpi", 1f), Triple("small", "w320dp-h568dp-port-xhdpi", 1f), Triple("large", PHONE, 2f))) { RuntimeEnvironment.setFontScale(scale); val a = open(model(1, versions = repaired, seen = 2), w); arrive(); there(true); ui.onNodeWithText("Got it").assertIsDisplayed(); snap("news-fixes-$n", a); close(); shown = null }
    }
    @Test fun inBlackAndWhite() {
        val m = coast(1); m.choose(m.settings.copy(grey = true)); val a = open(m); arrive(); there(true)
        fun grey(n: String) { snap(n, a); val b = BitmapFactory.decodeFile("build/screens/$n.png"); val p = IntArray(b.width * b.height); b.getPixels(p, 0, b.width, 0, 0, b.width, b.height); assertEquals(n, 0, p.count { c -> val r = c shr 16 and 255; val g = c shr 8 and 255; val x = c and 255; maxOf(r, g, x) - minOf(r, g, x) > 3 }) }
        grey("news-grey"); bringPull(); grey("news-grey-pull"); bring("Wallpaper settings"); grey("news-grey-wallpaper"); bring("Ask for your city"); grey("news-grey-end")
    }
    /** Nothing plays: a scene to choose from, the main page pulled down, and the home screen with its temperature. */
    @Test fun withoutMotion() {
        android.provider.Settings.Global.putFloat(RuntimeEnvironment.getApplication().contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f); fun bytes(n: String) = java.io.File("build/screens/$n.png").readBytes()
        val a = open(coast(1)); arrive(); there(true); for (n in listOf("", "-pull", "-wallpaper")) { if (n == "-pull") bringPull() else if (n != "") bring("Wallpaper settings"); snap("news-still$n-1", a); pass(5000); snap("news-still$n-2", a); assertTrue(n, bytes("news-still$n-1").contentEquals(bytes("news-still$n-2"))) }
    }
}
