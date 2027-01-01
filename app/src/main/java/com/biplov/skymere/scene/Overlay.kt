// Adapted for Android from the chatcn "Pixel weather" component by Aaditya Chowdhury (https://chatcn.dev), used under the chatcn License.
// See assets/chatcn_LICENSE.txt. Not for redistribution as a component kit.
package com.biplov.skymere.scene

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Bars, marker, temperature and Mumbai's train. Writes the last byte of each cell of [out]: 0 for nothing, 1 to 4 for an ink, 5 for the train's red.
 * Inks, not colours, so new colours sweep over the digits too.
 */
class Overlay(private val l: SceneLayout, private val out: ByteArray) {
    private fun dot(x: Int, y: Int, ink: Int) { if (x in 0 until l.w && y in 0 until l.h) out[(y * l.w + x) * 4 + 3] = (ink + 1).toByte() }
    private fun rect(x: Int, y: Int, w: Int, h: Int, ink: Int) { for (j in y until y + h) for (i in x until x + w) dot(i, j, ink) }
    private fun round(v: Double) = floor(v + .5).toInt()

    /** The picture is shown [lift] rows further up, [rise] of the way to the open week. What must stay put on the screen is drawn that much lower. */
    fun draw(m: SceneMotion, lift: Int = 0, rise: Float = 0f) {
        if (m.place.train && !l.card) train(m)
        if (!m.place.known) return
        val gone = max(m.veil / .6, m.faded); if (gone < 1) temperature(m.temperature, gone, l.digitsY + lift + m.pull.drop)
        val away = max(rise * 2.5, m.hush.toDouble()); if (away < 1 && !l.card) strip(m, l.barBase + lift - round((l.h - l.strip) * rise.toDouble()), away)
    }

    /** The bars stand on row [base], and [gone] of them has dissolved. */
    private fun strip(m: SceneMotion, base: Int, gone: Double) {
        fun dot(x: Int, y: Int, ink: Int) { if (gone == 0.0 || screen(x, y) > gone) this.dot(x, y, ink) }
        val day = m.day; val h = m.hour.coerceIn(0.0, 24.0); val thumb = l.barX(h); val since = min(m.sinceStrike, 1.1) * 1000
        val pitch = (l.barEnd - l.barStart) / 24.0; val bar = if (l.wide) max(6, min(9, round(pitch * .58))) else max(3, round(pitch * .6))
        for (i in 0..day.last) {
            val c = l.barX(i.toDouble()); val far = abs(c - thumb) / 10; val x = round(c - bar / 2.0)
            val swell = exp(-far * far * .42) * 2.2
            val rumble = if (since < 1100) sin(since / 46 - far * 1.5) * 2.6 * exp(-since / 260) * exp(-far * .13) else 0.0 // thunder runs out through the bars
            val duck = ((far - .95 - (bar - 6) * .05) / .6).coerceIn(0.0, 1.0) // bars sink as the marker passes over them
            val tall = round(max(2.0, 2.6 + m.pull.bar(i, day.rise(i) + swell) + rumble) * duck * 2)
            val now = day.levels(i.toDouble()); val falls = max(now.rain, now.snow) > .3
            for (j in 0 until tall) for (k in 0 until bar) if (!falls || (j + k) and 1 == 0 || j == tall - 1) dot(x + k, base - 1 - j, if (i < h) 2 else 1)
        }
        val now = day.levels(h); val rain = now.rain; val night = nightAt(day.solar(h))
        val r = (4.6 + m.press * .9 - rain * .1) * 2; val cx = round(thumb - .5); val cy = base - 17 + m.pull.sink
        fun half(dy: Double, r: Double): Double {
            val circle = if (abs(dy) > r) -1.0 else sqrt(r * r - dy * dy)
            if (dy >= 0) return circle
            val tip = r * 1.56; val drop = if (dy < -tip) -1.0 else r * (1 - (-dy / tip).pow(1.45))
            return lerp(circle, drop, max(rain, min(.9, rain * 2.2))) // even a drizzle reads as a drop
        }
        fun flake(x: Double, y: Double): Boolean {
            if (hypot(x, y) > r * 1.12) return false
            for (a in 0 until 3) {
                val an = a * PI / 3 + PI / 2; val along = abs(x * cos(an) + y * sin(an)); val side = abs(y * cos(an) - x * sin(an))
                if (side < .9 || along > r * .5 && abs(along - r * .5 - side) < .84 && side < r * .36) return true
            }
            return false
        }
        for (y in -22..16) for (x in -18..18) {
            if (abs(x) > half(y.toDouble(), r + 2.8)) continue
            var k = if (abs(x) <= half(y.toDouble(), r)) 3 else 0
            if (now.snow > .15) k = if (flake(x.toDouble(), y.toDouble())) 3 else 0
            else if (k > 0 && night > .5 && rain < .15 && hypot(x - 5.2, y + 3.6) < r * .82) k = 0
            dot(cx + x, cy + y, k)
        }
    }

