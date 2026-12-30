package com.lagradost.quicknovel.providers

import android.net.Uri
import com.fasterxml.jackson.annotation.JsonProperty
import com.lagradost.quicknovel.ErrorLoadingException
import com.lagradost.quicknovel.HeadMainPageResponse
import com.lagradost.quicknovel.LoadResponse
import com.lagradost.quicknovel.MainAPI
import com.lagradost.quicknovel.R
import com.lagradost.quicknovel.SearchResponse
import com.lagradost.quicknovel.UserReview
import com.lagradost.quicknovel.fixUrlNull
import com.lagradost.quicknovel.network.CloudflareChallengeException
import com.lagradost.quicknovel.network.isCloudflareChallengeResponse
import com.lagradost.quicknovel.newChapterData
import com.lagradost.quicknovel.newReview
import com.lagradost.quicknovel.newSearchResponse
import com.lagradost.quicknovel.newStreamResponse
import com.lagradost.quicknovel.setStatus
import com.lagradost.quicknovel.util.AppUtils.parseJson
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

object AsianNovelProvider : MainAPI() {
    override val name = "Asian Novel"
    override val mainUrl = "https://www.asianovel.net"
    override val iconId = R.drawable.icon_asianovel
    override val lang = "en"
    override val hasMainPage = true
    override val hasReviews = true
    override val usesCloudFlareKiller = true

    override val rateLimitTime = 1000L

    override val orderBys = listOf(
        "Updated" to "updated",
        "Popular" to "likes",
        "Newest" to "newest",
        "Title" to "title",
    )
    override val tags = listOf(
        "All" to "",
        "Action" to "action",
        "Adult" to "adult",
        "Adventure" to "adventure",
        "BL" to "boylove",
        "Comedy" to "comedy",
        "Drama" to "drama",
        "Ecchi" to "ecchi",
        "Fantasy" to "fantasy",
        "Gender Bender" to "gender-bender",
        "GL&Lesbian" to "girllove",
        "Harem" to "harem",
        "Historical" to "historical",
        "Horror" to "horror",
        "Josei" to "josei",
        "Martial Arts" to "martial-arts",
        "Mature" to "mature",
        "Mecha" to "mecha",
        "Mystery" to "mystery",
        "Post-Editing" to "post-editing",
        "Psychological" to "psychological",
        "Romance" to "romance",
        "School Life" to "school-life",
        "Sci-fi" to "sci-fi",
        "Seinen" to "seinen",
        "Shoujo Ai" to "shoujo-ai",
        "Shounen" to "shounen",
        "Shounen Ai" to "shounen-ai",
        "Slice of Life" to "slice-of-life",
        "Smut" to "smut",
        "Sports" to "sports",
        "Supernatural" to "supernatural",
        "Tragedy" to "tragedy",
        "Wuxia" to "wuxia",
        "Xianxia" to "xianxia",
        "Yaoi" to "yaoi",
        "Yuri" to "yuri",
    )

    private val SCRIPT_TAG_REGEX = Regex("<script.*?>[\\s\\S]*?</script>", RegexOption.IGNORE_CASE)
    private val STYLE_TAG_REGEX = Regex("<style.*?>[\\s\\S]*?</style>", RegexOption.IGNORE_CASE)
    private val SVG_TAG_REGEX = Regex("<svg.*?>[\\s\\S]*?</svg>", RegexOption.IGNORE_CASE)
    private val IFRAME_TAG_REGEX = Regex("<iframe.*?>[\\s\\S]*?</iframe>", RegexOption.IGNORE_CASE)
    private val NOSCRIPT_TAG_REGEX = Regex("<noscript.*?>[\\s\\S]*?</noscript>", RegexOption.IGNORE_CASE)

    //I use this before Jsoup to avoid out of memory
    private fun String.cleanRawHtml(): String {
        var result = this
        if (result.contains("<script", ignoreCase = true)) result = result.replace(SCRIPT_TAG_REGEX, "")
        if (result.contains("<style", ignoreCase = true)) result = result.replace(STYLE_TAG_REGEX, "")
        if (result.contains("<svg", ignoreCase = true)) result = result.replace(SVG_TAG_REGEX, "")
        if (result.contains("<iframe", ignoreCase = true)) result = result.replace(IFRAME_TAG_REGEX, "")
        if (result.contains("<noscript", ignoreCase = true)) result = result.replace(NOSCRIPT_TAG_REGEX, "")
        return result
    }

    private fun extractPoster(element: org.jsoup.nodes.Element?): String? {
        element ?: return null
        val raw = element.attr("data-src").trim().takeIf { it.isNotBlank() }
            ?: element.attr("data-lazy-src").trim().takeIf { it.isNotBlank() }
            ?: element.attr("src").trim().takeIf { it.isNotBlank() }
        return fixUrlNull(raw)
    }

