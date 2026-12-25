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
import android.os.Bundle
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
import com.biplov.skymere.scene.Sample
import com.biplov.skymere.scene.Sky
import com.biplov.skymere.ui.hourName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** What the two widgets share. Everything they do is done by [Widgets]. */
sealed class SkyWidget : AppWidgetProvider() {
    override fun onReceive(c: Context, i: Intent) {
        val id = i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0); val shown = i.getIntExtra(HOUR, 24)
        when (i.action) { BACK -> go { Widgets.step(c, id, -1, shown) }; NEXT -> go { Widgets.step(c, id, 1, shown) }; REFRESH -> go { Widgets.refresh(c, id) }; else -> super.onReceive(c, i) }
    }
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = go { Widgets.keepFresh(c); Widgets.draw(c, ids.toList()) }
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, options: Bundle) = go { Widgets.draw(c, listOf(id)) }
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

/** Fetches weather for the widgets: every half hour, or at once for a widget whose button was tapped. */
class WidgetJob : JobService() {
    private val running = ConcurrentHashMap<Int, Job>()
    override fun onStartJob(p: JobParameters): Boolean {
        running[p.jobId] = Widgets.scope.launch { try { Widgets.fetch(applicationContext, p.extras.getInt(ID)) } finally { Widgets.waiting -= p.extras.getInt(ID); jobFinished(p, false) } }; return true
    }
    override fun onStopJob(p: JobParameters): Boolean { running.remove(p.jobId)?.cancel(); return false }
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
    /** Widgets that wait for new weather. */
    val waiting: MutableSet<Int> = ConcurrentHashMap.newKeySet()
    private fun uptime() = System.nanoTime() / 1_000_000
    private fun store(c: Context) = Store(File(c.filesDir, "weather"))
    private fun all(c: Context) = AppWidgetManager.getInstance(c).let { m -> listOf(LargeWidget::class.java, SmallWidget::class.java).flatMap { m.getAppWidgetIds(ComponentName(c, it)).toList() } }

    fun city(c: Context, id: Int): Place? = store(c).widgets()[id]
    /** Gives a widget its city, draws it with what is known and asks for the rest. */
    fun choose(c: Context, id: Int, p: Place) { store(c).widgets { it + (id to p) }; hours -= id; scope.launch { keepFresh(c); refresh(c, id) } }
    fun forget(c: Context, ids: Set<Int>) { store(c).widgets { it - ids }; for (id in ids) { hours -= id; ways -= id; waiting -= id; returns.remove(id)?.cancel() }; if (all(c).isEmpty()) jobs(c).cancel(REGULAR) }
    fun renumber(c: Context, new: Map<Int, Int>) = store(c).widgets { old -> old.mapKeys { new[it.key] ?: it.key } }
    /** After a visit to the app its settings or the weather may have changed. */
    fun drawAll(c: Context) { val app = c.applicationContext; scope.launch { all(app).let { if (it.isNotEmpty()) draw(app, it) } } }

    /** Moves to the hour before or after the one [shown], which is behind the clock when a new hour has just begun. Two seconds after the last tap the present hour comes back. */
    suspend fun step(c: Context, id: Int, by: Int, shown: Int = 24) { steps.withLock { // taps one after the other, however fast they come
        val s = store(c); val p = s.widgets()[id] ?: return; val f = s.forecast(p.id) ?: return; val now = clock(); val day = f.today(now)?.let { f.day(it) } ?: return
        returns.remove(id)?.cancelAndJoin(); val present = f.local(now).hour; val from = hours[id] ?: min(shown, present); ways.putIfAbsent(id, Way(from.toDouble(), from)); val hour = (from + by).coerceIn(0, day.last); hours[id] = hour
        val rest = c.getSystemService(AccessibilityManager::class.java).getRecommendedTimeoutMillis(REST_MS, AccessibilityManager.FLAG_CONTENT_CONTROLS or AccessibilityManager.FLAG_CONTENT_TEXT) + uptime()
        suspend fun go(to: Int) { if (ways[id]?.to != to) draw(c, listOf(id), quick = true, glide = true) } // already there after the last hour of the day
        suspend fun stir() { if (ways[id]?.moves != true) draw(c, listOf(id)) }
        go(hour); returns[id] = scope.launch { stir(); delay(rest - uptime()); hours -= id; go(present); stir() }
    } }

