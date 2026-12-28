package com.lagradost.quicknovel.compose

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.drawable.Drawable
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
import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * High-speed Liquid Glass engine inspired directly by `Kyant0/AndroidLiquidGlass`
 * (the open-source backdrop library credited by Kototoro):
 *
 * - **Android 12+ (API 31+) GPU `RenderNode` + `RenderEffect` backdrop**:
 *   Records the underlying `nav_host_fragment` display list directly on the GPU — ZERO
 *   `getPixels()`, ZERO `setPixels()`, ZERO CPU `boxBlurPass()`! Chains a silky moderate
 *   Gaussian blur with a `1.55×` saturation/vibrancy `ColorMatrix` so colors behind the
 *   glass stay rich, vibrant, and clearly legible instead of turning into smoky gray mush.
 * - **Android 13+ (API 33+) GPU AGSL `circleMap` SDF Refraction Lens**:
 *   Uses `RenderEffect.createRuntimeShaderEffect` on a dedicated `RenderNode` with the
 *   exact `circleMap(x) = 1 - sqrt(1 - x^2)` rounded-rect meniscus profile from
 *   `AndroidLiquidGlass` — calm crisp 1:1 center, genuine curved glass border bending,
 *   hairline RGB chromatic aberration on the bevel edge, and directional Fresnel specular
 *   rim (`Highlight.Default`). ZERO fake sinusoidal water ripples, ZERO center zoom,
 *   ZERO frame-by-frame bitmap allocation!
 * - **Android 6–11 (API 23–30) lightweight fallback**:
 *   Uses a gentle downscale (4× total instead of 8×) with a single light blur pass and
 *   matching `1.55×` vibrancy `ColorMatrixColorFilter` so colors still shine through clearly.
 */
