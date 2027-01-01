package com.biplov.skymere

import com.biplov.skymere.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.nio.file.Files

@OptIn(ExperimentalCoroutinesApi::class)
class ModelTest {
    private val queue = StandardTestDispatcher(); private val dir = Files.createTempDirectory("lake").toFile()
    private val text = javaClass.getResource("/api/mumbai.json")!!.readText()
    private var time = 1798097000000L // 24 December 2026, 12:53 in Mumbai
    private var calls = 0; private var fail: Trouble? = null
    private val a = FAMOUS[0].place; private val b = FAMOUS[1].place; private val c = Place(9, "Leh", "Ladakh", "India", 34.16504, 77.58402)
    private fun model() = WeatherModel(Store(dir), Service { u -> if ("air-quality" in u) { airCalls++; airText ?: throw ServiceException(Trouble.UNREACHABLE) } else { calls++; fail?.let { throw ServiceException(it) }; text } }, { time }, queue).also { settle() }
    private var airCalls = 0; private var airText: String? = null
    private fun settle() = queue.scheduler.advanceUntilIdle()
    @Before fun start() { Dispatchers.setMain(queue); Store(dir).save(Settings(welcomed = true, seen = Settings.NEWS)) }
    @After fun end() { Dispatchers.resetMain(); dir.deleteRecursively() }

    @Test fun firstPlaceArrivesAndIsRememberedOffline() {
        val m = model(); assertNull(m.current); m.open(a); assertTrue(m.loading(a)); assertEquals(1, m.visit); settle()
        assertFalse(m.loading(a)); assertNotNull(m.forecast(a)!!.today(m.now)); assertEquals(1, calls)
        fail = Trouble.UNREACHABLE; time += 3 * 3_600_000 // later, in a tunnel
        val again = model(); assertEquals(a, again.current); assertNotNull(again.forecast(a)); again.resume(); settle()
        assertEquals(Trouble.UNREACHABLE, again.trouble(a)); assertEquals("Updated 3 h ago", ageText(again.forecast(a)!!.fetchedAt, again.now)); assertTrue(sceneOf(a, again.forecast(a), again.now).known)
        fail = null; again.resume(); settle(); assertNull(again.trouble(a)); assertNull(ageText(again.forecast(a)!!.fetchedAt, again.now))
    }

    /** Nothing is looked up for someone new until they have chosen on the welcome page, and that page comes only once. */
    @Test fun someoneNewChoosesFirst() {
        java.io.File(dir, "settings.json").delete(); var asked = 0; fun make() = WeatherModel(Store(dir), Service { if ("geojs" in it) asked++; world(it) }, { time }, queue)
        val m = make(); assertTrue(m.greeting); m.resume(); settle(); assertNull(m.current); assertEquals(0, asked)
        m.welcomed(); settle(); assertFalse(m.greeting); m.resume(); settle(); assertEquals("a search may be under way", 0, asked)
        val later = make(); assertFalse(later.greeting); later.resume(); settle(); assertEquals(1, asked); assertNotNull(later.current)
    }
    @Test fun aListOnlyLookedAtIsNotChanged() {
        val m = model(); m.open(a); settle(); val look = WeatherModel(Store(dir), Service(::world), { time }, queue, keep = false); settle(); look.open(b); settle(); assertEquals(b, look.current)
        val again = model(); assertEquals(listOf(a), again.places.toList()); assertEquals(a, again.current)
    }

    @Test fun weatherOfAForgottenCityIsClearedAway() {
        val m = model(); m.open(a); settle(); m.open(b); settle(); m.remove(b); settle(); assertTrue(java.io.File(dir, "forecast-${b.id}.json").exists()) // the app is closed before Undo runs out
        val again = model(); assertFalse(java.io.File(dir, "forecast-${b.id}.json").exists()); assertNotNull(again.forecast(a)); assertEquals(listOf(a), again.places.toList())
    }
    /** Looking up where someone is takes a while. Whoever has opened a city meanwhile stays there. */
    @Test fun aLateFindDoesNotSwitchCities() {
        val here = """{"city":"Leh","region":"Ladakh","country":"India","latitude":"34.17","longitude":"77.58"}"""
        val m = WeatherModel(Store(dir), Service { u -> if ("geojs" in u) here else if ("search" in u) javaClass.getResource("/api/leh.json")!!.readText() else if ("air-quality" in u) throw ServiceException(Trouble.UNREACHABLE) else text }, { time }, queue); settle()
        m.open(a); settle(); m.find(); m.open(b); settle(); assertEquals(b, m.current); assertTrue(m.places.any { it.name == "Leh" }); m.find(); settle(); assertEquals("Leh", m.current?.name)
    }

