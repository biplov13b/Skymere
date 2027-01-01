package com.biplov.skymere.ui

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.biplov.skymere.data.Reading
import com.biplov.skymere.data.Units
import com.biplov.skymere.gl.Painter
import com.biplov.skymere.gl.Print
import com.biplov.skymere.scene.*
import com.biplov.skymere.scene.Sample.on
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Everything in a small phone is laid out as on one this wide, then drawn smaller. */
private const val WIDTH = 411f

/**
 * A small phone that shows one thing the app can do. [play] starts from the pose [rest] leaves it in and ends there.
 * It uses the app's own parts, so it always looks like the app. A place is given in parts of the small screen.
 */
internal abstract class Mini(val title: String, val says: String, protected val home: ScenePlace, private val hour0: Double) {
    var motion = SceneMotion(home, hour0); private set
    var picture by mutableStateOf<Print?>(null); private set
    var tones by mutableStateOf(Tones.of(motion.palette())); private set
    var hour by mutableFloatStateOf(hour0.toFloat()); private set
    var layout by mutableStateOf<SceneLayout?>(null)
    var veil by mutableFloatStateOf(0f)
    /** Where the finger is, and how firmly it presses. */
    var finger by mutableStateOf(Offset.Zero); private set
    var press by mutableFloatStateOf(0f); private set
    /** What is said instead of the weather, and how far the words have come down with the picture. */
    var note by mutableStateOf<String?>(null)
    var drop by mutableIntStateOf(0); private set
    /** The name with its arrow, in real pixels. */
    var head by mutableStateOf(IntSize.Zero)
    /** Only the scene, without the app's own words, and whether it keeps the temperature all the same. */
    open val bare get() = false
    open val degrees get() = false
    private val spare = arrayOfNulls<Bitmap>(3); private var turn = 0

    open fun rest() { motion = SceneMotion(home, hour0); press = 0f; veil = 0f; note = null }
    abstract suspend fun play(scope: CoroutineScope)
    @Composable open fun Over(l: SceneLayout) {}

    suspend fun paint(painter: Painter?, seconds: Double) {
        val l = layout ?: return; motion.veil = veil
        turn = (turn + 1) % spare.size; val print = painter?.paint(l, motion, seconds, spare[turn])
        if (print == null) motion.step(seconds) else { spare[turn] = print.bitmap; picture = print }
        hour = motion.hour.toFloat(); drop = motion.pull.drop; val t = Tones.of(motion.palette()); if (t != tones) tones = t
    }

    protected fun pose(at: Offset) { finger = at; press = 1f }
    protected suspend fun down(at: Offset) { finger = at; run(180) { press = it } }
    protected suspend fun up() = run(200) { press = 1 - it }
    protected suspend fun tap(at: Offset) { down(at); delay(140); up() }
    protected suspend fun slide(to: Offset, ms: Int, each: (Offset) -> Unit = {}) { val from = finger; animate(0f, 1f, animationSpec = tween(ms, easing = EaseInOut)) { k, _ -> finger = from + (to - from) * k; each(finger) } }
    protected suspend fun run(ms: Int, each: (Float) -> Unit) = animate(0f, 1f, animationSpec = tween(ms, easing = EaseInOut)) { k, _ -> each(k) }

    /** The finger holds the bars and goes from hour to hour. */
    protected suspend fun drag(vararg stops: Pair<Double, Int>) {
        val l = layout ?: return; fun at(h: Double) = Offset((l.barX(h) / l.w).toFloat(), (l.barBase - 12f) / l.h)
        motion.drag(hour0); down(at(hour0)); var from = hour0
        for ((to, ms) in stops) { val was = from; animate(0f, 1f, animationSpec = tween(ms, easing = EaseInOut)) { k, _ -> val h = was + (to - was) * k; finger = at(h); motion.drag(h) }; from = to }
        motion.release(); up()
    }
}

internal class DayMini : Mini("Drag across the day", "Hold the chart and slide. The sky follows.", Sample.places[1], 17.5) {
    override suspend fun play(scope: CoroutineScope) { delay(700); drag(6.0 to 2700, 21.0 to 3600, 17.5 to 1300); delay(1100) }
}

