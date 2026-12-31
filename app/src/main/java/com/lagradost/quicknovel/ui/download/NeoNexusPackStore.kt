package com.lagradost.quicknovel.ui.download

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty
import com.lagradost.quicknovel.DOWNLOAD_SETTINGS
import com.lagradost.quicknovel.DataStore.getKey
import com.lagradost.quicknovel.DataStore.mapper
import com.lagradost.quicknovel.DataStore.setKey
import com.lagradost.quicknovel.DataStore.setKeySync
import com.lagradost.quicknovel.LIBRARY_COLLECTIONS_TAB_NAME
import com.lagradost.quicknovel.LIBRARY_NEONEXUS_COLUMNS
import com.lagradost.quicknovel.LIBRARY_NEONEXUS_PACKS
import com.lagradost.quicknovel.RESULT_BOOKMARK
import com.lagradost.quicknovel.RESULT_BOOKMARK_STATE
import com.lagradost.quicknovel.ui.ReadType
import com.lagradost.quicknovel.ui.common.ImmutableSearchResponse
import com.lagradost.quicknovel.util.MigrationResult
import com.lagradost.quicknovel.util.ResultCached
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Portable NeoNexus shelf pack model.
 * Shares [CategoryPackNovel] entries with [CategoryPack] so `.neonexus.json` and
 * legacy `.json` category pack files are 100% mutually compatible.
 */
@Immutable
@JsonIgnoreProperties(ignoreUnknown = true)
data class NeoNexusPack(
    @JsonProperty("id") val id: String = "",
    @JsonProperty("app") val app: String = "Novel Intent",
    @JsonProperty("format") val format: String = "neonexus",
    @JsonProperty("schemaVersion") val schemaVersion: Int = 1,
    @JsonProperty("name") val name: String = "",
    @JsonProperty("categoryName") val categoryName: String = "",
    @JsonProperty("author") val author: String = "Me",
    @JsonProperty("createdAtMs") val createdAtMs: Long = 0L,
    @JsonProperty("importedAtMs") val importedAtMs: Long = 0L,
    @JsonProperty("isImported") val isImported: Boolean = false,
    @JsonProperty("isLocked") val isLocked: Boolean = false,
    @JsonProperty("novels") val novels: List<CategoryPackNovel> = emptyList(),
)

@JsonIgnoreProperties(ignoreUnknown = true)
data class NeoNexusSnapshot(
    @JsonProperty("schemaVersion") val schemaVersion: Int = 1,
    @JsonProperty("packs") val packs: List<NeoNexusPack> = emptyList(),
)

/**
 * Pure JVM helper for creating, encoding, decoding, and mutating NeoNexus packs.
 */
object NeoNexusPackEngine {
    const val MAX_PACK_NAME_LENGTH = 40
    const val MAX_TAB_NAME_LENGTH = 36
    const val DEFAULT_TAB_NAME = "Collections"
    const val MAX_IMPORT_BYTES = 15L * 1024L * 1024L
    const val MIN_COLUMNS = 2
    const val MAX_COLUMNS = 4
    const val DEFAULT_COLUMNS = 2

    fun clampColumns(columns: Int): Int = columns.coerceIn(MIN_COLUMNS, MAX_COLUMNS)

    fun normalizeTabName(raw: String?): String {
        val trimmed = raw?.trim()?.take(MAX_TAB_NAME_LENGTH).orEmpty()
        return trimmed.ifBlank { DEFAULT_TAB_NAME }
    }

