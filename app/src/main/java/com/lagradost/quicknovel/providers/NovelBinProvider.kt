package com.lagradost.quicknovel.providers

import com.fasterxml.jackson.annotation.JsonProperty
import com.lagradost.quicknovel.ChapterData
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
import com.lagradost.quicknovel.setStatus
import org.jsoup.Jsoup
import java.net.URLEncoder

object NovelBinProvider : NovelBinAPI()

/**
 * Restored NovelBin provider backed by the live novelping.com /api-web REST API
 * (novelarrow.com 302-redirects directly to novelping.com) with graceful HTML
 * fallback for saved /book/{slug}, /novel/{slug}, and novelbin.com/b/{slug} URLs.
 */
open class NovelBinAPI : MainAPI() {
    override val name = "NovelBin"
    override val mainUrl = "https://novelping.com"
    override val hasMainPage = true
    override val usesCloudFlareKiller = true
    override val iconId = R.drawable.icon_novelbin
    override val hasReviews = true

    override val mainCategories = listOf(
        "Popular this week" to "POPULAR",
        "Last updated" to "UPDATED",
        "Recently added" to "NEW",
        "Top (most viewed)" to "ALL_TIME",
        "Top rated" to "RATING",
        "Most chapters" to "CHAPTERS",
    )

    override val tags = listOf(
        "All" to "ALL",
        "Action" to "action",
        "Adult" to "adult",
        "Adventure" to "adventure",
        "Anime & Comics" to "anime & comics",
        "Comedy" to "comedy",
        "Drama" to "drama",
        "Eastern" to "eastern",
        "Ecchi" to "ecchi",
        "Fan-fiction" to "fan-fiction",
        "Fantasy" to "fantasy",
        "Game" to "game",
        "Gender Bender" to "gender bender",
        "Harem" to "harem",
        "Historical" to "historical",
        "Horror" to "horror",
        "Isekai" to "isekai",
        "Josei" to "josei",
        "LGBT+" to "lgbt+",
        "LitRPG" to "litrpg",
        "Magic" to "magic",
        "Magical Realism" to "magical realism",
        "Martial Arts" to "martial arts",
        "Mature" to "mature",
        "Mecha" to "mecha",
        "Military" to "military",
        "Modern Life" to "modern life",
        "Mystery" to "mystery",
        "Other" to "other",
        "Psychological" to "psychological",
        "Realistic" to "realistic",
        "Reincarnation" to "reincarnation",
        "Romance" to "romance",
        "School Life" to "school life",
        "Sci-Fi" to "sci-fi",
        "Seinen" to "seinen",
        "Shoujo" to "shoujo",
        "Shoujo Ai" to "shoujo ai",
        "Shounen" to "shounen",
        "Shounen Ai" to "shounen ai",
        "Slice of Life" to "slice of life",
        "Smut" to "smut",
        "Sports" to "sports",
        "Supernatural" to "supernatural",
        "System" to "system",
        "Thriller" to "thriller",
        "Tragedy" to "tragedy",
        "Urban" to "urban",
        "Video Games" to "video games",
        "War" to "war",
        "Wuxia" to "wuxia",
        "Xianxia" to "xianxia",
        "Xuanhuan" to "xuanhuan",
        "Yaoi" to "yaoi",
        "Yuri" to "yuri",
    )

    private fun resolvePoster(novelId: String, explicitCover: String? = null): String {
        val cover = explicitCover?.trim()?.takeIf { it.isNotBlank() && it != "null" }
        if (cover != null) return fixUrlNull(cover) ?: cover
        return "https://images.novelping.com/novel/$novelId.jpg"
    }

    private fun extractSlug(url: String): String {
        val clean = url.substringBefore("?").substringBefore("#").trimEnd('/')
        return when {
            clean.contains("/novel/") -> clean.substringAfter("/novel/").substringBefore("/")
            clean.contains("/book/") -> clean.substringAfter("/book/").substringBefore("/")
            clean.contains("/b/") -> clean.substringAfter("/b/").substringBefore("/")
            else -> clean.substringAfterLast("/")
        }.trim()
    }

