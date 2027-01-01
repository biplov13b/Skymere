// Adapted for Android from the chatcn "Pixel weather" component by Aaditya Chowdhury (https://chatcn.dev), used under the chatcn License.
// See assets/chatcn_LICENSE.txt. Not for redistribution as a component kit.
package com.biplov.skymere.scene

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min

/**
 * Everything the finger and the clock drive. Touch comes from the interface thread; the drawing thread calls [step] once a frame.
 * The hour follows the finger on a spring and can be thrown. Light, weather and colours all follow from [hour] alone.
 */
class SceneMotion(place: ScenePlace, startHour: Double) {
    /** How far a menu has opened over the scene, 0 to 1. The picture goes out of focus with it and the temperature dissolves. */
    @Volatile var veil = 0f
    /** How far the week has slid up over the scene, 0 to 1. */
    @Volatile var rise = 0f
    /** How far the bars have made way for something that lies over them, 0 to 1. */
    @Volatile var hush = 0f
    /** Whether the temperature is to be seen. When that changes it dissolves, or appears the same way. */
    @Volatile private var numbers = true
    /** How much of the temperature has dissolved, 0 to 1. */
    @Volatile var faded = 0.0; private set
    @Volatile private var fadeNow = false
    /** Shows the temperature or takes it away, [atOnce] when nobody is to see how. */
    fun numbers(on: Boolean, atOnce: Boolean = false) { numbers = on; if (atOnce) fadeNow = true }
    private enum class Mode { REST, DRAG, FLING }
    @Volatile var place: ScenePlace = place; private set
    @Volatile var target = startHour.coerceIn(0.0, place.day.last.toDouble()); private set
    @Volatile private var mode = Mode.REST
    @Volatile private var thrown = 0.0
    /** The hour shown. During a pull past either end it leaves the day a little. */
    @Volatile var hour = target; private set
    /** No lightning and nothing moving by itself, for people who turn animations off. */
    @Volatile var still = false
    /** No lightning, for a widget: there it would strike again every two seconds. */
    @Volatile var calm = false
    /** Where the picture is when somebody pulls it down for new weather. */
    val pull = Pull()
    /** Greys instead of colours. */
    @Volatile var grey = false
    val dragging get() = mode == Mode.DRAG
    val day: Day get() = place.day
    /** The colours of the hour shown. */
    fun palette(grey: Boolean = this.grey) = day.palette(hour.coerceIn(0.0, 24.0)).let { if (grey) it.grey() else it }
    val nearestHour: Int get() = floor(hour + .5).toInt().coerceIn(0, day.last)

    private var speed = 0.0
    /** How firmly the marker is held, 0 to 1. */
    var press = 0.0; private set
    var temperature = floor(place.day.temp(target) + .5); private set
    private var rolling = 0.0
    private var owed = 0.0
    /** Seconds since the scene opened. */
    @Volatile var clock = 0.0; private set
    /** Hours a second by which the day goes on by itself, round and round. In steps, like everything else that moves here. */
    @Volatile var pace = 0.0
    private var ran = 0.0
    private var beat = 0.0
    private var calmSince = 0.0
    private var struckAt = -1e9

    /** Follows the finger. Past either end it goes a quarter of the way. */
    fun drag(to: Double) { mode = Mode.DRAG; target = if (to < 0) to * .25 else if (to > day.last) day.last + (to - day.last) * .25 else to }
    /** [hoursPerSecond] is the finger's speed as it left. A quick flick rests where friction would leave it. */
    fun release(hoursPerSecond: Double = 0.0) {
        if (!dragging) return
        if (abs(hoursPerSecond) > 2) { thrown = hoursPerSecond.coerceIn(-70.0, 70.0); settle(hour + hoursPerSecond * .32) } else settle(target)
    }
    fun glideTo(to: Double) = settle(to)
    /** Is at once at another hour, for a scene that nobody was looking at. */
    fun leapTo(to: Double) { settle(to); leap = true }
    @Volatile private var leap = false
    private fun settle(to: Double) { target = floor(to + .5).coerceIn(0.0, day.last.toDouble()); mode = Mode.FLING }
    /** Opens a place at [to]. Its temperature appears at once when there was none before. */
    fun show(next: ScenePlace, to: Double = target) { if (!place.known) jump = true; place = next; settle(to) }
    /** New weather for the place already shown. A finger on the day keeps its hold. */
    fun update(next: ScenePlace) { place = next; if (target > next.day.last) settle(target) }
    @Volatile private var jump = false

