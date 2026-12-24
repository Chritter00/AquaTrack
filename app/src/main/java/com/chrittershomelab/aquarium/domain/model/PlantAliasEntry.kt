package com.chrittershomelab.aquarium.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class PlantCareOverrides(
    val placement: String? = null,
    val lightDemand: String? = null,
    val co2Demand: String? = null,
    val growthRate: String? = null,
    val isFloater: Boolean? = null,
    val isEpiphyte: Boolean? = null,
    val tempRangeF: String? = null,
    val phRange: String? = null
)

@Serializable
data class PlantAliasEntry(
    val id: String,
    val commonName: String,
    val scientificName: String,
    val aliases: List<String> = emptyList(),
    val isStandalone: Boolean = false,
    val careOverrides: PlantCareOverrides? = null
)
