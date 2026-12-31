package com.lagradost.quicknovel.ui.download

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lagradost.cloudstream4.compose.ActionDialog
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.CoverAuraCache
import com.lagradost.cloudstream4.compose.CrystalDropdownMenu
import com.lagradost.cloudstream4.compose.EnableDialogWindowBlur
import com.lagradost.cloudstream4.compose.GlassCardShape
import com.lagradost.cloudstream4.compose.LocalGlassStyle
import com.lagradost.cloudstream4.compose.LocalIsActiveRoute
import com.lagradost.cloudstream4.compose.OvalRowShape
import com.lagradost.cloudstream4.compose.PosterShape
import com.lagradost.cloudstream4.compose.Screen
import com.lagradost.cloudstream4.compose.SinglePairSelectDialog
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.compose.crystalDialogContainerColor
import com.lagradost.cloudstream4.compose.glassPressScale
import com.lagradost.cloudstream4.compose.interactiveFrostTouch
import com.lagradost.cloudstream4.compose.liquidGlass
import com.lagradost.cloudstream4.rememberAppSettings
import com.lagradost.cloudstream4.theme.CloudStreamPreviewTheme
import com.lagradost.quicknovel.MainActivity
import com.lagradost.quicknovel.R
import com.lagradost.quicknovel.compose.CustomFlexibleTopAppBar
import com.lagradost.quicknovel.compose.IsScrolling
import com.lagradost.quicknovel.compose.RootBaseSearchBar
import com.lagradost.quicknovel.ui.ReadType
import com.lagradost.quicknovel.ui.common.HorizontalTextTab
import com.lagradost.quicknovel.ui.common.ImmutableSearchList
import com.lagradost.quicknovel.ui.common.ImmutableSearchResponse
import com.lagradost.quicknovel.ui.common.SearchList
import com.lagradost.quicknovel.ui.common.SearchResponseAction
import com.lagradost.quicknovel.ui.common.SearchResponseOperation
import com.lagradost.quicknovel.ui.common.SortingMethodPair
import com.lagradost.quicknovel.ui.common.SortingMethodType
import com.lagradost.quicknovel.ui.common.normalSortingMethods
import com.lagradost.quicknovel.ui.common.sortingMethods
import com.lagradost.quicknovel.util.BulkMigrationEntry
import com.lagradost.quicknovel.util.BulkMigrationStatus
import coil3.compose.AsyncImage
import com.mihon.material.padding
import com.mihon.presentation.settings.collectAsState
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

object DownloadScreen : Screen {
    @Composable
    override fun Content() {
        val settings = rememberAppSettings()
        val viewModel = viewModel<DownloadViewModel2> { DownloadViewModel2(settings) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        DownloadScreen(state, viewModel::onAction)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadScreen(
    state: DownloadPageState,
    onAction: (DownloadPageAction) -> Unit
) {
    val isActive = LocalIsActiveRoute.current
    BackHandler(enabled = isActive && state.selectionMode) {
        onAction(DownloadPageAction.ExitSelectionMode)
    }

    LibraryDialogs(
        state = state,
        onAction = onAction,
    )

    val store = rememberAppSettings()
    val displayModeInt by store.downloads.displayMode.collectAsState()
    val displayMode = remember(displayModeInt) { LibraryDisplayMode.from(displayModeInt) }
    val isRow = displayMode == LibraryDisplayMode.List
    val compactGrid = displayMode == LibraryDisplayMode.CompactGrid
    val haptic = LocalHapticFeedback.current

    val neoNexusImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onAction(DownloadPageAction.ImportNeoNexusPack(uri))
        }
    }

    val tabLabels = remember(state.categories, state.pages, state.neoNexusPacks.size) {
        state.categories.mapIndexed { idx, cat ->
            val count = if (cat.id == LibraryCategoryDefaults.NEONEXUS_CATEGORY_ID) {
                state.neoNexusPacks.size
            } else {
                state.pages.getOrNull(idx)?.sorted?.size ?: 0
            }
            "${cat.name} ($count)"
        }.toPersistentList()
    }

    val safePageCount = state.categories.size.coerceAtLeast(1)
    val pagerState = rememberPagerState(
        initialPage = state.activePage.coerceIn(0, safePageCount - 1),
        pageCount = { state.categories.size }
    )
    val hasContentReady = state.pages.isNotEmpty() && state.categories.isNotEmpty()
    val displayedPage = if (hasContentReady) {
        pagerState.currentPage.coerceIn(0, state.categories.lastIndex)
    } else {
        state.activePage.coerceIn(0, (state.categories.size - 1).coerceAtLeast(0))
    }
    val displayedCategory = state.categories.getOrNull(displayedPage)
    val isOnNeoNexusTab = displayedCategory?.id == LibraryCategoryDefaults.NEONEXUS_CATEGORY_ID
    val activeNeoNexusPack = remember(state.activeNeoNexusPackId, state.neoNexusPacks) {
        val id = state.activeNeoNexusPackId ?: return@remember null
        state.neoNexusPacks.firstOrNull { it.id == id }
    }

    val latestActivePage by rememberUpdatedState(state.activePage)
    val latestPageCount by rememberUpdatedState(state.categories.size)
    var lastObservedSettled by remember { mutableIntStateOf(pagerState.settledPage) }
    var programmaticTargetPage by remember { mutableStateOf<Int?>(null) }
    var programmaticSyncSeq by remember { mutableIntStateOf(0) }

    LaunchedEffect(hasContentReady, state.activePage, state.categories.size) {
        if (!hasContentReady) return@LaunchedEffect
        val maxIdx = state.categories.lastIndex
        val target = state.activePage.coerceIn(0, maxIdx)
        if (pagerState.currentPage != target) {
            val seq = ++programmaticSyncSeq
            programmaticTargetPage = target
            try {
                pagerState.scrollToPage(target)
            } finally {
                lastObservedSettled = pagerState.settledPage.coerceIn(0, maxIdx)
                if (programmaticSyncSeq == seq) {
                    programmaticTargetPage = null
                }
            }
        } else {
            lastObservedSettled = pagerState.settledPage.coerceIn(0, maxIdx)
        }
    }

    LaunchedEffect(hasContentReady, pagerState) {
        if (!hasContentReady) return@LaunchedEffect
        lastObservedSettled = pagerState.settledPage.coerceIn(0, (latestPageCount - 1).coerceAtLeast(0))
        snapshotFlow {
            Triple(pagerState.settledPage, pagerState.isScrollInProgress, latestPageCount)
        }
            .distinctUntilChanged()
            .collect { (settled, scrolling, count) ->
                if (scrolling || count <= 0) return@collect
                val bounded = settled.coerceIn(0, count - 1)
                val inFlightTarget = programmaticTargetPage
                if (inFlightTarget != null && inFlightTarget != bounded) return@collect
                if (bounded != lastObservedSettled) {
                    lastObservedSettled = bounded
                    if (bounded != latestActivePage) {
                        onAction(DownloadPageAction.SelectPage(bounded))
                    }
                }
            }
    }

    val isCurrentPageEmpty = remember(
        displayedPage,
        state.categories,
        state.pages,
        state.neoNexusPacks,
        state.query,
    ) {
        val cat = state.categories.getOrNull(displayedPage)
        if (cat?.id == LibraryCategoryDefaults.NEONEXUS_CATEGORY_ID) {
            val q = state.query.trim()
            if (q.isBlank()) {
                state.neoNexusPacks.isEmpty()
            } else {
                state.neoNexusPacks.none { it.name.contains(q, ignoreCase = true) }
            }
        } else {
            state.pages.getOrNull(displayedPage)?.sorted?.isEmpty() ?: true
        }
    }

    DisposableEffect(isActive, activeNeoNexusPack != null) {
        val shouldHide = isActive && activeNeoNexusPack != null
        MainActivity.setBottomNavSuppressed(shouldHide)
        onDispose {
            if (shouldHide) {
                MainActivity.setBottomNavSuppressed(false)
            }
        }
    }

    val totalUniqueLibraryBooks = remember(state.pages) {
        state.pages.flatMap { it.data.keys }.distinct().size
    }

    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(snapAnimationSpec = null)
    LaunchedEffect(displayedPage, isOnNeoNexusTab, isCurrentPageEmpty, isActive) {
        if ((isCurrentPageEmpty || scrollBehavior.state.heightOffset != 0f)) {
            scrollBehavior.state.heightOffset = 0f
        }
    }
    val glassStyle = LocalGlassStyle.current
    val hasWallpaper = glassStyle.hasWallpaper
    val blurBoost = (glassStyle.glassBlurPercent.coerceIn(0, 100) / 100f) * 0.05f
    val headerWashAlpha = if (hasWallpaper) {
        (glassStyle.containerAlpha * 0.16f + blurBoost).coerceIn(0.08f, 0.24f)
    } else {
        (glassStyle.containerAlpha * 0.56f + blurBoost * 0.5f).coerceIn(0.32f, 0.68f)
    }
    val searchState = rememberTextFieldState()

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = if (hasWallpaper) Color.Transparent else MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            CustomFlexibleTopAppBar(
                scrollBehavior = scrollBehavior,
                containerColor = MaterialTheme.colorScheme.background.copy(alpha = headerWashAlpha),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state.selectionMode) {
                        LibrarySelectionActionBar(
                            selectedCount = state.selectedIds.size,
                            selectedIds = state.selectedIds.toList(),
                            onAction = onAction,
                        )
                    } else {
                        LibraryHeaderControls(
                            totalUniqueBooks = totalUniqueLibraryBooks,
                            displayMode = displayMode,
                            quickFilter = state.quickFilter,
                            sourceFilter = state.sourceFilter,
                            availableSources = state.availableSources,
                            selectionMode = state.selectionMode,
                            activeCategory = displayedCategory,
                            onAction = onAction,
                        )
                    }

                    RootBaseSearchBar(
                        textFieldState = searchState,
                        onQueryChange = { query ->
                            onAction(DownloadPageAction.Search(query))
                        },
                        onSearch = { query ->
                            onAction(DownloadPageAction.Search(query))
                        },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.search_icon),
                                contentDescription = stringResource(R.string.search),
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        placeholder = if (isOnNeoNexusTab) {
                            "Search ${state.collectionsTabName}..."
                        } else {
                            stringResource(R.string.search_downloads)
                        },
                        windowInsets = WindowInsets(0),
                    )

