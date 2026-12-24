package com.biplov.skymere.art

import com.biplov.skymere.scene.SceneLayout
import kotlin.math.floor

/** What a cell of the finished picture is made of, nearer and nearer. The shader decides how each reacts to light and weather. */
object Land {
    const val SKY = 0; const val FAR = 1; const val MID = 2; const val NEAR = 3; const val TREE = 4; const val BANK = 5
    const val WALL = 6; const val SIDE = 7; const val ROOF = 8; const val GLASS = 9; const val WOOD = 10
    const val WATER = 12; const val BUILDING = 13; const val LANDMARK = 14; const val WIRE = 15
}

/** What the cities are drawn with. [ArtMap.put] turns these into [Land]. */
object Mat {
    const val SKY = 0; const val MOUNTAIN = 1; const val FAR_HILL = 2; const val SHORE = 3; const val TREE = 4
    const val ROOF = 6; const val WINDOW = 7; const val WATER = 8; const val BANK = 9
    const val BOAT = 10; const val BUILDING = 12; const val LANDMARK = 13; const val WIRE = 14
}

/** Landmark colours that hold in every weather. */
/** Quiet colours for land, stronger by day than by night. */
const val LEAF = 6
const val SAND = 7

object Accent { const val RED = 1.0; const val PINK = .5; const val GOLD = -.5; const val GREEN = -1.0 }

/** Small seeded generator (mulberry32), so a place looks the same on every phone. */
class Rng(private var s: Int) {
    fun next(): Double {
        s += 0x6D2B79F5
        var t = (s xor (s ushr 15)) * (1 or s)
        t = (t + (t xor (t ushr 7)) * (61 or t)) xor t
        return ((t xor (t ushr 14)).toLong() and 0xFFFFFFFFL).toDouble() / 4294967296.0
    }
}

class Noise(r: Rng) {
    private val table = FloatArray(4096) { r.next().toFloat() }
    fun n1(x: Double): Double {
        val i = floor(x); val f = x - i; val s = f * f * (3 - 2 * f); val k = i.toLong().toInt()
        return table[k and 4095] * (1 - s) + table[(k + 1) and 4095] * s
    }
    fun f1(x: Double) = n1(x) * .5 + n1(x * 2.1 + 50) * .27 + n1(x * 4.4 + 90) * .15 + n1(x * 9 + 20) * .08
    fun n2(x: Double, y: Double): Double {
        val j = floor(y); val f = y - j; val s = f * f * (3 - 2 * f)
        return n1(x + j * 57.3) * (1 - s) + n1(x + (j + 1) * 57.3) * s
    }
}

/** The land of one place, 4 bytes a cell: tone (0 to 3.2), material, how far the face turns right (-2 to 2), accent colour (0 for none). */
class ArtMap(val w: Int, val h: Int) {
    val rgba = ByteArray(w * h * 4).also { for (i in 2 until it.size step 4) it[i] = 128.toByte() }

    fun material(x: Int, y: Int) = rgba[(y * w + x) * 4 + 1].toInt()

    fun raw(x: Int, y: Int, m: Int, tone: Double, turn: Double = 0.0, hue: Int = 0) {
        if (x < 0 || y < 0 || x >= w || y >= h) return
        val i = (y * w + x) * 4
        rgba[i] = (tone / 3.2 * 255 + .5).coerceIn(0.0, 255.0).toInt().toByte()
        rgba[i + 1] = m.toByte()
        rgba[i + 2] = (turn * 63.5 + 128.5).coerceIn(0.0, 255.0).toInt().toByte()
        rgba[i + 3] = hue.toByte()
    }

    /** Colour of hills, trees and shore as they are drawn: 0 none, [LEAF] or [SAND]. */
    var tint = 0

    /** City drawing: brightness runs 0 to 1, [n] a slope, or an [Accent] on landmarks. */
    fun put(x: Int, y: Int, m: Int, brightness: Double = .5, n: Double = 0.0) {
        val t = brightness.coerceIn(0.0, 1.0)
        when (m) {
            Mat.SKY -> raw(x, y, Land.SKY, 0.0)
            Mat.MOUNTAIN -> raw(x, y, Land.FAR, if (t > .4) 2.45 else 1.35 + t, n * 1.3, if (t > .4) 0 else tint)
            Mat.FAR_HILL -> raw(x, y, Land.MID, .85 + t * .6, n, tint)
            Mat.SHORE -> raw(x, y, Land.NEAR, .1 + t * 1.25, 0.0, tint)
            Mat.TREE -> raw(x, y, Land.TREE, t * .85, n, tint)
            Mat.ROOF -> raw(x, y, Land.ROOF, t * 1.1)
            Mat.WINDOW -> raw(x, y, Land.GLASS, .8)
            Mat.WATER -> raw(x, y, Land.WATER, 1.0)
            Mat.BANK -> raw(x, y, Land.BANK, if (t > .9) 1.0 else 0.0)
            Mat.BOAT -> raw(x, y, Land.WOOD, t * 3)
            Mat.BUILDING -> raw(x, y, Land.BUILDING, t * 3)
            Mat.WIRE -> raw(x, y, Land.WIRE, .45)
            else -> raw(x, y, Land.LANDMARK, t * 3, 0.0, if (n > .8) 1 else if (n > .2) 2 else if (n < -.8) 4 else if (n < -.2) 3 else 0)
        }
    }

    fun put(x: Double, y: Double, m: Int, t: Double = .5, n: Double = 0.0) = put(x.toInt(), y.toInt(), m, t, n)
}

/** The picture for a place: a city with its landmark, the look worked out from its surroundings, or the lake. */
fun drawLand(l: SceneLayout, seed: Int, look: Look? = null): ArtMap {
    val map = ArtMap(l.w, l.h); val city = City.of(seed)
    if (city == null && look != null) { val r = Rng(seed); drawRegion(look, Brush(map, l.horizon, l.bank, l.unit, l.w * (.28 + r.next() * .44), r, Noise(r), false)) }
    else if (city == null) drawLake(l, map) else { val r = Rng(seed); val noise = Noise(r); drawCity(city, Brush(map, l.horizon, l.bank, l.unit * if (l.card && city == City.KAWAGUCHIKO) .78 else 1.0, l.w * city.x(l.w, l.h), r, noise, false)) }
    return map
}

/** Half always rounds up, so shapes keep one-cell symmetry on both sides of zero. */
internal fun rnd(v: Double): Int = floor(v + .5).toInt()
