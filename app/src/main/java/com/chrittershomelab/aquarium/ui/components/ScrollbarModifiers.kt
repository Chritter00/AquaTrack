package com.chrittershomelab.aquarium.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

private val SCROLLBAR_AUTO_HIDE_DELAY = 1250.milliseconds
private const val SCROLLBAR_FADE_IN_MS = 120
private const val SCROLLBAR_FADE_OUT_MS = 400
private const val INDEX_BASED_FALLBACK_THRESHOLD = 200
private val ScrollDownPillShape = RoundedCornerShape(999.dp)

/**
 * Tracks scrollbar opacity with a brief initial pulse and auto-hide after
 * inactivity unless [alwaysVisible] is true.
 */
@Composable
private fun rememberScrollbarAlpha(
    isScrollInProgress: Boolean,
    canScroll: Boolean,
    alwaysVisible: Boolean
): Float {
    var isVisible by remember { mutableStateOf(alwaysVisible) }
    var hasPulsed by remember { mutableStateOf(false) }

    LaunchedEffect(alwaysVisible, canScroll, isScrollInProgress) {
        if (alwaysVisible) {
            isVisible = true
            return@LaunchedEffect
        }
        if (!canScroll) {
            isVisible = false
            return@LaunchedEffect
        }
        if (isScrollInProgress) {
            hasPulsed = true
            isVisible = true
        } else if (!hasPulsed) {
            hasPulsed = true
            isVisible = true
            delay(SCROLLBAR_AUTO_HIDE_DELAY)
            isVisible = false
        } else {
            delay(SCROLLBAR_AUTO_HIDE_DELAY)
            isVisible = false
        }
    }

    val targetAlpha = if (alwaysVisible || (canScroll && isVisible)) 1f else 0f
    val alpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(
            durationMillis = if (targetAlpha > 0f) SCROLLBAR_FADE_IN_MS else SCROLLBAR_FADE_OUT_MS
        ),
        label = "AquaScrollbarAlpha"
    )
    return alpha
}

/**
 * Draws a rounded vertical scrollbar along the right edge of a vertically
 * scrollable container backed by a [ScrollState].
 *
 * The track and thumb are only rendered when the content overflows. By default,
 * the scrollbar pulses briefly on first appearance, stays visible while
 * scrolling, and fades out after 1.25 seconds of inactivity unless
 * [alwaysVisible] is true.
 */
@Composable
fun Modifier.aquaVerticalScrollbar(
    scrollState: ScrollState,
    thumbColor: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
    trackColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f),
    width: Dp = 4.dp,
    minThumbHeight: Dp = 36.dp,
    endPadding: Dp = 4.dp,
    topInset: Dp = 8.dp,
    bottomInset: Dp = 8.dp,
    alwaysVisible: Boolean = false
): Modifier {
    val canScroll by remember(scrollState) {
        derivedStateOf { scrollState.maxValue > 0 }
    }
    val alpha = rememberScrollbarAlpha(
        isScrollInProgress = scrollState.isScrollInProgress,
        canScroll = canScroll,
        alwaysVisible = alwaysVisible
    )

    return drawWithContent {
        drawContent()

        if (alpha <= 0.001f) return@drawWithContent
        val maxScroll = scrollState.maxValue.toFloat()
        if (maxScroll <= 0f || size.height <= 0f) return@drawWithContent

        val topPx = topInset.toPx()
        val bottomPx = bottomInset.toPx()
        val trackHeight = (size.height - topPx - bottomPx).coerceAtLeast(1f)
        val trackWidth = width.toPx()
        val x = (size.width - endPadding.toPx() - trackWidth).coerceAtLeast(0f)
        val cornerRadius = CornerRadius(trackWidth / 2f, trackWidth / 2f)

        val totalContentHeight = size.height + maxScroll
        val rawThumbHeight = (size.height / totalContentHeight) * trackHeight
        val minThumbPx = minThumbHeight.toPx().coerceAtMost(trackHeight)
        val thumbHeight = rawThumbHeight.coerceIn(minThumbPx, trackHeight)
        val scrollFraction = (scrollState.value.toFloat() / maxScroll).coerceIn(0f, 1f)
        val thumbTop = topPx + scrollFraction * (trackHeight - thumbHeight)

        drawRoundRect(
            color = trackColor.copy(alpha = trackColor.alpha * alpha),
            topLeft = Offset(x = x, y = topPx),
            size = Size(width = trackWidth, height = trackHeight),
            cornerRadius = cornerRadius
        )
        drawRoundRect(
            color = thumbColor.copy(alpha = thumbColor.alpha * alpha),
            topLeft = Offset(x = x, y = thumbTop),
            size = Size(width = trackWidth, height = thumbHeight),
            cornerRadius = cornerRadius
        )
    }
}

