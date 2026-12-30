package com.lagradost.quicknovel.providers

import com.fasterxml.jackson.annotation.JsonProperty
import java.net.URLEncoder
import com.lagradost.quicknovel.ChapterData
import com.lagradost.quicknovel.ErrorLoadingException
import com.lagradost.quicknovel.HeadMainPageResponse
import com.lagradost.quicknovel.LoadResponse
import com.lagradost.quicknovel.MainAPI
import com.lagradost.quicknovel.R
import com.lagradost.quicknovel.Score
import com.lagradost.quicknovel.SearchResponse
import com.lagradost.quicknovel.USER_AGENT
import com.lagradost.quicknovel.UserReview
import com.lagradost.quicknovel.fixUrl
import com.lagradost.quicknovel.fixUrlNull
import com.lagradost.quicknovel.newChapterData
import com.lagradost.quicknovel.newReview
import com.lagradost.quicknovel.newSearchResponse
import com.lagradost.quicknovel.newStreamResponse
import com.lagradost.quicknovel.setStatus
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.parser.Parser
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

internal data class ParsedNovelFireChapter(
    val name: String,
    val url: String,
)

private val ZERO_WIDTH_REGEX = Regex("""[\u200B-\u200D\uFEFF]""")
private val POST_ID_REGEX = Regex("""(?:report-post_id|post_id|postId|novel_id)\s*[:=]\s*["']?(\d+)["']?""")
private val REDIRECT_LOCATION_REGEX = Regex("""window\.location(?:\.href)?\s*=\s*["']([^"']+)["']""")
private val COMBINING_MARKS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
private val NON_ALNUM_REGEX = Regex("[^a-z0-9]")
private val NON_DIGIT_REGEX = Regex("[^0-9]")
private val PAGE_PARAM_REGEX = Regex("""page=(\d+)""")

internal fun normalizeNovelFireNovelUrl(url: String): String {
    val clean = url.substringBefore("?").substringBefore("#").trimEnd('/')
    return if (clean.endsWith("/chapters", ignoreCase = true)) {
        clean.substring(0, clean.length - "/chapters".length).trimEnd('/')
    } else {
        clean
    }
}

internal fun deriveNovelFireOrigin(url: String, fallbackMainUrl: String = "https://novelfire.net"): String {
    val uri = runCatching { java.net.URI(url) }.getOrNull()
    val scheme = uri?.scheme?.takeIf { it.isNotBlank() }
    val authority = uri?.rawAuthority?.takeIf { it.isNotBlank() }
    return if (scheme != null && authority != null) {
        "$scheme://$authority"
    } else {
        fallbackMainUrl.trimEnd('/')
    }
}

internal fun cleanNovelFireChapterTitle(rawTitle: String?, fallbackChapterNumber: String): String {
    val decoded = Parser.unescapeEntities(rawTitle.orEmpty(), false)
        .replace(ZERO_WIDTH_REGEX, "")
        .replace("&nbsp;", " ")
        .trim()
    return decoded.ifBlank { "Chapter $fallbackChapterNumber" }
}

internal fun extractNovelFirePostId(document: Document): String? {
    sequenceOf(
        document.selectFirst("a#novel-report")?.attr("report-post_id"),
        document.selectFirst("[report-post_id]")?.attr("report-post_id"),
        document.selectFirst("[data-post-id]")?.attr("data-post-id"),
        document.selectFirst("[data-novel-id]")?.attr("data-novel-id"),
    ).firstOrNull { !it.isNullOrBlank() }?.trim()?.let { return it }

    val scriptText = document.select("script").joinToString("\n") { script ->
        script.data().ifBlank { script.html() }
    }
    return POST_ID_REGEX
        .find(scriptText)
        ?.groupValues
        ?.getOrNull(1)
        ?.takeIf { it.isNotEmpty() }
}

