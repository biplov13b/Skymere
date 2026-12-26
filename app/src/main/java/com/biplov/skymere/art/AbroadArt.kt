package com.biplov.skymere.art

import com.biplov.skymere.art.Accent.GOLD
import com.biplov.skymere.art.Accent.GREEN
import com.biplov.skymere.art.Accent.PINK
import com.biplov.skymere.art.Accent.RED
import com.biplov.skymere.art.Mat.LANDMARK
import com.biplov.skymere.art.Mat.ROOF
import com.biplov.skymere.art.Mat.SHORE
import com.biplov.skymere.art.Mat.TREE
import com.biplov.skymere.art.Mat.WINDOW
import com.biplov.skymere.art.Mat.WIRE
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** How people build in other parts of the world: houses first, then the larger things. */

private fun Brush.pane(x: Double, y: Double, wide: Double = 1.8, high: Double = 2.4) = box(x, y, wide, high, if (r.next() < .76) WINDOW else ROOF, .3)
private fun <T> Brush.one(vararg a: T) = a[(r.next() * a.size).toInt()]

/** North America and Australia: boarded walls, a gable to the front, a porch and a chimney. */
internal fun Brush.porchHouse(x: Double, y: Double, wide: Double) {
    val w = wide * 1.12; val h = w * .4; val hue = one(0.0, 0.0, GOLD, GREEN, RED); val wall = if (hue == RED) .62 else .92; val up = w * .28
    box(x + w * .24, y + h + up * .5, 2.2, up * .9, LANDMARK, .6, RED)
    box(x - w / 2, y, w, h, LANDMARK, hue) { a, c -> (if (a > x + w * .3) wall * .6 else wall) - if ((c * u).toInt() % 3 == 0) .13 else 0.0 }
    poly(x - w * .56 at y + h - .6, x + w * .56 at y + h - .6, x + w * .42 at y + h + up, x - w * .42 at y + h + up, m = ROOF) { a, c -> if (c > y + h + up - 1) .8 else if (a > x + w * .3) .0 else .36 }
    val g = x - w * .2; poly(g - w * .22 at y + h - .8, g + w * .22 at y + h - .8, g at y + h + up * .98, m = LANDMARK, t = wall, n = hue); for (q in SIDES) line(g + q * w * .26, y + h - 1.4, g, y + h + up * 1.08, LANDMARK, 1.0); pane(g - .9, y + h + 1.0)
    box(x - 1.0 + w * .16, y, 2.4, 4.6, ROOF, .1); pane(g - w * .12, y + 2.4, 2.0, 3.0); pane(g + w * .06, y + 2.4, 2.0, 3.0); pane(x + w * .34, y + 2.4)
    poly(x + w * .02 at y + h * .74, x + w * .56 at y + h * .74, x + w * .5 at y + h * .96, x + w * .06 at y + h * .96, m = ROOF, t = .5); for (i in 0..2) line(x + w * (.05 + i * .24), y, x + w * (.05 + i * .24), y + h * .74, LANDMARK, 1.0)
}

/** A roof whose corners turn up. */
private fun Brush.eaves(x: Double, y: Double, half: Double, high: Double, lift: Double = 2.4, m: Int = ROOF, n: Double = 0.0) {
    var a = -half; while (a <= half) { val e = abs(a) / half; val low = y + lift * e.pow(4); val top = max(low + 1.3, y + high * (1 - e.pow(1.5) * 1.02) + lift * .2); var c = low
        while (c <= top) { at(x + a, c, m, if (c < low + 1) .86 else if (c > top - 1) .62 else (if (stripe(a + 90, .55)) .06 else .34) + (if (m == ROOF) 0.0 else .3) - if (a > half * .4) .06 else 0.0, n); c += 1 / u }; a += 1 / u }
    line(x - half * .4, y + high + lift * .2, x + half * .4, y + high + lift * .2, m, .9, n)
}

/** Japan, China and Korea: pale walls between dark posts under wide tiled roofs. */
internal fun Brush.eavesHouse(x: Double, y: Double, wide: Double) {
    val w = wide * .98; val two = r.next() < .4; val posts = if (r.next() < .3) RED else 0.0; val h = 5.6
    fun wall(c: Double, half: Double, high: Double) { box(x - half, c, half * 2, high, LANDMARK) { a, _ -> if (a > x + half * .5) .6 else .95 }; var a = -half; while (a <= half + .1) { line(x + a, c, x + a, c + high, if (posts == RED) LANDMARK else ROOF, if (posts == RED) .6 else .1, posts); a += half * .5 }; for (i in listOf(-.74, .28)) pane(x + i * half, c + 1.4, half * .42, 2.6) }
    wall(y, w * .42, h); eaves(x, y + h - .4, w * .64, w * .24)
    if (two) { wall(y + h + w * .14, w * .28, 4.4); eaves(x, y + h + w * .14 + 4.0, w * .44, w * .2) }
}

/** The Netherlands, Belgium and Denmark: narrow brick houses in a row, each with its own gable. */
internal fun Brush.canalHouse(x: Double, y: Double, wide: Double) {
    val n = if (wide > 17) 3 else 2; val q = wide * 1.16 / n
    for (i in 0 until n) { val a0 = x - wide * .58 + i * q; val c = a0 + q / 2; val h = 13 + r.next() * 7; val hue = one(RED, RED, RED, GOLD, GOLD, GREEN, 0.0); val wall = when (hue) { RED -> .5; 0.0 -> .34; GREEN -> .4; else -> .72 }
        box(a0, y, q - .5, h, LANDMARK, hue) { a, _ -> if (a > a0 + q * .74) wall * .62 else wall }; box(c - .9, y, 2, 3.6, ROOF, .0)
        var j = 4.8; while (j < h - 1) { for (k in SIDES) { pane(c + k * q * .22 - .9, y + j, 1.8, 2.8); box(c + k * q * .22 - 1.1, y + j - .9, 2.2, .8, LANDMARK, 1.0) }; j += 5.4 }
        if (r.next() < .5) for (k in 0..3) { box(a0 + k * q * .13, y + h + k * 1.7, q - .5 - k * q * .26, 1.8, LANDMARK, wall, hue); for (s in SIDES) box(c + s * (q * .5 - k * q * .13) - .8, y + h + k * 1.7 + 1.1, 1.6, .8, LANDMARK, 1.0) }
        else { poly(a0 at y + h, a0 + q - .5 at y + h, c + 1.6 at y + h + 4.6, c + 1.6 at y + h + 6.6, c - 1.6 at y + h + 6.6, c - 1.6 at y + h + 4.6, m = LANDMARK, t = wall, n = hue); line(a0, y + h, c - 1.6, y + h + 4.6, LANDMARK, 1.0); line(a0 + q - .5, y + h, c + 1.6, y + h + 4.6, LANDMARK, 1.0); box(c - 2, y + h + 6.2, 4, 1, LANDMARK, 1.0) }
        pane(c - .7, y + h + 1.4, 1.5, 2.0) }
}

/** Central Europe: dark beams across pale walls, a steep red roof with the gable to the street. */
internal fun Brush.timberedHouse(x: Double, y: Double, wide: Double) {
    val w = wide * .86; val h = w * .5; val up = w * .66; val hue = one(0.0, 0.0, GOLD, GOLD, PINK)
    box(x - w / 2, y, w, h, LANDMARK, hue) { a, _ -> if (a > x + w * .3) .62 else .94 }; poly(x - w * .5 at y + h, x + w * .5 at y + h, x at y + h + up, m = LANDMARK, n = hue) { a, _ -> if (a > x + w * .16) .6 else .94 }
    for (c in listOf(0.0, .5, 1.0)) line(x - w / 2, y + h * c, x + w / 2, y + h * c, ROOF, .1); line(x - w * .27, y + h + up * .44, x + w * .27, y + h + up * .44, ROOF, .1)
    for (i in -2..2) line(x + i * w * .25, y, x + i * w * .25, y + h + if (abs(i) == 2) 0.0 else up * (1 - abs(i) * .5) * .8, ROOF, .1); for (q in SIDES) line(x + q * w * .5, y + h * .5, x + q * w * .25, y + h, ROOF, .1)
    for (q in SIDES) { pane(x + q * w * .125 - .8, y + h * .58, 1.6, 2.2); pane(x + q * w * .375 - .8, y + h * .12); box(x + q * w * .375 - 1.2, y + h * .12 - .8, 2.6, .8, LANDMARK, .8, if (r.next() < .5) RED else GREEN) }; pane(x - .8, y + h + up * .14)
    for (q in SIDES) for (k in 0..rnd(1.6 * u)) line(x + q * (w * .6 + k / u * .3), y + h - 1.4 + k / u * .8, x, y + h + up + k / u + .4, LANDMARK, if (q > 0) .4 else .66, RED)
}