/**
 * Draws a rounded vertical scrollbar along the right edge of a [LazyColumn]
 * backed by a [LazyListState].
 *
 * For standard variable-height lists, item heights are cached as they scroll
 * into view and combined with the running average of all measured items so the
 * thumb size and position do not swing abruptly. The thumb proportion is also
 * damped with a spring animation.
 *
 * For very large lists ([useIndexBasedProgress] = true or more than 200 items),
 * an index-based scroll fraction is used so the thumb stays rock-steady.
 *
 * By default, the scrollbar pulses briefly on first appearance, stays visible
 * while scrolling, and fades out after 1.25 seconds of inactivity unless
 * [alwaysVisible] is true.
 */
@Composable
fun Modifier.aquaVerticalScrollbar(
    listState: LazyListState,
    thumbColor: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
    trackColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f),
    width: Dp = 4.dp,
    minThumbHeight: Dp = 36.dp,
    endPadding: Dp = 4.dp,
    topInset: Dp = 8.dp,
    bottomInset: Dp = 8.dp,
    alwaysVisible: Boolean = false,
    useIndexBasedProgress: Boolean = false
): Modifier {
    val canScroll by remember(listState) {
        derivedStateOf { listState.canScrollForward || listState.canScrollBackward }
    }
    val alpha = rememberScrollbarAlpha(
        isScrollInProgress = listState.isScrollInProgress,
        canScroll = canScroll,
        alwaysVisible = alwaysVisible
    )

    // Cache measured item heights by index so variable-height cards don't cause
    // the estimated total height or thumb size to swing as items enter/exit view.
    val itemHeights = remember(listState) { mutableStateMapOf<Int, Int>() }

    LaunchedEffect(listState, useIndexBasedProgress) {
        if (useIndexBasedProgress) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            info.totalItemsCount to info.visibleItemsInfo.map { it.index to it.size }
        }.collect { (totalItems, visibleSizes) ->
            if (totalItems > INDEX_BASED_FALLBACK_THRESHOLD) {
                if (itemHeights.isNotEmpty()) itemHeights.clear()
                return@collect
            }
            if (itemHeights.isNotEmpty()) {
                val staleKeys = itemHeights.keys.filter { it >= totalItems }
                staleKeys.forEach { itemHeights.remove(it) }
            }
            visibleSizes.forEach { (index, size) ->
                if (index < totalItems && itemHeights[index] != size) {
                    itemHeights[index] = size
                }
            }
        }
    }

    val targetThumbFraction by remember(listState, useIndexBasedProgress) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val visibleItems = layoutInfo.visibleItemsInfo
            if (totalItems == 0 || visibleItems.isEmpty()) return@derivedStateOf 0f

            val isIndexMode = useIndexBasedProgress || totalItems > INDEX_BASED_FALLBACK_THRESHOLD
            if (isIndexMode) {
                (visibleItems.size.toFloat() / totalItems.coerceAtLeast(1)).coerceIn(0f, 1f)
            } else {
                val viewportHeight = layoutInfo.viewportSize.height.toFloat()
                if (viewportHeight <= 0f) return@derivedStateOf 0f

                val spacing = layoutInfo.mainAxisItemSpacing.toFloat()
                val measuredSum = itemHeights.values.sum().toFloat()
                val measuredCount = itemHeights.size
                val avgHeight = if (measuredCount > 0) {
                    measuredSum / measuredCount
                } else {
                    visibleItems.sumOf { it.size }.toFloat() / visibleItems.size
                }
                val unmeasuredCount = (totalItems - measuredCount).coerceAtLeast(0)
                val contentPaddingPx =
                    (layoutInfo.beforeContentPadding + layoutInfo.afterContentPadding).toFloat()
                val totalGapsPx = spacing * (totalItems - 1).coerceAtLeast(0)
                val estimatedTotalHeight = (
                    measuredSum +
                        (unmeasuredCount * avgHeight) +
                        totalGapsPx +
                        contentPaddingPx
                    ).coerceAtLeast(viewportHeight + 1f)

                (viewportHeight / estimatedTotalHeight).coerceIn(0f, 1f)
            }
        }
    }

    val animatedThumbFraction by animateFloatAsState(
        targetValue = targetThumbFraction,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "AquaScrollbarThumbFraction"
    )

    return drawWithContent {
        drawContent()

        if (alpha <= 0.001f) return@drawWithContent
        val layoutInfo = listState.layoutInfo
        val totalItems = layoutInfo.totalItemsCount
        val visibleItems = layoutInfo.visibleItemsInfo
        if (totalItems == 0 || visibleItems.isEmpty() || size.height <= 0f) return@drawWithContent
        if (!listState.canScrollForward && !listState.canScrollBackward) return@drawWithContent

        val topPx = topInset.toPx()
        val bottomPx = bottomInset.toPx()
        val trackHeight = (size.height - topPx - bottomPx).coerceAtLeast(1f)
        val trackWidth = width.toPx()
        val x = (size.width - endPadding.toPx() - trackWidth).coerceAtLeast(0f)
        val cornerRadius = CornerRadius(trackWidth / 2f, trackWidth / 2f)
        val minThumbPx = minThumbHeight.toPx().coerceAtMost(trackHeight)

        val isIndexMode = useIndexBasedProgress || totalItems > INDEX_BASED_FALLBACK_THRESHOLD
        val progress = when {
            !listState.canScrollBackward -> 0f
            !listState.canScrollForward -> 1f
            isIndexMode -> {
                val visibleCount = visibleItems.size.coerceAtLeast(1)
                val scrollableItems = (totalItems - visibleCount).coerceAtLeast(1)
                (listState.firstVisibleItemIndex.toFloat() / scrollableItems).coerceIn(0f, 1f)
            }
            else -> {
                val viewportHeight = layoutInfo.viewportSize.height.toFloat().coerceAtLeast(size.height)
                val spacing = layoutInfo.mainAxisItemSpacing.toFloat()
                val measuredSum = itemHeights.values.sum().toFloat()
                val measuredCount = itemHeights.size
                val avgHeight = if (measuredCount > 0) {
                    measuredSum / measuredCount
                } else {
                    visibleItems.sumOf { it.size }.toFloat() / visibleItems.size
                }
                val unmeasuredCount = (totalItems - measuredCount).coerceAtLeast(0)
                val contentPaddingPx =
                    (layoutInfo.beforeContentPadding + layoutInfo.afterContentPadding).toFloat()
                val totalGapsPx = spacing * (totalItems - 1).coerceAtLeast(0)
                val estimatedTotalHeight = (
                    measuredSum +
                        (unmeasuredCount * avgHeight) +
                        totalGapsPx +
                        contentPaddingPx
                    ).coerceAtLeast(viewportHeight + 1f)

                val firstVisible = visibleItems.first()
                var offsetBeforeFirst = 0f
                for (index in 0 until firstVisible.index) {
                    val itemHeight = itemHeights[index]?.toFloat() ?: avgHeight
                    offsetBeforeFirst += itemHeight + spacing
                }
                val scrollOffset = layoutInfo.beforeContentPadding +
                    offsetBeforeFirst - firstVisible.offset
                val maxScrollOffset = (estimatedTotalHeight - viewportHeight).coerceAtLeast(1f)
                (scrollOffset / maxScrollOffset).coerceIn(0f, 1f)
            }
        }

        val rawThumbHeight = if (isIndexMode) {
            (visibleItems.size.toFloat() / totalItems.coerceAtLeast(1)) * trackHeight
        } else {
            animatedThumbFraction * trackHeight
        }
        val thumbHeight = rawThumbHeight.coerceIn(minThumbPx, trackHeight)
        val thumbTop = topPx + progress * (trackHeight - thumbHeight)

        drawRoundRect(
            color = trackColor.copy(alpha = trackColor.alpha * alpha),
            topLeft = Offset(x = x, y = topPx),
            size = Size(width = trackWidth, height = trackHeight),
            cornerRadius = cornerRadius
        )
        drawRoundRect(
            color = thumbColor.copy(alpha = thumbColor.alpha * alpha),
            topLeft = Offset(x = x, y = thumbTop),
            size = Size(width = trackWidth, height = thumbHeight),
            cornerRadius = cornerRadius
        )
    }
}

