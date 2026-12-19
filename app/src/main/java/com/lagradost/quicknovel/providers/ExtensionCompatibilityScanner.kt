package com.lagradost.quicknovel.providers

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import com.lagradost.quicknovel.BuildConfig
import com.lagradost.quicknovel.extensions.ExtensionListing
import com.lagradost.quicknovel.extensions.ExtensionRepositoryManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

enum class ExtensionCompatStatus {
    COMPATIBLE,
    WARNING,
    CLOUDFLARE,
    INCOMPATIBLE,
}

data class ExtensionCompatibilityResult(
    val id: String,
    val name: String,
    val version: String,
    val language: String,
    val site: String,
    val bundleUrl: String,
    val status: ExtensionCompatStatus,
    val bundleSizeBytes: Int = 0,
    val httpStatus: Int? = null,
    val unsupportedImports: List<String> = emptyList(),
    val missingExports: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val errors: List<String> = emptyList(),
    val latencyMs: Long = 0L,
    val summary: String,
)

/**
 * Inspects LNReader catalog plugins strictly in-memory WITHOUT installing or executing them.
 * Checks required exports, module imports against ExtensionJsRuntime's supported module table,
 * unsupported runtime APIs (e.g. fetchProto, protobuf, WebAssembly, Node built-ins),
 * HTTP/Cloudflare blocks, and exports shareable diagnostic logs for easy troubleshooting.
 */
object ExtensionCompatibilityScanner {
    private const val MAX_SCAN_BUNDLE_BYTES = 4 * 1024 * 1024
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val MAX_REDIRECTS = 5
    private const val DIAGNOSTICS_SUBDIR = "diagnostics"

    // Must match ExtensionJsRuntime.kt this.require(name) dispatch table.
    val SUPPORTED_MODULES: Set<String> = setOf(
        "@libs/fetch",
        "cheerio",
        "htmlparser2",
        "@libs/storage",
        "dayjs",
        "@libs/isAbsoluteUrl",
        "urlencode",
        "@libs/utils",
        "@libs/aes",
        "@libs/pluginError",
        "@libs/defaultCover",
        "@/types/constants",
        "@libs/novelStatus",
        "@libs/filterInputs",
    )

    private val REQUIRE_REGEX = Regex("""\brequire\s*\(\s*["']([^"'\r\n]{1,120})["']\s*\)""")
    private val FETCH_PROTO_REGEX = Regex("""\bfetchProto\s*\(""")
    private val EVAL_OR_FUNC_REGEX = Regex("""\bnew\s+Function\s*\(|\beval\s*\(""")
    private val WASM_REGEX = Regex("""\bWebAssembly\b""")
    private val SHARED_ARRAY_BUFFER_REGEX = Regex("""\bSharedArrayBuffer\b""")
    private val DYNAMIC_IMPORT_REGEX = Regex("""\bimport\s*\(""")
    private val NODE_GLOBAL_REGEX = Regex("""\bprocess\.env\b|\b__dirname\b|\b__filename\b""")
    private val CLOUDFLARE_HTML_MARKERS = listOf(
        "cf-browser-verification",
        "challenges.cloudflare.com",
        "__cf_chl_opt",
        "just a moment...",
        "turnstile",
    )

