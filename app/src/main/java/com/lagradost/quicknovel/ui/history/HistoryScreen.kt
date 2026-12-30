package com.lagradost.quicknovel.ui.history


import android.annotation.SuppressLint
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.material3.ripple
import coil3.compose.AsyncImage
import com.lagradost.cloudstream4.compose.ActionDialog
import com.lagradost.cloudstream4.compose.LocalIsActiveRoute
import com.lagradost.cloudstream4.compose.OvalRowShape
import com.lagradost.cloudstream4.compose.Screen
import com.lagradost.cloudstream4.compose.SinglePairSelectDialog
import com.lagradost.cloudstream4.compose.glassPressScale
import com.lagradost.cloudstream4.compose.liquidGlass
import com.lagradost.cloudstream4.rememberAppSettings
import com.lagradost.cloudstream4.theme.CloudStreamPreviewTheme
import com.lagradost.quicknovel.R
import com.lagradost.quicknovel.compose.BaseSearchBar
import com.lagradost.quicknovel.compose.IsScrolling
import com.lagradost.quicknovel.ui.common.SearchList
import com.lagradost.quicknovel.ui.common.SearchResponseAction
import com.lagradost.quicknovel.ui.common.SearchResponseOperation
import com.lagradost.quicknovel.ui.common.normalSortingMethods
import com.lagradost.quicknovel.ui.history.HistoryAction.AskDeleteAll
import com.lagradost.quicknovel.ui.history.HistoryAction.DeleteAll
import com.lagradost.quicknovel.ui.history.HistoryAction.DismissDialog
import com.lagradost.quicknovel.ui.history.HistoryAction.Refresh
import com.lagradost.quicknovel.ui.history.HistoryAction.ResultAction
import com.lagradost.quicknovel.ui.history.HistoryAction.Search
import com.lagradost.quicknovel.ui.history.HistoryAction.SelectSortingMethod
import com.lagradost.quicknovel.ui.history.HistoryAction.ShowSorting
import com.mihon.presentation.settings.collectAsState

