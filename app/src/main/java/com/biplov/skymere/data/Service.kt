package com.biplov.skymere.data

import com.biplov.skymere.art.Facts
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Why there is no new weather. */
enum class Trouble(val says: String) { UNREACHABLE("Can't reach the weather service"), BUSY("The weather service is busy"), FAULT("The weather service has a problem") }
class ServiceException(val trouble: Trouble, cause: Throwable? = null) : IOException(trouble.says, cause)

/** A place known only by its position, with a number of its own below zero. Rounded to about a kilometre. */
fun unnamed(name: String, region: String, country: String, lat: Double, lon: Double): Place {
    val a = Math.round(lat * 100); val b = Math.round(lon * 100); return Place(-2 - (a + 9000) * 100_000 - (b + 18000), name, region, country, a / 100.0, b / 100.0)
}

/** Open-Meteo: free for non-commercial use, no key. Calls block, so never use them on the interface thread. */
class Service(private val get: (String) -> String = ::download) {
    /** The forecast as text, kept whole so later screens can use more of it. */
    fun forecast(p: Place): String = get("https://api.open-meteo.com/v1/forecast?latitude=${number(p.lat)}&longitude=${number(p.lon)}&hourly=$HOURLY&daily=$DAILY&minutely_15=$QUARTERS&timezone=auto&forecast_days=7&forecast_minutely_15=24&timeformat=unixtime")
    /** Air quality comes from a service of its own and may fail on its own. */
    fun air(p: Place): String = get("https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${number(p.lat)}&longitude=${number(p.lon)}&hourly=us_aqi&timezone=auto&forecast_days=7&timeformat=unixtime")
    fun search(typed: String): List<Place> {
        val text = get("https://geocoding-api.open-meteo.com/v1/search?name=${URLEncoder.encode(typed.trim(), "UTF-8")}&count=12&language=en&format=json")
        val found = try { Place.fromSearch(text) } catch (e: org.json.JSONException) { throw ServiceException(Trouble.FAULT, e) }
        val famous = Place.famous(typed); val ids = famous.map { it.id }.toSet()
        return famous + found.filter { it.id !in ids }
    }
    /** The lie of the land within 30 km, and last year's rain and temperatures. */
    fun facts(p: Place, year: Int): Facts {
        val points = listOf(p.lat to p.lon) + listOf(10, 30).flatMap { km -> (0 until 8).map { k -> val a = k * PI / 4; (p.lat + km / 111.0 * cos(a)).coerceIn(-89.9, 89.9) to around(p.lon + km / 111.0 / cos(p.lat * PI / 180).coerceAtLeast(.05) * sin(a)) } }
        val land = get("https://api.open-meteo.com/v1/elevation?latitude=${points.joinToString(",") { number(it.first) }}&longitude=${points.joinToString(",") { number(it.second) }}")
        val past = get("https://archive-api.open-meteo.com/v1/archive?latitude=${number(p.lat)}&longitude=${number(p.lon)}&start_date=$year-01-01&end_date=$year-12-31&daily=temperature_2m_mean,precipitation_sum&timezone=UTC")
        try {
            val high = JSONObject(land).getJSONArray("elevation").let { a -> List(a.length()) { a.getDouble(it) } }; val daily = JSONObject(past).getJSONObject("daily")
            fun list(k: String) = daily.getJSONArray(k).let { a -> List(a.length()) { if (a.isNull(it)) null else a.getDouble(it) } }
            val months = list("temperature_2m_mean").chunked(31).map { it.filterNotNull() }.filter { it.size > 9 }.map { it.average() }
            return Facts(high[0].roundToInt(), high.max().roundToInt(), high.drop(1).count { it <= 1 }, list("precipitation_sum").sumOf { it ?: 0.0 }.roundToInt(), months.min().roundToInt(), months.max().roundToInt())
        } catch (e: JSONException) { throw ServiceException(Trouble.FAULT, e) } catch (e: NoSuchElementException) { throw ServiceException(Trouble.FAULT, e) } catch (e: IndexOutOfBoundsException) { throw ServiceException(Trouble.FAULT, e) }
    }
    private fun around(lon: Double) = if (lon > 180) lon - 360 else if (lon < -180) lon + 360 else lon

    /** Roughly where this internet connection is, from GeoJS. Often right to the city, sometimes only to the region. */
    fun here(): Place = try {
        val o = JSONObject(get("https://get.geojs.io/v1/ip/geo.json")); fun s(k: String) = if (o.isNull(k)) "" else o.optString(k).trim()
        unnamed(s("city").ifEmpty { s("region") }.ifEmpty { s("country") }, s("region"), s("country"), s("latitude").toDouble(), s("longitude").toDouble()).also { if (it.name.isEmpty()) throw ServiceException(Trouble.FAULT) }
    } catch (e: JSONException) { throw ServiceException(Trouble.FAULT, e) } catch (e: NumberFormatException) { throw ServiceException(Trouble.FAULT, e) }

    /** The searchable place that [p] is or lies next to, or [p] itself. */
    fun settle(p: Place): Place = search(p.name).filter { it.kmTo(p) < 40 }.let { near -> near.firstOrNull { it.city != null } ?: near.maxByOrNull { it.population } } ?: p

    private fun number(v: Double) = String.format(Locale.ROOT, "%.4f", v)

    private companion object {
        const val HOURLY = "temperature_2m,apparent_temperature,relative_humidity_2m,precipitation_probability,precipitation,weather_code,cloud_cover,visibility,wind_speed_10m,wind_direction_10m,wind_gusts_10m,uv_index,is_day"
        /** For the next six hours, so that the present stays right until the next fetch even in the background. */
        const val QUARTERS = "temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,cloud_cover,visibility,wind_speed_10m,wind_direction_10m,wind_gusts_10m"
        const val DAILY = "weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,precipitation_sum,precipitation_probability_max"
    }
}

private fun download(url: String): String {
    try {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000; c.readTimeout = 15_000
            val code = c.responseCode
            if (code == 429) throw ServiceException(Trouble.BUSY)
            if (code != 200) throw ServiceException(Trouble.FAULT)
            val out = ByteArrayOutputStream(); val part = ByteArray(8192)
            c.inputStream.use { s -> while (true) { val n = s.read(part); if (n < 0) break; out.write(part, 0, n); if (out.size() > 2_000_000) throw ServiceException(Trouble.FAULT) } }
            return out.toString("UTF-8")
        } finally { c.disconnect() }
    } catch (e: ServiceException) { throw e } catch (e: IOException) { throw ServiceException(Trouble.UNREACHABLE, e) }
}
