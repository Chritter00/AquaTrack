package com.chrittershomelab.aquarium.reminders

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.util.Log
import androidx.core.content.ContextCompat
import com.chrittershomelab.aquarium.data.local.AppPreferences
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.domain.model.ReminderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class DeviceCalendar(
    val id: Long,
    val displayName: String,
    val accountName: String,
    val color: Int,
    val isPrimary: Boolean = false
)

/**
 * Helper for two-way-style Android [CalendarContract] sync of AquaTrack maintenance reminders.
 *
 * Sync writes scheduled tasks into a user-selected writable device calendar (Samsung Calendar,
 * Google Calendar, local calendar, etc.). All operations gracefully no-op and return null/false
 * when permissions are revoked, sync is disabled, or the provider rejects an operation.
 */
class CalendarSyncManager(
    context: Context,
    private val preferences: AppPreferences
) {
    private val appContext: Context = context.applicationContext

    fun hasPermissions(): Boolean = hasCalendarPermissions(appContext)

    /**
     * Queries [CalendarContract.Calendars.CONTENT_URI] for writable calendars on the device.
     */
    suspend fun listWritableCalendars(): List<DeviceCalendar> = withContext(Dispatchers.IO) {
        if (!hasPermissions()) return@withContext emptyList()

        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.CALENDAR_COLOR,
            CalendarContract.Calendars.IS_PRIMARY
        )
        val selection = "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?"
        val selectionArgs = arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString())

        val calendars = mutableListOf<DeviceCalendar>()
        try {
            appContext.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${CalendarContract.Calendars.IS_PRIMARY} DESC, ${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
                val accountIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_NAME)
                val colorIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_COLOR)
                val primaryIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.IS_PRIMARY)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIdx)
                    val displayName = cursor.getString(nameIdx).orEmpty().ifBlank { "Calendar $id" }
                    val accountName = cursor.getString(accountIdx).orEmpty()
                    val color = cursor.getInt(colorIdx)
                    val isPrimary = cursor.getInt(primaryIdx) == 1
                    calendars += DeviceCalendar(
                        id = id,
                        displayName = displayName,
                        accountName = accountName,
                        color = color,
                        isPrimary = isPrimary
                    )
                }
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Calendar permission denied while listing calendars", e)
            return@withContext emptyList()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to query writable calendars", e)
            return@withContext emptyList()
        }
        calendars
    }

    /**
     * Inserts a new calendar event or updates an existing one for [reminder].
     *
     * When [reminder.calendarEventId] is null (or [forceInsert] is true), inserts a new 30-minute
     * event starting at [reminder.nextDueMillis] and returns the new event ID.
     *
     * When [reminder.calendarEventId] is non-null and [forceInsert] is false, attempts to update
     * the existing event. If the event was deleted externally (0 rows updated), falls back to
     * inserting a new event and returns the new ID.
     */
    suspend fun upsertEvent(
        reminder: MaintenanceReminderEntity,
        tankName: String,
        notes: String = "",
        calendarIdOverride: Long? = null,
        forceInsert: Boolean = false
    ): Long? = withContext(Dispatchers.IO) {
        if (!preferences.isCalendarSyncEnabled() || !hasPermissions()) return@withContext null
        val targetCalendarId = calendarIdOverride ?: preferences.getTargetCalendarId()
            ?: return@withContext null

        val title = formatEventTitle(tankName = tankName, taskTitle = reminder.title)
        val description = formatEventDescription(type = reminder.type, notes = notes)
        val startMillis = reminder.nextDueMillis
        val endMillis = startMillis + DEFAULT_EVENT_DURATION_MILLIS
        val timeZoneId = TimeZone.getDefault().id

        val existingEventId = if (forceInsert) null else reminder.calendarEventId

        try {
            if (existingEventId != null && existingEventId > 0L) {
                val updateValues = ContentValues().apply {
                    put(CalendarContract.Events.DTSTART, startMillis)
                    put(CalendarContract.Events.DTEND, endMillis)
                    put(CalendarContract.Events.TITLE, title)
                    put(CalendarContract.Events.DESCRIPTION, description)
                    put(CalendarContract.Events.EVENT_TIMEZONE, timeZoneId)
                }
                val eventUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, existingEventId)
                val updatedRows = appContext.contentResolver.update(eventUri, updateValues, null, null)
                if (updatedRows > 0) {
                    return@withContext existingEventId
                }
            }

            val insertValues = ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID, targetCalendarId)
                put(CalendarContract.Events.DTSTART, startMillis)
                put(CalendarContract.Events.DTEND, endMillis)
                put(CalendarContract.Events.TITLE, title)
                put(CalendarContract.Events.DESCRIPTION, description)
                put(CalendarContract.Events.EVENT_TIMEZONE, timeZoneId)
            }
            val insertedUri = appContext.contentResolver.insert(
                CalendarContract.Events.CONTENT_URI,
                insertValues
            )
            insertedUri?.lastPathSegment?.toLongOrNull()
        } catch (e: SecurityException) {
            Log.w(TAG, "Calendar permission denied during upsertEvent", e)
            null
        } catch (e: Exception) {
            Log.w(TAG, "Failed to upsert calendar event for reminder ${reminder.id}", e)
            null
        }
    }

    /**
     * Updates the existing calendar event to prepend "✓ " to its title and append
     * "Completed at <timestamp>" to its description.
     */
    suspend fun markEventCompleted(
        eventId: Long?,
        title: String,
        tankName: String,
        completedAtMillis: Long = System.currentTimeMillis(),
        notes: String = ""
    ): Boolean = withContext(Dispatchers.IO) {
        if (eventId == null || eventId <= 0L) return@withContext false
        if (!preferences.isCalendarSyncEnabled() || !hasPermissions()) return@withContext false

        val eventUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
        try {
            var currentTitle: String? = null
            var currentDescription: String? = null

            appContext.contentResolver.query(
                eventUri,
                arrayOf(CalendarContract.Events.TITLE, CalendarContract.Events.DESCRIPTION),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    currentTitle = cursor.getString(0)
                    currentDescription = cursor.getString(1)
                } else {
                    return@withContext false
                }
            }

            val fallbackTitle = formatEventTitle(tankName = tankName, taskTitle = title)
            val updatedTitle = formatCompletedTitle(currentTitle?.takeIf { it.isNotBlank() } ?: fallbackTitle)
            val updatedDescription = appendCompletedDescription(
                existingDescription = currentDescription.orEmpty(),
                completedAtMillis = completedAtMillis,
                notes = notes
            )

            val values = ContentValues().apply {
                put(CalendarContract.Events.TITLE, updatedTitle)
                put(CalendarContract.Events.DESCRIPTION, updatedDescription)
            }
            appContext.contentResolver.update(eventUri, values, null, null) > 0
        } catch (e: SecurityException) {
            Log.w(TAG, "Calendar permission denied during markEventCompleted", e)
            false
        } catch (e: Exception) {
            Log.w(TAG, "Failed to mark calendar event $eventId completed", e)
            false
        }
    }

    /**
     * Deletes the calendar event with [eventId] from [CalendarContract.Events.CONTENT_URI].
     */
    suspend fun deleteEvent(eventId: Long?): Boolean = withContext(Dispatchers.IO) {
        if (eventId == null || eventId <= 0L) return@withContext false
        if (!hasPermissions()) return@withContext false

        try {
            val eventUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
            appContext.contentResolver.delete(eventUri, null, null) > 0
        } catch (e: SecurityException) {
            Log.w(TAG, "Calendar permission denied during deleteEvent", e)
            false
        } catch (e: Exception) {
            Log.w(TAG, "Failed to delete calendar event $eventId", e)
            false
        }
    }

    companion object {
        private const val TAG = "CalendarSyncManager"
        const val DEFAULT_EVENT_DURATION_MILLIS = 30L * 60L * 1000L
        const val COMPLETED_PREFIX = "✓ "

        val REQUIRED_PERMISSIONS = arrayOf(
            Manifest.permission.READ_CALENDAR,
            Manifest.permission.WRITE_CALENDAR
        )

        fun hasCalendarPermissions(context: Context): Boolean {
            return REQUIRED_PERMISSIONS.all { permission ->
                ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
            }
        }

        internal fun formatEventTitle(tankName: String, taskTitle: String): String {
            val cleanTank = tankName.trim()
            val cleanTask = taskTitle.trim()
            return if (cleanTank.isNotEmpty()) "$cleanTank - $cleanTask" else cleanTask
        }

        internal fun formatCompletedTitle(baseTitle: String): String {
            val trimmed = baseTitle.trim()
            return if (trimmed.startsWith(COMPLETED_PREFIX)) trimmed else "$COMPLETED_PREFIX$trimmed"
        }

        internal fun formatEventDescription(type: ReminderType, notes: String = ""): String {
            val lines = mutableListOf("Task type: ${type.displayName}")
            val cleanNotes = notes.trim()
            if (cleanNotes.isNotEmpty()) {
                lines += cleanNotes
            }
            lines += "Managed by AquaTrack"
            return lines.joinToString("\n")
        }

        internal fun appendCompletedDescription(
            existingDescription: String,
            completedAtMillis: Long,
            notes: String = "",
            locale: Locale = Locale.getDefault(),
            timeZone: TimeZone = TimeZone.getDefault()
        ): String {
            val formatter = SimpleDateFormat("MMM d, yyyy h:mm a", locale).apply {
                this.timeZone = timeZone
            }
            val timestamp = formatter.format(Date(completedAtMillis))
            val parts = mutableListOf<String>()
            val existing = existingDescription.trim()
            if (existing.isNotEmpty()) {
                parts += existing
            }
            parts += "Completed at $timestamp"
            val cleanNotes = notes.trim()
            if (cleanNotes.isNotEmpty()) {
                parts += "Notes: $cleanNotes"
            }
            return parts.joinToString("\n")
        }
    }
}
