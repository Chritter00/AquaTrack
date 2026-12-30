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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.ui.unit.sp
import com.chrittershomelab.aquarium.data.local.entity.WaterChangeEntity
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import java.util.concurrent.TimeUnit
import com.chrittershomelab.aquarium.domain.EvaluatedParameter
import com.chrittershomelab.aquarium.domain.HardnessUnit
import com.chrittershomelab.aquarium.domain.ParameterConflict
import com.chrittershomelab.aquarium.domain.ParameterReadingStatus
import com.chrittershomelab.aquarium.domain.SweetSpotRange
import com.chrittershomelab.aquarium.domain.TankParameterCalculator
import com.chrittershomelab.aquarium.domain.TankParameterRecommendations
import com.chrittershomelab.aquarium.domain.WaterChemistryLabels
import com.chrittershomelab.aquarium.domain.WaterParameterKey
import com.chrittershomelab.aquarium.domain.model.TankStage
import com.chrittershomelab.aquarium.ui.theme.AquaTrackThemeTokens
import com.chrittershomelab.aquarium.ui.theme.StatusPalette
import com.chrittershomelab.aquarium.ui.viewmodel.WaterHealthStatus
import com.chrittershomelab.aquarium.ui.viewmodel.WaterLogsViewModel

/**
 * Unified "Water Parameters" card for the Home (Dashboard) screen.
 * Merges the latest logged readings and species-recommended targets into a single card.
 */
