package com.lagradost.quicknovel.ui.common

import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.lagradost.quicknovel.R

@Composable
fun ProviderIcon(
    @DrawableRes iconId: Int?,
    iconUrl: String?,
    @ColorRes iconBackgroundId: Int = R.color.primaryGrayBackground,
    contentDescription: String?,
    containerSize: Dp = 44.dp,
    iconSize: Dp = 32.dp,
    cornerRadius: Dp = 12.dp,
    modifier: Modifier = Modifier,
    highlightBorder: Boolean = false,
    highlightColor: Color? = null,
    circular: Boolean = false,
) {
    val fallbackRes = iconId ?: R.drawable.extension_24px
    val fallbackPainter = painterResource(fallbackRes)
    val shape = remember(circular, cornerRadius) {
        if (circular) CircleShape else RoundedCornerShape(cornerRadius)
    }
    val accent = highlightColor ?: MaterialTheme.colorScheme.primary
    val outerShape = remember(circular, cornerRadius) {
        if (circular) CircleShape else RoundedCornerShape(cornerRadius + 2.dp)
    }

    val containerModifier = if (highlightBorder) {
        val highlightFillBrush = remember(accent) {
            Brush.radialGradient(
                colors = listOf(
                    accent.copy(alpha = 0.22f),
                    accent.copy(alpha = 0.08f),
                )
            )
        }
        val highlightBorderBrush = remember(accent) {
            Brush.linearGradient(
                colors = listOf(
                    accent.copy(alpha = 0.62f),
                    accent.copy(alpha = 0.22f),
                    accent.copy(alpha = 0.48f),
                )
            )
        }
        modifier
            .size(containerSize + 4.dp)
            .shadow(
                elevation = 8.dp,
                shape = outerShape,
                ambientColor = accent.copy(alpha = 0.40f),
                spotColor = accent.copy(alpha = 0.45f),
            )
            .clip(outerShape)
            .background(highlightFillBrush)
            .border(
                width = 1.15.dp,
                brush = highlightBorderBrush,
                shape = outerShape,
            )
            .padding(2.dp)
    } else {
        modifier.size(containerSize)
    }

    Box(
        modifier = containerModifier,
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(colorResource(iconBackgroundId)),
            contentAlignment = Alignment.Center,
        ) {
            if (!iconUrl.isNullOrBlank()) {
                val context = LocalContext.current
                val request = remember(context, iconUrl) {
                    ImageRequest.Builder(context)
                        .data(iconUrl)
                        .crossfade(true)
                        .build()
                }
                val innerImageShape = remember(circular, cornerRadius) {
                    if (circular) CircleShape else RoundedCornerShape((cornerRadius - 3.dp).coerceAtLeast(4.dp))
                }
                AsyncImage(
                    model = request,
                    contentDescription = contentDescription,
                    placeholder = fallbackPainter,
                    error = fallbackPainter,
                    fallback = fallbackPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp)
                        .clip(innerImageShape),
                )
            } else {
                Image(
                    painter = fallbackPainter,
                    contentDescription = contentDescription,
                    modifier = Modifier.size(iconSize),
                )
            }
        }
    }
}
