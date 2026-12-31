package com.lagradost.quicknovel.updates

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import com.lagradost.quicknovel.BookDownloader2Helper.IMPORT_SOURCE
import com.lagradost.quicknovel.BookDownloader2Helper.IMPORT_SOURCE_PDF
import com.lagradost.quicknovel.DataStore
import com.lagradost.quicknovel.DataStore.getKey
import com.lagradost.quicknovel.DataStore.getKeys
import com.lagradost.quicknovel.EpubResponse
import com.lagradost.quicknovel.LoadResponse
import com.lagradost.quicknovel.RESULT_BOOKMARK
import com.lagradost.quicknovel.RESULT_BOOKMARK_STATE
import com.lagradost.quicknovel.StreamResponse
import com.lagradost.quicknovel.downloader.BookState
import com.lagradost.quicknovel.mvvm.logError
import com.lagradost.quicknovel.util.ResultCached
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@Immutable
data class ChapterSnapshotItem(
    val url: String = "",
    val title: String = "",
)

@Immutable
data class ChapterDiffSummary(
    val uniqueCount: Int = 0,
    val newChapterCount: Int = 0,
    val changedTitleCount: Int = 0,
    val missingChapterCount: Int = 0,
    val duplicateChapterCount: Int = 0,
    val reorderedOnly: Boolean = false,
)

@Immutable
data class FollowedNovel(
    val key: String = "",
    val url: String = "",
    val apiName: String = "",
    val name: String = "",
    val posterUrl: String? = null,
    val lastKnownChapterCount: Int = 0,
    val lastKnownLatestChapter: String? = null,
    val notifyEnabled: Boolean = true,
    val isMuted: Boolean = false,
    val addedAtMs: Long = 0L,
    val lastCheckedAtMs: Long? = null,
    val lastSuccessfulCheckAtMs: Long? = null,
    val lastUpdatedAtMs: Long? = null,
    val lastError: String? = null,
    val knownChapterFingerprints: List<String> = emptyList(),
    val knownChapterTitles: Map<String, String> = emptyMap(),
    val missingChapterCount: Int = 0,
    val changedTitleCount: Int = 0,
    val duplicateChapterCount: Int = 0,
    val lastNotifiedEntryId: String? = null,
)

@Immutable
data class ChapterUpdateEntry(
    val id: String = "",
    val novelKey: String = "",
    val novelUrl: String = "",
    val apiName: String = "",
    val novelName: String = "",
    val posterUrl: String? = null,
    val previousCount: Int = 0,
    val newCount: Int = 0,
    val addedCount: Int = 0,
    val latestChapterName: String? = null,
    val latestChapterUrl: String? = null,
    val detectedAtMs: Long = 0L,
    val isRead: Boolean = false,
    val isDismissed: Boolean = false,
)

@Immutable
data class UpdateCheckStatus(
    val isRunning: Boolean = false,
    val lastRunAtMs: Long? = null,
    val lastCompletedAtMs: Long? = null,
    val totalChecked: Int = 0,
    val succeededCount: Int = 0,
    val failedCount: Int = 0,
    val newChaptersFound: Int = 0,
    val lastError: String? = null,
)

@Immutable
data class UpdateCenterSnapshot(
    val followed: List<FollowedNovel> = emptyList(),
    val entries: List<ChapterUpdateEntry> = emptyList(),
    val status: UpdateCheckStatus = UpdateCheckStatus(),
    val optOutKeys: Set<String> = emptySet(),
) {
    val unreadCount: Int
        get() = entries.count { !it.isRead && !it.isDismissed }
}

data class CheckApplyResult(
    val snapshot: UpdateCenterSnapshot,
    val emittedEntry: ChapterUpdateEntry?,
)

object UpdateCenterEngine {
    private const val MAX_TRACKED_FINGERPRINTS = 4000
    private const val MAX_TRACKED_TITLES = 250

    fun novelKey(apiName: String, url: String): String {
        val cleanApi = apiName.trim()
        val cleanUrl = url.trim().trimEnd('/')
        return "$cleanApi|$cleanUrl"
    }

