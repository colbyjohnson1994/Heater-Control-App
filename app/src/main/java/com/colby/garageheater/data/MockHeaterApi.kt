package com.colby.garageheater.data

import kotlinx.coroutines.delay
import kotlin.math.sin
import kotlin.random.Random

/**
 * A physics-flavored simulation of the ESP8266 garage heater controller.
 *
 * It mimics the real firmware's behaviour:
 *  - indoor temperature rises at ~0.45 °F/min while the relay is on
 *  - indoor temperature drifts toward outdoor temp when off
 *  - hysteresis control around the setpoint (on below sp-hist, off above sp+hist)
 *  - weekly schedule can force the heater on/off per hour
 *  - 24 hours of 5-minute history samples, runtime/cost tracking, weather, forecast
 *
 * Time can be accelerated (settings.simSpeed) so the demo reacts quickly.
 */
class MockHeaterApi(private val settings: AppSettings) : HeaterApi {

    override val displayName = "Mock device (simulated)"

    // ---- simulator state -------------------------------------------------

    private var simNow = System.currentTimeMillis() / 1000L     // sim epoch seconds
    private var lastRealMs = System.currentTimeMillis()
    private val bootSim = simNow

    private var indoor = 41.0
    private var outdoor = 22.0
    private var humidity = 58
    private var sp = 50
    private var hist = 3
    private var manualOn = false
    private var relay = false
    private var scheduleEnabled = true
    // Mon-Fri, 6:00 through 20:00 (bits 6..20); weekend off
    private val scheduleHours = LongArray(7)
    private var shutdownAt = 0L

    private var runtimeTodaySec = 0L
    private var runtimeTotalSec = 1_284_600L // ~357 hours lifetime, pre-seeded
    private val runtimeHourly = IntArray(24)
    private var lastDay = dayOfYear(simNow)

    private val heatRatePerMin = 0.45
    private val coolK = 0.004 // exponential cooling toward outdoor per minute

    // history ring buffers (288 samples x 5 min = 24 h)
    private val histIndoor = FloatArray(288)
    private val histOutdoor = FloatArray(288)
    private val histTime = LongArray(288)
    private var histCount = 0
    private var histHead = 0
    private var nextHistorySim = 0L

    // weather / forecast
    private var weatherValid = true
    private var weatherUpdated = ""
    private var condition = "Clear"
    private var icon = "☀️"
    private var nextWeatherSim = 0L
    private val forecastTemps = FloatArray(12)
    private val forecastHours = IntArray(12)
    private val forecastCodes = IntArray(12)
    private var forecastValid = true

    private val rnd = Random(20261220L)

    init {
        // Default schedule: Mon-Fri 6:00..20:00
        for (d in 1..5) {
            var m = 0L
            for (h in 6..20) m = m or (1L shl h)
            scheduleHours[d] = m
        }
        seedHistory()
        updateWeather()
        updateForecast()
    }

    // ---- time helpers ----------------------------------------------------

    private fun dayOfYear(epochSec: Long): Int {
        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = epochSec * 1000L
        return cal.get(java.util.Calendar.DAY_OF_YEAR)
    }

    private fun hourOfDay(epochSec: Long): Int = ((epochSec / 3600) % 24).toInt()

    private fun dowOfWeek(epochSec: Long): Int {
        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = epochSec * 1000L
        return cal.get(java.util.Calendar.DAY_OF_WEEK) - 1 // 0 = Sunday
    }

