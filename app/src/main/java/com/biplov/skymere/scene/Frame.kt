// Adapted for Android from the chatcn "Pixel weather" component by Aaditya Chowdhury (https://chatcn.dev), used under the chatcn License.
// See assets/chatcn_LICENSE.txt. Not for redistribution as a component kit.
package com.biplov.skymere.scene

import com.biplov.skymere.art.ArtMap
import com.biplov.skymere.art.City
import com.biplov.skymere.art.HOUSE_X
import com.biplov.skymere.art.HOUSE_Y
import com.biplov.skymere.art.Land
import com.biplov.skymere.art.Rng
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * One picture of the scene, ready for the graphics chip: [values] sets light and weather, [cells] holds everything small that moves.
 * Cell bytes: tone under the water's reflection (stars, birds), tone on the water (rings, boat), what falls (rain, snow, lightning), ink on top.
 */
class Frame(private val l: SceneLayout, private val map: ArtMap, seed: Int, look: com.biplov.skymere.art.Look? = null) {
    val values = FloatArray(COUNT * 4)
    val cells = ByteArray(l.w * l.h * 4)
    lateinit var palette: Palette; private set
    private val lake = City.of(seed) == null && look == null
    /** How many rows further up the picture is shown, to make room for the week. */
    var lift = 0; private set
    private val overlay = Overlay(l, cells)
    private val rows = l.floor - l.horizon
    private val water = l.horizon

    private class Star(val x: Int, val y: Int, val m: Double, val ph: Double)
    private class Drop(val x: Double, val y: Double, val v: Double, val near: Boolean)
    private class Ring(val x: Double, val y: Double, val ph: Double, val per: Double)
    private class Flake(val x: Double, val y: Double, val v: Double, val sway: Double, val size: Double)
    private val r = Rng(77)
    private val starRows = (l.horizon * .7324).toInt()
    private val stars = List((190.0 * l.w * starRows / (276 * 104) + .5).toInt()) { Star(floor(r.next() * l.w).toInt(), floor(r.next() * starRows).toInt(), r.next(), r.next()) }
    private val area = l.w * l.floor / (276.0 * 216)
    private val drops = List((400 * area + .5).toInt()) { Drop(it * .61803 % 1 * (l.w + 28 + l.floor * 52 / 216.0), r.next() * l.floor, (74 + r.next() * 24) * 2, r.next() > .55) }
    private val rings = (32.0 * l.w * rows / (276 * 74) + .5).toInt().let { n -> List(n) { Ring(8 + it * .61803 % 1 * (l.w - 16), 6 + (it + r.next()) / n * (rows - 12), r.next(), .6 + r.next() * .3) } }
    private val flakes = List((420 * area + .5).toInt()) { Flake(it * .61803 % 1 * l.w, r.next() * l.floor, (7 + r.next() * 9) * 2, r.next() * 6.28, r.next()) }

    /** Clouds for the shader: one row each, 20 four-number cells: x, y, drift, scale, then 19 puffs as x, y, radius and the cloud's seed. */
    val clouds: FloatArray
    val cloudCount: Int

