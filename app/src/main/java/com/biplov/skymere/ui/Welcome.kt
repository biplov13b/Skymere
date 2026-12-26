package com.biplov.skymere.ui

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.biplov.skymere.gl.GlPainter
import com.biplov.skymere.gl.Painter
import com.biplov.skymere.scene.SceneLayout
import com.biplov.skymere.scene.SceneMotion
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

private val GLIDE = CubicBezierEasing(.25f, .9f, .3f, 1f)
/** How long the lake has the screen to itself. */
private const val ALONE_MS = 1700L
/** A whole day on the lake takes about three quarters of a minute. */
internal const val LAKE_PACE = 24 / 44.0
/** The lake opens at dawn. */
internal const val DAWN = 5.4

/** Stands in for the graphics chip in tests. */
internal val LocalPainter = staticCompositionLocalOf<Painter?> { null }

/**
 * The page someone new sees: the lake in full, then what the app can do and where to begin slide in below it. [here] is true until the page has done its work, and it is [gone] after sliding away.
 * [again] is for a look back from the settings, where nothing has to be chosen.
 */
@Composable
fun Welcome(scene: SceneLayout?, motion: SceneMotion, here: Boolean, curtain: Boolean, again: Boolean, onLocation: () -> Unit, onSearch: () -> Unit, onSkip: () -> Unit, onGone: () -> Unit) {
    val up = remember { Animatable(0f) }; var tones by remember { mutableStateOf(Tones.of(motion.palette())) }
    LaunchedEffect(Unit) { while (true) withFrameNanos { val t = Tones.of(motion.palette()); if (t != tones) tones = t } }
    LaunchedEffect(here, curtain) { if (curtain) return@LaunchedEffect
        if (here) { if (up.value == 0f) delay(if (again) 700 else ALONE_MS); up.animateTo(1f, tween(750, easing = GLIDE)) } else { up.animateTo(0f, tween(520, easing = GLIDE)); onGone() } }
    BackHandler(here && again, onSkip)
    if (scene == null) return
    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures {} }.then(if (here) Modifier else Modifier.clearAndSetSemantics {})) {
        val side = scene.wide; val low = maxHeight < 560.dp; val wide = if (!side) maxWidth else if (low) maxWidth * .62f else minOf(520.dp, maxWidth * .5f)
        val strip = with(LocalDensity.current) { (scene.strip * scene.cell).toDp() }; val safe = WindowInsets.safeDrawing.asPaddingValues(); val top = safe.calculateTopPadding()
        LaunchedEffect(side) { snapshotFlow { up.value }.collect { motion.rise = if (side) 0f else it } }
        val shown by animateFloatAsState(if (here) 1f else 0f, tween(260), label = "title")
        val edge = Shadow(tones.dark, blurRadius = with(LocalDensity.current) { 7.dp.toPx() })
        Column(Modifier.padding(start = safe.calculateStartPadding(LayoutDirection.Ltr) + 28.dp, top = top + 12.dp, end = 20.dp).graphicsLayer { alpha = shown; if (side) translationX = up.value * wide.toPx() else translationY = -up.value * 8.dp.toPx() }) {
            BasicText("Skymere", Modifier.semantics { heading() }, TextStyle(tones.light, 46.sp, FontWeight.Medium, fontFamily = Sans, letterSpacing = (-.4).sp, lineHeight = 50.sp, shadow = edge), maxLines = 1)
            BasicText("The day's weather over a little lake.", Modifier.padding(top = 4.dp).graphicsLayer { if (!side) alpha = 1 - (up.value * 2).coerceAtMost(1f) }, TextStyle(tones.light, 19.sp, fontFamily = Sans, lineHeight = 25.sp, shadow = edge))
        }
        val tall = if (side) maxHeight else maxHeight - strip
        Box(Modifier.align(if (side) Alignment.CenterStart else Alignment.BottomCenter).width(wide).heightIn(tall, if (side) maxHeight else maxHeight - top - 72.dp)
            .graphicsLayer { if (side) translationX = (up.value - 1) * size.width else translationY = (1 - up.value) * size.height }.drawBehind { drawRect(tones.dark) }.verticalScroll(rememberScrollState()), Alignment.Center) {
            Moves(tall, side && low, { tones }, up.value == 1f && here, Modifier.widthIn(max = 560.dp).padding(start = if (side) safe.calculateStartPadding(LayoutDirection.Ltr) else 0.dp, top = if (side) top else 0.dp, bottom = safe.calculateBottomPadding())) {
                if (again) Wide("Got it", { tones }, 2, onSkip) else { Wide("Use my location", { tones }, 2, onLocation); Wide("Search for a city", { tones }, 1, onSearch); Wide("Skip, make a good guess", { tones }, 0, onSkip) }
            }
        }
    }
}

