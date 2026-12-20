package com.lagradost.quicknovel.ui.download

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty
import com.lagradost.quicknovel.DOWNLOAD_SETTINGS
import com.lagradost.quicknovel.DataStore.getKey
import com.lagradost.quicknovel.DataStore.mapper
import com.lagradost.quicknovel.DataStore.setKey
import com.lagradost.quicknovel.LIBRARY_CATEGORIES_ORDER
import com.lagradost.quicknovel.LIBRARY_CATEGORY_ASSIGNMENTS
import com.lagradost.quicknovel.LIBRARY_CUSTOM_CATEGORIES
import com.lagradost.quicknovel.RESULT_BOOKMARK
import com.lagradost.quicknovel.RESULT_BOOKMARK_STATE
import com.lagradost.quicknovel.ui.ReadType
import com.lagradost.quicknovel.ui.common.ImmutableSearchResponse
import com.lagradost.quicknovel.util.ResultCached
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Portable JSON format for sharing/backing up an individual Novel Intent library category
 * (e.g. a "Tomorrow" folder containing 120 novels with full metadata and cover URLs).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
data class CategoryPackNovel(
    @JsonProperty("id") val id: Int = 0,
    @JsonProperty("source") val source: String = "",
    @JsonProperty("name") val name: String = "",
    @JsonProperty("apiName") val apiName: String = "",
    @JsonProperty("author") val author: String? = null,
    @JsonProperty("poster") val poster: String? = null,
    @JsonProperty("tags") val tags: List<String>? = null,
    @JsonProperty("rating") val rating: Int? = null,
    @JsonProperty("totalChapters") val totalChapters: Int = 0,
    @JsonProperty("cachedTime") val cachedTime: Long = 0L,
    @JsonProperty("synopsis") val synopsis: String? = null,
    @JsonProperty("posterHeaders") val posterHeaders: Map<String, String>? = null,
    @JsonProperty("contentWarnings") val contentWarnings: List<String>? = null,
    @JsonProperty("genre") val genre: List<String>? = null,
    @JsonProperty("readType") val readType: Int = ReadType.NONE.prefValue,
)

@JsonIgnoreProperties(ignoreUnknown = true)
data class CategoryPack(
    @JsonProperty("app") val app: String = "Novel Intent",
    @JsonProperty("schemaVersion") val schemaVersion: Int = 1,
    @JsonProperty("categoryName") val categoryName: String = "",
    @JsonProperty("exportedAt") val exportedAt: Long = System.currentTimeMillis(),
    @JsonProperty("novels") val novels: List<CategoryPackNovel> = emptyList(),
)

data class CategoryImportResult(
    val categoryName: String,
    val categoryId: Int,
    val importedCount: Int,
    val mergedExistingCount: Int,
    val createdCategory: Boolean,
)

object CategoryPackHelper {
    const val MAX_IMPORT_BYTES = 15L * 1024L * 1024L

