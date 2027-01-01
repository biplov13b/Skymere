package com.biplov.skymere.data

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.coroutines.resume

/** Where the phone is, to about a kilometre and only when the user allows it. */
class Here(private val context: Context) {
    /** Null when not allowed, switched off or too slow. */
    suspend fun place(): Place? {
        val at = withTimeoutOrNull(8000) { locate() } ?: return null; val a = withTimeoutOrNull(5000) { address(at) }
        if (a == null) return null; val name = a.locality ?: a.subAdminArea ?: a.adminArea ?: return null
        return unnamed(name, a.adminArea.orEmpty(), a.countryName.orEmpty(), at.latitude, at.longitude)
    }

    @SuppressLint("MissingPermission")
    private suspend fun locate(): Location? {
        if (context.checkSelfPermission(ACCESS_COARSE_LOCATION) != PERMISSION_GRANTED) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val ways = if (Build.VERSION.SDK_INT >= 31) listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER) else listOf(LocationManager.NETWORK_PROVIDER)
        val way = ways.firstOrNull { it in manager.allProviders && manager.isProviderEnabled(it) } ?: return null
        if (Build.VERSION.SDK_INT >= 30) return suspendCancellableCoroutine { done ->
            val stop = CancellationSignal(); done.invokeOnCancellation { stop.cancel() }
            try { manager.getCurrentLocation(way, stop, context.mainExecutor) { if (done.isActive) done.resume(it) } } catch (e: RuntimeException) { if (done.isActive) done.resume(null) }
        }
        // Android 10 and older have no getCurrentLocation: one update from the same provider does the same job.
        return suspendCancellableCoroutine { done ->
            val look = object : LocationListener {
                override fun onLocationChanged(l: Location) { manager.removeUpdates(this); if (done.isActive) done.resume(l) }
                @Deprecated("Deprecated in Java") override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
                override fun onProviderEnabled(p: String) {}
                override fun onProviderDisabled(p: String) {}
            }
            done.invokeOnCancellation { manager.removeUpdates(look) }
            try { @Suppress("DEPRECATION") manager.requestSingleUpdate(way, look, Looper.getMainLooper()) } catch (e: RuntimeException) { if (done.isActive) done.resume(null) }
        }
    }

    private suspend fun address(l: Location): Address? {
        if (!Geocoder.isPresent()) return null
        val lat = Math.round(l.latitude * 100) / 100.0; val lon = Math.round(l.longitude * 100) / 100.0
        if (Build.VERSION.SDK_INT >= 33) return suspendCancellableCoroutine { done ->
            Geocoder(context, Locale.ENGLISH).getFromLocation(lat, lon, 1, object : Geocoder.GeocodeListener {
                override fun onGeocode(found: MutableList<Address>) { if (done.isActive) done.resume(found.firstOrNull()) }
                override fun onError(message: String?) { if (done.isActive) done.resume(null) }
            })
        }
        // Android 12 and older only have a call that blocks. It gets a thread of its own, so that nobody waits for it longer than they want to.
        return suspendCancellableCoroutine { done -> thread { val found = try { @Suppress("DEPRECATION") Geocoder(context, Locale.ENGLISH).getFromLocation(lat, lon, 1)?.firstOrNull() } catch (e: Exception) { null }; if (done.isActive) done.resume(found) } }
    }
}
