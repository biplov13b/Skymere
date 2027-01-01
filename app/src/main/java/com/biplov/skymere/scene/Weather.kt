// Adapted for Android from the chatcn "Pixel weather" component by Aaditya Chowdhury (https://chatcn.dev), used under the chatcn License.
// See assets/chatcn_LICENSE.txt. Not for redistribution as a component kit.
package com.biplov.skymere.scene

import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

fun lerp(a: Double, b: Double, t: Double) = a + (b - a) * t
fun smooth(a: Double, b: Double, v: Double): Double { val t = ((v - a) / (b - a)).coerceIn(0.0, 1.0); return t * t * (3 - 2 * t) }

/** The 8 by 8 ordered screen, 0 to 1. */
private val SCREEN = DoubleArray(64) { i ->
    var v = 0
    for (bit in 0 until 3) { val x = (i and 7) shr bit and 1; val y = (i shr 3) shr bit and 1; v = v * 4 + if (y == 1) (if (x == 1) 1 else 3) else if (x == 1) 2 else 0 }
    (v + .5) / 64
}
fun screen(x: Int, y: Int) = SCREEN[(y and 7) * 8 + (x and 7)]

enum class Sky { CLEAR, PARTLY_CLOUDY, CLOUDY, RAIN, STORM, SNOW, WIND, FOG; val wet get() = this == RAIN || this == STORM || this == SNOW }

/** One hour of a forecast. [strength] runs 0 to 1: a drizzle is rain at .35, a downpour rain at 1. */
data class Hour(val temp: Int, val sky: Sky = Sky.CLEAR, val strength: Double = if (sky == Sky.RAIN || sky == Sky.SNOW) .75 else 1.0, val freezing: Boolean = false)

/** How much of each kind of weather there is at a moment, 0 to 1. */
data class Levels(val storm: Double = 0.0, val rain: Double = 0.0, val bolt: Double = 0.0, val snow: Double = 0.0, val fog: Double = 0.0, val wind: Double = 0.0) {
    fun to(b: Levels, k: Double) = Levels(lerp(storm, b.storm, k), lerp(rain, b.rain, k), lerp(bolt, b.bolt, k), lerp(snow, b.snow, k), lerp(fog, b.fog, k), lerp(wind, b.wind, k))
}

private fun levelsOf(h: Hour): Levels {
    val i = h.strength.coerceIn(0.0, 1.0)
    return when (h.sky) {
        Sky.CLEAR -> Levels()
        Sky.PARTLY_CLOUDY -> Levels(storm = .18 * i)
        Sky.CLOUDY -> Levels(storm = .82 * i)
        Sky.RAIN -> Levels(storm = lerp(.75, 1.0, i), rain = i)
        Sky.STORM -> Levels(storm = 1.0, rain = i, bolt = 1.0)
        Sky.SNOW -> Levels(storm = lerp(.6, .9, i), snow = i)
        Sky.FOG -> Levels(fog = i)
        Sky.WIND -> Levels(storm = .12 * i, wind = i)
    }
}

/** What a set of colours does with the picture. */
enum class T { TOP, HORIZON, CURVE, GAIN, LIFT, HAZE, GLOW, HALO, CLOUD, MIST, GLITTER }

/** Four inks from dark to light, never blended with each other, and how the scene is toned while they are in use. */
class Inks private constructor(val rgb: IntArray, val tone: DoubleArray) {
    constructor(hexes: String, vararg tone: Double) : this(hexes.split(' ').map { it.toInt(16) }.toIntArray(), tone)
    val lab = Array(4) { toLab(rgb[it]) }
    /** Twelve 0..1 floats for the shader. */
    val floats = FloatArray(12) { (rgb[it / 3] shr (16 - it % 3 * 8) and 255) / 255f }
    /** The same light in greys, with a darker black and a brighter white, since there is no colour left to tell the inks apart. */
    val grey: Inks by lazy { Inks(IntArray(4) { val l = lab[it][0]; val g = doubleArrayOf(if (it == 0) l * .7 else if (it == 3) (l + 1) / 2 else l, .0, .0); mixed(g, g, .0) }, tone) }
}
private class Stop(val h: Double, val set: Inks)

