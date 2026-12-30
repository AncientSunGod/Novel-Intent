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
import androidx.compose.ui.graphics.BlendMode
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
private val GlacialBlue = Color(0xFF93D5FA)
private val MistIvory = Color(0xFFDCD6C8)
private val MistTaupe = Color(0xFFB4B0A4)
private val InkShadow = Color(0xFF171C24)

// Exact scene frame aspect ratio matching daoist_pose_{ready,coil,slash,follow}.jpg (3:4)
private const val SCENE_ASPECT = 3f / 4f

// Sword-swing trajectory origin in normalized scene coordinates (Daoist lower-left stance sweeping ~32 deg upward-right)
private const val SWING_ORIGIN_X = 0.25f
private const val SWING_ORIGIN_Y = 0.75f
private const val SLASH_ASSET_ASPECT = 16f / 9f

/**
 * Unbroken single-sequence xianxia opening animation for Novel Intent:
 * 1. Launches directly into drifting obsidian ink mist (Android 12+ system splash uses void icon).
 * 2. Ancient folio emerges from mist, hinges open while translucent parchment leaves fan outward
 *    directly revealing the painterly shan-shui valley painting underneath (no hard cut).
 * 3. Four-pose articulated Daoist swordsmanship sequence (Ready -> Coil -> Slash -> Follow-through)
 *    shares the locked shan-shui cliff world so only the swordsman moves cleanly.
 * 4. Kinetic diagonal Sword Intent erupts strictly synchronized along the upward-right blade swing,
 *    parting valley mist along the cleave line.
 * 5. Resolves cleanly into the new geometric Novel Intent emblem + wordmark (no subtitle).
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
    val mistDrift = remember { Animatable(0f) }

    // Beat 1 & 2: Folio opens straight into fanning leaves over live mountain scene
    val folioAlpha = remember { Animatable(0f) }
    val folioScale = remember { Animatable(0.90f) }
    val folioOpenTilt = remember { Animatable(0f) }

    val leafCount = 4
    val leafProgress = remember { List(leafCount) { Animatable(0f) } }
    val deckAlpha = remember { Animatable(0f) }

    // Beat 3: Articulated 4-frame Daoist pose cross-fades inside unified mountain scene
    val sceneContainerAlpha = remember { Animatable(0f) }
    val readyPoseAlpha = remember { Animatable(1f) }
    val coilPoseAlpha = remember { Animatable(0f) }
    val slashPoseAlpha = remember { Animatable(0f) }
    val followPoseAlpha = remember { Animatable(0f) }

    val sceneScale = remember { Animatable(0.96f) }
    val sceneShiftX = remember { Animatable(0f) }
    val sceneShiftY = remember { Animatable(6f) }

    // Beat 4: Blade-synchronized diagonal Sword Intent cleave
    val intentReveal = remember { Animatable(0f) }
    val intentAlpha = remember { Animatable(0f) }
    val mistPartAlpha = remember { Animatable(0f) }

    // Beat 5: Geometric Novel Intent emblem + wordmark only (no subtitle)
    val brandAlpha = remember { Animatable(0f) }
    val brandScale = remember { Animatable(0.90f) }
    val wordmarkAlpha = remember { Animatable(0f) }
    val wordmarkShiftY = remember { Animatable(10f) }
    val hairlineFraction = remember { Animatable(0f) }

    val calmEaseOut = remember { CubicBezierEasing(0.16f, 1f, 0.24f, 1f) }
    val pageTurnEase = remember { CubicBezierEasing(0.38f, 0.0f, 0.18f, 1.0f) }
    val swordWhipEase = remember { CubicBezierEasing(0.10f, 0.92f, 0.18f, 1.0f) }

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
                    overlayAlpha.animateTo(0f, tween(140))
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
            delay(200)
            overlayAlpha.animateTo(0f, tween(180))
            finishOnce()
            return@LaunchedEffect
        }

        // Continuous ink mist drift from millisecond 0
        launch {
            mistDrift.animateTo(1f, tween(2900, easing = LinearEasing))
        }

        // Beat 1 (0 - 620ms): Ancient chronicle emerges & immediately hinges open
        launch { folioAlpha.animateTo(1f, tween(260, easing = calmEaseOut)) }
        launch { folioScale.animateTo(1.01f, tween(600, easing = calmEaseOut)) }
        launch {
            delay(240)
            folioOpenTilt.animateTo(1f, tween(420, easing = pageTurnEase))
        }
        launch {
            delay(360)
            folioAlpha.animateTo(0f, tween(320, easing = calmEaseOut))
        }

        // Beat 2 (280 - 940ms): Translucent leaves fan open revealing mountain world underneath
        launch {
            delay(280)
            deckAlpha.animateTo(1f, tween(160, easing = calmEaseOut))
        }
        for (i in 0 until leafCount) {
            launch {
                delay(300L + i * 95L)
                leafProgress[i].animateTo(1f, tween(420 + (i % 2) * 35, easing = pageTurnEase))
            }
        }
        launch {
            delay(420)
            sceneContainerAlpha.animateTo(1f, tween(380, easing = calmEaseOut))
        }
        launch {
            delay(760)
            deckAlpha.animateTo(0f, tween(220, easing = calmEaseOut))
        }

        // Continuous subtle mountain camera push-in
        launch {
            delay(420)
            sceneScale.animateTo(1.08f, tween(1560, easing = calmEaseOut))
        }
        launch {
            delay(420)
            sceneShiftY.animateTo(-5f, tween(1560, easing = calmEaseOut))
        }

        // Beat 3 & 4: Articulated Daoist Swordsmanship (Ready -> Coil -> Slash + Intent -> Follow-through)
        // Pose 1 (Ready): visible 420ms -> 900ms, smoothly winds into Coil
        launch {
            delay(860)
            coilPoseAlpha.animateTo(1f, tween(160, easing = calmEaseOut))
            readyPoseAlpha.snapTo(0f)
        }
        // Subtle wind-up coil lean left-downward
        launch {
            delay(860)
            sceneShiftX.animateTo(-2.5f, tween(190, easing = calmEaseOut))
        }

        // Pose 2 (Coil -> Explosive Slash whip) at 1140ms
        launch {
            delay(1140)
            slashPoseAlpha.animateTo(1f, tween(70, easing = LinearEasing))
            coilPoseAlpha.snapTo(0f)
        }
        launch {
            delay(1140)
            // Forward kinetic surge synced with upward-right swing
            sceneShiftX.animateTo(4.0f, tween(85, easing = swordWhipEase))
            sceneShiftX.animateTo(0f, tween(240, easing = calmEaseOut))
        }

        // Strictly synchronized Sword Intent arc firing right off the moving blade at 1150ms
        launch {
            delay(1150)
            intentAlpha.animateTo(1f, tween(55, easing = LinearEasing))
            delay(260)
            intentAlpha.animateTo(0f, tween(340, easing = calmEaseOut))
        }
        launch {
            delay(1150)
            intentReveal.animateTo(1f, tween(280, easing = swordWhipEase))
        }
        launch {
            delay(1165)
            mistPartAlpha.animateTo(0.42f, tween(90, easing = calmEaseOut))
            mistPartAlpha.animateTo(0f, tween(380, easing = calmEaseOut))
        }

        // Pose 3 -> Pose 4 (Follow-through stance) at 1420ms
        launch {
            delay(1420)
            followPoseAlpha.animateTo(1f, tween(190, easing = calmEaseOut))
            slashPoseAlpha.animateTo(0f, tween(180, easing = calmEaseOut))
        }

        // Beat 5 (1880 - 2660ms): Dissolve painting calmly into pure geometric mark + NOVEL INTENT
        launch {
            delay(1880)
            sceneContainerAlpha.animateTo(0f, tween(340, easing = calmEaseOut))
        }
        launch {
            delay(2000)
            brandAlpha.animateTo(1f, tween(340, easing = calmEaseOut))
        }
        launch {
            delay(2000)
            brandScale.animateTo(1f, tween(420, easing = calmEaseOut))
        }
        launch {
            delay(2120)
            wordmarkAlpha.animateTo(1f, tween(300, easing = calmEaseOut))
            wordmarkShiftY.animateTo(0f, tween(340, easing = calmEaseOut))
        }
        launch {
            delay(2160)
            hairlineFraction.animateTo(1f, tween(300, easing = calmEaseOut))
        }

        // Clean exit into live application
        delay(2740)
        launch {
            overlayScale.animateTo(1.024f, tween(250, easing = calmEaseOut))
        }
        overlayAlpha.animateTo(0f, tween(250, easing = calmEaseOut))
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
        // Atmospheric obsidian ink-mist ribbons moving smoothly from frame 0
        if (!performanceMode) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val drift = mistDrift.value

                val mistY1 = h * (0.28f + sin(drift * 3.14f) * 0.02f)
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            GlacialBlue.copy(alpha = 0.044f),
                            MoonlightInk.copy(alpha = 0.026f),
                            Color.Transparent,
                        ),
                        startX = -w * 0.35f + drift * w * 0.65f,
                        endX = w * 0.90f + drift * w * 0.50f,
                    ),
                    topLeft = Offset(0f, mistY1 - h * 0.16f),
                    size = Size(w, h * 0.32f),
                )

                val mistY2 = h * (0.70f - sin(drift * 2.5f) * 0.016f)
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

        // BEAT 3 & 4: Articulated 4-Pose Shan-Shui Sequence + Synchronized Diagonal Sword Intent
        val scAlpha = sceneContainerAlpha.value
        if (scAlpha > 0.004f) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .aspectRatio(SCENE_ASPECT)
                    .graphicsLayer {
                        alpha = scAlpha
                        scaleX = sceneScale.value
                        scaleY = sceneScale.value
                        translationX = sceneShiftX.value * density
                        translationY = sceneShiftY.value * density
                    },
            ) {
                val sceneW = maxWidth
                val sceneH = maxHeight

                // Pose 1: Calm Guard on cliff
                if (readyPoseAlpha.value > 0.005f) {
                    Image(
                        painter = painterResource(R.drawable.daoist_pose_ready),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = readyPoseAlpha.value },
                    )
                }

                // Pose 2: Coiled crouch preparing upward-right whip strike
                if (coilPoseAlpha.value > 0.005f) {
                    Image(
                        painter = painterResource(R.drawable.daoist_pose_coil),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = coilPoseAlpha.value },
                    )
                }

                // Pose 3: Mid-slash dynamic forward lunge whipping jian upward-right
                if (slashPoseAlpha.value > 0.005f) {
                    Image(
                        painter = painterResource(R.drawable.daoist_pose_slash),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = slashPoseAlpha.value },
                    )
                }

                // Pose 4: Upright balanced follow-through stance
                if (followPoseAlpha.value > 0.005f) {
                    Image(
                        painter = painterResource(R.drawable.daoist_pose_follow),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = followPoseAlpha.value },
                    )
                }

                // Soft multi-layer obsidian vignette edge dissolve
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                0.0f to Color.Transparent,
                                0.50f to Color.Transparent,
                                0.80f to VoidObsidian.copy(alpha = 0.56f),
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
                                0.14f to Color.Transparent,
                                0.82f to Color.Transparent,
                                1.0f to VoidObsidian,
                            )
                        )
                )

                // Mist parting luminous wake along the diagonal cleave path
                val mistGlow = mistPartAlpha.value
                if (!performanceMode && mistGlow > 0.004f) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val origin = Offset(size.width * 0.44f, size.height * 0.58f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    MoonlightInk.copy(alpha = mistGlow),
                                    GlacialBlue.copy(alpha = mistGlow * 0.48f),
                                    Color.Transparent,
                                ),
                                center = origin,
                                radius = size.width * 0.42f,
                            ),
                            center = origin,
                            radius = size.width * 0.42f,
                        )
                    }
                }

                // Diagonal sumi-e & glacial Sword Intent sweep originating straight from the swing trajectory
                val sAlpha = intentAlpha.value
                val sReveal = intentReveal.value
                if (!performanceMode && sAlpha > 0.004f && sReveal > 0.004f) {
                    val slashW = sceneW * 0.80f
                    val slashH = slashW / SLASH_ASSET_ASPECT
                    val offsetX = sceneW * SWING_ORIGIN_X - slashW * 0.12f
                    val offsetY = sceneH * SWING_ORIGIN_Y - slashH * 0.82f

                    Image(
                        painter = painterResource(R.drawable.akashic_diagonal_slash),
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .width(slashW)
                            .height(slashH)
                            .graphicsLayer {
                                translationX = offsetX.toPx()
                                translationY = offsetY.toPx()
                                alpha = sAlpha
                                transformOrigin = TransformOrigin(0.12f, 0.84f)
                                scaleX = 0.88f + 0.18f * sReveal
                                scaleY = 0.88f + 0.18f * sReveal
                            }
                            .drawWithContent {
                                // Unclip rapidly from lower-left coil -> upper-right peak right as blade whips forward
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

        // BEAT 2: Feathered translucent ink-washed leaves fanning open over the live valley
        val dAlpha = deckAlpha.value
        if (!performanceMode && dAlpha > 0.004f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .aspectRatio(SCENE_ASPECT)
                    .graphicsLayer { alpha = dAlpha },
                contentAlignment = Alignment.Center,
            ) {
                for (i in leafCount - 1 downTo 0) {
                    val p = leafProgress[i].value
                    if (p >= 0.995f) continue
                    val angle = -162f * p
                    val leafOpacity = when {
                        p < 0.18f -> (p / 0.18f).coerceIn(0f, 1f) * 0.78f
                        p < 0.62f -> 0.78f
                        else -> (1f - (p - 0.62f) / 0.38f).coerceIn(0f, 1f) * 0.78f
                    }
                    val flutter = sin(p * 3.14159f) * (8f - i * 1.1f)
                    val spineShadow = (0.12f + 0.26f * abs(sin(p * 3.14159f))).coerceIn(0f, 0.38f)
                    val tone = if (i % 2 == 0) MistIvory else MistTaupe

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                cameraDistance = 15f * density
                                transformOrigin = TransformOrigin(0.08f, 0.5f)
                                rotationY = angle
                                rotationZ = flutter * 0.20f
                                translationX = i * 1.3f * density
                                translationY = -flutter * 0.50f * density
                                alpha = leafOpacity
                            }
                            .clip(RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp))
                            .background(
                                Brush.horizontalGradient(
                                    0.0f to InkShadow.copy(alpha = 0.58f),
                                    0.14f to tone.copy(alpha = 0.24f),
                                    0.54f to tone.copy(alpha = 0.38f),
                                    0.88f to tone.copy(alpha = 0.18f),
                                    1.0f to Color.Transparent,
                                )
                            )
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0.0f to VoidObsidian.copy(alpha = 0.88f),
                                        0.20f to Color.Transparent,
                                        0.78f to Color.Transparent,
                                        1.0f to VoidObsidian.copy(alpha = 0.90f),
                                    )
                                )
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = spineShadow * 0.65f),
                                            Color.Transparent,
                                            MoonlightInk.copy(alpha = spineShadow * 0.12f),
                                            Color.Transparent,
                                        )
                                    )
                                )
                            },
                    )
                }
            }
        }

        // BEAT 1: Ancient ink-wash folio emerging directly out of mist and swinging open
        val fAlpha = folioAlpha.value
        if (fAlpha > 0.004f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .aspectRatio(720f / 964f)
                    .graphicsLayer {
                        alpha = fAlpha
                        cameraDistance = 14f * density
                        transformOrigin = TransformOrigin(0.18f, 0.5f)
                        rotationY = -68f * folioOpenTilt.value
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
                                0.55f to Color.Transparent,
                                1.0f to VoidObsidian,
                            )
                        )
                )
            }
        }

        // BEAT 5: Clean convergence into original geometric emblem + NOVEL INTENT (NO subtitle)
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
                        .size(104.dp)
                        .graphicsLayer {
                            alpha = bAlpha
                            scaleX = brandScale.value
                            scaleY = brandScale.value
                        }
                        .clip(RoundedCornerShape(26.dp))
                        .background(BrandObsidian)
                        .border(
                            width = 0.85.dp,
                            color = GlacialBlue.copy(alpha = 0.26f),
                            shape = RoundedCornerShape(26.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.novel_intent_brand_mark),
                        contentDescription = "Novel Intent",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(10.dp),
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
                            .width(68.dp * hairlineFraction.value.coerceIn(0f, 1f))
                            .height(1.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        GlacialBlue.copy(alpha = 0.82f),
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
