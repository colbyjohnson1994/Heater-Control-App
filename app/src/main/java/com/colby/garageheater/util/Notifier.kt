package com.colby.garageheater.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.colby.garageheater.MainActivity
import androidx.core.content.edit
import com.colby.garageheater.R
import com.colby.garageheater.data.AppSettings
import com.colby.garageheater.data.LatestRelease
import com.colby.garageheater.data.StatusSnapshot

/**
 * Heater alert notifications. Every alert is latched in its own prefs file so
 * the in-app polling loop and the background worker never double-post the
 * same alert; latches reset when the underlying condition clears or a new
 * heating cycle starts.
 */
object Notifier {

    private const val CHANNEL = "heater-alerts"
    private const val PREFS = "heater_alerts"

    private const val ID_FREEZE = 101
    private const val ID_SETPOINT = 102
    private const val ID_STILL_ON = 103
    private const val ID_UPDATE = 104
    private const val ID_TEST = 105

    private const val FREEZE_THRESHOLD_F = 32f
    private const val SETPOINT_MARGIN_F = 2f

    private fun manager(ctx: Context): NotificationManager =
        ctx.getSystemService(NotificationManager::class.java)!!

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL) == null) {
            val channel = NotificationChannel(
                CHANNEL,
                "Heater alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            nm.createNotificationChannel(channel)
        }
    }

    /**
     * Tap action: bring the app up (or to front) and open the tab the alert
     * is about — heater alerts go to the Dashboard, the update alert to the
     * Settings update card.
     */
    private fun navPending(ctx: Context, tab: String): PendingIntent {
        val intent = Intent(ctx, MainActivity::class.java)
        intent.putExtra(MainActivity.EXTRA_NAV_TAB, tab)
        intent.flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        return PendingIntent.getActivity(
            ctx,
            tab.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun post(ctx: Context, id: Int, title: String, body: String, navigate: String? = null) {
        ensureChannel(ctx)
        val builder = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
        if (navigate != null) {
            builder.setContentIntent(navPending(ctx, navigate))
        }
        val notification = builder.build()
        manager(ctx).notify(id, notification)
    }

    /** Lets the user prove the wiring from Settings. */
    fun postTest(ctx: Context) =
        post(ctx, ID_TEST, "Test alert", "Notifications are wired up correctly.", navigate = "dashboard")

    /**
     * Evaluate the alert conditions against the latest status/release sample
     * and fire whichever ones are due. Safe to call from anywhere, as often
     * as you like: latches dedupe.
     */
    fun evaluate(ctx: Context, status: StatusSnapshot?, release: LatestRelease?, settings: AppSettings) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val temp = status?.temp
        val sp = status?.sp
        val enabled = status?.enabled == true

        if (temp != null) {
            // Below-freezing episode: alert once on crossing, re-arm above freezing.
            val frozen = p.getBoolean("freeze", false)
            if (temp < FREEZE_THRESHOLD_F && !frozen) {
                post(
                    ctx, ID_FREEZE,
                    "Garage below freezing",
                    String.format("Indoor temp %.1f°F — the heater may struggle to keep up.", temp),
                    navigate = "dashboard"
                )
                p.edit { putBoolean("freeze", true) }
            } else if (temp > FREEZE_THRESHOLD_F && frozen) {
                p.edit { putBoolean("freeze", false) }
            }

            // Heating cycle bookkeeping: a new cycle resets its latches.
            val lastEnabled = p.getBoolean("lastEnabled", false)
            val now = System.currentTimeMillis()
            if (enabled && !lastEnabled) {
                p.edit {
                    putLong("onSince", now)
                    putBoolean("setpoint", false)
                    putBoolean("stillOn", false)
                    putBoolean("lastEnabled", true)
                }
            } else if (!enabled && lastEnabled) {
                p.edit { putBoolean("lastEnabled", false) }
            }

            if (enabled && sp != null) {
                // First time this cycle gets close to the setpoint.
                if (!p.getBoolean("setpoint", false) && temp >= sp - SETPOINT_MARGIN_F) {
                    post(
                        ctx, ID_SETPOINT,
                        "Garage at setpoint",
                        String.format("Indoor %.1f°F reached the %d°F setpoint.", temp, sp),
                        navigate = "dashboard"
                    )
                    p.edit { putBoolean("setpoint", true) }
                }
                // Left on longer than the configured reminder window.
                val onSince = p.getLong("onSince", now)
                val limitMs = settings.maxOnMinutes * 60_000L
                if (!p.getBoolean("stillOn", false) && now - onSince > limitMs) {
                    post(
                        ctx, ID_STILL_ON,
                        "Heater still on",
                        String.format(
                            "The heater has been on for more than %d minutes — remember to turn it off.",
                            settings.maxOnMinutes
                        ),
                        navigate = "dashboard"
                    )
                    p.edit { putBoolean("stillOn", true) }
                }
            }
        }

        // New release: alert once per tag.
        val notifiedTag = p.getString("notifiedTag", null)
        if (release != null && release.tag != notifiedTag) {
            post(ctx, ID_UPDATE, "Update available", "Garage Heater v${release.tag} — open Settings → App update to install.", navigate = "settings")
            p.edit { putString("notifiedTag", release.tag) }
        }
    }
}