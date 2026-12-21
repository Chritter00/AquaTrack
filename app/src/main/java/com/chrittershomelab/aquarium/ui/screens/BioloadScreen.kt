package com.chrittershomelab.aquarium.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies
import com.chrittershomelab.aquarium.domain.BioloadCalculator
import com.chrittershomelab.aquarium.domain.OverstockingCoverageResult
import com.chrittershomelab.aquarium.domain.model.BioloadBreakdown
import com.chrittershomelab.aquarium.domain.model.FilterCatalogItem
import com.chrittershomelab.aquarium.domain.model.FiltrationStatus
import com.chrittershomelab.aquarium.domain.model.SizeStage
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.domain.model.TankSizePreset
import com.chrittershomelab.aquarium.domain.model.WaterType
import com.chrittershomelab.aquarium.ui.components.BioloadSegmentedBar
import com.chrittershomelab.aquarium.ui.components.EmptyTankPlaceholder
import com.chrittershomelab.aquarium.ui.components.ExperiencedKeeperConfirmDialog
import com.chrittershomelab.aquarium.ui.components.FilterPickerDialog
import com.chrittershomelab.aquarium.ui.components.OverstockingCoverageBanner
import com.chrittershomelab.aquarium.ui.components.SpeciesThumbnail
import com.chrittershomelab.aquarium.ui.components.StatusBadge
import com.chrittershomelab.aquarium.ui.components.TankSelectorBar
import com.chrittershomelab.aquarium.ui.components.bioloadStatusBadgeText
import com.chrittershomelab.aquarium.ui.components.bioloadStatusPalette
import com.chrittershomelab.aquarium.ui.components.copyToClipboard
import com.chrittershomelab.aquarium.ui.components.filtrationStatusPalette
import com.chrittershomelab.aquarium.ui.components.formatEffectiveVolumeLabel
import com.chrittershomelab.aquarium.ui.components.formatSpecNumber
import com.chrittershomelab.aquarium.ui.components.turnoverRateColor
import com.chrittershomelab.aquarium.ui.theme.AquaTrackThemeTokens
import com.chrittershomelab.aquarium.ui.theme.BioloadFilterOffset
import com.chrittershomelab.aquarium.ui.viewmodel.BioloadUiState
import com.chrittershomelab.aquarium.ui.viewmodel.SpeciesCatalogViewModel
import kotlinx.coroutines.launch

