package com.colby.garageheater.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Talks to the ESP8266 firmware's HTTP API.
 *
 * Endpoints used (all behind cookie-session auth, like the firmware web UI):
 *   POST /login (user, pass)  -> Set-Cookie: session=<token>
 *   GET  /status /history.json /runtime.json /forecast.json /weather
 *   GET  /schedule.json /info.json /backup.json
 *   GET  /toggle /setpoint?sp=&hist= /cost?kw=&price= /shutdown?min=|cancel=1
 *   GET  /weather/refresh /reboot
 *   POST /schedule.json (plain JSON body)
 */
class RealHeaterApi(private val settings: AppSettings) : HeaterApi {

    override val displayName = "ESP8266 controller"

    // Redirects stay OFF on purpose: the firmware answers auth and session-miss
    // with 302 + Location. Following them hides the Set-Cookie header (we only
    // ever see the final page) and leaks pooled connections, so we read 302s ourselves.
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

    /** Serializes logins so concurrent polls don't race each other. */
    private val loginMutex = Mutex()

    /** Session cookie value obtained from /login. */
    private var sessionToken: String? = null

    /** Origin pinned after following a reverse-proxy scheme upgrade (http -> https). */
    private var resolvedBase: String? = null

    /** Host the pin above was resolved for; any settings change clears it. */
    private var resolvedFor: String? = null

    private fun baseUrl(): String {
        val host = settings.host.trim()
        if (host.isEmpty()) throw HeaterApiException("No controller host configured")
        // A pinned scheme upgrade only applies to the host it was resolved for.
        if (host != resolvedFor) {
            resolvedFor = host
            resolvedBase = null
        }
        return resolvedBase ?: if (host.startsWith("http://") || host.startsWith("https://")) host
        else "http://$host"
    }

    private fun buildRequest(path: String, method: String = "GET", body: okhttp3.RequestBody? = null): Request {
        val builder = Request.Builder().url(baseUrl() + path)
        sessionToken?.let { builder.addHeader("Cookie", "session=$it") }
        return if (body != null) builder.post(body).build() else builder.get().build()
    }

    /** Execute a request, logging in first (or again) if the session is missing or stale. */
    private suspend fun exchange(
        path: String,
        method: String = "GET",
        body: okhttp3.RequestBody? = null,
        requireSession: Boolean = true
    ): Response {
        if (requireSession) ensureLogin()
        var resp = doExecute(buildRequest(path, method, body))
        // A reverse proxy in front of the controller (e.g. Caddy) answers plain HTTP
        // with a 308/301 upgrade to HTTPS. Follow it once by pinning the origin the
        // Location header names, then retry. The firmware's own 302s stay unfollowed.
        if (resp.code == 308 || resp.code == 301) {
            if (pinSchemeUpgrade(resp)) {
                resp.close()
                resp = doExecute(buildRequest(path, method, body))
            }
        }
        // Session expired or the firmware rebooted (it clears its token): re-auth and retry once.
        // Closing a stale response discards its body — blocking I/O, so stay off the main thread.
        if (requireSession && resp.code in 300..399) {
            return withContext(Dispatchers.IO) {
                resp.close()
                ensureLogin(force = true)
                doExecute(buildRequest(path, method, body))
            }
        }
        return resp
    }

    /**
     * Remember the origin a permanent redirect points at (typically the HTTPS twin of
     * the configured host) so later requests go there directly instead of bouncing
     * through the proxy's redirect on every call.
     */
    private fun pinSchemeUpgrade(resp: Response): Boolean {
        val url = resp.header("Location")?.toHttpUrlOrNull() ?: return false
        resolvedBase = "${url.scheme}://${url.host}"
        return true
    }

    private suspend fun doExecute(request: Request): Response = withContext(Dispatchers.IO) {
        try {
            client.newCall(request).execute()
        } catch (e: Exception) {
            throw HeaterApiException("Cannot reach controller: ${e.message}", e)
        }
    }

    /** Log in at most once at a time, and only when we actually need to. */
    private suspend fun ensureLogin(force: Boolean = false) {
        loginMutex.withLock {
            if (force || sessionToken == null) login()
        }
    }

