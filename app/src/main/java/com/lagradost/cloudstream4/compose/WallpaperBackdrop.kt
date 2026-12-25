package com.lagradost.cloudstream4.compose

import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Precision
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Collections
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Bounded LRU cache for cover aura colors extracted off the main thread.
 * Zero extra dependencies required and thread-safe for concurrent LazyGrid items.
 */
object CoverAuraCache {
    private const val MAX_ENTRIES = 160
    private val map = Collections.synchronizedMap(
        object : LinkedHashMap<String, Color>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Color>?): Boolean {
                return size > MAX_ENTRIES
            }
        }
    )

    fun get(key: String): Color? = map[key]

    suspend fun extract(bitmap: Bitmap, key: String): Color {
        map[key]?.let { return it }
        return withContext(Dispatchers.Default) {
            if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
                return@withContext Color.Unspecified
            }
            val color = extractDominantAccentColor(bitmap)
            if (color != Color.Unspecified) {
                map[key] = color
            }
            color
        }
    }

    internal fun extractDominantAccentColor(bitmap: Bitmap): Color {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            bitmap.config == Bitmap.Config.HARDWARE
        ) {
            return Color.Unspecified
        }
        val stepX = (bitmap.width / 12).coerceAtLeast(1)
        val stepY = (bitmap.height / 12).coerceAtLeast(1)
        var bestScore = -1f
        var bestR = 0
        var bestG = 0
        var bestB = 0
        var fallbackCount = 0
        var sumR = 0L
        var sumG = 0L
        var sumB = 0L

        val hsv = FloatArray(3)
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                val alpha = (pixel ushr 24) and 0xFF
                if (alpha >= 96) {
                    val r = (pixel ushr 16) and 0xFF
                    val g = (pixel ushr 8) and 0xFF
                    val b = pixel and 0xFF
                    sumR += r
                    sumG += g
                    sumB += b
                    fallbackCount++

                    android.graphics.Color.RGBToHSV(r, g, b, hsv)
                    val saturation = hsv[1]
                    val value = hsv[2]
                    if (value > 0.14f && value < 0.96f) {
                        val score = saturation * 2.2f + (1f - kotlin.math.abs(value - 0.58f))
                        if (score > bestScore) {
                            bestScore = score
                            bestR = r
                            bestG = g
                            bestB = b
                        }
                    }
                }
                x += stepX
            }
            y += stepY
        }

        val resolved = if (bestScore > 0.25f) {
            Color(red = bestR / 255f, green = bestG / 255f, blue = bestB / 255f, alpha = 0.42f)
        } else if (fallbackCount > 0) {
            Color(
                red = (sumR / fallbackCount) / 255f,
                green = (sumG / fallbackCount) / 255f,
                blue = (sumB / fallbackCount) / 255f,
                alpha = 0.34f,
            )
        } else {
            Color.Unspecified
        }
        return resolved
    }
}

@Volatile
private var cachedGrainBitmap: ImageBitmap? = null

private suspend fun getOrCreateGrainBitmap(): ImageBitmap = withContext(Dispatchers.Default) {
    cachedGrainBitmap?.let { return@withContext it }
    val size = 128
    val pixels = IntArray(size * size)
    val rng = Random(2026)
    for (i in pixels.indices) {
        val v = rng.nextInt(40, 216)
        val a = rng.nextInt(18, 72)
        pixels[i] = (a shl 24) or (v shl 16) or (v shl 8) or v
    }
    val bmp = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
    cachedGrainBitmap = bmp
    bmp
}

