package com.chrittershomelab.aquarium.ui.screens

import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.chrittershomelab.aquarium.domain.WalstadBalanceStatus
import com.chrittershomelab.aquarium.domain.model.BioloadBreakdown
import com.chrittershomelab.aquarium.domain.model.FilterCatalogItem
import com.chrittershomelab.aquarium.domain.model.FiltrationStatus
import com.chrittershomelab.aquarium.domain.model.SizeStage
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.domain.model.TankSizePreset
import com.chrittershomelab.aquarium.domain.model.WaterType
import com.chrittershomelab.aquarium.ui.components.BioloadSegmentedBar
import com.chrittershomelab.aquarium.ui.components.EmptyTankPlaceholder
import com.chrittershomelab.aquarium.ui.components.FilterPickerDialog
import com.chrittershomelab.aquarium.ui.components.OverstockingCoverageBanner
import com.chrittershomelab.aquarium.ui.components.SpeciesThumbnail
import com.chrittershomelab.aquarium.ui.components.StatusBadge
import com.chrittershomelab.aquarium.ui.components.TankSelectorBar
import com.chrittershomelab.aquarium.ui.components.WalstadMethodConfirmationDialog
import com.chrittershomelab.aquarium.ui.components.bioloadVisualStatePalette
import com.chrittershomelab.aquarium.ui.components.toVisualState
import com.chrittershomelab.aquarium.ui.components.copyToClipboard
import com.chrittershomelab.aquarium.ui.components.formatEffectiveVolumeLabel
import com.chrittershomelab.aquarium.ui.components.formatSpecNumber
import com.chrittershomelab.aquarium.ui.components.turnoverRateColor
import com.chrittershomelab.aquarium.ui.theme.AquaTrackThemeTokens
import com.chrittershomelab.aquarium.ui.theme.BioloadFilterOffset
import com.chrittershomelab.aquarium.ui.theme.BioloadPlantOffset
import com.chrittershomelab.aquarium.ui.viewmodel.BioloadUiState
import com.chrittershomelab.aquarium.ui.viewmodel.SpeciesCatalogViewModel
import kotlinx.coroutines.launch

