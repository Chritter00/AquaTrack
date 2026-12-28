package com.chrittershomelab.aquarium.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceLogEntity
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.domain.WaterChangeVolumeRange
import com.chrittershomelab.aquarium.domain.WaterChemistryLabels
import com.chrittershomelab.aquarium.domain.model.ReminderType
import com.chrittershomelab.aquarium.reminders.CalendarSyncManager
import com.chrittershomelab.aquarium.reminders.DeviceCalendar
import com.chrittershomelab.aquarium.reminders.ReminderNotificationHelper
import com.chrittershomelab.aquarium.reminders.ReminderScheduleCalculator
import com.chrittershomelab.aquarium.ui.components.EmptyTankPlaceholder
import com.chrittershomelab.aquarium.ui.components.StatusBadge
import com.chrittershomelab.aquarium.ui.components.TankSelectorBar
import com.chrittershomelab.aquarium.ui.components.AquaScrollDownIndicator
import com.chrittershomelab.aquarium.ui.components.aquaVerticalScrollbar
import com.chrittershomelab.aquarium.ui.components.formatRelativeDue
import com.chrittershomelab.aquarium.ui.components.formatShortDateTime
import com.chrittershomelab.aquarium.ui.theme.AquaTrackThemeTokens
import com.chrittershomelab.aquarium.ui.viewmodel.CalendarSyncUiState
import com.chrittershomelab.aquarium.ui.viewmodel.ReminderUndoAction
import com.chrittershomelab.aquarium.ui.viewmodel.RemindersUiState

