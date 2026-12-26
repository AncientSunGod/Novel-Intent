package com.lagradost.quicknovel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderThemePresetsTest {

    @Test
    fun allPresetsHaveUniqueIdsOpaqueColorsAndHighContrast() {
        val presets = ReaderThemePresets.all
        assertTrue(presets.size >= 12)
        assertEquals(presets.size, presets.map { it.id }.toSet().size)
        assertEquals(presets.size, presets.map { it.name }.toSet().size)

        presets.forEach { preset ->
            assertEquals("Opaque bg for ${preset.id}", 0xFF, (preset.backgroundColor ushr 24) and 0xFF)
            assertEquals("Opaque fg for ${preset.id}", 0xFF, (preset.textColor ushr 24) and 0xFF)
            val ratio = ReaderThemePresets.contrastRatio(preset.backgroundColor, preset.textColor)
            assertTrue(
                "Preset ${preset.name} contrast too low: $ratio",
                ratio >= 7.0,
            )
        }
    }

    @Test
    fun toneFilteringAndMatchingWork() {
        assertEquals(ReaderThemePresets.all.size, ReaderThemePresets.filterByTone(ReaderThemeTone.ALL).size)
        assertTrue(ReaderThemePresets.filterByTone(ReaderThemeTone.DARK).isNotEmpty())
        assertTrue(ReaderThemePresets.filterByTone(ReaderThemeTone.WARM).isNotEmpty())
        assertTrue(ReaderThemePresets.filterByTone(ReaderThemeTone.LIGHT).isNotEmpty())

        val warm = ReaderThemePresets.findMatching(0xFFF2E6CF.toInt(), 0xFF2F2419.toInt())
        assertNotNull(warm)
        assertEquals("warm_parchment", warm!!.id)
    }
}
