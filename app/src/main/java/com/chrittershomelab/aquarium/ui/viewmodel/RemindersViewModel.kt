package com.chrittershomelab.aquarium.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chrittershomelab.aquarium.data.local.AppPreferences
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceLogEntity
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.WaterChangeEntity
import com.chrittershomelab.aquarium.data.repository.AquaTrackRepository
import com.chrittershomelab.aquarium.domain.model.ReminderType
import com.chrittershomelab.aquarium.reminders.CalendarSyncManager
import com.chrittershomelab.aquarium.reminders.DeviceCalendar
import com.chrittershomelab.aquarium.reminders.ReminderScheduleCalculator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ReminderUndoAction(
    val reminderId: Long,
    val title: String,
    val previousNextDueMillis: Long,
    val completionLogId: Long? = null,
    val waterChangeId: Long? = null,
    val previousEnabled: Boolean = true,
    val deletedReminder: MaintenanceReminderEntity? = null
)

data class ReminderSaveParams(
    val id: Long = 0L,
    val tankId: Long,
    val title: String,
    val type: ReminderType,
    val intervalDays: Int,
    val dueInDays: Int? = null,
    val reminderHour: Int,
    val reminderMinute: Int,
    val waterChangeMinPercent: Int? = null,
    val waterChangeMaxPercent: Int? = null,
    val adjustForNitrates: Boolean = false,
    val startDateMillis: Long? = null,
    val isRepeating: Boolean = true,
    val repeatInterval: Int = 1,
    val repeatUnit: String = ReminderScheduleCalculator.REPEAT_UNIT_DAYS,
    val repeatDayOfWeek: Int? = null
)

data class ReminderSnackbar(
    val id: Long,
    val message: String,
    val undoAction: ReminderUndoAction? = null
)

data class CalendarSyncUiState(
    val enabled: Boolean = false,
    val targetCalendarId: Long? = null,
    val availableCalendars: List<DeviceCalendar> = emptyList(),
    val isLoadingCalendars: Boolean = false
)

