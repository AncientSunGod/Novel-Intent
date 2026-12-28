package com.lagradost.quicknovel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.BitSet

class ReaderProgressEngineTest {
    @Test
    fun resolveResumeTargetSelectsNewerTtsSentenceVsManualReading() {
        val ttsResume = SentenceResumePoint(
            chapterIndex = 101,
            startChar = 482,
            sentencePreview = "He stepped through the seventh gate.",
            savedAtMs = 2_000_000L,
        )

        // Newer TTS resume wins with exact chapter + sentence char offset
        val ttsTarget = ReaderProgressEngine.resolveResumeTarget(
            savedChapterIndex = 99,
            savedManualChar = 120,
            savedManualReadAtMs = 1_500_000L,
            ttsResume = ttsResume,
            totalChapters = 300,
            exactResumeEnabled = true,
        )
        assertEquals(101, ttsTarget.chapterIndex)
        assertEquals(482, ttsTarget.charOffset)
        assertEquals(ResumeSource.TTS, ttsTarget.source)

        // Newer manual read (e.g. user scrolled or picked another chapter) overrides older TTS resume
        val manualTarget = ReaderProgressEngine.resolveResumeTarget(
            savedChapterIndex = 102,
            savedManualChar = 915,
            savedManualReadAtMs = 2_500_000L,
            ttsResume = ttsResume,
            totalChapters = 300,
            exactResumeEnabled = true,
        )
        assertEquals(102, manualTarget.chapterIndex)
        assertEquals(915, manualTarget.charOffset)
        assertEquals(ResumeSource.MANUAL, manualTarget.source)
    }

    @Test
    fun resolveResumeTargetZeroesCharOffsetWhenExactResumeDisabled() {
        val target = ReaderProgressEngine.resolveResumeTarget(
            savedChapterIndex = 101,
            savedManualChar = 740,
            savedManualReadAtMs = 3_000_000L,
            ttsResume = SentenceResumePoint(
                chapterIndex = 101,
                startChar = 800,
                sentencePreview = "Later sentence",
                savedAtMs = 3_100_000L,
            ),
            totalChapters = 200,
            exactResumeEnabled = false,
        )
        assertEquals(101, target.chapterIndex)
        assertEquals(0, target.charOffset)
        assertEquals(ResumeSource.NONE, target.source)
    }

    @Test
    fun markSequentialChaptersReadMarksAll61ChaptersAndSkipsHugeJumps() {
        val bitSet = BitSet()
        var anchor = 0
        for (ch in 0..60) {
            ReaderProgressEngine.markSequentialChaptersRead(
                bitSet = bitSet,
                anchorChapterIndex = anchor,
                currentChapterIndex = ch,
            )
            anchor = ch
        }
        assertEquals(61, bitSet.cardinality())
        for (ch in 0..60) {
            assertTrue("Chapter $ch should be marked read", bitSet.get(ch))
        }

        // Long explicit jump from chapter 60 -> chapter 199 must only mark chapter 199, not 61..198
        val changed = ReaderProgressEngine.markSequentialChaptersRead(
            bitSet = bitSet,
            anchorChapterIndex = 60,
            currentChapterIndex = 199,
        )
        assertTrue(changed)
        assertTrue(bitSet.get(199))
        assertFalse(bitSet.get(150))
    }
}