    private fun checkChallenge(res: com.lagradost.nicehttp.NiceResponse, fallbackUrl: String) {
        val targetUrl = res.url.ifBlank { fallbackUrl }
        val host = runCatching { java.net.URI(targetUrl).host }.getOrNull().orEmpty().ifBlank { "www.asianovel.net" }
        if (isCloudflareChallengeResponse(
                statusCode = res.code,
                cfRay = res.headers["cf-ray"],
                server = res.headers["server"],
                cfMitigated = res.headers["cf-mitigated"],
                location = res.headers["location"],
                bodySample = res.text.take(8192),
            )
        ) {
            throw CloudflareChallengeException(
                url = targetUrl,
                host = host,
                message = "Cloudflare verification required for $host. Tap 'Open verification' to continue.",
            )
        }
    }

    internal fun parseCards(document: Document): List<SearchResponse> {
        val cards = document.select("article.fcv3-card")
            .ifEmpty { document.select("section > ul > li.card, ul.card-list > li.card, li.card") }
        val seen = HashSet<String>()
        return cards.mapNotNull { card ->
            val link = card.selectFirst("a.fcv3-card__link, h3 a, a.card__title, a[href*='/story/'], a")
                ?: return@mapNotNull null
            val href = fixUrlNull(link.attr("href").trim()) ?: return@mapNotNull null
            if (!href.contains("/story/", ignoreCase = true) && !card.hasClass("card")) return@mapNotNull null
            if (!seen.add(href)) return@mapNotNull null

            val title = card.selectFirst(".fcv3-card__title, h3, h2")?.text()?.trim()?.takeIf { it.isNotBlank() }
                ?: link.attr("aria-label").trim().takeIf { it.isNotBlank() }
                ?: link.attr("title").trim().takeIf { it.isNotBlank() }
                ?: link.text().trim().takeIf { it.isNotBlank() }
                ?: return@mapNotNull null

            newSearchResponse(title, href) {
                posterUrl = extractPoster(card.selectFirst("img"))
            }
        }
    }

    override suspend fun loadMainPage(
        page: Int,
        mainCategory: String?,
        orderBy: String?,
        tag: String?
    ): HeadMainPageResponse {
        val mappedOrder = when (orderBy?.trim()?.lowercase()) {
            "modified", "updated", null, "" -> "updated"
            "date", "newest" -> "newest"
            "comment", "words", "likes", "popular" -> "likes"
            "title" -> "title"
            else -> orderBy.trim()
        }
        val pageSegment = if (page > 1) "page/$page/" else ""
        val url = if (tag.isNullOrBlank()) {
            "$mainUrl/stories/${pageSegment}?orderby=$mappedOrder"
        } else {
            "$mainUrl/genre/${tag.trim()}/${pageSegment}?orderby=$mappedOrder"
        }
        val res = app.get(url)
        checkChallenge(res, url)
        val document = Jsoup.parseBodyFragment(res.text.cleanRawHtml())
        return HeadMainPageResponse(url, parseCards(document))
    }

    private fun getRelated(document: Document): List<SearchResponse> {
        return document.select("div.yarpp-related > div > a, .yarpp-related a").mapNotNull { element ->
            val href = fixUrlNull(element.attr("href")) ?: return@mapNotNull null
            val title = element.attr("title").trim().takeIf { it.isNotBlank() }
                ?: element.text().trim().takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            newSearchResponse(
                name = title,
                url = href
            ) {
                posterUrl = extractPoster(element.selectFirst("img"))
            }
        }.distinctBy { it.url }
    }