    override suspend fun loadMainPage(
        page: Int,
        mainCategory: String?,
        orderBy: String?,
        tag: String?,
    ): HeadMainPageResponse {
        val sort = mainCategory?.takeIf { it.isNotBlank() } ?: "POPULAR"
        val genre = tag?.takeIf { it.isNotBlank() } ?: "ALL"
        val apiUrl = "$mainUrl/api-web/novels?limit=20&page=$page&status=all&sort=${URLEncoder.encode(sort, "UTF-8")}&genre=${URLEncoder.encode(genre, "UTF-8")}"
        val apiResponse = runCatching {
            app.get(apiUrl).parsed<MainPageResponse>().items
        }.getOrDefault(emptyList())

        if (apiResponse.isNotEmpty()) {
            val mapped = apiResponse.map { card ->
                newSearchResponse(
                    name = card.novelName,
                    url = "$mainUrl/novel/${card.novelId}",
                ) {
                    posterUrl = resolvePoster(card.novelId, card.novelCover)
                }
            }
            return HeadMainPageResponse(apiUrl, mapped)
        }

        val fallbackUrl = if (genre != "ALL") {
            "$mainUrl/novelping-genres/${URLEncoder.encode(genre.lowercase().replace(" ", "-"), "UTF-8")}?page=$page"
        } else {
            "$mainUrl/sort/latest?page=$page"
        }
        val doc = app.get(fallbackUrl).document
        val fallbackList = parseNovelPingSearchHtml(doc, mainUrl).map { item ->
            newSearchResponse(item.name, item.url) {
                posterUrl = fixUrlNull(item.posterUrl)
                latestChapter = item.latestChapter
            }
        }
        return HeadMainPageResponse(fallbackUrl, fallbackList)
    }

    suspend fun getChapters(slug: String): List<ChapterData> {
        val response = app.get("$mainUrl/api-web/novels/$slug/chapters?sort=asc")
        val chapters = try {
            response.parsed<ChaptersResponse>().items
        } catch (_: Exception) {
            response.parsed<ChaptersResponseNested>().items.flatten()
        }

        return chapters.mapNotNull { ch ->
            if (ch.premium || ch.platinum) return@mapNotNull null
            val chId = ch.chapterId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            newChapterData(
                name = ch.chapterName,
                url = "$mainUrl/api-web/novels/$slug/chapters/$chId",
            )
        }
    }