/** Around the Mediterranean: tall plastered fronts with shutters under shallow terracotta roofs. */
internal fun Brush.shutterHouse(x: Double, y: Double, wide: Double) {
    val w = wide * .78; val h = 9 + r.next() * 8; val hue = one(GOLD, GOLD, PINK, RED, 0.0); val wall = if (hue == RED) .74 else .92; val blind = one(GREEN, GREEN, 0.0)
    box(x - w / 2, y, w, h, LANDMARK, hue) { a, _ -> if (a > x + w * .28) wall * .62 else wall }; box(x - 1.2, y, 2.4, 4, ROOF, .1); disc(x, y + 4, 1.2, 1.2, ROOF, .1, 0.0, true)
    var j = 5.8; while (j < h - 2.4) { for (q in SIDES) { val c = x + q * w * .26; pane(c - .8, y + j, 1.6, 2.8); for (s in SIDES) box(c + s * 1.5 - .5, y + j - .2, 1.1, 3.2, LANDMARK, .34, blind) }; j += 5 }
    poly(x - w * .6 at y + h - .4, x + w * .6 at y + h - .4, x + w * .3 at y + h + w * .22, x - w * .3 at y + h + w * .22, m = LANDMARK, n = RED) { a, c -> (if (c < y + h + .6) .9 else if (stripe(a + 90, .6)) .46 else .7) - if (a > x + w * .3) .2 else 0.0 }
    if (r.next() < .3) cypressTree(x + w * .72, y, 11 + r.next() * 5)
}
private fun Brush.cypressTree(x: Double, y: Double, s: Double) = disc(x, y + s * .5, s * .12, s * .5, TREE) { i, _ -> max(0.0, .3 - i * .3 + (r.next() - .5) * .3) }

/** The Greek islands and Tunisia: white cubes on top of each other, blue doors, here and there a dome. */
internal fun Brush.cubeHouse(x: Double, y: Double, wide: Double) {
    fun cube(a: Double, c: Double, q: Double, h: Double) { box(a, c, q, h, LANDMARK) { i, j -> if (i > a + q * .72) .6 else if (j > c + h - 1) .9 else 1.0 }; if (r.next() < .7) box(a + q * .18, c, 1.8, 3.0, ROOF, .5); if (q > 6 && r.next() < .7) box(a + q * .52, c + h * .42, 1.4, 1.8, if (r.next() < .7) WINDOW else ROOF, .5) }
    val w = wide * 1.04; cube(x - w * .5, y, w * .58, w * .42); cube(x + w * .04, y, w * .46, w * .3); cube(x - w * .2, y + w * .3, w * .46, w * .34)
    if (r.next() < .4) { val c = x + w * .03; val b = y + w * .64; box(c - w * .14, b, w * .28, 1.4, LANDMARK, .95); disc(c, b + 1.4, w * .14, w * .13, ROOF, half = true) { a, _ -> if (a < -.1) .8 else .4 }; line(c, b + w * .14 + 1, c, b + w * .14 + 3.6, LANDMARK, 1.0) }
    else for (i in 0..2) line(x - w * .2, y + w * .64 + i, x - w * .2 + w * (.12 + i * .1), y + w * .64 + i, LANDMARK, 1.0)
}

/** Latin America: low fronts in strong colours, white frames and cornices. */
internal fun Brush.paintedHouse(x: Double, y: Double, wide: Double) {
    val n = if (wide > 15) 2 else 1; val q = wide * 1.1 / n
    for (i in 0 until n) { val a0 = x - wide * .55 + i * q; val h = 7.5 + r.next() * 5.5; val hue = one(PINK, GOLD, GREEN, RED, 0.0); val wall = when (hue) { RED -> .74; 0.0 -> .46; GREEN -> .66; PINK -> .74; else -> .8 }
        box(a0, y, q - .4, h, LANDMARK, hue) { a, _ -> if (a > a0 + q * .8) wall * .66 else wall }; box(a0, y, q - .4, 1.4, LANDMARK, wall * .5, hue)
        val c = a0 + q * .5; box(c - 1.8, y, 3.6, 5.2, LANDMARK, 1.0); box(c - 1.1, y, 2.2, 4.5, ROOF, .1); for (k in SIDES) { box(c + k * q * .31 - 1.4, y + 2.4, 2.8, 3.6, LANDMARK, 1.0); pane(c + k * q * .31 - .8, y + 2.9, 1.6, 2.6) }
        if (h > 11) for (k in SIDES) { box(c + k * q * .22 - 1.4, y + 7, 2.8, 3.4, LANDMARK, 1.0); pane(c + k * q * .22 - .8, y + 7.4, 1.6, 2.6) }
        if (r.next() < .42) poly(a0 - .6 at y + h - .3, a0 + q + .2 at y + h - .3, a0 + q - 1 at y + h + 2.4, a0 + .6 at y + h + 2.4, m = LANDMARK, n = RED) { a, _ -> if (stripe(a + 90, .6)) .4 else .66 } else { box(a0 - .4, y + h, q + .4, 1.1, LANDMARK, 1.0); if (r.next() < .4) box(a0 + q * .3, y + h + 1, 2.6, 2.4, LANDMARK, .5) } }
}

/** North Africa and the Middle East: earthen walls that lean in, small windows, a stepped rim; by the Gulf a wind tower. */
internal fun Brush.mudHouse(x: Double, y: Double, wide: Double, wind: Boolean) {
    val w = wide * .94; val h = w * (.52 + r.next() * .34); val hue = if (r.next() < .16) RED else GOLD; val wall = .72 + r.next() * .2
    if (wind && r.next() < .5) { val c = x + w * .2; box(c - 2.8, y, 5.6, h + 9, LANDMARK, hue) { a, _ -> if (a > c + 1) .5 else .9 }; for (i in -1..1) box(c + i * 1.7 - .4, y + h + 2.4, .9, 5, ROOF, .1); box(c - 3.4, y + h + 8.4, 6.8, 1.1, LANDMARK, 1.0, hue) }
    poly(x - w * .5 at y, x + w * .5 at y, x + w * .45 at y + h, x - w * .45 at y + h, m = LANDMARK, n = hue) { a, c -> (if (a > x + w * .22) wall * .6 else wall) - if (c > y + h - 2.4 && c < y + h - 1.4) .24 else 0.0 }
    box(x - 1.4, y, 2.8, 3.4, ROOF, .0); disc(x, y + 3.4, 1.5, 1.8, ROOF, .0, 0.0, true); for (q in listOf(-.3, .3)) { pane(x + q * w - .7, y + h * .56, 1.5, 1.8); if (h > 11) pane(x + q * w - .7, y + h * .26, 1.5, 1.8) }
    for (q in SIDES) { box(x + q * w * .42 - 1.1, y + h, 2.2, 1.6, LANDMARK, wall, hue); box(x + q * w * .42 - .5, y + h + 1.6, 1.1, 1.4, LANDMARK, wall, hue) }; var a = -w * .3; while (a < w * .3) { box(x + a, y + h, 1.2, 1.2, LANDMARK, wall, hue); a += 2.6 }
}