internal class WeekMini(private val lifts: (SceneMotion) -> Lift) : Mini("Swipe up for the week", "Seven days and every detail are below.", Sample.places[8].on(Sample.week[SAT].first), 14.0) {
    private var lift by mutableStateOf(lifts(motion)); private var chosen by mutableIntStateOf(SAT)
    private val days = Sample.week.mapIndexed { i, (day, chance) -> val d = FRIDAY.plusDays(i - 1L); val name = if (i == 0) "Today" else d.dayOfWeek.name.lowercase().replaceFirstChar(Char::uppercase); Ahead(i, d, name.take(if (i == 0) 5 else 3), name, day, chance) }
    override fun rest() { super.rest(); chosen = SAT; lift = lifts(motion) }
    private fun choose(i: Int) { chosen = i; motion.update(home.on(days[i].day)) }
    override suspend fun play(scope: CoroutineScope) {
        val l = layout ?: return; val step = WIDTH / l.w * l.h // the small screen's height, as large as it would really be
        fun row(i: Int) = Offset(.3f, (l.strip * WIDTH / l.w + 43 + 50 * i + 25) / step)
        delay(500); lift.show(false); choose(0); delay(1100)
        down(Offset(.5f, .8f)); var y = .8f; slide(Offset(.5f, .4f), 560) { lift.by((it.y - y) * l.h * l.cell); y = it.y }; lift.letGo(-1f - lift.flick); up(); delay(1000)
        tap(row(1)); choose(1); delay(1500); tap(row(SAT)); choose(SAT); delay(2600)
    }
    @Composable override fun Over(l: SceneLayout) {
        val travel = (l.h - l.strip) * l.cell; SideEffect { lift.travel = travel.toFloat() }; val a = days[chosen]
        val details = remember(chosen) { tiles(Reading(0, a.day.hours[14].temp.toDouble(), a.day.hours[14].temp - 3.0, 78.0, (a.chance ?: 0).toDouble(), if (a.chance == 0) 0.0 else 13.6, 9000.0, 16.0, 315.0, 43.0, 1.0, 8.72, 16.97), null, 14, a.day, Units(), false) }
        if (lift.there) WeekPage(days, chosen, "${a.name} at 2 pm", details, { tones }, lift, false, PaddingValues(), Modifier.fillMaxWidth().height(with(LocalDensity.current) { travel.toDp() }).graphicsLayer { translationY = l.h * l.cell - lift.at * travel }) {}
    }
    private companion object { const val SAT = 2; val FRIDAY: LocalDate = LocalDate.of(2027, 1, 1) }
}

internal class CityMini : Mini("Tap the name for cities", "Search, switch, or let it find you.", Sample.places[5], 17.0) {
    private var here by mutableStateOf(home); private val cities = listOf(9, 1, 5, 8).map { Sample.places[it] }
    override fun rest() { super.rest(); veil = 1f; here = home }
    private suspend fun turn(open: Boolean) { val from = veil; run(260) { veil = from + ((if (open) 1 else 0) - from) * it } }
    override suspend fun play(scope: CoroutineScope) {
        val l = layout ?: return; val name = Offset((l.nameX + 26f) / l.w, (l.nameY + 8f) / l.h)
        fun row(p: ScenePlace) = Offset(.42f, (l.nameY * WIDTH / l.w + 27 + PILL_Y.value + APART.value + 8 + 50 + 15 + 50 * cities.indexOf(p) + 25) / (WIDTH / l.w * l.h))
        suspend fun go(p: ScenePlace) { tap(row(p)); here = p; motion.show(p, 17.0); turn(false) }
        delay(600); turn(false); delay(1100); tap(name); turn(true); delay(600); go(cities[0]); delay(1900); tap(name); turn(true); delay(500); go(home); delay(1500); tap(name); turn(true); delay(500)
    }
    @Composable override fun Over(l: SceneLayout) {
        if (veil == 0f) return
        val inks = tones; val top = with(LocalDensity.current) { (l.nameY * l.cell).toDp() } + 27.dp + PILL_Y + APART; val left = with(LocalDensity.current) { (l.nameX * l.cell).toDp() } - PILL_X
        Column(Modifier.offset(left.coerceAtLeast(0.dp), top).width(292.dp).graphicsLayer { alpha = (veil / .2f).coerceIn(0f, 1f); translationY = (veil - 1) * 10.dp.toPx(); scaleY = .3f + .7f * veil; transformOrigin = TransformOrigin(0f, 0f) }.clip(RoundedCornerShape(24.dp)).background(inks.dark)
            .border(1.dp, inks.light.copy(alpha = .14f), RoundedCornerShape(24.dp)).padding(8.dp)) {
            @Composable fun line(sign: Sign?, words: String, more: @Composable RowScope.() -> Unit = {}) = Row(Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(33.dp)) { if (sign != null) Line(sign, inks.light) }; Say(words, 17.sp, inks.light, Modifier.weight(1f)); more() }
            @Composable fun rule() = Box(Modifier.padding(horizontal = 12.dp, vertical = 7.dp).fillMaxWidth().height(1.dp).background(inks.light.copy(alpha = .18f)))
            line(Sign.SEARCH, "Search"); rule()
            for (p in cities) { val now = p.day.hours[17]; Box(Modifier.clip(RoundedCornerShape(16.dp)).background(if (p === here) inks.mix(inks.light, inks.dark, .13f) else inks.dark)) {
                line(if (p === here) Sign.TICK else null, p.name) { Pixels(weatherIcon(now.sky, 17 > p.day.sunset), inks.light, inks.soft); Say("${now.temp}°", 17.sp, inks.light, Modifier.padding(start = 10.dp), strong = true) } } }
            rule(); line(Sign.PIN, "City I'm in")
        }
    }
}

