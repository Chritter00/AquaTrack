package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.domain.BioloadCalculator
import com.chrittershomelab.aquarium.domain.model.TankProfile
import com.chrittershomelab.aquarium.domain.model.WaterType
import com.chrittershomelab.aquarium.domain.model.classifyTankProfile
import com.chrittershomelab.aquarium.domain.model.isDeepTankDepth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TankProfileClassifierTest {

    @Test
    fun classifiesStandardFootprintsCorrectly() {
        assertEquals(TankProfile.STANDARD, classifyTankProfile(48.0, 18.0, 21.0)) // 75 Gallon
        assertEquals(TankProfile.STANDARD, classifyTankProfile(48.0, 13.0, 21.0)) // 55 Gallon
        assertEquals(TankProfile.STANDARD, classifyTankProfile(48.0, 18.0, 24.0)) // 90 Gallon
    }

    @Test
    fun classifiesWideShallowFootprintsCorrectly() {
        assertEquals(TankProfile.WIDE_SHALLOW, classifyTankProfile(36.0, 18.0, 16.0)) // 40 Breeder
        assertEquals(TankProfile.WIDE_SHALLOW, classifyTankProfile(30.0, 12.0, 12.0)) // 20 Long
    }

    @Test
    fun classifiesTallFootprintsCorrectly() {
        assertEquals(TankProfile.TALL, classifyTankProfile(30.0, 12.0, 18.0)) // 29 Gallon
        assertEquals(TankProfile.TALL, classifyTankProfile(24.0, 12.0, 16.0)) // 20 High
        assertEquals(TankProfile.TALL, classifyTankProfile(36.0, 18.0, 24.0)) // 65 Gallon
        assertEquals(TankProfile.TALL, classifyTankProfile(30.0, 12.0, 22.0)) // 37 Gallon
    }

    @Test
    fun classifiesColumnFootprintsCorrectly() {
        assertEquals(TankProfile.COLUMN, classifyTankProfile(20.0, 10.0, 24.0)) // 20 Extra High
    }

    @Test
    fun normalizesSwappedLengthAndWidth() {
        assertEquals(TankProfile.STANDARD, classifyTankProfile(18.0, 48.0, 21.0))
    }

    @Test
    fun producesIdenticalResultForMetricDimensions() {
        // 75 Gallon in cm: 121.92 x 45.72 x 53.34 cm
        assertEquals(TankProfile.STANDARD, classifyTankProfile(121.92, 45.72, 53.34))
    }

    @Test
    fun guardsInvalidOrZeroDimensions() {
        assertEquals(TankProfile.STANDARD, classifyTankProfile(0.0, 18.0, 21.0))
        assertEquals(TankProfile.STANDARD, classifyTankProfile(48.0, -5.0, 21.0))
        assertEquals(TankProfile.STANDARD, classifyTankProfile(48.0, 18.0, Double.NaN))
    }

    @Test
    fun deepTankDepthCheckIsDecoupledFromTankProfile() {
        assertFalse(isDeepTankDepth(21.0))
        assertTrue(isDeepTankDepth(24.0))
        assertFalse(isDeepTankDepth(53.34, inCentimeters = true)) // 21 in
        assertTrue(isDeepTankDepth(60.96, inCentimeters = true)) // 24 in
    }

    @Test
    fun bioloadCalculatorDoesNotFlagStandard75GallonAsTall() {
        val tank75 = TankEntity(
            id = 1L,
            name = "75G Standard",
            lengthIn = 48.0,
            widthIn = 18.0,
            heightIn = 21.0,
            gallons = 75.0,
            hasCo2 = false,
            waterType = WaterType.FRESHWATER
        )
        val breakdown75 = BioloadCalculator.calculate(tank75, emptyList())
        assertTrue(
            "Standard 75g tank must not emit a tall/column advisory, got: ${breakdown75.advisories}",
            breakdown75.advisories.none { it.contains("Tall", ignoreCase = true) || it.contains("Column", ignoreCase = true) }
        )

        val tank20ExtraHigh = tank75.copy(
            name = "20G Extra High",
            lengthIn = 20.0,
            widthIn = 10.0,
            heightIn = 24.0,
            gallons = 20.0
        )
        val breakdownColumn = BioloadCalculator.calculate(tank20ExtraHigh, emptyList())
        assertTrue(
            "20g Extra High should emit a Column tank profile advisory, got: ${breakdownColumn.advisories}",
            breakdownColumn.advisories.any { it.contains("Column tank profile", ignoreCase = true) }
        )
    }
}