@Stable
class LiquidGlassBackdropState(
    private val sourceViewProvider: (() -> View?)?,
) {
    companion object {
        // Gentle fallback downscale so older devices preserve vivid colors instead of flat mush.
        private const val FALLBACK_SHARP_DOWNSCALE = 2
        private const val FALLBACK_BLUR_DOWNSCALE = 2
        private const val GPU_RECORD_THROTTLE_MS = 32L
        private const val CPU_RECORD_THROTTLE_MS = 180L
        private const val PADDING_TOP_DP = 24f
        private const val PADDING_BOTTOM_DP = 14f
    }

    var version by mutableIntStateOf(0)
        private set

    // Software fallback state (used only on API < 31 or non-hardware-accelerated canvases)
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

    val hasValidGpuBackdrop: Boolean
        get() = gpuBackdropReady && captureWindowWidth > 1f && captureWindowHeight > 1f

    val hasValidBitmapBackdrop: Boolean
        get() = blurredBitmap != null &&
            blurredBitmap?.isRecycled == false &&
            captureWindowWidth > 1f &&
            captureWindowHeight > 1f

    val hasValidBackdrop: Boolean
        get() = hasValidGpuBackdrop || hasValidBitmapBackdrop

    private var gpuBackdropReady: Boolean = false
    private var gpuHolder: Any? = null

    private var sharpBitmap: Bitmap? = null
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
    private val vibrancyFilter = createVibrancyColorFilter()
    private val blurDrawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = vibrancyFilter
    }
    private val scrollChangedListener = ViewTreeObserver.OnScrollChangedListener {
        dirty = true
    }

    fun attachObserver() {
        val src = sourceViewProvider?.invoke() ?: return
        if (src === observedSourceView) return
        detachObserver()
        observedSourceView = src
        runCatching {
            src.viewTreeObserver.addOnScrollChangedListener(scrollChangedListener)
        }
        dirty = true
    }

    fun detachObserver() {
        val src = observedSourceView
        if (src != null) {
            runCatching {
                if (src.viewTreeObserver.isAlive) {
                    src.viewTreeObserver.removeOnScrollChangedListener(scrollChangedListener)
                }
            }
        }
        observedSourceView = null
    }

    fun markDirty() {
        dirty = true
        version++
    }

    /**
     * Updates the live GPU `RenderNode` backdrop on Android 12+ (API 31+) with near-zero CPU cost,
     * falling back cleanly to a low-downscale vibrant bitmap blur on Android 6–11.
     */
    fun captureIfNeeded(
        anchorView: View,
        backgroundColorArgb: Int,
        blurRadiusDp: Float,
        isInteractive: Boolean,
        force: Boolean = false,
    ) {
        if (isCapturing) return
        if (isInteractive && hasValidBackdrop && !force) return
        val sourceView = sourceViewProvider?.invoke() ?: return
        if (sourceView.width <= 0 || sourceView.height <= 0 || !sourceView.isShown) return
        if (anchorView.width <= 0 || anchorView.height <= 0 || !anchorView.isShown) return

        val density = anchorView.resources.displayMetrics.density.coerceAtLeast(1f)
        val useGpu = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && anchorView.isHardwareAccelerated
        val throttleMs = if (useGpu) GPU_RECORD_THROTTLE_MS else CPU_RECORD_THROTTLE_MS
        val now = SystemClock.uptimeMillis()
        if (!force) {
            if (!dirty && hasValidBackdrop) return
            if (hasValidBackdrop && now - lastCaptureMs < throttleMs) return
        }

        anchorView.getLocationInWindow(anchorLoc)
        sourceView.getLocationInWindow(sourceLoc)

        val padTopPx = (PADDING_TOP_DP * density).roundToInt()
        val padBotPx = (PADDING_BOTTOM_DP * density).roundToInt()
        val winLeft = anchorLoc[0].toFloat()
        val winTop = (anchorLoc[1] - padTopPx).coerceAtLeast(sourceLoc[1]).toFloat()
        val winRight = (anchorLoc[0] + anchorView.width).toFloat()
        val winBottom = (anchorLoc[1] + anchorView.height + padBotPx).coerceAtMost(sourceLoc[1] + sourceView.height).toFloat()
        val winWidth = (winRight - winLeft).coerceAtLeast(16f)
        val winHeight = (winBottom - winTop).coerceAtLeast(16f)
        val cropLeft = winLeft - sourceLoc[0].toFloat()
        val cropTop = winTop - sourceLoc[1].toFloat()
        val blurPx = (blurRadiusDp * density).coerceIn(2f, 28f)

        isCapturing = true
        dirty = false
        lastCaptureMs = now
        try {
            if (useGpu) {
                val api31 = (gpuHolder as? GpuBackdropApi31)
                    ?: GpuBackdropApi31(vibrancyFilter).also { gpuHolder = it }
                val ok = api31.record(
                    sourceView = sourceView,
                    backgroundColorArgb = backgroundColorArgb,
                    cropLeft = cropLeft,
                    cropTop = cropTop,
                    sliceWidth = winWidth,
                    sliceHeight = winHeight,
                    blurRadiusPx = blurPx,
                )
                if (ok) {
                    gpuBackdropReady = true
                    captureWindowLeft = winLeft
                    captureWindowTop = winTop
                    captureWindowWidth = winWidth
                    captureWindowHeight = winHeight
                    version++
                    return
                }
            }

            // Software fallback (API 23–30 or non-HW canvas)
            val sharpW = (winWidth / FALLBACK_SHARP_DOWNSCALE).roundToInt().coerceIn(80, 560)
            val sharpH = (winHeight / FALLBACK_SHARP_DOWNSCALE).roundToInt().coerceIn(32, 220)
            val blurW = (sharpW / FALLBACK_BLUR_DOWNSCALE).coerceIn(40, 280)
            val blurH = (sharpH / FALLBACK_BLUR_DOWNSCALE).coerceIn(16, 110)

            val sBmp = ensureSharpBitmap(sharpW, sharpH) ?: return
            val bBmp = ensureBlurBitmap(blurW, blurH) ?: return
            val sCanvas = sharpCanvas ?: Canvas(sBmp).also { sharpCanvas = it }
            val bCanvas = blurCanvas ?: Canvas(bBmp).also { blurCanvas = it }

            sCanvas.drawColor(backgroundColorArgb)
            val saveCount = sCanvas.save()
            sCanvas.scale(sharpW.toFloat() / winWidth, sharpH.toFloat() / winHeight)
            sCanvas.translate(-cropLeft, -cropTop)
            sourceView.draw(sCanvas)
            sCanvas.restoreToCount(saveCount)

            bCanvas.drawColor(backgroundColorArgb)
            bCanvas.drawBitmap(sBmp, null, RectF(0f, 0f, blurW.toFloat(), blurH.toFloat()), blurDrawPaint)

            val needed = blurW * blurH
            if (pixelBuffer.size < needed) {
                pixelBuffer = IntArray(needed)
                scratchBuffer = IntArray(needed)
            }
            bBmp.getPixels(pixelBuffer, 0, blurW, 0, 0, blurW, blurH)
            // Single light pass preserves underlying colors & shapes cleanly.
            val r = (blurRadiusDp * 0.28f).roundToInt().coerceIn(1, 3)
            boxBlurPass(pixelBuffer, scratchBuffer, blurW, blurH, r)
            bBmp.setPixels(pixelBuffer, 0, blurW, 0, 0, blurW, blurH)

            gpuBackdropReady = false
            captureWindowLeft = winLeft
            captureWindowTop = winTop
            captureWindowWidth = winWidth
            captureWindowHeight = winHeight
            version++
        } catch (_: Throwable) {
            // Preserve prior frame quietly
        } finally {
            isCapturing = false
        }
    }

    /**
     * Draws the live GPU-blurred + vibrancy-boosted backdrop slice into [nativeCanvas], aligned
     * precisely to [windowRect]. Returns true if drawn via GPU RenderNode.
     */
    fun drawBackdropIntoCanvas(
        nativeCanvas: Canvas,
        windowRect: Rect,
        bitmapPaint: Paint,
        srcRect: android.graphics.Rect,
        dstRect: RectF,
    ): Boolean {
        if (windowRect.width <= 1f || windowRect.height <= 1f) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && gpuBackdropReady && nativeCanvas.isHardwareAccelerated) {
            val api31 = gpuHolder as? GpuBackdropApi31
            if (api31 != null && api31.draw(
                    nativeCanvas = nativeCanvas,
                    offsetX = -(windowRect.left - captureWindowLeft),
                    offsetY = -(windowRect.top - captureWindowTop),
                )
            ) {
                return true
            }
        }

        val bmp = blurredBitmap ?: return false
        if (bmp.isRecycled || !hasValidBitmapBackdrop) return false
        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        val normLeft = ((windowRect.left - captureWindowLeft) / captureWindowWidth).coerceIn(0f, 1f)
        val normTop = ((windowRect.top - captureWindowTop) / captureWindowHeight).coerceIn(0f, 1f)
        val normRight = ((windowRect.right - captureWindowLeft) / captureWindowWidth).coerceIn(0f, 1f)
        val normBottom = ((windowRect.bottom - captureWindowTop) / captureWindowHeight).coerceIn(0f, 1f)

        val sl = (normLeft * bw).roundToInt().coerceIn(0, bmp.width - 1)
        val st = (normTop * bh).roundToInt().coerceIn(0, bmp.height - 1)
        val sr = (normRight * bw).roundToInt().coerceIn(sl + 1, bmp.width)
        val sb = (normBottom * bh).roundToInt().coerceIn(st + 1, bmp.height)

        srcRect.set(sl, st, sr, sb)
        dstRect.set(0f, 0f, windowRect.width, windowRect.height)
        nativeCanvas.drawBitmap(bmp, srcRect, dstRect, bitmapPaint)
        return true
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
        gpuBackdropReady = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (gpuHolder as? GpuBackdropApi31)?.release()
        }
        gpuHolder = null
        sharpBitmap?.recycle()
        sharpBitmap = null
        sharpCanvas = null
        blurredBitmap?.recycle()
        blurredBitmap = null
        blurCanvas = null
    }
}

