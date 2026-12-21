package com.colby.garageheater.data

/** Mirrors the JSON produced by the ESP8266 firmware's /status endpoint. */
data class StatusSnapshot(
    val temp: Float,          // indoor average temperature (°F)
    val sp: Int,              // setpoint (°F)
    val hist: Int,            // hysteresis band (°F)
    val enabled: Boolean,     // heater "wants to run" flag
    val relay: Boolean,       // actual relay state
    val schedule: Boolean,    // weekly schedule enabled
    val outdoor: Float?,      // outdoor temperature (°F), null when unknown
    val humidity: Int,        // outdoor humidity (%)
    val condition: String,    // weather condition text
    val icon: String,         // weather emoji/icon
    val timeLine: String,     // e.g. "9:26 PM MST"
    val dateLine: String,     // e.g. "Wednesday July 4th, 2026"
    val zip: String,
    val location: String,
    val runtimeTodaySec: Long,
    val estMin: Int,          // estimated minutes until cycle completes (-1 = N/A)
    val rate: Float,          // short-term temperature rate (°F/min)
    val avgRate: Float,       // long-term average heating rate (°F/min)
    val rateSamples: Int,
    val shutdownRemainSec: Int // auto-shutdown countdown (0 = inactive)
)

/** Mirrors /history.json — 24h of 5-minute samples (up to 288 points). */
data class HistoryData(
    val indoor: List<Float>,
    val outdoor: List<Float?>,
    val times: List<String?>   // "HH:mm" labels, oldest first
)

/** Mirrors /runtime.json — run-time and cost tracking. */
data class RuntimeData(
    val todaySec: Long,
    val totalSec: Long,
    val todayCost: Float,
    val totalCost: Float,
    val heaterKw: Float,
    val pricePerKwh: Float,
    val hourly: List<Int>      // seconds-on per hour of today (24 entries)
)

/** Mirrors /forecast.json — next 12 hours of outdoor forecast. */
data class ForecastData(
    val temps: List<Float?>,
    val hours: List<Int>,
    val codes: List<Int>
)

/** Mirrors /weather.json. */
data class WeatherData(
    val temp: Float,
    val humidity: Int,
    val condition: String,
    val icon: String,
    val valid: Boolean,
    val updated: String
)

/** Mirrors /schedule.json — weekly schedule as per-day 24-bit masks. */
data class ScheduleData(
    val enabled: Boolean,
    val hours: List<Long>      // bit 0 = hour 0 ... bit 23 = hour 23, index 0 = Sunday
)

/** Mirrors /info.json. */
data class InfoData(
    val version: String,
    val mac: String,
    val ip: String,
    val heap: Long,
    val uptime: String
)

/** Connection lifecycle as shown in the UI. */
enum class ConnectionState { CONNECTING, CONNECTED, RECONNECTING, ERROR }