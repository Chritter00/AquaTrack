package com.chrittershomelab.aquarium.reminders

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import java.util.concurrent.TimeUnit

class ReminderScheduler(private val context: Context) {

    private val workManager: WorkManager
        get() = WorkManager.getInstance(context)

    fun ensurePeriodicSweep() {
        val sweepRequest = PeriodicWorkRequestBuilder<MaintenanceReminderWorker>(
            12,
            TimeUnit.HOURS
        ).build()

        workManager.enqueueUniquePeriodicWork(
            PERIODIC_SWEEP_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            sweepRequest
        )
    }

    fun scheduleReminder(reminder: MaintenanceReminderEntity) {
        if (!reminder.enabled) {
            cancelReminder(reminder.id)
            return
        }

        val workName = uniqueWorkName(reminder.id)
        workManager.cancelUniqueWork(workName)

        val delayMillis = (reminder.nextDueMillis - System.currentTimeMillis()).coerceAtLeast(0L)
        val request = OneTimeWorkRequestBuilder<MaintenanceReminderWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(MaintenanceReminderWorker.KEY_REMINDER_ID to reminder.id))
            .build()

        workManager.enqueueUniqueWork(
            workName,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancelReminder(reminderId: Long) {
        workManager.cancelUniqueWork(uniqueWorkName(reminderId))
        clearNotification(reminderId)
    }

    fun clearNotification(reminderId: Long) {
        ReminderNotificationHelper.clearReminderNotification(context, reminderId)
    }

    fun syncAll(reminders: List<MaintenanceReminderEntity>) {
        ensurePeriodicSweep()
        reminders.forEach { scheduleReminder(it) }
    }

    private fun uniqueWorkName(reminderId: Long): String = "aquatrack_reminder_$reminderId"

    companion object {
        private const val PERIODIC_SWEEP_WORK_NAME = "aquatrack_reminder_periodic_sweep"
    }
}
