package com.biplov.skymere.ui

import java.util.Locale
import androidx.compose.ui.Alignment
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.biplov.skymere.R
import com.biplov.skymere.WeatherModel
import com.biplov.skymere.data.Place
import com.biplov.skymere.data.Trouble
import com.biplov.skymere.data.ageText
import com.biplov.skymere.gl.SceneView
import com.biplov.skymere.scene.*
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
internal val Sans = FontFamily(listOf(400, 500).map { Font(R.font.instrument_sans, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) })

fun hourName(h: Int, clock24: Boolean): String = when {
    clock24 -> "%02d:00".format(Locale.ROOT, h % 24)
    h % 24 == 0 -> "Midnight"
    h == 12 -> "Noon"
    h < 12 -> "$h am"
    else -> "${h - 12} pm"
}

/** Label colours as 0xFFRRGGBB: light, the softer one for the axis, and the sky behind the name. */
internal data class LabelInks(val light: Int, val soft: Int, val dark: Int, val sky: Int) {
    companion object {
        fun of(m: SceneMotion): LabelInks {
            val p = m.palette(); val sky = if (p.tone(T.TOP) < .5) 0 else 1; val no = m.negative
            fun ink(i: Int) = p.ink(if (no) 3 - i else i) or (0xFF shl 24)
            return LabelInks(ink(3), ink(2), ink(0), ink(sky))
        }
        private fun mix(a: Int, b: Int, k: Float): Int { fun c(s: Int) = ((b shr s and 255) + ((a shr s and 255) - (b shr s and 255)) * k).roundToInt() shl s
            return c(16) or c(8) or c(0) or (0xFF shl 24) }
    }
    fun after(was: LabelInks, k: Float) = LabelInks(mix(light, was.light, k), mix(soft, was.soft, k), mix(dark, was.dark, k), mix(sky, was.sky, k))
}

private val ARROW = 26.dp
/** From the arrow to the gear, which looks as far from it as the arrow does from the name. */
internal val TO_GEAR = 6.5.dp
internal val GEAR = 22.dp
/** What stands behind the name: the arrow and the gear. */
internal val HEAD = ARROW + TO_GEAR + GEAR
/** From letting go to setting off for the present hour of today. A flick needs about one second of this to come to rest. */
private const val RETURN_MS = 3000L
/** The same after the week was closed, when nothing has to come to rest. */
private const val CLOSED_MS = 2000L
/** What is said while the picture is pulled down, and how long the result stays there. */
private const val READY = "Let go to refresh"; private const val ASKING = "Getting the weather"; private const val NEW = "Updated just now"
private const val NEW_MS = 2200L; private const val LOST_MS = 2600L
/** One day turning into another, the same time as the picture takes. */
private const val TURN_NS = 340_000_000f
/** From the foot of the bars to the arrow under their labels. */
private val ARROW_TOP = 34.dp
private val ARROW_TOP_WIDE = 23.dp

/** The week that lies below the scene: its days, which one is [chosen], and how to choose. */
class Week(val days: List<Ahead>, val chosen: Int, val lift: Lift, val ready: Boolean, val choose: (Int) -> Unit)

/** How far the pill around the name reaches past it while the menu is open. */
internal val PILL_X = 17.dp
internal val PILL_Y = 8.dp
internal val PILL_END = 11.dp
/** Between the pill and the gear's circle, and between the pill and the menu. */
internal val APART = 10.dp
internal val NameStyle = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Medium, fontFamily = Sans, lineHeight = 27.sp)

/**
 * The full-screen scene of one place with its labels. Without weather it shows the bare landscape and says why.
 * [veil] is how far the city menu has opened over it, [covered] that nothing of it is to be seen, [news] that there is a newer app, and [onName] says where the name is, which the menu hangs from.
 * [hush] is how far the bars and their labels have made way for a card that lies there. [bare] leaves only the picture, for the welcome, [onLayout] hands out where things are in it, and [onPainted] tells of the first picture.
 */
