package com.chrittershomelab.aquarium.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ImageNotSupported
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.SetMeal
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.remote.SpeciesPhotoRepository
import com.chrittershomelab.aquarium.domain.BioloadCalculator
import com.chrittershomelab.aquarium.domain.OverstockingCoverageResult
import com.chrittershomelab.aquarium.domain.OverstockingCoverageState
import com.chrittershomelab.aquarium.domain.model.BioloadBreakdown
import com.chrittershomelab.aquarium.domain.model.BioloadStatus
import com.chrittershomelab.aquarium.domain.model.FiltrationStatus
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.domain.model.TankSizePreset
import com.chrittershomelab.aquarium.ui.theme.AquaTrackThemeTokens
import com.chrittershomelab.aquarium.ui.theme.BioloadFilterOffset
import com.chrittershomelab.aquarium.ui.theme.StatusPalette
import com.chrittershomelab.aquarium.ui.viewmodel.WaterHealthStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val EXPERIENCED_KEEPER_LABEL = "I'm an experienced fish keeper"
const val EXPERIENCED_KEEPER_CONFIRM_TEXT =
    "I understand the risks of overstocking (accelerated nitrate buildup, lower oxygen margin, and tighter maintenance requirements)."

@Composable
fun bioloadStatusPalette(
    status: BioloadStatus,
    isExperiencedKeeper: Boolean = false,
    overstockingCoverage: OverstockingCoverageResult? = null
): StatusPalette {
    val statuses = AquaTrackThemeTokens.statusColors
    return when (status) {
        BioloadStatus.UNSTOCKED -> statuses.neutral
        BioloadStatus.OPTIMAL -> statuses.optimal
        BioloadStatus.MODERATE -> statuses.moderate
        BioloadStatus.ELEVATED -> statuses.caution
        BioloadStatus.OVERSTOCKED -> {
            if (isExperiencedKeeper) {
                if (overstockingCoverage?.needsAttention == true) {
                    statuses.caution
                } else {
                    statuses.moderate
                }
            } else {
                statuses.danger
            }
        }
    }
}

fun bioloadStatusBadgeText(
    breakdown: BioloadBreakdown,
    isExperiencedKeeper: Boolean
): String {
    return if (breakdown.status == BioloadStatus.OVERSTOCKED && isExperiencedKeeper) {
        OverstockingCoverageResult.MANAGED_BADGE_LABEL
    } else {
        breakdown.statusLabel
    }
}

@Composable
fun filtrationStatusPalette(status: FiltrationStatus): StatusPalette {
    val statuses = AquaTrackThemeTokens.statusColors
    return when (status) {
        FiltrationStatus.NONE -> statuses.neutral
        FiltrationStatus.UNDER_FILTERED -> statuses.danger
        FiltrationStatus.ADEQUATE -> statuses.caution
        FiltrationStatus.OPTIMAL -> statuses.optimal
        FiltrationStatus.HIGH_FLOW -> statuses.moderate
    }
}

@Composable
fun turnoverRateColor(turnoverRate: Double, hasActiveFilters: Boolean): Color {
    val statuses = AquaTrackThemeTokens.statusColors
    if (!hasActiveFilters) return statuses.neutral.accent
    return when {
        turnoverRate < BioloadCalculator.MIN_TURNOVER_TARGET -> statuses.danger.accent
        turnoverRate < BioloadCalculator.OPTIMAL_TURNOVER_MIN -> statuses.caution.accent
        turnoverRate <= BioloadCalculator.OPTIMAL_TURNOVER_MAX -> statuses.optimal.accent
        else -> statuses.moderate.accent
    }
}

fun formatEffectiveVolumeLabel(breakdown: BioloadBreakdown): String {
    val eff = BioloadCalculator.formatVolumeGal(breakdown.effectiveVolumeGallons)
    return if (breakdown.externalFilterWaterGallons > 0.0) {
        val ext = BioloadCalculator.formatVolumeGal(breakdown.externalFilterWaterGallons)
        "$eff gal effective (+$ext gal filter)"
    } else {
        "$eff gal effective"
    }
}

@Composable
fun waterHealthPalette(status: WaterHealthStatus): StatusPalette {
    val statuses = AquaTrackThemeTokens.statusColors
    return when (status) {
        WaterHealthStatus.NO_DATA -> statuses.neutral
        WaterHealthStatus.SAFE -> statuses.optimal
        WaterHealthStatus.WATCH -> statuses.caution
        WaterHealthStatus.ALERT -> statuses.danger
    }
}

