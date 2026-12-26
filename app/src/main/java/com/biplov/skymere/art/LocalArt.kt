package com.biplov.skymere.art

import com.biplov.skymere.art.Accent.GOLD
import com.biplov.skymere.art.Accent.GREEN
import com.biplov.skymere.art.Accent.PINK
import com.biplov.skymere.art.Accent.RED
import com.biplov.skymere.art.Mat.FAR_HILL
import com.biplov.skymere.art.Mat.LANDMARK
import com.biplov.skymere.art.Mat.ROOF
import com.biplov.skymere.art.Mat.SHORE
import com.biplov.skymere.art.Mat.TREE
import com.biplov.skymere.art.Mat.WINDOW
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** What gives a stretch of land its own face: places of worship, houses and fields as they are built and grown there. */

/** Round arches in a row, dark or lit. */
private fun Brush.openings(from: Double, to: Double, y: Double, wide: Double, high: Double, gap: Double, m: Int = WINDOW) {
    var a = from; while (a + wide <= to + .01) { box(a, y, wide, high - wide / 2, m, if (m == WINDOW) 1.0 else .05); disc(a + wide / 2 - .3, y + high - wide / 2, wide / 2, wide / 2, m, if (m == WINDOW) 1.0 else .05, 0.0, true); a += wide + gap }
}
/** A small domed pavilion on four posts. */
internal fun Brush.pavilion(x: Double, y: Double, q: Double, hue: Double, dome: Double = hue) {
    for (i in -1..1) box(x + i * q * .82 - .6, y, 1.3, q * 1.25, LANDMARK, if (i == 1) .55 else .92, hue)
    box(x - q * 1.15, y + q * 1.25, q * 2.3, 1.2, LANDMARK, 1.0, hue); disc(x, y + q * 1.25 + 1, q * .95, q * .95, LANDMARK, dome, true) { a, _ -> .96 - max(0.0, a + .1) * .5 }; line(x, y + q * 2.2, x, y + q * 2.2 + 3, LANDMARK, 1.0, GOLD)
}

/** A white hall around a gilded, ribbed dome, with a tall flagpole. */
internal fun Brush.gurdwara(x: Double) {
    box(x - 33, 0, 66, 3, LANDMARK, .62); box(x - 27.0, 3.0, 54.0, 14.0, LANDMARK) { a, _ -> if (a > x + 17) .64 else .97 }
    openings(x - 24, x + 24, 3.0, 3.6, 9.0, 3.2); box(x - 28.5, 16.6, 57, 1.8, LANDMARK, 1.0, GOLD)
    box(x - 17.0, 18.4, 34.0, 10.0, LANDMARK, GOLD) { a, _ -> if (a > x + 10) .6 else .95 }; openings(x - 14.5, x + 14.5, 19.0, 2.8, 6.4, 2.4); box(x - 18.2, 28.2, 36.4, 1.5, LANDMARK, 1.0)
    for (q in SIDES) { pavilion(x + q * 23.5, 18.4, 3.6, 0.0, GOLD); pavilion(x + q * 14.5, 29.6, 2.9, GOLD) }
    box(x - 7.4, 29.6, 14.8, 4.4, LANDMARK, .7, GOLD); disc(x, 38.5, 10.4, 9.6, LANDMARK, GOLD) { a, b -> if (b < -.62) .8 else .98 - max(0.0, a + .05) * .5 - if (stripe(a * 7 / (1.25 - abs(b) * .6) + 40, .5)) .2 else 0.0 }
    poly(x - 4.4 at 46.4, x + 4.4 at 46.4, x + .4 at 53, x - .4 at 53, m = LANDMARK, t = .9, n = GOLD); line(x, 52, x, 60, LANDMARK, 1.0, GOLD); disc(x, 55, 1.4, 1.2, LANDMARK, 1.0, GOLD)
    line(x + 39, 0, x + 39, 72, LANDMARK, .85, GOLD, max(1, rnd(u))); disc(x + 39, 73, 1.6, 1.6, LANDMARK, 1.0); poly(x + 40 at 71, x + 40 at 60, x + 55 at 63.5, m = LANDMARK, n = GOLD) { _, c -> if (c < 63.6) .72 else .98 }
}

