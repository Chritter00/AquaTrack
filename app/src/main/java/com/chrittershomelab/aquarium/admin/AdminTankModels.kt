package com.chrittershomelab.aquarium.admin

import kotlinx.serialization.Serializable

/**
 * Strictly read-only DTOs for the Admin Tank Explorer endpoints.
 */
@Serializable
data class AdminTankListResponse(
    val tanks: List<AdminTankSummary> = emptyList(),
    val count: Int = 0
)

@Serializable
data class AdminTankSummary(
    val compositeId: String = "",
    val id: String = "",
    val ownerId: Int = 0,
    val ownerName: String = "",
    val name: String = "Aquarium",
    val gallons: Double? = null,
    val size: String = "",
    val waterType: String = "Freshwater",
    val isPublicShowcase: Boolean = false,
    val speciesCount: Int = 0,
    val waterLogCount: Int = 0,
    val speciesNames: List<String> = emptyList(),
    val updatedAt: Long = 0L
)

@Serializable
data class AdminTankDetailResponse(
    val tank: AdminTankDetail
)

@Serializable
data class AdminTankDetail(
    val compositeId: String = "",
    val id: String = "",
    val ownerId: Int = 0,
    val ownerName: String = "",
    val name: String = "Aquarium",
    val gallons: Double? = null,
    val size: String = "",
    val waterType: String = "Freshwater",
    val isPublicShowcase: Boolean = false,
    val speciesCount: Int = 0,
    val waterLogCount: Int = 0,
    val species: List<AdminSpeciesItem> = emptyList(),
    val waterLogs: List<AdminWaterLogEntry> = emptyList(),
    val updatedAt: Long = 0L
)

@Serializable
data class AdminSpeciesItem(
    val id: String = "",
    val name: String = "",
    val scientificName: String? = null,
    val type: String = "Species",
    val category: String = "fauna",
    val count: Int = 1
)

@Serializable
data class AdminWaterLogEntry(
    val id: String = "",
    val timestampMillis: Long = 0L,
    val ph: Double? = null,
    val tempF: Double? = null,
    val ammoniaPpm: Double? = null,
    val nitritePpm: Double? = null,
    val nitratePpm: Double? = null,
    val ghDgh: Double? = null,
    val khDkh: Double? = null,
    val tdsPpm: Double? = null,
    val phosphatePpm: Double? = null,
    val notes: String = ""
)

enum class AdminVisibilityFilter {
    ALL,
    PUBLIC,
    PRIVATE
}