/** The scene as the live wallpaper: the day goes by behind a home screen, and its pages turn over it. In an app that is black and white itself it is [grey] throughout. */
internal class WallpaperMini(private val grey: Boolean = false) : Mini("Keep it on your home screen", "Set the scene as your live wallpaper.", Sample.harbour, 16.0) {
    private var page by mutableFloatStateOf(0f)
    override val bare get() = true
    override fun rest() { super.rest(); page = 0f; motion.grey = grey }
    init { motion.grey = grey }
    private suspend fun pass(from: Double, to: Double, ms: Int) { motion.drag(from); run(ms) { motion.drag(from + (to - from) * it) }; motion.release() }
    private suspend fun turn(on: Boolean) { val a = Offset(if (on) .8f else .2f, .62f); val b = Offset(1 - a.x, a.y); down(a); slide(b, 480) { page = ((if (on) a.x - it.x else b.x - it.x) / .6f).coerceIn(0f, 1f) }; page = if (on) 1f else 0f; up() }
    override suspend fun play(scope: CoroutineScope) {
        delay(600); pass(16.0, 21.0, 3400); delay(500); turn(true); delay(700); turn(false); delay(500)
        if (!grey) { motion.grey = true; delay(1700); motion.grey = false; delay(700) }
        pass(21.0, 16.0, 2200); delay(700)
    }
    @Composable override fun Over(l: SceneLayout) {
        val ten by remember { derivedStateOf { (hour.coerceIn(0f, 23.9f) * 6 + .01f).toInt() } }; val inks = tones; val edge = Shadow(inks.dark.copy(alpha = .7f), blurRadius = with(LocalDensity.current) { 8.dp.toPx() })
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.align(Alignment.TopCenter).padding(top = 58.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText("Friday, January 1", style = TextStyle(inks.light, 19.sp, FontWeight.Medium, fontFamily = Sans, shadow = edge), maxLines = 1)
                BasicText("${(ten / 6 + 11) % 12 + 1}:${ten % 6}0", style = TextStyle(inks.light, 72.sp, FontWeight.Medium, fontFamily = Sans, shadow = edge, lineHeight = 80.sp), maxLines = 1)
            }
            for (i in 0..1) Things(if (i == 0) SOME else listOf(Thing.MUSIC, Thing.CAMERA, Thing.GLOBE, Thing.PHOTOS), inks, 218.dp, Modifier.graphicsLayer { translationX = (i - page) * size.width })
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 196.dp), Arrangement.spacedBy(8.dp)) { for (i in 0..1) Box(Modifier.size(7.dp).graphicsLayer { alpha = 1 - .6f * kotlin.math.abs(page - i) }.background(inks.light, CircleShape)) }
            Dock(inks)
        }
    }
}
private enum class Thing { PHONE, CHAT, GLOBE, CAMERA, CALENDAR, PHOTOS, MUSIC, CLOCK }
private val SOME = listOf(Thing.CALENDAR, Thing.PHOTOS, Thing.MUSIC, Thing.CLOCK)
/** A row of apps on a small home screen. */
@Composable
private fun BoxScope.Things(row: List<Thing>, inks: Tones, up: Dp, modifier: Modifier = Modifier) = Row(Modifier.align(Alignment.BottomCenter).padding(bottom = up).fillMaxWidth().then(modifier), Arrangement.SpaceEvenly) { for (a in row) Icon(a, inks) }
/** What stands at the bottom of each of its pages. */
@Composable
private fun BoxScope.Dock(inks: Tones) {
    Things(listOf(Thing.PHONE, Thing.CHAT, Thing.GLOBE, Thing.CAMERA), inks, 112.dp)
    Row(Modifier.align(Alignment.BottomCenter).padding(start = 26.dp, end = 26.dp, bottom = 34.dp).fillMaxWidth().height(54.dp).background(inks.light, CircleShape).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) { Line(Sign.SEARCH, inks.dark, width = 22.dp) }
}
/** An app of nobody in particular. */
@Composable private fun Icon(a: Thing, inks: Tones) = Canvas(Modifier.size(62.dp)) {
    drawCircle(inks.mix(inks.light, inks.soft, .55f)); val u = size.width / 40; val pen = Stroke(2 * u, cap = StrokeCap.Round, join = StrokeJoin.Round); val c = inks.dark
    fun p(x: Float, y: Float) = Offset((x + 10) * u, (y + 10) * u)
    fun line(vararg q: Float) = drawPath(Path().apply { p(q[0], q[1]).let { moveTo(it.x, it.y) }; for (i in 2 until q.size step 2) p(q[i], q[i + 1]).let { lineTo(it.x, it.y) } }, c, style = pen)
    fun box(x: Float, y: Float, w: Float, h: Float, r: Float) = drawRoundRect(c, p(x, y), Size(w * u, h * u), CornerRadius(r * u), style = pen)
    when (a) {
        Thing.PHONE -> { box(5.5f, 2f, 9f, 16f, 2.4f); line(9f, 15.2f, 11f, 15.2f) }
        Thing.CHAT -> { box(2.5f, 3.5f, 15f, 10.5f, 3f); line(6.5f, 14f, 6.5f, 17.5f, 10.5f, 14f) }
        Thing.GLOBE -> { drawCircle(c, 7.5f * u, p(10f, 10f), style = pen); drawOval(c, p(6.8f, 2.5f), Size(6.4f * u, 15 * u), style = pen); line(2.5f, 10f, 17.5f, 10f) }
        Thing.CAMERA -> { box(2.5f, 5.5f, 15f, 11f, 2.6f); drawCircle(c, 3 * u, p(10f, 11f), style = pen); line(7f, 5.5f, 8.2f, 3.4f, 11.8f, 3.4f, 13f, 5.5f) }
        Thing.CALENDAR -> { box(3.2f, 4.2f, 13.6f, 12.8f, 2.4f); line(3.2f, 8.6f, 16.8f, 8.6f); line(7f, 2.6f, 7f, 5.6f); line(13f, 2.6f, 13f, 5.6f) }
        Thing.PHOTOS -> { box(2.8f, 3.8f, 14.4f, 12.8f, 2.4f); line(3.4f, 14.4f, 8f, 9.4f, 11f, 12.4f, 13.2f, 10.4f, 16.6f, 13.8f) }
        Thing.MUSIC -> { drawCircle(c, 2.4f * u, p(6f, 15f), style = pen); drawCircle(c, 2.4f * u, p(14.4f, 13.4f), style = pen); line(8.4f, 15f, 8.4f, 5f, 16.8f, 3.2f, 16.8f, 13.4f) }
        Thing.CLOCK -> { drawCircle(c, 7.5f * u, p(10f, 10f), style = pen); line(10f, 5.8f, 10f, 10f, 13f, 11.8f) }
    }
}

