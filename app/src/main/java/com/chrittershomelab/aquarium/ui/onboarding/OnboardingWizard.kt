package com.chrittershomelab.aquarium.ui.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.chrittershomelab.aquarium.data.local.TankPhotoEditDraft
import com.chrittershomelab.aquarium.data.local.TankPhotoStorage
import com.chrittershomelab.aquarium.data.local.TankPhotoTransform
import com.chrittershomelab.aquarium.data.local.TankPhotoTransformMath
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.domain.HardnessUnit
import com.chrittershomelab.aquarium.domain.TemperatureUnit
import com.chrittershomelab.aquarium.domain.VolumeUnit
import com.chrittershomelab.aquarium.domain.WaterChangeMethod
import com.chrittershomelab.aquarium.domain.model.FilterCatalogItem
import com.chrittershomelab.aquarium.domain.model.FilterMediaRating
import com.chrittershomelab.aquarium.domain.model.FilterType
import com.chrittershomelab.aquarium.domain.model.TankSizePreset
import com.chrittershomelab.aquarium.domain.model.TankStage
import com.chrittershomelab.aquarium.domain.model.WaterType
import com.chrittershomelab.aquarium.domain.model.normalizeTankPlantFlags
import com.chrittershomelab.aquarium.data.sync.DevSyncUiState
import com.chrittershomelab.aquarium.reminders.CalendarSyncManager
import com.chrittershomelab.aquarium.ui.components.AquaBottomScrollScrim
import com.chrittershomelab.aquarium.ui.components.AquaScrollDownIndicator
import com.chrittershomelab.aquarium.ui.components.DevSyncServerSettingsFields
import com.chrittershomelab.aquarium.ui.components.FilterPickerDialog
import com.chrittershomelab.aquarium.ui.components.FilterPickerTab
import com.chrittershomelab.aquarium.ui.components.FilterSummaryCard
import com.chrittershomelab.aquarium.ui.components.TankFormFields
import com.chrittershomelab.aquarium.ui.components.TankPhotoAdjustDialog
import com.chrittershomelab.aquarium.ui.components.TankStageSelector
import com.chrittershomelab.aquarium.ui.components.aquaVerticalScrollbar
import com.chrittershomelab.aquarium.ui.components.computeSyncedGallonsText
import com.chrittershomelab.aquarium.ui.theme.AquaPrimary
import com.chrittershomelab.aquarium.ui.theme.AquaPrimaryContainer
import com.chrittershomelab.aquarium.ui.theme.AquaTrackThemeTokens
import com.chrittershomelab.aquarium.ui.theme.OceanAbyss
import com.chrittershomelab.aquarium.ui.theme.OceanSlate
import com.chrittershomelab.aquarium.ui.theme.OnAquaPrimary
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val ONBOARDING_FILTER_TYPES = listOf(
    FilterType.CANISTER,
    FilterType.HOB,
    FilterType.SPONGE,
    FilterType.SUMP,
    FilterType.UNDERGRAVEL
)

enum class Co2ChoiceOption(val label: String, val description: String) {
    NOT_INJECTED("Not injected", "Low-tech / natural balance"),
    LIQUID_CARBON("Liquid carbon", "Daily liquid carbon supplement"),
    PRESSURIZED("Pressurized CO₂", "Injected pressurized CO₂ system")
}

data class OnboardingResult(
    val tank: TankEntity?,
    val filtrations: List<TankFiltrationEntity>,
    val photoDraft: TankPhotoEditDraft? = null,
    val startTour: Boolean
)

private enum class OnboardingStep(val displayIndex: Int) {
    USER_TYPE(0),
    RESTORE(1),
    PREFERENCES(1),
    FIRST_TANK(2),
    HARDWARE(3),
    NOTIFICATIONS(4)
}

/**
 * Full-screen 5-step first-launch setup wizard with an initial New vs. Returning User gate.
 * No demo or placeholder tanks are created; users either restore existing data or configure
 * their preferences and first tank.
 */
