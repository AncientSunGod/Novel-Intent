package com.lagradost.quicknovel.ui.mainpage

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ripple
import com.lagradost.cloudstream4.compose.Colors
import com.lagradost.cloudstream4.compose.LocalIsActiveRoute
import com.lagradost.cloudstream4.compose.SingleSelectDialog
import com.lagradost.cloudstream4.compose.crystalDialogContainerColor
import com.lagradost.cloudstream4.compose.glassPressScale
import com.lagradost.cloudstream4.compose.interactiveFrostTouch
import com.lagradost.cloudstream4.compose.liquidGlass
import com.lagradost.cloudstream4.rememberAppSettings
import com.lagradost.cloudstream4.theme.CloudStreamPreviewTheme
import com.lagradost.quicknovel.R
import com.lagradost.quicknovel.compose.BaseSearchBar
import com.lagradost.quicknovel.ui.common.SearchList
import com.lagradost.quicknovel.ui.common.SearchResponseAction
import com.lagradost.quicknovel.mvvm.throwableToMessage
import com.lagradost.quicknovel.ui.search.SearchRow
import com.lagradost.quicknovel.util.AppUtils.openInBrowser
import com.mihon.presentation.settings.collectAsState
import kotlinx.coroutines.launch

@Composable
fun MainScreenDialog(
    dialog: MainPageDialog,
    action: (MainPageAction) -> Unit
) {
    val title = when (dialog.type) {
        DialogType.Tags -> stringResource(R.string.filter_dialog_genre)
        DialogType.Category -> stringResource(R.string.filter_dialog_general)
        DialogType.OrderBy -> stringResource(R.string.filter_dialog_order_by)
    }

    SingleSelectDialog(
        entries = dialog.options,
        dismiss = {
            action(MainPageAction.Dismiss)
        },
        title = title,
        selectedIndex = dialog.selected,
        confirm = { selected ->
            action(MainPageAction.SelectDialog(dialog.type, selected))
        })


    /*BaseDialog(
        dismiss = {
            action(MainPageAction.Dismiss)
        },
        title = { Text(text = title) },
        items = dialog.options,
        selected = dialog.selected,
        onSelect = { selected ->
            action(MainPageAction.SelectDialog(dialog.type, selected))
        })*/
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainPageScreen(state: MainPageState, action: (MainPageAction) -> Unit) {
    if (state.openQuery && LocalIsActiveRoute.current) {
        BackHandler {
            action(MainPageAction.Back)
        }
    }

    if (state.dialog != null) {
        MainScreenDialog(state.dialog, action)
    }

    val listState = rememberLazyGridState()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(snapAnimationSpec = null)
    val shouldLoadMore = remember {
        derivedStateOf {
            val lastVisibleIndex = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val totalItems = listState.layoutInfo.totalItemsCount
            totalItems > 0 && lastVisibleIndex >= totalItems - 5
        }
    }

    val searchAction = remember<(SearchResponseAction) -> Unit>(action) {
        { action ->
            action(MainPageAction.ResultAction(action))
        }
    }

    val settings = rememberAppSettings()
    val searchIsRow = settings.main.isRow
    val searchIsRowState by searchIsRow.collectAsState()
    val hasWallpaper = com.lagradost.cloudstream4.compose.LocalGlassStyle.current.hasWallpaper

    Scaffold(
        containerColor = if (hasWallpaper) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            MainPageSearchBar(
                openQuery = state.openQuery,
                loading = if (state.openQuery) {
                    state.query.loading
                } else {
                    state.filter.loading
                },
                url = state.filter.url,
                action = action,
                query = state.filterVisual,
                scrollBehavior = scrollBehavior,
                apiName = state.apiName
            )
        },
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection)
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                // This fixes the double padding from the bottom nav bar
                .padding(
                    start = innerPadding.calculateStartPadding(LocalLayoutDirection.current),
                    end = innerPadding.calculateEndPadding(LocalLayoutDirection.current),
                    top = innerPadding.calculateTopPadding()
                )
                .clipToBounds()
        ) {
            val visibleItems = if (state.openQuery) state.query.items else state.filter.items
            val visibleError = if (state.openQuery) state.query.error else state.filter.error
            val visibleLoading = if (state.openQuery) state.query.loading else state.filter.loading

            SearchList(
                lazyGridState = listState,
                isRow = searchIsRowState,
                items = visibleItems,
                modifier = Modifier.fillMaxSize(),
                searchAction = searchAction,
            )

            // Keep loading feedback visible in the content area as well as the toolbar.
            // This is especially important on an empty provider page, where the grid
            // otherwise looks like a blank screen while the first request is running.
            if (visibleLoading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth(),
                )
                if (visibleItems.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp)
                            .liquidGlass(
                                shape = RoundedCornerShape(24.dp),
                                accentGlow = true,
                            )
                            .padding(horizontal = 28.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.5.dp)
                        Text(
                            text = "Loading novels…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            // An extension runtime failure previously left an empty black provider page.
            // Show the actual error (or a clear empty state) and provide a retry/verify action.
            if (!visibleLoading && visibleItems.isEmpty()) {
                val context = LocalContext.current
                val cfChallenge = remember(visibleError) {
                    com.lagradost.quicknovel.network.CloudflareChallengeManager.findCloudflareChallenge(visibleError)
                }
                val errorMessage = remember(visibleError) {
                    visibleError?.let { com.lagradost.quicknovel.mvvm.throwableToMessage(it) }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                        .liquidGlass(shape = RoundedCornerShape(22.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = errorMessage ?: "No novels found.",
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                        )
                        if (visibleError != null) {
                            val openSiteUrl = state.filter.url.ifBlank { state.siteUrl }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        if (state.openQuery) {
                                            action(MainPageAction.Search(state.query.query))
                                        } else {
                                            action(MainPageAction.Refresh)
                                        }
                                    }
                                ) {
                                    Text(stringResource(R.string.reload_error))
                                }
                                if (cfChallenge != null) {
                                    FilledTonalButton(
                                        onClick = {
                                            com.lagradost.quicknovel.network.CloudflareChallengeManager.launchVerification(
                                                context,
                                                cfChallenge.url,
                                            ) {
                                                if (state.openQuery) {
                                                    action(MainPageAction.Search(state.query.query))
                                                } else {
                                                    action(MainPageAction.Refresh)
                                                }
                                            }
                                        }
                                    ) {
                                        Text(stringResource(R.string.open_verification))
                                    }
                                } else if (openSiteUrl.isNotBlank()) {
                                    FilledTonalButton(
                                        onClick = { action(MainPageAction.OpenInBrowser(openSiteUrl)) }
                                    ) {
                                        Text(stringResource(R.string.open_site))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Keep a pagination failure visible when earlier pages already loaded.
            // Otherwise the grid remains on screen and the failure is only a brief toast.
            if (!state.openQuery && !visibleLoading && visibleItems.isNotEmpty() && visibleError != null) {
                val context = LocalContext.current
                val cfChallenge = remember(visibleError) {
                    com.lagradost.quicknovel.network.CloudflareChallengeManager.findCloudflareChallenge(visibleError)
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .liquidGlass(
                            shape = RoundedCornerShape(22.dp),
                            containerAlpha = 0.86f,
                            borderAlpha = 0.36f,
                        ),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.32f),
                    shape = RoundedCornerShape(22.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = remember(visibleError) { throwableToMessage(visibleError) },
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        val openSiteUrl = state.filter.url.ifBlank { state.siteUrl }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { action(MainPageAction.Expand) }) {
                                Text("Retry")
                            }
                            if (cfChallenge != null) {
                                androidx.compose.material3.OutlinedButton(
                                    onClick = {
                                        com.lagradost.quicknovel.network.CloudflareChallengeManager.launchVerification(
                                            context,
                                            cfChallenge.url,
                                        ) {
                                            action(MainPageAction.Expand)
                                        }
                                    }
                                ) {
                                    Text(stringResource(R.string.open_verification))
                                }
                            } else if (openSiteUrl.isNotBlank()) {
                                androidx.compose.material3.OutlinedButton(
                                    onClick = { action(MainPageAction.OpenInBrowser(openSiteUrl)) }
                                ) {
                                    Text(stringResource(R.string.open_site))
                                }
                            }
                        }
                    }
                }
            }
        }

        LaunchedEffect(shouldLoadMore.value, state.filter.endReached, state.filter.loading, state.filter.error) {
            if (shouldLoadMore.value &&
                state.filter.error == null &&
                !state.filter.loading &&
                !state.filter.endReached
            ) {
                action(MainPageAction.Expand)
            }
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchResponseDialog(
    dialog: SearchRow,
    action: (SearchResponseAction) -> Unit,
    dismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        sheetState = sheetState,
        containerColor = crystalDialogContainerColor(0.94f),
        onDismissRequest = dismiss,
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.36f))
            )
        },
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    onClick = {
                        scope.launch {
                            sheetState.hide()
                        }.invokeOnCompletion {
                            dismiss()
                        }
                    }
                )
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = dialog.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (dialog.items.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f))
                            .padding(horizontal = 9.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "${dialog.items.size}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
            val closeInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .glassPressScale(closeInteraction, pressedScale = 0.90f)
                    .liquidGlass(shape = CircleShape)
                    .interactiveFrostTouch(shape = CircleShape)
                    .clickable(
                        interactionSource = closeInteraction,
                        indication = ripple(bounded = true),
                        onClick = {
                            scope.launch {
                                sheetState.hide()
                            }.invokeOnCompletion {
                                dismiss()
                            }
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.arrow_drop_down_24px),
                    tint = MaterialTheme.colorScheme.onBackground,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        if (dialog.error != null) {
            val context = LocalContext.current
            val cfChallenge = remember(dialog.error) {
                com.lagradost.quicknovel.network.CloudflareChallengeManager.findCloudflareChallenge(dialog.error)
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            ) {
                Text(
                    color = MaterialTheme.colorScheme.onBackground,
                    style = MaterialTheme.typography.bodyMedium,
                    text = remember(dialog.error) { throwableToMessage(dialog.error) },
                    textAlign = TextAlign.Center,
                )
                if (cfChallenge != null) {
                    Button(
                        onClick = {
                            com.lagradost.quicknovel.network.CloudflareChallengeManager.launchVerification(
                                context,
                                cfChallenge.url,
                            ) {
                                dismiss()
                            }
                        }
                    ) {
                        Text(stringResource(R.string.open_verification))
                    }
                } else if (dialog.siteUrl.isNotBlank()) {
                    FilledTonalButton(
                        onClick = {
                            openInBrowser(dialog.siteUrl)
                        }
                    ) {
                        Text(stringResource(R.string.open_site))
                    }
                }
            }
        } else if (dialog.items.isEmpty()) {
            Text(
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.bodyMedium,
                text = stringResource(R.string.no_data),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            SearchList(
                isRow = false,
                items = dialog.items,
                modifier = Modifier
                    .fillMaxSize(),
                searchAction = action,
            )
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainPageSearchBar(
    openQuery: Boolean,
    loading: Boolean,
    url: String,
    query: FilterQueryVisual,
    action: (MainPageAction) -> Unit,
    scrollBehavior: TopAppBarScrollBehavior,
    apiName: String,
) {
    val settings = rememberAppSettings()
    val searchIsRow = settings.main.isRow
    val searchIsRowState by searchIsRow.collectAsState()

    BaseSearchBar(
        placeholder = "${stringResource(R.string.search)} $apiName…",
        onQueryChange = { _ ->
            // action(MainPageAction.Search(query))
        },
        onSearch = { query ->
            action(MainPageAction.Search(query))
        },
        leadingIcon = {
            if (openQuery) {
                val backInteraction = remember { MutableInteractionSource() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .glassPressScale(backInteraction, pressedScale = 0.90f)
                        .liquidGlass(shape = CircleShape)
                        .interactiveFrostTouch(shape = CircleShape)
                        .clickable(
                            interactionSource = backInteraction,
                            indication = ripple(bounded = true),
                            onClick = { action(MainPageAction.Back) },
                        ),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_baseline_arrow_back_24),
                        contentDescription = stringResource(R.string.back_to_search),
                        modifier = Modifier.size(18.dp),
                    )
                }
            } else {
                Icon(
                    painter = painterResource(R.drawable.search_icon),
                    contentDescription = stringResource(R.string.search),
                    modifier = Modifier.size(24.dp),
                )
            }
        },
        scrollBehavior = scrollBehavior,
        trailingIcon = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(end = 6.dp),
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(34.dp)
                            .padding(5.dp),
                        color = MaterialTheme.colorScheme.onBackground, strokeWidth = 3.0.dp
                    )
                } else if (!openQuery) {
                    val webInteraction = remember { MutableInteractionSource() }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .glassPressScale(webInteraction, pressedScale = 0.90f)
                            .liquidGlass(shape = CircleShape)
                            .interactiveFrostTouch(shape = CircleShape)
                            .clickable(
                                interactionSource = webInteraction,
                                indication = ripple(bounded = true),
                                onClick = { action(MainPageAction.OpenInBrowser(url)) },
                            ),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_baseline_public_24),
                            contentDescription = stringResource(R.string.open_in_browser),
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                if (!openQuery) {
                    val refreshInteraction = remember { MutableInteractionSource() }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .glassPressScale(refreshInteraction, pressedScale = 0.90f)
                            .liquidGlass(shape = CircleShape)
                            .interactiveFrostTouch(enabled = !loading, shape = CircleShape)
                            .clickable(
                                enabled = !loading,
                                interactionSource = refreshInteraction,
                                indication = ripple(bounded = true),
                                onClick = { action(MainPageAction.Refresh) },
                            ),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.refresh),
                            contentDescription = stringResource(R.string.refresh),
                            modifier = Modifier.size(18.dp),
                            tint = if (!loading) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.38f),
                        )
                    }
                }

                val viewModeInteraction = remember { MutableInteractionSource() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .glassPressScale(viewModeInteraction, pressedScale = 0.90f)
                        .liquidGlass(
                            shape = CircleShape,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            borderAlpha = 0.24f,
                        )
                        .interactiveFrostTouch(shape = CircleShape)
                        .clickable(
                            interactionSource = viewModeInteraction,
                            indication = ripple(bounded = true),
                            onClick = { searchIsRow.set(!searchIsRowState) },
                        ),
                ) {
                    Icon(
                        painter = painterResource(if (searchIsRowState) R.drawable.ic_baseline_grid_view_24 else R.drawable.ic_baseline_list_24),
                        contentDescription = stringResource(if (searchIsRowState) R.string.grid_view else R.string.list_view),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        },
    ) {
        if (!openQuery) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp, start = 10.dp, end = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                query.category?.let {
                    SelectButton(it) {
                        action(MainPageAction.OpenDialog(DialogType.Category))
                    }
                }
                query.orderBy?.let {
                    SelectButton(it) {
                        action(MainPageAction.OpenDialog(DialogType.OrderBy))
                    }
                }
                query.tag?.let {
                    SelectButton(it) {
                        action(MainPageAction.OpenDialog(DialogType.Tags))
                    }
                }
            }
        }
    }
}

@Composable
fun RowScope.SelectButton(text: String, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .weight(1.0f)
            .height(38.dp)
            .glassPressScale(interactionSource, pressedScale = 0.96f)
            .liquidGlass(
                shape = CircleShape,
                tint = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.48f),
                borderAlpha = 0.24f,
                accentGlow = true,
            )
            .interactiveFrostTouch(shape = CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick,
            )
            .padding(start = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
        ) {
            Icon(
                painter = painterResource(R.drawable.arrow_drop_down_24px),
                contentDescription = text,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun SettingsScreenPreview() {
    CloudStreamPreviewTheme {
        MainPageScreen(
            state = MainPageState(apiName = "hello world"),
            action = {})
    }
}
