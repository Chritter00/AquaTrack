package com.chrittershomelab.aquarium.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CropRotate
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import com.chrittershomelab.aquarium.data.local.TankPhotoStorage
import com.chrittershomelab.aquarium.data.local.TankPhotoTransformMath
import com.chrittershomelab.aquarium.domain.model.TankSizePreset
import com.chrittershomelab.aquarium.domain.model.TankStage
import com.chrittershomelab.aquarium.domain.model.WaterType
import com.chrittershomelab.aquarium.ui.theme.AquaPrimary
import com.chrittershomelab.aquarium.ui.theme.AquaPrimaryContainer
import com.chrittershomelab.aquarium.ui.theme.OceanAbyss
import com.chrittershomelab.aquarium.ui.theme.OceanSlate
import java.io.File
import java.util.Locale

/**
 * Computes geometric tank gallons from L x W x H (inches) unless the preset is a manual
 * volume override (`RIMLESS_OVERRIDE`). Returns null when dimensions are incomplete or invalid.
 */
fun computeSyncedGallonsText(
    lengthText: String,
    widthText: String,
    heightText: String,
    preset: TankSizePreset
): String? {
    if (preset.isVolumeOverride) return null
    val l = lengthText.toDoubleOrNull() ?: return null
    val w = widthText.toDoubleOrNull() ?: return null
    val h = heightText.toDoubleOrNull() ?: return null
    if (l <= 0.0 || w <= 0.0 || h <= 0.0) return null
    return TankSizePreset.calculateGallons(l, w, h).toString()
}

