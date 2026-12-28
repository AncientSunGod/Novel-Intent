package com.lagradost.quicknovel.compose

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Real-time optical liquid-glass backdrop and refraction lens engine powering the
 * experimental Zangetsu / Kototoro / NeoQN floating navigation dock.
 *
 * - Captures a reusable downscaled slice of the sibling content view (`nav_host_fragment`)
 *   into a sharp bitmap (for barrel magnification & refraction inside the floating droplet)
 *   and a 3-pass Gaussian-approximated blurred bitmap (for the frosted Zangetsu dock glass).
 * - On Android 13+ (API 33+), uses a genuine AGSL [RuntimeShader] inside [LiquidLensShaderApi33]
 *   for Snell's-law barrel refraction, edge meniscus warping, RGB chromatic dispersion fringing,
 *   Fresnel chrome rim highlights, top-left specular crescent, and bottom caustic glow.
 * - On Android 6–12 (API 23–32), cleanly falls back to real magnified bitmap clipping plus
 *   multi-layer chromatic dispersion double-rim optics and curved glossy highlights.
 *
 * Zero new dependencies; strict [Build.VERSION.SDK_INT] isolation for ART verifier safety.
 */
@Stable
class LiquidGlassBackdropState(
    private val sourceViewProvider: (() -> View?)?,
) {
    companion object {
        private const val SHARP_DOWNSCALE = 3
        private const val BLUR_DOWNSCALE = 2 // relative to sharp bitmap => effective ~1/6 of screen
        private const val ACTIVE_THROTTLE_MS = 32L
        private const val IDLE_THROTTLE_MS = 96L
    }

    var version by mutableIntStateOf(0)
        private set

    var sharpBitmap: Bitmap? = null
        private set

    var blurredBitmap: Bitmap? = null
        private set

    var captureWindowLeft: Float = 0f
        private set
    var captureWindowTop: Float = 0f
        private set
    var captureWindowWidth: Float = 0f
        private set
    var captureWindowHeight: Float = 0f
        private set

    val hasValidBackdrop: Boolean
        get() = sharpBitmap != null &&
            blurredBitmap != null &&
            sharpBitmap?.isRecycled == false &&
            blurredBitmap?.isRecycled == false &&
            captureWindowWidth > 1f &&
            captureWindowHeight > 1f

    private var sharpCanvas: Canvas? = null
    private var blurCanvas: Canvas? = null
    private var pixelBuffer: IntArray = IntArray(0)
    private var scratchBuffer: IntArray = IntArray(0)
    private var isCapturing: Boolean = false
    private var lastCaptureMs: Long = 0L
    private var dirty: Boolean = true
    private var observedSourceView: View? = null
    private val sourceLoc = IntArray(2)
    private val anchorLoc = IntArray(2)
    private val preDrawListener = ViewTreeObserver.OnPreDrawListener {
        dirty = true
        true
    }
    private val blurDrawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    fun attachObserver() {
        val src = sourceViewProvider?.invoke() ?: return
        if (src === observedSourceView) return
        detachObserver()
        observedSourceView = src
        runCatching {
            src.viewTreeObserver.addOnPreDrawListener(preDrawListener)
        }
        dirty = true
    }

    fun detachObserver() {
        val src = observedSourceView
        if (src != null) {
            runCatching {
                if (src.viewTreeObserver.isAlive) {
                    src.viewTreeObserver.removeOnPreDrawListener(preDrawListener)
                }
            }
        }
        observedSourceView = null
    }

    fun markDirty() {
        dirty = true
    }

    /**
     * Captures the underlying region behind [anchorView] if dirty or forced, throttled cleanly
     * so scrolling and active drag stay silky smooth with zero per-frame bitmap allocations.
     */
    fun captureIfNeeded(
        anchorView: View,
        backgroundColorArgb: Int,
        blurRadius: Int,
        isInteractive: Boolean,
        force: Boolean = false,
    ) {
        if (isCapturing) return
        val sourceView = sourceViewProvider?.invoke() ?: return
        if (sourceView.width <= 0 || sourceView.height <= 0 || !sourceView.isShown) return
        if (anchorView.width <= 0 || anchorView.height <= 0 || !anchorView.isShown) return

        val now = SystemClock.uptimeMillis()
        val throttle = if (isInteractive) ACTIVE_THROTTLE_MS else IDLE_THROTTLE_MS
        if (!force) {
            if (!dirty && hasValidBackdrop) return
            if (hasValidBackdrop && now - lastCaptureMs < throttle) return
        }

        // Capture a generous band matching the dock + popped droplet headroom.
        anchorView.getLocationInWindow(anchorLoc)
        sourceView.getLocationInWindow(sourceLoc)

        val extraPadPx = (24f * anchorView.resources.displayMetrics.density).roundToInt()
        val winLeft = anchorLoc[0].toFloat()
        val winTop = (anchorLoc[1] - extraPadPx).coerceAtLeast(sourceLoc[1]).toFloat()
        val winRight = (anchorLoc[0] + anchorView.width).toFloat()
        val winBottom = (anchorLoc[1] + anchorView.height + extraPadPx / 2).toFloat()
        val winWidth = (winRight - winLeft).coerceAtLeast(16f)
        val winHeight = (winBottom - winTop).coerceAtLeast(16f)

        val sharpW = (winWidth / SHARP_DOWNSCALE).roundToInt().coerceIn(48, 460)
        val sharpH = (winHeight / SHARP_DOWNSCALE).roundToInt().coerceIn(24, 220)
        val blurW = (sharpW / BLUR_DOWNSCALE).coerceIn(24, 230)
        val blurH = (sharpH / BLUR_DOWNSCALE).coerceIn(12, 110)

        val sBmp = ensureSharpBitmap(sharpW, sharpH) ?: return
        val bBmp = ensureBlurBitmap(blurW, blurH) ?: return
        val sCanvas = sharpCanvas ?: Canvas(sBmp).also { sharpCanvas = it }
        val bCanvas = blurCanvas ?: Canvas(bBmp).also { blurCanvas = it }

        isCapturing = true
        dirty = false
        lastCaptureMs = now
        try {
            val cropLeft = winLeft - sourceLoc[0].toFloat()
            val cropTop = winTop - sourceLoc[1].toFloat()
            val scaleX = sharpW.toFloat() / winWidth
            val scaleY = sharpH.toFloat() / winHeight

            sCanvas.drawColor(backgroundColorArgb)
            val saveCount = sCanvas.save()
            sCanvas.scale(scaleX, scaleY)
            sCanvas.translate(-cropLeft, -cropTop)
            sourceView.draw(sCanvas)
            sCanvas.restoreToCount(saveCount)

            // Downsample sharp slice into blur bitmap & apply creamy 3-pass Gaussian box blur.
            val dstRect = RectF(0f, 0f, blurW.toFloat(), blurH.toFloat())
            bCanvas.drawColor(backgroundColorArgb)
            bCanvas.drawBitmap(sBmp, null, dstRect, blurDrawPaint)

            val needed = blurW * blurH
            if (pixelBuffer.size < needed) {
                pixelBuffer = IntArray(needed)
                scratchBuffer = IntArray(needed)
            }
            bBmp.getPixels(pixelBuffer, 0, blurW, 0, 0, blurW, blurH)
            val r = blurRadius.coerceIn(3, 12)
            boxBlurPass(pixelBuffer, scratchBuffer, blurW, blurH, r)
            boxBlurPass(pixelBuffer, scratchBuffer, blurW, blurH, (r * 0.8f).roundToInt().coerceAtLeast(2))
            boxBlurPass(pixelBuffer, scratchBuffer, blurW, blurH, (r * 0.6f).roundToInt().coerceAtLeast(2))
            bBmp.setPixels(pixelBuffer, 0, blurW, 0, 0, blurW, blurH)

            captureWindowLeft = winLeft
            captureWindowTop = winTop
            captureWindowWidth = winWidth
            captureWindowHeight = winHeight
            version++
        } catch (_: Throwable) {
            // Keep prior frame without disturbing UI thread rendering.
        } finally {
            isCapturing = false
        }
    }

    private fun ensureSharpBitmap(w: Int, h: Int): Bitmap? {
        val current = sharpBitmap
        if (current != null && !current.isRecycled && current.width == w && current.height == h) {
            return current
        }
        current?.recycle()
        return runCatching {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                sharpBitmap = it
                sharpCanvas = Canvas(it)
            }
        }.getOrNull()
    }

    private fun ensureBlurBitmap(w: Int, h: Int): Bitmap? {
        val current = blurredBitmap
        if (current != null && !current.isRecycled && current.width == w && current.height == h) {
            return current
        }
        current?.recycle()
        return runCatching {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                blurredBitmap = it
                blurCanvas = Canvas(it)
            }
        }.getOrNull()
    }

    fun release() {
        detachObserver()
        sharpBitmap?.recycle()
        sharpBitmap = null
        sharpCanvas = null
        blurredBitmap?.recycle()
        blurredBitmap = null
        blurCanvas = null
    }
}