    fun sanitizeFileName(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("""[^a-zA-Z0-9._-]+"""), "_")
            .trim('_')
            .take(48)
        return cleaned.ifBlank { "neonexus_pack" }
    }

    fun canonicalNovelId(entry: CategoryPackNovel): Int {
        return if (entry.id != 0) {
            entry.id
        } else {
            "${entry.apiName}|${entry.source}".hashCode()
        }
    }

    fun activeNovelCount(pack: NeoNexusPack): Int {
        return pack.novels.count { it.source.isNotBlank() && it.apiName.isNotBlank() && it.name.isNotBlank() }
    }

    private val packDateFormatLocal = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("MMM d, yyyy", Locale.US)
    }

    fun formatPackDate(timestampMs: Long): String {
        if (timestampMs <= 0L) return "Unknown"
        return packDateFormatLocal.get()?.format(Date(timestampMs)) ?: "Unknown"
    }

    fun mergeNovelEntries(
        existing: CategoryPackNovel,
        incoming: CategoryPackNovel,
    ): CategoryPackNovel {
        val resolvedId = when {
            existing.id != 0 -> existing.id
            incoming.id != 0 -> incoming.id
            else -> canonicalNovelId(existing)
        }
        val existingBaseIndices = existing.readChapters?.takeIf { it.isNotEmpty() }
            ?: CategoryPackHelper.mergeReadIndices(emptyList(), null, existing.lastChaptersRead)
        val mergedReadChapters = CategoryPackHelper.mergeReadIndices(
            existingIndices = existingBaseIndices,
            incomingIndices = incoming.readChapters,
            fallbackLastChaptersRead = incoming.lastChaptersRead,
        )

        val incomingPos = incoming.currentPosition
        val existingPos = existing.currentPosition
        val preferIncomingPosition = when {
            incomingPos == null || incomingPos < 0 -> false
            existingPos == null || existingPos < 0 -> true
            incoming.lastReadAtMs > existing.lastReadAtMs -> true
            existing.lastReadAtMs > incoming.lastReadAtMs -> false
            incomingPos > existingPos -> true
            incomingPos == existingPos && (incoming.currentScrollChar ?: -1) > (existing.currentScrollChar ?: -1) -> true
            incomingPos == existingPos && (incoming.currentScroll ?: -1) > (existing.currentScroll ?: -1) -> true
            else -> false
        }

        val resolvedPosition = if (preferIncomingPosition) incomingPos else existingPos
        val resolvedChapterTitle = if (preferIncomingPosition) {
            incoming.currentChapterTitle?.takeIf { it.isNotBlank() } ?: existing.currentChapterTitle
        } else {
            existing.currentChapterTitle?.takeIf { it.isNotBlank() } ?: incoming.currentChapterTitle
        }
        val resolvedScroll = if (preferIncomingPosition) incoming.currentScroll ?: existing.currentScroll else existing.currentScroll ?: incoming.currentScroll
        val resolvedScrollChar = if (preferIncomingPosition) incoming.currentScrollChar ?: existing.currentScrollChar else existing.currentScrollChar ?: incoming.currentScrollChar

        val resolvedTotal = maxOf(existing.totalChapters, incoming.totalChapters)
        val resolvedReadType = if (existing.readType != com.lagradost.quicknovel.ui.ReadType.NONE.prefValue) {
            existing.readType
        } else {
            incoming.readType
        }
        val highestFromBits = mergedReadChapters.lastOrNull()?.plus(1) ?: 0
        val resolvedLastChapters = maxOf(
            existing.lastChaptersRead,
            incoming.lastChaptersRead,
            highestFromBits,
            (resolvedPosition ?: -1) + 1,
        )
        val resolvedIsRead = existing.isRead || incoming.isRead || CategoryPackHelper.resolveIsRead(
            readType = resolvedReadType,
            lastChaptersRead = resolvedLastChapters,
            totalChapters = resolvedTotal,
            readChaptersCount = mergedReadChapters.size,
        )

        return existing.copy(
            id = resolvedId,
            name = existing.name.ifBlank { incoming.name },
            author = existing.author?.takeIf { it.isNotBlank() } ?: incoming.author,
            poster = existing.poster?.takeIf { it.isNotBlank() } ?: incoming.poster,
            tags = existing.tags?.takeIf { it.isNotEmpty() } ?: incoming.tags,
            rating = existing.rating ?: incoming.rating,
            totalChapters = resolvedTotal,
            cachedTime = minNonZero(existing.cachedTime, incoming.cachedTime),
            synopsis = existing.synopsis?.takeIf { it.isNotBlank() } ?: incoming.synopsis,
            posterHeaders = existing.posterHeaders?.takeIf { it.isNotEmpty() } ?: incoming.posterHeaders,
            contentWarnings = existing.contentWarnings?.takeIf { it.isNotEmpty() } ?: incoming.contentWarnings,
            genre = existing.genre?.takeIf { it.isNotEmpty() } ?: incoming.genre,
            readType = resolvedReadType,
            lastChaptersRead = resolvedLastChapters,
            currentPosition = resolvedPosition,
            currentChapterTitle = resolvedChapterTitle,
            currentScroll = resolvedScroll,
            currentScrollChar = resolvedScrollChar,
            readChapters = mergedReadChapters.takeIf { it.isNotEmpty() },
            readChaptersCount = mergedReadChapters.size,
            isRead = resolvedIsRead,
            lastAccessMs = maxOf(existing.lastAccessMs, incoming.lastAccessMs),
            lastReadAtMs = maxOf(existing.lastReadAtMs, incoming.lastReadAtMs),
        )
    }

    private fun minNonZero(a: Long, b: Long): Long = when {
        a <= 0L -> b
        b <= 0L -> a
        else -> minOf(a, b)
    }

    fun syncEntryWithProgress(
        entry: CategoryPackNovel,
        progress: CategoryPackReadingProgress,
        liveReadType: Int = entry.readType,
        liveTotalChapters: Int = entry.totalChapters,
    ): CategoryPackNovel {
        val canonicalId = canonicalNovelId(entry)
        val liveAsEntry = entry.copy(
            id = canonicalId,
            totalChapters = liveTotalChapters,
            readType = liveReadType,
            lastChaptersRead = progress.lastChaptersRead,
            currentPosition = progress.currentPosition,
            currentChapterTitle = progress.currentChapterTitle,
            currentScroll = progress.currentScroll,
            currentScrollChar = progress.currentScrollChar,
            readChapters = progress.readChapters.takeIf { it.isNotEmpty() },
            readChaptersCount = progress.readChapters.size,
            isRead = progress.isRead,
            lastAccessMs = progress.lastAccessMs,
            lastReadAtMs = progress.lastReadAtMs,
        )
        return mergeNovelEntries(entry, liveAsEntry).copy(
            readType = if (liveReadType != com.lagradost.quicknovel.ui.ReadType.NONE.prefValue) {
                liveReadType
            } else {
                entry.readType
            },
            totalChapters = maxOf(entry.totalChapters, liveTotalChapters),
        )
    }

    fun mergePackSnapshots(
        existing: List<NeoNexusPack>,
        incoming: List<NeoNexusPack>,
    ): List<NeoNexusPack> {
        if (existing.isEmpty()) return incoming
        if (incoming.isEmpty()) return existing
        val merged = existing.toMutableList()
        for (inc in incoming) {
            val matchIndex = merged.indexOfFirst { pack ->
                (inc.id.isNotBlank() && pack.id == inc.id) ||
                    pack.name.equals(inc.name, ignoreCase = true)
            }
            if (matchIndex >= 0) {
                val cur = merged[matchIndex]
                merged[matchIndex] = cur.copy(
                    author = cur.author.ifBlank { inc.author },
                    createdAtMs = minNonZero(cur.createdAtMs, inc.createdAtMs),
                    importedAtMs = maxOf(cur.importedAtMs, inc.importedAtMs),
                    isLocked = cur.isLocked || inc.isLocked,
                    novels = deduplicateNovels(cur.novels + inc.novels),
                )
            } else {
                merged.add(inc.copy(novels = deduplicateNovels(inc.novels)))
            }
        }
        return merged
    }

    fun deduplicateNovels(novels: List<CategoryPackNovel>): List<CategoryPackNovel> {
        val valid = novels.filter { it.source.isNotBlank() && it.name.isNotBlank() && it.apiName.isNotBlank() }
        val indexByKey = HashMap<String, Int>(valid.size)
        val result = ArrayList<CategoryPackNovel>(valid.size)
        for (novel in valid) {
            val key = "${novel.apiName.lowercase(Locale.US)}|${novel.source}"
            val canonicalId = canonicalNovelId(novel)
            val normalized = if (novel.id == canonicalId) novel else novel.copy(id = canonicalId)
            val existingIdx = indexByKey[key]
            if (existingIdx == null) {
                indexByKey[key] = result.size
                result.add(normalized)
            } else {
                result[existingIdx] = mergeNovelEntries(result[existingIdx], normalized)
            }
        }
        return result
    }

    fun fromCategoryPack(
        pack: CategoryPack,
        author: String = "Me",
        isImported: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
        id: String = UUID.randomUUID().toString(),
    ): NeoNexusPack {
        val resolvedName = pack.categoryName.trim().take(MAX_PACK_NAME_LENGTH).ifBlank { "NeoNexus Pack" }
        val created = if (pack.exportedAt > 0L) pack.exportedAt else nowMs
        return NeoNexusPack(
            id = id.ifBlank { UUID.randomUUID().toString() },
            app = "Novel Intent",
            format = "neonexus",
            schemaVersion = 1,
            name = resolvedName,
            categoryName = resolvedName,
            author = author.trim().ifBlank { "Me" },
            createdAtMs = created,
            importedAtMs = if (isImported) nowMs else created,
            isImported = isImported,
            isLocked = false,
            novels = deduplicateNovels(pack.novels),
        )
    }

    fun toCategoryPack(pack: NeoNexusPack): CategoryPack {
        val resolvedName = pack.name.ifBlank { pack.categoryName }.trim().ifBlank { "NeoNexus Pack" }
        return CategoryPack(
            app = "Novel Intent",
            schemaVersion = 1,
            categoryName = resolvedName,
            exportedAt = if (pack.createdAtMs > 0L) pack.createdAtMs else System.currentTimeMillis(),
            novels = deduplicateNovels(pack.novels),
        )
    }

    fun encodePack(pack: NeoNexusPack): String {
        val resolvedName = pack.name.ifBlank { pack.categoryName }.trim().take(MAX_PACK_NAME_LENGTH)
            .ifBlank { "NeoNexus Pack" }
        val normalized = pack.copy(
            app = "Novel Intent",
            format = "neonexus",
            schemaVersion = 1,
            name = resolvedName,
            categoryName = resolvedName,
            author = pack.author.trim().ifBlank { "Me" },
            novels = deduplicateNovels(pack.novels),
        )
        return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(normalized)
    }

    /**
     * Decodes either a NeoNexus pack JSON file or a legacy CategoryPack JSON file.
     */
    fun decodePack(
        rawJson: String,
        nowMs: Long = System.currentTimeMillis(),
        markImported: Boolean = true,
    ): NeoNexusPack {
        require(rawJson.isNotBlank()) { "NeoNexus pack file is empty." }
        val root = mapper.readTree(rawJson)
        require(root != null && root.isObject) { "Invalid pack file format." }
        val hasPackFields = root.has("name") || root.has("categoryName") || root.has("novels")
        require(hasPackFields) { "This file is not a valid NeoNexus or category pack." }

        val parsed: NeoNexusPack = mapper.treeToValue(root, NeoNexusPack::class.java)
        val rawName = parsed.name.ifBlank { parsed.categoryName }.trim().take(MAX_PACK_NAME_LENGTH)
        require(rawName.isNotBlank()) { "Pack file is missing a collection name." }

        val novels = deduplicateNovels(parsed.novels)
        val legacyExportedAt = root.path("exportedAt").asLong(0L)
        val createdAt = when {
            parsed.createdAtMs > 0L -> parsed.createdAtMs
            legacyExportedAt > 0L -> legacyExportedAt
            else -> nowMs
        }
        val importedAt = if (markImported) nowMs else parsed.importedAtMs.takeIf { it > 0L } ?: createdAt
        val packId = if (markImported) {
            parsed.id.trim().ifBlank { UUID.randomUUID().toString() }
        } else {
            parsed.id.trim().ifBlank { UUID.randomUUID().toString() }
        }

        return NeoNexusPack(
            id = packId,
            app = parsed.app.ifBlank { "Novel Intent" },
            format = "neonexus",
            schemaVersion = 1,
            name = rawName,
            categoryName = rawName,
            author = parsed.author.trim().ifBlank { "Me" },
            createdAtMs = createdAt,
            importedAtMs = importedAt,
            isImported = if (markImported) true else parsed.isImported,
            isLocked = parsed.isLocked,
            novels = novels,
        )
    }

    fun encodeSnapshot(packs: List<NeoNexusPack>): String {
        return mapper.writeValueAsString(NeoNexusSnapshot(schemaVersion = 1, packs = packs))
    }

    fun decodeSnapshot(rawJson: String?): List<NeoNexusPack> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return try {
            val snapshot: NeoNexusSnapshot = mapper.readValue(rawJson, NeoNexusSnapshot::class.java)
            snapshot.packs.mapNotNull { pack ->
                val resolvedName = pack.name.ifBlank { pack.categoryName }.trim().take(MAX_PACK_NAME_LENGTH)
                if (resolvedName.isBlank()) return@mapNotNull null
                pack.copy(
                    id = pack.id.trim().ifBlank { UUID.randomUUID().toString() },
                    name = resolvedName,
                    categoryName = resolvedName,
                    author = pack.author.trim().ifBlank { "Me" },
                    novels = deduplicateNovels(pack.novels),
                )
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun upsertPack(
        packs: List<NeoNexusPack>,
        incoming: NeoNexusPack,
    ): List<NeoNexusPack> {
        val byIdIndex = packs.indexOfFirst { incoming.id.isNotBlank() && it.id == incoming.id }
        if (byIdIndex >= 0) {
            val existing = packs[byIdIndex]
            val merged = incoming.copy(
                id = existing.id,
                isLocked = existing.isLocked || incoming.isLocked,
            )
            return packs.toMutableList().apply {
                removeAt(byIdIndex)
                add(0, merged)
            }
        }
        val byNameIndex = packs.indexOfFirst { it.name.equals(incoming.name, ignoreCase = true) }
        if (byNameIndex >= 0) {
            val existing = packs[byNameIndex]
            if (!existing.isLocked) {
                val merged = incoming.copy(id = existing.id)
                return packs.toMutableList().apply {
                    removeAt(byNameIndex)
                    add(0, merged)
                }
            }
        }
        return listOf(incoming) + packs
    }

    fun toggleLock(packs: List<NeoNexusPack>, packId: String): List<NeoNexusPack> {
        return packs.map { pack ->
            if (pack.id == packId) pack.copy(isLocked = !pack.isLocked) else pack
        }
    }

    fun renamePack(
        packs: List<NeoNexusPack>,
        packId: String,
        rawName: String,
    ): List<NeoNexusPack> {
        val trimmed = rawName.trim().take(MAX_PACK_NAME_LENGTH)
        if (trimmed.isBlank()) return packs
        return packs.map { pack ->
            if (pack.id == packId && !pack.isLocked) {
                pack.copy(name = trimmed, categoryName = trimmed)
            } else {
                pack
            }
        }
    }

    fun removeNovelFromPack(
        packs: List<NeoNexusPack>,
        packId: String,
        novelId: Int,
    ): List<NeoNexusPack> {
        return packs.map { pack ->
            if (pack.id == packId && !pack.isLocked) {
                pack.copy(novels = pack.novels.filterNot { canonicalNovelId(it) == novelId })
            } else {
                pack
            }
        }
    }

    fun deletePack(packs: List<NeoNexusPack>, packId: String): List<NeoNexusPack> {
        val target = packs.firstOrNull { it.id == packId } ?: return packs
        if (target.isLocked) return packs
        return packs.filterNot { it.id == packId }
    }

    fun unlockAndDeletePack(packs: List<NeoNexusPack>, packId: String): List<NeoNexusPack> {
        return packs.filterNot { it.id == packId }
    }

    fun addNovelsToPack(
        packs: List<NeoNexusPack>,
        packId: String,
        entries: List<CategoryPackNovel>,
    ): List<NeoNexusPack> {
        if (entries.isEmpty()) return packs
        return packs.map { pack ->
            if (pack.id == packId && !pack.isLocked) {
                pack.copy(novels = deduplicateNovels(entries + pack.novels))
            } else {
                pack
            }
        }
    }

    fun moveNovelsBetweenPacks(
        packs: List<NeoNexusPack>,
        fromPackId: String,
        toPackId: String,
        novelIds: Set<Int>,
    ): List<NeoNexusPack> {
        if (fromPackId == toPackId || novelIds.isEmpty()) return packs
        val sourcePack = packs.firstOrNull { it.id == fromPackId } ?: return packs
        val destPack = packs.firstOrNull { it.id == toPackId } ?: return packs
        if (sourcePack.isLocked || destPack.isLocked) return packs
        val moving = sourcePack.novels.filter { canonicalNovelId(it) in novelIds }
        if (moving.isEmpty()) return packs
        return packs.map { pack ->
            when (pack.id) {
                fromPackId -> pack.copy(
                    novels = pack.novels.filterNot { canonicalNovelId(it) in novelIds }
                )
                toPackId -> pack.copy(
                    novels = deduplicateNovels(moving + pack.novels)
                )
                else -> pack
            }
        }
    }

    /**
     * Enforces 1-to-1 exclusivity when migrating from older versions where a custom category
     * and a Collection pack of the exact same name existed side-by-side: any custom category
     * whose name matches an unlocked Collection pack (or whose novels are all already inside it)
     * is merged cleanly into the Collection pack and removed from custom categories.
     */
    fun deduplicateExclusiveCustomCategories(
        categories: List<LibraryCategory>,
        assignments: Map<Int, Set<Int>>,
        packs: List<NeoNexusPack>,
    ): Pair<List<LibraryCategory>, Map<Int, Set<Int>>> {
        if (packs.isEmpty() || categories.none { !it.isSystem }) {
            return categories to assignments
        }
        val packByLowerName = packs.associateBy { it.name.trim().lowercase(Locale.US) }
        var nextCategories = categories
        var nextAssignments = assignments
        for (cat in categories) {
            if (cat.isSystem) continue
            val matchingPack = packByLowerName[cat.name.trim().lowercase(Locale.US)] ?: continue
            val catIds = nextAssignments[cat.id].orEmpty()
            val packIds = matchingPack.novels.map { canonicalNovelId(it) }.toSet()
            if (catIds.all { it in packIds }) {
                val (updatedCats, updatedAssign) = LibraryCategoryStoreHelper.deleteCategory(
                    nextCategories,
                    nextAssignments,
                    cat.id,
                )
                nextCategories = updatedCats
                nextAssignments = updatedAssign
            }
        }
        return nextCategories to nextAssignments
    }

    fun toResultCached(
        entry: CategoryPackNovel,
        nowMs: Long = System.currentTimeMillis(),
    ): ResultCached {
        val canonicalId = canonicalNovelId(entry)
        return ResultCached(
            source = entry.source,
            name = entry.name,
            apiName = entry.apiName,
            id = canonicalId,
            author = entry.author,
            poster = entry.poster,
            tags = entry.tags,
            rating = entry.rating,
            totalChapters = entry.totalChapters.coerceAtLeast(1),
            cachedTime = if (entry.cachedTime > 0L) entry.cachedTime else nowMs,
            synopsis = entry.synopsis,
            posterHeaders = entry.posterHeaders,
            contentWarnings = entry.contentWarnings,
            genre = entry.genre,
            slopStatus = null,
        )
    }

    private fun normalizeUrl(raw: String): String =
        raw.trim().substringBefore("?").substringBefore("#").trimEnd('/')

    /**
     * Updates matching novel entries inside Collection packs after a provider migration succeeds.
     * Always preserves reading progress and existing cover art if the new source did not supply one.
     */
    fun applyMigrationToPacks(
        packs: List<NeoNexusPack>,
        sourceId: Int?,
        sourceUrl: String,
        sourceApiName: String?,
        migration: MigrationResult,
        newPoster: String? = null,
        targetPackId: String? = null,
    ): List<NeoNexusPack> {
        val normalizedOldUrl = normalizeUrl(sourceUrl)
        return packs.map { pack ->
            if (pack.isLocked && pack.id != targetPackId) return@map pack
            var packModified = false
            val updatedNovels = pack.novels.map { entry ->
                val entryId = canonicalNovelId(entry)
                val matchesById = sourceId != null && entryId == sourceId
                val matchesByUrl = normalizedOldUrl.isNotEmpty() &&
                    normalizeUrl(entry.source) == normalizedOldUrl &&
                    (sourceApiName.isNullOrBlank() || entry.apiName.equals(sourceApiName, ignoreCase = true))
                if (matchesById || matchesByUrl) {
                    packModified = true
                    val updatedPos = migration.matchedChapterIndex ?: entry.currentPosition
                    val updatedReadCount = if (migration.matchedChapterIndex != null) {
                        maxOf(entry.lastChaptersRead, migration.matchedChapterIndex + 1)
                    } else {
                        entry.lastChaptersRead
                    }
                    entry.copy(
                        id = migration.newId,
                        source = migration.newUrl,
                        apiName = migration.newApiName,
                        name = migration.newName.ifBlank { entry.name },
                        poster = newPoster?.takeIf { it.isNotBlank() } ?: entry.poster,
                        totalChapters = maxOf(migration.totalChapters, entry.totalChapters),
                        currentPosition = updatedPos,
                        lastChaptersRead = updatedReadCount,
                    )
                } else {
                    entry
                }
            }
            if (packModified) {
                pack.copy(novels = deduplicateNovels(updatedNovels))
            } else {
                pack
            }
        }
    }
}

/**
 * Android persistence and share/import bridge for NeoNexus shelf packs.
 */
object NeoNexusPackStore {
    private val packLock = Any()

    fun loadPacks(context: Context): List<NeoNexusPack> = synchronized(packLock) {
        val raw = context.getKey<String>(DOWNLOAD_SETTINGS, LIBRARY_NEONEXUS_PACKS, "")
        return NeoNexusPackEngine.decodeSnapshot(raw)
    }

    fun savePacks(context: Context, packs: List<NeoNexusPack>) {
        synchronized(packLock) {
            context.setKeySync(
                DOWNLOAD_SETTINGS,
                LIBRARY_NEONEXUS_PACKS,
                NeoNexusPackEngine.encodeSnapshot(packs),
            )
        }
    }

    /**
     * Refreshes all Collection pack entries from live DataStore reading progress so cards,
     * exports, and category conversions always reflect the latest chapters read.
     */
    fun syncPacksWithLiveProgress(
        context: Context,
        packs: List<NeoNexusPack>? = null,
        persistIfChanged: Boolean = true,
    ): List<NeoNexusPack> = synchronized(packLock) {
        val current = packs ?: loadPacks(context)
        if (current.isEmpty()) return current
        val next = current.map { pack ->
            var packChanged = false
            val updatedNovels = pack.novels.map { entry ->
                val canonicalId = NeoNexusPackEngine.canonicalNovelId(entry)
                val progress = CategoryPackHelper.readProgressForNovel(context, canonicalId, entry.name)
                val liveReadType = context.getKey<Int>(RESULT_BOOKMARK_STATE, canonicalId.toString())
                    ?: entry.readType
                val liveTotal = context.getKey<ResultCached>(RESULT_BOOKMARK, canonicalId.toString())
                    ?.totalChapters
                    ?: entry.totalChapters
                val synced = NeoNexusPackEngine.syncEntryWithProgress(
                    entry = entry,
                    progress = progress,
                    liveReadType = liveReadType,
                    liveTotalChapters = liveTotal,
                )
                if (synced != entry) {
                    packChanged = true
                }
                synced
            }
            if (packChanged) pack.copy(novels = updatedNovels) else pack
        }
        if (persistIfChanged && next != current) {
            savePacks(context, next)
        }
        next
    }

    /**
     * Incrementally syncs reading progress for a single novel (matched by canonical ID or title)
     * across all Collection packs whenever chapters are read or listened to.
     */
    fun syncBookProgress(
        context: Context,
        canonicalId: Int?,
        bookTitle: String,
    ): Boolean = synchronized(packLock) {
        val current = loadPacks(context)
        if (current.isEmpty()) return false
        var anyChanged = false
        val next = current.map { pack ->
            var packChanged = false
            val updatedNovels = pack.novels.map { entry ->
                val entryId = NeoNexusPackEngine.canonicalNovelId(entry)
                val matchesId = canonicalId != null && entryId == canonicalId
                val matchesTitle = bookTitle.isNotBlank() && entry.name.equals(bookTitle, ignoreCase = true)
                if (!matchesId && !matchesTitle) {
                    entry
                } else {
                    val lookupId = canonicalId ?: entryId
                    val lookupTitle = entry.name.ifBlank { bookTitle }
                    val progress = CategoryPackHelper.readProgressForNovel(context, lookupId, lookupTitle)
                    val liveReadType = context.getKey<Int>(RESULT_BOOKMARK_STATE, lookupId.toString())
                        ?: context.getKey<Int>(RESULT_BOOKMARK_STATE, entryId.toString())
                        ?: entry.readType
                    val liveTotal = context.getKey<ResultCached>(RESULT_BOOKMARK, lookupId.toString())?.totalChapters
                        ?: context.getKey<ResultCached>(RESULT_BOOKMARK, entryId.toString())?.totalChapters
                        ?: entry.totalChapters
                    val synced = NeoNexusPackEngine.syncEntryWithProgress(
                        entry = entry,
                        progress = progress,
                        liveReadType = liveReadType,
                        liveTotalChapters = liveTotal,
                    )
                    if (synced != entry) {
                        packChanged = true
                        anyChanged = true
                    }
                    synced
                }
            }
            if (packChanged) pack.copy(novels = updatedNovels) else pack
        }
        if (anyChanged) {
            savePacks(context, next)
        }
        anyChanged
    }

    fun loadTabName(context: Context): String {
        val raw = context.getKey<String>(DOWNLOAD_SETTINGS, LIBRARY_COLLECTIONS_TAB_NAME, NeoNexusPackEngine.DEFAULT_TAB_NAME)
        return NeoNexusPackEngine.normalizeTabName(raw)
    }

    fun saveTabName(context: Context, rawName: String): String {
        val normalized = NeoNexusPackEngine.normalizeTabName(rawName)
        context.setKeySync(DOWNLOAD_SETTINGS, LIBRARY_COLLECTIONS_TAB_NAME, normalized)
        return normalized
    }

    fun findPackNovel(
        context: Context,
        url: String,
        apiName: String? = null,
    ): CategoryPackNovel? {
        val targetNorm = url.trim().substringBefore("?").substringBefore("#").trimEnd('/')
        if (targetNorm.isEmpty()) return null
        val packs = loadPacks(context)
        return packs.asSequence()
            .flatMap { it.novels.asSequence() }
            .firstOrNull { entry ->
                val normSource = entry.source.trim().substringBefore("?").substringBefore("#").trimEnd('/')
                normSource == targetNorm && (
                    apiName.isNullOrBlank() ||
                        entry.apiName.equals(apiName, ignoreCase = true)
                    )
            }
    }

    fun replaceNovelAcrossPacks(
        context: Context,
        sourceId: Int?,
        sourceUrl: String,
        sourceApiName: String?,
        migration: MigrationResult,
        newPoster: String? = null,
        targetPackId: String? = null,
    ): List<NeoNexusPack> = synchronized(packLock) {
        val current = loadPacks(context)
        if (current.isEmpty()) return current
        val next = NeoNexusPackEngine.applyMigrationToPacks(
            packs = current,
            sourceId = sourceId,
            sourceUrl = sourceUrl,
            sourceApiName = sourceApiName,
            migration = migration,
            newPoster = newPoster,
            targetPackId = targetPackId,
        )
        if (next != current) {
            savePacks(context, next)
        }
        return next
    }

    fun loadColumns(context: Context): Int {
        val saved = context.getKey<Int>(DOWNLOAD_SETTINGS, LIBRARY_NEONEXUS_COLUMNS, NeoNexusPackEngine.DEFAULT_COLUMNS)
            ?: NeoNexusPackEngine.DEFAULT_COLUMNS
        return NeoNexusPackEngine.clampColumns(saved)
    }

    fun saveColumns(context: Context, columns: Int) {
        context.setKeySync(
            DOWNLOAD_SETTINGS,
            LIBRARY_NEONEXUS_COLUMNS,
            NeoNexusPackEngine.clampColumns(columns),
        )
    }

    fun ensureNovelCached(context: Context, entry: CategoryPackNovel): ResultCached {
        val incoming = NeoNexusPackEngine.toResultCached(entry)
        val existing = context.getKey<ResultCached>(RESULT_BOOKMARK, incoming.id.toString())
        val merged = LibraryCategoryStoreHelper.mergeResultCached(existing, incoming)
        context.setKey(RESULT_BOOKMARK, incoming.id.toString(), merged)
        return merged
    }

    fun toSearchResponse(entry: CategoryPackNovel): ImmutableSearchResponse {
        val cached = NeoNexusPackEngine.toResultCached(entry)
        return ImmutableSearchResponse.from(cached)
    }

    suspend fun writeShareablePackFile(
        context: Context,
        pack: NeoNexusPack,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "neonexus_exports").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyy_MM_dd_HH_mm", Locale.US).format(Date())
            val safeName = NeoNexusPackEngine.sanitizeFileName(pack.name)
            val file = File(dir, "NeoNexus_${safeName}_${stamp}.neonexus.json")
            file.writeText(NeoNexusPackEngine.encodePack(pack), Charsets.UTF_8)
            file
        }
    }

    fun sharePackFile(context: Context, file: File, packName: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.provider",
            file,
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "NeoNexus pack: $packName")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Share '$packName' NeoNexus pack")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    suspend fun importPackFromUri(
        context: Context,
        uri: Uri,
    ): Result<NeoNexusPack> = withContext(Dispatchers.IO) {
        runCatching {
            val rawJson = context.contentResolver.openInputStream(uri)?.use { stream ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0L
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > NeoNexusPackEngine.MAX_IMPORT_BYTES) {
                        throw IllegalArgumentException("Pack file exceeds 15 MB safety limit.")
                    }
                    out.write(buffer, 0, read)
                }
                out.toString("UTF-8")
            } ?: throw IllegalStateException("Could not read the selected pack file.")

            val decoded = NeoNexusPackEngine.decodePack(rawJson, markImported = true)
            for (entry in decoded.novels) {
                val canonicalId = NeoNexusPackEngine.canonicalNovelId(entry)
                CategoryPackHelper.restoreReadingProgress(context, canonicalId, entry)
            }
            val syncedImported = syncPacksWithLiveProgress(context, listOf(decoded), persistIfChanged = false)
                .firstOrNull() ?: decoded
            val updated = synchronized(packLock) {
                val existing = loadPacks(context)
                val next = NeoNexusPackEngine.upsertPack(existing, syncedImported)
                savePacks(context, next)
                next
            }
            updated.firstOrNull { it.name.equals(decoded.name, ignoreCase = true) } ?: syncedImported
        }
    }
}
