package com.lagradost.quicknovel.util

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty
import com.lagradost.quicknovel.APIRepository
import com.lagradost.quicknovel.AdvancedTtsSnapshot
import com.lagradost.quicknovel.AdvancedTtsStore
import com.lagradost.quicknovel.BookDownloader2
import com.lagradost.quicknovel.BookDownloader2Helper
import com.lagradost.quicknovel.BookDownloader2Helper.checkWrite
import com.lagradost.quicknovel.BookDownloader2Helper.requestRW
import com.lagradost.quicknovel.DOWNLOAD_EPUB_LAST_ACCESS
import com.lagradost.quicknovel.DOWNLOAD_EPUB_SIZE
import com.lagradost.quicknovel.DOWNLOAD_FOLDER
import com.lagradost.quicknovel.DOWNLOAD_OFFSET
import com.lagradost.quicknovel.DOWNLOAD_POSTER
import com.lagradost.quicknovel.DOWNLOAD_SETTINGS
import com.lagradost.quicknovel.DOWNLOAD_SIZE
import com.lagradost.quicknovel.DOWNLOAD_TOTAL
import com.lagradost.quicknovel.DataStore
import com.lagradost.quicknovel.DataStore.getDefaultSharedPrefs
import com.lagradost.quicknovel.DataStore.getSharedPrefs
import com.lagradost.quicknovel.DataStore.mapper
import com.lagradost.quicknovel.Editor
import com.lagradost.quicknovel.EPUB_BITSET_POSITION
import com.lagradost.quicknovel.EPUB_CURRENT_ML
import com.lagradost.quicknovel.EPUB_CURRENT_POSITION
import com.lagradost.quicknovel.EPUB_CURRENT_POSITION_CHAPTER
import com.lagradost.quicknovel.EPUB_CURRENT_POSITION_READ_AT
import com.lagradost.quicknovel.EPUB_CURRENT_POSITION_SCROLL
import com.lagradost.quicknovel.EPUB_CURRENT_POSITION_SCROLL_CHAR
import com.lagradost.quicknovel.EPUB_CURRENT_VISUAL_POSITION
import com.lagradost.quicknovel.ErrorLoadingException
import com.lagradost.quicknovel.FileHelper
import com.lagradost.quicknovel.HISTORY_FOLDER
import com.lagradost.quicknovel.LIBRARY_CATEGORIES_ORDER
import com.lagradost.quicknovel.LIBRARY_CATEGORY_ASSIGNMENTS
import com.lagradost.quicknovel.LIBRARY_COLLECTIONS_TAB_NAME
import com.lagradost.quicknovel.LIBRARY_CUSTOM_CATEGORIES
import com.lagradost.quicknovel.LIBRARY_NEONEXUS_COLUMNS
import com.lagradost.quicknovel.LIBRARY_NEONEXUS_PACKS
import com.lagradost.quicknovel.R
import com.lagradost.quicknovel.RESULT_BOOKMARK
import com.lagradost.quicknovel.RESULT_BOOKMARK_STATE
import com.lagradost.quicknovel.ReaderIntelligenceSnapshot
import com.lagradost.quicknovel.ReaderIntelligenceStore
import com.lagradost.quicknovel.TOTAL_READING_TIME_MS
import com.lagradost.quicknovel.downloader.BookFileHandle
import com.lagradost.quicknovel.downloader.BookState
import com.lagradost.quicknovel.extensions.ExtensionHttpClient
import com.lagradost.quicknovel.extensions.ExtensionJsRuntime
import com.lagradost.quicknovel.extensions.ExtensionProviderRegistry
import com.lagradost.quicknovel.extensions.ExtensionRepositoryManager
import com.lagradost.quicknovel.ui.download.CategoryPackHelper
import com.lagradost.quicknovel.ui.download.DownloadFragment
import com.lagradost.quicknovel.ui.download.LibraryCategory
import com.lagradost.quicknovel.ui.download.LibraryCategoryDefaults
import com.lagradost.quicknovel.ui.download.LibraryCategoryStoreHelper
import com.lagradost.quicknovel.ui.download.NeoNexusPackEngine
import com.lagradost.quicknovel.ui.download.NeoNexusPackStore
import com.lagradost.quicknovel.updates.UpdateCenterSnapshot
import com.lagradost.quicknovel.updates.UpdateCenterStore
import com.lagradost.quicknovel.util.Apis.Companion.getApiSettings
import com.lagradost.quicknovel.util.Apis.Companion.getInstalledExtensionProviderInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.lang.System.currentTimeMillis
import java.text.SimpleDateFormat
import java.util.BitSet
import java.util.Date
import java.util.Locale

object BackupUtils {
    private const val MAX_BACKUP_BYTES = 50L * 1024L * 1024L
    private const val MAX_EXTENSIONS_BACKUP_TOTAL_CHARS = 24 * 1024 * 1024
    private const val EXTENSION_SEEN_KEY = "extension_provider_names_seen"

    data class BackupScope(
        val includeBookmarks: Boolean = true,
        val includeSettings: Boolean = true,
        val includeProgress: Boolean = true,
    )

