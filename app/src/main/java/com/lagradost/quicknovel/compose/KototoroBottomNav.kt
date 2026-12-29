package com.lagradost.quicknovel.compose

import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lagradost.cloudstream4.compose.ExperimentalCrystalGlass
import com.lagradost.cloudstream4.compose.LocalGlassStyle
import com.lagradost.cloudstream4.compose.glassPressScale
import com.lagradost.cloudstream4.compose.liquidGlass
import com.lagradost.cloudstream4.rememberAppSettings
import com.lagradost.quicknovel.R
import com.mihon.presentation.settings.collectAsState
import kotlin.math.abs
import kotlin.math.roundToInt

data class KototoroNavItem(
    val destinationId: Int,
    val labelRes: Int,
    val iconRes: Int,
)

val KototoroNavDestinations: List<KototoroNavItem> = listOf(
    KototoroNavItem(
        destinationId = R.id.navigation_download,
        labelRes = R.string.title_download,
        iconRes = R.drawable.ic_baseline_collections_bookmark_24,
    ),
    KototoroNavItem(
        destinationId = R.id.navigation_search,
        labelRes = R.string.title_search,
        iconRes = R.drawable.search_icon,
    ),
    KototoroNavItem(
        destinationId = R.id.navigation_history,
        labelRes = R.string.title_history,
        iconRes = R.drawable.ic_baseline_history_24,
    ),
    KototoroNavItem(
        destinationId = R.id.navigation_updates,
        labelRes = R.string.title_updates,
        iconRes = R.drawable.notifications_active_24px,
    ),
    KototoroNavItem(
        destinationId = R.id.navigation_settings,
        labelRes = R.string.title_settings,
        iconRes = R.drawable.ic_outline_settings_24,
    ),
)

internal fun kototoroNavSelectedSlot(destinationId: Int?): Int {
    if (destinationId == null) return -1
    val direct = KototoroNavDestinations.indexOfFirst { it.destinationId == destinationId }
    if (direct >= 0) return direct
    return when (destinationId) {
        R.id.navigation_homepage,
        R.id.navigation_mainpage -> 1
        else -> -1
    }
}

internal fun kototoroNavFractionForOffset(
    offsetX: Float,
    totalWidthPx: Float,
    tabCount: Int,
): Float {
    if (tabCount <= 1 || totalWidthPx <= 0f) return 0f
    val slotWidth = totalWidthPx / tabCount.toFloat()
    val rawSlot = (offsetX / slotWidth) - 0.5f
    return rawSlot.coerceIn(0f, (tabCount - 1).toFloat())
}

internal fun kototoroNavSlotIndexForOffset(
    offsetX: Float,
    totalWidthPx: Float,
    tabCount: Int,
): Int {
    if (tabCount <= 1 || totalWidthPx <= 0f) return 0
    return kototoroNavFractionForOffset(offsetX, totalWidthPx, tabCount)
        .roundToInt()
        .coerceIn(0, tabCount - 1)
}

@Composable
fun KototoroBottomNav(
    activeDestinationId: Int?,
    onSelectDestination: (Int) -> Unit,
    modifier: Modifier = Modifier,
    unreadUpdatesCount: Int = 0,
    backdropLayer: GraphicsLayer? = null,
    backdropRootInWindow: Offset = Offset.Zero,
) {
    val glassStyle = LocalGlassStyle.current
    if (ExperimentalCrystalGlass.ENABLED && glassStyle.navBarStyle != "classic") {
        NeoQnCrystalBottomNav(
            activeDestinationId = activeDestinationId,
            onSelectDestination = onSelectDestination,
            modifier = modifier,
            unreadUpdatesCount = unreadUpdatesCount,
            backdropLayer = backdropLayer,
            backdropRootInWindow = backdropRootInWindow,
        )
    } else {
        KototoroBottomNavLegacy(
            activeDestinationId = activeDestinationId,
            onSelectDestination = onSelectDestination,
            modifier = modifier,
            unreadUpdatesCount = unreadUpdatesCount,
            backdropLayer = backdropLayer,
            backdropRootInWindow = backdropRootInWindow,
        )
    }
}

/**
 * Pure-GPU NeoQN-structured crystal bottom navigation bar:
 * - Zero software `View.draw(Canvas)`, zero `ViewTreeObserver` polling, zero CPU blur loops.
 * - Directly draws the live GPU [GraphicsLayer] recorded from the underlying root content Box
 *   and applies a cached HWUI `RenderEffect` blur + vibrancy matrix on API 31+.
 * - Supports all 4 `navBarStyle` modes (`"pill"`, `"lens"`, `"combined"`, `"classic"`).
 * - Displays the bold rounded-square squircle lens (64x58dp, 17dp radius) ONLY while actively
 *   dragging, with single-pass AGSL `uContents` refraction on API 33+.
 */