/**
 * Isolated Android 12+ (API 31+) GPU backdrop node mirroring `Kyant0/AndroidLiquidGlass`:
 * records the underlying view display list onto a tiny `RenderNode` and chains a silky
 * GPU Gaussian blur with a `1.55×` vibrancy `ColorMatrix`. Zero CPU pixel readback.
 */
@RequiresApi(Build.VERSION_CODES.S)
private class GpuBackdropApi31(
    private val vibrancyFilter: ColorMatrixColorFilter,
) {
    private val node = RenderNode("CrystalGlassBackdrop")
    private var lastBlurPx: Float = -1f
    private var hasContent: Boolean = false
    private var failed: Boolean = false

    fun record(
        sourceView: View,
        backgroundColorArgb: Int,
        cropLeft: Float,
        cropTop: Float,
        sliceWidth: Float,
        sliceHeight: Float,
        blurRadiusPx: Float,
    ): Boolean {
        if (failed) return false
        val w = sliceWidth.roundToInt().coerceAtLeast(1)
        val h = sliceHeight.roundToInt().coerceAtLeast(1)
        return try {
            node.setPosition(0, 0, w, h)
            if (abs(blurRadiusPx - lastBlurPx) > 0.5f) {
                lastBlurPx = blurRadiusPx
                val blurEffect = RenderEffect.createBlurEffect(
                    blurRadiusPx,
                    blurRadiusPx,
                    Shader.TileMode.CLAMP,
                )
                val vibrancyEffect = RenderEffect.createColorFilterEffect(vibrancyFilter)
                node.setRenderEffect(RenderEffect.createChainEffect(vibrancyEffect, blurEffect))
            }
            val rec = node.beginRecording(w, h)
            try {
                rec.drawColor(backgroundColorArgb)
                rec.clipRect(0f, 0f, w.toFloat(), h.toFloat())
                rec.translate(-cropLeft, -cropTop)
                sourceView.draw(rec)
            } finally {
                node.endRecording()
            }
            hasContent = true
            true
        } catch (_: Throwable) {
            failed = true
            hasContent = false
            false
        }
    }

    fun draw(nativeCanvas: Canvas, offsetX: Float, offsetY: Float): Boolean {
        if (failed || !hasContent || !nativeCanvas.isHardwareAccelerated) return false
        val save = nativeCanvas.save()
        nativeCanvas.translate(offsetX, offsetY)
        nativeCanvas.drawRenderNode(node)
        nativeCanvas.restoreToCount(save)
        return true
    }

    fun release() {
        hasContent = false
        node.discardDisplayList()
    }
}

/**
 * Draws the live frosted + vibrancy-boosted backdrop slice inside the current clipped pill/circle.
 */
