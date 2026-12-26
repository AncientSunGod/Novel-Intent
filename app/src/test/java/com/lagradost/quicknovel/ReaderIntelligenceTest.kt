package com.lagradost.quicknovel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderIntelligenceTest {

    @Test
    fun bookmarkAddDeduplicateAndRemove() {
        var snap = ReaderIntelligenceSnapshot()
        snap = ReaderIntelligenceEngine.addOrUpdateBookmark(
            snapshot = snap,
            novelKey = "t:shadow slave",
            novelTitle = "Shadow Slave",
            chapterIndex = 10,
            chapterTitle = "Chapter 11",
            charOffset = 105,
            snippet = "First snippet",
            note = "Key clue",
            nowMs = 1_000L,
        )
        assertEquals(1, snap.bookmarks.size)

        // Nearby offset inside same 40-char bucket deduplicates cleanly.
        snap = ReaderIntelligenceEngine.addOrUpdateBookmark(
            snapshot = snap,
            novelKey = "t:shadow slave",
            novelTitle = "Shadow Slave",
            chapterIndex = 10,
            chapterTitle = "Chapter 11",
            charOffset = 115,
            snippet = "Updated snippet",
            note = "Updated note",
            nowMs = 2_000L,
        )
        assertEquals(1, snap.bookmarks.size)
        assertEquals("Updated note", snap.bookmarks.first().note)

        val id = snap.bookmarks.first().id
        snap = ReaderIntelligenceEngine.removeBookmark(snap, id)
        assertTrue(snap.bookmarks.isEmpty())
    }

    @Test
    fun quoteAddEditSearchSortDeleteAndJsonRoundTrip() {
        var snap = ReaderIntelligenceSnapshot()
        val (s1, q1) = ReaderIntelligenceEngine.addQuote(
            snapshot = snap,
            novelKey = "t:beta",
            novelTitle = "Beta Story",
            chapterIndex = 5,
            chapterTitle = "Ch 6",
            charOffset = 20,
            text = "Stars do not fear the night.",
            note = "Foreshadowing",
            nowMs = 1_000L,
        )
        assertNotNull(q1)
        val (s2, q2) = ReaderIntelligenceEngine.addQuote(
            snapshot = s1,
            novelKey = "t:alpha",
            novelTitle = "Alpha Story",
            chapterIndex = 2,
            chapterTitle = "Ch 3",
            charOffset = 10,
            text = "Hope is forged in steel.",
            nowMs = 2_000L,
        )
        assertNotNull(q2)
        snap = s2

        // Deduplicate identical quote in same chapter.
        val (deduped, _) = ReaderIntelligenceEngine.addQuote(
            snapshot = snap,
            novelKey = "t:alpha",
            novelTitle = "Alpha Story",
            chapterIndex = 2,
            chapterTitle = "Ch 3",
            charOffset = 10,
            text = "hope is forged in steel.",
            note = "Added later",
            nowMs = 3_000L,
        )
        assertEquals(2, deduped.quotes.size)

        val edited = ReaderIntelligenceEngine.updateQuoteNote(deduped, q1!!.id, "Edited note")
        assertEquals("Edited note", edited.quotes.first { it.id == q1.id }.note)

        // Search & Sort
        assertEquals(1, ReaderIntelligenceEngine.queryQuotes(edited.quotes, query = "forged").size)
        assertEquals(1, ReaderIntelligenceEngine.queryQuotes(edited.quotes, query = "edited").size)
        assertEquals(
            "Alpha Story",
            ReaderIntelligenceEngine.queryQuotes(edited.quotes, sortMode = QuoteSortMode.NOVEL).first().novelTitle,
        )
        assertEquals(
            2,
            ReaderIntelligenceEngine.queryQuotes(edited.quotes, sortMode = QuoteSortMode.CHAPTER).first().chapterIndex,
        )
        assertEquals(
            q1.id,
            ReaderIntelligenceEngine.queryQuotes(edited.quotes, sortMode = QuoteSortMode.OLDEST).first().id,
        )

        // Jackson round-trip persistence check
        val json = DataStore.mapper.writeValueAsString(edited)
        val restored = DataStore.mapper.readValue(json, ReaderIntelligenceSnapshot::class.java)
        assertEquals(edited.quotes.size, restored.quotes.size)

        val deleted = ReaderIntelligenceEngine.deleteQuote(restored, q2!!.id)
        assertEquals(1, deleted.quotes.size)
    }

    @Test
    fun resolvePassagePositionClampsSafely() {
        assertNull(ReaderIntelligenceEngine.resolvePassagePosition(0, 0, totalChapters = 0))
        assertNull(ReaderIntelligenceEngine.resolvePassagePosition(-1, 0, totalChapters = 5))
        assertEquals(4 to 99, ReaderIntelligenceEngine.resolvePassagePosition(10, 500, totalChapters = 5, targetChapterLength = 100))
        assertEquals(2 to 50, ReaderIntelligenceEngine.resolvePassagePosition(2, 50, totalChapters = 5, targetChapterLength = null))
    }

    @Test
    fun searchChapterBlocksFindsCaseInsensitiveUnicodeAndMultipleMatches() {
        val blocks = listOf(
            Triple(3, 0, "The Blade sang through the fog. A cold blade never lies."),
            Triple(3, 60, "Café au lait waited on the wooden table."),
        )
        assertTrue(ReaderIntelligenceEngine.searchChapterBlocks(blocks, "   ").isEmpty())

        val bladeMatches = ReaderIntelligenceEngine.searchChapterBlocks(blocks, "blade")
        assertEquals(2, bladeMatches.size)
        assertEquals(4, bladeMatches[0].charOffsetInChapter)
        assertEquals(39, bladeMatches[1].charOffsetInChapter)

        val unicodeMatches = ReaderIntelligenceEngine.searchChapterBlocks(blocks, "café")
        assertEquals(1, unicodeMatches.size)
        assertEquals(60, unicodeMatches[0].charOffsetInChapter)
    }
}
