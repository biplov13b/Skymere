package com.biplov.skymere.wallpaper

import android.app.WallpaperColors
import android.app.WallpaperInfo
import android.app.WallpaperManager
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import android.view.WindowInsets
import android.view.WindowManager
import com.biplov.skymere.data.Forecast
import com.biplov.skymere.data.Place
import com.biplov.skymere.data.Store
import com.biplov.skymere.data.Wall
import com.biplov.skymere.data.phoneUnits
import com.biplov.skymere.data.sceneOf
import com.biplov.skymere.gl.SceneDrawer
import com.biplov.skymere.scene.*
import com.biplov.skymere.widget.Widgets
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalTime
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

/** The scene as a live wallpaper. It draws only while it can be seen. */
class SkyWallpaper : WallpaperService() {
    override fun onCreateEngine(): Engine = Scene()

    /** One place where the wallpaper is shown: the home screen, the lock screen, or a preview before it is set. */
    internal inner class Scene : Engine() {
        private val main = Handler(Looper.getMainLooper()); private var look = Wallpapers.look(this@SkyWallpaper)
        val motion = SceneMotion(look.scene, look.hour()).apply { calm = true; grey = look.grey; still = resting(); hush = 1f; numbers(false, atOnce = true) }
        private val drawer = SceneDrawer(this@SkyWallpaper, motion, easy = true)
        private val minute = object : Runnable { override fun run() { ask(); numbers(); reload(); main.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000) } }

        /** The temperature leaves as the screen goes dark, so that it is gone before the lock screen comes, and it comes back once the phone has been unlocked. */
        private val lock = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { locked = i.action != Intent.ACTION_USER_PRESENT; numbers(); if (locked) drawer.redraw(100) } }
        private var locked = true
        private fun ask() { locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked }
        private var listens = false
        private fun listen(on: Boolean) {
            if (on == listens) return; listens = on
            if (on) registerReceiver(lock, IntentFilter(Intent.ACTION_USER_PRESENT).apply { addAction(Intent.ACTION_SCREEN_OFF) }, Context.RECEIVER_NOT_EXPORTED) else unregisterReceiver(lock)
        }
        /** Shows the temperature on the home screen, or in a preview of it, and never in a wallpaper that is only for the lock screen. */
        private fun numbers() { motion.numbers(look.degrees && (preview || !locked && !lockOnly), atOnce = locked); drawer.wake() }
        private var preview = false; private var lockOnly = false
        override fun onWallpaperFlagsChanged(which: Int) { lockOnly = which == WallpaperManager.FLAG_LOCK; numbers() }

        override fun onCreate(h: SurfaceHolder) { super.onCreate(h); setOffsetNotificationsEnabled(false); Wallpapers.shown += this; preview = isPreview; if (Build.VERSION.SDK_INT >= 34) lockOnly = wallpaperFlags == WallpaperManager.FLAG_LOCK; listen(look.degrees); if (!preview) Wallpapers.begin(this@SkyWallpaper) }
        override fun onSurfaceChanged(h: SurfaceHolder, format: Int, w: Int, hh: Int) {
            super.onSurfaceChanged(h, format, w, hh); size = w to hh; arrange(); drawer.surfaceChanged(h.surface, w, hh)
        }
        private var size = 0 to 0; private var told: Insets? = null
        /** The shore depends on the phone's bars, as in the app. Some phones tell about them only here. */
        override fun onApplyWindowInsets(i: WindowInsets) { if (Build.VERSION.SDK_INT < 30) return; super.onApplyWindowInsets(i); val new = Wallpapers.bars(i); if (new != told) { told = new; if (size.first > 0) { arrange(); drawer.wake() } } }
        private fun arrange() {
            val known = try { if (Build.VERSION.SDK_INT >= 30) displayContext?.getSystemService(WindowManager::class.java)?.maximumWindowMetrics?.windowInsets?.let(Wallpapers::bars) else null } catch (e: RuntimeException) { null }
            drawer.sceneLayout = SceneLayout.wallpaper(size.first, size.second, resources.displayMetrics.density, known?.takeIf { it.bottom > 0 } ?: told ?: Insets(), look.degrees)
        }
        override fun onSurfaceRedrawNeeded(h: SurfaceHolder) { super.onSurfaceRedrawNeeded(h); drawer.redraw(700) }
        override fun onSurfaceDestroyed(h: SurfaceHolder) { drawer.surfaceDestroyed(); super.onSurfaceDestroyed(h) }
        override fun onVisibilityChanged(on: Boolean) { main.removeCallbacks(minute); if (on) { ask(); numbers(); motion.leapTo(look.hour()); reload(leap = true); main.postDelayed(minute, 60_000 - System.currentTimeMillis() % 60_000) }; drawer.setActive(on) }
        override fun onDestroy() { Wallpapers.shown -= this; listen(false); main.removeCallbacks(minute); drawer.close(); super.onDestroy() }

        private val asked = AtomicInteger(); private var taken = 0
        /** Brings it up to date. It goes at once to the present hour when nobody was looking, and glides there otherwise. An update that was overtaken by a later one is left out: it may not know the latest choice. */
        fun reload(leap: Boolean = false) { val n = asked.incrementAndGet(); Widgets.scope.launch { Widgets.freshWallpaper(this@SkyWallpaper); val next = Wallpapers.look(this@SkyWallpaper); main.post { if (this@Scene in Wallpapers.shown) { if (n > taken) { taken = n; take(next, leap) } else if (leap) motion.leapTo(look.hour()) } } } }
        private fun take(next: Wallpapers.Look, leap: Boolean) {
            val was = look; val still = resting(); val hour = next.hour(); if (was.key == next.key && motion.target == hour && motion.still == still) return
            look = next; motion.still = still; motion.grey = next.grey
            if (was.key != next.key) motion.update(next.scene)
            if (was.degrees != next.degrees) { listen(next.degrees); if (size.first > 0) arrange(); numbers() }
            if (leap || was.city != next.city || abs(hour - motion.target) > 3) motion.leapTo(hour) else motion.glideTo(hour)
            drawer.wake(); if (was.grey != next.grey) notifyColorsChanged()
        }
        /** Nothing moves by itself for people who have switched animations off, or while the phone saves its battery. */
        private fun resting() = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f || getSystemService(PowerManager::class.java).isPowerSaveMode

        /** Android can colour its own menus after the wallpaper. They are those of a clear day, always the same, so that the phone does not change its colours every hour. */
        override fun onComputeColors(): WallpaperColors { val p = NOON.palette(12.0).let { if (look.grey) it.grey() else it }; val ink = { i: Int -> Color.valueOf(p.ink(i) or (0xFF shl 24)) }; return WallpaperColors(ink(1), ink(2), ink(3)) }
    }
    private companion object { val NOON = Day(List(25) { Hour(20) }, 6.0, 18.0) }
}