    init {
        val base = arrayOf(doubleArrayOf(6.0, 45.0, 5.5, 1.15, 3.0), doubleArrayOf(62.0, 42.0, 1.6, .8, 5.0), doubleArrayOf(100.0, 51.0, 3.2, .9, 9.0),
            doubleArrayOf(130.0, 49.0, 5.0, 1.0, 12.0), doubleArrayOf(-34.0, 43.0, 4.6, 1.0, 21.0), doubleArrayOf(-74.0, 47.0, 4.0, .9, 27.0))
        val all = base.toList() + if (l.wide) base.flatMap { (x, y, d, s, seed) -> listOf(doubleArrayOf(x - 143, y + 2, d, s, seed + 40), doubleArrayOf(x + 131, y - 2, d, s, seed + 80)) } else emptyList()
        cloudCount = all.size; clouds = FloatArray(all.size * 80)
        all.forEachIndexed { row, (x, y, drift, scale, seed) ->
            val s = scale * lerp(1.0, l.landScale, .6); val c = Rng(seed.toInt()); val puffs = ArrayList<DoubleArray>(); val top = .3 + c.next() * .4
            for (i in 0 until 7) {
                val u = i / 6.0; val hump = max(0.0, 1 - abs(u - top) * 2.1)
                puffs += doubleArrayOf((u - .5) * 36 * s + (c.next() - .5) * 3, -(hump * 5.5 + c.next() * 1.5) * s, (2.4 + hump * 3.6 + c.next() * 2) * s)
            }
            repeat(12) { // small billows riding on the big ones
                val p = puffs[floor(c.next() * 7).toInt()]; val an = -PI * (.1 + c.next() * .8)
                puffs += doubleArrayOf(p[0] + cos(an) * p[2] * .8, p[1] + sin(an) * p[2] * .8, p[2] * (.28 + c.next() * .2))
            }
            fun set(i: Int, vararg v: Double) = v.forEachIndexed { k, n -> clouds[row * 80 + i * 4 + k] = n.toFloat() }
            set(0, x, 71 - (71 - y) * l.landScale * (if (l.wide) .8 else 1.0), drift, s); puffs.forEachIndexed { i, p -> set(i + 1, p[0], p[1], p[2], seed) }
        }
    }

    /** Highest the sun may stand over the shore, in units, so it never sits behind the place name or the temperature. */
    private fun zenith(lift: Int) = min(52 * l.skyScale, (l.horizon - lift - (if (l.wide) l.nameY + 26 else max(l.digitsBottom, l.quietY) + 26)) / 2.0).let { if (l.card) l.horizon * .34 else if (l.horizon == 142) 52.0 else it.coerceAtLeast(6.0) }
    /** Sun and moon shrink with a small picture. */
    private val disc = if (l.card) .5 else 1.0

    /** Takes the digits and bars out of [cells] again, for a last picture of a day that is about to dissolve. */
    fun hush() { for (i in 3 until cells.size step 4) cells[i] = 0 }