private fun toLab(x: Int): DoubleArray {
    fun c(s: Int): Double { val v = (x shr s and 255) / 255.0; return if (v <= .04045) v / 12.92 else ((v + .055) / 1.055).pow(2.4) }
    val r = c(16); val g = c(8); val b = c(0)
    val l = cbrt(.4122214708 * r + .5363325363 * g + .0514459929 * b); val m = cbrt(.2119034982 * r + .6806995451 * g + .1073969566 * b)
    val s = cbrt(.0883024619 * r + .2817188376 * g + .6299787005 * b)
    return doubleArrayOf(.2104542553 * l + .793617785 * m - .0040720468 * s, 1.9779984951 * l - 2.428592205 * m + .4505937099 * s, .0259040371 * l + .7827717662 * m - .808675766 * s)
}
private fun mixed(a: DoubleArray, b: DoubleArray, t: Double): Int {
    val x = lerp(a[0], b[0], t); val y = lerp(a[1], b[1], t); val z = lerp(a[2], b[2], t)
    val l = (x + .3963377774 * y + .2158037573 * z).pow(3); val m = (x - .1055613458 * y - .0638541728 * z).pow(3); val s = (x - .0894841775 * y - 1.291485548 * z).pow(3)
    fun g(c: Double): Int { val v = c.coerceIn(0.0, 1.0); return floor(255 * (if (v <= .0031308) v * 12.92 else 1.055 * v.pow(1 / 2.4) - .055).coerceIn(0.0, 1.0) + .5).toInt() }
    return (g(4.0767416621 * l - 3.3077115913 * m + .2309699292 * s) shl 16) or (g(-1.2684380046 * l + 2.6097574011 * m - .3413193965 * s) shl 8) or g(-.0041960863 * l - .7034186147 * m + 1.707614701 * s)
}

private val NIGHT = Inks("0a1526 17375a 5b8fa8 f7e6b4", .04, 1.95, 1.75, .62, .0, .06, .0, 10.0, 1.1, 1.4, 1.0)
/** A clear day, on a day that runs from 6 to 20. Real days are stretched onto it. */
private val CLEAR_DAY = listOf(
    Stop(0.0, NIGHT),
    Stop(4.2, Inks("0c1a30 1b4268 6a9db3 f8e4b9", .2, 2.0, 1.6, .6, .03, .1, .2, 12.0, 1.3, 1.7, 1.0)),
    Stop(5.6, Inks("14233c 2f5d7e e79a86 ffe2bb", .75, 2.15, 1.6, .46, .05, .2, .8, 14.0, 1.7, 2.1, .8)),
    Stop(7.0, Inks("26304a c5545a f9a47c ffeac4", 1.0, 2.3, 1.5, .68, .1, .2, .9, 10.0, 2.5, 2.6, 1.1)),
    Stop(8.2, Inks("1c4049 4f9585 f5c389 fff1cb", 1.0, 2.45, 1.45, .78, .1, .24, .9, 11.0, 2.7, 2.7, 1.0)),
    Stop(9.6, Inks("133e49 168a94 86cfc2 fff2ce", 1.0, 2.5, 1.5, .95, .1, .22, .8, 10.0, 3.0, 2.7, 1.0)),
    Stop(12.0, Inks("10394c 1576a8 78c4cb fff6da", 1.0, 2.4, 1.6, 1.0, .05, .15, .75, 9.0, 3.1, 2.6, .9)),
    Stop(15.2, Inks("15414c 1c7f93 8accbd fff3cf", 1.0, 2.45, 1.55, .95, .08, .2, .8, 10.0, 3.0, 2.6, 1.0)),
    Stop(17.7, Inks("1a3138 2c7a74 ecb559 fff1c0", 1.0, 2.4, 1.3, .75, .05, .15, .9, 12.0, 2.5, 2.4, 1.1)),
    Stop(19.0, Inks("2b1a20 a9372b f3923a ffe196", 1.0, 2.3, 1.3, .56, .0, .12, 1.0, 12.0, 2.3, 2.4, 1.2)),
    Stop(20.3, Inks("141c2e 30506f e07a66 ffd9a2", .7, 2.35, 1.7, .42, .0, .08, .6, 14.0, 1.6, 2.0, .9)),
    Stop(21.5, Inks("0b1628 193b60 5f94ad f9e6b2", .08, 2.0, 1.75, .62, .0, .06, .0, 10.0, 1.2, 1.5, 1.0)),
    Stop(24.0, NIGHT),
)
private val OVERCAST = Inks("17394a 2b7293 86b9bb fbf0d4", 1.0, 2.3, 1.5, .92, .05, .2, .7, 10.0, 2.8, 2.5, .8)
private val WET = Inks("13222b 35575f 82a39b eae7c8", .8, 1.92, 1.0, .66, .05, .3, .3, 10.0, 1.9, 2.0, .3)
private val DRYING = Inks("14272c 36625e 9bae86 f3eabd", .85, 2.3, 1.0, .72, .05, .25, .5, 12.0, 2.0, 2.0, .5)
private val SNOWY = Inks("1a2c40 4b6d8c a9c4d3 fbf8ee", .8, 2.1, 1.1, .8, .12, .3, .3, 10.0, 2.2, 2.4, .3)
private val FOGGY = Inks("22313a 5a757f b3c1bd f4f0df", .9, 2.2, 1.1, .7, .12, .4, .3, 12.0, 2.2, 2.4, .3)

