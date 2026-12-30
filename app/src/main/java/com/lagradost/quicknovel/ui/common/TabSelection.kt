package com.lagradost.quicknovel.ui.common

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream4.compose.LocalGlassStyle
import com.lagradost.cloudstream4.compose.liquidGlass
import com.lagradost.cloudstream4.theme.CloudStreamPreviewTheme
import com.lagradost.quicknovel.R
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun HorizontalTab(
    pagerState: PagerState,
    names: PersistentList<Int>,
    containerColor: Color,
    edgePadding: Dp = 0.dp,
    counts: PersistentList<Int>? = null,
) {
    val resolvedNames = names.mapIndexed { index, row ->
        val count = counts?.getOrNull(index)
        val baseLabel = stringResource(row)
        if (count != null) "$baseLabel ($count)" else baseLabel
    }.let { kotlinx.collections.immutable.persistentListOf(*it.toTypedArray()) }

    HorizontalTextTab(
        pagerState = pagerState,
        labels = resolvedNames,
        containerColor = containerColor,
        edgePadding = edgePadding,
    )
}

@Composable
fun HorizontalTextTab(
    pagerState: PagerState,
    labels: PersistentList<String>,
    containerColor: Color,
    edgePadding: Dp = 0.dp,
) {
    if (labels.isEmpty()) return

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scrollState = rememberScrollState()
    val glassStyle = LocalGlassStyle.current

    val activeColor = if (glassStyle.navSelectedColor != Color.Unspecified) {
        glassStyle.navSelectedColor
    } else {
        MaterialTheme.colorScheme.primary
    }
    val tabShape = CircleShape
    val glassAlpha = if (containerColor == Color.Transparent || glassStyle.hasWallpaper) {
        (glassStyle.containerAlpha * 0.32f).coerceIn(0.14f, 0.36f)
    } else {
        (glassStyle.containerAlpha * 0.58f).coerceIn(0.30f, 0.64f)
    }

    // Track each tab's rendered (leftPx, widthPx) relative to the fixed-order Row
    val tabBounds = remember(labels.size) { mutableStateMapOf<Int, Pair<Float, Float>>() }
    var isDragging by remember { mutableStateOf(false) }
    var dragXInRow by remember { mutableFloatStateOf(0f) }
    var dragTargetIndex by remember { mutableIntStateOf(pagerState.currentPage.coerceIn(0, labels.lastIndex)) }
    var lastHapticIndex by remember { mutableIntStateOf(pagerState.currentPage.coerceIn(0, labels.lastIndex)) }
    var rowWidthPx by remember { mutableFloatStateOf(0f) }
    var viewportWidthPx by remember { mutableFloatStateOf(0f) }

    val currentPage = pagerState.currentPage.coerceIn(0, labels.lastIndex)
    val rawPageFraction = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
        .coerceIn(0f, labels.lastIndex.toFloat())

    // Helper: pick the tab whose center is closest to an X position inside the scrollable Row
    fun closestTabIndex(xInRow: Float): Int {
        if (tabBounds.isEmpty()) return currentPage
        var bestIdx = currentPage
        var bestDist = Float.MAX_VALUE
        for ((idx, bounds) in tabBounds) {
            if (idx !in labels.indices) continue
            val center = bounds.first + bounds.second * 0.5f
            val dist = abs(xInRow - center)
            if (dist < bestDist) {
                bestDist = dist
                bestIdx = idx
            }
        }
        return bestIdx.coerceIn(0, labels.lastIndex)
    }

    // Compute target pill X and width (follows pager smoothly, or snaps/slides across tabs while dragging)
    val floorIdx = rawPageFraction.toInt().coerceIn(0, labels.lastIndex)
    val ceilIdx = (floorIdx + 1).coerceIn(0, labels.lastIndex)
    val interp = (rawPageFraction - floorIdx).coerceIn(0f, 1f)

    val activeBounds = tabBounds[dragTargetIndex]
    val floorBounds = tabBounds[floorIdx]
    val ceilBounds = tabBounds[ceilIdx] ?: floorBounds

    val targetPillLeftPx = if (isDragging && activeBounds != null) {
        val halfW = activeBounds.second * 0.5f
        val minX = tabBounds[0]?.first ?: 0f
        val lastBounds = tabBounds[labels.lastIndex]
        val maxX = if (lastBounds != null) (lastBounds.first + lastBounds.second - activeBounds.second) else minX
        (dragXInRow - halfW).coerceIn(minX, maxX.coerceAtLeast(minX))
    } else if (floorBounds != null && ceilBounds != null) {
        floorBounds.first + (ceilBounds.first - floorBounds.first) * interp
    } else {
        0f
    }

    val targetPillWidthPx = if (isDragging && activeBounds != null) {
        activeBounds.second
    } else if (floorBounds != null && ceilBounds != null) {
        floorBounds.second + (ceilBounds.second - floorBounds.second) * interp
    } else {
        0f
    }

    val pillSpring = if (isDragging || glassStyle.performanceMode) {
        spring<Float>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessHigh,
        )
    } else {
        spring<Float>(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessMediumLow,
        )
    }
    val animatedLeftPx by animateFloatAsState(
        targetValue = targetPillLeftPx,
        animationSpec = pillSpring,
        label = "CategoryTabPillLeft",
    )
    val animatedWidthPx by animateFloatAsState(
        targetValue = targetPillWidthPx,
        animationSpec = pillSpring,
        label = "CategoryTabPillWidth",
    )

    // Keep the active/dragged tab smoothly visible inside the viewport
    val scrollFocusIndex = if (isDragging) dragTargetIndex else currentPage
    LaunchedEffect(scrollFocusIndex, tabBounds[scrollFocusIndex], viewportWidthPx) {
        val bounds = tabBounds[scrollFocusIndex] ?: return@LaunchedEffect
        if (viewportWidthPx <= 0f) return@LaunchedEffect
        val tabCenter = bounds.first + bounds.second * 0.5f
        val desiredScroll = (tabCenter - viewportWidthPx * 0.5f)
            .coerceIn(0f, scrollState.maxValue.toFloat())
            .roundToInt()
        if (abs(scrollState.value - desiredScroll) > 6) {
            scrollState.animateScrollTo(desiredScroll)
        }
    }

    val visualSelectedFraction = if (isDragging) dragTargetIndex.toFloat() else rawPageFraction

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .liquidGlass(
                shape = tabShape,
                containerAlpha = glassAlpha,
                borderAlpha = maxOf(glassStyle.borderAlpha, 0.14f),
            )
    ) {
        val minTabWidth = ((maxWidth - edgePadding * 2.0f) / labels.size).coerceAtLeast(80.dp)
        val innerPadPx = with(density) { (if (edgePadding > 0.dp) edgePadding else 6.dp).toPx() }
        viewportWidthPx = with(density) { maxWidth.toPx() }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(tabShape)
                // Direct horizontal slide gesture matching the bottom navigation bar
                // (never reorders or swaps tab positions — only slides the selection pill)
                .pointerInput(labels.size, glassStyle.tactileResponse) {
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            val xInRow = (startOffset.x + scrollState.value).coerceIn(
                                innerPadPx,
                                (rowWidthPx - innerPadPx).coerceAtLeast(innerPadPx),
                            )
                            dragXInRow = xInRow
                            isDragging = true
                            val nextIdx = closestTabIndex(xInRow)
                            dragTargetIndex = nextIdx
                            if (nextIdx != lastHapticIndex) {
                                lastHapticIndex = nextIdx
                                if (glassStyle.tactileResponse) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val xInRow = (dragXInRow + dragAmount).coerceIn(
                                innerPadPx,
                                (rowWidthPx - innerPadPx).coerceAtLeast(innerPadPx),
                            )
                            dragXInRow = xInRow
                            val nextIdx = closestTabIndex(xInRow)
                            dragTargetIndex = nextIdx
                            if (nextIdx != lastHapticIndex) {
                                lastHapticIndex = nextIdx
                                if (glassStyle.tactileResponse) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                            // Gently auto-scroll strip if finger drags close to edges
                            val edgeThreshold = 42f
                            val visibleX = xInRow - scrollState.value
                            if (visibleX > viewportWidthPx - edgeThreshold && scrollState.value < scrollState.maxValue) {
                                scope.launch {
                                    scrollState.scrollTo(
                                        (scrollState.value + (visibleX - (viewportWidthPx - edgeThreshold)) * 0.45f)
                                            .roundToInt()
                                            .coerceIn(0, scrollState.maxValue)
                                    )
                                }
                            } else if (visibleX < edgeThreshold && scrollState.value > 0) {
                                scope.launch {
                                    scrollState.scrollTo(
                                        (scrollState.value - (edgeThreshold - visibleX) * 0.45f)
                                            .roundToInt()
                                            .coerceIn(0, scrollState.maxValue)
                                    )
                                }
                            }
                        },
                        onDragEnd = {
                            val target = dragTargetIndex.coerceIn(0, labels.lastIndex)
                            isDragging = false
                            lastHapticIndex = target
                            scope.launch {
                                pagerState.animateScrollToPage(target)
                            }
                        },
                        onDragCancel = {
                            isDragging = false
                        },
                    )
                }
                .horizontalScroll(scrollState)
                .onGloballyPositioned { coords ->
                    rowWidthPx = coords.size.width.toFloat()
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            if (animatedWidthPx > 1f) {
                val dragLift by animateFloatAsState(
                    targetValue = if (isDragging && !glassStyle.performanceMode) 1.04f else 1f,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                    label = "CategoryTabPillLift",
                )
                val pillFillBrush = remember(activeColor, isDragging) {
                    Brush.verticalGradient(
                        colors = listOf(
                            activeColor.copy(alpha = if (isDragging) 0.40f else 0.26f),
                            activeColor.copy(alpha = if (isDragging) 0.18f else 0.11f),
                        )
                    )
                }
                val pillBorderBrush = remember(activeColor, isDragging) {
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isDragging) 0.42f else 0.28f),
                            activeColor.copy(alpha = if (isDragging) 0.74f else 0.52f),
                            activeColor.copy(alpha = 0.22f),
                        )
                    )
                }
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = animatedLeftPx.roundToInt(),
                                y = 0,
                            )
                        }
                        .width(with(density) { animatedWidthPx.toDp() })
                        .height(34.dp)
                        .padding(horizontal = 2.dp)
                        .graphicsLayer {
                            scaleX = dragLift
                            scaleY = dragLift
                        }
                        .clip(CircleShape)
                        .background(pillFillBrush)
                        .border(
                            width = 1.dp,
                            brush = pillBorderBrush,
                            shape = CircleShape,
                        )
                )
            }

            Row(
                modifier = Modifier.padding(horizontal = if (edgePadding > 0.dp) edgePadding else 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                labels.forEachIndexed { index, tabLabel ->
                    val proximity = (1f - abs(visualSelectedFraction - index)).coerceIn(0f, 1f)
                    val labelColor = lerp(
                        MaterialTheme.colorScheme.onSurfaceVariant,
                        MaterialTheme.colorScheme.onBackground,
                        proximity,
                    )
                    val interactionSource = remember { MutableInteractionSource() }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(44.dp)
                            .widthIn(min = minTabWidth)
                            .clip(CircleShape)
                            .onGloballyPositioned { coords ->
                                val posX = coords.positionInParent().x + innerPadPx
                                val w = coords.size.width.toFloat()
                                val prev = tabBounds[index]
                                if (prev == null || abs(prev.first - posX) > 0.5f || abs(prev.second - w) > 0.5f) {
                                    tabBounds[index] = posX to w
                                }
                            }
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                            ) {
                                if (glassStyle.tactileResponse) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                lastHapticIndex = index
                                scope.launch {
                                    pagerState.animateScrollToPage(index.coerceIn(0, labels.lastIndex))
                                }
                            }
                            .padding(horizontal = 14.dp),
                    ) {
                        Text(
                            text = tabLabel,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (proximity > 0.5f) FontWeight.SemiBold else FontWeight.Medium,
                            color = labelColor,
                        )
                    }
                }
            }
        }
    }
}

@PreviewLightDark
@Composable
fun Preview() {
    CloudStreamPreviewTheme {
        val list = persistentListOf(
            R.string.downloaded,
            R.string.type_reading,
            R.string.type_dropped,
            R.string.type_completed,
            R.string.type_completed,
            R.string.type_completed,
            R.string.type_completed,
            R.string.type_completed,
            R.string.type_completed,
            R.string.type_completed,
            R.string.type_completed,
            R.string.type_completed
        )
        val pager = rememberPagerState() { list.size }
        HorizontalTab(pager, list, Color.Transparent)
    }
}