                    if (!state.selectionMode && !isOnNeoNexusTab) {
                        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                items(LibraryQuickFilter.entries, key = { it.name }, contentType = { "quick_filter_chip" }) { filter ->
                                    val selected = state.quickFilter == filter
                                    val chipInteraction = remember { MutableInteractionSource() }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier
                                            .glassPressScale(chipInteraction, pressedScale = 0.94f)
                                            .liquidGlass(
                                                shape = CircleShape,
                                                containerAlpha = if (selected) 0.42f else 0.28f,
                                                borderAlpha = if (selected) 0.42f else maxOf(glassStyle.borderAlpha, 0.14f),
                                                accentGlow = selected,
                                                tint = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.20f) else Color.Unspecified,
                                            )
                                            .interactiveFrostTouch(shape = CircleShape)
                                            .clickable(
                                                interactionSource = chipInteraction,
                                                indication = ripple(bounded = true),
                                                onClick = { onAction(DownloadPageAction.SetQuickFilter(filter)) },
                                            )
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            text = filter.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                                state.sourceFilter?.let { src ->
                                    item(key = "active_src") {
                                        ActiveLibraryFilterPill(
                                            label = src,
                                            onClear = { onAction(DownloadPageAction.SetSourceFilter(null)) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    val headerDividerBase = MaterialTheme.colorScheme.onBackground
                    val headerDividerAlpha = if (hasWallpaper) maxOf(glassStyle.borderAlpha * 0.70f, 0.10f) else 0.10f
                    val headerDividerBrush = remember(headerDividerBase, headerDividerAlpha) {
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                headerDividerBase.copy(alpha = headerDividerAlpha),
                                Color.Transparent,
                            )
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(headerDividerBrush)
                    )
                }
            }
        },
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection)
    ) { innerPadding ->
        if (!hasContentReady) return@Scaffold

        Box(modifier = Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                key = { page -> state.categories.getOrNull(page)?.id ?: "fallback_$page" },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = innerPadding.calculateStartPadding(LocalLayoutDirection.current),
                        end = innerPadding.calculateEndPadding(LocalLayoutDirection.current),
                        top = innerPadding.calculateTopPadding()
                    )
                    .clipToBounds()
            ) { page ->
                val category = state.categories.getOrNull(page)
                if (category?.id == LibraryCategoryDefaults.NEONEXUS_CATEGORY_ID) {
                    NeoNexusTabGrid(
                        packs = state.neoNexusPacks,
                        columns = state.neoNexusColumns,
                        tabName = state.collectionsTabName,
                        onRenameTab = { name -> onAction(DownloadPageAction.RenameCollectionsTab(name)) },
                        onSetColumns = { cols -> onAction(DownloadPageAction.SetNeoNexusColumns(cols)) },
                        query = state.query,
                        onOpenPack = { packId -> onAction(DownloadPageAction.OpenNeoNexusPack(packId)) },
                        onRenamePack = { packId, name -> onAction(DownloadPageAction.RenameNeoNexusPack(packId, name)) },
                        onToggleLockPack = { packId -> onAction(DownloadPageAction.ToggleLockNeoNexusPack(packId)) },
                        onExportPack = { packId -> onAction(DownloadPageAction.ExportNeoNexusPack(packId)) },
                        onDeletePack = { packId -> onAction(DownloadPageAction.DeleteNeoNexusPack(packId)) },
                        onConvertToCategory = { packId, removeAfter ->
                            onAction(DownloadPageAction.ConvertNeoNexusToCategory(packId, removeAfter))
                        },
                        onBulkMigratePack = { packId ->
                            onAction(DownloadPageAction.OpenBulkMigrateForPack(packId))
                        },
                        onImportPack = {
                            runCatching {
                                neoNexusImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            }
                        },
                        onConvertCategory = { onAction(DownloadPageAction.ShowManageCategories) },
                    )
                } else {
                    DownloadRow(
                        isRow = isRow,
                        compactGrid = compactGrid,
                        index = page,
                        isDownloadsTab = category?.id == LibraryCategoryDefaults.DOWNLOADS_CATEGORY_ID,
                        categoryName = category?.name ?: "",
                        row = state.pages.getOrNull(page) ?: ImmutableSearchList(),
                        selectionMode = state.selectionMode,
                        selectedIds = state.selectedIds,
                        onAction = onAction,
                        scrollingChange = { }
                    )
                }
            }

            // Single NeoQN-style floating Sort By crystal-glass circle right above the sliding category capsule
            if (!isOnNeoNexusTab) {
                val sortShape = CircleShape
                val sortInteraction = remember { MutableInteractionSource() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 16.dp, bottom = 148.dp)
                        .size(54.dp)
                        .glassPressScale(sortInteraction, pressedScale = 0.92f)
                        .clip(sortShape)
                        .liquidGlass(
                            shape = sortShape,
                            containerAlpha = if (hasWallpaper) {
                                (glassStyle.containerAlpha * 0.44f).coerceIn(0.22f, 0.54f)
                            } else {
                                (glassStyle.containerAlpha * 0.64f).coerceIn(0.36f, 0.72f)
                            },
                            borderAlpha = maxOf(glassStyle.borderAlpha * 1.35f, 0.26f),
                            accentGlow = true,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                        )
                        .interactiveFrostTouch(shape = sortShape)
                        .clickable(
                            interactionSource = sortInteraction,
                            indication = ripple(),
                        ) {
                            if (glassStyle.tactileResponse) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onAction(DownloadPageAction.ShowSorting)
                        },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sort_24dp),
                        contentDescription = stringResource(R.string.filter_dialog_sort_by),
                        modifier = Modifier.size(23.dp),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 82.dp),
            ) {
                HorizontalTextTab(
                    pagerState = pagerState,
                    labels = tabLabels,
                    containerColor = Color.Transparent,
                    edgePadding = 10.dp,
                )
            }
        }
    }

    if (activeNeoNexusPack != null) {
        val customCategories = remember(state.categories) {
            state.categories.filter { !it.isSystem }
        }
        NeoNexusPackDetailOverlay(
            pack = activeNeoNexusPack,
            columns = state.neoNexusColumns,
            customCategories = customCategories,
            allPacks = state.neoNexusPacks,
            collectionsTabName = state.collectionsTabName,
            onSetColumns = { cols -> onAction(DownloadPageAction.SetNeoNexusColumns(cols)) },
            onBack = { onAction(DownloadPageAction.CloseNeoNexusPack) },
            onOpenNovel = { entry -> onAction(DownloadPageAction.OpenNeoNexusNovel(entry, openPreview = false)) },
            onOpenNovelInfo = { entry -> onAction(DownloadPageAction.OpenNeoNexusNovel(entry, openPreview = true)) },
            onToggleLock = { onAction(DownloadPageAction.ToggleLockNeoNexusPack(activeNeoNexusPack.id)) },
            onExport = { onAction(DownloadPageAction.ExportNeoNexusPack(activeNeoNexusPack.id)) },
            onRename = { newName -> onAction(DownloadPageAction.RenameNeoNexusPack(activeNeoNexusPack.id, newName)) },
            onDelete = { onAction(DownloadPageAction.DeleteNeoNexusPack(activeNeoNexusPack.id)) },
            onRemoveNovel = { novelId -> onAction(DownloadPageAction.RemoveNovelFromNeoNexusPack(activeNeoNexusPack.id, novelId)) },
            onMoveNovel = { entry, target ->
                onAction(DownloadPageAction.MoveCollectionNovel(activeNeoNexusPack.id, entry, target))
            },
            onBulkMigrate = { onAction(DownloadPageAction.OpenBulkMigrateForPack(activeNeoNexusPack.id)) },
            onConvertToCategory = { removeAfter ->
                onAction(DownloadPageAction.ConvertNeoNexusToCategory(activeNeoNexusPack.id, removeAfter))
            },
        )
    }
    }
}