internal class GreyMini : Mini("Go black and white", "It's the first switch in the settings.", Sample.places[6].on(Sample.clear), 16.0) {
    private var page by mutableFloatStateOf(0f); private var on by mutableStateOf(true)
    override fun rest() { super.rest(); page = 0f; on = true; motion.grey = true }
    init { motion.grey = true }
    override suspend fun play(scope: CoroutineScope) {
        val l = layout ?: return
        delay(700); on = false; motion.grey = false; delay(1500)
        tap(Offset((l.nameX + head.width / l.cell.toFloat()) / l.w + (TO_GEAR + GEAR / 2).value / WIDTH, (l.nameY + head.height / 2f / l.cell) / l.h)); run(300) { page = it }; delay(700)
        tap(Offset(.84f, .185f)); on = true; motion.grey = true; delay(1300); run(260) { page = 1 - it }; delay(500); drag(20.0 to 2000, 16.0 to 1600); delay(900)
    }
    @Composable override fun Over(l: SceneLayout) {
        if (page == 0f) return
        val k by animateFloatAsState(if (on) 1f else 0f, tween(320), label = "grey"); val own = remember { Inks4(motion.palette(false)) }; val greys = remember { Inks4(motion.palette(true)) }; val inks = own.to(greys, k)
        Column(Modifier.fillMaxSize().graphicsLayer { alpha = page; translationY = (1 - page) * 56.dp.toPx() }.background(inks.dark).padding(start = 16.dp, end = 16.dp, top = 38.dp)) {
            Row(Modifier.height(56.dp), verticalAlignment = Alignment.CenterVertically) { Line(Sign.BACK, inks.light, Modifier.padding(end = 10.dp), width = 24.dp); Say("Settings", 24.sp, inks.light, strong = true) }
            Label("Look", inks); Card(inks) { Flip(GREY, GREY_SAYS, on, inks) {} }
            Label("Units", inks); Card(inks) {
                Choice("Temperature", listOf(Option(false, "°C", ""), Option(true, "°F", "")), false, inks) {}; Divide(inks)
                Choice("Clock", listOf(Option(false, "12 h", ""), Option(true, "24 h", "")), false, inks) {}; Divide(inks)
                Choice("Rain", listOf(Option(false, "mm", ""), Option(true, "in", "")), false, inks) {}
            }
        }
    }
}

