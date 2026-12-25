package com.biplov.skymere

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.biplov.skymere.data.*
import com.biplov.skymere.scene.*
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.getOrNull
import com.biplov.skymere.update.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.nio.file.Files

/** The gear, the settings, About and an update. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SettingsDump : ScreenTest() {
    private val gear get() = ui.onNode(hasClickLabel("Open the settings"))
    private fun isOpen(on: Boolean) = ui.onAllNodesWithText("Settings").assertCountEquals(if (on) 1 else 0)
    private fun tap(n: SemanticsNodeInteraction) { n.performTouchInput { click() }; settle() }
    private fun updates(answer: () -> Web.Answer) = Files.createTempDirectory("up").toFile().let { d -> Updates(File(d, "update.json"), File(d, "shelf"), "1.0", "a/b", { true }, object : Web {
        override fun read(url: String) = answer(); override fun save(url: String, to: File, done: (Long) -> Unit) { to.writeText("apk"); done(3) } }, { NOW }, Dispatchers.Main) }
    private val found = """{"tag_name":"v1.1","html_url":"https://github.com/a/b/releases/tag/v1.1","body":"## New\n- **Splash** screen\n- A [widget](https://x.y)","assets":[{"name":"Skymere-1.1.apk","size":4300000,"browser_download_url":"https://github.com/a/b/x.apk","digest":"sha256:${java.security.MessageDigest.getInstance("SHA-256").digest("apk".toByteArray()).joinToString("") { "%02x".format(it) }}"}]}"""

    @Test fun theGearOpensTheSettingsAndBackLeaves() {
        val m = model(2); val a = app(m, open = false, updates = updates { Web.Answer(404, "") }); settle(); save("gear-clear", a, true); isOpen(false); tap(gear); isOpen(true); save("settings", a)
        ui.onNodeWithContentDescription("Temperature in Celsius").assertIsSelected(); tap(ui.onNodeWithContentDescription("Temperature in Fahrenheit")); assertTrue(m.units.fahrenheit); ui.onNodeWithContentDescription("Temperature in Fahrenheit").assertIsSelected()
        tap(ui.onNodeWithContentDescription("Wind in knots")); assertEquals(Wind.KNOTS, m.units.wind); tap(ui.onNodeWithText("Look for new versions", substring = true)); assertFalse(m.settings.updates)
        ui.onNodeWithText("Buy me a coffee on Ko-fi", substring = true).performScrollTo(); settle(); save("settings-about", a)
        ui.onNodeWithText("Check for updates", substring = true).performScrollTo(); tap(ui.onNodeWithText("Check for updates", substring = true)); ui.onNodeWithText("You have the newest version", substring = true).assertExists(); save("settings-newest", a)
        ui.onNodeWithText("Licenses and privacy", substring = true).performScrollTo(); tap(ui.onNodeWithText("Licenses and privacy", substring = true)); ui.onNodeWithText("Aaditya Chowdhury", substring = true).assertExists(); save("credits", a)
        a.onBackPressedDispatcher.onBackPressed(); settle(); isOpen(true); a.onBackPressedDispatcher.onBackPressed(); settle(); isOpen(false); assertFalse(a.isFinishing)
        ui.onNode(SemanticsMatcher("in Fahrenheit") { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.StateDescription)?.contains("degrees Fahrenheit") == true }).assertExists(); save("fahrenheit-clear", a, true)
    }
    @Test fun aNewVersionIsPointedOutFetchedAndCanBeSkipped() {
        val u = updates { Web.Answer(200, found) }; val a = app(model(1), open = false, updates = u); settle(); u.daily(); settle(); ui.onNodeWithContentDescription("Settings. A new version is available.").assertExists(); save("gear-news-clear", a, true); tap(gear)
        ui.onNodeWithText("Skymere 1.1 is here").assertExists(); ui.onNodeWithText("• Splash screen\n• A widget", substring = true).assertExists(); save("update", a); tap(ui.onNodeWithText("Download")); assertTrue(u.state is Updates.State.Ready); save("update-ready", a)
        close(); shown = null; val v = updates { Web.Answer(200, found) }; app(model(1), open = false, updates = v); settle(); v.daily(); settle(); tap(gear); tap(ui.onNodeWithText("Skip this version")); ui.onAllNodesWithText("Skymere 1.1 is here").assertCountEquals(0); assertFalse(v.news)
    }
    /** The switch turns every page grey, and only the switch. */
    @Test fun blackAndWhiteLeavesNoColour() {
        val u = updates { Web.Answer(200, found) }; val m = model(3); val a = app(m, open = false, updates = u); settle(); u.daily(); settle()
        fun coloured(name: String): Int { save(name, a, true); val b = android.graphics.BitmapFactory.decodeFile("build/screens/$name.png"); val p = IntArray(b.width * b.height); b.getPixels(p, 0, b.width, 0, 0, b.width, b.height)
            return p.count { c -> val r = c shr 16 and 255; val g = c shr 8 and 255; val x = c and 255; c ushr 24 == 255 && maxOf(r, g, x) - minOf(r, g, x) > 3 } }
        tap(gear); assertTrue(coloured("grey-before") > 1000); ui.onNodeWithText("Black and white").performScrollTo(); tap(ui.onNodeWithText("Black and white")); assertTrue(m.settings.grey); settle(); assertEquals(0, coloured("grey-settings"))
        ui.onNodeWithText("Support development", substring = true).performScrollTo(); settle(); assertEquals(0, coloured("grey-about")); a.onBackPressedDispatcher.onBackPressed(); settle(); assertEquals(0, coloured("grey-scene"))
        tap(ui.onNode(hasClickLabel("Choose a city"))); assertEquals(0, coloured("grey-menu")); a.onBackPressedDispatcher.onBackPressed(); settle(); ui.onRoot().performTouchInput { swipeUp() }; settle(); assertEquals(0, coloured("grey-week"))
        tap(gear); tap(ui.onNodeWithText("Black and white")); assertFalse(m.settings.grey); settle(); assertTrue(coloured("grey-after") > 1000)
    }
    @Test fun nothingBehindTheSettingsAnswersToTouch() { val m = model(3); app(m, open = false); settle(); tap(gear); ui.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(centerX, bottom - 8)) }; settle(); isOpen(true); ui.onAllNodes(hasClickLabel("Choose a city")).assertCountEquals(0) }
    /** It stands beside the open menu and leads on from there. The arrow next to it still belongs to the name. */
    @Test fun theGearWorksWhileTheMenuIsOpen() {
        val m = model(2); val a = app(m, open = false); settle(); fun box(l: String) = ui.onNode(hasClickLabel(l)).fetchSemanticsNode().boundsInRoot
        val closed = box("Open the settings"); assertTrue("beside the name", closed.center.y - box("Choose a city").top < 30 * a.resources.displayMetrics.density)
        ui.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(closed.left - 3, closed.center.y)) }; settle(); ui.onNodeWithContentDescription("Search for a city").assertExists()
        assertTrue(box("Open the settings").left > closed.left); save("gear-menu", a); tap(gear); isOpen(true); ui.onAllNodesWithContentDescription("Search for a city").assertCountEquals(0)
        a.onBackPressedDispatcher.onBackPressed(); settle(); isOpen(false); assertEquals("back in its place", closed, box("Open the settings"))
    }
    /** The page takes its colours from the scene, so it is looked at in several lights. */
    @Test fun settingsInOtherLights() {
        val m = model(1); val u = updates { Web.Answer(200, found) }; u.daily(); settle()
        for ((n, sky, hour) in listOf(Triple("dawn", Sky.CLEAR, 7.0), Triple("dusk", Sky.CLEAR, 19.0), Triple("night", Sky.CLEAR, 1.0), Triple("rain", Sky.RAIN, 12.0), Triple("snow", Sky.SNOW, 12.0), Triple("cloud", Sky.CLOUDY, 12.0))) {
            RuntimeEnvironment.setQualifiers(PHONE); val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); shown = c; val inks = com.biplov.skymere.ui.Inks4(Day(List(25) { Hour(20, sky) }).palette(hour))
            c.get().setContent { com.biplov.skymere.ui.SettingsPage(m, u, inks, true, { 1f }, {}) {} }; settle(); save("light-$n", c.get())
            ui.onNodeWithText("Licenses and privacy", substring = true).performScrollTo(); settle(); save("light-$n-about", c.get()); close(); shown = null
        }
    }
    @Test fun settingsOnOtherScreens() {
        for ((n, w) in listOf("side" to SIDE, "tablet" to "w1280dp-h800dp-land-xhdpi")) { val a = app(model(1), w, open = false, updates = updates { Web.Answer(404, "") }); settle(); save("gear-$n-clear", a, true); tap(gear); save("settings-$n", a); close(); shown = null }
        RuntimeEnvironment.setFontScale(2f); val a = app(model(1), open = false, updates = updates { Web.Answer(404, "") }); settle(); save("gear-bigtext-clear", a, true); tap(gear); save("settings-bigtext", a); ui.onNodeWithText("Support development", substring = true).performScrollTo(); settle(); save("settings-bigtext-about", a)
    }
}
