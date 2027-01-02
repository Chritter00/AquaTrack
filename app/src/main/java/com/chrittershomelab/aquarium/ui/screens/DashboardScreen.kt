package com.chrittershomelab.aquarium.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SetMeal
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Info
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.positionInRoot
import com.chrittershomelab.aquarium.ui.components.EasterEggAudio
import com.chrittershomelab.aquarium.ui.components.EasterEggEventBus
import com.chrittershomelab.aquarium.ui.components.GlassRippleOverlay
import com.chrittershomelab.aquarium.ui.components.RapidTapDetector
import com.chrittershomelab.aquarium.ui.components.SyncSetupGuideBanner
import com.chrittershomelab.aquarium.ui.components.rememberBioloadOverreactionLabel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.ChevronRight
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies
import com.chrittershomelab.aquarium.domain.WaterChangeVolumeRange
import com.chrittershomelab.aquarium.domain.model.ReminderType
import com.chrittershomelab.aquarium.ui.components.WaterChangeFormBottomSheet
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import com.chrittershomelab.aquarium.data.remote.SpeciesPhotoRepository
import com.chrittershomelab.aquarium.domain.BioloadCalculator
import com.chrittershomelab.aquarium.domain.HardnessUnit
import com.chrittershomelab.aquarium.domain.WaterChangeMethod
import com.chrittershomelab.aquarium.domain.OverstockingCoverageResult
import com.chrittershomelab.aquarium.domain.ParameterConflict
import com.chrittershomelab.aquarium.domain.WalstadBalanceStatus
import com.chrittershomelab.aquarium.domain.WaterParameterKey
import com.chrittershomelab.aquarium.domain.model.BioloadBreakdown
import com.chrittershomelab.aquarium.domain.model.FiltrationStatus
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.ui.components.BioloadSegmentedBar
import com.chrittershomelab.aquarium.ui.components.EmptyTankPlaceholder
import com.chrittershomelab.aquarium.ui.components.HomeWaterParametersCard
import com.chrittershomelab.aquarium.ui.components.OverstockingCoverageBanner
import com.chrittershomelab.aquarium.ui.components.SpeciesThumbnail
import com.chrittershomelab.aquarium.ui.components.StatusBadge
import com.chrittershomelab.aquarium.ui.components.TankSelectorBar
import com.chrittershomelab.aquarium.ui.components.AquaBottomScrollScrim
import com.chrittershomelab.aquarium.ui.components.AquaScrollDownIndicator
import com.chrittershomelab.aquarium.ui.components.aquaVerticalScrollbar
import com.chrittershomelab.aquarium.ui.components.bioloadVisualStatePalette
import com.chrittershomelab.aquarium.ui.components.toVisualState
import com.chrittershomelab.aquarium.ui.components.copyToClipboard
import com.chrittershomelab.aquarium.ui.components.formatShortDateTime
import com.chrittershomelab.aquarium.ui.onboarding.SpotlightTargetId
import com.chrittershomelab.aquarium.ui.onboarding.spotlightTarget
import com.chrittershomelab.aquarium.ui.theme.AquaTrackThemeTokens
import com.chrittershomelab.aquarium.ui.theme.BioloadFilterOffset
import com.chrittershomelab.aquarium.ui.theme.BioloadPlantOffset
import com.chrittershomelab.aquarium.ui.viewmodel.DashboardUiState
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
    onMarkAsCycled: (TankEntity) -> Unit = {},
    onOpenSettingsSheet: () -> Unit,
    onBuildTankSummary: () -> String?,
    onNavigateToTab: (Int) -> Unit = {},
    onOpenSpeciesTab: () -> Unit,
    onOpenWaterLogsTab: () -> Unit,
    onOpenLogWaterTest: (WaterParameterKey?) -> Unit = { onOpenWaterLogsTab() },
    onOpenRemindersTab: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onCompleteReminder: (Long) -> Unit,
    onLogWaterChange: (
        timestamp: Long,
        percentChanged: Int,
        gallonsChanged: Double,
        additives: String,
        notes: String,
        reminderIdToAdvance: Long?
    ) -> Unit = { _, _, _, _, _, _ -> },
    onConsumeSnackbar: () -> Unit = {},
    onUpdateStockQuantity: (TankStockWithSpecies, Int) -> Unit,
    onRemoveStock: (Long) -> Unit,
    onDismissWaterChangeBanner: (String?) -> Unit,
    onDismissConflicts: (Set<String>) -> Unit = {},
    onEditSpeciesClick: (Long) -> Unit = {},
    scrollToResidentsPending: Boolean = false,
    onConsumeScrollToResidents: () -> Unit = {},
    contentPadding: PaddingValues,
    hardnessUnit: HardnessUnit = HardnessUnit.DEGREE_D,
    waterChangeMethod: WaterChangeMethod = WaterChangeMethod.BUCKETS,
    soundEnabled: Boolean = true,
    showSyncSetupPrompt: Boolean = false,
    onDismissSyncSetupPrompt: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val bottomBarPadding = contentPadding.calculateBottomPadding()
    val canScrollForward by remember { derivedStateOf { listState.canScrollForward } }
    var highlightedConflictNames by remember(uiState.tank?.id) { mutableStateOf<Set<String>>(emptySet()) }
    var conflictHighlightLabel by remember(uiState.tank?.id) { mutableStateOf<String?>(null) }
    var selectedResidentForEdit by remember { mutableStateOf<TankStockWithSpecies?>(null) }
    var showLogWaterChangeSheet by remember { mutableStateOf(false) }
    var waterChangeReminderTarget by remember { mutableStateOf<MaintenanceReminderEntity?>(null) }
    var selectedResidentFilter by rememberSaveable(uiState.tank?.id) {
        mutableStateOf(ResidentFilter.ALL)
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            onConsumeSnackbar()
        }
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

    LaunchedEffect(scrollToResidentsPending, uiState.tank?.id) {
        if (scrollToResidentsPending && uiState.tank != null) {
            val residentsIndex = (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
            listState.scrollToItem(residentsIndex)
            onConsumeScrollToResidents()
        }
    }

    LaunchedEffect(uiState.tank?.id, uiState.activeWaterChangeReminder?.nextDueMillis) {
        val tankId = uiState.tank?.id ?: return@LaunchedEffect
        val reminder = uiState.activeWaterChangeReminder ?: return@LaunchedEffect
        val overdueMillis = System.currentTimeMillis() - reminder.nextDueMillis
        if (reminder.enabled && overdueMillis >= 7L * 86_400_000L) {
            EasterEggEventBus.postDeadZoneWarningOnce("wc_overdue_$tankId")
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

    val tapGlassDetector = remember { RapidTapDetector(requiredTaps = 3, windowMillis = 600L) }
    var rippleTriggerId by remember { mutableLongStateOf(0L) }
    var rippleOrigin by remember { mutableStateOf(Offset.Zero) }
    var isFishScattering by remember { mutableStateOf(false) }
    var fishRevealTriggerId by remember { mutableLongStateOf(0L) }
    var isFishVisible by remember { mutableStateOf(false) }

    LaunchedEffect(rippleTriggerId) {
        if (rippleTriggerId != 0L) {
            isFishScattering = true
            kotlinx.coroutines.delay(1200L)
            isFishScattering = false
        }
    }

    LaunchedEffect(fishRevealTriggerId) {
        if (fishRevealTriggerId != 0L) {
            isFishVisible = true
            kotlinx.coroutines.delay(2500L)
            isFishVisible = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(soundEnabled) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    if (tapGlassDetector.registerTap()) {
                        rippleOrigin = down.position
                        rippleTriggerId = System.nanoTime()
                        fishRevealTriggerId = rippleTriggerId
                        scope.launch { EasterEggAudio.playGlassTap(soundEnabled) }
                    }
                }
            }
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
                        isFishVisible = isFishVisible,
                        fishRevealTriggerId = fishRevealTriggerId,
                        isScattering = isFishScattering,
                        soundEnabled = soundEnabled,
                        onHeaderTapped = { fishRevealTriggerId = System.nanoTime() },
                        onOpenNotifications = onOpenRemindersTab,
                        onOpenSettings = onOpenSettingsSheet
                    )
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
                    .aquaVerticalScrollbar(
                        listState = listState,
                        bottomInset = bottomBarPadding + 8.dp
                    )
            ) {
                val backgroundColor = MaterialTheme.colorScheme.background

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 14.dp,
                        bottom = bottomBarPadding + 24.dp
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
                        showInlineChevron = true,
                        showTankBanner = true,
                        latestTempF = uiState.latestWaterLog?.tempF
                    )
                }

                if (showSyncSetupPrompt) {
                    item(key = "sync_setup_guide_banner") {
                        SyncSetupGuideBanner(
                            onOpenSyncSettings = onOpenSettingsSheet,
                            onDismiss = onDismissSyncSetupPrompt
                        )
                    }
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
                                waterChangeBannerDismissedForTier = uiState.waterChangeBannerDismissedForTier,
                                onDismissWaterChangeTip = onDismissWaterChangeBanner,
                                onClick = { onNavigateToTab(1) },
                                onCopySummary = {
                                    val text = onBuildTankSummary()
                                    if (text != null) {
                                        copyToClipboard(context, "AquaTrack Tank Summary", text)
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Copied ${tank.name} summary.")
                                        }
                                    }
                                }
                            )
                        }
                    }

                    item(key = "water_parameters_card") {
                        HomeWaterParametersCard(
                            latestLog = uiState.latestWaterLog,
                            recommendations = uiState.recommendations,
                            hardnessUnit = hardnessUnit,
                            cornerRadius = DashboardCardRadius,
                            dismissedConflictSignatures = uiState.dismissedConflictSignatures,
                            latestWaterChange = uiState.latestWaterChange,
                            tankStage = tank.tankStage,
                            cyclingStartedAt = tank.cyclingStartedAt,
                            onMarkAsCycled = { onMarkAsCycled(tank) },
                            onLogNewTestClick = { onOpenLogWaterTest(null) },
                            onLogWaterChangeClick = { showLogWaterChangeSheet = true },
                            onLogParameterClick = { param -> onOpenLogWaterTest(param) },
                            onOpenWaterLogsTab = { onNavigateToTab(3) },
                            onConflictClick = handleConflictClick,
                            onDismissConflicts = onDismissConflicts
                        )
                    }

                    item(key = "maintenance_card") {
                        UpcomingMaintenanceCard(
                            reminders = uiState.upcomingReminders,
                            overdueCount = uiState.overdueCount,
                            onClick = { onNavigateToTab(4) },
                            onOpenRemindersTab = onOpenRemindersTab,
                            onWaterChangeReminderClick = { reminder ->
                                waterChangeReminderTarget = reminder
                            }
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
                            onHeaderClick = { onNavigateToTab(2) },
                            onAddSpeciesClick = onOpenSpeciesTab,
                            onResidentClick = { selectedResidentForEdit = it }
                        )
                    }
                }
                }

                // Soft vertical fade gradient scrim at bottom edge while more content exists below
                AquaBottomScrollScrim(
                    visible = canScrollForward,
                    backgroundColor = backgroundColor,
                    bottomPadding = bottomBarPadding
                )

                // Subtle floating down-chevron pill shown at top of Home screen to cue scrolling
                AquaScrollDownIndicator(
                    listState = listState,
                    bottomPadding = bottomBarPadding
                )
            }
        }

        GlassRippleOverlay(
            triggerId = rippleTriggerId,
            origin = rippleOrigin
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = contentPadding.calculateBottomPadding() + 8.dp)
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
                onEditSpecies = {
                    val speciesId = liveItem.species.id
                    selectedResidentForEdit = null
                    onEditSpeciesClick(speciesId)
                },
                onDecrement = { onUpdateStockQuantity(liveItem, liveItem.stock.quantity - 1) },
                onIncrement = { onUpdateStockQuantity(liveItem, liveItem.stock.quantity + 1) },
                onRemove = {
                    onRemoveStock(liveItem.stock.id)
                    selectedResidentForEdit = null
                }
            )
        }
    }

    if (showLogWaterChangeSheet) {
        val activeTank = uiState.tank
        val activeWcReminder = uiState.activeWaterChangeReminder
        if (activeTank != null) {
            WaterChangeFormBottomSheet(
                tankGallons = activeTank.gallons,
                suggestedPercent = uiState.suggestedWaterChangePercent,
                suggestedNitratePpm = uiState.latestWaterLog?.nitratePpm,
                initialAdditives = "",
                waterChangeMethod = waterChangeMethod,
                resetReminderLabel = activeWcReminder?.let { "Resets \"${it.title}\" next due date" },
                onDismiss = { showLogWaterChangeSheet = false },
                onSave = { timestamp, percentChanged, gallonsChanged, additives, notes, resetReminder ->
                    onLogWaterChange(
                        timestamp,
                        percentChanged,
                        gallonsChanged,
                        additives,
                        notes,
                        if (resetReminder) activeWcReminder?.id else null
                    )
                    showLogWaterChangeSheet = false
                }
            )
        }
    }

    waterChangeReminderTarget?.let { reminder ->
        val activeTank = uiState.tank
        if (activeTank != null) {
            val prefillPercent = WaterChangeVolumeRange.resolveTargetPercent(
                reminder = reminder,
                latestNitratePpm = uiState.latestWaterLog?.nitratePpm,
                maxNitratePpm = uiState.recommendations?.maxNitratePpm
            )
            WaterChangeFormBottomSheet(
                tankGallons = activeTank.gallons,
                initialPercent = prefillPercent,
                suggestedPercent = if (reminder.adjustForNitrates) uiState.suggestedWaterChangePercent else null,
                suggestedNitratePpm = if (reminder.adjustForNitrates) uiState.latestWaterLog?.nitratePpm else null,
                initialAdditives = "",
                waterChangeMethod = waterChangeMethod,
                title = "Log Water Change",
                subtitle = "Completes \"${reminder.title}\" • ${activeTank.name}",
                saveButtonLabel = "Save & Complete",
                onDismiss = { waterChangeReminderTarget = null },
                onSave = { timestamp, percentChanged, gallonsChanged, additives, notes, _ ->
                    onLogWaterChange(
                        timestamp,
                        percentChanged,
                        gallonsChanged,
                        additives,
                        notes,
                        reminder.id
                    )
                    waterChangeReminderTarget = null
                }
            )
        }
    }
}

