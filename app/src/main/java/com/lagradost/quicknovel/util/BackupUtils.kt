package com.lagradost.quicknovel.util

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty
import com.lagradost.quicknovel.BookDownloader2Helper.checkWrite
import com.lagradost.quicknovel.BookDownloader2Helper.requestRW
import com.lagradost.quicknovel.DOWNLOAD_SETTINGS
import com.lagradost.quicknovel.DataStore
import com.lagradost.quicknovel.DataStore.getDefaultSharedPrefs
import com.lagradost.quicknovel.DataStore.getSharedPrefs
import com.lagradost.quicknovel.DataStore.mapper
import com.lagradost.quicknovel.EPUB_BITSET_POSITION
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
import com.lagradost.quicknovel.LIBRARY_CUSTOM_CATEGORIES
import com.lagradost.quicknovel.RESULT_BOOKMARK
import com.lagradost.quicknovel.RESULT_BOOKMARK_STATE
import com.lagradost.quicknovel.TOTAL_READING_TIME_MS
import com.lagradost.quicknovel.ui.download.LibraryCategory
import com.lagradost.quicknovel.ui.download.LibraryCategoryStoreHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.lang.System.currentTimeMillis
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object BackupUtils {
    private const val MAX_BACKUP_BYTES = 50L * 1024L * 1024L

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
        @JsonProperty("schemaVersion") val schemaVersion: Int = 1,
        @JsonProperty("appName") val appName: String = "Novel Intent",
        @JsonProperty("createdAt") val createdAt: Long = 0L,
    )

    private fun isBookmarkKey(key: String): Boolean =
        key.startsWith(RESULT_BOOKMARK) ||
            key.startsWith(RESULT_BOOKMARK_STATE) ||
            key.startsWith(DOWNLOAD_SETTINGS) ||
            key.contains(LIBRARY_CUSTOM_CATEGORIES) ||
            key.contains(LIBRARY_CATEGORIES_ORDER) ||
            key.contains(LIBRARY_CATEGORY_ASSIGNMENTS)

    private fun isProgressKey(key: String): Boolean =
        key.startsWith(HISTORY_FOLDER) ||
            key.startsWith(EPUB_CURRENT_POSITION) ||
            key.startsWith(EPUB_CURRENT_POSITION_CHAPTER) ||
            key.startsWith(EPUB_CURRENT_POSITION_READ_AT) ||
            key.startsWith(EPUB_CURRENT_POSITION_SCROLL) ||
            key.startsWith(EPUB_CURRENT_POSITION_SCROLL_CHAR) ||
            key.startsWith(EPUB_CURRENT_VISUAL_POSITION) ||
            key.startsWith(EPUB_BITSET_POSITION) ||
            key == TOTAL_READING_TIME_MS

    private fun isSensitiveKey(key: String): Boolean {
        val lower = key.lowercase(Locale.ROOT)
        return lower.contains("tg_bot_token") ||
            lower.contains("telegram_bot_token") ||
            lower.contains("tg_chat_id") ||
            lower.contains("bot_token") ||
            lower.contains("api_key") ||
            lower.contains("secret")
    }

    private fun shouldIncludeDatastoreKey(key: String, scope: BackupScope): Boolean {
        if (isSensitiveKey(key)) return false
        return when {
            isBookmarkKey(key) -> scope.includeBookmarks
            isProgressKey(key) -> scope.includeProgress
            else -> scope.includeSettings
        }
    }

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

    fun buildBackupFile(context: Context, scope: BackupScope = BackupScope()): BackupFile {
        val allData = context.getSharedPrefs().all
        val allSettings = context.getDefaultSharedPrefs().all
        val datastoreVars = sortMapToBackupVars(allData) { key ->
            shouldIncludeDatastoreKey(key, scope)
        }
        val settingsVars = if (scope.includeSettings) {
            sortMapToBackupVars(allSettings) { key -> !isSensitiveKey(key) }
        } else {
            BackupVars()
        }
        return BackupFile(
            datastore = datastoreVars,
            settings = settingsVars,
            schemaVersion = 2,
            appName = "Novel Intent",
            createdAt = currentTimeMillis(),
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
                (backup.settings._StringSet?.size ?: 0)

        val bookmarkCount = allDsKeys.count { it.startsWith("$RESULT_BOOKMARK/") }
        val progressCount = allDsKeys.count { isProgressKey(it) }
        val customCatKey = "$DOWNLOAD_SETTINGS/$LIBRARY_CUSTOM_CATEGORIES"
        val customCategoryCount = runCatching {
            val json = backup.datastore._String?.get(customCatKey)
            LibraryCategoryStoreHelper.deserializeCustomCategories(json).size
        }.getOrDefault(0)

        return BackupSummary(
            schemaVersion = backup.schemaVersion,
            appName = backup.appName.ifBlank { "QuickNovel / Novel Intent" },
            createdAt = backup.createdAt,
            bookmarkCount = bookmarkCount,
            customCategoryCount = customCategoryCount,
            settingsCount = allSettingsCount,
            progressCount = progressCount,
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

    private fun <T> Context.restoreMapFiltered(
        map: Map<String, T>?,
        isEditingAppSettings: Boolean = false,
        keyFilter: (String) -> Boolean = { true },
    ) {
        if (map.isNullOrEmpty()) return
        val editor = DataStore.editor(this, isEditingAppSettings)
        map.forEach { (key, value) ->
            if (!isSensitiveKey(key) && keyFilter(key)) {
                editor.setKeyRaw(key, value)
            }
        }
        editor.apply()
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
                )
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
    ) {
        val prefs = context.getSharedPrefs()
        val customCatKey = "$DOWNLOAD_SETTINGS/$LIBRARY_CUSTOM_CATEGORIES"
        val orderKey = "$DOWNLOAD_SETTINGS/$LIBRARY_CATEGORIES_ORDER"
        val assignmentsKey = "$DOWNLOAD_SETTINGS/$LIBRARY_CATEGORY_ASSIGNMENTS"

        val existingCustomCats = if (mergeExisting && scope.includeBookmarks) {
            LibraryCategoryStoreHelper.mergeAndOrderCategories(
                customJson = prefs.getString(customCatKey, "[]"),
                orderJson = prefs.getString(orderKey, "[]"),
            )
        } else {
            emptyList()
        }
        val existingAssignments = if (mergeExisting && scope.includeBookmarks) {
            LibraryCategoryStoreHelper.deserializeAssignments(prefs.getString(assignmentsKey, "{}"))
        } else {
            emptyMap()
        }
        val existingBookmarks: Map<String, ResultCached> = if (mergeExisting && scope.includeBookmarks) {
            buildMap<String, ResultCached> {
                prefs.all.forEach { (k, v) ->
                    if (k.startsWith("$RESULT_BOOKMARK/") && v is String) {
                        runCatching { mapper.readValue(v, ResultCached::class.java) }.getOrNull()?.let { put(k, it) }
                    }
                }
            }
        } else {
            emptyMap()
        }

        context.apply {
            if (restoreSettings && scope.includeSettings) {
                restoreMapFiltered(backupFile.settings._Bool, true)
                restoreMapFiltered(backupFile.settings._Int, true)
                restoreMapFiltered(backupFile.settings._String, true)
                restoreMapFiltered(backupFile.settings._Float, true)
                restoreMapFiltered(backupFile.settings._Long, true)
                restoreMapFiltered(backupFile.settings._StringSet, true)
            }

            if (restoreDataStore) {
                val filter: (String) -> Boolean = { key -> shouldIncludeDatastoreKey(key, scope) }
                restoreMapFiltered(backupFile.datastore._Bool, false, filter)
                restoreMapFiltered(backupFile.datastore._Int, false, filter)
                restoreMapFiltered(backupFile.datastore._Float, false, filter)
                restoreMapFiltered(backupFile.datastore._Long, false, filter)
                restoreMapFiltered(backupFile.datastore._StringSet, false, filter)

                // Restore strings with cover-preserving bookmark merge & custom category merge.
                val editor = DataStore.editor(this, false)
                backupFile.datastore._String?.forEach { (key, value) ->
                    if (isSensitiveKey(key) || !filter(key)) return@forEach
                    if (mergeExisting && scope.includeBookmarks && key.startsWith("$RESULT_BOOKMARK/")) {
                        val existing = existingBookmarks[key]
                        val incoming = runCatching { mapper.readValue(value, ResultCached::class.java) }.getOrNull()
                        if (existing != null && incoming != null) {
                            val merged = LibraryCategoryStoreHelper.mergeResultCached(existing, incoming)
                            editor.setKeyRaw(key, mapper.writeValueAsString(merged))
                            return@forEach
                        }
                    }
                    if (mergeExisting && scope.includeBookmarks && (key == customCatKey || key == orderKey || key == assignmentsKey)) {
                        return@forEach
                    }
                    editor.setKeyRaw(key, value)
                }

                if (mergeExisting && scope.includeBookmarks) {
                    val incomingCustomCats = LibraryCategoryStoreHelper.deserializeCustomCategories(
                        backupFile.datastore._String?.get(customCatKey)
                    )
                    val mergedCats = mergeCustomCategories(existingCustomCats, incomingCustomCats)
                    val incomingAssignments = LibraryCategoryStoreHelper.deserializeAssignments(
                        backupFile.datastore._String?.get(assignmentsKey)
                    )
                    val mergedAssignments = linkedMapOf<Int, MutableSet<Int>>()
                    existingAssignments.forEach { (catId, ids) ->
                        mergedAssignments.getOrPut(catId) { mutableSetOf() }.addAll(ids)
                    }
                    incomingAssignments.forEach { (catId, ids) ->
                        mergedAssignments.getOrPut(catId) { mutableSetOf() }.addAll(ids)
                    }

                    if (incomingCustomCats.isNotEmpty() || existingCustomCats.any { !it.isSystem }) {
                        editor.setKeyRaw(customCatKey, LibraryCategoryStoreHelper.serializeCustomCategories(mergedCats))
                        editor.setKeyRaw(orderKey, LibraryCategoryStoreHelper.serializeOrder(mergedCats))
                    }
                    if (mergedAssignments.isNotEmpty()) {
                        editor.setKeyRaw(assignmentsKey, LibraryCategoryStoreHelper.serializeAssignments(mergedAssignments))
                    }
                }
                editor.apply()
                if (scope.includeBookmarks) {
                    com.lagradost.quicknovel.BookDownloader2.categoriesChanged(Unit)
                }
            }
        }
    }

    private fun mergeCustomCategories(
        existing: List<LibraryCategory>,
        incoming: List<LibraryCategory>,
    ): List<LibraryCategory> {
        var result = existing.ifEmpty {
            LibraryCategoryStoreHelper.mergeAndOrderCategories(null, null)
        }
        for (cat in incoming) {
            if (cat.isSystem) continue
            val alreadyById = result.any { !it.isSystem && it.id == cat.id }
            val alreadyByName = result.any { !it.isSystem && it.name.equals(cat.name, ignoreCase = true) }
            if (!alreadyById && !alreadyByName) {
                result = result + cat
            }
        }
        return result
    }
}