/** Two sets of colours and how far the second has spread out from the sun. */
class Palette(val a: Inks, val b: Inks, val wave: Double, private val t: Double) {
    /** Blended colours, only for labels. */
    fun ink(i: Int): Int = mixed(a.lab[i], b.lab[i], t)
    fun tone(k: T) = lerp(a.tone[k.ordinal], b.tone[k.ordinal], t)
    fun grey() = Palette(a.grey, b.grey, wave, t)
}

/** Near the poles the sun stays up or down for whole days. */
enum class Light { ORDINARY, SUN_STAYS_UP, SUN_STAYS_DOWN }

private const val SUNRISE = 6.0
private const val SUNSET = 20 + 2 / 60.0

/** One day at one place as curves over the hour. [sunrise] and [sunset] are hours of the place's own clock. */
class Day(val hours: List<Hour>, sunrise: Double = SUNRISE, sunset: Double = SUNSET, val light: Light = Light.ORDINARY, step: Double = 1.0) {
    init { require(hours.isNotEmpty()) }
    /** The last bar. A full day has 25 of them, from one midnight to the next. */
    val last = min(hours.size, 25) - 1
    val sunrise = sunrise.coerceIn(.5, 21.0)
    val sunset = (if (sunset < this.sunrise) sunset + 24 else sunset).coerceIn(this.sunrise + 2, 23.5)
    private val each = hours.map(::levelsOf)
    private val low = hours.minOf { it.temp }
    /** Bars share one scale, and a flat day stays flat. [step] is how many of the shown degrees make one Celsius. */
    private val range = max(14.0 * step, (hours.maxOf { it.temp } - low).toDouble())
    private val marks = arrayOf(doubleArrayOf(0.0, 0.0), doubleArrayOf(this.sunrise, SUNRISE), doubleArrayOf(this.sunset, SUNSET), doubleArrayOf(24.0, 24.0))
    private val stops = makeStops()

    private fun from(h: Double) = floor(h).toInt().coerceIn(0, max(0, last - 1))
    fun temp(h: Double): Double { val a = from(h); return lerp(hours[a].temp.toDouble(), hours[min(last, a + 1)].temp.toDouble(), (h - a).coerceIn(0.0, 1.0)) }
    /** Weather arrives a little after the hour turns, then quickly. */
    fun levels(h: Double): Levels { val a = from(h); return each[a].to(each[min(last, a + 1)], smooth(.25, 1.0, (h - a).coerceIn(0.0, 1.0))) }
    fun rise(i: Int) = (hours[i].temp - low) / range * 12.04
    /** True when dry weather turns to rain or snow somewhere on the way from one hour to another, forwards or backwards. */
    fun turnsWet(from: Int, to: Int) = (if (to > from) from until to else from downTo to + 1).any { val next = if (to > from) it + 1 else it - 1; !hours[it].sky.wet && hours[next].sky.wet }

    /** A couple of hours of snow whiten everything, and it stays for the day. */
    fun settled(h: Double): Double {
        var sum = 0.0
        each.forEachIndexed { i, l -> if (l.snow > 0 && i <= h) sum += l.snow * if (i == 0) 1.5 else min(1.0, h - i) }
        return (sum / 1.5).coerceIn(0.0, 1.0)
    }

