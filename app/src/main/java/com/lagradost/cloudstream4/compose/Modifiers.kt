package com.lagradost.cloudstream4.compose

import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.PopupProperties
import kotlin.math.roundToInt

@Immutable
data class GlassStyleConfig(
    val cornerRadiusDp: Int = 18,
    val containerAlpha: Float = 0.80f,
    val glassBlurPercent: Int = 55,
    val borderAlpha: Float = 0.14f,
    val accentGlow: Boolean = false,
    val compactDensity: Boolean = false,
    val borderStyle: String = "subtle",
    val performanceMode: Boolean = false,
    val coverAuraGlow: Boolean = true,
    val tactileResponse: Boolean = true,
    val accentGradientEnabled: Boolean = false,
    val accentGradientEndColor: Color = Color.Unspecified,
    val navSelectedColor: Color = Color.Unspecified,
    val fontScalePercent: Int = 100,
    val hasWallpaper: Boolean = false,
)

val LocalGlassStyle = staticCompositionLocalOf { GlassStyleConfig() }

// no dimens.xml allowed in compose :/
fun RoundedShape() = RoundedCornerShape(14.dp)

fun PosterShape() = RoundedCornerShape(16.dp)

fun PillShape() = CircleShape

/**
 * Smooth stadium/elliptical row shape that stays pill-rounded on compact rows
 * while preventing awkward corner pinching on taller multi-line cards.
 */
fun OvalRowShape(maxRadius: Dp = 32.dp) = RoundedCornerShape(maxRadius)

@Composable
fun GlassCardShape() = RoundedCornerShape(LocalGlassStyle.current.cornerRadiusDp.dp)

/**
 * Lightweight compositor-only spring press compression for crystal-glass pills and rows.
 */
@Composable
fun Modifier.glassPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.968f,
): Modifier {
    val style = LocalGlassStyle.current
    if (style.performanceMode) return this
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "GlassPressScale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Passive optical frosted-glass touch spotlight that tracks press and drag coordinates
 * on PointerEventPass.Initial without consuming events — so HorizontalPager tab swipes
 * and LazyColumn/LazyVerticalGrid scrolling remain completely unobstructed while every
 * crystal-glass row shimmers dynamically beneath the user's finger.
 */
@Composable
fun Modifier.interactiveFrostTouch(
    enabled: Boolean = true,
    spotlightColor: Color = Color.Unspecified,
    shape: Shape? = null,
): Modifier {
    val style = LocalGlassStyle.current
    if (!enabled || style.performanceMode) return this

    val isLightSurface = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val resolvedTint = when {
        spotlightColor != Color.Unspecified -> spotlightColor
        isLightSurface -> Color.White
        else -> MaterialTheme.colorScheme.primary
    }

    var touchActive by remember { mutableStateOf(false) }
    var touchOffset by remember { mutableStateOf(Offset.Unspecified) }

    val glowAlpha by animateFloatAsState(
        targetValue = if (touchActive) (if (isLightSurface) 0.28f else 0.20f) else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = if (touchActive) Spring.StiffnessHigh else Spring.StiffnessMediumLow,
        ),
        label = "FrostTouchGlowAlpha",
    )
    val liftVeilAlpha by animateFloatAsState(
        targetValue = if (touchActive) (if (isLightSurface) 0.14f else 0.065f) else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "FrostTouchVeilAlpha",
    )

    return this
        .pointerInput(enabled) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val firstActive = event.changes.firstOrNull { it.pressed }
                    if (firstActive != null) {
                        touchOffset = firstActive.position
                        if (!touchActive) touchActive = true
                    } else if (touchActive) {
                        touchActive = false
                    }
                }
            }
        }
        .drawWithContent {
            drawContent()
            if (liftVeilAlpha > 0.003f) {
                // Soft optical frost lift across the whole glass plane while pressed/dragged
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = liftVeilAlpha * 1.15f),
                            resolvedTint.copy(alpha = liftVeilAlpha * 0.35f),
                            Color.White.copy(alpha = liftVeilAlpha * 0.22f),
                        ),
                    )
                )
            }
            if (glowAlpha > 0.004f && touchOffset != Offset.Unspecified) {
                val wideRadius = (maxOf(size.width, size.height) * 0.62f).coerceAtLeast(64f)
                val coreRadius = (minOf(size.width, size.height) * 0.52f).coerceAtLeast(28f)
                // Wide diffused frost bloom
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            resolvedTint.copy(alpha = glowAlpha * 0.56f),
                            Color.White.copy(alpha = glowAlpha * 0.22f),
                            Color.Transparent,
                        ),
                        center = touchOffset,
                        radius = wideRadius,
                    )
                )
                // Tight crisp specular caustic core under the finger
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = glowAlpha * 0.92f),
                            Color.White.copy(alpha = glowAlpha * 0.28f),
                            Color.Transparent,
                        ),
                        center = touchOffset,
                        radius = coreRadius,
                    )
                )
                // Reactive curved glass-rim flare nearest the finger when shape is supplied
                if (shape != null) {
                    val strokePx = 1.25.dp.toPx()
                    val half = strokePx / 2f
                    if (size.width > strokePx * 2f && size.height > strokePx * 2f) {
                        val rimOutline = shape.createOutline(
                            Size(size.width - strokePx, size.height - strokePx),
                            layoutDirection,
                            this,
                        )
                        drawContext.canvas.save()
                        drawContext.canvas.translate(half, half)
                        drawOutline(
                            outline = rimOutline,
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = (glowAlpha * 2.1f).coerceAtMost(0.62f)),
                                    resolvedTint.copy(alpha = (glowAlpha * 1.1f).coerceAtMost(0.36f)),
                                    Color.Transparent,
                                ),
                                center = touchOffset,
                                radius = (wideRadius * 0.72f).coerceAtLeast(48f),
                            ),
                            style = Stroke(width = strokePx),
                        )
                        drawContext.canvas.restore()
                    }
                }
            }
        }
}

