package com.biplov.skymere.widget

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Build
import android.os.PersistableBundle
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.util.SizeF
import android.view.accessibility.AccessibilityManager
import android.widget.RemoteViews
import com.biplov.skymere.data.*
import com.biplov.skymere.gl.GlPainter
import com.biplov.skymere.gl.Painter
import com.biplov.skymere.notice.WeatherNotice
import com.biplov.skymere.scene.Sample
import com.biplov.skymere.scene.Sky
import com.biplov.skymere.ui.hourName
import com.biplov.skymere.wallpaper.Wallpapers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** What the two widgets share. Everything they do is done by [Widgets]. */
sealed class SkyWidget : AppWidgetProvider() {
    override fun onReceive(c: Context, i: Intent) {
        val id = i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0); val shown = i.getIntExtra(HOUR, 24)
        when (i.action) { BACK -> go { Widgets.step(c, id, -1, shown) }; NEXT -> go { Widgets.step(c, id, 1, shown) }; REFRESH -> go { Widgets.refresh(c, id) }; else -> super.onReceive(c, i) }
    }
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = go { Widgets.keepFresh(c); Widgets.draw(c, ids.toList()) }
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, options: Bundle) = go { Widgets.resize(c, id) }
    override fun onDeleted(c: Context, ids: IntArray) = Widgets.forget(c, ids.toSet())
    /** After moving to a new phone the widgets have new numbers. */
    override fun onRestored(c: Context, old: IntArray, new: IntArray) { Widgets.renumber(c, old.zip(new).toMap()) }
    /** Android waits for the end of [work] before it lets the app rest. */
    private fun go(work: suspend () -> Unit) { val done = goAsync(); Widgets.scope.launch { try { work() } finally { done?.finish() } } }
    internal companion object { const val BACK = "com.biplov.skymere.BACK"; const val NEXT = "com.biplov.skymere.NEXT"; const val REFRESH = "com.biplov.skymere.REFRESH"; const val HOUR = "hour" }
}
/** The scene with its bars and buttons for the hours. */
class LargeWidget : SkyWidget()
/** Only the present weather. */
class SmallWidget : SkyWidget()

/** Fetches weather for the widgets, the live wallpaper and the notifications: every half hour, or at once for a widget whose button was tapped. */
class WidgetJob : JobService() {
    private val running = ConcurrentHashMap<Int, Job>()
    override fun onStartJob(p: JobParameters): Boolean {
        running[p.jobId] = Widgets.scope.launch { try { Widgets.fetch(applicationContext, p.extras.getInt(ID)) } finally { if (isActive) Widgets.waiting -= p.extras.getInt(ID); jobFinished(p, false) } }; return true
    }
    /** Android stops the work when the connection is lost. What somebody asked for is done as soon as there is one again. */
    override fun onStopJob(p: JobParameters): Boolean {
        running.remove(p.jobId)?.cancel(); val id = p.extras.getInt(ID)
        val byApp = Build.VERSION.SDK_INT >= 31 && p.stopReason == JobParameters.STOP_REASON_CANCELLED_BY_APP // Android 11 and older do not say why
        if (id == 0 || byApp) return false // tapped again
        Widgets.scope.launch { Widgets.giveUp(applicationContext, id, Trouble.UNREACHABLE) }; return true
    }
    internal companion object { const val ID = "widget" }
}

/** The widgets on the home screen: which city each one shows, what its buttons do, and when it is drawn again. */
internal object Widgets {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    /** Replaced in tests. */
    var painterFor: (Context) -> Painter = ::GlPainter
    var service = Service()
    var clock: () -> Long = System::currentTimeMillis

