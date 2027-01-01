package com.biplov.skymere.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.biplov.skymere.art.landmarkX
import com.biplov.skymere.gl.GlPainter
import com.biplov.skymere.gl.Painter
import com.biplov.skymere.scene.Insets
import com.biplov.skymere.scene.SceneLayout
import com.biplov.skymere.scene.SceneMotion
import com.biplov.skymere.scene.ScenePlace
import kotlin.math.floor
import kotlin.math.roundToInt

/** A phone in small, one pixel for each cell. */
internal val SMALL = SceneLayout.wallpaper(276, 614, .66f, Insets())
private val TILE = RoundedCornerShape(15.dp)

/** Fills this with at least [rows] rows of a [picture] of [SMALL], with column [x] in the middle and the waterline at [level]. */
internal fun DrawScope.cut(picture: Bitmap, x: Double, rows: Float, level: Float) {
    val l = SMALL; val zoom = (size.height / rows).let { if (it >= 2) floor(it) else it }.coerceAtLeast(size.width / l.w); val wide = (l.w * zoom).roundToInt()
    val left = (size.width / 2 - x * zoom).toFloat().coerceIn(size.width - wide, 0f); val top = size.height * level - l.horizon * zoom
    drawImage(picture.asImageBitmap(), dstOffset = IntOffset(left.roundToInt(), top.roundToInt()), dstSize = IntSize(wide, (l.h * zoom).roundToInt()), filterQuality = FilterQuality.None)
}

/** A painter for as long as this is on the screen. */
@Composable
internal fun rememberPainter(): Painter? {
    val context = LocalContext.current; val given = LocalPainter.current; val inspected = LocalInspectionMode.current; val painter = remember { given ?: if (inspected) null else GlPainter(context.applicationContext) }
    DisposableEffect(Unit) { onDispose { painter?.close() } }
    return painter
}

private val Inks4.card get() = lerp(dark, mid, .5f)
/** A card that comes up over the bars while [k] runs from 0 to 1. */
@Composable
internal fun BoxScope.LowCard(inks: Inks4, k: () -> Float, pad: Dp = 18.dp, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp).graphicsLayer { translationY = (1 - k()) * size.height * 1.15f; alpha = (k() * 3).coerceIn(0f, 1f) }
        .widthIn(max = 480.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(inks.card).verticalScroll(rememberScrollState()).padding(pad), content = content)

/** One small picture for each of a city's [scenes], of which number [at] is chosen. On a [low] screen they take less room. */
@Composable
internal fun Tiles(scenes: List<ScenePlace>, at: Int, hour: Double, grey: Boolean, inks: Inks4, painter: Painter?, modifier: Modifier, low: Boolean = false, onPick: (Int) -> Unit) {
    val pictures = remember { mutableStateListOf<Bitmap?>().apply { repeat(scenes.size) { add(null) } } }
    if (painter != null) LaunchedEffect(scenes, grey) { for ((i, p) in scenes.withIndex()) painter.paint(SMALL, SceneMotion(p, hour).apply { calm = true; still = true; this.grey = grey })?.let { pictures[i] = it.bitmap } }
    Row(modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(9.dp)) {
        for ((i, p) in scenes.withIndex()) {
            val on = i == at; val x = remember(p) { landmarkX(SMALL, p.seed, p.look) }
            Canvas(Modifier.weight(1f).then(if (low) Modifier.height(72.dp) else Modifier.aspectRatio(78f / 96)).clip(TILE).background(inks.dark).selectable(on, role = Role.RadioButton) { onPick(i) }
                .semantics { contentDescription = "Scene ${i + 1} of ${scenes.size}" }.border(if (on) 3.dp else 1.dp, inks.light.copy(alpha = if (on) 1f else .2f), TILE)) { pictures.getOrNull(i)?.let { cut(it, x, 124f, .82f) } } // enough rows for the tallest landmark on a hill
        }
    }
}

/**
 * A card over the bars with one small picture for each of the city's [scenes]. The big scene behind it shows the one tapped, number [at], right away.
 * [k] runs from 0 to 1 as the card comes up. On a [low] screen it takes less room.
 */
@Composable
internal fun BoxScope.ChangeScene(scenes: List<ScenePlace>, at: Int, hour: Double, grey: Boolean, inks: Inks4, low: Boolean, k: () -> Float, onPick: (Int) -> Unit, onDone: () -> Unit) {
    val painter = rememberPainter()
    LowCard(inks, k, if (low) 14.dp else 18.dp) { Choice(scenes, at, hour, grey, inks, painter, low, onPick = onPick, onDone = onDone) }
}
/** What stands on that card. */
@Composable
internal fun ColumnScope.Choice(scenes: List<ScenePlace>, at: Int, hour: Double, grey: Boolean, inks: Inks4, painter: Painter?, low: Boolean = false, tiles: Modifier = Modifier, onPick: (Int) -> Unit, onDone: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Say("Change scene", 20.sp, inks.light, Modifier.weight(1f).semantics { heading() }, strong = true); Say("${at + 1} of ${scenes.size}", 14.sp, inks.quiet, Modifier.clearAndSetSemantics {}) // the pictures say it themselves
        if (low) Fill("Done", inks, Modifier.padding(start = 16.dp), onDone)
    }
    Tiles(scenes, at, hour, grey, inks, painter, Modifier.padding(top = 12.dp, bottom = if (low) 0.dp else 16.dp).then(tiles), low, onPick)
    if (!low) Fill("Done", inks, Modifier.fillMaxWidth(), onDone)
}
