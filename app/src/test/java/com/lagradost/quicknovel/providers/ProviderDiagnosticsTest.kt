package com.lagradost.quicknovel.providers

import com.lagradost.quicknovel.ChapterData
import com.lagradost.quicknovel.HeadMainPageResponse
import com.lagradost.quicknovel.LoadResponse
import com.lagradost.quicknovel.MainAPI
import com.lagradost.quicknovel.SearchResponse
import com.lagradost.quicknovel.StreamResponse
import com.lagradost.quicknovel.network.CloudflareChallengeException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderDiagnosticsTest {
    @Test
    fun reportsOkEmptyCloudflareAndErrorStatesCleanly() = runBlocking {
        val okApi = object : MainAPI() {
            override val name = "OkSource"
            override val mainUrl = "https://ok.example"
            override val hasMainPage = true

            override suspend fun search(query: String): List<SearchResponse> = listOf(
                SearchResponse("Shadow Slave", "https://ok.example/book/1", apiName = name)
            )

            override suspend fun loadMainPage(
                page: Int,
                mainCategory: String?,
                orderBy: String?,
                tag: String?,
            ): HeadMainPageResponse = HeadMainPageResponse("https://ok.example", emptyList())

            override suspend fun load(url: String): LoadResponse = StreamResponse(
                url = url,
                name = "Shadow Slave",
                apiName = name,
                data = listOf(ChapterData("Chapter 1", "https://ok.example/ch/1", null, null)),
            )

            override suspend fun loadHtml(url: String): String = "<p>Chapter one content</p>"
        }

        val okReport = ProviderDiagnostics.diagnoseSingle(okApi, query = "shadow", deepCheck = true)
        assertEquals(DiagnosticStatus.OK, okReport.status)
        assertEquals(1, okReport.searchCount)
        assertEquals(1, okReport.chapterCount)
        assertTrue((okReport.chapterHtmlLength ?: 0) > 10)
        assertFalse(okReport.cloudflareDetected)

        val cfApi = object : MainAPI() {
            override val name = "CfSource"
            override val mainUrl = "https://cf.example"
            override suspend fun search(query: String): List<SearchResponse> {
                throw CloudflareChallengeException("https://cf.example", "cf.example", "Verify in browser")
            }
        }
        val cfReport = ProviderDiagnostics.diagnoseSingle(cfApi)
        assertEquals(DiagnosticStatus.CLOUDFLARE, cfReport.status)
        assertTrue(cfReport.cloudflareDetected)
        assertEquals(403, cfReport.httpStatus)

        val emptyApi = object : MainAPI() {
            override val name = "EmptySource"
            override val mainUrl = "https://empty.example"
            override suspend fun search(query: String): List<SearchResponse> = emptyList()
        }
        val emptyReport = ProviderDiagnostics.diagnoseSingle(emptyApi)
        assertEquals(DiagnosticStatus.EMPTY, emptyReport.status)

        val failingApi = object : MainAPI() {
            override val name = "FailSource"
            override val mainUrl = "https://fail.example"
            override suspend fun search(query: String): List<SearchResponse> {
                error("Server returned HTTP 502 Bad Gateway")
            }
        }
        val failReport = ProviderDiagnostics.diagnoseSingle(failingApi)
        assertEquals(DiagnosticStatus.ERROR, failReport.status)
        assertEquals(502, failReport.httpStatus)
        assertFalse(failReport.cloudflareDetected)
    }

    @Test
    fun diagnoseBatchDeduplicatesProvidersByName() = runBlocking {
        val dupA = object : MainAPI() {
            override val name = "WuxiaBox"
            override val mainUrl = "https://www.wuxiabox.com"
            override suspend fun search(query: String): List<SearchResponse> = listOf(
                SearchResponse("Shadow", "https://www.wuxiabox.com/novel/1.html", apiName = name)
            )
        }
        val dupB = object : MainAPI() {
            override val name = "WuxiaBox"
            override val mainUrl = "https://www.wuxiabox.com"
            override suspend fun search(query: String): List<SearchResponse> = listOf(
                SearchResponse("Shadow", "https://www.wuxiabox.com/novel/1.html", apiName = name)
            )
        }

        val batch = ProviderDiagnostics.diagnoseBatch(listOf(dupA, dupB), query = "shadow")
        assertEquals(1, batch.size)
        assertEquals("WuxiaBox", batch.single().providerName)
    }
}
