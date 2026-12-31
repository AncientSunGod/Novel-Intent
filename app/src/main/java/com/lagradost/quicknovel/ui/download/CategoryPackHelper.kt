package com.lagradost.quicknovel.ui.download

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty
import com.lagradost.quicknovel.BookDownloader2
import com.lagradost.quicknovel.DOWNLOAD_EPUB_LAST_ACCESS
import com.lagradost.quicknovel.DOWNLOAD_SETTINGS
import com.lagradost.quicknovel.DataStore
import com.lagradost.quicknovel.DataStore.getKey
import com.lagradost.quicknovel.DataStore.mapper
import com.lagradost.quicknovel.DataStore.setKey
import com.lagradost.quicknovel.EPUB_BITSET_POSITION
import com.lagradost.quicknovel.EPUB_CURRENT_POSITION
import com.lagradost.quicknovel.EPUB_CURRENT_POSITION_CHAPTER
import com.lagradost.quicknovel.EPUB_CURRENT_POSITION_READ_AT
import com.lagradost.quicknovel.EPUB_CURRENT_POSITION_SCROLL
import com.lagradost.quicknovel.EPUB_CURRENT_POSITION_SCROLL_CHAR
import com.lagradost.quicknovel.EPUB_CURRENT_VISUAL_POSITION
import com.lagradost.quicknovel.LIBRARY_CATEGORIES_ORDER
import com.lagradost.quicknovel.LIBRARY_CATEGORY_ASSIGNMENTS
import com.lagradost.quicknovel.LIBRARY_CUSTOM_CATEGORIES
import com.lagradost.quicknovel.RESULT_BOOKMARK
import com.lagradost.quicknovel.RESULT_BOOKMARK_STATE
import com.lagradost.quicknovel.ui.ReadType
import com.lagradost.quicknovel.ui.common.ImmutableSearchResponse
import com.lagradost.quicknovel.util.ResultCached
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.BitSet
import java.util.Date
import java.util.Locale

/**
 * Snapshot of a novel's reading progress stored inside a portable CategoryPack or NeoNexusPack.
 */
data class CategoryPackReadingProgress(
    val lastChaptersRead: Int = 0,
    val currentPosition: Int? = null,
    val currentChapterTitle: String? = null,
    val currentScroll: Int? = null,
    val currentScrollChar: Int? = null,
    val readChapters: List<Int> = emptyList(),
    val isRead: Boolean = false,
    val lastAccessMs: Long = 0L,
    val lastReadAtMs: Long = 0L,
)

