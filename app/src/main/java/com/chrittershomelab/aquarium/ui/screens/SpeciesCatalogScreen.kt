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
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.ZoomIn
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.remote.ImportedSpeciesDraft
import com.chrittershomelab.aquarium.domain.BioloadCalculator
import com.chrittershomelab.aquarium.domain.HardnessUnit
import com.chrittershomelab.aquarium.domain.SpeciesCompatibility
import com.chrittershomelab.aquarium.domain.WaterChemistryLabels
import com.chrittershomelab.aquarium.domain.model.AquaristAtlasSpeciesCare
import com.chrittershomelab.aquarium.domain.model.FishBaseSpecies
import com.chrittershomelab.aquarium.domain.model.GrowthRate
import com.chrittershomelab.aquarium.domain.model.HobbyVariant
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
import com.chrittershomelab.aquarium.ui.components.AquaScrollDownIndicator
import com.chrittershomelab.aquarium.ui.components.SearchEasterEggCard
import com.chrittershomelab.aquarium.ui.components.aquaVerticalScrollbar
import com.chrittershomelab.aquarium.ui.components.matchSearchEasterEgg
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
    onHobbyVariantClick: (HobbyVariant) -> Unit = {},
    onRetryFishBasePhotoFetch: (String) -> Unit,
    onSelectFishBasePhotoCandidate: (SpeciesPhotoCandidate) -> Unit,
    onSaveFishBaseSpecies: (String, String, SpeciesCategory, Double, Double, Double, GrowthRate, Boolean, Int) -> Unit,
    onDismissFishBaseDraft: () -> Unit,
    onPlantSpeciesClick: (PlantCatalogItem) -> Unit,
    onRetryPlantPhotoFetch: (String) -> Unit,
    onSelectPlantPhotoCandidate: (SpeciesPhotoCandidate) -> Unit,
    onSavePlantSpecies: (String, String, SpeciesCategory, Double, Double, Double, GrowthRate, Boolean, Int) -> Unit,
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
    onStageLocalPhoto: (suspend (Uri) -> Result<java.io.File>)? = null,
    onSaveCroppedLocalPhoto: (suspend (java.io.File, com.chrittershomelab.aquarium.data.local.TankPhotoTransform) -> String?)? = null,
    onImportPhotoFromUrl: (String) -> Unit = {},
    onTogglePhotoVerified: (SpeciesEntity, Boolean) -> Unit,
    onClearPhoto: (SpeciesEntity) -> Unit,
    onRenameSpecies: (SpeciesEntity, String) -> Unit,
    onDeleteSpecies: (List<Long>) -> Unit,
    onClosePhotoPicker: () -> Unit,
    onConsumeSnackbar: () -> Unit,
    contentPadding: PaddingValues,
    hardnessUnit: HardnessUnit = HardnessUnit.DEGREE_D,
    pendingEditSpeciesId: Long? = null,
    onConsumePendingEditSpecies: () -> Unit = {}
) {
    var speciesForAddDialog by remember { mutableStateOf<SpeciesEntity?>(null) }
    var dismissedEasterEggQuery by remember { mutableStateOf<String?>(null) }
    var showCustomSpeciesDialog by remember { mutableStateOf(false) }
    var showAddSpeciesMenu by remember { mutableStateOf(false) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedSpeciesIds by remember { mutableStateOf(emptySet<Long>()) }
    var speciesPendingDelete by remember { mutableStateOf<List<SpeciesEntity>>(emptyList()) }
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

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

    LaunchedEffect(pendingEditSpeciesId, uiState.allSpeciesById, uiState.speciesList) {
        val targetId = pendingEditSpeciesId ?: return@LaunchedEffect
        val targetSpecies = uiState.allSpeciesById[targetId] ?: return@LaunchedEffect
        val listIndex = uiState.speciesList.indexOfFirst { it.id == targetId }
        if (listIndex >= 0) {
            // Offset accounts for header/search/filter items preceding the local species list
            listState.scrollToItem(listIndex + 1)
        }
        onOpenPhotoPicker(targetSpecies)
        onConsumePendingEditSpecies()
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

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .imePadding()
                    .aquaVerticalScrollbar(
                        listState = listState,
                        topInset = if (isSelectionMode) 8.dp else contentPadding.calculateTopPadding() + 8.dp,
                        bottomInset = contentPadding.calculateBottomPadding() + 8.dp,
                        useIndexBasedProgress = true
                    )
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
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
                    SpeciesCategory.FISH -> "Search catalog or Aquarist Atlas (names, L-codes)..."
                    SpeciesCategory.PLANT -> "Search catalog or plants (names, synonyms)..."
                    else -> "Search catalog, Aquarist Atlas, or plants..."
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
            val matchedEasterEgg = matchSearchEasterEgg(trimmedQuery)
            val activeEasterEgg = matchedEasterEgg?.takeIf {
                dismissedEasterEggQuery?.equals(trimmedQuery, ignoreCase = true) != true
            }
            if (activeEasterEgg != null) {
                item(key = "easter_egg_${activeEasterEgg.name}") {
                    SearchEasterEggCard(
                        type = activeEasterEgg,
                        onDismiss = { dismissedEasterEggQuery = trimmedQuery },
                        onJumpToSpecies = { scientificName ->
                            dismissedEasterEggQuery = null
                            onSearchQueryChange(scientificName)
                        }
                    )
                }
            }
            val fishBaseCompatibleCategory =
                uiState.selectedCategory == null || uiState.selectedCategory == SpeciesCategory.FISH
            val plantsCompatibleCategory =
                uiState.selectedCategory == null || uiState.selectedCategory == SpeciesCategory.PLANT
            val showFishBaseSection = trimmedQuery.isNotEmpty() &&
                fishBaseCompatibleCategory &&
                (
                    uiState.isSearchingFishBase ||
                        uiState.hobbyVariantResults.isNotEmpty() ||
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
                } else if (activeEasterEgg == null) {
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
                                text = "Add from Aquarist Atlas",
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
                                val count = uiState.hobbyVariantResults.size + uiState.fishBaseResults.size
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

                    items(uiState.hobbyVariantResults, key = { "variant_${it.id}" }) { variant ->
                        HobbyVariantResultCard(
                            variant = variant,
                            onClick = { onHobbyVariantClick(variant) }
                        )
                    }

                    items(
                        uiState.fishBaseResults,
                        key = { "fb_${it.slug.ifBlank { it.specCode.toString() }}_${it.variantId ?: "base"}" }
                    ) { fbSpecies ->
                        if (fbSpecies.isVariant) {
                            val variantItem = HobbyVariant(
                                id = fbSpecies.variantId ?: fbSpecies.slug,
                                parentSlug = fbSpecies.slug,
                                parentScientificName = fbSpecies.parentScientificName ?: fbSpecies.scientificName,
                                displayName = fbSpecies.displayCommonName,
                                tradeCode = fbSpecies.variantTradeCode,
                                notes = fbSpecies.variantNotes,
                                parameterOverrides = fbSpecies.parameterOverrides
                            )
                            HobbyVariantResultCard(
                                variant = variantItem,
                                onClick = { onFishBaseSpeciesClick(fbSpecies) }
                            )
                        } else {
                            FishBaseResultCard(
                                species = fbSpecies,
                                inLocalCatalog = uiState.localScientificNames.contains(
                                    fbSpecies.scientificName.trim().lowercase()
                                ),
                                onClick = { onFishBaseSpeciesClick(fbSpecies) }
                            )
                        }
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
            activeTankName = uiState.selectedTank?.name,
            defaultAddToActiveTank = true,
            onRetryDraftPhoto = onRetryFishBasePhotoFetch,
            onSelectDraftCandidate = onSelectFishBasePhotoCandidate,
            onDismiss = onDismissFishBaseDraft,
            onSave = { _, _, _, _, _, _, _ -> },
            onSaveDraft = onSaveFishBaseSpecies
        )
    }

    uiState.plantDraft?.let { draft ->
        AddCustomSpeciesDialog(
            plantDraft = draft,
            isSaving = uiState.isSavingPlantSpecies,
            hardnessUnit = hardnessUnit,
            activeTankName = uiState.selectedTank?.name,
            defaultAddToActiveTank = true,
            onRetryDraftPhoto = onRetryPlantPhotoFetch,
            onSelectDraftCandidate = onSelectPlantPhotoCandidate,
            onDismiss = onDismissPlantDraft,
            onSave = { _, _, _, _, _, _, _ -> },
            onSaveDraft = onSavePlantSpecies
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
            onStageLocalPhoto = onStageLocalPhoto,
            onSaveCroppedLocalPhoto = onSaveCroppedLocalPhoto,
            onImportPhotoFromUrl = onImportPhotoFromUrl,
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
                        val effectiveBioload = BioloadCalculator.animalBioloadPoints(
                            species = species,
                            quantity = 1,
                            sizeStage = SizeStage.ADULT
                        )
                        "Adult: ${species.adultSizeIn}\" • Bioload: ${"%.1f".format(java.util.Locale.US, effectiveBioload)} pts"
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
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .semantics {
                            contentDescription = "Edit ${species.commonName}"
                        }
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Edit",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FilledTonalButton(
                    onClick = onAddToTankClick,
                    enabled = hasTank && !isSelectionMode,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Add to Tank",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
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
private fun HobbyVariantResultCard(
    variant: HobbyVariant,
    onClick: () -> Unit
) {
    val statuses = AquaTrackThemeTokens.statusColors
    val tradeCode = variant.normalizedTradeCode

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
                        text = variant.displayName,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Variant of ${variant.parentScientificName}",
                        style = MaterialTheme.typography.bodySmall,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (tradeCode != null) {
                        StatusBadge(text = tradeCode, palette = statuses.moderate)
                    }
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add ${variant.displayName}",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            variant.notes?.takeIf { it.isNotBlank() }?.let { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FishBaseResultCard(
    species: FishBaseSpecies,
    inLocalCatalog: Boolean,
    onClick: () -> Unit
) {
    val statuses = AquaTrackThemeTokens.statusColors
    val maxInches = species.maxLengthInches()
    val sizeText = when {
        species.maxLengthCm > 0.0 && maxInches > 0.0 ->
            "Max: ${formatOneDecimal(maxInches)}\" (${formatOneDecimal(species.maxLengthCm)} cm)"
        species.section.isNotBlank() ->
            species.section
        else ->
            "Tap to fetch care facts"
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
    activeTankName: String? = null,
    defaultAddToActiveTank: Boolean = false,
    onRetryDraftPhoto: (String) -> Unit = {},
    onSelectDraftCandidate: (SpeciesPhotoCandidate) -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (String, String, SpeciesCategory, Double, Double, Double, GrowthRate) -> Unit,
    onSaveDraft: ((String, String, SpeciesCategory, Double, Double, Double, GrowthRate, Boolean, Int) -> Unit)? = null,
    onSaveImported: (
        String, String, SpeciesCategory, Double, Double, Double, GrowthRate,
        Double?, Double?, Double?, Double?, Double?, Double?, Double?, Double?
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> }
) {
    val draftKey = fishBaseDraft?.variant?.id?.let { "variant_$it" }
        ?: fishBaseDraft?.source?.slug?.takeIf { it.isNotBlank() }?.let { "atlas_$it" }
        ?: fishBaseDraft?.source?.specCode?.let { "fb_$it" }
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
    val showAddToTankOption = (fishBaseDraft != null || plantDraft != null) && !activeTankName.isNullOrBlank()
    var addToActiveTank by remember(draftKey, showAddToTankOption, defaultAddToActiveTank) {
        mutableStateOf(showAddToTankOption && defaultAddToActiveTank)
    }
    var tankQuantity by remember(draftKey) { mutableIntStateOf(1) }

    // Update prefilled size & bioload once Aquarist Atlas care facts arrive.
    val loadedCareSlug = fishBaseDraft?.careSheet?.slug
    LaunchedEffect(draftKey, loadedCareSlug) {
        val care = fishBaseDraft?.careSheet ?: return@LaunchedEffect
        val inches = care.adultSizeInches
        if (inches != null && inches > 0.0) {
            adultSizeText = formatOneDecimal(fishBaseDraft.prefillAdultSizeIn)
            scoreText = formatOneDecimal(fishBaseDraft.prefillBioloadScore)
        }
    }

    val dialogTitle = when {
        fishBaseDraft?.variant != null -> "Add Hobby Variant"
        fishBaseDraft != null -> "Add from Aquarist Atlas"
        plantDraft != null -> "Add Plant Species"
        externalImportDraft != null -> "Review Imported Species"
        else -> "Add Custom Species"
    }

    val saveButtonLabel = when {
        isSaving -> "Saving..."
        showAddToTankOption && addToActiveTank -> "Save & Add to Tank"
        showAddToTankOption && !addToActiveTank -> "Save to Catalog"
        else -> "Save"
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
                        isBaseSpeciesFallback = fishBaseDraft.isUsingBaseSpeciesPhotoFallback,
                        onRetryPhoto = { onRetryDraftPhoto(scientificName) },
                        onSelectCandidate = onSelectDraftCandidate
                    )
                    val variant = fishBaseDraft.variant
                    val fbMeta = buildString {
                        if (variant != null) {
                            append("Variant of ${fishBaseDraft.prefillScientificName}")
                            variant.normalizedTradeCode?.let { append(" • $it") }
                        } else if (fishBaseDraft.source.section.isNotBlank()) {
                            append(fishBaseDraft.source.section)
                        } else {
                            append("Aquarist Atlas")
                        }
                        if (fishBaseDraft.source.maxLengthCm > 0.0) {
                            append(" • Max ${formatOneDecimal(fishBaseDraft.source.maxLengthCm)} cm")
                        } else if (!fishBaseDraft.isLoadingCare) {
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
                    variant?.notes?.takeIf { it.isNotBlank() && fishBaseDraft.careSheet == null }?.let { note ->
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    AquaristAtlasCareCard(
                        isLoading = fishBaseDraft.isLoadingCare,
                        careSheet = fishBaseDraft.careSheet,
                        errorMessage = fishBaseDraft.careErrorMessage,
                        fallbackAtlasUrl = fishBaseDraft.source.atlasUrl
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
                if (showAddToTankOption && activeTankName != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (addToActiveTank) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { addToActiveTank = !addToActiveTank }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Checkbox(
                                    checked = addToActiveTank,
                                    onCheckedChange = { addToActiveTank = it }
                                )
                                Text(
                                    text = "Also add to $activeTankName",
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (addToActiveTank) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, bottom = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Quantity",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            enabled = tankQuantity > 1,
                                            onClick = { if (tankQuantity > 1) tankQuantity-- }
                                        ) {
                                            Icon(Icons.Rounded.Remove, contentDescription = "Decrease quantity")
                                        }
                                        Text(
                                            text = "$tankQuantity",
                                            style = MaterialTheme.typography.titleMedium,
                                            modifier = Modifier.padding(horizontal = 4.dp)
                                        )
                                        IconButton(
                                            onClick = { tankQuantity++ }
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = "Increase quantity")
                                        }
                                    }
                                }
                            }
                        }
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
                    } else if (onSaveDraft != null && (fishBaseDraft != null || plantDraft != null)) {
                        onSaveDraft(
                            commonName,
                            scientificName,
                            category,
                            size,
                            if (category == SpeciesCategory.PLANT) 0.0 else score,
                            if (category == SpeciesCategory.PLANT) score else 0.0,
                            growthRate,
                            showAddToTankOption && addToActiveTank,
                            tankQuantity.coerceAtLeast(1)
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
                Text(saveButtonLabel)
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
                    text = "Min Tank: ${com.chrittershomelab.aquarium.domain.BioloadCalculator.formatVolume(gallons, com.chrittershomelab.aquarium.ui.theme.LocalVolumeUnit.current)}",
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
    isBaseSpeciesFallback: Boolean = false,
    onRetryPhoto: () -> Unit,
    onSelectCandidate: (SpeciesPhotoCandidate) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val thumbnailListState = rememberLazyListState()
    var lightboxCandidate by remember { mutableStateOf<SpeciesPhotoCandidate?>(null) }

    val selectedIndex = remember(photoCandidates, selectedCandidate?.id) {
        if (selectedCandidate == null) {
            0
        } else {
            photoCandidates.indexOfFirst { it.id == selectedCandidate.id }.coerceAtLeast(0)
        }
    }
    val pagerState = rememberPagerState(
        initialPage = selectedIndex,
        pageCount = { photoCandidates.size.coerceAtLeast(1) }
    )

    // Keep pager aligned if selectedCandidate changes externally (e.g., thumbnail tap or new fetch).
    LaunchedEffect(selectedIndex, photoCandidates.size) {
        if (photoCandidates.isNotEmpty() && selectedIndex in photoCandidates.indices && pagerState.currentPage != selectedIndex) {
            pagerState.animateScrollToPage(selectedIndex)
        }
    }

    // Propagate user swipes back to the caller's selected candidate and scroll thumbnail strip into view.
    LaunchedEffect(pagerState.settledPage, photoCandidates) {
        val page = pagerState.settledPage
        if (photoCandidates.isNotEmpty() && page in photoCandidates.indices) {
            val candidate = photoCandidates[page]
            if (candidate.id != selectedCandidate?.id) {
                onSelectCandidate(candidate)
            }
            thumbnailListState.animateScrollToItem(page)
        }
    }

    val activeCandidate = if (photoCandidates.isNotEmpty()) {
        photoCandidates.getOrElse(pagerState.currentPage) { selectedCandidate ?: photoCandidates.first() }
    } else {
        selectedCandidate
    }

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
            // Full-width hero image preview with swipeable HorizontalPager
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isFetchingPhoto -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = if (isPlant) "Fetching Wikimedia & plant photos..." else "Fetching species photo...",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    photoCandidates.isNotEmpty() -> {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize()
                        ) { page ->
                            val candidate = photoCandidates[page]
                            SubcomposeAsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(candidate.previewUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = "$displayName (${candidate.sourceName})",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable { lightboxCandidate = candidate },
                                loading = {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                },
                                error = {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.BrokenImage,
                                            contentDescription = "Photo unavailable",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(36.dp)
                                        )
                                    }
                                }
                            )
                        }
                    }

                    else -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlant) Icons.Rounded.Eco else Icons.Rounded.Pets,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = if (photoErrorMessage != null) "Photo lookup unavailable" else "No photo match found",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = photoErrorMessage ?: photoInfoMessage ?: "You can verify or pick a photo later.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Subtle top-left source badge overlay
                if (!isFetchingPhoto && activeCandidate != null) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                    ) {
                        Text(
                            text = if (photoCandidates.size > 1) {
                                "${activeCandidate.sourceName} • ${pagerState.currentPage + 1}/${photoCandidates.size}"
                            } else {
                                activeCandidate.sourceName
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Subtle top-right retry/refresh button overlay
                if (!isFetchingPhoto) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                    ) {
                        IconButton(
                            onClick = onRetryPhoto,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Retry photo lookup",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Subtle bottom-left fallback notice when showing wild-type/base species photos for a variant
                if (!isFetchingPhoto && activeCandidate != null && isBaseSpeciesFallback) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 8.dp, bottom = 8.dp, end = 44.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                    ) {
                        Text(
                            text = "Showing base species photo ($scientificName)",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Subtle bottom-right zoom affordance overlay
                if (!isFetchingPhoto && activeCandidate != null) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp),
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.55f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ZoomIn,
                            contentDescription = "Tap image to zoom",
                            tint = Color.White,
                            modifier = Modifier
                                .padding(5.dp)
                                .size(16.dp)
                        )
                    }
                }
            }

            // Caption line showing matched taxon / search status
            Text(
                text = when {
                    isFetchingPhoto -> "Searching $scientificName"
                    activeCandidate != null -> activeCandidate.matchedTaxon.ifBlank { scientificName }
                    photoErrorMessage != null -> photoErrorMessage
                    else -> photoInfoMessage ?: "Swipe or retry to check for another match."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Larger 64.dp horizontal thumbnail strip with active border highlight
            if (photoCandidates.size > 1) {
                LazyRow(
                    state = thumbnailListState,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(photoCandidates, key = { _, item -> item.id }) { index, candidate ->
                        val isSelected = pagerState.currentPage == index || selectedCandidate?.id == candidate.id
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    onSelectCandidate(candidate)
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(index)
                                    }
                                }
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

    lightboxCandidate?.let { candidate ->
        PhotoZoomLightboxDialog(
            plantName = displayName.ifBlank { scientificName },
            scientificName = scientificName,
            candidate = candidate,
            onDismiss = { lightboxCandidate = null }
        )
    }
}

@Composable
private fun PhotoZoomLightboxDialog(
    plantName: String,
    scientificName: String,
    candidate: SpeciesPhotoCandidate,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    val transformableState = rememberTransformableState { zoomChange, panChange, _ ->
        val newScale = (scale * zoomChange).coerceIn(1f, 5f)
        scale = newScale
        offset = if (newScale > 1f) {
            offset + panChange
        } else {
            Offset.Zero
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.96f))
        ) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(candidate.imageUrl.ifBlank { candidate.previewUrl })
                    .crossfade(true)
                    .build(),
                contentDescription = plantName,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
                    .transformable(state = transformableState),
                loading = {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = Color.White)
                    }
                },
                error = {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BrokenImage,
                            contentDescription = "Photo unavailable",
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }
            )

            // Top bar with plant name and close button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = plantName,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (scientificName.isNotBlank() && !scientificName.equals(plantName, ignoreCase = true)) {
                        Text(
                            text = scientificName,
                            style = MaterialTheme.typography.bodySmall,
                            fontStyle = FontStyle.Italic,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close fullscreen preview",
                        tint = Color.White
                    )
                }
            }

            // Bottom credit / source bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = buildString {
                        append(candidate.sourceName)
                        if (candidate.license.isNotBlank()) {
                            append(" • ${candidate.license}")
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White
                )
                if (candidate.attribution.isNotBlank()) {
                    Text(
                        text = candidate.attribution,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "Pinch to zoom • Drag to pan",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.55f)
                )
            }
        }
    }
}