    override suspend fun load(url: String): LoadResponse {
        val cleanUrl = fixUrlNull(url) ?: url
        val res = app.get(cleanUrl)
        checkChallenge(res, cleanUrl)
        val rawPage = res.text
        val commentNonce = Regex("""["']?nonce["']?\s*[:=]\s*["']([a-f0-9]{8,16})["']""", RegexOption.IGNORE_CASE)
            .find(rawPage)?.groupValues?.getOrNull(1).orEmpty()
        val document = Jsoup.parseBodyFragment(rawPage.cleanRawHtml())

        val postId = document.selectFirst("link[rel=shortlink]")?.attr("href")?.substringAfter("p=")?.substringBefore("&")
            ?: document.selectFirst("div#fictioneer-story-data, article[data-story-id]")?.let {
                it.attr("data-post-id").ifBlank { it.attr("data-story-id") }
            }
            ?: ""

        val title = document.selectFirst("h1.story__identity-title, h1.entry-title, h1")?.text()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: throw ErrorLoadingException("Title not found")

        val seenChapters = HashSet<String>()
        val chapters = document.select(
            "li.chapter-group__list-item a.chapter-group__list-item-link, div.chapter-group > ol > li a, ul.chapter-group__list > li a"
        ).mapNotNull { a ->
            val chUrl = fixUrlNull(a.attr("href")) ?: return@mapNotNull null
            if (!seenChapters.add(chUrl)) return@mapNotNull null
            val chName = a.text().trim().takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val li = a.closest("li")
            newChapterData(chName, chUrl) {
                dateOfRelease = li?.selectFirst("div.pseudo-separator, time")?.text()?.trim()
            }
        }

        val summaryEl = document.selectFirst("section.story__summary, div.story__summary")?.clone()
        summaryEl?.select(".yarpp, .yarpp-related, script, style")?.remove()

        val statusEl = document.selectFirst(".story__status")
        val statusText = statusEl?.text()?.trim()?.takeIf { it.isNotBlank() }
            ?: statusEl?.classNames()?.let { classes ->
                when {
                    classes.any { it.contains("completed", ignoreCase = true) } -> "Completed"
                    classes.any { it.contains("ongoing", ignoreCase = true) } -> "Ongoing"
                    classes.any { it.contains("hiatus", ignoreCase = true) } -> "Hiatus"
                    classes.any { it.contains("cancel", ignoreCase = true) } -> "Cancelled"
                    else -> null
                }
            }

        return newStreamResponse(title, cleanUrl, chapters) {
            this.posterUrl = extractPoster(
                document.selectFirst("img.wp-post-image, figure.story__thumbnail img, img.story__thumbnail-image, .story__thumbnail img")
            )
            this.synopsis = summaryEl?.html()?.trim()?.takeIf { it.isNotBlank() }
            this.author = document.selectFirst("div.story__identity-meta > a.author, a.author")?.text()?.trim()
            this.tags = document.select("a[href*='/genre/'], div#edit-genre > a, div.story__taxonomies a")
                .mapNotNull { it.text().trim().takeIf { t -> t.isNotBlank() } }
                .distinct()
            this.related = getRelated(document)
            this.reviewData = if (postId.isNotBlank()) "$postId|$commentNonce" else ""
            setStatus(statusText)
        }
    }

    override suspend fun loadHtml(url: String): String? {
        val cleanUrl = fixUrlNull(url) ?: url
        val res = app.get(cleanUrl)
        checkChallenge(res, cleanUrl)

        val document = Jsoup.parseBodyFragment(res.text.cleanRawHtml())
        val content = document.selectFirst("section#chapter-content div.chapter-formatting")
            ?: document.selectFirst("section#chapter-content")
            ?: document.selectFirst("div.chapter-content, article .entry-content")
            ?: return null

        content.select("script, style, noscript, iframe, button, form, aside, [hidden], [class*=asku-], [data-asku-slot]")
            .remove()
        return content.html().trim().takeIf { it.isNotBlank() }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val encoded = Uri.encode(trimmed).replace("%20", "+")

        val storyUrl = "$mainUrl/?s=$encoded&post_type=fcn_story"
        val storyRes = app.get(storyUrl)
        checkChallenge(storyRes, storyUrl)
        val storyHits = parseCards(Jsoup.parseBodyFragment(storyRes.text.cleanRawHtml()))
        if (storyHits.isNotEmpty()) return storyHits

        val broadUrl = "$mainUrl/?s=$encoded"
        val broadRes = app.get(broadUrl)
        checkChallenge(broadRes, broadUrl)
        return parseCards(Jsoup.parseBodyFragment(broadRes.text.cleanRawHtml()))
    }

    override suspend fun loadReviews(url: String, page: Int, data: String?): List<UserReview> {
        val rawData = data?.takeIf { it.isNotBlank() } ?: return emptyList()
        val postId = rawData.substringBefore("|").trim().takeIf { it.isNotBlank() } ?: return emptyList()
        val nonce = rawData.substringAfter("|", "").trim().ifBlank { "50aeb0e8c2" }
        val apiUrl =
            "$mainUrl/wp-json/fictioneer/v1/get_story_comments?nonce=$nonce&post_id=$postId&page=$page"
        val res = app.get(apiUrl).text.cleanRawHtml()
        if (!res.trimStart().startsWith("{")) return emptyList()
        val cleanHtml = parseJson<CommentResponse>(res).data.html ?: return emptyList()
        val document = Jsoup.parseBodyFragment(cleanHtml)

        return document.select("li.fictioneer-comment").mapNotNull { element ->
            val body =
                element.selectFirst(".fictioneer-comment__body")?.html() ?: return@mapNotNull null

            newReview(body) {
                username = element.selectFirst(".fictioneer-comment__author")?.text()
                date = element.selectFirst(".fictioneer-comment__date")?.text()
            }
        }
    }

    data class CommentResponse(
        @JsonProperty("data") val data: CommentData,
        @JsonProperty("success") val success: Boolean? = null
    )

    data class CommentData(
        @JsonProperty("html") val html: String?
    )
}