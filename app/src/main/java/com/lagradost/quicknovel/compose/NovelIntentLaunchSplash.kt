package com.lagradost.quicknovel.compose

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lagradost.cloudstream4.compose.LocalGlassStyle
import com.lagradost.quicknovel.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full-screen animated Novel Intent launch splash overlay rendered once per cold start.
 * Multi-stage choreography: spring emblem entrance, dual expanding halo pulse rings,
 * luminous diagonal sheen sweep, staggered wordmark reveal, and smooth exit fade.
 * Tapping anywhere skips immediately, and Performance Mode plays a fast minimal fade.
 */
@Composable
fun NovelIntentLaunchSplash(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val performanceMode = LocalGlassStyle.current.performanceMode
    val primaryAccent = MaterialTheme.colorScheme.primary
    val scope = rememberCoroutineScope()

    val overlayAlpha = remember { Animatable(1f) }
    val overlayScale = remember { Animatable(1f) }
    val emblemScale = remember { Animatable(0.72f) }
    val emblemAlpha = remember { Animatable(0f) }
    val ring1Progress = remember { Animatable(0f) }
    val ring2Progress = remember { Animatable(0f) }
    val sheenProgress = remember { Animatable(-0.4f) }
    val textAlpha = remember { Animatable(0f) }
    val textOffsetY = remember { Animatable(22f) }
    val accentBarFraction = remember { Animatable(0f) }

    val smoothOut = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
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
            textAlpha.snapTo(1f)
            textOffsetY.snapTo(0f)
            accentBarFraction.snapTo(1f)
            delay(200)
            overlayAlpha.animateTo(0f, tween(220))
            finishOnce()
            return@LaunchedEffect
        }

        // Stage 1: emblem spring-in
        launch {
            emblemAlpha.animateTo(1f, tween(300, easing = smoothOut))
        }
        launch {
            emblemScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.68f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }

        // Stage 2: expanding concentric halo pulse rings
        launch {
            delay(130)
            ring1Progress.animateTo(1f, tween(760, easing = smoothOut))
        }
        launch {
            delay(260)
            ring2Progress.animateTo(1f, tween(720, easing = smoothOut))
        }

        // Stage 2b: diagonal light sheen sweep across the emblem
        launch {
            delay(280)
            sheenProgress.animateTo(1.45f, tween(560, easing = smoothOut))
        }

        // Stage 3: staggered wordmark + accent bar reveal
        launch {
            delay(210)
            textAlpha.animateTo(1f, tween(360, easing = smoothOut))
        }
        launch {
            delay(210)
            textOffsetY.animateTo(0f, tween(420, easing = smoothOut))
        }
        launch {
            delay(300)
            accentBarFraction.animateTo(1f, tween(400, easing = smoothOut))
        }

        // Stage 4: graceful zoom-fade reveal into live app
        delay(940)
        launch {
            overlayScale.animateTo(1.06f, tween(280, easing = smoothOut))
        }
        overlayAlpha.animateTo(0f, tween(280, easing = smoothOut))
        finishOnce()
    }

    val backdropBrush = remember(primaryAccent) {
        Brush.radialGradient(
            colors = listOf(
                primaryAccent.copy(alpha = 0.20f),
                Color(0xFF0E1224),
                Color(0xFF05070E),
            ),
            radius = 1200f,
        )
    }

    val emblemShape = remember { RoundedCornerShape(30.dp) }
    val rimBrush = remember(primaryAccent) {
        Brush.linearGradient(
            colors = listOf(
                primaryAccent.copy(alpha = 0.85f),
                Color(0xFFA78BFA).copy(alpha = 0.55f),
                Color(0xFF38BDF8).copy(alpha = 0.72f),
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
            .background(backdropBrush)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = skipNow,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 32.dp),
        ) {
            Box(
                modifier = Modifier.size(188.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (!performanceMode) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val maxR = size.minDimension / 2f

                        val r1 = ring1Progress.value
                        if (r1 > 0f && r1 < 1f) {
                            drawCircle(
                                color = primaryAccent.copy(alpha = (1f - r1) * 0.48f),
                                radius = maxR * (0.48f + r1 * 0.52f),
                                center = center,
                                style = Stroke(width = (3.5f - r1 * 2f).coerceAtLeast(1f).dp.toPx()),
                            )
                        }

                        val r2 = ring2Progress.value
                        if (r2 > 0f && r2 < 1f) {
                            drawCircle(
                                color = Color(0xFF38BDF8).copy(alpha = (1f - r2) * 0.34f),
                                radius = maxR * (0.46f + r2 * 0.54f),
                                center = center,
                                style = Stroke(width = (2.5f - r2 * 1.5f).coerceAtLeast(1f).dp.toPx()),
                            )
                        }
                    }
                }

                // Ambient glow behind emblem
                Box(
                    modifier = Modifier
                        .size(124.dp)
                        .graphicsLayer {
                            alpha = emblemAlpha.value * 0.65f
                            scaleX = emblemScale.value * 1.12f
                            scaleY = emblemScale.value * 1.12f
                        }
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    primaryAccent.copy(alpha = 0.45f),
                                    Color.Transparent,
                                )
                            )
                        )
                )

                // Main Novel Intent emblem card
                Box(
                    modifier = Modifier
                        .size(106.dp)
                        .graphicsLayer {
                            alpha = emblemAlpha.value
                            scaleX = emblemScale.value
                            scaleY = emblemScale.value
                        }
                        .shadow(
                            elevation = 24.dp,
                            shape = emblemShape,
                            ambientColor = primaryAccent.copy(alpha = 0.65f),
                            spotColor = Color(0xFF38BDF8).copy(alpha = 0.55f),
                        )
                        .clip(emblemShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF1C2045),
                                    Color(0xFF0E1128),
                                )
                            )
                        )
                        .border(width = 1.6.dp, brush = rimBrush, shape = emblemShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_launcher_foreground),
                        contentDescription = "Novel Intent",
                        modifier = Modifier.size(98.dp),
                    )

                    if (!performanceMode) {
                        val sheen = sheenProgress.value
                        if (sheen in -0.35f..1.35f) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val startX = size.width * sheen - size.width * 0.35f
                                drawRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color.White.copy(alpha = 0.28f),
                                            Color.Transparent,
                                        ),
                                        start = Offset(startX, 0f),
                                        end = Offset(startX + size.width * 0.42f, size.height),
                                    )
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    alpha = textAlpha.value
                    translationY = textOffsetY.value
                },
            ) {
                Text(
                    text = "Novel Intent",
                    color = Color(0xFFF1F5F9),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .width(68.dp * accentBarFraction.value.coerceIn(0f, 1f))
                        .height(3.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(primaryAccent, Color(0xFF38BDF8))
                            )
                        )
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "IMMERSIVE READING",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.6.sp,
                )
            }
        }
    }
}
