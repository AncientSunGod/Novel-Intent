package com.lagradost.quicknovel.compose

import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect

/**
 * Pure GPU Liquid Glass optical helpers.
 *
 * Replaces all legacy software `View.draw(Canvas)` capture, `ViewTreeObserver.OnDrawListener`
 * polling, and CPU box-blur loops with zero-copy HWUI `RenderEffect` filters and a single
 * compiled AGSL `RuntimeShader` driven by Compose's GPU `GraphicsLayer` (`uContents`).
 *
 * - Android 13+ (API 33+): Real-time GPU backdrop blur + vibrancy matrix AND real-time
 *   `circleMap` meniscus lens refraction with subtle RGB chromatic dispersion, velocity shear,
 *   and neutral pure-crystal white Fresnel rim.
 * - Android 12 (API 31–32): Real-time GPU backdrop blur + vibrancy matrix with crisp neutral
 *   squircle rim and top wet sheen on the floating lens.
 * - Android 6–11 (API 23–30): Clean translucent neutral crystal fallback with zero frame drops.
 */
object LiquidGlassGpu {
    private val vibrancyFilter: ColorMatrixColorFilter by lazy {
        createVibrancyColorFilter()
    }

    /**
     * Color-preserving vibrancy filter (`1.55x` saturation, crisp contrast/brightness) so
     * underlying covers remain vivid and readable through wet-crystal glass without a smoky
     * gray or blue veil.
     */
    fun createVibrancyColorFilter(
        brightness: Float = 0.012f,
        contrast: Float = 1.04f,
        saturation: Float = 1.45f,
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

    /**
     * Builds a hardware-accelerated backdrop `RenderEffect` combining light wet-glass blur
     * with the neutral vibrancy matrix. Safe to cache whenever [radiusPx] changes.
     */
    @RequiresApi(Build.VERSION_CODES.S)
    fun createBackdropBlurRenderEffect(radiusPx: Float): RenderEffect {
        val colorFilterEffect = if (radiusPx > 0.5f) {
            val blurEffect = AndroidRenderEffect.createBlurEffect(
                radiusPx,
                radiusPx,
                Shader.TileMode.CLAMP,
            )
            AndroidRenderEffect.createColorFilterEffect(vibrancyFilter, blurEffect)
        } else {
            AndroidRenderEffect.createColorFilterEffect(vibrancyFilter)
        }
        return colorFilterEffect.asComposeRenderEffect()
    }
}

/**
 * Reusable Android 13+ (API 33+) AGSL `RuntimeShader` applied directly via
 * `RenderEffect.createRuntimeShaderEffect(rs, "uContents")` on the floating squircle lens layer.
 *
 * The shader is compiled exactly once per bottom navigation bar instance and reuses a single
 * [RuntimeShader] object. Only lightweight float uniforms are updated while dragging.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
class LiquidGlassLensRuntimeEffect {
    private var shader: RuntimeShader? = null
    private var failed: Boolean = false
    private var cachedEffect: RenderEffect? = null
    private var lastWidth: Float = Float.NaN
    private var lastHeight: Float = Float.NaN
    private var lastCornerRadius: Float = Float.NaN
    private var lastProgress: Float = Float.NaN
    private var lastVelocityX: Float = Float.NaN
    private var lastIsLightSurface: Boolean = false
    private var lastAccentArgb: Int = 0
    private var lastDensity: Float = Float.NaN

    private val agslSource = """
        uniform shader uContents;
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
            float2 uv = clamp(coord, float2(1.0), max(uResolution - float2(1.0), float2(1.0)));
            return uContents.eval(uv);
        }

        half4 main(float2 fragCoord) {
            float2 halfRes = max(uResolution * 0.5, float2(1.0));
            float2 p = fragCoord - halfRes;
            float r = min(uCornerRadius, min(halfRes.x, halfRes.y));
            float sd = sdRoundedRect(p, halfRes - float2(0.75), r);

            float mask = clamp(1.0 - smoothstep(-0.85, 0.85, sd), 0.0, 1.0);
            if (mask <= 0.001) {
                return half4(0.0);
            }

            float eps = 1.0;
            float dx = sdRoundedRect(p + float2(eps, 0.0), halfRes - float2(0.75), r)
                     - sdRoundedRect(p - float2(eps, 0.0), halfRes - float2(0.75), r);
            float dy = sdRoundedRect(p + float2(0.0, eps), halfRes - float2(0.75), r)
                     - sdRoundedRect(p - float2(0.0, eps), halfRes - float2(0.75), r);
            float2 normal = normalize(float2(dx, dy) + float2(1e-5, 0.0));

            float refractH = max(uRefractionHeight, 1.0);
            float edgeT = clamp(1.0 + sd / refractH, 0.0, 1.0);
            float bend = circleMap(edgeT);
            float2 velShear = float2(clamp(uVelocityX, -14.0, 14.0) * 0.14 * bend, 0.0);
            float2 offset = -normal * (bend * uRefractionAmount * uProgress) + velShear;

            half4 sampled;
            if (bend > 0.025) {
                float disp = 0.045 * bend * uProgress;
                half4 cR = sampleClamped(fragCoord + offset * (1.0 - disp));
                half4 cG = sampleClamped(fragCoord + offset);
                half4 cB = sampleClamped(fragCoord + offset * (1.0 + disp));
                sampled = half4(cR.r, cG.g, cB.b, cG.a);
            } else {
                sampled = sampleClamped(fragCoord);
            }

            half3 col = sampled.rgb;

            float innerLip = smoothstep(0.68, 0.94, edgeT) * (1.0 - smoothstep(0.94, 1.0, edgeT));
            col = mix(col, half3(0.02, 0.02, 0.02), half(innerLip * (uIsLight > 0.5 ? 0.04 : 0.07)));

            if (uIsLight < 0.5) {
                col += half3(0.98, 0.98, 0.98) * half(0.020 * uProgress);
            }

            float2 lightDir = normalize(float2(-0.68, -0.73));
            float ndl = abs(dot(normal, lightDir));
            float spec = pow(max(ndl, 1e-4), 1.65);

            float topRefl = smoothstep(0.45, 1.0, edgeT) * smoothstep(-0.20, -0.95, normal.y) * spec;
            col += half3(1.0, 1.0, 1.0) * half(topRefl * (uIsLight > 0.5 ? 0.28 : 0.20) * uProgress);

            float botRefl = smoothstep(0.55, 1.0, edgeT) * smoothstep(0.25, 0.95, normal.y);
            half3 accentH = half3(half(uAccent.r), half(uAccent.g), half(uAccent.b));
            col += mix(half3(0.94, 0.94, 0.94), accentH, half(0.36)) * half(botRefl * 0.11 * uProgress);

            float rimWidth = max(1.05 * uDensity, 1.35);
            float rim = clamp(1.0 - abs(sd + rimWidth * 0.35) / rimWidth, 0.0, 1.0);
            half3 rimBase = mix(half3(0.86, 0.86, 0.88), half3(1.0, 1.0, 1.0), half(spec));
            float rimAlpha = rim * (0.28 + 0.64 * spec);
            col = mix(col, rimBase, half(rimAlpha));

            float outAlpha = mask * uProgress;
            return half4(clamp(col, half3(0.0), half3(1.0)) * half(outAlpha), half(outAlpha));
        }
    """.trimIndent()

    fun build(
        width: Float,
        height: Float,
        cornerRadius: Float,
        progress: Float,
        velocityX: Float,
        isLightSurface: Boolean,
        accentArgb: Int,
        density: Float,
    ): RenderEffect? {
        if (failed || width <= 4f || height <= 4f || progress <= 0.005f) return null
        val clampedProgress = progress.coerceIn(0f, 1f)
        val existing = cachedEffect
        if (existing != null &&
            width == lastWidth &&
            height == lastHeight &&
            cornerRadius == lastCornerRadius &&
            clampedProgress == lastProgress &&
            velocityX == lastVelocityX &&
            isLightSurface == lastIsLightSurface &&
            accentArgb == lastAccentArgb &&
            density == lastDensity
        ) {
            return existing
        }
        return try {
            val rs = shader ?: RuntimeShader(agslSource).also { shader = it }
            rs.setFloatUniform("uResolution", width, height)
            rs.setFloatUniform("uCornerRadius", cornerRadius)
            val maxRefractH = (minOf(width, height) * 0.36f).coerceAtLeast(2f)
            rs.setFloatUniform("uRefractionHeight", (10.5f * density).coerceIn(2f, maxRefractH))
            rs.setFloatUniform("uRefractionAmount", (5.8f * density).coerceIn(6f, 20f))
            rs.setFloatUniform("uProgress", clampedProgress)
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
            AndroidRenderEffect.createRuntimeShaderEffect(rs, "uContents").asComposeRenderEffect().also {
                cachedEffect = it
                lastWidth = width
                lastHeight = height
                lastCornerRadius = cornerRadius
                lastProgress = clampedProgress
                lastVelocityX = velocityX
                lastIsLightSurface = isLightSurface
                lastAccentArgb = accentArgb
                lastDensity = density
            }
        } catch (_: Throwable) {
            failed = true
            cachedEffect = null
            null
        }
    }
}
