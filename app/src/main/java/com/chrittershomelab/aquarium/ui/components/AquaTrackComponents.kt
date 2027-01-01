package com.chrittershomelab.aquarium.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.chrittershomelab.aquarium.data.local.TankPhotoStorage
import com.chrittershomelab.aquarium.data.local.TankPhotoTransformMath
import com.chrittershomelab.aquarium.ui.theme.OceanAbyss
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.remote.SpeciesPhotoRepository
import com.chrittershomelab.aquarium.domain.BioloadCalculator
import com.chrittershomelab.aquarium.domain.BioloadColorTier
import com.chrittershomelab.aquarium.domain.BioloadVisualState
import com.chrittershomelab.aquarium.domain.OverstockingCoverageResult
import com.chrittershomelab.aquarium.domain.model.BioloadBreakdown
import com.chrittershomelab.aquarium.domain.model.FiltrationStatus
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.domain.resolveBioloadBannerVisibility
import com.chrittershomelab.aquarium.domain.resolveBioloadVisualState
import com.chrittershomelab.aquarium.ui.theme.AquaTrackThemeTokens
import com.chrittershomelab.aquarium.ui.theme.BioloadDangerBg
import com.chrittershomelab.aquarium.ui.theme.BioloadDangerText
import com.chrittershomelab.aquarium.ui.theme.BioloadFilterOffset
import com.chrittershomelab.aquarium.ui.theme.BioloadHighBg
import com.chrittershomelab.aquarium.ui.theme.BioloadHighText
import com.chrittershomelab.aquarium.ui.theme.BioloadPlantOffset
import com.chrittershomelab.aquarium.ui.theme.StatusPalette
import com.chrittershomelab.aquarium.ui.viewmodel.WaterHealthStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

const val EXPERIENCED_KEEPER_LABEL = "I'm an experienced fish keeper"
const val EXPERIENCED_KEEPER_CONFIRM_TEXT =
    "I understand the risks of overstocking (accelerated nitrate buildup, lower oxygen margin, and tighter maintenance requirements)."

/**
 * Maps a resolved [BioloadVisualState] to a Compose [StatusPalette] without duplicating
 * thresholds or hex colors. Both Home and Bioload consume this identically.
 */
@Composable
fun bioloadVisualStatePalette(visualState: BioloadVisualState): StatusPalette {
    val statuses = AquaTrackThemeTokens.statusColors
    if (visualState.statusLabel == "Unstocked") {
        return statuses.neutral
    }
    val accent = Color(visualState.accentArgb)
    return when (visualState.colorTier) {
        BioloadColorTier.DANGER -> StatusPalette(
            container = BioloadDangerBg,
            accent = accent,
            content = BioloadDangerText
        )
        BioloadColorTier.HIGH -> StatusPalette(
            container = BioloadHighBg,
            accent = accent,
            content = BioloadHighText
        )
        BioloadColorTier.CAUTION -> statuses.caution.copy(accent = accent)
        BioloadColorTier.OPTIMAL -> statuses.optimal.copy(accent = accent)
    }
}

/**
 * Convenience wrapper so callers passing raw [BioloadBreakdown] always go through
 * [resolveBioloadVisualState].
 */
fun BioloadBreakdown.toVisualState(isExperiencedAcknowledged: Boolean): BioloadVisualState =
    resolveBioloadVisualState(
        netPct = effectiveNitrogenLoadPct,
        grossPct = grossStockingPct,
        effectiveReductionPct = effectiveReductionPct,
        isExperiencedAcknowledged = isExperiencedAcknowledged,
        plantBarWidthPct = plantBarWidthPct,
        filterBarWidthPct = filterBarWidthPct,
        trackMaxPct = trackMaxPct,
        walstadBalanceStatus = walstadBalanceStatus
    )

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

@Composable
fun formatEffectiveVolumeLabel(breakdown: BioloadBreakdown): String {
    val volumeUnit = com.chrittershomelab.aquarium.ui.theme.LocalVolumeUnit.current
    val eff = BioloadCalculator.formatVolume(breakdown.effectiveVolumeGallons, volumeUnit)
    return if (breakdown.externalFilterWaterGallons > 0.0) {
        val ext = BioloadCalculator.formatVolume(breakdown.externalFilterWaterGallons, volumeUnit)
        "$eff effective (+$ext filter)"
    } else {
        "$eff effective"
    }
}

