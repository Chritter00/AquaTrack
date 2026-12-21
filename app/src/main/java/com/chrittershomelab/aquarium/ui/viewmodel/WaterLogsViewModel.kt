package com.chrittershomelab.aquarium.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import com.chrittershomelab.aquarium.data.repository.AquaTrackRepository
import com.chrittershomelab.aquarium.domain.TankParameterCalculator
import com.chrittershomelab.aquarium.domain.TankParameterRecommendations
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class WaterHealthStatus(val label: String) {
    NO_DATA("No Logs"),
    SAFE("Parameters Safe"),
    WATCH("Watch Nitrate / pH"),
    ALERT("Toxic Spike")
}

data class WaterLogsUiState(
    val tank: TankEntity? = null,
    val logs: List<WaterLogEntity> = emptyList(),
    val latestLog: WaterLogEntity? = null,
    val healthStatus: WaterHealthStatus = WaterHealthStatus.NO_DATA,
    val recommendations: TankParameterRecommendations? = null,
    val snackbarMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class WaterLogsViewModel(
    private val repository: AquaTrackRepository,
    selectedTankIdFlow: StateFlow<Long?>
) : ViewModel() {

    private val snackbarMessageFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<WaterLogsUiState> = selectedTankIdFlow
        .flatMapLatest { tankId ->
            if (tankId == null) {
                flowOf(WaterLogsUiState())
            } else {
                combine(
                    repository.observeTank(tankId),
                    repository.observeWaterLogsForTank(tankId),
                    repository.observeStockForTank(tankId),
                    snackbarMessageFlow
                ) { tank, logs, stock, snackbar ->
                    val sortedLogs = logs.sortedByDescending { it.timestampMillis }
                    val latest = sortedLogs.firstOrNull()
                    WaterLogsUiState(
                        tank = tank,
                        logs = sortedLogs,
                        latestLog = latest,
                        healthStatus = evaluateHealth(latest),
                        recommendations = TankParameterCalculator.calculate(stock),
                        snackbarMessage = snackbar
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WaterLogsUiState())

    fun addWaterLog(
        ph: Double,
        tempF: Double,
        ammoniaPpm: Double,
        nitritePpm: Double,
        nitratePpm: Double,
        notes: String,
        ghDgh: Double? = null,
        khDkh: Double? = null,
        tdsPpm: Double? = null,
        phosphatePpm: Double? = null
    ) {
        val tankId = uiState.value.tank?.id ?: return
        viewModelScope.launch {
            repository.addWaterLog(
                WaterLogEntity(
                    tankId = tankId,
                    timestampMillis = System.currentTimeMillis(),
                    ph = ph,
                    tempF = tempF,
                    ammoniaPpm = ammoniaPpm.coerceAtLeast(0.0),
                    nitritePpm = nitritePpm.coerceAtLeast(0.0),
                    nitratePpm = nitratePpm.coerceAtLeast(0.0),
                    notes = notes.trim(),
                    ghDgh = ghDgh?.coerceAtLeast(0.0),
                    khDkh = khDkh?.coerceAtLeast(0.0),
                    tdsPpm = tdsPpm?.coerceAtLeast(0.0),
                    phosphatePpm = phosphatePpm?.coerceAtLeast(0.0)
                )
            )
        }
    }

    fun updateWaterLog(
        original: WaterLogEntity,
        timestampMillis: Long,
        ph: Double,
        tempF: Double,
        ammoniaPpm: Double,
        nitritePpm: Double,
        nitratePpm: Double,
        notes: String,
        ghDgh: Double? = null,
        khDkh: Double? = null,
        tdsPpm: Double? = null,
        phosphatePpm: Double? = null
    ) {
        viewModelScope.launch {
            repository.updateWaterLog(
                original.copy(
                    timestampMillis = timestampMillis,
                    ph = ph,
                    tempF = tempF,
                    ammoniaPpm = ammoniaPpm.coerceAtLeast(0.0),
                    nitritePpm = nitritePpm.coerceAtLeast(0.0),
                    nitratePpm = nitratePpm.coerceAtLeast(0.0),
                    notes = notes.trim(),
                    ghDgh = ghDgh?.coerceAtLeast(0.0),
                    khDkh = khDkh?.coerceAtLeast(0.0),
                    tdsPpm = tdsPpm?.coerceAtLeast(0.0),
                    phosphatePpm = phosphatePpm?.coerceAtLeast(0.0),
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
            snackbarMessageFlow.value = "Test updated"
        }
    }

    fun deleteWaterLog(log: WaterLogEntity) {
        viewModelScope.launch {
            repository.deleteWaterLog(log)
        }
    }

    fun consumeSnackbar() {
        snackbarMessageFlow.value = null
    }

    companion object {
        fun evaluateHealth(log: WaterLogEntity?): WaterHealthStatus {
            if (log == null) return WaterHealthStatus.NO_DATA
            return when {
                log.ammoniaPpm > 0.05 || log.nitritePpm > 0.05 -> WaterHealthStatus.ALERT
                log.nitratePpm > 40.0 || log.ph < 6.0 || log.ph > 8.4 -> WaterHealthStatus.WATCH
                else -> WaterHealthStatus.SAFE
            }
        }
    }
}
