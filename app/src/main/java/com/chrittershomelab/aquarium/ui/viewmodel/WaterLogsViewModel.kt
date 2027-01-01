package com.chrittershomelab.aquarium.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chrittershomelab.aquarium.data.local.AppPreferences
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.WaterChangeEntity
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import com.chrittershomelab.aquarium.data.repository.AquaTrackRepository
import com.chrittershomelab.aquarium.domain.TankParameterCalculator
import com.chrittershomelab.aquarium.domain.TankParameterRecommendations
import com.chrittershomelab.aquarium.domain.WaterChangeVolumeRange
import com.chrittershomelab.aquarium.domain.model.ReminderType
import com.chrittershomelab.aquarium.domain.model.TankStage
import com.chrittershomelab.aquarium.ui.components.EasterEggEventBus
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
    SETUP("Setup"),
    CYCLING("Cycling"),
    SAFE("Parameters Safe"),
    WATCH("Watch Nitrate / pH"),
    ALERT("Toxic Spike")
}

data class WaterLogsUiState(
    val tank: TankEntity? = null,
    val logs: List<WaterLogEntity> = emptyList(),
    val waterChanges: List<WaterChangeEntity> = emptyList(),
    val latestLog: WaterLogEntity? = null,
    val healthStatus: WaterHealthStatus = WaterHealthStatus.NO_DATA,
    val recommendations: TankParameterRecommendations? = null,
    val activeWaterChangeReminder: MaintenanceReminderEntity? = null,
    val suggestedWaterChangePercent: Int? = null,
    val lastWaterChangeAdditives: String = "",
    val snackbarMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class WaterLogsViewModel(
    private val repository: AquaTrackRepository,
    selectedTankIdFlow: StateFlow<Long?>,
    private val preferences: AppPreferences? = null
) : ViewModel() {

    private val snackbarMessageFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<WaterLogsUiState> = selectedTankIdFlow
        .flatMapLatest { tankId ->
            if (tankId == null) {
                flowOf(WaterLogsUiState())
            } else {
                val baseFlow = combine(
                    repository.observeTank(tankId),
                    repository.observeWaterLogsForTank(tankId),
                    repository.observeWaterChangesForTank(tankId),
                    repository.observeStockForTank(tankId),
                    repository.observeRemindersForTank(tankId)
                ) { tank, logs, waterChanges, stock, reminders ->
                    WaterLogsCore(tank, logs, waterChanges, stock, reminders)
                }

                combine(baseFlow, snackbarMessageFlow) { core, snackbar ->
                    val sortedLogs = core.logs.sortedByDescending { it.timestampMillis }
                    val sortedChanges = core.waterChanges.sortedByDescending { it.timestamp }
                    val latest = sortedLogs.firstOrNull()
                    val recommendations = TankParameterCalculator.calculate(core.stock)
                    val activeWcReminder = core.reminders
                        .filter { it.enabled && it.type == ReminderType.WATER_CHANGE }
                        .minByOrNull { it.nextDueMillis }
                    val suggestedPercent = WaterChangeVolumeRange.suggestFromNitrate(
                        latestNitratePpm = latest?.nitratePpm,
                        maxNitratePpm = recommendations.maxNitratePpm
                    )
                    WaterLogsUiState(
                        tank = core.tank,
                        logs = sortedLogs,
                        waterChanges = sortedChanges,
                        latestLog = latest,
                        healthStatus = evaluateHealth(latest, core.tank?.tankStage ?: TankStage.ESTABLISHED),
                        recommendations = recommendations,
                        activeWaterChangeReminder = activeWcReminder,
                        suggestedWaterChangePercent = suggestedPercent,
                        lastWaterChangeAdditives = core.tank?.id?.let { preferences?.getLastWaterChangeAdditives(it) }.orEmpty(),
                        snackbarMessage = snackbar
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WaterLogsUiState())

    private data class WaterLogsCore(
        val tank: TankEntity?,
        val logs: List<WaterLogEntity>,
        val waterChanges: List<WaterChangeEntity>,
        val stock: List<com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies>,
        val reminders: List<MaintenanceReminderEntity>
    )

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
            if (ammoniaPpm > 0.0 || nitritePpm > 0.0) {
                EasterEggEventBus.postDeadZoneWarningOnce("water_log_$tankId")
            } else if (ammoniaPpm == 0.0 && nitritePpm == 0.0 &&
                preferences != null && !preferences.hasShownCycleCompleteBubbles(tankId)
            ) {
                preferences.setCycleCompleteBubblesShown(tankId, true)
                EasterEggEventBus.triggerMilestoneBubbles("Cycle complete! NH₃ & NO₂ at 0 ppm")
            }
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
            if (ammoniaPpm > 0.0 || nitritePpm > 0.0) {
                EasterEggEventBus.postDeadZoneWarningOnce("water_log_${original.tankId}")
            }
            snackbarMessageFlow.value = "Test updated"
        }
    }

    fun deleteWaterLog(log: WaterLogEntity) {
        viewModelScope.launch {
            repository.deleteWaterLog(log)
        }
    }

    fun addWaterChange(
        timestamp: Long,
        percentChanged: Int,
        gallonsChanged: Double,
        additives: String,
        notes: String,
        resetReminderId: Long? = null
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
                reminderId = resetReminderId
            )
            snackbarMessageFlow.value = if (result.updatedReminder != null) {
                "Water change logged • reminder reset"
            } else {
                "Water change logged"
            }
            if (preferences != null && !preferences.hasShown100WaterChangesBubbles()) {
                val totalChanges = repository.getTotalWaterChangeCount()
                if (totalChanges == 100) {
                    preferences.set100WaterChangesBubblesShown(true)
                    EasterEggEventBus.triggerMilestoneBubbles("100th water change logged!")
                }
            }
        }
    }

    fun updateWaterChange(
        original: WaterChangeEntity,
        timestamp: Long,
        percentChanged: Int,
        gallonsChanged: Double,
        additives: String,
        notes: String
    ) {
        viewModelScope.launch {
            val cleanAdditives = additives.trim()
            repository.updateWaterChange(
                original.copy(
                    timestamp = timestamp,
                    percentChanged = percentChanged.coerceIn(1, 100),
                    gallonsChanged = gallonsChanged.coerceAtLeast(0.0),
                    additives = cleanAdditives,
                    notes = notes.trim()
                )
            )
            preferences?.setLastWaterChangeAdditives(original.tankId, cleanAdditives)
            snackbarMessageFlow.value = "Water change updated"
        }
    }

    fun deleteWaterChange(change: WaterChangeEntity) {
        viewModelScope.launch {
            repository.deleteWaterChange(change)
            snackbarMessageFlow.value = "Water change deleted"
        }
    }

    fun consumeSnackbar() {
        snackbarMessageFlow.value = null
    }

    companion object {
        fun evaluateHealth(
            log: WaterLogEntity?,
            tankStage: TankStage = TankStage.ESTABLISHED
        ): WaterHealthStatus {
            if (log == null) {
                return if (tankStage == TankStage.PLANNING) WaterHealthStatus.SETUP else WaterHealthStatus.NO_DATA
            }
            return when (tankStage) {
                TankStage.PLANNING -> {
                    if (log.nitratePpm > 40.0 || log.ph < 6.0 || log.ph > 8.4) {
                        WaterHealthStatus.WATCH
                    } else {
                        WaterHealthStatus.SETUP
                    }
                }
                TankStage.CYCLING -> {
                    when {
                        log.ammoniaPpm > 0.0 || log.nitritePpm > 0.0 -> WaterHealthStatus.CYCLING
                        log.nitratePpm > 40.0 || log.ph < 6.0 || log.ph > 8.4 -> WaterHealthStatus.WATCH
                        else -> WaterHealthStatus.SAFE
                    }
                }
                TankStage.ESTABLISHED -> {
                    when {
                        log.ammoniaPpm > 0.05 || log.nitritePpm > 0.05 -> WaterHealthStatus.ALERT
                        log.nitratePpm > 40.0 || log.ph < 6.0 || log.ph > 8.4 -> WaterHealthStatus.WATCH
                        else -> WaterHealthStatus.SAFE
                    }
                }
            }
        }
    }
}
