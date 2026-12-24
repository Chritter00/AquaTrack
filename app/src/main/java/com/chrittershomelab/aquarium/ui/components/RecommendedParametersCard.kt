package com.chrittershomelab.aquarium.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import com.chrittershomelab.aquarium.domain.CardSummarySeverity
import com.chrittershomelab.aquarium.domain.EvaluatedParameter
import com.chrittershomelab.aquarium.domain.HardnessUnit
import com.chrittershomelab.aquarium.domain.ParameterConflict
import com.chrittershomelab.aquarium.domain.ParameterReadingStatus
import com.chrittershomelab.aquarium.domain.PlantNutrientSummary
import com.chrittershomelab.aquarium.domain.SpeciesCompatibility
import com.chrittershomelab.aquarium.domain.SpeciesCompatibilityStatus
import com.chrittershomelab.aquarium.domain.TankParameterCalculator
import com.chrittershomelab.aquarium.domain.TankParameterRecommendations
import com.chrittershomelab.aquarium.domain.WaterChemistryLabels
import com.chrittershomelab.aquarium.domain.WaterParameterKey
import com.chrittershomelab.aquarium.domain.model.DemandLevel
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.ui.theme.AquaTrackThemeTokens
import com.chrittershomelab.aquarium.ui.theme.StatusPalette

@Composable
fun parameterReadingPalette(status: ParameterReadingStatus): StatusPalette {
    val statuses = AquaTrackThemeTokens.statusColors
    return when (status) {
        ParameterReadingStatus.IN_RANGE,
        ParameterReadingStatus.STABLE_MINOR_VARIANCE -> statuses.optimal
        ParameterReadingStatus.BORDERLINE -> statuses.caution
        ParameterReadingStatus.OUT_OF_RANGE -> statuses.danger
        ParameterReadingStatus.NO_DATA,
        ParameterReadingStatus.NO_TARGET -> statuses.neutral
    }
}

@Composable
fun demandLevelPalette(level: DemandLevel): StatusPalette {
    val statuses = AquaTrackThemeTokens.statusColors
    return when (level) {
        DemandLevel.LOW -> statuses.neutral
        DemandLevel.MEDIUM -> statuses.moderate
        DemandLevel.HIGH -> statuses.caution
    }
}