    /**
     * Pure static compatibility analysis on a downloaded JS bundle string.
     * Safe to run in unit tests without Android Context or network access.
     */
    fun analyzeBundleSource(
        id: String,
        name: String,
        version: String,
        language: String,
        site: String,
        bundleUrl: String,
        source: String,
        httpStatus: Int? = 200,
        latencyMs: Long = 0L,
    ): ExtensionCompatibilityResult {
        val bytes = source.toByteArray(Charsets.UTF_8).size
        val trimmed = source.trimStart()
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (trimmed.isEmpty()) {
            errors += "Downloaded plugin bundle is empty"
            return ExtensionCompatibilityResult(
                id = id,
                name = name,
                version = version,
                language = language,
                site = site,
                bundleUrl = bundleUrl,
                status = ExtensionCompatStatus.INCOMPATIBLE,
                bundleSizeBytes = bytes,
                httpStatus = httpStatus,
                errors = errors,
                latencyMs = latencyMs,
                summary = errors.first(),
            )
        }

        val lowerHead = trimmed.take(2048).lowercase(Locale.ROOT)
        if (lowerHead.startsWith("<!doctype html") || lowerHead.startsWith("<html")) {
            val isCf = CLOUDFLARE_HTML_MARKERS.any { lowerHead.contains(it) }
            if (isCf) {
                errors += "Bundle URL returned a Cloudflare challenge HTML page"
                return ExtensionCompatibilityResult(
                    id = id,
                    name = name,
                    version = version,
                    language = language,
                    site = site,
                    bundleUrl = bundleUrl,
                    status = ExtensionCompatStatus.CLOUDFLARE,
                    bundleSizeBytes = bytes,
                    httpStatus = httpStatus,
                    errors = errors,
                    latencyMs = latencyMs,
                    summary = errors.first(),
                )
            }
            errors += "Bundle URL returned HTML instead of JavaScript"
            return ExtensionCompatibilityResult(
                id = id,
                name = name,
                version = version,
                language = language,
                site = site,
                bundleUrl = bundleUrl,
                status = ExtensionCompatStatus.INCOMPATIBLE,
                bundleSizeBytes = bytes,
                httpStatus = httpStatus,
                errors = errors,
                latencyMs = latencyMs,
                summary = errors.first(),
            )
        }

        // Check require(...) imports against runtime supported table
        val foundImports = REQUIRE_REGEX.findAll(source)
            .map { it.groupValues[1].trim() }
            .distinct()
            .sorted()
            .toList()
        val unsupportedImports = foundImports.filterNot { imp ->
            imp in SUPPORTED_MODULES || imp.startsWith("./") || imp.startsWith("../")
        }
        if (unsupportedImports.isNotEmpty()) {
            errors += "Unsupported module import(s): ${unsupportedImports.joinToString(", ")}"
        }

        // Explicitly unsupported LNReader runtime helpers
        if (FETCH_PROTO_REGEX.containsMatchIn(source)) {
            errors += "Uses fetchProto() (protobuf binary POST not supported by runtime)"
        }
        if (WASM_REGEX.containsMatchIn(source)) {
            errors += "Requires WebAssembly (not supported in Rhino JS runtime)"
        }

        // Required LNReader v3 plugin methods
        val missingExports = mutableListOf<String>()
        if (!source.contains("searchNovels")) missingExports += "searchNovels"
        if (!source.contains("parseNovel")) missingExports += "parseNovel"
        if (!source.contains("parseChapter")) missingExports += "parseChapter"
        if (missingExports.isNotEmpty()) {
            errors += "Missing expected plugin method(s): ${missingExports.joinToString(", ")}"
        }

        // Non-fatal compatibility warnings
        if (SHARED_ARRAY_BUFFER_REGEX.containsMatchIn(source)) {
            warnings += "References SharedArrayBuffer (may degrade under Rhino)"
        }
        if (EVAL_OR_FUNC_REGEX.containsMatchIn(source)) {
            warnings += "Uses eval() or new Function() (may fail or be blocked)"
        }
        if (DYNAMIC_IMPORT_REGEX.containsMatchIn(source)) {
            warnings += "Uses dynamic import() (ES modules not supported)"
        }
        if (NODE_GLOBAL_REGEX.containsMatchIn(source)) {
            warnings += "References Node globals (process.env / __dirname)"
        }
        if (source.contains("customJS", ignoreCase = false) || source.contains("webView", ignoreCase = false)) {
            warnings += "May rely on browser/WebView features on some pages"
        }
        if (source.contains("fetchFile") && source.contains("POST")) {
            warnings += "Uses fetchFile with POST (runtime supports GET only for binary fetchFile)"
        }
        if (bytes > 1_500_000) {
            warnings += "Large bundle (${formatSizeCompact(bytes)}); may run slower on device"
        }
        if (CLOUDFLARE_HTML_MARKERS.any { source.contains(it, ignoreCase = true) }) {
            warnings += "Contains Cloudflare challenge handling (site may require verification)"
        }

        val status = when {
            errors.isNotEmpty() -> ExtensionCompatStatus.INCOMPATIBLE
            warnings.isNotEmpty() -> ExtensionCompatStatus.WARNING
            else -> ExtensionCompatStatus.COMPATIBLE
        }

        val summary = when {
            errors.isNotEmpty() -> errors.joinToString(" | ")
            warnings.isNotEmpty() -> warnings.joinToString(" | ")
            else -> "Ready (${foundImports.size} supported import(s), ${formatSizeCompact(bytes)})"
        }

        return ExtensionCompatibilityResult(
            id = id,
            name = name,
            version = version,
            language = language,
            site = site,
            bundleUrl = bundleUrl,
            status = status,
            bundleSizeBytes = bytes,
            httpStatus = httpStatus,
            unsupportedImports = unsupportedImports,
            missingExports = missingExports,
            warnings = warnings,
            errors = errors,
            latencyMs = latencyMs,
            summary = summary,
        )
    }

