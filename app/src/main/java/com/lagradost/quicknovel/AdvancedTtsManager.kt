package com.lagradost.quicknovel

import android.content.Context
import android.content.SharedPreferences
import com.lagradost.quicknovel.mvvm.logError

enum class TtsPauseScrollMode(
    val prefValue: Int,
    val label: String,
    val description: String,
) {
    MATCH_ACTIVE(
        prefValue = 0,
        label = "Same as Playing",
        description = "Keep the exact same scroll & lock behavior as when playing",
    ),
    STRICT_LOCK(
        prefValue = 1,
        label = "Strict Lock",
        description = "Lock viewport on the paused sentence until resumed",
    ),
    FREE_SCROLL(
        prefValue = 2,
        label = "Free Scroll",
        description = "Allow scrolling freely while TTS is paused",
    );

    companion object {
        fun fromPref(value: Int?): TtsPauseScrollMode {
            return entries.firstOrNull { it.prefValue == value } ?: MATCH_ACTIVE
        }
    }
}

enum class TtsSleepTimerMode(val prefValue: String, val label: String) {
    OFF("off", "Off"),
    DURATION("duration", "Timer"),
    END_OF_CHAPTER("end_of_chapter", "End of chapter");

    companion object {
        fun fromPref(value: String?): TtsSleepTimerMode {
            return entries.firstOrNull { it.prefValue.equals(value, ignoreCase = true) } ?: OFF
        }
    }
}

data class PerNovelTtsPrefs(
    val engine: String = EdgeTtsConstants.ENGINE_SYSTEM,
    val edgeVoice: String = EdgeTtsConstants.DEFAULT_VOICE,
    val systemVoice: String? = null,
    val speed: Float = 1.0f,
    val pitch: Float = 1.0f,
)

data class SentenceResumePoint(
    val chapterIndex: Int = 0,
    val startChar: Int = 0,
    val sentencePreview: String = "",
    val savedAtMs: Long = 0L,
)

data class AdvancedTtsSnapshot(
    val novelPrefs: Map<String, PerNovelTtsPrefs> = emptyMap(),
    val resumePoints: Map<String, SentenceResumePoint> = emptyMap(),
)

/**
 * Pure text cleanup applied only to the string sent to TTS speech engines.
 * Never mutates displayed chapter text or highlight char offsets.
 */
object AdvancedTtsTextProcessor {
    private val htmlTagRegex = Regex("<[^>]+>")
    private val htmlEntityRegex = Regex("&(?:nbsp|amp|lt|gt|quot|apos|#\\d+|#x[0-9a-fA-F]+);")
    private val whitespaceRegex = Regex("\\s+")
    private val urlRegex = Regex("https?://\\S+")
    private val promoLinePatterns = listOf(
        Regex("^\\s*(previous|next)\\s+chapter\\s*$", RegexOption.IGNORE_CASE),
        Regex("^\\s*sponsored\\s+content\\s*$", RegexOption.IGNORE_CASE),
        Regex("^\\s*read\\s+latest\\s+chapters?\\s+at\\b.*$", RegexOption.IGNORE_CASE),
        Regex("^\\s*if\\s+you\\s+find\\s+any\\s+errors\\b.*$", RegexOption.IGNORE_CASE),
        Regex("^\\s*support\\s+us\\s+on\\s+patreon\\b.*$", RegexOption.IGNORE_CASE),
    )

    fun cleanSpokenText(raw: String): String {
        if (raw.isBlank()) return ""
        val trimmed = raw.trim()
        if ((trimmed.contains("chapter", ignoreCase = true) ||
                trimmed.contains("sponsored", ignoreCase = true) ||
                trimmed.contains("errors", ignoreCase = true) ||
                trimmed.contains("patreon", ignoreCase = true)) &&
            promoLinePatterns.any { it.matches(trimmed) }
        ) {
            return ""
        }

        var cleaned = if ('<' in trimmed) htmlTagRegex.replace(trimmed, " ") else trimmed
        if ('&' in cleaned) {
            cleaned = cleaned
                .replace("&nbsp;", " ")
                .replace("&amp;", " and ")
                .replace("&lt;", " ")
                .replace("&gt;", " ")
                .replace("&quot;", "\"")
                .replace("&apos;", "'")
                .replace("&#39;", "'")
            if ('&' in cleaned) {
                cleaned = htmlEntityRegex.replace(cleaned, " ")
            }
        }
        if (cleaned.contains("http://") || cleaned.contains("https://")) {
            cleaned = urlRegex.replace(cleaned, " ")
        }
        cleaned = whitespaceRegex.replace(cleaned, " ").trim()

        // Must retain at least one letter or digit to be worth speaking aloud.
        if (cleaned.none { it.isLetterOrDigit() }) {
            return ""
        }
        return cleaned
    }

