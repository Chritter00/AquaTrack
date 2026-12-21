package com.chrittershomelab.aquarium.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import com.chrittershomelab.aquarium.domain.HardnessUnit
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
import java.util.Date
import java.util.Locale

private enum class TrendParameter(val label: String) {
    PH("pH"),
    TEMPERATURE("Temp"),
    NITRATE("NO₃");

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
    onDeleteWaterLog: (WaterLogEntity) -> Unit,
    contentPadding: PaddingValues,
    hardnessUnit: HardnessUnit = HardnessUnit.DEGREE_D
) {
    var showAddDialog by remember { mutableStateOf(false) }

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
                    Button(onClick = { showAddDialog = true }) {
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
                    onDelete = { onDeleteWaterLog(log) }
                )
            }
        }
    }

    if (showAddDialog) {
        AddWaterLogDialog(
            latestLog = uiState.latestLog,
            hardnessUnit = hardnessUnit,
            onDismiss = { showAddDialog = false },
            onSave = { ph, tempF, nh3, no2, no3, notes, gh, kh, tds, po4 ->
                onAddWaterLog(ph, tempF, nh3, no2, no3, notes, gh, kh, tds, po4)
                showAddDialog = false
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TrendParameter.entries.forEach { param ->
                    FilterChip(
                        selected = selectedParam == param,
                        onClick = { selectedParam = param },
                        label = { Text(param.label) }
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ParameterStat("pH", "%.1f".format(latestLog.ph), warn = latestLog.ph < 6.0 || latestLog.ph > 8.4)
                    ParameterStat("Temp", "%.1f°F".format(latestLog.tempF), warn = false)
                    ParameterStat("NH₃", "%.2f".format(latestLog.ammoniaPpm), warn = latestLog.ammoniaPpm > 0.05)
                    ParameterStat("NO₂", "%.2f".format(latestLog.nitritePpm), warn = latestLog.nitritePpm > 0.05)
                    ParameterStat("NO₃", "%.0f".format(latestLog.nitratePpm), warn = latestLog.nitratePpm > 40.0)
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
private fun ParameterStat(label: String, value: String, warn: Boolean) {
    val statuses = AquaTrackThemeTokens.statusColors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = if (warn) statuses.danger.accent else MaterialTheme.colorScheme.onSurface
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WaterLogCard(
    log: WaterLogEntity,
    hardnessUnit: HardnessUnit,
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
        log.tdsPpm?.let { add("TDS ${formatCompactNumber(it)} ppm") }
        log.phosphatePpm?.let { add("PO₄ ${"%.2f".format(it)} ppm") }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(
            1.dp,
            if (hasSpike) statuses.danger.accent.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatShortDateTime(log.timestampMillis),
                    style = MaterialTheme.typography.titleSmall
                )
                IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete log",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("pH %.1f".format(log.ph), style = MaterialTheme.typography.bodyMedium)
                Text("%.1f°F".format(log.tempF), style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "NH₃ %.2f".format(log.ammoniaPpm),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (log.ammoniaPpm > 0.05) statuses.danger.accent else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "NO₂ %.2f".format(log.nitritePpm),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (log.nitritePpm > 0.05) statuses.danger.accent else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "NO₃ %.0f".format(log.nitratePpm),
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

@Composable
private fun AddWaterLogDialog(
    latestLog: WaterLogEntity?,
    hardnessUnit: HardnessUnit,
    onDismiss: () -> Unit,
    onSave: (Double, Double, Double, Double, Double, String, Double?, Double?, Double?, Double?) -> Unit
) {
    var phText by remember { mutableStateOf((latestLog?.ph ?: 7.0).toString()) }
    var tempText by remember { mutableStateOf((latestLog?.tempF ?: 76.0).toString()) }
    var ammoniaText by remember { mutableStateOf("0.0") }
    var nitriteText by remember { mutableStateOf("0.0") }
    var nitrateText by remember { mutableStateOf((latestLog?.nitratePpm ?: 10.0).toString()) }
    var notes by remember { mutableStateOf("") }

    var showAdvanced by remember { mutableStateOf(false) }
    var ghText by remember { mutableStateOf("") }
    var khText by remember { mutableStateOf("") }
    var tdsText by remember { mutableStateOf("") }
    var po4Text by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Water Test") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = phText,
                        onValueChange = { phText = it },
                        label = { Text("pH") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = tempText,
                        onValueChange = { tempText = it },
                        label = { Text("Temp (°F)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ammoniaText,
                        onValueChange = { ammoniaText = it },
                        label = { Text("NH₃ (ppm)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = nitriteText,
                        onValueChange = { nitriteText = it },
                        label = { Text("NO₂ (ppm)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = nitrateText,
                    onValueChange = { nitrateText = it },
                    label = { Text("NO₃ Nitrate (ppm)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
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
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = khText,
                                onValueChange = { khText = it },
                                label = { Text("KH (${hardnessUnit.khLabel})") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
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
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = po4Text,
                                onValueChange = { po4Text = it },
                                label = { Text("PO₄ (ppm)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                errorText?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val ph = phText.toDoubleOrNull()
                    val temp = tempText.toDoubleOrNull()
                    val nh3 = ammoniaText.toDoubleOrNull()
                    val no2 = nitriteText.toDoubleOrNull()
                    val no3 = nitrateText.toDoubleOrNull()

                    val gh = parseOptionalDouble(ghText)?.let { hardnessUnit.toDegrees(it) }
                    val kh = parseOptionalDouble(khText)?.let { hardnessUnit.toDegrees(it) }
                    val tds = parseOptionalDouble(tdsText)
                    val po4 = parseOptionalDouble(po4Text)

                    val invalidOptional =
                        (ghText.isNotBlank() && gh == null) ||
                            (khText.isNotBlank() && kh == null) ||
                            (tdsText.isNotBlank() && tds == null) ||
                            (po4Text.isNotBlank() && po4 == null)

                    if (ph == null || temp == null || nh3 == null || no2 == null || no3 == null) {
                        errorText = "Enter valid numeric readings."
                    } else if (invalidOptional) {
                        errorText = "Advanced parameters must be valid non-negative numbers or blank."
                    } else {
                        onSave(ph, temp, nh3, no2, no3, notes, gh, kh, tds, po4)
                    }
                }
            ) {
                Text("Save Log")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun parseOptionalDouble(raw: String): Double? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    return trimmed.toDoubleOrNull()?.takeIf { it >= 0.0 && it.isFinite() }
}

private fun formatCompactNumber(value: Double): String {
    return "%.1f".format(value).trimEnd('0').trimEnd('.')
}
