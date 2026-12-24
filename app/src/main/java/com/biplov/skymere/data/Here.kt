package com.biplov.skymere.data

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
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
        val way = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER).firstOrNull { manager.hasProvider(it) && manager.isProviderEnabled(it) } ?: return null
        return suspendCancellableCoroutine { done ->
            val stop = CancellationSignal(); done.invokeOnCancellation { stop.cancel() }
            try { manager.getCurrentLocation(way, stop, context.mainExecutor) { if (done.isActive) done.resume(it) } } catch (e: RuntimeException) { if (done.isActive) done.resume(null) }
        }
    }

    private suspend fun address(l: Location): Address? = if (!Geocoder.isPresent()) null else suspendCancellableCoroutine { done ->
        Geocoder(context, Locale.ENGLISH).getFromLocation(Math.round(l.latitude * 100) / 100.0, Math.round(l.longitude * 100) / 100.0, 1, object : Geocoder.GeocodeListener {
            override fun onGeocode(found: MutableList<Address>) { if (done.isActive) done.resume(found.firstOrNull()) }
            override fun onError(message: String?) { if (done.isActive) done.resume(null) }
        })
    }
}