@Composable
fun HomeWaterParametersCard(
    latestLog: WaterLogEntity?,
    recommendations: TankParameterRecommendations?,
    hardnessUnit: HardnessUnit,
    cornerRadius: Dp = 20.dp,
    dismissedConflictSignatures: Set<String> = emptySet(),
    latestWaterChange: WaterChangeEntity? = null,
    tankStage: TankStage = TankStage.ESTABLISHED,
    cyclingStartedAt: Long? = null,
    onMarkAsCycled: (() -> Unit)? = null,
    onLogNewTestClick: () -> Unit,
    onLogWaterChangeClick: (() -> Unit)? = null,
    onLogParameterClick: (WaterParameterKey) -> Unit,
    onOpenWaterLogsTab: () -> Unit,
    onConflictClick: ((List<ParameterConflict>) -> Unit)? = null,
    onDismissConflicts: ((Set<String>) -> Unit)? = null
) {
    val statuses = AquaTrackThemeTokens.statusColors
    var showStabilityInfoSheet by remember { mutableStateOf(false) }
    var showMarkAsCycledDialog by remember { mutableStateOf(false) }
    var selectedTipItem by remember { mutableStateOf<EvaluatedParameter?>(null) }

    val activeConflicts = remember(recommendations?.conflicts, dismissedConflictSignatures) {
        recommendations?.conflicts
            ?.filter { it.signature !in dismissedConflictSignatures }
            .orEmpty()
    }
    var lastDisplayedConflicts by remember { mutableStateOf(activeConflicts) }
    if (activeConflicts.isNotEmpty()) {
        lastDisplayedConflicts = activeConflicts
    }

    val evaluatedEnv = remember(recommendations, latestLog) {
        val rec = recommendations
        listOf(
            WaterParameterKey.TEMP_F to rec?.temperature,
            WaterParameterKey.PH to rec?.ph,
            WaterParameterKey.GH to rec?.gh,
            WaterParameterKey.KH to rec?.kh
        ).map { (key, range) ->
            val value = latestLog?.let { extractLogValue(it, key) }
            val status = TankParameterCalculator.evaluateReading(
                parameter = key,
                value = value,
                range = range,
                ammoniaPpm = latestLog?.ammoniaPpm,
                nitritePpm = latestLog?.nitritePpm
            )
            EvaluatedParameter(parameter = key, range = range, loggedValue = value, status = status)
        }
    }

    val maxNo3 = recommendations?.maxNitratePpm ?: 40.0
    val headerStatus = resolveHomeHeaderStatus(
        latestLog = latestLog,
        evaluatedEnv = evaluatedEnv,
        maxNo3 = maxNo3,
        activeConflictCount = activeConflicts.size,
        tankStage = tankStage,
        statuses = statuses
    )

    val cycleDay = remember(tankStage, cyclingStartedAt) {
        if (tankStage == TankStage.CYCLING && cyclingStartedAt != null) {
            TimeUnit.MILLISECONDS.toDays((System.currentTimeMillis() - cyclingStartedAt).coerceAtLeast(0L)) + 1L
        } else {
            null
        }
    }
    val readyToMarkAsCycled = tankStage == TankStage.CYCLING &&
        latestLog != null &&
        latestLog.ammoniaPpm == 0.0 &&
        latestLog.nitritePpm == 0.0

    val subtitleText = buildString {
        if (tankStage == TankStage.CYCLING) {
            if (cycleDay != null) {
                append("Day ")
                append(cycleDay)
                append(" • ")
            }
            if (latestLog != null && (latestLog.ammoniaPpm > 0.0 || latestLog.nitritePpm > 0.0)) {
                append("NH₃/NO₂ expected while cycling")
            } else if (latestLog != null) {
                append("Logged ")
                append(formatShortDateTime(latestLog.timestampMillis))
            } else {
                append("Cycling in progress")
            }
        } else {
            if (latestLog != null) {
                append("Logged ")
                append(formatShortDateTime(latestLog.timestampMillis))
            } else {
                append("No tests recorded yet")
            }
            if (recommendations != null && recommendations.totalActiveSpeciesCount > 0) {
                append(" • ")
                append(recommendations.speciesWithDataCount)
                append("/")
                append(recommendations.totalActiveSpeciesCount)
                append(" species")
            }
        }
    }

    Card(
        onClick = onOpenWaterLogsTab,
        shape = RoundedCornerShape(cornerRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Water Parameters",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Spacer(Modifier.width(8.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        StatusBadge(text = headerStatus.first, palette = headerStatus.second)
                        IconButton(
                            onClick = { showStabilityInfoSheet = true },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = "Stability guidance",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                LastWaterChangeStatPill(latestWaterChange = latestWaterChange)
            }

            // Section 1: Safety pills (NH3, NO2, NO3)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "SAFETY (TARGET: NH₃ 0 ppm / NO₂ 0 ppm / NO₃ <${"%.0f".format(maxNo3)} ppm)",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        lineHeight = 13.sp
                    ),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.2.sp,
                    maxLines = 2
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val nh3Color = resolveAmmoniaDotColor(latestLog?.ammoniaPpm)
                    val no2Color = resolveNitriteDotColor(latestLog?.nitritePpm)
                    val no3Color = resolveNitrateDotColor(
                        ppm = latestLog?.nitratePpm,
                        maxSafePpm = recommendations?.maxNitratePpm
                    )

                    HomeSafetyPill(
                        name = "Ammonia",
                        symbol = "NH₃",
                        value = latestLog?.let { "%.2f".format(it.ammoniaPpm) } ?: "--",
                        dotColor = nh3Color,
                        modifier = Modifier.weight(1f)
                    )
                    HomeSafetyPill(
                        name = "Nitrite",
                        symbol = "NO₂",
                        value = latestLog?.let { "%.2f".format(it.nitritePpm) } ?: "--",
                        dotColor = no2Color,
                        modifier = Modifier.weight(1f)
                    )
                    HomeSafetyPill(
                        name = "Nitrate",
                        symbol = "NO₃",
                        value = latestLog?.let { "%.0f".format(it.nitratePpm) } ?: "--",
                        dotColor = no3Color,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (tankStage == TankStage.CYCLING && onMarkAsCycled != null) {
                    val promptBg = if (readyToMarkAsCycled) {
                        statuses.optimal.accent.copy(alpha = 0.14f)
                    } else {
                        Color(0xFF004D56).copy(alpha = 0.30f)
                    }
                    val promptBorder = if (readyToMarkAsCycled) {
                        statuses.optimal.accent.copy(alpha = 0.55f)
                    } else {
                        Color(0xFF26C6DA).copy(alpha = 0.35f)
                    }
                    val promptText = when {
                        readyToMarkAsCycled && latestLog.nitratePpm > 0.0 ->
                            "Readings hit 0/0 with NO₃ present — ready to mark as cycled?"
                        readyToMarkAsCycled ->
                            "Readings hit 0/0 — ready to mark as cycled?"
                        else ->
                            "Ammonia and nitrite readings are expected while cycling."
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = promptBg,
                        border = BorderStroke(1.dp, promptBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = promptText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            TextButton(
                                onClick = { showMarkAsCycledDialog = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "Mark as Cycled",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (readyToMarkAsCycled) statuses.optimal.accent else Color(0xFF4DD0E1),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Section 2: Environment & Hardness rows (Temp, pH, GH, KH)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "ENVIRONMENT & HARDNESS",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.5.sp
                )
                evaluatedEnv.forEach { item ->
                    val isNonIdealChemistry = item.parameter in setOf(
                        WaterParameterKey.PH,
                        WaterParameterKey.GH,
                        WaterParameterKey.KH
                    ) && item.status in setOf(
                        ParameterReadingStatus.STABLE_MINOR_VARIANCE,
                        ParameterReadingStatus.BORDERLINE,
                        ParameterReadingStatus.OUT_OF_RANGE
                    )
                    val rowClickAction: (() -> Unit)? = when {
                        item.range?.hasConflict == true && onConflictClick != null -> {
                            {
                                val matching = recommendations?.conflicts
                                    ?.filter { it.parameter == item.parameter }
                                    .orEmpty()
                                onConflictClick(matching.ifEmpty { recommendations?.conflicts.orEmpty() })
                            }
                        }
                        isNonIdealChemistry -> {
                            { selectedTipItem = item }
                        }
                        else -> null
                    }
                    HomeEnvironmentParameterRow(
                        item = item,
                        hardnessUnit = hardnessUnit,
                        onLogClick = { onLogParameterClick(item.parameter) },
                        onRowClick = rowClickAction
                    )
                }
            }

            // Compatibility conflicts banner (dismissible)
            CompatibilityConflictsBanner(
                visible = activeConflicts.isNotEmpty(),
                displayedConflicts = lastDisplayedConflicts,
                hardnessUnit = hardnessUnit,
                compact = true,
                onConflictClick = onConflictClick,
                onDismissConflicts = onDismissConflicts
            )

            // Footer action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onLogNewTestClick,
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = if (onLogWaterChangeClick != null) Modifier.weight(1f) else Modifier
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Log New Test",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (onLogWaterChangeClick != null) {
                    FilledTonalButton(
                        onClick = onLogWaterChangeClick,
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFF004D56).copy(alpha = 0.55f),
                            contentColor = Color(0xFF4DD0E1)
                        ),
                        border = BorderStroke(1.dp, Color(0xFF26C6DA).copy(alpha = 0.4f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WaterDrop,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "+ Log WC",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    TextButton(
                        onClick = onOpenWaterLogsTab,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "View Logs & Trends",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    if (showStabilityInfoSheet) {
        StabilityGuidanceBottomSheet(onDismiss = { showStabilityInfoSheet = false })
    }

    if (showMarkAsCycledDialog && onMarkAsCycled != null) {
        AlertDialog(
            onDismissRequest = { showMarkAsCycledDialog = false },
            title = { Text("Mark as Cycled?") },
            text = {
                Text(
                    "Mark this tank as established? Future ammonia or nitrite readings will trigger Toxic Spike alerts."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showMarkAsCycledDialog = false
                        onMarkAsCycled()
                    }
                ) {
                    Text("Mark as Cycled")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMarkAsCycledDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    selectedTipItem?.let { tipItem ->
        ParameterTipDialog(
            item = tipItem,
            hardnessUnit = hardnessUnit,
            onDismiss = { selectedTipItem = null }
        )
    }
}

private val UnmeasuredDotColor = Color(0xFF9E9E9E)

private val AmmoniaColorStops = listOf(
    0.0 to Color(0xFFFDE83A),
    0.25 to Color(0xFFF4F232),
    0.50 to Color(0xFFCBE043),
    1.0 to Color(0xFF8EC548),
    2.0 to Color(0xFF43A647),
    4.0 to Color(0xFF1B8F4E),
    8.0 to Color(0xFF2F6E49)
)

private val NitriteColorStops = listOf(
    0.0 to Color(0xFFB2E5F2),
    0.25 to Color(0xFF8C97BF),
    0.50 to Color(0xFF7E5C9B),
    1.0 to Color(0xFF794282),
    2.0 to Color(0xFF75336F),
    5.0 to Color(0xFF602454)
)

private val NitrateColorStops = listOf(
    0.0 to Color(0xFFFDE818),
    5.0 to Color(0xFFE5A926),
    10.0 to Color(0xFFDC762E),
    20.0 to Color(0xFFE06B37),
    40.0 to Color(0xFFD23B2B),
    80.0 to Color(0xFFBE2E2D),
    160.0 to Color(0xFF8D282C)
)

private val NitrateRatioStops = listOf(
    0.0 to Color(0xFFFDE818),
    0.25 to Color(0xFFE5A926),
    0.50 to Color(0xFFDC762E),
    1.0 to Color(0xFFE06B37),
    1.5 to Color(0xFFD23B2B),
    2.0 to Color(0xFFBE2E2D),
    3.0 to Color(0xFF8D282C)
)

private fun interpolateColorRamp(value: Double, stops: List<Pair<Double, Color>>): Color {
    if (value <= stops.first().first) return stops.first().second
    if (value >= stops.last().first) return stops.last().second

    for (i in 0 until stops.lastIndex) {
        val (startValue, startColor) = stops[i]
        val (endValue, endColor) = stops[i + 1]
        if (value <= endValue) {
            val fraction = ((value - startValue) / (endValue - startValue)).toFloat().coerceIn(0f, 1f)
            return lerp(startColor, endColor, fraction)
        }
    }
    return stops.last().second
}

internal fun resolveAmmoniaDotColor(ppm: Double?): Color {
    if (ppm == null) return UnmeasuredDotColor
    return interpolateColorRamp(ppm, AmmoniaColorStops)
}

internal fun resolveNitriteDotColor(ppm: Double?): Color {
    if (ppm == null) return UnmeasuredDotColor
    return interpolateColorRamp(ppm, NitriteColorStops)
}

internal fun resolveNitrateDotColor(ppm: Double?, maxSafePpm: Double?): Color {
    if (ppm == null) return UnmeasuredDotColor
    return if (maxSafePpm != null && maxSafePpm > 0.0) {
        val ratio = (ppm / maxSafePpm).coerceAtLeast(0.0)
        interpolateColorRamp(ratio, NitrateRatioStops)
    } else {
        interpolateColorRamp(ppm, NitrateColorStops)
    }
}

@Composable
private fun HomeSafetyPill(
    name: String,
    symbol: String,
    value: String,
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Text(
                text = buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium,
                            fontSize = 10.sp
                        )
                    ) {
                        append("$symbol ")
                    }
                    withStyle(
                        SpanStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    ) {
                        append(value)
                    }
                    withStyle(
                        SpanStyle(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Normal,
                            fontSize = 10.sp
                        )
                    ) {
                        append(" ppm")
                    }
                },
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun HomeEnvironmentParameterRow(
    item: EvaluatedParameter,
    hardnessUnit: HardnessUnit,
    onLogClick: () -> Unit,
    onRowClick: (() -> Unit)?
) {
    val statuses = AquaTrackThemeTokens.statusColors
    val range = item.range
    val rowShape = RoundedCornerShape(12.dp)
    val clickMod = if (onRowClick != null) {
        Modifier
            .clip(rowShape)
            .clickable(role = Role.Button, onClick = onRowClick)
    } else {
        Modifier
    }

    val temperatureUnit = com.chrittershomelab.aquarium.ui.theme.LocalTemperatureUnit.current
    val currentText = item.loggedValue?.let {
        item.parameter.formatValue(it, hardnessUnit, temperatureUnit)
    } ?: "--"

    val targetText = when {
        range == null -> "Target: --"
        range.hasConflict -> "Target: Conflict"
        else -> "Target: ${range.formatTarget(hardnessUnit, temperatureUnit)}"
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(clickMod),
        shape = rowShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = 1.dp,
            color = if (range?.hasConflict == true) {
                statuses.danger.accent.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = item.parameter.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(36.dp),
                maxLines = 1
            )
            Text(
                text = currentText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = if (item.loggedValue != null) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                },
                modifier = Modifier.widthIn(min = 50.dp),
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = targetText,
                style = MaterialTheme.typography.labelSmall.copy(lineHeight = 14.sp),
                color = if (range?.hasConflict == true) {
                    statuses.danger.accent
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.weight(1f),
                maxLines = 2,
                softWrap = true
            )

            when {
                item.loggedValue == null -> {
                    LogParameterChip(onClick = onLogClick)
                }
                range?.hasConflict == true -> {
                    CompactStatusPill(text = "Conflict", palette = statuses.danger)
                }
                range == null -> {
                    CompactStatusPill(text = "Logged", palette = statuses.neutral)
                }
                else -> {
                    val direction = resolveWaterLogStatusLabel(item)
                    val palette = parameterReadingPalette(item.status)
                    CompactStatusPill(text = direction, palette = palette)
                }
            }
        }
    }
}

/**
 * Unified "Water Chemistry & Targets" card for the Water Logs screen.
 * Merges "Current Chemistry" and "Recommended Parameters" into a single card.
 */
@Composable
fun WaterChemistryTargetsCard(
    healthStatus: WaterHealthStatus,
    latestLog: WaterLogEntity?,
    recommendations: TankParameterRecommendations?,
    hardnessUnit: HardnessUnit,
    tankStage: TankStage = TankStage.ESTABLISHED,
    onLogParameterClick: (WaterParameterKey) -> Unit
) {
    val statuses = AquaTrackThemeTokens.statusColors
    val healthPalette = waterHealthPalette(healthStatus)
    var showStabilityInfoSheet by remember { mutableStateOf(false) }
    var selectedTipItem by remember { mutableStateOf<EvaluatedParameter?>(null) }

    val conflicts = recommendations?.conflicts.orEmpty()
    val maxNo3 = recommendations?.maxNitratePpm ?: 40.0

    val subtitleText = buildString {
        if (latestLog != null) {
            append("Logged ")
            append(formatShortDateTime(latestLog.timestampMillis))
        } else {
            append("No water tests recorded yet")
        }
        if (recommendations != null && recommendations.totalActiveSpeciesCount > 0) {
            append(" • ")
            append(recommendations.speciesWithDataCount)
            append("/")
            append(recommendations.totalActiveSpeciesCount)
            append(" species overlap")
        }
    }

    val tempEval = remember(latestLog, recommendations) {
        evaluateParam(WaterParameterKey.TEMP_F, latestLog, recommendations?.temperature)
    }
    val phEval = remember(latestLog, recommendations) {
        evaluateParam(WaterParameterKey.PH, latestLog, recommendations?.ph)
    }
    val ghEval = remember(latestLog, recommendations) {
        evaluateParam(WaterParameterKey.GH, latestLog, recommendations?.gh)
    }
    val khEval = remember(latestLog, recommendations) {
        evaluateParam(WaterParameterKey.KH, latestLog, recommendations?.kh)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Science,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Water Chemistry & Targets",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    IconButton(
                        onClick = { showStabilityInfoSheet = true },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = "Stability guidance",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val readingBadgeLabel = if (conflicts.isNotEmpty() && healthStatus == WaterHealthStatus.SAFE) {
                        "Readings Safe"
                    } else {
                        healthStatus.label
                    }
                    StatusBadge(text = readingBadgeLabel, palette = healthPalette)
                    if (conflicts.isNotEmpty()) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                        val conflictLabel = if (conflicts.size == 1) {
                            "1 Species Conflict"
                        } else {
                            "${conflicts.size} Species Conflicts"
                        }
                        StatusBadge(text = conflictLabel, palette = statuses.danger)
                    }
                }
            }

            // Column headers
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Current",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1.1f)
                )
                Text(
                    text = "Targets",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1.0f)
                )
                Spacer(Modifier.width(78.dp))
            }

            // Stacked parameter rows
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // Temp
                val temperatureUnit = com.chrittershomelab.aquarium.ui.theme.LocalTemperatureUnit.current
                ChemistryTargetRow(
                    label = WaterChemistryLabels.TEMP,
                    currentValue = tempEval.loggedValue?.let { WaterParameterKey.TEMP_F.formatValue(it, hardnessUnit, temperatureUnit) } ?: "--",
                    targetValue = tempEval.range?.formatTarget(hardnessUnit, temperatureUnit) ?: "--",
                    statusText = when {
                        tempEval.range?.hasConflict == true -> "Conflict"
                        tempEval.loggedValue == null -> null
                        else -> resolveWaterLogStatusLabel(tempEval)
                    },
                    statusPalette = when {
                        tempEval.range?.hasConflict == true -> statuses.danger
                        else -> parameterReadingPalette(tempEval.status)
                    },
                    onLogClick = if (tempEval.loggedValue == null) {
                        { onLogParameterClick(WaterParameterKey.TEMP_F) }
                    } else null
                )

                // pH
                ChemistryTargetRow(
                    label = WaterChemistryLabels.PH,
                    currentValue = phEval.loggedValue?.let { WaterParameterKey.PH.formatValue(it) } ?: "--",
                    targetValue = phEval.range?.formatTarget(hardnessUnit) ?: "--",
                    statusText = when {
                        phEval.range?.hasConflict == true -> "Conflict"
                        phEval.loggedValue == null -> null
                        else -> resolveWaterLogStatusLabel(phEval)
                    },
                    statusPalette = when {
                        phEval.range?.hasConflict == true -> statuses.danger
                        else -> parameterReadingPalette(phEval.status)
                    },
                    onLogClick = if (phEval.loggedValue == null) {
                        { onLogParameterClick(WaterParameterKey.PH) }
                    } else null,
                    onRowClick = if (phEval.status in setOf(
                            ParameterReadingStatus.STABLE_MINOR_VARIANCE,
                            ParameterReadingStatus.BORDERLINE,
                            ParameterReadingStatus.OUT_OF_RANGE
                        )
                    ) {
                        { selectedTipItem = phEval }
                    } else null
                )

                // Ammonia (NH3)
                val nh3Status = when {
                    latestLog == null -> null
                    tankStage == TankStage.PLANNING -> "Setup" to statuses.neutral
                    tankStage == TankStage.CYCLING && latestLog.ammoniaPpm > 0.0 -> "Cycling" to statuses.caution
                    latestLog.ammoniaPpm > 0.25 -> "Toxic" to statuses.danger
                    latestLog.ammoniaPpm > 0.05 -> "Caution" to statuses.caution
                    else -> "Safe" to statuses.optimal
                }
                ChemistryTargetRow(
                    label = WaterChemistryLabels.AMMONIA,
                    currentValue = latestLog?.let { "${"%.2f".format(it.ammoniaPpm)} ppm" } ?: "--",
                    targetValue = "0.00 ppm",
                    statusText = nh3Status?.first,
                    statusPalette = nh3Status?.second ?: statuses.neutral
                )

                // Nitrite (NO2)
                val no2Status = when {
                    latestLog == null -> null
                    tankStage == TankStage.PLANNING -> "Setup" to statuses.neutral
                    tankStage == TankStage.CYCLING && latestLog.nitritePpm > 0.0 -> "Cycling" to statuses.caution
                    latestLog.nitritePpm > 0.25 -> "Toxic" to statuses.danger
                    latestLog.nitritePpm > 0.05 -> "Caution" to statuses.caution
                    else -> "Safe" to statuses.optimal
                }
                ChemistryTargetRow(
                    label = WaterChemistryLabels.NITRITE,
                    currentValue = latestLog?.let { "${"%.2f".format(it.nitritePpm)} ppm" } ?: "--",
                    targetValue = "0.00 ppm",
                    statusText = no2Status?.first,
                    statusPalette = no2Status?.second ?: statuses.neutral
                )

                // Nitrate (NO3)
                val no3Status = when {
                    latestLog == null -> null
                    latestLog.nitratePpm > maxNo3 + 10.0 -> "High" to statuses.danger
                    latestLog.nitratePpm > maxNo3 -> "Borderline" to statuses.caution
                    else -> "In Range" to statuses.optimal
                }
                val no3Subtext = recommendations?.maxNitrateDriverName?.let { "Set by $it" }
                ChemistryTargetRow(
                    label = WaterChemistryLabels.NITRATE,
                    subtext = no3Subtext,
                    currentValue = latestLog?.let { "${"%.0f".format(it.nitratePpm)} ppm" } ?: "--",
                    targetValue = "≤ ${"%.0f".format(maxNo3)} ppm",
                    statusText = no3Status?.first,
                    statusPalette = no3Status?.second ?: statuses.neutral
                )

                // GH
                ChemistryTargetRow(
                    label = "GH",
                    currentValue = ghEval.loggedValue?.let { WaterParameterKey.GH.formatValue(it, hardnessUnit) } ?: "--",
                    targetValue = ghEval.range?.formatTarget(hardnessUnit) ?: "--",
                    statusText = when {
                        ghEval.range?.hasConflict == true -> "Conflict"
                        ghEval.loggedValue == null -> null
                        else -> resolveWaterLogStatusLabel(ghEval)
                    },
                    statusPalette = when {
                        ghEval.range?.hasConflict == true -> statuses.danger
                        else -> parameterReadingPalette(ghEval.status)
                    },
                    onLogClick = if (ghEval.loggedValue == null) {
                        { onLogParameterClick(WaterParameterKey.GH) }
                    } else null,
                    onRowClick = if (ghEval.status in setOf(
                            ParameterReadingStatus.STABLE_MINOR_VARIANCE,
                            ParameterReadingStatus.BORDERLINE,
                            ParameterReadingStatus.OUT_OF_RANGE
                        )
                    ) {
                        { selectedTipItem = ghEval }
                    } else null
                )

                // KH
                ChemistryTargetRow(
                    label = "KH",
                    currentValue = khEval.loggedValue?.let { WaterParameterKey.KH.formatValue(it, hardnessUnit) } ?: "--",
                    targetValue = khEval.range?.formatTarget(hardnessUnit) ?: "--",
                    statusText = when {
                        khEval.range?.hasConflict == true -> "Conflict"
                        khEval.loggedValue == null -> null
                        else -> resolveWaterLogStatusLabel(khEval)
                    },
                    statusPalette = when {
                        khEval.range?.hasConflict == true -> statuses.danger
                        else -> parameterReadingPalette(khEval.status)
                    },
                    onLogClick = if (khEval.loggedValue == null) {
                        { onLogParameterClick(WaterParameterKey.KH) }
                    } else null,
                    onRowClick = if (khEval.status in setOf(
                            ParameterReadingStatus.STABLE_MINOR_VARIANCE,
                            ParameterReadingStatus.BORDERLINE,
                            ParameterReadingStatus.OUT_OF_RANGE
                        )
                    ) {
                        { selectedTipItem = khEval }
                    } else null
                )
            }

            // Compatibility conflict alert box (only when conflicts exist)
            CompatibilityConflictsBanner(
                visible = conflicts.isNotEmpty(),
                displayedConflicts = conflicts,
                hardnessUnit = hardnessUnit,
                compact = false
            )

            // Plant nutrient focus section (preserved inside the same card)
            recommendations?.plantNutrients?.let { nutrients ->
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )
                TankPlantNutrientSummarySection(summary = nutrients)
            }
        }
    }

    if (showStabilityInfoSheet) {
        StabilityGuidanceBottomSheet(onDismiss = { showStabilityInfoSheet = false })
    }

    selectedTipItem?.let { tipItem ->
        ParameterTipDialog(
            item = tipItem,
            hardnessUnit = hardnessUnit,
            onDismiss = { selectedTipItem = null }
        )
    }
}