/** Brick temple from Bengal: roofs bent like bamboo huts, one above the other, with small spires. */
internal fun Brush.bentRoofs(x: Double) {
    /** A roof whose eaves curve down to both sides. */
    fun roof(y: Double, half: Double, high: Double) { var a = -half; while (a <= half) { val e = 1 - (a / half).pow(2); val low = y - 4.2 * (1 - e); val top = y + high * e.pow(.7); var c = low; while (c <= top) { at(x + a, c, LANDMARK, (if (c < low + 1.2) 1.0 else if (c > top - 1) .9 else .62) - (if (a > half * .45) .2 else 0.0), RED); c += 1 / u }; a += 1 / u } }
    fun spire(c: Double, y: Double, q: Double, high: Double) {
        box(c - q, y, q * 2, high * .34, LANDMARK, RED) { a, _ -> if (a > c + q * .3) .5 else .86 }; box(c - q * .35, y, q * .7, high * .24, ROOF, 0.0)
        for (j in 0 until rnd(high * .66 * u)) { val e = j / u / (high * .66); val half = q * 1.12 * (1 - e.pow(2.0)) + .5; var a = -half; while (a <= half) { at(c + a, y + high * .34 + j / u, LANDMARK, (if ((j / u) % 2.6 < .9) .58 else .92) - if (a > half * .35) .26 else 0.0, RED); a += 1 / u } }
        line(c, y + high, c, y + high + 4, LANDMARK, 1.0, GOLD)
    }
    box(x - 27, 0, 54, 3, LANDMARK, .5, RED); box(x - 23.0, 3.0, 46.0, 21.0, LANDMARK, RED) { a, c -> (if (a > x + 14) .56 else .84) - if ((c * u).toInt() % 4 == 0) .14 else 0.0 }
    for (i in -1..1) { box(x + i * 11.0 - 3.6, 3.0, 7.0, 8.5, ROOF, 0.0); disc(x + i * 11.0 - .2, 11.5, 3.6, 3.4, ROOF, 0.0, 0.0, true); box(x + i * 11.0 - 4.8, 16.4, 9.4, 1.0, LANDMARK, 1.0, GOLD) }
    for (q in SIDES) spire(x + q * 18.5, 24.0, 3.6, 17.0)
    roof(25.0, 25.5, 7.0); box(x - 12.0, 30.0, 24.0, 11.0, LANDMARK, RED) { a, _ -> if (a > x + 7) .54 else .84 }; for (i in -1..1) { box(x + i * 6.6 - 1.7, 31.0, 3.2, 4.4, WINDOW, 1.0); disc(x + i * 6.6 - .3, 35.4, 1.6, 1.8, WINDOW, 1.0, 0.0, true) }
    for (q in SIDES) spire(x + q * 9.6, 41.0, 2.9, 14.0); roof(42.0, 14.0, 5.0); spire(x, 45.0, 5.4, 26.0)
}

/** Temple from Odisha: a tall ribbed tower that bends in only at its top, and a hall under a stepped pyramid. */
internal fun Brush.ribbedTower(x: Double) {
    val c = x + 11; box(x - 34, 0, 68, 3.4, LANDMARK, .55, GOLD)
    // The hall.
    val h = x - 14; box(h - 14.0, 3.4, 28.0, 13.0, LANDMARK, GOLD) { a, _ -> (if (a > h + 8) .56 else .88) - if (stripe(a + 80, .4)) .12 else 0.0 }; box(h - 3.4, 3.4, 6.6, 9, ROOF, 0.0)
    for (i in 0 until 8) { val half = 15.8 - i * 1.75; box(h - half, 16.4 + i * 2.5, half * 2, 1.6, LANDMARK, if (i == 4) .7 else .96, GOLD); box(h - half + 1.2, 18.0 + i * 2.5, half * 2 - 2.4, .9, LANDMARK, .4, GOLD) }
    disc(h, 38, 4.4, 2.0, LANDMARK, .9, GOLD); disc(h, 40.4, 2.0, 1.8, LANDMARK, .7, GOLD); line(h, 41, h, 46, LANDMARK, 1.0, GOLD)
    // The tower.
    for (j in 0 until rnd(56 * u)) { val y = j / u; val e = y / 56; val half = 12.6 - 1.4 * e - 6.2 * max(0.0, (e - .62) / .38).pow(2.2); var a = -half
        while (a <= half) { val v = a / half; val rib = abs(((v + 1) * 3.5) % 1 - .5); at(c + a, 3.4 + y, LANDMARK, (.98 - max(0.0, v + .1) * .5) * (if (rib > .36) .58 else 1.0) - if (y % 6 < 1) .16 else 0.0, GOLD); a += 1 / u } }
    box(c - 3.2, 3.4, 6.4, 8, ROOF, 0.0); box(c - 5, 13, 10, 1.4, LANDMARK, 1.0); box(c - 3.8, 59, 7.6, 2.4, LANDMARK, .5, GOLD)
    disc(c, 63.4, 8.0, 2.7, LANDMARK, GOLD) { a, _ -> (if (stripe(a * 8 + 40, .5)) .6 else 1.0) - max(0.0, a) * .3 }; disc(c, 66.6, 3.4, 2.0, LANDMARK, .85, GOLD); line(c, 67, c, 77, LANDMARK, 1.0, GOLD); poly(c + 1 at 76.5, c + 1 at 71, c + 12 at 73, m = LANDMARK, t = .85, n = RED)
}

