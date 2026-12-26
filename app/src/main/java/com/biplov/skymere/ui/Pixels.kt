package com.biplov.skymere.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.biplov.skymere.scene.Sky
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Small drawings, one letter a pixel: # in the first colour, o in the second. */
private val SUN = listOf("......#......", ".#....#....#.", "..#.......#..", "....#####....", "...#######...", "...#######...", "##.#######.##", "...#######...", "...#######...", "....#####....", "..#.......#..", ".#....#....#.", "......#......")
private val MOON = listOf(".............", ".....###.....", "...####......", "..####.......", "..###........", ".####........", ".####........", ".#####.....#.", "..#####...##.", "..##########.", "...########..", ".....####....", ".............")
private val CLOUD = listOf(".............", ".............", "......###....", "....######...", "...########..", ".##########..", "#############", "#############", "#############", ".ooooooooooo.", ".............", ".............", ".............")
private val PARTLY = listOf("...o.........", ".o...o.......", "...ooo.o.....", "..ooooo......", "o.ooo####....", "..oo######...", "..o########..", ".##########..", "#############", "#############", ".###########.", ".............", ".............")
private val RAINY = listOf("......###....", "....######...", "...########..", ".##########..", "#############", "#############", ".###########.", ".............", "..o...o...o..", "..o...o...o..", ".o...o...o...", ".o...o...o...", ".............")
private val STORMY = listOf("......###....", "....######...", "...########..", ".##########..", "#############", "#############", ".###########.", "......oo.....", ".....oo......", "....ooooo....", "......oo.....", ".....oo......", ".....o.......")
private val SNOWY = listOf("......###....", "....######...", "...########..", ".##########..", "#############", "#############", ".###########.", ".............", "..o.....o....", ".....o.....o.", "..o.....o....", ".....o.....o.", ".............")
private val FOGGY = listOf(".............", "..#########..", ".............", "#########.oo.", ".............", ".oo.#########", ".............", "##########...", ".............", "..ooo.######.", ".............", "...########..", ".............")
private val WINDY = listOf(".............", ".......###...", "......#...#..", "..........#..", "##########...", ".............", "ooooooooooo..", "...........o.", ".........oo..", ".............", "#######......", ".......#.....", ".....##......")

internal fun weatherIcon(sky: Sky, night: Boolean): List<String> = when (sky) {
    Sky.CLEAR -> if (night) MOON else SUN
    Sky.PARTLY_CLOUDY -> if (night) CLOUD else PARTLY
    Sky.CLOUDY -> CLOUD
    Sky.RAIN -> RAINY
    Sky.STORM -> STORMY
    Sky.SNOW -> SNOWY
    Sky.WIND -> WINDY
    Sky.FOG -> FOGGY
}

/** Draws one of the above, [dot] wide per pixel. */
@Composable
internal fun Pixels(art: List<String>, first: Color, second: Color, modifier: Modifier = Modifier, dot: Dp = 2.dp) = Pixels(art, { first }, { second }, modifier, dot)

/** The same with colours that are looked up while drawing. */
@Composable
internal fun Pixels(art: List<String>, firstInk: () -> Color, secondInk: () -> Color, modifier: Modifier = Modifier, dot: Dp = 2.dp) = Canvas(modifier.size(dot * art[0].length, dot * art.size)) {
    val s = size.width / art[0].length; val first = firstInk(); val second = secondInk()
    art.forEachIndexed { y, row -> var x = 0; while (x < row.length) { val c = row[x]; var n = 1; while (x + n < row.length && row[x + n] == c) n++; if (c != '.') drawRect(if (c == '#') first else second, Offset(x * s, y * s), Size(n * s + .5f, s + .5f)); x += n } }
}

