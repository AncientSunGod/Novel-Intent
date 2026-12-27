package com.lagradost.quicknovel

import com.lagradost.quicknovel.ui.download.CategoryPack
import com.lagradost.quicknovel.ui.download.CategoryPackNovel
import com.lagradost.quicknovel.ui.download.LibraryCategoryDefaults
import com.lagradost.quicknovel.ui.download.LibraryCategoryStoreHelper
import com.lagradost.quicknovel.ui.download.NeoNexusPackEngine
import com.lagradost.quicknovel.util.MigrationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NeoNexusPackStoreTest {
    private val sampleNovels = listOf(
        CategoryPackNovel(
            id = 101,
            source = "https://example.com/villain-clan",
            name = "Turns Out, I'm In A Villain Clan!",
            apiName = "Novel Arrow",
            poster = "https://example.com/cover1.jpg",
        ),
        CategoryPackNovel(
            id = 102,
            source = "https://example.com/ling-tian",
            name = "Ling Tian Sword God",
            apiName = "Novel Hall",
            poster = "https://example.com/cover2.jpg",
        ),
        // Duplicate URL + apiName should be removed
        CategoryPackNovel(
            id = 103,
            source = "https://example.com/ling-tian",
            name = "Ling Tian Sword God",
            apiName = "novel hall",
            poster = "https://example.com/cover2-dup.jpg",
        ),
    )

    @Test
    fun roundTripEncodeDecodePreservesMetadataAndDeduplicates() {
        val categoryPack = CategoryPack(
            categoryName = "xianxia",
            exportedAt = 1_763_856_000_000L,
            novels = sampleNovels,
        )
        val created = NeoNexusPackEngine.fromCategoryPack(
            pack = categoryPack,
            author = "Me",
            isImported = false,
            nowMs = 1_763_856_000_000L,
            id = "pack-1",
        )
        assertEquals(2, created.novels.size)
        assertEquals(2, NeoNexusPackEngine.activeNovelCount(created))

        val encoded = NeoNexusPackEngine.encodePack(created)
        val decoded = NeoNexusPackEngine.decodePack(encoded, nowMs = 1_763_942_400_000L, markImported = true)
        assertEquals("xianxia", decoded.name)
        assertEquals("xianxia", decoded.categoryName)
        assertEquals("Me", decoded.author)
        assertTrue(decoded.isImported)
        assertEquals(2, decoded.novels.size)
    }

    @Test
    fun decodeAcceptsLegacyCategoryPackJson() {
        val legacyJson = """
            {
              "app": "Novel Intent",
              "schemaVersion": 1,
              "categoryName": "Favorites",
              "exportedAt": 1763856000000,
              "novels": [
                {
                  "id": 7,
                  "source": "https://example.com/book",
                  "name": "Legacy Novel",
                  "apiName": "Novel Arrow"
                }
              ]
            }
        """.trimIndent()

        val decoded = NeoNexusPackEngine.decodePack(legacyJson, nowMs = 1_763_942_400_000L)
        assertEquals("Favorites", decoded.name)
        assertEquals(1, decoded.novels.size)
        assertTrue(decoded.isImported)
    }

    @Test
    fun lockProtectsRenameRemoveAndDelete() {
        val pack = NeoNexusPackEngine.fromCategoryPack(
            pack = CategoryPack(categoryName = "xianxia", novels = sampleNovels),
            id = "locked-1",
        )
        val lockedList = NeoNexusPackEngine.toggleLock(listOf(pack), "locked-1")
        assertTrue(lockedList.first().isLocked)

        assertEquals("xianxia", NeoNexusPackEngine.renamePack(lockedList, "locked-1", "Other").first().name)
        assertEquals(2, NeoNexusPackEngine.removeNovelFromPack(lockedList, "locked-1", 101).first().novels.size)
        assertEquals(1, NeoNexusPackEngine.deletePack(lockedList, "locked-1").size)

        val unlockedList = NeoNexusPackEngine.toggleLock(lockedList, "locked-1")
        assertFalse(unlockedList.first().isLocked)
        assertEquals("Daoist Picks", NeoNexusPackEngine.renamePack(unlockedList, "locked-1", "Daoist Picks").first().name)
        assertEquals(1, NeoNexusPackEngine.removeNovelFromPack(unlockedList, "locked-1", 101).first().novels.size)
        assertTrue(NeoNexusPackEngine.deletePack(unlockedList, "locked-1").isEmpty())
    }

    @Test
    fun readingProgressRoundTripAndUnionMergePreserveChapter45() {
        val progressedNovel = CategoryPackNovel(
            id = 450,
            source = "https://example.com/xyz",
            name = "XYZ Novel",
            apiName = "Novel Arrow",
            totalChapters = 100,
            lastChaptersRead = 45,
            currentPosition = 44,
            currentChapterTitle = "Chapter 45: Tribulation",
            currentScroll = 320,
            currentScrollChar = 1840,
            readChapters = (0..44).toList(),
            readChaptersCount = 45,
            isRead = false,
            lastAccessMs = 1_763_900_000_000L,
            lastReadAtMs = 1_763_900_000_500L,
        )
        val encoded = com.lagradost.quicknovel.ui.download.CategoryPackHelper.encodePack(
            CategoryPack(categoryName = "Reading", novels = listOf(progressedNovel))
        )
        val decoded = com.lagradost.quicknovel.ui.download.CategoryPackHelper.decodePack(encoded)
        val restored = decoded.novels.single()
        assertEquals(45, restored.lastChaptersRead)
        assertEquals(44, restored.currentPosition)
        assertEquals("Chapter 45: Tribulation", restored.currentChapterTitle)
        assertEquals(320, restored.currentScroll)
        assertEquals(1840, restored.currentScrollChar)
        assertEquals((0..44).toList(), restored.readChapters)

        val merged = com.lagradost.quicknovel.ui.download.CategoryPackHelper.mergeReadIndices(
            existingIndices = listOf(0, 1, 2, 50),
            incomingIndices = restored.readChapters,
            fallbackLastChaptersRead = restored.lastChaptersRead,
        )
        assertTrue(merged.contains(44))
        assertTrue(merged.contains(50))
        assertEquals(46, merged.size)

        // Fallback when legacy JSON only has lastChaptersRead without explicit readChapters list
        val fallbackMerged = com.lagradost.quicknovel.ui.download.CategoryPackHelper.mergeReadIndices(
            existingIndices = emptyList(),
            incomingIndices = null,
            fallbackLastChaptersRead = 45,
        )
        assertEquals(45, fallbackMerged.size)
        assertEquals(44, fallbackMerged.last())

        // Column clamping stays strictly within 2..4
        assertEquals(2, NeoNexusPackEngine.clampColumns(1))
        assertEquals(2, NeoNexusPackEngine.clampColumns(2))
        assertEquals(3, NeoNexusPackEngine.clampColumns(3))
        assertEquals(4, NeoNexusPackEngine.clampColumns(4))
        assertEquals(4, NeoNexusPackEngine.clampColumns(6))

        assertTrue(
            com.lagradost.quicknovel.ui.download.CategoryPackHelper.resolveIsRead(
                readType = com.lagradost.quicknovel.ui.ReadType.COMPLETED.prefValue,
                lastChaptersRead = 10,
                totalChapters = 100,
                readChaptersCount = 10,
            )
        )
    }

    @Test
    fun tabNameNormalizationTrimsFallsBackAndClamps() {
        assertEquals("Collections", NeoNexusPackEngine.normalizeTabName(""))
        assertEquals("Collections", NeoNexusPackEngine.normalizeTabName("   "))
        assertEquals("My Shelf", NeoNexusPackEngine.normalizeTabName("  My Shelf  "))
        val oversized = "A".repeat(60)
        assertEquals(36, NeoNexusPackEngine.normalizeTabName(oversized).length)
    }

    @Test
    fun applyMigrationUpdatesMatchingNovelsAndRespectsLocks() {
        val unlockedPack = NeoNexusPackEngine.fromCategoryPack(
            pack = CategoryPack(
                categoryName = "Unlocked",
                novels = listOf(
                    CategoryPackNovel(
                        id = 101,
                        source = "https://old.example/villain-clan/",
                        name = "Turns Out, I'm In A Villain Clan!",
                        apiName = "Novel Arrow",
                        poster = "https://old.example/cover1.jpg",
                        lastChaptersRead = 12,
                        readChaptersCount = 12,
                    ),
                ),
            ),
            id = "pack-unlocked",
        )
        val lockedPack = NeoNexusPackEngine.fromCategoryPack(
            pack = CategoryPack(
                categoryName = "Locked",
                novels = listOf(
                    CategoryPackNovel(
                        id = 101,
                        source = "https://old.example/villain-clan/",
                        name = "Turns Out, I'm In A Villain Clan!",
                        apiName = "Novel Arrow",
                    ),
                ),
            ),
            id = "pack-locked",
        ).copy(isLocked = true)

        val migrated = NeoNexusPackEngine.applyMigrationToPacks(
            packs = listOf(unlockedPack, lockedPack),
            sourceId = 101,
            sourceUrl = "https://old.example/villain-clan",
            sourceApiName = "Novel Arrow",
            migration = MigrationResult(
                newId = 999,
                newApiName = "NovelBin",
                newUrl = "https://new.example/villain-clan",
                newName = "Turns Out, I'm In A Villain Clan!",
                totalChapters = 250,
                matchedChapterIndex = null,
                removedOldEntry = true,
            ),
            newPoster = "https://new.example/cover1.jpg",
            targetPackId = null,
        )

        val updatedUnlocked = migrated.first { it.id == "pack-unlocked" }.novels.single()
        assertEquals("https://new.example/villain-clan", updatedUnlocked.source)
        assertEquals("NovelBin", updatedUnlocked.apiName)
        assertEquals(999, updatedUnlocked.id)
        assertEquals("https://new.example/cover1.jpg", updatedUnlocked.poster)
        assertEquals(250, updatedUnlocked.totalChapters)
        assertEquals(12, updatedUnlocked.lastChaptersRead)

        // Locked pack untouched when targetPackId is not targeting it specifically
        val stillLocked = migrated.first { it.id == "pack-locked" }.novels.single()
        assertEquals("https://old.example/villain-clan/", stillLocked.source)
        assertEquals("Novel Arrow", stillLocked.apiName)
    }

    @Test
    fun addMoveAndUnlockDeletePackRespectLocksAndDeduplicate() {
        val packA = NeoNexusPackEngine.fromCategoryPack(
            pack = CategoryPack(categoryName = "Shelf A", novels = listOf(sampleNovels[0])),
            id = "pack-a",
        )
        val packB = NeoNexusPackEngine.fromCategoryPack(
            pack = CategoryPack(categoryName = "Shelf B", novels = listOf(sampleNovels[1])),
            id = "pack-b",
        )

        val added = NeoNexusPackEngine.addNovelsToPack(
            packs = listOf(packA, packB),
            packId = "pack-a",
            entries = listOf(sampleNovels[0], sampleNovels[2]),
        )
        assertEquals(2, added.first { it.id == "pack-a" }.novels.size)

        val moved = NeoNexusPackEngine.moveNovelsBetweenPacks(
            packs = added,
            fromPackId = "pack-a",
            toPackId = "pack-b",
            novelIds = setOf(101),
        )
        assertEquals(listOf(103), moved.first { it.id == "pack-a" }.novels.map { it.id })
        assertTrue(101 in moved.first { it.id == "pack-b" }.novels.map { it.id })

        val locked = NeoNexusPackEngine.toggleLock(moved, "pack-a")
        val blockedMove = NeoNexusPackEngine.moveNovelsBetweenPacks(
            packs = locked,
            fromPackId = "pack-a",
            toPackId = "pack-b",
            novelIds = setOf(103),
        )
        assertEquals(listOf(103), blockedMove.first { it.id == "pack-a" }.novels.map { it.id })

        val forceDeleted = NeoNexusPackEngine.unlockAndDeletePack(blockedMove, "pack-a")
        assertEquals(listOf("pack-b"), forceDeleted.map { it.id })
    }

    @Test
    fun deduplicateExclusiveCustomCategoriesRemovesMatchingCollectionDuplicatesOnly() {
        val pack = NeoNexusPackEngine.fromCategoryPack(
            pack = CategoryPack(categoryName = "xianxia", novels = sampleNovels),
            id = "pack-xianxia",
        )
        var categories = LibraryCategoryDefaults.allSystemCategories
        categories = LibraryCategoryStoreHelper.addCategory(categories, "xianxia")
        categories = LibraryCategoryStoreHelper.addCategory(categories, "LitRPG")
        val custom = categories.filter { !it.isSystem }
        val xianxiaId = custom[0].id
        val litId = custom[1].id

        var assignments = LibraryCategoryStoreHelper.setNovelCategoryMembership(
            assignments = emptyMap(),
            novelIds = listOf(101, 102),
            categoryId = xianxiaId,
            assigned = true,
        )
        assignments = LibraryCategoryStoreHelper.setNovelCategoryMembership(
            assignments = assignments,
            novelIds = listOf(999),
            categoryId = litId,
            assigned = true,
        )

        val (dedupedCats, dedupedAssign) = NeoNexusPackEngine.deduplicateExclusiveCustomCategories(
            categories = categories,
            assignments = assignments,
            packs = listOf(pack),
        )
        assertFalse(dedupedCats.any { it.id == xianxiaId })
        assertTrue(dedupedCats.any { it.id == litId })
        assertFalse(dedupedAssign.containsKey(xianxiaId))
        assertEquals(setOf(999), dedupedAssign[litId])
    }
}