/** A wide button, from 2 for the one that stands out to 0 for plain words. */
@Composable
private fun Wide(text: String, tones: () -> Tones, weight: Int, onClick: () -> Unit) =
    Box(Modifier.fillMaxWidth().clip(CircleShape).drawBehind { val t = tones(); if (weight > 0) drawRect(if (weight == 2) t.light else t.mix(t.light, t.dark, .14f)) }.clickable(role = Role.Button, onClick = onClick).heightIn(min = if (weight > 0) 56.dp else 48.dp).padding(horizontal = 20.dp, vertical = 8.dp), Alignment.Center) {
        Words(text, if (weight > 0) 18.sp else 16.sp, weight = FontWeight.Medium, align = TextAlign.Center, lines = 2) { val t = tones(); if (weight == 2) t.dark else if (weight == 1) t.light else t.mix(t.light, t.soft, .4f) } }

/** Lies half see-through over the small phones at one side and turns to the one before, or to the [next]. */
@Composable
private fun Turn(next: Boolean, tones: () -> Tones, modifier: Modifier, onClick: () -> Unit) =
    Box(modifier.zIndex(2f).padding(horizontal = 10.dp).size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = if (next) "Next" else "Previous" }.drawBehind {
        val t = tones(); drawCircle(t.dark, alpha = .5f); drawCircle(t.light, size.minDimension / 2 - .75.dp.toPx(), alpha = .34f, style = Stroke(1.5.dp.toPx()))
        val x = 3.4f.dp.toPx() * if (next) 1 else -1; val y = 7.dp.toPx(); val pen = 2.6f.dp.toPx(); val tip = Offset(center.x + x * 1.25f, center.y); for (s in intArrayOf(-1, 1)) drawLine(t.light, Offset(center.x - x * .85f, center.y + s * y), tip, pen, StrokeCap.Round)
    })

