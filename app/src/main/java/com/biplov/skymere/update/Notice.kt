package com.biplov.skymere.update

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.biplov.skymere.BuildConfig
import com.biplov.skymere.MainActivity
import com.biplov.skymere.R
import com.biplov.skymere.data.Settings
import com.biplov.skymere.data.Store
import com.biplov.skymere.ui.plain
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.concurrent.thread

/** What is known about new versions between starts of the app. [told] and [notified] are the versions the app and a notification have pointed out, and [asked] is whether notifications have been asked for. */
data class Known(val checkedAt: Long = 0, val release: String? = null, val skipped: String? = null, val told: String? = null, val notified: String? = null, val asked: Boolean = false)

/** Keeps [Known] in a file. The app writes it, and so does the daily look while the app is closed, so a change always starts from what the file says. */
class Memory(private val file: File) {
    fun read(): Known = synchronized(LOCK) { try { of(JSONObject(file.readText())) } catch (e: IOException) { Known() } catch (e: JSONException) { Known() } }
    private fun of(o: JSONObject) = Known(o.optLong("checkedAt"), o.opt("release") as? String, o.opt("skipped") as? String, o.opt("told") as? String, o.opt("notified") as? String, o.optBoolean("asked"))
    fun change(how: (Known) -> Known): Known = synchronized(LOCK) { how(read()).also { k ->
        try { file.parentFile?.mkdirs(); val part = File(file.path + ".part"); part.writeText(JSONObject().put("checkedAt", k.checkedAt).put("release", k.release).put("skipped", k.skipped).put("told", k.told).put("notified", k.notified).put("asked", k.asked).toString())
            Files.move(part.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE) } catch (e: IOException) { println("Could not save ${file.name}: $e") } } }
    private companion object { val LOCK = Any() }
}

/** Tells about a new version with a notification, once for each, also while the app is closed. */
object Notice {
    /** In the intent that opens the app to fetch the new version. */
    const val FETCH = "fetch"
    internal const val CHANNEL = "updates"; private const val ID = 1; private const val JOB = 3; private const val DAY = 24 * 3_600_000L
    /** True while the app is on the screen. It then says itself what is new. */
    @Volatile var front = false
    /** Replaced in tests. */
    internal var web: Web = GitHub()
    private fun manager(c: Context) = c.getSystemService(NotificationManager::class.java)
    private fun memory(c: Context) = Memory(File(c.filesDir, "update.json"))
    /** Whether Android lets the app show notifications. */
    fun allowed(c: Context) = manager(c).areNotificationsEnabled()

    /** Has the daily look done in the background, or no longer. */
    fun plan(c: Context, s: Settings) {
        val jobs = c.getSystemService(JobScheduler::class.java); if (!s.updates || !s.notices || !allowed(c)) return jobs.cancel(JOB)
        if (jobs.getPendingJob(JOB) == null) jobs.schedule(JobInfo.Builder(JOB, ComponentName(c, UpdateJob::class.java)).setPeriodic(DAY).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build())
    }
    /** One look. GitHub is asked only when the app has not done that in the last hours. */
    fun look(c: Context, now: Long = System.currentTimeMillis()) {
        val s = Store(File(c.filesDir, "weather")).settings(); if (front || !s.updates || !s.notices || !allowed(c)) return
        val memory = memory(c); var k = memory.read()
        if (now - k.checkedAt !in 0 until DAY / 2) try { val a = web.read("https://api.github.com/repos/${BuildConfig.REPO}/releases/latest"); if (a.code != 200) return; Release.of(a.text); k = memory.change { it.copy(checkedAt = now, release = a.text) } } catch (e: IOException) { return } catch (e: JSONException) { return }
        val r = try { k.release?.let(Release::of) } catch (e: JSONException) { null } ?: return
        if (!Release.newer(r.version, BuildConfig.VERSION_NAME) || r.version in setOf(k.skipped, k.told, k.notified) || front) return
        memory.change { it.copy(notified = r.version) }; show(c, r)
    }
    private fun show(c: Context, r: Release) {
        manager(c).createNotificationChannel(NotificationChannel(CHANNEL, "New versions", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "When there is a newer Skymere" })
        fun app(code: Int, fetch: Boolean) = PendingIntent.getActivity(c, code, Intent(c, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(FETCH, fetch), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val skip = PendingIntent.getBroadcast(c, 2, Intent(c, SkipVersion::class.java).putExtra(SkipVersion.VERSION, r.version), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val news = plain(r.notes).lines().filter { it.isNotBlank() }; val first = news.firstOrNull { it.startsWith("• ") } ?: news.firstOrNull() ?: "Tap to see what is new"
        manager(c).notify(ID, Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_notice).setColor(0xFF14607F.toInt()).setContentTitle("Skymere ${r.version} is here").setContentText(first.removePrefix("• "))
            .setStyle(Notification.BigTextStyle().bigText(news.take(5).joinToString("\n").ifEmpty { first })).setContentIntent(app(0, false)).setAutoCancel(true)
            .addAction(Notification.Action.Builder(null, "Download", app(1, true)).build()).addAction(Notification.Action.Builder(null, "Skip this version", skip).build()).build())
    }
    fun clear(c: Context) = manager(c).cancel(ID)
    internal fun skip(c: Context, version: String) { memory(c).change { it.copy(skipped = version) }; clear(c) }
}

/** The daily look for a new version while the app is closed. */
class UpdateJob : JobService() {
    private val running = CopyOnWriteArraySet<Int>()
    override fun onStartJob(p: JobParameters): Boolean { running += p.jobId; thread(name = "updates") { try { Notice.look(applicationContext) } finally { if (running.remove(p.jobId)) jobFinished(p, false) } }; return true }
    override fun onStopJob(p: JobParameters): Boolean { running -= p.jobId; return false }
}

/** "Skip this version" in the notification. */
class SkipVersion : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { val version = i.getStringExtra(VERSION) ?: return; val done = goAsync(); thread(name = "skip") { try { Notice.skip(c.applicationContext, version) } finally { done?.finish() } } }
    companion object { const val VERSION = "version" }
}
