package com.biplov.skymere

import com.biplov.skymere.art.City
import com.biplov.skymere.data.*
import com.biplov.skymere.scene.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.ZoneId
import java.time.ZonedDateTime

/** A day as it was told by the hour, without what the quarters say about the present. */
internal fun Forecast.day(i: Int, fahrenheit: Boolean = false) = day(i, 0L, fahrenheit)
internal fun Forecast.reading(i: Int, h: Int) = reading(i, h, 0L)

class DataTest {
    private fun real(name: String) = javaClass.getResource("/api/$name.json")!!.readText()
    private fun millis(zone: String, y: Int, mo: Int, d: Int, h: Int) = ZonedDateTime.of(y, mo, d, h, 20, 0, 0, ZoneId.of(zone)).toInstant().toEpochMilli()
    private val mumbai = FAMOUS[0].place

    /** A made-up answer in the service's format, one value per real hour, so clock changes shape it as they would there. */
    private fun answer(zone: String, y: Int, mo: Int, d: Int, days: Int = 2, temp: (Int) -> Double? = { it.toDouble() }, code: (Int) -> Int? = { 0 }, more: String = "", quarters: String = ""): String {
        val z = ZoneId.of(zone); val from = ZonedDateTime.of(y, mo, d, 0, 0, 0, 0, z); val end = from.plusDays(days.toLong())
        val hours = generateSequence(from.toInstant()) { it.plusSeconds(3600) }.takeWhile { it < end.toInstant() }.map { it.epochSecond }.toList(); val starts = List(days) { from.plusDays(it.toLong()) }
        return """{"timezone":"$zone","utc_offset_seconds":0,$quarters"hourly":{"time":$hours,"temperature_2m":${hours.indices.map(temp)},"weather_code":${hours.indices.map(code)}$more},
            "daily":{"time":${starts.map { it.toEpochSecond() }},"sunrise":${starts.map { it.withHour(6).toEpochSecond() }},"sunset":${starts.map { it.withHour(18).withMinute(30).toEpochSecond() }}}}"""
    }

    @Test fun readsARealForecast() {
        val f = Forecast(real("mumbai"), 0); val now = millis("Asia/Kolkata", 2026, 12, 24, 13)
        assertEquals(0, f.today(now)); assertEquals(6, f.today(millis("Asia/Kolkata", 2026, 12, 30, 23))); assertNull(f.today(millis("Asia/Kolkata", 2026, 12, 31, 1))); assertNull(f.today(millis("Asia/Kolkata", 2026, 12, 23, 1)))
        for (i in 0..6) { assertEquals(25, f.day(i)!!.hours.size); if (i < 6) assertEquals("day $i ends as the next begins", f.day(i + 1)!!.hours[0].temp, f.day(i)!!.hours[24].temp) else assertEquals(f.day(6)!!.hours[23].temp, f.day(6)!!.hours[24].temp) }; assertNull(f.day(7))
        val d = f.day(0)!!; assertEquals(7.15, d.sunrise, .1); assertEquals(18.1, d.sunset, .1); assertEquals(32, d.hours.maxOf { it.temp }); assertEquals(Light.ORDINARY, d.light); assertEquals(13, f.local(now).hour)
    }

    @Test fun polarDaysAreNotBroken() {
        val dark = Forecast(real("tromso"), 0).day(0)!!; val bright = Forecast(real("mcmurdo"), 0).day(0)!!
        assertEquals(Light.SUN_STAYS_DOWN, dark.light); assertEquals(Light.SUN_STAYS_UP, bright.light)
        for (d in listOf(dark, bright, Day(List(24) { Hour(0) }, light = Light.SUN_STAYS_DOWN), Day(List(24) { Hour(0) }, light = Light.SUN_STAYS_UP))) for (h in 0..230) {
            val p = d.palette(h / 10.0); assertTrue(p.wave in 0.0..1.0); val night = nightAt(d.solar(h / 10.0))
            if (d.light == Light.SUN_STAYS_UP) assertTrue(night < .01) else assertTrue(night > .5)
            assertFalse(d.label(h / 10.0, true).startsWith("Sunset")); if (d.light == Light.SUN_STAYS_DOWN) assertNotEquals("Sunny", d.label(h / 10.0, true))
        }
    }

