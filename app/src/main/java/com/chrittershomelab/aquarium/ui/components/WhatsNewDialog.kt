package com.chrittershomelab.aquarium.ui.components

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.chrittershomelab.aquarium.updater.ChangelogBlock
import com.chrittershomelab.aquarium.updater.ChangelogDialogMode
import com.chrittershomelab.aquarium.updater.ChangelogReleaseItem
import com.chrittershomelab.aquarium.updater.ChangelogSanitizer
import com.chrittershomelab.aquarium.updater.WhatsNewDialogState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsNewDialog(
    state: WhatsNewDialogState,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden }
    )
    val scrollState = rememberScrollState()
    val isScrollable = scrollState.maxValue > 0
    val context = LocalContext.current
    val containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val isPostUpdate = state.mode == ChangelogDialogMode.POST_UPDATE
    val currentDisplayVersion = state.currentVersionName.removePrefix("v").removePrefix("V")
    val previousDisplayVersion = state.previousVersionName?.removePrefix("v")?.removePrefix("V")

    val dialogTitle = when {
        !isPostUpdate -> "Changelog"
        state.newReleases.size > 1 -> "What's New in AquaTrack"
        else -> "What's New in AquaTrack v$currentDisplayVersion"
    }

    val dialogSubtitle = when {
        !isPostUpdate -> "Installed: v$currentDisplayVersion"
        !previousDisplayVersion.isNullOrBlank() && state.newReleases.size > 1 ->
            "Updated v$previousDisplayVersion → v$currentDisplayVersion (${state.newReleases.size} releases)"
        !previousDisplayVersion.isNullOrBlank() ->
            "Updated from v$previousDisplayVersion"
        else -> null
    }

    ModalBottomSheet(
        onDismissRequest = {},
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = null,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        val versionTapDetector = remember { RapidTapDetector(requiredTaps = 5, windowMillis = 3000L) }
        var showDevTankBadge by remember { mutableStateOf(false) }
        var splashTriggerId by remember { mutableLongStateOf(0L) }

        Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.94f)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(top = 20.dp, bottom = 16.dp)
        ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = dialogTitle,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            AnimatedVisibility(visible = showDevTankBadge) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color(0xFF0A4F42),
                                    border = BorderStroke(1.dp, Color(0xFF2EE6B8).copy(alpha = 0.7f))
                                ) {
                                    Text(
                                        text = "Developer's Tank",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFFA6FFE4),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        if (!dialogSubtitle.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = dialogSubtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.clickable(
                                    interactionSource = null,
                                    indication = null
                                ) {
                                    if (versionTapDetector.registerTap()) {
                                        showDevTankBadge = !showDevTankBadge
                                        splashTriggerId = System.nanoTime()
                                        if (showDevTankBadge) {
                                            Toast.makeText(
                                                context,
                                                "This aquarium is now the property of Alterra Corporation. Please log your debt.",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                            )
                        }
                    }
                    if (!isPostUpdate) {
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = onRefresh,
                            enabled = !state.isRefreshing,
                            modifier = Modifier.size(36.dp)
                        ) {
                            if (state.isRefreshing) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh changelog",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .aquaVerticalScrollbar(
                            scrollState = scrollState,
                            endPadding = 2.dp,
                            topInset = 0.dp,
                            bottomInset = 0.dp,
                            alwaysVisible = true
                        )
                ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(end = if (isScrollable) 12.dp else 0.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!state.errorMessage.isNullOrBlank() && state.hasReleases) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.errorMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (!state.hasReleases) {
                        ChangelogEmptyState(
                            isRefreshing = state.isRefreshing,
                            errorMessage = state.errorMessage,
                            onRetry = onRefresh
                        )
                    } else {
                        if (state.newReleases.isNotEmpty()) {
                            state.newReleases.forEach { release ->
                                ChangelogReleaseCard(
                                    item = release,
                                    highlighted = isPostUpdate
                                )
                            }
                        }

                        if (state.newReleases.isNotEmpty() && state.previousReleases.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HorizontalDivider(
                                    modifier = Modifier.weight(1f),
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                                Text(
                                    text = "Previous Versions",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                HorizontalDivider(
                                    modifier = Modifier.weight(1f),
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            }
                        }

                        state.previousReleases.forEach { release ->
                            ChangelogReleaseCard(
                                item = release,
                                highlighted = false
                            )
                        }
                    }
                }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = scrollState.canScrollForward,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.BottomCenter)
                    ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = if (isScrollable) 12.dp else 0.dp)
                            .height(40.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, containerColor)
                                )
                            ),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
                            tonalElevation = 2.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Scroll for more",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        if (isPostUpdate) {
                            Toast.makeText(
                                context,
                                "You can view the changelog anytime in Settings.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                        onDismiss()
                    }
                ) {
                    Text(if (isPostUpdate) "Got It" else "Close")
                }
            }

            ChangelogSplashOverlay(
                triggerId = splashTriggerId,
                modifier = Modifier.matchParentSize()
            )
        }
        }
    }

