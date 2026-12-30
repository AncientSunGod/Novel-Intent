package com.lagradost.quicknovel.util

import android.content.Context
import androidx.compose.runtime.Immutable
import com.lagradost.quicknovel.BaseApplication.Companion.getKey
import com.lagradost.quicknovel.BaseApplication.Companion.getKeys
import com.lagradost.quicknovel.BaseApplication.Companion.removeKey
import com.lagradost.quicknovel.BaseApplication.Companion.setKey
import com.lagradost.quicknovel.BookDownloader2
import com.lagradost.quicknovel.BookDownloader2Helper
import com.lagradost.quicknovel.DOWNLOAD_EPUB_LAST_ACCESS
import com.lagradost.quicknovel.DOWNLOAD_SETTINGS
import com.lagradost.quicknovel.EPUB_BITSET_POSITION
import com.lagradost.quicknovel.EPUB_CURRENT_POSITION
import com.lagradost.quicknovel.EPUB_CURRENT_POSITION_CHAPTER
import com.lagradost.quicknovel.EPUB_CURRENT_POSITION_READ_AT
import com.lagradost.quicknovel.EPUB_CURRENT_POSITION_SCROLL
import com.lagradost.quicknovel.EPUB_CURRENT_POSITION_SCROLL_CHAR
import com.lagradost.quicknovel.EPUB_CURRENT_VISUAL_POSITION
import com.lagradost.quicknovel.ErrorLoadingException
import com.lagradost.quicknovel.HISTORY_FOLDER
import com.lagradost.quicknovel.LIBRARY_CATEGORY_ASSIGNMENTS
import com.lagradost.quicknovel.RESULT_BOOKMARK
import com.lagradost.quicknovel.RESULT_BOOKMARK_STATE
import com.lagradost.quicknovel.StreamResponse
import com.lagradost.quicknovel.ui.download.LibraryCategoryStoreHelper
import com.lagradost.quicknovel.ui.download.NeoNexusPackStore
import com.lagradost.quicknovel.updates.UpdateCenterStore
import com.lagradost.quicknovel.util.Apis.Companion.getApiSettings
import com.lagradost.quicknovel.util.Apis.Companion.resolveApi
import com.lagradost.quicknovel.util.Apis.Companion.resolveRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import me.xdrop.fuzzywuzzy.FuzzySearch
import java.net.URI
import java.util.BitSet

@Immutable
data class MigrationCandidate(
    val apiName: String,
    val lang: String,
    val title: String,
    val url: String,
    val posterUrl: String?,
    val matchScore: Int,
)

@Immutable
data class MigrationResult(
    val newId: Int,
    val newApiName: String,
    val newUrl: String,
    val newName: String,
    val totalChapters: Int,
    val matchedChapterIndex: Int?,
    val removedOldEntry: Boolean,
)

@Immutable
data class BulkMigrationSource(
    val sourceId: Int,
    val sourceApiName: String,
    val sourceUrl: String,
    val sourceName: String,
    val sourcePosterUrl: String?,
)

enum class BulkMigrationStatus {
    Pending,
    Searching,
    Matched,
    NoMatch,
    Migrating,
    Migrated,
    Failed,
    Skipped,
}

@Immutable
data class BulkMigrationEntry(
    val source: BulkMigrationSource,
    val status: BulkMigrationStatus = BulkMigrationStatus.Pending,
    val candidates: List<MigrationCandidate> = emptyList(),
    val selectedCandidateIndex: Int = 0,
    val includeInMigration: Boolean = false,
    val resultSummary: String? = null,
    val error: String? = null,
) {
    val selectedCandidate: MigrationCandidate?
        get() = candidates.getOrNull(selectedCandidateIndex)
}

