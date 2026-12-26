package com.lagradost.quicknovel

import kotlin.math.pow

enum class ReaderThemeTone(val label: String) {
    ALL("All"),
    DARK("Dark"),
    WARM("Warm"),
    LIGHT("Light"),
}

data class ReaderThemePreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val backgroundColor: Int,
    val textColor: Int,
    val tone: ReaderThemeTone,
)

/**
 * Curated pre-installed reading themes with WCAG AAA-grade text contrast (>= 7:1)
 * for comfortable long-session reading in dark, warm, and bright environments.
 */
object ReaderThemePresets {
    val all: List<ReaderThemePreset> = listOf(
        ReaderThemePreset(
            id = "classic_slate",
            name = "Classic Slate",
            subtitle = "Default dark",
            backgroundColor = 0xFF292832.toInt(),
            textColor = 0xFFCCCCCC.toInt(),
            tone = ReaderThemeTone.DARK,
        ),
        ReaderThemePreset(
            id = "midnight_ink",
            name = "Midnight Ink",
            subtitle = "Soft night",
            backgroundColor = 0xFF0D0F14.toInt(),
            textColor = 0xFFE6E8EE.toInt(),
            tone = ReaderThemeTone.DARK,
        ),
        ReaderThemePreset(
            id = "obsidian_oled",
            name = "Obsidian OLED",
            subtitle = "True black",
            backgroundColor = 0xFF000000.toInt(),
            textColor = 0xFFCCCCCC.toInt(),
            tone = ReaderThemeTone.DARK,
        ),
        ReaderThemePreset(
            id = "graphite_fog",
            name = "Graphite Fog",
            subtitle = "Matte charcoal",
            backgroundColor = 0xFF23262B.toInt(),
            textColor = 0xFFDCE1E7.toInt(),
            tone = ReaderThemeTone.DARK,
        ),
        ReaderThemePreset(
            id = "deep_abyss",
            name = "Deep Abyss",
            subtitle = "Oceanic slate",
            backgroundColor = 0xFF101E26.toInt(),
            textColor = 0xFFD5E6EC.toInt(),
            tone = ReaderThemeTone.DARK,
        ),
        ReaderThemePreset(
            id = "moss_canopy",
            name = "Moss Canopy",
            subtitle = "Night forest",
            backgroundColor = 0xFF111D18.toInt(),
            textColor = 0xFFD6E5DB.toInt(),
            tone = ReaderThemeTone.DARK,
        ),
        ReaderThemePreset(
            id = "dusk_plum",
            name = "Dusk Plum",
            subtitle = "Velvet indigo",
            backgroundColor = 0xFF1B1525.toInt(),
            textColor = 0xFFE3DAF0.toInt(),
            tone = ReaderThemeTone.DARK,
        ),
        ReaderThemePreset(
            id = "espresso_roast",
            name = "Espresso Roast",
            subtitle = "Warm coffee",
            backgroundColor = 0xFF231814.toInt(),
            textColor = 0xFFEAE0D5.toInt(),
            tone = ReaderThemeTone.WARM,
        ),
        ReaderThemePreset(
            id = "warm_parchment",
            name = "Warm Parchment",
            subtitle = "Aged paper",
            backgroundColor = 0xFFF2E6CF.toInt(),
            textColor = 0xFF2F2419.toInt(),
            tone = ReaderThemeTone.WARM,
        ),
        ReaderThemePreset(
            id = "amber_linen",
            name = "Amber Linen",
            subtitle = "Golden sepia",
            backgroundColor = 0xFFF7DFC6.toInt(),
            textColor = 0xFF472700.toInt(),
            tone = ReaderThemeTone.WARM,
        ),
        ReaderThemePreset(
            id = "ivory_paper",
            name = "Ivory Paper",
            subtitle = "Soft daylight",
            backgroundColor = 0xFFF8F5EE.toInt(),
            textColor = 0xFF242320.toInt(),
            tone = ReaderThemeTone.LIGHT,
        ),
        ReaderThemePreset(
            id = "arctic_mist",
            name = "Arctic Mist",
            subtitle = "Cool frost",
            backgroundColor = 0xFFEBF0F4.toInt(),
            textColor = 0xFF1B2630.toInt(),
            tone = ReaderThemeTone.LIGHT,
        ),
        ReaderThemePreset(
            id = "sage_leaf",
            name = "Sage Leaf",
            subtitle = "Botanical light",
            backgroundColor = 0xFFE6EEE7.toInt(),
            textColor = 0xFF1E2B22.toInt(),
            tone = ReaderThemeTone.LIGHT,
        ),
        ReaderThemePreset(
            id = "crisp_white",
            name = "Crisp White",
            subtitle = "Classic page",
            backgroundColor = 0xFFFFFFFF.toInt(),
            textColor = 0xFF111111.toInt(),
            tone = ReaderThemeTone.LIGHT,
        ),
    )

    fun filterByTone(tone: ReaderThemeTone): List<ReaderThemePreset> {
        return if (tone == ReaderThemeTone.ALL) all else all.filter { it.tone == tone }
    }

    fun findMatching(backgroundColor: Int, textColor: Int): ReaderThemePreset? {
        return all.firstOrNull {
            it.backgroundColor == backgroundColor && it.textColor == textColor
        }
    }

    fun relativeLuminance(argb: Int): Double {
        fun channel(c: Int): Double {
            val s = (c and 0xFF) / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        val r = channel(argb shr 16)
        val g = channel(argb shr 8)
        val b = channel(argb)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun contrastRatio(bgArgb: Int, fgArgb: Int): Double {
        val l1 = relativeLuminance(bgArgb)
        val l2 = relativeLuminance(fgArgb)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }
}
