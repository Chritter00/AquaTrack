package com.chrittershomelab.aquarium.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import android.widget.Toast
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.launch
import com.chrittershomelab.aquarium.AppContainer
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.domain.model.ReminderType
import com.chrittershomelab.aquarium.reminders.GuidedMaintenanceStepStore
import com.chrittershomelab.aquarium.reminders.ReminderNotificationHelper
import com.chrittershomelab.aquarium.BuildConfig
import com.chrittershomelab.aquarium.ui.components.AppUpdateBanner
import com.chrittershomelab.aquarium.admin.AdminTankApiClient
import com.chrittershomelab.aquarium.admin.AdminTankExplorerScreen
import com.chrittershomelab.aquarium.ui.components.BackupAndSettingsSheet
import com.chrittershomelab.aquarium.ui.components.EasterEggEventBus
import com.chrittershomelab.aquarium.ui.components.FishFoodDropOverlay
import com.chrittershomelab.aquarium.ui.components.MilestoneBubblesOverlay
import com.chrittershomelab.aquarium.ui.components.MoonlightAmbientOverlay
import com.chrittershomelab.aquarium.ui.components.TankEditorDialog
import com.chrittershomelab.aquarium.ui.components.WaterChangeFormBottomSheet
import com.chrittershomelab.aquarium.ui.components.WhatsNewDialog
import com.chrittershomelab.aquarium.ui.components.isMoonlightHourNow
import com.chrittershomelab.aquarium.ui.onboarding.LocalSpotlightTargetRegistry
import com.chrittershomelab.aquarium.ui.onboarding.OnboardingWizard
import com.chrittershomelab.aquarium.ui.onboarding.SpotlightTargetId
import com.chrittershomelab.aquarium.ui.onboarding.SpotlightTargetRegistry
import com.chrittershomelab.aquarium.ui.onboarding.SpotlightTourOverlay
import com.chrittershomelab.aquarium.ui.onboarding.spotlightTarget
import com.chrittershomelab.aquarium.ui.screens.BioloadScreen
import com.chrittershomelab.aquarium.ui.screens.DashboardScreen
import com.chrittershomelab.aquarium.ui.screens.GuidedMaintenanceScreen
import com.chrittershomelab.aquarium.ui.screens.RemindersScreen
import com.chrittershomelab.aquarium.ui.screens.SpeciesCatalogScreen
import com.chrittershomelab.aquarium.ui.screens.WaterLogsScreen
import com.chrittershomelab.aquarium.ui.viewmodel.AquaTrackViewModelFactories
import com.chrittershomelab.aquarium.ui.viewmodel.BioloadViewModel
import com.chrittershomelab.aquarium.ui.viewmodel.DashboardViewModel
import com.chrittershomelab.aquarium.ui.viewmodel.MainViewModel
import com.chrittershomelab.aquarium.ui.viewmodel.RemindersViewModel
import com.chrittershomelab.aquarium.ui.viewmodel.SpeciesCatalogViewModel
import com.chrittershomelab.aquarium.ui.viewmodel.WaterLogsViewModel

private const val CARE_ROUTE_LIST = "care_list"
private const val CARE_ROUTE_GUIDED_PATTERN =
    "guided_maintenance/{reminderId}/{tankId}?stepIndex={stepIndex}"

private fun guidedMaintenanceRoute(reminderId: Long, tankId: Long, stepIndex: Int = 0): String =
    "guided_maintenance/$reminderId/$tankId?stepIndex=${stepIndex.coerceIn(0, 3)}"

enum class AquaTrackDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    DASHBOARD("dashboard", "Home", Icons.Rounded.Dashboard),
    BIOLOAD("bioload", "Bioload", Icons.Rounded.Balance),
    SPECIES("species", "Species", Icons.Rounded.Eco),
    WATER_LOGS("water_logs", "Water", Icons.Rounded.WaterDrop),
    REMINDERS("reminders", "Care", Icons.Rounded.NotificationsActive)
}

enum class AquaTrackFullScreenRoute(val route: String) {
    SETTINGS("settings"),
    ADMIN_TANK_EXPLORER("admin_tank_explorer")
}