    @Test fun nothingSavedAndNoInternet() {
        fail = Trouble.UNREACHABLE; val m = model(); m.open(c); settle(); assertFalse(sceneOf(c, m.forecast(c), m.now).known); assertEquals(Trouble.UNREACHABLE, m.trouble(c))
        val before = calls; repeat(3) { time += 10_000; m.tick(); settle() }; assertEquals(before, calls) // waits instead of hammering
        fail = null; m.refresh(c, asked = true); settle(); assertTrue(sceneOf(c, m.forecast(c), m.now).known)
    }

    @Test fun asksOnlyWhenOldAndNeverTwiceAtOnce() {
        val m = model(); m.open(a); m.refresh(a); m.refresh(a, asked = true); settle(); assertEquals(1, calls)
        time += 29 * 60_000; m.tick(); settle(); assertEquals(1, calls); time += 60_000; m.tick(); settle(); assertEquals(2, calls)
    }

    @Test fun brokenAnswerKeepsTheOldWeather() {
        val good = model(); good.open(a); settle(); val m = WeatherModel(Store(dir), Service { "<html>login</html>" }, { time }, queue); time += 3_600_000; m.tick(); settle()
        assertEquals(Trouble.FAULT, m.trouble(a)); assertNotNull(m.forecast(a)); assertNotNull(Store(dir).forecast(a.id))
    }

    @Test fun listCanBeChangedAndUndone() {
        val m = model(); m.open(a); m.open(b); m.open(c); m.open(a.copy(name = "Bombay")); settle(); assertEquals(listOf(a, b, c), m.places.toList()); assertEquals(a, m.current)
        m.move(c, -1); m.move(c, 5); m.move(a, -1); assertEquals(listOf(a, c, b), m.places.toList())
        m.remove(a); assertEquals(c, m.current); m.undoRemove(); assertEquals(listOf(a, c, b), m.places.toList()); assertNull(m.removed)
        m.remove(a); m.remove(c); settle(); assertNull(Store(dir).forecast(a.id)); m.forgetRemoved(); m.remove(b); settle(); assertNull(m.current)
        assertEquals(0, model().places.size); m.undoRemove(); settle(); assertEquals(b, m.current); assertEquals(listOf(b), model().places.toList())
    }

    /** Opened again after a while it asks at once, and shows meanwhile what a widget has fetched. */
    @Test fun openingItAsksForNewWeather() {
        val m = model(); m.open(a); settle(); assertEquals(1, calls); m.pause(); time += 4 * 60_000; m.resume(); settle(); assertEquals("only a glance elsewhere", 1, calls)
        m.pause(); time += 5 * 60_000; m.resume(); assertTrue(m.loading(a)); settle(); assertEquals(2, calls); m.pause(); time += 60_000; Store(dir).save(a.id, text, time); m.resume(); settle(); assertEquals(2, calls); assertEquals("from a widget", time, m.forecast(a)!!.fetchedAt)
        m.pause(); Store(dir).save(a.id, text, time - 1000); m.resume(); settle(); assertEquals("never back to an older one", time, m.forecast(a)!!.fetchedAt)
        val again = model(); assertEquals(2, calls); again.resume(); settle(); assertEquals("started anew", 3, calls); fail = Trouble.UNREACHABLE; again.pause(); time += 6 * 60_000; again.resume(); settle(); assertNotNull("the last known weather stays", again.forecast(a))
        fail = Trouble.BUSY; for (i in 1..3) { again.pause(); time += 6 * 60_000; again.resume(); settle() }; fail = null; again.pause(); time += 6 * 60_000; again.resume(); settle(); assertNull("a failure before does not keep it waiting", again.trouble(a)); assertEquals(time, again.forecast(a)!!.fetchedAt)
    }
    @Test fun aPullTakesItsMoment() {
        val m = model(); m.open(a); settle(); m.pull(a); m.pull(a); queue.scheduler.advanceTimeBy(850); assertTrue(m.loading(a)); queue.scheduler.advanceTimeBy(100); assertFalse(m.loading(a)); assertEquals("fresh or not, and once", 2, calls); assertNull(m.trouble(a))
        fail = Trouble.UNREACHABLE; m.pull(a); queue.scheduler.advanceTimeBy(850); assertTrue(m.loading(a)); settle(); assertEquals(Trouble.UNREACHABLE, m.trouble(a)); assertNotNull(m.forecast(a))
    }