/**
 * Draws the live blurred Zangetsu backdrop slice inside the current clipped pill/circle shape
 * using the pill's exact [windowRect] coordinates.
 */
internal fun DrawScope.drawLiveFrostedBackdropSlice(
    backdrop: LiquidGlassBackdropState,
    windowRect: Rect,
    bitmapPaint: Paint,
    srcRect: android.graphics.Rect,
    dstRect: android.graphics.RectF,
) {
    val bmp = backdrop.blurredBitmap ?: return
    if (bmp.isRecycled || !backdrop.hasValidBackdrop) return
    if (windowRect.width <= 1f || windowRect.height <= 1f) return

    val bmpW = bmp.width.toFloat()
    val bmpH = bmp.height.toFloat()
    val normLeft = ((windowRect.left - backdrop.captureWindowLeft) / backdrop.captureWindowWidth).coerceIn(0f, 1f)
    val normTop = ((windowRect.top - backdrop.captureWindowTop) / backdrop.captureWindowHeight).coerceIn(0f, 1f)
    val normRight = ((windowRect.right - backdrop.captureWindowLeft) / backdrop.captureWindowWidth).coerceIn(0f, 1f)
    val normBottom = ((windowRect.bottom - backdrop.captureWindowTop) / backdrop.captureWindowHeight).coerceIn(0f, 1f)

    val sl = (normLeft * bmpW).roundToInt().coerceIn(0, bmp.width - 1)
    val st = (normTop * bmpH).roundToInt().coerceIn(0, bmp.height - 1)
    val sr = (normRight * bmpW).roundToInt().coerceIn(sl + 1, bmp.width)
    val sb = (normBottom * bmpH).roundToInt().coerceIn(st + 1, bmp.height)

    srcRect.set(sl, st, sr, sb)
    dstRect.set(0f, 0f, size.width, size.height)
    drawIntoCanvas { canvas ->
        canvas.nativeCanvas.drawBitmap(bmp, srcRect, dstRect, bitmapPaint)
    }
}