@Composable
fun RemindersScreen(
    uiState: RemindersUiState,
    onSelectTank: (Long) -> Unit,
    onAddTankClick: () -> Unit,
    onEditTankClick: (TankEntity) -> Unit,
    onSetShowAllTanks: (Boolean) -> Unit,
    onSaveReminder: (Long, Long, String, ReminderType, Int, Int?, Int, Int, Int?, Int?, Boolean) -> Unit,
    onToggleEnabled: (MaintenanceReminderEntity, Boolean) -> Unit,
    onDeleteReminder: (MaintenanceReminderEntity) -> Unit,
    onMarkComplete: (MaintenanceReminderEntity, String) -> Unit,
    onSnoozeReminder: (MaintenanceReminderEntity) -> Unit,
    onUndoCompletion: (ReminderUndoAction) -> Unit,
    onSetCalendarSyncEnabled: (Boolean) -> Unit,
    onSelectTargetCalendar: (Long) -> Unit,
    onRefreshCalendars: () -> Unit,
    onConsumeSnackbar: (Long) -> Unit,
    contentPadding: PaddingValues
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasNotifPermission by remember {
        mutableStateOf(ReminderNotificationHelper.hasNotificationPermission(context))
    }
    var permissionRequestedOnce by remember { mutableStateOf(false) }

    var hasCalendarPermission by remember {
        mutableStateOf(CalendarSyncManager.hasCalendarPermissions(context))
    }
    var calendarPermissionRequestedOnce by remember { mutableStateOf(false) }
    var calendarPermissionDenied by remember { mutableStateOf(false) }
    var pendingEnableCalendarSync by remember { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        permissionRequestedOnce = true
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = CalendarSyncManager.REQUIRED_PERMISSIONS.all { results[it] == true }
        hasCalendarPermission = granted
        calendarPermissionRequestedOnce = true
        calendarPermissionDenied = !granted
        if (granted) {
            if (pendingEnableCalendarSync) {
                pendingEnableCalendarSync = false
                onSetCalendarSyncEnabled(true)
            } else {
                onRefreshCalendars()
            }
        } else {
            pendingEnableCalendarSync = false
            onSetCalendarSyncEnabled(false)
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPermission = ReminderNotificationHelper.hasNotificationPermission(context)
                val nowHasCalendar = CalendarSyncManager.hasCalendarPermissions(context)
                val gainedCalendar = nowHasCalendar && !hasCalendarPermission
                hasCalendarPermission = nowHasCalendar
                if (nowHasCalendar) {
                    calendarPermissionDenied = false
                    if (gainedCalendar) {
                        if (pendingEnableCalendarSync) {
                            pendingEnableCalendarSync = false
                            onSetCalendarSyncEnabled(true)
                        } else {
                            onRefreshCalendars()
                        }
                    } else if (uiState.calendarSync.enabled && uiState.calendarSync.availableCalendars.isEmpty()) {
                        onRefreshCalendars()
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showEditorForReminder by remember { mutableStateOf<MaintenanceReminderEntity?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var completeTarget by remember { mutableStateOf<MaintenanceReminderEntity?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    LaunchedEffect(uiState.snackbar?.id) {
        val current = uiState.snackbar
        if (current != null) {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = current.message,
                actionLabel = if (current.undoAction != null) "Undo" else null,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed && current.undoAction != null) {
                onUndoCompletion(current.undoAction)
            }
            onConsumeSnackbar(current.id)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Pinned opaque top header so scrolled cards never bleed under status bar icons
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = contentPadding.calculateTopPadding())
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Maintenance Reminders", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            text = "WorkManager offline schedules • log completion to advance due date",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (uiState.selectedTank != null) {
                        Button(onClick = { showCreateDialog = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New")
                        }
                    }
                }
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .aquaVerticalScrollbar(
                    listState = listState,
                    topInset = 8.dp,
                    bottomInset = contentPadding.calculateBottomPadding() + 8.dp
                )
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = contentPadding.calculateBottomPadding() + 20.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                item {
                    val activity = context as? Activity
                    val showRationale = activity?.let {
                        ActivityCompat.shouldShowRequestPermissionRationale(
                            it,
                            Manifest.permission.POST_NOTIFICATIONS
                        )
                    } ?: false
                    NotificationPermissionCard(
                        permanentlyDeniedLikely = permissionRequestedOnce && !showRationale,
                        onRequestPermission = {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        },
                        onOpenSettings = { openAppNotificationSettings(context) }
                    )
                }
            }

            item {
                val activity = context as? Activity
                val showCalendarRationale = activity?.let { act ->
                    CalendarSyncManager.REQUIRED_PERMISSIONS.any { perm ->
                        ActivityCompat.shouldShowRequestPermissionRationale(act, perm)
                    }
                } ?: false
                CalendarSyncCard(
                    state = uiState.calendarSync,
                    hasPermission = hasCalendarPermission,
                    permissionDenied = calendarPermissionDenied,
                    permanentlyDeniedLikely = calendarPermissionRequestedOnce && !showCalendarRationale,
                    onToggleEnabled = { enable ->
                        if (enable) {
                            if (hasCalendarPermission) {
                                calendarPermissionDenied = false
                                onSetCalendarSyncEnabled(true)
                            } else {
                                pendingEnableCalendarSync = true
                                calendarPermissionLauncher.launch(CalendarSyncManager.REQUIRED_PERMISSIONS)
                            }
                        } else {
                            pendingEnableCalendarSync = false
                            onSetCalendarSyncEnabled(false)
                        }
                    },
                    onRequestPermission = {
                        pendingEnableCalendarSync = true
                        calendarPermissionLauncher.launch(CalendarSyncManager.REQUIRED_PERMISSIONS)
                    },
                    onOpenSettings = { openAppDetailsSettings(context) },
                    onSelectCalendar = onSelectTargetCalendar,
                    onRefreshCalendars = onRefreshCalendars
                )
            }

            item {
                TankSelectorBar(
                    tanks = uiState.tanks,
                    selectedTank = uiState.selectedTank,
                    onSelectTank = onSelectTank,
                    onAddTankClick = onAddTankClick,
                    onEditTankClick = onEditTankClick
                )
            }

            if (uiState.tanks.isEmpty()) {
                item {
                    EmptyTankPlaceholder(onCreateTankClick = onAddTankClick)
                }
                return@LazyColumn
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !uiState.showAllTanks,
                        onClick = { onSetShowAllTanks(false) },
                        label = { Text(uiState.selectedTank?.name ?: "Selected Tank") }
                    )
                    FilterChip(
                        selected = uiState.showAllTanks,
                        onClick = { onSetShowAllTanks(true) },
                        label = { Text("All Tanks") }
                    )
                }
            }

            if (uiState.reminders.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = "No maintenance schedules configured yet. Tap \"New\" to schedule recurring care.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(uiState.reminders, key = { "reminder_${it.id}" }) { reminder ->
                    ReminderItemCard(
                        reminder = reminder,
                        tankName = uiState.tankNamesById[reminder.tankId] ?: "Aquarium",
                        showTankName = uiState.showAllTanks,
                        onToggleEnabled = { onToggleEnabled(reminder, it) },
                        onMarkCompleteQuick = { onMarkComplete(reminder, "") },
                        onMarkCompleteWithNote = { completeTarget = reminder },
                        onSnoozeOneDay = { onSnoozeReminder(reminder) },
                        onEdit = { showEditorForReminder = reminder },
                        onDelete = { onDeleteReminder(reminder) }
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text("Completed Maintenance Log", style = MaterialTheme.typography.titleMedium)
                }
            }

            if (uiState.completionLogs.isEmpty()) {
                item {
                    Text(
                        text = "Completed tasks are logged here with timestamps.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(uiState.completionLogs, key = { "log_${it.id}" }) { log ->
                    MaintenanceHistoryCard(
                        log = log,
                        tankName = uiState.tankNamesById[log.tankId] ?: "Aquarium"
                    )
                }
            }
        }

        AquaScrollDownIndicator(
            listState = listState,
            bottomPadding = contentPadding.calculateBottomPadding()
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = contentPadding.calculateBottomPadding() + 8.dp)
        )
        }
    }

    if (showCreateDialog) {
        val defaultTankId = uiState.selectedTank?.id ?: uiState.tanks.firstOrNull()?.id
        if (defaultTankId != null) {
            ReminderEditorDialog(
                initialReminder = null,
                tanks = uiState.tanks,
                defaultTankId = defaultTankId,
                onDismiss = { showCreateDialog = false },
                onSave = { tankId, title, type, intervalDays, dueInDays, reminderHour, reminderMinute, wcMin, wcMax, adjustNo3 ->
                    onSaveReminder(0L, tankId, title, type, intervalDays, dueInDays, reminderHour, reminderMinute, wcMin, wcMax, adjustNo3)
                    showCreateDialog = false
                }
            )
        }
    }

    showEditorForReminder?.let { existing ->
        ReminderEditorDialog(
            initialReminder = existing,
            tanks = uiState.tanks,
            defaultTankId = existing.tankId,
            onDismiss = { showEditorForReminder = null },
            onSave = { tankId, title, type, intervalDays, dueInDays, reminderHour, reminderMinute, wcMin, wcMax, adjustNo3 ->
                onSaveReminder(existing.id, tankId, title, type, intervalDays, dueInDays, reminderHour, reminderMinute, wcMin, wcMax, adjustNo3)
                showEditorForReminder = null
            }
        )
    }

    completeTarget?.let { reminder ->
        CompleteWithNoteDialog(
            reminder = reminder,
            onDismiss = { completeTarget = null },
            onConfirm = { notes ->
                onMarkComplete(reminder, notes)
                completeTarget = null
            }
        )
    }
}