@Composable
fun waterHealthPalette(status: WaterHealthStatus): StatusPalette {
    val statuses = AquaTrackThemeTokens.statusColors
    return when (status) {
        WaterHealthStatus.NO_DATA -> statuses.neutral
        WaterHealthStatus.SETUP -> statuses.neutral
        WaterHealthStatus.CYCLING -> statuses.caution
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
    modifier: Modifier = Modifier,
    onAddTankClick: (() -> Unit)? = null,
    onEditTankClick: ((TankEntity) -> Unit)? = null,
    cornerRadius: Dp = 16.dp,
    showWaterTypeInSubtitle: Boolean = false,
    showInlineChevron: Boolean = false,
    showTankBanner: Boolean = false,
    latestTempF: Double? = null
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }
    val bannerFile = remember(selectedTank?.id, selectedTank?.photoFileName, selectedTank?.photoUpdatedAt, showTankBanner) {
        if (showTankBanner) {
            TankPhotoStorage.resolveDisplayFile(context, selectedTank?.photoFileName)
        } else {
            null
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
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
                        val volumeUnit = com.chrittershomelab.aquarium.ui.theme.LocalVolumeUnit.current
                        if (selectedTank != null) {
                            val subtitleText = if (showWaterTypeInSubtitle) {
                                val volumeText = BioloadCalculator.formatVolume(selectedTank.gallons, volumeUnit)
                                "$volumeText • ${selectedTank.waterType.displayName}"
                            } else {
                                val co2Label = if (!showTankBanner && selectedTank.isPlanted && selectedTank.hasCo2) " • CO₂" else ""
                                "${BioloadCalculator.formatVolume(selectedTank.gallons, volumeUnit)}$co2Label"
                            }
                            Text(
                                text = subtitleText,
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
                                        text = "${BioloadCalculator.formatVolume(tank.gallons, com.chrittershomelab.aquarium.ui.theme.LocalVolumeUnit.current)} • ${tank.waterType.displayName}",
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

            if ((onEditTankClick != null && selectedTank != null) || onAddTankClick != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onEditTankClick != null && selectedTank != null) {
                        IconButton(onClick = { onEditTankClick(selectedTank) }) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Edit tank",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (onAddTankClick != null) {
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

        if (showTankBanner && selectedTank != null) {
            if (bannerFile != null) {
                val bannerAspectRatio = remember(bannerFile.absolutePath, selectedTank.photoUpdatedAt) {
                    TankPhotoStorage.readImageAspectRatio(bannerFile)
                }
                val isPortraitBanner = TankPhotoTransformMath.isPortraitAspect(bannerAspectRatio)
                val bannerModifier = if (isPortraitBanner) {
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                        .height(320.dp)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                        .aspectRatio(TankPhotoTransformMath.CROP_ASPECT_RATIO)
                }
                val bannerRequest = ImageRequest.Builder(context)
                    .data(bannerFile)
                    .memoryCacheKey("${bannerFile.absolutePath}_${selectedTank.photoUpdatedAt}")
                    .diskCacheKey("${bannerFile.absolutePath}_${selectedTank.photoUpdatedAt}")
                    .crossfade(true)
                    .build()
                Box(
                    modifier = bannerModifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isPortraitBanner) OceanAbyss else Color.Transparent)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            RoundedCornerShape(14.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isPortraitBanner) {
                        // Dimmed ambient fill behind portrait tank photo so the full height is shown
                        AsyncImage(
                            model = bannerRequest,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(0.24f)
                        )
                        AsyncImage(
                            model = bannerRequest,
                            contentDescription = "${selectedTank.name} photo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        AsyncImage(
                            model = bannerRequest,
                            contentDescription = "${selectedTank.name} photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    // Subtle dark gradient scrim at bottom/edges for visual depth & legibility
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.62f to Color.Transparent,
                                    1f to OceanAbyss.copy(alpha = 0.6f)
                                )
                            )
                    )
                }
            }

            // Concise metadata strip beneath photo (or beneath header if no photo is set)
            val tempUnit = com.chrittershomelab.aquarium.ui.theme.LocalTemperatureUnit.current
            val tempStatus = TankPhotoTransformMath.formatTempLabel(latestTempF, tempUnit)
            val metadataText = if (selectedTank.isPlanted) {
                val co2Status = if (selectedTank.hasCo2) "Injected" else "Not Injected"
                val lightStatus = TankPhotoTransformMath.formatLightHours(selectedTank.lightHoursPerDay)
                "CO₂: $co2Status  •  Light: $lightStatus  •  Temp: $tempStatus"
            } else {
                "Temp: $tempStatus"
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = metadataText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        }
    }
}

@Composable
fun BioloadSegmentedBar(
    breakdown: BioloadBreakdown,
    visualState: BioloadVisualState,
    modifier: Modifier = Modifier,
    hasCo2: Boolean = false,
    height: Dp = 12.dp,
    showLegend: Boolean = true
) {
    val palette = bioloadVisualStatePalette(visualState)
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val plantColor = BioloadPlantOffset
    val filterColor = BioloadFilterOffset
    val tickColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
    val overCapDividerColor = Color.White

    val segments = visualState.barSegments
    val isOverCap = segments.isOverCap
    val capFraction = segments.capMarkerFraction
    val netLoad = breakdown.effectiveNitrogenLoadPct.coerceAtLeast(0.0)
    val plantOffset = breakdown.plantOffsetPercent.toDouble().coerceAtLeast(0.0)
    val filterOffset = breakdown.filtrationOffsetPercent.toDouble().coerceAtLeast(0.0)
    val combinedOffset = breakdown.effectiveReductionPct.coerceAtLeast(0.0)

    val netLabel = "%.1f".format(Locale.US, netLoad)
    val plantLabel = "%.1f".format(Locale.US, plantOffset)
    val filterLabel = "%.1f".format(Locale.US, filterOffset)
    val combinedLabel = "%.1f".format(Locale.US, combinedOffset)
    val trackMaxLabel = "${segments.trackMaxPct.roundToInt()}%"

    val description = buildString {
        append("Bioload bar scaled 0 to $trackMaxLabel: $netLabel% net bioload")
        if (plantOffset > 0.0) {
            append(", $plantLabel% plant offset")
            if (hasCo2) append(" with CO2")
        }
        if (filterOffset > 0.0) {
            append(", $filterLabel% filtration offset")
        }
        if (combinedOffset > 0.0) {
            append(", $combinedLabel% combined offset")
        }
        if (isOverCap) append(", scale exceeds 100% baseline")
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

            var cursorX = 0f

            // 1. Solid Net fill: 0f -> effectiveNitrogenLoadPct / trackMaxPct in accentColor
            val netWidth = (segments.netFraction * w).coerceIn(0f, w)
            if (netWidth > 0f) {
                drawRect(
                    color = palette.accent,
                    topLeft = Offset(cursorX, 0f),
                    size = Size(netWidth, h)
                )
                cursorX += netWidth
            }

            // 2. Hatched Plant segment: #5CA904 starting right where Net ends
            val plantWidth = (segments.plantFraction * w).coerceIn(0f, (w - cursorX).coerceAtLeast(0f))
            if (plantWidth > 0f && cursorX < w) {
                val addGap = cursorX > 0f && plantWidth > gapPx
                val drawStart = if (addGap) (cursorX + gapPx).coerceAtMost(w) else cursorX
                val drawW = (plantWidth - if (addGap) gapPx else 0f).coerceAtLeast(0f)
                val endX = (drawStart + drawW).coerceAtMost(w)
                val segW = (endX - drawStart).coerceAtLeast(0f)
                if (segW > 0f) {
                    drawHatchedSegment(
                        startX = drawStart,
                        width = segW,
                        height = h,
                        baseColor = plantColor.copy(alpha = 0.38f),
                        stripeColor = plantColor.copy(alpha = 0.90f)
                    )
                }
                cursorX = endX
            }

            // 3. Hatched Filter segment: #38BDF8 starting right where Plant ends
            val filterWidth = (segments.filterFraction * w).coerceIn(0f, (w - cursorX).coerceAtLeast(0f))
            if (filterWidth > 0f && cursorX < w) {
                val addGap = cursorX > 0f && filterWidth > gapPx
                val drawStart = if (addGap) (cursorX + gapPx).coerceAtMost(w) else cursorX
                val drawW = (filterWidth - if (addGap) gapPx else 0f).coerceAtLeast(0f)
                val endX = (drawStart + drawW).coerceAtMost(w)
                val segW = (endX - drawStart).coerceAtLeast(0f)
                if (segW > 0f) {
                    drawHatchedSegment(
                        startX = drawStart,
                        width = segW,
                        height = h,
                        baseColor = filterColor.copy(alpha = 0.38f),
                        stripeColor = filterColor.copy(alpha = 0.92f)
                    )
                }
            }

            // White vertical 100% tick marker overlaid so net > 100% visibly crosses past it.
            val tickStroke = 2.dp.toPx()
            val tickX = if (isOverCap) {
                (capFraction * w).coerceIn(tickStroke / 2f, w - tickStroke / 2f)
            } else {
                w - tickStroke / 2f
            }
            drawLine(
                color = if (isOverCap) overCapDividerColor else tickColor,
                start = Offset(tickX, 0f),
                end = Offset(tickX, h),
                strokeWidth = tickStroke
            )
        }

        // Scale anchor labels aligned to 10%-rounded trackMaxPct from BioloadMathEngine.
        if (isOverCap) {
            Layout(
                modifier = Modifier.fillMaxWidth(),
                content = {
                    Text(
                        text = "0%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    )
                    Text(
                        text = "100%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                    )
                    Text(
                        text = trackMaxLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    )
                }
            ) { measurables, constraints ->
                val loose = constraints.copy(minWidth = 0, minHeight = 0)
                val zeroP = measurables[0].measure(loose)
                val capP = measurables[1].measure(loose)
                val maxP = measurables[2].measure(loose)
                val width = constraints.maxWidth
                val heightPx = maxOf(zeroP.height, capP.height, maxP.height)
                val minGapPx = 6.dp.roundToPx()
                val maxX = (width - maxP.width).coerceAtLeast(0)
                val minCapX = zeroP.width + minGapPx
                val maxCapX = maxX - minGapPx - capP.width

                layout(width, heightPx) {
                    zeroP.placeRelative(0, (heightPx - zeroP.height) / 2)
                    maxP.placeRelative(maxX, (heightPx - maxP.height) / 2)
                    if (maxCapX >= minCapX) {
                        val idealCapX = (capFraction * width).roundToInt() - capP.width / 2
                        val capX = idealCapX.coerceIn(minCapX, maxCapX)
                        capP.placeRelative(capX, (heightPx - capP.height) / 2)
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "0%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                )
                Text(
                    text = "100%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                )
            }
        }

        if (showLegend) {
            // Consistent Net • Plant • Filter • Combined legend below the bar
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                BioloadLegendSwatch(color = palette.accent, label = "Net $netLabel%")
                Text(
                    text = "•",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                )
                BioloadLegendSwatch(
                    color = plantColor,
                    label = "Plant -$plantLabel%${if (hasCo2) " CO₂" else ""}"
                )
                Text(
                    text = "•",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                )
                BioloadLegendSwatch(
                    color = filterColor,
                    label = "Filter -$filterLabel%"
                )
                if (combinedOffset > 0.0) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    )
                    Text(
                        text = "Combined -$combinedLabel%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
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
    visualState: BioloadVisualState,
    coverage: OverstockingCoverageResult?,
    isExperiencedKeeper: Boolean,
    waterChangeBannerDismissedForTier: String?,
    onDismissWaterChangeTip: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val tierKey = coverage?.tierKey
    val isTipDismissed = tierKey != null && waterChangeBannerDismissedForTier == tierKey
    val message = when {
        coverage == null -> null
        isExperiencedKeeper -> coverage.managedAdvisoryMessage
        else -> coverage.standardRecommendationMessage
    }

    val visibility = resolveBioloadBannerVisibility(
        visualState = visualState,
        hasTipMessage = message != null,
        isTipDismissed = isTipDismissed
    )
    if (!visibility.showBanner || message == null) return

    val accent = Color(visualState.accentArgb)
    val bannerContainer: Color
    val bannerContent: Color
    val icon = when {
        visualState.isNetOverloaded && !isExperiencedKeeper -> Icons.Rounded.WarningAmber
        else -> Icons.Rounded.Info
    }

    when {
        visualState.isNetOverloaded && !isExperiencedKeeper -> {
            bannerContainer = BioloadDangerBg.copy(alpha = 0.72f)
            bannerContent = BioloadDangerText
        }
        visualState.isNetOverloaded && isExperiencedKeeper -> {
            bannerContainer = BioloadHighBg.copy(alpha = 0.72f)
            bannerContent = BioloadHighText
        }
        else -> {
            // Physical density > 100% with net <= 100%: subtle dynamic-color advisory tint (never critical red)
            bannerContainer = accent.copy(alpha = 0.12f)
            bannerContent = MaterialTheme.colorScheme.onSurface
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = bannerContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
    ) {
        // Optional water-change tip text; X only hides the tip text for the current tier
        // and never affects the Settings "I'm an experienced fish keeper" preference.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = bannerContent,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { onDismissWaterChangeTip(tierKey) },
                modifier = Modifier.size(26.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss water change tip",
                    tint = bannerContent.copy(alpha = 0.78f),
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}
