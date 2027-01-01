package com.chrittershomelab.aquarium.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chrittershomelab.aquarium.data.local.AppPreferences
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies
import com.chrittershomelab.aquarium.data.local.entity.WaterChangeEntity
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import com.chrittershomelab.aquarium.data.repository.AquaTrackRepository
import com.chrittershomelab.aquarium.domain.BioloadCalculator
import com.chrittershomelab.aquarium.domain.OverstockingCoverageEvaluator
import com.chrittershomelab.aquarium.domain.OverstockingCoverageResult
import com.chrittershomelab.aquarium.domain.TankBioloadBannerState
import com.chrittershomelab.aquarium.domain.TankParameterCalculator
import com.chrittershomelab.aquarium.domain.TankParameterRecommendations
import com.chrittershomelab.aquarium.domain.TankSummaryFormatter
import com.chrittershomelab.aquarium.domain.WaterChangeVolumeRange
import com.chrittershomelab.aquarium.domain.model.BioloadBreakdown
import com.chrittershomelab.aquarium.domain.model.ReminderType
import com.chrittershomelab.aquarium.ui.components.EasterEggEventBus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardUiState(
    val tank: TankEntity? = null,
    val filtrations: List<TankFiltrationEntity> = emptyList(),
    val stockItems: List<TankStockWithSpecies> = emptyList(),
    val bioload: BioloadBreakdown? = null,
    val overstockingCoverage: OverstockingCoverageResult? = null,
    val isExperiencedKeeper: Boolean = false,
    val waterChangeBannerDismissedForTier: String? = null,
    val dismissedConflictSignatures: Set<String> = emptySet(),
    val recommendations: TankParameterRecommendations? = null,
    val latestWaterLog: WaterLogEntity? = null,
    val latestWaterChange: WaterChangeEntity? = null,
    val activeWaterChangeReminder: MaintenanceReminderEntity? = null,
    val suggestedWaterChangePercent: Int? = null,
    val lastWaterChangeAdditives: String = "",
    val upcomingReminders: List<MaintenanceReminderEntity> = emptyList(),
    val overdueCount: Int = 0,
    val snackbarMessage: String? = null,
    val isLoading: Boolean = true
)

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(
    private val repository: AquaTrackRepository,
    private val preferences: AppPreferences,
    selectedTankIdFlow: StateFlow<Long?>,
    isExperiencedKeeperFlow: StateFlow<Boolean>,
    tankBannerStatesFlow: StateFlow<Map<Long, TankBioloadBannerState>>,
    dismissedConflictsByTankFlow: StateFlow<Map<Long, Set<String>>>
) : ViewModel() {

    private val snackbarMessageFlow = MutableStateFlow<String?>(null)

    init {
        val now = System.currentTimeMillis()
        val lastOpened = preferences.getLastOpenedAtMillis()
        if (lastOpened > 0L && now - lastOpened >= SEVEN_DAYS_MILLIS) {
            EasterEggEventBus.postToast(EasterEggEventBus.WELCOME_ABOARD_MESSAGE)
        }
        preferences.setLastOpenedAtMillis(now)
    }

    private val tankDataFlow = selectedTankIdFlow
        .flatMapLatest { tankId ->
            if (tankId == null) {
                flowOf(DashboardUiState(isLoading = false))
            } else {
                val baseFlow = combine(
                    repository.observeTank(tankId).filterNotNull(),
                    repository.observeFiltrationsForTank(tankId),
                    repository.observeStockForTank(tankId),
                    repository.observeLatestWaterLog(tankId),
                    repository.observeRemindersForTank(tankId)
                ) { tank, filtrations, stock, latestLog, reminders ->
                    TankCoreSnapshot(tank, filtrations, stock, latestLog, reminders)
                }

                combine(
                    baseFlow,
                    repository.observeWaterChangesForTank(tankId),
                    snackbarMessageFlow
                ) { core, waterChanges, snackbar ->
                    val now = System.currentTimeMillis()
                    val enabledReminders = core.reminders.filter { it.enabled }.sortedBy { it.nextDueMillis }
                    val overdueCount = enabledReminders.count { it.nextDueMillis <= now }
                    val activeWcReminder = enabledReminders.firstOrNull { it.type == ReminderType.WATER_CHANGE }
                    val bioload = BioloadCalculator.calculate(core.tank, core.stock, core.filtrations)
                    val recommendations = TankParameterCalculator.calculate(core.stock)
                    val coverage = OverstockingCoverageEvaluator.evaluate(
                        bioloadPercent = bioload.fishLoadPercent,
                        reminders = core.reminders,
                        latestNitratePpm = core.latestLog?.nitratePpm,
                        maxNitrateTargetPpm = recommendations.maxNitratePpm,
                        maxNitrateDriverName = recommendations.maxNitrateDriverName
                    )
                    val suggestedPercent = WaterChangeVolumeRange.suggestFromNitrate(
                        latestNitratePpm = core.latestLog?.nitratePpm,
                        maxNitratePpm = recommendations.maxNitratePpm
                    )
                    DashboardUiState(
                        tank = core.tank,
                        filtrations = core.filtrations,
                        stockItems = core.stock,
                        bioload = bioload,
                        overstockingCoverage = coverage,
                        recommendations = recommendations,
                        latestWaterLog = core.latestLog,
                        latestWaterChange = waterChanges.firstOrNull(),
                        activeWaterChangeReminder = activeWcReminder,
                        suggestedWaterChangePercent = suggestedPercent,
                        lastWaterChangeAdditives = preferences.getLastWaterChangeAdditives(core.tank.id),
                        upcomingReminders = enabledReminders.take(3),
                        overdueCount = overdueCount,
                        snackbarMessage = snackbar,
                        isLoading = false
                    )
                }
            }
        }

    private data class TankCoreSnapshot(
        val tank: TankEntity,
        val filtrations: List<TankFiltrationEntity>,
        val stock: List<TankStockWithSpecies>,
        val latestLog: WaterLogEntity?,
        val reminders: List<MaintenanceReminderEntity>
    )

    val uiState: StateFlow<DashboardUiState> = combine(
        tankDataFlow,
        isExperiencedKeeperFlow,
        tankBannerStatesFlow,
        dismissedConflictsByTankFlow
    ) { state, isExperiencedKeeper, bannerStates, dismissedConflictsMap ->
        val tankId = state.tank?.id
        val tankBanner = tankId?.let { bannerStates[it] } ?: TankBioloadBannerState()
        val dismissedConflicts = tankId?.let { dismissedConflictsMap[it] }.orEmpty()
        state.copy(
            isExperiencedKeeper = isExperiencedKeeper,
            waterChangeBannerDismissedForTier = tankBanner.waterChangeBannerDismissedForTier,
            dismissedConflictSignatures = dismissedConflicts
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUiState())

    fun logWaterChange(
        timestamp: Long,
        percentChanged: Int,
        gallonsChanged: Double,
        additives: String,
        notes: String,
        reminderIdToAdvance: Long?
    ) {
        val tankId = uiState.value.tank?.id ?: return
        viewModelScope.launch {
            val result = repository.logWaterChangeAndOptionallyAdvanceReminder(
                tankId = tankId,
                timestamp = timestamp,
                percentChanged = percentChanged,
                gallonsChanged = gallonsChanged,
                additives = additives,
                notes = notes,
                reminderId = reminderIdToAdvance
            )
            snackbarMessageFlow.value = if (result.updatedReminder != null) {
                "Logged $percentChanged% water change • reminder reset"
            } else {
                "Logged $percentChanged% water change"
            }
            if (!preferences.hasShown100WaterChangesBubbles()) {
                val totalChanges = repository.getTotalWaterChangeCount()
                if (totalChanges == 100) {
                    preferences.set100WaterChangesBubblesShown(true)
                    EasterEggEventBus.triggerMilestoneBubbles("100th water change logged!")
                }
            }
        }
    }

    fun consumeSnackbar() {
        snackbarMessageFlow.value = null
    }

    fun markReminderComplete(reminderId: Long) {
        viewModelScope.launch {
            repository.markReminderComplete(reminderId)
        }
    }

    fun updateStockQuantity(stock: TankStockEntity, newQuantity: Int) {
        viewModelScope.launch {
            repository.updateStockQuantity(stock, newQuantity)
        }
    }

    fun removeStock(stockId: Long) {
        viewModelScope.launch {
            repository.removeStock(stockId)
        }
    }

    fun formatCurrentTankSummary(): String? {
        val state = uiState.value
        val tank = state.tank ?: return null
        val breakdown = state.bioload ?: return null
        return TankSummaryFormatter.formatTankSummary(
            tank = tank,
            breakdown = breakdown,
            filtrations = state.filtrations,
            stockItems = state.stockItems,
            latestWaterLog = state.latestWaterLog,
            upcomingReminders = state.upcomingReminders
        )
    }

    private companion object {
        const val SEVEN_DAYS_MILLIS = 7L * 86_400_000L
    }
}
