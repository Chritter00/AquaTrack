package com.chrittershomelab.aquarium.ui.onboarding

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.chrittershomelab.aquarium.ui.theme.AquaPrimary
import com.chrittershomelab.aquarium.ui.theme.OceanSlate
import com.chrittershomelab.aquarium.ui.theme.OnAquaPrimary
import kotlin.math.roundToInt

enum class SpotlightTargetId {
    HOME_DASHBOARD,
    BIOLOAD_TAB,
    SPECIES_TAB,
    WATER_TAB,
    CARE_TAB,
    SETTINGS_ICON
}

data class SpotlightTourStop(
    val targetId: SpotlightTargetId,
    val title: String,
    val description: String,
    val isCircular: Boolean = false
)

val AquaTrackTourStops: List<SpotlightTourStop> = listOf(
    SpotlightTourStop(
        targetId = SpotlightTargetId.HOME_DASHBOARD,
        title = "Home Dashboard",
        description = "Your tank at a glance: Tank Bioload, quick \"+ Log New Test\" / \"+ Log WC\" actions, Maintenance Queue, and Residents & Flora. Use the top bar to edit or add tanks. Tap a card or swipe to switch tabs."
    ),
    SpotlightTourStop(
        targetId = SpotlightTargetId.BIOLOAD_TAB,
        title = "Bioload Tab",
        description = "Check your stocking load with the expandable \"How this is calculated\" breakdown, manage Filtration Equipment & Media (real turnover and 3-stage filter offset), and test additions using the live Stocking Simulator (+/- controls)."
    ),
    SpotlightTourStop(
        targetId = SpotlightTargetId.SPECIES_TAB,
        title = "Species Tab",
        description = "Browse the offline-cached Species Catalog for fish, plants, and invertebrates, search the Aquarist Atlas for Hobby Variants, and add custom species via \"+ Add\"."
    ),
    SpotlightTourStop(
        targetId = SpotlightTargetId.WATER_TAB,
        title = "Water Tab",
        description = "Log water tests (including Planted & Advanced Parameters like GH, KH, TDS, and PO4), review Compatibility Conflict alerts and Plant Nutrient Focus, and use the Water Change calculator with treatment/additive dosing (Conditioners, Fertilizers, Minerals, Bacteria)."
    ),
    SpotlightTourStop(
        targetId = SpotlightTargetId.CARE_TAB,
        title = "Care Tab",
        description = "Manage offline WorkManager maintenance reminders, use quick actions (Complete, +1d snooze, + Note), and schedule or toggle recurring care tasks."
    ),
    SpotlightTourStop(
        targetId = SpotlightTargetId.SETTINGS_ICON,
        title = "Settings",
        description = "Customize Units, Water Change Method, Calendar Sync, Notification Styles, and Backup & Sync. Toggle \"I'm an experienced fish keeper\" to soften overstocking alerts, or replay this tour anytime.",
        isCircular = true
    )
)

class SpotlightTargetRegistry {
    private val boundsMap = mutableStateMapOf<SpotlightTargetId, Rect>()

    fun update(id: SpotlightTargetId, bounds: Rect) {
        if (bounds.width > 0f && bounds.height > 0f) {
            boundsMap[id] = bounds
        }
    }

    fun get(id: SpotlightTargetId): Rect? = boundsMap[id]
}

val LocalSpotlightTargetRegistry = compositionLocalOf<SpotlightTargetRegistry?> { null }

/**
 * Registers a Composable's screen bounds in root coordinates so the spotlight tour overlay
 * can highlight it accurately across any screen size or orientation.
 */
@Composable
fun Modifier.spotlightTarget(id: SpotlightTargetId): Modifier {
    val registry = LocalSpotlightTargetRegistry.current ?: return this
    return this.onGloballyPositioned { coordinates ->
        registry.update(id, coordinates.boundsInRoot())
    }
}

/**
 * Reusable interactive spotlight / coach-mark tour overlay rendered on top of the live scaffold.
 */
