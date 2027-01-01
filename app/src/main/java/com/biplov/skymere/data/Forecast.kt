package com.biplov.skymere.data

import com.biplov.skymere.scene.Day
import com.biplov.skymere.scene.Hour
import com.biplov.skymere.scene.Light
import com.biplov.skymere.scene.ScenePlace
import com.biplov.skymere.scene.Sky
import com.biplov.skymere.scene.hourOf
import org.json.JSONArray
import org.json.JSONObject
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.roundToInt

/** One place's weather as Open-Meteo sent it, on the place's own clock. [fetchedAt] is in milliseconds. Throws when the text is not a forecast. */
class Forecast(text: String, val fetchedAt: Long) {
    private val root = JSONObject(text)
    val zone: ZoneId = try { ZoneId.of(root.getString("timezone")) } catch (e: DateTimeException) { ZoneOffset.ofTotalSeconds(root.optInt("utc_offset_seconds")) }
    private val hourly = Series(root.getJSONObject("hourly"))
    /** The next hours in quarters, which tell of the present better than a whole hour does. Weather stored by an older version has none. */
    private val fine = root.optJSONObject("minutely_15")?.let { if (it.optJSONArray("time") == null) null else Series(it) }
    private val daily = root.getJSONObject("daily")
    /** The service counts its days in steps of 24 hours, so after clocks go back one starts at 23:00 of the day before. Its middle always lies in the right day. */
    private val dates = daily.getJSONArray("time").let { a -> List(a.length()) { at(a.getLong(it) + 12 * 3600).toLocalDate() } }
    /** Position in the hourly lists by date and clock hour. When clocks go back an hour comes twice, and the first one counts. */
    private val slots = HashMap<Pair<LocalDate, Int>, Int>().apply { for (i in hourly.times.indices) { val z = at(hourly.times[i]); putIfAbsent(z.toLocalDate() to z.hour, i) } }
    /** The same for the quarters, with the last one of each hour at the end. */
    private val quarters = HashMap<Pair<LocalDate, Int>, List<Int>>().apply { fine?.times?.forEachIndexed { k, t -> val z = at(t); merge(z.toLocalDate() to z.hour, listOf(k)) { a, b -> a + b } } }
    private val built = HashMap<Any, Day?>()
    init { require(dates.isNotEmpty() && slots.isNotEmpty()) }

    private fun at(seconds: Long): ZonedDateTime = Instant.ofEpochSecond(seconds).atZone(zone)

    /** Lists of values, one for each of its [times] in seconds. */
    private class Series(private val lists: JSONObject) {
        val times = lists.getJSONArray("time").let { a -> LongArray(a.length()) { a.getLong(it) } }
        /** What it is like at a time. */
        fun at(name: String, i: Int) = lists.value(name, i)
        /** What happens from a time until the next one: rain, its chance, gusts and the strength of the sun. The service tells these for the time that ends there, so they stand one further on. */
        fun from(name: String, i: Int) = at(name, next(i)) ?: at(name, i)
        private fun next(i: Int) = if (i < times.lastIndex && times[i + 1] - times[i] <= 3600) i + 1 else i
        fun hour(i: Int, fahrenheit: Boolean): Hour? {
            val temp = Units.degree(at("temperature_2m", i) ?: return null, fahrenheit); val cloud = at("cloud_cover", i) ?: 0.0
            // The code tells of clouds and fog at its time, but of rain in the time before.
            val falls = from("weather_code", i)?.toInt()?.takeIf { it > 50 }; val code = falls ?: at("weather_code", i)?.toInt()?.takeIf { it <= 50 } ?: if (cloud > 80) 3 else if (cloud > 35) 2 else 0
            val windy = (at("wind_speed_10m", i) ?: 0.0) >= 40 || (from("wind_gusts_10m", i) ?: 0.0) >= 60
            return if (windy && code in 0..3) Hour(temp, Sky.WIND) else hourOf(temp, code)
        }
    }

    fun local(now: Long): ZonedDateTime = Instant.ofEpochMilli(now).atZone(zone)
    /** Which day of the forecast it is there now, or null when the forecast has run out. */
    fun today(now: Long): Int? = dates.indexOf(local(now).toLocalDate()).takeIf { it >= 0 && day(it, false, emptyMap()) != null }

    /** The days that can be shown from today on, as positions in this forecast. */
    fun ahead(now: Long): List<Int> = today(now)?.let { t -> (t until dates.size).takeWhile { day(it, false, emptyMap()) != null } } ?: emptyList()
    fun date(i: Int): LocalDate = dates[i]
    /** The highest chance of rain or snow that day, in percent. */
    fun chance(i: Int): Int? = daily.value("precipitation_probability_max", i)?.roundToInt()

    /** The quarter that tells best what hour [h] is like: the present one, or the last of an hour that has passed since the fetch. Null for what is still to come. */
    private fun quarter(date: LocalDate, h: Int, now: Long): Int? = quarters[date to h]?.lastOrNull { fine!!.times[it] * 1000 <= now }

