package com.biplov.skymere.data

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** The moon at a moment, worked out here. [angle] runs from 0 at new moon through 180 at full moon to 360. After Meeus, Astronomical Algorithms, chapter 48. */
class Moon(seconds: Long) {
    val angle: Double
    init {
        val t = (seconds / 86400.0 + 2440587.5 - 2451545) / 36525
        val d = 297.8501921 + 445267.1114034 * t; val sun = 357.5291092 + 35999.0502909 * t; val moon = 134.9633964 + 477198.8675055 * t
        fun s(deg: Double) = sin(deg * PI / 180)
        angle = (d + 6.289 * s(moon) - 2.1 * s(sun) + 1.274 * s(2 * d - moon) + .658 * s(2 * d) + .214 * s(2 * moon) + .11 * s(d)).mod(360.0)
    }
    /** Part of the disc that is lit, 0 to 1. */
    val lit get() = (1 - cos(angle * PI / 180)) / 2
    val percent get() = (lit * 100).roundToInt()
    val name get() = when {
        angle < 10 || angle > 350 -> "New moon"; angle < 80 -> "Waxing crescent"; angle < 100 -> "First quarter"; angle < 170 -> "Waxing gibbous"
        angle <= 190 -> "Full moon"; angle < 260 -> "Waning gibbous"; angle < 280 -> "Last quarter"; else -> "Waning crescent"
    }
}