@Composable
fun speciesCompatibilityPalette(status: SpeciesCompatibilityStatus): StatusPalette {
    val statuses = AquaTrackThemeTokens.statusColors
    return when (status) {
        SpeciesCompatibilityStatus.MATCHES -> statuses.optimal
        SpeciesCompatibilityStatus.BORDERLINE -> statuses.caution
        SpeciesCompatibilityStatus.OUTSIDE -> statuses.danger
        SpeciesCompatibilityStatus.NO_DATA -> statuses.neutral
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun RecommendedParametersCard(
    recommendations: TankParameterRecommendations?,
    latestLog: WaterLogEntity?,
    modifier: Modifier = Modifier,
    recentLogs: List<WaterLogEntity> = emptyList(),
    hardnessUnit: HardnessUnit = HardnessUnit.DEGREE_D,
    useCompactGrid: Boolean = false,
    cornerRadius: Dp = 12.dp,
    dismissedConflictSignatures: Set<String> = emptySet(),
    onConflictClick: ((List<ParameterConflict>) -> Unit)? = null,
    onDismissConflicts: ((Set<String>) -> Unit)? = null
) {
    val statuses = AquaTrackThemeTokens.statusColors
    var showStabilityInfoSheet by remember { mutableStateOf(false) }
    var selectedTipItem by remember { mutableStateOf<EvaluatedParameter?>(null) }

    val activeConflicts = remember(recommendations, dismissedConflictSignatures) {
        recommendations?.conflicts?.filterNot { it.signature in dismissedConflictSignatures }.orEmpty()
    }
    val hasActiveConflicts = activeConflicts.isNotEmpty()
    var lastDisplayedConflicts by remember { mutableStateOf(activeConflicts) }
    if (activeConflicts.isNotEmpty()) {
        lastDisplayedConflicts = activeConflicts
    }

    val evaluated = remember(recommendations, latestLog) {
        TankParameterCalculator.evaluateLog(recommendations, latestLog)
    }
    val swingWarnings = remember(recentLogs) {
        TankParameterCalculator.detectSwings(recentLogs)
    }
    val cardSummary = remember(recommendations, evaluated, latestLog, swingWarnings, activeConflicts) {
        TankParameterCalculator.summarizeCardStatus(
            recommendations = recommendations,
            evaluated = evaluated,
            latestLog = latestLog,
            swingWarnings = swingWarnings,
            activeConflicts = activeConflicts
        )
    }

    val badgePalette = when (cardSummary.severity) {
        CardSummarySeverity.NEUTRAL -> statuses.neutral
        CardSummarySeverity.OPTIMAL -> statuses.optimal
        CardSummarySeverity.MODERATE -> statuses.moderate
        CardSummarySeverity.CAUTION -> statuses.caution
        CardSummarySeverity.DANGER -> statuses.danger
    }

    val borderColor = when (cardSummary.severity) {
        CardSummarySeverity.DANGER -> statuses.danger.accent.copy(alpha = 0.50f)
        CardSummarySeverity.CAUTION -> statuses.caution.accent.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    val conflictClickModifier = if (hasActiveConflicts && onConflictClick != null) {
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(role = Role.Button) { onConflictClick(activeConflicts) }
    } else {
        Modifier
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, borderColor)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val fontScale = LocalDensity.current.fontScale
            val isTightWidth = maxWidth / fontScale < 260.dp

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(if (useCompactGrid) 16.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(if (useCompactGrid) 12.dp else 10.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(if (isTightWidth) 6.dp else 2.dp)
                ) {
                    if (isTightWidth) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (!useCompactGrid) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(
                                text = "Recommended Parameters",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                softWrap = true,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(Modifier.width(2.dp))
                            IconButton(
                                onClick = { showStabilityInfoSheet = true },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = "About water parameter stability",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        StatusBadge(
                            text = cardSummary.label,
                            palette = badgePalette,
                            modifier = Modifier
                                .wrapContentWidth()
                                .then(conflictClickModifier)
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (!useCompactGrid) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tune,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text(
                                    text = "Recommended Parameters",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    softWrap = true,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(Modifier.width(2.dp))
                                IconButton(
                                    onClick = { showStabilityInfoSheet = true },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Info,
                                        contentDescription = "About water parameter stability",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            StatusBadge(
                                text = cardSummary.label,
                                palette = badgePalette,
                                modifier = Modifier
                                    .wrapContentWidth()
                                    .then(conflictClickModifier)
                            )
                        }
                    }
                    if (recommendations != null && recommendations.totalActiveSpeciesCount > 0) {
                        Text(
                            text = "Comfortable overlap across ${recommendations.speciesWithDataCount}/${recommendations.totalActiveSpeciesCount} species (not a strict target)",
                            style = if (useCompactGrid) MaterialTheme.typography.bodySmall else MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

            // Stability note banner
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Stability beats perfection — avoid chemical swings unless livestock show distress.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }

            // Recent swing warning banner
            if (swingWarnings.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(if (useCompactGrid) 12.dp else 8.dp),
                    color = statuses.caution.container.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, statuses.caution.accent.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = statuses.caution.accent,
                            modifier = Modifier
                                .size(16.dp)
                                .padding(top = 1.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Recent Parameter Swing",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = statuses.caution.content
                            )
                            swingWarnings.forEach { warning ->
                                Text(
                                    text = "${warning.describe(hardnessUnit)}. Check recent water changes or tap baseline before adding adjusters.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = statuses.caution.content
                                )
                            }
                        }
                    }
                }
            }

            if (recommendations == null || recommendations.totalActiveSpeciesCount == 0) {
                Text(
                    text = "Add fish, invertebrates, or plants to compute your tank's overlapping water chemistry sweet spot.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                return@Column
            }

            if (!recommendations.hasAnyRanges && recommendations.plantNutrients == null) {
                Text(
                    text = "Current residents don't have water parameter range data yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                return@Column
            }

            // Parameter rows (Temp, pH, GH, KH)
            if (evaluated.isNotEmpty()) {
                if (useCompactGrid) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        evaluated.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { item ->
                                    val isNonIdealChemistry = item.parameter in setOf(
                                        WaterParameterKey.PH,
                                        WaterParameterKey.GH,
                                        WaterParameterKey.KH
                                    ) && item.status in setOf(
                                        ParameterReadingStatus.STABLE_MINOR_VARIANCE,
                                        ParameterReadingStatus.BORDERLINE,
                                        ParameterReadingStatus.OUT_OF_RANGE
                                    )
                                    CompactParameterGridCell(
                                        item = item,
                                        hardnessUnit = hardnessUnit,
                                        modifier = Modifier.weight(1f),
                                        onConflictClick = if (item.range?.hasConflict == true && onConflictClick != null) {
                                            {
                                                val matching = recommendations.conflicts.filter { it.parameter == item.parameter }
                                                onConflictClick(matching.ifEmpty { recommendations.conflicts })
                                            }
                                        } else if (isNonIdealChemistry) {
                                            { selectedTipItem = item }
                                        } else null
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        evaluated.forEach { item ->
                            val isNonIdealChemistry = item.parameter in setOf(
                                WaterParameterKey.PH,
                                WaterParameterKey.GH,
                                WaterParameterKey.KH
                            ) && item.status in setOf(
                                ParameterReadingStatus.STABLE_MINOR_VARIANCE,
                                ParameterReadingStatus.BORDERLINE,
                                ParameterReadingStatus.OUT_OF_RANGE
                            )
                            EvaluatedParameterRow(
                                item = item,
                                hardnessUnit = hardnessUnit,
                                isTightWidth = isTightWidth,
                                onTapTip = if (isNonIdealChemistry) {
                                    { selectedTipItem = item }
                                } else null
                            )
                        }
                    }
                }
            }

            // Nitrate ceiling note (if fish/inverts define maxNitratePpm)
            if (!useCompactGrid) {
                recommendations.maxNitratePpm?.let { maxNo3 ->
                    val latestNo3 = latestLog?.nitratePpm
                    val no3Status = when {
                        latestNo3 == null -> ParameterReadingStatus.NO_DATA
                        latestNo3 <= maxNo3 -> ParameterReadingStatus.IN_RANGE
                        latestNo3 <= maxNo3 + 10.0 -> ParameterReadingStatus.BORDERLINE
                        else -> ParameterReadingStatus.OUT_OF_RANGE
                    }
                    val no3Palette = parameterReadingPalette(no3Status)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isTightWidth) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = WaterChemistryLabels.maxNitrate(maxNo3),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    softWrap = true,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                recommendations.maxNitrateDriverName?.let { driver ->
                                    Text(
                                        text = "Set by $driver",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (latestNo3 != null) {
                                    Row(
                                        modifier = Modifier.wrapContentWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "${"%.0f".format(latestNo3)} ppm",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = no3Palette.accent
                                        )
                                        StatusDotPill(text = no3Status.label, palette = no3Palette)
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = WaterChemistryLabels.maxNitrate(maxNo3),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        softWrap = true,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    recommendations.maxNitrateDriverName?.let { driver ->
                                        Text(
                                            text = "Set by $driver",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (latestNo3 != null) {
                                    Row(
                                        modifier = Modifier.wrapContentWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "${"%.0f".format(latestNo3)} ppm",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = no3Palette.accent
                                        )
                                        StatusDotPill(text = no3Status.label, palette = no3Palette)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Compatibility conflicts banner
            AnimatedVisibility(
                visible = hasActiveConflicts,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                val displayedConflicts = lastDisplayedConflicts
                if (displayedConflicts.isNotEmpty()) {
                    val bannerShape = RoundedCornerShape(if (useCompactGrid) 14.dp else 10.dp)
                    val bannerClickModifier = if (onConflictClick != null) {
                        Modifier
                            .clip(bannerShape)
                            .clickable(role = Role.Button) { onConflictClick(displayedConflicts) }
                    } else {
                        Modifier
                    }
                    Surface(
                        shape = bannerShape,
                        color = statuses.danger.container.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, statuses.danger.accent.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(bannerClickModifier)
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = 12.dp,
                                        top = 10.dp,
                                        bottom = 10.dp,
                                        end = if (onDismissConflicts != null) 44.dp else 12.dp
                                    ),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = statuses.danger.accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (useCompactGrid && displayedConflicts.size == 1) {
                                            val c = displayedConflicts.first()
                                            val highRange = c.parameter.formatRange(c.highMinSpecies.min, c.highMinSpecies.max, hardnessUnit)
                                            val lowRange = c.parameter.formatRange(c.lowMaxSpecies.min, c.lowMaxSpecies.max, hardnessUnit)
                                            "${c.parameter.label} Conflict: ${c.lowMaxSpecies.commonName} needs $lowRange, while ${c.highMinSpecies.commonName} needs $highRange."
                                        } else {
                                            "Compatibility Conflict Detected"
                                        },
                                        style = if (useCompactGrid && displayedConflicts.size == 1) {
                                            MaterialTheme.typography.bodySmall
                                        } else {
                                            MaterialTheme.typography.labelMedium
                                        },
                                        fontWeight = FontWeight.Medium,
                                        color = statuses.danger.content,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (!useCompactGrid || displayedConflicts.size > 1) {
                                    displayedConflicts.forEach { conflict ->
                                        val desc = if (useCompactGrid) {
                                            conflict.describe(hardnessUnit).replaceFirst(" conflict:", " Conflict:")
                                        } else {
                                            "• ${conflict.describe(hardnessUnit)}"
                                        }
                                        Text(
                                            text = desc,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = statuses.danger.content
                                        )
                                    }
                                }
                                if (onConflictClick != null) {
                                    Text(
                                        text = "Tap to highlight conflicting species below",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statuses.danger.accent.copy(alpha = 0.9f)
                                    )
                                }
                            }

                            if (onDismissConflicts != null) {
                                IconButton(
                                    onClick = {
                                        onDismissConflicts(displayedConflicts.map { it.signature }.toSet())
                                    },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Dismiss conflict warning",
                                        tint = statuses.danger.content.copy(alpha = 0.85f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Plant nutrient summary
            if (!useCompactGrid) {
                recommendations.plantNutrients?.let { nutrients ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    TankPlantNutrientSummarySection(summary = nutrients)
                }
            }
            }
        }
    }

    if (showStabilityInfoSheet) {
        ModalBottomSheet(onDismissRequest = { showStabilityInfoSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Why Stability Beats Exact Targets",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "The ranges shown here represent a comfortable overlap for your species, not a strict mandate to hit an exact number.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Chemical pH, GH, and KH adjusters often cause rapid swings, deplete carbonate hardness (KH), and stress fish and shrimp far more than living slightly outside a textbook band.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Consistent water changes matched to your tap water baseline are usually safer and more sustainable. Only consider chemical adjustments if livestock show clear distress or you are remineralizing RO/DI water.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = { showStabilityInfoSheet = false }) {
                        Text("Got it")
                    }
                }
            }
        }
    }

    selectedTipItem?.let { tipItem ->
        AlertDialog(
            onDismissRequest = { selectedTipItem = null },
            title = {
                Text("${tipItem.parameter.label}: Stability-First Tip")
            },
            text = {
                val rangeText = tipItem.range?.formatTarget(hardnessUnit) ?: "the overlap"
                val loggedText = tipItem.loggedValue?.let {
                    tipItem.parameter.formatValue(it, hardnessUnit)
                } ?: "your reading"
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "$loggedText is outside $rangeText (${tipItem.status.label}).",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Before reaching for chemical additives, check your water-change routine and test your tap water baseline. Most fish adapt better to steady parameters than sudden corrections.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Also confirm ${WaterChemistryLabels.AMMONIA} and ${WaterChemistryLabels.NITRITE} are 0 ppm, and watch livestock behavior for stress.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedTipItem = null }) {
                    Text("Got it")
                }
            }
        )
    }
}

@Composable
private fun CompactParameterGridCell(
    item: EvaluatedParameter,
    hardnessUnit: HardnessUnit,
    modifier: Modifier = Modifier,
    onConflictClick: (() -> Unit)? = null
) {
    val range = item.range ?: return
    val statuses = AquaTrackThemeTokens.statusColors
    val palette = parameterReadingPalette(item.status)
    val cellShape = RoundedCornerShape(14.dp)
    val clickMod = if (onConflictClick != null) {
        Modifier
            .clip(cellShape)
            .clickable(role = Role.Button, onClick = onConflictClick)
    } else {
        Modifier
    }

    val statusLabel = when {
        range.hasConflict -> "Conflict detected"
        item.loggedValue == null -> "Not Logged"
        item.status == ParameterReadingStatus.IN_RANGE -> {
            "${item.parameter.formatValue(item.loggedValue, hardnessUnit)} • In Range"
        }
        item.status == ParameterReadingStatus.STABLE_MINOR_VARIANCE -> {
            "${item.parameter.formatValue(item.loggedValue, hardnessUnit)} • Stable"
        }
        item.loggedValue > range.max -> {
            "${item.parameter.formatValue(item.loggedValue, hardnessUnit)} • High"
        }
        item.loggedValue < range.min -> {
            "${item.parameter.formatValue(item.loggedValue, hardnessUnit)} • Low"
        }
        else -> "${item.parameter.formatValue(item.loggedValue, hardnessUnit)} • ${item.status.label}"
    }

    Surface(
        shape = cellShape,
        color = if (range.hasConflict) {
            statuses.danger.container.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            1.dp,
            if (range.hasConflict) statuses.danger.accent.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = modifier.then(clickMod)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.parameter.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!range.hasConflict) {
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = range.formatTarget(hardnessUnit),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
            StatusDotPill(
                text = statusLabel,
                palette = if (range.hasConflict) statuses.danger else palette
            )
        }
    }
}

@Composable
private fun EvaluatedParameterRow(
    item: EvaluatedParameter,
    hardnessUnit: HardnessUnit,
    isTightWidth: Boolean = false,
    onTapTip: (() -> Unit)? = null
) {
    val range = item.range ?: return
    val palette = parameterReadingPalette(item.status)
    val statuses = AquaTrackThemeTokens.statusColors
    val rowShape = RoundedCornerShape(8.dp)
    val clickMod = if (onTapTip != null) {
        Modifier
            .clip(rowShape)
            .clickable(role = Role.Button, onClick = onTapTip)
    } else {
        Modifier
    }

    Surface(
        shape = rowShape,
        color = if (range.hasConflict) {
            statuses.danger.container.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        modifier = Modifier
            .fillMaxWidth()
            .then(clickMod)
    ) {
        if (isTightWidth) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = item.parameter.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.widthIn(min = 38.dp)
                    )
                    Text(
                        text = range.formatTarget(hardnessUnit),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (range.hasConflict) statuses.danger.accent else MaterialTheme.colorScheme.onSurface
                    )
                }
                when {
                    range.hasConflict -> {
                        StatusDotPill(text = "Conflict", palette = statuses.danger)
                    }
                    item.loggedValue != null -> {
                        Row(
                            modifier = Modifier.wrapContentWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = item.parameter.formatValue(item.loggedValue, hardnessUnit),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.accent
                            )
                            StatusDotPill(text = item.status.label, palette = palette)
                        }
                    }
                    else -> {
                        Text(
                            text = "Not logged",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = item.parameter.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.widthIn(min = 38.dp)
                    )
                    Text(
                        text = range.formatTarget(hardnessUnit),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (range.hasConflict) statuses.danger.accent else MaterialTheme.colorScheme.onSurface
                    )
                }

                when {
                    range.hasConflict -> {
                        StatusDotPill(text = "Conflict", palette = statuses.danger)
                    }
                    item.loggedValue != null -> {
                        Row(
                            modifier = Modifier.wrapContentWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = item.parameter.formatValue(item.loggedValue, hardnessUnit),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.accent
                            )
                            StatusDotPill(text = item.status.label, palette = palette)
                        }
                    }
                    else -> {
                        Text(
                            text = "Not logged",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TankPlantNutrientSummarySection(summary: PlantNutrientSummary) {
    val statuses = AquaTrackThemeTokens.statusColors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Eco,
                contentDescription = null,
                tint = statuses.optimal.accent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Plant Nutrient Focus",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }

        Text(
            text = summary.fertilizationFocus,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            summary.peakLightDemand?.let {
                CompactSpecTag("Light", it.displayName, statuses.neutral)
            }
            summary.highestCo2Requirement?.let {
                CompactSpecTag("CO₂", it.displayName, if (it.severity >= 2) statuses.caution else statuses.neutral)
            }
            summary.peakNo3Demand?.let { CompactSpecTag("N", it.displayName, demandLevelPalette(it)) }
            summary.peakPo4Demand?.let { CompactSpecTag("P", it.displayName, demandLevelPalette(it)) }
            summary.peakKDemand?.let { CompactSpecTag("K", it.displayName, demandLevelPalette(it)) }
            summary.peakFeDemand?.let { CompactSpecTag("Fe", it.displayName, demandLevelPalette(it)) }
            summary.peakTraceDemand?.let { CompactSpecTag("Trace", it.displayName, demandLevelPalette(it)) }
        }

        val targetBands = buildList {
            WaterChemistryLabels.formatPpmBand(WaterChemistryLabels.NITRATE, summary.targetNo3Min, summary.targetNo3Max, 0)?.let(this::add)
            WaterChemistryLabels.formatPpmBand(WaterChemistryLabels.PHOSPHATE, summary.targetPo4Min, summary.targetPo4Max, 1)?.let(this::add)
            WaterChemistryLabels.formatPpmBand(WaterChemistryLabels.POTASSIUM, summary.targetKMin, summary.targetKMax, 0)?.let(this::add)
        }
        if (targetBands.isNotEmpty()) {
            Text(
                text = "Targets: ${targetBands.joinToString(" • ")}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        summary.notes.forEach { note ->
            Text(
                text = "• $note",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SpeciesCompatibilityBadge(
    compatibility: SpeciesCompatibility,
    modifier: Modifier = Modifier
) {
    if (compatibility.status == SpeciesCompatibilityStatus.NO_DATA) return
    val palette = speciesCompatibilityPalette(compatibility.status)
    val label = compatibility.detail ?: compatibility.status.label
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = palette.container,
        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (compatibility.status == SpeciesCompatibilityStatus.MATCHES) {
                    Icons.Rounded.CheckCircle
                } else {
                    Icons.Rounded.WarningAmber
                },
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = palette.content
            )
        }
    }
}

/**
 * Displays the structured "Nutrient & Care Profile" for plants and water parameter ranges
 * for fish/invertebrates inside the Species Catalog detail card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpeciesCareProfileSection(
    species: SpeciesEntity,
    modifier: Modifier = Modifier,
    hardnessUnit: HardnessUnit = HardnessUnit.DEGREE_D
) {
    val statuses = AquaTrackThemeTokens.statusColors
    val hasWaterRanges = (species.tempMinF != null && species.tempMaxF != null) ||
        (species.phMin != null && species.phMax != null) ||
        (species.ghMin != null && species.ghMax != null) ||
        (species.khMin != null && species.khMax != null) ||
        (species.tdsMin != null && species.tdsMax != null) ||
        species.maxNitratePpm != null

    val hasPlantProfile = species.category == SpeciesCategory.PLANT && (
        species.feedingType != null ||
            species.lightDemand != null ||
            species.co2Required != null ||
            species.no3Demand != null ||
            species.po4Demand != null ||
            species.kDemand != null ||
            species.feDemand != null ||
            species.traceDemand != null ||
            species.isFloater ||
            species.isEpiphyte
        )

    if (!hasWaterRanges && !hasPlantProfile) return

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (species.category == SpeciesCategory.PLANT) {
                    "Nutrient & Care Profile"
                } else {
                    "Water Parameter Ranges"
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (hasPlantProfile) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    species.feedingType?.let {
                        CompactSpecTag("Feeding", it.displayName, statuses.optimal)
                    }
                    species.lightDemand?.let {
                        CompactSpecTag("Light", it.displayName, statuses.moderate)
                    }
                    species.co2Required?.let {
                        CompactSpecTag("CO₂", it.displayName, if (it.severity >= 2) statuses.caution else statuses.neutral)
                    }
                    if (species.isFloater) {
                        CompactSpecTag("Type", "Floater", statuses.moderate)
                    }
                    if (species.isEpiphyte) {
                        CompactSpecTag("Epiphyte", "Don't bury rhizome", statuses.caution)
                    }
                }

                val hasNutrients = species.no3Demand != null ||
                    species.po4Demand != null ||
                    species.kDemand != null ||
                    species.feDemand != null ||
                    species.traceDemand != null
                if (hasNutrients) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        species.no3Demand?.let { CompactSpecTag(WaterChemistryLabels.NITRATE, it.displayName, demandLevelPalette(it)) }
                        species.po4Demand?.let { CompactSpecTag(WaterChemistryLabels.PHOSPHATE, it.displayName, demandLevelPalette(it)) }
                        species.kDemand?.let { CompactSpecTag("K", it.displayName, demandLevelPalette(it)) }
                        species.feDemand?.let { CompactSpecTag("Fe", it.displayName, demandLevelPalette(it)) }
                        species.traceDemand?.let { CompactSpecTag("Trace", it.displayName, demandLevelPalette(it)) }
                    }
                }

                val targetBands = buildList {
                    WaterChemistryLabels.formatPpmBand(WaterChemistryLabels.NITRATE, species.targetNo3Min, species.targetNo3Max, 0)?.let(this::add)
                    WaterChemistryLabels.formatPpmBand(WaterChemistryLabels.PHOSPHATE, species.targetPo4Min, species.targetPo4Max, 1)?.let(this::add)
                    WaterChemistryLabels.formatPpmBand(WaterChemistryLabels.POTASSIUM, species.targetKMin, species.targetKMax, 0)?.let(this::add)
                }
                if (targetBands.isNotEmpty()) {
                    Text(
                        text = "Targets: ${targetBands.joinToString(" • ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (hasWaterRanges) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (species.tempMinF != null && species.tempMaxF != null) {
                        CompactSpecTag(
                            "Temp",
                            WaterParameterKey.TEMP_F.formatRange(species.tempMinF, species.tempMaxF),
                            statuses.neutral
                        )
                    }
                    if (species.phMin != null && species.phMax != null) {
                        CompactSpecTag(
                            "pH",
                            WaterParameterKey.PH.formatRange(species.phMin, species.phMax),
                            statuses.neutral
                        )
                    }
                    if (species.ghMin != null && species.ghMax != null) {
                        CompactSpecTag(
                            "GH",
                            WaterParameterKey.GH.formatRange(species.ghMin, species.ghMax, hardnessUnit),
                            statuses.neutral
                        )
                    }
                    if (species.khMin != null && species.khMax != null) {
                        CompactSpecTag(
                            "KH",
                            WaterParameterKey.KH.formatRange(species.khMin, species.khMax, hardnessUnit),
                            statuses.neutral
                        )
                    }
                    if (species.tdsMin != null && species.tdsMax != null) {
                        CompactSpecTag(
                            "TDS",
                            WaterParameterKey.TDS.formatRange(species.tdsMin, species.tdsMax),
                            statuses.neutral
                        )
                    }
                    species.maxNitratePpm?.let {
                        CompactSpecTag("Max ${WaterChemistryLabels.NITRATE}", WaterChemistryLabels.maxNitrateCompact(it), statuses.neutral)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusDotPill(text: String, palette: StatusPalette) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = palette.container,
        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(palette.accent)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = palette.content
            )
        }
    }
}

@Composable
private fun CompactSpecTag(label: String, value: String, palette: StatusPalette) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = palette.container.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = palette.accent,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall,
                color = palette.content
            )
        }
    }
}
