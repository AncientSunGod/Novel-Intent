package com.lagradost.quicknovel.compose

import android.graphics.Paint as AndroidPaint
import android.graphics.Rect as AndroidRect
import android.graphics.RectF as AndroidRectF
import android.view.View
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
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
import com.lagradost.cloudstream4.compose.interactiveFrostTouch
import com.lagradost.cloudstream4.compose.liquidGlass
import com.lagradost.cloudstream4.rememberAppSettings
import com.lagradost.quicknovel.R
import com.mihon.presentation.settings.collectAsState
import kotlinx.coroutines.delay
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
    backdropViewProvider: (() -> View?)? = null,
) {
    if (ExperimentalCrystalGlass.ENABLED) {
        NeoQnCrystalBottomNav(
            activeDestinationId = activeDestinationId,
            onSelectDestination = onSelectDestination,
            modifier = modifier,
            unreadUpdatesCount = unreadUpdatesCount,
            backdropViewProvider = backdropViewProvider,
        )
    } else {
        KototoroBottomNavLegacy(
            activeDestinationId = activeDestinationId,
            onSelectDestination = onSelectDestination,
            modifier = modifier,
            unreadUpdatesCount = unreadUpdatesCount,
        )
    }
}

/**
 * Experimental NeoQN-structured bottom navigation bar with genuine Zangetsu frosted-glass
 * backdrop blur and an unclipped Kototoro/Zangetsu floating liquid-glass magnifying droplet:
 * - Left floating crystal pill holds Library, Search, History, Updates (active tab expands).
 * - Right detached circular crystal button opens Settings.
 * - Touching or dragging immediately pops an oversized 3D glass droplet above and below the
 *   dock bar with live optical barrel refraction + RGB chromatic dispersion (AGSL RuntimeShader
 *   on Android 13+; magnified backdrop + prismatic rim fallback on Android 6–12), jelly squash-
 *   and-stretch physics, icon magnification, magnetic neighbor repulsion, and haptic ticks.
 */