    private suspend fun getJson(path: String): JSONObject {
        val resp = exchange(path)
        // Reading the body is blocking socket I/O: never do it on the main thread.
        return withContext(Dispatchers.IO) {
            resp.use { r ->
                if (!r.isSuccessful) {
                    if (r.code == 302 || r.code == 301) throw HeaterApiException("Not logged in — check user/password in Settings")
                    throw HeaterApiException("HTTP ${r.code} from $path")
                }
                val text = r.body?.string() ?: throw HeaterApiException("Empty response from $path")
                try {
                    JSONObject(text)
                } catch (e: Exception) {
                    throw HeaterApiException("Bad JSON from $path: ${e.message}", e)
                }
            }
        }
    }

    private suspend fun getRaw(path: String): String {
        val resp = exchange(path)
        return withContext(Dispatchers.IO) {
            resp.use { r ->
                if (!r.isSuccessful) throw HeaterApiException("HTTP ${r.code} from $path")
                r.body?.string() ?: ""
            }
        }
    }

    override suspend fun refresh() {
        getJson("/info.json")
    }

    override suspend fun getStatus(): StatusSnapshot {
        val j = getJson("/status")
        return StatusSnapshot(
            temp = j.optDouble("temp", 0.0).toFloat(),
            sp = j.optInt("sp", 0),
            hist = j.optInt("hist", 0),
            enabled = j.optBoolean("enabled", false),
            relay = j.optBoolean("relay", false),
            schedule = j.optBoolean("schedule", false),
            outdoor = if (j.isNull("outdoor")) null else j.optDouble("outdoor", 0.0).toFloat(),
            humidity = j.optInt("humidity", 0),
            condition = j.optString("condition", ""),
            icon = j.optString("icon", ""),
            // The firmware's web UI joins time+date with an HTML <br>; strip it for plain text.
            timeLine = j.optString("time", "").replace("<br>", " "),
            dateLine = "",
            zip = j.optString("zip", ""),
            location = j.optString("location", ""),
            runtimeTodaySec = j.optLong("runtimeToday", 0),
            estMin = j.optInt("estMin", -1),
            rate = j.optDouble("rate", 0.0).toFloat(),
            avgRate = j.optDouble("avgRate", 0.0).toFloat(),
            rateSamples = j.optInt("rateSamples", 0),
            shutdownRemainSec = j.optInt("shutdownRemain", 0)
        )
    }

    private fun floats(j: JSONObject, key: String): List<Float> {
        val arr = j.optJSONArray(key) ?: return emptyList()
        return (0 until arr.length()).map { arr.optDouble(it, 0.0).toFloat() }
    }

    private fun nullableFloats(j: JSONObject, key: String): List<Float?> {
        val arr = j.optJSONArray(key) ?: return emptyList()
        return (0 until arr.length()).map {
            if (arr.isNull(it)) null else arr.optDouble(it, 0.0).toFloat()
        }
    }

    private fun ints(j: JSONObject, key: String): List<Int> {
        val arr = j.optJSONArray(key) ?: return emptyList()
        return (0 until arr.length()).map { arr.optInt(it, 0) }
    }

    private fun nullableStrings(j: JSONObject, key: String): List<String?> {
        val arr = j.optJSONArray(key) ?: return emptyList()
        return (0 until arr.length()).map {
            if (arr.isNull(it)) null else arr.optString(it, "")
        }
    }

    override suspend fun getHistory(): HistoryData {
        val j = getJson("/history.json")
        val indoor = (0 until (j.optJSONArray("indoor")?.length() ?: 0)).map {
            j.optJSONArray("indoor")!!.optDouble(it, 0.0).toFloat()
        }
        return HistoryData(indoor, nullableFloats(j, "outdoor"), nullableStrings(j, "times"))
    }

    override suspend fun getRuntime(): RuntimeData {
        val j = getJson("/runtime.json")
        return RuntimeData(
            todaySec = j.optLong("today", 0),
            totalSec = j.optLong("total", 0),
            todayCost = j.optDouble("todayCost", 0.0).toFloat(),
            totalCost = j.optDouble("totalCost", 0.0).toFloat(),
            heaterKw = j.optDouble("heaterKW", 0.0).toFloat(),
            pricePerKwh = j.optDouble("priceKWh", 0.0).toFloat(),
            hourly = ints(j, "hourly")
        )
    }