object ProviderMigrationHelper {
    private val migrationWriteMutex = Mutex()
    private val CHAPTER_NUM_REGEX = Regex("""(?:chapter|ch\.?)\s*(\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
    private val TRAILING_NUM_REGEX = Regex("""\b(\d+(?:\.\d+)?)\b""")
    private const val SEARCH_TIMEOUT_MS = 10_000L
    private const val LOAD_TIMEOUT_MS = 45_000L
    private const val MAX_CONCURRENT_SEARCHES = 6

    /**
     * Resolves a human-readable novel title even when the original provider is down or blocked.
     */
    fun resolveSourceTitle(
        url: String,
        apiName: String?,
        loadedTitle: String?,
        sourceId: Int?,
    ): String {
        if (!loadedTitle.isNullOrBlank()) return loadedTitle.trim()

        if (sourceId != null) {
            getKey<ResultCached>(RESULT_BOOKMARK, sourceId.toString())?.name
                ?.takeIf { it.isNotBlank() }?.let { return it.trim() }
            getKey<ResultCached>(HISTORY_FOLDER, sourceId.toString())?.name
                ?.takeIf { it.isNotBlank() }?.let { return it.trim() }
        }

        val normalizedUrl = url.substringBefore("?").substringBefore("#").trimEnd('/')
        val cachedMatch = sequence {
            getKeys(RESULT_BOOKMARK)?.forEach { key ->
                getKey<ResultCached>(key)?.let { yield(it) }
            }
            getKeys(HISTORY_FOLDER)?.forEach { key ->
                getKey<ResultCached>(key)?.let { yield(it) }
            }
        }.firstOrNull { cached ->
            cached.source.substringBefore("?").substringBefore("#").trimEnd('/') == normalizedUrl &&
                (apiName.isNullOrBlank() || cached.apiName == apiName)
        }
        if (cachedMatch != null && cachedMatch.name.isNotBlank()) return cachedMatch.name.trim()

        // Fallback: turn the URL slug into a searchable title.
        val path = runCatching { URI(normalizedUrl).path }.getOrNull().orEmpty()
        val slug = path.trim('/').split('/').lastOrNull()
            ?.removeSuffix(".html")
            ?.replace(SLUG_SEPARATOR_REGEX, " ")
            ?.trim()
            .orEmpty()
        return slug
    }

    private val SLUG_SEPARATOR_REGEX = Regex("[-_]+")

    /**
     * Resolves the stored novel id from URL/apiName caches when the source failed to load.
     */
    fun resolveSourceId(
        url: String,
        apiName: String?,
        knownId: Int?,
    ): Int? {
        if (knownId != null) return knownId
        val normalizedUrl = url.substringBefore("?").substringBefore("#").trimEnd('/')
        val fromCache = sequence {
            getKeys(RESULT_BOOKMARK)?.forEach { key ->
                getKey<ResultCached>(key)?.let { yield(it) }
            }
            getKeys(HISTORY_FOLDER)?.forEach { key ->
                getKey<ResultCached>(key)?.let { yield(it) }
            }
        }.firstOrNull { cached ->
            cached.source.substringBefore("?").substringBefore("#").trimEnd('/') == normalizedUrl &&
                (apiName.isNullOrBlank() || cached.apiName == apiName)
        }
        return fromCache?.id
    }

    fun availableDestinationProviders(
        context: Context,
        excludeApiName: String?,
    ): List<String> {
        val resolvedExclude = resolveApi(excludeApiName)?.name ?: excludeApiName
        val enabledNames = runCatching { context.getApiSettings() }.getOrNull()
        val activeApis = Apis.apis.filter { api ->
            api.name != resolvedExclude && (enabledNames.isNullOrEmpty() || api.name in enabledNames)
        }
        val pool = activeApis.ifEmpty { Apis.apis.filter { it.name != resolvedExclude } }
        return pool.map { it.name }.sorted()
    }

    suspend fun searchCandidates(
        context: Context,
        query: String,
        excludeApiName: String?,
        excludeUrl: String?,
        targetApiFilter: String? = null,
    ): List<MigrationCandidate> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()

        val resolvedExclude = resolveApi(excludeApiName)?.name ?: excludeApiName
        val enabledNames = runCatching { context.getApiSettings() }.getOrNull()
        val apisToQuery = if (!targetApiFilter.isNullOrBlank()) {
            listOfNotNull(resolveApi(targetApiFilter))
        } else {
            val enabled = Apis.apis.filter { api ->
                api.name != resolvedExclude && (enabledNames.isNullOrEmpty() || api.name in enabledNames)
            }
            enabled.ifEmpty { Apis.apis.filter { it.name != resolvedExclude } }
        }

        val normalizedExcludeUrl = excludeUrl?.substringBefore("?")?.substringBefore("#")?.trimEnd('/')
        val semaphore = Semaphore(MAX_CONCURRENT_SEARCHES)

        coroutineScope {
            apisToQuery.map { api ->
                async {
                    semaphore.withPermit {
                        val results = runCatching {
                            withTimeoutOrNull(SEARCH_TIMEOUT_MS) {
                                api.search(trimmed)
                            }.orEmpty()
                        }.getOrDefault(emptyList())

                        results.mapNotNull { item ->
                            val cleanItemUrl = item.url.substringBefore("?").substringBefore("#").trimEnd('/')
                            if (api.name == excludeApiName && cleanItemUrl == normalizedExcludeUrl) {
                                return@mapNotNull null
                            }
                            val score = FuzzySearch.tokenSetRatio(
                                trimmed.lowercase(),
                                item.name.lowercase(),
                            )
                            MigrationCandidate(
                                apiName = api.name,
                                lang = api.lang,
                                title = item.name.trim(),
                                url = item.url,
                                posterUrl = item.posterUrl,
                                matchScore = score,
                            )
                        }
                            .sortedByDescending { it.matchScore }
                            .take(if (targetApiFilter.isNullOrBlank()) 4 else 15)
                    }
                }
            }.awaitAll()
        }.flatten()
            .distinctBy { "${it.apiName}|${it.url}" }
            .sortedWith(compareByDescending<MigrationCandidate> { it.matchScore }.thenBy { it.apiName })
    }

    internal fun extractChapterNumber(title: String?): Double? {
        if (title.isNullOrBlank()) return null
        val match = CHAPTER_NUM_REGEX.find(title) ?: TRAILING_NUM_REGEX.find(title)
        return match?.groupValues?.getOrNull(1)?.toDoubleOrNull()
    }

    internal fun matchChapterIndex(
        oldChapterTitle: String?,
        oldIndex: Int?,
        targetChapterTitles: List<String>,
    ): Int? {
        if (targetChapterTitles.isEmpty()) return null
        val oldNum = extractChapterNumber(oldChapterTitle)
        if (oldNum != null) {
            val exactIdx = targetChapterTitles.indexOfFirst { title ->
                val targetNum = extractChapterNumber(title)
                targetNum != null && kotlin.math.abs(targetNum - oldNum) < 0.0001
            }
            if (exactIdx >= 0) return exactIdx
        }
        if (!oldChapterTitle.isNullOrBlank()) {
            var bestIdx = -1
            var bestScore = 0
            targetChapterTitles.forEachIndexed { idx, title ->
                val score = FuzzySearch.tokenSetRatio(
                    oldChapterTitle.lowercase(),
                    title.lowercase(),
                )
                if (score > bestScore) {
                    bestScore = score
                    bestIdx = idx
                }
            }
            if (bestIdx >= 0 && bestScore >= 78) return bestIdx
        }
        if (oldIndex != null && oldIndex >= 0) {
            return oldIndex.coerceIn(0, targetChapterTitles.lastIndex)
        }
        return null
    }

    /**
     * Performs a full non-destructive or move migration from the old provider entry
     * to the chosen destination novel, preserving bookmarks, custom categories,
     * reading progress, scroll position, read chapter markers, history, and update follow state.
     */
    suspend fun executeMigration(
        context: Context,
        sourceApiName: String?,
        sourceUrl: String,
        sourceId: Int?,
        sourceName: String?,
        targetApiName: String,
        targetUrl: String,
        fallbackPosterUrl: String? = null,
        removeOldSource: Boolean = true,
        notifyListeners: Boolean = true,
        targetPackId: String? = null,
    ): MigrationResult = withContext(Dispatchers.IO) {
        val targetRepo = resolveRepository(targetApiName, targetUrl)
            ?: throw ErrorLoadingException("Provider '$targetApiName' is not available.")

        val loadedResponse = withTimeoutOrNull(LOAD_TIMEOUT_MS) {
            targetRepo.load(targetUrl)
        } ?: throw ErrorLoadingException("Timed out loading novel from $targetApiName.")

        val stream = when (loadedResponse) {
            is com.lagradost.quicknovel.mvvm.Resource.Success -> loadedResponse.value as? StreamResponse
                ?: throw ErrorLoadingException("$targetApiName returned an unsupported novel format.")
            is com.lagradost.quicknovel.mvvm.Resource.Failure ->
                throw ErrorLoadingException(loadedResponse.errorString.ifBlank { "Failed to load novel from $targetApiName." })
            else -> throw ErrorLoadingException("Failed to load novel from $targetApiName.")
        }

        val resolvedSourceId = resolveSourceId(sourceUrl, sourceApiName, sourceId)
        val newId = BookDownloader2Helper.generateId(stream, targetApiName)
        val (matchedIndex, oldCategories, removedOld) = migrationWriteMutex.withLock {
            val oldBookmarkCached = resolvedSourceId?.let { getKey<ResultCached>(RESULT_BOOKMARK, it.toString()) }
            val oldBookmarkState = resolvedSourceId?.let { getKey<Int>(RESULT_BOOKMARK_STATE, it.toString()) }
            val oldHistoryCached = resolvedSourceId?.let { getKey<ResultCached>(HISTORY_FOLDER, it.toString()) }
            val resolvedSourceName = sourceName?.takeIf { it.isNotBlank() }
                ?: oldBookmarkCached?.name
                ?: oldHistoryCached?.name

            val newPoster = stream.posterUrl?.takeIf { it.isNotBlank() }
                ?: fallbackPosterUrl?.takeIf { it.isNotBlank() }
                ?: oldBookmarkCached?.poster?.takeIf { it.isNotBlank() }
                ?: oldHistoryCached?.poster?.takeIf { it.isNotBlank() }

            val targetTitles = stream.data.map { it.name }
            val oldIndex = resolvedSourceName?.let { getKey<Int>(EPUB_CURRENT_POSITION, it) }
            val oldChapterTitle = resolvedSourceName?.let { getKey<String>(EPUB_CURRENT_POSITION_CHAPTER, it) }
            val matchedIdx = matchChapterIndex(oldChapterTitle, oldIndex, targetTitles)

            // 1. Reading progress & scroll position
            if (matchedIdx != null) {
                setKey(EPUB_CURRENT_POSITION, stream.name, matchedIdx)
                setKey(EPUB_CURRENT_POSITION_CHAPTER, stream.name, targetTitles[matchedIdx])
                setKey(EPUB_CURRENT_POSITION_READ_AT, "${stream.name}/$matchedIdx", System.currentTimeMillis())
                if (resolvedSourceName != null) {
                    getKey<Int>(EPUB_CURRENT_POSITION_SCROLL, resolvedSourceName)?.let {
                        setKey(EPUB_CURRENT_POSITION_SCROLL, stream.name, it)
                    }
                    getKey<Int>(EPUB_CURRENT_POSITION_SCROLL_CHAR, resolvedSourceName)?.let {
                        setKey(EPUB_CURRENT_POSITION_SCROLL_CHAR, stream.name, it)
                    }
                }
            }
            if (resolvedSourceId != null) {
                getKey<Int>(EPUB_CURRENT_VISUAL_POSITION, resolvedSourceId.toString())?.let {
                    setKey(EPUB_CURRENT_VISUAL_POSITION, newId.toString(), it)
                }
                getKey<Long>(DOWNLOAD_EPUB_LAST_ACCESS, resolvedSourceId.toString())?.let {
                    setKey(DOWNLOAD_EPUB_LAST_ACCESS, newId.toString(), it)
                }
                val oldBitSet = getKey<ByteArray>(EPUB_BITSET_POSITION, resolvedSourceId.toString())
                if (oldBitSet != null) {
                    setKey(EPUB_BITSET_POSITION, newId.toString(), oldBitSet)
                } else if (matchedIdx != null && matchedIdx > 0) {
                    val readSet = BitSet(matchedIdx)
                    readSet.set(0, matchedIdx)
                    setKey(EPUB_BITSET_POSITION, newId.toString(), readSet.toByteArray())
                }
            }

            // 2. Build preserved ResultCached metadata (never drops cover!)
            val now = System.currentTimeMillis()
            val newBookmarkCached = ResultCached(
                source = targetUrl,
                name = stream.name,
                apiName = targetApiName,
                id = newId,
                author = stream.author ?: oldBookmarkCached?.author ?: oldHistoryCached?.author,
                poster = newPoster,
                tags = stream.tags ?: oldBookmarkCached?.tags ?: oldHistoryCached?.tags,
                rating = stream.rating ?: oldBookmarkCached?.rating ?: oldHistoryCached?.rating,
                totalChapters = stream.data.size,
                cachedTime = oldBookmarkCached?.cachedTime ?: now,
                synopsis = stream.synopsis ?: oldBookmarkCached?.synopsis ?: oldHistoryCached?.synopsis,
                posterHeaders = stream.posterHeaders ?: oldBookmarkCached?.posterHeaders,
                contentWarnings = oldBookmarkCached?.contentWarnings,
                genre = stream.tags ?: oldBookmarkCached?.genre,
                slopStatus = oldBookmarkCached?.slopStatus,
            )

            // 3. Migrate custom category assignments (e.g., "Good ones", "Tomorrow", etc.)
            val assignments = LibraryCategoryStoreHelper.deserializeAssignments(
                getKey<String>(DOWNLOAD_SETTINGS, LIBRARY_CATEGORY_ASSIGNMENTS, "{}")
            )
            val categoriesForOld = if (resolvedSourceId != null) {
                assignments.filterValues { resolvedSourceId in it }.keys
            } else {
                emptySet()
            }
            var updatedAssignments = assignments
            if (categoriesForOld.isNotEmpty()) {
                categoriesForOld.forEach { catId ->
                    updatedAssignments = LibraryCategoryStoreHelper.setNovelCategoryMembership(
                        assignments = updatedAssignments,
                        novelIds = listOf(newId),
                        categoryId = catId,
                        assigned = true,
                    )
                }
                if (removeOldSource && resolvedSourceId != null && resolvedSourceId != newId) {
                    categoriesForOld.forEach { catId ->
                        updatedAssignments = LibraryCategoryStoreHelper.setNovelCategoryMembership(
                            assignments = updatedAssignments,
                            novelIds = listOf(resolvedSourceId),
                            categoryId = catId,
                            assigned = false,
                        )
                    }
                }
                setKey(
                    DOWNLOAD_SETTINGS,
                    LIBRARY_CATEGORY_ASSIGNMENTS,
                    LibraryCategoryStoreHelper.serializeAssignments(updatedAssignments),
                )
            }

            // 4. Migrate bookmark state & metadata
            val hasBookmark = oldBookmarkState != null || oldBookmarkCached != null || categoriesForOld.isNotEmpty()
            if (hasBookmark) {
                if (oldBookmarkState != null) {
                    setKey(RESULT_BOOKMARK_STATE, newId.toString(), oldBookmarkState)
                }
                setKey(RESULT_BOOKMARK, newId.toString(), newBookmarkCached)
            }

            // 5. Migrate history entry
            if (oldHistoryCached != null) {
                setKey(
                    HISTORY_FOLDER,
                    newId.toString(),
                    newBookmarkCached.copy(cachedTime = oldHistoryCached.cachedTime),
                )
            }

            // 6. Transfer Update Center follow status
            if (!sourceApiName.isNullOrBlank()) {
                val wasFollowed = runCatching {
                    UpdateCenterStore.isFollowed(context, sourceApiName, sourceUrl)
                }.getOrDefault(false)
                if (wasFollowed) {
                    runCatching {
                        UpdateCenterStore.followNovel(
                            context = context,
                            url = targetUrl,
                            apiName = targetApiName,
                            name = stream.name,
                            posterUrl = newPoster,
                            chapterCount = stream.data.size,
                            latestChapter = stream.data.lastOrNull()?.name,
                        )
                        if (removeOldSource && (sourceApiName != targetApiName || sourceUrl != targetUrl)) {
                            UpdateCenterStore.unfollowNovel(context, sourceApiName, sourceUrl)
                        }
                    }
                }
            }

            // 7. Remove old broken source entry when requested
            val didRemoveOld = removeOldSource && resolvedSourceId != null && resolvedSourceId != newId
            if (didRemoveOld && resolvedSourceId != null) {
                removeKey(RESULT_BOOKMARK_STATE, resolvedSourceId.toString())
                removeKey(RESULT_BOOKMARK, resolvedSourceId.toString())
                removeKey(HISTORY_FOLDER, resolvedSourceId.toString())
            }

            Triple(matchedIdx, categoriesForOld, didRemoveOld)
        }

        val migrationResult = MigrationResult(
            newId = newId,
            newApiName = targetRepo.api.name,
            newUrl = targetUrl,
            newName = stream.name,
            totalChapters = stream.data.size,
            matchedChapterIndex = matchedIndex,
            removedOldEntry = removedOld,
        )

        val didChangePack = runCatching {
            val previousPacks = NeoNexusPackStore.loadPacks(context)
            val migratedPoster = getKey<ResultCached>(RESULT_BOOKMARK, newId.toString())?.poster
                ?: fallbackPosterUrl
            val updatedPacks = NeoNexusPackStore.replaceNovelAcrossPacks(
                context = context,
                sourceId = resolvedSourceId ?: sourceId,
                sourceUrl = sourceUrl,
                sourceApiName = sourceApiName,
                migration = migrationResult,
                newPoster = migratedPoster,
                targetPackId = targetPackId,
            )
            updatedPacks != previousPacks
        }.getOrDefault(false)

        // Refresh Library, Bookmarks & Categories live without app restart
        if (notifyListeners) {
            BookDownloader2.bookmarkChanged(newId)
            if (removedOld && resolvedSourceId != null) {
                BookDownloader2.bookmarkChanged(resolvedSourceId)
            }
            if (oldCategories.isNotEmpty() || didChangePack) {
                BookDownloader2.categoriesChanged(Unit)
            }
        }

        migrationResult
    }

    /**
     * Searches candidate matches for a single novel within a batch migration job.
     */
    suspend fun searchCandidatesForBatch(
        context: Context,
        source: BulkMigrationSource,
        targetApiFilter: String? = null,
    ): List<MigrationCandidate> {
        if (!targetApiFilter.isNullOrBlank() && targetApiFilter == source.sourceApiName) {
            return emptyList()
        }
        val query = resolveSourceTitle(
            url = source.sourceUrl,
            apiName = source.sourceApiName,
            loadedTitle = source.sourceName,
            sourceId = source.sourceId,
        )
        if (query.isBlank()) return emptyList()
        return searchCandidates(
            context = context,
            query = query,
            excludeApiName = source.sourceApiName,
            excludeUrl = source.sourceUrl,
            targetApiFilter = targetApiFilter,
        ).take(8)
    }
}
