package com.chrittershomelab.aquarium.reminders

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.chrittershomelab.aquarium.data.local.AquaTrackDatabase

class MaintenanceReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = AquaTrackDatabase.getInstance(applicationContext)
        val reminderDao = db.maintenanceReminderDao()
        val tankDao = db.tankDao()
        val now = System.currentTimeMillis()

        val targetReminderId = inputData.getLong(KEY_REMINDER_ID, -1L)
        if (targetReminderId > 0L) {
            val reminder = reminderDao.getById(targetReminderId)
            if (reminder != null && reminder.enabled && reminder.nextDueMillis <= now) {
                val tankName = tankDao.getTankById(reminder.tankId)?.name ?: "Aquarium"
                ReminderNotificationHelper.postDueReminderNotification(
                    context = applicationContext,
                    reminder = reminder,
                    tankName = tankName
                )
            }
            return Result.success()
        }

        val enabledReminders = reminderDao.getEnabledReminders()
        for (reminder in enabledReminders) {
            if (reminder.nextDueMillis <= now) {
                val tankName = tankDao.getTankById(reminder.tankId)?.name ?: "Aquarium"
                ReminderNotificationHelper.postDueReminderNotification(
                    context = applicationContext,
                    reminder = reminder,
                    tankName = tankName
                )
            }
        }
        return Result.success()
    }

    companion object {
        const val KEY_REMINDER_ID = "key_reminder_id"
    }
}