/** The signs on controls. These are smooth on purpose: pixels are for the weather and the scene, not for the things people press. */
internal enum class Sign { DOWN, TICK, SEARCH, CROSS, GRIP, PIN, GEAR, BACK, NEXT, MAIL, CUP, OUT, CODE, LOAD, GITHUB, PLAY, PLUS, STAR }
/** The warm dot and heart, the only colour here that is not the scene's. */
internal val NEWS = Color(0xFFFB7185)
/** True while the app is shown in black and white. */
internal val LocalGrey = staticCompositionLocalOf { false }
private val CAT by lazy { PathParser().parsePathString("M12 2C6.477 2 2 6.484 2 12.017C2 16.442 4.865 20.197 8.839 21.522C9.339 21.614 9.521 21.305 9.521 21.041C9.521 20.805 9.512 20.024 9.508 19.167C6.726 19.771 6.139 17.988 6.139 17.988C5.684 16.832 5.029 16.524 5.029 16.524C4.121 15.903 5.098 15.915 5.098 15.915C6.101 15.986 6.629 16.946 6.629 16.946C7.521 18.474 8.969 18.032 9.54 17.777C9.631 17.13 9.889 16.688 10.175 16.438C7.955 16.185 5.62 15.327 5.62 11.493C5.62 10.4 6.01 9.507 6.649 8.807C6.546 8.554 6.203 7.535 6.747 6.157C6.747 6.157 7.586 5.888 9.497 7.184C10.295 6.962 11.15 6.851 12 6.847C12.85 6.851 13.705 6.962 14.505 7.184C16.414 5.888 17.251 6.157 17.251 6.157C17.797 7.535 17.454 8.554 17.351 8.807C17.991 9.507 18.38 10.4 18.38 11.493C18.38 15.337 16.041 16.182 13.813 16.43C14.172 16.741 14.492 17.353 14.492 18.29C14.492 19.633 14.48 20.716 14.48 21.041C14.48 21.309 14.66 21.62 15.167 21.52C19.138 20.192 22 16.44 22 12.017C22 6.484 17.522 2 12 2Z").toPath() }
private val HEART by lazy { PathParser().parsePathString("M8.6 13.4C5.2 11.2 5.4 8.2 7.2 8.2C8 8.2 8.6 8.9 8.6 9.4C8.6 8.9 9.2 8.2 10 8.2C11.8 8.2 12 11.2 8.6 13.4Z").toPath() }
/** A wheel with eight soft teeth. */
private val WHEEL by lazy { Path().apply {
    fun at(turn: Double, r: Double) = Offset((10 + r * sin(turn * PI / 180)).toFloat(), (10 - r * cos(turn * PI / 180)).toFloat())
    for (k in 0 until 8) for ((d, r) in listOf(-13.0 to 6.3, -8.5 to 8.4, 8.5 to 8.4, 13.0 to 6.3)) at(k * 45 + d, r).let { if (k == 0 && d == -13.0) moveTo(it.x, it.y) else lineTo(it.x, it.y) }; close() } }

