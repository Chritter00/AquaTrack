package com.chrittershomelab.aquarium.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.domain.HardnessUnit
import com.chrittershomelab.aquarium.domain.ParameterReadingStatus
import com.chrittershomelab.aquarium.domain.PlantNutrientSummary
import com.chrittershomelab.aquarium.domain.SpeciesCompatibility
import com.chrittershomelab.aquarium.domain.SpeciesCompatibilityStatus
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TankPlantNutrientSummarySection(summary: PlantNutrientSummary) {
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

        val macroEntries = buildList {
            summary.peakNo3Demand?.let { add("N" to it) }
            summary.peakPo4Demand?.let { add("P" to it) }
            summary.peakKDemand?.let { add("K" to it) }
        }
        val groupedMacros = macroEntries.groupBy(
            keySelector = { it.second },
            valueTransform = { it.first }
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            summary.peakLightDemand?.let {
                CompactSpecTag("Light", it.displayName, statuses.neutral)
            }
            summary.highestCo2Requirement?.let {
                CompactSpecTag("CO₂", it.displayName, if (it.severity >= 2) statuses.caution else statuses.neutral)
            }
            groupedMacros.forEach { (level, labels) ->
                CompactSpecTag(labels.joinToString("/"), level.compactLabel(), demandLevelPalette(level))
            }
            summary.peakFeDemand?.let { CompactSpecTag("Fe", it.compactLabel(), demandLevelPalette(it)) }
            summary.peakTraceDemand?.let { CompactSpecTag("Trace", it.compactLabel(), demandLevelPalette(it)) }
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

        if (summary.notes.isNotEmpty()) {
            var notesExpanded by rememberSaveable { mutableStateOf(false) }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { notesExpanded = !notesExpanded }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Care Notes (${summary.notes.size})",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    imageVector = if (notesExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (notesExpanded) "Collapse care notes" else "Expand care notes",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
            AnimatedVisibility(
                visible = notesExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier.padding(top = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    summary.notes.forEach { note ->
                        Text(
                            text = "• $note",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun DemandLevel.compactLabel(): String = when (this) {
    DemandLevel.MEDIUM -> "Med"
    else -> displayName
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
                            WaterParameterKey.TEMP_F.formatRange(
                                species.tempMinF,
                                species.tempMaxF,
                                hardnessUnit,
                                com.chrittershomelab.aquarium.ui.theme.LocalTemperatureUnit.current
                            ),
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
