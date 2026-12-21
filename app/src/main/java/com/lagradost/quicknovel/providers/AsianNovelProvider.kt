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
import com.lagradost.quicknovel.newChapterData
import com.lagradost.quicknovel.newReview
import com.lagradost.quicknovel.newSearchResponse
import com.lagradost.quicknovel.newStreamResponse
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
        "Updated" to "modified",
        "Published" to "date",
        "Title" to "title",
        "Comments" to "comment",
        "Words" to "words",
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

    //I use this before Jsoup to avoid out of memory
    private fun String.cleanRawHtml(): String {
        return this
            .replace(Regex("<script.*?>[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<style.*?>[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<svg.*?>[\\s\\S]*?</svg>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<iframe.*?>[\\s\\S]*?</iframe>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<noscript.*?>[\\s\\S]*?</noscript>", RegexOption.IGNORE_CASE), "")
    }

    private fun extractPoster(element: org.jsoup.nodes.Element?): String? {
        element ?: return null
        val raw = element.attr("data-src").trim().takeIf { it.isNotBlank() }
            ?: element.attr("data-lazy-src").trim().takeIf { it.isNotBlank() }
            ?: element.attr("src").trim().takeIf { it.isNotBlank() }
        return fixUrlNull(raw)
    }

    override suspend fun loadMainPage(
        page: Int,
        mainCategory: String?,
        orderBy: String?,
        tag: String?
    ): HeadMainPageResponse {
        val safeOrder = orderBy?.takeIf { it.isNotBlank() } ?: "modified"
        val url = if (tag.isNullOrBlank()) {
            "$mainUrl/stories/page/$page/?order=desc&orderby=$safeOrder"
        } else {
            "$mainUrl/genre/${tag.trim()}/page/$page/?order=desc&orderby=$safeOrder"
        }
        val res = app.get(url).text.cleanRawHtml()
        val document = Jsoup.parseBodyFragment(res)

        val novels = document.select("section > ul > li.card, section > ul > li, ul.card-list > li")
            .mapNotNull { card ->
                val link = card.selectFirst("h3 a, a.card__title, a") ?: return@mapNotNull null
                val href = fixUrlNull(link.attr("href")) ?: return@mapNotNull null
                val title = card.selectFirst("h3")?.text()?.trim()?.takeIf { it.isNotBlank() }
                    ?: link.attr("title").trim().takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null

                newSearchResponse(title, href) {
                    posterUrl = extractPoster(card.selectFirst("img"))
                }
            }

        return HeadMainPageResponse(url, novels)
    }

    private fun getRelated(document: Document): List<SearchResponse> {
        return document.select("div.yarpp-related > div > a").mapNotNull { element ->
            val href = fixUrlNull(element.attr("href")) ?: return@mapNotNull null
            val title = element.attr("title").trim().takeIf { it.isNotBlank() } ?: return@mapNotNull null
            newSearchResponse(
                name = title,
                url = href
            ) {
                posterUrl = extractPoster(element.selectFirst("img"))
            }
        }
    }

    override suspend fun load(url: String): LoadResponse {
        val cleanUrl = fixUrlNull(url) ?: url
        val rawPage = app.get(cleanUrl).text
        val commentNonce = Regex("""["']?nonce["']?\s*[:=]\s*["']([a-f0-9]{8,16})["']""", RegexOption.IGNORE_CASE)
            .find(rawPage)?.groupValues?.getOrNull(1).orEmpty()
        val document = Jsoup.parseBodyFragment(rawPage.cleanRawHtml())

        val postId = document.selectFirst("link[rel=shortlink]")?.attr("href")?.substringAfter("p=")?.substringBefore("&")
            ?: document.selectFirst("div#fictioneer-story-data")?.attr("data-post-id")
            ?: ""

        val title = document.selectFirst("h1.story__identity-title, h1.entry-title, h1")?.text()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: throw ErrorLoadingException("Title not found")

        val chapters = document.select(
            "div.chapter-group > ol > li, ul.chapter-group__list > li, li.chapter-group__list-item"
        ).mapNotNull { li ->
            val a = li.selectFirst("a.chapter-group__list-item-link, a") ?: return@mapNotNull null
            val chUrl = fixUrlNull(a.attr("href")) ?: return@mapNotNull null
            val chName = a.text().trim().takeIf { it.isNotBlank() } ?: return@mapNotNull null
            newChapterData(chName, chUrl) {
                dateOfRelease = li.selectFirst("div.pseudo-separator, time")?.text()?.trim()
            }
        }
        return newStreamResponse(title, cleanUrl, chapters) {
            this.posterUrl = extractPoster(
                document.selectFirst("img.wp-post-image, figure.story__thumbnail img, img.story__thumbnail-image")
            )
            this.synopsis = document.selectFirst("section.story__summary, div.story__summary")?.html()
            this.author = document.selectFirst("div.story__identity-meta > a.author, a.author")?.text()?.trim()
            this.tags = document.select("div#edit-genre > a, div.story__taxonomies a")
                .mapNotNull { it.text().trim().takeIf { t -> t.isNotBlank() } }
                .distinct()
            this.related = getRelated(document)
            this.reviewData = if (postId.isNotBlank()) "$postId|$commentNonce" else ""
        }
    }

    override suspend fun loadHtml(url: String): String? {
        val cleanUrl = fixUrlNull(url) ?: url
        val res = app.get(cleanUrl).text
        // Extract content div before parsing to save memory
        val contentRegex = Regex(
            "<section id=\"chapter-content\"[^>]*>([\\s\\S]*?)</section>",
            RegexOption.IGNORE_CASE
        )
        val match = contentRegex.find(res)
        val htmlToParse = (match?.groupValues?.get(0) ?: res).cleanRawHtml()

        val document = Jsoup.parseBodyFragment(htmlToParse)
        val html = document.selectFirst("section#chapter-content > div")?.html()
            ?: document.selectFirst("section#chapter-content")?.html()
            ?: document.selectFirst("div.chapter-content, article .entry-content")?.html()

        return html?.trim()?.takeIf { it.isNotBlank() }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val url = "$mainUrl/?s=${
            Uri.encode(trimmed).replace("%20", "+")
        }&post_type=any&sentence=0&orderby=modified&order=desc&age_rating=Any&story_status=Any&miw=0&maw=0&genres=&tags=&author_name=&ex_genres=&ex_tags="
        val res = app.get(url).text.cleanRawHtml()
        val document = Jsoup.parseBodyFragment(res)

        val result = document.select(
            "section.search-results__content > ul > li.card, section > ul > li.card, ul.card-list > li.card, li.card"
        ).mapNotNull { card ->
            val link = card.selectFirst("h3 a, a.card__title, a") ?: return@mapNotNull null
            val href = fixUrlNull(link.attr("href")) ?: return@mapNotNull null
            val title = card.selectFirst("h3")?.text()?.trim()?.takeIf { it.isNotBlank() }
                ?: link.attr("title").trim().takeIf { it.isNotBlank() }
                ?: return@mapNotNull null

            newSearchResponse(title, href) {
                posterUrl = extractPoster(card.selectFirst("img"))
            }
        }.distinctBy { it.url }
        return result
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