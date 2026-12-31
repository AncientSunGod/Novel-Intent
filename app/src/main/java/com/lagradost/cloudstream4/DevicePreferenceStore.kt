package com.lagradost.cloudstream4

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.preference.PreferenceManager
import com.lagradost.quicknovel.ui.common.ChapterSortingMethodType
import com.lagradost.quicknovel.ui.common.SortingMethodType
import com.lagradost.quicknovel.util.Apis.Companion.apis
import com.mihon.common.preference.AndroidPreferenceStore
import com.mihon.common.preference.PreferenceStore
import com.mihon.common.preference.getEnum
import kotlinx.collections.immutable.toPersistentHashSet
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Volatile
private var cachedStoreAppContext: Context? = null

@Volatile
private var cachedPreferenceStore: AndroidPreferenceStore? = null

@Volatile
private var cachedAppSettings: AppSettings? = null

private fun getCachedAppSettings(context: Context): AppSettings {
    val appCtx = context.applicationContext ?: context
    val existing = cachedAppSettings
    if (existing != null && cachedStoreAppContext === appCtx) {
        return existing
    }
    return synchronized(ThemeSettingsObserver) {
        val doubleChecked = cachedAppSettings
        if (doubleChecked != null && cachedStoreAppContext === appCtx) {
            doubleChecked
        } else {
            val store = AndroidPreferenceStore(appCtx)
            val settings = AppSettings(preferences = store)
            cachedStoreAppContext = appCtx
            cachedPreferenceStore = store
            cachedAppSettings = settings
            settings
        }
    }
}

@Composable
fun rememberAppSettings(): AppSettings {
    val context = LocalContext.current
    return remember(context.applicationContext ?: context) { getCachedAppSettings(context) }
}

fun AppSettings(context: Context): AppSettings = getCachedAppSettings(context)

@Immutable
data class ThemeSettingsSnapshot(
    val theme: String = "AmoledLight",
    val primaryColor: String = "Normal",
    val customAccentEnabled: Boolean = false,
    val customAccentColor: Int = 0xFF3D50FA.toInt(),
    val accentGradientEnabled: Boolean = false,
    val accentGradientEndColor: Int = 0xFF00C2FF.toInt(),
    val customNavSelectedEnabled: Boolean = false,
    val customNavSelectedColor: Int = 0xFF3D50FA.toInt(),
    val customBackgroundEnabled: Boolean = false,
    val customBackgroundColor: Int = 0xFF111111.toInt(),
    val customSurfaceEnabled: Boolean = false,
    val customSurfaceColor: Int = 0xFF161616.toInt(),
    val customTextEnabled: Boolean = false,
    val customTextColor: Int = 0xFFE9EAEE.toInt(),
    val lightGlareDim: Int = 0,
    val glassOpacity: Int = 80,
    val glassBlurPercent: Int = 55,
    val glassBorderIntensity: Int = 14,
    val glassCornerRadius: Int = 18,
    val glassAccentGlow: Boolean = false,
    val cardBorderStyle: String = "subtle",
    val wallpaperUri: String = "",
    val wallpaperBlur: Int = 0,
    val wallpaperDim: Int = 35,
    val wallpaperVignette: Int = 20,
    val wallpaperGrain: Int = 0,
    val navbarWidthDp: Int = 420,
    val navBarStyle: String = "combined",
    val appFontScalePercent: Int = 100,
    val compactDensity: Boolean = false,
    val performanceMode: Boolean = false,
    val coverAuraGlow: Boolean = true,
    val tactileResponse: Boolean = true,
)

/**
 * Single SharedPreferences listener shared across all CloudStreamThemeAppSettings instances,
 * replacing 32+ per-composition callbackFlow registrations.
 */
object ThemeSettingsObserver {
    private val trackedKeys = setOf(
        "theme_key",
        "primary_color_key",
        "custom_accent_enabled",
        "custom_accent_color",
        "accent_gradient_enabled",
        "accent_gradient_end_color",
        "custom_nav_selected_enabled",
        "custom_nav_selected_color",
        "custom_background_enabled",
        "custom_background_color",
        "custom_surface_enabled",
        "custom_surface_color",
        "custom_text_enabled",
        "custom_text_color",
        "light_glare_dim_percent",
        "glass_opacity_percent",
        "glass_blur_percent",
        "glass_border_percent",
        "glass_corner_radius_dp",
        "glass_accent_glow",
        "card_border_style",
        "ui_wallpaper_uri",
        "background_blur",
        "background_dim",
        "background_vignette",
        "noise_texture_intensity",
        "navbar_width",
        "nav_bar_style",
        "app_font_scale",
        "compact_layout_density",
        "performance_mode_enabled",
        "cover_aura_glow",
        "library_tactile_response_enabled",
    )

