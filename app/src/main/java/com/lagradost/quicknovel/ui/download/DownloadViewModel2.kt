package com.lagradost.quicknovel.ui.download

import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lagradost.cloudstream4.AppSettings
import com.lagradost.cloudstream4.state.ActionHandler
import com.lagradost.cloudstream4.state.DebounceQuery
import com.lagradost.cloudstream4.state.DefaultStateContainer
import com.lagradost.cloudstream4.state.StateContainer
import com.lagradost.quicknovel.BaseApplication
import com.lagradost.quicknovel.BaseApplication.Companion.getKey
import com.lagradost.quicknovel.BaseApplication.Companion.getKeys
import com.lagradost.quicknovel.BaseApplication.Companion.removeKey
import com.lagradost.quicknovel.BaseApplication.Companion.setKey
import com.lagradost.quicknovel.BookDownloader2
import com.lagradost.quicknovel.CommonActivity.showToast
import com.lagradost.quicknovel.BookDownloader2Helper.IMPORT_SOURCE_PDF
import com.lagradost.quicknovel.DOWNLOAD_SETTINGS
import com.lagradost.quicknovel.LIBRARY_CATEGORIES_ORDER
import com.lagradost.quicknovel.LIBRARY_CATEGORY_ASSIGNMENTS
import com.lagradost.quicknovel.LIBRARY_CUSTOM_CATEGORIES
import com.lagradost.quicknovel.RESULT_BOOKMARK
import com.lagradost.quicknovel.RESULT_BOOKMARK_STATE
import com.lagradost.quicknovel.downloader.BookAction
import com.lagradost.quicknovel.downloader.BookDownloadListPayload
import com.lagradost.quicknovel.downloader.BookDownloadPackage
import com.lagradost.quicknovel.downloader.BookDownloadPayload
import com.lagradost.quicknovel.downloader.BookDownloadStatus
import com.lagradost.quicknovel.downloader.BookDownloader
import com.lagradost.quicknovel.downloader.BookNotifications
import com.lagradost.quicknovel.downloader.BookReader
import com.lagradost.quicknovel.downloader.BookRefreshListPayload
import com.lagradost.quicknovel.downloader.BookState
import com.lagradost.quicknovel.downloader.BookState.setupMutex
import com.lagradost.quicknovel.downloader.BookStateChanged
import com.lagradost.quicknovel.ui.ReadType
import com.lagradost.quicknovel.ui.common.ImmutableSearchList
import com.lagradost.quicknovel.ui.common.ImmutableSearchResponse
import com.lagradost.quicknovel.ui.common.SearchResponseAction
import com.lagradost.quicknovel.ui.common.SearchResponseOperation
import com.lagradost.quicknovel.ui.common.SortingMethodType
import com.lagradost.quicknovel.ui.result.ResultViewModel2
import com.lagradost.quicknovel.util.BulkMigrationEntry
import com.lagradost.quicknovel.util.BulkMigrationSource
import com.lagradost.quicknovel.util.BulkMigrationStatus
import com.lagradost.quicknovel.util.ProviderMigrationHelper
import com.lagradost.quicknovel.util.ResultCached
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.PersistentMap
import kotlinx.collections.immutable.PersistentSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.collections.immutable.toPersistentMap
import kotlinx.collections.immutable.toPersistentSet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

const val LAST_ACCES_SORT = 7
const val REVERSE_LAST_ACCES_SORT = 8
const val CHAPTER_SORT = 11
const val REVERSE_CHAPTER_SORT = 12

@Immutable
data class DownloadPageState(
    val query: String = "",
    val categories: PersistentList<LibraryCategory> = LibraryCategoryDefaults.allSystemCategories.toPersistentList(),
    val categoryAssignments: PersistentMap<Int, PersistentSet<Int>> = persistentMapOf(),
    val pages: PersistentList<ImmutableSearchList> = persistentListOf(),
    val downloadSortingMethod: SortingMethodType = SortingMethodType.Default,
    val bookmarkSortingMethod: SortingMethodType = SortingMethodType.Default,
    val quickFilter: LibraryQuickFilter = LibraryQuickFilter.All,
    val sourceFilter: String? = null,
    val availableSources: PersistentList<String> = persistentListOf(),
    val selectionMode: Boolean = false,
    val selectedIds: PersistentSet<Int> = persistentSetOf(),
    val activePage: Int = 0,
    val neoNexusPacks: PersistentList<NeoNexusPack> = persistentListOf(),
    val activeNeoNexusPackId: String? = null,
    val neoNexusColumns: Int = NeoNexusPackEngine.DEFAULT_COLUMNS,
    val collectionsTabName: String = NeoNexusPackEngine.DEFAULT_TAB_NAME,
    /** null -> not shown */
    val dialog: DownloadDialog? = null,
)

enum class BulkMigratePhase {
    Configure,
    Searching,
    Review,
    Migrating,
    Done,
}

@Immutable
sealed class DownloadDialog {
    object SortDownloads : DownloadDialog()
    object SortBookmarks : DownloadDialog()
    data class DeleteItem(val item: ImmutableSearchResponse) : DownloadDialog()
    data class DeleteBookmark(val item: ImmutableSearchResponse) : DownloadDialog()
    object ManageCategories : DownloadDialog()
    data class AssignCategories(val novelIds: List<Int>) : DownloadDialog()
    data class BatchSetStatus(val novelIds: List<Int>) : DownloadDialog()
    data class BatchDeleteConfirm(val novelIds: List<Int>) : DownloadDialog()
    data class BatchMove(val novelIds: List<Int>, val sourceCategoryId: Int?, val sourceLabel: String) : DownloadDialog()
    data class BulkMigrate(
        val phase: BulkMigratePhase = BulkMigratePhase.Configure,
        val fromSelection: Boolean = false,
        val sourcePackId: String? = null,
        val allSourcesPool: List<BulkMigrationSource> = emptyList(),
        val sourceCounts: List<Pair<String, Int>> = emptyList(),
        val selectedSourceFilter: String? = null,
        val availableDestinations: List<String> = emptyList(),
        val targetProvider: String? = null,
        val minMatchScore: Int = 70,
        val removeOldSource: Boolean = true,
        val selectedSourceIds: Set<Int> = emptySet(),
        val entries: List<BulkMigrationEntry> = emptyList(),
        val progressCurrent: Int = 0,
        val progressTotal: Int = 0,
        val migratedCount: Int = 0,
        val failedCount: Int = 0,
        val skippedCount: Int = 0,
        val error: String? = null,
    ) : DownloadDialog()
}

@Immutable
sealed class MoveTarget {
    data class BookmarkStatus(val readType: ReadType) : MoveTarget()
    data class CustomCategory(val categoryId: Int, val name: String) : MoveTarget()
    data class NewCustomCategory(val name: String) : MoveTarget()
    data class CollectionPack(val packId: String, val name: String) : MoveTarget()
    data class NewCollectionPack(val name: String) : MoveTarget()
}

@Immutable
sealed class DownloadPageAction {
    object Refresh : DownloadPageAction()
    data class Search(val query: String) : DownloadPageAction()
    data class ResultAction(val action: SearchResponseAction) : DownloadPageAction()
    object ShowSorting : DownloadPageAction()
    object DismissDialog : DownloadPageAction()
    data class SelectSortingMethod(
        val downloadSortingMethod: SortingMethodType? = null,
        val regularSortingMethod: SortingMethodType? = null
    ) : DownloadPageAction()

    data class SelectPage(val page: Int) : DownloadPageAction()
    object CycleDisplayMode : DownloadPageAction()
    data class SetQuickFilter(val filter: LibraryQuickFilter) : DownloadPageAction()
    data class SetSourceFilter(val apiName: String?) : DownloadPageAction()
    data class EnterSelectionMode(val initialId: Int? = null) : DownloadPageAction()
    object ExitSelectionMode : DownloadPageAction()
    data class ToggleSelectItem(val id: Int) : DownloadPageAction()
    object SelectAllOnCurrentPage : DownloadPageAction()
    object ShowManageCategories : DownloadPageAction()
    data class AddCategory(val name: String) : DownloadPageAction()
    data class RenameCategory(val id: Int, val name: String) : DownloadPageAction()
    data class DeleteCategory(val id: Int) : DownloadPageAction()
    data class MoveCategory(val id: Int, val delta: Int) : DownloadPageAction()
    data class ShowAssignCategories(val novelIds: List<Int>) : DownloadPageAction()
    data class SetCategoryAssignment(
        val novelIds: List<Int>,
        val categoryId: Int,
        val assigned: Boolean,
    ) : DownloadPageAction()

    data class ShowBatchMove(val novelIds: List<Int>) : DownloadPageAction()
    data class BatchMoveNovels(
        val novelIds: List<Int>,
        val target: MoveTarget,
        val removeFromSource: Boolean = true,
    ) : DownloadPageAction()
    data class MoveCollectionNovel(
        val fromPackId: String,
        val entry: CategoryPackNovel,
        val target: MoveTarget,
    ) : DownloadPageAction()

    data class ShowBatchSetStatus(val novelIds: List<Int>) : DownloadPageAction()
    data class BatchSetStatus(val novelIds: List<Int>, val readType: ReadType) : DownloadPageAction()
    data class BatchRefreshDownloads(val novelIds: List<Int>) : DownloadPageAction()
    data class AskBatchDelete(val novelIds: List<Int>) : DownloadPageAction()
    data class ConfirmBatchDelete(val novelIds: List<Int>) : DownloadPageAction()
    data class ExportCategory(val categoryId: Int) : DownloadPageAction()
    data class ImportCategoryPack(val uri: Uri) : DownloadPageAction()
    data class ConvertCategoryToNeoNexus(val categoryId: Int, val shareAfter: Boolean = false) : DownloadPageAction()
    data class ConvertNeoNexusToCategory(val packId: String, val removeCollection: Boolean = true) : DownloadPageAction()
    data class ImportNeoNexusPack(val uri: Uri) : DownloadPageAction()
    data class OpenNeoNexusPack(val packId: String) : DownloadPageAction()
    object CloseNeoNexusPack : DownloadPageAction()
    data class OpenNeoNexusNovel(val entry: CategoryPackNovel, val openPreview: Boolean = false) : DownloadPageAction()
    data class ToggleLockNeoNexusPack(val packId: String) : DownloadPageAction()
    data class RenameNeoNexusPack(val packId: String, val name: String) : DownloadPageAction()
    data class RenameCollectionsTab(val name: String) : DownloadPageAction()
    data class DeleteNeoNexusPack(val packId: String) : DownloadPageAction()
    data class ExportNeoNexusPack(val packId: String) : DownloadPageAction()
    data class RemoveNovelFromNeoNexusPack(val packId: String, val novelId: Int) : DownloadPageAction()
    data class SetNeoNexusColumns(val columns: Int) : DownloadPageAction()
    data class OpenBulkMigrateForPack(val packId: String) : DownloadPageAction()
    data class OpenBulkMigrate(val novelIds: List<Int> = emptyList()) : DownloadPageAction()
    data class BulkMigrateSelectSource(val apiName: String?) : DownloadPageAction()
    data class BulkMigrateSelectTarget(val apiName: String?) : DownloadPageAction()
    data class BulkMigrateSetMinMatch(val score: Int) : DownloadPageAction()
    data class BulkMigrateToggleRemoveOld(val removeOld: Boolean) : DownloadPageAction()
    data class BulkMigrateToggleNovel(val sourceId: Int) : DownloadPageAction()
    object BulkMigrateToggleSelectAll : DownloadPageAction()
    object BulkMigrateStartSearch : DownloadPageAction()
    object BulkMigrateStopJob : DownloadPageAction()
    object BulkMigrateBackToConfigure : DownloadPageAction()
    data class BulkMigrateToggleInclude(val sourceId: Int) : DownloadPageAction()
    data class BulkMigrateCycleCandidate(val sourceId: Int) : DownloadPageAction()
    object BulkMigrateExecute : DownloadPageAction()
}