/**
 * Soft vertical fade gradient scrim anchored to the bottom edge of a scrollable
 * container while more content exists below the fold.
 */
@Composable
fun BoxScope.AquaBottomScrollScrim(
    visible: Boolean,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(220)),
        exit = fadeOut(animationSpec = tween(220)),
        modifier = modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(bottom = bottomPadding)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            backgroundColor.copy(alpha = 0.90f)
                        )
                    )
                )
        )
    }
}

/**
 * Floating down-chevron pill anchored to the bottom center of a scrollable
 * container (using [BoxScope.align]) that cues the user to scroll when more
 * content exists below the fold.
 *
 * Shows while the list is at the very top and can scroll forward, fades out
 * smoothly as soon as scrolling begins (and reappears if scrolled back to the
 * top), and smoothly scrolls to the next off-screen item when tapped.
 */
@Composable
fun BoxScope.AquaScrollDownIndicator(
    listState: LazyListState,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
    contentDescription: String = "Scroll down to more cards"
) {
    val scope = rememberCoroutineScope()
    val bottomPaddingPx = with(LocalDensity.current) { bottomPadding.roundToPx() }
    val showScrollDownHint by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 &&
                listState.firstVisibleItemScrollOffset == 0 &&
                listState.canScrollForward
        }
    }

    AquaScrollDownPill(
        visible = showScrollDownHint,
        bottomPadding = bottomPadding,
        contentDescription = contentDescription,
        modifier = modifier,
        onClick = {
            scope.launch {
                val layoutInfo = listState.layoutInfo
                val total = layoutInfo.totalItemsCount
                if (total > 1) {
                    val visibleBottom = layoutInfo.viewportEndOffset - bottomPaddingPx
                    val nextIndex = layoutInfo.visibleItemsInfo
                        .firstOrNull { it.offset + it.size > visibleBottom }
                        ?.index
                        ?: (layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 1)
                    listState.animateScrollToItem(nextIndex.coerceIn(1, total - 1))
                }
            }
        }
    )
}

