package com.biplov.skymere.ui

import com.biplov.skymere.data.Air
import com.biplov.skymere.data.Moon
import com.biplov.skymere.data.Reading
import com.biplov.skymere.data.Units
import com.biplov.skymere.scene.Day
import com.biplov.skymere.scene.Light
import com.biplov.skymere.scene.Sky
import com.biplov.skymere.scene.clockTime
import com.biplov.skymere.scene.screen
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** A small drawing: for each pixel 0 for nothing or 1 to 4 for an ink from dark to light. */
class Art(val w: Int, at: (Int, Int) -> Int) {
    val inks = ByteArray(w * H) { at(it % w, it / w).toByte() }
    companion object { const val H = 16 }
}
/** One detail: a drawing that follows the value, its name, the [figure], null when it is missing, and a plain sentence. */
class Tile(val name: String, val figure: String?, val says: String, val art: Art)

private const val MISSING = "No reading for this hour."
private const val LIGHT = 4; private const val SOFT = 3; private const val MID = 2
private fun near(x: Int, y: Int, cx: Double, cy: Double, r: Double) = hypot(x - cx, y - cy) < r
private val WINDS = listOf("north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west")
private val FLAGS = listOf(0 to -1, 1 to -1, 1 to 0, 1 to 1, 0 to 1, -1 to 1, -1 to 0, -1 to -1)

/** The details of one [hour] of a [day], on the place's clock. [south] is true below the equator, where the moon is seen the other way up. */
fun tiles(r: Reading, air: Air?, hour: Int, day: Day, units: Units, south: Boolean): List<Tile> {
    val sky = day.hours[hour.coerceAtMost(day.last)].sky; val rise = r.rise; val set = r.set
    val upAll = day.light == Light.SUN_STAYS_UP; val downAll = !upAll && (day.light == Light.SUN_STAYS_DOWN || rise == null || set == null)
    val dark = downAll || !upAll && (hour < rise!! || hour > set!!)
    return listOf(rain(r, sky, units), wind(r, units), feels(r, units, dark), damp(r), uv(r, dark), sun(rise, set, hour, upAll, downAll, units.clock24), air(air?.at(r.time)), sight(r, units), moon(Moon(r.time), south))
}