@Composable
fun WallpaperBackdropOverlay(
    wallpaperUri: String,
    blurLevel: Int,
    dimPercent: Int,
    vignettePercent: Int,
    grainPercent: Int,
    performanceMode: Boolean,
    modifier: Modifier = Modifier,
    glassBlurPercent: Int = 55,
) {
    if (wallpaperUri.isBlank()) return
    val context = LocalContext.current
    val parsedUri = remember(wallpaperUri) { runCatching { Uri.parse(wallpaperUri) }.getOrNull() }
    val downscaleFactor = if (performanceMode || blurLevel > 0) 2 else 1
    val request = remember(context, parsedUri, wallpaperUri, downscaleFactor) {
        val dm = context.resources.displayMetrics
        val targetWidth = (dm.widthPixels / downscaleFactor).coerceIn(480, 1080)
        val targetHeight = (dm.heightPixels / downscaleFactor).coerceIn(720, 1920)
        ImageRequest.Builder(context)
            .data(parsedUri ?: wallpaperUri)
            .size(targetWidth, targetHeight)
            .precision(Precision.INEXACT)
            .allowHardware(true)
            .build()
    }

    val effectiveBlurDp = (
        blurLevel.coerceIn(0, 25) +
            (glassBlurPercent.coerceIn(0, 100) / 100f * 10f).roundToInt()
        ).coerceIn(0, 35)

    val blurModifier = remember(effectiveBlurDp, performanceMode) {
        if (!performanceMode && effectiveBlurDp > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.blur(effectiveBlurDp.dp)
        } else {
            Modifier
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .then(blurModifier)
        )

        val dimAlpha = (dimPercent.coerceIn(0, 90)) / 100f
        if (dimAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dimAlpha))
            )
        }

        val vignetteAlpha = (vignettePercent.coerceIn(0, 100)) / 100f * 0.72f
        if (!performanceMode && vignetteAlpha > 0.01f) {
            val vignetteBrush = remember(vignetteAlpha) {
                Brush.radialGradient(
                    0.35f to Color.Transparent,
                    1.0f to Color.Black.copy(alpha = vignetteAlpha),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(vignetteBrush)
            )
        }

        val normalizedGrain = if (performanceMode) 0f else (grainPercent.coerceIn(0, 60)) / 100f
        if (normalizedGrain > 0.01f) {
            val grainBitmap = produceState<ImageBitmap?>(initialValue = cachedGrainBitmap) {
                if (value == null) value = getOrCreateGrainBitmap()
            }.value
            if (grainBitmap != null) {
                val grainBrush = remember(grainBitmap) {
                    ShaderBrush(
                        ImageShader(
                            image = grainBitmap,
                            tileModeX = TileMode.Repeated,
                            tileModeY = TileMode.Repeated,
                        )
                    )
                }
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(brush = grainBrush, alpha = (normalizedGrain * 0.45f).coerceIn(0f, 0.35f))
                }
            }
        }
    }
}

@Composable
fun AmbientCrystalBackdrop(
    blurPercent: Int,
    performanceMode: Boolean,
    modifier: Modifier = Modifier,
) {
    if (performanceMode || blurPercent <= 0) return
    val factor = (blurPercent.coerceIn(0, 100)) / 100f
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val intensity = if (isLight) 0.13f else 0.21f
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val blurModifier = remember(blurPercent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.blur(((22 + factor * 42f).roundToInt()).dp)
        } else {
            Modifier
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .then(blurModifier),
    ) {
        val w = size.width
        val h = size.height
        val radiusMain = maxOf(w, h) * 0.58f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primary.copy(alpha = (intensity * factor).coerceAtMost(0.24f)),
                    Color.Transparent,
                ),
                center = Offset(w * 0.14f, h * 0.10f),
                radius = radiusMain,
            ),
            radius = radiusMain,
            center = Offset(w * 0.14f, h * 0.10f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    secondary.copy(alpha = (intensity * 0.78f * factor).coerceAtMost(0.18f)),
                    Color.Transparent,
                ),
                center = Offset(w * 0.90f, h * 0.34f),
                radius = radiusMain * 0.88f,
            ),
            radius = radiusMain * 0.88f,
            center = Offset(w * 0.90f, h * 0.34f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    tertiary.copy(alpha = (intensity * 0.65f * factor).coerceAtMost(0.15f)),
                    Color.Transparent,
                ),
                center = Offset(w * 0.24f, h * 0.86f),
                radius = radiusMain * 0.82f,
            ),
            radius = radiusMain * 0.82f,
            center = Offset(w * 0.24f, h * 0.86f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primary.copy(alpha = (intensity * 0.52f * factor).coerceAtMost(0.12f)),
                    Color.Transparent,
                ),
                center = Offset(w * 0.82f, h * 0.92f),
                radius = radiusMain * 0.66f,
            ),
            radius = radiusMain * 0.66f,
            center = Offset(w * 0.82f, h * 0.92f),
        )
    }
}
