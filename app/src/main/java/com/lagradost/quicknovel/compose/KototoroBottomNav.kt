package com.lagradost.quicknovel.compose

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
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
import com.lagradost.cloudstream4.compose.interactiveFrostTouch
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
) {
    if (ExperimentalCrystalGlass.ENABLED) {
        NeoQnCrystalBottomNav(
            activeDestinationId = activeDestinationId,
            onSelectDestination = onSelectDestination,
            modifier = modifier,
            unreadUpdatesCount = unreadUpdatesCount,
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
 * Experimental NeoQN-structured bottom navigation bar:
 * - Left floating Zangetsu frosted-glass pill holding the 4 main tabs (active tab expands to
 *   icon + label pill; inactive tabs stay compact icons).
 * - Right detached circular floating Settings button.
 * - Preserves full horizontal drag gesture across the main pill with a Kototoro-style
 *   watery/illusory magnifying glass drag lens bubble and haptic slot feedback.
 */
@Composable
private fun NeoQnCrystalBottomNav(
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
    val activeContentColor = if (activeColor.luminance() > 0.55f) {
        Color(0xFF0A1220)
    } else {
        Color.White
    }
    val inactiveColor = if (isLightSurface) {
        Color(0xFF1E293B).copy(alpha = 0.78f)
    } else {
        Color.White.copy(alpha = 0.78f)
    }

    val blurBoost = (glassStyle.glassBlurPercent.coerceIn(0, 100) / 100f) * 0.05f
    val dockAlpha = if (glassStyle.hasWallpaper) {
        (glassStyle.containerAlpha * 0.42f + blurBoost).coerceIn(0.20f, 0.48f)
    } else {
        (glassStyle.containerAlpha * 0.66f + blurBoost * 0.5f).coerceIn(0.34f, 0.72f)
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
                .padding(horizontal = 16.dp)
        } else {
            Modifier
                .widthIn(max = navbarWidthDp.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        }

        Row(
            modifier = widthModifier.height(64.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left floating crystal pill containing Library / Search / History / Updates
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .liquidGlass(
                        shape = CircleShape,
                        containerAlpha = dockAlpha,
                        tint = activeColor.copy(alpha = 0.05f),
                        borderAlpha = maxOf(glassStyle.borderAlpha, 0.26f),
                        accentGlow = true,
                    )
                    .interactiveFrostTouch(
                        shape = CircleShape,
                        spotlightColor = activeColor,
                    ),
            ) {
                val totalWidthPx = with(density) { maxWidth.toPx() }
                val tabCount = primaryItems.size
                val slotWidthDp = maxWidth / tabCount
                val slotWidthPx = totalWidthPx / tabCount

                var isDragging by remember { mutableStateOf(false) }
                var dragX by remember { mutableFloatStateOf(0f) }
                var dragFraction by remember { mutableFloatStateOf(settledMainSlot.coerceAtLeast(0).toFloat()) }
                var dragVelocity by remember { mutableFloatStateOf(0f) }
                var lastHapticSlot by remember { mutableIntStateOf(settledMainSlot.coerceAtLeast(0)) }

                val animatedFraction by animateFloatAsState(
                    targetValue = if (isDragging) dragFraction else settledMainSlot.coerceAtLeast(0).toFloat(),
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
                    label = "NeoQnNavDragFraction",
                )

                val lensProgress by animateFloatAsState(
                    targetValue = if (isDragging) 1f else 0f,
                    animationSpec = spring(
                        dampingRatio = 0.72f,
                        stiffness = if (isDragging) Spring.StiffnessMedium else Spring.StiffnessMediumLow,
                    ),
                    label = "KototoroWateryLensProgress",
                )

                val stretchFactor by animateFloatAsState(
                    targetValue = if (isDragging && !glassStyle.performanceMode) {
                        (abs(dragVelocity) / 28f).coerceIn(0f, 0.16f)
                    } else {
                        0f
                    },
                    animationSpec = spring(
                        dampingRatio = 0.62f,
                        stiffness = Spring.StiffnessMedium,
                    ),
                    label = "KototoroWateryLensStretch",
                )

                // Compute smooth per-tab weights: active tab expands into NeoQN icon+label pill
                // when settled; smoothly normalizes to equal slots while dragging so the lens
                // lines up precisely over every icon.
                val weightList = primaryItems.indices.map { idx ->
                    val targetWeight = when {
                        isDragging || settledMainSlot < 0 -> 1f
                        idx == settledMainSlot -> 2.15f
                        else -> 0.88f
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
                        .pointerInput(tabCount, totalWidthPx, glassStyle.tactileResponse) {
                            detectHorizontalDragGestures(
                                onDragStart = { startOffset ->
                                    dragX = startOffset.x.coerceIn(0f, totalWidthPx)
                                    val nextFraction = kototoroNavFractionForOffset(
                                        offsetX = dragX,
                                        totalWidthPx = totalWidthPx,
                                        tabCount = tabCount,
                                    )
                                    dragFraction = nextFraction
                                    dragVelocity = 0f
                                    isDragging = true
                                    val slot = nextFraction.roundToInt().coerceIn(0, primaryItems.lastIndex)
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
                                    dragVelocity = dragVelocity * 0.55f + dragAmount * 0.45f
                                    val nextFraction = kototoroNavFractionForOffset(
                                        offsetX = dragX,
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
                                },
                                onDragEnd = {
                                    val targetIndex = dragFraction.roundToInt().coerceIn(0, primaryItems.lastIndex)
                                    isDragging = false
                                    dragVelocity = 0f
                                    lastHapticSlot = targetIndex
                                    onSelectDestination(primaryItems[targetIndex].destinationId)
                                },
                                onDragCancel = {
                                    isDragging = false
                                    dragVelocity = 0f
                                },
                            )
                        },
                ) {
                    // Tab row (NeoQN expanding active pill + compact inactive icons)
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        primaryItems.forEachIndexed { index, item ->
                            val isSelected = !isDragging && index == settledMainSlot
                            val proximity = if (isDragging) {
                                (1f - abs(animatedFraction - index)).coerceIn(0f, 1f)
                            } else if (isSelected) {
                                1f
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
                                isDragging -> lerp(inactiveColor, activeColor, proximity)
                                isSelected -> activeContentColor
                                else -> inactiveColor
                            }
                            val interactionSource = remember { MutableInteractionSource() }

                            Box(
                                modifier = Modifier
                                    .weight(weightList[index])
                                    .fillMaxHeight()
                                    .padding(vertical = 7.dp, horizontal = 2.dp)
                                    .graphicsLayer {
                                        val iconLift = if (isDragging) proximity * 0.16f else 0f
                                        scaleX = 1f + iconLift
                                        scaleY = 1f + iconLift
                                    }
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = interactionSource,
                                        indication = null,
                                    ) {
                                        if (glassStyle.tactileResponse) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        lastHapticSlot = index
                                        onSelectDestination(item.destinationId)
                                    }
                                    .drawBehind {
                                        if (activePillProgress > 0.02f) {
                                            val corner = size.height / 2f
                                            // NeoQN vivid crystal pill behind active icon + label
                                            drawRoundRect(
                                                brush = Brush.verticalGradient(
                                                    colors = listOf(
                                                        activeColor.copy(alpha = 0.96f * activePillProgress),
                                                        lerp(activeColor, Color(0xFF0B1220), 0.14f)
                                                            .copy(alpha = 0.90f * activePillProgress),
                                                    )
                                                ),
                                                cornerRadius = CornerRadius(corner, corner),
                                            )
                                            // Top luminous liquid-glass highlight sheen
                                            drawRoundRect(
                                                brush = Brush.verticalGradient(
                                                    colors = listOf(
                                                        Color.White.copy(alpha = 0.42f * activePillProgress),
                                                        Color.White.copy(alpha = 0.06f * activePillProgress),
                                                        Color.Transparent,
                                                    ),
                                                    startY = 0f,
                                                    endY = size.height * 0.55f,
                                                ),
                                                cornerRadius = CornerRadius(corner, corner),
                                            )
                                            // Crisp specular rim highlight
                                            drawRoundRect(
                                                brush = Brush.linearGradient(
                                                    colors = listOf(
                                                        Color.White.copy(alpha = 0.62f * activePillProgress),
                                                        Color(0xFFB8ECFF).copy(alpha = 0.30f * activePillProgress),
                                                        Color.White.copy(alpha = 0.16f * activePillProgress),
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
                                    modifier = Modifier.padding(horizontal = if (activePillProgress > 0.2f) 10.dp else 0.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (isDragging && proximity > 0.20f) {
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        Brush.radialGradient(
                                                            colors = listOf(
                                                                activeColor.copy(alpha = 0.28f * proximity),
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
                                            modifier = Modifier.size(21.dp),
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
                                    if (activePillProgress > 0.18f) {
                                        Spacer(modifier = Modifier.width((6f * activePillProgress).dp))
                                        Text(
                                            text = stringResource(item.labelRes),
                                            color = tint.copy(alpha = activePillProgress),
                                            fontSize = 13.sp,
                                            lineHeight = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Clip,
                                            modifier = Modifier.graphicsLayer {
                                                alpha = activePillProgress
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Kototoro watery / illusory magnifying crystal drag lens overlay
                    if (lensProgress > 0.01f) {
                        val lensWidthDp = (slotWidthDp + 4.dp).coerceAtLeast(60.dp)
                        val lensInsetPx = with(density) { 2.dp.toPx() }
                        val lensOffsetX = (animatedFraction * slotWidthPx - lensInsetPx).roundToInt()

                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .offset { IntOffset(x = lensOffsetX, y = 0) }
                                .width(lensWidthDp)
                                .height(54.dp)
                                .graphicsLayer {
                                    alpha = lensProgress
                                    val lift = 1f + 0.10f * lensProgress
                                    scaleX = lift + stretchFactor * 0.7f
                                    scaleY = (lift - stretchFactor * 0.35f).coerceAtLeast(1f)
                                    translationY = -1.dp.toPx() * lensProgress
                                }
                                .drawBehind {
                                    val corner = size.height / 2f
                                    // Soft inner watery caustic refraction tint
                                    drawRoundRect(
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                Color.White.copy(alpha = 0.24f),
                                                Color(0xFFA8EBFF).copy(alpha = 0.14f),
                                                activeColor.copy(alpha = 0.18f),
                                                Color.Transparent,
                                            ),
                                            center = Offset(size.width * 0.5f, size.height * 0.48f),
                                            radius = size.width * 0.62f,
                                        ),
                                        cornerRadius = CornerRadius(corner, corner),
                                    )
                                    // Glossy upper specular crescent highlight (liquid droplet dome)
                                    drawRoundRect(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(
                                                Color.White.copy(alpha = 0.58f),
                                                Color.White.copy(alpha = 0.16f),
                                                Color.Transparent,
                                            ),
                                            startY = 0f,
                                            endY = size.height * 0.46f,
                                        ),
                                        topLeft = Offset(3.dp.toPx(), 1.5.dp.toPx()),
                                        size = Size(
                                            (size.width - 6.dp.toPx()).coerceAtLeast(0f),
                                            (size.height * 0.46f).coerceAtLeast(0f),
                                        ),
                                        cornerRadius = CornerRadius(corner, corner),
                                    )
                                    // Prismatic / chromatic edge ring shimmer
                                    drawRoundRect(
                                        brush = Brush.linearGradient(
                                            colors = listOf(
                                                Color.White.copy(alpha = 0.92f),
                                                Color(0xFF9BE7FF).copy(alpha = 0.78f),
                                                activeColor.copy(alpha = 0.68f),
                                                Color(0xFFD9C7FF).copy(alpha = 0.62f),
                                                Color.White.copy(alpha = 0.72f),
                                            ),
                                            start = Offset(0f, 0f),
                                            end = Offset(size.width, size.height),
                                        ),
                                        cornerRadius = CornerRadius(corner, corner),
                                        style = Stroke(width = 1.6.dp.toPx()),
                                    )
                                    // Fine bottom bounce glint
                                    drawRoundRect(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                Color(0xFFB5ECFF).copy(alpha = 0.34f),
                                            ),
                                            startY = size.height * 0.55f,
                                            endY = size.height,
                                        ),
                                        cornerRadius = CornerRadius(corner, corner),
                                        style = Stroke(width = 0.85.dp.toPx()),
                                    )
                                },
                        )
                    }
                }
            }

            // Right detached circular floating Settings button (NeoQN style + Zangetsu glass)
            val settingsInteraction = remember { MutableInteractionSource() }
            val settingsGlow by animateFloatAsState(
                targetValue = if (isSettingsActive) 1f else 0f,
                animationSpec = spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMediumLow),
                label = "NeoQnSettingsGlow",
            )
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .glassPressScale(settingsInteraction, pressedScale = 0.92f)
                    .liquidGlass(
                        shape = CircleShape,
                        containerAlpha = dockAlpha,
                        tint = if (isSettingsActive) activeColor.copy(alpha = 0.28f) else activeColor.copy(alpha = 0.04f),
                        borderAlpha = if (isSettingsActive) 0.42f else maxOf(glassStyle.borderAlpha, 0.26f),
                        accentGlow = true,
                    )
                    .interactiveFrostTouch(
                        shape = CircleShape,
                        spotlightColor = activeColor,
                    )
                    .drawBehind {
                        if (settingsGlow > 0.02f) {
                            val pad = 6.dp.toPx()
                            val innerRadius = ((size.minDimension / 2f) - pad).coerceAtLeast(8f)
                            drawCircle(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        activeColor.copy(alpha = 0.94f * settingsGlow),
                                        lerp(activeColor, Color(0xFF0B1220), 0.14f)
                                            .copy(alpha = 0.86f * settingsGlow),
                                    )
                                ),
                                radius = innerRadius,
                            )
                            drawCircle(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.42f * settingsGlow),
                                        Color.Transparent,
                                    ),
                                    startY = pad,
                                    endY = size.height * 0.52f,
                                ),
                                radius = innerRadius,
                            )
                        }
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
