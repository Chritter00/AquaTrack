package com.chrittershomelab.aquarium.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CropRotate
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.chrittershomelab.aquarium.data.local.TankPhotoEditDraft
import com.chrittershomelab.aquarium.data.local.TankPhotoStorage
import com.chrittershomelab.aquarium.data.local.TankPhotoTransform
import com.chrittershomelab.aquarium.data.local.TankPhotoTransformMath
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.domain.BioloadCalculator
import com.chrittershomelab.aquarium.domain.model.FilterCatalogItem
import com.chrittershomelab.aquarium.domain.model.FilterMediaRating
import com.chrittershomelab.aquarium.domain.model.FilterType
import com.chrittershomelab.aquarium.domain.model.TankSizePreset
import com.chrittershomelab.aquarium.domain.model.WaterType
import com.chrittershomelab.aquarium.domain.model.normalizeTankPlantFlags
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TankEditorDialog(
    initialTank: TankEntity?,
    initialFiltrations: List<TankFiltrationEntity> = emptyList(),
    filterCatalog: List<FilterCatalogItem> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (TankEntity, List<TankFiltrationEntity>, TankPhotoEditDraft?) -> Unit,
    onDelete: ((TankEntity) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val initialPreset = remember(initialTank) {
        if (initialTank == null) {
            TankSizePreset.GALLON_20_LONG
        } else {
            TankSizePreset.fromKey(initialTank.sizePreset)
                ?: TankSizePreset.inferFromDimensions(
                    initialTank.lengthIn,
                    initialTank.widthIn,
                    initialTank.heightIn,
                    initialTank.gallons
                )
        }
    }

    var name by remember(initialTank) { mutableStateOf(initialTank?.name ?: "") }
    var selectedPreset by remember(initialTank) { mutableStateOf(initialPreset) }
    var lengthText by remember(initialTank) {
        mutableStateOf((initialTank?.lengthIn ?: initialPreset.lengthIn ?: 30.0).toString())
    }
    var widthText by remember(initialTank) {
        mutableStateOf((initialTank?.widthIn ?: initialPreset.widthIn ?: 12.0).toString())
    }
    var heightText by remember(initialTank) {
        mutableStateOf((initialTank?.heightIn ?: initialPreset.heightIn ?: 12.0).toString())
    }
    var gallonsText by remember(initialTank) {
        mutableStateOf((initialTank?.gallons ?: initialPreset.gallons ?: 20.0).toString())
    }
    var isPlanted by remember(initialTank) {
        val initialWaterType = initialTank?.waterType ?: WaterType.FRESHWATER
        mutableStateOf(initialWaterType == WaterType.FRESHWATER && (initialTank?.isPlanted ?: false))
    }
    var hasCo2 by remember(initialTank) {
        val initialWaterType = initialTank?.waterType ?: WaterType.FRESHWATER
        val initialPlanted = initialWaterType == WaterType.FRESHWATER && (initialTank?.isPlanted ?: false)
        mutableStateOf(initialPlanted && initialTank.hasCo2)
    }
    var lightHoursText by remember(initialTank) {
        val rawHours = initialTank?.lightHoursPerDay ?: 8f
        val initialHours = if (rawHours > 0f) rawHours.coerceIn(0f, 24f) else 8f
        mutableStateOf(
            if (initialHours == initialHours.toInt().toFloat()) {
                initialHours.toInt().toString()
            } else {
                String.format(Locale.US, "%.1f", initialHours)
            }
        )
    }
    var photoDraft by remember(initialTank) {
        mutableStateOf(
            TankPhotoEditDraft(
                photoFileName = initialTank?.photoFileName,
                panX = initialTank?.photoPanX ?: 0f,
                panY = initialTank?.photoPanY ?: 0f,
                zoom = initialTank?.photoZoom ?: 1f,
                rotationDeg = initialTank?.photoRotationDeg ?: 0f,
                photoUpdatedAt = initialTank?.photoUpdatedAt ?: 0L
            )
        )
    }
    var isImportingPhoto by remember { mutableStateOf(false) }
    var showPhotoAdjustDialog by remember { mutableStateOf(false) }
    var isWalstadMethod by remember(initialTank) {
        val initialWaterType = initialTank?.waterType ?: WaterType.FRESHWATER
        val initialPlanted = initialWaterType == WaterType.FRESHWATER && (initialTank?.isPlanted ?: false)
        mutableStateOf(initialPlanted && initialTank.isWalstadMethod)
    }
    var showWalstadConfirmDialog by remember { mutableStateOf(false) }
    var showWalstadInfoDialog by remember { mutableStateOf(false) }
    var waterType by remember(initialTank) {
        mutableStateOf(initialTank?.waterType ?: WaterType.FRESHWATER)
    }
    var notes by remember(initialTank) { mutableStateOf(initialTank?.notes ?: "") }
    var filtrations by remember(initialTank, initialFiltrations) {
        mutableStateOf(
            BioloadCalculator.stripLegacyPlaceholderFiltersForWalstad(
                isWalstadMethod = initialTank?.isWalstadMethod ?: false,
                filtrations = initialFiltrations
            )
        )
    }
    var nextTempFilterId by remember { mutableLongStateOf(-10L) }
    var showAddFilterPicker by remember { mutableStateOf(false) }
    var filterBeingReplaced by remember { mutableStateOf<TankFiltrationEntity?>(null) }
    var showDimensionsEditor by remember(initialTank) { mutableStateOf(initialPreset.isCustom) }
    var nameError by remember { mutableStateOf<String?>(null) }
    var lengthError by remember { mutableStateOf(false) }
    var widthError by remember { mutableStateOf(false) }
    var heightError by remember { mutableStateOf(false) }
    var gallonsError by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val scrollState = rememberScrollState()
    val nameFocusRequester = remember { FocusRequester() }
    var nameFieldTopY by remember { mutableIntStateOf(0) }
    var dimensionsSectionTopY by remember { mutableIntStateOf(0) }

    fun clearBannerIfValid() {
        val hasFieldError = nameError != null || lengthError || widthError || heightError || gallonsError
        if (!hasFieldError) {
            errorText = null
        }
    }

    val stagingKeyBase = remember(initialTank) {
        "pending_${initialTank?.id ?: 0L}_${UUID.randomUUID().toString().take(8)}"
    }

    fun dismissAndDiscardPendingPhoto() {
        val currentDraft = photoDraft
        if (currentDraft.pendingSourceKey != null || currentDraft.pendingDisplayKey != null) {
            scope.launch {
                TankPhotoStorage.discardPendingEdit(context, currentDraft)
            }
        }
        onDismiss()
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isImportingPhoto = true
        errorText = null
        scope.launch {
            val newSourceKey = "${stagingKeyBase}_${System.currentTimeMillis()}"
            val importedSource = TankPhotoStorage.importSourcePhoto(
                context = context,
                sourceUri = uri,
                key = newSourceKey
            )
            if (importedSource == null) {
                isImportingPhoto = false
                errorText = "Could not decode the selected image. Try another photo."
                return@launch
            }
            val bakedDisplay = TankPhotoStorage.bakeDisplayPhoto(
                context = context,
                sourceFile = importedSource,
                outputKey = newSourceKey,
                transform = TankPhotoTransform()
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
    val currentSourceFile: File? = remember(photoDraft, initialTank) {
        if (photoDraft.removed) {
            null
        } else {
            TankPhotoStorage.resolveSourceFile(
                context = context,
                tankId = initialTank?.id ?: 0L,
                pendingSourceKey = photoDraft.pendingSourceKey
            )
        }
    }

    fun syncGallonsIfNeeded(lStr: String, wStr: String, hStr: String, preset: TankSizePreset) {
        if (preset.isVolumeOverride) return
        val l = lStr.toDoubleOrNull() ?: return
        val w = wStr.toDoubleOrNull() ?: return
        val h = hStr.toDoubleOrNull() ?: return
        if (l > 0.0 && w > 0.0 && h > 0.0) {
            gallonsText = TankSizePreset.calculateGallons(l, w, h).toString()
        }
    }

    AlertDialog(
        onDismissRequest = { dismissAndDiscardPendingPhoto() },
        title = {
            Text(if (initialTank == null) "New Aquarium" else "Edit Aquarium")
        },
        text = {
            val containerColor = AlertDialogDefaults.containerColor
            val scrollbarColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
            val scrollbarTrackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.10f)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .drawWithContent {
                                drawContent()
                                val maxScroll = scrollState.maxValue
                                if (maxScroll > 0 && size.height > 0f) {
                                    val barWidth = 3.dp.toPx()
                                    val endPadding = 0.dp.toPx()
                                    val trackHeight = size.height
                                    val contentHeight = trackHeight + maxScroll
                                    val thumbHeight = (trackHeight / contentHeight * trackHeight)
                                        .coerceAtLeast(28.dp.toPx())
                                        .coerceAtMost(trackHeight)
                                    val scrollFraction = (scrollState.value.toFloat() / maxScroll.toFloat())
                                        .coerceIn(0f, 1f)
                                    val thumbTop = (trackHeight - thumbHeight) * scrollFraction
                                    val barX = size.width - barWidth - endPadding
                                    drawRoundRect(
                                        color = scrollbarTrackColor,
                                        topLeft = Offset(barX, 0f),
                                        size = Size(barWidth, trackHeight),
                                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                                    )
                                    drawRoundRect(
                                        color = scrollbarColor,
                                        topLeft = Offset(barX, thumbTop),
                                        size = Size(barWidth, thumbHeight),
                                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                                    )
                                }
                            }
                            .verticalScroll(scrollState)
                            .padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                // Tank Photo section
                Text("Tank Photo", style = MaterialTheme.typography.labelLarge)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(TankPhotoTransformMath.CROP_ASPECT_RATIO)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isImportingPhoto -> {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        }
                        currentDisplayFile != null -> {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(currentDisplayFile)
                                    .memoryCacheKey("${currentDisplayFile.absolutePath}_${photoDraft.photoUpdatedAt}")
                                    .diskCacheKey("${currentDisplayFile.absolutePath}_${photoDraft.photoUpdatedAt}")
                                    .crossfade(true)
                                    .build(),
                                contentDescription = "Tank banner photo preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        else -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AddPhotoAlternate,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(28.dp)
                                )
                                Text(
                                    text = "No tank photo set",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isImportingPhoto,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (currentDisplayFile != null) "Change" else "Pick Photo",
                            maxLines = 1
                        )
                    }
                    if (currentSourceFile != null) {
                        OutlinedButton(
                            onClick = { showPhotoAdjustDialog = true },
                            enabled = !isImportingPhoto
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CropRotate,
                                contentDescription = "Adjust and straighten photo",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Adjust", maxLines = 1)
                        }
                    }
                    if (currentDisplayFile != null || currentSourceFile != null) {
                        IconButton(
                            onClick = {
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
                            enabled = !isImportingPhoto
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove tank photo",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                HorizontalDivider()

                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (nameError != null && it.isNotBlank()) {
                            nameError = null
                            clearBannerIfValid()
                        }
                    },
                    label = { Text("Tank Name *") },
                    placeholder = { Text("e.g. Study 20G Long") },
                    isError = nameError != null,
                    supportingText = {
                        if (nameError != null) {
                            Text(nameError!!)
                        } else {
                            Text(
                                "Required",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(nameFocusRequester)
                        .onGloballyPositioned { coords ->
                            nameFieldTopY = coords.positionInParent().y.toInt()
                        }
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coords ->
                            dimensionsSectionTopY = coords.positionInParent().y.toInt()
                        },
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Tank Size Preset", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TankSizePreset.selectablePresets.forEach { preset ->
                            val labelText = preset.shortLabel
                            val isSelected = if (preset.isCustom) {
                                selectedPreset.isCustom
                            } else {
                                selectedPreset == preset
                            }
                            FilterChip(
                                selected = isSelected,
                                onClick = {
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
                                        clearBannerIfValid()
                                    } else {
                                        if (!selectedPreset.isCustom) {
                                            selectedPreset = TankSizePreset.CUSTOM
                                        }
                                        showDimensionsEditor = true
                                    }
                                },
                                label = { Text(labelText) }
                            )
                        }
                    }

                    val liveL = lengthText.toDoubleOrNull() ?: 0.0
                    val liveW = widthText.toDoubleOrNull() ?: 0.0
                    val liveH = heightText.toDoubleOrNull() ?: 0.0
                    val liveG = gallonsText.toDoubleOrNull() ?: 0.0
                    val liveFootprint = TankSizePreset.calculateFootprintAreaSqIn(liveL, liveW)
                    val liveGeomGallons = TankSizePreset.calculateGallons(liveL, liveW, liveH)
                    val hasDimensionError = lengthError || widthError || heightError || gallonsError

                    if (!selectedPreset.isCustom) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (hasDimensionError) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val lFmt = String.format(Locale.US, "%.1f", liveL)
                                val wFmt = String.format(Locale.US, "%.1f", liveW)
                                val hFmt = String.format(Locale.US, "%.1f", liveH)
                                val gFmt = String.format(Locale.US, "%.1f", liveG)
                                val geoFmt = String.format(Locale.US, "%.1f", liveGeomGallons)
                                Text(
                                    text = "$lFmt\" × $wFmt\" × $hFmt\" · $gFmt gal ($geoFmt geo)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (hasDimensionError) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = { showDimensionsEditor = !showDimensionsEditor },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (showDimensionsEditor) {
                                            Icons.Rounded.ExpandLess
                                        } else {
                                            Icons.Rounded.Edit
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (showDimensionsEditor) "Hide" else "Edit",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = showDimensionsEditor || selectedPreset.isCustom,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = lengthText,
                                    onValueChange = {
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
                                        clearBannerIfValid()
                                    },
                                    label = { Text("L (in)") },
                                    isError = lengthError,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = widthText,
                                    onValueChange = {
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
                                        clearBannerIfValid()
                                    },
                                    label = { Text("W (in)") },
                                    isError = widthError,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = heightText,
                                    onValueChange = {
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
                                        clearBannerIfValid()
                                    },
                                    label = { Text("H (in)") },
                                    isError = heightError,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = gallonsText,
                                    onValueChange = {
                                        gallonsText = it
                                        gallonsError = false
                                        selectedPreset = TankSizePreset.RIMLESS_OVERRIDE
                                        clearBannerIfValid()
                                    },
                                    label = {
                                        Text(
                                            if (selectedPreset.isVolumeOverride) {
                                                "Override Gallons"
                                            } else {
                                                "Gallons / Override"
                                            }
                                        )
                                    },
                                    isError = gallonsError,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        val l = lengthText.toDoubleOrNull() ?: 0.0
                                        val w = widthText.toDoubleOrNull() ?: 0.0
                                        val h = heightText.toDoubleOrNull() ?: 0.0
                                        if (l > 0 && w > 0 && h > 0) {
                                            gallonsText = TankSizePreset.calculateGallons(l, w, h).toString()
                                            selectedPreset = TankSizePreset.CUSTOM
                                            gallonsError = false
                                            clearBannerIfValid()
                                        }
                                    }
                                ) {
                                    Text("Calc Vol")
                                }
                            }

                            if (hasDimensionError) {
                                Text(
                                    text = "Enter positive values for L, W, H, and gallons.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }

                            Text(
                                text = "Footprint: ${liveFootprint.toInt()} sq in • Geometric: $liveGeomGallons gal",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Text("Water Type", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WaterType.selectableOptions.forEach { option ->
                        FilterChip(
                            selected = waterType == option,
                            onClick = {
                                waterType = option
                                if (option != WaterType.FRESHWATER) {
                                    isPlanted = false
                                    isWalstadMethod = false
                                    hasCo2 = false
                                    lightHoursText = ""
                                }
                            },
                            label = { Text(option.displayName) }
                        )
                    }
                }

                AnimatedVisibility(
                    visible = waterType == WaterType.FRESHWATER,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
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
                                onCheckedChange = { checked ->
                                    isPlanted = checked
                                    if (checked) {
                                        if ((lightHoursText.toFloatOrNull() ?: 0f) <= 0f) {
                                            lightHoursText = "8"
                                        }
                                    } else {
                                        isWalstadMethod = false
                                        hasCo2 = false
                                        lightHoursText = ""
                                    }
                                }
                            )
                        }

                        AnimatedVisibility(
                            visible = isPlanted,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Light Photoperiod (hrs/day) section
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Light Photoperiod (hrs/day)",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "Daily photoperiod for planted tanks",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        IconButton(
                                            onClick = {
                                                val current = lightHoursText.toFloatOrNull() ?: 8f
                                                val next = (current - 0.5f).coerceIn(0f, 24f)
                                                lightHoursText = if (next == next.toInt().toFloat()) {
                                                    next.toInt().toString()
                                                } else {
                                                    String.format(Locale.US, "%.1f", next)
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Remove,
                                                contentDescription = "Decrease light duration by 0.5 hours"
                                            )
                                        }
                                        OutlinedTextField(
                                            value = lightHoursText,
                                            onValueChange = { raw ->
                                                if (raw.isEmpty() || raw.matches(Regex("^\\d{0,2}(\\.\\d{0,1})?$"))) {
                                                    lightHoursText = raw
                                                }
                                            },
                                            label = { Text("Hours / day") },
                                            suffix = { Text("h") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = {
                                                val current = lightHoursText.toFloatOrNull() ?: 8f
                                                val next = (current + 0.5f).coerceIn(0f, 24f)
                                                lightHoursText = if (next == next.toInt().toFloat()) {
                                                    next.toInt().toString()
                                                } else {
                                                    String.format(Locale.US, "%.1f", next)
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Add,
                                                contentDescription = "Increase light duration by 0.5 hours"
                                            )
                                        }
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        listOf(6f, 8f, 10f, 12f).forEach { presetHrs ->
                                            val currentHrs = lightHoursText.toFloatOrNull()
                                            FilterChip(
                                                selected = currentHrs != null && kotlin.math.abs(currentHrs - presetHrs) < 0.05f,
                                                onClick = { lightHoursText = presetHrs.toInt().toString() },
                                                label = { Text("${presetHrs.toInt()}h") }
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("CO₂ Injection", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "Increases plant nutrient uptake offset",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(checked = hasCo2, onCheckedChange = { hasCo2 = it })
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "Walstad Method (Dirted / Natural Planted Tank)",
                                                style = MaterialTheme.typography.titleSmall,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            IconButton(
                                                onClick = { showWalstadInfoDialog = true },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Info,
                                                    contentDescription = "About Walstad Method",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            "Suppresses <3x turnover warning and raises plant offset cap",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Switch(
                                        checked = isWalstadMethod,
                                        onCheckedChange = { wantEnabled ->
                                            if (wantEnabled && !isWalstadMethod) {
                                                showWalstadConfirmDialog = true
                                            } else if (!wantEnabled) {
                                                isWalstadMethod = false
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()
                Text("Filtration Setup", style = MaterialTheme.typography.labelLarge)
                if (filtrations.isEmpty()) {
                    Text(
                        text = "No filters configured yet (0% filtration offset).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        filtrations.forEach { filter ->
                            val loadedGph = BioloadCalculator.resolvedLoadedGph(filter)
                            val stagesLabel = buildString {
                                if (filter.hasMechanical) append("M")
                                if (filter.hasBiological) append("B")
                                if (filter.hasChemical) append("C")
                            }.ifEmpty { "None" }
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = filter.label.ifBlank { filter.filterType.displayName },
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            text = "${filter.filterType.shortLabel} • ${formatSpecNumber(loadedGph)} GPH • $stagesLabel",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { filterBeingReplaced = filter }) {
                                            Icon(
                                                imageVector = Icons.Rounded.SwapHoriz,
                                                contentDescription = "Change filter model",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Switch(
                                            checked = filter.enabled,
                                            onCheckedChange = { enabled ->
                                                filtrations = filtrations.map {
                                                    if (it.id == filter.id) it.copy(enabled = enabled) else it
                                                }
                                            }
                                        )
                                        IconButton(
                                            onClick = {
                                                filtrations = filtrations.filterNot { it.id == filter.id }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Remove filter",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = { showAddFilterPicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (filterCatalog.isNotEmpty()) {
                            "Add Filter (${filterCatalog.size} models + Custom)"
                        } else {
                            "Add Filter"
                        }
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Equipment / Notes") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                if (initialTank != null && onDelete != null) {
                    TextButton(
                        onClick = {
                            onDelete(initialTank)
                            onDismiss()
                        }
                    ) {
                        Text("Delete Tank", color = MaterialTheme.colorScheme.error)
                    }
                }
                    }

                    // Subtle top scroll-fade indicator
                    if (scrollState.canScrollBackward) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(16.dp)
                                .align(Alignment.TopCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(containerColor, Color.Transparent)
                                    )
                                )
                        )
                    }

                    // Subtle bottom scroll-fade indicator when more fields lie below
                    if (scrollState.canScrollForward) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(24.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, containerColor)
                                    )
                                )
                        )
                    }
                }

                // Persistent subtle divider separating scrollable content from fixed footer
                HorizontalDivider(
                    modifier = Modifier.padding(top = 6.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(
                        alpha = if (scrollState.canScrollForward) 0.9f else 0.45f
                    )
                )

                // Fixed error banner directly above Cancel / Save button bar
                AnimatedVisibility(
                    visible = errorText != null,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = errorText.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmedName = name.trim()
                    val l = lengthText.toDoubleOrNull()
                    val w = widthText.toDoubleOrNull()
                    val h = heightText.toDoubleOrNull()
                    val g = gallonsText.toDoubleOrNull()
                    val parsedLightHours = lightHoursText.toFloatOrNull()?.coerceIn(0f, 24f) ?: 8f

                    val missingName = trimmedName.isEmpty()
                    val invalidL = l == null || l <= 0.0
                    val invalidW = w == null || w <= 0.0
                    val invalidH = h == null || h <= 0.0
                    val invalidG = g == null || g <= 0.0
                    val invalidDims = invalidL || invalidW || invalidH || invalidG

                    nameError = if (missingName) "Please enter a tank name" else null
                    lengthError = invalidL
                    widthError = invalidW
                    heightError = invalidH
                    gallonsError = invalidG

                    if (missingName || invalidDims) {
                        errorText = when {
                            missingName && invalidDims -> "Enter a tank name and positive dimensions."
                            missingName -> "Please enter a tank name before saving."
                            else -> "Enter positive values for tank dimensions and gallons."
                        }
                        if (!missingName && invalidDims) {
                            showDimensionsEditor = true
                        }
                        scope.launch {
                            val targetY = if (missingName) {
                                (nameFieldTopY - 24).coerceAtLeast(0)
                            } else {
                                (dimensionsSectionTopY - 24).coerceAtLeast(0)
                            }
                            scrollState.animateScrollTo(targetY)
                            if (missingName) {
                                runCatching { nameFocusRequester.requestFocus() }
                            }
                        }
                    } else {
                        val draftToCommit = photoDraft.takeIf {
                            it.removed || it.pendingSourceKey != null || it.pendingDisplayKey != null
                        }
                        val normalizedFlags = normalizeTankPlantFlags(
                            waterType = waterType,
                            isPlanted = isPlanted,
                            hasCo2 = hasCo2,
                            isWalstadMethod = isWalstadMethod,
                            lightHoursPerDay = parsedLightHours
                        )
                        onSave(
                            TankEntity(
                                id = initialTank?.id ?: 0L,
                                name = trimmedName,
                                lengthIn = l,
                                widthIn = w,
                                heightIn = h,
                                gallons = g,
                                hasCo2 = normalizedFlags.hasCo2,
                                waterType = normalizedFlags.waterType,
                                notes = notes.trim(),
                                sizePreset = selectedPreset.name,
                                isWalstadMethod = normalizedFlags.isWalstadMethod,
                                photoFileName = if (photoDraft.removed) null else initialTank?.photoFileName,
                                photoPanX = if (photoDraft.removed) 0f else photoDraft.panX,
                                photoPanY = if (photoDraft.removed) 0f else photoDraft.panY,
                                photoZoom = if (photoDraft.removed) 1f else photoDraft.zoom,
                                photoRotationDeg = if (photoDraft.removed) 0f else photoDraft.rotationDeg,
                                photoUpdatedAt = if (photoDraft.removed) 0L else photoDraft.photoUpdatedAt,
                                lightHoursPerDay = normalizedFlags.lightHoursPerDay,
                                isPlanted = normalizedFlags.isPlanted
                            ),
                            filtrations,
                            draftToCommit
                        )
                        onDismiss()
                    }
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = { dismissAndDiscardPendingPhoto() }) {
                Text("Cancel")
            }
        }
    )

    if (showPhotoAdjustDialog && currentSourceFile != null) {
        val outputDisplayKey = photoDraft.pendingSourceKey ?: "${stagingKeyBase}_adj_${System.currentTimeMillis()}"
        TankPhotoAdjustDialog(
            sourceFile = currentSourceFile,
            outputDisplayKey = outputDisplayKey,
            initialTransform = TankPhotoTransform(
                panX = photoDraft.panX,
                panY = photoDraft.panY,
                zoom = photoDraft.zoom,
                rotationDeg = photoDraft.rotationDeg
            ),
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

    if (showAddFilterPicker) {
        FilterPickerDialog(
            catalog = filterCatalog,
            tankId = initialTank?.id ?: 0L,
            onDismiss = { showAddFilterPicker = false },
            onSelect = { selected ->
                filtrations = filtrations + selected.copy(
                    id = nextTempFilterId--,
                    tankId = initialTank?.id ?: 0L
                )
                showAddFilterPicker = false
            }
        )
    }

    filterBeingReplaced?.let { existing ->
        FilterPickerDialog(
            catalog = filterCatalog,
            initialFilter = existing,
            tankId = existing.tankId,
            onDismiss = { filterBeingReplaced = null },
            onSelect = { updated ->
                filtrations = filtrations.map {
                    if (it.id == existing.id) updated.copy(id = existing.id, tankId = existing.tankId) else it
                }
                filterBeingReplaced = null
            }
        )
    }

    if (showWalstadConfirmDialog) {
        WalstadMethodConfirmationDialog(
            readOnly = false,
            onConfirm = {
                isWalstadMethod = true
                filtrations = BioloadCalculator.stripLegacyPlaceholderFiltersForWalstad(
                    isWalstadMethod = true,
                    filtrations = filtrations
                )
                showWalstadConfirmDialog = false
            },
            onDismiss = { showWalstadConfirmDialog = false }
        )
    }

    if (showWalstadInfoDialog) {
        WalstadMethodConfirmationDialog(
            readOnly = true,
            onConfirm = { showWalstadInfoDialog = false },
            onDismiss = { showWalstadInfoDialog = false }
        )
    }
}

@Composable
fun WalstadMethodConfirmationDialog(
    readOnly: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    var acknowledged by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("What is the Walstad Method?") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "The Walstad Method is a natural, low-tech aquarium approach developed by Diana Walstad. It uses organic soil capped with sand or fine gravel and dense, fast-growing live plants to handle biological filtration naturally—often with little to no mechanical filter, low-to-moderate lighting, and minimal water changes once balanced.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "A Proper Walstad Setup Requires:",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "• Soil Substrate + Cap: 1 inch of organic potting soil (no synthetic fertilizers or perlite) capped with 1–2 inches of inert sand or fine gravel to prevent leaching.\n" +
                        "• Heavy Planting from Day One: At least 70% of the substrate should be densely planted—prioritizing fast-growing stem plants and floating plants that absorb ammonia, nitrite, and nitrate directly.\n" +
                        "• Light Bioload & Patience: Stock slowly and lightly. The tank must be balanced and showing active plant growth before adding fish.\n" +
                        "• Surface Movement: Even without a filter, mild surface agitation (e.g., an airstone or gentle powerhead) is often needed for oxygen exchange at night.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Warning: Enabling this mode disables the under-3x filtration warning and adjusts plant bioload offsets. Do not enable this for standard gravel/bare-bottom tanks or lightly planted aquariums—doing so can hide dangerous filtration deficits and lead to ammonia spikes or fish loss.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Medium
                )
                if (!readOnly) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = acknowledged,
                            onCheckedChange = { acknowledged = it }
                        )
                        Text(
                            text = "I understand this tank uses a soil substrate and heavy planting to replace standard mechanical filtration.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (readOnly) {
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            } else {
                TextButton(
                    onClick = onConfirm,
                    enabled = acknowledged
                ) {
                    Text("Enable Walstad Method")
                }
            }
        },
        dismissButton = {
            if (!readOnly) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}