/**
 * Floating down-chevron pill anchored to the bottom center of a scrollable
 * container backed by a [ScrollState] (using [BoxScope.align]).
 *
 * Matches the [LazyListState] overload: shows while scrolled to the very top
 * and more content exists below, fades out smoothly as soon as scrolling begins
 * (and reappears if scrolled back to the top), and smoothly scrolls down by
 * roughly 75% of the viewport when tapped.
 */
@Composable
fun BoxScope.AquaScrollDownIndicator(
    scrollState: ScrollState,
    bottomPadding: Dp = 0.dp,
    modifier: Modifier = Modifier,
    contentDescription: String = "Scroll down to more content"
) {
    val scope = rememberCoroutineScope()
    val fallbackStepPx = with(LocalDensity.current) { 280.dp.roundToPx() }
    val showScrollDownHint by remember(scrollState) {
        derivedStateOf {
            scrollState.value == 0 && scrollState.canScrollForward
        }
    }

    AquaScrollDownPill(
        visible = showScrollDownHint,
        bottomPadding = bottomPadding,
        contentDescription = contentDescription,
        modifier = modifier,
        onClick = {
            scope.launch {
                val stepPx = if (scrollState.viewportSize > 0) {
                    (scrollState.viewportSize * 0.75f).roundToInt()
                } else {
                    fallbackStepPx
                }
                val target = (scrollState.value + stepPx).coerceAtMost(scrollState.maxValue)
                scrollState.animateScrollTo(target)
            }
        }
    )
}

@Composable
private fun BoxScope.AquaScrollDownPill(
    visible: Boolean,
    bottomPadding: Dp,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(250)),
        exit = fadeOut(animationSpec = tween(180)),
        modifier = modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = bottomPadding + 2.dp)
    ) {
        Surface(
            onClick = onClick,
            shape = ScrollDownPillShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            shadowElevation = 4.dp,
            modifier = Modifier.semantics {
                this.contentDescription = contentDescription
            }
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