@Composable
private fun NeoQnCrystalBottomNav(
    activeDestinationId: Int?,
    onSelectDestination: (Int) -> Unit,
    modifier: Modifier = Modifier,
    unreadUpdatesCount: Int = 0,
    backdropLayer: GraphicsLayer? = null,
    backdropRootInWindow: Offset = Offset.Zero,
) {
    val settings = rememberAppSettings()
    val glassStyle = LocalGlassStyle.current
    val navbarWidthDp by settings.ui.navbarWidthDp.collectAsState()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    val primaryItems = remember { KototoroNavDestinations.take(4) }
    val settingsItem = remember { KototoroNavDestinations.last() }
    val settledSlot = kototoroNavSelectedSlot(activeDestinationId)
    val isSettingsActive = settledSlot == 4
    val settledMainSlot = if (settledSlot in 0..3) settledSlot else -1

    val activeColor = if (glassStyle.navSelectedColor != Color.Unspecified) {
        glassStyle.navSelectedColor
    } else {
        MaterialTheme.colorScheme.primary
    }
    val activeColorArgb = activeColor.toArgb()
    val isLightSurface = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val activeContentColor = if (activeColor.luminance() > 0.55f) {
        Color(0xFF0A1220)
    } else {
        Color.White
    }
    val inactiveColor = if (isLightSurface) {
        Color(0xFF18181B).copy(alpha = 0.82f)
    } else {
        Color.White.copy(alpha = 0.84f)
    }

    val navBarStyle = glassStyle.navBarStyle
    val isPillOnlyMode = navBarStyle == "pill"
    val isLensOnlyMode = navBarStyle == "lens"
    val useGlassLens = !isPillOnlyMode

    val blurPercent = glassStyle.glassBlurPercent.coerceIn(0, 100)
    // Light wet-glass blur (~2–6dp) paired with 1.55x vibrancy so underlying colors stay vivid & clear
    val blurRadiusDp = if (blurPercent <= 0) 0f else ((blurPercent / 100f) * 4.5f + 1.5f).coerceIn(1.5f, 6.0f)
    val blurRadiusPx = with(density) { blurRadiusDp.dp.toPx() }
    // Transparent wet neutral crystal glass (never a milky/blue smokescreen)
    val liveGlassTintAlpha = if (isLightSurface) 0.10f else 0.045f
    val fallbackDockAlpha = if (glassStyle.hasWallpaper) {
        (glassStyle.containerAlpha * 0.18f).coerceIn(0.08f, 0.22f)
    } else {
        (glassStyle.containerAlpha * 0.24f).coerceIn(0.10f, 0.26f)
    }
    val glassBaseColor = if (isLightSurface) {
        Color(0xFFFFFFFF)
    } else {
        Color(0xFF09090B)
    }

    val hasLiveGpuBackdrop = backdropLayer != null && !glassStyle.performanceMode
    val cachedBackdropEffect: RenderEffect? = remember(blurRadiusPx, glassStyle.performanceMode) {
        if (!glassStyle.performanceMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            LiquidGlassGpu.createBackdropBlurRenderEffect(blurRadiusPx)
        } else {
            null
        }
    }
    val lensEffect = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            LiquidGlassLensRuntimeEffect()
        } else {
            null
        }
    }

    var isHeld by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(settledMainSlot.coerceAtLeast(0).toFloat()) }
    var dragVelocity by remember { mutableFloatStateOf(0f) }
    var lastHapticSlot by remember { mutableIntStateOf(settledMainSlot.coerceAtLeast(0)) }

    // Defensive resets whenever destination changes or bottom nav leaves composition.
    LaunchedEffect(activeDestinationId) {
        isHeld = false
        isDragging = false
        dragVelocity = 0f
    }
    DisposableEffect(Unit) {
        onDispose {
            isHeld = false
            isDragging = false
            dragVelocity = 0f
        }
    }

    var dockRowWindowRect by remember { mutableStateOf(Rect.Zero) }
    var leftPillWindowRect by remember { mutableStateOf(Rect.Zero) }
    var settingsWindowRect by remember { mutableStateOf(Rect.Zero) }

    // Actual pixel bounds of each tab inside the left pill so taps hit-test accurately.
    val tabBoundsLeft = remember { FloatArray(4) }
    val tabBoundsRight = remember { FloatArray(4) }

    val pillSliding = isPillOnlyMode && isDragging
    val collapseExpandingTabs = when {
        isLensOnlyMode -> true
        isPillOnlyMode -> pillSliding
        else -> isDragging
    }
    // Floating squircle lens appears strictly while actively moving — never parked statically at rest.
    val showGlassLens = !isPillOnlyMode && isDragging

    val animatedFraction by animateFloatAsState(
        targetValue = if (isDragging) dragFraction else settledMainSlot.coerceAtLeast(0).toFloat(),
        animationSpec = if (isDragging || glassStyle.performanceMode) {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessHigh,
            )
        } else {
            spring(
                dampingRatio = 0.84f,
                stiffness = 620f,
            )
        },
        label = "NeoQnNavDragFraction",
    )

    val lensProgress by animateFloatAsState(
        targetValue = if (showGlassLens) 1f else 0f,
        animationSpec = spring(
            dampingRatio = if (showGlassLens) 0.78f else 0.88f,
            stiffness = if (showGlassLens) 720f else 640f,
        ),
        label = "KototoroLiquidDropletProgress",
    )

    val pillDragProgress by animateFloatAsState(
        targetValue = if (pillSliding) 1f else 0f,
        animationSpec = spring(
            dampingRatio = if (pillSliding) 0.80f else 0.88f,
            stiffness = if (pillSliding) 680f else 540f,
        ),
        label = "NeoQnSlidingPillProgress",
    )

    val stretchFactor by animateFloatAsState(
        targetValue = if (isDragging && !glassStyle.performanceMode) {
            (abs(dragVelocity) / 30f).coerceIn(0f, 0.11f)
        } else {
            0f
        },
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 480f,
        ),
        label = "KototoroLiquidDropletStretch",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(top = 18.dp, bottom = 10.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val widthModifier = if (navbarWidthDp >= 415) {
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        } else {
            Modifier
                .widthIn(max = navbarWidthDp.dp)
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        }

        // Outer unclipped container so the floating squircle lens can cleanly overhang above/below the 60dp dock.
        Box(
            modifier = widthModifier
                .height(60.dp)
                .onGloballyPositioned { coords ->
                    val pos = coords.positionInWindow()
                    val next = Rect(
                        offset = pos,
                        size = Size(coords.size.width.toFloat(), coords.size.height.toFloat()),
                    )
                    if (next != dockRowWindowRect) dockRowWindowRect = next
                },
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Left floating wet-glass crystal pill containing Library / Search / History / Updates
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .onGloballyPositioned { coords ->
                            val pos = coords.positionInWindow()
                            val next = Rect(
                                offset = pos,
                                size = Size(coords.size.width.toFloat(), coords.size.height.toFloat()),
                            )
                            if (next != leftPillWindowRect) leftPillWindowRect = next
                        }
                        .clip(CircleShape),
                ) {
                    // Pure-GPU blurred backdrop slice drawn strictly inside the clipped pill
                    Spacer(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                clip = true
                                if (hasLiveGpuBackdrop && cachedBackdropEffect != null) {
                                    renderEffect = cachedBackdropEffect
                                }
                            }
                            .drawBehind {
                                if (hasLiveGpuBackdrop && backdropLayer != null && leftPillWindowRect.width > 1f) {
                                    translate(
                                        left = backdropRootInWindow.x - leftPillWindowRect.left,
                                        top = backdropRootInWindow.y - leftPillWindowRect.top,
                                    ) {
                                        drawLayer(backdropLayer)
                                    }
                                } else {
                                    drawRect(color = glassBaseColor.copy(alpha = fallbackDockAlpha))
                                }
                            },
                    )

                    // Transparent neutral wet-crystal sheen & razor-sharp specular rim
                    Spacer(
                        modifier = Modifier
                            .matchParentSize()
                            .drawBehind {
                                val corner = size.height / 2f
                                if (hasLiveGpuBackdrop) {
                                    drawRoundRect(
                                        color = glassBaseColor.copy(alpha = liveGlassTintAlpha),
                                        cornerRadius = CornerRadius(corner, corner),
                                    )
                                }
                                drawRoundRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = if (isLightSurface) 0.10f else 0.025f),
                                            Color.Transparent,
                                            Color.White.copy(alpha = if (isLightSurface) 0.03f else 0.012f),
                                        ),
                                        start = Offset(0f, 0f),
                                        end = Offset(size.width, size.height),
                                    ),
                                    cornerRadius = CornerRadius(corner, corner),
                                )
                                drawRoundRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = if (isLightSurface) 0.16f else 0.055f),
                                            Color.Transparent,
                                        ),
                                        startY = 0f,
                                        endY = size.height * 0.18f,
                                    ),
                                    cornerRadius = CornerRadius(corner, corner),
                                )
                                drawRoundRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = if (isLightSurface) 0.72f else 0.46f),
                                            Color.White.copy(alpha = if (isLightSurface) 0.24f else 0.12f),
                                            Color.White.copy(alpha = if (isLightSurface) 0.16f else 0.08f),
                                            Color.White.copy(alpha = if (isLightSurface) 0.54f else 0.34f),
                                        ),
                                        start = Offset(0f, 0f),
                                        end = Offset(size.width, size.height),
                                    ),
                                    cornerRadius = CornerRadius(corner, corner),
                                    style = Stroke(width = 1.0.dp.toPx()),
                                )
                            },
                    )

                    val totalWidthPx = with(density) { maxWidth.toPx() }
                    val tabCount = primaryItems.size
                    val slotWidthDp = maxWidth / tabCount
                    val slotWidthPx = totalWidthPx / tabCount
                    val touchSlopPx = with(density) { 6.dp.toPx() }

                    // In Pill / Combined modes, settled active tab expands (3.05f vs 0.72f);
                    // in Lens mode all 4 icons stay evenly spaced (1f).
                    val weightList = primaryItems.indices.map { idx ->
                        val targetWeight = when {
                            collapseExpandingTabs || settledMainSlot < 0 -> 1f
                            idx == settledMainSlot -> 3.05f
                            else -> 0.72f
                        }
                        if (isLensOnlyMode || glassStyle.performanceMode) {
                            targetWeight
                        } else {
                            val animated by animateFloatAsState(
                                targetValue = targetWeight,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = if (collapseExpandingTabs) 1400f else 920f,
                                ),
                                label = "NeoQnTabWeight_$idx",
                            )
                            animated
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(tabCount, totalWidthPx, glassStyle.tactileResponse, settledMainSlot) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val startX = down.position.x.coerceIn(0f, totalWidthPx)
                                    val initialTappedSlot = (0 until tabCount).firstOrNull { idx ->
                                        tabBoundsRight[idx] > tabBoundsLeft[idx] &&
                                            startX >= tabBoundsLeft[idx] &&
                                            startX <= tabBoundsRight[idx]
                                    } ?: kototoroNavSlotIndexForOffset(startX, totalWidthPx, tabCount)

                                    dragFraction = initialTappedSlot.toFloat()
                                    dragVelocity = 0f
                                    isHeld = true
                                    isDragging = false
                                    lastHapticSlot = initialTappedSlot
                                    if (glassStyle.tactileResponse) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }

                                    var movedBeyondSlop = false
                                    var prevX = startX
                                    var cancelled = false

                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val pointer = event.changes.firstOrNull { it.id == down.id }
                                        if (pointer == null) {
                                            cancelled = true
                                            break
                                        }
                                        if (!pointer.pressed) {
                                            break
                                        }
                                        val currX = pointer.position.x.coerceIn(0f, totalWidthPx)
                                        val dx = currX - prevX
                                        prevX = currX
                                        if (!movedBeyondSlop && abs(currX - startX) > touchSlopPx) {
                                            movedBeyondSlop = true
                                            isDragging = true
                                        }
                                        if (movedBeyondSlop) {
                                            pointer.consume()
                                            dragVelocity = dragVelocity * 0.52f + dx * 0.48f
                                            val nextFraction = kototoroNavFractionForOffset(
                                                offsetX = currX,
                                                totalWidthPx = totalWidthPx,
                                                tabCount = tabCount,
                                            )
                                            dragFraction = nextFraction
                                            val slot = nextFraction.roundToInt().coerceIn(0, primaryItems.lastIndex)
                                            if (slot != lastHapticSlot) {
                                                lastHapticSlot = slot
                                                if (glassStyle.tactileResponse) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                            }
                                        }
                                    }

                                    val finalSlot = if (movedBeyondSlop) {
                                        dragFraction.roundToInt().coerceIn(0, primaryItems.lastIndex)
                                    } else {
                                        initialTappedSlot.coerceIn(0, primaryItems.lastIndex)
                                    }
                                    isHeld = false
                                    isDragging = false
                                    dragVelocity = 0f
                                    if (!cancelled) {
                                        lastHapticSlot = finalSlot
                                        onSelectDestination(primaryItems[finalSlot].destinationId)
                                    }
                                }
                            },
                    ) {
                        // Option 1 ("pill"): Continuous gliding accent pill behind icons while dragging
                        if (isPillOnlyMode && pillDragProgress > 0.01f) {
                            val insetPx = with(density) { 4.dp.toPx() }
                            val pillW = (slotWidthDp - 8.dp).coerceAtLeast(48.dp)
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .width(pillW)
                                    .height(48.dp)
                                    .graphicsLayer {
                                        translationX = (animatedFraction * slotWidthPx + insetPx)
                                            .coerceIn(insetPx, (totalWidthPx - slotWidthPx + insetPx).coerceAtLeast(insetPx))
                                        val s = 1f + 0.045f * pillDragProgress
                                        scaleX = s + stretchFactor * 0.5f
                                        scaleY = s - stretchFactor * 0.25f
                                        alpha = pillDragProgress
                                    }
                                    .clip(CircleShape)
                                    .drawBehind {
                                        val corner = size.height / 2f
                                        drawRoundRect(
                                            brush = Brush.verticalGradient(
                                                colors = listOf(
                                                    activeColor.copy(alpha = 0.96f),
                                                    lerp(activeColor, Color(0xFF121214), 0.16f).copy(alpha = 0.92f),
                                                )
                                            ),
                                            cornerRadius = CornerRadius(corner, corner),
                                        )
                                        drawRoundRect(
                                            brush = Brush.verticalGradient(
                                                colors = listOf(
                                                    Color.White.copy(alpha = 0.44f),
                                                    Color.White.copy(alpha = 0.06f),
                                                    Color.Transparent,
                                                ),
                                                startY = 0f,
                                                endY = size.height * 0.54f,
                                            ),
                                            cornerRadius = CornerRadius(corner, corner),
                                        )
                                        drawRoundRect(
                                            brush = Brush.linearGradient(
                                                colors = listOf(
                                                    Color.White.copy(alpha = 0.72f),
                                                    Color.White.copy(alpha = 0.32f),
                                                    Color.White.copy(alpha = 0.18f),
                                                )
                                            ),
                                            cornerRadius = CornerRadius(corner, corner),
                                            style = Stroke(width = 1.dp.toPx()),
                                        )
                                    },
                            )
                        }

                        // Tab row
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            primaryItems.forEachIndexed { index, item ->
                                val isSelected = when {
                                    isLensOnlyMode -> false
                                    isPillOnlyMode -> !pillSliding && index == settledMainSlot
                                    else -> !isDragging && index == settledMainSlot
                                }
                                val activePillProgress by animateFloatAsState(
                                    targetValue = if (isSelected) 1f else 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = 780f,
                                    ),
                                    label = "NeoQnActivePill_$index",
                                )
                                val pillProximity = if (isPillOnlyMode && pillSliding) {
                                    (1f - abs(dragFraction - index)).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                                val tint = when {
                                    isSelected -> activeContentColor
                                    isPillOnlyMode && pillSliding -> lerp(inactiveColor, activeContentColor, pillProximity)
                                    isLensOnlyMode && index == settledMainSlot -> activeColor
                                    useGlassLens && isDragging -> inactiveColor.copy(alpha = 0.62f)
                                    else -> inactiveColor
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(weightList[index])
                                        .fillMaxHeight()
                                        .padding(vertical = 6.dp, horizontal = 1.dp)
                                        .onGloballyPositioned { coords ->
                                            val leftX = coords.positionInWindow().x - leftPillWindowRect.left
                                            tabBoundsLeft[index] = leftX
                                            tabBoundsRight[index] = leftX + coords.size.width
                                        }
                                        .graphicsLayer {
                                            if (isSelected || !useGlassLens) {
                                                alpha = 1f
                                            } else {
                                                val p = lensProgress
                                                if (p > 0.05f) {
                                                    val prox = (1f - abs(animatedFraction - index)).coerceIn(0f, 1f)
                                                    alpha = (1f - prox * p * 0.96f).coerceIn(0.03f, 1f)
                                                } else {
                                                    alpha = 1f
                                                }
                                            }
                                        }
                                        .clip(CircleShape)
                                        .drawBehind {
                                            if (isLensOnlyMode && !isDragging && index == settledMainSlot) {
                                                val corner = 15.dp.toPx()
                                                drawRoundRect(
                                                    color = activeColor.copy(alpha = if (isLightSurface) 0.14f else 0.18f),
                                                    cornerRadius = CornerRadius(corner, corner),
                                                )
                                            }
                                            if (activePillProgress > 0.02f) {
                                                val corner = size.height / 2f
                                                drawRoundRect(
                                                    brush = Brush.verticalGradient(
                                                        colors = listOf(
                                                            activeColor.copy(alpha = 0.96f * activePillProgress),
                                                            lerp(activeColor, Color(0xFF121214), 0.16f)
                                                                .copy(alpha = 0.92f * activePillProgress),
                                                        )
                                                    ),
                                                    cornerRadius = CornerRadius(corner, corner),
                                                )
                                                drawRoundRect(
                                                    brush = Brush.verticalGradient(
                                                        colors = listOf(
                                                            Color.White.copy(alpha = 0.46f * activePillProgress),
                                                            Color.White.copy(alpha = 0.06f * activePillProgress),
                                                            Color.Transparent,
                                                        ),
                                                        startY = 0f,
                                                        endY = size.height * 0.56f,
                                                    ),
                                                    cornerRadius = CornerRadius(corner, corner),
                                                )
                                                drawRoundRect(
                                                    brush = Brush.linearGradient(
                                                        colors = listOf(
                                                            Color.White.copy(alpha = 0.72f * activePillProgress),
                                                            Color.White.copy(alpha = 0.32f * activePillProgress),
                                                            Color.White.copy(alpha = 0.18f * activePillProgress),
                                                        )
                                                    ),
                                                    cornerRadius = CornerRadius(corner, corner),
                                                    style = Stroke(width = 1.dp.toPx()),
                                                )
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(
                                            horizontal = if (activePillProgress > 0.2f) 6.dp else 0.dp
                                        ),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                painter = painterResource(item.iconRes),
                                                contentDescription = stringResource(item.labelRes),
                                                tint = tint,
                                                modifier = Modifier.size(19.dp),
                                            )
                                            if (item.destinationId == R.id.navigation_updates && unreadUpdatesCount > 0) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .offset(x = 7.dp, y = (-5).dp)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.error)
                                                        .border(
                                                            width = 1.dp,
                                                            color = if (isSelected) activeColor else MaterialTheme.colorScheme.surfaceContainer,
                                                            shape = CircleShape,
                                                        )
                                                        .padding(horizontal = 4.dp, vertical = 1.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = if (unreadUpdatesCount > 99) "99+" else unreadUpdatesCount.toString(),
                                                        color = MaterialTheme.colorScheme.onError,
                                                        fontSize = 8.sp,
                                                        lineHeight = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                }
                                            }
                                        }
                                        if (activePillProgress > 0.22f) {
                                            Spacer(modifier = Modifier.width((4f * activePillProgress).dp))
                                            Text(
                                                text = stringResource(item.labelRes),
                                                color = tint.copy(alpha = activePillProgress),
                                                fontSize = 11.5.sp,
                                                lineHeight = 13.sp,
                                                letterSpacing = (-0.25).sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.graphicsLayer {
                                                    alpha = activePillProgress
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Right detached circular floating Settings button (pure GPU wet crystal glass)
                val settingsInteraction = remember { MutableInteractionSource() }
                val settingsGlow by animateFloatAsState(
                    targetValue = if (isSettingsActive) 1f else 0f,
                    animationSpec = spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMediumLow),
                    label = "NeoQnSettingsGlow",
                )
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .glassPressScale(settingsInteraction, pressedScale = 0.90f)
                        .onGloballyPositioned { coords ->
                            val pos = coords.positionInWindow()
                            val next = Rect(
                                offset = pos,
                                size = Size(coords.size.width.toFloat(), coords.size.height.toFloat()),
                            )
                            if (next != settingsWindowRect) settingsWindowRect = next
                        }
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = settingsInteraction,
                            indication = null,
                        ) {
                            if (glassStyle.tactileResponse) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelectDestination(settingsItem.destinationId)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Spacer(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                clip = true
                                if (hasLiveGpuBackdrop && cachedBackdropEffect != null) {
                                    renderEffect = cachedBackdropEffect
                                }
                            }
                            .drawBehind {
                                if (hasLiveGpuBackdrop && backdropLayer != null && settingsWindowRect.width > 1f) {
                                    translate(
                                        left = backdropRootInWindow.x - settingsWindowRect.left,
                                        top = backdropRootInWindow.y - settingsWindowRect.top,
                                    ) {
                                        drawLayer(backdropLayer)
                                    }
                                } else {
                                    drawCircle(
                                        color = glassBaseColor.copy(alpha = fallbackDockAlpha),
                                        radius = size.minDimension / 2f,
                                    )
                                }
                            },
                    )
                    Spacer(
                        modifier = Modifier
                            .matchParentSize()
                            .drawBehind {
                                val r = size.minDimension / 2f
                                if (hasLiveGpuBackdrop) {
                                    drawCircle(
                                        color = glassBaseColor.copy(alpha = liveGlassTintAlpha),
                                        radius = r,
                                    )
                                }
                                drawCircle(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = if (isLightSurface) 0.26f else 0.068f),
                                            Color.Transparent,
                                        ),
                                        startY = 0f,
                                        endY = size.height * 0.24f,
                                    ),
                                    radius = r,
                                )
                                if (settingsGlow > 0.02f) {
                                    val pad = 6.dp.toPx()
                                    val innerRadius = (r - pad).coerceAtLeast(8f)
                                    drawCircle(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(
                                                activeColor.copy(alpha = 0.96f * settingsGlow),
                                                lerp(activeColor, Color(0xFF121214), 0.16f)
                                                    .copy(alpha = 0.90f * settingsGlow),
                                            )
                                        ),
                                        radius = innerRadius,
                                    )
                                    drawCircle(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(
                                                Color.White.copy(alpha = 0.40f * settingsGlow),
                                                Color.Transparent,
                                            ),
                                            startY = pad,
                                            endY = size.height * 0.46f,
                                        ),
                                        radius = innerRadius,
                                    )
                                }
                                drawCircle(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = if (isLightSurface) 0.85f else 0.52f),
                                            Color.White.copy(alpha = if (isLightSurface) 0.30f else 0.14f),
                                            if (isSettingsActive) activeColor.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.10f),
                                            Color.White.copy(alpha = if (isLightSurface) 0.64f else 0.38f),
                                        ),
                                        start = Offset(0f, 0f),
                                        end = Offset(size.width, size.height),
                                    ),
                                    radius = r - 0.5.dp.toPx(),
                                    style = Stroke(width = 1.0.dp.toPx()),
                                )
                            },
                    )
                    Icon(
                        painter = painterResource(settingsItem.iconRes),
                        contentDescription = stringResource(settingsItem.labelRes),
                        tint = lerp(inactiveColor, activeContentColor, settingsGlow),
                        modifier = Modifier
                            .size(23.dp)
                            .graphicsLayer {
                                val s = 1f + 0.08f * settingsGlow
                                scaleX = s
                                scaleY = s
                            },
                    )
                }
            }

            // Bold rounded-square ("squircle") floating GPU glass lens: appears strictly while dragging.
            if (useGlassLens && lensProgress > 0.01f && leftPillWindowRect.width > 16f && dockRowWindowRect.width > 16f) {
                val leftWidthPx = leftPillWindowRect.width
                val leftHeightPx = leftPillWindowRect.height
                val leftPillWidthDp = with(density) { leftWidthPx.toDp() }
                val leftPillHeightDp = with(density) { leftHeightPx.toDp() }
                val slotWidthPx = leftWidthPx / primaryItems.size.toFloat()
                val slotWidthDp = leftPillWidthDp / primaryItems.size
                val dropletWidthPx = with(density) { 64.dp.toPx() }
                val dropletHeightPx = with(density) { 58.dp.toPx() }
                val dropletCornerRadiusPx = with(density) { 17.dp.toPx() }
                val dropletShape = remember { RoundedCornerShape(17.dp) }
                val overhangPx = with(density) { 4.dp.toPx() }
                val dropletTopInDockPx = (dockRowWindowRect.height - dropletHeightPx) * 0.5f
                val dropletTopInPillPx = (dockRowWindowRect.top + dropletTopInDockPx) - leftPillWindowRect.top
                val lensGlassTint = if (hasLiveGpuBackdrop) {
                    glassBaseColor.copy(alpha = liveGlassTintAlpha * 0.65f)
                } else {
                    glassBaseColor.copy(alpha = fallbackDockAlpha * 0.72f)
                }
                val hoveredSlot by remember(primaryItems.size) {
                    androidx.compose.runtime.derivedStateOf {
                        animatedFraction.roundToInt().coerceIn(0, primaryItems.lastIndex)
                    }
                }
                val useAgslLens = lensEffect != null && !glassStyle.performanceMode &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

                Box(
                    modifier = Modifier
                        .size(width = 64.dp, height = 58.dp)
                        .graphicsLayer {
                            val slotCenterX = (animatedFraction + 0.5f) * slotWidthPx
                            translationX = (slotCenterX - dropletWidthPx * 0.5f)
                                .coerceIn(-overhangPx, leftWidthPx - dropletWidthPx + overhangPx)
                            translationY = dropletTopInDockPx
                            val p = lensProgress
                            val sf = stretchFactor
                            val baseScale = 0.90f + 0.12f * p
                            scaleX = baseScale * (1f + sf * 0.65f)
                            scaleY = baseScale * (1f - sf * 0.30f).coerceAtLeast(0.92f)
                        },
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                if (useAgslLens && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    clip = true
                                    renderEffect = lensEffect?.build(
                                        width = dropletWidthPx,
                                        height = dropletHeightPx,
                                        cornerRadius = dropletCornerRadiusPx,
                                        progress = lensProgress,
                                        velocityX = dragVelocity,
                                        isLightSurface = isLightSurface,
                                        accentArgb = activeColorArgb,
                                        density = density.density,
                                    )
                                } else {
                                    alpha = lensProgress
                                }
                            }
                            .let { base ->
                                if (useAgslLens) base.clipToBounds() else base.clip(dropletShape)
                            },
                    ) {
                        // 1. Live GPU blurred backdrop slice aligned to the lens window coordinates
                        Spacer(
                            modifier = Modifier
                                .matchParentSize()
                                .graphicsLayer {
                                    clip = true
                                    if (hasLiveGpuBackdrop && cachedBackdropEffect != null) {
                                        renderEffect = cachedBackdropEffect
                                    }
                                }
                                .drawBehind {
                                    if (hasLiveGpuBackdrop && backdropLayer != null) {
                                        val slotCenterX = (animatedFraction + 0.5f) * slotWidthPx
                                        val leftInDock = (slotCenterX - dropletWidthPx * 0.5f)
                                            .coerceIn(-overhangPx, leftWidthPx - dropletWidthPx + overhangPx)
                                        val lensWinLeft = leftPillWindowRect.left + leftInDock
                                        val lensWinTop = dockRowWindowRect.top + dropletTopInDockPx
                                        translate(
                                            left = backdropRootInWindow.x - lensWinLeft,
                                            top = backdropRootInWindow.y - lensWinTop,
                                        ) {
                                            drawLayer(backdropLayer)
                                        }
                                    } else {
                                        drawRect(color = glassBaseColor.copy(alpha = fallbackDockAlpha))
                                    }
                                },
                        )

                        // 2. Unscaled dock pill silhouette + all 4 icons translated seamlessly inside the lens
                        Box(
                            modifier = Modifier
                                .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                                .requiredSize(width = leftPillWidthDp, height = leftPillHeightDp)
                                .graphicsLayer {
                                    val slotCenterX = (animatedFraction + 0.5f) * slotWidthPx
                                    val leftInDock = (slotCenterX - dropletWidthPx * 0.5f)
                                        .coerceIn(-overhangPx, leftWidthPx - dropletWidthPx + overhangPx)
                                    translationX = -leftInDock
                                    translationY = -dropletTopInPillPx
                                }
                                .drawBehind {
                                    val pillCorner = size.height * 0.5f
                                    drawRoundRect(
                                        color = lensGlassTint,
                                        cornerRadius = CornerRadius(pillCorner, pillCorner),
                                    )
                                    drawRoundRect(
                                        color = Color.White.copy(alpha = if (isLightSurface) 0.58f else 0.34f),
                                        cornerRadius = CornerRadius(pillCorner, pillCorner),
                                        style = Stroke(width = 0.85.dp.toPx()),
                                    )
                                },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                primaryItems.forEachIndexed { idx, item ->
                                    val isFocused = idx == hoveredSlot
                                    Box(
                                        modifier = Modifier
                                            .width(slotWidthDp)
                                            .fillMaxHeight(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (isFocused) {
                                            Box(
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .background(
                                                        Brush.radialGradient(
                                                            colors = listOf(
                                                                activeColor.copy(alpha = 0.24f),
                                                                Color.Transparent,
                                                            )
                                                        ),
                                                        shape = CircleShape,
                                                    )
                                            )
                                        }
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                painter = painterResource(item.iconRes),
                                                contentDescription = null,
                                                tint = if (isFocused) activeColor else inactiveColor,
                                                modifier = Modifier
                                                    .size(20.5.dp)
                                                    .graphicsLayer {
                                                        val s = if (isFocused) 1.12f else 1.0f
                                                        scaleX = s
                                                        scaleY = s
                                                    },
                                            )
                                            if (item.destinationId == R.id.navigation_updates && unreadUpdatesCount > 0) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .offset(x = 6.dp, y = (-4).dp)
                                                        .size(7.dp)
                                                        .background(MaterialTheme.colorScheme.error, CircleShape)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 3. API 23–32 fallback crisp wet sheen & white/accent squircle rim
                        if (!useAgslLens) {
                            Spacer(
                                modifier = Modifier
                                    .matchParentSize()
                                    .drawBehind {
                                        val corner = dropletCornerRadiusPx
                                        drawRoundRect(
                                            brush = Brush.verticalGradient(
                                                colors = listOf(
                                                    Color.White.copy(alpha = if (isLightSurface) 0.36f else 0.20f),
                                                    Color.Transparent,
                                                ),
                                                startY = 0f,
                                                endY = size.height * 0.24f,
                                            ),
                                            cornerRadius = CornerRadius(corner, corner),
                                        )
                                        drawRoundRect(
                                            brush = Brush.linearGradient(
                                                colors = listOf(
                                                    Color.White.copy(alpha = 0.88f),
                                                    Color.White.copy(alpha = 0.34f),
                                                    Color.White.copy(alpha = 0.12f),
                                                    activeColor.copy(alpha = 0.28f),
                                                    Color.White.copy(alpha = 0.74f),
                                                ),
                                                start = Offset(0f, 0f),
                                                end = Offset(size.width, size.height),
                                            ),
                                            cornerRadius = CornerRadius(corner, corner),
                                            style = Stroke(width = 1.2.dp.toPx()),
                                        )
                                    },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Classic single-pill 5-tab navigation bar (the app's previous bottom bar) selectable via
 * `navBarStyle == "classic"` or as fallback when [ExperimentalCrystalGlass.ENABLED] is false.
 */
@Composable
private fun KototoroBottomNavLegacy(
    activeDestinationId: Int?,
    onSelectDestination: (Int) -> Unit,
    modifier: Modifier = Modifier,
    unreadUpdatesCount: Int = 0,
    backdropLayer: GraphicsLayer? = null,
    backdropRootInWindow: Offset = Offset.Zero,
) {
    val settings = rememberAppSettings()
    val glassStyle = LocalGlassStyle.current
    val navbarWidthDp by settings.ui.navbarWidthDp.collectAsState()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    val items = KototoroNavDestinations
    val settledSlot = kototoroNavSelectedSlot(activeDestinationId)

    val activeColor = if (glassStyle.navSelectedColor != Color.Unspecified) {
        glassStyle.navSelectedColor
    } else {
        MaterialTheme.colorScheme.primary
    }
    val isLightSurface = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val inactiveColor = if (isLightSurface) {
        Color(0xFF18181B).copy(alpha = 0.78f)
    } else {
        Color.White.copy(alpha = 0.80f)
    }

    val dockShape = CircleShape
    val pillShape = CircleShape

    val blurPercent = glassStyle.glassBlurPercent.coerceIn(0, 100)
    val blurRadiusDp = if (blurPercent <= 0) 0f else ((blurPercent / 100f) * 4.5f + 1.5f).coerceIn(1.5f, 6.0f)
    val blurRadiusPx = with(density) { blurRadiusDp.dp.toPx() }
    val hasLiveGpuBackdrop = backdropLayer != null && !glassStyle.performanceMode
    val cachedBackdropEffect: RenderEffect? = remember(blurRadiusPx, glassStyle.performanceMode) {
        if (!glassStyle.performanceMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            LiquidGlassGpu.createBackdropBlurRenderEffect(blurRadiusPx)
        } else {
            null
        }
    }
    val glassBaseColor = if (isLightSurface) Color(0xFFFFFFFF) else Color(0xFF09090B)
    val liveGlassTintAlpha = if (isLightSurface) 0.12f else 0.06f
    val dockAlpha = if (glassStyle.hasWallpaper) {
        (glassStyle.containerAlpha * 0.24f).coerceIn(0.10f, 0.28f)
    } else {
        (glassStyle.containerAlpha * 0.34f).coerceIn(0.16f, 0.40f)
    }
    var dockWindowRect by remember { mutableStateOf(Rect.Zero) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        val widthModifier = if (navbarWidthDp >= 415) {
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
        } else {
            Modifier
                .widthIn(max = navbarWidthDp.dp)
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
        }

        BoxWithConstraints(
            modifier = widthModifier
                .height(66.dp)
                .onGloballyPositioned { coords ->
                    val pos = coords.positionInWindow()
                    val next = Rect(
                        offset = pos,
                        size = Size(coords.size.width.toFloat(), coords.size.height.toFloat()),
                    )
                    if (next != dockWindowRect) dockWindowRect = next
                }
                .clip(dockShape),
        ) {
            // Live GPU wet-glass backdrop behind the classic 5-tab pill
            Spacer(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        clip = true
                        if (hasLiveGpuBackdrop && cachedBackdropEffect != null) {
                            renderEffect = cachedBackdropEffect
                        }
                    }
                    .drawBehind {
                        if (hasLiveGpuBackdrop && backdropLayer != null && dockWindowRect.width > 1f) {
                            translate(
                                left = backdropRootInWindow.x - dockWindowRect.left,
                                top = backdropRootInWindow.y - dockWindowRect.top,
                            ) {
                                drawLayer(backdropLayer)
                            }
                        } else {
                            drawRect(color = glassBaseColor.copy(alpha = dockAlpha))
                        }
                    },
            )
            // Subtle neutral tint & crisp crystal border
            Spacer(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        val corner = size.height / 2f
                        if (hasLiveGpuBackdrop) {
                            drawRoundRect(
                                color = glassBaseColor.copy(alpha = liveGlassTintAlpha),
                                cornerRadius = CornerRadius(corner, corner),
                            )
                        }
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (isLightSurface) 0.16f else 0.055f),
                                    Color.Transparent,
                                ),
                                startY = 0f,
                                endY = size.height * 0.20f,
                            ),
                            cornerRadius = CornerRadius(corner, corner),
                        )
                        drawRoundRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (isLightSurface) 0.68f else 0.44f),
                                    Color.White.copy(alpha = if (isLightSurface) 0.22f else 0.12f),
                                    activeColor.copy(alpha = 0.26f),
                                    Color.White.copy(alpha = if (isLightSurface) 0.50f else 0.30f),
                                ),
                                start = Offset(0f, 0f),
                                end = Offset(size.width, size.height),
                            ),
                            cornerRadius = CornerRadius(corner, corner),
                            style = Stroke(width = 1.0.dp.toPx()),
                        )
                    },
            )
            val totalWidthPx = with(density) { maxWidth.toPx() }
            val slotWidthDp = maxWidth / items.size
            val slotWidthPx = totalWidthPx / items.size

            var isDragging by remember { mutableStateOf(false) }
            var dragX by remember { mutableFloatStateOf(0f) }
            var dragFraction by remember { mutableFloatStateOf(settledSlot.coerceAtLeast(0).toFloat()) }
            var lastHapticSlot by remember { mutableIntStateOf(settledSlot.coerceAtLeast(0)) }

            val targetFraction = if (isDragging) {
                dragFraction
            } else {
                settledSlot.coerceAtLeast(0).toFloat()
            }

            val animatedFraction by animateFloatAsState(
                targetValue = targetFraction,
                animationSpec = if (isDragging || glassStyle.performanceMode) {
                    spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessHigh,
                    )
                } else {
                    spring(
                        dampingRatio = 0.78f,
                        stiffness = Spring.StiffnessMediumLow,
                    )
                },
                label = "KototoroNavPillFraction",
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(items.size, totalWidthPx, glassStyle.tactileResponse) {
                        detectHorizontalDragGestures(
                            onDragStart = { startOffset ->
                                dragX = startOffset.x.coerceIn(0f, totalWidthPx)
                                val nextFraction = kototoroNavFractionForOffset(
                                    offsetX = dragX,
                                    totalWidthPx = totalWidthPx,
                                    tabCount = items.size,
                                )
                                dragFraction = nextFraction
                                isDragging = true
                                val slot = nextFraction.roundToInt().coerceIn(0, items.lastIndex)
                                if (slot != lastHapticSlot) {
                                    lastHapticSlot = slot
                                    if (glassStyle.tactileResponse) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                dragX = (dragX + dragAmount).coerceIn(0f, totalWidthPx)
                                val nextFraction = kototoroNavFractionForOffset(
                                    offsetX = dragX,
                                    totalWidthPx = totalWidthPx,
                                    tabCount = items.size,
                                )
                                dragFraction = nextFraction
                                val slot = nextFraction.roundToInt().coerceIn(0, items.lastIndex)
                                if (slot != lastHapticSlot) {
                                    lastHapticSlot = slot
                                    if (glassStyle.tactileResponse) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            },
                            onDragEnd = {
                                val targetIndex = dragFraction.roundToInt().coerceIn(0, items.lastIndex)
                                isDragging = false
                                lastHapticSlot = targetIndex
                                onSelectDestination(items[targetIndex].destinationId)
                            },
                            onDragCancel = {
                                isDragging = false
                            },
                        )
                    },
            ) {
                if (isDragging || settledSlot >= 0) {
                    val horizontalInsetPx = with(density) { 5.dp.toPx() }
                    val pillLiftScale by animateFloatAsState(
                        targetValue = if (isDragging && !glassStyle.performanceMode) 1.045f else 1f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                        label = "KototoroNavPillLift",
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset {
                                IntOffset(
                                    x = (animatedFraction * slotWidthPx + horizontalInsetPx).roundToInt(),
                                    y = 0,
                                )
                            }
                            .width((slotWidthDp - 10.dp).coerceAtLeast(44.dp))
                            .height(52.dp)
                            .graphicsLayer {
                                scaleX = pillLiftScale
                                scaleY = pillLiftScale
                                translationY = if (isDragging && !glassStyle.performanceMode) -1.5.dp.toPx() else 0f
                            }
                            .clip(pillShape)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        activeColor.copy(alpha = if (isDragging) 0.40f else 0.28f),
                                        activeColor.copy(alpha = if (isDragging) 0.18f else 0.11f),
                                    )
                                )
                            )
                            .border(
                                width = 1.dp,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = if (isDragging) 0.44f else 0.30f),
                                        activeColor.copy(alpha = if (isDragging) 0.74f else 0.54f),
                                        activeColor.copy(alpha = 0.22f),
                                    )
                                ),
                                shape = pillShape,
                            ),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.forEachIndexed { index, item ->
                        val proximity = if (isDragging || settledSlot >= 0) {
                            (1f - abs(animatedFraction - index)).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        val tint = lerp(inactiveColor, activeColor, proximity)
                        val interactionSource = remember { MutableInteractionSource() }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                ) {
                                    if (glassStyle.tactileResponse) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    lastHapticSlot = index
                                    onSelectDestination(item.destinationId)
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (proximity > 0.25f) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.radialGradient(
                                                    colors = listOf(
                                                        activeColor.copy(alpha = 0.26f * proximity),
                                                        Color.Transparent,
                                                    )
                                                )
                                            )
                                    )
                                }
                                Icon(
                                    painter = painterResource(item.iconRes),
                                    contentDescription = stringResource(item.labelRes),
                                    tint = tint,
                                    modifier = Modifier
                                        .size(21.dp)
                                        .graphicsLayer {
                                            val s = 1f + 0.10f * proximity
                                            scaleX = s
                                            scaleY = s
                                            translationY = -1.5.dp.toPx() * proximity
                                        },
                                )
                                if (item.destinationId == R.id.navigation_updates && unreadUpdatesCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = 8.dp, y = (-4).dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.error)
                                            .border(
                                                width = 1.dp,
                                                color = MaterialTheme.colorScheme.surfaceContainer,
                                                shape = CircleShape,
                                            )
                                            .padding(horizontal = 4.5.dp, vertical = 1.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = if (unreadUpdatesCount > 99) "99+" else unreadUpdatesCount.toString(),
                                            color = MaterialTheme.colorScheme.onError,
                                            fontSize = 8.sp,
                                            lineHeight = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(item.labelRes),
                                color = tint,
                                fontSize = 11.sp,
                                lineHeight = 13.sp,
                                fontWeight = if (proximity > 0.5f) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
