package com.lagradost.quicknovel.providers

import android.net.Uri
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
import org.jsoup.nodes.Document

object LuxonScansProvider : MainAPI() {
    override val name = "Luxon Scan"
    override val mainUrl = "https://lunoxscans.com"
    override val iconId = R.drawable.icon_luxoscan
    override val iconBackgroundId = R.color.black
    override val hasMainPage = true
    override val usesCloudFlareKiller = true
    override val rateLimitTime = 800L


    override val tags = listOf(
        "All" to "",
        "Action" to "action",
        "Adult" to "adult",
        "Adventure" to "adventure",
        "Chaebol" to "chaebol",
        "Comedy" to "comedy",
        "Drama" to "drama",
        "Fantasy" to "fantasy",
        "Growth" to "growth",
        "Harem" to "harem",
        "Historical" to "historical",
        "Horror" to "horror",
        "Isekai" to "isekai",
        "Josei" to "josei",
        "Magic" to "magic",
        "Martial Arts" to "martial-arts",
        "Mature" to "mature",
        "Mecha" to "mecha",
        "Modern" to "modern",
        "Mystery" to "mystery",
        "Possession" to "possession",
        "Psychological" to "psychological",
        "Regression" to "regression",
        "Reincarnation" to "reincarnation",
        "Revenge" to "revenge",
        "Reverse" to "reverse",
        "Romance" to "romance",
        "Royalty" to "royalty",
        "School Life" to "school-life",
        "Sci-fi" to "sci-fi",
        "Seinen" to "seinen",
        "Shoujo" to "shoujo",
        "Shounen" to "shounen",
        "Slice of Life" to "slice-of-life",
        "Sports" to "sports",
        "Supernatural" to "supernatural",
        "Tragedy" to "tragedy",
        "Warrior" to "warrior",
        "Wuxia" to "wuxia",
    )

    override val orderBys = listOf(
        "Default" to "",
        "New" to "new-manga",
        "Most Views" to "views",
        "Trending" to "trending",
        "Rating" to "rating",
        "A-Z" to "alphabet",
        "Latest" to "latest"
    )


    private fun extractPoster(img: org.jsoup.nodes.Element?): String? {
        img ?: return null
        val raw = img.attr("data-src").trim().takeIf { it.isNotBlank() }
            ?: img.attr("data-lazy-src").trim().takeIf { it.isNotBlank() }
            ?: img.attr("src").trim().takeIf { it.isNotBlank() }
        return fixUrlNull(raw)
    }

    private fun parseCardResults(document: Document): List<SearchResponse> {
        val gridItems = document.select("div.page-item-detail").mapNotNull { h ->
            val link = h.selectFirst("h3 a, a") ?: return@mapNotNull null
            val name = h.selectFirst("h3")?.text()?.trim()?.takeIf { it.isNotBlank() }
                ?: link.attr("title").trim().takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val href = fixUrlNull(link.attr("href")) ?: return@mapNotNull null
            newSearchResponse(name = name, url = href) {
                posterUrl = extractPoster(h.selectFirst("img"))
            }
        }
        if (gridItems.isNotEmpty()) return gridItems

        return document.select("div.c-tabs-item__content").mapNotNull { h ->
            val link = h.selectFirst("div.post-title h3 a, h3 a, a") ?: return@mapNotNull null
            val name = link.text().trim().takeIf { it.isNotBlank() }
                ?: link.attr("title").trim().takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val href = fixUrlNull(link.attr("href")) ?: return@mapNotNull null
            newSearchResponse(name = name, url = href) {
                posterUrl = extractPoster(h.selectFirst("div.tab-thumb img, img"))
            }
        }
    }

