package com.chrittershomelab.aquarium.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class HobbyVariantParameterOverrides(
    val adultSizeIn: Double? = null,
    val maxLengthCm: Double? = null,
    val baseBioloadScore: Double? = null,
    val tempMinF: Double? = null,
    val tempMaxF: Double? = null,
    val phMin: Double? = null,
    val phMax: Double? = null,
    val ghMin: Double? = null,
    val ghMax: Double? = null,
    val khMin: Double? = null,
    val khMax: Double? = null,
    val tdsMin: Double? = null,
    val tdsMax: Double? = null,
    val maxNitratePpm: Double? = null
)

@Serializable
data class HobbyVariant(
    val id: String,
    val parentSlug: String,
    val parentScientificName: String,
    val displayName: String,
    val variantType: String = "regional_morph",
    val tradeCode: String? = null,
    val searchAliases: List<String> = emptyList(),
    val notes: String? = null,
    val parameterOverrides: HobbyVariantParameterOverrides? = null,
    val photoQuery: String? = null
) {
    val normalizedTradeCode: String?
        get() = tradeCode?.trim()?.takeIf { it.isNotEmpty() }

    val normalizedPhotoQuery: String?
        get() = photoQuery?.trim()?.takeIf { it.isNotEmpty() }

    /**
     * Stable photo cache key distinct from the parent species' [parentScientificName],
     * e.g. "osteogaster_aenea_cw010" or "osteogaster_aenea_albino_bronze_cory".
     */
    val photoCacheKey: String
        get() {
            val baseSlug = slugifyKeyPart(parentScientificName.ifBlank { parentSlug })
            val variantSuffix = normalizedTradeCode?.let(::slugifyKeyPart)
                ?.takeIf { it.isNotEmpty() }
                ?: slugifyKeyPart(displayName.ifBlank { id })
            return when {
                baseSlug.isEmpty() -> variantSuffix.ifEmpty { slugifyKeyPart(id) }
                variantSuffix.isEmpty() -> baseSlug
                else -> "${baseSlug}_${variantSuffix}"
            }
        }

    companion object {
        private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")

        fun slugifyKeyPart(raw: String): String =
            raw.trim()
                .lowercase()
                .replace(NON_ALNUM_REGEX, "_")
                .trim('_')
    }
}