@Composable
private fun AquaristAtlasCareCard(
    isLoading: Boolean,
    careSheet: AquaristAtlasSpeciesCare?,
    errorMessage: String?,
    fallbackAtlasUrl: String?
) {
    val uriHandler = LocalUriHandler.current
    val statuses = AquaTrackThemeTokens.statusColors
    val linkUrl = careSheet?.effectiveAttributionUrl ?: fallbackAtlasUrl

    if (!isLoading && careSheet == null && errorMessage == null && linkUrl == null) return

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
                Text(
                    text = "Care Facts",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (isLoading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "Fetching...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else if (careSheet?.fromCache == true) {
                    StatusBadge(text = "Cached offline", palette = statuses.optimal)
                }
            }

            if (careSheet != null) {
                val sizeParts = buildList {
                    careSheet.adultSizeInches?.let { add("${formatOneDecimal(it)}\"") }
                    careSheet.maxLengthCm?.takeIf { it > 0.0 }?.let { add("${formatOneDecimal(it)} cm") }
                }
                if (sizeParts.isNotEmpty()) {
                    Text(
                        text = "Max size: ${sizeParts.joinToString(" / ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val tempMinF = careSheet.tempMinF
                val tempMaxF = careSheet.tempMaxF
                if (tempMinF != null && tempMaxF != null) {
                    val tempUnit = com.chrittershomelab.aquarium.ui.theme.LocalTemperatureUnit.current
                    Text(
                        text = "Temp: ${com.chrittershomelab.aquarium.domain.WaterParameterKey.TEMP_F.formatRange(tempMinF, tempMaxF, temperatureUnit = tempUnit)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (careSheet.phMin != null && careSheet.phMax != null) {
                    Text(
                        text = "pH: ${formatOneDecimal(careSheet.phMin)}–${formatOneDecimal(careSheet.phMax)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                careSheet.tankGallons?.let { gallons ->
                    val groupSuffix = careSheet.groupOf?.let { " • Group of $it+" }.orEmpty()
                    Text(
                        text = "Tank: $gallons$groupSuffix",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                careSheet.diet?.let { diet ->
                    Text(
                        text = "Diet: $diet",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                careSheet.breedingSummary?.let { breeding ->
                    Text(
                        text = "Breeding: $breeding",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                careSheet.iucnStatus?.let { status ->
                    val label = careSheet.iucnStatusLabel?.let { "$status ($it)" } ?: status
                    Text(
                        text = "IUCN: $label",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                careSheet.hobbyNote?.takeIf { it.isNotBlank() }?.let { note ->
                    Text(
                        text = "Variant note: $note",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else if (errorMessage != null) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (linkUrl != null) {
                Text(
                    text = "Source: Aquarist Atlas ↗",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable {
                        runCatching { uriHandler.openUri(linkUrl) }
                    }
                )
            }
        }
    }
}

private fun formatNutrientLabel(key: String): String = WaterChemistryLabels.forKey(key)

private fun formatOneDecimal(value: Double): String = String.format(Locale.US, "%.1f", value)
