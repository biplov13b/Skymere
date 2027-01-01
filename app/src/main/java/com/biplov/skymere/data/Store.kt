package com.biplov.skymere.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Saved places and the last good forecast of each, as small files. A damaged file counts as missing. */
class Store(private val dir: File) {
    class Saved(val places: List<Place>, val current: Long?)
    private val list = File(dir, "places.json"); private val choices = File(dir, "settings.json"); private val chosen = File(dir, "widgets.json"); private val wall = File(dir, "wallpaper.json"); private val notes = File(dir, "told.json")
    private fun file(id: Long) = File(dir, "forecast-$id.json")
    private fun airFile(id: Long) = File(dir, "air-$id.json")

    fun places(): Saved = try {
        val o = JSONObject(list.readText()); val a = o.getJSONArray("places")
        Saved(List(a.length()) { Place.fromJson(a.getJSONObject(it)) }, if (o.isNull("current")) null else o.getLong("current"))
    } catch (e: IOException) { Saved(emptyList(), null) } catch (e: JSONException) { Saved(emptyList(), null) }

    fun save(places: List<Place>, current: Long?) = write(list, JSONObject().put("places", JSONArray(places.map { it.toJson() })).put("current", current ?: JSONObject.NULL).toString())

    /** [p] as it is kept already, in the list, in a widget or in the wallpaper: with its scene and what is known about it. */
    fun known(p: Place): Place = places().places.firstOrNull { it.id == p.id } ?: widgets().values.firstOrNull { it.id == p.id } ?: wallpaper()?.place?.takeIf { it.id == p.id } ?: p
    /** Another scene was chosen for [p]. Widgets and the wallpaper show the same one. */
    fun follow(p: Place) {
        fun Place.alike() = if (id == p.id) copy(scene = p.scene, early = p.early) else this
        if (widgets().values.any { it != it.alike() }) widgets { all -> all.mapValues { it.value.alike() } }
        wallpaper { it.copy(place = it.place?.alike()) }
    }

    /** The city that is open in the app, for whatever follows it. */
    fun here(): Place? = places().let { all -> all.places.firstOrNull { it.id == all.current } ?: all.places.firstOrNull() }

    fun told(): Told = try { JSONObject(notes.readText()).let { Told(it.optLong("city"), it.optLong("at"), it.optLong("until"), it.optLong("away")) } } catch (e: IOException) { Told() } catch (e: JSONException) { Told() }
    fun save(t: Told) = write(notes, JSONObject().put("city", t.city).put("at", t.at).put("until", t.until).put("away", t.away).toString())

    fun settings(): Settings = try { Settings.of(choices.readText()) } catch (e: IOException) { Settings() }
    fun save(s: Settings) = write(choices, s.toJson())

    fun forecast(id: Long): Forecast? = read(file(id), ::Forecast)
    /** The forecast if it was fetched after [than], as by a widget. */
    fun forecast(id: Long, than: Long): Forecast? = read(file(id)) { text, at -> if (at > than) Forecast(text, at) else null }
    fun air(id: Long): Air? = read(airFile(id), ::Air)
    private fun <A> read(from: File, make: (String, Long) -> A): A? = try {
        val text = from.readText(); val cut = text.indexOf('\n'); make(text.substring(cut + 1), text.substring(0, cut).toLong())
    } catch (e: IOException) { null } catch (e: RuntimeException) { null } catch (e: JSONException) { null }

    /** The time of the fetch, then the service's own words. */
    fun save(id: Long, text: String, fetchedAt: Long) = write(file(id), "$fetchedAt\n$text")
    fun saveAir(id: Long, text: String, fetchedAt: Long) = write(airFile(id), "$fetchedAt\n$text")
    /** Clears away weather of places no longer in the list, such as one removed just before the app was closed. */
    fun tidy(kept: Set<Long>) { val used = kept + elsewhere(); dir.listFiles()?.forEach { f -> Regex("(?:forecast|air)-(-?\\d+)\\.json(?:\\.part)?").matchEntire(f.name)?.let { if (it.groupValues[1].toLong() !in used) f.delete() } } }
    fun forget(id: Long) { if (id in elsewhere()) return; file(id).delete(); airFile(id).delete() }

    /** The city of each widget on the home screen, by the widget's number. */
    fun widgets(): Map<Int, Place> = try { val o = JSONObject(chosen.readText()); o.keys().asSequence().associate { it.toInt() to Place.fromJson(o.getJSONObject(it)) } }
        catch (e: IOException) { emptyMap() } catch (e: JSONException) { emptyMap() }
    fun widgets(change: (Map<Int, Place>) -> Map<Int, Place>) = synchronized(LOCK) { write(chosen, JSONObject().also { o -> for ((id, p) in change(widgets())) o.put("$id", p.toJson()) }.toString()) }

    /** Null until somebody has chosen one. */
    fun wallpaper(): Wall? = try { JSONObject(wall.readText()).let { Wall(if (it.has("place")) Place.fromJson(it.getJSONObject("place")) else null, it.optBoolean("grey"), it.optBoolean("degrees")) } } catch (e: IOException) { null } catch (e: JSONException) { null }
    /** Changes what the wallpaper shows, if anything has been chosen for it. */
    fun wallpaper(change: (Wall) -> Wall) = synchronized(LOCK) { wallpaper()?.let { w -> val new = change(w); if (new != w) save(new) } ?: Unit }
    fun save(w: Wall) = write(wall, JSONObject().put("place", w.place?.toJson()).put("grey", w.grey).put("degrees", w.degrees).toString())
    /** The cities that widgets and the wallpaper show, whether they are in the list or not. */
    private fun elsewhere() = (widgets().values + listOfNotNull(wallpaper()?.place)).map { it.id }.toSet()

    /** Never leaves half a file behind. A full disk only means nothing is remembered. */
    private fun write(to: File, text: String) = synchronized(LOCK) {
        try {
            dir.mkdirs(); val part = File(dir, to.name + ".part"); part.writeText(text)
            Files.move(part.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: IOException) { println("Could not save ${to.name}: $e") }
    }
    /** The app and its widgets each have a store of their own over the same files. */
    private companion object { val LOCK = Any() }
}

/** The last alert: for which city, when it came and when that rain or snow ends. Until [away] the notification with the weather stays hidden, since somebody has swiped it away. */
data class Told(val city: Long = 0, val at: Long = 0, val until: Long = 0, val away: Long = 0)

/** What the live wallpaper shows. Without a [place] it has the city that is open in the app. Black and white is its own, whatever the app shows. With [degrees] it has the temperature too, but never on the lock screen. */
data class Wall(val place: Place?, val grey: Boolean, val degrees: Boolean = false)

/** When a place is asked about again by itself: half an hour after an answer, and after a failure in 1, 2, 4 and up to 30 minutes. */
class Pacing {
    private var failures = 0
    private var notBefore = 0L
    fun failed(now: Long) { failures++; notBefore = now + minOf(30L, 1L shl minOf(failures - 1, 5)) * 60_000 }
    fun worked() { failures = 0; notBefore = 0 }
    fun due(fetchedAt: Long?, now: Long, fresh: Long = FRESH) = now >= notBefore && (fetchedAt == null || now - fetchedAt >= fresh || fetchedAt > now + fresh)
    companion object { const val FRESH = 30 * 60_000L; /** Air quality is worked out only twice a day. */ const val AIR = 3 * 3_600_000L }
}
