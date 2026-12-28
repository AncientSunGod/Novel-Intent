package com.lagradost.quicknovel.ui.result

import android.os.Bundle
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lagradost.cloudstream4.AppSettings
import com.lagradost.cloudstream4.state.ActionHandler
import com.lagradost.cloudstream4.state.DefaultEffectContainer
import com.lagradost.cloudstream4.state.DefaultStateContainer
import com.lagradost.cloudstream4.state.EffectContainer
import com.lagradost.cloudstream4.state.StateContainer
import com.lagradost.quicknovel.APIRepository
import com.lagradost.quicknovel.BaseApplication
import com.lagradost.quicknovel.BaseApplication.Companion.getKey
import com.lagradost.quicknovel.BaseApplication.Companion.getKeys
import com.lagradost.quicknovel.BaseApplication.Companion.removeKey
import com.lagradost.quicknovel.BaseApplication.Companion.setKey
import com.lagradost.quicknovel.BookDownloader2
import com.lagradost.quicknovel.CommonActivity.activity
import com.lagradost.quicknovel.DOWNLOAD_SETTINGS
import com.lagradost.quicknovel.DOWNLOAD_EPUB_LAST_ACCESS
import com.lagradost.quicknovel.EPUB_BITSET_POSITION
import com.lagradost.quicknovel.EPUB_CURRENT_POSITION
import com.lagradost.quicknovel.EPUB_CURRENT_POSITION_CHAPTER
import com.lagradost.quicknovel.EPUB_CURRENT_POSITION_READ_AT
import com.lagradost.quicknovel.EPUB_CURRENT_POSITION_SCROLL_CHAR
import com.lagradost.quicknovel.EPUB_CURRENT_VISUAL_POSITION
import com.lagradost.quicknovel.ErrorLoadingException
import com.lagradost.quicknovel.HISTORY_FOLDER
import com.lagradost.quicknovel.LIBRARY_CATEGORIES_ORDER
import com.lagradost.quicknovel.LIBRARY_CATEGORY_ASSIGNMENTS
import com.lagradost.quicknovel.LIBRARY_CUSTOM_CATEGORIES
import com.lagradost.quicknovel.R
import com.lagradost.quicknovel.RESULT_BOOKMARK
import com.lagradost.quicknovel.RESULT_BOOKMARK_STATE
import com.lagradost.quicknovel.downloader.BookAction
import com.lagradost.quicknovel.downloader.BookDownloadPackage
import com.lagradost.quicknovel.downloader.BookDownloadPackage.*
import com.lagradost.quicknovel.downloader.BookDownloader
import com.lagradost.quicknovel.downloader.BookNotifications
import com.lagradost.quicknovel.downloader.BookReader
import com.lagradost.quicknovel.downloader.BookReader.streamReadChapters
import com.lagradost.quicknovel.downloader.BookState
import com.lagradost.quicknovel.downloader.BookStateChanged
import com.lagradost.quicknovel.mvvm.logError
import com.lagradost.quicknovel.updates.FollowedNovel
import com.lagradost.quicknovel.updates.UpdateCenterStore
import com.lagradost.quicknovel.ui.ReadType
import com.lagradost.quicknovel.ui.common.ChapterFilterMethodType
import com.lagradost.quicknovel.ui.common.ChapterSortingMethodType
import com.lagradost.quicknovel.ui.common.FilterChapters
import com.lagradost.quicknovel.ui.common.ImmutableChapterData
import com.lagradost.quicknovel.ui.common.ImmutableChapterList
import com.lagradost.quicknovel.ui.common.ImmutableReview
import com.lagradost.quicknovel.ui.common.ImmutableSearchResponse
import com.lagradost.quicknovel.ui.common.SearchResponseAction
import com.lagradost.quicknovel.ui.common.SearchResponseOperation
import com.lagradost.quicknovel.ui.download.LibraryCategory
import com.lagradost.quicknovel.ui.download.LibraryCategoryStoreHelper
import com.lagradost.quicknovel.ui.download.NeoNexusPackEngine
import com.lagradost.quicknovel.ui.download.NeoNexusPackStore
import com.lagradost.quicknovel.ui.result.ResultDialog.Bookmark
import com.lagradost.quicknovel.ui.result.ResultPageEffect.Error
import com.lagradost.quicknovel.ui.result.ResultPageEffect.Toast
import com.lagradost.quicknovel.util.Apis.Companion.resolveRepository
import com.lagradost.quicknovel.util.MigrationCandidate
import com.lagradost.quicknovel.util.ProviderMigrationHelper
import com.lagradost.quicknovel.util.ResultCached
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.PersistentSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.collections.immutable.toPersistentSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.BitSet
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeoutException

@Immutable
data class ResultState(
    val loadUrl: String = "",
    val response: ImmutableSearchResponse? = null,
    val chapters: ImmutableChapterList? = null,
    val responseError: Throwable? = null,
    val loadingResponse: Boolean = true,
    val reviews: ResultReviewState = ResultReviewState(),
    val bookmark: ReadType = ReadType.NONE,
    val customCategories: PersistentList<LibraryCategory> = persistentListOf(),
    val assignedCategoryIds: PersistentSet<Int> = persistentSetOf(),
    val isFollowed: Boolean = false,
    val followedNovel: FollowedNovel? = null,
    val isCheckingUpdate: Boolean = false,
    val dialog: ResultDialog? = null,
    val api: APIRepository?,
)

@Immutable
sealed class ResultDialog {
    data class Bookmark(
        val selected: ReadType,
        val customCategories: PersistentList<LibraryCategory> = persistentListOf(),
        val assignedCategoryIds: PersistentSet<Int> = persistentSetOf(),
    ) : ResultDialog()
    data class DeleteItem(val item: ImmutableSearchResponse) : ResultDialog()
    data class Migrate(
        val sourceTitle: String,
        val sourceApiName: String,
        val sourceUrl: String,
        val sourceId: Int?,
        val query: String,
        val selectedProviderFilter: String? = null,
        val availableProviders: PersistentList<String> = persistentListOf(),
        val candidates: PersistentList<MigrationCandidate> = persistentListOf(),
        val isSearching: Boolean = false,
        val isMigrating: Boolean = false,
        val migratingUrl: String? = null,
        val removeOldSource: Boolean = true,
        val error: String? = null,
    ) : ResultDialog()
    data class UpdateTracker(
        val novel: FollowedNovel,
        val isChecking: Boolean = false,
        val statusMessage: String? = null,
    ) : ResultDialog()
}


@Immutable
data class ResultReviewState(
    val loading: Boolean = false,
    val page: Int = 0,
    val error: Throwable? = null,
    val items: PersistentList<ImmutableReview> = persistentListOf(),
)

enum class ChapterOperation {
    Stream,
    Download,
}

