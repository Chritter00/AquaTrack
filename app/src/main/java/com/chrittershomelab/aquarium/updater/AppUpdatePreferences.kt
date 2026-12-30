package com.chrittershomelab.aquarium.updater

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * Dedicated SharedPreferences store for GitHub Releases auto-updater state.
 * Kept separate from AquaTrack's user data backup prefs.
 */
class AppUpdatePreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isAutoCheckEnabled(): Boolean =
        prefs.getBoolean(KEY_AUTO_CHECK_ENABLED, true)

    fun setAutoCheckEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AUTO_CHECK_ENABLED, enabled) }
    }

    fun isIncludePrereleases(): Boolean =
        prefs.getBoolean(KEY_INCLUDE_PRERELEASES, true)

    fun setIncludePrereleases(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_INCLUDE_PRERELEASES, enabled) }
    }

    fun getLastCheckedMillis(): Long =
        prefs.getLong(KEY_LAST_CHECKED_MILLIS, 0L)

    fun setLastCheckedMillis(timestampMillis: Long) {
        prefs.edit { putLong(KEY_LAST_CHECKED_MILLIS, timestampMillis) }
    }

    fun isUpdateAvailable(): Boolean =
        prefs.getBoolean(KEY_UPDATE_AVAILABLE, false)

    fun getDismissedTag(): String? =
        prefs.getString(KEY_DISMISSED_TAG, null)?.takeIf { it.isNotBlank() }

    fun setDismissedTag(tagName: String?) {
        prefs.edit {
            if (tagName.isNullOrBlank()) remove(KEY_DISMISSED_TAG)
            else putString(KEY_DISMISSED_TAG, tagName)
        }
    }

    fun getLastNotifiedTag(): String? =
        prefs.getString(KEY_LAST_NOTIFIED_TAG, null)?.takeIf { it.isNotBlank() }

    fun setLastNotifiedTag(tagName: String?) {
        prefs.edit {
            if (tagName.isNullOrBlank()) remove(KEY_LAST_NOTIFIED_TAG)
            else putString(KEY_LAST_NOTIFIED_TAG, tagName)
        }
    }

    fun saveCheckResult(
        checkedAtMillis: Long,
        release: GitHubReleaseInfo?,
        updateAvailable: Boolean
    ) {
        prefs.edit {
            putLong(KEY_LAST_CHECKED_MILLIS, checkedAtMillis)
            putBoolean(KEY_UPDATE_AVAILABLE, updateAvailable)
            if (release != null) {
                putString(KEY_LATEST_TAG, release.tagName)
                putString(KEY_LATEST_NAME, release.releaseName)
                putString(KEY_LATEST_BODY, release.body)
                putString(KEY_LATEST_HTML_URL, release.htmlUrl)
                putBoolean(KEY_LATEST_PRERELEASE, release.isPrerelease)
                putBoolean(KEY_LATEST_DRAFT, release.isDraft)
                putString(KEY_LATEST_APK_NAME, release.apkAssetName)
                putString(KEY_LATEST_APK_URL, release.apkDownloadUrl)
                putLong(KEY_LATEST_APK_SIZE, release.apkSizeBytes)
                putString(KEY_LATEST_SHA256, release.sha256Digest)
                putString(KEY_LATEST_ASSET_ERROR, release.assetSelectionError)
            }
        }
    }

    fun getLatestRelease(): GitHubReleaseInfo? {
        val tagName = prefs.getString(KEY_LATEST_TAG, null)?.takeIf { it.isNotBlank() }
            ?: return null
        return GitHubReleaseInfo(
            tagName = tagName,
            releaseName = prefs.getString(KEY_LATEST_NAME, null) ?: tagName,
            body = prefs.getString(KEY_LATEST_BODY, "").orEmpty(),
            htmlUrl = prefs.getString(KEY_LATEST_HTML_URL, null)
                ?: AppUpdateParser.RELEASES_PAGE_URL,
            isPrerelease = prefs.getBoolean(KEY_LATEST_PRERELEASE, false),
            isDraft = prefs.getBoolean(KEY_LATEST_DRAFT, false),
            apkAssetName = prefs.getString(KEY_LATEST_APK_NAME, null),
            apkDownloadUrl = prefs.getString(KEY_LATEST_APK_URL, null),
            apkSizeBytes = prefs.getLong(KEY_LATEST_APK_SIZE, -1L),
            sha256Digest = prefs.getString(KEY_LATEST_SHA256, null),
            assetSelectionError = prefs.getString(KEY_LATEST_ASSET_ERROR, null)
        )
    }

    /**
     * Automatically clears a previously cached "update available" flag once the user
     * installs that version or newer.
     */
    fun clearPendingUpdateIfInstalled(currentVersionName: String): Boolean {
        val cachedRelease = getLatestRelease() ?: return false
        val stillNewer = AppUpdateParser.isNewerVersion(cachedRelease.tagName, currentVersionName)
        if (!stillNewer && isUpdateAvailable()) {
            prefs.edit {
                putBoolean(KEY_UPDATE_AVAILABLE, false)
                remove(KEY_DISMISSED_TAG)
            }
            return true
        }
        return false
    }

    fun getLastSeenVersionCode(): Int =
        prefs.getInt(KEY_LAST_SEEN_VERSION_CODE, -1)

    fun setLastSeenVersionCode(versionCode: Int) {
        prefs.edit { putInt(KEY_LAST_SEEN_VERSION_CODE, versionCode) }
    }

    fun getLastSeenVersionName(): String? =
        prefs.getString(KEY_LAST_SEEN_VERSION_NAME, null)?.takeIf { it.isNotBlank() }

    fun setLastSeenVersionName(versionName: String?) {
        prefs.edit {
            if (versionName.isNullOrBlank()) remove(KEY_LAST_SEEN_VERSION_NAME)
            else putString(KEY_LAST_SEEN_VERSION_NAME, versionName)
        }
    }

    fun saveLastSeenVersion(versionCode: Int, versionName: String) {
        prefs.edit {
            putInt(KEY_LAST_SEEN_VERSION_CODE, versionCode)
            putString(KEY_LAST_SEEN_VERSION_NAME, versionName)
        }
    }

    fun getCachedReleaseHistory(): List<ReleaseHistoryEntry> {
        val raw = prefs.getString(KEY_CACHED_RELEASE_HISTORY, null) ?: return emptyList()
        return AppUpdateParser.decodeReleaseHistoryJson(raw)
    }

    fun saveCachedReleaseHistory(
        releases: List<ReleaseHistoryEntry>,
        updatedAtMillis: Long = System.currentTimeMillis()
    ) {
        val encoded = AppUpdateParser.encodeReleaseHistoryJson(releases)
        prefs.edit {
            putString(KEY_CACHED_RELEASE_HISTORY, encoded)
            putLong(KEY_CACHED_RELEASE_HISTORY_UPDATED_MILLIS, updatedAtMillis)
        }
    }

    fun getCachedReleaseHistoryUpdatedMillis(): Long =
        prefs.getLong(KEY_CACHED_RELEASE_HISTORY_UPDATED_MILLIS, 0L)

    companion object {
        const val PREFS_NAME = "aquatrack_update_prefs"
        private const val KEY_AUTO_CHECK_ENABLED = "auto_check_enabled"
        private const val KEY_INCLUDE_PRERELEASES = "include_prereleases"
        private const val KEY_LAST_CHECKED_MILLIS = "last_checked_millis"
        private const val KEY_UPDATE_AVAILABLE = "update_available"
        private const val KEY_DISMISSED_TAG = "dismissed_tag"
        private const val KEY_LAST_NOTIFIED_TAG = "last_notified_tag"
        private const val KEY_LAST_SEEN_VERSION_CODE = "last_seen_version_code"
        private const val KEY_LAST_SEEN_VERSION_NAME = "last_seen_version_name"
        private const val KEY_CACHED_RELEASE_HISTORY = "cached_release_history_json"
        private const val KEY_CACHED_RELEASE_HISTORY_UPDATED_MILLIS = "cached_release_history_updated_millis"
        private const val KEY_LATEST_TAG = "latest_tag"
        private const val KEY_LATEST_NAME = "latest_name"
        private const val KEY_LATEST_BODY = "latest_body"
        private const val KEY_LATEST_HTML_URL = "latest_html_url"
        private const val KEY_LATEST_PRERELEASE = "latest_prerelease"
        private const val KEY_LATEST_DRAFT = "latest_draft"
        private const val KEY_LATEST_APK_NAME = "latest_apk_name"
        private const val KEY_LATEST_APK_URL = "latest_apk_url"
        private const val KEY_LATEST_APK_SIZE = "latest_apk_size"
        private const val KEY_LATEST_SHA256 = "latest_sha256"
        private const val KEY_LATEST_ASSET_ERROR = "latest_asset_error"
    }
}