/** The north: painted boards, white corners and frames, a steep roof. */
internal fun Brush.boardHouse(x: Double, y: Double, wide: Double) {
    val w = wide * .8; val h = w * .5; val up = w * .56; val hue = one(RED, RED, RED, GOLD, 0.0, GREEN); val wall = if (hue == RED) .56 else if (hue == 0.0) .95 else .72
    fun tone(a: Double) = (if (a > x + w * .28) wall * .66 else wall) - if (stripe(a + 90, .8)) .12 else 0.0
    box(x - w / 2, y, w, h, LANDMARK, hue) { a, _ -> tone(a) }; poly(x - w / 2 at y + h, x + w / 2 at y + h, x at y + h + up, m = LANDMARK, n = hue) { a, _ -> tone(a) }
    for (q in SIDES) { line(x + q * w * .5, y, x + q * w * .5, y + h, LANDMARK, 1.0); for (k in 0..rnd(1.5 * u)) line(x + q * (w * .6 + k / u * .2), y + h - 1.4 + k / u, x, y + h + up + k / u, if (k == 0) LANDMARK else ROOF, if (k == 0) 1.0 else .2)
        box(x + q * w * .26 - 1.4, y + h * .36, 2.8, 3.4, LANDMARK, 1.0); pane(x + q * w * .26 - .8, y + h * .36 + .5, 1.6, 2.4) }
    box(x - 1.3, y, 2.8, 4.4, LANDMARK, 1.0); box(x - .7, y, 1.6, 3.8, ROOF, .2); box(x - 1.2, y + h + up * .2, 2.6, 2.8, LANDMARK, 1.0); pane(x - .7, y + h + up * .2 + .4, 1.6, 2.0); if (r.next() < .6) box(x + w * .2, y + h + up * .5, 1.8, up * .4, LANDMARK, .5, RED)
}

/** Britain and Ireland: brick rows with bay windows, slate roofs and chimneys. */
internal fun Brush.brickHouse(x: Double, y: Double, wide: Double) {
    val n = if (wide > 15) 2 else 1; val q = wide * 1.12 / n; val hue = if (r.next() < .74) RED else GOLD
    for (i in 0 until n) { val a0 = x - wide * .56 + i * q; val h = 9.6
        box(a0, y, q, h, LANDMARK, hue) { a, c -> (if (a > a0 + q * .82) .34 else if (hue == RED) .5 else .78) - if ((c * u).toInt() % 3 == 0) .06 else 0.0 }
        poly(a0 - .3 at y + h, a0 + q + .3 at y + h, a0 + q + .3 at y + h + 4, a0 - .3 at y + h + 4, m = ROOF) { _, c -> if (c > y + h + 3) .7 else .3 }
        val b = a0 + q * .34; poly(b - 2.8 at y + h, b + 2.8 at y + h, b at y + h + 4.4, m = LANDMARK, t = .95); box(b - 2.6, y, 5.2, h, LANDMARK, .92); for (c in listOf(1.2, 5.6)) for (k in -1..1) pane(b + k * 1.6 - .6, y + c, 1.2, 3.0)
        val d = a0 + q * .78; box(d - 1.5, y, 3, 4.8, LANDMARK, 1.0); box(d - .9, y, 1.8, 4.2, LANDMARK, .5, one(GREEN, 0.0, RED)); box(d - 1, y + 5.8, 2, 2.8, LANDMARK, 1.0); pane(d - .6, y + 6.1, 1.3, 2.2)
        box(a0 + q - 2.4, y + h + 2.4, 2.8, 4.8, LANDMARK, .5, hue); for (k in 0..1) box(a0 + q - 2.0 + k * 1.3, y + h + 7.2, .8, 1.4, LANDMARK, .7, RED) }
}

/** Openings in a row with round heads, drawn from the middle outwards. */
private fun Brush.arcade(x: Double, y: Double, n: Int, gap: Double, wide: Double, high: Double, m: Int = WINDOW) { for (i in 0 until n) { val c = x + (i - (n - 1) / 2.0) * gap; box(c - wide / 2, y, wide, high - wide / 2, m, if (m == WINDOW) 1.0 else .06); disc(c, y + high - wide / 2, wide / 2 + .1, wide / 2 + .1, m, if (m == WINDOW) 1.0 else .06, 0.0, true) } }
private fun Brush.flag(x: Double, y: Double, h: Double, hue: Double, d: Int = 1) { line(x, y, x, y + h, WIRE, .4); poly(x at y + h, x at y + h - 4.4, x + d * 7.4 at y + h - 5, x + d * 7.4 at y + h - 1, m = LANDMARK, t = .8, n = hue) }

/** A white dome on columns above a pillared front. */
internal fun Brush.capitol(x: Double) {
    for (q in SIDES) { val c = x + q * 24; box(c - 12.0, 3.0, 24.0, 14.0, LANDMARK) { a, _ -> (if (a > x + 26) .52 else .84) - if (stripe(a + 300, .36)) .14 else 0.0 }; box(c - 12.6, 16.4, 25.2, 1.6, LANDMARK, 1.0); for (i in -1..1) { pane(c + i * 7 - 1, 5.0, 2.0, 3.4); pane(c + i * 7 - 1, 11.0, 2.0, 3.0) } }
    box(x - 38, 0, 76, 3, LANDMARK, .6); box(x - 13.0, 3.0, 26.0, 15.0, LANDMARK, .5); for (i in -3..3) box(x + i * 3.9 - .8, 4, 1.7, 13, LANDMARK, if (i > 1) .74 else 1.0); poly(x - 15 at 18, x + 15 at 18, x at 25, m = LANDMARK, t = 1.0); poly(x - 10 at 18.8, x + 10 at 18.8, x at 23.4, m = LANDMARK, t = .6)
    for (i in 0..3) box(x - 13 - i, i * .8, 26 + i * 2, .8, LANDMARK, 1.0 - i * .1)
    box(x - 12.0, 21.0, 24.0, 5.0, LANDMARK) { a, _ -> if (a > x + 6) .54 else .9 }; box(x - 10.4, 26.0, 20.8, 11.0, LANDMARK) { a, _ -> (if (a > x + 5) .56 else 1.0) - if (stripe(a + 300, .46)) .4 else 0.0 }; box(x - 11.6, 36.6, 23.2, 1.6, LANDMARK, 1.0)
    disc(x, 38.0, 10.4, 14.0, LANDMARK, half = true) { a, b -> .97 - max(0.0, a + .05) * .55 - if (stripe(a * 8 / (1.2 - b * .5) + 60, .5)) .12 else 0.0 }; box(x - 2.2, 51, 4.4, 6, LANDMARK, .9); disc(x, 57, 2.2, 2.4, LANDMARK, .9, GOLD, true); line(x, 58, x, 65, LANDMARK, 1.0, GOLD)
}

/** A red barn with white boards, and two silos. */
internal fun Brush.barn(x: Double) {
    for ((c, h) in listOf(24.0 to 40.0, 33.0 to 33.0)) { box(x + c - 4.2, 0.0, 8.4, h, LANDMARK) { a, y -> (if (a > x + c + 1) .5 else .94) - if (y % 5 < .8) .2 else 0.0 }; disc(x + c, h, 4.4, 4.2, LANDMARK, half = true) { a, _ -> if (a > .2) .4 else .86 } }
    val t: Tone = { a, _ -> (if (a > x + 12) .36 else .6) - if (stripe(a + 90, .5)) .1 else 0.0 }
    box(x - 20.0, 0.0, 38.0, 14.0, LANDMARK, RED, t); poly(x - 20 at 14, x + 18 at 14, x + 11 at 25, x - 1 at 31, x - 13 at 25, m = LANDMARK, n = RED, t = t)
    for ((a, b) in listOf((-22 at 12.6) to (-13.6 at 25.4), (-13.6 at 25.4) to (-1 at 31.8), (-1 at 31.8) to (11.6 at 25.4), (11.6 at 25.4) to (20 at 12.6))) { line(x + a.first, a.second, x + b.first, b.second, LANDMARK, 1.0, 0.0, max(1, rnd(1.6 * u))) }
    box(x - 8, 0, 14, 11, LANDMARK, .95); box(x - 7, 0, 5.6, 10, LANDMARK, .5, RED); box(x - .6, 0, 5.6, 10, LANDMARK, .5, RED); for (c in listOf(-7.0, -.6)) { line(x + c, 0, x + c + 5.4, 10, LANDMARK, 1.0); line(x + c + 5.4, 0, x + c, 10, LANDMARK, 1.0) }
    box(x - 4, 16, 6, 6, LANDMARK, 1.0); box(x - 3, 17, 4, 4, ROOF, .1); for (c in listOf(-16.0, 11.0)) { box(x + c, 4, 4, 4.4, LANDMARK, 1.0); pane(x + c + .8, 4.8, 2.4, 2.8) }
    for (i in -13..-7) { box(x + i * 3.4, 0, .9, 4, LANDMARK, .95) }; box(x - 45, 2.4, 25, .8, LANDMARK, .95)
}