    @Test fun clockChangesKeepEveryBar() {
        val spring = Forecast(answer("Europe/London", 2027, 3, 28), 0) // 1 am does not exist
        assertEquals(listOf(0, 0, 1, 2), spring.day(0)!!.hours.take(4).map { it.temp }); assertEquals(22, spring.day(0)!!.hours[23].temp); assertEquals(23, spring.day(1)!!.hours[0].temp); assertEquals(6.0, spring.day(0)!!.sunrise, .001)
        val autumn = Forecast(answer("Europe/London", 2026, 10, 25), 0) // 1 am comes twice
        assertEquals(listOf(0, 1, 3, 4), autumn.day(0)!!.hours.take(4).map { it.temp }); assertEquals(25, autumn.day(1)!!.hours[0].temp); assertEquals(18.5, autumn.day(0)!!.sunset, .001)
        val half = Forecast(answer("Australia/Lord_Howe", 2026, 10, 4), 0); assertEquals(25, half.day(0)!!.hours.size) // a half-hour change
    }

    /** The real service steps its days by exactly 24 hours, also across a clock change. */
    @Test fun theWeekKeepsItsDaysWhenClocksChange() {
        for ((zone, y, mo, d) in listOf(listOf("Europe/London", 2027, 10, 27), listOf("America/New_York", 2026, 10, 28), listOf("Australia/Sydney", 2027, 3, 31), listOf("Europe/London", 2027, 3, 24), listOf("Asia/Kolkata", 2026, 12, 24))) {
            val z = ZoneId.of(zone as String); val first = java.time.LocalDate.of(y as Int, mo as Int, d as Int); val start = first.atStartOfDay(z).toEpochSecond(); val stamps = List(7) { start + it * 86_400L }
            val rises = List(7) { first.plusDays(it.toLong()).atTime(7, 0).atZone(z).toEpochSecond() }
            val f = Forecast("""{"timezone":"$zone","hourly":{"time":${List(168) { start + it * 3600L }},"temperature_2m":${List(168) { it / 24 }},"weather_code":${List(168) { 0 }}},"daily":{"time":$stamps,"sunrise":$rises,"sunset":${rises.map { it + 36_000 }},"precipitation_probability_max":${List(7) { it * 10 }}}}""", 0)
            assertEquals(zone, List(7) { first.plusDays(it.toLong()) }, (0..6).map(f::date)); assertEquals(List(7) { it * 10 }, (0..6).map(f::chance)); for (i in 0..6) assertEquals("$zone $i", 7.0, f.day(i)!!.sunrise, .001)
            assertEquals(7, f.ahead(start * 1000 + 40_000_000).size)
        }
    }

    @Test fun missingValuesBorrowFromTheirNeighbour() {
        val f = Forecast(answer("Asia/Tokyo", 2026, 12, 24, temp = { if (it in 3..5 || it == 0) null else it.toDouble() }, code = { if (it in 7..8) null else 61 }), 0)
        assertEquals(listOf(1, 1, 2, 2, 2, 2, 6), f.day(0)!!.hours.take(7).map { it.temp }); assertEquals(listOf(Sky.RAIN, Sky.CLEAR, Sky.RAIN), f.day(0)!!.hours.slice(6..8).map { it.sky })
        val none = Forecast(answer("Asia/Tokyo", 2026, 12, 24, temp = { null }), 0); assertNull(none.day(0)); assertNull(none.today(millis("Asia/Tokyo", 2026, 12, 24, 5)))
    }

    @Test fun windAndFreezingRainHaveTheirOwnWords() {
        val f = Forecast(answer("Asia/Tokyo", 2026, 12, 24, code = { if (it == 10) 66 else if (it == 11) 61 else 2 }, more = ""","wind_gusts_10m":${List(48) { if (it in 9..11) 70 else 5 }}"""), 0).day(0)!!
        assertEquals("Windy", f.label(8.0, true)); assertEquals("Freezing rain", f.label(9.0, true)); assertEquals("Light rain", f.label(10.0, true)); assertEquals("Partly cloudy", f.label(12.0, true))
    }