@Composable
private fun ChemistryTargetRow(
    label: String,
    currentValue: String,
    targetValue: String,
    statusText: String?,
    statusPalette: StatusPalette,
    subtext: String? = null,
    onLogClick: (() -> Unit)? = null,
    onRowClick: (() -> Unit)? = null
) {
    val statuses = AquaTrackThemeTokens.statusColors
    val isConflictTarget = targetValue == "Conflict"
    val rowShape = RoundedCornerShape(10.dp)
    val clickMod = if (onRowClick != null) {
        Modifier
            .clip(rowShape)
            .clickable(role = Role.Button, onClick = onRowClick)
    } else {
        Modifier
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(clickMod),
        shape = rowShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            if (isConflictTarget) statuses.danger.accent.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Left: Parameter name + current reading
                Column(
                    modifier = Modifier.weight(1.1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = currentValue,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (currentValue == "--") {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Middle: Target value / range
                Text(
                    text = targetValue,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isConflictTarget) statuses.danger.accent else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1.0f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                // Right: Status pill or "+ Log" button
                Box(
                    modifier = Modifier
                        .wrapContentWidth()
                        .widthIn(min = 78.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    when {
                        onLogClick != null -> LogParameterChip(onClick = onLogClick)
                        statusText != null -> CompactStatusPill(text = statusText, palette = statusPalette)
                        else -> Text(
                            text = "--",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End
                        )
                    }
                }
            }

            if (!subtext.isNullOrBlank()) {
                Text(
                    text = subtext,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
private fun LogParameterChip(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Log parameter",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = "Log",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CompactStatusPill(
    text: String,
    palette: StatusPalette
) {
    Surface(
        modifier = Modifier.wrapContentWidth(),
        shape = RoundedCornerShape(999.dp),
        color = palette.container,
        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.5f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = palette.content,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}

@Composable
internal fun CompatibilityConflictsBanner(
    visible: Boolean,
    displayedConflicts: List<ParameterConflict>,
    hardnessUnit: HardnessUnit,
    compact: Boolean,
    onConflictClick: ((List<ParameterConflict>) -> Unit)? = null,
    onDismissConflicts: ((Set<String>) -> Unit)? = null
) {
    val statuses = AquaTrackThemeTokens.statusColors
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        if (displayedConflicts.isNotEmpty()) {
            val bannerShape = RoundedCornerShape(if (compact) 14.dp else 10.dp)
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
                                text = if (compact && displayedConflicts.size == 1) {
                                    val c = displayedConflicts.first()
                                    val tempUnitConflict = com.chrittershomelab.aquarium.ui.theme.LocalTemperatureUnit.current
                                val highRange = c.parameter.formatRange(c.highMinSpecies.min, c.highMinSpecies.max, hardnessUnit, tempUnitConflict)
                                    val lowRange = c.parameter.formatRange(c.lowMaxSpecies.min, c.lowMaxSpecies.max, hardnessUnit, tempUnitConflict)
                                    "${c.parameter.label} Conflict: ${c.lowMaxSpecies.commonName} needs $lowRange, while ${c.highMinSpecies.commonName} needs $highRange."
                                } else {
                                    "Compatibility Conflict Detected"
                                },
                                style = if (compact && displayedConflicts.size == 1) {
                                    MaterialTheme.typography.bodySmall
                                } else {
                                    MaterialTheme.typography.labelMedium
                                },
                                fontWeight = FontWeight.Medium,
                                color = statuses.danger.content,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (!compact || displayedConflicts.size > 1) {
                            displayedConflicts.forEach { conflict ->
                                val desc = if (compact) {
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StabilityGuidanceBottomSheet(onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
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
                text = "Stability beats perfection — avoid chemical swings unless livestock show distress.",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary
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
                TextButton(onClick = onDismiss) {
                    Text("Got it")
                }
            }
        }
    }
}

@Composable
internal fun ParameterTipDialog(
    item: EvaluatedParameter,
    hardnessUnit: HardnessUnit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("${item.parameter.label}: Stability-First Tip")
        },
        text = {
            val rangeText = item.range?.formatTarget(hardnessUnit) ?: "the overlap"
            val loggedText = item.loggedValue?.let {
                item.parameter.formatValue(it, hardnessUnit)
            } ?: "your reading"
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "$loggedText is outside $rangeText (${item.status.label}).",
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
            TextButton(onClick = onDismiss) {
                Text("Got it")
            }
        }
    )
}

private fun extractLogValue(log: WaterLogEntity, parameter: WaterParameterKey): Double? = when (parameter) {
    WaterParameterKey.TEMP_F -> log.tempF
    WaterParameterKey.PH -> log.ph
    WaterParameterKey.GH -> log.ghDgh
    WaterParameterKey.KH -> log.khDkh
    WaterParameterKey.TDS -> log.tdsPpm
}

private fun evaluateParam(
    parameter: WaterParameterKey,
    latestLog: WaterLogEntity?,
    range: SweetSpotRange?
): EvaluatedParameter {
    val value = latestLog?.let { extractLogValue(it, parameter) }
    val status = TankParameterCalculator.evaluateReading(
        parameter = parameter,
        value = value,
        range = range,
        ammoniaPpm = latestLog?.ammoniaPpm,
        nitritePpm = latestLog?.nitritePpm
    )
    return EvaluatedParameter(parameter = parameter, range = range, loggedValue = value, status = status)
}

private fun resolveWaterLogStatusLabel(item: EvaluatedParameter): String = when {
    item.range == null -> "Logged"
    item.status == ParameterReadingStatus.IN_RANGE -> "In Range"
    item.status == ParameterReadingStatus.STABLE_MINOR_VARIANCE -> "Stable"
    item.status == ParameterReadingStatus.BORDERLINE -> "Borderline"
    item.loggedValue != null && item.loggedValue < item.range.min -> "Low"
    item.loggedValue != null && item.loggedValue > item.range.max -> "High"
    else -> item.status.label
}

private fun resolveHomeHeaderStatus(
    latestLog: WaterLogEntity?,
    evaluatedEnv: List<EvaluatedParameter>,
    maxNo3: Double,
    activeConflictCount: Int,
    tankStage: TankStage,
    statuses: com.chrittershomelab.aquarium.ui.theme.AquaTrackStatusColors
): Pair<String, StatusPalette> {
    if (tankStage == TankStage.PLANNING) {
        return "Setup" to statuses.neutral
    }
    if (latestLog == null) {
        return if (tankStage == TankStage.CYCLING) "Cycling" to statuses.caution else "No Logs" to statuses.neutral
    }
    val health = WaterLogsViewModel.evaluateHealth(latestLog, tankStage)
    if (tankStage == TankStage.CYCLING) {
        if (latestLog.ammoniaPpm > 0.0 || latestLog.nitritePpm > 0.0) {
            return "Cycling" to statuses.caution
        }
        val hasOutOfRange = evaluatedEnv.any { it.status == ParameterReadingStatus.OUT_OF_RANGE } ||
            latestLog.nitratePpm > maxNo3 + 10.0
        if (hasOutOfRange) {
            return "Out of Range" to statuses.danger
        }
        if (activeConflictCount > 0) {
            val label = if (activeConflictCount == 1) "1 Conflict" else "$activeConflictCount Conflicts"
            return label to statuses.danger
        }
        return "Cycling" to statuses.caution
    }
    if (health == WaterHealthStatus.ALERT) {
        return "Toxic Spike" to statuses.danger
    }
    val hasOutOfRange = evaluatedEnv.any { it.status == ParameterReadingStatus.OUT_OF_RANGE } ||
        latestLog.nitratePpm > maxNo3 + 10.0
    if (hasOutOfRange) {
        return "Out of Range" to statuses.danger
    }
    if (activeConflictCount > 0) {
        val label = if (activeConflictCount == 1) "1 Conflict" else "$activeConflictCount Conflicts"
        return label to statuses.danger
    }
    val hasBorderline = evaluatedEnv.any {
        it.status == ParameterReadingStatus.BORDERLINE ||
            it.status == ParameterReadingStatus.STABLE_MINOR_VARIANCE
    } || latestLog.nitratePpm > maxNo3 || health == WaterHealthStatus.WATCH
    if (hasBorderline) {
        return "Watch" to statuses.caution
    }
    return "All In Range" to statuses.optimal
}

@Composable
private fun LastWaterChangeStatPill(latestWaterChange: WaterChangeEntity?) {
    val label = remember(latestWaterChange?.id, latestWaterChange?.timestamp, latestWaterChange?.percentChanged) {
        if (latestWaterChange == null) {
            "No WC logged yet"
        } else {
            val daysAgo = TimeUnit.MILLISECONDS.toDays(
                (System.currentTimeMillis() - latestWaterChange.timestamp).coerceAtLeast(0L)
            )
            val relative = when {
                daysAgo == 0L -> "today"
                daysAgo == 1L -> "1 day ago"
                else -> "$daysAgo days ago"
            }
            "Last WC: ${latestWaterChange.percentChanged}% · $relative"
        }
    }
    val hasData = latestWaterChange != null
    val accent = if (hasData) Color(0xFF4DD0E1) else MaterialTheme.colorScheme.onSurfaceVariant
    val bgColor = if (hasData) {
        Color(0xFF004D56).copy(alpha = 0.42f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val borderColor = if (hasData) {
        Color(0xFF26C6DA).copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WaterDrop,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = if (hasData) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