internal fun parseNovelFireArchiveChapters(
    document: Document,
    mainUrl: String = "https://novelfire.net",
): List<ParsedNovelFireChapter> {
    val root = mainUrl.trimEnd('/')
    return document.select(".chapter-list li").mapNotNull { element ->
        val link = element.selectFirst("a[href]") ?: return@mapNotNull null
        val rawHref = link.attr("href").trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        val fullUrl = when {
            rawHref.startsWith("http://") || rawHref.startsWith("https://") -> rawHref
            rawHref.startsWith("/") -> "$root$rawHref"
            else -> "$root/$rawHref"
        }
        val rawTitle = link.attr("title").trim().takeIf { it.isNotEmpty() }
            ?: link.text().trim().takeIf { it.isNotEmpty() }
            ?: return@mapNotNull null
        val title = cleanNovelFireChapterTitle(rawTitle, "")
            .takeIf { it.isNotBlank() } ?: return@mapNotNull null
        ParsedNovelFireChapter(title, fullUrl)
    }
}

internal fun parseNovelFireAjaxChapters(
    root: NovelFireAPI.AjaxChapterRoot,
    novelBaseUrl: String,
): List<ChapterData> {
    val normalizedBase = novelBaseUrl.trimEnd('/')
    return root.data.orEmpty()
        .mapNotNull { item ->
            val rawSort = item.nSort?.trim() ?: return@mapNotNull null
            val chapterNumber = rawSort.toDoubleOrNull() ?: return@mapNotNull null
            val chapterSlug = if (chapterNumber % 1.0 == 0.0) {
                chapterNumber.toLong().toString()
            } else {
                rawSort
            }
            val rawTitle = item.title?.takeIf { it.isNotBlank() }
                ?: item.slug?.takeIf { it.isNotBlank() }
            val cleanTitle = cleanNovelFireChapterTitle(rawTitle, chapterSlug)
            val chapterUrl = "$normalizedBase/chapter-$chapterSlug"
            chapterNumber to ChapterData(
                name = cleanTitle,
                url = chapterUrl,
                dateOfRelease = item.createdAt,
            )
        }
        .sortedBy { it.first }
        .map { it.second }
        .distinctBy { it.url }
}

internal fun extractNovelFireRedirectUrl(document: Document): String? {
    if (document.selectFirst("div#content, div.chapter-content, #chapter-content") != null) return null
    val scriptText = document.select("script").joinToString("\n") { script ->
        script.data().ifBlank { script.html() }
    }
    return REDIRECT_LOCATION_REGEX
        .find(scriptText)
        ?.groupValues
        ?.getOrNull(1)
        ?.replace("\\/", "/")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
}

internal fun parseNovelFireChapterHtml(
    document: Document,
    normalize: (String) -> String = { text ->
        text.lowercase()
            .replace(COMBINING_MARKS_REGEX, "")
            .replace(NON_ALNUM_REGEX, "")
    },
): String? {
    var title = document.selectFirst("span.chapter-title")?.text().orEmpty()
    val contentElement = document.selectFirst("div#content, div.chapter-content, #chapter-content") ?: return null
    contentElement.selectFirst("p")?.let { p ->
        if (title.isNotBlank() && normalize(p.text()) == normalize(title)) {
            title = ""
        }
    }
    contentElement.select("img[src*=disable-blocker.jpg], script, style, ins").forEach { it.remove() }
    contentElement.select("*").forEach { element ->
        val tag = element.tagName()
        if (tag.length > 5 && tag.startsWith("nf", ignoreCase = true)) {
            element.remove()
        }
    }
    val bodyHtml = contentElement.html().replace("&nbsp;", " ").trim()
    if (bodyHtml.isEmpty()) return null
    return if (title.isEmpty()) bodyHtml else "<p>$title</p><br>$bodyHtml"
}

