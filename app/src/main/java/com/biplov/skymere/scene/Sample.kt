package com.biplov.skymere.scene

import com.biplov.skymere.scene.Sky.*
import com.biplov.skymere.art.Front
import com.biplov.skymere.art.Ground
import com.biplov.skymere.art.Homes
import com.biplov.skymere.art.Look
import com.biplov.skymere.art.Piece
import com.biplov.skymere.art.Trees
import kotlin.math.floor

/** What the scene needs to know about a place. Seeds from 201 on are the cities with a landmark. Without [known] weather there are no bars and no temperature. */
class ScenePlace(val name: String, val seed: Int, val day: Day, val train: Boolean = false, val known: Boolean = true, val look: com.biplov.skymere.art.Look? = null)

/** Made-up weather: for the small phones of the welcome, for tests and for checking the artwork. */
object Sample {
    private class Run(val hours: Int, val sky: Sky, val strength: Double = 1.0)
    private infix fun Int.of(s: Sky) = Run(this, s)
    private fun Int.of(s: Sky, i: Double) = Run(this, s, i)
    private val changeable = listOf(5 of CLEAR, 2 of FOG, 2 of CLEAR, 4 of PARTLY_CLOUDY, 1 of CLOUDY, 1.of(RAIN, .7), 1 of STORM, 1.of(RAIN, .4), 7 of CLEAR)
    private val sunny = listOf(24 of CLEAR)
    private val fair = listOf(8 of CLEAR, 10 of PARTLY_CLOUDY, 6 of CLEAR)
    private val rainy = listOf(6 of PARTLY_CLOUDY, 3 of CLOUDY, 3.of(RAIN, .4), 3.of(RAIN, .95), 2.of(RAIN, .5), 4 of CLOUDY, 3 of CLEAR)
    private val stormy = listOf(9 of PARTLY_CLOUDY, 3 of CLOUDY, 2.of(RAIN, .8), 3 of STORM, 2.of(RAIN, .4), 5 of PARTLY_CLOUDY)
    private val foggy = listOf(3 of CLEAR, 9 of FOG, 2 of WIND, 10 of CLEAR)
    private val snowy = listOf(6 of CLEAR, 2 of CLOUDY, 3.of(SNOW, .4), 5.of(SNOW, 1.0), 2.of(SNOW, .6), 6 of CLEAR)
    private val curve = listOf(7, 7, 6, 6, 6, 5, 6, 7, 9, 11, 13, 15, 17, 18, 16, 14, 13, 13, 12, 11, 10, 9, 8, 8)
    private fun day(runs: List<Run>, lo: Int, hi: Int, rise: Double, set: Double): Day {
        val sky = runs.flatMap { r -> List(r.hours) { r } }; require(sky.size == 24)
        return Day(curve.mapIndexed { i, t -> Hour(floor(lo + (t - 5) / 13.0 * (hi - lo) + .5).toInt(), sky[i].sky, sky[i].strength) }.let { it + it.last() }, rise, set)
    }

    val places = listOf(
        ScenePlace("Arden Lake", 11, day(changeable, 5, 18, 6.0, 20.2)),
        ScenePlace("Mumbai", 201, day(sunny, 21, 32, 7.13, 18.1), train = true),
        ScenePlace("Delhi", 202, day(foggy, 8, 20, 7.18, 17.5)),
        ScenePlace("Bangalore", 203, day(fair, 16, 27, 6.63, 18.0)),
        ScenePlace("Kandy", 204, day(stormy, 19, 28, 6.33, 18.0)),
        ScenePlace("Tokyo", 205, day(sunny, 3, 12, 6.8, 16.53)),
        ScenePlace("Kawaguchiko", 206, day(snowy, -4, 3, 6.85, 16.58)),
        ScenePlace("London", 207, day(rainy, 4, 9, 8.08, 15.92)),
        ScenePlace("Paris", 208, day(sunny, 2, 9, 8.72, 16.97)),
        ScenePlace("New York", 209, day(snowy, -12, -3, 7.3, 16.55)),
    )
    /** The lake that greets someone new. It has no weather of its own, so it shows no bars and no temperature. */
    val greeting = ScenePlace("Skymere", places[0].seed, day(fair, 0, 0, 6.6, 18.2), known = false)
    /** The view of the wallpaper on the welcome page. Nothing is written over it. */
    val harbour = ScenePlace("Harbour", 218, day(fair, 19, 26, 6.9, 17.7), known = false)
    /** An evening for the two small phones of the What's new page, one of which shows the temperature. */
    fun evening(fahrenheit: Boolean) = ScenePlace("Evening", 203, if (fahrenheit) day(fair, 61, 81, 6.63, 18.0) else places[3].day)
    /** Rain that is over once the weather is asked for again, for the What's new page. */
    fun rain(fahrenheit: Boolean) = ScenePlace("Sydney", 212, if (fahrenheit) day(rainy, 63, 70, 5.75, 20.15) else day(rainy, 17, 21, 5.75, 20.15))
    fun dry(fahrenheit: Boolean) = rain(fahrenheit).on(if (fahrenheit) day(fair, 66, 79, 5.75, 20.15) else day(fair, 19, 26, 5.75, 20.15))
    private fun town(seed: Int, main: Piece, ground: Ground, front: Front, homes: Homes, trees: Trees = Trees.BROAD, green: Boolean = false, coast: Boolean = false, size: Int = 1, spit: Int = 0) =
        ScenePlace("Town", seed, places[3].day, known = false, look = Look(seed, ground, trees, green, false, coast, size, false, false, false, if (green && size > 0) 1 else 0, main, null, front, homes, spit = spit))
    /** Landmarks of ordinary towns for the What's new page, each with its hour. */
    val landmarks = listOf(town(189860, Piece.FERRIS_WHEEL, Ground.LOW_HILLS, Front.JETTY, Homes.BRICK, coast = true, spit = 1) to 18.1, town(731482, Piece.VIADUCT, Ground.HIGH_HILLS, Front.FENCE, Homes.PLAIN, Trees.JUNGLE, green = true, spit = -1) to 13.0,
        town(905295, Piece.STONE_BRIDGE, Ground.HIGH_HILLS, Front.REEDS, Homes.TIMBERED) to 21.0, town(657616, Piece.STATION, Ground.FLAT, Front.JETTY, Homes.PLAIN) to 18.1,
        town(514999, Piece.BANYAN, Ground.FLAT, Front.JETTY, Homes.PLAIN, green = true, size = 0, spit = -1) to 13.0, town(756333, Piece.MARKET_HALL, Ground.FLAT, Front.FENCE, Homes.SHUTTERS, spit = 1) to 13.0)
    /** Seven days in Paris, and the chance of rain or snow on each. */
    val week = listOf(day(listOf(24 of CLOUDY), 2, 8, 8.72, 16.97) to 0, day(rainy, 1, 7, 8.72, 16.97) to 90, day(snowy, -1, 5, 8.72, 16.97) to 90, day(sunny, 3, 9, 8.72, 16.97) to 0,
        day(fair, 2, 8, 8.72, 16.97) to 0, day(sunny, 4, 10, 8.72, 16.97) to 0, day(listOf(24 of WIND), 3, 9, 8.72, 16.97) to 0)
    /** The same place under another day. */
    fun ScenePlace.on(day: Day) = ScenePlace(name, seed, day, train, known, look)
    val clear = day(sunny, 3, 12, 6.85, 16.58)
}
