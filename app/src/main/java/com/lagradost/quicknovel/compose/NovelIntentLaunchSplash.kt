package com.lagradost.quicknovel.compose

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lagradost.cloudstream4.compose.LocalGlassStyle
import com.lagradost.quicknovel.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class QiMote(
    val xFrac: Float,
    val yFrac: Float,
    val radiusDp: Float,
    val speed: Float,
    val phase: Float,
    val isGold: Boolean,
)

/**
 * Full-screen Xianxia opening sequence rendered once per cold start:
 * 1. The Book of Cosmos awakens with counter-rotating sacred formation rings.
 * 2. A diagonal Sword Intent arc slashes upward from the book spine, releasing
 *    a luminous pillar of sword-qi and twin shockwave rings.
 * 3. Out of the parting starlight mist, the white-robed Xianxia Daoist materializes
 *    above the radiating Book of Cosmos.
 * 4. "Novel Intent · BOOK OF COSMOS" reveals cleanly, then glides into the live app.
 *
 * Tap anywhere to skip immediately; Performance Mode plays a fast minimal fade.
 */
@Composable
fun NovelIntentLaunchSplash(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val performanceMode = LocalGlassStyle.current.performanceMode
    val scope = rememberCoroutineScope()

    val overlayAlpha = remember { Animatable(1f) }
    val overlayScale = remember { Animatable(1f) }

    // Stage 1: Book of Cosmos + formation rings
    val emblemScale = remember { Animatable(0.66f) }
    val emblemAlpha = remember { Animatable(0f) }
    val ringRotation = remember { Animatable(0f) }

    // Stage 2: Sword intent slash + vertical beam + shockwaves
    val slashProgress = remember { Animatable(0f) }
    val slashAlpha = remember { Animatable(0f) }
    val beamProgress = remember { Animatable(0f) }
    val shock1 = remember { Animatable(0f) }
    val shock2 = remember { Animatable(0f) }
    val sheenProgress = remember { Animatable(-0.45f) }

    // Stage 3: White-robed Xianxia Daoist emergence
    val daoistAlpha = remember { Animatable(0f) }
    val daoistScale = remember { Animatable(1.08f) }
    val daoistLiftPx = remember { Animatable(44f) }

    // Stage 4: Ambient motes + wordmark
    val ambientDrift = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val textOffsetY = remember { Animatable(24f) }
    val accentBarFraction = remember { Animatable(0f) }

    val smoothOut = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    var isFinishing by remember { mutableStateOf(false) }

    val motes = remember {
        val rng = Random(2026)
        List(28) { idx ->
            QiMote(
                xFrac = rng.nextFloat(),
                yFrac = rng.nextFloat(),
                radiusDp = 1.0f + rng.nextFloat() * 2.1f,
                speed = 0.08f + rng.nextFloat() * 0.16f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                isGold = idx % 3 == 0,
            )
        }
    }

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
                    overlayAlpha.animateTo(0f, tween(180))
                    finishOnce()
                }
            }
        }
    }

    LaunchedEffect(performanceMode) {
        if (performanceMode) {
            emblemScale.snapTo(1f)
            emblemAlpha.snapTo(1f)
            daoistAlpha.snapTo(0.85f)
            daoistScale.snapTo(1f)
            daoistLiftPx.snapTo(0f)
            textAlpha.snapTo(1f)
            textOffsetY.snapTo(0f)
            accentBarFraction.snapTo(1f)
            delay(220)
            overlayAlpha.animateTo(0f, tween(220))
            finishOnce()
            return@LaunchedEffect
        }

        // Continuous slow celestial drift and formation rotation
        launch {
            ringRotation.animateTo(360f, tween(6500, easing = LinearEasing))
        }
        launch {
            ambientDrift.animateTo(1f, tween(2600, easing = LinearEasing))
        }

        // Stage 1: Book of Cosmos awakens
        launch {
            emblemAlpha.animateTo(1f, tween(340, easing = smoothOut))
        }
        launch {
            emblemScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.70f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }

        // Stage 2: Sword Intent slashes out from the Book of Cosmos
        launch {
            delay(260)
            slashAlpha.animateTo(1f, tween(120, easing = smoothOut))
            slashAlpha.animateTo(0f, tween(520, easing = smoothOut))
        }
        launch {
            delay(260)
            slashProgress.animateTo(1f, tween(460, easing = smoothOut))
        }
        launch {
            delay(300)
            beamProgress.animateTo(1f, tween(380, easing = smoothOut))
            beamProgress.animateTo(0f, tween(540, easing = smoothOut))
        }
        launch {
            delay(300)
            shock1.animateTo(1f, tween(840, easing = smoothOut))
        }
        launch {
            delay(430)
            shock2.animateTo(1f, tween(820, easing = smoothOut))
        }
        launch {
            delay(360)
            sheenProgress.animateTo(1.48f, tween(640, easing = smoothOut))
        }

        // Stage 3: White-robed Xianxia Daoist emerges from the parting sword-qi mist
        launch {
            delay(380)
            daoistAlpha.animateTo(1f, tween(680, easing = smoothOut))
        }
        launch {
            delay(380)
            daoistScale.animateTo(1f, tween(920, easing = smoothOut))
        }
        launch {
            delay(380)
            daoistLiftPx.animateTo(0f, tween(860, easing = smoothOut))
        }

        // Stage 4: Wordmark reveal
        launch {
            delay(680)
            textAlpha.animateTo(1f, tween(440, easing = smoothOut))
        }
        launch {
            delay(680)
            textOffsetY.animateTo(0f, tween(480, easing = smoothOut))
        }
        launch {
            delay(760)
            accentBarFraction.animateTo(1f, tween(460, easing = smoothOut))
        }

        // Hold briefly so the Daoist + Book of Cosmos scene breathes, then glide into the app
        delay(1920)
        launch {
            overlayScale.animateTo(1.06f, tween(320, easing = smoothOut))
        }
        overlayAlpha.animateTo(0f, tween(320, easing = smoothOut))
        finishOnce()
    }

    val cosmicVoid = Color(0xFF010510)
    val iceCyan = Color(0xFF38BDF8)
    val royalViolet = Color(0xFFA78BFA)
    val celestialGold = Color(0xFFF6D37A)

    val rimBrush = remember {
        Brush.linearGradient(
            colors = listOf(
                iceCyan.copy(alpha = 0.90f),
                celestialGold.copy(alpha = 0.72f),
                royalViolet.copy(alpha = 0.85f),
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = overlayAlpha.value
                scaleX = overlayScale.value
                scaleY = overlayScale.value
            }
            .background(cosmicVoid)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = skipNow,
            ),
        contentAlignment = Alignment.Center,
    ) {
        // Layer 1: White-robed Xianxia Daoist & hovering celestial sword painting
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = daoistAlpha.value
                    scaleX = daoistScale.value
                    scaleY = daoistScale.value
                    translationY = daoistLiftPx.value - 24f
                },
        ) {
            Image(
                painter = painterResource(R.drawable.xianxia_daoist_sword),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // Seamless vignette fading all edges into #010510 so there are zero hard borders
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to cosmicVoid.copy(alpha = 0.86f),
                            0.18f to cosmicVoid.copy(alpha = 0.16f),
                            0.52f to Color.Transparent,
                            0.74f to cosmicVoid.copy(alpha = 0.56f),
                            0.90f to cosmicVoid.copy(alpha = 0.94f),
                            1.0f to cosmicVoid,
                        )
                    )
            )
        }

        // Layer 2: Drifting celestial qi motes & vertical sword-intent pillar beam
        if (!performanceMode) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val drift = ambientDrift.value

                // Ascending pillar of pure sword-qi linking the Book of Cosmos to the Daoist's blade
                val beam = beamProgress.value
                if (beam > 0.01f) {
                    val beamWidth = (26.dp.toPx()) * (0.4f + beam * 0.8f)
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                royalViolet.copy(alpha = 0.16f * beam),
                                iceCyan.copy(alpha = 0.42f * beam),
                                Color.White.copy(alpha = 0.58f * beam),
                                iceCyan.copy(alpha = 0.42f * beam),
                                royalViolet.copy(alpha = 0.16f * beam),
                                Color.Transparent,
                            ),
                            startX = w * 0.5f - beamWidth,
                            endX = w * 0.5f + beamWidth,
                        ),
                        topLeft = Offset(w * 0.5f - beamWidth, h * 0.06f),
                        size = Size(beamWidth * 2f, h * 0.72f),
                    )
                }

                // Twinkling drifting starlight & golden qi particles
                for (m in motes) {
                    val y = ((m.yFrac - drift * m.speed) % 1f + 1f) % 1f
                    val twinkle = (0.45f + 0.55f * sin(drift * 2f * PI.toFloat() * 1.4f + m.phase))
                    val x = m.xFrac + sin(drift * 2f * PI.toFloat() + m.phase) * 0.012f
                    val color = if (m.isGold) celestialGold else iceCyan
                    val rPx = m.radiusDp.dp.toPx()
                    drawCircle(
                        color = color.copy(alpha = 0.45f * twinkle),
                        radius = rPx * 2.4f,
                        center = Offset(x * w, y * h),
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.78f * twinkle),
                        radius = rPx * 0.75f,
                        center = Offset(x * w, y * h),
                    )
                }
            }
        }

        // Layer 3: Lower-center focal anchor — Book of Cosmos emblem + Sword Intent slash + Wordmark
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Bottom,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 56.dp),
        ) {
            Box(
                modifier = Modifier.size(182.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (!performanceMode) {
                    val dashedGold = remember {
                        PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                    }
                    val dashedCyan = remember {
                        PathEffect.dashPathEffect(floatArrayOf(6f, 12f), 0f)
                    }
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val maxR = size.minDimension / 2f
                        val rot = ringRotation.value
                        val emAlpha = emblemAlpha.value

                        // Sacred Daoist orbital formation rings around the Book of Cosmos
                        rotate(degrees = rot, pivot = center) {
                            drawCircle(
                                color = celestialGold.copy(alpha = 0.34f * emAlpha),
                                radius = maxR * 0.68f,
                                center = center,
                                style = Stroke(width = 1.2.dp.toPx(), pathEffect = dashedGold),
                            )
                        }
                        rotate(degrees = -rot * 1.4f, pivot = center) {
                            drawCircle(
                                color = iceCyan.copy(alpha = 0.40f * emAlpha),
                                radius = maxR * 0.56f,
                                center = center,
                                style = Stroke(width = 1.1.dp.toPx(), pathEffect = dashedCyan),
                            )
                        }

                        // Expanding sword-qi shockwave rings
                        val r1 = shock1.value
                        if (r1 > 0f && r1 < 1f) {
                            drawCircle(
                                color = iceCyan.copy(alpha = (1f - r1) * 0.58f),
                                radius = maxR * (0.44f + r1 * 0.56f),
                                center = center,
                                style = Stroke(width = (3.4f - r1 * 2.2f).coerceAtLeast(1f).dp.toPx()),
                            )
                        }
                        val r2 = shock2.value
                        if (r2 > 0f && r2 < 1f) {
                            drawCircle(
                                color = celestialGold.copy(alpha = (1f - r2) * 0.44f),
                                radius = maxR * (0.42f + r2 * 0.58f),
                                center = center,
                                style = Stroke(width = (2.4f - r2 * 1.4f).coerceAtLeast(1f).dp.toPx()),
                            )
                        }

                        // Sweeping diagonal crescent Sword Intent slash arc
                        val sAlpha = slashAlpha.value
                        val sProg = slashProgress.value
                        if (sAlpha > 0.01f && sProg > 0.01f) {
                            val arcDiameter = size.minDimension * 1.08f
                            val arcTopLeft = Offset(
                                (size.width - arcDiameter) / 2f,
                                (size.height - arcDiameter) / 2f,
                            )
                            val arcSize = Size(arcDiameter, arcDiameter)
                            rotate(degrees = -34f, pivot = center) {
                                // Outer cyan/violet energy wake
                                drawArc(
                                    brush = Brush.sweepGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            royalViolet.copy(alpha = 0.65f * sAlpha),
                                            iceCyan.copy(alpha = 0.90f * sAlpha),
                                            Color.White.copy(alpha = 0.95f * sAlpha),
                                        ),
                                        center = center,
                                    ),
                                    startAngle = -140f + sProg * 36f,
                                    sweepAngle = (155f * sProg).coerceAtLeast(4f),
                                    useCenter = false,
                                    topLeft = arcTopLeft,
                                    size = arcSize,
                                    style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round),
                                )
                                // Razor-sharp white-gold sword edge core
                                drawArc(
                                    color = Color.White.copy(alpha = 0.95f * sAlpha),
                                    startAngle = -132f + sProg * 38f,
                                    sweepAngle = (135f * sProg).coerceAtLeast(4f),
                                    useCenter = false,
                                    topLeft = arcTopLeft,
                                    size = arcSize,
                                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
                                )
                            }

                            // Subtle traveling star glint at the tip of the sword intent
                            val tipAngle = ((-132f + 173f * sProg - 34f) * PI / 180.0)
                            val tipRadius = arcDiameter / 2f
                            val tipPos = Offset(
                                center.x + (cos(tipAngle) * tipRadius).toFloat(),
                                center.y + (sin(tipAngle) * tipRadius).toFloat(),
                            )
                            drawCircle(
                                color = celestialGold.copy(alpha = 0.72f * sAlpha),
                                radius = 11.dp.toPx(),
                                center = tipPos,
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = sAlpha),
                                radius = 4.dp.toPx(),
                                center = tipPos,
                            )
                        }
                    }
                }

                // Soft radial halo glowing behind the Book of Cosmos
                Box(
                    modifier = Modifier
                        .size(128.dp)
                        .graphicsLayer {
                            alpha = emblemAlpha.value * 0.78f
                            scaleX = emblemScale.value * 1.14f
                            scaleY = emblemScale.value * 1.14f
                        }
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    iceCyan.copy(alpha = 0.42f),
                                    royalViolet.copy(alpha = 0.22f),
                                    Color.Transparent,
                                )
                            )
                        )
                )

                // Book of Cosmos App Logo Medallion
                Box(
                    modifier = Modifier
                        .size(94.dp)
                        .graphicsLayer {
                            alpha = emblemAlpha.value
                            scaleX = emblemScale.value
                            scaleY = emblemScale.value
                        }
                        .shadow(
                            elevation = 24.dp,
                            shape = CircleShape,
                            ambientColor = iceCyan.copy(alpha = 0.72f),
                            spotColor = royalViolet.copy(alpha = 0.65f),
                        )
                        .clip(CircleShape)
                        .background(Color(0xFF030617))
                        .border(width = 1.6.dp, brush = rimBrush, shape = CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.book_of_cosmos_logo),
                        contentDescription = "Novel Intent",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )

                    if (!performanceMode) {
                        val sheen = sheenProgress.value
                        if (sheen in -0.38f..1.40f) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val startX = size.width * sheen - size.width * 0.35f
                                drawRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color.White.copy(alpha = 0.36f),
                                            Color.Transparent,
                                        ),
                                        start = Offset(startX, 0f),
                                        end = Offset(startX + size.width * 0.44f, size.height),
                                    )
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    alpha = textAlpha.value
                    translationY = textOffsetY.value
                },
            ) {
                Text(
                    text = "Novel Intent",
                    color = Color(0xFFF8FAFC),
                    fontSize = 29.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .width(86.dp * accentBarFraction.value.coerceIn(0f, 1f))
                        .height(2.5.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    iceCyan,
                                    celestialGold,
                                    royalViolet,
                                    Color.Transparent,
                                )
                            )
                        )
                )
                Spacer(modifier = Modifier.height(9.dp))
                Text(
                    text = "BOOK OF COSMOS",
                    color = celestialGold.copy(alpha = 0.88f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 3.2.sp,
                )
            }
        }
    }
}
