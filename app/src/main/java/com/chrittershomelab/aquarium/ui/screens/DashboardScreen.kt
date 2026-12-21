package com.chrittershomelab.aquarium.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SetMeal
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import com.chrittershomelab.aquarium.data.remote.SpeciesPhotoRepository
import com.chrittershomelab.aquarium.domain.BioloadCalculator
import com.chrittershomelab.aquarium.domain.HardnessUnit
import com.chrittershomelab.aquarium.domain.OverstockingCoverageResult
import com.chrittershomelab.aquarium.domain.ParameterConflict
import com.chrittershomelab.aquarium.domain.ParameterReadingStatus
import com.chrittershomelab.aquarium.domain.TankParameterCalculator
import com.chrittershomelab.aquarium.domain.TankParameterRecommendations
import com.chrittershomelab.aquarium.domain.WaterParameterKey
import com.chrittershomelab.aquarium.domain.model.BioloadBreakdown
import com.chrittershomelab.aquarium.domain.model.FiltrationStatus
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.ui.components.EmptyTankPlaceholder
import com.chrittershomelab.aquarium.ui.components.ExperiencedKeeperConfirmDialog
import com.chrittershomelab.aquarium.ui.components.OverstockingCoverageBanner
import com.chrittershomelab.aquarium.ui.components.RecommendedParametersCard
import com.chrittershomelab.aquarium.ui.components.SpeciesThumbnail
import com.chrittershomelab.aquarium.ui.components.StatusBadge
import com.chrittershomelab.aquarium.ui.components.TankSelectorBar
import com.chrittershomelab.aquarium.ui.components.bioloadStatusBadgeText
import com.chrittershomelab.aquarium.ui.components.bioloadStatusPalette
import com.chrittershomelab.aquarium.ui.components.copyToClipboard
import com.chrittershomelab.aquarium.ui.components.formatEffectiveVolumeLabel
import com.chrittershomelab.aquarium.ui.components.formatShortDateTime
import com.chrittershomelab.aquarium.ui.components.formatSpecNumber
import com.chrittershomelab.aquarium.ui.components.waterHealthPalette
import com.chrittershomelab.aquarium.ui.theme.AquaTrackThemeTokens
import com.chrittershomelab.aquarium.ui.theme.BioloadFilterOffset
import com.chrittershomelab.aquarium.ui.viewmodel.DashboardUiState
import com.chrittershomelab.aquarium.ui.viewmodel.WaterLogsViewModel
import kotlinx.coroutines.launch

private val DashboardCardRadius = 22.dp
private val DashboardCardSpacing = 18.dp
private val DashboardCardPadding = 16.dp
private val PillShape = RoundedCornerShape(999.dp)

