package com.lagradost.quicknovel

import com.lagradost.quicknovel.MainActivity.Companion.app
import java.net.URLEncoder
import java.util.Locale

data class DictionaryDefinition(
    val definition: String,
    val example: String? = null,
)

data class DictionaryMeaning(
    val partOfSpeech: String,
    val definitions: List<DictionaryDefinition>,
    val synonyms: List<String> = emptyList(),
    val antonyms: List<String> = emptyList(),
)

data class DictionaryEntry(
    val word: String,
    val phonetic: String? = null,
    val meanings: List<DictionaryMeaning> = emptyList(),
)

sealed class DictionaryLookupResult {
    data class Success(val entry: DictionaryEntry) : DictionaryLookupResult()
    data class NotFound(val word: String) : DictionaryLookupResult()
    data class NetworkError(val word: String, val message: String) : DictionaryLookupResult()
}

/**
 * Pure, unit-testable normalization and parsing helpers for word dictionary lookups.
 */
object DictionaryLookupParser {
    private const val MAX_MEANINGS = 4
    private const val MAX_DEFS_PER_MEANING = 3
    private const val MAX_SYNONYMS = 6
    private const val MAX_ANTONYMS = 4

    private val edgePunctRegex = Regex("^[^\\p{L}\\p{N}]+|[^\\p{L}\\p{N}]+$")
    private val whitespaceRegex = Regex("\\s+")
    private val possessiveRegex = Regex("['’]s$", RegexOption.IGNORE_CASE)

    fun normalizeLookupWord(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val firstToken = trimmed.split(whitespaceRegex).firstOrNull { token ->
            token.any { it.isLetter() }
        } ?: trimmed.split(whitespaceRegex).firstOrNull().orEmpty()
        var cleaned = edgePunctRegex.replace(firstToken, "")
        // Strip English possessives such as "king's" or "king’s".
        cleaned = cleaned.replace(possessiveRegex, "")
        return cleaned.trim().lowercase(Locale.ROOT)
    }

    /**
     * Generates a small ordered list of candidate base forms so inflected words
     * (plurals, past tense, gerunds, adverbs) still resolve cleanly.
     */
    fun candidateLookupWords(normalized: String): List<String> {
        if (normalized.isEmpty()) return emptyList()
        val out = LinkedHashSet<String>()
        out.add(normalized)
        if (normalized.length > 4 && normalized.endsWith("ies")) {
            out.add(normalized.dropLast(3) + "y")
        }
        if (normalized.length > 4 && normalized.endsWith("es")) {
            out.add(normalized.dropLast(2))
        }
        if (normalized.length > 3 && normalized.endsWith("s") && !normalized.endsWith("ss")) {
            out.add(normalized.dropLast(1))
        }
        if (normalized.length > 4 && normalized.endsWith("ing")) {
            val stem = normalized.dropLast(3)
            out.add(stem)
            out.add(stem + "e")
            if (stem.length >= 3 && stem[stem.length - 1] == stem[stem.length - 2]) {
                out.add(stem.dropLast(1))
            }
        }
        if (normalized.length > 4 && normalized.endsWith("ed")) {
            val stem = normalized.dropLast(2)
            out.add(stem)
            out.add(stem + "e")
            if (stem.length >= 3 && stem[stem.length - 1] == stem[stem.length - 2]) {
                out.add(stem.dropLast(1))
            }
        }
        if (normalized.length > 4 && normalized.endsWith("ly")) {
            out.add(normalized.dropLast(2))
        }
        return out.filter { it.length >= 2 }.take(4)
    }