    /** The service tells the rain of the hour before each time, and clouds for the time itself. */
    @Test fun rainFallsInItsOwnHour() {
        val cloud = ""","cloud_cover":${List(48) { if (it == 20) 90 else 50 }},"precipitation_probability":${List(48) { it }},"wind_gusts_10m":${List(48) { it * 1.0 }},"uv_index":${List(48) { it / 10.0 }}"""
        val f = Forecast(answer("Asia/Kolkata", 2026, 12, 29, code = { if (it in 16..20) 61 else 3 }, more = cloud), 0); val sky = f.day(0)!!.hours.map { it.sky }
        assertEquals((15..19).toList(), sky.indices.filter { sky[it] == Sky.RAIN }); assertEquals("only its clouds are known once the rain is over", Sky.CLOUDY, sky[20]); assertEquals(Sky.CLOUDY, sky[14])
        f.reading(0, 15).let { assertEquals(16.0, it.chance!!, 0.0); assertEquals(16.0, it.gust!!, 0.0); assertEquals(1.6, it.uv!!, 0.0); assertEquals(15.0, it.temp!!, 0.0) }; assertEquals("over midnight", 24.0, f.reading(0, 23).chance!!, 0.0); assertEquals("nothing comes after the last", 47.0, f.reading(1, 23).chance!!, 0.0)
        val last = Forecast(answer("Asia/Kolkata", 2026, 12, 29, days = 1, code = { if (it == 23) 61 else 0 }), 0).day(0)!!.hours; assertEquals(listOf(Sky.CLEAR, Sky.RAIN, Sky.RAIN, Sky.RAIN), last.slice(21..24).map { it.sky })
        val autumn = Forecast(answer("Europe/London", 2026, 10, 25, code = { if (it == 4) 61 else 0 }), 0).day(0)!!.hours; assertEquals("1 am comes twice, so the fifth time is 3 am", listOf(2), autumn.indices.filter { autumn[it].sky == Sky.RAIN })
    }
    /** From 14:30 in quarters: dry, then rain from 15:00 to 15:30. */
    private fun fine(codes: List<Int?> = listOf(2, 2, 2, 61, 61) + List(19) { 2 }, temps: List<Double?> = List(24) { 20 + it / 10.0 }) = (millis("Asia/Kolkata", 2026, 12, 29, 14) / 1000 + 600).let { from ->
        """"minutely_15":{"time":${List(24) { from + it * 900L }},"temperature_2m":$temps,"apparent_temperature":${List(24) { 30 + it }},"weather_code":$codes,"cloud_cover":${List(24) { 50 }},"wind_gusts_10m":${List(24) { 10 + it }}},""" }
    @Test fun thePresentHourIsToldByItsQuarters() {
        val f = Forecast(answer("Asia/Kolkata", 2026, 12, 29, temp = { 25.0 }, code = { 3 }, more = ""","apparent_temperature":${List(48) { 27 }},"precipitation_probability":${List(48) { 40 }}""", quarters = fine()), 0)
        fun at(h: Int, m: Int) = millis("Asia/Kolkata", 2026, 12, 29, h) + (m - 20) * 60_000L
        fun sky(h: Int, m: Int) = f.day(0, at(h, m))!!.hours[h]
        assertEquals("before the first quarter", 25 to Sky.CLOUDY, sky(14, 20).let { it.temp to it.sky }); assertEquals(20 to Sky.PARTLY_CLOUDY, sky(14, 30).let { it.temp to it.sky }); assertEquals(Sky.PARTLY_CLOUDY, sky(14, 59).sky)
        assertEquals("the rain of a quarter is told at its end", Sky.RAIN, sky(15, 0).sky); assertEquals(Sky.RAIN, sky(15, 29).sky); assertEquals(Sky.PARTLY_CLOUDY, sky(15, 31).sky); assertEquals("what is to come stays as it was told", Sky.CLOUDY, f.day(0, at(15, 0))!!.hours[16].sky)
        assertEquals("the hour that has just passed keeps its last quarter", sky(14, 50), f.day(0, at(15, 5))!!.hours[14]); assertEquals("quarters run out after six hours", 22, f.day(0, at(20, 29))!!.hours[20].temp); assertEquals(25, f.day(0, at(21, 0))!!.hours[21].temp)
        assertSame("nothing has changed", f.day(0, at(14, 30)), f.day(0, at(14, 44))); assertSame("nor for another day", f.day(1), f.day(1, at(15, 0))); assertNotSame(f.day(0, at(14, 50)), f.day(0, at(15, 0))); assertEquals(Sky.RAIN, f.day(0, at(15, 0), true)!!.hours[15].sky); assertEquals(68, f.day(0, at(15, 0), true)!!.hours[15].temp)
        f.reading(0, 14, at(14, 50)).let { assertEquals(20.1, it.temp!!, 0.0); assertEquals(31.0, it.feels!!, 0.0); assertEquals(12.0, it.gust!!, 0.0); assertEquals("only told by the hour", 40.0, it.chance!!, 0.0) }; assertEquals(27.0, f.reading(0, 16, at(14, 50)).feels!!, 0.0)
        assertEquals(Sky.RAIN, sceneOf(mumbai, f, at(15, 10)).day.hours[15].sky); assertEquals(Sky.RAIN, com.biplov.skymere.ui.Ahead.of(f, at(15, 10))[0].day.hours[15].sky)
        val gaps = Forecast(answer("Asia/Kolkata", 2026, 12, 29, temp = { 25.0 }, quarters = fine(List(24) { null }, List(24) { null })), 0); assertEquals("holes are filled by the hour", 25, gaps.day(0, at(15, 0))!!.hours[15].temp); assertEquals(25.0, gaps.reading(0, 15, at(15, 0)).temp!!, 0.0)
    }

