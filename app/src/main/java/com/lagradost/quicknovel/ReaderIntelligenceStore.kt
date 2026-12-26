package com.lagradost.quicknovel

import android.content.Context
import android.content.SharedPreferences
import com.lagradost.quicknovel.mvvm.logError

enum class QuoteSortMode(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    NOVEL("Novel"),
    CHAPTER("Chapter"),
}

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

data class SavedQuote(
    val id: String = "",
    val novelKey: String = "",
    val novelTitle: String = "",
    val chapterIndex: Int = 0,
    val chapterTitle: String = "",
    val charOffset: Int = 0,
    val text: String = "",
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
    val quotes: List<SavedQuote> = emptyList(),
)

/**
 * Pure, unit-testable engine for Reader Intelligence (bookmarks, saved quotes,
 * safe passage restoration, and fast in-chapter search).
 */
object ReaderIntelligenceEngine {
    private const val MAX_BOOKMARKS = 500
    private const val MAX_QUOTES = 1000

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

    fun makeQuoteId(novelKey: String, chapterIndex: Int, text: String, createdAtMs: Long): String {
        val norm = text.trim().lowercase().take(64)
        return "qt:$novelKey:$chapterIndex:${norm.hashCode().toUInt().toString(16)}:$createdAtMs"
    }

    fun cleanSnippet(raw: String, maxLen: Int = 140): String {
        val collapsed = raw.trim().replace(Regex("\\s+"), " ")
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

    fun addQuote(
        snapshot: ReaderIntelligenceSnapshot,
        novelKey: String,
        novelTitle: String,
        chapterIndex: Int,
        chapterTitle: String,
        charOffset: Int,
        text: String,
        note: String = "",
        nowMs: Long = System.currentTimeMillis(),
    ): Pair<ReaderIntelligenceSnapshot, SavedQuote?> {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return snapshot to null
        val safeChapter = chapterIndex.coerceAtLeast(0)
        val safeChar = charOffset.coerceAtLeast(0)

        // Deduplicate identical quote text at same chapter.
        val existing = snapshot.quotes.firstOrNull {
            it.novelKey == novelKey &&
                it.chapterIndex == safeChapter &&
                it.text.equals(cleanText, ignoreCase = true)
        }
        if (existing != null) {
            val updated = existing.copy(
                note = if (note.isNotBlank()) note.trim() else existing.note,
                createdAtMs = nowMs,
            )
            val next = listOf(updated) + snapshot.quotes.filterNot { it.id == existing.id }
            return snapshot.copy(quotes = next.take(MAX_QUOTES)) to updated
        }

        val item = SavedQuote(
            id = makeQuoteId(novelKey, safeChapter, cleanText, nowMs),
            novelKey = novelKey,
            novelTitle = novelTitle.trim(),
            chapterIndex = safeChapter,
            chapterTitle = chapterTitle.trim(),
            charOffset = safeChar,
            text = cleanText,
            note = note.trim(),
            createdAtMs = nowMs,
        )
        val next = listOf(item) + snapshot.quotes
        return snapshot.copy(quotes = next.take(MAX_QUOTES)) to item
    }

    fun updateQuoteNote(
        snapshot: ReaderIntelligenceSnapshot,
        quoteId: String,
        newNote: String,
    ): ReaderIntelligenceSnapshot {
        return snapshot.copy(
            quotes = snapshot.quotes.map {
                if (it.id == quoteId) it.copy(note = newNote.trim()) else it
            }
        )
    }

    fun deleteQuote(
        snapshot: ReaderIntelligenceSnapshot,
        quoteId: String,
    ): ReaderIntelligenceSnapshot {
        return snapshot.copy(quotes = snapshot.quotes.filterNot { it.id == quoteId })
    }

    fun queryQuotes(
        quotes: List<SavedQuote>,
        query: String = "",
        sortMode: QuoteSortMode = QuoteSortMode.NEWEST,
        novelKeyFilter: String? = null,
    ): List<SavedQuote> {
        val needle = query.trim().lowercase()
        val filtered = quotes.filter { quote ->
            val novelMatch = novelKeyFilter.isNullOrBlank() || quote.novelKey == novelKeyFilter
            val textMatch = needle.isEmpty() ||
                quote.text.lowercase().contains(needle) ||
                quote.note.lowercase().contains(needle) ||
                quote.novelTitle.lowercase().contains(needle) ||
                quote.chapterTitle.lowercase().contains(needle)
            novelMatch && textMatch
        }
        return when (sortMode) {
            QuoteSortMode.NEWEST -> filtered.sortedByDescending { it.createdAtMs }
            QuoteSortMode.OLDEST -> filtered.sortedBy { it.createdAtMs }
            QuoteSortMode.NOVEL -> filtered.sortedWith(
                compareBy<SavedQuote> { it.novelTitle.lowercase() }
                    .thenBy { it.chapterIndex }
                    .thenBy { it.charOffset }
            )
            QuoteSortMode.CHAPTER -> filtered.sortedWith(
                compareBy<SavedQuote> { it.chapterIndex }
                    .thenBy { it.charOffset }
                    .thenByDescending { it.createdAtMs }
            )
        }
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
                val snippet = prefix + rawText.substring(ctxStart, ctxEnd).replace(Regex("\\s+"), " ").trim() + suffix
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
        transform: (ReaderIntelligenceSnapshot) -> ReaderIntelligenceSnapshot,
    ): ReaderIntelligenceSnapshot {
        val appContext = context.applicationContext
        return synchronized(lock) {
            val updated = transform(loadLocked(appContext))
            cached = updated
            runCatching {
                val encoded = DataStore.mapper.writeValueAsString(updated)
                prefs(appContext).edit().putString(PREF_KEY_SNAPSHOT, encoded).apply()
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

    fun getQuotes(
        context: Context,
        query: String = "",
        sortMode: QuoteSortMode = QuoteSortMode.NEWEST,
        novelKeyFilter: String? = null,
    ): List<SavedQuote> = synchronized(lock) {
        ReaderIntelligenceEngine.queryQuotes(
            quotes = loadLocked(context.applicationContext).quotes,
            query = query,
            sortMode = sortMode,
            novelKeyFilter = novelKeyFilter,
        )
    }

    fun addQuote(
        context: Context,
        novelKey: String,
        novelTitle: String,
        chapterIndex: Int,
        chapterTitle: String,
        charOffset: Int,
        text: String,
        note: String = "",
    ): SavedQuote? {
        var added: SavedQuote? = null
        mutate(context) { snap ->
            val (next, quote) = ReaderIntelligenceEngine.addQuote(
                snapshot = snap,
                novelKey = novelKey,
                novelTitle = novelTitle,
                chapterIndex = chapterIndex,
                chapterTitle = chapterTitle,
                charOffset = charOffset,
                text = text,
                note = note,
            )
            added = quote
            next
        }
        return added
    }

    fun updateQuoteNote(context: Context, quoteId: String, newNote: String): ReaderIntelligenceSnapshot =
        mutate(context) { snap ->
            ReaderIntelligenceEngine.updateQuoteNote(snap, quoteId, newNote)
        }

    fun deleteQuote(context: Context, quoteId: String): ReaderIntelligenceSnapshot =
        mutate(context) { snap ->
            ReaderIntelligenceEngine.deleteQuote(snap, quoteId)
        }
}