/** Assamese prayer hall: a long roof in two steps behind a painted gateway. */
internal fun Brush.prayerHall(x: Double) {
    val c = x - 9; box(c - 32, 0, 62, 2.6, LANDMARK, .6); box(c - 29.0, 2.6, 56.0, 9.0, LANDMARK) { a, _ -> if (stripe(a + 90, .22)) .55 else .96 }
    fun tin(y: Double, half: Double, high: Double) = poly(c - half at y, c + half at y, c + half - high * .9 at y + high, c - half + high * .9 at y + high, m = LANDMARK, n = RED) { a, b -> (if (b > y + high - 1.1) .95 else .66) - (if (stripe(a + 90, .5)) .12 else 0.0) - if (b < y + 1) .2 else 0.0 }
    tin(11.4, 32.5, 10.5); box(c - 19, 21.6, 38, 3.4, LANDMARK, .92); openings(c - 17, c + 17, 21.8, 2.0, 2.8, 1.8); tin(24.8, 22.0, 8.0); for (i in -1..1) line(c + i * 11, 32, c + i * 11, 36, LANDMARK, 1.0, GOLD)
    // The gateway.
    val g = x + 29; for (q in SIDES) { box(g + q * 9.4 - 2.6, 0.0, 5.2, 25.0, LANDMARK) { a, _ -> if (a > g + q * 9.4 + 1) .62 else .98 }; box(g + q * 9.4 - 3.4, 24.6, 6.8, 1.6, LANDMARK, 1.0, GOLD); disc(g + q * 9.4, 26.2, 2.6, 4.2, LANDMARK, .88, RED, true); line(g + q * 9.4, 30, g + q * 9.4, 33, LANDMARK, 1.0, GOLD); box(g + q * 9.4 - 1.2, 7, 2.6, 9, LANDMARK, .8, if (q < 0) GREEN else PINK) }
    var a = -12.0; while (a <= 12) { val e = 1 - (a / 12).pow(2); val top = 26 + 13 * e.pow(1.3); val low = 15 + 4.5 * (1 - (a / 7).pow(2)).coerceAtLeast(0.0); var y = low; while (y < top) { at(g + a, y, LANDMARK, if (y > top - 1.3) 1.0 else if (a > 4) .62 else .9, if (y > top - 1.3) GOLD else 0.0); y += 1 / u }; a += 1 / u }
    disc(g - .3, 28.5, 3.6, 3.6, LANDMARK, .9, RED); disc(g - .3, 28.5, 1.7, 1.7, LANDMARK, 1.0, GOLD); disc(g, 39, 1.8, 1.8, LANDMARK, .9, GOLD); line(g, 40, g, 47, LANDMARK, 1.0, GOLD)
}

