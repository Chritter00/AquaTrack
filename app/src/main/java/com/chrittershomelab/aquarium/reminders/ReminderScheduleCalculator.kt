package com.chrittershomelab.aquarium.reminders

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object ReminderScheduleCalculator {

    const val DEFAULT_REMINDER_HOUR = 20
    const val DEFAULT_REMINDER_MINUTE = 0

    fun extractLocalTime(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<Int, Int> {
        val localTime = Instant.ofEpochMilli(epochMillis)
            .atZone(zoneId)
            .toLocalTime()
        return localTime.hour to localTime.minute
    }

    /**
     * Computes the next due epoch millis using today's local date plus [dueInDays]
     * at [reminderHour]:[reminderMinute] in [zoneId].
     *
     * If [dueInDays] is 0 and that local time has already passed (or equals [nowMillis]),
     * the schedule bumps to tomorrow at the same time of day.
     */
    fun computeNextDueMillis(
        dueInDays: Int,
        reminderHour: Int,
        reminderMinute: Int,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val safeDays = dueInDays.coerceAtLeast(0)
        val safeHour = reminderHour.coerceIn(0, 23)
        val safeMinute = reminderMinute.coerceIn(0, 59)
        val nowInstant = Instant.ofEpochMilli(nowMillis)
        val today = nowInstant.atZone(zoneId).toLocalDate()
        val timeOfDay = LocalTime.of(safeHour, safeMinute)

        var candidate = ZonedDateTime.of(today.plusDays(safeDays.toLong()), timeOfDay, zoneId)
        if (safeDays == 0 && !candidate.toInstant().isAfter(nowInstant)) {
            candidate = ZonedDateTime.of(today.plusDays(1), timeOfDay, zoneId)
        }
        return candidate.toInstant().toEpochMilli()
    }

    /**
     * Keeps the local date of [existingDueMillis] and updates its time of day to
     * [reminderHour]:[reminderMinute] in [zoneId].
     */
    fun applyTimeToExistingDate(
        existingDueMillis: Long,
        reminderHour: Int,
        reminderMinute: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val safeHour = reminderHour.coerceIn(0, 23)
        val safeMinute = reminderMinute.coerceIn(0, 59)
        val existingDate = Instant.ofEpochMilli(existingDueMillis)
            .atZone(zoneId)
            .toLocalDate()
        return ZonedDateTime.of(existingDate, LocalTime.of(safeHour, safeMinute), zoneId)
            .toInstant()
            .toEpochMilli()
    }

    /**
     * Advances a completed reminder to the local date of [completedAtMillis] plus [repeatDays]
     * anchored strictly to [reminderHour]:[reminderMinute] in [zoneId].
     */
    fun computeCompletedRolloverMillis(
        repeatDays: Int,
        reminderHour: Int,
        reminderMinute: Int,
        completedAtMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val safeInterval = repeatDays.coerceAtLeast(1)
        val safeHour = reminderHour.coerceIn(0, 23)
        val safeMinute = reminderMinute.coerceIn(0, 59)
        val completedDate = Instant.ofEpochMilli(completedAtMillis)
            .atZone(zoneId)
            .toLocalDate()
        return ZonedDateTime.of(
            completedDate.plusDays(safeInterval.toLong()),
            LocalTime.of(safeHour, safeMinute),
            zoneId
        ).toInstant().toEpochMilli()
    }

    fun isTimePassedToday(
        reminderHour: Int,
        reminderMinute: Int,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        val safeHour = reminderHour.coerceIn(0, 23)
        val safeMinute = reminderMinute.coerceIn(0, 59)
        val nowInstant = Instant.ofEpochMilli(nowMillis)
        val today = nowInstant.atZone(zoneId).toLocalDate()
        val candidate = ZonedDateTime.of(today, LocalTime.of(safeHour, safeMinute), zoneId)
        return !candidate.toInstant().isAfter(nowInstant)
    }

    fun formatTimeOfDay(
        hour: Int,
        minute: Int,
        is24Hour: Boolean,
        locale: Locale = Locale.getDefault()
    ): String {
        val pattern = if (is24Hour) "HH:mm" else "h:mm a"
        val formatter = DateTimeFormatter.ofPattern(pattern, locale)
        return LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59)).format(formatter)
    }
}
