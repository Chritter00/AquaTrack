package com.chrittershomelab.aquarium.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.chrittershomelab.aquarium.domain.AdditiveCategory
import com.chrittershomelab.aquarium.domain.AdditiveDoseBasis
import com.chrittershomelab.aquarium.domain.AdditiveDosageCalculator
import com.chrittershomelab.aquarium.domain.TreatmentOption
import com.chrittershomelab.aquarium.domain.WaterChangeMethod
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
private val ADDITIVE_CATEGORIES = listOf(
    AdditiveCategory.CONDITIONERS,
    AdditiveCategory.FERTILIZERS,
    AdditiveCategory.MINERALS,
    AdditiveCategory.BACTERIA
)
private val AdditiveAccent = Color(0xFF2EF2A1)
private val OnAdditiveAccent = Color(0xFF003824)
private val CategoryButtonBg = Color(0xFF182B2C)
private val CategoryButtonOutline = Color(0xFF243B3C)
private val CategoryButtonActiveAccent = Color(0xFF22D3A6)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaterChangeFormBottomSheet(
    tankGallons: Double,
    editingChange: WaterChangeEntity? = null,
    initialPercent: Int? = null,
    suggestedPercent: Int? = null,
    suggestedNitratePpm: Double? = null,
    initialAdditives: String = "",
    waterChangeMethod: WaterChangeMethod = WaterChangeMethod.BUCKETS,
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
    var additivesText by remember(editingChange) {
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
    var showFertilizerPicker by remember { mutableStateOf(false) }
    var activeTreatmentCategory by remember { mutableStateOf<AdditiveCategory?>(null) }
    var remineralizeRoUseNewWater by remember { mutableStateOf(false) }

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
                                    val newGallons = calculateGallons(tankGallons, pct)
                                    gallonsText = formatOneDecimal(newGallons)
                                    additivesText = AdditiveDosageCalculator.recalculateNewWaterDoses(
                                        currentText = additivesText,
                                        tankGallons = tankGallons,
                                        changedGallons = newGallons,
                                        remineralizeUseNewWater = remineralizeRoUseNewWater,
                                        waterChangeMethod = waterChangeMethod
                                    )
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
                            val newGallons = calculateGallons(tankGallons, pct)
                            gallonsText = formatOneDecimal(newGallons)
                            additivesText = AdditiveDosageCalculator.recalculateNewWaterDoses(
                                currentText = additivesText,
                                tankGallons = tankGallons,
                                changedGallons = newGallons,
                                remineralizeUseNewWater = remineralizeRoUseNewWater,
                                waterChangeMethod = waterChangeMethod
                            )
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
                        val newGallons = filtered.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
                        if (newGallons != null) {
                            additivesText = AdditiveDosageCalculator.recalculateNewWaterDoses(
                                currentText = additivesText,
                                tankGallons = tankGallons,
                                changedGallons = newGallons,
                                remineralizeUseNewWater = remineralizeRoUseNewWater,
                                waterChangeMethod = waterChangeMethod
                            )
                        }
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
            val effectiveChangedGallons = parsedGallons?.takeIf { it > 0.0 } ?: 0.0
            val selectedFertilizerIds = remember(additivesText) {
                AdditiveDosageCalculator.extractSelectedFertilizerIds(additivesText)
            }
            val selectedCapHelpers = remember(
                additivesText,
                tankGallons,
                effectiveChangedGallons,
                remineralizeRoUseNewWater,
                waterChangeMethod
            ) {
                val helpers = mutableListOf<String>()
                AdditiveDosageCalculator.ALL_TREATMENTS
                    .filter { it.isSeachemLiquid && AdditiveDosageCalculator.isTreatmentSelected(additivesText, it) }
                    .forEach { treatment ->
                        val useOverride = remineralizeRoUseNewWater && treatment.category == AdditiveCategory.MINERALS
                        AdditiveDosageCalculator.calculateTreatmentDose(
                            option = treatment,
                            tankGallons = tankGallons,
                            changedGallons = effectiveChangedGallons,
                            useNewWaterOverride = useOverride,
                            waterChangeMethod = waterChangeMethod
                        )?.let { dose ->
                            helpers.add("${treatment.displayName}: ${AdditiveDosageCalculator.formatSeachemCapHelper(dose)}")
                        }
                    }
                AdditiveDosageCalculator.FERTILIZER_OPTIONS
                    .filter { it.isSeachemLiquid && it.id in selectedFertilizerIds }
                    .forEach { fert ->
                        AdditiveDosageCalculator.calculateFertilizerDose(fert, tankGallons)?.let { dose ->
                            helpers.add("${fert.name}: ${AdditiveDosageCalculator.formatSeachemCapHelper(dose)}")
                        }
                    }
                helpers
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = additivesText,
                    onValueChange = { additivesText = it },
                    label = { Text("Additives / Treatments (optional)") },
                    placeholder = { Text("e.g., Prime (3.8 mL), Easy Green (7.5 mL)") },
                    minLines = 1,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                val categoryCounts = remember(additivesText, selectedFertilizerIds) {
                    ADDITIVE_CATEGORIES.associateWith { category ->
                        if (category == AdditiveCategory.FERTILIZERS) {
                            selectedFertilizerIds.size
                        } else {
                            AdditiveDosageCalculator.extractSelectedTreatmentIds(additivesText, category).size
                        }
                    }
                }
                val totalSelectedCount = categoryCounts.values.sum()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Tap a category to pick & calculate doses",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (totalSelectedCount > 0) {
                        Text(
                            text = "$totalSelectedCount selected",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = CategoryButtonActiveAccent
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ADDITIVE_CATEGORIES.chunked(2).forEach { rowCategories ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowCategories.forEach { category ->
                                val activeCount = categoryCounts[category] ?: 0
                                AdditiveQuickChip(
                                    label = category.chipLabel,
                                    selectedCount = activeCount,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        if (category == AdditiveCategory.FERTILIZERS) {
                                            showFertilizerPicker = true
                                        } else {
                                            activeTreatmentCategory = category
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
                DosingMethodReminderNote(
                    methodNote = AdditiveDosageCalculator.formatConditionerMethodNote(
                        method = waterChangeMethod,
                        tankGallons = tankGallons,
                        changedGallons = effectiveChangedGallons
                    )
                )
                if (selectedCapHelpers.isNotEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Seachem Bottle Cap Guide",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = AdditiveAccent
                            )
                            selectedCapHelpers.forEach { helper ->
                                Text(
                                    text = helper,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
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
                        val finalAdditives = AdditiveDosageCalculator.recalculateNewWaterDoses(
                            currentText = additivesText,
                            tankGallons = tankGallons,
                            changedGallons = safeGallons,
                            remineralizeUseNewWater = remineralizeRoUseNewWater,
                            waterChangeMethod = waterChangeMethod
                        ).trim()
                        onSave(
                            timestampMillis,
                            safePercent,
                            safeGallons,
                            finalAdditives,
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
    if (showFertilizerPicker) {
        FertilizerPickerBottomSheet(
            tankGallons = tankGallons,
            initialSelectedIds = AdditiveDosageCalculator.extractSelectedFertilizerIds(additivesText),
            onDismiss = { showFertilizerPicker = false },
            onApply = { chosenIds ->
                additivesText = AdditiveDosageCalculator.applySelectedFertilizers(
                    currentText = additivesText,
                    selectedIds = chosenIds,
                    tankGallons = tankGallons
                )
                showFertilizerPicker = false
            }
        )
    }

    val selectedCategory = activeTreatmentCategory
    if (selectedCategory != null) {
        val effectiveChangedGallons = parsedGallons?.takeIf { it > 0.0 } ?: 0.0
        TreatmentCategoryPickerBottomSheet(
            category = selectedCategory,
            tankGallons = tankGallons,
            changedGallons = effectiveChangedGallons,
            waterChangeMethod = waterChangeMethod,
            initialSelectedIds = AdditiveDosageCalculator.extractSelectedTreatmentIds(additivesText, selectedCategory),
            initialUseNewWaterOverride = selectedCategory == AdditiveCategory.MINERALS && remineralizeRoUseNewWater,
            onDismiss = { activeTreatmentCategory = null },
            onApply = { chosenIds, useNewWaterOverride ->
                if (selectedCategory == AdditiveCategory.MINERALS) {
                    remineralizeRoUseNewWater = useNewWaterOverride
                }
                additivesText = AdditiveDosageCalculator.applySelectedTreatments(
                    currentText = additivesText,
                    category = selectedCategory,
                    selectedIds = chosenIds,
                    tankGallons = tankGallons,
                    changedGallons = effectiveChangedGallons,
                    useNewWaterOverride = useNewWaterOverride,
                    waterChangeMethod = waterChangeMethod
                )
                activeTreatmentCategory = null
            }
        )
    }
}

@Composable
private fun AdditiveQuickChip(
    label: String,
    selectedCount: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val selected = selectedCount > 0
    val containerColor = if (selected) {
        CategoryButtonActiveAccent.copy(alpha = 0.14f)
    } else {
        CategoryButtonBg
    }
    val contentColor = if (selected) {
        CategoryButtonActiveAccent
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val borderStroke = if (selected) {
        BorderStroke(1.25.dp, CategoryButtonActiveAccent)
    } else {
        BorderStroke(1.dp, CategoryButtonOutline)
    }
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 44.dp),
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        contentColor = contentColor,
        border = borderStroke,
        tonalElevation = if (selected) 0.dp else 2.dp
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (selected) 10.dp else 12.dp,
                    end = if (selected) 6.dp else 8.dp,
                    top = 10.dp,
                    bottom = 10.dp
                )
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(1f)
            )
            if (selected) {
                Spacer(Modifier.width(4.dp))
                Surface(
                    shape = CircleShape,
                    color = CategoryButtonActiveAccent,
                    contentColor = OnAdditiveAccent
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(width = if (selectedCount >= 10) 24.dp else 20.dp, height = 20.dp)
                    ) {
                        Text(
                            text = selectedCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            Spacer(Modifier.width(2.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = if (selected) CategoryButtonActiveAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FertilizerPickerBottomSheet(
    tankGallons: Double,
    initialSelectedIds: Set<String>,
    onDismiss: () -> Unit,
    onApply: (Set<String>) -> Unit
) {
    var selectedIds by remember(initialSelectedIds) { mutableStateOf(initialSelectedIds) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Select Fertilizers",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (tankGallons > 0.0) {
                            "Doses calculated for ${formatGallonLabel(tankGallons)} gal tank volume"
                        } else {
                            "Enter tank volume in Tank Profile for auto-dosing"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (selectedIds.isNotEmpty()) {
                    TextButton(onClick = { selectedIds = emptySet() }) {
                        Text("Clear", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AdditiveDosageCalculator.FERTILIZERS_BY_BRAND.forEach { (brand, options) ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = brand,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = AdditiveAccent
                        )
                        options.forEach { fert ->
                            val isChecked = fert.id in selectedIds
                            val calculatedDose = fert.calculateDose(tankGallons)
                            val dosePreview = calculatedDose?.let {
                                AdditiveDosageCalculator.formatDose(it, fert.unit)
                            }
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedIds = if (isChecked) {
                                            selectedIds - fert.id
                                        } else {
                                            selectedIds + fert.id
                                        }
                                    },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isChecked) {
                                    AdditiveAccent.copy(alpha = 0.12f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                border = BorderStroke(
                                    width = if (isChecked) 1.25.dp else 1.dp,
                                    color = if (isChecked) {
                                        AdditiveAccent
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                    }
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            selectedIds = if (checked) {
                                                selectedIds + fert.id
                                            } else {
                                                selectedIds - fert.id
                                            }
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = AdditiveAccent,
                                            checkmarkColor = OnAdditiveAccent
                                        )
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = fert.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        val metaText = buildString {
                                            append(fert.doseLabel)
                                            if (fert.note != null) {
                                                append(" • ")
                                                append(fert.note)
                                            }
                                        }
                                        Text(
                                            text = metaText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (fert.isSeachemLiquid && calculatedDose != null) {
                                            Text(
                                                text = AdditiveDosageCalculator.formatSeachemCapHelper(calculatedDose),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                            )
                                        } else if (fert.isSeachemLiquid) {
                                            Text(
                                                text = AdditiveDosageCalculator.SEACHEM_CAP_NOTE,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                            )
                                        }
                                    }
                                    if (dosePreview != null) {
                                        Spacer(Modifier.width(8.dp))
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isChecked) {
                                                AdditiveAccent.copy(alpha = 0.2f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            }
                                        ) {
                                            Text(
                                                text = dosePreview,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isChecked) {
                                                    AdditiveAccent
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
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
                    onClick = { onApply(selectedIds) }
                ) {
                    val count = selectedIds.size
                    Text(if (count > 0) "Apply ($count)" else "Apply")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TreatmentCategoryPickerBottomSheet(
    category: AdditiveCategory,
    tankGallons: Double,
    changedGallons: Double,
    waterChangeMethod: WaterChangeMethod,
    initialSelectedIds: Set<String>,
    initialUseNewWaterOverride: Boolean,
    onDismiss: () -> Unit,
    onApply: (Set<String>, Boolean) -> Unit
) {
    var selectedIds by remember(category, initialSelectedIds) { mutableStateOf(initialSelectedIds) }
    var useNewWaterOverride by remember(category, initialUseNewWaterOverride) {
        mutableStateOf(initialUseNewWaterOverride)
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val options = remember(category) { AdditiveDosageCalculator.optionsForCategory(category) }
    val groupedOptions = remember(options) {
        options.groupBy { it.group ?: category.sheetTitle }.toList()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = category.sheetTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    val subtitleText = when (category) {
                        AdditiveCategory.CONDITIONERS -> {
                            AdditiveDosageCalculator.formatConditionerMethodNote(
                                method = waterChangeMethod,
                                tankGallons = tankGallons,
                                changedGallons = changedGallons
                            )
                        }
                        AdditiveCategory.MINERALS -> {
                            if (useNewWaterOverride) {
                                if (changedGallons > 0.0) {
                                    "Doses calculated for ${formatGallonLabel(changedGallons)} gal new water"
                                } else {
                                    "Enter water change volume for auto-dosing"
                                }
                            } else {
                                if (tankGallons > 0.0) {
                                    "Doses calculated for ${formatGallonLabel(tankGallons)} gal tank volume"
                                } else {
                                    "Enter tank volume in Tank Profile for auto-dosing"
                                }
                            }
                        }
                        AdditiveCategory.BACTERIA, AdditiveCategory.FERTILIZERS -> {
                            if (tankGallons > 0.0) {
                                "Doses calculated for ${formatGallonLabel(tankGallons)} gal tank volume"
                            } else {
                                "Enter tank volume in Tank Profile for auto-dosing"
                            }
                        }
                    }
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (selectedIds.isNotEmpty()) {
                    TextButton(onClick = { selectedIds = emptySet() }) {
                        Text("Clear", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (category == AdditiveCategory.MINERALS) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { useNewWaterOverride = !useNewWaterOverride },
                    shape = RoundedCornerShape(12.dp),
                    color = if (useNewWaterOverride) {
                        AdditiveAccent.copy(alpha = 0.12f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (useNewWaterOverride) {
                            AdditiveAccent.copy(alpha = 0.6f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Remineralizing RO water?",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Use new water volume (${formatGallonLabel(changedGallons)} gal)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = useNewWaterOverride,
                            onCheckedChange = { useNewWaterOverride = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = OnAdditiveAccent,
                                checkedTrackColor = AdditiveAccent
                            )
                        )
                    }
                }
            }

            if (category == AdditiveCategory.CONDITIONERS) {
                DosingMethodReminderNote(
                    methodNote = null,
                    showLabelReminderOnly = true
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                groupedOptions.forEach { (groupName, groupItems) ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = groupName,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = AdditiveAccent
                        )
                        groupItems.forEach { option ->
                            TreatmentOptionRow(
                                option = option,
                                isChecked = option.id in selectedIds,
                                tankGallons = tankGallons,
                                changedGallons = changedGallons,
                                useNewWaterOverride = category == AdditiveCategory.MINERALS && useNewWaterOverride,
                                waterChangeMethod = waterChangeMethod,
                                onToggle = {
                                    selectedIds = if (option.id in selectedIds) {
                                        selectedIds - option.id
                                    } else {
                                        selectedIds + option.id
                                    }
                                }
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
                    onClick = { onApply(selectedIds, useNewWaterOverride) }
                ) {
                    val count = selectedIds.size
                    Text(if (count > 0) "Apply ($count)" else "Apply")
                }
            }
        }
    }
}

@Composable
private fun DosingMethodReminderNote(
    methodNote: String?,
    showLabelReminderOnly: Boolean = false
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(16.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (!showLabelReminderOnly && methodNote != null) {
                    Text(
                        text = methodNote,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = AdditiveDosageCalculator.BOTTLE_LABEL_REMINDER,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TreatmentOptionRow(
    option: TreatmentOption,
    isChecked: Boolean,
    tankGallons: Double,
    changedGallons: Double,
    useNewWaterOverride: Boolean,
    waterChangeMethod: WaterChangeMethod,
    onToggle: () -> Unit
) {
    val calculatedDose = AdditiveDosageCalculator.calculateTreatmentDose(
        option = option,
        tankGallons = tankGallons,
        changedGallons = changedGallons,
        useNewWaterOverride = useNewWaterOverride,
        waterChangeMethod = waterChangeMethod
    )
    val effectiveBasis = AdditiveDosageCalculator.resolveEffectiveBasis(
        option = option,
        useNewWaterOverride = useNewWaterOverride,
        waterChangeMethod = waterChangeMethod
    )
    val dynamicBasisTag = when {
        option.basisTag != null -> option.basisTag
        option.category == AdditiveCategory.CONDITIONERS &&
            option.basis == AdditiveDoseBasis.NEW_WATER_VOLUME &&
            effectiveBasis == AdditiveDoseBasis.TANK_VOLUME -> "Uses full tank volume (Python / Direct Fill)"
        else -> null
    }
    val dosePreview = calculatedDose?.let {
        AdditiveDosageCalculator.formatDose(it, option.unit)
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle),
        shape = RoundedCornerShape(12.dp),
        color = if (isChecked) {
            AdditiveAccent.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            width = if (isChecked) 1.25.dp else 1.dp,
            color = if (isChecked) {
                AdditiveAccent
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = isChecked,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(
                    checkedColor = AdditiveAccent,
                    checkmarkColor = OnAdditiveAccent
                )
            )
            Spacer(Modifier.width(4.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = option.modeLabel ?: option.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val metaText = buildString {
                    append(option.doseLabel)
                    if (option.description != null) {
                        append(" • ")
                        append(option.description)
                    }
                }
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (dynamicBasisTag != null) {
                    Text(
                        text = dynamicBasisTag,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = AdditiveAccent
                    )
                }
                if (option.isSeachemLiquid && calculatedDose != null) {
                    Text(
                        text = AdditiveDosageCalculator.formatSeachemCapHelper(calculatedDose),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                } else if (option.isSeachemLiquid) {
                    Text(
                        text = AdditiveDosageCalculator.SEACHEM_CAP_NOTE,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }
            }
            if (dosePreview != null) {
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isChecked) {
                        AdditiveAccent.copy(alpha = 0.2f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                ) {
                    Text(
                        text = dosePreview,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isChecked) {
                            AdditiveAccent
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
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
