package com.biplov.skymere

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.biplov.skymere.data.*
import com.biplov.skymere.scene.*
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.unit.dp
import com.biplov.skymere.ui.App
import com.biplov.skymere.ui.SceneScreen
import com.biplov.skymere.ui.hourNow
import org.junit.Assert.*
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.nio.file.Files
import java.time.Duration

/** The week below the scene. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WeekDump : ScreenTest() {
    private fun day(n: String) = ui.onNode(hasContentDescription(n, substring = true) and hasClickLabel("Show this day"))
    private fun weekIsOpen(on: Boolean) = ui.onAllNodes(hasClickLabel("Show this day")).assertCountEquals(if (on) 7 else 0)
    private fun swipe(fromY: Float, toY: Float) { ui.onRoot().performTouchInput { swipe(androidx.compose.ui.geometry.Offset(centerX + 90, height * fromY), androidx.compose.ui.geometry.Offset(centerX + 90, height * toY), 300) }; settle() }
    private fun back(a: ComponentActivity) { a.onBackPressedDispatcher.onBackPressed(); settle() }
    /** The arrow, a pick, the details of that day, and the way back. */
    @Test fun theWeekOpensPicksADayAndLeadsBack() {
        val m = model(1); val a = app(m, open = false); settle(); settle(); weekIsOpen(false); save("main-clear", a, true)
        ui.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(centerX, bottom - with(ui.density) { 12.dp.toPx() })) }; settle(); weekIsOpen(true); ui.onNodeWithText("Today at noon").assertExists(); save("week-clear", a, true)
        day("Saturday").performTouchInput { click() }; settle(); weekIsOpen(true); ui.onNodeWithText("Sat at noon").assertExists(); ui.onNodeWithText("Sat, ", substring = true).assertExists(); save("week-sat-clear", a, true)
        ui.onNode(hasContentDescription("Moon", substring = true)).performScrollTo(); settle(); save("week-tiles-clear", a, true); ui.onNode(hasContentDescription("Air quality, 150", substring = true)).assertExists()
        day("Tuesday").performScrollTo().performTouchInput { click() }; settle(); ui.onNode(hasContentDescription("Air quality, No reading", substring = true)).assertExists()
        back(a); weekIsOpen(false); ui.onNodeWithText("Tue, ", substring = true).assertExists(); back(a); ui.onAllNodesWithText("Tue, ", substring = true).assertCountEquals(0); assertFalse(a.isFinishing)
    }
    @Test fun swipingBringsTheWeekAndTakesItAway() {
        val a = app(model(1), open = false); settle(); settle(); swipe(.6f, .3f); weekIsOpen(true); swipe(.2f, .5f); weekIsOpen(false) // on the picture, then on the strip
        swipe(.88f, .4f); weekIsOpen(true) // from the bars
        swipe(.8f, .5f); weekIsOpen(true); swipe(.5f, .9f); swipe(.45f, .95f); weekIsOpen(false) // the page scrolls first, then comes down
        swipe(.6f, .59f); weekIsOpen(false); ui.onRoot().performTouchInput { swipe(androidx.compose.ui.geometry.Offset(width * .2f, height * .5f), androidx.compose.ui.geometry.Offset(width * .8f, height * .47f), 300) }; settle(); weekIsOpen(false); assertFalse(a.isFinishing)
    }
    @Test fun anotherCityStartsOnToday() {
        val m = model(3); val a = app(m, open = false); settle(); settle(); swipe(.6f, .3f); day("Saturday").performTouchInput { click() }; settle()
        ui.onNode(hasClickLabel("Choose a city")).performTouchInput { click() }; settle(); save("week-menu", a); row("Delhi").performTouchInput { click() }; settle(); assertEquals("Delhi", m.current?.name); weekIsOpen(true); ui.onNodeWithText("Today at", substring = true).assertExists()
    }
    /** Another day must not pass for now: left alone on the main scene it gives way to today. */
    @Test fun anotherDayGivesWayToToday() {
        val a = app(model(1), open = false); settle(); settle(); swipe(.6f, .3f); day("Saturday").performTouchInput { click() }; settle(); ui.mainClock.advanceTimeBy(30_000); settle(); ui.onNodeWithText("Sat at noon").assertExists() // never while the week is open
        back(a); ui.mainClock.advanceTimeBy(5_000); settle(); ui.onNodeWithText("Sat, ", substring = true).assertExists(); repeat(12) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1000)); ui.mainClock.advanceTimeBy(1000); ui.waitForIdle() }; ui.onAllNodesWithText("Sat, ", substring = true).assertCountEquals(0)
    }
    @Test fun theWeekOnItsSideAndLarge() {
        for ((n, w) in listOf("side" to SIDE, "tablet" to "w1280dp-h800dp-land-xhdpi", "tall" to "w800dp-h1280dp-port-xhdpi")) { val a = app(model(1), w, open = false); settle(); settle(); save("main-$n-clear", a, true); swipe(.6f, .2f); weekIsOpen(true); save("week-$n-clear", a, true); close(); shown = null }
    }
    @Test fun theWeekInLargeText() { RuntimeEnvironment.setFontScale(2f); val a = app(model(1), open = false); settle(); settle(); swipe(.6f, .3f); weekIsOpen(true); save("week-bigtext", a) }
}
