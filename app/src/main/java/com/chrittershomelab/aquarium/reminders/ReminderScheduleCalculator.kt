package com.chrittershomelab.aquarium.reminders

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

object ReminderScheduleCalculator {

    const val DEFAULT_REMINDER_HOUR = 20
    const val DEFAULT_REMINDER_MINUTE = 0
    const val REPEAT_UNIT_DAYS = "DAYS"
    const val REPEAT_UNIT_WEEKS = "WEEKS"

    /** Display order Sun..Sat mapped to ISO-8601 [DayOfWeek]. */
    val WEEKDAY_OPTIONS: List<DayOfWeek> = listOf(
        DayOfWeek.SUNDAY,
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
        DayOfWeek.SATURDAY
    )

    fun normalizeRepeatUnit(raw: String?): String {
        return if (raw?.trim()?.uppercase(Locale.US) == REPEAT_UNIT_WEEKS) {
            REPEAT_UNIT_WEEKS
        } else {
            REPEAT_UNIT_DAYS
        }
    }

    fun dayOfWeekFromIso(isoValue: Int?): DayOfWeek? {
        if (isoValue == null || isoValue !in 1..7) return null
        return DayOfWeek.of(isoValue)
    }

    fun extractDayOfWeekIso(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Int {
        return Instant.ofEpochMilli(epochMillis)
            .atZone(zoneId)
            .toLocalDate()
            .dayOfWeek
            .value
    }

    fun computeEffectiveIntervalDays(
        isRepeating: Boolean,
        repeatInterval: Int,
        repeatUnit: String
    ): Int {
        if (!isRepeating) return 0
        val safeN = repeatInterval.coerceAtLeast(1)
        return if (normalizeRepeatUnit(repeatUnit) == REPEAT_UNIT_WEEKS) {
            safeN * 7
        } else {
            safeN
        }
    }

    fun inferRepeatFieldsFromLegacyInterval(intervalDays: Int): Triple<Boolean, Int, String> {
        return when {
            intervalDays <= 0 -> Triple(false, 1, REPEAT_UNIT_WEEKS)
            intervalDays % 7 == 0 -> Triple(true, (intervalDays / 7).coerceAtLeast(1), REPEAT_UNIT_WEEKS)
            else -> Triple(true, intervalDays, REPEAT_UNIT_DAYS)
        }
    }

    fun formatRepeatSummary(
        isRepeating: Boolean,
        repeatInterval: Int,
        repeatUnit: String,
        repeatDayOfWeek: Int?,
        intervalDays: Int = computeEffectiveIntervalDays(isRepeating, repeatInterval, repeatUnit),
        locale: Locale = Locale.getDefault()
    ): String {
        if (!isRepeating || intervalDays <= 0) {
            return "Does not repeat"
        }
        val normalizedUnit = normalizeRepeatUnit(repeatUnit)
        val safeInterval = repeatInterval.coerceAtLeast(1)
        return if (normalizedUnit == REPEAT_UNIT_WEEKS) {
            val dayLabel = dayOfWeekFromIso(repeatDayOfWeek)?.getDisplayName(TextStyle.SHORT, locale)
            val freq = if (safeInterval == 1) "Every week" else "Every $safeInterval weeks"
            if (dayLabel != null) "$freq on $dayLabel" else freq
        } else {
            if (safeInterval == 1) "Every day" else "Every $safeInterval days"
        }
    }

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
     * Computes the initial next due timestamp from [startDateMillis] taking weekday pinning
     * into account for weekly repeating reminders.
     */
    fun computeInitialNextDueMillis(
        startDateMillis: Long,
        reminderHour: Int,
        reminderMinute: Int,
        isRepeating: Boolean,
        repeatUnit: String,
        repeatDayOfWeek: Int?,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val safeHour = reminderHour.coerceIn(0, 23)
        val safeMinute = reminderMinute.coerceIn(0, 59)
        val baseDate = Instant.ofEpochMilli(startDateMillis)
            .atZone(zoneId)
            .toLocalDate()
        val targetDow = if (isRepeating && normalizeRepeatUnit(repeatUnit) == REPEAT_UNIT_WEEKS) {
            dayOfWeekFromIso(repeatDayOfWeek)
        } else {
            null
        }
        val targetDate = if (targetDow != null) {
            baseDate.with(TemporalAdjusters.nextOrSame(targetDow))
        } else {
            baseDate
        }
        return ZonedDateTime.of(targetDate, LocalTime.of(safeHour, safeMinute), zoneId)
            .toInstant()
            .toEpochMilli()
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

    /**
     * Weekday-aware rollover for completed repeating reminders. When [repeatUnit] is [REPEAT_UNIT_WEEKS]
     * and [repeatDayOfWeek] is set, the next due date is pinned to the chosen [DayOfWeek]
     * strictly after [completedAtMillis]'s local date, advancing by [repeatInterval] weeks.
     */
    fun computeCompletedRolloverMillis(
        repeatInterval: Int,
        repeatUnit: String,
        repeatDayOfWeek: Int?,
        fallbackIntervalDays: Int,
        reminderHour: Int,
        reminderMinute: Int,
        completedAtMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val normalizedUnit = normalizeRepeatUnit(repeatUnit)
        val targetDow = if (normalizedUnit == REPEAT_UNIT_WEEKS) {
            dayOfWeekFromIso(repeatDayOfWeek)
        } else {
            null
        }
        if (targetDow == null) {
            val days = if (normalizedUnit == REPEAT_UNIT_WEEKS) {
                repeatInterval.coerceAtLeast(1) * 7
            } else {
                repeatInterval.takeIf { it > 0 } ?: fallbackIntervalDays.coerceAtLeast(1)
            }
            return computeCompletedRolloverMillis(
                repeatDays = days,
                reminderHour = reminderHour,
                reminderMinute = reminderMinute,
                completedAtMillis = completedAtMillis,
                zoneId = zoneId
            )
        }
        val safeWeeks = repeatInterval.coerceAtLeast(1)
        val safeHour = reminderHour.coerceIn(0, 23)
        val safeMinute = reminderMinute.coerceIn(0, 59)
        val completedDate = Instant.ofEpochMilli(completedAtMillis)
            .atZone(zoneId)
            .toLocalDate()
        val nextMatchingDate = completedDate
            .with(TemporalAdjusters.next(targetDow))
            .plusWeeks((safeWeeks - 1).toLong())
        return ZonedDateTime.of(
            nextMatchingDate,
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

    /**
     * Combines the local calendar date of [startDateMillis] with [reminderHour]:[reminderMinute]
     * in [zoneId]. Does NOT override the selected date with today's date or past completions.
     */
    fun computeFromStartDate(
        startDateMillis: Long,
        reminderHour: Int,
        reminderMinute: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val safeHour = reminderHour.coerceIn(0, 23)
        val safeMinute = reminderMinute.coerceIn(0, 59)
        val startDate = Instant.ofEpochMilli(startDateMillis)
            .atZone(zoneId)
            .toLocalDate()
        return ZonedDateTime.of(startDate, LocalTime.of(safeHour, safeMinute), zoneId)
            .toInstant()
            .toEpochMilli()
    }

    /**
     * Converts a local-timezone epoch millis timestamp to UTC midnight epoch millis
     * suitable for Material 3 `DatePickerState(initialSelectedDateMillis = ...)`.
     */
    fun localMillisToUtcDateMillis(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val localDate = Instant.ofEpochMilli(epochMillis)
            .atZone(zoneId)
            .toLocalDate()
        return localDate.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
    }

    /**
     * Converts a Material 3 `DatePickerState.selectedDateMillis` (UTC midnight) to the
     * matching local calendar date at [reminderHour]:[reminderMinute] in [zoneId].
     */
    fun utcDateMillisToLocalMillis(
        utcDateMillis: Long,
        reminderHour: Int = DEFAULT_REMINDER_HOUR,
        reminderMinute: Int = DEFAULT_REMINDER_MINUTE,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val localDate = Instant.ofEpochMilli(utcDateMillis)
            .atZone(java.time.ZoneOffset.UTC)
            .toLocalDate()
        return ZonedDateTime.of(
            localDate,
            LocalTime.of(reminderHour.coerceIn(0, 23), reminderMinute.coerceIn(0, 59)),
            zoneId
        ).toInstant().toEpochMilli()
    }

    fun formatDate(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault()
    ): String {
        val formatter = DateTimeFormatter.ofPattern("MMM d, yyyy", locale)
        return Instant.ofEpochMilli(epochMillis)
            .atZone(zoneId)
            .toLocalDate()
            .format(formatter)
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
