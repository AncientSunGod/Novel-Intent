package com.lagradost.quicknovel.providers

import com.lagradost.quicknovel.ErrorLoadingException
import com.lagradost.quicknovel.HeadMainPageResponse
import com.lagradost.quicknovel.LoadResponse
import com.lagradost.quicknovel.MainAPI
import com.lagradost.quicknovel.R
import com.lagradost.quicknovel.Score
import com.lagradost.quicknovel.SearchResponse
import com.lagradost.quicknovel.fixUrlNull
import com.lagradost.quicknovel.newChapterData
import com.lagradost.quicknovel.newSearchResponse
import com.lagradost.quicknovel.newStreamResponse
import com.lagradost.quicknovel.setStatus
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URLEncoder

/**
 * Lunox Novels (lunoxscans.com) migrated from WordPress/Madara to Next.js
 * backed by the public JSON REST API at https://api.lunoxscans.com.
 */
object LuxonScansProvider : MainAPI() {
    override val name = "Luxon Scan"
    override val mainUrl = "https://lunoxscans.com"
    private const val apiUrl = "https://api.lunoxscans.com"
    override val iconId = R.drawable.icon_luxoscan
    override val iconBackgroundId = R.color.black
    override val hasMainPage = true
    override val usesCloudFlareKiller = false
    override val rateLimitTime = 300L

    private val apiHeaders = mapOf(
        "Origin" to mainUrl,
        "Referer" to "$mainUrl/",
        "Accept" to "application/json",
    )

    override val tags = listOf(
        "All" to "",
        "Action" to "23",
        "Adult" to "475",
        "Adventure" to "36",
        "Chaebol" to "328",
        "Comedy" to "24",
        "Drama" to "25",
        "Fantasy" to "9",
        "Genius" to "788",
        "Growth" to "164",
        "Harem" to "154",
        "Historical" to "322",
        "Horror" to "331",
        "Isekai" to "11",
        "Josei" to "15",
        "Magic" to "27",
        "Martial Arts" to "37",
        "Mature" to "283",
        "Mecha" to "444",
        "Modern" to "335",
        "Mystery" to "81",
        "Possession" to "478",
        "Progression" to "710",
        "Psychological" to "295",
        "Regression" to "298",
        "Reincarnation" to "28",
        "Revenge" to "163",
        "Reverse" to "574",
        "Romance" to "2",
        "Royalty" to "66",
        "School Life" to "40",
        "Sci-fi" to "397",
        "Seinen" to "357",
        "Shoujo" to "14",
        "Shounen" to "16",
        "Slice of Life" to "87",
        "Sports" to "455",
        "Supernatural" to "53",
        "Tragedy" to "12",
        "Warrior" to "165",
        "Wuxia" to "161",
    )

    override val orderBys = listOf(
        "Latest" to "latest",
        "Most Views" to "total_views",
        "Rating" to "rating",
    )

    private fun extractSlug(url: String): String {
        val clean = url.substringBefore("?").substringBefore("#").trimEnd('/')
        return clean.substringAfterLast("/").trim()
    }

