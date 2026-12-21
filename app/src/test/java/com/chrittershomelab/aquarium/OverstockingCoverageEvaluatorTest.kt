package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.domain.OverstockingCoverageEvaluator
import com.chrittershomelab.aquarium.domain.OverstockingCoverageState
import com.chrittershomelab.aquarium.domain.WaterChangeVolumeRange
import com.chrittershomelab.aquarium.domain.model.ReminderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OverstockingCoverageEvaluatorTest {

    private fun waterChangeReminder(
        intervalDays: Int = 7,
        minPercent: Int? = null,
        maxPercent: Int? = null,
        adjustForNitrates: Boolean = false,
        enabled: Boolean = true,
        type: ReminderType = ReminderType.WATER_CHANGE
    ) = MaintenanceReminderEntity(
        id = 1L,
        tankId = 1L,
        title = "Water Change",
        type = type,
        intervalDays = intervalDays,
        nextDueMillis = 1_700_000_000_000L,
        enabled = enabled,
        waterChangeMinPercent = minPercent,
        waterChangeMaxPercent = maxPercent,
        adjustForNitrates = adjustForNitrates
    )

    @Test
    fun parseWaterChangeVolumeRange_handlesBlankSingleRangeAndInvalid() {
        assertEquals(WaterChangeVolumeRange(35, 45), WaterChangeVolumeRange.parse(""))
        assertEquals(WaterChangeVolumeRange(35, 45), WaterChangeVolumeRange.parse("   "))
        assertEquals(WaterChangeVolumeRange(40, 40), WaterChangeVolumeRange.parse("40"))
        assertEquals(WaterChangeVolumeRange(40, 40), WaterChangeVolumeRange.parse("40%"))
        assertEquals(WaterChangeVolumeRange(35, 45), WaterChangeVolumeRange.parse("35-45"))
        assertEquals(WaterChangeVolumeRange(35, 45), WaterChangeVolumeRange.parse("35–45%"))
        assertEquals(WaterChangeVolumeRange(25, 50), WaterChangeVolumeRange.parse("50 to 25"))
        assertNull(WaterChangeVolumeRange.parse("0"))
        assertNull(WaterChangeVolumeRange.parse("120%"))
        assertNull(WaterChangeVolumeRange.parse("abc"))
    }

    @Test
    fun effectivePercent_usesUpperEndOnlyWhenAdjustForNitratesEnabled() {
        val range = WaterChangeVolumeRange(30, 40)
        assertEquals(35.0, range.effectivePercent(adjustForNitrates = false), 0.001)
        assertEquals(40.0, range.effectivePercent(adjustForNitrates = true), 0.001)
    }

    @Test
    fun notOverstocked_returnsNotOverstockedState() {
        val result = OverstockingCoverageEvaluator.evaluate(
            bioloadPercent = 95f,
            reminders = emptyList(),
            latestNitratePpm = 50.0,
            maxNitrateTargetPpm = 20.0
        )
        assertFalse(result.isOverstocked)
        assertEquals(OverstockingCoverageState.NOT_OVERSTOCKED, result.state)
        assertNull(result.managedAdvisoryMessage)
    }

    @Test
    fun tier1_100to120_coveredByWeekly25Percent() {
        val result = OverstockingCoverageEvaluator.evaluate(
            bioloadPercent = 115f,
            reminders = listOf(waterChangeReminder(intervalDays = 7, minPercent = 25, maxPercent = 25)),
            latestNitratePpm = 10.0,
            maxNitrateTargetPpm = 20.0
        )
        assertTrue(result.isOverstocked)
        assertTrue(result.isCoveredByReminder)
        assertEquals(OverstockingCoverageState.COVERED, result.state)
        assertEquals("Covered by your weekly 25% water change reminder.", result.managedAdvisoryMessage)
    }

    @Test
    fun tier2_121to150_blankDefaultsTo35to45AndCovers() {
        val result = OverstockingCoverageEvaluator.evaluate(
            bioloadPercent = 135f,
            reminders = listOf(waterChangeReminder(intervalDays = 7, minPercent = null, maxPercent = null)),
            latestNitratePpm = null,
            maxNitrateTargetPpm = 20.0
        )
        assertTrue(result.isCoveredByReminder)
        assertEquals(OverstockingCoverageState.COVERED, result.state)
        assertEquals("Covered by your weekly 35–45% water change reminder.", result.managedAdvisoryMessage)
    }

    @Test
    fun tier2_121to150_nitrateScalingToggleUnlocksUpperEndCoverage() {
        val withoutScaling = OverstockingCoverageEvaluator.evaluate(
            bioloadPercent = 140f,
            reminders = listOf(
                waterChangeReminder(intervalDays = 7, minPercent = 30, maxPercent = 40, adjustForNitrates = false)
            ),
            latestNitratePpm = 15.0,
            maxNitrateTargetPpm = 20.0
        )
        assertFalse(withoutScaling.isCoveredByReminder)
        assertEquals(OverstockingCoverageState.UNDER_COVERED, withoutScaling.state)

        val withScaling = OverstockingCoverageEvaluator.evaluate(
            bioloadPercent = 140f,
            reminders = listOf(
                waterChangeReminder(intervalDays = 7, minPercent = 30, maxPercent = 40, adjustForNitrates = true)
            ),
            latestNitratePpm = 15.0,
            maxNitrateTargetPpm = 20.0
        )
        assertTrue(withScaling.isCoveredByReminder)
        assertEquals(OverstockingCoverageState.COVERED, withScaling.state)
    }

    @Test
    fun tier2_121to150_twiceWeekly25Covers() {
        val result = OverstockingCoverageEvaluator.evaluate(
            bioloadPercent = 145f,
            reminders = listOf(waterChangeReminder(intervalDays = 3, minPercent = 25, maxPercent = 25)),
            latestNitratePpm = 15.0,
            maxNitrateTargetPpm = 20.0
        )
        assertTrue(result.isCoveredByReminder)
        assertEquals(OverstockingCoverageState.COVERED, result.state)
    }

    @Test
    fun tier3_above150_requiresTwiceWeekly40OrMore() {
        val tooLow = OverstockingCoverageEvaluator.evaluate(
            bioloadPercent = 165f,
            reminders = listOf(waterChangeReminder(intervalDays = 7, minPercent = 35, maxPercent = 45)),
            latestNitratePpm = 12.0,
            maxNitrateTargetPpm = 20.0
        )
        assertFalse(tooLow.isCoveredByReminder)
        assertEquals(OverstockingCoverageState.UNDER_COVERED, tooLow.state)
        assertTrue(tooLow.managedAdvisoryMessage!!.contains("Consider increasing"))

        val covered = OverstockingCoverageEvaluator.evaluate(
            bioloadPercent = 165f,
            reminders = listOf(waterChangeReminder(intervalDays = 3, minPercent = 40, maxPercent = 40)),
            latestNitratePpm = 12.0,
            maxNitrateTargetPpm = 20.0
        )
        assertTrue(covered.isCoveredByReminder)
        assertEquals(OverstockingCoverageState.COVERED, covered.state)
    }

    @Test
    fun nitratesAboveTarget_bumpsMessageEvenWhenReminderCoversBioload() {
        val result = OverstockingCoverageEvaluator.evaluate(
            bioloadPercent = 130f,
            reminders = listOf(waterChangeReminder(intervalDays = 7, minPercent = 35, maxPercent = 45)),
            latestNitratePpm = 30.0,
            maxNitrateTargetPpm = 20.0,
            maxNitrateDriverName = "Cockatoo Cichlid"
        )
        assertTrue(result.isCoveredByReminder)
        assertTrue(result.isNitrateAboveTarget)
        assertEquals(OverstockingCoverageState.NITRATE_ELEVATED, result.state)
        assertEquals(
            "Nitrates above target (30 ppm) — lean toward the upper end (45%) or add an extra change.",
            result.managedAdvisoryMessage
        )
    }

    @Test
    fun noActiveWaterChangeReminder_ignoresDisabledAndOtherTypes() {
        val result = OverstockingCoverageEvaluator.evaluate(
            bioloadPercent = 110f,
            reminders = listOf(
                waterChangeReminder(enabled = false, minPercent = 50, maxPercent = 50),
                waterChangeReminder(type = ReminderType.FILTER_CLEAN, minPercent = 50, maxPercent = 50)
            ),
            latestNitratePpm = 10.0,
            maxNitrateTargetPpm = 20.0
        )
        assertFalse(result.isCoveredByReminder)
        assertEquals(OverstockingCoverageState.NO_REMINDER, result.state)
        assertEquals(0, result.activeWaterChangeReminderCount)
    }
}
