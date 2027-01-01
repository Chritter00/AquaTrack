package com.chrittershomelab.aquarium.ui.components

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.chrittershomelab.aquarium.BuildConfig
import com.chrittershomelab.aquarium.R
import com.chrittershomelab.aquarium.data.remote.PhotoPrefetchProgress
import com.chrittershomelab.aquarium.data.sync.DevSyncUiState
import com.chrittershomelab.aquarium.domain.HardnessUnit
import com.chrittershomelab.aquarium.domain.TemperatureUnit
import com.chrittershomelab.aquarium.domain.VolumeUnit
import com.chrittershomelab.aquarium.domain.WaterChangeMethod
import com.chrittershomelab.aquarium.domain.WaterChemistryLabels
import com.chrittershomelab.aquarium.domain.model.ReminderType
import com.chrittershomelab.aquarium.reminders.CalendarSyncManager
import com.chrittershomelab.aquarium.reminders.ConfigurableNotificationStyle
import com.chrittershomelab.aquarium.reminders.DeviceCalendar
import com.chrittershomelab.aquarium.reminders.ReminderNotificationHelper
import com.chrittershomelab.aquarium.ui.theme.AquaTrackThemeTokens
import com.chrittershomelab.aquarium.ui.viewmodel.BackupSettingsUiState
import com.chrittershomelab.aquarium.ui.viewmodel.CalendarSyncUiState
import com.chrittershomelab.aquarium.updater.AppUpdateParser
import com.chrittershomelab.aquarium.updater.AppUpdateUiState
import com.chrittershomelab.aquarium.updater.UpdateDownloadPhase
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupAndSettingsSheet(
    state: BackupSettingsUiState,
    updateState: AppUpdateUiState,
    prefetchProgress: PhotoPrefetchProgress,
    activeTankSummaryProvider: () -> String?,
    onGenerateJson: suspend () -> String,
    onExportToUri: (Uri) -> Unit,
    onImportFromUri: (Uri, Boolean) -> Unit,
    onImportFromJsonText: (String, Boolean) -> Unit,
    onSelectVolumeUnit: (VolumeUnit) -> Unit,
    onSelectTemperatureUnit: (TemperatureUnit) -> Unit,
    onSelectHardnessUnit: (HardnessUnit) -> Unit,
    onSelectWaterChangeMethod: (WaterChangeMethod) -> Unit = {},
    onToggleExperiencedKeeper: (Boolean) -> Unit,
    onSelectWaterChangeNotificationStyle: (ConfigurableNotificationStyle) -> Unit = {},
    onSelectWaterTestNotificationStyle: (ConfigurableNotificationStyle) -> Unit = {},
    onReplayAppTour: () -> Unit,
    onToggleAutoPrefetch: (Boolean) -> Unit,
    onStartPrefetchMissingPhotos: () -> Unit,
    onCancelPrefetch: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onStartUpdateDownload: () -> Unit,
    onCancelUpdateDownload: () -> Unit,
    onToggleAutoUpdateCheck: (Boolean) -> Unit,
    onToggleIncludePrereleases: (Boolean) -> Unit,
    onOpenReleasesPage: () -> Unit,
    onViewChangelog: () -> Unit,
    buildUnknownSourcesIntent: () -> Intent,
    onUnknownSourcesResult: () -> Unit,
    onClearMessages: () -> Unit,
    onDismiss: () -> Unit,
    devSyncState: DevSyncUiState? = null,
    onDevSyncLocalServerUrlChange: (String) -> Unit = {},
    onDevSyncRemoteServerUrlChange: (String) -> Unit = {},
    onDevSyncHomeWifiSsidChange: (String) -> Unit = {},
    onDevSyncUseCurrentWifiSsid: () -> String? = { null },
    onDevSyncApiKeyChange: (String) -> Unit = {},
    onDevSyncTestConnection: () -> Unit = {},
    onDevSyncNow: () -> Unit = {},
    onDevSyncRestoreFromExport: () -> Unit = {},
    calendarSyncState: CalendarSyncUiState = CalendarSyncUiState(),
    onSetCalendarSyncEnabled: (Boolean) -> Unit = {},
    onSelectTargetCalendar: (Long) -> Unit = {},
    onRefreshCalendars: () -> Unit = {},
    moonlightSwitchUnlocked: Boolean = false,
    moonlightModeEnabled: Boolean = false,
    soundEnabled: Boolean = true,
    onUnlockMoonlightSwitch: () -> Unit = {},
    onToggleMoonlightMode: (Boolean) -> Unit = {},
    isAdmin: Boolean = false,
    onOpenAdminTankExplorer: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val statuses = AquaTrackThemeTokens.statusColors

    var hasCalendarPermission by remember {
        mutableStateOf(CalendarSyncManager.hasCalendarPermissions(context))
    }
    var calendarPermissionRequestedOnce by remember { mutableStateOf(false) }
    var calendarPermissionDenied by remember { mutableStateOf(false) }
    var pendingEnableCalendarSync by remember { mutableStateOf(false) }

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
                    } else if (calendarSyncState.enabled && calendarSyncState.availableCalendars.isEmpty()) {
                        onRefreshCalendars()
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            ReminderNotificationHelper.stopPreviewSound()
        }
    }

    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var showPasteJsonDialog by remember { mutableStateOf(false) }
    var showExperiencedKeeperDialog by remember { mutableStateOf(false) }
    var showHardnessInfo by remember { mutableStateOf(false) }
    var pastedJsonText by remember { mutableStateOf("") }
    var localActionFeedback by remember { mutableStateOf<String?>(null) }
    var showDeveloperAudit by remember { mutableStateOf(false) }
    var titleTapCount by remember { mutableStateOf(0) }
    var showUnitsExpanded by remember { mutableStateOf(false) }
    var showNotificationStylesSheet by remember { mutableStateOf(false) }
    var showOtherReminderPreviews by remember { mutableStateOf(false) }
    var showJsonOverflowMenu by remember { mutableStateOf(false) }
    var showUpdateAdvanced by remember { mutableStateOf(false) }
    var showDebugNotificationTester by remember { mutableStateOf(false) }

    val createDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            onExportToUri(uri)
        }
    }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingImportUri = uri
        }
    }

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        onUnknownSourcesResult()
    }

    var pendingTestNotificationType by remember { mutableStateOf<ReminderType?>(null) }
    var pendingTestNotificationStyle by remember { mutableStateOf<ConfigurableNotificationStyle?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pendingType = pendingTestNotificationType
        val pendingStyle = pendingTestNotificationStyle
        pendingTestNotificationType = null
        pendingTestNotificationStyle = null
        if (granted && pendingType != null) {
            ReminderNotificationHelper.showTestNotification(context, pendingType, pendingStyle)
        } else if (!granted) {
            localActionFeedback = "Notification permission denied. Allow notifications to send test alerts."
        }
    }

    val sendPreviewNotification: (ReminderType, ConfigurableNotificationStyle?) -> Unit = { type, style ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !ReminderNotificationHelper.hasNotificationPermission(context)
        ) {
            pendingTestNotificationType = type
            pendingTestNotificationStyle = style
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            ReminderNotificationHelper.showTestNotification(context, type, style)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    var showOverflowMenu by remember { mutableStateOf(false) }

    val handleBack = {
        onClearMessages()
        onDismiss()
    }
    BackHandler(onBack = handleBack)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Settings",
                        modifier = Modifier.clickable(
                            interactionSource = null,
                            indication = null
                        ) {
                            titleTapCount += 1
                            if (titleTapCount >= 7) {
                                titleTapCount = 0
                                showDeveloperAudit = !showDeveloperAudit
                                localActionFeedback = if (showDeveloperAudit) {
                                    "Developer audit enabled."
                                } else {
                                    "Developer audit hidden."
                                }
                            }
                        }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = handleBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    if (BuildConfig.DEBUG || showDeveloperAudit) {
                        Box {
                            IconButton(onClick = { showOverflowMenu = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "Debug notification options"
                                )
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Send real test: Water Change") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.NotificationsActive,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        sendPreviewNotification(
                                            ReminderType.WATER_CHANGE,
                                            state.waterChangeNotificationStyle
                                        )
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Send real test: Water Test") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.NotificationsActive,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        sendPreviewNotification(
                                            ReminderType.WATER_TEST,
                                            state.waterTestNotificationStyle
                                        )
                                    }
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        }
    ) { innerPadding ->
        val scrollState = rememberScrollState()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .aquaVerticalScrollbar(
                    scrollState = scrollState,
                    topInset = 8.dp,
                    bottomInset = 12.dp
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp)
                    .padding(top = 6.dp, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {

            state.statusMessage?.let { msg ->
                Text(msg, style = MaterialTheme.typography.bodySmall, color = statuses.optimal.accent)
            }
            state.errorMessage?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            localActionFeedback?.let { msg ->
                Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }

            // ── Units & Display ──────────────────────────────────────────
            SettingsSectionHeader("Units & Display")

            val unitsSummary = "${state.volumeUnit.shortLabel} · ${state.temperatureUnit.shortLabel} · ${state.hardnessUnit.ghLabel}"
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showUnitsExpanded = !showUnitsExpanded }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text("Units", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = unitsSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = if (showUnitsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (showUnitsExpanded) "Collapse units" else "Expand units",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    AnimatedVisibility(
                        visible = showUnitsExpanded,
                        enter = expandVertically(),
                        exit = shrinkVertically()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                            Text(
                                text = "Volume",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                VolumeUnit.entries.forEach { unit ->
                                    FilterChip(
                                        selected = state.volumeUnit == unit,
                                        onClick = { onSelectVolumeUnit(unit) },
                                        label = { Text(unit.displayLabel) }
                                    )
                                }
                            }
                            Text(
                                text = "Temperature",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TemperatureUnit.entries.forEach { unit ->
                                    FilterChip(
                                        selected = state.temperatureUnit == unit,
                                        onClick = { onSelectTemperatureUnit(unit) },
                                        label = { Text(unit.displayLabel) }
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Water Hardness",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                IconButton(
                                    onClick = { showHardnessInfo = !showHardnessInfo },
                                    modifier = Modifier.size(20.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = "Water hardness unit info",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                            if (showHardnessInfo) {
                                Text(
                                    text = "Stored in °dGH / °dKH (1 °d = 17.848 ppm).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HardnessUnit.entries.forEach { unit ->
                                    FilterChip(
                                        selected = state.hardnessUnit == unit,
                                        onClick = { onSelectHardnessUnit(unit) },
                                        label = { Text(unit.displayLabel) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Water Change Method selector
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Water Change Method",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = state.waterChangeMethod.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WaterChangeMethod.entries.forEach { method ->
                            FilterChip(
                                selected = state.waterChangeMethod == method,
                                onClick = { onSelectWaterChangeMethod(method) },
                                label = { Text(method.displayLabel) }
                            )
                        }
                    }
                }
            }

            // ── Reminders & Calendar ─────────────────────────────────────
            SettingsSectionHeader("Reminders & Calendar")

            // Calendar Sync
            val settingsActivity = context as? Activity
            val showCalendarRationale = settingsActivity?.let { act ->
                CalendarSyncManager.REQUIRED_PERMISSIONS.any { perm ->
                    ActivityCompat.shouldShowRequestPermissionRationale(act, perm)
                }
            } ?: false
            SettingsCalendarSyncCard(
                state = calendarSyncState,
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
                onOpenSettings = {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                    context.startActivity(intent)
                },
                onSelectCalendar = onSelectTargetCalendar,
                onRefreshCalendars = onRefreshCalendars
            )

            val wcStyleShort = if (state.waterChangeNotificationStyle == ConfigurableNotificationStyle.PROGRESS_LIVE_UPDATE) {
                "Live Stepper"
            } else {
                "Compact Metrics"
            }
            val wtStyleShort = if (state.waterTestNotificationStyle == ConfigurableNotificationStyle.PROGRESS_LIVE_UPDATE) {
                "Live Stepper"
            } else {
                "Compact Metrics"
            }

            // Notification Styles (opens modal bottom sheet with interactive previews & selectors)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showNotificationStylesSheet = true }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Notification Styles",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Water Change: $wcStyleShort · Water Test: $wtStyleShort",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Open Notification Styles",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ── General ──────────────────────────────────────────────────
            SettingsSectionHeader("General")

            // Experienced Fish Keeper Override
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(EXPERIENCED_KEEPER_LABEL, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Softens overstocking warnings for managed tanks; compatibility alerts stay active.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.isExperiencedKeeper,
                        onCheckedChange = { wantEnabled ->
                            if (wantEnabled && !state.isExperiencedKeeper) {
                                showExperiencedKeeperDialog = true
                            } else if (!wantEnabled) {
                                onToggleExperiencedKeeper(false)
                            }
                        }
                    )
                }
            }

            // ── Data & Sync ──────────────────────────────────────────────
            SettingsSectionHeader("Data & Sync")

            // Backup & Sync (Dual local/remote server sync)
            if (devSyncState != null) {
                DevBackupSyncCard(
                    state = devSyncState,
                    onLocalServerUrlChange = onDevSyncLocalServerUrlChange,
                    onRemoteServerUrlChange = onDevSyncRemoteServerUrlChange,
                    onHomeWifiSsidChange = onDevSyncHomeWifiSsidChange,
                    onUseCurrentWifiSsid = onDevSyncUseCurrentWifiSsid,
                    onApiKeyChange = onDevSyncApiKeyChange,
                    onTestConnection = onDevSyncTestConnection,
                    onSyncNow = onDevSyncNow,
                    onRestoreFromExport = onDevSyncRestoreFromExport
                )
            }

            if (isAdmin) {
                Card(
                    onClick = onOpenAdminTankExplorer,
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Admin: User Tanks",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Read-only directory of all users' tanks, species, and water logs",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Open Admin: User Tanks",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // JSON Backup & Restore
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "JSON Backup & Restore",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Offline file",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Box {
                                IconButton(
                                    onClick = { showJsonOverflowMenu = true },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = "More JSON backup options",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = showJsonOverflowMenu,
                                    onDismissRequest = { showJsonOverflowMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Copy JSON text") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentCopy,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        enabled = !state.isExportingOrImporting,
                                        onClick = {
                                            showJsonOverflowMenu = false
                                            scope.launch {
                                                val json = onGenerateJson()
                                                copyToClipboard(context, "AquaTrack JSON Backup", json)
                                                localActionFeedback = "Full backup JSON copied to clipboard."
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Paste JSON text") },
                                        enabled = !state.isExportingOrImporting,
                                        onClick = {
                                            showJsonOverflowMenu = false
                                            showPasteJsonDialog = true
                                        }
                                    )
                                }
                            }
                        }
                    }
                    if (state.isExportingOrImporting) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val datePart = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                                createDocLauncher.launch("aquatrack-backup-$datePart.json")
                            },
                            enabled = !state.isExportingOrImporting,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export File", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = {
                                openDocLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            enabled = !state.isExportingOrImporting,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import File", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }

            // Offline Species Photo Cache
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Offline Species Photo Cache",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = prefetchProgress.statusMessage ?: "Auto-fetch on launch",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (prefetchProgress.statusMessage != null) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (prefetchProgress.isRunning) {
                            TextButton(
                                onClick = onCancelPrefetch,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Stop", maxLines = 1, softWrap = false)
                            }
                        } else {
                            TextButton(
                                onClick = onStartPrefetchMissingPhotos,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Prefetch", maxLines = 1, softWrap = false)
                            }
                        }
                        Switch(
                            checked = state.autoPrefetchEnabled,
                            onCheckedChange = onToggleAutoPrefetch
                        )
                    }

                    if (prefetchProgress.isRunning) {
                        val fraction = if (prefetchProgress.totalCount > 0) {
                            prefetchProgress.completedCount.toFloat() / prefetchProgress.totalCount.toFloat()
                        } else {
                            0f
                        }
                        LinearProgressIndicator(
                            progress = { fraction.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // ── App ──────────────────────────────────────────────────────
            SettingsSectionHeader("App")

            // App Updates (GitHub Releases)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(
                    1.dp,
                    if (updateState.isUpdateAvailable) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("App Updates", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "v${updateState.currentVersionName} (${updateState.currentVersionCode})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    val lastCheckedText = remember(updateState.lastCheckedMillis) {
                        if (updateState.lastCheckedMillis <= 0L) {
                            "Never checked"
                        } else {
                            val fmt = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
                            "Last checked ${fmt.format(Date(updateState.lastCheckedMillis))}"
                        }
                    }
                    Text(
                        text = "$lastCheckedText • Checks GitHub Releases directly (no ads or trackers).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Check on app launch",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Silently checks for updates when you open the app; never auto-installs.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = updateState.autoCheckEnabled,
                            onCheckedChange = onToggleAutoUpdateCheck
                        )
                    }

                    // Advanced (Include pre-releases & Releases page) tucked away below

                    updateState.statusMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (updateState.isUpdateAvailable) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                statuses.optimal.accent
                            }
                        )
                    }
                    updateState.errorMessage?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    val latestRelease = updateState.latestRelease
                    if (updateState.isUpdateAvailable && latestRelease != null) {
                        val summary = remember(latestRelease.body) {
                            AppUpdateParser.summarizeReleaseNotes(latestRelease.body)
                        }
                        if (summary.isNotEmpty()) {
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    when (val phase = updateState.downloadPhase) {
                        is UpdateDownloadPhase.Downloading -> {
                            val pctLabel = phase.progress?.let { "${(it * 100f).roundToInt()}%" } ?: "…"
                            Text(
                                text = "Downloading APK ($pctLabel) • ${formatBytesMb(phase.bytesDownloaded)}" +
                                    if (phase.totalBytes > 0L) " / ${formatBytesMb(phase.totalBytes)}" else "",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (phase.progress != null) {
                                LinearProgressIndicator(
                                    progress = { phase.progress },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                            OutlinedButton(
                                onClick = onCancelUpdateDownload,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Cancel Download")
                            }
                        }

                        is UpdateDownloadPhase.Verifying -> {
                            Text(
                                text = "Verifying SHA-256 checksum…",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }

                        is UpdateDownloadPhase.NeedsInstallPermission -> {
                            Button(
                                onClick = {
                                    unknownSourcesLauncher.launch(buildUnknownSourcesIntent())
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Allow & Install ${phase.tagName}")
                            }
                        }

                        else -> {
                            if (updateState.isUpdateAvailable && latestRelease != null) {
                                Button(
                                    onClick = onStartUpdateDownload,
                                    enabled = !latestRelease.apkDownloadUrl.isNullOrBlank(),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Install Update (${latestRelease.tagName})")
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onCheckForUpdates,
                            enabled = !updateState.isChecking && !updateState.isDownloadingOrVerifying,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (updateState.isChecking) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Check for Updates",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onViewChangelog,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text("Changelog", maxLines = 1, softWrap = false)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showUpdateAdvanced = !showUpdateAdvanced }
                            .padding(vertical = 2.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Advanced",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            imageVector = if (showUpdateAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (showUpdateAdvanced) "Hide advanced update settings" else "Show advanced update settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    AnimatedVisibility(
                        visible = showUpdateAdvanced,
                        enter = expandVertically(),
                        exit = shrinkVertically()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = "Include pre-releases",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "Track alpha/beta tags from GitHub Releases.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = updateState.includePrereleases,
                                    onCheckedChange = onToggleIncludePrereleases
                                )
                            }

                            OutlinedButton(
                                onClick = onOpenReleasesPage,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Releases")
                            }
                        }
                    }
                }
            }

            // Tank Summary & Share (compact action row)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Tank Summary",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Copy or share snapshot",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = {
                            val summary = activeTankSummaryProvider()
                            if (summary == null) {
                                localActionFeedback = "Select or create a tank first."
                            } else {
                                copyToClipboard(context, "AquaTrack Tank Summary", summary)
                                localActionFeedback = "Tank summary copied to clipboard."
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy", maxLines = 1, softWrap = false)
                    }
                    TextButton(
                        onClick = {
                            val summary = activeTankSummaryProvider()
                            if (summary == null) {
                                localActionFeedback = "Select or create a tank first."
                            } else {
                                sharePlainText(context, "AquaTrack Tank Summary", summary)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share", maxLines = 1, softWrap = false)
                    }
                }
            }

            // App Tour (simple clickable row)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onReplayAppTour)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "App Tour",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Replay the guided walkthrough",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Open App Tour",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // BackupAgent & BackupRules Health Check (hidden behind 7-tap developer toggle)
            if (showDeveloperAudit) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Backup & Persistence Audit", style = MaterialTheme.typography.titleMedium)
                        if (state.isLoadingReport || state.healthReport == null) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        } else {
                            val report = state.healthReport
                            Text(
                                text = "DB v${report.databaseVersion} • ${report.tankCount} tank(s) • ${report.speciesCount} species • ${report.cachedPhotoCount} cached photo(s)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            report.checks.forEach { check ->
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (check.passed) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = if (check.passed) statuses.optimal.accent else statuses.caution.accent,
                                        modifier = Modifier.size(18.dp).padding(top = 2.dp)
                                    )
                                    Column {
                                        Text(
                                            text = check.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = check.detail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ── Debug (Debug Builds Only) ────────────────────────────────
            if (BuildConfig.DEBUG) {
                SettingsSectionHeader("Debug")
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showDebugNotificationTester = !showDebugNotificationTester }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Debug: Notification Tester",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Trigger test reminders by type",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = if (showDebugNotificationTester) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (showDebugNotificationTester) "Collapse notification tester" else "Expand notification tester",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        AnimatedVisibility(
                            visible = showDebugNotificationTester,
                            enter = expandVertically(),
                            exit = shrinkVertically()
                        ) {
                            val pairedTypes = remember {
                                ReminderType.entries.filterNot { it == ReminderType.CUSTOM }
                            }
                            val customType = remember {
                                ReminderType.entries.firstOrNull { it == ReminderType.CUSTOM }
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                                pairedTypes.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        pair.forEach { type ->
                                            OutlinedButton(
                                                onClick = {
                                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                                        !ReminderNotificationHelper.hasNotificationPermission(context)
                                                    ) {
                                                        pendingTestNotificationType = type
                                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                                    } else {
                                                        ReminderNotificationHelper.showTestNotification(context, type)
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(
                                                    text = "Test: ${type.displayName}",
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (pair.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                                customType?.let { type ->
                                    OutlinedButton(
                                        onClick = {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                                !ReminderNotificationHelper.hasNotificationPermission(context)
                                            ) {
                                                pendingTestNotificationType = type
                                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            } else {
                                                ReminderNotificationHelper.showTestNotification(context, type)
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Test: ${type.displayName}",
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Hidden Moonlight Mode switch (revealed by tapping the Settings footer 5 times)
            AnimatedVisibility(visible = moonlightSwitchUnlocked) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0E2142)),
                    border = BorderStroke(1.dp, Color(0xFF4F7CFF).copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Moonlight Mode",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFE6F0FF)
                            )
                            Text(
                                text = "Subtle deep-blue night LED tint (auto-active 12:00 AM – 4:00 AM).",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFB8CEFF)
                            )
                        }
                        Switch(
                            checked = moonlightModeEnabled,
                            onCheckedChange = onToggleMoonlightMode
                        )
                    }
                }
            }

            val footerTapDetector = remember { RapidTapDetector(requiredTaps = 5, windowMillis = 3000L) }
            val footerLogoTapDetector = remember { RapidTapDetector(requiredTaps = 7, windowMillis = 3000L) }
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                modifier = Modifier.padding(top = 4.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(interactionSource = null, indication = null) {
                        if (footerTapDetector.registerTap()) {
                            onUnlockMoonlightSwitch()
                            localActionFeedback = if (moonlightSwitchUnlocked) {
                                "Moonlight Mode controls already unlocked."
                            } else {
                                "Moonlight Mode switch unlocked."
                            }
                        }
                    }
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_aquatrack_drop),
                    contentDescription = "AquaTrack logo",
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                    modifier = Modifier
                        .size(20.dp)
                        .clickable(interactionSource = null, indication = null) {
                            if (footerLogoTapDetector.registerTap()) {
                                EasterEggAudio.playFishFoodShaking(context, soundEnabled)
                                EasterEggEventBus.triggerFoodDrop()
                            }
                        }
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "AquaTrack v${updateState.currentVersionName} • Built for aquarists",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                )
            }
            }
        }
    }

    pendingImportUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImportUri = null },
            title = { Text("Restore Backup") },
            text = {
                Text("Choose whether to replace existing tanks & logs with this backup, or merge imported tanks alongside your current data.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingImportUri = null
                        onImportFromUri(uri, true)
                    }
                ) {
                    Text("Replace All")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { pendingImportUri = null }) {
                        Text("Cancel")
                    }
                    TextButton(
                        onClick = {
                            pendingImportUri = null
                            onImportFromUri(uri, false)
                        }
                    ) {
                        Text("Merge")
                    }
                }
            }
        )
    }

    if (showPasteJsonDialog) {
        AlertDialog(
            onDismissRequest = { showPasteJsonDialog = false },
            title = { Text("Paste Backup JSON") },
            text = {
                OutlinedTextField(
                    value = pastedJsonText,
                    onValueChange = { pastedJsonText = it },
                    label = { Text("AquaTrack Backup JSON") },
                    minLines = 5,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = pastedJsonText.isNotBlank(),
                    onClick = {
                        val payload = pastedJsonText
                        showPasteJsonDialog = false
                        pastedJsonText = ""
                        onImportFromJsonText(payload, true)
                    }
                ) {
                    Text("Replace All")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { showPasteJsonDialog = false }) { Text("Cancel") }
                    TextButton(
                        enabled = pastedJsonText.isNotBlank(),
                        onClick = {
                            val payload = pastedJsonText
                            showPasteJsonDialog = false
                            pastedJsonText = ""
                            onImportFromJsonText(payload, false)
                        }
                    ) {
                        Text("Merge")
                    }
                }
            }
        )
    }

    if (showExperiencedKeeperDialog) {
        ExperiencedKeeperConfirmDialog(
            onDismiss = { showExperiencedKeeperDialog = false },
            onConfirm = {
                showExperiencedKeeperDialog = false
                onToggleExperiencedKeeper(true)
            }
        )
    }

    if (showNotificationStylesSheet) {
        val notificationStylesSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val sheetSnackbarHostState = remember { SnackbarHostState() }
        val showSheetFeedback: (String) -> Unit = { message ->
            scope.launch {
                sheetSnackbarHostState.currentSnackbarData?.dismiss()
                sheetSnackbarHostState.showSnackbar(
                    message = message,
                    duration = SnackbarDuration.Short
                )
            }
        }
        ModalBottomSheet(
            onDismissRequest = {
                ReminderNotificationHelper.stopPreviewSound()
                showNotificationStylesSheet = false
            },
            sheetState = notificationStylesSheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Notification Styles",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Preview and choose how AquaTrack reminder notifications look.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    NotificationStylePickerCard(
                        task = AquaTrackNotificationPreviews.waterChange,
                        selectedStyle = state.waterChangeNotificationStyle,
                        onSelectStyle = onSelectWaterChangeNotificationStyle,
                        onSimulatedFeedback = showSheetFeedback
                    )

                    NotificationStylePickerCard(
                        task = AquaTrackNotificationPreviews.waterTest,
                        selectedStyle = state.waterTestNotificationStyle,
                        onSelectStyle = onSelectWaterTestNotificationStyle,
                        onSimulatedFeedback = showSheetFeedback
                    )

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showOtherReminderPreviews = !showOtherReminderPreviews }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "View other reminder previews",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            imageVector = if (showOtherReminderPreviews) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (showOtherReminderPreviews) "Hide other reminder previews" else "Show other reminder previews",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    AnimatedVisibility(
                        visible = showOtherReminderPreviews,
                        enter = expandVertically(),
                        exit = shrinkVertically()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Fertilizer Dose",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Compact Metrics",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                InteractiveNotificationPreviewCard(
                                    task = AquaTrackNotificationPreviews.fertilizerDose,
                                    mode = NotificationPreviewMode.METRIC_STYLE,
                                    onSimulatedFeedback = showSheetFeedback
                                )
                            }

                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Feed, Filter & Plants",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Actionable",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                InteractiveNotificationPreviewCard(
                                    task = AquaTrackNotificationPreviews.feedFilterPlants,
                                    mode = NotificationPreviewMode.ACTIONABLE,
                                    onSimulatedFeedback = showSheetFeedback
                                )
                            }
                        }
                    }
                }

                SnackbarHost(
                    hostState = sheetSnackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        }
    }
}

fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

fun sharePlainText(context: Context, subject: String, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, subject))
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 6.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsCalendarSyncCard(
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
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                        Text("Calendar Sync", style = MaterialTheme.typography.titleMedium)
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