    private fun parseSeriesArray(data: JSONArray?): List<SearchResponse> {
        if (data == null) return emptyList()
        val out = ArrayList<SearchResponse>(data.length())
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val slug = item.optString("series_slug").trim().takeIf { it.isNotEmpty() && it != "null" }
                ?: continue
            val title = item.optString("title").trim().takeIf { it.isNotEmpty() && it != "null" }
                ?: continue
            val thumb = item.optString("thumbnail").trim().takeIf { it.isNotEmpty() && it != "null" }
            out.add(
                newSearchResponse(
                    name = title,
                    url = "$mainUrl/series/novels/$slug",
                ) {
                    posterUrl = fixUrlNull(thumb)
                },
            )
        }
        return out
    }

    override suspend fun loadMainPage(
        page: Int,
        mainCategory: String?,
        orderBy: String?,
        tag: String?,
    ): HeadMainPageResponse {
        val order = orderBy?.takeIf { it.isNotBlank() } ?: "latest"
        val tagParam = tag?.takeIf { it.isNotBlank() }?.let {
            "&tags_ids=${URLEncoder.encode("[$it]", "UTF-8")}"
        }.orEmpty()
        val url = "$apiUrl/query?series_type=novels&perPage=24&adult=true&order=desc&orderBy=${URLEncoder.encode(order, "UTF-8")}&page=$page$tagParam"
        val body = app.get(url, headers = apiHeaders).text
        val data = JSONObject(body).optJSONArray("data")
        return HeadMainPageResponse(url, parseSeriesArray(data))
    }

    override suspend fun load(url: String): LoadResponse {
        val slug = extractSlug(url)
        if (slug.isBlank()) throw ErrorLoadingException("Invalid Luxon Scan URL")
        val canonicalUrl = "$mainUrl/series/novels/$slug"

        val detailJson = JSONObject(
            app.get("$apiUrl/series/${URLEncoder.encode(slug, "UTF-8")}", headers = apiHeaders).text,
        )
        val title = detailJson.optString("title").trim().takeIf { it.isNotEmpty() && it != "null" }
            ?: throw ErrorLoadingException("Invalid Name")

        val chaptersBody = app.get("$apiUrl/chapter/all/${URLEncoder.encode(slug, "UTF-8")}", headers = apiHeaders).text
        val chaptersArray = JSONArray(chaptersBody)
        val parsedChapters = ArrayList<Pair<Double, com.lagradost.quicknovel.ChapterData>>()
        for (i in 0 until chaptersArray.length()) {
            val ch = chaptersArray.optJSONObject(i) ?: continue
            val price = ch.optInt("price", 0)
            if (price > 0) continue // Skip coin-locked paywalled chapters
            val chSlug = ch.optString("chapter_slug").trim().takeIf { it.isNotEmpty() && it != "null" }
                ?: continue
            val chName = ch.optString("chapter_name").trim().ifBlank {
                ch.optString("chapter_title").trim().ifBlank { chSlug }
            }
            val chTitleSuffix = ch.optString("chapter_title").trim()
                .takeIf { it.isNotEmpty() && it != "null" && !chName.contains(it, ignoreCase = true) }
            val fullName = if (chTitleSuffix != null) "$chName - $chTitleSuffix" else chName
            val orderIndex = ch.optString("index").toDoubleOrNull() ?: i.toDouble()
            val releaseDate = ch.optString("created_at").takeIf { it.length >= 10 }?.substring(0, 10)
            parsedChapters.add(
                orderIndex to newChapterData(
                    name = fullName,
                    url = "$apiUrl/chapter/$slug/$chSlug",
                ) {
                    dateOfRelease = releaseDate
                },
            )
        }
        val chapters = parsedChapters.sortedBy { it.first }.map { it.second }

        val tagsList = mutableListOf<String>()
        val rawTags = detailJson.optJSONArray("tags")
        if (rawTags != null) {
            for (i in 0 until rawTags.length()) {
                val t = rawTags.optJSONObject(i)?.optString("name")?.trim()
                if (!t.isNullOrEmpty() && t != "null") tagsList.add(t)
            }
        }

        val rawDesc = detailJson.optString("description").takeIf { it.isNotBlank() && it != "null" }
        val cleanDesc = rawDesc?.let { Jsoup.parse(it).html() }

        return newStreamResponse(title, canonicalUrl, chapters) {
            posterUrl = fixUrlNull(detailJson.optString("thumbnail").takeIf { it.isNotBlank() && it != "null" })
            synopsis = cleanDesc
            author = detailJson.optString("author").trim().takeIf { it.isNotEmpty() && it != "null" }
            tags = tagsList.ifEmpty { null }
            val rawRating = detailJson.optDouble("rating", 0.0)
            if (rawRating > 0.0) {
                score = Score.from5(rawRating.toString())
            }
            views = detailJson.optInt("total_views", 0)
            setStatus(detailJson.optString("status").takeIf { it.isNotBlank() && it != "null" })
        }
    }

    override suspend fun loadHtml(url: String): String? {
        val cleanUrl = fixUrlNull(url) ?: url
        // Primary: public JSON chapter endpoint
        val chapterApiUrl = if (cleanUrl.startsWith("$apiUrl/chapter/")) {
            cleanUrl
        } else {
            val parts = cleanUrl.substringBefore("?").trimEnd('/').split("/")
            val chSlug = parts.lastOrNull()?.takeIf { it.isNotBlank() }
            val seriesSlug = parts.dropLast(1).lastOrNull()?.takeIf { it.isNotBlank() }
            if (chSlug != null && seriesSlug != null) "$apiUrl/chapter/$seriesSlug/$chSlug" else null
        }

        if (chapterApiUrl != null) {
            val body = app.get(chapterApiUrl, headers = apiHeaders).text
            if (body.trimStart().startsWith("{")) {
                val json = JSONObject(body)
                if (json.optBoolean("paywall", false)) {
                    throw ErrorLoadingException("This chapter is locked behind coins on Lunox Novels.")
                }
                val content = json.optJSONObject("chapter")?.optString("chapter_content")
                    ?.takeIf { it.isNotBlank() && it != "null" }
                if (content != null) {
                    val doc = Jsoup.parseBodyFragment(content)
                    doc.select("script, style, iframe, .ads, .advertisement").remove()
                    return doc.body().html().trim().takeIf { it.isNotBlank() }
                }
            }
        }

        // Legacy HTML fallback
        val document = app.get(cleanUrl).document
        val res = document.selectFirst("div.text-left, div.reading-content .text-left, div.reading-content, div.entry-content")
            ?: return null
        res.select("script, style, iframe, .ads, .advertisement").remove()
        return res.html().trim().takeIf { it.isNotBlank() }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val url = "$apiUrl/query?series_type=novels&query_string=$encoded&perPage=24&adult=true&page=1"
        val body = app.get(url, headers = apiHeaders).text
        val data = JSONObject(body).optJSONArray("data")
        return parseSeriesArray(data)
    }
}