@Composable
fun Modifier.editorialCard(
    shape: Shape = GlassCardShape(),
    tone: Int = 0,
    borderAlpha: Float = 0.085f,
    containerColor: Color = Color.Unspecified,
): Modifier {
    val style = LocalGlassStyle.current
    if (style.hasWallpaper) {
        return liquidGlass(
            shape = shape,
            containerAlpha = (style.containerAlpha * 0.72f).coerceIn(0.42f, 0.78f),
            borderAlpha = maxOf(style.borderAlpha, borderAlpha),
            accentGlow = false,
        )
    }
    val base = when {
        containerColor != Color.Unspecified -> containerColor
        tone <= 0 -> MaterialTheme.colorScheme.surfaceContainerLow
        tone == 1 -> MaterialTheme.colorScheme.surfaceContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val outlineColor = MaterialTheme.colorScheme.onBackground.copy(alpha = borderAlpha.coerceIn(0f, 0.25f))
    return this
        .clip(shape)
        .background(base, shape)
        .let { mod ->
            if (style.borderStyle == "none" || borderAlpha <= 0.005f) mod
            else mod.border(0.75.dp, outlineColor, shape)
        }
}

@Composable
fun Modifier.recessedTrack(
    shape: Shape = PillShape(),
    alpha: Float = 0.75f,
    borderAlpha: Float? = null,
): Modifier {
    val style = LocalGlassStyle.current
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val trackColor = if (style.hasWallpaper) {
        MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = (style.containerAlpha * 0.62f).coerceIn(0.32f, 0.72f))
    } else if (isLight) {
        MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = alpha)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f)
    }
    val resolvedBorderAlpha = borderAlpha ?: if (isLight) 0.09f else 0.10f
    val borderColor = MaterialTheme.colorScheme.onBackground.copy(alpha = resolvedBorderAlpha)
    return this
        .clip(shape)
        .background(trackColor, shape)
        .border(0.75.dp, borderColor, shape)
}

@Composable
fun Modifier.elevatedGlass(
    shape: Shape = GlassCardShape(),
    tint: Color = Color.Unspecified,
    accentGlow: Boolean = false,
): Modifier {
    val style = LocalGlassStyle.current
    val resolvedAlpha = if (style.hasWallpaper) {
        (style.containerAlpha * 0.56f).coerceIn(0.28f, 0.68f)
    } else {
        (style.containerAlpha * 0.90f).coerceIn(0.68f, 0.92f)
    }
    return liquidGlass(
        shape = shape,
        containerAlpha = resolvedAlpha,
        borderAlpha = maxOf(style.borderAlpha, 0.16f),
        accentGlow = accentGlow,
        tint = tint,
    )
}