    override suspend fun load(url: String): LoadResponse {
        val slug = extractSlug(url)
        if (slug.isBlank()) throw ErrorLoadingException("Invalid NovelBin URL")
        val realUrl = "$mainUrl/novel/$slug"

        val detail = runCatching {
            app.get("$mainUrl/api-web/novels/$slug").parsed<NovelDetailResponse>().item?.novelInfo
        }.getOrNull()

        if (detail != null && !detail.novelName.isNullOrBlank()) {
            val chapters = runCatching { getChapters(slug) }.getOrDefault(emptyList()).ifEmpty {
                val archiveDoc = runCatching {
                    app.get(
                        "$mainUrl/ajax/chapter-archive?novelId=${URLEncoder.encode(slug, "UTF-8")}",
                        headers = mapOf("Referer" to "$mainUrl/book/$slug"),
                    ).document
                }.getOrNull()
                if (archiveDoc != null) parseNovelPingArchiveHtml(archiveDoc, mainUrl) else emptyList()
            }
            return newStreamResponse(detail.novelName, realUrl, chapters) {
                this.posterUrl = resolvePoster(slug, detail.novelCover)
                this.synopsis = detail.novelDesc?.let { html ->
                    val body = Jsoup.parse(html).body()
                    body.select("p").joinToString("\n\n") { it.text() }.ifBlank { body.text() }
                }?.takeIf { it.isNotBlank() }
                this.author = detail.novelAuthor?.takeIf { it.isNotBlank() }
                this.tags = detail.novelGenres?.filter { it.isNotBlank() }?.ifEmpty { null }
                when (detail.novelStatus) {
                    0 -> setStatus("Ongoing")
                    1 -> setStatus("Completed")
                }
            }
        }

        // HTML fallback via novelping.com/book/{slug}
        val bookUrl = "$mainUrl/book/$slug"
        val doc = app.get(bookUrl).document
        val title = doc.selectFirst("h3.title, h1.title, h1")?.text()?.trim()?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("meta[property=og:novel:novel_name]")?.attr("content")?.trim()?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("title")?.text()?.trim()?.takeIf { it.isNotBlank() }
            ?: throw ErrorLoadingException("No title")

        val dataNovelId = doc.selectFirst("[data-novel-id]")?.attr("data-novel-id")?.trim()?.ifBlank { slug } ?: slug
        val chapters = runCatching { getChapters(slug) }.getOrDefault(emptyList()).ifEmpty {
            val archiveDoc = runCatching {
                app.get(
                    "$mainUrl/ajax/chapter-archive?novelId=${URLEncoder.encode(dataNovelId, "UTF-8")}",
                    headers = mapOf("Referer" to bookUrl),
                ).document
            }.getOrNull()
            if (archiveDoc != null) parseNovelPingArchiveHtml(archiveDoc, mainUrl) else emptyList()
        }

        return newStreamResponse(title, bookUrl, chapters) {
            this.posterUrl = fixUrlNull(
                doc.selectFirst("meta[property=og:image]")?.attr("content")
                    ?: doc.selectFirst(".book img")?.attr("src"),
            ) ?: resolvePoster(slug)
            this.synopsis = doc.selectFirst(".desc-text")?.text()?.takeIf { it.isNotBlank() }
                ?: doc.selectFirst("meta[name=description]")?.attr("content")
            this.author = doc.selectFirst("meta[property=og:novel:author], meta[name=author]")?.attr("content")
            this.tags = doc.select("a[href*='/genre/']").mapNotNull { it.text().trim().takeIf { t -> t.isNotBlank() } }
                .ifEmpty { null }
            setStatus(doc.selectFirst("meta[property=og:novel:status], meta[name=og:novel:status]")?.attr("content"))
        }
    }

    override suspend fun loadReviews(url: String, page: Int, data: String?): List<UserReview> {
        val slug = extractSlug(url)
        if (slug.isBlank()) return emptyList()
        val realUrl = "$mainUrl/api-web/novels/$slug/comments?page=$page&limit=10&sort=most-liked&scope=novel"
        val response = app.get(realUrl).parsedSafe<ReviewResponse>()
        return response?.items?.mapNotNull { item ->
            newReview(Jsoup.parse(item.content ?: return@mapNotNull null).text()) {
                username = item.disqusUser?.name
                date = item.createdDate
                avatarUrl = item.disqusUser?.avatarUrl
                containsSpoilers = item.isSpoiler == true
            }
        } ?: emptyList()
    }

    override suspend fun loadHtml(url: String): String {
        val normalizedUrl = url
            .replace("https://novelarrow.com", mainUrl)
            .replace("http://novelarrow.com", mainUrl)
        if (normalizedUrl.contains("/api-web/")) {
            val response = app.get(normalizedUrl).parsed<ChapterResponse>()
            return response.item?.chapterInfo?.chapterContent
                ?.takeIf { it.isNotBlank() }
                ?: throw ErrorLoadingException("No content")
        }
        val doc = app.get(normalizedUrl).document
        val content = doc.selectFirst("#chr-content, #chapter-content, .chr-c")
            ?: throw ErrorLoadingException("No content")
        content.select("script, style, iframe, noscript, .js-ad-slot").remove()
        return content.html().trim().takeIf { it.isNotBlank() }
            ?: throw ErrorLoadingException("No content")
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val apiUrl = "$mainUrl/api-web/novels?limit=20&page=1&status=all&sort=SEARCH_KEYWORD&genre=ALL&keyword=$encoded"
        val apiItems = runCatching {
            app.get(apiUrl).parsed<MainPageResponse>().items
        }.getOrDefault(emptyList())

        if (apiItems.isNotEmpty()) {
            return apiItems.map { card ->
                newSearchResponse(
                    name = card.novelName,
                    url = "$mainUrl/novel/${card.novelId}",
                ) {
                    posterUrl = resolvePoster(card.novelId, card.novelCover)
                }
            }
        }

        val htmlDoc = app.get("$mainUrl/search?keyword=$encoded").document
        return parseNovelPingSearchHtml(htmlDoc, mainUrl).map { item ->
            newSearchResponse(item.name, item.url) {
                posterUrl = fixUrlNull(item.posterUrl)
                latestChapter = item.latestChapter
            }
        }
    }