/** What the live wallpaper shows and whether it is in use. It has the city of the app or one of its own, and black and white is always its own. */
internal object Wallpapers {
    /** The scene to draw. [key] is the same as long as nothing but the hour has changed. */
    class Look(val scene: ScenePlace, val grey: Boolean, val degrees: Boolean, val city: Long?, val key: List<Any?>, private val forecast: Forecast?) {
        /** The hour it is in that city, or on the phone when that is not known. */
        fun hour() = (forecast?.local(Widgets.clock())?.hour ?: LocalTime.now().hour).toDouble()
    }
    val shown = CopyOnWriteArraySet<SkyWallpaper.Scene>()
    /** Replaced in tests. */
    var inUse: (Context) -> Boolean = { c -> isSet(c) { it.wallpaperInfo } || Build.VERSION.SDK_INT >= 34 && isSet(c) { it.getWallpaperInfo(WallpaperManager.FLAG_LOCK) } }
    private fun isSet(c: Context, which: (WallpaperManager) -> WallpaperInfo?) = try { which(WallpaperManager.getInstance(c))?.component == component(c) } catch (e: RuntimeException) { false }
    private fun component(c: Context) = ComponentName(c, SkyWallpaper::class.java)
    private fun store(c: Context) = Store(File(c.filesDir, "weather"))

    /** The city chosen for the wallpaper, or else the one that is open in the app. */
    fun city(s: Store): Place? = s.wallpaper()?.place ?: s.here()
    fun look(c: Context): Look {
        val s = store(c); val wall = s.wallpaper(); val p = city(s); val grey = wall?.grey ?: s.settings().grey; val degrees = wall?.degrees == true; val hot = s.settings().units(phoneUnits(c)).fahrenheit; val now = Widgets.clock()
        val f = p?.let { s.forecast(it.id) }; val today = f?.today(now)
        return Look(if (p == null) bare(Sample.greeting) else sceneOf(p, f, now, today, hot).let { if (degrees) it else bare(it) }, grey, degrees, p?.id, listOf(p, f?.fetchedAt, today, grey, degrees, hot), f)
    }
    /** The room that the status bar, the navigation bar and a cutout take, whether they are shown or not. */
    fun bars(i: WindowInsets): Insets = if (Build.VERSION.SDK_INT >= 30) i.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()).let { Insets(it.left, it.top, it.right, it.bottom) } else @Suppress("DEPRECATION") Insets(i.systemWindowInsetLeft, i.systemWindowInsetTop, i.systemWindowInsetRight, i.systemWindowInsetBottom)
    /** The scene without its bars and temperature. */
    fun bare(p: ScenePlace) = ScenePlace(p.name, p.seed, p.day, p.train, known = false, look = p.look)

    fun choose(c: Context, w: Wall) { store(c).save(w); if (inUse(c)) Widgets.freshWallpaper(c); changed() }
    fun degrees(c: Context) = store(c).wallpaper()?.degrees == true
    /** Shows the temperature on the home screen or not, and leaves everything else as it was chosen. */
    fun degrees(c: Context, on: Boolean) = store(c).let { choose(c, (it.wallpaper() ?: Wall(null, it.settings().grey)).copy(degrees = on)) }
    /** The weather or the choice has changed. */
    fun changed() { for (s in shown) s.reload() }
    /** The wallpaper has been set. From now on it keeps its colours, whatever happens in the app. */
    fun begin(c: Context) { val app = c.applicationContext; Widgets.scope.launch { val s = store(app); if (s.wallpaper() == null) s.save(Wall(null, s.settings().grey)); Widgets.keepFresh(app); Widgets.freshWallpaper(app) } }

    /** Android's own page, which shows the wallpaper and asks where to use it. False when this phone has none. */
    fun set(c: Context): Boolean = listOf(Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component(c)), Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
        .any { try { c.startActivity(it); true } catch (e: ActivityNotFoundException) { false } catch (e: SecurityException) { false } }
}