/** A stepped pool from Gujarat: flights of stairs in triangles, small shrines, and a pillared hall above them. */
internal fun Brush.stepPool(x: Double) {
    for (i in 0 until 5) { val y = i * 4.0; val half = 46.0 - i * 5.0
        box(x - half, y, half * 2, 4.0, LANDMARK, GOLD) { a, c -> val v = abs(((a - x + 200 + i * 4) / 8.0) % 1 - .5) * 2; val e = (c - y) / 4; if (c > y + 3.2) 1.0 else if (v < 1 - e) (if (stripe(c * 2 + a * .6 + 60, .8)) .86 else .6) else .34 } }
    for (q in SIDES) for ((d, y) in listOf(39.0 to 8.0, 29.0 to 16.0)) { val c = x + q * d; box(c - 3.2, y, 6.4, 4.4, LANDMARK, .9, GOLD); box(c - 1.1, y, 2.2, 3.4, ROOF, 0.0); poly(c - 3.8 at y + 4.4, c + 3.8 at y + 4.4, c + .5 at y + 13, c - .5 at y + 13, m = LANDMARK, n = GOLD) { a, b -> (if (a > c + .6) .5 else .92) - if ((b * u).toInt() % 3 == 0) .2 else 0.0 } }
    box(x - 22, 20, 44, 2.2, LANDMARK, 1.0, GOLD); box(x - 20, 22.2, 40, 13, LANDMARK, .16, GOLD); for (i in 0..8) box(x - 20 + i * 4.8, 22.2, 1.9, 13, LANDMARK, if (i > 6) .6 else .95, GOLD)
    for (i in 0..7) box(x - 19.6 + i * 4.8, 32.8, 3.8, 1.2, LANDMARK, .8, GOLD); box(x - 23, 35, 46, 2, LANDMARK, 1.0, GOLD)
    for (i in 0 until 7) { val half = 20.5 - i * 2.7; box(x - half, 37.0 + i * 2.3, half * 2, 2.3, LANDMARK, GOLD) { a, c -> (if (c > 38.4 + i * 2.3) .98 else .5) - if (a > x + half * .5) .2 else 0.0 } }
    disc(x, 54, 2.4, 1.8, LANDMARK, .9, GOLD); line(x, 55, x, 61, LANDMARK, 1.0, GOLD)
}

/** Temple from the Himalayan valleys: walls of stone and timber in turn, three broad slate roofs and a brass cone. */
internal fun Brush.timberTower(x: Double) {
    poly(x - 27 at 0, x + 27 at 0, x + 20 at 6, x - 20 at 6, m = SHORE) { a, c -> .3 + noise.n1(a * .6 + floor(c / 2) * 7) * .5 }
    val tiers = listOf(Triple(6.0, 13.0, 13.0), Triple(25.0, 9.6, 8.0), Triple(39.5, 6.4, 6.0))
    for ((i, t) in tiers.withIndex()) { val (y, half, high) = t
        box(x - half, y, half * 2, high, LANDMARK, if (i == 0) 0.0 else GOLD) { a, c -> (if (((c - y) / 1.9).toInt() % 2 == 0) .92 else .42) - if (a > x + half * .4) .22 else 0.0 }
        if (i == 0) { box(x - 3.2, y, 6.4, 9, LANDMARK, .5, RED); box(x - 1.6, y, 3.2, 7, ROOF, 0.0) } else { var a = x - half + 1.8; while (a < x + half - 2) { box(a, y + 1.6, 2.0, high - 3.4, WINDOW, 1.0); a += 3.9 } }
        val out = half + 9.5 - i; val up = 8.0 - i * .7; val top = if (i == 2) .6 else tiers[i + 1].second + 1
        poly(x - out at y + high - 2.4, x + out at y + high - 2.4, x + top at y + high + up, x - top at y + high + up, m = ROOF) { a, c -> (if (c < y + high - 1.2) .95 else if ((c * u).toInt() % 3 == 0) .1 else .32) - if (a > x + out * .3) .1 else 0.0 }
        var a = -out + 1; while (a < out - .5) { line(x + a, y + high - 2.6, x + a, y + high - 4.4, LANDMARK, .7, GOLD); a += 2.6 }
    }
    disc(x, 53.4, 2.6, 2.2, LANDMARK, .95, GOLD); poly(x - 1.8 at 55, x + 1.8 at 55, x + .3 at 64, x - .3 at 64, m = LANDMARK, t = .95, n = GOLD); line(x + 17, 6, x + 17, 54, LANDMARK, .6, GOLD); poly(x + 18 at 54, x + 18 at 38, x + 21.5 at 40, x + 21.5 at 52, m = LANDMARK, t = .85, n = RED)
}