    /** Everything known about one hour, and about the present one what it is like right [now]. Hour 24 is the midnight that ends the day. Whatever the service left out is null. */
    fun reading(i: Int, h: Int, now: Long): Reading {
        val date = dates[i]; val slot = if (h < 24) slots[date to h] ?: slots[date to h - 1] else slots[date.plusDays(1) to 0] ?: slots[date to 23]; val quarter = quarter(date, h, now)
        fun v(name: String) = quarter?.let { fine!!.at(name, it) } ?: slot?.let { hourly.at(name, it) }
        fun during(name: String) = quarter?.let { fine!!.from(name, it) } ?: slot?.let { hourly.from(name, it) }
        val time = slot?.let { hourly.times[it] } ?: date.atTime(h.coerceAtMost(23), 0).atZone(zone).toEpochSecond()
        val rise = daily.value("sunrise", i); val set = daily.value("sunset", i)
        return Reading(time, v("temperature_2m"), v("apparent_temperature"), v("relative_humidity_2m"), during("precipitation_probability"), daily.value("precipitation_sum", i),
            v("visibility"), v("wind_speed_10m"), v("wind_direction_10m"), during("wind_gusts_10m"), during("uv_index"), rise?.let { clock(it, date) }, set?.let { clock(it, date) })
    }

    /** What the quarters know better about the hours of a day up to [now]. */
    private fun sofar(date: LocalDate, now: Long, fahrenheit: Boolean): Map<Int, Hour> =
        if (fine == null || local(now).toLocalDate() != date) emptyMap() else (0..23).mapNotNull { h -> quarter(date, h, now)?.let { fine.hour(it, fahrenheit) }?.let { h to it } }.toMap()

    /**
     * A day for the scene: 24 clock hours and the midnight that ends it, with the present hour as it is right [now]. It is the same object as long as nothing in it has changed.
     * A missing hour, as when clocks go forward, repeats its neighbour. Null without any temperature.
     */
    @Synchronized fun day(i: Int, now: Long, fahrenheit: Boolean = false): Day? = dates.getOrNull(i)?.let { date -> sofar(date, now, fahrenheit).let { day(i, fahrenheit, it) } }
    private fun day(i: Int, fahrenheit: Boolean, better: Map<Int, Hour>): Day? = built.getOrPut(Triple(i, fahrenheit, better)) {
        val date = dates[i]
        val known = arrayOfNulls<Hour>(24)
        for (h in 0..23) known[h] = better[h] ?: slots[date to h]?.let { hourly.hour(it, fahrenheit) }
        if (known.all { it == null }) return@getOrPut null
        for (h in 1..23) if (known[h] == null) known[h] = known[h - 1]
        for (h in 22 downTo 0) if (known[h] == null) known[h] = known[h + 1]
        val noon = slots[date to 12]?.let { hourly.at("is_day", it) } ?: 1.0
        val rise = daily.value("sunrise", i); val set = daily.value("sunset", i); val hours = known.map { it!! }.let { it + ((dates.getOrNull(i + 1) ?: date.plusDays(1)).let { next -> slots[next to 0] }?.let { s -> hourly.hour(s, fahrenheit) } ?: it.last()) }; val step = if (fahrenheit) 1.8 else 1.0
        // Where the sun stays up or down all day, both times arrive as midnight.
        val sunny = if (rise == null || set == null) 0.0 else (set - rise) / 3600
        when {
            sunny >= 23.8 || sunny <= 0 && noon > 0 -> Day(hours, light = Light.SUN_STAYS_UP, step = step)
            sunny <= 0 -> Day(hours, light = Light.SUN_STAYS_DOWN, step = step)
            else -> Day(hours, clock(rise!!, date), clock(set!!, date), step = step)
        }
    }

    /** Hours since midnight on the wall clock of [date], more than 24 on the next day. */
    private fun clock(seconds: Double, date: LocalDate): Double { val z = at(seconds.toLong()); return (z.toLocalDate().toEpochDay() - date.toEpochDay()) * 24 + z.hour + z.minute / 60.0 }
}
private fun JSONObject.value(name: String, i: Int): Double? = optJSONArray(name)?.let { a: JSONArray -> if (i >= a.length() || a.isNull(i)) null else a.optDouble(i) }?.takeIf { it.isFinite() }

/** [time] is in seconds. Temperatures in Celsius, rain in mm, wind in km/h, sight in metres, sunrise and sunset in hours of the place's clock. */
class Reading(val time: Long, val temp: Double?, val feels: Double?, val damp: Double?, val chance: Double?, val dayRain: Double?, val sight: Double?,
              val wind: Double?, val from: Double?, val gust: Double?, val uv: Double?, val rise: Double?, val set: Double?)

/** What the scene shows for a place, [day] being a position in the forecast and today when left out. Without a usable forecast it is the bare landscape. */
fun sceneOf(place: Place, forecast: Forecast?, now: Long, day: Int? = forecast?.today(now), fahrenheit: Boolean = false): ScenePlace {
    @Suppress("NAME_SHADOWING") val day = day?.let { forecast?.day(it, now, fahrenheit) }
    return if (day == null) ScenePlace(place.name, place.seed, BARE, known = false, look = place.look) else ScenePlace(place.name, place.seed, day, train = place.seed == com.biplov.skymere.art.City.MUMBAI.seed, look = place.look)
}
private val BARE = Day(List(24) { Hour(0) }, 6.5, 18.5)

/** "Updated 3 h ago", or null while the weather is fresh. */
fun ageText(fetchedAt: Long, now: Long): String? {
    val minutes = (now - fetchedAt) / 60_000
    return when { minutes < 60 -> null; minutes < 48 * 60 -> "Updated ${minutes / 60} h ago"; else -> "Updated ${minutes / 1440} days ago" }
}
