package com.lagradost.quicknovel.util

import com.lagradost.quicknovel.AdvancedTtsSnapshot
import com.lagradost.quicknovel.AdvancedTtsTextProcessor
import com.lagradost.quicknovel.DOWNLOAD_EPUB_LAST_ACCESS
import com.lagradost.quicknovel.DOWNLOAD_EPUB_SIZE
import com.lagradost.quicknovel.DOWNLOAD_FOLDER
import com.lagradost.quicknovel.DOWNLOAD_POSTER
import com.lagradost.quicknovel.DOWNLOAD_SETTINGS
import com.lagradost.quicknovel.DOWNLOAD_SIZE
import com.lagradost.quicknovel.DOWNLOAD_TOTAL
import com.lagradost.quicknovel.DataStore.mapper
import com.lagradost.quicknovel.EPUB_BITSET_POSITION
import com.lagradost.quicknovel.EPUB_CURRENT_ML
import com.lagradost.quicknovel.EPUB_CURRENT_POSITION
import com.lagradost.quicknovel.EPUB_CURRENT_POSITION_SCROLL_CHAR
import com.lagradost.quicknovel.EPUB_EXACT_RESUME
import com.lagradost.quicknovel.HISTORY_FOLDER
import com.lagradost.quicknovel.LIBRARY_CUSTOM_CATEGORIES
import com.lagradost.quicknovel.LIBRARY_NEONEXUS_PACKS
import com.lagradost.quicknovel.PerNovelTtsPrefs
import com.lagradost.quicknovel.RESULT_BOOKMARK
import com.lagradost.quicknovel.ui.common.ImmutableDownloadState
import com.lagradost.quicknovel.ReaderBookmark
import com.lagradost.quicknovel.ReaderIntelligenceEngine
import com.lagradost.quicknovel.ReaderIntelligenceSnapshot
import com.lagradost.quicknovel.SentenceResumePoint
import com.lagradost.quicknovel.TOTAL_READING_TIME_MS
import com.lagradost.quicknovel.ui.ReadType
import com.lagradost.quicknovel.ui.download.CategoryPackNovel
import com.lagradost.quicknovel.ui.download.CategoryPackReadingProgress
import com.lagradost.quicknovel.ui.download.LibraryCategory
import com.lagradost.quicknovel.ui.download.LibraryCategoryStoreHelper
import com.lagradost.quicknovel.ui.download.NeoNexusPack
import com.lagradost.quicknovel.ui.download.NeoNexusPackEngine
import com.lagradost.quicknovel.updates.ChapterUpdateEntry
import com.lagradost.quicknovel.updates.FollowedNovel
import com.lagradost.quicknovel.updates.UpdateCenterEngine
import com.lagradost.quicknovel.updates.UpdateCenterSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.BitSet

class BackupRestoreMergeTest {
    @Test
    fun partialScopeClassifiesBookmarksProgressHistoryAndSettingsAccurately() {
        val bookmarksOnly = BackupUtils.BackupScope(
            includeBookmarks = true,
            includeSettings = false,
            includeProgress = false,
        )
        assertTrue(BackupUtils.shouldIncludeDatastoreKey("$RESULT_BOOKMARK/123", bookmarksOnly))
        assertTrue(BackupUtils.shouldIncludeDatastoreKey("$DOWNLOAD_FOLDER/123", bookmarksOnly))
        assertTrue(BackupUtils.shouldIncludeDatastoreKey("$DOWNLOAD_POSTER/123", bookmarksOnly))
        assertTrue(BackupUtils.shouldIncludeDatastoreKey("$DOWNLOAD_SETTINGS/$LIBRARY_NEONEXUS_PACKS", bookmarksOnly))
        assertFalse(BackupUtils.shouldIncludeDatastoreKey("$HISTORY_FOLDER/123", bookmarksOnly))
        assertFalse(BackupUtils.shouldIncludeDatastoreKey("$DOWNLOAD_EPUB_LAST_ACCESS/123", bookmarksOnly))
        assertFalse(BackupUtils.shouldIncludeDatastoreKey(EPUB_EXACT_RESUME, bookmarksOnly))

        val progressOnly = BackupUtils.BackupScope(
            includeBookmarks = false,
            includeSettings = false,
            includeProgress = true,
        )
        assertTrue(BackupUtils.shouldIncludeDatastoreKey("$HISTORY_FOLDER/123", progressOnly))
        assertTrue(BackupUtils.shouldIncludeDatastoreKey("$EPUB_BITSET_POSITION/123", progressOnly))
        assertTrue(BackupUtils.shouldIncludeDatastoreKey("$EPUB_CURRENT_POSITION/Novel", progressOnly))
        assertTrue(BackupUtils.shouldIncludeDatastoreKey("$EPUB_CURRENT_POSITION_SCROLL_CHAR/Novel", progressOnly))
        assertTrue(BackupUtils.shouldIncludeDatastoreKey("$DOWNLOAD_EPUB_LAST_ACCESS/123", progressOnly))
        assertTrue(BackupUtils.shouldIncludeDatastoreKey("$EPUB_CURRENT_ML/Novel", progressOnly))
        assertTrue(BackupUtils.shouldIncludeDatastoreKey(TOTAL_READING_TIME_MS, progressOnly))
        assertFalse(BackupUtils.shouldIncludeDatastoreKey("$RESULT_BOOKMARK/123", progressOnly))
        assertFalse(BackupUtils.shouldIncludeDatastoreKey(EPUB_EXACT_RESUME, progressOnly))

        // Sensitive credentials never leak into backups regardless of scope
        val fullScope = BackupUtils.BackupScope(true, true, true)
        assertFalse(BackupUtils.shouldIncludeDatastoreKey("tg_bot_token", fullScope))
        assertFalse(BackupUtils.shouldIncludeDatastoreKey("api_key_custom", fullScope))
        assertTrue(BackupUtils.isTransientUiSettingKey("download_current_tab"))
        assertFalse(BackupUtils.isTransientUiSettingKey("theme_key"))
    }

