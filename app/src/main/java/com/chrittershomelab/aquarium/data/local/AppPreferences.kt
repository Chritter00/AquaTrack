package com.chrittershomelab.aquarium.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.chrittershomelab.aquarium.domain.HardnessUnit
import com.chrittershomelab.aquarium.domain.TankBioloadBannerState

/**
 * Lightweight persistent preference store for idempotent starter seeding,
 * last-selected tank, photo auto-prefetch, display unit preferences, and backup/restore state.
 */
class AppPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isInitialSampleTankSeeded(): Boolean =
        prefs.getBoolean(KEY_INITIAL_SAMPLE_TANK_SEEDED, false)

    fun setInitialSampleTankSeeded(seeded: Boolean) {
        prefs.edit { putBoolean(KEY_INITIAL_SAMPLE_TANK_SEEDED, seeded) }
    }

    fun getSelectedTankId(): Long? {
        val value = prefs.getLong(KEY_SELECTED_TANK_ID, -1L)
        return value.takeIf { it > 0L }
    }

    fun setSelectedTankId(tankId: Long?) {
        prefs.edit {
            if (tankId == null || tankId <= 0L) {
                remove(KEY_SELECTED_TANK_ID)
            } else {
                putLong(KEY_SELECTED_TANK_ID, tankId)
            }
        }
    }

    fun isAutoPrefetchPhotosEnabled(): Boolean =
        prefs.getBoolean(KEY_AUTO_PREFETCH_PHOTOS, true)

    fun setAutoPrefetchPhotosEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AUTO_PREFETCH_PHOTOS, enabled) }
    }

    fun getHardnessUnit(): HardnessUnit =
        HardnessUnit.fromKey(prefs.getString(KEY_HARDNESS_UNIT, null))

    fun setHardnessUnit(unit: HardnessUnit) {
        prefs.edit { putString(KEY_HARDNESS_UNIT, unit.name) }
    }

    fun isExperiencedKeeper(): Boolean =
        prefs.getBoolean(KEY_EXPERIENCED_KEEPER, false)

    fun setExperiencedKeeper(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_EXPERIENCED_KEEPER, enabled) }
    }

    fun getWaterChangeBannerDismissedTier(tankId: Long): String? =
        prefs.getString("$KEY_WC_BANNER_DISMISSED_PREFIX$tankId", null)

    fun setWaterChangeBannerDismissedTier(tankId: Long, tier: String?) {
        prefs.edit {
            if (tier.isNullOrBlank()) {
                remove("$KEY_WC_BANNER_DISMISSED_PREFIX$tankId")
            } else {
                putString("$KEY_WC_BANNER_DISMISSED_PREFIX$tankId", tier)
            }
        }
    }

    fun clearTankBannerState(tankId: Long) {
        prefs.edit {
            remove("$KEY_EXPERIENCED_KEEPER_TANK_PREFIX$tankId")
            remove("$KEY_WC_BANNER_DISMISSED_PREFIX$tankId")
        }
    }

    fun loadAllTankBannerStates(): Map<Long, TankBioloadBannerState> {
        val result = mutableMapOf<Long, TankBioloadBannerState>()
        for ((key, value) in prefs.all) {
            if (key.startsWith(KEY_WC_BANNER_DISMISSED_PREFIX)) {
                val tankId = key.removePrefix(KEY_WC_BANNER_DISMISSED_PREFIX).toLongOrNull() ?: continue
                val tier = value as? String
                val prev = result[tankId] ?: TankBioloadBannerState()
                result[tankId] = prev.copy(waterChangeBannerDismissedForTier = tier)
            }
        }
        return result
    }

    fun isPostRestoreSyncNeeded(): Boolean =
        prefs.getBoolean(KEY_POST_RESTORE_SYNC_NEEDED, false)

    fun clearPostRestoreSyncNeeded() {
        prefs.edit { putBoolean(KEY_POST_RESTORE_SYNC_NEEDED, false) }
    }

    fun getLastRestoreTimestampMillis(): Long =
        prefs.getLong(KEY_LAST_RESTORE_TIMESTAMP_MILLIS, 0L)

    fun isBackupQuotaExceeded(): Boolean =
        prefs.getBoolean(KEY_BACKUP_QUOTA_EXCEEDED, false)

    fun setBackupQuotaExceeded(exceeded: Boolean) {
        prefs.edit { putBoolean(KEY_BACKUP_QUOTA_EXCEEDED, exceeded) }
    }

    fun isCalendarSyncEnabled(): Boolean =
        prefs.getBoolean(KEY_CALENDAR_SYNC_ENABLED, false)

    fun setCalendarSyncEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_CALENDAR_SYNC_ENABLED, enabled) }
    }

    fun getTargetCalendarId(): Long? {
        val value = prefs.getLong(KEY_TARGET_CALENDAR_ID, -1L)
        return value.takeIf { it > 0L }
    }

    fun setTargetCalendarId(calendarId: Long?) {
        prefs.edit {
            if (calendarId == null || calendarId <= 0L) {
                remove(KEY_TARGET_CALENDAR_ID)
            } else {
                putLong(KEY_TARGET_CALENDAR_ID, calendarId)
            }
        }
    }

    companion object {
        const val PREFS_NAME = "aquatrack_prefs"
        const val KEY_INITIAL_SAMPLE_TANK_SEEDED = "initial_sample_tank_seeded"
        const val KEY_SELECTED_TANK_ID = "selected_tank_id"
        const val KEY_AUTO_PREFETCH_PHOTOS = "auto_prefetch_photos"
        const val KEY_HARDNESS_UNIT = "hardness_unit"
        const val KEY_EXPERIENCED_KEEPER = "experienced_keeper"
        const val KEY_EXPERIENCED_KEEPER_TANK_PREFIX = "experienced_keeper_tank_"
        const val KEY_WC_BANNER_DISMISSED_PREFIX = "wc_banner_dismissed_tier_tank_"
        const val KEY_POST_RESTORE_SYNC_NEEDED = "post_restore_sync_needed"
        const val KEY_LAST_RESTORE_TIMESTAMP_MILLIS = "last_restore_timestamp_millis"
        const val KEY_BACKUP_QUOTA_EXCEEDED = "backup_quota_exceeded"
        const val KEY_CALENDAR_SYNC_ENABLED = "calendar_sync_enabled"
        const val KEY_TARGET_CALENDAR_ID = "target_calendar_id"
    }
}
