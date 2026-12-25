package com.lagradost.quicknovel.providers

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty
import com.lagradost.quicknovel.ChapterData
import com.lagradost.quicknovel.ErrorLoadingException
import com.lagradost.quicknovel.HeadMainPageResponse
import com.lagradost.quicknovel.LoadResponse
import com.lagradost.quicknovel.MainAPI
import com.lagradost.quicknovel.R
import com.lagradost.quicknovel.SearchResponse
import com.lagradost.quicknovel.USER_AGENT
import com.lagradost.quicknovel.fixUrlNull
import com.lagradost.quicknovel.newChapterData
import com.lagradost.quicknovel.newSearchResponse
import com.lagradost.quicknovel.newStreamResponse
import com.lagradost.quicknovel.setStatus
import com.lagradost.quicknovel.util.AppUtils.parseJson
import org.jsoup.Jsoup
import java.net.URI
import java.net.URLEncoder
import kotlin.math.roundToInt

/**
 * Built-in provider for We Tried TLs (https://wetriedtls.com/).
 * Uses the site's public JSON API (https://api.wetriedtls.com) filtered strictly to novels.
 */
object WeTriedTlsProvider : MainAPI() {
    override val name = "WeTriedTLS"
    override val mainUrl = "https://wetriedtls.com"
    override val lang = "en"
    override val hasMainPage = true
    override val usesCloudFlareKiller = true
    override val rateLimitTime = 200L
    override val iconId = R.drawable.icon_wetriedtls
    override val iconBackgroundId = R.color.primaryGrayBackground

    internal const val API_URL = "https://api.wetriedtls.com"
    private const val CHAPTERS_PER_PAGE = 500
    private const val MAX_CHAPTER_PAGES = 30

    private val apiHeaders = mapOf(
        "Accept" to "application/json",
        "Origin" to mainUrl,
        "Referer" to "$mainUrl/",
        "User-Agent" to USER_AGENT,
    )

    override val mainCategories = listOf(
        "All" to "All",
        "Ongoing" to "Ongoing",
        "Completed" to "Completed",
        "Dropped" to "Dropped",
    )

    override val orderBys = listOf(
        "Most Viewed" to "total_views",
        "Latest" to "latest",
        "Newest" to "created_at",
        "Top Rated" to "rating",
        "A-Z" to "title",
    )