    override suspend fun loadMainPage(
        page: Int,
        mainCategory: String?,
        orderBy: String?,
        tag: String?
    ): HeadMainPageResponse {
        val order = if (tag.isNullOrBlank()) "all-series" else "series-genre/${tag.trim()}"
        val query = if (orderBy.isNullOrBlank()) "" else "?m_orderby=${orderBy.trim()}"
        val url = "$mainUrl/$order/page/$page/$query"

        val document = app.get(url).document
        return HeadMainPageResponse(url, parseCardResults(document))
    }


    override suspend fun load(url: String): LoadResponse {
        val cleanUrl = fixUrlNull(url) ?: url
        val document = app.get(cleanUrl).document
        val title = document.selectFirst("h1")?.text()?.trim()?.takeIf { it.isNotBlank() }
            ?: throw ErrorLoadingException("Invalid Name")

        var chapters = document.select("div.lunox-chapters-container > div > a:not(.premium)")
            .mapNotNull { li ->
                val chUrl = fixUrlNull(li.attr("href")) ?: return@mapNotNull null
                val name = li.attr("data-name").trim().ifBlank { li.text().trim() }
                if (name.isBlank()) return@mapNotNull null
                newChapterData(name, chUrl)
            }.reversed()

        if (chapters.isEmpty()) {
            val madaraDoc = runCatching {
                app.post("${cleanUrl.trimEnd('/')}/ajax/chapters/").document
            }.getOrNull() ?: document
            chapters = madaraDoc.select("li.wp-manga-chapter > a, ul.version-chap li > a")
                .mapNotNull { a ->
                    val chUrl = fixUrlNull(a.attr("href")) ?: return@mapNotNull null
                    val name = a.text().trim().takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    newChapterData(name, chUrl)
                }.reversed()
        }

        return newStreamResponse(title, cleanUrl, chapters) {
            posterUrl = extractPoster(document.selectFirst("div.summary_image img"))
            synopsis = document.selectFirst("div.summary__content")?.html()

            author = document.selectFirst("div.summary-content > div.author-content, div.author-content > a")?.text()?.trim()

            tags = document.select("div.genres-content > a").mapNotNull {
                it.text().trim().takeIf { text -> text.isNotEmpty() }
            }

            score = Score.from5(document.selectFirst("span.score, span#averagerate")?.text())
            peopleVoted = document.selectFirst("div.vote-details")
                ?.text()
                ?.substringAfterLast("of ")
                ?.substringBeforeLast(" total")
                ?.toIntOrNull()

            val totViews =
                document.selectFirst("div.summary_content_wrap > div > div > div:nth-child(4) > div.summary-content")
                    ?.text()
                    ?.substringAfterLast("has ")
                    ?.substringBeforeLast(" views")
            views = totViews
                ?.replace("K", if (totViews.contains(".")) "00" else "000")
                ?.replace(".", "")
                ?.toIntOrNull() ?: 0

            related = getRelated(document)
        }
    }

    fun getRelated(dc: Document): List<SearchResponse> {
        return dc.select("div.related-manga > div.col-md-3").mapNotNull { element ->
            val href = fixUrlNull(element.selectFirst("a")?.attr("href")) ?: return@mapNotNull null
            val title = element.selectFirst("h5")?.text()?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            newSearchResponse(
                name = title,
                url = href
            ) {
                posterUrl = extractPoster(element.selectFirst("img"))
            }
        }
    }

    override suspend fun loadHtml(url: String): String? {
        val cleanUrl = fixUrlNull(url) ?: url
        val document = app.get(cleanUrl).document
        val res = document.selectFirst("div.text-left")
            ?: document.selectFirst("div.reading-content .text-left")
            ?: document.selectFirst("div.reading-content")
            ?: document.selectFirst("div.entry-content")
            ?: return null
        res.select("script, style, iframe, .ads, .advertisement").remove()
        return res.html().trim().takeIf { it.isNotBlank() }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val document = app.get(
            "$mainUrl/?s=${
                Uri.encode(trimmed).replace("%20", "+")
            }&post_type=wp-manga"
        ).document
        return parseCardResults(document)
    }
}