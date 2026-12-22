package com.colby.garageheater.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persistent app settings (SharedPreferences).
 * Everything is local to the device; nothing is uploaded anywhere.
 */
class AppSettings(context: Context) {

    private val prefs = context.getSharedPreferences("garage_heater", Context.MODE_PRIVATE)

    var mockEnabled: Boolean
        get() = prefs.getBoolean("mock_enabled", true)
        set(value) { prefs.edit { putBoolean("mock_enabled", value) } }

    var host: String
        get() = prefs.getString("host", "192.168.1.100") ?: "192.168.1.100"
        set(value) { prefs.edit { putString("host", value) } }

    var user: String
        get() = prefs.getString("user", "admin") ?: "admin"
        set(value) { prefs.edit { putString("user", value) } }

    var pass: String
        get() = prefs.getString("pass", "") ?: ""
        set(value) { prefs.edit { putString("pass", value) } }

    /** Simulation speed multiplier for the mock device (1 = real time). */
    var simSpeed: Int
        get() = prefs.getInt("sim_speed", 1)
        set(value) { prefs.edit { putInt("sim_speed", value) } }

    var pollIntervalSec: Int
        get() = prefs.getInt("poll_interval_sec", 3)
        set(value) { prefs.edit { putInt("poll_interval_sec", value.coerceIn(1, 60)) } }

    var heaterKw: Float
        get() = prefs.getFloat("heater_kw", 5.0f)
        set(value) { prefs.edit { putFloat("heater_kw", value) } }

    var pricePerKwh: Float
        get() = prefs.getFloat("price_per_kwh", 0.12f)
        set(value) { prefs.edit { putFloat("price_per_kwh", value) } }

    /**
     * User-chosen accent color as an ARGB int; default is the app's
     * heater orange. Exposed as a flow so the theme recomposes live
     * when the user picks a new color in Settings.
     */
    private val _accentColor = MutableStateFlow(prefs.getInt("accent_color", 0xFFEF6C00.toInt()))
    val accentColorFlow: StateFlow<Int> = _accentColor.asStateFlow()

    var accentColor: Int
        get() = _accentColor.value
        set(value) {
            _accentColor.value = value
            prefs.edit { putInt("accent_color", value) }
        }

    companion object {
        val SIM_SPEED_CHOICES = intArrayOf(1, 60, 600, 3600)
        val SIM_SPEED_LABELS = arrayOf("1× (real time)", "60×", "600×", "3600× (1 hr/sec)")
    }
}