data class RemindersUiState(
    val isLoading: Boolean = true,
    val selectedTank: TankEntity? = null,
    val tanks: List<TankEntity> = emptyList(),
    val showAllTanks: Boolean = false,
    val reminders: List<MaintenanceReminderEntity> = emptyList(),
    val completionLogs: List<MaintenanceLogEntity> = emptyList(),
    val tankNamesById: Map<Long, String> = emptyMap(),
    val calendarSync: CalendarSyncUiState = CalendarSyncUiState(),
    val hasSeenCalendarSyncNotice: Boolean = true,
    val isExperiencedKeeper: Boolean = false,
    val snackbar: ReminderSnackbar? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class RemindersViewModel(
    private val repository: AquaTrackRepository,
    selectedTankIdFlow: StateFlow<Long?>,
    isExperiencedKeeperFlow: StateFlow<Boolean>,
    private val calendarSyncManager: CalendarSyncManager? = null,
    private val preferences: AppPreferences? = null
) : ViewModel() {

    private val showAllTanks = MutableStateFlow(false)
    private val snackbar = MutableStateFlow<ReminderSnackbar?>(null)
    private val hasSeenCalendarSyncNoticeFlow = MutableStateFlow(
        preferences?.hasSeenCalendarSyncNotice() ?: true
    )
    private val calendarSyncState = MutableStateFlow(
        CalendarSyncUiState(
            enabled = preferences?.isCalendarSyncEnabled() ?: false,
            targetCalendarId = preferences?.getTargetCalendarId()
        )
    )
    private var nextSnackbarId = 1L

    init {
        if (calendarSyncManager?.hasPermissions() == true) {
            refreshAvailableCalendars()
        }
    }

    private val allTanksFlow = repository.observeAllTanks()

    private val scopedDataFlow = combine(
        allTanksFlow,
        selectedTankIdFlow,
        showAllTanks
    ) { tanks, tankId, showAll ->
        val effectiveShowAll = showAll && tanks.size > 1
        val effectiveTankId = tanks.firstOrNull { it.id == tankId }?.id ?: tanks.firstOrNull()?.id
        Triple(effectiveTankId, effectiveShowAll, tanks)
    }.flatMapLatest { (tankId, effectiveShowAll, _) ->
        if (effectiveShowAll || tankId == null) {
            combine(
                repository.observeAllReminders(),
                repository.observeAllMaintenanceLogs(),
                repository.observeAllWaterChanges()
            ) { reminders, logs, waterChanges ->
                Triple(reminders, logs, waterChanges)
            }
        } else {
            combine(
                repository.observeRemindersForTank(tankId),
                repository.observeMaintenanceLogsForTank(tankId),
                repository.observeWaterChangesForTank(tankId)
            ) { reminders, logs, waterChanges ->
                Triple(reminders, logs, waterChanges)
            }
        }
    }

    private val baseUiState = combine(
        allTanksFlow,
        selectedTankIdFlow,
        showAllTanks,
        scopedDataFlow
    ) { tanks, tankId, showAll, (reminders, logs, waterChanges) ->
        val selectedTank = tanks.firstOrNull { it.id == tankId } ?: tanks.firstOrNull()
        val effectiveShowAll = showAll && tanks.size > 1
        val unifiedLogs = buildUnifiedMaintenanceHistory(
            maintenanceLogs = logs,
            waterChanges = waterChanges,
            remindersById = reminders.associateBy { it.id }
        )
        RemindersUiState(
            isLoading = false,
            selectedTank = selectedTank,
            tanks = tanks,
            showAllTanks = effectiveShowAll,
            reminders = reminders,
            completionLogs = unifiedLogs,
            tankNamesById = tanks.associate { it.id to it.name }
        )
    }

    /**
     * Builds the unified Completed Maintenance Log from both non-water-change
     * [MaintenanceLogEntity] rows and the single-source-of-truth [WaterChangeEntity] table.
     * Any legacy WATER_CHANGE maintenance_log row that corresponds to an existing water change
     * (same tank within 2 minutes) is omitted so duplicates never appear.
     */
    private fun buildUnifiedMaintenanceHistory(
        maintenanceLogs: List<MaintenanceLogEntity>,
        waterChanges: List<WaterChangeEntity>,
        remindersById: Map<Long, MaintenanceReminderEntity>
    ): List<MaintenanceLogEntity> {
        val unifiedFromWaterChanges = waterChanges.map { wc ->
            val linkedReminder = wc.reminderId?.let { remindersById[it] }
            val summaryParts = mutableListOf(
                "${wc.percentChanged}% (${"%.1f".format(wc.gallonsChanged)} gal)"
            )
            if (wc.additives.isNotBlank()) summaryParts += wc.additives
            if (wc.notes.isNotBlank()) summaryParts += wc.notes
            MaintenanceLogEntity(
                id = -wc.id, // Negative synthetic key to avoid colliding with maintenance_logs IDs
                reminderId = wc.reminderId,
                tankId = wc.tankId,
                title = linkedReminder?.title ?: "Water Change",
                type = ReminderType.WATER_CHANGE,
                completedAtMillis = wc.timestamp,
                notes = summaryParts.joinToString(" • ")
            )
        }

        val dedupedLegacyLogs = maintenanceLogs.filter { log ->
            if (log.type != ReminderType.WATER_CHANGE) {
                true
            } else {
                // Keep a legacy WATER_CHANGE row only if no water_changes row matches its tank+time
                waterChanges.none { wc ->
                    wc.tankId == log.tankId && kotlin.math.abs(wc.timestamp - log.completedAtMillis) <= 120_000L
                }
            }
        }

        return (unifiedFromWaterChanges + dedupedLegacyLogs)
            .sortedByDescending { it.completedAtMillis }
            .take(50)
    }

    fun getLastWaterChangeAdditives(tankId: Long): String =
        preferences?.getLastWaterChangeAdditives(tankId).orEmpty()

    val uiState: StateFlow<RemindersUiState> = combine(
        baseUiState,
        calendarSyncState,
        hasSeenCalendarSyncNoticeFlow,
        isExperiencedKeeperFlow,
        snackbar
    ) { base, syncState, seenNotice, isExperiencedKeeper, currentSnackbar ->
        base.copy(
            calendarSync = syncState,
            hasSeenCalendarSyncNotice = seenNotice,
            isExperiencedKeeper = isExperiencedKeeper,
            snackbar = currentSnackbar
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RemindersUiState())

    private fun postSnackbar(message: String, undoAction: ReminderUndoAction? = null) {
        snackbar.value = ReminderSnackbar(
            id = nextSnackbarId++,
            message = message,
            undoAction = undoAction
        )
    }

    fun setShowAllTanks(showAll: Boolean) {
        showAllTanks.value = showAll
    }

    fun markCalendarSyncNoticeSeen() {
        preferences?.setHasSeenCalendarSyncNotice(true)
        hasSeenCalendarSyncNoticeFlow.value = true
    }

    fun refreshAvailableCalendars() {
        val manager = calendarSyncManager ?: return
        if (!manager.hasPermissions()) {
            calendarSyncState.value = calendarSyncState.value.copy(
                availableCalendars = emptyList(),
                isLoadingCalendars = false
            )
            return
        }
        viewModelScope.launch {
            calendarSyncState.value = calendarSyncState.value.copy(isLoadingCalendars = true)
            val calendars = manager.listWritableCalendars()
            val storedId = preferences?.getTargetCalendarId()
            val resolvedId = calendars.firstOrNull { it.id == storedId }?.id
                ?: calendars.firstOrNull { it.isPrimary }?.id
                ?: calendars.firstOrNull()?.id
            if (resolvedId != storedId) {
                preferences?.setTargetCalendarId(resolvedId)
            }
            calendarSyncState.value = calendarSyncState.value.copy(
                targetCalendarId = resolvedId,
                availableCalendars = calendars,
                isLoadingCalendars = false
            )
        }
    }

    fun setCalendarSyncEnabled(enabled: Boolean) {
        preferences?.setCalendarSyncEnabled(enabled)
        calendarSyncState.value = calendarSyncState.value.copy(enabled = enabled)
        if (!enabled) {
            postSnackbar("Calendar sync paused.")
            return
        }

        val manager = calendarSyncManager ?: return
        if (!manager.hasPermissions()) return

        viewModelScope.launch {
            calendarSyncState.value = calendarSyncState.value.copy(isLoadingCalendars = true)
            val calendars = manager.listWritableCalendars()
            val storedId = preferences?.getTargetCalendarId()
            val resolvedId = calendars.firstOrNull { it.id == storedId }?.id
                ?: calendars.firstOrNull { it.isPrimary }?.id
                ?: calendars.firstOrNull()?.id
            preferences?.setTargetCalendarId(resolvedId)
            calendarSyncState.value = calendarSyncState.value.copy(
                enabled = true,
                targetCalendarId = resolvedId,
                availableCalendars = calendars,
                isLoadingCalendars = false
            )
            if (resolvedId != null) {
                val synced = repository.syncAllEnabledRemindersToCalendar(replaceExistingEvents = false)
                if (synced > 0) {
                    postSnackbar("Calendar sync enabled • synced $synced reminder${if (synced == 1) "" else "s"}.")
                } else {
                    postSnackbar("Calendar sync enabled.")
                }
            } else {
                postSnackbar("Calendar sync enabled. No writable calendar found on device.")
            }
        }
    }

    fun selectTargetCalendar(calendarId: Long) {
        val previousId = calendarSyncState.value.targetCalendarId
        if (previousId == calendarId) return
        preferences?.setTargetCalendarId(calendarId)
        calendarSyncState.value = calendarSyncState.value.copy(targetCalendarId = calendarId)

        if (calendarSyncState.value.enabled && calendarSyncManager?.hasPermissions() == true) {
            viewModelScope.launch {
                val synced = repository.syncAllEnabledRemindersToCalendar(
                    replaceExistingEvents = previousId != null
                )
                val calName = calendarSyncState.value.availableCalendars
                    .firstOrNull { it.id == calendarId }?.displayName ?: "calendar"
                postSnackbar("Synced $synced reminder${if (synced == 1) "" else "s"} to $calName.")
            }
        }
    }

    fun saveReminder(params: ReminderSaveParams) {
        val resolvedTitle = params.title.trim().ifEmpty { params.type.displayName }
        viewModelScope.launch {
            repository.createOrUpdateReminder(
                id = params.id,
                tankId = params.tankId,
                title = resolvedTitle,
                type = params.type,
                intervalDays = params.intervalDays,
                dueInDays = params.dueInDays,
                reminderHour = params.reminderHour,
                reminderMinute = params.reminderMinute,
                waterChangeMinPercent = params.waterChangeMinPercent,
                waterChangeMaxPercent = params.waterChangeMaxPercent,
                adjustForNitrates = params.adjustForNitrates,
                startDateMillis = params.startDateMillis,
                isRepeating = params.isRepeating,
                repeatInterval = params.repeatInterval,
                repeatUnit = params.repeatUnit,
                repeatDayOfWeek = params.repeatDayOfWeek
            )
            val summary = ReminderScheduleCalculator.formatRepeatSummary(
                isRepeating = params.isRepeating,
                repeatInterval = params.repeatInterval,
                repeatUnit = params.repeatUnit,
                repeatDayOfWeek = params.repeatDayOfWeek,
                intervalDays = params.intervalDays
            )
            postSnackbar("Scheduled \"$resolvedTitle\" ($summary).")
        }
    }

    fun toggleEnabled(reminder: MaintenanceReminderEntity, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleReminderEnabled(reminder, enabled)
        }
    }

    fun deleteReminder(reminder: MaintenanceReminderEntity) {
        viewModelScope.launch {
            repository.deleteReminder(reminder)
            postSnackbar("Removed \"${reminder.title}\".")
        }
    }

    fun snoozeReminder(reminder: MaintenanceReminderEntity) {
        viewModelScope.launch {
            val updated = repository.snoozeReminder(reminder.id)
            if (updated != null) {
                postSnackbar("Snoozed \"${reminder.title}\" +1d.")
            }
        }
    }

    fun markComplete(reminder: MaintenanceReminderEntity, notes: String = "") {
        viewModelScope.launch {
            val result = repository.markReminderCompleteWithUndo(reminder.id, notes)
            if (result != null) {
                val isOneTime = !result.updatedReminder.isRepeating || result.updatedReminder.intervalDays <= 0
                val message = if (isOneTime) {
                    "Completed \"${reminder.title}\"."
                } else {
                    "Logged \"${reminder.title}\" • ${ReminderScheduleCalculator.formatDate(result.updatedReminder.nextDueMillis)}."
                }
                postSnackbar(
                    message = message,
                    undoAction = ReminderUndoAction(
                        reminderId = reminder.id,
                        title = reminder.title,
                        previousNextDueMillis = result.previousNextDueMillis,
                        completionLogId = result.completionLogId,
                        previousEnabled = result.previousEnabled,
                        deletedReminder = result.deletedReminder
                    )
                )
            }
        }
    }

    fun completeWaterChangeReminder(
        reminder: MaintenanceReminderEntity,
        timestamp: Long,
        percentChanged: Int,
        gallonsChanged: Double,
        additives: String,
        notes: String
    ) {
        viewModelScope.launch {
            val cleanPercent = percentChanged.coerceIn(1, 100)
            val result = repository.logWaterChangeAndOptionallyAdvanceReminder(
                tankId = reminder.tankId,
                timestamp = timestamp,
                percentChanged = cleanPercent,
                gallonsChanged = gallonsChanged,
                additives = additives,
                notes = notes,
                reminderId = reminder.id
            )
            val updated = result.updatedReminder
            if (updated != null && result.previousNextDueMillis != null) {
                val isOneTime = !updated.isRepeating || updated.intervalDays <= 0
                val message = if (isOneTime) {
                    "Logged $cleanPercent% water change."
                } else {
                    "Logged $cleanPercent% water change • next due ${ReminderScheduleCalculator.formatDate(updated.nextDueMillis)}."
                }
                postSnackbar(
                    message = message,
                    undoAction = ReminderUndoAction(
                        reminderId = reminder.id,
                        title = reminder.title,
                        previousNextDueMillis = result.previousNextDueMillis,
                        waterChangeId = result.waterChangeId,
                        previousEnabled = reminder.enabled,
                        deletedReminder = result.deletedReminder
                    )
                )
            }
        }
    }

    fun undoCompletion(undoAction: ReminderUndoAction) {
        viewModelScope.launch {
            if (undoAction.waterChangeId != null) {
                repository.undoWaterChangeCompletion(
                    waterChangeId = undoAction.waterChangeId,
                    reminderId = undoAction.reminderId,
                    previousNextDueMillis = undoAction.previousNextDueMillis,
                    previousEnabled = undoAction.previousEnabled,
                    deletedReminder = undoAction.deletedReminder
                )
            } else if (undoAction.completionLogId != null) {
                repository.undoReminderCompletion(
                    reminderId = undoAction.reminderId,
                    previousNextDueMillis = undoAction.previousNextDueMillis,
                    completionLogId = undoAction.completionLogId,
                    previousEnabled = undoAction.previousEnabled,
                    deletedReminder = undoAction.deletedReminder
                )
            }
            postSnackbar("Undid completion of \"${undoAction.title}\".")
        }
    }

    fun consumeSnackbar(snackbarId: Long) {
        if (snackbar.value?.id == snackbarId) {
            snackbar.value = null
        }
    }
}