    @Volatile
    private var observedPrefs: SharedPreferences? = null

    @Volatile
    private var stateFlow: MutableStateFlow<ThemeSettingsSnapshot>? = null

    // Keep strong reference because SharedPreferences stores listeners in a WeakHashMap.
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
        if (key == null || key in trackedKeys) {
            stateFlow?.value = readSnapshot(prefs)
        }
    }

    fun flow(context: Context): StateFlow<ThemeSettingsSnapshot> {
        val appCtx = context.applicationContext ?: context
        val prefs = PreferenceManager.getDefaultSharedPreferences(appCtx)
        val existing = stateFlow
        if (existing != null && observedPrefs === prefs) {
            return existing.asStateFlow()
        }
        return synchronized(this) {
            val current = stateFlow
            if (current != null && observedPrefs === prefs) {
                current.asStateFlow()
            } else {
                observedPrefs?.unregisterOnSharedPreferenceChangeListener(listener)
                val next = MutableStateFlow(readSnapshot(prefs))
                observedPrefs = prefs
                stateFlow = next
                prefs.registerOnSharedPreferenceChangeListener(listener)
                next.asStateFlow()
            }
        }
    }

    private fun readSnapshot(prefs: SharedPreferences): ThemeSettingsSnapshot {
        fun str(key: String, def: String): String =
            runCatching { prefs.getString(key, def) }.getOrNull() ?: def
        fun int(key: String, def: Int): Int =
            runCatching { prefs.getInt(key, def) }.getOrDefault(def)
        fun bool(key: String, def: Boolean): Boolean =
            runCatching { prefs.getBoolean(key, def) }.getOrDefault(def)

        return ThemeSettingsSnapshot(
            theme = str("theme_key", "AmoledLight"),
            primaryColor = str("primary_color_key", "Normal"),
            customAccentEnabled = bool("custom_accent_enabled", false),
            customAccentColor = int("custom_accent_color", 0xFF3D50FA.toInt()),
            accentGradientEnabled = bool("accent_gradient_enabled", false),
            accentGradientEndColor = int("accent_gradient_end_color", 0xFF00C2FF.toInt()),
            customNavSelectedEnabled = bool("custom_nav_selected_enabled", false),
            customNavSelectedColor = int("custom_nav_selected_color", 0xFF3D50FA.toInt()),
            customBackgroundEnabled = bool("custom_background_enabled", false),
            customBackgroundColor = int("custom_background_color", 0xFF111111.toInt()),
            customSurfaceEnabled = bool("custom_surface_enabled", false),
            customSurfaceColor = int("custom_surface_color", 0xFF161616.toInt()),
            customTextEnabled = bool("custom_text_enabled", false),
            customTextColor = int("custom_text_color", 0xFFE9EAEE.toInt()),
            lightGlareDim = int("light_glare_dim_percent", 0),
            glassOpacity = int("glass_opacity_percent", 80),
            glassBlurPercent = int("glass_blur_percent", 55),
            glassBorderIntensity = int("glass_border_percent", 14),
            glassCornerRadius = int("glass_corner_radius_dp", 18),
            glassAccentGlow = bool("glass_accent_glow", false),
            cardBorderStyle = str("card_border_style", "subtle"),
            wallpaperUri = str("ui_wallpaper_uri", ""),
            wallpaperBlur = int("background_blur", 0),
            wallpaperDim = int("background_dim", 35),
            wallpaperVignette = int("background_vignette", 20),
            wallpaperGrain = int("noise_texture_intensity", 0),
            navbarWidthDp = int("navbar_width", 420),
            navBarStyle = str("nav_bar_style", "combined"),
            appFontScalePercent = int("app_font_scale", 100),
            compactDensity = bool("compact_layout_density", false),
            performanceMode = bool("performance_mode_enabled", false),
            coverAuraGlow = bool("cover_aura_glow", true),
            tactileResponse = bool("library_tactile_response_enabled", true),
        )
    }
}

