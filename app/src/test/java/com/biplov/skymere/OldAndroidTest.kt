package com.biplov.skymere

import android.app.Application
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Insets
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.WindowInsets
import android.widget.ImageView
import com.biplov.skymere.data.FAMOUS
import com.biplov.skymere.data.Here
import com.biplov.skymere.data.Place
import com.biplov.skymere.data.Store
import com.biplov.skymere.update.Install
import com.biplov.skymere.wallpaper.Wallpapers
import com.biplov.skymere.widget.LargeWidget
import com.biplov.skymere.widget.SmallWidget
import com.biplov.skymere.widget.Widgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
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
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** What Android 10 and 11 do in another way: widgets, signatures, the phone's bars and the name of a place. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [29, 30], qualifiers = PHONE)
class OldAndroidTest {
    private val c: Application get() = RuntimeEnvironment.getApplication(); private val m get() = AppWidgetManager.getInstance(c); private val store get() = Store(File(c.filesDir, "weather"))
    private var now = NOW
    @Before fun start() {
        shadowOf(c.getSystemService(android.app.NotificationManager::class.java)).setNotificationsEnabled(false); Widgets.painterFor = { BookPainter() }; Widgets.clock = { now }
        for (k in listOf(LargeWidget::class.java, SmallWidget::class.java)) shadowOf(m).addInstalledProvider(AppWidgetProviderInfo().apply { provider = ComponentName(c, k) })
    }
    @After fun end() { Widgets.forget(c, setOf(1, 2)); runBlocking { Widgets.rest() } }

    /** A home screen of that time tells the narrowest and the widest shape, and refuses a widget that asks for anything it does not know. */
    private fun show(id: Int, small: Boolean, wide: Int, high: Int, wideTurned: Int, highTurned: Int) {
        val p = FAMOUS[0].place; shadowOf(m).addBoundWidget(id, AppWidgetProviderInfo().apply { provider = ComponentName(c, if (small) SmallWidget::class.java else LargeWidget::class.java) })
        m.updateAppWidgetOptions(id, Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, wide); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, high); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, wideTurned); putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, highTurned) })
        store.widgets { it + (id to p) }; store.save(p.id, read("mumbai"), NOW); runBlocking { Widgets.draw(c, listOf(id)) }
    }
    private fun <T : View> part(id: Int, view: Int): T = shadowOf(m).getViewFor(id).findViewById(view)

    @Test fun bothWidgetsAreShown() {
        show(1, false, 203, 338, 411, 183); show(2, true, 276, 102, 554, 51)
        for (id in 1..2) { assertNotNull("a picture in widget $id", part<ImageView>(id, R.id.still).drawable); assertEquals("the refresh button of widget $id", 255, part<ImageView>(id, R.id.refresh_face).imageAlpha) }
        assertTrue("it says what it shows", shadowOf(m).getViewFor(1).contentDescription.startsWith("Mumbai"))
    }
    /** Nothing comes before midnight, so that button is pale. */
    @Test fun aButtonWithNowhereToGoIsPale() {
        now = NOW - 12 * 3_600_000L; show(1, false, 203, 338, 411, 183)
        assertEquals(89, part<ImageView>(1, R.id.back_face).imageAlpha); assertEquals(255, part<ImageView>(1, R.id.next_face).imageAlpha)
    }
    /** The home screen changes to the other shape by itself, without the app. */
    @Test fun aTurnedPhoneShowsTheOtherShape() {
        show(1, false, 203, 338, 411, 183); assertEquals(View.GONE, part<View>(1, R.id.half).visibility)
        RuntimeEnvironment.setQualifiers(SIDE); shadowOf(m).reconstructWidgetViewAsIfPhoneWasRotated(1); assertEquals(View.VISIBLE, part<View>(1, R.id.half).visibility)
    }

    /** Android 10 gives no signature of a file, and so no update, unless it is asked for the old kind as well. */
    @Suppress("DEPRECATION") @Test fun asksForTheSignature() {
        assertTrue(Install.signer and PackageManager.GET_SIGNING_CERTIFICATES != 0); assertEquals(Build.VERSION.SDK_INT < 30, Install.signer and PackageManager.GET_SIGNATURES != 0)
    }

    /** The wallpaper's shore depends on them. They count even while they are hidden. */
    @Suppress("DEPRECATION") @Test fun knowsThePhonesBars() {
        val i = WindowInsets.Builder().setStableInsets(Insets.of(0, 118, 0, 63)).build(); assertEquals(com.biplov.skymere.scene.Insets(0, 118, 0, 63), Wallpapers.bars(i))
    }

    /** Stands in for the phone's list of addresses, which may take its time. */
    @Implements(Geocoder::class) class Finder {
        @Implementation fun getFromLocation(lat: Double, lon: Double, most: Int): List<Address> { wait?.await(12, TimeUnit.SECONDS); return listOf(Address(Locale.ENGLISH).apply { locality = "Pune"; adminArea = "Maharashtra"; countryName = "India" }) }
        companion object { var wait: CountDownLatch? = null; @JvmStatic @Implementation fun isPresent() = true }
    }
    private fun here(): Place? = runBlocking {
        shadowOf(c).grantPermissions(android.Manifest.permission.ACCESS_COARSE_LOCATION); val l = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager; shadowOf(l).setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)
        val found = async(Dispatchers.Default) { Here(c).place() }
        while (!found.isCompleted) { shadowOf(l).simulateLocation(Location(LocationManager.NETWORK_PROVIDER).apply { latitude = 18.52; longitude = 73.86; time = System.currentTimeMillis(); elapsedRealtimeNanos = android.os.SystemClock.elapsedRealtimeNanos() }); shadowOf(Looper.getMainLooper()).idle(); delay(20) }
        found.await()
    }
    @Config(shadows = [Finder::class]) @Test fun findsTheCityOfThePhone() { Finder.wait = null; assertEquals("Pune", here()?.name) }
    /** The search for a name cannot be stopped there, but nobody has to wait for it. */
    @Config(sdk = [30], shadows = [Finder::class]) @Test fun doesNotWaitForeverForAName() {
        val never = CountDownLatch(1); Finder.wait = never; val began = System.nanoTime()
        try { assertNull(here()); assertTrue("gave up after five seconds", (System.nanoTime() - began) / 1e9 < 8) } finally { never.countDown(); Finder.wait = null }
    }
}