    fun clampSpeed(speed: Float): Float = speed.coerceIn(0.1f, 7.0f)

    fun clampPitch(pitch: Float): Float = pitch.coerceIn(0.1f, 3.0f)

    fun clampDurationMinutes(minutes: Int): Int = minutes.coerceIn(0, 120)

    fun novelPrefsKey(title: String): String = title.trim().lowercase()

    fun makeResumePoint(
        chapterIndex: Int,
        startChar: Int,
        rawText: String,
        savedAtMs: Long = System.currentTimeMillis(),
    ): SentenceResumePoint? {
        val cleaned = cleanSpokenText(rawText)
        if (cleaned.isEmpty() || chapterIndex < 0 || startChar < 0) return null
        val preview = if (cleaned.length > 90) cleaned.take(87).trimEnd() + "…" else cleaned
        return SentenceResumePoint(
            chapterIndex = chapterIndex,
            startChar = startChar,
            sentencePreview = preview,
            savedAtMs = savedAtMs,
        )
    }

    fun sanitizePrefs(prefs: PerNovelTtsPrefs): PerNovelTtsPrefs {
        val safeEngine = when (prefs.engine) {
            EdgeTtsConstants.ENGINE_EDGE -> EdgeTtsConstants.ENGINE_EDGE
            else -> EdgeTtsConstants.ENGINE_SYSTEM
        }
        val safeEdgeVoice = prefs.edgeVoice.trim().ifBlank { EdgeTtsConstants.DEFAULT_VOICE }
        return prefs.copy(
            engine = safeEngine,
            edgeVoice = safeEdgeVoice,
            speed = clampSpeed(prefs.speed),
            pitch = clampPitch(prefs.pitch),
        )
    }

    fun mergeSnapshots(
        existing: AdvancedTtsSnapshot,
        incoming: AdvancedTtsSnapshot,
        includePrefs: Boolean = true,
        includeResumePoints: Boolean = true,
    ): AdvancedTtsSnapshot {
        val nextPrefs = if (includePrefs) {
            LinkedHashMap<String, PerNovelTtsPrefs>(existing.novelPrefs.size + incoming.novelPrefs.size).apply {
                incoming.novelPrefs.forEach { (k, v) ->
                    val normKey = novelPrefsKey(k)
                    if (normKey.isNotEmpty()) put(normKey, sanitizePrefs(v))
                }
                existing.novelPrefs.forEach { (k, v) ->
                    val normKey = novelPrefsKey(k)
                    if (normKey.isNotEmpty()) put(normKey, sanitizePrefs(v))
                }
            }
        } else {
            existing.novelPrefs
        }

        val nextResume = if (includeResumePoints) {
            LinkedHashMap<String, SentenceResumePoint>(existing.resumePoints.size + incoming.resumePoints.size).apply {
                existing.resumePoints.forEach { (k, v) ->
                    val normKey = novelPrefsKey(k)
                    if (normKey.isNotEmpty()) put(normKey, v)
                }
                incoming.resumePoints.forEach { (k, inc) ->
                    val normKey = novelPrefsKey(k)
                    if (normKey.isEmpty()) return@forEach
                    val cur = get(normKey)
                    val shouldTakeIncoming = when {
                        cur == null -> true
                        inc.savedAtMs > cur.savedAtMs -> true
                        inc.savedAtMs == cur.savedAtMs && inc.chapterIndex > cur.chapterIndex -> true
                        inc.savedAtMs == cur.savedAtMs && inc.chapterIndex == cur.chapterIndex && inc.startChar > cur.startChar -> true
                        else -> false
                    }
                    if (shouldTakeIncoming) put(normKey, inc)
                }
            }
        } else {
            existing.resumePoints
        }

        return AdvancedTtsSnapshot(
            novelPrefs = nextPrefs,
            resumePoints = nextResume,
        )
    }
}