@Composable
fun OnboardingWizard(
    initialVolumeUnit: VolumeUnit,
    initialTemperatureUnit: TemperatureUnit,
    initialHardnessUnit: HardnessUnit,
    initialWaterChangeMethod: WaterChangeMethod = WaterChangeMethod.BUCKETS,
    initialExperiencedKeeper: Boolean,
    initialLocalAlertsEnabled: Boolean,
    initialCalendarSyncEnabled: Boolean = false,
    filterCatalog: List<FilterCatalogItem>,
    onSelectVolumeUnit: (VolumeUnit) -> Unit,
    onSelectTemperatureUnit: (TemperatureUnit) -> Unit,
    onSelectHardnessUnit: (HardnessUnit) -> Unit,
    onSelectWaterChangeMethod: (WaterChangeMethod) -> Unit = {},
    onToggleExperiencedKeeper: (Boolean) -> Unit,
    onToggleLocalAlerts: (Boolean) -> Unit,
    onToggleCalendarSync: (Boolean) -> Unit = {},
    devSyncState: DevSyncUiState? = null,
    onDevSyncLocalServerUrlChange: (String) -> Unit = {},
    onDevSyncRemoteServerUrlChange: (String) -> Unit = {},
    onDevSyncHomeWifiSsidChange: (String) -> Unit = {},
    onDevSyncUseCurrentWifiSsid: () -> String? = { null },
    onDevSyncApiKeyChange: (String) -> Unit = {},
    onDevSyncTestConnection: () -> Unit = {},
    onDevSyncRestoreFromExport: suspend () -> Result<Int> = { Result.failure(IllegalStateException("Sync unavailable")) },
    isImportingJson: Boolean = false,
    jsonImportError: String? = null,
    onClearJsonImportError: () -> Unit = {},
    onImportJsonUri: (Uri, (Result<Unit>) -> Unit) -> Unit = { _, cb -> cb(Result.failure(IllegalStateException("Import unavailable"))) },
    onRestoredAndFinish: () -> Unit = {},
    onFinish: (OnboardingResult) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentStep by remember { mutableStateOf(OnboardingStep.USER_TYPE) }
    var isNewUserSelection by remember { mutableStateOf(true) }
    val totalSteps = 5
    var restoreErrorMessage by remember { mutableStateOf<String?>(null) }

    val jsonPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        restoreErrorMessage = null
        onClearJsonImportError()
        onImportJsonUri(uri) { result ->
            result.fold(
                onSuccess = {
                    onRestoredAndFinish()
                },
                onFailure = { err ->
                    restoreErrorMessage = err.localizedMessage ?: "Invalid AquaTrack backup JSON file."
                }
            )
        }
    }

    // Step 1: Preferences
    var isExperienced by remember { mutableStateOf(initialExperiencedKeeper) }
    var volumeUnit by remember { mutableStateOf(initialVolumeUnit) }
    var temperatureUnit by remember { mutableStateOf(initialTemperatureUnit) }
    var hardnessUnit by remember { mutableStateOf(initialHardnessUnit) }
    var waterChangeMethod by remember { mutableStateOf(initialWaterChangeMethod) }

    // Step 2: First Tank (shared TankFormFields state matching homepage TankEditorDialog)
    val defaultPreset = TankSizePreset.GALLON_20_LONG
    var tankName by remember { mutableStateOf("") }
    var waterType by remember { mutableStateOf(WaterType.FRESHWATER) }
    var isPlanted by remember { mutableStateOf(false) }
    var selectedPreset by remember { mutableStateOf(defaultPreset) }
    var lengthText by remember { mutableStateOf((defaultPreset.lengthIn ?: 30.0).toString()) }
    var widthText by remember { mutableStateOf((defaultPreset.widthIn ?: 12.0).toString()) }
    var heightText by remember { mutableStateOf((defaultPreset.heightIn ?: 12.0).toString()) }
    var gallonsText by remember { mutableStateOf((defaultPreset.gallons ?: 20.0).toString()) }
    var showDimensionsEditor by remember { mutableStateOf(false) }
    var tankStage by remember { mutableStateOf(TankStage.PLANNING) }
    var tankNameError by remember { mutableStateOf<String?>(null) }
    var lengthError by remember { mutableStateOf(false) }
    var widthError by remember { mutableStateOf(false) }
    var heightError by remember { mutableStateOf(false) }
    var gallonsError by remember { mutableStateOf(false) }
    var photoErrorText by remember { mutableStateOf<String?>(null) }

    // Step 2: Photo state (same TankPhotoStorage staging pipeline as TankEditorDialog)
    val stagingKeyBase = remember {
        "onboarding_${UUID.randomUUID().toString().take(8)}"
    }
    var photoDraft by remember { mutableStateOf(TankPhotoEditDraft()) }
    var isImportingPhoto by remember { mutableStateOf(false) }
    var showPhotoAdjustDialog by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isImportingPhoto = true
        photoErrorText = null
        scope.launch {
            val newSourceKey = "${stagingKeyBase}_${System.currentTimeMillis()}"
            val importedSource = TankPhotoStorage.importSourcePhoto(
                context = context,
                sourceUri = uri,
                key = newSourceKey
            )
            if (importedSource == null) {
                isImportingPhoto = false
                photoErrorText = "Could not decode the selected image. Try another photo."
                return@launch
            }
            val initialAspect = TankPhotoTransformMath.defaultAspectForImage(
                TankPhotoStorage.readImageAspectRatio(importedSource)
            )
            val bakedDisplay = TankPhotoStorage.bakeDisplayPhoto(
                context = context,
                sourceFile = importedSource,
                outputKey = newSourceKey,
                transform = TankPhotoTransform(),
                aspectRatio = initialAspect
            )
            val previousDraft = photoDraft
            if (previousDraft.pendingSourceKey != null || previousDraft.pendingDisplayKey != null) {
                TankPhotoStorage.discardPendingEdit(context, previousDraft)
            }
            photoDraft = TankPhotoEditDraft(
                photoFileName = bakedDisplay?.name,
                panX = 0f,
                panY = 0f,
                zoom = 1f,
                rotationDeg = 0f,
                photoUpdatedAt = System.currentTimeMillis(),
                pendingSourceKey = newSourceKey,
                pendingDisplayKey = bakedDisplay?.let { newSourceKey },
                removed = false
            )
            isImportingPhoto = false
            showPhotoAdjustDialog = true
        }
    }

    val currentDisplayFile: File? = remember(photoDraft) {
        if (photoDraft.removed) {
            null
        } else {
            TankPhotoStorage.resolveDisplayFile(context, photoDraft.photoFileName)
        }
    }
    val currentSourceFile: File? = remember(photoDraft) {
        if (photoDraft.removed) {
            null
        } else {
            TankPhotoStorage.resolveSourceFile(
                context = context,
                tankId = 0L,
                pendingSourceKey = photoDraft.pendingSourceKey
            )
        }
    }

    // Step 3: Optional Hardware Boost
    var selectedFilter by remember { mutableStateOf<TankFiltrationEntity?>(null) }
    var showFilterPickerDialog by remember { mutableStateOf(false) }
    var filterPickerInitialTab by remember { mutableStateOf(FilterPickerTab.CATALOG) }
    var filterPickerTypeFilter by remember { mutableStateOf<FilterType?>(null) }
    var co2Choice by remember { mutableStateOf(Co2ChoiceOption.NOT_INJECTED) }
    var lightHours by remember { mutableFloatStateOf(8f) }
    var hardwareSkipped by remember { mutableStateOf(false) }

    // Step 4: Just-in-Time Notifications & Calendar Sync
    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }
    var localAlertsEnabled by remember { mutableStateOf(initialLocalAlertsEnabled && hasNotificationPermission) }
    var notificationPermissionDenied by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
        notificationPermissionDenied = !granted
        if (granted) {
            localAlertsEnabled = true
            onToggleLocalAlerts(true)
        } else {
            localAlertsEnabled = false
            onToggleLocalAlerts(false)
        }
    }

    var hasCalendarPermission by remember {
        mutableStateOf(CalendarSyncManager.hasCalendarPermissions(context))
    }
    var calendarSyncEnabled by remember {
        mutableStateOf(initialCalendarSyncEnabled && hasCalendarPermission)
    }
    var calendarPermissionDenied by remember { mutableStateOf(false) }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = CalendarSyncManager.REQUIRED_PERMISSIONS.all { results[it] == true }
        hasCalendarPermission = granted
        calendarPermissionDenied = !granted
        if (granted) {
            calendarSyncEnabled = true
            onToggleCalendarSync(true)
        } else {
            calendarSyncEnabled = false
            onToggleCalendarSync(false)
        }
    }

    fun syncGallonsIfNeeded(lStr: String, wStr: String, hStr: String, preset: TankSizePreset) {
        computeSyncedGallonsText(lStr, wStr, hStr, preset)?.let { gallonsText = it }
    }

    fun buildOnboardingTankAndFiltrations(): Pair<TankEntity?, List<TankFiltrationEntity>> {
        val trimmedName = tankName.trim()
        val l = lengthText.toDoubleOrNull()
        val w = widthText.toDoubleOrNull()
        val h = heightText.toDoubleOrNull()
        val g = gallonsText.toDoubleOrNull()
        if (trimmedName.isEmpty() ||
            l == null || l <= 0.0 ||
            w == null || w <= 0.0 ||
            h == null || h <= 0.0 ||
            g == null || g <= 0.0
        ) {
            return null to emptyList()
        }

        val isFreshwater = waterType == WaterType.FRESHWATER
        val effectiveIsPlanted = isFreshwater && isPlanted
        val hasCo2 = effectiveIsPlanted && !hardwareSkipped && co2Choice == Co2ChoiceOption.PRESSURIZED
        val normalizedFlags = normalizeTankPlantFlags(
            waterType = waterType,
            isPlanted = effectiveIsPlanted,
            hasCo2 = hasCo2,
            isWalstadMethod = false,
            lightHoursPerDay = if (hardwareSkipped) 8f else lightHours
        )

        val notesParts = buildList {
            if (effectiveIsPlanted && !hardwareSkipped && co2Choice == Co2ChoiceOption.LIQUID_CARBON) {
                add("CO₂: Liquid carbon dosing")
            }
        }

        val tank = TankEntity(
            name = trimmedName,
            lengthIn = l,
            widthIn = w,
            heightIn = h,
            gallons = g,
            hasCo2 = normalizedFlags.hasCo2,
            waterType = normalizedFlags.waterType,
            notes = notesParts.joinToString("\n"),
            sizePreset = selectedPreset.name,
            isPlanted = normalizedFlags.isPlanted,
            lightHoursPerDay = normalizedFlags.lightHoursPerDay,
            tankStage = tankStage,
            cyclingStartedAt = if (tankStage == TankStage.CYCLING) System.currentTimeMillis() else null
        )

        val filtrations = if (hardwareSkipped) {
            emptyList()
        } else {
            listOfNotNull(selectedFilter?.copy(tankId = 0L, enabled = true))
        }
        return tank to filtrations
    }

    fun finishFlow(startTour: Boolean) {
        val (tank, filtrations) = buildOnboardingTankAndFiltrations()
        val draftToCommit = photoDraft.takeIf {
            it.pendingSourceKey != null || it.pendingDisplayKey != null
        }
        onFinish(
            OnboardingResult(
                tank = tank,
                filtrations = filtrations,
                photoDraft = draftToCommit,
                startTour = startTour
            )
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = OceanAbyss
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Top bar with progress indicator
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(AquaPrimaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WaterDrop,
                                contentDescription = null,
                                tint = AquaPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = "AquaTrack Setup",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "Step ${currentStep.displayIndex + 1} of $totalSteps",
                        style = MaterialTheme.typography.labelLarge,
                        color = AquaPrimary
                    )
                }
                LinearProgressIndicator(
                    progress = { (currentStep.displayIndex + 1).toFloat() / totalSteps.toFloat() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = AquaPrimary,
                    trackColor = OceanSlate,
                    strokeCap = StrokeCap.Round
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            // Animated step content
            AnimatedContent(
                targetState = currentStep,
                transitionSpec = {
                    if (targetState.ordinal > initialState.ordinal) {
                        (slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(240))) togetherWith
                            (slideOutHorizontally(tween(200)) { -it / 4 } + fadeOut(tween(180)))
                    } else {
                        (slideInHorizontally(tween(240)) { -it / 3 } + fadeIn(tween(240))) togetherWith
                            (slideOutHorizontally(tween(200)) { it / 4 } + fadeOut(tween(180)))
                    }
                },
                label = "OnboardingStepTransition",
                modifier = Modifier.weight(1f)
            ) { step ->
                when (step) {
                    OnboardingStep.USER_TYPE -> StepUserTypeChoice(
                        isNewUser = isNewUserSelection,
                        onSelectNewUser = { isNewUserSelection = true },
                        onSelectReturningUser = { isNewUserSelection = false }
                    )

                    OnboardingStep.RESTORE -> StepReturningUserRestore(
                        devSyncState = devSyncState,
                        isImportingJson = isImportingJson,
                        jsonErrorMessage = restoreErrorMessage ?: jsonImportError,
                        onLocalServerUrlChange = {
                            restoreErrorMessage = null
                            onDevSyncLocalServerUrlChange(it)
                        },
                        onRemoteServerUrlChange = {
                            restoreErrorMessage = null
                            onDevSyncRemoteServerUrlChange(it)
                        },
                        onHomeWifiSsidChange = onDevSyncHomeWifiSsidChange,
                        onUseCurrentWifiSsid = onDevSyncUseCurrentWifiSsid,
                        onApiKeyChange = {
                            restoreErrorMessage = null
                            onDevSyncApiKeyChange(it)
                        },
                        onTestConnection = onDevSyncTestConnection,
                        onRestoreFromServer = {
                            restoreErrorMessage = null
                            scope.launch {
                                val result = onDevSyncRestoreFromExport()
                                result.fold(
                                    onSuccess = {
                                        onRestoredAndFinish()
                                    },
                                    onFailure = { err ->
                                        restoreErrorMessage = err.localizedMessage
                                            ?: "Could not restore from server. Check your address and API key."
                                    }
                                )
                            }
                        },
                        onPickJsonBackup = {
                            restoreErrorMessage = null
                            onClearJsonImportError()
                            jsonPickerLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        onStartNormalSetup = {
                            restoreErrorMessage = null
                            onClearJsonImportError()
                            currentStep = OnboardingStep.PREFERENCES
                        }
                    )

                    OnboardingStep.PREFERENCES -> StepWelcomeAndPreferences(
                        isExperienced = isExperienced,
                        volumeUnit = volumeUnit,
                        temperatureUnit = temperatureUnit,
                        hardnessUnit = hardnessUnit,
                        waterChangeMethod = waterChangeMethod,
                        onSelectExperienced = {
                            isExperienced = it
                            onToggleExperiencedKeeper(it)
                        },
                        onSelectVolumeUnit = { unit ->
                            volumeUnit = unit
                            onSelectVolumeUnit(unit)
                        },
                        onSelectTemperatureUnit = { unit ->
                            temperatureUnit = unit
                            onSelectTemperatureUnit(unit)
                        },
                        onSelectHardnessUnit = { unit ->
                            hardnessUnit = unit
                            onSelectHardnessUnit(unit)
                        },
                        onSelectWaterChangeMethod = { method ->
                            waterChangeMethod = method
                            onSelectWaterChangeMethod(method)
                        }
                    )

                    OnboardingStep.FIRST_TANK -> StepFirstTank(
                        currentDisplayFile = currentDisplayFile,
                        currentSourceFile = currentSourceFile,
                        photoUpdatedAt = photoDraft.photoUpdatedAt,
                        isImportingPhoto = isImportingPhoto,
                        photoErrorText = photoErrorText,
                        onPickPhotoClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onAdjustPhotoClick = { showPhotoAdjustDialog = true },
                        onRemovePhotoClick = {
                            val prev = photoDraft
                            if (prev.pendingSourceKey != null || prev.pendingDisplayKey != null) {
                                scope.launch {
                                    TankPhotoStorage.discardPendingEdit(context, prev)
                                }
                            }
                            photoDraft = TankPhotoEditDraft(
                                photoFileName = null,
                                removed = true
                            )
                        },
                        tankName = tankName,
                        tankNameError = tankNameError,
                        waterType = waterType,
                        isPlanted = isPlanted,
                        selectedPreset = selectedPreset,
                        lengthText = lengthText,
                        widthText = widthText,
                        heightText = heightText,
                        gallonsText = gallonsText,
                        showDimensionsEditor = showDimensionsEditor,
                        lengthError = lengthError,
                        widthError = widthError,
                        heightError = heightError,
                        gallonsError = gallonsError,
                        tankStage = tankStage,
                        onTankNameChange = {
                            tankName = it
                            if (tankNameError != null && it.isNotBlank()) {
                                tankNameError = null
                            }
                        },
                        onWaterTypeChange = { option ->
                            waterType = option
                            if (option != WaterType.FRESHWATER) {
                                isPlanted = false
                                co2Choice = Co2ChoiceOption.NOT_INJECTED
                            }
                        },
                        onIsPlantedChange = { checked ->
                            isPlanted = checked
                            if (checked) {
                                if (lightHours <= 0f) {
                                    lightHours = 8f
                                }
                            } else {
                                co2Choice = Co2ChoiceOption.NOT_INJECTED
                            }
                        },
                        onSelectPreset = { preset ->
                            if (!preset.isCustom &&
                                preset.lengthIn != null &&
                                preset.widthIn != null &&
                                preset.heightIn != null &&
                                preset.gallons != null
                            ) {
                                selectedPreset = preset
                                lengthText = preset.lengthIn.toString()
                                widthText = preset.widthIn.toString()
                                heightText = preset.heightIn.toString()
                                gallonsText = preset.gallons.toString()
                                lengthError = false
                                widthError = false
                                heightError = false
                                gallonsError = false
                                showDimensionsEditor = false
                            } else {
                                if (!selectedPreset.isCustom) {
                                    selectedPreset = TankSizePreset.CUSTOM
                                }
                                showDimensionsEditor = true
                            }
                        },
                        onToggleDimensionsEditor = { showDimensionsEditor = !showDimensionsEditor },
                        onLengthChange = {
                            lengthText = it
                            lengthError = false
                            val nextPreset = if (selectedPreset.isVolumeOverride) {
                                TankSizePreset.RIMLESS_OVERRIDE
                            } else {
                                TankSizePreset.CUSTOM
                            }
                            selectedPreset = nextPreset
                            syncGallonsIfNeeded(it, widthText, heightText, nextPreset)
                            if ((gallonsText.toDoubleOrNull() ?: 0.0) > 0.0) {
                                gallonsError = false
                            }
                        },
                        onWidthChange = {
                            widthText = it
                            widthError = false
                            val nextPreset = if (selectedPreset.isVolumeOverride) {
                                TankSizePreset.RIMLESS_OVERRIDE
                            } else {
                                TankSizePreset.CUSTOM
                            }
                            selectedPreset = nextPreset
                            syncGallonsIfNeeded(lengthText, it, heightText, nextPreset)
                            if ((gallonsText.toDoubleOrNull() ?: 0.0) > 0.0) {
                                gallonsError = false
                            }
                        },
                        onHeightChange = {
                            heightText = it
                            heightError = false
                            val nextPreset = if (selectedPreset.isVolumeOverride) {
                                TankSizePreset.RIMLESS_OVERRIDE
                            } else {
                                TankSizePreset.CUSTOM
                            }
                            selectedPreset = nextPreset
                            syncGallonsIfNeeded(lengthText, widthText, it, nextPreset)
                            if ((gallonsText.toDoubleOrNull() ?: 0.0) > 0.0) {
                                gallonsError = false
                            }
                        },
                        onGallonsChange = {
                            gallonsText = it
                            gallonsError = false
                            selectedPreset = TankSizePreset.RIMLESS_OVERRIDE
                        },
                        onCalcVolClick = {
                            val l = lengthText.toDoubleOrNull() ?: 0.0
                            val w = widthText.toDoubleOrNull() ?: 0.0
                            val h = heightText.toDoubleOrNull() ?: 0.0
                            if (l > 0 && w > 0 && h > 0) {
                                gallonsText = TankSizePreset.calculateGallons(l, w, h).toString()
                                selectedPreset = TankSizePreset.CUSTOM
                                gallonsError = false
                            }
                        },
                        onStageChange = { tankStage = it }
                    )

                    OnboardingStep.HARDWARE -> StepHardwareBoost(
                        waterType = waterType,
                        isPlanted = isPlanted,
                        selectedFilter = selectedFilter,
                        filterCatalog = filterCatalog,
                        co2Choice = co2Choice,
                        lightHours = lightHours,
                        onSelectNoFilter = {
                            hardwareSkipped = false
                            selectedFilter = null
                        },
                        onOpenFilterPicker = { tab, typeFilter ->
                            hardwareSkipped = false
                            filterPickerInitialTab = tab
                            filterPickerTypeFilter = typeFilter
                            showFilterPickerDialog = true
                        },
                        onCo2ChoiceChange = {
                            hardwareSkipped = false
                            co2Choice = it
                        },
                        onLightHoursChange = {
                            hardwareSkipped = false
                            lightHours = it
                        },
                        onSkipForNow = {
                            hardwareSkipped = true
                            currentStep = OnboardingStep.NOTIFICATIONS
                        }
                    )

                    else -> StepNotificationsAndReady(
                        localAlertsEnabled = localAlertsEnabled,
                        hasNotificationPermission = hasNotificationPermission,
                        notificationPermissionDenied = notificationPermissionDenied,
                        onToggleLocalAlerts = { enabled ->
                            if (enabled) {
                                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || hasNotificationPermission) {
                                    hasNotificationPermission = true
                                    notificationPermissionDenied = false
                                    localAlertsEnabled = true
                                    onToggleLocalAlerts(true)
                                } else {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            } else {
                                localAlertsEnabled = false
                                onToggleLocalAlerts(false)
                            }
                        },
                        calendarSyncEnabled = calendarSyncEnabled,
                        hasCalendarPermission = hasCalendarPermission,
                        calendarPermissionDenied = calendarPermissionDenied,
                        onToggleCalendarSync = { enabled ->
                            if (enabled) {
                                if (hasCalendarPermission) {
                                    calendarPermissionDenied = false
                                    calendarSyncEnabled = true
                                    onToggleCalendarSync(true)
                                } else {
                                    calendarPermissionLauncher.launch(CalendarSyncManager.REQUIRED_PERMISSIONS)
                                }
                            } else {
                                calendarSyncEnabled = false
                                onToggleCalendarSync(false)
                            }
                        },
                        onSkipStep = { finishFlow(startTour = false) }
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            // Footer navigation buttons
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(OceanAbyss)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (currentStep == OnboardingStep.NOTIFICATIONS) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { currentStep = OnboardingStep.HARDWARE }
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Back")
                        }
                        Button(
                            onClick = { finishFlow(startTour = true) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AquaPrimary,
                                contentColor = OnAquaPrimary
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Finish & Take Tour",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        TextButton(onClick = { finishFlow(startTour = false) }) {
                            Text(
                                text = "Skip Tour",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (currentStep != OnboardingStep.USER_TYPE) {
                            OutlinedButton(
                                onClick = {
                                    currentStep = when (currentStep) {
                                        OnboardingStep.RESTORE -> OnboardingStep.USER_TYPE
                                        OnboardingStep.PREFERENCES -> OnboardingStep.USER_TYPE
                                        OnboardingStep.FIRST_TANK -> OnboardingStep.PREFERENCES
                                        OnboardingStep.HARDWARE -> OnboardingStep.FIRST_TANK
                                        OnboardingStep.NOTIFICATIONS -> OnboardingStep.HARDWARE
                                        OnboardingStep.USER_TYPE -> OnboardingStep.USER_TYPE
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Back")
                            }
                        } else {
                            Spacer(Modifier.width(1.dp))
                        }

                        if (currentStep != OnboardingStep.RESTORE) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (currentStep == OnboardingStep.HARDWARE) {
                                    TextButton(
                                        onClick = {
                                            hardwareSkipped = true
                                            currentStep = OnboardingStep.NOTIFICATIONS
                                        }
                                    ) {
                                        Text(
                                            text = "Skip for now",
                                            color = AquaPrimary
                                        )
                                    }
                                }
                                Button(
                                    onClick = {
                                        when (currentStep) {
                                            OnboardingStep.USER_TYPE -> {
                                                currentStep = if (isNewUserSelection) {
                                                    OnboardingStep.PREFERENCES
                                                } else {
                                                    OnboardingStep.RESTORE
                                                }
                                            }
                                            OnboardingStep.PREFERENCES -> {
                                                currentStep = OnboardingStep.FIRST_TANK
                                            }
                                            OnboardingStep.FIRST_TANK -> {
                                                val validName = tankName.trim().isNotEmpty()
                                                val l = lengthText.toDoubleOrNull()
                                                val w = widthText.toDoubleOrNull()
                                                val h = heightText.toDoubleOrNull()
                                                val g = gallonsText.toDoubleOrNull()
                                                val invalidL = l == null || l <= 0.0
                                                val invalidW = w == null || w <= 0.0
                                                val invalidH = h == null || h <= 0.0
                                                val invalidG = g == null || g <= 0.0
                                                tankNameError = if (validName) null else "Please enter a tank name"
                                                lengthError = invalidL
                                                widthError = invalidW
                                                heightError = invalidH
                                                gallonsError = invalidG
                                                if (invalidL || invalidW || invalidH || invalidG) {
                                                    showDimensionsEditor = true
                                                }
                                                if (!validName || invalidL || invalidW || invalidH || invalidG) {
                                                    return@Button
                                                }
                                                currentStep = OnboardingStep.HARDWARE
                                            }
                                            OnboardingStep.HARDWARE -> {
                                                hardwareSkipped = false
                                                currentStep = OnboardingStep.NOTIFICATIONS
                                            }
                                            OnboardingStep.RESTORE,
                                            OnboardingStep.NOTIFICATIONS -> Unit
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AquaPrimary,
                                        contentColor = OnAquaPrimary
                                    )
                                ) {
                                    Text(
                                        text = if (currentStep == OnboardingStep.USER_TYPE) "Continue" else "Next",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPhotoAdjustDialog && currentSourceFile != null) {
        val outputDisplayKey = photoDraft.pendingSourceKey ?: "${stagingKeyBase}_adj_${System.currentTimeMillis()}"
        val initialAdjustAspect = TankPhotoStorage.readImageAspectRatio(currentDisplayFile)
            ?: TankPhotoTransformMath.defaultAspectForImage(
                TankPhotoStorage.readImageAspectRatio(currentSourceFile)
            )
        TankPhotoAdjustDialog(
            sourceFile = currentSourceFile,
            outputDisplayKey = outputDisplayKey,
            initialTransform = TankPhotoTransform(
                panX = photoDraft.panX,
                panY = photoDraft.panY,
                zoom = photoDraft.zoom,
                rotationDeg = photoDraft.rotationDeg
            ),
            initialAspectRatio = initialAdjustAspect,
            onDismiss = { showPhotoAdjustDialog = false },
            onSaved = { displayFileName, updatedTransform, updatedAt ->
                photoDraft = photoDraft.copy(
                    photoFileName = displayFileName,
                    panX = updatedTransform.panX,
                    panY = updatedTransform.panY,
                    zoom = updatedTransform.zoom,
                    rotationDeg = updatedTransform.rotationDeg,
                    photoUpdatedAt = updatedAt,
                    pendingDisplayKey = outputDisplayKey,
                    removed = false
                )
                showPhotoAdjustDialog = false
            }
        )
    }

    if (showFilterPickerDialog) {
        FilterPickerDialog(
            catalog = filterCatalog,
            initialFilter = selectedFilter,
            lockedFilterType = filterPickerTypeFilter,
            initialTab = filterPickerInitialTab,
            showTabsAndTypeChips = false,
            tankId = 0L,
            onDismiss = { showFilterPickerDialog = false },
            onSelect = { selected ->
                hardwareSkipped = false
                selectedFilter = selected
                showFilterPickerDialog = false
            }
        )
    }
}

@Composable
private fun OnboardingScrollContainer(
    verticalSpacing: Dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val scrollState = rememberScrollState()
    val canScrollForward by remember(scrollState) {
        derivedStateOf { scrollState.canScrollForward }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .aquaVerticalScrollbar(scrollState = scrollState)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(verticalSpacing),
            content = content
        )

        AquaBottomScrollScrim(
            visible = canScrollForward,
            backgroundColor = OceanAbyss
        )

        AquaScrollDownIndicator(
            scrollState = scrollState,
            bottomPadding = 6.dp
        )
    }
}

@Composable
private fun StepUserTypeChoice(
    isNewUser: Boolean,
    onSelectNewUser: () -> Unit,
    onSelectReturningUser: () -> Unit
) {
    OnboardingScrollContainer(verticalSpacing = 20.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Welcome to AquaTrack",
                style = MaterialTheme.typography.labelLarge,
                color = AquaPrimary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Are you new to AquaTrack?",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Start fresh with a guided setup, or restore your existing tanks from a Web UI server or JSON backup.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ExperienceChoiceCard(
                title = "I'm new to AquaTrack",
                subtitle = "Starts fresh — choose your units, add your first tank, and configure reminders.",
                selected = isNewUser,
                onClick = onSelectNewUser
            )
            ExperienceChoiceCard(
                title = "I'm a returning user",
                subtitle = "Restore existing tanks from an AquaTrack Web UI server or a JSON backup file.",
                selected = !isNewUser,
                onClick = onSelectReturningUser
            )
        }
    }
}

@Composable
private fun StepReturningUserRestore(
    devSyncState: DevSyncUiState?,
    isImportingJson: Boolean,
    jsonErrorMessage: String?,
    onLocalServerUrlChange: (String) -> Unit,
    onRemoteServerUrlChange: (String) -> Unit,
    onHomeWifiSsidChange: (String) -> Unit,
    onUseCurrentWifiSsid: () -> String?,
    onApiKeyChange: (String) -> Unit,
    onTestConnection: () -> Unit,
    onRestoreFromServer: () -> Unit,
    onPickJsonBackup: () -> Unit,
    onStartNormalSetup: () -> Unit
) {
    val statuses = AquaTrackThemeTokens.statusColors
    val isBusy = (devSyncState?.isBusy == true) || isImportingJson

    OnboardingScrollContainer(verticalSpacing = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Restore your tanks",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Do you have an AquaTrack Web UI server or a JSON backup file?",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Option A: Restore from Web UI Server
        Card(
            colors = CardDefaults.cardColors(containerColor = OceanSlate),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudDownload,
                        contentDescription = null,
                        tint = AquaPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Restore from Web UI Server",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = "Connect to your self-hosted AquaTrack server to pull your tanks and enable background sync immediately.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (devSyncState != null) {
                    if (devSyncState.isBusy) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        devSyncState.activeActionLabel?.let { label ->
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    DevSyncServerSettingsFields(
                        state = devSyncState,
                        onLocalServerUrlChange = onLocalServerUrlChange,
                        onRemoteServerUrlChange = onRemoteServerUrlChange,
                        onHomeWifiSsidChange = onHomeWifiSsidChange,
                        onUseCurrentWifiSsid = onUseCurrentWifiSsid,
                        onApiKeyChange = onApiKeyChange,
                        onTestConnection = onTestConnection,
                        onRestoreFromExport = onRestoreFromServer,
                        restoreButtonIsPrimary = true
                    )

                    devSyncState.statusMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = statuses.optimal.accent
                        )
                    }

                    devSyncState.errorMessage?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        // Option B: Import JSON Backup File
        Card(
            colors = CardDefaults.cardColors(containerColor = OceanSlate),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Restore,
                        contentDescription = null,
                        tint = AquaPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Import JSON Backup File",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = "Pick a previously exported aquatrack-backup-*.json file from your device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (isImportingJson) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                OutlinedButton(
                    onClick = onPickJsonBackup,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FileDownload,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Import File", maxLines = 1, softWrap = false)
                }

                jsonErrorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        // Option C: Bypass restore and start normal setup
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            TextButton(
                onClick = onStartNormalSetup,
                enabled = !isBusy
            ) {
                Text(
                    text = "I don't have either — start normal setup",
                    color = AquaPrimary
                )
            }
        }
    }
}

@Composable
private fun StepWelcomeAndPreferences(
    isExperienced: Boolean,
    volumeUnit: VolumeUnit,
    temperatureUnit: TemperatureUnit,
    hardnessUnit: HardnessUnit,
    waterChangeMethod: WaterChangeMethod,
    onSelectExperienced: (Boolean) -> Unit,
    onSelectVolumeUnit: (VolumeUnit) -> Unit,
    onSelectTemperatureUnit: (TemperatureUnit) -> Unit,
    onSelectHardnessUnit: (HardnessUnit) -> Unit,
    onSelectWaterChangeMethod: (WaterChangeMethod) -> Unit
) {
    OnboardingScrollContainer(verticalSpacing = 18.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Welcome to AquaTrack",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Let's tune your experience and units before setting up your first tank.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Experience level
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Your Experience Level",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            ExperienceChoiceCard(
                title = "New to fishkeeping",
                subtitle = "Shows full safety warnings for overstocking, compatibility, and filtration.",
                selected = !isExperienced,
                onClick = { onSelectExperienced(false) }
            )
            ExperienceChoiceCard(
                title = "Experienced fish keeper",
                subtitle = "Maps to Settings \"I'm an experienced fish keeper\" — softens overstocking alerts to managed notes.",
                selected = isExperienced,
                onClick = { onSelectExperienced(true) }
            )
        }

        // Unit preferences
        Card(
            colors = CardDefaults.cardColors(containerColor = OceanSlate),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Preferred Units",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                UnitChipGroup(
                    label = "Volume",
                    options = VolumeUnit.entries,
                    selected = volumeUnit,
                    optionLabel = { it.displayLabel },
                    onSelect = onSelectVolumeUnit
                )

                UnitChipGroup(
                    label = "Temperature",
                    options = TemperatureUnit.entries,
                    selected = temperatureUnit,
                    optionLabel = { it.displayLabel },
                    onSelect = onSelectTemperatureUnit
                )

                UnitChipGroup(
                    label = "Water Hardness",
                    options = HardnessUnit.entries,
                    selected = hardnessUnit,
                    optionLabel = { it.displayLabel },
                    onSelect = onSelectHardnessUnit
                )
            }
        }

        // Water Change Method
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Water Change Method",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "How do you refill your tank? This controls conditioner dosing math.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            WaterChangeMethod.entries.forEach { method ->
                ExperienceChoiceCard(
                    title = method.displayLabel,
                    subtitle = method.description,
                    selected = waterChangeMethod == method,
                    onClick = { onSelectWaterChangeMethod(method) }
                )
            }
        }
    }
}

@Composable
private fun ExperienceChoiceCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) AquaPrimaryContainer.copy(alpha = 0.55f) else OceanSlate
        ),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) AquaPrimary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RadioButton(
                selected = selected,
                onClick = onClick
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> UnitChipGroup(
    label: String,
    options: List<T>,
    selected: T,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelect(option) },
                    label = { Text(optionLabel(option)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AquaPrimaryContainer,
                        selectedLabelColor = AquaPrimary
                    )
                )
            }
        }
    }
}

