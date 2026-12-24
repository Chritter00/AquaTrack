package com.chrittershomelab.aquarium.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import com.chrittershomelab.aquarium.data.repository.AquaTrackRepository
import com.chrittershomelab.aquarium.domain.BioloadCalculator
import com.chrittershomelab.aquarium.domain.OverstockingCoverageEvaluator
import com.chrittershomelab.aquarium.domain.OverstockingCoverageResult
import com.chrittershomelab.aquarium.domain.TankBioloadBannerState
import com.chrittershomelab.aquarium.domain.TankParameterCalculator
import com.chrittershomelab.aquarium.domain.TankParameterRecommendations
import com.chrittershomelab.aquarium.domain.TankSummaryFormatter
import com.chrittershomelab.aquarium.domain.model.BioloadBreakdown
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
    val upcomingReminders: List<MaintenanceReminderEntity> = emptyList(),
    val overdueCount: Int = 0,
    val isLoading: Boolean = true
)

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(
    private val repository: AquaTrackRepository,
    selectedTankIdFlow: StateFlow<Long?>,
    isExperiencedKeeperFlow: StateFlow<Boolean>,
    tankBannerStatesFlow: StateFlow<Map<Long, TankBioloadBannerState>>,
    dismissedConflictsByTankFlow: StateFlow<Map<Long, Set<String>>>
) : ViewModel() {

    private val tankDataFlow = selectedTankIdFlow
        .flatMapLatest { tankId ->
            if (tankId == null) {
                flowOf(DashboardUiState(isLoading = false))
            } else {
                combine(
                    repository.observeTank(tankId).filterNotNull(),
                    repository.observeFiltrationsForTank(tankId),
                    repository.observeStockForTank(tankId),
                    repository.observeLatestWaterLog(tankId),
                    repository.observeRemindersForTank(tankId)
                ) { tank, filtrations, stock, latestLog, reminders ->
                    val now = System.currentTimeMillis()
                    val enabledReminders = reminders.filter { it.enabled }.sortedBy { it.nextDueMillis }
                    val overdueCount = enabledReminders.count { it.nextDueMillis <= now }
                    val bioload = BioloadCalculator.calculate(tank, stock, filtrations)
                    val recommendations = TankParameterCalculator.calculate(stock)
                    val coverage = OverstockingCoverageEvaluator.evaluate(
                        bioloadPercent = bioload.fishLoadPercent,
                        reminders = reminders,
                        latestNitratePpm = latestLog?.nitratePpm,
                        maxNitrateTargetPpm = recommendations.maxNitratePpm,
                        maxNitrateDriverName = recommendations.maxNitrateDriverName
                    )
                    DashboardUiState(
                        tank = tank,
                        filtrations = filtrations,
                        stockItems = stock,
                        bioload = bioload,
                        overstockingCoverage = coverage,
                        recommendations = recommendations,
                        latestWaterLog = latestLog,
                        upcomingReminders = enabledReminders.take(3),
                        overdueCount = overdueCount,
                        isLoading = false
                    )
                }
            }
        }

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
}
