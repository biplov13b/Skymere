// Adapted for Android from the chatcn "Pixel weather" component by Aaditya Chowdhury (https://chatcn.dev), used under the chatcn License.
// See assets/chatcn_LICENSE.txt. Not for redistribution as a component kit.
package com.biplov.skymere.art

import com.biplov.skymere.scene.SceneLayout
import com.biplov.skymere.scene.lerp
import com.biplov.skymere.scene.smooth
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow

/** Whole-number noise. The shader uses the same formula, so both agree cell for cell. */
internal fun hash(x: Int, y: Int): Double {
    var h = x * 374761393 + y * 668265263
    h = (h xor (h ushr 13)) * 1274126177
    return ((h xor (h ushr 16)).toLong() and 0xFFFFFFFFL).toDouble() / 4294967296.0
}
internal fun noise(x: Double, y: Double): Double {
    val xi = floor(x).toInt(); val yi = floor(y).toInt(); val u = smooth(0.0, 1.0, x - xi); val v = smooth(0.0, 1.0, y - yi)
    return lerp(lerp(hash(xi, yi), hash(xi + 1, yi), u), lerp(hash(xi, yi + 1), hash(xi + 1, yi + 1), u), v)
}
internal fun fbm(x: Double, y: Double) = noise(x, y) * .55 + noise(x * 2.1, y * 2.1) * .3 + noise(x * 4.3, y * 4.3) * .15

/** A smooth line through points: x, y, x, y. */
private fun ridge(vararg p: Double): (Double) -> Double = { x ->
    var i = 0; while (i < p.size - 4 && x > p[i + 2]) i += 2
    val k = smooth(p[i], p[i + 2], x) * .35 + ((x - p[i]) / (p[i + 2] - p[i])).coerceIn(0.0, 1.0) * .65
    lerp(p[i + 1], p[i + 3], k)
}

// Everything is laid out in units of two cells, 138 across, with the shore at 71. The first and last points
// of each ridge lie outside the original picture and only show in landscape.
private const val K = 2
private const val SHORE = 71.0
private val FAR = ridge(-135.0, 50.0, -112.0, 55.0, -96.0, 47.0, -84.0, 40.0, -76.0, 36.0, -66.0, 43.0, -52.0, 50.0, -36.0, 57.0,
    -10.0, 60.0, 8.0, 59.0, 20.0, 58.0, 28.0, 52.5, 35.0, 44.0, 41.0, 37.5, 47.0, 31.0, 54.0, 37.0, 61.0, 46.0, 70.0, 53.0, 82.0, 59.0,
    94.0, 59.0, 106.0, 52.0, 119.0, 45.0, 130.0, 50.0, 150.0, 57.0, 172.0, 50.0, 186.0, 41.0, 196.0, 47.0, 214.0, 55.0, 240.0, 58.0)
private val PEAKS = doubleArrayOf(-76.0, 47.0, 119.0, 186.0)
private val MID = ridge(-135.0, 54.0, -105.0, 59.0, -80.0, 63.0, -55.0, 66.0, -32.0, 62.0, -10.0, 58.0, 6.0, 60.5, 20.0, 63.5, 36.0, 65.0, 52.0, 67.5, 70.0, 67.5,
    88.0, 65.0, 104.0, 61.0, 120.0, 56.0, 150.0, 50.0, 172.0, 56.0, 200.0, 61.0, 240.0, 57.0)
private val NEAR = ridge(-135.0, 56.0, -100.0, 62.0, -78.0, 69.0, -64.0, 90.0, 40.0, 90.0, 72.0, 72.5, 82.0, 70.6, 96.0, 69.0, 112.0, 66.0, 124.0, 62.0, 150.0, 53.0, 176.0, 60.0, 204.0, 67.0, 240.0, 64.0)
const val HOUSE_X = 89.0
const val HOUSE_Y = 56.0

private fun spires(x: Double, pitch: Double, lo: Double, hi: Double, seed: Int): Double {
    var best = 0.0; val n0 = floor(x / pitch).toInt()
    for (n in n0 - 1..n0 + 1) {
        val c = (n + .5 + (hash(n, seed) - .5) * .7) * pitch
        best = max(best, lerp(lo, hi, hash(n, seed + 7).pow(1.6)) * (1 - abs(x - c) / (pitch * .85)))
    }
    return best
}

