package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.domain.GuidedMaintenanceCalculator
import com.chrittershomelab.aquarium.domain.model.ReminderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GuidedMaintenanceCalculatorTest {

    private fun waterChangeReminder(
        minPercent: Int? = null,
        maxPercent: Int? = null,
        adjustForNitrates: Boolean = true
    ) = MaintenanceReminderEntity(
        id = 1L,
        tankId = 10L,
        title = "Weekly Water Change",
        type = ReminderType.WATER_CHANGE,
        intervalDays = 7,
        nextDueMillis = 0L,
        waterChangeMinPercent = minPercent,
        waterChangeMaxPercent = maxPercent,
        adjustForNitrates = adjustForNitrates
    )

    @Test
    fun primeDosingUses5MlPer50Gallons() {
        val full75 = GuidedMaintenanceCalculator.calculatePrimeDoseMl(75.0)
        assertEquals(7.5, full75, 0.001)
        assertEquals("7.5 mL", GuidedMaintenanceCalculator.formatPrimeMl(full75))

        val bucket35PctOf75 = GuidedMaintenanceCalculator.calculatePrimeDoseMl(75.0 * 0.35)
        assertEquals(2.625, bucket35PctOf75, 0.001)
        assertEquals("2.6 mL", GuidedMaintenanceCalculator.formatPrimeMl(bucket35PctOf75))
    }

    @Test
    fun blankRangeDefaultsTo35To45AndScalesWithNitrate() {
        val reminder = waterChangeReminder(minPercent = null, maxPercent = null, adjustForNitrates = true)

        val highNo3 = GuidedMaintenanceCalculator.resolveWaterChangePlan(
            reminder = reminder,
            tankGallons = 75.0,
            latestNitratePpm = 45.0,
            maxNitratePpm = 40.0
        )
        assertEquals(45, highNo3.resolvedPercent)
        assertEquals(33.75, highNo3.drainedGallons, 0.001)
        assertTrue(highNo3.isNo3ScaledApplied)
        assertTrue(highNo3.isNitrateElevated)
        assertFalse(highNo3.isMissingNitrateReading)

        val lowNo3 = GuidedMaintenanceCalculator.resolveWaterChangePlan(
            reminder = reminder,
            tankGallons = 75.0,
            latestNitratePpm = 15.0,
            maxNitratePpm = 40.0
        )
        assertEquals(35, lowNo3.resolvedPercent)
        assertEquals(26.25, lowNo3.drainedGallons, 0.001)
        assertTrue(lowNo3.isNo3ScaledApplied)
        assertFalse(lowNo3.isNitrateElevated)
    }

    @Test
    fun singleValueWithElevatedNo3ShowsSuggestion() {
        val reminder = waterChangeReminder(minPercent = 35, maxPercent = 35, adjustForNitrates = true)
        val plan = GuidedMaintenanceCalculator.resolveWaterChangePlan(
            reminder = reminder,
            tankGallons = 75.0,
            latestNitratePpm = 50.0,
            maxNitratePpm = 40.0
        )
        assertEquals(35, plan.resolvedPercent)
        assertEquals(45, plan.singleValueSuggestionPercent)
        assertTrue(plan.isNo3ScaledApplied)
        assertNotNull(plan.nitrateStatusMessage)
        assertTrue(plan.nitrateStatusMessage!!.contains("45%"))
    }

    @Test
    fun missingNitrateReadingFallsBackToBasePercent() {
        val reminder = waterChangeReminder(minPercent = 35, maxPercent = 45, adjustForNitrates = true)
        val plan = GuidedMaintenanceCalculator.resolveWaterChangePlan(
            reminder = reminder,
            tankGallons = 75.0,
            latestNitratePpm = null,
            maxNitratePpm = 40.0
        )
        assertEquals(35, plan.resolvedPercent)
        assertTrue(plan.isMissingNitrateReading)
        assertFalse(plan.isNo3ScaledApplied)
        assertEquals("No recent NO₃ reading - using base 35%", plan.nitrateStatusMessage)
    }

    @Test
    fun adjustForNitratesOffUsesBasePercentWithoutBadge() {
        val reminder = waterChangeReminder(minPercent = 35, maxPercent = 45, adjustForNitrates = false)
        val plan = GuidedMaintenanceCalculator.resolveWaterChangePlan(
            reminder = reminder,
            tankGallons = 75.0,
            latestNitratePpm = 60.0,
            maxNitratePpm = 40.0
        )
        assertEquals(35, plan.resolvedPercent)
        assertEquals(26.25, plan.drainedGallons, 0.001)
        assertFalse(plan.isNo3ScaledApplied)
        assertNull(plan.nitrateStatusMessage)
    }
}
