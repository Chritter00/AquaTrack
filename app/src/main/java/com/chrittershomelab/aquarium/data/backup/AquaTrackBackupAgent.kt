package com.chrittershomelab.aquarium.data.backup

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.app.backup.FullBackupDataOutput
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.content.edit
import com.chrittershomelab.aquarium.data.local.AppPreferences

/**
 * Custom Auto Backup agent (`android:fullBackupOnly="true"`) that records restore completion
 * and quota warnings without casting Application during Android's restricted backup process.
 */
class AquaTrackBackupAgent : BackupAgent() {

    override fun onBackup(
        oldState: ParcelFileDescriptor?,
        data: BackupDataOutput?,
        newState: ParcelFileDescriptor?
    ) {
        // Auto Backup handles files declaratively via @xml/backup_rules and @xml/data_extraction_rules.
    }

    override fun onRestore(
        data: BackupDataInput?,
        appVersionCode: Int,
        newState: ParcelFileDescriptor?
    ) {
        // Auto Backup handles file-based restoration via onRestoreFile / onRestoreFinished.
    }

    override fun onFullBackup(data: FullBackupDataOutput?) {
        if (data == null) return
        super.onFullBackup(data)
        getSharedPreferences(AppPreferences.PREFS_NAME, MODE_PRIVATE).edit {
            putBoolean(AppPreferences.KEY_BACKUP_QUOTA_EXCEEDED, false)
        }
    }

    override fun onQuotaExceeded(backupDataBytes: Long, quotaBytes: Long) {
        super.onQuotaExceeded(backupDataBytes, quotaBytes)
        Log.w(
            TAG,
            "Auto Backup quota exceeded ($backupDataBytes bytes > $quotaBytes bytes). Export JSON for full backup."
        )
        getSharedPreferences(AppPreferences.PREFS_NAME, MODE_PRIVATE).edit {
            putBoolean(AppPreferences.KEY_BACKUP_QUOTA_EXCEEDED, true)
        }
    }

    override fun onRestoreFinished() {
        super.onRestoreFinished()
        Log.i(TAG, "Auto Backup restore finished; marking post-restore sync needed.")
        getSharedPreferences(AppPreferences.PREFS_NAME, MODE_PRIVATE).edit {
            putBoolean(AppPreferences.KEY_POST_RESTORE_SYNC_NEEDED, true)
            putLong(AppPreferences.KEY_LAST_RESTORE_TIMESTAMP_MILLIS, System.currentTimeMillis())
        }
    }

    companion object {
        private const val TAG = "AquaTrackBackupAgent"
    }
}
