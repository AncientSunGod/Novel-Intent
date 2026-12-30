package com.lagradost.quicknovel

import android.Manifest.permission.POST_NOTIFICATIONS
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.IdRes
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.view.isVisible
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import androidx.preference.PreferenceManager
import com.anggrayudi.storage.StorageFile
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.lagradost.cloudstream4.AppSettings
import com.lagradost.cloudstream4.ThemeSettingsObserver
import com.lagradost.cloudstream4.compose.AmbientCrystalBackdrop
import com.lagradost.cloudstream4.compose.CloudStreamThemeAppSettings
import com.lagradost.cloudstream4.compose.LocalGlassStyle
import com.lagradost.cloudstream4.compose.LocalIsActiveRoute
import com.lagradost.cloudstream4.compose.WallpaperBackdropOverlay
import com.lagradost.cloudstream4.rememberAppSettings
import com.lagradost.cloudstream4.state.ObserveEffect
import com.lagradost.nicehttp.Requests
import com.lagradost.nicehttp.ResponseParser
import com.lagradost.nicehttp.ignoreAllSSLErrors
import com.lagradost.quicknovel.APIRepository.Companion.providersActive
import com.lagradost.quicknovel.BookDownloader2.openQuickStream
import com.lagradost.quicknovel.BookDownloader2Helper.IMPORT_SOURCE
import com.lagradost.quicknovel.BookDownloader2Helper.checkWrite
import com.lagradost.quicknovel.BookDownloader2Helper.createQuickStream
import com.lagradost.quicknovel.BookDownloader2Helper.requestRW
import com.lagradost.quicknovel.CommonActivity.activity
import com.lagradost.quicknovel.CommonActivity.showToast
import com.lagradost.quicknovel.CommonActivity.updateLocale
import com.lagradost.quicknovel.DataStore.getKey
import com.lagradost.quicknovel.DataStore.getKeys
import com.lagradost.quicknovel.compose.KototoroBottomNav
import com.lagradost.quicknovel.compose.LaunchedEffectSkipFirst
import com.lagradost.quicknovel.compose.NovelIntentLaunchSplash
import com.lagradost.quicknovel.databinding.ActivityMainBinding
import com.lagradost.quicknovel.databinding.BottomPreviewBinding
import com.lagradost.quicknovel.downloader.BookDownloadPackage
import com.lagradost.quicknovel.downloader.BookDownloader
import com.lagradost.quicknovel.downloader.BookState
import com.lagradost.quicknovel.mvvm.logError
import com.lagradost.quicknovel.mvvm.safe
import com.lagradost.quicknovel.mvvm.throwableToMessage
import com.lagradost.quicknovel.network.CloudflareKiller
import com.lagradost.quicknovel.providers.RedditProvider
import com.lagradost.quicknovel.ui.common.ImmutableSearchResponse
import com.lagradost.quicknovel.ui.download.DownloadFragment
import com.lagradost.quicknovel.ui.download.DownloadScreen
import com.lagradost.quicknovel.ui.history.HistoryScreen
import com.lagradost.quicknovel.ui.home.HomeScreen
import com.lagradost.quicknovel.ui.mainpage.MainPageEffect
import com.lagradost.quicknovel.ui.mainpage.MainPageScreen
import com.lagradost.quicknovel.ui.mainpage.MainPageViewModel2
import com.lagradost.quicknovel.ui.result.ResultFragment2
import com.lagradost.quicknovel.ui.result.ResultViewModel2
import com.lagradost.quicknovel.ui.search.SearchScreen
import com.lagradost.quicknovel.ui.settings.SettingScreen
import com.lagradost.quicknovel.ui.updates.UpdatesScreen
import com.lagradost.quicknovel.updates.UpdateCenterStore
import com.lagradost.quicknovel.updates.UpdatesCheckWorker
import com.lagradost.quicknovel.updates.UpdatesWorkScheduler
import com.lagradost.quicknovel.util.Apis
import com.lagradost.quicknovel.util.Apis.Companion.apis
import com.lagradost.quicknovel.util.Apis.Companion.getApiSettings
import com.lagradost.quicknovel.util.Apis.Companion.printProviders
import com.lagradost.quicknovel.util.Coroutines
import com.lagradost.quicknovel.util.Coroutines.ioSafe
import com.lagradost.quicknovel.util.Coroutines.main
import com.lagradost.quicknovel.util.InAppUpdater.Companion.runAutoUpdate
import com.lagradost.quicknovel.util.ResultCached
import com.lagradost.quicknovel.util.UIHelper.colorFromAttribute
import com.mihon.presentation.settings.collectAsState as collectPrefAsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.lang.ref.WeakReference
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.reflect.KClass

