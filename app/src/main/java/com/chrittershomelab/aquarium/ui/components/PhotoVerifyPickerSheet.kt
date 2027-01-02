package com.chrittershomelab.aquarium.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.chrittershomelab.aquarium.data.local.TankPhotoTransform
import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.remote.SpeciesPhotoRepository
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.domain.model.SpeciesPhotoCandidate
import com.chrittershomelab.aquarium.ui.theme.AquaTrackThemeTokens
import com.chrittershomelab.aquarium.ui.viewmodel.PhotoPickerUiState
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoVerifyPickerSheet(
    state: PhotoPickerUiState,
    onDismiss: () -> Unit,
    onRefreshCandidates: () -> Unit,
    onSelectCandidate: (SpeciesPhotoCandidate) -> Unit,
    onImportLocalPhoto: (Uri) -> Unit,
    onStageLocalPhoto: (suspend (Uri) -> Result<File>)? = null,
    onSaveCroppedLocalPhoto: (suspend (File, TankPhotoTransform) -> String?)? = null,
    onImportPhotoFromUrl: (String) -> Unit = {},
    onToggleVerified: (SpeciesEntity, Boolean) -> Unit,
    onClearPhoto: (SpeciesEntity) -> Unit,
    onRenameSpecies: (SpeciesEntity, String) -> Unit,
    onDeleteSpecies: (SpeciesEntity) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val species = state.species
    var cropSourceFile by remember(species.id) { mutableStateOf<File?>(null) }
    var cropSourceIsTemp by remember(species.id) { mutableStateOf(false) }
    var isStagingCrop by remember(species.id) { mutableStateOf(false) }
    var localStageError by remember(species.id) { mutableStateOf<String?>(null) }

    val localPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            if (onStageLocalPhoto != null && onSaveCroppedLocalPhoto != null) {
                isStagingCrop = true
                localStageError = null
                scope.launch {
                    val stagedResult = onStageLocalPhoto(uri)
                    isStagingCrop = false
                    stagedResult.fold(
                        onSuccess = { stagedFile ->
                            cropSourceFile = stagedFile
                            cropSourceIsTemp = true
                        },
                        onFailure = { error ->
                            localStageError = error.localizedMessage ?: "Failed to load selected image."
                        }
                    )
                }
            } else {
                onImportLocalPhoto(uri)
            }
        }
    }

    val currentLocalPhotoFile = remember(species.cachedImageUri) {
        SpeciesPhotoRepository.resolveLocalPhotoFile(context, species.cachedImageUri)
    }

    val statuses = AquaTrackThemeTokens.statusColors
    var showRenameDialog by remember(species.id) { mutableStateOf(false) }
    var showPasteUrlDialog by remember(species.id) { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Edit Species",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = species.commonName,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        IconButton(
                            onClick = { showRenameDialog = true },
                            enabled = !state.isSavingPhoto,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Rename species",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Text(
                        text = species.scientificName,
                        style = MaterialTheme.typography.bodySmall,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusBadge(
                            text = if (species.photoVerified) "Verified" else "Unverified",
                            palette = if (species.photoVerified) statuses.optimal else statuses.neutral
                        )
                        if (!species.photoSource.isNullOrBlank()) {
                            Text(
                                text = species.photoSource,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                IconButton(
                    onClick = { onDeleteSpecies(species) },
                    enabled = !state.isSavingPhoto,
                    modifier = Modifier.align(Alignment.Top)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = "Delete species entry",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(enabled = !state.isSavingPhoto && !isStagingCrop) {
                                    localPhotoLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                        ) {
                            SpeciesThumbnail(species = species, size = 84.dp)
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                onClick = {
                                    localPhotoLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                enabled = !state.isSavingPhoto && !isStagingCrop,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AddPhotoAlternate,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Change / Upload Photo",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "Upload a custom photo from your device for specific morphs or variants.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (currentLocalPhotoFile != null && onSaveCroppedLocalPhoto != null) {
                        OutlinedButton(
                            onClick = {
                                cropSourceFile = currentLocalPhotoFile
                                cropSourceIsTemp = false
                            },
                            enabled = !state.isSavingPhoto && !isStagingCrop,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Crop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Adjust / Crop Photo", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    if (!species.cachedImageUri.isNullOrBlank()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Confirm cached photo matches species", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "Stored locally offline",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = species.photoVerified,
                                onCheckedChange = { onToggleVerified(species, it) }
                            )
                            IconButton(onClick = { onClearPhoto(species) }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Remove cached photo",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRefreshCandidates,
                    enabled = !state.isFetchingCandidates && !state.isSavingPhoto,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Search Online Photo", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = { showPasteUrlDialog = true },
                    enabled = !state.isSavingPhoto && !isStagingCrop,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Paste URL", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (isStagingCrop) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = "Preparing photo for cropping...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            localStageError?.let { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (state.isSavingPhoto) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = "Downloading & caching photo locally...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            state.errorMessage?.let { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            state.infoMessage?.let { info ->
                Text(
                    text = info,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (state.isFetchingCandidates) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "Querying iNaturalist & Wikimedia Commons...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (state.candidates.isNotEmpty()) {
                Text(
                    text = if (species.category == SpeciesCategory.PLANT) {
                        "Ranked for submerged aquarium photos • tap to cache & override"
                    } else {
                        "Tap a candidate to cache offline & mark verified"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(290.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(state.candidates, key = { it.id }) { candidate ->
                        CandidatePhotoCard(
                            candidate = candidate,
                            enabled = !state.isSavingPhoto,
                            onClick = { onSelectCandidate(candidate) }
                        )
                    }
                }
            }
        }
    }

    if (showRenameDialog) {
        var editedName by remember(species.id) { mutableStateOf(species.commonName) }
        var validationError by remember(species.id) { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Species") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = editedName,
                        onValueChange = {
                            editedName = it
                            if (validationError != null) validationError = null
                        },
                        label = { Text("Common name") },
                        singleLine = true,
                        isError = validationError != null,
                        modifier = Modifier.fillMaxWidth()
                    )
                    validationError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Text(
                        text = "Only the common name is updated. Scientific name, care parameters, bioload, and cached photo stay unchanged.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = editedName.trim()
                        if (trimmed.isEmpty()) {
                            validationError = "Common name cannot be blank."
                        } else {
                            onRenameSpecies(species, trimmed)
                            showRenameDialog = false
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showPasteUrlDialog) {
        val context = LocalContext.current
        var urlInput by remember(species.id) { mutableStateOf("") }
        var previewError by remember(urlInput) { mutableStateOf(false) }
        val trimmedUrl = urlInput.trim()
        val parsedScheme = runCatching { Uri.parse(trimmedUrl).scheme?.lowercase() }.getOrNull()
        val isUrlSyntaxValid = (parsedScheme == "http" || parsedScheme == "https") &&
            trimmedUrl.substringAfter("://", "").contains('.')
        val showValidationError = trimmedUrl.isNotEmpty() && !isUrlSyntaxValid

        AlertDialog(
            onDismissRequest = { showPasteUrlDialog = false },
            title = { Text("Paste Image URL") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Direct image URL (https://...)") },
                        singleLine = true,
                        isError = showValidationError,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (showValidationError) {
                        Text(
                            text = "Enter a valid http:// or https:// image URL.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else if (isUrlSyntaxValid) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            SubcomposeAsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(trimmedUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = "URL image preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(150.dp),
                                loading = {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                                },
                                onSuccess = { previewError = false },
                                onError = { previewError = true },
                                error = {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.BrokenImage,
                                            contentDescription = "Preview failed",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                        Text(
                                            text = "Could not load image preview",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            )
                        }
                        if (!previewError) {
                            Text(
                                text = "Image will be cached offline and marked Verified.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Text(
                            text = "Paste a direct link to a JPG, PNG, or WebP image.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onImportPhotoFromUrl(trimmedUrl)
                        showPasteUrlDialog = false
                    },
                    enabled = isUrlSyntaxValid && !state.isSavingPhoto
                ) {
                    Text("Save & Verify")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteUrlDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    val activeCropFile = cropSourceFile
    if (activeCropFile != null && onSaveCroppedLocalPhoto != null) {
        val isTemp = cropSourceIsTemp
        PhotoAdjustDialog(
            sourceFile = activeCropFile,
            title = "Adjust Species Photo",
            aspectRatio = 1f,
            onDismiss = {
                cropSourceFile = null
                cropSourceIsTemp = false
                if (isTemp) {
                    runCatching { activeCropFile.delete() }
                }
            },
            onSaveTransform = { transform ->
                val error = onSaveCroppedLocalPhoto(activeCropFile, transform)
                if (error == null) {
                    cropSourceFile = null
                    cropSourceIsTemp = false
                    if (isTemp) {
                        runCatching { activeCropFile.delete() }
                    }
                }
                error
            }
        )
    }
}

@Composable
private fun CandidatePhotoCard(
    candidate: SpeciesPhotoCandidate,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(candidate.previewUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = candidate.matchedTaxon,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(110.dp),
                    loading = {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(110.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                        }
                    },
                    error = {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(110.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BrokenImage,
                                contentDescription = "Preview failed",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                )
                Icon(
                    imageVector = Icons.Rounded.CloudDownload,
                    contentDescription = "Cache locally",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f), RoundedCornerShape(999.dp))
                        .padding(4.dp)
                )
            }
            Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = candidate.sourceName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${candidate.license} • ${candidate.attribution}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
