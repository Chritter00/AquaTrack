package com.chrittershomelab.aquarium.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.repository.FilterCatalogRepository
import com.chrittershomelab.aquarium.domain.BioloadCalculator
import com.chrittershomelab.aquarium.domain.model.FilterCatalogItem
import com.chrittershomelab.aquarium.domain.model.FilterMediaRating
import com.chrittershomelab.aquarium.domain.model.FilterType

enum class FilterPickerTab {
    CATALOG,
    CUSTOM
}

private val PICKER_FILTER_TYPES = listOf(
    FilterType.CANISTER,
    FilterType.HOB,
    FilterType.SPONGE,
    FilterType.SUMP,
    FilterType.UNDERGRAVEL
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilterPickerDialog(
    catalog: List<FilterCatalogItem>,
    initialFilter: TankFiltrationEntity? = null,
    initialTypeFilter: FilterType? = null,
    lockedFilterType: FilterType? = null,
    initialTab: FilterPickerTab = if (initialFilter?.catalogId == FilterCatalogItem.CUSTOM_ID) {
        FilterPickerTab.CUSTOM
    } else {
        FilterPickerTab.CATALOG
    },
    showTabsAndTypeChips: Boolean = lockedFilterType == null,
    tankId: Long = 0L,
    onDismiss: () -> Unit,
    onSelect: (TankFiltrationEntity) -> Unit
) {
    var showCustomForm by remember(initialFilter, initialTab, lockedFilterType) {
        mutableStateOf(lockedFilterType == null && initialTab == FilterPickerTab.CUSTOM)
    }
    var searchQuery by remember { mutableStateOf("") }
    var selectedTypeFilter by remember(initialTypeFilter) { mutableStateOf(initialTypeFilter) }
    val activeTypeFilter = lockedFilterType ?: selectedTypeFilter

    // Custom filter fields
    var customName by remember(initialFilter) {
        mutableStateOf(
            if (initialFilter?.catalogId == FilterCatalogItem.CUSTOM_ID) initialFilter.label else ""
        )
    }
    var customType by remember(initialFilter) {
        mutableStateOf(
            if (initialFilter?.catalogId == FilterCatalogItem.CUSTOM_ID) initialFilter.filterType else FilterType.CANISTER
        )
    }
    var customLoadedGphText by remember(initialFilter) {
        mutableStateOf(
            initialFilter?.loadedGph?.let { formatSpecNumber(it) } ?: ""
        )
    }
    var customEmptyGphText by remember(initialFilter) {
        mutableStateOf(
            initialFilter?.emptyGph?.let { formatSpecNumber(it) } ?: ""
        )
    }
    var customMaxGalText by remember(initialFilter) {
        mutableStateOf(
            initialFilter?.maxGal?.let { formatSpecNumber(it) } ?: ""
        )
    }
    var customBaskets by remember(initialFilter) {
        mutableIntStateOf((initialFilter?.mediaBaskets ?: 2).coerceIn(1, 8))
    }
    var customWattageText by remember(initialFilter) {
        mutableStateOf(
            initialFilter?.wattage?.let { formatSpecNumber(it) } ?: ""
        )
    }
    var customWaterVolText by remember(initialFilter) {
        mutableStateOf(
            initialFilter?.externalWaterVolumeGal?.takeIf { it > 0.0 }?.let {
                BioloadCalculator.formatVolumeGal(it)
            } ?: ""
        )
    }
    var customHasMech by remember(initialFilter) {
        mutableStateOf(initialFilter?.hasMechanical ?: true)
    }
    var customHasBio by remember(initialFilter) {
        mutableStateOf(initialFilter?.hasBiological ?: true)
    }
    var customHasChem by remember(initialFilter) {
        mutableStateOf(initialFilter?.hasChemical ?: false)
    }
    var customError by remember { mutableStateOf<String?>(null) }

    val filteredItems = remember(catalog, searchQuery, activeTypeFilter) {
        FilterCatalogRepository.filterItems(catalog, searchQuery, activeTypeFilter)
    }

    val dialogTitle = when {
        lockedFilterType != null -> "Select ${lockedFilterType.shortLabel} Filter"
        !showTabsAndTypeChips && showCustomForm -> if (initialFilter != null) "Edit Custom Filter" else "Custom Filter"
        initialFilter != null -> "Change Filter Model"
        else -> "Select Filter"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                dialogTitle,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (showTabsAndTypeChips) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !showCustomForm,
                            onClick = { showCustomForm = false },
                            label = { Text("Catalog (${catalog.size})") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = showCustomForm,
                            onClick = { showCustomForm = true },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Tune,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("Custom Filter") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (!showCustomForm) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search Fluval, AquaClear, Tidal, Eheim...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (showTabsAndTypeChips && lockedFilterType == null) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FilterChip(
                                selected = selectedTypeFilter == null,
                                onClick = { selectedTypeFilter = null },
                                label = { Text("All") }
                            )
                            PICKER_FILTER_TYPES.forEach { type ->
                                FilterChip(
                                    selected = selectedTypeFilter == type,
                                    onClick = {
                                        selectedTypeFilter = if (selectedTypeFilter == type) null else type
                                    },
                                    label = { Text(type.shortLabel) }
                                )
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(290.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (filteredItems.isEmpty()) {
                            item(key = "empty_filter_search") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "No matching filters found.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (showTabsAndTypeChips) {
                                        TextButton(onClick = { showCustomForm = true }) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Enter Custom Filter Specs")
                                        }
                                    }
                                }
                            }
                        } else {
                            items(filteredItems, key = { it.id }) { item ->
                                val isCurrent = initialFilter?.catalogId == item.id
                                Card(
                                    onClick = {
                                        onSelect(
                                            TankFiltrationEntity(
                                                id = initialFilter?.id ?: 0L,
                                                tankId = initialFilter?.tankId ?: tankId,
                                                filterType = item.filterType,
                                                mediaRating = FilterMediaRating.STANDARD,
                                                label = item.displayName,
                                                enabled = initialFilter?.enabled ?: true,
                                                catalogId = item.id,
                                                loadedGph = item.loadedGph,
                                                emptyGph = item.emptyGph,
                                                maxGal = item.maxGal,
                                                bioScore = item.bioScore,
                                                mediaBaskets = item.mediaBaskets,
                                                wattage = item.wattage,
                                                hasMechanical = item.supportsMechanical,
                                                hasBiological = item.supportsBiological,
                                                hasChemical = item.supportsChemical,
                                                externalWaterVolumeGal = item.externalWaterVolumeGal
                                            )
                                        )
                                    },
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isCurrent) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerLow
                                        }
                                    ),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isCurrent) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        }
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = item.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = item.filterType.shortLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Text(
                                            text = buildString {
                                                append("Rated ${formatSpecNumber(item.minGal)}–${formatSpecNumber(item.maxGal)} gal")
                                                append(" • ${formatSpecNumber(item.loadedGph)} GPH loaded (${formatSpecNumber(item.emptyGph)} empty)")
                                                if (item.externalWaterVolumeGal > 0.0) {
                                                    append(" • +${BioloadCalculator.formatVolumeGal(item.externalWaterVolumeGal)}g water")
                                                }
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                if (item.supportsMechanical) MediaStageBadge("Mech")
                                                if (item.supportsBiological) MediaStageBadge("Bio")
                                                if (item.supportsChemical) MediaStageBadge("Chem")
                                            }
                                            val basketsLabel = if (item.mediaBaskets > 1) "${item.mediaBaskets} baskets • " else ""
                                            val wattsLabel = if (item.wattage > 0.0) "${formatSpecNumber(item.wattage)}W" else ""
                                            Text(
                                                text = "$basketsLabel$wattsLabel".trimEnd(' ', '•'),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(310.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = customName,
                            onValueChange = { customName = it; customError = null },
                            label = { Text("Filter Name / Model") },
                            placeholder = { Text("e.g., SunSun HW-302") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text("Type", style = MaterialTheme.typography.labelMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            PICKER_FILTER_TYPES.forEach { type ->
                                FilterChip(
                                    selected = customType == type,
                                    onClick = { customType = type },
                                    label = { Text(type.shortLabel) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customLoadedGphText,
                                onValueChange = { customLoadedGphText = it; customError = null },
                                label = { Text("Loaded GPH *") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = customEmptyGphText,
                                onValueChange = { customEmptyGphText = it },
                                label = { Text("Empty GPH") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customMaxGalText,
                                onValueChange = { customMaxGalText = it },
                                label = { Text("Max Rated Gal") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = customWattageText,
                                onValueChange = { customWattageText = it },
                                label = { Text("Watts") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        OutlinedTextField(
                            value = customWaterVolText,
                            onValueChange = { customWaterVolText = it },
                            label = { Text("External Water Vol (gal)") },
                            placeholder = { Text("0.0 (loaded free water)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Media Baskets / Trays", style = MaterialTheme.typography.labelLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = { if (customBaskets > 1) customBaskets-- }) { Text("-") }
                                Text(
                                    text = "$customBaskets",
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                                TextButton(onClick = { if (customBaskets < 8) customBaskets++ }) { Text("+") }
                            }
                        }

                        Text("Active Media Stages", style = MaterialTheme.typography.labelMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FilterChip(
                                selected = customHasMech,
                                onClick = { customHasMech = !customHasMech },
                                label = { Text("Mechanical") }
                            )
                            FilterChip(
                                selected = customHasBio,
                                onClick = { customHasBio = !customHasBio },
                                label = { Text("Biological") }
                            )
                            FilterChip(
                                selected = customHasChem,
                                onClick = { customHasChem = !customHasChem },
                                label = { Text("Chemical") }
                            )
                        }

                        customError?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (showCustomForm) {
                TextButton(
                    onClick = {
                        val loadedGph = customLoadedGphText.toDoubleOrNull()
                        if (loadedGph == null || loadedGph <= 0.0) {
                            customError = "Enter a valid positive Loaded GPH."
                            return@TextButton
                        }
                        val emptyGph = customEmptyGphText.toDoubleOrNull()?.takeIf { it > 0.0 }
                        val maxGal = customMaxGalText.toDoubleOrNull()?.takeIf { it > 0.0 }
                        val wattage = customWattageText.toDoubleOrNull()?.takeIf { it >= 0.0 }
                        val externalWaterVolGal = customWaterVolText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                        val estimatedBioScore = ((customType.baseOffsetShare * 28.0) + (customBaskets * 0.8))
                            .coerceIn(1.5, 10.0)
                        onSelect(
                            TankFiltrationEntity(
                                id = initialFilter?.id ?: 0L,
                                tankId = initialFilter?.tankId ?: tankId,
                                filterType = customType,
                                mediaRating = FilterMediaRating.STANDARD,
                                label = customName.trim().ifBlank { "Custom ${customType.shortLabel}" },
                                enabled = initialFilter?.enabled ?: true,
                                catalogId = FilterCatalogItem.CUSTOM_ID,
                                loadedGph = loadedGph,
                                emptyGph = emptyGph,
                                maxGal = maxGal,
                                bioScore = estimatedBioScore,
                                mediaBaskets = customBaskets,
                                wattage = wattage,
                                hasMechanical = customHasMech,
                                hasBiological = customHasBio,
                                hasChemical = customHasChem,
                                externalWaterVolumeGal = externalWaterVolGal
                            )
                        )
                    }
                ) {
                    Text(if (initialFilter != null) "Save Filter" else "Add Filter")
                }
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
fun FilterSummaryCard(
    filter: TankFiltrationEntity,
    catalogItem: FilterCatalogItem? = null,
    onChangeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = filter.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = filter.filterType.shortLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            val loadedGph = filter.loadedGph ?: filter.emptyGph
            Text(
                text = buildString {
                    when {
                        catalogItem != null -> {
                            append("Rated ${formatSpecNumber(catalogItem.minGal)}–${formatSpecNumber(catalogItem.maxGal)} gal • ")
                        }
                        filter.maxGal != null && filter.maxGal > 0.0 -> {
                            append("Rated up to ${formatSpecNumber(filter.maxGal)} gal • ")
                        }
                    }
                    if (loadedGph != null && loadedGph > 0.0) {
                        append("${formatSpecNumber(loadedGph)} GPH loaded")
                    } else {
                        append("0 GPH")
                    }
                    val emptyGph = filter.emptyGph
                    if (emptyGph != null && emptyGph > 0.0 && emptyGph != loadedGph) {
                        append(" (${formatSpecNumber(emptyGph)} empty)")
                    }
                    if (filter.externalWaterVolumeGal > 0.0) {
                        append(" • +${BioloadCalculator.formatVolumeGal(filter.externalWaterVolumeGal)}g water")
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (filter.hasMechanical) MediaStageBadge("Mech")
                    if (filter.hasBiological) MediaStageBadge("Bio")
                    if (filter.hasChemical) MediaStageBadge("Chem")
                }
                TextButton(
                    onClick = onChangeClick,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 8.dp,
                        vertical = 2.dp
                    )
                ) {
                    Text("Change", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
fun MediaStageBadge(label: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

fun formatSpecNumber(value: Double): String {
    return if (value % 1.0 == 0.0) value.toInt().toString() else "%.1f".format(value)
}
