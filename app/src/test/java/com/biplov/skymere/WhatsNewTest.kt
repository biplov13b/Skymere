package com.biplov.skymere

import android.Manifest.permission.POST_NOTIFICATIONS
import android.graphics.BitmapFactory
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import com.biplov.skymere.data.Settings
import com.biplov.skymere.wallpaper.WallpaperSetup
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What a new version tells people who had an older one. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WhatsNewTest : ScreenTest() {
    private val book = BookPainter()
    private fun pass(ms: Long) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); ui.mainClock.advanceTimeBy(ms); shadowOf(Looper.getMainLooper()).idle() }
    private fun snap(name: String, a: ComponentActivity) { book.writing = true; pass(120); saveTrue(name, a); book.writing = false }
    private fun open(m: WeatherModel, window: String = PHONE): ComponentActivity { ui.mainClock.autoAdvance = false; return app(m, window, open = false, painter = book).also { pass(50) } }
    private fun tap(text: String) { ui.onNode(hasText(text, substring = true) and hasClickAction()).performTouchInput { click() }; pass(40) }
    /** Its views are painted once, so the pictures have to be written down from the start. */
    private fun arrive() { book.writing = true; pass(1000); pass(60); book.writing = false; pass(900) }
    /** Scrolls with a finger until this can be touched above the button at the bottom. */
    private fun bring(text: String) {
        repeat(25) { val h = ui.onNodeWithText("Got it").fetchSemanticsNode().positionInRoot.y; val b = ui.onNode(hasText(text, substring = true) and hasClickAction()).fetchSemanticsNode().let { it.positionInRoot.y + it.size.height }
            if (b <= h) return; ui.onRoot().performTouchInput { swipe(androidx.compose.ui.geometry.Offset(width * .5f, height * .6f), androidx.compose.ui.geometry.Offset(width * .5f, height * .35f), 400) }; pass(900) }
        fail("$text cannot be reached")
    }
    private fun there(on: Boolean) = ui.onAllNodesWithText("What's new in", substring = true).assertCountEquals(if (on) 1 else 0)

    @Test fun comesOnceAfterAnUpdate() {
        val m = model(2, old = true); assertTrue(m.news); val a = open(m); there(false); arrive(); there(true); snap("news", a); pass(4600); snap("news-later", a)
        for (t in listOf("Live wallpaper", "Rain and snow alerts", "Artwork closer to home")) ui.onNodeWithText(t).assertExists(); ui.onNodeWithText("80% in Mumbai, until about 9 pm").assertExists(); ui.onNodeWithText("Skymere, an example").assertExists(); ui.onAllNodes(hasClickLabel("Choose a city")).assertCountEquals(0)
        assertTrue("not before it is closed", m.news); tap("Got it"); pass(1200); there(false); assertFalse(m.news); assertEquals(Settings.NEWS, m.settings.seen); ui.onNode(hasClickLabel("Choose a city")).assertExists(); pass(4000); there(false)
    }
    @Test fun backClosesItAndTheSettingsHaveItAgain() {
        val m = model(1, old = true); val a = open(m); arrive(); there(true); a.onBackPressedDispatcher.onBackPressed(); pass(1200); there(false); assertFalse(m.news); assertFalse(a.isFinishing)
        ui.mainClock.autoAdvance = true; ui.onNode(hasClickLabel("Open the settings")).performTouchInput { click() }; settle(); ui.onNodeWithText("What's new", substring = true).performScrollTo(); settle(); ui.mainClock.autoAdvance = false; tap("What's new"); pass(1500); there(true); ui.onAllNodesWithText("Settings").assertCountEquals(0)
        a.onBackPressedDispatcher.onBackPressed(); pass(1200); there(false); ui.onNode(hasClickLabel("Choose a city")).assertExists()
    }
    @Test fun someoneNewDoesNotSeeIt() { val m = model(0, new = true); open(m); assertFalse(m.news); pass(3000); tap("Skip, make a good guess"); pass(6000); there(false); assertEquals(Settings.NEWS, m.settings.seen) }
    @Test fun nobodyIsInterrupted() {
        val m = model(2, old = true); val a = open(m); ui.onNode(hasClickLabel("Choose a city")).performTouchInput { click() }; pass(5000); there(false); a.onBackPressedDispatcher.onBackPressed(); pass(3500); there(true)
    }
    @Test fun everythingOnItLeadsSomewhere() {
        val m = model(1, old = true); val a = open(m); arrive(); fun next() = shadowOf(a).nextStartedActivity
        bring("Set wallpaper"); tap("Set wallpaper"); assertEquals(WallpaperSetup::class.java.name, next().component!!.className)
        shadowOf(a.application).grantPermissions(POST_NOTIFICATIONS); bring("Precipitation alerts"); snap("news-alert", a); tap("Precipitation alerts"); assertTrue(m.settings.rain)
        bring("Ask for your city"); snap("news-end", a); ui.onNodeWithText("Ask for your city").performTouchInput { click() }; pass(50)
        assertEquals("https://github.com/${BuildConfig.REPO}/issues/new?template=city_request.yml", next().dataString); assertTrue(java.io.File("../.github/ISSUE_TEMPLATE/city_request.yml").exists())
        tap("Got it"); pass(1200); assertTrue("the choice stays", m.settings.rain); assertEquals(Settings.NEWS, m.settings.seen)
    }
    @Test fun onOtherScreens() {
        for ((n, w) in listOf("side" to SIDE, "tablet" to "w1280dp-h800dp-land-xhdpi", "small" to "w320dp-h568dp-port-xhdpi")) { val a = open(model(1, old = true), w); arrive(); there(true); snap("news-$n", a); bring("Ask for your city"); snap("news-$n-end", a); close(); shown = null }
        RuntimeEnvironment.setFontScale(2f); val a = open(model(1, old = true)); arrive(); there(true); snap("news-bigtext", a); bring("Precipitation alerts"); snap("news-bigtext-alert", a)
    }
    @Test fun inBlackAndWhite() {
        val m = model(1, old = true); m.choose(m.settings.copy(grey = true)); val a = open(m); arrive(); there(true)
        fun grey(n: String) { snap(n, a); val b = BitmapFactory.decodeFile("build/screens/$n.png"); val p = IntArray(b.width * b.height); b.getPixels(p, 0, b.width, 0, 0, b.width, b.height); assertEquals(n, 0, p.count { c -> val r = c shr 16 and 255; val g = c shr 8 and 255; val x = c and 255; maxOf(r, g, x) - minOf(r, g, x) > 3 }) }
        grey("news-grey"); pass(8000); grey("news-grey-later"); bring("Ask for your city"); grey("news-grey-end")
    }
    @Test fun withoutMotion() {
        android.provider.Settings.Global.putFloat(RuntimeEnvironment.getApplication().contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        val a = open(model(1, old = true)); arrive(); there(true); save("news-still1", a); pass(5000); save("news-still2", a); assertTrue(java.io.File("build/screens/news-still1.png").readBytes().contentEquals(java.io.File("build/screens/news-still2.png").readBytes()))
    }
}