@Composable
private fun NeoQnCrystalBottomNav(
    activeDestinationId: Int?,
    onSelectDestination: (Int) -> Unit,
    modifier: Modifier = Modifier,
    unreadUpdatesCount: Int = 0,
    backdropViewProvider: (() -> View?)? = null,
) {
    val settings = rememberAppSettings()
    val glassStyle = LocalGlassStyle.current
    val navbarWidthDp by settings.ui.navbarWidthDp.collectAsState()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val hostView = LocalView.current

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
    val isLightSurface = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val bgColorArgb = MaterialTheme.colorScheme.background.toArgb()
    val activeContentColor = if (activeColor.luminance() > 0.55f) {
        Color(0xFF0A1220)
    } else {
        Color.White
    }
    val inactiveColor = if (isLightSurface) {
        Color(0xFF0F172A).copy(alpha = 0.82f)
    } else {
        Color.White.copy(alpha = 0.84f)
    }

    val blurPercent = glassStyle.glassBlurPercent.coerceIn(0, 100)
    val captureBlurRadius = ((blurPercent / 100f) * 8f + 3f).roundToInt().coerceIn(3, 11)
    val liveGlassTintAlpha = if (isLightSurface) 0.44f else 0.36f
    val fallbackDockAlpha = if (glassStyle.hasWallpaper) {
        (glassStyle.containerAlpha * 0.40f).coerceIn(0.20f, 0.46f)
    } else {
        (glassStyle.containerAlpha * 0.56f).coerceIn(0.32f, 0.64f)
    }
    val glassBaseColor = if (isLightSurface) {
        Color(0xFFF6F9FF)
    } else {
        lerp(MaterialTheme.colorScheme.surfaceContainer, Color(0xFF1A2232), 0.35f)
    }

    // Live optical backdrop & droplet renderer (stable across provider lambda recompositions)
    val hasBackdropProvider = backdropViewProvider != null
    val currentBackdropProvider = androidx.compose.runtime.rememberUpdatedState(backdropViewProvider)
    val backdropState = remember(hasBackdropProvider) {
        if (hasBackdropProvider) {
            LiquidGlassBackdropState { currentBackdropProvider.value?.invoke() }
        } else {
            LiquidGlassBackdropState(null)
        }
    }
    val dropletRenderer = remember { LiquidDropletRenderer() }
    val blurBitmapPaint = remember { AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG) }
    val dockSrcRect = remember { AndroidRect() }
    val dockDstRect = remember { AndroidRectF() }
    val settingsSrcRect = remember { AndroidRect() }
    val settingsDstRect = remember { AndroidRectF() }

    DisposableEffect(backdropState) {
        backdropState.attachObserver()
        onDispose { backdropState.release() }
    }

    var isHeld by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragFraction by remember { mutableFloatStateOf(settledMainSlot.coerceAtLeast(0).toFloat()) }
    var dragVelocity by remember { mutableFloatStateOf(0f) }
    var lastHapticSlot by remember { mutableIntStateOf(settledMainSlot.coerceAtLeast(0)) }

    var dockRowWindowRect by remember { mutableStateOf(Rect.Zero) }
    var leftPillWindowRect by remember { mutableStateOf(Rect.Zero) }
    var settingsWindowRect by remember { mutableStateOf(Rect.Zero) }

    // Actual pixel bounds of each tab inside the left pill so taps on expanded/compact tabs hit-test accurately.
    val tabBoundsLeft = remember { FloatArray(4) }
    val tabBoundsRight = remember { FloatArray(4) }

    val lensActive = isHeld || isDragging

    // Refresh backdrop immediately after destination switch and periodically while dirty/dragging.
    LaunchedEffect(activeDestinationId, backdropState, blurPercent, bgColorArgb) {
        if (backdropViewProvider == null || glassStyle.performanceMode) return@LaunchedEffect
        backdropState.markDirty()
        delay(60L)
        backdropState.captureIfNeeded(hostView, bgColorArgb, captureBlurRadius, isInteractive = true, force = true)
        delay(220L)
        backdropState.captureIfNeeded(hostView, bgColorArgb, captureBlurRadius, isInteractive = true, force = true)
    }

    LaunchedEffect(backdropState, lensActive, bgColorArgb, captureBlurRadius, glassStyle.performanceMode) {
        if (backdropViewProvider == null || glassStyle.performanceMode) return@LaunchedEffect
        while (true) {
            backdropState.captureIfNeeded(
                anchorView = hostView,
                backgroundColorArgb = bgColorArgb,
                blurRadius = captureBlurRadius,
                isInteractive = lensActive,
                force = false,
            )
            delay(if (lensActive) 32L else 96L)
        }
    }

    val animatedFraction by animateFloatAsState(
        targetValue = if (lensActive) dragFraction else settledMainSlot.coerceAtLeast(0).toFloat(),
        animationSpec = if (lensActive || glassStyle.performanceMode) {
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
        label = "NeoQnNavDragFraction",
    )

    val lensProgress by animateFloatAsState(
        targetValue = if (lensActive) 1f else 0f,
        animationSpec = spring(
            dampingRatio = if (lensActive) 0.56f else 0.74f,
            stiffness = if (lensActive) 390f else 320f,
        ),
        label = "KototoroLiquidDropletProgress",
    )

    val stretchFactor by animateFloatAsState(
        targetValue = if (isDragging && !glassStyle.performanceMode) {
            (abs(dragVelocity) / 22f).coerceIn(0f, 0.22f)
        } else {
            0f
        },
        animationSpec = spring(
            dampingRatio = 0.52f,
            stiffness = 340f,
        ),
        label = "KototoroLiquidDropletStretch",
    )

    val dockScale by animateFloatAsState(
        targetValue = if (lensActive && !glassStyle.performanceMode) 0.982f else 1f,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = Spring.StiffnessMedium),
        label = "NeoQnDockPressScale",
    )

    // Pre-read backdrop version so Compose invalidates the dock/droplet layers smoothly.
    val backdropVersion = backdropState.version

    // Generous top headroom so the oversized 80dp floating droplet pops cleanly above the 60dp dock.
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

        // Outer unclipped overlay container so the floating Kototoro droplet can overflow above & below!
        Box(
            modifier = widthModifier
                .height(60.dp)
                .onGloballyPositioned { coords ->
                    val pos = coords.positionInWindow()
                    dockRowWindowRect = Rect(
                        offset = pos,
                        size = androidx.compose.ui.geometry.Size(
                            coords.size.width.toFloat(),
                            coords.size.height.toFloat(),
                        ),
                    )
                },
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Left floating Zangetsu frosted-glass pill containing Library / Search / History / Updates
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .graphicsLayer {
                            scaleX = dockScale
                            scaleY = dockScale
                        }
                        .onGloballyPositioned { coords ->
                            val pos = coords.positionInWindow()
                            leftPillWindowRect = Rect(
                                offset = pos,
                                size = androidx.compose.ui.geometry.Size(
                                    coords.size.width.toFloat(),
                                    coords.size.height.toFloat(),
                                ),
                            )
                        }
                        .clip(CircleShape)
                        .drawBehind {
                            @Suppress("UNUSED_EXPRESSION")
                            backdropVersion
                            val corner = size.height / 2f
                            if (backdropState.hasValidBackdrop && !glassStyle.performanceMode) {
                                drawLiveFrostedBackdropSlice(
                                    backdrop = backdropState,
                                    windowRect = leftPillWindowRect,
                                    bitmapPaint = blurBitmapPaint,
                                    srcRect = dockSrcRect,
                                    dstRect = dockDstRect,
                                )
                                drawRoundRect(
                                    color = glassBaseColor.copy(alpha = liveGlassTintAlpha),
                                    cornerRadius = CornerRadius(corner, corner),
                                )
                            } else {
                                drawRoundRect(
                                    color = glassBaseColor.copy(alpha = fallbackDockAlpha),
                                    cornerRadius = CornerRadius(corner, corner),
                                )
                            }
                            // Subtle Zangetsu diagonal crystal sheen
                            drawRoundRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = if (isLightSurface) 0.44f else 0.16f),
                                        Color(0xFFA8ECFF).copy(alpha = if (isLightSurface) 0.16f else 0.06f),
                                        Color.Transparent,
                                        activeColor.copy(alpha = if (isLightSurface) 0.08f else 0.06f),
                                    ),
                                    start = Offset(0f, 0f),
                                    end = Offset(size.width, size.height),
                                ),
                                cornerRadius = CornerRadius(corner, corner),
                            )
                            // Top dome specular wash
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = if (isLightSurface) 0.56f else 0.22f),
                                        Color.Transparent,
                                    ),
                                    startY = 0f,
                                    endY = size.height * 0.48f,
                                ),
                                cornerRadius = CornerRadius(corner, corner),
                            )
                            // Crisp outer curved chrome specular rim
                            drawRoundRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = if (isLightSurface) 0.90f else 0.62f),
                                        Color(0xFFCCF2FF).copy(alpha = if (isLightSurface) 0.56f else 0.30f),
                                        activeColor.copy(alpha = 0.20f),
                                        Color.White.copy(alpha = if (isLightSurface) 0.42f else 0.16f),
                                        Color.White.copy(alpha = if (isLightSurface) 0.72f else 0.44f),
                                    ),
                                    start = Offset(0f, 0f),
                                    end = Offset(size.width, size.height),
                                ),
                                cornerRadius = CornerRadius(corner, corner),
                                style = Stroke(width = 1.15.dp.toPx()),
                            )
                            // Recessed hairline inner bevel
                            val inset = 1.6.dp.toPx()
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = if (isLightSurface) 0.48f else 0.20f),
                                        Color.Transparent,
                                    ),
                                    startY = inset,
                                    endY = size.height * 0.44f,
                                ),
                                topLeft = Offset(inset, inset),
                                size = androidx.compose.ui.geometry.Size(
                                    (size.width - inset * 2f).coerceAtLeast(0f),
                                    (size.height - inset * 2f).coerceAtLeast(0f),
                                ),
                                cornerRadius = CornerRadius(corner - inset, corner - inset),
                                style = Stroke(width = 0.7.dp.toPx()),
                            )
                        },
                ) {
                    val totalWidthPx = with(density) { maxWidth.toPx() }
                    val tabCount = primaryItems.size
                    val slotWidthDp = maxWidth / tabCount
                    val slotWidthPx = totalWidthPx / tabCount
                    val touchSlopPx = with(density) { 6.dp.toPx() }

                    // Active tab expands generously (3.05f vs 0.72f) so full "Library"/"Updates"
                    // labels never clip even on narrow screens with enlarged system font scales.
                    val weightList = primaryItems.indices.map { idx ->
                        val targetWeight = when {
                            lensActive || settledMainSlot < 0 -> 1f
                            idx == settledMainSlot -> 3.05f
                            else -> 0.72f
                        }
                        val animated by animateFloatAsState(
                            targetValue = targetWeight,
                            animationSpec = if (glassStyle.performanceMode) {
                                spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh)
                            } else {
                                spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
                            },
                            label = "NeoQnTabWeight_$idx",
                        )
                        animated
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

                                    dragX = startX
                                    dragFraction = initialTappedSlot.toFloat()
                                    dragVelocity = 0f
                                    isHeld = true
                                    isDragging = false
                                    lastHapticSlot = initialTappedSlot
                                    backdropState.markDirty()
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
                                            dragX = currX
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
                        // Tab row (NeoQN expanding active pill + compact inactive icons)
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            primaryItems.forEachIndexed { index, item ->
                                val isSelected = !lensActive && index == settledMainSlot
                                val distFromLens = animatedFraction - index
                                val proximity = if (lensActive) {
                                    (1f - abs(distFromLens)).coerceIn(0f, 1f)
                                } else if (isSelected) {
                                    1f
                                } else {
                                    0f
                                }
                                // Magnetic neighbor repulsion as the giant liquid droplet glides past
                                val repelPx = if (lensProgress > 0.05f && abs(distFromLens) in 0.25f..1.45f) {
                                    val dir = if (distFromLens > 0f) -1f else 1f
                                    val falloff = (1f - (abs(distFromLens) - 0.25f) / 1.2f).coerceIn(0f, 1f)
                                    with(density) { (dir * 5.dp.toPx() * falloff * lensProgress) }
                                } else {
                                    0f
                                }
                                val activePillProgress by animateFloatAsState(
                                    targetValue = if (isSelected) 1f else 0f,
                                    animationSpec = spring(
                                        dampingRatio = 0.80f,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                    label = "NeoQnActivePill_$index",
                                )
                                val tint = when {
                                    lensActive -> lerp(inactiveColor.copy(alpha = 0.72f), activeColor, proximity * 0.4f)
                                    isSelected -> activeContentColor
                                    else -> inactiveColor
                                }
                                // Softly fade underlying dock icon right beneath the floating magnifying droplet
                                val baseIconAlpha = if (lensProgress > 0.05f) {
                                    (1f - proximity * lensProgress * 0.85f).coerceIn(0.15f, 1f)
                                } else {
                                    1f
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
                                            translationX = repelPx
                                            alpha = if (isSelected) 1f else baseIconAlpha
                                        }
                                        .clip(CircleShape)
                                        .drawBehind {
                                            if (activePillProgress > 0.02f) {
                                                val corner = size.height / 2f
                                                // NeoQN vivid crystal pill behind active icon + label
                                                drawRoundRect(
                                                    brush = Brush.verticalGradient(
                                                        colors = listOf(
                                                            activeColor.copy(alpha = 0.96f * activePillProgress),
                                                            lerp(activeColor, Color(0xFF0B1220), 0.16f)
                                                                .copy(alpha = 0.92f * activePillProgress),
                                                        )
                                                    ),
                                                    cornerRadius = CornerRadius(corner, corner),
                                                )
                                                // Top luminous liquid-glass highlight sheen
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
                                                // Crisp specular rim highlight
                                                drawRoundRect(
                                                    brush = Brush.linearGradient(
                                                        colors = listOf(
                                                            Color.White.copy(alpha = 0.72f * activePillProgress),
                                                            Color(0xFFB8ECFF).copy(alpha = 0.34f * activePillProgress),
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

                // Right detached circular floating Settings button (NeoQN style + Zangetsu live blur glass)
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
                            settingsWindowRect = Rect(
                                offset = pos,
                                size = androidx.compose.ui.geometry.Size(
                                    coords.size.width.toFloat(),
                                    coords.size.height.toFloat(),
                                ),
                            )
                        }
                        .clip(CircleShape)
                        .drawBehind {
                            @Suppress("UNUSED_EXPRESSION")
                            backdropVersion
                            val r = size.minDimension / 2f
                            if (backdropState.hasValidBackdrop && !glassStyle.performanceMode) {
                                drawLiveFrostedBackdropSlice(
                                    backdrop = backdropState,
                                    windowRect = settingsWindowRect,
                                    bitmapPaint = blurBitmapPaint,
                                    srcRect = settingsSrcRect,
                                    dstRect = settingsDstRect,
                                )
                                drawCircle(
                                    color = glassBaseColor.copy(alpha = liveGlassTintAlpha),
                                    radius = r,
                                )
                            } else {
                                drawCircle(
                                    color = glassBaseColor.copy(alpha = fallbackDockAlpha),
                                    radius = r,
                                )
                            }
                            // Zangetsu upper sheen
                            drawCircle(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = if (isLightSurface) 0.56f else 0.24f),
                                        Color.Transparent,
                                    ),
                                    startY = 0f,
                                    endY = size.height * 0.55f,
                                ),
                                radius = r,
                            )
                            // Active inner accent sphere when Settings tab selected
                            if (settingsGlow > 0.02f) {
                                val pad = 6.dp.toPx()
                                val innerRadius = (r - pad).coerceAtLeast(8f)
                                drawCircle(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            activeColor.copy(alpha = 0.96f * settingsGlow),
                                            lerp(activeColor, Color(0xFF0B1220), 0.16f)
                                                .copy(alpha = 0.90f * settingsGlow),
                                        )
                                    ),
                                    radius = innerRadius,
                                )
                                drawCircle(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = 0.44f * settingsGlow),
                                            Color.Transparent,
                                        ),
                                        startY = pad,
                                        endY = size.height * 0.52f,
                                    ),
                                    radius = innerRadius,
                                )
                            }
                            // Crisp curved outer chrome rim
                            drawCircle(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = if (isLightSurface) 0.92f else 0.64f),
                                        Color(0xFFCCF2FF).copy(alpha = 0.34f),
                                        if (isSettingsActive) activeColor.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.18f),
                                        Color.White.copy(alpha = if (isLightSurface) 0.72f else 0.46f),
                                    ),
                                    start = Offset(0f, 0f),
                                    end = Offset(size.width, size.height),
                                ),
                                radius = r - 0.6.dp.toPx(),
                                style = Stroke(width = 1.15.dp.toPx()),
                            )
                        }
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

            // UNCLIPPED oversized Kototoro + Zangetsu liquid-glass magnifying droplet overlay!
            // Lives OUTSIDE the clipped left pill so it balloons cleanly ~10dp ABOVE and ~10dp BELOW the dock.
            if (lensProgress > 0.01f && leftPillWindowRect.width > 16f && dockRowWindowRect.width > 16f) {
                val leftWidthPx = leftPillWindowRect.width
                val slotWidthPx = leftWidthPx / primaryItems.size.toFloat()
                val dropletWidthPx = (slotWidthPx + with(density) { 30.dp.toPx() }).coerceAtLeast(with(density) { 92.dp.toPx() })
                val dropletHeightPx = with(density) { 80.dp.toPx() }
                val dropletWidthDp = with(density) { dropletWidthPx.toDp() }
                val dropletHeightDp = with(density) { dropletHeightPx.toDp() }

                val slotCenterX = (animatedFraction + 0.5f) * slotWidthPx
                val dropletLeftInDockPx = (slotCenterX - dropletWidthPx * 0.5f)
                    .coerceIn(
                        -with(density) { 10.dp.toPx() },
                        leftWidthPx - dropletWidthPx + with(density) { 10.dp.toPx() },
                    )
                val dropletTopInDockPx = (dockRowWindowRect.height - dropletHeightPx) * 0.5f
                val dropletWindowRect = Rect(
                    left = leftPillWindowRect.left + dropletLeftInDockPx,
                    top = dockRowWindowRect.top + dropletTopInDockPx,
                    right = leftPillWindowRect.left + dropletLeftInDockPx + dropletWidthPx,
                    bottom = dockRowWindowRect.top + dropletTopInDockPx + dropletHeightPx,
                )
                val hoveredIdx = animatedFraction.roundToInt().coerceIn(0, primaryItems.lastIndex)
                val hoveredItem = primaryItems[hoveredIdx]
                val dropletScaleX = (0.86f + 0.14f * lensProgress) * (1f + stretchFactor)
                val dropletScaleY = (0.82f + 0.18f * lensProgress) * (1f - stretchFactor * 0.42f).coerceAtLeast(0.84f)

                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = dropletLeftInDockPx.roundToInt(),
                                y = dropletTopInDockPx.roundToInt(),
                            )
                        }
                        .width(dropletWidthDp)
                        .height(dropletHeightDp)
                        .graphicsLayer {
                            scaleX = dropletScaleX
                            scaleY = dropletScaleY
                            translationY = -1.5.dp.toPx() * lensProgress
                        }
                        .drawBehind {
                            @Suppress("UNUSED_EXPRESSION")
                            backdropVersion
                            dropletRenderer.drawDroplet(
                                drawScope = this,
                                backdrop = backdropState,
                                dropletWindowRect = dropletWindowRect,
                                progress = lensProgress,
                                velocityX = dragVelocity,
                                accentColor = activeColor,
                                isLightSurface = isLightSurface,
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    // Magnified crisp hovered icon floating right inside the optical droplet dome!
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            activeColor.copy(alpha = 0.36f * lensProgress),
                                            Color(0xFFA8ECFF).copy(alpha = 0.14f * lensProgress),
                                            Color.Transparent,
                                        )
                                    )
                                )
                        )
                        Icon(
                            painter = painterResource(hoveredItem.iconRes),
                            contentDescription = null,
                            tint = lerp(
                                if (isLightSurface) Color(0xFF0F172A) else Color.White,
                                activeColor,
                                0.55f,
                            ).copy(alpha = lensProgress.coerceIn(0f, 1f)),
                            modifier = Modifier
                                .size(25.dp)
                                .graphicsLayer {
                                    val mag = 0.92f + 0.22f * lensProgress
                                    scaleX = mag
                                    scaleY = mag
                                    translationY = -1.dp.toPx() * lensProgress
                                },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Legacy single-pill 5-tab navigation bar preserved verbatim for instant 1-line rollback
 * via [ExperimentalCrystalGlass.ENABLED] = false.
 */
@Composable
private fun KototoroBottomNavLegacy(
    activeDestinationId: Int?,
    onSelectDestination: (Int) -> Unit,
    modifier: Modifier = Modifier,
    unreadUpdatesCount: Int = 0,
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
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.80f)

    val dockShape = CircleShape
    val pillShape = CircleShape

    val blurBoost = (glassStyle.glassBlurPercent.coerceIn(0, 100) / 100f) * 0.08f
    val dockAlpha = if (glassStyle.hasWallpaper) {
        (glassStyle.containerAlpha * 0.48f + blurBoost).coerceIn(0.22f, 0.56f)
    } else {
        (glassStyle.containerAlpha * 0.78f + blurBoost * 0.5f).coerceIn(0.44f, 0.86f)
    }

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
                .liquidGlass(
                    shape = dockShape,
                    containerAlpha = dockAlpha,
                    tint = activeColor.copy(alpha = 0.07f),
                    borderAlpha = maxOf(glassStyle.borderAlpha, 0.20f),
                    accentGlow = true,
                )
                .interactiveFrostTouch(shape = dockShape),
        ) {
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