internal fun checkNovelFireHttpResponse(
    statusCode: Int,
    body: String,
    url: String,
    headers: okhttp3.Headers? = null,
    providerName: String = "NovelFire",
    throwOnNotFound: Boolean = false,
) {
    val resolvedHost = runCatching { java.net.URI(url).host }.getOrNull() ?: "novelfire.net"
    if (com.lagradost.quicknovel.network.isCloudflareChallengeResponse(
            statusCode = statusCode,
            cfRay = headers?.get("cf-ray"),
            server = headers?.get("server"),
            cfMitigated = headers?.get("cf-mitigated"),
            location = headers?.get("location"),
            bodySample = body.take(8192),
        )
    ) {
        throw com.lagradost.quicknovel.network.CloudflareChallengeException(
            url = url,
            host = resolvedHost,
            message = "Cloudflare verification required for $resolvedHost. Tap 'Open verification' to continue.",
        )
    }
    if (statusCode == 429 || body.contains("You are being rate limited", ignoreCase = true)) {
        throw ErrorLoadingException("$providerName is rate limiting requests (HTTP 429). Please wait a few seconds and retry.")
    }
    if (throwOnNotFound && statusCode == 404) {
        throw ErrorLoadingException("$providerName Ajax chapter endpoint returned HTTP 404.")
    }
    if (statusCode == 403 || statusCode in 500..599) {
        throw ErrorLoadingException("$providerName returned HTTP $statusCode. Try again or use Open in Browser.")
    }
}

object NovelFireProvider : NovelFireAPI()

open class NovelFireAPI : MainAPI() {
    override val usesCloudFlareKiller = true
    override val name = "NovelFire"
    override val mainUrl = "https://novelfire.net"
    override val iconId = R.drawable.icon_novelfire
    override val rateLimitTime = 500L
    override val hasMainPage = true
    override val hasReviews = true
    // novel phoenix uses novel instead of book
    open val sectionUrl = "book"
    override val mainCategories = listOf(
        "All" to "status-all",
        "Completed" to "status-completed",
        "Ongoing" to "status-ongoing"
    )
    override val orderBys =
        listOf("Popular" to "sort-popular", "New" to "sort-new", "Updates" to "sort-latest-release")

    override val tags = listOf(
        "All" to "all",
        "Action" to "action",
        "Adventure" to "adventure",
        "Anime" to "anime",
        "Arts" to "arts",
        "Comedy" to "comedy",
        "Drama" to "drama",
        "Eastern" to "eastern",
        "Fan-fiction" to "fan-fiction",
        "Fantasy" to "fantasy",
        "Game" to "game",
        "Gender-bender" to "gender-bender",
        "Harem" to "harem",
        "Historical" to "historical",
        "Horror" to "horror",
        "Isekai" to "isekai",
        "Josei" to "josei",
        "Lgbt" to "lgbt",
        "Magic" to "magic",
        "Magical-realism" to "magical-realism",
        "Manhua" to "manhua",
        "Martial-arts" to "martial-arts",
        "Mecha" to "mecha",
        "Military" to "military",
        "Modern-life" to "modern-life",
        "Movies" to "movies",
        "Mystery" to "mystery",
        "Other" to "other",
        "Psychological" to "psychological",
        "Realistic-fiction" to "realistic-fiction",
        "Reincarnation" to "reincarnation",
        "Romance" to "romance",
        "School-life" to "school-life",
        "Sci-fi" to "sci-fi",
        "Seinen" to "seinen",
        "Shoujo" to "shoujo",
        "Shoujo-ai" to "shoujo-ai",
        "Shounen" to "shounen",
        "Shounen-ai" to "shounen-ai",
        "Slice-of-life" to "slice-of-life",
        "Sports" to "sports",
        "Supernatural" to "supernatural",
        "System" to "system",
        "Tragedy" to "tragedy",
        "Urban" to "urban",
        "Urban-life" to "urban-life",
        "Video-games" to "video-games",
        "War" to "war",
        "Wuxia" to "wuxia",
        "Xianxia" to "xianxia",
        "Xuanhuan" to "xuanhuan",
        "Yaoi" to "yaoi",
        "Yuri" to "yuri"
    )

    protected fun browserHeaders(referer: String = "${mainUrl.trimEnd('/')}/"): Map<String, String> = mapOf(
        "User-Agent" to USER_AGENT,
        "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
        "Accept-Language" to "en-US,en;q=0.9",
        "Referer" to referer,
    )