    fun sanitizeFileName(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("""[^a-zA-Z0-9._-]+"""), "_")
            .trim('_')
            .take(48)
        return cleaned.ifBlank { "category" }
    }

    fun buildPack(
        categoryName: String,
        items: List<ImmutableSearchResponse>,
        readTypeLookup: (Int) -> Int,
    ): CategoryPack {
        val entries = items.mapNotNull { item ->
            val id = item.id ?: return@mapNotNull null
            val cached = item.toResultCached(id)
            CategoryPackNovel(
                id = cached.id,
                source = cached.source,
                name = cached.name,
                apiName = cached.apiName,
                author = cached.author,
                poster = cached.poster,
                tags = cached.tags,
                rating = cached.rating,
                totalChapters = cached.totalChapters,
                cachedTime = cached.cachedTime,
                synopsis = cached.synopsis,
                posterHeaders = cached.posterHeaders,
                contentWarnings = cached.contentWarnings,
                genre = cached.genre,
                readType = readTypeLookup(id),
            )
        }
        return CategoryPack(
            app = "Novel Intent",
            schemaVersion = 1,
            categoryName = categoryName.trim().ifBlank { "Imported Category" },
            exportedAt = System.currentTimeMillis(),
            novels = entries,
        )
    }

    fun encodePack(pack: CategoryPack): String = mapper.writerWithDefaultPrettyPrinter().writeValueAsString(pack)

    fun decodePack(rawJson: String): CategoryPack {
        require(rawJson.isNotBlank()) { "Category file is empty." }
        val pack: CategoryPack = mapper.readValue(rawJson, CategoryPack::class.java)
        require(pack.categoryName.isNotBlank()) { "Category file is missing a category name." }
        return pack.copy(
            categoryName = pack.categoryName.trim().take(36),
            novels = pack.novels.filter { it.source.isNotBlank() && it.name.isNotBlank() && it.apiName.isNotBlank() },
        )
    }

    suspend fun writeShareablePackFile(
        context: Context,
        pack: CategoryPack,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "category_exports").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyy_MM_dd_HH_mm", Locale.US).format(Date())
            val safeName = sanitizeFileName(pack.categoryName)
            val file = File(dir, "NovelIntent_${safeName}_${stamp}.json")
            file.writeText(encodePack(pack), Charsets.UTF_8)
            file
        }
    }

    fun sharePackFile(context: Context, file: File, categoryName: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.provider",
            file,
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Novel Intent category: $categoryName")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Share '$categoryName' category")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    suspend fun writePackToUri(
        context: Context,
        uri: Uri,
        pack: CategoryPack,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = encodePack(pack)
            val out = context.contentResolver.openOutputStream(uri)
                ?: throw IllegalStateException("Could not open destination file for writing.")
            out.use { it.write(encoded.toByteArray(Charsets.UTF_8)) }
        }
    }

    /**
     * Imports a portable CategoryPack into the user's library, safely preserving
     * existing covers, metadata, reading progress, and default status assignments.
     */
    suspend fun importPackFromUri(
        context: Context,
        uri: Uri,
    ): Result<CategoryImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0L
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_IMPORT_BYTES) {
                        throw IllegalArgumentException("Category file exceeds 15 MB safety limit.")
                    }
                    out.write(buffer, 0, read)
                }
                out.toString("UTF-8")
            } ?: throw IllegalStateException("Could not read the selected category file.")

            val pack = decodePack(bytes)

            val currentCategories = LibraryCategoryStoreHelper.mergeAndOrderCategories(
                customJson = context.getKey<String>(DOWNLOAD_SETTINGS, LIBRARY_CUSTOM_CATEGORIES, "[]"),
                orderJson = context.getKey<String>(DOWNLOAD_SETTINGS, LIBRARY_CATEGORIES_ORDER, "[]"),
            )
            var assignments = LibraryCategoryStoreHelper.deserializeAssignments(
                context.getKey<String>(DOWNLOAD_SETTINGS, LIBRARY_CATEGORY_ASSIGNMENTS, "{}")
            )

            val existingCategory = currentCategories.firstOrNull {
                !it.isSystem && it.name.equals(pack.categoryName, ignoreCase = true)
            }
            val updatedCategories: List<LibraryCategory>
            val targetCategoryId: Int
            val createdCategory: Boolean

            if (existingCategory != null) {
                updatedCategories = currentCategories
                targetCategoryId = existingCategory.id
                createdCategory = false
            } else {
                val added = LibraryCategoryStoreHelper.addCategory(currentCategories, pack.categoryName)
                val newCat = added.lastOrNull { !it.isSystem && it.name.equals(pack.categoryName, ignoreCase = true) }
                    ?: throw IllegalStateException(
                        "Maximum of ${LibraryCategoryDefaults.MAX_CUSTOM_CATEGORIES} custom categories reached."
                    )
                updatedCategories = added
                targetCategoryId = newCat.id
                createdCategory = true
            }

            var importedCount = 0
            var mergedCount = 0
            val assignedIds = mutableListOf<Int>()

            for (entry in pack.novels) {
                val canonicalId = if (entry.id != 0) {
                    entry.id
                } else {
                    "${entry.apiName}|${entry.source}".hashCode()
                }
                val existing = context.getKey<ResultCached>(RESULT_BOOKMARK, canonicalId.toString())
                val incoming = ResultCached(
                    source = entry.source,
                    name = entry.name,
                    apiName = entry.apiName,
                    id = canonicalId,
                    author = entry.author,
                    poster = entry.poster,
                    tags = entry.tags,
                    rating = entry.rating,
                    totalChapters = entry.totalChapters.coerceAtLeast(1),
                    cachedTime = if (entry.cachedTime > 0L) entry.cachedTime else System.currentTimeMillis(),
                    synopsis = entry.synopsis,
                    posterHeaders = entry.posterHeaders,
                    contentWarnings = entry.contentWarnings,
                    genre = entry.genre,
                    slopStatus = null,
                )
                val merged = LibraryCategoryStoreHelper.mergeResultCached(existing, incoming)
                context.setKey(RESULT_BOOKMARK, canonicalId.toString(), merged)

                val currentState = context.getKey<Int>(RESULT_BOOKMARK_STATE, canonicalId.toString())
                if (currentState == null && entry.readType != ReadType.NONE.prefValue) {
                    context.setKey(RESULT_BOOKMARK_STATE, canonicalId.toString(), entry.readType)
                }

                if (existing != null) mergedCount++ else importedCount++
                assignedIds.add(canonicalId)
            }

            assignments = LibraryCategoryStoreHelper.setNovelCategoryMembership(
                assignments = assignments,
                novelIds = assignedIds,
                categoryId = targetCategoryId,
                assigned = true,
            )

            context.setKey(
                DOWNLOAD_SETTINGS,
                LIBRARY_CUSTOM_CATEGORIES,
                LibraryCategoryStoreHelper.serializeCustomCategories(updatedCategories),
            )
            context.setKey(
                DOWNLOAD_SETTINGS,
                LIBRARY_CATEGORIES_ORDER,
                LibraryCategoryStoreHelper.serializeOrder(updatedCategories),
            )
            context.setKey(
                DOWNLOAD_SETTINGS,
                LIBRARY_CATEGORY_ASSIGNMENTS,
                LibraryCategoryStoreHelper.serializeAssignments(assignments),
            )
            com.lagradost.quicknovel.BookDownloader2.categoriesChanged(Unit)

            CategoryImportResult(
                categoryName = pack.categoryName,
                categoryId = targetCategoryId,
                importedCount = importedCount,
                mergedExistingCount = mergedCount,
                createdCategory = createdCategory,
            )
        }
    }
}
