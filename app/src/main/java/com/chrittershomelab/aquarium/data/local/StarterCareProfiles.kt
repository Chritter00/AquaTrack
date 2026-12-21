package com.chrittershomelab.aquarium.data.local

import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.domain.model.AnimalWaterProfile
import com.chrittershomelab.aquarium.domain.model.Co2Requirement
import com.chrittershomelab.aquarium.domain.model.DemandLevel
import com.chrittershomelab.aquarium.domain.model.LightDemand
import com.chrittershomelab.aquarium.domain.model.PlantCareProfile
import com.chrittershomelab.aquarium.domain.model.PlantCatalogItem
import com.chrittershomelab.aquarium.domain.model.PlantFeedingType
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Curated offline water chemistry ranges for starter fish and invertebrates,
 * plus safe non-destructive merge helpers for plant care & nutrient profiles.
 */
object StarterCareProfiles {

    private val RANGE_NUM_REGEX = Regex("\\d+(?:\\.\\d+)?")

    val animalProfilesByScientificName: Map<String, AnimalWaterProfile> = mapOf(
        // Tetras & Characins
        "phenacogrammus interruptus" to AnimalWaterProfile(74.0, 82.0, 6.0, 7.5, 4.0, 14.0, 2.0, 8.0, maxNitratePpm = 30.0),
        "gymnocorymbus ternetzi" to AnimalWaterProfile(70.0, 79.0, 6.0, 7.5, 4.0, 14.0, 2.0, 10.0, maxNitratePpm = 40.0),
        "paracheirodon innesi" to AnimalWaterProfile(70.0, 78.0, 6.0, 7.0, 2.0, 10.0, 1.0, 5.0, 80.0, 220.0, maxNitratePpm = 25.0),
        "paracheirodon axelrodi" to AnimalWaterProfile(74.0, 82.0, 5.5, 7.0, 1.0, 8.0, 0.5, 4.0, 60.0, 180.0, maxNitratePpm = 20.0),
        "hemigrammus rhodostomus" to AnimalWaterProfile(75.0, 82.0, 5.8, 7.0, 2.0, 10.0, 1.0, 4.0, 60.0, 200.0, maxNitratePpm = 20.0),
        "hyphessobrycon amandae" to AnimalWaterProfile(73.0, 82.0, 5.8, 7.2, 2.0, 10.0, 1.0, 6.0, 80.0, 220.0, maxNitratePpm = 25.0),
        "hyphessobrycon eques" to AnimalWaterProfile(72.0, 79.0, 6.0, 7.5, 4.0, 15.0, 2.0, 10.0, maxNitratePpm = 35.0),
        "moenkhausia pittieri" to AnimalWaterProfile(74.0, 82.0, 6.0, 7.2, 2.0, 12.0, 1.0, 6.0, maxNitratePpm = 30.0),
        "nematobrycon palmeri" to AnimalWaterProfile(73.0, 81.0, 5.8, 7.2, 2.0, 10.0, 1.0, 5.0, maxNitratePpm = 30.0),
        "hasemania nana" to AnimalWaterProfile(72.0, 82.0, 6.0, 7.5, 4.0, 15.0, 2.0, 8.0, maxNitratePpm = 35.0),

        // Corydoras & Catfish
        "corydoras aeneus" to AnimalWaterProfile(70.0, 79.0, 6.0, 7.8, 3.0, 14.0, 2.0, 10.0, maxNitratePpm = 35.0),
        "corydoras paleatus" to AnimalWaterProfile(65.0, 75.0, 6.0, 7.8, 3.0, 14.0, 2.0, 10.0, maxNitratePpm = 35.0),
        "corydoras panda" to AnimalWaterProfile(68.0, 77.0, 6.0, 7.2, 2.0, 10.0, 1.0, 6.0, 80.0, 240.0, maxNitratePpm = 25.0),
        "corydoras sterbai" to AnimalWaterProfile(74.0, 82.0, 6.0, 7.4, 2.0, 12.0, 1.0, 6.0, maxNitratePpm = 30.0),
        "corydoras trilineatus" to AnimalWaterProfile(72.0, 79.0, 6.0, 7.5, 2.0, 12.0, 1.0, 6.0, maxNitratePpm = 30.0),
        "corydoras pygmaeus" to AnimalWaterProfile(72.0, 79.0, 6.0, 7.4, 2.0, 10.0, 1.0, 6.0, 80.0, 220.0, maxNitratePpm = 25.0),
        "otocinclus vittatus" to AnimalWaterProfile(72.0, 79.0, 6.2, 7.4, 3.0, 12.0, 1.0, 6.0, 80.0, 250.0, maxNitratePpm = 20.0),
        "ancistrus cirrhosus" to AnimalWaterProfile(72.0, 80.0, 6.5, 7.6, 4.0, 15.0, 2.0, 10.0, maxNitratePpm = 35.0),
        "panaqolus maccus" to AnimalWaterProfile(73.0, 82.0, 6.2, 7.5, 3.0, 12.0, 1.0, 8.0, maxNitratePpm = 30.0),
        "pangio kuhlii" to AnimalWaterProfile(74.0, 82.0, 5.8, 7.2, 2.0, 10.0, 1.0, 5.0, maxNitratePpm = 25.0),

        // Rasboras, Danios & Barbs
        "trigonostigma heteromorpha" to AnimalWaterProfile(73.0, 81.0, 6.0, 7.5, 2.0, 12.0, 1.0, 6.0, maxNitratePpm = 30.0),
        "boraras brigittae" to AnimalWaterProfile(75.0, 82.0, 5.5, 7.0, 1.0, 8.0, 0.5, 4.0, 60.0, 180.0, maxNitratePpm = 20.0),
        "danio margaritatus" to AnimalWaterProfile(68.0, 76.0, 6.5, 7.5, 4.0, 12.0, 2.0, 8.0, maxNitratePpm = 30.0),
        "danio rerio" to AnimalWaterProfile(64.0, 77.0, 6.5, 7.8, 4.0, 16.0, 2.0, 10.0, maxNitratePpm = 40.0),
        "puntius titteya" to AnimalWaterProfile(73.0, 81.0, 6.0, 7.5, 3.0, 14.0, 2.0, 8.0, maxNitratePpm = 35.0),
        "puntius tetrazona" to AnimalWaterProfile(72.0, 79.0, 6.0, 7.5, 4.0, 15.0, 2.0, 10.0, maxNitratePpm = 35.0),
        "pethia padamya" to AnimalWaterProfile(68.0, 78.0, 6.5, 7.8, 4.0, 15.0, 2.0, 10.0, maxNitratePpm = 35.0),

        // Livebearers (harder, alkaline water)
        "poecilia reticulata" to AnimalWaterProfile(72.0, 82.0, 7.0, 8.2, 8.0, 20.0, 4.0, 14.0, 200.0, 450.0, maxNitratePpm = 40.0),
        "poecilia wingei" to AnimalWaterProfile(72.0, 82.0, 7.0, 8.2, 8.0, 20.0, 4.0, 14.0, 200.0, 450.0, maxNitratePpm = 40.0),
        "xiphophorus maculatus" to AnimalWaterProfile(70.0, 80.0, 7.0, 8.2, 8.0, 20.0, 4.0, 14.0, 200.0, 450.0, maxNitratePpm = 40.0),
        "xiphophorus hellerii" to AnimalWaterProfile(72.0, 82.0, 7.0, 8.3, 8.0, 22.0, 4.0, 14.0, 200.0, 450.0, maxNitratePpm = 40.0),
        "poecilia sphenops" to AnimalWaterProfile(74.0, 82.0, 7.2, 8.4, 10.0, 25.0, 5.0, 16.0, 250.0, 500.0, maxNitratePpm = 40.0),

        // Centerpiece Fish
        "pterophyllum scalare" to AnimalWaterProfile(76.0, 84.0, 6.0, 7.4, 2.0, 12.0, 1.0, 6.0, maxNitratePpm = 25.0),
        "mikrogeophagus ramirezi" to AnimalWaterProfile(78.0, 85.0, 5.5, 6.8, 1.0, 6.0, 0.5, 3.0, 50.0, 160.0, maxNitratePpm = 15.0),
        "mikrogeophagus altispinosus" to AnimalWaterProfile(72.0, 79.0, 6.0, 7.4, 3.0, 12.0, 1.0, 6.0, maxNitratePpm = 25.0),
        "pelvicachromis pulcher" to AnimalWaterProfile(75.0, 81.0, 6.0, 7.6, 4.0, 14.0, 2.0, 8.0, maxNitratePpm = 30.0),
        "apistogramma cacatuoides" to AnimalWaterProfile(75.0, 82.0, 6.0, 7.2, 2.0, 10.0, 1.0, 6.0, maxNitratePpm = 20.0),
        "betta splendens" to AnimalWaterProfile(76.0, 82.0, 6.5, 7.5, 3.0, 12.0, 2.0, 8.0, maxNitratePpm = 30.0),
        "trichopodus leerii" to AnimalWaterProfile(76.0, 82.0, 6.0, 7.5, 3.0, 12.0, 1.0, 8.0, maxNitratePpm = 30.0),
        "trichogaster chuna" to AnimalWaterProfile(72.0, 81.0, 6.0, 7.5, 3.0, 12.0, 1.0, 8.0, maxNitratePpm = 30.0),
        "trichogaster lalius" to AnimalWaterProfile(74.0, 82.0, 6.0, 7.5, 3.0, 12.0, 2.0, 8.0, maxNitratePpm = 30.0),
        "melanotaenia boesemani" to AnimalWaterProfile(75.0, 82.0, 7.0, 8.0, 6.0, 18.0, 4.0, 12.0, maxNitratePpm = 30.0),
        "melanotaenia praecox" to AnimalWaterProfile(74.0, 80.0, 6.5, 7.6, 4.0, 14.0, 2.0, 10.0, maxNitratePpm = 30.0),

        // Freshwater Invertebrates
        "caridina multidentata" to AnimalWaterProfile(65.0, 78.0, 6.5, 7.6, 4.0, 14.0, 2.0, 8.0, 120.0, 300.0, maxNitratePpm = 25.0),
        "neocaridina davidi" to AnimalWaterProfile(65.0, 78.0, 6.5, 8.0, 6.0, 14.0, 2.0, 8.0, 150.0, 300.0, maxNitratePpm = 25.0),
        "neritina natalensis" to AnimalWaterProfile(72.0, 79.0, 7.0, 8.2, 6.0, 18.0, 4.0, 12.0, maxNitratePpm = 30.0),
        "pomacea diffusa" to AnimalWaterProfile(68.0, 82.0, 7.2, 8.4, 8.0, 20.0, 4.0, 14.0, maxNitratePpm = 30.0),
        "anentome helena" to AnimalWaterProfile(68.0, 80.0, 7.0, 8.0, 6.0, 18.0, 3.0, 12.0, maxNitratePpm = 35.0),
        "atyopsis moluccensis" to AnimalWaterProfile(70.0, 80.0, 6.5, 7.6, 4.0, 12.0, 2.0, 8.0, maxNitratePpm = 20.0)
    )

