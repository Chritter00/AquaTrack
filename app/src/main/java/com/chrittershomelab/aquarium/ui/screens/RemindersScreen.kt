package com.chrittershomelab.aquarium.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import com.chrittershomelab.aquarium.reminders.ReminderNotificationHelper
import com.chrittershomelab.aquarium.reminders.ReminderScheduleCalculator
import com.chrittershomelab.aquarium.ui.components.EmptyTankPlaceholder
import com.chrittershomelab.aquarium.ui.components.StatusBadge
import com.chrittershomelab.aquarium.domain.WaterChangeMethod
import com.chrittershomelab.aquarium.ui.components.WaterChangeFormBottomSheet
import java.util.Locale
import com.chrittershomelab.aquarium.ui.components.AquaScrollDownIndicator
import com.chrittershomelab.aquarium.ui.components.aquaVerticalScrollbar
import com.chrittershomelab.aquarium.ui.components.formatRelativeDue
import com.chrittershomelab.aquarium.ui.components.formatShortDateTime
import com.chrittershomelab.aquarium.ui.theme.AquaTrackThemeTokens
import com.chrittershomelab.aquarium.ui.viewmodel.ReminderSaveParams
import com.chrittershomelab.aquarium.ui.viewmodel.ReminderUndoAction
import com.chrittershomelab.aquarium.ui.viewmodel.RemindersUiState
import java.time.format.TextStyle