    /** Shows that new weather is on its way and asks for it. */
    suspend fun refresh(c: Context, id: Int) {
        waiting += id; draw(c, listOf(id), quick = true) // the sign at once
        val job = JobInfo.Builder(AT_ONCE + id, ComponentName(c, WidgetJob::class.java)).setExtras(PersistableBundle().apply { putInt(WidgetJob.ID, id) })
        if (jobs(c).schedule(job.setExpedited(true).build()) != JobScheduler.RESULT_SUCCESS) jobs(c).schedule(job.setExpedited(false).build())
        draw(c, listOf(id)) // and the scene goes on moving
    }
    fun keepFresh(c: Context) { if (jobs(c).getPendingJob(REGULAR) == null) jobs(c).schedule(JobInfo.Builder(REGULAR, ComponentName(c, WidgetJob::class.java)).setPeriodic(30 * 60_000L).build()) }
    private fun jobs(c: Context) = c.getSystemService(JobScheduler::class.java)

    /** Fetches the weather for [asked], or for every widget whose weather is an hour old when that is 0, and draws them. */
    suspend fun fetch(c: Context, asked: Int) {
        val s = store(c); val cities = s.widgets(); val wanted = if (asked == 0) cities.values else listOfNotNull(cities[asked]); val troubles = HashMap<Long, Trouble>()
        for (p in wanted.distinctBy { it.id }) {
            if (asked == 0 && s.forecast(p.id)?.let { clock() - it.fetchedAt in 0 until HOUR_MS } == true) continue
            try { val text = service.forecast(p); try { Forecast(text, 0) } catch (e: Exception) { throw ServiceException(Trouble.FAULT, e) }; s.save(p.id, text, clock()) } catch (e: ServiceException) { troubles[p.id] = e.trouble; continue }
            if (p.city == null && p.facts == null) try { val facts = service.facts(p, Instant.ofEpochMilli(clock()).atZone(ZoneOffset.UTC).year - 1); s.widgets { all -> all.mapValues { (_, q) -> if (q.id == p.id) q.copy(facts = facts) else q } } } catch (_: ServiceException) {}
        }
        waiting -= asked; draw(c, if (asked == 0) all(c) else all(c).filter { it == asked || cities[it]?.id == cities[asked]?.id }, trouble = if (asked == 0) null else troubles[cities[asked]?.id])
    }