// x, foot, height, width
private val PINES = doubleArrayOf(113.0, 68.0, 17.0, 4.0, 119.0, 67.0, 21.0, 5.0, 126.0, 67.0, 18.0, 4.4, 132.0, 66.0, 24.0, 5.6, 137.0, 67.0, 19.0, 5.0, 84.0, 70.0, 12.0, 3.0,
    80.0, 71.0, 8.0, 2.4, 109.0, 69.0, 11.0, 2.8, 122.0, 69.0, 12.0, 3.0, 129.0, 70.0, 11.0, 3.0, 116.0, 70.0, 9.0, 2.6, 77.5, 71.0, 5.0, 1.7, 135.0, 71.0, 10.0, 3.0)
private val SMALL_PINES = doubleArrayOf(1.0, 69.0, 7.0, 2.0, 5.0, 70.0, 5.0, 1.6, 8.0, 70.0, 3.5, 1.2, 23.5, 70.0, 4.0, 1.3, 26.0, 70.0, 6.0, 1.8, 30.0, 70.0, 9.0, 2.4, 35.0, 70.0, 7.0, 2.0,
    39.0, 70.0, 4.0, 1.4, 41.5, 70.0, 3.0, 1.0, 58.0, 70.0, 4.0, 1.2, 60.5, 70.0, 3.0, 1.0)
/** Only seen in landscape, either side of the original picture. */
private val MORE_PINES = doubleArrayOf(145.0, 67.0, 22.0, 5.2, 152.0, 67.0, 17.0, 4.2, 157.0, 68.0, 20.0, 4.8, 165.0, 69.0, 14.0, 3.6, 171.0, 69.0, 18.0, 4.4, 180.0, 70.0, 11.0, 3.0, 188.0, 70.0, 14.0, 3.6,
    197.0, 70.0, 9.0, 2.6, 142.0, 71.0, 9.0, 2.8, 149.0, 71.0, 11.0, 3.0, 161.0, 71.0, 9.0, 2.6, 176.0, 71.0, 8.0, 2.4,
    -98.0, 67.0, 21.0, 5.0, -92.0, 68.0, 16.0, 4.0, -87.0, 69.0, 18.0, 4.4, -81.0, 70.0, 11.0, 3.0, -76.0, 70.0, 13.0, 3.2, -70.0, 71.0, 8.0, 2.4, -95.0, 71.0, 10.0, 3.0,
    -62.0, 70.0, 5.0, 1.6, -55.0, 70.0, 7.0, 2.0, -47.0, 70.0, 4.0, 1.4, -36.0, 70.0, 6.0, 1.8, -31.0, 70.0, 8.0, 2.2, -22.0, 70.0, 4.0, 1.4, -14.0, 70.0, 6.0, 1.8, -5.0, 70.0, 4.0, 1.4)

