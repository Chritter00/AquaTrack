package com.chrittershomelab.aquarium.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies
import com.chrittershomelab.aquarium.domain.BioloadCalculator
import com.chrittershomelab.aquarium.domain.BioloadMathConfig
import com.chrittershomelab.aquarium.domain.BioloadMathEngine
import com.chrittershomelab.aquarium.domain.OverstockingCoverageResult
import com.chrittershomelab.aquarium.domain.WalstadBalanceStatus
import com.chrittershomelab.aquarium.domain.model.BioloadBreakdown
import com.chrittershomelab.aquarium.domain.model.FilterCatalogItem
import com.chrittershomelab.aquarium.domain.model.FiltrationStatus
import com.chrittershomelab.aquarium.domain.model.SizeStage
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.ui.components.BioloadSegmentedBar
import com.chrittershomelab.aquarium.ui.components.EmptyTankPlaceholder
import com.chrittershomelab.aquarium.ui.components.FilterPickerDialog
import com.chrittershomelab.aquarium.ui.components.FilterPickerTab
import com.chrittershomelab.aquarium.ui.components.OverstockingCoverageBanner
import com.chrittershomelab.aquarium.ui.components.SpeciesThumbnail
import com.chrittershomelab.aquarium.ui.components.StatusBadge
import com.chrittershomelab.aquarium.ui.components.TankSelectorBar
import com.chrittershomelab.aquarium.ui.components.AquaScrollDownIndicator
import com.chrittershomelab.aquarium.ui.components.aquaVerticalScrollbar
import com.chrittershomelab.aquarium.ui.components.bioloadVisualStatePalette
import com.chrittershomelab.aquarium.ui.components.copyToClipboard
import com.chrittershomelab.aquarium.ui.components.formatEffectiveVolumeLabel
import com.chrittershomelab.aquarium.ui.components.formatSpecNumber
import com.chrittershomelab.aquarium.ui.components.rememberBioloadOverreactionLabel
import com.chrittershomelab.aquarium.ui.components.toVisualState
import com.chrittershomelab.aquarium.ui.components.turnoverRateColor
import com.chrittershomelab.aquarium.ui.theme.AquaTrackThemeTokens
import com.chrittershomelab.aquarium.ui.viewmodel.BioloadUiState
import com.chrittershomelab.aquarium.ui.viewmodel.SpeciesCatalogViewModel
import java.util.Locale
import kotlin.math.min
import kotlinx.coroutines.launch

