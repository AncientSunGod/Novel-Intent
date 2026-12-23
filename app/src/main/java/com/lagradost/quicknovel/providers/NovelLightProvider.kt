package com.lagradost.quicknovel.providers

import android.net.Uri
import com.fasterxml.jackson.annotation.JsonProperty
import com.lagradost.quicknovel.ChapterData
import com.lagradost.quicknovel.ErrorLoadingException
import com.lagradost.quicknovel.HeadMainPageResponse
import com.lagradost.quicknovel.LoadResponse
import com.lagradost.quicknovel.MainAPI
import com.lagradost.quicknovel.R
import com.lagradost.quicknovel.SearchResponse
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

object NovelLightProvider:  MainAPI() {
    override val name = "Novel Light"
    override val mainUrl = "https://novelight.net"
    val ajaxUrl = "$mainUrl/book/ajax/read-chapter"
    override val iconId = R.drawable.icon_novelight
    override val iconBackgroundId = R.color.novelightColor
    override val hasMainPage = true
    override val hasReviews = true
    override val usesCloudFlareKiller = true
    fun baseHeaders(refererUrl: String = "", csrfToken: String? = null) = buildMap {
        put("User-Agent", com.lagradost.quicknovel.USER_AGENT)
        if (refererUrl.isNotEmpty()) {
            put("X-Requested-With", "XMLHttpRequest")
            put("Referer", refererUrl)
            put("Accept", "application/json, text/javascript, */*; q=0.01")
        }
        if (!csrfToken.isNullOrBlank()) {
            put("Cookie", "csrftoken=$csrfToken")
        }
    }
    override suspend fun loadMainPage(
        page: Int,
        mainCategory: String?,
        orderBy: String?,
        tag: String?
    ): HeadMainPageResponse
    {
        val url = "$mainUrl/catalog/?page=$page"
        val document = app.get(url, headers = baseHeaders()).document

        val returnValue = document.select("div.manga-grid-list > a").mapNotNull { card ->
            val href = fixUrlNull(card?.attr("href")) ?: return@mapNotNull null
            val title = card.selectFirst("div.title")?.text() ?: return@mapNotNull null
            newSearchResponse(
                name = title,
                url = href
            ) {
                posterUrl = fixUrlNull(card.selectFirst("img")?.attr("src"))
            }
        }
        return HeadMainPageResponse(url, returnValue)
    }

    private fun parseChapterAnchors(elements: org.jsoup.select.Elements): List<ChapterData> {
        val seen = HashSet<String>()
        return elements.mapNotNull { li ->
            if (li.selectFirst("span.cost, .lock") != null) return@mapNotNull null
            val href = fixUrlNull(li.attr("href")) ?: return@mapNotNull null
            if (!seen.add(href)) return@mapNotNull null
            val name = li.selectFirst("div.title")?.text()?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: li.text().trim().takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            newChapterData(name, href) {
                dateOfRelease = li.selectFirst("div.chapter-info > span.date, span.date")?.text()?.trim()
            }
        }
    }

    suspend fun getChapters(document: Document, bookUrl: String = mainUrl): List<ChapterData> {
        val scriptsText = document.select("script").joinToString("\n") { it.data() }
        val csrfToken = Regex("""window\.CSRF_TOKEN\s*=\s*["']([^"']+)["']""")
            .find(scriptsText)?.groupValues?.getOrNull(1)
        val bookId = Regex("""\bBOOK_ID\s*=\s*["']?(\d+)["']?""")
            .find(scriptsText)?.groupValues?.getOrNull(1)

        if (!csrfToken.isNullOrBlank() && !bookId.isNullOrBlank()) {
            val urls = listOf(
                "$mainUrl/book/ajax/chapter-pagination?csrfmiddlewaretoken=$csrfToken&book_id=$bookId&page=1&pagination=0",
                "$mainUrl/book/ajax/chapter-pagination?csrfmiddlewaretoken=$csrfToken&book_id=$bookId&page=1",
            )
            for (ajaxUrl in urls) {
                val parsed = runCatching {
                    app.get(ajaxUrl, headers = baseHeaders(bookUrl, csrfToken)).parsedSafe<ChapterResponse>()
                }.getOrNull()
                val html = parsed?.html
                if (!html.isNullOrBlank()) {
                    val ajaxChapters = parseChapterAnchors(Jsoup.parse(html).select("a"))
                    if (ajaxChapters.isNotEmpty()) return ajaxChapters.reversed()
                }
            }
        }

        val inlineAnchors = document.select(
            "div#chapters a[href*='/book/chapter/'], div.chapter a[href*='/book/chapter/'], a[href*='/book/chapter/']"
        )
        return parseChapterAnchors(inlineAnchors).reversed()
    }

