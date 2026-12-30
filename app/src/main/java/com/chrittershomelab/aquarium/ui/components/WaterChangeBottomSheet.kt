package com.chrittershomelab.aquarium.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.chrittershomelab.aquarium.data.local.entity.WaterChangeEntity
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val QUICK_PERCENT_OPTIONS = listOf(10, 25, 30, 50)
private val COMMON_ADDITIVES = listOf("Prime", "Fertilizer", "Stability", "Stress Coat")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WaterChangeFormBottomSheet(
    tankGallons: Double,
    editingChange: WaterChangeEntity? = null,
    initialPercent: Int? = null,
    suggestedPercent: Int? = null,
    suggestedNitratePpm: Double? = null,
    initialAdditives: String = "",
    resetReminderLabel: String? = null,
    defaultResetReminder: Boolean = true,
    title: String = if (editingChange != null) "Edit Water Change" else "Log Water Change",
    subtitle: String? = null,
    saveButtonLabel: String = if (editingChange != null) "Save Changes" else "Save Water Change",
    onDismiss: () -> Unit,
    onSave: (
        timestamp: Long,
        percentChanged: Int,
        gallonsChanged: Double,
        additives: String,
        notes: String,
        resetReminder: Boolean
    ) -> Unit
) {
    val isEditMode = editingChange != null
    val resolvedSuggested = suggestedPercent?.takeIf { !isEditMode && it in 1..100 }
    val resolvedInitialPercent = (
        editingChange?.percentChanged
            ?: initialPercent
            ?: resolvedSuggested
            ?: 25
        ).coerceIn(1, 100)
    val resolvedInitialGallons = editingChange?.gallonsChanged
        ?: calculateGallons(tankGallons, resolvedInitialPercent)

    val quickPercentOptions = remember(resolvedSuggested) {
        if (resolvedSuggested != null && resolvedSuggested !in QUICK_PERCENT_OPTIONS) {
            (QUICK_PERCENT_OPTIONS + resolvedSuggested).sorted()
        } else {
            QUICK_PERCENT_OPTIONS
        }
    }

    var timestampMillis by remember(editingChange) {
        mutableLongStateOf(editingChange?.timestamp ?: System.currentTimeMillis())
    }
    var percentText by remember(editingChange, initialPercent, resolvedSuggested) {
        mutableStateOf(resolvedInitialPercent.toString())
    }
    var gallonsText by remember(editingChange, initialPercent, resolvedSuggested, tankGallons) {
        mutableStateOf(formatOneDecimal(resolvedInitialGallons))
    }
    var additivesText by remember(editingChange, initialAdditives) {
        mutableStateOf(editingChange?.additives ?: initialAdditives)
    }
    var notesText by remember(editingChange) {
        mutableStateOf(editingChange?.notes.orEmpty())
    }
    var resetReminderChecked by remember(editingChange, resetReminderLabel, defaultResetReminder) {
        mutableStateOf(!isEditMode && resetReminderLabel != null && defaultResetReminder)
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val parsedPercent = percentText.trim().toIntOrNull()
    val percentError = when {
        percentText.isBlank() -> "Required"
        parsedPercent == null -> "Invalid number"
        parsedPercent !in 1..100 -> "Must be 1–100%"
        else -> null
    }

    val parsedGallons = gallonsText.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
    val gallonsError = when {
        gallonsText.isBlank() -> "Required"
        parsedGallons == null -> "Invalid number"
        parsedGallons <= 0.0 -> "Must be > 0"
        else -> null
    }

    val dateLabel = remember(timestampMillis) {
        val dt = Instant.ofEpochMilli(timestampMillis).atZone(ZoneId.systemDefault()).toLocalDateTime()
        dt.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()))
    }
    val timeLabel = remember(timestampMillis) {
        val dt = Instant.ofEpochMilli(timestampMillis).atZone(ZoneId.systemDefault()).toLocalDateTime()
        dt.format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WaterDrop,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(8.dp).size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    val resolvedSubtitle = subtitle
                        ?: if (isEditMode) {
                            "Recorded ${formatShortDateTime(timestampMillis)}"
                        } else if (tankGallons > 0.0) {
                            "Tank volume: ${formatGallonLabel(tankGallons)} gal"
                        } else {
                            "Record percent and volume changed"
                        }
                    Text(
                        text = resolvedSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Date & time row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(dateLabel, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { showTimePicker = true },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(timeLabel, maxLines = 1)
                }
            }

            // Quick percentage chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val volumeLabel = when {
                    resolvedSuggested != null && suggestedNitratePpm != null && suggestedNitratePpm.isFinite() -> {
                        val ppmLabel = if (suggestedNitratePpm % 1.0 == 0.0) {
                            suggestedNitratePpm.toInt().toString()
                        } else {
                            String.format(Locale.US, "%.1f", suggestedNitratePpm)
                        }
                        "Volume Changed — Suggested: $resolvedSuggested% for NO₃ $ppmLabel ppm"
                    }
                    resolvedSuggested != null -> "Volume Changed — Suggested: $resolvedSuggested%"
                    else -> "Volume Changed"
                }
                Text(
                    text = volumeLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (resolvedSuggested != null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    quickPercentOptions.forEach { pct ->
                        val selected = parsedPercent == pct
                        val isSuggested = resolvedSuggested != null && pct == resolvedSuggested
                        val containerColor = when {
                            selected -> MaterialTheme.colorScheme.primaryContainer
                            isSuggested -> MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            else -> Color.Transparent
                        }
                        val contentColor = when {
                            selected -> MaterialTheme.colorScheme.onPrimaryContainer
                            isSuggested -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val borderStroke = when {
                            selected -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            isSuggested -> BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.8f))
                            else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        }
                        Surface(
                            onClick = {
                                percentText = pct.toString()
                                if (tankGallons > 0.0) {
                                    gallonsText = formatOneDecimal(calculateGallons(tankGallons, pct))
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 36.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = containerColor,
                            contentColor = contentColor,
                            border = borderStroke
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "$pct%",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected || isSuggested) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // Numeric inputs for % and gallons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = percentText,
                    onValueChange = { raw ->
                        val filtered = raw.filter { it.isDigit() }.take(3)
                        percentText = filtered
                        val pct = filtered.toIntOrNull()
                        if (pct != null && pct in 1..100 && tankGallons > 0.0) {
                            gallonsText = formatOneDecimal(calculateGallons(tankGallons, pct))
                        }
                    },
                    label = { Text("Percent (%)") },
                    suffix = { Text("%") },
                    isError = percentError != null,
                    supportingText = percentError?.let { msg -> { Text(msg) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )

                OutlinedTextField(
                    value = gallonsText,
                    onValueChange = { raw ->
                        val filtered = raw.filter { it.isDigit() || it == '.' }
                        gallonsText = filtered
                    },
                    label = { Text("Gallons") },
                    suffix = { Text("gal") },
                    isError = gallonsError != null,
                    supportingText = gallonsError?.let { msg -> { Text(msg) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            // Auto-calculated summary callout
            if (tankGallons > 0.0 && parsedPercent != null && parsedPercent in 1..100) {
                val calcGal = calculateGallons(tankGallons, parsedPercent)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = "$parsedPercent% of ${formatGallonLabel(tankGallons)} gal = ${formatOneDecimal(calcGal)} gal",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Additives / Treatments
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = additivesText,
                    onValueChange = { additivesText = it },
                    label = { Text("Additives / Treatments (optional)") },
                    placeholder = { Text("e.g., Seachem Prime, Easy Green") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    COMMON_ADDITIVES.forEach { additive ->
                        val tokens = additivesText
                            .split(",")
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                        val selected = tokens.any { it.equals(additive, ignoreCase = true) }
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val nextTokens = if (selected) {
                                    tokens.filterNot { it.equals(additive, ignoreCase = true) }
                                } else {
                                    tokens + additive
                                }
                                additivesText = nextTokens.joinToString(", ")
                            },
                            label = { Text(additive) }
                        )
                    }
                }
            }

            // Optional notes
            OutlinedTextField(
                value = notesText,
                onValueChange = { notesText = it },
                label = { Text("Notes (optional)") },
                placeholder = { Text("e.g., Vacuumed substrate, trimmed stems") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            // Reverse sync: reset active WATER_CHANGE reminder when logging manually
            if (!isEditMode && resetReminderLabel != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { resetReminderChecked = !resetReminderChecked },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = resetReminderChecked,
                            onCheckedChange = { resetReminderChecked = it }
                        )
                        Spacer(Modifier.width(4.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Also reset Water Change reminder?",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = resetReminderLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    enabled = percentError == null && gallonsError == null && parsedPercent != null && parsedGallons != null,
                    onClick = {
                        val safePercent = parsedPercent ?: return@Button
                        val safeGallons = parsedGallons ?: return@Button
                        onSave(
                            timestampMillis,
                            safePercent,
                            safeGallons,
                            additivesText.trim(),
                            notesText.trim(),
                            resetReminderChecked
                        )
                    }
                ) {
                    Text(saveButtonLabel)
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
}

private fun calculateGallons(tankGallons: Double, percentChanged: Int): Double {
    if (tankGallons <= 0.0) return 0.0
    return ((tankGallons * (percentChanged / 100.0)) * 10.0).roundToInt() / 10.0
}

private fun formatOneDecimal(value: Double): String {
    return String.format(Locale.US, "%.1f", value)
}

private fun formatGallonLabel(gallons: Double): String {
    return if (kotlin.math.abs(gallons - gallons.roundToInt().toDouble()) < 0.05) {
        gallons.roundToInt().toString()
    } else {
        formatOneDecimal(gallons)
    }
}