/**
 * App settings for every setting we have, that way we can just inject AppSettings into a viewmodel,
 * or similar.
 *
 * We use an internal constructor to force the user to construct it using the plantform specific
 * initalizer
 * */
class AppSettings internal constructor(
    preferences: PreferenceStore,
) {
    val ui = UIPreferences(preferences)
    val provider = ProviderPreferences(preferences)
    val updates = UpdatePreferences(preferences)
    val download = DownloadPreferences(preferences)
    val reader = ReaderPreferences(preferences)
    val results = ResultsPagePreferences(preferences)
    val history = HistoryPagePreferences(preferences)
    val downloads = DownloadPagePreferences(preferences)
    val main = MainPagePreferences(preferences)
    val sync = SyncPreferences(preferences)
}

class SyncPreferences(preferences: PreferenceStore) {
    val syncBookmarks = preferences.getBoolean("sync_include_bookmarks", true)
    val syncSettings = preferences.getBoolean("sync_include_settings", true)
    val syncProgress = preferences.getBoolean("sync_include_progress", true)
    val cloudFolderUri = preferences.getString("cloud_sync_folder_uri", "")
    val lastCloudSyncMs = preferences.getLong("cloud_sync_last_ms", 0L)
    val tgDeleteLocalAfterUpload = preferences.getBoolean("tg_delete_local_after_upload", false)
    val tgCompileBeforeBackup = preferences.getBoolean("tg_compile_before_backup", false)
    val tgIncludeAppBackupJson = preferences.getBoolean("tg_include_app_backup_json", true)
}

class MainPagePreferences(preferences: PreferenceStore) {
    val isRow = preferences.getBoolean("search_list_view_key", false)
}

class DownloadPagePreferences(preferences: PreferenceStore) {
    val currentPage = preferences.getInt(
        "download_current_tab",
        0,
    )
    val downloadSortingMethod = preferences.getEnum(
        "download_sorting_method",
        SortingMethodType.Default,
    )
    val bookmarkSortingMethod = preferences.getEnum(
        "bookmark_sorting_method",
        SortingMethodType.Default,
    )
    val isRow = preferences.getBoolean("download_list_view_key", true)
    val displayMode = preferences.getInt("library_display_mode", 1)
    val quickFilter = preferences.getString("library_quick_filter", "all")
}

class HistoryPagePreferences(preferences: PreferenceStore) {
    val sortingMethod = preferences.getEnum(
        "history_sort_method",
        SortingMethodType.Default,
    )
    val isRow = preferences.getBoolean("history_list_view_key", true)
}

class ResultsPagePreferences(preferences: PreferenceStore) {
    val sortingMethod = preferences.getEnum(
        "results_sort_method",
        ChapterSortingMethodType.Default,
    )
}

class ReaderPreferences(preferences: PreferenceStore) {
    val externalReader = preferences.getBoolean(
        "external_reader",
        true,
    )
    val authorNotes = preferences.getBoolean(
        "author_notes",
        false,
    )
    val cleanerMode = preferences.getBoolean(
        "reader_cleaner_mode",
        false,
    )
    val translationEngineMode = preferences.getString(
        "translation_engine_mode",
        com.lagradost.quicknovel.util.translation.models.TranslationEngineMode.ORIGINAL.prefValue,
    )
    val ttsScrollMode = preferences.getInt(
        "reader_tts_scroll_mode",
        0,
    )
    val ttsPauseScrollMode = preferences.getInt(
        "reader_tts_pause_scroll_mode",
        0,
    )
    val ttsChapterLock = preferences.getBoolean(
        "reader_tts_chapter_lock",
        true,
    )
}

class ProviderPreferences(preferences: PreferenceStore) {
    val searchProvidersList by lazy {
        preferences.getStringSet("search_providers_list", apis.map { it.name }.toSet())
    }
    val searchLangList by lazy {
        preferences.getStringSet("provider_lang_key", apis.map { it.lang }.toPersistentHashSet())
    }
}

class UpdatePreferences(preferences: PreferenceStore) {
    val showAppUpdates = preferences.getBoolean(
        "auto_update",
        true,
    )
    val dontDisturbUpdates = preferences.getBoolean(
        "dont_disturb_updates",
        false,
    )
    val skipUpdate = preferences.getString("skip_update_key", "")
    val apkInstaller = preferences.getInt("apk_installer_key", 1)

