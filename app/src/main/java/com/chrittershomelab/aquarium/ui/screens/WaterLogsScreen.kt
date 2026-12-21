package com.chrittershomelab.aquarium.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import com.chrittershomelab.aquarium.domain.HardnessUnit
import com.chrittershomelab.aquarium.domain.WaterChemistryLabels
import com.chrittershomelab.aquarium.domain.WaterParameterKey
import com.chrittershomelab.aquarium.ui.components.EmptyTankPlaceholder
import com.chrittershomelab.aquarium.ui.components.RecommendedParametersCard
import com.chrittershomelab.aquarium.ui.components.StatusBadge
import com.chrittershomelab.aquarium.ui.components.TankSelectorBar
import com.chrittershomelab.aquarium.ui.components.formatShortDateTime
import com.chrittershomelab.aquarium.ui.components.waterHealthPalette
import com.chrittershomelab.aquarium.ui.theme.AquaTrackThemeTokens
import com.chrittershomelab.aquarium.ui.viewmodel.WaterHealthStatus
import com.chrittershomelab.aquarium.ui.viewmodel.WaterLogsUiState
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private enum class TrendParameter(val label: String) {
    PH(WaterChemistryLabels.PH),
    TEMPERATURE(WaterChemistryLabels.TEMP),
    NITRATE(WaterChemistryLabels.NITRATE);

    fun extract(log: WaterLogEntity): Double = when (this) {
        PH -> log.ph
        TEMPERATURE -> log.tempF
        NITRATE -> log.nitratePpm
    }

    fun formatValue(value: Double): String = when (this) {
        PH -> "%.1f".format(value)
        TEMPERATURE -> "%.1f°F".format(value)
        NITRATE -> "%.0f ppm".format(value)
    }
}