@Composable
private fun StepFirstTank(
    currentDisplayFile: File?,
    currentSourceFile: File?,
    photoUpdatedAt: Long,
    isImportingPhoto: Boolean,
    photoErrorText: String?,
    onPickPhotoClick: () -> Unit,
    onAdjustPhotoClick: () -> Unit,
    onRemovePhotoClick: () -> Unit,
    tankName: String,
    tankNameError: String?,
    waterType: WaterType,
    isPlanted: Boolean,
    selectedPreset: TankSizePreset,
    lengthText: String,
    widthText: String,
    heightText: String,
    gallonsText: String,
    showDimensionsEditor: Boolean,
    lengthError: Boolean,
    widthError: Boolean,
    heightError: Boolean,
    gallonsError: Boolean,
    tankStage: TankStage,
    onTankNameChange: (String) -> Unit,
    onWaterTypeChange: (WaterType) -> Unit,
    onIsPlantedChange: (Boolean) -> Unit,
    onSelectPreset: (TankSizePreset) -> Unit,
    onToggleDimensionsEditor: () -> Unit,
    onLengthChange: (String) -> Unit,
    onWidthChange: (String) -> Unit,
    onHeightChange: (String) -> Unit,
    onGallonsChange: (String) -> Unit,
    onCalcVolClick: () -> Unit,
    onStageChange: (TankStage) -> Unit
) {
    OnboardingScrollContainer(verticalSpacing = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Your First Tank",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Set your photo, size preset, and water type so your footprint and bioload are accurate right away.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (photoErrorText != null) {
            Text(
                text = photoErrorText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        TankFormFields(
            currentDisplayFile = currentDisplayFile,
            currentSourceFile = currentSourceFile,
            photoUpdatedAt = photoUpdatedAt,
            isImportingPhoto = isImportingPhoto,
            onPickPhotoClick = onPickPhotoClick,
            onAdjustPhotoClick = onAdjustPhotoClick,
            onRemovePhotoClick = onRemovePhotoClick,
            name = tankName,
            nameError = tankNameError,
            onNameChange = onTankNameChange,
            selectedPreset = selectedPreset,
            lengthText = lengthText,
            widthText = widthText,
            heightText = heightText,
            gallonsText = gallonsText,
            showDimensionsEditor = showDimensionsEditor,
            lengthError = lengthError,
            widthError = widthError,
            heightError = heightError,
            gallonsError = gallonsError,
            onSelectPreset = onSelectPreset,
            onToggleDimensionsEditor = onToggleDimensionsEditor,
            onLengthChange = onLengthChange,
            onWidthChange = onWidthChange,
            onHeightChange = onHeightChange,
            onGallonsChange = onGallonsChange,
            onCalcVolClick = onCalcVolClick,
            waterType = waterType,
            onWaterTypeChange = onWaterTypeChange,
            namePlaceholder = "e.g., Living Room 20G"
        )

        AnimatedVisibility(
            visible = waterType == WaterType.FRESHWATER,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Planted Tank", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Enable live plant settings like light photoperiod, CO₂, and Walstad Method",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = isPlanted,
                    onCheckedChange = onIsPlantedChange
                )
            }
        }

        TankStageSelector(
            selectedStage = tankStage,
            onStageChange = onStageChange
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StepHardwareBoost(
    waterType: WaterType,
    isPlanted: Boolean,
    selectedFilter: TankFiltrationEntity?,
    filterCatalog: List<FilterCatalogItem>,
    co2Choice: Co2ChoiceOption,
    lightHours: Float,
    onSelectNoFilter: () -> Unit,
    onOpenFilterPicker: (FilterPickerTab, FilterType?) -> Unit,
    onCo2ChoiceChange: (Co2ChoiceOption) -> Unit,
    onLightHoursChange: (Float) -> Unit,
    onSkipForNow: () -> Unit
) {

    OnboardingScrollContainer(verticalSpacing = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Optional Hardware Boost",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Add your filter and lighting/CO₂ now for instant turnover calculations — or skip and configure later.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        OutlinedButton(
            onClick = onSkipForNow,
            border = BorderStroke(1.dp, AquaPrimary.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Skip for now", color = AquaPrimary, fontWeight = FontWeight.Medium)
        }

        // Filter selector
        Card(
            colors = CardDefaults.cardColors(containerColor = OceanSlate),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FilterAlt,
                        contentDescription = null,
                        tint = AquaPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Filtration",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                val isCustomSelected = selectedFilter?.catalogId == FilterCatalogItem.CUSTOM_ID
                val chipColors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = AquaPrimaryContainer,
                    selectedLabelColor = AquaPrimary
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedFilter == null,
                        onClick = onSelectNoFilter,
                        label = { Text("No filter") },
                        colors = chipColors
                    )
                    ONBOARDING_FILTER_TYPES.forEach { type ->
                        FilterChip(
                            selected = selectedFilter != null && !isCustomSelected && selectedFilter.filterType == type,
                            onClick = { onOpenFilterPicker(FilterPickerTab.CATALOG, type) },
                            label = { Text(type.shortLabel) },
                            colors = chipColors
                        )
                    }
                    FilterChip(
                        selected = isCustomSelected,
                        onClick = { onOpenFilterPicker(FilterPickerTab.CUSTOM, null) },
                        label = { Text("Custom") },
                        colors = chipColors
                    )
                }

                if (selectedFilter == null) {
                    Text(
                        text = "0 GPH • No filter model • 0% filtration offset (no mechanical, biological, or chemical filtration). Select a filter type above or configure anytime from the Bioload tab.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val matchedCatalog = remember(selectedFilter, filterCatalog) {
                        filterCatalog.firstOrNull { it.id == selectedFilter.catalogId }
                    }
                    FilterSummaryCard(
                        filter = selectedFilter,
                        catalogItem = matchedCatalog,
                        onChangeClick = {
                            val tab = if (selectedFilter.catalogId == FilterCatalogItem.CUSTOM_ID) {
                                FilterPickerTab.CUSTOM
                            } else {
                                FilterPickerTab.CATALOG
                            }
                            val typeFilter = if (selectedFilter.catalogId == FilterCatalogItem.CUSTOM_ID) {
                                null
                            } else {
                                selectedFilter.filterType
                            }
                            onOpenFilterPicker(tab, typeFilter)
                        }
                    )
                }
            }
        }

        // Lighting & CO₂
        if (waterType == WaterType.FRESHWATER && isPlanted) {
            Card(
                colors = CardDefaults.cardColors(containerColor = OceanSlate),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WbSunny,
                            contentDescription = null,
                            tint = AquaPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Lighting & CO₂",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Co2ChoiceOption.entries.forEach { option ->
                            FilterChip(
                                selected = co2Choice == option,
                                onClick = { onCo2ChoiceChange(option) },
                                label = { Text(option.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AquaPrimaryContainer,
                                    selectedLabelColor = AquaPrimary
                                )
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Daily photoperiod",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "${lightHours.roundToInt()} hrs/day",
                                style = MaterialTheme.typography.labelLarge,
                                color = AquaPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Slider(
                            value = lightHours,
                            onValueChange = { onLightHoursChange(it.roundToInt().toFloat()) },
                            valueRange = 4f..14f,
                            steps = 9
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepNotificationsAndReady(
    localAlertsEnabled: Boolean,
    hasNotificationPermission: Boolean,
    notificationPermissionDenied: Boolean,
    onToggleLocalAlerts: (Boolean) -> Unit,
    calendarSyncEnabled: Boolean,
    hasCalendarPermission: Boolean,
    calendarPermissionDenied: Boolean,
    onToggleCalendarSync: (Boolean) -> Unit,
    onSkipStep: () -> Unit
) {
    val statuses = AquaTrackThemeTokens.statusColors

    OnboardingScrollContainer(verticalSpacing = 18.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Notifications & Ready",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Stay on top of water changes, filter maintenance, and dosing schedules. Permissions are only requested when you turn a toggle on.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = OceanSlate),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(16.dp)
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
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = if (localAlertsEnabled && hasNotificationPermission) {
                                AquaPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(22.dp).padding(top = 2.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Enable local maintenance alerts",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Offline WorkManager alerts remind you when water changes and filter rinses are due.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = localAlertsEnabled && hasNotificationPermission,
                        onCheckedChange = onToggleLocalAlerts
                    )
                }

                when {
                    localAlertsEnabled && hasNotificationPermission -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = statuses.optimal.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Notification permission granted",
                                style = MaterialTheme.typography.labelMedium,
                                color = statuses.optimal.accent
                            )
                        }
                    }
                    notificationPermissionDenied -> {
                        Text(
                            text = "Notification permission denied. You can enable it anytime in Settings or the Care tab.",
                            style = MaterialTheme.typography.bodySmall,
                            color = statuses.caution.accent
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = null,
                            tint = if (calendarSyncEnabled && hasCalendarPermission) {
                                AquaPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(22.dp).padding(top = 2.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Calendar Sync",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Sync tank reminders to Samsung / Google Calendar. Leave off if you prefer in-app only.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = calendarSyncEnabled && hasCalendarPermission,
                        onCheckedChange = onToggleCalendarSync
                    )
                }

                when {
                    calendarSyncEnabled && hasCalendarPermission -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = statuses.optimal.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Calendar permission granted — sync enabled",
                                style = MaterialTheme.typography.labelMedium,
                                color = statuses.optimal.accent
                            )
                        }
                    }
                    calendarPermissionDenied -> {
                        Text(
                            text = "Calendar permission denied. You can enable Calendar Sync anytime from the Care tab.",
                            style = MaterialTheme.typography.bodySmall,
                            color = statuses.caution.accent
                        )
                    }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = AquaPrimaryContainer.copy(alpha = 0.35f)),
            border = BorderStroke(1.dp, AquaPrimary.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "You're all set!",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = AquaPrimary
                )
                Text(
                    text = "Tap \"Finish & Take Tour\" for a quick 6-stop spotlight walkthrough of where every tab and tool lives.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        OutlinedButton(
            onClick = onSkipStep,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Skip Notifications & Finish")
        }
    }
}