    /** Numerals roll like a mileage counter, dissolve above and below, and carry a hard shadow. [gone] of them has dissolved altogether. */
    private fun temperature(value: Double, gone: Double, y0: Int) {
        val v = abs(value); val ones = v % 10
        val tens = floor(v / 10) + (ones - 9).coerceIn(0.0, 1.0); val hundreds = floor(v / 100) + (v % 100 - 99).coerceIn(0.0, 1.0)
        val s = l.digitScale; val x0 = l.digitsRight
        /** Draws a [w] by [h] shape whose full-size left edge is [left] cells before the right margin. */
        fun shape(left: Int, top: Int, w: Int, h: Int, on: (Int, Int, Int, Int) -> Boolean) {
            for (pass in 0..1) for (y in 0 until round(h * s)) for (x in 0 until round(w * s)) {
                val shift = if (pass == 0) 2 else 0
                val px = x0 - round(left * s) + x + shift; val py = y0 + round(top * s) + y + shift
                if (on(min(w - 1, (x / s).toInt()), min(h - 1, (y / s).toInt()), px, py) && (gone == 0.0 || screen(px, py) > gone)) dot(px, py, pass * 3)
            }
        }
        fun column(left: Int, pos: Double, blank: Boolean) {
            val off = round(pos * Digits.ROLL)
            shape(left, -Digits.FEATHER, Digits.W, Digits.H + 2 * Digits.FEATHER) { x, yy, px, py ->
                val y = yy - Digits.FEATHER; val row = y + off; val n = Math.floorDiv(row, Digits.ROLL); val gy = row - n * Digits.ROLL
                val edge = if (y < 0) (Digits.FEATHER + y) / Digits.FEATHER.toDouble() else if (y >= Digits.H) (Digits.H + Digits.FEATHER - y) / Digits.FEATHER.toDouble() else 1.0
                gy < Digits.H && n >= 0 && !(blank && n == 0) && Digits.on(n % 10, x, gy) && (edge == 1.0 || screen(px, py) <= edge * .8)
            }
        }
        if (hundreds > 0) column(140, hundreds, true)
        column(100, tens, true); column(60, ones, false)
        shape(Digits.RING, 0, Digits.RING, Digits.RING) { x, y, _, _ -> Digits.ring(x, y) }
        if (floor(value + .5) < 0) shape((if (v >= 99.5) 140 else if (v >= 9.5) 100 else 60) + 30, 28, 22, 8) { _, _, _, _ -> true }
    }

    private fun train(m: SceneMotion) {
        fun q(v: Int) = round(v * l.unit)
        val seconds = if (m.still) 7.0 else m.rainTime
        val base = round(l.bank - 4 * l.unit) - 3; val car = q(70); val h = m.hour.coerceIn(0.0, 24.0)
        val w0 = m.day.levels(h); val lit = lampAt(m.day.solar(h), max(w0.rain, max(w0.snow, w0.fog))) > .5
        val x0 = round(seconds * 34 * l.unit % (l.w + car * 9) - car * 4.2)
        for (i in 0 until 4) {
            val a = x0 + i * (car + 2)
            if (a > l.w || a < -car) continue
            fun f(ink: Int, x: Int, up: Int, w: Int, h: Int) = rect(a + x, base - up, w, h, ink)
            f(if (lit) 1 else 2, 0, q(25), car, q(22)); f(0, 2, q(27), car - 4, 2); f(4, 0, q(9), car, q(3)); f(0, 0, q(4), car, 2)
            for (w in q(4) until car - q(8) step max(1, q(9))) {
                val door = w / q(9) % 3 == 1
                f(if (lit) 3 else 0, w, q(21), q(6), if (door) q(18) else q(8))
                if (!lit && !door) f(1, w, q(21), q(6), q(2))
                if (door) f(0, w + q(3), q(17), 1, q(14))
            }
            for (w in intArrayOf(q(10), q(16), car - q(20), car - q(14))) f(0, w, q(3), q(5), q(3) + 1)
            if (i % 2 == 0) { f(0, q(30), q(32), q(9), 1); f(0, q(32), q(31), 1, q(5)); f(0, q(36), q(31), 1, q(5)) }
        }
    }
}