/** A steel windpump with its tail and a water tank. */
internal fun Brush.windpump(x: Double) {
    for (q in SIDES) line(x + q * 9, 0, x + q * 1.4, 54, LANDMARK, .3, 0.0, max(1, rnd(u))); for (i in 0..5) { val y = i * 9.0; val a = 9 - y * .141; val b = 9 - (y + 9) * .141; line(x - a, y, x + b, y + 9, WIRE, .3); line(x + a, y, x - b, y + 9, WIRE, .3); line(x - a, y, x + a, y, LANDMARK, .3) }
    line(x, 0, x, 56, WIRE, .3); line(x, 56, x + 17, 58, LANDMARK, .4); poly(x + 13 at 54, x + 25 at 52, x + 25 at 64, x + 13 at 60, m = LANDMARK, t = .7, n = RED)
    val c = x - 2; for (i in 0 until 16) { val a = i * .3927; val ca = cos(a); val sa = sin(a); poly(c + ca * 3.4 - sa * .7 at 56 + sa * 3.4 + ca * .7, c + ca * 12.6 - sa * 1.9 at 56 + sa * 12.6 + ca * 1.9, c + ca * 12.6 + sa * 1.4 at 56 + sa * 12.6 - ca * 1.4, c + ca * 3.4 + sa * .6 at 56 + sa * 3.4 - ca * .6, m = LANDMARK, t = if (i in 9..14) .62 else 1.0) }; disc(c, 56, 2.2, 2.2, LANDMARK, .4)
    val t = x - 27; for (i in -1..1) line(t + i * 6, 0, t + i * 6, 11, LANDMARK, .3); box(t - 9.0, 11.0, 18.0, 11.0, LANDMARK) { a, _ -> (if (a > t + 4) .4 else .8) - if (stripe(a + 90, .5)) .14 else 0.0 }; box(t - 9.6, 21.6, 19.2, 1.2, LANDMARK, 1.0); line(t + 9, 18, x - 4, 18, LANDMARK, .4)
}

/** A great red gate in shallow water. */
internal fun Brush.torii(x: Double) {
    pagodaHall(x + 34)
    for (q in SIDES) { val c = x + q * 14; poly(c - 2.6 at 0, c + 2.6 at 0, c + 2.0 - q * .8 at 40, c - 2.0 - q * .8 at 40, m = LANDMARK, n = RED) { a, _ -> if (a > c + .4) .5 else .82 }; box(c - 3.2, 0, 6.4, 3.4, ROOF, .1); for (s in SIDES) { val d = c + s * 5.6; box(d - 1.1, 0, 2.2, 14, LANDMARK, if (s > 0) .5 else .74, RED) }; box(c - 7, 10, 14, 1.6, LANDMARK, .74, RED) }
    box(x - 19, 30, 38, 3.4, LANDMARK, .76, RED); box(x - 1.8, 33, 3.6, 7, LANDMARK, .9, GOLD); var a = -24.0; while (a <= 24) { val y = 39 + (abs(a) / 24).pow(3) * 3.4; at(x + a, y, LANDMARK, .6, RED); for (j in 0..rnd(2.6 * u)) at(x + a, y + j / u, LANDMARK, .78, RED); for (j in rnd(2.6 * u)..rnd(4.4 * u)) at(x + a, y + j / u, ROOF, if (j == rnd(4.4 * u)) .8 else .1); a += 1 / u }
}
private fun Brush.pagodaHall(x: Double) { box(x - 11.0, 0.0, 22.0, 8.0, LANDMARK) { a, _ -> if (stripe(a + 90, .22)) .4 else .9 }; arcade(x, 1.0, 3, 7.0, 3.0, 5.0); eaves(x, 7.4, 16.0, 8.0, 2.0) }

/** A white castle keep: storeys that get smaller, each under a dark roof, on a leaning stone base. */
internal fun Brush.keep(x: Double) {
    poly(x - 31 at 0, x + 31 at 0, x + 23 at 13, x - 23 at 13, m = LANDMARK) { a, c -> (if (a > x + 13) .2 else .44) + if (noise.n2(a * .5, c * .6) > .55) .16 else 0.0 }
    val tiers = listOf(Triple(13.0, 20.0, 9.0), Triple(26.5, 15.5, 8.0), Triple(39.0, 11.0, 8.4))
    for ((i, q) in tiers.withIndex()) { val (y, half, h) = q; box(x - half, y, half * 2, h, LANDMARK) { a, _ -> if (a > x + half * .5) .62 else 1.0 }; val n = 5 - i; for (k in 0 until n) pane(x + (k - (n - 1) / 2.0) * half * .4 - .9, y + 3.0, 1.9, 2.8); box(x - half, y + 1, half * 2, .8, LANDMARK, .5); eaves(x, y + h - .6, half + 5.4, if (i == 2) 9.0 else 6.4, 2.6)
        if (i < 2) { poly(x - 7 + i at y + h + .6, x + 7 - i at y + h + .6, x at y + h + 6.8 - i, m = LANDMARK, t = .95); for (s in SIDES) line(x + s * (8.4 - i), y + h, x, y + h + 7.6 - i, ROOF, .1, 0.0, max(1, rnd(1.4 * u))) } }
    for (q in SIDES) { line(x + q * 5.6, 56, x + q * 7.4, 60, LANDMARK, 1.0, GOLD); at(x + q * 6.6, 60.0, LANDMARK, 1.0, GOLD) }
    for (q in SIDES) { val c = x + q * 40; box(c - 8.0, 0.0, 16.0, 11.0, LANDMARK) { a, _ -> if (a > c + 4) .6 else .96 }; pane(c - 1, 4.6); eaves(c, 10.4, 11.4, 6.0, 2.0) }
}

/** A gate tower: a hall with red columns and two sweeping roofs on a walled base with a passage. */
internal fun Brush.gateTower(x: Double) {
    poly(x - 44 at 0, x + 44 at 0, x + 41 at 18, x - 41 at 18, m = LANDMARK, n = GOLD) { a, c -> (if (a > x + 24) .2 else .36) + if ((c * u).toInt() % 3 == 0) .08 else 0.0 }; var a = -41.0; while (a < 40) { box(x + a, 18, 2.4, 2.4, LANDMARK, .5, GOLD); a += 4.4 }
    box(x - 4.4, 0, 8.8, 8, ROOF, .0); disc(x, 8, 4.5, 4.6, ROOF, .0, 0.0, true); box(x - 1, 1, 2, 5, WINDOW, 1.0)
    fun hall(y: Double, half: Double, h: Double) { box(x - half, y, half * 2, h, LANDMARK, RED) { b, _ -> if (b > x + half * .5) .3 else .5 }; var c = -half; while (c <= half + .1) { box(x + c - .7, y, 1.5, h, LANDMARK, .86, RED); c += half / 4 }; for (i in -3..3) pane(x + i * half / 4 + (if (i < 0) 1 else -1) * half * .06 - 1.2, y + 1.8, 2.4, h - 4); box(x - half, y + h - 1.6, half * 2, 1.4, LANDMARK, .8, GREEN) }
    hall(18.4, 28.0, 11.0); eaves(x, 28.6, 37.0, 8.0, 4.0, LANDMARK, GOLD); hall(36.0, 21.0, 8.0); eaves(x, 43.4, 30.0, 11.0, 4.0, LANDMARK, GOLD); for (q in SIDES) line(x + q * 12, 54.6, x + q * 13.4, 58, LANDMARK, 1.0, GOLD)
}

