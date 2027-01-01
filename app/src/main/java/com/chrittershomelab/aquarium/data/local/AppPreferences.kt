package com.chrittershomelab.aquarium.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.chrittershomelab.aquarium.domain.HardnessUnit
import com.chrittershomelab.aquarium.domain.TankBioloadBannerState
import com.chrittershomelab.aquarium.domain.TemperatureUnit
import com.chrittershomelab.aquarium.domain.VolumeUnit
import com.chrittershomelab.aquarium.domain.WaterChangeMethod
import com.chrittershomelab.aquarium.reminders.ConfigurableNotificationStyle

/**
 * Lightweight persistent preference store for idempotent starter seeding,
 * last-selected tank, photo auto-prefetch, display unit preferences, and backup/restore state.
 */
class AppPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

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

    fun hasCompletedOnboarding(): Boolean =
        prefs.getBoolean(KEY_HAS_COMPLETED_ONBOARDING, false)

    fun setHasCompletedOnboarding(completed: Boolean) {
        prefs.edit { putBoolean(KEY_HAS_COMPLETED_ONBOARDING, completed) }
    }

    fun getVolumeUnit(): VolumeUnit =
        VolumeUnit.fromKey(prefs.getString(KEY_VOLUME_UNIT, null))

    fun setVolumeUnit(unit: VolumeUnit) {
        prefs.edit { putString(KEY_VOLUME_UNIT, unit.name) }
    }

    fun getTemperatureUnit(): TemperatureUnit =
        TemperatureUnit.fromKey(prefs.getString(KEY_TEMPERATURE_UNIT, null))

    fun setTemperatureUnit(unit: TemperatureUnit) {
        prefs.edit { putString(KEY_TEMPERATURE_UNIT, unit.name) }
    }

    fun isLocalAlertsEnabled(): Boolean =
        prefs.getBoolean(KEY_LOCAL_ALERTS_ENABLED, true)

    fun setLocalAlertsEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_LOCAL_ALERTS_ENABLED, enabled) }
    }

    fun getHardnessUnit(): HardnessUnit =
        HardnessUnit.fromKey(prefs.getString(KEY_HARDNESS_UNIT, null))

    fun setHardnessUnit(unit: HardnessUnit) {
        prefs.edit { putString(KEY_HARDNESS_UNIT, unit.name) }
    }

    fun getWaterChangeMethod(): WaterChangeMethod =
        WaterChangeMethod.fromKey(prefs.getString(KEY_WATER_CHANGE_METHOD, null))

    fun setWaterChangeMethod(method: WaterChangeMethod) {
        prefs.edit { putString(KEY_WATER_CHANGE_METHOD, method.name) }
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
            remove("$KEY_DISMISSED_CONFLICTS_PREFIX$tankId")
        }
    }

    fun getDismissedConflictSignatures(tankId: Long): Set<String> =
        prefs.getStringSet("$KEY_DISMISSED_CONFLICTS_PREFIX$tankId", null)?.toSet() ?: emptySet()

    fun addDismissedConflictSignatures(tankId: Long, signatures: Set<String>) {
        if (signatures.isEmpty()) return
        val existing = getDismissedConflictSignatures(tankId)
        val merged = (existing + signatures).toSet()
        prefs.edit {
            putStringSet("$KEY_DISMISSED_CONFLICTS_PREFIX$tankId", merged)
        }
    }

    fun loadAllDismissedConflictSignatures(): Map<Long, Set<String>> {
        val result = mutableMapOf<Long, Set<String>>()
        for ((key, value) in prefs.all) {
            if (key.startsWith(KEY_DISMISSED_CONFLICTS_PREFIX)) {
                val tankId = key.removePrefix(KEY_DISMISSED_CONFLICTS_PREFIX).toLongOrNull() ?: continue
                @Suppress("UNCHECKED_CAST")
                val set = (value as? Set<String>)?.toSet().orEmpty()
                if (set.isNotEmpty()) {
                    result[tankId] = set
                }
            }
        }
        return result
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

    fun hasSeenCalendarSyncNotice(): Boolean =
        prefs.getBoolean(KEY_HAS_SEEN_CALENDAR_SYNC_NOTICE, false)

    fun setHasSeenCalendarSyncNotice(seen: Boolean) {
        prefs.edit { putBoolean(KEY_HAS_SEEN_CALENDAR_SYNC_NOTICE, seen) }
    }

    fun getSelectedPhotoUrlOverride(speciesId: Long): String? =
        prefs.getString("$KEY_SELECTED_PHOTO_URL_OVERRIDE_PREFIX$speciesId", null)
            ?.takeIf { it.isNotBlank() }

    fun setSelectedPhotoUrlOverride(speciesId: Long, url: String?) {
        prefs.edit {
            val trimmed = url?.trim()
            if (trimmed.isNullOrEmpty()) {
                remove("$KEY_SELECTED_PHOTO_URL_OVERRIDE_PREFIX$speciesId")
            } else {
                putString("$KEY_SELECTED_PHOTO_URL_OVERRIDE_PREFIX$speciesId", trimmed)
            }
        }
    }

    fun getSelectedPhotoUrlOverrideByKey(cacheKey: String): String? {
        val normalized = cacheKey.trim()
        if (normalized.isEmpty()) return null
        return prefs.getString("$KEY_SELECTED_PHOTO_URL_OVERRIDE_KEY_PREFIX$normalized", null)
            ?.takeIf { it.isNotBlank() }
    }

    fun setSelectedPhotoUrlOverrideByKey(cacheKey: String, url: String?) {
        val normalized = cacheKey.trim()
        if (normalized.isEmpty()) return
        prefs.edit {
            val trimmed = url?.trim()
            if (trimmed.isNullOrEmpty()) {
                remove("$KEY_SELECTED_PHOTO_URL_OVERRIDE_KEY_PREFIX$normalized")
            } else {
                putString("$KEY_SELECTED_PHOTO_URL_OVERRIDE_KEY_PREFIX$normalized", trimmed)
            }
        }
    }

    fun getSpeciesPhotoUpdatedAt(speciesId: Long): Long =
        prefs.getLong("$KEY_SPECIES_PHOTO_UPDATED_AT_PREFIX$speciesId", 0L)

    fun setSpeciesPhotoUpdatedAt(speciesId: Long, updatedAt: Long) {
        prefs.edit {
            if (updatedAt <= 0L) {
                remove("$KEY_SPECIES_PHOTO_UPDATED_AT_PREFIX$speciesId")
            } else {
                putLong("$KEY_SPECIES_PHOTO_UPDATED_AT_PREFIX$speciesId", updatedAt)
            }
        }
    }

    fun getLastWaterChangeAdditives(tankId: Long): String =
        prefs.getString("$KEY_LAST_WC_ADDITIVES_PREFIX$tankId", null).orEmpty()

    fun setLastWaterChangeAdditives(tankId: Long, additives: String) {
        prefs.edit {
            val trimmed = additives.trim()
            if (trimmed.isEmpty()) {
                remove("$KEY_LAST_WC_ADDITIVES_PREFIX$tankId")
            } else {
                putString("$KEY_LAST_WC_ADDITIVES_PREFIX$tankId", trimmed)
            }
        }
    }

    fun hasBackfilledLegacyWaterChanges(): Boolean =
        prefs.getBoolean(KEY_BACKFILLED_LEGACY_WATER_CHANGES, false)

    fun setBackfilledLegacyWaterChanges(completed: Boolean) {
        prefs.edit { putBoolean(KEY_BACKFILLED_LEGACY_WATER_CHANGES, completed) }
    }

    fun getWaterChangeNotificationStyle(): ConfigurableNotificationStyle =
        ConfigurableNotificationStyle.fromKey(prefs.getString(KEY_WATER_CHANGE_NOTIFICATION_STYLE, null))

    fun setWaterChangeNotificationStyle(style: ConfigurableNotificationStyle) {
        prefs.edit { putString(KEY_WATER_CHANGE_NOTIFICATION_STYLE, style.storageKey) }
    }

    fun getWaterTestNotificationStyle(): ConfigurableNotificationStyle =
        ConfigurableNotificationStyle.fromKey(prefs.getString(KEY_WATER_TEST_NOTIFICATION_STYLE, null))

    fun setWaterTestNotificationStyle(style: ConfigurableNotificationStyle) {
        prefs.edit { putString(KEY_WATER_TEST_NOTIFICATION_STYLE, style.storageKey) }
    }

    fun isMoonlightModeEnabled(): Boolean =
        prefs.getBoolean(KEY_MOONLIGHT_MODE_ENABLED, false)

    fun setMoonlightModeEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_MOONLIGHT_MODE_ENABLED, enabled) }
    }

    fun isMoonlightSwitchUnlocked(): Boolean =
        prefs.getBoolean(KEY_MOONLIGHT_SWITCH_UNLOCKED, false)

    fun setMoonlightSwitchUnlocked(unlocked: Boolean) {
        prefs.edit { putBoolean(KEY_MOONLIGHT_SWITCH_UNLOCKED, unlocked) }
    }

    fun hasShownCycleCompleteBubbles(tankId: Long): Boolean =
        prefs.getBoolean("$KEY_CYCLE_COMPLETE_BUBBLES_PREFIX$tankId", false)

    fun setCycleCompleteBubblesShown(tankId: Long, shown: Boolean = true) {
        prefs.edit { putBoolean("$KEY_CYCLE_COMPLETE_BUBBLES_PREFIX$tankId", shown) }
    }

    fun hasShown100WaterChangesBubbles(): Boolean =
        prefs.getBoolean(KEY_100_WATER_CHANGES_BUBBLES_SHOWN, false)

    fun set100WaterChangesBubblesShown(shown: Boolean = true) {
        prefs.edit { putBoolean(KEY_100_WATER_CHANGES_BUBBLES_SHOWN, shown) }
    }

    fun getLastOpenedAtMillis(): Long =
        prefs.getLong(KEY_LAST_OPENED_AT_MILLIS, 0L)

    fun setLastOpenedAtMillis(timestampMillis: Long) {
        prefs.edit { putLong(KEY_LAST_OPENED_AT_MILLIS, timestampMillis) }
    }

    companion object {
        const val PREFS_NAME = "aquatrack_prefs"
        const val KEY_HAS_COMPLETED_ONBOARDING = "has_completed_onboarding"
        const val KEY_VOLUME_UNIT = "volume_unit"
        const val KEY_TEMPERATURE_UNIT = "temperature_unit"
        const val KEY_LOCAL_ALERTS_ENABLED = "local_alerts_enabled"
        const val KEY_SELECTED_TANK_ID = "selected_tank_id"
        const val KEY_AUTO_PREFETCH_PHOTOS = "auto_prefetch_photos"
        const val KEY_HARDNESS_UNIT = "hardness_unit"
        const val KEY_WATER_CHANGE_METHOD = "water_change_method"
        const val KEY_EXPERIENCED_KEEPER = "experienced_keeper"
        const val KEY_EXPERIENCED_KEEPER_TANK_PREFIX = "experienced_keeper_tank_"
        const val KEY_WC_BANNER_DISMISSED_PREFIX = "wc_banner_dismissed_tier_tank_"
        const val KEY_DISMISSED_CONFLICTS_PREFIX = "dismissed_conflicts_tank_"
        const val KEY_POST_RESTORE_SYNC_NEEDED = "post_restore_sync_needed"
        const val KEY_LAST_RESTORE_TIMESTAMP_MILLIS = "last_restore_timestamp_millis"
        const val KEY_BACKUP_QUOTA_EXCEEDED = "backup_quota_exceeded"
        const val KEY_CALENDAR_SYNC_ENABLED = "calendar_sync_enabled"
        const val KEY_TARGET_CALENDAR_ID = "target_calendar_id"
        const val KEY_HAS_SEEN_CALENDAR_SYNC_NOTICE = "has_seen_calendar_sync_notice"
        const val KEY_SELECTED_PHOTO_URL_OVERRIDE_PREFIX = "selected_photo_url_override_"
        const val KEY_SELECTED_PHOTO_URL_OVERRIDE_KEY_PREFIX = "selected_photo_url_override_key_"
        const val KEY_SPECIES_PHOTO_UPDATED_AT_PREFIX = "species_photo_updated_at_"
        const val KEY_LAST_WC_ADDITIVES_PREFIX = "last_wc_additives_tank_"
        const val KEY_BACKFILLED_LEGACY_WATER_CHANGES = "backfilled_legacy_water_changes_v1"
        const val KEY_WATER_CHANGE_NOTIFICATION_STYLE = "water_change_notification_style"
        const val KEY_WATER_TEST_NOTIFICATION_STYLE = "water_test_notification_style"
        const val KEY_MOONLIGHT_MODE_ENABLED = "easter_egg_moonlight_mode_enabled"
        const val KEY_MOONLIGHT_SWITCH_UNLOCKED = "easter_egg_moonlight_switch_unlocked"
        const val KEY_CYCLE_COMPLETE_BUBBLES_PREFIX = "easter_egg_cycle_bubbles_tank_"
        const val KEY_100_WATER_CHANGES_BUBBLES_SHOWN = "easter_egg_100_wc_bubbles_shown"
        const val KEY_LAST_OPENED_AT_MILLIS = "last_opened_at_millis"
    }
}