    fun draw(m: SceneMotion) {
        val rise = m.rise; lift = floor(l.lift * rise + .5).toInt(); val zenith = zenith(0).let { it + (min(it, zenith(l.lift)) - it) * rise }
        val day = m.day; val h = m.hour.coerceIn(0.0, 24.0); val s = day.solar(h); val w = day.levels(h); val p = m.palette(); palette = p
        val t = m.worldTime; val flash = m.flash
        val night = nightAt(s)
        // A little mist lies on the lake through every night.
        val mist = max(w.fog, .15 * if (s > 8.4) smooth(8.4, 24.0, s) else 1 - smooth(4.6, 6.4, s))
        // Fog that stays into the day, or lies there at night, swallows more than the shore. Early mist stays low.
        val murk = w.fog * max(smooth(8.4, 9.6, s) * (1 - smooth(18.4, 20.0, s)), night * .75)
        val lamp = lampAt(s, max(w.rain, max(w.snow, murk)))
        val fair = fairAt(s) * (1 - smooth(.55, 1.0, w.storm)) * (1 - murk)
        val lit = (1 - night) * (1 - w.storm * .85) * (1 - murk * .7)
        val settled = day.settled(h)
        // Sun and moon on the original picture, then stretched to this window. Discs move a whole cell at a time, so they stay round.
        // In the small widget they pass between the words and the temperature.
        val to = l.digitsLeft / 2.0 - 6; val from = min(l.quietX / 2.0 + 8, to); val across = to - from
        fun column(x: Double) = floor((if (l.card) from + x / 98 * across else x * l.w / 276.0) * 2 + .5) / 2 - l.originX / 2.0
        fun row(y: Double) = floor((71 - (71 - y) / 52 * zenith) * 2 + .5) / 2
        val st = (s - 6) / 14; val sunX = lerp(8.0, 90.0, st) + 10 * sin(PI * st.coerceIn(0.0, 1.0)); val sunY = 62 - 43 * sin(PI * st.coerceIn(-.2, 1.2))
        val mt = ((if (s < 12) s + 24 else s) - 18.6) / 11.4; val moonX = lerp(14.0, 88.0, mt); val moonY = 64 - 40 * sin(PI * mt.coerceIn(-.2, 1.2))
        val sunUp = st > -.1 && st < 1.1; val moonUp = mt > -.05 && mt < 1.05
        val sx = column(sunX); val sy = row(sunY); val mx = column(moonX); val my = row(moonY)
        val day0 = s > 5 && s < 20.6
        val smoke = if (lake) (lamp * (1 - w.rain * .6) + mist * .5).coerceIn(0.0, 1.0) else 0.0
        var i = 0
        fun put(vararg v: Double) { for (x in v) values[i++] = x.toFloat() }
        fun Boolean.n() = if (this) 1.0 else 0.0
        put(l.w.toDouble(), l.h.toDouble(), water.toDouble(), l.floor.toDouble())
        put(l.originX.toDouble(), l.skyScale, l.landScale, rows.toDouble())
        put(sx, sy, (8.2 + (1 - ((58 - floor(sunY * 2 + .5) / 2) / 34).coerceIn(0.0, 1.0)) * 2.4) * disc, sunUp.n())
        put(mx, my, 7.45 * disc, moonUp.n())
        put(p.tone(T.TOP), p.tone(T.HORIZON), p.tone(T.CURVE), p.tone(T.GAIN))
        put(p.tone(T.LIFT), p.tone(T.HAZE), p.tone(T.GLOW), p.tone(T.HALO))
        put(p.tone(T.CLOUD), p.tone(T.MIST), p.tone(T.GLITTER), night)
        put(w.storm, w.rain, w.snow, w.wind)
        put(w.fog, mist, murk, lamp)
        put(fair, lit, ((floor(sunX * 2 + .5) / 2 - 66) / 40).coerceIn(-1.0, 1.0), ((floor(moonX * 2 + .5) / 2 - 66) / 40).coerceIn(-1.0, 1.0))
        put(max(night, smooth(18.3, 19.0, s)), settled, settled * (1 - night * .45), flash)
        put(h, t % 9.6, m.negative.n(), p.wave) // every wave repeats within 9.6 seconds
        put((if (day0) sunX else moonX) * l.w / 138.0, water - (71 - if (day0) sunY else moonY) / 52 * zenith * 2, 340 * max(1.0, hypot(l.w.toDouble(), l.h.toDouble()) / 396), smoke)
        put((l.quietX - l.originX) / 2.0, HOUSE_X + 16.2, HOUSE_Y - .6, cloudCount.toDouble())
        put(71 - (l.horizon - l.quietY - lift) / 2.0, 0.0, 0.0, 0.0)
        cells.fill(0)
        stars(night * (1 - w.storm * 1.3).coerceIn(0.0, 1.0) * (1 - w.fog * .95), t, mx, my)
        birds(s, lit * (1 - w.snow), t)
        if (w.rain > .02) rings(w.rain, m.rainTime)
        if (lake) boat(t, max(w.rain, w.wind), night, w.storm)
        if (w.rain > .02) rain(w.rain, m.rainTime)
        if (w.snow > .02) snow(w.snow, t)
        if (m.sinceStrike < .4) bolt()
        overlay.draw(m, lift, rise)
    }

    private fun under(x: Int, y: Int, tone: Double) {
        if (x < 0 || x >= l.w || y < 0 || y >= water || map.material(x, y) != Land.SKY) return
        cells[(y * l.w + x) * 4] = (1 + tone / 3.2 * 254 + .5).toInt().toByte()
    }
    /** [way] 0 lightens to [tone], 1 sets it, 2 darkens to it. */
    private fun onWater(x: Int, y: Int, tone: Double, way: Int) {
        if (x !in 0 until l.w || y !in 0 until l.h) return
        cells[(y * l.w + x) * 4 + 1] = (1 + way * 80 + (tone / 3.2 * 79 + .5).toInt().coerceIn(0, 79)).toByte()
    }
    private fun falling(x: Int, y: Int, code: Int) { if (x in 0 until l.w && y in 0 until l.h) cells[(y * l.w + x) * 4 + 2] = code.toByte() }