@Composable
fun StatusBadge(
    text: String,
    palette: StatusPalette,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = palette.container,
        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.65f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = palette.content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun TankSelectorBar(
    tanks: List<TankEntity>,
    selectedTank: TankEntity?,
    onSelectTank: (Long) -> Unit,
    onAddTankClick: () -> Unit,
    onEditTankClick: (TankEntity) -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    showWaterTypeInSubtitle: Boolean = false,
    showInlineChevron: Boolean = false
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = if (showInlineChevron) 12.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = tanks.isNotEmpty()) { menuExpanded = true }
                        .padding(vertical = 4.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!showInlineChevron) {
                        Icon(
                            imageVector = Icons.Rounded.WaterDrop,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = selectedTank?.name ?: "No Tank Configured",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = if (showInlineChevron) FontWeight.SemiBold else FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (showInlineChevron && tanks.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Switch Tank",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (selectedTank != null) {
                            val preset = TankSizePreset.fromKey(selectedTank.sizePreset)
                            val presetLabel = preset?.let { " • ${it.shortLabel}" }.orEmpty()
                            val waterTypeLabel = if (showWaterTypeInSubtitle) " • ${selectedTank.waterType.displayName}" else ""
                            val co2Label = if (selectedTank.hasCo2) " • CO₂" else ""
                            val dims = if (showWaterTypeInSubtitle) {
                                "${selectedTank.lengthIn.toInt()}\"×${selectedTank.widthIn.toInt()}\"×${selectedTank.heightIn.toInt()}\""
                            } else {
                                "${selectedTank.lengthIn.toInt()}×${selectedTank.widthIn.toInt()}×${selectedTank.heightIn.toInt()}\""
                            }
                            Text(
                                text = "${selectedTank.gallons.toInt()} gal ($dims)$presetLabel$waterTypeLabel$co2Label",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = if (showWaterTypeInSubtitle) 2 else 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (!showInlineChevron && tanks.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Switch Tank",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    tanks.forEach { tank ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = tank.name,
                                        fontWeight = if (tank.id == selectedTank?.id) FontWeight.Bold else FontWeight.Normal
                                    )
                                    Text(
                                        text = "${tank.gallons.toInt()} gal • ${tank.waterType.displayName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            onClick = {
                                menuExpanded = false
                                onSelectTank(tank.id)
                            }
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectedTank != null) {
                    IconButton(onClick = { onEditTankClick(selectedTank) }) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit tank",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onAddTankClick) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "New tank",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun BioloadSegmentedBar(
    breakdown: BioloadBreakdown,
    modifier: Modifier = Modifier,
    hasCo2: Boolean = false,
    height: Dp = 12.dp
) {
    val palette = bioloadStatusPalette(breakdown.status)
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val plantColor = MaterialTheme.colorScheme.tertiary
    val filterColor = BioloadFilterOffset
    val tickColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)

    val grossLoad = breakdown.fishLoadPercent.coerceAtLeast(0f)
    val netLoad = breakdown.netBioloadPercent.coerceAtLeast(0f)
    val plantOffset = breakdown.plantOffsetPercent.coerceAtLeast(0f)
    val filterOffset = breakdown.filtrationOffsetPercent.coerceAtLeast(0f)
    val stackedTotal = netLoad + plantOffset + filterOffset
    val maxScale = maxOf(100f, grossLoad, stackedTotal)

    val description = buildString {
        append("Bioload breakdown: ${breakdown.netBioloadPercent}% net load")
        append(" from ${breakdown.fishLoadPercent}% fish and invert load")
        if (plantOffset > 0f) {
            append(", minus ${breakdown.plantOffsetPercent}% plant offset")
            if (hasCo2) append(" with CO2")
        }
        if (filterOffset > 0f) {
            append(", minus ${breakdown.filtrationOffsetPercent}% filtration offset")
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape(999.dp))
                .semantics { contentDescription = description }
        ) {
            val w = size.width
            val h = size.height
            val gapPx = 1.5.dp.toPx()

            drawRect(color = trackColor, size = size)

            if (stackedTotal > 0f) {
                val netWidth = (netLoad / maxScale) * w
                val plantWidth = (plantOffset / maxScale) * w
                val filterWidth = (filterOffset / maxScale) * w

                var cursorX = 0f

                // Net active bioload (solid status accent)
                if (netWidth > 0f) {
                    drawRect(
                        color = palette.accent,
                        topLeft = Offset(cursorX, 0f),
                        size = Size(netWidth, h)
                    )
                    cursorX += netWidth
                }

                // Plant offset (hatched kelp green)
                if (plantWidth > 0f) {
                    if (cursorX > 0f && plantWidth > gapPx) {
                        cursorX += gapPx
                    }
                    val drawW = (plantWidth - if (cursorX > netWidth) gapPx else 0f).coerceAtLeast(1.5.dp.toPx())
                    val endX = (cursorX + drawW).coerceAtMost(w)
                    val segW = (endX - cursorX).coerceAtLeast(0f)
                    if (segW > 0f) {
                        drawHatchedSegment(
                            startX = cursorX,
                            width = segW,
                            height = h,
                            baseColor = plantColor.copy(alpha = 0.38f),
                            stripeColor = plantColor.copy(alpha = 0.90f)
                        )
                    }
                    cursorX = endX
                }

                // Filter offset (hatched pelagic blue)
                if (filterWidth > 0f) {
                    val addGap = cursorX > 0f && filterWidth > gapPx
                    if (addGap) {
                        cursorX += gapPx
                    }
                    val drawW = (filterWidth - if (addGap) gapPx else 0f).coerceAtLeast(1.5.dp.toPx())
                    val endX = (cursorX + drawW).coerceAtMost(w)
                    val segW = (endX - cursorX).coerceAtLeast(0f)
                    if (segW > 0f) {
                        drawHatchedSegment(
                            startX = cursorX,
                            width = segW,
                            height = h,
                            baseColor = filterColor.copy(alpha = 0.38f),
                            stripeColor = filterColor.copy(alpha = 0.92f)
                        )
                    }
                }
            }

            // 100% tank capacity boundary marker when gross load exceeds 100%
            if (maxScale > 100f) {
                val capX = ((100f / maxScale) * w).coerceIn(1f, w - 1f)
                drawLine(
                    color = tickColor,
                    start = Offset(capX, 0f),
                    end = Offset(capX, h),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }

        // Compact visual legend so each segment is readable at a glance
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BioloadLegendSwatch(color = palette.accent, label = "Net ${breakdown.netBioloadPercent}%")
            BioloadLegendSwatch(
                color = plantColor,
                label = "Plant -${breakdown.plantOffsetPercent}%${if (hasCo2) " CO₂" else ""}"
            )
            BioloadLegendSwatch(
                color = filterColor,
                label = "Filter -${breakdown.filtrationOffsetPercent}%"
            )
            if (maxScale > 100f) {
                Spacer(Modifier.weight(1f))
                Text(
                    text = "| 100% cap",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHatchedSegment(
    startX: Float,
    width: Float,
    height: Float,
    baseColor: Color,
    stripeColor: Color
) {
    drawRect(
        color = baseColor,
        topLeft = Offset(startX, 0f),
        size = Size(width, height)
    )
    val step = 6.dp.toPx()
    val stroke = 1.6.dp.toPx()
    clipRect(left = startX, top = 0f, right = startX + width, bottom = height) {
        var x = startX - height
        while (x < startX + width + height) {
            drawLine(
                color = stripeColor,
                start = Offset(x, height),
                end = Offset(x + height, 0f),
                strokeWidth = stroke
            )
            x += step
        }
    }
}

@Composable
private fun BioloadLegendSwatch(
    color: Color,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
fun SpeciesThumbnail(
    species: SpeciesEntity,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    showPhotoStatusBadge: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val statuses = AquaTrackThemeTokens.statusColors
    val fallbackIcon = when (species.category) {
        SpeciesCategory.FISH -> Icons.Rounded.SetMeal
        SpeciesCategory.PLANT -> Icons.Rounded.Eco
        SpeciesCategory.INVERTEBRATE -> Icons.Rounded.BugReport
    }
    val localFile = remember(species.cachedImageUri) {
        SpeciesPhotoRepository.resolveLocalPhotoFile(context, species.cachedImageUri)
    }
    val hasValidLocalPhoto = localFile != null
    val imageModel: Any? = remember(species.cachedImageUri, localFile) {
        when {
            localFile != null -> localFile
            !species.cachedImageUri.isNullOrBlank() &&
                (species.cachedImageUri.startsWith("http://") || species.cachedImageUri.startsWith("https://")) ->
                species.cachedImageUri
            else -> null
        }
    }

    val isVerified = species.photoVerified && (!showPhotoStatusBadge || hasValidLocalPhoto)
    val borderColor = when {
        isVerified -> statuses.optimal.accent.copy(alpha = 0.7f)
        showPhotoStatusBadge && hasValidLocalPhoto -> statuses.caution.accent.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    val clickModifier = if (onClick != null) {
        val label = when {
            isVerified -> "Verified photo for ${species.commonName}. Tap to change"
            hasValidLocalPhoto -> "Cached photo for ${species.commonName}. Tap to verify"
            else -> "No photo for ${species.commonName}. Tap to add"
        }
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(size)
            .then(clickModifier),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(
                    width = 1.dp,
                    color = borderColor,
                    shape = RoundedCornerShape(12.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (imageModel == null) {
                Icon(
                    imageVector = fallbackIcon,
                    contentDescription = species.commonName,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                    modifier = Modifier.size(size * 0.48f)
                )
            } else {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(imageModel)
                        .crossfade(true)
                        .build(),
                    contentDescription = species.commonName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                    loading = {
                        Box(
                            modifier = Modifier.matchParentSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(size * 0.4f)
                            )
                        }
                    },
                    error = {
                        Box(
                            modifier = Modifier.matchParentSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BrokenImage,
                                contentDescription = "Photo unavailable",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(size * 0.44f)
                            )
                        }
                    }
                )
            }
        }
        when {
            isVerified -> {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Photo verified",
                    tint = statuses.optimal.accent,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(2.dp)
                        .size(18.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainer, CircleShape)
                        .padding(1.dp)
                )
            }

            showPhotoStatusBadge && hasValidLocalPhoto -> {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(2.dp)
                        .size(16.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainer, CircleShape)
                        .border(1.dp, statuses.caution.accent.copy(alpha = 0.85f), CircleShape)
                        .semantics { contentDescription = "Photo cached, tap to verify" },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(statuses.caution.accent, CircleShape)
                    )
                }
            }

            showPhotoStatusBadge -> {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(2.dp)
                        .size(18.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainer, CircleShape)
                        .border(1.dp, statuses.neutral.accent.copy(alpha = 0.65f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ImageNotSupported,
                        contentDescription = "No cached photo",
                        tint = statuses.neutral.accent,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyTankPlaceholder(
    onCreateTankClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WaterDrop,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = "Create Your First Aquarium",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = "Add tank dimensions and water type to calculate footprint-based bioload, track water logs, and schedule maintenance offline.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = onCreateTankClick) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Add Aquarium")
            }
        }
    }
}

fun formatShortDateTime(millis: Long): String {
    val formatter = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
    return formatter.format(Date(millis))
}

fun formatRelativeDue(nextDueMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
    val diffHours = ((nextDueMillis - nowMillis) / 3_600_000L)
    return when {
        diffHours < -24 -> "Overdue ${(-diffHours / 24)}d"
        diffHours < 0 -> "Overdue ${(-diffHours).coerceAtLeast(1)}h"
        diffHours < 24 -> if (diffHours == 0L) "Due now" else "Due in ${diffHours}h"
        else -> "Due in ${(diffHours + 12) / 24}d"
    }
}

@Composable
fun ExperiencedKeeperConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(EXPERIENCED_KEEPER_LABEL) },
        text = {
            Text(
                text = EXPERIENCED_KEEPER_CONFIRM_TEXT,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text("I Understand")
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
fun OverstockingCoverageBanner(
    coverage: OverstockingCoverageResult,
    isExperiencedKeeper: Boolean,
    showOverrideButton: Boolean,
    onRequestEnableExperiencedKeeper: () -> Unit,
    onDismissOverrideButton: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!coverage.isOverstocked) return
    val statuses = AquaTrackThemeTokens.statusColors

    val bannerPalette = when {
        !isExperiencedKeeper -> statuses.danger
        coverage.state == OverstockingCoverageState.COVERED -> statuses.moderate
        else -> statuses.caution
    }
    val icon = when {
        !isExperiencedKeeper -> Icons.Rounded.WarningAmber
        coverage.state == OverstockingCoverageState.COVERED -> Icons.Rounded.CheckCircle
        coverage.state == OverstockingCoverageState.NITRATE_ELEVATED -> Icons.Rounded.WarningAmber
        else -> Icons.Rounded.Info
    }
    val message = if (isExperiencedKeeper) {
        coverage.managedAdvisoryMessage
    } else {
        coverage.standardRecommendationMessage
    } ?: return

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = bannerPalette.container.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, bannerPalette.accent.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = bannerPalette.accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = bannerPalette.content
                )
            }

            if (!isExperiencedKeeper && showOverrideButton) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onRequestEnableExperiencedKeeper,
                        border = BorderStroke(1.dp, bannerPalette.accent.copy(alpha = 0.65f)),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 10.dp,
                            vertical = 4.dp
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = EXPERIENCED_KEEPER_LABEL,
                            style = MaterialTheme.typography.labelSmall,
                            color = bannerPalette.content,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismissOverrideButton,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss experienced keeper button",
                            tint = bannerPalette.content.copy(alpha = 0.8f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
