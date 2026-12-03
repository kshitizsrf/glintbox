package com.glintbox.app.work

import android.content.Context
import androidx.core.content.edit
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.glintbox.app.util.Notifications
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.install.model.UpdateAvailability
import com.google.android.play.core.ktx.requestAppUpdateInfo
import java.util.concurrent.TimeUnit

/**
 * Once a day asks the Play Store app (on-device, no internet permission needed) whether a newer
 * Glintbox is out, and posts one notification per new version. Tapping it opens the in-app update.
 */
class UpdateCheckWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val info = runCatching { AppUpdateManagerFactory.create(applicationContext).requestAppUpdateInfo() }
            .getOrNull() ?: return Result.success()
        if (info.updateAvailability() != UpdateAvailability.UPDATE_AVAILABLE) return Result.success()

        val version = info.availableVersionCode()
        val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getInt(KEY_NOTIFIED_VERSION, 0) == version) return Result.success()
        if (Notifications.updateAvailable(applicationContext)) {
            prefs.edit { putInt(KEY_NOTIFIED_VERSION, version) }
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "glintbox_update_check"
        private const val PREFS = "update_check"
        private const val KEY_NOTIFIED_VERSION = "notified_version"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(6, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .setRequiresBatteryNotLow(true)
                        .build(),
                )
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