@Composable
fun BioloadScreen(
    uiState: BioloadUiState,
    tanks: List<TankEntity>,
    onEnterBioloadTab: () -> Unit,
    onSelectTank: (Long) -> Unit,
    onAddTankClick: () -> Unit,
    onEditTankClick: (TankEntity) -> Unit,
    onSelectSizePreset: (TankSizePreset) -> Unit,
    onUpdateDimensions: (Double, Double, Double, Double, Boolean, WaterType, String?) -> Unit,
    onToggleCo2: (Boolean) -> Unit,
    onAddFilter: (TankFiltrationEntity) -> Unit,
    onReplaceFilter: (Long, TankFiltrationEntity) -> Unit,
    onToggleFilter: (Long, Boolean) -> Unit,
    onUpdateFilterStages: (Long, Boolean?, Boolean?, Boolean?) -> Unit,
    onRemoveFilter: (Long) -> Unit,
    onBuildTankSummary: () -> String?,
    onAdjustStockQuantity: (TankStockWithSpecies, Int) -> Unit,
    onAddSandboxSpecies: (SpeciesEntity, Int, SizeStage) -> Unit,
    onResetSandbox: () -> Unit,
    onApplySandboxToTank: () -> Unit,
    onEnableExperiencedKeeper: () -> Unit,
    computeItemImpactLabel: (TankEntity, TankStockWithSpecies) -> String,
    contentPadding: PaddingValues
) {
    var showAddSpeciesDialog by remember { mutableStateOf(false) }
    var showAddFilterDialog by remember { mutableStateOf(false) }
    var filterBeingReplaced by remember { mutableStateOf<TankFiltrationEntity?>(null) }
    var showExperiencedKeeperDialog by remember { mutableStateOf(false) }
    var dismissedOverrideForTankId by remember { mutableStateOf<Long?>(null) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        onEnterBioloadTab()
    }

    val bannerBottomInset = if (uiState.isSandboxModified) 78.dp else 0.dp

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = contentPadding.calculateTopPadding() + 12.dp,
                bottom = contentPadding.calculateBottomPadding() + 20.dp + bannerBottomInset
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Bioload Calculator", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "Footprint surface exchange + displaced volume + plants + real filter specs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                TankSelectorBar(
                    tanks = tanks,
                    selectedTank = uiState.workingTank ?: uiState.savedTank,
                    onSelectTank = onSelectTank,
                    onAddTankClick = onAddTankClick,
                    onEditTankClick = onEditTankClick
                )
            }

            val workingTank = uiState.workingTank
            val breakdown = uiState.breakdown
            if (workingTank == null || breakdown == null) {
                item {
                    EmptyTankPlaceholder(onCreateTankClick = onAddTankClick)
                }
                return@LazyColumn
            }

            item {
                BioloadBreakdownCard(
                    breakdown = breakdown,
                    hasCo2 = workingTank.hasCo2,
                    filtrations = uiState.workingFiltrations,
                    overstockingCoverage = uiState.overstockingCoverage,
                    isExperiencedKeeper = uiState.isExperiencedKeeper,
                    showOverrideButton = dismissedOverrideForTankId != workingTank.id,
                    onRequestEnableExperiencedKeeper = { showExperiencedKeeperDialog = true },
                    onDismissOverrideButton = { dismissedOverrideForTankId = workingTank.id },
                    onCopySummary = {
                        val summary = onBuildTankSummary()
                        if (summary != null) {
                            copyToClipboard(context, "AquaTrack Tank Summary", summary)
                            scope.launch {
                                snackbarHostState.showSnackbar("Copied ${workingTank.name} summary.")
                            }
                        }
                    }
                )
            }

            item {
                TankGeometryControlsCard(
                    tank = workingTank,
                    onSelectPreset = onSelectSizePreset,
                    onApplyDimensions = onUpdateDimensions,
                    onToggleCo2 = onToggleCo2
                )
            }

            item {
                TankFiltrationSimulatorCard(
                    filtrations = uiState.workingFiltrations,
                    filterCatalog = uiState.filterCatalog,
                    onOpenAddFilterPicker = { showAddFilterDialog = true },
                    onOpenChangeFilterPicker = { filterBeingReplaced = it },
                    onToggleFilter = onToggleFilter,
                    onUpdateFilterStages = onUpdateFilterStages,
                    onRemoveFilter = onRemoveFilter
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Stocking Simulator", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Adjust counts or add hypothetical species",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(onClick = { showAddSpeciesDialog = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Species")
                    }
                }
            }

            if (uiState.workingStock.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = "No species in simulation. Tap \"Add Species\" to test stocking scenarios.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(
                    items = uiState.workingStock,
                    key = { "${it.stock.id}_${it.species.id}_${it.stock.sizeStage.name}" }
                ) { item ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SpeciesThumbnail(species = item.species, size = 44.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.species.commonName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = computeItemImpactLabel(workingTank, item),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (item.species.category == SpeciesCategory.PLANT) {
                                        MaterialTheme.colorScheme.tertiary
                                    } else {
                                        MaterialTheme.colorScheme.secondary
                                    }
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { onAdjustStockQuantity(item, -1) }) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease")
                                }
                                Text(
                                    text = "${item.stock.quantity}",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                IconButton(onClick = { onAdjustStockQuantity(item, +1) }) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Increase")
                                }
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = uiState.isSandboxModified,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    start = 12.dp,
                    end = 12.dp,
                    bottom = contentPadding.calculateBottomPadding() + 8.dp
                )
        ) {
            SimulationStickyBanner(
                onReset = onResetSandbox,
                onApplyToTank = {
                    onApplySandboxToTank()
                    scope.launch {
                        snackbarHostState.showSnackbar("Applied simulation changes to tank.")
                    }
                }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = contentPadding.calculateBottomPadding() + bannerBottomInset + 8.dp)
        )
    }

    if (showAddSpeciesDialog) {
        SimulateAddSpeciesDialog(
            allSpecies = uiState.allSpecies,
            onDismiss = { showAddSpeciesDialog = false },
            onAdd = { species, qty, stage ->
                onAddSandboxSpecies(species, qty, stage)
                showAddSpeciesDialog = false
            }
        )
    }

    if (showAddFilterDialog) {
        FilterPickerDialog(
            catalog = uiState.filterCatalog,
            tankId = uiState.workingTank?.id ?: 0L,
            onDismiss = { showAddFilterDialog = false },
            onSelect = { filter ->
                onAddFilter(filter)
                showAddFilterDialog = false
            }
        )
    }

    filterBeingReplaced?.let { existing ->
        FilterPickerDialog(
            catalog = uiState.filterCatalog,
            initialFilter = existing,
            tankId = existing.tankId,
            onDismiss = { filterBeingReplaced = null },
            onSelect = { updated ->
                onReplaceFilter(existing.id, updated)
                filterBeingReplaced = null
            }
        )
    }

    if (showExperiencedKeeperDialog) {
        ExperiencedKeeperConfirmDialog(
            onDismiss = { showExperiencedKeeperDialog = false },
            onConfirm = {
                showExperiencedKeeperDialog = false
                onEnableExperiencedKeeper()
            }
        )
    }
}

