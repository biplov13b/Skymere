package com.biplov.skymere

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import com.biplov.skymere.data.*
import com.biplov.skymere.scene.*
import com.biplov.skymere.ui.Ahead
import com.biplov.skymere.ui.Lift
import com.biplov.skymere.ui.SceneScreen
import com.biplov.skymere.ui.Week
import com.biplov.skymere.ui.hourNow
import com.biplov.skymere.ui.rememberLift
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
import java.nio.file.Files
import java.time.Duration

/** Looking around the day and the week and how the scene finds back to now, and pulling it down for new weather. It is 12:53 in Mumbai. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [35], qualifiers = PHONE)
class VisitTest : ScreenTest() {
    private lateinit var motion: SceneMotion; private lateinit var lift: Lift; private lateinit var layout: SceneLayout
    private var chosen by mutableIntStateOf(0); private var calls = 0; private var fail: Trouble? = null; private var time = NOW; private var taps = 0
    private val m by lazy {
        val store = Store(Files.createTempDirectory("lake").toFile()); store.save(Settings(welcomed = true, seen = Settings.NEWS, clock24 = false))
        WeatherModel(store, Service { u -> if ("air-quality" in u) AIR else { calls++; fail?.let { throw ServiceException(it) }; read("mumbai") } }, { time }, Dispatchers.Main).also { it.open(FAMOUS[0].place) }
    }
    private fun open(window: String = PHONE) {
        RuntimeEnvironment.setQualifiers(window); val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); shown = c; m; shadowOf(Looper.getMainLooper()).idle(); assertEquals(1, calls)
        c.get().setContent { CompositionLocalProvider(LocalInspectionMode provides true) {
            val p = m.current!!; val f = m.forecast(p)!!; val days = remember(f) { Ahead.of(f, m.now) }; val s = remember(f, chosen) { sceneOf(p, f, m.now, days[chosen].at) }
            motion = remember { SceneMotion(s, hourNow(m)) }; lift = rememberLift(motion); LaunchedEffect(s) { motion.update(s) }
            SceneScreen(m, p, s, motion, false, week = Week(days, chosen, lift, true) { chosen = it }, onLayout = { layout = it }) { taps++ }
        } }
        pass(200); ui.mainClock.autoAdvance = false
    }
    private fun pass(ms: Long) { var left = ms; while (left > 0) { val d = minOf(left, 100); left -= d; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(d)); ui.mainClock.advanceTimeBy(d) } }
    private fun touch(hour: Int) { ui.onRoot().performTouchInput { down(Offset((layout.barX(hour.toDouble()) * layout.cell).toFloat(), (layout.barBase - 10f) * layout.cell)); up() }; pass(50) }
    private fun where() = Triple(chosen, motion.target.toInt(), lift.open)
    /** A finger on the picture that goes down by so many dp, from the height [y]. */
    private fun pull(dp: Int, y: Float = .3f, x: Float = .6f, leave: Boolean = true) { ui.onRoot().performTouchInput { down(Offset(width * x, height * y)); for (i in 1..10) { advanceEventTime(16); moveBy(Offset(0f, dp * density / 10)) }; if (leave) up() }; pass(50) }
    private fun says(t: String) = ui.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty()
    private val weather get() = motion.day.label(12.0, false)

    @Test fun anHourLeftAloneGoesBackToNow() {
        open(); assertEquals(12, motion.target.toInt()); touch(18); assertEquals(18, motion.target.toInt()); pass(2500); assertEquals(18, motion.target.toInt()); pass(900); assertEquals(Triple(0, 12, false), where())
    }
    @Test fun theWeekKeepsTheHourThatWasChosen() {
        open(); touch(18); pass(2000); lift.show(true); pass(60_000); assertEquals("for as long as it is open", Triple(0, 18, true), where());
        ui.onNode(hasContentDescription("Saturday", substring = true) and hasClickLabel("Show this day")).performTouchInput { click() }; pass(30_000); assertEquals("on another day too", Triple(2, 18, true), where());
        time += 2 * 3_600_000L; m.tick(); pass(10_000); assertEquals("and when the next hour comes", Triple(2, 18, true), where())
        lift.show(false); pass(600); pass(1300); assertEquals("a moment to see it", Triple(2, 18, false), where()); pass(1200); assertEquals("then today, as it is now", Triple(0, 14, false), where())
    }
    @Test fun openedAgainItWaitsAgain() {
        open(); touch(6); lift.show(true); pass(5000); lift.show(false); pass(1500); lift.show(true); pass(9000); assertEquals(6, motion.target.toInt()); lift.show(false); pass(1000); touch(9); pass(2500); assertEquals("a finger starts it anew", 9, motion.target.toInt()); pass(1000); assertEquals(12, motion.target.toInt())
    }
    /** A finger must find room for it on a low screen, and nothing may come down onto the bars. */
    private fun pullsOn(window: String) {
        open(window); val high = ui.onRoot().fetchSemanticsNode().size.height / ui.density.density; pull((high * .55f).toInt(), leave = false); pass(300); assertTrue(window, says("Let go to refresh"))
        val l = layout; println("PULL $window cell ${l.cell} of ${l.w}x${l.h}, temperature ends ${l.digitsBottom} + ${motion.pull.drop}, bars stand on ${l.barBase}, needs ${(-112 * kotlin.math.ln(1 - 42 / 72.0) * l.cell / ui.density.density).toInt()} of ${high.toInt()} dp")
        assertTrue(window, l.digitsBottom + motion.pull.drop < l.barBase - 60); ui.onRoot().performTouchInput { up() }; pass(1100); assertEquals(window, 2, calls); assertTrue(says("Updated just now"))
    }
    @Test fun pullsOnALowScreen() = pullsOn(SIDE)
    @Test fun pullsOnATablet() = pullsOn("w1280dp-h800dp-land-xhdpi")
    @Test fun pullsOnASmallPhone() = pullsOn("w320dp-h560dp-port-320dpi")
    @Test fun aPullAsksForNewWeather() {
        open(); pull(90); assertFalse(says("Let go to refresh")); assertEquals("not far enough", 1, calls); pull(200, leave = false); pass(300); assertTrue(says("Let go to refresh")); assertEquals(1, calls); assertFalse(lift.open)
        ui.onRoot().performTouchInput { up() }; pass(300); assertTrue(says("Getting the weather")); pull(200); pass(100); pass(900); assertEquals("once at a time", 2, calls); assertTrue(says("Updated just now")); pass(3000); assertTrue(says(weather)); assertFalse(says("Updated just now")); assertTrue(motion.pull.free)
        ui.onRoot().performTouchInput { down(Offset(width * .6f, height * .3f)); moveBy(Offset(0f, 200 * density)); moveBy(Offset(0f, -190 * density)); up() }; pass(300); assertEquals("taken back", 2, calls); assertTrue(says(weather))
    }
    @Test fun aPullStartsAnywhereOnThePicture() {
        open(); fun asks(what: String, go: () -> Unit) { val before = calls; go(); pass(5000); assertEquals(what, before + 1, calls) }
        asks("on the name") { pull(200, .08f, .12f) }; assertEquals("which was not tapped", 0, taps); ui.onNode(hasClickLabel("Choose a city")).performTouchInput { click() }; pass(50); assertEquals(1, taps)
        asks("on the bars") { ui.onRoot().performTouchInput { val x = (layout.barX(18.0) * layout.cell).toFloat(); val y = (layout.bank - 3f) * layout.cell; down(Offset(x, y)); for (i in 1..10) moveBy(Offset(0f, 19 * density)); up() }; pass(50); assertEquals("the hour stays", 12, motion.target.toInt()) }
        pull(200, leave = false); ui.onRoot().performTouchInput { cancel() }; pass(3000); assertEquals("Android took the finger", 3, calls); assertTrue(motion.pull.free); assertTrue(says(weather))
    }
    @Test fun withoutAConnectionItSaysSo() {
        open(); fail = Trouble.UNREACHABLE; pull(200); pass(1100); assertTrue(says("No connection")); pass(3200); assertTrue("the last weather stays", says(weather)); fail = Trouble.BUSY; pull(200); pass(1100); assertTrue(says(Trouble.BUSY.says)); fail = null; pass(3200); pull(200); pass(1100); assertTrue(says("Updated just now"))
    }
    @Test fun theWeekIsNotPulled() { open(); lift.show(true); pass(1000); pull(200, .2f); pass(1500); assertEquals(1, calls); assertFalse("it closes", lift.open) }
    @Test fun screenReadersCanAskToo() {
        open(); val bars = ui.onNode(hasContentDescription("Hour of day")); val ask = bars.fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions)!!.single(); assertEquals("Check the weather now", ask.label); assertTrue(ask.action()); pass(1500); assertEquals(2, calls); assertTrue(says("Updated just now"))
    }
}
