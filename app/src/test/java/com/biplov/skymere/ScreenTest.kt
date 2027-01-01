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
import com.biplov.skymere.ui.App
import org.junit.Assert.*
import org.junit.After
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import java.time.Duration

internal const val NOW = 1798097000000L
internal const val PHONE = "w411dp-h914dp-port-420dpi"
internal const val SIDE = "w914dp-h411dp-land-420dpi"
internal val names = listOf("Shillong", "Llanfairpwllgwyngyllgogerychwyrndrobwllllantysiliogogoch")
/** Air quality for the first three days only, as far as the real service reaches on a bad day. */
internal val AIR = (0 until 72).let { h -> """{"hourly":{"time":[${h.joinToString { (1798050600L + it * 3600).toString() }}],"us_aqi":[${h.joinToString { (90 + it).toString() }}]}}""" }
internal fun read(n: String) = ScreenTest::class.java.getResource("/api/$n.json")!!.readText()
internal fun model(count: Int, fail: Trouble? = null, here: String = """{"city":"Leh","region":"Ladakh","country":"India","latitude":"34.17","longitude":"77.58"}""", new: Boolean = false, versions: List<News> = News.ALL, seen: Int = versions.last().number): WeatherModel {
    val store = Store(Files.createTempDirectory("lake").toFile()); if (!new) store.save(Settings(welcomed = true, seen = seen))
    val texts = listOf("mumbai", "tromso", "mcmurdo").filter { "hourly" in read(it) }.map(::read); var n = 0
    val m = WeatherModel(store, Service { u -> fail?.let { throw ServiceException(it) }; if ("search" in u) read("leh") else if ("geojs" in u) here else if ("air-quality" in u) AIR else synchronized(names) { texts[n++ % texts.size] } }, { NOW }, Dispatchers.Main, versions = versions)
    val all = FAMOUS.take(3).map { it.place } + names.mapIndexed { i, x -> Place(50L + i, x, "Meghalaya", "India", 25.5 + i, 91.8) }
    for (p in all.take(count)) m.open(p); if (count > 0) m.open(all[0]); return m
}
internal fun save(name: String, a: ComponentActivity, clear: Boolean = false) {
    if (clear) a.window.setBackgroundDrawable(null)
    val v = a.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); val c = Canvas(b); if (!clear) c.drawColor(0xFF1576A8.toInt()); v.draw(c)
    File("build/screens").mkdirs(); File("build/screens/$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
}

/** Drawn the way a graphics chip would, with blur and see-through layers in their places. Takes longer than [save]. */
internal fun saveTrue(name: String, a: ComponentActivity) {
    System.setProperty("robolectric.pixelCopyRenderMode", "hardware"); val v = a.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); var got = -1
    android.view.PixelCopy.request(a.window, b, { got = it }, android.os.Handler(Looper.getMainLooper())); shadowOf(Looper.getMainLooper()).idle(); assertEquals(0, got)
    File("build/screens").mkdirs(); File("build/screens/$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
}

/** Uses the app as a finger would and saves pictures on the way. The scene needs a graphics chip, so a flat colour stands in: FrameDump covers it. */
abstract class ScreenTest {
    /** Comes before [ui], which waits for everything to be at rest before a test even begins. */
    @get:Rule(order = 0) val first = object : ExternalResource() { override fun before() = finishLeftovers() }
    @get:Rule(order = 1) val ui = createEmptyComposeRule()
    protected var shown: ActivityController<*>? = null
    /** A screen left open would keep the next test waiting. */
    @After fun close() { shown?.pause()?.stop()?.destroy(); RuntimeEnvironment.setFontScale(1f) }
    protected fun app(m: WeatherModel, window: String = PHONE, open: Boolean = true, updates: com.biplov.skymere.update.Updates? = null, painter: com.biplov.skymere.gl.Painter? = null): ComponentActivity {
        RuntimeEnvironment.setQualifiers(window); val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); shown = c; val a = c.get()
        a.setContent { CompositionLocalProvider(LocalInspectionMode provides true, com.biplov.skymere.ui.LocalPainter provides painter) { App(m, updates) } }; if (painter != null) return a; ui.waitForIdle()
        if (open) { ui.onNode(hasClickLabel("Choose a city")).performTouchInput { click() }; ui.waitForIdle() }; return a
    }
    protected fun hasClickLabel(t: String) = SemanticsMatcher("click label $t") { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.label == t }
    protected fun row(n: String) = ui.onNode(hasContentDescription(n, substring = true) and hasClickLabel("Open"))
    protected fun settle() { repeat(5) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)); ui.waitForIdle() } }
}