@Composable
private fun SimulationStickyBanner(
    onReset: () -> Unit,
    onApplyToTank: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "Simulating changes",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = onReset,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reset", style = MaterialTheme.typography.labelMedium)
            }
            Button(
                onClick = onApplyToTank,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Apply to Tank", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BioloadBreakdownCard(
    breakdown: BioloadBreakdown,
    hasCo2: Boolean,
    filtrations: List<TankFiltrationEntity>,
    overstockingCoverage: OverstockingCoverageResult?,
    isExperiencedKeeper: Boolean,
    showOverrideButton: Boolean,
    onRequestEnableExperiencedKeeper: () -> Unit,
    onDismissOverrideButton: () -> Unit,
    onCopySummary: () -> Unit
) {
    val palette = bioloadStatusPalette(
        status = breakdown.status,
        isExperiencedKeeper = isExperiencedKeeper,
        overstockingCoverage = overstockingCoverage
    )
    val badgeText = bioloadStatusBadgeText(breakdown, isExperiencedKeeper)
    val filterPalette = filtrationStatusPalette(breakdown.filtrationStatus)
    val statuses = AquaTrackThemeTokens.statusColors
    val enabledFilters = filtrations.filter { it.enabled }
    val cardBorderColor = if (breakdown.filtrationStatus == FiltrationStatus.UNDER_FILTERED) {
        statuses.danger.accent.copy(alpha = 0.55f)
    } else {
        palette.accent.copy(alpha = 0.55f)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, cardBorderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Net Tank Bioload", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${breakdown.footprintAreaSqIn} sq in footprint • ${formatEffectiveVolumeLabel(breakdown)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(onClick = onCopySummary) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy tank summary",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    StatusBadge(text = badgeText, palette = palette)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "${breakdown.netBioloadPercent}%",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.accent,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "net (${breakdown.remainingBufferPercent}% buffer)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                StatusBadge(
                    text = breakdown.filtrationStatus.label,
                    palette = filterPalette
                )
            }

            val warningSummary = breakdown.filtrationWarningSummary
            if (warningSummary != null &&
                (breakdown.filtrationStatus == FiltrationStatus.UNDER_FILTERED ||
                    (breakdown.filtrationStatus == FiltrationStatus.NONE && breakdown.fishLoadPercent > 0.01f))
            ) {
                val warnPalette = if (breakdown.filtrationStatus == FiltrationStatus.UNDER_FILTERED) {
                    statuses.danger
                } else {
                    statuses.caution
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = warnPalette.container.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, warnPalette.accent.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = warnPalette.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${breakdown.filtrationStatus.label} • $warningSummary",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = warnPalette.content
                        )
                    }
                }
            } else if (breakdown.filtrationStatus == FiltrationStatus.ADEQUATE) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = statuses.caution.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Adequate for low-tech/gentle flow (3.0x+).",
                        style = MaterialTheme.typography.bodySmall,
                        color = statuses.caution.content
                    )
                }
            } else if (breakdown.filtrationStatus == FiltrationStatus.HIGH_FLOW) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = statuses.moderate.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "High flow — suitable for high-tech/CO₂ setups or high-flow species.",
                        style = MaterialTheme.typography.bodySmall,
                        color = statuses.moderate.content
                    )
                }
            }

            overstockingCoverage?.let { coverage ->
                OverstockingCoverageBanner(
                    coverage = coverage,
                    isExperiencedKeeper = isExperiencedKeeper,
                    showOverrideButton = showOverrideButton,
                    onRequestEnableExperiencedKeeper = onRequestEnableExperiencedKeeper,
                    onDismissOverrideButton = onDismissOverrideButton
                )
            }

            BioloadSegmentedBar(
                breakdown = breakdown,
                hasCo2 = hasCo2
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatColumn("Fish/Invert", "${breakdown.fishLoadPercent}%", MaterialTheme.colorScheme.secondary)
                StatColumn(
                    "Plant Offset",
                    "-${breakdown.plantOffsetPercent}%${if (hasCo2) " CO₂" else ""}",
                    MaterialTheme.colorScheme.tertiary
                )
                StatColumn(
                    "Filtration",
                    "-${breakdown.filtrationOffsetPercent}%",
                    BioloadFilterOffset
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatColumn(
                    "Real Turnover",
                    if (enabledFilters.isEmpty()) "0.0x" else "${breakdown.turnoverRate}x",
                    turnoverRateColor(
                        turnoverRate = breakdown.turnoverRate,
                        hasActiveFilters = enabledFilters.isNotEmpty()
                    )
                )
                StatColumn(
                    "Target",
                    "${breakdown.targetTurnoverRate}x+",
                    MaterialTheme.colorScheme.onSurfaceVariant
                )
                StatColumn(
                    "Stages Active",
                    buildString {
                        if (breakdown.hasMechanicalCoverage) append("M ")
                        if (breakdown.hasBiologicalCoverage) append("B ")
                        if (breakdown.hasChemicalCoverage) append("C")
                    }.trim().ifEmpty { "None" },
                    MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Turnover uses loaded GPH ÷ effective gallons. Offsets remain capped (plants ≤35%/25 pts, filtration ≤30%/25 pts, combined ≤55%) so stacked filters never zero out waste.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            breakdown.advisories.forEach { advisory ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = statuses.caution.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = advisory,
                        style = MaterialTheme.typography.bodySmall,
                        color = statuses.caution.content
                    )
                }
            }
        }
    }
}

