package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.data.backup.AquaTrackBackupManager
import com.chrittershomelab.aquarium.data.local.StarterCareProfiles
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import com.chrittershomelab.aquarium.data.repository.PlantCareCatalogRepository
import com.chrittershomelab.aquarium.domain.CardSummarySeverity
import com.chrittershomelab.aquarium.domain.HardnessUnit
import com.chrittershomelab.aquarium.domain.ParameterReadingStatus
import com.chrittershomelab.aquarium.domain.SpeciesBoundDriver
import com.chrittershomelab.aquarium.domain.SpeciesCompatibilityStatus
import com.chrittershomelab.aquarium.domain.SweetSpotRange
import com.chrittershomelab.aquarium.domain.TankParameterCalculator
import com.chrittershomelab.aquarium.domain.WaterParameterKey
import com.chrittershomelab.aquarium.domain.model.Co2Requirement
import com.chrittershomelab.aquarium.domain.model.DemandLevel
import com.chrittershomelab.aquarium.domain.model.GrowthRate
import com.chrittershomelab.aquarium.domain.model.LightDemand
import com.chrittershomelab.aquarium.domain.model.PlantFeedingType
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TankParameterCalculatorTest {

    private fun openPlantCatalogAsset() = run {
        val candidates = listOf(
            File("src/main/assets/plant_catalog.json"),
            File("app/src/main/assets/plant_catalog.json")
        )
        val file = candidates.firstOrNull { it.isFile }
            ?: error("Could not locate plant_catalog.json from ${File(".").absolutePath}")
        file.inputStream()
    }

    private fun stock(species: SpeciesEntity, quantity: Int = 1): TankStockWithSpecies =
        TankStockWithSpecies(
            stock = TankStockEntity(id = species.id, tankId = 1L, speciesId = species.id, quantity = quantity),
            species = species
        )

    private val neonTetra = SpeciesEntity(
        id = 1L,
        commonName = "Neon Tetra",
        scientificName = "Paracheirodon innesi",
        category = SpeciesCategory.FISH,
        adultSizeIn = 1.5,
        baseBioloadScore = 2.2,
        filtrationOffsetScore = 0.0,
        growthRate = GrowthRate.MEDIUM,
        tempMinF = 70.0,
        tempMaxF = 78.0,
        phMin = 6.0,
        phMax = 7.0,
        ghMin = 2.0,
        ghMax = 10.0,
        khMin = 1.0,
        khMax = 5.0,
        maxNitratePpm = 25.0
    )

    private val amanoShrimp = SpeciesEntity(
        id = 2L,
        commonName = "Amano Shrimp",
        scientificName = "Caridina multidentata",
        category = SpeciesCategory.INVERTEBRATE,
        adultSizeIn = 2.0,
        baseBioloadScore = 0.8,
        filtrationOffsetScore = 0.0,
        growthRate = GrowthRate.MEDIUM,
        tempMinF = 65.0,
        tempMaxF = 78.0,
        phMin = 6.5,
        phMax = 7.6,
        ghMin = 4.0,
        ghMax = 14.0,
        khMin = 2.0,
        khMax = 8.0,
        maxNitratePpm = 25.0
    )

    private val amazonSword = SpeciesEntity(
        id = 3L,
        commonName = "Amazon Sword",
        scientificName = "Echinodorus grisebachii",
        category = SpeciesCategory.PLANT,
        adultSizeIn = 14.0,
        baseBioloadScore = 0.0,
        filtrationOffsetScore = 4.5,
        growthRate = GrowthRate.MEDIUM,
        tempMinF = 72.0,
        tempMaxF = 82.0,
        phMin = 6.0,
        phMax = 7.5,
        ghMin = 3.0,
        ghMax = 15.0,
        khMin = 2.0,
        khMax = 10.0,
        lightDemand = LightDemand.MEDIUM,
        co2Required = Co2Requirement.OPTIONAL,
        feedingType = PlantFeedingType.ROOT_FEEDER,
        no3Demand = DemandLevel.MEDIUM,
        po4Demand = DemandLevel.MEDIUM,
        kDemand = DemandLevel.MEDIUM,
        feDemand = DemandLevel.HIGH,
        traceDemand = DemandLevel.MEDIUM,
        targetNo3Min = 10.0,
        targetNo3Max = 30.0,
        targetPo4Min = 0.5,
        targetPo4Max = 2.0,
        targetKMin = 10.0,
        targetKMax = 25.0
    )

    private val javaFern = SpeciesEntity(
        id = 4L,
        commonName = "Java Fern",
        scientificName = "Microsorum pteropus",
        category = SpeciesCategory.PLANT,
        adultSizeIn = 10.0,
        baseBioloadScore = 0.0,
        filtrationOffsetScore = 2.2,
        growthRate = GrowthRate.SLOW,
        tempMinF = 68.0,
        tempMaxF = 82.0,
        phMin = 6.0,
        phMax = 7.5,
        ghMin = 3.0,
        ghMax = 12.0,
        khMin = 2.0,
        khMax = 8.0,
        lightDemand = LightDemand.LOW,
        co2Required = Co2Requirement.NONE,
        feedingType = PlantFeedingType.WATER_COLUMN,
        no3Demand = DemandLevel.LOW,
        po4Demand = DemandLevel.LOW,
        kDemand = DemandLevel.HIGH,
        feDemand = DemandLevel.LOW,
        traceDemand = DemandLevel.MEDIUM,
        isEpiphyte = true
    )

    private val molly = SpeciesEntity(
        id = 5L,
        commonName = "Molly",
        scientificName = "Poecilia sphenops",
        category = SpeciesCategory.FISH,
        adultSizeIn = 3.5,
        baseBioloadScore = 6.8,
        filtrationOffsetScore = 0.0,
        growthRate = GrowthRate.FAST,
        tempMinF = 74.0,
        tempMaxF = 82.0,
        phMin = 7.2,
        phMax = 8.4,
        ghMin = 10.0,
        ghMax = 25.0,
        khMin = 5.0,
        khMax = 16.0,
        maxNitratePpm = 40.0
    )

    private val unseededCustomFish = SpeciesEntity(
        id = 6L,
        commonName = "Mystery Fish",
        scientificName = "Unknown sp.",
        category = SpeciesCategory.FISH,
        adultSizeIn = 2.0,
        baseBioloadScore = 3.0,
        filtrationOffsetScore = 0.0,
        growthRate = GrowthRate.MEDIUM
    )

    @Test
    fun plantCatalogAssetLoadsAllRequiredPlantsWithNutrientProfiles() = runTest {
        val repo = PlantCareCatalogRepository(assetOpener = ::openPlantCatalogAsset)
        val profiles = repo.loadByScientificName()

        val required = listOf(
            "echinodorus grisebachii",
            "microsorum pteropus",
            "anubias barteri",
            "cryptocoryne spiralis",
            "sagittaria subulata",
            "eleocharis parvula",
            "hygrophila difformis",
            "pistia stratiotes",
            "ceratophyllum demersum",
            "micranthemum tweediei",
            "taxiphyllum barbieri",
            "rotala rotundifolia"
        )
        required.forEach { sci ->
            val profile = profiles[sci]
            assertNotNull("Missing plant_catalog.json entry for $sci", profile)
            assertNotNull("Missing tempMinF for $sci", profile!!.tempMinF)
            assertNotNull("Missing phMin for $sci", profile.phMin)
            assertNotNull("Missing feedingType for $sci", profile.feedingType)
            assertNotNull("Missing macroDemand for $sci", profile.macroDemand)
            assertNotNull("Missing microDemand for $sci", profile.microDemand)
        }

        assertTrue(profiles["microsorum pteropus"]!!.isEpiphyte)
        assertTrue(profiles["anubias barteri"]!!.isEpiphyte)
        assertTrue(profiles["pistia stratiotes"]!!.isFloater)
        assertTrue(profiles["ceratophyllum demersum"]!!.isFloater)
        assertEquals(PlantFeedingType.ROOT_FEEDER, profiles["echinodorus grisebachii"]!!.feedingType)
        assertEquals(PlantFeedingType.WATER_COLUMN, profiles["hygrophila difformis"]!!.feedingType)
    }

    @Test
    fun computesOverlappingSweetSpotAndAggregatesPlantNutrients() {
        val recs = TankParameterCalculator.calculate(
            listOf(
                stock(neonTetra, 8),
                stock(amanoShrimp, 4),
                stock(amazonSword, 1),
                stock(javaFern, 2),
                stock(unseededCustomFish, 1)
            )
        )

        assertFalse(recs.hasConflicts)
        assertEquals(72.0, recs.temperature!!.min, 0.01)
        assertEquals(78.0, recs.temperature.max, 0.01)
        assertEquals(6.5, recs.ph!!.min, 0.01)
        assertEquals(7.0, recs.ph.max, 0.01)
        assertEquals(4.0, recs.gh!!.min, 0.01)
        assertEquals(10.0, recs.gh.max, 0.01)
        assertEquals(2.0, recs.kh!!.min, 0.01)
        assertEquals(5.0, recs.kh.max, 0.01)
        assertEquals(25.0, recs.maxNitratePpm!!, 0.01)
        assertEquals(4, recs.speciesWithDataCount)
        assertEquals(5, recs.totalActiveSpeciesCount)

        val nutrients = recs.plantNutrients!!
        assertTrue(nutrients.hasRootFeeders)
        assertTrue(nutrients.hasWaterColumnFeeders)
        assertTrue(nutrients.hasEpiphytes)
        assertEquals(DemandLevel.HIGH, nutrients.peakKDemand)
        assertEquals(DemandLevel.HIGH, nutrients.peakFeDemand)
        assertTrue(nutrients.fertilizationFocus.contains("Root tabs"))
        assertTrue(nutrients.fertilizationFocus.contains("Water-column"))
        assertTrue(nutrients.fertilizationFocus.contains("Fe"))
    }

    @Test
    fun detectsZeroOverlapCompatibilityConflictAndNamesDrivers() {
        val recs = TankParameterCalculator.calculate(listOf(stock(neonTetra), stock(molly)))
        assertTrue(recs.hasConflicts)

        val phConflict = recs.conflicts.first { it.parameter == WaterParameterKey.PH }
        assertEquals("Neon Tetra", phConflict.lowMaxSpecies.commonName)
        assertEquals("Molly", phConflict.highMinSpecies.commonName)
        assertTrue(phConflict.describe().contains("Neon Tetra"))
        assertTrue(phConflict.describe().contains("Molly"))
    }

    @Test
    fun evaluatesWaterLogReadingsAsInRangeBorderlineOrOutOfRange() {
        val recs = TankParameterCalculator.calculate(listOf(stock(neonTetra), stock(amanoShrimp)))
        val log = WaterLogEntity(
            tankId = 1L,
            timestampMillis = 1000L,
            ph = 7.2,      // within +0.4 stability buffer above 7.0 when NH3/NO2 are 0
            tempF = 75.0,  // in range 70..78
            ammoniaPpm = 0.0,
            nitritePpm = 0.0,
            nitratePpm = 10.0,
            ghDgh = 15.0,  // out of range above 10 (tol max(1.12, 1.5) + 2.0)
            khDkh = null   // not logged
        )
        val evaluated = TankParameterCalculator.evaluateLog(recs, log).associateBy { it.parameter }
        assertEquals(ParameterReadingStatus.IN_RANGE, evaluated[WaterParameterKey.TEMP_F]?.status)
        assertEquals(ParameterReadingStatus.STABLE_MINOR_VARIANCE, evaluated[WaterParameterKey.PH]?.status)
        assertEquals(ParameterReadingStatus.OUT_OF_RANGE, evaluated[WaterParameterKey.GH]?.status)
        assertEquals(ParameterReadingStatus.NO_DATA, evaluated[WaterParameterKey.KH]?.status)
    }

    @Test
    fun phStabilityBufferAppliesOnlyWhenAmmoniaAndNitriteAreZero() {
        val recs = TankParameterCalculator.calculate(listOf(stock(neonTetra), stock(amanoShrimp)))
        // Overlap pH is 6.5..7.0
        assertEquals(
            ParameterReadingStatus.IN_RANGE,
            TankParameterCalculator.evaluateReading(WaterParameterKey.PH, 6.8, recs.ph, ammoniaPpm = 0.0, nitritePpm = 0.0)
        )
        assertEquals(
            ParameterReadingStatus.STABLE_MINOR_VARIANCE,
            TankParameterCalculator.evaluateReading(WaterParameterKey.PH, 7.4, recs.ph, ammoniaPpm = 0.0, nitritePpm = 0.0)
        )
        assertEquals(
            ParameterReadingStatus.STABLE_MINOR_VARIANCE,
            TankParameterCalculator.evaluateReading(WaterParameterKey.PH, 6.1, recs.ph, ammoniaPpm = 0.0, nitritePpm = 0.0)
        )
        assertEquals(
            ParameterReadingStatus.BORDERLINE,
            TankParameterCalculator.evaluateReading(WaterParameterKey.PH, 7.6, recs.ph, ammoniaPpm = 0.0, nitritePpm = 0.0)
        )
        assertEquals(
            ParameterReadingStatus.OUT_OF_RANGE,
            TankParameterCalculator.evaluateReading(WaterParameterKey.PH, 7.9, recs.ph, ammoniaPpm = 0.0, nitritePpm = 0.0)
        )
        // Non-zero ammonia disables the soft stability buffer
        assertEquals(
            ParameterReadingStatus.BORDERLINE,
            TankParameterCalculator.evaluateReading(WaterParameterKey.PH, 7.2, recs.ph, ammoniaPpm = 0.25, nitritePpm = 0.0)
        )
    }

    @Test
    fun ghAndKhApplyPracticalToleranceBandForNearMatches() {
        val target90Ppm = HardnessUnit.PPM.toDegrees(90.0)
        val species90 = neonTetra.copy(
            id = 50L,
            ghMin = target90Ppm,
            ghMax = target90Ppm,
            khMin = target90Ppm,
            khMax = target90Ppm
        )
        val recs = TankParameterCalculator.calculate(listOf(stock(species90)))
        val reading89Ppm = HardnessUnit.PPM.toDegrees(89.0)
        assertEquals(
            ParameterReadingStatus.IN_RANGE,
            TankParameterCalculator.evaluateReading(WaterParameterKey.GH, reading89Ppm, recs.gh)
        )
        assertEquals(
            ParameterReadingStatus.IN_RANGE,
            TankParameterCalculator.evaluateReading(WaterParameterKey.KH, reading89Ppm, recs.kh)
        )
        // Within 20 ppm floor (90 - 18 = 72 ppm) still stays In Range
        val reading72Ppm = HardnessUnit.PPM.toDegrees(72.0)
        assertEquals(
            ParameterReadingStatus.IN_RANGE,
            TankParameterCalculator.evaluateReading(WaterParameterKey.GH, reading72Ppm, recs.gh)
        )
        // Higher target uses 15% band (200 ppm -> 30 ppm tolerance -> 225 ppm stays In Range)
        val target200Ppm = HardnessUnit.PPM.toDegrees(200.0)
        val species200 = neonTetra.copy(id = 51L, ghMin = target200Ppm, ghMax = target200Ppm)
        val recs200 = TankParameterCalculator.calculate(listOf(stock(species200)))
        assertEquals(
            ParameterReadingStatus.IN_RANGE,
            TankParameterCalculator.evaluateReading(WaterParameterKey.GH, HardnessUnit.PPM.toDegrees(225.0), recs200.gh)
        )
        // Far above tolerance is Out of Range
        assertEquals(
            ParameterReadingStatus.OUT_OF_RANGE,
            TankParameterCalculator.evaluateReading(WaterParameterKey.GH, HardnessUnit.PPM.toDegrees(290.0), recs200.gh)
        )
    }

    @Test
    fun detectsSuddenPhSwingsFromRecentTestHistory() {
        val older = WaterLogEntity(
            tankId = 1L,
            timestampMillis = 1000L,
            ph = 7.0,
            tempF = 75.0,
            ammoniaPpm = 0.0,
            nitritePpm = 0.0,
            nitratePpm = 10.0
        )
        val latestSwing = older.copy(timestampMillis = 2000L, ph = 7.6)
        val warnings = TankParameterCalculator.detectSwings(listOf(older, latestSwing))
        assertEquals(1, warnings.size)
        assertEquals(WaterParameterKey.PH, warnings.first().parameter)
        assertTrue(warnings.first().describe().contains("rose by 0.6"))

        val latestMinor = older.copy(timestampMillis = 2000L, ph = 7.2)
        assertTrue(TankParameterCalculator.detectSwings(listOf(older, latestMinor)).isEmpty())
        assertTrue(TankParameterCalculator.detectSwings(listOf(older)).isEmpty())
    }

    @Test
    fun cardStatusRollupAlignsWithCurrentChemistrySafety() {
        val recs = TankParameterCalculator.calculate(listOf(stock(neonTetra), stock(amanoShrimp)))
        // Single minor pH variance in a safe tank should read Stable (OPTIMAL), not Borderline
        val minorPhLog = WaterLogEntity(
            tankId = 1L,
            timestampMillis = 1000L,
            ph = 7.2,
            tempF = 75.0,
            ammoniaPpm = 0.0,
            nitritePpm = 0.0,
            nitratePpm = 10.0,
            ghDgh = 6.0,
            khDkh = 3.0
        )
        val minorEvaluated = TankParameterCalculator.evaluateLog(recs, minorPhLog)
        val minorSummary = TankParameterCalculator.summarizeCardStatus(recs, minorEvaluated, minorPhLog)
        assertEquals("Stable", minorSummary.label)
        assertEquals(CardSummarySeverity.OPTIMAL, minorSummary.severity)

        // Swing warning elevates to caution
        val swingLogPrev = minorPhLog.copy(timestampMillis = 500L, ph = 6.6)
        val swings = TankParameterCalculator.detectSwings(listOf(swingLogPrev, minorPhLog))
        val swingSummary = TankParameterCalculator.summarizeCardStatus(recs, minorEvaluated, minorPhLog, swings)
        assertEquals("Swing Detected", swingSummary.label)
        assertEquals(CardSummarySeverity.CAUTION, swingSummary.severity)

        // Elevated ammonia no longer escalates the recommended-parameters card to "Toxic Spike";
        // instead, chemistry safety falls back to parameter range evaluation (minor pH variance becomes Out of Range / CAUTION).
        val toxicLog = minorPhLog.copy(ammoniaPpm = 0.5)
        val toxicSummary = TankParameterCalculator.summarizeCardStatus(
            recs,
            TankParameterCalculator.evaluateLog(recs, toxicLog),
            toxicLog
        )
        assertEquals("Out of Range", toxicSummary.label)
        assertEquals(CardSummarySeverity.CAUTION, toxicSummary.severity)

        // Out-of-range reading triggers Out of Range (DANGER)
        val outOfRangeLog = minorPhLog.copy(ghDgh = 15.0)
        val oorSummary = TankParameterCalculator.summarizeCardStatus(
            recs,
            TankParameterCalculator.evaluateLog(recs, outOfRangeLog),
            outOfRangeLog
        )
        assertEquals("Out of Range", oorSummary.label)
        assertEquals(CardSummarySeverity.DANGER, oorSummary.severity)
    }

    @Test
    fun evaluatesCatalogSpeciesCompatibilityAgainstActiveTank() {
        val tankRecs = TankParameterCalculator.calculate(listOf(stock(neonTetra), stock(amazonSword)))
        assertEquals(
            SpeciesCompatibilityStatus.MATCHES,
            TankParameterCalculator.evaluateSpeciesCompatibility(amanoShrimp, tankRecs).status
        )
        val mollyCompat = TankParameterCalculator.evaluateSpeciesCompatibility(molly, tankRecs)
        assertEquals(SpeciesCompatibilityStatus.BORDERLINE, mollyCompat.status)
        assertTrue(WaterParameterKey.PH in mollyCompat.mismatchedParameters)

        val alkalineCichlid = molly.copy(
            id = 99L,
            commonName = "Malawi Cichlid",
            scientificName = "Pseudotropheus zebra",
            phMin = 7.8,
            phMax = 8.6,
            ghMin = 14.0,
            ghMax = 24.0
        )
        val cichlidCompat = TankParameterCalculator.evaluateSpeciesCompatibility(alkalineCichlid, tankRecs)
        assertEquals(SpeciesCompatibilityStatus.OUTSIDE, cichlidCompat.status)
        assertTrue(WaterParameterKey.PH in cichlidCompat.mismatchedParameters)
        assertTrue(WaterParameterKey.GH in cichlidCompat.mismatchedParameters)

        assertEquals(
            SpeciesCompatibilityStatus.NO_DATA,
            TankParameterCalculator.evaluateSpeciesCompatibility(unseededCustomFish, tankRecs).status
        )
    }

    @Test
    fun backupJsonRoundTripsNewCareFieldsAndPreservesLegacyBackups() {
        val json = AquaTrackBackupManager.encodeBackupJson(
            tanks = emptyList(),
            filtrations = emptyList(),
            species = listOf(amazonSword, javaFern),
            stock = emptyList(),
            waterLogs = emptyList(),
            reminders = emptyList(),
            maintenanceLogs = emptyList()
        )
        val parsed = AquaTrackBackupManager.parseBackupJson(json)
        val sword = parsed.species.first { it.commonName == "Amazon Sword" }
        assertEquals(PlantFeedingType.ROOT_FEEDER, sword.feedingType)
        assertEquals(DemandLevel.HIGH, sword.feDemand)
        assertEquals(72.0, sword.tempMinF!!, 0.01)

        val fern = parsed.species.first { it.commonName == "Java Fern" }
        assertTrue(fern.isEpiphyte)

        // Legacy backup without care columns parses cleanly with null/false defaults
        val legacyJson = """
            {
              "tanks": [],
              "species": [
                {
                  "id": 1,
                  "commonName": "Legacy Fish",
                  "scientificName": "Testus legacy",
                  "category": "FISH",
                  "adultSizeIn": 2.0,
                  "baseBioloadScore": 3.0,
                  "filtrationOffsetScore": 0.0,
                  "growthRate": "MEDIUM"
                }
              ]
            }
        """.trimIndent()
        val legacyParsed = AquaTrackBackupManager.parseBackupJson(legacyJson)
        assertEquals(1, legacyParsed.species.size)
        assertNull(legacyParsed.species.first().tempMinF)
        assertNull(legacyParsed.species.first().feedingType)
        assertFalse(legacyParsed.species.first().isEpiphyte)
    }

    @Test
    fun applyPlantProfilePreservesExistingUserOverrides() {
        val existing = SpeciesEntity(
            id = 9L,
            commonName = "Amazon Sword",
            scientificName = "Echinodorus grisebachii",
            category = SpeciesCategory.PLANT,
            adultSizeIn = 14.0,
            baseBioloadScore = 0.0,
            filtrationOffsetScore = 4.5,
            growthRate = GrowthRate.MEDIUM,
            cachedImageUri = "file:///photos/sword.jpg",
            photoVerified = true,
            tempMinF = 74.0 // user override
        )
        val enriched = StarterCareProfiles.applyPlantProfile(
            existing,
            StarterCareProfiles.buildPlantProfileFromCatalogItem(
                com.chrittershomelab.aquarium.domain.model.PlantCatalogItem(
                    slug = "echinodorus-grisebachii",
                    scientificName = "Echinodorus grisebachii",
                    commonNames = listOf("Amazon Sword"),
                    tempC = "20-28",
                    ph = "6.0-7.5",
                    habit = "Rosette",
                    light = "Medium"
                )
            )
        )
        assertEquals(74.0, enriched.tempMinF!!, 0.01) // preserved!
        assertEquals(82.4, enriched.tempMaxF!!, 0.01) // filled!
        assertEquals("file:///photos/sword.jpg", enriched.cachedImageUri)
        assertTrue(enriched.photoVerified)
    }

    @Test
    fun hardnessUnitConversionAndFormattingMatchesSpec() {
        assertEquals("8–10°dGH", WaterParameterKey.GH.formatRange(8.0, 10.0, HardnessUnit.DEGREE_D))
        assertEquals("143–178 ppm", WaterParameterKey.GH.formatRange(8.0, 10.0, HardnessUnit.PPM))
        assertEquals("4–6°dKH", WaterParameterKey.KH.formatRange(4.0, 6.0, HardnessUnit.DEGREE_D))
        assertEquals("71–107 ppm", WaterParameterKey.KH.formatRange(4.0, 6.0, HardnessUnit.PPM))

        assertEquals("143 ppm", WaterParameterKey.GH.formatValue(8.0, HardnessUnit.PPM))
        assertEquals("8°dGH", WaterParameterKey.GH.formatValue(8.0, HardnessUnit.DEGREE_D))

        // Non-hardness parameters stay unaffected by HardnessUnit.
        assertEquals("72–78°F", WaterParameterKey.TEMP_F.formatRange(72.0, 78.0, HardnessUnit.PPM))
        assertEquals("6.5–7.5", WaterParameterKey.PH.formatRange(6.5, 7.5, HardnessUnit.PPM))

        // Input round-trip from ppm back to degrees.
        val convertedDegrees = HardnessUnit.PPM.toDegrees(142.784)
        assertEquals(8.0, convertedDegrees, 0.001)
        assertEquals(8.0, HardnessUnit.DEGREE_D.toDegrees(8.0), 0.001)

        // Plant catalog string ranges convert cleanly.
        assertEquals("9–30 °dGH", HardnessUnit.DEGREE_D.formatHardnessRangeText("9–30", isGh = true))
        assertEquals("161–535 ppm", HardnessUnit.PPM.formatHardnessRangeText("9–30", isGh = true))
        assertEquals("71 ppm", HardnessUnit.PPM.formatHardnessRangeText("4", isGh = false))
    }

    @Test
    fun singlePointOverlapTargetsFormatAsRanges() {
        val dummyDriver = SpeciesBoundDriver("Test Species", 7.0, 7.0)
        val phPoint = SweetSpotRange(
            parameter = WaterParameterKey.PH,
            min = 7.0,
            max = 7.0,
            contributingSpeciesCount = 2,
            highMinDriver = dummyDriver,
            lowMaxDriver = dummyDriver
        )
        assertEquals("6.8–7.2", phPoint.formatTarget(HardnessUnit.DEGREE_D))
        assertEquals("6.8–7.2", phPoint.formatTarget(HardnessUnit.PPM))

        val ghDriver = SpeciesBoundDriver("Test Species", 8.0, 8.0)
        val ghPoint = SweetSpotRange(
            parameter = WaterParameterKey.GH,
            min = 8.0,
            max = 8.0,
            contributingSpeciesCount = 2,
            highMinDriver = ghDriver,
            lowMaxDriver = ghDriver
        )
        assertEquals("7–9°dGH", ghPoint.formatTarget(HardnessUnit.DEGREE_D))
        assertEquals("125–161 ppm", ghPoint.formatTarget(HardnessUnit.PPM))

        val khDriver = SpeciesBoundDriver("Test Species", 4.0, 4.0)
        val khPoint = SweetSpotRange(
            parameter = WaterParameterKey.KH,
            min = 4.0,
            max = 4.0,
            contributingSpeciesCount = 2,
            highMinDriver = khDriver,
            lowMaxDriver = khDriver
        )
        assertEquals("3–5°dKH", khPoint.formatTarget(HardnessUnit.DEGREE_D))
        assertEquals("54–89 ppm", khPoint.formatTarget(HardnessUnit.PPM))
    }
}