/** White walls under a steep roof of red tiles that reaches far over a veranda. */
internal fun Brush.tiledHouse(x: Double, y: Double, wide: Double) {
    val w = wide * 1.12; val h = w * .3 + if (r.next() < .3) 5.0 else 0.0; val high = w * .36; val wall = .9 + r.next() * .1
    box(x - w * .42, y, w * .84, h, LANDMARK) { a, _ -> if (a > x + w * .2) wall * .62 else wall }; box(x - 1.2, y, 2.6, min(h - .8, 4.6), ROOF, 0.0); for (q in SIDES) box(x + q * w * .26 - 1, y + h * .3, 2.2, 2.4, WINDOW, 1.0)
    for (i in -2..2) line(x + i * w * .24, y, x + i * w * .24, y + h, LANDMARK, .55, GOLD)
    poly(x - w * .6 at y + h - 1.6, x + w * .6 at y + h - 1.6, x + w * .26 at y + h + high, x - w * .26 at y + h + high, m = LANDMARK, n = RED) { a, c -> (if (c > y + h + high - 1) .95 else if ((c * u).toInt() % 3 == 0) .4 else .7) - if (a > x + w * .24) .2 else 0.0 }
    if (r.next() < .5) { val g = x - w * .08; poly(g - w * .15 at y + h + high * .3, g + w * .15 at y + h + high * .3, g at y + h + high * .98, m = LANDMARK, t = .95); poly(g - w * .19 at y + h + high * .26, g - w * .15 at y + h + high * .26, g at y + h + high, g at y + h + high * 1.08, m = LANDMARK, t = .9, n = RED) }
}

/** A tall sandstone house with carved, domed balconies and a flat roof. */
internal fun Brush.balconyHouse(x: Double, y: Double, wide: Double) {
    val w = wide * .92; val h = w * (.86 + r.next() * .5); val hue = if (r.next() < .3) PINK else GOLD; val wall = .72 + r.next() * .2
    box(x - w / 2, y, w, h, LANDMARK, hue) { a, _ -> if (a > x + w * .24) wall * .62 else wall }; box(x - 1.5, y, 3, 4, ROOF, 0.0); disc(x, y + 4, 1.6, 1.8, ROOF, 0.0, 0.0, true)
    var c = y + 7.0; while (c < y + h - 4) { for (q in if (w > 11) doubleArrayOf(-.27, .27) else doubleArrayOf(0.0)) { val b = x + q * w; box(b - 2.4, c, 4.8, 4.2, LANDMARK, 1.0, hue); box(b - 1.3, c + 1.2, 2.6, 2.2, WINDOW, 1.0); disc(b, c + 4.2, 2.4, 1.7, LANDMARK, .9, hue, true); box(b - 1.6, c - 1, 3.2, 1, LANDMARK, .4, hue) }; c += 7.6 }
    var a = x - w / 2; while (a < x + w / 2 - .6) { box(a, y + h, 1.2, 1.7, LANDMARK, .95, hue); a += 2.2 }; if (r.next() < .32) pavilion(x + w * .2, y + h, 2.4, hue)
}

/** A bamboo house on posts, thatched or under tin, with a ladder. */
internal fun Brush.stiltHouse(x: Double, y: Double, wide: Double) {
    val w = wide * 1.04; val foot = 4.6; val h = w * .3; val thatch = r.next() < .55; val hue = if (thatch) GOLD else if (r.next() < .5) RED else GREEN
    for (i in -2..2) line(x + i * w * .22, y - 1, x + i * w * .22, y + foot, LANDMARK, if (i > 0) .3 else .5, GOLD); box(x - w * .54, y + foot, w * 1.08, 1.1, LANDMARK, .9, GOLD)
    box(x - w * .46, y + foot + 1, w * .92, h, LANDMARK, GOLD) { a, _ -> (if (stripe(a + 90, .7)) .8 else 1.0) - if (a > x + w * .22) .24 else 0.0 }; box(x - w * .3, y + foot + 2, 2.2, 2.4, WINDOW, 1.0); box(x + w * .08, y + foot + 1, 2.4, h - .8, ROOF, 0.0)
    val b = y + foot + h; val high = w * if (thatch) .42 else .28; poly(x - w * .62 at b, x + w * .62 at b, x + w * .36 at b + high, x - w * .44 at b + high, m = LANDMARK, n = hue) { a, c -> if (thatch) (if (c > b + high - 1.2) .7 else .2 + noise.n1(a * 1.7 + c * .4) * .34) else (if (c > b + high - 1) .95 else .66) - if (stripe(a + 90, .55)) .14 else 0.0 }
    line(x + w * .5, y - 1, x + w * .36, y + foot + 1, LANDMARK, .9, GOLD)
}