@Composable
private fun LibraryHeaderActionPill(
    iconRes: Int,
    contentDescription: String,
    active: Boolean = false,
    showBadgeDot: Boolean = false,
    onClick: () -> Unit,
) {
    val glassStyle = LocalGlassStyle.current
    val pillShape = CircleShape
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(36.dp)
            .glassPressScale(interactionSource, pressedScale = 0.90f)
            .liquidGlass(
                shape = pillShape,
                containerAlpha = if (active) {
                    0.26f
                } else if (glassStyle.hasWallpaper) {
                    0.48f
                } else {
                    0.76f
                },
                borderAlpha = if (active) 0.55f else maxOf(glassStyle.borderAlpha, 0.16f),
                accentGlow = active,
            )
            .interactiveFrostTouch(shape = CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick,
            ),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            modifier = Modifier.size(18.dp),
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
        if (showBadgeDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-5).dp, y = 5.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = CircleShape,
                    )
            )
        }
    }
}

@Composable
private fun ActiveLibraryFilterPill(
    label: String,
    onClear: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = Color.Transparent,
        modifier = Modifier
            .liquidGlass(
                shape = CircleShape,
                containerAlpha = 0.24f,
                borderAlpha = 0.42f,
                accentGlow = true,
            )
            .interactiveFrostTouch(shape = CircleShape)
            .clickable(onClick = onClear),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                painter = painterResource(R.drawable.close_24px),
                contentDescription = "Clear filter",
                modifier = Modifier.size(12.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryHeaderControls(
    totalUniqueBooks: Int,
    displayMode: LibraryDisplayMode,
    quickFilter: LibraryQuickFilter,
    sourceFilter: String?,
    availableSources: PersistentList<String>,
    selectionMode: Boolean,
    activeCategory: LibraryCategory?,
    onAction: (DownloadPageAction) -> Unit,
) {
    val hasActiveFilter = quickFilter != LibraryQuickFilter.All || sourceFilter != null
    val bookWord = if (totalUniqueBooks == 1) "book" else "books"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
        ) {
            Text(
                text = stringResource(R.string.library_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$totalUniqueBooks $bookWord · ${displayMode.label}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Exact requested icon order: Tick, Four-square grid, Folder, Plus, Filter (rightmost)
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            LibraryHeaderActionPill(
                iconRes = if (selectionMode) R.drawable.close_24px else R.drawable.ic_baseline_check_24,
                contentDescription = if (selectionMode) "Exit selection" else "Multi-select",
                active = selectionMode,
                onClick = {
                    if (selectionMode) {
                        onAction(DownloadPageAction.ExitSelectionMode)
                    } else {
                        onAction(DownloadPageAction.EnterSelectionMode())
                    }
                },
            )
            LibraryHeaderActionPill(
                iconRes = R.drawable.ic_baseline_grid_view_24,
                contentDescription = "Display mode: ${displayMode.label}",
                active = displayMode != LibraryDisplayMode.List,
                onClick = { onAction(DownloadPageAction.CycleDisplayMode) },
            )
            LibraryHeaderActionPill(
                iconRes = R.drawable.folder_24px,
                contentDescription = "Manage categories",
                onClick = { onAction(DownloadPageAction.ShowManageCategories) },
            )

            var addMenuExpanded by remember { mutableStateOf(false) }
            Box {
                LibraryHeaderActionPill(
                    iconRes = R.drawable.ic_baseline_add_24,
                    contentDescription = stringResource(R.string.import_epub),
                    onClick = { addMenuExpanded = true },
                )
                CrystalDropdownMenu(
                    expanded = addMenuExpanded,
                    onDismissRequest = { addMenuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.import_epub)) },
                        onClick = {
                            addMenuExpanded = false
                            MainActivity.importEpub()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.import_epubs)) },
                        onClick = {
                            addMenuExpanded = false
                            MainActivity.importEpubs()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.refresh)) },
                        onClick = {
                            addMenuExpanded = false
                            onAction(DownloadPageAction.Refresh)
                        }
                    )
                }
            }

            var filterMenuExpanded by remember { mutableStateOf(false) }
            Box {
                LibraryHeaderActionPill(
                    iconRes = R.drawable.ic_baseline_tune_24,
                    contentDescription = "Filter library",
                    active = hasActiveFilter,
                    showBadgeDot = hasActiveFilter,
                    onClick = { filterMenuExpanded = true },
                )
                CrystalDropdownMenu(
                    expanded = filterMenuExpanded,
                    onDismissRequest = { filterMenuExpanded = false },
                ) {
                    LibraryQuickFilter.entries.forEach { filter ->
                        val selected = quickFilter == filter
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = filter.label,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                            },
                            trailingIcon = if (selected) {
                                {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_baseline_check_24),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            } else null,
                            onClick = {
                                filterMenuExpanded = false
                                onAction(DownloadPageAction.SetQuickFilter(filter))
                            },
                        )
                    }
                    if (availableSources.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "All sources",
                                    fontWeight = if (sourceFilter == null) FontWeight.Bold else FontWeight.Normal,
                                    color = if (sourceFilter == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                            },
                            trailingIcon = if (sourceFilter == null) {
                                {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_baseline_check_24),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            } else null,
                            onClick = {
                                filterMenuExpanded = false
                                onAction(DownloadPageAction.SetSourceFilter(null))
                            },
                        )
                        availableSources.forEach { api ->
                            val selected = sourceFilter == api
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = api,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                trailingIcon = if (selected) {
                                    {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_baseline_check_24),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                } else null,
                                onClick = {
                                    filterMenuExpanded = false
                                    onAction(DownloadPageAction.SetSourceFilter(api))
                                },
                            )
                        }
                    }
                    if (activeCategory != null &&
                        activeCategory.id != LibraryCategoryDefaults.NEONEXUS_CATEGORY_ID
                    ) {
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_baseline_collections_bookmark_24),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            text = {
                                Text(
                                    text = "Convert '${activeCategory.name}' to folder",
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            onClick = {
                                filterMenuExpanded = false
                                onAction(DownloadPageAction.ConvertCategoryToNeoNexus(activeCategory.id))
                            },
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_baseline_swap_horiz_24),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        text = {
                            Text(
                                text = "Bulk migrate sources...",
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        },
                        onClick = {
                            filterMenuExpanded = false
                            onAction(DownloadPageAction.OpenBulkMigrate())
                        },
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun LibrarySelectionActionBar(
    selectedCount: Int,
    selectedIds: List<Int>,
    onAction: (DownloadPageAction) -> Unit,
) {
    val dockShape = OvalRowShape(26.dp)
    val itemsEnabled = selectedIds.isNotEmpty()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .liquidGlass(
                shape = dockShape,
                borderAlpha = maxOf(LocalGlassStyle.current.borderAlpha * 1.25f, 0.24f),
                accentGlow = true,
            )
            .interactiveFrostTouch(shape = dockShape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                    .border(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.36f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text(
                    text = "$selectedCount selected",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val selectAllInteraction = remember { MutableInteractionSource() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .glassPressScale(selectAllInteraction, pressedScale = 0.94f)
                        .liquidGlass(
                            shape = CircleShape,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            borderAlpha = 0.24f,
                        )
                        .interactiveFrostTouch(shape = CircleShape)
                        .clickable(
                            interactionSource = selectAllInteraction,
                            indication = ripple(bounded = true),
                            onClick = { onAction(DownloadPageAction.SelectAllOnCurrentPage) },
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "Select All",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                val closeInteraction = remember { MutableInteractionSource() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .glassPressScale(closeInteraction, pressedScale = 0.90f)
                        .liquidGlass(shape = CircleShape)
                        .interactiveFrostTouch(shape = CircleShape)
                        .clickable(
                            interactionSource = closeInteraction,
                            indication = ripple(bounded = true),
                            onClick = { onAction(DownloadPageAction.ExitSelectionMode) },
                        ),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.close_24px),
                        contentDescription = "Exit selection",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            val selectionActions = listOf(
                Triple(R.drawable.folder_24px, "Move or organize novels") {
                    onAction(DownloadPageAction.ShowBatchMove(selectedIds))
                },
                Triple(R.drawable.ic_baseline_bookmark_24, "Set reading status") {
                    onAction(DownloadPageAction.ShowBatchSetStatus(selectedIds))
                },
                Triple(R.drawable.ic_baseline_swap_horiz_24, "Migrate selected novels") {
                    onAction(DownloadPageAction.OpenBulkMigrate(selectedIds))
                },
                Triple(R.drawable.refresh, "Refresh selected downloads") {
                    onAction(DownloadPageAction.BatchRefreshDownloads(selectedIds))
                },
                Triple(R.drawable.delete_24px, "Delete selected") {
                    onAction(DownloadPageAction.AskBatchDelete(selectedIds))
                },
            )
            selectionActions.forEachIndexed { index, (iconRes, desc, onClick) ->
                val itemInteraction = remember(index) { MutableInteractionSource() }
                val isPrimary = index == 2
                val isDanger = index == 4
                val tintColor = when {
                    !itemsEnabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.36f)
                    isDanger -> MaterialTheme.colorScheme.error
                    isPrimary -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurface
                }
                val bgTint = when {
                    !itemsEnabled -> Color.Transparent
                    isDanger -> MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                    isPrimary -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    else -> Color.Transparent
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .glassPressScale(itemInteraction, pressedScale = 0.90f)
                        .liquidGlass(
                            shape = CircleShape,
                            tint = bgTint,
                            borderAlpha = if (itemsEnabled && (isPrimary || isDanger)) 0.30f else 0.18f,
                        )
                        .interactiveFrostTouch(enabled = itemsEnabled, shape = CircleShape)
                        .clickable(
                            enabled = itemsEnabled,
                            interactionSource = itemInteraction,
                            indication = ripple(bounded = true),
                            onClick = onClick,
                        ),
                ) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = desc,
                        tint = tintColor,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun LibraryDialogs(
    state: DownloadPageState,
    onAction: (DownloadPageAction) -> Unit,
) {
    when (val dialog = state.dialog) {
        is DownloadDialog.DeleteBookmark -> {
            ActionDialog(
                title = stringResource(R.string.remove),
                text = stringResource(
                    R.string.remove_from_bookmarks_format,
                    dialog.item.name
                ),
                confirmText = stringResource(R.string.remove),
                dismissText = stringResource(R.string.cancel),
                dismiss = { onAction(DownloadPageAction.DismissDialog) },
                confirm = {
                    onAction(DownloadPageAction.DismissDialog)
                    onAction(
                        DownloadPageAction.ResultAction(
                            SearchResponseAction(dialog.item, SearchResponseOperation.Delete)
                        )
                    )
                }
            )
        }

        is DownloadDialog.DeleteItem -> {
            ActionDialog(
                title = stringResource(R.string.delete),
                text = stringResource(
                    R.string.permanently_delete_format,
                    dialog.item.name
                ),
                confirmText = stringResource(R.string.delete),
                dismissText = stringResource(R.string.cancel),
                dismiss = { onAction(DownloadPageAction.DismissDialog) },
                confirm = {
                    onAction(DownloadPageAction.DismissDialog)
                    onAction(
                        DownloadPageAction.ResultAction(
                            SearchResponseAction(dialog.item, SearchResponseOperation.Delete)
                        )
                    )
                }
            )
        }

        DownloadDialog.SortBookmarks -> {
            SortDialog(
                items = normalSortingMethods,
                sortingMethod = state.bookmarkSortingMethod,
                dismiss = { onAction(DownloadPageAction.DismissDialog) },
                select = { key ->
                    onAction(DownloadPageAction.DismissDialog)
                    onAction(DownloadPageAction.SelectSortingMethod(regularSortingMethod = key))
                }
            )
        }

        DownloadDialog.SortDownloads -> {
            SortDialog(
                items = sortingMethods,
                sortingMethod = state.downloadSortingMethod,
                dismiss = { onAction(DownloadPageAction.DismissDialog) },
                select = { key ->
                    onAction(DownloadPageAction.DismissDialog)
                    onAction(DownloadPageAction.SelectSortingMethod(downloadSortingMethod = key))
                }
            )
        }

        DownloadDialog.ManageCategories -> {
            val importLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    onAction(DownloadPageAction.ImportCategoryPack(uri))
                }
            }
            val importNeoNexusLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    onAction(DownloadPageAction.ImportNeoNexusPack(uri))
                }
            }
            val editableCategories = remember(state.categories) {
                state.categories.filterNot { it.id == LibraryCategoryDefaults.NEONEXUS_CATEGORY_ID }
            }
            val counts = remember(state.categories, state.pages) {
                state.categories.mapIndexed { idx, cat ->
                    cat.id to (state.pages.getOrNull(idx)?.data?.size ?: 0)
                }.toMap()
            }
            ManageCategoriesDialog(
                categories = editableCategories,
                categoryCounts = counts,
                collectionsTabName = state.collectionsTabName,
                collectionsCount = state.neoNexusPacks.size,
                onRenameCollectionsTab = { name -> onAction(DownloadPageAction.RenameCollectionsTab(name)) },
                onAdd = { name -> onAction(DownloadPageAction.AddCategory(name)) },
                onRename = { id, name -> onAction(DownloadPageAction.RenameCategory(id, name)) },
                onDelete = { id -> onAction(DownloadPageAction.DeleteCategory(id)) },
                onMove = { id, delta -> onAction(DownloadPageAction.MoveCategory(id, delta)) },
                onExport = { id -> onAction(DownloadPageAction.ExportCategory(id)) },
                onConvertToNeoNexus = { id -> onAction(DownloadPageAction.ConvertCategoryToNeoNexus(id)) },
                onImport = {
                    runCatching {
                        importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }
                },
                onImportNeoNexus = {
                    runCatching {
                        importNeoNexusLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }
                },
                onDismiss = { onAction(DownloadPageAction.DismissDialog) },
            )
        }

        is DownloadDialog.AssignCategories -> {
            AssignCategoriesDialog(
                novelIds = dialog.novelIds,
                categories = state.categories.filter { !it.isSystem },
                assignments = state.categoryAssignments,
                onToggle = { categoryId, assigned ->
                    onAction(
                        DownloadPageAction.SetCategoryAssignment(
                            novelIds = dialog.novelIds,
                            categoryId = categoryId,
                            assigned = assigned,
                        )
                    )
                },
                onAddCategory = { name -> onAction(DownloadPageAction.AddCategory(name)) },
                onDismiss = { onAction(DownloadPageAction.DismissDialog) },
            )
        }

        is DownloadDialog.BatchSetStatus -> {
            BatchSetStatusDialog(
                count = dialog.novelIds.size,
                onSelect = { readType ->
                    onAction(DownloadPageAction.BatchSetStatus(dialog.novelIds, readType))
                },
                onDismiss = { onAction(DownloadPageAction.DismissDialog) },
            )
        }

        is DownloadDialog.BatchDeleteConfirm -> {
            val activeCategory = state.categories.getOrNull(state.activePage)
            val actionLabel = when {
                activeCategory?.id == LibraryCategoryDefaults.DOWNLOADS_CATEGORY_ID ->
                    "Permanently delete ${dialog.novelIds.size} selected downloaded book(s)?"
                activeCategory != null && !activeCategory.isSystem ->
                    "Remove ${dialog.novelIds.size} selected book(s) from '${activeCategory.name}'?"
                else ->
                    "Remove ${dialog.novelIds.size} selected book(s) from bookmarks?"
            }
            ActionDialog(
                title = stringResource(R.string.delete),
                text = actionLabel,
                confirmText = stringResource(R.string.delete),
                dismissText = stringResource(R.string.cancel),
                dismiss = { onAction(DownloadPageAction.DismissDialog) },
                confirm = { onAction(DownloadPageAction.ConfirmBatchDelete(dialog.novelIds)) },
            )
        }

        is DownloadDialog.BatchMove -> {
            BatchMoveDialog(
                dialog = dialog,
                categories = state.categories,
                packs = state.neoNexusPacks,
                collectionsTabName = state.collectionsTabName,
                onConfirmMove = { target, removeFromSource ->
                    onAction(
                        DownloadPageAction.BatchMoveNovels(
                            novelIds = dialog.novelIds,
                            target = target,
                            removeFromSource = removeFromSource,
                        )
                    )
                },
                onDismiss = { onAction(DownloadPageAction.DismissDialog) },
            )
        }

        is DownloadDialog.BulkMigrate -> {
            BulkMigrateDialog(
                dialog = dialog,
                onAction = onAction,
            )
        }

        null -> Unit
    }
}

@Composable
private fun ManageCategoriesDialog(
    categories: List<LibraryCategory>,
    categoryCounts: Map<Int, Int>,
    collectionsTabName: String,
    collectionsCount: Int,
    onRenameCollectionsTab: (String) -> Unit,
    onAdd: (String) -> Unit,
    onRename: (Int, String) -> Unit,
    onDelete: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onExport: (Int) -> Unit,
    onConvertToNeoNexus: (Int) -> Unit,
    onImport: () -> Unit,
    onImportNeoNexus: () -> Unit,
    onDismiss: () -> Unit,
) {
    var newName by remember { mutableStateOf("") }
    var editingId by remember { mutableStateOf<Int?>(null) }
    var editingName by remember { mutableStateOf("") }
    val glassStyle = LocalGlassStyle.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = crystalDialogContainerColor(0.92f),
        shape = GlassCardShape(),
        title = {
            EnableDialogWindowBlur()
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Library Categories",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Organize, share & import full folders with covers preserved",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("New folder name") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        enabled = newName.isNotBlank() &&
                            categories.count { !it.isSystem } < LibraryCategoryDefaults.MAX_CUSTOM_CATEGORIES,
                        shape = RoundedCornerShape(14.dp),
                        onClick = {
                            onAdd(newName)
                            newName = ""
                        }
                    ) {
                        Text("Add")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .liquidGlass(shape = RoundedCornerShape(14.dp))
                            .clickable { onImport() },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.restore_page_24px),
                                contentDescription = "Import category file",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Import Folder",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .liquidGlass(shape = RoundedCornerShape(14.dp), accentGlow = true)
                            .clickable { onImportNeoNexus() },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_baseline_collections_bookmark_24),
                                contentDescription = "Import collection file",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Import Collection",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    item(key = "collections_tab_row", contentType = "collections_tab") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(shape = RoundedCornerShape(14.dp), accentGlow = true),
                        ) {
                            if (editingId == LibraryCategoryDefaults.NEONEXUS_CATEGORY_ID) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    OutlinedTextField(
                                        value = editingName,
                                        onValueChange = { editingName = it.take(NeoNexusPackEngine.MAX_TAB_NAME_LENGTH) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = {
                                        onRenameCollectionsTab(editingName)
                                        editingId = null
                                    }) { Text("Save") }
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = collectionsTabName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "Collections tab · $collectionsCount folder${if (collectionsCount == 1) "" else "s"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    val tabEditInteraction = remember { MutableInteractionSource() }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .glassPressScale(tabEditInteraction, pressedScale = 0.90f)
                                            .liquidGlass(shape = CircleShape)
                                            .interactiveFrostTouch(shape = CircleShape)
                                            .clickable(
                                                interactionSource = tabEditInteraction,
                                                indication = ripple(bounded = true),
                                                onClick = {
                                                    editingId = LibraryCategoryDefaults.NEONEXUS_CATEGORY_ID
                                                    editingName = collectionsTabName
                                                },
                                            ),
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_baseline_edit_24),
                                            contentDescription = "Rename Collections tab",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    itemsIndexed(categories, key = { _, cat -> cat.id }, contentType = { _, _ -> "category_row" }) { index, cat ->
                        val count = categoryCounts[cat.id] ?: 0
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(shape = RoundedCornerShape(14.dp)),
                        ) {
                            if (editingId == cat.id) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    OutlinedTextField(
                                        value = editingName,
                                        onValueChange = { editingName = it },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = {
                                        onRename(cat.id, editingName)
                                        editingId = null
                                    }) { Text("Save") }
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cat.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${if (cat.isSystem) "Built-in" else "Custom"} · $count novel${if (count == 1) "" else "s"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        if (cat.id != LibraryCategoryDefaults.DOWNLOADS_CATEGORY_ID) {
                                            val packInteraction = remember(cat.id) { MutableInteractionSource() }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                modifier = Modifier
                                                    .height(30.dp)
                                                    .glassPressScale(packInteraction, pressedScale = 0.92f)
                                                    .liquidGlass(
                                                        shape = CircleShape,
                                                        accentGlow = count > 0,
                                                        tint = if (count > 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Unspecified,
                                                    )
                                                    .interactiveFrostTouch(enabled = count > 0, shape = CircleShape)
                                                    .clickable(
                                                        enabled = count > 0,
                                                        interactionSource = packInteraction,
                                                        indication = ripple(bounded = true),
                                                        onClick = { onConvertToNeoNexus(cat.id) },
                                                    )
                                                    .padding(horizontal = 8.dp),
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_baseline_collections_bookmark_24),
                                                    contentDescription = "Convert to collection folder",
                                                    tint = if (count > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                                    modifier = Modifier.size(13.dp),
                                                )
                                                Text(
                                                    text = "Pack",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (count > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                                    maxLines = 1,
                                                    softWrap = false,
                                                )
                                            }
                                            val exportInteraction = remember(cat.id) { MutableInteractionSource() }
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .glassPressScale(exportInteraction, pressedScale = 0.90f)
                                                    .liquidGlass(shape = CircleShape)
                                                    .interactiveFrostTouch(enabled = count > 0, shape = CircleShape)
                                                    .clickable(
                                                        enabled = count > 0,
                                                        interactionSource = exportInteraction,
                                                        indication = ripple(bounded = true),
                                                        onClick = { onExport(cat.id) },
                                                    ),
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_outline_share_24),
                                                    contentDescription = "Export & share category",
                                                    tint = if (count > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                                    modifier = Modifier.size(15.dp),
                                                )
                                            }
                                        }
                                        if (index > 0) {
                                            val upInteraction = remember(cat.id) { MutableInteractionSource() }
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .glassPressScale(upInteraction, pressedScale = 0.90f)
                                                    .liquidGlass(shape = CircleShape)
                                                    .interactiveFrostTouch(enabled = index > 1, shape = CircleShape)
                                                    .clickable(
                                                        enabled = index > 1,
                                                        interactionSource = upInteraction,
                                                        indication = ripple(bounded = true),
                                                        onClick = { onMove(cat.id, -1) },
                                                    ),
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_baseline_arrow_upward_24),
                                                    contentDescription = "Move up",
                                                    tint = if (index > 1) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                            val downInteraction = remember(cat.id) { MutableInteractionSource() }
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .glassPressScale(downInteraction, pressedScale = 0.90f)
                                                    .liquidGlass(shape = CircleShape)
                                                    .interactiveFrostTouch(enabled = index < categories.lastIndex, shape = CircleShape)
                                                    .clickable(
                                                        enabled = index < categories.lastIndex,
                                                        interactionSource = downInteraction,
                                                        indication = ripple(bounded = true),
                                                        onClick = { onMove(cat.id, 1) },
                                                    ),
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_baseline_arrow_downward_24),
                                                    contentDescription = "Move down",
                                                    tint = if (index < categories.lastIndex) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                        if (!cat.isSystem) {
                                            val editInteraction = remember(cat.id) { MutableInteractionSource() }
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .glassPressScale(editInteraction, pressedScale = 0.90f)
                                                    .liquidGlass(shape = CircleShape)
                                                    .interactiveFrostTouch(shape = CircleShape)
                                                    .clickable(
                                                        interactionSource = editInteraction,
                                                        indication = ripple(bounded = true),
                                                        onClick = {
                                                            editingId = cat.id
                                                            editingName = cat.name
                                                        },
                                                    ),
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_baseline_edit_24),
                                                    contentDescription = "Rename",
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                            val deleteInteraction = remember(cat.id) { MutableInteractionSource() }
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .glassPressScale(deleteInteraction, pressedScale = 0.90f)
                                                    .liquidGlass(
                                                        shape = CircleShape,
                                                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                                                        borderAlpha = 0.24f,
                                                    )
                                                    .interactiveFrostTouch(shape = CircleShape)
                                                    .clickable(
                                                        interactionSource = deleteInteraction,
                                                        indication = ripple(bounded = true),
                                                        onClick = { onDelete(cat.id) },
                                                    ),
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.delete_24px),
                                                    contentDescription = "Delete category",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            WhiteButton(text = "Done", onClick = onDismiss)
        },
    )
}