class DownloadViewModel2(
    val appSettings: AppSettings
) : ViewModel(), ActionHandler<DownloadPageAction>,
    StateContainer<DownloadPageState> by DefaultStateContainer(DownloadPageState()) {
    companion object {
        val readList = persistentListOf(
            ReadType.READING,
            ReadType.ON_HOLD,
            ReadType.PLAN_TO_READ,
            ReadType.COMPLETED,
            ReadType.DROPPED,
        )
    }

    private val searchPipe = DebounceQuery()
    private val stateMutex = kotlinx.coroutines.sync.Mutex()
    private val librarySyncMutex = kotlinx.coroutines.sync.Mutex()
    private var downloadsMap: Map<Int, ImmutableSearchResponse> = emptyMap()
    private var bookmarkMaps: MutableMap<Int, MutableMap<Int, ImmutableSearchResponse>> = hashMapOf()
    private var customFallbackBookmarks: MutableMap<Int, ImmutableSearchResponse> = hashMapOf()
    private var categoryAssignmentsMap: Map<Int, Set<Int>> = emptyMap()
    private var bulkSearchJob: Job? = null
    private var bulkMigrateJob: Job? = null

    override fun onAction(action: DownloadPageAction) {
        when (action) {
            is DownloadPageAction.Refresh -> {
                viewModelScope.launch {
                    val page = state.value.activePage
                    val activeCat = state.value.categories.getOrNull(page)
                    if (activeCat?.id == LibraryCategoryDefaults.NEONEXUS_CATEGORY_ID) {
                        val ctx = BaseApplication.context
                        if (ctx != null) {
                            val loaded = withContext(Dispatchers.IO) { NeoNexusPackStore.loadPacks(ctx) }
                            updateState { copy(neoNexusPacks = loaded.toPersistentList()) }
                        }
                        return@launch
                    }
                    if (page == 0) {
                        refreshDownloads()
                    } else {
                        refreshPage(page)
                    }
                }
            }

            is DownloadPageAction.Search -> {
                viewModelScope.launch {
                    searchPipe.emit(action.query)
                }
            }

            is DownloadPageAction.ResultAction -> {
                resultAction(action.action)
            }

            DownloadPageAction.ShowSorting -> {
                val activeCat = state.value.categories.getOrNull(state.value.activePage)
                if (activeCat?.id == LibraryCategoryDefaults.NEONEXUS_CATEGORY_ID) return
                updateState {
                    copy(
                        dialog = if (activePage == 0) {
                            DownloadDialog.SortDownloads
                        } else {
                            DownloadDialog.SortBookmarks
                        }
                    )
                }
            }

            is DownloadPageAction.SelectPage -> {
                val bounded = action.page.coerceIn(0, (state.value.categories.size - 1).coerceAtLeast(0))
                appSettings.downloads.currentPage.set(bounded)
                updateState {
                    copy(activePage = bounded)
                }
            }

            DownloadPageAction.DismissDialog -> {
                val active = state.value.dialog as? DownloadDialog.BulkMigrate
                if (active != null && (active.phase == BulkMigratePhase.Searching || active.phase == BulkMigratePhase.Migrating)) {
                    return
                }
                bulkSearchJob?.cancel()
                bulkMigrateJob?.cancel()
                updateState {
                    copy(dialog = null)
                }
            }

            is DownloadPageAction.SelectSortingMethod -> {
                viewModelScope.launch {
                    val newBookmarkSortingMethod =
                        action.regularSortingMethod ?: state.value.bookmarkSortingMethod
                    val newDownloadSortingMethod =
                        action.downloadSortingMethod ?: state.value.downloadSortingMethod

                    appSettings.downloads.downloadSortingMethod.set(newDownloadSortingMethod)
                    appSettings.downloads.bookmarkSortingMethod.set(newBookmarkSortingMethod)

                    updateState {
                        copy(
                            downloadSortingMethod = newDownloadSortingMethod,
                            bookmarkSortingMethod = newBookmarkSortingMethod,
                        )
                    }
                    rebuildPagesLocked()
                }
            }

            DownloadPageAction.CycleDisplayMode -> {
                val current = LibraryDisplayMode.from(appSettings.downloads.displayMode.get())
                val next = current.next()
                appSettings.downloads.displayMode.set(next.id)
                appSettings.downloads.isRow.set(next == LibraryDisplayMode.List)
            }

            is DownloadPageAction.SetQuickFilter -> {
                appSettings.downloads.quickFilter.set(action.filter.id)
                viewModelScope.launch {
                    updateState { copy(quickFilter = action.filter) }
                    rebuildPagesLocked()
                }
            }

            is DownloadPageAction.SetSourceFilter -> {
                viewModelScope.launch {
                    updateState { copy(sourceFilter = action.apiName) }
                    rebuildPagesLocked()
                }
            }

            is DownloadPageAction.EnterSelectionMode -> {
                updateState {
                    val updated = if (action.initialId != null) {
                        (selectedIds + action.initialId).toPersistentSet()
                    } else {
                        selectedIds
                    }
                    copy(selectionMode = true, selectedIds = updated)
                }
            }

            DownloadPageAction.ExitSelectionMode -> {
                updateState {
                    copy(selectionMode = false, selectedIds = persistentSetOf())
                }
            }

            is DownloadPageAction.ToggleSelectItem -> {
                updateState {
                    val next = if (action.id in selectedIds) {
                        selectedIds - action.id
                    } else {
                        selectedIds + action.id
                    }
                    copy(
                        selectedIds = next.toPersistentSet(),
                        selectionMode = next.isNotEmpty() || selectionMode,
                    )
                }
            }

            DownloadPageAction.SelectAllOnCurrentPage -> {
                updateState {
                    val visibleIds = pages.getOrNull(activePage)?.sorted.orEmpty()
                    val currentSelected = selectedIds
                    val allSelected = visibleIds.isNotEmpty() && visibleIds.all { it in currentSelected }
                    val next = if (allSelected) {
                        currentSelected - visibleIds.toSet()
                    } else {
                        currentSelected + visibleIds
                    }
                    copy(selectionMode = true, selectedIds = next.toPersistentSet())
                }
            }

            DownloadPageAction.ShowManageCategories -> {
                updateState { copy(dialog = DownloadDialog.ManageCategories) }
            }

            is DownloadPageAction.AddCategory -> {
                viewModelScope.launch {
                    librarySyncMutex.withLock {
                        val trimmed = action.name.trim()
                        if (trimmed.isBlank()) return@withLock
                        val ctx = BaseApplication.context
                        if (ctx != null) {
                            val existingPack = withContext(Dispatchers.IO) { NeoNexusPackStore.loadPacks(ctx) }
                                .firstOrNull { it.name.equals(trimmed, ignoreCase = true) }
                            if (existingPack != null) {
                                showToast(
                                    "'${existingPack.name}' already exists in ${state.value.collectionsTabName}. Convert it instead.",
                                    Toast.LENGTH_LONG,
                                )
                                return@withLock
                            }
                        }
                        val (base, currentAssign) = readCategoriesAndAssignmentsFromStore()
                        val updated = LibraryCategoryStoreHelper.addCategory(base, trimmed)
                        if (updated != base) {
                            saveCategoriesAndRebuildLocked(updated, currentAssign)
                        }
                    }
                }
            }

            is DownloadPageAction.RenameCategory -> {
                viewModelScope.launch {
                    librarySyncMutex.withLock {
                        val (base, currentAssign) = readCategoriesAndAssignmentsFromStore()
                        val updated = LibraryCategoryStoreHelper.renameCategory(
                            base,
                            action.id,
                            action.name,
                        )
                        saveCategoriesAndRebuildLocked(updated, currentAssign)
                    }
                }
            }

            is DownloadPageAction.DeleteCategory -> {
                viewModelScope.launch {
                    librarySyncMutex.withLock {
                        val (base, currentAssign) = readCategoriesAndAssignmentsFromStore()
                        val (updatedCats, updatedAssignments) = LibraryCategoryStoreHelper.deleteCategory(
                            base,
                            currentAssign,
                            action.id,
                        )
                        saveCategoriesAndRebuildLocked(updatedCats, updatedAssignments)
                    }
                }
            }

            is DownloadPageAction.MoveCategory -> {
                viewModelScope.launch {
                    librarySyncMutex.withLock {
                        val (base, currentAssign) = readCategoriesAndAssignmentsFromStore()
                        val updated = LibraryCategoryStoreHelper.moveCategory(
                            base,
                            action.id,
                            action.delta,
                        )
                        saveCategoriesAndRebuildLocked(updated, currentAssign)
                    }
                }
            }

            is DownloadPageAction.ShowAssignCategories -> {
                if (action.novelIds.isNotEmpty()) {
                    updateState { copy(dialog = DownloadDialog.AssignCategories(action.novelIds)) }
                }
            }

            is DownloadPageAction.SetCategoryAssignment -> {
                viewModelScope.launch {
                    librarySyncMutex.withLock {
                        val (baseCategories, freshAssignments) = readCategoriesAndAssignmentsFromStore()
                        val updatedAssignments = LibraryCategoryStoreHelper.setNovelCategoryMembership(
                            freshAssignments,
                            action.novelIds,
                            action.categoryId,
                            action.assigned,
                        )
                        withContext(Dispatchers.IO) {
                            val lookup = stateMutex.withLock { buildAllItemsLookup() }
                            for (id in action.novelIds) {
                                if (action.assigned) {
                                    val resp = lookup[id]
                                    if (resp != null) {
                                        val existing = getKey<ResultCached>(RESULT_BOOKMARK, id.toString())
                                        val merged = LibraryCategoryStoreHelper.mergeResultCached(existing, resp.toResultCached(id))
                                        setKey(RESULT_BOOKMARK, id.toString(), merged)
                                    }
                                } else {
                                    pruneOrphanBookmarkLocked(id, updatedAssignments)
                                }
                            }
                        }
                        saveCategoriesAndRebuildLocked(baseCategories, updatedAssignments)
                    }
                }
            }

            is DownloadPageAction.ShowBatchMove -> {
                if (action.novelIds.isNotEmpty()) {
                    val activeCat = state.value.categories.getOrNull(state.value.activePage)
                    updateState {
                        copy(
                            dialog = DownloadDialog.BatchMove(
                                novelIds = action.novelIds,
                                sourceCategoryId = activeCat?.id,
                                sourceLabel = activeCat?.name ?: "Library",
                            )
                        )
                    }
                }
            }

            is DownloadPageAction.BatchMoveNovels -> batchMoveNovels(
                novelIds = action.novelIds,
                target = action.target,
                removeFromSource = action.removeFromSource,
            )

            is DownloadPageAction.MoveCollectionNovel -> moveCollectionNovel(
                fromPackId = action.fromPackId,
                entry = action.entry,
                target = action.target,
            )

            is DownloadPageAction.ShowBatchSetStatus -> {
                if (action.novelIds.isNotEmpty()) {
                    updateState { copy(dialog = DownloadDialog.BatchSetStatus(action.novelIds)) }
                }
            }

            is DownloadPageAction.BatchSetStatus -> {
                viewModelScope.launch {
                    librarySyncMutex.withLock {
                        withContext(Dispatchers.IO) {
                            val lookup = stateMutex.withLock { buildAllItemsLookup() }
                            for (id in action.novelIds) {
                                val response = lookup[id] ?: continue
                                ResultViewModel2.setBookmark(id, response, action.readType)
                            }
                        }
                        reloadBookmarksAndCategoriesLocked()
                        updateState {
                            copy(dialog = null, selectionMode = false, selectedIds = persistentSetOf())
                        }
                    }
                }
            }

            is DownloadPageAction.BatchRefreshDownloads -> {
                viewModelScope.launch(Dispatchers.Default) {
                    val payloads = action.novelIds.mapNotNull { id ->
                        val card = downloadsMap[id] ?: return@mapNotNull null
                        if (card.isImported || card.apiName == IMPORT_SOURCE_PDF) return@mapNotNull null
                        val downloadState = card.downloadState ?: return@mapNotNull null
                        if (downloadState.downloadStatus == BookDownloadStatus.Downloading) return@mapNotNull null
                        BookDownloadPayload(
                            response = card,
                            bookPackage = BookDownloadPackage.AfterOffset(downloadState.downloadOffset),
                        )
                    }.toPersistentList()
                    if (payloads.isNotEmpty()) {
                        BookDownloader.downloadList(BookDownloadListPayload(payloads))
                    }
                    updateState {
                        copy(selectionMode = false, selectedIds = persistentSetOf())
                    }
                }
            }

            is DownloadPageAction.AskBatchDelete -> {
                if (action.novelIds.isNotEmpty()) {
                    updateState { copy(dialog = DownloadDialog.BatchDeleteConfirm(action.novelIds)) }
                }
            }

            is DownloadPageAction.ConfirmBatchDelete -> {
                viewModelScope.launch {
                    librarySyncMutex.withLock {
                        val page = state.value.activePage
                        val currentCategory = state.value.categories.getOrNull(page)
                        var (baseCats, freshAssignments) = readCategoriesAndAssignmentsFromStore()
                        withContext(Dispatchers.IO) {
                            when {
                                currentCategory?.id == LibraryCategoryDefaults.DOWNLOADS_CATEGORY_ID -> {
                                    for (id in action.novelIds) {
                                        BookDownloader.delete(id)
                                    }
                                }
                                currentCategory != null && !currentCategory.isSystem -> {
                                    freshAssignments = LibraryCategoryStoreHelper.setNovelCategoryMembership(
                                        freshAssignments,
                                        action.novelIds,
                                        currentCategory.id,
                                        false,
                                    )
                                    setKey(
                                        DOWNLOAD_SETTINGS,
                                        LIBRARY_CATEGORY_ASSIGNMENTS,
                                        LibraryCategoryStoreHelper.serializeAssignments(freshAssignments),
                                    )
                                    for (id in action.novelIds) {
                                        pruneOrphanBookmarkLocked(id, freshAssignments)
                                    }
                                }
                                else -> {
                                    for (id in action.novelIds) {
                                        removeKey(RESULT_BOOKMARK_STATE, id.toString())
                                        pruneOrphanBookmarkLocked(id, freshAssignments)
                                    }
                                }
                            }
                        }
                        if (currentCategory?.id != LibraryCategoryDefaults.DOWNLOADS_CATEGORY_ID) {
                            reloadBookmarksAndCategoriesLocked()
                        }
                        updateState {
                            copy(dialog = null, selectionMode = false, selectedIds = persistentSetOf())
                        }
                    }
                }
            }

            is DownloadPageAction.ExportCategory -> {
                viewModelScope.launch {
                    val ctx = BaseApplication.context ?: return@launch
                    val category = state.value.categories.firstOrNull { it.id == action.categoryId } ?: return@launch
                    val items = stateMutex.withLock {
                        val lookup = buildAllItemsLookup()
                        when {
                            category.id == LibraryCategoryDefaults.DOWNLOADS_CATEGORY_ID -> downloadsMap.values.toList()
                            category.isSystem -> bookmarkMaps[category.id]?.values?.toList().orEmpty()
                            else -> categoryAssignmentsMap[category.id].orEmpty().mapNotNull { lookup[it] }
                        }
                    }
                    if (items.isEmpty()) {
                        showToast("'${category.name}' is empty — nothing to export.", Toast.LENGTH_SHORT)
                        return@launch
                    }
                    val pack = withContext(Dispatchers.Default) {
                        CategoryPackHelper.buildPack(
                            categoryName = category.name,
                            items = items,
                            readTypeLookup = { id ->
                                getKey<Int>(RESULT_BOOKMARK_STATE, id.toString()) ?: ReadType.NONE.prefValue
                            },
                            progressLookup = { id, name ->
                                CategoryPackHelper.readProgressForNovel(ctx, id, name)
                            },
                        )
                    }
                    CategoryPackHelper.writeShareablePackFile(ctx, pack)
                        .onSuccess { file ->
                            runCatching {
                                CategoryPackHelper.sharePackFile(ctx, file, category.name)
                            }.onFailure { err ->
                                showToast("Saved ${file.name}, but couldn't open share sheet: ${err.message}", Toast.LENGTH_LONG)
                            }
                        }
                        .onFailure { err ->
                            showToast("Export failed: ${err.message}", Toast.LENGTH_LONG)
                        }
                }
            }

            is DownloadPageAction.ImportCategoryPack -> {
                viewModelScope.launch {
                    val ctx = BaseApplication.context ?: return@launch
                    CategoryPackHelper.importPackFromUri(ctx, action.uri)
                        .onSuccess { result ->
                            val actionWord = if (result.createdCategory) "Created" else "Updated"
                            val progressNote = if (result.progressRestoredCount > 0) {
                                ", ${result.progressRestoredCount} progress restored"
                            } else {
                                ""
                            }
                            showToast(
                                "$actionWord '${result.categoryName}' (+${result.importedCount} new, ${result.mergedExistingCount} merged$progressNote)",
                                Toast.LENGTH_LONG,
                            )
                            loadAll()
                        }
                        .onFailure { err ->
                            showToast("Import failed: ${err.message}", Toast.LENGTH_LONG)
                        }
                }
            }

            is DownloadPageAction.ConvertCategoryToNeoNexus -> {
                viewModelScope.launch {
                    librarySyncMutex.withLock {
                        val ctx = BaseApplication.context ?: return@withLock
                        val category = state.value.categories.firstOrNull { it.id == action.categoryId } ?: return@withLock
                        if (category.id == LibraryCategoryDefaults.NEONEXUS_CATEGORY_ID) return@withLock
                        if (category.id == LibraryCategoryDefaults.DOWNLOADS_CATEGORY_ID) {
                            showToast(
                                "Downloads stays in Library — select books and tap Move instead.",
                                Toast.LENGTH_LONG,
                            )
                            return@withLock
                        }
                        val items = stateMutex.withLock {
                            val lookup = buildAllItemsLookup()
                            when {
                                category.isSystem -> bookmarkMaps[category.id]?.values?.toList().orEmpty()
                                else -> categoryAssignmentsMap[category.id].orEmpty().mapNotNull { lookup[it] }
                            }
                        }
                        if (items.isEmpty()) {
                            showToast("'${category.name}' is empty — add novels first.", Toast.LENGTH_SHORT)
                            return@withLock
                        }
                        val pack = withContext(Dispatchers.Default) {
                            val catPack = CategoryPackHelper.buildPack(
                                categoryName = category.name,
                                items = items,
                                readTypeLookup = { id ->
                                    getKey<Int>(RESULT_BOOKMARK_STATE, id.toString()) ?: ReadType.NONE.prefValue
                                },
                                progressLookup = { id, name ->
                                    CategoryPackHelper.readProgressForNovel(ctx, id, name)
                                },
                            )
                            NeoNexusPackEngine.fromCategoryPack(
                                pack = catPack,
                                author = "Me",
                                isImported = false,
                            )
                        }
                        val updatedPacks = withContext(Dispatchers.IO) {
                            val existing = NeoNexusPackStore.loadPacks(ctx)
                            val next = NeoNexusPackEngine.upsertPack(existing, pack)
                            NeoNexusPackStore.savePacks(ctx, next)
                            next
                        }
                        // Enforce 1-to-1 exclusivity: remove the source bookmark representation.
                        var (baseCats, freshAssign) = readCategoriesAndAssignmentsFromStore()
                        if (!category.isSystem) {
                            val deletedPair = LibraryCategoryStoreHelper.deleteCategory(
                                baseCats,
                                freshAssign,
                                category.id,
                            )
                            baseCats = deletedPair.first
                            freshAssign = deletedPair.second
                            withContext(Dispatchers.IO) {
                                setKey(
                                    DOWNLOAD_SETTINGS,
                                    LIBRARY_CUSTOM_CATEGORIES,
                                    LibraryCategoryStoreHelper.serializeCustomCategories(baseCats),
                                )
                                setKey(
                                    DOWNLOAD_SETTINGS,
                                    LIBRARY_CATEGORIES_ORDER,
                                    LibraryCategoryStoreHelper.serializeOrder(baseCats),
                                )
                                setKey(
                                    DOWNLOAD_SETTINGS,
                                    LIBRARY_CATEGORY_ASSIGNMENTS,
                                    LibraryCategoryStoreHelper.serializeAssignments(freshAssign),
                                )
                                for (item in items) {
                                    item.id?.let { pruneOrphanBookmarkLocked(it, freshAssign) }
                                }
                            }
                        } else if (category.readType != null) {
                            withContext(Dispatchers.IO) {
                                for (item in items) {
                                    val id = item.id ?: continue
                                    removeKey(RESULT_BOOKMARK_STATE, id.toString())
                                    pruneOrphanBookmarkLocked(id, freshAssign)
                                }
                            }
                        }

                        reloadBookmarksAndCategoriesLocked()
                        val neoIndex = state.value.categories
                            .indexOfFirst { it.id == LibraryCategoryDefaults.NEONEXUS_CATEGORY_ID }
                            .coerceAtLeast(0)
                        appSettings.downloads.currentPage.set(neoIndex)
                        updateState {
                            copy(
                                neoNexusPacks = updatedPacks.toPersistentList(),
                                activePage = neoIndex,
                                selectionMode = false,
                                selectedIds = persistentSetOf(),
                                dialog = null,
                            )
                        }
                        if (action.shareAfter) {
                            NeoNexusPackStore.writeShareablePackFile(ctx, pack)
                                .onSuccess { file ->
                                    runCatching {
                                        NeoNexusPackStore.sharePackFile(ctx, file, pack.name)
                                    }.onFailure { err ->
                                        showToast("Saved ${file.name}, couldn't open share sheet: ${err.message}", Toast.LENGTH_LONG)
                                    }
                                }
                                .onFailure { err ->
                                    showToast("Pack created, export failed: ${err.message}", Toast.LENGTH_LONG)
                                }
                        } else {
                            showToast(
                                "Moved '${pack.name}' to ${state.value.collectionsTabName} (${pack.novels.size} book${if (pack.novels.size == 1) "" else "s"})",
                                Toast.LENGTH_SHORT,
                            )
                        }
                    }
                }
            }

            is DownloadPageAction.ConvertNeoNexusToCategory -> convertNeoNexusToCategory(action.packId, action.removeCollection)

            is DownloadPageAction.ImportNeoNexusPack -> {
                viewModelScope.launch {
                    librarySyncMutex.withLock {
                        val ctx = BaseApplication.context ?: return@withLock
                        NeoNexusPackStore.importPackFromUri(ctx, action.uri)
                            .onSuccess { imported ->
                                val refreshed = withContext(Dispatchers.IO) { NeoNexusPackStore.loadPacks(ctx) }
                                // Ensure no duplicate custom bookmark category of the same name lingers.
                                val (baseCats, freshAssign) = readCategoriesAndAssignmentsFromStore()
                                val matchingCustom = baseCats.firstOrNull {
                                    !it.isSystem && it.name.equals(imported.name, ignoreCase = true)
                                }
                                if (matchingCustom != null) {
                                    val (cleanedCats, cleanedAssign) = LibraryCategoryStoreHelper.deleteCategory(
                                        baseCats,
                                        freshAssign,
                                        matchingCustom.id,
                                    )
                                    saveCategoriesAndRebuildLocked(cleanedCats, cleanedAssign)
                                }
                                val neoIndex = state.value.categories
                                    .indexOfFirst { it.id == LibraryCategoryDefaults.NEONEXUS_CATEGORY_ID }
                                    .coerceAtLeast(0)
                                updateState {
                                    copy(
                                        neoNexusPacks = refreshed.toPersistentList(),
                                        activePage = neoIndex,
                                        dialog = null,
                                    )
                                }
                                appSettings.downloads.currentPage.set(neoIndex)
                                showToast(
                                    "Imported '${imported.name}' to ${state.value.collectionsTabName} (${imported.novels.size} book${if (imported.novels.size == 1) "" else "s"})",
                                    Toast.LENGTH_LONG,
                                )
                            }
                            .onFailure { err ->
                                showToast("Pack import failed: ${err.message}", Toast.LENGTH_LONG)
                            }
                    }
                }
            }

            is DownloadPageAction.OpenNeoNexusPack -> {
                updateState { copy(activeNeoNexusPackId = action.packId) }
            }

            DownloadPageAction.CloseNeoNexusPack -> {
                updateState { copy(activeNeoNexusPackId = null) }
            }

            is DownloadPageAction.OpenNeoNexusNovel -> {
                viewModelScope.launch {
                    val ctx = BaseApplication.context ?: return@launch
                    if (action.entry.source.isBlank() || action.entry.apiName.isBlank()) {
                        showToast("This novel entry has no source link.", Toast.LENGTH_SHORT)
                        return@launch
                    }
                    val response = withContext(Dispatchers.IO) {
                        val merged = NeoNexusPackStore.ensureNovelCached(ctx, action.entry)
                        val canonicalId = NeoNexusPackEngine.canonicalNovelId(action.entry)
                        CategoryPackHelper.restoreReadingProgress(ctx, canonicalId, action.entry)
                        ImmutableSearchResponse.from(merged)
                    }
                    val op = if (action.openPreview) {
                        SearchResponseOperation.Metadata
                    } else {
                        SearchResponseOperation.Open
                    }
                    SearchResponseAction(response, op).doAction()
                }
            }

            is DownloadPageAction.ToggleLockNeoNexusPack -> {
                viewModelScope.launch {
                    librarySyncMutex.withLock {
                        val ctx = BaseApplication.context ?: return@withLock
                        val updated = withContext(Dispatchers.IO) {
                            val current = NeoNexusPackStore.loadPacks(ctx)
                            val next = NeoNexusPackEngine.toggleLock(current, action.packId)
                            NeoNexusPackStore.savePacks(ctx, next)
                            next
                        }
                        updateState { copy(neoNexusPacks = updated.toPersistentList()) }
                    }
                }
            }

            is DownloadPageAction.RenameNeoNexusPack -> {
                viewModelScope.launch {
                    librarySyncMutex.withLock {
                        val ctx = BaseApplication.context ?: return@withLock
                        val target = state.value.neoNexusPacks.firstOrNull { it.id == action.packId } ?: return@withLock
                        if (target.isLocked) {
                            showToast("Unlock this pack first to rename it.", Toast.LENGTH_SHORT)
                            return@withLock
                        }
                        val updated = withContext(Dispatchers.IO) {
                            val current = NeoNexusPackStore.loadPacks(ctx)
                            val next = NeoNexusPackEngine.renamePack(current, action.packId, action.name)
                            NeoNexusPackStore.savePacks(ctx, next)
                            next
                        }
                        updateState { copy(neoNexusPacks = updated.toPersistentList()) }
                    }
                }
            }

            is DownloadPageAction.RenameCollectionsTab -> {
                viewModelScope.launch {
                    val ctx = BaseApplication.context ?: return@launch
                    val savedName = withContext(Dispatchers.IO) {
                        NeoNexusPackStore.saveTabName(ctx, action.name)
                    }
                    val displayed = withNeoNexusTab(state.value.categories, savedName)
                    updateState {
                        copy(
                            collectionsTabName = savedName,
                            categories = displayed.toPersistentList(),
                        )
                    }
                    showToast("Renamed tab to '$savedName'", Toast.LENGTH_SHORT)
                }
            }

            is DownloadPageAction.DeleteNeoNexusPack -> {
                viewModelScope.launch {
                    librarySyncMutex.withLock {
                        val ctx = BaseApplication.context ?: return@withLock
                        val target = state.value.neoNexusPacks.firstOrNull { it.id == action.packId } ?: return@withLock
                        if (target.isLocked) {
                            showToast("Unlock this pack first to delete it.", Toast.LENGTH_SHORT)
                            return@withLock
                        }
                        val updated = withContext(Dispatchers.IO) {
                            val current = NeoNexusPackStore.loadPacks(ctx)
                            val next = NeoNexusPackEngine.deletePack(current, action.packId)
                            NeoNexusPackStore.savePacks(ctx, next)
                            next
                        }
                        updateState {
                            copy(
                                neoNexusPacks = updated.toPersistentList(),
                                activeNeoNexusPackId = if (activeNeoNexusPackId == action.packId) null else activeNeoNexusPackId,
                            )
                        }
                        showToast("Deleted '${target.name}' collection", Toast.LENGTH_SHORT)
                    }
                }
            }

            is DownloadPageAction.ExportNeoNexusPack -> {
                viewModelScope.launch {
                    val ctx = BaseApplication.context ?: return@launch
                    val existingPack = state.value.neoNexusPacks.firstOrNull { it.id == action.packId } ?: return@launch
                    val syncedPacks = withContext(Dispatchers.IO) {
                        NeoNexusPackStore.syncPacksWithLiveProgress(ctx)
                    }
                    if (syncedPacks.isNotEmpty()) {
                        updateState { copy(neoNexusPacks = syncedPacks.toPersistentList()) }
                    }
                    val pack = syncedPacks.firstOrNull { it.id == action.packId } ?: existingPack
                    NeoNexusPackStore.writeShareablePackFile(ctx, pack)
                        .onSuccess { file ->
                            runCatching {
                                NeoNexusPackStore.sharePackFile(ctx, file, pack.name)
                            }.onFailure { err ->
                                showToast("Saved ${file.name}, couldn't open share sheet: ${err.message}", Toast.LENGTH_LONG)
                            }
                        }
                        .onFailure { err ->
                            showToast("Export failed: ${err.message}", Toast.LENGTH_LONG)
                        }
                }
            }

            is DownloadPageAction.RemoveNovelFromNeoNexusPack -> {
                viewModelScope.launch {
                    librarySyncMutex.withLock {
                        val ctx = BaseApplication.context ?: return@withLock
                        val target = state.value.neoNexusPacks.firstOrNull { it.id == action.packId } ?: return@withLock
                        if (target.isLocked) {
                            showToast("Unlock this pack first to edit it.", Toast.LENGTH_SHORT)
                            return@withLock
                        }
                        val updated = withContext(Dispatchers.IO) {
                            val current = NeoNexusPackStore.loadPacks(ctx)
                            val next = NeoNexusPackEngine.removeNovelFromPack(
                                current,
                                action.packId,
                                action.novelId,
                            )
                            NeoNexusPackStore.savePacks(ctx, next)
                            next
                        }
                        updateState { copy(neoNexusPacks = updated.toPersistentList()) }
                    }
                }
            }

            is DownloadPageAction.SetNeoNexusColumns -> {
                val clamped = NeoNexusPackEngine.clampColumns(action.columns)
                BaseApplication.context?.let { ctx ->
                    NeoNexusPackStore.saveColumns(ctx, clamped)
                }
                updateState { copy(neoNexusColumns = clamped) }
            }

            is DownloadPageAction.OpenBulkMigrateForPack -> openBulkMigrateForPack(action.packId)
            is DownloadPageAction.OpenBulkMigrate -> openBulkMigrate(action.novelIds)
            is DownloadPageAction.BulkMigrateSelectSource -> updateBulkMigrateSource(action.apiName)
            is DownloadPageAction.BulkMigrateSelectTarget -> {
                updateState {
                    copy(dialog = (dialog as? DownloadDialog.BulkMigrate)?.copy(targetProvider = action.apiName))
                }
            }
            is DownloadPageAction.BulkMigrateSetMinMatch -> {
                updateState {
                    copy(dialog = (dialog as? DownloadDialog.BulkMigrate)?.copy(minMatchScore = action.score))
                }
            }
            is DownloadPageAction.BulkMigrateToggleRemoveOld -> {
                updateState {
                    copy(dialog = (dialog as? DownloadDialog.BulkMigrate)?.copy(removeOldSource = action.removeOld))
                }
            }
            is DownloadPageAction.BulkMigrateToggleNovel -> {
                updateState {
                    val d = dialog as? DownloadDialog.BulkMigrate ?: return@updateState this
                    val next = if (action.sourceId in d.selectedSourceIds) {
                        d.selectedSourceIds - action.sourceId
                    } else {
                        d.selectedSourceIds + action.sourceId
                    }
                    copy(dialog = d.copy(selectedSourceIds = next))
                }
            }
            DownloadPageAction.BulkMigrateToggleSelectAll -> {
                updateState {
                    val d = dialog as? DownloadDialog.BulkMigrate ?: return@updateState this
                    val visibleIds = d.allSourcesPool
                        .filter { d.selectedSourceFilter == null || it.sourceApiName == d.selectedSourceFilter }
                        .map { it.sourceId }
                        .toSet()
                    val allChecked = visibleIds.isNotEmpty() && visibleIds.all { it in d.selectedSourceIds }
                    val next = if (allChecked) emptySet() else visibleIds
                    copy(dialog = d.copy(selectedSourceIds = next))
                }
            }
            DownloadPageAction.BulkMigrateStartSearch -> startBulkSearch()
            DownloadPageAction.BulkMigrateStopJob -> stopBulkJob()
            DownloadPageAction.BulkMigrateBackToConfigure -> {
                bulkSearchJob?.cancel()
                updateState {
                    val d = dialog as? DownloadDialog.BulkMigrate ?: return@updateState this
                    copy(
                        dialog = d.copy(
                            phase = BulkMigratePhase.Configure,
                            progressCurrent = 0,
                            progressTotal = 0,
                            error = null,
                        )
                    )
                }
            }
            is DownloadPageAction.BulkMigrateToggleInclude -> {
                updateState {
                    val d = dialog as? DownloadDialog.BulkMigrate ?: return@updateState this
                    val updated = d.entries.map { entry ->
                        if (entry.source.sourceId == action.sourceId && entry.selectedCandidate != null) {
                            entry.copy(includeInMigration = !entry.includeInMigration)
                        } else {
                            entry
                        }
                    }
                    copy(dialog = d.copy(entries = updated))
                }
            }
            is DownloadPageAction.BulkMigrateCycleCandidate -> {
                updateState {
                    val d = dialog as? DownloadDialog.BulkMigrate ?: return@updateState this
                    val updated = d.entries.map { entry ->
                        if (entry.source.sourceId == action.sourceId && entry.candidates.size > 1) {
                            val nextIdx = (entry.selectedCandidateIndex + 1) % entry.candidates.size
                            entry.copy(
                                selectedCandidateIndex = nextIdx,
                                includeInMigration = true,
                            )
                        } else {
                            entry
                        }
                    }
                    copy(dialog = d.copy(entries = updated))
                }
            }
            DownloadPageAction.BulkMigrateExecute -> startBulkExecution()
        }
    }

    private fun openBulkMigrateForPack(packId: String) {
        val pack = state.value.neoNexusPacks.firstOrNull { it.id == packId } ?: return
        val pool = pack.novels
            .filter { entry ->
                !entry.apiName.equals("Imported", ignoreCase = true) &&
                    entry.apiName != IMPORT_SOURCE_PDF &&
                    entry.apiName.isNotBlank() &&
                    entry.source.isNotBlank() &&
                    entry.name.isNotBlank()
            }
            .map { entry ->
                BulkMigrationSource(
                    sourceId = NeoNexusPackEngine.canonicalNovelId(entry),
                    sourceApiName = entry.apiName,
                    sourceUrl = entry.source,
                    sourceName = entry.name,
                    sourcePosterUrl = entry.poster,
                )
            }
            .distinctBy { it.sourceId }
            .sortedWith(compareBy<BulkMigrationSource> { it.sourceApiName }.thenBy { it.sourceName.lowercase() })

        if (pool.isEmpty()) {
            showToast("No online novels available to migrate in '${pack.name}'.", Toast.LENGTH_SHORT)
            return
        }
        viewModelScope.launch {
            showBulkMigrateDialog(pool = pool, fromSelection = true, sourcePackId = packId)
        }
    }

    private fun openBulkMigrate(novelIds: List<Int>) {
        viewModelScope.launch {
            val pool = stateMutex.withLock {
                val lookup = buildAllItemsLookup()
                val candidates = if (novelIds.isNotEmpty()) {
                    novelIds.mapNotNull { lookup[it] }
                } else {
                    lookup.values.toList()
                }
                candidates
                    .filter { item ->
                        item.id != null &&
                            !item.isImported &&
                            item.apiName != IMPORT_SOURCE_PDF &&
                            item.apiName.isNotBlank() &&
                            item.url.isNotBlank()
                    }
                    .distinctBy { it.id }
                    .mapNotNull { item ->
                        val id = item.id ?: return@mapNotNull null
                        BulkMigrationSource(
                            sourceId = id,
                            sourceApiName = item.apiName,
                            sourceUrl = item.url,
                            sourceName = item.name,
                            sourcePosterUrl = item.posterUrl,
                        )
                    }
                    .sortedWith(compareBy<BulkMigrationSource> { it.sourceApiName }.thenBy { it.sourceName.lowercase() })
            }

            if (pool.isEmpty()) {
                showToast("No online novels available to migrate.", Toast.LENGTH_SHORT)
                return@launch
            }
            showBulkMigrateDialog(pool = pool, fromSelection = novelIds.isNotEmpty(), sourcePackId = null)
        }
    }

    private suspend fun showBulkMigrateDialog(
        pool: List<BulkMigrationSource>,
        fromSelection: Boolean,
        sourcePackId: String?,
    ) {
        val ctx = BaseApplication.context ?: return
        val counts = pool.groupingBy { it.sourceApiName }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key to it.value }

        val initialSourceFilter = if (fromSelection) {
            if (counts.size == 1) counts.first().first else null
        } else {
            state.value.sourceFilter?.takeIf { src -> counts.any { it.first == src } }
        }

        val initialSelected = pool
            .filter { initialSourceFilter == null || it.sourceApiName == initialSourceFilter }
            .map { it.sourceId }
            .toSet()

        val destinations = withContext(Dispatchers.Default) {
            ProviderMigrationHelper.availableDestinationProviders(ctx, excludeApiName = initialSourceFilter)
        }

        updateState {
            copy(
                dialog = DownloadDialog.BulkMigrate(
                    phase = BulkMigratePhase.Configure,
                    fromSelection = fromSelection,
                    sourcePackId = sourcePackId,
                    allSourcesPool = pool,
                    sourceCounts = counts,
                    selectedSourceFilter = initialSourceFilter,
                    availableDestinations = destinations,
                    targetProvider = null,
                    selectedSourceIds = initialSelected,
                )
            )
        }
    }

    private fun batchMoveNovels(
        novelIds: List<Int>,
        target: MoveTarget,
        removeFromSource: Boolean,
    ) {
        if (novelIds.isEmpty()) return
        viewModelScope.launch {
            librarySyncMutex.withLock {
                val ctx = BaseApplication.context ?: return@withLock
                val activeCategory = state.value.categories.getOrNull(state.value.activePage)
                val lookup = stateMutex.withLock { buildAllItemsLookup() }
                val items = novelIds.mapNotNull { lookup[it] }
                if (items.isEmpty()) {
                    showToast("No selected novels found.", Toast.LENGTH_SHORT)
                    return@withLock
                }

                var (baseCategories, assignments) = readCategoriesAndAssignmentsFromStore()
                var updatedPacks: List<NeoNexusPack>? = null
                val targetLabel: String

                when (target) {
                    is MoveTarget.BookmarkStatus -> {
                        targetLabel = BaseApplication.context?.getString(target.readType.stringRes)
                            ?: "Bookmark Status"
                        withContext(Dispatchers.IO) {
                            for (item in items) {
                                val id = item.id ?: continue
                                ResultViewModel2.setBookmark(id, item, target.readType)
                            }
                            if (removeFromSource && activeCategory != null && !activeCategory.isSystem) {
                                assignments = LibraryCategoryStoreHelper.setNovelCategoryMembership(
                                    assignments,
                                    novelIds,
                                    activeCategory.id,
                                    false,
                                )
                                setKey(
                                    DOWNLOAD_SETTINGS,
                                    LIBRARY_CATEGORY_ASSIGNMENTS,
                                    LibraryCategoryStoreHelper.serializeAssignments(assignments),
                                )
                                for (id in novelIds) {
                                    pruneOrphanBookmarkLocked(id, assignments)
                                }
                            }
                        }
                    }

                    is MoveTarget.CustomCategory -> {
                        targetLabel = target.name
                        assignments = LibraryCategoryStoreHelper.moveNovelsBetweenCategories(
                            assignments = assignments,
                            novelIds = novelIds,
                            fromCategoryId = if (removeFromSource && activeCategory != null && !activeCategory.isSystem) {
                                activeCategory.id
                            } else {
                                null
                            },
                            toCategoryId = target.categoryId,
                        )
                        withContext(Dispatchers.IO) {
                            for (item in items) {
                                val id = item.id ?: continue
                                val existing = getKey<ResultCached>(RESULT_BOOKMARK, id.toString())
                                val merged = LibraryCategoryStoreHelper.mergeResultCached(existing, item.toResultCached(id))
                                setKey(RESULT_BOOKMARK, id.toString(), merged)
                                if (removeFromSource && activeCategory != null && activeCategory.isSystem && activeCategory.readType != null) {
                                    removeKey(RESULT_BOOKMARK_STATE, id.toString())
                                }
                            }
                            setKey(
                                DOWNLOAD_SETTINGS,
                                LIBRARY_CATEGORY_ASSIGNMENTS,
                                LibraryCategoryStoreHelper.serializeAssignments(assignments),
                            )
                        }
                    }

                    is MoveTarget.NewCustomCategory -> {
                        val trimmed = target.name.trim().take(36)
                        if (trimmed.isBlank()) return@withLock
                        val packs = withContext(Dispatchers.IO) { NeoNexusPackStore.loadPacks(ctx) }
                        if (packs.any { it.name.equals(trimmed, ignoreCase = true) }) {
                            showToast("'$trimmed' already exists in ${state.value.collectionsTabName}.", Toast.LENGTH_LONG)
                            return@withLock
                        }
                        val nextCats = LibraryCategoryStoreHelper.addCategory(baseCategories, trimmed)
                        val created = nextCats.firstOrNull { !it.isSystem && it.name.equals(trimmed, ignoreCase = true) }
                        if (created == null) {
                            showToast("Could not create category '$trimmed'.", Toast.LENGTH_SHORT)
                            return@withLock
                        }
                        baseCategories = nextCats
                        targetLabel = created.name
                        assignments = LibraryCategoryStoreHelper.moveNovelsBetweenCategories(
                            assignments = assignments,
                            novelIds = novelIds,
                            fromCategoryId = if (removeFromSource && activeCategory != null && !activeCategory.isSystem) {
                                activeCategory.id
                            } else {
                                null
                            },
                            toCategoryId = created.id,
                        )
                        withContext(Dispatchers.IO) {
                            for (item in items) {
                                val id = item.id ?: continue
                                val existing = getKey<ResultCached>(RESULT_BOOKMARK, id.toString())
                                val merged = LibraryCategoryStoreHelper.mergeResultCached(existing, item.toResultCached(id))
                                setKey(RESULT_BOOKMARK, id.toString(), merged)
                                if (removeFromSource && activeCategory != null && activeCategory.isSystem && activeCategory.readType != null) {
                                    removeKey(RESULT_BOOKMARK_STATE, id.toString())
                                }
                            }
                            setKey(
                                DOWNLOAD_SETTINGS,
                                LIBRARY_CUSTOM_CATEGORIES,
                                LibraryCategoryStoreHelper.serializeCustomCategories(baseCategories),
                            )
                            setKey(
                                DOWNLOAD_SETTINGS,
                                LIBRARY_CATEGORIES_ORDER,
                                LibraryCategoryStoreHelper.serializeOrder(baseCategories),
                            )
                            setKey(
                                DOWNLOAD_SETTINGS,
                                LIBRARY_CATEGORY_ASSIGNMENTS,
                                LibraryCategoryStoreHelper.serializeAssignments(assignments),
                            )
                        }
                    }

                    is MoveTarget.CollectionPack -> {
                        val currentPacks = withContext(Dispatchers.IO) { NeoNexusPackStore.loadPacks(ctx) }
                        val destPack = currentPacks.firstOrNull { it.id == target.packId } ?: return@withLock
                        if (destPack.isLocked) {
                            showToast("Unlock '${destPack.name}' first to move novels into it.", Toast.LENGTH_SHORT)
                            return@withLock
                        }
                        targetLabel = destPack.name
                        val packEntries = withContext(Dispatchers.Default) {
                            CategoryPackHelper.buildPack(
                                categoryName = destPack.name,
                                items = items,
                                readTypeLookup = { id ->
                                    getKey<Int>(RESULT_BOOKMARK_STATE, id.toString()) ?: ReadType.NONE.prefValue
                                },
                                progressLookup = { id, name ->
                                    CategoryPackHelper.readProgressForNovel(ctx, id, name)
                                },
                            ).novels
                        }
                        updatedPacks = withContext(Dispatchers.IO) {
                            val nextPacks = NeoNexusPackEngine.addNovelsToPack(currentPacks, destPack.id, packEntries)
                            NeoNexusPackStore.savePacks(ctx, nextPacks)
                            if (removeFromSource && activeCategory != null) {
                                if (!activeCategory.isSystem) {
                                    assignments = LibraryCategoryStoreHelper.setNovelCategoryMembership(
                                        assignments,
                                        novelIds,
                                        activeCategory.id,
                                        false,
                                    )
                                    setKey(
                                        DOWNLOAD_SETTINGS,
                                        LIBRARY_CATEGORY_ASSIGNMENTS,
                                        LibraryCategoryStoreHelper.serializeAssignments(assignments),
                                    )
                                    for (id in novelIds) {
                                        pruneOrphanBookmarkLocked(id, assignments)
                                    }
                                } else if (activeCategory.readType != null) {
                                    for (id in novelIds) {
                                        removeKey(RESULT_BOOKMARK_STATE, id.toString())
                                        pruneOrphanBookmarkLocked(id, assignments)
                                    }
                                }
                            }
                            nextPacks
                        }
                    }

                    is MoveTarget.NewCollectionPack -> {
                        val trimmed = target.name.trim().take(NeoNexusPackEngine.MAX_PACK_NAME_LENGTH)
                        if (trimmed.isBlank()) return@withLock
                        if (baseCategories.any { !it.isSystem && it.name.equals(trimmed, ignoreCase = true) }) {
                            showToast("'$trimmed' is already a bookmark category. Pick it below or convert it first.", Toast.LENGTH_LONG)
                            return@withLock
                        }
                        targetLabel = trimmed
                        val newPack = withContext(Dispatchers.Default) {
                            val catPack = CategoryPackHelper.buildPack(
                                categoryName = trimmed,
                                items = items,
                                readTypeLookup = { id ->
                                    getKey<Int>(RESULT_BOOKMARK_STATE, id.toString()) ?: ReadType.NONE.prefValue
                                },
                                progressLookup = { id, name ->
                                    CategoryPackHelper.readProgressForNovel(ctx, id, name)
                                },
                            )
                            NeoNexusPackEngine.fromCategoryPack(catPack, author = "Me", isImported = false)
                        }
                        updatedPacks = withContext(Dispatchers.IO) {
                            val existingPacks = NeoNexusPackStore.loadPacks(ctx)
                            val nextPacks = NeoNexusPackEngine.upsertPack(existingPacks, newPack)
                            NeoNexusPackStore.savePacks(ctx, nextPacks)
                            if (removeFromSource && activeCategory != null) {
                                if (!activeCategory.isSystem) {
                                    assignments = LibraryCategoryStoreHelper.setNovelCategoryMembership(
                                        assignments,
                                        novelIds,
                                        activeCategory.id,
                                        false,
                                    )
                                    setKey(
                                        DOWNLOAD_SETTINGS,
                                        LIBRARY_CATEGORY_ASSIGNMENTS,
                                        LibraryCategoryStoreHelper.serializeAssignments(assignments),
                                    )
                                    for (id in novelIds) {
                                        pruneOrphanBookmarkLocked(id, assignments)
                                    }
                                } else if (activeCategory.readType != null) {
                                    for (id in novelIds) {
                                        removeKey(RESULT_BOOKMARK_STATE, id.toString())
                                        pruneOrphanBookmarkLocked(id, assignments)
                                    }
                                }
                            }
                            nextPacks
                        }
                    }
                }

                reloadBookmarksAndCategoriesLocked()
                updateState {
                    copy(
                        neoNexusPacks = (updatedPacks ?: neoNexusPacks.toList()).toPersistentList(),
                        dialog = null,
                        selectionMode = false,
                        selectedIds = persistentSetOf(),
                    )
                }
                val verb = if (removeFromSource && activeCategory?.id != LibraryCategoryDefaults.DOWNLOADS_CATEGORY_ID) "Moved" else "Added"
                showToast(
                    "$verb ${items.size} novel${if (items.size == 1) "" else "s"} to '$targetLabel'",
                    Toast.LENGTH_SHORT,
                )
            }
        }
    }

    private fun moveCollectionNovel(
        fromPackId: String,
        entry: CategoryPackNovel,
        target: MoveTarget,
    ) {
        viewModelScope.launch {
            librarySyncMutex.withLock {
                val ctx = BaseApplication.context ?: return@withLock
                val currentPacks = withContext(Dispatchers.IO) { NeoNexusPackStore.loadPacks(ctx) }
                val sourcePack = currentPacks.firstOrNull { it.id == fromPackId } ?: return@withLock
                if (sourcePack.isLocked) {
                    showToast("Unlock '${sourcePack.name}' first to move novels out.", Toast.LENGTH_SHORT)
                    return@withLock
                }
                val canonicalId = NeoNexusPackEngine.canonicalNovelId(entry)
                var (baseCategories, assignments) = readCategoriesAndAssignmentsFromStore()
                var updatedPacks: List<NeoNexusPack> = currentPacks
                val destName: String

                when (target) {
                    is MoveTarget.CollectionPack -> {
                        if (target.packId == fromPackId) return@withLock
                        val destPack = currentPacks.firstOrNull { it.id == target.packId } ?: return@withLock
                        if (destPack.isLocked) {
                            showToast("Unlock '${destPack.name}' first to move novels into it.", Toast.LENGTH_SHORT)
                            return@withLock
                        }
                        destName = destPack.name
                        updatedPacks = withContext(Dispatchers.IO) {
                            val next = NeoNexusPackEngine.moveNovelsBetweenPacks(
                                packs = currentPacks,
                                fromPackId = fromPackId,
                                toPackId = target.packId,
                                novelIds = setOf(canonicalId),
                            )
                            NeoNexusPackStore.savePacks(ctx, next)
                            next
                        }
                    }

                    is MoveTarget.NewCollectionPack -> {
                        val trimmed = target.name.trim().take(NeoNexusPackEngine.MAX_PACK_NAME_LENGTH)
                        if (trimmed.isBlank()) return@withLock
                        if (baseCategories.any { !it.isSystem && it.name.equals(trimmed, ignoreCase = true) }) {
                            showToast("'$trimmed' already exists as a bookmark category.", Toast.LENGTH_SHORT)
                            return@withLock
                        }
                        destName = trimmed
                        val newPack = NeoNexusPackEngine.fromCategoryPack(
                            CategoryPack(categoryName = trimmed, novels = listOf(entry)),
                            author = "Me",
                            isImported = false,
                        )
                        updatedPacks = withContext(Dispatchers.IO) {
                            val withoutNovel = NeoNexusPackEngine.removeNovelFromPack(currentPacks, fromPackId, canonicalId)
                            val next = NeoNexusPackEngine.upsertPack(withoutNovel, newPack)
                            NeoNexusPackStore.savePacks(ctx, next)
                            next
                        }
                    }

                    is MoveTarget.CustomCategory -> {
                        destName = target.name
                        withContext(Dispatchers.IO) {
                            NeoNexusPackStore.ensureNovelCached(ctx, entry)
                            CategoryPackHelper.restoreReadingProgress(ctx, canonicalId, entry)
                            assignments = LibraryCategoryStoreHelper.setNovelCategoryMembership(
                                assignments,
                                listOf(canonicalId),
                                target.categoryId,
                                true,
                            )
                            setKey(
                                DOWNLOAD_SETTINGS,
                                LIBRARY_CATEGORY_ASSIGNMENTS,
                                LibraryCategoryStoreHelper.serializeAssignments(assignments),
                            )
                            val next = NeoNexusPackEngine.removeNovelFromPack(currentPacks, fromPackId, canonicalId)
                            NeoNexusPackStore.savePacks(ctx, next)
                            updatedPacks = next
                        }
                    }

                    is MoveTarget.NewCustomCategory -> {
                        val trimmed = target.name.trim().take(36)
                        if (trimmed.isBlank()) return@withLock
                        if (currentPacks.any { it.name.equals(trimmed, ignoreCase = true) }) {
                            showToast("'$trimmed' already exists in ${state.value.collectionsTabName}.", Toast.LENGTH_SHORT)
                            return@withLock
                        }
                        val nextCats = LibraryCategoryStoreHelper.addCategory(baseCategories, trimmed)
                        val created = nextCats.firstOrNull { !it.isSystem && it.name.equals(trimmed, ignoreCase = true) }
                        if (created == null) {
                            showToast("Could not create category '$trimmed'.", Toast.LENGTH_SHORT)
                            return@withLock
                        }
                        baseCategories = nextCats
                        destName = created.name
                        withContext(Dispatchers.IO) {
                            NeoNexusPackStore.ensureNovelCached(ctx, entry)
                            CategoryPackHelper.restoreReadingProgress(ctx, canonicalId, entry)
                            assignments = LibraryCategoryStoreHelper.setNovelCategoryMembership(
                                assignments,
                                listOf(canonicalId),
                                created.id,
                                true,
                            )
                            setKey(
                                DOWNLOAD_SETTINGS,
                                LIBRARY_CUSTOM_CATEGORIES,
                                LibraryCategoryStoreHelper.serializeCustomCategories(baseCategories),
                            )
                            setKey(
                                DOWNLOAD_SETTINGS,
                                LIBRARY_CATEGORIES_ORDER,
                                LibraryCategoryStoreHelper.serializeOrder(baseCategories),
                            )
                            setKey(
                                DOWNLOAD_SETTINGS,
                                LIBRARY_CATEGORY_ASSIGNMENTS,
                                LibraryCategoryStoreHelper.serializeAssignments(assignments),
                            )
                            val next = NeoNexusPackEngine.removeNovelFromPack(currentPacks, fromPackId, canonicalId)
                            NeoNexusPackStore.savePacks(ctx, next)
                            updatedPacks = next
                        }
                    }

                    is MoveTarget.BookmarkStatus -> {
                        destName = ctx.getString(target.readType.stringRes)
                        withContext(Dispatchers.IO) {
                            val mergedCached = NeoNexusPackStore.ensureNovelCached(ctx, entry)
                            CategoryPackHelper.restoreReadingProgress(ctx, canonicalId, entry)
                            ResultViewModel2.setBookmark(
                                id = canonicalId,
                                response = ImmutableSearchResponse.from(mergedCached),
                                type = target.readType,
                            )
                            val next = NeoNexusPackEngine.removeNovelFromPack(currentPacks, fromPackId, canonicalId)
                            NeoNexusPackStore.savePacks(ctx, next)
                            updatedPacks = next
                        }
                    }
                }

                reloadBookmarksAndCategoriesLocked()
                updateState { copy(neoNexusPacks = updatedPacks.toPersistentList()) }
                showToast("Moved '${entry.name}' to '$destName'", Toast.LENGTH_SHORT)
            }
        }
    }

    private fun convertNeoNexusToCategory(packId: String, removeCollection: Boolean) {
        viewModelScope.launch {
            librarySyncMutex.withLock {
                val ctx = BaseApplication.context ?: return@withLock
                val latestPacks = withContext(Dispatchers.IO) { NeoNexusPackStore.syncPacksWithLiveProgress(ctx) }
                val pack = latestPacks.firstOrNull { it.id == packId } ?: return@withLock
                val conversionResult = runCatching {
                    withContext(Dispatchers.IO) {
                        val (currentCategories, currentAssignments) = readCategoriesAndAssignmentsFromStore()
                        var assignments = currentAssignments

                        val existingCategory = currentCategories.firstOrNull {
                            !it.isSystem && it.name.equals(pack.name, ignoreCase = true)
                        }
                        val updatedCategories: List<LibraryCategory>
                        val targetCategoryId: Int
                        if (existingCategory != null) {
                            updatedCategories = currentCategories
                            targetCategoryId = existingCategory.id
                        } else {
                            val added = LibraryCategoryStoreHelper.addCategory(currentCategories, pack.name)
                            val newCat = added.lastOrNull {
                                !it.isSystem && it.name.equals(pack.name.trim().take(36), ignoreCase = true)
                            } ?: throw IllegalStateException(
                                "Maximum of ${LibraryCategoryDefaults.MAX_CUSTOM_CATEGORIES} bookmark categories reached."
                            )
                            updatedCategories = added
                            targetCategoryId = newCat.id
                        }

                        val assignedIds = ArrayList<Int>(pack.novels.size)
                        for (entry in pack.novels) {
                            val canonicalId = NeoNexusPackEngine.canonicalNovelId(entry)
                            NeoNexusPackStore.ensureNovelCached(ctx, entry)
                            CategoryPackHelper.restoreReadingProgress(ctx, canonicalId, entry)
                            assignedIds.add(canonicalId)
                        }

                        assignments = LibraryCategoryStoreHelper.setNovelCategoryMembership(
                            assignments = assignments,
                            novelIds = assignedIds,
                            categoryId = targetCategoryId,
                            assigned = true,
                        )

                        setKey(
                            DOWNLOAD_SETTINGS,
                            LIBRARY_CUSTOM_CATEGORIES,
                            LibraryCategoryStoreHelper.serializeCustomCategories(updatedCategories),
                        )
                        setKey(
                            DOWNLOAD_SETTINGS,
                            LIBRARY_CATEGORIES_ORDER,
                            LibraryCategoryStoreHelper.serializeOrder(updatedCategories),
                        )
                        setKey(
                            DOWNLOAD_SETTINGS,
                            LIBRARY_CATEGORY_ASSIGNMENTS,
                            LibraryCategoryStoreHelper.serializeAssignments(assignments),
                        )

                        // Enforce strict 1-to-1 exclusivity: remove pack from Collections after converting.
                        val remaining = if (pack.isLocked) {
                            NeoNexusPackEngine.unlockAndDeletePack(NeoNexusPackStore.loadPacks(ctx), pack.id)
                        } else {
                            NeoNexusPackEngine.deletePack(NeoNexusPackStore.loadPacks(ctx), pack.id)
                        }
                        NeoNexusPackStore.savePacks(ctx, remaining)

                        Triple(targetCategoryId, assignedIds.size, remaining)
                    }
                }

                conversionResult.onSuccess { (targetCategoryId, count, remainingPacks) ->
                    reloadBookmarksAndCategoriesLocked()
                    val targetIndex = state.value.categories.indexOfFirst { it.id == targetCategoryId }
                        .takeIf { it >= 0 } ?: 0
                    appSettings.downloads.currentPage.set(targetIndex)
                    updateState {
                        copy(
                            neoNexusPacks = remainingPacks.toPersistentList(),
                            activeNeoNexusPackId = null,
                            activePage = targetIndex,
                            dialog = null,
                        )
                    }
                    showToast(
                        "Moved '${pack.name}' to Bookmark Categories ($count book${if (count == 1) "" else "s"})",
                        Toast.LENGTH_LONG,
                    )
                }.onFailure { err ->
                    showToast("Convert failed: ${err.message}", Toast.LENGTH_LONG)
                }
            }
        }
    }

    private fun updateBulkMigrateSource(apiName: String?) {
        val ctx = BaseApplication.context ?: return
        val current = state.value.dialog as? DownloadDialog.BulkMigrate ?: return
        val nextSelected = current.allSourcesPool
            .filter { apiName == null || it.sourceApiName == apiName }
            .map { it.sourceId }
            .toSet()
        val destinations = ProviderMigrationHelper.availableDestinationProviders(ctx, excludeApiName = apiName)
        val nextTarget = current.targetProvider?.takeIf { it in destinations }
        updateState {
            copy(
                dialog = (dialog as? DownloadDialog.BulkMigrate)?.copy(
                    selectedSourceFilter = apiName,
                    selectedSourceIds = nextSelected,
                    availableDestinations = destinations,
                    targetProvider = nextTarget,
                )
            )
        }
    }

    private fun startBulkSearch() {
        val ctx = BaseApplication.context ?: return
        val current = state.value.dialog as? DownloadDialog.BulkMigrate ?: return
        val selectedSources = current.allSourcesPool.filter { it.sourceId in current.selectedSourceIds }
        if (selectedSources.isEmpty()) {
            showToast("Select at least one novel to migrate.", Toast.LENGTH_SHORT)
            return
        }

        val initialEntries = selectedSources.map { src ->
            BulkMigrationEntry(source = src, status = BulkMigrationStatus.Searching)
        }
        val targetFilter = current.targetProvider
        val minMatch = current.minMatchScore

        updateState {
            copy(
                dialog = current.copy(
                    phase = BulkMigratePhase.Searching,
                    entries = initialEntries,
                    progressCurrent = 0,
                    progressTotal = initialEntries.size,
                    migratedCount = 0,
                    failedCount = 0,
                    skippedCount = 0,
                    error = null,
                )
            )
        }

        bulkSearchJob?.cancel()
        bulkSearchJob = viewModelScope.launch {
            val semaphore = Semaphore(4)
            val progressMutex = kotlinx.coroutines.sync.Mutex()
            var completed = 0
            val mutableEntries = initialEntries.toMutableList()

            try {
                coroutineScope {
                    selectedSources.mapIndexed { index, src ->
                        async {
                            semaphore.withPermit {
                                val candidates = runCatching {
                                    ProviderMigrationHelper.searchCandidatesForBatch(
                                        context = ctx,
                                        source = src,
                                        targetApiFilter = targetFilter,
                                    )
                                }.getOrElse { err ->
                                    if (err is CancellationException) throw err
                                    emptyList()
                                }

                                val best = candidates.firstOrNull()
                                val updatedEntry = if (best != null) {
                                    BulkMigrationEntry(
                                        source = src,
                                        status = BulkMigrationStatus.Matched,
                                        candidates = candidates,
                                        selectedCandidateIndex = 0,
                                        includeInMigration = best.matchScore >= minMatch,
                                    )
                                } else {
                                    BulkMigrationEntry(
                                        source = src,
                                        status = BulkMigrationStatus.NoMatch,
                                        candidates = emptyList(),
                                        includeInMigration = false,
                                    )
                                }

                                progressMutex.withLock {
                                    mutableEntries[index] = updatedEntry
                                    completed++
                                    val snapshot = mutableEntries.toList()
                                    val doneCount = completed
                                    updateState {
                                        copy(
                                            dialog = (dialog as? DownloadDialog.BulkMigrate)?.copy(
                                                entries = snapshot,
                                                progressCurrent = doneCount,
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }.awaitAll()
                }
            } catch (_: CancellationException) {
                progressMutex.withLock {
                    for (i in mutableEntries.indices) {
                        if (mutableEntries[i].status == BulkMigrationStatus.Searching) {
                            mutableEntries[i] = mutableEntries[i].copy(
                                status = BulkMigrationStatus.NoMatch,
                                includeInMigration = false,
                            )
                        }
                    }
                }
            }

            updateState {
                val d = dialog as? DownloadDialog.BulkMigrate ?: return@updateState this
                copy(
                    dialog = d.copy(
                        phase = BulkMigratePhase.Review,
                        entries = mutableEntries.toList(),
                    )
                )
            }
        }
    }

    private fun startBulkExecution() {
        val ctx = BaseApplication.context ?: return
        val current = state.value.dialog as? DownloadDialog.BulkMigrate ?: return
        val targets = current.entries.filter { it.includeInMigration && it.selectedCandidate != null }
        if (targets.isEmpty()) {
            showToast("Check at least one matched novel to migrate.", Toast.LENGTH_SHORT)
            return
        }

        val removeOld = current.removeOldSource
        val mutableEntries = current.entries.map { entry ->
            if (entry.includeInMigration && entry.selectedCandidate != null) {
                entry.copy(status = BulkMigrationStatus.Pending, error = null, resultSummary = null)
            } else {
                entry.copy(status = BulkMigrationStatus.Skipped)
            }
        }.toMutableList()

        val totalToMigrate = targets.size
        updateState {
            copy(
                dialog = current.copy(
                    phase = BulkMigratePhase.Migrating,
                    entries = mutableEntries.toList(),
                    progressCurrent = 0,
                    progressTotal = totalToMigrate,
                    migratedCount = 0,
                    failedCount = 0,
                    skippedCount = mutableEntries.count { it.status == BulkMigrationStatus.Skipped },
                    error = null,
                )
            )
        }

        bulkMigrateJob?.cancel()
        bulkMigrateJob = viewModelScope.launch {
            var migrated = 0
            var failed = 0
            var doneCount = 0

            try {
                for (i in mutableEntries.indices) {
                    val entry = mutableEntries[i]
                    if (!entry.includeInMigration || entry.selectedCandidate == null) continue
                    val candidate = entry.selectedCandidate ?: continue

                    mutableEntries[i] = entry.copy(status = BulkMigrationStatus.Migrating)
                    updateState {
                        copy(
                            dialog = (dialog as? DownloadDialog.BulkMigrate)?.copy(
                                entries = mutableEntries.toList(),
                            )
                        )
                    }

                    val result = runCatching {
                        ProviderMigrationHelper.executeMigration(
                            context = ctx,
                            sourceApiName = entry.source.sourceApiName,
                            sourceUrl = entry.source.sourceUrl,
                            sourceId = entry.source.sourceId,
                            sourceName = entry.source.sourceName,
                            targetApiName = candidate.apiName,
                            targetUrl = candidate.url,
                            fallbackPosterUrl = candidate.posterUrl ?: entry.source.sourcePosterUrl,
                            removeOldSource = removeOld,
                            notifyListeners = false,
                            targetPackId = current.sourcePackId,
                        )
                    }

                    doneCount++
                    result.onSuccess { res ->
                        migrated++
                        val chText = res.matchedChapterIndex?.let { " · Ch ${it + 1}" } ?: ""
                        mutableEntries[i] = entry.copy(
                            status = BulkMigrationStatus.Migrated,
                            resultSummary = "→ ${res.newApiName} (${res.totalChapters} ch$chText)",
                            error = null,
                        )
                    }.onFailure { err ->
                        if (err is CancellationException) throw err
                        failed++
                        mutableEntries[i] = entry.copy(
                            status = BulkMigrationStatus.Failed,
                            error = err.message?.takeIf { it.isNotBlank() } ?: "Migration failed",
                        )
                    }

                    updateState {
                        copy(
                            dialog = (dialog as? DownloadDialog.BulkMigrate)?.copy(
                                entries = mutableEntries.toList(),
                                progressCurrent = doneCount,
                                migratedCount = migrated,
                                failedCount = failed,
                            )
                        )
                    }
                }
            } catch (_: CancellationException) {
                for (i in mutableEntries.indices) {
                    val st = mutableEntries[i].status
                    if (st == BulkMigrationStatus.Pending || st == BulkMigrationStatus.Migrating) {
                        mutableEntries[i] = mutableEntries[i].copy(status = BulkMigrationStatus.Skipped)
                    }
                }
            }

            val skipped = mutableEntries.count { it.status == BulkMigrationStatus.Skipped }
            // Reload once cleanly after batch finishes so all bookmarks, folders & covers update live
            loadAll()

            updateState {
                copy(
                    selectionMode = false,
                    selectedIds = persistentSetOf(),
                    dialog = (dialog as? DownloadDialog.BulkMigrate)?.copy(
                        phase = BulkMigratePhase.Done,
                        entries = mutableEntries.toList(),
                        progressCurrent = doneCount,
                        migratedCount = migrated,
                        failedCount = failed,
                        skippedCount = skipped,
                    ),
                )
            }
            showToast(
                "Migrated $migrated of $totalToMigrate novel${if (totalToMigrate == 1) "" else "s"}" +
                    if (failed > 0) " ($failed failed)" else "",
                Toast.LENGTH_LONG,
            )
        }
    }

    private fun stopBulkJob() {
        val d = state.value.dialog as? DownloadDialog.BulkMigrate ?: return
        when (d.phase) {
            BulkMigratePhase.Searching -> bulkSearchJob?.cancel()
            BulkMigratePhase.Migrating -> bulkMigrateJob?.cancel()
            else -> Unit
        }
    }

    private fun withNeoNexusTab(
        categories: List<LibraryCategory>,
        tabName: String = state.value.collectionsTabName,
    ): List<LibraryCategory> {
        val cleaned = categories.filterNot { it.id == LibraryCategoryDefaults.NEONEXUS_CATEGORY_ID }
        return cleaned + LibraryCategory(
            id = LibraryCategoryDefaults.NEONEXUS_CATEGORY_ID,
            name = NeoNexusPackEngine.normalizeTabName(tabName),
            isSystem = true,
            readType = null,
        )
    }

    private fun readCategoriesAndAssignmentsFromStore(): Pair<List<LibraryCategory>, Map<Int, Set<Int>>> {
        val cats = LibraryCategoryStoreHelper.mergeAndOrderCategories(
            customJson = getKey<String>(DOWNLOAD_SETTINGS, LIBRARY_CUSTOM_CATEGORIES, "[]"),
            orderJson = getKey<String>(DOWNLOAD_SETTINGS, LIBRARY_CATEGORIES_ORDER, "[]"),
        )
        val assigns = LibraryCategoryStoreHelper.deserializeAssignments(
            getKey<String>(DOWNLOAD_SETTINGS, LIBRARY_CATEGORY_ASSIGNMENTS, "{}")
        )
        return cats to assigns
    }

    private fun pruneOrphanBookmarkLocked(id: Int, assignments: Map<Int, Set<Int>>) {
        val hasReadState = ReadType.fromSpinner(getKey<Int>(RESULT_BOOKMARK_STATE, id.toString())) != ReadType.NONE
        if (!hasReadState && !LibraryCategoryStoreHelper.isNovelReferencedInCategories(assignments, id)) {
            removeKey(RESULT_BOOKMARK, id.toString())
        }
    }

    private suspend fun saveCategoriesAndRebuildLocked(
        categories: List<LibraryCategory>,
        assignments: Map<Int, Set<Int>>,
    ) {
        val baseCategories = categories.filterNot { it.id == LibraryCategoryDefaults.NEONEXUS_CATEGORY_ID }
        val displayedCategories = withNeoNexusTab(baseCategories)
        val assignedIds = assignments.values.flatten().toSet()

        val refreshedBookmarks: Pair<MutableMap<Int, MutableMap<Int, ImmutableSearchResponse>>, MutableMap<Int, ImmutableSearchResponse>> =
            withContext(Dispatchers.IO) {
                setKey(
                    DOWNLOAD_SETTINGS,
                    LIBRARY_CUSTOM_CATEGORIES,
                    LibraryCategoryStoreHelper.serializeCustomCategories(baseCategories),
                )
                setKey(
                    DOWNLOAD_SETTINGS,
                    LIBRARY_CATEGORIES_ORDER,
                    LibraryCategoryStoreHelper.serializeOrder(baseCategories),
                )
                setKey(
                    DOWNLOAD_SETTINGS,
                    LIBRARY_CATEGORY_ASSIGNMENTS,
                    LibraryCategoryStoreHelper.serializeAssignments(assignments),
                )
                loadBookmarkMapsFromStore(assignedIds)
            }

        stateMutex.withLock {
            bookmarkMaps = refreshedBookmarks.first
            customFallbackBookmarks = refreshedBookmarks.second
            categoryAssignmentsMap = assignments
        }
        val persistentAssignments = assignments.mapValues { it.value.toPersistentSet() }.toPersistentMap()
        updateState {
            val clampedPage = activePage.coerceIn(0, (displayedCategories.size - 1).coerceAtLeast(0))
            copy(
                categories = displayedCategories.toPersistentList(),
                categoryAssignments = persistentAssignments,
                activePage = clampedPage,
            )
        }
        rebuildPagesLocked()
    }

    private fun loadBookmarkMapsFromStore(
        assignedIds: Set<Int>,
    ): Pair<MutableMap<Int, MutableMap<Int, ImmutableSearchResponse>>, MutableMap<Int, ImmutableSearchResponse>> {
        val loadedBookmarks: MutableMap<Int, MutableMap<Int, ImmutableSearchResponse>> = hashMapOf(
            ReadType.PLAN_TO_READ.prefValue to hashMapOf(),
            ReadType.DROPPED.prefValue to hashMapOf(),
            ReadType.COMPLETED.prefValue to hashMapOf(),
            ReadType.ON_HOLD.prefValue to hashMapOf(),
            ReadType.READING.prefValue to hashMapOf(),
        )
        val keys = getKeys(RESULT_BOOKMARK_STATE)
        val loadedIds = hashSetOf<Int>()
        for (key in keys ?: emptyList()) {
            runCatching {
                val type = getKey<Int>(key) ?: return@runCatching
                val id = key.replaceFirst(RESULT_BOOKMARK_STATE, RESULT_BOOKMARK)
                val cached = getKey<ResultCached>(id) ?: return@runCatching
                loadedBookmarks[type]?.put(cached.id, ImmutableSearchResponse.from(cached))
                loadedIds.add(cached.id)
            }
        }
        val loadedFallbacks = hashMapOf<Int, ImmutableSearchResponse>()
        for (assignedId in assignedIds) {
            if (assignedId in loadedIds) continue
            runCatching {
                val cached = getKey<ResultCached>(RESULT_BOOKMARK, assignedId.toString()) ?: return@runCatching
                loadedFallbacks[assignedId] = ImmutableSearchResponse.from(cached)
            }
        }
        return loadedBookmarks to loadedFallbacks
    }

    private fun buildAllItemsLookup(): Map<Int, ImmutableSearchResponse> {
        val merged = LinkedHashMap<Int, ImmutableSearchResponse>(
            downloadsMap.size + customFallbackBookmarks.size + 64
        )
        merged.putAll(customFallbackBookmarks)
        for (bm in bookmarkMaps.values) {
            merged.putAll(bm)
        }
        // Prefer download map item when present so download progress state stays attached.
        merged.putAll(downloadsMap)
        return merged
    }

    private suspend fun rebuildPagesLocked() = withContext(Dispatchers.Default) {
        stateMutex.withLock {
            val current = state.value
            val allLookup = buildAllItemsLookup()
            val sources = allLookup.values
                .map { it.apiName }
                .filter { it.isNotBlank() }
                .distinct()
                .sorted()
                .toPersistentList()

            val builtPages = current.categories.mapIndexed { index, category ->
                if (category.id == LibraryCategoryDefaults.NEONEXUS_CATEGORY_ID) {
                    return@mapIndexed ImmutableSearchList()
                }
                val rawMap: Map<Int, ImmutableSearchResponse> = when {
                    category.id == LibraryCategoryDefaults.DOWNLOADS_CATEGORY_ID -> downloadsMap
                    category.isSystem -> bookmarkMaps[category.id].orEmpty()
                    else -> {
                        val ids = categoryAssignmentsMap[category.id].orEmpty()
                        buildMap {
                            for (id in ids) {
                                allLookup[id]?.let { put(id, it) }
                            }
                        }
                    }
                }
                val filteredValues = LibraryCategoryStoreHelper.applyQuickAndSourceFilters(
                    items = rawMap.values.toList(),
                    quickFilter = current.quickFilter,
                    sourceFilter = current.sourceFilter,
                )
                val filteredMap = filteredValues
                    .mapNotNull { resp -> resp.id?.let { it to resp } }
                    .toMap()
                    .toPersistentMap()

                ImmutableSearchList.new(
                    filteredMap,
                    current.query,
                    if (index == 0) current.downloadSortingMethod else current.bookmarkSortingMethod,
                )
            }.toPersistentList()

            val nextSource = current.sourceFilter?.takeIf { it in sources }
            updateState {
                copy(
                    pages = builtPages,
                    availableSources = sources,
                    sourceFilter = nextSource,
                )
            }
        }
    }

    private fun onRefreshingChanged(item: BookDownloader2.RefreshQuery) = viewModelScope.launch {
        updateState {
            if (item.page !in pages.indices) return@updateState this
            copy(
                pages = pages.toMutableList().apply {
                    set(item.page, get(item.page).update(item.id) { copy(generating = item.refreshing) })
                }.toPersistentList()
            )
        }
    }

    private fun onCategoriesChanged(ignored: Unit) = viewModelScope.launch {
        librarySyncMutex.withLock {
            reloadBookmarksAndCategoriesLocked()
        }
    }

    private suspend fun reloadBookmarksAndCategoriesLocked() = withContext(Dispatchers.IO) {
        val (savedCategories, savedAssignments) = readCategoriesAndAssignmentsFromStore()
        val assignedIds = savedAssignments.values.flatten().toSet()
        val (loadedBookmarks, loadedFallbacks) = loadBookmarkMapsFromStore(assignedIds)
        val loadedPacks = BaseApplication.context?.let { NeoNexusPackStore.syncPacksWithLiveProgress(it) }

        stateMutex.withLock {
            bookmarkMaps = loadedBookmarks
            customFallbackBookmarks = loadedFallbacks
            categoryAssignmentsMap = savedAssignments
        }
        val persistentAssignments = savedAssignments.mapValues { it.value.toPersistentSet() }.toPersistentMap()
        val displayedCategories = withNeoNexusTab(savedCategories)
        updateState {
            val clampedPage = activePage.coerceIn(0, (displayedCategories.size - 1).coerceAtLeast(0))
            copy(
                categories = displayedCategories.toPersistentList(),
                categoryAssignments = persistentAssignments,
                neoNexusPacks = loadedPacks?.toPersistentList() ?: neoNexusPacks,
                activePage = clampedPage,
            )
        }
        rebuildPagesLocked()
    }

    private fun onBookmarkChanged(id: Int) = viewModelScope.launch {
        librarySyncMutex.withLock {
            val loaded = withContext(Dispatchers.IO) {
                val r = getKey<ResultCached>(RESULT_BOOKMARK, id.toString())
                val s = getKey<Int>(RESULT_BOOKMARK_STATE, id.toString())
                val (cats, assigns) = readCategoriesAndAssignmentsFromStore()
                Pair(Pair(r, s), Pair(cats, assigns))
            }
            val typedResult = loaded.first.first
            val typedState = loaded.first.second
            val typedCategories = loaded.second.first
            val typedAssignments = loaded.second.second

            stateMutex.withLock {
                categoryAssignmentsMap = typedAssignments
                for (map in bookmarkMaps.values) {
                    map.remove(id)
                }
                val inCustomFolder = typedAssignments.values.any { id in it }
                if (typedResult != null) {
                    val readType = ReadType.fromSpinner(typedState)
                    val response = ImmutableSearchResponse.from(typedResult)
                    if (readType != ReadType.NONE) {
                        bookmarkMaps.getOrPut(readType.prefValue) { hashMapOf() }[id] = response
                        customFallbackBookmarks.remove(id)
                    } else if (inCustomFolder) {
                        customFallbackBookmarks[id] = response
                    } else {
                        customFallbackBookmarks.remove(id)
                    }
                } else {
                    customFallbackBookmarks.remove(id)
                }
            }
            val persistentAssignments = typedAssignments.mapValues { it.value.toPersistentSet() }.toPersistentMap()
            val displayedCategories = withNeoNexusTab(typedCategories)
            updateState {
                val clampedPage = activePage.coerceIn(0, (displayedCategories.size - 1).coerceAtLeast(0))
                copy(
                    categories = displayedCategories.toPersistentList(),
                    categoryAssignments = persistentAssignments,
                    activePage = clampedPage,
                )
            }
            rebuildPagesLocked()
        }
    }

    private fun readEpub(response: ImmutableSearchResponse) = viewModelScope.launch {
        val id = response.id ?: return@launch
        try {
            BookReader.readEpub(response, generating = {
                updateGeneratingFlag(id, true)
            })
        } finally {
            updateGeneratingFlag(id, false)
        }
    }

    private fun streamEpub(response: ImmutableSearchResponse) = viewModelScope.launch {
        val id = response.id ?: return@launch
        try {
            BookReader.streamRead(response, generating = {
                updateGeneratingFlag(id, true)
            })
        } finally {
            updateGeneratingFlag(id, false)
        }
    }

    private fun updateGeneratingFlag(id: Int, generating: Boolean) {
        updateState {
            if (pages.isEmpty()) return@updateState this
            val firstPage = pages[0]
            if (!firstPage.data.containsKey(id)) return@updateState this
            copy(
                pages = pages.toMutableList().apply {
                    set(0, firstPage.update(id) { copy(generating = generating) })
                }.toPersistentList()
            )
        }
    }

    private fun resultAction(action: SearchResponseAction) {
        when (action.operation) {
            SearchResponseOperation.Read -> readEpub(action.response)
            SearchResponseOperation.Open, SearchResponseOperation.NoOp -> action.doAction()
            SearchResponseOperation.Stream -> streamEpub(action.response)
            SearchResponseOperation.AskDelete -> {
                if (action.response.downloadState != null) {
                    updateState { copy(dialog = DownloadDialog.DeleteItem(action.response)) }
                } else {
                    updateState { copy(dialog = DownloadDialog.DeleteBookmark(action.response)) }
                }
            }

            SearchResponseOperation.Delete -> {
                val id = action.response.id ?: return
                if (action.response.downloadState != null) {
                    viewModelScope.launch { BookDownloader.delete(id) }
                } else {
                    viewModelScope.launch {
                        librarySyncMutex.withLock {
                            val activeCategory = state.value.categories.getOrNull(state.value.activePage)
                            var (_, assignments) = readCategoriesAndAssignmentsFromStore()
                            withContext(Dispatchers.IO) {
                                if (activeCategory != null && !activeCategory.isSystem) {
                                    assignments = LibraryCategoryStoreHelper.setNovelCategoryMembership(
                                        assignments,
                                        listOf(id),
                                        activeCategory.id,
                                        false,
                                    )
                                    setKey(
                                        DOWNLOAD_SETTINGS,
                                        LIBRARY_CATEGORY_ASSIGNMENTS,
                                        LibraryCategoryStoreHelper.serializeAssignments(assignments),
                                    )
                                    pruneOrphanBookmarkLocked(id, assignments)
                                } else {
                                    removeKey(RESULT_BOOKMARK_STATE, id.toString())
                                    pruneOrphanBookmarkLocked(id, assignments)
                                }
                            }
                            reloadBookmarksAndCategoriesLocked()
                        }
                    }
                }
            }

            SearchResponseOperation.Metadata -> action.doAction()
            SearchResponseOperation.Download -> {
                BookDownloader.download(
                    response = action.response,
                    bookPackage = BookDownloadPackage.AfterOffset(
                        offset = action.response.downloadState?.downloadOffset ?: 0
                    )
                )
            }

            SearchResponseOperation.Pause -> {
                val id = action.response.id ?: return
                BookNotifications.notify(id, BookAction.Pause)
            }

            SearchResponseOperation.Resume -> {
                val id = action.response.id ?: return
                BookNotifications.notify(id, BookAction.Resume)
            }

            SearchResponseOperation.Stop -> {
                val id = action.response.id ?: return
                BookNotifications.notify(id, BookAction.Stop)
            }
        }
    }

    fun refreshPage(page: Int) {
        val pageData = state.value.pages.getOrNull(page) ?: return
        BookDownloader.refreshBookmarks(
            data = BookRefreshListPayload(
                responses = pageData.sorted.mapNotNull { pageData.data[it] }.toPersistentList(),
                page = page,
            )
        )
    }

    suspend fun refreshDownloads() = withContext(Dispatchers.Default) {
        val progressState = state.value
        val downloadPage = progressState.pages.getOrNull(0) ?: return@withContext

        val values = downloadPage.sorted.mapNotNull { index -> downloadPage.data[index] }.filter { card ->
            val notImported = !card.isImported && card.apiName != IMPORT_SOURCE_PDF
            val downloadState = card.downloadState ?: return@filter false
            val canDownload = (card.downloadPercentage ?: return@filter false) > 0.9f
            val notDownloading = downloadState.downloadStatus != BookDownloadStatus.Downloading
            notImported && canDownload && notDownloading
        }

        BookDownloader.downloadList(
            payload = BookDownloadListPayload(
                payloads = values.map { response ->
                    BookDownloadPayload(
                        response = response,
                        bookPackage = BookDownloadPackage.AfterOffset(
                            response.downloadState?.downloadOffset ?: 0
                        )
                    )
                }.toPersistentList()
            ),
        )
    }

    init {
        viewModelScope.launch {
            searchPipe.launch { newQuery ->
                updateState { copy(query = newQuery) }
                rebuildPagesLocked()
            }
        }
        viewModelScope.launch {
            loadAll()
        }
        BookState.onRemoved += this::onDownloadRemoved
        BookState.onStatusChanged += this::onDownloadAdded
        BookState.onDataRefreshed += this::onBookStateRefreshed

        BookDownloader2.bookmarkChanged += this::onBookmarkChanged
        BookDownloader2.categoriesChanged += this::onCategoriesChanged
        BookDownloader2.refreshingChanged += this::onRefreshingChanged
        BookDownloader2.chapterReadChanged += this::onChapterChanged
        BookDownloader2.openChanged += this::onOpen
    }

    override fun onCleared() {
        bulkSearchJob?.cancel()
        bulkMigrateJob?.cancel()
        BookState.onRemoved -= this::onDownloadRemoved
        BookState.onStatusChanged -= this::onDownloadAdded
        BookState.onDataRefreshed -= this::onBookStateRefreshed

        BookDownloader2.bookmarkChanged -= this::onBookmarkChanged
        BookDownloader2.categoriesChanged -= this::onCategoriesChanged
        BookDownloader2.refreshingChanged -= this::onRefreshingChanged
        BookDownloader2.chapterReadChanged -= this::onChapterChanged
        BookDownloader2.openChanged -= this::onOpen
    }

    fun onOpen(id: Int) {
        viewModelScope.launch {
            var changed = false
            var matchedTitle: String? = null
            stateMutex.withLock {
                downloadsMap[id]?.let { existing ->
                    matchedTitle = existing.name
                    downloadsMap = downloadsMap.toMutableMap().apply {
                        put(
                            id,
                            existing.copy(
                                lastChaptersRead = ImmutableSearchResponse.lastChaptersRead(existing.name, id),
                                chaptersRead = ImmutableSearchResponse.chaptersRead(id),
                                timeOfPageOpened = ImmutableSearchResponse.timeOfPageOpened(id),
                                epubSize = ImmutableSearchResponse.epubSize(id),
                            )
                        )
                    }
                    changed = true
                }
                for (bm in bookmarkMaps.values) {
                    bm[id]?.let { existing ->
                        if (matchedTitle == null) matchedTitle = existing.name
                        bm[id] = existing.copy(
                            lastChaptersRead = ImmutableSearchResponse.lastChaptersRead(existing.name, id),
                            chaptersRead = ImmutableSearchResponse.chaptersRead(id),
                            timeOfPageOpened = ImmutableSearchResponse.timeOfPageOpened(id),
                            epubSize = ImmutableSearchResponse.epubSize(id),
                        )
                        changed = true
                    }
                }
                customFallbackBookmarks[id]?.let { existing ->
                    if (matchedTitle == null) matchedTitle = existing.name
                    customFallbackBookmarks[id] = existing.copy(
                        lastChaptersRead = ImmutableSearchResponse.lastChaptersRead(existing.name, id),
                        chaptersRead = ImmutableSearchResponse.chaptersRead(id),
                        timeOfPageOpened = ImmutableSearchResponse.timeOfPageOpened(id),
                        epubSize = ImmutableSearchResponse.epubSize(id),
                    )
                    changed = true
                }
            }
            if (changed) rebuildPagesLocked()
            val ctx = BaseApplication.context
            if (ctx != null) {
                val hasPackMatch = state.value.neoNexusPacks.any { pack ->
                    pack.novels.any { NeoNexusPackEngine.canonicalNovelId(it) == id }
                }
                if (hasPackMatch) {
                    val synced = withContext(Dispatchers.IO) {
                        if (NeoNexusPackStore.syncBookProgress(ctx, id, matchedTitle.orEmpty())) {
                            NeoNexusPackStore.loadPacks(ctx)
                        } else {
                            null
                        }
                    }
                    if (synced != null) {
                        updateState { copy(neoNexusPacks = synced.toPersistentList()) }
                    }
                }
            }
        }
    }

    fun onChapterChanged(name: String) {
        viewModelScope.launch {
            var changed = false
            stateMutex.withLock {
                downloadsMap.filter { it.value.name.equals(name, ignoreCase = true) }.takeIf { it.isNotEmpty() }?.let { matches ->
                    val mutable = downloadsMap.toMutableMap()
                    for ((id, item) in matches) {
                        mutable[id] = item.copy(
                            lastChaptersRead = maxOf(
                                ImmutableSearchResponse.lastChaptersRead(name, id),
                                ImmutableSearchResponse.lastChaptersRead(item.name, id),
                            ),
                            chaptersRead = ImmutableSearchResponse.chaptersRead(id),
                            timeOfPageOpened = ImmutableSearchResponse.timeOfPageOpened(id),
                            epubSize = ImmutableSearchResponse.epubSize(id),
                        )
                    }
                    downloadsMap = mutable
                    changed = true
                }
                for (bm in bookmarkMaps.values) {
                    for ((id, item) in bm.filter { it.value.name.equals(name, ignoreCase = true) }) {
                        bm[id] = item.copy(
                            lastChaptersRead = maxOf(
                                ImmutableSearchResponse.lastChaptersRead(name, id),
                                ImmutableSearchResponse.lastChaptersRead(item.name, id),
                            ),
                            chaptersRead = ImmutableSearchResponse.chaptersRead(id),
                            timeOfPageOpened = ImmutableSearchResponse.timeOfPageOpened(id),
                            epubSize = ImmutableSearchResponse.epubSize(id),
                        )
                        changed = true
                    }
                }
                for ((id, item) in customFallbackBookmarks.filter { it.value.name.equals(name, ignoreCase = true) }) {
                    customFallbackBookmarks[id] = item.copy(
                        lastChaptersRead = maxOf(
                            ImmutableSearchResponse.lastChaptersRead(name, id),
                            ImmutableSearchResponse.lastChaptersRead(item.name, id),
                        ),
                        chaptersRead = ImmutableSearchResponse.chaptersRead(id),
                        timeOfPageOpened = ImmutableSearchResponse.timeOfPageOpened(id),
                        epubSize = ImmutableSearchResponse.epubSize(id),
                    )
                    changed = true
                }
            }
            if (changed) rebuildPagesLocked()

            val ctx = BaseApplication.context
            if (ctx != null && name.isNotBlank()) {
                val matchingEntry = state.value.neoNexusPacks.asSequence()
                    .flatMap { it.novels.asSequence() }
                    .firstOrNull { it.name.equals(name, ignoreCase = true) }
                if (matchingEntry != null) {
                    val synced = withContext(Dispatchers.IO) {
                        val id = NeoNexusPackEngine.canonicalNovelId(matchingEntry)
                        if (NeoNexusPackStore.syncBookProgress(ctx, id, matchingEntry.name)) {
                            NeoNexusPackStore.loadPacks(ctx)
                        } else {
                            null
                        }
                    }
                    if (synced != null) {
                        updateState { copy(neoNexusPacks = synced.toPersistentList()) }
                    }
                }
            }
        }
    }

    fun onDownloadAdded(item: BookStateChanged) = viewModelScope.launch {
        stateMutex.withLock {
            val prev = downloadsMap[item.id]
            val updated = if (prev != null) {
                item.response.copy(
                    timeOfPageOpened = prev.timeOfPageOpened,
                    randomUuid = prev.randomUuid,
                    loadData = null,
                )
            } else {
                item.response.copy(loadData = null)
            }
            downloadsMap = downloadsMap.toMutableMap().apply { put(item.id, updated) }
        }
        rebuildPagesLocked()
    }

    fun onDownloadRemoved(id: Int) = viewModelScope.launch {
        stateMutex.withLock {
            downloadsMap = downloadsMap.toMutableMap().apply { remove(id) }
        }
        rebuildPagesLocked()
    }

    private fun onBookStateRefreshed(ignored: Unit) {
        viewModelScope.launch {
            loadAll()
        }
    }

    suspend fun loadAll() = librarySyncMutex.withLock {
        withContext(Dispatchers.Default) {
            val downloadSortingMethod = appSettings.downloads.downloadSortingMethod.get()
            val regularSortingMethod = appSettings.downloads.bookmarkSortingMethod.get()
            val quickFilter = LibraryQuickFilter.from(appSettings.downloads.quickFilter.get())
            val collectionsTabName = BaseApplication.context?.let { NeoNexusPackStore.loadTabName(it) }
                ?: NeoNexusPackEngine.DEFAULT_TAB_NAME
            val savedNeoNexusPacks = BaseApplication.context?.let {
                NeoNexusPackStore.syncPacksWithLiveProgress(it)
            }.orEmpty()
            val savedNeoNexusColumns = BaseApplication.context?.let { NeoNexusPackStore.loadColumns(it) }
                ?: NeoNexusPackEngine.DEFAULT_COLUMNS
            val (rawCategories, rawAssignments) = readCategoriesAndAssignmentsFromStore()
            val (dedupedCats, dedupedAssign) = NeoNexusPackEngine.deduplicateExclusiveCustomCategories(
                categories = rawCategories,
                assignments = rawAssignments,
                packs = savedNeoNexusPacks,
            )
            if (dedupedCats != rawCategories || dedupedAssign != rawAssignments) {
                setKey(
                    DOWNLOAD_SETTINGS,
                    LIBRARY_CUSTOM_CATEGORIES,
                    LibraryCategoryStoreHelper.serializeCustomCategories(dedupedCats),
                )
                setKey(
                    DOWNLOAD_SETTINGS,
                    LIBRARY_CATEGORIES_ORDER,
                    LibraryCategoryStoreHelper.serializeOrder(dedupedCats),
                )
                setKey(
                    DOWNLOAD_SETTINGS,
                    LIBRARY_CATEGORY_ASSIGNMENTS,
                    LibraryCategoryStoreHelper.serializeAssignments(dedupedAssign),
                )
            }
            val savedCategories = withNeoNexusTab(dedupedCats, tabName = collectionsTabName)
            val savedAssignments = dedupedAssign
            val page = appSettings.downloads.currentPage.get()
                .coerceIn(0, (savedCategories.size - 1).coerceAtLeast(0))

            val assignedIds = savedAssignments.values.flatten().toSet()
            val (loadedBookmarks, loadedCustomFallbacks) = loadBookmarkMapsFromStore(assignedIds)

            val loadedDownloads = setupMutex.withLock {
                BookState.currentStatusMap.entries.associate { it.key to it.value.response }
            }

            stateMutex.withLock {
                downloadsMap = loadedDownloads
                bookmarkMaps = loadedBookmarks
                customFallbackBookmarks = loadedCustomFallbacks
                categoryAssignmentsMap = savedAssignments
            }

            val persistentAssignments = savedAssignments.mapValues { it.value.toPersistentSet() }.toPersistentMap()
            updateState {
                copy(
                    query = "",
                    categories = savedCategories.toPersistentList(),
                    categoryAssignments = persistentAssignments,
                    neoNexusPacks = savedNeoNexusPacks.toPersistentList(),
                    neoNexusColumns = savedNeoNexusColumns,
                    collectionsTabName = collectionsTabName,
                    bookmarkSortingMethod = regularSortingMethod,
                    downloadSortingMethod = downloadSortingMethod,
                    quickFilter = quickFilter,
                    activePage = page,
                )
            }
            rebuildPagesLocked()
        }
    }
}