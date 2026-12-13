package com.bmindfull.app.triggers

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.util.Consumer
import com.bmindfull.core.triggers.GeoFix
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executor
import kotlin.coroutines.resume

object LocationSource {
    private fun granted(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun providers(manager: LocationManager) =
        listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).filter {
            runCatching { manager.isProviderEnabled(it) }.getOrDefault(false)
        }

    private fun Location.toFix() = GeoFix(latitude, longitude, if (hasAccuracy()) accuracy else 0f)

    /** Location updates roughly every minute or 25 m; emits nothing while permission is missing. */
    fun fixes(context: Context): Flow<GeoFix> = callbackFlow {
        if (!granted(context)) { close(); return@callbackFlow }
        val manager = context.getSystemService(LocationManager::class.java)
        val listener = LocationListener { trySend(it.toFix()) }
        try {
            for (provider in providers(manager)) {
                manager.getLastKnownLocation(provider)?.let { trySend(it.toFix()) }
                manager.requestLocationUpdates(provider, 60_000L, 25f, listener, Looper.getMainLooper())
            }
        } catch (_: SecurityException) {
            close()
        }
        awaitClose { manager.removeUpdates(listener) }
    }

    /** One fresh reading, for "use my current location". Null if unavailable. */
    suspend fun current(context: Context): GeoFix? {
        if (!granted(context)) return null
        val manager = context.getSystemService(LocationManager::class.java)
        val provider = providers(manager).firstOrNull() ?: return null
        val executor = Executor { it.run() }
        val noCancel: androidx.core.os.CancellationSignal? = null
        return withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine { cont ->
                try {
                    LocationManagerCompat.getCurrentLocation(manager, provider, noCancel, executor, Consumer<Location?> { cont.resume(it?.toFix()) })
                } catch (_: SecurityException) {
                    cont.resume(null)
                }
            }
        } ?: manager.getLastKnownLocation(provider)?.toFix()
    }
}