@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    tanks: List<TankEntity>,
    onSelectTank: (Long) -> Unit,
    onAddTankClick: () -> Unit,
    onEditTankClick: (TankEntity) -> Unit,
    onOpenSettingsSheet: () -> Unit,
    onBuildTankSummary: () -> String?,
    onOpenBioloadTab: () -> Unit,
    onOpenSpeciesTab: () -> Unit,
    onOpenWaterLogsTab: () -> Unit,
    onOpenRemindersTab: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onCompleteReminder: (Long) -> Unit,
    onUpdateStockQuantity: (TankStockWithSpecies, Int) -> Unit,
    onRemoveStock: (Long) -> Unit,
    onEnableExperiencedKeeper: () -> Unit,
    contentPadding: PaddingValues,
    hardnessUnit: HardnessUnit = HardnessUnit.DEGREE_D
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    var showExperiencedKeeperDialog by remember { mutableStateOf(false) }
    var dismissedOverrideForTankId by rememberSaveable { mutableStateOf<Long?>(null) }
    var highlightedConflictNames by remember(uiState.tank?.id) { mutableStateOf<Set<String>>(emptySet()) }
    var conflictHighlightLabel by remember(uiState.tank?.id) { mutableStateOf<String?>(null) }
    var selectedResidentForEdit by remember { mutableStateOf<TankStockWithSpecies?>(null) }
    var selectedResidentFilter by rememberSaveable(uiState.tank?.id) {
        mutableStateOf(ResidentFilter.ALL)
    }

    val carouselState = remember(uiState.stockItems, selectedResidentFilter) {
        computeResidentCarouselState(
            stockItems = uiState.stockItems,
            selectedFilter = selectedResidentFilter
        )
    }

    LaunchedEffect(carouselState.hasInvertebrates, selectedResidentFilter) {
        if (selectedResidentFilter == ResidentFilter.INVERTEBRATES && !carouselState.hasInvertebrates) {
            selectedResidentFilter = ResidentFilter.ALL
        }
    }

    val handleConflictClick: (List<ParameterConflict>) -> Unit = { conflicts ->
        val names = conflicts.flatMap {
            listOf(it.lowMaxSpecies.commonName, it.highMinSpecies.commonName)
        }.toSet()
        val paramNames = conflicts.map { it.parameter.label }.distinct().joinToString(", ")
        highlightedConflictNames = names
        conflictHighlightLabel = "$paramNames conflict"
        selectedResidentFilter = ResidentFilter.ALL
        scope.launch {
            val carouselIndex = (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
            listState.animateScrollToItem(carouselIndex)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Pinned opaque top header so scrolled content never overlaps the status bar or title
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
                    DashboardTopHeader(
                        overdueCount = uiState.overdueCount,
                        onOpenNotifications = onOpenRemindersTab,
                        onOpenSettings = onOpenSettingsSheet
                    )
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 14.dp,
                    bottom = contentPadding.calculateBottomPadding() + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(DashboardCardSpacing)
            ) {
                item(key = "tank_selector") {
                    TankSelectorBar(
                        tanks = tanks,
                        selectedTank = uiState.tank,
                        onSelectTank = onSelectTank,
                        onAddTankClick = onAddTankClick,
                        onEditTankClick = onEditTankClick,
                        cornerRadius = DashboardCardRadius,
                        showWaterTypeInSubtitle = true,
                        showInlineChevron = true
                    )
                }

                val tank = uiState.tank
                if (tank == null && !uiState.isLoading) {
                    item(key = "empty_tank") {
                        EmptyTankPlaceholder(onCreateTankClick = onAddTankClick)
                    }
                    return@LazyColumn
                }

                if (tank != null) {
                    uiState.bioload?.let { bioload ->
                        item(key = "bioload_card") {
                            BioloadSnapshotCard(
                                tank = tank,
                                filtrations = uiState.filtrations,
                                bioload = bioload,
                                overstockingCoverage = uiState.overstockingCoverage,
                                isExperiencedKeeper = uiState.isExperiencedKeeper,
                                showOverrideButton = dismissedOverrideForTankId != tank.id,
                                onRequestEnableExperiencedKeeper = { showExperiencedKeeperDialog = true },
                                onDismissOverrideButton = { dismissedOverrideForTankId = tank.id },
                                onCopySummary = {
                                    val text = onBuildTankSummary()
                                    if (text != null) {
                                        copyToClipboard(context, "AquaTrack Tank Summary", text)
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Copied ${tank.name} summary.")
                                        }
                                    }
                                },
                                onOpenBioloadTab = onOpenBioloadTab
                            )
                        }
                    }

                    item(key = "water_test_card") {
                        WaterChemistrySnapshotCard(
                            latestLog = uiState.latestWaterLog,
                            recommendations = uiState.recommendations,
                            onOpenWaterLogsTab = onOpenWaterLogsTab
                        )
                    }

                    item(key = "recommended_params_card") {
                        RecommendedParametersCard(
                            recommendations = uiState.recommendations,
                            latestLog = uiState.latestWaterLog,
                            hardnessUnit = hardnessUnit,
                            useCompactGrid = true,
                            cornerRadius = DashboardCardRadius,
                            onConflictClick = handleConflictClick
                        )
                    }

                    item(key = "maintenance_card") {
                        UpcomingMaintenanceCard(
                            reminders = uiState.upcomingReminders,
                            overdueCount = uiState.overdueCount,
                            onOpenRemindersTab = onOpenRemindersTab
                        )
                    }

                    item(key = "residents_carousel") {
                        ResidentsCarouselSection(
                            carouselState = carouselState,
                            onSelectFilter = { selectedResidentFilter = it },
                            highlightedConflictNames = highlightedConflictNames,
                            conflictHighlightLabel = conflictHighlightLabel,
                            onClearConflictHighlight = {
                                highlightedConflictNames = emptySet()
                                conflictHighlightLabel = null
                            },
                            onAddSpeciesClick = onOpenSpeciesTab,
                            onResidentClick = { selectedResidentForEdit = it }
                        )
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

    if (showExperiencedKeeperDialog) {
        ExperiencedKeeperConfirmDialog(
            onDismiss = { showExperiencedKeeperDialog = false },
            onConfirm = {
                showExperiencedKeeperDialog = false
                onEnableExperiencedKeeper()
            }
        )
    }

    selectedResidentForEdit?.let { editing ->
        // Keep quantity in sync with live Room stock list while dialog is open
        val liveItem = uiState.stockItems.firstOrNull { it.stock.id == editing.stock.id }
        if (liveItem == null) {
            selectedResidentForEdit = null
        } else {
            ResidentQuickEditDialog(
                item = liveItem,
                onDismiss = { selectedResidentForEdit = null },
                onDecrement = { onUpdateStockQuantity(liveItem, liveItem.stock.quantity - 1) },
                onIncrement = { onUpdateStockQuantity(liveItem, liveItem.stock.quantity + 1) },
                onRemove = {
                    onRemoveStock(liveItem.stock.id)
                    selectedResidentForEdit = null
                }
            )
        }
    }
}

@Composable
private fun DashboardTopHeader(
    overdueCount: Int,
    onOpenNotifications: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val statuses = AquaTrackThemeTokens.statusColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "AquaTrack",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Offline aquarium monitor • Zero ads",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Box {
                IconButton(onClick = onOpenNotifications) {
                    Icon(
                        imageVector = if (overdueCount > 0) {
                            Icons.Rounded.NotificationsActive
                        } else {
                            Icons.Rounded.Notifications
                        },
                        contentDescription = if (overdueCount > 0) {
                            "Maintenance notifications ($overdueCount overdue)"
                        } else {
                            "Maintenance notifications"
                        },
                        tint = if (overdueCount > 0) statuses.danger.accent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (overdueCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 10.dp, end = 10.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statuses.danger.accent)
                            .border(1.dp, MaterialTheme.colorScheme.background, CircleShape)
                    )
                }
            }
            IconButton(onClick = onOpenSettings) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings, Photos & Backup",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun BioloadSnapshotCard(
    tank: TankEntity,
    filtrations: List<TankFiltrationEntity>,
    bioload: BioloadBreakdown,
    overstockingCoverage: OverstockingCoverageResult?,
    isExperiencedKeeper: Boolean,
    showOverrideButton: Boolean,
    onRequestEnableExperiencedKeeper: () -> Unit,
    onDismissOverrideButton: () -> Unit,
    onCopySummary: () -> Unit,
    onOpenBioloadTab: () -> Unit
) {
    val palette = bioloadStatusPalette(
        status = bioload.status,
        isExperiencedKeeper = isExperiencedKeeper,
        overstockingCoverage = overstockingCoverage
    )
    val badgeText = bioloadStatusBadgeText(bioload, isExperiencedKeeper)
    val statuses = AquaTrackThemeTokens.statusColors
    val enabledFilters = filtrations.filter { it.enabled }
    val isUnderFiltered = bioload.filtrationStatus == FiltrationStatus.UNDER_FILTERED ||
        (enabledFilters.isNotEmpty() && bioload.turnoverRate < BioloadCalculator.MIN_TURNOVER_TARGET)
    val filterSummary = if (enabledFilters.isEmpty()) {
        "Filter: None configured"
    } else {
        val names = enabledFilters.joinToString(" + ") { it.label.ifBlank { it.filterType.shortLabel } }
        val gphText = formatSpecNumber(bioload.totalLoadedGph)
        val ratedText = if (bioload.combinedRatedMaxGal > 0.0) {
            " • Max ${formatSpecNumber(bioload.combinedRatedMaxGal)}g"
        } else {
            ""
        }
        "Filter: $names ($gphText GPH • ${bioload.turnoverRate}x turnover$ratedText)"
    }

    Card(
        shape = RoundedCornerShape(DashboardCardRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(
            1.dp,
            if (isUnderFiltered) {
                statuses.danger.accent.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(DashboardCardPadding),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header row
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Footprint Bioload",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = onCopySummary,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copy tank summary",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        StatusBadge(text = badgeText, palette = palette)
                    }
                }
                Text(
                    text = "${bioload.footprintAreaSqIn.toInt()} sq in base • ${formatEffectiveVolumeLabel(bioload)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Hero metric
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${formatOneDecimal(bioload.netBioloadPercent)}%",
                        fontSize = 32.sp,
                        lineHeight = 36.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.accent
                    )
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.content,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                Text(
                    text = "${formatOneDecimal(bioload.remainingBufferPercent)}% net buffer remaining",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Under-filtration warning banner (< 3x turnover threshold)
            val warningSummary = bioload.filtrationWarningSummary
            if (warningSummary != null &&
                (isUnderFiltered ||
                    (bioload.filtrationStatus == FiltrationStatus.NONE && bioload.fishLoadPercent > 0.01f))
            ) {
                val warnPalette = if (isUnderFiltered) statuses.danger else statuses.caution
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = warnPalette.container.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, warnPalette.accent.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = warnPalette.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${bioload.filtrationStatus.label} • $warningSummary",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = warnPalette.content
                        )
                    }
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

            // Segmented horizontal zone progress bar (teal/green -> amber -> red)
            BioloadZoneProgressBar(
                netLoadPercent = bioload.netBioloadPercent,
                markerColor = palette.accent,
                hasCo2 = tank.hasCo2
            )

            // Row of 4 compact rounded stat pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BioloadStatPill(
                    label = "Net Load",
                    value = "${formatOneDecimal(bioload.netBioloadPercent)}%",
                    valueColor = palette.accent,
                    modifier = Modifier.weight(1f)
                )
                BioloadStatPill(
                    label = "Plant Offset",
                    value = "-${formatOneDecimal(bioload.plantOffsetPercent)}%",
                    valueColor = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
                BioloadStatPill(
                    label = "Filtration",
                    value = "-${formatOneDecimal(bioload.filtrationOffsetPercent)}%",
                    valueColor = BioloadFilterOffset,
                    modifier = Modifier.weight(1f)
                )
                BioloadStatPill(
                    label = "Gross Stock",
                    value = "${formatOneDecimal(bioload.fishLoadPercent)}%",
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }

            // Single-line filter summary
            Text(
                text = filterSummary,
                style = MaterialTheme.typography.bodySmall,
                color = if (isUnderFiltered) statuses.danger.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Pill CTA button
            FilledTonalButton(
                onClick = onOpenBioloadTab,
                shape = PillShape,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.primary
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Icon(Icons.Rounded.Calculate, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Simulate & Tune Bioload",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun BioloadZoneProgressBar(
    netLoadPercent: Float,
    markerColor: Color,
    hasCo2: Boolean,
    modifier: Modifier = Modifier
) {
    val statuses = AquaTrackThemeTokens.statusColors
    val optimalZoneColor = statuses.optimal.accent
    val cautionZoneColor = statuses.caution.accent
    val dangerZoneColor = statuses.danger.accent
    val markerBgColor = MaterialTheme.colorScheme.surfaceContainer
    val clamped = netLoadPercent.coerceIn(0f, 120f)
    val maxScale = maxOf(100f, clamped)
    val description = buildString {
        append("Bioload gauge at ${formatOneDecimal(netLoadPercent)} percent")
        if (hasCo2) append(" with CO2 plant boost")
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp)
            .semantics { contentDescription = description }
    ) {
        val barHeight = 8.dp.toPx()
        val barTop = (size.height - barHeight) / 2f
        val gap = 3.dp.toPx()
        val corner = CornerRadius(barHeight / 2f, barHeight / 2f)

        val optimalEnd = ((60f / maxScale) * size.width).coerceAtMost(size.width)
        val cautionEnd = ((85f / maxScale) * size.width).coerceAtMost(size.width)

        val fillX = ((clamped / maxScale) * size.width).coerceIn(0f, size.width)

        // Zone 1: Optimal (teal/green 0-60%)
        val z1Width = (optimalEnd - gap / 2f).coerceAtLeast(0f)
        if (z1Width > 0f) {
            drawRoundRect(
                color = optimalZoneColor.copy(alpha = 0.25f),
                topLeft = Offset(0f, barTop),
                size = Size(z1Width, barHeight),
                cornerRadius = corner
            )
            val activeW = fillX.coerceAtMost(z1Width)
            if (activeW > 0f) {
                drawRoundRect(
                    color = optimalZoneColor,
                    topLeft = Offset(0f, barTop),
                    size = Size(activeW, barHeight),
                    cornerRadius = corner
                )
            }
        }

        // Zone 2: Moderate/Caution (amber 60-85%)
        val z2Start = (optimalEnd + gap / 2f).coerceAtMost(size.width)
        val z2Width = (cautionEnd - gap / 2f - z2Start).coerceAtLeast(0f)
        if (z2Width > 0f) {
            drawRoundRect(
                color = cautionZoneColor.copy(alpha = 0.25f),
                topLeft = Offset(z2Start, barTop),
                size = Size(z2Width, barHeight),
                cornerRadius = corner
            )
            if (fillX > z2Start) {
                val activeW = (fillX - z2Start).coerceAtMost(z2Width)
                drawRoundRect(
                    color = cautionZoneColor,
                    topLeft = Offset(z2Start, barTop),
                    size = Size(activeW, barHeight),
                    cornerRadius = corner
                )
            }
        }

        // Zone 3: Overstocked/Danger (red 85%+)
        val z3Start = (cautionEnd + gap / 2f).coerceAtMost(size.width)
        val z3Width = (size.width - z3Start).coerceAtLeast(0f)
        if (z3Width > 0f) {
            drawRoundRect(
                color = dangerZoneColor.copy(alpha = 0.25f),
                topLeft = Offset(z3Start, barTop),
                size = Size(z3Width, barHeight),
                cornerRadius = corner
            )
            if (fillX > z3Start) {
                val activeW = (fillX - z3Start).coerceAtMost(z3Width)
                drawRoundRect(
                    color = dangerZoneColor,
                    topLeft = Offset(z3Start, barTop),
                    size = Size(activeW, barHeight),
                    cornerRadius = corner
                )
            }
        }

        // Crisp thumb indicator at current bioload level
        val thumbRadius = 6.dp.toPx()
        val thumbX = fillX.coerceIn(thumbRadius, size.width - thumbRadius)
        drawCircle(
            color = markerBgColor,
            radius = thumbRadius + 1.5.dp.toPx(),
            center = Offset(thumbX, size.height / 2f)
        )
        drawCircle(
            color = markerColor,
            radius = thumbRadius,
            center = Offset(thumbX, size.height / 2f)
        )
    }
}

@Composable
private fun BioloadStatPill(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WaterChemistrySnapshotCard(
    latestLog: WaterLogEntity?,
    recommendations: TankParameterRecommendations?,
    onOpenWaterLogsTab: () -> Unit
) {
    val statuses = AquaTrackThemeTokens.statusColors
    val health = WaterLogsViewModel.evaluateHealth(latestLog)
    val palette = waterHealthPalette(health)

    Card(
        shape = RoundedCornerShape(DashboardCardRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(DashboardCardPadding),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Latest Water Test",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (latestLog != null) {
                            "Logged ${formatShortDateTime(latestLog.timestampMillis)}"
                        } else {
                            "No parameter tests recorded yet"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusBadge(text = health.label, palette = palette)
            }

            // Metric pills with status indicator dots
            if (latestLog != null) {
                val phDotColor = when (
                    TankParameterCalculator.evaluateReading(
                        WaterParameterKey.PH,
                        latestLog.ph,
                        recommendations?.ph
                    )
                ) {
                    ParameterReadingStatus.OUT_OF_RANGE -> statuses.danger.accent
                    ParameterReadingStatus.BORDERLINE -> statuses.caution.accent
                    ParameterReadingStatus.IN_RANGE -> statuses.optimal.accent
                    else -> if (latestLog.ph < 6.0 || latestLog.ph > 8.4) statuses.caution.accent else statuses.optimal.accent
                }

                val tempDotColor = when (
                    TankParameterCalculator.evaluateReading(
                        WaterParameterKey.TEMP_F,
                        latestLog.tempF,
                        recommendations?.temperature
                    )
                ) {
                    ParameterReadingStatus.OUT_OF_RANGE -> statuses.danger.accent
                    ParameterReadingStatus.BORDERLINE -> statuses.caution.accent
                    ParameterReadingStatus.IN_RANGE -> statuses.optimal.accent
                    else -> statuses.optimal.accent
                }

                val nh3DotColor = when {
                    latestLog.ammoniaPpm > 0.25 -> statuses.danger.accent
                    latestLog.ammoniaPpm > 0.05 -> statuses.caution.accent
                    else -> statuses.optimal.accent
                }

                val no2DotColor = when {
                    latestLog.nitritePpm > 0.25 -> statuses.danger.accent
                    latestLog.nitritePpm > 0.05 -> statuses.caution.accent
                    else -> statuses.optimal.accent
                }

                val maxNo3 = recommendations?.maxNitratePpm ?: 40.0
                val no3DotColor = when {
                    latestLog.nitratePpm > maxNo3 + 10.0 -> statuses.danger.accent
                    latestLog.nitratePpm > maxNo3 -> statuses.caution.accent
                    else -> statuses.optimal.accent
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WaterMetricDotPill("pH", "%.1f".format(latestLog.ph), phDotColor)
                    WaterMetricDotPill("Temp", "%.1f°F".format(latestLog.tempF), tempDotColor)
                    WaterMetricDotPill("NH₃", "%.2f".format(latestLog.ammoniaPpm), nh3DotColor)
                    WaterMetricDotPill("NO₂", "%.2f".format(latestLog.nitritePpm), no2DotColor)
                    WaterMetricDotPill("NO₃", "%.0f".format(latestLog.nitratePpm), no3DotColor)
                }
            }

            // Action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onOpenWaterLogsTab,
                    shape = PillShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Log New Test", style = MaterialTheme.typography.labelLarge)
                }
                TextButton(onClick = onOpenWaterLogsTab) {
                    Text(
                        text = "View Logs & Trends",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun WaterMetricDotPill(
    label: String,
    value: String,
    dotColor: Color
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun UpcomingMaintenanceCard(
    reminders: List<MaintenanceReminderEntity>,
    overdueCount: Int,
    onOpenRemindersTab: () -> Unit
) {
    val statuses = AquaTrackThemeTokens.statusColors
    val upcomingCount = (reminders.size - overdueCount).coerceAtLeast(0)
    val subtitleText = when {
        reminders.isEmpty() -> "No active reminders for this tank"
        overdueCount > 0 -> "$overdueCount overdue • $upcomingCount upcoming task${if (upcomingCount == 1) "" else "s"}"
        else -> "No active reminders overdue • ${reminders.size} upcoming task${if (reminders.size == 1) "" else "s"}"
    }

    Card(
        shape = RoundedCornerShape(DashboardCardRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(
            1.dp,
            if (overdueCount > 0) statuses.danger.accent.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(DashboardCardPadding),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Maintenance Queue",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    if (overdueCount > 0) {
                        StatusBadge(text = "$overdueCount Overdue", palette = statuses.danger)
                    } else {
                        StatusBadge(text = "On Schedule", palette = statuses.optimal)
                    }
                }
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (overdueCount > 0) statuses.danger.accent else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FilledTonalButton(
                onClick = onOpenRemindersTab,
                shape = PillShape,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.primary
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = "Manage Reminders & History",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

internal enum class ResidentFilter(val label: String, val category: SpeciesCategory?) {
    ALL("All", null),
    FISH("Fish", SpeciesCategory.FISH),
    PLANTS("Plants", SpeciesCategory.PLANT),
    INVERTEBRATES("Invertebrates", SpeciesCategory.INVERTEBRATE)
}

internal data class ResidentCarouselState(
    val totalCount: Int,
    val fishCount: Int,
    val plantCount: Int,
    val invertebrateCount: Int,
    val hasInvertebrates: Boolean,
    val visibleFilters: List<ResidentFilter>,
    val effectiveFilter: ResidentFilter,
    val displayedItems: List<TankStockWithSpecies>
) {
    fun countFor(filter: ResidentFilter): Int = when (filter) {
        ResidentFilter.ALL -> totalCount
        ResidentFilter.FISH -> fishCount
        ResidentFilter.PLANTS -> plantCount
        ResidentFilter.INVERTEBRATES -> invertebrateCount
    }
}

internal fun computeResidentCarouselState(
    stockItems: List<TankStockWithSpecies>,
    selectedFilter: ResidentFilter
): ResidentCarouselState {
    val fishCount = stockItems
        .filter { it.species.category == SpeciesCategory.FISH }
        .sumOf { it.stock.quantity }
    val plantCount = stockItems
        .filter { it.species.category == SpeciesCategory.PLANT }
        .sumOf { it.stock.quantity }
    val invertebrateItems = stockItems
        .filter { it.species.category == SpeciesCategory.INVERTEBRATE && it.stock.quantity > 0 }
    val invertebrateCount = invertebrateItems.sumOf { it.stock.quantity }
    val hasInvertebrates = invertebrateItems.isNotEmpty()
    val totalCount = fishCount + plantCount + invertebrateCount

    val visibleFilters = buildList {
        add(ResidentFilter.ALL)
        add(ResidentFilter.FISH)
        add(ResidentFilter.PLANTS)
        if (hasInvertebrates) {
            add(ResidentFilter.INVERTEBRATES)
        }
    }

    val effectiveFilter = if (selectedFilter == ResidentFilter.INVERTEBRATES && !hasInvertebrates) {
        ResidentFilter.ALL
    } else {
        selectedFilter
    }

    val filtered = if (effectiveFilter.category == null) {
        stockItems
    } else {
        stockItems.filter { it.species.category == effectiveFilter.category }
    }

    val displayedItems = filtered.sortedWith(
        compareBy<TankStockWithSpecies, String>(String.CASE_INSENSITIVE_ORDER) { it.species.commonName }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.species.scientificName }
            .thenBy { it.stock.id }
    )

    return ResidentCarouselState(
        totalCount = totalCount,
        fishCount = fishCount,
        plantCount = plantCount,
        invertebrateCount = invertebrateCount,
        hasInvertebrates = hasInvertebrates,
        visibleFilters = visibleFilters,
        effectiveFilter = effectiveFilter,
        displayedItems = displayedItems
    )
}

@Composable
private fun ResidentsCarouselSection(
    carouselState: ResidentCarouselState,
    onSelectFilter: (ResidentFilter) -> Unit,
    highlightedConflictNames: Set<String>,
    conflictHighlightLabel: String?,
    onClearConflictHighlight: () -> Unit,
    onAddSpeciesClick: () -> Unit,
    onResidentClick: (TankStockWithSpecies) -> Unit
) {
    val statuses = AquaTrackThemeTokens.statusColors
    val carouselListState = rememberLazyListState()

    LaunchedEffect(carouselState.effectiveFilter) {
        carouselListState.scrollToItem(0)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tank Residents & Flora (${carouselState.totalCount})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            TextButton(
                onClick = onAddSpeciesClick,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Species", style = MaterialTheme.typography.labelLarge)
            }
        }

        if (carouselState.totalCount > 0) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 4.dp)
            ) {
                items(carouselState.visibleFilters, key = { it.name }) { filter ->
                    val selected = carouselState.effectiveFilter == filter
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFilter(filter) },
                        shape = PillShape,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                            selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                        ),
                        label = {
                            Text(
                                text = "${filter.label} (${carouselState.countFor(filter)})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = highlightedConflictNames.isNotEmpty() && conflictHighlightLabel != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Surface(
                shape = PillShape,
                color = statuses.danger.container.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, statuses.danger.accent.copy(alpha = 0.6f)),
                modifier = Modifier
                    .clip(PillShape)
                    .clickable(role = Role.Button, onClick = onClearConflictHighlight)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = statuses.danger.accent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Highlighting ${conflictHighlightLabel.orEmpty()} species",
                        style = MaterialTheme.typography.labelSmall,
                        color = statuses.danger.content,
                        fontWeight = FontWeight.Medium
                    )
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear highlight",
                        tint = statuses.danger.content,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        if (carouselState.totalCount == 0) {
            Card(
                shape = RoundedCornerShape(DashboardCardRadius),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(DashboardCardPadding),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "No fish, invertebrates, or plants stocked yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onAddSpeciesClick,
                        shape = PillShape
                    ) {
                        Text("Browse Species Catalog")
                    }
                }
            }
        } else if (carouselState.displayedItems.isEmpty()) {
            Card(
                shape = RoundedCornerShape(DashboardCardRadius),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(DashboardCardPadding),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "No ${carouselState.effectiveFilter.label.lowercase()} stocked yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { onSelectFilter(ResidentFilter.ALL) }) {
                        Text("Show All")
                    }
                }
            }
        } else {
            LazyRow(
                state = carouselListState,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(end = 4.dp)
            ) {
                items(carouselState.displayedItems, key = { it.stock.id }) { item ->
                    val isHighlighted = highlightedConflictNames.any {
                        it.equals(item.species.commonName, ignoreCase = true)
                    }
                    ResidentCarouselCard(
                        item = item,
                        isConflictHighlighted = isHighlighted,
                        onClick = { onResidentClick(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ResidentCarouselCard(
    item: TankStockWithSpecies,
    isConflictHighlighted: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val statuses = AquaTrackThemeTokens.statusColors
    val cardShape = RoundedCornerShape(18.dp)
    val fallbackIcon = when (item.species.category) {
        SpeciesCategory.FISH -> Icons.Rounded.SetMeal
        SpeciesCategory.PLANT -> Icons.Rounded.Eco
        SpeciesCategory.INVERTEBRATE -> Icons.Rounded.BugReport
    }
    val localFile = remember(item.species.cachedImageUri) {
        SpeciesPhotoRepository.resolveLocalPhotoFile(context, item.species.cachedImageUri)
    }
    val imageModel: Any? = remember(item.species.cachedImageUri, localFile) {
        when {
            localFile != null -> localFile
            !item.species.cachedImageUri.isNullOrBlank() &&
                (item.species.cachedImageUri.startsWith("http://") || item.species.cachedImageUri.startsWith("https://")) ->
                item.species.cachedImageUri
            else -> null
        }
    }

    Card(
        modifier = Modifier
            .width(108.dp)
            .clip(cardShape)
            .clickable(role = Role.Button, onClick = onClick),
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = if (isConflictHighlighted) {
                statuses.danger.container.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            }
        ),
        border = BorderStroke(
            width = if (isConflictHighlighted) 1.5.dp else 1.dp,
            color = if (isConflictHighlighted) {
                statuses.danger.accent
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                if (imageModel == null) {
                    Icon(
                        imageVector = fallbackIcon,
                        contentDescription = item.species.commonName,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                        modifier = Modifier.size(34.dp)
                    )
                } else {
                    SubcomposeAsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(imageModel)
                            .crossfade(true)
                            .build(),
                        contentDescription = item.species.commonName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                        loading = {
                            Box(
                                modifier = Modifier.matchParentSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        },
                        error = {
                            Box(
                                modifier = Modifier.matchParentSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BrokenImage,
                                    contentDescription = "Photo unavailable",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    )
                }

                if (isConflictHighlighted) {
                    Surface(
                        shape = PillShape,
                        color = statuses.danger.container,
                        border = BorderStroke(1.dp, statuses.danger.accent),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = "Parameter conflict",
                            tint = statuses.danger.accent,
                            modifier = Modifier
                                .padding(3.dp)
                                .size(11.dp)
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = item.species.commonName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isConflictHighlighted) {
                        statuses.danger.container
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isConflictHighlighted) {
                            statuses.danger.accent.copy(alpha = 0.6f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        }
                    )
                ) {
                    Text(
                        text = "x${item.stock.quantity}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isConflictHighlighted) {
                            statuses.danger.content
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ResidentQuickEditDialog(
    item: TankStockWithSpecies,
    onDismiss: () -> Unit,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    onRemove: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SpeciesThumbnail(species = item.species, size = 44.dp)
                Column {
                    Text(item.species.commonName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = item.species.scientificName,
                        style = MaterialTheme.typography.bodySmall,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "${item.species.category.displayName} • ${item.stock.sizeStage.displayName}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Quantity", style = MaterialTheme.typography.bodyMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onDecrement) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Decrease quantity")
                        }
                        Text(
                            text = "${item.stock.quantity}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        IconButton(onClick = onIncrement) {
                            Icon(Icons.Rounded.Add, contentDescription = "Increase quantity")
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onRemove) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.width(4.dp))
                Text("Remove", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}

private fun formatOneDecimal(value: Float): String = "%.1f".format(value)
