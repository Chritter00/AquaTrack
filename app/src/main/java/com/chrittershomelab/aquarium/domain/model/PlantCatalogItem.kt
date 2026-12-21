package com.chrittershomelab.aquarium.domain.model

import com.chrittershomelab.aquarium.domain.SpeciesNameNormalizer
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
data class PlantNutrients(
    val macros: Map<String, String>? = null,
    val micros: Map<String, String>? = null,
    val fertilization: String? = null
) {
    val nonEmptyMacros: Map<String, String>
        get() = macros?.filterValues { it.isNotBlank() }.orEmpty()

    val nonEmptyMicros: Map<String, String>
        get() = micros?.filterValues { it.isNotBlank() }.orEmpty()

    val hasAnyContent: Boolean
        get() = nonEmptyMacros.isNotEmpty() || nonEmptyMicros.isNotEmpty() || !fertilization.isNullOrBlank()
}

@Serializable
data class PlantCatalogItem(
    val slug: String,
    val scientificName: String,
    val commonNames: List<String> = emptyList(),
    val synonyms: List<String> = emptyList(),
    val rank: String? = null,
    val cultivar: String? = null,
    val description: String? = null,
    val aquariumSuitable: Boolean? = null,
    val url: String? = null,
    val difficulty: String? = null,
    val growthRate: String? = null,
    val habit: String? = null,
    val light: String? = null,
    val co2Added: String? = null,
    val heightCm: String? = null,
    val widthCm: String? = null,
    val tempC: String? = null,
    val ph: String? = null,
    val kh: String? = null,
    val gh: String? = null,
    val usage: List<String> = emptyList(),
    val nutrients: PlantNutrients? = null,
    val tipTrimming: String? = null,
    val tipPropagation: String? = null,
    val tipProblems: String? = null
) {
    val fullScientificName: String
        get() = if (!cultivar.isNullOrBlank() && !scientificName.contains("'$cultivar'", ignoreCase = true)) {
            "$scientificName '$cultivar'"
        } else {
            scientificName
        }

    val displayCommonName: String
        get() = commonNames.firstOrNull { it.isNotBlank() }
            ?.let { SpeciesNameNormalizer.normalizeCommonName(it) }
            ?: SpeciesNameNormalizer.normalizeScientificName(fullScientificName)

    val hasTips: Boolean
        get() = !tipTrimming.isNullOrBlank() || !tipPropagation.isNullOrBlank() || !tipProblems.isNullOrBlank()

    fun maxHeightCm(): Double {
        val raw = heightCm?.trim().orEmpty()
        if (raw.isEmpty()) return 0.0
        val numbers = NUMBER_REGEX.findAll(raw)
            .mapNotNull { it.value.toDoubleOrNull() }
            .toList()
        return numbers.maxOrNull() ?: 0.0
    }

    fun maxHeightInches(): Double {
        val cm = maxHeightCm()
        if (cm <= 0.0) return 0.0
        return ((cm / CM_PER_INCH) * 10.0).roundToInt() / 10.0
    }

    fun estimatedGrowthRate(): GrowthRate {
        val lower = growthRate?.lowercase().orEmpty()
        return when {
            "fast" in lower -> GrowthRate.FAST
            "slow" in lower -> GrowthRate.SLOW
            else -> GrowthRate.MEDIUM
        }
    }

    fun estimatedFiltrationOffsetScore(): Double {
        return when (estimatedGrowthRate()) {
            GrowthRate.SLOW -> 2.2
            GrowthRate.MEDIUM -> 3.5
            GrowthRate.FAST -> 5.5
        }
    }

    companion object {
        private const val CM_PER_INCH = 2.54
        private val NUMBER_REGEX = Regex("\\d+(?:\\.\\d+)?")
    }
}