    private fun parseNovelCards(document: Document): List<SearchResponse> {
        return document.select("li.novel-item").mapNotNull { select ->
            val node = select.selectFirst("h4.novel-title a[href], h4 a[href], a[href]")
                ?: select.selectFirst("a[title]")
                ?: return@mapNotNull null
            val rawHref = node.attr("href").trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val href = fixUrlNull(rawHref) ?: return@mapNotNull null
            val title = node.attr("title").trim()
                .ifBlank { select.selectFirst("h4.novel-title, .novel-title, h4")?.text()?.trim().orEmpty() }
                .ifBlank { node.text().trim() }
            if (title.isBlank()) return@mapNotNull null

            newSearchResponse(
                name = title,
                url = href
            ) {
                posterUrl = fixUrlNull(
                    select.selectFirst("img")?.let { img ->
                        img.attr("data-src")
                            .ifBlank { img.attr("data-lazy-src") }
                            .ifBlank { img.attr("src") }
                    }
                )
            }
        }
    }

    override suspend fun loadMainPage(
        page: Int,
        mainCategory: String?,
        orderBy: String?,
        tag: String?
    ): HeadMainPageResponse {
        val safeTag = tag?.takeIf { it.isNotBlank() } ?: "all"
        val safeOrder = orderBy?.takeIf { it.isNotBlank() } ?: "sort-popular"
        val safeCategory = mainCategory?.takeIf { it.isNotBlank() } ?: "status-all"
        val url = "$mainUrl/genre-$safeTag/$safeOrder/$safeCategory/all-novel?page=$page"
        val response = app.get(url, headers = browserHeaders())
        checkNovelFireHttpResponse(
            statusCode = response.code,
            body = response.text,
            url = response.url,
            headers = response.headers,
            providerName = name,
        )

        var returnValue = parseNovelCards(response.document)
        var resolvedUrl = url

        if (returnValue.isEmpty() && page >= 1) {
            val advSort = when (safeOrder) {
                "sort-new" -> "abc"
                "sort-latest-release" -> "date"
                else -> "rank-top"
            }
            val advStatus = when (safeCategory) {
                "status-completed" -> "1"
                "status-ongoing" -> "0"
                else -> "-1"
            }
            val advUrl = "$mainUrl/search-adv?sort=$advSort&status=$advStatus&page=$page"
            val advResponse = app.get(advUrl, headers = browserHeaders())
            checkNovelFireHttpResponse(
                statusCode = advResponse.code,
                body = advResponse.text,
                url = advResponse.url,
                headers = advResponse.headers,
                providerName = name,
            )
            val fallbackItems = parseNovelCards(advResponse.document)
            if (fallbackItems.isNotEmpty()) {
                returnValue = fallbackItems
                resolvedUrl = advUrl
            }
        }
        return HeadMainPageResponse(resolvedUrl, returnValue)
    }

    override suspend fun load(url: String): LoadResponse {
        val cleanUrl = fixUrl(url)
        val response = app.get(cleanUrl, headers = browserHeaders())
        checkNovelFireHttpResponse(
            statusCode = response.code,
            body = response.text,
            url = response.url,
            headers = response.headers,
            providerName = name,
        )
        val document = response.document
        val canonicalUrl = normalizeNovelFireNovelUrl(fixUrl(response.url.ifBlank { cleanUrl }))
        val origin = deriveNovelFireOrigin(canonicalUrl, mainUrl)
        val infoDiv = document.select("div.novel-info")

        val title = infoDiv.selectFirst("h1.novel-title")?.text()
            ?: document.selectFirst("h1.novel-title, .novel-title, h1")?.text()
            ?: throw ErrorLoadingException("Title not found")
        val id = extractNovelFirePostId(document)
        val chapters = getChapters(canonicalUrl, id)

        return newStreamResponse(title, canonicalUrl, chapters) {
            this.author = infoDiv.selectFirst("div.author > a, .author .property-item > span")?.text()
            this.posterUrl = fixUrlNull(
                document.selectFirst("figure.cover img, .cover img")?.let { img ->
                    img.attr("data-src")
                        .ifBlank { img.attr("data-lazy-src") }
                        .ifBlank { img.attr("src") }
                }
            )
            this.synopsis =
                document.selectFirst("meta[itemprop=description]")?.attr("content")
                    ?: document.selectFirst("div.summary > div, .summary .content")?.html() ?: ""

            this.tags = infoDiv.select("div.categories ul li, .categories .property-item").mapNotNull {
                it.text().trim().takeIf { text -> text.isNotEmpty() }
            }

            infoDiv.select("div.header-stats span").forEach { span ->
                if (span.text().contains("Status")) {
                    setStatus(span.selectFirst("strong")?.text())
                } else if (span.text().contains("Views")) {
                    this.views = span.selectFirst("strong")?.ownText()?.trim()?.let {
                        if (it.contains("k", true)) it.replace("k", "", true).toFloatOrNull()
                            ?.times(1000)?.roundToInt()
                        else if (it.contains("m", true)) it.replace("m", "", true).toFloatOrNull()
                            ?.times(1000000)?.roundToInt()
                        else it.toIntOrNull()
                    }
                }
            }

            this.peopleVoted =
                document.selectFirst("div.novel-body.container a.grdbtn.reviews-latest-container p.latest.text1row")
                    ?.text()
                    ?.replace(NON_DIGIT_REGEX, "")
                    ?.trim()
                    ?.toIntOrNull() ?: 0
            score = Score.from5(document.selectFirst("div.rating strong.nub")?.text())
            related = id?.let { runCatching { getRelated(it, origin) }.getOrDefault(emptyList()) } ?: emptyList()
            reviewData = id
        }
    }

