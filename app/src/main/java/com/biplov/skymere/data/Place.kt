package com.biplov.skymere.data

import com.biplov.skymere.art.City
import com.biplov.skymere.art.Facts
import com.biplov.skymere.art.Look
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale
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
            return (0 until list.length()).map { list.getJSONObject(it) }.map { Place(it.getLong("id"), it.getString("name"), it.optString("admin1"), land(it.optString("country"), it.optString("country_code")), it.getDouble("latitude"), it.getDouble("longitude"), it.optInt("population")) }.distinctBy { it.id }
        }

        /** Places such as Greenland arrive without a country, only with its code. */
        private fun land(country: String, code: String) = Look.usual(country.ifBlank { if (!code.matches(Regex("[A-Z]{2}"))) "" else Locale.Builder().setRegion(code).build().getDisplayCountry(Locale.ENGLISH).takeIf { it != code }.orEmpty() })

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
    Famous(City.DUBAI, 25.0, Place(292223, "Dubai", "Dubai", "United Arab Emirates", 25.07725, 55.30927, 3790000)),
    Famous(City.SINGAPORE, 20.0, Place(1880252, "Singapore", "", "Singapore", 1.28967, 103.85007, 5638700)),
    Famous(City.SYDNEY, 25.0, Place(2147714, "Sydney", "New South Wales", "Australia", -33.86785, 151.20732, 5638830)),
    Famous(City.SAN_FRANCISCO, 11.0, Place(5391959, "San Francisco", "California", "United States", 37.77493, -122.41942, 827526), "SF"),
    Famous(City.ROME, 20.0, Place(3169070, "Rome", "Lazio", "Italy", 41.89193, 12.51133, 2318895), "Roma"),
    Famous(City.ISTANBUL, 25.0, Place(745044, "Istanbul", "Istanbul", "Türkiye", 41.01384, 28.94966, 15701602)),
    Famous(City.CAIRO, 25.0, Place(360630, "Cairo", "Cairo Governorate", "Egypt", 30.06263, 31.24967, 9606916), "Giza"),
    Famous(City.RIO, 25.0, Place(3451190, "Rio de Janeiro", "Rio de Janeiro", "Brazil", -22.90642, -43.18223, 6747815)),
    Famous(City.HONG_KONG, 25.0, Place(1819729, "Hong Kong", "", "Hong Kong", 22.27832, 114.17469, 7396076), "HK", "Kowloon"),
    Famous(City.BARCELONA, 15.0, Place(3128760, "Barcelona", "Catalonia", "Spain", 41.38879, 2.15899, 1686208)),
    Famous(City.KOLKATA, 25.0, Place(1275004, "Kolkata", "West Bengal", "India", 22.56263, 88.36304, 4631392), "Calcutta"),
    Famous(City.CHENNAI, 25.0, Place(1264527, "Chennai", "Tamil Nadu", "India", 13.08784, 80.27847, 4681087), "Madras"),
    Famous(City.HYDERABAD, 25.0, Place(1269843, "Hyderabad", "Telangana", "India", 17.38405, 78.45636, 6993262)),
    Famous(City.JAIPUR, 20.0, Place(1269515, "Jaipur", "Rajasthan", "India", 26.91962, 75.78781, 3046163)),
    Famous(City.AGRA, 15.0, Place(1279259, "Agra", "Uttar Pradesh", "India", 27.18333, 78.01667, 1430055), "Taj Mahal"),
    Famous(City.VARANASI, 15.0, Place(1253405, "Varanasi", "Uttar Pradesh", "India", 25.31668, 83.01041, 1164404), "Banaras", "Benares", "Kashi"),
    Famous(City.AMRITSAR, 12.0, Place(1278710, "Amritsar", "Punjab", "India", 31.62234, 74.87534, 1159227)),
    Famous(City.LUCKNOW, 20.0, Place(1264733, "Lucknow", "Uttar Pradesh", "India", 26.83928, 80.92313, 2472011)),
    Famous(City.KOCHI, 20.0, Place(1273874, "Kochi", "Kerala", "India", 9.93988, 76.26022, 633553), "Cochin"),
    Famous(City.UDAIPUR, 12.0, Place(1253986, "Udaipur", "Rajasthan", "India", 24.58584, 73.71346, 451100)),
    Famous(City.PUNE, 20.0, Place(1259229, "Pune", "Maharashtra", "India", 18.51957, 73.85535, 3124458), "Poona"),
    Famous(City.AHMEDABAD, 20.0, Place(1279233, "Ahmedabad", "Gujarat", "India", 23.02579, 72.58727, 6357693)),
)