@Immutable
sealed class ResultPageAction {
    data class SetBookmark(val type: ReadType) : ResultPageAction()
    data class ToggleCategory(val categoryId: Int, val assigned: Boolean) : ResultPageAction()
    data class CreateAndAssignCategory(val name: String) : ResultPageAction()
    object OpenBookmark : ResultPageAction()
    object OpenMigrate : ResultPageAction()
    data class SearchMigrationCandidates(
        val query: String,
        val providerFilter: String? = null,
    ) : ResultPageAction()
    data class ToggleMigrateRemoveOld(val removeOld: Boolean) : ResultPageAction()
    data class PerformMigration(val candidate: MigrationCandidate) : ResultPageAction()
    object ToggleFollow : ResultPageAction()
    object OpenUpdateTracker : ResultPageAction()
    object CheckUpdateNow : ResultPageAction()
    data class SetFollowNotifications(val enabled: Boolean) : ResultPageAction()
    object UnfollowNovel : ResultPageAction()
    object DismissDialog : ResultPageAction()
    object ExpandReviews : ResultPageAction()
    object Reload : ResultPageAction()
    data class ResultAction(val action: SearchResponseAction) : ResultPageAction()
    data class ChapterAction(
        val response: ImmutableSearchResponse,
        val chapter: ImmutableChapterData,
        val operation: ChapterOperation
    ) : ResultPageAction()

    data class SetChapterFilterMethod(val data: PersistentSet<ChapterFilterMethodType>) :
        ResultPageAction()

    data class SetChapterFilterQuery(val query: String) :
        ResultPageAction()

    data class SetChapterSort(val sortingMethodType: ChapterSortingMethodType) :
        ResultPageAction()

    data class SelectChapters(val newSelection: BitSet) : ResultPageAction()
    data class MarkSelection(
        val response: ImmutableSearchResponse,
        val selection: BitSet, val setToRead: Boolean
    ) :
        ResultPageAction()

    data class DownloadSelection(
        val response: ImmutableSearchResponse,
        val selection: BitSet
    ) : ResultPageAction()

    data class DownloadOffset(
        val response: ImmutableSearchResponse,
        val offset: Int
    ) : ResultPageAction()
}

@Immutable
sealed class ResultPageEffect {
    data class Toast(val text: Int) : ResultPageEffect()
    data class ToastText(val text: String) : ResultPageEffect()
    data class OpenNovel(val url: String, val apiName: String) : ResultPageEffect()
    data class Error(val t: Throwable) : ResultPageEffect()
}

