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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
private val MoonlightInk = Color(0xFFE8EEF5)
private val GlacialBlue = Color(0xFFA5D8F3)
private val MutedSlate = Color(0xFF8C99AB)
private val ParchmentLight = Color(0xFFDDD8CA)
private val ParchmentMid = Color(0xFFC3BFB1)
private val ParchmentEdge = Color(0xFF939289)
private val SumiCharcoal = Color(0xFF1F2630)

/**
 * Akashic Records cold-start opening sequence in Murim ink-wash manhwa style:
 * 1. The ancient celestial folio emerges quietly out of an obsidian ink void.
 * 2. Its cover parts and layered deckle-edged pages genuinely flutter/turn in 3D perspective.
 * 3. Beneath the turning leaves lies a single illustrated page holding the faceless Daoist.
 * 4. A sharp dry-brush sumi-e Sword Intent slash cuts across the page with subtle recoil.
 * 5. The sequence settles cleanly into the minimal 2D NOVEL INTENT brand mark and glides away.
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

    // Beat 1: Closed ancient folio
    val folioAlpha = remember { Animatable(0f) }
    val folioScale = remember { Animatable(0.90f) }
    val folioOpenTilt = remember { Animatable(0f) }

    // Beat 2: 6 genuinely turning parchment leaves (0f = resting right, 1f = turned left)
    val leafCount = 6
    val leafProgress = remember { List(leafCount) { Animatable(0f) } }
    val deckAlpha = remember { Animatable(0f) }

    // Beat 3: Faceless Daoist embedded manhwa page
    val daoistPageAlpha = remember { Animatable(0f) }
    val daoistPageScale = remember { Animatable(0.97f) }
    val pageRecoilX = remember { Animatable(0f) }
    val pageFlashAlpha = remember { Animatable(0f) }

    // Beat 4: Dry-brush sumi-e Sword Intent slash plate
    val slashReveal = remember { Animatable(0f) }
    val slashAlpha = remember { Animatable(0f) }
    val slashFadeOut = remember { Animatable(1f) }
    val slashHairline = remember { Animatable(0f) }

    // Beat 5: Final 2D brand identity
    val brandAlpha = remember { Animatable(0f) }
    val brandScale = remember { Animatable(0.92f) }
    val wordmarkAlpha = remember { Animatable(0f) }
    val wordmarkShiftY = remember { Animatable(14f) }
    val dividerFraction = remember { Animatable(0f) }

    val calmEaseOut = remember { CubicBezierEasing(0.19f, 1f, 0.22f, 1f) }
    val pageTurnEase = remember { CubicBezierEasing(0.42f, 0.0f, 0.20f, 1.0f) }
    val bladeEase = remember { CubicBezierEasing(0.12f, 0.92f, 0.18f, 1.0f) }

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
                    overlayAlpha.animateTo(0f, tween(170))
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
            dividerFraction.snapTo(1f)
            delay(260)
            overlayAlpha.animateTo(0f, tween(210))
            finishOnce()
            return@LaunchedEffect
        }

        // Ambient ink-mist drift across entire opening
        launch {
            mistDrift.animateTo(1f, tween(3900, easing = LinearEasing))
        }

        // Beat 1 (0 - 920ms): Ancient Akashic Records folio emerges from the obsidian void
        launch { folioAlpha.animateTo(1f, tween(520, easing = calmEaseOut)) }
        launch { folioScale.animateTo(1.0f, tween(980, easing = calmEaseOut)) }

        // Beat 2 (660 - 1780ms): Folio yields as fluttering ancient leaves fan and turn over
        launch {
            delay(620)
            folioOpenTilt.animateTo(1f, tween(640, easing = pageTurnEase))
        }
        launch {
            delay(640)
            folioAlpha.animateTo(0f, tween(460, easing = calmEaseOut))
        }
        launch {
            delay(620)
            deckAlpha.animateTo(1f, tween(260, easing = calmEaseOut))
        }
        for (i in 0 until leafCount) {
            launch {
                val startDelay = 700L + i * 135L
                delay(startDelay)
                leafProgress[i].animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = 560 + (i % 2) * 55,
                        easing = pageTurnEase,
                    ),
                )
            }
        }

        // Beat 3 (1260 - 2360ms): Underneath the last flutter sits the faceless Daoist page
        launch {
            delay(1240)
            daoistPageAlpha.animateTo(1f, tween(460, easing = calmEaseOut))
        }
        launch {
            delay(1240)
            daoistPageScale.animateTo(1.0f, tween(1050, easing = calmEaseOut))
        }
        launch {
            delay(1680)
            deckAlpha.animateTo(0f, tween(260, easing = calmEaseOut))
        }

        // Beat 4 (2120 - 2780ms): Decisive sumi-e Sword Intent slash cuts across the page
        launch {
            delay(2120)
            slashAlpha.animateTo(1f, tween(70, easing = LinearEasing))
            delay(460)
            slashFadeOut.animateTo(0f, tween(420, easing = calmEaseOut))
        }
        launch {
            delay(2120)
            slashReveal.animateTo(1f, tween(270, easing = bladeEase))
        }
        launch {
            delay(2200)
            slashHairline.animateTo(1f, tween(420, easing = calmEaseOut))
        }
        launch {
            delay(2190)
            pageFlashAlpha.animateTo(0.16f, tween(60, easing = LinearEasing))
            pageFlashAlpha.animateTo(0f, tween(280, easing = calmEaseOut))
        }
        launch {
            delay(2190)
            pageRecoilX.animateTo(-7f, tween(55, easing = LinearEasing))
            pageRecoilX.animateTo(3f, tween(75, easing = calmEaseOut))
            pageRecoilX.animateTo(0f, tween(180, easing = calmEaseOut))
        }

        // Beat 5 (2660 - 3560ms): Transition cleanly into the minimal 2D NOVEL INTENT mark
        launch {
            delay(2600)
            daoistPageAlpha.animateTo(0f, tween(420, easing = calmEaseOut))
        }
        launch {
            delay(2700)
            brandAlpha.animateTo(1f, tween(440, easing = calmEaseOut))
        }
        launch {
            delay(2700)
            brandScale.animateTo(1f, tween(520, easing = calmEaseOut))
        }
        launch {
            delay(2860)
            wordmarkAlpha.animateTo(1f, tween(380, easing = calmEaseOut))
        }
        launch {
            delay(2860)
            wordmarkShiftY.animateTo(0f, tween(420, easing = calmEaseOut))
        }
        launch {
            delay(2940)
            dividerFraction.animateTo(1f, tween(380, easing = calmEaseOut))
        }

        // Calm final hold before dissolving into the live app
        delay(3580)
        launch {
            overlayScale.animateTo(1.035f, tween(310, easing = calmEaseOut))
        }
        overlayAlpha.animateTo(0f, tween(310, easing = calmEaseOut))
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
        // Atmosphere Layer: restrained horizontal sumi-e ink-mist washes (no glowing orbs/sparkles)
        if (!performanceMode) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val drift = mistDrift.value

                val mistY1 = h * (0.28f + sin(drift * 3.14f) * 0.018f)
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            GlacialBlue.copy(alpha = 0.045f),
                            MoonlightInk.copy(alpha = 0.03f),
                            Color.Transparent,
                        ),
                        startX = -w * 0.35f + drift * w * 0.55f,
                        endX = w * 0.95f + drift * w * 0.45f,
                    ),
                    topLeft = Offset(0f, mistY1 - h * 0.14f),
                    size = Size(w, h * 0.28f),
                )

                val mistY2 = h * (0.72f - sin(drift * 2.4f) * 0.015f)
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            MoonlightInk.copy(alpha = 0.032f),
                            GlacialBlue.copy(alpha = 0.038f),
                            Color.Transparent,
                        ),
                        startX = w * 0.15f - drift * w * 0.38f,
                        endX = w * 1.25f - drift * w * 0.35f,
                    ),
                    topLeft = Offset(0f, mistY2 - h * 0.12f),
                    size = Size(w, h * 0.24f),
                )
            }
        }

        // BEAT 3 (underneath fluttering pages): The Faceless Daoist embedded page
        val pageA = daoistPageAlpha.value
        if (pageA > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .aspectRatio(0.746f)
                    .graphicsLayer {
                        alpha = pageA
                        scaleX = daoistPageScale.value
                        scaleY = daoistPageScale.value
                        translationX = pageRecoilX.value * density
                    },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.akashic_daoist_page),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(6.dp)),
                )
                // Soft vignette edges blending the illustrated page gently into obsidian void
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                0.0f to Color.Transparent,
                                0.62f to Color.Transparent,
                                1.0f to VoidObsidian.copy(alpha = 0.88f),
                            )
                        )
                )
                // Subtle cool ink-mist wash drifting across the upper page atmosphere
                val drift = mistDrift.value
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to VoidObsidian.copy(alpha = 0.30f),
                                0.34f to GlacialBlue.copy(alpha = 0.06f * (0.6f + 0.4f * sin(drift * 4f))),
                                0.56f to Color.Transparent,
                                1.0f to VoidObsidian.copy(alpha = 0.58f),
                            )
                        )
                )
                // Brief cool moonlight impact flash when Sword Intent cuts the page
                val flash = pageFlashAlpha.value
                if (flash > 0.004f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MoonlightInk.copy(alpha = flash)),
                    )
                }
            }
        }

        // BEAT 2: Genuinely fluttering & turning ancient parchment pages fanning across the spine
        val dAlpha = deckAlpha.value
        if (!performanceMode && dAlpha > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .aspectRatio(0.746f)
                    .graphicsLayer { alpha = dAlpha },
                contentAlignment = Alignment.Center,
            ) {
                // Draw back-to-front so earlier turning leaves sweep cleanly over later ones
                for (i in leafCount - 1 downTo 0) {
                    val p = leafProgress[i].value
                    if (p >= 0.995f) continue
                    val angle = -172f * p
                    val leafOpacity = when {
                        p < 0.72f -> 1f
                        else -> (1f - (p - 0.72f) / 0.28f).coerceIn(0f, 1f)
                    }
                    val pageTint = if (i % 2 == 0) ParchmentLight else ParchmentMid
                    val spineShadow = (0.14f + 0.34f * abs(sin(p * 3.14159f))).coerceIn(0f, 0.52f)
                    val flutterWave = sin(p * 3.14159f) * (10f - i * 1.1f)

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                cameraDistance = 15f * density
                                transformOrigin = TransformOrigin(0.06f, 0.5f)
                                rotationY = angle
                                rotationZ = flutterWave * 0.25f
                                translationX = i * 1.8f * density
                                translationY = -flutterWave * 0.6f * density
                                alpha = leafOpacity
                            }
                            .clip(RoundedCornerShape(topEnd = 5.dp, bottomEnd = 5.dp))
                            .background(
                                Brush.horizontalGradient(
                                    0.0f to SumiCharcoal.copy(alpha = 0.55f),
                                    0.07f to ParchmentEdge.copy(alpha = 0.96f),
                                    0.22f to pageTint.copy(alpha = 0.96f),
                                    0.86f to pageTint.copy(alpha = 0.92f),
                                    1.0f to ParchmentEdge.copy(alpha = 0.85f),
                                )
                            )
                            .border(
                                width = 0.6.dp,
                                color = SumiCharcoal.copy(alpha = 0.28f),
                                shape = RoundedCornerShape(topEnd = 5.dp, bottomEnd = 5.dp),
                            ),
                    ) {
                        // Subtle painted ink-wash mountain contour & ruled margin lines on each leaf
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height
                            val ink = SumiCharcoal.copy(alpha = 0.14f)
                            drawLine(ink, Offset(w * 0.14f, h * 0.10f), Offset(w * 0.14f, h * 0.90f), strokeWidth = 1.dp.toPx())
                            drawLine(ink, Offset(w * 0.88f, h * 0.10f), Offset(w * 0.88f, h * 0.90f), strokeWidth = 0.8.dp.toPx())
                            val lines = 7
                            for (row in 0 until lines) {
                                val ly = h * (0.19f + row * 0.095f)
                                val lineStart = w * (0.22f + ((i + row) % 3) * 0.03f)
                                val lineEnd = w * (0.78f - ((i * 2 + row) % 4) * 0.04f)
                                drawLine(
                                    color = SumiCharcoal.copy(alpha = 0.10f),
                                    start = Offset(lineStart, ly),
                                    end = Offset(lineEnd, ly),
                                    strokeWidth = 0.9.dp.toPx(),
                                )
                            }
                            // Turning crease shading cast across the leaf
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = spineShadow * 0.65f),
                                        Color.Transparent,
                                        Color.Black.copy(alpha = spineShadow * 0.35f),
                                    )
                                )
                            )
                        }
                    }
                }
            }
        }

        // BEAT 1: Ancient Akashic Records floating folio emerging out of the obsidian void
        val fAlpha = folioAlpha.value
        if (fAlpha > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.74f)
                    .aspectRatio(0.746f)
                    .graphicsLayer {
                        alpha = fAlpha
                        cameraDistance = 14f * density
                        transformOrigin = TransformOrigin(0.20f, 0.5f)
                        rotationY = -26f * folioOpenTilt.value
                        scaleX = folioScale.value
                        scaleY = folioScale.value
                    },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.akashic_records_folio),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                0.0f to Color.Transparent,
                                0.60f to Color.Transparent,
                                1.0f to VoidObsidian.copy(alpha = 0.92f),
                            )
                        )
                )
            }
        }

        // BEAT 4: Sharp sumi-e dry-brush Sword Intent slash sweeping across the Daoist page
        val sAlpha = slashAlpha.value * slashFadeOut.value
        val sReveal = slashReveal.value
        if (!performanceMode && sAlpha > 0.005f && sReveal > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .aspectRatio(0.77f)
                    .graphicsLayer {
                        alpha = sAlpha
                        scaleX = 0.95f + 0.11f * sReveal
                        scaleY = 0.95f + 0.11f * sReveal
                        rotationZ = -6f + 6f * sReveal
                    }
                    .drawWithContent {
                        // Sweep the brush slash diagonally from bottom-left to top-right
                        val revealW = size.width * (0.15f + 0.85f * sReveal)
                        val revealTop = size.height * (1f - sReveal).coerceIn(0f, 0.85f) * 0.6f
                        clipRect(left = 0f, top = revealTop, right = revealW, bottom = size.height) {
                            this@drawWithContent.drawContent()
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.akashic_sword_intent),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Ultra-thin horizontal ink-hairline shock trails radiating quietly outward
            val lineProg = slashHairline.value
            if (lineProg > 0.01f && lineProg < 1f) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width * 0.50f
                    val cy = size.height * 0.50f
                    val reach = size.width * (0.18f + 0.36f * lineProg)
                    val lineAlpha = (1f - lineProg) * 0.45f * slashFadeOut.value
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                GlacialBlue.copy(alpha = lineAlpha),
                                MoonlightInk.copy(alpha = lineAlpha * 1.15f),
                                GlacialBlue.copy(alpha = lineAlpha),
                                Color.Transparent,
                            ),
                            startX = cx - reach,
                            endX = cx + reach,
                        ),
                        start = Offset(cx - reach, cy + 28.dp.toPx() - lineProg * 14.dp.toPx()),
                        end = Offset(cx + reach, cy - 28.dp.toPx() - lineProg * 14.dp.toPx()),
                        strokeWidth = 1.2.dp.toPx(),
                    )
                }
            }
        }

        // BEAT 5: Clean 2D NOVEL INTENT identity resolve
        val bAlpha = brandAlpha.value
        val wAlpha = wordmarkAlpha.value
        if (bAlpha > 0.005f || wAlpha > 0.005f) {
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
                            .width(64.dp * dividerFraction.value.coerceIn(0f, 1f))
                            .height(1.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        GlacialBlue.copy(alpha = 0.80f),
                                        Color.Transparent,
                                    )
                                )
                            )
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "AKASHIC RECORDS",
                        color = MutedSlate,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 3.8.sp,
                    )
                }
            }
        }
    }
}
