package com.lagradost.quicknovel.compose

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lagradost.cloudstream4.compose.LocalGlassStyle
import com.lagradost.quicknovel.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin

private val VoidObsidian = Color(0xFF07090F)
private val BrandObsidian = Color(0xFF0D111A)
private val MoonlightInk = Color(0xFFEBF0F6)
private val GlacialBlue = Color(0xFFA5D8F3)
private val MistIvory = Color(0xFFDCD6C8)
private val MistTaupe = Color(0xFFB4B0A4)
private val InkShadow = Color(0xFF171C24)

// Exact normalized blade-tip anchor inside akashic_daoist_page.jpg (800x1071)
private const val SWORD_TIP_X = 0.455f
private const val SWORD_TIP_Y = 0.588f

// Exact normalized starting tail inside akashic_sword_intent.png (1024x572)
private const val INTENT_ARC_ASPECT = 1024f / 572f
private const val INTENT_ORIGIN_X = 0.08f
private const val INTENT_ORIGIN_Y = 0.45f

/**
 * Continuous painterly Chinese ink-wash cold-start sequence for Novel Intent:
 * 1. Soft obsidian ink mist immediately opens the scene (no static logo hold).
 * 2. The silk-bound Akashic chronicle emerges and parts into mist-edged turning parchment leaves.
 * 3. Beneath the turning leaves lies a seamless misty shan-shui mountain painting holding a
 *    distant faceless Daoist swordsman poised on a cliff outcrop.
 * 4. A silver-blue dry-brush Sword Intent arc originates directly from the raised sword tip
 *    and sweeps upward-right across the valley mist, locked to the blade's exact coordinates.
 * 5. The scene resolves cleanly into the complete 2D sword-and-codex emblem + NOVEL INTENT
 *    wordmark, then dissolves rapidly into the live app and unmounts completely.
 *
 * Tap anywhere to skip immediately; Performance Mode plays a restrained fast fade.
 */
