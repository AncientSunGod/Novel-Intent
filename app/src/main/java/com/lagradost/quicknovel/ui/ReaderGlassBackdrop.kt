package com.lagradost.quicknovel.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View
import androidx.core.graphics.ColorUtils
import kotlin.math.roundToInt

/**
 * High-speed real-time frosted backdrop drawable for floating reader chrome bars.
 * Captures a downscaled slice of the underlying reader RecyclerView, runs a multi-pass
 * sliding-window box blur on integer ARGB pixels (O(w*h), zero per-frame allocations),
 * and composites a frosted scrim + specular highlight + border on top.
 */
class FrostedPanelDrawable(
    private var glassFill: Int,
    private var topHighlightColor: Int,
    private var bottomTintColor: Int,
    private var borderColor: Int,
    private var strokeWidthPx: Int,
    private var cornerRadiusPx: Float,
    private var bgColor: Int,
    private var blurRadius: Int,
    private var blurEnabled: Boolean,
) : Drawable() {

    private companion object {
        const val DOWNSCALE = 6
    }

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    private val clipPath = Path()
    private val boundsF = RectF()
    private val strokeRectF = RectF()
    private val srcRect = Rect()

    private var blurredBitmap: Bitmap? = null
    private var captureCanvas: Canvas? = null
    private var pixelBuffer: IntArray = IntArray(0)
    private var scratchBuffer: IntArray = IntArray(0)
    private var isCapturing = false

    fun updateStyle(
        glassFill: Int,
        topHighlightColor: Int,
        bottomTintColor: Int,
        borderColor: Int,
        strokeWidthPx: Int,
        cornerRadiusPx: Float,
        bgColor: Int,
        blurRadius: Int,
        blurEnabled: Boolean,
    ) {
        this.glassFill = glassFill
        this.topHighlightColor = topHighlightColor
        this.bottomTintColor = bottomTintColor
        this.borderColor = borderColor
        this.strokeWidthPx = strokeWidthPx
        this.cornerRadiusPx = cornerRadiusPx
        this.bgColor = bgColor
        this.blurRadius = blurRadius.coerceIn(1, 14)
        this.blurEnabled = blurEnabled
        rebuildSheenShader(bounds.height())
        if (!blurEnabled) {
            blurredBitmap?.recycle()
            blurredBitmap = null
            captureCanvas = null
        }
        invalidateSelf()
    }

    fun captureFrom(sourceView: View, sourceContainer: View, targetView: View) {
        if (!blurEnabled || isCapturing) return
        val tw = targetView.width
        val th = targetView.height
        if (tw <= 0 || th <= 0 || !targetView.isShown) return
        if (sourceView.width <= 0 || sourceView.height <= 0) return

        val bw = (tw / DOWNSCALE).coerceAtLeast(16)
        val bh = (th / DOWNSCALE).coerceAtLeast(8)

        val bmp = ensureBitmap(bw, bh) ?: return
        val canvas = captureCanvas ?: Canvas(bmp).also { captureCanvas = it }

        isCapturing = true
        try {
            canvas.drawColor(bgColor)
            val cropLeft = targetView.left - (sourceContainer.left + sourceView.left)
            val cropTop = targetView.top - (sourceContainer.top + sourceView.top)
            val saveCount = canvas.save()
            val scale = 1f / DOWNSCALE.toFloat()
            canvas.scale(scale, scale)
            canvas.translate(-cropLeft.toFloat(), -cropTop.toFloat())
            sourceView.draw(canvas)
            canvas.restoreToCount(saveCount)

            val needed = bw * bh
            if (pixelBuffer.size < needed) {
                pixelBuffer = IntArray(needed)
                scratchBuffer = IntArray(needed)
            }
            bmp.getPixels(pixelBuffer, 0, bw, 0, 0, bw, bh)
            // Two passes approximate a smooth Gaussian frosted blur with zero noticeable banding.
            val r = blurRadius.coerceIn(2, 12)
            boxBlurPass(pixelBuffer, scratchBuffer, bw, bh, r)
            boxBlurPass(pixelBuffer, scratchBuffer, bw, bh, (r * 0.75f).roundToInt().coerceAtLeast(2))
            bmp.setPixels(pixelBuffer, 0, bw, 0, 0, bw, bh)
            invalidateSelf()
        } catch (_: Throwable) {
            // Keep prior frame or frosted tint fallback without interrupting UI thread
        } finally {
            isCapturing = false
        }
    }

    private fun ensureBitmap(w: Int, h: Int): Bitmap? {
        val current = blurredBitmap
        if (current != null && !current.isRecycled && current.width == w && current.height == h) {
            return current
        }
        current?.recycle()
        return runCatching {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                blurredBitmap = it
                captureCanvas = Canvas(it)
            }
        }.getOrNull()
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        boundsF.set(bounds)
        clipPath.reset()
        clipPath.addRoundRect(boundsF, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)
        val halfStroke = strokeWidthPx / 2f
        strokeRectF.set(
            boundsF.left + halfStroke,
            boundsF.top + halfStroke,
            boundsF.right - halfStroke,
            boundsF.bottom - halfStroke,
        )
        rebuildSheenShader(bounds.height())
    }

    private fun rebuildSheenShader(height: Int) {
        val h = height.coerceAtLeast(1).toFloat()
        sheenPaint.shader = LinearGradient(
            0f,
            0f,
            0f,
            h,
            intArrayOf(topHighlightColor, bottomTintColor),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
    }

    override fun draw(canvas: Canvas) {
        if (bounds.isEmpty) return

        val save = canvas.save()
        canvas.clipPath(clipPath)

        val bmp = blurredBitmap
        if (blurEnabled && bmp != null && !bmp.isRecycled) {
            srcRect.set(0, 0, bmp.width, bmp.height)
            canvas.drawBitmap(bmp, srcRect, bounds, bitmapPaint)
        } else {
            fillPaint.color = ColorUtils.setAlphaComponent(bgColor, 235)
            canvas.drawRect(boundsF, fillPaint)
        }

        fillPaint.color = glassFill
        canvas.drawRect(boundsF, fillPaint)
        canvas.drawRect(boundsF, sheenPaint)
        canvas.restoreToCount(save)

        if (strokeWidthPx > 0 && Color.alpha(borderColor) > 0) {
            val insetRadius = (cornerRadiusPx - strokeWidthPx / 2f).coerceAtLeast(0f)
            // Subtle recessed top-edge highlight simulating optical glass bevel inside outer hairline
            val innerInset = strokeWidthPx * 1.45f
            if (boundsF.width() > innerInset * 4f && boundsF.height() > innerInset * 4f) {
                val innerLeft = boundsF.left + innerInset
                val innerTop = boundsF.top + innerInset
                val innerRight = boundsF.right - innerInset
                val innerBottom = boundsF.bottom - innerInset
                val innerRadius = (cornerRadiusPx - innerInset).coerceAtLeast(0f)
                strokePaint.strokeWidth = (strokeWidthPx * 0.7f).coerceAtLeast(1f)
                strokePaint.color = ColorUtils.setAlphaComponent(
                    Color.WHITE,
                    (Color.alpha(topHighlightColor) * 0.55f).roundToInt().coerceIn(0, 88),
                )
                strokePaint.shader = LinearGradient(
                    0f,
                    innerTop,
                    0f,
                    innerTop + (innerBottom - innerTop) * 0.42f,
                    intArrayOf(
                        strokePaint.color,
                        Color.TRANSPARENT,
                    ),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRoundRect(innerLeft, innerTop, innerRight, innerBottom, innerRadius, innerRadius, strokePaint)
                strokePaint.shader = null
            }

            strokePaint.strokeWidth = strokeWidthPx.toFloat()
            strokePaint.color = borderColor
            canvas.drawRoundRect(strokeRectF, insetRadius, insetRadius, strokePaint)
        }
    }

    override fun getOutline(outline: Outline) {
        outline.setRoundRect(bounds, cornerRadiusPx)
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun setAlpha(alpha: Int) {
        bitmapPaint.alpha = alpha
        fillPaint.alpha = alpha
        sheenPaint.alpha = alpha
        strokePaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bitmapPaint.colorFilter = colorFilter
        fillPaint.colorFilter = colorFilter
        sheenPaint.colorFilter = colorFilter
        strokePaint.colorFilter = colorFilter
    }

    fun release() {
        blurredBitmap?.recycle()
        blurredBitmap = null
        captureCanvas = null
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