    data class BackupSummary(
        val schemaVersion: Int,
        val appName: String,
        val createdAt: Long,
        val bookmarkCount: Int,
        val customCategoryCount: Int,
        val settingsCount: Int,
        val progressCount: Int,
        val collectionPackCount: Int = 0,
        val collectionNovelCount: Int = 0,
        val downloadCount: Int = 0,
        val extensionCount: Int = 0,
        val extensionRepoCount: Int = 0,
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    data class BackupInstalledExtension(
        @JsonProperty("id") val id: String = "",
        @JsonProperty("manifestJson") val manifestJson: String = "",
        @JsonProperty("bundleJs") val bundleJs: String = "",
        @JsonProperty("customJs") val customJs: String? = null,
        @JsonProperty("customCss") val customCss: String? = null,
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    data class BackupExtensionsSnapshot(
        @JsonProperty("repositories") val repositories: List<String> = emptyList(),
        @JsonProperty("cloudflareRecoveryEnabled") val cloudflareRecoveryEnabled: Boolean? = null,
        @JsonProperty("installed") val installed: List<BackupInstalledExtension> = emptyList(),
        @JsonProperty("storage") val storage: Map<String, Map<String, String>> = emptyMap(),
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    data class BackupVars(
        @JsonProperty("_Bool") val _Bool: Map<String, Boolean>? = null,
        @JsonProperty("_Int") val _Int: Map<String, Int>? = null,
        @JsonProperty("_String") val _String: Map<String, String>? = null,
        @JsonProperty("_Float") val _Float: Map<String, Float>? = null,
        @JsonProperty("_Long") val _Long: Map<String, Long>? = null,
        @JsonProperty("_StringSet") val _StringSet: Map<String, Set<String>?>? = null,
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    data class BackupFile(
        @JsonProperty("datastore") val datastore: BackupVars = BackupVars(),
        @JsonProperty("settings") val settings: BackupVars = BackupVars(),
        @JsonProperty("schemaVersion") val schemaVersion: Int = 4,
        @JsonProperty("appName") val appName: String = "Novel Intent",
        @JsonProperty("createdAt") val createdAt: Long = 0L,
        @JsonProperty("advancedTts") val advancedTts: AdvancedTtsSnapshot? = null,
        @JsonProperty("readerIntelligence") val readerIntelligence: ReaderIntelligenceSnapshot? = null,
        @JsonProperty("updateCenter") val updateCenter: UpdateCenterSnapshot? = null,
        @JsonProperty("extensions") val extensions: BackupExtensionsSnapshot? = null,
    )

    internal fun isBookmarkKey(key: String): Boolean =
        key.startsWith("$RESULT_BOOKMARK/") ||
            key == RESULT_BOOKMARK ||
            key.startsWith("$RESULT_BOOKMARK_STATE/") ||
            key == RESULT_BOOKMARK_STATE ||
            key.startsWith("$DOWNLOAD_FOLDER/") ||
            key.startsWith("$DOWNLOAD_POSTER/") ||
            key.startsWith("$DOWNLOAD_SIZE/") ||
            key.startsWith("$DOWNLOAD_TOTAL/") ||
            key.startsWith("$DOWNLOAD_OFFSET/") ||
            key.startsWith("$DOWNLOAD_SETTINGS/") ||
            key.contains(LIBRARY_CUSTOM_CATEGORIES) ||
            key.contains(LIBRARY_CATEGORIES_ORDER) ||
            key.contains(LIBRARY_CATEGORY_ASSIGNMENTS) ||
            key.contains(LIBRARY_NEONEXUS_PACKS) ||
            key.contains(LIBRARY_NEONEXUS_COLUMNS) ||
            key.contains(LIBRARY_COLLECTIONS_TAB_NAME)

    internal fun isProgressKey(key: String): Boolean =
        key.startsWith("$HISTORY_FOLDER/") ||
            key.startsWith("$DOWNLOAD_EPUB_LAST_ACCESS/") ||
            key.startsWith("$DOWNLOAD_EPUB_SIZE/") ||
            key.startsWith("$EPUB_CURRENT_ML/") ||
            key.startsWith("$EPUB_CURRENT_POSITION/") ||
            key.startsWith("$EPUB_CURRENT_POSITION_CHAPTER/") ||
            key.startsWith("$EPUB_CURRENT_POSITION_READ_AT/") ||
            key.startsWith("$EPUB_CURRENT_POSITION_SCROLL/") ||
            key.startsWith("$EPUB_CURRENT_POSITION_SCROLL_CHAR/") ||
            key.startsWith("$EPUB_CURRENT_VISUAL_POSITION/") ||
            key.startsWith("$EPUB_BITSET_POSITION/") ||
            key == TOTAL_READING_TIME_MS

    internal fun isSensitiveKey(key: String): Boolean {
        val lower = key.lowercase(Locale.ROOT)
        return lower.contains("tg_bot_token") ||
            lower.contains("telegram_bot_token") ||
            lower.contains("tg_chat_id") ||
            lower.contains("bot_token") ||
            lower.contains("api_key") ||
            lower.contains("secret")
    }

    internal fun isTransientUiSettingKey(key: String): Boolean =
        key == "download_current_tab"

    internal fun shouldIncludeDatastoreKey(key: String, scope: BackupScope): Boolean {
        if (isSensitiveKey(key)) return false
        return when {
            isBookmarkKey(key) -> scope.includeBookmarks
            isProgressKey(key) -> scope.includeProgress
            else -> scope.includeSettings
        }
    }

    internal fun mergeBitSetJsonValues(existingJson: String, incomingJson: String): String? {
        val existingBytes = runCatching { mapper.readValue(existingJson, ByteArray::class.java) }.getOrNull()
        val incomingBytes = runCatching { mapper.readValue(incomingJson, ByteArray::class.java) }.getOrNull()
        return when {
            existingBytes != null && incomingBytes != null -> {
                val merged = BitSet.valueOf(existingBytes).apply {
                    or(BitSet.valueOf(incomingBytes))
                }
                mapper.writeValueAsString(merged.toByteArray())
            }
            existingBytes != null -> existingJson
            incomingBytes != null -> incomingJson
            else -> null
        }
    }

    internal fun decodeJsonString(raw: String?): String? {
        if (raw == null) return null
        val trimmed = raw.trim()
        if (trimmed.startsWith("\"")) {
            return runCatching { mapper.readValue(trimmed, String::class.java) }.getOrNull() ?: raw
        }
        return raw
    }

    internal fun encodeDataStoreString(raw: String): String =
        mapper.writeValueAsString(decodeJsonString(raw) ?: raw)

    private fun decodeJsonInt(raw: String?): Int? =
        raw?.let { runCatching { mapper.readValue(it, Int::class.java) }.getOrNull() }

    private fun decodeJsonLong(raw: String?): Long? =
        raw?.let { runCatching { mapper.readValue(it, Long::class.java) }.getOrNull() }

    private fun decodeJsonResultCached(raw: String?): ResultCached? =
        raw?.let { runCatching { mapper.readValue(it, ResultCached::class.java) }.getOrNull() }

    internal fun isMaxMergeIntKey(key: String): Boolean =
        key.startsWith("$DOWNLOAD_SIZE/") ||
            key.startsWith("$DOWNLOAD_TOTAL/") ||
            key.startsWith("$DOWNLOAD_EPUB_SIZE/")

    internal fun resolveExtensionBackupId(id: String, manifestJson: String): String {
        val trimmed = id.trim()
        if (trimmed.isNotEmpty()) return trimmed
        return runCatching {
            JSONObject(manifestJson).optString("id").trim()
        }.getOrDefault("")
    }

    private fun isMaxMergeLongKey(key: String): Boolean =
        key == TOTAL_READING_TIME_MS ||
            key.startsWith("$DOWNLOAD_EPUB_LAST_ACCESS/") ||
            key.startsWith("$EPUB_CURRENT_POSITION_READ_AT/")

    @Suppress("UNCHECKED_CAST")
    private fun sortMapToBackupVars(
        raw: Map<String, *>,
        keyFilter: (String) -> Boolean,
    ): BackupVars {
        val filtered = raw.filterKeys(keyFilter)
        return BackupVars(
            _Bool = filtered.filterValues { it is Boolean } as Map<String, Boolean>,
            _Int = filtered.filterValues { it is Int } as Map<String, Int>,
            _String = filtered.filterValues { it is String } as Map<String, String>,
            _Float = filtered.filterValues { it is Float } as Map<String, Float>,
            _Long = filtered.filterValues { it is Long } as Map<String, Long>,
            _StringSet = filtered.filterValues { value ->
                value is Set<*> && value.all { it is String }
            } as Map<String, Set<String>?>,
        )
    }

    private fun buildExtensionsSnapshot(context: Context): BackupExtensionsSnapshot? = runCatching {
        val repos = ExtensionRepositoryManager.getRepositories(context)
        val installedList = ExtensionRepositoryManager.getInstalledExtensions(context)
        var totalChars = 0
        val serializedExtensions = buildList {
            for (ext in installedList) {
                val raw = ExtensionRepositoryManager.readRawExtensionFiles(context, ext.id) ?: continue
                val entryChars = raw.manifestJson.length +
                    raw.bundleJs.length +
                    (raw.customJs?.length ?: 0) +
                    (raw.customCss?.length ?: 0)
                if (totalChars + entryChars > MAX_EXTENSIONS_BACKUP_TOTAL_CHARS) continue
                totalChars += entryChars
                add(
                    BackupInstalledExtension(
                        id = ext.id,
                        manifestJson = raw.manifestJson,
                        bundleJs = raw.bundleJs,
                        customJs = raw.customJs,
                        customCss = raw.customCss,
                    )
                )
            }
        }
        val storage = ExtensionJsRuntime.exportAllExtensionStorage(
            context = context,
            extensionIds = installedList.map { it.id },
        )
        val cloudflareEnabled = ExtensionHttpClient.isCloudflareRecoveryEnabled()
        if (repos.isEmpty() && serializedExtensions.isEmpty() && storage.isEmpty() && cloudflareEnabled) {
            return@runCatching null
        }
        BackupExtensionsSnapshot(
            repositories = repos,
            cloudflareRecoveryEnabled = cloudflareEnabled,
            installed = serializedExtensions,
            storage = storage,
        )
    }.getOrNull()

    private fun syncLiveDownloadSizesIntoSnapshot(
        context: Context,
        allData: Map<String, *>,
    ): Map<String, Any?> {
        val merged = LinkedHashMap<String, Any?>(allData)
        val sizeEditor = DataStore.editor(context, false)
        var prefsUpdated = false

        allData.forEach { (key, value) ->
            if (!key.startsWith("$DOWNLOAD_FOLDER/") || value !is String) return@forEach
            val downloadData = runCatching {
                mapper.readValue(value, DownloadFragment.DownloadData::class.java)
            }.getOrNull() ?: return@forEach
            val keyId = key.substringAfter("/")
            val localId = BookDownloader2Helper.generateId(
                downloadData.apiName,
                downloadData.author,
                downloadData.name,
            )
            val idStr = localId.toString()
            val liveStatus = BookState.currentStatusMap[localId]?.response
            val diskCount = liveStatus?.downloadState?.downloadedChapters?.cardinality()?.takeIf { it > 0 }
                ?: runCatching {
                    val files = BookFileHandle(
                        apiName = downloadData.apiName,
                        author = downloadData.author,
                        name = downloadData.name,
                        fileDir = context.filesDir,
                        cacheDir = context.cacheDir,
                    )
                    val epub = files.localEpubFile()
                    if (epub.exists() && epub.length() > 0L) {
                        1
                    } else {
                        files.directoryFile().listFiles()?.count { it.nameWithoutExtension.toIntOrNull() != null } ?: 0
                    }
                }.getOrDefault(0)
            val existingSize = maxOf(
                decodeJsonInt(allData["$DOWNLOAD_SIZE/$idStr"] as? String) ?: 0,
                decodeJsonInt(allData["$DOWNLOAD_SIZE/$keyId"] as? String) ?: 0,
                decodeJsonInt(allData["$DOWNLOAD_EPUB_SIZE/$idStr"] as? String) ?: 0,
                decodeJsonInt(allData["$DOWNLOAD_EPUB_SIZE/$keyId"] as? String) ?: 0,
            )
            val bestSize = maxOf(diskCount, existingSize)
            if (bestSize > 0) {
                val encodedSize = mapper.writeValueAsString(bestSize)
                merged["$DOWNLOAD_SIZE/$idStr"] = encodedSize
                if (bestSize != (decodeJsonInt(allData["$DOWNLOAD_SIZE/$idStr"] as? String) ?: 0)) {
                    sizeEditor.setKeyRaw("$DOWNLOAD_SIZE/$idStr", encodedSize)
                    prefsUpdated = true
                }
            }
            val liveTotal = liveStatus?.chapters ?: 0
            val existingTotal = maxOf(
                decodeJsonInt(allData["$DOWNLOAD_TOTAL/$idStr"] as? String) ?: 0,
                decodeJsonInt(allData["$DOWNLOAD_TOTAL/$keyId"] as? String) ?: 0,
            )
            val bestTotal = maxOf(liveTotal, existingTotal)
            if (bestTotal > 0) {
                merged["$DOWNLOAD_TOTAL/$idStr"] = mapper.writeValueAsString(bestTotal)
            }
        }
        if (prefsUpdated) {
            sizeEditor.commit()
        }
        return merged
    }

    fun buildBackupFile(context: Context, scope: BackupScope = BackupScope()): BackupFile {
        // Ensure Collection files hold the latest live reading progress before snapshotting SharedPreferences.
        if (scope.includeBookmarks || scope.includeProgress) {
            runCatching { NeoNexusPackStore.syncPacksWithLiveProgress(context) }
        }

        val rawData = context.getSharedPrefs().all
        val allData = if (scope.includeBookmarks || scope.includeProgress) {
            runCatching { syncLiveDownloadSizesIntoSnapshot(context, rawData) }.getOrDefault(rawData)
        } else {
            rawData
        }
        val allSettings = context.getDefaultSharedPrefs().all
        val datastoreVars = sortMapToBackupVars(allData) { key ->
            shouldIncludeDatastoreKey(key, scope)
        }
        val settingsVars = if (scope.includeSettings) {
            sortMapToBackupVars(allSettings) { key -> !isSensitiveKey(key) }
        } else {
            BackupVars()
        }

        val scopedTts = if (scope.includeSettings || scope.includeProgress) {
            runCatching { AdvancedTtsStore.exportSnapshot(context) }.getOrNull()?.let { snap ->
                AdvancedTtsSnapshot(
                    novelPrefs = if (scope.includeSettings) snap.novelPrefs else emptyMap(),
                    resumePoints = if (scope.includeProgress) snap.resumePoints else emptyMap(),
                )
            }?.takeIf { it.novelPrefs.isNotEmpty() || it.resumePoints.isNotEmpty() }
        } else {
            null
        }

        val scopedIntelligence = if (scope.includeBookmarks || scope.includeProgress) {
            runCatching { ReaderIntelligenceStore.exportSnapshot(context) }.getOrNull()
                ?.takeIf { it.bookmarks.isNotEmpty() }
        } else {
            null
        }

        val scopedUpdateCenter = if (scope.includeBookmarks) {
            runCatching { UpdateCenterStore.exportSnapshot(context) }.getOrNull()
                ?.takeIf { it.followed.isNotEmpty() || it.entries.isNotEmpty() || it.optOutKeys.isNotEmpty() }
        } else {
            null
        }

        val scopedExtensions = if (scope.includeSettings) {
            buildExtensionsSnapshot(context)
        } else {
            null
        }

        return BackupFile(
            datastore = datastoreVars,
            settings = settingsVars,
            schemaVersion = 4,
            appName = "Novel Intent",
            createdAt = currentTimeMillis(),
            advancedTts = scopedTts,
            readerIntelligence = scopedIntelligence,
            updateCenter = scopedUpdateCenter,
            extensions = scopedExtensions,
        )
    }

    fun summarize(backup: BackupFile): BackupSummary {
        val allDsKeys = buildSet<String> {
            backup.datastore._Bool?.keys?.let(this::addAll)
            backup.datastore._Int?.keys?.let(this::addAll)
            backup.datastore._String?.keys?.let(this::addAll)
            backup.datastore._Float?.keys?.let(this::addAll)
            backup.datastore._Long?.keys?.let(this::addAll)
            backup.datastore._StringSet?.keys?.let(this::addAll)
        }
        val allSettingsCount =
            (backup.settings._Bool?.size ?: 0) +
                (backup.settings._Int?.size ?: 0) +
                (backup.settings._String?.size ?: 0) +
                (backup.settings._Float?.size ?: 0) +
                (backup.settings._Long?.size ?: 0) +
                (backup.settings._StringSet?.size ?: 0) +
                (backup.advancedTts?.novelPrefs?.size ?: 0) +
                (backup.extensions?.repositories?.size ?: 0)

        val bookmarkCount = allDsKeys.count { it.startsWith("$RESULT_BOOKMARK/") }
        val downloadCount = allDsKeys.count { it.startsWith("$DOWNLOAD_FOLDER/") }
        val progressCount = allDsKeys.count { isProgressKey(it) } +
            (backup.advancedTts?.resumePoints?.size ?: 0)
        val customCatKey = "$DOWNLOAD_SETTINGS/$LIBRARY_CUSTOM_CATEGORIES"
        val customCategoryCount = runCatching {
            val json = decodeJsonString(backup.datastore._String?.get(customCatKey))
            LibraryCategoryStoreHelper.deserializeCustomCategories(json).size
        }.getOrDefault(0)

        val packsKey = "$DOWNLOAD_SETTINGS/$LIBRARY_NEONEXUS_PACKS"
        val decodedPacks = runCatching {
            NeoNexusPackEngine.decodeSnapshot(decodeJsonString(backup.datastore._String?.get(packsKey)))
        }.getOrDefault(emptyList())
        val collectionNovelCount = decodedPacks.sumOf { NeoNexusPackEngine.activeNovelCount(it) }
        val extensionCount = backup.extensions?.installed?.size ?: 0
        val extensionRepoCount = backup.extensions?.repositories?.size ?: 0

        return BackupSummary(
            schemaVersion = backup.schemaVersion,
            appName = backup.appName.ifBlank { "QuickNovel / Novel Intent" },
            createdAt = backup.createdAt,
            bookmarkCount = bookmarkCount,
            customCategoryCount = customCategoryCount,
            settingsCount = allSettingsCount,
            progressCount = progressCount,
            collectionPackCount = decodedPacks.size,
            collectionNovelCount = collectionNovelCount,
            downloadCount = downloadCount,
            extensionCount = extensionCount,
            extensionRepoCount = extensionRepoCount,
        )
    }

    private fun readBackupFileFromUri(context: Context, uri: Uri): BackupFile {
        val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0L
            while (true) {
                val read = stream.read(buffer)
                if (read <= 0) break
                total += read
                if (total > MAX_BACKUP_BYTES) {
                    throw IllegalArgumentException("Backup file exceeds 50 MB safety limit.")
                }
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        } ?: throw ErrorLoadingException("Unable to read backup file.")
        return mapper.readValue(bytes, BackupFile::class.java)
    }

    suspend fun inspectBackup(context: Context, uri: Uri): Result<BackupSummary> =
        withContext(Dispatchers.IO) {
            runCatching { summarize(readBackupFileFromUri(context, uri)) }
        }

    private fun <T> putMapFiltered(
        editor: Editor,
        map: Map<String, T>?,
        keyFilter: (String) -> Boolean = { true },
    ) {
        if (map.isNullOrEmpty()) return
        map.forEach { (key, value) ->
            if (!isSensitiveKey(key) && keyFilter(key)) {
                editor.setKeyRaw(key, value)
            }
        }
    }

    suspend fun restoreFromUri(
        context: Context,
        uri: Uri,
        scope: BackupScope = BackupScope(),
        mergeExisting: Boolean = true,
    ): Result<BackupSummary> =
        withContext(Dispatchers.Default) {
            runCatching {
                val restoredValue = readBackupFileFromUri(context, uri)
                restore(
                    context = context,
                    backupFile = restoredValue,
                    restoreSettings = scope.includeSettings,
                    restoreDataStore = scope.includeBookmarks || scope.includeProgress || scope.includeSettings,
                    scope = scope,
                    mergeExisting = mergeExisting,
                    triggerAsyncReload = false,
                )
                if (scope.includeBookmarks || scope.includeProgress) {
                    runCatching {
                        BookState.reloadFromPrefsAndWait(context, clearMissing = !mergeExisting)
                    }
                    runCatching {
                        BookDownloader2.reloadFromPrefsAndWait(clearMissing = !mergeExisting)
                    }
                    runCatching { BookDownloader2.categoriesChanged(Unit) }
                }
                summarize(restoredValue)
            }
        }

    suspend fun writeScopedBackupToCache(
        context: Context,
        scope: BackupScope = BackupScope(),
    ): Result<File> = withContext(Dispatchers.Default) {
        runCatching {
            val date = SimpleDateFormat("yyyy_MM_dd_HH_mm", Locale.US).format(Date(currentTimeMillis()))
            val dir = File(context.cacheDir, "backups").apply { mkdirs() }
            val file = File(dir, "NovelIntent_Backup_${date}.json")
            val backupFile = buildBackupFile(context, scope)
            file.outputStream().use { stream ->
                mapper.writerWithDefaultPrettyPrinter().writeValue(stream, backupFile)
            }
            file
        }
    }

    suspend fun createBackupFile(
        context: Context,
        activity: Activity?,
        scope: BackupScope = BackupScope(),
    ): Result<String> =
        withContext(Dispatchers.Default) {
            runCatching {
                if (!context.checkWrite()) {
                    activity?.requestRW()
                    throw ErrorLoadingException("Storage permission is required to save backups.")
                }
                val date = SimpleDateFormat("yyyy_MM_dd_HH_mm", Locale.US).format(Date(currentTimeMillis()))
                val displayName = "NovelIntent_Backup_${date}.json"
                val backupFile = buildBackupFile(context, scope)

                val file = FileHelper.backup.createFile(context, displayName)
                    ?: throw ErrorLoadingException("Unable to create backup file")
                val stream = file.openOutputStream(append = false)
                    ?: throw ErrorLoadingException("Unable to open backup output stream")

                stream.use { output ->
                    mapper.writerWithDefaultPrettyPrinter().writeValue(output, backupFile)
                }
                file.absolutePath ?: file.uri.toString()
            }
        }

    suspend fun syncToFolder(
        context: Context,
        folderUri: Uri,
        scope: BackupScope = BackupScope(),
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val tree = DocumentFile.fromTreeUri(context, folderUri)
                ?: throw IllegalStateException("Selected sync folder is no longer accessible.")
            require(tree.canWrite()) { "Cannot write to the selected sync folder. Please re-link it." }
            val fileName = "NovelIntent_CloudSync_Latest.json"
            val existing = tree.findFile(fileName)
            val target = existing ?: tree.createFile("application/json", fileName)
                ?: throw IllegalStateException("Unable to create sync file in the selected folder.")
            val backupFile = buildBackupFile(context, scope)
            val stream = context.contentResolver.openOutputStream(target.uri, "wt")
                ?: throw IllegalStateException("Unable to open sync file for writing.")
            stream.use { out ->
                mapper.writerWithDefaultPrettyPrinter().writeValue(out, backupFile)
            }
            target.name ?: fileName
        }
    }

    suspend fun restoreLatestFromFolder(
        context: Context,
        folderUri: Uri,
        scope: BackupScope = BackupScope(),
        mergeExisting: Boolean = true,
    ): Result<BackupSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val tree = DocumentFile.fromTreeUri(context, folderUri)
                ?: throw IllegalStateException("Selected sync folder is no longer accessible.")
            val target = tree.findFile("NovelIntent_CloudSync_Latest.json")
                ?: tree.listFiles()
                    .filter { it.isFile && (it.name?.endsWith(".json", ignoreCase = true) == true) }
                    .maxByOrNull { it.lastModified() }
                ?: throw IllegalStateException("No backup JSON file found in the selected sync folder.")
            restoreFromUri(context, target.uri, scope, mergeExisting).getOrThrow()
        }
    }

    fun restore(
        context: Context,
        backupFile: BackupFile,
        restoreSettings: Boolean,
        restoreDataStore: Boolean,
        scope: BackupScope = BackupScope(
            includeBookmarks = restoreDataStore,
            includeSettings = restoreSettings,
            includeProgress = restoreDataStore,
        ),
        mergeExisting: Boolean = true,
        triggerAsyncReload: Boolean = true,
    ) {
        val prefs = context.getSharedPrefs()
        val customCatKey = "$DOWNLOAD_SETTINGS/$LIBRARY_CUSTOM_CATEGORIES"
        val orderKey = "$DOWNLOAD_SETTINGS/$LIBRARY_CATEGORIES_ORDER"
        val assignmentsKey = "$DOWNLOAD_SETTINGS/$LIBRARY_CATEGORY_ASSIGNMENTS"
        val packsKey = "$DOWNLOAD_SETTINGS/$LIBRARY_NEONEXUS_PACKS"
        val collectionsTabNameKey = "$DOWNLOAD_SETTINGS/$LIBRARY_COLLECTIONS_TAB_NAME"
        val dataStoreJsonStringKeys = setOf(
            customCatKey,
            orderKey,
            assignmentsKey,
            packsKey,
            collectionsTabNameKey,
        )

        val existingCustomCats = if (mergeExisting && scope.includeBookmarks) {
            LibraryCategoryStoreHelper.mergeAndOrderCategories(
                customJson = decodeJsonString(prefs.getString(customCatKey, null)) ?: "[]",
                orderJson = decodeJsonString(prefs.getString(orderKey, null)) ?: "[]",
            )
        } else {
            emptyList()
        }
        val existingAssignments = if (mergeExisting && scope.includeBookmarks) {
            LibraryCategoryStoreHelper.deserializeAssignments(
                decodeJsonString(prefs.getString(assignmentsKey, null)) ?: "{}"
            )
        } else {
            emptyMap()
        }
        val existingBookmarks: Map<String, ResultCached> = if (mergeExisting && scope.includeBookmarks) {
            buildMap<String, ResultCached> {
                prefs.all.forEach { (k, v) ->
                    if (k.startsWith("$RESULT_BOOKMARK/") && v is String) {
                        decodeJsonResultCached(v)?.let { put(k, it) }
                    }
                }
            }
        } else {
            emptyMap()
        }
        val existingPacksJson = decodeJsonString(prefs.getString(packsKey, null))

        // Track book titles whose local chapter progress is strictly ahead of incoming backup
        // so Safe Merge does not regress scroll/sentence offsets back to an older chapter.
        val regressedBookTitles = HashSet<String>()
        if (mergeExisting && scope.includeProgress) {
            val posPrefix = "$EPUB_CURRENT_POSITION/"
            backupFile.datastore._String?.forEach { (key, value) ->
                if (!key.startsWith(posPrefix)) return@forEach
                val bookName = key.removePrefix(posPrefix)
                val existingPos = decodeJsonInt(prefs.getString(key, null)) ?: return@forEach
                val incomingPos = decodeJsonInt(value) ?: return@forEach
                if (existingPos > incomingPos) {
                    regressedBookTitles.add(bookName.lowercase(Locale.ROOT))
                } else if (existingPos == incomingPos) {
                    val readAtKey = "$EPUB_CURRENT_POSITION_READ_AT/$bookName/$existingPos"
                    val existingReadAt = decodeJsonLong(prefs.getString(readAtKey, null)) ?: 0L
                    val incomingReadAt = decodeJsonLong(backupFile.datastore._String[readAtKey]) ?: 0L
                    if (existingReadAt > incomingReadAt) {
                        regressedBookTitles.add(bookName.lowercase(Locale.ROOT))
                    }
                }
            }
        }

        context.apply {
            if (restoreSettings && scope.includeSettings) {
                val defaultPrefs = getDefaultSharedPrefs()
                val settingsEditor = DataStore.editor(this, true)
                if (!mergeExisting) {
                    defaultPrefs.all.keys.forEach { key ->
                        if (!isSensitiveKey(key)) {
                            settingsEditor.editor.remove(key)
                        }
                    }
                }
                putMapFiltered(settingsEditor, backupFile.settings._Bool)
                putMapFiltered(settingsEditor, backupFile.settings._Int) { key -> !isTransientUiSettingKey(key) }
                putMapFiltered(settingsEditor, backupFile.settings._String)
                putMapFiltered(settingsEditor, backupFile.settings._Float)
                putMapFiltered(settingsEditor, backupFile.settings._Long)
                putMapFiltered(settingsEditor, backupFile.settings._StringSet)
                settingsEditor.commit()
            }

            if (restoreDataStore) {
                val filter: (String) -> Boolean = { key -> shouldIncludeDatastoreKey(key, scope) }
                val editor = DataStore.editor(this, false)
                if (!mergeExisting) {
                    prefs.all.keys.forEach { key ->
                        if (!isSensitiveKey(key) && filter(key)) {
                            editor.editor.remove(key)
                        }
                    }
                }

                putMapFiltered(editor, backupFile.datastore._Bool, filter)
                putMapFiltered(editor, backupFile.datastore._Int, filter)
                putMapFiltered(editor, backupFile.datastore._Float, filter)
                putMapFiltered(editor, backupFile.datastore._StringSet, filter)

                backupFile.datastore._Long?.forEach { (key, value) ->
                    if (isSensitiveKey(key) || !filter(key)) return@forEach
                    val finalVal = if (mergeExisting && isMaxMergeLongKey(key)) {
                        val existingLong = (prefs.all[key] as? Long) ?: Long.MIN_VALUE
                        maxOf(existingLong, value)
                    } else {
                        value
                    }
                    editor.setKeyRaw(key, finalVal)
                }

                // Restore DataStore JSON strings with safe cover-preserving, BitSet OR-union,
                // history, progress, and Collection pack merges.
                backupFile.datastore._String?.forEach { (key, value) ->
                    if (isSensitiveKey(key) || !filter(key)) return@forEach

                    if (mergeExisting && scope.includeBookmarks && key.startsWith("$RESULT_BOOKMARK/")) {
                        val existing = existingBookmarks[key]
                        val incoming = decodeJsonResultCached(value)
                        if (existing != null && incoming != null) {
                            val merged = LibraryCategoryStoreHelper.mergeResultCached(existing, incoming)
                            editor.setKeyRaw(key, mapper.writeValueAsString(merged))
                            return@forEach
                        }
                    }

                    if (mergeExisting && scope.includeBookmarks && (key == customCatKey || key == orderKey || key == assignmentsKey || key == packsKey)) {
                        return@forEach
                    }

                    if (mergeExisting && scope.includeProgress) {
                        when {
                            key.startsWith("$EPUB_BITSET_POSITION/") -> {
                                val existingRaw = prefs.getString(key, null)
                                if (existingRaw != null) {
                                    val merged = mergeBitSetJsonValues(existingRaw, value)
                                    if (merged != null) {
                                        editor.setKeyRaw(key, merged)
                                        return@forEach
                                    }
                                }
                            }
                            key.startsWith("$HISTORY_FOLDER/") -> {
                                val existing = decodeJsonResultCached(prefs.getString(key, null))
                                val incoming = decodeJsonResultCached(value)
                                if (existing != null && incoming != null) {
                                    val merged = LibraryCategoryStoreHelper.mergeResultCached(existing, incoming).copy(
                                        cachedTime = maxOf(existing.cachedTime, incoming.cachedTime)
                                    )
                                    editor.setKeyRaw(key, mapper.writeValueAsString(merged))
                                    return@forEach
                                }
                            }
                            isMaxMergeIntKey(key) -> {
                                val existingVal = decodeJsonInt(prefs.getString(key, null))
                                val incomingVal = decodeJsonInt(value)
                                if (existingVal != null && incomingVal != null) {
                                    editor.setKeyRaw(key, mapper.writeValueAsString(maxOf(existingVal, incomingVal)))
                                    return@forEach
                                }
                            }
                            isMaxMergeLongKey(key) -> {
                                val existingVal = decodeJsonLong(prefs.getString(key, null))
                                val incomingVal = decodeJsonLong(value)
                                if (existingVal != null && incomingVal != null) {
                                    editor.setKeyRaw(key, mapper.writeValueAsString(maxOf(existingVal, incomingVal)))
                                    return@forEach
                                }
                            }
                            key.startsWith("$EPUB_CURRENT_POSITION/") || key.startsWith("$EPUB_CURRENT_VISUAL_POSITION/") -> {
                                val existingVal = decodeJsonInt(prefs.getString(key, null))
                                val incomingVal = decodeJsonInt(value)
                                if (existingVal != null && incomingVal != null && existingVal > incomingVal) {
                                    return@forEach
                                }
                            }
                            key.startsWith("$EPUB_CURRENT_POSITION_CHAPTER/") -> {
                                val bookName = key.removePrefix("$EPUB_CURRENT_POSITION_CHAPTER/").lowercase(Locale.ROOT)
                                if (bookName in regressedBookTitles) return@forEach
                            }
                            key.startsWith("$EPUB_CURRENT_POSITION_SCROLL/") -> {
                                val bookName = key.removePrefix("$EPUB_CURRENT_POSITION_SCROLL/").lowercase(Locale.ROOT)
                                if (bookName in regressedBookTitles) return@forEach
                            }
                            key.startsWith("$EPUB_CURRENT_POSITION_SCROLL_CHAR/") -> {
                                val bookName = key.removePrefix("$EPUB_CURRENT_POSITION_SCROLL_CHAR/").lowercase(Locale.ROOT)
                                if (bookName in regressedBookTitles) return@forEach
                            }
                        }
                    }

                    val normalizedValue = if (key in dataStoreJsonStringKeys) {
                        encodeDataStoreString(value)
                    } else {
                        value
                    }
                    editor.setKeyRaw(key, normalizedValue)
                }

                if (mergeExisting && scope.includeBookmarks) {
                    val incomingCustomCats = LibraryCategoryStoreHelper.deserializeCustomCategories(
                        decodeJsonString(backupFile.datastore._String?.get(customCatKey))
                    )
                    val (mergedCats, catIdRemap) = mergeCustomCategoriesWithRemap(existingCustomCats, incomingCustomCats)
                    val incomingAssignments = LibraryCategoryStoreHelper.deserializeAssignments(
                        decodeJsonString(backupFile.datastore._String?.get(assignmentsKey))
                    )
                    val mergedAssignments = linkedMapOf<Int, MutableSet<Int>>()
                    existingAssignments.forEach { (catId, ids) ->
                        mergedAssignments.getOrPut(catId) { mutableSetOf() }.addAll(ids)
                    }
                    incomingAssignments.forEach { (catId, ids) ->
                        val resolvedCatId = catIdRemap[catId] ?: catId
                        mergedAssignments.getOrPut(resolvedCatId) { mutableSetOf() }.addAll(ids)
                    }

                    val hasCustomCatsOrOrder =
                        incomingCustomCats.isNotEmpty() ||
                            existingCustomCats.any { !it.isSystem } ||
                            !backupFile.datastore._String?.get(orderKey).isNullOrBlank() ||
                            !prefs.getString(orderKey, null).isNullOrBlank()
                    if (hasCustomCatsOrOrder) {
                        editor.setKeyRaw(
                            customCatKey,
                            mapper.writeValueAsString(LibraryCategoryStoreHelper.serializeCustomCategories(mergedCats)),
                        )
                        editor.setKeyRaw(
                            orderKey,
                            mapper.writeValueAsString(LibraryCategoryStoreHelper.serializeOrder(mergedCats)),
                        )
                    }
                    if (mergedAssignments.isNotEmpty()) {
                        editor.setKeyRaw(
                            assignmentsKey,
                            mapper.writeValueAsString(LibraryCategoryStoreHelper.serializeAssignments(mergedAssignments)),
                        )
                    }

                    val existingPacks = NeoNexusPackEngine.decodeSnapshot(existingPacksJson)
                    val incomingPacks = NeoNexusPackEngine.decodeSnapshot(
                        decodeJsonString(backupFile.datastore._String?.get(packsKey))
                    )
                    if (existingPacks.isNotEmpty() || incomingPacks.isNotEmpty()) {
                        val mergedPacks = NeoNexusPackEngine.mergePackSnapshots(existingPacks, incomingPacks)
                        editor.setKeyRaw(
                            packsKey,
                            mapper.writeValueAsString(NeoNexusPackEngine.encodeSnapshot(mergedPacks)),
                        )
                    }
                }
                editor.commit()

                // Hydrate reading progress stored inside Collection packs into DataStore keys if missing/lower.
                val incomingPacksRaw = decodeJsonString(backupFile.datastore._String?.get(packsKey))
                if (scope.includeProgress && !incomingPacksRaw.isNullOrBlank()) {
                    val incomingPacks = NeoNexusPackEngine.decodeSnapshot(incomingPacksRaw)
                    for (pack in incomingPacks) {
                        for (entry in pack.novels) {
                            val canonicalId = NeoNexusPackEngine.canonicalNovelId(entry)
                            CategoryPackHelper.restoreReadingProgress(this, canonicalId, entry, sync = true)
                        }
                    }
                }

                // Sync Collection packs against all restored/live DataStore reading progress so cards display accurately.
                if (scope.includeBookmarks || scope.includeProgress) {
                    runCatching { NeoNexusPackStore.syncPacksWithLiveProgress(this) }
                }
            }

            if (scope.includeSettings || scope.includeProgress) {
                backupFile.advancedTts?.let { ttsSnap ->
                    runCatching {
                        AdvancedTtsStore.importSnapshot(
                            context = this,
                            incoming = ttsSnap,
                            mergeExisting = mergeExisting,
                            includePrefs = restoreSettings && scope.includeSettings,
                            includeResumePoints = restoreDataStore && scope.includeProgress,
                        )
                    }
                }
            }

            if (scope.includeBookmarks || scope.includeProgress) {
                backupFile.readerIntelligence?.let { intelSnap ->
                    runCatching { ReaderIntelligenceStore.importSnapshot(this, intelSnap, mergeExisting) }
                }
            }

            if (scope.includeBookmarks) {
                backupFile.updateCenter?.let { updateSnap ->
                    runCatching { UpdateCenterStore.importSnapshot(this, updateSnap, mergeExisting) }
                }
            }

            if (restoreSettings && scope.includeSettings) {
                backupFile.extensions?.let { extSnap ->
                    runCatching {
                        if (!mergeExisting) {
                            ExtensionRepositoryManager.clearInstalledExtensions(this)
                            ExtensionRepositoryManager.replaceRepositories(this, extSnap.repositories, sync = true)
                        } else {
                            ExtensionRepositoryManager.mergeRepositories(this, extSnap.repositories, sync = true)
                        }
                        extSnap.cloudflareRecoveryEnabled?.let { enabled ->
                            ExtensionHttpClient.setCloudflareRecoveryEnabled(
                                enabled = enabled,
                                context = this,
                                sync = true,
                            )
                        }
                        extSnap.installed.forEach { ext ->
                            val resolvedId = resolveExtensionBackupId(ext.id, ext.manifestJson)
                            ExtensionRepositoryManager.restoreInstalledExtension(
                                context = this,
                                id = resolvedId,
                                manifestJson = ext.manifestJson,
                                bundleJs = ext.bundleJs,
                                customJs = ext.customJs,
                                customCss = ext.customCss,
                            )
                        }
                        extSnap.storage.forEach { (extId, entries) ->
                            ExtensionJsRuntime.importExtensionStorage(
                                context = this,
                                extensionId = extId,
                                entries = entries,
                                mergeExisting = mergeExisting,
                                sync = true,
                            )
                        }
                        ExtensionProviderRegistry.notifyChanged()
                        // Explicitly activate restored LNReader providers and their languages synchronously
                        // so they appear in Search & Providers even if extension_provider_names_seen was already populated.
                        val installedProviders = getInstalledExtensionProviderInfo(this)
                        if (installedProviders.isNotEmpty()) {
                            val defaultPrefs = getDefaultSharedPrefs()
                            val providerKey = getString(R.string.search_providers_list_key)
                            val languageKey = getString(R.string.provider_lang_key)
                            val activeProviders = defaultPrefs.getStringSet(providerKey, null)?.toHashSet()
                                ?: Apis.apis.map { it.name }.toHashSet()
                            val activeLangs = defaultPrefs.getStringSet(languageKey, null)?.toHashSet()
                                ?: hashSetOf("en")
                            val seenProviders = defaultPrefs.getStringSet(EXTENSION_SEEN_KEY, null)?.toHashSet()
                                ?: hashSetOf<String>()
                            installedProviders.forEach { info ->
                                activeProviders.add(info.name)
                                activeLangs.add(info.lang)
                                seenProviders.add(info.name)
                            }
                            defaultPrefs.edit()
                                .putStringSet(providerKey, activeProviders)
                                .putStringSet(languageKey, activeLangs)
                                .putStringSet(EXTENSION_SEEN_KEY, seenProviders)
                                .commit()
                        }
                    }
                }
                runCatching {
                    APIRepository.providersActive = getApiSettings()
                }
            }

            if (triggerAsyncReload && (scope.includeBookmarks || scope.includeProgress)) {
                runCatching {
                    BookState.reloadFromPrefs(this, clearMissing = !mergeExisting)
                }
                runCatching {
                    BookDownloader2.reloadFromPrefs(clearMissing = !mergeExisting)
                }
                runCatching { BookDownloader2.categoriesChanged(Unit) }
            }
        }
    }

    private fun mergeCustomCategoriesWithRemap(
        existing: List<LibraryCategory>,
        incoming: List<LibraryCategory>,
    ): Pair<List<LibraryCategory>, Map<Int, Int>> {
        var result = existing.ifEmpty {
            LibraryCategoryStoreHelper.mergeAndOrderCategories(null, null)
        }
        val idRemap = HashMap<Int, Int>()
        for (cat in incoming) {
            if (cat.isSystem) {
                idRemap[cat.id] = cat.id
                continue
            }
            val existingByName = result.firstOrNull { !it.isSystem && it.name.equals(cat.name, ignoreCase = true) }
            if (existingByName != null) {
                idRemap[cat.id] = existingByName.id
                continue
            }
            val idCollides = result.any { it.id == cat.id }
            val assignedId = if (!idCollides && cat.id >= LibraryCategoryDefaults.CUSTOM_CATEGORY_START_ID) {
                cat.id
            } else {
                ((result.maxOfOrNull { it.id } ?: (LibraryCategoryDefaults.CUSTOM_CATEGORY_START_ID - 1)) + 1)
                    .coerceAtLeast(LibraryCategoryDefaults.CUSTOM_CATEGORY_START_ID)
            }
            idRemap[cat.id] = assignedId
            result = result + cat.copy(id = assignedId, isSystem = false, readType = null)
        }
        return result to idRemap
    }
}