    val chapterUpdatesEnabled = preferences.getBoolean(
        "chapter_updates_enabled",
        true,
    )
    val chapterUpdateIntervalHours = preferences.getInt(
        "chapter_update_interval_hours",
        6,
    )
    val chapterUpdatesWifiOnly = preferences.getBoolean(
        "chapter_updates_wifi_only",
        false,
    )
    val chapterUpdatesNotifications = preferences.getBoolean(
        "chapter_updates_notifications",
        true,
    )
    val autoFollowBookmarked = preferences.getBoolean(
        "chapter_updates_auto_follow_bookmarked",
        true,
    )
}

class DownloadPreferences(preferences: PreferenceStore) {
    val autoUpdate = preferences.getBoolean(
        "auto_update",
        true,
    )
}

class UIPreferences(preferences: PreferenceStore) {
    val primaryColor = preferences.getString(
        "primary_color_key", "Normal"
    )
    val theme = preferences.getString(
        "theme_key", "AmoledLight"
    )
    val ratingFormat = preferences.getString(
        "rating_format",
        "star",
    )
    val locale = preferences.getString(
        "locale_key",
        "en",
    )

    val customAccentEnabled = preferences.getBoolean("custom_accent_enabled", false)
    val customAccentColor = preferences.getInt("custom_accent_color", 0xFF3D50FA.toInt())

    val accentGradientEnabled = preferences.getBoolean("accent_gradient_enabled", false)
    val accentGradientEndColor = preferences.getInt("accent_gradient_end_color", 0xFF00C2FF.toInt())

    val customNavSelectedEnabled = preferences.getBoolean("custom_nav_selected_enabled", false)
    val customNavSelectedColor = preferences.getInt("custom_nav_selected_color", 0xFF3D50FA.toInt())

    val customBackgroundEnabled = preferences.getBoolean("custom_background_enabled", false)
    val customBackgroundColor = preferences.getInt("custom_background_color", 0xFF111111.toInt())

    val customSurfaceEnabled = preferences.getBoolean("custom_surface_enabled", false)
    val customSurfaceColor = preferences.getInt("custom_surface_color", 0xFF161616.toInt())

    val customTextEnabled = preferences.getBoolean("custom_text_enabled", false)
    val customTextColor = preferences.getInt("custom_text_color", 0xFFE9EAEE.toInt())

    val lightGlareDim = preferences.getInt("light_glare_dim_percent", 0)
    val glassOpacity = preferences.getInt("glass_opacity_percent", 80)
    val glassBlurPercent = preferences.getInt("glass_blur_percent", 55)
    val glassBorderIntensity = preferences.getInt("glass_border_percent", 14)
    val glassCornerRadius = preferences.getInt("glass_corner_radius_dp", 18)
    val glassAccentGlow = preferences.getBoolean("glass_accent_glow", false)
    val cardBorderStyle = preferences.getString("card_border_style", "subtle")

    val wallpaperUri = preferences.getString("ui_wallpaper_uri", "")
    val wallpaperBlur = preferences.getInt("background_blur", 0)
    val wallpaperDim = preferences.getInt("background_dim", 35)
    val wallpaperVignette = preferences.getInt("background_vignette", 20)
    val wallpaperGrain = preferences.getInt("noise_texture_intensity", 0)

    val navbarWidthDp = preferences.getInt("navbar_width", 420)
    val navBarStyle = preferences.getString("nav_bar_style", "combined")
    val appFontScalePercent = preferences.getInt("app_font_scale", 100)
    val compactDensity = preferences.getBoolean("compact_layout_density", false)
    val performanceMode = preferences.getBoolean("performance_mode_enabled", false)
    val coverAuraGlow = preferences.getBoolean("cover_aura_glow", true)
    val tactileResponse = preferences.getBoolean("library_tactile_response_enabled", true)

    data class AppearancePreset(
        val id: String,
        val label: String,
        val accentColor: Int,
        val backgroundColor: Int,
        val gradientEndColor: Int? = null,
    )