@Composable
fun BioloadScreen(
    uiState: BioloadUiState,
    tanks: List<TankEntity>,
    onSelectTank: (Long) -> Unit,
    onAddTankClick: () -> Unit,
    onEditTankClick: (TankEntity) -> Unit,
    onSelectSizePreset: (TankSizePreset) -> Unit,
    onUpdateDimensions: (Double, Double, Double, Double, Boolean, WaterType, String?) -> Unit,
    onTogglePlanted: (Boolean) -> Unit,
    onToggleCo2: (Boolean) -> Unit,
    onToggleWalstadMethod: (Boolean) -> Unit,
    onAddFilter: (TankFiltrationEntity) -> Unit,
    onReplaceFilter: (Long, TankFiltrationEntity) -> Unit,
    onToggleFilter: (Long, Boolean) -> Unit,
    onUpdateFilterStages: (Long, Boolean?, Boolean?, Boolean?) -> Unit,
    onRemoveFilter: (Long) -> Unit,
    onBuildTankSummary: () -> String?,
    onAdjustStockQuantity: (TankStockWithSpecies, Int) -> Unit,
    onAddSandboxSpecies: (SpeciesEntity, Int, SizeStage) -> Unit,
    onDismissWaterChangeBanner: (String?) -> Unit,
    computeItemImpactLabel: (TankEntity, TankStockWithSpecies) -> String,
    contentPadding: PaddingValues
) {
    var showAddSpeciesDialog by remember { mutableStateOf(false) }
    var showAddFilterDialog by remember { mutableStateOf(false) }
    var filterBeingReplaced by remember { mutableStateOf<TankFiltrationEntity?>(null) }
    var selectedResidentFilter by rememberSaveable(uiState.savedTank?.id) {
        mutableStateOf(ResidentFilter.ALL)
    }

    val filterState = remember(uiState.workingStock, selectedResidentFilter) {
        computeResidentCarouselState(
            stockItems = uiState.workingStock,
            selectedFilter = selectedResidentFilter
        )
    }

    LaunchedEffect(filterState.hasInvertebrates, selectedResidentFilter) {
        if (selectedResidentFilter == ResidentFilter.INVERTEBRATES && !filterState.hasInvertebrates) {
            selectedResidentFilter = ResidentFilter.ALL
        }
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Pinned opaque top header so scrolled content (including the Walstad toggle & info icon)
            // never collides with status bar text.
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.background
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = contentPadding.calculateTopPadding())
                        .statusBarsPadding()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Bioload Calculator", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            text = "Footprint surface exchange + displaced volume + plants + real filter specs",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .imePadding(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = contentPadding.calculateBottomPadding() + 20.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {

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
                    hasCo2 = workingTank.isPlanted && workingTank.hasCo2,
                    isWalstadMethod = workingTank.isWalstadMethod,
                    filtrations = uiState.workingFiltrations,
                    overstockingCoverage = uiState.overstockingCoverage,
                    isExperiencedKeeper = uiState.isExperiencedKeeper,
                    waterChangeBannerDismissedForTier = uiState.waterChangeBannerDismissedForTier,
                    onDismissWaterChangeTip = onDismissWaterChangeBanner,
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
                    onTogglePlanted = onTogglePlanted,
                    onToggleCo2 = onToggleCo2,
                    onToggleWalstadMethod = onToggleWalstadMethod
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
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Stocking Simulator", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Adjust counts or add species — updates live",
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

                    if (filterState.totalCount > 0) {
                        ResidentFilterChipRow(
                            carouselState = filterState,
                            onSelectFilter = { selectedResidentFilter = it }
                        )
                    }
                }
            }

            if (filterState.totalCount == 0) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = "No species stocked yet. Tap \"Add Species\" to start stocking.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else if (filterState.displayedItems.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "No ${filterState.effectiveFilter.label.lowercase()} stocked yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { selectedResidentFilter = ResidentFilter.ALL }) {
                                Text("Show All")
                            }
                        }
                    }
                }
            } else {
                items(
                    items = filterState.displayedItems,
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
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = contentPadding.calculateBottomPadding() + 8.dp)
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

}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BioloadBreakdownCard(
    breakdown: BioloadBreakdown,
    hasCo2: Boolean,
    isWalstadMethod: Boolean,
    filtrations: List<TankFiltrationEntity>,
    overstockingCoverage: OverstockingCoverageResult?,
    isExperiencedKeeper: Boolean,
    waterChangeBannerDismissedForTier: String?,
    onDismissWaterChangeTip: (String?) -> Unit,
    onCopySummary: () -> Unit
) {
    val visualState = remember(breakdown, isExperiencedKeeper) {
        breakdown.toVisualState(isExperiencedAcknowledged = isExperiencedKeeper)
    }
    val palette = bioloadVisualStatePalette(visualState)
    val badgeText = visualState.statusLabel
    val statuses = AquaTrackThemeTokens.statusColors
    val enabledFilters = filtrations.filter { it.enabled }
    val cardBorderColor = palette.accent.copy(alpha = 0.55f)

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

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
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
                        text = visualState.headlineLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
                Text(
                    text = visualState.subtitleText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                visualState.secondaryClarityText?.let { clarity ->
                    Text(
                        text = clarity,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.80f)
                    )
                }
            }

            val warningSummary = breakdown.filtrationWarningSummary
            val walstadStatus = if (isWalstadMethod) breakdown.walstadBalanceStatus else null
            if (walstadStatus != null) {
                val walstadPalette = when (walstadStatus) {
                    WalstadBalanceStatus.BALANCED -> statuses.neutral
                    WalstadBalanceStatus.WATCH_OXYGEN -> statuses.caution
                    WalstadBalanceStatus.OUT_OF_SYNC_UNDERPLANTED,
                    WalstadBalanceStatus.OUT_OF_SYNC_OVERSTOCKED -> statuses.danger
                }
                val walstadIcon = if (walstadStatus == WalstadBalanceStatus.BALANCED) {
                    Icons.Rounded.Info
                } else {
                    Icons.Rounded.WarningAmber
                }
                val walstadText = breakdown.walstadBalanceMessage ?: walstadStatus.message
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = walstadPalette.container.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, walstadPalette.accent.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = walstadIcon,
                            contentDescription = null,
                            tint = walstadPalette.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = walstadText,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = walstadPalette.content
                        )
                    }
                }
            } else if (!isWalstadMethod &&
                warningSummary != null &&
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

            OverstockingCoverageBanner(
                visualState = visualState,
                coverage = overstockingCoverage,
                isExperiencedKeeper = isExperiencedKeeper,
                waterChangeBannerDismissedForTier = waterChangeBannerDismissedForTier,
                onDismissWaterChangeTip = onDismissWaterChangeTip
            )

            BioloadSegmentedBar(
                breakdown = breakdown,
                visualState = visualState,
                hasCo2 = hasCo2
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatColumn("Gross Stocking", "${breakdown.fishLoadPercent}%", MaterialTheme.colorScheme.onSurface)
                StatColumn(
                    "Plant Offset",
                    "-${breakdown.plantOffsetPercent}%${if (hasCo2) " CO₂" else ""}",
                    BioloadPlantOffset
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
                    text = "Turnover uses loaded GPH ÷ display-tank gallons (<3x flags Under-Filtered). Offsets compound multiplicatively (filter ≤35%, plants ≤25%/40% CO₂, combined ≤50%/60% CO₂) and never reduce Gross Stocking.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (breakdown.plantOffsetPercent > 10.0f) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Plant offset credits above ~10% assume active healthy growth and periodic trimming.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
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
    onTogglePlanted: (Boolean) -> Unit,
    onToggleCo2: (Boolean) -> Unit,
    onToggleWalstadMethod: (Boolean) -> Unit
) {
    var showWalstadConfirmDialog by remember { mutableStateOf(false) }
    var showWalstadInfoDialog by remember { mutableStateOf(false) }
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
                TankSizePreset.selectablePresets.forEach { preset ->
                    val chipLabel = preset.shortLabel
                    FilterChip(
                        selected = if (preset.isCustom) activePreset.isCustom else activePreset == preset,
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

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WaterType.selectableOptions.forEach { option ->
                    FilterChip(
                        selected = tank.waterType == option,
                        onClick = {
                            onApplyDimensions(
                                tank.lengthIn,
                                tank.widthIn,
                                tank.heightIn,
                                tank.gallons,
                                if (option == WaterType.FRESHWATER && tank.isPlanted) tank.hasCo2 else false,
                                option,
                                tank.sizePreset
                            )
                        },
                        label = { Text(option.displayName) }
                    )
                }
            }

            if (tank.waterType == WaterType.FRESHWATER) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Planted Tank", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Enable live plant settings like CO₂ and Walstad Method",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = tank.isPlanted, onCheckedChange = onTogglePlanted)
                }

                if (tank.isPlanted) {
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Walstad Method (Dirted / Natural Planted Tank)",
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                IconButton(
                                    onClick = { showWalstadInfoDialog = true },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = "About Walstad Method",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Text(
                                "Suppresses <3x turnover warning and raises plant offset cap",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = tank.isWalstadMethod,
                            onCheckedChange = { wantEnabled ->
                                if (wantEnabled && !tank.isWalstadMethod) {
                                    showWalstadConfirmDialog = true
                                } else if (!wantEnabled) {
                                    onToggleWalstadMethod(false)
                                }
                            }
                        )
                    }
                }
            }

            if (showWalstadConfirmDialog) {
                WalstadMethodConfirmationDialog(
                    readOnly = false,
                    onConfirm = {
                        onToggleWalstadMethod(true)
                        showWalstadConfirmDialog = false
                    },
                    onDismiss = { showWalstadConfirmDialog = false }
                )
            }

            if (showWalstadInfoDialog) {
                WalstadMethodConfirmationDialog(
                    readOnly = true,
                    onConfirm = { showWalstadInfoDialog = false },
                    onDismiss = { showWalstadInfoDialog = false }
                )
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
            Column(
                modifier = Modifier.animateContentSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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
                        .weight(1f, fill = false)
                        .heightIn(max = 200.dp),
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
                Text("Add to Tank")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