/** The main page is pulled down, which brings other weather each time. When nothing may move it stays pulled. */
internal class PullMini(fahrenheit: Boolean, private val grey: Boolean, private val still: Boolean) :
    Mini("Fresher weather", "Pull down on the main page to check the weather right away. The present hour now keeps up every 15 minutes, and rain shows up on time.", Sample.rain(fahrenheit), 13.0) {
    private val dry = Sample.dry(fahrenheit)
    override fun rest() { super.rest(); ready() }
    init { ready() }
    private fun ready() { motion.grey = grey; motion.still = still; motion.pull.still = still; if (still) { motion.pull.hold(FAR); say(); pose(FROM + Offset(0f, (FAR / layoutRows).toFloat())) } }
    private fun say() { note = if (motion.pull.ready) "Let go to refresh" else null }
    private val layoutRows get() = layout?.h?.toDouble() ?: 270.0
    override suspend fun play(scope: CoroutineScope) {
        delay(900); down(FROM); slide(FROM + Offset(0f, (FAR / layoutRows).toFloat()), 800) { motion.pull.hold((it.y - FROM.y) * layoutRows); say() }; delay(350)
        motion.pull.letGo(); note = "Getting the weather"; up(); delay(1200)
        motion.update(if (motion.place === dry) home else dry); motion.pull.answered(); note = "Updated just now"; delay(2200); note = null; delay(1400)
    }
    private companion object { /** Where the finger sets out, and how many cells it goes. */ val FROM = Offset(.62f, .3f); const val FAR = 106.0 }
}

/** The card with the four [scenes] of a city, where one after the other is tapped. It begins and ends with number [first]. */
internal class SceneMini(scenes: List<ScenePlace>, private val first: Int, private val at: Double, private val grey: Boolean, private val still: Boolean, private val painter: Painter?) :
    Mini("Change scene", "Every city now has four scenes to choose from. Tap the city's name, then \"Change scene\". Your widgets and wallpaper follow.", scenes[first], at) {
    private var scenes by mutableStateOf(scenes); private var chosen by mutableIntStateOf(first); private val inks = Inks4(motion.palette(grey))
    private var phone: LayoutCoordinates? = null; private var tiles: LayoutCoordinates? = null
    override val bare get() = true
    override fun rest() { super.rest(); chosen = first; ready() }
    init { ready() }
    private fun ready() { motion.grey = grey; motion.still = still; choose(chosen) }
    private fun choose(i: Int) { chosen = i; motion.update(scenes[i]) }
    /** The weather has changed while this is to be seen. */
    fun follow(next: List<ScenePlace>) { if (next.size == scenes.size) { scenes = next; choose(chosen) } }
    private fun spot(i: Int): Offset { val a = phone; val b = tiles; if (a?.isAttached != true || b?.isAttached != true) return Offset(.5f, .8f)
        val r = a.localBoundingBoxOf(b); return Offset((r.left + r.width * (i + .5f) / scenes.size) / a.size.width, (r.top + r.height * .6f) / a.size.height) }
    override suspend fun play(scope: CoroutineScope) { delay(1000); for (n in 1..scenes.size) { val i = (first + n) % scenes.size; down(spot(i)); delay(120); choose(i); up(); delay(1600) } }
    @Composable override fun Over(l: SceneLayout) = Box(Modifier.fillMaxSize().onGloballyPositioned { phone = it }) {
        Column(Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 12.dp, bottom = 14.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(lerp(inks.dark, inks.mid, .5f)).padding(18.dp)) {
            Choice(scenes, chosen, at, grey, inks, painter, tiles = Modifier.onGloballyPositioned { tiles = it }, onPick = {}) {} }
    }
}