    suspend fun scanSingleListing(listing: ExtensionListing): ExtensionCompatibilityResult =
        withContext(Dispatchers.IO) {
            val startedNs = System.nanoTime()
            var connection: HttpURLConnection? = null
            try {
                connection = openSafeConnection(listing.url)
                val status = connection.responseCode
                val elapsedMs = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(1L)
                if (status == 403 || status == 503 || status == 429) {
                    val errText = runCatching {
                        connection.errorStream?.bufferedReader()?.use { it.readText().take(2048) }.orEmpty()
                    }.getOrDefault("")
                    val isCf = CLOUDFLARE_HTML_MARKERS.any { errText.contains(it, ignoreCase = true) } ||
                        connection.getHeaderField("Server")?.contains("cloudflare", ignoreCase = true) == true
                    val reason = if (isCf) {
                        "HTTP $status Cloudflare block while fetching plugin bundle"
                    } else {
                        "HTTP $status while fetching plugin bundle"
                    }
                    return@withContext ExtensionCompatibilityResult(
                        id = listing.id,
                        name = listing.name,
                        version = listing.version,
                        language = listing.language,
                        site = listing.site,
                        bundleUrl = listing.url,
                        status = if (isCf) ExtensionCompatStatus.CLOUDFLARE else ExtensionCompatStatus.INCOMPATIBLE,
                        httpStatus = status,
                        errors = listOf(reason),
                        latencyMs = elapsedMs,
                        summary = reason,
                    )
                }
                if (status !in 200..299) {
                    val reason = "HTTP $status while fetching plugin bundle"
                    return@withContext ExtensionCompatibilityResult(
                        id = listing.id,
                        name = listing.name,
                        version = listing.version,
                        language = listing.language,
                        site = listing.site,
                        bundleUrl = listing.url,
                        status = ExtensionCompatStatus.INCOMPATIBLE,
                        httpStatus = status,
                        errors = listOf(reason),
                        latencyMs = elapsedMs,
                        summary = reason,
                    )
                }

                val body = connection.inputStream.use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_SCAN_BUNDLE_BYTES) {
                            throw IllegalStateException("Bundle exceeds 4 MB scan limit")
                        }
                        output.write(buffer, 0, read)
                    }
                    output.toString(Charsets.UTF_8.name())
                }
                val finalElapsed = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(1L)
                analyzeBundleSource(
                    id = listing.id,
                    name = listing.name,
                    version = listing.version,
                    language = listing.language,
                    site = listing.site,
                    bundleUrl = listing.url,
                    source = body,
                    httpStatus = status,
                    latencyMs = finalElapsed,
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (error: Throwable) {
                val elapsedMs = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(1L)
                val msg = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
                val isCf = msg.contains("cloudflare", ignoreCase = true) ||
                    msg.contains("turnstile", ignoreCase = true)
                ExtensionCompatibilityResult(
                    id = listing.id,
                    name = listing.name,
                    version = listing.version,
                    language = listing.language,
                    site = listing.site,
                    bundleUrl = listing.url,
                    status = if (isCf) ExtensionCompatStatus.CLOUDFLARE else ExtensionCompatStatus.INCOMPATIBLE,
                    errors = listOf(msg),
                    latencyMs = elapsedMs,
                    summary = msg,
                )
            } finally {
                runCatching { connection?.disconnect() }
            }
        }

    suspend fun scanCatalog(
        listings: List<ExtensionListing>,
        concurrency: Int = 5,
        onProgress: (completed: Int, total: Int, latest: ExtensionCompatibilityResult) -> Unit = { _, _, _ -> },
    ): List<ExtensionCompatibilityResult> = coroutineScope {
        if (listings.isEmpty()) return@coroutineScope emptyList()
        val semaphore = Semaphore(concurrency.coerceIn(1, 8))
        val completed = AtomicInteger(0)
        val total = listings.size
        listings.map { listing ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    scanSingleListing(listing).also { result ->
                        onProgress(completed.incrementAndGet(), total, result)
                    }
                }
            }
        }.awaitAll()
    }

    /**
     * Ensures at least the official LNReader repository is available when scanning catalog
     * listings, fetches the manifest read-only, and returns parsed listings without installing.
     */
    suspend fun loadCatalogForScan(context: Context): Result<List<ExtensionListing>> =
        withContext(Dispatchers.IO) {
            val repos = ExtensionRepositoryManager.getRepositories(context)
            if (repos.isEmpty()) {
                ExtensionRepositoryManager.addRepository(
                    context,
                    ExtensionRepositoryManager.OFFICIAL_LNREADER_REPO_URL,
                )
            }
            ExtensionRepositoryManager.refresh(context)
        }

    private fun openSafeConnection(initialUrl: String): HttpURLConnection {
        var current = URL(initialUrl)
        repeat(MAX_REDIRECTS + 1) { redirectIdx ->
            val protocol = current.protocol.lowercase(Locale.ROOT)
            require(protocol == "https" || protocol == "http") {
                "Unsupported URL protocol: $protocol"
            }
            require(current.userInfo == null) { "Embedded URL credentials are not allowed" }
            val host = current.host?.lowercase(Locale.ROOT)?.trimEnd('.').orEmpty()
            require(host.isNotBlank() && !isBlockedHost(host)) {
                "Invalid or blocked extension bundle host"
            }

            val conn = current.openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.requestMethod = "GET"
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.setRequestProperty("Accept", "application/javascript, text/javascript, text/plain, */*")
            conn.setRequestProperty("User-Agent", "NovelIntent/${BuildConfig.VERSION_NAME} Diagnostics")

            val code = try {
                conn.responseCode
            } catch (t: Throwable) {
                conn.disconnect()
                throw t
            }
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                require(!location.isNullOrBlank()) { "Redirect missing Location header" }
                require(redirectIdx < MAX_REDIRECTS) { "Too many redirects" }
                val next = URL(current, location)
                require(!(protocol == "https" && next.protocol.equals("http", ignoreCase = true))) {
                    "HTTPS redirect downgraded to HTTP"
                }
                current = next
            } else {
                return conn
            }
        }
        throw IllegalStateException("Could not open extension bundle URL")
    }

    fun formatDiagnosticLogReport(
        providerResults: List<ProviderDiagnosticResult> = emptyList(),
        compatResults: List<ExtensionCompatibilityResult> = emptyList(),
        appVersion: String = BuildConfig.VERSION_NAME,
        androidRelease: String = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        deviceLabel: String = "${Build.MANUFACTURER} ${Build.MODEL}",
        timestamp: String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date()),
    ): String = buildString {
        appendLine("================================================================")
        appendLine("NOVEL INTENT — PROVIDER & EXTENSION DIAGNOSTICS REPORT")
        appendLine("================================================================")
        appendLine("Generated : $timestamp")
        appendLine("App Ver   : $appVersion")
        appendLine("Android   : $androidRelease")
        appendLine("Device    : $deviceLabel")
        appendLine("Supported LNReader modules (${SUPPORTED_MODULES.size}):")
        appendLine("  ${SUPPORTED_MODULES.sorted().joinToString(", ")}")
        appendLine()

        if (providerResults.isNotEmpty()) {
            val ok = providerResults.count { it.status == DiagnosticStatus.OK }
            val cf = providerResults.count { it.status == DiagnosticStatus.CLOUDFLARE }
            val empty = providerResults.count { it.status == DiagnosticStatus.EMPTY }
            val err = providerResults.count { it.status == DiagnosticStatus.ERROR }
            appendLine("----------------------------------------------------------------")
            appendLine("INSTALLED PROVIDER LIVE TESTS (${providerResults.size} tested)")
            appendLine("OK: $ok | Cloudflare: $cf | Empty: $empty | Error: $err")
            appendLine("----------------------------------------------------------------")
            providerResults.forEach { r ->
                val tag = if (r.isExtension) "EXT" else "BUILTIN"
                appendLine("[${r.status.name}] [$tag] ${r.providerName} (${r.lang}) · ${r.latencyMs}ms" +
                    (r.httpStatus?.let { " · HTTP $it" } ?: ""))
                appendLine("  -> ${r.message}")
            }
            appendLine()
        }

        if (compatResults.isNotEmpty()) {
            val compat = compatResults.count { it.status == ExtensionCompatStatus.COMPATIBLE }
            val warn = compatResults.count { it.status == ExtensionCompatStatus.WARNING }
            val cf = compatResults.count { it.status == ExtensionCompatStatus.CLOUDFLARE }
            val bad = compatResults.count { it.status == ExtensionCompatStatus.INCOMPATIBLE }
            appendLine("----------------------------------------------------------------")
            appendLine("UNINSTALLED LNREADER CATALOG COMPATIBILITY (${compatResults.size} scanned)")
            appendLine("Compatible: $compat | Warning: $warn | Cloudflare: $cf | Incompatible: $bad")
            appendLine("----------------------------------------------------------------")

            val ordered = compatResults.sortedWith(
                compareBy<ExtensionCompatibilityResult> {
                    when (it.status) {
                        ExtensionCompatStatus.INCOMPATIBLE -> 0
                        ExtensionCompatStatus.CLOUDFLARE -> 1
                        ExtensionCompatStatus.WARNING -> 2
                        ExtensionCompatStatus.COMPATIBLE -> 3
                    }
                }.thenBy { it.language.lowercase(Locale.ROOT) }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
            )

            ordered.forEach { item ->
                appendLine("[${item.status.name}] ${item.name} (${item.id} v${item.version}, ${item.language}) · ${item.site}")
                if (item.unsupportedImports.isNotEmpty()) {
                    appendLine("  Unsupported imports: ${item.unsupportedImports.joinToString(", ")}")
                }
                if (item.missingExports.isNotEmpty()) {
                    appendLine("  Missing exports    : ${item.missingExports.joinToString(", ")}")
                }
                item.errors.forEach { appendLine("  ERROR  : $it") }
                item.warnings.forEach { appendLine("  WARN   : $it") }
                if (item.errors.isEmpty() && item.warnings.isEmpty()) {
                    appendLine("  OK     : ${item.summary}")
                }
            }
            appendLine()
        }

        appendLine("================================================================")
        appendLine("END OF REPORT")
        appendLine("================================================================")
    }

    fun writeReportFile(context: Context, reportText: String): File {
        val dir = File(context.cacheDir, DIAGNOSTICS_SUBDIR)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        val stamp = SimpleDateFormat("yyyy_MM_dd_HH_mm_ss", Locale.US).format(Date())
        val file = File(dir, "novel_intent_diagnostics_$stamp.log")
        file.writeText(reportText, Charsets.UTF_8)
        return file
    }

    fun shareReportFile(context: Context, file: File): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.provider",
            file,
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Novel Intent Provider & Compatibility Diagnostics")
            putExtra(Intent.EXTRA_TEXT, "Attached: ${file.name}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share diagnostics log").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun isBlockedHost(rawHost: String): Boolean {
        val host = rawHost.lowercase(Locale.ROOT).trimEnd('.')
        if (host == "localhost" || host.endsWith(".localhost")) return true
        val literal = host.removePrefix("[").removeSuffix("]")
        val isIpLiteral = literal.contains(':') ||
            literal.matches(Regex("""\d{1,3}(?:\.\d{1,3}){3}"""))
        if (!isIpLiteral) return false
        val address = runCatching { InetAddress.getByName(literal) }.getOrNull() ?: return true
        val bytes = address.address
        val privateV4 = bytes.size == 4 && (
            (bytes[0].toInt() and 0xff) == 10 ||
            (bytes[0].toInt() and 0xff) == 127 ||
            ((bytes[0].toInt() and 0xff) == 169 && (bytes[1].toInt() and 0xff) == 254) ||
            ((bytes[0].toInt() and 0xff) == 172 && (bytes[1].toInt() and 0xff) in 16..31) ||
            ((bytes[0].toInt() and 0xff) == 192 && (bytes[1].toInt() and 0xff) == 168) ||
            ((bytes[0].toInt() and 0xff) == 100 && (bytes[1].toInt() and 0xff) in 64..127) ||
            (bytes[0].toInt() and 0xff) == 0 ||
            (bytes[0].toInt() and 0xff) >= 224
        )
        val firstV6 = if (bytes.size == 16) bytes[0].toInt() and 0xff else 0
        val uniqueLocalV6 = bytes.size == 16 && (firstV6 and 0xfe) == 0xfc
        return privateV4 || uniqueLocalV6 || address.isAnyLocalAddress ||
            address.isLoopbackAddress || address.isLinkLocalAddress ||
            address.isSiteLocalAddress || address.isMulticastAddress
    }

    private fun formatSizeCompact(bytes: Int): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        return if (kb < 1024.0) String.format(Locale.US, "%.1f KB", kb)
        else String.format(Locale.US, "%.2f MB", kb / 1024.0)
    }
}
