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

/** The city menu and the main scene. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ScreenDump : ScreenTest() {
    @Test fun dropsDownAndOpensACity() {
        val m = model(5); val a = app(m); save("list", a); save("list-clear", a, true); row("Delhi").performTouchInput { click() }; settle(); assertEquals("Delhi", m.current?.name)
        ui.onAllNodesWithContentDescription("Search for a city").assertCountEquals(0)
    }
    /** Building the menu ahead of time must not show, answer to touch or ask for weather. */
    @Test fun theRehearsalStaysOutOfSight() {
        val m = model(5); val a = app(m, open = false); val before = m.places.map { m.loading(it) }; save("rest", a)
        val rest = File("build/screens/rest.png").readBytes()
        repeat(20) { ui.mainClock.advanceTimeBy(100); ui.waitForIdle()
            ui.onAllNodesWithContentDescription("Search for a city").assertCountEquals(0); save("rehearsal", a); assertTrue(rest.contentEquals(File("build/screens/rehearsal.png").readBytes())) }
        assertEquals(before, m.places.map { m.loading(it) }); ui.onNode(hasClickLabel("Choose a city")).performTouchInput { click() }; settle(); row("Mumbai").assertExists()
    }
    @Test fun tappingBesideTheListClosesIt() { val m = model(2); val a = app(m); ui.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(centerX, bottom - 20)) }; settle(); ui.onAllNodesWithContentDescription("Search for a city").assertCountEquals(0) }
    @Test fun unfoldsFromTheNameAndBack() {
        val m = model(4); val a = app(m, open = false); val nameAt = ui.onNode(hasClickLabel("Choose a city")).fetchSemanticsNode().boundsInRoot
        ui.mainClock.autoAdvance = false; ui.onNode(hasClickLabel("Choose a city")).performTouchInput { click() }
        fun frame(ms: Long, name: String) { ui.mainClock.advanceTimeBy(ms); shadowOf(Looper.getMainLooper()).idle(); save(name, a) }
        frame(48, "unfold1"); frame(48, "unfold2"); frame(64, "unfold3"); frame(1500, "unfold4")
        assertEquals("the name stays where it was", nameAt, ui.onNode(hasClickLabel("Close the city list")).fetchSemanticsNode().boundsInRoot)
        ui.onNode(hasClickLabel("Close the city list")).performTouchInput { click() }; frame(80, "fold1")
        // Turning back halfway must open it again, not leave it stuck.
        ui.onNode(hasClickLabel("Choose a city")).performTouchInput { click() }; frame(1500, "reopened"); ui.onNodeWithContentDescription("Search for a city").assertExists()
        ui.onNode(hasClickLabel("Close the city list")).performTouchInput { click() }; frame(1500, "folded"); ui.onAllNodesWithContentDescription("Search for a city").assertCountEquals(0)
        ui.mainClock.autoAdvance = true
    }
    @Test fun thePinInTheSearchFieldGoesToTheCityYouAreIn() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.ACCESS_COARSE_LOCATION)
        val m = model(2); app(m); ui.onNodeWithText("City I'm in", substring = true).performTouchInput { click() }
        ui.waitUntil(8000) { settle(); m.current?.name == "Leh" }; settle(); ui.onAllNodesWithContentDescription("Search for a city").assertCountEquals(0)
    }
    @Test fun searchFindsAndOpens() {
        val m = model(2); val a = app(m); ui.onNodeWithContentDescription("Search for a city").performTextInput("Leh"); ui.waitUntil(5000) { ui.onAllNodesWithText("Ladakh, India").fetchSemanticsNodes().isNotEmpty() }
        save("search", a); ui.onNodeWithText("Ladakh, India").performClick(); settle(); assertEquals("Leh", m.current?.name)
    }
    @Test fun searchFailureCanBeRetried() { val a = app(model(1, Trouble.UNREACHABLE)); ui.onNodeWithContentDescription("Search for a city").performTextInput("Leh"); ui.waitUntil(5000) { ui.onAllNodesWithText("Try again").fetchSemanticsNodes().isNotEmpty() }; save("searchfail", a) }

    @Test fun holdingStartsEditingAndDoneEndsIt() {
        val m = model(4); val a = app(m); row("Bangalore").performTouchInput { longClick() }; settle(); ui.onNodeWithText("Done").assertExists(); save("edit", a); save("edit-clear", a, true); assertEquals("Mumbai", m.current?.name)
        ui.onNodeWithContentDescription("Remove Delhi").performTouchInput { click() }; settle(); assertEquals(listOf("Mumbai", "Bangalore", "Shillong"), m.places.map { it.name }); save("removed", a)
        ui.onNodeWithText("Undo").performTouchInput { click() }; settle(); assertEquals("Delhi", m.places[1].name)
        row("Delhi").performTouchInput { click() }; settle(); assertEquals("Mumbai", m.current?.name) // rows do not open while editing
        ui.onNodeWithText("Done").performTouchInput { click() }; settle(); ui.onNodeWithContentDescription("Search for a city").assertExists(); ui.onAllNodesWithContentDescription("Remove Delhi").assertCountEquals(0)
    }
    @Test fun draggingReorders() {
        val m = model(4); val a = app(m); val step = with(ui.density) { 60.dp.toPx() }
        row("Mumbai").performTouchInput { down(center) }; ui.mainClock.advanceTimeBy(700); settle()
        row("Mumbai").performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(0f, step * .5f)) }; settle(); save("lifted", a)
        repeat(8) { row("Mumbai").performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(0f, step * .2f)) }; ui.waitForIdle() }
        row("Mumbai").performTouchInput { up() }; settle(); assertEquals(listOf("Delhi", "Bangalore", "Mumbai", "Shillong"), m.places.map { it.name }); ui.onNodeWithText("Done").assertExists(); assertEquals("Mumbai", m.current?.name); save("dropped", a)
    }

    @Test fun firstOpeningFindsTheCityByItself() {
        val m = model(0); val a = app(m, open = false); m.resume(); settle(); ui.waitUntil(5000) { m.current != null }; settle()
        assertEquals("Leh", m.current?.name); assertEquals("Ladakh", m.current?.region); assertTrue(m.current!!.id > 0); save("first", a)
    }
    @Test fun firstOpeningWithoutInternet() { val m = model(0, Trouble.UNREACHABLE); val a = app(m, open = false); m.resume(); settle(); assertNull(m.current); ui.onNodeWithText("Try again").assertExists(); save("first-offline", a) }
    @Test fun old() { val s = Store(Files.createTempDirectory("lake").toFile()); val p = FAMOUS[0].place; s.save(listOf(p), p.id); s.save(p.id, read("mumbai"), NOW - 3 * 3_600_000)
        save("old", app(WeatherModel(s, Service { throw ServiceException(Trouble.UNREACHABLE) }, { NOW }, Dispatchers.Main), open = false)) }
    @Test fun bigText() { RuntimeEnvironment.setFontScale(2f); save("bigtext", app(model(5))) }
    @Test fun landscape() = save("landscape", app(model(5), SIDE))
    @Test fun tablet() = save("tablet", app(model(5), "w1280dp-h800dp-land-xhdpi"))

    @Test fun theDayReturnsToNowAfterADrag() {
        val m = model(1); val p = m.current!!; for (i in 0..100) { if (m.forecast(p) != null) break; Thread.sleep(20); settle() }; val s = sceneOf(p, m.forecast(p), m.now); val now = hourNow(m); val motion = SceneMotion(s, now)
        RuntimeEnvironment.setQualifiers(PHONE); val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); shown = c
        c.get().setContent { CompositionLocalProvider(LocalInspectionMode provides true) { SceneScreen(m, p, s, motion, false) {} } }; ui.waitForIdle()
        /** Time as a phone passes it: the clock moves and messages are handled in between. */
        fun pass(ms: Int) = repeat(ms / 50) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); ui.mainClock.advanceTimeBy(50); shadowOf(Looper.getMainLooper()).idle() }
        ui.mainClock.autoAdvance = false; val changes = java.util.concurrent.atomic.AtomicInteger(); val watch = androidx.compose.runtime.snapshots.Snapshot.registerApplyObserver { _, _ -> changes.incrementAndGet() }
        try {
            ui.onRoot().performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(width * .1f, 0f)); moveBy(androidx.compose.ui.geometry.Offset(width * .3f, 0f)) }; pass(6000)
            assertTrue(motion.dragging); assertNotEquals(now, motion.target, .4) // a finger that stays down is never hurried
            ui.onRoot().performTouchInput { up() }; changes.set(0); pass(1500); assertFalse(motion.dragging); assertNotEquals(now, motion.target, .4)
            pass(2500); assertEquals(now, motion.target, .001)
            pass(3000); assertTrue("the screen should rest, saw ${changes.get()} changes", changes.get() < 12)
        } finally { watch.dispose() }
    }
}