/** The scene as the wallpaper with the temperature on it: not while the phone is locked, but as soon as it is open. When nothing may move it is open. */
internal class FrontMini(fahrenheit: Boolean, private val clock24: Boolean, private val grey: Boolean, private val still: Boolean) :
    Mini("Temperature on your wallpaper", "The live wallpaper can show it on your home screen. Your lock screen stays clear.", Sample.evening(fahrenheit), 18.1) {
    /** How far it has been unlocked, and how far the screen has gone dark. */
    private var open by mutableFloatStateOf(0f); private var dark by mutableFloatStateOf(0f)
    override val bare get() = true
    override val degrees get() = true
    override fun rest() { super.rest(); ready() }
    init { ready() }
    private fun ready() { motion.grey = grey; motion.still = still; motion.hush = 1f; open = if (still) 1f else 0f; dark = 0f; motion.numbers(still, atOnce = true) }
    override suspend fun play(scope: CoroutineScope) {
        delay(1900); run(320) { open = it }; delay(150); motion.numbers(true); delay(3400)
        run(140) { dark = it }; open = 0f; motion.numbers(false, atOnce = true); delay(420); run(180) { dark = 1 - it }
    }
    @Composable override fun Over(l: SceneLayout) {
        val inks = tones; val edge = Shadow(inks.dark.copy(alpha = .7f), blurRadius = with(LocalDensity.current) { 8.dp.toPx() }); fun style(size: Int) = TextStyle(inks.light, size.sp, FontWeight.Medium, fontFamily = Sans, shadow = edge)
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1 - open; translationY = -open * size.height * .09f }) {
                Column(Modifier.align(Alignment.TopCenter).padding(top = 96.dp), horizontalAlignment = Alignment.CenterHorizontally) { BasicText(if (clock24) "18:05" else "6:05", style = style(92), maxLines = 1); BasicText("Friday, January 1", style = style(24), maxLines = 1) }
                BasicText("Swipe up to unlock", Modifier.align(Alignment.BottomCenter).padding(bottom = 46.dp), style(22), maxLines = 1)
            }
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = open; scaleX = .93f + .07f * open; scaleY = scaleX }) { BasicText("Fri, Jan 1", Modifier.padding(start = 28.dp, top = 62.dp), style(24), maxLines = 1); Things(SOME, inks, 218.dp); Dock(inks) }
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = dark }.background(Color.Black))
        }
    }
}

