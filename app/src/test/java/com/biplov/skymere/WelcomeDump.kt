package com.biplov.skymere

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import com.biplov.skymere.ui.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What someone new sees first. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WelcomeDump : ScreenTest() {
    /** Every small phone in its first pose, side by side. */
    @Test fun smallPhonesAtRest() {
        RuntimeEnvironment.setQualifiers("w1120dp-h560dp-land-420dpi"); val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); shown = c; val book = BookPainter(true); val scope = CoroutineScope(Dispatchers.Main)
        val minis = listOf(DayMini(), WeekMini { Lift(scope, it, true) }, CityMini(), WallpaperMini(), GreyMini()).onEach { it.rest() }
        c.get().setContent { CompositionLocalProvider(LocalInspectionMode provides true) { Row(Modifier.fillMaxSize().background(Color(0xFF404040)).padding(16.dp), Arrangement.spacedBy(16.dp)) { for ((i, m) in minis.withIndex()) CompositionLocalProvider(LocalGrey provides (i == 4)) { MiniPhone(m, 540, 1200) } } } }
        ui.waitForIdle(); for (m in minis) kotlinx.coroutines.runBlocking { m.paint(book, .0) }; ui.waitForIdle(); save("minis", c.get())
    }

    private val book = BookPainter()
    private fun pass(ms: Long) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); ui.mainClock.advanceTimeBy(ms); shadowOf(Looper.getMainLooper()).idle() }
    private fun snap(name: String, a: ComponentActivity) { book.writing = true; pass(120); saveTrue(name, a); book.writing = false }
    private fun new(m: WeatherModel, window: String = PHONE): ComponentActivity { ui.mainClock.autoAdvance = false; return app(m, window, open = false, painter = book).also { book.writing = true; pass(50); book.writing = false } }
    private fun tap(text: String) { ui.onNode(hasText(text, substring = true) and hasClickAction()).performTouchInput { click() }; pass(20) }

    @Test fun theLakeThenThePage() {
        val m = model(0, new = true); val a = new(m); pass(600); snap("welcome-lake", a); pass(2300); snap("welcome-day", a)
        ui.onNodeWithContentDescription("Drag across the day", substring = true).assertExists()
        for (t in listOf("Skymere", "Use my location", "Search for a city", "Skip, make a good guess")) ui.onNodeWithText(t).assertExists()
        pass(2300); snap("welcome-day2", a)
        for (name in listOf("welcome-week", "welcome-city", "welcome-wallpaper", "welcome-grey")) { ui.onRoot().performTouchInput { swipe(androidx.compose.ui.geometry.Offset(width * .7f, height * .4f), androidx.compose.ui.geometry.Offset(width * .3f, height * .4f), 200) }; pass(1500); snap(name, a); if (name != "welcome-city") { pass(if (name == "welcome-week") 1300 else if (name == "welcome-wallpaper") 3300 else 2700); snap(name + "2", a) } }
        assertTrue(m.greeting)
    }
    /** The arrows go round in both directions, and so does a screen reader. */
    @Test fun theArrowsTurnThePages() {
        new(model(0, new = true)); pass(3000)
        fun lit(t: String) { ui.onNodeWithContentDescription(t, substring = true).assertExists() }
        fun go(n: String) { ui.onNodeWithContentDescription(n).performTouchInput { click() }; pass(700) }
        lit("Drag across the day"); for (t in listOf("Swipe up for the week", "Tap the name for cities", "Keep it on your home screen", "Go black and white", "Drag across the day")) { go("Next"); lit(t) }
        for (t in listOf("Go black and white", "Keep it on your home screen", "Tap the name for cities")) { go("Previous"); lit(t) }
        for (n in listOf("Next", "Previous")) { val b = ui.onNodeWithContentDescription(n).fetchSemanticsNode().size; val d = RuntimeEnvironment.getApplication().resources.displayMetrics.density; assertTrue("$n $b", b.width >= 47 * d && b.height >= 47 * d) }
    }
    @Test fun aGuessWhenSkipped() { val m = model(0, new = true); val a = new(m); pass(3000); tap("Skip, make a good guess"); assertFalse(m.greeting); pass(250); snap("welcome-leaving", a); pass(1500); snap("welcome-gone", a); assertEquals("Leh", m.current?.name); ui.onAllNodesWithText("Use my location").assertCountEquals(0) }
    @Test fun searchOpensTheMenuReadyToType() {
        val m = model(0, new = true); val a = new(m); pass(3000); tap("Search for a city"); pass(2500); snap("welcome-search", a); ui.onNodeWithContentDescription("Search for a city").assertIsFocused(); assertNull(m.current)
        a.onBackPressedDispatcher.onBackPressed(); pass(1500); assertEquals("nobody is left without a city", "Leh", m.current?.name)
    }
    @Test fun theLocationIsUsedWhenAllowed() { val m = model(0, new = true); val a = new(m); shadowOf(a.application).grantPermissions(android.Manifest.permission.ACCESS_COARSE_LOCATION); pass(3000); tap("Use my location"); pass(1500); assertEquals("Leh", m.current?.name) }
    @Test fun canBeSeenAgainFromTheSettings() {
        val m = model(2); val a = new(m); pass(1500); ui.mainClock.autoAdvance = true; ui.onNode(hasClickLabel("Open the settings")).performTouchInput { click() }; settle(); ui.onNodeWithText("How it works", substring = true).performScrollTo(); settle(); ui.mainClock.autoAdvance = false; tap("How it works"); pass(3000); snap("welcome-again", a)
        ui.onAllNodesWithText("Use my location").assertCountEquals(0); a.onBackPressedDispatcher.onBackPressed(); pass(1500); ui.onAllNodesWithText("Got it").assertCountEquals(0); ui.onNode(hasClickLabel("Choose a city")).assertExists(); assertEquals("Mumbai", m.current?.name)
    }
    @Test fun onOtherScreens() {
        for ((n, w) in listOf("side" to SIDE, "tablet" to "w1280dp-h800dp-land-xhdpi", "tall" to "w800dp-h1280dp-port-xhdpi", "small" to "w320dp-h568dp-port-xhdpi")) { val a = new(model(0, new = true), w); pass(3200); snap("welcome-$n", a); close(); shown = null }
        RuntimeEnvironment.setFontScale(2f); val a = new(model(0, new = true)); pass(3200); snap("welcome-bigtext", a)
    }
    /** With animations turned off nothing moves by itself, and everything is still there. */
    @Test fun withoutMotion() {
        android.provider.Settings.Global.putFloat(RuntimeEnvironment.getApplication().contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        val a = new(model(0, new = true)); pass(3200); save("still1", a); pass(6000); save("still2", a); ui.onNodeWithContentDescription("Drag across the day", substring = true).assertExists()
        assertTrue(java.io.File("build/screens/still1.png").readBytes().contentEquals(java.io.File("build/screens/still2.png").readBytes()))
    }
}
