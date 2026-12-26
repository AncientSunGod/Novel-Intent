package com.lagradost.quicknovel

import android.content.Context
import android.content.SharedPreferences
import com.lagradost.quicknovel.mvvm.logError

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
        if (promoLinePatterns.any { it.matches(trimmed) }) {
            return ""
        }

        var cleaned = htmlTagRegex.replace(trimmed, " ")
        cleaned = cleaned
            .replace("&nbsp;", " ")
            .replace("&amp;", " and ")
            .replace("&lt;", " ")
            .replace("&gt;", " ")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
        cleaned = htmlEntityRegex.replace(cleaned, " ")
        cleaned = urlRegex.replace(cleaned, " ")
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
        transform: (AdvancedTtsSnapshot) -> AdvancedTtsSnapshot,
    ): AdvancedTtsSnapshot {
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
}