    private fun stars(starry: Double, t: Double, moonX: Double, moonY: Double) {
        if (starry <= .02) return
        for (s in stars) {
            if (s.y < l.quietY + lift && s.x < l.quietX || s.m > starry * 1.15 - .1) continue
            val ux = (s.x - l.originX + .5) / 2 - .5; val uy = 71 + (s.y - water + .5) / 2 - .5
            if (hypot(ux - moonX, uy - moonY) < 10.45) continue
            val twinkle = (s.ph + t / 2.4) % 1
            under(s.x, s.y, if (s.m < .22) 3.2 else if (twinkle < .16) 1.4 else if (s.m < .6) 2.9 else 2.1)
            if (s.m >= .1) continue
            val arm = if (s.m < .04) 2 else 1
            for (a in 1..arm) { val v = if (a < arm) 3.0 else 2.0; under(s.x + a, s.y, v); under(s.x - a, s.y, v); under(s.x, s.y + a, v); under(s.x, s.y - a, v) }
        }
    }

    /** A few birds, early and late. */
    private fun birds(s: Double, light: Double, t: Double) {
        val when0 = smooth(5.8, 6.8, s) * (1 - smooth(8.4, 9.6, s)) + smooth(17.4, 18.4, s) * (1 - smooth(20.0, 20.6, s))
        if (light * when0 <= .4) return
        for (n in 0 until BIRDS.size / 2) {
            val px = floor(((BIRDS[n * 2] + t * 16.25) % (l.w / 2.0 + 18) - 9) * 2).toInt()
            val py = water + floor(((BIRDS[n * 2 + 1] - 71) * l.landScale + sin(t * 2.618 + n) * 1.2) * 2 + .5).toInt()
            val wings = if (floor(t * 6 + n * 1.7).toInt() % 4 < 2) WINGS_UP else WINGS_DOWN
            for (q in wings.indices step 2) under(px + wings[q], py + wings[q + 1], 0.0)
        }
    }

    private fun rings(rain: Double, t: Double) {
        for (k in 0 until (rings.size * rain + .5).toInt()) {
            val p = rings[k]; val cycle = floor(t / p.per + p.ph); val a = (t / p.per + p.ph) % 1
            val cx = (p.x + cycle * 74) % l.w; val near = p.y / (rows - 6.0); val y0 = water + p.y; val rx = (.8 + a * (2.2 + near * 6)) * 2; val ry = rx * (.26 + near * .1)
            val steps = ceil(rx * 5).toInt()
            for (q in 0 until steps) {
                val an = q / steps.toDouble() * PI * 2; val x = floor(cx + cos(an) * rx + .5).toInt(); val y = floor(y0 + sin(an) * ry + .5).toInt()
                if (x in 0 until l.w && y >= water + 2 && y < l.floor && map.material(x, y) == Land.WATER) onWater(x, y, 3.2 - a * 1.5, 0)
            }
            if (a < .2) {
                val x = floor(cx.coerceIn(1.0, l.w - 2.0) + .5).toInt(); val y = floor(y0 + .5).toInt() - if (a < .1) 4 else 2
                onWater(x, y, 3.0, 1); onWater(x, y + 1, 3.0, 1); onWater(x + if (a < .1) 1 else -1, y + 1, 2.6, 1)
            }
        }
    }

    /** The rowing boat, tugging at its mooring. */
    private fun boat(t: Double, rough: Double, night: Double, storm: Double) {
        val by = water + (rows * .2163 + .5).toInt() + if (rough > .4 && sin(t * 5.235) > 0) 1 else 0; val bx = 102 + l.originX; val wood = lerp(2.9, 1.5, max(night, storm * .6))
        fun paint(c: Char): Double? = when (c) {
            'h' -> wood
            'm' -> wood * .55
            's' -> wood * .75
            'k' -> .2
            'L', 'R' -> lerp(2.6, 1.3, night)
            else -> null
        }
        BOAT.forEachIndexed { j, line -> line.forEachIndexed { k, c -> paint(c)?.let { onWater(bx + k, by + j, it, 1) } } }
        for (j in 0 until 3) for (k in 4 + j until 22 - j) if (j < 2 || k % 3 != 0) onWater(bx + k + floor(sin(t * 5.235 + k * .5 + j) * 1.2 + .5).toInt(), by + 6 + j, .5 + j * .3, 2)
    }

