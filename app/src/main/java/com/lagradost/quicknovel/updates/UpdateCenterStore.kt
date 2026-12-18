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
    val lastUpdatedAtMs: Long? = null,
    val lastError: String? = null,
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
    fun novelKey(apiName: String, url: String): String {
        val cleanApi = apiName.trim()
        val cleanUrl = url.trim().trimEnd('/')
        return "$cleanApi|$cleanUrl"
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
        val hasMoreChapters = prevCount > 0 && latestChapterCount > prevCount
        val hasNewLatestTitle = prevCount > 0 &&
            latestChapterCount >= prevCount &&
            cleanLatestName != null &&
            prevLatest.isNotEmpty() &&
            !cleanLatestName.equals(prevLatest, ignoreCase = true)

        val updatedNovel = existing.copy(
            posterUrl = posterUrl ?: existing.posterUrl,
            lastKnownChapterCount = maxOf(prevCount, latestChapterCount),
            lastKnownLatestChapter = cleanLatestName ?: existing.lastKnownLatestChapter,
            lastCheckedAtMs = nowMs,
            lastUpdatedAtMs = if (hasMoreChapters || hasNewLatestTitle) nowMs else existing.lastUpdatedAtMs,
            lastError = null,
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
            newCount = latestChapterCount,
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
                prefs(appContext).edit().putString(PREF_KEY_SNAPSHOT, encoded).apply()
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
}
