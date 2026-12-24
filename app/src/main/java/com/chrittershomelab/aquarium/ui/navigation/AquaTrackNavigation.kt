package com.chrittershomelab.aquarium.ui.navigation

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.chrittershomelab.aquarium.AppContainer
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.reminders.ReminderNotificationHelper
import com.chrittershomelab.aquarium.BuildConfig
import com.chrittershomelab.aquarium.ui.components.AppUpdateBanner
import com.chrittershomelab.aquarium.ui.components.BackupAndSettingsSheet
import com.chrittershomelab.aquarium.ui.components.TankEditorDialog
import com.chrittershomelab.aquarium.ui.components.WhatsNewDialog
import com.chrittershomelab.aquarium.ui.screens.BioloadScreen
import com.chrittershomelab.aquarium.ui.screens.DashboardScreen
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

@Composable
fun AquaTrackRoot(
    container: AppContainer,
    initialTabKey: String? = null,
    initialTankId: Long? = null,
    openUpdateSettingsOnLaunch: Boolean = false,
    onConsumeOpenUpdateSettings: () -> Unit = {}
) {
    val navController = rememberNavController()
    val mainViewModel: MainViewModel = viewModel(factory = AquaTrackViewModelFactories.mainFactory(container))
    val dashboardViewModel: DashboardViewModel = viewModel(factory = AquaTrackViewModelFactories.dashboardFactory(container))
    val bioloadViewModel: BioloadViewModel = viewModel(factory = AquaTrackViewModelFactories.bioloadFactory(container))
    val speciesViewModel: SpeciesCatalogViewModel = viewModel(factory = AquaTrackViewModelFactories.speciesCatalogFactory(container))
    val waterLogsViewModel: WaterLogsViewModel = viewModel(factory = AquaTrackViewModelFactories.waterLogsFactory(container))
    val remindersViewModel: RemindersViewModel = viewModel(factory = AquaTrackViewModelFactories.remindersFactory(container))

    val tanks by mainViewModel.tanks.collectAsStateWithLifecycle()
    val hardnessUnit by mainViewModel.hardnessUnit.collectAsStateWithLifecycle()
    val backupSettingsState by mainViewModel.backupSettingsState.collectAsStateWithLifecycle()
    val prefetchProgress by mainViewModel.prefetchProgress.collectAsStateWithLifecycle()
    val pendingEditSpeciesId by mainViewModel.pendingEditSpeciesId.collectAsStateWithLifecycle()
    val scrollHomeToResidentsPending by mainViewModel.scrollHomeToResidentsPending.collectAsStateWithLifecycle()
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
    var showSettingsSheet by remember { mutableStateOf(false) }

    LaunchedEffect(tankBeingEdited) {
        val editing = tankBeingEdited
        editTankFiltrations = if (editing != null) {
            mainViewModel.getFiltrationsForTank(editing.id)
        } else {
            emptyList()
        }
    }

    LaunchedEffect(showSettingsSheet) {
        if (showSettingsSheet) {
            mainViewModel.refreshBackupHealthReport()
        }
    }

    fun navigateToTab(destination: AquaTrackDestination) {
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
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

    LaunchedEffect(initialTabKey, initialTankId) {
        if (initialTankId != null && initialTankId > 0L) {
            mainViewModel.selectTank(initialTankId)
        }
        if (initialTabKey == ReminderNotificationHelper.TAB_REMINDERS) {
            navigateToTab(AquaTrackDestination.REMINDERS)
        }
    }

    LaunchedEffect(openUpdateSettingsOnLaunch) {
        if (openUpdateSettingsOnLaunch) {
            showSettingsSheet = true
            onConsumeOpenUpdateSettings()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: AquaTrackDestination.DASHBOARD.route

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                AquaTrackDestination.entries.forEach { destination ->
                    val selected = currentRoute == destination.route
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            if (destination != AquaTrackDestination.SPECIES &&
                                mainViewModel.returnToHomeAfterEdit.value
                            ) {
                                mainViewModel.cancelPendingEditFlow()
                            }
                            navigateToTab(destination)
                        },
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
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(rawInnerPadding)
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
            NavHost(
                navController = navController,
                startDestination = AquaTrackDestination.DASHBOARD.route,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .then(
                        if (bannerVisible) Modifier.consumeWindowInsets(WindowInsets.statusBars)
                        else Modifier
                    )
            ) {
            composable(AquaTrackDestination.DASHBOARD.route) {
                val uiState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
                DashboardScreen(
                    uiState = uiState,
                    tanks = tanks,
                    onSelectTank = mainViewModel::selectTank,
                    onAddTankClick = { showCreateTankDialog = true },
                    onEditTankClick = { tankBeingEdited = it },
                    onOpenSettingsSheet = { showSettingsSheet = true },
                    onBuildTankSummary = dashboardViewModel::formatCurrentTankSummary,
                    onOpenSpeciesTab = { navigateToTab(AquaTrackDestination.SPECIES) },
                    onOpenWaterLogsTab = { navigateToTab(AquaTrackDestination.WATER_LOGS) },
                    onOpenRemindersTab = { navigateToTab(AquaTrackDestination.REMINDERS) },
                    onCompleteReminder = dashboardViewModel::markReminderComplete,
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
                    hardnessUnit = hardnessUnit
                )
            }

            composable(AquaTrackDestination.BIOLOAD.route) {
                val uiState by bioloadViewModel.uiState.collectAsStateWithLifecycle()
                BioloadScreen(
                    uiState = uiState,
                    tanks = tanks,
                    onSelectTank = mainViewModel::selectTank,
                    onAddTankClick = { showCreateTankDialog = true },
                    onEditTankClick = { tankBeingEdited = it },
                    onSelectSizePreset = bioloadViewModel::selectSizePreset,
                    onUpdateDimensions = bioloadViewModel::updateTankParameters,
                    onTogglePlanted = bioloadViewModel::togglePlanted,
                    onToggleCo2 = bioloadViewModel::toggleCo2,
                    onToggleWalstadMethod = bioloadViewModel::toggleWalstadMethod,
                    onAddFilter = bioloadViewModel::addSandboxFilter,
                    onReplaceFilter = bioloadViewModel::replaceSandboxFilter,
                    onToggleFilter = bioloadViewModel::toggleSandboxFilter,
                    onUpdateFilterStages = bioloadViewModel::updateSandboxFilterStages,
                    onRemoveFilter = bioloadViewModel::removeSandboxFilter,
                    onBuildTankSummary = bioloadViewModel::formatWorkingTankSummary,
                    onAdjustStockQuantity = bioloadViewModel::adjustStockQuantity,
                    onAddSandboxSpecies = bioloadViewModel::addSandboxSpecies,
                    onDismissWaterChangeBanner = { tier ->
                        (uiState.workingTank?.id ?: uiState.savedTank?.id)?.let {
                            mainViewModel.dismissWaterChangeBannerForTank(it, tier)
                        }
                    },
                    computeItemImpactLabel = bioloadViewModel::computeItemImpactLabel,
                    contentPadding = innerPadding
                )
            }

            composable(AquaTrackDestination.SPECIES.route) {
                val uiState by speciesViewModel.uiState.collectAsStateWithLifecycle()
                SpeciesCatalogScreen(
                    uiState = uiState,
                    onSearchQueryChange = speciesViewModel::onSearchQueryChange,
                    onCategorySelected = speciesViewModel::onCategorySelected,
                    onPrefetchMissingPhotos = speciesViewModel::prefetchMissingPhotos,
                    onCancelPrefetch = speciesViewModel::cancelPrefetchMissingPhotos,
                    onOpenSettingsSheet = { showSettingsSheet = true },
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

            composable(AquaTrackDestination.WATER_LOGS.route) {
                val uiState by waterLogsViewModel.uiState.collectAsStateWithLifecycle()
                WaterLogsScreen(
                    uiState = uiState,
                    tanks = tanks,
                    onSelectTank = mainViewModel::selectTank,
                    onAddTankClick = { showCreateTankDialog = true },
                    onEditTankClick = { tankBeingEdited = it },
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
                    onConsumeSnackbar = waterLogsViewModel::consumeSnackbar,
                    contentPadding = innerPadding,
                    hardnessUnit = hardnessUnit
                )
            }

            composable(AquaTrackDestination.REMINDERS.route) {
                val uiState by remindersViewModel.uiState.collectAsStateWithLifecycle()
                RemindersScreen(
                    uiState = uiState,
                    onSelectTank = mainViewModel::selectTank,
                    onAddTankClick = { showCreateTankDialog = true },
                    onEditTankClick = { tankBeingEdited = it },
                    onSetShowAllTanks = remindersViewModel::setShowAllTanks,
                    onSaveReminder = remindersViewModel::saveReminder,
                    onToggleEnabled = remindersViewModel::toggleEnabled,
                    onDeleteReminder = remindersViewModel::deleteReminder,
                    onMarkComplete = remindersViewModel::markComplete,
                    onSnoozeReminder = remindersViewModel::snoozeReminder,
                    onUndoCompletion = remindersViewModel::undoCompletion,
                    onSetCalendarSyncEnabled = remindersViewModel::setCalendarSyncEnabled,
                    onSelectTargetCalendar = remindersViewModel::selectTargetCalendar,
                    onRefreshCalendars = remindersViewModel::refreshAvailableCalendars,
                    onConsumeSnackbar = remindersViewModel::consumeSnackbar,
                    contentPadding = innerPadding
                )
            }
        }
        }
    }

    val bioloadStateForCatalog by bioloadViewModel.uiState.collectAsStateWithLifecycle()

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

    if (showSettingsSheet) {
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
            onSelectHardnessUnit = mainViewModel::setHardnessUnit,
            onToggleExperiencedKeeper = mainViewModel::setExperiencedKeeper,
            onToggleAutoPrefetch = mainViewModel::setAutoPrefetchEnabled,
            onStartPrefetchMissingPhotos = mainViewModel::startPrefetchMissingPhotos,
            onCancelPrefetch = mainViewModel::cancelPrefetchMissingPhotos,
            onCheckForUpdates = { container.appUpdateManager.startCheckForUpdates(userInitiated = true) },
            onStartUpdateDownload = { container.appUpdateManager.startDownloadAndInstall() },
            onCancelUpdateDownload = { container.appUpdateManager.cancelDownload() },
            onToggleAutoUpdateCheck = { container.appUpdateManager.setAutoCheckEnabled(it) },
            onToggleIncludePrereleases = { container.appUpdateManager.setIncludePrereleases(it) },
            onOpenReleasesPage = { container.appUpdateManager.openReleasesPage() },
            buildUnknownSourcesIntent = { container.appUpdateManager.buildManageUnknownSourcesIntent() },
            onUnknownSourcesResult = { container.appUpdateManager.resumePendingInstallIfAllowed() },
            onClearMessages = {
                mainViewModel.clearBackupMessages()
                container.appUpdateManager.clearTransientMessages()
            },
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (!BuildConfig.DEBUG) {
        whatsNewDialog?.let { state ->
            WhatsNewDialog(
                state = state,
                onDismiss = { container.appUpdateManager.dismissWhatsNew() }
            )
        }
    }
}