    /** Seconds since lightning struck. */
    val sinceStrike get() = clock - struckAt
    /** The strike shows as two short negatives of the whole picture, then a fading glow. */
    val negative get() = sinceStrike < .085 || sinceStrike >= .150 && sinceStrike < .270
    val flash: Double get() = if (sinceStrike < .270) .9 else (.9 * kotlin.math.exp((.270 - sinceStrike) / .190) - .02).coerceAtLeast(0.0)

    /** The world moves in steps, 12 a second, like the print it is. Rain falls in 24. */
    val worldTime get() = if (still) 0.0 else floor(clock * 12 + .001) / 12
    val rainTime get() = if (still) 0.0 else floor(clock * 24 + .001) / 24

    /** True while the picture needs every frame the display can show. */
    val busy get() = pull.busy || faded != (if (numbers) 0.0 else 1.0) || mode != Mode.REST || press > 0 || temperature != shownTemp() || sinceStrike < 1.2
    private fun shownTemp() = floor(day.temp(hour.coerceIn(0.0, day.last.toDouble())) + .5)

    fun step(seconds: Double) {
        val dt = seconds.coerceIn(0.0, .06); clock += dt; owed += dt; pull.still = still; pull.step(dt)
        if (still) { owed = 0.0; hour = target.coerceIn(0.0, day.last.toDouble()); speed = 0.0; if (!dragging) mode = Mode.REST; press = 0.0; temperature = shownTemp(); rolling = 0.0 }
        val gone = if (numbers) 0.0 else 1.0; if (still || fadeNow) { fadeNow = false; faded = gone } else if (faded != gone) faded = if (gone > faded) min(1.0, faded + dt / FADE) else maxOf(0.0, faded - dt / FADE)
        if (leap) { leap = false; hour = target.coerceIn(0.0, day.last.toDouble()); speed = 0.0; mode = Mode.REST; jump = true }
        if (jump) { jump = false; temperature = shownTemp(); rolling = 0.0 }
        if (thrown != 0.0) { speed = thrown; thrown = 0.0 }
        while (owed >= DT) {
            owed -= DT
            when (mode) {
                Mode.DRAG -> { speed += (-620 * (hour - target) - 46 * speed) * DT; hour += speed * DT }
                Mode.FLING -> {
                    speed += (-27 * (hour - target) - 8.1 * speed) * DT; hour += speed * DT
                    if (abs(hour - target) < .006 && abs(speed) < .05) { hour = target; speed = 0.0; if (mode == Mode.FLING) mode = Mode.REST }
                }
                Mode.REST -> {}
            }
            press += ((if (dragging) 1 else 0) - press) * min(1.0, DT * 18)
            val to = shownTemp()
            rolling += (-210 * (temperature - to) - 24 * rolling) * DT; temperature += rolling * DT
            if (abs(rolling) < .01 && abs(temperature - to) < .003) { temperature = to; rolling = 0.0 }
        }
        if (press < .001) press = 0.0
        if (pace > 0 && mode == Mode.REST && !still) {
            ran += dt * pace; val now = floor(clock * 12)
            if (now != beat) { beat = now; hour = (hour + ran) % 24; target = hour; ran = 0.0 }
        }
        val w = day.levels(hour.coerceIn(0.0, 24.0))
        if (still || calm || w.bolt < .8 || w.rain <= .5 || abs(speed) > 1.5) calmSince = clock
        else if (clock - calmSince > .38 && sinceStrike > 4.6) struckAt = clock
    }

    private companion object { const val DT = 1 / 240.0; /** Seconds the temperature takes to dissolve. */ const val FADE = .3 }
}
