package com.chrittershomelab.aquarium.data.sync

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.net.URI

/**
 * SharedPreferences store for self-hosted Docker backup & sync configuration.
 * Keeps [PREFS_NAME] as `aquatrack_dev_sync_prefs` so existing configurations carry over.
 */
class SyncPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        migrateLegacyServerUrlIfNeeded()
    }

    /**
     * Migrates a legacy single [KEY_SERVER_URL] entry into either [KEY_LOCAL_SERVER_URL]
     * (if it looks like a LAN/private IP or HTTP URL) or [KEY_REMOTE_SERVER_URL]
     * (if it looks like a public domain / HTTPS URL).
     */
    private fun migrateLegacyServerUrlIfNeeded() {
        val alreadyMigrated = prefs.getBoolean(KEY_MIGRATED_DUAL_URLS, false) ||
            prefs.contains(KEY_LOCAL_SERVER_URL) ||
            prefs.contains(KEY_REMOTE_SERVER_URL)
        if (alreadyMigrated) return

        val legacyUrl = prefs.getString(KEY_SERVER_URL, null)
            ?.let(::normalizeBaseUrl)
            ?.takeIf { it.isNotEmpty() }

        prefs.edit {
            if (legacyUrl != null) {
                if (isLikelyLocalUrl(legacyUrl)) {
                    putString(KEY_LOCAL_SERVER_URL, legacyUrl)
                    putString(KEY_REMOTE_SERVER_URL, "")
                } else {
                    putString(KEY_LOCAL_SERVER_URL, "")
                    putString(KEY_REMOTE_SERVER_URL, legacyUrl)
                }
            }
            putBoolean(KEY_MIGRATED_DUAL_URLS, true)
        }
    }

    fun getLocalServerUrl(): String =
        normalizeBaseUrl(prefs.getString(KEY_LOCAL_SERVER_URL, DEFAULT_LOCAL_SERVER_URL).orEmpty())

    fun setLocalServerUrl(url: String) {
        prefs.edit {
            putString(KEY_LOCAL_SERVER_URL, normalizeBaseUrl(url))
            putBoolean(KEY_MIGRATED_DUAL_URLS, true)
        }
    }

    fun getRemoteServerUrl(): String =
        normalizeBaseUrl(prefs.getString(KEY_REMOTE_SERVER_URL, DEFAULT_REMOTE_SERVER_URL).orEmpty())

    fun setRemoteServerUrl(url: String) {
        prefs.edit {
            putString(KEY_REMOTE_SERVER_URL, normalizeBaseUrl(url))
            putBoolean(KEY_MIGRATED_DUAL_URLS, true)
        }
    }

    fun getHomeWifiSsid(): String =
        normalizeSsid(prefs.getString(KEY_HOME_WIFI_SSID, "").orEmpty())

    fun setHomeWifiSsid(ssid: String) {
        prefs.edit { putString(KEY_HOME_WIFI_SSID, normalizeSsid(ssid)) }
    }

    @Deprecated("Use getLocalServerUrl() and getRemoteServerUrl() instead.")
    fun getServerUrl(): String {
        val local = getLocalServerUrl()
        val remote = getRemoteServerUrl()
        return local.ifEmpty { remote }
    }

    @Deprecated("Use setLocalServerUrl() or setRemoteServerUrl() instead.")
    fun setServerUrl(url: String) {
        val normalized = normalizeBaseUrl(url)
        prefs.edit { putString(KEY_SERVER_URL, normalized) }
        if (normalized.isEmpty()) return
        if (isLikelyLocalUrl(normalized)) {
            setLocalServerUrl(normalized)
        } else {
            setRemoteServerUrl(normalized)
        }
    }

    fun getApiKey(): String =
        prefs.getString(KEY_API_KEY, DEFAULT_API_KEY)?.trim().orEmpty()

    fun setApiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        prefs.edit { putString(KEY_API_KEY, trimmed) }
    }

    fun hasConfiguredApiKey(): Boolean =
        isApiKeyConfigured(prefs.getString(KEY_API_KEY, null).orEmpty())

    fun isSetupPromptDismissed(): Boolean =
        prefs.getBoolean(KEY_SETUP_PROMPT_DISMISSED, false)

    fun setSetupPromptDismissed(dismissed: Boolean) {
        prefs.edit { putBoolean(KEY_SETUP_PROMPT_DISMISSED, dismissed) }
    }

    fun getLastSyncTimestamp(): Long =
        prefs.getLong(KEY_LAST_SYNC_TIMESTAMP, 0L)

    fun setLastSyncTimestamp(timestamp: Long) {
        prefs.edit { putLong(KEY_LAST_SYNC_TIMESTAMP, timestamp) }
    }

    fun getLastPullTimestamp(): Long =
        prefs.getLong(KEY_LAST_PULL_TIMESTAMP, 0L)

    fun setLastPullTimestamp(timestamp: Long) {
        prefs.edit { putLong(KEY_LAST_PULL_TIMESTAMP, timestamp) }
    }

    fun getLastUploadedPhotoTimestamp(tankId: Long): Long =
        prefs.getLong(photoUploadKey(tankId), 0L)

    fun setLastUploadedPhotoTimestamp(tankId: Long, timestamp: Long) {
        prefs.edit { putLong(photoUploadKey(tankId), timestamp) }
    }

    fun hasUnsyncedChanges(): Boolean =
        prefs.getBoolean(KEY_HAS_UNSYNCED_CHANGES, false)

    fun setHasUnsyncedChanges(dirty: Boolean) {
        prefs.edit { putBoolean(KEY_HAS_UNSYNCED_CHANGES, dirty) }
    }

    private fun photoUploadKey(tankId: Long): String = "${KEY_PHOTO_UPLOAD_PREFIX}$tankId"

    companion object {
        const val PREFS_NAME = "aquatrack_dev_sync_prefs"
        const val DEFAULT_LOCAL_SERVER_URL = ""
        const val DEFAULT_REMOTE_SERVER_URL = ""
        const val DEFAULT_SERVER_URL = DEFAULT_LOCAL_SERVER_URL
        const val DEFAULT_API_KEY = ""

        const val KEY_SERVER_URL = "sync_server_url"
        const val KEY_LOCAL_SERVER_URL = "sync_local_server_url"
        const val KEY_REMOTE_SERVER_URL = "sync_remote_server_url"
        const val KEY_HOME_WIFI_SSID = "sync_home_wifi_ssid"
        const val KEY_MIGRATED_DUAL_URLS = "sync_migrated_dual_urls"
        const val KEY_API_KEY = "sync_api_key"
        const val KEY_LAST_SYNC_TIMESTAMP = "last_sync_timestamp"
        const val KEY_LAST_PULL_TIMESTAMP = "last_pull_timestamp"
        const val KEY_HAS_UNSYNCED_CHANGES = "has_unsynced_changes"
        const val KEY_PHOTO_UPLOAD_PREFIX = "tank_photo_uploaded_at_"
        const val KEY_SETUP_PROMPT_DISMISSED = "sync_setup_prompt_dismissed"

        /**
         * Returns true when [apiKey] is non-blank.
         */
        fun isApiKeyConfigured(apiKey: String): Boolean =
            apiKey.trim().isNotEmpty()

        /**
         * Trims whitespace and strips any trailing slashes before appending `/api/...`.
         */
        fun normalizeBaseUrl(rawUrl: String): String =
            rawUrl.trim().trimEnd('/')

        /**
         * Strips surrounding double quotes and trims whitespace from a Wi-Fi SSID.
         */
        fun normalizeSsid(rawSsid: String): String =
            rawSsid.trim().removePrefix("\"").removeSuffix("\"").trim()

        /**
         * Returns true when [rawUrl] appears to target a local/LAN server (HTTP scheme or
         * private/loopback/mDNS hostname) rather than a public HTTPS remote address.
         */
        fun isLikelyLocalUrl(rawUrl: String): Boolean {
            val normalized = normalizeBaseUrl(rawUrl)
            if (normalized.isEmpty()) return false
            val lower = normalized.lowercase()
            if (lower.startsWith("http://")) return true

            val host = runCatching { URI(normalized).host?.lowercase() }.getOrNull().orEmpty()
            if (host.isEmpty()) return false
            if (host == "localhost" || host == "127.0.0.1" || host == "::1") return true
            if (host.endsWith(".local") || host.endsWith(".lan") || host.endsWith(".home") || host.endsWith(".internal")) {
                return true
            }
            return isPrivateIpv4(host)
        }

        private fun isPrivateIpv4(host: String): Boolean {
            val parts = host.split('.')
            if (parts.size != 4) return false
            val octets = parts.map { it.toIntOrNull() ?: return false }
            if (octets.any { it !in 0..255 }) return false
            return when {
                octets[0] == 10 -> true
                octets[0] == 127 -> true
                octets[0] == 192 && octets[1] == 168 -> true
                octets[0] == 172 && octets[1] in 16..31 -> true
                octets[0] == 169 && octets[1] == 254 -> true
                else -> false
            }
        }
    }
}
