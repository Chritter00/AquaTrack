package com.chrittershomelab.aquarium.domain.model

import kotlin.math.roundToInt

/**
 * Care-sheet summary fetched on demand from Aquarist Atlas:
 * https://www.aquaristatlas.com/api/v1/species/{slug}.json
 * and cached locally in Room for offline reuse.
 */
data class AquaristAtlasSpeciesCare(
    val slug: String,
    val scientificName: String,
    val commonNames: List<String> = emptyList(),
    val authority: String? = null,
    val family: String? = null,
    val genus: String? = null,
    val lede: String? = null,
    val maxLengthCm: Double? = null,
    val approximateSizeText: String? = null,
    val tempMinC: Double? = null,
    val tempMaxC: Double? = null,
    val phMin: Double? = null,
    val phMax: Double? = null,
    val ghMin: Double? = null,
    val ghMax: Double? = null,
    val khMin: Double? = null,
    val khMax: Double? = null,
    val tdsMin: Double? = null,
    val tdsMax: Double? = null,
    val maxNitratePpm: Double? = null,
    val diet: String? = null,
    val breedingMode: String? = null,
    val breedingParentalCare: String? = null,
    val tankSizeLabel: String? = null,
    val tankGallons: String? = null,
    val groupOf: Int? = null,
    val iucnStatus: String? = null,
    val iucnStatusLabel: String? = null,
    val countries: List<String> = emptyList(),
    val sourceUrl: String = "",
    val attribution: String = "",
    val hobbyNote: String? = null,
    val tempMinFOverride: Double? = null,
    val tempMaxFOverride: Double? = null,
    val adultSizeInOverride: Double? = null,
    val baseBioloadScoreOverride: Double? = null,
    val fromCache: Boolean = false,
    val fetchedAtMillis: Long = 0L
) {
    val tempMinF: Double?
        get() = tempMinFOverride ?: tempMinC?.let { celsiusToFahrenheitRounded(it) }

    val tempMaxF: Double?
        get() = tempMaxFOverride ?: tempMaxC?.let { celsiusToFahrenheitRounded(it) }

    val adultSizeInches: Double?
        get() = adultSizeInOverride ?: maxLengthCm?.takeIf { it > 0.0 }?.let {
            ((it / CM_PER_INCH) * 10.0).roundToInt() / 10.0
        }

    val effectiveAttributionUrl: String
        get() = sourceUrl.ifBlank { "https://www.aquaristatlas.com/species/$slug/" }

    val breedingSummary: String?
        get() = listOfNotNull(
            breedingMode?.trim()?.takeIf { it.isNotEmpty() },
            breedingParentalCare?.trim()?.takeIf { it.isNotEmpty() }?.let { "Parental care: $it" }
        ).takeIf { it.isNotEmpty() }?.joinToString(" • ")

    fun withVariantOverlay(variant: HobbyVariant?): AquaristAtlasSpeciesCare {
        if (variant == null) return this
        val overrides = variant.parameterOverrides
        return copy(
            maxLengthCm = overrides?.maxLengthCm ?: maxLengthCm,
            adultSizeInOverride = overrides?.adultSizeIn ?: adultSizeInOverride,
            baseBioloadScoreOverride = overrides?.baseBioloadScore ?: baseBioloadScoreOverride,
            tempMinFOverride = overrides?.tempMinF ?: tempMinFOverride,
            tempMaxFOverride = overrides?.tempMaxF ?: tempMaxFOverride,
            phMin = overrides?.phMin ?: phMin,
            phMax = overrides?.phMax ?: phMax,
            ghMin = overrides?.ghMin ?: ghMin,
            ghMax = overrides?.ghMax ?: ghMax,
            khMin = overrides?.khMin ?: khMin,
            khMax = overrides?.khMax ?: khMax,
            tdsMin = overrides?.tdsMin ?: tdsMin,
            tdsMax = overrides?.tdsMax ?: tdsMax,
            maxNitratePpm = overrides?.maxNitratePpm ?: maxNitratePpm,
            hobbyNote = variant.notes?.takeIf { it.isNotBlank() } ?: hobbyNote
        )
    }

    companion object {
        private const val CM_PER_INCH = 2.54

        fun celsiusToFahrenheitRounded(tempC: Double): Double {
            return (((tempC * 9.0 / 5.0) + 32.0) * 10.0).roundToInt() / 10.0
        }
    }
}
