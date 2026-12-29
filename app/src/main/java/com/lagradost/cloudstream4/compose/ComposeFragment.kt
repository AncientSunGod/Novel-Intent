package com.lagradost.cloudstream4.compose

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.lagradost.cloudstream4.ThemeSettingsObserver
import com.lagradost.cloudstream4.theme.CloudStreamTheme
import com.lagradost.cloudstream4.theme.perfToColor
import com.lagradost.cloudstream4.theme.perfToMode
import com.mihon.presentation.LocalBackPress

/** True when the composable destination is the active, foreground route. */
val LocalIsActiveRoute = staticCompositionLocalOf { true }

/** Backwards compatible fragment for compose, before we switch entirely to compose navigation */
fun Screen.createComposeView(
    inflater: LayoutInflater,
    container: ViewGroup?,
    savedInstanceState: Bundle?,
): View {
    val screen = this
    return ComposeView(inflater.context).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            CloudStreamThemeAppSettings(renderWallpaperBackdrop = true) {
                screen.Content()
            }
        }
    }
}

@Composable
fun CloudStreamThemeAppSettings(
    renderWallpaperBackdrop: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val settingsFlow = remember(context.applicationContext ?: context) {
        ThemeSettingsObserver.flow(context)
    }
    val snapshot by settingsFlow.collectAsState()

    val hasWallpaper = snapshot.wallpaperUri.isNotBlank()

    CloudStreamTheme(
        mode = perfToMode(snapshot.theme),
        primaryColor = perfToColor(snapshot.primaryColor),
        customAccent = if (snapshot.customAccentEnabled) Color(snapshot.customAccentColor) else null,
        customBackground = if (snapshot.customBackgroundEnabled) Color(snapshot.customBackgroundColor) else null,
        customSurface = if (snapshot.customSurfaceEnabled) Color(snapshot.customSurfaceColor) else null,
        customText = if (snapshot.customTextEnabled) Color(snapshot.customTextColor) else null,
        lightGlareDimPercent = snapshot.lightGlareDim,
        glassStyle = GlassStyleConfig(
            cornerRadiusDp = snapshot.glassCornerRadius.coerceIn(8, 28),
            containerAlpha = (snapshot.glassOpacity.coerceIn(40, 98)) / 100f,
            glassBlurPercent = snapshot.glassBlurPercent.coerceIn(0, 100),
            borderAlpha = (snapshot.glassBorderIntensity.coerceIn(0, 40)) / 100f,
            accentGlow = snapshot.glassAccentGlow,
            compactDensity = snapshot.compactDensity,
            borderStyle = snapshot.cardBorderStyle,
            performanceMode = snapshot.performanceMode,
            coverAuraGlow = snapshot.coverAuraGlow,
            tactileResponse = snapshot.tactileResponse,
            accentGradientEnabled = snapshot.accentGradientEnabled,
            accentGradientEndColor = if (snapshot.accentGradientEnabled) Color(snapshot.accentGradientEndColor) else Color.Unspecified,
            navSelectedColor = if (snapshot.customNavSelectedEnabled) Color(snapshot.customNavSelectedColor) else Color.Unspecified,
            fontScalePercent = snapshot.appFontScalePercent.coerceIn(85, 125),
            hasWallpaper = hasWallpaper,
            navBarStyle = snapshot.navBarStyle,
        ),
    ) {
        val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher

        CompositionLocalProvider(
            LocalBackPress provides { backDispatcher?.onBackPressed() },
        ) {
            if (renderWallpaperBackdrop && hasWallpaper) {
                Box(modifier = Modifier.fillMaxSize()) {
                    WallpaperBackdropOverlay(
                        wallpaperUri = snapshot.wallpaperUri,
                        blurLevel = snapshot.wallpaperBlur,
                        dimPercent = snapshot.wallpaperDim,
                        vignettePercent = snapshot.wallpaperVignette,
                        grainPercent = snapshot.wallpaperGrain,
                        performanceMode = snapshot.performanceMode,
                        glassBlurPercent = snapshot.glassBlurPercent,
                    )
                    content()
                }
            } else if (renderWallpaperBackdrop && !snapshot.performanceMode && snapshot.glassBlurPercent > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    AmbientCrystalBackdrop(
                        blurPercent = snapshot.glassBlurPercent,
                        performanceMode = snapshot.performanceMode,
                    )
                    content()
                }
            } else {
                content()
            }
        }
    }
}