@Composable
fun WaterLogsScreen(
    uiState: WaterLogsUiState,
    tanks: List<TankEntity>,
    onSelectTank: (Long) -> Unit,
    onAddTankClick: () -> Unit,
    onEditTankClick: (TankEntity) -> Unit,
    onAddWaterLog: (Double, Double, Double, Double, Double, String, Double?, Double?, Double?, Double?) -> Unit,
    onUpdateWaterLog: (
        original: WaterLogEntity,
        timestampMillis: Long,
        ph: Double,
        tempF: Double,
        ammoniaPpm: Double,
        nitritePpm: Double,
        nitratePpm: Double,
        notes: String,
        ghDgh: Double?,
        khDkh: Double?,
        tdsPpm: Double?,
        phosphatePpm: Double?
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onDeleteWaterLog: (WaterLogEntity) -> Unit,
    onConsumeSnackbar: () -> Unit = {},
    contentPadding: PaddingValues,
    hardnessUnit: HardnessUnit = HardnessUnit.DEGREE_D
) {
    var showAddSheet by remember { mutableStateOf(false) }
    var editingLog by remember { mutableStateOf<WaterLogEntity?>(null) }
    var logPendingDelete by remember { mutableStateOf<WaterLogEntity?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        onConsumeSnackbar()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = contentPadding.calculateTopPadding() + 12.dp,
                bottom = contentPadding.calculateBottomPadding() + 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Water Logs", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            text = "Track pH, temperature, ammonia, nitrite, and nitrate trends",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (uiState.tank != null) {
                        Button(onClick = { showAddSheet = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Log Test")
                        }
                    }
                }
            }

            item {
                TankSelectorBar(
                    tanks = tanks,
                    selectedTank = uiState.tank,
                    onSelectTank = onSelectTank,
                    onAddTankClick = onAddTankClick,
                    onEditTankClick = onEditTankClick
                )
            }

            if (uiState.tank == null) {
                item {
                    EmptyTankPlaceholder(onCreateTankClick = onAddTankClick)
                }
                return@LazyColumn
            }

            item {
                WaterHealthSummaryCard(
                    healthStatus = uiState.healthStatus,
                    latestLog = uiState.latestLog
                )
            }

            item {
                RecommendedParametersCard(
                    recommendations = uiState.recommendations,
                    latestLog = uiState.latestLog,
                    recentLogs = uiState.logs,
                    hardnessUnit = hardnessUnit
                )
            }

            item {
                WaterTrendSparklineCard(logs = uiState.logs)
            }

            item {
                Text(
                    text = "Test History (${uiState.logs.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (uiState.logs.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = "Tap \"Log Test\" to record your first water parameter reading.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(uiState.logs, key = { it.id }) { log ->
                    WaterLogCard(
                        log = log,
                        hardnessUnit = hardnessUnit,
                        onEdit = { editingLog = log },
                        onDelete = { logPendingDelete = log }
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = contentPadding.calculateBottomPadding() + 8.dp)
        )
    }

    if (showAddSheet) {
        WaterLogFormBottomSheet(
            editingLog = null,
            latestLog = uiState.latestLog,
            hardnessUnit = hardnessUnit,
            onDismiss = { showAddSheet = false },
            onSave = { _, ph, tempF, nh3, no2, no3, notes, gh, kh, tds, po4 ->
                onAddWaterLog(ph, tempF, nh3, no2, no3, notes, gh, kh, tds, po4)
                showAddSheet = false
            }
        )
    }

    editingLog?.let { targetLog ->
        WaterLogFormBottomSheet(
            editingLog = targetLog,
            latestLog = uiState.latestLog,
            hardnessUnit = hardnessUnit,
            onDismiss = { editingLog = null },
            onSave = { timestampMillis, ph, tempF, nh3, no2, no3, notes, gh, kh, tds, po4 ->
                onUpdateWaterLog(
                    targetLog,
                    timestampMillis,
                    ph,
                    tempF,
                    nh3,
                    no2,
                    no3,
                    notes,
                    gh,
                    kh,
                    tds,
                    po4
                )
                editingLog = null
            }
        )
    }

    logPendingDelete?.let { targetLog ->
        AlertDialog(
            onDismissRequest = { logPendingDelete = null },
            title = { Text("Delete water test?") },
            text = {
                Text("Remove the test recorded on ${formatShortDateTime(targetLog.timestampMillis)}? This cannot be undone.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteWaterLog(targetLog)
                        logPendingDelete = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { logPendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun WaterTrendSparklineCard(logs: List<WaterLogEntity>) {
    var selectedParam by remember { mutableStateOf(TrendParameter.PH) }
    val chronologicalLogs = remember(logs) { logs.sortedBy { it.timestampMillis } }
    val values = remember(chronologicalLogs, selectedParam) {
        chronologicalLogs.map { selectedParam.extract(it) }
    }
    val statuses = AquaTrackThemeTokens.statusColors
    val lineColor = when (selectedParam) {
        TrendParameter.PH -> MaterialTheme.colorScheme.secondary
        TrendParameter.TEMPERATURE -> MaterialTheme.colorScheme.tertiary
        TrendParameter.NITRATE -> {
            val latest = values.lastOrNull()
            if (latest != null && latest > 40.0) statuses.caution.accent else MaterialTheme.colorScheme.primary
        }
    }
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val surfaceDotHole = MaterialTheme.colorScheme.surfaceContainer

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.ShowChart,
                        contentDescription = null,
                        tint = lineColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Trends", style = MaterialTheme.typography.titleMedium)
                }
                if (values.isNotEmpty()) {
                    Text(
                        text = "Latest: ${selectedParam.formatValue(values.last())}",
                        style = MaterialTheme.typography.labelLarge,
                        color = lineColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TrendParameter.entries.forEach { param ->
                    FilterChip(
                        selected = selectedParam == param,
                        onClick = { selectedParam = param },
                        label = {
                            Text(
                                text = param.label,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }

            when (values.size) {
                0 -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(68.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Log more tests for trends",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                1 -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                        ) {
                            val centerY = size.height / 2f
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, centerY),
                                end = Offset(size.width, centerY),
                                strokeWidth = 1.dp.toPx()
                            )
                            val dotCenter = Offset(size.width / 2f, centerY)
                            drawCircle(
                                color = lineColor.copy(alpha = 0.25f),
                                radius = 10.dp.toPx(),
                                center = dotCenter
                            )
                            drawCircle(
                                color = lineColor,
                                radius = 4.5.dp.toPx(),
                                center = dotCenter
                            )
                            drawCircle(
                                color = surfaceDotHole,
                                radius = 2.dp.toPx(),
                                center = dotCenter
                            )
                        }
                        Text(
                            text = "Log more tests for trends",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    }
                }

                else -> {
                    val minVal = values.minOrNull() ?: 0.0
                    val maxVal = values.maxOrNull() ?: 0.0
                    val span = maxVal - minVal
                    val (yMin, yMax) = if (span == 0.0) {
                        (minVal - 1.0) to (maxVal + 1.0)
                    } else {
                        val pad = span * 0.14
                        (minVal - pad) to (maxVal + pad)
                    }
                    val dateFmt = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(96.dp)
                    ) {
                        val hPad = 8.dp.toPx()
                        val vPad = 8.dp.toPx()
                        val chartW = (size.width - hPad * 2).coerceAtLeast(1f)
                        val chartH = (size.height - vPad * 2).coerceAtLeast(1f)

                        // Subtle horizontal guide lines
                        listOf(0f, 0.5f, 1f).forEach { fraction ->
                            val y = vPad + chartH * fraction
                            drawLine(
                                color = gridColor,
                                start = Offset(hPad, y),
                                end = Offset(size.width - hPad, y),
                                strokeWidth = 1.dp.toPx()
                            )
                        }

                        val yRange = (yMax - yMin).coerceAtLeast(1e-6)
                        val points = values.mapIndexed { index, value ->
                            val x = hPad + chartW * (index.toFloat() / (values.size - 1).toFloat())
                            val normalized = ((value - yMin) / yRange).toFloat().coerceIn(0f, 1f)
                            val y = vPad + chartH * (1f - normalized)
                            Offset(x, y)
                        }

                        val linePath = Path().apply {
                            moveTo(points.first().x, points.first().y)
                            for (i in 1 until points.size) {
                                lineTo(points[i].x, points[i].y)
                            }
                        }

                        val fillPath = Path().apply {
                            addPath(linePath)
                            lineTo(points.last().x, vPad + chartH)
                            lineTo(points.first().x, vPad + chartH)
                            close()
                        }

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(lineColor.copy(alpha = 0.26f), Color.Transparent),
                                startY = vPad,
                                endY = vPad + chartH
                            )
                        )

                        drawPath(
                            path = linePath,
                            color = lineColor,
                            style = Stroke(
                                width = 2.5.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )

                        if (points.size <= 20) {
                            points.dropLast(1).forEach { pt ->
                                drawCircle(
                                    color = surfaceDotHole,
                                    radius = 4.dp.toPx(),
                                    center = pt
                                )
                                drawCircle(
                                    color = lineColor,
                                    radius = 2.75.dp.toPx(),
                                    center = pt
                                )
                            }
                        }

                        val latestPt = points.last()
                        drawCircle(
                            color = lineColor.copy(alpha = 0.25f),
                            radius = 8.dp.toPx(),
                            center = latestPt
                        )
                        drawCircle(
                            color = lineColor,
                            radius = 4.dp.toPx(),
                            center = latestPt
                        )
                        drawCircle(
                            color = surfaceDotHole,
                            radius = 1.75.dp.toPx(),
                            center = latestPt
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = dateFmt.format(Date(chronologicalLogs.first().timestampMillis)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Min ${selectedParam.formatValue(minVal)} • Max ${selectedParam.formatValue(maxVal)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = dateFmt.format(Date(chronologicalLogs.last().timestampMillis)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WaterHealthSummaryCard(
    healthStatus: WaterHealthStatus,
    latestLog: WaterLogEntity?
) {
    val palette = waterHealthPalette(healthStatus)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Science,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Current Chemistry", style = MaterialTheme.typography.titleMedium)
                }
                StatusBadge(text = healthStatus.label, palette = palette)
            }

            if (latestLog != null) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ParameterStat(
                            label = WaterChemistryLabels.PH,
                            value = "%.1f".format(latestLog.ph),
                            warn = latestLog.ph < 6.0 || latestLog.ph > 8.4,
                            modifier = Modifier.weight(1f)
                        )
                        ParameterStat(
                            label = WaterChemistryLabels.TEMP,
                            value = "%.1f°F".format(latestLog.tempF),
                            warn = false,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ParameterStat(
                            label = WaterChemistryLabels.AMMONIA,
                            value = "%.2f".format(latestLog.ammoniaPpm),
                            warn = latestLog.ammoniaPpm > 0.05,
                            modifier = Modifier.weight(1f)
                        )
                        ParameterStat(
                            label = WaterChemistryLabels.NITRITE,
                            value = "%.2f".format(latestLog.nitritePpm),
                            warn = latestLog.nitritePpm > 0.05,
                            modifier = Modifier.weight(1f)
                        )
                        ParameterStat(
                            label = WaterChemistryLabels.NITRATE,
                            value = "%.0f".format(latestLog.nitratePpm),
                            warn = latestLog.nitratePpm > 40.0,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                Text(
                    text = "No water tests recorded yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ParameterStat(
    label: String,
    value: String,
    warn: Boolean,
    modifier: Modifier = Modifier
) {
    val statuses = AquaTrackThemeTokens.statusColors
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = if (warn) statuses.danger.accent else MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WaterLogCard(
    log: WaterLogEntity,
    hardnessUnit: HardnessUnit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val statuses = AquaTrackThemeTokens.statusColors
    val hasSpike = log.ammoniaPpm > 0.05 || log.nitritePpm > 0.05
    val advancedReadings = buildList {
        log.ghDgh?.let {
            val formatted = if (hardnessUnit == HardnessUnit.PPM) {
                WaterParameterKey.GH.formatValue(it, hardnessUnit)
            } else {
                "${formatCompactNumber(it)}°dGH"
            }
            add("GH $formatted")
        }
        log.khDkh?.let {
            val formatted = if (hardnessUnit == HardnessUnit.PPM) {
                WaterParameterKey.KH.formatValue(it, hardnessUnit)
            } else {
                "${formatCompactNumber(it)}°dKH"
            }
            add("KH $formatted")
        }
        log.tdsPpm?.let { add("TDS ${formatCompactNumber(it)} ${WaterChemistryLabels.PPM_UNIT}") }
        log.phosphatePpm?.let { add("${WaterChemistryLabels.PHOSPHATE} ${"%.2f".format(it)} ${WaterChemistryLabels.PPM_UNIT}") }
    }

    Card(
        modifier = Modifier.testTag("water_log_card_${log.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(
            1.dp,
            if (hasSpike) statuses.danger.accent.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = formatShortDateTime(log.timestampMillis),
                        style = MaterialTheme.typography.titleSmall
                    )
                    if (log.updatedAtMillis != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = "Edited",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("edit_water_log_${log.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit water test log",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("delete_water_log_${log.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete water test log",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("${WaterChemistryLabels.PH} %.1f".format(log.ph), style = MaterialTheme.typography.bodyMedium)
                Text("%.1f°F".format(log.tempF), style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "${WaterChemistryLabels.AMMONIA} %.2f".format(log.ammoniaPpm),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (log.ammoniaPpm > 0.05) statuses.danger.accent else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${WaterChemistryLabels.NITRITE} %.2f".format(log.nitritePpm),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (log.nitritePpm > 0.05) statuses.danger.accent else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${WaterChemistryLabels.NITRATE} %.0f".format(log.nitratePpm),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (log.nitratePpm > 40.0) statuses.caution.accent else MaterialTheme.colorScheme.onSurface
                )
            }

            if (advancedReadings.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    advancedReadings.forEach { reading ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = reading,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (log.notes.isNotBlank()) {
                Text(
                    text = log.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

internal data class WaterLogFormSnapshot(
    val timestampMillis: Long,
    val phText: String,
    val tempText: String,
    val ammoniaText: String,
    val nitriteText: String,
    val nitrateText: String,
    val ghText: String,
    val khText: String,
    val tdsText: String,
    val po4Text: String,
    val notes: String
)

internal data class WaterLogFormValidation(
    val phError: String? = null,
    val tempError: String? = null,
    val ammoniaError: String? = null,
    val nitriteError: String? = null,
    val nitrateError: String? = null,
    val ghError: String? = null,
    val khError: String? = null,
    val tdsError: String? = null,
    val po4Error: String? = null,
    val parsedValues: ParsedWaterLogValues? = null
) {
    val isValid: Boolean
        get() = parsedValues != null &&
            phError == null &&
            tempError == null &&
            ammoniaError == null &&
            nitriteError == null &&
            nitrateError == null &&
            ghError == null &&
            khError == null &&
            tdsError == null &&
            po4Error == null
}

internal data class ParsedWaterLogValues(
    val timestampMillis: Long,
    val ph: Double,
    val tempF: Double,
    val ammoniaPpm: Double,
    val nitritePpm: Double,
    val nitratePpm: Double,
    val notes: String,
    val ghDgh: Double?,
    val khDkh: Double?,
    val tdsPpm: Double?,
    val phosphatePpm: Double?
)

internal fun validateWaterLogForm(
    snapshot: WaterLogFormSnapshot,
    hardnessUnit: HardnessUnit
): WaterLogFormValidation {
    val ph = snapshot.phText.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
    val phError = when {
        snapshot.phText.isBlank() -> "Required"
        ph == null -> "Invalid number"
        ph < 0.0 || ph > 14.0 -> "Must be 0–14"
        else -> null
    }

    val temp = snapshot.tempText.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
    val tempError = when {
        snapshot.tempText.isBlank() -> "Required"
        temp == null -> "Invalid number"
        temp < 0.0 || temp > 130.0 -> "Must be 0–130°F"
        else -> null
    }

    val nh3 = snapshot.ammoniaText.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
    val ammoniaError = when {
        snapshot.ammoniaText.isBlank() -> "Required"
        nh3 == null -> "Invalid number"
        nh3 < 0.0 -> "Cannot be negative"
        else -> null
    }

    val no2 = snapshot.nitriteText.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
    val nitriteError = when {
        snapshot.nitriteText.isBlank() -> "Required"
        no2 == null -> "Invalid number"
        no2 < 0.0 -> "Cannot be negative"
        else -> null
    }

    val no3 = snapshot.nitrateText.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
    val nitrateError = when {
        snapshot.nitrateText.isBlank() -> "Required"
        no3 == null -> "Invalid number"
        no3 < 0.0 -> "Cannot be negative"
        else -> null
    }

    val ghRaw = parseOptionalDouble(snapshot.ghText)
    val ghError = if (snapshot.ghText.isNotBlank() && ghRaw == null) "Non-negative number" else null
    val ghDgh = ghRaw?.let { hardnessUnit.toDegrees(it) }

    val khRaw = parseOptionalDouble(snapshot.khText)
    val khError = if (snapshot.khText.isNotBlank() && khRaw == null) "Non-negative number" else null
    val khDkh = khRaw?.let { hardnessUnit.toDegrees(it) }

    val tds = parseOptionalDouble(snapshot.tdsText)
    val tdsError = if (snapshot.tdsText.isNotBlank() && tds == null) "Non-negative number" else null

    val po4 = parseOptionalDouble(snapshot.po4Text)
    val po4Error = if (snapshot.po4Text.isNotBlank() && po4 == null) "Non-negative number" else null

    val hasAnyError = phError != null || tempError != null || ammoniaError != null ||
        nitriteError != null || nitrateError != null || ghError != null ||
        khError != null || tdsError != null || po4Error != null

    val parsed = if (!hasAnyError && ph != null && temp != null && nh3 != null && no2 != null && no3 != null) {
        ParsedWaterLogValues(
            timestampMillis = snapshot.timestampMillis,
            ph = ph,
            tempF = temp,
            ammoniaPpm = nh3,
            nitritePpm = no2,
            nitratePpm = no3,
            notes = snapshot.notes.trim(),
            ghDgh = ghDgh,
            khDkh = khDkh,
            tdsPpm = tds,
            phosphatePpm = po4
        )
    } else {
        null
    }

    return WaterLogFormValidation(
        phError = phError,
        tempError = tempError,
        ammoniaError = ammoniaError,
        nitriteError = nitriteError,
        nitrateError = nitrateError,
        ghError = ghError,
        khError = khError,
        tdsError = tdsError,
        po4Error = po4Error,
        parsedValues = parsed
    )
}

internal fun createWaterLogFormSnapshot(
    editingLog: WaterLogEntity?,
    latestLog: WaterLogEntity?,
    hardnessUnit: HardnessUnit,
    nowMillis: Long = System.currentTimeMillis()
): WaterLogFormSnapshot {
    if (editingLog != null) {
        return WaterLogFormSnapshot(
            timestampMillis = editingLog.timestampMillis,
            phText = formatEditableNumber(editingLog.ph),
            tempText = formatEditableNumber(editingLog.tempF),
            ammoniaText = formatEditableNumber(editingLog.ammoniaPpm),
            nitriteText = formatEditableNumber(editingLog.nitritePpm),
            nitrateText = formatEditableNumber(editingLog.nitratePpm),
            ghText = editingLog.ghDgh?.let { formatEditableNumber(hardnessUnit.toDisplayValue(it)) }.orEmpty(),
            khText = editingLog.khDkh?.let { formatEditableNumber(hardnessUnit.toDisplayValue(it)) }.orEmpty(),
            tdsText = editingLog.tdsPpm?.let { formatEditableNumber(it) }.orEmpty(),
            po4Text = editingLog.phosphatePpm?.let { formatEditableNumber(it) }.orEmpty(),
            notes = editingLog.notes
        )
    }
    return WaterLogFormSnapshot(
        timestampMillis = nowMillis,
        phText = formatEditableNumber(latestLog?.ph ?: 7.0),
        tempText = formatEditableNumber(latestLog?.tempF ?: 76.0),
        ammoniaText = "0",
        nitriteText = "0",
        nitrateText = formatEditableNumber(latestLog?.nitratePpm ?: 10.0),
        ghText = "",
        khText = "",
        tdsText = "",
        po4Text = "",
        notes = ""
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WaterLogFormBottomSheet(
    editingLog: WaterLogEntity?,
    latestLog: WaterLogEntity?,
    hardnessUnit: HardnessUnit,
    onDismiss: () -> Unit,
    onSave: (Long, Double, Double, Double, Double, Double, String, Double?, Double?, Double?, Double?) -> Unit
) {
    val isEditMode = editingLog != null
    val initialSnapshot = remember(editingLog, hardnessUnit) {
        createWaterLogFormSnapshot(editingLog, latestLog, hardnessUnit)
    }

    var timestampMillis by remember(initialSnapshot) { mutableLongStateOf(initialSnapshot.timestampMillis) }
    var phText by remember(initialSnapshot) { mutableStateOf(initialSnapshot.phText) }
    var tempText by remember(initialSnapshot) { mutableStateOf(initialSnapshot.tempText) }
    var ammoniaText by remember(initialSnapshot) { mutableStateOf(initialSnapshot.ammoniaText) }
    var nitriteText by remember(initialSnapshot) { mutableStateOf(initialSnapshot.nitriteText) }
    var nitrateText by remember(initialSnapshot) { mutableStateOf(initialSnapshot.nitrateText) }
    var ghText by remember(initialSnapshot) { mutableStateOf(initialSnapshot.ghText) }
    var khText by remember(initialSnapshot) { mutableStateOf(initialSnapshot.khText) }
    var tdsText by remember(initialSnapshot) { mutableStateOf(initialSnapshot.tdsText) }
    var po4Text by remember(initialSnapshot) { mutableStateOf(initialSnapshot.po4Text) }
    var notes by remember(initialSnapshot) { mutableStateOf(initialSnapshot.notes) }

    val hasInitialAdvanced = initialSnapshot.ghText.isNotBlank() ||
        initialSnapshot.khText.isNotBlank() ||
        initialSnapshot.tdsText.isNotBlank() ||
        initialSnapshot.po4Text.isNotBlank()
    var showAdvanced by remember(initialSnapshot) { mutableStateOf(isEditMode && hasInitialAdvanced) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val currentSnapshot = WaterLogFormSnapshot(
        timestampMillis = timestampMillis,
        phText = phText,
        tempText = tempText,
        ammoniaText = ammoniaText,
        nitriteText = nitriteText,
        nitrateText = nitrateText,
        ghText = ghText,
        khText = khText,
        tdsText = tdsText,
        po4Text = po4Text,
        notes = notes
    )
    val validation = remember(currentSnapshot, hardnessUnit) {
        validateWaterLogForm(currentSnapshot, hardnessUnit)
    }
    val hasUnsavedChanges = currentSnapshot != initialSnapshot
    val canSave = validation.isValid && (!isEditMode || hasUnsavedChanges)

    val attemptDismiss = {
        if (hasUnsavedChanges) {
            showDiscardDialog = true
        } else {
            onDismiss()
        }
    }

    val resetToOriginal = {
        timestampMillis = initialSnapshot.timestampMillis
        phText = initialSnapshot.phText
        tempText = initialSnapshot.tempText
        ammoniaText = initialSnapshot.ammoniaText
        nitriteText = initialSnapshot.nitriteText
        nitrateText = initialSnapshot.nitrateText
        ghText = initialSnapshot.ghText
        khText = initialSnapshot.khText
        tdsText = initialSnapshot.tdsText
        po4Text = initialSnapshot.po4Text
        notes = initialSnapshot.notes
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = attemptDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("water_log_form_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isEditMode) "Edit Water Test" else "Log Water Test",
                style = MaterialTheme.typography.headlineSmall
            )

            // Timestamp picker row
            val dateFmt = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }
            val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarToday,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(dateFmt.format(Date(timestampMillis)))
                }
                OutlinedButton(
                    onClick = { showTimePicker = true },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(timeFmt.format(Date(timestampMillis)))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = phText,
                    onValueChange = { phText = it },
                    label = { Text("pH") },
                    isError = validation.phError != null,
                    supportingText = validation.phError?.let { err -> { Text(err) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("water_log_ph_input")
                )
                OutlinedTextField(
                    value = tempText,
                    onValueChange = { tempText = it },
                    label = { Text("Temp (°F)") },
                    isError = validation.tempError != null,
                    supportingText = validation.tempError?.let { err -> { Text(err) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("water_log_temp_input")
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = ammoniaText,
                    onValueChange = { ammoniaText = it },
                    label = { Text(WaterChemistryLabels.AMMONIA, maxLines = 1) },
                    suffix = { Text(WaterChemistryLabels.PPM_UNIT) },
                    isError = validation.ammoniaError != null,
                    supportingText = validation.ammoniaError?.let { err -> { Text(err) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("water_log_nh3_input")
                )
                OutlinedTextField(
                    value = nitriteText,
                    onValueChange = { nitriteText = it },
                    label = { Text(WaterChemistryLabels.NITRITE, maxLines = 1) },
                    suffix = { Text(WaterChemistryLabels.PPM_UNIT) },
                    isError = validation.nitriteError != null,
                    supportingText = validation.nitriteError?.let { err -> { Text(err) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("water_log_no2_input")
                )
            }

            OutlinedTextField(
                value = nitrateText,
                onValueChange = { nitrateText = it },
                label = { Text(WaterChemistryLabels.NITRATE, maxLines = 1) },
                suffix = { Text(WaterChemistryLabels.PPM_UNIT) },
                isError = validation.nitrateError != null,
                supportingText = validation.nitrateError?.let { err -> { Text(err) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("water_log_no3_input")
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 2.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { showAdvanced = !showAdvanced }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Planted & Advanced Parameters",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    imageVector = if (showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (showAdvanced) "Collapse section" else "Expand section",
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            AnimatedVisibility(
                visible = showAdvanced,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = ghText,
                            onValueChange = { ghText = it },
                            label = { Text("GH (${hardnessUnit.ghLabel})") },
                            isError = validation.ghError != null,
                            supportingText = validation.ghError?.let { err -> { Text(err) } },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("water_log_gh_input")
                        )
                        OutlinedTextField(
                            value = khText,
                            onValueChange = { khText = it },
                            label = { Text("KH (${hardnessUnit.khLabel})") },
                            isError = validation.khError != null,
                            supportingText = validation.khError?.let { err -> { Text(err) } },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("water_log_kh_input")
                        )
                    }
                    if (hardnessUnit == HardnessUnit.PPM) {
                        Text(
                            text = "Entered ppm values are converted and stored internally in °dGH / °dKH (÷ 17.848).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = tdsText,
                            onValueChange = { tdsText = it },
                            label = { Text("TDS (ppm)") },
                            isError = validation.tdsError != null,
                            supportingText = validation.tdsError?.let { err -> { Text(err) } },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("water_log_tds_input")
                        )
                        OutlinedTextField(
                            value = po4Text,
                            onValueChange = { po4Text = it },
                            label = { Text(WaterChemistryLabels.PHOSPHATE, maxLines = 1) },
                            suffix = { Text(WaterChemistryLabels.PPM_UNIT) },
                            isError = validation.po4Error != null,
                            supportingText = validation.po4Error?.let { err -> { Text(err) } },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("water_log_po4_input")
                        )
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (optional)") },
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("water_log_notes_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = attemptDismiss) {
                        Text("Cancel")
                    }
                    if (isEditMode) {
                        TextButton(
                            onClick = resetToOriginal,
                            enabled = hasUnsavedChanges
                        ) {
                            Text("Reset")
                        }
                    }
                }
                Button(
                    enabled = canSave,
                    onClick = {
                        val parsed = validation.parsedValues ?: return@Button
                        onSave(
                            parsed.timestampMillis,
                            parsed.ph,
                            parsed.tempF,
                            parsed.ammoniaPpm,
                            parsed.nitritePpm,
                            parsed.nitratePpm,
                            parsed.notes,
                            parsed.ghDgh,
                            parsed.khDkh,
                            parsed.tdsPpm,
                            parsed.phosphatePpm
                        )
                    },
                    modifier = Modifier.testTag("water_log_save_button")
                ) {
                    Text(if (isEditMode) "Save Changes" else "Save Log")
                }
            }
        }
    }

    if (showDatePicker) {
        val currentLocalDate = Instant.ofEpochMilli(timestampMillis)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
        val initialUtcMillis = currentLocalDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { selectedUtcMillis ->
                            val newDate: LocalDate = Instant.ofEpochMilli(selectedUtcMillis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            val currentTime: LocalTime = Instant.ofEpochMilli(timestampMillis)
                                .atZone(ZoneId.systemDefault())
                                .toLocalTime()
                            timestampMillis = LocalDateTime.of(newDate, currentTime)
                                .atZone(ZoneId.systemDefault())
                                .toInstant()
                                .toEpochMilli()
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val localDateTime = Instant.ofEpochMilli(timestampMillis)
            .atZone(ZoneId.systemDefault())
            .toLocalDateTime()
        val timePickerState = rememberTimePickerState(
            initialHour = localDateTime.hour,
            initialMinute = localDateTime.minute
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select Time") },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updated = localDateTime
                            .withHour(timePickerState.hour)
                            .withMinute(timePickerState.minute)
                            .withSecond(0)
                            .withNano(0)
                        timestampMillis = updated.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        showTimePicker = false
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Discard unsaved changes?") },
            text = { Text("Your edits to this water test haven't been saved yet.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onDismiss()
                    }
                ) {
                    Text("Discard", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("Keep Editing")
                }
            }
        )
    }
}

private fun parseOptionalDouble(raw: String): Double? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    return trimmed.toDoubleOrNull()?.takeIf { it >= 0.0 && it.isFinite() }
}

private fun formatCompactNumber(value: Double): String {
    return "%.1f".format(value).trimEnd('0').trimEnd('.')
}

private fun formatEditableNumber(value: Double): String {
    if (abs(value - value.toLong().toDouble()) < 1e-6) {
        return value.toLong().toString()
    }
    return "%.2f".format(Locale.US, value).trimEnd('0').trimEnd('.')
}
