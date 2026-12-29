package com.example.playback

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SpeedTelemetrySnapshot(
    val speedKmh: Float? = null,
    val isListening: Boolean = false,
    val hasGpsPermission: Boolean = false,
    val statusLabel: String = "Time-of-Day Fallback"
)

/**
 * Offline GPS speed monitor using Android LocationManager.GPS_PROVIDER.
 * Polls passively (15s / 50m) ONLY while music playback is active and falls back
 * gracefully to time-of-day weighting if location permission is absent or signal drops in tunnels.
 */
class CarSpeedMonitor(private val context: Context) {

    private val locationManager: LocationManager? =
        runCatching { context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager }.getOrNull()

    private val _snapshot = MutableStateFlow(
        SpeedTelemetrySnapshot(hasGpsPermission = hasLocationPermission())
    )
    val snapshot: StateFlow<SpeedTelemetrySnapshot> = _snapshot.asStateFlow()

    @Volatile
    var latestSpeedKmh: Float? = null
        private set

    private var registered = false

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val kmh = if (location.hasSpeed()) {
                (location.speed * 3.6f).coerceIn(0f, 260f)
            } else {
                null
            }
            latestSpeedKmh = kmh
            _snapshot.value = SpeedTelemetrySnapshot(
                speedKmh = kmh,
                isListening = registered,
                hasGpsPermission = true,
                statusLabel = kmh?.let { "GPS Active (${it.toInt()} km/h)" } ?: "GPS Locked (Idle)"
            )
        }

        @Deprecated("Deprecated in API 29")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

        override fun onProviderEnabled(provider: String) = Unit

        override fun onProviderDisabled(provider: String) {
            latestSpeedKmh = null
            _snapshot.value = _snapshot.value.copy(
                speedKmh = null,
                statusLabel = "GPS Disabled • Time-of-Day Fallback"
            )
        }
    }

    fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun setPlaybackActive(isPlaying: Boolean) {
        if (!isPlaying) {
            stopListening()
            return
        }
        if (registered) return
        val perm = hasLocationPermission()
        val lm = locationManager
        if (!perm || lm == null) {
            _snapshot.value = SpeedTelemetrySnapshot(
                speedKmh = null,
                isListening = false,
                hasGpsPermission = perm,
                statusLabel = if (!perm) "Time-of-Day Fallback (No GPS Permission)" else "Time-of-Day Fallback"
            )
            return
        }

        val gpsEnabled = runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
        if (!gpsEnabled) {
            _snapshot.value = SpeedTelemetrySnapshot(
                speedKmh = null,
                isListening = false,
                hasGpsPermission = true,
                statusLabel = "GPS Off • Time-of-Day Fallback"
            )
            return
        }

        runCatching {
            lm.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                MIN_POLL_TIME_MS,
                MIN_POLL_DISTANCE_M,
                listener,
                Looper.getMainLooper()
            )
            registered = true
            _snapshot.value = _snapshot.value.copy(
                isListening = true,
                hasGpsPermission = true,
                statusLabel = latestSpeedKmh?.let { "GPS Active (${it.toInt()} km/h)" } ?: "GPS Polling (Passive)"
            )
        }.onFailure {
            registered = false
            _snapshot.value = SpeedTelemetrySnapshot(
                speedKmh = null,
                isListening = false,
                hasGpsPermission = perm,
                statusLabel = "Time-of-Day Fallback"
            )
        }
    }

    fun stopListening() {
        if (registered) {
            runCatching { locationManager?.removeUpdates(listener) }
            registered = false
        }
        _snapshot.value = _snapshot.value.copy(
            isListening = false,
            hasGpsPermission = hasLocationPermission(),
            statusLabel = if (hasLocationPermission()) "Standby (Paused)" else "Time-of-Day Fallback"
        )
    }

    companion object {
        const val MIN_POLL_TIME_MS = 15_000L
        const val MIN_POLL_DISTANCE_M = 50f
    }
}