@Composable
fun Modifier.liquidGlass(
    shape: Shape = GlassCardShape(),
    containerAlpha: Float = LocalGlassStyle.current.containerAlpha,
    borderAlpha: Float = LocalGlassStyle.current.borderAlpha,
    accentGlow: Boolean = LocalGlassStyle.current.accentGlow,
    drawBorder: Boolean = true,
    tint: Color = Color.Unspecified,
): Modifier {
    val style = LocalGlassStyle.current
    val blurFactor = (style.glassBlurPercent.coerceIn(0, 100)) / 100f
    val hasCustomTint = tint != Color.Unspecified && tint != Color.Transparent
    val clampedAlpha = if (style.performanceMode) {
        containerAlpha.coerceIn(0.84f, 0.99f)
    } else {
        val frostShift = if (style.hasWallpaper) blurFactor * 0.07f else blurFactor * 0.02f
        (containerAlpha + frostShift).coerceIn(0.32f, 0.99f)
    }
    val clampedBorder = borderAlpha.coerceIn(0f, 0.42f)
    val isLightSurface = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val rawContainer = MaterialTheme.colorScheme.surfaceContainer
    // Neutral obsidian-graphite / smokey crystal lift instead of washing every surface blue
    val liftedSubstrate = if (!isLightSurface && rawContainer.luminance() < 0.08f) {
        val neutralFrost = if (style.hasWallpaper) Color(0xFFD6DCE8) else Color(0xFF282B33)
        val lift = if (style.hasWallpaper) {
            (0.055f + blurFactor * 0.05f).coerceIn(0.04f, 0.11f)
        } else {
            (0.18f + blurFactor * 0.18f).coerceIn(0.14f, 0.36f)
        }
        lerp(rawContainer, neutralFrost, lift)
    } else {
        rawContainer
    }
    val frostedSubstrate = if (hasCustomTint) {
        lerp(liftedSubstrate, tint.copy(alpha = 1f), (tint.alpha.coerceIn(0.06f, 0.45f)) * 0.68f)
    } else {
        liftedSubstrate
    }
    val containerBase = frostedSubstrate.copy(alpha = clampedAlpha)
    val primary = MaterialTheme.colorScheme.primary
    val onBackground = MaterialTheme.colorScheme.onBackground
    val secondaryAccent = if (style.accentGradientEnabled && style.accentGradientEndColor != Color.Unspecified) {
        style.accentGradientEndColor
    } else {
        MaterialTheme.colorScheme.secondary
    }

    if (style.performanceMode) {
        val flatBorder = when (style.borderStyle) {
            "none" -> Color.Transparent
            "neon", "glow", "gradient" -> primary.copy(alpha = maxOf(0.28f, clampedBorder))
            else -> onBackground.copy(alpha = clampedBorder * 0.85f)
        }
        return this
            .clip(shape)
            .background(containerBase, shape)
            .let { base ->
                if (drawBorder && flatBorder != Color.Transparent && clampedBorder > 0.005f) {
                    base.border(1.dp, flatBorder, shape)
                } else {
                    base
                }
            }
    }

    val effectiveBorderStyle = style.borderStyle
    val drawSheen = blurFactor > 0.04f ||
        accentGlow ||
        effectiveBorderStyle == "glow" ||
        effectiveBorderStyle == "subtle" ||
        effectiveBorderStyle == "gradient"
    val frostAlpha = if (isLightSurface) {
        (0.18f + blurFactor * 0.16f).coerceIn(0f, 0.34f)
    } else {
        (0.048f + blurFactor * 0.082f).coerceIn(0f, 0.14f)
    }
    val sheenColor = when {
        accentGlow && isLightSurface -> primary.copy(alpha = (0.07f + blurFactor * 0.06f).coerceAtMost(0.14f))
        accentGlow -> primary.copy(alpha = (0.078f + blurFactor * 0.072f).coerceAtMost(0.15f))
        isLightSurface -> Color.White.copy(alpha = (0.34f + blurFactor * 0.22f).coerceAtMost(0.56f))
        else -> Color.White.copy(alpha = (0.072f + blurFactor * 0.088f).coerceAtMost(0.16f))
    }

    return this
        .clip(shape)
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val sheenBrush = if (drawSheen) {
                Brush.verticalGradient(
                    colors = listOf(
                        sheenColor,
                        Color.White.copy(alpha = frostAlpha * 0.42f),
                        Color.Transparent,
                    ),
                    startY = 0f,
                    endY = (size.height * (0.40f + blurFactor * 0.18f)).coerceAtLeast(24.dp.toPx()),
                )
            } else {
                null
            }

            // Soft diagonal optical refraction wash across the curved glass plane
            val refractionBrush = if (blurFactor > 0.06f) {
                val diagStart = when {
                    accentGlow || effectiveBorderStyle == "gradient" || effectiveBorderStyle == "glow" ->
                        primary.copy(alpha = (0.05f * blurFactor).coerceAtMost(0.07f))
                    isLightSurface -> Color.White.copy(alpha = (0.14f * blurFactor).coerceAtMost(0.18f))
                    else -> Color.White.copy(alpha = (0.038f * blurFactor).coerceAtMost(0.055f))
                }
                val diagEnd = secondaryAccent.copy(alpha = (0.038f * blurFactor).coerceAtMost(0.056f))
                Brush.linearGradient(
                    colors = listOf(
                        diagStart,
                        Color.Transparent,
                        diagEnd,
                    ),
                )
            } else {
                null
            }

            val strokeWidthPx = when (effectiveBorderStyle) {
                "neon" -> 1.25.dp.toPx()
                "gradient", "glow" -> 1.1.dp.toPx()
                else -> 0.85.dp.toPx()
            }
            val halfStroke = strokeWidthPx / 2f
            val outerStrokeOutline = if (size.width > strokeWidthPx * 2f && size.height > strokeWidthPx * 2f) {
                shape.createOutline(
                    Size(size.width - strokeWidthPx, size.height - strokeWidthPx),
                    layoutDirection,
                    this,
                )
            } else {
                null
            }
            val innerInset = strokeWidthPx + 0.6.dp.toPx()
            val innerMeniscusOutline = if (size.width > innerInset * 4f && size.height > innerInset * 4f) {
                shape.createOutline(
                    Size(size.width - innerInset * 2f, size.height - innerInset * 2f),
                    layoutDirection,
                    this,
                )
            } else {
                null
            }

            val topRimHighlight = if (isLightSurface) {
                Color.White.copy(alpha = (0.50f + blurFactor * 0.22f).coerceAtMost(0.74f))
            } else {
                Color.White.copy(
                    alpha = (clampedBorder * 0.95f + 0.08f + blurFactor * 0.09f).coerceAtMost(0.38f)
                )
            }
            val bottomBounceRim = if (accentGlow) {
                primary.copy(alpha = (0.14f + blurFactor * 0.09f).coerceAtMost(0.26f))
            } else if (isLightSurface) {
                onBackground.copy(alpha = (clampedBorder * 0.44f + 0.04f).coerceAtMost(0.16f))
            } else {
                Color.White.copy(alpha = (0.028f + blurFactor * 0.042f).coerceAtMost(0.085f))
            }

            val borderBrush: Brush? = when {
                !drawBorder -> null
                effectiveBorderStyle == "none" -> null
                effectiveBorderStyle == "gradient" -> Brush.linearGradient(
                    colors = listOf(
                        topRimHighlight,
                        primary.copy(alpha = maxOf(0.42f, clampedBorder)),
                        secondaryAccent.copy(alpha = maxOf(0.34f, clampedBorder * 0.85f)),
                        bottomBounceRim,
                    )
                )

                effectiveBorderStyle == "neon" -> SolidColor(
                    primary.copy(alpha = maxOf(0.62f, clampedBorder + 0.18f).coerceAtMost(0.88f))
                )

                effectiveBorderStyle == "glow" || accentGlow -> Brush.verticalGradient(
                    colors = listOf(
                        topRimHighlight,
                        primary.copy(alpha = maxOf(0.32f, clampedBorder)),
                        onBackground.copy(alpha = clampedBorder * 0.24f),
                        bottomBounceRim,
                    ),
                    startY = 0f,
                    endY = size.height.coerceAtLeast(1f),
                )

                clampedBorder > 0.005f -> Brush.verticalGradient(
                    colors = listOf(
                        topRimHighlight,
                        onBackground.copy(alpha = clampedBorder * (if (isLightSurface) 0.44f else 0.46f)),
                        onBackground.copy(alpha = clampedBorder * 0.18f),
                        bottomBounceRim,
                    ),
                    startY = 0f,
                    endY = size.height.coerceAtLeast(1f),
                )

                else -> null
            }

            // Recessed top-only meniscus highlight sitting cleanly inside the outer rim (never colliding)
            val innerSpecularBrush = if (drawBorder && effectiveBorderStyle != "none" && blurFactor > 0.12f && innerMeniscusOutline != null) {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(
                            alpha = if (isLightSurface) {
                                (0.28f + blurFactor * 0.20f).coerceAtMost(0.48f)
                            } else {
                                (0.075f + blurFactor * 0.105f).coerceAtMost(0.19f)
                            }
                        ),
                        Color.Transparent,
                    ),
                    startY = 0f,
                    endY = (size.height * 0.24f).coerceAtLeast(12.dp.toPx()),
                )
            } else {
                null
            }

            onDrawBehind {
                drawOutline(outline = outline, color = containerBase)
                if (refractionBrush != null) {
                    drawOutline(outline = outline, brush = refractionBrush)
                }
                if (sheenBrush != null) {
                    drawOutline(outline = outline, brush = sheenBrush)
                }
                if (innerSpecularBrush != null && innerMeniscusOutline != null) {
                    drawContext.canvas.save()
                    drawContext.canvas.translate(innerInset, innerInset)
                    drawOutline(
                        outline = innerMeniscusOutline,
                        brush = innerSpecularBrush,
                        style = Stroke(width = 0.75.dp.toPx()),
                    )
                    drawContext.canvas.restore()
                }
                if (borderBrush != null) {
                    if (outerStrokeOutline != null) {
                        drawContext.canvas.save()
                        drawContext.canvas.translate(halfStroke, halfStroke)
                        drawOutline(
                            outline = outerStrokeOutline,
                            brush = borderBrush,
                            style = Stroke(width = strokeWidthPx),
                        )
                        drawContext.canvas.restore()
                    } else {
                        drawOutline(
                            outline = outline,
                            brush = borderBrush,
                            style = Stroke(width = strokeWidthPx),
                        )
                    }
                }
            }
        }
}