    /**
     * Parses a JSON response array from https://api.dictionaryapi.dev/api/v2/entries/en/<word>
     * using Jackson so it works identically on Android and JVM unit tests.
     */
    fun parseDictionaryResponse(jsonBody: String, fallbackWord: String): DictionaryEntry? {
        if (jsonBody.isBlank()) return null
        val root = runCatching { DataStore.mapper.readTree(jsonBody) }.getOrNull() ?: return null
        if (!root.isArray || root.size() == 0) return null

        var displayWord = fallbackWord
        var phonetic: String? = null
        val meaningsByPos = LinkedHashMap<String, MutableMeaning>()

        for (entryNode in root) {
            if (!entryNode.isObject) continue
            val wordText = entryNode.path("word").asText("").trim()
            if (displayWord == fallbackWord && wordText.isNotEmpty()) {
                displayWord = wordText
            }
            if (phonetic.isNullOrBlank()) {
                val direct = entryNode.path("phonetic").asText("").trim()
                if (direct.isNotEmpty()) {
                    phonetic = direct
                } else {
                    val phoneticsArr = entryNode.path("phonetics")
                    if (phoneticsArr.isArray) {
                        for (pNode in phoneticsArr) {
                            val txt = pNode.path("text").asText("").trim()
                            if (txt.isNotEmpty()) {
                                phonetic = txt
                                break
                            }
                        }
                    }
                }
            }

            val meaningsArr = entryNode.path("meanings")
            if (!meaningsArr.isArray) continue
            for (mNode in meaningsArr) {
                val pos = mNode.path("partOfSpeech").asText("").trim().lowercase(Locale.ROOT)
                if (pos.isEmpty()) continue
                if (!meaningsByPos.containsKey(pos) && meaningsByPos.size >= MAX_MEANINGS) continue
                val acc = meaningsByPos.getOrPut(pos) { MutableMeaning(pos) }

                mNode.path("synonyms").takeIf { it.isArray }?.forEach { syn ->
                    val valText = syn.asText("").trim()
                    if (valText.isNotEmpty() && !valText.equals(displayWord, ignoreCase = true) && acc.synonyms.size < MAX_SYNONYMS) {
                        acc.synonyms.add(valText)
                    }
                }
                mNode.path("antonyms").takeIf { it.isArray }?.forEach { ant ->
                    val valText = ant.asText("").trim()
                    if (valText.isNotEmpty() && !valText.equals(displayWord, ignoreCase = true) && acc.antonyms.size < MAX_ANTONYMS) {
                        acc.antonyms.add(valText)
                    }
                }

                val defsArr = mNode.path("definitions")
                if (!defsArr.isArray) continue
                for (dNode in defsArr) {
                    val defText = dNode.path("definition").asText("").trim()
                    if (defText.isEmpty()) continue
                    if (acc.definitions.size < MAX_DEFS_PER_MEANING &&
                        acc.definitions.none { it.definition.equals(defText, ignoreCase = true) }
                    ) {
                        val exText = dNode.path("example").asText("").trim().ifEmpty { null }
                        acc.definitions.add(DictionaryDefinition(definition = defText, example = exText))
                    }
                    dNode.path("synonyms").takeIf { it.isArray }?.forEach { syn ->
                        val valText = syn.asText("").trim()
                        if (valText.isNotEmpty() && !valText.equals(displayWord, ignoreCase = true) && acc.synonyms.size < MAX_SYNONYMS) {
                            acc.synonyms.add(valText)
                        }
                    }
                    dNode.path("antonyms").takeIf { it.isArray }?.forEach { ant ->
                        val valText = ant.asText("").trim()
                        if (valText.isNotEmpty() && !valText.equals(displayWord, ignoreCase = true) && acc.antonyms.size < MAX_ANTONYMS) {
                            acc.antonyms.add(valText)
                        }
                    }
                }
            }
        }

        val meanings = meaningsByPos.values
            .filter { it.definitions.isNotEmpty() }
            .map { acc ->
                DictionaryMeaning(
                    partOfSpeech = acc.partOfSpeech,
                    definitions = acc.definitions.toList(),
                    synonyms = acc.synonyms.toList(),
                    antonyms = acc.antonyms.toList(),
                )
            }
        if (meanings.isEmpty()) return null
        return DictionaryEntry(
            word = displayWord,
            phonetic = phonetic,
            meanings = meanings,
        )
    }

    private class MutableMeaning(val partOfSpeech: String) {
        val definitions = ArrayList<DictionaryDefinition>()
        val synonyms = LinkedHashSet<String>()
        val antonyms = LinkedHashSet<String>()
    }
}

object DictionaryRepository {
    private const val MAX_CACHE_SIZE = 120
    private val cacheLock = Any()
    private val cache = object : LinkedHashMap<String, DictionaryEntry>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, DictionaryEntry>?): Boolean {
            return size > MAX_CACHE_SIZE
        }
    }

    suspend fun lookup(rawText: String): DictionaryLookupResult {
        val normalized = DictionaryLookupParser.normalizeLookupWord(rawText)
        if (normalized.isEmpty()) {
            return DictionaryLookupResult.NotFound(rawText.trim())
        }

        synchronized(cacheLock) {
            cache[normalized]?.let { return DictionaryLookupResult.Success(it) }
        }

        val candidates = DictionaryLookupParser.candidateLookupWords(normalized)
        var lastNetworkError: String? = null
        var anyResponseReachedServer = false

        for (candidate in candidates) {
            synchronized(cacheLock) {
                cache[candidate]?.let { cached ->
                    cache[normalized] = cached
                    return DictionaryLookupResult.Success(cached)
                }
            }
            val encoded = URLEncoder.encode(candidate, "UTF-8")
            val url = "https://api.dictionaryapi.dev/api/v2/entries/en/$encoded"
            try {
                val response = app.get(url, timeout = 12)
                anyResponseReachedServer = true
                if (response.code == 404) {
                    continue
                }
                if (response.code !in 200..299) {
                    lastNetworkError = "Dictionary returned HTTP ${response.code}"
                    continue
                }
                val parsed = DictionaryLookupParser.parseDictionaryResponse(response.text, candidate)
                if (parsed != null) {
                    synchronized(cacheLock) {
                        cache[candidate] = parsed
                        cache[normalized] = parsed
                    }
                    return DictionaryLookupResult.Success(parsed)
                }
            } catch (t: Throwable) {
                lastNetworkError = t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName
            }
        }

        return if (!anyResponseReachedServer && lastNetworkError != null) {
            DictionaryLookupResult.NetworkError(normalized, lastNetworkError)
        } else {
            DictionaryLookupResult.NotFound(normalized)
        }
    }
}
