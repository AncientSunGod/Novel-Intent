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
import kotlin.math.roundToInt

object AllNovelProvider : AllNovelAPI() {
    override val mainUrl = "https://novelfull.com"
    override val requireMobilUserAgent = true
}

open class AllNovelAPI : MainAPI() {
    override val name = "AllNovel"
    override val mainUrl = "https://allnovel.org"
    override val hasMainPage = true
    override val usesCloudFlareKiller = true

    override val iconId = R.drawable.icon_allnovel

    override val iconBackgroundId = R.color.wuxiaWorldOnlineColor

    private fun checkChallenge(
        statusCode: Int,
        body: String,
        url: String,
        headers: okhttp3.Headers? = null,
    ) {
        val host = runCatching { java.net.URI(url).host }.getOrNull() ?: "novelfull.com"
        if (com.lagradost.quicknovel.network.isCloudflareChallengeResponse(
                statusCode = statusCode,
                cfRay = headers?.get("cf-ray"),
                server = headers?.get("server"),
                cfMitigated = headers?.get("cf-mitigated"),
                location = headers?.get("location"),
                bodySample = body.take(8192),
            )
        ) {
            throw com.lagradost.quicknovel.network.CloudflareChallengeException(
                url = url,
                host = host,
                message = "Cloudflare verification required for $host. Tap 'Open verification' to continue.",
            )
        }
    }

    open val ajaxUrl = "ajax-chapter-option"

    private val movilUserAgent = mapOf(
        "user-agent" to "Mozilla/5.0 (Linux; Android 13; SM-A205U) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
        "accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
        "accept-language" to "en-US,en;q=0.9",
    )
    private val pcUserAgent = mapOf(
        "user-agent" to com.lagradost.quicknovel.USER_AGENT,
        "accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
        "accept-language" to "en-US,en;q=0.9",
    )

    open val requireMobilUserAgent = false

    override val tags = listOf(
        "All" to "All",
        "Shounen" to "Shounen",
        "Harem" to "Harem",
        "Comedy" to "Comedy",
        "Martial Arts" to "Martial Arts",
        "School Life" to "School Life",
        "Mystery" to "Mystery",
        "Shoujo" to "Shoujo",
        "Romance" to "Romance",
        "Sci-fi" to "Sci-fi",
        "Gender Bender" to "Gender Bender",
        "Mature" to "Mature",
        "Fantasy" to "Fantasy",
        "Horror" to "Horror",
        "Drama" to "Drama",
        "Tragedy" to "Tragedy",
        "Supernatural" to "Supernatural",
        "Ecchi" to "Ecchi",
        "Xuanhuan" to "Xuanhuan",
        "Adventure" to "Adventure",
        "Action" to "Action",
        "Psychological" to "Psychological",
        "Xianxia" to "Xianxia",
        "Wuxia" to "Wuxia",
        "Historical" to "Historical",
        "Slice of Life" to "Slice of Life",
        "Seinen" to "Seinen",
        "Lolicon" to "Lolicon",
        "Adult" to "Adult",
        "Josei" to "Josei",
        "Sports" to "Sports",
        "Smut" to "Smut",
        "Mecha" to "Mecha",
        "Yaoi" to "Yaoi",
        "Shounen Ai" to "Shounen Ai",
        "History" to "History",
        "Reincarnation" to "Reincarnation",
        "Martial" to "Martial",
        "Game" to "Game",
        "Eastern" to "Eastern",
        "FantasyHarem" to "FantasyHarem",
        "Yuri" to "Yuri",
        "Magical Realism" to "Magical Realism",
        "Isekai" to "Isekai",
        "Supernatural Source:Explore" to "Supernatural Source:Explore",
        "Video Games" to "Video Games",
        "Contemporary Romance" to "Contemporary Romance",
        "invayne" to "invayne",
        "LitRPG" to "LitRPG",
        "LGBT" to "LGBT",
        "Comedy" to "Comedy",
        "Drama" to "Drama",
        "Shounen+Ai" to "Shounen+Ai",
        "Supernatural" to "Supernatural",
        "Shoujo Ai" to "Shoujo Ai",
        "Supernatura" to "Supernatura",
        "Canopy" to "Canopy"
    )

    override val orderBys = listOf(
        "Genre" to "",
        "Latest Release" to "latest-release-novel",
        "Hot Novel" to "hot-novel",
        "Completed Novel" to "completed-novel",
        "Most Popular" to "most-popular",
    )

    //this is to prevent zoom on images
    open fun String.fullPosterFix(): String =
        this.replace("fc05345726d3e134d2f7187dc70f047b","4d27e0af8cf6e971f7ee3c995fc55190")
            .replace("9798407846f8032e6a88fa71b2c62ce9","9c3d392ccc7c95187a8c6e37c6bdac6f")

    override suspend fun loadMainPage(
        page: Int,
        mainCategory: String?,
        orderBy: String?,
        tag: String?
    ): HeadMainPageResponse {
        val url = if (orderBy.isNullOrBlank() && !tag.isNullOrBlank() && tag != "All") {
            "$mainUrl/genre/${tag.trim()}?page=$page"
        } else {
            "$mainUrl/${if (orderBy.isNullOrBlank()) "hot-novel" else orderBy.trim()}?page=$page"
        }
        val response = app.get(url, headers = if(requireMobilUserAgent) movilUserAgent else pcUserAgent)
        checkChallenge(response.code, response.text, response.url, response.headers)
        val document = response.document

        return HeadMainPageResponse(
            url,
            list = document.select("div.list>div.row").mapNotNull { element ->
                val a =
                    element.selectFirst("div > div > h3.truyen-title > a") ?: return@mapNotNull null
                val img = element.selectFirst("div > div > img")
                val rawPoster = img?.attr("data-src")?.takeIf { it.isNotBlank() }
                    ?: img?.attr("data-lazy-src")?.takeIf { it.isNotBlank() }
                    ?: img?.attr("src")?.takeIf { it.isNotBlank() }
                newSearchResponse(
                    name = a.text(),
                    url = fixUrlNull(a.attr("href")) ?: return@mapNotNull null,
                ){
                    posterUrl = fixUrlNull(rawPoster?.fullPosterFix())
                }
            })
    }

