package com.chrittershomelab.aquarium.reminders

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Metadata for an actively displayed ProgressStyle notification so advancing
 * steps from [GuidedMaintenanceScreen] updates the exact same notification.
 */
data class ActiveGuidedNotification(
    val notificationId: Int,
    val title: String,
    val tankId: Long,
    val typeName: String,
    val targetPct: Int,
    val drainedGallons: Double?,
    val no3Scaled: Boolean,
    val isTest: Boolean
)

/**
 * Shared single source of truth for the active 0-based `stepIndex` (0..3) of a
 * guided maintenance reminder. Backed by SharedPreferences + in-process [MutableStateFlow]
 * so [NotificationActionReceiver] and [GuidedMaintenanceScreen] stay in real-time sync.
 */
object GuidedMaintenanceStepStore {
    const val MIN_STEP_INDEX = 0
    const val MAX_STEP_INDEX = 3

    private const val PREFS_NAME = "aquatrack_guided_steps"
    private const val KEY_STEP_PREFIX = "step_index_"
    private const val KEY_ACTIVE_NOTIF_PREFIX = "active_notif_"

    private val stepsFlow = MutableStateFlow<Map<Long, Int>>(emptyMap())

    @Volatile
    private var initialized = false

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun ensureLoaded(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val all = prefs(context).all
            val loaded = mutableMapOf<Long, Int>()
            for ((key, value) in all) {
                if (key.startsWith(KEY_STEP_PREFIX)) {
                    val id = key.removePrefix(KEY_STEP_PREFIX).toLongOrNull() ?: continue
                    val idx = (value as? Int)?.coerceIn(MIN_STEP_INDEX, MAX_STEP_INDEX) ?: continue
                    loaded[id] = idx
                }
            }
            stepsFlow.value = loaded
            initialized = true
        }
    }

    fun observeStepIndex(context: Context, reminderId: Long, initialStepIndex: Int = 0): Flow<Int> {
        ensureLoaded(context)
        return stepsFlow
            .map { map -> map[reminderId] ?: initialStepIndex.coerceIn(MIN_STEP_INDEX, MAX_STEP_INDEX) }
            .distinctUntilChanged()
    }

    fun getStepIndex(context: Context, reminderId: Long, defaultIndex: Int = 0): Int {
        ensureLoaded(context)
        return stepsFlow.value[reminderId] ?: defaultIndex.coerceIn(MIN_STEP_INDEX, MAX_STEP_INDEX)
    }

    fun setStepIndex(context: Context, reminderId: Long, stepIndex: Int) {
        ensureLoaded(context)
        val clamped = stepIndex.coerceIn(MIN_STEP_INDEX, MAX_STEP_INDEX)
        prefs(context).edit().putInt("$KEY_STEP_PREFIX$reminderId", clamped).apply()
        stepsFlow.value = stepsFlow.value + (reminderId to clamped)
    }

    fun clearStep(context: Context, reminderId: Long) {
        ensureLoaded(context)
        prefs(context).edit()
            .remove("$KEY_STEP_PREFIX$reminderId")
            .remove("$KEY_ACTIVE_NOTIF_PREFIX$reminderId")
            .apply()
        stepsFlow.value = stepsFlow.value - reminderId
    }

    fun saveActiveNotification(
        context: Context,
        reminderId: Long,
        info: ActiveGuidedNotification
    ) {
        val serialized = listOf(
            info.notificationId.toString(),
            info.tankId.toString(),
            info.typeName,
            info.targetPct.toString(),
            info.drainedGallons?.toString().orEmpty(),
            if (info.no3Scaled) "1" else "0",
            if (info.isTest) "1" else "0",
            info.title
        ).joinToString("|")
        prefs(context).edit().putString("$KEY_ACTIVE_NOTIF_PREFIX$reminderId", serialized).apply()
    }

    fun getActiveNotification(context: Context, reminderId: Long): ActiveGuidedNotification? {
        val raw = prefs(context).getString("$KEY_ACTIVE_NOTIF_PREFIX$reminderId", null) ?: return null
        val parts = raw.split("|", limit = 8)
        if (parts.size < 8) return null
        return runCatching {
            ActiveGuidedNotification(
                notificationId = parts[0].toInt(),
                tankId = parts[1].toLong(),
                typeName = parts[2],
                targetPct = parts[3].toInt(),
                drainedGallons = parts[4].toDoubleOrNull(),
                no3Scaled = parts[5] == "1",
                isTest = parts[6] == "1",
                title = parts[7]
            )
        }.getOrNull()
    }
}
