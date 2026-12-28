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
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.View
import androidx.core.graphics.ColorUtils
import com.lagradost.cloudstream4.compose.ExperimentalCrystalGlass
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * High-speed real-time frosted backdrop drawable for floating reader chrome bars.
 * Captures a downscaled slice of the underlying reader RecyclerView, runs a multi-pass
 * sliding-window box blur on integer ARGB pixels (O(w*h), zero per-frame allocations),
 * and composites a frosted scrim + specular highlight + border on top.
 *
 * When [ExperimentalCrystalGlass.ENABLED] is true, upgrades to creamy 3-pass Zangetsu
 * Gaussian frost, prismatic crystal rim bevels, diagonal optical refraction wash, and
 * an interactive Kototoro watery touch/drag lens highlight.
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
    private var accentColor: Int = borderColor,
    private var isSurfaceLight: Boolean = false,
) : Drawable() {

    private companion object {
        const val LEGACY_DOWNSCALE = 6
        const val EXPERIMENTAL_DOWNSCALE = 4
        const val TOUCH_ANIM_IN_MS = 110f
        const val TOUCH_ANIM_OUT_MS = 280f
    }

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val refractionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val lensPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val lensRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    private val clipPath = Path()
    private val boundsF = RectF()
    private val strokeRectF = RectF()
    private val srcRect = Rect()

    private var blurredBitmap: Bitmap? = null
    private var captureCanvas: Canvas? = null
    private var pixelBuffer: IntArray = IntArray(0)
    private var scratchBuffer: IntArray = IntArray(0)
    private var isCapturing = false

    // Precomputed shaders rebuilt on bounds/style change
    private var outerRimShader: Shader? = null
    private var innerBevelShader: Shader? = null

    // Interactive Kototoro watery touch/drag lens state
    private var touchX: Float = -1f
    private var touchY: Float = -1f
    private var touchActive: Boolean = false
    private var touchStrength: Float = 0f
    private var lastTouchAnimMs: Long = 0L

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
        accentColor: Int = borderColor,
        isSurfaceLight: Boolean = false,
    ) {
        this.glassFill = glassFill
        this.topHighlightColor = topHighlightColor
        this.bottomTintColor = bottomTintColor
        this.borderColor = borderColor
        this.strokeWidthPx = strokeWidthPx
        this.cornerRadiusPx = cornerRadiusPx
        this.bgColor = bgColor
        this.blurRadius = blurRadius.coerceIn(1, 16)
        this.blurEnabled = blurEnabled
        this.accentColor = accentColor
        this.isSurfaceLight = isSurfaceLight
        rebuildShaders(bounds.width(), bounds.height())
        if (!blurEnabled) {
            blurredBitmap?.recycle()
            blurredBitmap = null
            captureCanvas = null
        }
        invalidateSelf()
    }

    /**
     * Updates the passive Kototoro-style watery drag lens coordinate in drawable-local pixels.
     * Always called from a non-consuming listener so clicks and gestures pass through untouched.
     */
    fun setTouchHighlight(x: Float, y: Float, active: Boolean) {
        if (!ExperimentalCrystalGlass.ENABLED) return
        val moved = abs(x - touchX) > 0.5f || abs(y - touchY) > 0.5f
        val stateChanged = active != touchActive
        if (!moved && !stateChanged) return
        touchX = x
        touchY = y
        touchActive = active
        lastTouchAnimMs = SystemClock.uptimeMillis()
        invalidateSelf()
    }

    fun captureFrom(sourceView: View, sourceContainer: View, targetView: View) {
        if (!blurEnabled || isCapturing) return
        val tw = targetView.width
        val th = targetView.height
        if (tw <= 0 || th <= 0 || !targetView.isShown) return
        if (sourceView.width <= 0 || sourceView.height <= 0) return

        val exp = ExperimentalCrystalGlass.ENABLED
        val downscale = if (exp) EXPERIMENTAL_DOWNSCALE else LEGACY_DOWNSCALE
        val bw = (tw / downscale).coerceAtLeast(16)
        val bh = (th / downscale).coerceAtLeast(8)

        val bmp = ensureBitmap(bw, bh) ?: return
        val canvas = captureCanvas ?: Canvas(bmp).also { captureCanvas = it }

        isCapturing = true
        try {
            canvas.drawColor(bgColor)
            val cropLeft = targetView.left - (sourceContainer.left + sourceView.left)
            val cropTop = targetView.top - (sourceContainer.top + sourceView.top)
            val saveCount = canvas.save()
            val scale = 1f / downscale.toFloat()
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
            if (exp) {
                // 3-pass sliding-window box blur approximates a lush Zangetsu Gaussian frost.
                val r = blurRadius.coerceIn(3, 14)
                boxBlurPass(pixelBuffer, scratchBuffer, bw, bh, r)
                boxBlurPass(pixelBuffer, scratchBuffer, bw, bh, (r * 0.8f).roundToInt().coerceAtLeast(2))
                boxBlurPass(pixelBuffer, scratchBuffer, bw, bh, (r * 0.6f).roundToInt().coerceAtLeast(2))
            } else {
                // Legacy 2-pass blur
                val r = blurRadius.coerceIn(2, 12)
                boxBlurPass(pixelBuffer, scratchBuffer, bw, bh, r)
                boxBlurPass(pixelBuffer, scratchBuffer, bw, bh, (r * 0.75f).roundToInt().coerceAtLeast(2))
            }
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
        rebuildShaders(bounds.width(), bounds.height())
    }

    private fun rebuildShaders(width: Int, height: Int) {
        val w = width.coerceAtLeast(1).toFloat()
        val h = height.coerceAtLeast(1).toFloat()
        if (ExperimentalCrystalGlass.ENABLED) {
            sheenPaint.shader = LinearGradient(
                0f,
                0f,
                0f,
                h * 0.56f,
                intArrayOf(topHighlightColor, Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
            // Subtle diagonal watery prismatic refraction wash
            refractionPaint.shader = LinearGradient(
                0f,
                0f,
                w,
                h,
                intArrayOf(
                    ColorUtils.setAlphaComponent(Color.WHITE, if (isSurfaceLight) 78 else 36),
                    ColorUtils.setAlphaComponent(0xFFA8ECFF.toInt(), if (isSurfaceLight) 34 else 20),
                    Color.TRANSPARENT,
                    ColorUtils.setAlphaComponent(accentColor, if (isSurfaceLight) 20 else 24),
                ),
                floatArrayOf(0f, 0.28f, 0.62f, 1f),
                Shader.TileMode.CLAMP,
            )
            // Luminous crystal rim replacing flat dull amber/gray outline
            outerRimShader = LinearGradient(
                0f,
                0f,
                w,
                h,
                intArrayOf(
                    ColorUtils.setAlphaComponent(Color.WHITE, if (isSurfaceLight) 220 else 150),
                    ColorUtils.setAlphaComponent(0xFFCCF2FF.toInt(), if (isSurfaceLight) 128 else 78),
                    ColorUtils.setAlphaComponent(accentColor, if (isSurfaceLight) 72 else 68),
                    ColorUtils.setAlphaComponent(0xFFB8ECFF.toInt(), if (isSurfaceLight) 96 else 56),
                ),
                floatArrayOf(0f, 0.30f, 0.68f, 1f),
                Shader.TileMode.CLAMP,
            )
            innerBevelShader = LinearGradient(
                0f,
                0f,
                0f,
                h * 0.44f,
                intArrayOf(
                    ColorUtils.setAlphaComponent(Color.WHITE, if (isSurfaceLight) 136 else 68),
                    Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        } else {
            sheenPaint.shader = LinearGradient(
                0f,
                0f,
                0f,
                h,
                intArrayOf(topHighlightColor, bottomTintColor),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
            refractionPaint.shader = null
            outerRimShader = null
            innerBevelShader = null
        }
    }

    override fun draw(canvas: Canvas) {
        if (bounds.isEmpty) return
        val exp = ExperimentalCrystalGlass.ENABLED

        // Advance interactive touch lens fade smoothly when active or settling
        var needsNextFrame = false
        if (exp) {
            val now = SystemClock.uptimeMillis()
            val dt = if (lastTouchAnimMs > 0L) (now - lastTouchAnimMs).coerceIn(0L, 64L).toFloat() else 16f
            lastTouchAnimMs = now
            val target = if (touchActive) 1f else 0f
            if (abs(target - touchStrength) > 0.006f) {
                val duration = if (touchActive) TOUCH_ANIM_IN_MS else TOUCH_ANIM_OUT_MS
                val step = (dt / duration).coerceIn(0f, 1f)
                touchStrength = if (touchActive) {
                    (touchStrength + step).coerceAtMost(1f)
                } else {
                    (touchStrength - step).coerceAtLeast(0f)
                }
                needsNextFrame = true
            } else {
                touchStrength = target
            }
        }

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
        if (exp && refractionPaint.shader != null) {
            canvas.drawRect(boundsF, refractionPaint)
        }
        canvas.drawRect(boundsF, sheenPaint)

        // Kototoro-style wide watery meniscus sheen + prismatic border glint tracking finger across reader pill
        if (exp && touchStrength > 0.01f && touchX >= 0f && touchY >= 0f) {
            val glowRadius = (maxOf(boundsF.width(), boundsF.height()) * 0.54f).coerceIn(96f, 320f)
            val aCenter = (touchStrength * (if (isSurfaceLight) 92f else 66f)).roundToInt().coerceIn(0, 255)
            val aCyan = (touchStrength * (if (isSurfaceLight) 48f else 38f)).roundToInt().coerceIn(0, 255)
            val aAccent = (touchStrength * 30f).roundToInt().coerceIn(0, 255)
            lensPaint.shader = RadialGradient(
                touchX,
                touchY,
                glowRadius,
                intArrayOf(
                    ColorUtils.setAlphaComponent(Color.WHITE, aCenter),
                    ColorUtils.setAlphaComponent(0xFFA8ECFF.toInt(), aCyan),
                    ColorUtils.setAlphaComponent(accentColor, aAccent),
                    Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.36f, 0.72f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(boundsF, lensPaint)

            // Sweeping diagonal caustic highlight band spanning the pill height
            val bandHalfW = (boundsF.width() * 0.24f).coerceIn(58f, 160f)
            lensPaint.shader = LinearGradient(
                touchX - bandHalfW,
                boundsF.top,
                touchX + bandHalfW,
                boundsF.bottom,
                intArrayOf(
                    Color.TRANSPARENT,
                    ColorUtils.setAlphaComponent(0xFFB5ECFF.toInt(), (touchStrength * 38f).roundToInt().coerceIn(0, 255)),
                    ColorUtils.setAlphaComponent(Color.WHITE, (touchStrength * (if (isSurfaceLight) 96f else 62f)).roundToInt().coerceIn(0, 255)),
                    ColorUtils.setAlphaComponent(accentColor, (touchStrength * 34f).roundToInt().coerceIn(0, 255)),
                    Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.28f, 0.5f, 0.74f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(boundsF, lensPaint)

            // Luminous prismatic rim flare following the touch position along the glass frame
            val rimRadius = (maxOf(boundsF.width(), boundsF.height()) * 0.44f).coerceIn(88f, 240f)
            lensRingPaint.strokeWidth = (strokeWidthPx * 1.65f).coerceAtLeast(2.8f)
            lensRingPaint.shader = RadialGradient(
                touchX,
                touchY,
                rimRadius,
                intArrayOf(
                    ColorUtils.setAlphaComponent(Color.WHITE, (touchStrength * 220f).roundToInt().coerceIn(0, 255)),
                    ColorUtils.setAlphaComponent(0xFF9BE7FF.toInt(), (touchStrength * 145f).roundToInt().coerceIn(0, 255)),
                    ColorUtils.setAlphaComponent(accentColor, (touchStrength * 105f).roundToInt().coerceIn(0, 255)),
                    Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.36f, 0.72f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRoundRect(strokeRectF, cornerRadiusPx, cornerRadiusPx, lensRingPaint)
            lensRingPaint.shader = null
        }

        canvas.restoreToCount(save)

        if (strokeWidthPx > 0 && Color.alpha(borderColor) > 0) {
            val insetRadius = (cornerRadiusPx - strokeWidthPx / 2f).coerceAtLeast(0f)
            val innerInset = strokeWidthPx * (if (exp) 1.65f else 1.45f)
            if (boundsF.width() > innerInset * 4f && boundsF.height() > innerInset * 4f) {
                val innerLeft = boundsF.left + innerInset
                val innerTop = boundsF.top + innerInset
                val innerRight = boundsF.right - innerInset
                val innerBottom = boundsF.bottom - innerInset
                val innerRadius = (cornerRadiusPx - innerInset).coerceAtLeast(0f)
                strokePaint.strokeWidth = (strokeWidthPx * (if (exp) 0.78f else 0.7f)).coerceAtLeast(1f)
                if (exp && innerBevelShader != null) {
                    strokePaint.shader = innerBevelShader
                    canvas.drawRoundRect(innerLeft, innerTop, innerRight, innerBottom, innerRadius, innerRadius, strokePaint)
                    strokePaint.shader = null
                } else {
                    strokePaint.color = ColorUtils.setAlphaComponent(
                        Color.WHITE,
                        (Color.alpha(topHighlightColor) * 0.55f).roundToInt().coerceIn(0, 88),
                    )
                    strokePaint.shader = LinearGradient(
                        0f,
                        innerTop,
                        0f,
                        innerTop + (innerBottom - innerTop) * 0.42f,
                        intArrayOf(strokePaint.color, Color.TRANSPARENT),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawRoundRect(innerLeft, innerTop, innerRight, innerBottom, innerRadius, innerRadius, strokePaint)
                    strokePaint.shader = null
                }
            }

            strokePaint.strokeWidth = (if (exp) strokeWidthPx * 1.15f else strokeWidthPx.toFloat())
            if (exp && outerRimShader != null) {
                strokePaint.shader = outerRimShader
                canvas.drawRoundRect(strokeRectF, insetRadius, insetRadius, strokePaint)
                strokePaint.shader = null
            } else {
                strokePaint.color = borderColor
                canvas.drawRoundRect(strokeRectF, insetRadius, insetRadius, strokePaint)
            }
        }

        if (needsNextFrame) {
            invalidateSelf()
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
        refractionPaint.alpha = alpha
        strokePaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bitmapPaint.colorFilter = colorFilter
        fillPaint.colorFilter = colorFilter
        sheenPaint.colorFilter = colorFilter
        refractionPaint.colorFilter = colorFilter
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
