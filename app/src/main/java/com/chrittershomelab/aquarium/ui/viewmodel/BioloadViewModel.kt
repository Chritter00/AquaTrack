package com.chrittershomelab.aquarium.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import com.chrittershomelab.aquarium.data.repository.AquaTrackRepository
import com.chrittershomelab.aquarium.data.repository.FilterCatalogRepository
import com.chrittershomelab.aquarium.domain.BioloadCalculator
import com.chrittershomelab.aquarium.domain.OverstockingCoverageEvaluator
import com.chrittershomelab.aquarium.domain.OverstockingCoverageResult
import com.chrittershomelab.aquarium.domain.TankParameterCalculator
import com.chrittershomelab.aquarium.domain.TankSummaryFormatter
import com.chrittershomelab.aquarium.domain.model.BioloadBreakdown
import com.chrittershomelab.aquarium.domain.model.FilterCatalogItem
import com.chrittershomelab.aquarium.domain.model.SizeStage
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.domain.model.TankSizePreset
import com.chrittershomelab.aquarium.domain.model.WaterType
import com.chrittershomelab.aquarium.domain.model.normalizeTankPlantFlags
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.abs

data class FilterSnapshotKey(
    val catalogId: String?,
    val filterType: String,
    val label: String,
    val enabled: Boolean,
    val loadedGph: Double?,
    val emptyGph: Double?,
    val maxGal: Double?,
    val bioScore: Double?,
    val mediaBaskets: Int,
    val wattage: Double?,
    val hasMechanical: Boolean,
    val hasBiological: Boolean,
    val hasChemical: Boolean,
    val externalWaterVolumeGal: Double
)

data class StockSnapshotKey(
    val speciesId: Long,
    val sizeStage: SizeStage
)

data class TankLiveSnapshot(
    val tankId: Long,
    val lengthIn: Double,
    val widthIn: Double,
    val heightIn: Double,
    val gallons: Double,
    val hasCo2: Boolean,
    val isWalstadMethod: Boolean,
    val waterType: WaterType,
    val sizePreset: String?,
    val filters: List<FilterSnapshotKey>,
    val stockCounts: Map<StockSnapshotKey, Int>
) {
    companion object {
        fun from(
            tank: TankEntity,
            filtrations: List<TankFiltrationEntity>,
            stock: List<TankStockWithSpecies>
        ): TankLiveSnapshot {
            return TankLiveSnapshot(
                tankId = tank.id,
                lengthIn = tank.lengthIn,
                widthIn = tank.widthIn,
                heightIn = tank.heightIn,
                gallons = tank.gallons,
                hasCo2 = tank.hasCo2,
                isWalstadMethod = tank.isWalstadMethod,
                waterType = tank.waterType,
                sizePreset = tank.sizePreset,
                filters = normalizeFilters(filtrations),
                stockCounts = normalizeStock(stock)
            )
        }

        fun normalizeFilters(filtrations: List<TankFiltrationEntity>): List<FilterSnapshotKey> =
            filtrations.map {
                FilterSnapshotKey(
                    catalogId = it.catalogId,
                    filterType = it.filterType.name,
                    label = it.label.trim(),
                    enabled = it.enabled,
                    loadedGph = it.loadedGph,
                    emptyGph = it.emptyGph,
                    maxGal = it.maxGal,
                    bioScore = it.bioScore,
                    mediaBaskets = it.mediaBaskets,
                    wattage = it.wattage,
                    hasMechanical = it.hasMechanical,
                    hasBiological = it.hasBiological,
                    hasChemical = it.hasChemical,
                    externalWaterVolumeGal = it.externalWaterVolumeGal
                )
            }

        fun normalizeStock(stock: List<TankStockWithSpecies>): Map<StockSnapshotKey, Int> {
            val map = mutableMapOf<StockSnapshotKey, Int>()
            for (item in stock) {
                val qty = item.stock.quantity.coerceAtLeast(0)
                if (qty > 0) {
                    val key = StockSnapshotKey(item.species.id, item.stock.sizeStage)
                    map[key] = (map[key] ?: 0) + qty
                }
            }
            return map
        }
    }

    fun differsFrom(
        workingTank: TankEntity,
        workingFiltrations: List<TankFiltrationEntity>,
        workingStock: List<TankStockWithSpecies>
    ): Boolean {
        val geometryDiff =
            abs(lengthIn - workingTank.lengthIn) > 0.001 ||
                abs(widthIn - workingTank.widthIn) > 0.001 ||
                abs(heightIn - workingTank.heightIn) > 0.001 ||
                abs(gallons - workingTank.gallons) > 0.001 ||
                hasCo2 != workingTank.hasCo2 ||
                isWalstadMethod != workingTank.isWalstadMethod ||
                waterType != workingTank.waterType
        if (geometryDiff) return true
        if (filters != normalizeFilters(workingFiltrations)) return true
        if (stockCounts != normalizeStock(workingStock)) return true
        return false
    }
}