    override suspend fun loadHtml(url: String): String? {
        val response = app.get(url, headers = if (requireMobilUserAgent) movilUserAgent else pcUserAgent)
        checkChallenge(response.code, response.text, response.url, response.headers)
        val document = response.document
        val content = (document.selectFirst("#chapter-content")
            ?: document.selectFirst("#chr-content"))
        if (content == null) return null

        return content.html()
            .replace(
                "<iframe .* src=\"//ad.{0,2}-ads.com/.*\" style=\".*\"></iframe>".toRegex(),
                " "
            ).replace(
                " If you find any errors ( broken links, non-standard content, etc.. ), Please let us know &lt; report chapter &gt; so we can fix it as soon as possible.",
                " "
            ).replace(
                "If you find any errors ( Ads popup, ads redirect, broken links, non-standard content, etc.. ), Please let us know &lt; report chapter &gt; so we can fix it as soon as possible.",
                " "
            ).replace("[Updated from F r e e w e b n o v e l. c o m]", "")

    }

    override suspend fun search(query: String): List<SearchResponse> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val encoded = java.net.URLEncoder.encode(trimmed, "UTF-8")
        val response =
            if(requireMobilUserAgent)
                app.get("$mainUrl/search?keyword=$encoded", headers = movilUserAgent)
            else
                app.get("$mainUrl/search?keyword=$encoded")
        checkChallenge(response.code, response.text, response.url, response.headers)
        val document = response.document
        val rows = document.select("#list-page>.archive>.list>.row, #list-page .list>.row, .list-novel>.row, div.list>div.row")
        return rows.mapNotNull { h ->
            val title = h.selectFirst("h3.truyen-title>a, h3.novel-title>a, .truyen-title>a, .novel-title>a")
                ?: return@mapNotNull null
            val href = title.attr("href").trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val img = h.selectFirst("img")
            val rawCover = img?.attr("data-src")?.takeIf { it.isNotBlank() }
                ?: img?.attr("src")?.takeIf { it.isNotBlank() }
            newSearchResponse(title.text().trim(), fixUrlNull(href) ?: href) {
                posterUrl = fixUrlNull(rawCover?.fullPosterFix())
            }
        }
    }

    override suspend fun load(url: String): LoadResponse {
        val cleanUrl = url.replace("https://allnovel.org", mainUrl)
            .replace("http://allnovel.org", mainUrl)
        val reqHeaders = if (requireMobilUserAgent) movilUserAgent else pcUserAgent
        val pageResponse = app.get(cleanUrl, headers = reqHeaders)
        checkChallenge(pageResponse.code, pageResponse.text, pageResponse.url, pageResponse.headers)
        val document = pageResponse.document
        val name =
            document.selectFirst("h3.title")?.text() ?: throw ErrorLoadingException("invalid name")

        val dataNovelId = document.select("#rating").attr("data-novel-id")
        val chapterData = if (dataNovelId.isNotBlank()) {
            val chapterListUrl = "$mainUrl/$ajaxUrl?novelId=$dataNovelId"
            val chapterResponse = app.get(chapterListUrl, headers = reqHeaders)
            checkChallenge(chapterResponse.code, chapterResponse.text, chapterResponse.url, chapterResponse.headers)
            chapterResponse.document
        } else {
            document
        }

        var parsed = chapterData.select("select > option")
        if (parsed.isEmpty()) {
            parsed = chapterData.select("li[data-chapter-item] > a, ul.list-chapter > li > a")
        }

        val data = parsed.mapNotNull { c ->
            var cUrl = c.attr("value")
            if (cUrl.isNullOrBlank()) {
                cUrl = c.attr("href")
            }
            if (cUrl.isNullOrBlank()) {
                return@mapNotNull null
            }
            val cName = c.text().ifEmpty {
                "chapter $c"
            }
            newChapterData(cName, cUrl)
        }

        return newStreamResponse(name, url, data) {
            val infoDivs = document.select("div.info > div").takeIf{ !it.isEmpty() } ?: document.select("ul.info > li")

            author = infoDivs.find { it.text().contains("Author:") }?.selectFirst("a")?.text()
            tags = infoDivs.find { it.text().contains("Genre") }?.select("a")?.mapNotNull { it.text().takeIf { t -> t.trim().isNotBlank() } }

            val imgElement = document.selectFirst("div.book img")
            posterUrl = fixUrlNull(
                imgElement?.attr("src").takeIf { !it.isNullOrBlank() }  ?: imgElement?.attr("data-src")
            )
            synopsis = document.selectFirst("div.desc-text")?.text()

            peopleVoted =
                document.selectFirst(" div.small > em > strong:nth-child(3) > span")?.text()
                    ?.toIntOrNull() ?: 0
            score = Score.from10(document.selectFirst("div.small > em > strong:nth-child(1) > span")?.text())

            setStatus(infoDivs.find { it.text().contains("Status:") }?.selectFirst("a")?.text())
        }
    }
}
