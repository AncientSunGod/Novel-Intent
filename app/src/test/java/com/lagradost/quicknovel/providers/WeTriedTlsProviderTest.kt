package com.lagradost.quicknovel.providers

import com.lagradost.quicknovel.util.AppUtils.parseJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeTriedTlsProviderTest {

    @Test
    fun buildQueryUrlFiltersToEnglishNovelsAndEncodesParameters() {
        val searchUrl = WeTriedTlsProvider.buildQueryUrl(
            query = "sword master",
            page = 2,
            perPage = 30,
            status = "Ongoing",
            orderBy = "title",
            tagId = "21",
        )
        assertTrue(searchUrl.startsWith("${WeTriedTlsProvider.API_URL}/query?"))
        assertTrue(searchUrl.contains("series_type=Novel"))
        assertTrue(searchUrl.contains("query_string=sword+master"))
        assertTrue(searchUrl.contains("status=Ongoing"))
        assertTrue(searchUrl.contains("orderBy=title"))
        assertTrue(searchUrl.contains("order=asc"))
        assertTrue(searchUrl.contains("tags_ids=%5B21%5D"))
        assertTrue(searchUrl.contains("page=2"))
        assertTrue(searchUrl.contains("perPage=30"))
        assertTrue(searchUrl.contains("language=en"))

        val defaultUrl = WeTriedTlsProvider.buildQueryUrl(query = "", page = 0, tagId = "invalid")
        assertTrue(defaultUrl.contains("page=1"))
        assertTrue(defaultUrl.contains("orderBy=total_views"))
        assertTrue(defaultUrl.contains("order=desc"))
        assertTrue(defaultUrl.contains("tags_ids=%5B%5D"))
    }

    @Test
    fun slugExtractorsHandleWebLocaleAndChapterUrls() {
        assertEquals(
            "a-regressors-tale-of-cultivation",
            WeTriedTlsProvider.extractSeriesSlug("https://wetriedtls.com/series/a-regressors-tale-of-cultivation"),
        )
        assertEquals(
            "a-regressors-tale-of-cultivation",
            WeTriedTlsProvider.extractSeriesSlug("https://wetriedtls.com/series/a-regressors-tale-of-cultivation/chapter-5?foo=bar"),
        )
        assertEquals(
            "hoi-quy-tu-tien-truyen",
            WeTriedTlsProvider.extractSeriesSlug("https://wetriedtls.com/vi/series/hoi-quy-tu-tien-truyen/"),
        )
        assertNull(WeTriedTlsProvider.extractSeriesSlug("https://wetriedtls.com/novels"))

        assertEquals(
            "a-regressors-tale-of-cultivation" to "chapter-0",
            WeTriedTlsProvider.extractChapterSlugs("https://wetriedtls.com/series/a-regressors-tale-of-cultivation/chapter-0"),
        )
        assertEquals(
            "a-knight-who-eternally-regresses" to "chapter-973",
            WeTriedTlsProvider.extractChapterSlugs("https://wetriedtls.com/series/a-knight-who-eternally-regresses/chapter-973#top"),
        )
        assertNull(WeTriedTlsProvider.extractChapterSlugs("https://wetriedtls.com/series/a-knight-who-eternally-regresses"))
    }

    @Test
    fun formatChapterTitleCombinesNameAndTitleWithoutDuplication() {
        assertEquals(
            "Chapter 0: Prologue",
            WeTriedTlsProvider.formatChapterTitle(
                WeTriedTlsProvider.ChapterSummaryDto(
                    chapterName = "Chapter 0",
                    chapterTitle = "Prologue",
                )
            ),
        )
        assertEquals(
            "Chapter 12: The Awakening",
            WeTriedTlsProvider.formatChapterTitle(
                WeTriedTlsProvider.ChapterSummaryDto(
                    chapterName = "Chapter 12: The Awakening",
                    chapterTitle = "The Awakening",
                )
            ),
        )
        assertEquals(
            "Chapter 5",
            WeTriedTlsProvider.formatChapterTitle(
                WeTriedTlsProvider.ChapterSummaryDto(index = "5.0")
            ),
        )
    }

    @Test
    fun ratingAndHtmlHelpersNormalizeCleanly() {
        assertEquals(992, WeTriedTlsProvider.normalizeRatingToThousand(4.96))
        assertEquals(1000, WeTriedTlsProvider.normalizeRatingToThousand(6.5))
        assertNull(WeTriedTlsProvider.normalizeRatingToThousand(0.0))
        assertNull(WeTriedTlsProvider.normalizeRatingToThousand(null))

        val synopsis = WeTriedTlsProvider.htmlToPlainSynopsis(
            "<p dir=\"auto\">First line.</p><p dir=\"auto\">&nbsp;</p><p dir=\"auto\">Second line.</p>"
        )
        assertEquals("First line.\n\nSecond line.", synopsis)

        val cleaned = WeTriedTlsProvider.cleanChapterHtml(
            "<p>Hello world</p><p>&nbsp;</p><script>alert(1)</script><p><img src=\"/covers/art.png\"/></p>"
        )
        assertTrue(cleaned.contains("Hello world"))
        assertFalse(cleaned.contains("<script"))
        assertTrue(cleaned.contains("https://wetriedtls.com/covers/art.png"))
        assertFalse(cleaned.contains("&nbsp;"))
    }

    @Test
    fun jacksonDtosParseLiveApiPayloads() {
        val queryJson = """
            {
              "meta": {"total": 186, "per_page": 20, "current_page": 1, "last_page": 10},
              "data": [
                {
                  "id": 15,
                  "title": "A Regressor's Tale of Cultivation",
                  "series_type": "Novel",
                  "series_slug": "a-regressors-tale-of-cultivation",
                  "thumbnail": "https://media.reaperscans.net/file/7BSHk1m/cover.png",
                  "status": "Completed",
                  "rating": 4.8974357,
                  "language": "en"
                }
              ]
            }
        """.trimIndent()
        val parsedQuery = parseJson<WeTriedTlsProvider.QueryResponseDto>(queryJson)
        assertEquals(186, parsedQuery.meta?.total)
        assertEquals(1, parsedQuery.data.size)
        assertEquals("a-regressors-tale-of-cultivation", parsedQuery.data[0].seriesSlug)

        val chapterJson = """
            {
              "chapter": {
                "chapter_slug": "chapter-0",
                "chapter_name": "Chapter 0",
                "chapter_title": "Prologue",
                "chapter_content": "<p>I am an Earthling.</p>",
                "price": 0,
                "public": true
              }
            }
        """.trimIndent()
        val parsedChapter = parseJson<WeTriedTlsProvider.ChapterEnvelopeDto>(chapterJson)
        assertNotNull(parsedChapter.chapter)
        assertEquals("<p>I am an Earthling.</p>", parsedChapter.chapter?.chapterContent)
        assertEquals(true, parsedChapter.chapter?.isPublic)
    }
}