/** A slender bell tower beside a basilica. */
internal fun Brush.campanile(x: Double) {
    val hue = one(RED, GOLD); val top = one(GREEN, RED)
    box(x + 4.0, 0.0, 34.0, 17.0, LANDMARK, GOLD) { a, _ -> if (a > x + 28) .6 else .95 }; poly(x + 2 at 16.6, x + 40 at 16.6, x + 36 at 23, x + 6 at 23, m = LANDMARK, n = RED) { a, _ -> if (stripe(a + 90, .5)) .44 else .68 }; arcade(x + 22, 3.0, 5, 6.0, 2.6, 8.0)
    box(x + 22.0, 22.0, 14.0, 7.0, LANDMARK, GOLD) { a, _ -> if (a > x + 31) .56 else .92 }; arcade(x + 29, 23.0, 3, 4.0, 1.6, 4.6); disc(x + 29, 29.0, 8.2, 9.6, LANDMARK, RED, true) { a, b -> .8 - max(0.0, a) * .4 - if (stripe(a * 6 / (1.2 - b * .5) + 60, .5)) .16 else 0.0 }; box(x + 27.6, 38, 2.8, 3.6, LANDMARK, .95); line(x + 29, 41, x + 29, 46, LANDMARK, 1.0, GOLD)
    val c = x - 7; box(c - 5.4, 0.0, 10.8, 50.0, LANDMARK, hue) { a, y -> (if (a > c + 2.6) .4 else if (hue == RED) .64 else .9) - (if (abs(abs(a - c) - 2.4) < .5) .12 else 0.0) - if (y % 16 < .9) .2 else 0.0 }; for (y in listOf(10, 26, 38)) box(c - .7, y, 1.5, 4, ROOF, .1)
    box(c - 6.4, 49.4, 12.8, 1.6, LANDMARK, 1.0); box(c - 5.6, 51.0, 11.2, 9.0, LANDMARK) { a, _ -> if (a > c + 2.6) .6 else 1.0 }; arcade(c, 52.0, 3, 3.4, 1.9, 6.6); box(c - 6.4, 59.6, 12.8, 1.4, LANDMARK, 1.0); poly(c - 5.8 at 61, c + 5.8 at 61, c at 74, m = LANDMARK, n = top) { a, _ -> if (a > c + .6) .36 else .66 }; line(c, 73, c, 77, LANDMARK, 1.0, GOLD)
}

/** A castle with pointed towers, standing on its rock. */
internal fun Brush.castle(x: Double) {
    val roof = one(0.0, 0.0, RED); fun cap(c: Double, y: Double, q: Double, h: Double) = poly(c - q at y, c + q at y, c + .2 at y + h, c - .2 at y + h, m = if (roof == 0.0) ROOF else LANDMARK, n = roof) { a, _ -> if (a > c + q * .16) (if (roof == 0.0) .06 else .4) else if (roof == 0.0) .46 else .66 }
    for (i in -44..44) { val e = 14 * (1 - abs(i / 44.0).pow(2.6)) + noise.n1(i * .3 + 9) * 3; var j = 0; while (j < e * u) { var z = 0; while (z < max(1.0, u)) { at(x + i + z / u, j / u, LANDMARK, .12 + noise.n2(i * .25, j * .09) * .32 - if (i > 16) .06 else 0.0); z++ }; j++ } }
    fun tower(c: Double, y: Double, q: Double, h: Double, tip: Double) { box(c - q, y, q * 2, h, LANDMARK, GOLD) { a, _ -> if (a > c + q * .3) .56 else .96 }; box(c - q - .8, y + h - 2.6, q * 2 + 1.6, 2.6, LANDMARK, .9, GOLD); var a = c - q - .4; while (a < c + q) { box(a, y + h - 3.4, .9, .9, ROOF, .1); a += 2 }; cap(c, y + h, q + 1.6, tip); for (k in 0..1) pane(c - .8, y + h * (.3 + k * .3), 1.6, 2.8); line(c, y + h + tip - .5, c, y + h + tip + 3, LANDMARK, 1.0, GOLD) }
    tower(x - 14, 12.0, 4.4, 34.0, 15.0); box(x - 12.0, 12.0, 26.0, 20.0, LANDMARK, GOLD) { a, _ -> if (a > x + 8) .6 else .98 }; poly(x - 13 at 32, x + 15 at 32, x + 11 at 43, x - 9 at 43, m = if (roof == 0.0) ROOF else LANDMARK, n = roof) { a, _ -> (if (a > x + 8) .1 else .36) + if (roof == 0.0) 0.0 else .26 }
    for (i in -2..2) { pane(x + 1 + i * 4.6 - .9, 22.0, 1.8, 3.4); pane(x + 1 + i * 4.6 - .9, 15.0, 1.8, 3.0) }; for (i in -1..1) { poly(x + 1 + i * 7 - 2.2 at 33, x + 1 + i * 7 + 2.2 at 33, x + 1 + i * 7 at 39.6, m = LANDMARK, t = .9, n = GOLD); pane(x + .4 + i * 7, 33.6, 1.4, 2.0) }
    tower(x + 16, 10.0, 5.0, 29.0, 17.0); tower(x - 26, 8.0, 3.8, 20.0, 12.0); tower(x + 29, 6.0, 3.4, 19.0, 11.0)
    box(x - 24.0, 7.0, 52.0, 9.0, LANDMARK, GOLD) { a, _ -> if (a > x + 16) .5 else .8 }; var a = x - 24; while (a < x + 27) { box(a, 16, 1.7, 1.8, LANDMARK, .8, GOLD); a += 3.4 }; box(x - 2.4, 7, 5, 5, ROOF, .0); disc(x + .1, 12, 2.6, 2.4, ROOF, .0, 0.0, true)
}

/** A white chapel with a blue dome and a wall for its bells, and a round mill behind it. */
internal fun Brush.blueDomes(x: Double) {
    val m = x + 31; box(m - 6.4, 0.0, 12.8, 19.0, LANDMARK) { a, _ -> if (a > m + 2) .66 else 1.0 }; poly(m - 7.6 at 19, m + 7.6 at 19, m at 28, m = LANDMARK, n = GOLD) { a, _ -> (if (stripe(a + 90, .6)) .3 else .5) - if (a > m) .14 else 0.0 }; for (i in 0 until 8) { val a = i * .785 + .2; val e = m - 6 + cos(a) * 12; val f = 20 + sin(a) * 12; line(m - 6, 20, e, f, WIRE, .3); poly(m - 6 + cos(a) * 6 at 20 + sin(a) * 6, e at f, m - 6 + cos(a + .34) * 10 at 20 + sin(a + .34) * 10, m = LANDMARK, t = 1.0) }; pane(m - .4, 8.0)
    box(x - 32.0, 0.0, 20.0, 11.0, LANDMARK) { a, _ -> if (a > x - 18) .74 else 1.0 }; pane(x - 28, 4.0); box(x - 22, 0, 2.6, 5, ROOF, .5)
    box(x - 17.0, 0.0, 34.0, 18.0, LANDMARK) { a, _ -> if (a > x + 9) .66 else 1.0 }; box(x - 18, 17.6, 36, 1.2, LANDMARK, .86); arcade(x + 3, 7.0, 2, 8.0, 2.4, 6.0, ROOF); box(x - 1.8, 0, 3.6, 5, ROOF, .5); disc(x, 5, 1.9, 2.0, ROOF, .5, 0.0, true)
    box(x - 9.6, 18.6, 19.2, 6.0, LANDMARK) { a, _ -> if (a > x + 5) .66 else 1.0 }; arcade(x, 19.4, 4, 4.4, 1.5, 4.0, ROOF); disc(x, 24.4, 10.2, 11.4, ROOF, half = true) { a, b -> if (a < -.2 && b > .2) .95 else if (a < .35) .66 else .3 }; line(x, 35.6, x, 41, LANDMARK, 1.0); line(x - 1.6, 39, x + 1.6, 39, LANDMARK, 1.0)
    val c = x - 13; box(c - 5.4, 18.0, 10.8, 8.0, LANDMARK) { a, _ -> if (a > c + 3) .7 else 1.0 }; poly(c - 5.4 at 26, c + 5.4 at 26, c + 2.6 at 31, c + 2.6 at 35, c - 2.6 at 35, c - 2.6 at 31, m = LANDMARK, t = 1.0); for ((a, y) in listOf(-2.6 to 19.4, 2.6 to 19.4, 0.0 to 28.0)) { box(c + a - 1.3, y, 2.6, 3.4, ROOF, .5); disc(c + a, y + 3.4, 1.4, 1.4, ROOF, .5, 0.0, true); disc(c + a, y + 1.8, .9, 1.1, LANDMARK, 1.0, GOLD) }; line(c, 35, c, 39, LANDMARK, 1.0); line(c - 1.4, 37.6, c + 1.4, 37.6, LANDMARK, 1.0)
}