    private fun warp(v: Double, f: Int, t: Int): Double {
        var i = 0; while (i < 2 && v > marks[i + 1][f]) i++
        val p = marks[i]; val q = marks[i + 1]
        return p[t] + (v - p[f]) / (q[f] - p[f]) * (q[t] - p[t])
    }
    /** The same moment on a day that runs from 6 to 20. */
    fun solar(h: Double) = when (light) {
        Light.ORDINARY -> warp(h, 0, 1)
        Light.SUN_STAYS_UP -> 8.3 - abs(h - 12) / 12 // a low sun all day, highest at noon
        Light.SUN_STAYS_DOWN -> max(0.0, 5.35 - abs(h - 12) * .8) // a glow around noon, never a sunrise
    }
    private fun clearDay(): List<Stop> {
        fun of(solar: Double) = CLEAR_DAY.first { it.h == solar }.set
        return when (light) {
            Light.ORDINARY -> CLEAR_DAY.map { Stop(warp(it.h, 1, 0), it.set) }
            Light.SUN_STAYS_UP -> listOf(Stop(0.0, of(7.0)), Stop(12.0, of(8.2)), Stop(24.0, of(7.0)))
            Light.SUN_STAYS_DOWN -> listOf(Stop(0.0, NIGHT), Stop(9.5, of(4.2)), Stop(12.0, of(5.6)), Stop(14.5, of(4.2)), Stop(24.0, NIGHT))
        }
    }

    /** The clear day's colours, with the weather's own laid over them. */
    private fun makeStops(): List<Stop> {
        var stops = clearDay()
        stops = stops.filter { val s = solar(it.h); !(abs(s - 5.6) < .05 || abs(s - 20.3) < .05) || levels(it.h).storm < .55 } // no pink sky under a storm
        fun cover(a: Double, b: Double, add: List<Stop>) {
            stops = stops.filter { it.h < a || it.h > b || it.h == 0.0 || it.h == 24.0 } + add.filter { it.h > .1 && it.h < 23.9 }
        }
        fun byDay(h: Double) = solar(h) > 6.6 && solar(h) < 19.6
        val n = each.size
        val falls = BooleanArray(n + 2) { it < n && byDay(it.toDouble()) && max(each[it].rain, each[it].snow) > .1 }
        fun runs(on: BooleanArray, done: (Int, Int) -> Unit) {
            var s = 0
            while (s < n) { if (on[s]) { var e = s; while (on[e + 1] || (e + 2 < on.size && on[e + 2])) e++; done(s, e); s = e }; s++ } // one dry hour between showers is not a new sky
        }
        fun hold(set: Inks) = { s: Int, e: Int -> cover(s - .7, e + .7, (if (s == e) listOf(s) else listOf(s, e)).map { Stop(it.toDouble(), set) }) }
        runs(BooleanArray(n + 2) { it < n && byDay(it.toDouble()) && each[it].storm > .6 && !(it > 0 && falls[it - 1]) && !falls[it] && !falls[it + 1] }, hold(OVERCAST))
        runs(BooleanArray(n + 2) { it < n && byDay(it.toDouble()) && solar(it.toDouble()) > 8.6 && each[it].fog > .5 }, hold(FOGGY))
        runs(falls) { s, e ->
            val a = s - 1.4; val b = if (e > s) e + .5 else e + 1.2
            fun kind(h: Int) = if (h in 0 until n && each[h].snow > each[h].rain) SNOWY else WET
            val add = ArrayList<Stop>(); if (byDay(a)) add += Stop(a, OVERCAST)
            val end = max(s, e - 1)
            for (h in s..end) if (h == s || h == end || kind(h) !== kind(h - 1)) add += Stop(h.toDouble(), kind(h))
            if (byDay(b)) add += Stop(b, if (kind(end) === SNOWY) OVERCAST else DRYING)
            cover(a - .3, b + .3, add)
        }
        val sorted = stops.sortedBy { it.h }
        return sorted.filterIndexed { i, s -> i == 0 || s.h - sorted[i - 1].h > .05 }
    }

    fun palette(h: Double): Palette {
        var i = 0; while (i < stops.size - 2 && h > stops[i + 1].h) i++
        val a = stops[i]; val b = stops[i + 1]; val k = (h - a.h) / (b.h - a.h)
        return Palette(a.set, b.set, smooth(.16, .84, k), smooth(0.0, 1.0, k))
    }