@Composable
fun NovelIntentLaunchSplash(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val performanceMode = LocalGlassStyle.current.performanceMode
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density

    val overlayAlpha = remember { Animatable(1f) }
    val overlayScale = remember { Animatable(1f) }

    // Continuous subtle ink-mist atmosphere
    val mistDrift = remember { Animatable(0f) }

    // Beat 1: Ancient ink-wash folio emerging directly out of mist
    val folioAlpha = remember { Animatable(0f) }
    val folioScale = remember { Animatable(0.91f) }
    val folioOpenTilt = remember { Animatable(0f) }

    // Beat 2: 5 soft mist-edged translucent turning parchment leaves (no harsh ruled lines)
    val leafCount = 5
    val leafProgress = remember { List(leafCount) { Animatable(0f) } }
    val deckAlpha = remember { Animatable(0f) }

    // Beat 3: Seamless shan-shui mountain painting + distant swordsman
    val sceneAlpha = remember { Animatable(0f) }
    val sceneScale = remember { Animatable(0.95f) }
    val sceneShiftY = remember { Animatable(10f) }
    val sceneRecoilX = remember { Animatable(0f) }
    val sceneGlowAlpha = remember { Animatable(0f) }

    // Beat 4: Blade-anchored sumi-e Sword Intent arc sweeping upward-right
    val intentReveal = remember { Animatable(0f) }
    val intentAlpha = remember { Animatable(0f) }
    val intentFadeOut = remember { Animatable(1f) }

    // Beat 5: Clean resolve to complete 2D sword-and-codex emblem + NOVEL INTENT only
    val brandAlpha = remember { Animatable(0f) }
    val brandScale = remember { Animatable(0.92f) }
    val wordmarkAlpha = remember { Animatable(0f) }
    val wordmarkShiftY = remember { Animatable(12f) }
    val hairlineFraction = remember { Animatable(0f) }

    val calmEaseOut = remember { CubicBezierEasing(0.18f, 1f, 0.22f, 1f) }
    val pageTurnEase = remember { CubicBezierEasing(0.40f, 0.0f, 0.20f, 1.0f) }
    val sweepEase = remember { CubicBezierEasing(0.14f, 0.90f, 0.22f, 1.0f) }

    var isFinishing by remember { mutableStateOf(false) }

    val finishOnce: () -> Unit = remember(onFinished) {
        {
            if (!isFinishing) {
                isFinishing = true
                onFinished()
            }
        }
    }

    val skipNow: () -> Unit = remember(finishOnce) {
        {
            if (!isFinishing) {
                scope.launch {
                    overlayAlpha.animateTo(0f, tween(150))
                    finishOnce()
                }
            }
        }
    }

    LaunchedEffect(performanceMode) {
        if (performanceMode) {
            brandAlpha.snapTo(1f)
            brandScale.snapTo(1f)
            wordmarkAlpha.snapTo(1f)
            wordmarkShiftY.snapTo(0f)
            hairlineFraction.snapTo(1f)
            delay(220)
            overlayAlpha.animateTo(0f, tween(190))
            finishOnce()
            return@LaunchedEffect
        }

        // Ambient drifting obsidian ink mist across the entire sequence
        launch {
            mistDrift.animateTo(1f, tween(3300, easing = LinearEasing))
        }

        // Beat 1 (0 - 860ms): Ancient chronicle emerges quietly out of mist
        launch { folioAlpha.animateTo(1f, tween(420, easing = calmEaseOut)) }
        launch { folioScale.animateTo(1.0f, tween(880, easing = calmEaseOut)) }

        // Beat 2 (540 - 1380ms): Cover parts into soft feathered parchment leaves fanning open
        launch {
            delay(520)
            folioOpenTilt.animateTo(1f, tween(520, easing = pageTurnEase))
        }
        launch {
            delay(540)
            folioAlpha.animateTo(0f, tween(380, easing = calmEaseOut))
        }
        launch {
            delay(540)
            deckAlpha.animateTo(1f, tween(220, easing = calmEaseOut))
        }
        for (i in 0 until leafCount) {
            launch {
                val startDelay = 580L + i * 115L
                delay(startDelay)
                leafProgress[i].animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = 480 + (i % 2) * 45,
                        easing = pageTurnEase,
                    ),
                )
            }
        }

        // Beat 3 (960 - 2160ms): Misty mountain world + distant faceless swordsman push-in
        launch {
            delay(960)
            sceneAlpha.animateTo(1f, tween(460, easing = calmEaseOut))
        }
        launch {
            delay(960)
            sceneScale.animateTo(1.06f, tween(1420, easing = calmEaseOut))
        }
        launch {
            delay(960)
            sceneShiftY.animateTo(-4f, tween(1420, easing = calmEaseOut))
        }
        launch {
            delay(1320)
            deckAlpha.animateTo(0f, tween(240, easing = calmEaseOut))
        }

        // Beat 4 (1660 - 2420ms): Sword Intent arc originates from blade tip and sweeps up-right
        launch {
            delay(1660)
            intentAlpha.animateTo(0.96f, tween(90, easing = LinearEasing))
            delay(420)
            intentFadeOut.animateTo(0f, tween(340, easing = calmEaseOut))
        }
        launch {
            delay(1660)
            intentReveal.animateTo(1f, tween(340, easing = sweepEase))
        }
        launch {
            delay(1680)
            sceneGlowAlpha.animateTo(0.28f, tween(110, easing = calmEaseOut))
            sceneGlowAlpha.animateTo(0f, tween(360, easing = calmEaseOut))
        }
        launch {
            delay(1720)
            sceneRecoilX.animateTo(-4f, tween(65, easing = LinearEasing))
            sceneRecoilX.animateTo(1.5f, tween(80, easing = calmEaseOut))
            sceneRecoilX.animateTo(0f, tween(190, easing = calmEaseOut))
        }

        // Beat 5 (2240 - 3000ms): Smooth resolve into complete 2D sword-and-codex emblem + NOVEL INTENT
        launch {
            delay(2200)
            sceneAlpha.animateTo(0f, tween(360, easing = calmEaseOut))
        }
        launch {
            delay(2320)
            brandAlpha.animateTo(1f, tween(380, easing = calmEaseOut))
        }
        launch {
            delay(2320)
            brandScale.animateTo(1f, tween(460, easing = calmEaseOut))
        }
        launch {
            delay(2440)
            wordmarkAlpha.animateTo(1f, tween(320, easing = calmEaseOut))
        }
        launch {
            delay(2440)
            wordmarkShiftY.animateTo(0f, tween(360, easing = calmEaseOut))
        }
        launch {
            delay(2500)
            hairlineFraction.animateTo(1f, tween(340, easing = calmEaseOut))
        }

        // Clean brief hold, then crisp dissolve right out of the composition tree
        delay(3020)
        launch {
            overlayScale.animateTo(1.028f, tween(270, easing = calmEaseOut))
        }
        overlayAlpha.animateTo(0f, tween(270, easing = calmEaseOut))
        finishOnce()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = overlayAlpha.value
                scaleX = overlayScale.value
                scaleY = overlayScale.value
            }
            .background(VoidObsidian)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = skipNow,
            ),
        contentAlignment = Alignment.Center,
    ) {
        // Subtle drifting obsidian ink mist (continuous from frame 0, no sparkles/orbs)
        if (!performanceMode) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val drift = mistDrift.value

                val mistY1 = h * (0.30f + sin(drift * 3.14f) * 0.02f)
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            GlacialBlue.copy(alpha = 0.042f),
                            MoonlightInk.copy(alpha = 0.028f),
                            Color.Transparent,
                        ),
                        startX = -w * 0.35f + drift * w * 0.62f,
                        endX = w * 0.90f + drift * w * 0.50f,
                    ),
                    topLeft = Offset(0f, mistY1 - h * 0.16f),
                    size = Size(w, h * 0.32f),
                )

                val mistY2 = h * (0.68f - sin(drift * 2.5f) * 0.016f)
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            MoonlightInk.copy(alpha = 0.028f),
                            GlacialBlue.copy(alpha = 0.036f),
                            Color.Transparent,
                        ),
                        startX = w * 0.22f - drift * w * 0.45f,
                        endX = w * 1.28f - drift * w * 0.38f,
                    ),
                    topLeft = Offset(0f, mistY2 - h * 0.14f),
                    size = Size(w, h * 0.28f),
                )
            }
        }

        // BEAT 3 & 4 (unified coordinate space): Seamless shan-shui mountain scene + blade-anchored Sword Intent arc
        val scAlpha = sceneAlpha.value
        if (scAlpha > 0.004f) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .aspectRatio(800f / 1071f)
                    .graphicsLayer {
                        alpha = scAlpha
                        scaleX = sceneScale.value
                        scaleY = sceneScale.value
                        translationX = sceneRecoilX.value * density
                        translationY = sceneShiftY.value * density
                    },
            ) {
                val sceneW = maxWidth
                val sceneH = maxHeight

                // Painterly ink-wash mountain world dissolving seamlessly into obsidian void
                Image(
                    painter = painterResource(R.drawable.akashic_daoist_page),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )

                // Soft multi-layer obsidian mist feather guaranteeing zero rectangular edge
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                0.0f to Color.Transparent,
                                0.48f to Color.Transparent,
                                0.78f to VoidObsidian.copy(alpha = 0.54f),
                                1.0f to VoidObsidian,
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to VoidObsidian,
                                0.16f to Color.Transparent,
                                0.80f to Color.Transparent,
                                1.0f to VoidObsidian,
                            )
                        )
                )

                // Delicate mist-parting radial glow directly at the sword tip
                val tipGlow = sceneGlowAlpha.value
                if (!performanceMode && tipGlow > 0.004f) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val tip = Offset(size.width * SWORD_TIP_X, size.height * SWORD_TIP_Y)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    MoonlightInk.copy(alpha = tipGlow),
                                    GlacialBlue.copy(alpha = tipGlow * 0.45f),
                                    Color.Transparent,
                                ),
                                center = tip,
                                radius = size.width * 0.30f,
                            ),
                            center = tip,
                            radius = size.width * 0.30f,
                        )
                    }
                }

                // Sword Intent arc pixel-anchored to the exact raised sword-tip coordinates
                val sAlpha = intentAlpha.value * intentFadeOut.value
                val sReveal = intentReveal.value
                if (!performanceMode && sAlpha > 0.004f && sReveal > 0.004f) {
                    val arcW = sceneW * 0.68f
                    val arcH = arcW / INTENT_ARC_ASPECT
                    val offsetX = sceneW * SWORD_TIP_X - arcW * INTENT_ORIGIN_X
                    val offsetY = sceneH * SWORD_TIP_Y - arcH * INTENT_ORIGIN_Y

                    Image(
                        painter = painterResource(R.drawable.akashic_sword_intent),
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .offset(x = offsetX, y = offsetY)
                            .width(arcW)
                            .height(arcH)
                            .graphicsLayer {
                                alpha = sAlpha
                                transformOrigin = TransformOrigin(INTENT_ORIGIN_X, INTENT_ORIGIN_Y)
                                rotationZ = -20f + 5f * sReveal
                                scaleX = 0.88f + 0.22f * sReveal
                                scaleY = 0.88f + 0.22f * sReveal
                            }
                            .drawWithContent {
                                // Progressive left-to-right brush release straight off the blade tip
                                val revealRight = size.width * (0.04f + 0.96f * sReveal)
                                clipRect(
                                    left = 0f,
                                    top = 0f,
                                    right = revealRight,
                                    bottom = size.height,
                                ) {
                                    this@drawWithContent.drawContent()
                                }
                            },
                    )
                }
            }
        }

        // BEAT 2: Soft mist-edged translucent parchment leaves turning gracefully across the void
        val dAlpha = deckAlpha.value
        if (!performanceMode && dAlpha > 0.004f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .aspectRatio(800f / 1071f)
                    .graphicsLayer { alpha = dAlpha },
                contentAlignment = Alignment.Center,
            ) {
                for (i in leafCount - 1 downTo 0) {
                    val p = leafProgress[i].value
                    if (p >= 0.995f) continue
                    val angle = -168f * p
                    val leafOpacity = when {
                        p < 0.20f -> (p / 0.20f).coerceIn(0f, 1f) * 0.86f
                        p < 0.68f -> 0.86f
                        else -> (1f - (p - 0.68f) / 0.32f).coerceIn(0f, 1f) * 0.86f
                    }
                    val flutter = sin(p * 3.14159f) * (9f - i * 1.1f)
                    val spineShadow = (0.14f + 0.30f * abs(sin(p * 3.14159f))).coerceIn(0f, 0.44f)
                    val tone = if (i % 2 == 0) MistIvory else MistTaupe

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                cameraDistance = 15f * density
                                transformOrigin = TransformOrigin(0.08f, 0.5f)
                                rotationY = angle
                                rotationZ = flutter * 0.22f
                                translationX = i * 1.4f * density
                                translationY = -flutter * 0.55f * density
                                alpha = leafOpacity
                            }
                            .clip(RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp))
                            .background(
                                Brush.horizontalGradient(
                                    0.0f to InkShadow.copy(alpha = 0.62f),
                                    0.12f to tone.copy(alpha = 0.28f),
                                    0.52f to tone.copy(alpha = 0.44f),
                                    0.88f to tone.copy(alpha = 0.22f),
                                    1.0f to Color.Transparent,
                                )
                            )
                            .drawWithContent {
                                drawContent()
                                // Vertical mist feather so leaves dissolve into obsidian instead of hard paper rectangles
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0.0f to VoidObsidian.copy(alpha = 0.88f),
                                        0.20f to Color.Transparent,
                                        0.78f to Color.Transparent,
                                        1.0f to VoidObsidian.copy(alpha = 0.90f),
                                    )
                                )
                                // Soft moving fold shadow as each leaf turns across the spine
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = spineShadow * 0.7f),
                                            Color.Transparent,
                                            MoonlightInk.copy(alpha = spineShadow * 0.14f),
                                            Color.Transparent,
                                        )
                                    )
                                )
                            },
                    )
                }
            }
        }

        // BEAT 1: Ancient ink-wash Akashic folio emerging smoothly out of obsidian mist
        val fAlpha = folioAlpha.value
        if (fAlpha > 0.004f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .aspectRatio(720f / 964f)
                    .graphicsLayer {
                        alpha = fAlpha
                        cameraDistance = 14f * density
                        transformOrigin = TransformOrigin(0.22f, 0.5f)
                        rotationY = -20f * folioOpenTilt.value
                        scaleX = folioScale.value
                        scaleY = folioScale.value
                    },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.akashic_records_folio),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                0.0f to Color.Transparent,
                                0.58f to Color.Transparent,
                                1.0f to VoidObsidian,
                            )
                        )
                )
            }
        }

        // BEAT 5: Clean resolve to complete 2D sword-and-codex emblem + NOVEL INTENT ONLY
        val bAlpha = brandAlpha.value
        val wAlpha = wordmarkAlpha.value
        if (bAlpha > 0.004f || wAlpha > 0.004f) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 32.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(106.dp)
                        .graphicsLayer {
                            alpha = bAlpha
                            scaleX = brandScale.value
                            scaleY = brandScale.value
                        }
                        .clip(RoundedCornerShape(26.dp))
                        .background(BrandObsidian)
                        .border(
                            width = 0.75.dp,
                            color = GlacialBlue.copy(alpha = 0.24f),
                            shape = RoundedCornerShape(26.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.novel_intent_brand_mark),
                        contentDescription = "Novel Intent",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.graphicsLayer {
                        alpha = wAlpha
                        translationY = wordmarkShiftY.value * density
                    },
                ) {
                    Text(
                        text = "NOVEL INTENT",
                        color = MoonlightInk,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 4.6.sp,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .width(64.dp * hairlineFraction.value.coerceIn(0f, 1f))
                            .height(1.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        GlacialBlue.copy(alpha = 0.78f),
                                        Color.Transparent,
                                    )
                                )
                            )
                    )
                }
            }
        }
    }
}
