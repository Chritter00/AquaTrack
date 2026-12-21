package com.chrittershomelab.aquarium.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.remote.ImportedSpeciesDraft
import com.chrittershomelab.aquarium.domain.HardnessUnit
import com.chrittershomelab.aquarium.domain.SpeciesCompatibility
import com.chrittershomelab.aquarium.domain.model.FishBaseSpecies
import com.chrittershomelab.aquarium.domain.model.GrowthRate
import com.chrittershomelab.aquarium.domain.model.PlantCatalogItem
import com.chrittershomelab.aquarium.domain.model.PlantNutrients
import com.chrittershomelab.aquarium.domain.model.SizeStage
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.domain.model.SpeciesPhotoCandidate
import com.chrittershomelab.aquarium.ui.components.PhotoVerifyPickerSheet
import com.chrittershomelab.aquarium.ui.components.SpeciesCareProfileSection
import com.chrittershomelab.aquarium.ui.components.SpeciesCompatibilityBadge
import com.chrittershomelab.aquarium.ui.components.SpeciesThumbnail
import com.chrittershomelab.aquarium.ui.components.StatusBadge
import com.chrittershomelab.aquarium.ui.theme.AquaTrackThemeTokens
import com.chrittershomelab.aquarium.ui.viewmodel.ExternalImportDialogState
import com.chrittershomelab.aquarium.ui.viewmodel.FishBaseEntryDraft
import com.chrittershomelab.aquarium.ui.viewmodel.PlantEntryDraft
import com.chrittershomelab.aquarium.ui.viewmodel.SpeciesCatalogUiState
import java.util.Locale
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@Composable
fun SpeciesCatalogScreen(
    uiState: SpeciesCatalogUiState,
    onSearchQueryChange: (String) -> Unit,
    onCategorySelected: (SpeciesCategory?) -> Unit,
    onPrefetchMissingPhotos: () -> Unit,
    onCancelPrefetch: () -> Unit,
    onOpenSettingsSheet: () -> Unit,
    onAddToTank: (Long, SpeciesEntity, Int, SizeStage) -> Unit,
    onAddCustomSpecies: (String, String, SpeciesCategory, Double, Double, Double, GrowthRate) -> Unit,
    onFishBaseSpeciesClick: (FishBaseSpecies) -> Unit,
    onRetryFishBasePhotoFetch: (String) -> Unit,
    onSelectFishBasePhotoCandidate: (SpeciesPhotoCandidate) -> Unit,
    onSaveFishBaseSpecies: (String, String, SpeciesCategory, Double, Double, Double, GrowthRate) -> Unit,
    onDismissFishBaseDraft: () -> Unit,
    onPlantSpeciesClick: (PlantCatalogItem) -> Unit,
    onRetryPlantPhotoFetch: (String) -> Unit,
    onSelectPlantPhotoCandidate: (SpeciesPhotoCandidate) -> Unit,
    onSavePlantSpecies: (String, String, SpeciesCategory, Double, Double, Double, GrowthRate) -> Unit,
    onDismissPlantDraft: () -> Unit,
    onOpenImportUrlDialog: (String) -> Unit = {},
    onImportUrlChange: (String) -> Unit = {},
    onSubmitImportUrl: () -> Unit = {},
    onDismissImportUrlDialog: () -> Unit = {},
    onSaveImportedSpecies: (
        String, String, SpeciesCategory, Double, Double, Double, GrowthRate,
        Double?, Double?, Double?, Double?, Double?, Double?, Double?, Double?
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onDismissImportedDraft: () -> Unit = {},
    onOpenPhotoPicker: (SpeciesEntity) -> Unit,
    onRefreshPhotoCandidates: () -> Unit,
    onSelectPhotoCandidate: (SpeciesPhotoCandidate) -> Unit,
    onImportLocalPhoto: (Uri) -> Unit,
    onTogglePhotoVerified: (SpeciesEntity, Boolean) -> Unit,
    onClearPhoto: (SpeciesEntity) -> Unit,
    onRenameSpecies: (SpeciesEntity, String) -> Unit,
    onDeleteSpecies: (List<Long>) -> Unit,
    onClosePhotoPicker: () -> Unit,
    onConsumeSnackbar: () -> Unit,
    contentPadding: PaddingValues,
    hardnessUnit: HardnessUnit = HardnessUnit.DEGREE_D
) {
    var speciesForAddDialog by remember { mutableStateOf<SpeciesEntity?>(null) }
    var showCustomSpeciesDialog by remember { mutableStateOf(false) }
    var showAddSpeciesMenu by remember { mutableStateOf(false) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedSpeciesIds by remember { mutableStateOf(emptySet<Long>()) }
    var speciesPendingDelete by remember { mutableStateOf<List<SpeciesEntity>>(emptyList()) }
    val snackbarHostState = remember { SnackbarHostState() }

    val visibleSpeciesIds = remember(uiState.speciesList) {
        uiState.speciesList.map { it.id }.toSet()
    }
    val allVisibleSelected = visibleSpeciesIds.isNotEmpty() &&
        visibleSpeciesIds.all { it in selectedSpeciesIds }
    val showClearAction = allVisibleSelected || (visibleSpeciesIds.isEmpty() && selectedSpeciesIds.isNotEmpty())

    LaunchedEffect(uiState.allSpeciesById) {
        val pruned = selectedSpeciesIds.filterTo(LinkedHashSet()) { it in uiState.allSpeciesById }
        if (pruned.size != selectedSpeciesIds.size) {
            selectedSpeciesIds = pruned
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            onConsumeSnackbar()
        }
    }

    BackHandler(enabled = isSelectionMode) {
        isSelectionMode = false
        selectedSpeciesIds = emptySet()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = isSelectionMode,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                SpeciesSelectionTopBar(
                    selectedCount = selectedSpeciesIds.size,
                    showClear = showClearAction,
                    canToggle = visibleSpeciesIds.isNotEmpty() || selectedSpeciesIds.isNotEmpty(),
                    topInsetPadding = contentPadding.calculateTopPadding(),
                    onExitSelection = {
                        isSelectionMode = false
                        selectedSpeciesIds = emptySet()
                    },
                    onToggleSelectAll = {
                        selectedSpeciesIds = if (showClearAction) {
                            emptySet()
                        } else {
                            selectedSpeciesIds + visibleSpeciesIds
                        }
                    },
                    onDeleteClick = {
                        val targets = selectedSpeciesIds.mapNotNull { uiState.allSpeciesById[it] }
                        if (targets.isNotEmpty()) {
                            speciesPendingDelete = targets
                        }
                    }
                )
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .imePadding(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = if (isSelectionMode) 12.dp else contentPadding.calculateTopPadding() + 12.dp,
                    bottom = contentPadding.calculateBottomPadding() + 20.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Species Catalog", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            text = "${uiState.totalCatalogCount - uiState.missingPhotoCount}/${uiState.totalCatalogCount} photos cached offline • Wikimedia & iNaturalist",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onOpenSettingsSheet) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Settings & Photo Cache",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box {
                            TextButton(onClick = { showAddSpeciesMenu = true }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add")
                            }
                            DropdownMenu(
                                expanded = showAddSpeciesMenu,
                                onDismissRequest = { showAddSpeciesMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Add Custom Species") },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Add, contentDescription = null)
                                    },
                                    onClick = {
                                        showAddSpeciesMenu = false
                                        showCustomSpeciesDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Import from URL") },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Link, contentDescription = null)
                                    },
                                    onClick = {
                                        showAddSpeciesMenu = false
                                        val prefill = uiState.searchQuery.trim().takeIf { looksLikeUrlHint(it) }.orEmpty()
                                        onOpenImportUrlDialog(prefill)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.missingPhotoCount > 0 || uiState.prefetchProgress.isRunning || uiState.prefetchProgress.statusMessage != null) {
                item(key = "photo_prefetch_banner") {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val titleText = when {
                                uiState.prefetchProgress.isRunning ->
                                    uiState.prefetchProgress.statusMessage ?: "Caching species photos..."
                                uiState.missingPhotoCount > 0 ->
                                    "${uiState.missingPhotoCount} species missing local photo"
                                else -> "All ${uiState.totalCatalogCount} species photos cached"
                            }
                            val subtitleText = when {
                                uiState.prefetchProgress.isRunning ->
                                    uiState.prefetchProgress.currentSpeciesName?.let { "Fetching $it..." }
                                        ?: "Querying iNaturalist & Wikimedia Commons"
                                !uiState.prefetchProgress.statusMessage.isNullOrBlank() ->
                                    uiState.prefetchProgress.statusMessage
                                else -> "Saved persistently in filesDir/species_photos"
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(text = titleText, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = subtitleText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (uiState.prefetchProgress.isRunning && uiState.prefetchProgress.totalCount > 0) {
                                LinearProgressIndicator(
                                    progress = {
                                        (uiState.prefetchProgress.completedCount.toFloat() /
                                            uiState.prefetchProgress.totalCount.toFloat()).coerceIn(0f, 1f)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            if (uiState.prefetchProgress.isRunning) {
                                OutlinedButton(
                                    onClick = onCancelPrefetch,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Stop Prefetch")
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = onPrefetchMissingPhotos,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Prefetch Missing Photos")
                                }
                            }
                        }
                    }
                }
            }

            item {
                val searchPlaceholder = when (uiState.selectedCategory) {
                    SpeciesCategory.FISH -> "Search catalog or FishBase (names, synonyms)..."
                    SpeciesCategory.PLANT -> "Search catalog or plants (names, synonyms)..."
                    else -> "Search catalog, FishBase, or plants..."
                }
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text(searchPlaceholder) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = uiState.selectedCategory == null,
                            onClick = { onCategorySelected(null) },
                            label = { Text("All") }
                        )
                    }
                    items(SpeciesCategory.entries) { category ->
                        FilterChip(
                            selected = uiState.selectedCategory == category,
                            onClick = {
                                onCategorySelected(
                                    if (uiState.selectedCategory == category) null else category
                                )
                            },
                            label = { Text(category.displayName) }
                        )
                    }
                }
            }

            val trimmedQuery = uiState.searchQuery.trim()
            val fishBaseCompatibleCategory =
                uiState.selectedCategory == null || uiState.selectedCategory == SpeciesCategory.FISH
            val plantsCompatibleCategory =
                uiState.selectedCategory == null || uiState.selectedCategory == SpeciesCategory.PLANT
            val showFishBaseSection = trimmedQuery.isNotEmpty() &&
                fishBaseCompatibleCategory &&
                (
                    uiState.isSearchingFishBase ||
                        uiState.fishBaseResults.isNotEmpty() ||
                        uiState.fishBaseSearchError != null
                    )
            val showPlantDbSection = trimmedQuery.isNotEmpty() &&
                plantsCompatibleCategory &&
                (
                    uiState.isSearchingPlants ||
                        uiState.plantResults.isNotEmpty() ||
                        uiState.plantSearchError != null
                    )
            val showOfflineDbSections = showFishBaseSection || showPlantDbSection

            if (uiState.isLoading) {
                item(key = "catalog_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else {
                if (uiState.speciesList.isNotEmpty()) {
                    if (showOfflineDbSections) {
                        item(key = "local_catalog_header") {
                            Text(
                                text = "Local Catalog (${uiState.speciesList.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    items(uiState.speciesList, key = { "local_${it.id}" }) { species ->
                        SpeciesCatalogCard(
                            species = species,
                            hasTank = uiState.selectedTank != null,
                            compatibility = uiState.speciesCompatibility[species.id],
                            isSelectionMode = isSelectionMode,
                            isSelected = species.id in selectedSpeciesIds,
                            onToggleSelection = {
                                selectedSpeciesIds = if (species.id in selectedSpeciesIds) {
                                    selectedSpeciesIds - species.id
                                } else {
                                    selectedSpeciesIds + species.id
                                }
                            },
                            onEnterSelectionMode = {
                                isSelectionMode = true
                                selectedSpeciesIds = selectedSpeciesIds + species.id
                            },
                            onAddToTankClick = { speciesForAddDialog = species },
                            onVerifyPhotoClick = { onOpenPhotoPicker(species) },
                            hardnessUnit = hardnessUnit
                        )
                    }
                } else if (showOfflineDbSections) {
                    item(key = "local_no_matches_note") {
                        Text(
                            text = "No local catalog matches for \"$trimmedQuery\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    item(key = "catalog_empty") {
                        SpeciesEmptyStateCard(
                            searchQuery = uiState.searchQuery,
                            selectedCategory = uiState.selectedCategory,
                            onClearFilters = {
                                onSearchQueryChange("")
                                onCategorySelected(null)
                            },
                            onAddCustomClick = { showCustomSpeciesDialog = true },
                            onImportFromUrlClick = {
                                val prefill = uiState.searchQuery.trim().takeIf { looksLikeUrlHint(it) }.orEmpty()
                                onOpenImportUrlDialog(prefill)
                            }
                        )
                    }
                }

                if (showFishBaseSection) {
                    item(key = "fishbase_section_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Add from FishBase",
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (uiState.isSearchingFishBase) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Searching...",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                val count = uiState.fishBaseResults.size
                                Text(
                                    text = "$count ${if (count == 1) "match" else "matches"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    uiState.fishBaseSearchError?.let { errorMsg ->
                        item(key = "fishbase_error") {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer
                                )
                            ) {
                                Text(
                                    text = errorMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    items(uiState.fishBaseResults, key = { "fb_${it.specCode}" }) { fbSpecies ->
                        FishBaseResultCard(
                            species = fbSpecies,
                            inLocalCatalog = uiState.localScientificNames.contains(
                                fbSpecies.scientificName.trim().lowercase()
                            ),
                            onClick = { onFishBaseSpeciesClick(fbSpecies) }
                        )
                    }
                }

                if (showPlantDbSection) {
                    item(key = "plantdb_section_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Add from AquariumPlantDB",
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (uiState.isSearchingPlants) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Searching...",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                val count = uiState.plantResults.size
                                Text(
                                    text = "$count ${if (count == 1) "match" else "matches"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    uiState.plantSearchError?.let { errorMsg ->
                        item(key = "plantdb_error") {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer
                                )
                            ) {
                                Text(
                                    text = errorMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    items(uiState.plantResults, key = { "plant_${it.slug}" }) { plant ->
                        PlantResultCard(
                            plant = plant,
                            inLocalCatalog = uiState.localScientificNames.contains(
                                plant.fullScientificName.trim().lowercase()
                            ),
                            onClick = { onPlantSpeciesClick(plant) }
                        )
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

    speciesForAddDialog?.let { targetSpecies ->
        AddSpeciesToTankDialog(
            species = targetSpecies,
            tanks = uiState.tanks,
            defaultTank = uiState.selectedTank,
            onDismiss = { speciesForAddDialog = null },
            onConfirm = { tankId, qty, stage ->
                onAddToTank(tankId, targetSpecies, qty, stage)
                speciesForAddDialog = null
            }
        )
    }

    if (showCustomSpeciesDialog) {
        AddCustomSpeciesDialog(
            onDismiss = { showCustomSpeciesDialog = false },
            onSave = { common, scientific, category, size, bioload, offset, growth ->
                onAddCustomSpecies(common, scientific, category, size, bioload, offset, growth)
                showCustomSpeciesDialog = false
            }
        )
    }

    uiState.fishBaseDraft?.let { draft ->
        AddCustomSpeciesDialog(
            fishBaseDraft = draft,
            isSaving = uiState.isSavingFishBaseSpecies,
            onRetryDraftPhoto = onRetryFishBasePhotoFetch,
            onSelectDraftCandidate = onSelectFishBasePhotoCandidate,
            onDismiss = onDismissFishBaseDraft,
            onSave = onSaveFishBaseSpecies
        )
    }

    uiState.plantDraft?.let { draft ->
        AddCustomSpeciesDialog(
            plantDraft = draft,
            isSaving = uiState.isSavingPlantSpecies,
            hardnessUnit = hardnessUnit,
            onRetryDraftPhoto = onRetryPlantPhotoFetch,
            onSelectDraftCandidate = onSelectPlantPhotoCandidate,
            onDismiss = onDismissPlantDraft,
            onSave = onSavePlantSpecies
        )
    }

    if (uiState.externalImportDialog.isOpen) {
        ImportSpeciesUrlDialog(
            state = uiState.externalImportDialog,
            onUrlChange = onImportUrlChange,
            onSubmit = onSubmitImportUrl,
            onDismiss = onDismissImportUrlDialog
        )
    }

    uiState.externalImportDraft?.let { draft ->
        AddCustomSpeciesDialog(
            externalImportDraft = draft,
            isSaving = uiState.isSavingExternalSpecies,
            onDismiss = onDismissImportedDraft,
            onSave = { _, _, _, _, _, _, _ -> },
            onSaveImported = onSaveImportedSpecies
        )
    }

    uiState.photoPickerState?.let { pickerState ->
        PhotoVerifyPickerSheet(
            state = pickerState,
            onDismiss = onClosePhotoPicker,
            onRefreshCandidates = onRefreshPhotoCandidates,
            onSelectCandidate = onSelectPhotoCandidate,
            onImportLocalPhoto = onImportLocalPhoto,
            onToggleVerified = onTogglePhotoVerified,
            onClearPhoto = onClearPhoto,
            onRenameSpecies = onRenameSpecies,
            onDeleteSpecies = { speciesToDelete ->
                speciesPendingDelete = listOf(speciesToDelete)
            }
        )
    }

    if (speciesPendingDelete.isNotEmpty()) {
        ConfirmDeleteSpeciesDialog(
            speciesToDelete = speciesPendingDelete,
            speciesTankUsage = uiState.speciesTankUsage,
            onDismiss = { speciesPendingDelete = emptyList() },
            onConfirm = {
                val idsToDelete = speciesPendingDelete.map { it.id }
                onDeleteSpecies(idsToDelete)
                speciesPendingDelete = emptyList()
                if (isSelectionMode) {
                    selectedSpeciesIds = emptySet()
                    isSelectionMode = false
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpeciesEmptyStateCard(
    searchQuery: String,
    selectedCategory: SpeciesCategory?,
    onClearFilters: () -> Unit,
    onAddCustomClick: () -> Unit,
    onImportFromUrlClick: () -> Unit
) {
    val trimmedQuery = searchQuery.trim()
    val detailText = when {
        trimmedQuery.isNotEmpty() && selectedCategory != null ->
            "No ${selectedCategory.displayName.lowercase()} species matched \"$trimmedQuery\"."
        trimmedQuery.isNotEmpty() ->
            "No local, FishBase, or plant matches for \"$trimmedQuery\"."
        selectedCategory != null ->
            "No ${selectedCategory.displayName.lowercase()} species in your catalog yet."
        else ->
            "Your species catalog is currently empty."
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.SearchOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = "No matches found",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Text(
                text = detailText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (trimmedQuery.isNotEmpty() || selectedCategory != null) {
                    OutlinedButton(onClick = onClearFilters) {
                        Text("Clear filters")
                    }
                }
                FilledTonalButton(onClick = onImportFromUrlClick) {
                    Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import from URL")
                }
                OutlinedButton(onClick = onAddCustomClick) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Custom")
                }
            }
        }
    }
}

private fun looksLikeUrlHint(text: String): Boolean {
    val trimmed = text.trim()
    if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return false
    return trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true) ||
        trimmed.contains('.')
}

@Composable
private fun ImportSpeciesUrlDialog(
    state: ExternalImportDialogState,
    onUrlChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = { if (!state.isImporting) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Link,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text("Import from URL")
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Paste a species profile link from an aquarium database to pre-fill details when it isn't in FishBase.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = state.urlInput,
                    onValueChange = onUrlChange,
                    label = { Text("Species page URL") },
                    placeholder = { Text("database.lilyichthyology.com/fish/...") },
                    singleLine = true,
                    enabled = !state.isImporting,
                    isError = state.errorMessage != null,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = KeyboardActions(
                        onGo = {
                            if (!state.isImporting && state.urlInput.isNotBlank()) {
                                onSubmit()
                            }
                        }
                    ),
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (state.urlInput.isNotEmpty() && !state.isImporting) {
                                IconButton(onClick = { onUrlChange("") }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Clear,
                                        contentDescription = "Clear URL",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            IconButton(
                                enabled = !state.isImporting,
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val clipText = clipboard?.primaryClip
                                        ?.takeIf { it.itemCount > 0 }
                                        ?.getItemAt(0)
                                        ?.coerceToText(context)
                                        ?.toString()
                                        ?.trim()
                                    if (!clipText.isNullOrEmpty()) {
                                        onUrlChange(clipText)
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = "Paste URL",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                state.errorMessage?.let { errorMsg ->
                    Text(
                        text = errorMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !state.isImporting && state.urlInput.isNotBlank(),
                onClick = onSubmit
            ) {
                if (state.isImporting) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Importing...")
                } else {
                    Text("Import")
                }
            }
        },
        dismissButton = {
            TextButton(
                enabled = !state.isImporting,
                onClick = onDismiss
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun SpeciesSelectionTopBar(
    selectedCount: Int,
    showClear: Boolean,
    canToggle: Boolean,
    topInsetPadding: Dp,
    onExitSelection: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onDeleteClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = topInsetPadding)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onExitSelection) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Exit selection mode"
                )
            }
            Text(
                text = "$selectedCount selected",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp)
            )
            TextButton(
                onClick = onToggleSelectAll,
                enabled = canToggle
            ) {
                Text(
                    text = if (showClear) "Clear" else "Select All",
                    maxLines = 1
                )
            }
            TextButton(
                onClick = onDeleteClick,
                enabled = selectedCount > 0,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(text = "Delete", maxLines = 1)
            }
        }
    }
}

@Composable
private fun ConfirmDeleteSpeciesDialog(
    speciesToDelete: List<SpeciesEntity>,
    speciesTankUsage: Map<Long, List<String>>,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val inUseEntries = remember(speciesToDelete, speciesTankUsage) {
        speciesToDelete.mapNotNull { species ->
            val tankNames = speciesTankUsage[species.id].orEmpty()
            if (tankNames.isNotEmpty()) species to tankNames else null
        }
    }
    val hasInUse = inUseEntries.isNotEmpty()
    val title = if (speciesToDelete.size == 1) {
        "Delete ${speciesToDelete.first().commonName}?"
    } else {
        "Delete ${speciesToDelete.size} species?"
    }
    val baseMessage = if (speciesToDelete.size == 1) {
        "This will remove the entry from your local catalog and delete its cached photo if no other entry uses it."
    } else {
        "This will remove ${speciesToDelete.size} entries from your local catalog and delete their cached photos if no other entry uses them."
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = if (hasInUse) {
            {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            }
        } else {
            {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            }
        },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = baseMessage,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (hasInUse) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val warningHeader = if (inUseEntries.size == 1) {
                                "1 species is currently assigned to a tank and will be removed from it:"
                            } else {
                                "${inUseEntries.size} species are currently assigned to tanks and will be removed from them:"
                            }
                            Text(
                                text = warningHeader,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            val displayed = inUseEntries.take(5)
                            displayed.forEach { (species, tankNames) ->
                                Text(
                                    text = "• ${species.commonName} (${tankNames.joinToString(", ")})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            val remaining = inUseEntries.size - displayed.size
                            if (remaining > 0) {
                                Text(
                                    text = "• +$remaining more...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
                Text(
                    text = "This action cannot be undone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text(if (hasInUse) "Remove & Delete" else "Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpeciesCatalogCard(
    species: SpeciesEntity,
    hasTank: Boolean,
    compatibility: SpeciesCompatibility?,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelection: () -> Unit,
    onEnterSelectionMode: () -> Unit,
    onAddToTankClick: () -> Unit,
    onVerifyPhotoClick: () -> Unit,
    hardnessUnit: HardnessUnit = HardnessUnit.DEGREE_D
) {
    val statuses = AquaTrackThemeTokens.statusColors
    val haptics = LocalHapticFeedback.current
    val cardShape = CardDefaults.shape
    val hasCareData = (species.tempMinF != null && species.tempMaxF != null) ||
        (species.phMin != null && species.phMax != null) ||
        (species.ghMin != null && species.ghMax != null) ||
        (species.khMin != null && species.khMax != null) ||
        species.feedingType != null ||
        species.lightDemand != null ||
        species.co2Required != null ||
        species.no3Demand != null ||
        species.po4Demand != null ||
        species.kDemand != null ||
        species.feDemand != null ||
        species.traceDemand != null ||
        species.isFloater ||
        species.isEpiphyte
    var showCareProfile by remember(species.id) { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .combinedClickable(
                onClick = {
                    if (isSelectionMode) {
                        onToggleSelection()
                    } else if (hasCareData) {
                        showCareProfile = !showCareProfile
                    }
                },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (isSelectionMode) {
                        onToggleSelection()
                    } else {
                        onEnterSelectionMode()
                    }
                }
            ),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            }
        ),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isSelectionMode) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onToggleSelection() }
                    )
                }
                SpeciesThumbnail(
                    species = species,
                    size = 64.dp,
                    showPhotoStatusBadge = true,
                    onClick = if (!isSelectionMode) onVerifyPhotoClick else onToggleSelection
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = species.commonName,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        StatusBadge(
                            text = species.category.displayName,
                            palette = when (species.category) {
                                SpeciesCategory.PLANT -> statuses.optimal
                                SpeciesCategory.FISH -> statuses.moderate
                                SpeciesCategory.INVERTEBRATE -> statuses.neutral
                            }
                        )
                    }
                    Text(
                        text = species.scientificName,
                        style = MaterialTheme.typography.bodySmall,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val scoreText = if (species.category == SpeciesCategory.PLANT) {
                        buildString {
                            append("Offset: ${species.filtrationOffsetScore} pts • ${species.growthRate.displayName} growth")
                            species.feedingType?.let { append(" • ${it.shortLabel}") }
                        }
                    } else {
                        "Adult: ${species.adultSizeIn}\" • Bioload: ${species.baseBioloadScore} pts"
                    }
                    Text(
                        text = scoreText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (hasTank && compatibility != null) {
                        SpeciesCompatibilityBadge(
                            compatibility = compatibility,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }

            if (hasCareData && showCareProfile) {
                SpeciesCareProfileSection(
                    species = species,
                    hardnessUnit = hardnessUnit
                )
            } else if (hasCareData && !isSelectionMode) {
                Text(
                    text = if (species.category == SpeciesCategory.PLANT) {
                        "Tap card for Nutrient & Care Profile"
                    } else {
                        "Tap card for Water Parameter Ranges"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onVerifyPhotoClick,
                    enabled = !isSelectionMode,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.ImageSearch, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Verify / Photo")
                }
                FilledTonalButton(
                    onClick = onAddToTankClick,
                    enabled = hasTank && !isSelectionMode,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add to Tank")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddSpeciesToTankDialog(
    species: SpeciesEntity,
    tanks: List<TankEntity>,
    defaultTank: TankEntity?,
    onDismiss: () -> Unit,
    onConfirm: (Long, Int, SizeStage) -> Unit
) {
    var selectedTankId by remember(defaultTank) { mutableStateOf(defaultTank?.id ?: tanks.firstOrNull()?.id) }
    var quantity by remember { mutableIntStateOf(1) }
    var sizeStage by remember { mutableStateOf(SizeStage.ADULT) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add ${species.commonName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Target Aquarium", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tanks.forEach { tank ->
                        FilterChip(
                            selected = selectedTankId == tank.id,
                            onClick = { selectedTankId = tank.id },
                            label = { Text(tank.name) }
                        )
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

                if (species.category != SpeciesCategory.PLANT) {
                    Text("Size Stage", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SizeStage.entries.forEach { stage ->
                            FilterChip(
                                selected = sizeStage == stage,
                                onClick = { sizeStage = stage },
                                label = { Text(stage.displayName) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selectedTankId != null,
                onClick = {
                    selectedTankId?.let { id ->
                        onConfirm(
                            id,
                            quantity,
                            if (species.category == SpeciesCategory.PLANT) SizeStage.ADULT else sizeStage
                        )
                    }
                }
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun FishBaseResultCard(
    species: FishBaseSpecies,
    inLocalCatalog: Boolean,
    onClick: () -> Unit
) {
    val statuses = AquaTrackThemeTokens.statusColors
    val maxInches = species.maxLengthInches()
    val sizeText = if (species.maxLengthCm > 0.0 && maxInches > 0.0) {
        "Max: ${formatOneDecimal(maxInches)}\" (${formatOneDecimal(species.maxLengthCm)} cm)"
    } else {
        "Max length unlisted"
    }

    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = species.displayCommonName,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = species.scientificName,
                        style = MaterialTheme.typography.bodySmall,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (species.isBrackishTolerant) {
                        StatusBadge(text = "Brackish", palette = statuses.moderate)
                    }
                    if (inLocalCatalog) {
                        StatusBadge(text = "In Catalog", palette = statuses.optimal)
                    }
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add ${species.displayCommonName}",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Text(
                text = sizeText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )

            if (species.altNames.isNotBlank()) {
                Text(
                    text = "Alt names: ${species.altNames}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (species.synonyms.isNotBlank()) {
                Text(
                    text = "Synonyms: ${species.synonyms}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlantResultCard(
    plant: PlantCatalogItem,
    inLocalCatalog: Boolean,
    onClick: () -> Unit
) {
    val statuses = AquaTrackThemeTokens.statusColors
    val quickSpecs = remember(plant) {
        buildList {
            plant.habit?.takeIf { it.isNotBlank() }?.let { add(it) }
            plant.heightCm?.takeIf { it.isNotBlank() }?.let { add("Height: $it cm") }
            plant.light?.takeIf { it.isNotBlank() }?.let { add("Light: $it") }
            plant.co2Added?.takeIf { it.isNotBlank() }?.let { add("CO₂: $it") }
            plant.growthRate?.takeIf { it.isNotBlank() }?.let { add("Growth: $it") }
        }
    }
    val nutrientSummary = remember(plant.nutrients) {
        val nutrients = plant.nutrients ?: return@remember null
        val parts = buildList {
            nutrients.nonEmptyMacros.forEach { (key, value) ->
                add("${formatNutrientLabel(key)}: $value")
            }
            nutrients.nonEmptyMicros.forEach { (key, value) ->
                add("${formatNutrientLabel(key)}: $value")
            }
        }
        parts.takeIf { it.isNotEmpty() }?.joinToString(" • ")
    }

    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = plant.displayCommonName,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = plant.fullScientificName,
                        style = MaterialTheme.typography.bodySmall,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (plant.aquariumSuitable == false) {
                        StatusBadge(text = "Not Aquatic", palette = statuses.moderate)
                    } else if (!plant.difficulty.isNullOrBlank()) {
                        StatusBadge(text = plant.difficulty, palette = statuses.neutral)
                    }
                    if (inLocalCatalog) {
                        StatusBadge(text = "In Catalog", palette = statuses.optimal)
                    }
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add ${plant.displayCommonName}",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (quickSpecs.isNotEmpty()) {
                Text(
                    text = quickSpecs.joinToString(" • "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (nutrientSummary != null) {
                Text(
                    text = nutrientSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (plant.commonNames.size > 1) {
                Text(
                    text = "Alt names: ${plant.commonNames.drop(1).joinToString(", ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (plant.synonyms.isNotEmpty()) {
                Text(
                    text = "Synonyms: ${plant.synonyms.joinToString(", ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddCustomSpeciesDialog(
    fishBaseDraft: FishBaseEntryDraft? = null,
    plantDraft: PlantEntryDraft? = null,
    externalImportDraft: ImportedSpeciesDraft? = null,
    isSaving: Boolean = false,
    hardnessUnit: HardnessUnit = HardnessUnit.DEGREE_D,
    onRetryDraftPhoto: (String) -> Unit = {},
    onSelectDraftCandidate: (SpeciesPhotoCandidate) -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (String, String, SpeciesCategory, Double, Double, Double, GrowthRate) -> Unit,
    onSaveImported: (
        String, String, SpeciesCategory, Double, Double, Double, GrowthRate,
        Double?, Double?, Double?, Double?, Double?, Double?, Double?, Double?
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> }
) {
    val draftKey = fishBaseDraft?.source?.specCode?.let { "fb_$it" }
        ?: plantDraft?.source?.slug?.let { "plant_$it" }
        ?: externalImportDraft?.sourceUrl?.let { "url_$it" }
    var commonName by remember(draftKey) {
        mutableStateOf(
            fishBaseDraft?.prefillCommonName
                ?: plantDraft?.prefillCommonName
                ?: externalImportDraft?.commonName
                ?: ""
        )
    }
    var scientificName by remember(draftKey) {
        mutableStateOf(
            fishBaseDraft?.prefillScientificName
                ?: plantDraft?.prefillScientificName
                ?: externalImportDraft?.scientificName
                ?: ""
        )
    }
    var category by remember(draftKey) {
        mutableStateOf(
            if (plantDraft != null) SpeciesCategory.PLANT else SpeciesCategory.FISH
        )
    }
    var adultSizeText by remember(draftKey) {
        mutableStateOf(
            fishBaseDraft?.let { formatOneDecimal(it.prefillAdultSizeIn) }
                ?: plantDraft?.let { formatOneDecimal(it.prefillAdultSizeIn) }
                ?: externalImportDraft?.maxSizeIn?.let { formatOneDecimal(it) }
                ?: "2.0"
        )
    }
    var scoreText by remember(draftKey) {
        mutableStateOf(
            fishBaseDraft?.let { formatOneDecimal(it.prefillBioloadScore) }
                ?: plantDraft?.let { formatOneDecimal(it.prefillOffsetScore) }
                ?: externalImportDraft?.let { formatOneDecimal(it.estimatedBioloadScore) }
                ?: "3.0"
        )
    }
    var growthRate by remember(draftKey) {
        mutableStateOf(plantDraft?.prefillGrowthRate ?: GrowthRate.MEDIUM)
    }
    var tempMinText by remember(draftKey) {
        mutableStateOf(externalImportDraft?.minTempF?.let { formatOneDecimal(it) }.orEmpty())
    }
    var tempMaxText by remember(draftKey) {
        mutableStateOf(externalImportDraft?.maxTempF?.let { formatOneDecimal(it) }.orEmpty())
    }
    var phMinText by remember(draftKey) {
        mutableStateOf(externalImportDraft?.minPh?.let { formatOneDecimal(it) }.orEmpty())
    }
    var phMaxText by remember(draftKey) {
        mutableStateOf(externalImportDraft?.maxPh?.let { formatOneDecimal(it) }.orEmpty())
    }
    var ghMinText by remember(draftKey) {
        mutableStateOf(externalImportDraft?.minGh?.let { formatOneDecimal(it) }.orEmpty())
    }
    var ghMaxText by remember(draftKey) {
        mutableStateOf(externalImportDraft?.maxGh?.let { formatOneDecimal(it) }.orEmpty())
    }
    var khMinText by remember(draftKey) {
        mutableStateOf(externalImportDraft?.minKh?.let { formatOneDecimal(it) }.orEmpty())
    }
    var khMaxText by remember(draftKey) {
        mutableStateOf(externalImportDraft?.maxKh?.let { formatOneDecimal(it) }.orEmpty())
    }
    var errorText by remember(draftKey) { mutableStateOf<String?>(null) }

    val dialogTitle = when {
        fishBaseDraft != null -> "Add FishBase Species"
        plantDraft != null -> "Add Plant Species"
        externalImportDraft != null -> "Review Imported Species"
        else -> "Add Custom Species"
    }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(dialogTitle) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (fishBaseDraft != null) {
                    DraftPhotoPreviewCard(
                        displayName = fishBaseDraft.prefillCommonName,
                        scientificName = fishBaseDraft.prefillScientificName,
                        isPlant = false,
                        isFetchingPhoto = fishBaseDraft.isFetchingPhoto,
                        photoCandidates = fishBaseDraft.photoCandidates,
                        selectedCandidate = fishBaseDraft.selectedCandidate,
                        photoErrorMessage = fishBaseDraft.photoErrorMessage,
                        photoInfoMessage = fishBaseDraft.photoInfoMessage,
                        onRetryPhoto = { onRetryDraftPhoto(scientificName) },
                        onSelectCandidate = onSelectDraftCandidate
                    )
                    val fbMeta = buildString {
                        append("FishBase #${fishBaseDraft.source.specCode}")
                        if (fishBaseDraft.source.maxLengthCm > 0.0) {
                            append(" • Max ${formatOneDecimal(fishBaseDraft.source.maxLengthCm)} cm")
                        } else {
                            append(" • Length unlisted (defaulted to 2.0\")")
                        }
                        if (fishBaseDraft.source.isBrackishTolerant) {
                            append(" • Brackish tolerant")
                        }
                    }
                    Text(
                        text = fbMeta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (plantDraft != null) {
                    DraftPhotoPreviewCard(
                        displayName = plantDraft.prefillCommonName,
                        scientificName = plantDraft.source.scientificName,
                        isPlant = true,
                        isFetchingPhoto = plantDraft.isFetchingPhoto,
                        photoCandidates = plantDraft.photoCandidates,
                        selectedCandidate = plantDraft.selectedCandidate,
                        photoErrorMessage = plantDraft.photoErrorMessage,
                        photoInfoMessage = plantDraft.photoInfoMessage,
                        onRetryPhoto = { onRetryDraftPhoto(plantDraft.source.scientificName) },
                        onSelectCandidate = onSelectDraftCandidate
                    )
                    PlantDraftDetailsSection(
                        plant = plantDraft.source,
                        hardnessUnit = hardnessUnit
                    )
                }

                if (externalImportDraft != null) {
                    ImportedDraftPreviewCard(draft = externalImportDraft)
                    if (externalImportDraft.missingRequiredFields.isNotEmpty()) {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Couldn't parse: ${externalImportDraft.missingRequiredFields.joinToString(", ")}. Please fill in manually.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }

                val missingCommon = externalImportDraft != null &&
                    "Common Name" in externalImportDraft.missingRequiredFields &&
                    commonName.isBlank()
                val missingScientific = externalImportDraft != null &&
                    "Scientific Name" in externalImportDraft.missingRequiredFields &&
                    scientificName.isBlank()

                OutlinedTextField(
                    value = commonName,
                    onValueChange = { commonName = it },
                    label = { Text("Common Name") },
                    isError = missingCommon,
                    supportingText = if (missingCommon) {
                        { Text("Not found on page — enter manually") }
                    } else {
                        null
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = scientificName,
                    onValueChange = { scientificName = it },
                    label = { Text("Scientific Name") },
                    placeholder = { Text("Used for iNaturalist / Commons lookup") },
                    isError = missingScientific,
                    supportingText = if (missingScientific) {
                        { Text("Not found on page — enter manually") }
                    } else {
                        null
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Category", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SpeciesCategory.entries.forEach { option ->
                        FilterChip(
                            selected = category == option,
                            onClick = { category = option },
                            label = { Text(option.displayName) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = adultSizeText,
                        onValueChange = { adultSizeText = it },
                        label = { Text("Adult Size (in)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = scoreText,
                        onValueChange = { scoreText = it },
                        label = {
                            Text(if (category == SpeciesCategory.PLANT) "Offset Score" else "Bioload Score")
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (category == SpeciesCategory.PLANT) {
                    Text("Growth Rate", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GrowthRate.entries.forEach { rate ->
                            FilterChip(
                                selected = growthRate == rate,
                                onClick = { growthRate = rate },
                                label = { Text(rate.displayName) }
                            )
                        }
                    }
                }
                if (externalImportDraft != null) {
                    Text(
                        text = "Water Parameters (optional)",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = tempMinText,
                            onValueChange = { tempMinText = it },
                            label = { Text("Temp Min (°F)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = tempMaxText,
                            onValueChange = { tempMaxText = it },
                            label = { Text("Temp Max (°F)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = phMinText,
                            onValueChange = { phMinText = it },
                            label = { Text("pH Min") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = phMaxText,
                            onValueChange = { phMaxText = it },
                            label = { Text("pH Max") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = ghMinText,
                            onValueChange = { ghMinText = it },
                            label = { Text("GH Min (dGH)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = ghMaxText,
                            onValueChange = { ghMaxText = it },
                            label = { Text("GH Max (dGH)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = khMinText,
                            onValueChange = { khMinText = it },
                            label = { Text("KH Min (dKH)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = khMaxText,
                            onValueChange = { khMaxText = it },
                            label = { Text("KH Max (dKH)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (externalImportDraft.hasCareMetadata) {
                        ExtractedCareMetadataCard(draft = externalImportDraft)
                    }
                }
                errorText?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isSaving,
                onClick = {
                    val size = adultSizeText.toDoubleOrNull()
                    val score = scoreText.toDoubleOrNull()
                    if (commonName.isBlank() || scientificName.isBlank() || size == null || score == null) {
                        errorText = "Enter valid names and numeric values."
                        return@TextButton
                    }
                    if (externalImportDraft != null) {
                        val optionalFields = listOf(
                            tempMinText, tempMaxText, phMinText, phMaxText,
                            ghMinText, ghMaxText, khMinText, khMaxText
                        )
                        if (optionalFields.any { it.isNotBlank() && it.toDoubleOrNull() == null }) {
                            errorText = "Optional water parameters must be valid numbers."
                            return@TextButton
                        }
                        onSaveImported(
                            commonName,
                            scientificName,
                            category,
                            size,
                            if (category == SpeciesCategory.PLANT) 0.0 else score,
                            if (category == SpeciesCategory.PLANT) score else 0.0,
                            growthRate,
                            tempMinText.toDoubleOrNull(),
                            tempMaxText.toDoubleOrNull(),
                            phMinText.toDoubleOrNull(),
                            phMaxText.toDoubleOrNull(),
                            ghMinText.toDoubleOrNull(),
                            ghMaxText.toDoubleOrNull(),
                            khMinText.toDoubleOrNull(),
                            khMaxText.toDoubleOrNull()
                        )
                    } else {
                        onSave(
                            commonName,
                            scientificName,
                            category,
                            size,
                            if (category == SpeciesCategory.PLANT) 0.0 else score,
                            if (category == SpeciesCategory.PLANT) score else 0.0,
                            growthRate
                        )
                    }
                }
            ) {
                Text(if (isSaving) "Saving..." else "Save")
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ImportedDraftPreviewCard(draft: ImportedSpeciesDraft) {
    val context = LocalContext.current
    val host = remember(draft.sourceUrl) {
        draft.sourceUrl.toHttpUrlOrNull()?.host?.removePrefix("www.") ?: "External source"
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (!draft.imageUrl.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(draft.imageUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = draft.commonName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                        loading = {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        },
                        error = {
                            Icon(
                                imageVector = Icons.Rounded.BrokenImage,
                                contentDescription = "Photo unavailable",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Pets,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Imported from $host",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                draft.maxSizeCm?.let { cm ->
                    Text(
                        text = "Detected max size: ${formatOneDecimal(cm)} cm (${formatOneDecimal(draft.maxSizeIn ?: (cm / 2.54))}\")",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = if (!draft.imageUrl.isNullOrBlank()) {
                        "Image will be cached offline on Save."
                    } else {
                        "No image detected — you can add one later."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ExtractedCareMetadataCard(draft: ImportedSpeciesDraft) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Extracted Care Notes (Reference)",
                style = MaterialTheme.typography.labelLarge
            )
            draft.minTankGallons?.let { gallons ->
                Text(
                    text = "Min Tank: ${formatOneDecimal(gallons)} gal",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            draft.diet?.takeIf { it.isNotBlank() }?.let { diet ->
                Text(
                    text = "Diet: $diet",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            draft.temperament?.takeIf { it.isNotBlank() }?.let { temp ->
                Text(
                    text = "Temperament: $temp",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            draft.careNotes?.takeIf { it.isNotBlank() }?.let { notes ->
                Text(
                    text = notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlantDraftDetailsSection(
    plant: PlantCatalogItem,
    hardnessUnit: HardnessUnit = HardnessUnit.DEGREE_D
) {
    val careItems = remember(plant, hardnessUnit) {
        buildList {
            plant.difficulty?.takeIf { it.isNotBlank() }?.let { add("Difficulty" to it) }
            plant.growthRate?.takeIf { it.isNotBlank() }?.let { add("Growth" to it) }
            plant.habit?.takeIf { it.isNotBlank() }?.let { add("Habit" to it) }
            plant.light?.takeIf { it.isNotBlank() }?.let { add("Light" to it) }
            plant.co2Added?.takeIf { it.isNotBlank() }?.let { add("CO₂" to it) }
            plant.heightCm?.takeIf { it.isNotBlank() }?.let { add("Height" to "$it cm") }
            plant.widthCm?.takeIf { it.isNotBlank() }?.let { add("Width" to "$it cm") }
            plant.tempC?.takeIf { it.isNotBlank() }?.let { add("Temp" to "$it °C") }
            plant.ph?.takeIf { it.isNotBlank() }?.let { add("pH" to it) }
            plant.kh?.takeIf { it.isNotBlank() }?.let {
                add("KH" to hardnessUnit.formatHardnessRangeText(it, isGh = false))
            }
            plant.gh?.takeIf { it.isNotBlank() }?.let {
                add("GH" to hardnessUnit.formatHardnessRangeText(it, isGh = true))
            }
            if (plant.usage.isNotEmpty()) {
                add("Usage" to plant.usage.joinToString(", "))
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val meta = buildString {
            append("AquariumPlantDB")
            if (!plant.rank.isNullOrBlank()) {
                append(" • ${plant.rank.replaceFirstChar { it.uppercase() }}")
            }
            if (plant.aquariumSuitable == false) {
                append(" • Not recommended for submerged aquariums")
            }
            if (plant.heightCm.isNullOrBlank()) {
                append(" • Height unlisted (defaulted to 6.0\")")
            }
        }
        Text(
            text = meta,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        plant.description?.takeIf { it.isNotBlank() }?.let { desc ->
            Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (careItems.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Care & Water Parameters",
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        careItems.forEach { (label, value) ->
                            PlantSpecChip(label = label, value = value)
                        }
                    }
                }
            }
        }

        plant.nutrients?.takeIf { it.hasAnyContent }?.let { nutrients ->
            PlantNutrientsCard(nutrients = nutrients)
        }

        if (plant.hasTips) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Care Tips",
                        style = MaterialTheme.typography.labelLarge
                    )
                    plant.tipTrimming?.takeIf { it.isNotBlank() }?.let { tip ->
                        Text(
                            text = "Trimming: $tip",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    plant.tipPropagation?.takeIf { it.isNotBlank() }?.let { tip ->
                        Text(
                            text = "Propagation: $tip",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    plant.tipProblems?.takeIf { it.isNotBlank() }?.let { tip ->
                        Text(
                            text = "Common issues: $tip",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlantNutrientsCard(nutrients: PlantNutrients) {
    val macros = nutrients.nonEmptyMacros
    val micros = nutrients.nonEmptyMicros
    val fertilization = nutrients.fertilization?.takeIf { it.isNotBlank() }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Nutrient Targets",
                style = MaterialTheme.typography.labelLarge
            )

            if (macros.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Macros",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        macros.forEach { (key, value) ->
                            PlantSpecChip(label = formatNutrientLabel(key), value = value)
                        }
                    }
                }
            }

            if (micros.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Micros & Trace",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        micros.forEach { (key, value) ->
                            PlantSpecChip(label = formatNutrientLabel(key), value = value)
                        }
                    }
                }
            }

            if (fertilization != null) {
                Text(
                    text = "Fertilization: $fertilization",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PlantSpecChip(label: String, value: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun DraftPhotoPreviewCard(
    displayName: String,
    scientificName: String,
    isPlant: Boolean,
    isFetchingPhoto: Boolean,
    photoCandidates: List<SpeciesPhotoCandidate>,
    selectedCandidate: SpeciesPhotoCandidate?,
    photoErrorMessage: String?,
    photoInfoMessage: String?,
    onRetryPhoto: () -> Unit,
    onSelectCandidate: (SpeciesPhotoCandidate) -> Unit
) {
    val context = LocalContext.current

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isFetchingPhoto -> {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        selectedCandidate != null -> {
                            SubcomposeAsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(selectedCandidate.previewUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.matchParentSize(),
                                loading = {
                                    Box(
                                        modifier = Modifier.matchParentSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(20.dp)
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
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = if (isPlant) Icons.Rounded.Eco else Icons.Rounded.Pets,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = when {
                            isFetchingPhoto -> "Fetching iNaturalist photo..."
                            selectedCandidate != null -> "Photo match (${selectedCandidate.sourceName})"
                            photoErrorMessage != null -> "Photo lookup unavailable"
                            else -> "No photo match found"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        text = when {
                            isFetchingPhoto -> "Searching $scientificName"
                            selectedCandidate != null -> selectedCandidate.matchedTaxon.ifBlank { scientificName }
                            photoErrorMessage != null -> photoErrorMessage
                            else -> photoInfoMessage ?: "You can verify or pick a photo later."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!isFetchingPhoto) {
                    IconButton(onClick = onRetryPhoto) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Retry photo lookup"
                        )
                    }
                }
            }

            if (photoCandidates.size > 1) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(photoCandidates, key = { it.id }) { candidate ->
                        val isSelected = selectedCandidate?.id == candidate.id
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { onSelectCandidate(candidate) }
                        ) {
                            SubcomposeAsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(candidate.previewUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = candidate.sourceName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.matchParentSize()
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatNutrientLabel(key: String): String = when (key.lowercase(Locale.ROOT)) {
    "no3" -> "NO₃"
    "po4" -> "PO₄"
    "k" -> "K"
    "fe" -> "Fe"
    "mg" -> "Mg"
    "ca" -> "Ca"
    "b" -> "B"
    "cu" -> "Cu"
    "mn" -> "Mn"
    "mo" -> "Mo"
    "zn" -> "Zn"
    else -> key.replaceFirstChar { it.uppercase() }
}

private fun formatOneDecimal(value: Double): String = String.format(Locale.US, "%.1f", value)
