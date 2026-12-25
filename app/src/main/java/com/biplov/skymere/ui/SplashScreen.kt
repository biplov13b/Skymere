package com.biplov.skymere.ui

import android.graphics.Bitmap
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.biplov.skymere.R
import kotlin.math.pow

/** What Android says about its launch screen when it hands over: when its icon began to move and where that is. */
class Launch { var from by mutableStateOf<Long?>(null); var center: Offset? = null; var size = 0f }

/** The icon's canvas and the grid of its shapes, as in res/drawable/splash.xml. */
private const val CANVAS = 94f
private const val EDGE = 20f
private const val PLAYED_MS = 960f
private val ORDER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
private object Shapes { val sun = of(IconArt.SUN); val cloud = of(IconArt.CLOUD); val shade = of(IconArt.SHADE); val water = IconArt.WATER.map(::of)
    private fun of(path: String) = PathParser().parsePathString(path).toPath() }

/**
 * Takes over from Android's launch screen without a seam, plays the icon to its end on the very [first] start, and then dissolves into the scene dot by dot.
 * Later starts dissolve as soon as the scene is [ready].
 */
@Composable
fun Opening(launch: Launch, first: Boolean, grey: Boolean, ready: () -> Boolean, onGone: () -> Unit) {
    val context = LocalContext.current; val back = colorResource(if (grey) R.color.night_grey else R.color.night)
    var at by remember { mutableFloatStateOf(0f) }; var gone by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        val still = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f; val born = withFrameNanos { it } // the same clock as System.nanoTime
        while (true) {
            val now = withFrameNanos { it }; val here = (now - born) / 1e6f
            val from = launch.from ?: if (here > 500) born + 500_000_000 else continue // not every way into the app shows Android's launch screen
            at = if (still) PLAYED_MS else (now - from) / 1e6f
            if (ready() && (!first || at >= PLAYED_MS) || here > 4000) break
        }
        if (!still) { val since = withFrameNanos { it }; val takes = if (first) 480 else 300; while (gone < 16) gone = (((withFrameNanos { it }) - since) / 1e6f / takes * 16).toInt().coerceAtMost(16); withFrameNanos {} } // the last frame is an empty one, whatever comes after it
        onGone()
    }
    val dot = 8
    val holes = remember(gone) { if (gone == 0) null else Bitmap.createBitmap(IntArray(16 * dot * dot) { i -> val x = i % (4 * dot) / dot; val y = i / (4 * dot) / dot; if (ORDER[y * 4 + x] < gone) -1 else 0 }, 4 * dot, 4 * dot, Bitmap.Config.ARGB_8888).let { ShaderBrush(ImageShader(it.asImageBitmap(), TileMode.Repeated, TileMode.Repeated)) } }
    val warm = Color(if (grey) 0xFFCECECE else 0xFFFFC86B); val white = Color(if (grey) 0xFFF2F2F2 else 0xFFFFF2CE); val cool = Color(if (grey) 0xFFB8B8B8 else 0xFF86CFC2)
    Canvas(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).pointerInput(Unit) { detectTapGestures {} }.clearAndSetSemantics {}) {
        drawRect(back)
        val usual = 288.dp.toPx(); val u = (launch.size.takeIf { it > usual * .8f && it < usual * 1.2f } ?: usual) / CANVAS; val c = launch.center ?: center
        fun ease(delay: Float, takes: Float) = 1 - (1 - ((at - delay) / takes).coerceIn(0f, 1f)).pow(3)
        withTransform({ translate(c.x - (CANVAS / 2 - EDGE) * u, c.y - (CANVAS / 2 - EDGE) * u); scale(u, u, Offset.Zero) }) {
            clipRect(-EDGE, -EDGE, CANVAS, 35f) { translate(top = 22 * (1 - ease(0f, 600f))) { drawPath(Shapes.sun, warm) } }
            if (at >= 96) translate(left = -9 * (1 - ease(96f, 560f))) { drawPath(Shapes.cloud, white); drawPath(Shapes.shade, cool) }
            Shapes.water.forEachIndexed { i, p -> if (at >= 240 + 56 * i) drawPath(p, if (i < 3) white else cool) }
        }
        if (holes != null) drawRect(holes, blendMode = BlendMode.DstOut)
    }
}