@Composable
fun Modifier.rounded(): Modifier =
    clip(RoundedShape())


@Composable
fun Modifier.circle(): Modifier =
    clip(CircleShape)

@Composable
fun Modifier.circleBorder(size: Dp): Modifier =
    this.size(size)
        .border(
            2.dp,
            MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f),
            CircleShape
        )
        .circle()


/**
 * If we should have outlines on items when focused by default, this should be false for desktop
 * as we do not use a dpad for that
 * */
val LocalFocusOutlineDefault: ProvidableCompositionLocal<Boolean> =
    staticCompositionLocalOf { true }

@Composable
fun Modifier.focusOutline(
    enabled: Boolean = LocalFocusOutlineDefault.current,
    shape: Shape = RoundedShape()
): Modifier {
    if (!enabled) return this

    var hasFocus by remember { mutableStateOf(false) }

    return this.onFocusChanged { newFocus ->
        hasFocus = newFocus.isFocused
    }.whiteOutline(hasFocus = hasFocus, shape = shape)
}

@Composable
fun Modifier.whiteOutline(hasFocus: Boolean, shape: Shape = RoundedShape()): Modifier {
    return if (hasFocus) {
        this.border(
            width = 1.dp,
            color = MaterialTheme.colorScheme.onBackground,
            shape = shape
        )
    } else {
        this
    }
}

