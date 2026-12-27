package com.chrittershomelab.aquarium.data.sync

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * SharedPreferences store for self-hosted Docker backup & sync configuration.
 * Keeps [PREFS_NAME] as `aquatrack_dev_sync_prefs` so existing configurations carry over.
 */
class SyncPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getServerUrl(): String =
        normalizeBaseUrl(prefs.getString(KEY_SERVER_URL, DEFAULT_SERVER_URL) ?: DEFAULT_SERVER_URL)

    fun setServerUrl(url: String) {
        prefs.edit { putString(KEY_SERVER_URL, normalizeBaseUrl(url)) }
    }

    fun getApiKey(): String {
        val stored = prefs.getString(KEY_API_KEY, DEFAULT_API_KEY)?.trim()
        return if (stored.isNullOrEmpty()) DEFAULT_API_KEY else stored
    }

    fun setApiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        prefs.edit { putString(KEY_API_KEY, trimmed.ifEmpty { DEFAULT_API_KEY }) }
    }

    fun getLastSyncTimestamp(): Long =
        prefs.getLong(KEY_LAST_SYNC_TIMESTAMP, 0L)

    fun setLastSyncTimestamp(timestamp: Long) {
        prefs.edit { putLong(KEY_LAST_SYNC_TIMESTAMP, timestamp) }
    }

    fun getLastUploadedPhotoTimestamp(tankId: Long): Long =
        prefs.getLong(photoUploadKey(tankId), 0L)

    fun setLastUploadedPhotoTimestamp(tankId: Long, timestamp: Long) {
        prefs.edit { putLong(photoUploadKey(tankId), timestamp) }
    }

    private fun photoUploadKey(tankId: Long): String = "${KEY_PHOTO_UPLOAD_PREFIX}$tankId"

    companion object {
        const val PREFS_NAME = "aquatrack_dev_sync_prefs"
        const val DEFAULT_SERVER_URL = "http://192.168.1.50:8112"
        const val DEFAULT_API_KEY = "aquatrack"

        const val KEY_SERVER_URL = "sync_server_url"
        const val KEY_API_KEY = "sync_api_key"
        const val KEY_LAST_SYNC_TIMESTAMP = "last_sync_timestamp"
        const val KEY_PHOTO_UPLOAD_PREFIX = "tank_photo_uploaded_at_"

        /**
         * Trims whitespace and strips any trailing slashes before appending `/api/...`.
         */
        fun normalizeBaseUrl(rawUrl: String): String =
            rawUrl.trim().trimEnd('/')
    }
}
