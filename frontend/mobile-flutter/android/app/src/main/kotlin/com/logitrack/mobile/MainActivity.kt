package com.logitrack.mobile

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private var pending: MethodChannel.Result? = null
    private var listener: LocationListener? = null
    private val manager: LocationManager
        get() = getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val timeout = Runnable { finishLocation(error = "location_timeout") }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "com.logitrack.mobile/location")
            .setMethodCallHandler { call, result ->
                if (call.method != "currentPosition") {
                    result.notImplemented()
                } else if (pending != null) {
                    result.error("location_busy", "Une demande GPS est déjà en cours.", null)
                } else {
                    pending = result
                    if (hasLocationPermission()) {
                        requestPosition()
                    } else {
                        requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION), LOCATION_PERMISSION)
                    }
                }
            }
    }

    private fun hasLocationPermission() =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == LOCATION_PERMISSION && pending != null) {
            if (hasLocationPermission()) requestPosition() else finishLocation(error = "location_denied")
        }
    }

    @Suppress("MissingPermission")
    private fun requestPosition() {
        try {
            val fine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val providers = manager.getProviders(true)
            val provider = when {
                fine && providers.contains(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                providers.contains(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                else -> null
            }
            if (provider == null) {
                finishLocation(error = "location_disabled")
                return
            }
            val updates = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    val age = SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos
                    if (age in 0..30_000_000_000L) finishLocation(location = location)
                }
                override fun onProviderDisabled(provider: String) { finishLocation(error = "location_disabled") }
                override fun onProviderEnabled(provider: String) {}
                @Deprecated("Required for older Android versions")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            }
            listener = updates
            manager.requestLocationUpdates(provider, 0L, 0f, updates, Looper.getMainLooper())
            handler.postDelayed(timeout, 20_000L)
        } catch (_: SecurityException) {
            finishLocation(error = "location_denied")
        } catch (_: Exception) {
            finishLocation(error = "location_unavailable")
        }
    }

    private fun finishLocation(location: Location? = null, error: String? = null) {
        handler.removeCallbacks(timeout)
        listener?.let { try { manager.removeUpdates(it) } catch (_: SecurityException) {} }
        listener = null
        val result = pending ?: return
        pending = null
        if (location != null) {
            result.success(mapOf("latitude" to location.latitude, "longitude" to location.longitude,
                "measuredAtMillis" to location.time))
        } else {
            result.error(error ?: "location_unavailable", "Position indisponible.", null)
        }
    }

    override fun onDestroy() {
        if (pending != null) finishLocation(error = "location_unavailable")
        super.onDestroy()
    }

    companion object { private const val LOCATION_PERMISSION = 4102 }
}
