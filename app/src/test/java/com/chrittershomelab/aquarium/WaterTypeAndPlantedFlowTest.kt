package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.data.backup.AquaTrackBackupManager
import com.chrittershomelab.aquarium.data.local.AquaTrackConverters
import com.chrittershomelab.aquarium.domain.model.WaterType
import com.chrittershomelab.aquarium.domain.model.normalizeTankPlantFlags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WaterTypeAndPlantedFlowTest {

    @Test
    fun selectableOptionsContainOnlyFreshwaterMarineAndBrackish() {
        assertEquals(
            listOf(WaterType.FRESHWATER, WaterType.SALTWATER, WaterType.BRACKISH),
            WaterType.selectableOptions
        )
        assertEquals(
            listOf("Freshwater", "Marine", "Brackish"),
            WaterType.selectableOptions.map { it.displayName }
        )
        assertEquals(3, WaterType.entries.size)
    }

    @Test
    fun legacyPlantedFreshwaterMapsToFreshwaterWithPlantedFlag() {
        val (waterType, isLegacyPlanted) = WaterType.parseWithLegacyPlantedFlag("PLANTED_FRESHWATER")
        assertEquals(WaterType.FRESHWATER, waterType)
        assertTrue(isLegacyPlanted)

        val converters = AquaTrackConverters()
        assertEquals(WaterType.FRESHWATER, converters.toWaterType("PLANTED_FRESHWATER"))
    }

    @Test
    fun freshwaterPlantedPreservesPlantSettings() {
        val normalized = normalizeTankPlantFlags(
            waterType = WaterType.FRESHWATER,
            isPlanted = true,
            hasCo2 = true,
            isWalstadMethod = true,
            lightHoursPerDay = 10f
        )
        assertEquals(WaterType.FRESHWATER, normalized.waterType)
        assertTrue(normalized.isPlanted)
        assertTrue(normalized.hasCo2)
        assertTrue(normalized.isWalstadMethod)
        assertEquals(10f, normalized.lightHoursPerDay, 0.001f)
    }

    @Test
    fun freshwaterUnplantedResetsPlantFlagsAndPhotoperiod() {
        val normalized = normalizeTankPlantFlags(
            waterType = WaterType.FRESHWATER,
            isPlanted = false,
            hasCo2 = true,
            isWalstadMethod = true,
            lightHoursPerDay = 10f
        )
        assertEquals(WaterType.FRESHWATER, normalized.waterType)
        assertFalse(normalized.isPlanted)
        assertFalse(normalized.hasCo2)
        assertFalse(normalized.isWalstadMethod)
        assertEquals(0f, normalized.lightHoursPerDay, 0.001f)
    }

    @Test
    fun marineAndBrackishAlwaysResetPlantedAndFreshwaterFlags() {
        listOf(WaterType.SALTWATER, WaterType.BRACKISH).forEach { nonFreshwater ->
            val normalized = normalizeTankPlantFlags(
                waterType = nonFreshwater,
                isPlanted = true,
                hasCo2 = true,
                isWalstadMethod = true,
                lightHoursPerDay = 12f
            )
            assertEquals(nonFreshwater, normalized.waterType)
            assertFalse(normalized.isPlanted)
            assertFalse(normalized.hasCo2)
            assertFalse(normalized.isWalstadMethod)
            assertEquals(0f, normalized.lightHoursPerDay, 0.001f)
        }
    }

    @Test
    fun backupParserMigratesLegacyPlantedFreshwaterAndSanitizesNonFreshwaterTanks() {
        val legacyJson = """
            {
              "formatVersion": 1,
              "tanks": [
                {
                  "id": 1,
                  "name": "Legacy Planted",
                  "lengthIn": 30.0,
                  "widthIn": 12.0,
                  "heightIn": 12.0,
                  "gallons": 20.0,
                  "hasCo2": true,
                  "waterType": "PLANTED_FRESHWATER",
                  "isWalstadMethod": false,
                  "lightHoursPerDay": 8.0
                },
                {
                  "id": 2,
                  "name": "Reef Tank",
                  "lengthIn": 36.0,
                  "widthIn": 18.0,
                  "heightIn": 16.0,
                  "gallons": 40.0,
                  "hasCo2": true,
                  "waterType": "SALTWATER",
                  "isPlanted": true,
                  "isWalstadMethod": true,
                  "lightHoursPerDay": 10.0
                }
              ],
              "species": []
            }
        """.trimIndent()

        val parsed = AquaTrackBackupManager.parseBackupJson(legacyJson)
        assertEquals(2, parsed.tanks.size)

        val migrated = parsed.tanks[0]
        assertEquals(WaterType.FRESHWATER, migrated.waterType)
        assertTrue(migrated.isPlanted)
        assertTrue(migrated.hasCo2)
        assertEquals(8f, migrated.lightHoursPerDay, 0.001f)

        val reef = parsed.tanks[1]
        assertEquals(WaterType.SALTWATER, reef.waterType)
        assertFalse(reef.isPlanted)
        assertFalse(reef.hasCo2)
        assertFalse(reef.isWalstadMethod)
        assertEquals(0f, reef.lightHoursPerDay, 0.001f)
    }
}
