package com.chrittershomelab.aquarium.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chrittershomelab.aquarium.data.local.AppPreferences
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceLogEntity
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.repository.AquaTrackRepository
import com.chrittershomelab.aquarium.domain.model.ReminderType
import com.chrittershomelab.aquarium.reminders.CalendarSyncManager
import com.chrittershomelab.aquarium.reminders.DeviceCalendar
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
    val completionLogId: Long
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
    val selectedTank: TankEntity? = null,
    val tanks: List<TankEntity> = emptyList(),
    val showAllTanks: Boolean = false,
    val reminders: List<MaintenanceReminderEntity> = emptyList(),
    val completionLogs: List<MaintenanceLogEntity> = emptyList(),
    val tankNamesById: Map<Long, String> = emptyMap(),
    val calendarSync: CalendarSyncUiState = CalendarSyncUiState(),
    val snackbar: ReminderSnackbar? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class RemindersViewModel(
    private val repository: AquaTrackRepository,
    selectedTankIdFlow: StateFlow<Long?>,
    private val calendarSyncManager: CalendarSyncManager? = null,
    private val preferences: AppPreferences? = null
) : ViewModel() {

    private val showAllTanks = MutableStateFlow(false)
    private val snackbar = MutableStateFlow<ReminderSnackbar?>(null)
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

    private val scopedDataFlow = combine(selectedTankIdFlow, showAllTanks) { tankId, showAll ->
        tankId to showAll
    }.flatMapLatest { (tankId, showAll) ->
        if (showAll || tankId == null) {
            combine(
                repository.observeAllReminders(),
                repository.observeAllMaintenanceLogs()
            ) { reminders, logs -> reminders to logs }
        } else {
            combine(
                repository.observeRemindersForTank(tankId),
                repository.observeMaintenanceLogsForTank(tankId)
            ) { reminders, logs -> reminders to logs }
        }
    }

    private val baseUiState = combine(
        repository.observeAllTanks(),
        selectedTankIdFlow,
        showAllTanks,
        scopedDataFlow
    ) { tanks, tankId, showAll, (reminders, logs) ->
        val selectedTank = tanks.firstOrNull { it.id == tankId } ?: tanks.firstOrNull()
        RemindersUiState(
            selectedTank = selectedTank,
            tanks = tanks,
            showAllTanks = showAll,
            reminders = reminders,
            completionLogs = logs,
            tankNamesById = tanks.associate { it.id to it.name }
        )
    }

    val uiState: StateFlow<RemindersUiState> = combine(
        baseUiState,
        calendarSyncState,
        snackbar
    ) { base, syncState, currentSnackbar ->
        base.copy(
            calendarSync = syncState,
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

    fun saveReminder(
        id: Long = 0L,
        tankId: Long,
        title: String,
        type: ReminderType,
        intervalDays: Int,
        dueInDays: Int?,
        reminderHour: Int,
        reminderMinute: Int,
        waterChangeMinPercent: Int? = null,
        waterChangeMaxPercent: Int? = null,
        adjustForNitrates: Boolean = false
    ) {
        if (title.isBlank()) return
        viewModelScope.launch {
            repository.createOrUpdateReminder(
                id = id,
                tankId = tankId,
                title = title,
                type = type,
                intervalDays = intervalDays,
                dueInDays = dueInDays,
                reminderHour = reminderHour,
                reminderMinute = reminderMinute,
                waterChangeMinPercent = waterChangeMinPercent,
                waterChangeMaxPercent = waterChangeMaxPercent,
                adjustForNitrates = adjustForNitrates
            )
            postSnackbar("Scheduled \"$title\" (every ${intervalDays.coerceAtLeast(1)}d).")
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
                postSnackbar(
                    message = "Logged \"${reminder.title}\" • next due in ${result.updatedReminder.intervalDays}d.",
                    undoAction = ReminderUndoAction(
                        reminderId = reminder.id,
                        title = reminder.title,
                        previousNextDueMillis = result.previousNextDueMillis,
                        completionLogId = result.completionLogId
                    )
                )
            }
        }
    }

    fun undoCompletion(undoAction: ReminderUndoAction) {
        viewModelScope.launch {
            repository.undoReminderCompletion(
                reminderId = undoAction.reminderId,
                previousNextDueMillis = undoAction.previousNextDueMillis,
                completionLogId = undoAction.completionLogId
            )
            postSnackbar("Undid completion of \"${undoAction.title}\".")
        }
    }

    fun consumeSnackbar(snackbarId: Long) {
        if (snackbar.value?.id == snackbarId) {
            snackbar.value = null
        }
    }
}