/**
 * Enables genuine hardware background blur behind Compose Dialog / AlertDialog / ModalBottomSheet
 * windows on Android 12+ (API 31+) when blur is enabled and Performance Mode is off.
 */
@Composable
fun EnableDialogWindowBlur(
    blurDp: Int = 26,
    dimAmount: Float = 0.44f,
) {
    val style = LocalGlassStyle.current
    val view = LocalView.current
    val density = LocalDensity.current
    val blurPx = remember(blurDp, style.glassBlurPercent, style.performanceMode, density) {
        if (style.performanceMode || style.glassBlurPercent <= 0) 0
        else with(density) { (blurDp * (0.55f + 0.45f * (style.glassBlurPercent / 100f))).dp.toPx().roundToInt().coerceIn(8, 120) }
    }

    DisposableEffect(view, blurPx, dimAmount) {
        val window = (view.parent as? DialogWindowProvider)?.window
        if (window != null) {
            runCatching {
                window.setDimAmount(dimAmount)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurPx > 0) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    val params = window.attributes
                    params.blurBehindRadius = blurPx
                    window.attributes = params
                    window.setBackgroundBlurRadius(blurPx)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    window.setBackgroundBlurRadius(0)
                }
            }
        }
        onDispose { }
    }
}

/**
 * Applies genuine RenderEffect Compose blur on API 31+ while cleanly degrading on API 23-30
 * or when Performance Mode is enabled.
 */
