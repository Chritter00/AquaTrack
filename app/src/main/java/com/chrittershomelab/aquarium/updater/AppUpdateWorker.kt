package com.chrittershomelab.aquarium.updater

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.chrittershomelab.aquarium.AquaTrackApp

class AppUpdateWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AquaTrackApp ?: return Result.failure()
        val manager = app.container.appUpdateManager
        if (!manager.preferences.isAutoCheckEnabled()) {
            return Result.success()
        }

        val checkResult = manager.checkForUpdates(userInitiated = false)
        return checkResult.fold(
            onSuccess = { newRelease ->
                if (newRelease != null &&
                    !newRelease.apkDownloadUrl.isNullOrBlank() &&
                    newRelease.tagName != manager.preferences.getDismissedTag()
                ) {
                    AppUpdateNotificationHelper.postUpdateAvailableNotification(
                        context = applicationContext,
                        release = newRelease,
                        preferences = manager.preferences
                    )
                }
                Result.success()
            },
            onFailure = {
                Result.retry()
            }
        )
    }
}