@Composable
private fun AssignCategoriesDialog(
    novelIds: List<Int>,
    categories: List<LibraryCategory>,
    assignments: Map<Int, Set<Int>>,
    onToggle: (categoryId: Int, assigned: Boolean) -> Unit,
    onAddCategory: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var quickNewName by remember { mutableStateOf("") }
    val glassStyle = LocalGlassStyle.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = crystalDialogContainerColor(0.92f),
        shape = GlassCardShape(),
        title = {
            EnableDialogWindowBlur()
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Assign Folders (${novelIds.size})",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Add selected novels to one or more custom folders",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = quickNewName,
                        onValueChange = { quickNewName = it },
                        label = { Text("Create folder") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        enabled = quickNewName.isNotBlank() &&
                            categories.size < LibraryCategoryDefaults.MAX_CUSTOM_CATEGORIES,
                        shape = RoundedCornerShape(14.dp),
                        onClick = {
                            onAddCategory(quickNewName)
                            quickNewName = ""
                        }
                    ) { Text("Add") }
                }
                if (categories.isEmpty()) {
                    Text(
                        text = "No custom folders yet. Create one above to organize your novels.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.height(220.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(categories, key = { it.id }, contentType = { "category_assign_row" }) { cat ->
                            val assignedSet = assignments[cat.id].orEmpty()
                            val allAssigned = novelIds.isNotEmpty() && novelIds.all { it in assignedSet }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (allAssigned) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .liquidGlass(shape = RoundedCornerShape(14.dp), accentGlow = allAssigned)
                                    .clickable { onToggle(cat.id, !allAssigned) },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = allAssigned,
                                        onCheckedChange = { checked -> onToggle(cat.id, checked) },
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = cat.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (allAssigned) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "${assignedSet.size}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            WhiteButton(text = "Done", onClick = onDismiss)
        },
    )
}

