package com.chrittershomelab.aquarium.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.annotation.RawRes
import androidx.annotation.VisibleForTesting
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.chrittershomelab.aquarium.MainActivity
import com.chrittershomelab.aquarium.R
import com.chrittershomelab.aquarium.data.local.AppPreferences
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import com.chrittershomelab.aquarium.domain.GuidedMaintenanceCalculator
import com.chrittershomelab.aquarium.domain.model.GrowthRate
import com.chrittershomelab.aquarium.domain.model.ReminderType
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import java.util.Locale

object ReminderNotificationHelper {

    const val NOTIFICATION_ACCENT_COLOR = 0xFF2EF2A1.toInt()

    const val CHANNEL_ID = "aquatrack_maintenance_channel"
    const val CHANNEL_WATER_CHANGE_ID = "aquatrack_water_change"
    const val CHANNEL_FERT_DOSE_ID = "aquatrack_dosing"
    const val CHANNEL_PLANT_TRIM_ID = "aquatrack_plants"
    const val CHANNEL_FILTER_CLEAN_ID = "aquatrack_filter"
    const val CHANNEL_FEEDING_ID = "aquatrack_feeding"
    const val CHANNEL_WATER_TEST_ID = "aquatrack_testing"

    // Unique base notification IDs per category (avoiding collisions across alert types)
    const val NOTIF_ID_WATER_CHANGE = 2001
    const val NOTIF_ID_DOSING = 2002
    const val NOTIF_ID_FEEDING = 2003
    const val NOTIF_ID_TESTING = 2004
    const val NOTIF_ID_FILTER = 2005
    const val NOTIF_ID_PLANTS = 2006
    const val NOTIF_ID_CUSTOM = 2007

    @VisibleForTesting
    internal val LEGACY_CHANNEL_IDS = listOf(
        "aquatrack_water_change_channel",
        "aquatrack_water_change_channel_v2",
        "aquatrack_fert_dose_channel",
        "aquatrack_fert_dose_channel_v2",
        "aquatrack_plant_trim_channel",
        "aquatrack_plant_trim_channel_v2",
        "aquatrack_plant_trim_channel_v3",
        "aquatrack_filter_clean_channel",
        "aquatrack_filter_clean_channel_v2",
        "aquatrack_feeding_channel",
        "aquatrack_feeding_channel_v2",
        "aquatrack_water_test_channel",
        "aquatrack_water_test_channel_v2"
    )

    const val EXTRA_START_TAB = "extra_start_tab"
    const val EXTRA_TANK_ID = "extra_tank_id"
    const val EXTRA_REMINDER_ID = "extra_reminder_id"
    const val EXTRA_STEP_INDEX = "extra_step_index"
    const val EXTRA_OPEN_GUIDED = "extra_open_guided"
    const val TAB_REMINDERS = "reminders"

    private const val PREFS_NAME = "aquatrack_reminder_prefs"
    private const val KEY_PREFIX_LAST_NOTIFIED_DUE = "notified_due_"

    private const val SEGMENT_COLOR_ACTIVE = 0xFF2EF2A1.toInt() // #2EF2A1
    private const val SEGMENT_COLOR_INACTIVE = 0xFF1D4548.toInt() // #1D4548

    private var activeMediaPlayer: MediaPlayer? = null
    private var activeRingtone: Ringtone? = null

    @VisibleForTesting
    internal data class ChannelSpec(
        val id: String,
        val name: String,
        val description: String,
        val categoryNotificationId: Int,
        @param:RawRes val soundResId: Int? = null
    )

    private val defaultChannel = ChannelSpec(
        id = CHANNEL_ID,
        name = "Aquarium Maintenance",
        description = "Offline local reminders for custom maintenance tasks.",
        categoryNotificationId = NOTIF_ID_CUSTOM
    )

    private val waterChangeChannel = ChannelSpec(
        id = CHANNEL_WATER_CHANGE_ID,
        name = "Water Changes",
        description = "Offline local reminders for scheduled water changes.",
        categoryNotificationId = NOTIF_ID_WATER_CHANGE,
        soundResId = R.raw.waterchange
    )

    private val fertDoseChannel = ChannelSpec(
        id = CHANNEL_FERT_DOSE_ID,
        name = "Fertilizer Dosing",
        description = "Offline local reminders for aquarium fertilizer dosing.",
        categoryNotificationId = NOTIF_ID_DOSING,
        soundResId = R.raw.fertz
    )

    private val plantTrimChannel = ChannelSpec(
        id = CHANNEL_PLANT_TRIM_ID,
        name = "Plant Trimming",
        description = "Offline local reminders for trimming aquarium plants.",
        categoryNotificationId = NOTIF_ID_PLANTS,
        soundResId = R.raw.scissor_snip_clean
    )

    private val filterCleanChannel = ChannelSpec(
        id = CHANNEL_FILTER_CLEAN_ID,
        name = "Filter Cleaning",
        description = "Offline local reminders for cleaning aquarium filters.",
        categoryNotificationId = NOTIF_ID_FILTER,
        soundResId = R.raw.filter_cleaning
    )

    private val feedingChannel = ChannelSpec(
        id = CHANNEL_FEEDING_ID,
        name = "Fish Feeding",
        description = "Offline local reminders for feeding fish.",
        categoryNotificationId = NOTIF_ID_FEEDING,
        soundResId = R.raw.fish_food_shaking
    )

    private val waterTestChannel = ChannelSpec(
        id = CHANNEL_WATER_TEST_ID,
        name = "Water Testing",
        description = "Offline local reminders for testing aquarium water parameters.",
        categoryNotificationId = NOTIF_ID_TESTING,
        soundResId = R.raw.water_test
    )

    private val allChannels = listOf(
        defaultChannel,
        waterChangeChannel,
        fertDoseChannel,
        plantTrimChannel,
        filterCleanChannel,
        feedingChannel,
        waterTestChannel
    )

    @VisibleForTesting
    internal fun channelSpecFor(type: ReminderType): ChannelSpec = when (type) {
        ReminderType.WATER_CHANGE -> waterChangeChannel
        ReminderType.FERT_DOSE -> fertDoseChannel
        ReminderType.PLANT_TRIM -> plantTrimChannel
        ReminderType.FILTER_CLEAN -> filterCleanChannel
        ReminderType.FEEDING -> feedingChannel
        ReminderType.WATER_TEST -> waterTestChannel
        ReminderType.CUSTOM -> defaultChannel
    }

    @VisibleForTesting
    internal fun categoryNotificationIdFor(type: ReminderType): Int =
        channelSpecFor(type).categoryNotificationId