/** A colonial church: two bell towers, a curved gable between them, a tiled dome behind. */
internal fun Brush.twinTowers(x: Double) {
    val hue = one(GOLD, GOLD, PINK, 0.0); val wall = if (hue == PINK) .82 else .95; val cap = one(GREEN, GOLD, 0.0)
    box(x + 2.0, 0.0, 36.0, 17.0, LANDMARK, hue) { a, _ -> if (a > x + 28) .5 else .72 }; box(x + 1, 17, 38, 1.2, LANDMARK, .95); arcade(x + 29, 6.0, 2, 7.0, 2.4, 6.0); val d = x + 25; box(d - 7.0, 18.0, 14.0, 7.0, LANDMARK, hue) { a, _ -> if (a > d + 3) .5 else .86 }; disc(d, 25.0, 7.8, 10.0, LANDMARK, cap, true) { a, b -> .8 - max(0.0, a) * .4 - if ((a * 7 + b * 9 + 40) % 2 < .7) .2 else 0.0 }; box(d - 1.4, 34.6, 2.8, 3.4, LANDMARK, .95); line(d, 38, d, 42, LANDMARK, 1.0, GOLD)
    box(x - 9.0, 0.0, 18.0, 26.0, LANDMARK, hue) { a, _ -> if (a > x + 6) wall * .7 else wall }; poly(x - 9 at 26, x + 9 at 26, x + 7 at 30, x + 3.4 at 32, x + 2.6 at 36, x - 2.6 at 36, x - 3.4 at 32, x - 7 at 30, m = LANDMARK, t = wall, n = hue); line(x, 36, x, 41, LANDMARK, 1.0); line(x - 1.5, 39.4, x + 1.5, 39.4, LANDMARK, 1.0)
    for (i in listOf(-7.0, -4.0, 4.0, 7.0)) box(x + i - .7, 1, 1.4, 23, LANDMARK, 1.0); box(x - 9.4, 12.6, 18.8, 1.2, LANDMARK, 1.0); box(x - 9.4, 24.6, 18.8, 1.4, LANDMARK, 1.0); box(x - 2.4, 0, 4.8, 7, ROOF, .1); disc(x, 7, 2.5, 2.6, ROOF, .1, 0.0, true); arcade(x, 15.0, 1, 1.0, 3.0, 6.6); disc(x, 29.4, 1.9, 1.9, WINDOW, 1.0)
    for (q in SIDES) { val c = x + q * 14.6; box(c - 5.8, 0.0, 11.6, 27.0, LANDMARK, hue) { a, _ -> if (a > c + 2.6) wall * .6 else wall }; box(c - 6.6, 26.6, 13.2, 1.4, LANDMARK, 1.0); box(c - 6.4, 12.6, 12.8, 1.0, LANDMARK, 1.0); pane(c - .9, 5.0, 1.8, 3.6); pane(c - .9, 18.0, 1.8, 3.6)
        box(c - 5.0, 28.0, 10.0, 9.4, LANDMARK, hue) { a, _ -> if (a > c + 2) wall * .64 else wall }; arcade(c, 29.0, 2, 4.4, 2.4, 6.4); box(c - 5.8, 37, 11.6, 1.2, LANDMARK, 1.0); box(c - 3.6, 38.2, 7.2, 5.4, LANDMARK, wall, hue); arcade(c, 38.8, 1, 1.0, 2.2, 4.0); disc(c, 43.6, 4.2, 4.6, LANDMARK, cap, true) { a, _ -> .84 - max(0.0, a) * .4 }; line(c, 48, c, 54, LANDMARK, 1.0); line(c - 1.5, 52, c + 1.5, 52, LANDMARK, 1.0) }
}

/** An old pyramid of steps with a stairway up to the house on top, out of the trees. */
internal fun Brush.stepPyramid(x: Double) {
    for (i in 0 until 9) { val half = 37 - i * 3.3; val y = i * 4.5; box(x - half, y, half * 2, 4.6, LANDMARK) { a, c -> (if (a > x + half * .52) .34 else .7) + (if (c > y + 3.6) .28 else 0.0) + (noise.n2(a * .5, c * .8 + i * 7) - .5) * .3 } }
    var y = 0.0; while (y < 41) { val half = 7.4 - y * .04; for (k in rnd(-half * u)..rnd(half * u)) at(x + k / u, y, LANDMARK, if (abs(k / u) > half - 1.4) .95 else if (y % 1.6 < .8) .92 else .5); y += 1 / u }
    box(x - 9.4, 40.6, 18.8, 9.0, LANDMARK) { a, c -> (if (a > x + 5) .44 else .84) + if (c > 48) .2 else 0.0 }; box(x - 10.4, 49, 20.8, 1.4, LANDMARK, .95); for (i in -1..1) box(x + i * 5 - 1.2, 41, 2.4, 5.4, ROOF, .0)
    for (i in 0..13) { val a = x + (if (i % 2 == 0) -1 else 1) * (26 + r.next() * 18); disc(a, 3 + r.next() * 2, 5 + r.next() * 3, 4.5 + r.next() * 2.5, TREE) { p, q -> max(0.0, .4 - p * .3 + q * .4 + (r.next() - .5) * .3) } }
}

/** A square tower with latticed walls and a small lantern on top, beside a hall with green tiles. */
internal fun Brush.squareMinaret(x: Double) {
    val hue = one(GOLD, RED); val base = if (hue == RED) .7 else .92
    box(x + 4.0, 0.0, 38.0, 13.0, LANDMARK, hue) { a, _ -> if (a > x + 32) base * .6 else base }; poly(x + 6 at 13, x + 40 at 13, x + 36 at 18, x + 10 at 18, m = LANDMARK, n = GREEN) { a, _ -> if (stripe(a + 90, .5)) .34 else .6 }; arcade(x + 23, 0.0, 4, 8.0, 4.0, 9.0, ROOF); box(x - 34.0, 0.0, 26.0, 11.0, LANDMARK, hue) { a, _ -> base * .84 + a * 0 }; var a = x - 34; while (a < x - 8) { box(a, 11, 1.6, 2.2, LANDMARK, base, hue); a += 3.2 }; box(x - 23, 0, 4.4, 5, ROOF, .0); disc(x - 20.8, 5, 2.3, 2.8, ROOF, .0, 0.0, true)
    box(x - 8.4, 0.0, 16.8, 51.0, LANDMARK, hue) { i, j -> val p = (abs((i - x + 40) % 4 - 2) + abs(j % 5 - 2.5) * .8); (if (i > x + 4) base * .58 else base) - if (abs(i - x) < 6 && (j in 19.0..32.0 || j in 36.0..46.0) && p > 1.5) .3 else 0.0 }
    for (y in listOf(17, 33, 47)) box(x - 8.8, y, 17.6, 1.2, LANDMARK, 1.0, hue); arcade(x, 7.0, 2, 6.0, 2.2, 6.6, ROOF); box(x - 8.4, 47.8, 16.8, 2.2, LANDMARK, .6, GREEN); a = x - 8.8; while (a < x + 8.4) { box(a, 51, 1.9, 2.6, LANDMARK, base, hue); a += 3.5 }
    box(x - 4.4, 51.0, 8.8, 11.0, LANDMARK, hue) { i, _ -> if (i > x + 2) base * .6 else base }; arcade(x, 53.0, 1, 1.0, 2.4, 6.0, ROOF); a = x - 4.6; while (a < x + 4) { box(a, 62, 1.3, 1.6, LANDMARK, base, hue); a += 2.5 }; disc(x, 62, 3.4, 3.6, LANDMARK, .9, hue, true); line(x, 65, x, 75, LANDMARK, 1.0, GOLD); disc(x, 67.4, 1.7, 1.5, LANDMARK, 1.0, GOLD); disc(x, 70.8, 1.2, 1.1, LANDMARK, 1.0, GOLD)
}

