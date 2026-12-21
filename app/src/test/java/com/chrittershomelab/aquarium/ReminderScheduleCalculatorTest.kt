package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.reminders.ReminderScheduleCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class ReminderScheduleCalculatorTest {

    private val testZone: ZoneId = ZoneId.of("America/Chicago")

    @Test
    fun computeNextDueMillis_usesChosenTimeOnTargetLocalDate() {
        val now = ZonedDateTime.of(
            LocalDate.of(2026, 12, 19),
            LocalTime.of(15, 54),
            testZone
        ).toInstant().toEpochMilli()

        val result = ReminderScheduleCalculator.computeNextDueMillis(
            dueInDays = 3,
            reminderHour = 20,
            reminderMinute = 30,
            nowMillis = now,
            zoneId = testZone
        )
        val resultZdt = Instant.ofEpochMilli(result).atZone(testZone)

        assertEquals(LocalDate.of(2026, 12, 22), resultZdt.toLocalDate())
        assertEquals(LocalTime.of(20, 30), resultZdt.toLocalTime())
    }

    @Test
    fun computeNextDueMillis_dueTodayBeforeTargetTime_keepsToday() {
        val now = ZonedDateTime.of(
            LocalDate.of(2026, 12, 19),
            LocalTime.of(15, 54),
            testZone
        ).toInstant().toEpochMilli()

        val result = ReminderScheduleCalculator.computeNextDueMillis(
            dueInDays = 0,
            reminderHour = 20,
            reminderMinute = 30,
            nowMillis = now,
            zoneId = testZone
        )
        val resultZdt = Instant.ofEpochMilli(result).atZone(testZone)

        assertEquals(LocalDate.of(2026, 12, 19), resultZdt.toLocalDate())
        assertEquals(LocalTime.of(20, 30), resultZdt.toLocalTime())
    }

    @Test
    fun computeNextDueMillis_dueTodayAfterTargetTime_bumpsToTomorrow() {
        val now = ZonedDateTime.of(
            LocalDate.of(2026, 12, 19),
            LocalTime.of(21, 0),
            testZone
        ).toInstant().toEpochMilli()

        val result = ReminderScheduleCalculator.computeNextDueMillis(
            dueInDays = 0,
            reminderHour = 20,
            reminderMinute = 30,
            nowMillis = now,
            zoneId = testZone
        )
        val resultZdt = Instant.ofEpochMilli(result).atZone(testZone)

        assertEquals(LocalDate.of(2026, 12, 20), resultZdt.toLocalDate())
        assertEquals(LocalTime.of(20, 30), resultZdt.toLocalTime())
    }

    @Test
    fun computeNextDueMillis_dueTodayExactCurrentTime_bumpsToTomorrow() {
        val now = ZonedDateTime.of(
            LocalDate.of(2026, 12, 19),
            LocalTime.of(20, 30),
            testZone
        ).toInstant().toEpochMilli()

        val result = ReminderScheduleCalculator.computeNextDueMillis(
            dueInDays = 0,
            reminderHour = 20,
            reminderMinute = 30,
            nowMillis = now,
            zoneId = testZone
        )
        val resultZdt = Instant.ofEpochMilli(result).atZone(testZone)

        assertEquals(LocalDate.of(2026, 12, 20), resultZdt.toLocalDate())
        assertEquals(LocalTime.of(20, 30), resultZdt.toLocalTime())
    }

    @Test
    fun computeCompletedRolloverMillis_doesNotDriftWhenCompletedEarlyOrLate() {
        val earlyMorningCompletion = ZonedDateTime.of(
            LocalDate.of(2026, 12, 20),
            LocalTime.of(7, 12),
            testZone
        ).toInstant().toEpochMilli()

        val nextAfterEarly = ReminderScheduleCalculator.computeCompletedRolloverMillis(
            repeatDays = 7,
            reminderHour = 20,
            reminderMinute = 30,
            completedAtMillis = earlyMorningCompletion,
            zoneId = testZone
        )
        val earlyZdt = Instant.ofEpochMilli(nextAfterEarly).atZone(testZone)
        assertEquals(LocalDate.of(2026, 12, 27), earlyZdt.toLocalDate())
        assertEquals(LocalTime.of(20, 30), earlyZdt.toLocalTime())

        val lateNightCompletion = ZonedDateTime.of(
            LocalDate.of(2026, 12, 20),
            LocalTime.of(23, 45),
            testZone
        ).toInstant().toEpochMilli()

        val nextAfterLate = ReminderScheduleCalculator.computeCompletedRolloverMillis(
            repeatDays = 7,
            reminderHour = 20,
            reminderMinute = 30,
            completedAtMillis = lateNightCompletion,
            zoneId = testZone
        )
        val lateZdt = Instant.ofEpochMilli(nextAfterLate).atZone(testZone)
        assertEquals(LocalDate.of(2026, 12, 27), lateZdt.toLocalDate())
        assertEquals(LocalTime.of(20, 30), lateZdt.toLocalTime())
    }

    @Test
    fun applyTimeToExistingDate_preservesDateAndUpdatesTime() {
        val existing = ZonedDateTime.of(
            LocalDate.of(2026, 12, 25),
            LocalTime.of(15, 54, 42),
            testZone
        ).toInstant().toEpochMilli()

        val updated = ReminderScheduleCalculator.applyTimeToExistingDate(
            existingDueMillis = existing,
            reminderHour = 19,
            reminderMinute = 15,
            zoneId = testZone
        )
        val updatedZdt = Instant.ofEpochMilli(updated).atZone(testZone)

        assertEquals(LocalDate.of(2026, 12, 25), updatedZdt.toLocalDate())
        assertEquals(LocalTime.of(19, 15, 0), updatedZdt.toLocalTime())
    }

    @Test
    fun extractLocalTime_returnsHourAndMinuteInZone() {
        val timestamp = ZonedDateTime.of(
            LocalDate.of(2026, 12, 19),
            LocalTime.of(8, 45),
            testZone
        ).toInstant().toEpochMilli()

        assertEquals(8 to 45, ReminderScheduleCalculator.extractLocalTime(timestamp, testZone))
    }

    @Test
    fun isTimePassedToday_reflectsCurrentInstant() {
        val now = ZonedDateTime.of(
            LocalDate.of(2026, 12, 19),
            LocalTime.of(15, 0),
            testZone
        ).toInstant().toEpochMilli()

        assertTrue(ReminderScheduleCalculator.isTimePassedToday(14, 59, now, testZone))
        assertTrue(ReminderScheduleCalculator.isTimePassedToday(15, 0, now, testZone))
        assertFalse(ReminderScheduleCalculator.isTimePassedToday(15, 1, now, testZone))
    }

    @Test
    fun formatTimeOfDay_supports12And24HourFormats() {
        assertEquals(
            "8:30 PM",
            ReminderScheduleCalculator.formatTimeOfDay(20, 30, is24Hour = false, locale = Locale.US)
        )
        assertEquals(
            "20:30",
            ReminderScheduleCalculator.formatTimeOfDay(20, 30, is24Hour = true, locale = Locale.US)
        )
        assertEquals(
            "08:05",
            ReminderScheduleCalculator.formatTimeOfDay(8, 5, is24Hour = true, locale = Locale.US)
        )
    }
}
