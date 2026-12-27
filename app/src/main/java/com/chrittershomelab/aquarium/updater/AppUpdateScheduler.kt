package com.chrittershomelab.aquarium.updater

import android.content.Context
import androidx.work.WorkManager

class AppUpdateScheduler(private val context: Context) {

    private val workManager: WorkManager
        get() = WorkManager.getInstance(context)

    fun cancelPeriodicCheck() {
        workManager.cancelUniqueWork(PERIODIC_UPDATE_CHECK_WORK_NAME)
    }

    companion object {
        const val PERIODIC_UPDATE_CHECK_WORK_NAME = "aquatrack_github_update_check_24h"
    }
}
