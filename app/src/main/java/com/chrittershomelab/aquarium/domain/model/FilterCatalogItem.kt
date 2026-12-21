package com.chrittershomelab.aquarium.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class FilterCatalogItem(
    val id: String,
    val brand: String,
    val model: String,
    val type: String,
    val minGal: Double,
    val maxGal: Double,
    val emptyGph: Double,
    val loadedGph: Double,
    val bioScore: Double,
    val mediaBaskets: Int = 1,
    val supportsMechanical: Boolean = true,
    val supportsBiological: Boolean = true,
    val supportsChemical: Boolean = false,
    val wattage: Double = 0.0,
    val externalWaterVolumeGal: Double = 0.0
) {
    val filterType: FilterType
        get() = runCatching { FilterType.valueOf(type.trim().uppercase()) }
            .getOrDefault(FilterType.HOB)

    val displayName: String
        get() = if (brand.equals("Generic", ignoreCase = true) || brand.isBlank()) {
            model
        } else {
            "$brand $model"
        }

    val isCustom: Boolean
        get() = id == CUSTOM_ID

    companion object {
        const val CUSTOM_ID = "custom"
    }
}
