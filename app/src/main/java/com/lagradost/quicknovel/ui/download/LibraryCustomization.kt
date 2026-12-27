package com.lagradost.quicknovel.ui.download

import androidx.compose.runtime.Immutable
import com.fasterxml.jackson.core.type.TypeReference
import com.lagradost.quicknovel.DataStore.mapper
import com.lagradost.quicknovel.downloader.BookDownloadStatus
import com.lagradost.quicknovel.ui.ReadType
import com.lagradost.quicknovel.ui.common.ImmutableSearchResponse
import com.lagradost.quicknovel.util.ResultCached

@Immutable
enum class LibraryDisplayMode(val id: Int, val label: String) {
    List(0, "List"),
    Grid(1, "Grid"),
    CompactGrid(2, "Compact");

    fun next(): LibraryDisplayMode = when (this) {
        List -> Grid
        Grid -> CompactGrid
        CompactGrid -> List
    }

    companion object {
        fun from(id: Int): LibraryDisplayMode = entries.firstOrNull { it.id == id } ?: Grid
    }
}

@Immutable
enum class LibraryQuickFilter(val id: String, val label: String) {
    All("all", "All"),
    Unread("unread", "Unread"),
    Downloading("downloading", "Downloading"),
    Completed("completed", "Completed");

    companion object {
        fun from(id: String): LibraryQuickFilter = entries.firstOrNull { it.id == id } ?: All
    }
}

@Immutable
data class LibraryCategory(
    val id: Int,
    val name: String,
    val isSystem: Boolean = false,
    val readType: ReadType? = null,
)

object LibraryCategoryDefaults {
    const val NEONEXUS_CATEGORY_ID = -10
    const val DOWNLOADS_CATEGORY_ID = 0
    const val CUSTOM_CATEGORY_START_ID = 100
    const val MAX_CUSTOM_CATEGORIES = 32

    val systemBookmarkCategories: List<LibraryCategory> = listOf(
        LibraryCategory(ReadType.READING.prefValue, "Reading", isSystem = true, readType = ReadType.READING),
        LibraryCategory(ReadType.ON_HOLD.prefValue, "On Hold", isSystem = true, readType = ReadType.ON_HOLD),
        LibraryCategory(ReadType.PLAN_TO_READ.prefValue, "Plan to Read", isSystem = true, readType = ReadType.PLAN_TO_READ),
        LibraryCategory(ReadType.COMPLETED.prefValue, "Completed", isSystem = true, readType = ReadType.COMPLETED),
        LibraryCategory(ReadType.DROPPED.prefValue, "Dropped", isSystem = true, readType = ReadType.DROPPED),
    )

    val allSystemCategories: List<LibraryCategory> = listOf(
        LibraryCategory(DOWNLOADS_CATEGORY_ID, "Downloads", isSystem = true, readType = null),
    ) + systemBookmarkCategories
}

object LibraryCategoryStoreHelper {
    private data class SerializedCustomCategory(val id: Int, val name: String)

    fun serializeCustomCategories(categories: List<LibraryCategory>): String {
        val custom = categories.filter { !it.isSystem }.map { SerializedCustomCategory(it.id, it.name) }
        return mapper.writeValueAsString(custom)
    }

    fun deserializeCustomCategories(json: String?): List<LibraryCategory> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val parsed: List<SerializedCustomCategory> =
                mapper.readValue(json, object : TypeReference<List<SerializedCustomCategory>>() {})
            parsed
                .filter { it.id >= LibraryCategoryDefaults.CUSTOM_CATEGORY_START_ID && it.name.isNotBlank() }
                .distinctBy { it.id }
                .map { LibraryCategory(id = it.id, name = it.name.trim(), isSystem = false, readType = null) }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun serializeOrder(categories: List<LibraryCategory>): String {
        return mapper.writeValueAsString(
            categories.filter { it.id != LibraryCategoryDefaults.NEONEXUS_CATEGORY_ID }.map { it.id }
        )
    }

    fun mergeAndOrderCategories(
        customJson: String?,
        orderJson: String?,
    ): List<LibraryCategory> {
        val custom = deserializeCustomCategories(customJson)
        val combined = LibraryCategoryDefaults.allSystemCategories + custom
        if (orderJson.isNullOrBlank()) return combined
        val order = try {
            mapper.readValue(orderJson, object : TypeReference<List<Int>>() {})
        } catch (_: Throwable) {
            emptyList()
        }
        if (order.isEmpty()) return combined
        val orderIndex = order.withIndex().associate { (index, id) -> id to index }
        // Keep Downloads pinned at index 0 for predictable downloader tab behavior.
        val downloads = combined.first()
        val rest = combined.drop(1).sortedWith(
            compareBy<LibraryCategory> { orderIndex[it.id] ?: Int.MAX_VALUE }
                .thenBy { if (it.isSystem) 0 else 1 }
                .thenBy { it.id }
        )
        return listOf(downloads) + rest
    }