    private val lock = Mutex(); private var painter: Painter? = null; private var closing: Job? = null
    /** The hour looked at in a widget, until it goes back to the present one. */
    private val hours = ConcurrentHashMap<Int, Int>(); private val returns = ConcurrentHashMap<Int, Job>(); private val steps = Mutex()
    /** The way a widget has gone, or is still going, to the hour it shows: since when, and for how many milliseconds. [moves] once the scene there has its own motion. */
    private class Way(val from: Double, val to: Int, val takes: Long = 0, val moves: Boolean = false) {
        val since = uptime(); val left get() = since + takes - uptime()
        /** The hour to be seen [ahead] milliseconds from now. */
        fun at(ahead: Long) = (left - ahead).let { if (it <= 0) to.toDouble() else from + (to - from) * WidgetPicture.ease(1 - it / takes.toDouble()) }
    }
    private val ways = ConcurrentHashMap<Int, Way>()
    /** How long the last answer to a tap took to paint, in milliseconds. */
    private var answer = 0L
    /** Widgets that wait for new weather, and those of them for which it is being fetched. */
    val waiting: MutableSet<Int> = ConcurrentHashMap.newKeySet(); private val asking: MutableSet<Int> = ConcurrentHashMap.newKeySet()
    /** What each widget shows with its scene in motion, as long as Android keeps the app in memory. */
    private val drawn = ConcurrentHashMap<Int, List<Any?>>()
    /** Widgets whose size has just changed. */
    private val settling = ConcurrentHashMap<Int, Job>()
    private fun uptime() = System.nanoTime() / 1_000_000
    private fun store(c: Context) = Store(File(c.filesDir, "weather"))
    private fun all(c: Context) = AppWidgetManager.getInstance(c).let { m -> listOf(LargeWidget::class.java, SmallWidget::class.java).flatMap { m.getAppWidgetIds(ComponentName(c, it)).toList() } }

    fun city(c: Context, id: Int): Place? = store(c).widgets()[id]
    /** Gives a widget its city, draws it with what is known and asks for the rest. */
    fun choose(c: Context, id: Int, chosen: Place) { val p = store(c).known(chosen); store(c).widgets { it + (id to p) }; hours -= id; scope.launch { keepFresh(c); if (fresh(store(c), p)) { draw(c, listOf(id), quick = true); draw(c, listOf(id)) } else refresh(c, id) } }
    /** Asks for the wallpaper's weather when it is an hour old, but not again and again when that does not work. */
    fun freshWallpaper(c: Context) {
        val s = store(c); val p = Wallpapers.city(s) ?: return; val own = s.wallpaper()?.place != null; if (fresh(s, p) && (p.city != null || p.facts != null || !own) || clock() - askedAt in 0 until PAUSE_MS && askedFor == p.id || jobs(c).getPendingJob(WALLPAPER) != null) return
        askedAt = clock(); askedFor = p.id; jobs(c).schedule(job(c, WALLPAPER).setExtras(PersistableBundle().apply { putInt(WidgetJob.ID, -1) }).build())
    }
    @Volatile private var askedAt = 0L; @Volatile private var askedFor = 0L
    private fun fresh(s: Store, p: Place) = s.forecast(p.id)?.let { clock() - it.fetchedAt in 0 until HOUR_MS } == true
    fun forget(c: Context, ids: Set<Int>) { store(c).widgets { it - ids }; for (id in ids) { hours -= id; ways -= id; drawn -= id; waiting -= id; returns.remove(id)?.cancel(); settling.remove(id)?.cancel() }; if (idle(c)) jobs(c).cancel(REGULAR) }
    /** Nothing outside the app needs weather. */
    private fun idle(c: Context) = all(c).isEmpty() && !Wallpapers.inUse(c) && !WeatherNotice.wanted(c)
    fun renumber(c: Context, new: Map<Int, Int>) = store(c).widgets { old -> old.mapKeys { new[it.key] ?: it.key } }
    /** After a visit to the app its settings or the weather may have changed. */
    fun drawAll(c: Context) { val app = c.applicationContext; Wallpapers.changed(); scope.launch { WeatherNotice.tell(app); all(app).let { if (it.isNotEmpty()) { keepFresh(app); draw(app, it, anew = false) } } } }