    fun animalProfileFor(scientificName: String): AnimalWaterProfile? =
        animalProfilesByScientificName[scientificName.trim().lowercase(Locale.ROOT)]

    fun applyAnimalProfile(entity: SpeciesEntity, profile: AnimalWaterProfile?): SpeciesEntity {
        if (profile == null) return entity
        return entity.copy(
            tempMinF = entity.tempMinF ?: profile.tempMinF,
            tempMaxF = entity.tempMaxF ?: profile.tempMaxF,
            phMin = entity.phMin ?: profile.phMin,
            phMax = entity.phMax ?: profile.phMax,
            ghMin = entity.ghMin ?: profile.ghMin,
            ghMax = entity.ghMax ?: profile.ghMax,
            khMin = entity.khMin ?: profile.khMin,
            khMax = entity.khMax ?: profile.khMax,
            tdsMin = entity.tdsMin ?: profile.tdsMin,
            tdsMax = entity.tdsMax ?: profile.tdsMax,
            maxNitratePpm = entity.maxNitratePpm ?: profile.maxNitratePpm
        )
    }

    fun applyPlantProfile(entity: SpeciesEntity, profile: PlantCareProfile?): SpeciesEntity {
        if (profile == null) return entity
        return entity.copy(
            tempMinF = entity.tempMinF ?: profile.tempMinF,
            tempMaxF = entity.tempMaxF ?: profile.tempMaxF,
            phMin = entity.phMin ?: profile.phMin,
            phMax = entity.phMax ?: profile.phMax,
            ghMin = entity.ghMin ?: profile.ghMin,
            ghMax = entity.ghMax ?: profile.ghMax,
            khMin = entity.khMin ?: profile.khMin,
            khMax = entity.khMax ?: profile.khMax,
            tdsMin = entity.tdsMin ?: profile.tdsMin,
            tdsMax = entity.tdsMax ?: profile.tdsMax,
            lightDemand = entity.lightDemand ?: profile.lightDemand,
            co2Required = entity.co2Required ?: profile.co2Required,
            feedingType = entity.feedingType ?: profile.feedingType,
            no3Demand = entity.no3Demand ?: profile.macroDemand?.no3,
            po4Demand = entity.po4Demand ?: profile.macroDemand?.po4,
            kDemand = entity.kDemand ?: profile.macroDemand?.k,
            feDemand = entity.feDemand ?: profile.microDemand?.fe,
            traceDemand = entity.traceDemand ?: profile.microDemand?.trace,
            targetNo3Min = entity.targetNo3Min ?: profile.targetNo3Min,
            targetNo3Max = entity.targetNo3Max ?: profile.targetNo3Max,
            targetPo4Min = entity.targetPo4Min ?: profile.targetPo4Min,
            targetPo4Max = entity.targetPo4Max ?: profile.targetPo4Max,
            targetKMin = entity.targetKMin ?: profile.targetPotassiumMin,
            targetKMax = entity.targetKMax ?: profile.targetPotassiumMax,
            isFloater = entity.isFloater || profile.isFloater,
            isEpiphyte = entity.isEpiphyte || profile.isEpiphyte
        )
    }

