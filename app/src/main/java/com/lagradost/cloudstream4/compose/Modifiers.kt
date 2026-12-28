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
        targetValue = if (touchActive) {
            when {
                ExperimentalCrystalGlass.ENABLED && isLightSurface -> 0.30f
                ExperimentalCrystalGlass.ENABLED -> 0.24f
                isLightSurface -> 0.24f
                else -> 0.18f
            }
        } else {
            0f
        },
        animationSpec = spring(
            dampingRatio = if (ExperimentalCrystalGlass.ENABLED) 0.72f else Spring.DampingRatioNoBouncy,
            stiffness = if (touchActive) Spring.StiffnessHigh else Spring.StiffnessMediumLow,
        ),
        label = "FrostTouchGlowAlpha",
    )

    val clippedSelf = if (ExperimentalCrystalGlass.ENABLED && shape != null) this.clip(shape) else this
    return clippedSelf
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
            if (glowAlpha > 0.004f && touchOffset != Offset.Unspecified) {
                val wideRadius = (maxOf(size.width, size.height) * 0.62f).coerceAtLeast(72f)
                if (ExperimentalCrystalGlass.ENABLED) {
                    // Wide liquid-glass meniscus refraction wash spanning the full glass plane
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = glowAlpha * 0.56f),
                                Color(0xFFA8ECFF).copy(alpha = glowAlpha * 0.28f),
                                resolvedTint.copy(alpha = glowAlpha * 0.22f),
                                Color.Transparent,
                            ),
                            center = touchOffset,
                            radius = wideRadius * 0.92f,
                        )
                    )
                    // Sweeping diagonal optical caustic band tracking horizontal touch position
                    val bandWidth = (size.width * 0.42f).coerceIn(72f, 220f)
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0xFFB5ECFF).copy(alpha = glowAlpha * 0.16f),
                                Color.White.copy(alpha = glowAlpha * 0.36f),
                                resolvedTint.copy(alpha = glowAlpha * 0.18f),
                                Color.Transparent,
                            ),
                            start = Offset(touchOffset.x - bandWidth, 0f),
                            end = Offset(touchOffset.x + bandWidth, size.height),
                        )
                    )
                    // Luminous prismatic specular frame glint centered around the touch coordinate
                    val resolvedShape = shape ?: RoundedCornerShape(16.dp)
                    val rimOutline = resolvedShape.createOutline(size, layoutDirection, this)
                    val rimRadius = (maxOf(size.width, size.height) * 0.56f).coerceIn(84f, 260f)
                    drawOutline(
                        outline = rimOutline,
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (glowAlpha * 2.4f).coerceAtMost(0.92f)),
                                Color(0xFF9BE7FF).copy(alpha = (glowAlpha * 1.5f).coerceAtMost(0.62f)),
                                resolvedTint.copy(alpha = (glowAlpha * 1.15f).coerceAtMost(0.48f)),
                                Color.Transparent,
                            ),
                            center = touchOffset,
                            radius = rimRadius,
                        ),
                        style = Stroke(width = 1.65.dp.toPx()),
                    )
                } else {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = glowAlpha * 0.55f),
                                resolvedTint.copy(alpha = glowAlpha * 0.34f),
                                Color.Transparent,
                            ),
                            center = touchOffset,
                            radius = wideRadius,
                        )
                    )
                }
            }
        }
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
    val exp = ExperimentalCrystalGlass.ENABLED && !style.performanceMode
    val clampedAlpha = if (style.performanceMode) {
        containerAlpha.coerceIn(0.82f, 0.99f)
    } else if (exp) {
        // Zangetsu crystal frost: slightly clearer translucency so blurred covers/text shine through
        val frostShift = if (style.hasWallpaper) blurFactor * 0.05f else blurFactor * 0.03f
        ((containerAlpha * 0.80f) + frostShift).coerceIn(0.24f, 0.92f)
    } else {
        val frostShift = if (style.hasWallpaper) blurFactor * 0.08f else blurFactor * 0.04f
        (containerAlpha + frostShift).coerceIn(0.32f, 0.99f)
    }
    val clampedBorder = borderAlpha.coerceIn(0f, 0.45f)
    val isLightSurface = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val rawContainer = MaterialTheme.colorScheme.surfaceContainer
    val liftedSubstrate = if (!isLightSurface && rawContainer.luminance() < 0.08f) {
        val lift = if (exp) {
            (0.025f + blurFactor * 0.020f).coerceIn(0.02f, 0.05f)
        } else {
            (0.065f + blurFactor * 0.055f).coerceIn(0.05f, 0.12f)
        }
        lerp(rawContainer, if (exp) Color(0xFF1E293B) else Color(0xFFB8C9E8), lift)
    } else {
        rawContainer
    }
    val frostedSubstrate = if (hasCustomTint) {
        lerp(liftedSubstrate, tint.copy(alpha = 1f), (tint.alpha.coerceIn(0.08f, 0.48f)) * 0.72f)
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
    } else if (exp) {
        (0.015f + blurFactor * 0.022f).coerceIn(0f, 0.04f)
    } else {
        (0.048f + blurFactor * 0.082f).coerceIn(0f, 0.14f)
    }
    val sheenColor = when {
        exp && isLightSurface -> Color.White.copy(alpha = (0.30f + blurFactor * 0.14f).coerceAtMost(0.46f))
        exp && accentGlow -> Color.White.copy(alpha = (0.065f + blurFactor * 0.045f).coerceAtMost(0.11f))
        exp -> Color.White.copy(alpha = (0.055f + blurFactor * 0.040f).coerceAtMost(0.095f))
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
                        Color.White.copy(alpha = frostAlpha * 0.28f),
                        Color.Transparent,
                    ),
                    startY = 0f,
                    endY = (size.height * (if (exp) 0.28f else (0.40f + blurFactor * 0.18f))).coerceAtLeast(16.dp.toPx()),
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
            val outerStrokeOutline = if (drawBorder && effectiveBorderStyle != "none" && size.width > strokeWidthPx * 2f && size.height > strokeWidthPx * 2f) {
                shape.createOutline(
                    Size(size.width - strokeWidthPx, size.height - strokeWidthPx),
                    layoutDirection,
                    this,
                )
            } else {
                null
            }

            val topRimHighlight = if (exp) {
                if (isLightSurface) {
                    Color.White.copy(alpha = (0.72f + blurFactor * 0.20f).coerceAtMost(0.92f))
                } else {
                    Color.White.copy(
                        alpha = (clampedBorder * 0.85f + 0.26f + blurFactor * 0.14f).coerceAtMost(0.58f)
                    )
                }
            } else if (isLightSurface) {
                Color.White.copy(alpha = (0.50f + blurFactor * 0.22f).coerceAtMost(0.74f))
            } else {
                Color.White.copy(
                    alpha = (clampedBorder * 0.95f + 0.08f + blurFactor * 0.09f).coerceAtMost(0.38f)
                )
            }
            val bottomBounceRim = if (exp) {
                if (isLightSurface) {
                    Color.White.copy(alpha = (0.30f + blurFactor * 0.12f).coerceAtMost(0.45f))
                } else {
                    Color(0xFFB8ECFF).copy(alpha = (0.14f + blurFactor * 0.10f).coerceAtMost(0.26f))
                }
            } else if (accentGlow) {
                primary.copy(alpha = (0.14f + blurFactor * 0.09f).coerceAtMost(0.26f))
            } else if (isLightSurface) {
                onBackground.copy(alpha = (clampedBorder * 0.44f + 0.04f).coerceAtMost(0.16f))
            } else {
                Color.White.copy(alpha = (0.028f + blurFactor * 0.042f).coerceAtMost(0.085f))
            }

            // Soft recessed optical inner bevel outline for curved crystal depth
            val innerBevelInset = if (exp) (strokeWidthPx * 1.65f) else 0f
            val innerBevelOutline = if (
                exp && drawBorder && effectiveBorderStyle != "none" &&
                size.width > innerBevelInset * 4f && size.height > innerBevelInset * 4f
            ) {
                shape.createOutline(
                    Size(size.width - innerBevelInset * 2f, size.height - innerBevelInset * 2f),
                    layoutDirection,
                    this,
                )
            } else {
                null
            }

            val borderBrush: Brush? = when {
                !drawBorder -> null
                effectiveBorderStyle == "none" -> null
                exp && effectiveBorderStyle == "neon" -> SolidColor(
                    primary.copy(alpha = maxOf(0.62f, clampedBorder + 0.18f).coerceAtMost(0.88f))
                )
                exp && effectiveBorderStyle == "gradient" -> Brush.linearGradient(
                    colors = listOf(
                        topRimHighlight,
                        Color(0xFFB8ECFF).copy(alpha = 0.34f),
                        primary.copy(alpha = maxOf(0.36f, clampedBorder * 0.9f)),
                        secondaryAccent.copy(alpha = maxOf(0.28f, clampedBorder * 0.78f)),
                        bottomBounceRim,
                    )
                )
                exp && (effectiveBorderStyle == "glow" || accentGlow) -> Brush.linearGradient(
                    colors = listOf(
                        topRimHighlight,
                        Color(0xFFCCF2FF).copy(alpha = if (isLightSurface) 0.42f else 0.24f),
                        primary.copy(alpha = if (isLightSurface) 0.22f else 0.20f),
                        Color.White.copy(alpha = if (isLightSurface) 0.28f else 0.10f),
                        bottomBounceRim,
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height),
                )
                exp && clampedBorder > 0.005f -> Brush.linearGradient(
                    colors = listOf(
                        topRimHighlight,
                        Color.White.copy(alpha = if (isLightSurface) 0.28f else 0.14f),
                        Color(0xFFB5E8FF).copy(alpha = if (isLightSurface) 0.18f else 0.08f),
                        bottomBounceRim,
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height),
                )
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

            // Subtle prismatic edge wash for clear obsidian crystal glass (no milky white haze)
            val waterySpecularArc = if (exp) {
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isLightSurface) 0.30f else 0.045f),
                        Color(0xFFA8ECFF).copy(alpha = if (isLightSurface) 0.10f else 0.025f),
                        Color.Transparent,
                        Color(0xFFD2C4FF).copy(alpha = if (isLightSurface) 0.07f else 0.020f),
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height),
                )
            } else {
                null
            }

            onDrawBehind {
                drawOutline(outline = outline, color = containerBase)
                if (refractionBrush != null) {
                    drawOutline(outline = outline, brush = refractionBrush)
                }
                if (waterySpecularArc != null) {
                    drawOutline(outline = outline, brush = waterySpecularArc)
                }
                if (sheenBrush != null) {
                    drawOutline(outline = outline, brush = sheenBrush)
                }
                if (innerBevelOutline != null) {
                    drawContext.canvas.save()
                    drawContext.canvas.translate(innerBevelInset, innerBevelInset)
                    drawOutline(
                        outline = innerBevelOutline,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isLightSurface) 0.38f else 0.10f),
                                Color.Transparent,
                            ),
                            startY = 0f,
                            endY = (size.height * 0.45f).coerceAtLeast(12f),
                        ),
                        style = Stroke(width = 0.7.dp.toPx()),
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
    return this.graphicsLayer {
        val scale = 1f - 0.014f * animated
        scaleX = scale
        scaleY = scale
        alpha = 1f - 0.18f * animated
    }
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
    } else if (ExperimentalCrystalGlass.ENABLED) {
        (style.containerAlpha * 0.90f).coerceIn(0.76f, 0.90f)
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
    val exp = ExperimentalCrystalGlass.ENABLED
    val menuContainer = crystalDialogContainerColor(alpha = if (exp) 0.80f else 0.95f)
    val shape = RoundedCornerShape(if (exp) 22.dp else 20.dp)
    val rimBrush = if (exp) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.48f),
                Color(0xFFB5ECFF).copy(alpha = 0.22f),
                MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f),
                Color.White.copy(alpha = 0.20f),
            )
        )
    } else {
        SolidColor(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.14f))
    }
    MaterialTheme(
        shapes = MaterialTheme.shapes.copy(extraSmall = shape),
        colorScheme = MaterialTheme.colorScheme.copy(
            surfaceContainer = menuContainer,
            surface = menuContainer,
        ),
    ) {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismissRequest,
            modifier = modifier.border(
                width = if (exp) 1.dp else 0.85.dp,
                brush = rimBrush,
                shape = shape,
            ),
            offset = offset,
            properties = properties,
            content = content,
        )
    }
}

