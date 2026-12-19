package com.lagradost.quicknovel.providers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtensionCompatibilityScannerTest {
    @Test
    fun compatiblePluginUsingSupportedModulesPassesCleanly() {
        val js = """
            const { fetchApi } = require('@libs/fetch');
            const { load } = require('cheerio');
            const dayjs = require('dayjs');
            class DemoPlugin {
                async searchNovels(term) { return []; }
                async parseNovel(url) { return {}; }
                async parseChapter(url) { return ''; }
            }
            exports.default = new DemoPlugin();
        """.trimIndent()

        val result = ExtensionCompatibilityScanner.analyzeBundleSource(
            id = "demo-en",
            name = "Demo Novels",
            version = "1.0.0",
            language = "English",
            site = "https://demo.example",
            bundleUrl = "https://cdn.example/demo.js",
            source = js,
        )
        assertEquals(ExtensionCompatStatus.COMPATIBLE, result.status)
        assertTrue(result.unsupportedImports.isEmpty())
        assertTrue(result.missingExports.isEmpty())
    }

    @Test
    fun unsupportedImportsAndFetchProtoMarkPluginIncompatible() {
        val js = """
            const cryptoJs = require('crypto-js');
            const { fetchProto } = require('@libs/fetch');
            class ProtoPlugin {
                async searchNovels(t) { return fetchProto(); }
                async parseNovel(u) { return {}; }
                async parseChapter(u) { return ''; }
            }
        """.trimIndent()

        val result = ExtensionCompatibilityScanner.analyzeBundleSource(
            id = "proto-en",
            name = "Proto Source",
            version = "2.1.0",
            language = "English",
            site = "https://proto.example",
            bundleUrl = "https://cdn.example/proto.js",
            source = js,
        )
        assertEquals(ExtensionCompatStatus.INCOMPATIBLE, result.status)
        assertTrue(result.unsupportedImports.contains("crypto-js"))
        assertTrue(result.summary.contains("fetchProto"))
    }

    @Test
    fun missingRequiredPluginExportsAreReported() {
        val js = """
            const { load } = require('cheerio');
            class PartialPlugin {
                async searchNovels(t) { return []; }
            }
        """.trimIndent()

        val result = ExtensionCompatibilityScanner.analyzeBundleSource(
            id = "partial",
            name = "Partial",
            version = "1.0.0",
            language = "English",
            site = "https://partial.example",
            bundleUrl = "https://cdn.example/partial.js",
            source = js,
        )
        assertEquals(ExtensionCompatStatus.INCOMPATIBLE, result.status)
        assertEquals(listOf("parseNovel", "parseChapter"), result.missingExports)
    }

    @Test
    fun cloudflareHtmlResponseClassifiedAsCloudflare() {
        val html = "<!DOCTYPE html><html><head><title>Just a moment...</title></head><body>challenges.cloudflare.com</body></html>"
        val result = ExtensionCompatibilityScanner.analyzeBundleSource(
            id = "cf-test",
            name = "CF Blocked",
            version = "1.0.0",
            language = "English",
            site = "https://cf.example",
            bundleUrl = "https://cf.example/plugin.js",
            source = html,
            httpStatus = 403,
        )
        assertEquals(ExtensionCompatStatus.CLOUDFLARE, result.status)
    }

    @Test
    fun diagnosticReportFormatsSummaryAndReasonsClearly() {
        val bad = ExtensionCompatibilityScanner.analyzeBundleSource(
            id = "bad-one",
            name = "Bad One",
            version = "1.2.3",
            language = "English",
            site = "https://bad.example",
            bundleUrl = "https://cdn.example/bad.js",
            source = "const fs = require('fs');",
        )
        val report = ExtensionCompatibilityScanner.formatDiagnosticLogReport(
            providerResults = listOf(
                ProviderDiagnosticResult(
                    providerName = "Ranobes",
                    lang = "en",
                    isExtension = false,
                    status = DiagnosticStatus.CLOUDFLARE,
                    latencyMs = 420L,
                    httpStatus = 403,
                    cloudflareDetected = true,
                    message = "Cloudflare verification required for ranobes.top",
                )
            ),
            compatResults = listOf(bad),
            appVersion = "3.9.1",
            androidRelease = "15 (API 35)",
            deviceLabel = "TestPhone",
            timestamp = "2026-12-19 16:00:00 UTC",
        )
        assertTrue(report.contains("NOVEL INTENT — PROVIDER & EXTENSION DIAGNOSTICS REPORT"))
        assertTrue(report.contains("Ranobes (en)"))
        assertTrue(report.contains("Unsupported imports: fs"))
        assertTrue(report.contains("Missing exports    : searchNovels, parseNovel, parseChapter"))
    }
}