/** The small phones, what the one in the middle shows, and the [choices] below. They take the height that is left, [tall] in all when that is enough. */
@Composable
private fun Moves(tall: Dp, row: Boolean, tones: () -> Tones, playing: Boolean, modifier: Modifier, choices: @Composable ColumnScope.() -> Unit) {
    val scope = rememberCoroutineScope(); val minis = remember { listOf(DayMini(), WeekMini { Lift(scope, it, true) }, CityMini(), WallpaperMini(), GreyMini()).onEach { it.rest() } }
    var count by remember { mutableIntStateOf(0) }; val lit = count.mod(minis.size); val turn = remember { Animatable(0f) }
    LaunchedEffect(count) { turn.animateTo(count.toFloat(), tween(500, easing = CubicBezierEasing(.3f, .9f, .3f, 1f))) }
    val context = LocalContext.current; val still = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val given = LocalPainter.current; val inspected = LocalInspectionMode.current; val painter = remember { given ?: if (inspected) null else GlPainter(context.applicationContext) }
    DisposableEffect(Unit) { onDispose { painter?.close() } }
    val sized = minis.all { it.layout != null }
    if (sized) LaunchedEffect(lit, minis.map { it.layout }) {
        for (p in listOf(minis[lit]) + minis) if (p !== minis[lit] || p.picture == null) { p.rest(); p.paint(painter, 0.0) } // the others wait in their first pose
        if (!still) { var last = withFrameNanos { it }; while (true) { val now = withFrameNanos { it }; if (now - last < 30_000_000) continue; minis[lit].paint(painter, ((now - last) / 1e9).coerceAtMost(.25)); last = now } }
    }
    if (sized && playing && !still) LaunchedEffect(count) { delay(500); val p = minis[lit]; try { p.play(scope) } finally { p.rest() }; count++ }

    val stage = @Composable {
        BoxWithConstraints(Modifier.pointerInput(Unit) { var far = 0f; detectHorizontalDragGestures({ far = 0f }, { if (abs(far) > 36.dp.toPx()) count += if (far < 0) 1 else -1 }) { e, d -> e.consume(); far += d } }, Alignment.Center) {
            val h = constraints.maxHeight; val w = (h * 411f / 914).roundToInt(); val gap = w * .89f + 19.5f * LocalDensity.current.density
            if (w > 0) minis.forEachIndexed { i, p ->
                /** How far from the middle, going round. */
                fun away(): Float { val n = minis.size; val d = i - turn.value + n / 2f; return d - floor(d / n) * n - n / 2f }
                Box(Modifier.zIndex(if (i == lit) 1f else 0f).graphicsLayer { val d = away(); val n = abs(d).coerceAtMost(1f); translationX = d * gap; scaleX = 1 - .22f * n; scaleY = scaleX; alpha = (if (row) 1 - abs(d) * 1.5f else 2 - abs(d) * 1.1f).coerceIn(0f, 1f) } // beside the buttons there is room for one
                    .drawBehind { val pen = 4.dp.toPx(); val r = CornerRadius(w * .115f + pen); for (k in 3 downTo 1) drawRoundRect(Color.Black.copy(alpha = .07f), Offset(-pen - k * 4.dp.toPx(), -pen), Size(size.width + 2 * pen + k * 8.dp.toPx(), size.height + 2 * pen + k * 6.dp.toPx()), CornerRadius(r.x + k * 4.dp.toPx()))
                        drawRoundRect(tones().let { it.mix(Color.Black, it.dark, .45f) }, Offset(-pen / 2, -pen / 2), Size(size.width + pen, size.height + pen), CornerRadius(r.x - pen / 2), style = Stroke(pen)) }
                    .clearAndSetSemantics { if (i == lit) { contentDescription = "${p.title}. ${p.says}"; customActions = listOf(CustomAccessibilityAction("Next") { count++; true }, CustomAccessibilityAction("Previous") { count--; true }) } }) {
                    CompositionLocalProvider(LocalGrey provides (p is GreyMini)) { MiniPhone(p, w, h) }
                    // Lies over the small phone, so that nothing in it can be pressed, and dims it while it waits.
                    Box(Modifier.matchParentSize().graphicsLayer { alpha = abs(away()).coerceAtMost(1f) * .38f }.drawBehind { drawRoundRect(tones().dark, cornerRadius = CornerRadius(w * .115f)) })
                    Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { val d = away().roundToInt(); if (d != 0) count += d } })
                }
            }
            Turn(false, tones, Modifier.align(Alignment.CenterStart)) { count-- }; Turn(true, tones, Modifier.align(Alignment.CenterEnd)) { count++ }
        }
    }
    val words = @Composable {
        Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp), Alignment.TopCenter) { minis.forEachIndexed { i, p ->
            val k by animateFloatAsState(if (i == lit) 1f else 0f, tween(260), label = "words")
            Column(Modifier.graphicsLayer { alpha = k }.clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) { // the small phone speaks for them
                Words(p.title, 22.sp, weight = FontWeight.Medium, align = TextAlign.Center, lines = 2) { tones().light }
                Words(p.says, 16.sp, Modifier.padding(top = 3.dp), align = TextAlign.Center, lines = 3) { tones().let { it.mix(it.light, it.soft, .6f) } }
            } } }
    }
    val buttons = @Composable { Column(Modifier.widthIn(max = 420.dp).padding(horizontal = if (row) 14.dp else 28.dp), Arrangement.spacedBy(8.dp), content = choices) }
    Layout({ stage(); words(); buttons() }, modifier) { (a, b, c), space ->
        val gap = 14.dp.roundToPx(); val w = space.maxWidth; val room = tall.roundToPx() - 2 * gap
        val right = if (row) 262.dp.roundToPx() else w; val left = if (row) w - right else w
        val q = c.measure(Constraints(maxWidth = right)); val t = b.measure(Constraints(maxWidth = left))
        val high = (minOf(room, space.maxHeight) - t.height - gap - if (row) 0 else q.height + gap).coerceIn(if (row) 150.dp.roundToPx() else 170.dp.roundToPx(), 420.dp.roundToPx())
        val s = a.measure(Constraints.fixed(left, high)); val part = high + gap + t.height; val all = 2 * gap + if (row) maxOf(part, q.height) else part + gap + q.height
        layout(w, all) { s.place(0, gap); t.place(0, gap + high + gap); if (row) q.place(left, (all - q.height) / 2) else q.place((w - q.width) / 2, gap + part + gap) }
    }
}
