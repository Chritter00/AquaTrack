package com.chrittershomelab.aquarium.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chrittershomelab.aquarium.data.local.StarterCareProfiles
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies
import com.chrittershomelab.aquarium.data.remote.ExternalSpeciesImporter
import com.chrittershomelab.aquarium.data.remote.ImportedSpeciesDraft
import com.chrittershomelab.aquarium.data.remote.PhotoPrefetchProgress
import com.chrittershomelab.aquarium.data.remote.SpeciesPhotoRepository
import com.chrittershomelab.aquarium.data.repository.AquaTrackRepository
import com.chrittershomelab.aquarium.data.repository.FishBaseRepository
import com.chrittershomelab.aquarium.data.repository.PlantCareCatalogRepository
import com.chrittershomelab.aquarium.data.repository.PlantRepository
import java.io.File
import com.chrittershomelab.aquarium.domain.SpeciesCompatibility
import com.chrittershomelab.aquarium.domain.SpeciesNameNormalizer
import com.chrittershomelab.aquarium.domain.TankParameterCalculator
import com.chrittershomelab.aquarium.domain.TankParameterRecommendations
import com.chrittershomelab.aquarium.domain.model.FishBaseSpecies
import com.chrittershomelab.aquarium.domain.model.GrowthRate
import com.chrittershomelab.aquarium.domain.model.PlantCatalogItem
import com.chrittershomelab.aquarium.domain.model.SizeStage
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.domain.model.SpeciesPhotoCandidate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PhotoPickerUiState(
    val species: SpeciesEntity,
    val isFetchingCandidates: Boolean = false,
    val isSavingPhoto: Boolean = false,
    val candidates: List<SpeciesPhotoCandidate> = emptyList(),
    val errorMessage: String? = null,
    val infoMessage: String? = null
)

data class FishBaseEntryDraft(
    val source: FishBaseSpecies,
    val prefillCommonName: String,
    val prefillScientificName: String,
    val prefillAdultSizeIn: Double,
    val prefillBioloadScore: Double,
    val isFetchingPhoto: Boolean = false,
    val photoCandidates: List<SpeciesPhotoCandidate> = emptyList(),
    val selectedCandidate: SpeciesPhotoCandidate? = null,
    val userSelectedCandidate: Boolean = false,
    val photoErrorMessage: String? = null,
    val photoInfoMessage: String? = null
)

data class PlantEntryDraft(
    val source: PlantCatalogItem,
    val prefillCommonName: String,
    val prefillScientificName: String,
    val prefillAdultSizeIn: Double,
    val prefillOffsetScore: Double,
    val prefillGrowthRate: GrowthRate,
    val isFetchingPhoto: Boolean = false,
    val photoCandidates: List<SpeciesPhotoCandidate> = emptyList(),
    val selectedCandidate: SpeciesPhotoCandidate? = null,
    val userSelectedCandidate: Boolean = false,
    val photoErrorMessage: String? = null,
    val photoInfoMessage: String? = null
)

data class ExternalImportDialogState(
    val isOpen: Boolean = false,
    val urlInput: String = "",
    val isImporting: Boolean = false,
    val errorMessage: String? = null
)

data class SpeciesCatalogUiState(
    val searchQuery: String = "",
    val selectedCategory: SpeciesCategory? = null,
    val speciesList: List<SpeciesEntity> = emptyList(),
    val allSpeciesById: Map<Long, SpeciesEntity> = emptyMap(),
    val speciesTankUsage: Map<Long, List<String>> = emptyMap(),
    val localScientificNames: Set<String> = emptySet(),
    val fishBaseResults: List<FishBaseSpecies> = emptyList(),
    val isSearchingFishBase: Boolean = false,
    val fishBaseSearchError: String? = null,
    val fishBaseDraft: FishBaseEntryDraft? = null,
    val isSavingFishBaseSpecies: Boolean = false,
    val plantResults: List<PlantCatalogItem> = emptyList(),
    val isSearchingPlants: Boolean = false,
    val plantSearchError: String? = null,
    val plantDraft: PlantEntryDraft? = null,
    val isSavingPlantSpecies: Boolean = false,
    val externalImportDialog: ExternalImportDialogState = ExternalImportDialogState(),
    val externalImportDraft: ImportedSpeciesDraft? = null,
    val isSavingExternalSpecies: Boolean = false,
    val totalCatalogCount: Int = 0,
    val missingPhotoCount: Int = 0,
    val isLoading: Boolean = false,
    val tanks: List<TankEntity> = emptyList(),
    val selectedTank: TankEntity? = null,
    val selectedTankRecommendations: TankParameterRecommendations? = null,
    val speciesCompatibility: Map<Long, SpeciesCompatibility> = emptyMap(),
    val photoPickerState: PhotoPickerUiState? = null,
    val prefetchProgress: PhotoPrefetchProgress = PhotoPrefetchProgress(),
    val snackbarMessage: String? = null
)

