package com.colby.garageheater.data

/** Raised when the controller cannot be reached or rejects a request. */
class HeaterApiException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Transport-agnostic heater controller API.
 *
 * Implementations:
 *  - [MockHeaterApi]  — 100% simulated device (default; no hardware needed)
 *  - [RealHeaterApi]  — talks to the ESP8266 firmware over its web API
 */
interface HeaterApi {
    val displayName: String

    suspend fun refresh()

    suspend fun getStatus(): StatusSnapshot
    suspend fun getHistory(): HistoryData
    suspend fun getRuntime(): RuntimeData
    suspend fun getForecast(): ForecastData
    suspend fun getWeather(): WeatherData
    suspend fun getSchedule(): ScheduleData
    suspend fun getInfo(): InfoData

    suspend fun toggle(): StatusSnapshot
    suspend fun setSetpoint(sp: Int, hist: Int?): StatusSnapshot
    suspend fun setSchedule(enabled: Boolean, hours: List<Long>): Boolean
    suspend fun setCost(heaterKw: Float, pricePerKwh: Float): Boolean
    /** minutes > 0 sets an auto-shutdown timer; 0 cancels it. */
    suspend fun setShutdown(minutes: Int): Boolean
    suspend fun refreshWeather(): Boolean
    suspend fun reboot(): Boolean
    suspend fun backupJson(): String
}