    @Test
    fun mergeBitSetJsonValuesUnionsReadChaptersWithoutDataLoss() {
        val local = BitSet().apply {
            set(0)
            set(1)
            set(2)
            set(60)
        }
        val backup = BitSet().apply {
            for (i in 0..59) set(i)
            set(101)
        }
        val mergedJson = BackupUtils.mergeBitSetJsonValues(
            existingJson = mapper.writeValueAsString(local.toByteArray()),
            incomingJson = mapper.writeValueAsString(backup.toByteArray()),
        )
        assertNotNull(mergedJson)
        val decoded = BitSet.valueOf(mapper.readValue(mergedJson, ByteArray::class.java))
        assertTrue(decoded.get(0))
        assertTrue(decoded.get(45))
        assertTrue(decoded.get(60))
        assertTrue(decoded.get(101))
        assertEquals(62, decoded.cardinality())
    }

    @Test
    fun neoNexusPackMergeAndLiveSyncPreserveReadDataAcrossFiles() {
        val entryOlder = CategoryPackNovel(
            id = 500,
            source = "https://example.com/ascend",
            name = "Ascension",
            apiName = "NovelBin",
            totalChapters = 200,
            lastChaptersRead = 10,
            readChapters = (0..9).toList(),
            readChaptersCount = 10,
            lastReadAtMs = 1_000L,
        )
        val entryLive = NeoNexusPackEngine.syncEntryWithProgress(
            entry = entryOlder,
            progress = CategoryPackReadingProgress(
                lastChaptersRead = 61,
                currentPosition = 60,
                currentChapterTitle = "Chapter 61",
                currentScroll = 14,
                currentScrollChar = 512,
                readChapters = (0..60).toList(),
                isRead = false,
                lastAccessMs = 5_000L,
                lastReadAtMs = 5_000L,
            ),
            liveReadType = ReadType.READING.prefValue,
            liveTotalChapters = 250,
        )
        assertEquals(61, entryLive.lastChaptersRead)
        assertEquals(60, entryLive.currentPosition)
        assertEquals(512, entryLive.currentScrollChar)
        assertEquals(61, entryLive.readChaptersCount)
        assertEquals(250, entryLive.totalChapters)

        val localPacks = listOf(
            NeoNexusPack(id = "p1", name = "Cultivation", novels = listOf(entryOlder))
        )
        val incomingPacks = listOf(
            NeoNexusPack(id = "p1", name = "Cultivation", novels = listOf(entryLive)),
            NeoNexusPack(
                id = "p2",
                name = "Sci-Fi",
                novels = listOf(
                    CategoryPackNovel(
                        id = 600,
                        source = "https://example.com/stars",
                        name = "Star Forge",
                        apiName = "LibRead",
                        lastChaptersRead = 30,
                        readChaptersCount = 30,
                    )
                ),
            ),
        )
        val mergedPacks = NeoNexusPackEngine.mergePackSnapshots(localPacks, incomingPacks)
        assertEquals(2, mergedPacks.size)
        val syncedNovels = mergedPacks.first { it.name == "Cultivation" }.novels
        assertEquals(1, syncedNovels.size)
        assertEquals(61, syncedNovels.single().lastChaptersRead)
        assertEquals(61, syncedNovels.single().readChaptersCount)
        assertEquals(512, syncedNovels.single().currentScrollChar)

        val summary = BackupUtils.summarize(
            BackupUtils.BackupFile(
                datastore = BackupUtils.BackupVars(
                    _String = mapOf(
                        "$RESULT_BOOKMARK/500" to "{}",
                        "$DOWNLOAD_SETTINGS/$LIBRARY_NEONEXUS_PACKS" to NeoNexusPackEngine.encodeSnapshot(mergedPacks),
                    )
                ),
                schemaVersion = 3,
            )
        )
        assertEquals(1, summary.bookmarkCount)
        assertEquals(2, summary.collectionPackCount)
        assertEquals(2, summary.collectionNovelCount)
    }