/** Rice terraces: both flanks of a valley cut into steps, with water standing on them. */
internal fun Brush.riceTerraces(high: Double, off: Double) {
    for (i in 0 until w) { val x = (i - cx) / u
        for ((c, half, tall) in listOf(Triple(left - 4, (right - left) * .62, 1.0), Triple(right + 4, (right - left) * .56, .82))) {
            val q = 1 - abs(x - c) / half; if (q <= 0) continue; val top = high * tall * q.pow(.85) + noise.n1(x * .09 + off) * 4
            for (j in 0 until rnd(top * u)) { val y = j / u; val bend = noise.n1(x * .05 + off + 30) * 7 + sin(x * .11 + off) * 2.4; val step = 4.6 + y * .03; val v = (y + bend) / step; val e = v - floor(v); val wet = noise.n1(floor(v) * 3.7 + x * .03) > .46
                if (wet && e > .55) map.put(i, hy - 1 - j, LANDMARK, .84) else map.raw(i, hy - 1 - j, Land.MID, if (e < .3) .7 else if (e > .55) 1.95 else 1.4, if (x < c) .3 else -.3, LEAF) } }
    }
}

/** How far the houses stand behind the water, in landmark units, for the kinds of shore that need room. */
internal val Field.room get() = when (this) { Field.STEPS -> 13.0; Field.BLOSSOM -> 13.0; Field.SALT -> 8.0; else -> 0.0 }

/** Mustard in flower, in strips between green ridges. */
internal fun Brush.blossom(high: Double) {
    val n = rnd(high * u); val was = map.tint
    for (i in 0 until w) for (j in 0 until n) { val x = (i - cx) / u; val y = j / u; val e = y / high; val row = (1 - (1 - e).pow(1.7)) * 4.4 + noise.n1(x * .02 + 8) * .5; val v = row - floor(row); val patch = noise.n1(floor(row) * 9.1 + floor((x + e * 40) / (46 - e * 22)) * 5.3 + 70)
        val ridge = v < .16 || abs(((x + e * 40) / (46 - e * 22)) % 1).let { it < .03 / (1 - e * .5) }
        if (ridge || patch < .3) { map.tint = LEAF; map.put(i, hy - 1 - j, TREE, if (ridge) .12 else .4 + r.next() * .3) } else map.put(i, hy - 1 - j, LANDMARK, if (r.next() < .16 + v * .1) .5 else .86 + r.next() * .14, GOLD) }
    map.tint = was
}

/** White ground with heaps of salt. */
internal fun Brush.saltFlat(high: Double) {
    val n = rnd(high * u); for (i in 0 until w) for (j in 0 until n) { val x = (i - cx) / u; val y = j / u; val crack = abs(noise.n2(x * .12, y * .8) - .5) < .035; map.put(i, hy - 1 - j, LANDMARK, if (crack) .62 else .93 - y / high * .1 + (r.next() - .5) * .06) }
    val count = if (wide) 13 else 7; repeat(count) { val c = left + (right - left) * (it + .15 + r.next() * .7) / count; val q = 6 + r.next() * 6; val y = r.next() * high * .7; poly(c - q at y, c + q at y, c + q * .16 at y + q * .78, c - q * .16 at y + q * .78, m = LANDMARK) { a, _ -> if (a > c + q * .1) .6 else 1.0 } }
}

/** Broad steps down to the river, with pavilions, straw umbrellas and flags. */
internal fun Brush.riverSteps(high: Double) {
    val n = rnd(high * u); for (i in 0 until w) { val x = (i - cx) / u; val block = floor((x + 300) / 34).toInt(); val inset = if (abs((x + 300) % 34 - 17) > 14.5) 1 else 0; val tone = if (block % 2 == 0) 1.0 else .84
        for (j in 0 until n) { val y = j / u; val e = (y % 1.9) / 1.9; map.put(i, hy - 1 - j, LANDMARK, if (inset == 1) (if (y > high - 2) 1.0 else if (block % 3 == 0) .62 else .42) else if (e > .52) .98 * tone else .5 * tone, if (inset == 1 && block % 3 == 0) RED else GOLD) } }
    val count = if (wide) 8 else 4; repeat(count) { val c = left + (right - left) * (it + .3 + r.next() * .4) / count; if (abs(c) > 12) pavilion(c, high - 1.5, 4.0 + r.next(), GOLD, if (r.next() < .5) RED else GOLD) }
    repeat(if (wide) 22 else 12) { val c = left + (right - left) * r.next(); val y = 1 + r.next() * high * .5; line(c, y, c, y + 4.6, ROOF, .1); disc(c, y + 4.2, 3.4, 1.7, LANDMARK, if (r.next() < .6) GOLD else RED, true) { a, _ -> .95 - max(0.0, a) * .4 } }
    repeat(if (wide) 60 else 30) { val c = left + (right - left) * r.next(); val y = r.next() * high * .8; box(c, y, 1.0, 2.2, LANDMARK, .9, doubleArrayOf(RED, GOLD, PINK, 0.0, GREEN)[(r.next() * 5).toInt()]) }
}

