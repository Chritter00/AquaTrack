package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import com.chrittershomelab.aquarium.domain.HardnessUnit
import com.chrittershomelab.aquarium.ui.screens.WaterLogFormSnapshot
import com.chrittershomelab.aquarium.ui.screens.createWaterLogFormSnapshot
import com.chrittershomelab.aquarium.ui.screens.validateWaterLogForm
import com.chrittershomelab.aquarium.ui.viewmodel.WaterHealthStatus
import com.chrittershomelab.aquarium.ui.viewmodel.WaterLogsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WaterLogEditingTest {

    @Test
    fun editSnapshotPrePopulatesStoredValuesAndConvertsHardnessForPpmDisplay() {
        val log = WaterLogEntity(
            id = 7L,
            tankId = 1L,
            timestampMillis = 1_700_000_000_000L,
            ph = 7.2,
            tempF = 77.5,
            ammoniaPpm = 0.0,
            nitritePpm = 0.25,
            nitratePpm = 20.0,
            notes = "After weekly trim",
            ghDgh = 8.0,
            khDkh = 4.0,
            tdsPpm = 180.0,
            phosphatePpm = 0.5
        )

        val degreeSnapshot = createWaterLogFormSnapshot(
            editingLog = log,
            latestLog = null,
            hardnessUnit = HardnessUnit.DEGREE_D
        )
        assertEquals(log.timestampMillis, degreeSnapshot.timestampMillis)
        assertEquals("7.2", degreeSnapshot.phText)
        assertEquals("77.5", degreeSnapshot.tempText)
        assertEquals("0", degreeSnapshot.ammoniaText)
        assertEquals("0.25", degreeSnapshot.nitriteText)
        assertEquals("20", degreeSnapshot.nitrateText)
        assertEquals("8", degreeSnapshot.ghText)
        assertEquals("4", degreeSnapshot.khText)
        assertEquals("180", degreeSnapshot.tdsText)
        assertEquals("0.5", degreeSnapshot.po4Text)
        assertEquals("After weekly trim", degreeSnapshot.notes)

        val ppmSnapshot = createWaterLogFormSnapshot(
            editingLog = log,
            latestLog = null,
            hardnessUnit = HardnessUnit.PPM
        )
        val parsedBack = validateWaterLogForm(ppmSnapshot, HardnessUnit.PPM).parsedValues
        assertNotNull(parsedBack)
        assertEquals(8.0, parsedBack!!.ghDgh!!, 0.02)
        assertEquals(4.0, parsedBack.khDkh!!, 0.02)
    }

    @Test
    fun validateWaterLogFormRejectsOutOfRangePhAndNegativeConcentrations() {
        val invalid = WaterLogFormSnapshot(
            timestampMillis = 1_700_000_000_000L,
            phText = "15.2",
            tempText = "-5",
            ammoniaText = "-0.25",
            nitriteText = "-0.1",
            nitrateText = "-10",
            ghText = "-2",
            khText = "abc",
            tdsText = "-1",
            po4Text = "-0.5",
            notes = "typo"
        )

        val result = validateWaterLogForm(invalid, HardnessUnit.DEGREE_D)
        assertFalse(result.isValid)
        assertNull(result.parsedValues)
        assertEquals("Must be 0–14", result.phError)
        assertEquals("Must be 0–130°F", result.tempError)
        assertEquals("Cannot be negative", result.ammoniaError)
        assertEquals("Cannot be negative", result.nitriteError)
        assertEquals("Cannot be negative", result.nitrateError)
        assertNotNull(result.ghError)
        assertNotNull(result.khError)
        assertNotNull(result.tdsError)
        assertNotNull(result.po4Error)
    }

    @Test
    fun validateWaterLogFormAcceptsValidEditsAndTrimsNotes() {
        val valid = WaterLogFormSnapshot(
            timestampMillis = 1_700_000_500_000L,
            phText = "6.8",
            tempText = "78.0",
            ammoniaText = "0",
            nitriteText = "0",
            nitrateText = "35",
            ghText = "",
            khText = "",
            tdsText = "210",
            po4Text = "",
            notes = "  Corrected nitrate reading  "
        )

        val result = validateWaterLogForm(valid, HardnessUnit.DEGREE_D)
        assertTrue(result.isValid)
        val parsed = result.parsedValues!!
        assertEquals(6.8, parsed.ph, 0.001)
        assertEquals(78.0, parsed.tempF, 0.001)
        assertEquals(35.0, parsed.nitratePpm, 0.001)
        assertEquals(210.0, parsed.tdsPpm!!, 0.001)
        assertNull(parsed.ghDgh)
        assertNull(parsed.khDkh)
        assertNull(parsed.phosphatePpm)
        assertEquals("Corrected nitrate reading", parsed.notes)
    }

    @Test
    fun evaluateHealthReflectsEditedParameters() {
        val original = WaterLogEntity(
            id = 1L,
            tankId = 1L,
            timestampMillis = 1_700_000_000_000L,
            ph = 7.0,
            tempF = 76.0,
            ammoniaPpm = 0.0,
            nitritePpm = 0.0,
            nitratePpm = 15.0
        )
        assertEquals(WaterHealthStatus.SAFE, WaterLogsViewModel.evaluateHealth(original))
        assertEquals("Parameters Safe", WaterHealthStatus.SAFE.label)

        val editedHighNitrate = original.copy(nitratePpm = 50.0, updatedAtMillis = 1_700_000_100_000L)
        assertEquals(WaterHealthStatus.WATCH, WaterLogsViewModel.evaluateHealth(editedHighNitrate))

        val editedSpike = original.copy(ammoniaPpm = 0.5, updatedAtMillis = 1_700_000_200_000L)
        assertEquals(WaterHealthStatus.ALERT, WaterLogsViewModel.evaluateHealth(editedSpike))
        assertEquals("Toxic Spike", WaterHealthStatus.ALERT.label)
    }
}
