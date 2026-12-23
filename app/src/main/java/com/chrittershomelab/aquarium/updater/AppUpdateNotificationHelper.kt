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
import com.chrittershomelab.aquarium.MainActivity
import com.chrittershomelab.aquarium.R

object AppUpdateNotificationHelper {

    const val CHANNEL_ID = "aquatrack_updates_channel"
    const val EXTRA_OPEN_UPDATE_SETTINGS = "extra_open_update_settings"
    private const val NOTIFICATION_ID = 50_001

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

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("AquaTrack update available")
            .setContentText("${release.tagName} is ready to download from GitHub Releases.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("${release.tagName} is available. Open AquaTrack to download and install the update.")
            )
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        preferences.setLastNotifiedTag(release.tagName)
    }

    fun clearUpdateNotification(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }
}
