package com.lagradost.quicknovel.providers

import com.lagradost.quicknovel.ChapterData
import com.lagradost.quicknovel.LoadResponse
import com.lagradost.quicknovel.Score
import com.lagradost.quicknovel.SearchResponse
import com.lagradost.quicknovel.fixUrlNull
import com.lagradost.quicknovel.newChapterData
import com.lagradost.quicknovel.newSearchResponse
import com.lagradost.quicknovel.newStreamResponse
import com.lagradost.quicknovel.setStatus
import org.jsoup.nodes.Document

object NovLoveProvider : MeioNovelAPI() {
    override val name = "NovLove"
    override val mainUrl = "https://novelnice.com"
    override val hasMainPage = false
    override val lang = "en"

    override suspend fun load(url: String): LoadResponse? {
        //This is for migrating NovLove URLs.
        val path = url.substringAfter("://").substringAfter("/", "")
        val adaptedPath = path.replaceFirst("novel/", "read/")
        val finalUrl = "${mainUrl}/$adaptedPath".removeSuffix("/")
        val document = app.get(finalUrl).document
        val name = document.selectFirst("div.post-title > h1")?.text()?.clean() ?: return null

        return newStreamResponse(name, finalUrl, getChaptersNovLove(document, finalUrl)) {
            tags = document.select("div.genres-content > a").map { it.text() }
            author = document.selectFirst("div.author-content > a")?.text()

            synopsis =
                document.select("#editdescription > p, div.j_synopsis > p, div.summary__content > p")
                    .filter { it.hasText() && !it.text().lowercase().contains(mainUrl) }
                    .joinToString("\n\n") { it.text() }

            setStatus(
                document.select("div.post-status > div.post-content_item > div.summary-content")
                    .lastOrNull()?.text()
            )

            posterUrl = fixUrlNull(document.selectFirst("div.summary_image > a > img")?.let {
                it.attr("data-src").takeIf { src -> src.isNotBlank() } ?: it.attr("src")
            })

            score = Score.from5(document.selectFirst("span#averagerate")?.text())
            peopleVoted = document.selectFirst("span#countrate")?.text()?.let { text ->
                text.replace("K", if (text.contains(".")) "00" else "000")
                    .replace(".", "").toIntOrNull()
            } ?: 0

            related = getRelated(document)
        }
    }

    suspend fun getChaptersNovLove(document: Document, url: String): List<ChapterData> {
        val cleanUrl = url.substringBefore("?").substringBefore("#").removeSuffix("/")
        val slug = cleanUrl.substringAfterLast("/")
        val range = document.select("div.post-content > div")
            .firstOrNull { it.selectFirst("h5")?.text()?.trim() == "Chapters" }
            ?.selectFirst("div.summary-content")
            ?.text()
            ?.trim()
            ?.toIntOrNull() ?: return getChapters(cleanUrl)
        return if (range <= 200) {//batch of 200 chapters
            getChapters(cleanUrl)
        } else (1..range).mapNotNull { c ->
            newChapterData(
                name = "Chapter $c",
                url = "$mainUrl/read/$slug/chapter-$c",
            )
        }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val encoded = java.net.URLEncoder.encode(trimmed, "UTF-8")
        val response = kotlinx.coroutines.withTimeoutOrNull(25_000L) {
            app.get("$mainUrl/?s=$encoded&post_type=wp-manga", headers = mapOf("Referer" to "$mainUrl/"))
        } ?: throw java.util.concurrent.TimeoutException("NovLove search timed out")
        val resolvedHost = runCatching { java.net.URI(response.url).host }.getOrNull() ?: "novelnice.com"
        if (com.lagradost.quicknovel.network.isCloudflareChallengeResponse(
                statusCode = response.code,
                cfRay = response.headers["cf-ray"],
                server = response.headers["server"],
                cfMitigated = response.headers["cf-mitigated"],
                location = response.headers["location"],
                bodySample = response.text.take(8192),
            )
        ) {
            throw com.lagradost.quicknovel.network.CloudflareChallengeException(
                url = response.url,
                host = resolvedHost,
                message = "Cloudflare verification required for $resolvedHost. Tap 'Open verification' to continue.",
            )
        }
        val document = response.document
        return document.select("div.c-tabs-item__content, div.page-item-detail").mapNotNull { h ->
            val title = h.selectFirst("div.tab-summary div.post-title h3 a, h3 a, h5 a") ?: return@mapNotNull null
            val name = title.text().trim()
            if (name.isBlank() || name.contains("Comic", ignoreCase = true)) return@mapNotNull null
            val href = title.attr("href").trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            newSearchResponse(name, href) {
                posterUrl = fixUrlNull(h.selectFirst("img")?.let {
                    it.attr("data-src").takeIf { src -> src.isNotBlank() } ?: it.attr("src")
                })
                score = Score.from5(h.selectFirst("div.tab-meta div.rating span.total_votes, span.score")?.text())
                latestChapter = h.selectFirst("div.tab-meta div.latest-chap span.chapter a, div.chapter-item a")?.text()
            }
        }
    }
}