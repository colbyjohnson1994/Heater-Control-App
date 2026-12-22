package com.colby.garageheater.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/** A GitHub release we can install from: tag label and APK download URL. */
data class LatestRelease(val tag: String, val apkUrl: String)

/** Outcome of a GitHub release poll: did the check succeed, and is anything newer? */
data class ReleaseCheckOutcome(val checked: Boolean, val latest: LatestRelease?)

/**
 * Polls GitHub's public releases/latest endpoint (no auth needed) and
 * reports anything newer than the installed version. Blocking by design:
 * callers run it on an IO/worker dispatcher.
 */
object ReleaseChecker {

    private const val REPO = "colbyjohnson1994/Heater-Control-App"
    private val client = OkHttpClient()

    fun check(installedVersion: String): ReleaseCheckOutcome {
        val url = "https://api.github.com/repos/$REPO/releases/latest".toHttpUrlOrNull()
            ?: return ReleaseCheckOutcome(false, null)
        try {
            val resp = client.newCall(
                Request.Builder().url(url).header("Accept", "application/vnd.github+json").build()
            ).execute()
            resp.use { r ->
                if (!r.isSuccessful) return ReleaseCheckOutcome(false, null)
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
                if (apkUrl != null && isNewer(tag, installedVersion)) {
                    return ReleaseCheckOutcome(true, LatestRelease(tag, apkUrl))
                }
                return ReleaseCheckOutcome(true, null)
            }
        } catch (e: Exception) {
            // Offline or rate-limited: report "not checked" and stay quiet.
            return ReleaseCheckOutcome(false, null)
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