/** The lake: mountains, woods, cottage, jetty and the reeds in front. */
internal fun drawLake(l: SceneLayout, map: ArtMap) {
    val ox = l.originX; val water = l.horizon
    fun ux(x: Int) = (x - ox + .5) / K - .5
    fun uy(y: Int) = SHORE + (y - water + .5) / K - .5
    fun put(x: Int, y: Int, m: Int, b: Double, n: Double = 0.0) = map.raw(x, y, m, b, n)
    val s = l.landScale
    for (x in 0 until l.w) {
        val u = ux(x)
        val far = SHORE - (SHORE - FAR(u)) * s + (noise(u / 3.2, 7.0) - .5) * 3 + (noise(u / 1.1, 19.0) - .5) * 1.3
        val mid = MID(u) - spires(u, 1.7, .6, 3.4, 91)
        val near = NEAR(u) + (noise(u / 4, 33.0) - .5) * 1.4 - spires(u, 1.3, .1, 1.3, 41)
        val slope = (MID(u + 3) - MID(u - 3)) / 6
        val p = PEAKS.minBy { abs(u - it) }; val pi = p.toInt(); val lean = if (u < p) .55 else -.55
        for (y in 0 until water) {
            val v = uy(y); var m = Land.SKY; var b = 0.0; var n = 0.0
            if (v >= far) {
                val d = v - far
                val zig = (noise(v / 4.5, p) - .5) * 13 + (noise(u / 7, v / 9 + p) - .5) * 16 + (noise(v / 1.4, p + 3) - .5) * 2.6
                val side = ((u - p + zig - d * .15) / 1.8).coerceIn(-1.0, 1.0)
                val gully = (fbm(u / 5 + v / 7, v / 11) - .5) * .8
                val rib = (noise((u + v * lean) / 1.25, v / 6 + p) - .5) * .75
                val cap = 7.5 * s + (noise(u / 2.1, 51.0) - .5) * 9 + (noise((u + v * lean) / .9, 12.0) - .5) * 5 + side * 1.5
                val snow = pi != 119 && d < cap
                m = Land.FAR; b = if (snow) 2.45 + rib * .35 else 1.5 + d / s * .014 + gully * .4 + rib * .45
                n = side * (if (snow) 1.15 else .75) + gully * .9 + rib * .6
            }
            if (v >= mid) {
                val d = v - mid
                val tex = (noise(u / 1.1, v * 1.1) - .5) * .7 + (noise(u * 1.7, v * 1.4) - .5) * .4 + if (d < 1.6) -.25 else 0.0
                m = Land.MID; b = 1.1 + (d * .03).coerceIn(0.0, .35) + tex * .7; n = (slope * 1.6 + (fbm(u / 5, v / 3) - .5) * 1.7).coerceIn(-1.0, 1.0)
            }
            if (v >= near) {
                val d = v - near
                val tex = (noise(u / 1.6, v / .9) - .5) * .9 + (noise(u * 1.6, v * 1.6) - .5) * .4
                m = Land.NEAR; b = 1.15 - d * .035 + tex * .6; n = (.25 + (fbm(u / 6, v / 3 + 9) - .5) * 1.7).coerceIn(-1.0, 1.0)
            }
            if (y == water - 1 && m != Land.SKY) { b = .15; n = 0.0 } // a dark lip along the shore
            put(x, y, m, b, n)
        }
        for (y in water until l.h) put(x, y, Land.WATER, 1.0)
    }
    fun cx(u: Double) = floor(u * K + .5).toInt() + ox
    fun cy(v: Double) = floor((v - SHORE) * K + .5).toInt() + water

    // Boughs droop in tiers, ragged at the tips, brighter along each tier's upper edge.
    fun plant(list: DoubleArray, dark: Double) {
        for (q in list.indices step 4) {
            val u = list[q]; val h = floor(list[q + 2] * K + .5).toInt(); val w = list[q + 3] * K
            val px = cx(u); val by = cy(list[q + 1]); val r = Rng((px - ox) * 131 + h * 17); val tiers = if (h > 26) 6 else 4
            for (j in 0 until h) {
                val t = j / (h - 1.0); val tier = (j % tiers) / tiers.toDouble(); val reach = max(0.0, (t * .8 + tier * .27 - .03) * w)
                val a = floor(reach * (.82 + r.next() * .28) + .5).toInt(); val c = floor(reach * (.82 + r.next() * .28) + .5).toInt()
                for (k in -a..c) {
                    val e = if (k < 0) k / max(1, a).toDouble() else k / max(1, c).toDouble()
                    val droop = (tier * tiers - abs(e) * 1.6 + tiers) % tiers
                    put(px + k, by - h + j, Land.TREE, .2 - dark + (if (droop < 1.2) .34 else 0.0) + (r.next() - .5) * .34, e)
                }
            }
            for (j in 0 until 3) for (k in 0 until 2) put(px + k, by + j - 1, Land.TREE, 0.0)
        }
    }
    plant(PINES, 0.0); if (l.wide) plant(MORE_PINES, 0.0); plant(SMALL_PINES, .1)
    for (j in 0 until 28) for (i in 0 until 43) cottage(i, j)?.let { put(cx(HOUSE_X) + i, cy(HOUSE_Y) + j, it.first, it.second) }
    for (i in 74 * K until 90 * K) { put(i + ox, water, Land.WOOD, if (i % 4 == 0) .5 else 1.6); put(i + ox, water + 1, Land.WOOD, .3) }
    for (u in doubleArrayOf(74.5, 78.0, 81.5, 85.0, 88.5)) for (j in 2 until 6) put(cx(u), water + j, Land.WOOD, 0.0)
    if (!l.card) bank(l, map)
}