    private fun soundUri(context: Context, @RawRes resId: Int): Uri {
        val entryName = context.resources.getResourceEntryName(resId)
        return "android.resource://${context.packageName}/raw/$entryName".toUri()
    }

    private fun immutablePendingIntentFlags(): Int =
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun buildContentPendingIntent(
        context: Context,
        requestCode: Int,
        tankId: Long,
        reminderId: Long = -1L,
        stepIndex: Int = 0,
        openGuided: Boolean = false
    ): PendingIntent {
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_START_TAB, TAB_REMINDERS)
            putExtra(EXTRA_TANK_ID, tankId)
            if (openGuided) {
                putExtra(EXTRA_OPEN_GUIDED, true)
                putExtra(EXTRA_REMINDER_ID, reminderId)
                putExtra(EXTRA_STEP_INDEX, stepIndex.coerceIn(0, 3))
            }
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            launchIntent,
            immutablePendingIntentFlags()
        )
    }

    private fun buildCompletePendingIntent(
        context: Context,
        requestCode: Int,
        reminderId: Long,
        notificationId: Int
    ): PendingIntent {
        val completeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_MARK_COMPLETE
            putExtra(NotificationActionReceiver.EXTRA_REMINDER_ID, reminderId)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            completeIntent,
            immutablePendingIntentFlags()
        )
    }

    private fun buildSnoozePendingIntent(
        context: Context,
        requestCode: Int,
        action: String,
        reminderId: Long,
        notificationId: Int
    ): PendingIntent {
        val snoozeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
            putExtra(NotificationActionReceiver.EXTRA_REMINDER_ID, reminderId)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            snoozeIntent,
            immutablePendingIntentFlags()
        )
    }

    private fun buildAdvanceStepPendingIntent(
        context: Context,
        requestCode: Int,
        reminderId: Long,
        notificationId: Int,
        type: ReminderType,
        title: String,
        tankId: Long,
        nextStep: Int,
        targetPct: Int,
        isTest: Boolean,
        drainedGallons: Double? = null,
        no3Scaled: Boolean = false
    ): PendingIntent {
        val advanceIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_ADVANCE_STEP
            putExtra(NotificationActionReceiver.EXTRA_REMINDER_ID, reminderId)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(NotificationActionReceiver.EXTRA_REMINDER_TYPE, type.name)
            putExtra(NotificationActionReceiver.EXTRA_TITLE, title)
            putExtra(NotificationActionReceiver.EXTRA_TANK_ID, tankId)
            putExtra(NotificationActionReceiver.EXTRA_NEXT_STEP, nextStep)
            putExtra(NotificationActionReceiver.EXTRA_TARGET_PCT, targetPct)
            putExtra(NotificationActionReceiver.EXTRA_IS_TEST, isTest)
            if (drainedGallons != null) {
                putExtra(NotificationActionReceiver.EXTRA_DRAINED_GALLONS, drainedGallons)
            }
            putExtra(NotificationActionReceiver.EXTRA_NO3_SCALED, no3Scaled)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            advanceIntent,
            immutablePendingIntentFlags()
        )
    }

    @VisibleForTesting
    internal fun progressStepLabel(
        type: ReminderType,
        step: Int,
        targetPct: Int = 35
    ): String {
        val clampedStep = step.coerceIn(1, 4)
        return when (type) {
            ReminderType.WATER_CHANGE -> when (clampedStep) {
                1 -> "Drain $targetPct%"
                2 -> "Dechlorinate"
                3 -> "Refill"
                else -> "Verify Temp"
            }
            ReminderType.WATER_TEST -> when (clampedStep) {
                1 -> "Sample"
                2 -> "Reagents"
                3 -> "Wait 5 min"
                else -> "Log Results"
            }
            else -> "Step $clampedStep"
        }
    }

    @VisibleForTesting
    internal fun formatProgressContentText(
        type: ReminderType,
        step: Int,
        targetPct: Int = 35,
        drainedGallons: Double? = null,
        no3Scaled: Boolean = false
    ): String {
        val clampedStep = step.coerceIn(1, 4)
        val label = if (type == ReminderType.WATER_CHANGE && clampedStep == 1 && (drainedGallons != null || no3Scaled)) {
            buildString {
                append("Drain $targetPct%")
                if (drainedGallons != null) {
                    append(" (${GuidedMaintenanceCalculator.formatGallons(drainedGallons)})")
                }
                if (no3Scaled) {
                    append(" • NO₃-scaled")
                }
            }
        } else {
            progressStepLabel(type, clampedStep, targetPct)
        }
        val percent = clampedStep * 25
        return "$label • Step $clampedStep/4 ($percent%)"
    }

    @VisibleForTesting
    internal fun progressSegmentColors(step: Int): List<Int> {
        val clampedStep = step.coerceIn(1, 4)
        return List(4) { index ->
            if (index < clampedStep) SEGMENT_COLOR_ACTIVE else SEGMENT_COLOR_INACTIVE
        }
    }

    private fun applyProgressLiveUpdateStyle(
        context: Context,
        builder: NotificationCompat.Builder,
        type: ReminderType,
        title: String,
        reminderId: Long,
        notificationId: Int,
        tankId: Long,
        completeRequestCode: Int,
        snooze15mRequestCode: Int,
        snooze1hRequestCode: Int,
        advanceRequestCode: Int,
        step: Int = 1,
        targetPct: Int = 35,
        isTest: Boolean = false,
        drainedGallons: Double? = null,
        no3Scaled: Boolean = false
    ): NotificationCompat.Builder {
        val clampedStep = step.coerceIn(1, 4)
        val stepIndex = clampedStep - 1
        val isComplete = clampedStep >= 4

        // Keep content tap intent synced with the exact current stepIndex
        val guidedIntent = buildContentPendingIntent(
            context = context,
            requestCode = notificationId,
            tankId = tankId,
            reminderId = reminderId,
            stepIndex = stepIndex,
            openGuided = true
        )

        GuidedMaintenanceStepStore.setStepIndex(context, reminderId, stepIndex)
        GuidedMaintenanceStepStore.saveActiveNotification(
            context = context,
            reminderId = reminderId,
            info = ActiveGuidedNotification(
                notificationId = notificationId,
                title = title,
                tankId = tankId,
                typeName = type.name,
                targetPct = targetPct,
                drainedGallons = drainedGallons,
                no3Scaled = no3Scaled,
                isTest = isTest
            )
        )

        builder
            .setContentTitle(title)
            .setContentText(formatProgressContentText(type, clampedStep, targetPct, drainedGallons, no3Scaled))
            .setContentIntent(guidedIntent)
            .setOngoing(!isComplete)
            .setAutoCancel(isComplete)
            .setOnlyAlertOnce(true)

        if (Build.VERSION.SDK_INT >= 36) {
            val segments = progressSegmentColors(clampedStep).map { color ->
                NotificationCompat.ProgressStyle.Segment(25).setColor(color)
            }
            val progressStyle = NotificationCompat.ProgressStyle()
                .setProgress(clampedStep * 25)
                .setProgressSegments(segments)
            builder
                .setStyle(progressStyle)
                .setRequestPromotedOngoing(!isComplete)
        } else {
            // Standard progress bar fallback for Android 10–15 (API 29–35)
            builder.setProgress(100, clampedStep * 25, false)
        }

        if (!isComplete) {
            val advancePendingIntent = buildAdvanceStepPendingIntent(
                context = context,
                requestCode = advanceRequestCode,
                reminderId = reminderId,
                notificationId = notificationId,
                type = type,
                title = title,
                tankId = tankId,
                nextStep = clampedStep + 1,
                targetPct = targetPct,
                isTest = isTest,
                drainedGallons = drainedGallons,
                no3Scaled = no3Scaled
            )
            val completePendingIntent = buildCompletePendingIntent(
                context = context,
                requestCode = completeRequestCode,
                reminderId = reminderId,
                notificationId = notificationId
            )
            val snooze15mPendingIntent = buildSnoozePendingIntent(
                context = context,
                requestCode = snooze15mRequestCode,
                action = NotificationActionReceiver.ACTION_SNOOZE_15M,
                reminderId = reminderId,
                notificationId = notificationId
            )
            builder
                .addAction(R.drawable.ic_arrow_forward, "Next Step", advancePendingIntent)
                .addAction(R.drawable.ic_check, "Done", completePendingIntent)
                .addAction(R.drawable.ic_snooze, "+15m", snooze15mPendingIntent)
        } else {
            attachStandardActions(
                context = context,
                builder = builder,
                reminderId = reminderId,
                notificationId = notificationId,
                completeRequestCode = completeRequestCode,
                snooze15mRequestCode = snooze15mRequestCode,
                snooze1hRequestCode = snooze1hRequestCode
            )
        }
        return builder
    }

    @VisibleForTesting
    internal data class MetricItem(
        val label: String,
        val value: String,
        val unit: String? = null
    )

    private fun attachStandardActions(
        context: Context,
        builder: NotificationCompat.Builder,
        reminderId: Long,
        notificationId: Int,
        completeRequestCode: Int,
        snooze15mRequestCode: Int,
        snooze1hRequestCode: Int
    ): NotificationCompat.Builder {
        val completePendingIntent = buildCompletePendingIntent(
            context = context,
            requestCode = completeRequestCode,
            reminderId = reminderId,
            notificationId = notificationId
        )
        val snooze15mPendingIntent = buildSnoozePendingIntent(
            context = context,
            requestCode = snooze15mRequestCode,
            action = NotificationActionReceiver.ACTION_SNOOZE_15M,
            reminderId = reminderId,
            notificationId = notificationId
        )
        val snooze1hPendingIntent = buildSnoozePendingIntent(
            context = context,
            requestCode = snooze1hRequestCode,
            action = NotificationActionReceiver.ACTION_SNOOZE_1H,
            reminderId = reminderId,
            notificationId = notificationId
        )

        return builder
            .addAction(R.drawable.ic_check, "Done", completePendingIntent)
            .addAction(R.drawable.ic_snooze, "+15m", snooze15mPendingIntent)
            .addAction(R.drawable.ic_snooze, "+1h", snooze1hPendingIntent)
    }

    private fun applyMetricStyle(
        context: Context,
        builder: NotificationCompat.Builder,
        metrics: List<MetricItem>,
        subText: String,
        fallbackBigText: String,
        reminderId: Long,
        notificationId: Int,
        completeRequestCode: Int,
        snooze15mRequestCode: Int,
        snooze1hRequestCode: Int
    ): NotificationCompat.Builder {
        builder.setSubText(subText)
        if (Build.VERSION.SDK_INT >= 37) {
            val metricStyle = NotificationCompat.MetricStyle()
            metrics.forEach { item ->
                metricStyle.addMetric(
                    NotificationCompat.Metric(
                        NotificationCompat.Metric.FixedText(item.value, item.unit),
                        item.label
                    )
                )
            }
            builder.setStyle(metricStyle)
        } else {
            // Graceful fallback for Android 10 (API 29) – Android 16 (API 36)
            builder.setStyle(
                NotificationCompat.BigTextStyle().bigText(fallbackBigText)
            )
        }
        return attachStandardActions(
            context = context,
            builder = builder,
            reminderId = reminderId,
            notificationId = notificationId,
            completeRequestCode = completeRequestCode,
            snooze15mRequestCode = snooze15mRequestCode,
            snooze1hRequestCode = snooze1hRequestCode
        )
    }

    private fun applyActionableSnoozeActions(
        context: Context,
        builder: NotificationCompat.Builder,
        reminderId: Long,
        notificationId: Int,
        completeRequestCode: Int,
        snooze15mRequestCode: Int,
        snooze1hRequestCode: Int,
        bigText: String
    ): NotificationCompat.Builder {
        builder.setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
        return attachStandardActions(
            context = context,
            builder = builder,
            reminderId = reminderId,
            notificationId = notificationId,
            completeRequestCode = completeRequestCode,
            snooze15mRequestCode = snooze15mRequestCode,
            snooze1hRequestCode = snooze1hRequestCode
        )
    }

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
        LEGACY_CHANNEL_IDS.forEach { legacyId ->
            manager.deleteNotificationChannel(legacyId)
        }
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        allChannels.forEach { spec ->
            if (manager.getNotificationChannel(spec.id) != null) return@forEach

            val channel = NotificationChannel(
                spec.id,
                spec.name,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = spec.description
                spec.soundResId?.let { resId ->
                    setSound(soundUri(context, resId), audioAttributes)
                }
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun postDueReminderNotification(
        context: Context,
        reminder: MaintenanceReminderEntity,
        tankName: String,
        latestWaterLog: WaterLogEntity? = null,
        bypassDeduplication: Boolean = false,
        tankGallons: Double? = null,
        maxNitratePpm: Double? = null,
        lightHoursPerDay: Float? = null,
        stockItems: List<TankStockWithSpecies> = emptyList(),
        filtrations: List<TankFiltrationEntity> = emptyList()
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
        if (!bypassDeduplication) {
            val alreadyNotifiedDueMillis = prefs.getLong(prefKey, Long.MIN_VALUE)
            if (alreadyNotifiedDueMillis == reminder.nextDueMillis) {
                return
            }
        }

        ensureChannel(context)
        val appPreferences = AppPreferences(context)
        val channelSpec = channelSpecFor(reminder.type)
        val notifId = notificationId(reminder.id)
        val contentPendingIntent = buildContentPendingIntent(context, notifId, reminder.tankId)
        val resolvedTitle = reminder.title.ifBlank { reminder.type.displayName }

        val scheduleText = buildString {
            append(
                ReminderScheduleCalculator.formatRepeatSummary(
                    isRepeating = reminder.isRepeating,
                    repeatInterval = reminder.repeatInterval,
                    repeatUnit = reminder.repeatUnit,
                    repeatDayOfWeek = reminder.repeatDayOfWeek,
                    intervalDays = reminder.intervalDays
                )
            )
            val minPct = reminder.waterChangeMinPercent
            val maxPct = reminder.waterChangeMaxPercent
            if (minPct != null && maxPct != null) {
                append(" • $minPct-$maxPct% change")
            }
        }

        val builder = NotificationCompat.Builder(context, channelSpec.id)
            .setSmallIcon(R.drawable.ic_aquatrack_drop)
            .setColor(NOTIFICATION_ACCENT_COLOR)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(contentPendingIntent)

        when (reminder.type) {
            ReminderType.FERT_DOSE -> {
                val subText = "Fertilizer Dose • $scheduleText"
                val metrics = buildDosingMetrics(
                    title = resolvedTitle,
                    lightHoursPerDay = lightHoursPerDay
                )
                val bigText = buildString {
                    if (metrics.isNotEmpty()) {
                        append(metrics.joinToString(" • ") { m ->
                            if (m.unit.isNullOrEmpty()) "${m.label}: ${m.value}" else "${m.label}: ${m.value} ${m.unit}"
                        })
                        append("\n")
                    }
                    append("$resolvedTitle for $tankName.")
                    latestWaterLog?.let { log ->
                        append("\nLatest water: ${formatWaterLogSummary(log)}")
                    }
                }
                builder
                    .setContentTitle(resolvedTitle)
                    .setContentText(subText)
                    .setAutoCancel(true)
                if (metrics.isNotEmpty()) {
                    applyMetricStyle(
                        context = context,
                        builder = builder,
                        metrics = metrics,
                        subText = subText,
                        fallbackBigText = bigText,
                        reminderId = reminder.id,
                        notificationId = notifId,
                        completeRequestCode = markCompleteRequestCode(reminder.id),
                        snooze15mRequestCode = snooze15mRequestCode(reminder.id),
                        snooze1hRequestCode = snooze1hRequestCode(reminder.id)
                    )
                } else {
                    applyActionableSnoozeActions(
                        context = context,
                        builder = builder,
                        reminderId = reminder.id,
                        notificationId = notifId,
                        completeRequestCode = markCompleteRequestCode(reminder.id),
                        snooze15mRequestCode = snooze15mRequestCode(reminder.id),
                        snooze1hRequestCode = snooze1hRequestCode(reminder.id),
                        bigText = bigText
                    )
                }
            }

            ReminderType.FEEDING -> {
                val bigText = buildFeedingBigText(
                    tankName = tankName,
                    stockItems = stockItems
                )
                builder
                    .setContentTitle(resolvedTitle)
                    .setContentText("Feed Fish • $scheduleText")
                    .setAutoCancel(true)
                applyActionableSnoozeActions(
                    context = context,
                    builder = builder,
                    reminderId = reminder.id,
                    notificationId = notifId,
                    completeRequestCode = markCompleteRequestCode(reminder.id),
                    snooze15mRequestCode = snooze15mRequestCode(reminder.id),
                    snooze1hRequestCode = snooze1hRequestCode(reminder.id),
                    bigText = bigText
                )
            }

            ReminderType.FILTER_CLEAN -> {
                val bigText = buildFilterCleanBigText(
                    title = resolvedTitle,
                    tankName = tankName,
                    filtrations = filtrations
                )
                builder
                    .setContentTitle(resolvedTitle)
                    .setContentText("Filter Clean • $scheduleText")
                    .setAutoCancel(true)
                applyActionableSnoozeActions(
                    context = context,
                    builder = builder,
                    reminderId = reminder.id,
                    notificationId = notifId,
                    completeRequestCode = markCompleteRequestCode(reminder.id),
                    snooze15mRequestCode = snooze15mRequestCode(reminder.id),
                    snooze1hRequestCode = snooze1hRequestCode(reminder.id),
                    bigText = bigText
                )
            }

            ReminderType.PLANT_TRIM -> {
                val bigText = buildPlantTrimBigText(
                    title = resolvedTitle,
                    tankName = tankName,
                    stockItems = stockItems
                )
                builder
                    .setContentTitle(resolvedTitle)
                    .setContentText("Plant Trim • $scheduleText")
                    .setAutoCancel(true)
                applyActionableSnoozeActions(
                    context = context,
                    builder = builder,
                    reminderId = reminder.id,
                    notificationId = notifId,
                    completeRequestCode = markCompleteRequestCode(reminder.id),
                    snooze15mRequestCode = snooze15mRequestCode(reminder.id),
                    snooze1hRequestCode = snooze1hRequestCode(reminder.id),
                    bigText = bigText
                )
            }

            ReminderType.WATER_CHANGE -> {
                val style = appPreferences.getWaterChangeNotificationStyle()
                val plan = GuidedMaintenanceCalculator.resolveWaterChangePlan(
                    reminder = reminder,
                    tankGallons = tankGallons ?: 0.0,
                    latestNitratePpm = latestWaterLog?.nitratePpm,
                    maxNitratePpm = maxNitratePpm
                )
                val targetPct = plan.resolvedPercent
                val drainedGal = if (tankGallons != null && tankGallons > 0.0) plan.drainedGallons else null
                when (style) {
                    ConfigurableNotificationStyle.PROGRESS_LIVE_UPDATE -> {
                        applyProgressLiveUpdateStyle(
                            context = context,
                            builder = builder,
                            type = ReminderType.WATER_CHANGE,
                            title = resolvedTitle,
                            reminderId = reminder.id,
                            notificationId = notifId,
                            tankId = reminder.tankId,
                            completeRequestCode = markCompleteRequestCode(reminder.id),
                            snooze15mRequestCode = snooze15mRequestCode(reminder.id),
                            snooze1hRequestCode = snooze1hRequestCode(reminder.id),
                            advanceRequestCode = advanceStepRequestCode(reminder.id),
                            step = 1,
                            targetPct = targetPct,
                            isTest = false,
                            drainedGallons = drainedGal,
                            no3Scaled = plan.isNo3ScaledApplied
                        )
                    }

                    ConfigurableNotificationStyle.METRIC_STYLE -> {
                        val no3Value = latestWaterLog?.let { formatPpm(it.nitratePpm) } ?: "--"
                        val tempValue = latestWaterLog?.let { formatTemp(it.tempF) } ?: "--"
                        val phValue = latestWaterLog?.let { formatPh(it.ph) } ?: "--"
                        val subText = buildString {
                            append("$targetPct% WC")
                            if (plan.isNo3ScaledApplied) {
                                append(" • NO₃-scaled")
                            }
                        }
                        val contentText = buildString {
                            append("$targetPct% WC")
                            if (drainedGal != null) {
                                append(" (${GuidedMaintenanceCalculator.formatGallons(drainedGal)})")
                            }
                            if (plan.isNo3ScaledApplied) {
                                append(" • NO₃-scaled")
                            }
                        }
                        val no3Display = if (latestWaterLog != null) "$no3Value ppm" else "--"
                        val tempDisplay = if (latestWaterLog != null) "$tempValue°F" else "--"
                        val volumeDetail = drainedGal?.let {
                            " (~${GuidedMaintenanceCalculator.formatGallons(it)})"
                        }.orEmpty()

                        builder
                            .setContentTitle(resolvedTitle)
                            .setContentText(contentText)
                            .setAutoCancel(true)
                        applyMetricStyle(
                            context = context,
                            builder = builder,
                            metrics = listOf(
                                MetricItem(
                                    label = "NO₃",
                                    value = no3Value,
                                    unit = if (latestWaterLog != null) "ppm" else ""
                                ),
                                MetricItem(
                                    label = "Temp",
                                    value = tempValue,
                                    unit = if (latestWaterLog != null) "°F" else ""
                                ),
                                MetricItem(label = "pH", value = phValue)
                            ),
                            subText = subText,
                            fallbackBigText = "NO₃: $no3Display • Temp: $tempDisplay • pH: $phValue\nScheduled $targetPct% water change$volumeDetail for $tankName. Tap Done once refilled and dechlorinated.",
                            reminderId = reminder.id,
                            notificationId = notifId,
                            completeRequestCode = markCompleteRequestCode(reminder.id),
                            snooze15mRequestCode = snooze15mRequestCode(reminder.id),
                            snooze1hRequestCode = snooze1hRequestCode(reminder.id)
                        )
                    }
                }
            }

            ReminderType.WATER_TEST -> {
                val style = appPreferences.getWaterTestNotificationStyle()
                when (style) {
                    ConfigurableNotificationStyle.PROGRESS_LIVE_UPDATE -> {
                        applyProgressLiveUpdateStyle(
                            context = context,
                            builder = builder,
                            type = ReminderType.WATER_TEST,
                            title = resolvedTitle,
                            reminderId = reminder.id,
                            notificationId = notifId,
                            tankId = reminder.tankId,
                            completeRequestCode = markCompleteRequestCode(reminder.id),
                            snooze15mRequestCode = snooze15mRequestCode(reminder.id),
                            snooze1hRequestCode = snooze1hRequestCode(reminder.id),
                            advanceRequestCode = advanceStepRequestCode(reminder.id),
                            step = 1,
                            isTest = false
                        )
                    }

                    ConfigurableNotificationStyle.METRIC_STYLE -> {
                        val nh3Value = latestWaterLog?.let { formatPpm(it.ammoniaPpm) } ?: "--"
                        val no2Value = latestWaterLog?.let { formatPpm(it.nitritePpm) } ?: "--"
                        val no3Value = latestWaterLog?.let { formatPpm(it.nitratePpm) } ?: "--"
                        val nh3Display = if (latestWaterLog != null) "$nh3Value ppm" else "--"
                        val no2Display = if (latestWaterLog != null) "$no2Value ppm" else "--"
                        val no3Display = if (latestWaterLog != null) "$no3Value ppm" else "--"
                        val subText = "NH₃, NO₂, NO₃ check • $scheduleText"

                        builder
                            .setContentTitle(resolvedTitle)
                            .setContentText("NH₃, NO₂, NO₃ check")
                            .setAutoCancel(true)
                        applyMetricStyle(
                            context = context,
                            builder = builder,
                            metrics = listOf(
                                MetricItem(
                                    label = "NH₃",
                                    value = nh3Value,
                                    unit = if (latestWaterLog != null) "ppm" else ""
                                ),
                                MetricItem(
                                    label = "NO₂",
                                    value = no2Value,
                                    unit = if (latestWaterLog != null) "ppm" else ""
                                ),
                                MetricItem(
                                    label = "NO₃",
                                    value = no3Value,
                                    unit = if (latestWaterLog != null) "ppm" else ""
                                )
                            ),
                            subText = subText,
                            fallbackBigText = "NH₃: $nh3Display • NO₂: $no2Display • NO₃: $no3Display\nRun your test kit check for $tankName to confirm NH₃, NO₂, and NO₃ levels.",
                            reminderId = reminder.id,
                            notificationId = notifId,
                            completeRequestCode = markCompleteRequestCode(reminder.id),
                            snooze15mRequestCode = snooze15mRequestCode(reminder.id),
                            snooze1hRequestCode = snooze1hRequestCode(reminder.id)
                        )
                    }
                }
            }

            ReminderType.CUSTOM -> {
                val bigText = buildString {
                    append("$resolvedTitle for $tankName\n")
                    append("Schedule: $scheduleText")
                    latestWaterLog?.let { log ->
                        append("\nLatest water: ${formatWaterLogSummary(log)}")
                    }
                }
                builder
                    .setContentTitle(resolvedTitle)
                    .setContentText("$tankName • $scheduleText")
                    .setAutoCancel(true)
                applyActionableSnoozeActions(
                    context = context,
                    builder = builder,
                    reminderId = reminder.id,
                    notificationId = notifId,
                    completeRequestCode = markCompleteRequestCode(reminder.id),
                    snooze15mRequestCode = snooze15mRequestCode(reminder.id),
                    snooze1hRequestCode = snooze1hRequestCode(reminder.id),
                    bigText = bigText
                )
            }
        }

        // Sound is configured on the NotificationChannel (API 26+); avoid setting it redundantly on the builder.
        NotificationManagerCompat.from(context).notify(notifId, builder.build())
        if (!bypassDeduplication) {
            prefs.edit().putLong(prefKey, reminder.nextDueMillis).apply()
        }
    }

    fun updateProgressNotification(
        context: Context,
        reminderId: Long,
        notificationId: Int,
        type: ReminderType,
        title: String,
        tankId: Long,
        step: Int,
        targetPct: Int = 35,
        isTest: Boolean = false,
        drainedGallons: Double? = null,
        no3Scaled: Boolean = false
    ) {
        if (!hasNotificationPermission(context)) return

        ensureChannel(context)
        val channelSpec = channelSpecFor(type)
        val completeRc = if (isTest) notificationId + 100 else markCompleteRequestCode(reminderId)
        val snooze15mRc = if (isTest) notificationId + 200 else snooze15mRequestCode(reminderId)
        val snooze1hRc = if (isTest) notificationId + 300 else snooze1hRequestCode(reminderId)
        val advanceRc = if (isTest) notificationId + 400 else advanceStepRequestCode(reminderId)

        val builder = NotificationCompat.Builder(context, channelSpec.id)
            .setSmallIcon(R.drawable.ic_aquatrack_drop)
            .setColor(NOTIFICATION_ACCENT_COLOR)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOnlyAlertOnce(true)
            .setSilent(true)

        applyProgressLiveUpdateStyle(
            context = context,
            builder = builder,
            type = type,
            title = title,
            reminderId = reminderId,
            notificationId = notificationId,
            tankId = tankId,
            completeRequestCode = completeRc,
            snooze15mRequestCode = snooze15mRc,
            snooze1hRequestCode = snooze1hRc,
            advanceRequestCode = advanceRc,
            step = step,
            targetPct = targetPct,
            isTest = isTest,
            drainedGallons = drainedGallons,
            no3Scaled = no3Scaled
        )

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }

    fun dismissReminderNotification(context: Context, reminderId: Long) {
        NotificationManagerCompat.from(context).cancel(notificationId(reminderId))
    }

    fun clearReminderNotification(context: Context, reminderId: Long) {
        NotificationManagerCompat.from(context).cancel(notificationId(reminderId))
        GuidedMaintenanceStepStore.clearStep(context, reminderId)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove("$KEY_PREFIX_LAST_NOTIFIED_DUE$reminderId").apply()
    }

    fun showTestNotification(
        context: Context,
        type: ReminderType,
        styleOverride: ConfigurableNotificationStyle? = null
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        ensureChannel(context)
        val appPreferences = AppPreferences(context)
        val channelSpec = channelSpecFor(type)
        val testId = testNotificationId(type, styleOverride)
        val contentPendingIntent = buildContentPendingIntent(context, testId, tankId = 1L)

        val builder = NotificationCompat.Builder(context, channelSpec.id)
            .setSmallIcon(R.drawable.ic_aquatrack_drop)
            .setColor(NOTIFICATION_ACCENT_COLOR)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(contentPendingIntent)

        when (type) {
            ReminderType.WATER_CHANGE -> {
                val style = styleOverride ?: appPreferences.getWaterChangeNotificationStyle()
                when (style) {
                    ConfigurableNotificationStyle.PROGRESS_LIVE_UPDATE -> {
                        applyProgressLiveUpdateStyle(
                            context = context,
                            builder = builder,
                            type = ReminderType.WATER_CHANGE,
                            title = "Water Change",
                            reminderId = -1L,
                            notificationId = testId,
                            tankId = 1L,
                            completeRequestCode = testId + 100,
                            snooze15mRequestCode = testId + 200,
                            snooze1hRequestCode = testId + 300,
                            advanceRequestCode = testId + 400,
                            step = 1,
                            targetPct = 35,
                            isTest = true
                        )
                    }

                    ConfigurableNotificationStyle.METRIC_STYLE -> {
                        val subText = "35% WC • Nitrate-scaled"
                        builder
                            .setContentTitle("Water Change")
                            .setContentText("35% WC • Nitrate (NO₃)-scaled")
                            .setAutoCancel(true)
                        applyMetricStyle(
                            context = context,
                            builder = builder,
                            metrics = listOf(
                                MetricItem(label = "NO₃", value = "35", unit = "ppm"),
                                MetricItem(label = "Temp", value = "76", unit = "°F"),
                                MetricItem(label = "pH", value = "6.8")
                            ),
                            subText = subText,
                            fallbackBigText = "NO₃: 35 ppm • Temp: 76°F • pH: 6.8\nEstimated 14 gal swap recommended based on your last Nitrate (NO₃) reading of 35 ppm. Tap Done once refilled and dechlorinated.",
                            reminderId = -1L,
                            notificationId = testId,
                            completeRequestCode = testId + 100,
                            snooze15mRequestCode = testId + 200,
                            snooze1hRequestCode = testId + 300
                        )
                    }
                }
            }

            ReminderType.WATER_TEST -> {
                val style = styleOverride ?: appPreferences.getWaterTestNotificationStyle()
                when (style) {
                    ConfigurableNotificationStyle.PROGRESS_LIVE_UPDATE -> {
                        applyProgressLiveUpdateStyle(
                            context = context,
                            builder = builder,
                            type = ReminderType.WATER_TEST,
                            title = "Water Test",
                            reminderId = -1L,
                            notificationId = testId,
                            tankId = 1L,
                            completeRequestCode = testId + 100,
                            snooze15mRequestCode = testId + 200,
                            snooze1hRequestCode = testId + 300,
                            advanceRequestCode = testId + 400,
                            step = 1,
                            isTest = true
                        )
                    }

                    ConfigurableNotificationStyle.METRIC_STYLE -> {
                        val subText = "NH₃, NO₂, NO₃ check • Every week"
                        builder
                            .setContentTitle("Water Test")
                            .setContentText("NH₃, NO₂, NO₃ check")
                            .setAutoCancel(true)
                        applyMetricStyle(
                            context = context,
                            builder = builder,
                            metrics = listOf(
                                MetricItem(label = "NH₃", value = "0", unit = "ppm"),
                                MetricItem(label = "NO₂", value = "0", unit = "ppm"),
                                MetricItem(label = "NO₃", value = "35", unit = "ppm")
                            ),
                            subText = subText,
                            fallbackBigText = "NH₃: 0 ppm • NO₂: 0 ppm • NO₃: 35 ppm\nRun your API Master Test Kit check for NH₃, NO₂, and NO₃ levels.",
                            reminderId = -1L,
                            notificationId = testId,
                            completeRequestCode = testId + 100,
                            snooze15mRequestCode = testId + 200,
                            snooze1hRequestCode = testId + 300
                        )
                    }
                }
            }

            ReminderType.FERT_DOSE -> {
                val subText = "Fertilizer Dose • Every 3 days"
                builder
                    .setContentTitle("Add Potassium")
                    .setContentText(subText)
                    .setAutoCancel(true)
                applyMetricStyle(
                    context = context,
                    builder = builder,
                    metrics = listOf(
                        MetricItem(label = "Dose", value = "4", unit = "mL"),
                        MetricItem(label = "K+", value = "12", unit = "ppm"),
                        MetricItem(label = "Light", value = "6.5", unit = "h")
                    ),
                    subText = subText,
                    fallbackBigText = "Dose: 4 mL • K+: 12 ppm • Light: 6.5h\nDose 4 mL liquid Potassium (K) after lights ramp up. Helps prevent pinholes on Java Fern and Anubias leaves.",
                    reminderId = -1L,
                    notificationId = testId,
                    completeRequestCode = testId + 100,
                    snooze15mRequestCode = testId + 200,
                    snooze1hRequestCode = testId + 300
                )
            }

            ReminderType.FEEDING -> {
                builder
                    .setContentTitle("Daily Feed Fish")
                    .setContentText("Feed Fish • Every day")
                    .setAutoCancel(true)
                applyActionableSnoozeActions(
                    context = context,
                    builder = builder,
                    reminderId = -1L,
                    notificationId = testId,
                    completeRequestCode = testId + 100,
                    snooze15mRequestCode = testId + 200,
                    snooze1hRequestCode = testId + 300,
                    bigText = "Time for the morning pinch of community flakes and sinking pellets. Check that all bottom feeders are active."
                )
            }

            ReminderType.FILTER_CLEAN -> {
                builder
                    .setContentTitle("Polishing Pad Replacement")
                    .setContentText("Filter Clean • Every 30 days")
                    .setAutoCancel(true)
                applyActionableSnoozeActions(
                    context = context,
                    builder = builder,
                    reminderId = -1L,
                    notificationId = testId,
                    completeRequestCode = testId + 100,
                    snooze15mRequestCode = testId + 200,
                    snooze1hRequestCode = testId + 300,
                    bigText = "Replace fine filter floss/polishing pad to restore canister flow. Rinse biological rings in old tank water only."
                )
            }

            ReminderType.PLANT_TRIM -> {
                builder
                    .setContentTitle("Trim Stem Plants")
                    .setContentText("Plant Trim • Weekly scape care")
                    .setAutoCancel(true)
                applyActionableSnoozeActions(
                    context = context,
                    builder = builder,
                    reminderId = -1L,
                    notificationId = testId,
                    completeRequestCode = testId + 100,
                    snooze15mRequestCode = testId + 200,
                    snooze1hRequestCode = testId + 300,
                    bigText = "Trim Rotala and Ludwigia stems 2 inches below the waterline to encourage denser mid-ground growth."
                )
            }

            ReminderType.CUSTOM -> {
                builder
                    .setContentTitle("${type.displayName} Due")
                    .setContentText("[TEST] Testing ${type.displayName} notification channel and sound.")
                    .setAutoCancel(true)
                applyActionableSnoozeActions(
                    context = context,
                    builder = builder,
                    reminderId = -1L,
                    notificationId = testId,
                    completeRequestCode = testId + 100,
                    snooze15mRequestCode = testId + 200,
                    snooze1hRequestCode = testId + 300,
                    bigText = "[TEST] Testing ${type.displayName} notification channel and sound. Tap to open Reminders."
                )
            }
        }

        // Sound is configured on the NotificationChannel (API 26+); avoid setting it redundantly on the builder.
        NotificationManagerCompat.from(context).notify(testId, builder.build())
    }

    fun playPreviewSound(context: Context, type: ReminderType) {
        stopPreviewSound()
        val appContext = context.applicationContext
        val spec = channelSpecFor(type)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val soundResId = spec.soundResId
        if (soundResId != null) {
            try {
                val player = MediaPlayer().apply {
                    setAudioAttributes(audioAttributes)
                    setDataSource(appContext, soundUri(appContext, soundResId))
                    setOnCompletionListener { mp ->
                        if (activeMediaPlayer === mp) {
                            activeMediaPlayer = null
                        }
                        runCatching { mp.release() }
                    }
                    setOnErrorListener { mp, _, _ ->
                        if (activeMediaPlayer === mp) {
                            activeMediaPlayer = null
                        }
                        runCatching { mp.release() }
                        true
                    }
                    prepare()
                    start()
                }
                activeMediaPlayer = player
            } catch (_: Exception) {
                stopPreviewSound()
            }
        } else {
            runCatching {
                val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                val ringtone = RingtoneManager.getRingtone(appContext, defaultUri)
                if (ringtone != null) {
                    ringtone.audioAttributes = audioAttributes
                    activeRingtone = ringtone
                    ringtone.play()
                }
            }
        }
    }

    fun stopPreviewSound() {
        activeMediaPlayer?.let { player ->
            runCatching {
                if (player.isPlaying) {
                    player.stop()
                }
            }
            runCatching { player.release() }
        }
        activeMediaPlayer = null

        activeRingtone?.let { ringtone ->
            runCatching {
                if (ringtone.isPlaying) {
                    ringtone.stop()
                }
            }
        }
        activeRingtone = null
    }

    @VisibleForTesting
    internal fun formatPpm(value: Double): String {
        val rounded = kotlin.math.round(value * 100.0) / 100.0
        return when {
            rounded % 1.0 == 0.0 -> "${rounded.toInt()}"
            (rounded * 10.0) % 1.0 == 0.0 -> String.format(Locale.US, "%.1f", rounded)
            else -> String.format(Locale.US, "%.2f", rounded)
        }
    }

    @VisibleForTesting
    internal fun formatTemp(value: Double): String {
        val rounded = kotlin.math.round(value * 10.0) / 10.0
        return if (rounded % 1.0 == 0.0) {
            "${rounded.toInt()}"
        } else {
            String.format(Locale.US, "%.1f", rounded)
        }
    }

    @VisibleForTesting
    internal fun formatPh(value: Double): String = String.format(Locale.US, "%.1f", value)

    @VisibleForTesting
    internal fun buildDosingMetrics(
        title: String,
        lightHoursPerDay: Float?
    ): List<MetricItem> {
        val metrics = mutableListOf<MetricItem>()
        val doseRegex = Regex("""(\d+(?:\.\d+)?)\s*(mL|ml|drops?|tsp|tbsp|capfuls?|pumps?|g|mg)\b""", RegexOption.IGNORE_CASE)
        doseRegex.find(title)?.let { match ->
            val value = match.groupValues[1]
            val rawUnit = match.groupValues[2]
            val unit = if (rawUnit.equals("ml", ignoreCase = true)) "mL" else rawUnit.lowercase(Locale.US)
            metrics.add(MetricItem(label = "Dose", value = value, unit = unit))
        }
        val ppmRegex = Regex("""(\d+(?:\.\d+)?)\s*ppm\b""", RegexOption.IGNORE_CASE)
        ppmRegex.find(title)?.let { match ->
            metrics.add(MetricItem(label = "Target", value = match.groupValues[1], unit = "ppm"))
        }
        if (lightHoursPerDay != null && lightHoursPerDay > 0f) {
            val formattedLight = if (lightHoursPerDay % 1f == 0f) {
                "${lightHoursPerDay.toInt()}"
            } else {
                String.format(Locale.US, "%.1f", lightHoursPerDay)
            }
            metrics.add(MetricItem(label = "Light", value = formattedLight, unit = "h"))
        }
        return metrics
    }

    private val BOTTOM_DWELLER_KEYWORDS = listOf(
        "cory", "corydoras", "pleco", "ancistrus", "otocinclus", "loach", "kuhli",
        "botia", "catfish", "pictus", "synodontis", "whiptail", "farlowella", "goby",
        "gobies", "hillstream", "shrimp", "neocaridina", "caridina", "amano", "snail",
        "nerite", "ramshorn", "assassin snail", "crayfish", "crab", "bichir", "ropefish",
        "eel", "garra", "algae eater", "sturisoma", "rineloricaria", "sewellia"
    )

    @VisibleForTesting
    internal fun hasBottomDwellers(stockItems: List<TankStockWithSpecies>): Boolean {
        return stockItems.any { item ->
            if (item.species.category == SpeciesCategory.PLANT) return@any false
            if (item.species.category == SpeciesCategory.INVERTEBRATE) return@any true
            val combined = "${item.species.commonName} ${item.species.scientificName}".lowercase(Locale.US)
            BOTTOM_DWELLER_KEYWORDS.any { keyword -> combined.contains(keyword) }
        }
    }

    @VisibleForTesting
    internal fun buildFeedingBigText(
        tankName: String,
        stockItems: List<TankStockWithSpecies>
    ): String {
        val fauna = stockItems.filter { it.species.category != SpeciesCategory.PLANT }
        if (fauna.isEmpty()) {
            return "Time to feed $tankName. Check that all fish in $tankName are active and eating."
        }
        val names = fauna.map { it.species.commonName }.distinct()
        val hasBottom = hasBottomDwellers(fauna)
        return when {
            hasBottom -> "Time to feed $tankName. Check that all fish and bottom dwellers are active and eating."
            names.size <= 3 -> "Time to feed $tankName. Check that ${names.joinToString(", ")} are active and eating."
            else -> "Time to feed $tankName. Check that all fish in $tankName are active and eating."
        }
    }

    @VisibleForTesting
    internal fun buildFilterCleanBigText(
        title: String,
        tankName: String,
        filtrations: List<TankFiltrationEntity>
    ): String {
        val filterContext = buildString {
            append(title)
            filtrations.filter { it.enabled }.forEach { f ->
                append(" ")
                append(f.label)
                append(" ")
                append(f.filterType.displayName)
            }
        }.lowercase(Locale.US)

        val mentionsFlossOrPad = listOf("floss", "polishing", "pad").any { filterContext.contains(it) }
        val mentionsBioRings = listOf("ring", "ceramic", "biological").any { filterContext.contains(it) }
        val enabledLabels = filtrations
            .filter { it.enabled }
            .map { it.label.takeIf { label -> label.isNotBlank() } ?: it.filterType.displayName }
            .distinct()

        return buildString {
            append("$title is due for $tankName.")
            if (enabledLabels.isNotEmpty()) {
                append(" Filter: ${enabledLabels.joinToString(", ")}.")
            }
            if (mentionsFlossOrPad) {
                append(" Inspect or replace the floss/polishing pad to restore flow.")
            }
            if (mentionsBioRings) {
                append(" Rinse biological rings in old tank water only.")
            }
        }
    }

    @VisibleForTesting
    internal fun rankPlantsForTrimming(stockItems: List<TankStockWithSpecies>): List<Pair<String, GrowthRate>> {
        return stockItems
            .filter { it.species.category == SpeciesCategory.PLANT }
            .distinctBy { it.species.commonName.lowercase(Locale.US) }
            .sortedByDescending { item ->
                val growthScore = when (item.species.growthRate) {
                    GrowthRate.FAST -> 30
                    GrowthRate.MEDIUM -> 20
                    GrowthRate.SLOW -> 10
                }
                val floaterBonus = if (item.species.isFloater) 5 else 0
                growthScore + floaterBonus
            }
            .map { it.species.commonName to it.species.growthRate }
    }

    @VisibleForTesting
    internal fun buildPlantTrimBigText(
        title: String,
        tankName: String,
        stockItems: List<TankStockWithSpecies>
    ): String {
        val rankedPlants = rankPlantsForTrimming(stockItems)
        if (rankedPlants.isEmpty()) {
            return "$title is due for $tankName."
        }
        val topFast = rankedPlants.filter { it.second == GrowthRate.FAST }.take(3)
        return if (topFast.isNotEmpty()) {
            val names = topFast.joinToString(", ") { it.first }
            "Check fast-growing plants in $tankName ($names) for trimming or thinning."
        } else {
            val names = rankedPlants.take(3).joinToString(", ") { it.first }
            "Check plants in $tankName ($names) for trimming or thinning."
        }
    }

    private fun formatWaterLogSummary(log: WaterLogEntity): String {
        val parts = mutableListOf(
            "pH ${formatPh(log.ph)}",
            "${formatTemp(log.tempF)}°F",
            "NO₃ ${formatPpm(log.nitratePpm)} ppm"
        )
        if (log.ammoniaPpm > 0.0) {
            parts.add("NH₃ ${formatPpm(log.ammoniaPpm)} ppm")
        }
        if (log.nitritePpm > 0.0) {
            parts.add("NO₂ ${formatPpm(log.nitritePpm)} ppm")
        }
        return parts.joinToString(" • ")
    }

    private fun testNotificationId(
        type: ReminderType,
        styleOverride: ConfigurableNotificationStyle?
    ): Int {
        val styleOffset = styleOverride?.ordinal?.let { it * 10 } ?: 0
        return 50_000 + type.ordinal + styleOffset
    }

    private fun notificationId(reminderId: Long): Int = 40_000 + (reminderId % 10_000).toInt()
    private fun markCompleteRequestCode(reminderId: Long): Int = 60_000 + (reminderId % 10_000).toInt()
    private fun snooze15mRequestCode(reminderId: Long): Int = 70_000 + (reminderId % 10_000).toInt()
    private fun snooze1hRequestCode(reminderId: Long): Int = 80_000 + (reminderId % 10_000).toInt()
    private fun advanceStepRequestCode(reminderId: Long): Int = 90_000 + (reminderId % 10_000).toInt()
}