    /** Advance simulated clock by (real elapsed * speed), capped so we never jump wildly. */
    private fun tick() {
        val nowMs = System.currentTimeMillis()
        val realElapsedSec = (nowMs - lastRealMs) / 1000.0
        lastRealMs = nowMs
        val dtSimMin = (realElapsedSec * settings.simSpeed) / 60.0
        if (dtSimMin <= 0) return
        simNow += (realElapsedSec * settings.simSpeed).toLong()

        // day rollover
        val day = dayOfYear(simNow)
        if (day != lastDay) {
            lastDay = day
            runtimeTodaySec = 0L
            for (i in 0..23) runtimeHourly[i] = 0
        }

        // outdoor diurnal swing + slow noise
        val hour = hourOfDay(simNow)
        val base = 24.0
        val amp = 11.0
        val diurnal = base + amp * sin((hour - 6) / 24.0 * 2.0 * Math.PI).toFloat()
        outdoor += (diurnal - outdoor) * 0.02 * dtSimMin.toFloat()
        outdoor += rnd.nextFloat().toFloat() * 0.05f - 0.025f

        // weather refresh every 15 sim minutes
        if (simNow >= nextWeatherSim) {
            updateWeather()
            updateForecast()
            nextWeatherSim = simNow + 900
        }

        // heater control with hysteresis + schedule + shutdown timer
        val scheduleWants = !scheduleEnabled ||
            (scheduleHours[dowOfWeek(simNow)] and (1L shl hour)) != 0L
        val shutdownDue = shutdownAt > 0 && simNow >= shutdownAt

        if (relay) {
            indoor += heatRatePerMin * dtSimMin.toFloat()
            if (indoor >= sp + hist || !scheduleWants || shutdownDue) {
                relay = false
                manualOn = false
                if (shutdownDue) shutdownAt = 0L
            }
        } else {
            if (scheduleWants && indoor <= sp - hist) {
                relay = true
                manualOn = true
            } else {
                indoor += (outdoor - indoor) * coolK * dtSimMin.toFloat()
            }
        }

        if (relay) {
            val secs = (dtSimMin * 60).toLong()
            runtimeTodaySec += secs
            runtimeTotalSec += secs
            runtimeHourly[hour] += secs.toInt()
        }

        // push a history sample every 5 sim minutes
        var guard = 0
        while (simNow >= nextHistorySim && guard < 400) {
            pushHistory(nextHistorySim)
            nextHistorySim += 300
            guard++
        }
        if (nextHistorySim == 0L) nextHistorySim = simNow
    }

    private fun pushHistory(t: Long) {
        histIndoor[histHead] = indoor
        histOutdoor[histHead] = outdoor
        histTime[histHead] = t
        histHead = (histHead + 1) % 288
        if (histCount < 288) histCount++
    }

    /** Backfill 24 h of plausible history so charts are full on first launch. */
    private fun seedHistory() {
        val start = simNow - 288L * 300
        var temp = 38.0
        var t = start
        // walk physics forward in 1-minute steps, recording every 5 minutes
        var step = 0
        while (t < simNow) {
            val hour = hourOfDay(t)
            val diurnal = 24.0 + 11.0 * sin((hour - 6) / 24.0 * 2.0 * Math.PI).toFloat()
            val out = diurnal + (rnd.nextFloat() - 0.5f) * 2.0f
            val wants = scheduleHours[dowOfWeek(t)] and (1L shl hour) != 0L
            if (temp >= sp + hist && wants) {
                temp += heatRatePerMin
            } else if (!wants) {
                temp += (out - temp) * coolK
            } else if (temp <= sp - hist) {
                temp += heatRatePerMin
            } else {
                temp += (out - temp) * coolK
            }
            if (step % 5 == 0) {
                histIndoor[histHead] = temp
                histOutdoor[histHead] = out
                histTime[histHead] = t
                histHead = (histHead + 1) % 288
                if (histCount < 288) histCount++
            }
            t += 60
            step++
        }
        nextHistorySim = simNow
        // pre-fill today's runtime hours so the bar chart has content
        for (h in 6..20) runtimeHourly[h] = 900
        runtimeTodaySec = 15L * 900
    }

    private fun updateWeather() {
        weatherValid = true
        condition = when {
            outdoor < 18.0 -> "Freezing"
            outdoor < 32.0 -> "Cold"
            outdoor < 55.0 -> "Clear"
            outdoor < 75.0 -> "Mild"
            else -> "Warm"
        }
        icon = when {
            outdoor < 18.0 -> "❄️"
            outdoor < 32.0 -> "🌤️"
            outdoor < 55.0 -> if (rnd.nextFloat() < 0.3f) "☁️" else "☀️"
            else -> "🌤️"
        }
        humidity = (humidity + rnd.nextInt(-3, 4)).coerceIn(20, 95)
        weatherUpdated = formatSimTime(simNow)
    }

