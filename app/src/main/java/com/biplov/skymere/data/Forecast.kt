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
    private val hourly = root.getJSONObject("hourly")
    private val daily = root.getJSONObject("daily")
    /** The service counts its days in steps of 24 hours, so after clocks go back one starts at 23:00 of the day before. Its middle always lies in the right day. */
    private val dates = daily.getJSONArray("time").let { a -> List(a.length()) { at(a.getLong(it) + 12 * 3600).toLocalDate() } }
    /** Position in the hourly lists by date and clock hour. When clocks go back an hour comes twice, and the first one counts. */
    private val slots = HashMap<Pair<LocalDate, Int>, Int>().apply { val t = hourly.getJSONArray("time"); for (i in 0 until t.length()) { val z = at(t.getLong(i)); putIfAbsent(z.toLocalDate() to z.hour, i) } }
    private val built = HashMap<Int, Day?>()
    init { require(dates.isNotEmpty() && slots.isNotEmpty()) }

    private fun at(seconds: Long): ZonedDateTime = Instant.ofEpochSecond(seconds).atZone(zone)
    private fun JSONObject.value(name: String, i: Int): Double? = optJSONArray(name)?.let { a: JSONArray -> if (i >= a.length() || a.isNull(i)) null else a.optDouble(i) }?.takeIf { it.isFinite() }

    fun local(now: Long): ZonedDateTime = Instant.ofEpochMilli(now).atZone(zone)
    /** Which day of the forecast it is there now, or null when the forecast has run out. */
    fun today(now: Long): Int? = dates.indexOf(local(now).toLocalDate()).takeIf { it >= 0 && day(it) != null }

    /** The days that can be shown from today on, as positions in this forecast. */
    fun ahead(now: Long): List<Int> = today(now)?.let { t -> (t until dates.size).takeWhile { day(it) != null } } ?: emptyList()
    fun date(i: Int): LocalDate = dates[i]
    /** The highest chance of rain or snow that day, in percent. */
    fun chance(i: Int): Int? = daily.value("precipitation_probability_max", i)?.roundToInt()

    /** Everything known about one hour. Hour 24 is the midnight that ends the day. Whatever the service left out is null. */
    fun reading(i: Int, h: Int): Reading {
        val date = dates[i]; val slot = if (h < 24) slots[date to h] ?: slots[date to h - 1] else slots[date.plusDays(1) to 0] ?: slots[date to 23]
        fun v(name: String) = slot?.let { hourly.value(name, it) }
        val time = slot?.let { hourly.getJSONArray("time").getLong(it) } ?: date.atTime(h.coerceAtMost(23), 0).atZone(zone).toEpochSecond()
        val rise = daily.value("sunrise", i); val set = daily.value("sunset", i)
        return Reading(time, v("temperature_2m"), v("apparent_temperature"), v("relative_humidity_2m"), v("precipitation_probability"), v("precipitation"), daily.value("precipitation_sum", i),
            v("visibility"), v("wind_speed_10m"), v("wind_direction_10m"), v("wind_gusts_10m"), v("uv_index"), rise?.let { clock(it, date) }, set?.let { clock(it, date) })
    }

    /** A day for the scene: 24 clock hours and the midnight that ends it. A missing hour, as when clocks go forward, repeats its neighbour. Null without any temperature. */
    @Synchronized fun day(i: Int, fahrenheit: Boolean = false): Day? = built.getOrPut(if (fahrenheit) -1 - i else i) {
        val date = dates.getOrNull(i) ?: return@getOrPut null
        val known = arrayOfNulls<Hour>(24)
        for (h in 0..23) known[h] = slots[date to h]?.let { hour(it, fahrenheit) }
        if (known.all { it == null }) return@getOrPut null
        for (h in 1..23) if (known[h] == null) known[h] = known[h - 1]
        for (h in 22 downTo 0) if (known[h] == null) known[h] = known[h + 1]
        val noon = slots[date to 12]?.let { hourly.value("is_day", it) } ?: 1.0
        val rise = daily.value("sunrise", i); val set = daily.value("sunset", i); val hours = known.map { it!! }.let { it + ((dates.getOrNull(i + 1) ?: date.plusDays(1)).let { next -> slots[next to 0] }?.let { s -> hour(s, fahrenheit) } ?: it.last()) }; val step = if (fahrenheit) 1.8 else 1.0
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

    private fun hour(i: Int, fahrenheit: Boolean): Hour? {
        val temp = Units.degree(hourly.value("temperature_2m", i) ?: return null, fahrenheit)
        val cloud = hourly.value("cloud_cover", i) ?: 0.0
        val code = hourly.value("weather_code", i)?.toInt() ?: if (cloud > 80) 3 else if (cloud > 35) 2 else 0
        val windy = (hourly.value("wind_speed_10m", i) ?: 0.0) >= 40 || (hourly.value("wind_gusts_10m", i) ?: 0.0) >= 60
        return if (windy && code in 0..3) Hour(temp, Sky.WIND) else hourOf(temp, code)
    }
}

/** [time] is in seconds. Temperatures in Celsius, rain in mm, wind in km/h, sight in metres, sunrise and sunset in hours of the place's clock. */
class Reading(val time: Long, val temp: Double?, val feels: Double?, val damp: Double?, val chance: Double?, val rain: Double?, val dayRain: Double?, val sight: Double?,
              val wind: Double?, val from: Double?, val gust: Double?, val uv: Double?, val rise: Double?, val set: Double?)

/** What the scene shows for a place, [day] being a position in the forecast and today when left out. Without a usable forecast it is the bare landscape. */
fun sceneOf(place: Place, forecast: Forecast?, now: Long, day: Int? = forecast?.today(now), fahrenheit: Boolean = false): ScenePlace {
    @Suppress("NAME_SHADOWING") val day = day?.let { forecast?.day(it, fahrenheit) }
    return if (day == null) ScenePlace(place.name, place.seed, BARE, known = false, look = place.look) else ScenePlace(place.name, place.seed, day, train = place.seed == com.biplov.skymere.art.City.MUMBAI.seed, look = place.look)
}
private val BARE = Day(List(24) { Hour(0) }, 6.5, 18.5)

/** "Updated 3 h ago", or null while the weather is fresh. */
fun ageText(fetchedAt: Long, now: Long): String? {
    val minutes = (now - fetchedAt) / 60_000
    return when { minutes < 60 -> null; minutes < 48 * 60 -> "Updated ${minutes / 60} h ago"; else -> "Updated ${minutes / 1440} days ago" }
}
