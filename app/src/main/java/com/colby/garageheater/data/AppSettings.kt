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

    var host: String
        get() = prefs.getString("host", "192.168.1.100") ?: "192.168.1.100"
        set(value) { prefs.edit { putString("host", value) } }

    var user: String
        get() = prefs.getString("user", "admin") ?: "admin"
        set(value) { prefs.edit { putString("user", value) } }

    var pass: String
        get() = prefs.getString("pass", "") ?: ""
        set(value) { prefs.edit { putString("pass", value) } }

    var pollIntervalSec: Int
        get() = prefs.getInt("poll_interval_sec", 3)
        set(value) { prefs.edit { putInt("poll_interval_sec", value.coerceIn(1, 60)) } }

    var heaterKw: Float
        get() = prefs.getFloat("heater_kw", 5.0f)
        set(value) { prefs.edit { putFloat("heater_kw", value) } }

    var pricePerKwh: Float
        get() = prefs.getFloat("price_per_kwh", 0.12f)
        set(value) { prefs.edit { putFloat("price_per_kwh", value) } }

    /** How long the heater may run before we nag to turn it off (minutes). */
    var maxOnMinutes: Int
        get() = prefs.getInt("max_on_minutes", 120)
        set(value) { prefs.edit { putInt("max_on_minutes", value.coerceIn(5, 480)) } }

    /** Background health-check cadence in minutes (WorkManager floor is 15). */
    var bgCheckMinutes: Int
        get() = prefs.getInt("bg_check_minutes", 15)
        set(value) { prefs.edit { putInt("bg_check_minutes", value.coerceIn(15, 720)) } }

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

    /**
     * When on, the accent setting is ignored and the theme follows the
     * phone's Material You palette (Android 12+); on older devices it falls
     * back to the chosen accent so nothing breaks.
     */
    private val _systemAccent = MutableStateFlow(prefs.getBoolean("system_accent", false))
    val systemAccentFlow: StateFlow<Boolean> = _systemAccent.asStateFlow()

    var systemAccent: Boolean
        get() = _systemAccent.value
        set(value) {
            _systemAccent.value = value
            prefs.edit { putBoolean("system_accent", value) }
        }

}