    private fun updateForecast() {
        forecastValid = true
        for (i in 0..11) {
            val t = simNow + (i + 1) * 3600L
            val hour = hourOfDay(t)
            forecastTemps[i] = (24.0 + 11.0 * sin((hour - 6) / 24.0 * 2.0 * Math.PI)).toFloat() +
                (rnd.nextFloat() - 0.5f) * 3.0f
            forecastHours[i] = hour
            forecastCodes[i] = when {
                forecastTemps[i] < 20 -> 2
                forecastTemps[i] < 45 -> if (rnd.nextFloat() < 0.25) 3 else 1
                else -> 1
            }
        }
    }

    private fun formatSimTime(epochSec: Long): String {
        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = epochSec * 1000L
        return String.format(
            cal.timeZone, "%tI:%M %p", cal
        ) + " " + String.format(
            cal.timeZone, "%tz", cal
        )
    }

    // ---- network simulation ----------------------------------------------

    private suspend fun latency() {
        delay(40L + Random.nextLong(0, 120))
    }

    // ---- HeaterApi ---------------------------------------------------------

    override suspend fun refresh() {
        latency()
        tick()
    }

    override suspend fun getStatus(): StatusSnapshot {
        latency()
        tick()

        val estMin = if (relay) {
            val offTemp = sp + hist
            val delta = offTemp - indoor
            if (delta > 0) ((delta / heatRatePerMin)).toInt() else -1
        } else -1

        val remain = if (shutdownAt > 0) {
            val diff = shutdownAt - simNow
            if (diff > 0) diff.toInt() else 0
        } else 0

        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = simNow * 1000L
        val hour12 = cal.get(java.util.Calendar.HOUR) % 12
        val ampm = if (cal.get(java.util.Calendar.AM_PM) == 0) "AM" else "PM"
        val timeLine = String.format("%d:%02d %s", hour12, cal.get(java.util.Calendar.MINUTE), ampm)
        val cal2 = java.util.Calendar.getInstance()
        cal2.timeInMillis = simNow * 1000L
        val dayNames = arrayOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
        val monthNames = arrayOf("January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December")
        val dateLine = dayNames[cal2.get(java.util.Calendar.DAY_OF_WEEK) - 1] + " " +
            monthNames[cal2.get(java.util.Calendar.MONTH)] + " " +
            cal2.get(java.util.Calendar.DAY_OF_MONTH) + ", " +
            cal2.get(java.util.Calendar.YEAR)

        return StatusSnapshot(
            temp = indoor,
            sp = sp,
            hist = hist,
            enabled = manualOn,
            relay = relay,
            schedule = scheduleEnabled,
            outdoor = if (weatherValid) outdoor else null,
            humidity = humidity,
            condition = condition,
            icon = icon,
            timeLine = timeLine,
            dateLine = dateLine,
            zip = "83704",
            location = "Nampa, ID",
            runtimeTodaySec = runtimeTodaySec,
            estMin = estMin,
            rate = if (relay) heatRatePerMin else -(indoor - outdoor) * coolK,
            avgRate = heatRatePerMin,
            rateSamples = 12,
            shutdownRemainSec = remain
        )
    }