internal fun DrawScope.drawLiveFrostedBackdropSlice(
    backdrop: LiquidGlassBackdropState,
    windowRect: Rect,
    bitmapPaint: Paint,
    srcRect: android.graphics.Rect,
    dstRect: RectF,
) {
    if (!backdrop.hasValidBackdrop || windowRect.width <= 1f || windowRect.height <= 1f) return
    drawIntoCanvas { canvas ->
        backdrop.drawBackdropIntoCanvas(
            nativeCanvas = canvas.nativeCanvas,
            windowRect = windowRect,
            bitmapPaint = bitmapPaint,
            srcRect = srcRect,
            dstRect = dstRect,
        )
    }
}

/**
 * Zero-lag renderer for the Kototoro / Zangetsu floating liquid-glass capsule.
 *
 * Uses Android 13+ GPU `RenderNode` + `RenderEffect.createRuntimeShaderEffect` with the
 * real `circleMap(x) = 1 - sqrt(1 - x^2)` rounded-rect optical meniscus refraction shader
 * from `Kyant0/AndroidLiquidGlass` — crisp 1:1 un-zoomed center, smooth curved bending of
 * the actual horizontal dock borders and vector icons right along the outer bevel, hairline
 * RGB chromatic dispersion, and directional Fresnel glass highlight (`Highlight.Default`).
 * Zero `sin()` water ripple rings, zero CPU bitmap readback, zero fake duplicate big logo.
 */
class LiquidDropletRenderer {
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val clipPath = Path()
    private val boundsF = RectF()
    private val srcRect = android.graphics.Rect()
    private val dstRect = RectF()

    private val drawableCache = HashMap<Int, Drawable>()
    private val glowMatrix = Matrix()
    private var cachedGlowShader: RadialGradient? = null
    private var cachedGlowColorRgb: Int = 0
    private var cachedGlowRadius: Float = -1f
    private var sceneBitmap: Bitmap? = null
    private var sceneCanvas: Canvas? = null
    private var lensHolder: Any? = null

