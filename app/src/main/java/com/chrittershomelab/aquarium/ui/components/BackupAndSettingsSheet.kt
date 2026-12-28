package com.chrittershomelab.aquarium.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chrittershomelab.aquarium.data.remote.PhotoPrefetchProgress
import com.chrittershomelab.aquarium.data.sync.DevSyncUiState
import com.chrittershomelab.aquarium.domain.HardnessUnit
import com.chrittershomelab.aquarium.domain.TemperatureUnit
import com.chrittershomelab.aquarium.domain.VolumeUnit
import com.chrittershomelab.aquarium.domain.WaterChemistryLabels
import com.chrittershomelab.aquarium.ui.theme.AquaTrackThemeTokens
import com.chrittershomelab.aquarium.ui.viewmodel.BackupSettingsUiState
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
    onToggleExperiencedKeeper: (Boolean) -> Unit,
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
    onDevSyncPushLocalData: () -> Unit = {},
    onDevSyncPullFromServer: () -> Unit = {},
    onDevSyncRestoreFromExport: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val statuses = AquaTrackThemeTokens.statusColors

    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var showPasteJsonDialog by remember { mutableStateOf(false) }
    var showExperiencedKeeperDialog by remember { mutableStateOf(false) }
    var pastedJsonText by remember { mutableStateOf("") }
    var localActionFeedback by remember { mutableStateOf<String?>(null) }
    var showDeveloperAudit by remember { mutableStateOf(false) }
    var titleTapCount by remember { mutableStateOf(0) }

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

    val handleBack = {
        onClearMessages()
        onDismiss()
    }
    BackHandler(onBack = handleBack)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Settings, Photos & Backup",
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
                    .padding(top = 8.dp, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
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

            // 0. Display Units
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Units & Display", style = MaterialTheme.typography.titleMedium)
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
                    Text(
                        text = "Water Hardness (stored internally in °dGH / °dKH; 1 °d = 17.848 ppm)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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

            // 0b. Experienced Fish Keeper Override
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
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
                            text = "Softens overstocking alerts to managed notes tied to your Water Change reminders and logged ${WaterChemistryLabels.NITRATE}. Compatibility conflicts and under-filtered alerts stay active.",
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

            // 0c. Replay App Tour
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text("App Tour", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Replay the guided spotlight walkthrough without changing any tank data.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(onClick = onReplayAppTour) {
                        Text("Replay App Tour")
                    }
                }
            }

            // 1. Species Photo Prefetch
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Offline Species Photo Cache", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-fetch missing photos on launch", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "Uses iNaturalist & Wikimedia Commons with polite throttling; saved to filesDir/species_photos",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = prefetchProgress.statusMessage ?: "Caching...",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onCancelPrefetch) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Stop")
                            }
                        }
                    } else {
                        prefetchProgress.statusMessage?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        FilledTonalButton(
                            onClick = onStartPrefetchMissingPhotos,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Prefetch Missing Photos")
                        }
                    }
                }
            }

            // 1b. App Updates (GitHub Releases)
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
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                text = "Track alpha/beta tags (e.g. v0.4-alpha) from GitHub Releases.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = updateState.includePrereleases,
                            onCheckedChange = onToggleIncludePrereleases
                        )
                    }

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
                            onClick = onOpenReleasesPage
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Releases")
                        }
                    }

                    OutlinedButton(
                        onClick = onViewChangelog,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("View Changelog")
                    }
                }
            }

            // 2. Tank Summary Copy & Share
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Tank Summary & Share", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Copy or share a readable snapshot of tank dimensions, filtration, bioload breakdown, stock, plants, and latest water test.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val summary = activeTankSummaryProvider()
                                if (summary == null) {
                                    localActionFeedback = "Select or create a tank first."
                                } else {
                                    copyToClipboard(context, "AquaTrack Tank Summary", summary)
                                    localActionFeedback = "Tank summary copied to clipboard."
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy Text")
                        }
                        FilledTonalButton(
                            onClick = {
                                val summary = activeTankSummaryProvider()
                                if (summary == null) {
                                    localActionFeedback = "Select or create a tank first."
                                } else {
                                    sharePlainText(context, "AquaTrack Tank Summary", summary)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share")
                        }
                    }
                }
            }

            // 3. JSON Backup Export & Import
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("JSON Backup & Restore", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Exports & restores tanks, stock, filtration, plants, custom species, water logs, and reminders offline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                            Text("Export File")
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
                            Text("Import File")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val json = onGenerateJson()
                                    copyToClipboard(context, "AquaTrack JSON Backup", json)
                                    localActionFeedback = "Full backup JSON copied to clipboard."
                                }
                            },
                            enabled = !state.isExportingOrImporting,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy JSON")
                        }
                        OutlinedButton(
                            onClick = { showPasteJsonDialog = true },
                            enabled = !state.isExportingOrImporting,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Paste JSON")
                        }
                    }
                }
            }

            if (devSyncState != null) {
                DevBackupSyncCard(
                    state = devSyncState,
                    onLocalServerUrlChange = onDevSyncLocalServerUrlChange,
                    onRemoteServerUrlChange = onDevSyncRemoteServerUrlChange,
                    onHomeWifiSsidChange = onDevSyncHomeWifiSsidChange,
                    onUseCurrentWifiSsid = onDevSyncUseCurrentWifiSsid,
                    onApiKeyChange = onDevSyncApiKeyChange,
                    onTestConnection = onDevSyncTestConnection,
                    onPushLocalData = onDevSyncPushLocalData,
                    onPullFromServer = onDevSyncPullFromServer,
                    onRestoreFromExport = onDevSyncRestoreFromExport
                )
            }

            // 4. BackupAgent & BackupRules Health Check (hidden behind 7-tap developer toggle)
            if (showDeveloperAudit) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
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