@Composable
fun SceneScreen(model: WeatherModel, place: Place, shown: ScenePlace, motion: SceneMotion, open: Boolean, veil: () -> Float = { 0f }, hush: () -> Float = { 0f }, week: Week? = null, covered: Boolean = false, news: Boolean = false, onSettings: () -> Unit = {}, onName: (Rect) -> Unit = {}, bare: Boolean = false, onLayout: (SceneLayout) -> Unit = {}, onPainted: () -> Unit = {}, onPlaces: () -> Unit) {
    val view = LocalView.current; val context = LocalContext.current; val density = LocalDensity.current; val direction = LocalLayoutDirection.current
    val units = model.units; val clock24 = units.clock24; val hidden by rememberUpdatedState(covered)
    // Copies of the moving values for the labels, refreshed once a frame.
    var hour by remember { mutableIntStateOf(motion.nearestHour) }
    var inks by remember { mutableStateOf(LabelInks.of(motion)) }
    var tones by remember { mutableStateOf(tonesOf(motion)) }
    val exact = remember { mutableFloatStateOf(motion.hour.toFloat()) }; var drop by remember { mutableIntStateOf(0) }
    val preview = LocalInspectionMode.current // no graphics chip there, only the labels
    val scene = remember { if (preview) null else SceneView(context, motion, onPainted) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        if (preview) { motion.still = true; motion.pull.still = true; return@LaunchedEffect }
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            motion.still = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
            scene?.setActive(!hidden)
            // When another day or black and white takes over, the colours of the words change over together with the picture.
            var day = motion.day; var grey = motion.grey; var since = 0L; var was = inks; var wasTones = tones
            try { while (true) withFrameNanos { now ->
                exact.floatValue = motion.hour.toFloat(); hour = motion.nearestHour; drop = motion.pull.drop
                if (motion.day !== day || motion.grey != grey) { day = motion.day; grey = motion.grey; since = now; was = inks; wasTones = tones }
                val k = if (motion.still) 1f else ((now - since) / TURN_NS).coerceAtMost(1f); val a = LabelInks.of(motion); val b = tonesOf(motion)
                inks = if (k < 1) a.after(was, k) else a; tones = if (k < 1) b.after(wasTones, k) else b
            } }
            finally { scene?.setActive(false) }
        }
    }
    LaunchedEffect(covered) { if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) scene?.setActive(!covered) } // under the settings the picture rests
    if (preview) LaunchedEffect(shown, LocalGrey.current) { withFrameNanos { inks = LabelInks.of(motion); tones = tonesOf(motion) } }
    DisposableEffect(Unit) { onDispose { scene?.close() } }
    LaunchedEffect(scene) { snapshotFlow(veil).collect { motion.veil = it } }
    LaunchedEffect(scene) { snapshotFlow(hush).collect { motion.hush = it } }

    // Looking around is a visit: a moment after the finger lifts, the scene goes back to the present hour of today, and it stays there as the hours pass.
    // While any of the week is to be seen everything stays as it was chosen.
    var held by remember { mutableStateOf(false) }; var moves by remember { mutableIntStateOf(0) }
    val present = hourNow(model); val lift = week?.lift; val chosen = week?.chosen ?: 0; val reading = lift != null && (lift.open || lift.there); val busy = held || reading || open && chosen > 0
    val people = LocalAccessibilityManager.current; fun patience(ms: Long) = people?.calculateRecommendedTimeoutMillis(ms, containsText = true, containsControls = true) ?: ms
    val today by rememberUpdatedState(week?.choose); /* the last touch before the week was closed */ val closed = remember { intArrayOf(-1) }
    LaunchedEffect(busy, reading, moves, present, shown.known, chosen) {
        if (reading) closed[0] = moves
        if (busy || !shown.known) return@LaunchedEffect
        delay(patience(if (closed[0] == moves) CLOSED_MS else RETURN_MS))
        if (chosen > 0) today?.invoke(0); if (!motion.dragging) motion.glideTo(present)
    }

    // Pulled down, the picture asks for new weather. What comes of it is said for a moment where the weather stands.
    var note by remember { mutableStateOf<String?>(null) }; var asked by remember { mutableStateOf(false) }
    val loading = model.loading(place); val trouble = model.trouble(place)
    LaunchedEffect(place.id, shown.known) { asked = false; note = null; motion.pull.end() }
    LaunchedEffect(asked, loading) { if (asked && !loading) { asked = false; motion.pull.answered(); note = if (trouble == null) NEW else if (trouble == Trouble.UNREACHABLE) "No connection" else trouble.says } }
    LaunchedEffect(note) { if (note != null && note != READY && note != ASKING) { delay(if (note == NEW) NEW_MS else LOST_MS); note = null } }
    val ask by rememberUpdatedState { asked = true; note = ASKING; model.pull(place) }
    val pulled = remember { Pulled({ drop = motion.pull.drop; val on = motion.pull.ready; if (on != (note == READY)) { note = if (on) READY else null; if (on && model.settings.ticks) view.tick() } }) { ask() } }

    var current by remember { mutableStateOf<SceneLayout?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize().then(current?.takeIf { shown.known }?.let { l -> Modifier.dragScene(motion, l, lift, pulled, { held = it; moves++ }) { if (model.settings.ticks) view.tick(firm = it) } } ?: Modifier)) {
        val safe = WindowInsets.systemBars.union(WindowInsets.displayCutout)
        val insets = with(density) { Insets(safe.getLeft(this, direction), safe.getTop(this), safe.getRight(this, direction), safe.getBottom(this)) }
        val measurer = rememberTextMeasurer()
        val nameWidth = remember(place, density.density, density.fontScale) { measurer.measure(place.name, NameStyle, maxLines = 1).size.width + with(density) { HEAD.roundToPx() } }
        val tempRoom = remember(shown, week?.days) { maxOf(Digits.room(shown.day), week?.days?.maxOfOrNull { Digits.room(it.day) } ?: 0) } // the same all week, so choosing a day never shifts the layout
        val l = remember(constraints, insets, nameWidth, tempRoom, density.density) { SceneLayout.of(constraints.maxWidth, constraints.maxHeight, density.density, insets, nameWidth, tempRoom) }
        SideEffect { scene?.sceneLayout = l; if (current != l) onLayout(l); current = l; lift?.travel = ((l.h - l.strip) * l.cell).toFloat(); lift?.flick = with(density) { 380.dp.toPx() } }
        if (scene != null) AndroidView({ scene }, Modifier.fillMaxSize())
        val back = remember { Animatable(if (bare) 0f else 1f) }; LaunchedEffect(bare) { if (bare) back.snapTo(0f) else back.animateTo(1f, tween(300)) } // after the welcome the words fade in
        if (bare) return@BoxWithConstraints

        val light = Color(inks.light); val soft = Color(inks.soft); val forecast = model.forecast(place)
        val said = if (shown.known) shown.day.label(hour.toDouble(), clock24).let { if (chosen > 0) "${week!!.days[chosen].name}, ${it.replaceFirstChar(Char::lowercase)}" else it } else if (model.loading(place)) (if (place.id < 0 && model.current == null) "Finding where you are" else "Getting the weather") else model.trouble(place)?.says ?: if (model.current == null) "Tap to choose a city" else "No recent weather"
        val age = if (shown.known) forecast?.let { ageText(it.fetchedAt, model.now) } else null
        // Unseen on plain sky, an edge where the sun or a cloud passes behind the words.
        val edge = Shadow(Color(inks.sky), blurRadius = with(density) { 5.dp.toPx() })
        val temp = shown.day.hours[hour.coerceAtMost(shown.day.last)].temp
        val inPill by remember { derivedStateOf { veil() > .15f } }
        fun cells(x: Int, y: Int) = IntOffset(x * l.cell, y * l.cell)

        if (lift != null) Strip(lift, with(density) { (l.strip * l.cell).toDp() })
        var head by remember { mutableStateOf(IntSize.Zero) } // the name with its arrow
        fun GraphicsLayerScope.follow() { translationY = (drop * l.cell).toFloat() } // the words come down with the temperature
        Column(Modifier.offset { cells(l.nameX, l.nameY) }.graphicsLayer { follow(); alpha = back.value; compositingStrategy = CompositingStrategy.ModulateAlpha } // the pill is larger than the words
            .clickable(remember { MutableInteractionSource() }, null, onClickLabel = if (open) "Close the city list" else "Choose a city", role = Role.Button, onClick = onPlaces)) {
            Row(Modifier.onSizeChanged { head = it }.onGloballyPositioned { onName(it.boundsInRoot()) }.drawBehind { // the name stays sharp in a pill of the menu's colour
                val k = (veil() * 2).coerceAtMost(1f); if (k == 0f) return@drawBehind
                val at = Offset(-PILL_X.toPx(), -PILL_Y.toPx()); val area = Size(size.width + (PILL_X + PILL_END).toPx(), size.height + 2 * PILL_Y.toPx()); val round = CornerRadius(18.dp.toPx())
                drawRoundRect(Color(inks.dark), at, area, round, alpha = k); drawRoundRect(light, at, area, round, Stroke(1.dp.toPx()), alpha = .14f * k)
            }, verticalAlignment = Alignment.CenterVertically) {
                BasicText(place.name, Modifier.widthIn(max = with(density) { (l.nameRoom * l.cell).toDp() } - HEAD), NameStyle.copy(color = light, shadow = if (inPill) null else edge), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Line(Sign.DOWN, light, Modifier.padding(start = 6.dp).graphicsLayer { rotationZ = 180 * veil() })
            }
            val small = TextStyle(light, 17.sp, FontWeight.Normal, fontFamily = Sans, shadow = edge)
            Column(Modifier.graphicsLayer { alpha = 1 - (veil() * 2.5f).coerceAtMost(1f) }.then(if (open) Modifier.clearAndSetSemantics {} else Modifier)) {
                Crossfade(note, animationSpec = tween(220), label = "said") { n -> BasicText(n ?: said, Modifier.padding(top = 3.dp, end = 24.dp).semantics { if (!shown.known || n != null && n != READY) liveRegion = LiveRegionMode.Polite }, small, maxLines = if (shown.known) 1 else 2) }
                if (age != null) BasicText(age, Modifier.padding(top = 2.dp), small.copy(fontSize = 14.sp), maxLines = 1)
                if (!shown.known && !model.loading(place)) Press("Try again", remember(inks) { Inks4(motion.palette()) }, Modifier.padding(top = 12.dp)) { model.refresh(place, asked = true) }
                Spacer(Modifier.height(12.dp))
            }
        }
        Gear({ head.height }, veil, light, Color(inks.dark), Color(inks.sky), Modifier.offset { cells(l.nameX, l.nameY) + IntOffset(head.width, 0) }.graphicsLayer { follow(); alpha = back.value; compositingStrategy = CompositingStrategy.ModulateAlpha }, news,
            Modifier.clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Open the settings", role = Role.Button, onClick = onSettings).semantics { contentDescription = if (news) "Settings. A new version is available." else "Settings" })
        if (!shown.known) return@BoxWithConstraints
        // The labels go out of focus together with the picture under them, and leave with the bars when the week comes up.
        fun GraphicsLayerScope.leave() { val at = lift?.at ?: 0f; alpha = 1 - maxOf(at * 2.5f, hush()).coerceAtMost(1f); translationY = -at * (l.h - l.strip) * l.cell }
        fun GraphicsLayerScope.soften() {
            val v = (veil() * l.blur * l.cell - .5f) / .57735f; // from the picture's measure of blur to Android's
            renderEffect = if (v > .1f) BlurEffect(v, v, TileMode.Decal) else null
        }
        for (h in intArrayOf(0, 6, 12, 18))
            BasicText(if (h == 0 && !clock24) "12 am" else hourName(h, clock24), Modifier.offset { cells(l.barX(h.toDouble()).toInt() - 3, l.barBase + 4) }.graphicsLayer { leave(); soften() }.clearAndSetSemantics {}, TextStyle(soft, 13.sp, fontFamily = Sans), maxLines = 1)
        var labelWidth by remember { mutableIntStateOf(0) }
        BasicText(hourName(hour, clock24), Modifier.onSizeChanged { labelWidth = it.width }.graphicsLayer {
            val x = l.barX(exact.floatValue.toDouble()).toFloat() * l.cell
            translationX = (x - labelWidth / 2f).coerceIn(12.dp.toPx(), maxOf(12.dp.toPx(), constraints.maxWidth - labelWidth - 12.dp.toPx()))
            leave(); translationY += (l.barBase - (if (l.wide) 27 else 32)) * l.cell - 23.sp.toPx(); soften()
        }.clearAndSetSemantics {}, TextStyle(light, 17.sp, FontWeight.Medium, fontFamily = Sans, lineHeight = 22.sp), maxLines = 1)

        // Sideways anywhere on the picture moves the day. Up and down brings the week.
        val strip = with(density) { ((l.h - l.bank + 4) * l.cell).toDp() }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(strip)
            .systemGestureExclusion()
            .semantics {
                if (lift?.open == true || hush() > 0) return@semantics
                contentDescription = "Hour of day"
                stateDescription = "${hourName(hour, clock24)}, $temp ${units.degrees}, ${said.lowercase()}"
                progressBarRangeInfo = ProgressBarRangeInfo(hour.toFloat(), 0f..shown.day.last.toFloat(), maxOf(0, shown.day.last - 1))
                setProgress { motion.glideTo(it.toDouble()); moves++; true }
                customActions = listOf(CustomAccessibilityAction("Check the weather now") { if (motion.pull.ask()) ask(); true })
            })
        if (week == null || lift == null || week.days.isEmpty()) return@BoxWithConstraints
        // The gestures of the whole scene answer for the arrow too, so that a swipe can start on it.
        Box(Modifier.offset { IntOffset((l.w * l.cell - 48.dp.roundToPx()) / 2, l.barBase * l.cell + ((if (l.wide) ARROW_TOP_WIDE else ARROW_TOP) - 12.dp).roundToPx()) }.size(48.dp).graphicsLayer { leave(); soften() }
            .semantics { if (!lift.open && hush() == 0f) { contentDescription = "Next ${week.days.size} days"; role = Role.Button; onClick("Show") { lift.show(true); true } } }, Alignment.Center) { Line(Sign.DOWN, light, width = 24.dp) }

        if (!week.ready && !lift.there) return@BoxWithConstraints
        // Under the edge of the screen the page is not kept up to date: nobody sees it, and the drag needs the time.
        val seen = remember { intArrayOf(hour) }; if (lift.there || preview) seen[0] = hour
        val at = seen[0]; val a = week.days[chosen]; val air = model.air(place)
        val tiles = remember(forecast, air, a, at, units) { forecast?.let { tiles(it.reading(a.at, at, model.now), air, at, a.day, units, place.lat < 0) } ?: emptyList() }
        val side = safe.asPaddingValues().let { PaddingValues(start = it.calculateStartPadding(direction), end = it.calculateEndPadding(direction), bottom = it.calculateBottomPadding()) }
        WeekPage(week.days, chosen, "${a.name} at ${hourName(at, clock24).replaceFirstChar(Char::lowercase)}", tiles, { tones }, lift, maxWidth >= 840.dp || l.wide && maxWidth >= 640.dp, side,
            Modifier.fillMaxWidth().height(with(density) { ((l.h - l.strip) * l.cell).toDp() }).graphicsLayer {
                translationY = constraints.maxHeight - lift.at * (l.h - l.strip) * l.cell
                val v = (veil() * l.blur * l.cell * .7f - .5f) / .57735f; renderEffect = if (v > .1f) BlurEffect(v, v, TileMode.Clamp) else null
            }, week.choose)
    }
}