    companion object {
        val APPEARANCE_PRESETS: List<AppearancePreset> = listOf(
            AppearancePreset("midnight_glass", "Midnight Glass", 0xFF60A5FA.toInt(), 0xFF0A0E17.toInt(), 0xFFA78BFA.toInt()),
            AppearancePreset("amoled_pure", "AMOLED Pure", 0xFF38BDF8.toInt(), 0xFF000000.toInt()),
            AppearancePreset("aurora_veil", "Aurora Veil", 0xFF2DD4BF.toInt(), 0xFF07131A.toInt(), 0xFF34D399.toInt()),
            AppearancePreset("obsidian_ember", "Obsidian Ember", 0xFFF59E0B.toInt(), 0xFF0E0B09.toInt(), 0xFFEF4444.toInt()),
            AppearancePreset("nordic_frost", "Nordic Frost", 0xFF93C5FD.toInt(), 0xFF101826.toInt(), 0xFF67E8F9.toInt()),
            AppearancePreset("sakura_dusk", "Sakura Dusk", 0xFFF472B6.toInt(), 0xFF160E18.toInt(), 0xFFC084FC.toInt()),
            AppearancePreset("cyber_violet", "Cyber Violet", 0xFFA855F7.toInt(), 0xFF0B0714.toInt(), 0xFF38BDF8.toInt()),
            AppearancePreset("emerald_sanctum", "Emerald Sanctum", 0xFF10B981.toInt(), 0xFF07120E.toInt(), 0xFF84CC16.toInt()),
            AppearancePreset("ocean_abyss", "Ocean Abyss", 0xFF06B6D4.toInt(), 0xFF050F1E.toInt(), 0xFF3B82F6.toInt()),
            AppearancePreset("crimson_eclipse", "Crimson Eclipse", 0xFFFB7185.toInt(), 0xFF12080C.toInt(), 0xFFF97316.toInt()),
            AppearancePreset("nebula_rose", "Nebula Rose", 0xFFE879F9.toInt(), 0xFF120A1E.toInt(), 0xFFFB7185.toInt()),
            AppearancePreset("graphite_minimal", "Graphite Minimal", 0xFFE2E8F0.toInt(), 0xFF121316.toInt()),
            AppearancePreset("velvet_gold", "Velvet Gold", 0xFFEAB308.toInt(), 0xFF0F0D09.toInt(), 0xFFF59E0B.toInt()),
            AppearancePreset("twilight_slate", "Twilight Slate", 0xFF818CF8.toInt(), 0xFF111521.toInt(), 0xFF60A5FA.toInt()),
            AppearancePreset("sepia_parchment", "Sepia Parchment", 0xFF92400E.toInt(), 0xFFF2E6D0.toInt()),
            AppearancePreset("solar_sand", "Solar Sand", 0xFFC2410C.toInt(), 0xFFFAF4EC.toInt(), 0xFFF59E0B.toInt()),
            AppearancePreset("warm_paper", "Warm Paper", 0xFFB45309.toInt(), 0xFFF5EFE6.toInt()),
            AppearancePreset("default_dark", "Default Dark", 0xFF60A5FA.toInt(), 0xFF121212.toInt()),
        )
    }