@Composable
private fun BatchSetStatusDialog(
    count: Int,
    onSelect: (ReadType) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = listOf(
        ReadType.READING to R.string.type_reading,
        ReadType.ON_HOLD to R.string.type_on_hold,
        ReadType.PLAN_TO_READ to R.string.type_plan_to_read,
        ReadType.COMPLETED to R.string.type_completed,
        ReadType.DROPPED to R.string.type_dropped,
        ReadType.NONE to R.string.remove,
    )
    val rowShape = OvalRowShape(22.dp)
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = GlassCardShape(),
        containerColor = crystalDialogContainerColor(0.92f),
        title = {
            EnableDialogWindowBlur()
            Text(
                text = "Set Reading Status ($count)",
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { (readType, labelRes) ->
                    val isRemove = readType == ReadType.NONE
                    val rowInteraction = remember(readType) { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassPressScale(rowInteraction, pressedScale = 0.97f)
                            .liquidGlass(
                                shape = rowShape,
                                tint = if (isRemove) MaterialTheme.colorScheme.error.copy(alpha = 0.12f) else Color.Transparent,
                                borderAlpha = if (isRemove) 0.26f else 0.18f,
                            )
                            .interactiveFrostTouch(shape = rowShape)
                            .clickable(
                                interactionSource = rowInteraction,
                                indication = ripple(),
                                onClick = { onSelect(readType) },
                            )
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isRemove) MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                ),
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (isRemove) R.drawable.delete_24px else R.drawable.ic_baseline_bookmark_24
                                ),
                                contentDescription = null,
                                tint = if (isRemove) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = if (isRemove) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        },
        confirmButton = {
            BlackButton(text = stringResource(R.string.cancel), onClick = onDismiss)
        },
    )
}