@Composable
private fun NotificationPermissionCard(
    permanentlyDeniedLikely: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val statuses = AquaTrackThemeTokens.statusColors
    Card(
        colors = CardDefaults.cardColors(containerColor = statuses.caution.container.copy(alpha = 0.6f)),
        border = BorderStroke(1.dp, statuses.caution.accent.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsOff,
                    contentDescription = null,
                    tint = statuses.caution.accent
                )
                Text(
                    text = "Local Maintenance Alerts Disabled",
                    style = MaterialTheme.typography.titleSmall,
                    color = statuses.caution.content
                )
            }
            Text(
                text = "Allow notifications so AquaTrack's offline WorkManager reminders can alert you when water changes or dosing are due.",
                style = MaterialTheme.typography.bodySmall,
                color = statuses.caution.content.copy(alpha = 0.9f)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!permanentlyDeniedLikely) {
                    Button(onClick = onRequestPermission) {
                        Text("Allow Notifications", maxLines = 1)
                    }
                }
                OutlinedButton(onClick = onOpenSettings) {
                    Text("Notification Settings", maxLines = 1)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalendarSyncCard(
    state: CalendarSyncUiState,
    hasPermission: Boolean,
    permissionDenied: Boolean,
    permanentlyDeniedLikely: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectCalendar: (Long) -> Unit,
    onRefreshCalendars: () -> Unit
) {
    val statuses = AquaTrackThemeTokens.statusColors
    var dropdownExpanded by remember { mutableStateOf(false) }
    val selectedCalendar = state.availableCalendars.firstOrNull { it.id == state.targetCalendarId }
    val showPermissionWarning = permissionDenied || (state.enabled && !hasPermission)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(
            1.dp,
            if (showPermissionWarning) {
                statuses.caution.accent.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        tint = if (state.enabled && hasPermission) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text("Calendar Sync", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Sync tasks to Samsung / Google Calendar",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = state.enabled && hasPermission,
                    onCheckedChange = onToggleEnabled
                )
            }

            if (showPermissionWarning) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = statuses.caution.container.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, statuses.caution.accent.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = statuses.caution.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Calendar permission is required to sync reminders to your device calendar.",
                                style = MaterialTheme.typography.bodySmall,
                                color = statuses.caution.content
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!permanentlyDeniedLikely) {
                                Button(
                                    onClick = onRequestPermission,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text("Grant Access")
                                }
                            }
                            OutlinedButton(
                                onClick = onOpenSettings,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("App Settings")
                            }
                        }
                    }
                }
            } else if (state.enabled && hasPermission) {
                when {
                    state.isLoadingCalendars -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = "Loading writable calendars…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    state.availableCalendars.isEmpty() -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "No writable calendars found on this device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onRefreshCalendars) {
                                Text("Refresh")
                            }
                        }
                    }
                    else -> {
                        ExposedDropdownMenuBox(
                            expanded = dropdownExpanded,
                            onExpandedChange = { dropdownExpanded = it }
                        ) {
                            OutlinedTextField(
                                value = selectedCalendar?.displayName ?: "Select target calendar",
                                onValueChange = {},
                                readOnly = true,
                                singleLine = true,
                                label = { Text("Target calendar") },
                                leadingIcon = selectedCalendar?.let { cal ->
                                    {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(Color(cal.color))
                                        )
                                    }
                                },
                                supportingText = selectedCalendar?.accountName?.takeIf { it.isNotBlank() }?.let { acct ->
                                    { Text(acct, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            )
                            ExposedDropdownMenu(
                                expanded = dropdownExpanded,
                                onDismissRequest = { dropdownExpanded = false }
                            ) {
                                state.availableCalendars.forEach { calendar ->
                                    DropdownMenuItem(
                                        text = {
                                            CalendarOptionRow(calendar = calendar)
                                        },
                                        onClick = {
                                            dropdownExpanded = false
                                            onSelectCalendar(calendar.id)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarOptionRow(calendar: DeviceCalendar) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(Color(calendar.color))
        )
        Column {
            Text(
                text = calendar.displayName,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (calendar.accountName.isNotBlank()) {
                Text(
                    text = calendar.accountName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderItemCard(
    reminder: MaintenanceReminderEntity,
    tankName: String,
    showTankName: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onMarkCompleteQuick: () -> Unit,
    onMarkCompleteWithNote: () -> Unit,
    onSnoozeOneDay: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val statuses = AquaTrackThemeTokens.statusColors
    val now = System.currentTimeMillis()
    val isOverdue = reminder.enabled && reminder.nextDueMillis <= now
    val isDueSoon = reminder.enabled && !isOverdue && (reminder.nextDueMillis - now) <= 86_400_000L

    val badgePalette = when {
        !reminder.enabled -> statuses.neutral
        isOverdue -> statuses.danger
        isDueSoon -> statuses.caution
        else -> statuses.optimal
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(
            1.dp,
            if (isOverdue) statuses.danger.accent.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = badgePalette.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(reminder.title, style = MaterialTheme.typography.titleMedium)
                    }
                    val tankPrefix = if (showTankName) "$tankName • " else ""
                    val wcSuffix = if (reminder.type == ReminderType.WATER_CHANGE) {
                        val rangeLabel = WaterChangeVolumeRange.resolve(reminder).format()
                        val adjustTag = if (reminder.adjustForNitrates) " (${WaterChemistryLabels.NITRATE}-scaled)" else ""
                        " • $rangeLabel WC$adjustTag"
                    } else {
                        ""
                    }
                    Text(
                        text = "$tankPrefix${reminder.type.displayName} • Every ${reminder.intervalDays}d$wcSuffix",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = reminder.enabled,
                    onCheckedChange = onToggleEnabled
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusBadge(
                    text = if (reminder.enabled) formatRelativeDue(reminder.nextDueMillis, now) else "Paused",
                    palette = badgePalette
                )
                Text(
                    text = "Next: ${formatShortDateTime(reminder.nextDueMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = onMarkCompleteQuick,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Complete")
                    }
                    OutlinedButton(
                        onClick = onSnoozeOneDay,
                        enabled = reminder.enabled,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.Snooze, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("+1d")
                    }
                    TextButton(
                        onClick = onMarkCompleteWithNote,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text("+ Note")
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit reminder", modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete reminder", modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MaintenanceHistoryCard(
    log: MaintenanceLogEntity,
    tankName: String
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(log.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                Text(
                    text = formatShortDateTime(log.completedAtMillis),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = "$tankName • ${log.type.displayName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (log.notes.isNotBlank()) {
                Text(
                    text = log.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderEditorDialog(
    initialReminder: MaintenanceReminderEntity?,
    tanks: List<TankEntity>,
    defaultTankId: Long,
    onDismiss: () -> Unit,
    onSave: (Long, String, ReminderType, Int, Int?, Int, Int, Int?, Int?, Boolean) -> Unit
) {
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)

    var selectedTankId by remember(initialReminder) { mutableLongStateOf(initialReminder?.tankId ?: defaultTankId) }
    var title by remember(initialReminder) { mutableStateOf(initialReminder?.title ?: "") }
    var type by remember(initialReminder) { mutableStateOf(initialReminder?.type ?: ReminderType.WATER_CHANGE) }
    var intervalText by remember(initialReminder) {
        mutableStateOf((initialReminder?.intervalDays ?: 7).toString())
    }
    var dueInDaysText by remember(initialReminder) {
        mutableStateOf(
            if (initialReminder == null) "7" else ""
        )
    }
    var reminderHour by remember(initialReminder) {
        mutableIntStateOf(initialReminder?.reminderHour ?: ReminderScheduleCalculator.DEFAULT_REMINDER_HOUR)
    }
    var reminderMinute by remember(initialReminder) {
        mutableIntStateOf(initialReminder?.reminderMinute ?: ReminderScheduleCalculator.DEFAULT_REMINDER_MINUTE)
    }
    var waterChangePercentText by remember(initialReminder) {
        mutableStateOf(
            WaterChangeVolumeRange.formatForEditor(
                initialReminder?.waterChangeMinPercent,
                initialReminder?.waterChangeMaxPercent
            )
        )
    }
    var adjustForNitrates by remember(initialReminder) {
        mutableStateOf(initialReminder?.adjustForNitrates ?: false)
    }
    var showTimePicker by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val formattedTime = ReminderScheduleCalculator.formatTimeOfDay(
        hour = reminderHour,
        minute = reminderMinute,
        is24Hour = is24Hour
    )
    val isDueTodayPassed = dueInDaysText.trim().toIntOrNull() == 0 &&
        ReminderScheduleCalculator.isTimePassedToday(reminderHour, reminderMinute)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialReminder == null) "New Maintenance Reminder" else "Edit Reminder") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Task Title") },
                    placeholder = { Text("e.g. 30% Water Change") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Tank", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tanks.forEach { tank ->
                        FilterChip(
                            selected = selectedTankId == tank.id,
                            onClick = { selectedTankId = tank.id },
                            label = { Text(tank.name) }
                        )
                    }
                }

                Text("Type", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ReminderType.entries.forEach { option ->
                        FilterChip(
                            selected = type == option,
                            onClick = { type = option },
                            label = { Text(option.displayName) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = intervalText,
                        onValueChange = { intervalText = it },
                        label = {
                            Text(
                                text = "Repeat (days)",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dueInDaysText,
                        onValueChange = { dueInDaysText = it },
                        label = {
                            Text(
                                text = "Due in (days)",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        placeholder = { Text("Keep") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Surface(
                    onClick = { showTimePicker = true },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = "Reminder Time",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formattedTime,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Text(
                            text = "Change",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (type == ReminderType.WATER_CHANGE) {
                    OutlinedTextField(
                        value = waterChangePercentText,
                        onValueChange = { waterChangePercentText = it },
                        label = { Text("Target Water Change %") },
                        placeholder = { Text(WaterChangeVolumeRange.DEFAULT_RANGE_LABEL) },
                        supportingText = {
                            Text("Single value (e.g. 40%) or range (e.g. 35–45%). Blank defaults to 35–45%.")
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            ) {
                                Text(
                                    text = "Adjust volume based on nitrates",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Uses the upper end of the range when checking overstocking coverage.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = adjustForNitrates,
                                onCheckedChange = { adjustForNitrates = it }
                            )
                        }
                    }
                }

                if (isDueTodayPassed) {
                    Text(
                        text = "$formattedTime has already passed today — will schedule for tomorrow at $formattedTime.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AquaTrackThemeTokens.statusColors.caution.accent
                    )
                }

                errorText?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val interval = intervalText.toIntOrNull()
                    val dueIn = if (dueInDaysText.isBlank()) null else dueInDaysText.toIntOrNull()
                    val wcRange = if (type == ReminderType.WATER_CHANGE) {
                        WaterChangeVolumeRange.parse(waterChangePercentText)
                    } else {
                        null
                    }
                    when {
                        title.isBlank() || interval == null || interval <= 0 ||
                            (dueInDaysText.isNotBlank() && (dueIn == null || dueIn < 0)) -> {
                            errorText = "Enter a task title and positive day interval."
                        }
                        type == ReminderType.WATER_CHANGE && wcRange == null -> {
                            errorText = "Enter a valid water change % (1–100) or range like 35–45%."
                        }
                        else -> {
                            onSave(
                                selectedTankId,
                                title,
                                type,
                                interval,
                                dueIn,
                                reminderHour,
                                reminderMinute,
                                if (type == ReminderType.WATER_CHANGE) wcRange?.minPercent else null,
                                if (type == ReminderType.WATER_CHANGE) wcRange?.maxPercent else null,
                                if (type == ReminderType.WATER_CHANGE) adjustForNitrates else false
                            )
                        }
                    }
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showTimePicker) {
        ReminderTimePickerDialog(
            initialHour = reminderHour,
            initialMinute = reminderMinute,
            is24Hour = is24Hour,
            onDismiss = { showTimePicker = false },
            onConfirm = { hour, minute ->
                reminderHour = hour
                reminderMinute = minute
                showTimePicker = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    is24Hour: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit
) {
    val timePickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = is24Hour
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Reminder Time") },
        text = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                TimePicker(state = timePickerState)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(timePickerState.hour, timePickerState.minute) }) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun CompleteWithNoteDialog(
    reminder: MaintenanceReminderEntity,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var notes by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Complete \"${reminder.title}\"") },
        text = {
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Completion note (optional)") },
                placeholder = { Text("e.g. Vacuumed substrate & dosed Prime") },
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(notes) }) {
                Text("Log & Advance")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
    context.startActivity(intent)
}

private fun openAppDetailsSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
    }
    context.startActivity(intent)
}