private data class MainPageRouteEntry(
    val key: Long,
    val args: Bundle,
)

private class RouteViewModelStoreOwner : ViewModelStoreOwner {
    override val viewModelStore: ViewModelStore = ViewModelStore()
}

private val ROOT_TAB_IDS = setOf(
    R.id.navigation_download,
    R.id.navigation_search,
    R.id.navigation_history,
    R.id.navigation_updates,
    R.id.navigation_settings,
    R.id.navigation_homepage,
)

class MainActivity : AppCompatActivity() {
    companion object {
        private var hasPlayedLaunchSplash: Boolean = false
        private var _mainActivity: WeakReference<MainActivity>? = null
        private var mainActivity
            get() = _mainActivity?.get()
            private set(value) {
                _mainActivity = WeakReference(value)
            }

        fun setBottomNavSuppressed(suppressed: Boolean) {
            mainActivity?.applyBottomNavSuppression(suppressed)
        }

        fun loadPreviewPage(searchResponse: SearchResponse) {
            mainActivity?.loadPopup(searchResponse.url, searchResponse.apiName)
        }

        fun loadPreviewPage(searchResponse: ImmutableSearchResponse) {
            mainActivity?.loadPopup(searchResponse)
        }

        fun loadPreviewPage(cached: ResultCached) {
            mainActivity?.loadPopup(cached)
        }

        fun importEpub() {
            mainActivity?.openEpubPicker()
        }

        fun importEpubs() {
            mainActivity?.openEpubPickers()
        }

        var app = Requests(
            OkHttpClient()
                .newBuilder()
                .ignoreAllSSLErrors()
                .connectTimeout(15L, TimeUnit.SECONDS)
                .readTimeout(30L, TimeUnit.SECONDS)
                .connectionPool(okhttp3.ConnectionPool(10, 5L, TimeUnit.MINUTES))
                .build(),
            responseParser = object : ResponseParser {
                val mapper: ObjectMapper = jacksonObjectMapper().configure(
                    DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,
                    false
                )

                override fun <T : Any> parse(text: String, kClass: KClass<T>): T {
                    return mapper.readValue(text, kClass.java)
                }

                override fun <T : Any> parseSafe(text: String, kClass: KClass<T>): T? {
                    return try {
                        mapper.readValue(text, kClass.java)
                    } catch (e: Exception) {
                        null
                    }
                }

                override fun writeValueAsString(obj: Any): String {
                    return mapper.writeValueAsString(obj)
                }
            }
        ).apply {
            defaultHeaders = mapOf("user-agent" to USER_AGENT)
        }

        val appWithInterceptor by lazy {
            Requests(
                baseClient = app.baseClient.newBuilder()
                    .addInterceptor(CloudflareKiller())
                    .build(),
                responseParser = app.responseParser
            ).apply {
                defaultHeaders = app.defaultHeaders
            }
        }

        // === API ===
        lateinit var navOptions: NavOptions

        fun loadResult(url: String, apiName: String, startAction: Int = 0) {
            (activity as? AppCompatActivity)?.loadResult(url, apiName, startAction)
        }

        fun Activity?.navigate(@IdRes navigation: Int, arguments: Bundle? = null) {
            try {
                if (this is MainActivity) {
                    handleNavigate(navigation, arguments)
                } else if (this is FragmentActivity) {
                    val navHostFragment =
                        supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as? NavHostFragment?
                    navHostFragment?.navController?.navigate(navigation, arguments)
                }
            } catch (t: Throwable) {
                logError(t)
            }
        }

        fun FragmentActivity.loadResult(url: String, apiName: String, startAction: Int = 0) {
            runOnUiThread {
                this.navigate(
                    R.id.global_to_navigation_results,
                    ResultFragment2.newInstance(url, apiName, startAction)
                )
            }
        }

        fun Activity?.loadSearchResult(card: SearchResponse, startAction: Int = 0) {
            (this as AppCompatActivity?)?.loadResult(card.url, card.apiName, startAction)
        }

        fun AppCompatActivity.loadResultFromUrl(url: String?): Boolean {
            if (url == null) return false
            for (api in apis) {
                if (url.contains(api.mainUrl)) {
                    loadResult(url, api.name)
                    return true
                }
            }

            RedditProvider.getName(url)?.let { name ->
                try {
                    Coroutines.main {
                        val uri = withContext(Dispatchers.IO) {
                            createQuickStream(
                                QuickStreamData(
                                    QuickStreamMetaData(
                                        "Not found",
                                        name,
                                        RedditProvider.name,
                                    ),
                                    null,
                                    mutableListOf(ChapterData("Single Post", url, null, null))
                                )
                            )
                        }
                        openQuickStream(uri)
                    }
                } catch (e: Exception) {
                    logError(e)
                }
                return true
            }
            return false
        }
    }