@Composable
fun AquaTrackRoot(
    container: AppContainer,
    initialTabKey: String? = null,
    initialTankId: Long? = null,
    initialReminderId: Long? = null,
    initialStepIndex: Int? = null,
    openGuidedOnLaunch: Boolean = false,
    onConsumeOpenGuided: () -> Unit = {},
    openUpdateSettingsOnLaunch: Boolean = false,
    onConsumeOpenUpdateSettings: () -> Unit = {}
) {
    val destinations = AquaTrackDestination.entries
    val initialPage = if (openGuidedOnLaunch || initialTabKey == ReminderNotificationHelper.TAB_REMINDERS) {
        AquaTrackDestination.REMINDERS.ordinal
    } else {
        AquaTrackDestination.DASHBOARD.ordinal
    }
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { destinations.size }
    )
    val careNavController = rememberNavController()
    val careBackStackEntry by careNavController.currentBackStackEntryAsState()
    val isInGuidedMaintenance = pagerState.currentPage == AquaTrackDestination.REMINDERS.ordinal &&
        careBackStackEntry?.destination?.route?.startsWith("guided_maintenance/") == true
    val coroutineScope = rememberCoroutineScope()
    val mainViewModel: MainViewModel = viewModel(factory = AquaTrackViewModelFactories.mainFactory(container))
    val dashboardViewModel: DashboardViewModel = viewModel(factory = AquaTrackViewModelFactories.dashboardFactory(container))
    val bioloadViewModel: BioloadViewModel = viewModel(factory = AquaTrackViewModelFactories.bioloadFactory(container))
    val speciesViewModel: SpeciesCatalogViewModel = viewModel(factory = AquaTrackViewModelFactories.speciesCatalogFactory(container))
    val waterLogsViewModel: WaterLogsViewModel = viewModel(factory = AquaTrackViewModelFactories.waterLogsFactory(container))
    val remindersViewModel: RemindersViewModel = viewModel(factory = AquaTrackViewModelFactories.remindersFactory(container))

    val tanks by mainViewModel.tanks.collectAsStateWithLifecycle()
    val tanksLoaded by mainViewModel.tanksLoaded.collectAsStateWithLifecycle()
    val hasCompletedOnboarding by mainViewModel.hasCompletedOnboarding.collectAsStateWithLifecycle()
    val volumeUnit by mainViewModel.volumeUnit.collectAsStateWithLifecycle()
    val temperatureUnit by mainViewModel.temperatureUnit.collectAsStateWithLifecycle()
    val hardnessUnit by mainViewModel.hardnessUnit.collectAsStateWithLifecycle()
    val waterChangeMethod by mainViewModel.waterChangeMethod.collectAsStateWithLifecycle()
    val isExperiencedKeeper by mainViewModel.isExperiencedKeeper.collectAsStateWithLifecycle()
    val localAlertsEnabled by mainViewModel.localAlertsEnabled.collectAsStateWithLifecycle()
    val moonlightModeEnabled by mainViewModel.moonlightModeEnabled.collectAsStateWithLifecycle()
    val moonlightSwitchUnlocked by mainViewModel.moonlightSwitchUnlocked.collectAsStateWithLifecycle()
    val bubbleMilestoneEvent by EasterEggEventBus.bubbleEvent.collectAsStateWithLifecycle()
    val foodDropTrigger by EasterEggEventBus.foodDropTrigger.collectAsStateWithLifecycle()
    val easterEggToast by EasterEggEventBus.toastMessage.collectAsStateWithLifecycle()
    val navContext = LocalContext.current
    val isMoonlightActive = remember(moonlightModeEnabled) {
        moonlightModeEnabled || isMoonlightHourNow()
    }
    LaunchedEffect(easterEggToast) {
        val msg = easterEggToast
        if (msg != null) {
            Toast.makeText(navContext, msg, Toast.LENGTH_SHORT).show()
            EasterEggEventBus.consumeToast()
        }
    }
    val backupSettingsState by mainViewModel.backupSettingsState.collectAsStateWithLifecycle()
    val bioloadStateForCatalog by bioloadViewModel.uiState.collectAsStateWithLifecycle()
    val prefetchProgress by mainViewModel.prefetchProgress.collectAsStateWithLifecycle()
    val pendingEditSpeciesId by mainViewModel.pendingEditSpeciesId.collectAsStateWithLifecycle()
    val scrollHomeToResidentsPending by mainViewModel.scrollHomeToResidentsPending.collectAsStateWithLifecycle()
    val pendingWaterLogRequest by mainViewModel.pendingWaterLogRequest.collectAsStateWithLifecycle()
    val updateState by container.appUpdateManager.uiState.collectAsStateWithLifecycle()
    val whatsNewDialog by container.appUpdateManager.whatsNewDialog.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        if (!BuildConfig.DEBUG) {
            container.appUpdateManager.checkForWhatsNewAfterUpdate()
        }
    }

    var showCreateTankDialog by remember { mutableStateOf(false) }
    var tankBeingEdited by remember { mutableStateOf<TankEntity?>(null) }
    var editTankFiltrations by remember { mutableStateOf<List<TankFiltrationEntity>>(emptyList()) }
    var activeFullScreenRoute by remember { mutableStateOf<AquaTrackFullScreenRoute?>(null) }
    var showSpotlightTour by remember { mutableStateOf(false) }
    var guidedWaterChangeLogRequest by remember {
        mutableStateOf<Triple<MaintenanceReminderEntity?, Int, Double>?>(null)
    }
    val spotlightRegistry = remember { SpotlightTargetRegistry() }

    LaunchedEffect(tankBeingEdited) {
        val editing = tankBeingEdited
        editTankFiltrations = if (editing != null) {
            mainViewModel.getFiltrationsForTank(editing.id)
        } else {
            emptyList()
        }
    }

    LaunchedEffect(activeFullScreenRoute) {
        if (activeFullScreenRoute == AquaTrackFullScreenRoute.SETTINGS) {
            mainViewModel.refreshBackupHealthReport()
        }
    }

    fun navigateToTab(index: Int) {
        val target = index.coerceIn(0, destinations.lastIndex)
        if (target != AquaTrackDestination.SPECIES.ordinal &&
            mainViewModel.returnToHomeAfterEdit.value
        ) {
            mainViewModel.cancelPendingEditFlow()
        }
        coroutineScope.launch {
            pagerState.animateScrollToPage(target)
        }
    }

    fun navigateToTab(destination: AquaTrackDestination) {
        navigateToTab(destination.ordinal)
    }

    LaunchedEffect(speciesViewModel) {
        speciesViewModel.photoPickerSavedEvent.collect {
            if (mainViewModel.returnToHomeAfterEdit.value) {
                speciesViewModel.closePhotoPicker()
                mainViewModel.completeSpeciesEditFromHome(returnHome = true)
                navigateToTab(AquaTrackDestination.DASHBOARD)
            }
        }
    }

    LaunchedEffect(initialTabKey, initialTankId, openGuidedOnLaunch, initialReminderId, initialStepIndex) {
        if (initialTankId != null && initialTankId > 0L) {
            mainViewModel.selectTank(initialTankId)
        }
        if (openGuidedOnLaunch) {
            val targetTankId = initialTankId ?: tanks.firstOrNull()?.id ?: container.selectedTankId.value ?: 1L
            val targetReminderId = initialReminderId ?: 0L
            val targetStep = (initialStepIndex ?: 0).coerceIn(0, 3)
            pagerState.scrollToPage(AquaTrackDestination.REMINDERS.ordinal)
            careNavController.navigate(guidedMaintenanceRoute(targetReminderId, targetTankId, targetStep)) {
                launchSingleTop = true
                popUpTo(CARE_ROUTE_LIST) { inclusive = false }
            }
            onConsumeOpenGuided()
        } else if (initialTabKey == ReminderNotificationHelper.TAB_REMINDERS) {
            pagerState.animateScrollToPage(AquaTrackDestination.REMINDERS.ordinal)
        }
    }

    LaunchedEffect(openUpdateSettingsOnLaunch) {
        if (openUpdateSettingsOnLaunch) {
            activeFullScreenRoute = AquaTrackFullScreenRoute.SETTINGS
            onConsumeOpenUpdateSettings()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (!hasCompletedOnboarding && !tanksLoaded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            )
        } else if (!hasCompletedOnboarding && tanks.isEmpty()) {
        val devSyncManager = container.devSyncManager
        val devSyncState = devSyncManager.uiState.collectAsStateWithLifecycle().value
        OnboardingWizard(
            initialVolumeUnit = volumeUnit,
            initialTemperatureUnit = temperatureUnit,
            initialHardnessUnit = hardnessUnit,
            initialWaterChangeMethod = waterChangeMethod,
            initialExperiencedKeeper = isExperiencedKeeper,
            initialLocalAlertsEnabled = localAlertsEnabled,
            initialCalendarSyncEnabled = mainViewModel.isCalendarSyncEnabled(),
            filterCatalog = bioloadStateForCatalog.filterCatalog,
            onSelectVolumeUnit = mainViewModel::setVolumeUnit,
            onSelectTemperatureUnit = mainViewModel::setTemperatureUnit,
            onSelectHardnessUnit = mainViewModel::setHardnessUnit,
            onSelectWaterChangeMethod = mainViewModel::setWaterChangeMethod,
            onToggleExperiencedKeeper = mainViewModel::setExperiencedKeeper,
            onToggleLocalAlerts = mainViewModel::setLocalAlertsEnabled,
            onToggleCalendarSync = mainViewModel::setCalendarSyncEnabled,
            devSyncState = devSyncState,
            onDevSyncLocalServerUrlChange = { url -> devSyncManager.updateLocalServerUrl(url) },
            onDevSyncRemoteServerUrlChange = { url -> devSyncManager.updateRemoteServerUrl(url) },
            onDevSyncHomeWifiSsidChange = { ssid -> devSyncManager.updateHomeWifiSsid(ssid) },
            onDevSyncUseCurrentWifiSsid = { devSyncManager.useCurrentWifiSsid() },
            onDevSyncApiKeyChange = { key -> devSyncManager.updateApiKey(key) },
            onDevSyncTestConnection = {
                coroutineScope.launch { devSyncManager.testConnection() }
            },
            onDevSyncRestoreFromExport = { devSyncManager.restoreFromExport() },
            isImportingJson = backupSettingsState.isExportingOrImporting,
            jsonImportError = backupSettingsState.errorMessage,
            onClearJsonImportError = mainViewModel::clearBackupMessages,
            onImportJsonUri = { uri, onResult ->
                mainViewModel.importBackupFromUriWithResult(uri, replaceExisting = true) { result ->
                    onResult(result.map { Unit })
                }
            },
            onRestoredAndFinish = {
                mainViewModel.completeOnboarding(tank = null)
                navigateToTab(AquaTrackDestination.DASHBOARD)
            },
            onFinish = { result ->
                mainViewModel.completeOnboarding(
                    tank = result.tank,
                    filtrations = result.filtrations,
                    photoDraft = result.photoDraft
                )
                if (result.startTour) {
                    navigateToTab(AquaTrackDestination.DASHBOARD)
                    showSpotlightTour = true
                }
            }
        )
        } else {

    CompositionLocalProvider(
        LocalSpotlightTargetRegistry provides spotlightRegistry,
        com.chrittershomelab.aquarium.ui.theme.LocalVolumeUnit provides volumeUnit,
        com.chrittershomelab.aquarium.ui.theme.LocalTemperatureUnit provides temperatureUnit
    ) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (!isInGuidedMaintenance) {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                destinations.forEachIndexed { index, destination ->
                    val selected = pagerState.currentPage == index
                    val targetId = when (destination) {
                        AquaTrackDestination.DASHBOARD -> SpotlightTargetId.HOME_DASHBOARD
                        AquaTrackDestination.BIOLOAD -> SpotlightTargetId.BIOLOAD_TAB
                        AquaTrackDestination.SPECIES -> SpotlightTargetId.SPECIES_TAB
                        AquaTrackDestination.WATER_LOGS -> SpotlightTargetId.WATER_TAB
                        AquaTrackDestination.REMINDERS -> SpotlightTargetId.CARE_TAB
                    }
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navigateToTab(index)
                        },
                        modifier = Modifier.spotlightTarget(targetId),
                        icon = {
                            Icon(
                                imageVector = destination.icon,
                                contentDescription = destination.label
                            )
                        },
                        label = {
                            Text(
                                text = destination.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
            }
        }
    ) { rawInnerPadding ->
        val layoutDirection = LocalLayoutDirection.current
        val bannerVisible = updateState.shouldShowBanner
        val innerPadding = if (bannerVisible) {
            PaddingValues(
                start = rawInnerPadding.calculateStartPadding(layoutDirection),
                end = rawInnerPadding.calculateEndPadding(layoutDirection),
                bottom = rawInnerPadding.calculateBottomPadding(),
                top = 0.dp
            )
        } else {
            rawInnerPadding
        }

        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            AppUpdateBanner(
                state = updateState,
                onTapInstall = { container.appUpdateManager.startDownloadAndInstall() },
                onCancelDownload = { container.appUpdateManager.cancelDownload() },
                onDismiss = { container.appUpdateManager.dismissBannerForCurrentVersion() },
                buildUnknownSourcesIntent = { container.appUpdateManager.buildManageUnknownSourcesIntent() },
                onUnknownSourcesResult = { container.appUpdateManager.resumePendingInstallIfAllowed() },
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
            )
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .consumeWindowInsets(rawInnerPadding)
                    .then(
                        if (bannerVisible) Modifier.consumeWindowInsets(WindowInsets.statusBars)
                        else Modifier
                    )
            ) { page ->
                when (destinations[page]) {
                AquaTrackDestination.DASHBOARD -> {
                    val uiState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
                    val dashSyncState by container.devSyncManager.uiState.collectAsStateWithLifecycle()
                    val appContext = LocalContext.current
                    val syncPrefs = remember(appContext) {
                        com.chrittershomelab.aquarium.data.sync.SyncPreferences(appContext)
                    }
                    var syncSetupDismissed by remember {
                        mutableStateOf(syncPrefs.isSetupPromptDismissed())
                    }
                    val showSyncSetupPrompt = !dashSyncState.isApiKeyConfigured && !syncSetupDismissed
                    DashboardScreen(
                        uiState = uiState,
                        tanks = tanks,
                        onSelectTank = mainViewModel::selectTank,
                        onAddTankClick = { showCreateTankDialog = true },
                        onEditTankClick = { tankBeingEdited = it },
                        onMarkAsCycled = mainViewModel::markTankAsCycled,
                        onOpenSettingsSheet = { activeFullScreenRoute = AquaTrackFullScreenRoute.SETTINGS },
                        onBuildTankSummary = dashboardViewModel::formatCurrentTankSummary,
                        onNavigateToTab = { index -> navigateToTab(index) },
                        onOpenSpeciesTab = { navigateToTab(AquaTrackDestination.SPECIES) },
                        onOpenWaterLogsTab = { navigateToTab(AquaTrackDestination.WATER_LOGS) },
                        onOpenLogWaterTest = { focusParam ->
                            mainViewModel.requestOpenWaterLogForm(focusParam)
                            navigateToTab(AquaTrackDestination.WATER_LOGS)
                        },
                        onOpenRemindersTab = { navigateToTab(AquaTrackDestination.REMINDERS) },
                        onCompleteReminder = dashboardViewModel::markReminderComplete,
                        onLogWaterChange = dashboardViewModel::logWaterChange,
                        onConsumeSnackbar = dashboardViewModel::consumeSnackbar,
                        onUpdateStockQuantity = { item, qty ->
                            dashboardViewModel.updateStockQuantity(item.stock, qty)
                        },
                        onRemoveStock = dashboardViewModel::removeStock,
                        onDismissWaterChangeBanner = { tier ->
                            uiState.tank?.id?.let { mainViewModel.dismissWaterChangeBannerForTank(it, tier) }
                        },
                        onDismissConflicts = { signatures ->
                            uiState.tank?.id?.let { mainViewModel.dismissConflictsForTank(it, signatures) }
                        },
                        onEditSpeciesClick = { speciesId ->
                            mainViewModel.requestEditSpeciesFromHome(speciesId)
                            navigateToTab(AquaTrackDestination.SPECIES)
                        },
                        scrollToResidentsPending = scrollHomeToResidentsPending,
                        onConsumeScrollToResidents = mainViewModel::consumeScrollHomeToResidents,
                        contentPadding = innerPadding,
                        hardnessUnit = hardnessUnit,
                        waterChangeMethod = waterChangeMethod,
                        soundEnabled = localAlertsEnabled,
                        showSyncSetupPrompt = showSyncSetupPrompt,
                        onDismissSyncSetupPrompt = {
                            syncSetupDismissed = true
                            syncPrefs.setSetupPromptDismissed(true)
                        }
                    )
                }

                AquaTrackDestination.BIOLOAD -> {
                val uiState by bioloadViewModel.uiState.collectAsStateWithLifecycle()
                BioloadScreen(
                    uiState = uiState,
                    tanks = tanks,
                    onSelectTank = mainViewModel::selectTank,
                    onAddTankClick = { showCreateTankDialog = true },
                    onAddFilter = bioloadViewModel::addSandboxFilter,
                    onReplaceFilter = bioloadViewModel::replaceSandboxFilter,
                    onToggleFilter = bioloadViewModel::toggleSandboxFilter,
                    onUpdateFilterStages = bioloadViewModel::updateSandboxFilterStages,
                    onRemoveFilter = bioloadViewModel::removeSandboxFilter,
                    onBuildTankSummary = bioloadViewModel::formatWorkingTankSummary,
                    onAdjustStockQuantity = bioloadViewModel::adjustStockQuantity,
                    onResetSimulatedStock = bioloadViewModel::resetSimulatedStock,
                    onAddSandboxSpecies = bioloadViewModel::addSandboxSpecies,
                    onDismissWaterChangeBanner = { tier ->
                        (uiState.workingTank?.id ?: uiState.savedTank?.id)?.let {
                            mainViewModel.dismissWaterChangeBannerForTank(it, tier)
                        }
                    },
                    computeItemImpactLabel = bioloadViewModel::computeItemImpactLabel,
                    onOpenSpeciesTab = { navigateToTab(AquaTrackDestination.SPECIES) },
                    contentPadding = innerPadding
                )
            }

                AquaTrackDestination.SPECIES -> {
                val uiState by speciesViewModel.uiState.collectAsStateWithLifecycle()
                SpeciesCatalogScreen(
                    uiState = uiState,
                    onSearchQueryChange = speciesViewModel::onSearchQueryChange,
                    onCategorySelected = speciesViewModel::onCategorySelected,
                    onPrefetchMissingPhotos = speciesViewModel::prefetchMissingPhotos,
                    onCancelPrefetch = speciesViewModel::cancelPrefetchMissingPhotos,
                    onOpenSettingsSheet = { activeFullScreenRoute = AquaTrackFullScreenRoute.SETTINGS },
                    onAddToTank = speciesViewModel::addSpeciesToTank,
                    onAddCustomSpecies = speciesViewModel::addCustomSpecies,
                    onFishBaseSpeciesClick = speciesViewModel::openFishBaseEntry,
                    onHobbyVariantClick = speciesViewModel::openHobbyVariantEntry,
                    onRetryFishBasePhotoFetch = speciesViewModel::retryFishBaseDraftPhotoFetch,
                    onSelectFishBasePhotoCandidate = speciesViewModel::selectDraftPhotoCandidate,
                    onSaveFishBaseSpecies = speciesViewModel::saveFishBaseEntry,
                    onDismissFishBaseDraft = speciesViewModel::dismissFishBaseDraft,
                    onPlantSpeciesClick = speciesViewModel::openPlantEntry,
                    onRetryPlantPhotoFetch = speciesViewModel::retryPlantDraftPhotoFetch,
                    onSelectPlantPhotoCandidate = speciesViewModel::selectPlantDraftPhotoCandidate,
                    onSavePlantSpecies = speciesViewModel::savePlantEntry,
                    onDismissPlantDraft = speciesViewModel::dismissPlantDraft,
                    onOpenImportUrlDialog = speciesViewModel::openExternalImportDialog,
                    onImportUrlChange = speciesViewModel::onExternalImportUrlChange,
                    onSubmitImportUrl = speciesViewModel::submitExternalImportUrl,
                    onDismissImportUrlDialog = speciesViewModel::dismissExternalImportDialog,
                    onSaveImportedSpecies = speciesViewModel::saveExternalImportEntry,
                    onDismissImportedDraft = speciesViewModel::dismissExternalImportDraft,
                    onOpenPhotoPicker = speciesViewModel::openPhotoPicker,
                    onRefreshPhotoCandidates = speciesViewModel::refreshPhotoCandidates,
                    onSelectPhotoCandidate = speciesViewModel::selectPhotoCandidate,
                    onImportLocalPhoto = speciesViewModel::importLocalPhoto,
                    onStageLocalPhoto = speciesViewModel::stageLocalPhotoForCrop,
                    onSaveCroppedLocalPhoto = speciesViewModel::saveCroppedLocalPhoto,
                    onImportPhotoFromUrl = speciesViewModel::importPhotoFromUrl,
                    onTogglePhotoVerified = speciesViewModel::togglePhotoVerified,
                    onClearPhoto = speciesViewModel::clearPhoto,
                    onRenameSpecies = speciesViewModel::renameSpecies,
                    onDeleteSpecies = speciesViewModel::deleteSpeciesByIds,
                    onClosePhotoPicker = {
                        speciesViewModel.closePhotoPicker()
                        mainViewModel.cancelPendingEditFlow()
                    },
                    onConsumeSnackbar = speciesViewModel::consumeSnackbar,
                    contentPadding = innerPadding,
                    hardnessUnit = hardnessUnit,
                    pendingEditSpeciesId = pendingEditSpeciesId,
                    onConsumePendingEditSpecies = mainViewModel::consumePendingEditSpecies
                )
            }

                AquaTrackDestination.WATER_LOGS -> {
                val uiState by waterLogsViewModel.uiState.collectAsStateWithLifecycle()
                WaterLogsScreen(
                    uiState = uiState,
                    tanks = tanks,
                    onSelectTank = mainViewModel::selectTank,
                    onAddTankClick = { showCreateTankDialog = true },
                    onAddWaterLog = { ph, tempF, nh3, no2, no3, notes, gh, kh, tds, po4 ->
                        waterLogsViewModel.addWaterLog(
                            ph = ph,
                            tempF = tempF,
                            ammoniaPpm = nh3,
                            nitritePpm = no2,
                            nitratePpm = no3,
                            notes = notes,
                            ghDgh = gh,
                            khDkh = kh,
                            tdsPpm = tds,
                            phosphatePpm = po4
                        )
                    },
                    onUpdateWaterLog = { original, timestampMillis, ph, tempF, nh3, no2, no3, notes, gh, kh, tds, po4 ->
                        waterLogsViewModel.updateWaterLog(
                            original = original,
                            timestampMillis = timestampMillis,
                            ph = ph,
                            tempF = tempF,
                            ammoniaPpm = nh3,
                            nitritePpm = no2,
                            nitratePpm = no3,
                            notes = notes,
                            ghDgh = gh,
                            khDkh = kh,
                            tdsPpm = tds,
                            phosphatePpm = po4
                        )
                    },
                    onDeleteWaterLog = waterLogsViewModel::deleteWaterLog,
                    onAddWaterChange = waterLogsViewModel::addWaterChange,
                    onUpdateWaterChange = waterLogsViewModel::updateWaterChange,
                    onDeleteWaterChange = waterLogsViewModel::deleteWaterChange,
                    onConsumeSnackbar = waterLogsViewModel::consumeSnackbar,
                    contentPadding = innerPadding,
                    hardnessUnit = hardnessUnit,
                    waterChangeMethod = waterChangeMethod,
                    pendingLogRequest = pendingWaterLogRequest,
                    onConsumePendingLogRequest = mainViewModel::consumePendingWaterLogRequest
                )
            }

                AquaTrackDestination.REMINDERS -> {
                val uiState by remindersViewModel.uiState.collectAsStateWithLifecycle()
                NavHost(
                    navController = careNavController,
                    startDestination = CARE_ROUTE_LIST,
                    modifier = Modifier.fillMaxSize()
                ) {
                    composable(CARE_ROUTE_LIST) {
                        RemindersScreen(
                            uiState = uiState,
                            onAddTankClick = { showCreateTankDialog = true },
                            onSetShowAllTanks = remindersViewModel::setShowAllTanks,
                            onSaveReminder = remindersViewModel::saveReminder,
                            onToggleEnabled = remindersViewModel::toggleEnabled,
                            onDeleteReminder = remindersViewModel::deleteReminder,
                            onMarkComplete = remindersViewModel::markComplete,
                            onCompleteWaterChangeReminder = remindersViewModel::completeWaterChangeReminder,
                            getLastWaterChangeAdditives = remindersViewModel::getLastWaterChangeAdditives,
                            onSnoozeReminder = remindersViewModel::snoozeReminder,
                            onUndoCompletion = remindersViewModel::undoCompletion,
                            onStartGuide = { reminder ->
                                careNavController.navigate(
                                    guidedMaintenanceRoute(
                                        reminderId = reminder.id,
                                        tankId = reminder.tankId,
                                        stepIndex = 0
                                    )
                                ) {
                                    launchSingleTop = true
                                }
                            },
                            onOpenSettings = { activeFullScreenRoute = AquaTrackFullScreenRoute.SETTINGS },
                            onDismissCalendarSyncNotice = remindersViewModel::markCalendarSyncNoticeSeen,
                            onConsumeSnackbar = remindersViewModel::consumeSnackbar,
                            contentPadding = innerPadding,
                            waterChangeMethod = waterChangeMethod
                        )
                    }
                    composable(
                        route = CARE_ROUTE_GUIDED_PATTERN,
                        arguments = listOf(
                            navArgument("reminderId") { type = NavType.LongType },
                            navArgument("tankId") { type = NavType.LongType },
                            navArgument("stepIndex") {
                                type = NavType.IntType
                                defaultValue = 0
                            }
                        )
                    ) { backStackEntry ->
                        val gReminderId = backStackEntry.arguments?.getLong("reminderId") ?: 0L
                        val gTankId = backStackEntry.arguments?.getLong("tankId") ?: 0L
                        val gStepIndex = backStackEntry.arguments?.getInt("stepIndex") ?: 0
                        val allReminders by remember(container) {
                            container.repository.observeAllReminders()
                        }.collectAsStateWithLifecycle(initialValue = emptyList())
                        val filtrations by remember(container, gTankId) {
                            container.repository.observeFiltrationsForTank(gTankId)
                        }.collectAsStateWithLifecycle(initialValue = emptyList())
                        val stockItems by remember(container, gTankId) {
                            container.repository.observeStockForTank(gTankId)
                        }.collectAsStateWithLifecycle(initialValue = emptyList())
                        val latestWaterLog by remember(container, gTankId) {
                            container.repository.observeLatestWaterLog(gTankId)
                        }.collectAsStateWithLifecycle(initialValue = null)

                        val reminder = allReminders.firstOrNull { it.id == gReminderId }
                            ?: uiState.reminders.firstOrNull { it.id == gReminderId }
                        val tank = tanks.firstOrNull { it.id == gTankId }
                            ?: uiState.tanks.firstOrNull { it.id == gTankId }

                        GuidedMaintenanceScreen(
                            reminderId = gReminderId,
                            tankId = gTankId,
                            initialStepIndex = gStepIndex,
                            reminder = reminder,
                            tank = tank,
                            filtrations = filtrations,
                            stockItems = stockItems,
                            latestWaterLog = latestWaterLog,
                            isExperiencedKeeper = isExperiencedKeeper,
                            onBack = {
                                if (!careNavController.popBackStack()) {
                                    navigateToTab(AquaTrackDestination.REMINDERS)
                                }
                            },
                            onLaunchWaterTestGuide = { targetTankId ->
                                val waterTestReminderId = allReminders
                                    .firstOrNull { it.tankId == targetTankId && it.type == ReminderType.WATER_TEST }
                                    ?.id ?: 0L
                                careNavController.navigate(
                                    guidedMaintenanceRoute(
                                        reminderId = waterTestReminderId,
                                        tankId = targetTankId,
                                        stepIndex = 0
                                    )
                                ) {
                                    launchSingleTop = true
                                }
                            },
                            onCompleteWaterChange = { targetReminder, resolvedPercent, tankGallons ->
                                guidedWaterChangeLogRequest = Triple(targetReminder, resolvedPercent, tankGallons)
                            },
                            onOpenWaterTestLog = { targetTankId, targetReminder ->
                                if (targetReminder != null) {
                                    GuidedMaintenanceStepStore.clearStep(container.appContext, targetReminder.id)
                                    ReminderNotificationHelper.clearReminderNotification(
                                        container.appContext,
                                        targetReminder.id
                                    )
                                }
                                mainViewModel.selectTank(targetTankId)
                                careNavController.popBackStack(CARE_ROUTE_LIST, inclusive = false)
                                navigateToTab(AquaTrackDestination.WATER_LOGS)
                                mainViewModel.requestOpenWaterLogForm()
                            },
                            contentPadding = innerPadding
                        )
                    }
                }
                }
                }
            }
        }
    }

    if (showCreateTankDialog) {
        TankEditorDialog(
            initialTank = null,
            filterCatalog = bioloadStateForCatalog.filterCatalog,
            onDismiss = { showCreateTankDialog = false },
            onSave = { tank, filtrations, photoDraft ->
                mainViewModel.saveTankWithFiltrations(tank, filtrations, photoDraft)
            }
        )
    }

    tankBeingEdited?.let { editing ->
        TankEditorDialog(
            initialTank = editing,
            initialFiltrations = editTankFiltrations,
            filterCatalog = bioloadStateForCatalog.filterCatalog,
            onDismiss = { tankBeingEdited = null },
            onSave = { tank, filtrations, photoDraft ->
                mainViewModel.saveTankWithFiltrations(tank, filtrations, photoDraft)
            },
            onDelete = { mainViewModel.deleteTank(it) }
        )
    }

    if (activeFullScreenRoute == AquaTrackFullScreenRoute.SETTINGS) {
        val devSyncManager = container.devSyncManager
        val devSyncState = devSyncManager.uiState.collectAsStateWithLifecycle().value
        val remindersUiStateForSettings by remindersViewModel.uiState.collectAsStateWithLifecycle()
        val adminApiClient = remember { AdminTankApiClient() }
        var isAdmin by remember { mutableStateOf(false) }
        val activeAdminServerUrl = devSyncState.serverUrl
        val activeAdminApiKey = devSyncState.apiKey
        LaunchedEffect(activeAdminServerUrl, activeAdminApiKey) {
            isAdmin = adminApiClient.checkIsAdmin(activeAdminServerUrl, activeAdminApiKey)
        }
        BackupAndSettingsSheet(
            state = backupSettingsState,
            updateState = updateState,
            prefetchProgress = prefetchProgress,
            activeTankSummaryProvider = {
                dashboardViewModel.formatCurrentTankSummary()
                    ?: bioloadViewModel.formatWorkingTankSummary()
            },
            onGenerateJson = mainViewModel::generateBackupJson,
            onExportToUri = mainViewModel::exportBackupToUri,
            onImportFromUri = mainViewModel::importBackupFromUri,
            onImportFromJsonText = mainViewModel::importBackupFromJsonText,
            onSelectVolumeUnit = mainViewModel::setVolumeUnit,
            onSelectTemperatureUnit = mainViewModel::setTemperatureUnit,
            onSelectHardnessUnit = mainViewModel::setHardnessUnit,
            onSelectWaterChangeMethod = mainViewModel::setWaterChangeMethod,
            onToggleExperiencedKeeper = mainViewModel::setExperiencedKeeper,
            onSelectWaterChangeNotificationStyle = mainViewModel::setWaterChangeNotificationStyle,
            onSelectWaterTestNotificationStyle = mainViewModel::setWaterTestNotificationStyle,
            onReplayAppTour = {
                activeFullScreenRoute = null
                navigateToTab(AquaTrackDestination.DASHBOARD)
                showSpotlightTour = true
            },
            onToggleAutoPrefetch = mainViewModel::setAutoPrefetchEnabled,
            onStartPrefetchMissingPhotos = mainViewModel::startPrefetchMissingPhotos,
            onCancelPrefetch = mainViewModel::cancelPrefetchMissingPhotos,
            onCheckForUpdates = { container.appUpdateManager.startCheckForUpdates(userInitiated = true) },
            onStartUpdateDownload = { container.appUpdateManager.startDownloadAndInstall() },
            onCancelUpdateDownload = { container.appUpdateManager.cancelDownload() },
            onToggleAutoUpdateCheck = { container.appUpdateManager.setAutoCheckEnabled(it) },
            onToggleIncludePrereleases = { container.appUpdateManager.setIncludePrereleases(it) },
            onOpenReleasesPage = { container.appUpdateManager.openReleasesPage() },
            onViewChangelog = { container.appUpdateManager.openChangelog() },
            buildUnknownSourcesIntent = { container.appUpdateManager.buildManageUnknownSourcesIntent() },
            onUnknownSourcesResult = { container.appUpdateManager.resumePendingInstallIfAllowed() },
            onClearMessages = {
                mainViewModel.clearBackupMessages()
                container.appUpdateManager.clearTransientMessages()
                devSyncManager.clearMessages()
            },
            onDismiss = { activeFullScreenRoute = null },
            devSyncState = devSyncState,
            onDevSyncLocalServerUrlChange = { url ->
                devSyncManager.updateLocalServerUrl(url)
            },
            onDevSyncRemoteServerUrlChange = { url ->
                devSyncManager.updateRemoteServerUrl(url)
            },
            onDevSyncHomeWifiSsidChange = { ssid ->
                devSyncManager.updateHomeWifiSsid(ssid)
            },
            onDevSyncUseCurrentWifiSsid = {
                devSyncManager.useCurrentWifiSsid()
            },
            onDevSyncApiKeyChange = { key ->
                devSyncManager.updateApiKey(key)
            },
            onDevSyncTestConnection = {
                coroutineScope.launch { devSyncManager.testConnection() }
            },
            onDevSyncNow = {
                coroutineScope.launch { devSyncManager.syncNow(silent = false) }
            },
            onDevSyncRestoreFromExport = {
                coroutineScope.launch { devSyncManager.restoreFromExport() }
            },
            calendarSyncState = remindersUiStateForSettings.calendarSync,
            onSetCalendarSyncEnabled = remindersViewModel::setCalendarSyncEnabled,
            onSelectTargetCalendar = remindersViewModel::selectTargetCalendar,
            onRefreshCalendars = remindersViewModel::refreshAvailableCalendars,
            moonlightSwitchUnlocked = moonlightSwitchUnlocked,
            moonlightModeEnabled = moonlightModeEnabled,
            soundEnabled = localAlertsEnabled,
            onUnlockMoonlightSwitch = mainViewModel::unlockMoonlightSwitch,
            onToggleMoonlightMode = mainViewModel::setMoonlightModeEnabled,
            isAdmin = isAdmin,
            onOpenAdminTankExplorer = {
                if (isAdmin) {
                    activeFullScreenRoute = AquaTrackFullScreenRoute.ADMIN_TANK_EXPLORER
                }
            }
        )
    }

    if (activeFullScreenRoute == AquaTrackFullScreenRoute.ADMIN_TANK_EXPLORER) {
        val devSyncState = container.devSyncManager.uiState.collectAsStateWithLifecycle().value
        AdminTankExplorerScreen(
            serverUrl = devSyncState.serverUrl,
            apiKey = devSyncState.apiKey,
            onClose = { activeFullScreenRoute = AquaTrackFullScreenRoute.SETTINGS }
        )
    }

    guidedWaterChangeLogRequest?.let { (targetReminder, resolvedPercent, tankGallons) ->
        val reminderTank = targetReminder?.let { r -> tanks.firstOrNull { it.id == r.tankId } }
        WaterChangeFormBottomSheet(
            tankGallons = tankGallons,
            editingChange = null,
            initialPercent = resolvedPercent,
            initialAdditives = "",
            waterChangeMethod = waterChangeMethod,
            title = "Log Water Change",
            subtitle = if (targetReminder != null) {
                "Completes \"${targetReminder.title}\" • ${reminderTank?.name ?: "Aquarium"}"
            } else {
                "Guided Water Change"
            },
            saveButtonLabel = "Save & Complete",
            onDismiss = { guidedWaterChangeLogRequest = null },
            onSave = { timestamp, percentChanged, gallonsChanged, additives, notes, _ ->
                if (targetReminder != null) {
                    GuidedMaintenanceStepStore.clearStep(container.appContext, targetReminder.id)
                    ReminderNotificationHelper.clearReminderNotification(container.appContext, targetReminder.id)
                    remindersViewModel.completeWaterChangeReminder(
                        reminder = targetReminder,
                        timestamp = timestamp,
                        percentChanged = percentChanged,
                        gallonsChanged = gallonsChanged,
                        additives = additives,
                        notes = notes
                    )
                } else {
                    waterLogsViewModel.addWaterChange(
                        timestamp = timestamp,
                        percentChanged = percentChanged,
                        gallonsChanged = gallonsChanged,
                        additives = additives,
                        notes = notes,
                        resetReminderId = null
                    )
                }
                guidedWaterChangeLogRequest = null
                careNavController.popBackStack(CARE_ROUTE_LIST, inclusive = false)
            }
        )
    }

    whatsNewDialog?.let { state ->
        WhatsNewDialog(
            state = state,
            onDismiss = { container.appUpdateManager.dismissWhatsNew() },
            onRefresh = { container.appUpdateManager.refreshChangelog() }
        )
    }

        } // end CompositionLocalProvider
        } // end else (main app content)

        MoonlightAmbientOverlay(active = isMoonlightActive)

        if (hasCompletedOnboarding || tanks.isNotEmpty()) {
            FishFoodDropOverlay(
                triggerId = foodDropTrigger,
                onFinished = EasterEggEventBus::clearFoodDrop
            )
            MilestoneBubblesOverlay(
                event = bubbleMilestoneEvent,
                onFinished = EasterEggEventBus::clearBubbleEvent
            )

            SpotlightTourOverlay(
                visible = showSpotlightTour,
                registry = spotlightRegistry,
                onStepChanged = { stop ->
                    val targetTab = when (stop.targetId) {
                        SpotlightTargetId.HOME_DASHBOARD,
                        SpotlightTargetId.SETTINGS_ICON -> AquaTrackDestination.DASHBOARD
                        SpotlightTargetId.BIOLOAD_TAB -> AquaTrackDestination.BIOLOAD
                        SpotlightTargetId.SPECIES_TAB -> AquaTrackDestination.SPECIES
                        SpotlightTargetId.WATER_TAB -> AquaTrackDestination.WATER_LOGS
                        SpotlightTargetId.CARE_TAB -> AquaTrackDestination.REMINDERS
                    }
                    val targetIndex = targetTab.ordinal.coerceIn(0, destinations.lastIndex)
                    if (targetIndex != AquaTrackDestination.SPECIES.ordinal &&
                        mainViewModel.returnToHomeAfterEdit.value
                    ) {
                        mainViewModel.cancelPendingEditFlow()
                    }
                    if (pagerState.currentPage != targetIndex || pagerState.isScrollInProgress) {
                        pagerState.animateScrollToPage(targetIndex)
                    }
                },
                onFinishOrSkip = { showSpotlightTour = false }
            )
        }
    } // end root Box
}
