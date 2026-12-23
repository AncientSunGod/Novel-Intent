package com.lagradost.quicknovel.providers

import com.lagradost.quicknovel.LoadResponse
import com.lagradost.quicknovel.MainAPI
import com.lagradost.quicknovel.SearchResponse
import com.lagradost.quicknovel.StreamResponse
import com.lagradost.quicknovel.extensions.ExtensionMainAPI
import com.lagradost.quicknovel.network.CloudflareChallengeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

enum class DiagnosticStatus {
    OK,
    CLOUDFLARE,
    EMPTY,
    ERROR,
}

data class ProviderDiagnosticResult(
    val providerName: String,
    val lang: String,
    val isExtension: Boolean,
    val status: DiagnosticStatus,
    val latencyMs: Long,
    val searchCount: Int = 0,
    val mainPageCount: Int? = null,
    val chapterCount: Int? = null,
    val chapterHtmlLength: Int? = null,
    val httpStatus: Int? = null,
    val cloudflareDetected: Boolean = false,
    val sampleBookTitle: String? = null,
    val message: String,
)

object ProviderDiagnostics {
    private val HTTP_STATUS_REGEX = Regex("""\b([45]\d{2}|2\d{2}|3\d{2})\b""")

    suspend fun diagnoseSingle(
        api: MainAPI,
        query: String = "shadow",
        deepCheck: Boolean = false,
        timeoutMs: Long = if (deepCheck) 35_000L else 20_000L,
    ): ProviderDiagnosticResult = withContext(Dispatchers.IO) {
        val startedNs = System.nanoTime()
        val isExt = api is ExtensionMainAPI
        try {
            val probeQuery = query.trim().ifBlank { "shadow" }
            val outcome = withTimeout(timeoutMs) {
                val searchResults: List<SearchResponse> = api.search(probeQuery).orEmpty()
                val mainPageResults: List<SearchResponse>? = if (api.hasMainPage && deepCheck) {
                    runCatching { api.loadMainPage(1, null, null, null).list }.getOrNull()
                } else {
                    null
                }
                val firstBook = searchResults.firstOrNull() ?: mainPageResults?.firstOrNull()
                var loadedChapters: Int? = null
                var chapterHtmlChars: Int? = null
                if (deepCheck && firstBook != null) {
                    val book: LoadResponse? = api.load(firstBook.url)
                    if (book is StreamResponse) {
                        loadedChapters = book.data.size
                        val firstChapter = book.data.firstOrNull()
                        if (firstChapter != null) {
                            chapterHtmlChars = api.loadHtml(firstChapter.url)?.length ?: 0
                        }
                    }
                }
                Triple(
                    searchResults,
                    mainPageResults,
                    Triple(firstBook?.name, loadedChapters, chapterHtmlChars),
                )
            }
            val elapsedMs = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(1L)
            val searchResults = outcome.first
            val mainPageResults = outcome.second
            val (bookTitle, chapters, htmlChars) = outcome.third
            val emptyResults = searchResults.isEmpty() && (mainPageResults == null || mainPageResults.isEmpty())
            val status = if (emptyResults) DiagnosticStatus.EMPTY else DiagnosticStatus.OK
            val summary = buildString {
                append("${searchResults.size} search hit(s)")
                mainPageResults?.let { append(" · ${it.size} listing(s)") }
                chapters?.let { append(" · $it chapter(s)") }
                htmlChars?.let { append(" · $it chapter chars") }
                if (emptyResults) {
                    append(" (probe returned 0 matches for \"$probeQuery\")")
                }
            }
            ProviderDiagnosticResult(
                providerName = api.name,
                lang = api.lang,
                isExtension = isExt,
                status = status,
                latencyMs = elapsedMs,
                searchCount = searchResults.size,
                mainPageCount = mainPageResults?.size,
                chapterCount = chapters,
                chapterHtmlLength = htmlChars,
                httpStatus = 200,
                cloudflareDetected = false,
                sampleBookTitle = bookTitle,
                message = summary,
            )
        } catch (error: Throwable) {
            val elapsedMs = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(1L)
            val cf = CloudflareChallengeManager.findCloudflareChallenge(error)
            val rawMessage = generateSequence(error) { it.cause }
                .take(6)
                .mapNotNull { it.message?.takeIf(String::isNotBlank) }
                .firstOrNull()
                ?: error.javaClass.simpleName
            val detectedCf = cf != null ||
                rawMessage.contains("cloudflare", ignoreCase = true) ||
                rawMessage.contains("turnstile", ignoreCase = true) ||
                rawMessage.contains("just a moment", ignoreCase = true) ||
                rawMessage.contains("verification required", ignoreCase = true)
            val extractedHttp = if (cf != null) {
                403
            } else {
                HTTP_STATUS_REGEX.find(rawMessage)?.groupValues?.getOrNull(1)?.toIntOrNull()
            }
            ProviderDiagnosticResult(
                providerName = api.name,
                lang = api.lang,
                isExtension = isExt,
                status = if (detectedCf) DiagnosticStatus.CLOUDFLARE else DiagnosticStatus.ERROR,
                latencyMs = elapsedMs,
                httpStatus = extractedHttp,
                cloudflareDetected = detectedCf,
                message = rawMessage,
            )
        }
    }

    suspend fun diagnoseBatch(
        apis: List<MainAPI>,
        query: String = "shadow",
        deepCheck: Boolean = false,
        concurrency: Int = 4,
        onProgress: (completed: Int, total: Int, latest: ProviderDiagnosticResult) -> Unit = { _, _, _ -> },
    ): List<ProviderDiagnosticResult> = coroutineScope {
        val uniqueApis = apis.distinctBy { it.name }
        if (uniqueApis.isEmpty()) return@coroutineScope emptyList()
        val semaphore = Semaphore(concurrency.coerceIn(1, 8))
        val completedCounter = java.util.concurrent.atomic.AtomicInteger(0)
        val total = uniqueApis.size
        uniqueApis.map { api ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    diagnoseSingle(
                        api = api,
                        query = query,
                        deepCheck = deepCheck,
                    ).also { result ->
                        val done = completedCounter.incrementAndGet()
                        onProgress(done, total, result)
                    }
                }
            }
        }.awaitAll()
    }
}
