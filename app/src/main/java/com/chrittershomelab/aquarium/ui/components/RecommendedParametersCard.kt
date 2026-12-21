package com.chrittershomelab.aquarium.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import com.chrittershomelab.aquarium.domain.EvaluatedParameter
import com.chrittershomelab.aquarium.domain.HardnessUnit
import com.chrittershomelab.aquarium.domain.ParameterConflict
import com.chrittershomelab.aquarium.domain.ParameterReadingStatus
import com.chrittershomelab.aquarium.domain.PlantNutrientSummary
import com.chrittershomelab.aquarium.domain.SpeciesCompatibility
import com.chrittershomelab.aquarium.domain.SpeciesCompatibilityStatus
import com.chrittershomelab.aquarium.domain.TankParameterCalculator
import com.chrittershomelab.aquarium.domain.TankParameterRecommendations
import com.chrittershomelab.aquarium.domain.WaterParameterKey
import com.chrittershomelab.aquarium.domain.model.DemandLevel
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.ui.theme.AquaTrackThemeTokens
import com.chrittershomelab.aquarium.ui.theme.StatusPalette

@Composable
fun parameterReadingPalette(status: ParameterReadingStatus): StatusPalette {
    val statuses = AquaTrackThemeTokens.statusColors
    return when (status) {
        ParameterReadingStatus.IN_RANGE -> statuses.optimal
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecommendedParametersCard(
    recommendations: TankParameterRecommendations?,
    latestLog: WaterLogEntity?,
    modifier: Modifier = Modifier,
    hardnessUnit: HardnessUnit = HardnessUnit.DEGREE_D,
    useCompactGrid: Boolean = false,
    cornerRadius: Dp = 12.dp,
    onConflictClick: ((List<ParameterConflict>) -> Unit)? = null
) {
    val statuses = AquaTrackThemeTokens.statusColors
    val evaluated = remember(recommendations, latestLog) {
        TankParameterCalculator.evaluateLog(recommendations, latestLog)
    }

    val hasConflicts = recommendations?.hasConflicts == true
    val headerBadge = when {
        recommendations == null || recommendations.totalActiveSpeciesCount == 0 ->
            "No Stock" to statuses.neutral
        hasConflicts ->
            "${recommendations.conflicts.size} Conflict${if (recommendations.conflicts.size == 1) "" else "s"}" to statuses.danger
        !recommendations.hasAnyRanges ->
            "Add Range Data" to statuses.neutral
        evaluated.any { it.status == ParameterReadingStatus.OUT_OF_RANGE } ->
            "Out of Range" to statuses.danger
        evaluated.any { it.status == ParameterReadingStatus.BORDERLINE } ->
            "Borderline" to statuses.caution
        evaluated.any { it.status == ParameterReadingStatus.IN_RANGE } ->
            "In Range" to statuses.optimal
        else ->
            "Sweet Spot" to statuses.moderate
    }

    val borderColor = if (hasConflicts ||
        evaluated.any { it.status == ParameterReadingStatus.OUT_OF_RANGE }
    ) {
        statuses.danger.accent.copy(alpha = 0.50f)
    } else if (evaluated.any { it.status == ParameterReadingStatus.BORDERLINE }) {
        statuses.caution.accent.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    val conflictClickModifier = if (recommendations != null && recommendations.hasConflicts && onConflictClick != null) {
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(role = Role.Button) { onConflictClick(recommendations.conflicts) }
    } else {
        Modifier
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (useCompactGrid) 16.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (useCompactGrid) 12.dp else 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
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
                    Column {
                        Text(
                            text = "Recommended Parameters",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (recommendations != null && recommendations.totalActiveSpeciesCount > 0) {
                            Text(
                                text = "Overlap across ${recommendations.speciesWithDataCount}/${recommendations.totalActiveSpeciesCount} residents & plants",
                                style = if (useCompactGrid) MaterialTheme.typography.bodySmall else MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                StatusBadge(
                    text = headerBadge.first,
                    palette = headerBadge.second,
                    modifier = conflictClickModifier
                )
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
                                    CompactParameterGridCell(
                                        item = item,
                                        hardnessUnit = hardnessUnit,
                                        modifier = Modifier.weight(1f),
                                        onConflictClick = if (item.range?.hasConflict == true && onConflictClick != null) {
                                            {
                                                val matching = recommendations.conflicts.filter { it.parameter == item.parameter }
                                                onConflictClick(matching.ifEmpty { recommendations.conflicts })
                                            }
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
                            EvaluatedParameterRow(item = item, hardnessUnit = hardnessUnit)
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
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Max NO₃  ≤ ${"%.0f".format(maxNo3)} ppm",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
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

            // Compatibility conflicts banner
            if (recommendations.hasConflicts) {
                val bannerShape = RoundedCornerShape(if (useCompactGrid) 14.dp else 10.dp)
                val bannerClickModifier = if (onConflictClick != null) {
                    Modifier
                        .clip(bannerShape)
                        .clickable(role = Role.Button) { onConflictClick(recommendations.conflicts) }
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
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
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
                                text = if (useCompactGrid && recommendations.conflicts.size == 1) {
                                    val c = recommendations.conflicts.first()
                                    val highRange = c.parameter.formatRange(c.highMinSpecies.min, c.highMinSpecies.max, hardnessUnit)
                                    val lowRange = c.parameter.formatRange(c.lowMaxSpecies.min, c.lowMaxSpecies.max, hardnessUnit)
                                    "${c.parameter.label} Conflict: ${c.lowMaxSpecies.commonName} needs $lowRange, while ${c.highMinSpecies.commonName} needs $highRange."
                                } else {
                                    "Compatibility Conflict Detected"
                                },
                                style = if (useCompactGrid && recommendations.conflicts.size == 1) {
                                    MaterialTheme.typography.bodySmall
                                } else {
                                    MaterialTheme.typography.labelMedium
                                },
                                fontWeight = FontWeight.Medium,
                                color = statuses.danger.content,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (!useCompactGrid || recommendations.conflicts.size > 1) {
                            recommendations.conflicts.forEach { conflict ->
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
                    Text(
                        text = range.formatTarget(hardnessUnit),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
    hardnessUnit: HardnessUnit
) {
    val range = item.range ?: return
    val palette = parameterReadingPalette(item.status)
    val statuses = AquaTrackThemeTokens.statusColors

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (range.hasConflict) {
            statuses.danger.container.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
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
                    modifier = Modifier.width(38.dp)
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
            formatPpmBand("NO₃", summary.targetNo3Min, summary.targetNo3Max, 0)?.let(this::add)
            formatPpmBand("PO₄", summary.targetPo4Min, summary.targetPo4Max, 1)?.let(this::add)
            formatPpmBand("K", summary.targetKMin, summary.targetKMax, 0)?.let(this::add)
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
                        species.no3Demand?.let { CompactSpecTag("NO₃", it.displayName, demandLevelPalette(it)) }
                        species.po4Demand?.let { CompactSpecTag("PO₄", it.displayName, demandLevelPalette(it)) }
                        species.kDemand?.let { CompactSpecTag("K", it.displayName, demandLevelPalette(it)) }
                        species.feDemand?.let { CompactSpecTag("Fe", it.displayName, demandLevelPalette(it)) }
                        species.traceDemand?.let { CompactSpecTag("Trace", it.displayName, demandLevelPalette(it)) }
                    }
                }

                val targetBands = buildList {
                    formatPpmBand("NO₃", species.targetNo3Min, species.targetNo3Max, 0)?.let(this::add)
                    formatPpmBand("PO₄", species.targetPo4Min, species.targetPo4Max, 1)?.let(this::add)
                    formatPpmBand("K", species.targetKMin, species.targetKMax, 0)?.let(this::add)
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
                        CompactSpecTag("Max NO₃", "≤${"%.0f".format(it)} ppm", statuses.neutral)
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

private fun formatPpmBand(label: String, min: Double?, max: Double?, decimals: Int): String? {
    if (min == null || max == null) return null
    val fmt = "%.${decimals}f"
    return "$label ${fmt.format(min)}–${fmt.format(max)} ppm"
}
