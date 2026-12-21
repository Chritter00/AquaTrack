package com.chrittershomelab.aquarium.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.chrittershomelab.aquarium.MainActivity
import com.chrittershomelab.aquarium.R
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity

object ReminderNotificationHelper {

    const val CHANNEL_ID = "aquatrack_maintenance_channel"
    const val EXTRA_START_TAB = "extra_start_tab"
    const val EXTRA_TANK_ID = "extra_tank_id"
    const val TAB_REMINDERS = "reminders"

    private const val PREFS_NAME = "aquatrack_reminder_prefs"
    private const val KEY_PREFIX_LAST_NOTIFIED_DUE = "notified_due_"

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            "Aquarium Maintenance",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Offline local reminders for water changes, filter care, dosing, and trimming."
        }
        manager.createNotificationChannel(channel)
    }

    fun postDueReminderNotification(
        context: Context,
        reminder: MaintenanceReminderEntity,
        tankName: String
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prefKey = "$KEY_PREFIX_LAST_NOTIFIED_DUE${reminder.id}"
        val alreadyNotifiedDueMillis = prefs.getLong(prefKey, Long.MIN_VALUE)
        if (alreadyNotifiedDueMillis == reminder.nextDueMillis) {
            return
        }

        ensureChannel(context)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_START_TAB, TAB_REMINDERS)
            putExtra(EXTRA_TANK_ID, reminder.tankId)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            reminder.id.toInt(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("${reminder.type.displayName} Due")
            .setContentText("$tankName • ${reminder.title}")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("${reminder.title} for $tankName (every ${reminder.intervalDays}d). Open AquaTrack to mark complete.")
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId(reminder.id), notification)
        prefs.edit().putLong(prefKey, reminder.nextDueMillis).apply()
    }

    fun clearReminderNotification(context: Context, reminderId: Long) {
        NotificationManagerCompat.from(context).cancel(notificationId(reminderId))
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove("$KEY_PREFIX_LAST_NOTIFIED_DUE$reminderId").apply()
    }

    private fun notificationId(reminderId: Long): Int = 40_000 + (reminderId % 10_000).toInt()
}