    open suspend fun getChapters(url: String, id: String?): List<ChapterData> {
        val cleanNovelUrl = normalizeNovelFireNovelUrl(url)
        val origin = deriveNovelFireOrigin(cleanNovelUrl, mainUrl)
        val bookSlug = cleanNovelUrl.substringAfterLast("/")
        if (bookSlug.isBlank()) return emptyList()
        val novelBaseUrl = if (cleanNovelUrl.removePrefix(origin).trim('/').contains('/')) {
            cleanNovelUrl
        } else {
            "$origin/$sectionUrl/$bookSlug"
        }

        if (!id.isNullOrBlank()) {
            val ajaxChapters = runCatching {
                val ajaxUrl = "$origin/ajax/listChapterDataAjax"
                val response = app.get(
                    ajaxUrl,
                    headers = mapOf(
                        "User-Agent" to USER_AGENT,
                        "Referer" to cleanNovelUrl,
                        "Accept" to "application/json, text/javascript, */*; q=0.01",
                        "X-Requested-With" to "XMLHttpRequest",
                    ),
                    params = mapOf(
                        "draw" to "1",
                        "columns[0][data]" to "n_sort",
                        "columns[0][name]" to "cmm_posts_detail.n_sort",
                        "columns[0][searchable]" to "true",
                        "columns[0][orderable]" to "true",
                        "columns[0][search][value]" to "",
                        "columns[0][search][regex]" to "false",
                        "columns[1][data]" to "bookmark_created_at",
                        "columns[1][name]" to "bookmark_chapters.created_at",
                        "columns[1][searchable]" to "false",
                        "columns[1][orderable]" to "true",
                        "columns[1][search][value]" to "",
                        "columns[1][search][regex]" to "false",
                        "order[0][column]" to "0",
                        "order[0][dir]" to "asc",
                        "order[0][name]" to "cmm_posts_detail.n_sort",
                        "start" to "0",
                        "length" to "-1",
                        "search[value]" to "",
                        "search[regex]" to "false",
                        "post_id" to id,
                        "only_bookmark" to "false",
                        // Avoid serving a cached, stale DataTables response.
                        "_" to System.currentTimeMillis().toString()
                    )
                )
                checkNovelFireHttpResponse(
                    statusCode = response.code,
                    body = response.text,
                    url = response.url,
                    headers = response.headers,
                    providerName = name,
                    throwOnNotFound = true,
                )
                val parsedRoot = response.parsed<AjaxChapterRoot>()
                parseNovelFireAjaxChapters(parsedRoot, novelBaseUrl)
            }.getOrElse { error ->
                if (error is kotlinx.coroutines.CancellationException) throw error
                if (com.lagradost.quicknovel.network.CloudflareChallengeManager.findCloudflareChallenge(error) != null) {
                    throw error
                }
                if (error is ErrorLoadingException && error.message.orEmpty().contains("429")) {
                    throw error
                }
                emptyList()
            }

            if (ajaxChapters.isNotEmpty()) return ajaxChapters
        }

        // Fall back to the novel's paginated HTML chapter archive so novels never show 0 chapters
        // even when #novel-report or DataTables AJAX is unavailable.
        val allChapters = mutableListOf<ChapterData>()
        val seenUrls = HashSet<String>()
        var page = 1
        var maxPage = 1
        while (page <= maxPage && page <= 100) {
            val archiveUrl = "$novelBaseUrl/chapters?page=$page"
            val archiveResponse = app.get(archiveUrl, headers = browserHeaders(cleanNovelUrl))
            checkNovelFireHttpResponse(
                statusCode = archiveResponse.code,
                body = archiveResponse.text,
                url = archiveResponse.url,
                headers = archiveResponse.headers,
                providerName = name,
            )
            val archiveDocument = archiveResponse.document
            if (page == 1) {
                val discoveredMax = archiveDocument.select(
                    "ul.pagination a[href*=page=], .pagination a[href*=page=], a.page-link[href*=page=]"
                )
                    .mapNotNull { PAGE_PARAM_REGEX.find(it.attr("href"))?.groupValues?.getOrNull(1)?.toIntOrNull() }
                    .maxOrNull() ?: 1
                maxPage = discoveredMax.coerceIn(1, 100)
            }
            val parsed = parseNovelFireArchiveChapters(archiveDocument, origin)
            val newItems = parsed.filter { seenUrls.add(it.url) }.map { newChapterData(it.name, it.url) }
            if (newItems.isEmpty()) break
            allChapters.addAll(newItems)
            if (page == maxPage && archiveDocument.selectFirst("a[rel=next][href]") != null && maxPage < 100) {
                maxPage++
            }
            page++
        }
        return allChapters
    }

