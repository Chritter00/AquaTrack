package com.chrittershomelab.aquarium.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockEntity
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
                waterType != workingTank.waterType
        if (geometryDiff) return true
        if (filters != normalizeFilters(workingFiltrations)) return true
        if (stockCounts != normalizeStock(workingStock)) return true
        return false
    }
}

data class BioloadSandboxOverride(
    val tankId: Long,
    val lengthIn: Double,
    val widthIn: Double,
    val heightIn: Double,
    val gallons: Double,
    val hasCo2: Boolean,
    val waterType: WaterType,
    val sizePreset: String? = null,
    val filtrationsOverride: List<TankFiltrationEntity>? = null,
    val quantityOverrides: Map<Long, Int> = emptyMap(),
    val addedSpecies: List<TankStockWithSpecies> = emptyList()
)

data class BioloadUiState(
    val savedTank: TankEntity? = null,
    val workingTank: TankEntity? = null,
    val workingFiltrations: List<TankFiltrationEntity> = emptyList(),
    val workingStock: List<TankStockWithSpecies> = emptyList(),
    val breakdown: BioloadBreakdown? = null,
    val overstockingCoverage: OverstockingCoverageResult? = null,
    val isExperiencedKeeper: Boolean = false,
    val allSpecies: List<SpeciesEntity> = emptyList(),
    val filterCatalog: List<FilterCatalogItem> = emptyList(),
    val liveSnapshot: TankLiveSnapshot? = null,
    val isSandboxModified: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class BioloadViewModel(
    private val repository: AquaTrackRepository,
    private val filterCatalogRepository: FilterCatalogRepository,
    selectedTankIdFlow: StateFlow<Long?>,
    isExperiencedKeeperFlow: StateFlow<Boolean>
) : ViewModel() {

    private val sandboxOverride = MutableStateFlow<BioloadSandboxOverride?>(null)
    private val liveSnapshotFlow = MutableStateFlow<TankLiveSnapshot?>(null)
    private val filterCatalogFlow = MutableStateFlow<List<FilterCatalogItem>>(emptyList())
    private var nextSandboxFilterTempId = -1L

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
        sandboxOverride,
        filterCatalogFlow,
        liveSnapshotFlow
    ) { bundle, allSpecies, override, catalog, capturedSnapshot ->
        val tank = bundle.tank
        if (tank == null) {
            BioloadUiState(allSpecies = allSpecies, filterCatalog = catalog)
        } else {
            val activeOverride = override?.takeIf { it.tankId == tank.id }
            val workingTank = if (activeOverride != null) {
                tank.copy(
                    lengthIn = activeOverride.lengthIn,
                    widthIn = activeOverride.widthIn,
                    heightIn = activeOverride.heightIn,
                    gallons = activeOverride.gallons,
                    hasCo2 = activeOverride.hasCo2,
                    waterType = activeOverride.waterType,
                    sizePreset = activeOverride.sizePreset
                )
            } else {
                tank
            }

            val workingFiltrations = activeOverride?.filtrationsOverride ?: bundle.filtrations

            val baseAdjusted = bundle.stock.mapNotNull { item ->
                val overriddenQty = activeOverride?.quantityOverrides?.get(item.stock.id)
                val finalQty = overriddenQty ?: item.stock.quantity
                if (finalQty <= 0 && activeOverride == null) {
                    null
                } else {
                    item.copy(stock = item.stock.copy(quantity = finalQty.coerceAtLeast(0)))
                }
            }
            val speciesById = allSpecies.associateBy { it.id }
            val refreshedAdded = activeOverride?.addedSpecies.orEmpty().map { item ->
                val latestSpecies = speciesById[item.species.id]
                if (latestSpecies != null) item.copy(species = latestSpecies) else item
            }
            val workingStock = baseAdjusted + refreshedAdded
            val breakdown = BioloadCalculator.calculate(workingTank, workingStock, workingFiltrations)
            val recommendations = TankParameterCalculator.calculate(workingStock)
            val coverage = OverstockingCoverageEvaluator.evaluate(
                bioloadPercent = breakdown.netBioloadPercent,
                reminders = bundle.reminders,
                latestNitratePpm = bundle.latestWaterLog?.nitratePpm,
                maxNitrateTargetPpm = recommendations.maxNitratePpm,
                maxNitrateDriverName = recommendations.maxNitrateDriverName
            )

            // Compare against the captured snapshot (when entering the Bioload tab) or the latest live tank bundle
            val referenceSnapshot = if (activeOverride != null && capturedSnapshot?.tankId == tank.id) {
                capturedSnapshot
            } else {
                TankLiveSnapshot.from(tank, bundle.filtrations, bundle.stock)
            }
            val actuallyModified = referenceSnapshot.differsFrom(
                workingTank = workingTank,
                workingFiltrations = workingFiltrations,
                workingStock = workingStock
            )

            BioloadUiState(
                savedTank = tank,
                workingTank = workingTank,
                workingFiltrations = workingFiltrations,
                workingStock = workingStock,
                breakdown = breakdown,
                overstockingCoverage = coverage,
                allSpecies = allSpecies,
                filterCatalog = catalog,
                liveSnapshot = referenceSnapshot,
                isSandboxModified = actuallyModified
            )
        }
    }

    val uiState: StateFlow<BioloadUiState> = combine(
        computedStateFlow,
        isExperiencedKeeperFlow
    ) { state, experienced ->
        state.copy(isExperiencedKeeper = experienced)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BioloadUiState())

    /**
     * Captures a fresh snapshot of the live tank's geometry, CO2 flag, filters, and resident counts
     * when entering the Bioload tab (unless the user already has unsaved simulation edits).
     */
    fun onEnterBioloadTab() {
        val state = uiState.value
        val saved = state.savedTank ?: return
        if (!state.isSandboxModified) {
            liveSnapshotFlow.value = TankLiveSnapshot.from(
                tank = saved,
                filtrations = state.workingFiltrations,
                stock = state.workingStock
            )
        }
    }

    private fun ensureOverrideFor(tank: TankEntity): BioloadSandboxOverride {
        val state = uiState.value
        if (liveSnapshotFlow.value?.tankId != tank.id) {
            liveSnapshotFlow.value = TankLiveSnapshot.from(
                tank = tank,
                filtrations = state.workingFiltrations,
                stock = state.workingStock
            )
        }
        val current = sandboxOverride.value
        return if (current != null && current.tankId == tank.id) {
            current
        } else {
            BioloadSandboxOverride(
                tankId = tank.id,
                lengthIn = tank.lengthIn,
                widthIn = tank.widthIn,
                heightIn = tank.heightIn,
                gallons = tank.gallons,
                hasCo2 = tank.hasCo2,
                waterType = tank.waterType,
                sizePreset = tank.sizePreset
            )
        }
    }

    fun selectSizePreset(preset: TankSizePreset) {
        val saved = uiState.value.savedTank ?: return
        val working = uiState.value.workingTank ?: saved
        val current = ensureOverrideFor(saved)
        if (!preset.isCustom && preset.lengthIn != null && preset.widthIn != null && preset.heightIn != null && preset.gallons != null) {
            sandboxOverride.value = current.copy(
                lengthIn = preset.lengthIn,
                widthIn = preset.widthIn,
                heightIn = preset.heightIn,
                gallons = preset.gallons,
                sizePreset = preset.name
            )
        } else {
            val nextGallons = if (!preset.isVolumeOverride) {
                TankSizePreset.calculateGallons(working.lengthIn, working.widthIn, working.heightIn)
                    .takeIf { it > 0.0 } ?: working.gallons
            } else {
                working.gallons
            }
            sandboxOverride.value = current.copy(
                gallons = nextGallons,
                sizePreset = preset.name
            )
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
        val saved = uiState.value.savedTank ?: return
        val current = ensureOverrideFor(saved)
        sandboxOverride.value = current.copy(
            lengthIn = lengthIn.coerceAtLeast(1.0),
            widthIn = widthIn.coerceAtLeast(1.0),
            heightIn = heightIn.coerceAtLeast(1.0),
            gallons = gallons.coerceAtLeast(0.5),
            hasCo2 = hasCo2,
            waterType = waterType,
            sizePreset = sizePreset ?: current.sizePreset
        )
    }

    fun toggleCo2(hasCo2: Boolean) {
        val saved = uiState.value.savedTank ?: return
        val working = uiState.value.workingTank ?: saved
        val current = ensureOverrideFor(saved)
        sandboxOverride.value = current.copy(
            lengthIn = working.lengthIn,
            widthIn = working.widthIn,
            heightIn = working.heightIn,
            gallons = working.gallons,
            hasCo2 = hasCo2,
            waterType = working.waterType,
            sizePreset = working.sizePreset
        )
    }

    fun addSandboxFilter(filter: TankFiltrationEntity) {
        val saved = uiState.value.savedTank ?: return
        val current = ensureOverrideFor(saved)
        val baseFilters = current.filtrationsOverride ?: uiState.value.workingFiltrations
        val newFilter = filter.copy(
            id = nextSandboxFilterTempId--,
            tankId = saved.id,
            enabled = true
        )
        sandboxOverride.value = current.copy(
            filtrationsOverride = baseFilters + newFilter
        )
    }

    fun replaceSandboxFilter(filterId: Long, updated: TankFiltrationEntity) {
        val saved = uiState.value.savedTank ?: return
        val current = ensureOverrideFor(saved)
        val baseFilters = current.filtrationsOverride ?: uiState.value.workingFiltrations
        sandboxOverride.value = current.copy(
            filtrationsOverride = baseFilters.map { existing ->
                if (existing.id == filterId) {
                    updated.copy(
                        id = existing.id,
                        tankId = saved.id,
                        enabled = existing.enabled
                    )
                } else {
                    existing
                }
            }
        )
    }

    fun toggleSandboxFilter(filterId: Long, enabled: Boolean) {
        val saved = uiState.value.savedTank ?: return
        val current = ensureOverrideFor(saved)
        val baseFilters = current.filtrationsOverride ?: uiState.value.workingFiltrations
        sandboxOverride.value = current.copy(
            filtrationsOverride = baseFilters.map {
                if (it.id == filterId) it.copy(enabled = enabled) else it
            }
        )
    }

    fun updateSandboxFilterStages(
        filterId: Long,
        hasMechanical: Boolean? = null,
        hasBiological: Boolean? = null,
        hasChemical: Boolean? = null
    ) {
        val saved = uiState.value.savedTank ?: return
        val current = ensureOverrideFor(saved)
        val baseFilters = current.filtrationsOverride ?: uiState.value.workingFiltrations
        sandboxOverride.value = current.copy(
            filtrationsOverride = baseFilters.map { existing ->
                if (existing.id == filterId) {
                    existing.copy(
                        hasMechanical = hasMechanical ?: existing.hasMechanical,
                        hasBiological = hasBiological ?: existing.hasBiological,
                        hasChemical = hasChemical ?: existing.hasChemical
                    )
                } else {
                    existing
                }
            }
        )
    }

    fun removeSandboxFilter(filterId: Long) {
        val saved = uiState.value.savedTank ?: return
        val current = ensureOverrideFor(saved)
        val baseFilters = current.filtrationsOverride ?: uiState.value.workingFiltrations
        sandboxOverride.value = current.copy(
            filtrationsOverride = baseFilters.filterNot { it.id == filterId }
        )
    }

    fun adjustStockQuantity(item: TankStockWithSpecies, delta: Int) {
        val tank = uiState.value.savedTank ?: return
        val current = ensureOverrideFor(tank)
        if (item.stock.id > 0L) {
            val baseQty = current.quantityOverrides[item.stock.id] ?: item.stock.quantity
            val nextQty = (baseQty + delta).coerceAtLeast(0)
            sandboxOverride.value = current.copy(
                quantityOverrides = current.quantityOverrides + (item.stock.id to nextQty)
            )
        } else {
            val updatedAdded = current.addedSpecies.mapNotNull { added ->
                if (added.species.id == item.species.id && added.stock.sizeStage == item.stock.sizeStage) {
                    val nextQty = added.stock.quantity + delta
                    if (nextQty <= 0) null else added.copy(stock = added.stock.copy(quantity = nextQty))
                } else {
                    added
                }
            }
            sandboxOverride.value = current.copy(addedSpecies = updatedAdded)
        }
    }

    fun addSandboxSpecies(species: SpeciesEntity, quantity: Int, sizeStage: SizeStage) {
        if (quantity <= 0) return
        val tank = uiState.value.savedTank ?: return
        val current = ensureOverrideFor(tank)

        val matchingSaved = uiState.value.workingStock.firstOrNull {
            it.stock.id > 0L && it.species.id == species.id && it.stock.sizeStage == sizeStage
        }
        if (matchingSaved != null) {
            adjustStockQuantity(matchingSaved, quantity)
            return
        }

        val existingSandbox = current.addedSpecies.indexOfFirst {
            it.species.id == species.id && it.stock.sizeStage == sizeStage
        }
        val updatedAdded = if (existingSandbox >= 0) {
            current.addedSpecies.toMutableList().apply {
                val existing = this[existingSandbox]
                this[existingSandbox] = existing.copy(
                    stock = existing.stock.copy(quantity = existing.stock.quantity + quantity)
                )
            }
        } else {
            current.addedSpecies + TankStockWithSpecies(
                stock = TankStockEntity(
                    id = -(current.addedSpecies.size + 1L),
                    tankId = tank.id,
                    speciesId = species.id,
                    quantity = quantity,
                    sizeStage = sizeStage
                ),
                species = species
            )
        }
        sandboxOverride.value = current.copy(addedSpecies = updatedAdded)
    }

    fun resetSandbox() {
        sandboxOverride.value = null
        liveSnapshotFlow.value = null
    }

    fun applySandboxToTank() {
        val state = uiState.value
        val saved = state.savedTank ?: return
        val working = state.workingTank ?: return
        val override = sandboxOverride.value?.takeIf { it.tankId == saved.id } ?: return

        viewModelScope.launch {
            if (override.filtrationsOverride != null) {
                repository.saveTankWithFiltrations(working, override.filtrationsOverride)
            } else {
                repository.saveTank(working)
            }
            override.quantityOverrides.forEach { (stockId, qty) ->
                val item = state.workingStock.firstOrNull { it.stock.id == stockId }
                if (item != null) {
                    repository.updateStockQuantity(item.stock, qty)
                } else if (qty <= 0) {
                    repository.removeStock(stockId)
                }
            }
            override.addedSpecies.forEach { added ->
                if (added.stock.quantity > 0) {
                    repository.addSpeciesToTank(
                        tankId = saved.id,
                        speciesId = added.species.id,
                        quantity = added.stock.quantity,
                        sizeStage = added.stock.sizeStage
                    )
                }
            }
            sandboxOverride.value = null
            liveSnapshotFlow.value = null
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
                "-%.1f filter pts".format(offset)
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