    /** Nothing falls over the place name or the temperature. */
    private fun clear(x: Int) = lift + if (x >= l.digitsLeft - 10) l.digitsBottom + 4 else l.quietY

    private fun rain(rain: Double, t: Double) {
        for (k in 0 until (drops.size * rain + .5).toInt()) {
            val p = drops[k]; val y = floor((p.y + t * p.v) % l.floor).toInt()
            val length = if (p.near) 11 else 6
            for (j in 0 until length) {
                val yy = y - j; val xx = floor(p.x - 28 - yy * .34 + .5).toInt()
                if (yy < clear(xx) || yy >= l.floor - 1 || xx < 0 || xx >= l.w || map.material(xx, yy) == Land.BANK) continue
                falling(xx, yy, min(3, cells[(yy * l.w + xx) * 4 + 2] + if (p.near) 2 else 1))
            }
        }
    }

    private fun snow(snow: Double, t: Double) {
        for (k in 0 until (flakes.size * snow + .5).toInt()) {
            val p = flakes[k]; val y = floor((p.y + t * p.v) % l.floor).toInt(); val x = floor((p.x + sin(t * 1.3 + p.sway) * 5 + l.w) % l.w + .5).toInt()
            if (y < clear(x)) continue
            val size = if (p.size > .86) 3 else if (p.size > .5) 2 else 1 // near ones are small crosses, far ones a single cell
            for (j in 0 until size) for (i in 0 until size) if ((size != 3 || j == 1 || i == 1) && y + j < l.floor - 1) falling(x + i, y + j, if (size == 1) 4 else 5)
        }
    }

    /** Straight runs, hard kicks, tapering to the ridge. */
    private fun bolt() {
        val reach = l.landScale
        fun line(p: DoubleArray, w0: Double, w1: Double) {
            val n = p.size / 2 - 1
            for (k in 0 until n) {
                fun x(i: Int) = p[i * 2] * 2 + l.originX
                fun y(i: Int) = water - (71 - p[i * 2 + 1]) * reach * 2
                val steps = ceil(max(abs(y(k + 1) - y(k)), abs(x(k + 1) - x(k)))).toInt()
                for (j in 0..steps) {
                    val f = j / steps.toDouble()
                    for (i in 0 until max(1, floor(lerp(w0, w1, (k + f) / n) + .5).toInt())) falling(floor(lerp(x(k), x(k + 1), f) + .5).toInt() + i, floor(lerp(y(k), y(k + 1), f) + .5).toInt(), 5)
                }
            }
        }
        line(doubleArrayOf(67.0, 12.0, 60.0, 21.0, 58.0, 25.0, 65.0, 25.5, 58.0, 34.0, 54.0, 39.0, 61.0, 39.5, 54.0, 50.0, 49.0, 57.0), 7.0, 1.0)
        line(doubleArrayOf(57.0, 40.0, 66.0, 51.0, 64.0, 51.5, 68.0, 57.0), 3.0, 1.0); line(doubleArrayOf(60.0, 22.0, 50.0, 30.0, 51.0, 31.0, 43.0, 37.0), 2.0, 1.0)
    }

    companion object {
        /** Groups of four numbers in [values]; the shader's F. */
        const val COUNT = 15
        private val BIRDS = doubleArrayOf(70.0, 34.0, 63.0, 31.0, 59.0, 36.0, 52.0, 33.0, 47.0, 38.0)
        private val WINGS_UP = intArrayOf(-4, -3, -3, -2, -2, -1, -1, -1, 0, 0, 1, -1, 2, -1, 3, -2, 4, -3, 0, 1)
        private val WINGS_DOWN = intArrayOf(-4, 2, -3, 1, -2, 0, -1, 0, 0, 0, 1, 0, 2, 0, 3, 1, 4, 2, 0, 1)
        private val BOAT = listOf("LL......................RR", "LLh....ss......ss.....hhRR", ".hhhhhhhhhhhhhhhhhhhhhhhh.", "..mmmmmmmmmmmmmmmmmmmmmm..", "...hhhhhhhhhhhhhhhhhhhh...", "....kkkkkkkkkkkkkkkkkk....")
    }
}