    data class MainPageResponse(
        @JsonProperty("items") val items: List<NovelInfo> = emptyList(),
    )

    data class NovelDetailResponse(
        @JsonProperty("item") val item: NovelDetailWrapper? = null,
    )

    data class NovelDetailWrapper(
        @JsonProperty("novelInfo") val novelInfo: NovelDetailInfo? = null,
    )

    data class NovelDetailInfo(
        @param:JsonProperty("novel_id") @field:JsonProperty("novel_id") val novelId: String? = null,
        @param:JsonProperty("novel_name") @field:JsonProperty("novel_name") val novelName: String? = null,
        @param:JsonProperty("novel_author") @field:JsonProperty("novel_author") val novelAuthor: String? = null,
        @param:JsonProperty("novel_desc") @field:JsonProperty("novel_desc") val novelDesc: String? = null,
        @param:JsonProperty("novel_cover") @field:JsonProperty("novel_cover") val novelCover: String? = null,
        @param:JsonProperty("novel_status") @field:JsonProperty("novel_status") val novelStatus: Int? = null,
        @param:JsonProperty("novel_genres") @field:JsonProperty("novel_genres") val novelGenres: List<String>? = null,
    )

    data class NovelInfo(
        @param:JsonProperty("novel_name") @field:JsonProperty("novel_name") val novelName: String,
        @param:JsonProperty("novel_id") @field:JsonProperty("novel_id") val novelId: String,
        @param:JsonProperty("novel_cover") @field:JsonProperty("novel_cover") val novelCover: String? = null,
    )

    data class ChaptersResponse(
        @JsonProperty("items") val items: List<ChapterInfo>,
        @JsonProperty("pagination") val pagination: Pagination,
    )

    data class ChaptersResponseNested(
        @JsonProperty("items") val items: List<List<ChapterInfo>>,
        @JsonProperty("pagination") val pagination: Pagination,
    )

    data class ChapterResponse(
        @JsonProperty("item") val item: ChapterItemWrapper?,
    )

    data class ChapterItemWrapper(
        @JsonProperty("chapterInfo") val chapterInfo: ChapterInfo?,
    )

    data class ChapterInfo(
        @param:JsonProperty("chapter_id") @field:JsonProperty("chapter_id") val chapterId: String?,
        @param:JsonProperty("chapter_name") @field:JsonProperty("chapter_name") val chapterName: String,
        @param:JsonProperty("platinum_content") @field:JsonProperty("platinum_content") val platinum: Boolean = false,
        @param:JsonProperty("premium_content") @field:JsonProperty("premium_content") val premium: Boolean = false,
        @param:JsonProperty("coin_price") @field:JsonProperty("coin_price") val coinPrice: Int? = 0,
        @param:JsonProperty("comments_count") @field:JsonProperty("comments_count") val commentsCount: Int? = 0,
        @param:JsonProperty("chapter_content") @field:JsonProperty("chapter_content") val chapterContent: String?,
    )

    data class Pagination(
        @JsonProperty("page") val page: Int,
        @JsonProperty("limit") val limit: Int,
        @JsonProperty("total") val total: Int,
        @JsonProperty("totalPages") val totalPages: Int,
    )

    data class ReviewResponse(@JsonProperty("items") val items: List<ReviewItem>?)

    data class ReviewItem(
        @JsonProperty("content") val content: String?,
        @JsonProperty("isSpoiler") val isSpoiler: Boolean?,
        @JsonProperty("disqusUser") val disqusUser: DisqusUser?,
        @param:JsonProperty("created_date") @field:JsonProperty("created_date") val createdDate: String?,
    )

    data class DisqusUser(
        @JsonProperty("name") val name: String?,
        @JsonProperty("avatarUrl") val avatarUrl: String?,
    )
}