    @Test
    fun auxiliaryStoreSnapshotMergesKeepLatestProgressAndBookmarks() {
        val mergedTts = AdvancedTtsTextProcessor.mergeSnapshots(
            existing = AdvancedTtsSnapshot(
                novelPrefs = mapOf("ascension" to PerNovelTtsPrefs(speed = 1.5f)),
                resumePoints = mapOf(
                    "ascension" to SentenceResumePoint(chapterIndex = 50, startChar = 100, savedAtMs = 1_000L),
                ),
            ),
            incoming = AdvancedTtsSnapshot(
                novelPrefs = mapOf("star forge" to PerNovelTtsPrefs(speed = 2.0f)),
                resumePoints = mapOf(
                    "ascension" to SentenceResumePoint(chapterIndex = 60, startChar = 400, savedAtMs = 2_000L),
                    "star forge" to SentenceResumePoint(chapterIndex = 12, startChar = 90, savedAtMs = 1_500L),
                ),
            ),
        )
        assertEquals(2, mergedTts.novelPrefs.size)
        assertEquals(60, mergedTts.resumePoints["ascension"]?.chapterIndex)
        assertEquals(400, mergedTts.resumePoints["ascension"]?.startChar)
        assertEquals(12, mergedTts.resumePoints["star forge"]?.chapterIndex)

        val mergedIntel = ReaderIntelligenceEngine.mergeSnapshots(
            existing = ReaderIntelligenceSnapshot(
                bookmarks = listOf(ReaderBookmark(id = "bm1", novelTitle = "A", chapterIndex = 10, createdAtMs = 100L))
            ),
            incoming = ReaderIntelligenceSnapshot(
                bookmarks = listOf(
                    ReaderBookmark(id = "bm1", novelTitle = "A", chapterIndex = 10, note = "Climax", createdAtMs = 200L),
                    ReaderBookmark(id = "bm2", novelTitle = "B", chapterIndex = 5, createdAtMs = 150L),
                )
            ),
        )
        assertEquals(2, mergedIntel.bookmarks.size)
        assertEquals("Climax", mergedIntel.bookmarks.first { it.id == "bm1" }.note)

        val mergedUpdates = UpdateCenterEngine.mergeSnapshots(
            existing = UpdateCenterSnapshot(
                followed = listOf(FollowedNovel(key = "Api|u1", name = "A", lastKnownChapterCount = 50)),
                entries = listOf(ChapterUpdateEntry(id = "e1", novelKey = "Api|u1", detectedAtMs = 100L, isRead = false)),
            ),
            incoming = UpdateCenterSnapshot(
                followed = listOf(FollowedNovel(key = "Api|u1", name = "A", lastKnownChapterCount = 65)),
                entries = listOf(ChapterUpdateEntry(id = "e1", novelKey = "Api|u1", detectedAtMs = 200L, isRead = true)),
            ),
        )
        assertEquals(65, mergedUpdates.followed.single().lastKnownChapterCount)
        assertTrue(mergedUpdates.entries.single().isRead)
    }