/** What is left of the picture while the week is open, for a screen reader. Fingers are served by [dragScene]. */
@Composable
private fun Strip(lift: Lift, high: Dp) { if (lift.open) Box(Modifier.fillMaxWidth().height(high).semantics { contentDescription = "The scene"; role = Role.Button; onClick("Close the week") { lift.show(false); true } }) }

/**
 * The gear behind the name's arrow, [high] being the name's height. As the menu opens it moves out of the way of the name's pill and gets a circle of the same height.
 * The part that answers to touch, [touch], never reaches over the arrow.
 */
@Composable
internal fun Gear(high: () -> Int, veil: () -> Float, light: Color, dark: Color, sky: Color, modifier: Modifier = Modifier, news: Boolean = false, touch: Modifier = Modifier) {
    val warm = if (LocalGrey.current) light else NEWS; val rest = TO_GEAR + GEAR / 2
    Box(modifier.offset { val open = PILL_END + APART + PILL_Y - 24.dp; IntOffset((veil() * (open.toPx() + high() / 2f)).roundToInt(), (high() / 2f - 24.dp.toPx()).roundToInt()) }.size(48.dp).then(touch).drawBehind {
        val k = (veil() * 2).coerceAtMost(1f); if (k == 0f) return@drawBehind
        val at = Offset(rest.toPx() + (24.dp - rest).toPx() * veil(), size.height / 2); val r = high() / 2f + PILL_Y.toPx()
        drawCircle(dark, r, at, alpha = k); drawCircle(light, r, at, alpha = .14f * k, style = Stroke(1.dp.toPx()))
    }) {
        Box(Modifier.align(Alignment.CenterStart).offset { IntOffset(((rest - GEAR / 2).toPx() + (24.dp - rest).toPx() * veil()).roundToInt(), 0) }.size(GEAR)) {
            Line(Sign.GEAR, sky, Modifier.graphicsLayer { alpha = .55f * (1 - (veil() * 2).coerceAtMost(1f)) }, GEAR, 5f); Line(Sign.GEAR, light, width = GEAR)
            if (news) Canvas(Modifier.size(GEAR)) { val at = Offset(size.width - 1.dp.toPx(), 1.dp.toPx()); drawCircle(if (veil() > .25f) dark else sky, 6.dp.toPx(), at); drawCircle(warm, 4.dp.toPx(), at) }
        }
    }
}
private fun tonesOf(m: SceneMotion) = Tones.of(m.palette())