    fun applyAppearancePreset(presetId: String) {
        when (presetId) {
            "midnight_glass" -> applyPresetValues(
                themeName = "Black",
                accent = 0xFF60A5FA.toInt(),
                gradientEnd = 0xFFA78BFA.toInt(),
                background = 0xFF0A0E17.toInt(),
                surface = 0xFF131B2E.toInt(),
                opacity = 74, blur = 72, border = 18, corner = 20,
                glow = true, borderStyle = "gradient",
            )

            "amoled_pure" -> applyPresetValues(
                themeName = "Amoled",
                accent = 0xFF38BDF8.toInt(),
                background = 0xFF000000.toInt(),
                surface = 0xFF0D0F14.toInt(),
                opacity = 84, blur = 40, border = 14, corner = 16,
                glow = false, borderStyle = "subtle",
            )

            "aurora_veil" -> applyPresetValues(
                themeName = "Black",
                accent = 0xFF2DD4BF.toInt(),
                gradientEnd = 0xFF34D399.toInt(),
                background = 0xFF07131A.toInt(),
                surface = 0xFF0F222C.toInt(),
                opacity = 72, blur = 76, border = 18, corner = 22,
                glow = true, borderStyle = "gradient",
            )

            "obsidian_ember" -> applyPresetValues(
                themeName = "Amoled",
                accent = 0xFFF59E0B.toInt(),
                gradientEnd = 0xFFEF4444.toInt(),
                background = 0xFF0E0B09.toInt(),
                surface = 0xFF1B1512.toInt(),
                opacity = 80, blur = 58, border = 16, corner = 18,
                glow = true, borderStyle = "gradient",
            )

            "nordic_frost" -> applyPresetValues(
                themeName = "Black",
                accent = 0xFF93C5FD.toInt(),
                gradientEnd = 0xFF67E8F9.toInt(),
                background = 0xFF101826.toInt(),
                surface = 0xFF1B273A.toInt(),
                opacity = 68, blur = 82, border = 20, corner = 22,
                glow = true, borderStyle = "gradient",
            )

            "sakura_dusk" -> applyPresetValues(
                themeName = "Black",
                accent = 0xFFF472B6.toInt(),
                gradientEnd = 0xFFC084FC.toInt(),
                background = 0xFF160E18.toInt(),
                surface = 0xFF241828.toInt(),
                opacity = 74, blur = 70, border = 18, corner = 22,
                glow = true, borderStyle = "gradient",
            )

            "cyber_violet" -> applyPresetValues(
                themeName = "Amoled",
                accent = 0xFFA855F7.toInt(),
                gradientEnd = 0xFF38BDF8.toInt(),
                background = 0xFF0B0714.toInt(),
                surface = 0xFF171029.toInt(),
                opacity = 74, blur = 74, border = 20, corner = 20,
                glow = true, borderStyle = "gradient",
            )

            "emerald_sanctum" -> applyPresetValues(
                themeName = "Black",
                accent = 0xFF10B981.toInt(),
                gradientEnd = 0xFF84CC16.toInt(),
                background = 0xFF07120E.toInt(),
                surface = 0xFF11231C.toInt(),
                opacity = 78, blur = 64, border = 16, corner = 18,
                glow = true, borderStyle = "subtle",
            )

            "ocean_abyss" -> applyPresetValues(
                themeName = "Black",
                accent = 0xFF06B6D4.toInt(),
                gradientEnd = 0xFF3B82F6.toInt(),
                background = 0xFF050F1E.toInt(),
                surface = 0xFF0D1E35.toInt(),
                opacity = 70, blur = 78, border = 18, corner = 20,
                glow = true, borderStyle = "gradient",
            )

            "crimson_eclipse" -> applyPresetValues(
                themeName = "Amoled",
                accent = 0xFFFB7185.toInt(),
                gradientEnd = 0xFFF97316.toInt(),
                background = 0xFF12080C.toInt(),
                surface = 0xFF211017.toInt(),
                opacity = 78, blur = 62, border = 18, corner = 18,
                glow = true, borderStyle = "gradient",
            )

            "nebula_rose" -> applyPresetValues(
                themeName = "Black",
                accent = 0xFFE879F9.toInt(),
                gradientEnd = 0xFFFB7185.toInt(),
                background = 0xFF120A1E.toInt(),
                surface = 0xFF1E1331.toInt(),
                opacity = 72, blur = 80, border = 20, corner = 22,
                glow = true, borderStyle = "gradient",
            )

            "graphite_minimal" -> applyPresetValues(
                themeName = "Black",
                accent = 0xFFE2E8F0.toInt(),
                background = 0xFF121316.toInt(),
                surface = 0xFF1D1F24.toInt(),
                opacity = 90, blur = 18, border = 12, corner = 14,
                glow = false, borderStyle = "subtle",
            )

            "velvet_gold" -> applyPresetValues(
                themeName = "Amoled",
                accent = 0xFFEAB308.toInt(),
                gradientEnd = 0xFFF59E0B.toInt(),
                background = 0xFF0F0D09.toInt(),
                surface = 0xFF1E1911.toInt(),
                opacity = 80, blur = 56, border = 16, corner = 18,
                glow = true, borderStyle = "gradient",
            )

            "twilight_slate" -> applyPresetValues(
                themeName = "Black",
                accent = 0xFF818CF8.toInt(),
                gradientEnd = 0xFF60A5FA.toInt(),
                background = 0xFF111521.toInt(),
                surface = 0xFF1B2235.toInt(),
                opacity = 76, blur = 68, border = 16, corner = 20,
                glow = true, borderStyle = "subtle",
            )

            "sepia_parchment" -> applyPresetValues(
                themeName = "Light",
                accent = 0xFF92400E.toInt(),
                background = 0xFFF2E6D0.toInt(),
                surface = 0xFFE6D5B8.toInt(),
                textColor = 0xFF2B2118.toInt(),
                glareDim = 10,
                opacity = 90, blur = 36, border = 12, corner = 16,
                glow = false, borderStyle = "subtle",
            )

            "solar_sand" -> applyPresetValues(
                themeName = "Light",
                accent = 0xFFC2410C.toInt(),
                gradientEnd = 0xFFF59E0B.toInt(),
                background = 0xFFFAF4EC.toInt(),
                surface = 0xFFF0E6D8.toInt(),
                textColor = 0xFF28201B.toInt(),
                glareDim = 6,
                opacity = 86, blur = 44, border = 14, corner = 18,
                glow = false, borderStyle = "subtle",
            )

            "warm_paper" -> applyPresetValues(
                themeName = "Light",
                accent = 0xFFB45309.toInt(),
                background = 0xFFF5EFE6.toInt(),
                surface = 0xFFEBE2D3.toInt(),
                textColor = 0xFF231F20.toInt(),
                glareDim = 8,
                opacity = 88, blur = 48, border = 12, corner = 16,
                glow = false, borderStyle = "subtle",
            )

            else -> {
                // default_dark
                resetColorsToDefaults()
                resetGlassToDefaults()
                theme.set("Black")
                primaryColor.set("Normal")
            }
        }
    }

