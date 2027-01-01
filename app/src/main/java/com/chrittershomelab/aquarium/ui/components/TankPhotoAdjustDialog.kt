package com.chrittershomelab.aquarium.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropLandscape
import androidx.compose.material.icons.rounded.CropPortrait
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RotateLeft
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.chrittershomelab.aquarium.data.local.TankPhotoAspectOption
import com.chrittershomelab.aquarium.data.local.TankPhotoStorage
import com.chrittershomelab.aquarium.data.local.TankPhotoTransform
import com.chrittershomelab.aquarium.data.local.TankPhotoTransformMath
import com.chrittershomelab.aquarium.ui.theme.AquaPrimary
import com.chrittershomelab.aquarium.ui.theme.AquaPrimaryContainer
import com.chrittershomelab.aquarium.ui.theme.DeepOutline
import com.chrittershomelab.aquarium.ui.theme.FoamWhite
import com.chrittershomelab.aquarium.ui.theme.MistTeal
import com.chrittershomelab.aquarium.ui.theme.OceanAbyss
import com.chrittershomelab.aquarium.ui.theme.OceanDeep
import com.chrittershomelab.aquarium.ui.theme.OceanSlate
import com.chrittershomelab.aquarium.ui.theme.OnAquaPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs

@Composable
fun TankPhotoAdjustDialog(
    sourceFile: File,
    outputDisplayKey: String,
    initialTransform: TankPhotoTransform,
    initialAspectRatio: Float = TankPhotoTransformMath.CROP_ASPECT_RATIO,
    onDismiss: () -> Unit,
    onSaved: (displayFileName: String, updatedTransform: TankPhotoTransform, updatedAt: Long) -> Unit
) {
    val context = LocalContext.current
    val initialOption = remember(initialAspectRatio) {
        TankPhotoAspectOption.closestTo(initialAspectRatio)
    }
    PhotoAdjustDialog(
        sourceFile = sourceFile,
        title = "Adjust Tank Photo",
        aspectRatio = initialOption.aspectRatio,
        aspectOptions = TankPhotoAspectOption.entries,
        initialTransform = initialTransform,
        onDismiss = onDismiss,
        onSaveTransform = { _ -> null },
        onSaveTransformWithAspect = { finalTransform, chosenAspectRatio ->
            val baked = TankPhotoStorage.bakeDisplayPhoto(
                context = context,
                sourceFile = sourceFile,
                outputKey = outputDisplayKey,
                transform = finalTransform,
                aspectRatio = chosenAspectRatio
            )
            if (baked != null) {
                onSaved(baked.name, finalTransform, System.currentTimeMillis())
                null
            } else {
                "Could not save cropped photo."
            }
        }
    )
}