/**
 * Reusable renderer for the unclipped Kototoro + Zangetsu floating liquid-glass droplet.
 */
class LiquidDropletRenderer {
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val clipPath = Path()
    private val boundsF = RectF()
    private val srcRect = android.graphics.Rect()
    private val dstRect = RectF()
    private var shaderHolder: Any? = null

    fun drawDroplet(
        drawScope: DrawScope,
        backdrop: LiquidGlassBackdropState,
        dropletWindowRect: Rect,
        progress: Float,
        velocityX: Float,
        accentColor: Color,
        isLightSurface: Boolean,
    ) {
        val p = progress.coerceIn(0f, 1f)
        if (p <= 0.01f) return
        val w = drawScope.size.width
        val h = drawScope.size.height
        if (w <= 4f || h <= 4f) return
        val corner = h * 0.5f

        // 1. Soft 3D elevated floating shadow directly beneath the liquid droplet.
        drawScope.drawIntoCanvas { canvas ->
            val nc = canvas.nativeCanvas
            val density = drawScope.density
            val outerPad = 8f * density * p
            val shadowTop = 4f * density * p
            shadowPaint.shader = null
            shadowPaint.color = AndroidColor.argb(
                ((if (isLightSurface) 46f else 118f) * p).roundToInt().coerceIn(0, 255),
                0,
                0,
                0,
            )
            boundsF.set(-outerPad * 0.35f, shadowTop * 0.5f, w + outerPad * 0.35f, h + shadowTop * 1.4f)
            nc.drawRoundRect(boundsF, corner + outerPad * 0.3f, corner + outerPad * 0.3f, shadowPaint)

            shadowPaint.color = AndroidColor.argb(
                ((if (isLightSurface) 28f else 72f) * p).roundToInt().coerceIn(0, 255),
                0,
                0,
                0,
            )
            boundsF.set(-outerPad * 0.7f, shadowTop, w + outerPad * 0.7f, h + shadowTop * 2.1f)
            nc.drawRoundRect(boundsF, corner + outerPad * 0.6f, corner + outerPad * 0.6f, shadowPaint)
        }

        // 2. Android 13+ genuine AGSL RuntimeShader barrel refraction + RGB chromatic dispersion!
        val sharpBmp = backdrop.sharpBitmap
        val hasSharp = sharpBmp != null && !sharpBmp.isRecycled && backdrop.hasValidBackdrop
        var renderedWithAgsl = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && hasSharp && sharpBmp != null) {
            val api33 = (shaderHolder as? LiquidLensShaderApi33)
                ?: LiquidLensShaderApi33().also { shaderHolder = it }
            renderedWithAgsl = drawScope.drawWithAgsl(
                api33 = api33,
                sharpBmp = sharpBmp,
                backdrop = backdrop,
                dropletWindowRect = dropletWindowRect,
                width = w,
                height = h,
                cornerRadius = corner,
                progress = p,
                velocityX = velocityX,
                accentColor = accentColor,
                isLightSurface = isLightSurface,
            )
        }

