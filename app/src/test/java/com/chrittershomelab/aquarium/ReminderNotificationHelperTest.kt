package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies
import com.chrittershomelab.aquarium.domain.model.FilterType
import com.chrittershomelab.aquarium.domain.model.GrowthRate
import com.chrittershomelab.aquarium.domain.model.ReminderType
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.reminders.ConfigurableNotificationStyle
import com.chrittershomelab.aquarium.reminders.ReminderNotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderNotificationHelperTest {

    private data class ExpectedMapping(
        val channelId: String,
        val soundResId: Int?,
        val expectedSoundName: String?
    )

    private val expectedMappings: Map<ReminderType, ExpectedMapping> = mapOf(
        ReminderType.WATER_CHANGE to ExpectedMapping(
            channelId = "aquatrack_water_change",
            soundResId = R.raw.waterchange,
            expectedSoundName = "waterchange"
        ),
        ReminderType.FERT_DOSE to ExpectedMapping(
            channelId = "aquatrack_dosing",
            soundResId = R.raw.fertz,
            expectedSoundName = "fertz"
        ),
        ReminderType.PLANT_TRIM to ExpectedMapping(
            channelId = "aquatrack_plants",
            soundResId = R.raw.scissor_snip_clean,
            expectedSoundName = "scissor_snip_clean"
        ),
        ReminderType.FILTER_CLEAN to ExpectedMapping(
            channelId = "aquatrack_filter",
            soundResId = R.raw.filter_cleaning,
            expectedSoundName = "filter_cleaning"
        ),
        ReminderType.FEEDING to ExpectedMapping(
            channelId = "aquatrack_feeding",
            soundResId = R.raw.fish_food_shaking,
            expectedSoundName = "fish_food_shaking"
        ),
        ReminderType.WATER_TEST to ExpectedMapping(
            channelId = "aquatrack_testing",
            soundResId = R.raw.water_test,
            expectedSoundName = "water_test"
        ),
        ReminderType.CUSTOM to ExpectedMapping(
            channelId = "aquatrack_maintenance_channel",
            soundResId = null,
            expectedSoundName = null
        )
    )

    @Test
    fun allReminderTypesHaveExpectedChannelIdAndSoundResource() {
        assertEquals(
            "Every ReminderType entry must have an expected mapping in this test",
            ReminderType.entries.toSet(),
            expectedMappings.keys
        )

        val rawFieldNamesById: Map<Int, String> = R.raw::class.java.fields
            .filter { it.type == Int::class.javaPrimitiveType }
            .associate { field -> field.getInt(null) to field.name }

        ReminderType.entries.forEach { type ->
            val expected = expectedMappings.getValue(type)
            val spec = ReminderNotificationHelper.channelSpecFor(type)

            assertEquals("Channel ID mismatch for $type", expected.channelId, spec.id)
            assertEquals("Sound resource ID mismatch for $type", expected.soundResId, spec.soundResId)

            val actualSoundName = spec.soundResId?.let { rawFieldNamesById[it] }
            if (expected.expectedSoundName == null) {
                assertNull("Expected null sound for $type", actualSoundName)
            } else {
                assertEquals(
                    "Sound resource name mismatch for $type",
                    expected.expectedSoundName,
                    actualSoundName
                )
            }
        }
    }

    @Test
    fun noLegacyChannelIdsAreActivelyAssigned() {
        val activeChannelIds = ReminderType.entries
            .map { ReminderNotificationHelper.channelSpecFor(it).id }
            .toSet()

        val legacyIds = listOf(
            "aquatrack_water_change_channel",
            "aquatrack_water_change_channel_v2",
            "aquatrack_fert_dose_channel",
            "aquatrack_fert_dose_channel_v2",
            "aquatrack_plant_trim_channel",
            "aquatrack_plant_trim_channel_v2",
            "aquatrack_plant_trim_channel_v3",
            "aquatrack_filter_clean_channel",
            "aquatrack_filter_clean_channel_v2",
            "aquatrack_feeding_channel",
            "aquatrack_feeding_channel_v2",
            "aquatrack_water_test_channel",
            "aquatrack_water_test_channel_v2"
        )

        assertTrue(
            "LEGACY_CHANNEL_IDS should contain all deprecated channel IDs",
            ReminderNotificationHelper.LEGACY_CHANNEL_IDS.containsAll(legacyIds)
        )

        legacyIds.forEach { legacyId ->
            assertFalse(
                "Legacy channel ID '$legacyId' must not be assigned to any active ReminderType",
                legacyId in activeChannelIds
            )
        }
    }

    @Test
    fun allReminderCategoriesHaveUniqueNotificationIds() {
        val ids = ReminderType.entries.map { ReminderNotificationHelper.categoryNotificationIdFor(it) }
        assertEquals(
            "Every reminder category must have a unique base notification ID",
            ids.size,
            ids.toSet().size
        )
    }

    @Test
    fun accentColorMatchesSpec() {
        assertEquals(0xFF2EF2A1.toInt(), ReminderNotificationHelper.NOTIFICATION_ACCENT_COLOR)
    }

    @Test
    fun configurableNotificationStyleRoundTripsAndDefaultsToProgress() {
        assertEquals(
            ConfigurableNotificationStyle.PROGRESS_LIVE_UPDATE,
            ConfigurableNotificationStyle.fromKey(null)
        )
        assertEquals(
            ConfigurableNotificationStyle.PROGRESS_LIVE_UPDATE,
            ConfigurableNotificationStyle.fromKey("unknown")
        )
        ConfigurableNotificationStyle.entries.forEach { style ->
            assertEquals(style, ConfigurableNotificationStyle.fromKey(style.storageKey))
        }
    }

    @Test
    fun progressStepLabelsAndContentTextMatchExpectedSequence() {
        assertEquals(
            "Drain 35% • Step 1/4 (25%)",
            ReminderNotificationHelper.formatProgressContentText(ReminderType.WATER_CHANGE, step = 1, targetPct = 35)
        )
        assertEquals(
            "Dechlorinate • Step 2/4 (50%)",
            ReminderNotificationHelper.formatProgressContentText(ReminderType.WATER_CHANGE, step = 2, targetPct = 35)
        )
        assertEquals(
            "Refill • Step 3/4 (75%)",
            ReminderNotificationHelper.formatProgressContentText(ReminderType.WATER_CHANGE, step = 3, targetPct = 35)
        )
        assertEquals(
            "Verify Temp • Step 4/4 (100%)",
            ReminderNotificationHelper.formatProgressContentText(ReminderType.WATER_CHANGE, step = 4, targetPct = 35)
        )

        assertEquals(
            "Sample • Step 1/4 (25%)",
            ReminderNotificationHelper.formatProgressContentText(ReminderType.WATER_TEST, step = 1)
        )
        assertEquals(
            "Reagents • Step 2/4 (50%)",
            ReminderNotificationHelper.formatProgressContentText(ReminderType.WATER_TEST, step = 2)
        )
        assertEquals(
            "Wait 5 min • Step 3/4 (75%)",
            ReminderNotificationHelper.formatProgressContentText(ReminderType.WATER_TEST, step = 3)
        )
        assertEquals(
            "Log Results • Step 4/4 (100%)",
            ReminderNotificationHelper.formatProgressContentText(ReminderType.WATER_TEST, step = 4)
        )
    }

    @Test
    fun progressSegmentColorsFillBasedOnCurrentStep() {
        val active = 0xFF2EF2A1.toInt()
        val inactive = 0xFF1D4548.toInt()

        assertEquals(listOf(active, inactive, inactive, inactive), ReminderNotificationHelper.progressSegmentColors(1))
        assertEquals(listOf(active, active, inactive, inactive), ReminderNotificationHelper.progressSegmentColors(2))
        assertEquals(listOf(active, active, active, inactive), ReminderNotificationHelper.progressSegmentColors(3))
        assertEquals(listOf(active, active, active, active), ReminderNotificationHelper.progressSegmentColors(4))
    }

    @Test
    fun formatPpmPreservesDecimalsWithoutTruncating() {
        assertEquals("0", ReminderNotificationHelper.formatPpm(0.0))
        assertEquals("0.25", ReminderNotificationHelper.formatPpm(0.25))
        assertEquals("0.5", ReminderNotificationHelper.formatPpm(0.5))
        assertEquals("20", ReminderNotificationHelper.formatPpm(20.0))
        assertEquals("12.75", ReminderNotificationHelper.formatPpm(12.75))
    }

    @Test
    fun feedingBigTextOnlyMentionsBottomDwellersWhenPresent() {
        val midwaterOnly = listOf(
            fakeStock("Neon Tetra", "Paracheirodon innesi", SpeciesCategory.FISH),
            fakeStock("Harlequin Rasbora", "Trigonostigma heteromorpha", SpeciesCategory.FISH)
        )
        val midwaterText = ReminderNotificationHelper.buildFeedingBigText("Community 20g", midwaterOnly)
        assertFalse(midwaterText.contains("bottom", ignoreCase = true))
        assertTrue(midwaterText.contains("Neon Tetra"))

        val withBottomDwellers = midwaterOnly + fakeStock("Sterbai Cory", "Corydoras sterbai", SpeciesCategory.FISH)
        val bottomText = ReminderNotificationHelper.buildFeedingBigText("Community 20g", withBottomDwellers)
        assertTrue(bottomText.contains("bottom dwellers", ignoreCase = true))

        val emptyText = ReminderNotificationHelper.buildFeedingBigText("Display Tank", emptyList())
        assertFalse(emptyText.contains("bottom", ignoreCase = true))
        assertTrue(emptyText.contains("all fish in Display Tank"))
    }

    @Test
    fun plantTrimBigTextPrioritizesFastGrowersFromActualTank() {
        val plants = listOf(
            fakeStock("Anubias Nana", "Anubias barteri", SpeciesCategory.PLANT, GrowthRate.SLOW),
            fakeStock("Water Wisteria", "Hygrophila difformis", SpeciesCategory.PLANT, GrowthRate.FAST),
            fakeStock("Water Lettuce", "Pistia stratiotes", SpeciesCategory.PLANT, GrowthRate.FAST, isFloater = true)
        )
        val trimText = ReminderNotificationHelper.buildPlantTrimBigText("Trim Plants", "Planted 40B", plants)
        assertTrue(trimText.contains("Water Lettuce"))
        assertTrue(trimText.contains("Water Wisteria"))
        assertFalse(trimText.contains("Anubias"))
        assertFalse(trimText.contains("Rotala"))
        assertFalse(trimText.contains("Ludwigia"))

        val emptyText = ReminderNotificationHelper.buildPlantTrimBigText("Weekly Trim", "Bare Tank", emptyList())
        assertEquals("Weekly Trim is due for Bare Tank.", emptyText)
    }

    @Test
    fun filterCleanBigTextOnlyMentionsMediaWhenSpecified() {
        val genericFilter = listOf(
            TankFiltrationEntity(
                id = 1L,
                tankId = 1L,
                filterType = FilterType.HOB,
                label = "AquaClear 50"
            )
        )
        val genericText = ReminderNotificationHelper.buildFilterCleanBigText(
            title = "Monthly Filter Check",
            tankName = "Living Room 40B",
            filtrations = genericFilter
        )
        assertTrue(genericText.contains("Monthly Filter Check"))
        assertTrue(genericText.contains("Living Room 40B"))
        assertTrue(genericText.contains("AquaClear 50"))
        assertFalse(genericText.contains("floss", ignoreCase = true))
        assertFalse(genericText.contains("biological rings", ignoreCase = true))

        val padText = ReminderNotificationHelper.buildFilterCleanBigText(
            title = "Replace Polishing Pad",
            tankName = "Living Room 40B",
            filtrations = genericFilter
        )
        assertTrue(padText.contains("floss/polishing pad", ignoreCase = true))
        assertFalse(padText.contains("biological rings", ignoreCase = true))
    }

    @Test
    fun dosingMetricsDoNotInventHardcodedValues() {
        val emptyMetrics = ReminderNotificationHelper.buildDosingMetrics("Dose All-in-One", null)
        assertTrue(emptyMetrics.isEmpty())

        val parsed = ReminderNotificationHelper.buildDosingMetrics("Dose Potassium 4 mL (12 ppm)", 6.5f)
        assertEquals(3, parsed.size)
        assertEquals("4", parsed[0].value)
        assertEquals("mL", parsed[0].unit)
        assertEquals("12", parsed[1].value)
        assertEquals("ppm", parsed[1].unit)
        assertEquals("6.5", parsed[2].value)
        assertEquals("h", parsed[2].unit)
    }

    private fun fakeStock(
        commonName: String,
        scientificName: String,
        category: SpeciesCategory,
        growthRate: GrowthRate = GrowthRate.MEDIUM,
        isFloater: Boolean = false
    ): TankStockWithSpecies {
        val species = SpeciesEntity(
            id = commonName.hashCode().toLong(),
            commonName = commonName,
            scientificName = scientificName,
            category = category,
            adultSizeIn = 2.0,
            baseBioloadScore = 1.0,
            filtrationOffsetScore = 0.0,
            growthRate = growthRate,
            isFloater = isFloater
        )
        val stock = TankStockEntity(
            id = commonName.hashCode().toLong(),
            tankId = 1L,
            speciesId = species.id,
            quantity = 1
        )
        return TankStockWithSpecies(stock = stock, species = species)
    }
}