    override val tags = listOf(
        "All" to "",
        "Action" to "13",
        "Adventure" to "14",
        "Clever MC" to "54",
        "Comedy" to "15",
        "Dark Fantasy" to "59",
        "Drama" to "16",
        "Dungeon" to "63",
        "Fantasy" to "17",
        "Game Elements" to "68",
        "Harem" to "25",
        "Horror" to "6",
        "Hunters" to "73",
        "Isekai" to "75",
        "Magic" to "79",
        "Male Protagonist" to "80",
        "Martial Arts" to "20",
        "Misunderstandings" to "83",
        "Modern Fantasy" to "84",
        "Monsters" to "85",
        "Overpowered MC" to "92",
        "Progression Fantasy" to "97",
        "Psychological" to "18",
        "Regression" to "21",
        "Reincarnation" to "99",
        "Romance" to "31",
        "Science Fiction" to "8",
        "Supernatural" to "41",
        "Survival" to "107",
        "Sword and Magic" to "109",
        "System" to "110",
        "Transmigration" to "115",
        "Weak to Strong" to "121",
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    internal data class PaginationMeta(
        @field:JsonProperty("total") @param:JsonProperty("total") val total: Int = 0,
        @field:JsonProperty("per_page") @param:JsonProperty("per_page") val perPage: Int = 20,
        @field:JsonProperty("current_page") @param:JsonProperty("current_page") val currentPage: Int = 1,
        @field:JsonProperty("last_page") @param:JsonProperty("last_page") val lastPage: Int = 1,
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    internal data class TagDto(
        @field:JsonProperty("id") @param:JsonProperty("id") val id: Int = 0,
        @field:JsonProperty("name") @param:JsonProperty("name") val name: String? = null,
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    internal data class AuthorDto(
        @field:JsonProperty("name") @param:JsonProperty("name") val name: String? = null,
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    internal data class SeriesMetaDto(
        @field:JsonProperty("ratings_count") @param:JsonProperty("ratings_count") val ratingsCount: String? = null,
        @field:JsonProperty("chapters_count") @param:JsonProperty("chapters_count") val chaptersCount: String? = null,
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    internal data class SeriesSummaryDto(
        @field:JsonProperty("id") @param:JsonProperty("id") val id: Int = 0,
        @field:JsonProperty("title") @param:JsonProperty("title") val title: String? = null,
        @field:JsonProperty("description") @param:JsonProperty("description") val description: String? = null,
        @field:JsonProperty("series_type") @param:JsonProperty("series_type") val seriesType: String? = null,
        @field:JsonProperty("series_slug") @param:JsonProperty("series_slug") val seriesSlug: String? = null,
        @field:JsonProperty("thumbnail") @param:JsonProperty("thumbnail") val thumbnail: String? = null,
        @field:JsonProperty("status") @param:JsonProperty("status") val status: String? = null,
        @field:JsonProperty("rating") @param:JsonProperty("rating") val rating: Double? = null,
        @field:JsonProperty("language") @param:JsonProperty("language") val language: String? = null,
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    internal data class QueryResponseDto(
        @field:JsonProperty("meta") @param:JsonProperty("meta") val meta: PaginationMeta? = null,
        @field:JsonProperty("data") @param:JsonProperty("data") val data: List<SeriesSummaryDto> = emptyList(),
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    internal data class SeriesDetailDto(
        @field:JsonProperty("id") @param:JsonProperty("id") val id: Int = 0,
        @field:JsonProperty("title") @param:JsonProperty("title") val title: String? = null,
        @field:JsonProperty("series_slug") @param:JsonProperty("series_slug") val seriesSlug: String? = null,
        @field:JsonProperty("thumbnail") @param:JsonProperty("thumbnail") val thumbnail: String? = null,
        @field:JsonProperty("description") @param:JsonProperty("description") val description: String? = null,
        @field:JsonProperty("series_type") @param:JsonProperty("series_type") val seriesType: String? = null,
        @field:JsonProperty("status") @param:JsonProperty("status") val status: String? = null,
        @field:JsonProperty("rating") @param:JsonProperty("rating") val rating: Double? = null,
        @field:JsonProperty("author") @param:JsonProperty("author") val author: String? = null,
        @field:JsonProperty("authors") @param:JsonProperty("authors") val authors: List<AuthorDto> = emptyList(),
        @field:JsonProperty("tags") @param:JsonProperty("tags") val tags: List<TagDto> = emptyList(),
        @field:JsonProperty("meta") @param:JsonProperty("meta") val meta: SeriesMetaDto? = null,
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    internal data class ChapterSummaryDto(
        @field:JsonProperty("id") @param:JsonProperty("id") val id: Int = 0,
        @field:JsonProperty("chapter_slug") @param:JsonProperty("chapter_slug") val chapterSlug: String? = null,
        @field:JsonProperty("chapter_name") @param:JsonProperty("chapter_name") val chapterName: String? = null,
        @field:JsonProperty("chapter_title") @param:JsonProperty("chapter_title") val chapterTitle: String? = null,
        @field:JsonProperty("price") @param:JsonProperty("price") val price: Double? = null,
        @field:JsonProperty("index") @param:JsonProperty("index") val index: String? = null,
        @field:JsonProperty("public") @param:JsonProperty("public") val isPublic: Boolean? = null,
        @field:JsonProperty("created_at") @param:JsonProperty("created_at") val createdAt: String? = null,
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    internal data class ChaptersResponseDto(
        @field:JsonProperty("meta") @param:JsonProperty("meta") val meta: PaginationMeta? = null,
        @field:JsonProperty("data") @param:JsonProperty("data") val data: List<ChapterSummaryDto> = emptyList(),
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    internal data class ChapterDetailDto(
        @field:JsonProperty("chapter_slug") @param:JsonProperty("chapter_slug") val chapterSlug: String? = null,
        @field:JsonProperty("chapter_name") @param:JsonProperty("chapter_name") val chapterName: String? = null,
        @field:JsonProperty("chapter_title") @param:JsonProperty("chapter_title") val chapterTitle: String? = null,
        @field:JsonProperty("chapter_content") @param:JsonProperty("chapter_content") val chapterContent: String? = null,
        @field:JsonProperty("price") @param:JsonProperty("price") val price: Double? = null,
        @field:JsonProperty("public") @param:JsonProperty("public") val isPublic: Boolean? = null,
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    internal data class ChapterEnvelopeDto(
        @field:JsonProperty("chapter") @param:JsonProperty("chapter") val chapter: ChapterDetailDto? = null,
    )

    internal fun buildQueryUrl(
        query: String = "",
        page: Int = 1,
        perPage: Int = 20,
        status: String? = "All",
        orderBy: String? = "total_views",
        tagId: String? = null,
    ): String {
        val safePage = page.coerceAtLeast(1)
        val safeStatus = status?.trim()?.takeIf { it.isNotEmpty() } ?: "All"
        val safeOrderBy = orderBy?.trim()?.takeIf { it.isNotEmpty() } ?: "total_views"
        val orderDir = if (safeOrderBy == "title") "asc" else "desc"
        val cleanTagId = tagId?.trim()?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
        val tagsJson = if (cleanTagId != null) "[$cleanTagId]" else "[]"

        val params = listOf(
            "series_type" to "Novel",
            "query_string" to query.trim(),
            "tags_ids" to tagsJson,
            "tag_match" to "all",
            "orderBy" to safeOrderBy,
            "order" to orderDir,
            "status" to safeStatus,
            "page" to safePage.toString(),
            "perPage" to perPage.toString(),
            "adult" to "true",
            "language" to "en",
        ).joinToString("&") { (key, value) ->
            "${URLEncoder.encode(key, "UTF-8")}=${URLEncoder.encode(value, "UTF-8")}"
        }
        return "$API_URL/query?$params"
    }

    internal fun extractSeriesSlug(url: String): String? {
        val path = runCatching { URI(url.trim()).path }.getOrNull() ?: url.trim()
        val segments = path.split('/').filter { it.isNotBlank() }
        val seriesIdx = segments.indexOf("series")
        if (seriesIdx >= 0 && seriesIdx + 1 < segments.size) {
            return segments[seriesIdx + 1].trim().takeIf { it.isNotEmpty() }
        }
        return null
    }

    internal fun extractChapterSlugs(url: String): Pair<String, String>? {
        val path = runCatching { URI(url.trim()).path }.getOrNull() ?: url.trim()
        val segments = path.split('/').filter { it.isNotBlank() }
        val seriesIdx = segments.indexOf("series")
        if (seriesIdx >= 0 && seriesIdx + 2 < segments.size) {
            val seriesSlug = segments[seriesIdx + 1].trim()
            val chapterSlug = segments[seriesIdx + 2].trim()
            if (seriesSlug.isNotEmpty() && chapterSlug.isNotEmpty()) {
                return seriesSlug to chapterSlug
            }
        }
        return null
    }

    internal fun formatChapterTitle(chapter: ChapterSummaryDto): String {
        val namePart = chapter.chapterName?.trim().orEmpty()
        val titlePart = chapter.chapterTitle?.trim().orEmpty()
        return when {
            namePart.isNotEmpty() && titlePart.isNotEmpty() -> {
                if (namePart.contains(titlePart, ignoreCase = true)) {
                    namePart
                } else {
                    "$namePart: $titlePart"
                }
            }
            namePart.isNotEmpty() -> namePart
            titlePart.isNotEmpty() -> titlePart
            !chapter.index.isNullOrBlank() -> "Chapter ${chapter.index.removeSuffix(".0")}"
            else -> chapter.chapterSlug?.replace('-', ' ') ?: "Chapter"
        }
    }

    internal fun normalizeRatingToThousand(rawRating: Double?): Int? {
        if (rawRating == null || !rawRating.isFinite() || rawRating <= 0.0) return null
        return (rawRating * 200.0).roundToInt().coerceIn(0, 1000)
    }

    internal fun htmlToPlainSynopsis(rawHtml: String?): String? {
        if (rawHtml.isNullOrBlank()) return null
        val document = Jsoup.parseBodyFragment(rawHtml)
        val paragraphs = document.select("p")
            .map { it.text().replace('\u00A0', ' ').trim() }
            .filter { it.isNotEmpty() }
        val joined = if (paragraphs.isNotEmpty()) {
            paragraphs.joinToString("\n\n")
        } else {
            document.text().replace('\u00A0', ' ').trim()
        }
        return joined.takeIf { it.isNotEmpty() }
    }

    internal fun cleanChapterHtml(rawHtml: String): String {
        val document = Jsoup.parseBodyFragment(rawHtml)
        document.select("script, style, iframe, ins, noscript").remove()

        // Drop purely empty spacer paragraphs to keep reader typography balanced.
        for (p in document.select("p").toList()) {
            val hasMedia = p.selectFirst("img, hr, br") != null
            val cleanedText = p.text().replace('\u00A0', ' ').trim()
            if (!hasMedia && cleanedText.isEmpty()) {
                p.remove()
            }
        }

        // Resolve any relative image URLs against the main site origin.
        for (img in document.select("img")) {
            val rawSrc = img.attr("src").trim()
            if (rawSrc.isNotEmpty()) {
                val resolved = when {
                    rawSrc.startsWith("http://") || rawSrc.startsWith("https://") -> rawSrc
                    rawSrc.startsWith("//") -> "https:$rawSrc"
                    rawSrc.startsWith("/") -> "$mainUrl$rawSrc"
                    else -> "$mainUrl/$rawSrc"
                }
                img.attr("src", resolved)
            }
        }

        return document.body().html().trim()
    }

    private fun SeriesSummaryDto.toSearchResponse(): SearchResponse? {
        if (seriesType != null && !seriesType.equals("Novel", ignoreCase = true)) return null
        val slug = seriesSlug?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val displayTitle = title?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val webUrl = "$mainUrl/series/$slug"

        return newSearchResponse(displayTitle, webUrl, fix = false) {
            this.posterUrl = fixUrlNull(thumbnail)
            this.rating = normalizeRatingToThousand(this@toSearchResponse.rating)
            this.synopsis = htmlToPlainSynopsis(description)?.take(400)
        }
    }

    private fun parseSearchResults(json: String): List<SearchResponse> {
        val parsed = runCatching { parseJson<QueryResponseDto>(json) }.getOrNull() ?: return emptyList()
        return parsed.data.mapNotNull { it.toSearchResponse() }
    }

    private suspend fun fetchJsonText(url: String): String {
        val response = app.get(url, headers = apiHeaders)
        val text = response.text
        if (response.code >= 400 || text.isBlank()) {
            throw ErrorLoadingException("WeTriedTLS request failed (HTTP ${response.code}).")
        }
        return text
    }

    override suspend fun loadMainPage(
        page: Int,
        mainCategory: String?,
        orderBy: String?,
        tag: String?,
    ): HeadMainPageResponse {
        val apiUrl = buildQueryUrl(
            query = "",
            page = page,
            perPage = 20,
            status = mainCategory,
            orderBy = orderBy,
            tagId = tag,
        )
        val body = fetchJsonText(apiUrl)
        val list = parseSearchResults(body)
        return HeadMainPageResponse(url = "$mainUrl/novels", list = list)
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return emptyList()
        val apiUrl = buildQueryUrl(
            query = cleanQuery,
            page = 1,
            perPage = 30,
            status = "All",
            orderBy = "total_views",
            tagId = null,
        )
        val body = fetchJsonText(apiUrl)
        return parseSearchResults(body)
    }

    override suspend fun load(url: String): LoadResponse {
        val slug = extractSeriesSlug(url)
            ?: throw ErrorLoadingException("Invalid WeTriedTLS series URL.")
        val seriesJson = fetchJsonText("$API_URL/series/$slug")
        val detail = runCatching { parseJson<SeriesDetailDto>(seriesJson) }.getOrNull()
            ?: throw ErrorLoadingException("Could not parse WeTriedTLS series details.")

        if (detail.id <= 0) {
            throw ErrorLoadingException("Could not find WeTriedTLS series '$slug'.")
        }

        val resolvedSlug = detail.seriesSlug?.trim()?.takeIf { it.isNotEmpty() } ?: slug
        val displayTitle = detail.title?.trim()?.takeIf { it.isNotEmpty() } ?: resolvedSlug
        val chapters = ArrayList<ChapterData>()
        val seenUrls = HashSet<String>()

        var page = 1
        var lastPage = 1
        while (page <= lastPage && page <= MAX_CHAPTER_PAGES) {
            val chaptersUrl = "$API_URL/chapters/${detail.id}?page=$page&perPage=$CHAPTERS_PER_PAGE&order=asc"
            val chaptersJson = fetchJsonText(chaptersUrl)
            val parsedPage = runCatching { parseJson<ChaptersResponseDto>(chaptersJson) }.getOrNull()
                ?: break

            lastPage = (parsedPage.meta?.lastPage ?: page).coerceAtLeast(1)
            if (parsedPage.data.isEmpty()) break

            for (ch in parsedPage.data) {
                val chapterSlug = ch.chapterSlug?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                // Skip locked/paid or unpublished chapters so reading & downloads stay clean.
                if ((ch.price ?: 0.0) > 0.0 || ch.isPublic == false) continue

                val chapterUrl = "$mainUrl/series/$resolvedSlug/$chapterSlug"
                if (!seenUrls.add(chapterUrl)) continue

                chapters.add(
                    newChapterData(formatChapterTitle(ch), chapterUrl) {
                        this.dateOfRelease = ch.createdAt?.take(10)?.takeIf { it.length == 10 }
                    }
                )
            }
            page++
        }

        val resolvedAuthor = detail.author?.trim()?.takeIf { it.isNotEmpty() }
            ?: detail.authors.mapNotNull { it.name?.trim()?.takeIf(String::isNotEmpty) }
                .takeIf { it.isNotEmpty() }
                ?.joinToString(", ")

        val resolvedTags = detail.tags
            .mapNotNull { it.name?.trim()?.takeIf(String::isNotEmpty) }
            .distinct()
            .takeIf { it.isNotEmpty() }

        return newStreamResponse(displayTitle, "$mainUrl/series/$resolvedSlug", chapters, fix = false) {
            this.author = resolvedAuthor
            this.posterUrl = fixUrlNull(detail.thumbnail)
            this.synopsis = htmlToPlainSynopsis(detail.description)
            this.tags = resolvedTags
            this.rating = normalizeRatingToThousand(detail.rating)
            this.peopleVoted = detail.meta?.ratingsCount?.toIntOrNull()
            setStatus(detail.status)
        }
    }

    override suspend fun loadHtml(url: String): String? {
        val (seriesSlug, chapterSlug) = extractChapterSlugs(url)
            ?: throw ErrorLoadingException("Invalid WeTriedTLS chapter URL.")
        val chapterJson = fetchJsonText("$API_URL/chapter/$seriesSlug/$chapterSlug")
        val envelope = runCatching { parseJson<ChapterEnvelopeDto>(chapterJson) }.getOrNull()
        val chapter = envelope?.chapter

        val rawContent = chapter?.chapterContent
        if (rawContent.isNullOrBlank()) {
            if ((chapter?.price ?: 0.0) > 0.0 || chapter?.isPublic == false) {
                throw ErrorLoadingException("This chapter is locked on WeTriedTLS.")
            }
            return null
        }

        val cleaned = cleanChapterHtml(rawContent)
        return cleaned.takeIf { it.isNotBlank() }
    }
}
