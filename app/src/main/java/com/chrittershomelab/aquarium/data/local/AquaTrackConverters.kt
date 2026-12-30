package com.chrittershomelab.aquarium.data.local

import androidx.room.TypeConverter
import com.chrittershomelab.aquarium.domain.model.Co2Requirement
import com.chrittershomelab.aquarium.domain.model.DemandLevel
import com.chrittershomelab.aquarium.domain.model.FilterMediaRating
import com.chrittershomelab.aquarium.domain.model.FilterType
import com.chrittershomelab.aquarium.domain.model.GrowthRate
import com.chrittershomelab.aquarium.domain.model.LightDemand
import com.chrittershomelab.aquarium.domain.model.PlantFeedingType
import com.chrittershomelab.aquarium.domain.model.ReminderType
import com.chrittershomelab.aquarium.domain.model.SizeStage
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.domain.model.TankStage
import com.chrittershomelab.aquarium.domain.model.WaterType

class AquaTrackConverters {
    @TypeConverter
    fun fromWaterType(value: WaterType): String = value.name

    @TypeConverter
    fun toWaterType(value: String): WaterType =
        WaterType.parseWithLegacyPlantedFlag(value).first

    @TypeConverter
    fun fromTankStage(value: TankStage): String = value.name

    @TypeConverter
    fun toTankStage(value: String?): TankStage =
        value?.let { runCatching { TankStage.valueOf(it) }.getOrNull() } ?: TankStage.ESTABLISHED

    @TypeConverter
    fun fromSpeciesCategory(value: SpeciesCategory): String = value.name

    @TypeConverter
    fun toSpeciesCategory(value: String): SpeciesCategory =
        runCatching { SpeciesCategory.valueOf(value) }.getOrDefault(SpeciesCategory.FISH)

    @TypeConverter
    fun fromGrowthRate(value: GrowthRate): String = value.name

    @TypeConverter
    fun toGrowthRate(value: String): GrowthRate =
        runCatching { GrowthRate.valueOf(value) }.getOrDefault(GrowthRate.MEDIUM)

    @TypeConverter
    fun fromSizeStage(value: SizeStage): String = value.name

    @TypeConverter
    fun toSizeStage(value: String): SizeStage =
        runCatching { SizeStage.valueOf(value) }.getOrDefault(SizeStage.ADULT)

    @TypeConverter
    fun fromReminderType(value: ReminderType): String = value.name

    @TypeConverter
    fun toReminderType(value: String): ReminderType =
        runCatching { ReminderType.valueOf(value) }.getOrDefault(ReminderType.CUSTOM)

    @TypeConverter
    fun fromFilterType(value: FilterType): String = value.name

    @TypeConverter
    fun toFilterType(value: String): FilterType =
        runCatching { FilterType.valueOf(value) }.getOrDefault(FilterType.HOB)

    @TypeConverter
    fun fromFilterMediaRating(value: FilterMediaRating): String = value.name

    @TypeConverter
    fun toFilterMediaRating(value: String): FilterMediaRating =
        runCatching { FilterMediaRating.valueOf(value) }.getOrDefault(FilterMediaRating.STANDARD)

    @TypeConverter
    fun fromDemandLevel(value: DemandLevel?): String? = value?.name

    @TypeConverter
    fun toDemandLevel(value: String?): DemandLevel? =
        value?.let { runCatching { DemandLevel.valueOf(it) }.getOrNull() }

    @TypeConverter
    fun fromLightDemand(value: LightDemand?): String? = value?.name

    @TypeConverter
    fun toLightDemand(value: String?): LightDemand? =
        value?.let { runCatching { LightDemand.valueOf(it) }.getOrNull() }

    @TypeConverter
    fun fromCo2Requirement(value: Co2Requirement?): String? = value?.name

    @TypeConverter
    fun toCo2Requirement(value: String?): Co2Requirement? =
        value?.let { runCatching { Co2Requirement.valueOf(it) }.getOrNull() }

    @TypeConverter
    fun fromPlantFeedingType(value: PlantFeedingType?): String? = value?.name

    @TypeConverter
    fun toPlantFeedingType(value: String?): PlantFeedingType? =
        value?.let { runCatching { PlantFeedingType.valueOf(it) }.getOrNull() }
}