    suspend fun getRelated(id: String, origin: String = mainUrl.trimEnd('/')): List<SearchResponse> {
        val url = "${origin.trimEnd('/')}/ajax/novelYouMayLike?post_id=$id"
        val response = app.get(url, headers = browserHeaders())
        checkNovelFireHttpResponse(
            statusCode = response.code,
            body = response.text,
            url = response.url,
            headers = response.headers,
            providerName = name,
        )
        val document = response.parsed<RelatedResponse>()
        return Jsoup.parse(document.html).select("li.novel-item").mapNotNull { element ->
            val href = element.selectFirst("a[href]")?.attr("href") ?: return@mapNotNull null
            val title = element.selectFirst("h5")?.text() ?: return@mapNotNull null
            newSearchResponse(
                name = title,
                url = href
            ) {
                posterUrl = fixUrlNull(
                    element.selectFirst("img")?.let { img ->
                        img.attr("data-src")
                            .ifBlank { img.attr("data-lazy-src") }
                            .ifBlank { img.attr("src") }
                    }
                )
            }
        }
    }

    companion object {
        /** Dirty, but otherwise we have to update the mainapi too much */
        private val reviewCursor: ConcurrentHashMap<Pair<String, Int>, String> = ConcurrentHashMap()
    }

    override suspend fun loadReviews(url: String, page: Int, data: String?): List<UserReview> {
        val id = data ?: return emptyList()
        val cursor = if (page == 1) {
            ""
        } else {
            reviewCursor[id to page] ?: return emptyList()
        }

        val origin = deriveNovelFireOrigin(url, mainUrl)
        val realUrl = "$origin/comment/show?post_id=$id&chapter_id=&order_by=newest&cursor=$cursor"
        val response = app.get(realUrl, headers = browserHeaders())
        checkNovelFireHttpResponse(
            statusCode = response.code,
            body = response.text,
            url = response.url,
            headers = response.headers,
            providerName = name,
        )
        val res = response.parsed<PostsResponse>()

        if (res.nextCursor.isNotBlank())
            reviewCursor[id to (page + 1)] = res.nextCursor

        val reviews = Jsoup.parse(res.html).select("li:has(.comment-item)")

        return reviews.mapNotNull { r ->
            val header = r.selectFirst("div.comment-header")
            val body = r.selectFirst("div.comment-body")

            val reviewContent = body?.selectFirst(".comment-text")
            val isSpoiler = reviewContent?.attr("data-spoiler") == "1"
            val reviewTxt = reviewContent?.html()

            newReview(reviewTxt ?: return@mapNotNull null) {
                username = header?.selectFirst(".username")?.text()
                date = header?.selectFirst(".post-date")?.text() // Ej: "11h", "1d"
                avatarUrl = fixUrlNull(header?.selectFirst("img.avatar")?.attr("src"))
                containsSpoilers = isSpoiler
            }
        }
    }