@Composable
fun RemindersScreen(
    uiState: RemindersUiState,
    onAddTankClick: () -> Unit,
    onSetShowAllTanks: (Boolean) -> Unit,
    onSaveReminder: (ReminderSaveParams) -> Unit,
    onToggleEnabled: (MaintenanceReminderEntity, Boolean) -> Unit,
    onDeleteReminder: (MaintenanceReminderEntity) -> Unit,
    onMarkComplete: (MaintenanceReminderEntity, String) -> Unit,
    onCompleteWaterChangeReminder: (
        reminder: MaintenanceReminderEntity,
        timestamp: Long,
        percentChanged: Int,
        gallonsChanged: Double,
        additives: String,
        notes: String
    ) -> Unit = { reminder, _, percent, gallons, additives, notes ->
        val note = buildString {
            append("$percent% (${String.format(Locale.US, "%.1f", gallons)} gal)")
            if (additives.isNotBlank()) append(" • Additives: $additives")
            if (notes.isNotBlank()) append(" • $notes")
        }
        onMarkComplete(reminder, note)
    },
    getLastWaterChangeAdditives: (tankId: Long) -> String = { "" },
    onSnoozeReminder: (MaintenanceReminderEntity) -> Unit,
    onUndoCompletion: (ReminderUndoAction) -> Unit,
    onStartGuide: (MaintenanceReminderEntity) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onDismissCalendarSyncNotice: () -> Unit = {},
    onConsumeSnackbar: (Long) -> Unit,
    contentPadding: PaddingValues,
    waterChangeMethod: WaterChangeMethod = WaterChangeMethod.BUCKETS
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasNotifPermission by remember {
        mutableStateOf(ReminderNotificationHelper.hasNotificationPermission(context))
    }
    var permissionRequestedOnce by remember { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        permissionRequestedOnce = true
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPermission = ReminderNotificationHelper.hasNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showEditorForReminder by remember { mutableStateOf<MaintenanceReminderEntity?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var completeTarget by remember { mutableStateOf<MaintenanceReminderEntity?>(null) }
    var waterChangeReminderTarget by remember { mutableStateOf<MaintenanceReminderEntity?>(null) }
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

            if (uiState.isLoading) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                return@LazyColumn
            }

            if (uiState.tanks.isEmpty()) {
                item {
                    EmptyTankPlaceholder(onCreateTankClick = onAddTankClick)
                }
                return@LazyColumn
            }

            if (uiState.tanks.size > 1) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = !uiState.showAllTanks,
                            onClick = { onSetShowAllTanks(false) },
                            label = {
                                Text(
                                    text = uiState.selectedTank?.name ?: "Selected Tank",
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        )
                        FilterChip(
                            selected = uiState.showAllTanks,
                            onClick = { onSetShowAllTanks(true) },
                            label = {
                                Text(
                                    text = "All Tanks",
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        )
                    }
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
                        onMarkCompleteQuick = {
                            if (reminder.type == ReminderType.WATER_CHANGE) {
                                waterChangeReminderTarget = reminder
                            } else {
                                onMarkComplete(reminder, "")
                            }
                        },
                        onMarkCompleteWithNote = {
                            if (reminder.type == ReminderType.WATER_CHANGE) {
                                waterChangeReminderTarget = reminder
                            } else {
                                completeTarget = reminder
                            }
                        },
                        onSnoozeOneDay = { onSnoozeReminder(reminder) },
                        showGuideButton = !uiState.isExperiencedKeeper,
                        onStartGuide = { onStartGuide(reminder) },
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
                onSave = { params ->
                    onSaveReminder(params.copy(id = 0L))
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
            onSave = { params ->
                onSaveReminder(params.copy(id = existing.id))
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

    waterChangeReminderTarget?.let { reminder ->
        val reminderTank = uiState.tanks.firstOrNull { it.id == reminder.tankId }
        val prefillPercent = WaterChangeVolumeRange.resolveTargetPercent(reminder)
        WaterChangeFormBottomSheet(
            tankGallons = reminderTank?.gallons ?: 0.0,
            editingChange = null,
            initialPercent = prefillPercent,
            initialAdditives = "",
            waterChangeMethod = waterChangeMethod,
            title = "Log Water Change",
            subtitle = "Completes \"${reminder.title}\" • ${reminderTank?.name ?: "Aquarium"}",
            saveButtonLabel = "Save & Complete",
            onDismiss = { waterChangeReminderTarget = null },
            onSave = { timestamp, percentChanged, gallonsChanged, additives, notes, _ ->
                onCompleteWaterChangeReminder(
                    reminder,
                    timestamp,
                    percentChanged,
                    gallonsChanged,
                    additives,
                    notes
                )
                waterChangeReminderTarget = null
            }
        )
        if (!uiState.hasSeenCalendarSyncNotice) {
        val dismissWithToast = {
            onDismissCalendarSyncNotice()
            Toast.makeText(
                context,
                "You can enable Calendar Sync anytime in Settings.",
                Toast.LENGTH_SHORT
            ).show()
        }
        AlertDialog(
            onDismissRequest = dismissWithToast,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Calendar Sync available") },
            text = {
                Text(
                    text = "You can enable Calendar Sync in Settings to sync maintenance tasks to Samsung / Google Calendar.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDismissCalendarSyncNotice()
                        onOpenSettings()
                    }
                ) {
                    Text("Open Settings")
                }
            },
            dismissButton = {
                TextButton(onClick = dismissWithToast) {
                    Text("Dismiss")
                }
            }
        )
    }
}
    if (!uiState.hasSeenCalendarSyncNotice) {
        val dismissWithToast = {
            onDismissCalendarSyncNotice()
            Toast.makeText(
                context,
                "You can enable Calendar Sync anytime in Settings.",
                Toast.LENGTH_SHORT
            ).show()
        }
        AlertDialog(
            onDismissRequest = dismissWithToast,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Calendar Sync available") },
            text = {
                Text(
                    text = "You can enable Calendar Sync in Settings to sync maintenance tasks to Samsung / Google Calendar.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDismissCalendarSyncNotice()
                        onOpenSettings()
                    }
                ) {
                    Text("Open Settings")
                }
            },
            dismissButton = {
                TextButton(onClick = dismissWithToast) {
                    Text("Dismiss")
                }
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

@Composable
private fun ReminderItemCard(
    reminder: MaintenanceReminderEntity,
    tankName: String,
    showTankName: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onMarkCompleteQuick: () -> Unit,
    onMarkCompleteWithNote: () -> Unit,
    onSnoozeOneDay: () -> Unit,
    showGuideButton: Boolean,
    onStartGuide: () -> Unit,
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
                    val repeatSummary = ReminderScheduleCalculator.formatRepeatSummary(
                        isRepeating = reminder.isRepeating,
                        repeatInterval = reminder.repeatInterval,
                        repeatUnit = reminder.repeatUnit,
                        repeatDayOfWeek = reminder.repeatDayOfWeek,
                        intervalDays = reminder.intervalDays
                    )
                    Text(
                        text = "$tankPrefix${reminder.type.displayName} • $repeatSummary$wcSuffix",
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
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = onMarkCompleteQuick,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Complete",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    OutlinedButton(
                        onClick = onSnoozeOneDay,
                        enabled = reminder.enabled,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.Snooze, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "+1d",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    TextButton(
                        onClick = onMarkCompleteWithNote,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "+ Note",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Spacer(Modifier.weight(1f))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit reminder", modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete reminder", modifier = Modifier.size(20.dp))
                    }
                }
            }

            if (showGuideButton && (reminder.type == ReminderType.WATER_CHANGE || reminder.type == ReminderType.WATER_TEST)) {
                Button(
                    onClick = onStartGuide,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "Start Guide",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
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
    onSave: (ReminderSaveParams) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val is24Hour = DateFormat.is24HourFormat(context)

    val initialHour = initialReminder?.reminderHour ?: ReminderScheduleCalculator.DEFAULT_REMINDER_HOUR
    val initialMinute = initialReminder?.reminderMinute ?: ReminderScheduleCalculator.DEFAULT_REMINDER_MINUTE
    val initialStartDate = initialReminder?.startDateMillis
        ?: initialReminder?.nextDueMillis
        ?: ReminderScheduleCalculator.computeNextDueMillis(
            dueInDays = 0,
            reminderHour = initialHour,
            reminderMinute = initialMinute
        )
    val inferredInitial = remember(initialReminder) {
        if (initialReminder != null) {
            Triple(
                initialReminder.isRepeating && initialReminder.intervalDays > 0,
                initialReminder.repeatInterval.coerceAtLeast(1),
                ReminderScheduleCalculator.normalizeRepeatUnit(initialReminder.repeatUnit)
            )
        } else {
            Triple(true, 1, ReminderScheduleCalculator.REPEAT_UNIT_WEEKS)
        }
    }

    var selectedTankId by remember(initialReminder) { mutableLongStateOf(initialReminder?.tankId ?: defaultTankId) }
    var title by remember(initialReminder) { mutableStateOf(initialReminder?.title ?: "") }
    var type by remember(initialReminder) { mutableStateOf(initialReminder?.type ?: ReminderType.WATER_CHANGE) }
    var isRepeating by remember(initialReminder) { mutableStateOf(inferredInitial.first) }
    var repeatIntervalText by remember(initialReminder) { mutableStateOf(inferredInitial.second.toString()) }
    var repeatUnit by remember(initialReminder) { mutableStateOf(inferredInitial.third) }
    var startDateMillis by remember(initialReminder) { mutableLongStateOf(initialStartDate) }
    var repeatDayOfWeek by remember(initialReminder) {
        mutableIntStateOf(
            initialReminder?.repeatDayOfWeek?.takeIf { it in 1..7 }
                ?: ReminderScheduleCalculator.extractDayOfWeekIso(initialStartDate)
        )
    }
    var dueInDaysText by remember(initialReminder) {
        mutableStateOf("")
    }
    var reminderHour by remember(initialReminder) {
        mutableIntStateOf(initialHour)
    }
    var reminderMinute by remember(initialReminder) {
        mutableIntStateOf(initialMinute)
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
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val parsedRepeatInterval = repeatIntervalText.trim().toIntOrNull()?.coerceAtLeast(1) ?: 1
    val repeatSummary = ReminderScheduleCalculator.formatRepeatSummary(
        isRepeating = isRepeating,
        repeatInterval = parsedRepeatInterval,
        repeatUnit = repeatUnit,
        repeatDayOfWeek = if (repeatUnit == ReminderScheduleCalculator.REPEAT_UNIT_WEEKS) repeatDayOfWeek else null
    )
    val formattedStartDate = ReminderScheduleCalculator.formatDate(startDateMillis)
    val formattedTime = ReminderScheduleCalculator.formatTimeOfDay(
        hour = reminderHour,
        minute = reminderMinute,
        is24Hour = is24Hour
    )
    val isDueTodayPassed = dueInDaysText.trim().toIntOrNull() == 0 &&
        ReminderScheduleCalculator.isTimePassedToday(reminderHour, reminderMinute)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            decorFitsSystemWindows = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .wrapContentHeight()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp)
                ) {
                    Text(
                        text = if (initialReminder == null) "New Maintenance Reminder" else "Edit Reminder",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Task Title (optional)") },
                            placeholder = { Text("Optional (defaults to ${type.displayName})") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text("Tank", style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            tanks.forEach { tank ->
                                FilterChip(
                                    selected = selectedTankId == tank.id,
                                    onClick = { selectedTankId = tank.id },
                                    label = { Text(tank.name) },
                                    modifier = Modifier.wrapContentHeight()
                                )
                            }
                        }

                        Text("Type", style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ReminderType.entries.forEach { option ->
                                FilterChip(
                                    selected = type == option,
                                    onClick = { type = option },
                                    label = { Text(option.displayName) },
                                    modifier = Modifier.wrapContentHeight()
                                )
                            }
                        }

                        Text("Repeat", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !isRepeating,
                                onClick = { isRepeating = false },
                                label = {
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("One-time")
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = isRepeating,
                                onClick = {
                                    isRepeating = true
                                    if (repeatUnit == ReminderScheduleCalculator.REPEAT_UNIT_WEEKS && repeatDayOfWeek !in 1..7) {
                                        repeatDayOfWeek = ReminderScheduleCalculator.extractDayOfWeekIso(startDateMillis)
                                    }
                                },
                                label = {
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Repeating")
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.wrapContentHeight()
                        ) {
                            Text(
                                text = repeatSummary,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }

                        if (isRepeating) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = repeatIntervalText,
                                    onValueChange = { value ->
                                        if (value.all { it.isDigit() } && value.length <= 3) {
                                            repeatIntervalText = value
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = "Every",
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.width(92.dp)
                                )
                                FilterChip(
                                    selected = repeatUnit == ReminderScheduleCalculator.REPEAT_UNIT_DAYS,
                                    onClick = { repeatUnit = ReminderScheduleCalculator.REPEAT_UNIT_DAYS },
                                    label = { Text(if (parsedRepeatInterval == 1) "day" else "days") },
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = repeatUnit == ReminderScheduleCalculator.REPEAT_UNIT_WEEKS,
                                    onClick = {
                                        repeatUnit = ReminderScheduleCalculator.REPEAT_UNIT_WEEKS
                                        if (repeatDayOfWeek !in 1..7) {
                                            repeatDayOfWeek = ReminderScheduleCalculator.extractDayOfWeekIso(startDateMillis)
                                        }
                                    },
                                    label = { Text(if (parsedRepeatInterval == 1) "week" else "weeks") },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            if (repeatUnit == ReminderScheduleCalculator.REPEAT_UNIT_WEEKS) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ReminderScheduleCalculator.WEEKDAY_OPTIONS.forEach { day ->
                                        val isSelected = repeatDayOfWeek == day.value
                                        val shortLabel = day.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = { repeatDayOfWeek = day.value },
                                            label = {
                                                Text(
                                                    text = shortLabel,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            },
                                            modifier = Modifier.wrapContentHeight()
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = dueInDaysText,
                            onValueChange = { value ->
                                dueInDaysText = value
                                val parsed = value.trim().toIntOrNull()
                                if (parsed != null && parsed >= 0) {
                                    val updatedMillis = ReminderScheduleCalculator.computeNextDueMillis(
                                        dueInDays = parsed,
                                        reminderHour = reminderHour,
                                        reminderMinute = reminderMinute
                                    )
                                    startDateMillis = updatedMillis
                                    if (isRepeating && repeatUnit == ReminderScheduleCalculator.REPEAT_UNIT_WEEKS) {
                                        repeatDayOfWeek = ReminderScheduleCalculator.extractDayOfWeekIso(updatedMillis)
                                    }
                                }
                            },
                            label = {
                                Text(
                                    text = "Due in (days)",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            placeholder = { Text("Optional — or pick date below") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                Surface(
                    onClick = { showDatePicker = true },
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
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = if (isRepeating) "Start Date" else "Due Date",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formattedStartDate,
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

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 24.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onDismiss) { Text("Cancel") }
                        Spacer(modifier = Modifier.width(8.dp))
                        TextButton(
                            onClick = {
                                val resolvedTitle = title.trim().ifEmpty { type.displayName }
                                val parsedInterval = repeatIntervalText.trim().toIntOrNull()
                                val dueIn = if (dueInDaysText.isBlank()) null else dueInDaysText.toIntOrNull()
                                val wcRange = if (type == ReminderType.WATER_CHANGE) {
                                    WaterChangeVolumeRange.parse(waterChangePercentText)
                                } else {
                                    null
                                }
                                when {
                                    isRepeating && (parsedInterval == null || parsedInterval <= 0) -> {
                                        errorText = "Enter a positive repeat interval."
                                    }
                                    dueInDaysText.isNotBlank() && (dueIn == null || dueIn < 0) -> {
                                        errorText = "Enter a valid non-negative \"Due in (days)\" value."
                                    }
                                    type == ReminderType.WATER_CHANGE && wcRange == null -> {
                                        errorText = "Enter a valid water change % (1–100) or range like 35–45%."
                                    }
                                    else -> {
                                        val safeRepeatInterval = if (isRepeating) parsedInterval!! else 1
                                        val effectiveDays = ReminderScheduleCalculator.computeEffectiveIntervalDays(
                                            isRepeating = isRepeating,
                                            repeatInterval = safeRepeatInterval,
                                            repeatUnit = repeatUnit
                                        )
                                        val selectedDow = if (isRepeating && repeatUnit == ReminderScheduleCalculator.REPEAT_UNIT_WEEKS) {
                                            repeatDayOfWeek
                                        } else {
                                            null
                                        }
                                        onSave(
                                            ReminderSaveParams(
                                                id = initialReminder?.id ?: 0L,
                                                tankId = selectedTankId,
                                                title = resolvedTitle,
                                                type = type,
                                                intervalDays = effectiveDays,
                                                dueInDays = dueIn,
                                                reminderHour = reminderHour,
                                                reminderMinute = reminderMinute,
                                                waterChangeMinPercent = if (type == ReminderType.WATER_CHANGE) wcRange?.minPercent else null,
                                                waterChangeMaxPercent = if (type == ReminderType.WATER_CHANGE) wcRange?.maxPercent else null,
                                                adjustForNitrates = if (type == ReminderType.WATER_CHANGE) adjustForNitrates else false,
                                                startDateMillis = startDateMillis,
                                                isRepeating = isRepeating,
                                                repeatInterval = safeRepeatInterval,
                                                repeatUnit = repeatUnit,
                                                repeatDayOfWeek = selectedDow
                                            )
                                        )
                                    }
                                }
                            }
                        ) {
                            Text("Save")
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        ReminderStartDatePickerDialog(
            initialDateMillis = startDateMillis,
            reminderHour = reminderHour,
            reminderMinute = reminderMinute,
            onDismiss = { showDatePicker = false },
            onConfirm = { pickedLocalMillis ->
                startDateMillis = pickedLocalMillis
                if (initialReminder == null && repeatUnit == ReminderScheduleCalculator.REPEAT_UNIT_WEEKS) {
                    repeatDayOfWeek = ReminderScheduleCalculator.extractDayOfWeekIso(pickedLocalMillis)
                }
                dueInDaysText = ""
                showDatePicker = false
            }
        )
    }

    if (showTimePicker) {
        ReminderTimePickerDialog(
            initialHour = reminderHour,
            initialMinute = reminderMinute,
            is24Hour = is24Hour,
            onDismiss = { showTimePicker = false },
            onConfirm = { hour, minute ->
                reminderHour = hour
                reminderMinute = minute
                startDateMillis = ReminderScheduleCalculator.computeFromStartDate(
                    startDateMillis = startDateMillis,
                    reminderHour = hour,
                    reminderMinute = minute
                )
                showTimePicker = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderStartDatePickerDialog(
    initialDateMillis: Long,
    reminderHour: Int,
    reminderMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = ReminderScheduleCalculator.localMillisToUtcDateMillis(initialDateMillis)
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val utcMillis = datePickerState.selectedDateMillis ?: return@TextButton
                    val localMillis = ReminderScheduleCalculator.utcDateMillisToLocalMillis(
                        utcDateMillis = utcMillis,
                        reminderHour = reminderHour,
                        reminderMinute = reminderMinute
                    )
                    onConfirm(localMillis)
                }
            ) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    ) {
        DatePicker(state = datePickerState)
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