    fun release() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            (lensHolder as? GpuGlassLensApi33)?.release()
        }
        lensHolder = null
        sceneBitmap?.recycle()
        sceneBitmap = null
        sceneCanvas = null
        drawableCache.clear()
    }

    fun drawGlassLens(
        drawScope: DrawScope,
        context: Context,
        backdrop: LiquidGlassBackdropState,
        leftPillWindowRect: Rect,
        dropletWindowRect: Rect,
        iconResIds: IntArray,
        animatedFraction: Float,
        progress: Float,
        velocityX: Float,
        accentColor: Color,
        inactiveColor: Color,
        isLightSurface: Boolean,
        glassTintArgb: Int,
        unreadUpdatesCount: Int,
        updatesTabIndex: Int,
        errorColorArgb: Int,
    ) {
        val p = progress.coerceIn(0f, 1f)
        if (p <= 0.01f) return
        val w = drawScope.size.width
        val h = drawScope.size.height
        if (w <= 4f || h <= 4f) return
        val corner = h * 0.5f
        val density = drawScope.density

        // 1. Primary path (Android 13+ HW-accelerated): 100% GPU RenderNode + circleMap AGSL lens!
        var renderedOnGpu = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            drawScope.drawIntoCanvas { canvas ->
                val nc = canvas.nativeCanvas
                if (nc.isHardwareAccelerated) {
                    val api33 = (lensHolder as? GpuGlassLensApi33)
                        ?: GpuGlassLensApi33().also { lensHolder = it }
                    renderedOnGpu = api33.render(
                        targetCanvas = nc,
                        width = w,
                        height = h,
                        cornerRadius = corner,
                        progress = p,
                        velocityX = velocityX,
                        accentArgb = accentColor.toArgb(),
                        isLightSurface = isLightSurface,
                        density = density,
                    ) { sc ->
                        drawLensScene(
                            sc = sc,
                            context = context,
                            backdrop = backdrop,
                            leftPillWindowRect = leftPillWindowRect,
                            dropletWindowRect = dropletWindowRect,
                            width = w,
                            height = h,
                            iconResIds = iconResIds,
                            animatedFraction = animatedFraction,
                            accentColor = accentColor,
                            inactiveColor = inactiveColor,
                            isLightSurface = isLightSurface,
                            glassTintArgb = glassTintArgb,
                            unreadUpdatesCount = unreadUpdatesCount,
                            updatesTabIndex = updatesTabIndex,
                            errorColorArgb = errorColorArgb,
                            density = density,
                        )
                    }
                }
            }
        }

        // 2. Fallback path (Android 6–12 or SW canvas): sharp 1:1 un-zoomed capsule with crisp rim.
        if (!renderedOnGpu) {
            val snapW = w.roundToInt().coerceIn(64, 512)
            val snapH = h.roundToInt().coerceIn(48, 256)
            val bmp = ensureSceneBitmap(snapW, snapH) ?: return
            val sc = sceneCanvas ?: Canvas(bmp).also { sceneCanvas = it }
            sc.drawColor(AndroidColor.TRANSPARENT, PorterDuff.Mode.CLEAR)
            val save = sc.save()
            sc.scale(snapW.toFloat() / w, snapH.toFloat() / h)
            drawLensScene(
                sc = sc,
                context = context,
                backdrop = backdrop,
                leftPillWindowRect = leftPillWindowRect,
                dropletWindowRect = dropletWindowRect,
                width = w,
                height = h,
                iconResIds = iconResIds,
                animatedFraction = animatedFraction,
                accentColor = accentColor,
                inactiveColor = inactiveColor,
                isLightSurface = isLightSurface,
                glassTintArgb = glassTintArgb,
                unreadUpdatesCount = unreadUpdatesCount,
                updatesTabIndex = updatesTabIndex,
                errorColorArgb = errorColorArgb,
                density = density,
            )
            sc.restoreToCount(save)
            drawFallbackCapsule(
                drawScope = drawScope,
                sceneBitmap = bmp,
                width = w,
                height = h,
                cornerRadius = corner,
                progress = p,
                accentColor = accentColor,
                isLightSurface = isLightSurface,
            )
        }
    }

    /**
     * Draws the real dock cross-section directly beneath the glass capsule:
     * vibrant blurred backdrop + clear obsidian dock tint + crisp horizontal dock border
     * lines (so they visibly bow through the curved meniscus rim!) + the 4 real vector icons.
     */
    private fun drawLensScene(
        sc: Canvas,
        context: Context,
        backdrop: LiquidGlassBackdropState,
        leftPillWindowRect: Rect,
        dropletWindowRect: Rect,
        width: Float,
        height: Float,
        iconResIds: IntArray,
        animatedFraction: Float,
        accentColor: Color,
        inactiveColor: Color,
        isLightSurface: Boolean,
        glassTintArgb: Int,
        unreadUpdatesCount: Int,
        updatesTabIndex: Int,
        errorColorArgb: Int,
        density: Float,
    ) {
        val dropletLeftInPill = dropletWindowRect.left - leftPillWindowRect.left
        val dropletTopInPill = dropletWindowRect.top - leftPillWindowRect.top
        val pillW = leftPillWindowRect.width.coerceAtLeast(1f)
        val pillH = leftPillWindowRect.height.coerceAtLeast(1f)
        val pillCorner = pillH * 0.5f

        // 1a. Live vibrant blurred backdrop (GPU RenderNode on API 31+, low-downscale bitmap on <31)
        val drewBackdrop = backdrop.drawBackdropIntoCanvas(
            nativeCanvas = sc,
            windowRect = dropletWindowRect,
            bitmapPaint = bitmapPaint,
            srcRect = srcRect,
            dstRect = dstRect,
        )
        if (!drewBackdrop) {
            fillPaint.shader = null
            fillPaint.color = if (isLightSurface) 0xFFF2F5FA.toInt() else 0xFF0A0D12.toInt()
            sc.drawRect(0f, 0f, width, height, fillPaint)
        }

        // 1b. Exact dock pill translucent obsidian tint + crisp specular border (curves cleanly in rim!)
        val pillLeft = -dropletLeftInPill
        val pillTop = -dropletTopInPill
        boundsF.set(pillLeft, pillTop, pillLeft + pillW, pillTop + pillH)
        fillPaint.shader = null
        fillPaint.color = glassTintArgb
        sc.drawRoundRect(boundsF, pillCorner, pillCorner, fillPaint)

        strokePaint.shader = null
        strokePaint.strokeWidth = 1.05f * density
        strokePaint.color = if (isLightSurface) {
            AndroidColor.argb(215, 255, 255, 255)
        } else {
            AndroidColor.argb(145, 255, 255, 255)
        }
        sc.drawRoundRect(boundsF, pillCorner, pillCorner, strokePaint)

        // 1c. The ACTUAL 4 vector icons at their exact live positions inside the dock
        val count = iconResIds.size.coerceAtLeast(1)
        val slotW = pillW / count.toFloat()
        val iconPx = (20.5f * density).roundToInt()
        val halfIcon = iconPx / 2f
        val centerY = pillTop + pillH * 0.5f
        val activeArgb = accentColor.toArgb()
        val inactiveArgb = inactiveColor.toArgb()

        for (i in 0 until count) {
            val cx = pillLeft + (i + 0.5f) * slotW
            if (cx + iconPx < 0f || cx - iconPx > width) continue
            val proximity = (1f - abs(animatedFraction - i)).coerceIn(0f, 1f)
            val drawable = drawableCache[iconResIds[i]]
                ?: ContextCompat.getDrawable(context, iconResIds[i])?.mutate()?.also {
                    drawableCache[iconResIds[i]] = it
                }
                ?: continue
            val scale = 1f + 0.08f * proximity
            val tint = blendArgb(inactiveArgb, activeArgb, proximity)

            if (proximity > 0.12f) {
                val glowRadius = 22f * density
                val rgb = activeArgb and 0x00FFFFFF
                val grad = cachedGlowShader?.takeIf {
                    cachedGlowColorRgb == rgb && abs(cachedGlowRadius - glowRadius) < 0.5f
                } ?: RadialGradient(
                    0f,
                    0f,
                    glowRadius,
                    intArrayOf(
                        AndroidColor.argb(
                            64,
                            AndroidColor.red(activeArgb),
                            AndroidColor.green(activeArgb),
                            AndroidColor.blue(activeArgb),
                        ),
                        AndroidColor.TRANSPARENT,
                    ),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                ).also {
                    cachedGlowShader = it
                    cachedGlowColorRgb = rgb
                    cachedGlowRadius = glowRadius
                }
                glowMatrix.setTranslate(cx, centerY)
                grad.setLocalMatrix(glowMatrix)
                fillPaint.shader = grad
                fillPaint.alpha = (proximity * 215f).roundToInt().coerceIn(0, 255)
                sc.drawCircle(cx, centerY, glowRadius, fillPaint)
                fillPaint.alpha = 255
                fillPaint.shader = null
            }

            val ds = sc.save()
            sc.translate(cx, centerY)
            sc.scale(scale, scale)
            drawable.setBounds(
                (-halfIcon).roundToInt(),
                (-halfIcon).roundToInt(),
                halfIcon.roundToInt(),
                halfIcon.roundToInt(),
            )
            drawable.colorFilter = PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN)
            drawable.draw(sc)
            sc.restoreToCount(ds)

            if (i == updatesTabIndex && unreadUpdatesCount > 0) {
                fillPaint.color = errorColorArgb
                sc.drawCircle(cx + 8f * density, centerY - 7f * density, 3.6f * density, fillPaint)
            }
        }
    }

    private fun drawFallbackCapsule(
        drawScope: DrawScope,
        sceneBitmap: Bitmap,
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

                srcRect.set(0, 0, sceneBitmap.width, sceneBitmap.height)
                dstRect.set(0f, 0f, width, height)
                bitmapPaint.alpha = (255f * progress).roundToInt().coerceIn(0, 255)
                nc.drawBitmap(sceneBitmap, srcRect, dstRect, bitmapPaint)

                // Thin dark inner meniscus lip for physical glass thickness
                strokePaint.shader = null
                strokePaint.strokeWidth = 3.0f * density
                strokePaint.color = AndroidColor.argb((34f * progress).roundToInt(), 0, 6, 14)
                nc.drawRoundRect(boundsF, cornerRadius, cornerRadius, strokePaint)

                // Crisp top edge sheen
                fillPaint.shader = LinearGradient(
                    0f,
                    0f,
                    0f,
                    height * 0.24f,
                    intArrayOf(
                        AndroidColor.argb(((if (isLightSurface) 95f else 52f) * progress).roundToInt(), 255, 255, 255),
                        AndroidColor.TRANSPARENT,
                    ),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
                dstRect.set(width * 0.12f, 1f * density, width * 0.88f, height * 0.24f)
                nc.drawRoundRect(dstRect, cornerRadius * 0.7f, cornerRadius * 0.7f, fillPaint)
                nc.restoreToCount(save)
            }

            // Directional Fresnel glass highlight (`Highlight.Default` style)
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.90f * progress),
                        Color(0xFFC8F0FF).copy(alpha = 0.36f * progress),
                        Color.White.copy(alpha = 0.10f * progress),
                        accentColor.copy(alpha = 0.28f * progress),
                        Color.White.copy(alpha = 0.74f * progress),
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(width, height),
                ),
                cornerRadius = CornerRadius(cornerRadius, cornerRadius),
                style = Stroke(width = 1.15.dp.toPx()),
            )
        }
    }

    private fun ensureSceneBitmap(w: Int, h: Int): Bitmap? {
        val current = sceneBitmap
        if (current != null && !current.isRecycled && current.width == w && current.height == h) {
            return current
        }
        current?.recycle()
        return runCatching {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                sceneBitmap = it
                sceneCanvas = Canvas(it)
            }
        }.getOrNull()
    }
}

