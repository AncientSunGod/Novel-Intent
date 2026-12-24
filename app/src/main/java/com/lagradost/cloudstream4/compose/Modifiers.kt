package com.lagradost.cloudstream4.compose

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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

@Composable
fun Modifier.liquidGlass(
    shape: Shape = GlassCardShape(),
    containerAlpha: Float = LocalGlassStyle.current.containerAlpha,
    borderAlpha: Float = LocalGlassStyle.current.borderAlpha,
    accentGlow: Boolean = LocalGlassStyle.current.accentGlow,
): Modifier {
    val style = LocalGlassStyle.current
    val blurFactor = (style.glassBlurPercent.coerceIn(0, 100)) / 100f
    val clampedAlpha = if (style.performanceMode) {
        containerAlpha.coerceIn(0.82f, 0.99f)
    } else {
        val frostShift = if (style.hasWallpaper) blurFactor * 0.08f else blurFactor * 0.04f
        (containerAlpha + frostShift).coerceIn(0.32f, 0.99f)
    }
    val clampedBorder = borderAlpha.coerceIn(0f, 0.45f)
    val isLightSurface = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val containerBase = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = clampedAlpha)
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
                if (flatBorder != Color.Transparent && clampedBorder > 0.005f) {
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
        (0.032f + blurFactor * 0.078f).coerceIn(0f, 0.13f)
    }
    val sheenColor = when {
        accentGlow && isLightSurface -> primary.copy(alpha = (0.08f + blurFactor * 0.06f).coerceAtMost(0.15f))
        accentGlow -> primary.copy(alpha = (0.075f + blurFactor * 0.075f).coerceAtMost(0.16f))
        isLightSurface -> Color.White.copy(alpha = (0.34f + blurFactor * 0.24f).coerceAtMost(0.58f))
        else -> Color.White.copy(alpha = (0.055f + blurFactor * 0.085f).coerceAtMost(0.15f))
    }

    return this
        .clip(shape)
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val sheenBrush = if (drawSheen) {
                Brush.verticalGradient(
                    colors = listOf(
                        sheenColor,
                        Color.White.copy(alpha = frostAlpha * 0.45f),
                        Color.Transparent,
                    ),
                    startY = 0f,
                    endY = (size.height * (0.42f + blurFactor * 0.20f)).coerceAtLeast(28.dp.toPx()),
                )
            } else {
                null
            }

            // Soft diagonal optical refraction wash across the curved surface
            val refractionBrush = if (blurFactor > 0.06f) {
                val diagStart = when {
                    accentGlow || effectiveBorderStyle == "gradient" || effectiveBorderStyle == "glow" ->
                        primary.copy(alpha = (0.055f * blurFactor).coerceAtMost(0.075f))
                    isLightSurface -> Color.White.copy(alpha = (0.14f * blurFactor).coerceAtMost(0.18f))
                    else -> Color.White.copy(alpha = (0.042f * blurFactor).coerceAtMost(0.058f))
                }
                val diagEnd = secondaryAccent.copy(alpha = (0.042f * blurFactor).coerceAtMost(0.06f))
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
                "neon" -> 1.35.dp.toPx()
                "gradient", "glow" -> 1.15.dp.toPx()
                else -> 1.dp.toPx()
            }

            val topRimHighlight = if (isLightSurface) {
                Color.White.copy(alpha = (0.52f + blurFactor * 0.24f).coerceAtMost(0.78f))
            } else {
                Color.White.copy(
                    alpha = (clampedBorder * 1.10f + 0.09f + blurFactor * 0.11f).coerceAtMost(0.46f)
                )
            }
            val bottomBounceRim = if (accentGlow) {
                primary.copy(alpha = (0.14f + blurFactor * 0.10f).coerceAtMost(0.28f))
            } else if (isLightSurface) {
                onBackground.copy(alpha = (clampedBorder * 0.50f + 0.04f).coerceAtMost(0.18f))
            } else {
                Color.White.copy(alpha = (0.03f + blurFactor * 0.05f).coerceAtMost(0.10f))
            }

            val borderBrush: Brush? = when {
                effectiveBorderStyle == "none" -> null
                effectiveBorderStyle == "gradient" -> Brush.linearGradient(
                    colors = listOf(
                        topRimHighlight,
                        primary.copy(alpha = maxOf(0.45f, clampedBorder)),
                        secondaryAccent.copy(alpha = maxOf(0.35f, clampedBorder * 0.9f)),
                        bottomBounceRim,
                    )
                )

                effectiveBorderStyle == "neon" -> SolidColor(
                    primary.copy(alpha = maxOf(0.65f, clampedBorder + 0.2f).coerceAtMost(0.92f))
                )

                effectiveBorderStyle == "glow" || accentGlow -> Brush.verticalGradient(
                    colors = listOf(
                        topRimHighlight,
                        primary.copy(alpha = maxOf(0.36f, clampedBorder)),
                        onBackground.copy(alpha = clampedBorder * 0.26f),
                        bottomBounceRim,
                    ),
                    startY = 0f,
                    endY = size.height.coerceAtLeast(1f),
                )

                clampedBorder > 0.005f -> Brush.verticalGradient(
                    colors = listOf(
                        topRimHighlight,
                        onBackground.copy(alpha = clampedBorder * (if (isLightSurface) 0.48f else 0.52f)),
                        onBackground.copy(alpha = clampedBorder * 0.20f),
                        bottomBounceRim,
                    ),
                    startY = 0f,
                    endY = size.height.coerceAtLeast(1f),
                )

                else -> null
            }

            // Crisp top meniscus highlight simulating liquid glass edge thickness
            val innerSpecularBrush = if (effectiveBorderStyle != "none" && blurFactor > 0.10f) {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(
                            alpha = if (isLightSurface) {
                                (0.36f + blurFactor * 0.26f).coerceAtMost(0.62f)
                            } else {
                                (0.12f + blurFactor * 0.15f).coerceAtMost(0.30f)
                            }
                        ),
                        Color.Transparent,
                    ),
                    startY = 0f,
                    endY = (size.height * 0.26f).coerceAtLeast(14.dp.toPx()),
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
                if (innerSpecularBrush != null) {
                    drawOutline(
                        outline = outline,
                        brush = innerSpecularBrush,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
                if (borderBrush != null) {
                    drawOutline(
                        outline = outline,
                        brush = borderBrush,
                        style = Stroke(width = strokeWidthPx),
                    )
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