    fun serializeAssignments(assignments: Map<Int, Set<Int>>): String {
        val clean = assignments
            .filterValues { it.isNotEmpty() }
            .mapKeys { it.key.toString() }
            .mapValues { it.value.toList().sorted() }
        return mapper.writeValueAsString(clean)
    }

    fun deserializeAssignments(json: String?): Map<Int, Set<Int>> {
        if (json.isNullOrBlank()) return emptyMap()
        return try {
            val raw: Map<String, List<Int>> =
                mapper.readValue(json, object : TypeReference<Map<String, List<Int>>>() {})
            val result = linkedMapOf<Int, Set<Int>>()
            for ((catIdStr, novelIds) in raw) {
                val catId = catIdStr.toIntOrNull() ?: continue
                val set = novelIds.toSet()
                if (set.isNotEmpty()) {
                    result[catId] = set
                }
            }
            result
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    fun addCategory(
        current: List<LibraryCategory>,
        rawName: String,
    ): List<LibraryCategory> {
        val trimmed = rawName.trim().take(36)
        if (trimmed.isBlank()) return current
        if (current.count { !it.isSystem } >= LibraryCategoryDefaults.MAX_CUSTOM_CATEGORIES) return current
        if (current.any { !it.isSystem && it.name.equals(trimmed, ignoreCase = true) }) return current
        val nextId = ((current.maxOfOrNull { it.id } ?: (LibraryCategoryDefaults.CUSTOM_CATEGORY_START_ID - 1)) + 1)
            .coerceAtLeast(LibraryCategoryDefaults.CUSTOM_CATEGORY_START_ID)
        return current + LibraryCategory(id = nextId, name = trimmed, isSystem = false)
    }

    fun renameCategory(
        current: List<LibraryCategory>,
        categoryId: Int,
        rawName: String,
    ): List<LibraryCategory> {
        val trimmed = rawName.trim().take(36)
        if (trimmed.isBlank()) return current
        return current.map { cat ->
            if (!cat.isSystem && cat.id == categoryId) cat.copy(name = trimmed) else cat
        }
    }

    fun deleteCategory(
        current: List<LibraryCategory>,
        assignments: Map<Int, Set<Int>>,
        categoryId: Int,
    ): Pair<List<LibraryCategory>, Map<Int, Set<Int>>> {
        val target = current.firstOrNull { it.id == categoryId } ?: return current to assignments
        if (target.isSystem) return current to assignments
        val updatedCategories = current.filterNot { it.id == categoryId }
        val updatedAssignments = assignments.toMutableMap().apply { remove(categoryId) }
        return updatedCategories to updatedAssignments
    }

    fun moveCategory(
        current: List<LibraryCategory>,
        categoryId: Int,
        delta: Int,
    ): List<LibraryCategory> {
        if (categoryId == LibraryCategoryDefaults.NEONEXUS_CATEGORY_ID) return current
        val index = current.indexOfFirst { it.id == categoryId }
        // Keep Downloads tab pinned at index 0.
        if (index <= 0) return current
        val maxMovableIndex = current.indexOfLast { it.id != LibraryCategoryDefaults.NEONEXUS_CATEGORY_ID }
            .coerceAtLeast(1)
        val targetIndex = (index + delta).coerceIn(1, maxMovableIndex)
        if (targetIndex == index) return current
        val mutable = current.toMutableList()
        val item = mutable.removeAt(index)
        mutable.add(targetIndex, item)
        return mutable
    }

    fun setNovelCategoryMembership(
        assignments: Map<Int, Set<Int>>,
        novelIds: Collection<Int>,
        categoryId: Int,
        assigned: Boolean,
    ): Map<Int, Set<Int>> {
        if (novelIds.isEmpty()) return assignments
        val mutable = assignments.toMutableMap()
        val existing = mutable[categoryId].orEmpty().toMutableSet()
        if (assigned) {
            existing.addAll(novelIds)
        } else {
            existing.removeAll(novelIds.toSet())
        }
        if (existing.isEmpty()) {
            mutable.remove(categoryId)
        } else {
            mutable[categoryId] = existing
        }
        return mutable
    }

    fun removeNovelsFromAllCategories(
        assignments: Map<Int, Set<Int>>,
        novelIds: Collection<Int>,
    ): Map<Int, Set<Int>> {
        if (novelIds.isEmpty() || assignments.isEmpty()) return assignments
        val targetSet = novelIds.toSet()
        val mutable = LinkedHashMap<Int, Set<Int>>(assignments.size)
        for ((catId, members) in assignments) {
            val remaining = members - targetSet
            if (remaining.isNotEmpty()) {
                mutable[catId] = remaining
            }
        }
        return mutable
    }

    fun moveNovelsBetweenCategories(
        assignments: Map<Int, Set<Int>>,
        novelIds: Collection<Int>,
        fromCategoryId: Int?,
        toCategoryId: Int,
    ): Map<Int, Set<Int>> {
        if (novelIds.isEmpty()) return assignments
        var next = assignments
        if (fromCategoryId != null && fromCategoryId != toCategoryId) {
            next = setNovelCategoryMembership(
                assignments = next,
                novelIds = novelIds,
                categoryId = fromCategoryId,
                assigned = false,
            )
        }
        return setNovelCategoryMembership(
            assignments = next,
            novelIds = novelIds,
            categoryId = toCategoryId,
            assigned = true,
        )
    }

    fun isNovelReferencedInCategories(
        assignments: Map<Int, Set<Int>>,
        novelId: Int,
    ): Boolean = assignments.values.any { novelId in it }

    fun applyQuickAndSourceFilters(
        items: List<ImmutableSearchResponse>,
        quickFilter: LibraryQuickFilter,
        sourceFilter: String?,
    ): List<ImmutableSearchResponse> {
        if (quickFilter == LibraryQuickFilter.All && sourceFilter == null) return items
        return items.filter { item ->
            val matchesSource = sourceFilter == null || item.apiName == sourceFilter
            val matchesQuick = when (quickFilter) {
                LibraryQuickFilter.All -> true
                LibraryQuickFilter.Unread -> {
                    val total = item.chapters ?: item.downloadState?.downloadedChapters?.length() ?: 0
                    item.lastChaptersRead == 0 || (total > 0 && item.lastChaptersRead < total)
                }
                LibraryQuickFilter.Downloading -> {
                    val status = item.downloadState?.downloadStatus
                    item.generating || status == BookDownloadStatus.Downloading || status == BookDownloadStatus.Pending
                }
                LibraryQuickFilter.Completed -> {
                    val chapters = item.chapters ?: 0
                    val doneByReading = chapters > 0 && item.lastChaptersRead >= chapters
                    val doneByDownload = item.downloadState?.downloadStatus == BookDownloadStatus.Done &&
                        (item.downloadPercentage ?: 0f) >= 0.99f
                    doneByReading || doneByDownload
                }
            }
            matchesSource && matchesQuick
        }
    }

    /**
     * Merges updated novel metadata into an existing cached entry without ever
     * overwriting valid cover art, titles, authors, synopses, or tags with blanks.
     */
    fun mergeResultCached(existing: ResultCached?, incoming: ResultCached): ResultCached {
        if (existing == null) return incoming
        return incoming.copy(
            source = incoming.source.ifBlank { existing.source },
            name = incoming.name.ifBlank { existing.name },
            apiName = incoming.apiName.ifBlank { existing.apiName },
            author = incoming.author?.takeIf { it.isNotBlank() } ?: existing.author,
            poster = incoming.poster?.takeIf { it.isNotBlank() } ?: existing.poster,
            posterHeaders = incoming.posterHeaders?.takeIf { it.isNotEmpty() } ?: existing.posterHeaders,
            tags = incoming.tags?.takeIf { it.isNotEmpty() } ?: existing.tags,
            rating = incoming.rating?.takeIf { it > 0 } ?: existing.rating,
            totalChapters = maxOf(incoming.totalChapters, existing.totalChapters),
            cachedTime = maxOf(incoming.cachedTime, existing.cachedTime),
            synopsis = incoming.synopsis?.takeIf { it.isNotBlank() } ?: existing.synopsis,
            contentWarnings = incoming.contentWarnings?.takeIf { it.isNotEmpty() } ?: existing.contentWarnings,
            genre = incoming.genre?.takeIf { it.isNotEmpty() } ?: existing.genre,
            slopStatus = incoming.slopStatus ?: existing.slopStatus,
        )
    }
}