    private fun NavDestination.matchDestination(@IdRes destId: Int): Boolean =
        hierarchy.any { it.id == destId }

    private fun onNavDestinationSelected(item: MenuItem, navController: NavController): Boolean {
        val builder = NavOptions.Builder().setLaunchSingleTop(true).setRestoreState(true)
            .setEnterAnim(0)
            .setExitAnim(0)
            .setPopEnterAnim(0)
            .setPopExitAnim(0)
        if (item.order and Menu.CATEGORY_SECONDARY == 0) {
            builder.setPopUpTo(
                navController.graph.findStartDestination().id,
                inclusive = false,
                saveState = true
            )
        }
        val options = builder.build()
        return try {
            navController.navigate(item.itemId, null, options)
            navController.currentDestination?.matchDestination(item.itemId) == true
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    private val viewModel2 =
        mutableStateOf<ResultViewModel2?>(null, policy = referentialEqualityPolicy())

    fun loadPopup(
        result: ImmutableSearchResponse,
    ) {
        val api = Apis.resolveRepository(result.apiName, result.url)
        viewModel2.value =
            ResultViewModel2(
                api = api,
                url = result.url,
                initializer = result,
                loadData = result.id == null,
                loadingResponse = result.id == null,
                fallbackApiName = result.apiName,
                appSettings = AppSettings(this)
            )
    }

    @Deprecated(message = "outdated")
    fun loadPopup(
        resultCached: ResultCached,
    ) {
    }

    @Deprecated(message = "outdated")
    fun loadPopup(card: DownloadFragment.DownloadDataLoaded) {
    }

    fun loadPopup(
        url: String,
        apiName: String,
    ) {
        val api = Apis.resolveRepository(apiName, url)
        val cachedInit = ResultViewModel2.resolveCachedInitializer(url = url, apiName = apiName)
        viewModel2.value = ResultViewModel2(
            api = api,
            url = url,
            initializer = cachedInit,
            loadData = api != null && cachedInit == null,
            loadingResponse = cachedInit == null,
            fallbackApiName = apiName,
            appSettings = AppSettings(this)
        )
    }

    fun importUri(uri: Uri) = safe {
        val ctx: Context = this

        safe {
            ctx.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        val file = StorageFile.from(ctx, uri) ?: return@safe
        val name = file.name.substringBeforeLast(".")

        val id = BookDownloader2Helper.generateId(
            author = null,
            apiName = IMPORT_SOURCE,
            name = name
        )
        BookDownloader.download(
            context = ctx,
            response = ImmutableSearchResponse(
                name = name,
                apiName = IMPORT_SOURCE,
                author = null,
                url = uri.toString(),
                timeOfCached = System.currentTimeMillis(),
                lastChaptersRead = ImmutableSearchResponse.lastChaptersRead(name, id),
                chaptersRead = ImmutableSearchResponse.chaptersRead(id),
                id = id,
            ),
            bookPackage = BookDownloadPackage.Import(uri = uri)
        )
    }

    private val epubPathsPicker =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            uris.forEach { uri ->
                importUri(uri)
            }
        }

    private val epubPathPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@registerForActivityResult
            importUri(uri)
        }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    private fun requestNotificationsSafely() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            safe { notificationPermissionLauncher.launch(POST_NOTIFICATIONS) }
        }
    }

    private fun openEpubPicker() {
        safe {
            epubPathPicker.launch(
                arrayOf(
                    "application/pdf",
                    "application/epub+zip",
                )
            )
        }
    }

    private fun openEpubPickers() {
        safe {
            epubPathsPicker.launch(
                arrayOf(
                    "application/pdf",
                    "application/epub+zip",
                )
            )
        }
    }

    var bottomPreviewBinding: BottomPreviewBinding? = null
    var bottomPreviewPopup: BottomSheetDialog? = null

    override fun onResume() {
        super.onResume()
        activity = this
        mainActivity = this
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(UpdatesCheckWorker.EXTRA_OPEN_UPDATES, false)) {
            intent.removeExtra(UpdatesCheckWorker.EXTRA_OPEN_UPDATES)
            runOnUiThread {
                navigate(R.id.navigation_updates)
            }
            return
        }
        if (intent.action == Intent.ACTION_SEND) {
            val extraText = try {
                intent.getStringExtra(Intent.EXTRA_TEXT)
            } catch (e: Exception) {
                null
            }
            val cd = intent.clipData
            val item = if (cd != null && cd.itemCount > 0) cd.getItemAt(0) else null
            val url = item?.text?.toString()

            if (item?.uri != null && loadResultFromUrl(item.uri?.toString())) {
                return
            }
            if (url != null && loadResultFromUrl(url)) {
                return
            }
            if (extraText != null && loadResultFromUrl(extraText)) {
                return
            }
        }
        val data: String? = intent.data?.toString()
        loadResultFromUrl(data)
    }

    override fun onNewIntent(intent: Intent) {
        ioSafe {
            runAutoUpdate()
        }

        handleIntent(intent)
        super.onNewIntent(intent)
    }

    private var activeRootTabId by mutableIntStateOf(R.id.navigation_download)
    private val visitedTabs = mutableStateListOf(R.id.navigation_download)
    private val mainPageStack = mutableStateListOf<MainPageRouteEntry>()
    private var nextMainPageKey by mutableLongStateOf(1L)
    private var isPushedFragmentVisible by mutableStateOf(false)
    private var isBottomNavSuppressed by mutableStateOf(false)
    private var navControllerRef: NavController? = null

    private val rootTabStoreOwners = HashMap<Int, RouteViewModelStoreOwner>()
    private val mainPageStoreOwners = HashMap<Long, RouteViewModelStoreOwner>()

    private fun getOrCreateTabOwner(tabId: Int): RouteViewModelStoreOwner =
        rootTabStoreOwners.getOrPut(tabId) { RouteViewModelStoreOwner() }

    private fun getOrCreateMainPageOwner(key: Long): RouteViewModelStoreOwner =
        mainPageStoreOwners.getOrPut(key) { RouteViewModelStoreOwner() }

    private fun selectRootTab(@IdRes tabId: Int) {
        if (isPushedFragmentVisible) {
            navControllerRef?.popBackStack(R.id.navigation_empty_root, false)
            isPushedFragmentVisible = false
            syncNavHostVisibility(false)
        }
        if (mainPageStack.isNotEmpty()) {
            mainPageStack.clear()
        }
        if (tabId !in visitedTabs) {
            visitedTabs.add(tabId)
        }
        activeRootTabId = tabId
    }

    private fun handleNavigate(@IdRes navigation: Int, arguments: Bundle?) {
        runOnUiThread {
            when (navigation) {
                in ROOT_TAB_IDS -> {
                    selectRootTab(navigation)
                }

                R.id.global_to_navigation_mainpage,
                R.id.navigation_mainpage -> {
                    if (!isPushedFragmentVisible) {
                        val entry = MainPageRouteEntry(
                            key = nextMainPageKey++,
                            args = arguments ?: Bundle(),
                        )
                        mainPageStack.add(entry)
                    } else {
                        navControllerRef?.navigate(navigation, arguments)
                    }
                }

                else -> {
                    val controller = navControllerRef
                    if (controller != null) {
                        isPushedFragmentVisible = true
                        syncNavHostVisibility(true)
                        runCatching {
                            controller.navigate(navigation, arguments)
                        }.onFailure {
                            CrashLog.recordNonFatal(this@MainActivity, "NAV_FRAGMENT_PUSH", it)
                            if (controller.currentDestination?.id == R.id.navigation_empty_root) {
                                isPushedFragmentVisible = false
                                syncNavHostVisibility(false)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun syncNavHostVisibility(visible: Boolean) {
        binding?.let { b ->
            val navHostView = b.homeRoot.findViewById<android.view.View>(R.id.nav_host_fragment)
            navHostView?.isVisible = visible
        }
    }

    fun applyBottomNavSuppression(suppressed: Boolean) {
        isBottomNavSuppressed = suppressed
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateLocale()
    }

    var binding: ActivityMainBinding? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        mainActivity = this

        BookState.setup(this)

        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)

        val settingsManager = PreferenceManager.getDefaultSharedPreferences(this)
        CommonActivity.loadThemes(this)
        CommonActivity.init(this)

        super.onCreate(savedInstanceState)
        val mainBinding = ActivityMainBinding.inflate(layoutInflater)
        binding = mainBinding
        setContentView(mainBinding.root)

        val navHostFragment =
            supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as? NavHostFragment
        if (navHostFragment == null) {
            CrashLog.recordNonFatal(
                this,
                "STARTUP_NAV_HOST_MISSING",
                IllegalStateException("NavHostFragment missing after setContentView"),
            )
        }
        val navController = navHostFragment?.navController
        navControllerRef = navController

        val initialDestId = navController?.currentDestination?.id
        val initialPushed = initialDestId != null && initialDestId != R.id.navigation_empty_root
        isPushedFragmentVisible = initialPushed
        syncNavHostVisibility(initialPushed)

        navController?.addOnDestinationChangedListener { _: NavController, navDestination: NavDestination, _: Bundle? ->
            val pushed = navDestination.id != R.id.navigation_empty_root
            isPushedFragmentVisible = pushed
            syncNavHostVisibility(pushed)
        }

        mainBinding.composeRoot.apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val context = LocalContext.current
                val settingsFlow = remember(context.applicationContext ?: context) {
                    ThemeSettingsObserver.flow(context)
                }
                val snapshot by settingsFlow.collectAsState()
                val unreadUpdatesCount by UpdateCenterStore.unreadCount.collectAsState()

                CloudStreamThemeAppSettings(renderWallpaperBackdrop = false) {
                    val glassStyle = LocalGlassStyle.current
                    val backdropLayer = rememberGraphicsLayer()
                    var backdropRootInWindow by remember { mutableStateOf(Offset.Zero) }

                    BackHandler(enabled = !isPushedFragmentVisible && mainPageStack.isNotEmpty()) {
                        if (mainPageStack.isNotEmpty()) {
                            mainPageStack.removeAt(mainPageStack.lastIndex)
                        }
                    }

                    BackHandler(
                        enabled = !isPushedFragmentVisible &&
                            mainPageStack.isEmpty() &&
                            activeRootTabId != R.id.navigation_download
                    ) {
                        selectRootTab(R.id.navigation_download)
                    }

                    val backdropBgColor = MaterialTheme.colorScheme.background
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Recorded GPU backdrop layer containing opaque background + wallpaper + live tabs + Browse stack
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(backdropBgColor)
                                .onGloballyPositioned { coords ->
                                    val next = coords.positionInWindow()
                                    if (next != backdropRootInWindow) backdropRootInWindow = next
                                }
                                .drawWithContent {
                                    if (size.width > 0f && size.height > 0f) {
                                        backdropLayer.record {
                                            drawRect(color = backdropBgColor)
                                            this@drawWithContent.drawContent()
                                        }
                                        drawLayer(backdropLayer)
                                    } else {
                                        drawRect(color = backdropBgColor)
                                        this@drawWithContent.drawContent()
                                    }
                                },
                        ) {
                            if (snapshot.wallpaperUri.isNotBlank()) {
                                WallpaperBackdropOverlay(
                                    wallpaperUri = snapshot.wallpaperUri,
                                    blurLevel = snapshot.wallpaperBlur,
                                    dimPercent = snapshot.wallpaperDim,
                                    vignettePercent = snapshot.wallpaperVignette,
                                    grainPercent = snapshot.wallpaperGrain,
                                    performanceMode = snapshot.performanceMode,
                                    glassBlurPercent = snapshot.glassBlurPercent,
                                )
                            } else if (!snapshot.performanceMode && snapshot.glassBlurPercent > 0) {
                                AmbientCrystalBackdrop(
                                    blurPercent = snapshot.glassBlurPercent,
                                    performanceMode = snapshot.performanceMode,
                                )
                            }

                            // Persistent root tabs: stay alive in composition, 0 draw & 0 touch when hidden
                            visitedTabs.forEach { tabId ->
                                key(tabId) {
                                    val isTabActive = !isPushedFragmentVisible &&
                                        mainPageStack.isEmpty() &&
                                        activeRootTabId == tabId
                                    val tabOwner = remember(tabId) { getOrCreateTabOwner(tabId) }
                                    val tabAlphaState = animateFloatAsState(
                                        targetValue = if (isTabActive) 1f else 0f,
                                        animationSpec = if (glassStyle.performanceMode) snap() else tween(110),
                                        label = "RootTabAlpha_$tabId",
                                    )
                                    val isTabPlaced by remember {
                                        derivedStateOf { tabAlphaState.value > 0.005f }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .zIndex(if (isTabActive) 1f else 0f)
                                            .layout { measurable, constraints ->
                                                val placeable = measurable.measure(constraints)
                                                layout(placeable.width, placeable.height) {
                                                    if (isTabPlaced) {
                                                        placeable.placeRelative(0, 0)
                                                    }
                                                }
                                            }
                                            .graphicsLayer { alpha = tabAlphaState.value },
                                    ) {
                                        CompositionLocalProvider(
                                            LocalViewModelStoreOwner provides tabOwner,
                                            LocalIsActiveRoute provides isTabActive,
                                        ) {
                                            RenderRootTab(tabId = tabId, onRecreate = { recreate() })
                                        }
                                    }
                                }
                            }

                            // Pushed Browse / MainPage stack rendered directly in Compose (zero Fragment black flash)
                            mainPageStack.forEachIndexed { idx, entry ->
                                key(entry.key) {
                                    val isTop = !isPushedFragmentVisible && idx == mainPageStack.lastIndex
                                    val entryOwner = remember(entry.key) { getOrCreateMainPageOwner(entry.key) }
                                    DisposableEffect(entry.key) {
                                        onDispose {
                                            mainPageStoreOwners.remove(entry.key)?.viewModelStore?.clear()
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .zIndex(10f + idx),
                                    ) {
                                        CompositionLocalProvider(
                                            LocalViewModelStoreOwner provides entryOwner,
                                            LocalIsActiveRoute provides isTop,
                                        ) {
                                            val viewModel: MainPageViewModel2 = viewModel(
                                                factory = MainPageViewModel2.provideFactory(entry.args)
                                            )
                                            val state by viewModel.state.collectAsStateWithLifecycle()
                                            ObserveEffect(viewModel.effect) { effect ->
                                                when (effect) {
                                                    is MainPageEffect.ErrorLoading -> showToast(throwableToMessage(effect.error))
                                                }
                                            }
                                            MainPageScreen(state, viewModel::onAction)
                                        }
                                    }
                                }
                            }
                        }

                        // Pure-GPU floating crystal bottom navigation overlay
                        if (!isBottomNavSuppressed) {
                            val activeNavId = if (mainPageStack.isNotEmpty()) {
                                R.id.navigation_mainpage
                            } else {
                                activeRootTabId
                            }
                            KototoroBottomNav(
                                activeDestinationId = activeNavId,
                                unreadUpdatesCount = unreadUpdatesCount,
                                backdropLayer = backdropLayer,
                                backdropRootInWindow = backdropRootInWindow,
                                modifier = Modifier.align(Alignment.BottomCenter),
                                onSelectDestination = { destinationId ->
                                    if (mainPageStack.isEmpty() && activeRootTabId == destinationId) {
                                        return@KototoroBottomNav
                                    }
                                    selectRootTab(destinationId)
                                },
                            )
                        }

                        var nullableViewmodel by viewModel2
                        nullableViewmodel?.let { viewModel ->
                            val viewModelState by viewModel.state.collectAsState()
                            MainActivityScreen.Content(
                                state = viewModelState,
                                onAction = viewModel::onAction,
                                onDismissRequest = {
                                    nullableViewmodel = null
                                }
                            )
                        }

                        var showLaunchSplash by remember { mutableStateOf(!hasPlayedLaunchSplash && !initialPushed) }
                        if (showLaunchSplash) {
                            NovelIntentLaunchSplash(
                                onFinished = {
                                    hasPlayedLaunchSplash = true
                                    showLaunchSplash = false
                                }
                            )
                        }
                    }
                }
            }
        }

        navOptions = NavOptions.Builder()
            .setLaunchSingleTop(true)
            .setEnterAnim(0)
            .setExitAnim(0)
            .setPopEnterAnim(0)
            .setPopExitAnim(0)
            .apply {
                navController?.graph?.startDestinationId?.let { startId ->
                    setPopUpTo(startId, false)
                }
            }
            .build()

        mainBinding.root.post {
            runCatching {
                val apiNames = getApiSettings()
                providersActive = apiNames
                settingsManager.edit {
                    putStringSet(getString(R.string.search_providers_list_key), providersActive)
                }
            }.onFailure { CrashLog.recordNonFatal(this, "STARTUP_API_SETTINGS", it) }

            runCatching { handleIntent(intent) }
                .onFailure { CrashLog.recordNonFatal(this, "STARTUP_HANDLE_INTENT", it) }

            if (!checkWrite()) {
                safe { requestRW() }
            }
            requestNotificationsSafely()

            ioSafe {
                UpdateCenterStore.ensureLoaded(applicationContext)
                UpdatesWorkScheduler.syncFromSettings(applicationContext)
            }

            printProviders()
        }

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    runCatching {
                        window?.navigationBarColor = colorFromAttribute(R.attr.primaryGrayBackground)
                    }
                    updateLocale()

                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        )
    }

    override fun onDestroy() {
        rootTabStoreOwners.values.forEach { it.viewModelStore.clear() }
        rootTabStoreOwners.clear()
        mainPageStoreOwners.values.forEach { it.viewModelStore.clear() }
        mainPageStoreOwners.clear()
        super.onDestroy()
    }

    fun test() {
    }
}

@Composable
private fun RenderRootTab(
    @IdRes tabId: Int,
    onRecreate: () -> Unit,
) {
    when (tabId) {
        R.id.navigation_download -> DownloadScreen.Content()
        R.id.navigation_search -> SearchScreen.Content()
        R.id.navigation_history -> HistoryScreen.Content()
        R.id.navigation_updates -> UpdatesScreen.Content()
        R.id.navigation_homepage -> HomeScreen.Content()
        R.id.navigation_settings -> {
            val locale by rememberAppSettings().ui.locale.collectPrefAsState()
            LaunchedEffectSkipFirst(locale) {
                onRecreate()
            }
            SettingScreen.Content()
        }
    }
}