/** One cell of the cottage, on its plot of 43 by 28: what it is made of, and its tone. */
private fun cottage(i: Int, j: Int): Pair<Int, Double>? {
    val a = (i + .5) / 2; val b = (j + .5) / 2
    if (i in 29 until 33 && j in 19 until 26) return Land.WOOD to if (i == 32 && j == 22) 2.4 else .5
    if (hypot(i - 9.5, j - 12.0) < 1.6) return Land.GLASS to .3
    for (wx in intArrayOf(7, 22, 35)) if (i >= wx && i < wx + 5 && j in 18 until 23) return if (i == wx + 2 || j == 20) Land.SIDE to 1.6 else Land.GLASS to .3
    if (b >= 13) return if (a > .4 && a < 20.8) Land.ROOF to .1 else null
    if (b >= 8) {
        if (a > 1 && a < 9) return Land.WALL to if (j % 3 == 1) 2.5 else 2.85
        if (a >= 9 && a < 20) return Land.SIDE to if (j == 16) 1.3 else if (j % 3 == 1) 1.85 else 2.25
        return null
    }
    val gable = (b - 1.6) * .8 - abs(a - 5)
    if (gable > 0) return if (gable < 1) Land.ROOF to .12 else Land.WALL to 2.75
    if (b >= 2 && a >= 5 + (b - 1.6) * .8 && a < 18.2 + (b - 2) * .55) return Land.ROOF to when {
        b > 7.4 -> .1
        b < 2.6 -> 1.3
        j % 3 == 0 -> .3
        (i + (j / 3 % 2) * 3) % 6 == 0 -> .35
        else -> .82 + (hash(i shr 1, j) - .5) * .4
    }
    if (b < 1 && a > 14.5 && a < 18) return Land.ROOF to .35
    if (b < 4 && a > 15 && a < 17.5) return Land.SIDE to (if (a < 16.2) 2.0 else 1.2) - if (j % 3 == 2) .35 else 0.0
    return null
}

/** The bank in front with reeds and bulrushes, held to the left and right edges of any window. */
private fun bank(l: SceneLayout, map: ArtMap) {
    val across = l.w / 2.0 - 138
    // Left-hand reeds keep their distance to the left edge, right-hand ones to the right edge.
    fun top(u: Double): Double {
        val right = u - across
        return 105.2 - smooth(40.0, -8.0, u) * 9 - smooth(100.0, 150.0, right) * 4 + (noise(u / 5, 3.0) - .5) * 2.4 + (noise(u / 1.2, 5.0) - .5) * .9
    }
    fun row(v: Double) = floor((v - 105.0) * K + .5).toInt() + l.bank
    fun set(x: Int, y: Int) = map.raw(x, y, Land.BANK, 0.0)
    for (x in 0 until l.w) for (y in max(0, row(top((x + .5) / K - .5))) until l.h) set(x, y)
    val r = Rng(8)
    fun reed(u: Double, uh: Double, lean: Double, thick: Double = 0.0): Pair<Int, Int> {
        val y0 = row(top(u)); val h = floor(uh * K + .5).toInt()
        for (j in -1 until h) {
            val x = floor((u + lean * (max(0, j) / h.toDouble()).pow(2)) * K + .5).toInt()
            set(x, y0 - j); if (j < h * thick) set(x + 1, y0 - j)
        }
        return floor((u + lean) * K + .5).toInt() to y0 - h
    }
    repeat(64) { reed(r.next() * 46, 2.5 + r.next() * 7.5, (r.next() - .5) * 6, .45) }
    val middle = max(0.0, 54 + across)
    repeat((26 * middle / 54 + .5).toInt()) { reed(44 + r.next() * middle, .8 + r.next() * 2, (r.next() - .5) * 2) }
    repeat(42) { reed(97 + across + r.next() * 41, 1.5 + r.next() * 5.5, (r.next() - .5) * 5, .4) }
    val rushes = doubleArrayOf(9.0, 18.0, 2.0, 14.0, 23.0, 3.0, 20.0, 16.0, -2.0, 27.0, 12.0, 2.0, 5.0, 14.0, -1.5, 128.0 + across, 13.0, -2.0, 133.0 + across, 10.0, 2.0)
    for (i in rushes.indices step 3) {
        val (tx, ty) = reed(rushes[i], rushes[i + 1], rushes[i + 2], .6)
        for (j in 0 until 10) for (k in -1..1) if (k == 0 || j in 1..8) set(tx + k, ty + j)
        for (j in 1 until 4) set(tx, ty - j)
    }
}
