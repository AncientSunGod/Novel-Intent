package com.lagradost.quicknovel

import android.content.Context
import android.content.SharedPreferences
import com.lagradost.quicknovel.mvvm.logError

data class ReaderBookmark(
    val id: String = "",
    val novelKey: String = "",
    val novelTitle: String = "",
    val chapterIndex: Int = 0,
    val chapterTitle: String = "",
    val charOffset: Int = 0,
    val snippet: String = "",
    val note: String = "",
    val createdAtMs: Long = 0L,
)

data class InChapterSearchMatch(
    val spanIndex: Int,
    val chapterIndex: Int,
    val charOffsetInChapter: Int,
    val startInSpan: Int,
    val endInSpan: Int,
    val snippet: String,
)

data class ReaderIntelligenceSnapshot(
    val bookmarks: List<ReaderBookmark> = emptyList(),
)

/**
 * Pure, unit-testable engine for reader bookmarks, safe passage restoration,
 * and fast in-chapter search.
 */
object ReaderIntelligenceEngine {
    private const val MAX_BOOKMARKS = 500

    fun makeNovelKey(title: String, url: String? = null): String {
        val cleanUrl = url?.trim()?.trimEnd('/')?.lowercase().orEmpty()
        return if (cleanUrl.isNotEmpty()) {
            "u:$cleanUrl"
        } else {
            "t:${title.trim().lowercase()}"
        }
    }

    fun makeBookmarkId(novelKey: String, chapterIndex: Int, charOffset: Int): String {
        val roundedChar = (charOffset.coerceAtLeast(0) / 40) * 40
        return "bm:$novelKey:$chapterIndex:$roundedChar"
    }

    private val whitespaceRegex = Regex("\\s+")

    fun cleanSnippet(raw: String, maxLen: Int = 140): String {
        val collapsed = raw.trim().replace(whitespaceRegex, " ")
        if (collapsed.length <= maxLen) return collapsed
        return collapsed.take(maxLen - 1).trimEnd() + "…"
    }

    fun addOrUpdateBookmark(
        snapshot: ReaderIntelligenceSnapshot,
        novelKey: String,
        novelTitle: String,
        chapterIndex: Int,
        chapterTitle: String,
        charOffset: Int,
        snippet: String,
        note: String = "",
        nowMs: Long = System.currentTimeMillis(),
    ): ReaderIntelligenceSnapshot {
        val safeChapter = chapterIndex.coerceAtLeast(0)
        val safeChar = charOffset.coerceAtLeast(0)
        val id = makeBookmarkId(novelKey, safeChapter, safeChar)
        val item = ReaderBookmark(
            id = id,
            novelKey = novelKey,
            novelTitle = novelTitle.trim(),
            chapterIndex = safeChapter,
            chapterTitle = chapterTitle.trim(),
            charOffset = safeChar,
            snippet = cleanSnippet(snippet),
            note = note.trim(),
            createdAtMs = nowMs,
        )
        val next = listOf(item) + snapshot.bookmarks.filterNot { it.id == id }
        return snapshot.copy(bookmarks = next.take(MAX_BOOKMARKS))
    }

    fun removeBookmark(
        snapshot: ReaderIntelligenceSnapshot,
        bookmarkId: String,
    ): ReaderIntelligenceSnapshot {
        return snapshot.copy(bookmarks = snapshot.bookmarks.filterNot { it.id == bookmarkId })
    }

    /**
     * Safely resolves a saved passage target against the current chapter count and
     * optional chapter length without crashing or resetting overall reading progress.
     */
    fun resolvePassagePosition(
        targetChapterIndex: Int,
        targetCharOffset: Int,
        totalChapters: Int,
        targetChapterLength: Int? = null,
    ): Pair<Int, Int>? {
        if (totalChapters <= 0 || targetChapterIndex < 0) return null
        val safeChapter = targetChapterIndex.coerceIn(0, totalChapters - 1)
        val safeChar = if (targetChapterLength != null && targetChapterLength > 0) {
            targetCharOffset.coerceIn(0, targetChapterLength - 1)
        } else {
            targetCharOffset.coerceAtLeast(0)
        }
        return safeChapter to safeChar
    }

