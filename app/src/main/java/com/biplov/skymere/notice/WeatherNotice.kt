package com.biplov.skymere.notice

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Icon
import com.biplov.skymere.MainActivity
import com.biplov.skymere.data.Forecast
import com.biplov.skymere.data.Place
import com.biplov.skymere.data.Settings
import com.biplov.skymere.data.Store
import com.biplov.skymere.data.Units
import com.biplov.skymere.data.ageText
import com.biplov.skymere.data.phoneUnits
import com.biplov.skymere.scene.Sky
import com.biplov.skymere.ui.weatherIcon
import com.biplov.skymere.widget.Widgets
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** The two notifications about the weather of the city that is open in the app: one that comes every day without a sound, small, not on the lock screen and easy to swipe away, and an alert before rain or snow for those who want it. */
internal object WeatherNotice {
    const val DAILY = "weather"; const val RAIN = "rain"
    private const val DAILY_ID = 2; private const val RAIN_ID = 3; private const val HOUR = 3_600_000L; private const val BLUE = 0xFF14607F.toInt()
    private fun manager(c: Context) = c.getSystemService(NotificationManager::class.java)
    private fun store(c: Context) = Store(File(c.filesDir, "weather"))
    /** Whether Android lets the app show notifications, and those of this kind. */
    fun allowed(c: Context, channel: String) = manager(c).let { it.areNotificationsEnabled() && it.getNotificationChannel(channel)?.importance != NotificationManager.IMPORTANCE_NONE }
    /** Whether one of them needs fresh weather in the background. */
    fun wanted(c: Context, s: Settings = store(c).settings()) = allowed(c, DAILY) || s.rain && allowed(c, RAIN)

    /** Each time the app appears, and when a setting has changed. */
    fun plan(c: Context, s: Settings) { val app = c.applicationContext; Widgets.scope.launch { if (wanted(app, s)) Widgets.keepFresh(app); tell(app, s) } }