/** A tall tiled portal with a pointed arch between two banded towers, a ribbed dome behind. */
internal fun Brush.tiledPortal(x: Double) {
    val d = x + 27; box(d - 10.0, 0.0, 20.0, 24.0, LANDMARK, GOLD) { a, _ -> if (a > d + 4) .54 else .9 }; box(d - 9.0, 24.0, 18.0, 8.0, LANDMARK, GREEN) { a, _ -> (if (a > d + 4) .4 else .7) - if (stripe(a + 90, .4)) .2 else 0.0 }
    for (j in 0..rnd(19 * u)) { val v = j / u / 19; val half = 10.6 * (if (v < .3) 1 + .06 * sin(v / .3 * 3.14) else cos((v - .3) / .7 * 1.57).pow(.72)); var a = -half; while (a <= half) { at(d + a, 32 + j / u, LANDMARK, (if (a > half * .35) .4 else .74) - if (stripe(a * 5 / max(1.0, half) + 60, .5)) .2 else 0.0, GREEN); a += 1 / u } }; line(d, 50, d, 56, LANDMARK, 1.0, GOLD)
    for (q in SIDES) { box(x + q * 26 - 12, 0.0, 24.0, 17.0, LANDMARK, GOLD) { a, _ -> if (a > x + 22) .56 else .88 }; for (k in SIDES) for (y in listOf(1.0, 9.4)) { val c = x + q * 26 + k * 5.4; box(c - 2.4, y, 4.8, 4.4, ROOF, .1); poly(c - 2.4 at y + 4.4, c + 2.4 at y + 4.4, c at y + 7, m = ROOF, t = .1); box(c - 3.2, y + 6.8, 6.4, .8, LANDMARK, .6, GREEN) }; box(x + q * 26 - 12, 16.6, 24, 1.4, LANDMARK, .64, GREEN) }
    box(x - 15.0, 0.0, 30.0, 38.0, LANDMARK, GREEN) { a, y -> (if (a > x + 9) .42 else .66) + if ((a * 1.1 + y * .9 + 80) % 4 < 1.1 || (a * 1.1 - y * .9 + 160) % 4 < 1.1) .24 else 0.0 }; for (y in listOf(0.0, 36.6)) box(x - 15.4, y, 30.8, 1.4, LANDMARK, .95, GOLD); for (q in SIDES) box(x + q * 14.4 - .7, 0, 1.4, 38, LANDMARK, .95, GOLD)
    var j = 0.0; while (j < 30) { val half = if (j < 17) 9.6 else 9.6 * (1 - ((j - 17) / 13).pow(1.5)); var a = -half; while (a <= half) { val rim = abs(a) > half - 1.2 || j > 28.4; at(x + a, j, if (rim) LANDMARK else if (j < 10 && abs(a) < 3.4) WINDOW else ROOF, if (rim) 1.0 else if (j > 15 && (a * 2 + j + 90) % 3 < 1.2) .5 else .06, if (rim) GOLD else 0.0); a += 1 / u }; j += 1 / u }
    for (q in SIDES) { val c = x + q * 18; box(c - 2.6, 0.0, 5.2, 50.0, LANDMARK, GREEN) { a, y -> val k = ((a - c) * 1.2 + y) % 7; if (k < 1.6) .96 else if (a > c + .8) .36 else .6 }; box(c - 4, 48, 8, 1.4, LANDMARK, .95, GOLD); box(c - 3.2, 49.4, 6.4, 4.6, LANDMARK, .7, GOLD); disc(c, 54, 3.0, 4.0, LANDMARK, .6, GREEN, true); line(c, 58, c, 61, LANDMARK, 1.0, GOLD) }
}

/** A church of tarred wood: steep roofs stacked up to a spire. */
internal fun Brush.staveChurch(x: Double) {
    fun roof(y: Double, half: Double, top: Double, h: Double) = poly(x - half at y, x + half at y, x + top at y + h, x - top at y + h, m = LANDMARK, n = GOLD) { a, c -> (if (a > x + half * .3) .06 else .2) + if ((c * u).toInt() % 3 == 0) .12 else 0.0 }
    fun wall(y: Double, half: Double, h: Double) = box(x - half, y, half * 2, h, LANDMARK, GOLD) { a, _ -> if (stripe(a + 90, .44)) .2 else .42 }
    wall(0.0, 20.0, 6.0); arcade(x, .6, 9, 4.2, 2.2, 4.6); roof(5.6, 24.0, 15.0, 7.0); wall(12.0, 14.0, 6.0); arcade(x, 13.0, 5, 4.6, 1.6, 3.6); roof(17.4, 18.0, 6.4, 15.0); poly(x - 8 at 18, x + 8 at 18, x at 33, m = LANDMARK, n = GOLD) { a, _ -> if (stripe(a + 90, .5)) .26 else .5 }; pane(x - 1, 21.0, 2.0, 3.2)
    wall(32.0, 5.6, 4.4); roof(36.0, 8.0, 3.4, 7.0); wall(43.0, 3.0, 3.0); roof(45.6, 5.0, .2, 13.0); line(x, 58, x, 63, LANDMARK, .9, GOLD); for ((a, y) in listOf(18.0 to 17.6, 8.6 to 32.6, 6.4 to 43.0)) for (q in SIDES) { line(x + q * (a - 2), y, x + q * (a + 2), y + 4.6, LANDMARK, .5, GOLD); line(x + q * (a + 2), y + 4.6, x + q * (a + 4), y + 3.8, LANDMARK, .6, GOLD) }
    box(x - 2.6, 0, 5.2, 5.4, ROOF, .0)
}

/** A temple hall with steep roofs in red and green, gold along every edge, and a gilded spire. */
internal fun Brush.goldenRoofs(x: Double) {
    val c = x + 27; for (j in 0..rnd(58 * u)) { val y = j / u; val half = if (y < 8) 13 - (y / 2.7).toInt() * 1.4 else if (y < 24) 9.6 * (1 - ((y - 8) / 22).pow(1.6)) + 1.4 else 3.4 * (1 - (y - 24) / 35); var a = -half; while (a <= half) { at(c + a, y, LANDMARK, (if (a > half * .3) .56 else .98) - if (y % 3.4 < .8) .24 else 0.0, GOLD); a += 1 / u } }
    box(x - 23, 0, 46, 3, LANDMARK, .9); box(x - 18.0, 3.0, 36.0, 13.0, LANDMARK) { a, _ -> if (a > x + 11) .6 else .98 }; for (i in listOf(-16, -10, 10, 16)) { box(x + i - 1, 3, 2, 13, LANDMARK, .92, GOLD) }; for (i in listOf(-13.0, 13.0)) pane(x + i - 1.2, 6.0, 2.4, 5.4)
    box(x - 4, 3, 8, 10, LANDMARK, .9, GOLD); box(x - 2.6, 3, 5.2, 8.4, LANDMARK, .5, RED); poly(x - 4.4 at 13, x + 4.4 at 13, x at 20, m = LANDMARK, t = 1.0, n = GOLD)
    /** One roof before the next, each smaller and higher. */
    for ((i, q) in listOf(Triple(14.0, 27.0, 17.0), Triple(18.0, 20.0, 20.0), Triple(22.0, 13.4, 23.0)).withIndex()) { val (y, half, h) = q
        poly(x - half at y, x - half * .74 at y + h * .16, x at y + h, x + half * .74 at y + h * .16, x + half at y, x + half * .66 at y, x at y + h * .62, x - half * .66 at y, m = LANDMARK, n = if (i == 1) GREEN else RED) { a, _ -> (if (a > x) .44 else .68) - if (stripe(a + 90, .5)) .12 else 0.0 }
        for (k in SIDES) { line(x + k * half, y, x + k * half * .74, y + h * .16, LANDMARK, 1.0, GOLD); line(x + k * half * .74, y + h * .16, x, y + h, LANDMARK, 1.0, GOLD); line(x + k * half, y, x + k * (half + 1.6), y + 3, LANDMARK, 1.0, GOLD); line(x + k * half * .66, y, x, y + h * .62, LANDMARK, .9, GOLD) } }
    poly(x - 8.6 at 22, x + 8.6 at 22, x at 36, m = LANDMARK, n = GOLD) { a, y -> if ((a * 1.4 + y * 1.1 + 80) % 3 < 1) .55 else .95 }; line(x, 45, x, 51, LANDMARK, 1.0, GOLD)
}

