package com.lagradost.quicknovel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AdvancedTtsTest {

    @Test
    fun cleanSpokenTextStripsHtmlAndPromoLinesWhileKeepingDialogue() {
        assertEquals(
            "\"Hello, world!\" she said and smiled.",
            AdvancedTtsTextProcessor.cleanSpokenText("<p>\"Hello, world!\"</p> she said &amp; smiled."),
        )
        assertEquals("", AdvancedTtsTextProcessor.cleanSpokenText("Previous Chapter"))
        assertEquals("", AdvancedTtsTextProcessor.cleanSpokenText("Next Chapter"))
        assertEquals("", AdvancedTtsTextProcessor.cleanSpokenText("Read latest chapters at example.com"))
        assertEquals("", AdvancedTtsTextProcessor.cleanSpokenText("Support us on Patreon for bonus chapters"))
        assertEquals("", AdvancedTtsTextProcessor.cleanSpokenText("*** --- ..."))
        assertEquals(
            "Visit for details.",
            AdvancedTtsTextProcessor.cleanSpokenText("Visit https://example.com/abc for details."),
        )
    }

    @Test
    fun sleepModeAndClampingHandleInvalidAndBoundaryValues() {
        assertEquals(TtsSleepTimerMode.OFF, TtsSleepTimerMode.fromPref(null))
        assertEquals(TtsSleepTimerMode.OFF, TtsSleepTimerMode.fromPref("unknown"))
        assertEquals(TtsSleepTimerMode.DURATION, TtsSleepTimerMode.fromPref("duration"))
        assertEquals(TtsSleepTimerMode.END_OF_CHAPTER, TtsSleepTimerMode.fromPref("END_OF_CHAPTER"))

        assertEquals(0.1f, AdvancedTtsTextProcessor.clampSpeed(-5f), 0.0001f)
        assertEquals(7.0f, AdvancedTtsTextProcessor.clampSpeed(20f), 0.0001f)
        assertEquals(0.1f, AdvancedTtsTextProcessor.clampPitch(0f), 0.0001f)
        assertEquals(3.0f, AdvancedTtsTextProcessor.clampPitch(9f), 0.0001f)
        assertEquals(0, AdvancedTtsTextProcessor.clampDurationMinutes(-10))
        assertEquals(120, AdvancedTtsTextProcessor.clampDurationMinutes(500))
    }

    @Test
    fun perNovelPrefsRoundTripAndSanitize() {
        val raw = PerNovelTtsPrefs(
            engine = "invalid_engine",
            edgeVoice = "  ",
            systemVoice = "en-us-x-sfg-local",
            speed = 99f,
            pitch = -1f,
        )
        val safe = AdvancedTtsTextProcessor.sanitizePrefs(raw)
        assertEquals(EdgeTtsConstants.ENGINE_SYSTEM, safe.engine)
        assertEquals(EdgeTtsConstants.DEFAULT_VOICE, safe.edgeVoice)
        assertEquals(7.0f, safe.speed, 0.0001f)
        assertEquals(0.1f, safe.pitch, 0.0001f)

        val json = DataStore.mapper.writeValueAsString(safe)
        val decoded = DataStore.mapper.readValue(json, PerNovelTtsPrefs::class.java)
        assertEquals(safe, decoded)
    }

    @Test
    fun resumePointValidatesInputAndTruncatesLongPreview() {
        assertNull(AdvancedTtsTextProcessor.makeResumePoint(-1, 0, "Valid sentence"))
        assertNull(AdvancedTtsTextProcessor.makeResumePoint(0, -5, "Valid sentence"))
        assertNull(AdvancedTtsTextProcessor.makeResumePoint(0, 0, "Previous Chapter"))

        val longText = "A".repeat(140)
        val pt = AdvancedTtsTextProcessor.makeResumePoint(5, 42, longText, savedAtMs = 999L)
        assertNotNull(pt)
        assertEquals(5, pt!!.chapterIndex)
        assertEquals(42, pt.startChar)
        assertEquals(999L, pt.savedAtMs)
        assertEquals(true, pt.sentencePreview.length <= 90)
    }
}