    private fun applyPresetValues(
        themeName: String,
        accent: Int,
        background: Int,
        surface: Int,
        gradientEnd: Int? = null,
        textColor: Int? = null,
        glareDim: Int? = null,
        opacity: Int,
        blur: Int,
        border: Int,
        corner: Int,
        glow: Boolean,
        borderStyle: String,
    ) {
        theme.set(themeName)
        primaryColor.set("Normal")
        customAccentEnabled.set(true)
        customAccentColor.set(accent)
        if (gradientEnd != null) {
            accentGradientEnabled.set(true)
            accentGradientEndColor.set(gradientEnd)
        } else {
            accentGradientEnabled.set(false)
        }
        customBackgroundEnabled.set(true)
        customBackgroundColor.set(background)
        customSurfaceEnabled.set(true)
        customSurfaceColor.set(surface)
        if (textColor != null) {
            customTextEnabled.set(true)
            customTextColor.set(textColor)
        } else {
            customTextEnabled.set(false)
        }
        if (glareDim != null) {
            lightGlareDim.set(glareDim)
        }
        glassOpacity.set(opacity)
        glassBlurPercent.set(blur)
        glassBorderIntensity.set(border)
        glassCornerRadius.set(corner)
        glassAccentGlow.set(glow)
        cardBorderStyle.set(borderStyle)
    }

    fun resetColorsToDefaults() {
        customAccentEnabled.delete()
        customAccentColor.delete()
        accentGradientEnabled.delete()
        accentGradientEndColor.delete()
        customNavSelectedEnabled.delete()
        customNavSelectedColor.delete()
        customBackgroundEnabled.delete()
        customBackgroundColor.delete()
        customSurfaceEnabled.delete()
        customSurfaceColor.delete()
        customTextEnabled.delete()
        customTextColor.delete()
        lightGlareDim.delete()
    }

    fun resetGlassToDefaults() {
        glassOpacity.delete()
        glassBlurPercent.delete()
        glassBorderIntensity.delete()
        glassCornerRadius.delete()
        glassAccentGlow.delete()
        cardBorderStyle.delete()
        coverAuraGlow.delete()
        performanceMode.delete()
    }

    fun resetWallpaperToDefaults() {
        wallpaperUri.delete()
        wallpaperBlur.delete()
        wallpaperDim.delete()
        wallpaperVignette.delete()
        wallpaperGrain.delete()
    }

    fun resetLayoutToDefaults() {
        compactDensity.delete()
        navbarWidthDp.delete()
        navBarStyle.delete()
        appFontScalePercent.delete()
        tactileResponse.delete()
    }

    /**
     * Resets all appearance, color, glass, wallpaper, and layout preferences to defaults.
     * Reader/TTS preferences are stored separately and strictly preserved.
     */
    fun resetAppearanceToDefaults() {
        theme.delete()
        primaryColor.delete()
        resetColorsToDefaults()
        resetGlassToDefaults()
        resetWallpaperToDefaults()
        resetLayoutToDefaults()
    }
}