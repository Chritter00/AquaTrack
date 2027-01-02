package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.data.backup.AquaTrackBackupManager
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceLogEntity
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies
import com.chrittershomelab.aquarium.data.local.entity.WaterChangeEntity
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import com.chrittershomelab.aquarium.domain.BioloadCalculator
import com.chrittershomelab.aquarium.domain.HardnessUnit
import com.chrittershomelab.aquarium.domain.TankSummaryFormatter
import com.chrittershomelab.aquarium.domain.model.FilterMediaRating
import com.chrittershomelab.aquarium.domain.model.FilterType
import com.chrittershomelab.aquarium.domain.model.GrowthRate
import com.chrittershomelab.aquarium.domain.model.ReminderType
import com.chrittershomelab.aquarium.domain.model.SizeStage
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.domain.model.TankSizePreset
import com.chrittershomelab.aquarium.domain.model.WaterType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupJsonAndSummaryTest {

    @Test
    fun backupJsonRoundTripsAllTablesAccurately() {
        val tanks = listOf(
            TankEntity(
                id = 5L,
                name = "Office 75G",
                lengthIn = 48.0,
                widthIn = 18.0,
                heightIn = 21.0,
                gallons = 75.0,
                hasCo2 = true,
                waterType = WaterType.FRESHWATER,
                notes = "Dual canister",
                sizePreset = TankSizePreset.GALLON_75.name,
                isPlanted = true
            )
        )
        val filtrations = listOf(
            TankFiltrationEntity(
                id = 11L,
                tankId = 5L,
                filterType = FilterType.CANISTER,
                mediaRating = FilterMediaRating.HEAVY,
                label = "Fluval 407",
                enabled = true,
                catalogId = "fluval_407",
                loadedGph = 245.0,
                emptyGph = 383.0,
                maxGal = 100.0,
                bioScore = 7.6,
                mediaBaskets = 4,
                wattage = 23.0,
                hasMechanical = true,
                hasBiological = true,
                hasChemical = true,
                externalWaterVolumeGal = 1.7
            ),
            TankFiltrationEntity(
                id = 12L,
                tankId = 5L,
                filterType = FilterType.SPONGE,
                mediaRating = FilterMediaRating.STANDARD,
                label = "Aux Sponge",
                enabled = false,
                catalogId = "coop_sponge_medium",
                loadedGph = 52.0,
                emptyGph = 70.0,
                maxGal = 40.0,
                bioScore = 3.4,
                mediaBaskets = 1,
                wattage = 3.0,
                hasMechanical = true,
                hasBiological = true,
                hasChemical = false
            )
        )
        val species = listOf(
            SpeciesEntity(
                id = 1L,
                commonName = "Neon Tetra",
                scientificName = "Paracheirodon innesi",
                category = SpeciesCategory.FISH,
                adultSizeIn = 1.5,
                baseBioloadScore = 2.2,
                filtrationOffsetScore = 0.0,
                growthRate = GrowthRate.MEDIUM,
                cachedImageUri = "file:///data/user/0/com.chrittershomelab.aquarium/files/species_photos/species_1_123.jpg",
                photoSource = "iNaturalist",
                photoVerified = true
            ),
            SpeciesEntity(
                id = 2L,
                commonName = "Java Fern",
                scientificName = "Microsorum pteropus",
                category = SpeciesCategory.PLANT,
                adultSizeIn = 10.0,
                baseBioloadScore = 0.0,
                filtrationOffsetScore = 2.2,
                growthRate = GrowthRate.SLOW
            )
        )
        val stock = listOf(
            TankStockEntity(id = 30L, tankId = 5L, speciesId = 1L, quantity = 15, sizeStage = SizeStage.ADULT),
            TankStockEntity(id = 31L, tankId = 5L, speciesId = 2L, quantity = 4, sizeStage = SizeStage.ADULT)
        )
        val waterLogs = listOf(
            WaterLogEntity(
                id = 40L,
                tankId = 5L,
                timestampMillis = 1_700_000_000_000L,
                ph = 6.9,
                tempF = 76.2,
                ammoniaPpm = 0.0,
                nitritePpm = 0.0,
                nitratePpm = 12.0,
                notes = "Steady",
                ghDgh = 6.0,
                khDkh = 3.0,
                tdsPpm = 185.0,
                phosphatePpm = 0.5
            ),
            WaterLogEntity(
                id = 41L,
                tankId = 5L,
                timestampMillis = 1_700_000_050_000L,
                ph = 7.0,
                tempF = 76.0,
                ammoniaPpm = 0.0,
                nitritePpm = 0.0,
                nitratePpm = 15.0,
                notes = "Legacy-style entry without optional params"
            )
        )
        val reminders = listOf(
            MaintenanceReminderEntity(
                id = 50L,
                tankId = 5L,
                title = "Water Change",
                type = ReminderType.WATER_CHANGE,
                intervalDays = 7,
                nextDueMillis = 1_700_500_000_000L,
                enabled = true,
                reminderHour = 20,
                reminderMinute = 30,
                waterChangeMinPercent = 35,
                waterChangeMaxPercent = 45,
                adjustForNitrates = true,
                startDateMillis = 1700500000000L
            )
        )
        val waterChanges = listOf(
            WaterChangeEntity(
                id = 70L,
                syncId = "wc-sync-70",
                tankId = 5L,
                timestamp = 1_700_050_000_000L,
                percentChanged = 35,
                gallonsChanged = 26.25,
                additives = "Seachem Prime",
                notes = "Vacuumed substrate",
                reminderId = 50L
            )
        )
        val maintenanceLogs = listOf(
            MaintenanceLogEntity(
                id = 60L,
                reminderId = 50L,
                tankId = 5L,
                title = "Water Change",
                type = ReminderType.WATER_CHANGE,
                completedAtMillis = 1_700_000_100_000L,
                notes = "30% change"
            )
        )

        val json = AquaTrackBackupManager.encodeBackupJson(
            tanks = tanks,
            filtrations = filtrations,
            species = species,
            stock = stock,
            waterLogs = waterLogs,
            waterChanges = waterChanges,
            reminders = reminders,
            maintenanceLogs = maintenanceLogs,
            exportedAtMillis = 1_700_100_000_000L,
            hardnessUnit = HardnessUnit.PPM,
            isExperiencedKeeper = true
        )
        val parsed = AquaTrackBackupManager.parseBackupJson(json)

        assertEquals(tanks, parsed.tanks)
        assertEquals(filtrations, parsed.filtrations)
        assertEquals(species, parsed.species)
        assertEquals(stock, parsed.stock)
        assertEquals(waterLogs, parsed.waterLogs)
        assertEquals(waterChanges, parsed.waterChanges)
        assertEquals(reminders, parsed.reminders)
        assertEquals(maintenanceLogs, parsed.maintenanceLogs)
        assertEquals(HardnessUnit.PPM, parsed.hardnessUnit)
        assertEquals(true, parsed.isExperiencedKeeper)
    }

    @Test
    fun parseBackupJson_backwardsCompatibleWhenWaterChangesOmitted() {
        val legacyJson = """
            {
              "formatVersion": 1,
              "tanks": [],
              "species": [],
              "waterLogs": [],
              "reminders": [],
              "maintenanceLogs": []
            }
        """.trimIndent()

        val parsed = AquaTrackBackupManager.parseBackupJson(legacyJson)
        assertTrue(parsed.waterChanges.isEmpty())
    }

    @Test
    fun parseBackupJson_derivesReminderTimeWhenFieldsMissing() {
        val nextDue = 1_700_500_000_000L
        val (expectedHour, expectedMinute) =
            com.chrittershomelab.aquarium.reminders.ReminderScheduleCalculator.extractLocalTime(nextDue)
        val legacyJson = """
            {
              "formatVersion": 1,
              "tanks": [],
              "species": [],
              "reminders": [
                {
                  "id": 7,
                  "tankId": 1,
                  "title": "Legacy Reminder",
                  "type": "WATER_CHANGE",
                  "intervalDays": 7,
                  "nextDueMillis": $nextDue,
                  "enabled": true
                }
              ]
            }
        """.trimIndent()

        val parsed = AquaTrackBackupManager.parseBackupJson(legacyJson)
        assertEquals(1, parsed.reminders.size)
        assertEquals(expectedHour, parsed.reminders.first().reminderHour)
        assertEquals(expectedMinute, parsed.reminders.first().reminderMinute)
    }

    @Test
    fun tankSummaryFormatterIncludesFiltrationAndBioloadOffsets() {
        val tank = TankEntity(
            id = 1L,
            name = "Showcase 75",
            lengthIn = 48.0,
            widthIn = 18.0,
            heightIn = 21.0,
            gallons = 75.0,
            hasCo2 = true,
            waterType = WaterType.FRESHWATER,
            sizePreset = TankSizePreset.GALLON_75.name,
            isPlanted = true
        )
        val filters = listOf(
            TankFiltrationEntity(
                id = 1L,
                tankId = 1L,
                filterType = FilterType.CANISTER,
                mediaRating = FilterMediaRating.HEAVY,
                label = "Fluval 307",
                enabled = true,
                catalogId = "fluval_307",
                loadedGph = 206.0,
                maxGal = 70.0,
                bioScore = 6.5,
                hasMechanical = true,
                hasBiological = true,
                hasChemical = true
            )
        )
        val neon = SpeciesEntity(
            id = 1L,
            commonName = "Neon Tetra",
            scientificName = "Paracheirodon innesi",
            category = SpeciesCategory.FISH,
            adultSizeIn = 1.5,
            baseBioloadScore = 2.2,
            filtrationOffsetScore = 0.0,
            growthRate = GrowthRate.MEDIUM
        )
        val stockItems = listOf(
            TankStockWithSpecies(
                stock = TankStockEntity(id = 1L, tankId = 1L, speciesId = 1L, quantity = 12),
                species = neon
            )
        )
        val breakdown = BioloadCalculator.calculate(tank, stockItems, filters)
        val summary = TankSummaryFormatter.formatTankSummary(
            tank = tank,
            breakdown = breakdown,
            filtrations = filters,
            stockItems = stockItems,
            latestWaterLog = null,
            upcomingReminders = emptyList()
        )

        assertTrue(summary.contains("Showcase 75"))
        assertTrue(summary.contains("48 × 18 × 21 in (75g)"))
        assertTrue(summary.contains("Fluval 307 (206 GPH, max 70g, MBC)"))
        assertTrue(summary.contains("Under-filtered"))
        assertTrue(summary.contains("Filtration Offset: -${breakdown.filtrationOffsetPercent}%"))
        assertTrue(summary.contains("12× Neon Tetra"))
    }
}
