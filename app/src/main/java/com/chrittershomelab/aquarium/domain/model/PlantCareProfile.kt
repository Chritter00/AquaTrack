package com.chrittershomelab.aquarium.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class MacroDemandProfile(
    val no3: DemandLevel? = null,
    val po4: DemandLevel? = null,
    val k: DemandLevel? = null
)

@Serializable
data class MicroDemandProfile(
    val fe: DemandLevel? = null,
    val trace: DemandLevel? = null
)

@Serializable
data class PlantCareProfile(
    val commonName: String = "",
    val scientificName: String,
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
    val lightDemand: LightDemand? = null,
    val co2Required: Co2Requirement? = null,
    val feedingType: PlantFeedingType? = null,
    val macroDemand: MacroDemandProfile? = null,
    val microDemand: MicroDemandProfile? = null,
    val targetNo3Min: Double? = null,
    val targetNo3Max: Double? = null,
    val targetPo4Min: Double? = null,
    val targetPo4Max: Double? = null,
    val targetPotassiumMin: Double? = null,
    val targetPotassiumMax: Double? = null,
    val isFloater: Boolean = false,
    val isEpiphyte: Boolean = false
)

/**
 * Water chemistry range profile used to seed or backfill fish and invertebrate species.
 */
data class AnimalWaterProfile(
    val tempMinF: Double,
    val tempMaxF: Double,
    val phMin: Double,
    val phMax: Double,
    val ghMin: Double,
    val ghMax: Double,
    val khMin: Double,
    val khMax: Double,
    val tdsMin: Double? = null,
    val tdsMax: Double? = null,
    val maxNitratePpm: Double = 40.0
)