    @Test fun nonsenseIsRefused() { for (t in listOf("", "<html>", "{}", """{"error":true,"reason":"x"}""")) assertTrue(t, runCatching { Forecast(t, 0) }.isFailure) }

    @Test fun placesFindTheirPicture() {
        fun at(lat: Double, lon: Double) = Place(1, "x", "", "", lat, lon)
        assertEquals(City.DELHI, at(28.62137, 77.2148).city); assertEquals(City.NEW_YORK, at(40.68, -73.94).city); assertNull(at(42.98339, -81.23304).city); assertNull(at(19.997, 73.79).city) // London in Ontario, Nashik
        for (f in FAMOUS) { assertEquals(f.city, f.place.city); assertEquals(f.city.seed, f.place.seed) }
        assertEquals(at(34.165, 77.584).seed, at(34.165, 77.584).seed); assertTrue(at(-33.9, -70.7).seed >= 1000)
        // Neighbours keep a scene of their own: Johor Bahru, Oakland, Shenzhen, Gandhinagar, Noida stays with Delhi
        for ((lat, lon) in listOf(1.4655 to 103.7578, 37.8044 to -122.2712, 22.5455 to 114.0683, 23.2167 to 72.6833)) assertNull("$lat $lon", at(lat, lon).city); assertEquals(City.DELHI, at(28.58, 77.33).city)
        assertEquals("every city can be found", City.entries.toSet(), FAMOUS.map { it.city }.toSet()); assertEquals(FAMOUS.size, FAMOUS.map { it.place.id }.toSet().size); assertEquals(FAMOUS.size, FAMOUS.map { it.city }.toSet().size)
    }