/**
 * Portable JSON format for sharing/backing up an individual Novel Intent library category
 * (e.g. a "Tomorrow" folder containing 120 novels with full metadata, cover URLs, and reading progress).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
data class CategoryPackNovel(
    @JsonProperty("id") val id: Int = 0,
    @JsonProperty("source") val source: String = "",
    @JsonProperty("name") val name: String = "",
    @JsonProperty("apiName") val apiName: String = "",
    @JsonProperty("author") val author: String? = null,
    @JsonProperty("poster") val poster: String? = null,
    @JsonProperty("tags") val tags: List<String>? = null,
    @JsonProperty("rating") val rating: Int? = null,
    @JsonProperty("totalChapters") val totalChapters: Int = 0,
    @JsonProperty("cachedTime") val cachedTime: Long = 0L,
    @JsonProperty("synopsis") val synopsis: String? = null,
    @JsonProperty("posterHeaders") val posterHeaders: Map<String, String>? = null,
    @JsonProperty("contentWarnings") val contentWarnings: List<String>? = null,
    @JsonProperty("genre") val genre: List<String>? = null,
    @JsonProperty("readType") val readType: Int = ReadType.NONE.prefValue,
    // Reading progress fields (optional & backwards compatible with older pack JSON files)
    @JsonProperty("lastChaptersRead") val lastChaptersRead: Int = 0,
    @JsonProperty("currentPosition") val currentPosition: Int? = null,
    @JsonProperty("currentChapterTitle") val currentChapterTitle: String? = null,
    @JsonProperty("currentScroll") val currentScroll: Int? = null,
    @JsonProperty("currentScrollChar") val currentScrollChar: Int? = null,
    @JsonProperty("readChapters") val readChapters: List<Int>? = null,
    @JsonProperty("readChaptersCount") val readChaptersCount: Int = 0,
    @JsonProperty("isRead") val isRead: Boolean = false,
    @JsonProperty("lastAccessMs") val lastAccessMs: Long = 0L,
    @JsonProperty("lastReadAtMs") val lastReadAtMs: Long = 0L,
)

@JsonIgnoreProperties(ignoreUnknown = true)
data class CategoryPack(
    @JsonProperty("app") val app: String = "Novel Intent",
    @JsonProperty("schemaVersion") val schemaVersion: Int = 2,
    @JsonProperty("categoryName") val categoryName: String = "",
    @JsonProperty("exportedAt") val exportedAt: Long = System.currentTimeMillis(),
    @JsonProperty("novels") val novels: List<CategoryPackNovel> = emptyList(),
)

data class CategoryImportResult(
    val categoryName: String,
    val categoryId: Int,
    val importedCount: Int,
    val mergedExistingCount: Int,
    val createdCategory: Boolean,
    val progressRestoredCount: Int = 0,
)

object CategoryPackHelper {
    const val MAX_IMPORT_BYTES = 15L * 1024L * 1024L

    fun sanitizeFileName(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("""[^a-zA-Z0-9._-]+"""), "_")
            .trim('_')
            .take(48)
        return cleaned.ifBlank { "category" }
    }

    /** Pure JVM conversion of a BitSet into sorted read chapter indices (capped defensively). */
    fun bitSetToIndices(bits: BitSet?, maxIndex: Int = 50_000): List<Int> {
        if (bits == null || bits.isEmpty) return emptyList()
        val out = ArrayList<Int>(bits.cardinality().coerceAtMost(maxIndex))
        var idx = bits.nextSetBit(0)
        while (idx >= 0 && idx < maxIndex) {
            out.add(idx)
            idx = bits.nextSetBit(idx + 1)
        }
        return out
    }

    /** Pure JVM conversion of chapter indices back into a BitSet. */
    fun indicesToBitSet(indices: Collection<Int>?, maxIndex: Int = 50_000): BitSet {
        val bs = BitSet()
        if (indices.isNullOrEmpty()) return bs
        for (idx in indices) {
            if (idx in 0 until maxIndex) {
                bs.set(idx)
            }
        }
        return bs
    }

    /**
     * Pure JVM merge of existing and incoming read chapter indices.
     * Falls back to marking `0 until fallbackLastChaptersRead` only when no explicit index list was provided.
     */
    fun mergeReadIndices(
        existingIndices: Collection<Int>,
        incomingIndices: Collection<Int>?,
        fallbackLastChaptersRead: Int,
        maxIndex: Int = 50_000,
    ): List<Int> {
        val merged = indicesToBitSet(existingIndices, maxIndex)
        if (!incomingIndices.isNullOrEmpty()) {
            for (idx in incomingIndices) {
                if (idx in 0 until maxIndex) {
                    merged.set(idx)
                }
            }
        } else if (fallbackLastChaptersRead > 0) {
            val end = fallbackLastChaptersRead.coerceAtMost(maxIndex)
            for (idx in 0 until end) {
                merged.set(idx)
            }
        }
        return bitSetToIndices(merged, maxIndex)
    }

    fun resolveIsRead(
        readType: Int,
        lastChaptersRead: Int,
        totalChapters: Int,
        readChaptersCount: Int,
    ): Boolean {
        if (readType == ReadType.COMPLETED.prefValue) return true
        if (totalChapters > 0 && lastChaptersRead >= totalChapters) return true
        if (totalChapters > 0 && readChaptersCount >= totalChapters) return true
        return false
    }

    fun hasReadingProgress(entry: CategoryPackNovel): Boolean {
        return entry.lastChaptersRead > 0 ||
            (entry.currentPosition != null && entry.currentPosition >= 0) ||
            !entry.readChapters.isNullOrEmpty() ||
            entry.readChaptersCount > 0 ||
            entry.isRead ||
            entry.lastAccessMs > 0L ||
            entry.lastReadAtMs > 0L ||
            !entry.currentChapterTitle.isNullOrBlank()
    }

    fun readProgressForNovel(context: Context, id: Int, name: String): CategoryPackReadingProgress {
        val visualPos = context.getKey<Int>(EPUB_CURRENT_VISUAL_POSITION, id.toString())
        val namePos = if (name.isNotBlank()) context.getKey<Int>(EPUB_CURRENT_POSITION, name) else null
        val currentPos = visualPos ?: namePos
        val bitSetBytes = context.getKey<ByteArray>(EPUB_BITSET_POSITION, id.toString())
        val readBits = bitSetBytes?.let { runCatching { BitSet.valueOf(it) }.getOrNull() }
        val readIndices = bitSetToIndices(readBits)
        val highestFromBits = readIndices.lastOrNull()?.plus(1) ?: 0
        val lastChapters = maxOf(currentPos?.plus(1) ?: 0, highestFromBits)
        val chapterTitle = if (name.isNotBlank()) context.getKey<String>(EPUB_CURRENT_POSITION_CHAPTER, name) else null
        val scroll = if (name.isNotBlank()) context.getKey<Int>(EPUB_CURRENT_POSITION_SCROLL, name) else null
        val scrollChar = if (name.isNotBlank()) context.getKey<Int>(EPUB_CURRENT_POSITION_SCROLL_CHAR, name) else null
        val lastAccess = context.getKey<Long>(DOWNLOAD_EPUB_LAST_ACCESS, id.toString()) ?: 0L
        val lastReadAt = if (name.isNotBlank() && currentPos != null && currentPos >= 0) {
            context.getKey<Long>(EPUB_CURRENT_POSITION_READ_AT, "$name/$currentPos") ?: 0L
        } else {
            0L
        }
        val readType = context.getKey<Int>(RESULT_BOOKMARK_STATE, id.toString()) ?: ReadType.NONE.prefValue
        val cached = context.getKey<ResultCached>(RESULT_BOOKMARK, id.toString())
        val isRead = resolveIsRead(
            readType = readType,
            lastChaptersRead = lastChapters,
            totalChapters = cached?.totalChapters ?: 0,
            readChaptersCount = readIndices.size,
        )
        return CategoryPackReadingProgress(
            lastChaptersRead = lastChapters,
            currentPosition = currentPos,
            currentChapterTitle = chapterTitle,
            currentScroll = scroll,
            currentScrollChar = scrollChar,
            readChapters = readIndices,
            isRead = isRead,
            lastAccessMs = lastAccess,
            lastReadAtMs = lastReadAt,
        )
    }

    /**
     * Restores reading progress from an imported pack novel without overwriting further local progress.
     * Returns true if any progress or read state was applied.
     */
    fun restoreReadingProgress(
        context: Context,
        canonicalId: Int,
        entry: CategoryPackNovel,
        sync: Boolean = false,
    ): Boolean {
        val hasProgress = hasReadingProgress(entry)
        val hasReadState = entry.readType != ReadType.NONE.prefValue
        if (!hasProgress && !hasReadState) return false
        var changed = false
        val editor = DataStore.editor(context)
        fun <T> writeKey(folder: String, path: String, value: T) {
            editor.setKeyRaw(DataStore.getFolderName(folder, path), mapper.writeValueAsString(value))
            changed = true
        }

        val incomingPos: Int? = when {
            entry.currentPosition != null && entry.currentPosition >= 0 -> entry.currentPosition
            entry.lastChaptersRead > 0 -> entry.lastChaptersRead - 1
            else -> null
        }

        val existingVisualPos = context.getKey<Int>(EPUB_CURRENT_VISUAL_POSITION, canonicalId.toString())
        val existingNamePos = if (entry.name.isNotBlank()) {
            context.getKey<Int>(EPUB_CURRENT_POSITION, entry.name)
        } else {
            null
        }
        val existingPos = existingVisualPos ?: existingNamePos

        val shouldUpdatePosition = incomingPos != null && (existingPos == null || incomingPos > existingPos)
        val shouldUpdateDetails = incomingPos != null && (existingPos == null || incomingPos >= existingPos)

        if (shouldUpdatePosition && incomingPos != null) {
            writeKey(EPUB_CURRENT_VISUAL_POSITION, canonicalId.toString(), incomingPos)
            if (entry.name.isNotBlank()) {
                writeKey(EPUB_CURRENT_POSITION, entry.name, incomingPos)
            }
        }

        if (shouldUpdateDetails && incomingPos != null && entry.name.isNotBlank()) {
            entry.currentChapterTitle?.takeIf { it.isNotBlank() }?.let { title ->
                val existingTitle = context.getKey<String>(EPUB_CURRENT_POSITION_CHAPTER, entry.name)
                if (existingTitle.isNullOrBlank() || shouldUpdatePosition) {
                    writeKey(EPUB_CURRENT_POSITION_CHAPTER, entry.name, title)
                }
            }
            entry.currentScroll?.let { scroll ->
                if (scroll >= 0) {
                    val existingScroll = context.getKey<Int>(EPUB_CURRENT_POSITION_SCROLL, entry.name)
                    if (existingScroll == null || shouldUpdatePosition) {
                        writeKey(EPUB_CURRENT_POSITION_SCROLL, entry.name, scroll)
                    }
                }
            }
            entry.currentScrollChar?.let { scrollChar ->
                if (scrollChar >= 0) {
                    val existingChar = context.getKey<Int>(EPUB_CURRENT_POSITION_SCROLL_CHAR, entry.name)
                    if (existingChar == null || shouldUpdatePosition) {
                        writeKey(EPUB_CURRENT_POSITION_SCROLL_CHAR, entry.name, scrollChar)
                    }
                }
            }
            if (entry.lastReadAtMs > 0L) {
                val readAtKey = "${entry.name}/$incomingPos"
                val existingReadAt = context.getKey<Long>(EPUB_CURRENT_POSITION_READ_AT, readAtKey) ?: 0L
                if (entry.lastReadAtMs > existingReadAt) {
                    writeKey(EPUB_CURRENT_POSITION_READ_AT, readAtKey, entry.lastReadAtMs)
                }
            }
        }

        val existingBytes = context.getKey<ByteArray>(EPUB_BITSET_POSITION, canonicalId.toString())
        val existingIndices = bitSetToIndices(existingBytes?.let { runCatching { BitSet.valueOf(it) }.getOrNull() })
        val mergedIndices = mergeReadIndices(
            existingIndices = existingIndices,
            incomingIndices = entry.readChapters,
            fallbackLastChaptersRead = entry.lastChaptersRead,
        )
        if (mergedIndices.size > existingIndices.size) {
            val mergedBits = indicesToBitSet(mergedIndices)
            writeKey<ByteArray>(EPUB_BITSET_POSITION, canonicalId.toString(), mergedBits.toByteArray())
        }

        if (entry.lastAccessMs > 0L) {
            val existingAccess = context.getKey<Long>(DOWNLOAD_EPUB_LAST_ACCESS, canonicalId.toString()) ?: 0L
            if (entry.lastAccessMs > existingAccess) {
                writeKey(DOWNLOAD_EPUB_LAST_ACCESS, canonicalId.toString(), entry.lastAccessMs)
            }
        }

        val currentState = context.getKey<Int>(RESULT_BOOKMARK_STATE, canonicalId.toString())
        if (currentState == null) {
            when {
                entry.readType != ReadType.NONE.prefValue -> {
                    writeKey(RESULT_BOOKMARK_STATE, canonicalId.toString(), entry.readType)
                }
                entry.isRead -> {
                    writeKey(RESULT_BOOKMARK_STATE, canonicalId.toString(), ReadType.COMPLETED.prefValue)
                }
            }
        }

        if (changed) {
            if (sync) {
                editor.commit()
            } else {
                editor.apply()
            }
        }

        if (changed && entry.name.isNotBlank()) {
            runCatching { BookDownloader2.chapterReadChanged(entry.name) }
            runCatching { BookDownloader2.openChanged(canonicalId) }
        }
        return changed
    }

    fun buildPack(
        categoryName: String,
        items: List<ImmutableSearchResponse>,
        readTypeLookup: (Int) -> Int,
        progressLookup: ((Int, String) -> CategoryPackReadingProgress?)? = null,
    ): CategoryPack {
        val entries = items.mapNotNull { item ->
            val id = item.id ?: return@mapNotNull null
            val cached = item.toResultCached(id)
            val readType = readTypeLookup(id)
            val savedProgress = progressLookup?.invoke(id, cached.name)
            val cardReadIndices = bitSetToIndices(item.chaptersRead)
            val readIndices = savedProgress?.readChapters?.takeIf { it.isNotEmpty() } ?: cardReadIndices
            val lastChapters = maxOf(
                item.lastChaptersRead,
                savedProgress?.lastChaptersRead ?: 0,
                readIndices.lastOrNull()?.plus(1) ?: 0,
            )
            val currentPos = savedProgress?.currentPosition ?: lastChapters.takeIf { it > 0 }?.minus(1)
            val isRead = (savedProgress?.isRead == true) || resolveIsRead(
                readType = readType,
                lastChaptersRead = lastChapters,
                totalChapters = cached.totalChapters,
                readChaptersCount = readIndices.size,
            )
            CategoryPackNovel(
                id = cached.id,
                source = cached.source,
                name = cached.name,
                apiName = cached.apiName,
                author = cached.author,
                poster = cached.poster,
                tags = cached.tags,
                rating = cached.rating,
                totalChapters = cached.totalChapters,
                cachedTime = cached.cachedTime,
                synopsis = cached.synopsis,
                posterHeaders = cached.posterHeaders,
                contentWarnings = cached.contentWarnings,
                genre = cached.genre,
                readType = readType,
                lastChaptersRead = lastChapters,
                currentPosition = currentPos,
                currentChapterTitle = savedProgress?.currentChapterTitle,
                currentScroll = savedProgress?.currentScroll,
                currentScrollChar = savedProgress?.currentScrollChar,
                readChapters = readIndices.takeIf { it.isNotEmpty() },
                readChaptersCount = readIndices.size,
                isRead = isRead,
                lastAccessMs = maxOf(item.timeOfPageOpened ?: 0L, savedProgress?.lastAccessMs ?: 0L),
                lastReadAtMs = savedProgress?.lastReadAtMs ?: 0L,
            )
        }
        return CategoryPack(
            app = "Novel Intent",
            schemaVersion = 2,
            categoryName = categoryName.trim().ifBlank { "Imported Category" },
            exportedAt = System.currentTimeMillis(),
            novels = entries,
        )
    }

    fun encodePack(pack: CategoryPack): String = mapper.writerWithDefaultPrettyPrinter().writeValueAsString(pack)

    fun decodePack(rawJson: String): CategoryPack {
        require(rawJson.isNotBlank()) { "Category file is empty." }
        val pack: CategoryPack = mapper.readValue(rawJson, CategoryPack::class.java)
        require(pack.categoryName.isNotBlank()) { "Category file is missing a category name." }
        return pack.copy(
            categoryName = pack.categoryName.trim().take(36),
            novels = pack.novels.filter { it.source.isNotBlank() && it.name.isNotBlank() && it.apiName.isNotBlank() },
        )
    }

    suspend fun writeShareablePackFile(
        context: Context,
        pack: CategoryPack,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "category_exports").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyy_MM_dd_HH_mm", Locale.US).format(Date())
            val safeName = sanitizeFileName(pack.categoryName)
            val file = File(dir, "NovelIntent_${safeName}_${stamp}.json")
            file.writeText(encodePack(pack), Charsets.UTF_8)
            file
        }
    }

    fun sharePackFile(context: Context, file: File, categoryName: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.provider",
            file,
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Novel Intent category: $categoryName")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Share '$categoryName' category")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    suspend fun writePackToUri(
        context: Context,
        uri: Uri,
        pack: CategoryPack,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = encodePack(pack)
            val out = context.contentResolver.openOutputStream(uri)
                ?: throw IllegalStateException("Could not open destination file for writing.")
            out.use { it.write(encoded.toByteArray(Charsets.UTF_8)) }
        }
    }

    /**
     * Imports a portable CategoryPack into the user's library, safely preserving
     * existing covers, metadata, reading progress, read chapter bitsets, and status assignments.
     */
    suspend fun importPackFromUri(
        context: Context,
        uri: Uri,
    ): Result<CategoryImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0L
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_IMPORT_BYTES) {
                        throw IllegalArgumentException("Category file exceeds 15 MB safety limit.")
                    }
                    out.write(buffer, 0, read)
                }
                out.toString("UTF-8")
            } ?: throw IllegalStateException("Could not read the selected category file.")

            val pack = decodePack(bytes)

            val currentCategories = LibraryCategoryStoreHelper.mergeAndOrderCategories(
                customJson = context.getKey<String>(DOWNLOAD_SETTINGS, LIBRARY_CUSTOM_CATEGORIES, "[]"),
                orderJson = context.getKey<String>(DOWNLOAD_SETTINGS, LIBRARY_CATEGORIES_ORDER, "[]"),
            )
            var assignments = LibraryCategoryStoreHelper.deserializeAssignments(
                context.getKey<String>(DOWNLOAD_SETTINGS, LIBRARY_CATEGORY_ASSIGNMENTS, "{}")
            )

            val existingCategory = currentCategories.firstOrNull {
                !it.isSystem && it.name.equals(pack.categoryName, ignoreCase = true)
            }
            val updatedCategories: List<LibraryCategory>
            val targetCategoryId: Int
            val createdCategory: Boolean

            if (existingCategory != null) {
                updatedCategories = currentCategories
                targetCategoryId = existingCategory.id
                createdCategory = false
            } else {
                val added = LibraryCategoryStoreHelper.addCategory(currentCategories, pack.categoryName)
                val newCat = added.lastOrNull { !it.isSystem && it.name.equals(pack.categoryName, ignoreCase = true) }
                    ?: throw IllegalStateException(
                        "Maximum of ${LibraryCategoryDefaults.MAX_CUSTOM_CATEGORIES} custom categories reached."
                    )
                updatedCategories = added
                targetCategoryId = newCat.id
                createdCategory = true
            }

            var importedCount = 0
            var mergedCount = 0
            var progressRestoredCount = 0
            val assignedIds = mutableListOf<Int>()

            for (entry in pack.novels) {
                val canonicalId = if (entry.id != 0) {
                    entry.id
                } else {
                    "${entry.apiName}|${entry.source}".hashCode()
                }
                val existing = context.getKey<ResultCached>(RESULT_BOOKMARK, canonicalId.toString())
                val incoming = ResultCached(
                    source = entry.source,
                    name = entry.name,
                    apiName = entry.apiName,
                    id = canonicalId,
                    author = entry.author,
                    poster = entry.poster,
                    tags = entry.tags,
                    rating = entry.rating,
                    totalChapters = entry.totalChapters.coerceAtLeast(1),
                    cachedTime = if (entry.cachedTime > 0L) entry.cachedTime else System.currentTimeMillis(),
                    synopsis = entry.synopsis,
                    posterHeaders = entry.posterHeaders,
                    contentWarnings = entry.contentWarnings,
                    genre = entry.genre,
                    slopStatus = null,
                )
                val merged = LibraryCategoryStoreHelper.mergeResultCached(existing, incoming)
                context.setKey(RESULT_BOOKMARK, canonicalId.toString(), merged)

                if (restoreReadingProgress(context, canonicalId, entry)) {
                    progressRestoredCount++
                }

                if (existing != null) mergedCount++ else importedCount++
                assignedIds.add(canonicalId)
            }

            assignments = LibraryCategoryStoreHelper.setNovelCategoryMembership(
                assignments = assignments,
                novelIds = assignedIds,
                categoryId = targetCategoryId,
                assigned = true,
            )

            context.setKey(
                DOWNLOAD_SETTINGS,
                LIBRARY_CUSTOM_CATEGORIES,
                LibraryCategoryStoreHelper.serializeCustomCategories(updatedCategories),
            )
            context.setKey(
                DOWNLOAD_SETTINGS,
                LIBRARY_CATEGORIES_ORDER,
                LibraryCategoryStoreHelper.serializeOrder(updatedCategories),
            )
            context.setKey(
                DOWNLOAD_SETTINGS,
                LIBRARY_CATEGORY_ASSIGNMENTS,
                LibraryCategoryStoreHelper.serializeAssignments(assignments),
            )
            BookDownloader2.categoriesChanged(Unit)

            CategoryImportResult(
                categoryName = pack.categoryName,
                categoryId = targetCategoryId,
                importedCount = importedCount,
                mergedExistingCount = mergedCount,
                createdCategory = createdCategory,
                progressRestoredCount = progressRestoredCount,
            )
        }
    }
}