@Composable
internal fun Line(sign: Sign, color: Color, modifier: Modifier = Modifier, width: Dp = 20.dp, pen: Float = 2f) { val warm = if (LocalGrey.current) color else NEWS; Canvas(modifier.size(width)) {
    val u = size.width / 20; @Suppress("NAME_SHADOWING") val pen = Stroke(pen * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun path(vararg p: Float) = drawPath(Path().apply { moveTo(p[0] * u, p[1] * u); for (i in 2 until p.size step 2) lineTo(p[i] * u, p[i + 1] * u) }, color, style = pen)
    when (sign) {
        Sign.DOWN -> path(5f, 7.5f, 10f, 12.5f, 15f, 7.5f)
        Sign.TICK -> path(4.5f, 10.5f, 8.5f, 14.5f, 16f, 5.5f)
        Sign.SEARCH -> { drawCircle(color, 5.5f * u, Offset(9 * u, 9 * u), style = pen); path(13.2f, 13.2f, 17f, 17f) }
        Sign.PLUS -> { path(10f, 3.5f, 10f, 16.5f); path(3.5f, 10f, 16.5f, 10f) }
        Sign.CROSS -> { path(5f, 5f, 15f, 15f); path(15f, 5f, 5f, 15f) }
        Sign.GRIP -> { path(3f, 7f, 17f, 7f); path(3f, 13f, 17f, 13f) }
        Sign.BACK -> path(12.5f, 4.5f, 7f, 10f, 12.5f, 15.5f)
        Sign.NEXT -> path(7.5f, 5f, 12.5f, 10f, 7.5f, 15f)
        Sign.GEAR -> { scale(u, u, Offset.Zero) { drawPath(WHEEL, color, style = Stroke(pen.width / u * .9f, join = StrokeJoin.Round)) }; drawCircle(color, 2.7f * u, Offset(10 * u, 10 * u), style = pen) }
        Sign.MAIL -> { drawRoundRect(color, Offset(2.5f * u, 4.5f * u), Size(15 * u, 11.5f * u), CornerRadius(2.5f * u), style = pen); path(3.5f, 6f, 10f, 11f, 16.5f, 6f) }
        Sign.CUP -> {
            drawPath(Path().apply { moveTo(2.8f * u, 5 * u); lineTo(14.4f * u, 5 * u); lineTo(14.4f * u, 11.4f * u); cubicTo(14.4f * u, 15.2f * u, 11.6f * u, 16.8f * u, 8.6f * u, 16.8f * u); cubicTo(5.6f * u, 16.8f * u, 2.8f * u, 15.2f * u, 2.8f * u, 11.4f * u); close()
                moveTo(14.4f * u, 6.6f * u); cubicTo(18.6f * u, 6.6f * u, 18.6f * u, 12.4f * u, 14.2f * u, 12.4f * u) }, color, style = pen)
            scale(u, u, Offset.Zero) { drawPath(HEART, warm) }
        }
        Sign.OUT -> { path(8f, 4.5f, 4.5f, 4.5f, 4.5f, 15.5f, 15.5f, 15.5f, 15.5f, 12f); path(11.5f, 3.5f, 16.5f, 3.5f, 16.5f, 8.5f); path(16.5f, 3.5f, 9.5f, 10.5f) }
        Sign.CODE -> { path(6f, 5.5f, 1.8f, 10f, 6f, 14.5f); path(14f, 5.5f, 18.2f, 10f, 14f, 14.5f); path(11.5f, 4f, 8.5f, 16f) }
        Sign.LOAD -> { path(10f, 3f, 10f, 12.5f); path(6f, 8.7f, 10f, 12.7f, 14f, 8.7f); path(4f, 16.8f, 16f, 16.8f) }
        Sign.PLAY -> { drawCircle(color, 8f * u, Offset(10 * u, 10 * u), style = pen); path(8.3f, 6.8f, 13.2f, 10f, 8.3f, 13.2f, 8.3f, 6.8f) }
        Sign.STAR -> drawPath(Path().apply { moveTo(10 * u, 2.4f * u); for ((x, y) in listOf(17.6f to 10f, 10f to 17.6f, 2.4f to 10f, 10f to 2.4f)) quadraticTo(10 * u, 10 * u, x * u, y * u); close() }, color, style = pen)
        Sign.GITHUB -> scale(u * 20 / 24, u * 20 / 24, Offset.Zero) { drawPath(CAT, color) }
        Sign.PIN -> {
            drawPath(Path().apply { moveTo(10 * u, 18 * u); cubicTo(6 * u, 13.5f * u, 4 * u, 11 * u, 4 * u, 8 * u); cubicTo(4 * u, 0f, 16 * u, 0f, 16 * u, 8 * u); cubicTo(16 * u, 11 * u, 14 * u, 13.5f * u, 10 * u, 18 * u); close() }, color, style = pen)
            drawCircle(color, 2 * u, Offset(10 * u, 8 * u))
        }
    }
} }