    override suspend fun getHistory(): HistoryData {
        latency()
        tick()
        val indoorList = ArrayList<Float>(histCount)
        val outdoorList = ArrayList<Float?>(histCount)
        val timesList = ArrayList<String?>(histCount)
        for (i in 0 until histCount) {
            val idx = (histHead - histCount + i + 288) % 288
            indoorList.add(histIndoor[idx])
            outdoorList.add(if (weatherValid || histOutdoor[idx] > -100f) histOutdoor[idx] else null)
            val t = histTime[idx]
            if (t > 100000) {
                val cal = java.util.Calendar.getInstance()
                cal.timeInMillis = t * 1000L
                timesList.add(String.format("%02d:%02d", cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE)))
            } else {
                timesList.add(null)
            }
        }
        return HistoryData(indoorList, outdoorList, timesList)
    }

    override suspend fun getRuntime(): RuntimeData {
        latency()
        tick()
        val kw = settings.heaterKw
        val price = settings.pricePerKwh
        val todayKwh = (runtimeTodaySec / 3600.0).toFloat() * kw
        val totalKwh = (runtimeTotalSec / 3600.0).toFloat() * kw
        return RuntimeData(
            todaySec = runtimeTodaySec,
            totalSec = runtimeTotalSec,
            todayCost = todayKwh * price,
            totalCost = totalKwh * price,
            heaterKw = kw,
            pricePerKwh = price,
            hourly = runtimeHourly.toList()
        )
    }

    override suspend fun getForecast(): ForecastData {
        latency()
        tick()
        return ForecastData(
            temps = if (forecastValid) forecastTemps.map { it } else List(12) { null },
            hours = forecastHours.toList(),
            codes = forecastCodes.toList()
        )
    }

    override suspend fun getWeather(): WeatherData {
        latency()
        tick()
        return WeatherData(outdoor, humidity, condition, icon, weatherValid, weatherUpdated)
    }

    override suspend fun getSchedule(): ScheduleData {
        latency()
        return ScheduleData(scheduleEnabled, scheduleHours.toList())
    }

    override suspend fun getInfo(): InfoData {
        latency()
        val upSec = simNow - bootSim
        val d = upSec / 86400
        val h = (upSec % 86400) / 3600
        val m = (upSec % 3600) / 60
        return InfoData(
            version = "mock-1.0.0",
            mac = "MOCK:CAFE:123456",
            ip = settings.host.ifBlank { "127.0.0.1" },
            heap = 24000 + rnd.nextInt(0, 12000),
            uptime = "${d}d ${h}h ${m}m"
        )
    }

    override suspend fun toggle(): StatusSnapshot {
        latency()
        manualOn = !manualOn
        if (!manualOn) {
            relay = false
        } else {
            relay = indoor < sp + hist
        }
        tick()
        return getStatus()
    }

    override suspend fun setSetpoint(sp: Int, hist: Int?): StatusSnapshot {
        latency()
        this.sp = sp.coerceIn(35, 80)
        if (hist != null) this.hist = hist.coerceIn(1, 10)
        tick()
        return getStatus()
    }

    override suspend fun setSchedule(enabled: Boolean, hours: List<Long>): Boolean {
        latency()
        scheduleEnabled = enabled
        if (hours.size == 7) {
            for (d in 0..6) scheduleHours[d] = hours[d]
        }
        tick()
        return true
    }

    override suspend fun setCost(heaterKw: Float, pricePerKwh: Float): Boolean {
        latency()
        return true // cost values live in AppSettings for the mock
    }

    override suspend fun setShutdown(minutes: Int): Boolean {
        latency()
        if (minutes <= 0) {
            shutdownAt = 0L
        } else {
            shutdownAt = simNow + minutes * 60L
        }
        tick()
        return true
    }

    override suspend fun refreshWeather(): Boolean {
        latency()
        updateWeather()
        updateForecast()
        return true
    }

    override suspend fun reboot(): Boolean {
        latency()
        // simulate a brief reboot: reset transient state, keep config-ish state
        relay = false
        manualOn = false
        indoor = 41.0
        return true
    }

    override suspend fun backupJson(): String {
        latency()
        return buildString {
            append("{\"ssid\":\"MockWiFi\",\"HeatSP\":").append(sp)
            append(",\"HeatHist\":").append(hist)
            append(",\"HeatStatus\":").append(manualOn)
            append(",\"scheduleEnabled\":").append(scheduleEnabled)
            append(",\"latitude\":43.5945,\"longitude\":-116.5609")
            append(",\"zipCode\":\"83704\",\"locationName\":\"Nampa, ID\"")
            append(",\"mqttBroker\":\"\",\"mqttPort\":1883,\"mqttTopic\":\"garage/heater\",\"mqttEnabled\":false}")
        }
    }

}