@Composable
private fun BatchMoveDialog(
    dialog: DownloadDialog.BatchMove,
    categories: List<LibraryCategory>,
    packs: List<NeoNexusPack>,
    collectionsTabName: String,
    onConfirmMove: (target: MoveTarget, removeFromSource: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val canRemoveFromSource = dialog.sourceCategoryId != null &&
        dialog.sourceCategoryId != LibraryCategoryDefaults.DOWNLOADS_CATEGORY_ID
    var removeFromSource by remember(dialog.sourceCategoryId) { mutableStateOf(canRemoveFromSource) }
    var newCategoryName by remember { mutableStateOf("") }
    var newPackName by remember { mutableStateOf("") }

    val customCategories = remember(categories, dialog.sourceCategoryId) {
        categories.filter { !it.isSystem && it.id != dialog.sourceCategoryId }
    }
    val statusCategories = remember(dialog.sourceCategoryId) {
        DownloadViewModel2.readList.filter { it.prefValue != dialog.sourceCategoryId }
    }
    val glassStyle = LocalGlassStyle.current

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = GlassCardShape(),
        containerColor = crystalDialogContainerColor(0.93f),
        title = {
            EnableDialogWindowBlur()
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Move or Organize (${dialog.novelIds.size})",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (canRemoveFromSource) {
                        "From '${dialog.sourceLabel}' · tap a destination"
                    } else {
                        "Tap a category, reading status, or collection folder"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (canRemoveFromSource) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .liquidGlass(shape = RoundedCornerShape(14.dp), borderAlpha = maxOf(glassStyle.borderAlpha, 0.16f))
                            .clickable { removeFromSource = !removeFromSource }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Remove from '${dialog.sourceLabel}'",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (removeFromSource) "Move cleanly to destination" else "Copy while keeping here too",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = removeFromSource,
                            onCheckedChange = { removeFromSource = it },
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    item(key = "sec_collections") {
                        Text(
                            text = collectionsTabName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
                        )
                    }
                    item(key = "new_pack_row") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = newPackName,
                                onValueChange = { newPackName = it.take(NeoNexusPackEngine.MAX_PACK_NAME_LENGTH) },
                                label = { Text("New collection folder") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                enabled = newPackName.isNotBlank(),
                                shape = RoundedCornerShape(14.dp),
                                onClick = {
                                    onConfirmMove(MoveTarget.NewCollectionPack(newPackName), removeFromSource)
                                },
                            ) { Text("Move") }
                        }
                    }
                    items(packs, key = { "pack_${it.id}" }, contentType = { "move_target_row" }) { pack ->
                        val enabled = !pack.isLocked
                        BatchMoveTargetRow(
                            iconRes = if (pack.isLocked) R.drawable.ic_outline_lock_24 else R.drawable.ic_baseline_collections_bookmark_24,
                            title = pack.name,
                            subtitle = if (pack.isLocked) "Locked collection" else "${pack.novels.size} book${if (pack.novels.size == 1) "" else "s"}",
                            enabled = enabled,
                            onClick = {
                                onConfirmMove(MoveTarget.CollectionPack(pack.id, pack.name), removeFromSource)
                            },
                        )
                    }

                    item(key = "sec_custom", contentType = "section_header") {
                        Text(
                            text = "Bookmark Categories",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                        )
                    }
                    item(key = "new_cat_row", contentType = "new_category_input") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = newCategoryName,
                                onValueChange = { newCategoryName = it.take(36) },
                                label = { Text("New bookmark category") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                enabled = newCategoryName.isNotBlank() &&
                                    categories.count { !it.isSystem } < LibraryCategoryDefaults.MAX_CUSTOM_CATEGORIES,
                                shape = RoundedCornerShape(14.dp),
                                onClick = {
                                    onConfirmMove(MoveTarget.NewCustomCategory(newCategoryName), removeFromSource)
                                },
                            ) { Text("Move") }
                        }
                    }
                    items(customCategories, key = { "cat_${it.id}" }, contentType = { "move_target_row" }) { cat ->
                        BatchMoveTargetRow(
                            iconRes = R.drawable.folder_24px,
                            title = cat.name,
                            subtitle = "Bookmark category",
                            onClick = {
                                onConfirmMove(MoveTarget.CustomCategory(cat.id, cat.name), removeFromSource)
                            },
                        )
                    }

                    item(key = "sec_status", contentType = "section_header") {
                        Text(
                            text = "Reading Status",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                        )
                    }
                    items(statusCategories, key = { "rt_${it.prefValue}" }, contentType = { "move_target_row" }) { readType ->
                        BatchMoveTargetRow(
                            iconRes = R.drawable.ic_baseline_bookmark_24,
                            title = stringResource(readType.stringRes),
                            subtitle = "Built-in bookmark tab",
                            onClick = {
                                onConfirmMove(MoveTarget.BookmarkStatus(readType), removeFromSource)
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            BlackButton(text = stringResource(R.string.cancel), onClick = onDismiss)
        },
    )
}