/**
 * Isolated Android 13+ (API 33+) GPU `RenderNode` + `RenderEffect.createRuntimeShaderEffect`
 * implementing the exact `circleMap` SDF rounded-rect glass lens math from
 * `Kyant0/AndroidLiquidGlass`:
 *
 * - Center of the capsule (`sd <= -refractionHeight`) stays 100% calm, razor-sharp, 1:1.
 * - Bevel ring (`-refractionHeight < sd <= 0`) bends underlying colors, icons, and the
 *   dock's horizontal white border smoothly outward using `circleMap(x) = 1 - sqrt(1 - x^2)`.
 * - Subtle RGB chromatic dispersion runs strictly inside the curved bevel ring.
 * - Directional angle-faded Fresnel rim (`Highlight.Default`) wraps the capsule cleanly.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class GpuGlassLensApi33 {
    private val node = RenderNode("LiquidGlassLens")
    private var shader: RuntimeShader? = null
    private var lastEffect: RenderEffect? = null
    private var lastW: Int = -1
    private var lastH: Int = -1
    private var lastProgressQ: Int = -1
    private var lastVelQ: Int = -999
    private var lastAccent: Int = 0
    private var lastIsLight: Boolean = false
    private var failed: Boolean = false

    private val agslSource = """
        uniform shader content;
        uniform float2 uResolution;
        uniform float uCornerRadius;
        uniform float uRefractionHeight;
        uniform float uRefractionAmount;
        uniform float uProgress;
        uniform float uVelocityX;
        uniform float uIsLight;
        uniform float4 uAccent;
        uniform float uDensity;

        float sdRoundedRect(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + float2(r);
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
        }

        float circleMap(float x) {
            float cx = clamp(x, 0.0, 1.0);
            return 1.0 - sqrt(max(1.0 - cx * cx, 0.0));
        }

        half4 sampleClamped(float2 coord) {
            float2 c = clamp(coord, float2(0.5), max(uResolution - float2(0.5), float2(0.5)));
            return content.eval(c);
        }

        half4 main(float2 fragCoord) {
            float2 halfRes = max(uResolution * 0.5, float2(1.0));
            float2 p = fragCoord - halfRes;
            float r = min(uCornerRadius, min(halfRes.x, halfRes.y));
            float sd = sdRoundedRect(p, halfRes - float2(0.75), r);

            // Clean anti-aliased capsule mask
            float mask = clamp(1.0 - smoothstep(-0.85, 0.85, sd), 0.0, 1.0);
            if (mask <= 0.001) {
                return half4(0.0);
            }

            // Analytical outward SDF normal
            float eps = 1.0;
            float dx = sdRoundedRect(p + float2(eps, 0.0), halfRes - float2(0.75), r)
                     - sdRoundedRect(p - float2(eps, 0.0), halfRes - float2(0.75), r);
            float dy = sdRoundedRect(p + float2(0.0, eps), halfRes - float2(0.75), r)
                     - sdRoundedRect(p - float2(0.0, eps), halfRes - float2(0.75), r);
            float2 normal = normalize(float2(dx, dy) + float2(1e-5, 0.0));

            // Kyant0/AndroidLiquidGlass circleMap optical bevel refraction:
            // center stays 1:1 sharp; only the curved outer bevel bends light!
            float refractH = max(uRefractionHeight, 1.0);
            float edgeT = clamp(1.0 + sd / refractH, 0.0, 1.0);
            float bend = circleMap(edgeT);
            float2 velShear = float2(clamp(uVelocityX, -14.0, 14.0) * 0.16 * bend, 0.0);
            float2 offset = -normal * (bend * uRefractionAmount * uProgress) + velShear;

            // True optical RGB chromatic aberration strictly along the curved bevel edge
            half3 col;
            if (bend > 0.02) {
                float disp = 0.10 * bend * uProgress;
                col.r = sampleClamped(fragCoord + offset * (1.0 - disp)).r;
                col.g = sampleClamped(fragCoord + offset).g;
                col.b = sampleClamped(fragCoord + offset * (1.0 + disp)).b;
            } else {
                col = sampleClamped(fragCoord).rgb;
            }

            // Subtle physical glass thickness shadow tucked right inside the rim
            float innerLip = smoothstep(0.55, 0.90, edgeT) * (1.0 - smoothstep(0.90, 1.0, edgeT));
            col = mix(col, half3(0.0, 0.02, 0.05), half(innerLip * (uIsLight > 0.5 ? 0.08 : 0.24)));

            // Directional Highlight.Default specular rim (bright diagonal corners, delicate sides)
            float2 lightDir = normalize(float2(-0.68, -0.73));
            float ndl = abs(dot(normal, lightDir));
            float spec = pow(max(ndl, 1e-4), 1.65);

            // Delicate top-edge reflection glint inside the curved bevel
            float topRefl = smoothstep(0.35, 1.0, edgeT) * smoothstep(-0.15, -0.95, normal.y) * spec;
            col += half3(1.0, 1.0, 1.0) * half(topRefl * (uIsLight > 0.5 ? 0.24 : 0.18) * uProgress);

            // Subtle bottom caustic glow tinted lightly by active accent
            float botRefl = smoothstep(0.45, 1.0, edgeT) * smoothstep(0.20, 0.95, normal.y);
            half3 accentH = half3(half(uAccent.r), half(uAccent.g), half(uAccent.b));
            col += mix(half3(0.80, 0.94, 1.0), accentH, half(0.40)) * half(botRefl * 0.14 * uProgress);

            // Razor-sharp Fresnel liquid-glass border
            float rimWidth = max(1.15 * uDensity, 1.6);
            float rim = clamp(1.0 - abs(sd + rimWidth * 0.35) / rimWidth, 0.0, 1.0);
            half3 rimBase = mix(half3(0.76, 0.92, 1.0), half3(1.0, 1.0, 1.0), half(spec));
            float rimAlpha = rim * (0.28 + 0.68 * spec);
            col = mix(col, rimBase, half(rimAlpha));

            float outAlpha = mask * uProgress;
            return half4(clamp(col, half3(0.0), half3(1.0)) * half(outAlpha), half(outAlpha));
        }
    """.trimIndent()

    fun render(
        targetCanvas: Canvas,
        width: Float,
        height: Float,
        cornerRadius: Float,
        progress: Float,
        velocityX: Float,
        accentArgb: Int,
        isLightSurface: Boolean,
        density: Float,
        drawScene: (Canvas) -> Unit,
    ): Boolean {
        if (failed || !targetCanvas.isHardwareAccelerated) return false
        val w = width.roundToInt().coerceAtLeast(1)
        val h = height.roundToInt().coerceAtLeast(1)
        return try {
            val rs = shader ?: RuntimeShader(agslSource).also { shader = it }
            val progressQ = (progress * 100f).roundToInt()
            val velQ = (velocityX * 2f).roundToInt()
            val needsEffect = lastEffect == null ||
                lastW != w ||
                lastH != h ||
                lastProgressQ != progressQ ||
                lastVelQ != velQ ||
                lastAccent != accentArgb ||
                lastIsLight != isLightSurface

            if (needsEffect) {
                rs.setFloatUniform("uResolution", w.toFloat(), h.toFloat())
                rs.setFloatUniform("uCornerRadius", cornerRadius)
                // Exact AndroidLiquidGlass-inspired bevel proportions for a 76dp tall capsule
                val maxRefractH = (minOf(w, h) * 0.44f).coerceAtLeast(2f)
                rs.setFloatUniform("uRefractionHeight", (15.5f * density).coerceIn(2f, maxRefractH))
                rs.setFloatUniform("uRefractionAmount", (10.5f * density).coerceIn(12f, 36f))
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
                val effect = RenderEffect.createRuntimeShaderEffect(rs, "content")
                node.setRenderEffect(effect)
                lastEffect = effect
                lastW = w
                lastH = h
                lastProgressQ = progressQ
                lastVelQ = velQ
                lastAccent = accentArgb
                lastIsLight = isLightSurface
            }

            node.setPosition(0, 0, w, h)
            val rec = node.beginRecording(w, h)
            try {
                drawScene(rec)
            } finally {
                node.endRecording()
            }
            targetCanvas.drawRenderNode(node)
            true
        } catch (_: Throwable) {
            failed = true
            false
        }
    }

    fun release() {
        node.discardDisplayList()
    }
}

/**
 * Matches `Kyant0/AndroidLiquidGlass` `colorControlsColorFilter(brightness, contrast, saturation)`
 * so underlying colors stay vivid and clearly legible through translucent frosted glass.
 */
