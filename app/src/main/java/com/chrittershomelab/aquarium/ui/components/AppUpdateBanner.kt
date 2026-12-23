package com.chrittershomelab.aquarium.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chrittershomelab.aquarium.updater.AppUpdateUiState
import com.chrittershomelab.aquarium.updater.UpdateDownloadPhase
import kotlin.math.roundToInt

@Composable
fun AppUpdateBanner(
    state: AppUpdateUiState,
    onTapInstall: () -> Unit,
    onCancelDownload: () -> Unit,
    onDismiss: () -> Unit,
    buildUnknownSourcesIntent: () -> android.content.Intent,
    onUnknownSourcesResult: () -> Unit,
    modifier: Modifier = Modifier
) {
    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        onUnknownSourcesResult()
    }

    AnimatedVisibility(
        visible = state.shouldShowBanner,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier
    ) {
        val release = state.latestRelease
        val phase = state.downloadPhase
        val isMissingSignedApk = phase is UpdateDownloadPhase.Idle &&
            release != null &&
            release.apkDownloadUrl.isNullOrBlank()
        val isError = phase is UpdateDownloadPhase.Error || isMissingSignedApk
        val isDownloading = phase is UpdateDownloadPhase.Downloading
        val isVerifying = phase is UpdateDownloadPhase.Verifying
        val needsPermission = phase is UpdateDownloadPhase.NeedsInstallPermission

        val containerColor = when {
            isError -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f)
            needsPermission -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f)
            else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f)
        }
        val borderColor = when {
            isError -> MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
            needsPermission -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)
            else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        }
        val contentColor = when {
            isError -> MaterialTheme.colorScheme.onErrorContainer
            needsPermission -> MaterialTheme.colorScheme.onSecondaryContainer
            else -> MaterialTheme.colorScheme.onPrimaryContainer
        }
        val accentColor = when {
            isError -> MaterialTheme.colorScheme.error
            needsPermission -> MaterialTheme.colorScheme.secondary
            else -> MaterialTheme.colorScheme.primary
        }

        val bannerClickable = !isDownloading && !isVerifying && !isMissingSignedApk &&
            (release != null || needsPermission)

        Surface(
            color = containerColor,
            contentColor = contentColor,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, borderColor),
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .clickable(enabled = bannerClickable) {
                    if (needsPermission) {
                        unknownSourcesLauncher.launch(buildUnknownSourcesIntent())
                    } else {
                        onTapInstall()
                    }
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = when {
                            isError -> Icons.Rounded.WarningAmber
                            needsPermission -> Icons.Rounded.Security
                            else -> Icons.Rounded.SystemUpdate
                        },
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        val headline = when {
                            phase is UpdateDownloadPhase.Downloading -> {
                                val pct = phase.progress?.let { "${(it * 100f).roundToInt()}%" } ?: "…"
                                "Downloading ${release?.tagName.orEmpty()} ($pct)"
                            }
                            phase is UpdateDownloadPhase.Verifying -> {
                                "Verifying ${release?.tagName.orEmpty()} checksum…"
                            }
                            phase is UpdateDownloadPhase.NeedsInstallPermission -> {
                                "Permission needed — Tap to allow app installs"
                            }
                            phase is UpdateDownloadPhase.Error -> {
                                if (phase.message.contains("Signing mismatch", ignoreCase = true)) {
                                    "Signing mismatch — Backup & reinstall required"
                                } else {
                                    "Update failed — Tap to retry"
                                }
                            }
                            isMissingSignedApk -> {
                                "Update ${release.tagName} unavailable — No signed release APK"
                            }
                            else -> {
                                val label = if (release?.isPrerelease == true) "Pre-release" else "Update"
                                "$label available: ${release?.tagName.orEmpty()} — Tap to download & install"
                            }
                        }
                        Text(
                            text = headline,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (phase is UpdateDownloadPhase.Downloading && phase.totalBytes > 0L) {
                            Text(
                                text = "${formatBytesMb(phase.bytesDownloaded)} / ${formatBytesMb(phase.totalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = contentColor.copy(alpha = 0.8f)
                            )
                        } else if (phase is UpdateDownloadPhase.Error) {
                            Text(
                                text = phase.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = contentColor.copy(alpha = 0.85f),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else if (isMissingSignedApk) {
                            Text(
                                text = release?.assetSelectionError ?: "Signed release APK asset missing.",
                                style = MaterialTheme.typography.labelSmall,
                                color = contentColor.copy(alpha = 0.85f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            if (isDownloading) onCancelDownload() else onDismiss()
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = if (isDownloading) "Cancel download" else "Dismiss update banner",
                            tint = contentColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                when (phase) {
                    is UpdateDownloadPhase.Downloading -> {
                        if (phase.progress != null) {
                            LinearProgressIndicator(
                                progress = { phase.progress },
                                color = accentColor,
                                trackColor = contentColor.copy(alpha = 0.18f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(end = 8.dp)
                            )
                        } else {
                            LinearProgressIndicator(
                                color = accentColor,
                                trackColor = contentColor.copy(alpha = 0.18f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(end = 8.dp)
                            )
                        }
                    }
                    is UpdateDownloadPhase.Verifying -> {
                        LinearProgressIndicator(
                            color = accentColor,
                            trackColor = contentColor.copy(alpha = 0.18f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 8.dp)
                        )
                    }
                    else -> Unit
                }
            }
        }
    }
}

internal fun formatBytesMb(bytes: Long): String {
    if (bytes <= 0L) return "0.0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(java.util.Locale.US, "%.1f MB", mb)
}