@Composable
private fun ChangelogReleaseCard(
    item: ChangelogReleaseItem,
    highlighted: Boolean
) {
    var expanded by remember(item.tagName, item.defaultExpanded) {
        mutableStateOf(item.defaultExpanded)
    }
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "changelog_arrow_rotation"
    )
    val cardColor = if (highlighted) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val borderStroke = if (highlighted) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    }
    val formattedDate = remember(item.publishedAt) {
        formatReleaseDate(item.publishedAt)
    }
    val displayTitle = item.title
        .takeIf { it.isNotBlank() && !it.equals(item.tagName, ignoreCase = true) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cardColor,
        border = borderStroke,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = item.tagName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (highlighted) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.isNew) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "New",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                                )
                            }
                        }
                        if (item.isPrerelease) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest
                            ) {
                                Text(
                                    text = "Alpha",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }

                    val metaParts = buildList {
                        if (!displayTitle.isNullOrBlank() &&
                            !displayTitle.equals("AquaTrack ${item.tagName}", ignoreCase = true)
                        ) {
                            add(displayTitle)
                        }
                        if (!formattedDate.isNullOrBlank()) {
                            add(formattedDate)
                        }
                    }
                    if (metaParts.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = metaParts.joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse release notes" else "Expand release notes",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(arrowRotation)
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    HorizontalDivider(
                        color = if (highlighted) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        }
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    ChangelogBlocksContent(blocks = item.blocks)
                }
            }
        }
    }
}

@Composable
private fun ChangelogBlocksContent(blocks: List<ChangelogBlock>) {
    val boldColor = MaterialTheme.colorScheme.onSurface
    val bodyColor = MaterialTheme.colorScheme.onSurfaceVariant

    blocks.forEachIndexed { index, block ->
        when (block) {
            is ChangelogBlock.Heading -> {
                Text(
                    text = block.text,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = if (index == 0) 0.dp else 8.dp)
                )
            }

            is ChangelogBlock.Bullet -> {
                val annotatedText = remember(block, boldColor, bodyColor) {
                    val segments = block.segments.ifEmpty {
                        ChangelogSanitizer.parseBulletSegments(block.text)
                    }
                    buildAnnotatedString {
                        segments.forEach { segment ->
                            if (segment.isBold) {
                                withStyle(
                                    SpanStyle(
                                        fontWeight = FontWeight.SemiBold,
                                        color = boldColor
                                    )
                                ) {
                                    append(segment.text)
                                }
                            } else {
                                withStyle(
                                    SpanStyle(
                                        fontWeight = FontWeight.Normal,
                                        color = bodyColor
                                    )
                                ) {
                                    append(segment.text)
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = annotatedText,
                        style = MaterialTheme.typography.bodySmall,
                        color = bodyColor,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            is ChangelogBlock.Paragraph -> {
                Text(
                    text = block.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = bodyColor
                )
            }
        }
    }
}

@Composable
private fun ChangelogEmptyState(
    isRefreshing: Boolean,
    errorMessage: String?,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (isRefreshing) {
            CircularProgressIndicator(
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = "Loading release history…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        } else {
            Text(
                text = errorMessage
                    ?: "No cached release notes yet. Connect to the internet and tap refresh to load the full changelog.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            FilledTonalButton(
                onClick = onRetry,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Retry")
            }
        }
    }
}

private val RELEASE_DATE_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

private fun formatReleaseDate(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    return runCatching {
        Instant.parse(raw.trim())
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .format(RELEASE_DATE_FORMATTER)
    }.getOrElse {
        raw.trim().take(10).takeIf { it.matches(Regex("""\d{4}-\d{2}-\d{2}""")) }
    }
}