    /**
     * Normalizes a chapter URL by stripping fragments, trailing slashes, and common
     * tracking parameters so reordering or minor URL variations never look like new chapters.
     */
    fun normalizeChapterUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        val noFragment = trimmed.substringBefore('#')
        val base = noFragment.substringBefore('?').trimEnd('/').lowercase()
        return base
    }

    private val whitespaceRegex = Regex("\\s+")

    /**
     * Builds a stable identifier for a chapter: normalized URL when present, otherwise
     * normalized title. Used for duplicate, reorder, and new-chapter detection.
     */
    fun chapterFingerprint(title: String, url: String): String {
        val normUrl = normalizeChapterUrl(url)
        if (normUrl.isNotEmpty()) {
            val hash = normUrl.hashCode().toUInt().toString(16)
            val tail = normUrl.substringAfterLast('/').take(48)
            return "u:$tail:$hash"
        }
        val normTitle = title.trim().lowercase().replace(whitespaceRegex, " ")
        return "t:${normTitle.take(64)}:${normTitle.hashCode().toUInt().toString(16)}"
    }

    /**
     * Compares a newly fetched chapter list against stored fingerprints to detect
     * genuinely new chapters, changed titles, missing chapters, duplicates, and pure reorderings.
     */
    fun diffChapters(
        previousFingerprints: List<String>,
        previousTitles: Map<String, String>,
        incomingChapters: List<ChapterSnapshotItem>,
    ): Triple<ChapterDiffSummary, List<String>, Map<String, String>> {
        val seenIncoming = LinkedHashMap<String, String>()
        var duplicates = 0
        for (item in incomingChapters) {
            val fp = chapterFingerprint(item.title, item.url)
            val cleanTitle = item.title.trim()
            if (seenIncoming.containsKey(fp)) {
                duplicates++
            } else {
                seenIncoming[fp] = cleanTitle
            }
        }

        val prevSet = previousFingerprints.toHashSet()
        val hasBaseline = prevSet.isNotEmpty()
        var newCount = 0
        var changedTitles = 0
        for ((fp, title) in seenIncoming) {
            if (hasBaseline && fp !in prevSet) {
                newCount++
            } else if (hasBaseline) {
                val oldTitle = previousTitles[fp]
                if (oldTitle != null && title.isNotEmpty() && !oldTitle.equals(title, ignoreCase = true)) {
                    changedTitles++
                }
            }
        }

        val missingCount = if (hasBaseline) {
            prevSet.count { it !in seenIncoming.keys }
        } else {
            0
        }

        val reorderedOnly = hasBaseline &&
            newCount == 0 &&
            missingCount == 0 &&
            previousFingerprints.size == seenIncoming.size &&
            previousFingerprints != seenIncoming.keys.toList()

        val mergedFingerprints = LinkedHashSet<String>()
        mergedFingerprints.addAll(previousFingerprints)
        mergedFingerprints.addAll(seenIncoming.keys)
        val boundedFingerprints = mergedFingerprints.toList().let { list ->
            if (list.size > MAX_TRACKED_FINGERPRINTS) list.takeLast(MAX_TRACKED_FINGERPRINTS) else list
        }

        val nextTitles = seenIncoming.entries
            .toList()
            .takeLast(MAX_TRACKED_TITLES)
            .associate { it.key to it.value }

        val summary = ChapterDiffSummary(
            uniqueCount = seenIncoming.size,
            newChapterCount = newCount,
            changedTitleCount = changedTitles,
            missingChapterCount = missingCount,
            duplicateChapterCount = duplicates,
            reorderedOnly = reorderedOnly,
        )
        return Triple(summary, boundedFingerprints, nextTitles)
    }

    fun makeEntryId(
        novelKey: String,
        newCount: Int,
        latestChapterName: String?,
        latestChapterUrl: String?,
    ): String {
        val chapPart = latestChapterName?.trim().orEmpty()
        val urlPart = latestChapterUrl?.trim().orEmpty()
        return "$novelKey|$newCount|$chapPart|$urlPart"
    }

    fun applyFollow(
        snapshot: UpdateCenterSnapshot,
        url: String,
        apiName: String,
        name: String,
        posterUrl: String? = null,
        chapterCount: Int = 0,
        latestChapter: String? = null,
        notifyEnabled: Boolean = true,
        nowMs: Long = System.currentTimeMillis(),
    ): UpdateCenterSnapshot {
        if (url.isBlank() || apiName.isBlank() || name.isBlank()) return snapshot
        if (apiName == IMPORT_SOURCE || apiName == IMPORT_SOURCE_PDF) return snapshot

        val key = novelKey(apiName, url)
        val currentList = snapshot.followed.toMutableList()
        val existingIdx = currentList.indexOfFirst { it.key == key }
        val updated = if (existingIdx >= 0) {
            val prev = currentList[existingIdx]
            prev.copy(
                url = url,
                apiName = apiName,
                name = name,
                posterUrl = posterUrl ?: prev.posterUrl,
                lastKnownChapterCount = maxOf(prev.lastKnownChapterCount, chapterCount),
                lastKnownLatestChapter = latestChapter?.takeIf { it.isNotBlank() } ?: prev.lastKnownLatestChapter,
                notifyEnabled = notifyEnabled,
            )
        } else {
            FollowedNovel(
                key = key,
                url = url,
                apiName = apiName,
                name = name,
                posterUrl = posterUrl,
                lastKnownChapterCount = chapterCount.coerceAtLeast(0),
                lastKnownLatestChapter = latestChapter?.takeIf { it.isNotBlank() },
                notifyEnabled = notifyEnabled,
                isMuted = false,
                addedAtMs = nowMs,
            )
        }
        if (existingIdx >= 0) {
            currentList[existingIdx] = updated
        } else {
            currentList.add(0, updated)
        }
        return snapshot.copy(
            followed = currentList,
            optOutKeys = snapshot.optOutKeys - key,
        )
    }

    fun applyUnfollow(
        snapshot: UpdateCenterSnapshot,
        novelKey: String,
    ): UpdateCenterSnapshot {
        return snapshot.copy(
            followed = snapshot.followed.filterNot { it.key == novelKey },
            optOutKeys = snapshot.optOutKeys + novelKey,
        )
    }

    fun applyBaselineFromLoad(
        snapshot: UpdateCenterSnapshot,
        url: String,
        apiName: String,
        name: String,
        posterUrl: String?,
        chapterCount: Int,
        latestChapterName: String?,
        nowMs: Long = System.currentTimeMillis(),
    ): UpdateCenterSnapshot {
        val key = novelKey(apiName, url)
        val existing = snapshot.followed.firstOrNull { it.key == key } ?: return snapshot
        val updated = existing.copy(
            name = name.ifBlank { existing.name },
            posterUrl = posterUrl ?: existing.posterUrl,
            lastKnownChapterCount = maxOf(existing.lastKnownChapterCount, chapterCount),
            lastKnownLatestChapter = latestChapterName?.takeIf { it.isNotBlank() } ?: existing.lastKnownLatestChapter,
            lastCheckedAtMs = nowMs,
            lastError = null,
        )
        return snapshot.copy(
            followed = snapshot.followed.map { if (it.key == key) updated else it },
        )
    }

    fun applySetNotifyEnabled(
        snapshot: UpdateCenterSnapshot,
        novelKey: String,
        enabled: Boolean,
    ): UpdateCenterSnapshot {
        return snapshot.copy(
            followed = snapshot.followed.map {
                if (it.key == novelKey) it.copy(notifyEnabled = enabled) else it
            }
        )
    }

    fun applySetMuted(
        snapshot: UpdateCenterSnapshot,
        novelKey: String,
        muted: Boolean,
    ): UpdateCenterSnapshot {
        return snapshot.copy(
            followed = snapshot.followed.map {
                if (it.key == novelKey) it.copy(isMuted = muted) else it
            }
        )
    }

    fun applyRecordCheck(
        snapshot: UpdateCenterSnapshot,
        novelKey: String,
        latestChapterCount: Int,
        latestChapterName: String?,
        latestChapterUrl: String?,
        posterUrl: String? = null,
        nowMs: Long = System.currentTimeMillis(),
        error: String? = null,
        chapterItems: List<ChapterSnapshotItem>? = null,
    ): CheckApplyResult {
        val existing = snapshot.followed.firstOrNull { it.key == novelKey }
            ?: return CheckApplyResult(snapshot, null)

        if (error != null) {
            val updatedNovel = existing.copy(
                lastCheckedAtMs = nowMs,
                lastError = error,
            )
            return CheckApplyResult(
                snapshot = snapshot.copy(
                    followed = snapshot.followed.map { if (it.key == novelKey) updatedNovel else it }
                ),
                emittedEntry = null,
            )
        }

        val prevCount = existing.lastKnownChapterCount
        val prevLatest = existing.lastKnownLatestChapter?.trim().orEmpty()
        val cleanLatestName = latestChapterName?.trim()?.takeIf { it.isNotBlank() }

        val diffTriple = chapterItems?.takeIf { it.isNotEmpty() }?.let { items ->
            diffChapters(
                previousFingerprints = existing.knownChapterFingerprints,
                previousTitles = existing.knownChapterTitles,
                incomingChapters = items,
            )
        }

        val effectiveCount = diffTriple?.first?.uniqueCount ?: latestChapterCount
        val hasMoreChapters: Boolean
        val hasNewLatestTitle: Boolean

        if (diffTriple != null && existing.knownChapterFingerprints.isNotEmpty()) {
            val summary = diffTriple.first
            // Fingerprint diff prevents reordered old chapters from ever looking new.
            hasMoreChapters = summary.newChapterCount > 0
            hasNewLatestTitle = false
        } else {
            hasMoreChapters = prevCount > 0 && effectiveCount > prevCount
            hasNewLatestTitle = prevCount > 0 &&
                effectiveCount >= prevCount &&
                cleanLatestName != null &&
                prevLatest.isNotEmpty() &&
                !cleanLatestName.equals(prevLatest, ignoreCase = true)
        }

        val updatedNovel = existing.copy(
            posterUrl = posterUrl ?: existing.posterUrl,
            lastKnownChapterCount = maxOf(prevCount, effectiveCount),
            lastKnownLatestChapter = cleanLatestName ?: existing.lastKnownLatestChapter,
            lastCheckedAtMs = nowMs,
            lastSuccessfulCheckAtMs = nowMs,
            lastUpdatedAtMs = if (hasMoreChapters || hasNewLatestTitle) nowMs else existing.lastUpdatedAtMs,
            lastError = null,
            knownChapterFingerprints = diffTriple?.second ?: existing.knownChapterFingerprints,
            knownChapterTitles = diffTriple?.third ?: existing.knownChapterTitles,
            missingChapterCount = diffTriple?.first?.missingChapterCount ?: existing.missingChapterCount,
            changedTitleCount = diffTriple?.first?.changedTitleCount ?: existing.changedTitleCount,
            duplicateChapterCount = diffTriple?.first?.duplicateChapterCount ?: existing.duplicateChapterCount,
        )
        val updatedFollowed = snapshot.followed.map { if (it.key == novelKey) updatedNovel else it }

        if (!hasMoreChapters && !hasNewLatestTitle) {
            return CheckApplyResult(
                snapshot = snapshot.copy(followed = updatedFollowed),
                emittedEntry = null,
            )
        }

        val candidateId = makeEntryId(
            novelKey = novelKey,
            newCount = effectiveCount,
            latestChapterName = cleanLatestName,
            latestChapterUrl = latestChapterUrl,
        )

        val alreadyExists = snapshot.entries.any { it.id == candidateId && !it.isDismissed }
        if (alreadyExists) {
            return CheckApplyResult(
                snapshot = snapshot.copy(followed = updatedFollowed),
                emittedEntry = null,
            )
        }

        val existingUnreadForNovel = snapshot.entries.firstOrNull {
            it.novelKey == novelKey && !it.isRead && !it.isDismissed
        }
        val basePrevious = existingUnreadForNovel?.previousCount ?: prevCount
        val delta = (latestChapterCount - basePrevious).coerceAtLeast(1)

        val newEntry = ChapterUpdateEntry(
            id = candidateId,
            novelKey = novelKey,
            novelUrl = existing.url,
            apiName = existing.apiName,
            novelName = existing.name,
            posterUrl = posterUrl ?: existing.posterUrl,
            previousCount = basePrevious,
            newCount = latestChapterCount,
            addedCount = delta,
            latestChapterName = cleanLatestName,
            latestChapterUrl = latestChapterUrl,
            detectedAtMs = nowMs,
            isRead = false,
            isDismissed = false,
        )

        val nextEntries = buildList {
            add(newEntry)
            snapshot.entries.forEach { entry ->
                if (existingUnreadForNovel == null || entry.id != existingUnreadForNovel.id) {
                    add(entry)
                }
            }
        }.take(250)

        return CheckApplyResult(
            snapshot = snapshot.copy(
                followed = updatedFollowed,
                entries = nextEntries,
            ),
            emittedEntry = newEntry,
        )
    }

    fun applyMarkRead(snapshot: UpdateCenterSnapshot, entryId: String): UpdateCenterSnapshot {
        return snapshot.copy(
            entries = snapshot.entries.map {
                if (it.id == entryId) it.copy(isRead = true) else it
            }
        )
    }

    fun applyMarkAllRead(snapshot: UpdateCenterSnapshot): UpdateCenterSnapshot {
        return snapshot.copy(
            entries = snapshot.entries.map {
                if (!it.isRead && !it.isDismissed) it.copy(isRead = true) else it
            }
        )
    }

    fun applyDismissEntry(snapshot: UpdateCenterSnapshot, entryId: String): UpdateCenterSnapshot {
        return snapshot.copy(
            entries = snapshot.entries.map {
                if (it.id == entryId) it.copy(isDismissed = true, isRead = true) else it
            }
        )
    }

    fun applyClearReadEntries(snapshot: UpdateCenterSnapshot): UpdateCenterSnapshot {
        return snapshot.copy(
            entries = snapshot.entries.filterNot { it.isRead || it.isDismissed }
        )
    }

    fun mergeSnapshots(
        existing: UpdateCenterSnapshot,
        incoming: UpdateCenterSnapshot,
    ): UpdateCenterSnapshot {
        val followedByKey = LinkedHashMap<String, FollowedNovel>(existing.followed.size + incoming.followed.size)
        for (novel in existing.followed) {
            if (novel.key.isNotBlank()) followedByKey[novel.key] = novel
        }
        for (inc in incoming.followed) {
            if (inc.key.isBlank()) continue
            val prev = followedByKey[inc.key]
            if (prev == null) {
                if (inc.key !in existing.optOutKeys) {
                    followedByKey[inc.key] = inc
                }
            } else {
                val mergedFingerprints = LinkedHashSet<String>(
                    prev.knownChapterFingerprints.size + inc.knownChapterFingerprints.size
                ).apply {
                    addAll(prev.knownChapterFingerprints)
                    addAll(inc.knownChapterFingerprints)
                }.toList().let { list ->
                    if (list.size > MAX_TRACKED_FINGERPRINTS) list.takeLast(MAX_TRACKED_FINGERPRINTS) else list
                }
                val mergedTitles = (inc.knownChapterTitles + prev.knownChapterTitles)
                    .entries
                    .toList()
                    .takeLast(MAX_TRACKED_TITLES)
                    .associate { it.key to it.value }
                val prevUpdated = prev.lastUpdatedAtMs ?: 0L
                val incUpdated = inc.lastUpdatedAtMs ?: 0L
                followedByKey[inc.key] = prev.copy(
                    posterUrl = prev.posterUrl?.takeIf { it.isNotBlank() } ?: inc.posterUrl,
                    lastKnownChapterCount = maxOf(prev.lastKnownChapterCount, inc.lastKnownChapterCount),
                    lastKnownLatestChapter = if (incUpdated > prevUpdated) {
                        inc.lastKnownLatestChapter ?: prev.lastKnownLatestChapter
                    } else {
                        prev.lastKnownLatestChapter ?: inc.lastKnownLatestChapter
                    },
                    addedAtMs = listOf(prev.addedAtMs, inc.addedAtMs).filter { it > 0L }.minOrNull() ?: 0L,
                    lastCheckedAtMs = listOfNotNull(prev.lastCheckedAtMs, inc.lastCheckedAtMs).maxOrNull(),
                    lastSuccessfulCheckAtMs = listOfNotNull(prev.lastSuccessfulCheckAtMs, inc.lastSuccessfulCheckAtMs).maxOrNull(),
                    lastUpdatedAtMs = listOfNotNull(prev.lastUpdatedAtMs, inc.lastUpdatedAtMs).maxOrNull(),
                    knownChapterFingerprints = mergedFingerprints,
                    knownChapterTitles = mergedTitles,
                    lastNotifiedEntryId = prev.lastNotifiedEntryId ?: inc.lastNotifiedEntryId,
                )
            }
        }

        val entryById = LinkedHashMap<String, ChapterUpdateEntry>(existing.entries.size + incoming.entries.size)
        for (e in existing.entries) {
            if (e.id.isNotBlank()) entryById[e.id] = e
        }
        for (e in incoming.entries) {
            if (e.id.isBlank()) continue
            val prev = entryById[e.id]
            if (prev == null) {
                entryById[e.id] = e
            } else {
                entryById[e.id] = prev.copy(
                    isRead = prev.isRead || e.isRead,
                    isDismissed = prev.isDismissed || e.isDismissed,
                    detectedAtMs = maxOf(prev.detectedAtMs, e.detectedAtMs),
                )
            }
        }
        val mergedEntries = entryById.values
            .sortedByDescending { it.detectedAtMs }
            .take(250)
        val mergedOptOut = (existing.optOutKeys + incoming.optOutKeys) - followedByKey.keys
        return UpdateCenterSnapshot(
            followed = followedByKey.values.toList(),
            entries = mergedEntries,
            status = existing.status.copy(isRunning = false),
            optOutKeys = mergedOptOut,
        )
    }
}