/** A gateway split down the middle, and a tower of thatched roofs. */
internal fun Brush.splitGate(x: Double) {
    val c = x + 31; box(c - 8, 0, 16, 6, LANDMARK, .5, RED); for (i in 0 until 7) { val y = 6 + i * 6.6; val q = 11.4 - i * 1.25; box(c - q * .42, y, q * .84, 5, LANDMARK, .66, GOLD); poly(c - q at y + 3.6, c + q at y + 3.6, c + q * .4 at y + 7, c - q * .4 at y + 7, m = ROOF) { a, y1 -> if (y1 < y + 4.6) .5 else if (a > c) .02 else .16 } }; line(c, 52, c, 58, LANDMARK, 1.0, GOLD)
    for (q in SIDES) for (j in 0..rnd(48 * u)) { val y = j / u; val step = (y / 5.4).toInt(); val e = y / 5.4 - step; val far = 3.6 + 17.4 * (1 - step / 8.8).coerceAtLeast(.0).pow(.86) + if (e > .7) 1.4 else 0.0; var a = 3.4; while (a <= far) { at(x + q * a, y, LANDMARK, if (a < 4.4) .3 else (if (q > 0) .5 else .74) + (if (e > .7) .24 else 0.0) + (noise.n2(a * .9 + step * 5, y * .9) - .5) * .4, if (e > .7 && step % 2 == 0) GOLD else RED); a += 1 / u } }
    for (q in SIDES) { line(x + q * 4.4, 48, x + q * 4.4, 53, LANDMARK, 1.0, GOLD); box(x + q * 27 - (if (q < 0) 8 else 8), 0, 16, 7, LANDMARK, if (q > 0) .4 else .6, RED); box(x + q * 27 - 8.6, 7, 17.2, 1.4, LANDMARK, .8, GOLD) }; for (i in 0..4) box(x - 8 - i, i * -.0 + (4 - i) * .9, 16 + i * 2, .9, LANDMARK, .9 - i * .1)
}

/** A mosque of clay: three towers with wooden beams sticking out, pinnacles along the wall. */
internal fun Brush.mudMosque(x: Double) {
    val t: (Double, Double) -> Tone = { c, q -> { a, y -> (if (a > c + q * .36) .5 else if (a < c - q * .6) .74 else .92) + (noise.n2(a * .4, y * .4) - .5) * .12 } }
    box(x - 42.0, 0.0, 84.0, 20.0, LANDMARK, GOLD) { a, y -> (if (a > x + 26) .6 else .8) + (noise.n2(a * .4, y * .4) - .5) * .12 }
    for (i in -10..10) { val c = x + i * 4.2; poly(c - 1.4 at 0, c + 1.4 at 0, c + 1.0 at 22, c at 27, c - 1.0 at 22, m = LANDMARK, n = GOLD, t = t(c, 1.2)) }
    for ((c, q, h) in listOf(Triple(x - 25, 7.4, 38.0), Triple(x + 25, 7.4, 38.0), Triple(x, 9.0, 45.0))) { poly(c - q at 0, c + q at 0, c + q * .74 at h, c - q * .74 at h, m = LANDMARK, n = GOLD, t = t(c, q)); poly(c - q * .74 at h, c + q * .74 at h, c + .6 at h + 9, c - .6 at h + 9, m = LANDMARK, n = GOLD, t = t(c, q * .7)); disc(c, h + 9.6, 1.1, 1.4, LANDMARK, 1.0)
        for (y in 12..(h.toInt() - 2) step 6) for (i in -2..2) { val a = c + i * q * .3; box(a - .5, y, 1.1, 1.1, ROOF, .1); at(a, y - 1.0, LANDMARK, .5, GOLD) }; box(c - 1.8, 0, 3.6, 7, ROOF, .0); disc(c, 7, 1.9, 2.4, ROOF, .0, 0.0, true); for (y in listOf(20.0, 29.0)) pane(c - .6, y, 1.3, 2.0) }
}

/** A town hall with a tall clock tower. */
internal fun Brush.clockTower(x: Double) {
    val hue = one(GOLD, GOLD, RED); val wall = if (hue == RED) .6 else .92; fun side(a: Double, b: Double) = if (a > b) wall * .58 else wall
    box(x - 32.0, 0.0, 64.0, 19.0, LANDMARK, hue) { a, _ -> side(a, x + 22) }; for (y in listOf(9.0, 18.0)) box(x - 33, y, 66, 1.1, LANDMARK, 1.0); for (i in -3..3) if (i != 0) { val c = x + i * 8.4; pane(c - 1.2, 11.4, 2.4, 4.6); arcade(c, 1.4, 1, 1.0, 3.0, 6.4) }
    poly(x - 32 at 19, x + 32 at 19, x + 28 at 27, x - 28 at 27, m = ROOF) { a, _ -> if (a > x + 20) .06 else .34 }; for (i in listOf(-22, -14, 14, 22)) { poly(x + i - 2.8 at 19, x + i + 2.8 at 19, x + i at 25.4, m = LANDMARK, t = wall, n = hue); pane(x + i - .7, 20.0, 1.5, 2.4) }; for (i in listOf(-26, 26)) box(x + i - 1, 25, 2.4, 6, LANDMARK, .6, hue)
    box(x - 7.0, 0.0, 14.0, 44.0, LANDMARK, hue) { a, _ -> side(a, x + 3.4) - if (abs(abs(a - x) - 5.6) < .5) .2 else 0.0 }; for (y in listOf(21.0, 29.0)) { box(x - 7.6, y, 15.2, 1.0, LANDMARK, 1.0) }; arcade(x, 22.6, 2, 5.0, 1.8, 5.4); arcade(x, 1.0, 1, 1.0, 5.0, 9.0, ROOF)
    box(x - 8.0, 43.0, 16.0, 1.6, LANDMARK, 1.0); disc(x, 36.8, 5.2, 5.2, LANDMARK, .5, GOLD); disc(x, 36.8, 4.4, 4.4, WINDOW, 1.0); line(x, 36.8, x, 40, ROOF, .0); line(x, 36.8, x + 2.4, 35.6, ROOF, .0)
    box(x - 6.0, 44.6, 12.0, 8.0, LANDMARK, hue) { a, _ -> side(a, x + 3) }; arcade(x, 45.4, 3, 3.6, 1.8, 6.0); box(x - 6.8, 52, 13.6, 1.3, LANDMARK, 1.0); poly(x - 6.4 at 53.2, x + 6.4 at 53.2, x + 2.4 at 62, x + .3 at 72, x - .3 at 72, x - 2.4 at 62, m = ROOF) { a, _ -> if (a > x + .8) .06 else .5 }; for (q in SIDES) line(x + q * 7, 52, x + q * 7, 58, LANDMARK, .9, hue); line(x, 71, x, 76, LANDMARK, 1.0, GOLD)
}

/** Three thick trees that carry their crown high up. */
internal fun Brush.baobabs(x: Double) {
    for ((c, s) in listOf(-23.0 to 30.0, 21.0 to 34.0, 0.0 to 45.0)) { val q = s * .15
        poly(x + c - q at 0, x + c + q at 0, x + c + q * 1.12 at s * .3, x + c + q * .6 at s * .72, x + c - q * .6 at s * .72, x + c - q * 1.12 at s * .3, m = LANDMARK, n = GOLD) { a, y -> (if (a > x + c + q * .24) .24 else .5) + (noise.n2(a * .8, y * .16) - .5) * .2 }
        for (i in -4..4) { val e = i / 4.0; val tx = x + c + e * s * .44; val ty = s * (.96 - abs(e) * .12); line(x + c + e * q * .5, s * .68, x + c + e * s * .24, s * .84, LANDMARK, .3, GOLD, max(1, rnd(1.2 * u))); line(x + c + e * s * .24, s * .84, tx, ty, LANDMARK, .3, GOLD); disc(tx, ty, s * .11, s * .055, TREE) { a, b -> max(0.0, .4 - a * .2 + b * .4 + (r.next() - .5) * .3) } } }
}