@Composable
private fun StatColumn(label: String, value: String, color: Color) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TankGeometryControlsCard(
    tank: TankEntity,
    onSelectPreset: (TankSizePreset) -> Unit,
    onApplyDimensions: (Double, Double, Double, Double, Boolean, WaterType, String?) -> Unit,
    onToggleCo2: (Boolean) -> Unit
) {
    var lengthText by remember(tank.id) { mutableStateOf(tank.lengthIn.toString()) }
    var widthText by remember(tank.id) { mutableStateOf(tank.widthIn.toString()) }
    var heightText by remember(tank.id) { mutableStateOf(tank.heightIn.toString()) }
    var gallonsText by remember(tank.id) { mutableStateOf(tank.gallons.toString()) }

    val activePreset = TankSizePreset.fromKey(tank.sizePreset)
        ?: TankSizePreset.inferFromDimensions(tank.lengthIn, tank.widthIn, tank.heightIn, tank.gallons)

    LaunchedEffect(tank.lengthIn, tank.widthIn, tank.heightIn, tank.gallons) {
        lengthText = tank.lengthIn.toString()
        widthText = tank.widthIn.toString()
        heightText = tank.heightIn.toString()
        gallonsText = tank.gallons.toString()
    }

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
            Text("Tank Geometry, Presets & CO₂ Simulator", style = MaterialTheme.typography.titleMedium)

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TankSizePreset.entries.forEach { preset ->
                    val chipLabel = preset.shortLabel
                    FilterChip(
                        selected = activePreset == preset,
                        onClick = { onSelectPreset(preset) },
                        label = { Text(chipLabel) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = lengthText,
                    onValueChange = {
                        lengthText = it
                        val l = it.toDoubleOrNull()
                        val w = widthText.toDoubleOrNull()
                        val h = heightText.toDoubleOrNull()
                        val nextPreset = if (activePreset.isVolumeOverride) TankSizePreset.RIMLESS_OVERRIDE else TankSizePreset.CUSTOM
                        val g = if (nextPreset.isVolumeOverride) {
                            gallonsText.toDoubleOrNull()
                        } else if (l != null && w != null && h != null && l > 0 && w > 0 && h > 0) {
                            TankSizePreset.calculateGallons(l, w, h).also { calc -> gallonsText = calc.toString() }
                        } else {
                            gallonsText.toDoubleOrNull()
                        }
                        if (l != null && w != null && h != null && g != null && l > 0 && w > 0 && h > 0 && g > 0) {
                            onApplyDimensions(l, w, h, g, tank.hasCo2, tank.waterType, nextPreset.name)
                        }
                    },
                    label = { Text("L (in)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = widthText,
                    onValueChange = {
                        widthText = it
                        val l = lengthText.toDoubleOrNull()
                        val w = it.toDoubleOrNull()
                        val h = heightText.toDoubleOrNull()
                        val nextPreset = if (activePreset.isVolumeOverride) TankSizePreset.RIMLESS_OVERRIDE else TankSizePreset.CUSTOM
                        val g = if (nextPreset.isVolumeOverride) {
                            gallonsText.toDoubleOrNull()
                        } else if (l != null && w != null && h != null && l > 0 && w > 0 && h > 0) {
                            TankSizePreset.calculateGallons(l, w, h).also { calc -> gallonsText = calc.toString() }
                        } else {
                            gallonsText.toDoubleOrNull()
                        }
                        if (l != null && w != null && h != null && g != null && l > 0 && w > 0 && h > 0 && g > 0) {
                            onApplyDimensions(l, w, h, g, tank.hasCo2, tank.waterType, nextPreset.name)
                        }
                    },
                    label = { Text("W (in)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = heightText,
                    onValueChange = {
                        heightText = it
                        val l = lengthText.toDoubleOrNull()
                        val w = widthText.toDoubleOrNull()
                        val h = it.toDoubleOrNull()
                        val nextPreset = if (activePreset.isVolumeOverride) TankSizePreset.RIMLESS_OVERRIDE else TankSizePreset.CUSTOM
                        val g = if (nextPreset.isVolumeOverride) {
                            gallonsText.toDoubleOrNull()
                        } else if (l != null && w != null && h != null && l > 0 && w > 0 && h > 0) {
                            TankSizePreset.calculateGallons(l, w, h).also { calc -> gallonsText = calc.toString() }
                        } else {
                            gallonsText.toDoubleOrNull()
                        }
                        if (l != null && w != null && h != null && g != null && l > 0 && w > 0 && h > 0 && g > 0) {
                            onApplyDimensions(l, w, h, g, tank.hasCo2, tank.waterType, nextPreset.name)
                        }
                    },
                    label = { Text("H (in)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = gallonsText,
                    onValueChange = {
                        gallonsText = it
                        val l = lengthText.toDoubleOrNull()
                        val w = widthText.toDoubleOrNull()
                        val h = heightText.toDoubleOrNull()
                        val g = it.toDoubleOrNull()
                        if (l != null && w != null && h != null && g != null && l > 0 && w > 0 && h > 0 && g > 0) {
                            onApplyDimensions(
                                l,
                                w,
                                h,
                                g,
                                tank.hasCo2,
                                tank.waterType,
                                TankSizePreset.RIMLESS_OVERRIDE.name
                            )
                        }
                    },
                    label = { Text("Gal") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Pressurized CO₂", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Boosts plant nutrient uptake multiplier (1.3×)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = tank.hasCo2, onCheckedChange = onToggleCo2)
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WaterType.entries.forEach { option ->
                    FilterChip(
                        selected = tank.waterType == option,
                        onClick = {
                            onApplyDimensions(
                                tank.lengthIn,
                                tank.widthIn,
                                tank.heightIn,
                                tank.gallons,
                                tank.hasCo2,
                                option,
                                tank.sizePreset
                            )
                        },
                        label = { Text(option.displayName) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TankFiltrationSimulatorCard(
    filtrations: List<TankFiltrationEntity>,
    filterCatalog: List<FilterCatalogItem>,
    onOpenAddFilterPicker: () -> Unit,
    onOpenChangeFilterPicker: (TankFiltrationEntity) -> Unit,
    onToggleFilter: (Long, Boolean) -> Unit,
    onUpdateFilterStages: (Long, Boolean?, Boolean?, Boolean?) -> Unit,
    onRemoveFilter: (Long) -> Unit
) {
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
            Text("Filtration Equipment & Media", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Pick commercial filter models or enter custom specs, then toggle active media stages.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (filtrations.isEmpty()) {
                Text(
                    text = "No active filters configured for this tank.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                filtrations.forEach { filter ->
                    val loadedGph = BioloadCalculator.resolvedLoadedGph(filter)
                    val isEstimated = filter.loadedGph == null || filter.loadedGph <= 0.0
                    val specsLine = buildList {
                        add(filter.filterType.shortLabel)
                        add("${formatSpecNumber(loadedGph)} GPH${if (isEstimated) " est." else " loaded"}")
                        filter.maxGal?.takeIf { it > 0.0 }?.let { add("max ${formatSpecNumber(it)}g") }
                        filter.externalWaterVolumeGal.takeIf { it > 0.0 }?.let {
                            add("+${BioloadCalculator.formatVolumeGal(it)}g water")
                        }
                        filter.wattage?.takeIf { it > 0.0 }?.let { add("${formatSpecNumber(it)}W") }
                    }.joinToString(" • ")

                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = filter.label.ifBlank { filter.filterType.displayName },
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = specsLine,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { onOpenChangeFilterPicker(filter) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.SwapHoriz,
                                            contentDescription = "Change filter model",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Switch(
                                        checked = filter.enabled,
                                        onCheckedChange = { onToggleFilter(filter.id, it) }
                                    )
                                    IconButton(onClick = { onRemoveFilter(filter.id) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove filter",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FilterChip(
                                    selected = filter.hasMechanical,
                                    onClick = {
                                        onUpdateFilterStages(filter.id, !filter.hasMechanical, null, null)
                                    },
                                    label = { Text("Mechanical") }
                                )
                                FilterChip(
                                    selected = filter.hasBiological,
                                    onClick = {
                                        onUpdateFilterStages(filter.id, null, !filter.hasBiological, null)
                                    },
                                    label = { Text("Biological") }
                                )
                                FilterChip(
                                    selected = filter.hasChemical,
                                    onClick = {
                                        onUpdateFilterStages(filter.id, null, null, !filter.hasChemical)
                                    },
                                    label = { Text("Chemical") }
                                )
                            }
                            if (filter.catalogId == FilterCatalogItem.CUSTOM_ID) {
                                Text(
                                    text = "Custom specs • ${filter.mediaBaskets} basket(s)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else if (isEstimated) {
                                Text(
                                    text = "Legacy estimate — tap swap icon to select an exact model.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onOpenAddFilterPicker,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (filterCatalog.isNotEmpty()) {
                        "Add Filter (${filterCatalog.size} models + Custom)"
                    } else {
                        "Add Filter"
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SimulateAddSpeciesDialog(
    allSpecies: List<SpeciesEntity>,
    onDismiss: () -> Unit,
    onAdd: (SpeciesEntity, Int, SizeStage) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filteredSpecies = remember(allSpecies, searchQuery) {
        SpeciesCatalogViewModel.filterSpecies(
            allSpecies = allSpecies,
            query = searchQuery,
            category = null
        )
    }
    var selectedSpecies by remember { mutableStateOf(allSpecies.firstOrNull()) }
    var quantity by remember { mutableIntStateOf(1) }
    var stage by remember { mutableStateOf(SizeStage.ADULT) }

    LaunchedEffect(filteredSpecies) {
        if (selectedSpecies == null || filteredSpecies.none { it.id == selectedSpecies?.id }) {
            selectedSpecies = filteredSpecies.firstOrNull()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Simulate Adding Species") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search species or scientific name") },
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

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (filteredSpecies.isEmpty()) {
                        item(key = "sim_empty") {
                            Text(
                                text = "No matches — tap + Custom in the Species tab to add.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                    } else {
                        items(filteredSpecies, key = { it.id }) { species ->
                            val isSelected = selectedSpecies?.id == species.id
                            Card(
                                onClick = { selectedSpecies = species },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    }
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(species.commonName, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            species.scientificName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        species.category.displayName,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Quantity", style = MaterialTheme.typography.titleSmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { if (quantity > 1) quantity-- }) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Decrease")
                        }
                        Text("$quantity", style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = { quantity++ }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Increase")
                        }
                    }
                }

                if (selectedSpecies?.category != SpeciesCategory.PLANT) {
                    Text("Life Stage", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SizeStage.entries.forEach { option ->
                            FilterChip(
                                selected = stage == option,
                                onClick = { stage = option },
                                label = { Text(option.displayName) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selectedSpecies != null,
                onClick = {
                    selectedSpecies?.let {
                        onAdd(
                            it,
                            quantity,
                            if (it.category == SpeciesCategory.PLANT) SizeStage.ADULT else stage
                        )
                    }
                }
            ) {
                Text("Add to Sim")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
