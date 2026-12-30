package com.chrittershomelab.aquarium.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.chrittershomelab.aquarium.AquaTrackApp
import com.chrittershomelab.aquarium.domain.model.ReminderType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val reminderId = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        val appContext = context.applicationContext

        when (action) {
            ACTION_MARK_COMPLETE -> {
                if (reminderId <= 0L) {
                    if (notificationId >= 0) {
                        NotificationManagerCompat.from(appContext).cancel(notificationId)
                    }
                    return
                }
                ReminderNotificationHelper.clearReminderNotification(appContext, reminderId)
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val app = appContext as? AquaTrackApp
                        app?.container?.repository?.markReminderCompleteWithUndo(reminderId)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            ACTION_SNOOZE_15M -> {
                scheduleSnooze(
                    context = appContext,
                    reminderId = reminderId,
                    notificationId = notificationId,
                    delayMinutes = SNOOZE_15M_DELAY_MINUTES
                )
            }

            ACTION_SNOOZE_1H -> {
                scheduleSnooze(
                    context = appContext,
                    reminderId = reminderId,
                    notificationId = notificationId,
                    delayMinutes = SNOOZE_1H_DELAY_MINUTES
                )
            }

            ACTION_ADVANCE_STEP -> {
                val typeName = intent.getStringExtra(EXTRA_REMINDER_TYPE) ?: return
                val type = runCatching { ReminderType.valueOf(typeName) }.getOrNull() ?: return
                val nextStep = intent.getIntExtra(EXTRA_NEXT_STEP, 2).coerceIn(1, 4)
                val targetPct = intent.getIntExtra(EXTRA_TARGET_PCT, 35)
                val title = intent.getStringExtra(EXTRA_TITLE) ?: type.displayName
                val tankId = intent.getLongExtra(EXTRA_TANK_ID, 1L)
                val isTest = intent.getBooleanExtra(EXTRA_IS_TEST, false)
                val drainedGallons = if (intent.hasExtra(EXTRA_DRAINED_GALLONS)) {
                    intent.getDoubleExtra(EXTRA_DRAINED_GALLONS, 0.0).takeIf { it > 0.0 }
                } else {
                    null
                }
                val no3Scaled = intent.getBooleanExtra(EXTRA_NO3_SCALED, false)

                GuidedMaintenanceStepStore.setStepIndex(appContext, reminderId, (nextStep - 1).coerceIn(0, 3))

                if (notificationId >= 0) {
                    ReminderNotificationHelper.updateProgressNotification(
                        context = appContext,
                        reminderId = reminderId,
                        notificationId = notificationId,
                        type = type,
                        title = title,
                        tankId = tankId,
                        step = nextStep,
                        targetPct = targetPct,
                        isTest = isTest,
                        drainedGallons = drainedGallons,
                        no3Scaled = no3Scaled
                    )
                }
            }
        }
    }

    private fun scheduleSnooze(
        context: Context,
        reminderId: Long,
        notificationId: Int,
        delayMinutes: Long
    ) {
        if (reminderId <= 0L) {
            if (notificationId >= 0) {
                NotificationManagerCompat.from(context).cancel(notificationId)
            }
            return
        }
        ReminderNotificationHelper.dismissReminderNotification(context, reminderId)
        val snoozeRequest = OneTimeWorkRequestBuilder<MaintenanceReminderWorker>()
            .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
            .setInputData(
                workDataOf(
                    MaintenanceReminderWorker.KEY_REMINDER_ID to reminderId,
                    MaintenanceReminderWorker.KEY_IS_SNOOZED to true
                )
            )
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            snoozeWorkName(reminderId),
            ExistingWorkPolicy.REPLACE,
            snoozeRequest
        )
    }

    companion object {
        const val ACTION_MARK_COMPLETE = "com.chrittershomelab.aquarium.ACTION_MARK_COMPLETE"
        const val ACTION_SNOOZE_15M = "com.chrittershomelab.aquarium.ACTION_SNOOZE_15M"
        const val ACTION_SNOOZE_1H = "com.chrittershomelab.aquarium.ACTION_SNOOZE_1H"
        const val ACTION_ADVANCE_STEP = "com.chrittershomelab.aquarium.ACTION_ADVANCE_STEP"
        const val EXTRA_REMINDER_ID = "extra_reminder_id"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_REMINDER_TYPE = "extra_reminder_type"
        const val EXTRA_NEXT_STEP = "extra_next_step"
        const val EXTRA_TARGET_PCT = "extra_target_pct"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_TANK_ID = "extra_tank_id"
        const val EXTRA_IS_TEST = "extra_is_test"
        const val EXTRA_DRAINED_GALLONS = "extra_drained_gallons"
        const val EXTRA_NO3_SCALED = "extra_no3_scaled"
        private const val SNOOZE_15M_DELAY_MINUTES = 15L
        private const val SNOOZE_1H_DELAY_MINUTES = 60L

        private fun snoozeWorkName(reminderId: Long): String = "aquatrack_reminder_snooze_$reminderId"
    }
}