    @Test
    fun summarizeAndDecodeJsonStringHandleJacksonEncodedDataStoreStrings() {
        val rawPacksJson = NeoNexusPackEngine.encodeSnapshot(
            listOf(
                NeoNexusPack(
                    id = "pack-1",
                    name = "Favorites",
                    novels = listOf(
                        CategoryPackNovel(
                            id = 777,
                            source = "https://example.com/villain",
                            name = "The Villain Is Destined to Die",
                            apiName = "NovelBin",
                            totalChapters = 352,
                        )
                    ),
                )
            )
        )
        val rawCatsJson = LibraryCategoryStoreHelper.serializeCustomCategories(
            listOf(LibraryCategory(id = 100, name = "Top Picks", isSystem = false))
        )

        // DataStore.setKey<String> writes Jackson-encoded JSON strings into SharedPreferences.
        val storedPacksPref = mapper.writeValueAsString(rawPacksJson)
        val storedCatsPref = mapper.writeValueAsString(rawCatsJson)

        assertEquals(rawPacksJson, BackupUtils.decodeJsonString(storedPacksPref))
        assertEquals(rawCatsJson, BackupUtils.decodeJsonString(storedCatsPref))
        assertEquals(storedPacksJsonSafe(storedPacksPref), BackupUtils.encodeDataStoreString(rawPacksJson))
        assertEquals(storedPacksJsonSafe(storedPacksPref), BackupUtils.encodeDataStoreString(storedPacksPref))

        val summary = BackupUtils.summarize(
            BackupUtils.BackupFile(
                datastore = BackupUtils.BackupVars(
                    _String = mapOf(
                        "$DOWNLOAD_FOLDER/777" to mapper.writeValueAsString("NovelBin/villain"),
                        "$DOWNLOAD_SETTINGS/$LIBRARY_CUSTOM_CATEGORIES" to storedCatsPref,
                        "$DOWNLOAD_SETTINGS/$LIBRARY_NEONEXUS_PACKS" to storedPacksPref,
                    )
                ),
                schemaVersion = 4,
            )
        )

        assertEquals(1, summary.downloadCount)
        assertEquals(1, summary.customCategoryCount)
        assertEquals(1, summary.collectionPackCount)
        assertEquals(1, summary.collectionNovelCount)
    }

    @Test
    fun downloadCountsAndExtensionMetadataSurviveBackupHelpers() {
        assertTrue(BackupUtils.isMaxMergeIntKey("$DOWNLOAD_SIZE/123"))
        assertTrue(BackupUtils.isMaxMergeIntKey("$DOWNLOAD_TOTAL/123"))
        assertTrue(BackupUtils.isMaxMergeIntKey("$DOWNLOAD_EPUB_SIZE/123"))
        assertFalse(BackupUtils.isMaxMergeIntKey("$DOWNLOAD_FOLDER/123"))

        assertEquals(
            "novelbin-en",
            BackupUtils.resolveExtensionBackupId("  novelbin-en ", "{}"),
        )
        assertEquals(
            "recovered-id",
            BackupUtils.resolveExtensionBackupId("", """{"id":"recovered-id","name":"Test"}"""),
        )

        val metaOnlyState = ImmutableDownloadState(
            downloadOffset = 0,
            downloadedChapters = BitSet(),
            savedDownloadedCount = 148,
        )
        assertTrue(metaOnlyState.isDownloadMetadataOnly)
        assertEquals(148, metaOnlyState.displayDownloadedCount)

        val diskState = ImmutableDownloadState(
            downloadOffset = 0,
            downloadedChapters = BitSet().apply { set(0); set(1); set(2) },
            savedDownloadedCount = 148,
        )
        assertFalse(diskState.isDownloadMetadataOnly)
        assertEquals(3, diskState.displayDownloadedCount)

        val summary = BackupUtils.summarize(
            BackupUtils.BackupFile(
                extensions = BackupUtils.BackupExtensionsSnapshot(
                    repositories = listOf("https://raw.githubusercontent.com/LNReader/lnreader-plugins/plugins/v3.0.0/.dist/plugins.min.json"),
                    installed = listOf(
                        BackupUtils.BackupInstalledExtension(
                            id = "novelbin-en",
                            manifestJson = """{"id":"novelbin-en","name":"NovelBin"}""",
                            bundleJs = "exports.default = {};",
                        )
                    ),
                ),
                schemaVersion = 4,
            )
        )
        assertEquals(1, summary.extensionCount)
        assertEquals(1, summary.extensionRepoCount)
    }

    private fun storedPacksJsonSafe(encoded: String): String = encoded
}
