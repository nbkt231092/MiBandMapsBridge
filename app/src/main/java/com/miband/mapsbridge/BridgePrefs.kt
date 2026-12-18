package com.miband.mapsbridge

import android.content.Context

class BridgePrefs(context: Context) {
    private val prefs = context.getSharedPreferences("miband_maps_bridge_prefs", Context.MODE_PRIVATE)

    var isEnabled: Boolean
        get() = prefs.getBoolean("enabled", true)
        set(value) = prefs.edit().putBoolean("enabled", value).apply()

    var useArrows: Boolean
        get() = prefs.getBoolean("use_arrows", true)
        set(value) = prefs.edit().putBoolean("use_arrows", value).apply()

    var stripAccents: Boolean
        get() = prefs.getBoolean("strip_accents", false)
        set(value) = prefs.edit().putBoolean("strip_accents", value).apply()

    var alert500m: Boolean
        get() = prefs.getBoolean("alert_500m", true)
        set(value) = prefs.edit().putBoolean("alert_500m", value).apply()

    var alert200m: Boolean
        get() = prefs.getBoolean("alert_200m", true)
        set(value) = prefs.edit().putBoolean("alert_200m", value).apply()

    var alert50m: Boolean
        get() = prefs.getBoolean("alert_50m", true)
        set(value) = prefs.edit().putBoolean("alert_50m", value).apply()

    var periodicLocationEnabled: Boolean
        get() = prefs.getBoolean("periodic_location_10m", true)
        set(value) = prefs.edit().putBoolean("periodic_location_10m", value).apply()

    fun getThresholds(): List<Int> {
        val list = mutableListOf<Int>()
        if (alert500m) list.add(500)
        if (alert200m) list.add(200)
        if (alert50m) list.add(50)
        return list.sortedDescending()
    }
}