object HistoryScreen : Screen {
    @Composable
    override fun Content() {
        val settings = rememberAppSettings()
        val viewModel = viewModel<HistoryViewModel2> { HistoryViewModel2(settings) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        HistoryScreen(state, viewModel::onAction)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
fun HistoryScreen(
    state: HistoryState,
    action: (HistoryAction) -> Unit
) {
    val isActive = LocalIsActiveRoute.current
    LaunchedEffect(isActive) {
        if (isActive) {
            action(Refresh)
        }
    }

    val searchAction = remember<(SearchResponseAction) -> Unit> {
        { data ->
            action(ResultAction(data))
        }
    }

    val settings = rememberAppSettings()
    val historyIsRow = settings.history.isRow
    val historyIsRowState by historyIsRow.collectAsState()

    var fabExpanded by remember { mutableStateOf(false) }
    HistoryDialog(state.dialog, action)
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(snapAnimationSpec = null)
    LaunchedEffect(state.loading, state.history.sorted.isEmpty(), isActive) {
        if (!state.loading && state.history.sorted.isEmpty() && scrollBehavior.state.heightOffset != 0f) {
            scrollBehavior.state.heightOffset = 0f
        }
    }
    val hasWallpaper = com.lagradost.cloudstream4.compose.LocalGlassStyle.current.hasWallpaper
    Scaffold(
        containerColor = if (hasWallpaper) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        floatingActionButton = {
            val sortInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 86.dp)
                    .glassPressScale(sortInteraction, pressedScale = 0.96f)
                    .liquidGlass(
                        shape = CircleShape,
                        containerAlpha = 0.80f,
                        borderAlpha = maxOf(com.lagradost.cloudstream4.compose.LocalGlassStyle.current.borderAlpha * 1.25f, 0.26f),
                        accentGlow = true,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                    )
                    .clickable(
                        interactionSource = sortInteraction,
                        indication = androidx.compose.material3.ripple(),
                        onClick = { action(ShowSorting) },
                    )
                    .padding(
                        horizontal = if (fabExpanded) 18.dp else 14.dp,
                        vertical = 13.dp,
                    ),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_sort_24dp),
                    contentDescription = stringResource(R.string.filter_dialog_sort_by),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                androidx.compose.animation.AnimatedVisibility(visible = fabExpanded) {
                    Text(
                        text = stringResource(R.string.filter_dialog_sort_by),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
            }
        },
        topBar = {
            BaseSearchBar(
                content = {
                    Spacer(modifier = Modifier.height(5.dp))
                },
                onQueryChange = { query ->
                    action(Search(query))
                },
                onSearch = { query ->
                    action(Search(query))
                },
                trailingIcon = {
                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier.padding(end = 6.dp),
                        ) {
                            val clearAllInteraction = remember { MutableInteractionSource() }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .glassPressScale(clearAllInteraction, pressedScale = 0.90f)
                                    .liquidGlass(shape = CircleShape)
                                    .clickable(
                                        interactionSource = clearAllInteraction,
                                        indication = ripple(bounded = true),
                                        onClick = { action(AskDeleteAll) },
                                    ),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.clear_all_24px),
                                    contentDescription = stringResource(R.string.history_more_options),
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            val layoutInteraction = remember { MutableInteractionSource() }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .glassPressScale(layoutInteraction, pressedScale = 0.90f)
                                    .liquidGlass(
                                        shape = CircleShape,
                                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                        borderAlpha = 0.28f,
                                    )
                                    .clickable(
                                        interactionSource = layoutInteraction,
                                        indication = ripple(bounded = true),
                                        onClick = { historyIsRow.set(!historyIsRowState) },
                                    ),
                            ) {
                                Icon(
                                    painter = painterResource(if (historyIsRowState) R.drawable.ic_baseline_grid_view_24 else R.drawable.ic_baseline_list_24),
                                    contentDescription = stringResource(if (historyIsRowState) R.string.grid_view else R.string.list_view),
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onBackground,
                                )
                            }
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.search_icon),
                        contentDescription = stringResource(R.string.search),
                        modifier = Modifier.size(24.dp)
                    )
                },
            )
        }, modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection)
    ) { innerPadding ->
        val lazyGridState: LazyGridState = rememberLazyGridState()
        lazyGridState.IsScrolling(up = {
            fabExpanded = true
        }, down = {
            fabExpanded = false
        })

        val contentPaddingModifier = Modifier
            .fillMaxSize()
            // This fixes the double padding from the bottom nav bar
            .padding(
                start = innerPadding.calculateStartPadding(LocalLayoutDirection.current),
                end = innerPadding.calculateEndPadding(LocalLayoutDirection.current),
                top = innerPadding.calculateTopPadding()
            )
            .clipToBounds()

        if (state.loading && state.history.sorted.isEmpty()) {
            androidx.compose.foundation.layout.Box(
                modifier = contentPaddingModifier,
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) {
                androidx.compose.material3.CircularProgressIndicator()
            }
        } else if (!state.loading && state.history.sorted.isEmpty()) {
            BoxWithConstraints(modifier = contentPaddingModifier) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = maxHeight)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 112.dp),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .liquidGlass(shape = RoundedCornerShape(26.dp), accentGlow = true)
                            .padding(horizontal = 32.dp, vertical = 28.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_baseline_history_24),
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = stringResource(R.string.no_data),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Novels you open will appear here for quick resuming.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
            }
        } else {
            SearchList(
                isRow = historyIsRowState,
                lazyGridState = lazyGridState,
                modifier = contentPaddingModifier,
                state = state.history,
                searchAction = searchAction,
                header = {
                    val featuredBook = remember(state.history) {
                        state.history.sorted.firstOrNull()?.let { state.history.data[it] }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (featuredBook != null && state.history.sorted.size > 1) {
                            HistoryJumpBackSpotlight(
                                item = featuredBook,
                                onRead = {
                                    action(
                                        ResultAction(
                                            SearchResponseAction(
                                                featuredBook,
                                                if (featuredBook.downloadState != null) SearchResponseOperation.Read else SearchResponseOperation.Stream,
                                            )
                                        )
                                    )
                                },
                                onOpen = {
                                    action(ResultAction(SearchResponseAction(featuredBook, SearchResponseOperation.Open)))
                                },
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(shape = CircleShape)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_baseline_history_24),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                                Text(
                                    text = "RECENTLY READ",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.2.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = if (historyIsRowState) "List" else "Grid",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f))
                                        .border(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), CircleShape)
                                        .padding(horizontal = 9.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = "${state.history.sorted.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }
                    }
                },
                onSwipeOpen = { item ->
                    action(
                        ResultAction(
                            SearchResponseAction(
                                item,
                                if (item.downloadState != null) SearchResponseOperation.Read else SearchResponseOperation.Open,
                            )
                        )
                    )
                },
                onSwipeDelete = { item ->
                    action(
                        ResultAction(
                            SearchResponseAction(item, SearchResponseOperation.Delete)
                        )
                    )
                },
            )
        }
    }
}