/** Mangroves standing on their roots in the shallows. Drawn after the water. */
internal fun Brush.mangroves() {
    val was = map.tint; map.tint = LEAF; val n = ((right - left) / 19).toInt()
    repeat(n) { val x = left + (right - left) * (it + r.next()) / n; if (abs(x) < 24) return@repeat; val low = -5.0 - r.next() * 7; val s = 13 + r.next() * 7
        for (a in doubleArrayOf(-.42, -.24, -.08, .1, .27, .44)) for (k in 0..14) { val e = k / 14.0; at(x + a * s * (1 - e * e * .8), low + e * (8.5 + abs(a) * 3), TREE, .02) }
        repeat(8) { val a = r.next() * 6.28; val d = r.next() * s * .4; val q = s * (.2 + r.next() * .14); disc(x + cos(a) * d * 1.3, low + 9.5 + s * .3 + sin(a) * d * .5, q * 1.15, q * .85, TREE) { i, j -> max(0.0, .8 * (.5 - i * .3 + j * .55) + (r.next() - .5) * .35) } } }
    map.tint = was
}

/** A wooded rise with a level top, [flat] to each side, for a landmark that looks down on the town. */
internal fun Brush.rise(x: Double, high: Double, flat: Double) {
    for (i in 0 until w) { val a = (i - cx) / u - x; val q = 1 - ((abs(a) - flat).coerceAtLeast(0.0) / 34).pow(2); if (q <= 0) continue
        val top = high * q.pow(.7) + noise.n1(a * .13 + 500) * 1.6
        for (j in 0 until rnd(top * u)) { val y = j / u; map.raw(i, hy - 1 - j, Land.MID, if (y > top - 1.6) 2.1 else 1.05 + (noise.n2(a * .3 + 40, y * .4) - .5) * .9, (-a / 60).coerceIn(-.7, .7), map.tint) } }
    for (q in SIDES) repeat(4) { tree(x + q * (flat + 1 + it * 6.5 + r.next() * 4), high * (.72 - it * .2), 7 + r.next() * 5) }
}

/** A tongue of land from one side, with a house or two and trees, so the water narrows there. */
internal fun Brush.spit(k: Look, way: Int) {
    val was = map.tint; map.tint = if (k.sand) SAND else LEAF; val edge = if (way < 0) left else right; val long = (right - left) * (if (roomy) .3 else .42); val deep = 13.0
    fun tip(x: Double) = 1 - abs(x - edge) / long
    for (i in 0 until w) { val x = (i - cx) / u; val q = tip(x); if (q <= 0) continue
        val low = deep * (.35 + .65 * q.pow(.6)) + noise.n1(x * .16 + 700) * 2.4; val top = 5.0 * (1 - q.pow(.5)) + 3 + noise.n1(x * .1 + 720) * 1.6
        for (j in rnd(top * u)..rnd(low * u)) { val y = j / u; map.raw(i, hy + j, Land.NEAR, if (y > low - 1.2) .1 else if (y < top + 1.4) 2.0 else 1.35 + (noise.n2(x * .4, y * .7) - .5) * 1.1, 0.0, map.tint) } }
    val n = if (roomy) 4 else 3; repeat(n) { val q = .3 + .62 * (it + r.next() * .6) / n; val x = edge - way * long * (1 - q); if (it % 2 == 1) house(k, x, -7.4, 12 + r.next() * 4) else if (k.trees == Trees.PALM) palm(x, -7.0, 20 + r.next() * 10, TREE, r.next() * .3 - .15) else tree(x, -7.0, 11 + r.next() * 6) }
    map.tint = was
}