@Composable
fun BioloadScreen(
    uiState: BioloadUiState,
    tanks: List<TankEntity>,
    onSelectTank: (Long) -> Unit,
    onAddTankClick: () -> Unit,
    onAddFilter: (TankFiltrationEntity) -> Unit,
    onReplaceFilter: (Long, TankFiltrationEntity) -> Unit,
    onToggleFilter: (Long, Boolean) -> Unit,
    onUpdateFilterStages: (Long, Boolean?, Boolean?, Boolean?) -> Unit,
    onRemoveFilter: (Long) -> Unit,
    onBuildTankSummary: () -> String?,
    onAdjustStockQuantity: (TankStockWithSpecies, Int) -> Unit,
    onResetSimulatedStock: () -> Unit,
    onAddSandboxSpecies: (SpeciesEntity, Int, SizeStage) -> Unit,
    onDismissWaterChangeBanner: (String?) -> Unit,
    computeItemImpactLabel: (TankEntity, TankStockWithSpecies) -> String,
    onOpenSpeciesTab: () -> Unit = {},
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
    val listState = rememberLazyListState()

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

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .imePadding()
                    .aquaVerticalScrollbar(
                        listState = listState,
                        bottomInset = contentPadding.calculateBottomPadding() + 8.dp
                    )
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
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
                    onSelectTank = onSelectTank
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
                TankFiltrationSimulatorCard(
                    tankVolumeGal = workingTank.gallons,
                    breakdown = breakdown,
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
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Stocking Simulator",
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                                if (uiState.isStockModified) {
                                    Surface(
                                        onClick = onResetSimulatedStock,
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.RestartAlt,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "Modified — Reset",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                            Text(
                                "Adjust counts or add species — updates live",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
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
                        onClick = onOpenSpeciesTab,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Tap to add your first fish or plant",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Open the Species tab to stock your tank and see live bioload.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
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
        }

        AquaScrollDownIndicator(
            listState = listState,
            bottomPadding = contentPadding.calculateBottomPadding()
        )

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
            initialTab = FilterPickerTab.CATALOG,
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

@Composable
private fun BioloadBreakdownCard(
    breakdown: BioloadBreakdown,
    hasCo2: Boolean,
    isWalstadMethod: Boolean,
    overstockingCoverage: OverstockingCoverageResult?,
    isExperiencedKeeper: Boolean,
    waterChangeBannerDismissedForTier: String?,
    onDismissWaterChangeTip: (String?) -> Unit,
    onCopySummary: () -> Unit
) {
    var howCalculatedExpanded by rememberSaveable { mutableStateOf(false) }
    val visualState = remember(breakdown, isExperiencedKeeper) {
        breakdown.toVisualState(isExperiencedAcknowledged = isExperiencedKeeper)
    }
    var overreactionTapTrigger by remember { mutableIntStateOf(0) }
    val cheekyLabel = rememberBioloadOverreactionLabel(
        netBioloadPercent = breakdown.netBioloadPercent,
        tapTrigger = overreactionTapTrigger
    )
    var dismissCheeky by remember(breakdown.netBioloadPercent) { mutableStateOf(false) }
    val palette = bioloadVisualStatePalette(visualState)
    val badgeText = if (!dismissCheeky && cheekyLabel != null) cheekyLabel else visualState.statusLabel
    val statuses = AquaTrackThemeTokens.statusColors
    val cardBorderColor = palette.accent.copy(alpha = 0.55f)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, cardBorderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Net Tank Bioload",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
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
                        Box(
                            modifier = if (breakdown.netBioloadPercent > 200) {
                                Modifier.clickable(
                                    interactionSource = null,
                                    indication = null
                                ) {
                                    if (!dismissCheeky && cheekyLabel != null) {
                                        dismissCheeky = true
                                    } else {
                                        dismissCheeky = false
                                        overreactionTapTrigger++
                                    }
                                }
                            } else {
                                Modifier
                            }
                        ) {
                            StatusBadge(text = badgeText, palette = palette)
                        }
                    }
                }
                Text(
                    text = "${breakdown.footprintAreaSqIn} sq in footprint • ${formatEffectiveVolumeLabel(breakdown)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )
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

            if (breakdown.plantOffsetPercent > 0.01f && breakdown.filtrationOffsetPercent > 0.01f) {
                Text(
                    text = "Combined multiplicative offset: -${formatSpecNumber(breakdown.effectiveReductionPct)}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                onClick = { howCalculatedExpanded = !howCalculatedExpanded },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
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
                                text = "How this is calculated",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Icon(
                            imageVector = if (howCalculatedExpanded) {
                                Icons.Rounded.ExpandLess
                            } else {
                                Icons.Rounded.ExpandMore
                            },
                            contentDescription = if (howCalculatedExpanded) "Collapse" else "Expand",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (howCalculatedExpanded) {
                        val gross = breakdown.fishLoadPercent.toDouble()
                        val plantPct = breakdown.plantOffsetPercent.toDouble()
                        val filterPct = breakdown.filtrationOffsetPercent.toDouble()
                        val afterPlants = gross * (1.0 - plantPct / 100.0)
                        val plantRemoved = gross - afterPlants
                        val afterFilter = afterPlants * (1.0 - filterPct / 100.0)
                        val filterRemoved = afterPlants - afterFilter
                        Text(
                            text = "Formula: Net = Gross × (1 − Plant%) × (1 − Filter%)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (gross > 0.01) {
                            Text(
                                text = "Step by step: ${formatSpecNumber(gross)}% gross" +
                                    " → after plants (−${formatSpecNumber(plantPct)}%): ${formatSpecNumber(afterPlants)}% (−${formatSpecNumber(plantRemoved)} pts)" +
                                    " → after filtration (−${formatSpecNumber(filterPct)}%): ${formatSpecNumber(afterFilter)}% (−${formatSpecNumber(filterRemoved)} pts).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "Offsets compound multiplicatively—they are NOT subtracted directly from Gross (filter ≤35%, plants ≤25% / 40% CO₂, combined ≤50% / 60% CO₂) and never reduce Gross Stocking.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Plant offset credits above ~10% assume active healthy growth and periodic trimming.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Turnover uses loaded GPH ÷ display-tank gallons (below 3.0x flags Under-Filtered).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
private fun TankFiltrationSimulatorCard(
    tankVolumeGal: Double,
    breakdown: BioloadBreakdown,
    filtrations: List<TankFiltrationEntity>,
    filterCatalog: List<FilterCatalogItem>,
    onOpenAddFilterPicker: () -> Unit,
    onOpenChangeFilterPicker: (TankFiltrationEntity) -> Unit,
    onToggleFilter: (Long, Boolean) -> Unit,
    onUpdateFilterStages: (Long, Boolean?, Boolean?, Boolean?) -> Unit,
    onRemoveFilter: (Long) -> Unit
) {
    val enabledFilters = filtrations.filter { it.enabled }
    val statuses = AquaTrackThemeTokens.statusColors
    val adequacyLabel = when (breakdown.filtrationStatus) {
        FiltrationStatus.NONE -> "No active filters"
        FiltrationStatus.UNDER_FILTERED -> "Under-filtered"
        FiltrationStatus.ADEQUATE -> "Adequate (low-tech)"
        FiltrationStatus.OPTIMAL -> "Optimal flow"
        FiltrationStatus.HIGH_FLOW -> "High flow"
    }
    val adequacyColor = when (breakdown.filtrationStatus) {
        FiltrationStatus.NONE -> MaterialTheme.colorScheme.onSurfaceVariant
        FiltrationStatus.UNDER_FILTERED -> statuses.danger.accent
        FiltrationStatus.ADEQUATE -> statuses.caution.accent
        FiltrationStatus.OPTIMAL -> statuses.optimal.accent
        FiltrationStatus.HIGH_FLOW -> statuses.moderate.accent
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
            Text("Filtration Equipment & Media", style = MaterialTheme.typography.titleMedium)

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            StatColumn(
                                label = "Real Turnover",
                                value = if (enabledFilters.isEmpty()) "0.0x" else "${breakdown.turnoverRate}x",
                                color = turnoverRateColor(
                                    turnoverRate = breakdown.turnoverRate,
                                    hasActiveFilters = enabledFilters.isNotEmpty()
                                )
                            )
                            StatColumn(
                                label = "Target",
                                value = "${breakdown.targetTurnoverRate}x+",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = adequacyColor.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, adequacyColor.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = adequacyLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = adequacyColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                    val volumeUnit = com.chrittershomelab.aquarium.ui.theme.LocalVolumeUnit.current
                    Text(
                        text = "${formatSpecNumber(breakdown.totalLoadedGph)} GPH loaded ÷ ${BioloadCalculator.formatVolume(tankVolumeGal, volumeUnit)} display (below 3.0x flags Under-Filtered).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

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
                    val filterVolumeUnit = com.chrittershomelab.aquarium.ui.theme.LocalVolumeUnit.current
                    val specsLine = buildList {
                        add(filter.filterType.shortLabel)
                        add("${formatSpecNumber(loadedGph)} GPH${if (isEstimated) " est." else " loaded"}")
                        filter.externalWaterVolumeGal.takeIf { it > 0.0 }?.let {
                            add("+${BioloadCalculator.formatVolume(it, filterVolumeUnit)}")
                        }
                        filter.wattage?.takeIf { it > 0.0 }?.let { add("${formatSpecNumber(it)}W") }
                    }.joinToString(" • ")

                    val offsetCaption = formatFilterStageImpactCaption(filter, tankVolumeGal)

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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CompactStageTogglePill(
                                    label = "Mechanical",
                                    selected = filter.hasMechanical,
                                    onClick = {
                                        onUpdateFilterStages(filter.id, !filter.hasMechanical, null, null)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                CompactStageTogglePill(
                                    label = "Biological",
                                    selected = filter.hasBiological,
                                    onClick = {
                                        onUpdateFilterStages(filter.id, null, !filter.hasBiological, null)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                CompactStageTogglePill(
                                    label = "Chemical",
                                    selected = filter.hasChemical,
                                    onClick = {
                                        onUpdateFilterStages(filter.id, null, null, !filter.hasChemical)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Text(
                                text = offsetCaption,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (!filter.enabled || !filter.hasBiological) {
                                    statuses.caution.content
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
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

@Composable
private fun CompactStageTogglePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            Color.Transparent
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1
            )
        }
    }
}

private fun formatFilterStageImpactCaption(
    filter: TankFiltrationEntity,
    tankVolumeGal: Double
): String {
    if (!filter.enabled) {
        return "Filter disabled · Contributing -0.0% bioload offset."
    }
    val offsetPct = computeFilterOffsetPercent(filter, tankVolumeGal)
    val offsetText = String.format(Locale.US, "%.1f", offsetPct)
    val capText = BioloadMathConfig.TOTAL_FILTER_OFFSET_CAP.toInt()
    val allActive = filter.hasMechanical && filter.hasBiological && filter.hasChemical
    if (allActive) {
        return "All 3 stages active · Contributing -$offsetText% bioload offset (max -$capText% cap)."
    }
    val missing = buildList {
        if (!filter.hasBiological) add("Biological (reduces bio-media credit)")
        if (!filter.hasMechanical) add("Mechanical (debris can foul bio-media faster)")
        if (!filter.hasChemical) add("Chemical (optional polishing stage off)")
    }
    return "Contributing -$offsetText% bioload offset · Missing: ${missing.joinToString(", ")}."
}

private fun computeFilterOffsetPercent(
    filter: TankFiltrationEntity,
    tankVolumeGal: Double
): Double {
    if (!filter.enabled || !tankVolumeGal.isFinite() || tankVolumeGal <= 0.0) return 0.0
    val input = BioloadCalculator.toFilterInput(filter)
    val (loadedGph, _) = BioloadMathEngine.resolveLoadedGph(input)
    val turnover = (loadedGph / tankVolumeGal).coerceAtLeast(0.0)
    val turnoverCredit = min(
        BioloadMathConfig.TURNOVER_CREDIT_CAP,
        turnover * BioloadMathConfig.TURNOVER_CREDIT_MULT
    )
    val volumeCredit = min(
        BioloadMathConfig.BIOMEDIA_CREDIT_CAP,
        (input.bioMediaVolumeLiters / tankVolumeGal) * BioloadMathConfig.BIOMEDIA_RATIO_MULT
    )
    return min(
        BioloadMathConfig.TOTAL_FILTER_OFFSET_CAP,
        min(BioloadMathConfig.BASE_FILTER_OFFSET_CAP, turnoverCredit + volumeCredit)
    )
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