@Composable
private fun HistoryJumpBackSpotlight(
    item: com.lagradost.quicknovel.ui.common.ImmutableSearchResponse,
    onRead: () -> Unit,
    onOpen: () -> Unit,
) {
    val cardShape = OvalRowShape(26.dp)
    val glassStyle = com.lagradost.cloudstream4.compose.LocalGlassStyle.current
    val interactionSource = remember { MutableInteractionSource() }
    val playInteraction = remember { MutableInteractionSource() }
    val chapters = item.chapters
    val progress = remember(item.lastChaptersRead, chapters) {
        if ((chapters ?: 0) > 0 && item.lastChaptersRead > 0) {
            (item.lastChaptersRead.toFloat() / chapters!!.toFloat()).coerceIn(0f, 1f)
        } else null
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .glassPressScale(interactionSource, pressedScale = 0.975f)
            .liquidGlass(
                shape = cardShape,
                borderAlpha = maxOf(glassStyle.borderAlpha * 1.25f, 0.24f),
                accentGlow = true,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onRead,
            ),
    ) {
        AsyncImage(
            model = item.blurImageRequest(),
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
                    cardSurface.copy(alpha = 0.65f),
                    cardSurface.copy(alpha = 0.80f),
                )
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(cardShape)
                .background(cardScrimBrush)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AsyncImage(
                model = item.imageRequest(),
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(56.dp)
                    .height(80.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .border(
                        width = 0.85.dp,
                        color = Color.White.copy(alpha = 0.28f),
                        shape = RoundedCornerShape(13.dp),
                    )
                    .clickable(onClick = onOpen),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "JUMP BACK IN",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = if (chapters != null && chapters > 0) {
                    "${item.apiName} · Ch. ${item.lastChaptersRead}/$chapters"
                } else {
                    item.apiName
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (progress != null && progress > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp)
                            .height(3.5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.14f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .height(3.5.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                }
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .glassPressScale(playInteraction, pressedScale = 0.90f)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                    .clickable(
                        interactionSource = playInteraction,
                        indication = ripple(bounded = true),
                        onClick = onRead,
                    ),
            ) {
                Icon(
                    painter = painterResource(R.drawable.play_arrow_24px),
                    contentDescription = stringResource(R.string.stream_read),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}


@Composable
fun HistoryDialog(
    dialog: HistoryDialog?,
    action: (HistoryAction) -> Unit
) {
    when (dialog) {
        null -> {}
        is HistoryDialog.DeleteAll -> {
            ActionDialog(
                title = stringResource(R.string.remove_history),
                text = stringResource(R.string.remove_all_history),
                confirmText = stringResource(R.string.remove),
                dismissText = stringResource(R.string.cancel),
                dismiss = {
                    action(DismissDialog)
                },
                confirm = {
                    action(DeleteAll)
                }
            )
        }

        is HistoryDialog.DeleteItem -> {
            ActionDialog(
                title = stringResource(R.string.remove),
                text = stringResource(
                    R.string.remove_from_history_format,
                    dialog.item.name
                ),
                confirmText = stringResource(R.string.remove),
                dismissText = stringResource(R.string.cancel),
                dismiss = {
                    action(DismissDialog)
                },
                confirm = {
                    action(
                        ResultAction(
                            SearchResponseAction(
                                dialog.item,
                                SearchResponseOperation.Delete
                            )
                        )
                    )
                }
            )
        }

        is HistoryDialog.Sort -> {
            val data = normalSortingMethods
            SinglePairSelectDialog(
                entries = data.associate { (it.id to it.inverse) to stringResource(it.name) },
                selectedKey = dialog.method,
                title = stringResource(R.string.filter_dialog_sort_by),
                confirmText = stringResource(R.string.sort_apply),
                dismissText = stringResource(R.string.sort_cancel),
                dismiss = {
                    action(DismissDialog)
                },
                confirm = { key ->
                    action(SelectSortingMethod(key))
                    action(DismissDialog)
                }
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun SettingsScreenPreview() {
    CloudStreamPreviewTheme {
        HistoryScreen(state = HistoryState(), action = {})
    }
}