    /**
     * Merges a curated [PlantCareProfile] (from plant_catalog.json) with fields parsed
     * from an AquariumPlantDB [PlantCatalogItem] when importing a plant from offline search.
     */
    fun buildPlantProfileFromCatalogItem(
        item: PlantCatalogItem,
        curated: PlantCareProfile? = null
    ): PlantCareProfile {
        val tempC = parseRange(item.tempC)
        val parsedTempMinF = tempC?.first?.let(::celsiusToFahrenheitRounded)
        val parsedTempMaxF = tempC?.second?.let(::celsiusToFahrenheitRounded)
        val ph = parseRange(item.ph)
        val gh = parseRange(item.gh)
        val kh = parseRange(item.kh)

        val no3Range = parseRange(item.nutrients?.macros?.get("no3"))
        val po4Range = parseRange(item.nutrients?.macros?.get("po4"))
        val kRange = parseRange(item.nutrients?.macros?.get("k"))

        val habitLower = item.habit?.lowercase(Locale.ROOT).orEmpty()
        val parsedFloater = "float" in habitLower
        val parsedEpiphyte = "epiphyte" in habitLower || "rhizome" in habitLower || "moss" in habitLower

        val parsedFeeding = when {
            parsedFloater || parsedEpiphyte -> PlantFeedingType.WATER_COLUMN
            "rosette" in habitLower -> PlantFeedingType.ROOT_FEEDER
            "stem" in habitLower || "carpet" in habitLower -> PlantFeedingType.BOTH
            else -> null
        }

        val parsedLight = parseLightDemand(item.light)
        val parsedCo2 = parseCo2Requirement(item.co2Added)

        return PlantCareProfile(
            commonName = curated?.commonName?.ifBlank { item.displayCommonName } ?: item.displayCommonName,
            scientificName = item.fullScientificName,
            tempMinF = curated?.tempMinF ?: parsedTempMinF,
            tempMaxF = curated?.tempMaxF ?: parsedTempMaxF,
            phMin = curated?.phMin ?: ph?.first,
            phMax = curated?.phMax ?: ph?.second,
            ghMin = curated?.ghMin ?: gh?.first,
            ghMax = curated?.ghMax ?: gh?.second,
            khMin = curated?.khMin ?: kh?.first,
            khMax = curated?.khMax ?: kh?.second,
            tdsMin = curated?.tdsMin,
            tdsMax = curated?.tdsMax,
            lightDemand = curated?.lightDemand ?: parsedLight,
            co2Required = curated?.co2Required ?: parsedCo2,
            feedingType = curated?.feedingType ?: parsedFeeding,
            macroDemand = curated?.macroDemand ?: inferMacroDemand(no3Range, po4Range, kRange),
            microDemand = curated?.microDemand,
            targetNo3Min = curated?.targetNo3Min ?: no3Range?.first,
            targetNo3Max = curated?.targetNo3Max ?: no3Range?.second,
            targetPo4Min = curated?.targetPo4Min ?: po4Range?.first,
            targetPo4Max = curated?.targetPo4Max ?: po4Range?.second,
            targetPotassiumMin = curated?.targetPotassiumMin ?: kRange?.first,
            targetPotassiumMax = curated?.targetPotassiumMax ?: kRange?.second,
            isFloater = curated?.isFloater ?: parsedFloater,
            isEpiphyte = curated?.isEpiphyte ?: parsedEpiphyte
        )
    }