    /**
     * Draws widgets as they are now, but lets one that is on its way to another hour arrive first.
     * [quick] makes one picture for the way the phone is held, for an answer to a tap, and [glide] adds pictures of the way there from the hour shown before.
     */
    suspend fun draw(c: Context, ids: List<Int>, quick: Boolean = false, glide: Boolean = false, trouble: Trouble? = null) = lock.withLock {
        closing?.cancel(); val m = AppWidgetManager.getInstance(c); val s = store(c); val cities = s.widgets(); val settings = s.settings()
        try {
            val picture = WidgetPicture(c, painter ?: painterFor(c).also { painter = it })
            for (id in ids) {
                val info = m.getAppWidgetInfo(id) ?: continue; val f = face(c, s, id, info.provider.className == SmallWidget::class.java.name, cities[id], settings, id in waiting, trouble); val sizes = sizes(m.getAppWidgetOptions(id), f.small)
                val was = ways[id]; val began = uptime(); val from = if (glide) was?.at(answer) else null
                try {
                    val (made, count) = views(c, picture, f, sizes, quick, from, (was?.takes ?: 0) / 1000.0) ?: continue
                    if (!glide && was != null && was.takes > 0) delay(was.left + LATE_MS)
                    m.updateAppWidget(id, made); ways[id] = Way(from ?: f.hour.toDouble(), f.hour, count * WidgetPicture.WAY_MS, !quick); if (quick) answer = min(uptime() - began, 150)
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
        val r = f.reading(today, hour); val name = hourName(hour, units.clock24)
        val feels = r.feels?.let { "feels ${units.temp(it)}\u00b0" }; val rain = r.chance?.let { "${if (scene.day.hours[hour].sky == Sky.SNOW) "snow" else "rain"} ${it.toInt()}%" }
        return Face(id, small, p, scene, hour, units, settings.grey, scene.day.label(hour.toDouble(), units.clock24).removeSuffix(" pm").removeSuffix(" am"), failed ?: if (now - f.fetchedAt < 3 * HOUR_MS) null else ageText(f.fetchedAt, now), listOf(listOfNotNull(name, feels, rain), listOfNotNull(name, feels), listOf(name)).map { it.joinToString(", ") }, busy)
    }

    /** The sizes the launcher shows a widget in, one for each way of holding the phone. */
    private fun sizes(o: Bundle, small: Boolean): List<SizeF> {
        o.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)?.filter { it.width >= 40 && it.height >= 40 }?.distinct()?.takeIf { it.isNotEmpty() }?.let { return it }
        fun size(w: String, h: String) = SizeF(o.getInt(w).toFloat(), o.getInt(h).toFloat())
        return listOf(size(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT), size(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT))
            .filter { it.width >= 40 && it.height >= 40 }.distinct().ifEmpty { listOf(if (small) SizeF(276f, 102f) else SizeF(203f, 338f)) }
    }

    private suspend fun views(c: Context, picture: WidgetPicture, f: Face, sizes: List<SizeF>, quick: Boolean, from: Double? = null, clock: Double = 0.0): Pair<RemoteViews, Int>? {
        // Half of the sizes, by shape, belong to the way the phone is held now. Only those move: Android limits the memory of a widget.
        val shapes = sizes.sortedBy { it.width / it.height }; val half = (shapes.size + 1) / 2
        val held = if (c.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) shapes.takeLast(half) else shapes.take(half)
        val plans = (if (quick) held else shapes).map { picture.Plan(f, it) }; val moving = plans.filter { it.size in held }
        val screen = c.resources.displayMetrics; val limit = minOf(screen.widthPixels.toLong() * screen.heightPixels * 6 * 6 / 10, MOST_BYTES)
        val left = limit - plans.sumOf { it.still.toLong() } - plans.filter { it !in moving }.sumOf { it.moving.toLong() }
        val calm = Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f || c.getSystemService(PowerManager::class.java).isPowerSaveMode
        // The further the way, the more pictures, as many as fit beside the one they lead to.
        val far = if (from == null || calm) 0.0 else abs(f.hour - from); val steps = if (far < .05) 0 else min(5 + far.roundToInt().coerceIn(1, 7), ((left - moving.sumOf { it.moving.toLong() }) / moving.sumOf { it.step.toLong() }).toInt()).let { if (it < 3) 0 else it }
        val frames = if (calm || quick) 1 else (left / moving.sumOf { it.moving.toLong() }).toInt().coerceAtMost(FRAMES).let { if (it < FEWEST) 1 else it }
        val all = plans.associate { it.size to ((if (it in moving) picture.views(it, frames, steps, from ?: 0.0, if (quick) 0.0 else clock) else picture.views(it, 1)) ?: return null) }
        return (if (all.size == 1) all.values.first() else RemoteViews(all)) to steps
    }

    /** The launcher starts to show a widget a little after it was sent. */
    private const val LATE_MS = 60L
    private const val REST_MS = 2000; private const val IDLE_MS = 4000L; private const val HOUR_MS = 3_600_000L
    /** A round of two seconds. With fewer than [FEWEST] pictures it would only flicker, so the widget stands still. */
    private const val FRAMES = 12; private const val FEWEST = 5; private const val MOST_BYTES = 10_000_000L
    private const val REGULAR = 1; private const val AT_ONCE = 1000
}