    val high = hours.take(24).maxOf { it.temp }
    val lowest = hours.take(24).minOf { it.temp }
    /** The one kind of weather that sums the day up, judged by its waking hours. */
    val mostly: Sky by lazy {
        val seen = hours.subList(min(6, last), min(23, hours.size)).map { it.sky }; fun n(s: Sky) = seen.count { it == s }
        val gloom = seen.map { if (it == Sky.CLEAR || it == Sky.WIND) 0 else if (it == Sky.PARTLY_CLOUDY) 1 else 2 }.average()
        when { n(Sky.STORM) > 0 -> Sky.STORM; n(Sky.RAIN) + n(Sky.SNOW) > 1 -> if (n(Sky.SNOW) >= n(Sky.RAIN)) Sky.SNOW else Sky.RAIN; n(Sky.FOG) > 5 -> Sky.FOG; n(Sky.WIND) > 3 -> Sky.WIND
            gloom < .6 -> Sky.CLEAR; gloom < 1.5 -> Sky.PARTLY_CLOUDY; else -> Sky.CLOUDY }
    }

    /** What an hour is like, in two or three words. */
    fun label(hour: Double, clock24: Boolean): String {
        val h = floor(hour + .5).toInt().coerceIn(0, last); val at = hours[h]; val i = at.strength
        return when (at.sky) {
            Sky.STORM -> "Thunderstorm"
            Sky.RAIN -> if (at.freezing) "Freezing rain" else if (i < .45) "Light rain" else if (i > .85) "Heavy rain" else "Rain"
            Sky.SNOW -> if (i < .45) "Light snow" else if (i > .85) "Heavy snow" else "Snow"
            Sky.FOG -> if (h in 4..9) "Morning mist" else if (i < .5) "Mist" else "Fog"
            Sky.CLOUDY -> "Cloudy"
            Sky.WIND -> "Windy"
            else -> if (light == Light.ORDINARY && h <= sunset && h > sunset - 1.6) "Sunset " + clockTime(sunset, clock24)
                else if (at.sky == Sky.PARTLY_CLOUDY) "Partly cloudy"
                else if (nightAt(solar(h.toDouble())) > .55) "Clear night"
                else if (light == Light.SUN_STAYS_DOWN || light == Light.ORDINARY && (h < sunrise || h > sunset)) "Clear" else "Sunny"
        }
    }
}

fun clockTime(v: Double, clock24: Boolean): String {
    val m = floor(v * 60 + .5).toInt(); val h = m / 60 % 24; val mm = (m % 60).toString().padStart(2, '0')
    return if (clock24) "${h.toString().padStart(2, '0')}:$mm" else "${(h + 11) % 12 + 1}:$mm ${if (h < 12) "am" else "pm"}"
}

/** A WMO weather code, the kind Open-Meteo sends. */
fun hourOf(temp: Int, code: Int): Hour {
    fun of(s: Sky, i: Double = 1.0) = Hour(temp, s, i, code == 56 || code == 57 || code == 66 || code == 67)
    return when {
        code >= 95 -> of(Sky.STORM, if (code == 95) .8 else 1.0)
        code >= 85 -> of(Sky.SNOW, if (code == 85) .5 else 1.0)
        code >= 80 -> of(Sky.RAIN, if (code == 80) .5 else if (code == 81) .75 else 1.0)
        code >= 71 -> of(Sky.SNOW, if (code == 73) .7 else if (code == 75) 1.0 else .4)
        code >= 61 -> of(Sky.RAIN, if (code == 65 || code == 67) 1.0 else if (code == 63) .7 else .4)
        code >= 51 -> of(Sky.RAIN, if (code == 55 || code == 57) .4 else if (code == 53) .3 else .2)
        code >= 45 -> of(Sky.FOG)
        code == 3 -> of(Sky.CLOUDY)
        code == 2 -> of(Sky.PARTLY_CLOUDY)
        else -> of(Sky.CLEAR)
    }
}

fun nightAt(s: Double) = 1 - smooth(4.6, 6.4, s) * (1 - smooth(19.4, 21.0, s))
fun lampAt(s: Double, gloom: Double) = (1 - smooth(5.8, 6.6, s) + smooth(.05, .9, gloom) + smooth(18.4, 19.2, s)).coerceIn(0.0, 1.0)
private val FAIR = doubleArrayOf(0.0, .0, 6.0, .2, 8.0, .4, 10.0, .85, 12.0, 1.0, 14.0, 1.0, 17.0, .9, 19.5, .75, 21.0, .12, 24.0, .0)
fun fairAt(s: Double): Double {
    for (i in 0 until FAIR.size - 2 step 2) if (s <= FAIR[i + 2]) return lerp(FAIR[i + 1], FAIR[i + 3], smooth(FAIR[i], FAIR[i + 2], s))
    return 0.0
}
