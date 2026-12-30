package com.chrittershomelab.aquarium.updater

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
import androidx.core.net.toUri
import com.chrittershomelab.aquarium.MainActivity
import com.chrittershomelab.aquarium.R
import com.chrittershomelab.aquarium.reminders.ReminderNotificationHelper

object AppUpdateNotificationHelper {

    const val CHANNEL_ID = "aquatrack_updates_channel"
    const val EXTRA_OPEN_UPDATE_SETTINGS = "extra_open_update_settings"
    private const val NOTIFICATION_ID = 50_001
    private const val OPEN_RELEASE_REQUEST_CODE = 50_002
    private const val MAX_NOTES_LENGTH = 500

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            "App Updates",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Non-intrusive alerts when a new AquaTrack release is available on GitHub."
        }
        manager.createNotificationChannel(channel)
    }

    fun postUpdateAvailableNotification(
        context: Context,
        release: GitHubReleaseInfo,
        preferences: AppUpdatePreferences
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        // Deduplicate notifications per version tag
        if (preferences.getLastNotifiedTag() == release.tagName) {
            return
        }

        ensureChannel(context)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_UPDATE_SETTINGS, true)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val releaseSummary = buildString {
            append(release.releaseName.ifBlank { release.tagName })
            val trimmedNotes = release.body.trim()
            if (trimmedNotes.isNotEmpty()) {
                val snippet = if (trimmedNotes.length > MAX_NOTES_LENGTH) {
                    trimmedNotes.take(MAX_NOTES_LENGTH).trimEnd() + "…"
                } else {
                    trimmedNotes
                }
                append("\n")
                append(snippet)
            } else {
                append("\nOpen AquaTrack to download and install the update.")
            }
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ReminderNotificationHelper.NOTIFICATION_ACCENT_COLOR)
            .setContentTitle("AquaTrack update available")
            .setContentText("${release.tagName} is ready to download from GitHub Releases.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle("AquaTrack ${release.tagName} available")
                    .bigText(releaseSummary)
            )
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        if (release.htmlUrl.isNotBlank()) {
            val openReleaseIntent = Intent(Intent.ACTION_VIEW, release.htmlUrl.toUri()).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val openReleasePendingIntent = PendingIntent.getActivity(
                context,
                OPEN_RELEASE_REQUEST_CODE,
                openReleaseIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Open Release", openReleasePendingIntent)
        }

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
        preferences.setLastNotifiedTag(release.tagName)
    }

    fun clearUpdateNotification(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }
}
