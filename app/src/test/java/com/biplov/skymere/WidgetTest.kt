package com.biplov.skymere

import android.app.Application
import android.app.job.JobScheduler
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ViewFlipper
import androidx.activity.compose.setContent
import androidx.compose.ui.test.*
import com.biplov.skymere.data.*
import com.biplov.skymere.data.Settings
import com.biplov.skymere.widget.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import org.robolectric.Robolectric
import androidx.activity.ComponentActivity
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.io.File
import kotlin.math.ceil
import kotlin.math.roundToInt

/** The home screen widgets: what they show, and what their buttons do. Saves a picture of each. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [35], qualifiers = PHONE)
class WidgetTest {
    private val c: Application get() = RuntimeEnvironment.getApplication()
    private val m get() = AppWidgetManager.getInstance(c); private val store get() = Store(File(c.filesDir, "weather")); private val book = BookPainter()
    private var asked = ArrayList<String>(); private var fail: Trouble? = null; private var now = NOW; private var failures = Int.MAX_VALUE

    @Before fun start() {
        shadowOf(c.getSystemService(android.app.NotificationManager::class.java)).setNotificationsEnabled(false) // they need weather too, which is tested elsewhere
        Widgets.painterFor = { book }; Widgets.clock = { now }
        Widgets.service = Service { u -> fail?.let { if (failures-- > 0) throw ServiceException(it) }; asked += u; if ("forecast" in u) read("mumbai") else throw ServiceException(Trouble.FAULT) }
        connection(true); for (k in listOf(LargeWidget::class.java, SmallWidget::class.java)) shadowOf(m).addInstalledProvider(AppWidgetProviderInfo().apply { provider = ComponentName(c, k) })
    }
    @After fun end() { Widgets.forget(c, setOf(1, 2)); runBlocking { Widgets.rest() }; RuntimeEnvironment.setFontScale(1f) }

    private fun connection(on: Boolean) = c.getSystemService(ConnectivityManager::class.java).let { m -> for (n in m.allNetworks) shadowOf(m).setNetworkCapabilities(n, ShadowNetworkCapabilities.newInstance().also { if (on) shadowOf(it).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) }) }
    private fun until(what: String, ms: Long, ok: () -> Boolean) { val by = System.currentTimeMillis() + ms; while (!ok() && System.currentTimeMillis() < by) Thread.sleep(10); assertTrue(what, ok()) }

    private val mumbai = FAMOUS[0].place
    /** Puts a widget on the home screen. */
    private fun place(id: Int, p: Place?, vararg sizes: SizeF, small: Boolean = false, forecast: String = "mumbai", age: Long = 0) {
        shadowOf(m).addBoundWidget(id, AppWidgetProviderInfo().apply { provider = ComponentName(c, if (small) SmallWidget::class.java else LargeWidget::class.java) })
        m.updateAppWidgetOptions(id, Bundle().apply { putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, ArrayList(sizes.toList())) })
        if (p == null) store.widgets { it - id } else { store.widgets { it + (id to p) }; store.save(p.id, read(forecast), now - age) }
    }
    private fun view(id: Int): View = shadowOf(m).getViewFor(id)
    private fun says(id: Int) = view(id).contentDescription.toString()
    private fun picture(id: Int, size: SizeF): Bitmap = c.resources.displayMetrics.density.let { d -> picture(id, (size.width * d).roundToInt(), (size.height * d).roundToInt()) }
    private fun picture(id: Int, w: Int, h: Int): Bitmap {
        val v = view(id)
        (v.parent as? ViewGroup)?.removeView(v); val home = FrameLayout(c).apply { addView(v, FrameLayout.LayoutParams(w, h)) }
        home.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); home.layout(0, 0, w, h)
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { home.draw(Canvas(it)) }
    }
    private fun save(name: String, b: Bitmap) { File("build/screens").mkdirs(); File("build/screens/widget-$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    private fun shot(name: String, p: Place?, size: SizeF, small: Boolean = false, forecast: String = "mumbai", hour: Int = 0, age: Long = 0, busy: Boolean = false, trouble: Trouble? = null) = runBlocking {
        val id = 1; book.writing = true; now += hour * 3_600_000L; place(id, p, size, small = small, forecast = forecast, age = age); if (busy) Widgets.waiting += id
        Widgets.draw(c, listOf(id), quick = true, trouble = trouble); Widgets.waiting -= id; save(name, picture(id, size)); now -= hour * 3_600_000L
    }

    @Test fun large() {
        shot("3x3", mumbai, SizeF(203f, 338f)); shot("3x3-side", mumbai, SizeF(411f, 183f)); shot("4x3", FAMOUS[4].place, SizeF(276f, 338f), hour = 5); shot("5x3", FAMOUS[7].place, SizeF(349f, 338f), hour = 3)
        shot("5x5", FAMOUS[8].place, SizeF(349f, 574f), hour = 8); shot("short", mumbai, SizeF(210f, 230f)); shot("tromso", Place(9, "Tromsø", "", "Norway", 69.65, 18.96), SizeF(203f, 338f), forecast = "tromso")
        shot("long", Place(50, names[1], "Wales", "United Kingdom", 53.2, -4.2), SizeF(203f, 338f), age = 5 * 3_600_000L)
    }
    @Test fun small() {
        val s = SizeF(276f, 102f); shot("4x1", mumbai, s, true); shot("4x1-night", FAMOUS[4].place, s, true, hour = 8); shot("4x1-side", mumbai, SizeF(554f, 51f), true); shot("5x1", FAMOUS[7].place, SizeF(349f, 102f), true, hour = 4)
        shot("3x1", Place(9, "Tromsø", "", "Norway", 69.65, 18.96), SizeF(203f, 102f), true, "tromso"); shot("4x1-long", Place(50, names[1], "Wales", "United Kingdom", 53.2, -4.2), s, true, age = 50 * 3_600_000L); shot("4x1-lost", mumbai, s, true, trouble = Trouble.UNREACHABLE)
    }
    /** For the list of widgets on the phone, and for the project page. */
    @Test fun samples() {
        store.save(Settings(fahrenheit = false)); val s = SizeF(276f, 102f); shot("sample-large", mumbai, SizeF(203f, 338f), hour = 5); shot("sample-small", FAMOUS[7].place, s, true, hour = 1)
        shot("sample-night", FAMOUS[4].place, SizeF(276f, 338f), hour = 8); shot("sample-day", FAMOUS[5].place, SizeF(349f, 338f)); shot("sample-small-night", FAMOUS[8].place, s, true, hour = 7)
    }
    @Test fun otherStates() {
        val s = SizeF(203f, 338f); shot("busy", mumbai, s, busy = true); shot("none", null, s); store.forget(mumbai.id); shot("4x1-none", null, SizeF(276f, 102f), true); shot("lost", mumbai, s, trouble = Trouble.UNREACHABLE)
        store.save(Settings(grey = true)); shot("grey", mumbai, s, hour = 4); shot("4x1-grey", FAMOUS[7].place, SizeF(276f, 102f), true)
        store.save(Settings(fahrenheit = true, clock24 = true)); shot("fahrenheit", mumbai, s); RuntimeEnvironment.setFontScale(2f); shot("large-text", mumbai, s, hour = 1); shot("4x1-large-text", mumbai, SizeF(276f, 102f), true)
    }
    /** The page that asks for the city, with saved cities and for someone who has none. */
    @get:Rule(order = 0) val first = object : org.junit.rules.ExternalResource() { override fun before() = finishLeftovers() }
    @get:Rule(order = 1) val ui = createEmptyComposeRule()
    @Test fun asksForACity() {
        for ((n, count) in listOf("" to 4, "-new" to 0)) for ((k, w) in listOf("" to PHONE, "-side" to SIDE)) {
            RuntimeEnvironment.setQualifiers(w); val s = Robolectric.buildActivity(ComponentActivity::class.java).setup(); var chosen: Place? = null; val model = model(count)
            s.get().setContent { WhichCity(model, "Which city should this widget show?") { chosen = it } }; ui.waitForIdle(); save("widget-setup$n$k", s.get())
            if (count > 0) { ui.onNode(hasContentDescription("Delhi", substring = true)).performClick(); assertEquals("Delhi", chosen?.name) } else { ui.onNodeWithText("City I'm in", substring = true).performClick() }
            s.pause().stop().destroy()
        }
    }
    @Test fun moves() = runBlocking {
        val s = SizeF(276f, 102f); place(1, mumbai, s, SizeF(554f, 51f), small = true); shadowOf(m).getViewFor(1); Widgets.draw(c, listOf(1))
        val f = view(1).findViewById<ViewFlipper>(R.id.moving); assertEquals("two seconds of pictures", 12, f.childCount)
    }

    /** Google's home screen tells a size for each of the four ways to turn the phone. The scene moves in all of them, however large the widget is. */
    @Test fun movesAtEverySize() = runBlocking {
        val round = { view(1).findViewById<ViewFlipper>(R.id.moving).childCount }
        for (phone in listOf("w411dp-h914dp-port-420dpi", "w360dp-h800dp-port-xhdpi", "w448dp-h997dp-port-480dpi", "w800dp-h1280dp-port-xhdpi")) {
            RuntimeEnvironment.setQualifiers(phone); val screen = c.resources.displayMetrics; val most = 6L * screen.widthPixels * screen.heightPixels; val k = screen.widthPixels / screen.density / 411
            for ((n, w, h) in listOf(Triple("3x3", 219f, 317f), Triple("4x3", 298f, 317f), Triple("5x2", 377f, 200f), Triple("5x3", 377f, 317f), Triple("5x4", 377f, 430f), Triple("5x5", 377f, 545f))) {
                place(1, FAMOUS[7].place, SizeF(w * k, h), SizeF(w * k * 1.9f, h * .55f), SizeF(w * k, h - 9), SizeF(w * k * 1.9f - 5, h * .55f)); Widgets.draw(c, listOf(1)); val count = round(); val weighs = memory(1)
                println("ROUND $phone $n $count pictures, %.0f%%".format(weighs * 100.0 / most)); assertTrue("$phone $n: $count pictures", count >= if ("w411" in phone) 8 else 5); assertTrue("$phone $n: $weighs of $most", weighs < most * .95)
            }
        }
    }
    /** The smaller pictures of a large widget show the same as the sharp one, in the same place. */
    @Test fun largeWidgetsMoveInPlace() = runBlocking {
        RuntimeEnvironment.setQualifiers("w411dp-h914dp-port-420dpi"); book.writing = true
        for ((n, w, h) in listOf(Triple("4x3", 298f, 317f), Triple("5x3", 377f, 317f), Triple("5x5", 377f, 545f), Triple("low", 349f, 545f))) {
            if (n == "low") RuntimeEnvironment.setQualifiers("w360dp-h800dp-port-xhdpi"); val s = SizeF(w, h); place(1, FAMOUS[7].place, s, SizeF(w * 1.9f, h * .55f)); Widgets.draw(c, listOf(1), quick = true); val still = picture(1, s); save("round-$n-still", still)
            Widgets.draw(c, listOf(1)); val moving = picture(1, s); save("round-$n", moving); val off = apart(still, moving); println("ROUND $n is off by %.2f".format(off)); assertTrue("$n is off by $off", off < if (n == "low") 8 else 4) // the water has moved, and a small screen gets softer pictures
        }
    }
    /** In a low picture a large temperature would cover the landmark. */
    @Test fun theTemperatureLeavesTheLandmarkFree() {
        fun scale(w: Float, h: Float) = com.biplov.skymere.scene.SceneLayout.of((w * 2.625f).roundToInt(), (h * 2.625f).roundToInt(), 2.625f, nameWidth = 200, widget = true).digitScale
        assertEquals(1.0, scale(219f, 317f), 0.0); assertEquals(.68, scale(298f, 317f), 0.0); assertEquals(1.0, scale(298f, 430f), 0.0); assertEquals(1.0, scale(377f, 545f), 0.0)
    }
    /** Somebody pulls at the edge: every size is shown at once, and the scene moves again at the last one. */
    @Test fun aNewSizeIsShownAtOnce() = runBlocking {
        val round = { view(1).findViewById<ViewFlipper>(R.id.moving) }; place(1, mumbai, SizeF(203f, 338f)); Widgets.draw(c, listOf(1)); assertEquals(12, round().childCount)
        for (w in listOf(276f, 349f)) { m.updateAppWidgetOptions(1, Bundle().apply { putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(w, 338f))) }); Widgets.resize(c, 1); assertEquals(1, round().childCount); picture(1, SizeF(w, 338f)) }
        until("moving again", 3000) { round().childCount >= 8 }; val last = round().getChildAt(0); Thread.sleep(700); assertSame("drawn once", last, round().getChildAt(0))
    }

    @Test fun buttonsChangeTheHourAndTheHourComesBack() = runBlocking {
        val s = SizeF(203f, 338f); place(1, mumbai, s); Widgets.draw(c, listOf(1)); val before = says(1)
        Widgets.step(c, 1, 1); val next = says(1); assertNotEquals(before, next); Widgets.step(c, 1, -1); assertEquals(before, says(1)); Widgets.step(c, 1, -1); assertNotEquals(before, says(1))
        val by = System.currentTimeMillis() + 8000; while (says(1) != before && System.currentTimeMillis() < by) Thread.sleep(50); assertEquals("the present hour comes back", before, says(1))
        repeat(40) { Widgets.step(c, 1, 1) }; assertTrue(says(1), "Midnight" in says(1))
    }
    private fun <T : View> part(id: Int) = view(1).findViewById<T>(id)
    /** A tap leads to the next hour in small steps, once, and then the scene there moves like any other. So does the way back. */
    @Test fun theWayToAnotherHourIsSmooth() = runBlocking {
        val s = SizeF(203f, 338f); place(1, mumbai, s); Widgets.draw(c, listOf(1)); val before = says(1); val round = part<ViewFlipper>(R.id.moving).childCount; assertTrue(round >= 5); assertEquals(0, part<ViewGroup>(R.id.way).childCount)
        fun way() = part<ViewGroup>(R.id.way).getChildAt(0) as? ViewGroup
        Widgets.step(c, 1, 1); val next = says(1); assertNotEquals(before, next); assertEquals(6, way()!!.childCount)
        val a = way()!!.layoutAnimation; assertEquals(android.view.animation.LayoutAnimationController.ORDER_REVERSE, a.order); assertEquals(1f, a.delay); assertEquals(70, a.animation.duration); assertTrue(a.animation.fillAfter)
        until("moving again at the new hour", 1500) { way() == null && part<ViewFlipper>(R.id.moving).childCount == round }; assertEquals(next, says(1))
        until("on the way back", 4000) { way() != null }; assertEquals(before, says(1)); until("moving again", 1500) { way() == null && part<ViewFlipper>(R.id.moving).childCount == round }
        // Fast taps go on from what is to be seen, and none is lost.
        val taps = List(3) { launch(kotlinx.coroutines.Dispatchers.Default) { Widgets.step(c, 1, 1) } }; taps.forEach { it.join() }; val three = says(1); assertTrue(three, "3 pm" in three); Widgets.step(c, 1, -1); assertNotEquals(three, says(1)); Widgets.step(c, 1, 1); assertEquals(three, says(1))
        // After the last hour of the day there is nothing to change, so the scene just goes on.
        repeat(26) { Widgets.step(c, 1, 1) }; until("moving at the last hour", 3000) { way() == null && part<ViewFlipper>(R.id.moving).childCount == round }
        val last = part<ViewFlipper>(R.id.moving).getChildAt(0); Widgets.step(c, 1, 1); Thread.sleep(300); assertSame(last, part<ViewFlipper>(R.id.moving).getChildAt(0))
        // Without animations it changes at once.
        android.provider.Settings.Global.putFloat(c.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f); val end = says(1); Widgets.step(c, 1, -1); assertNull(way()); assertNotEquals(end, says(1))
    }
    /** Widgets are drawn every half hour, so a new hour may have begun since. A tap still counts from what is to be seen. */
    @Test fun aTapCountsFromTheHourShown() = runBlocking {
        place(1, mumbai, SizeF(203f, 338f)); Widgets.draw(c, listOf(1)); assertTrue(says(1), "Noon" in says(1)); now += 3_600_000L
        view(1).findViewById<View>(R.id.back).performClick(); shadowOf(android.os.Looper.getMainLooper()).idle(); val by = System.currentTimeMillis() + 3000; while ("Noon" in says(1) && System.currentTimeMillis() < by) Thread.sleep(10); assertTrue(says(1), "11 am" in says(1))
    }
    /** What the launcher makes of the way, picture by picture. */
    @Test fun wayInPictures() = runBlocking {
        book.writing = true; now += 4 * 3_600_000L; val s = SizeF(276f, 338f); place(1, FAMOUS[4].place, s); Widgets.draw(c, listOf(1), quick = true); save("way-before", picture(1, s)); book.most = 7; book.more = kotlinx.coroutines.CompletableDeferred(); Widgets.step(c, 1, 1) // and nothing more, so it stays on its way
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get(); val d = c.resources.displayMetrics.density; val v = view(1); (v.parent as? ViewGroup)?.removeView(v)
        val w = ceil(s.width * d).toInt(); val h = ceil(s.height * d).toInt(); act.setContentView(FrameLayout(act).apply { addView(v, FrameLayout.LayoutParams(w, h)) }); shadowOf(android.os.Looper.getMainLooper()).idle()
        val info = View::class.java.getDeclaredField("mAttachInfo").apply { isAccessible = true }.get(v); val time = info.javaClass.getDeclaredField("mDrawingTime").apply { isAccessible = true }
        val sheet = Bitmap.createBitmap(w * 6, h * 2, Bitmap.Config.ARGB_8888); val on = Canvas(sheet)
        for (i in 0 until 12) { time.setLong(info, 5000L + i * 40); on.save(); on.translate(w * (i % 6).toFloat(), h * (i / 6).toFloat()); v.draw(on); on.restore() }; save("way", sheet); now -= 4 * 3_600_000L
        fun part(i: Int) = IntArray(w * h / 2).also { sheet.getPixels(it, 0, w, w * (i % 6), h * (i / 6) + h / 5, w, h / 2) }
        fun apart(a: Int, b: Int): Double { val x = part(a); val y = part(b); return x.indices.sumOf { i -> (0..16 step 8).sumOf { s -> kotlin.math.abs((x[i] shr s and 255) - (y[i] shr s and 255)) } } / x.size.toDouble() }
        val whole = apart(0, 11); println("WAY " + (1..11).map { "%.1f".format(apart(it - 1, it)) } + " of %.1f".format(whole)); assertTrue(whole > 5); for (i in 1..11) assertTrue("no cut at $i", apart(i - 1, i) < whole * .45)
    }
    /** Some home screens measure a widget with another density than the app, so its true size differs from the one they tell. Then everything has to shrink or grow together. */
    @Test fun fitsWhateverSizeItGets() = runBlocking {
        RuntimeEnvironment.setQualifiers("w422dp-h939dp-port-462dpi"); RuntimeEnvironment.setFontScale(.96f); book.writing = true; val d = c.resources.displayMetrics.density; val town = Place(77, "Nagpur", "Maharashtra", "India", 21.15, 79.09)
        // HyperOS measures with 2.75 pixels for a dp where the app has 2.8875.
        for ((name, w, h, by) in listOf(Real("a", 1025, 818, 1.05f), Real("b", 1025, 1106, 1.05f), Real("c", 1025, 1394, 1.05f), Real("narrow", 620, 900, 1.05f), Real("side", 1200, 520, 1.05f), Real("more", 1025, 1106, .93f))) {
            val told = SizeF(w * by / d, h * by / d); place(1, town, told); Widgets.draw(c, listOf(1), quick = true); val whole = picture(1, told); val real = picture(1, w, h); save("fit-$name", real)
            val same = Bitmap.createScaledBitmap(whole, w, h, true); val off = apart(real, same); println("FIT $name %.2f".format(off)); fits += name to off
        }
        for ((name, off) in fits) assertTrue("$name is off by $off", off < 6)
        // While somebody still pulls at its edge, the old pictures are shown in the new size: the sky stays above, the bars stay with the buttons, and ground fills the rest.
        place(1, town, SizeF(1025 * 1.05f / d, 818 * 1.05f / d)); Widgets.draw(c, listOf(1), quick = true); val pulled = picture(1, 1025, 1394); save("fit-pulled", pulled); val ground = pulled.getPixel(5, 1300); val gap = pulled.getPixel(5, 800)
        // The pictures keep fewer shades than the ground behind them, so a step or two is the same colour.
        for (shift in intArrayOf(0, 8, 16)) assertEquals((ground shr shift and 255).toFloat(), (gap shr shift and 255).toFloat(), 4f); assertNotEquals(c.getColor(R.color.night), gap)
        place(1, town, SizeF(1025 / d, 1106 / d)); Widgets.draw(c, listOf(1), quick = true); picture(1, 1025, 1106)
        val next = part<View>(R.id.next); val again = part<View>(R.id.refresh); fun left(v: View): Int = v.left + ((v.parent as? View)?.takeIf { it.id != android.R.id.background }?.let { left(it) } ?: 0)
        assertTrue("room between the buttons", left(disc(again)) - left(disc(next)) - disc(next).width >= 9 * d)
    }
    private data class Real(val name: String, val w: Int, val h: Int, val by: Float); private val fits = ArrayList<Pair<String, Double>>()
    /** The part of a button that can be seen. */
    private fun disc(v: View): View = (v as? ViewGroup)?.getChildAt(0) ?: v
    /** How different two pictures are, from 0 to 255, seen from a little further away so that single dots do not count. */
    private fun apart(a: Bitmap, b: Bitmap): Double {
        val n = 8; val w = a.width / n; val h = a.height / n; fun soft(x: Bitmap) = IntArray(w * h).also { Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(x, w * 2, h * 2, true), w, h, true).getPixels(it, 0, w, 0, 0, w, h) }
        val x = soft(a); val y = soft(b); return x.indices.sumOf { i -> (0..16 step 8).sumOf { s -> kotlin.math.abs((x[i] shr s and 255) - (y[i] shr s and 255)) } } / (3.0 * x.size)
    }
    /** Android refuses a widget whose pictures take more than six bytes for every pixel of the screen. */
    @Test fun staysBelowTheMemoryAWidgetMayTake() = runBlocking {
        for ((phone, font) in listOf("w360dp-h800dp-port-xhdpi" to 1f, "w360dp-h800dp-port-xhdpi" to 2f, "w411dp-h914dp-port-420dpi" to 1f, "w411dp-h914dp-port-420dpi" to 2f, "w422dp-h939dp-port-462dpi" to 1f, "w800dp-h1280dp-port-xhdpi" to 2f)) {
            RuntimeEnvironment.setQualifiers(phone); RuntimeEnvironment.setFontScale(font); val screen = c.resources.displayMetrics; val most = 6L * screen.widthPixels * screen.heightPixels; val d = screen.density
            val wide = screen.widthPixels / d; val high = screen.heightPixels / d
            for ((name, by) in listOf("half" to .5f, "most" to .85f)) {
                place(1, mumbai, SizeF(wide * .94f, high * by), SizeF(high * .85f, wide * by * .9f)); Widgets.draw(c, listOf(1)); val still = memory(1); Widgets.step(c, 1, 1); val way = memory(1)
                println("MEMORY $phone x$font $name %.0f%% then %.0f%%".format(still * 100.0 / most, way * 100.0 / most)); assertTrue("$phone x$font $name: $still, $way of $most", maxOf(still, way) < most * .95)
            }
        }
    }
    /** What the pictures of a widget weigh, as Android counts them. */
    private fun memory(id: Int): Int {
        fun Any.part(name: String): Any = generateSequence<Class<*>>(javaClass) { it.superclass }.firstNotNullOf { k -> k.declaredFields.firstOrNull { it.name == name } }.apply { isAccessible = true }.get(this)!!
        val all = shadowOf(m).part("widgetInfos"); val info = if (all is Map<*, *>) all[id]!! else (all as android.util.SparseArray<*>)[id]; return info.part("lastRemoteViews").let { it.javaClass.getMethod("estimateMemoryUsage").invoke(it) as Int }
    }
    /** On some home screens a picture of the round has its turn before it was laid out. The scene must not go dark for that moment. */
    @Test fun theSceneNeverGoesDark() = runBlocking {
        for (small in listOf(false, true)) {
            val s = if (small) SizeF(276f, 102f) else SizeF(203f, 338f); place(1, mumbai, s, small = small); Widgets.draw(c, listOf(1)); val shown = picture(1, s); val home = view(1).parent as FrameLayout; val round = part<ViewFlipper>(R.id.moving); assertTrue(round.childCount >= 5)
            val x = shown.width / 2; val y = shown.height / 3; val sky = shown.getPixel(x, y); assertNotEquals(c.getColor(R.color.night), sky)
            repeat(round.childCount) { round.showNext(); home.draw(Canvas(shown.apply { eraseColor(0) })); assertEquals("picture ${round.displayedChild}, small $small", sky, shown.getPixel(x, y)) }
        }
    }
    @Test fun aTapAsksForNewWeather() = runBlocking {
        val s = SizeF(203f, 338f); place(1, mumbai, s, age = 5 * 3_600_000L); place(2, mumbai, SizeF(276f, 102f), small = true); store.save(mumbai.id, read("mumbai"), now - 5 * 3_600_000L)
        Widgets.draw(c, listOf(1, 2)); assertTrue("5 h ago" in says(1))
        Widgets.refresh(c, 1); assertEquals(View.VISIBLE, view(1).findViewById<View>(R.id.busy).visibility); val jobs = c.getSystemService(JobScheduler::class.java); assertEquals(1, jobs.allPendingJobs.size)
        Widgets.fetch(c, 1); assertFalse("ago" in says(1)); assertFalse("the same city elsewhere", "ago" in says(2)); assertEquals(View.GONE, view(1).findViewById<View>(R.id.busy).visibility)
        fail = Trouble.UNREACHABLE; Widgets.fetch(c, 1); assertTrue(says(1), "No connection" in says(1))
    }
    /** Android only promises a connection to work that asks for one, and lets nothing else go online while the app is away. */
    @Test fun theWorkAsksForAConnection() = runBlocking {
        val jobs = c.getSystemService(JobScheduler::class.java); jobs.schedule(android.app.job.JobInfo.Builder(1, ComponentName(c, WidgetJob::class.java)).setPeriodic(30 * 60_000L).build()) // as version 1.0 did
        place(1, mumbai, SizeF(203f, 338f)); Widgets.keepFresh(c); Widgets.refresh(c, 1); assertEquals(2, jobs.allPendingJobs.size); for (j in jobs.allPendingJobs) assertTrue("${j.id}", j.requiredNetwork!!.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
    }
    @Test fun aShortLossOfConnectionIsNotReported() = runBlocking {
        place(1, mumbai, SizeF(203f, 338f)); fail = Trouble.UNREACHABLE; failures = 2; Widgets.fetch(c, 1); assertEquals(1, asked.size); assertFalse(says(1), "No connection" in says(1))
        failures = 1; fail = Trouble.BUSY; Widgets.fetch(c, 1); assertTrue(says(1), "Try again later" in says(1)) // asking again would only make it worse
    }
    @Test fun withoutAConnectionItSaysSoAndWaitsForOne() = runBlocking {
        connection(false); place(1, mumbai, SizeF(203f, 338f)); Widgets.refresh(c, 1); assertTrue(says(1), "No connection" in says(1)); assertEquals(View.GONE, part<View>(R.id.busy).visibility); assertEquals(1, c.getSystemService(JobScheduler::class.java).allPendingJobs.size)
        connection(true); Widgets.refresh(c, 1); assertEquals(View.VISIBLE, part<View>(R.id.busy).visibility); until("nobody waits for ever", 12_000) { part<View>(R.id.busy).visibility == View.GONE }; assertTrue(says(1), "Try again later" in says(1))
    }
    /** A city whose weather has just been fetched is shown without asking again. */
    @Test fun aNewWidgetUsesTheWeatherThatIsThere() {
        place(1, mumbai, SizeF(203f, 338f), age = 600_000L); val jobs = c.getSystemService(JobScheduler::class.java); fun atOnce() = jobs.allPendingJobs.count { it.id != 1 }
        Widgets.choose(c, 1, mumbai); until("drawn", 5000) { shadowOf(m).getViewFor(1) != null && (view(1).findViewById<ViewFlipper>(R.id.moving)?.childCount ?: 0) >= 5 }; assertEquals(0, atOnce()); assertEquals(View.GONE, part<View>(R.id.busy).visibility)
        now += 2 * 3_600_000L; Widgets.choose(c, 1, mumbai); until("asks for more", 5000) { atOnce() == 1 }
    }
    @Test fun halfHourlyWorkOnlyAsksWhenNeeded() = runBlocking {
        place(1, mumbai, SizeF(203f, 338f)); Widgets.fetch(c, 0); assertEquals(0, asked.size); now += 2 * 3_600_000L; Widgets.fetch(c, 0); assertEquals(1, asked.size)
    }
    /** Painting costs power, so a widget that would look the same is left alone. */
    @Test fun onlyWhatHasChangedIsDrawnAgain() = runBlocking {
        val first = { part<ViewFlipper>(R.id.moving).getChildAt(0) }; place(1, mumbai, SizeF(203f, 338f)); Widgets.fetch(c, 0); val one = first(); Widgets.fetch(c, 0); assertSame(one, first()); store.save(mumbai.id, read("mumbai"), now + 1); Widgets.fetch(c, 0); assertSame("newer, but the same", one, first())
        now += 3_600_000L - 60_000; Widgets.fetch(c, 0); val two = first(); assertNotSame("the next hour", one, two); store.save(Settings(grey = true)); Widgets.fetch(c, 0); val three = first(); assertNotSame(two, three); store.save(mumbai.id, read("tromso"), now); Widgets.fetch(c, 0); val four = first(); assertNotSame("other weather", three, four)
        m.updateAppWidgetOptions(1, Bundle().apply { putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(276f, 338f))) }); Widgets.fetch(c, 0); val five = first(); assertNotSame("another size", four, five)
        Widgets.draw(c, listOf(1)); assertNotSame("when Android asks", five, first()); Widgets.draw(c, listOf(1), quick = true); Widgets.fetch(c, 0); assertTrue("one that stood still moves again", part<ViewFlipper>(R.id.moving).childCount >= 5)
    }
    @Test fun citiesOfWidgetsAreKept() {
        place(1, mumbai, SizeF(203f, 338f)); place(2, FAMOUS[1].place, SizeF(203f, 338f)); val s = store
        s.tidy(emptySet()); s.forget(mumbai.id); assertNotNull("a widget still shows it", s.forecast(mumbai.id))
        Widgets.renumber(c, mapOf(1 to 11, 2 to 1)); assertEquals(mapOf(11 to mumbai.id, 1 to FAMOUS[1].place.id), s.widgets().mapValues { it.value.id })
        Widgets.forget(c, setOf(11)); assertEquals(setOf(1), s.widgets().keys); s.tidy(emptySet()); assertNull(s.forecast(mumbai.id))
    }
    @Test fun aWidgetWithoutACityAsksForOne() = runBlocking {
        place(1, null, SizeF(203f, 338f)); Widgets.draw(c, listOf(1)); assertTrue("Choose a city" in says(1)); view(1).performClick()
        assertEquals(WidgetSetup::class.java.name, shadowOf(c).nextStartedActivity.component!!.className)
        place(2, mumbai, SizeF(203f, 338f)); Widgets.draw(c, listOf(2)); view(2).performClick(); val open: Intent = shadowOf(c).nextStartedActivity
        assertEquals(MainActivity::class.java.name, open.component!!.className); assertEquals(2, open.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0))
    }
}