@Composable
private fun DashboardTopHeader(
    overdueCount: Int,
    isFishVisible: Boolean = false,
    fishRevealTriggerId: Long = 0L,
    isScattering: Boolean = false,
    soundEnabled: Boolean = true,
    onHeaderTapped: () -> Unit = {},
    onOpenNotifications: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val statuses = AquaTrackThemeTokens.statusColors
    val logoTapDetector = remember { RapidTapDetector(requiredTaps = 7, windowMillis = 3000L) }

    // Hidden by default (alpha = 0f, scale = 0f). Pops in with 0 -> 1.1 -> 1 bounce on tap.
    val popScale = remember { Animatable(0f) }
    val popAlpha by animateFloatAsState(
        targetValue = if (isFishVisible) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (isFishVisible) 220 else 380,
            easing = FastOutSlowInEasing
        ),
        label = "fishPopAlpha"
    )
    val swimProgress = remember { Animatable(0f) }

    LaunchedEffect(isFishVisible, fishRevealTriggerId) {
        if (isFishVisible) {
            popScale.animateTo(
                targetValue = 1.1f,
                animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing)
            )
            popScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f)
            )
        } else {
            popScale.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing)
            )
        }
    }

    LaunchedEffect(isFishVisible, fishRevealTriggerId) {
        if (isFishVisible) {
            swimProgress.snapTo(0f)
            swimProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 2500, easing = LinearEasing)
            )
        }
    }

    val scatterOffsetLeft by animateDpAsState(
        targetValue = if (isScattering) (-12).dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 260f),
        label = "fishScatterLeft"
    )
    val scatterOffsetRight by animateDpAsState(
        targetValue = if (isScattering) 36.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 260f),
        label = "fishScatterRight"
    )
    val swimBobY = kotlin.math.sin(swimProgress.value * kotlin.math.PI * 3.0).toFloat() * 3.5f
    val swimDriftX = kotlin.math.sin(swimProgress.value * kotlin.math.PI * 2.0).toFloat() * 4f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = null,
                indication = null,
                onClick = onHeaderTapped
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "AquaTrack",
                modifier = Modifier.clickable(
                    interactionSource = null,
                    indication = null
                ) {
                    onHeaderTapped()
                    if (logoTapDetector.registerTap()) {
                        EasterEggAudio.playFishFoodShaking(context, soundEnabled)
                        EasterEggEventBus.triggerFoodDrop()
                    }
                },
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            // Zero-width overlay anchor so appearing/disappearing fish never shift layout.
            if (popAlpha > 0.005f || popScale.value > 0.005f) {
                Box(
                    modifier = Modifier.size(0.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    val density = LocalDensity.current
                    val leftScatterPx = with(density) { scatterOffsetLeft.toPx() }
                    val rightScatterPx = with(density) { scatterOffsetRight.toPx() }
                    val baseGapPx = with(density) { 10.dp.toPx() }
                    val secondGapPx = with(density) { 28.dp.toPx() }
                    Icon(
                        imageVector = Icons.Rounded.SetMeal,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                        modifier = Modifier
                            .size(16.dp)
                            .graphicsLayer {
                                alpha = popAlpha
                                scaleX = popScale.value
                                scaleY = popScale.value
                                translationX = baseGapPx + leftScatterPx + swimDriftX
                                translationY = (if (isScattering) -10f else -2f) + swimBobY
                            }
                    )
                    Icon(
                        imageVector = Icons.Rounded.SetMeal,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary.copy(alpha = 0.64f),
                        modifier = Modifier
                            .size(13.dp)
                            .graphicsLayer {
                                alpha = popAlpha
                                scaleX = popScale.value
                                scaleY = popScale.value
                                translationX = secondGapPx + rightScatterPx - swimDriftX
                                translationY = (if (isScattering) 10f else 4f) - swimBobY * 0.8f
                            }
                    )
                }
            }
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
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.spotlightTarget(SpotlightTargetId.SETTINGS_ICON)
            ) {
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
    waterChangeBannerDismissedForTier: String?,
    onDismissWaterChangeTip: (String?) -> Unit,
    onClick: () -> Unit,
    onCopySummary: () -> Unit
) {
    val visualState = remember(bioload, isExperiencedKeeper) {
        bioload.toVisualState(isExperiencedAcknowledged = isExperiencedKeeper)
    }
    var overreactionTapTrigger by remember { mutableIntStateOf(0) }
    val cheekyLabel = rememberBioloadOverreactionLabel(
        netBioloadPercent = bioload.netBioloadPercent,
        tapTrigger = overreactionTapTrigger
    )
    var dismissCheeky by remember(bioload.netBioloadPercent) { mutableStateOf(false) }
    val palette = bioloadVisualStatePalette(visualState)
    val badgeText = if (!dismissCheeky && cheekyLabel != null) cheekyLabel else visualState.statusLabel
    val statuses = AquaTrackThemeTokens.statusColors
    val enabledFilters = filtrations.filter { it.enabled }
    val isUnderFiltered = !tank.isWalstadMethod && (
        bioload.filtrationStatus == FiltrationStatus.UNDER_FILTERED ||
            (enabledFilters.isNotEmpty() && bioload.turnoverRate < BioloadCalculator.MIN_TURNOVER_TARGET)
        )
    val walstadStatus = if (tank.isWalstadMethod) bioload.walstadBalanceStatus else null

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(DashboardCardRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(
            1.dp,
            palette.accent.copy(alpha = 0.55f)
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
                        text = "Tank Bioload",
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
                        Box(
                            modifier = if (bioload.netBioloadPercent > 200) {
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
                    text = BioloadCalculator.formatVolume(
                        tank.gallons,
                        com.chrittershomelab.aquarium.ui.theme.LocalVolumeUnit.current
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Under-filtration warning banner (< 3x turnover threshold) or dynamic Walstad balance banner
            val warningSummary = bioload.filtrationWarningSummary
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
                val walstadText = bioload.walstadBalanceMessage ?: walstadStatus.message
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = walstadPalette.container.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, walstadPalette.accent.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = walstadIcon,
                            contentDescription = null,
                            tint = walstadPalette.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = walstadText,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = walstadPalette.content
                        )
                    }
                }
            } else if (!tank.isWalstadMethod &&
                warningSummary != null &&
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

            OverstockingCoverageBanner(
                visualState = visualState,
                coverage = overstockingCoverage,
                isExperiencedKeeper = isExperiencedKeeper,
                waterChangeBannerDismissedForTier = waterChangeBannerDismissedForTier,
                onDismissWaterChangeTip = onDismissWaterChangeTip
            )

            // Shared stacked bioload progress bar (10%-rounded scale from BioloadMathEngine)
            BioloadSegmentedBar(
                breakdown = bioload,
                visualState = visualState,
                hasCo2 = tank.isPlanted && tank.hasCo2,
                showLegend = false
            )

            // 2×2 stat grid so full labels display cleanly with zero truncation
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BioloadStatPill(
                        label = "Net Bioload",
                        value = "${formatOneDecimal(bioload.netBioloadPercent)}%",
                        valueColor = palette.accent,
                        modifier = Modifier.weight(1f)
                    )
                    BioloadStatPill(
                        label = "Plant Offset",
                        value = "-${formatOneDecimal(bioload.plantOffsetPercent)}%",
                        valueColor = BioloadPlantOffset,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BioloadStatPill(
                        label = "Filtration",
                        value = "-${formatOneDecimal(bioload.filtrationOffsetPercent)}%",
                        valueColor = BioloadFilterOffset,
                        modifier = Modifier.weight(1f)
                    )
                    BioloadStatPill(
                        label = "Gross Stocking",
                        value = "${formatOneDecimal(bioload.fishLoadPercent)}%",
                        valueColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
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
                .padding(horizontal = 10.dp, vertical = 10.dp),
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

@Composable
private fun UpcomingMaintenanceCard(
    reminders: List<MaintenanceReminderEntity>,
    overdueCount: Int,
    onClick: () -> Unit,
    onOpenRemindersTab: () -> Unit,
    onWaterChangeReminderClick: (MaintenanceReminderEntity) -> Unit = {}
) {
    val statuses = AquaTrackThemeTokens.statusColors
    val upcomingCount = (reminders.size - overdueCount).coerceAtLeast(0)
    val subtitleText = when {
        reminders.isEmpty() -> "No active reminders for this tank"
        overdueCount > 0 -> "$overdueCount overdue • $upcomingCount upcoming task${if (upcomingCount == 1) "" else "s"}"
        else -> "No active reminders overdue • ${reminders.size} upcoming task${if (reminders.size == 1) "" else "s"}"
    }
    val nextWaterChangeReminder = reminders.firstOrNull { it.type == ReminderType.WATER_CHANGE }

    Card(
        onClick = onClick,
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

            if (nextWaterChangeReminder != null) {
                val isWcOverdue = nextWaterChangeReminder.nextDueMillis <= System.currentTimeMillis()
                val wcRangeLabel = WaterChangeVolumeRange.resolve(nextWaterChangeReminder).format()
                val accentColor = if (isWcOverdue) statuses.danger.accent else Color(0xFF4DD0E1)
                Surface(
                    onClick = { onWaterChangeReminderClick(nextWaterChangeReminder) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isWcOverdue) {
                        statuses.danger.container.copy(alpha = 0.35f)
                    } else {
                        Color(0xFF004D56).copy(alpha = 0.32f)
                    },
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = accentColor.copy(alpha = 0.18f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WaterDrop,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(16.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = nextWaterChangeReminder.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append("Target ")
                                    append(wcRangeLabel)
                                    append(if (isWcOverdue) " • Due now" else " • Tap to log")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Log water change",
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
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
internal fun ResidentFilterChipRow(
    carouselState: ResidentCarouselState,
    onSelectFilter: (ResidentFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier,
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

@Composable
private fun ResidentsCarouselSection(
    carouselState: ResidentCarouselState,
    onSelectFilter: (ResidentFilter) -> Unit,
    highlightedConflictNames: Set<String>,
    conflictHighlightLabel: String?,
    onClearConflictHighlight: () -> Unit,
    onHeaderClick: () -> Unit,
    onAddSpeciesClick: () -> Unit,
    onResidentClick: (TankStockWithSpecies) -> Unit
) {
    val statuses = AquaTrackThemeTokens.statusColors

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
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onHeaderClick)
                    .padding(vertical = 4.dp),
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
            ResidentFilterChipRow(
                carouselState = carouselState,
                onSelectFilter = onSelectFilter
            )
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
                onClick = onAddSpeciesClick,
                shape = RoundedCornerShape(DashboardCardRadius),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(DashboardCardPadding),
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
                            text = "Browse the offline species catalog to start stocking your tank.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                carouselState.displayedItems.forEach { item ->
                    val isHighlighted = highlightedConflictNames.any {
                        it.equals(item.species.commonName, ignoreCase = true)
                    }
                    ResidentRowCard(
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
private fun ResidentRowCard(
    item: TankStockWithSpecies,
    isConflictHighlighted: Boolean,
    onClick: () -> Unit
) {
    val statuses = AquaTrackThemeTokens.statusColors

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isConflictHighlighted) {
                statuses.danger.container.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        border = BorderStroke(
            width = if (isConflictHighlighted) 1.5.dp else 1.dp,
            color = if (isConflictHighlighted) {
                statuses.danger.accent.copy(alpha = 0.85f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SpeciesThumbnail(
                species = item.species,
                size = 44.dp
            )
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = item.species.commonName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isConflictHighlighted) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = "Parameter conflict",
                        tint = statuses.danger.accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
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
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isConflictHighlighted) {
                        statuses.danger.content
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun ResidentQuickEditDialog(
    item: TankStockWithSpecies,
    onDismiss: () -> Unit,
    onEditSpecies: () -> Unit,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    onRemove: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SpeciesThumbnail(species = item.species, size = 44.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.species.commonName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = item.species.scientificName,
                        style = MaterialTheme.typography.bodySmall,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onEditSpecies,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit ${item.species.commonName}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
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