/**
 * Shared reusable aquarium form fields used by both the Homepage Add/Edit Aquarium dialog
 * and Onboarding Step 2 ("Your First Tank") so both share a single source of truth for
 * photo picking, tank name, size presets, editable L x W x H dimensions, and water type.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TankFormFields(
    currentDisplayFile: File?,
    currentSourceFile: File?,
    photoUpdatedAt: Long,
    isImportingPhoto: Boolean,
    onPickPhotoClick: () -> Unit,
    onAdjustPhotoClick: () -> Unit,
    onRemovePhotoClick: () -> Unit,
    name: String,
    nameError: String?,
    onNameChange: (String) -> Unit,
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
    onSelectPreset: (TankSizePreset) -> Unit,
    onToggleDimensionsEditor: () -> Unit,
    onLengthChange: (String) -> Unit,
    onWidthChange: (String) -> Unit,
    onHeightChange: (String) -> Unit,
    onGallonsChange: (String) -> Unit,
    onCalcVolClick: () -> Unit,
    waterType: WaterType,
    onWaterTypeChange: (WaterType) -> Unit,
    modifier: Modifier = Modifier,
    namePlaceholder: String = "e.g. Study 20G Long",
    nameFocusRequester: FocusRequester? = null,
    onNameFieldTopY: ((Int) -> Unit)? = null,
    onDimensionsSectionTopY: ((Int) -> Unit)? = null
) {
    val context = LocalContext.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Tank Photo section
        Text("Tank Photo", style = MaterialTheme.typography.labelLarge)
        val previewAspectRatio = remember(currentDisplayFile?.absolutePath, photoUpdatedAt) {
            TankPhotoStorage.readImageAspectRatio(currentDisplayFile)
        }
        val isPortraitPhoto = TankPhotoTransformMath.isPortraitAspect(previewAspectRatio)
        val previewContainerModifier = if (isPortraitPhoto) {
            Modifier
                .fillMaxWidth()
                .height(260.dp)
        } else {
            Modifier
                .fillMaxWidth()
                .aspectRatio(TankPhotoTransformMath.CROP_ASPECT_RATIO)
        }
        Box(
            modifier = previewContainerModifier
                .clip(RoundedCornerShape(12.dp))
                .background(if (isPortraitPhoto) OceanAbyss else MaterialTheme.colorScheme.surfaceContainerLow)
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
                    val imageRequest = ImageRequest.Builder(context)
                        .data(currentDisplayFile)
                        .memoryCacheKey("${currentDisplayFile.absolutePath}_$photoUpdatedAt")
                        .diskCacheKey("${currentDisplayFile.absolutePath}_$photoUpdatedAt")
                        .crossfade(true)
                        .build()
                    if (isPortraitPhoto) {
                        // Subtle dimmed backdrop so portrait framing fills the card width cleanly
                        AsyncImage(
                            model = imageRequest,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(0.24f)
                        )
                        AsyncImage(
                            model = imageRequest,
                            contentDescription = "Tank banner photo preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        AsyncImage(
                            model = imageRequest,
                            contentDescription = "Tank banner photo preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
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
        val hasAdjustButton = currentSourceFile != null
        val hasRemoveButton = currentDisplayFile != null || currentSourceFile != null
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onPickPhotoClick,
                enabled = !isImportingPhoto,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = if (currentDisplayFile != null) "Change" else "Pick Photo",
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (hasAdjustButton) {
                OutlinedButton(
                    onClick = onAdjustPhotoClick,
                    enabled = !isImportingPhoto,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CropRotate,
                        contentDescription = "Adjust and straighten photo",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Adjust",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (hasRemoveButton) {
                IconButton(
                    onClick = onRemovePhotoClick,
                    enabled = !isImportingPhoto,
                    modifier = Modifier.size(40.dp)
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
            onValueChange = onNameChange,
            label = { Text("Tank Name *") },
            placeholder = { Text(namePlaceholder) },
            isError = nameError != null,
            supportingText = {
                if (nameError != null) {
                    Text(nameError)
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
                .then(
                    if (nameFocusRequester != null) {
                        Modifier.focusRequester(nameFocusRequester)
                    } else {
                        Modifier
                    }
                )
                .then(
                    if (onNameFieldTopY != null) {
                        Modifier.onGloballyPositioned { coords ->
                            onNameFieldTopY(coords.positionInParent().y.toInt())
                        }
                    } else {
                        Modifier
                    }
                )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onDimensionsSectionTopY != null) {
                        Modifier.onGloballyPositioned { coords ->
                            onDimensionsSectionTopY(coords.positionInParent().y.toInt())
                        }
                    } else {
                        Modifier
                    }
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Tank Size Preset", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TankSizePreset.selectablePresets.forEach { preset ->
                    val isSelected = if (preset.isCustom) {
                        selectedPreset.isCustom
                    } else {
                        selectedPreset == preset
                    }
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectPreset(preset) },
                        label = { Text(preset.shortLabel) }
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
                            onClick = onToggleDimensionsEditor,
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
                            onValueChange = onLengthChange,
                            label = { Text("L (in)") },
                            isError = lengthError,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = widthText,
                            onValueChange = onWidthChange,
                            label = { Text("W (in)") },
                            isError = widthError,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = heightText,
                            onValueChange = onHeightChange,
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
                            onValueChange = onGallonsChange,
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
                        TextButton(onClick = onCalcVolClick) {
                            Text("Calc Vol")
                        }
                    }

                    val parsedGallons = gallonsText.toDoubleOrNull()
                    if (parsedGallons != null && parsedGallons > 1000.0) {
                        Text(
                            text = "Sufficient clearance for Seamoth docking.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                    onClick = { onWaterTypeChange(option) },
                    label = { Text(option.displayName) }
                )
            }
        }
    }
}

/**
 * Shared structured Current Stage selector used by both Onboarding Step 2
 * and the Add/Edit Aquarium dialog.
 */
@Composable
fun TankStageSelector(
    selectedStage: TankStage,
    onStageChange: (TankStage) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Current Stage",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        TankStage.entries.forEach { stage ->
            val selected = selectedStage == stage
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onStageChange(stage) },
                shape = RoundedCornerShape(12.dp),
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
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = { onStageChange(stage) }
                    )
                    Text(
                        text = stage.displayName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
