package com.lagradost.quicknovel.providers

import com.lagradost.quicknovel.ChapterData
import com.lagradost.quicknovel.ErrorLoadingException
import com.lagradost.quicknovel.HeadMainPageResponse
import com.lagradost.quicknovel.LoadResponse
import com.lagradost.quicknovel.MainAPI
import com.lagradost.quicknovel.R
import com.lagradost.quicknovel.SearchResponse
import com.lagradost.quicknovel.fixUrl
import com.lagradost.quicknovel.fixUrlNull
import com.lagradost.quicknovel.mvvm.logError
import com.lagradost.quicknovel.newChapterData
import com.lagradost.quicknovel.newSearchResponse
import com.lagradost.quicknovel.newStreamResponse
import com.lagradost.quicknovel.setStatus

object LightNovelTranslationsProvider: MainAPI() {
    override val name = "Light Novel Translations"
    override val mainUrl = "https://lightnovelstranslations.com"
    override val iconId = R.drawable.icon_lightnoveltranslations

    override val hasMainPage = true

    override val mainCategories = listOf(
        "Most Liked" to "most-liked",
        "Most Recent" to "most-recent"
    )

    override val tags = listOf(
        "All" to "all",
        "Ongoing" to "ongoing",
        "Completed" to "completed"
    )

    override val orderBys = emptyList<Pair<String, String>>()

    internal fun parseStoryCards(document: org.jsoup.nodes.Document): List<SearchResponse> {
        val seen = HashSet<String>()
        return document.select("article.read_list-story-item, .read_list-story-item").mapNotNull { el ->
            val link = el.selectFirst(".item_thumb a, a[href*=/novel/]") ?: return@mapNotNull null
            val href = fixUrlNull(link.attr("href").trim()) ?: return@mapNotNull null
            if (!seen.add(href)) return@mapNotNull null
            val img = el.selectFirst(".item_thumb img, img")?.let { imgEl ->
                imgEl.attr("data-src").trim().takeIf { it.isNotBlank() }
                    ?: imgEl.attr("data-lazy-src").trim().takeIf { it.isNotBlank() }
                    ?: imgEl.attr("src").trim().takeIf { it.isNotBlank() }
            }
            val title = el.selectFirst("h3, h2, .read_story-title, .item_title")?.text()?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: link.attr("aria-label").trim().takeIf { it.isNotBlank() }
                ?: link.attr("title").trim().takeIf { it.isNotBlank() }
                ?: link.text().trim().takeIf { it.isNotBlank() }
                ?: return@mapNotNull null

            newSearchResponse(name = title, url = href) {
                posterUrl = fixUrlNull(img)
            }
        }
    }

    override suspend fun loadMainPage(
        page: Int,
        mainCategory: String?,
        orderBy: String?,
        tag: String?
    ): HeadMainPageResponse {
        val safeCat = mainCategory?.takeIf { it.isNotBlank() } ?: "most-liked"
        val safeTag = tag?.takeIf { it.isNotBlank() } ?: "all"
        val pagePart = if (page > 1) "page/$page/" else ""
        val url = "$mainUrl/browse/$pagePart?sortby=$safeCat&status=$safeTag"
        val document = app.get(url).document
        return HeadMainPageResponse(url, parseStoryCards(document))
    }

    override suspend fun load(url: String): LoadResponse {
        val document = app.get(url).document

        val title = document.selectFirst("div.novel_title h3, div.novel_title h1, h1")?.text()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: throw ErrorLoadingException("Title not found")

        val chapterLinks = document.select("li.chapter-item.unlock a")
            .ifEmpty { document.select("li.chapter-item:not(.lock) a") }
            .ifEmpty { document.select("li.chapter-item a") }
        val chapters = chapterLinks.mapNotNull { link ->
            val chapterTitle = link.text().trim().takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val href = fixUrlNull(link.attr("href").trim()) ?: return@mapNotNull null
            newChapterData(
                name = chapterTitle,
                url = href
            )
        }

        val synopsisEl = document.selectFirst("div.novel_text")?.clone()
        synopsisEl?.select("div.alternate_titles")?.remove()

        return newStreamResponse(title, fixUrl(url), chapters) {
            this.author = document.selectFirst("div.novel_detail_info li:contains(Author)")?.text()
                ?.substringAfter(":")?.trim()
            val posterEl = document.selectFirst("div.novel-image img")
            val rawPoster = posterEl?.let {
                it.attr("data-src").trim().takeIf { s -> s.isNotBlank() }
                    ?: it.attr("src").trim().takeIf { s -> s.isNotBlank() && !s.contains("placeholder") }
            } ?: document.selectFirst("meta[property=og:image]")?.attr("content")?.trim()
            this.posterUrl = fixUrlNull(rawPoster)
            this.synopsis = synopsisEl?.html()?.trim()?.takeIf { it.isNotBlank() }
            setStatus(document.selectFirst("div.novel_status")?.text()?.trim())
        }
    }

    override suspend fun loadHtml(url: String): String? {
        return try {
            val document = app.get(url).document
            val content = document.selectFirst("div.text_story")
            content?.select("div.ads_content")?.remove()
            content?.html()?.trim()?.takeIf { it.isNotBlank() }
        } catch (t: Throwable) {
            logError(t)
            null
        }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return emptyList()

        val encoded = java.net.URLEncoder.encode(trimmed, "UTF-8")
        val browseDoc = app.get("$mainUrl/browse/?field-search=$encoded").document
        val browseHits = parseStoryCards(browseDoc)
        if (browseHits.isNotEmpty()) return browseHits

        val fallbackDoc = app.get("$mainUrl/?s=$encoded").document
        return parseStoryCards(fallbackDoc)
    }
}