data class BioloadUiState(
    val savedTank: TankEntity? = null,
    val workingTank: TankEntity? = null,
    val workingFiltrations: List<TankFiltrationEntity> = emptyList(),
    val workingStock: List<TankStockWithSpecies> = emptyList(),
    val breakdown: BioloadBreakdown? = null,
    val overstockingCoverage: OverstockingCoverageResult? = null,
    val isExperiencedKeeper: Boolean = false,
    val waterChangeBannerDismissedForTier: String? = null,
    val isStockModified: Boolean = false,
    val allSpecies: List<SpeciesEntity> = emptyList(),
    val filterCatalog: List<FilterCatalogItem> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class BioloadViewModel(
    private val repository: AquaTrackRepository,
    private val filterCatalogRepository: FilterCatalogRepository,
    selectedTankIdFlow: StateFlow<Long?>,
    isExperiencedKeeperFlow: StateFlow<Boolean>,
    tankBannerStatesFlow: StateFlow<Map<Long, com.chrittershomelab.aquarium.domain.TankBioloadBannerState>>
) : ViewModel() {

    private val filterCatalogFlow = MutableStateFlow<List<FilterCatalogItem>>(emptyList())

    // Tracks the pre-stepper stocking snapshot (stockId -> original quantity) while user previews changes.
    private val stockBaselineFlow = MutableStateFlow<Pair<Long, Map<Long, com.chrittershomelab.aquarium.data.local.entity.TankStockEntity>>?>(null)

    private data class SavedTankBundle(
        val tank: TankEntity?,
        val stock: List<TankStockWithSpecies>,
        val filtrations: List<TankFiltrationEntity>,
        val reminders: List<MaintenanceReminderEntity>,
        val latestWaterLog: WaterLogEntity?
    )

    private val activeTankAndStockFlow = selectedTankIdFlow.flatMapLatest { tankId ->
        if (tankId == null) {
            flowOf(SavedTankBundle(null, emptyList(), emptyList(), emptyList(), null))
        } else {
            combine(
                repository.observeTank(tankId),
                repository.observeStockForTank(tankId),
                repository.observeFiltrationsForTank(tankId),
                repository.observeRemindersForTank(tankId),
                repository.observeLatestWaterLog(tankId)
            ) { tank, stock, filtrations, reminders, latestWaterLog ->
                SavedTankBundle(tank, stock, filtrations, reminders, latestWaterLog)
            }
        }
    }

    init {
        viewModelScope.launch {
            filterCatalogFlow.value = runCatching { filterCatalogRepository.getAll() }
                .getOrDefault(emptyList())
        }
    }

    private val computedStateFlow = combine(
        activeTankAndStockFlow,
        repository.observeAllSpecies(),
        filterCatalogFlow
    ) { bundle, allSpecies, catalog ->
        val tank = bundle.tank
        if (tank == null) {
            BioloadUiState(allSpecies = allSpecies, filterCatalog = catalog)
        } else {
            val workingStock = bundle.stock.filter { it.stock.quantity > 0 }
            val breakdown = BioloadCalculator.calculate(tank, workingStock, bundle.filtrations)
            val recommendations = TankParameterCalculator.calculate(workingStock)
            val coverage = OverstockingCoverageEvaluator.evaluate(
                bioloadPercent = breakdown.fishLoadPercent,
                reminders = bundle.reminders,
                latestNitratePpm = bundle.latestWaterLog?.nitratePpm,
                maxNitrateTargetPpm = recommendations.maxNitratePpm,
                maxNitrateDriverName = recommendations.maxNitrateDriverName
            )

            BioloadUiState(
                savedTank = tank,
                workingTank = tank,
                workingFiltrations = bundle.filtrations,
                workingStock = workingStock,
                breakdown = breakdown,
                overstockingCoverage = coverage,
                allSpecies = allSpecies,
                filterCatalog = catalog
            )
        }
    }

    val uiState: StateFlow<BioloadUiState> = combine(
        computedStateFlow,
        isExperiencedKeeperFlow,
        tankBannerStatesFlow,
        stockBaselineFlow
    ) { state, isExperiencedKeeper, bannerStates, baselinePair ->
        val tankId = state.workingTank?.id ?: state.savedTank?.id
        val tankBanner = tankId?.let { bannerStates[it] }
            ?: com.chrittershomelab.aquarium.domain.TankBioloadBannerState()
        val isModified = if (tankId != null && baselinePair != null && baselinePair.first == tankId) {
            val currentById = state.workingStock.associate { it.stock.id to it.stock.quantity }
            val baselineById = baselinePair.second.mapValues { it.value.quantity }
            currentById != baselineById
        } else {
            false
        }
        state.copy(
            isExperiencedKeeper = isExperiencedKeeper,
            waterChangeBannerDismissedForTier = tankBanner.waterChangeBannerDismissedForTier,
            isStockModified = isModified
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BioloadUiState())

    fun selectSizePreset(preset: TankSizePreset) {
        val tank = uiState.value.savedTank ?: return
        val updated = if (!preset.isCustom && preset.lengthIn != null && preset.widthIn != null && preset.heightIn != null && preset.gallons != null) {
            tank.copy(
                lengthIn = preset.lengthIn,
                widthIn = preset.widthIn,
                heightIn = preset.heightIn,
                gallons = preset.gallons,
                sizePreset = preset.name
            )
        } else {
            val nextGallons = if (!preset.isVolumeOverride) {
                TankSizePreset.calculateGallons(tank.lengthIn, tank.widthIn, tank.heightIn)
                    .takeIf { it > 0.0 } ?: tank.gallons
            } else {
                tank.gallons
            }
            tank.copy(
                gallons = nextGallons,
                sizePreset = preset.name
            )
        }
        viewModelScope.launch {
            repository.saveTank(updated)
        }
    }

    fun updateTankParameters(
        lengthIn: Double,
        widthIn: Double,
        heightIn: Double,
        gallons: Double,
        hasCo2: Boolean,
        waterType: WaterType,
        sizePreset: String? = null
    ) {
        val tank = uiState.value.savedTank ?: return
        val normalized = normalizeTankPlantFlags(
            waterType = waterType,
            isPlanted = tank.isPlanted,
            hasCo2 = hasCo2,
            isWalstadMethod = tank.isWalstadMethod,
            lightHoursPerDay = tank.lightHoursPerDay
        )
        val updated = tank.copy(
            lengthIn = lengthIn.coerceAtLeast(1.0),
            widthIn = widthIn.coerceAtLeast(1.0),
            heightIn = heightIn.coerceAtLeast(1.0),
            gallons = gallons.coerceAtLeast(0.5),
            hasCo2 = normalized.hasCo2,
            waterType = normalized.waterType,
            isPlanted = normalized.isPlanted,
            isWalstadMethod = normalized.isWalstadMethod,
            lightHoursPerDay = normalized.lightHoursPerDay,
            sizePreset = sizePreset ?: tank.sizePreset
        )
        viewModelScope.launch {
            repository.saveTank(updated)
        }
    }

    fun togglePlanted(isPlanted: Boolean) {
        val tank = uiState.value.savedTank ?: return
        val normalized = normalizeTankPlantFlags(
            waterType = tank.waterType,
            isPlanted = isPlanted,
            hasCo2 = tank.hasCo2,
            isWalstadMethod = tank.isWalstadMethod,
            lightHoursPerDay = if (isPlanted && tank.lightHoursPerDay <= 0f) 8f else tank.lightHoursPerDay
        )
        viewModelScope.launch {
            repository.saveTank(
                tank.copy(
                    isPlanted = normalized.isPlanted,
                    hasCo2 = normalized.hasCo2,
                    isWalstadMethod = normalized.isWalstadMethod,
                    lightHoursPerDay = normalized.lightHoursPerDay
                )
            )
        }
    }

    fun toggleCo2(hasCo2: Boolean) {
        val tank = uiState.value.savedTank ?: return
        val normalized = normalizeTankPlantFlags(
            waterType = tank.waterType,
            isPlanted = tank.isPlanted,
            hasCo2 = hasCo2,
            isWalstadMethod = tank.isWalstadMethod,
            lightHoursPerDay = tank.lightHoursPerDay
        )
        viewModelScope.launch {
            repository.saveTank(tank.copy(hasCo2 = normalized.hasCo2))
        }
    }

    fun toggleWalstadMethod(isWalstadMethod: Boolean) {
        val tank = uiState.value.savedTank ?: return
        val currentFiltrations = uiState.value.workingFiltrations
        val normalized = normalizeTankPlantFlags(
            waterType = tank.waterType,
            isPlanted = tank.isPlanted,
            hasCo2 = tank.hasCo2,
            isWalstadMethod = isWalstadMethod,
            lightHoursPerDay = tank.lightHoursPerDay
        )
        viewModelScope.launch {
            repository.saveTank(tank.copy(isWalstadMethod = normalized.isWalstadMethod))
            if (normalized.isWalstadMethod) {
                val filtered = BioloadCalculator.stripLegacyPlaceholderFiltersForWalstad(
                    isWalstadMethod = true,
                    filtrations = currentFiltrations
                )
                if (filtered.size != currentFiltrations.size) {
                    repository.replaceFiltrationsForTank(tank.id, filtered)
                }
            }
        }
    }

    fun addSandboxFilter(filter: TankFiltrationEntity) {
        val tank = uiState.value.savedTank ?: return
        viewModelScope.launch {
            repository.addFiltration(
                tankId = tank.id,
                filterType = filter.filterType,
                label = filter.label,
                enabled = true,
                catalogId = filter.catalogId,
                loadedGph = filter.loadedGph,
                emptyGph = filter.emptyGph,
                maxGal = filter.maxGal,
                bioScore = filter.bioScore,
                mediaBaskets = filter.mediaBaskets,
                wattage = filter.wattage,
                hasMechanical = filter.hasMechanical,
                hasBiological = filter.hasBiological,
                hasChemical = filter.hasChemical,
                externalWaterVolumeGal = filter.externalWaterVolumeGal
            )
        }
    }

    fun replaceSandboxFilter(filterId: Long, updated: TankFiltrationEntity) {
        val existing = uiState.value.workingFiltrations.firstOrNull { it.id == filterId } ?: return
        viewModelScope.launch {
            repository.updateFiltration(
                updated.copy(
                    id = existing.id,
                    tankId = existing.tankId,
                    enabled = existing.enabled
                )
            )
        }
    }

    fun toggleSandboxFilter(filterId: Long, enabled: Boolean) {
        val existing = uiState.value.workingFiltrations.firstOrNull { it.id == filterId } ?: return
        viewModelScope.launch {
            repository.updateFiltration(existing.copy(enabled = enabled))
        }
    }

    fun updateSandboxFilterStages(
        filterId: Long,
        hasMechanical: Boolean? = null,
        hasBiological: Boolean? = null,
        hasChemical: Boolean? = null
    ) {
        val existing = uiState.value.workingFiltrations.firstOrNull { it.id == filterId } ?: return
        viewModelScope.launch {
            repository.updateFiltration(
                existing.copy(
                    hasMechanical = hasMechanical ?: existing.hasMechanical,
                    hasBiological = hasBiological ?: existing.hasBiological,
                    hasChemical = hasChemical ?: existing.hasChemical
                )
            )
        }
    }

    fun removeSandboxFilter(filterId: Long) {
        viewModelScope.launch {
            repository.deleteFiltration(filterId)
        }
    }

    fun adjustStockQuantity(item: TankStockWithSpecies, delta: Int) {
        val tankId = uiState.value.savedTank?.id ?: return
        val currentBaseline = stockBaselineFlow.value
        if (currentBaseline == null || currentBaseline.first != tankId) {
            stockBaselineFlow.value = tankId to uiState.value.workingStock.associate {
                it.stock.id to it.stock
            }
        }
        val nextQty = (item.stock.quantity + delta).coerceAtLeast(0)
        viewModelScope.launch {
            repository.updateStockQuantity(item.stock, nextQty)
        }
    }

    fun resetSimulatedStock() {
        val tankId = uiState.value.savedTank?.id ?: return
        val baselinePair = stockBaselineFlow.value ?: return
        if (baselinePair.first != tankId) {
            stockBaselineFlow.value = null
            return
        }
        val baselineMap = baselinePair.second
        stockBaselineFlow.value = null
        viewModelScope.launch {
            baselineMap.values.forEach { savedStock ->
                repository.updateStockQuantity(savedStock, savedStock.quantity)
            }
        }
    }

    fun addSandboxSpecies(species: SpeciesEntity, quantity: Int, sizeStage: SizeStage) {
        if (quantity <= 0) return
        val tank = uiState.value.savedTank ?: return
        viewModelScope.launch {
            repository.addSpeciesToTank(
                tankId = tank.id,
                speciesId = species.id,
                quantity = quantity,
                sizeStage = sizeStage
            )
        }
    }

    fun computeItemImpactLabel(tank: TankEntity, item: TankStockWithSpecies): String {
        val qty = item.stock.quantity
        if (qty <= 0) return "0.0 pts"
        return when (item.species.category) {
            SpeciesCategory.PLANT -> {
                val offset = BioloadCalculator.plantOffsetPoints(
                    species = item.species,
                    quantity = qty,
                    hasCo2 = tank.hasCo2
                )
                "-%.1f plant offset".format(offset)
            }

            SpeciesCategory.FISH,
            SpeciesCategory.INVERTEBRATE -> {
                val load = BioloadCalculator.animalBioloadPoints(
                    species = item.species,
                    quantity = qty,
                    sizeStage = item.stock.sizeStage
                )
                "+%.1f load pts".format(load)
            }
        }
    }

    fun formatWorkingTankSummary(): String? {
        val state = uiState.value
        val workingTank = state.workingTank ?: return null
        val breakdown = state.breakdown ?: return null
        return TankSummaryFormatter.formatTankSummary(
            tank = workingTank,
            breakdown = breakdown,
            filtrations = state.workingFiltrations,
            stockItems = state.workingStock,
            latestWaterLog = null,
            upcomingReminders = emptyList()
        )
    }
}