object UpdateCenterStore {
    private const val PREF_FILE = "novel_intent_update_center"
    private const val PREF_KEY_SNAPSHOT = "snapshot_v1"

    private val lock = Any()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var loadedFromDisk = false

    private val _state = MutableStateFlow(UpdateCenterSnapshot())
    val state: StateFlow<UpdateCenterSnapshot> = _state.asStateFlow()

    private val _unreadCount = MutableStateFlow(0)
    val unreadCount: StateFlow<Int> = _unreadCount.asStateFlow()

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)

    fun ensureLoaded(context: Context): UpdateCenterSnapshot {
        if (loadedFromDisk) return _state.value
        synchronized(lock) {
            if (loadedFromDisk) return _state.value
            val loaded = runCatching {
                val raw = prefs(context).getString(PREF_KEY_SNAPSHOT, null)
                if (raw.isNullOrBlank()) {
                    UpdateCenterSnapshot()
                } else {
                    DataStore.mapper.readValue(raw, UpdateCenterSnapshot::class.java)
                }
            }.onFailure {
                logError(it)
            }.getOrDefault(UpdateCenterSnapshot())

            // Never leave stale isRunning=true across process restarts.
            val sanitized = loaded.copy(
                status = loaded.status.copy(isRunning = false)
            )
            _state.value = sanitized
            _unreadCount.value = sanitized.unreadCount
            loadedFromDisk = true
            return sanitized
        }
    }

    fun ensureLoadedAsync(context: Context) {
        val appContext = context.applicationContext
        ioScope.launch {
            ensureLoaded(appContext)
        }
    }

    private fun mutate(
        context: Context,
        sync: Boolean = false,
        transform: (UpdateCenterSnapshot) -> UpdateCenterSnapshot,
    ): UpdateCenterSnapshot {
        val appContext = context.applicationContext
        ensureLoaded(appContext)
        val next = synchronized(lock) {
            val updated = transform(_state.value)
            _state.value = updated
            _unreadCount.value = updated.unreadCount
            runCatching {
                val encoded = DataStore.mapper.writeValueAsString(updated)
                prefs(appContext).edit().putString(PREF_KEY_SNAPSHOT, encoded).apply {
                    if (sync) commit() else apply()
                }
            }.onFailure { logError(it) }
            updated
        }
        return next
    }

    fun isFollowed(context: Context, apiName: String, url: String): Boolean {
        val snap = ensureLoaded(context)
        val key = UpdateCenterEngine.novelKey(apiName, url)
        return snap.followed.any { it.key == key }
    }

    fun followNovel(
        context: Context,
        url: String,
        apiName: String,
        name: String,
        posterUrl: String? = null,
        chapterCount: Int = 0,
        latestChapter: String? = null,
        notifyEnabled: Boolean = true,
    ): UpdateCenterSnapshot = mutate(context) { current ->
        UpdateCenterEngine.applyFollow(
            snapshot = current,
            url = url,
            apiName = apiName,
            name = name,
            posterUrl = posterUrl,
            chapterCount = chapterCount,
            latestChapter = latestChapter,
            notifyEnabled = notifyEnabled,
        )
    }

    fun unfollowNovel(context: Context, apiName: String, url: String): UpdateCenterSnapshot {
        return unfollowNovelByKey(context, UpdateCenterEngine.novelKey(apiName, url))
    }

    fun unfollowNovelByKey(context: Context, key: String): UpdateCenterSnapshot = mutate(context) { current ->
        UpdateCenterEngine.applyUnfollow(current, key)
    }

    fun setNotifyEnabled(context: Context, key: String, enabled: Boolean): UpdateCenterSnapshot =
        mutate(context) { current ->
            UpdateCenterEngine.applySetNotifyEnabled(current, key, enabled)
        }

    fun setMuted(context: Context, key: String, muted: Boolean): UpdateCenterSnapshot =
        mutate(context) { current ->
            UpdateCenterEngine.applySetMuted(current, key, muted)
        }

    fun syncBaselineFromLoad(
        context: Context,
        url: String,
        apiName: String,
        name: String,
        posterUrl: String?,
        chapterCount: Int,
        latestChapterName: String?,
    ): UpdateCenterSnapshot = mutate(context) { current ->
        UpdateCenterEngine.applyBaselineFromLoad(
            snapshot = current,
            url = url,
            apiName = apiName,
            name = name,
            posterUrl = posterUrl,
            chapterCount = chapterCount,
            latestChapterName = latestChapterName,
        )
    }

    fun syncBookmarkedAndDownloadedSeed(
        context: Context,
        forceSyncAll: Boolean = false,
    ): UpdateCenterSnapshot = mutate(context) { current ->
        var updated = current
        val appContext = context.applicationContext
        val now = System.currentTimeMillis()

        // Seed from bookmarked novels
        val bookmarkKeys = appContext.getKeys(RESULT_BOOKMARK_STATE)
        for (key in bookmarkKeys) {
            runCatching {
                val idKey = key.replaceFirst(RESULT_BOOKMARK_STATE, RESULT_BOOKMARK)
                val cached = appContext.getKey<ResultCached>(idKey) ?: return@runCatching
                if (cached.isImported) return@runCatching
                val novelKey = UpdateCenterEngine.novelKey(cached.apiName, cached.source)
                if (!forceSyncAll && novelKey in updated.optOutKeys) return@runCatching
                if (updated.followed.none { it.key == novelKey }) {
                    updated = UpdateCenterEngine.applyFollow(
                        snapshot = updated,
                        url = cached.source,
                        apiName = cached.apiName,
                        name = cached.name,
                        posterUrl = cached.poster,
                        chapterCount = cached.totalChapters,
                        latestChapter = null,
                        notifyEnabled = true,
                        nowMs = now,
                    )
                }
            }
        }

        // Seed from downloaded/tracked library novels
        val downloads = BookState.currentStatusMap.values.toList()
        for (entry in downloads) {
            val resp = entry.response
            if (resp.isImported || resp.apiName.isBlank() || resp.url.isBlank()) continue
            val novelKey = UpdateCenterEngine.novelKey(resp.apiName, resp.url)
            if (!forceSyncAll && novelKey in updated.optOutKeys) continue
            if (updated.followed.none { it.key == novelKey }) {
                updated = UpdateCenterEngine.applyFollow(
                    snapshot = updated,
                    url = resp.url,
                    apiName = resp.apiName,
                    name = resp.name,
                    posterUrl = resp.posterUrl,
                    chapterCount = resp.chapters ?: 0,
                    latestChapter = resp.latestChapterName,
                    notifyEnabled = true,
                    nowMs = now,
                )
            }
        }

        updated
    }

    fun markRunStarted(context: Context): UpdateCenterSnapshot = mutate(context) { current ->
        val now = System.currentTimeMillis()
        current.copy(
            status = current.status.copy(
                isRunning = true,
                lastRunAtMs = now,
                totalChecked = 0,
                succeededCount = 0,
                failedCount = 0,
                newChaptersFound = 0,
                lastError = null,
            )
        )
    }

    fun recordCheckResult(
        context: Context,
        novelKey: String,
        response: LoadResponse? = null,
        error: String? = null,
    ): ChapterUpdateEntry? {
        var emitted: ChapterUpdateEntry? = null
        val appContext = context.applicationContext
        ensureLoaded(appContext)

        synchronized(lock) {
            val current = _state.value
            val now = System.currentTimeMillis()
            val checkApply = when (response) {
                is StreamResponse -> UpdateCenterEngine.applyRecordCheck(
                    snapshot = current,
                    novelKey = novelKey,
                    latestChapterCount = response.data.size,
                    latestChapterName = response.nextChapter?.name ?: response.data.lastOrNull()?.name,
                    latestChapterUrl = response.nextChapter?.url ?: response.data.lastOrNull()?.url,
                    posterUrl = response.posterUrl,
                    nowMs = now,
                    error = error,
                    chapterItems = response.data.map { ChapterSnapshotItem(url = it.url, title = it.name) },
                )
                is EpubResponse -> UpdateCenterEngine.applyRecordCheck(
                    snapshot = current,
                    novelKey = novelKey,
                    latestChapterCount = response.downloadLinks.size,
                    latestChapterName = response.downloadLinks.lastOrNull()?.name,
                    latestChapterUrl = response.downloadLinks.lastOrNull()?.url,
                    posterUrl = response.posterUrl,
                    nowMs = now,
                    error = error,
                    chapterItems = response.downloadLinks.map { ChapterSnapshotItem(url = it.url, title = it.name) },
                )
                else -> UpdateCenterEngine.applyRecordCheck(
                    snapshot = current,
                    novelKey = novelKey,
                    latestChapterCount = 0,
                    latestChapterName = null,
                    latestChapterUrl = null,
                    nowMs = now,
                    error = error ?: "No response returned",
                )
            }

            emitted = checkApply.emittedEntry
            val nextStatus = checkApply.snapshot.status.copy(
                totalChecked = checkApply.snapshot.status.totalChecked + 1,
                succeededCount = checkApply.snapshot.status.succeededCount + if (error == null && response != null) 1 else 0,
                failedCount = checkApply.snapshot.status.failedCount + if (error != null || response == null) 1 else 0,
                newChaptersFound = checkApply.snapshot.status.newChaptersFound + (emitted?.addedCount ?: 0),
                lastError = error ?: checkApply.snapshot.status.lastError,
            )
            val finalSnapshot = checkApply.snapshot.copy(status = nextStatus)
            _state.value = finalSnapshot
            _unreadCount.value = finalSnapshot.unreadCount
            runCatching {
                val encoded = DataStore.mapper.writeValueAsString(finalSnapshot)
                prefs(appContext).edit().putString(PREF_KEY_SNAPSHOT, encoded).apply()
            }.onFailure { logError(it) }
        }
        return emitted
    }

    fun markEntriesNotified(
        context: Context,
        entries: List<ChapterUpdateEntry>,
    ): UpdateCenterSnapshot = mutate(context) { current ->
        val byNovel = entries.associateBy { it.novelKey }
        current.copy(
            followed = current.followed.map { novel ->
                val notified = byNovel[novel.key]
                if (notified != null) novel.copy(lastNotifiedEntryId = notified.id) else novel
            }
        )
    }

    fun getFollowedNovel(context: Context, apiName: String, url: String): FollowedNovel? {
        val key = UpdateCenterEngine.novelKey(apiName, url)
        return ensureLoaded(context).followed.firstOrNull { it.key == key }
    }

    fun markRunCompleted(context: Context, lastError: String? = null): UpdateCenterSnapshot =
        mutate(context) { current ->
            current.copy(
                status = current.status.copy(
                    isRunning = false,
                    lastCompletedAtMs = System.currentTimeMillis(),
                    lastError = lastError ?: current.status.lastError,
                )
            )
        }

    fun markRead(context: Context, entryId: String): UpdateCenterSnapshot = mutate(context) { current ->
        UpdateCenterEngine.applyMarkRead(current, entryId)
    }

    fun markAllRead(context: Context): UpdateCenterSnapshot = mutate(context) { current ->
        UpdateCenterEngine.applyMarkAllRead(current)
    }

    fun dismissEntry(context: Context, entryId: String): UpdateCenterSnapshot = mutate(context) { current ->
        UpdateCenterEngine.applyDismissEntry(current, entryId)
    }

    fun clearReadEntries(context: Context): UpdateCenterSnapshot = mutate(context) { current ->
        UpdateCenterEngine.applyClearReadEntries(current)
    }

    fun exportSnapshot(context: Context): UpdateCenterSnapshot {
        return ensureLoaded(context).let { snap ->
            snap.copy(status = snap.status.copy(isRunning = false))
        }
    }

    fun importSnapshot(
        context: Context,
        incoming: UpdateCenterSnapshot,
        mergeExisting: Boolean,
    ): UpdateCenterSnapshot = mutate(context, sync = true) { current ->
        if (mergeExisting) {
            UpdateCenterEngine.mergeSnapshots(current, incoming)
        } else {
            incoming.copy(status = incoming.status.copy(isRunning = false))
        }
    }
}