@Composable
fun SpotlightTourOverlay(
    visible: Boolean,
    registry: SpotlightTargetRegistry,
    stops: List<SpotlightTourStop> = AquaTrackTourStops,
    onStepChanged: suspend (SpotlightTourStop) -> Unit,
    onFinishOrSkip: () -> Unit
) {
    if (!visible || stops.isEmpty()) return

    var requestedIndex by remember(visible) { mutableIntStateOf(0) }
    var displayedIndex by remember(visible) { mutableIntStateOf(0) }
    val requestedStop = stops[requestedIndex.coerceIn(0, stops.lastIndex)]
    val currentStop = stops[displayedIndex.coerceIn(0, stops.lastIndex)]

    LaunchedEffect(requestedIndex, visible) {
        if (visible) {
            onStepChanged(requestedStop)
            displayedIndex = requestedIndex
        }
    }

    val density = LocalDensity.current
    val cutoutPaddingPx = with(density) { 8.dp.toPx() }
    val cardMarginPx = with(density) { 16.dp.toPx() }
    val cardGapPx = with(density) { 14.dp.toPx() }
    val cornerRadiusPx = with(density) { 14.dp.toPx() }

    val pulseTransition = rememberInfiniteTransition(label = "spotlight_pulse")
    val pulseProgress by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_progress"
    )

    var tooltipHeightPx by remember { mutableIntStateOf(0) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                // Consume background taps so users interact only with the tour controls
                detectTapGestures { }
            }
    ) {
        val screenWidthPx = constraints.maxWidth.toFloat()
        val screenHeightPx = constraints.maxHeight.toFloat()

        val rawTarget = registry.get(currentStop.targetId)
        val desiredRect = if (rawTarget != null) {
            if (currentStop.isCircular) {
                val diameter = maxOf(rawTarget.width, rawTarget.height) + cutoutPaddingPx * 2f
                val cx = rawTarget.center.x
                val cy = rawTarget.center.y
                Rect(
                    left = cx - diameter / 2f,
                    top = cy - diameter / 2f,
                    right = cx + diameter / 2f,
                    bottom = cy + diameter / 2f
                )
            } else {
                Rect(
                    left = (rawTarget.left - cutoutPaddingPx).coerceAtLeast(4f),
                    top = (rawTarget.top - cutoutPaddingPx).coerceAtLeast(4f),
                    right = (rawTarget.right + cutoutPaddingPx).coerceAtMost(screenWidthPx - 4f),
                    bottom = (rawTarget.bottom + cutoutPaddingPx).coerceAtMost(screenHeightPx - 4f)
                )
            }
        } else {
            // Centered fallback rect while a target finishes laying out
            val w = screenWidthPx * 0.5f
            val h = screenHeightPx * 0.1f
            Rect(
                left = (screenWidthPx - w) / 2f,
                top = (screenHeightPx - h) / 2f,
                right = (screenWidthPx + w) / 2f,
                bottom = (screenHeightPx + h) / 2f
            )
        }

        val animatedRect by animateRectAsState(
            targetValue = desiredRect,
            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
            label = "spotlight_cutout_rect"
        )

        // Dimmed scrim with clear cutout + animated AquaPrimary border/pulse
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        ) {
            drawRect(color = Color.Black.copy(alpha = 0.72f))

            val radius = if (currentStop.isCircular) {
                CornerRadius(animatedRect.width / 2f, animatedRect.height / 2f)
            } else {
                CornerRadius(cornerRadiusPx, cornerRadiusPx)
            }

            drawRoundRect(
                color = Color.Transparent,
                topLeft = Offset(animatedRect.left, animatedRect.top),
                size = Size(animatedRect.width, animatedRect.height),
                cornerRadius = radius,
                blendMode = BlendMode.Clear
            )

            // Outer subtle pulse ring
            val pulseExpand = pulseProgress * with(density) { 6.dp.toPx() }
            val pulseAlpha = 0.55f - pulseProgress * 0.35f
            val pulseRadius = if (currentStop.isCircular) {
                CornerRadius((animatedRect.width + pulseExpand * 2f) / 2f, (animatedRect.height + pulseExpand * 2f) / 2f)
            } else {
                CornerRadius(cornerRadiusPx + pulseExpand, cornerRadiusPx + pulseExpand)
            }
            drawRoundRect(
                color = AquaPrimary.copy(alpha = pulseAlpha),
                topLeft = Offset(animatedRect.left - pulseExpand, animatedRect.top - pulseExpand),
                size = Size(animatedRect.width + pulseExpand * 2f, animatedRect.height + pulseExpand * 2f),
                cornerRadius = pulseRadius,
                style = Stroke(width = with(density) { 2.dp.toPx() })
            )

            // Crisp AquaPrimary border around cutout
            drawRoundRect(
                color = AquaPrimary,
                topLeft = Offset(animatedRect.left, animatedRect.top),
                size = Size(animatedRect.width, animatedRect.height),
                cornerRadius = radius,
                style = Stroke(width = with(density) { 2.dp.toPx() })
            )
        }

        // Auto-position tooltip card above or below the active cutout
        val spaceBelow = screenHeightPx - animatedRect.bottom
        val spaceAbove = animatedRect.top
        val placeBelow = spaceBelow >= (tooltipHeightPx + cardGapPx + cardMarginPx) || spaceBelow >= spaceAbove

        val rawTopPx = if (placeBelow) {
            animatedRect.bottom + cardGapPx
        } else {
            animatedRect.top - tooltipHeightPx - cardGapPx
        }
        val minTopPx = cardMarginPx + with(density) { 40.dp.toPx() }
        val maxTopPx = (screenHeightPx - tooltipHeightPx - cardMarginPx - with(density) { 24.dp.toPx() })
            .coerceAtLeast(minTopPx)
        val clampedTopPx = rawTopPx.coerceIn(minTopPx, maxTopPx)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Card(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp)
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .offset { IntOffset(x = 0, y = clampedTopPx.roundToInt()) }
                    .onSizeChanged { size -> tooltipHeightPx = size.height },
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = OceanSlate),
                border = BorderStroke(1.5.dp, AquaPrimary.copy(alpha = 0.7f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = currentStop.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${displayedIndex + 1} of ${stops.size}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = AquaPrimary
                        )
                    }

                    Text(
                        text = currentStop.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onFinishOrSkip) {
                            Text(
                                text = "Skip Tour",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (displayedIndex > 0) {
                                OutlinedButton(
                                    onClick = {
                                        requestedIndex = (requestedIndex - 1).coerceAtLeast(0)
                                    }
                                ) {
                                    Text("Back")
                                }
                            }
                            Button(
                                onClick = {
                                    if (requestedIndex < stops.lastIndex) {
                                        requestedIndex += 1
                                    } else {
                                        onFinishOrSkip()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AquaPrimary,
                                    contentColor = OnAquaPrimary
                                )
                            ) {
                                Text(
                                    text = if (displayedIndex == stops.lastIndex) "Done" else "Next",
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
