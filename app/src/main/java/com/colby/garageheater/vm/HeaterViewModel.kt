package com.colby.garageheater.vm

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.colby.garageheater.data.AppSettings
import com.colby.garageheater.data.ConnectionState
import com.colby.garageheater.data.ForecastData
import com.colby.garageheater.data.HistoryData
import com.colby.garageheater.data.HeaterApi
import com.colby.garageheater.data.HeaterApiException
import com.colby.garageheater.data.InfoData
import com.colby.garageheater.BuildConfig
import com.colby.garageheater.data.RealHeaterApi
import com.colby.garageheater.data.RuntimeData
import com.colby.garageheater.data.ScheduleData
import com.colby.garageheater.data.StatusSnapshot
import com.colby.garageheater.data.WeatherData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * Owns the connection to the heater, polls for status and for new GitHub
 * releases, and exposes everything the UI needs as state flows.
 */
class HeaterViewModel(app: Application, private val settings: AppSettings) :
    AndroidViewModel(app) {

    private var api: HeaterApi = RealHeaterApi(settings)

    private val _status = MutableStateFlow<StatusSnapshot?>(null)
    val status: StateFlow<StatusSnapshot?> = _status.asStateFlow()

    private val _history = MutableStateFlow<HistoryData?>(null)
    val history: StateFlow<HistoryData?> = _history.asStateFlow()

    private val _runtime = MutableStateFlow<RuntimeData?>(null)
    val runtime: StateFlow<RuntimeData?> = _runtime.asStateFlow()

    private val _forecast = MutableStateFlow<ForecastData?>(null)
    val forecast: StateFlow<ForecastData?> = _forecast.asStateFlow()

    private val _weather = MutableStateFlow<WeatherData?>(null)
    val weather: StateFlow<WeatherData?> = _weather.asStateFlow()

    private val _schedule = MutableStateFlow<ScheduleData?>(null)
    val schedule: StateFlow<ScheduleData?> = _schedule.asStateFlow()

    private val _info = MutableStateFlow<InfoData?>(null)
    val info: StateFlow<InfoData?> = _info.asStateFlow()

    private val _connection = MutableStateFlow(ConnectionState.CONNECTING)
    val connection: StateFlow<ConnectionState> = _connection.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    /** Transient user-facing feedback (shown as a snackbar, then cleared). */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() { _message.value = null }

    /** Bumped whenever connection settings change; restarts the polling loop. */
    private val apiGeneration = MutableStateFlow(0)

    private var pollCount = 0

    init {
        startPolling()
        checkForUpdates()
    }

    private fun startPolling() {
        val gen = apiGeneration.value
        viewModelScope.launch {
            _connection.value = ConnectionState.CONNECTING
            try {
                api.refresh()
                _connection.value = ConnectionState.CONNECTED
                _lastError.value = null
            } catch (e: HeaterApiException) {
                _connection.value = ConnectionState.ERROR
                _lastError.value = e.message
            }
            while (true) {
                delay(settings.pollIntervalSec * 1000L)
                if (apiGeneration.value != gen) break // settings changed -> new loop takes over
                try {
                    _status.value = api.getStatus()
                    // Slower-cadence data every 5th poll
                    if ((pollCount++ % 5) == 0) {
                        _history.value = api.getHistory()
                        _runtime.value = api.getRuntime()
                        _forecast.value = api.getForecast()
                        _weather.value = api.getWeather()
                        _schedule.value = api.getSchedule()
                        _info.value = api.getInfo()
                    }
                    _connection.value = ConnectionState.CONNECTED
                    _lastError.value = null
                } catch (e: HeaterApiException) {
                    _connection.value =
                        if (_status.value == null) ConnectionState.ERROR else ConnectionState.RECONNECTING
                    _lastError.value = e.message
                }
            }
        }
    }

    /** Call after the user edits connection/cost settings. */
    fun onSettingsChanged() {
        api = RealHeaterApi(settings)
        apiGeneration.value += 1
        startPolling()
    }

    fun manualRefresh() {
        viewModelScope.launch {
            try {
                _status.value = api.getStatus()
                _history.value = api.getHistory()
                _runtime.value = api.getRuntime()
                _forecast.value = api.getForecast()
                _weather.value = api.getWeather()
                _schedule.value = api.getSchedule()
                _info.value = api.getInfo()
                _connection.value = ConnectionState.CONNECTED
                _lastError.value = null
            } catch (e: HeaterApiException) {
                _connection.value = ConnectionState.ERROR
                _lastError.value = e.message
            }
        }
    }

    // ---- commands ----------------------------------------------------------

    fun toggleHeater() {
        viewModelScope.launch {
            try {
                val s = api.toggle()
                _status.value = s
                // Report the flag the user just toggled, not the relay: the relay is
                // recomputed by the control loop and lags the toggle by a poll or two.
                // The firmware's own web UI keys its power button off `enabled` too.
                _message.value = if (s.enabled) "Heater ON" else "Heater OFF"
            } catch (e: HeaterApiException) {
                _message.value = e.message ?: "Command failed"
            }
        }
    }

    fun applySetpoint(sp: Int, hist: Int) {
        viewModelScope.launch {
            try {
                val s = api.setSetpoint(sp, hist)
                _status.value = s
                _message.value = "Setpoint ${s.sp}°F applied"
            } catch (e: HeaterApiException) {
                _message.value = e.message ?: "Command failed"
            }
        }
    }

    fun applySchedule(enabled: Boolean, hours: List<Long>) {
        viewModelScope.launch {
            try {
                api.setSchedule(enabled, hours)
                _schedule.value = api.getSchedule()
                _message.value = "Schedule saved"
            } catch (e: HeaterApiException) {
                _message.value = e.message ?: "Command failed"
            }
        }
    }

    fun applyCost(kw: Float, price: Float) {
        viewModelScope.launch {
            try {
                api.setCost(kw, price)
                _runtime.value = api.getRuntime()
                _message.value = "Cost settings saved"
            } catch (e: HeaterApiException) {
                _message.value = e.message ?: "Command failed"
            }
        }
    }

    fun setShutdown(minutes: Int) {
        viewModelScope.launch {
            try {
                api.setShutdown(minutes)
                _status.value = api.getStatus()
                _message.value = if (minutes <= 0) "Auto-shutdown cancelled" else "Auto-shutdown in $minutes min"
            } catch (e: HeaterApiException) {
                _message.value = e.message ?: "Command failed"
            }
        }
    }

    fun refreshWeather() {
        viewModelScope.launch {
            try {
                api.refreshWeather()
                _weather.value = api.getWeather()
                _message.value = "Weather refreshed"
            } catch (e: HeaterApiException) {
                _message.value = e.message ?: "Command failed"
            }
        }
    }

    fun rebootController() {
        viewModelScope.launch {
            try {
                api.reboot()
                delay(3000)
                manualRefresh()
                _message.value = "Controller rebooted"
            } catch (e: HeaterApiException) {
                _message.value = e.message ?: "Command failed"
            }
        }
    }

    fun fetchBackup(onReady: (String) -> Unit, onFailure: (String) -> Unit = {}) {
        viewModelScope.launch {
            try {
                onReady(api.backupJson())
            } catch (e: HeaterApiException) {
                onFailure(e.message ?: "Backup failed")
            }
        }
    }

    // ---- GitHub release update check ---------------------------------------

    /** Newest GitHub release newer than the installed version, if any. */
    private val _latestRelease = MutableStateFlow<LatestRelease?>(null)
    val latestRelease: StateFlow<LatestRelease?> = _latestRelease.asStateFlow()

    /** True once a GitHub check has completed successfully. */
    private val _releaseChecked = MutableStateFlow(false)
    val releaseChecked: StateFlow<Boolean> = _releaseChecked.asStateFlow()

    private val updateClient = OkHttpClient()

    /**
     * Polls GitHub for the newest release of this repo (public, so no auth).
     * Android never installs silently: the Settings screen turns a detected
     * update into a download plus a user-confirmed install prompt.
     */
    fun checkForUpdates() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val url = "https://api.github.com/repos/colbyjohnson1994/Heater-Control-App/releases/latest".toHttpUrlOrNull() ?: return@launch
                val resp = updateClient.newCall(
                    Request.Builder().url(url).header("Accept", "application/vnd.github+json").build()
                ).execute()
                resp.use { r ->
                    if (!r.isSuccessful) return@use
                    val json = JSONObject(r.body?.string() ?: "")
                    val tag = json.optString("tag_name").removePrefix("v")
                    var apkUrl: String? = null
                    val assets = json.optJSONArray("assets")
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val a = assets.optJSONObject(i) ?: continue
                            if (a.optString("name").endsWith(".apk")) {
                                apkUrl = a.optString("browser_download_url")
                            }
                        }
                    }
                    if (apkUrl != null && isNewer(tag, BuildConfig.VERSION_NAME)) {
                        _latestRelease.value = LatestRelease(tag, apkUrl)
                        _message.value = "Update available (v$tag) — Settings → Update to install"
                    } else {
                        _latestRelease.value = null
                    }
                    _releaseChecked.value = true
                }
            } catch (e: Exception) {
                // Offline or rate-limited: stay quiet; Settings can retry manually.
            }
        }
    }

    /** Dot-separated semver compare; non-digit noise in segments is ignored. */
    private fun isNewer(candidate: String, installed: String): Boolean {
        val c = candidate.split('.').mapNotNull { it.filter { ch -> ch.isDigit() }.toIntOrNull() }
        val i = installed.split('.').mapNotNull { it.filter { ch -> ch.isDigit() }.toIntOrNull() }
        for (k in 0 until maxOf(c.size, i.size)) {
            val a = c.getOrElse(k) { 0 }
            val b = i.getOrElse(k) { 0 }
            if (a != b) return a > b
        }
        return false
    }
}

/** A GitHub release we can install from: tag label and APK download URL. */
data class LatestRelease(val tag: String, val apkUrl: String)