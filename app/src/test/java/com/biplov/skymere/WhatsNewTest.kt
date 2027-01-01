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
import com.biplov.skymere.data.Wall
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
    private val book = BookPainter(); private var used = false
    @Before fun noWallpaper() { Wallpapers.inUse = { used } }
    private fun pass(ms: Long) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); ui.mainClock.advanceTimeBy(ms); shadowOf(Looper.getMainLooper()).idle() }
    private fun snap(name: String, a: ComponentActivity) { book.writing = true; pass(120); saveTrue(name, a); book.writing = false }
    private fun open(m: WeatherModel, window: String = PHONE): ComponentActivity { ui.mainClock.autoAdvance = false; return app(m, window, open = false, painter = book).also { pass(50) } }
    private fun tap(text: String) { ui.onNode(hasText(text, substring = true) and hasClickAction()).performTouchInput { click() }; pass(40) }
    private fun picture(n: Int) = ui.onNodeWithContentDescription("Scene $n of 4")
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
    private fun parts() = listOf("Four scenes for", "Fresher weather", "Temperature on your wallpaper", "Live wallpaper", "Rain and snow alerts", "More variety for towns", "Fixes and improvements").filter { ui.onAllNodesWithText(it, substring = true).fetchSemanticsNodes().isNotEmpty() }
    /** Right under the big picture there is only the card, in the same color as further down. */
    private fun staysInItsFrame(name: String) {
        val r = ui.onNodeWithContentDescription("The chosen scene").fetchSemanticsNode().boundsInRoot; val next = picture(1).fetchSemanticsNode().positionInRoot.y; val b = BitmapFactory.decodeFile("build/screens/$name.png"); val x = r.left.toInt() + 4
        assertNotEquals(b.getPixel(x, next.toInt()), b.getPixel(x, r.bottom.toInt() - 4)); assertEquals(setOf(b.getPixel(x, next.toInt())), (0 until 40 * 12).map { b.getPixel(x + it % 40, r.bottom.toInt() + 4 + it / 40) }.toSet())
    }
    private fun coast(seen: Int) = model(1, seen = seen).also { it.open(Place(77, "Margao", "Goa", "India", 15.27, 73.96, 87_650, Facts(10, 140, 5, 2900, 26, 29))) }
    private val repaired = News.ALL + News(3, listOf("The live wallpaper always shows your latest choice.", "Widgets update faster when you resize them.")) + News(4, listOf("Small improvements under the hood."))

    @Test fun fromTheVersionBefore() {
        val m = coast(1); assertTrue(m.news); val a = open(m); there(false); arrive(); there(true); snap("news", a); staysInItsFrame("news"); pass(2000)
        assertEquals(listOf("Four scenes for", "Fresher weather", "Temperature on your wallpaper", "More variety for towns"), parts()); ui.onNodeWithText("Four scenes for Margao").assertExists(); ui.onAllNodes(hasClickLabel("Choose a city")).assertCountEquals(0)
        assertTrue("not before it is closed", m.news); tap("Got it"); pass(100); assertEquals("nothing changes while it leaves", 0, ui.onAllNodesWithText("Rain and snow alerts").fetchSemanticsNodes().size); pass(1200); there(false); assertFalse(m.news); assertEquals(Settings.NEWS, m.settings.seen); ui.onNode(hasClickLabel("Choose a city")).assertExists(); pass(4000); there(false)
    }
    @Test fun fromTheFirstVersion() {
        val m = coast(0); val a = open(m); arrive(); there(true); assertEquals(listOf("Four scenes for", "Fresher weather", "Live wallpaper", "Rain and snow alerts", "More variety for towns"), parts()); ui.onNodeWithText("80% in Margao, until about 9 pm").assertExists(); ui.onNodeWithText("Skymere, an example").assertExists()
        ui.onAllNodesWithText("On the home screen only").assertCountEquals(0)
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
        fromTheSettings(); there(true); ui.onAllNodesWithText("Settings").assertCountEquals(0); assertEquals(listOf("Four scenes for", "Fresher weather", "Temperature on your wallpaper", "More variety for towns"), parts())
        a.onBackPressedDispatcher.onBackPressed(); pass(1200); there(false); ui.onNode(hasClickLabel("Choose a city")).assertExists()
    }
    private fun fromTheSettings() { ui.mainClock.autoAdvance = true; ui.onNode(hasClickLabel("Open the settings")).performTouchInput { click() }; settle(); ui.onNodeWithText("What's new", substring = true).performScrollTo(); settle(); ui.mainClock.autoAdvance = false; tap("What's new"); pass(1500) }

    @Test fun aSceneChosenHereIsChosenEverywhere() {
        val m = coast(1); val a = open(m); arrive(); picture(1).assertIsSelected(); ui.onNodeWithText("1 of 4", useUnmergedTree = true).assertDoesNotExist()
        picture(3).performTouchInput { click() }; pass(300); assertEquals(2, m.current!!.scene); picture(3).assertIsSelected(); picture(1).assertIsNotSelected(); snap("news-third", a)
        tap("Got it"); pass(1200); assertEquals(2, m.current!!.scene); assertEquals("only this city", listOf(0), m.places.filter { it.id != 77L }.map { it.scene })
    }
    /** It starts once it has been scrolled to, and plays again and again. */
    @Test fun thePullPlays() {
        val a = open(coast(1)); arrive(); val card = ui.onNodeWithContentDescription("The main page pulled down to check the weather"); ui.onRoot().performTouchInput { swipe(androidx.compose.ui.geometry.Offset(width * .5f, height * .75f), androidx.compose.ui.geometry.Offset(width * .5f, height * .4f), 500) }; pass(700); card.assertIsDisplayed()
        for (i in 1..14) { repeat(4) { pass(40) }; book.writing = true; repeat(3) { pass(40) }; book.writing = false; saveTrue("news-pull-${i + 10}", a); repeat(3) { pass(40) } }
    }
    @Test fun withoutMotionThePageStaysPulled() { val a = open(coast(1).also { android.provider.Settings.Global.putFloat(RuntimeEnvironment.getApplication().contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f) }); arrive(); ui.onRoot().performTouchInput { swipe(androidx.compose.ui.geometry.Offset(width * .5f, height * .75f), androidx.compose.ui.geometry.Offset(width * .5f, height * .4f), 500) }; pass(900); snap("news-pull-still", a) }
    /** The switch works whether or not the wallpaper is there yet, and says how to get it when it is not. */
    @Test fun theTemperatureIsSwitchedOnHere() {
        val a = open(coast(1)); val store = Store(java.io.File(a.filesDir, "weather")); arrive(); assertNull(store.wallpaper()); bring("On the home screen only"); snap("news-wallpaper", a); bring("Set wallpaper"); val lock = "The lock screen without the temperature"; ui.onNodeWithContentDescription(lock).assertExists()
        book.writing = true; tap("On the home screen only"); repeat(12) { pass(40) }; book.writing = false; assertEquals(Wall(null, grey = false, degrees = true), store.wallpaper()); ui.onNodeWithContentDescription("$lock, and the home screen with it").assertExists(); snap("news-wallpaper-on", a)
        tap("On the home screen only"); pass(500); assertEquals(false, store.wallpaper()!!.degrees); tap("Set wallpaper"); assertEquals(WallpaperSetup::class.java.name, shadowOf(a).nextStartedActivity.component!!.className)
        // What was chosen for the wallpaper before stays as it was.
        val own = Place(5, "Leh", "Ladakh", "India", 34.17, 77.58); store.save(Wall(own, grey = true)); tap("On the home screen only"); assertEquals(Wall(own, grey = true, degrees = true), store.wallpaper())
    }
    @Test fun withTheWallpaperInUseThereIsOnlyTheSwitch() {
        used = true; val a = open(coast(1)); Store(java.io.File(a.filesDir, "weather")).save(Wall(null, false, degrees = true)); shown!!.pause().resume(); arrive(); ui.onAllNodesWithText("Set wallpaper").assertCountEquals(0); bring("On the home screen only"); ui.onNode(hasText("On the home screen only", substring = true) and hasClickAction()).assertIsOn(); snap("news-wallpaper-used", a)
    }
    @Test fun yourCityCanBeAskedFor() {
        val a = open(coast(1)); arrive(); bring("Ask for your city"); snap("news-end", a); ui.onNodeWithText("Ask for your city").performTouchInput { click() }; pass(50)
        assertEquals("https://github.com/${BuildConfig.REPO}/issues/new?template=city_request.yml", shadowOf(a).nextStartedActivity.dataString); assertTrue(java.io.File("../.github/ISSUE_TEMPLATE/city_request.yml").exists())
    }
    @Test fun withoutACity() { val m = model(0, seen = 1); val a = open(m); if (m.current == null) { arrive(); there(true); ui.onNodeWithText("Four scenes for every city").assertExists(); ui.onAllNodesWithContentDescription("Scene 1 of 4").assertCountEquals(0); snap("news-nocity", a) } else fail("a city was found") }

    /** A version that only puts things right has a few lines over the scene, which goes on behind them. */
    @Test fun onlyFixes() {
        val m = model(1, versions = repaired, seen = 2); val a = open(m); arrive(); there(true); assertEquals(emptyList<String>(), parts()); snap("news-fixes", a); for (t in repaired.flatMap { it.fixes }) ui.onNodeWithText(t).assertExists()
        ui.onAllNodes(hasClickLabel("Choose a city")).assertCountEquals(0); tap("Got it"); pass(1200); there(false); assertEquals(4, m.settings.seen); assertFalse(m.news); ui.onNode(hasClickLabel("Choose a city")).assertExists(); ui.onNodeWithContentDescription("Hour of day").assertExists()
        // The settings show the newest again, which can be left with a tap beside it or the way back.
        fromTheSettings(); there(true); ui.onNodeWithText("Small improvements under the hood.").assertExists(); ui.onAllNodesWithText("The live wallpaper", substring = true).assertCountEquals(0); ui.onRoot().performTouchInput { click(percentOffset(.5f, .3f)) }; pass(1200); there(false)
        fromTheSettings(); there(true); a.onBackPressedDispatcher.onBackPressed(); pass(1200); there(false); assertFalse(a.isFinishing)
    }
    /** Somebody who skipped a version with a page gets that page, and the fixes at its end. */
    @Test fun fixesAtTheEndOfAPage() { val a = open(model(1, versions = repaired, seen = 1)); arrive(); assertEquals(listOf("Four scenes for", "Fresher weather", "Temperature on your wallpaper", "More variety for towns", "Fixes and improvements"), parts()); bring("Ask for your city"); repeat(3) { ui.onRoot().performTouchInput { swipeUp() }; pass(900) }; snap("news-fixes-end", a) }
    @Test fun whatEverybodyGets() {
        fun numbers(seen: Int, all: List<News> = News.ALL) = News.since(seen, all).map { it.number }
        assertEquals(listOf(1, 2), numbers(0)); assertEquals(listOf(2), numbers(1)); assertEquals("again", listOf(2), numbers(2)); assertEquals(listOf(3, 4), numbers(2, repaired)); assertEquals(listOf(4), numbers(4, repaired)); assertEquals(News.ALL.indices.map { it + 1 }, News.ALL.map { it.number })
    }

    @Test fun theBigPictureFillsItsFrame() {
        for (density in listOf(1f, 1.5f, 2f, 2.625f, 3f, 3.5f, 4f)) for (dp in 180..640 step 4) { val w = (dp * density).toInt(); val h = (200 * density).toInt(); val (l, zoom) = com.biplov.skymere.ui.frame(w, h); val at = "$dp dp at $density: $l"
            assertEquals(at, 1, l.cell); assertTrue(at, l.w * zoom >= w); assertTrue(at, l.horizon * zoom >= h * .7f); assertTrue(at, (l.h - l.horizon) * zoom >= h * .3f); assertTrue(at, density < 1.5f || h * .7f / zoom >= 90 * l.unit) }
    }
    @Test fun onOtherScreens() {
        for ((n, w) in listOf("side" to SIDE, "tablet" to "w1280dp-h800dp-land-xhdpi", "small" to "w320dp-h568dp-port-xhdpi")) { val a = open(coast(1), w); arrive(); there(true); snap("news-$n", a); bringPull(); snap("news-$n-pull", a); bring("Set wallpaper"); snap("news-$n-wallpaper", a); bring("Ask for your city"); snap("news-$n-end", a); close(); shown = null }
    }
    @Test fun inLargeLetters() { RuntimeEnvironment.setFontScale(2f); val a = open(coast(0)); arrive(); there(true); snap("news-bigtext", a); bringPull(); snap("news-bigtext-pull", a); bring("Set wallpaper"); snap("news-bigtext-wallpaper", a); bring("Precipitation alerts"); snap("news-bigtext-alert", a) }
    @Test fun fixesOnOtherScreens() {
        for ((n, w, scale) in listOf(Triple("side", SIDE, 1f), Triple("tablet", "w1280dp-h800dp-land-xhdpi", 1f), Triple("small", "w320dp-h568dp-port-xhdpi", 1f), Triple("large", PHONE, 2f))) { RuntimeEnvironment.setFontScale(scale); val a = open(model(1, versions = repaired, seen = 2), w); arrive(); there(true); ui.onNodeWithText("Got it").assertIsDisplayed(); snap("news-fixes-$n", a); close(); shown = null }
    }
    @Test fun inBlackAndWhite() {
        val m = coast(1); m.choose(m.settings.copy(grey = true)); val a = open(m); arrive(); there(true)
        fun grey(n: String) { snap(n, a); val b = BitmapFactory.decodeFile("build/screens/$n.png"); val p = IntArray(b.width * b.height); b.getPixels(p, 0, b.width, 0, 0, b.width, b.height); assertEquals(n, 0, p.count { c -> val r = c shr 16 and 255; val g = c shr 8 and 255; val x = c and 255; maxOf(r, g, x) - minOf(r, g, x) > 3 }) }
        grey("news-grey"); picture(2).performTouchInput { click() }; pass(1000); grey("news-grey-later"); bringPull(); grey("news-grey-pull"); bring("Ask for your city"); grey("news-grey-end")
    }
    @Test fun withoutMotion() {
        android.provider.Settings.Global.putFloat(RuntimeEnvironment.getApplication().contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f); fun bytes(n: String) = java.io.File("build/screens/$n.png").readBytes()
        val a = open(coast(1)); arrive(); there(true); save("news-still1", a); pass(5000); save("news-still2", a); assertTrue(bytes("news-still1").contentEquals(bytes("news-still2")))
        book.writing = true; picture(4).performTouchInput { click() }; pass(500); save("news-still3", a); assertFalse("a choice is still shown", bytes("news-still2").contentEquals(bytes("news-still3")))
    }
}