    override suspend fun getForecast(): ForecastData {
        val j = getJson("/forecast.json")
        return ForecastData(nullableFloats(j, "temps"), ints(j, "hours"), ints(j, "codes"))
    }

    override suspend fun getWeather(): WeatherData {
        val j = getJson("/weather")
        return WeatherData(
            temp = j.optDouble("temp", 0.0).toFloat(),
            humidity = j.optInt("humidity", 0),
            condition = j.optString("condition", ""),
            icon = j.optString("icon", ""),
            valid = j.optBoolean("valid", false),
            updated = j.optString("updated", "")
        )
    }

    override suspend fun getSchedule(): ScheduleData {
        val j = getJson("/schedule.json")
        val arr = j.optJSONArray("hours") ?: JSONArray()
        val hours = (0 until arr.length()).map { arr.optLong(it, 0L) }
        return ScheduleData(j.optBoolean("enabled", false), hours)
    }

    override suspend fun getInfo(): InfoData {
        val j = getJson("/info.json")
        return InfoData(
            version = j.optString("version", "?"),
            mac = j.optString("mac", "?"),
            ip = j.optString("ip", "?"),
            heap = j.optLong("heap", 0),
            uptime = j.optString("uptime", "?")
        )
    }

    override suspend fun toggle(): StatusSnapshot {
        getRaw("/toggle")
        return getStatus()
    }

    override suspend fun setSetpoint(sp: Int, hist: Int?): StatusSnapshot {
        val q = StringBuilder("sp=").append(sp.coerceIn(35, 80))
        if (hist != null) q.append("&hist=").append(hist.coerceIn(1, 10))
        getRaw("/setpoint?$q")
        return getStatus()
    }

    override suspend fun setSchedule(enabled: Boolean, hours: List<Long>): Boolean {
        val obj = JSONObject()
        obj.put("enabled", enabled)
        val arr = JSONArray()
        for (h in hours.take(7)) arr.put(h)
        obj.put("hours", arr)
        val body = obj.toString().toRequestBody("application/json".toMediaType())
        val resp = exchange("/schedule.json", "POST", body)
        resp.use { r ->
            if (!r.isSuccessful) throw HeaterApiException("HTTP ${r.code} setting schedule")
        }
        return true
    }

    override suspend fun setCost(heaterKw: Float, pricePerKwh: Float): Boolean {
        getRaw("/cost?kw=$heaterKw&price=$pricePerKwh")
        return true
    }

    override suspend fun setShutdown(minutes: Int): Boolean {
        if (minutes <= 0) getRaw("/shutdown?cancel=1")
        else getRaw("/shutdown?min=${minutes.coerceIn(1, 480)}")
        return true
    }

    override suspend fun refreshWeather(): Boolean {
        getRaw("/weather/refresh")
        return true
    }

    override suspend fun reboot(): Boolean {
        getRaw("/reboot")
        return true
    }

    override suspend fun backupJson(): String = getRaw("/backup.json")

    /**
     * Log in against the firmware. Throws [HeaterApiException] on failure.
     * Called automatically before the first real-API request if no session yet.
     */
    private suspend fun login() {
        val form = FormBody.Builder()
            .add("user", settings.user.trim())
            .add("pass", settings.pass)
            .build()
        // The firmware answers 302 + Set-Cookie on success and 302 to /login?err=1
        // on failure. Redirects are not followed, so the 302 and its cookie are visible
        // here (proxy scheme upgrades are pinned first, see exchange()).
        val resp = exchange("/login", "POST", form, requireSession = false)
        resp.use { r ->
            val token = (r.header("Set-Cookie") ?: "")
                .substringAfter("session=", "")
                .substringBefore(";")
                .trim()
            if (token.isNotEmpty()) {
                sessionToken = token
                return
            }
            throw HeaterApiException("Login rejected (HTTP ${r.code}) — check user/password in Settings")
        }
    }
}