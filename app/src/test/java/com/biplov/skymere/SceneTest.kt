package com.biplov.skymere

import com.biplov.skymere.art.drawLand
import com.biplov.skymere.scene.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class SceneTest {
    private val lake = Sample.places[0]
    private fun motion(hour: Double = 12.0, place: ScenePlace = lake) = SceneMotion(place, hour).also { it.step(.016) }
    private fun SceneMotion.run(seconds: Double) { repeat((seconds / .008 + .5).toInt()) { step(.008) } }
    /** Rain is felt where it begins, from whichever side the finger comes. */
    @Test fun rainBeginsFromEitherSide() {
        val d = Day(List(25) { Hour(20, if (it in 10..12) Sky.RAIN else if (it == 13) Sky.STORM else if (it == 20) Sky.SNOW else Sky.CLOUDY) })
        assertTrue(d.turnsWet(9, 10)); assertTrue("a quick finger", d.turnsWet(5, 16)); assertTrue("coming back", d.turnsWet(14, 13)); assertTrue(d.turnsWet(19, 20)); assertTrue(d.turnsWet(24, 0))
        assertFalse("rain that ends", d.turnsWet(13, 14)); assertFalse("rain that ends, coming back", d.turnsWet(10, 9)); assertFalse("still raining", d.turnsWet(10, 13)); assertFalse(d.turnsWet(1, 8)); assertFalse(d.turnsWet(8, 1)); assertFalse(d.turnsWet(7, 7))
    }
    @Test fun theTemperatureDissolvesUnderAMenu() {
        val l = phone(); val m = SceneMotion(Sample.places[0], 12.0); m.run(1.0)
        fun digits() = overlay(l, m).let { o -> (l.digitsY until l.digitsY + 60).sumOf { y -> (l.digitsLeft until l.digitsRight).count { x -> o[(y * l.w + x) * 4 + 3] > 0 } } }
        val whole = digits(); m.veil = .3f; val half = digits(); m.veil = 1f; assertTrue("$whole $half", half in whole / 5..whole * 4 / 5); assertEquals(0, digits()); m.veil = 0f; assertEquals(whole, digits())
    }

    @Test fun bothEndsAreMidnight() {
        val l = phone(); assertEquals(0.0, l.hourAt(l.barX(0.0).toFloat() * l.cell), .01); assertEquals(24.0, l.hourAt(l.barX(24.0).toFloat() * l.cell), .01); assertEquals(l.barEnd.toDouble(), l.barX(24.0), 1e-9)
        for (h in listOf(0, 24)) { assertEquals("Midnight", com.biplov.skymere.ui.hourName(h, false)); assertEquals("00:00", com.biplov.skymere.ui.hourName(h, true)) }
        for (p in Sample.places) { assertEquals(24, p.day.last); assertEquals(1.0, nightAt(p.day.solar(24.0)), 1e-9); assertEquals("${p.name} ends as dark as it begins", p.day.palette(0.0).tone(T.TOP), p.day.palette(24.0).tone(T.TOP), 1e-9) }
    }

    private fun flat(t: Int, sky: Sky = Sky.CLEAR) = ScenePlace("x", 11, Day(List(24) { Hour(t, sky) }))
    private fun phone(room: Int = 100) = SceneLayout.of(1080, 2400, 2.625f, tempRoom = room)
    private fun overlay(l: SceneLayout, m: SceneMotion) = ByteArray(l.w * l.h * 4).also { Overlay(l, it).draw(m) }
    private fun leftOfDigits(l: SceneLayout, cells: ByteArray) = (0 until l.w).first { x -> (l.digitsY until l.digitsY + 40).any { y -> cells[(y * l.w + x) * 4 + 3] > 0 } }

    @Test fun pullingPastTheEndsGivesALittleThenSpringsBack() {
        val m = motion(); val l = phone()
        m.drag(l.hourAt(-200f)); m.run(1.0); assertTrue("${m.hour}", m.hour < 0 && m.hour > -3); m.release(); m.run(3.0); assertEquals(0.0, m.hour, 0.0)
        m.drag(l.hourAt(1400f)); m.run(1.0); assertTrue("${m.hour}", m.hour > 24 && m.hour < 27); assertEquals(24, m.nearestHour); m.release(); m.run(3.0); assertEquals(24.0, m.hour, 0.0)
    }

    @Test fun followsTheFingerClosely() { val m = motion(); m.drag(16.0); m.run(.25); assertEquals(16.0, m.hour, .1); m.drag(16.3); m.run(.1); assertEquals(16.3, m.hour, .1) }

    /** Pressed down, a wave while it asks, and up again one after the other. */
    @Test fun aPullPressesTheBars() {
        val m = motion(); val p = m.pull; val l = phone(); fun high(h: Int): Int { val o = overlay(l, m); val x = l.barX(h.toDouble()).toInt(); return (1..60).count { o[((l.barBase - it) * l.w + x) * 4 + 3] > 0 } }; fun bars() = (0..24 step 4).filter { it != 12 }.map(::high)
        val full = bars(); val top = { overlay(l, m).let { o -> (0 until l.h).first { y -> (l.digitsLeft until l.digitsRight).any { x -> o[(y * l.w + x) * 4 + 3] > 0 } } } }; val rest = top(); assertFalse(p.busy); assertTrue(p.free)
        p.hold(40.0); assertFalse(p.ready); assertTrue(m.busy); assertTrue(bars().zip(full).all { (a, b) -> a < b }); assertTrue(p.drop in 1..16); assertEquals(rest + p.drop, top()); assertEquals("caught where it is", 40.0, p.travel, .01)
        assertFalse("not far enough", p.letGo()); m.run(1.5); assertFalse(m.busy); assertEquals(full, bars()); assertEquals(rest, top())
        p.hold(97.0); assertFalse(p.ready); p.hold(99.0); assertTrue(p.ready); assertTrue("flat", bars().all { it <= 5 }); assertFalse("taken away by Android", p.letGo(false)); m.run(1.5); p.hold(500.0); assertTrue(p.drop <= 29)
        assertTrue(p.letGo()); assertFalse(p.free); assertFalse(p.ask()); p.hold(200.0); val seen = HashSet<List<Int>>(); repeat(100) { m.run(.016); seen += bars() }; assertTrue("a wave", seen.size > 20); assertEquals(rest, top()); assertTrue(m.busy)
        p.answered(); m.run(.2); bars().let { assertTrue("the first ones stand before the last", it.first() > 5 && it.last() <= 5) }; m.run(.7); assertFalse(m.busy); assertTrue(p.free); assertEquals(full, bars()); p.answered(); assertFalse(m.busy)
        assertTrue(p.ask()); p.end(); m.run(1.0); assertFalse(m.busy); m.still = true; m.run(.05); p.hold(120.0); assertTrue(p.ready); assertTrue(p.letGo()); assertEquals("without motion", 0, p.drop); val flat = bars(); m.run(.3); assertEquals(flat, bars()); p.answered(); m.run(.02); assertEquals(full, bars()); assertFalse(m.busy)
    }
    @Test fun releaseSettlesOnTheNearestHour() {
        val m = motion(); m.drag(13.4); m.run(.3); m.release(); m.run(3.0)
        assertEquals(13.0, m.hour, 0.0); assertFalse(m.dragging); assertFalse(m.busy)
    }

    @Test fun aFlickCarriesOn() {
        val m = motion(8.0); m.drag(9.0); m.run(.3); m.release(15.0); m.run(4.0); assertEquals(14.0, m.hour, 0.0)
        m.drag(20.0); m.run(.3); m.release(500.0); m.run(4.0); assertEquals(24.0, m.hour, 0.0)
    }

    /** The point of the new engine: between two hours there is always something in between. */
    @Test fun lightWeatherAndColoursChangeContinuously() {
        val d = lake.day
        fun jump(f: (Double) -> Double) = (0 until 2299).maxOf { abs(f(it / 100.0) - f((it + 1) / 100.0)) }
        for (t in T.entries) if (t != T.HALO) assertTrue("$t", jump { d.palette(it).tone(t) } < .12)
        assertTrue(jump { d.levels(it).rain } < .05); assertTrue(jump { d.temp(it) } < .05)
        assertTrue(d.levels(12.7).storm > d.levels(12.0).storm && d.levels(12.7).storm < d.levels(13.0).storm)
    }

    @Test fun heldStormStrikesAndMovingOneDoesNot() {
        val m = motion(12.0); m.drag(15.0); m.run(1.5); assertTrue(m.sinceStrike < 2)
        val still = motion(12.0); still.still = true; still.drag(15.0); still.run(10.0); assertTrue(still.sinceStrike > 100); assertEquals(0.0, still.worldTime, 0.0)
        val calm = motion(12.0); calm.run(10.0); assertTrue(calm.sinceStrike > 100)
        var strikes = 0; var was = false; repeat(2500) { m.step(.008); val now = m.sinceStrike < .05; if (now && !was) strikes++; was = now }; assertTrue("$strikes", strikes in 3..5)
    }

    @Test fun changingPlaceEndsTheDragAndKeepsTheHour() {
        val m = motion(); m.drag(16.2); m.run(.5); m.show(Sample.places[5]); m.run(3.0)
        assertFalse(m.dragging); assertEquals(16.0, m.hour, 0.0); assertEquals(Sample.places[5].day.temp(16.0), m.temperature, .01)
    }

    @Test fun wordsForTheHours() {
        val d = lake.day
        assertEquals(listOf("Clear night", "Morning mist", "Sunny", "Partly cloudy", "Cloudy", "Rain", "Thunderstorm", "Light rain", "Sunset 8:12 pm"), listOf(2, 5, 8, 10, 13, 14, 15, 16, 19).map { d.label(it.toDouble(), false) })
        assertEquals("Sunset 20:12", d.label(19.0, true)); assertEquals("12:05 am", clockTime(.0833, false)); assertEquals("12:30 pm", clockTime(12.5, false))
        assertEquals(Sky.STORM, hourOf(1, 99).sky); assertEquals(Sky.SNOW, hourOf(1, 86).sky); assertEquals(Sky.RAIN, hourOf(1, 51).sky); assertEquals(Sky.CLEAR, hourOf(1, 0).sky)
    }

    /** Short polar days, days without sunset, and forecasts with fewer hours must still give a picture. */
    @Test fun unusualDays() {
        for ((rise, set) in listOf(12.0 to 12.1, .0 to 24.0, 3.0 to .6, 10.9 to 13.1)) for (n in listOf(1, 5, 23, 24, 25)) for (sky in Sky.entries) {
            val d = Day(List(n) { Hour(-it, sky) }, rise, set); val m = SceneMotion(ScenePlace("x", 11, d), 0.0)
            for (h in 0..23) { val p = d.palette(h + .5); assertTrue(p.wave in 0.0..1.0); assertTrue(p.tone(T.TOP).isFinite()) }
            m.glideTo(24.0); m.run(4.0); assertEquals(d.last.toDouble(), m.hour, 0.0)
        }
    }

    private val windows = listOf(1080 to 2400, 2400 to 1080, 1600 to 2560, 2560 to 1600, 700 to 700, 1080 to 800, 540 to 2200)

    @Test fun layoutFitsEveryWindow() {
        phone().let { assertEquals(4, it.cell); assertEquals(270, it.w); assertEquals(600, it.h); assertFalse(it.wide) }
        assertTrue(SceneLayout.of(2400, 1080, 2.625f).wide); assertEquals(6, SceneLayout.of(1600, 2560, 2f).cell)
        for ((w, h) in windows) {
            val l = SceneLayout.of(w, h, 2.5f, Insets(90, 130, 90, 60))
            assertTrue("$l", l.barStart > 0 && l.barEnd < l.w && l.barEnd - l.barStart > 120 && l.barBase in l.bank until l.h)
            assertTrue("$l", l.horizon < l.bank && l.nameY * l.cell >= 130 && l.digitsRight * l.cell <= w - 90)
        }
    }

    /** Every place, window and hour must draw with only known codes, and never outside the picture. */
    @Test fun everyFrameDraws() {
        for ((w, h) in windows) for (p in listOf(0, 1, 4, 6).map { Sample.places[it] }) {
            val l = SceneLayout.of(w, h, 2.5f, tempRoom = Digits.room(p.day)); val f = Frame(l, drawLand(l, p.seed), p.seed); val m = motion(0.0, p)
            for (hour in 0..23 step 3) { m.drag(hour + .4); m.run(.3); f.draw(m)
                assertTrue(f.values.all { it.isFinite() })
                for (i in f.cells.indices step 4) { assertTrue(f.cells[i + 2] in 0..5); assertTrue(f.cells[i + 3] in 0..5) } }
        }
    }

    @Test fun sunNeverSitsBehindTheTemperatureOrName() {
        for ((w, h) in windows.filter { it.first < it.second }) {
            val p = Sample.places[1]; val l = SceneLayout.of(w, h, 2.5f, Insets(0, 100, 0, 60), 200, Digits.room(p.day)); val f = Frame(l, drawLand(l, p.seed), p.seed); val m = motion(7.0, p)
            for (hour in 7..18) { m.drag(hour.toDouble()); m.run(1.0); f.draw(m); val top = l.horizon + (f.values[9] - 71) * 2 - f.values[10] * 2; assertTrue("$w $h at $hour: $top", top >= l.digitsBottom) }
        }
    }

    @Test fun temperatureNeverRunsIntoTheName() {
        for ((w, h) in windows) for (name in listOf(150, 420, 900)) for (t in listOf(7, -7, 12, -12, 104)) {
            val l = SceneLayout.of(w, h, 2.625f, nameWidth = name, tempRoom = Digits.room(t)); val left = leftOfDigits(l, overlay(l, motion(12.0, flat(t))))
            assertTrue("$w $h $name $t: $left", left > l.nameX + l.nameRoom)
        }
    }

    @Test fun widthOfTheTemperature() {
        fun left(t: Int) = phone(170).let { l -> leftOfDigits(l, overlay(l, motion(12.0, flat(t)))) }
        assertTrue(left(-12) < left(12)); assertTrue(left(12) < left(-7) + 12); assertTrue(left(-7) < left(7)); assertTrue(left(104) < left(12))
    }

    @Test fun temperatureRollsThroughEveryNumber() {
        val m = motion(5.0); m.drag(13.0); val seen = HashSet<Int>(); repeat(250) { m.step(.008); seen += m.temperature.toInt() }
        assertTrue("$seen", (6..18).all { it in seen }); assertEquals(18.0, m.temperature, 0.0)
    }

    /** With the week open: a strip with the words, the digits and the sky, none of them in each other's way, on every window. */
    @Test fun theStripOverTheWeekKeepsItsWordsClear() {
        for ((w, h) in windows) for (p in listOf(Sample.places[1], Sample.places[4], Sample.places[6])) {
            val l = SceneLayout.of(w, h, 2.5f, Insets(0, 100, 0, 60), 200, Digits.room(p.day)); val say = "$w $h ${p.name}"
            assertTrue(say, l.lift >= 0 && l.strip > l.quietY && l.strip > l.digitsBottom && l.strip < l.h * .75 && l.horizon - l.lift >= l.strip)
            assertTrue("$say arrow", l.barBase * l.cell + (if (l.wide) 46 else 57) * 2.5 <= l.h * l.cell - 60)
            val f = Frame(l, drawLand(l, p.seed), p.seed); val m = motion(7.0, p); f.draw(m)
            fun digits() = (0 until l.digitsBottom).sumOf { y -> (l.digitsLeft until l.digitsRight).count { x -> f.cells[((y + f.lift) * l.w + x) * 4 + 3] > 0 } }
            for (hour in 7..18) { m.drag(hour.toDouble()); m.run(1.5); m.rise = 0f; f.draw(m); val closed = digits(); m.rise = 1f; f.draw(m); assertEquals(l.lift, f.lift)
                assertEquals("$say digits stay put", closed, digits())
                val top = l.horizon + (f.values[9] - 71) * 2 - f.values[10] * 2 - f.lift; if (!l.wide && l.horizon - l.lift > l.digitsBottom + 60) assertTrue("$say sun at $hour: $top", top >= l.digitsBottom)
                for (y in 0 until l.quietY + f.lift) for (x in 0 until l.digitsLeft - 11) assertEquals("$say rain on the name", 0, f.cells[(y * l.w + x) * 4 + 2].toInt())
                assertTrue("$say no bars", (l.quietY + f.lift + 60 until l.h).none { y -> (0 until l.w).any { x -> f.cells[(y * l.w + x) * 4 + 3] in 1..4 } } || p.train) }
        }
    }
    @Test fun barsLeaveWithTheWeekAndComeBack() {
        val l = phone(); val m = motion(); val out = ByteArray(l.w * l.h * 4); val o = Overlay(l, out)
        fun bars(rise: Float): List<Int> { out.fill(0); o.draw(m, (l.lift * rise).toInt(), rise); return (l.digitsBottom + l.lift + 6 until l.h).filter { y -> (0 until l.w).any { out[(y * l.w + it) * 4 + 3] > 0 } } }
        val rest = bars(0f); val part = bars(.2f); assertTrue(part.isNotEmpty() && part.max() < rest.max()); assertTrue(bars(.5f).isEmpty()); assertEquals(rest, bars(0f))
    }
    @Test fun aDayIsSummedUpByItsWakingHours() {
        fun day(vararg at: Pair<IntRange, Sky>) = Day(List(25) { h -> Hour(10, at.firstOrNull { h in it.first }?.second ?: Sky.CLEAR) }).mostly
        assertEquals(Sky.CLEAR, day()); assertEquals("fog before dawn", Sky.CLEAR, day(0..5 to Sky.FOG)); assertEquals("one wet hour", Sky.CLEAR, day(9..9 to Sky.RAIN)); assertEquals(Sky.RAIN, day(9..11 to Sky.RAIN))
        assertEquals(Sky.STORM, day(15..15 to Sky.STORM, 16..20 to Sky.RAIN)); assertEquals(Sky.SNOW, day(8..12 to Sky.SNOW, 13..14 to Sky.RAIN)); assertEquals(Sky.CLOUDY, day(0..24 to Sky.CLOUDY)); assertEquals(Sky.PARTLY_CLOUDY, day(6..13 to Sky.CLOUDY)); assertEquals(Sky.WIND, day(10..16 to Sky.WIND))
        val d = Day(List(24) { Hour(5 + it) } + Hour(-9)); assertEquals(28, d.high); assertEquals("the midnight after belongs to the next day", 5, d.lowest)
    }
}
