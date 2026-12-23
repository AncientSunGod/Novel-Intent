package com.lagradost.quicknovel.providers

import com.lagradost.quicknovel.ErrorLoadingException
import com.lagradost.quicknovel.LoadResponse
import com.lagradost.quicknovel.MainAPI
import com.lagradost.quicknovel.R
import com.lagradost.quicknovel.SearchResponse
import com.lagradost.quicknovel.fixUrl
import com.lagradost.quicknovel.fixUrlNull
import com.lagradost.quicknovel.newChapterData
import com.lagradost.quicknovel.newSearchResponse
import com.lagradost.quicknovel.newStreamResponse
import com.lagradost.quicknovel.setStatus
import com.lagradost.quicknovel.textClean
import org.json.JSONObject
import org.jsoup.Jsoup

//It has content that novelfull.com doesn't have
object NovelFullNETProvider : MainAPI() {
    override val name = "NovelFull-Net"
    override val mainUrl = "https://novelfull.net"
    override val hasMainPage = false
    override val iconId = R.drawable.icon_novelfull
    override val iconBackgroundId = R.color.white

    override suspend fun search(query: String): List<SearchResponse> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val encoded = java.net.URLEncoder.encode(trimmed, "UTF-8")
        val document = app.get("$mainUrl/search?keyword=$encoded").document

        val seen = HashSet<String>()
        val modernHits = document.select("div.ul-list1 div.li-row, div.li-row").mapNotNull { row ->
            val a = row.selectFirst("h3.tit > a, div.pic a") ?: return@mapNotNull null
            val href = fixUrlNull(a.attr("href")) ?: return@mapNotNull null
            if (!seen.add(href)) return@mapNotNull null
            val title = a.attr("title").trim().takeIf { it.isNotBlank() }
                ?: a.text().trim().takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val poster = row.selectFirst("div.pic img")?.let { img ->
                img.attr("data-src").ifBlank { img.attr("src") }
            }
            newSearchResponse(title, href) {
                posterUrl = fixUrlNull(poster)
            }
        }
        if (modernHits.isNotEmpty()) return modernHits

        return document.select("div.list-truyen > div.row, div.list-novel > div.row").mapNotNull { row ->
            val a = row.selectFirst("h3.truyen-title > a, h3.novel-title > a") ?: return@mapNotNull null
            val href = fixUrlNull(a.attr("href")) ?: return@mapNotNull null
            if (!seen.add(href)) return@mapNotNull null
            val title = a.text().trim().takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val poster = row.selectFirst("img")?.let { img ->
                img.attr("data-src").ifBlank { img.attr("src") }
            }
            newSearchResponse(title, href) {
                posterUrl = fixUrlNull(poster)
            }
        }
    }

    override suspend fun load(url: String): LoadResponse {
        val cleanUrl = fixUrl(url)
        val document = app.get(cleanUrl).document

        val title = document.selectFirst("h1.tit, h3.title, h1")?.text()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: throw ErrorLoadingException("Title not found")

        val listChapter = document.selectFirst("#list-chapter")
        val novelId = listChapter?.attr("data-novel-id")?.trim().orEmpty()
        val listUrl = listChapter?.attr("data-list-url")?.trim()?.takeIf { it.isNotBlank() }
            ?: "/ajax-chapter-list"

        val chapterDoc = if (novelId.isNotBlank()) {
            val ajaxText = runCatching {
                app.get("${mainUrl}${listUrl}?novelId=$novelId", headers = mapOf("Referer" to cleanUrl)).text.trim()
            }.getOrNull()
            val htmlSnippet = if (!ajaxText.isNullOrBlank() && ajaxText.startsWith("{")) {
                runCatching { JSONObject(ajaxText).optString("html") }.getOrNull()
            } else {
                ajaxText
            }
            if (!htmlSnippet.isNullOrBlank()) Jsoup.parseBodyFragment(htmlSnippet) else document
        } else {
            document
        }

        val seenChapters = HashSet<String>()
        val chapters = chapterDoc.select("li a.con, ul#idData li a, ul.list-chapter li a, li a[href]")
            .mapNotNull { a ->
                val href = fixUrlNull(a.attr("href")) ?: return@mapNotNull null
                if (!seenChapters.add(href)) return@mapNotNull null
                val chTitle = a.attr("title").trim().takeIf { it.isNotBlank() }
                    ?: a.text().trim().takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                newChapterData(chTitle, href)
            }

        return newStreamResponse(title, cleanUrl, chapters) {
            val coverEl = document.selectFirst("div.pic img, div.book img")
            posterUrl = fixUrlNull(coverEl?.let { it.attr("data-src").ifBlank { it.attr("src") } })
            synopsis = document.selectFirst("div.inner, div.desc-text")?.html()?.trim()
            author = document.selectFirst("span.glyphicon-user")?.parent()?.selectFirst("a")?.text()?.trim()
                ?: document.selectFirst("ul.info li:contains(Author) a")?.text()?.trim()
            tags = document.selectFirst("span.glyphicon-th-list")?.parent()?.select("a")
                ?.mapNotNull { it.text().trim().takeIf { t -> t.isNotBlank() } }
                ?.takeIf { it.isNotEmpty() }
                ?: document.select("ul.info li:contains(Genre) a")
                    .mapNotNull { it.text().trim().takeIf { t -> t.isNotBlank() } }
                    .takeIf { it.isNotEmpty() }
            val statusTxt = document.selectFirst("span.glyphicon-time")?.parent()?.text()?.trim()
                ?: document.selectFirst("ul.info li:contains(Status) a")?.text()?.trim()
            setStatus(statusTxt)
        }
    }

    override suspend fun loadHtml(url: String): String? {
        val document = app.get(fixUrl(url)).document
        val content = document.selectFirst("#chapter-content, #chr-content, div.txt")
            ?: return null
        content.select("script, style, ins, .ads").remove()
        return content.html().textClean?.trim()?.takeIf { it.isNotBlank() }
    }
}