    fun applyDefaultProfile(
        entity: SpeciesEntity,
        plantProfilesBySci: Map<String, PlantCareProfile>
    ): SpeciesEntity {
        return if (entity.category == SpeciesCategory.PLANT) {
            val plantProfile = plantProfilesBySci[entity.scientificName.trim().lowercase(Locale.ROOT)]
            applyPlantProfile(entity, plantProfile)
        } else {
            applyAnimalProfile(entity, animalProfileFor(entity.scientificName))
        }
    }

    private fun inferMacroDemand(
        no3: Pair<Double, Double>?,
        po4: Pair<Double, Double>?,
        k: Pair<Double, Double>?
    ): com.chrittershomelab.aquarium.domain.model.MacroDemandProfile? {
        if (no3 == null && po4 == null && k == null) return null
        return com.chrittershomelab.aquarium.domain.model.MacroDemandProfile(
            no3 = no3?.let { if (it.second >= 35.0) DemandLevel.HIGH else DemandLevel.MEDIUM },
            po4 = po4?.let { if (it.second >= 2.5) DemandLevel.HIGH else DemandLevel.MEDIUM },
            k = k?.let { if (it.second >= 25.0) DemandLevel.HIGH else DemandLevel.MEDIUM }
        )
    }

    internal fun parseRange(raw: String?): Pair<Double, Double>? {
        if (raw.isNullOrBlank()) return null
        val nums = RANGE_NUM_REGEX.findAll(raw)
            .mapNotNull { it.value.toDoubleOrNull() }
            .toList()
        if (nums.isEmpty()) return null
        val min = nums.minOrNull() ?: return null
        val max = nums.maxOrNull() ?: return null
        return min to max
    }

    private fun celsiusToFahrenheitRounded(c: Double): Double =
        ((c * 9.0 / 5.0 + 32.0) * 10.0).roundToInt() / 10.0

    private fun parseLightDemand(raw: String?): LightDemand? {
        val lower = raw?.lowercase(Locale.ROOT).orEmpty()
        if (lower.isBlank()) return null
        return when {
            "high" in lower -> LightDemand.HIGH
            "medium" in lower || "moderate" in lower -> LightDemand.MEDIUM
            "low" in lower -> LightDemand.LOW
            else -> null
        }
    }

    private fun parseCo2Requirement(raw: String?): Co2Requirement? {
        val lower = raw?.lowercase(Locale.ROOT).orEmpty()
        if (lower.isBlank()) return null
        return when {
            "recommend" in lower || "required" in lower || "need" == lower -> Co2Requirement.RECOMMENDED
            "help" in lower || "optional" in lower -> Co2Requirement.OPTIONAL
            "not needed" in lower || "none" in lower || "no" == lower -> Co2Requirement.NONE
            else -> null
        }
    }
}
