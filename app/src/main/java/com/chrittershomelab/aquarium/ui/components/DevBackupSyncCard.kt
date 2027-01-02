package com.chrittershomelab.aquarium.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.chrittershomelab.aquarium.data.sync.ActiveEndpointSource
import com.chrittershomelab.aquarium.data.sync.AuthCheckStatus
import com.chrittershomelab.aquarium.data.sync.DevSyncManager
import com.chrittershomelab.aquarium.data.sync.DevSyncUiState
import com.chrittershomelab.aquarium.data.sync.EndpointPingResult
import com.chrittershomelab.aquarium.data.sync.EndpointPingStatus
import com.chrittershomelab.aquarium.data.sync.SyncPreferences
import com.chrittershomelab.aquarium.ui.theme.AquaTrackThemeTokens
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Settings card for syncing with an optional self-hosted Docker backend using
 * dual local/remote addresses and automatic home Wi-Fi routing.
 */
@Composable
fun DevBackupSyncCard(
    state: DevSyncUiState,
    onLocalServerUrlChange: (String) -> Unit,
    onRemoteServerUrlChange: (String) -> Unit,
    onHomeWifiSsidChange: (String) -> Unit,
    onUseCurrentWifiSsid: () -> String?,
    onApiKeyChange: (String) -> Unit,
    onTestConnection: () -> Unit,
    onSyncNow: () -> Unit,
    onRestoreFromExport: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val statuses = AquaTrackThemeTokens.statusColors
    var showServerSettings by remember { mutableStateOf(false) }
    var pendingSyncAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var localNetworkPermissionError by remember { mutableStateOf<String?>(null) }

    val localNetworkPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingSyncAction
        pendingSyncAction = null
        if (granted) {
            localNetworkPermissionError = null
            action?.invoke()
        } else {
            localNetworkPermissionError =
                "Local network permission is required to connect to a LAN sync server on Android 17+."
            // Still allow proceeding if a remote server URL is configured.
            if (state.remoteServerUrl.isNotBlank()) {
                action?.invoke()
            }
        }
    }

    fun runWithLocalNetworkPermission(action: () -> Unit) {
        val needsLocalNetworkPermission =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN &&
                state.localServerUrl.isNotBlank() &&
                SyncPreferences.isLikelyLocalUrl(state.localServerUrl)

        if (needsLocalNetworkPermission) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_LOCAL_NETWORK
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                pendingSyncAction = action
                localNetworkPermissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                return
            }
        }
        localNetworkPermissionError = null
        action()
    }

    val lastSyncLabel = remember(state.lastSyncTimestamp) {
        if (state.lastSyncTimestamp <= 0L) {
            "Never synced"
        } else {
            val fmt = SimpleDateFormat("MMM d, h:mm:ss a", Locale.getDefault())
            "Last sync: ${fmt.format(Date(state.lastSyncTimestamp))}"
        }
    }

    val activeSourceLabel = remember(state.activeEndpointSource) {
        DevSyncManager.formatActiveSourceLabel(state.activeEndpointSource)
    }
    val hasAuthError = state.activeEndpointSource != ActiveEndpointSource.OFFLINE &&
        (state.authCheck.status == AuthCheckStatus.INVALID_KEY ||
            state.authCheck.status == AuthCheckStatus.MISSING_KEY ||
            state.authCheck.status == AuthCheckStatus.ERROR)
    val isAuthValid = state.activeEndpointSource != ActiveEndpointSource.OFFLINE &&
        state.authCheck.status == AuthCheckStatus.VALID

    val activeStatusColor = when {
        state.activeEndpointSource == ActiveEndpointSource.OFFLINE -> MaterialTheme.colorScheme.error
        hasAuthError -> MaterialTheme.colorScheme.error
        state.activeEndpointSource == ActiveEndpointSource.LOCAL_HOME_WIFI ||
            state.activeEndpointSource == ActiveEndpointSource.LOCAL_ONLY -> statuses.optimal.accent
        else -> MaterialTheme.colorScheme.primary
    }
    val activeStatusIcon = when {
        state.activeEndpointSource == ActiveEndpointSource.OFFLINE -> Icons.Rounded.CloudOff
        hasAuthError -> Icons.Rounded.CloudOff
        state.activeEndpointSource == ActiveEndpointSource.LOCAL_HOME_WIFI ||
            state.activeEndpointSource == ActiveEndpointSource.LOCAL_ONLY -> Icons.Rounded.Lan
        else -> Icons.Rounded.Public
    }
    val activeStatusText = when {
        state.isCheckingEndpoints -> "Checking endpoints..."
        state.authCheck.status == AuthCheckStatus.CHECKING -> "Validating API key..."
        state.activeEndpointSource == ActiveEndpointSource.OFFLINE -> "Unreachable: $activeSourceLabel"
        state.authCheck.status == AuthCheckStatus.INVALID_KEY -> "Server reachable ($activeSourceLabel), API key invalid"
        state.authCheck.status == AuthCheckStatus.MISSING_KEY -> "Server reachable ($activeSourceLabel), API key empty"
        state.authCheck.status == AuthCheckStatus.ERROR -> "Server reachable ($activeSourceLabel), auth check failed"
        isAuthValid -> "Connected: $activeSourceLabel"
        else -> "Reachable: $activeSourceLabel"
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Backup & Sync", style = MaterialTheme.typography.titleMedium)

            // Live routing status line + individual endpoint ping badges
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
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
                            imageVector = activeStatusIcon,
                            contentDescription = null,
                            tint = activeStatusColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = activeStatusText,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (state.isCheckingEndpoints || state.authCheck.status == AuthCheckStatus.CHECKING) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                activeStatusColor
                            }
                        )
                    }

                    val localIsActive = state.activeEndpointSource == ActiveEndpointSource.LOCAL_HOME_WIFI ||
                        state.activeEndpointSource == ActiveEndpointSource.LOCAL_ONLY
                    val remoteIsActive = state.activeEndpointSource == ActiveEndpointSource.REMOTE_CELLULAR ||
                        state.activeEndpointSource == ActiveEndpointSource.REMOTE_AWAY_WIFI ||
                        state.activeEndpointSource == ActiveEndpointSource.REMOTE_OTHER ||
                        state.activeEndpointSource == ActiveEndpointSource.REMOTE_ONLY

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ConnectionStatusPill(
                            label = "Local",
                            status = state.localPing.status,
                            isActive = localIsActive,
                            modifier = Modifier.weight(1f)
                        )
                        ConnectionStatusPill(
                            label = "Remote",
                            status = state.remotePing.status,
                            isActive = remoteIsActive,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (state.isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                state.activeActionLabel?.let { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Button(
                onClick = { runWithLocalNetworkPermission(onSyncNow) },
                enabled = !state.isBusy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    Icons.Rounded.Sync,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("Sync Now")
            }

            Text(
                text = lastSyncLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            state.statusMessage?.let { msg ->
                val concise = remember(msg) { formatConciseSyncStatus(msg) }
                if (concise != null) {
                    Text(
                        text = concise,
                        style = MaterialTheme.typography.bodySmall,
                        color = statuses.optimal.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            localNetworkPermissionError?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            state.errorMessage?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (!state.isApiKeyConfigured) {
                var showSetupGuideDialog by remember { mutableStateOf(false) }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "API Key not configured",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "Add your AquaTrack Web UI API key under Server & connection settings below to sync your tanks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = { showSetupGuideDialog = true },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "How to Get an Account & API Key",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                if (showSetupGuideDialog) {
                    SyncSetupGuideDialog(
                        onDismiss = { showSetupGuideDialog = false },
                        onOpenSyncSettings = {
                            showSetupGuideDialog = false
                            showServerSettings = true
                        },
                        actionButtonLabel = "Open Server Settings"
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(top = 2.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showServerSettings = !showServerSettings }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Server & connection settings",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    imageVector = if (showServerSettings) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (showServerSettings) "Collapse server settings" else "Expand server settings",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(
                visible = showServerSettings,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                DevSyncServerSettingsFields(
                    state = state,
                    onLocalServerUrlChange = onLocalServerUrlChange,
                    onRemoteServerUrlChange = onRemoteServerUrlChange,
                    onHomeWifiSsidChange = onHomeWifiSsidChange,
                    onUseCurrentWifiSsid = onUseCurrentWifiSsid,
                    onApiKeyChange = onApiKeyChange,
                    onTestConnection = onTestConnection,
                    onRestoreFromExport = onRestoreFromExport,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

/**
 * Reusable server & connection settings fields shared between Settings > Backup & Sync
 * and the Onboarding Returning User Restore screen.
 */
@Composable
fun DevSyncServerSettingsFields(
    state: DevSyncUiState,
    onLocalServerUrlChange: (String) -> Unit,
    onRemoteServerUrlChange: (String) -> Unit,
    onHomeWifiSsidChange: (String) -> Unit,
    onUseCurrentWifiSsid: () -> String?,
    onApiKeyChange: (String) -> Unit,
    onTestConnection: () -> Unit,
    onRestoreFromExport: () -> Unit,
    modifier: Modifier = Modifier,
    restoreButtonIsPrimary: Boolean = false
) {
    val context = LocalContext.current
    val statuses = AquaTrackThemeTokens.statusColors
    var showApiKey by remember { mutableStateOf(false) }
    var pendingSyncAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var localNetworkPermissionError by remember { mutableStateOf<String?>(null) }
    var wifiSsidFeedback by remember { mutableStateOf<String?>(null) }
    var wifiSsidIsError by remember { mutableStateOf(false) }
    var showLocationRationaleDialog by remember { mutableStateOf(false) }

    val localNetworkPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingSyncAction
        pendingSyncAction = null
        if (granted) {
            localNetworkPermissionError = null
            action?.invoke()
        } else {
            localNetworkPermissionError =
                "Local network permission is required to connect to a LAN sync server on Android 17+."
            if (state.remoteServerUrl.isNotBlank()) {
                action?.invoke()
            }
        }
    }

    fun captureCurrentWifiSsid() {
        val detected = onUseCurrentWifiSsid()
        if (detected != null) {
            wifiSsidFeedback = "Bound home Wi-Fi to \"$detected\"."
            wifiSsidIsError = false
        } else {
            wifiSsidFeedback =
                "Couldn't read the current Wi-Fi name. Make sure you're connected to Wi-Fi and Location Services are turned on."
            wifiSsidIsError = true
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val fineGranted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
        if (fineGranted) {
            captureCurrentWifiSsid()
        } else {
            wifiSsidFeedback =
                "Precise Location permission is required by Android to read the connected Wi-Fi network name (SSID)."
            wifiSsidIsError = true
        }
    }

    fun requestCurrentWifiSsid() {
        val hasFineLocation = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (hasFineLocation) {
            captureCurrentWifiSsid()
        } else {
            showLocationRationaleDialog = true
        }
    }

    fun runWithLocalNetworkPermission(action: () -> Unit) {
        val needsLocalNetworkPermission =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN &&
                state.localServerUrl.isNotBlank() &&
                SyncPreferences.isLikelyLocalUrl(state.localServerUrl)

        if (needsLocalNetworkPermission) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_LOCAL_NETWORK
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                pendingSyncAction = action
                localNetworkPermissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                return
            }
        }
        localNetworkPermissionError = null
        action()
    }

    if (showLocationRationaleDialog) {
        AlertDialog(
            onDismissRequest = { showLocationRationaleDialog = false },
            title = { Text("Location Permission Needed") },
            text = {
                Text(
                    "Android requires Precise Location permission solely to read your connected " +
                        "Wi-Fi network name (SSID) so AquaTrack knows when you are on your home " +
                        "network and should use the Local Server Address."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLocationRationaleDialog = false
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                ) {
                    Text("Continue")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLocationRationaleDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Detailed endpoint telemetry badges
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EndpointPingBadge(
                label = "Local",
                result = state.localPing,
                modifier = Modifier.weight(1f)
            )
            EndpointPingBadge(
                label = "Remote",
                result = state.remotePing,
                modifier = Modifier.weight(1f)
            )
        }

        OutlinedTextField(
            value = state.localServerUrl,
            onValueChange = onLocalServerUrlChange,
            label = { Text("Local Server Address") },
            placeholder = { Text("http://192.168.1.X:8112") },
            singleLine = true,
            enabled = !state.isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
        )

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(
                value = state.homeWifiSsid,
                onValueChange = {
                    wifiSsidFeedback = null
                    onHomeWifiSsidChange(it)
                },
                label = { Text("Home Wi-Fi Network (SSID)") },
                placeholder = { Text("e.g. HomeWiFi") },
                singleLine = true,
                enabled = !state.isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewOnFocus()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Used to select Local when both endpoints respond.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                FilledTonalButton(
                    onClick = ::requestCurrentWifiSsid,
                    enabled = !state.isBusy,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        Icons.Rounded.Wifi,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Use Current Wi-Fi",
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            wifiSsidFeedback?.let { feedback ->
                Text(
                    text = feedback,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (wifiSsidIsError) {
                        MaterialTheme.colorScheme.error
                    } else {
                        statuses.optimal.accent
                    }
                )
            }
        }

        OutlinedTextField(
            value = state.remoteServerUrl,
            onValueChange = onRemoteServerUrlChange,
            label = { Text("Remote Server Address") },
            placeholder = { Text("https://aquatrack.yourdomain.com") },
            supportingText = {
                Text("Used on mobile data or any Wi-Fi other than the saved home network.")
            },
            singleLine = true,
            enabled = !state.isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
        )

        OutlinedTextField(
            value = state.apiKey,
            onValueChange = onApiKeyChange,
            label = { Text("API Key") },
            placeholder = { Text("aquatrack") },
            singleLine = true,
            enabled = !state.isBusy,
            visualTransformation = if (showApiKey) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            trailingIcon = {
                IconButton(onClick = { showApiKey = !showApiKey }) {
                    Icon(
                        imageVector = if (showApiKey) {
                            Icons.Rounded.VisibilityOff
                        } else {
                            Icons.Rounded.Visibility
                        },
                        contentDescription = if (showApiKey) "Hide API key" else "Show API key"
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
        )

        localNetworkPermissionError?.let { err ->
            Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        OutlinedButton(
            onClick = { runWithLocalNetworkPermission(onTestConnection) },
            enabled = !state.isBusy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Test Both Connections")
        }

        if (restoreButtonIsPrimary) {
            Button(
                onClick = { runWithLocalNetworkPermission(onRestoreFromExport) },
                enabled = !state.isBusy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    Icons.Rounded.CloudDownload,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Restore from Server", fontWeight = FontWeight.SemiBold)
            }
        } else {
            OutlinedButton(
                onClick = { runWithLocalNetworkPermission(onRestoreFromExport) },
                enabled = !state.isBusy,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    Icons.Rounded.CloudDownload,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Restore from Server")
            }
        }
    }
}

private fun formatConciseSyncStatus(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    if (trimmed.startsWith("Synced", ignoreCase = true)) {
        val pulledMatch = Regex("""(\d+)\s*pulled""", RegexOption.IGNORE_CASE).find(trimmed)
        val pushedMatch = Regex("""(\d+)\s*pushed""", RegexOption.IGNORE_CASE).find(trimmed)
        val counts = buildList {
            pulledMatch?.groupValues?.get(1)?.let { add("$it pulled") }
            pushedMatch?.groupValues?.get(1)?.let { add("$it pushed") }
        }
        return if (counts.isNotEmpty()) {
            "Up to date · ${counts.joinToString(", ")}"
        } else {
            "Up to date"
        }
    }
    return trimmed
}

@Composable
private fun ConnectionStatusPill(
    label: String,
    status: EndpointPingStatus,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val statuses = AquaTrackThemeTokens.statusColors
    val stateText = when (status) {
        EndpointPingStatus.OK -> if (isActive) "Connected" else "Ready"
        EndpointPingStatus.CHECKING -> "Checking"
        EndpointPingStatus.TIMEOUT, EndpointPingStatus.FAILED -> "Offline"
        EndpointPingStatus.UNCONFIGURED -> "Not set"
        EndpointPingStatus.IDLE -> "Idle"
    }
    val dotColor: Color = when (status) {
        EndpointPingStatus.OK -> if (isActive) statuses.optimal.accent else MaterialTheme.colorScheme.primary
        EndpointPingStatus.FAILED, EndpointPingStatus.TIMEOUT -> MaterialTheme.colorScheme.error
        EndpointPingStatus.CHECKING -> MaterialTheme.colorScheme.primary
        EndpointPingStatus.IDLE, EndpointPingStatus.UNCONFIGURED -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = dotColor.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.30f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(color = dotColor, shape = CircleShape)
            )
            Text(
                text = "$label: $stateText",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EndpointPingBadge(
    label: String,
    result: EndpointPingResult,
    modifier: Modifier = Modifier
) {
    val statuses = AquaTrackThemeTokens.statusColors
    val badgeText = when (result.status) {
        EndpointPingStatus.IDLE -> "Idle"
        EndpointPingStatus.CHECKING -> "Checking..."
        EndpointPingStatus.OK -> {
            val latency = result.latencyMs?.let { " ${it}ms" }.orEmpty()
            "HTTP 200$latency"
        }
        EndpointPingStatus.TIMEOUT -> "Timeout"
        EndpointPingStatus.FAILED -> result.httpCode?.let { "HTTP $it" } ?: "Failed"
        EndpointPingStatus.UNCONFIGURED -> "Not set"
    }

    val badgeColor: Color = when (result.status) {
        EndpointPingStatus.OK -> statuses.optimal.accent
        EndpointPingStatus.FAILED, EndpointPingStatus.TIMEOUT -> MaterialTheme.colorScheme.error
        EndpointPingStatus.CHECKING -> MaterialTheme.colorScheme.primary
        EndpointPingStatus.IDLE, EndpointPingStatus.UNCONFIGURED -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val containerColor = badgeColor.copy(alpha = 0.12f)

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = badgeColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun Modifier.bringIntoViewOnFocus(): Modifier {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(isFocused, imeBottomPx) {
        if (isFocused && imeBottomPx > 0) {
            bringIntoViewRequester.bringIntoView()
        }
    }

    return this
        .bringIntoViewRequester(bringIntoViewRequester)
        .onFocusEvent { focusState ->
            isFocused = focusState.isFocused
            if (focusState.isFocused) {
                coroutineScope.launch {
                    bringIntoViewRequester.bringIntoView()
                }
            }
        }
}

/**
 * Dismissible onboarding banner shown on the Dashboard only when no API key is configured.
 * Suppressed completely once a real API key is saved in sync settings.
 */
@Composable
fun SyncSetupGuideBanner(
    onOpenSyncSettings: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showGuideDialog by remember { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
        ),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(7.dp)
                                .size(18.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Set Up AquaTrack Sync",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "No API key is configured yet. Link your web account to back up and sync your tanks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss setup prompt",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = { showGuideDialog = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "How to Get an Account & API Key",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(
                    onClick = onOpenSyncSettings,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    if (showGuideDialog) {
        SyncSetupGuideDialog(
            onDismiss = { showGuideDialog = false },
            onOpenSyncSettings = {
                showGuideDialog = false
                onOpenSyncSettings()
            }
        )
    }
}

/**
 * Step-by-step dialog explaining how new users request an AquaTrack Web UI account,
 * create an API key, and link the Android app.
 */
@Composable
fun SyncSetupGuideDialog(
    onDismiss: () -> Unit,
    onOpenSyncSettings: () -> Unit,
    actionButtonLabel: String = "Go to Sync Settings"
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Key,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Set Up Account & API Key",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SetupGuideStep(
                    number = "1",
                    title = "Get an Account",
                    body = "Open your self-hosted AquaTrack Web UI URL in a browser and sign in. If you're joining someone else's server and public registration is disabled, contact your server admin for an account."
                )
                SetupGuideStep(
                    number = "2",
                    title = "Get an API Key",
                    body = "Sign in to the web UI, open the \"Connect Your Phone App\" setup modal, choose either \"Generate a short 8-digit key\" or \"Create my own custom key\", then copy the API key."
                )
                SetupGuideStep(
                    number = "3",
                    title = "Link the App",
                    body = "Open Settings → Data & Sync → Backup & Sync → Server & connection settings. Enter the Remote Server Address (and Local Server Address / Home Wi-Fi SSID if using local Wi-Fi), paste the API Key, tap \"Test Both Connections\", then tap \"Sync Now\"."
                )
            }
        },
        confirmButton = {
            Button(onClick = onOpenSyncSettings) {
                Text(actionButtonLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun SetupGuideStep(
    number: String,
    title: String,
    body: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
            modifier = Modifier.size(24.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