    override suspend fun load(url: String): LoadResponse
    {
        val cleanUrl = fixUrl(url)
        val document = app.get(cleanUrl, headers = baseHeaders()).document
        val infoDiv = document.select("div.container > div.flex-content")
        val title = document.selectFirst("header h1, h1")?.text()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: throw ErrorLoadingException("Title not found")

        val scriptData = document.selectFirst("#comments script")?.data() ?: ""

        val chapters = getChapters(document, cleanUrl)
        return newStreamResponse(title, cleanUrl, chapters) {
            this.posterUrl = fixUrlNull(infoDiv.selectFirst("div.poster > img")?.attr("src"))
            this.synopsis = document.select("section.text-info.section > p")?.joinToString("\n") { it.text() }

            document.select("div.block.mini-info > a").forEach { a ->
                if(a.text().contains("Author")){
                    this.author = a.selectFirst("div.info")?.text() ?: ""
                }
                else if(a.text().contains("Status"))
                    setStatus(a.selectFirst("div.info")?.text())
            }

            this.tags = infoDiv.selectFirst("div.block.mini-info > div > div.info")?.select("> a")?.mapNotNull {
                it.text().trim().takeIf { text ->  !text.isEmpty() }
            }
            reviewData = Regex("""const OBJECT_BY_COMMENT = (\d+);""").find(scriptData)?.groupValues?.get(1) ?: ""
            related = getRelated(document)
        }
    }

    private fun getRelated(dc: Document): List<SearchResponse>{
        return dc.select("section.manga-list > div.swiper-container > div.swiper-wrapper a").mapNotNull { element ->
            val href = element.attr("href") ?: return@mapNotNull null
            val title = element.selectFirst("div.title")?.text() ?: return@mapNotNull null
            newSearchResponse(
                name = title,
                url = href
            ) {
                posterUrl = fixUrlNull(element.selectFirst("img")?.attr("src"))
            }
        }
    }

    override suspend fun loadReviews(url: String, page: Int, data: String?): List<UserReview> {
        val id = data ?: return emptyList()

        //https://novelight.net/api/comments/?content_type=18&limit=20&object_id=308&page=1
        val realUrl = "$mainUrl/api/comments/?content_type=18&limit=20&object_id=$id&page=$page"

        val res = app.get(realUrl).parsedSafe<NovelLightReviewsResponse>()
        val dataList = res?.results ?: return emptyList()

        return dataList.mapNotNull { item ->
            val cleanDate = item.timeCreated?.replace("T", " ")
            newReview(item.content ?: return@mapNotNull null) {
                username = item.userObject?.username
                date = cleanDate
                avatarUrl = fixUrlNull(item.userObject?.avatar)
            }
        }
    }
    override suspend fun loadHtml(url: String): String {
        val jsonResponse = app.get(
            url = ajaxUrl + "/${url.substringAfterLast("/book/chapter/")}",
            headers = baseHeaders(url),
        ).parsed<LoadHtmlResponse>()
        return jsonResponse.content
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val url = "$mainUrl/catalog/?search=${Uri.encode(query.trim()).replace("%20","+")}"
        val document = app.get(url, headers = baseHeaders()).document

        return document.select("div.manga-grid-list > a").mapNotNull { card ->
            val href = fixUrlNull(card?.attr("href")) ?: return@mapNotNull null
            val title = card.selectFirst("div.title")?.text() ?: return@mapNotNull null
            newSearchResponse(
                name = title,
                url = href
            ) {
                posterUrl = fixUrlNull(card.selectFirst("img")?.attr("src"))
            }
        }
    }

    data class LoadHtmlResponse(
        @param:JsonProperty("class")
        @field:JsonProperty("class")
        val classContent: String,
        @JsonProperty("content")
        val content: String,
    )
    data class ChapterResponse(
        @JsonProperty("html")
        val html: String? = null,
    )

    data class NovelLightReviewsResponse(
        @JsonProperty("results") val results: List<ReviewItem>? = null,
        @JsonProperty("count") val count: Int? = null
    )

    data class ReviewItem(
        @JsonProperty("content") val content: String? = null,
        @param:JsonProperty("time_created") @field:JsonProperty("time_created") val timeCreated: String? = null,
        @param:JsonProperty("user_object") @field:JsonProperty("user_object") val userObject: ReviewUser? = null,
        @JsonProperty("rating") val rating: Int? = null
    )

    data class ReviewUser(
        @JsonProperty("username") val username: String? = null,
        @JsonProperty("avatar") val avatar: String? = null
    )
}