    /** Brings both up to date with the weather that is known. */
    @Synchronized fun tell(c: Context, s: Settings = store(c).settings()) {
        val store = store(c); val now = Widgets.clock(); val daily = allowed(c, DAILY); val rain = s.rain && allowed(c, RAIN)
        if (!daily) { manager(c).cancel(DAILY_ID); tick(c, null) }; if (!rain) { manager(c).cancel(RAIN_ID); wake(c, null) }; if (!daily && !rain) return
        val p = store.here(); val f = p?.let { store.forecast(it.id) ?: return } // a new city: its weather is on the way
        val units = s.units(phoneUnits(c)); val o = f?.let { outlook(p, it, now, units) }
        if (o == null) { manager(c).cancel(DAILY_ID); tick(c, null); wake(c, null); return }
        if (daily) { val away = store.told().away; if (now >= away) manager(c).notify(DAILY_ID, stay(c, o, f, now)); tick(c, maxOf(away, f.local(now).truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli())) }
        if (rain) wake(c, rain(c, store, p, f, o.next, units, now))
    }
    private fun stay(c: Context, o: Outlook, f: Forecast, now: Long): Notification {
        manager(c).createNotificationChannel(NotificationChannel(DAILY, "Weather", NotificationManager.IMPORTANCE_MIN).apply { description = "The weather now and the next rain, without a sound"; setShowBadge(false) })
        return Notification.Builder(c, DAILY).setSmallIcon(sign(weatherIcon(o.sky, o.night))).setColor(BLUE).setContentTitle(o.title).setContentText(o.line).setStyle(Notification.BigTextStyle().bigText(o.more))
            .setSubText(if (now - f.fetchedAt < 3 * HOUR) null else ageText(f.fetchedAt, now)).setVisibility(Notification.VISIBILITY_SECRET).setOnlyAlertOnce(true).setShowWhen(false).setLocalOnly(true).setContentIntent(app(c)).setDeleteIntent(call(c, AWAY)).build()
    }
    /** Shows the alert when rain is near. Otherwise returns when to look again, or null when there is nothing to wait for. */
    private fun rain(c: Context, store: Store, p: Place, f: Forecast, s: Spell?, units: Units, now: Long): Long? {
        if (s == null || s.from <= now) return null
        val told = store.told(); if (told.city == p.id && s.from < told.until + 2 * HOUR) return null // still the same rain
        val due = awake(maxOf(s.from - HOUR, now, if (told.at <= now) told.at + 3 * HOUR else 0)); // and not one alert after the other
        if (due >= s.from) return null; if (due > now) return due
        manager(c).createNotificationChannel(NotificationChannel(RAIN, "Precipitation alerts", NotificationManager.IMPORTANCE_HIGH).apply { description = "One alert when rain or snow is arriving soon" })
        val end = s.until ?: (now + 24 * HOUR); val (title, text) = alert(p, f, s, units); val art = weatherIcon(when (s.kind) { "Snow" -> Sky.SNOW; "Rain" -> Sky.RAIN; else -> Sky.STORM }, false)
        manager(c).notify(RAIN_ID, Notification.Builder(c, RAIN).setSmallIcon(sign(art)).setLargeIcon(Icon.createWithBitmap(draw(art, 12, 0xFFFFF6DA.toInt(), 0xFF9AD6D8.toInt(), BLUE))).setColor(BLUE).setContentTitle(title).setContentText(text)
            .setAutoCancel(true).setTimeoutAfter(end - now).setContentIntent(app(c)).build())
        store.save(told.copy(city = p.id, at = now, until = end)); return null
    }
    /** Nobody is woken up: from ten in the evening until seven, on the phone's clock, an alert waits for the morning. */
    private fun awake(t: Long): Long { val z = phone(t); return if (z.hour in 7..21) t else z.plusDays(if (z.hour > 21) 1 else 0).withHour(7).withMinute(0).withSecond(0).withNano(0).toInstant().toEpochMilli() }
    private fun phone(t: Long): ZonedDateTime = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault())

    /** This also comes while the phone sleeps. Work that waits for a connection may be hours late then. */
    private fun wake(c: Context, at: Long?) { val alarms = c.getSystemService(AlarmManager::class.java); val look = call(c, LOOK); if (at == null) alarms.cancel(look) else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, look) }
    /** The next hour has another temperature. This does not wake the phone: it is done as soon as somebody uses it. */
    private fun tick(c: Context, at: Long?) { val alarms = c.getSystemService(AlarmManager::class.java); val turn = call(c, TURN); if (at == null) alarms.cancel(turn) else alarms.setWindow(AlarmManager.RTC, at, 600_000, turn) }
    private fun call(c: Context, what: String) = PendingIntent.getBroadcast(c, 0, Intent(c, NoticeCalls::class.java).setAction(what), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun app(c: Context) = PendingIntent.getActivity(c, 10, Intent(c, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    const val AWAY = "com.biplov.skymere.AWAY"; const val LOOK = "com.biplov.skymere.LOOK"; const val TURN = "com.biplov.skymere.TURN"
    /** Swiped away, it comes back the next morning. */
    @Synchronized fun away(c: Context) { val z = phone(Widgets.clock()); val s = store(c); s.save(s.told().copy(away = z.plusDays(if (z.hour < 6) 0 else 1).withHour(6).withMinute(0).withSecond(0).withNano(0).toInstant().toEpochMilli())) }

    /** Android shows only the shape of a sign. Where the two inks of a drawing meet side by side, the second is fainter. */
    internal fun sign(art: List<String>): Icon { val touch = art.any { "#o" in it || "o#" in it }; return Icon.createWithBitmap(draw(art, 8, -1, if (touch) 0x99FFFFFF.toInt() else -1)) }
    /** A drawing with [dot] pixels for each of its own and a border of one of them, or on a coloured ground with a wider one. */
    internal fun draw(art: List<String>, dot: Int, first: Int, second: Int, ground: Int? = null): Bitmap {
        val edge = if (ground == null) 1 else 4; val size = (art.size + 2 * edge) * dot; val pen = Paint()
        return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { b -> val k = Canvas(b); if (ground != null) k.drawColor(ground)
            art.forEachIndexed { y, row -> row.forEachIndexed { x, d -> if (d != '.') { pen.color = if (d == '#') first else second; val l = (x + edge) * dot.toFloat(); val t = (y + edge) * dot.toFloat(); k.drawRect(l, t, l + dot, t + dot, pen) } } } }
    }
}

/** What Android passes on: a notification was swiped away, it is time to look for rain or a new hour has begun, or the phone or a new version of the app has started, after which no notification is left. */
class NoticeCalls : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val app = c.applicationContext; val done = goAsync()
        Widgets.scope.launch { try { if (i.action == WeatherNotice.AWAY) WeatherNotice.away(app) else { if (WeatherNotice.wanted(app)) Widgets.keepFresh(app); WeatherNotice.tell(app) } } finally { done?.finish() } }
    }
}
