package com.lagradost.quicknovel.ui.home

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.lagradost.cloudstream4.compose.EditorialSectionHeader
import com.lagradost.cloudstream4.compose.GroupedActionBar
import com.lagradost.cloudstream4.compose.GroupedActionSlot
import com.lagradost.cloudstream4.compose.LocalGlassStyle
import com.lagradost.cloudstream4.compose.PosterShape
import com.lagradost.cloudstream4.compose.Screen
import com.lagradost.cloudstream4.compose.applyBlurCompat
import com.lagradost.cloudstream4.compose.editorialCard
import com.lagradost.cloudstream4.compose.glassPressScale
import com.lagradost.cloudstream4.compose.interactiveFrostTouch
import com.lagradost.cloudstream4.rememberAppSettings
import com.lagradost.quicknovel.CommonActivity
import com.lagradost.quicknovel.MainAPI
import com.lagradost.quicknovel.MainActivity
import com.lagradost.quicknovel.MainActivity.Companion.loadResult
import com.lagradost.quicknovel.MainActivity.Companion.navigate
import com.lagradost.quicknovel.R
import com.lagradost.quicknovel.compose.ActiveReadingSessionStore
import com.lagradost.quicknovel.downloader.BookReader
import com.lagradost.quicknovel.extensions.ExtensionProviderRegistry
import com.lagradost.quicknovel.ui.common.ImmutableSearchResponse
import com.lagradost.quicknovel.ui.common.ProviderIcon
import com.lagradost.quicknovel.ui.download.DownloadPageAction
import com.lagradost.quicknovel.ui.download.DownloadViewModel2
import com.lagradost.quicknovel.ui.history.HistoryAction
import com.lagradost.quicknovel.ui.history.HistoryViewModel2
import com.lagradost.quicknovel.ui.mainpage.MainPageFragment
import com.lagradost.quicknovel.updates.ChapterUpdateEntry
import com.lagradost.quicknovel.updates.UpdateCenterStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object HomeScreen : Screen {
    @Composable
    override fun Content() {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val settings = rememberAppSettings()
        val homeViewModel = viewModel<HomeViewModel>()
        val downloadViewModel = viewModel<DownloadViewModel2> { DownloadViewModel2(settings) }
        val historyViewModel = viewModel<HistoryViewModel2> { HistoryViewModel2(settings) }

        val apis by homeViewModel.homeApisState.collectAsStateWithLifecycle()
        val downloadState by downloadViewModel.state.collectAsStateWithLifecycle()
        val historyState by historyViewModel.state.collectAsStateWithLifecycle()
        val updatesSnapshot by UpdateCenterStore.state.collectAsState()
        val extensionRevision by ExtensionProviderRegistry.revision.collectAsStateWithLifecycle()

        LaunchedEffect(extensionRevision) {
            homeViewModel.refreshApis()
        }

        LaunchedEffect(Unit) {
            downloadViewModel.onAction(DownloadPageAction.Refresh)
            historyViewModel.onAction(HistoryAction.Refresh)
            withContext(Dispatchers.IO) {
                UpdateCenterStore.ensureLoaded(context)
            }
        }

        val downloadedBooks = remember(downloadState.pages) {
            val allPages = downloadState.pages.flatMap { page ->
                page.sorted.mapNotNull { id -> page.data[id] }
            }
            allPages.distinctBy { it.id ?: it.url.hashCode() }
        }

        val historyBooks = remember(historyState.history) {
            historyState.history.sorted.mapNotNull { id -> historyState.history.data[id] }
        }

        val continueReadingBooks = remember(downloadedBooks, historyBooks) {
            val merged = LinkedHashMap<String, ImmutableSearchResponse>()
            (downloadedBooks.filter { it.lastChaptersRead > 0 } +
                historyBooks +
                downloadedBooks).forEach { book ->
                val key = book.id?.toString() ?: book.url
                if (!merged.containsKey(key)) {
                    merged[key] = book
                }
            }
            merged.values.take(12).toList()
        }

        val spotlightBook = continueReadingBooks.firstOrNull()
        val recentUpdates = remember(updatesSnapshot.entries) {
            updatesSnapshot.entries
                .filter { !it.isDismissed }
                .sortedByDescending { it.detectedAtMs }
                .take(10)
        }

        HomeHubContent(
            spotlightBook = spotlightBook,
            continueReadingBooks = continueReadingBooks,
            historyBooks = historyBooks.take(12),
            recentUpdates = recentUpdates,
            totalLibraryCount = downloadedBooks.size,
            unreadUpdatesCount = updatesSnapshot.unreadCount,
            apis = apis,
            onOpenBook = { book ->
                MainActivity.loadResult(book.url, book.apiName)
            },
            onResumeBook = { book ->
                scope.launch(Dispatchers.IO) {
                    if (book.downloadState != null) {
                        BookReader.readEpub(book)
                    } else {
                        BookReader.streamRead(book)
                    }
                }
            },
            onOpenUpdate = { entry ->
                scope.launch(Dispatchers.IO) {
                    UpdateCenterStore.markRead(context, entry.id)
                }
                MainActivity.loadResult(entry.novelUrl, entry.apiName)
            },
            onOpenProvider = { api ->
                CommonActivity.activity?.navigate(
                    R.id.global_to_navigation_mainpage,
                    MainPageFragment.newInstance(api.name),
                )
            },
            onNavigate = { destinationId ->
                CommonActivity.activity?.navigate(destinationId)
            },
            onImportEpub = {
                MainActivity.importEpubs()
            },
        )
    }
}