    /** Moves to the hour before or after the one [shown], which is behind the clock when a new hour has just begun. Two seconds after the last tap the present hour comes back. */
    suspend fun step(c: Context, id: Int, by: Int, shown: Int = 24) { steps.withLock { // taps one after the other, however fast they come
        val s = store(c); val p = s.widgets()[id] ?: return; val f = s.forecast(p.id) ?: return; val now = clock(); val day = f.today(now)?.let { f.day(it, now) } ?: return
        returns.remove(id)?.cancelAndJoin(); val present = f.local(now).hour; val from = hours[id] ?: min(shown, present); ways.putIfAbsent(id, Way(from.toDouble(), from)); val hour = (from + by).coerceIn(0, day.last); hours[id] = hour
        val rest = c.getSystemService(AccessibilityManager::class.java).getRecommendedTimeoutMillis(REST_MS, AccessibilityManager.FLAG_CONTENT_CONTROLS or AccessibilityManager.FLAG_CONTENT_TEXT) + uptime()
        suspend fun go(to: Int) { if (ways[id]?.to != to) draw(c, listOf(id), quick = true, glide = true) } // already there after the last hour of the day
        suspend fun stir() { if (ways[id]?.moves != true) draw(c, listOf(id)) }
        go(hour); returns[id] = scope.launch { stir(); delay(rest - uptime()); hours -= id; go(present); stir() }
    } }

    /** While somebody pulls at the edge of a widget one size follows another. Each gets a picture at once, and the last one starts to move. */
    suspend fun resize(c: Context, id: Int) { settling.remove(id)?.cancel(); draw(c, listOf(id), quick = true); settling[id] = scope.launch { delay(SETTLE_MS); draw(c, listOf(id)) } }

