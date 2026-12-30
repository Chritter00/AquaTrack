package com.chrittershomelab.aquarium.reminders

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.chrittershomelab.aquarium.data.local.AquaTrackDatabase
import kotlinx.coroutines.flow.firstOrNull

class MaintenanceReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = AquaTrackDatabase.getInstance(applicationContext)
        val reminderDao = db.maintenanceReminderDao()
        val tankDao = db.tankDao()
        val waterLogDao = db.waterLogDao()
        val stockDao = db.tankStockDao()
        val filtrationDao = db.tankFiltrationDao()
        val now = System.currentTimeMillis()

        val targetReminderId = inputData.getLong(KEY_REMINDER_ID, -1L)
        val isSnoozed = inputData.getBoolean(KEY_IS_SNOOZED, false)
        if (targetReminderId > 0L) {
            val reminder = reminderDao.getById(targetReminderId)
            if (reminder != null && reminder.enabled && reminder.nextDueMillis <= now) {
                val tank = tankDao.getTankById(reminder.tankId)
                val latestWaterLog = waterLogDao.observeLatestLogForTank(reminder.tankId).firstOrNull()
                val stock = stockDao.observeStockForTank(reminder.tankId).firstOrNull().orEmpty()
                val filtrations = filtrationDao.getFiltrationsForTank(reminder.tankId)
                val maxNo3 = com.chrittershomelab.aquarium.domain.TankParameterCalculator.calculate(stock).maxNitratePpm
                ReminderNotificationHelper.postDueReminderNotification(
                    context = applicationContext,
                    reminder = reminder,
                    tankName = tank?.name ?: "Aquarium",
                    latestWaterLog = latestWaterLog,
                    bypassDeduplication = isSnoozed,
                    tankGallons = tank?.gallons,
                    maxNitratePpm = maxNo3,
                    lightHoursPerDay = tank?.lightHoursPerDay?.takeIf { tank.isPlanted && it > 0f },
                    stockItems = stock,
                    filtrations = filtrations
                )
            }
            return Result.success()
        }

        val enabledReminders = reminderDao.getEnabledReminders()
        for (reminder in enabledReminders) {
            if (reminder.nextDueMillis <= now) {
                val tank = tankDao.getTankById(reminder.tankId)
                val latestWaterLog = waterLogDao.observeLatestLogForTank(reminder.tankId).firstOrNull()
                val stock = stockDao.observeStockForTank(reminder.tankId).firstOrNull().orEmpty()
                val filtrations = filtrationDao.getFiltrationsForTank(reminder.tankId)
                val maxNo3 = com.chrittershomelab.aquarium.domain.TankParameterCalculator.calculate(stock).maxNitratePpm
                ReminderNotificationHelper.postDueReminderNotification(
                    context = applicationContext,
                    reminder = reminder,
                    tankName = tank?.name ?: "Aquarium",
                    latestWaterLog = latestWaterLog,
                    tankGallons = tank?.gallons,
                    maxNitratePpm = maxNo3,
                    lightHoursPerDay = tank?.lightHoursPerDay?.takeIf { tank.isPlanted && it > 0f },
                    stockItems = stock,
                    filtrations = filtrations
                )
            }
        }
        return Result.success()
    }

    companion object {
        const val KEY_REMINDER_ID = "key_reminder_id"
        const val KEY_IS_SNOOZED = "key_is_snoozed"
    }
}