    /**
     * Picks a short snippet centered near [targetCharOffset] inside the matching chapter.
     */
    fun snippetNearOffset(
        blocks: List<Triple<Int, Int, String>>,
        chapterIndex: Int,
        targetCharOffset: Int,
        fallback: String,
        maxLen: Int = 140,
    ): String {
        val chapterBlocks = blocks.filter { it.first == chapterIndex && it.third.isNotBlank() }
        if (chapterBlocks.isEmpty()) return cleanSnippet(fallback, maxLen)
        val containing = chapterBlocks.firstOrNull { (_, start, text) ->
            targetCharOffset in start..(start + text.length)
        }
        val chosen = containing ?: chapterBlocks.minByOrNull { (_, start, _) ->
            kotlin.math.abs(start - targetCharOffset)
        } ?: return cleanSnippet(fallback, maxLen)
        val (_, start, text) = chosen
        val localOffset = (targetCharOffset - start).coerceIn(0, text.length)
        val windowStart = (localOffset - 24).coerceAtLeast(0)
        val slice = if (windowStart > 0 && text.length > maxLen) {
            "…" + text.substring(windowStart)
        } else {
            text
        }
        return cleanSnippet(slice, maxLen)
    }

    /**
     * Searches chapter text blocks represented as (chapterIndex, blockStartChar, blockText).
     */
    fun searchChapterBlocks(
        blocks: List<Triple<Int, Int, String>>,
        query: String,
        maxMatches: Int = 500,
    ): List<InChapterSearchMatch> {
        val needle = query.trim()
        if (needle.isEmpty()) return emptyList()
        val needleLower = needle.lowercase()
        val matches = ArrayList<InChapterSearchMatch>()
        for (spanIdx in blocks.indices) {
            val (chapterIndex, blockStartChar, rawText) = blocks[spanIdx]
            if (rawText.isEmpty()) continue
            val lower = rawText.lowercase()
            var fromIdx = 0
            while (matches.size < maxMatches) {
                val found = lower.indexOf(needleLower, fromIdx)
                if (found < 0) break
                val end = (found + needle.length).coerceAtMost(rawText.length)
                val ctxStart = (found - 28).coerceAtLeast(0)
                val ctxEnd = (end + 36).coerceAtMost(rawText.length)
                val prefix = if (ctxStart > 0) "…" else ""
                val suffix = if (ctxEnd < rawText.length) "…" else ""
                val snippet = prefix + rawText.substring(ctxStart, ctxEnd).replace(whitespaceRegex, " ").trim() + suffix
                matches.add(
                    InChapterSearchMatch(
                        spanIndex = spanIdx,
                        chapterIndex = chapterIndex,
                        charOffsetInChapter = blockStartChar + found,
                        startInSpan = found,
                        endInSpan = end,
                        snippet = snippet,
                    )
                )
                fromIdx = (found + needleLower.length).coerceAtLeast(found + 1)
            }
            if (matches.size >= maxMatches) break
        }
        return matches
    }

    fun mergeSnapshots(
        existing: ReaderIntelligenceSnapshot,
        incoming: ReaderIntelligenceSnapshot,
    ): ReaderIntelligenceSnapshot {
        if (existing.bookmarks.isEmpty()) return incoming.copy(bookmarks = incoming.bookmarks.take(MAX_BOOKMARKS))
        if (incoming.bookmarks.isEmpty()) return existing
        val byId = LinkedHashMap<String, ReaderBookmark>(existing.bookmarks.size + incoming.bookmarks.size)
        for (item in existing.bookmarks) {
            if (item.id.isNotBlank()) byId[item.id] = item
        }
        for (item in incoming.bookmarks) {
            if (item.id.isBlank()) continue
            val prev = byId[item.id]
            if (prev == null) {
                byId[item.id] = item
            } else {
                val winner = when {
                    item.createdAtMs > prev.createdAtMs -> item
                    item.createdAtMs < prev.createdAtMs -> prev
                    item.note.isNotBlank() && prev.note.isBlank() -> item
                    else -> prev
                }
                byId[item.id] = winner
            }
        }
        val sorted = byId.values
            .sortedByDescending { it.createdAtMs }
            .take(MAX_BOOKMARKS)
        return ReaderIntelligenceSnapshot(bookmarks = sorted)
    }
}