/** One small phone, [w] by [h] real pixels. */
@Composable
internal fun MiniPhone(p: Mini, w: Int, h: Int, modifier: Modifier = Modifier, corner: Float = .115f) {
    val real = LocalDensity.current; val small = Density(w / WIDTH, 1f)
    val measurer = rememberTextMeasurer(); val name = remember(p, w) { maxOf(measurer.measure(p.motion.place.name, NameStyle, maxLines = 1, density = small).size.width + with(small) { HEAD.roundToPx() }, measurer.measure("Sunset 6:06 pm", TextStyle(fontSize = 17.sp, fontFamily = Sans), maxLines = 1, density = small).size.width) }
    val l = remember(p, w, h, name) { Insets(top = (30 * small.density).roundToInt()).let { if (p.bare) SceneLayout.wallpaper(w, h, small.density, it, p.degrees) else SceneLayout.of(w, h, small.density, it, name).let { l ->
        // On a very small phone the temperature shrinks further, until it stands clear of the name.
        val room = l.digitsRight - l.nameX - ceil(name / l.cell.toFloat()).toInt() - 8; val most = Digits.room(p.motion.day); if (most * l.digitScale <= room) l else (room / most.toDouble()).coerceAtLeast(.25).let { l.copy(digitScale = it, digitsLeft = l.digitsRight - (most * it).toInt()) } } } }
    SideEffect { p.layout = l }
    val round = RoundedCornerShape(with(real) { (w * corner).toDp() })
    Box(modifier.size(with(real) { w.toDp() }, with(real) { h.toDp() }).clip(round)) { CompositionLocalProvider(LocalDensity provides small) {
        val soft = Modifier.graphicsLayer { val v = (p.veil * l.blur * l.cell - .5f) / .57735f; renderEffect = if (v > .1f) BlurEffect(v, v, TileMode.Clamp) else null }
        fun cells(x: Int, y: Int) = IntOffset(x * l.cell, y * l.cell)
        Box(Modifier.fillMaxSize().then(soft)) {
            Canvas(Modifier.fillMaxSize()) { drawRect(p.tones.dark); p.picture?.let { drawImage(it.bitmap.asImageBitmap(), dstOffset = IntOffset(0, -it.lift * l.cell), dstSize = IntSize(l.w * l.cell, l.h * l.cell), filterQuality = FilterQuality.None) } }
            // The words that belong to the bars leave with them.
            if (p.motion.place.known && !p.bare) Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1 - (p.motion.rise * 2.5f).coerceAtMost(1f) }) {
                for (n in intArrayOf(0, 6, 12, 18)) Words(if (n == 0) "12 am" else hourName(n, false), 13.sp, Modifier.offset { cells(l.barX(n.toDouble()).toInt() - 3, l.barBase + 4) }) { p.tones.soft }
                Box(Modifier.offset { IntOffset((l.barX(p.hour.toDouble()) * l.cell).roundToInt() - 40.dp.roundToPx(), (l.barBase - 32) * l.cell - 23.sp.roundToPx()) }.width(80.dp), Alignment.Center) { Words(hourName(p.hour.roundToInt().coerceIn(0, 24), false), 17.sp, weight = FontWeight.Medium) { p.tones.light } }
            }
        }
        val place = p.motion.place; val at = p.hour.roundToInt().coerceIn(0, 24)
        if (!p.bare) Column(Modifier.offset { cells(l.nameX, l.nameY) }.graphicsLayer { translationY = (p.drop * l.cell).toFloat() }) {
            Row(Modifier.onSizeChanged { p.head = it }.drawBehind { if (p.veil > 0) { val a = (p.veil * 2).coerceAtMost(1f); drawRoundRect(p.tones.dark, Offset(-PILL_X.toPx(), -PILL_Y.toPx()), Size(size.width + (PILL_X + PILL_END).toPx(), size.height + 2 * PILL_Y.toPx()), CornerRadius(18.dp.toPx()), alpha = a) } }, verticalAlignment = Alignment.CenterVertically) {
                BasicText(place.name, style = NameStyle, maxLines = 1, color = { p.tones.light }); Line(Sign.DOWN, p.tones.light, Modifier.padding(start = 6.dp).graphicsLayer { rotationZ = 180 * p.veil })
            }
            Crossfade(p.note, Modifier.padding(top = 3.dp).graphicsLayer { alpha = 1 - (p.veil * 2.5f).coerceAtMost(1f) }, tween(220), label = "note") { n -> Words(n ?: place.day.label(at.toDouble(), false), 17.sp) { p.tones.light } }
        }
        if (!p.bare) Gear({ p.head.height }, { p.veil }, p.tones.light, p.tones.dark, Color.Transparent, Modifier.offset { cells(l.nameX, l.nameY) + IntOffset(p.head.width, 0) }.graphicsLayer { translationY = (p.drop * l.cell).toFloat() })
        p.Over(l)
        Box(Modifier.offset { IntOffset((p.finger.x * w - 29.dp.toPx()).roundToInt(), (p.finger.y * h - 29.dp.toPx()).roundToInt()) }.size(58.dp).graphicsLayer { alpha = p.press; scaleX = 1.25f - .25f * p.press; scaleY = scaleX }
            .background(Color.White.copy(alpha = .4f), CircleShape).border(2.5.dp, Color.White.copy(alpha = .85f), CircleShape))
    } }
}