/** A light tick to be felt, or a [firm] one. Phones with touch feedback turned off stay still. */
internal fun View.tick(firm: Boolean = false) { performHapticFeedback(if (firm) HapticFeedbackConstants.VIRTUAL_KEY else if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CONTEXT_CLICK) }

/** What a pull does: [moved] with every move of the finger and when it leaves, [asks] when that asks for new weather. */
private class Pulled(val moved: () -> Unit, val asks: () -> Unit)

/**
 * Drags the day sideways, the week up and the picture down. With the week open a tap brings the scene back. On the bars the marker comes to the finger at once; elsewhere the finger must first move.
 * A finger that then goes up or down from the bars wanted something else after all, and the hour goes back to where it was.
 * [tick] is called at every hour the finger reaches, firmly where rain or snow begins.
 */
private fun Modifier.dragScene(motion: SceneMotion, l: SceneLayout, lift: Lift?, pulled: Pulled, hold: (Boolean) -> Unit, tick: (firm: Boolean) -> Unit) = pointerInput(l, lift) {
    val slop = 8.dp.toPx(); val arrow = l.barBase * l.cell + ((if (l.wide) ARROW_TOP_WIDE else ARROW_TOP) - 6.dp).toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false); val at = lift?.at ?: 0f // it may also begin on the name or the gear, which still answer to a tap
        if (lift != null && down.position.y > size.height - at * lift.travel) return@awaitEachGesture // the page looks after itself
        val onArrow = lift != null && at == 0f && down.position.y > arrow; val onBars = at == 0f && !onArrow && down.position.y > (l.bank - 4) * l.cell
        val speed = VelocityTracker(); val before = motion.target; var ticked = motion.nearestHour; var held = false; var lifting = false; var settled = false; val pull = motion.pull; var pulling = false; var from = 0f
        fun follow(x: Float) {
            if (!held) hold(true); held = true; motion.drag(l.hourAt(x))
            val h = motion.target.roundToInt().coerceIn(0, motion.day.last)
            if (h != ticked) { tick(motion.day.turnsWet(ticked, h)); ticked = h }
        }
        speed.addPosition(down.uptimeMillis, down.position); if (at > 0f && at < 1f) { lift?.hold(); lifting = true }
        if (onBars) follow(down.position.x)
        var y = down.position.y; var done = false
        try {
            while (true) {
                val e = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (!e.pressed) {
                    if (e.isConsumed) break // taken over, such as by a swipe back from the edge
                    if (lifting && at > 0f && (e.position - down.position).getDistance() < slop) { lift?.show(false); done = true; e.consume() } // a tap while it moves
                    else if (pulling) { done = true; if (pull.letGo()) pulled.asks() else pulled.moved(); e.consume() }
                    else if (lifting) { lift?.letGo(speed.calculateVelocity().y); done = true; e.consume() }
                    else if (held) { motion.release(speed.calculateVelocity().x / ((l.barX(1.0) - l.barX(0.0)) * l.cell)); e.consume() }
                    else if (at == 1f && !settled) lift?.show(false) // a tap on what is left of the picture
                    else if (onArrow && !settled && abs(down.position.x - size.width / 2) < 56.dp.toPx()) lift?.show(true)
                    break
                }
                speed.addPosition(e.uptimeMillis, e.position)
                if (!lifting && !settled) {
                    if (e.isConsumed && !held) break
                    val d = e.position - down.position
                    if (abs(d.y) > slop && abs(d.y) >= abs(d.x)) {
                        if (lift == null) { if (!held) break } else {
                            if (held) { motion.release(); motion.glideTo(before); held = false; hold(false) }
                            if (d.y > 0 && at == 0f && pull.free) { pulling = true; from = e.position.y - (pull.travel * l.cell).toFloat(); hold(true) } else lifting = true
                            y = e.position.y }
                    } else if (abs(d.x) <= slop && !held) continue
                    if (abs(d.x) > slop || lifting || pulling) settled = true
                }
                if (pulling) { pull.hold(((e.position.y - from) / l.cell).toDouble()); pulled.moved() } else if (lifting) { lift?.by(e.position.y - y); y = e.position.y } else follow(e.position.x)
                e.consume()
            }
        } finally { if (pulling) { if (!done) { pull.letGo(false); pulled.moved() }; hold(false) }; if (lifting && !done) lift?.letGo(0f); if (motion.dragging) motion.release(); if (held) hold(false) }
    }
}
