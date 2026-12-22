package com.colby.garageheater.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.colby.garageheater.BuildConfig
import com.colby.garageheater.data.AppSettings
import com.colby.garageheater.data.RealHeaterApi
import com.colby.garageheater.data.ReleaseChecker
import com.colby.garageheater.util.Notifier

/**
 * Background health check: pulls one status sample from the controller and
 * polls GitHub for releases, then lets [Notifier] fire any due alerts.
 * Runs on WorkManager's schedule (min 15 min by platform policy) even when
 * the app is closed, so alerts like below-freezing still reach the user.
 */
class HeaterCheckWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = try {
        val settings = AppSettings(applicationContext)
        val status = try {
            RealHeaterApi(settings).getStatus()
        } catch (e: Exception) {
            null // controller unreachable: skip status alerts this round
        }
        val outcome = ReleaseChecker.check(BuildConfig.VERSION_NAME)
        Notifier.evaluate(applicationContext, status, outcome.latest, settings)
        Result.success()
    } catch (e: Exception) {
        Result.retry()
    }
}