    /** The place search writes some countries its own way and leaves others out. */
    @Test fun countriesAreKnownByEveryName() {
        val f = com.biplov.skymere.art.Facts(5, 20, 0, 850, 4, 18); val dry = f.copy(rain = 400, cold = 2, warm = 23); fun look(c: String, g: com.biplov.skymere.art.Facts = f) = com.biplov.skymere.art.Look.of(4242, c, "", 90_000, g)!!
        for (c in listOf("Netherlands", "The Netherlands")) assertEquals(c, com.biplov.skymere.art.Homes.CANAL, look(c).homes); for (c in listOf("Türkiye", "Turkey", "Republic of Türkiye")) { assertEquals(c, com.biplov.skymere.art.Piece.MOSQUE, look(c, dry).main); assertEquals(look("Türkiye", dry), look(c, dry)) }
        fun found(name: String, more: String) = Place.fromSearch("""{"results":[{"id":7,"name":"$name","latitude":64.2,"longitude":-51.7$more}]}""").single()
        assertEquals("Greenland", found("Nuuk", ""","country_code":"GL"""").country); assertEquals(com.biplov.skymere.art.Homes.BOARDS, found("Nuuk", ""","country_code":"GL"""").look!!.homes); assertEquals("Netherlands", found("Delft", ""","country_code":"NL","country":"The Netherlands"""").country)
        for ((code, name) in listOf("FO" to "Faroe Islands", "PR" to "Puerto Rico", "HK" to "Hong Kong", "MO" to "Macao", "PS" to "Palestine", "SJ" to "Svalbard")) assertEquals(name, found("x", ""","country_code":"$code"""").country)
        assertEquals("", found("x", "").country); assertEquals("", found("x", ""","country_code":"?!"""").country)
    }

    @Test fun searchOffersNamesakesAndOtherNames() {
        val leh = Service { real("leh") }.search("Leh"); assertEquals(listOf("Le Havre", "Leh"), leh.take(2).map { it.name }); assertEquals("Ladakh, India", leh[1].where)
        val none = Service { real("none") }
        assertEquals(emptyList<Place>(), none.search("qzxqzx")); assertEquals(listOf("Bangalore"), none.search("bengal").map { it.name }); assertEquals("Mumbai", none.search("Bombay").single().name); assertEquals("Kawaguchiko", none.search("kawag").single().name)
        var asked = ""; Service { asked = it; real("none") }.search(" São Paulo&x=1 "); assertTrue(asked, "name=S%C3%A3o+Paulo%26x%3D1&" in asked)
        assertEquals("England, United Kingdom", FAMOUS[6].place.where); assertEquals("Japan", FAMOUS[4].place.where)
    }

    @Test fun remembersAcrossRestartsAndSurvivesDamage() {
        val dir = Files.createTempDirectory("lake").toFile(); val s = Store(dir)
        assertEquals(0, s.places().places.size); s.save(FAMOUS.take(3).map { it.place }, mumbai.id); s.save(mumbai.id, real("mumbai"), 123L)
        val again = Store(dir); assertEquals(FAMOUS.take(3).map { it.place }, again.places().places); assertEquals(mumbai.id, again.places().current); assertEquals(123L, again.forecast(mumbai.id)!!.fetchedAt)
        File(dir, "places.json").writeText("{\"pla"); File(dir, "forecast-${mumbai.id}.json").writeText("12"); assertEquals(0, again.places().places.size); assertNull(again.forecast(mumbai.id)); assertNull(again.forecast(5))
        s.save(emptyList(), null); assertNull(s.places().current); dir.deleteRecursively()
    }

    @Test fun neverAsksTooOften() {
        val p = Pacing(); val m = 60_000L; assertTrue(p.due(null, 0)); assertFalse(p.due(0, 29 * m)); assertTrue(p.due(0, 30 * m)); assertTrue(p.due(100 * m, 0)) // the phone's clock was set back
        var now = 0L; val waits = List(8) { p.failed(now); var w = 0L; while (!p.due(null, now + w * m)) w++; now += w * m; w }; assertEquals(listOf(1L, 2, 4, 8, 16, 30, 30, 30), waits)
        p.worked(); assertTrue(p.due(null, now))
    }

    @Test fun agesInWords() { val h = 3_600_000L; assertEquals(listOf(null, "Updated 1 h ago", "Updated 47 h ago", "Updated 2 days ago"), listOf(59 * 60_000L, h, 47 * h, 49 * h).map { ageText(0, it) }) }

    @Test fun aPlaceWithoutWeatherIsABareScene() {
        val now = millis("Asia/Kolkata", 2026, 12, 24, 13); assertFalse(sceneOf(mumbai, null, now).known); val s = sceneOf(mumbai, Forecast(real("mumbai"), 0), now); assertTrue(s.known && s.train)
        assertFalse(sceneOf(mumbai, Forecast(real("mumbai"), 0), now + 20L * 86_400_000).known) // ran out
    }

    private fun seconds(y: Int, mo: Int, d: Int, h: Int, mi: Int) = ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZoneId.of("UTC")).toEpochSecond()
    /** Eclipses fix the new and full moons beyond doubt. */
    @Test fun theMoonKeepsItsAppointments() {
        for (t in listOf(seconds(2024, 4, 8, 18, 21), seconds(2026, 8, 12, 17, 37))) Moon(t).let { assertEquals("New moon", it.name); assertEquals(0, it.percent) }
        for (t in listOf(seconds(2025, 9, 7, 18, 9), seconds(2026, 3, 3, 11, 38))) Moon(t).let { assertEquals("Full moon", it.name); assertEquals(100, it.percent); assertEquals(180.0, it.angle, 2.0) }
        val new = seconds(2026, 8, 12, 17, 37); val names = (0..29).map { Moon(new + it * 86400L).name }.distinct()
        assertEquals(listOf("New moon", "Waxing crescent", "First quarter", "Waxing gibbous", "Full moon", "Waning gibbous", "Last quarter", "Waning crescent"), names.take(8))
    }
    @Test fun theWeekStartsTodayAndRunsOut() {
        val now = millis("Asia/Kolkata", 2026, 12, 24, 12); val f = Forecast(real("mumbai"), now); val week = com.biplov.skymere.ui.Ahead.of(f, now)
        assertEquals(listOf("Today", "Fri", "Sat", "Sun", "Mon", "Tue", "Wed"), week.map { it.name }); assertEquals("Friday", week[1].full); assertTrue(week.all { it.day.lowest <= it.day.high && it.chance in 0..100 })
        assertEquals(listOf("Today", "Wed"), com.biplov.skymere.ui.Ahead.of(f, now + 5 * 86_400_000L).map { it.name }); assertEquals(0, com.biplov.skymere.ui.Ahead.of(f, now + 9 * 86_400_000L).size)
        assertSame(week[2].day, sceneOf(mumbai, f, now, week[2].at).day); assertFalse(sceneOf(mumbai, f, now, 9).known)
    }
    private fun air(from: Long, vararg v: Int?) = Air("""{"hourly":{"time":[${v.indices.joinToString { (from + it * 3600L).toString() }}],"us_aqi":[${v.joinToString()}]}}""", 0)
    @Test fun detailsSayWhatTheServiceSaid() {
        val now = millis("Asia/Kolkata", 2026, 12, 24, 12); val f = Forecast(real("mumbai"), now); val raw = org.json.JSONObject(real("mumbai")).getJSONObject("hourly"); val r = f.reading(2, 13); val i = 2 * 24 + 13
        assertEquals(raw.getJSONArray("time").getLong(i), r.time); assertEquals(raw.getJSONArray("relative_humidity_2m").getDouble(i), r.damp!!, 0.0); assertEquals(raw.getJSONArray("time").getLong(48), f.reading(1, 24).time)
        val t = com.biplov.skymere.ui.tiles(r, air(r.time, 156), 13, f.day(2)!!, Units(), false).associateBy { it.name }
        assertEquals(setOf("Rain", "Wind", "Feels like", "Humidity", "UV", "Sunrise", "Air quality", "Visibility", "Moon"), t.keys); assertEquals("${r.damp!!.toInt()}%", t["Humidity"]!!.figure); assertEquals("156", t["Air quality"]!!.figure); assertEquals("Unhealthy.", t["Air quality"]!!.says)
        assertTrue(t["Sunrise"]!!.figure!!.endsWith(" am")); assertTrue(t["Sunrise"]!!.says, t["Sunrise"]!!.says.matches(Regex("Sets at \\d+:\\d\\d pm\\.")))
        for (h in 0..24) for (d in 0..6) for (x in com.biplov.skymere.ui.tiles(f.reading(d, h), null, h, f.day(d)!!, Units(clock24 = true), true)) assertTrue(x.art.inks.any { it > 0 } && x.says.isNotEmpty())
    }
    /** Never a zero where nothing is known. */
    @Test fun missingReadingsSaySo() {
        val now = millis("Europe/Paris", 2026, 6, 10, 12); val f = Forecast(answer("Europe/Paris", 2026, 6, 10), now); val t = com.biplov.skymere.ui.tiles(f.reading(0, 12), null, 12, f.day(0)!!, Units(), false).associateBy { it.name }
        for (n in listOf("Rain", "Wind", "Feels like", "Humidity", "UV", "Air quality", "Visibility")) { assertNull(n, t[n]!!.figure); assertEquals(n, "No reading for this hour.", t[n]!!.says) }
        assertNotNull(t["Moon"]!!.figure); assertNull(f.chance(0)); assertNull(air(0, 5, null).at(3600)); assertNull(air(0, 5).at(90_000))
    }
    @Test fun unitsAreRoundedOnceAndNamed() {
        val metric = Units(); val us = Units(true, false, Wind.MPH, true, true)
        assertEquals(listOf(-40, 32, 72, 100), listOf(-40.0, 0.0, 22.4, 37.6).map(us::temp)); assertEquals(listOf(-1, 0, 22), listOf(-.6, -.5, 22.4).map(metric::temp))
        assertEquals(listOf(null, "0.4 mm", "2 mm", "13 mm"), listOf(.04, .4, 2.0, 12.6).map(metric::rain)); assertEquals(listOf(null, "0.01 in", "0.50 in"), listOf(.1, .2, 12.7).map(us::rain))
        assertEquals(listOf("50 m", "900 m", "1 km", "9.5 km", "24 km"), listOf(40.0, 910.0, 960.0, 9500.0, 24140.0).map(metric::sight)); assertEquals(listOf("0.1 mi", "1 mi", "15 mi"), listOf(40.0, 1609.0, 24140.0).map(us::sight))
        assertEquals(listOf(36, 22, 10, 19), Wind.entries.map { it.of(36.0) })
    }
    @Test fun fahrenheitChangesTheDayAndNothingElse() {
        val now = millis("Asia/Kolkata", 2026, 12, 24, 12); val f = Forecast(real("mumbai"), now); val c = f.day(1)!!; val d = f.day(1, true)!!; val raw = org.json.JSONObject(real("mumbai")).getJSONObject("hourly").getJSONArray("temperature_2m")
        for (h in 0..23) { assertEquals(Math.floor(raw.getDouble(24 + h) * 1.8 + 32.5).toInt(), d.hours[h].temp); assertEquals(c.hours[h].sky, d.hours[h].sky) }
        assertEquals(c.sunrise, d.sunrise, 0.0); assertSame(c, f.day(1)); assertSame(d, f.day(1, true))
    }
    @Test fun settingsFollowThePhoneUntilChosen() {
        val phone = Units(true, true, Wind.MPH, true, true); assertEquals(phone, Settings().units(phone)); val s = Settings(fahrenheit = false, wind = Wind.KNOTS, updates = false, ticks = false)
        assertEquals(Units(false, true, Wind.KNOTS, true, true), s.units(phone)); assertEquals(s, Settings.of(s.toJson())); assertEquals(Settings(), Settings.of(Settings().toJson()))
        for (t in listOf("", "[]", "{\"wind\":\"WARP\",\"fahrenheit\":\"yes\"}", "{\"pl")) assertEquals(t, Settings(), Settings.of(t))
        val dir = Files.createTempDirectory("lake").toFile(); val store = Store(dir); assertEquals(Settings(), store.settings()); store.save(s); assertEquals(s, Store(dir).settings()); dir.deleteRecursively()
    }
    @Test fun polarSunHasItsOwnWords() {
        fun sun(n: String) = Forecast(real(n), 0).let { f -> com.biplov.skymere.ui.tiles(f.reading(0, 2), null, 2, f.day(0)!!, Units(), true).first { it.name.startsWith("Sun") }.figure }
        assertEquals("Down all day", sun("tromso")); assertEquals("Up all day", sun("mcmurdo"))
    }
}