private fun createVibrancyColorFilter(
    brightness: Float = 0.035f,
    contrast: Float = 1.06f,
    saturation: Float = 1.55f,
): ColorMatrixColorFilter {
    val invSat = 1f - saturation
    val r = 0.213f * invSat
    val g = 0.715f * invSat
    val b = 0.072f * invSat
    val c = contrast
    val t = (0.5f - c * 0.5f + brightness) * 255f
    val cr = c * r
    val cg = c * g
    val cb = c * b
    val cs = c * saturation
    return ColorMatrixColorFilter(
        ColorMatrix(
            floatArrayOf(
                cr + cs, cg, cb, 0f, t,
                cr, cg + cs, cb, 0f, t,
                cr, cg, cb + cs, 0f, t,
                0f, 0f, 0f, 1f, 0f,
            )
        )
    )
}

private fun blendArgb(from: Int, to: Int, fraction: Float): Int {
    val t = fraction.coerceIn(0f, 1f)
    val a = (AndroidColor.alpha(from) + (AndroidColor.alpha(to) - AndroidColor.alpha(from)) * t).roundToInt()
    val r = (AndroidColor.red(from) + (AndroidColor.red(to) - AndroidColor.red(from)) * t).roundToInt()
    val g = (AndroidColor.green(from) + (AndroidColor.green(to) - AndroidColor.green(from)) * t).roundToInt()
    val b = (AndroidColor.blue(from) + (AndroidColor.blue(to) - AndroidColor.blue(from)) * t).roundToInt()
    return AndroidColor.argb(a, r, g, b)
}

private fun boxBlurPass(pixels: IntArray, scratch: IntArray, w: Int, h: Int, radius: Int) {
    if (w <= 0 || h <= 0 || radius <= 0) return
    val window = radius * 2 + 1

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