@Composable
fun PhotoAdjustDialog(
    sourceFile: File,
    title: String,
    aspectRatio: Float,
    initialTransform: TankPhotoTransform = TankPhotoTransform(),
    aspectOptions: List<TankPhotoAspectOption> = emptyList(),
    onDismiss: () -> Unit,
    onSaveTransform: suspend (transform: TankPhotoTransform) -> String?,
    onSaveTransformWithAspect: (suspend (transform: TankPhotoTransform, aspectRatio: Float) -> String?)? = null
) {
    val scope = rememberCoroutineScope()

    val (initBaseDeg, initStraightenDeg) = remember(initialTransform.rotationDeg) {
        TankPhotoTransformMath.decomposeRotation(initialTransform.rotationDeg)
    }

    var selectedAspectRatio by remember(aspectRatio, sourceFile.absolutePath) {
        mutableFloatStateOf(aspectRatio)
    }

    var previewBitmap by remember(sourceFile.absolutePath) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(sourceFile.absolutePath) { mutableStateOf(true) }
    var loadError by remember(sourceFile.absolutePath) { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    var panX by remember(initialTransform) { mutableFloatStateOf(initialTransform.panX.coerceIn(-1f, 1f)) }
    var panY by remember(initialTransform) { mutableFloatStateOf(initialTransform.panY.coerceIn(-1f, 1f)) }
    var zoom by remember(initialTransform) {
        mutableFloatStateOf(initialTransform.zoom.coerceIn(TankPhotoTransformMath.MIN_ZOOM, TankPhotoTransformMath.MAX_ZOOM))
    }
    var baseRotationDeg by remember(initialTransform) { mutableIntStateOf(initBaseDeg) }
    var straightenDeg by remember(initialTransform) { mutableFloatStateOf(initStraightenDeg) }
    var cropSizePx by remember { mutableStateOf(IntSize.Zero) }

    val totalRotationDeg = TankPhotoTransformMath.normalizeDegrees(baseRotationDeg + straightenDeg)

    LaunchedEffect(sourceFile.absolutePath) {
        isLoading = true
        loadError = null
        val decoded = withContext(Dispatchers.IO) {
            TankPhotoStorage.decodePreviewBitmap(sourceFile, maxDimension = 1400)
        }
        if (decoded == null) {
            loadError = "Unable to load this photo. Try picking another image."
        }
        previewBitmap = decoded
        isLoading = false
    }

    DisposableEffect(previewBitmap) {
        val bmp = previewBitmap
        onDispose {
            if (bmp != null && !bmp.isRecycled) {
                bmp.recycle()
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(OceanAbyss),
            color = OceanAbyss
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isSaving
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cancel photo adjustment",
                            tint = FoamWhite
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = FoamWhite
                    )
                    Button(
                        onClick = {
                            if (previewBitmap == null || isSaving) return@Button
                            isSaving = true
                            val finalTransform = TankPhotoTransform(
                                panX = panX.coerceIn(-1f, 1f),
                                panY = panY.coerceIn(-1f, 1f),
                                zoom = zoom.coerceIn(TankPhotoTransformMath.MIN_ZOOM, TankPhotoTransformMath.MAX_ZOOM),
                                rotationDeg = totalRotationDeg
                            )
                            scope.launch {
                                val error = if (onSaveTransformWithAspect != null) {
                                    onSaveTransformWithAspect(finalTransform, selectedAspectRatio)
                                } else {
                                    onSaveTransform(finalTransform)
                                }
                                isSaving = false
                                if (error != null) {
                                    loadError = error
                                }
                            }
                        },
                        enabled = previewBitmap != null && !isSaving,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AquaPrimary,
                            contentColor = OnAquaPrimary
                        )
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = OnAquaPrimary
                            )
                        } else {
                            Text("Save", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Center Crop Frame (aspect ratio matched to destination, bounded for both landscape & portrait)
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val captionReserve = 28.dp
                    val availW = maxWidth
                    val availH = (maxHeight - captionReserve).coerceAtLeast(120.dp)
                    val safeAspect = selectedAspectRatio.coerceAtLeast(0.2f)
                    val frameW = if (availW / availH > safeAspect) availH * safeAspect else availW
                    val frameH = frameW / safeAspect

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(frameW)
                                .height(frameH)
                                .clip(RoundedCornerShape(14.dp))
                                .background(OceanDeep)
                                .border(1.5.dp, AquaPrimary.copy(alpha = 0.75f), RoundedCornerShape(14.dp))
                                .clipToBounds()
                                .onSizeChanged { cropSizePx = it }
                                .pointerInput(previewBitmap, cropSizePx, totalRotationDeg) {
                                    val bmp = previewBitmap ?: return@pointerInput
                                    if (cropSizePx.width <= 0 || cropSizePx.height <= 0) return@pointerInput
                                    detectTransformGestures { _, pan, gestureZoom, _ ->
                                        val updatedZoom = (zoom * gestureZoom)
                                            .coerceIn(TankPhotoTransformMath.MIN_ZOOM, TankPhotoTransformMath.MAX_ZOOM)
                                        zoom = updatedZoom
                                        val (nextX, nextY) = TankPhotoTransformMath.applyScreenDrag(
                                            currentPanX = panX,
                                            currentPanY = panY,
                                            dragX = pan.x,
                                            dragY = pan.y,
                                            imageWidth = bmp.width.toFloat(),
                                            imageHeight = bmp.height.toFloat(),
                                            cropWidth = cropSizePx.width.toFloat(),
                                            cropHeight = cropSizePx.height.toFloat(),
                                            rotationDeg = totalRotationDeg,
                                            zoom = updatedZoom
                                        )
                                        panX = nextX
                                        panY = nextY
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                        val bmp = previewBitmap
                        when {
                            isLoading -> {
                                CircularProgressIndicator(color = AquaPrimary)
                            }
                            loadError != null -> {
                                Text(
                                    text = loadError ?: "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                            bmp != null -> {
                                val drawPaint = remember {
                                    android.graphics.Paint(
                                        android.graphics.Paint.ANTI_ALIAS_FLAG or
                                            android.graphics.Paint.FILTER_BITMAP_FLAG
                                    )
                                }
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val transform = TankPhotoTransform(
                                        panX = panX,
                                        panY = panY,
                                        zoom = zoom,
                                        rotationDeg = totalRotationDeg
                                    )
                                    val matrix = TankPhotoTransformMath.buildDrawMatrix(
                                        imageWidth = bmp.width.toFloat(),
                                        imageHeight = bmp.height.toFloat(),
                                        cropWidth = size.width,
                                        cropHeight = size.height,
                                        transform = transform
                                    )
                                    drawIntoCanvas { canvas ->
                                        canvas.nativeCanvas.drawBitmap(bmp, matrix, drawPaint)
                                    }

                                    // Subtle rule-of-thirds overlay grid
                                    val gridColor = Color.White.copy(alpha = 0.28f)
                                    val thirdW = size.width / 3f
                                    val thirdH = size.height / 3f
                                    drawLine(gridColor, Offset(thirdW, 0f), Offset(thirdW, size.height), strokeWidth = 1f)
                                    drawLine(gridColor, Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height), strokeWidth = 1f)
                                    drawLine(gridColor, Offset(0f, thirdH), Offset(size.width, thirdH), strokeWidth = 1f)
                                    drawLine(gridColor, Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f), strokeWidth = 1f)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Pinch to zoom • Drag to reposition • ${String.format(Locale.US, "%.1f×", zoom)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MistTeal
                    )
                    }
                }

                // Bottom Controls Panel
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = OceanSlate,
                    border = BorderStroke(1.dp, DeepOutline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (aspectOptions.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Frame",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = FoamWhite
                                )
                                Row(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)
                                ) {
                                    aspectOptions.forEach { option ->
                                        val isSelected = abs(selectedAspectRatio - option.aspectRatio) < 0.05f
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = {
                                                selectedAspectRatio = option.aspectRatio
                                                // Re-clamp pan inside the new frame without jarring jumps
                                                panX = panX.coerceIn(-1f, 1f)
                                                panY = panY.coerceIn(-1f, 1f)
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (option.isPortrait) {
                                                        Icons.Rounded.CropPortrait
                                                    } else {
                                                        Icons.Rounded.CropLandscape
                                                    },
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = option.label,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = AquaPrimaryContainer,
                                                selectedLabelColor = FoamWhite,
                                                selectedLeadingIconColor = AquaPrimary,
                                                labelColor = MistTeal,
                                                iconColor = MistTeal
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = isSelected,
                                                borderColor = DeepOutline,
                                                selectedBorderColor = AquaPrimary
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Straighten",
                                style = MaterialTheme.typography.labelLarge,
                                color = FoamWhite
                            )
                            val degLabel = when {
                                abs(straightenDeg) < 0.05f -> "0.0°"
                                straightenDeg > 0f -> String.format(Locale.US, "+%.1f°", straightenDeg)
                                else -> String.format(Locale.US, "%.1f°", straightenDeg)
                            }
                            Text(
                                text = degLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (abs(straightenDeg) < 0.05f) MistTeal else AquaPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            // Subtle 0° center tick indicator
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(22.dp)
                                    .background(FoamWhite.copy(alpha = 0.45f))
                            )
                            Slider(
                                value = straightenDeg,
                                onValueChange = { raw ->
                                    straightenDeg = if (abs(raw) < TankPhotoTransformMath.STRAIGHTEN_SNAP_THRESHOLD_DEG) {
                                        0f
                                    } else {
                                        raw
                                    }
                                },
                                valueRange = TankPhotoTransformMath.MIN_STRAIGHTEN_DEG..TankPhotoTransformMath.MAX_STRAIGHTEN_DEG,
                                colors = SliderDefaults.colors(
                                    thumbColor = AquaPrimary,
                                    activeTrackColor = AquaPrimary,
                                    inactiveTrackColor = DeepOutline
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    baseRotationDeg = (baseRotationDeg + 270) % 360
                                },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, DeepOutline)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RotateLeft,
                                    contentDescription = "Rotate 90 degrees left",
                                    modifier = Modifier.size(18.dp),
                                    tint = FoamWhite
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("-90°", color = FoamWhite)
                            }
                            OutlinedButton(
                                onClick = {
                                    baseRotationDeg = (baseRotationDeg + 90) % 360
                                },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, DeepOutline)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RotateRight,
                                    contentDescription = "Rotate 90 degrees right",
                                    modifier = Modifier.size(18.dp),
                                    tint = FoamWhite
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("+90°", color = FoamWhite)
                            }
                            OutlinedButton(
                                onClick = {
                                    panX = 0f
                                    panY = 0f
                                    zoom = 1f
                                    baseRotationDeg = 0
                                    straightenDeg = 0f
                                },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, DeepOutline)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Reset photo adjustments",
                                    modifier = Modifier.size(18.dp),
                                    tint = FoamWhite
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Reset", color = FoamWhite)
                            }
                        }
                    }
                }
            }
        }
    }
}
