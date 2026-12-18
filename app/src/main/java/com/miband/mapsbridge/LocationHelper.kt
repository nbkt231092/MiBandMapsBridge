package com.miband.mapsbridge

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import java.util.Locale
import java.util.concurrent.Executors

object LocationHelper {

    private val executor = Executors.newSingleThreadExecutor()

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun fetchCurrentAddressAsync(context: Context, onResult: (String) -> Unit) {
        if (!hasLocationPermission(context)) {
            onResult("Chưa cấp quyền vị trí")
            return
        }

        executor.execute {
            val location = getBestLastKnownLocation(context)
            if (location == null) {
                onResult("Chưa xác định được GPS")
                return@execute
            }

            val addressText = reverseGeocode(context, location.latitude, location.longitude)
            onResult(addressText)
        }
    }

    @Suppress("MissingPermission")
    private fun getBestLastKnownLocation(context: Context): Location? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )

        var best: Location? = null
        for (provider in providers) {
            try {
                if (!lm.isProviderEnabled(provider)) continue
                val loc = lm.getLastKnownLocation(provider) ?: continue
                if (best == null || loc.time > best.time) {
                    best = loc
                }
            } catch (_: Throwable) {
                // Bỏ qua provider không khả dụng
            }
        }
        return best
    }

    @Suppress("DEPRECATION")
    private fun reverseGeocode(context: Context, lat: Double, lng: Double): String {
        try {
            val geocoder = Geocoder(context, Locale("vi", "VN"))
            val results = geocoder.getFromLocation(lat, lng, 1)
            val addr = results?.firstOrNull()
            if (addr != null) {
                val parts = mutableListOf<String>()
                val street = listOfNotNull(addr.subThoroughfare, addr.thoroughfare)
                    .joinToString(" ")
                    .trim()
                if (street.isNotEmpty()) parts.add(street)
                if (!addr.subLocality.isNullOrBlank()) parts.add(addr.subLocality)
                if (!addr.subAdminArea.isNullOrBlank()) parts.add(addr.subAdminArea)

                if (parts.isNotEmpty()) {
                    return parts.distinct().take(2).joinToString(", ")
                }
                val line0 = addr.getAddressLine(0)
                if (!line0.isNullOrBlank()) {
                    return line0.split(",").take(2).joinToString(",").trim()
                }
            }
        } catch (_: Throwable) {
            // Nếu mất mạng hoặc lỗi Geocoder thì fallback sang tọa độ
        }
        return String.format(Locale.US, "%.5f, %.5f", lat, lng)
    }
}
