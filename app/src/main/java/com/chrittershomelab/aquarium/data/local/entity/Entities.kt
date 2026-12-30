package com.chrittershomelab.aquarium.data.local.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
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
import com.chrittershomelab.aquarium.reminders.ReminderScheduleCalculator
import java.util.UUID

@Entity(tableName = "tanks")
data class TankEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val lengthIn: Double,
    val widthIn: Double,
    val heightIn: Double,
    val gallons: Double,
    val hasCo2: Boolean,
    val waterType: WaterType,
    val notes: String = "",
    val sizePreset: String? = null,
    val isWalstadMethod: Boolean = false,
    val photoFileName: String? = null,
    val photoPanX: Float = 0f,
    val photoPanY: Float = 0f,
    val photoZoom: Float = 1f,
    val photoRotationDeg: Float = 0f,
    val photoUpdatedAt: Long = 0L,
    val lightHoursPerDay: Float = 8f,
    val isPlanted: Boolean = false,
    val isPublicShowcase: Boolean = false,
    val tankStage: TankStage = TankStage.ESTABLISHED,
    val cyclingStartedAt: Long? = null
)

@Entity(
    tableName = "tank_filtrations",
    foreignKeys = [
        ForeignKey(
            entity = TankEntity::class,
            parentColumns = ["id"],
            childColumns = ["tankId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["tankId"])]
)
data class TankFiltrationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val tankId: Long,
    val filterType: FilterType,
    val mediaRating: FilterMediaRating = FilterMediaRating.STANDARD,
    val label: String = "",
    val enabled: Boolean = true,
    val catalogId: String? = null,
    val loadedGph: Double? = null,
    val emptyGph: Double? = null,
    val maxGal: Double? = null,
    val bioScore: Double? = null,
    val mediaBaskets: Int = 1,
    val wattage: Double? = null,
    val hasMechanical: Boolean = true,
    val hasBiological: Boolean = true,
    val hasChemical: Boolean = false,
    val externalWaterVolumeGal: Double = 0.0
)

@Entity(
    tableName = "species",
    indices = [
        Index(value = ["commonName", "scientificName"], unique = true),
        Index(value = ["scientificName"]),
        Index(value = ["category"])
    ]
)
data class SpeciesEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val commonName: String,
    val scientificName: String,
    val category: SpeciesCategory,
    val adultSizeIn: Double,
    val baseBioloadScore: Double,
    val filtrationOffsetScore: Double,
    val growthRate: GrowthRate,
    val cachedImageUri: String? = null,
    val photoSource: String? = null,
    val photoVerified: Boolean = false,
    // Optional water chemistry ranges (shared across fish, invertebrates, and plants)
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
    val maxNitratePpm: Double? = null,
    // Optional plant care & nutrient makeup fields
    val lightDemand: LightDemand? = null,
    val co2Required: Co2Requirement? = null,
    val feedingType: PlantFeedingType? = null,
    val no3Demand: DemandLevel? = null,
    val po4Demand: DemandLevel? = null,
    val kDemand: DemandLevel? = null,
    val feDemand: DemandLevel? = null,
    val traceDemand: DemandLevel? = null,
    val targetNo3Min: Double? = null,
    val targetNo3Max: Double? = null,
    val targetPo4Min: Double? = null,
    val targetPo4Max: Double? = null,
    val targetKMin: Double? = null,
    val targetKMax: Double? = null,
    val isFloater: Boolean = false,
    val isEpiphyte: Boolean = false
)

@Entity(
    tableName = "tank_stock",
    foreignKeys = [
        ForeignKey(
            entity = TankEntity::class,
            parentColumns = ["id"],
            childColumns = ["tankId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = SpeciesEntity::class,
            parentColumns = ["id"],
            childColumns = ["speciesId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["tankId"]),
        Index(value = ["speciesId"]),
        Index(value = ["tankId", "speciesId", "sizeStage"], unique = true)
    ]
)
data class TankStockEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val tankId: Long,
    val speciesId: Long,
    val quantity: Int,
    val sizeStage: SizeStage = SizeStage.ADULT
)

@Entity(
    tableName = "water_logs",
    foreignKeys = [
        ForeignKey(
            entity = TankEntity::class,
            parentColumns = ["id"],
            childColumns = ["tankId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["tankId"]),
        Index(value = ["timestampMillis"]),
        Index(value = ["syncId"], unique = true)
    ]
)
data class WaterLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val tankId: Long,
    val timestampMillis: Long,
    val ph: Double,
    val tempF: Double,
    val ammoniaPpm: Double,
    val nitritePpm: Double,
    val nitratePpm: Double,
    val notes: String = "",
    val ghDgh: Double? = null,
    val khDkh: Double? = null,
    val tdsPpm: Double? = null,
    val phosphatePpm: Double? = null,
    val updatedAtMillis: Long? = null,
    val syncId: String = UUID.randomUUID().toString()
)

@Entity(
    tableName = "water_changes",
    foreignKeys = [
        ForeignKey(
            entity = TankEntity::class,
            parentColumns = ["id"],
            childColumns = ["tankId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["tankId"]),
        Index(value = ["timestamp"]),
        Index(value = ["syncId"], unique = true)
    ]
)
data class WaterChangeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val syncId: String = UUID.randomUUID().toString(),
    val tankId: Long,
    val timestamp: Long,
    val percentChanged: Int,
    val gallonsChanged: Double,
    val additives: String = "",
    val notes: String = "",
    val reminderId: Long? = null
)

@Entity(
    tableName = "maintenance_reminders",
    foreignKeys = [
        ForeignKey(
            entity = TankEntity::class,
            parentColumns = ["id"],
            childColumns = ["tankId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["tankId"]),
        Index(value = ["nextDueMillis"])
    ]
)
data class MaintenanceReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val tankId: Long,
    val title: String,
    val type: ReminderType,
    val intervalDays: Int,
    val nextDueMillis: Long,
    val enabled: Boolean = true,
    val reminderHour: Int = ReminderScheduleCalculator.DEFAULT_REMINDER_HOUR,
    val reminderMinute: Int = ReminderScheduleCalculator.DEFAULT_REMINDER_MINUTE,
    val waterChangeMinPercent: Int? = null,
    val waterChangeMaxPercent: Int? = null,
    val adjustForNitrates: Boolean = false,
    val calendarEventId: Long? = null,
    val startDateMillis: Long? = null,
    val updatedAtMillis: Long = 0L,
    val isRepeating: Boolean = true,
    val repeatInterval: Int = 1,
    val repeatUnit: String = ReminderScheduleCalculator.REPEAT_UNIT_DAYS,
    val repeatDayOfWeek: Int? = null
)

@Entity(
    tableName = "maintenance_logs",
    foreignKeys = [
        ForeignKey(
            entity = MaintenanceReminderEntity::class,
            parentColumns = ["id"],
            childColumns = ["reminderId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = TankEntity::class,
            parentColumns = ["id"],
            childColumns = ["tankId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["reminderId"]),
        Index(value = ["tankId"]),
        Index(value = ["completedAtMillis"])
    ]
)
data class MaintenanceLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val reminderId: Long?,
    val tankId: Long,
    val title: String,
    val type: ReminderType,
    val completedAtMillis: Long,
    val notes: String = ""
)

data class TankStockWithSpecies(
    @Embedded val stock: TankStockEntity,
    @Relation(
        parentColumn = "speciesId",
        entityColumn = "id"
    )
    val species: SpeciesEntity
)

@Entity(
    tableName = "species_care_cache",
    indices = [
        Index(value = ["scientificName"])
    ]
)
data class SpeciesCareCacheEntity(
    @PrimaryKey val slug: String,
    val scientificName: String,
    val commonNames: String = "",
    val rawJson: String,
    val sourceUrl: String,
    val maxLengthCm: Double? = null,
    val tempMinC: Double? = null,
    val tempMaxC: Double? = null,
    val phMin: Double? = null,
    val phMax: Double? = null,
    val diet: String? = null,
    val breedingSummary: String? = null,
    val tankGallons: String? = null,
    val groupOf: Int? = null,
    val iucnStatus: String? = null,
    val lede: String? = null,
    val fetchedAtMillis: Long
)

@Entity(
    tableName = "sync_tombstones",
    indices = [
        Index(value = ["type"]),
        Index(value = ["updatedAt"])
    ]
)
data class SyncTombstoneEntity(
    @PrimaryKey val id: String,
    val type: String,
    val tankId: String,
    val syncId: String? = null,
    val deleted: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)