object ReaderIntelligenceStore {
    private const val PREF_FILE = "novel_intent_reader_intelligence"
    private const val PREF_KEY_SNAPSHOT = "snapshot_v1"

    private val lock = Any()

    @Volatile
    private var cached: ReaderIntelligenceSnapshot? = null

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)

    private fun loadLocked(context: Context): ReaderIntelligenceSnapshot {
        cached?.let { return it }
        val loaded = runCatching {
            val raw = prefs(context).getString(PREF_KEY_SNAPSHOT, null)
            if (raw.isNullOrBlank()) {
                ReaderIntelligenceSnapshot()
            } else {
                DataStore.mapper.readValue(raw, ReaderIntelligenceSnapshot::class.java)
            }
        }.onFailure { logError(it) }.getOrDefault(ReaderIntelligenceSnapshot())
        cached = loaded
        return loaded
    }

    private fun mutate(
        context: Context,
        sync: Boolean = false,
        transform: (ReaderIntelligenceSnapshot) -> ReaderIntelligenceSnapshot,
    ): ReaderIntelligenceSnapshot {
        val appContext = context.applicationContext
        return synchronized(lock) {
            val updated = transform(loadLocked(appContext))
            cached = updated
            runCatching {
                val encoded = DataStore.mapper.writeValueAsString(updated)
                prefs(appContext).edit().putString(PREF_KEY_SNAPSHOT, encoded).apply {
                    if (sync) commit() else apply()
                }
            }.onFailure { logError(it) }
            updated
        }
    }

    fun getBookmarksForNovel(context: Context, novelKey: String): List<ReaderBookmark> = synchronized(lock) {
        loadLocked(context.applicationContext).bookmarks.filter { it.novelKey == novelKey }
    }

    fun getAllBookmarks(context: Context): List<ReaderBookmark> = synchronized(lock) {
        loadLocked(context.applicationContext).bookmarks
    }

    fun addOrUpdateBookmark(
        context: Context,
        novelKey: String,
        novelTitle: String,
        chapterIndex: Int,
        chapterTitle: String,
        charOffset: Int,
        snippet: String,
        note: String = "",
    ): ReaderIntelligenceSnapshot = mutate(context) { snap ->
        ReaderIntelligenceEngine.addOrUpdateBookmark(
            snapshot = snap,
            novelKey = novelKey,
            novelTitle = novelTitle,
            chapterIndex = chapterIndex,
            chapterTitle = chapterTitle,
            charOffset = charOffset,
            snippet = snippet,
            note = note,
        )
    }

    fun removeBookmark(context: Context, bookmarkId: String): ReaderIntelligenceSnapshot = mutate(context) { snap ->
        ReaderIntelligenceEngine.removeBookmark(snap, bookmarkId)
    }

    fun exportSnapshot(context: Context): ReaderIntelligenceSnapshot = synchronized(lock) {
        loadLocked(context.applicationContext)
    }

    fun importSnapshot(
        context: Context,
        incoming: ReaderIntelligenceSnapshot,
        mergeExisting: Boolean,
    ): ReaderIntelligenceSnapshot = mutate(context, sync = true) { current ->
        if (mergeExisting) {
            ReaderIntelligenceEngine.mergeSnapshots(current, incoming)
        } else {
            incoming
        }
    }
}
