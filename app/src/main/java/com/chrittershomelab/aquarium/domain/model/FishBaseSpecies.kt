package com.chrittershomelab.aquarium.domain.model

import com.chrittershomelab.aquarium.domain.SpeciesNameNormalizer
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
data class FishBaseSpecies(
    val specCode: Int,
    val scientificName: String,
    val commonName: String = "",
    val altNames: String = "",
    val synonyms: String = "",
    val maxLengthCm: Double = 0.0,
    val isBrackish: Int = 0
) {
    val displayCommonName: String
        get() = if (commonName.isNotBlank()) {
            SpeciesNameNormalizer.normalizeCommonName(commonName)
        } else {
            SpeciesNameNormalizer.normalizeScientificName(scientificName)
        }

    val isBrackishTolerant: Boolean
        get() = isBrackish == 1

    fun maxLengthInches(): Double {
        if (maxLengthCm <= 0.0) return 0.0
        return ((maxLengthCm / CM_PER_INCH) * 10.0).roundToInt() / 10.0
    }

    fun estimatedBioloadScore(): Double {
        val inches = maxLengthInches()
        if (inches <= 0.0) return DEFAULT_FALLBACK_BIOLOAD_SCORE
        return (((inches * 1.8).coerceIn(1.2, 40.0)) * 10.0).roundToInt() / 10.0
    }

    companion object {
        private const val CM_PER_INCH = 2.54
        private const val DEFAULT_FALLBACK_BIOLOAD_SCORE = 3.0
    }
}
