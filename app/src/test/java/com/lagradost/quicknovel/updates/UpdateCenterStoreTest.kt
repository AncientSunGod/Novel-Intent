package com.lagradost.quicknovel.updates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCenterStoreTest {
    private val sampleUrl = "https://example.com/novel/shadow-slave/"
    private val sampleApi = "NovelFull"
    private val sampleKey = UpdateCenterEngine.novelKey(sampleApi, sampleUrl)

    @Test
    fun followAndRecordCheckDeduplicatesRepeatedIdenticalChecks() {
        var snapshot = UpdateCenterSnapshot()
        snapshot = UpdateCenterEngine.applyFollow(
            snapshot = snapshot,
            url = sampleUrl,
            apiName = sampleApi,
            name = "Shadow Slave",
            chapterCount = 100,
            latestChapter = "Chapter 100",
            nowMs = 1_000L,
        )
        assertEquals(1, snapshot.followed.size)
        assertEquals(0, snapshot.unreadCount)

        // Identical check does not create an entry.
        val unchanged = UpdateCenterEngine.applyRecordCheck(
            snapshot = snapshot,
            novelKey = sampleKey,
            latestChapterCount = 100,
            latestChapterName = "Chapter 100",
            latestChapterUrl = "$sampleUrl/ch-100",
            nowMs = 2_000L,
        )
        assertNull(unchanged.emittedEntry)
        assertEquals(0, unchanged.snapshot.entries.size)

        // New chapters released -> emits 1 entry (+3).
        val firstUpdate = UpdateCenterEngine.applyRecordCheck(
            snapshot = unchanged.snapshot,
            novelKey = sampleKey,
            latestChapterCount = 103,
            latestChapterName = "Chapter 103",
            latestChapterUrl = "$sampleUrl/ch-103",
            nowMs = 3_000L,
        )
        assertNotNull(firstUpdate.emittedEntry)
        assertEquals(3, firstUpdate.emittedEntry?.addedCount)
        assertEquals(1, firstUpdate.snapshot.unreadCount)

        // Repeated check with the exact same new count & latest chapter must NOT duplicate.
        val repeatUpdate = UpdateCenterEngine.applyRecordCheck(
            snapshot = firstUpdate.snapshot,
            novelKey = sampleKey,
            latestChapterCount = 103,
            latestChapterName = "Chapter 103",
            latestChapterUrl = "$sampleUrl/ch-103",
            nowMs = 4_000L,
        )
        assertNull(repeatUpdate.emittedEntry)
        assertEquals(1, repeatUpdate.snapshot.entries.size)

        // Additional chapter while previous entry is still unread coalesces delta cleanly.
        val secondWaveUnread = UpdateCenterEngine.applyRecordCheck(
            snapshot = repeatUpdate.snapshot,
            novelKey = sampleKey,
            latestChapterCount = 105,
            latestChapterName = "Chapter 105",
            latestChapterUrl = "$sampleUrl/ch-105",
            nowMs = 5_000L,
        )
        assertEquals(5, secondWaveUnread.emittedEntry?.addedCount)
        assertEquals(1, secondWaveUnread.snapshot.entries.size)
        assertEquals(1, secondWaveUnread.snapshot.unreadCount)
    }

    @Test
    fun markReadAllowsFreshUpdateEntryOnNextReleaseAndSupportsDismissClear() {
        var snapshot = UpdateCenterEngine.applyFollow(
            snapshot = UpdateCenterSnapshot(),
            url = sampleUrl,
            apiName = sampleApi,
            name = "Lord of the Mysteries",
            chapterCount = 50,
            latestChapter = "Chapter 50",
            nowMs = 1_000L,
        )

        val update1 = UpdateCenterEngine.applyRecordCheck(
            snapshot = snapshot,
            novelKey = sampleKey,
            latestChapterCount = 52,
            latestChapterName = "Chapter 52",
            latestChapterUrl = "$sampleUrl/ch-52",
            nowMs = 2_000L,
        )
        val entry1Id = update1.emittedEntry!!.id
        snapshot = UpdateCenterEngine.applyMarkRead(update1.snapshot, entry1Id)
        assertEquals(0, snapshot.unreadCount)

        // Next release after read creates a separate unread entry while retaining read entry.
        val update2 = UpdateCenterEngine.applyRecordCheck(
            snapshot = snapshot,
            novelKey = sampleKey,
            latestChapterCount = 54,
            latestChapterName = "Chapter 54",
            latestChapterUrl = "$sampleUrl/ch-54",
            nowMs = 3_000L,
        )
        assertEquals(2, update2.snapshot.entries.size)
        assertEquals(1, update2.snapshot.unreadCount)

        // Dismiss unread entry -> unread becomes 0.
        val dismissed = UpdateCenterEngine.applyDismissEntry(
            update2.snapshot,
            update2.emittedEntry!!.id,
        )
        assertEquals(0, dismissed.unreadCount)

        // Clear read & dismissed -> list is clean.
        val cleared = UpdateCenterEngine.applyClearReadEntries(dismissed)
        assertTrue(cleared.entries.isEmpty())
    }

    @Test
    fun unfollowTracksOptOutAndMuteErrorDoesNotEmitEntry() {
        var snapshot = UpdateCenterEngine.applyFollow(
            snapshot = UpdateCenterSnapshot(),
            url = sampleUrl,
            apiName = sampleApi,
            name = "Reverend Insanity",
            chapterCount = 10,
            latestChapter = "Chapter 10",
        )
        val muted = UpdateCenterEngine.applySetMuted(snapshot, sampleKey, muted = true)
        assertTrue(muted.followed.first().isMuted)

        val errored = UpdateCenterEngine.applyRecordCheck(
            snapshot = muted,
            novelKey = sampleKey,
            latestChapterCount = 0,
            latestChapterName = null,
            latestChapterUrl = null,
            error = "HTTP 503",
        )
        assertNull(errored.emittedEntry)
        assertEquals("HTTP 503", errored.snapshot.followed.first().lastError)

        snapshot = UpdateCenterEngine.applyUnfollow(errored.snapshot, sampleKey)
        assertTrue(snapshot.followed.isEmpty())
        assertTrue(sampleKey in snapshot.optOutKeys)
    }

    @Test
    fun fingerprintDiffHandlesReorderDuplicatesRenameAndMissingChapters() {
        var snapshot = UpdateCenterEngine.applyFollow(
            snapshot = UpdateCenterSnapshot(),
            url = sampleUrl,
            apiName = sampleApi,
            name = "Chronicle",
            chapterCount = 0,
            nowMs = 1_000L,
        )

        val initialChapters = listOf(
            ChapterSnapshotItem("$sampleUrl/ch-1/", "Chapter 1: Dawn"),
            ChapterSnapshotItem("$sampleUrl/ch-2", "Chapter 2: Dusk"),
            ChapterSnapshotItem("$sampleUrl/ch-2?ref=home#top", "Chapter 2: Dusk"), // duplicate URL
        )
        val baseline = UpdateCenterEngine.applyRecordCheck(
            snapshot = snapshot,
            novelKey = sampleKey,
            latestChapterCount = initialChapters.size,
            latestChapterName = "Chapter 2: Dusk",
            latestChapterUrl = "$sampleUrl/ch-2",
            nowMs = 2_000L,
            chapterItems = initialChapters,
        )
        assertNull(baseline.emittedEntry)
        val tracked1 = baseline.snapshot.followed.first()
        assertEquals(2, tracked1.lastKnownChapterCount)
        assertEquals(1, tracked1.duplicateChapterCount)
        assertEquals(2_000L, tracked1.lastSuccessfulCheckAtMs)

        // Pure reorder with URL query variations must NOT emit a false new chapter entry.
        val reordered = listOf(
            ChapterSnapshotItem("$sampleUrl/ch-2?utm=x", "Chapter 2: Dusk"),
            ChapterSnapshotItem("$sampleUrl/ch-1", "Chapter 1: Dawn"),
        )
        val reorderResult = UpdateCenterEngine.applyRecordCheck(
            snapshot = baseline.snapshot,
            novelKey = sampleKey,
            latestChapterCount = reordered.size,
            latestChapterName = "Chapter 1: Dawn",
            latestChapterUrl = "$sampleUrl/ch-1",
            nowMs = 3_000L,
            chapterItems = reordered,
        )
        assertNull(reorderResult.emittedEntry)
        assertEquals(3_000L, reorderResult.snapshot.followed.first().lastSuccessfulCheckAtMs)

        // Title change + missing chapter 1 + genuinely new chapter 3.
        val changed = listOf(
            ChapterSnapshotItem("$sampleUrl/ch-2", "Chapter 2: Dusk (Edited)"),
            ChapterSnapshotItem("$sampleUrl/ch-3", "Chapter 3: Night"),
        )
        val changedResult = UpdateCenterEngine.applyRecordCheck(
            snapshot = reorderResult.snapshot,
            novelKey = sampleKey,
            latestChapterCount = changed.size,
            latestChapterName = "Chapter 3: Night",
            latestChapterUrl = "$sampleUrl/ch-3",
            nowMs = 4_000L,
            chapterItems = changed,
        )
        assertNotNull(changedResult.emittedEntry)
        val trackedAfter = changedResult.snapshot.followed.first()
        assertEquals(1, trackedAfter.changedTitleCount)
        assertEquals(1, trackedAfter.missingChapterCount)

        // Failed check must preserve lastSuccessfulCheckAtMs.
        val failedAfter = UpdateCenterEngine.applyRecordCheck(
            snapshot = changedResult.snapshot,
            novelKey = sampleKey,
            latestChapterCount = 0,
            latestChapterName = null,
            latestChapterUrl = null,
            nowMs = 5_000L,
            error = "Timeout",
        )
        assertEquals(4_000L, failedAfter.snapshot.followed.first().lastSuccessfulCheckAtMs)
        assertEquals(5_000L, failedAfter.snapshot.followed.first().lastCheckedAtMs)
        assertEquals("Timeout", failedAfter.snapshot.followed.first().lastError)
    }
}