@Composable
private fun HomeHubContent(
    spotlightBook: ImmutableSearchResponse?,
    continueReadingBooks: List<ImmutableSearchResponse>,
    historyBooks: List<ImmutableSearchResponse>,
    recentUpdates: List<ChapterUpdateEntry>,
    totalLibraryCount: Int,
    unreadUpdatesCount: Int,
    apis: List<MainAPI>,
    onOpenBook: (ImmutableSearchResponse) -> Unit,
    onResumeBook: (ImmutableSearchResponse) -> Unit,
    onOpenUpdate: (ChapterUpdateEntry) -> Unit,
    onOpenProvider: (MainAPI) -> Unit,
    onNavigate: (Int) -> Unit,
    onImportEpub: () -> Unit,
) {
    val hasWallpaper = LocalGlassStyle.current.hasWallpaper
    val activeSession by ActiveReadingSessionStore.session.collectAsState()
    val dismissedMiniBarId by ActiveReadingSessionStore.dismissedId.collectAsState()
    val bottomPadding = if (activeSession != null && activeSession?.cached?.id != dismissedMiniBarId) 154.dp else 104.dp

    Scaffold(
        containerColor = if (hasWallpaper) Color.Transparent else MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 6.dp,
                bottom = bottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            item(key = "header") {
                HomeEditorialHeader(
                    onSearchClick = { onNavigate(R.id.navigation_search) },
                    onImportClick = onImportEpub,
                    onSettingsClick = { onNavigate(R.id.navigation_settings) },
                )
            }

            item(key = "spotlight") {
                if (spotlightBook != null) {
                    HeroReadingSpotlight(
                        book = spotlightBook,
                        onResume = { onResumeBook(spotlightBook) },
                        onOpenDetails = { onOpenBook(spotlightBook) },
                    )
                } else {
                    WelcomeDiscoverHero(
                        sourceCount = apis.size,
                        onExplore = { onNavigate(R.id.navigation_search) },
                        onImport = onImportEpub,
                    )
                }
            }

            if (continueReadingBooks.isNotEmpty()) {
                item(key = "continue_reading") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        EditorialSectionHeader(
                            kicker = "On your shelf",
                            title = stringResource(R.string.continue_reading),
                            countBadge = continueReadingBooks.size.toString(),
                            trailingActionLabel = stringResource(R.string.title_download),
                            onTrailingAction = { onNavigate(R.id.navigation_download) },
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(
                                items = continueReadingBooks,
                                key = { it.id ?: it.url },
                            ) { book ->
                                HomeCoverBookCard(
                                    book = book,
                                    onClick = { onOpenBook(book) },
                                )
                            }
                        }
                    }
                }
            }

            if (recentUpdates.isNotEmpty()) {
                item(key = "chapter_drops") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        EditorialSectionHeader(
                            kicker = "Followed updates",
                            title = "Chapter drops",
                            countBadge = if (unreadUpdatesCount > 0) "$unreadUpdatesCount new" else null,
                            trailingActionLabel = "All",
                            onTrailingAction = { onNavigate(R.id.navigation_updates) },
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(
                                items = recentUpdates,
                                key = { it.id },
                            ) { entry ->
                                HomeUpdateDropCard(
                                    entry = entry,
                                    onClick = { onOpenUpdate(entry) },
                                )
                            }
                        }
                    }
                }
            }

            if (historyBooks.size > 1) {
                item(key = "recent_history") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        EditorialSectionHeader(
                            kicker = "Reading trail",
                            title = stringResource(R.string.title_history),
                            trailingActionLabel = "All",
                            onTrailingAction = { onNavigate(R.id.navigation_history) },
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(
                                items = historyBooks,
                                key = { it.id ?: it.url },
                            ) { book ->
                                HomeCompactPosterCard(
                                    book = book,
                                    onClick = { onOpenBook(book) },
                                )
                            }
                        }
                    }
                }
            }

            item(key = "quick_access") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    EditorialSectionHeader(
                        kicker = "Workspace",
                        title = "Quick access",
                    )
                    HomeQuickAccessGrid(
                        libraryCount = totalLibraryCount,
                        historyCount = historyBooks.size,
                        unreadUpdatesCount = unreadUpdatesCount,
                        sourceCount = apis.size,
                        onNavigate = onNavigate,
                        onImport = onImportEpub,
                    )
                }
            }

            if (apis.isNotEmpty()) {
                item(key = "browse_sources") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        EditorialSectionHeader(
                            kicker = "Catalogs",
                            title = "Browse sources",
                            countBadge = apis.size.toString(),
                            trailingActionLabel = stringResource(R.string.title_home),
                            onTrailingAction = { onNavigate(R.id.navigation_search) },
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(
                                items = apis.take(16),
                                key = { it.name },
                            ) { api ->
                                HomeSourceCard(
                                    api = api,
                                    onClick = { onOpenProvider(api) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeEditorialHeader(
    onSearchClick: () -> Unit,
    onImportClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "NOVEL INTENT",
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 1.4.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "Reading Room",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        GroupedActionBar(
            actions = listOf(
                GroupedActionSlot(
                    iconRes = R.drawable.search_icon,
                    contentDescription = stringResource(R.string.search),
                    onClick = onSearchClick,
                ),
                GroupedActionSlot(
                    iconRes = R.drawable.ic_baseline_add_24,
                    contentDescription = stringResource(R.string.import_epub),
                    onClick = onImportClick,
                ),
                GroupedActionSlot(
                    iconRes = R.drawable.ic_outline_settings_24,
                    contentDescription = stringResource(R.string.title_settings),
                    onClick = onSettingsClick,
                ),
            ),
        )
    }
}

@Composable
private fun HeroReadingSpotlight(
    book: ImmutableSearchResponse,
    onResume: () -> Unit,
    onOpenDetails: () -> Unit,
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val imageRequest = book.imageRequest()
    val interaction = remember { MutableInteractionSource() }
    val primaryInteraction = remember { MutableInteractionSource() }
    val detailsInteraction = remember { MutableInteractionSource() }
    val progress = remember(book.lastChaptersRead, book.chapters, book.downloadPercentage) {
        val raw = when {
            book.id != null && (book.chapters ?: 0) > 0 && book.lastChaptersRead > 0 ->
                book.lastChaptersRead.toFloat() / book.chapters!!.toFloat()
            book.downloadState != null -> book.downloadPercentage
            else -> null
        }
        raw?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .editorialCard(shape = RoundedCornerShape(24.dp), tone = 1, borderAlpha = 0.12f)
            .glassPressScale(interaction, pressedScale = 0.985f)
            .interactiveFrostTouch(shape = RoundedCornerShape(24.dp))
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = true),
                onClick = onOpenDetails,
            ),
    ) {
        // Soft atmospheric artwork bleed
        if (!book.posterUrl.isNullOrBlank()) {
            AsyncImage(
                model = imageRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .applyBlurCompat(radiusDp = 28.dp),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = if (isLight) {
                                listOf(
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                )
                            } else {
                                listOf(
                                    Color.Black.copy(alpha = 0.54f),
                                    MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
                                )
                            }
                        )
                    ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(86.dp)
                        .aspectRatio(0.68f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .border(0.85.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = book.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                                .padding(horizontal = 8.dp, vertical = 2.5.dp),
                        ) {
                            Text(
                                text = book.apiName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if ((book.chapters ?: 0) > 0) {
                            Text(
                                text = "${book.lastChaptersRead}/${book.chapters} ch",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Text(
                        text = book.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (!book.author.isNullOrBlank()) {
                        Text(
                            text = book.author,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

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
                                        .fillMaxHeight()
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
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .glassPressScale(primaryInteraction, pressedScale = 0.96f)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable(
                            interactionSource = primaryInteraction,
                            indication = ripple(bounded = true),
                            onClick = onResume,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.play_arrow_24px),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.continue_reading),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                    )
                }

                Row(
                    modifier = Modifier
                        .height(40.dp)
                        .glassPressScale(detailsInteraction, pressedScale = 0.96f)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
                        .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .clickable(
                            interactionSource = detailsInteraction,
                            indication = ripple(bounded = true),
                            onClick = onOpenDetails,
                        )
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "Details",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomeDiscoverHero(
    sourceCount: Int,
    onExplore: () -> Unit,
    onImport: () -> Unit,
) {
    val exploreInteraction = remember { MutableInteractionSource() }
    val importInteraction = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .editorialCard(shape = RoundedCornerShape(24.dp), tone = 1, borderAlpha = 0.10f)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                        Color.Transparent,
                    )
                )
            )
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_baseline_menu_book_24),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Start your personal shelf",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Browse $sourceCount connected catalogs or import your own EPUB & PDF books into one quiet reading room.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .glassPressScale(exploreInteraction, pressedScale = 0.96f)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(
                        interactionSource = exploreInteraction,
                        indication = ripple(bounded = true),
                        onClick = onExplore,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_outline_explore_24),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Explore Sources",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }

            Row(
                modifier = Modifier
                    .height(40.dp)
                    .glassPressScale(importInteraction, pressedScale = 0.96f)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
                    .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .clickable(
                        interactionSource = importInteraction,
                        indication = ripple(bounded = true),
                        onClick = onImport,
                    )
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "Import",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
    }
}

@Composable
private fun HomeCoverBookCard(
    book: ImmutableSearchResponse,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val imageRequest = book.imageRequest()
    val progress = remember(book.lastChaptersRead, book.chapters, book.downloadPercentage) {
        val raw = when {
            book.id != null && (book.chapters ?: 0) > 0 && book.lastChaptersRead > 0 ->
                book.lastChaptersRead.toFloat() / book.chapters!!.toFloat()
            book.downloadState != null -> book.downloadPercentage
            else -> null
        }
        raw?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
    }

    Column(
        modifier = Modifier
            .width(122.dp)
            .glassPressScale(interaction, pressedScale = 0.96f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = true),
                onClick = onClick,
            ),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.68f)
                .clip(PosterShape())
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(0.75.dp, Color.White.copy(alpha = 0.14f), PosterShape()),
        ) {
            AsyncImage(
                model = imageRequest,
                contentDescription = book.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.36f)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))
                        )
                    ),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(7.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if ((book.chapters ?: 0) > 0) {
                    Text(
                        text = "${book.lastChaptersRead}/${book.chapters}",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
                if (progress != null && progress > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.25f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                }
            }
        }
        Text(
            text = book.name,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HomeCompactPosterCard(
    book: ImmutableSearchResponse,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val imageRequest = book.imageRequest()
    Column(
        modifier = Modifier
            .width(96.dp)
            .glassPressScale(interaction, pressedScale = 0.96f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = true),
                onClick = onClick,
            ),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.68f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
        ) {
            AsyncImage(
                model = imageRequest,
                contentDescription = book.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Text(
            text = book.name,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HomeUpdateDropCard(
    entry: ChapterUpdateEntry,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val interaction = remember { MutableInteractionSource() }
    val relativeTime = remember(entry.detectedAtMs) {
        DateUtils.getRelativeTimeSpanString(
            entry.detectedAtMs,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_RELATIVE,
        ).toString()
    }
    Row(
        modifier = Modifier
            .width(244.dp)
            .editorialCard(shape = RoundedCornerShape(16.dp), tone = 0, borderAlpha = 0.10f)
            .glassPressScale(interaction, pressedScale = 0.97f)
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = true),
                onClick = onClick,
            )
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(width = 42.dp, height = 58.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            if (!entry.posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = remember(entry.posterUrl) {
                        ImageRequest.Builder(context)
                            .data(entry.posterUrl)
                            .crossfade(true)
                            .build()
                    },
                    contentDescription = entry.novelName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                        .padding(horizontal = 6.dp, vertical = 1.5.dp),
                ) {
                    Text(
                        text = "+${entry.addedCount} ch",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = relativeTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = entry.novelName,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = entry.latestChapterName?.takeIf { it.isNotBlank() } ?: entry.apiName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private data class QuickAccessItem(
    val title: String,
    val subtitle: String,
    val iconRes: Int,
    val accent: Color,
    val onClick: () -> Unit,
)

@Composable
private fun HomeQuickAccessGrid(
    libraryCount: Int,
    historyCount: Int,
    unreadUpdatesCount: Int,
    sourceCount: Int,
    onNavigate: (Int) -> Unit,
    onImport: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val items = listOf(
        QuickAccessItem(
            title = stringResource(R.string.title_download),
            subtitle = if (libraryCount > 0) "$libraryCount saved" else "Shelf & offline",
            iconRes = R.drawable.ic_baseline_collections_bookmark_24,
            accent = primary,
            onClick = { onNavigate(R.id.navigation_download) },
        ),
        QuickAccessItem(
            title = stringResource(R.string.title_search),
            subtitle = "$sourceCount sources",
            iconRes = R.drawable.search_icon,
            accent = Color(0xFF0EA5E9),
            onClick = { onNavigate(R.id.navigation_search) },
        ),
        QuickAccessItem(
            title = stringResource(R.string.title_updates),
            subtitle = if (unreadUpdatesCount > 0) "$unreadUpdatesCount unread" else "Up to date",
            iconRes = R.drawable.notifications_active_24px,
            accent = Color(0xFFF59E0B),
            onClick = { onNavigate(R.id.navigation_updates) },
        ),
        QuickAccessItem(
            title = stringResource(R.string.title_history),
            subtitle = if (historyCount > 0) "$historyCount opened" else "Recent trail",
            iconRes = R.drawable.ic_baseline_history_24,
            accent = Color(0xFF8B5CF6),
            onClick = { onNavigate(R.id.navigation_history) },
        ),
        QuickAccessItem(
            title = stringResource(R.string.import_epub),
            subtitle = "EPUB & PDF",
            iconRes = R.drawable.ic_baseline_add_24,
            accent = Color(0xFF10B981),
            onClick = onImport,
        ),
        QuickAccessItem(
            title = stringResource(R.string.title_settings),
            subtitle = "Theme & Glass",
            iconRes = R.drawable.ic_outline_settings_24,
            accent = Color(0xFFEC4899),
            onClick = { onNavigate(R.id.navigation_settings) },
        ),
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                pair.forEach { item ->
                    val interaction = remember(item.title) { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .editorialCard(shape = RoundedCornerShape(16.dp), tone = 0, borderAlpha = 0.08f)
                            .glassPressScale(interaction, pressedScale = 0.97f)
                            .clickable(
                                interactionSource = interaction,
                                indication = ripple(bounded = true),
                                onClick = item.onClick,
                            )
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(item.accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(item.iconRes),
                                contentDescription = item.title,
                                tint = item.accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = item.subtitle,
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
    }
}

@Composable
private fun HomeSourceCard(
    api: MainAPI,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .width(116.dp)
            .editorialCard(shape = RoundedCornerShape(16.dp), tone = 0, borderAlpha = 0.085f)
            .glassPressScale(interaction, pressedScale = 0.96f)
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = true),
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 11.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        ProviderIcon(
            iconId = api.iconId,
            iconUrl = api.iconUrl,
            iconBackgroundId = api.iconBackgroundId,
            contentDescription = api.name,
            containerSize = 36.dp,
            iconSize = 24.dp,
            cornerRadius = 10.dp,
        )
        Text(
            text = api.name,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = api.lang.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontSize = 9.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