private fun rain(r: Reading, sky: Sky, units: Units): Tile {
    val sum = units.rain(r.dayRain ?: 0.0); val c = r.chance
    return Tile(if (sky == Sky.SNOW) "Snow" else "Rain", c?.let { "${it.roundToInt()}%" },
        if (c == null) MISSING else if (sum != null) "About $sum ${if (sky == Sky.SNOW) "of water " else ""}over the day." else if (c > 0) "Little or none." else "None expected.",
        Art(16) { x, y -> val e = y / 5; val left = 2 + e; val right = 13 - e // a glass that fills
            if (y < 1 || x < left || x > right) 0 else if (x == left || x == right || y == 15) LIGHT else if (y >= 15 - ((c ?: 0.0) * .13).roundToInt()) SOFT else 0 })
}
private fun wind(r: Reading, units: Units): Tile {
    val v = r.wind; val from = r.from?.let { WINDS[(it / 45).roundToInt().mod(8)] }; val gust = r.gust?.takeIf { v != null && it >= 40 && it >= v + 15 }
    val s = ((v ?: 0.0) / 45).coerceIn(0.0, 1.0)
    return Tile("Wind", v?.let { "${units.wind.of(it)} ${units.wind.label}" }, if (v == null) MISSING else if (v < 1.5) "Hardly a breath." else listOfNotNull(from?.let { "From the $it" }, gust?.let { "gusts to ${units.wind.of(it)}" }).joinToString(", ").replaceFirstChar { it.uppercase() }.ifEmpty { "Direction unknown" } + ".",
        Art(16) { x, y -> // a wind sock, hanging or stretched
            if (x == 1) LIGHT else if (x < 2 || x > 14) 0 else { val t = (x - 2) / 12.0; if (abs(y - (4 + t * t * 9 * (1 - s))) < 3.2 - t * 1.6) if ((x - 2) / 3 % 2 == 1) SOFT else LIGHT else 0 } })
}
private fun feels(r: Reading, units: Units, dark: Boolean): Tile {
    val f = r.feels; val d = if (f == null || r.temp == null) 0.0 else f - r.temp
    return Tile("Feels like", f?.let { "${units.temp(it)}°" }, when {
        f == null -> MISSING; abs(d) < 2 -> "Close to the real temperature."
        d > 0 -> if ((r.damp ?: 0.0) > 55) "The damp air makes it warmer." else if (dark) "Still air makes it warmer." else "The sun makes it warmer."
        else -> if ((r.wind ?: 0.0) >= 12) "The wind makes it colder." else "The dry air makes it cooler." },
        Art(16) { x, y -> // a thermometer
            if (near(x, y, 7.5, 12.5, 3.1)) LIGHT else if (y < 1 || y > 11) 0 else if (x == 5 || x == 10) if (y > 1) SOFT else 0 else if (y == 1) if (x in 6..9) SOFT else 0
            else if (f != null && (x == 7 || x == 8) && y >= 11 - ((f + 10) / 50 * 9).coerceIn(0.0, 9.0).roundToInt()) LIGHT else 0 })
}
private fun damp(r: Reading): Tile {
    val v = r.damp; fun on(x: Int, y: Int) = if (y < 9) abs(x - 7.5) < (y - .5) * .62 else near(x, y, 7.5, 9.5, 5.4)
    return Tile("Humidity", v?.let { "${it.roundToInt()}%" }, if (v == null) MISSING else if (v < 30) "Dry." else if (v <= 60) "Comfortable." else if (v <= 80) "Damp." else "Very damp.",
        Art(16) { x, y -> if (!on(x, y)) 0 else if (y >= 15 - ((v ?: 0.0) * .14).roundToInt()) SOFT else if (on(x - 1, y) && on(x + 1, y) && on(x, y - 1) && on(x, y + 1)) 0 else LIGHT })
}
/** The bands of the World Health Organization. */
private fun uv(r: Reading, dark: Boolean): Tile {
    val v = r.uv?.roundToInt()
    return Tile("UV", v?.toString(), if (v == null) MISSING else if (v == 0 && dark) "None after dark." else if (v < 3) "Low." else if (v < 6) "Moderate. Seek shade at midday." else if (v < 8) "High. Cover up outdoors." else if (v < 11) "Very high. Cover up outdoors." else "Extreme. Stay out of the sun.",
        Art(16) { x, y -> // a sun with a ray for each step
            if (near(x, y, 7.5, 7.5, 3.7)) LIGHT else {
                val a = hypot(x - 7.5, y - 7.5); val k = (atan2(x - 7.5, 7.5 - y) / PI * 4).roundToInt().mod(8); val (dx, dy) = FLAGS[k]
                if (a > 5 && a < 8.5 && abs((x - 7.5) * dy - (y - 7.5) * dx) < 1) if (k < (v ?: 0)) LIGHT else MID else 0 } })
}
private fun sun(rise: Double?, set: Double?, hour: Int, upAll: Boolean, downAll: Boolean, clock24: Boolean): Tile {
    val ordinary = !upAll && !downAll; val u = if (upAll) hour / 24.0 else if (ordinary && hour >= rise!! && hour <= set!!) (hour - rise) / (set - rise) else -1.0
    val low = if (upAll) 8.0 else 13.0 // a sun that never sets stays above the line
    return Tile(if (ordinary) "Sunrise" else "Sun", if (upAll) "Up all day" else if (downAll) "Down all day" else clockTime(rise!!, clock24), if (upAll) "It does not set." else if (downAll) "It does not rise." else "Sets at ${clockTime(set!!, clock24)}.",
        Art(22) { x, y -> if (u >= 0 && near(x, y, 11 - 9 * cos(u * PI), low - (low - 3) * sin(u * PI), 2.6)) LIGHT else if (y == 13) SOFT
            else if (ordinary && y < 13 && abs(hypot(x - 11.0, (y - 13) * .9) - 9) < .6 && (x + y) % 2 == 0) SOFT else 0 })
}
private fun air(v: Int?) = Tile("Air quality", v?.toString(), if (v == null) MISSING else Air.band(v) + ".",
    Art(16) { x, y -> val a = hypot(x - 7.5, y - 7.5) // a round window that clouds over
        if (a > 8) 0 else if (a > 6.8) LIGHT else if (v != null && screen(x, y) < (v / 260.0).coerceAtMost(.95)) SOFT else 0 })
private fun sight(r: Reading, units: Units): Tile {
    val v = r.sight; val km = (v ?: 0.0) / 1000
    return Tile("Visibility", v?.let(units::sight),
        if (v == null) MISSING else if (km >= 20) "Clear far into the distance." else if (km >= 10) "Clear." else if (km >= 4) "A little hazy." else if (km >= 1) "Hazy." else "Very poor.",
        Art(16) { x, y -> // three ridges, the farthest lost first
            val a = 11 - 3 * sin((x + 1) * .42); val b = 9 - 3.5 * sin(x * .5 + 2.6); val c = 6 - 4 * sin(x * .36 + .4)
            if (y >= a) LIGHT else if (y >= b && km >= 4) SOFT else if (y >= c && km >= 12) MID else 0 })
}
private fun moon(m: Moon, south: Boolean) = Tile("Moon", "${m.percent}%", m.name + ".",
    Art(16) { x0, y -> val x = if (south) 15 - x0 else x0; val dx = (x - 7.5) / 7.2; val dy = (y - 7.5) / 7.2; val half = 1 - dy * dy // lit from the right while it grows
        if (dx * dx > half) 0 else { val e = sqrt(half) * cos(m.angle * PI / 180); if (if (m.angle < 180) dx > e else dx < -e) LIGHT else MID } })
