package com.lagradost.quicknovel

import java.util.BitSet

enum class ResumeSource {
    MANUAL,
    TTS,
    NONE,
}

data class ResolvedResumeTarget(
    val chapterIndex: Int,
    val charOffset: Int,
    val source: ResumeSource,
)

/**
 * Pure JVM helper for deterministic chapter BitSet progression and
 * exact paragraph/sentence resume target resolution across manual reading and TTS.
 */
object ReaderProgressEngine {
    const val MAX_SEQUENTIAL_BITSET_SPAN = 64

    fun resolveResumeTarget(
        savedChapterIndex: Int,
        savedManualChar: Int,
        savedManualReadAtMs: Long,
        ttsResume: SentenceResumePoint?,
        totalChapters: Int,
        exactResumeEnabled: Boolean,
    ): ResolvedResumeTarget {
        if (totalChapters <= 0) {
            return ResolvedResumeTarget(chapterIndex = 0, charOffset = 0, source = ResumeSource.NONE)
        }

        val safeSavedChapter = savedChapterIndex.coerceIn(0, totalChapters - 1)
        val safeManualChar = savedManualChar.coerceAtLeast(0)
        val validTtsResume = ttsResume?.takeIf {
            it.chapterIndex in 0 until totalChapters && it.savedAtMs > 0L
        }

        val ttsIsNewer = validTtsResume != null && validTtsResume.savedAtMs >= savedManualReadAtMs
        if (!exactResumeEnabled) {
            val chapter = if (ttsIsNewer) validTtsResume!!.chapterIndex else safeSavedChapter
            return ResolvedResumeTarget(
                chapterIndex = chapter,
                charOffset = 0,
                source = ResumeSource.NONE,
            )
        }

        if (ttsIsNewer && validTtsResume != null) {
            return ResolvedResumeTarget(
                chapterIndex = validTtsResume.chapterIndex,
                charOffset = validTtsResume.startChar.coerceAtLeast(0),
                source = ResumeSource.TTS,
            )
        }

        return ResolvedResumeTarget(
            chapterIndex = safeSavedChapter,
            charOffset = safeManualChar,
            source = ResumeSource.MANUAL,
        )
    }

    /**
     * Marks chapters read in [bitSet] sequentially from [anchorChapterIndex] through [currentChapterIndex]
     * so continuous reading or TTS playback marks every traversed chapter as read without clobbering
     * unrelated chapters on explicit long jumps.
     *
     * Returns true if at least one bit changed.
     */
    fun markSequentialChaptersRead(
        bitSet: BitSet,
        anchorChapterIndex: Int,
        currentChapterIndex: Int,
        maxJumpSpan: Int = MAX_SEQUENTIAL_BITSET_SPAN,
    ): Boolean {
        if (currentChapterIndex < 0) return false
        val safeAnchor = anchorChapterIndex.coerceAtLeast(0)
        var changed = false

        if (currentChapterIndex >= safeAnchor && (currentChapterIndex - safeAnchor) <= maxJumpSpan) {
            for (idx in safeAnchor..currentChapterIndex) {
                if (!bitSet.get(idx)) {
                    bitSet.set(idx)
                    changed = true
                }
            }
        } else if (!bitSet.get(currentChapterIndex)) {
            bitSet.set(currentChapterIndex)
            changed = true
        }
        return changed
    }
}
