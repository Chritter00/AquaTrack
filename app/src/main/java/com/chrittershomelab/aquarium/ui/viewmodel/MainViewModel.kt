package com.chrittershomelab.aquarium.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chrittershomelab.aquarium.data.backup.AquaTrackBackupManager
import com.chrittershomelab.aquarium.data.backup.BackupHealthInspector
import com.chrittershomelab.aquarium.data.backup.BackupHealthReport
import com.chrittershomelab.aquarium.data.local.AppPreferences
import com.chrittershomelab.aquarium.data.local.AquaTrackDatabase
import com.chrittershomelab.aquarium.data.local.TankPhotoEditDraft
import com.chrittershomelab.aquarium.data.local.TankPhotoStorage
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.remote.PhotoPrefetchProgress
import com.chrittershomelab.aquarium.data.remote.SpeciesPhotoRepository
import com.chrittershomelab.aquarium.data.repository.AquaTrackRepository
import com.chrittershomelab.aquarium.domain.HardnessUnit
import com.chrittershomelab.aquarium.domain.TankBioloadBannerState
import com.chrittershomelab.aquarium.domain.TemperatureUnit
import com.chrittershomelab.aquarium.domain.VolumeUnit
import com.chrittershomelab.aquarium.domain.WaterChangeMethod
import com.chrittershomelab.aquarium.domain.model.TankStage
import com.chrittershomelab.aquarium.reminders.ConfigurableNotificationStyle
import com.chrittershomelab.aquarium.domain.WaterParameterKey
import com.chrittershomelab.aquarium.domain.dismissWaterChangeBanner
import com.chrittershomelab.aquarium.ui.components.EasterEggEventBus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BackupSettingsUiState(
    val isLoadingReport: Boolean = false,
    val healthReport: BackupHealthReport? = null,
    val autoPrefetchEnabled: Boolean = true,
    val volumeUnit: VolumeUnit = VolumeUnit.GALLONS,
    val temperatureUnit: TemperatureUnit = TemperatureUnit.FAHRENHEIT,
    val hardnessUnit: HardnessUnit = HardnessUnit.DEGREE_D,
    val waterChangeMethod: WaterChangeMethod = WaterChangeMethod.BUCKETS,
    val isExperiencedKeeper: Boolean = false,
    val waterChangeNotificationStyle: ConfigurableNotificationStyle = ConfigurableNotificationStyle.PROGRESS_LIVE_UPDATE,
    val waterTestNotificationStyle: ConfigurableNotificationStyle = ConfigurableNotificationStyle.PROGRESS_LIVE_UPDATE,
    val isExportingOrImporting: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

data class WaterLogLaunchRequest(
    val requestId: Long = System.nanoTime(),
    val focusParameter: WaterParameterKey? = null
)

class MainViewModel(
    private val appContext: Context,
    private val database: AquaTrackDatabase,
    private val repository: AquaTrackRepository,
    private val preferences: AppPreferences,
    private val backupManager: AquaTrackBackupManager,
    private val photoRepository: SpeciesPhotoRepository,
    private val selectedTankIdFlow: MutableStateFlow<Long?>,
    private val hasCompletedOnboardingFlow: MutableStateFlow<Boolean>,
    private val volumeUnitFlow: MutableStateFlow<VolumeUnit>,
    private val temperatureUnitFlow: MutableStateFlow<TemperatureUnit>,
    private val hardnessUnitFlow: MutableStateFlow<HardnessUnit>,
    private val waterChangeMethodFlow: MutableStateFlow<WaterChangeMethod>,
    private val isExperiencedKeeperFlow: MutableStateFlow<Boolean>,
    private val localAlertsEnabledFlow: MutableStateFlow<Boolean>,
    private val tankBannerStatesFlow: MutableStateFlow<Map<Long, TankBioloadBannerState>>,
    private val dismissedConflictsByTankFlow: MutableStateFlow<Map<Long, Set<String>>>
) : ViewModel() {

    val tanks: StateFlow<List<TankEntity>> = repository.observeAllTanks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val hasCompletedOnboarding: StateFlow<Boolean> = hasCompletedOnboardingFlow.asStateFlow()

    private val _tanksLoaded = MutableStateFlow(false)
    val tanksLoaded: StateFlow<Boolean> = _tanksLoaded.asStateFlow()

    val volumeUnit: StateFlow<VolumeUnit> = volumeUnitFlow.asStateFlow()

    val temperatureUnit: StateFlow<TemperatureUnit> = temperatureUnitFlow.asStateFlow()

    val hardnessUnit: StateFlow<HardnessUnit> = hardnessUnitFlow.asStateFlow()

    val waterChangeMethod: StateFlow<WaterChangeMethod> = waterChangeMethodFlow.asStateFlow()

    val isExperiencedKeeper: StateFlow<Boolean> = isExperiencedKeeperFlow.asStateFlow()

    val localAlertsEnabled: StateFlow<Boolean> = localAlertsEnabledFlow.asStateFlow()

    private val _moonlightModeEnabled = MutableStateFlow(preferences.isMoonlightModeEnabled())
    val moonlightModeEnabled: StateFlow<Boolean> = _moonlightModeEnabled.asStateFlow()

    private val _moonlightSwitchUnlocked = MutableStateFlow(preferences.isMoonlightSwitchUnlocked())
    val moonlightSwitchUnlocked: StateFlow<Boolean> = _moonlightSwitchUnlocked.asStateFlow()

    fun setMoonlightModeEnabled(enabled: Boolean) {
        preferences.setMoonlightModeEnabled(enabled)
        _moonlightModeEnabled.value = enabled
    }

    fun unlockMoonlightSwitch() {
        preferences.setMoonlightSwitchUnlocked(true)
        _moonlightSwitchUnlocked.value = true
    }

    val prefetchProgress: StateFlow<PhotoPrefetchProgress> = photoRepository.prefetchProgress

    private val _pendingEditSpeciesId = MutableStateFlow<Long?>(null)
    val pendingEditSpeciesId: StateFlow<Long?> = _pendingEditSpeciesId.asStateFlow()

    private val _returnToHomeAfterEdit = MutableStateFlow(false)
    val returnToHomeAfterEdit: StateFlow<Boolean> = _returnToHomeAfterEdit.asStateFlow()

    private val _scrollHomeToResidentsPending = MutableStateFlow(false)
    val scrollHomeToResidentsPending: StateFlow<Boolean> = _scrollHomeToResidentsPending.asStateFlow()

    private val _pendingWaterLogRequest = MutableStateFlow<WaterLogLaunchRequest?>(null)
    val pendingWaterLogRequest: StateFlow<WaterLogLaunchRequest?> = _pendingWaterLogRequest.asStateFlow()

    private val _backupSettingsState = MutableStateFlow(
        BackupSettingsUiState(
            autoPrefetchEnabled = preferences.isAutoPrefetchPhotosEnabled(),
            volumeUnit = preferences.getVolumeUnit(),
            temperatureUnit = preferences.getTemperatureUnit(),
            hardnessUnit = preferences.getHardnessUnit(),
            waterChangeMethod = preferences.getWaterChangeMethod(),
            isExperiencedKeeper = preferences.isExperiencedKeeper(),
            waterChangeNotificationStyle = preferences.getWaterChangeNotificationStyle(),
            waterTestNotificationStyle = preferences.getWaterTestNotificationStyle()
        )
    )
    val backupSettingsState: StateFlow<BackupSettingsUiState> = _backupSettingsState.asStateFlow()

    fun requestEditSpeciesFromHome(speciesId: Long) {
        _pendingEditSpeciesId.value = speciesId
        _returnToHomeAfterEdit.value = true
    }

    fun consumePendingEditSpecies() {
        _pendingEditSpeciesId.value = null
    }

    fun completeSpeciesEditFromHome(returnHome: Boolean) {
        _pendingEditSpeciesId.value = null
        _returnToHomeAfterEdit.value = false
        if (returnHome) {
            _scrollHomeToResidentsPending.value = true
        }
    }

    fun cancelPendingEditFlow() {
        _pendingEditSpeciesId.value = null
        _returnToHomeAfterEdit.value = false
    }

    fun consumeScrollHomeToResidents() {
        _scrollHomeToResidentsPending.value = false
    }

    fun requestOpenWaterLogForm(focusParameter: WaterParameterKey? = null) {
        _pendingWaterLogRequest.value = WaterLogLaunchRequest(focusParameter = focusParameter)
    }

    fun consumePendingWaterLogRequest() {
        _pendingWaterLogRequest.value = null
    }

    init {
        viewModelScope.launch {
            repository.observeAllTanks().collect { tankList ->
                val currentId = selectedTankIdFlow.value
                if (tankList.isEmpty()) {
                    selectedTankIdFlow.value = null
                    preferences.setSelectedTankId(null)
                } else {
                    if (!hasCompletedOnboardingFlow.value) {
                        preferences.setHasCompletedOnboarding(true)
                        hasCompletedOnboardingFlow.value = true
                    }
                    if (currentId == null || tankList.none { it.id == currentId }) {
                        val fallbackId = tankList.first().id
                        selectedTankIdFlow.value = fallbackId
                        preferences.setSelectedTankId(fallbackId)
                    }
                }
                _tanksLoaded.value = true
            }
        }
    }

    fun selectTank(tankId: Long) {
        selectedTankIdFlow.value = tankId
        preferences.setSelectedTankId(tankId)
    }

    fun saveTank(tank: TankEntity) {
        viewModelScope.launch {
            val savedId = repository.saveTank(tank)
            selectedTankIdFlow.value = savedId
            preferences.setSelectedTankId(savedId)
        }
    }

    fun markTankAsCycled(tank: TankEntity) {
        viewModelScope.launch {
            repository.saveTank(
                tank.copy(
                    tankStage = TankStage.ESTABLISHED,
                    cyclingStartedAt = null
                )
            )
        }
    }

    fun saveTankWithFiltrations(
        tank: TankEntity,
        filtrations: List<TankFiltrationEntity>,
        photoDraft: TankPhotoEditDraft? = null
    ) {
        val isNewTank = tank.id == 0L
        viewModelScope.launch {
            val savedId = repository.saveTankWithFiltrations(tank, filtrations)
            if (photoDraft != null && (photoDraft.removed || photoDraft.pendingSourceKey != null || photoDraft.pendingDisplayKey != null)) {
                val finalFileName = TankPhotoStorage.commitPendingEdit(
                    context = appContext,
                    tankId = savedId,
                    draft = photoDraft
                )
                val updatedTank = tank.copy(
                    id = savedId,
                    photoFileName = finalFileName,
                    photoPanX = if (finalFileName == null) 0f else photoDraft.panX,
                    photoPanY = if (finalFileName == null) 0f else photoDraft.panY,
                    photoZoom = if (finalFileName == null) 1f else photoDraft.zoom,
                    photoRotationDeg = if (finalFileName == null) 0f else photoDraft.rotationDeg,
                    photoUpdatedAt = if (finalFileName == null) 0L else photoDraft.photoUpdatedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
                )
                repository.saveTank(updatedTank)
            }
            selectedTankIdFlow.value = savedId
            preferences.setSelectedTankId(savedId)
            if (isNewTank) {
                val totalTanks = repository.getTotalTankCount()
                if (totalTanks == 5 || totalTanks == 10) {
                    EasterEggEventBus.postToast("Multiple Tank Syndrome (MTS) detected. We won't tell anyone.")
                }
            }
        }
    }

    suspend fun getFiltrationsForTank(tankId: Long): List<TankFiltrationEntity> =
        repository.getFiltrationsForTank(tankId)

    fun deleteTank(tank: TankEntity) {
        viewModelScope.launch {
            repository.deleteTank(tank)
            TankPhotoStorage.deletePhotosForTank(appContext, tank.id)
            preferences.clearTankBannerState(tank.id)
            tankBannerStatesFlow.update { it - tank.id }
            dismissedConflictsByTankFlow.update { it - tank.id }
            if (selectedTankIdFlow.value == tank.id) {
                selectedTankIdFlow.value = null
                preferences.setSelectedTankId(null)
            }
        }
    }

    fun refreshBackupHealthReport() {
        val currentVolumeUnit = preferences.getVolumeUnit()
        val currentTempUnit = preferences.getTemperatureUnit()
        val currentHardnessUnit = preferences.getHardnessUnit()
        val currentWaterChangeMethod = preferences.getWaterChangeMethod()
        val currentExperienced = preferences.isExperiencedKeeper()
        volumeUnitFlow.value = currentVolumeUnit
        temperatureUnitFlow.value = currentTempUnit
        hardnessUnitFlow.value = currentHardnessUnit
        waterChangeMethodFlow.value = currentWaterChangeMethod
        isExperiencedKeeperFlow.value = currentExperienced
        _backupSettingsState.update {
            it.copy(
                isLoadingReport = true,
                autoPrefetchEnabled = preferences.isAutoPrefetchPhotosEnabled(),
                volumeUnit = currentVolumeUnit,
                temperatureUnit = currentTempUnit,
                hardnessUnit = currentHardnessUnit,
                waterChangeMethod = currentWaterChangeMethod,
                isExperiencedKeeper = currentExperienced
            )
        }
        viewModelScope.launch {
            val report = BackupHealthInspector.inspect(appContext, database, preferences)
            _backupSettingsState.update {
                it.copy(
                    isLoadingReport = false,
                    healthReport = report,
                    autoPrefetchEnabled = preferences.isAutoPrefetchPhotosEnabled(),
                    volumeUnit = preferences.getVolumeUnit(),
                    temperatureUnit = preferences.getTemperatureUnit(),
                    hardnessUnit = preferences.getHardnessUnit(),
                    waterChangeMethod = preferences.getWaterChangeMethod(),
                    isExperiencedKeeper = preferences.isExperiencedKeeper(),
                    waterChangeNotificationStyle = preferences.getWaterChangeNotificationStyle(),
                    waterTestNotificationStyle = preferences.getWaterTestNotificationStyle()
                )
            }
        }
    }

    fun setVolumeUnit(unit: VolumeUnit) {
        preferences.setVolumeUnit(unit)
        volumeUnitFlow.value = unit
        _backupSettingsState.update { it.copy(volumeUnit = unit) }
    }

    fun setTemperatureUnit(unit: TemperatureUnit) {
        preferences.setTemperatureUnit(unit)
        temperatureUnitFlow.value = unit
        _backupSettingsState.update { it.copy(temperatureUnit = unit) }
    }

    fun setLocalAlertsEnabled(enabled: Boolean) {
        preferences.setLocalAlertsEnabled(enabled)
        localAlertsEnabledFlow.value = enabled
    }

    fun isCalendarSyncEnabled(): Boolean = preferences.isCalendarSyncEnabled()

    fun setCalendarSyncEnabled(enabled: Boolean) {
        preferences.setCalendarSyncEnabled(enabled)
    }

    fun completeOnboarding(
        tank: TankEntity?,
        filtrations: List<TankFiltrationEntity> = emptyList(),
        photoDraft: TankPhotoEditDraft? = null
    ) {
        viewModelScope.launch {
            if (tank != null) {
                val savedId = repository.saveTankWithFiltrations(tank, filtrations)
                if (photoDraft != null && (photoDraft.removed || photoDraft.pendingSourceKey != null || photoDraft.pendingDisplayKey != null)) {
                    val finalFileName = TankPhotoStorage.commitPendingEdit(
                        context = appContext,
                        tankId = savedId,
                        draft = photoDraft
                    )
                    val updatedTank = tank.copy(
                        id = savedId,
                        photoFileName = finalFileName,
                        photoPanX = if (finalFileName == null) 0f else photoDraft.panX,
                        photoPanY = if (finalFileName == null) 0f else photoDraft.panY,
                        photoZoom = if (finalFileName == null) 1f else photoDraft.zoom,
                        photoRotationDeg = if (finalFileName == null) 0f else photoDraft.rotationDeg,
                        photoUpdatedAt = if (finalFileName == null) 0L else photoDraft.photoUpdatedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
                    )
                    repository.saveTank(updatedTank)
                }
                selectedTankIdFlow.value = savedId
                preferences.setSelectedTankId(savedId)
            }
            preferences.setHasCompletedOnboarding(true)
            hasCompletedOnboardingFlow.value = true
        }
    }

    fun setHardnessUnit(unit: HardnessUnit) {
        preferences.setHardnessUnit(unit)
        hardnessUnitFlow.value = unit
        _backupSettingsState.update { it.copy(hardnessUnit = unit) }
    }

    fun setWaterChangeMethod(method: WaterChangeMethod) {
        preferences.setWaterChangeMethod(method)
        waterChangeMethodFlow.value = method
        _backupSettingsState.update { it.copy(waterChangeMethod = method) }
    }

    fun setExperiencedKeeper(enabled: Boolean) {
        preferences.setExperiencedKeeper(enabled)
        isExperiencedKeeperFlow.value = enabled
        _backupSettingsState.update { it.copy(isExperiencedKeeper = enabled) }
    }

    fun setWaterChangeNotificationStyle(style: ConfigurableNotificationStyle) {
        preferences.setWaterChangeNotificationStyle(style)
        _backupSettingsState.update { it.copy(waterChangeNotificationStyle = style) }
    }

    fun setWaterTestNotificationStyle(style: ConfigurableNotificationStyle) {
        preferences.setWaterTestNotificationStyle(style)
        _backupSettingsState.update { it.copy(waterTestNotificationStyle = style) }
    }

    fun dismissWaterChangeBannerForTank(tankId: Long, tier: String?) {
        preferences.setWaterChangeBannerDismissedTier(tankId, tier)
        tankBannerStatesFlow.update { current ->
            val prev = current[tankId] ?: TankBioloadBannerState()
            current + (tankId to dismissWaterChangeBanner(prev, tier))
        }
    }

    fun dismissConflictsForTank(tankId: Long, signatures: Set<String>) {
        if (signatures.isEmpty()) return
        preferences.addDismissedConflictSignatures(tankId, signatures)
        dismissedConflictsByTankFlow.update { current ->
            val prev = current[tankId].orEmpty()
            current + (tankId to (prev + signatures))
        }
    }

    fun setAutoPrefetchEnabled(enabled: Boolean) {
        preferences.setAutoPrefetchPhotosEnabled(enabled)
        _backupSettingsState.update { it.copy(autoPrefetchEnabled = enabled) }
        if (enabled) {
            photoRepository.launchPrefetchMissingPhotos(viewModelScope, userInitiated = false)
        }
    }

    fun startPrefetchMissingPhotos() {
        photoRepository.launchPrefetchMissingPhotos(viewModelScope, userInitiated = true)
    }

    fun cancelPrefetchMissingPhotos() {
        photoRepository.cancelPrefetch()
    }

    fun exportBackupToUri(uri: Uri) {
        _backupSettingsState.update {
            it.copy(isExportingOrImporting = true, statusMessage = null, errorMessage = null)
        }
        viewModelScope.launch {
            val result = backupManager.exportToUri(uri)
            result.fold(
                onSuccess = {
                    _backupSettingsState.update { state ->
                        state.copy(
                            isExportingOrImporting = false,
                            statusMessage = "Exported JSON backup successfully."
                        )
                    }
                },
                onFailure = { error ->
                    _backupSettingsState.update { state ->
                        state.copy(
                            isExportingOrImporting = false,
                            errorMessage = error.localizedMessage ?: "Export failed."
                        )
                    }
                }
            )
        }
    }

    suspend fun generateBackupJson(): String = backupManager.exportToJson()

    fun importBackupFromUri(uri: Uri, replaceExisting: Boolean) {
        importBackupFromUriWithResult(uri, replaceExisting) {}
    }

    fun importBackupFromUriWithResult(
        uri: Uri,
        replaceExisting: Boolean,
        onResult: (Result<com.chrittershomelab.aquarium.data.backup.BackupImportSummary>) -> Unit
    ) {
        _backupSettingsState.update {
            it.copy(isExportingOrImporting = true, statusMessage = null, errorMessage = null)
        }
        viewModelScope.launch {
            val result = backupManager.importFromUri(uri, replaceExisting)
            handleImportResult(result)
            onResult(result)
        }
    }

    fun importBackupFromJsonText(jsonText: String, replaceExisting: Boolean) {
        _backupSettingsState.update {
            it.copy(isExportingOrImporting = true, statusMessage = null, errorMessage = null)
        }
        viewModelScope.launch {
            val result = backupManager.importFromJson(jsonText, replaceExisting)
            handleImportResult(result)
        }
    }

    private fun handleImportResult(
        result: Result<com.chrittershomelab.aquarium.data.backup.BackupImportSummary>
    ) {
        result.fold(
            onSuccess = { summary ->
                val restoredTankId = preferences.getSelectedTankId()
                if (restoredTankId != null) {
                    selectedTankIdFlow.value = restoredTankId
                }
                val restoredUnit = preferences.getHardnessUnit()
                val restoredExperienced = preferences.isExperiencedKeeper()
                hardnessUnitFlow.value = restoredUnit
                isExperiencedKeeperFlow.value = restoredExperienced
                _backupSettingsState.update { state ->
                    state.copy(
                        isExportingOrImporting = false,
                        hardnessUnit = restoredUnit,
                        isExperiencedKeeper = restoredExperienced,
                        statusMessage = "Restored ${summary.tanksImported} tank(s), " +
                            "${summary.filtrationsImported} filter(s), " +
                            "${summary.stockItemsImported} stock item(s), " +
                            "${summary.waterLogsImported} water log(s), " +
                            "${summary.waterChangesImported} water change(s), " +
                            "${summary.remindersImported} reminder(s)."
                    )
                }
                refreshBackupHealthReport()
            },
            onFailure = { error ->
                _backupSettingsState.update { state ->
                    state.copy(
                        isExportingOrImporting = false,
                        errorMessage = error.localizedMessage ?: "Invalid AquaTrack backup JSON."
                    )
                }
            }
        )
    }

    fun clearBackupMessages() {
        _backupSettingsState.update { it.copy(statusMessage = null, errorMessage = null) }
    }
}