class ResultViewModel2(
    val appSettings: AppSettings,
    val api: APIRepository?,
    val url: String,
    initializer: ImmutableSearchResponse?,
    /** Should we load from the api? */
    loadData: Boolean = true,
    /** Is this loading from the start? */
    loadingResponse: Boolean = true,
    val fallbackApiName: String = api?.name.orEmpty(),
) : ViewModel(), ActionHandler<ResultPageAction>,
    StateContainer<ResultState> by DefaultStateContainer(
        initialState = ResultState(
            loadingResponse = loadingResponse,
            response = initializer?.let { response ->
                if (response.id != null && response.downloadState == null) {
                    response.copy(
                        downloadState = ImmutableSearchResponse.downloadState(response.id)
                    )
                } else {
                    response
                }
            },
            bookmark = initializer?.id?.let { getBookmarkState(it) } ?: ReadType.NONE,
            customCategories = getCustomCategories().toPersistentList(),
            assignedCategoryIds = initializer?.id?.let { getAssignedCategoryIds(it).toPersistentSet() }
                ?: persistentSetOf(),
            chapters = newChaptersList(initializer, appSettings),
            api = api,
            loadUrl = url
        )
    ),
    EffectContainer<ResultPageEffect> by DefaultEffectContainer() {
    companion object {
        fun newChaptersList(
            initializer: ImmutableSearchResponse?,
            settings: AppSettings
        ): ImmutableChapterList? {
            val chapters = initializer?.loadData?.chapters ?: return null
            val id = initializer.id ?: return null

            /*val method = ChapterSortingMethodType.from(
                getKey<Int>(RESULT_SORTING_METHOD, id.toString()) ?: DEFAULT_SORT
            )*/

            val downloaded =
                BookState.downloadStatus(id)?.downloadState?.downloadedChapters ?: BitSet()
            val read = ImmutableSearchResponse.chaptersRead(id)

            return ImmutableChapterList.from(
                chapters = chapters,
                sortBy = settings.results.sortingMethod.get(),
                filteredBy = FilterChapters(
                    downloaded = downloaded,
                    read = read,
                )
            )
        }

        fun resolveCachedInitializer(url: String, apiName: String?): ImmutableSearchResponse? {
            val normalizedTarget = url.trim().substringBefore("?").substringBefore("#").trimEnd('/')
            if (normalizedTarget.isEmpty()) return null
            val cachedMatch = sequence {
                getKeys(RESULT_BOOKMARK)?.forEach { key ->
                    getKey<ResultCached>(key)?.let { yield(it) }
                }
                getKeys(HISTORY_FOLDER)?.forEach { key ->
                    getKey<ResultCached>(key)?.let { yield(it) }
                }
            }.firstOrNull { cached ->
                val normCached = cached.source.trim().substringBefore("?").substringBefore("#").trimEnd('/')
                normCached == normalizedTarget && (
                    apiName.isNullOrBlank() ||
                        cached.apiName.equals(apiName, ignoreCase = true)
                    )
            }
            if (cachedMatch != null) {
                return ImmutableSearchResponse.from(cachedMatch)
            }
            val downloadMatch = BookState.currentStatusMap.values
                .asSequence()
                .map { it.response }
                .firstOrNull { resp ->
                    val normResp = resp.url.trim().substringBefore("?").substringBefore("#").trimEnd('/')
                    normResp == normalizedTarget && (
                        apiName.isNullOrBlank() ||
                            resp.apiName.equals(apiName, ignoreCase = true)
                        )
                }
            if (downloadMatch != null) {
                return downloadMatch
            }
            val appCtx = BaseApplication.context?.applicationContext ?: return null
            val packNovel = NeoNexusPackStore.findPackNovel(appCtx, url = url, apiName = apiName)
                ?: return null
            val cached = NeoNexusPackEngine.toResultCached(packNovel)
            return ImmutableSearchResponse.from(cached)
        }

        fun provideFactory(bundle: Bundle, settings: AppSettings) = viewModelFactory {
            initializer {
                val url = bundle.getString("url")!!
                val apiName = bundle.getString("apiName")!!
                val resolvedRepo = resolveRepository(apiName = apiName, url = url)
                val cachedInit = resolveCachedInitializer(url = url, apiName = apiName)
                ResultViewModel2(
                    api = resolvedRepo,
                    url = url,
                    initializer = cachedInit,
                    loadingResponse = true,
                    fallbackApiName = apiName,
                    appSettings = settings
                )
            }
        }

        fun getBookmarkState(id: Int): ReadType = ReadType.fromSpinner(
            getKey<Int>(
                RESULT_BOOKMARK_STATE, id.toString()
            )
        )

        fun getCustomCategories(): List<LibraryCategory> =
            LibraryCategoryStoreHelper.mergeAndOrderCategories(
                customJson = getKey<String>(DOWNLOAD_SETTINGS, LIBRARY_CUSTOM_CATEGORIES, "[]"),
                orderJson = getKey<String>(DOWNLOAD_SETTINGS, LIBRARY_CATEGORIES_ORDER, "[]"),
            ).filter { !it.isSystem }

        fun getAssignedCategoryIds(id: Int): Set<Int> {
            val assignments = LibraryCategoryStoreHelper.deserializeAssignments(
                getKey<String>(DOWNLOAD_SETTINGS, LIBRARY_CATEGORY_ASSIGNMENTS, "{}")
            )
            return assignments.filterValues { id in it }.keys
        }

        fun setBookmark(id: Int, response: ImmutableSearchResponse, type: ReadType) {
            val existing = getKey<ResultCached>(RESULT_BOOKMARK, id.toString())
            val assignedIds = getAssignedCategoryIds(id)
            if (ReadType.NONE == type) {
                removeKey(RESULT_BOOKMARK_STATE, id.toString())
                // Keep cached metadata if the novel is still inside any custom category folder.
                if (assignedIds.isEmpty()) {
                    removeKey(RESULT_BOOKMARK, id.toString())
                } else {
                    val merged = LibraryCategoryStoreHelper.mergeResultCached(existing, response.toResultCached(id))
                    setKey(RESULT_BOOKMARK, id.toString(), merged)
                }
            } else {
                setKey(
                    RESULT_BOOKMARK_STATE, id.toString(), type.prefValue
                )
                val merged = LibraryCategoryStoreHelper.mergeResultCached(existing, response.toResultCached(id))
                setKey(
                    RESULT_BOOKMARK, id.toString(), merged
                )
            }
            BookDownloader2.bookmarkChanged(id)
        }
    }

    private var activeApi: APIRepository? = api
    private var activeUrl: String = url
    private var activeFallbackApiName: String = fallbackApiName
    private var loadJob: Job? = null
    private var migrateSearchJob: Job? = null
    private var migratePerformJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val ctx = BaseApplication.context?.applicationContext
            val targetApi = activeApi?.name
            if (ctx != null && !targetApi.isNullOrBlank() && activeUrl.isNotBlank()) {
                val tracked = UpdateCenterStore.getFollowedNovel(ctx, targetApi, activeUrl)
                updateState { copy(isFollowed = tracked != null, followedNovel = tracked) }
            }
        }
        if (loadData) {
            loadJob = viewModelScope.launch {
                initLoad()
            }
        }

        BookState.onRemoved += this::onDownloadRemoved
        BookState.onStatusChanged += this::onDownloadChanged

        BookDownloader2.bookmarkChanged += this::onBookmarkChanged
        BookDownloader2.refreshingChanged += this::onRefreshingChanged
        BookDownloader2.chapterReadChanged += this::onChapterChanged
    }

    suspend fun initLoad(allowCache: Boolean = true) = withContext(Dispatchers.IO) {
        val targetUrl = activeUrl
        val targetFallbackApi = activeFallbackApiName
        val currentResponse = state.value.response ?: resolveCachedInitializer(url = targetUrl, apiName = targetFallbackApi)
        val repo = activeApi
        if (repo == null) {
            val missingName = targetFallbackApi.ifBlank { currentResponse?.apiName.orEmpty() }.ifBlank { "This source" }
            val missingError = ErrorLoadingException(
                "Source '$missingName' is not installed or unavailable. You can still view saved info or migrate to another source."
            )
            val id = currentResponse?.id
            updateState {
                copy(
                    response = currentResponse ?: response,
                    bookmark = id?.let { getBookmarkState(it) } ?: bookmark,
                    customCategories = getCustomCategories().toPersistentList(),
                    assignedCategoryIds = id?.let { getAssignedCategoryIds(it).toPersistentSet() } ?: assignedCategoryIds,
                    responseError = missingError,
                    loadingResponse = false,
                )
            }
            return@withContext
        }

        val result = try {
            withTimeout(45_000L) {
                repo.loadResult(targetUrl, allowCache = allowCache)
            }
        } catch (_: TimeoutCancellationException) {
            Result.failure(TimeoutException("Loading timed out. Tap Retry or Migrate to try another source."))
        }
        result.onFailure { error ->
            if (error is CancellationException) return@onFailure
            val fallbackId = currentResponse?.id
            updateState {
                copy(
                    response = currentResponse ?: response,
                    bookmark = fallbackId?.let { getBookmarkState(it) } ?: bookmark,
                    customCategories = getCustomCategories().toPersistentList(),
                    assignedCategoryIds = fallbackId?.let { getAssignedCategoryIds(it).toPersistentSet() } ?: assignedCategoryIds,
                    responseError = error,
                    loadingResponse = false,
                )
            }
        }.onSuccess { value ->
            val id =
                value.id ?: throw IllegalStateException("loadResult must give an id")

            // If cached initializer id differed slightly for the exact same novel URL/provider, reconcile metadata.
            val oldId = currentResponse?.id
            if (oldId != null && oldId != id &&
                currentResponse.apiName.equals(value.apiName, ignoreCase = true)
            ) {
                val oldBookmarkState = getBookmarkState(oldId)
                val curBookmarkState = getBookmarkState(id)
                if (oldBookmarkState != ReadType.NONE && curBookmarkState == ReadType.NONE) {
                    setKey(RESULT_BOOKMARK_STATE, id.toString(), oldBookmarkState.prefValue)
                }
                val oldAssigned = getAssignedCategoryIds(oldId)
                if (oldAssigned.isNotEmpty()) {
                    var assignments = LibraryCategoryStoreHelper.deserializeAssignments(
                        getKey<String>(DOWNLOAD_SETTINGS, LIBRARY_CATEGORY_ASSIGNMENTS, "{}")
                    )
                    for (catId in oldAssigned) {
                        assignments = LibraryCategoryStoreHelper.setNovelCategoryMembership(
                            assignments = assignments,
                            novelIds = listOf(id),
                            categoryId = catId,
                            assigned = true,
                        )
                    }
                    setKey(
                        DOWNLOAD_SETTINGS,
                        LIBRARY_CATEGORY_ASSIGNMENTS,
                        LibraryCategoryStoreHelper.serializeAssignments(assignments),
                    )
                }
                getKey<Int>(EPUB_CURRENT_VISUAL_POSITION, oldId.toString())?.let {
                    if (getKey<Int>(EPUB_CURRENT_VISUAL_POSITION, id.toString()) == null) {
                        setKey(EPUB_CURRENT_VISUAL_POSITION, id.toString(), it)
                    }
                }
                getKey<Long>(DOWNLOAD_EPUB_LAST_ACCESS, oldId.toString())?.let {
                    if (getKey<Long>(DOWNLOAD_EPUB_LAST_ACCESS, id.toString()) == null) {
                        setKey(DOWNLOAD_EPUB_LAST_ACCESS, id.toString(), it)
                    }
                }
                getKey<ByteArray>(EPUB_BITSET_POSITION, oldId.toString())?.let {
                    if (getKey<ByteArray>(EPUB_BITSET_POSITION, id.toString()) == null) {
                        setKey(EPUB_BITSET_POSITION, id.toString(), it)
                    }
                }
            }

            val bookmarkState = getBookmarkState(id)
            val customCats = getCustomCategories().toPersistentList()
            val assignedIds = getAssignedCategoryIds(id).toPersistentSet()
            val appCtx = BaseApplication.context?.applicationContext
            val tracked = if (appCtx != null) {
                UpdateCenterStore.syncBaselineFromLoad(
                    context = appCtx,
                    url = value.url,
                    apiName = value.apiName,
                    name = value.name,
                    posterUrl = value.posterUrl,
                    chapterCount = value.chapters ?: 0,
                    latestChapterName = value.latestChapterName,
                )
                UpdateCenterStore.getFollowedNovel(appCtx, value.apiName, value.url)
            } else {
                null
            }
            val chaptersEmpty = value.loadData?.chapters.isNullOrEmpty()
            val mergedResponse = if (chaptersEmpty && currentResponse != null && !value.isImported) {
                value.copy(
                    posterUrl = value.posterUrl?.takeIf { it.isNotBlank() } ?: currentResponse.posterUrl,
                    synopsis = value.synopsis?.takeIf { it.isNotBlank() } ?: currentResponse.synopsis,
                    author = value.author?.takeIf { it.isNotBlank() } ?: currentResponse.author,
                )
            } else {
                value
            }
            val emptyChaptersError = if (chaptersEmpty && !value.isImported) {
                ErrorLoadingException(
                    "No chapters returned by ${value.apiName}. Tap Retry or Migrate to switch to another source."
                )
            } else {
                null
            }

            updateState {
                copy(
                    response = mergedResponse,
                    loadingResponse = false,
                    responseError = emptyChaptersError,
                    bookmark = bookmarkState,
                    customCategories = customCats,
                    assignedCategoryIds = assignedIds,
                    isFollowed = tracked != null,
                    followedNovel = tracked,
                    chapters = newChaptersList(mergedResponse, settings = appSettings)
                )
            }

            // Mark as opened
            ImmutableSearchResponse.setTimeOfPageOpened(id, System.currentTimeMillis())
            BookDownloader2.openChanged(id)

            // Refresh cached metadata without losing covers or custom category membership.
            if (bookmarkState != ReadType.NONE || assignedIds.isNotEmpty()) {
                setBookmark(id, response = mergedResponse, type = bookmarkState)
            }
        }
    }

    suspend fun requireLoadData(): Boolean = withContext(Dispatchers.IO) {
        if (!state.value.response?.loadData?.chapters.isNullOrEmpty()) return@withContext true
        val repo = activeApi
        if (repo == null) {
            val missingName = activeFallbackApiName.ifBlank { state.value.response?.apiName.orEmpty() }.ifBlank { "This source" }
            postEffect {
                ResultPageEffect.ToastText(
                    "Source '$missingName' is unavailable. Pick a working source to migrate."
                )
            }
            return@withContext false
        }
        var loaded = false
        var failureError: Throwable? = null
        val fetchResult = try {
            withTimeout(45_000L) {
                repo.loadResult(activeUrl, allowCache = false)
            }
        } catch (_: TimeoutCancellationException) {
            Result.failure(TimeoutException("Loading timed out from ${repo.name}."))
        }
        fetchResult.onFailure { error ->
            logError(error)
            failureError = error
        }.onSuccess { value ->
            val id =
                value.id ?: throw IllegalStateException("loadResult must give an id")
            val bookmarkState = getBookmarkState(id)
            val appCtx = BaseApplication.context?.applicationContext
            val tracked = if (appCtx != null) {
                UpdateCenterStore.syncBaselineFromLoad(
                    context = appCtx,
                    url = value.url,
                    apiName = value.apiName,
                    name = value.name,
                    posterUrl = value.posterUrl,
                    chapterCount = value.chapters ?: 0,
                    latestChapterName = value.latestChapterName,
                )
                UpdateCenterStore.getFollowedNovel(appCtx, value.apiName, value.url)
            } else {
                state.value.followedNovel
            }
            val chaptersEmpty = value.loadData?.chapters.isNullOrEmpty() && !value.isImported
            val noChaptersErr = if (chaptersEmpty) {
                ErrorLoadingException("No chapters returned by ${value.apiName}. Try migrating to another source.")
            } else {
                null
            }
            updateState {
                copy(
                    response = value,
                    loadingResponse = false,
                    responseError = noChaptersErr,
                    bookmark = bookmarkState,
                    isFollowed = tracked != null,
                    followedNovel = tracked,
                    chapters = newChaptersList(value, settings = appSettings)
                )
            }
            if (bookmarkState != ReadType.NONE || getAssignedCategoryIds(id).isNotEmpty()) {
                setBookmark(id = id, response = value, type = bookmarkState)
            }
            if (chaptersEmpty) {
                failureError = noChaptersErr
            } else {
                loaded = true
            }
        }
        if (!loaded && failureError != null) {
            val err = failureError
            updateState {
                copy(
                    loadingResponse = false,
                    responseError = err ?: responseError,
                )
            }
            postEffect {
                ResultPageEffect.ToastText(
                    "Could not load chapters from ${repo.name}. Pick a working source to migrate."
                )
            }
        }
        loaded
    }

    override fun onCleared() {
        BookState.onRemoved -= this::onDownloadRemoved
        BookState.onStatusChanged -= this::onDownloadChanged

        BookDownloader2.bookmarkChanged -= this::onBookmarkChanged
        BookDownloader2.refreshingChanged -= this::onRefreshingChanged
        BookDownloader2.chapterReadChanged -= this::onChapterChanged
    }


    fun onDownloadRemoved(id: Int) = viewModelScope.launch {
        if (id != state.value.response?.id) {
            return@launch
        }
        updateState {
            val id = response?.id
            if (id == null) {
                // how?
                this
            } else {
                copy(response = response.copy(downloadState = ImmutableSearchResponse.defaultDownloadState(id)))
            }
        }
    }

    fun onDownloadChanged(item: BookStateChanged) = viewModelScope.launch {
        if (item.id != state.value.response?.id) {
            return@launch
        }
        updateState {
            val id = response?.id
            if (id == null) {
                // how?
                this
            } else {
                copy(
                    response = response.copy(
                        downloadState = item.response.downloadState ?: ImmutableSearchResponse.defaultDownloadState(id)
                    ),
                    chapters = item.response.downloadState?.let { downloadState ->
                        chapters?.filterBy(newFilter = chapters.filtering.copy(downloaded = downloadState.downloadedChapters))
                    } ?: chapters
                )
            }
        }
    }

    private fun onBookmarkChanged(id: Int) = viewModelScope.launch {
        if (id != state.value.response?.id) {
            return@launch
        }
        val freshCustomCats = withContext(Dispatchers.IO) { getCustomCategories().toPersistentList() }
        val freshAssigned = withContext(Dispatchers.IO) { getAssignedCategoryIds(id).toPersistentSet() }
        updateState {
            val currentId = response?.id
            if (currentId == null) {
                this
            } else {
                copy(
                    bookmark = getBookmarkState(currentId),
                    customCategories = freshCustomCats,
                    assignedCategoryIds = freshAssigned,
                    dialog = (dialog as? Bookmark)?.copy(
                        selected = getBookmarkState(currentId),
                        customCategories = freshCustomCats,
                        assignedCategoryIds = freshAssigned,
                    ) ?: dialog,
                )
            }
        }
    }

    private fun onRefreshingChanged(item: BookDownloader2.RefreshQuery) = viewModelScope.launch {

    }

    fun onChapterChanged(name: String) {
        updateState {
            val currentResponse = response
            if (currentResponse == null || !currentResponse.name.equals(name, ignoreCase = true)) {
                this
            } else {
                val chaptersRead = currentResponse.id?.let { ImmutableSearchResponse.chaptersRead(it) }
                    ?: currentResponse.chaptersRead

                copy(
                    chapters = if (chaptersRead != null && chapters != null) {
                        chapters.filterBy(chapters.filtering.copy(read = chaptersRead))
                    } else {
                        chapters
                    },
                    response = currentResponse.copy(
                        lastChaptersRead = ImmutableSearchResponse.lastChaptersRead(
                            currentResponse.name,
                            currentResponse.id
                        ),
                        chaptersRead = chaptersRead,
                        timeOfPageOpened = System.currentTimeMillis(),
                        epubSize = currentResponse.id?.let { ImmutableSearchResponse.epubSize(it) }
                            ?: currentResponse.epubSize
                    )
                )
            }
        }
    }

    override fun onAction(action: ResultPageAction) {
        when (action) {
            is ResultPageAction.ResultAction -> {
                resultAction(action.action)
            }

            is ResultPageAction.ChapterAction -> {
                chapterAction(action)
            }

            ResultPageAction.ExpandReviews -> {
                if (state.value.reviews.loading) return
                viewModelScope.launch {
                    expandReviews()
                }
            }

            ResultPageAction.OpenBookmark -> {
                viewModelScope.launch {
                    val currentId = state.value.response?.id
                    val customCats = withContext(Dispatchers.IO) { getCustomCategories().toPersistentList() }
                    val assignedIds = if (currentId != null) {
                        withContext(Dispatchers.IO) { getAssignedCategoryIds(currentId).toPersistentSet() }
                    } else {
                        persistentSetOf()
                    }
                    updateState {
                        copy(
                            customCategories = customCats,
                            assignedCategoryIds = assignedIds,
                            dialog = Bookmark(
                                selected = bookmark,
                                customCategories = customCats,
                                assignedCategoryIds = assignedIds,
                            ),
                        )
                    }
                }
            }

            ResultPageAction.ToggleFollow -> {
                viewModelScope.launch(Dispatchers.IO) {
                    val ctx = BaseApplication.context?.applicationContext ?: return@launch
                    val current = state.value.response ?: return@launch
                    if (current.isImported) return@launch
                    val existing = UpdateCenterStore.getFollowedNovel(ctx, current.apiName, current.url)
                    if (existing != null) {
                        updateState {
                            copy(
                                isFollowed = true,
                                followedNovel = existing,
                                dialog = ResultDialog.UpdateTracker(
                                    novel = existing,
                                    isChecking = isCheckingUpdate,
                                ),
                            )
                        }
                    } else {
                        UpdateCenterStore.followNovel(
                            context = ctx,
                            url = current.url,
                            apiName = current.apiName,
                            name = current.name,
                            posterUrl = current.posterUrl,
                            chapterCount = current.chapters ?: 0,
                            latestChapter = current.latestChapterName,
                            notifyEnabled = true,
                        )
                        val added = UpdateCenterStore.getFollowedNovel(ctx, current.apiName, current.url)
                        updateState { copy(isFollowed = true, followedNovel = added) }
                        postEffect { ResultPageEffect.ToastText("Tracking chapters for ${current.name}") }
                    }
                }
            }

            ResultPageAction.OpenUpdateTracker -> {
                viewModelScope.launch(Dispatchers.IO) {
                    val ctx = BaseApplication.context?.applicationContext ?: return@launch
                    val current = state.value.response ?: return@launch
                    val tracked = UpdateCenterStore.getFollowedNovel(ctx, current.apiName, current.url) ?: return@launch
                    updateState {
                        copy(
                            isFollowed = true,
                            followedNovel = tracked,
                            dialog = ResultDialog.UpdateTracker(
                                novel = tracked,
                                isChecking = isCheckingUpdate,
                            ),
                        )
                    }
                }
            }

            is ResultPageAction.SetFollowNotifications -> {
                viewModelScope.launch(Dispatchers.IO) {
                    val ctx = BaseApplication.context?.applicationContext ?: return@launch
                    val current = state.value.response ?: return@launch
                    val tracked = UpdateCenterStore.getFollowedNovel(ctx, current.apiName, current.url) ?: return@launch
                    UpdateCenterStore.setNotifyEnabled(ctx, tracked.key, action.enabled)
                    val refreshed = UpdateCenterStore.getFollowedNovel(ctx, current.apiName, current.url) ?: tracked.copy(notifyEnabled = action.enabled)
                    updateState {
                        copy(
                            followedNovel = refreshed,
                            dialog = (dialog as? ResultDialog.UpdateTracker)?.copy(
                                novel = refreshed,
                                statusMessage = if (action.enabled) "Update notifications enabled" else "Checking silently (notifications muted)",
                            ) ?: dialog,
                        )
                    }
                }
            }

            ResultPageAction.CheckUpdateNow -> {
                if (state.value.isCheckingUpdate) return
                viewModelScope.launch(Dispatchers.IO) {
                    val ctx = BaseApplication.context?.applicationContext ?: return@launch
                    val current = state.value.response ?: return@launch
                    val repo = activeApi ?: resolveRepository(current.apiName, current.url) ?: return@launch
                    val tracked = UpdateCenterStore.getFollowedNovel(ctx, current.apiName, current.url) ?: return@launch
                    updateState {
                        copy(
                            isCheckingUpdate = true,
                            dialog = (dialog as? ResultDialog.UpdateTracker)?.copy(
                                isChecking = true,
                                statusMessage = "Checking provider...",
                            ) ?: dialog,
                        )
                    }
                    try {
                        val resource = withTimeout(45_000L) {
                            repo.load(current.url, allowCache = false)
                        }
                        when (resource) {
                            is com.lagradost.quicknovel.mvvm.Resource.Success -> {
                                val loaded = resource.value
                                val entry = UpdateCenterStore.recordCheckResult(
                                    context = ctx,
                                    novelKey = tracked.key,
                                    response = loaded,
                                )
                                val updated = UpdateCenterStore.getFollowedNovel(ctx, current.apiName, current.url) ?: tracked
                                val msg = if (entry != null) {
                                    "${entry.addedCount} new chapter${if (entry.addedCount == 1) "" else "s"} found"
                                } else {
                                    "Up to date"
                                }
                                updateState {
                                    copy(
                                        isCheckingUpdate = false,
                                        followedNovel = updated,
                                        dialog = (dialog as? ResultDialog.UpdateTracker)?.copy(
                                            novel = updated,
                                            isChecking = false,
                                            statusMessage = msg,
                                        ) ?: dialog,
                                    )
                                }
                                postEffect { ResultPageEffect.ToastText(msg) }
                            }
                            is com.lagradost.quicknovel.mvvm.Resource.Failure -> {
                                val errMsg = resource.errorString.ifBlank { "Check failed" }
                                UpdateCenterStore.recordCheckResult(
                                    context = ctx,
                                    novelKey = tracked.key,
                                    response = null,
                                    error = errMsg,
                                )
                                val updated = UpdateCenterStore.getFollowedNovel(ctx, current.apiName, current.url) ?: tracked
                                updateState {
                                    copy(
                                        isCheckingUpdate = false,
                                        followedNovel = updated,
                                        dialog = (dialog as? ResultDialog.UpdateTracker)?.copy(
                                            novel = updated,
                                            isChecking = false,
                                            statusMessage = errMsg,
                                        ) ?: dialog,
                                    )
                                }
                            }
                            is com.lagradost.quicknovel.mvvm.Resource.Loading -> {
                                updateState {
                                    copy(
                                        isCheckingUpdate = false,
                                        dialog = (dialog as? ResultDialog.UpdateTracker)?.copy(
                                            isChecking = false,
                                            statusMessage = "Check did not finish",
                                        ) ?: dialog,
                                    )
                                }
                            }
                        }
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        val errMsg = t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName
                        UpdateCenterStore.recordCheckResult(
                            context = ctx,
                            novelKey = tracked.key,
                            response = null,
                            error = errMsg,
                        )
                        val updated = UpdateCenterStore.getFollowedNovel(ctx, current.apiName, current.url) ?: tracked
                        updateState {
                            copy(
                                isCheckingUpdate = false,
                                followedNovel = updated,
                                dialog = (dialog as? ResultDialog.UpdateTracker)?.copy(
                                    novel = updated,
                                    isChecking = false,
                                    statusMessage = "Check failed: $errMsg",
                                ) ?: dialog,
                            )
                        }
                    }
                }
            }

            ResultPageAction.UnfollowNovel -> {
                viewModelScope.launch(Dispatchers.IO) {
                    val ctx = BaseApplication.context?.applicationContext ?: return@launch
                    val current = state.value.response ?: return@launch
                    UpdateCenterStore.unfollowNovel(ctx, current.apiName, current.url)
                    updateState {
                        copy(
                            isFollowed = false,
                            followedNovel = null,
                            dialog = null,
                        )
                    }
                    postEffect { ResultPageEffect.ToastText("Stopped tracking ${current.name}") }
                }
            }

            ResultPageAction.OpenMigrate -> {
                val ctx = BaseApplication.context?.applicationContext ?: return
                val current = state.value.response
                val sourceApiName = current?.apiName?.takeIf { it.isNotBlank() }
                    ?: activeFallbackApiName.ifBlank { activeApi?.name.orEmpty() }
                val sourceUrl = current?.url?.takeIf { it.isNotBlank() } ?: activeUrl
                val sourceId = ProviderMigrationHelper.resolveSourceId(sourceUrl, sourceApiName, current?.id)
                val sourceTitle = ProviderMigrationHelper.resolveSourceTitle(
                    url = sourceUrl,
                    apiName = sourceApiName,
                    loadedTitle = current?.name,
                    sourceId = sourceId,
                )
                val providers = ProviderMigrationHelper.availableDestinationProviders(
                    context = ctx,
                    excludeApiName = sourceApiName,
                ).toPersistentList()
                val migrateDialog = ResultDialog.Migrate(
                    sourceTitle = sourceTitle.ifBlank { "Novel" },
                    sourceApiName = sourceApiName,
                    sourceUrl = sourceUrl,
                    sourceId = sourceId,
                    query = sourceTitle,
                    availableProviders = providers,
                    isSearching = sourceTitle.isNotBlank(),
                )
                updateState { copy(dialog = migrateDialog) }
                if (sourceTitle.isNotBlank()) {
                    migrateSearchJob?.cancel()
                    migrateSearchJob = viewModelScope.launch {
                        val results = runCatching {
                            ProviderMigrationHelper.searchCandidates(
                                context = ctx,
                                query = sourceTitle,
                                excludeApiName = sourceApiName,
                                excludeUrl = sourceUrl,
                                targetApiFilter = null,
                            )
                        }
                        results.onSuccess { list ->
                            updateState {
                                copy(
                                    dialog = (dialog as? ResultDialog.Migrate)?.copy(
                                        candidates = list.toPersistentList(),
                                        isSearching = false,
                                        error = if (list.isEmpty()) "No matching novels found. Try shortening the title or picking another source." else null,
                                    ) ?: dialog
                                )
                            }
                        }.onFailure { err ->
                            if (err is kotlinx.coroutines.CancellationException) throw err
                            updateState {
                                copy(
                                    dialog = (dialog as? ResultDialog.Migrate)?.copy(
                                        isSearching = false,
                                        error = err.message ?: "Search failed.",
                                    ) ?: dialog
                                )
                            }
                        }
                    }
                }
            }

            is ResultPageAction.SearchMigrationCandidates -> {
                val ctx = BaseApplication.context?.applicationContext ?: return
                val currentDialog = state.value.dialog as? ResultDialog.Migrate ?: return
                val trimmed = action.query.trim()
                updateState {
                    copy(
                        dialog = currentDialog.copy(
                            query = action.query,
                            selectedProviderFilter = action.providerFilter,
                            isSearching = trimmed.isNotBlank(),
                            error = if (trimmed.isBlank()) "Enter a novel title to search." else null,
                        )
                    )
                }
                if (trimmed.isBlank()) return
                migrateSearchJob?.cancel()
                migrateSearchJob = viewModelScope.launch {
                    val results = runCatching {
                        ProviderMigrationHelper.searchCandidates(
                            context = ctx,
                            query = trimmed,
                            excludeApiName = currentDialog.sourceApiName,
                            excludeUrl = currentDialog.sourceUrl,
                            targetApiFilter = action.providerFilter,
                        )
                    }
                    results.onSuccess { list ->
                        updateState {
                            copy(
                                dialog = (dialog as? ResultDialog.Migrate)?.copy(
                                    candidates = list.toPersistentList(),
                                    isSearching = false,
                                    error = if (list.isEmpty()) "No matching novels found." else null,
                                ) ?: dialog
                            )
                        }
                    }.onFailure { err ->
                        if (err is kotlinx.coroutines.CancellationException) throw err
                        updateState {
                            copy(
                                dialog = (dialog as? ResultDialog.Migrate)?.copy(
                                    isSearching = false,
                                    error = err.message ?: "Search failed.",
                                ) ?: dialog
                            )
                        }
                    }
                }
            }

            is ResultPageAction.ToggleMigrateRemoveOld -> {
                updateState {
                    copy(
                        dialog = (dialog as? ResultDialog.Migrate)?.copy(
                            removeOldSource = action.removeOld,
                        ) ?: dialog
                    )
                }
            }

            is ResultPageAction.PerformMigration -> {
                val ctx = BaseApplication.context?.applicationContext ?: return
                val currentDialog = state.value.dialog as? ResultDialog.Migrate ?: return
                if (currentDialog.isMigrating) return
                migratePerformJob?.cancel()
                updateState {
                    copy(
                        dialog = currentDialog.copy(
                            isMigrating = true,
                            migratingUrl = action.candidate.url,
                            error = null,
                        )
                    )
                }
                migratePerformJob = viewModelScope.launch {
                    val result = runCatching {
                        ProviderMigrationHelper.executeMigration(
                            context = ctx,
                            sourceApiName = currentDialog.sourceApiName.takeIf { it.isNotBlank() },
                            sourceUrl = currentDialog.sourceUrl,
                            sourceId = currentDialog.sourceId,
                            sourceName = currentDialog.sourceTitle.takeIf { it.isNotBlank() },
                            targetApiName = action.candidate.apiName,
                            targetUrl = action.candidate.url,
                            fallbackPosterUrl = action.candidate.posterUrl,
                            removeOldSource = currentDialog.removeOldSource,
                        )
                    }
                    result.onSuccess { migrated ->
                        val nextRepo = resolveRepository(migrated.newApiName, migrated.newUrl)
                        activeUrl = migrated.newUrl
                        activeApi = nextRepo
                        activeFallbackApiName = migrated.newApiName

                        val refreshedSnapshot = withContext(Dispatchers.IO) {
                            val init = resolveCachedInitializer(url = migrated.newUrl, apiName = migrated.newApiName)
                            val bm = getBookmarkState(migrated.newId)
                            val cats = getCustomCategories().toPersistentList()
                            val assigned = getAssignedCategoryIds(migrated.newId).toPersistentSet()
                            val tracked = UpdateCenterStore.getFollowedNovel(ctx, migrated.newApiName, migrated.newUrl)
                            Triple(init, bm, Triple(cats, assigned, tracked))
                        }
                        val (nextInit, nextBm, extraMeta) = refreshedSnapshot
                        val (nextCats, nextAssigned, nextTracked) = extraMeta

                        loadJob?.cancel()
                        updateState {
                            copy(
                                dialog = null,
                                loadUrl = migrated.newUrl,
                                api = nextRepo,
                                response = nextInit ?: response?.copy(
                                    url = migrated.newUrl,
                                    apiName = migrated.newApiName,
                                    name = migrated.newName,
                                    id = migrated.newId,
                                    loadData = null,
                                ),
                                loadingResponse = true,
                                responseError = null,
                                chapters = newChaptersList(nextInit, appSettings),
                                reviews = ResultReviewState(),
                                bookmark = nextBm,
                                customCategories = nextCats,
                                assignedCategoryIds = nextAssigned,
                                isFollowed = nextTracked != null,
                                followedNovel = nextTracked,
                            )
                        }
                        postEffect {
                            val chNote = if (migrated.matchedChapterIndex != null) {
                                " · matched Ch. ${migrated.matchedChapterIndex + 1}"
                            } else {
                                ""
                            }
                            ResultPageEffect.ToastText(
                                "Migrated to ${migrated.newApiName} (${migrated.totalChapters} chapters$chNote)"
                            )
                        }
                        loadJob = viewModelScope.launch {
                            initLoad()
                        }
                    }.onFailure { err ->
                        if (err is kotlinx.coroutines.CancellationException) throw err
                        updateState {
                            copy(
                                dialog = (dialog as? ResultDialog.Migrate)?.copy(
                                    isMigrating = false,
                                    migratingUrl = null,
                                    error = err.message ?: "Migration failed. Try another source.",
                                ) ?: dialog
                            )
                        }
                    }
                }
            }

            ResultPageAction.DismissDialog -> {
                migrateSearchJob?.cancel()
                updateState {
                    copy(dialog = null)
                }
            }

            is ResultPageAction.SetBookmark -> {
                viewModelScope.launch {
                    withContext(Dispatchers.IO) {
                        val response = state.value.response
                        val id = response?.id
                        if (id != null) {
                            setBookmark(id = id, response = response, type = action.type)
                        } else {
                            activeApi?.loadResult(activeUrl)?.onFailure { error ->
                                logError(error)
                            }?.onSuccess { newResponse ->
                                val newId =
                                    newResponse.id
                                        ?: throw IllegalStateException("loadResult must give an id")
                                updateState {
                                    copy(
                                        response = newResponse,
                                        loadingResponse = false,
                                        responseError = null,
                                        bookmark = getBookmarkState(newId),
                                        chapters = newChaptersList(
                                            newResponse,
                                            settings = appSettings
                                        )
                                    )
                                }
                                setBookmark(id = newId, response = newResponse, type = action.type)
                            }
                        }
                    }
                }
            }

            is ResultPageAction.ToggleCategory -> {
                viewModelScope.launch(Dispatchers.IO) {
                    val response = state.value.response ?: return@launch
                    val id = response.id ?: return@launch
                    val assignments = LibraryCategoryStoreHelper.deserializeAssignments(
                        getKey<String>(DOWNLOAD_SETTINGS, LIBRARY_CATEGORY_ASSIGNMENTS, "{}")
                    )
                    val updatedAssignments = LibraryCategoryStoreHelper.setNovelCategoryMembership(
                        assignments = assignments,
                        novelIds = listOf(id),
                        categoryId = action.categoryId,
                        assigned = action.assigned,
                    )
                    setKey(
                        DOWNLOAD_SETTINGS,
                        LIBRARY_CATEGORY_ASSIGNMENTS,
                        LibraryCategoryStoreHelper.serializeAssignments(updatedAssignments),
                    )
                    // Always preserve/save RESULT_BOOKMARK metadata so custom-category novels never vanish.
                    val existing = getKey<ResultCached>(RESULT_BOOKMARK, id.toString())
                    val merged = LibraryCategoryStoreHelper.mergeResultCached(existing, response.toResultCached(id))
                    val anyAssigned = updatedAssignments.values.any { id in it }
                    val currentState = getBookmarkState(id)
                    if (action.assigned || anyAssigned || currentState != ReadType.NONE) {
                        setKey(RESULT_BOOKMARK, id.toString(), merged)
                    } else {
                        removeKey(RESULT_BOOKMARK, id.toString())
                    }
                    BookDownloader2.bookmarkChanged(id)
                    val customCats = getCustomCategories().toPersistentList()
                    val assignedIds = updatedAssignments.filterValues { id in it }.keys.toPersistentSet()
                    updateState {
                        copy(
                            customCategories = customCats,
                            assignedCategoryIds = assignedIds,
                            dialog = (dialog as? Bookmark)?.copy(
                                customCategories = customCats,
                                assignedCategoryIds = assignedIds,
                            ) ?: dialog,
                        )
                    }
                }
            }

            is ResultPageAction.CreateAndAssignCategory -> {
                val trimmed = action.name.trim()
                if (trimmed.isBlank()) return
                viewModelScope.launch(Dispatchers.IO) {
                    val response = state.value.response ?: return@launch
                    val id = response.id ?: return@launch
                    val allCats = LibraryCategoryStoreHelper.mergeAndOrderCategories(
                        customJson = getKey<String>(DOWNLOAD_SETTINGS, LIBRARY_CUSTOM_CATEGORIES, "[]"),
                        orderJson = getKey<String>(DOWNLOAD_SETTINGS, LIBRARY_CATEGORIES_ORDER, "[]"),
                    )
                    val added = LibraryCategoryStoreHelper.addCategory(allCats, trimmed)
                    val targetCat = added.firstOrNull { !it.isSystem && it.name.equals(trimmed, ignoreCase = true) }
                        ?: return@launch
                    setKey(
                        DOWNLOAD_SETTINGS,
                        LIBRARY_CUSTOM_CATEGORIES,
                        LibraryCategoryStoreHelper.serializeCustomCategories(added),
                    )
                    setKey(
                        DOWNLOAD_SETTINGS,
                        LIBRARY_CATEGORIES_ORDER,
                        LibraryCategoryStoreHelper.serializeOrder(added),
                    )
                    val assignments = LibraryCategoryStoreHelper.deserializeAssignments(
                        getKey<String>(DOWNLOAD_SETTINGS, LIBRARY_CATEGORY_ASSIGNMENTS, "{}")
                    )
                    val updatedAssignments = LibraryCategoryStoreHelper.setNovelCategoryMembership(
                        assignments = assignments,
                        novelIds = listOf(id),
                        categoryId = targetCat.id,
                        assigned = true,
                    )
                    setKey(
                        DOWNLOAD_SETTINGS,
                        LIBRARY_CATEGORY_ASSIGNMENTS,
                        LibraryCategoryStoreHelper.serializeAssignments(updatedAssignments),
                    )
                    val existing = getKey<ResultCached>(RESULT_BOOKMARK, id.toString())
                    val merged = LibraryCategoryStoreHelper.mergeResultCached(existing, response.toResultCached(id))
                    setKey(RESULT_BOOKMARK, id.toString(), merged)
                    BookDownloader2.bookmarkChanged(id)
                    val customCats = added.filter { !it.isSystem }.toPersistentList()
                    val assignedIds = updatedAssignments.filterValues { id in it }.keys.toPersistentSet()
                    updateState {
                        copy(
                            customCategories = customCats,
                            assignedCategoryIds = assignedIds,
                            dialog = (dialog as? Bookmark)?.copy(
                                customCategories = customCats,
                                assignedCategoryIds = assignedIds,
                            ) ?: dialog,
                        )
                    }
                }
            }

            ResultPageAction.Reload -> {
                loadJob?.cancel()
                loadJob = viewModelScope.launch {
                    updateState {
                        copy(loadingResponse = true, responseError = null)
                    }
                    initLoad(allowCache = false)
                }
            }

            is ResultPageAction.SetChapterFilterMethod -> {
                updateState {
                    copy(chapters = chapters?.filterBy(chapters.filtering.copy(filterMethodType = action.data)))
                }
            }

            is ResultPageAction.SetChapterFilterQuery -> {
                updateState {
                    copy(
                        chapters = chapters?.filterBy(
                            chapters.filtering.copy(
                                query = chapters.filtering.query.update(
                                    action.query
                                )
                            )
                        )
                    )
                }
            }

            is ResultPageAction.SetChapterSort -> {
                appSettings.results.sortingMethod.set(action.sortingMethodType)
                updateState {
                    copy(chapters = chapters?.sortBy(action.sortingMethodType))
                }
            }

            is ResultPageAction.SelectChapters -> {
                updateState {
                    copy(chapters = chapters?.copy(selected = action.newSelection))
                }
            }

            is ResultPageAction.DownloadSelection -> {
                viewModelScope.launch {
                    if (!requireLoadData()) return@launch
                    val targetResponse = state.value.response ?: action.response
                    BookDownloader.download(
                        response = targetResponse,
                        bookPackage = Chapters(action.selection)
                    )
                }
            }

            is ResultPageAction.MarkSelection -> {
                val id = action.response.id ?: return
                val newSet = ImmutableSearchResponse.chaptersRead(id)
                if (action.setToRead) {
                    newSet.or(action.selection)
                } else {
                    newSet.andNot(action.selection)
                }
                ImmutableSearchResponse.setChaptersRead(id, newSet)
                updateState {
                    copy(
                        response = response?.copy(chaptersRead = newSet),
                        chapters = chapters?.filterBy(newFilter = chapters.filtering.copy(read = newSet))
                    )
                }
            }

            is ResultPageAction.DownloadOffset -> {
                BookDownloader.download(
                    response = action.response,
                    bookPackage = AfterOffset(action.offset)
                )
            }
        }
    }

    private val expandMutex = Mutex()

    suspend fun expandReviews() = withContext(Dispatchers.IO) {
        val query = state.value.reviews

        try {
            expandMutex.lock()
            if (query != state.value.reviews) return@withContext
            val response = state.value.response ?: return@withContext

            updateState {
                copy(reviews = reviews.copy(loading = true))
            }

            val nextPage = query.page + 1
            activeApi?.loadReviewsResult(
                page = nextPage,
                url = response.url,
                data = response.reviewData
            )?.onFailure { error ->
                if (error is CancellationException) {
                    return@withContext
                }
                updateState {
                    copy(reviews = reviews.copy(loading = false, error = error))
                }
                postEffect {
                    Error(error)
                }
            }?.onSuccess { response ->
                val newList = query.items.addingAll(response)
                updateState {
                    // Outdated query, drop it
                    if (query.page != state.value.reviews.page) {
                        return@updateState copy(reviews = reviews.copy(loading = false))
                    }
                    copy(
                        reviews = reviews.copy(
                            loading = false,
                            error = null,
                            items = newList,
                            page = nextPage
                        )
                    )
                }
            }
        } finally {
            updateState {
                copy(reviews = reviews.copy(loading = false))
            }
            expandMutex.unlock()
        }
    }

    private fun chapterAction(action: ResultPageAction.ChapterAction) {
        when (action.operation) {
            ChapterOperation.Stream -> {
                val chapters = action.response.loadData?.chapters ?: persistentListOf()
                if (chapters.isEmpty()) {
                    viewModelScope.launch {
                        postEffect {
                            Toast(R.string.no_data)
                        }
                    }
                    return
                }

                try {
                    val activity = activity ?: return
                    val now = System.currentTimeMillis()
                    setKey(EPUB_CURRENT_POSITION, action.response.name, action.chapter.index)
                    setKey(
                        EPUB_CURRENT_VISUAL_POSITION,
                        action.response.id.toString(),
                        action.chapter.index
                    )
                    setKey(
                        EPUB_CURRENT_POSITION_CHAPTER,
                        action.response.name,
                        action.chapter.name
                    )
                    setKey(
                        EPUB_CURRENT_POSITION_SCROLL_CHAR, action.response.name, 0,
                    )
                    setKey(
                        EPUB_CURRENT_POSITION_READ_AT,
                        "${action.response.name}/${action.chapter.index}",
                        now,
                    )
                    streamReadChapters(activity = activity, response = action.response)
                } catch (t: Throwable) {
                    viewModelScope.launch {
                        postEffect {
                            Error(t)
                        }
                    }
                }
            }

            ChapterOperation.Download -> {
                BookDownloader.download(
                    response = action.response, bookPackage = Chapters(
                        BitSet().apply { set(action.chapter.index) })
                )
            }
        }
    }

    private fun resultAction(action: SearchResponseAction) {
        when (action.operation) {
            SearchResponseOperation.Open, SearchResponseOperation.Metadata, SearchResponseOperation.NoOp -> {
                action.doAction()
            }

            SearchResponseOperation.Stream -> {
                viewModelScope.launch {
                    updateState { copy(response = response?.copy(generating = true)) }
                    val ok = requireLoadData()
                    if (ok) {
                        BookReader.streamRead(state.value.response ?: action.response)
                    } else {
                        onAction(ResultPageAction.OpenMigrate)
                    }
                    updateState { copy(response = response?.copy(generating = false)) }
                }
            }

            SearchResponseOperation.Read -> {
                readEpub(action.response)
            }

            SearchResponseOperation.AskDelete -> {
                updateState {
                    copy(dialog = response?.let { ResultDialog.DeleteItem(it) })
                }
            }

            SearchResponseOperation.Delete -> {
                action.response.id?.let { id ->
                    viewModelScope.launch {
                        BookDownloader.delete(id)
                    }
                }
            }

            SearchResponseOperation.Download -> {
                viewModelScope.launch {
                    if (!requireLoadData()) {
                        onAction(ResultPageAction.OpenMigrate)
                        return@launch
                    }
                    val targetResponse = state.value.response ?: action.response
                    BookDownloader.download(
                        response = targetResponse,
                        bookPackage = AfterOffset(
                            targetResponse.downloadState?.downloadOffset ?: 0
                        )
                    )
                }
            }

            SearchResponseOperation.Pause -> {
                val id = action.response.id ?: return
                BookNotifications.notify(
                    id,
                    BookAction.Pause
                )
            }

            SearchResponseOperation.Resume -> {
                val id = action.response.id ?: return
                BookNotifications.notify(
                    id,
                    BookAction.Resume
                )
            }

            SearchResponseOperation.Stop -> {
                val id = action.response.id ?: return
                BookNotifications.notify(
                    id,
                    BookAction.Stop
                )
            }
        }
    }

    private fun readEpub(response: ImmutableSearchResponse) = viewModelScope.launch {
        withContext(Dispatchers.Default) {
            try {
                BookReader.readEpub(response) {
                    updateState {
                        copy(response = this@updateState.response?.copy(generating = true))
                    }
                }
            } finally {
                updateState {
                    copy(response = this@updateState.response?.copy(generating = false))
                }
            }
        }
    }
}