    /** Shows that new weather is on its way and asks for it. Without a connection it says so, and the weather comes as soon as there is one. */
    suspend fun refresh(c: Context, id: Int) {
        val lost = if (online(c)) null else Trouble.UNREACHABLE; asking -= id; if (lost == null) waiting += id; draw(c, listOf(id), quick = true, trouble = lost) // the sign at once
        val job = job(c, AT_ONCE + id).setExtras(PersistableBundle().apply { putInt(WidgetJob.ID, id) })
        if (Build.VERSION.SDK_INT >= 31) { if (jobs(c).schedule(job.setExpedited(true).build()) != JobScheduler.RESULT_SUCCESS) jobs(c).schedule(job.setExpedited(false).build()) } else jobs(c).schedule(job.build())
        draw(c, listOf(id), trouble = lost) // and the scene goes on moving
        if (lost == null) scope.launch { delay(PATIENCE_MS); if (id !in asking) giveUp(c, id, Trouble.BUSY) } // Android may let the work wait, for example to save data
    }
    /** Takes the sign away from a widget that still waits. */
    suspend fun giveUp(c: Context, id: Int, why: Trouble) { if (waiting.remove(id)) draw(c, listOf(id), trouble = why) }
    /** The half-hourly work. That of version 1.0 did not say that it needs a connection, so it is replaced. */
    fun keepFresh(c: Context) { if (jobs(c).getPendingJob(REGULAR)?.requiredNetwork == null) jobs(c).schedule(job(c, REGULAR).setPeriodic(30 * 60_000L).build()) }
    /** Only work that says it needs a connection is sure to get one while the app is not on the screen. */
    private fun job(c: Context, number: Int) = JobInfo.Builder(number, ComponentName(c, WidgetJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
    /** Whether the phone has a connection at all, even if the app may not use it right now. */
    @Suppress("DEPRECATION") private fun online(c: Context) = c.getSystemService(ConnectivityManager::class.java).let { m -> m.allNetworks.any { m.getNetworkCapabilities(it)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true } }
    private fun jobs(c: Context) = c.getSystemService(JobScheduler::class.java)

    /** Fetches the weather for [asked], or when that is 0 for every widget, the wallpaper and the notifications if theirs is an hour old, and draws them. The wallpaper alone is -1. */
    suspend fun fetch(c: Context, asked: Int) {
        if (asked == 0 && idle(c)) return jobs(c).cancel(REGULAR)
        asking += asked; val s = store(c); val cities = s.widgets(); val wall = if (asked == -1 || asked == 0 && Wallpapers.inUse(c)) Wallpapers.city(s) else null; val here = if (asked == 0 && WeatherNotice.wanted(c)) s.here() else null; val wanted = if (asked == 0) cities.values + listOfNotNull(wall, here) else listOfNotNull(cities[asked], wall); val troubles = HashMap<Long, Trouble>()
        for (p in wanted.distinctBy { it.id }) {
            if (asked > 0 || !fresh(s, p)) try { val text = forecast(p); try { Forecast(text, 0) } catch (e: Exception) { throw ServiceException(Trouble.FAULT, e) }; s.save(p.id, text, clock()) } catch (e: ServiceException) { Log.w("Skymere", "No weather for a widget", e); troubles[p.id] = e.trouble; continue }
            val own = s.wallpaper()?.place?.id == p.id || cities.values.any { it.id == p.id } // the app asks for those of its own cities
            if (own && p.city == null && p.facts == null) try { val facts = service.facts(p, Instant.ofEpochMilli(clock()).atZone(ZoneOffset.UTC).year - 1); s.widgets { all -> all.mapValues { (_, q) -> if (q.id == p.id) q.copy(facts = facts) else q } }; s.wallpaper { if (it.place?.id == p.id) it.copy(place = it.place.copy(facts = facts)) else it } } catch (_: ServiceException) {}
        }
        waiting -= asked; asking -= asked; Wallpapers.changed(); WeatherNotice.tell(c); if (asked >= 0) draw(c, if (asked == 0) all(c) else all(c).filter { it == asked || cities[it]?.id == cities[asked]?.id }, trouble = if (asked == 0) null else troubles[cities[asked]?.id], anew = asked != 0)
    }

    /** The connection can fail for a moment while Android puts the app to rest, so nobody is told before it has failed [TRIES] times. */
    private suspend fun forecast(p: Place): String {
        for (i in 2..TRIES) { try { return service.forecast(p) } catch (e: ServiceException) { if (e.trouble != Trouble.UNREACHABLE) throw e }; delay(AGAIN_MS) }
        return service.forecast(p)
    }

    /**
     * Draws widgets as they are now, but lets one that is on its way to another hour arrive first.
     * [quick] makes one picture for the way the phone is held, for an answer to a tap, and [glide] adds pictures of the way there from the hour shown before.
     * Without [anew] those that would look the same are left as they are, which saves the work.
     */
    suspend fun draw(c: Context, ids: List<Int>, quick: Boolean = false, glide: Boolean = false, trouble: Trouble? = null, anew: Boolean = true) = lock.withLock {
        closing?.cancel(); val m = AppWidgetManager.getInstance(c); val s = store(c); val cities = s.widgets(); val settings = s.settings()
        try {
            val picture by lazy { WidgetPicture(c, painter ?: painterFor(c).also { painter = it }) }
            for (id in ids) {
                val info = m.getAppWidgetInfo(id) ?: continue; val f = face(c, s, id, info.provider.className == SmallWidget::class.java.name, cities[id], settings, id in waiting, trouble); val sizes = sizes(m.getAppWidgetOptions(id), f.small)
                val looks = f.looks + sizes + c.resources.configuration.let { listOf(it.orientation, it.fontScale, it.densityDpi) } + calm(c); if (!anew && drawn[id] == looks) continue; drawn -= id
                val was = ways[id]; val began = uptime(); val from = if (glide) was?.at(answer) else null
                try {
                    val (made, count) = views(c, picture, f, sizes, quick, from, (was?.takes ?: 0) / 1000.0) ?: continue
                    if (!glide && was != null && was.takes > 0) delay(was.left + LATE_MS)
                    m.updateAppWidget(id, made); ways[id] = Way(from ?: f.hour.toDouble(), f.hour, count * WidgetPicture.WAY_MS, !quick); if (!quick) drawn[id] = looks; if (quick) answer = min(uptime() - began, 150)
                } catch (e: IllegalArgumentException) { Log.w("Skymere", "Too many pictures for this widget", e); views(c, picture, f, sizes, true)?.let { m.updateAppWidget(id, it.first); ways[id] = Way(f.hour.toDouble(), f.hour, 0, true) } }
            }
        } finally { closing = scope.launch { delay(IDLE_MS); rest() } }
    }
    /** The painter is kept for a moment, since one tap often follows another. */
    suspend fun rest() = lock.withLock { painter?.close(); painter = null }

    private fun face(c: Context, s: Store, id: Int, small: Boolean, p: Place?, settings: com.biplov.skymere.data.Settings, busy: Boolean, trouble: Trouble?): Face {
        val units = settings.units(phoneUnits(c)); if (p == null) return Face(id, small, Place.NOWHERE.copy(name = "Choose a city"), Sample.greeting, 10, units, settings.grey, "Tap to start", null, emptyList(), false)
        val now = clock(); val f = s.forecast(p.id); val today = f?.today(now); val scene = sceneOf(p, f, now, today, units.fahrenheit); val hour = (hours[id] ?: f?.local(now)?.hour ?: 12).coerceIn(0, scene.day.last)
        val failed = when (trouble) { null -> null; Trouble.UNREACHABLE -> "No connection"; else -> "Try again later" }
        if (f == null || today == null) return Face(id, small, p, scene, hour, units, settings.grey, if (busy) "Getting the weather" else failed ?: "No weather yet", null, emptyList(), busy)
        val r = f.reading(today, hour, now); val name = hourName(hour, units.clock24)
        val feels = r.feels?.let { "feels ${units.temp(it)}\u00b0" }; val rain = r.chance?.let { "${if (scene.day.hours[hour].sky == Sky.SNOW) "snow" else "rain"} ${it.toInt()}%" }
        return Face(id, small, p, scene, hour, units, settings.grey, scene.day.label(hour.toDouble(), units.clock24).removeSuffix(" pm").removeSuffix(" am"), failed ?: if (now - f.fetchedAt < 3 * HOUR_MS) null else ageText(f.fetchedAt, now), listOf(listOfNotNull(name, feels, rain), listOfNotNull(name, feels), listOf(name)).map { it.joinToString(", ") }, busy)
    }

    /** Nothing moves for people who have switched animations off, or while the phone saves its battery. */
    private fun calm(c: Context) = Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f || c.getSystemService(PowerManager::class.java).isPowerSaveMode

    /** The sizes the launcher shows a widget in, one for each way of holding the phone. */
    private fun sizes(o: Bundle, small: Boolean): List<SizeF> {
        val listed = if (Build.VERSION.SDK_INT >= 33) o.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java) else @Suppress("DEPRECATION") o.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
        listed?.filter { it.width >= 40 && it.height >= 40 }?.takeIf { it.isNotEmpty() }?.let { return merged(it) }
        fun size(w: String, h: String) = SizeF(o.getInt(w).toFloat(), o.getInt(h).toFloat())
        return listOf(size(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT), size(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT))
            .filter { it.width >= 40 && it.height >= 40 }.let(::merged).ifEmpty { listOf(if (small) SizeF(276f, 102f) else SizeF(203f, 338f)) }
    }

    /**
     * Some home screens tell the size for each of the four ways to turn a phone, and two of them differ by a few dp. One picture does for both, or the memory
     * would not last for a scene that moves. It has the smaller size, which fits into both.
     */
    private fun merged(all: List<SizeF>) = all.fold(emptyList<SizeF>()) { kept, s ->
        val twin = kept.firstOrNull { abs(it.width - s.width) <= TWIN * max(it.width, s.width) && abs(it.height - s.height) <= TWIN * max(it.height, s.height) }
        if (twin == null) kept + s else kept - twin + SizeF(min(twin.width, s.width), min(twin.height, s.height))
    }

    private suspend fun views(c: Context, picture: WidgetPicture, f: Face, sizes: List<SizeF>, quick: Boolean, from: Double? = null, clock: Double = 0.0): Pair<RemoteViews, Int>? {
        // Half of the sizes, by shape, belong to the way the phone is held now. Only those move: Android limits the memory of a widget.
        val shapes = sizes.sortedBy { it.width / it.height }; val half = (shapes.size + 1) / 2
        val held = if (c.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) shapes.takeLast(half) else shapes.take(half)
        val plans = (if (quick) held else shapes).map { picture.Plan(f, it) }; val moving = plans.filter { it.size in held }
        val screen = c.resources.displayMetrics; val limit = min(screen.widthPixels.toLong() * screen.heightPixels * 6 * 9 / 10 - plans.sumOf { it.words }, MOST_BYTES)
        val left = limit - plans.sumOf { it.still.toLong() } - plans.filter { it !in moving }.sumOf { it.moving.toLong() }
        val calm = calm(c)
        // The further the way, the more pictures, as many as fit beside the one they lead to.
        val far = if (from == null || calm) 0.0 else abs(f.hour - from); val steps = if (far < .05) 0 else min(5 + far.roundToInt().coerceIn(1, 7), ((left - moving.sumOf { it.moving.toLong() }) / moving.sumOf { it.step.toLong() }).toInt()).let { if (it < 3) 0 else it }
        // Sharp pictures if enough of them fit. Otherwise smaller ones, which the launcher enlarges: it matters more that the scene moves than that every edge is sharp.
        fun fit(fine: Int) = (left / moving.sumOf { it.moving(fine).toLong() }).toInt().coerceAtMost(FRAMES)
        val fine = (moving.maxOf { it.layout.cell } downTo 2).firstOrNull { fit(it) >= ENOUGH } ?: if (fit(2) >= FEWEST) 2 else 1
        val frames = if (calm || quick) 1 else fit(fine).let { if (it < FEWEST) 1 else it }
        val all = plans.associate { it.size to ((if (it in moving) picture.views(it, frames, steps, from ?: 0.0, if (quick) 0.0 else clock, fine) else picture.views(it, 1)) ?: return null) }
        if (all.size == 1) return all.values.first() to steps
        if (Build.VERSION.SDK_INT >= 31) return RemoteViews(all) to steps
        // Android 11 and older take one layout at a time: the one for the way the phone is held now.
        return (all.entries.firstOrNull { it.key in held }?.value ?: all.values.first()) to steps
    }

    /** The launcher starts to show a widget a little after it was sent. */
    private const val LATE_MS = 60L
    private const val REST_MS = 2000; private const val IDLE_MS = 4000L; private const val HOUR_MS = 3_600_000L
    /** A round of two seconds. [ENOUGH] pictures still make a calm one. With fewer than [FEWEST] it would only flicker, so the widget stands still. */
    private const val FRAMES = 12; private const val ENOUGH = 8; private const val FEWEST = 5; private const val MOST_BYTES = 10_000_000L
    /** How much two sizes may differ, as a part of them, to share a picture. */
    private const val TWIN = .1f
    /** The time after the last change of size, between two tries to get the weather, and until a widget no longer waits for work that has not begun. */
    private const val SETTLE_MS = 350L; private const val AGAIN_MS = 1500L; private const val TRIES = 3; private const val PATIENCE_MS = 8000L
    private const val REGULAR = 1; private const val WALLPAPER = 2; private const val AT_ONCE = 1000
    /** Between two tries to get weather for the wallpaper. */
    private const val PAUSE_MS = 10 * 60_000L
}