    @Test fun returnsToThePresentHourAfterALongBreak() {
        val m = model(); m.open(a); settle(); val v = m.visit; m.pause(); time += 5 * 60_000; m.resume(); assertEquals(v, m.visit); m.pause(); time += 31 * 60_000; m.resume(); assertEquals(v + 1, m.visit)
    }

    private val year = """{"daily":{"temperature_2m_mean":[${List(365) { if (it < 180) 12 else 21 }.joinToString()}],"precipitation_sum":[${List(365) { if (it == 3) "null" else "6" }.joinToString()}]}}"""
    private val hills = """{"elevation":[1500,1600,1700,1800,1900,1500,1500,1500,1500,1400,1300,900,800,700,600,1200,2000]}"""
    private fun world(u: String) = when { "elevation" in u -> hills; "archive" in u -> { assertTrue("start_date=2025-01-01" in u); year }; "geojs" in u -> """{"city":"Bengaluru","region":"Karnataka","country":"India","latitude":"12.9753","longitude":"77.591"}"""; "search" in u -> """{"generationtime_ms":1}"""; else -> text }

    @Test fun firstCityComesFromTheConnectionAndOnlyOnce() {
        val m = WeatherModel(Store(dir), Service(::world), { time }, queue); m.resume(); assertTrue(m.loading(Place.NOWHERE)); settle()
        assertEquals("Bangalore", m.current?.name); assertEquals(1, m.places.size); m.find(); settle(); assertEquals(1, m.places.size)
        var asked = 0; val again = WeatherModel(Store(dir), Service { if ("geojs" in it) asked++; world(it) }, { time }, queue); again.resume(); settle(); assertEquals(0, asked)
        again.remove(again.places[0]); settle(); again.resume(); settle(); assertEquals(0, asked); assertNull(again.current)
    }
    @Test fun thePhonesOwnLocationComesFirst() {
        val m = WeatherModel(Store(dir), Service { check("geojs" !in it); world(it) }, { time }, queue, { unnamed("Hilltop", "Meghalaya", "India", 25.5712, 91.8801) }); m.resume(); settle()
        val p = m.current!!; assertEquals("Hilltop", p.name); assertEquals(25.57, p.lat, 1e-9); assertTrue(p.id < -1)
        assertEquals(com.biplov.skymere.art.Facts(1500, 2000, 0, 2184, 12, 21), p.facts); assertEquals(p, WeatherModel(Store(dir), Service(::world), { time }, queue).current)
        assertEquals(com.biplov.skymere.art.Ground.HIGH_HILLS, p.look!!.ground); assertTrue(p.look!!.green); assertNull(a.look)
    }
    @Test fun notFoundIsSaidAndTriedAgain() {
        fail = Trouble.UNREACHABLE; val m = model(); m.resume(); settle(); assertNull(m.current); assertEquals(Trouble.UNREACHABLE, m.trouble(Place.NOWHERE)); val n = calls; m.resume(); settle(); assertEquals(n, calls)
        val ok = WeatherModel(Store(dir), Service { u -> if ("geojs" in u) """{"country":"India","latitude":"20","longitude":"77"}""" else world(u) }, { time }, queue); ok.refresh(Place.NOWHERE, asked = true); settle(); assertEquals("India", ok.current?.name)
    }
    @Test fun missingLandFactsDoNotHoldUpTheWeather() { val m = WeatherModel(Store(dir), Service { if ("elevation" in it) throw ServiceException(Trouble.BUSY) else world(it) }, { time }, queue); m.open(c); settle(); assertNotNull(m.forecast(c)); assertNull(m.current!!.facts); assertNotNull(m.current!!.look) }

