package com.lagradost.quicknovel

import org.junit.Assert.assertEquals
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
    fun legacySnapshotWithQuotesDeserializesSafely() {
        val legacyJson = """
            {"bookmarks":[{"id":"bm:1","novelKey":"t:a","novelTitle":"A","chapterIndex":1,"chapterTitle":"Ch 2","charOffset":10,"snippet":"Hello","note":"","createdAtMs":1000}],"quotes":[{"id":"qt:1","text":"Ignored legacy quote"}]}
        """.trimIndent()
        val restored = DataStore.mapper.readValue(legacyJson, ReaderIntelligenceSnapshot::class.java)
        assertEquals(1, restored.bookmarks.size)
        assertEquals("Hello", restored.bookmarks.first().snippet)
    }

    @Test
    fun snippetNearOffsetPicksMatchingParagraph() {
        val blocks = listOf(
            Triple(2, 0, "Opening paragraph far away from the bookmark."),
            Triple(2, 120, "The iron gate creaked open beneath the lantern light."),
        )
        val picked = ReaderIntelligenceEngine.snippetNearOffset(blocks, 2, 130, "Fallback")
        assertTrue(picked.contains("iron gate"))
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