        // 3. High-craft optical Canvas fallback (API 23–32, or if shader unavailable/no backdrop yet).
        if (!renderedWithAgsl) {
            drawOpticalFallback(
                drawScope = drawScope,
                sharpBmp = if (hasSharp) sharpBmp else null,
                backdrop = backdrop,
                dropletWindowRect = dropletWindowRect,
                width = w,
                height = h,
                cornerRadius = corner,
                progress = p,
                accentColor = accentColor,
                isLightSurface = isLightSurface,
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun DrawScope.drawWithAgsl(
        api33: LiquidLensShaderApi33,
        sharpBmp: Bitmap,
        backdrop: LiquidGlassBackdropState,
        dropletWindowRect: Rect,
        width: Float,
        height: Float,
        cornerRadius: Float,
        progress: Float,
        velocityX: Float,
        accentColor: Color,
        isLightSurface: Boolean,
    ): Boolean {
        val sx = sharpBmp.width.toFloat() / backdrop.captureWindowWidth.coerceAtLeast(1f)
        val sy = sharpBmp.height.toFloat() / backdrop.captureWindowHeight.coerceAtLeast(1f)
        val originX = (dropletWindowRect.left - backdrop.captureWindowLeft) * sx
        val originY = (dropletWindowRect.top - backdrop.captureWindowTop) * sy
        val stepX = (dropletWindowRect.width * sx) / width.coerceAtLeast(1f)
        val stepY = (dropletWindowRect.height * sy) / height.coerceAtLeast(1f)

        var ok = false
        drawIntoCanvas { canvas ->
            ok = api33.render(
                nativeCanvas = canvas.nativeCanvas,
                backdropBitmap = sharpBmp,
                width = width,
                height = height,
                cornerRadius = cornerRadius,
                backdropOriginX = originX,
                backdropOriginY = originY,
                backdropStepX = stepX,
                backdropStepY = stepY,
                progress = progress,
                velocityX = velocityX,
                accentArgb = accentColor.toArgb(),
                isLightSurface = isLightSurface,
                density = density,
            )
        }
        return ok
    }

    private fun drawOpticalFallback(
        drawScope: DrawScope,
        sharpBmp: Bitmap?,
        backdrop: LiquidGlassBackdropState,
        dropletWindowRect: Rect,
        width: Float,
        height: Float,
        cornerRadius: Float,
        progress: Float,
        accentColor: Color,
        isLightSurface: Boolean,
    ) {
        with(drawScope) {
            drawIntoCanvas { canvas ->
                val nc = canvas.nativeCanvas
                boundsF.set(0f, 0f, width, height)
                clipPath.reset()
                clipPath.addRoundRect(boundsF, cornerRadius, cornerRadius, Path.Direction.CW)

                val save = nc.save()
                nc.clipPath(clipPath)

                // Magnified real backdrop slice (~1.16x zoom inside the curved glass droplet)
                if (sharpBmp != null && !sharpBmp.isRecycled && backdrop.hasValidBackdrop) {
                    val bmpW = sharpBmp.width.toFloat()
                    val bmpH = sharpBmp.height.toFloat()
                    val centerNormX = ((dropletWindowRect.center.x - backdrop.captureWindowLeft) / backdrop.captureWindowWidth).coerceIn(0f, 1f)
                    val centerNormY = ((dropletWindowRect.center.y - backdrop.captureWindowTop) / backdrop.captureWindowHeight).coerceIn(0f, 1f)
                    val zoom = 1.18f
                    val halfNormW = (dropletWindowRect.width / backdrop.captureWindowWidth) / (2f * zoom)
                    val halfNormH = (dropletWindowRect.height / backdrop.captureWindowHeight) / (2f * zoom)
                    val sl = ((centerNormX - halfNormW) * bmpW).roundToInt().coerceIn(0, sharpBmp.width - 2)
                    val st = ((centerNormY - halfNormH) * bmpH).roundToInt().coerceIn(0, sharpBmp.height - 2)
                    val sr = ((centerNormX + halfNormW) * bmpW).roundToInt().coerceIn(sl + 1, sharpBmp.width)
                    val sb = ((centerNormY + halfNormH) * bmpH).roundToInt().coerceIn(st + 1, sharpBmp.height)
                    srcRect.set(sl, st, sr, sb)
                    dstRect.set(0f, 0f, width, height)
                    bitmapPaint.alpha = (232f * progress).roundToInt().coerceIn(0, 255)
                    nc.drawBitmap(sharpBmp, srcRect, dstRect, bitmapPaint)
                } else {
                    fillPaint.shader = null
                    fillPaint.color = AndroidColor.argb(
                        ((if (isLightSurface) 96f else 118f) * progress).roundToInt().coerceIn(0, 255),
                        if (isLightSurface) 244 else 22,
                        if (isLightSurface) 248 else 28,
                        if (isLightSurface) 255 else 38,
                    )
                    nc.drawRect(boundsF, fillPaint)
                }

                // Clear glass body sheen + subtle icy interior illumination
                fillPaint.shader = RadialGradient(
                    width * 0.48f,
                    height * 0.42f,
                    maxOf(width, height) * 0.68f,
                    intArrayOf(
                        AndroidColor.argb(((if (isLightSurface) 88f else 52f) * progress).roundToInt(), 255, 255, 255),
                        AndroidColor.argb((30f * progress).roundToInt(), 168, 236, 255),
                        AndroidColor.argb((26f * progress).roundToInt(), AndroidColor.red(accentColor.toArgb()), AndroidColor.green(accentColor.toArgb()), AndroidColor.blue(accentColor.toArgb())),
                        AndroidColor.TRANSPARENT,
                    ),
                    floatArrayOf(0f, 0.36f, 0.72f, 1f),
                    Shader.TileMode.CLAMP,
                )
                nc.drawRect(boundsF, fillPaint)

                // Darkened inner meniscus depth vignette right along the rim (3D convex lens!)
                strokePaint.shader = null
                strokePaint.strokeWidth = 7f * density
                strokePaint.color = AndroidColor.argb((44f * progress).roundToInt(), 0, 8, 20)
                nc.drawRoundRect(boundsF, cornerRadius, cornerRadius, strokePaint)

                // Top glossy dome specular crescent
                fillPaint.shader = LinearGradient(
                    0f,
                    0f,
                    0f,
                    height * 0.48f,
                    intArrayOf(
                        AndroidColor.argb(((if (isLightSurface) 195f else 150f) * progress).roundToInt(), 255, 255, 255),
                        AndroidColor.argb((42f * progress).roundToInt(), 220, 246, 255),
                        AndroidColor.TRANSPARENT,
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP,
                )
                dstRect.set(width * 0.08f, 2f * density, width * 0.92f, height * 0.44f)
                nc.drawRoundRect(dstRect, cornerRadius * 0.7f, cornerRadius * 0.7f, fillPaint)

                // Bottom caustic bounce arc
                fillPaint.shader = LinearGradient(
                    0f,
                    height * 0.62f,
                    0f,
                    height,
                    intArrayOf(
                        AndroidColor.TRANSPARENT,
                        AndroidColor.argb((84f * progress).roundToInt(), 184, 236, 255),
                    ),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
                dstRect.set(width * 0.14f, height * 0.66f, width * 0.86f, height - 2f * density)
                nc.drawRoundRect(dstRect, cornerRadius * 0.6f, cornerRadius * 0.6f, fillPaint)

                nc.restoreToCount(save)
            }

            // Outer chromatic dispersion fringe (cyan + subtle violet edge split)
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF8BE9FF).copy(alpha = 0.62f * progress),
                        Color.Transparent,
                        Color(0xFFFFB8D9).copy(alpha = 0.48f * progress),
                        Color(0xFF9BE7FF).copy(alpha = 0.56f * progress),
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(width, height),
                ),
                topLeft = Offset(-0.7.dp.toPx(), -0.7.dp.toPx()),
                size = Size(width + 1.4.dp.toPx(), height + 1.4.dp.toPx()),
                cornerRadius = CornerRadius(cornerRadius + 0.7.dp.toPx(), cornerRadius + 0.7.dp.toPx()),
                style = Stroke(width = 1.6.dp.toPx()),
            )

            // Crisp razor-sharp Fresnel chrome specular outer rim
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.96f * progress),
                        Color(0xFFD6F5FF).copy(alpha = 0.72f * progress),
                        accentColor.copy(alpha = 0.48f * progress),
                        Color.White.copy(alpha = 0.36f * progress),
                        Color.White.copy(alpha = 0.90f * progress),
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(width, height),
                ),
                cornerRadius = CornerRadius(cornerRadius, cornerRadius),
                style = Stroke(width = 1.8.dp.toPx()),
            )
        }
    }
}