object AdvancedTtsStore {
    private const val PREF_FILE = "novel_intent_advanced_tts"
    private const val PREF_KEY_SNAPSHOT = "snapshot_v1"

    private val lock = Any()

    @Volatile
    private var cached: AdvancedTtsSnapshot? = null

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)

    private fun loadLocked(context: Context): AdvancedTtsSnapshot {
        cached?.let { return it }
        val loaded = runCatching {
            val raw = prefs(context).getString(PREF_KEY_SNAPSHOT, null)
            if (raw.isNullOrBlank()) {
                AdvancedTtsSnapshot()
            } else {
                DataStore.mapper.readValue(raw, AdvancedTtsSnapshot::class.java)
            }
        }.onFailure { logError(it) }.getOrDefault(AdvancedTtsSnapshot())
        cached = loaded
        return loaded
    }

    private fun mutate(
        context: Context,
        sync: Boolean = false,
        transform: (AdvancedTtsSnapshot) -> AdvancedTtsSnapshot,
    ): AdvancedTtsSnapshot {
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

    fun getNovelPrefs(context: Context, novelTitle: String): PerNovelTtsPrefs? {
        val key = AdvancedTtsTextProcessor.novelPrefsKey(novelTitle)
        if (key.isEmpty()) return null
        return synchronized(lock) {
            loadLocked(context.applicationContext).novelPrefs[key]
        }
    }

    fun saveNovelPrefs(context: Context, novelTitle: String, prefs: PerNovelTtsPrefs) {
        val key = AdvancedTtsTextProcessor.novelPrefsKey(novelTitle)
        if (key.isEmpty()) return
        val safe = AdvancedTtsTextProcessor.sanitizePrefs(prefs)
        mutate(context) { snap ->
            snap.copy(novelPrefs = snap.novelPrefs + (key to safe))
        }
    }

    fun clearNovelPrefs(context: Context, novelTitle: String) {
        val key = AdvancedTtsTextProcessor.novelPrefsKey(novelTitle)
        if (key.isEmpty()) return
        mutate(context) { snap ->
            snap.copy(novelPrefs = snap.novelPrefs - key)
        }
    }

    fun getResumePoint(context: Context, novelTitle: String): SentenceResumePoint? {
        val key = AdvancedTtsTextProcessor.novelPrefsKey(novelTitle)
        if (key.isEmpty()) return null
        return synchronized(lock) {
            loadLocked(context.applicationContext).resumePoints[key]
        }
    }

    fun saveResumePoint(context: Context, novelTitle: String, point: SentenceResumePoint) {
        val key = AdvancedTtsTextProcessor.novelPrefsKey(novelTitle)
        if (key.isEmpty()) return
        mutate(context) { snap ->
            snap.copy(resumePoints = snap.resumePoints + (key to point))
        }
    }

    fun exportSnapshot(context: Context): AdvancedTtsSnapshot = synchronized(lock) {
        loadLocked(context.applicationContext)
    }

    fun importSnapshot(
        context: Context,
        incoming: AdvancedTtsSnapshot,
        mergeExisting: Boolean,
        includePrefs: Boolean = true,
        includeResumePoints: Boolean = true,
    ): AdvancedTtsSnapshot = mutate(context, sync = true) { current ->
        if (mergeExisting) {
            AdvancedTtsTextProcessor.mergeSnapshots(
                existing = current,
                incoming = incoming,
                includePrefs = includePrefs,
                includeResumePoints = includeResumePoints,
            )
        } else {
            AdvancedTtsSnapshot(
                novelPrefs = if (includePrefs) {
                    incoming.novelPrefs.mapValues { (_, v) -> AdvancedTtsTextProcessor.sanitizePrefs(v) }
                } else {
                    current.novelPrefs
                },
                resumePoints = if (includeResumePoints) {
                    incoming.resumePoints
                } else {
                    current.resumePoints
                },
            )
        }
    }
}