@Composable
private fun BatchMoveTargetRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val rowShape = OvalRowShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .liquidGlass(shape = rowShape, borderAlpha = if (enabled) 0.18f else 0.08f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            modifier = Modifier.size(18.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 0.85f else 0.45f),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun BulkMigrateDialog(
    dialog: DownloadDialog.BulkMigrate,
    onAction: (DownloadPageAction) -> Unit,
) {
    val glassStyle = LocalGlassStyle.current
    val isBusy = dialog.phase == BulkMigratePhase.Searching || dialog.phase == BulkMigratePhase.Migrating
    val visiblePool = remember(dialog.allSourcesPool, dialog.selectedSourceFilter) {
        dialog.allSourcesPool.filter {
            dialog.selectedSourceFilter == null || it.sourceApiName == dialog.selectedSourceFilter
        }
    }
    val checkedReviewCount = remember(dialog.entries) {
        dialog.entries.count { it.includeInMigration && it.selectedCandidate != null }
    }
    val thresholdOptions = remember { listOf(60, 70, 80, 90) }

    AlertDialog(
        onDismissRequest = {
            if (!isBusy) onAction(DownloadPageAction.DismissDialog)
        },
        containerColor = crystalDialogContainerColor(0.93f),
        shape = GlassCardShape(),
        title = {
            EnableDialogWindowBlur()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_baseline_swap_horiz_24),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (dialog.phase) {
                            BulkMigratePhase.Configure -> "Bulk Migrate"
                            BulkMigratePhase.Searching -> "Finding Matches..."
                            BulkMigratePhase.Review -> "Review Matches"
                            BulkMigratePhase.Migrating -> "Migrating Novels..."
                            BulkMigratePhase.Done -> "Migration Complete"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = when (dialog.phase) {
                            BulkMigratePhase.Configure ->
                                if (dialog.fromSelection) "${dialog.selectedSourceIds.size} selected novel(s)"
                                else "Move multiple novels between providers at once"
                            BulkMigratePhase.Searching ->
                                "Checked ${dialog.progressCurrent} of ${dialog.progressTotal}"
                            BulkMigratePhase.Review ->
                                "$checkedReviewCount of ${dialog.entries.size} ready to migrate"
                            BulkMigratePhase.Migrating ->
                                "${dialog.progressCurrent} of ${dialog.progressTotal} · ${dialog.migratedCount} migrated"
                            BulkMigratePhase.Done ->
                                "${dialog.migratedCount} migrated · ${dialog.skippedCount} skipped · ${dialog.failedCount} failed"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (dialog.phase) {
                    BulkMigratePhase.Configure -> {
                        if (dialog.sourceCounts.size > 1 || dialog.selectedSourceFilter != null) {
                            Text(
                                text = "From source",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                item(key = "src_all") {
                                    FilterChip(
                                        selected = dialog.selectedSourceFilter == null,
                                        onClick = { onAction(DownloadPageAction.BulkMigrateSelectSource(null)) },
                                        label = { Text("All (${dialog.allSourcesPool.size})", maxLines = 1) },
                                    )
                                }
                                items(dialog.sourceCounts, key = { it.first }, contentType = { "source_filter_chip" }) { (apiName, count) ->
                                    FilterChip(
                                        selected = dialog.selectedSourceFilter == apiName,
                                        onClick = { onAction(DownloadPageAction.BulkMigrateSelectSource(apiName)) },
                                        label = { Text("$apiName ($count)", maxLines = 1) },
                                    )
                                }
                            }
                        }

                        Text(
                            text = "To destination",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item(key = "dst_auto") {
                                FilterChip(
                                    selected = dialog.targetProvider == null,
                                    onClick = { onAction(DownloadPageAction.BulkMigrateSelectTarget(null)) },
                                    label = { Text("Auto (all)", maxLines = 1) },
                                )
                            }
                            items(dialog.availableDestinations, key = { it }, contentType = { "dest_filter_chip" }) { provider ->
                                FilterChip(
                                    selected = dialog.targetProvider == provider,
                                    onClick = { onAction(DownloadPageAction.BulkMigrateSelectTarget(provider)) },
                                    label = { Text(provider, maxLines = 1) },
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Min match:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            thresholdOptions.forEach { score ->
                                FilterChip(
                                    selected = dialog.minMatchScore == score,
                                    onClick = { onAction(DownloadPageAction.BulkMigrateSetMinMatch(score)) },
                                    label = { Text("$score%", maxLines = 1) },
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onAction(DownloadPageAction.BulkMigrateToggleRemoveOld(!dialog.removeOldSource))
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Remove old sources",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = "Keeps progress, folders, covers & history",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = dialog.removeOldSource,
                                onCheckedChange = {
                                    onAction(DownloadPageAction.BulkMigrateToggleRemoveOld(it))
                                },
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Novels (${dialog.selectedSourceIds.size}/${visiblePool.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val allChecked = visiblePool.isNotEmpty() && visiblePool.all { it.sourceId in dialog.selectedSourceIds }
                            TextButton(
                                onClick = { onAction(DownloadPageAction.BulkMigrateToggleSelectAll) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            ) {
                                Text(if (allChecked) "Clear" else "Select All")
                            }
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(visiblePool, key = { it.sourceId }, contentType = { "migrate_source_row" }) { src ->
                                val checked = src.sourceId in dialog.selectedSourceIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.30f)
                                            else MaterialTheme.colorScheme.surfaceContainerLow
                                        )
                                        .clickable { onAction(DownloadPageAction.BulkMigrateToggleNovel(src.sourceId)) }
                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { onAction(DownloadPageAction.BulkMigrateToggleNovel(src.sourceId)) },
                                    )
                                    AsyncImage(
                                        model = src.sourcePosterUrl,
                                        contentDescription = src.sourceName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(width = 32.dp, height = 44.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = src.sourceName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = src.sourceApiName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    BulkMigratePhase.Searching,
                    BulkMigratePhase.Review,
                    BulkMigratePhase.Migrating,
                    BulkMigratePhase.Done -> {
                        if (isBusy && dialog.progressTotal > 0) {
                            LinearProgressIndicator(
                                progress = {
                                    (dialog.progressCurrent.toFloat() / dialog.progressTotal.toFloat()).coerceIn(0f, 1f)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp)),
                            )
                        }

                        if (dialog.phase == BulkMigratePhase.Review) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onAction(DownloadPageAction.BulkMigrateToggleRemoveOld(!dialog.removeOldSource))
                                    }
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Remove old sources",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                Switch(
                                    checked = dialog.removeOldSource,
                                    onCheckedChange = {
                                        onAction(DownloadPageAction.BulkMigrateToggleRemoveOld(it))
                                    },
                                )
                            }
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(dialog.entries, key = { it.source.sourceId }, contentType = { "migrate_entry_row" }) { entry ->
                                BulkMigrationEntryRow(
                                    entry = entry,
                                    showReviewControls = dialog.phase == BulkMigratePhase.Review,
                                    onToggleInclude = {
                                        onAction(DownloadPageAction.BulkMigrateToggleInclude(entry.source.sourceId))
                                    },
                                    onCycleCandidate = {
                                        onAction(DownloadPageAction.BulkMigrateCycleCandidate(entry.source.sourceId))
                                    },
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            when (dialog.phase) {
                BulkMigratePhase.Configure -> {
                    TextButton(onClick = { onAction(DownloadPageAction.DismissDialog) }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
                BulkMigratePhase.Searching, BulkMigratePhase.Migrating -> {
                    TextButton(onClick = { onAction(DownloadPageAction.BulkMigrateStopJob) }) {
                        Text("Stop", color = MaterialTheme.colorScheme.error)
                    }
                }
                BulkMigratePhase.Review -> {
                    TextButton(onClick = { onAction(DownloadPageAction.BulkMigrateBackToConfigure) }) {
                        Text("Back")
                    }
                }
                BulkMigratePhase.Done -> Unit
            }
        },
        confirmButton = {
            when (dialog.phase) {
                BulkMigratePhase.Configure -> {
                    Button(
                        enabled = dialog.selectedSourceIds.isNotEmpty(),
                        shape = RoundedCornerShape(14.dp),
                        onClick = { onAction(DownloadPageAction.BulkMigrateStartSearch) },
                    ) {
                        Text("Find Matches (${dialog.selectedSourceIds.size})")
                    }
                }
                BulkMigratePhase.Review -> {
                    Button(
                        enabled = checkedReviewCount > 0,
                        shape = RoundedCornerShape(14.dp),
                        onClick = { onAction(DownloadPageAction.BulkMigrateExecute) },
                    ) {
                        Text("Migrate ($checkedReviewCount)")
                    }
                }
                BulkMigratePhase.Done -> {
                    Button(
                        shape = RoundedCornerShape(14.dp),
                        onClick = { onAction(DownloadPageAction.DismissDialog) },
                    ) {
                        Text("Done")
                    }
                }
                BulkMigratePhase.Searching, BulkMigratePhase.Migrating -> Unit
            }
        },
    )
}

@Composable
private fun BulkMigrationEntryRow(
    entry: BulkMigrationEntry,
    showReviewControls: Boolean,
    onToggleInclude: () -> Unit,
    onCycleCandidate: () -> Unit,
) {
    val candidate = entry.selectedCandidate
    val entryShape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(
                shape = entryShape,
                accentGlow = entry.status == BulkMigrationStatus.Migrated ||
                    (entry.status == BulkMigrationStatus.Matched && entry.includeInMigration),
                borderAlpha = if (entry.status == BulkMigrationStatus.Failed) 0.36f else 0.16f,
            )
            .interactiveFrostTouch(shape = entryShape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showReviewControls) {
                Checkbox(
                    checked = entry.includeInMigration && candidate != null,
                    enabled = candidate != null,
                    onCheckedChange = { onToggleInclude() },
                )
            } else {
                when (entry.status) {
                    BulkMigrationStatus.Searching, BulkMigrationStatus.Migrating -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                    BulkMigrationStatus.Migrated -> {
                        Icon(
                            painter = painterResource(R.drawable.check_circle),
                            contentDescription = "Migrated",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    BulkMigrationStatus.Failed -> {
                        Icon(
                            painter = painterResource(R.drawable.error_24px),
                            contentDescription = "Failed",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    else -> {
                        Icon(
                            painter = painterResource(R.drawable.ic_baseline_swap_horiz_24),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            AsyncImage(
                model = candidate?.posterUrl ?: entry.source.sourcePosterUrl,
                contentDescription = entry.source.sourceName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 34.dp, height = 48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = entry.source.sourceName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                when (entry.status) {
                    BulkMigrationStatus.Searching -> {
                        Text(
                            text = "Searching from ${entry.source.sourceApiName}...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    BulkMigrationStatus.Matched -> {
                        if (candidate != null) {
                            Text(
                                text = "${candidate.apiName} · ${candidate.matchScore}% · ${candidate.title}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    BulkMigrationStatus.NoMatch -> {
                        Text(
                            text = "No match found",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    BulkMigrationStatus.Migrating -> {
                        Text(
                            text = "Migrating to ${candidate?.apiName ?: "target"}...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    BulkMigrationStatus.Migrated -> {
                        Text(
                            text = entry.resultSummary ?: "Migrated",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BulkMigrationStatus.Failed -> {
                        Text(
                            text = entry.error ?: "Failed",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BulkMigrationStatus.Skipped -> {
                        Text(
                            text = "Skipped",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    BulkMigrationStatus.Pending -> {
                        Text(
                            text = "Waiting...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (showReviewControls && entry.candidates.size > 1) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onCycleCandidate() },
                ) {
                    Text(
                        text = "${entry.selectedCandidateIndex + 1}/${entry.candidates.size}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun SortDialog(
    items: PersistentList<SortingMethodPair>,
    sortingMethod: SortingMethodType,
    dismiss: () -> Unit,
    select: (SortingMethodType) -> Unit,
) {
    SinglePairSelectDialog(
        entries = items.associate { (it.id to it.inverse) to stringResource(it.name) },
        selectedKey = sortingMethod,
        title = stringResource(R.string.filter_dialog_sort_by),
        confirmText = stringResource(R.string.sort_apply),
        dismissText = stringResource(R.string.sort_cancel),
        dismiss = dismiss,
        confirm = select
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadRow(
    isRow: Boolean,
    compactGrid: Boolean,
    index: Int,
    isDownloadsTab: Boolean,
    categoryName: String,
    row: ImmutableSearchList?,
    selectionMode: Boolean,
    selectedIds: Set<Int>,
    onAction: (DownloadPageAction) -> Unit,
    scrollingChange: (Boolean) -> Unit
) {
    if (row == null) return

    val searchAction = remember<(SearchResponseAction) -> Unit>(onAction) {
        { item ->
            onAction(DownloadPageAction.ResultAction(item))
        }
    }
    val onToggleSelect = remember<(ImmutableSearchResponse) -> Unit>(onAction) {
        { item ->
            item.id?.let { onAction(DownloadPageAction.ToggleSelectItem(it)) }
        }
    }
    val onLongPressSelect = remember<(ImmutableSearchResponse) -> Unit>(onAction) {
        { item ->
            item.id?.let { onAction(DownloadPageAction.EnterSelectionMode(it)) }
        }
    }
    var refreshing by remember { mutableStateOf(false) }
    val lazyGridState: LazyGridState = rememberLazyGridState()
    lazyGridState.IsScrolling(up = {
        scrollingChange(true)
    }, down = {
        scrollingChange(false)
    })

    val scope = rememberCoroutineScope()
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            refreshing = true
            onAction(DownloadPageAction.Refresh)
            scope.launch {
                delay(200.milliseconds)
                refreshing = false
            }
        },
        modifier = Modifier.fillMaxSize()
    ) {
        if (row.sorted.isEmpty()) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = maxHeight)
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 172.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .liquidGlass(shape = GlassCardShape(), accentGlow = true)
                            .interactiveFrostTouch(shape = GlassCardShape())
                            .padding(horizontal = 26.dp, vertical = 22.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(64.dp)
                                .liquidGlass(
                                    shape = CircleShape,
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                    borderAlpha = 0.28f,
                                ),
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (isDownloadsTab) R.drawable.ic_baseline_menu_book_24
                                    else R.drawable.ic_baseline_bookmark_24
                                ),
                                contentDescription = null,
                                modifier = Modifier.size(30.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = if (isDownloadsTab) {
                                stringResource(R.string.downloads_empty_title)
                            } else {
                                "No books in $categoryName"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                        if (isDownloadsTab) {
                            Text(
                                text = stringResource(R.string.downloads_empty_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Button(
                                onClick = { MainActivity.importEpub() },
                                shape = CircleShape,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_baseline_add_24),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(stringResource(R.string.import_epub))
                            }
                        }
                    }
                }
            }
        } else {
            val spotlightBook = remember(row, selectionMode) {
                if (selectionMode || row.sorted.size < 2) {
                    null
                } else {
                    row.sorted
                        .asSequence()
                        .mapNotNull { row.data[it] }
                        .firstOrNull { it.lastChaptersRead > 0 || it.downloadState != null }
                }
            }
            SearchList(
                isRow = isRow,
                compactGrid = compactGrid,
                state = row,
                searchAction = searchAction,
                modifier = Modifier.fillMaxSize(),
                lazyGridState = lazyGridState,
                selectionMode = selectionMode,
                selectedIds = selectedIds,
                onToggleSelect = onToggleSelect,
                onLongPressSelect = onLongPressSelect,
                onSwipeOpen = { book ->
                    searchAction(
                        SearchResponseAction(
                            book,
                            if (book.downloadState != null) SearchResponseOperation.Read else SearchResponseOperation.Open,
                        )
                    )
                },
                onSwipeDelete = { book ->
                    searchAction(SearchResponseAction(book, SearchResponseOperation.AskDelete))
                },
                bottomContentPadding = 160.dp,
                header = spotlightBook?.let { book ->
                    {
                        ContinueReadingSpotlight(
                            response = book,
                            onRead = {
                                searchAction(
                                    SearchResponseAction(
                                        book,
                                        if (book.downloadState != null) SearchResponseOperation.Read
                                        else SearchResponseOperation.Open,
                                    )
                                )
                            },
                            onOpenInfo = {
                                searchAction(
                                    SearchResponseAction(book, SearchResponseOperation.Open)
                                )
                            },
                        )
                    }
                },
                footer = if (isDownloadsTab) {
                    if (isRow) ::RowFooter else ::BoxFooter
                } else {
                    null
                }
            )
        }
    }
}

@Composable
private fun ContinueReadingSpotlight(
    response: ImmutableSearchResponse,
    onRead: () -> Unit,
    onOpenInfo: () -> Unit,
) {
    val glassStyle = LocalGlassStyle.current
    val auraEnabled = glassStyle.coverAuraGlow && !glassStyle.performanceMode
    val auraKey = remember(response.id, response.url, response.posterUrl) {
        response.posterUrl ?: "${response.apiName}:${response.name}"
    }
    var auraColor by remember(auraKey, auraEnabled) {
        mutableStateOf(
            if (auraEnabled) CoverAuraCache.get(auraKey) ?: Color.Unspecified
            else Color.Unspecified
        )
    }
    val glowTint = if (auraColor != Color.Unspecified) auraColor else MaterialTheme.colorScheme.primary
    val scope = rememberCoroutineScope()
    val cardShape = OvalRowShape(28.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val playInteraction = remember { MutableInteractionSource() }
    val progress = remember(response.downloadPercentage, response.chapters, response.lastChaptersRead, response.downloadState) {
        val raw = when {
            response.downloadState != null && response.lastChaptersRead <= 0 -> response.downloadPercentage
            (response.chapters ?: 0) > 0 && response.lastChaptersRead > 0 ->
                response.lastChaptersRead.toFloat() / response.chapters!!.toFloat()
            else -> response.downloadPercentage
        }
        raw?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
    }
    val metaText = remember(response.chapters, response.lastChaptersRead, response.downloadState, response.apiName) {
        val chapters = response.chapters
        when {
            chapters != null && chapters > 0 && response.lastChaptersRead > 0 ->
                "Ch. ${response.lastChaptersRead} of $chapters"
            response.downloadState != null && chapters != null && chapters > 0 -> {
                val suffix = if (response.downloadState.isDownloadMetadataOnly) " (re-download)" else ""
                "${response.downloadState.displayDownloadedCount}/$chapters downloaded$suffix"
            }
            else -> response.apiName
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .glassPressScale(interactionSource, pressedScale = 0.975f)
            .liquidGlass(
                shape = cardShape,
                containerAlpha = if (glassStyle.hasWallpaper) {
                    (glassStyle.containerAlpha * 0.72f).coerceIn(0.42f, 0.84f)
                } else {
                    (glassStyle.containerAlpha * 0.96f).coerceIn(0.76f, 0.96f)
                },
                borderAlpha = maxOf(glassStyle.borderAlpha * 1.25f, 0.24f),
                accentGlow = true,
                tint = glowTint.copy(alpha = 0.14f),
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onRead,
            ),
    ) {
        // Subtle ambient blurred cover bleed decoded once via blurImageRequest()
        AsyncImage(
            model = response.blurImageRequest(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = if (glassStyle.performanceMode) 0.08f else 0.22f,
            modifier = Modifier
                .matchParentSize()
                .clip(cardShape),
        )
        val cardSurface = MaterialTheme.colorScheme.surfaceContainer
        val cardScrimBrush = remember(cardSurface) {
            Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    cardSurface.copy(alpha = 0.62f),
                    cardSurface.copy(alpha = 0.78f),
                )
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(cardShape)
                .background(cardScrimBrush)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 12.dp),
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val coverShape = remember { RoundedCornerShape(14.dp) }
            val coverBorderBrush = remember(glowTint) {
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.42f),
                        glowTint.copy(alpha = 0.28f),
                        Color.White.copy(alpha = 0.10f),
                    )
                )
            }
            Box(
                modifier = Modifier
                    .size(width = 62.dp, height = 90.dp)
                    .clip(coverShape)
                    .border(
                        width = 1.dp,
                        brush = coverBorderBrush,
                        shape = coverShape,
                    )
                    .clickable(onClick = onOpenInfo),
            ) {
                AsyncImage(
                    model = response.imageRequest(),
                    contentDescription = response.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    onSuccess = { state ->
                        if (auraEnabled && auraColor == Color.Unspecified) {
                            val cached = CoverAuraCache.get(auraKey)
                            if (cached != null) {
                                auraColor = cached
                            } else {
                                val bmp = (state.result.image as? coil3.BitmapImage)?.bitmap
                                if (bmp != null) {
                                    scope.launch {
                                        val resolved = CoverAuraCache.extract(bmp, auraKey)
                                        if (resolved != Color.Unspecified) {
                                            auraColor = resolved
                                        }
                                    }
                                }
                            }
                        }
                    },
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = "CONTINUE READING",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.1.sp),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
                Text(
                    text = response.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (progress != null && progress > 0f) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progress)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                        }
                        Text(
                            text = "${(progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(46.dp)
                    .glassPressScale(playInteraction, pressedScale = 0.90f)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.28f),
                        shape = CircleShape,
                    )
                    .clickable(
                        interactionSource = playInteraction,
                        indication = ripple(),
                        onClick = onRead,
                    ),
            ) {
                Icon(
                    painter = painterResource(R.drawable.netflix_play),
                    contentDescription = stringResource(R.string.stream_read),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        }
    }
}

@Composable
fun RowFooter() {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(84.dp)
            .glassPressScale(interactionSource, pressedScale = 0.97f)
            .liquidGlass(shape = OvalRowShape(28.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = {
                    MainActivity.importEpub()
                },
            )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
        ) {
            Icon(
                modifier = Modifier.size(22.dp),
                painter = painterResource(R.drawable.ic_baseline_add_24),
                contentDescription = stringResource(R.string.import_epub),
                tint = MaterialTheme.colorScheme.primary
            )
        }

        Text(
            modifier = Modifier.padding(start = 12.dp),
            text = stringResource(R.string.import_epub),
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 16.sp,
            maxLines = 2,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun BoxFooter() {
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .glassPressScale(interactionSource, pressedScale = 0.95f)
            .combinedClickable(interactionSource = interactionSource, indication = null, onClick = {
                MainActivity.importEpub()
            })
            .clip(PosterShape())
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.68f)
                .liquidGlass(shape = PosterShape())
                .indication(interactionSource = interactionSource, indication = ripple()),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                modifier = Modifier.size(40.dp),
                painter = painterResource(R.drawable.ic_baseline_add_24),
                contentDescription = stringResource(R.string.import_epub),
                tint = MaterialTheme.colorScheme.primary
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(45.dp)
                .padding(horizontal = MaterialTheme.padding.extraSmall),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.import_epub),
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
@PreviewLightDark
fun DownloadScreenPreview() {
    CloudStreamPreviewTheme {
        DownloadScreen(state = DownloadPageState(), onAction = {})
    }
}