    fun normalize(text: String): String {
        return text
            .lowercase()
            .replace(COMBINING_MARKS_REGEX, "")
            .replace(NON_ALNUM_REGEX, "")
    }

    override suspend fun loadHtml(url: String): String? {
        val cleanUrl = fixUrl(url)
        val firstResponse = app.get(cleanUrl, headers = browserHeaders())
        checkNovelFireHttpResponse(
            statusCode = firstResponse.code,
            body = firstResponse.text,
            url = firstResponse.url,
            headers = firstResponse.headers,
            providerName = name,
        )
        var document = firstResponse.document
        extractNovelFireRedirectUrl(document)?.let { redirectUrl ->
            val redirectTarget = fixUrl(redirectUrl)
            val redirectResponse = app.get(redirectTarget, headers = browserHeaders(cleanUrl))
            checkNovelFireHttpResponse(
                statusCode = redirectResponse.code,
                body = redirectResponse.text,
                url = redirectResponse.url,
                headers = redirectResponse.headers,
                providerName = name,
            )
            document = redirectResponse.document
        }
        return parseNovelFireChapterHtml(document, ::normalize)
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val url = "$mainUrl/search?keyword=$encoded&page=1"
        val response = kotlinx.coroutines.withTimeoutOrNull(25_000L) {
            app.get(url, headers = browserHeaders())
        } ?: throw java.util.concurrent.TimeoutException("$name search timed out")
        checkNovelFireHttpResponse(
            statusCode = response.code,
            body = response.text,
            url = response.url,
            headers = response.headers,
            providerName = name,
        )
        val document = response.document

        return document.select("ul.novel-list.chapters li.novel-item, ul.novel-list li.novel-item, li.novel-item")
            .mapNotNull { element ->
                val a = element.selectFirst("h4.novel-title a[href], h4 a[href], a[href]") ?: return@mapNotNull null
                val title = a.attr("title").trim()
                    .ifBlank { element.selectFirst("h4.novel-title, h4, .novel-title")?.text()?.trim().orEmpty() }
                    .ifBlank { a.text().trim() }
                if (title.isBlank()) return@mapNotNull null
                val rawHref = a.attr("href").trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val novelUrl = fixUrlNull(rawHref) ?: return@mapNotNull null
                val coverUrl = fixUrlNull(
                    element.selectFirst("img")?.let { img ->
                        img.attr("data-src")
                            .ifBlank { img.attr("data-lazy-src") }
                            .ifBlank { img.attr("src") }
                    }
                )
                newSearchResponse(title, novelUrl) {
                    posterUrl = coverUrl
                }
            }
    }

    data class RelatedResponse(
        @JsonProperty("html")
        val html: String
    )

    data class PostsResponse(
        @param:JsonProperty("has_more_pages")
        @field:JsonProperty("has_more_pages")
        val hasMore: Boolean,
        @JsonProperty("html")
        val html: String,
        @param:JsonProperty("next_cursor")
        @field:JsonProperty("next_cursor")
        val nextCursor: String,
    )

    data class AjaxChapterRoot(
        @JsonProperty("data") val data: List<AjaxChapterItem>? = null
    )

    data class AjaxChapterItem(
        @param:JsonProperty("n_sort") @field:JsonProperty("n_sort") val nSort: String? = null,
        @JsonProperty("title") val title: String? = null,
        @JsonProperty("slug") val slug: String? = null,
        @param:JsonProperty("bookmark_created_at") @field:JsonProperty("bookmark_created_at") val createdAt: String? = null
    )
}