@Composable
fun Modifier.applyBlurCompat(
    radiusDp: Dp,
    enabled: Boolean = true,
): Modifier {
    val style = LocalGlassStyle.current
    if (!enabled || style.performanceMode || style.glassBlurPercent <= 0 || radiusDp <= 0.dp) {
        return this
    }
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val scaled = radiusDp * (0.5f + 0.5f * (style.glassBlurPercent.coerceIn(0, 100) / 100f))
        this.blur(scaled)
    } else {
        this
    }
}

/**
 * Subtle optical depth recession + frosted blur for sibling rows while an adjacent crystal pane
 * is actively dragged across the list.
 */
@Composable
fun Modifier.crystalSiblingDepth(
    siblingDragProgress: Float,
): Modifier {
    val style = LocalGlassStyle.current
    val p = siblingDragProgress.coerceIn(0f, 1f)
    if (p <= 0.02f || style.performanceMode) return this
    val animated by animateFloatAsState(
        targetValue = p,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "CrystalSiblingDepth",
    )
    if (animated <= 0.01f) return this
    return this
        .graphicsLayer {
            val scale = 1f - 0.014f * animated
            scaleX = scale
            scaleY = scale
            alpha = 1f - 0.18f * animated
        }
        .applyBlurCompat(radiusDp = (3.4f * animated).dp)
}

/**
 * Dynamic frosted refraction & luminous glass-edge glow during horizontal/vertical row drag
 * so Library, History, and Updates rows feel like sliding suspended crystal panes.
 */
@Composable
fun Modifier.crystalDragHighlight(
    dragProgress: Float,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    shape: Shape = OvalRowShape(26.dp),
    dragDirection: Float = 1f,
): Modifier {
    val style = LocalGlassStyle.current
    val p = dragProgress.coerceIn(0f, 1f)
    if (p <= 0.01f || style.performanceMode) return this
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f

    return this.drawWithContent {
        drawContent()
        val strokePx = (1.25f + 0.75f * p).dp.toPx()
        val outline = shape.createOutline(size, layoutDirection, this)
        val sweepShift = (dragDirection.coerceIn(-1f, 1f) * 0.25f * p)
        val startX = (size.width * (0.15f + sweepShift)).coerceIn(0f, size.width)
        val endX = (size.width * (0.95f + sweepShift)).coerceIn(0f, size.width)
        // Translucent frosted refraction sheen sweeping across the sliding pane
        drawOutline(
            outline = outline,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = (if (isLight) 0.28f else 0.14f) * p),
                    accentColor.copy(alpha = 0.11f * p),
                    Color.Transparent,
                ),
                start = Offset(startX, 0f),
                end = Offset(endX, size.height),
            )
        )
        // Crisp luminous rim bevel while lifted
        drawOutline(
            outline = outline,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = (if (isLight) 0.62f else 0.40f) * p),
                    accentColor.copy(alpha = 0.56f * p),
                    accentColor.copy(alpha = 0.20f * p),
                )
            ),
            style = Stroke(width = strokePx),
        )
    }
}

@Composable
fun crystalDialogContainerColor(alpha: Float? = null): Color {
    val style = LocalGlassStyle.current
    val blurFactor = (style.glassBlurPercent.coerceIn(0, 100)) / 100f
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val raw = MaterialTheme.colorScheme.surfaceContainerHigh
    val lifted = if (!isLight && raw.luminance() < 0.09f) {
        lerp(raw, Color(0xFFB8C9E8), (0.07f + blurFactor * 0.05f).coerceIn(0.05f, 0.12f))
    } else {
        raw
    }
    val resolvedAlpha = alpha ?: if (style.performanceMode) {
        0.96f
    } else {
        style.containerAlpha.coerceIn(0.84f, 0.96f)
    }
    return lifted.copy(alpha = resolvedAlpha)
}

/**
 * Rounded frosted-glass dropdown menu wrapper compatible across Material3 versions.
 */
@Composable
fun CrystalDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 4.dp),
    properties: PopupProperties = PopupProperties(focusable = true),
    content: @Composable ColumnScope.() -> Unit,
) {
    val menuContainer = crystalDialogContainerColor(alpha = 0.95f)
    MaterialTheme(
        shapes = MaterialTheme.shapes.copy(extraSmall = RoundedCornerShape(20.dp)),
        colorScheme = MaterialTheme.colorScheme.copy(
            surfaceContainer = menuContainer,
            surface = menuContainer,
        ),
    ) {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismissRequest,
            modifier = modifier.border(
                width = 0.85.dp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.14f),
                shape = RoundedCornerShape(20.dp),
            ),
            offset = offset,
            properties = properties,
            content = content,
        )
    }
}

