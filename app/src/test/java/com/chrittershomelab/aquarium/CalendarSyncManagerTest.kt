package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.domain.model.ReminderType
import com.chrittershomelab.aquarium.reminders.CalendarSyncManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

class CalendarSyncManagerTest {

    @Test
    fun formatEventTitle_combinesTankAndTask() {
        assertEquals(
            "55g Planted - Weekly Water Change",
            CalendarSyncManager.formatEventTitle("55g Planted", "Weekly Water Change")
        )
        assertEquals(
            "Weekly Water Change",
            CalendarSyncManager.formatEventTitle("   ", "Weekly Water Change")
        )
    }

    @Test
    fun formatCompletedTitle_prependsCheckmarkOnce() {
        val once = CalendarSyncManager.formatCompletedTitle("55g Planted - Water Change")
        assertEquals("✓ 55g Planted - Water Change", once)
        assertEquals(once, CalendarSyncManager.formatCompletedTitle(once))
    }

    @Test
    fun formatEventDescription_includesTypeAndNotes() {
        val desc = CalendarSyncManager.formatEventDescription(
            type = ReminderType.WATER_CHANGE,
            notes = "Repeats every 7d\nTarget water change: 30-40%"
        )
        assertTrue(desc.contains("Task type: Water Change"))
        assertTrue(desc.contains("Repeats every 7d"))
        assertTrue(desc.contains("Target water change: 30-40%"))
        assertTrue(desc.contains("AquaTrack"))
    }

    @Test
    fun appendCompletedDescription_appendsTimestampAndOptionalNotes() {
        val updated = CalendarSyncManager.appendCompletedDescription(
            existingDescription = "Task type: Dosing",
            completedAtMillis = 1_700_000_000_000L,
            notes = "Dosed 5mL Easy Green",
            locale = Locale.US,
            timeZone = TimeZone.getTimeZone("UTC")
        )
        assertTrue(updated.startsWith("Task type: Dosing\n"))
        assertTrue(updated.contains("Completed at Nov 14, 2023 10:13 PM"))
        assertTrue(updated.endsWith("Notes: Dosed 5mL Easy Green"))
    }
}