class SpeciesCatalogViewModel(
    private val appContext: Context,
    private val repository: AquaTrackRepository,
    private val photoRepository: SpeciesPhotoRepository,
    private val fishBaseRepository: FishBaseRepository,
    private val plantRepository: PlantRepository,
    selectedTankIdFlow: StateFlow<Long?>,
    private val plantCareCatalogRepository: PlantCareCatalogRepository? = null,
    private val externalSpeciesImporter: ExternalSpeciesImporter? = null
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedCategory = MutableStateFlow<SpeciesCategory?>(null)
    private val photoPickerState = MutableStateFlow<PhotoPickerUiState?>(null)
    private val snackbarMessage = MutableStateFlow<String?>(null)
    private val fishBaseSearchState = MutableStateFlow(FishBaseSearchState())
    private val fishBaseDraft = MutableStateFlow<FishBaseEntryDraft?>(null)
    private val isSavingFishBaseSpecies = MutableStateFlow(false)
    private val plantSearchState = MutableStateFlow(PlantSearchState())
    private val plantDraft = MutableStateFlow<PlantEntryDraft?>(null)
    private val isSavingPlantSpecies = MutableStateFlow(false)
    private val externalImportDialog = MutableStateFlow(ExternalImportDialogState())
    private val externalImportDraft = MutableStateFlow<ImportedSpeciesDraft?>(null)
    private val isSavingExternalSpecies = MutableStateFlow(false)

    private var fishBaseSearchJob: Job? = null
    private var fishBasePhotoJob: Job? = null
    private var plantSearchJob: Job? = null
    private var plantPhotoJob: Job? = null
    private var externalImportJob: Job? = null

    private val filterAndMessagesFlow = combine(
        searchQuery,
        selectedCategory,
        photoPickerState,
        photoRepository.prefetchProgress,
        snackbarMessage
    ) { query, category, picker, prefetch, snackbar ->
        FilterBundle(query, category, picker, prefetch, snackbar)
    }

    private val fishBaseBundleFlow = combine(
        fishBaseSearchState,
        fishBaseDraft,
        isSavingFishBaseSpecies
    ) { searchState, draft, isSaving ->
        FishBaseBundle(searchState, draft, isSaving)
    }

    private val plantBundleFlow = combine(
        plantSearchState,
        plantDraft,
        isSavingPlantSpecies
    ) { searchState, draft, isSaving ->
        PlantBundle(searchState, draft, isSaving)
    }

    private val externalImportBundleFlow = combine(
        externalImportDialog,
        externalImportDraft,
        isSavingExternalSpecies
    ) { dialog, draft, isSaving ->
        ExternalImportBundle(dialog, draft, isSaving)
    }

    private val tankBundleFlow = combine(
        repository.observeAllTanks(),
        selectedTankIdFlow,
        repository.observeAllStock()
    ) { tanks, activeTankId, allStock ->
        TankBundle(tanks, activeTankId, allStock)
    }

    private val catalogDraftsFlow = combine(
        fishBaseBundleFlow,
        plantBundleFlow,
        externalImportBundleFlow
    ) { fbBundle, pBundle, extBundle ->
        CatalogDraftsBundle(fbBundle, pBundle, extBundle)
    }

    val uiState: StateFlow<SpeciesCatalogUiState> = combine(
        repository.observeAllSpecies(),
        tankBundleFlow,
        filterAndMessagesFlow,
        catalogDraftsFlow
    ) { allSpecies, tankBundle, bundle, draftsBundle ->
        val fbBundle = draftsBundle.fishBase
        val pBundle = draftsBundle.plant
        val extBundle = draftsBundle.externalImport
        val tanks = tankBundle.tanks
        val tankNamesById = tanks.associate { it.id to it.name }
        val speciesTankUsage = tankBundle.allStock
            .groupBy { it.speciesId }
            .mapValues { (_, entries) ->
                entries.mapNotNull { tankNamesById[it.tankId] }.distinct()
            }
            .filterValues { it.isNotEmpty() }
        val filtered = filterSpecies(allSpecies, bundle.query, bundle.category)
        val localSciNames = allSpecies.map { it.scientificName.trim().lowercase() }.toHashSet()
        val activeTank = tanks.firstOrNull { it.id == tankBundle.activeTankId } ?: tanks.firstOrNull()
        val speciesById = allSpecies.associateBy { it.id }
        val activeTankStock = if (activeTank != null) {
            tankBundle.allStock.mapNotNull { st ->
                if (st.tankId != activeTank.id) return@mapNotNull null
                val sp = speciesById[st.speciesId] ?: return@mapNotNull null
                TankStockWithSpecies(stock = st, species = sp)
            }
        } else {
            emptyList()
        }
        val activeTankRecs = if (activeTank != null && activeTankStock.isNotEmpty()) {
            TankParameterCalculator.calculate(activeTankStock)
        } else {
            null
        }
        val compatibilityMap = if (activeTankRecs != null && activeTankRecs.hasAnyRanges) {
            allSpecies.associate { sp ->
                sp.id to TankParameterCalculator.evaluateSpeciesCompatibility(sp, activeTankRecs)
            }
        } else {
            emptyMap()
        }
        val missingPhotos = allSpecies.count {
            SpeciesPhotoRepository.resolveLocalPhotoFile(appContext, it.cachedImageUri) == null
        }
        val syncedPicker = bundle.picker?.let { picker ->
            val latestSpecies = allSpecies.firstOrNull { it.id == picker.species.id } ?: picker.species
            picker.copy(species = latestSpecies)
        }

        SpeciesCatalogUiState(
            searchQuery = bundle.query,
            selectedCategory = bundle.category,
            speciesList = filtered,
            allSpeciesById = speciesById,
            speciesTankUsage = speciesTankUsage,
            localScientificNames = localSciNames,
            fishBaseResults = fbBundle.searchState.results,
            isSearchingFishBase = fbBundle.searchState.isSearching,
            fishBaseSearchError = fbBundle.searchState.errorMessage,
            fishBaseDraft = fbBundle.draft,
            isSavingFishBaseSpecies = fbBundle.isSaving,
            plantResults = pBundle.searchState.results,
            isSearchingPlants = pBundle.searchState.isSearching,
            plantSearchError = pBundle.searchState.errorMessage,
            plantDraft = pBundle.draft,
            isSavingPlantSpecies = pBundle.isSaving,
            externalImportDialog = extBundle.dialog,
            externalImportDraft = extBundle.draft,
            isSavingExternalSpecies = extBundle.isSaving,
            totalCatalogCount = allSpecies.size,
            missingPhotoCount = missingPhotos,
            isLoading = false,
            tanks = tanks,
            selectedTank = activeTank,
            selectedTankRecommendations = activeTankRecs,
            speciesCompatibility = compatibilityMap,
            photoPickerState = syncedPicker,
            prefetchProgress = bundle.prefetch,
            snackbarMessage = bundle.snackbar
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SpeciesCatalogUiState(isLoading = true)
    )

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
        triggerFishBaseSearch(query, selectedCategory.value)
        triggerPlantSearch(query, selectedCategory.value)
    }

    fun onCategorySelected(category: SpeciesCategory?) {
        selectedCategory.value = category
        triggerFishBaseSearch(searchQuery.value, category)
        triggerPlantSearch(searchQuery.value, category)
    }

    private fun triggerFishBaseSearch(query: String, category: SpeciesCategory?) {
        fishBaseSearchJob?.cancel()
        val trimmed = query.trim()
        val fishAllowed = category == null || category == SpeciesCategory.FISH
        if (trimmed.isEmpty() || !fishAllowed) {
            fishBaseSearchState.value = FishBaseSearchState()
            return
        }

        fishBaseSearchState.update { it.copy(isSearching = true, errorMessage = null) }
        fishBaseSearchJob = viewModelScope.launch {
            delay(FISHBASE_SEARCH_DEBOUNCE_MS.milliseconds)
            try {
                val results = fishBaseRepository.search(trimmed)
                fishBaseSearchState.value = FishBaseSearchState(
                    results = results,
                    isSearching = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fishBaseSearchState.value = FishBaseSearchState(
                    results = emptyList(),
                    isSearching = false,
                    errorMessage = e.localizedMessage ?: "Failed to search FishBase index."
                )
            }
        }
    }

    fun openFishBaseEntry(species: FishBaseSpecies) {
        val convertedInches = species.maxLengthInches()
        val prefillInches = if (convertedInches > 0.0) convertedInches.coerceAtLeast(0.2) else 2.0
        val prefillBioload = species.estimatedBioloadScore()
        fishBaseDraft.value = FishBaseEntryDraft(
            source = species,
            prefillCommonName = species.displayCommonName,
            prefillScientificName = species.scientificName,
            prefillAdultSizeIn = prefillInches,
            prefillBioloadScore = prefillBioload,
            isFetchingPhoto = true
        )
        fetchDraftPhotoCandidates(species.scientificName)
    }

    fun retryFishBaseDraftPhotoFetch(scientificName: String? = null) {
        val current = fishBaseDraft.value ?: return
        val targetScientific = scientificName?.trim().orEmpty().ifBlank { current.prefillScientificName }
        fetchDraftPhotoCandidates(targetScientific)
    }

    fun selectDraftPhotoCandidate(candidate: SpeciesPhotoCandidate) {
        fishBaseDraft.update { draft ->
            draft?.copy(selectedCandidate = candidate, userSelectedCandidate = true)
        }
    }

    fun dismissFishBaseDraft() {
        fishBasePhotoJob?.cancel()
        fishBasePhotoJob = null
        fishBaseDraft.value = null
    }

    private fun fetchDraftPhotoCandidates(scientificName: String) {
        fishBasePhotoJob?.cancel()
        val trimmedScientific = scientificName.trim()
        if (trimmedScientific.isEmpty()) return

        fishBaseDraft.update {
            it?.copy(
                isFetchingPhoto = true,
                photoErrorMessage = null,
                photoInfoMessage = null
            )
        }
        fishBasePhotoJob = viewModelScope.launch {
            val result = photoRepository.fetchCandidates(scientificName = trimmedScientific)
            result.fold(
                onSuccess = { candidates ->
                    fishBaseDraft.update { draft ->
                        draft?.copy(
                            isFetchingPhoto = false,
                            photoCandidates = candidates,
                            selectedCandidate = candidates.firstOrNull(),
                            userSelectedCandidate = false,
                            photoInfoMessage = if (candidates.isEmpty()) {
                                "No iNaturalist or Commons photo found for $trimmedScientific."
                            } else {
                                null
                            }
                        )
                    }
                },
                onFailure = { error ->
                    fishBaseDraft.update { draft ->
                        draft?.copy(
                            isFetchingPhoto = false,
                            photoErrorMessage = error.localizedMessage ?: "Photo lookup failed (offline?)."
                        )
                    }
                }
            )
        }
    }

    fun saveFishBaseEntry(
        commonName: String,
        scientificName: String,
        category: SpeciesCategory,
        adultSizeIn: Double,
        baseBioloadScore: Double,
        filtrationOffsetScore: Double,
        growthRate: GrowthRate
    ) {
        if (commonName.isBlank() || scientificName.isBlank()) return
        val draftSnapshot = fishBaseDraft.value
        saveDraftEntry(
            commonName = commonName,
            scientificName = scientificName,
            category = category,
            adultSizeIn = adultSizeIn,
            baseBioloadScore = baseBioloadScore,
            filtrationOffsetScore = filtrationOffsetScore,
            growthRate = growthRate,
            selectedCandidate = draftSnapshot?.selectedCandidate,
            userSelectedCandidate = draftSnapshot?.userSelectedCandidate == true,
            hadPhotoError = draftSnapshot?.photoErrorMessage != null,
            cancelPhotoJob = {
                fishBasePhotoJob?.cancel()
                fishBasePhotoJob = null
            },
            setSaving = { isSavingFishBaseSpecies.value = it },
            clearDraft = { fishBaseDraft.value = null }
        )
    }

    private fun triggerPlantSearch(query: String, category: SpeciesCategory?) {
        plantSearchJob?.cancel()
        val trimmed = query.trim()
        val plantsAllowed = category == null || category == SpeciesCategory.PLANT
        if (trimmed.isEmpty() || !plantsAllowed) {
            plantSearchState.value = PlantSearchState()
            return
        }

        plantSearchState.update { it.copy(isSearching = true, errorMessage = null) }
        plantSearchJob = viewModelScope.launch {
            delay(FISHBASE_SEARCH_DEBOUNCE_MS.milliseconds)
            try {
                val results = plantRepository.search(trimmed)
                plantSearchState.value = PlantSearchState(
                    results = results,
                    isSearching = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                plantSearchState.value = PlantSearchState(
                    results = emptyList(),
                    isSearching = false,
                    errorMessage = e.localizedMessage ?: "Failed to search plant catalog."
                )
            }
        }
    }

    fun openPlantEntry(plant: PlantCatalogItem) {
        val convertedInches = plant.maxHeightInches()
        val prefillInches = if (convertedInches > 0.0) convertedInches.coerceAtLeast(0.2) else DEFAULT_PLANT_HEIGHT_IN
        plantDraft.value = PlantEntryDraft(
            source = plant,
            prefillCommonName = plant.displayCommonName,
            prefillScientificName = plant.fullScientificName,
            prefillAdultSizeIn = prefillInches,
            prefillOffsetScore = plant.estimatedFiltrationOffsetScore(),
            prefillGrowthRate = plant.estimatedGrowthRate(),
            isFetchingPhoto = true
        )
        fetchPlantDraftPhotoCandidates(plant.scientificName)
    }

    fun retryPlantDraftPhotoFetch(scientificName: String? = null) {
        val current = plantDraft.value ?: return
        val targetScientific = scientificName?.trim().orEmpty().ifBlank { current.source.scientificName }
        fetchPlantDraftPhotoCandidates(targetScientific)
    }

    fun selectPlantDraftPhotoCandidate(candidate: SpeciesPhotoCandidate) {
        plantDraft.update { draft ->
            draft?.copy(selectedCandidate = candidate, userSelectedCandidate = true)
        }
    }

    fun dismissPlantDraft() {
        plantPhotoJob?.cancel()
        plantPhotoJob = null
        plantDraft.value = null
    }

    private fun fetchPlantDraftPhotoCandidates(scientificName: String) {
        plantPhotoJob?.cancel()
        val trimmedScientific = scientificName.trim()
        if (trimmedScientific.isEmpty()) return

        plantDraft.update {
            it?.copy(
                isFetchingPhoto = true,
                photoErrorMessage = null,
                photoInfoMessage = null
            )
        }
        plantPhotoJob = viewModelScope.launch {
            val result = photoRepository.fetchCandidates(scientificName = trimmedScientific)
            result.fold(
                onSuccess = { candidates ->
                    plantDraft.update { draft ->
                        draft?.copy(
                            isFetchingPhoto = false,
                            photoCandidates = candidates,
                            selectedCandidate = candidates.firstOrNull(),
                            userSelectedCandidate = false,
                            photoInfoMessage = if (candidates.isEmpty()) {
                                "No iNaturalist or Commons photo found for $trimmedScientific."
                            } else {
                                null
                            }
                        )
                    }
                },
                onFailure = { error ->
                    plantDraft.update { draft ->
                        draft?.copy(
                            isFetchingPhoto = false,
                            photoErrorMessage = error.localizedMessage ?: "Photo lookup failed (offline?)."
                        )
                    }
                }
            )
        }
    }

    fun savePlantEntry(
        commonName: String,
        scientificName: String,
        category: SpeciesCategory,
        adultSizeIn: Double,
        baseBioloadScore: Double,
        filtrationOffsetScore: Double,
        growthRate: GrowthRate
    ) {
        if (commonName.isBlank() || scientificName.isBlank()) return
        val draftSnapshot = plantDraft.value
        val sourceItem = draftSnapshot?.source
        saveDraftEntry(
            commonName = commonName,
            scientificName = scientificName,
            category = category,
            adultSizeIn = adultSizeIn,
            baseBioloadScore = baseBioloadScore,
            filtrationOffsetScore = filtrationOffsetScore,
            growthRate = growthRate,
            selectedCandidate = draftSnapshot?.selectedCandidate,
            userSelectedCandidate = draftSnapshot?.userSelectedCandidate == true,
            hadPhotoError = draftSnapshot?.photoErrorMessage != null,
            cancelPhotoJob = {
                plantPhotoJob?.cancel()
                plantPhotoJob = null
            },
            setSaving = { isSavingPlantSpecies.value = it },
            clearDraft = { plantDraft.value = null },
            plantCatalogItem = sourceItem
        )
    }

    private fun saveDraftEntry(
        commonName: String,
        scientificName: String,
        category: SpeciesCategory,
        adultSizeIn: Double,
        baseBioloadScore: Double,
        filtrationOffsetScore: Double,
        growthRate: GrowthRate,
        selectedCandidate: SpeciesPhotoCandidate?,
        userSelectedCandidate: Boolean,
        hadPhotoError: Boolean,
        cancelPhotoJob: () -> Unit,
        setSaving: (Boolean) -> Unit,
        clearDraft: () -> Unit,
        plantCatalogItem: PlantCatalogItem? = null
    ) {
        val trimmedCommon = SpeciesNameNormalizer.normalizeCommonName(commonName)
        val trimmedScientific = SpeciesNameNormalizer.normalizeScientificName(scientificName)
        val baseEntity = SpeciesEntity(
            commonName = trimmedCommon,
            scientificName = trimmedScientific,
            category = category,
            adultSizeIn = adultSizeIn.coerceAtLeast(0.2),
            baseBioloadScore = if (category == SpeciesCategory.PLANT) 0.0 else baseBioloadScore.coerceAtLeast(0.1),
            filtrationOffsetScore = if (category == SpeciesCategory.PLANT) filtrationOffsetScore.coerceAtLeast(0.1) else 0.0,
            growthRate = growthRate
        )

        cancelPhotoJob()
        setSaving(true)

        viewModelScope.launch {
            try {
                val entity = if (plantCatalogItem != null && category == SpeciesCategory.PLANT) {
                    val curated = runCatching {
                        plantCareCatalogRepository?.findByScientificName(plantCatalogItem.scientificName)
                            ?: plantCareCatalogRepository?.findByScientificName(trimmedScientific)
                    }.getOrNull()
                    val mergedProfile = StarterCareProfiles.buildPlantProfileFromCatalogItem(plantCatalogItem, curated)
                    StarterCareProfiles.applyPlantProfile(baseEntity, mergedProfile)
                } else {
                    baseEntity
                }
                val savedId = repository.addCustomSpecies(entity)
                val savedEntity = repository.getSpeciesById(savedId) ?: entity.copy(id = savedId)
                if (selectedCategory.value != null && selectedCategory.value != category) {
                    selectedCategory.value = category
                }
                clearDraft()
                snackbarMessage.value = "Added $trimmedCommon to species catalog."

                val hasVerifiedLocalPhoto = savedEntity.photoVerified &&
                    SpeciesPhotoRepository.resolveLocalPhotoFile(appContext, savedEntity.cachedImageUri) != null
                if (selectedCandidate != null && (!hasVerifiedLocalPhoto || userSelectedCandidate)) {
                    launch {
                        photoRepository.downloadAndCacheCandidate(
                            species = savedEntity,
                            candidate = selectedCandidate,
                            verified = userSelectedCandidate
                        )
                    }
                } else if (selectedCandidate == null &&
                    !hadPhotoError &&
                    SpeciesPhotoRepository.resolveLocalPhotoFile(appContext, savedEntity.cachedImageUri) == null
                ) {
                    launch {
                        val candidates = photoRepository.fetchCandidates(scientificName = trimmedScientific)
                            .getOrNull()
                            .orEmpty()
                        candidates.firstOrNull()?.let { topCandidate ->
                            photoRepository.downloadAndCacheCandidate(
                                species = savedEntity,
                                candidate = topCandidate,
                                verified = false
                            )
                        }
                    }
                }
            } finally {
                setSaving(false)
            }
        }
    }

    fun prefetchMissingPhotos() {
        photoRepository.launchPrefetchMissingPhotos(viewModelScope, userInitiated = true)
    }

    fun cancelPrefetchMissingPhotos() {
        photoRepository.cancelPrefetch()
    }

    fun addSpeciesToTank(
        tankId: Long,
        species: SpeciesEntity,
        quantity: Int,
        sizeStage: SizeStage
    ) {
        viewModelScope.launch {
            repository.addSpeciesToTank(
                tankId = tankId,
                speciesId = species.id,
                quantity = quantity.coerceAtLeast(1),
                sizeStage = sizeStage
            )
            snackbarMessage.value = "Added $quantity × ${species.commonName} to tank."
        }
    }

    fun addCustomSpecies(
        commonName: String,
        scientificName: String,
        category: SpeciesCategory,
        adultSizeIn: Double,
        baseBioloadScore: Double,
        filtrationOffsetScore: Double,
        growthRate: GrowthRate
    ) {
        val normalizedCommon = SpeciesNameNormalizer.normalizeCommonName(commonName)
        val normalizedScientific = SpeciesNameNormalizer.normalizeScientificName(scientificName)
        if (normalizedCommon.isBlank() || normalizedScientific.isBlank()) return
        viewModelScope.launch {
            repository.addCustomSpecies(
                SpeciesEntity(
                    commonName = normalizedCommon,
                    scientificName = normalizedScientific,
                    category = category,
                    adultSizeIn = adultSizeIn.coerceAtLeast(0.2),
                    baseBioloadScore = if (category == SpeciesCategory.PLANT) 0.0 else baseBioloadScore.coerceAtLeast(0.1),
                    filtrationOffsetScore = if (category == SpeciesCategory.PLANT) filtrationOffsetScore.coerceAtLeast(0.1) else 0.0,
                    growthRate = growthRate
                )
            )
            if (selectedCategory.value != null && selectedCategory.value != category) {
                selectedCategory.value = category
            }
            snackbarMessage.value = "Added $normalizedCommon to species catalog."
        }
    }

    fun openExternalImportDialog(initialUrl: String = "") {
        externalImportJob?.cancel()
        externalImportJob = null
        externalImportDialog.value = ExternalImportDialogState(
            isOpen = true,
            urlInput = initialUrl.trim(),
            isImporting = false,
            errorMessage = null
        )
    }

    fun onExternalImportUrlChange(url: String) {
        externalImportDialog.update { state ->
            state.copy(urlInput = url, errorMessage = null)
        }
    }

    fun dismissExternalImportDialog() {
        externalImportJob?.cancel()
        externalImportJob = null
        externalImportDialog.value = ExternalImportDialogState()
    }

    fun submitExternalImportUrl() {
        val importer = externalSpeciesImporter
        if (importer == null) {
            externalImportDialog.update {
                it.copy(errorMessage = "URL importer is unavailable.")
            }
            return
        }
        val urlInput = externalImportDialog.value.urlInput.trim()
        if (urlInput.isEmpty()) {
            externalImportDialog.update {
                it.copy(errorMessage = "Enter a species page URL to import.")
            }
            return
        }

        externalImportJob?.cancel()
        externalImportDialog.update {
            it.copy(isImporting = true, errorMessage = null)
        }
        externalImportJob = viewModelScope.launch {
            val result = importer.importFromUrl(urlInput)
            result.fold(
                onSuccess = { draft ->
                    externalImportDialog.value = ExternalImportDialogState()
                    externalImportDraft.value = draft
                },
                onFailure = { error ->
                    externalImportDialog.update { state ->
                        state.copy(
                            isImporting = false,
                            errorMessage = error.localizedMessage ?: "Failed to import species from URL."
                        )
                    }
                }
            )
        }
    }

    fun dismissExternalImportDraft() {
        externalImportDraft.value = null
    }

    fun saveExternalImportEntry(
        commonName: String,
        scientificName: String,
        category: SpeciesCategory,
        adultSizeIn: Double,
        baseBioloadScore: Double,
        filtrationOffsetScore: Double,
        growthRate: GrowthRate,
        tempMinF: Double?,
        tempMaxF: Double?,
        phMin: Double?,
        phMax: Double?,
        ghMin: Double?,
        ghMax: Double?,
        khMin: Double?,
        khMax: Double?
    ) {
        val normalizedCommon = SpeciesNameNormalizer.normalizeCommonName(commonName)
        val normalizedScientific = SpeciesNameNormalizer.normalizeScientificName(scientificName)
        if (normalizedCommon.isBlank() || normalizedScientific.isBlank()) return

        val draftSnapshot = externalImportDraft.value
        val imageUrl = draftSnapshot?.imageUrl?.takeIf { it.isNotBlank() }
        val sourceUrl = draftSnapshot?.sourceUrl.orEmpty()
        val sourceHost = sourceUrl.toHttpUrlOrNull()?.host?.removePrefix("www.") ?: "External URL"

        val entity = SpeciesEntity(
            commonName = normalizedCommon,
            scientificName = normalizedScientific,
            category = category,
            adultSizeIn = adultSizeIn.coerceAtLeast(0.2),
            baseBioloadScore = if (category == SpeciesCategory.PLANT) 0.0 else baseBioloadScore.coerceAtLeast(0.1),
            filtrationOffsetScore = if (category == SpeciesCategory.PLANT) filtrationOffsetScore.coerceAtLeast(0.1) else 0.0,
            growthRate = growthRate,
            tempMinF = tempMinF,
            tempMaxF = tempMaxF,
            phMin = phMin,
            phMax = phMax,
            ghMin = ghMin,
            ghMax = ghMax,
            khMin = khMin,
            khMax = khMax
        )

        isSavingExternalSpecies.value = true
        viewModelScope.launch {
            try {
                val savedId = repository.addCustomSpecies(entity)
                val savedEntity = repository.getSpeciesById(savedId) ?: entity.copy(id = savedId)
                if (selectedCategory.value != null && selectedCategory.value != category) {
                    selectedCategory.value = category
                }
                externalImportDraft.value = null
                snackbarMessage.value = "Imported $normalizedCommon to species catalog."

                if (imageUrl != null) {
                    launch {
                        val candidate = SpeciesPhotoCandidate(
                            id = "import_${savedEntity.id}",
                            imageUrl = imageUrl,
                            previewUrl = imageUrl,
                            sourceName = sourceHost,
                            attribution = sourceUrl.ifBlank { sourceHost },
                            license = "Imported",
                            matchedTaxon = normalizedScientific
                        )
                        val downloadResult = photoRepository.downloadAndCacheCandidate(
                            species = savedEntity,
                            candidate = candidate,
                            verified = true,
                            userAgent = ExternalSpeciesImporter.BROWSER_USER_AGENT,
                            referer = sourceUrl.ifBlank { null }
                        )
                        if (downloadResult.isFailure) {
                            snackbarMessage.value =
                                "Saved $normalizedCommon, but photo couldn't be cached offline."
                        }
                    }
                }
            } finally {
                isSavingExternalSpecies.value = false
            }
        }
    }

    fun openPhotoPicker(species: SpeciesEntity) {
        photoPickerState.value = PhotoPickerUiState(species = species)
        refreshPhotoCandidates()
    }

    fun refreshPhotoCandidates() {
        val current = photoPickerState.value ?: return
        photoPickerState.update {
            it?.copy(isFetchingCandidates = true, errorMessage = null, infoMessage = null)
        }
        viewModelScope.launch {
            val result = photoRepository.fetchCandidates(
                scientificName = current.species.scientificName,
                commonName = current.species.commonName
            )
            result.fold(
                onSuccess = { candidates ->
                    photoPickerState.update { state ->
                        state?.copy(
                            isFetchingCandidates = false,
                            candidates = candidates,
                            infoMessage = if (candidates.isEmpty()) {
                                "No API results found for ${current.species.scientificName} or ${current.species.commonName}. You can still pick a local photo."
                            } else {
                                null
                            }
                        )
                    }
                },
                onFailure = { error ->
                    photoPickerState.update { state ->
                        state?.copy(
                            isFetchingCandidates = false,
                            errorMessage = error.localizedMessage ?: "Lookup failed (offline?)."
                        )
                    }
                }
            )
        }
    }

    fun selectPhotoCandidate(candidate: SpeciesPhotoCandidate) {
        val current = photoPickerState.value ?: return
        photoPickerState.update { it?.copy(isSavingPhoto = true, errorMessage = null) }
        viewModelScope.launch {
            val result = photoRepository.downloadAndVerifyCandidate(current.species, candidate)
            result.fold(
                onSuccess = { updated ->
                    photoPickerState.update { state ->
                        state?.copy(
                            species = updated,
                            isSavingPhoto = false,
                            infoMessage = "Cached & verified from ${candidate.sourceName}."
                        )
                    }
                },
                onFailure = { error ->
                    photoPickerState.update { state ->
                        state?.copy(
                            isSavingPhoto = false,
                            errorMessage = error.localizedMessage ?: "Could not cache selected photo."
                        )
                    }
                }
            )
        }
    }

    fun importLocalPhoto(uri: Uri) {
        val current = photoPickerState.value ?: return
        photoPickerState.update { it?.copy(isSavingPhoto = true, errorMessage = null) }
        viewModelScope.launch {
            val result = photoRepository.importLocalPhoto(current.species, uri)
            result.fold(
                onSuccess = { updated ->
                    photoPickerState.update { state ->
                        state?.copy(
                            species = updated,
                            isSavingPhoto = false,
                            infoMessage = "Saved & verified local photo offline."
                        )
                    }
                },
                onFailure = { error ->
                    photoPickerState.update { state ->
                        state?.copy(
                            isSavingPhoto = false,
                            errorMessage = error.localizedMessage ?: "Failed to import local photo."
                        )
                    }
                }
            )
        }
    }

    fun togglePhotoVerified(species: SpeciesEntity, verified: Boolean) {
        viewModelScope.launch {
            photoRepository.setPhotoVerified(species.id, verified)
            photoPickerState.update { state ->
                state?.copy(
                    species = state.species.copy(photoVerified = verified),
                    infoMessage = if (verified) "Photo marked verified." else "Photo marked unverified."
                )
            }
        }
    }

    fun clearPhoto(species: SpeciesEntity) {
        viewModelScope.launch {
            photoRepository.clearPhoto(species)
            photoPickerState.update { state ->
                state?.copy(
                    species = state.species.copy(
                        cachedImageUri = null,
                        photoSource = null,
                        photoVerified = false
                    ),
                    infoMessage = "Cleared cached photo."
                )
            }
        }
    }

    fun renameSpecies(species: SpeciesEntity, newName: String) {
        viewModelScope.launch {
            val result = repository.renameSpecies(species.id, newName)
            result.fold(
                onSuccess = { trimmed ->
                    photoPickerState.update { state ->
                        if (state?.species?.id == species.id) {
                            state.copy(
                                species = state.species.copy(commonName = trimmed),
                                errorMessage = null,
                                infoMessage = "Renamed to \"$trimmed\"."
                            )
                        } else {
                            state
                        }
                    }
                    snackbarMessage.value = "Renamed to \"$trimmed\"."
                },
                onFailure = { error ->
                    val message = error.localizedMessage ?: "Could not rename species."
                    photoPickerState.update { state ->
                        if (state?.species?.id == species.id) {
                            state.copy(errorMessage = message)
                        } else {
                            state
                        }
                    }
                    snackbarMessage.value = message
                }
            )
        }
    }

    fun deleteSpeciesByIds(ids: List<Long>) {
        val uniqueIds = ids.distinct()
        if (uniqueIds.isEmpty()) return
        val inUseCount = uniqueIds.count { !uiState.value.speciesTankUsage[it].isNullOrEmpty() }
        viewModelScope.launch {
            val singleName = if (uniqueIds.size == 1) {
                repository.getSpeciesById(uniqueIds.first())?.commonName
            } else {
                null
            }
            val deletedCount = repository.deleteSpeciesByIds(
                ids = uniqueIds,
                photosDir = File(appContext.filesDir, SpeciesPhotoRepository.SPECIES_PHOTOS_DIR_NAME)
            )
            if (deletedCount > 0) {
                val activePickerId = photoPickerState.value?.species?.id
                if (activePickerId != null && activePickerId in uniqueIds) {
                    photoPickerState.value = null
                }
                val baseMessage = when {
                    deletedCount == 1 && !singleName.isNullOrBlank() -> "Deleted $singleName"
                    deletedCount == 1 -> "Deleted 1 species"
                    else -> "Deleted $deletedCount species"
                }
                snackbarMessage.value = if (inUseCount > 0) {
                    "$baseMessage and removed from tank(s)."
                } else {
                    "$baseMessage."
                }
            }
        }
    }

    fun closePhotoPicker() {
        photoPickerState.value = null
    }

    fun consumeSnackbar() {
        snackbarMessage.value = null
    }

    private data class TankBundle(
        val tanks: List<TankEntity>,
        val activeTankId: Long?,
        val allStock: List<TankStockEntity>
    )

    private data class FilterBundle(
        val query: String,
        val category: SpeciesCategory?,
        val picker: PhotoPickerUiState?,
        val prefetch: PhotoPrefetchProgress,
        val snackbar: String?
    )

    private data class FishBaseSearchState(
        val results: List<FishBaseSpecies> = emptyList(),
        val isSearching: Boolean = false,
        val errorMessage: String? = null
    )

    private data class FishBaseBundle(
        val searchState: FishBaseSearchState,
        val draft: FishBaseEntryDraft?,
        val isSaving: Boolean
    )

    private data class PlantSearchState(
        val results: List<PlantCatalogItem> = emptyList(),
        val isSearching: Boolean = false,
        val errorMessage: String? = null
    )

    private data class PlantBundle(
        val searchState: PlantSearchState,
        val draft: PlantEntryDraft?,
        val isSaving: Boolean
    )

    private data class ExternalImportBundle(
        val dialog: ExternalImportDialogState,
        val draft: ImportedSpeciesDraft?,
        val isSaving: Boolean
    )

    private data class CatalogDraftsBundle(
        val fishBase: FishBaseBundle,
        val plant: PlantBundle,
        val externalImport: ExternalImportBundle
    )

    companion object {
        private const val FISHBASE_SEARCH_DEBOUNCE_MS = 120L
        private const val DEFAULT_PLANT_HEIGHT_IN = 6.0

        fun filterSpecies(
            allSpecies: List<SpeciesEntity>,
            query: String,
            category: SpeciesCategory?
        ): List<SpeciesEntity> {
            val trimmed = query.trim()
            return allSpecies.filter { species ->
                val categoryMatch = category == null || species.category == category
                val queryMatch = trimmed.isEmpty() ||
                    species.commonName.contains(trimmed, ignoreCase = true) ||
                    species.scientificName.contains(trimmed, ignoreCase = true)
                categoryMatch && queryMatch
            }
        }
    }
}
