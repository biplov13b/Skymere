package com.biplov.skymere.data

import com.biplov.skymere.art.City
import com.biplov.skymere.art.Facts
import com.biplov.skymere.art.Look
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** A real place. [id] is the place search's own number, [region] and [country] are for telling namesakes apart. */
data class Place(val id: Long, val name: String, val region: String, val country: String, val lat: Double, val lon: Double, val population: Int = 0, val facts: Facts? = null) {
    /** "Ladakh, India", without repeating the name. */
    val where get() = listOf(region, country).filter { it.isNotBlank() && it != name }.distinct().joinToString(", ")

    /** The city with a landmark this place belongs to, if it is near one. */
    val city: City? get() = FAMOUS.filter { it.place.kmTo(this) <= it.reachKm }.minByOrNull { it.place.kmTo(this) }?.city
    /** Chooses the picture. The same place always gives the same number, clear of those of the cities. */
    val seed: Int get() = city?.seed ?: (1000 + Math.floorMod((lat * 100).toInt() * 73856093 xor (lon * 100).toInt() * 19349663, 1_000_000))

    /** How the land here is drawn, from what is known about it. Null for cities with a landmark and for places that suit the lake. */
    val look: Look? get() = if (city != null || id == NOWHERE.id) null else Look.of(seed, country, region, population, facts ?: Facts.guess(lat))

    fun kmTo(b: Place): Double {
        val r = PI / 180; val a = sin((b.lat - lat) * r / 2).pow(2) + cos(lat * r) * cos(b.lat * r) * sin((b.lon - lon) * r / 2).pow(2)
        return 12742 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("region", region).put("country", country).put("lat", lat).put("lon", lon).put("population", population)
        .also { o -> facts?.let { o.put("facts", JSONArray(listOf(it.height, it.peak, it.sea, it.rain, it.cold, it.warm))) } }

    companion object {
        fun fromJson(o: JSONObject) = Place(o.getLong("id"), o.getString("name"), o.optString("region"), o.optString("country"), o.getDouble("lat"), o.getDouble("lon"), o.optInt("population"),
            o.optJSONArray("facts")?.takeIf { it.length() == 6 }?.let { Facts(it.getInt(0), it.getInt(1), it.getInt(2), it.getInt(3), it.getInt(4), it.getInt(5)) })

        /** Stands in while the first city is being looked for. */
        val NOWHERE = Place(-1, "Your city", "", "", 0.0, 0.0)

        /** Reads the answer of Open-Meteo's place search. No match arrives as an answer without a list. */
        fun fromSearch(text: String): List<Place> {
            val list = JSONObject(text).optJSONArray("results") ?: JSONArray()
            return (0 until list.length()).map { list.getJSONObject(it) }.map { Place(it.getLong("id"), it.getString("name"), it.optString("admin1"), it.optString("country"), it.getDouble("latitude"), it.getDouble("longitude"), it.optInt("population")) }.distinctBy { it.id }
        }

        /** Well-known cities the typed text begins to spell, under any of their names. The place search misses some: "Bangalore" only finds a suburb in Pakistan. */
        fun famous(typed: String): List<Place> { val t = plain(typed); return if (t.length < 2) emptyList() else FAMOUS.filter { f -> (f.others.toList() + f.place.name).any { plain(it).startsWith(t) } }.map { it.place } }

        private fun plain(s: String) = Normalizer.normalize(s.trim().lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
    }
}

/** A city with a landmark, how far around its centre its picture is used, and its other names. */
class Famous(val city: City, val reachKm: Double, val place: Place, vararg val others: String)

val FAMOUS = listOf(
    Famous(City.MUMBAI, 25.0, Place(1275339, "Mumbai", "Maharashtra", "India", 19.07283, 72.88261, 12691836), "Bombay"),
    Famous(City.DELHI, 25.0, Place(1273294, "Delhi", "National Capital Territory of Delhi", "India", 28.65195, 77.23149, 11034555), "New Delhi"),
    Famous(City.BANGALORE, 25.0, Place(1277333, "Bangalore", "Karnataka", "India", 12.97194, 77.59369, 8495492), "Bengaluru"),
    Famous(City.KANDY, 10.0, Place(1241622, "Kandy", "Central Province", "Sri Lanka", 7.2906, 80.6336, 111701)),
    Famous(City.TOKYO, 25.0, Place(1850147, "Tokyo", "Tokyo", "Japan", 35.6895, 139.69171, 9733276)),
    Famous(City.KAWAGUCHIKO, 10.0, Place(7281819, "Kawaguchiko", "Yamanashi", "Japan", 35.48933, 138.68832, 26540), "Fujikawaguchiko", "Mount Fuji", "Fuji"),
    Famous(City.LONDON, 25.0, Place(2643743, "London", "England", "United Kingdom", 51.50853, -0.12574, 8961989)),
    Famous(City.PARIS, 25.0, Place(2988507, "Paris", "Île-de-France", "France", 48.85341, 2.3488, 2138551)),
    Famous(City.NEW_YORK, 25.0, Place(5128581, "New York", "New York", "United States", 40.71427, -74.00597, 8804190), "NYC", "Manhattan"),
)
