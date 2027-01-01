package com.biplov.skymere

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.job.JobScheduler
import android.content.Intent
import android.graphics.Bitmap
import com.biplov.skymere.data.*
import com.biplov.skymere.notice.*
import com.biplov.skymere.scene.Sky
import com.biplov.skymere.ui.weatherIcon
import com.biplov.skymere.wallpaper.Wallpapers
import com.biplov.skymere.widget.Widgets
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.TimeZone

/** The daily notification and the alert before rain: their words, when they come, and when they keep still. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [35], qualifiers = PHONE)
class WeatherNoticeTest {
    private val c: Application get() = RuntimeEnvironment.getApplication(); private val store get() = Store(File(c.filesDir, "weather")); private val notes get() = c.getSystemService(NotificationManager::class.java)
    private val mumbai = FAMOUS[0].place; private val delhi = FAMOUS[1].place; private val zone = ZoneId.of("Asia/Kolkata"); private var now = at(14); private var asks = 0; private var text = weather(); private val home = TimeZone.getDefault()
    private fun at(h: Int, m: Int = 10, day: Int = 0) = ZonedDateTime.of(2026, 12, 24, h, m, 0, 0, zone).plusDays(day.toLong()).toInstant().toEpochMilli()
    /** Four days from midnight, dry and 30 degrees unless said otherwise. [codes] and [chances] are by hour from the first midnight. The service tells rain at the end of its hour. */
    private fun weather(codes: Map<IntRange, Int> = emptyMap(), chances: Map<IntRange, Int> = emptyMap(), temp: (Int) -> Double = { 24.0 + it % 24 / 3 }, days: Int = 4, chance: Boolean = true): String {
        val from = ZonedDateTime.of(2026, 12, 24, 0, 0, 0, 0, zone).toEpochSecond(); val hours = List(days * 24) { it }; fun Map<IntRange, Int>.of(h: Int) = entries.firstOrNull { h in it.key }?.value ?: 0
        return """{"timezone":"$zone","utc_offset_seconds":19800,"hourly":{"time":${hours.map { from + it * 3600L }},"temperature_2m":${hours.map(temp)},"apparent_temperature":${hours.map { temp(it) + 4 }},"weather_code":${hours.map { h -> codes.of(h - 1).takeIf { it > 50 } ?: codes.of(h).takeIf { it <= 50 } ?: 0 }}${if (chance) ""","precipitation_probability":${hours.map { chances.of(it - 1) }}""" else ""}},
            "daily":{"time":${List(days) { from + it * 86400L }},"sunrise":${List(days) { from + it * 86400L + 25200 }},"sunset":${List(days) { from + it * 86400L + 64800 }}}}"""
    }
    private fun say(text: String, t: Long = now, units: Units = Units()) = outlook(mumbai, Forecast(text, t), t, units)!!
    private val evening = weather(mapOf(18..20 to 61), mapOf(16..17 to 30, 18..20 to 80))
    private fun known(t: String = text, p: Place = mumbai) = store.save(p.id, t, now)
    private val metric = Settings(fahrenheit = false, clock24 = false, welcomed = true, seen = Settings.NEWS)
    private val posted get() = shadowOf(notes).allNotifications
    private val daily get() = posted.firstOrNull { it.channelId == "weather" }; private val rain get() = posted.firstOrNull { it.channelId == "rain" }
    private fun Notification.says() = extras.getCharSequence(Notification.EXTRA_TITLE).toString() to extras.getCharSequence(Notification.EXTRA_TEXT).toString()
    private fun alarm(of: String) = shadowOf(c.getSystemService(AlarmManager::class.java)).scheduledAlarms.singleOrNull { shadowOf(it.operation).savedIntent.action == of }
    private val alarm get() = alarm(WeatherNotice.LOOK)?.also { assertEquals("wakes the phone", AlarmManager.RTC_WAKEUP, it.type) }?.triggerAtMs; private val turn get() = alarm(WeatherNotice.TURN)?.also { assertEquals("lets it sleep", AlarmManager.RTC, it.type) }?.triggerAtMs
    private fun blocked(channel: String) { notes.deleteNotificationChannel(channel); notes.createNotificationChannel(android.app.NotificationChannel(channel, channel, NotificationManager.IMPORTANCE_NONE)) }
    private fun until(what: String, ok: () -> Boolean) { val by = System.currentTimeMillis() + 4000; while (!ok() && System.currentTimeMillis() < by) { shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(10) }; assertTrue(what, ok()) }

    @Before fun begin() { TimeZone.setDefault(TimeZone.getTimeZone(zone)); Wallpapers.inUse = { false }; Widgets.clock = { now }; Widgets.service = Service { u -> if ("forecast" in u) { asks++; text } else throw ServiceException(Trouble.FAULT) }; store.save(listOf(mumbai, delhi), mumbai.id) }
    @After fun end() { runBlocking { Widgets.rest() }; Widgets.clock = System::currentTimeMillis; Widgets.service = Service(); TimeZone.setDefault(home) }

    @Test fun saysWhatIsComing() {
        say(evening).let { assertEquals("28° in Mumbai, sunny", it.title); assertEquals("Rain likely from 6 pm", it.line); assertEquals("Rain likely from 6 pm to 9 pm, 80%.\nFeels like 32°. High 31°, low 24°.", it.more); assertEquals(Sky.CLEAR, it.sky); assertFalse(it.night); assertEquals(at(18, 0), it.next!!.from); assertEquals(at(21, 0), it.next!!.until) }
        say(evening, at(19)).let { assertEquals("30° in Mumbai, light rain", it.title); assertEquals("Until about 9 pm", it.line); assertTrue(it.more, it.more.startsWith("Rain until about 9 pm, 80%.\n")); assertNull("it has begun", it.next) }
        say(evening, at(14), Units(fahrenheit = true, clock24 = true)).let { assertEquals("82° in Mumbai, sunny", it.title); assertEquals("Rain likely from 18:00", it.line) }
        say(weather()).let { assertEquals("No rain in the next 24 hours", it.line); assertTrue(it.more, it.more.startsWith("No rain in the next 24 hours.\nFeels")); assertNull(it.next) }
        say(weather(temp = { -5.0 })).let { assertEquals("No snow in the next 24 hours", it.line) }; assertEquals("No rain or snow in the next 24 hours", say(weather(temp = { it % 24 - 12.0 })).line)
        assertEquals("a small chance is only possible", "Rain possible from 6 pm", say(weather(mapOf(18..20 to 61), mapOf(18..20 to 30))).line); assertNull(say(weather(mapOf(18..20 to 61), mapOf(18..20 to 30))).next)
        assertEquals("what is likely comes first", "Rain likely from 9 pm", say(weather(mapOf(16..16 to 61, 21..22 to 63), mapOf(16..16 to 20, 21..22 to 70))).line)
        assertEquals("Thunderstorms likely from 6 pm", say(weather(mapOf(18..18 to 61, 19..20 to 95), mapOf(18..20 to 90))).line); assertEquals("Snow likely from 6 pm", say(weather(mapOf(18..20 to 73), mapOf(18..20 to 90), { -2.0 })).line)
        assertEquals("without a chance the weather counts", "Rain likely from 6 pm to 9 pm.", say(weather(mapOf(18..20 to 61), chance = false)).more.lines()[0])
        assertEquals("a cloudy hour with a high chance", "Rain likely until about 4 pm", say(weather(mapOf(14..15 to 3), mapOf(14..15 to 60))).line)
    }
    @Test fun saysTheHoursRight() {
        assertEquals("a dry hour in between", "Rain likely from 6 pm to 11 pm, 80%.", say(weather(mapOf(18..19 to 61, 21..22 to 61), mapOf(18..19 to 60, 21..22 to 80))).more.lines()[0]); assertEquals("two are a break", "Rain likely from 6 pm to 8 pm, 60%.", say(weather(mapOf(18..19 to 61, 22..23 to 61), mapOf(18..19 to 60, 22..23 to 80))).more.lines()[0])
        assertEquals("Rain likely from 10 pm to midnight, 80%.", say(weather(mapOf(22..23 to 61), mapOf(22..23 to 80))).more.lines()[0]); assertEquals("Rain likely from 10 pm to 3 am, 80%.", say(weather(mapOf(22..26 to 61), mapOf(22..26 to 80))).more.lines()[0])
        say(weather(mapOf(33..35 to 61), mapOf(33..35 to 80))).let { assertEquals("Rain likely from 9 am tomorrow", it.line); assertEquals("Rain likely from 9 am to noon tomorrow, 80%.", it.more.lines()[0]) }; assertEquals("Rain likely from 11 pm to 8 am tomorrow, 80%.", say(weather(mapOf(23..31 to 61), mapOf(23..31 to 80))).more.lines()[0])
        say(weather(mapOf(10..95 to 61), mapOf(10..95 to 80))).let { assertEquals("For at least the next 24 hours", it.line); assertEquals("Rain for at least the next 24 hours, 80%.", it.more.lines()[0]) }
        assertNull("run out", outlook(mumbai, Forecast(text, now), at(1, day = 9), Units())); say(weather(days = 1)).let { assertEquals("only what is known", "", it.line); assertTrue(it.more, it.more.startsWith("Feels like")) }
        assertEquals("a real forecast can be put into words", "", listOf("mumbai", "tromso", "mcmurdo").joinToString("") { n -> val f = Forecast(read(n), 0); val t = f.reading(f.ahead(NOW).firstOrNull() ?: 0, 13).time * 1000; val o = outlook(mumbai, f, t, Units()); println("$n: ${o?.title} | ${o?.line} | ${o?.more?.replace("\n", " / ")}"); if (o == null) n else "" })
    }
    @Test fun theDailyOneIsJustThere() {
        known(evening); store.save(metric); assertTrue(WeatherNotice.wanted(c)); WeatherNotice.tell(c)
        val n = posted.single(); assertEquals("28° in Mumbai, sunny" to "Rain likely from 6 pm", n.says()); assertEquals("can be swiped away", 0, n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_NO_CLEAR)); assertEquals(NotificationManager.IMPORTANCE_MIN, notes.getNotificationChannel("weather").importance); assertEquals("not on the lock screen", Notification.VISIBILITY_SECRET, n.visibility); assertEquals("Rain likely from 6 pm to 9 pm, 80%.\nFeels like 32°. High 31°, low 24°.", n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString()); assertNull(n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
        assertEquals(MainActivity::class.java.name, shadowOf(n.contentIntent).savedIntent.component!!.className)
        assertEquals("moves on with the hour", at(15, 0), turn); assertNull(alarm); now = at(18, 20); WeatherNotice.tell(c); assertEquals("Until about 9 pm", daily!!.says().second); assertEquals("Updated 4 h ago", daily!!.extras.getCharSequence(Notification.EXTRA_SUB_TEXT).toString())
        store.save(listOf(mumbai, delhi), delhi.id); WeatherNotice.tell(c); assertTrue("until its weather is there", "Mumbai" in daily!!.says().first); known(weather(), delhi); WeatherNotice.tell(c); assertTrue("Delhi" in daily!!.says().first)
        store.save(metric.copy(fahrenheit = true)); WeatherNotice.tell(c); assertTrue(daily!!.says().first, daily!!.says().first.startsWith("86°")); now = at(1, day = 9); WeatherNotice.tell(c); assertNull("nothing old stays", daily); assertNull(turn)
        now = at(14); WeatherNotice.tell(c); assertNotNull(daily); store.save(metric); store.save(emptyList(), null); WeatherNotice.tell(c); assertNull("no city", daily)
        store.save(listOf(mumbai), mumbai.id); shadowOf(notes).setNotificationsEnabled(false); WeatherNotice.tell(c); assertNull(daily); assertFalse(WeatherNotice.wanted(c)); shadowOf(notes).setNotificationsEnabled(true); assertTrue(WeatherNotice.wanted(c)); WeatherNotice.tell(c); assertNotNull(daily)
        blocked("weather"); WeatherNotice.tell(c); assertNull("turned off on Android's own page", daily); assertNull(turn); assertFalse(WeatherNotice.wanted(c))
    }
    @Test fun swipedAwayItComesBackInTheMorning() {
        known(); store.save(metric); WeatherNotice.tell(c); shadowOf(daily!!.deleteIntent).savedIntent.let { assertEquals(WeatherNotice.AWAY, it.action); assertEquals(NoticeCalls::class.java.name, it.component!!.className) }
        notes.cancelAll(); WeatherNotice.away(c); WeatherNotice.tell(c); assertNull(daily); assertEquals("looks again in the morning", at(6, 0, 1), turn); now = at(23); WeatherNotice.tell(c); assertNull(daily); now = at(6, day = 1); WeatherNotice.tell(c); assertNotNull("the next morning", daily)
        now = at(2, day = 2); notes.cancelAll(); WeatherNotice.away(c); now = at(7, day = 2); WeatherNotice.tell(c); assertNotNull("swiped away in the night, it is the same morning", daily)
    }
    @Test fun rainIsAnnouncedOnceAnHourBefore() {
        blocked("weather"); known(evening); store.save(metric.copy(rain = true)); WeatherNotice.tell(c); assertTrue("too early", posted.isEmpty()); assertEquals(at(17, 0), alarm)
        now = at(17, 0); WeatherNotice.tell(c); val n = posted.single(); assertEquals("Rain likely from 6 pm" to "80% in Mumbai, until about 9 pm", n.says()); assertEquals("gone when the rain is over", 4 * 3_600_000L, n.timeoutAfter); assertEquals(NotificationManager.IMPORTANCE_HIGH, notes.getNotificationChannel("rain").importance); assertNull(alarm)
        notes.cancelAll(); now = at(17, 30); WeatherNotice.tell(c); assertNull("once", rain); known(weather(mapOf(19..21 to 61), mapOf(19..21 to 80))); WeatherNotice.tell(c); assertNull("the same rain, an hour later", rain); assertNull(alarm)
        val next = weather(mapOf(18..20 to 61, 38..40 to 95), mapOf(18..20 to 80, 38..40 to 70)); now = at(19); known(next); WeatherNotice.tell(c); assertNull(rain); assertEquals("the next one while it still rains", at(13, 0, 1), alarm); now = at(13, 0, 1); WeatherNotice.tell(c); assertEquals("Thunderstorms likely from 2 pm", rain!!.says().first)
        store.save(Settings()); WeatherNotice.tell(c); assertNull(rain)
    }
    @Test fun nobodyIsWokenUp() {
        blocked("weather"); store.save(metric.copy(rain = true)); now = at(22); known(weather(mapOf(27..28 to 61), mapOf(27..28 to 80))); WeatherNotice.tell(c); assertNull(rain); assertNull("rain at three in the morning is over by seven", alarm)
        known(weather(mapOf(31..34 to 61), mapOf(31..34 to 80))); WeatherNotice.tell(c); assertNull("it begins at seven, too late to say", alarm); known(weather(mapOf(32..34 to 61), mapOf(32..34 to 80))); WeatherNotice.tell(c); assertEquals(at(7, 0, 1), alarm); assertNull(rain)
        now = at(7, 0, 1); WeatherNotice.tell(c); assertEquals("Rain likely from 8 am", rain!!.says().first)
    }
    @Test fun otherCitiesAndSmallChances() {
        blocked("weather"); now = at(17, 20); store.save(metric.copy(rain = true)); known(weather(mapOf(18..20 to 61), mapOf(18..20 to 40))); WeatherNotice.tell(c); assertNull("only possible", rain); assertNull(alarm); known(evening); WeatherNotice.tell(c); assertNotNull(rain); notes.cancelAll()
        store.save(listOf(mumbai, delhi), delhi.id); known(evening, delhi); WeatherNotice.tell(c); assertNull("not one after the other", rain); now = at(9, 0, 1); known(weather(mapOf(34..36 to 61), mapOf(34..36 to 80)), delhi); WeatherNotice.tell(c); assertTrue(rain!!.says().second, "Delhi" in rain!!.says().second)
    }
    @Test fun itsWeatherIsFetchedInTheBackground() = runBlocking {
        val jobs = c.getSystemService(JobScheduler::class.java); shadowOf(notes).setNotificationsEnabled(false); Widgets.keepFresh(c); Widgets.fetch(c, 0); assertEquals("nobody needs it", 0, asks); assertNull(jobs.getPendingJob(1))
        shadowOf(notes).setNotificationsEnabled(true); store.save(metric); WeatherNotice.plan(c, store.settings()); until("planned") { jobs.getPendingJob(1) != null }; text = evening; Widgets.fetch(c, 0); assertEquals(1, asks); assertEquals("Rain likely from 6 pm", daily!!.says().second); Widgets.fetch(c, 0); assertEquals("still fresh", 1, asks); now = at(15, 30); Widgets.fetch(c, 0); assertEquals(2, asks)
        // After a restart of the phone or a new version no notification is left.
        notes.cancelAll(); jobs.cancelAll(); val info = c.packageManager.queryBroadcastReceivers(Intent(Intent.ACTION_BOOT_COMPLETED).setPackage(c.packageName), 0).single(); assertEquals(NoticeCalls::class.java.name, info.activityInfo.name); NoticeCalls().onReceive(c, Intent(Intent.ACTION_BOOT_COMPLETED)); until("back") { daily != null && jobs.getPendingJob(1) != null }
    }
    @Test fun oldSettingsStillWork() {
        val s = Settings.of("""{"grey":true,"notices":false}"""); assertFalse(s.rain); assertTrue(s.grey); assertEquals(Settings(rain = true), Settings.of(Settings(rain = true).toJson())); assertEquals(Told(), store.told()); store.save(Told(5, 6, 7, 8)); assertEquals(Told(5, 6, 7, 8), store.told())
    }
    /** Every drawing as the small sign on a dark and a light bar, and as the picture of the alert. */
    @Test fun theSigns() {
        val all = Sky.entries.map { weatherIcon(it, false) } + listOf(weatherIcon(Sky.CLEAR, true)); val o = Bitmap.createBitmap(all.size * 140, 420, Bitmap.Config.ARGB_8888); val k = android.graphics.Canvas(o); k.drawColor(0xFF10394C.toInt()); k.drawRect(0f, 140f, o.width.toFloat(), 280f, android.graphics.Paint().apply { color = 0xFFF3F0E8.toInt() })
        all.forEachIndexed { i, a -> val sign = WeatherNotice.sign(a).loadDrawable(c)!!; for ((row, ink) in listOf(0 to -1, 1 to 0xFF23303A.toInt())) { sign.setTint(ink); sign.setBounds(i * 140 + 10, row * 140 + 10, i * 140 + 130, row * 140 + 130); sign.draw(k) }; k.drawBitmap(WeatherNotice.draw(a, 6, 0xFFFFF6DA.toInt(), 0xFF9AD6D8.toInt(), 0xFF14607F.toInt()), i * 140f + 7, 287f, null) }
        File("build/screens").mkdirs(); File("build/screens/notice-signs.png").outputStream().use { o.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