/**
 * Isolated Android 13+ (API 33+) AGSL [RuntimeShader] implementation for true real-time
 * Snell's-law barrel refraction, edge meniscus warping, RGB chromatic dispersion fringing,
 * Fresnel chrome rim lighting, glossy dome crescent, and bottom caustic glow.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class LiquidLensShaderApi33 {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var shader: RuntimeShader? = null
    private var lastBitmap: Bitmap? = null
    private var lastBitmapGen: Int = -1
    private var backdropShader: BitmapShader? = null
    private var failed: Boolean = false

    private val agslSource = """
        uniform shader uBackdrop;
        uniform float2 uResolution;
        uniform float2 uBackdropOrigin;
        uniform float2 uBackdropStep;
        uniform float2 uBackdropSize;
        uniform float uCornerRadius;
        uniform float uProgress;
        uniform float uVelocityX;
        uniform float uIsLight;
        uniform float4 uAccent;
        uniform float uDensity;

        float sdRoundedBox(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + float2(r);
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
        }

        half4 sampleClamped(float2 localPx) {
            float2 uv = uBackdropOrigin + localPx * uBackdropStep;
            uv = clamp(uv, float2(0.5), max(uBackdropSize - float2(0.5), float2(0.5)));
            return uBackdrop.eval(uv);
        }

        half4 main(float2 fragCoord) {
            float2 halfRes = max(uResolution * 0.5, float2(1.0));
            float2 p = fragCoord - halfRes;
            float r = min(uCornerRadius, min(halfRes.x, halfRes.y));
            float dist = sdRoundedBox(p, halfRes - float2(1.0), r);

            // Crisp anti-aliased edge mask
            float mask = clamp(1.0 - smoothstep(-1.1, 1.1, dist), 0.0, 1.0);
            if (mask <= 0.001) {
                return half4(0.0);
            }

            // Compute smooth outward SDF normal
            float eps = 1.5;
            float dx = sdRoundedBox(p + float2(eps, 0.0), halfRes - float2(1.0), r)
                     - sdRoundedBox(p - float2(eps, 0.0), halfRes - float2(1.0), r);
            float dy = sdRoundedBox(p + float2(0.0, eps), halfRes - float2(1.0), r)
                     - sdRoundedBox(p - float2(0.0, eps), halfRes - float2(1.0), r);
            float2 n = normalize(float2(dx, dy) + float2(1e-5, 0.0));

            // Dome meniscus depth: 0 at outer edge -> 1 inside flat center
            float bevel = max(min(halfRes.x, halfRes.y) * 0.52, 10.0 * uDensity);
            float edgeT = clamp(1.0 + dist / bevel, 0.0, 1.0);
            float curve = pow(max(edgeT, 1e-4), 2.35);

            // Gentle barrel magnification at center + strong meniscus edge pull like thick crystal!
            float2 magOffset = p * (-0.14 * uProgress);
            float2 velShear = float2(clamp(uVelocityX, -24.0, 24.0) * 0.35 * curve, 0.0);
            float2 refrOffset = n * (-curve * 18.0 * uDensity * uProgress) + magOffset + velShear;

            // RGB chromatic dispersion fringing along curved meniscus rim
            float dispersion = (0.06 + 0.14 * curve) * uProgress;
            float2 uvR = fragCoord + refrOffset * (1.0 - dispersion);
            float2 uvG = fragCoord + refrOffset;
            float2 uvB = fragCoord + refrOffset * (1.0 + dispersion);

            half3 col;
            col.r = sampleClamped(uvR).r;
            col.g = sampleClamped(uvG).g;
            col.b = sampleClamped(uvB).b;

            // Slight clarity boost & crystal glass body tint so dark scenes still glow richly
            half3 lumaBoost = col * (uIsLight > 0.5 ? 1.04 : 1.22);
            half3 frostTint = uIsLight > 0.5
                ? half3(0.95, 0.98, 1.0)
                : half3(0.84, 0.92, 1.0);
            half3 glassCol = mix(lumaBoost, frostTint, half((uIsLight > 0.5 ? 0.16 : 0.10) * uProgress));

            // Inner meniscus subtle dark refraction lip for authentic 3D thickness
            float innerLip = smoothstep(0.18, 0.85, edgeT) * (1.0 - smoothstep(0.85, 1.0, edgeT));
            glassCol = mix(glassCol, half3(0.02, 0.05, 0.10), half(innerLip * (uIsLight > 0.5 ? 0.08 : 0.24)));

            // Glossy top-left dome specular crescent
            float2 normP = p / halfRes;
            float topCrescent = smoothstep(-0.92, -0.58, normP.y) * (1.0 - smoothstep(-0.58, -0.05, normP.y));
            float topMask = smoothstep(1.0, 0.22, abs(normP.x));
            glassCol += half3(1.0, 1.0, 1.0) * half(topCrescent * topMask * 0.26 * uProgress);

            // Subtle icy bottom-right caustic bounce arc
            float botArc = smoothstep(0.18, 0.72, normP.y) * smoothstep(0.98, 0.58, normP.y) * edgeT;
            float botSide = smoothstep(-0.25, 0.85, normP.x + normP.y * 0.4);
            glassCol += half3(0.68, 0.92, 1.0) * half(botArc * botSide * 0.28 * uProgress);

            // Subtle active accent glow trapped inside the bottom edge of the droplet
            float accentBand = smoothstep(0.2, 0.95, edgeT) * smoothstep(-0.1, 0.9, normP.y);
            glassCol += half3(uAccent.rgb) * half(accentBand * 0.14 * uProgress);

            // Razor-sharp Fresnel chrome specular rim + chromatic cyan/rose edge glint
            float rimWidth = max(1.6 * uDensity, 2.2);
            float rim = clamp(1.0 - abs(dist + rimWidth * 0.35) / rimWidth, 0.0, 1.0);
            float diagSpec = 0.42 + 0.58 * pow(max(abs(dot(n, normalize(float2(-0.68, -0.73)))), 1e-4), 1.6);
            half3 rimColor = mix(
                half3(0.72, 0.93, 1.0),
                half3(1.0, 1.0, 1.0),
                half(diagSpec)
            );
            float chromaticRim = smoothstep(0.05, 0.55, curve) * rim;
            half3 fringeShift = half3(0.98, 0.72, 0.92) * half(smoothstep(-0.2, 0.9, n.x))
                              + half3(0.56, 0.92, 1.0) * half(smoothstep(-0.2, 0.9, -n.x));
            glassCol = mix(glassCol, rimColor, half(rim * (0.62 + 0.34 * diagSpec) * uProgress));
            glassCol += fringeShift * half(chromaticRim * 0.18 * uProgress);

            float outAlpha = mask * uProgress;
            return half4(clamp(glassCol, half3(0.0), half3(1.0)) * half(outAlpha), half(outAlpha));
        }
    """.trimIndent()

    fun render(
        nativeCanvas: Canvas,
        backdropBitmap: Bitmap,
        width: Float,
        height: Float,
        cornerRadius: Float,
        backdropOriginX: Float,
        backdropOriginY: Float,
        backdropStepX: Float,
        backdropStepY: Float,
        progress: Float,
        velocityX: Float,
        accentArgb: Int,
        isLightSurface: Boolean,
        density: Float,
    ): Boolean {
        if (failed) return false
        return try {
            val rs = shader ?: RuntimeShader(agslSource).also { shader = it }
            val gen = backdropBitmap.generationId
            if (backdropShader == null || lastBitmap !== backdropBitmap || lastBitmapGen != gen) {
                backdropShader = BitmapShader(
                    backdropBitmap,
                    Shader.TileMode.CLAMP,
                    Shader.TileMode.CLAMP,
                ).apply {
                    setLocalMatrix(Matrix())
                }
                lastBitmap = backdropBitmap
                lastBitmapGen = gen
            }
            val bShader = backdropShader ?: return false
            rs.setInputShader("uBackdrop", bShader)
            rs.setFloatUniform("uResolution", width, height)
            rs.setFloatUniform("uBackdropOrigin", backdropOriginX, backdropOriginY)
            rs.setFloatUniform("uBackdropStep", backdropStepX, backdropStepY)
            rs.setFloatUniform("uBackdropSize", backdropBitmap.width.toFloat(), backdropBitmap.height.toFloat())
            rs.setFloatUniform("uCornerRadius", cornerRadius)
            rs.setFloatUniform("uProgress", progress)
            rs.setFloatUniform("uVelocityX", velocityX)
            rs.setFloatUniform("uIsLight", if (isLightSurface) 1f else 0f)
            rs.setFloatUniform(
                "uAccent",
                AndroidColor.red(accentArgb) / 255f,
                AndroidColor.green(accentArgb) / 255f,
                AndroidColor.blue(accentArgb) / 255f,
                AndroidColor.alpha(accentArgb) / 255f,
            )
            rs.setFloatUniform("uDensity", density)
            paint.shader = rs
            nativeCanvas.drawRect(0f, 0f, width, height, paint)
            paint.shader = null
            true
        } catch (_: Throwable) {
            failed = true
            false
        }
    }
}

private fun boxBlurPass(pixels: IntArray, scratch: IntArray, w: Int, h: Int, radius: Int) {
    if (w <= 0 || h <= 0 || radius <= 0) return
    val window = radius * 2 + 1

    // Horizontal pass: pixels -> scratch
    for (y in 0 until h) {
        val rowOffset = y * w
        var rSum = 0
        var gSum = 0
        var bSum = 0

        for (i in -radius..radius) {
            val px = pixels[rowOffset + i.coerceIn(0, w - 1)]
            rSum += (px ushr 16) and 0xFF
            gSum += (px ushr 8) and 0xFF
            bSum += px and 0xFF
        }

        for (x in 0 until w) {
            scratch[rowOffset + x] = (0xFF shl 24) or
                ((rSum / window) shl 16) or
                ((gSum / window) shl 8) or
                (bSum / window)

            val removeX = (x - radius).coerceIn(0, w - 1)
            val addX = (x + radius + 1).coerceIn(0, w - 1)
            val pOut = pixels[rowOffset + removeX]
            val pIn = pixels[rowOffset + addX]
            rSum += ((pIn ushr 16) and 0xFF) - ((pOut ushr 16) and 0xFF)
            gSum += ((pIn ushr 8) and 0xFF) - ((pOut ushr 8) and 0xFF)
            bSum += (pIn and 0xFF) - (pOut and 0xFF)
        }
    }

    // Vertical pass: scratch -> pixels
    for (x in 0 until w) {
        var rSum = 0
        var gSum = 0
        var bSum = 0

        for (i in -radius..radius) {
            val py = scratch[i.coerceIn(0, h - 1) * w + x]
            rSum += (py ushr 16) and 0xFF
            gSum += (py ushr 8) and 0xFF
            bSum += py and 0xFF
        }

        for (y in 0 until h) {
            pixels[y * w + x] = (0xFF shl 24) or
                ((rSum / window) shl 16) or
                ((gSum / window) shl 8) or
                (bSum / window)

            val removeY = (y - radius).coerceIn(0, h - 1)
            val addY = (y + radius + 1).coerceIn(0, h - 1)
            val pOut = scratch[removeY * w + x]
            val pIn = scratch[addY * w + x]
            rSum += ((pIn ushr 16) and 0xFF) - ((pOut ushr 16) and 0xFF)
            gSum += ((pIn ushr 8) and 0xFF) - ((pOut ushr 8) and 0xFF)
            bSum += (pIn and 0xFF) - (pOut and 0xFF)
        }
    }
}