    /** Every combination of land, size and window draws without a slip, and the same place always looks the same. */
    @Test fun everyLookCanBeDrawn() {
        val kinds = HashSet<Any?>(); val l = com.biplov.skymere.scene.SceneLayout.of(1080, 2400, 2.625f); val side = com.biplov.skymere.scene.SceneLayout.of(2400, 1080, 2.625f)
        for ((i, q) in REAL.withIndex()) for (n in 0..2) {
            val look = com.biplov.skymere.art.Look.of(i * 31 + n * 977, q.country, q.region, q.people, q.facts) ?: continue; kinds.add(listOf(look.ground, look.main, look.second, look.front, look.homes, look.field, look.raised, look.spit)); assertEquals(look, com.biplov.skymere.art.Look.of(i * 31 + n * 977, q.country, q.region, q.people, q.facts))
            for (w in listOf(l, side, com.biplov.skymere.scene.SceneLayout.small(735, 268, 2.625f), com.biplov.skymere.scene.SceneLayout.of(1080, 900, 2.625f, widget = true))) assertArrayEquals(com.biplov.skymere.art.drawLand(w, look.seed, look).rgba, com.biplov.skymere.art.drawLand(w, look.seed, look).rgba)
        }
        val seen = kinds.filterNotNull().flatMap { it as List<*> }.toMutableSet()
        // The rest of the world: whatever has not been drawn yet is, once.
        for (q in WORLD) for (n in 0..60) { val look = com.biplov.skymere.art.Look.of(n * 7919 + 5, q.country, q.region, q.people, q.facts) ?: continue; val parts = listOf(look.main, look.second, look.homes, look.field); if (seen.containsAll(parts)) continue; seen.addAll(parts)
            for (w in listOf(l, side, com.biplov.skymere.scene.SceneLayout.small(735, 268, 2.625f))) assertArrayEquals("${q.name} $look", com.biplov.skymere.art.drawLand(w, look.seed, look).rgba, com.biplov.skymere.art.drawLand(w, look.seed, look).rgba) }
        for (p in com.biplov.skymere.art.Piece.entries.filter { it < com.biplov.skymere.art.Piece.BAZAAR_CLOCK }) assertTrue("$p never appears", p in seen); for (g in com.biplov.skymere.art.Ground.entries) assertTrue("$g never appears", g in seen)
        for (h in com.biplov.skymere.art.Homes.entries + com.biplov.skymere.art.Field.entries + listOf(true, -1, 0, 1)) assertTrue("$h never appears", h in seen)
    }

    /** Air quality has a service of its own: it may fail quietly, is asked for the open city only, and is kept for later. */
    @Test fun airQualityComesAndFailsOnItsOwn() {
        val m = model(); m.open(a); settle(); assertNotNull(m.forecast(a)); assertNull(m.air(a)); assertNull(m.trouble(a)); val tries = airCalls; repeat(3) { time += 5_000; m.tick(); settle() }; assertEquals(tries, airCalls)
        airText = """{"hourly":{"time":[${time / 1000 / 3600 * 3600}],"us_aqi":[72]}}"""; time += 31 * 60_000; m.tick(); settle(); assertEquals(72, m.air(a)!!.at(time / 1000 - 31 * 60)); val got = airCalls
        time += 2 * 3_600_000; m.tick(); m.refreshAll(); settle(); assertEquals(got, airCalls); assertEquals(72, model().air(a)!!.at(time / 1000 - 151 * 60))
        m.open(b); settle(); assertNotNull(m.air(b)); m.remove(a); m.forgetRemoved(); settle(); assertNull(Store(dir).air(a.id)); assertNull(m.air(a))
    }
}
