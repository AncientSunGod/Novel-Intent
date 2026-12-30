package com.lagradost.quicknovel.ui.result

import android.content.Intent
import android.content.res.Configuration
import android.text.format.Formatter.formatFileSize
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.lagradost.cloudstream4.compose.ActionDialog
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.BlackTextField
import com.lagradost.cloudstream4.compose.Colors
import com.lagradost.cloudstream4.compose.CoverAuraCache
import com.lagradost.cloudstream4.compose.CrystalDropdownMenu
import com.lagradost.cloudstream4.compose.EnableDialogWindowBlur
import com.lagradost.cloudstream4.compose.GlassCardShape
import com.lagradost.cloudstream4.compose.LocalGlassStyle
import com.lagradost.cloudstream4.compose.OvalRowShape
import com.lagradost.cloudstream4.compose.PillShape
import com.lagradost.cloudstream4.compose.PosterShape
import com.lagradost.cloudstream4.compose.RoundedShape
import com.lagradost.cloudstream4.compose.SinglePairSelectDialog
import com.lagradost.cloudstream4.compose.SingleSelectDialog
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.compose.WhiteFilterChip
import com.lagradost.cloudstream4.compose.circle
import com.lagradost.cloudstream4.compose.crystalDialogContainerColor
import com.lagradost.cloudstream4.compose.glassPressScale
import com.lagradost.cloudstream4.compose.liquidGlass
import com.lagradost.cloudstream4.compose.rounded
import com.lagradost.cloudstream4.theme.CloudStreamPreviewTheme
import com.lagradost.quicknovel.APIRepository
import com.lagradost.quicknovel.CommonActivity.activity
import com.lagradost.quicknovel.MainActivity
import com.lagradost.quicknovel.MainActivity.Companion.navigate
import com.lagradost.quicknovel.R
import com.lagradost.quicknovel.compose.RootBaseSearchBar
import com.lagradost.quicknovel.downloader.BookDownloadStatus
import com.lagradost.quicknovel.downloader.copy
import com.lagradost.quicknovel.mvvm.safe
import com.lagradost.quicknovel.mvvm.throwableToMessage
import com.lagradost.quicknovel.providers.RoyalRoadProvider
import com.lagradost.quicknovel.ui.ReadType
import com.lagradost.quicknovel.ui.common.ChapterFilterMethodType
import com.lagradost.quicknovel.ui.common.ChapterSortingMethodType
import com.lagradost.quicknovel.ui.common.DownloadStateAction
import com.lagradost.quicknovel.ui.common.HorizontalTab
import com.lagradost.quicknovel.ui.common.ImmutableChapterData
import com.lagradost.quicknovel.ui.common.ImmutableChapterList
import com.lagradost.quicknovel.ui.common.ImmutableDownloadState
import com.lagradost.quicknovel.ui.common.ImmutableLoadData
import com.lagradost.quicknovel.ui.common.ImmutableReview
import com.lagradost.quicknovel.ui.common.ImmutableSearchResponse
import com.lagradost.quicknovel.ui.common.LoadingButton
import com.lagradost.quicknovel.ui.common.LoadingLine
import com.lagradost.quicknovel.ui.common.LoadingPoster
import com.lagradost.quicknovel.ui.common.LoadingWeight
import com.lagradost.quicknovel.ui.common.LoadingWidth
import com.lagradost.quicknovel.ui.common.SearchList
import com.lagradost.quicknovel.ui.common.SearchResponseAction
import com.lagradost.quicknovel.ui.common.SearchResponseOperation
import com.lagradost.quicknovel.ui.common.chapterSortingMethods
import com.lagradost.quicknovel.ui.common.html
import com.lagradost.quicknovel.ui.common.loading
import com.lagradost.quicknovel.ui.download.DownloadPageAction
import com.lagradost.quicknovel.ui.download.LibraryCategoryDefaults
import com.lagradost.quicknovel.ui.mainpage.MainPageAction
import com.lagradost.quicknovel.ui.mainpage.MainPageFragment
import com.lagradost.quicknovel.ui.result.ResultPageAction.ChapterAction
import com.lagradost.quicknovel.ui.result.ResultPageAction.CreateAndAssignCategory
import com.lagradost.quicknovel.ui.result.ResultPageAction.DismissDialog
import com.lagradost.quicknovel.ui.result.ResultPageAction.DownloadSelection
import com.lagradost.quicknovel.ui.result.ResultPageAction.ExpandReviews
import com.lagradost.quicknovel.ui.result.ResultPageAction.MarkSelection
import com.lagradost.quicknovel.ui.result.ResultPageAction.Reload
import com.lagradost.quicknovel.ui.result.ResultPageAction.ResultAction
import com.lagradost.quicknovel.ui.result.ResultPageAction.SelectChapters
import com.lagradost.quicknovel.ui.result.ResultPageAction.SetBookmark
import com.lagradost.quicknovel.ui.result.ResultPageAction.SetChapterFilterMethod
import com.lagradost.quicknovel.ui.result.ResultPageAction.SetChapterFilterQuery
import com.lagradost.quicknovel.ui.result.ResultPageAction.SetChapterSort
import com.lagradost.quicknovel.ui.result.ResultPageAction.ToggleCategory
import com.lagradost.quicknovel.util.AppUtils.openInBrowser
import com.lagradost.quicknovel.util.SettingsHelper.getRating
import com.lagradost.quicknovel.util.SettingsHelper.getRatingReview
import com.lagradost.quicknovel.util.UIHelper.humanReadableByteCountSI
import com.lagradost.quicknovel.util.toPx
import com.mihon.material.Slider
import com.mihon.material.padding
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.PersistentMap
import kotlinx.collections.immutable.PersistentSet
import kotlinx.collections.immutable.mutate
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.collections.immutable.toPersistentMap
import kotlinx.coroutines.launch
import me.xdrop.fuzzywuzzy.FuzzySearch
import java.util.BitSet
import kotlin.collections.component1
import kotlin.collections.component2

/*
object ResultScreen : Screen {
    @Composable
    override fun Content() {
        val viewModel: ResultViewModel2 =
            viewModel(factory = ResultViewModel2.provideFactory(requireArguments()))
        val state by viewModel.state.collectAsStateWithLifecycle()

        ObserveEffect(viewModel.effect) { _ ->
            // Not yet implemented
        }
        ResultScreen(state,viewModel::onAction)
    }
}*/

object ResultScreen {
    @Composable
    fun ResultScreen(state: ResultState, onAction: (ResultPageAction) -> Unit) {
        com.mihon.material.Scaffold(
            bottomBar = {
                BottomBar(state, onAction)
            }
        ) { innerPadding ->
            if (state.dialog != null) {
                ResultScreenDialog(state.dialog, onAction)
            }
            if (state.loadingResponse && state.response == null) {
                LoadingScreen(Modifier.padding(innerPadding))
            } else if (state.responseError != null && state.response == null) {
                ErrorScreen(
                    padding = innerPadding,
                    error = state.responseError,
                    onAction = onAction,
                    url = state.loadUrl
                )
            } else {
                ResultScreenImpl(innerPadding, state, onAction)
            }
        }
    }

    @Composable
    fun BottomBar(state: ResultState, onAction: (ResultPageAction) -> Unit) {
        val selection = state.chapters?.selected
        if (selection == null || selection.isEmpty || state.response == null || state.response.id == null) {
            return
        }
        BackHandler {
            onAction(SelectChapters(BitSet()))
        }
        val selectedSize = selection.cardinality()
        val isSingle = selectedSize == 1

        val glassStyle = LocalGlassStyle.current
        val dockShape = OvalRowShape(28.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(dockShape)
                    .liquidGlass(
                        shape = dockShape,
                        containerAlpha = (glassStyle.containerAlpha + 0.12f).coerceIn(0.68f, 0.94f),
                        borderAlpha = maxOf(glassStyle.borderAlpha * 1.25f, 0.18f),
                        accentGlow = true,
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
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
                            .border(
                                0.75.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.34f),
                                CircleShape,
                            )
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.selected_format, selectedSize),
                            style = MaterialTheme.typography.labelLarge,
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
                            .clip(CircleShape)
                            .liquidGlass(
                                shape = CircleShape,
                                containerAlpha = (glassStyle.containerAlpha * 0.78f).coerceAtLeast(0.32f),
                                borderAlpha = maxOf(glassStyle.borderAlpha, 0.16f),
                            )
                            .clickable(
                                interactionSource = closeInteraction,
                                indication = ripple(),
                                role = Role.Button,
                                onClick = { onAction(SelectChapters(BitSet())) },
                            ),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.close_24px),
                            contentDescription = stringResource(R.string.close),
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                @Composable
                fun SelectionDockAction(
                    iconRes: Int,
                    description: String?,
                    accent: Boolean = false,
                    onClick: () -> Unit,
                ) {
                    val itemInteraction = remember { MutableInteractionSource() }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(42.dp)
                            .glassPressScale(itemInteraction, pressedScale = 0.90f)
                            .clip(CircleShape)
                            .liquidGlass(
                                shape = CircleShape,
                                containerAlpha = if (accent) {
                                    0.78f
                                } else {
                                    (glassStyle.containerAlpha * 0.80f).coerceAtLeast(0.36f)
                                },
                                accentGlow = accent,
                                borderAlpha = maxOf(glassStyle.borderAlpha, 0.18f),
                            )
                            .clickable(
                                interactionSource = itemInteraction,
                                indication = ripple(),
                                role = Role.Button,
                                onClick = onClick,
                            ),
                    ) {
                        Icon(
                            painter = painterResource(iconRes),
                            contentDescription = description,
                            tint = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    if (isSingle) {
                        val index = selection.nextSetBit(0)
                        if (index > 0) {
                            SelectionDockAction(
                                iconRes = if (state.chapters.sortingMethod == ChapterSortingMethodType.RevAscending) {
                                    R.drawable.move_selection_down
                                } else {
                                    R.drawable.move_selection_up
                                },
                                description = null,
                                onClick = {
                                    onAction(
                                        SelectChapters(
                                            newSelection = BitSet().apply { set(0, index + 1) },
                                        )
                                    )
                                },
                            )
                        }
                        if (index + 1 < state.chapters.data.size) {
                            SelectionDockAction(
                                iconRes = if (state.chapters.sortingMethod != ChapterSortingMethodType.RevAscending) {
                                    R.drawable.move_selection_down
                                } else {
                                    R.drawable.move_selection_up
                                },
                                description = null,
                                onClick = {
                                    onAction(
                                        SelectChapters(
                                            newSelection = BitSet().apply {
                                                set(index, state.chapters.data.size)
                                            },
                                        )
                                    )
                                },
                            )
                        }
                    }

                    if (state.response.chaptersRead != null) {
                        val intersection =
                            state.response.chaptersRead.copy().apply { and(selection) }
                                .cardinality()

                        if (intersection > 0) {
                            SelectionDockAction(
                                iconRes = R.drawable.remove_done,
                                description = stringResource(R.string.not_read),
                                onClick = {
                                    onAction(
                                        MarkSelection(
                                            response = state.response,
                                            selection = selection,
                                            setToRead = false
                                        )
                                    )
                                },
                            )
                        }

                        if (intersection != selectedSize) {
                            SelectionDockAction(
                                iconRes = R.drawable.done_all,
                                description = stringResource(R.string.has_read),
                                accent = true,
                                onClick = {
                                    onAction(
                                        MarkSelection(
                                            response = state.response,
                                            selection = selection,
                                            setToRead = true
                                        )
                                    )
                                },
                            )
                        }
                    }

                    if (state.response.downloadState != null && !selection.copy().apply {
                            andNot(state.response.downloadState.downloadedChapters)
                        }.isEmpty
                    ) {
                        SelectionDockAction(
                            iconRes = R.drawable.arrow_circle_down_24px,
                            description = stringResource(R.string.download),
                            accent = true,
                            onClick = {
                                onAction(
                                    DownloadSelection(
                                        response = state.response,
                                        selection = selection
                                    )
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    @Composable
    fun ErrorScreen(
        padding: PaddingValues,
        error: Throwable,
        url: String,
        onAction: (ResultPageAction) -> Unit,
    ) {
        val context = LocalContext.current
        val cfChallenge = remember(error) {
            com.lagradost.quicknovel.network.CloudflareChallengeManager.findCloudflareChallenge(error)
        }
        val glassStyle = LocalGlassStyle.current
        val cardShape = GlassCardShape()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .liquidGlass(
                        shape = cardShape,
                        borderAlpha = maxOf(glassStyle.borderAlpha, 0.16f),
                        accentGlow = true,
                    )
                    .padding(horizontal = 22.dp, vertical = 26.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f))
                        .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.30f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.error_24px),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(26.dp),
                    )
                }

                Text(
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    text = stringResource(R.string.error_loading_novel),
                )

                Text(
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    text = throwableToMessage(error),
                    modifier = Modifier
                        .sizeIn(maxHeight = 200.dp)
                        .verticalScroll(rememberScrollState()),
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WhiteButton(text = stringResource(R.string.reload_error)) {
                        onAction(Reload)
                    }
                    if (cfChallenge != null) {
                        BlackButton(text = stringResource(R.string.open_verification)) {
                            com.lagradost.quicknovel.network.CloudflareChallengeManager.launchVerification(
                                context,
                                cfChallenge.url,
                            ) {
                                onAction(Reload)
                            }
                        }
                    } else {
                        BlackButton(text = stringResource(R.string.open_in_browser)) {
                            openInBrowser(url)
                        }
                    }
                }
                OutlinedButton(
                    onClick = { onAction(ResultPageAction.OpenMigrate) },
                    shape = CircleShape,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_baseline_swap_horiz_24),
                        contentDescription = "Migrate source",
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Migrate to another source")
                }
            }
        }
    }

    @Composable
    fun ResultScreenDialog(
        dialog: ResultDialog,
        onAction: (ResultPageAction) -> Unit
    ) {
        when (dialog) {
            is ResultDialog.Bookmark -> {
                var selectedStatus by remember(dialog.selected) { mutableStateOf(dialog.selected) }
                var newFolderName by remember { mutableStateOf("") }
                val glassStyle = LocalGlassStyle.current
                val dialogShape = GlassCardShape()
                EnableDialogWindowBlur()
                AlertDialog(
                    onDismissRequest = { onAction(DismissDialog) },
                    containerColor = crystalDialogContainerColor(),
                    shape = dialogShape,
                    modifier = Modifier.liquidGlass(
                        shape = dialogShape,
                        borderAlpha = (glassStyle.borderAlpha * 1.15f).coerceAtLeast(0.16f),
                        accentGlow = true,
                    ),
                    title = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "Bookmark & Collections",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "Updates your Library instantly — no restart needed",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (dialog.assignedCategoryIds.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                ) {
                                    Text(
                                        text = "${dialog.assignedCategoryIds.size}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    },
                    text = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "READING STATUS",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                ReadType.entries.forEach { item ->
                                    val isSelected = selectedStatus == item
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            selectedStatus = item
                                            onAction(SetBookmark(item))
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(item.stringRes),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        ),
                                    )
                                }
                            }

                            Text(
                                text = "CUSTOM CATEGORIES (${dialog.customCategories.size}/${LibraryCategoryDefaults.MAX_CUSTOM_CATEGORIES})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = newFolderName,
                                    onValueChange = { newFolderName = it },
                                    label = { Text("New category") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f),
                                )
                                Button(
                                    enabled = newFolderName.isNotBlank() &&
                                        dialog.customCategories.size < LibraryCategoryDefaults.MAX_CUSTOM_CATEGORIES,
                                    onClick = {
                                        onAction(CreateAndAssignCategory(newFolderName))
                                        newFolderName = ""
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Text("Add")
                                }
                            }

                            if (dialog.customCategories.isEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .liquidGlass(
                                            shape = RoundedCornerShape(14.dp),
                                            borderAlpha = (glassStyle.borderAlpha * 0.9f).coerceAtLeast(0.08f),
                                        ),
                                ) {
                                    Text(
                                        text = "No custom categories yet. Create one like 'Tomorrow' or 'Good Ones' above.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(12.dp),
                                    )
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    dialog.customCategories.forEach { category ->
                                        val isAssigned = category.id in dialog.assignedCategoryIds
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (isAssigned) {
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerLow
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .liquidGlass(
                                                    shape = RoundedCornerShape(14.dp),
                                                    accentGlow = isAssigned,
                                                )
                                                .clickable {
                                                    onAction(ToggleCategory(category.id, !isAssigned))
                                                },
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Checkbox(
                                                    checked = isAssigned,
                                                    onCheckedChange = { checked ->
                                                        onAction(ToggleCategory(category.id, checked))
                                                    },
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = category.name,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = if (isAssigned) FontWeight.SemiBold else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = { onAction(DismissDialog) },
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("Done")
                        }
                    },
                )
            }

            is ResultDialog.DeleteItem -> {
                ActionDialog(
                    title = stringResource(R.string.delete),
                    text = stringResource(
                        R.string.permanently_delete_format,
                        dialog.item.name
                    ),
                    confirmText = stringResource(R.string.delete),
                    dismissText = stringResource(R.string.cancel),
                    dismiss = {
                        onAction(DismissDialog)
                    },
                    confirm = {
                        onAction(
                            ResultPageAction.ResultAction(
                                SearchResponseAction(
                                    dialog.item,
                                    SearchResponseOperation.Delete
                                )
                            )
                        )
                        onAction(DismissDialog)
                    }
                )
            }
            is ResultDialog.UpdateTracker -> {
                val tracked = dialog.novel
                val glassStyle = LocalGlassStyle.current
                val dialogShape = GlassCardShape()
                val fmtTime: (Long?) -> String = { ms ->
                    if (ms == null || ms <= 0L) {
                        "Never"
                    } else {
                        android.text.format.DateUtils.getRelativeTimeSpanString(
                            ms,
                            System.currentTimeMillis(),
                            android.text.format.DateUtils.MINUTE_IN_MILLIS,
                        ).toString()
                    }
                }
                EnableDialogWindowBlur()
                AlertDialog(
                    onDismissRequest = { onAction(DismissDialog) },
                    containerColor = crystalDialogContainerColor(),
                    shape = dialogShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(
                            shape = dialogShape,
                            borderAlpha = (glassStyle.borderAlpha * 1.15f).coerceAtLeast(0.16f),
                            accentGlow = true,
                        ),
                    title = {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Chapter Tracker",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = tracked.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (!tracked.lastKnownLatestChapter.isNullOrBlank()) {
                                Text(
                                    text = "Latest: ${tracked.lastKnownLatestChapter}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "Known chapters: ${tracked.lastKnownChapterCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "Last checked: ${fmtTime(tracked.lastCheckedAtMs)}\nLast successful: ${fmtTime(tracked.lastSuccessfulCheckAtMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (tracked.missingChapterCount > 0 || tracked.changedTitleCount > 0 || tracked.duplicateChapterCount > 0) {
                                val parts = buildList {
                                    if (tracked.changedTitleCount > 0) add("${tracked.changedTitleCount} renamed")
                                    if (tracked.missingChapterCount > 0) add("${tracked.missingChapterCount} missing")
                                    if (tracked.duplicateChapterCount > 0) add("${tracked.duplicateChapterCount} duplicate")
                                }
                                Text(
                                    text = "Diff notes: ${parts.joinToString(" • ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (!tracked.lastError.isNullOrBlank()) {
                                Text(
                                    text = "Last error: ${tracked.lastError}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            if (!dialog.statusMessage.isNullOrBlank()) {
                                Text(
                                    text = dialog.statusMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Notifications",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = if (tracked.notifyEnabled) "Alert when new chapters arrive" else "Check quietly in Update Centre",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = tracked.notifyEnabled,
                                    onCheckedChange = { enabled ->
                                        onAction(ResultPageAction.SetFollowNotifications(enabled))
                                    },
                                )
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = { onAction(ResultPageAction.CheckUpdateNow) },
                            enabled = !dialog.isChecking,
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            if (dialog.isChecking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(if (dialog.isChecking) "Checking..." else "Check now")
                        }
                    },
                    dismissButton = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = { onAction(ResultPageAction.UnfollowNovel) }) {
                                Text("Unfollow", color = MaterialTheme.colorScheme.error)
                            }
                            TextButton(onClick = { onAction(DismissDialog) }) {
                                Text("Close")
                            }
                        }
                    },
                )
            }
            is ResultDialog.Migrate -> {
                var queryDraft by remember(dialog.sourceUrl) { mutableStateOf(dialog.query) }
                val glassStyle = LocalGlassStyle.current
                val dialogShape = GlassCardShape()
                EnableDialogWindowBlur()
                AlertDialog(
                    onDismissRequest = {
                        if (!dialog.isMigrating) onAction(DismissDialog)
                    },
                    containerColor = crystalDialogContainerColor(),
                    shape = dialogShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(
                            shape = dialogShape,
                            borderAlpha = (glassStyle.borderAlpha * 1.15f).coerceAtLeast(0.16f),
                            accentGlow = true,
                        ),
                    title = {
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
                                    text = "Migrate source",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "From ${dialog.sourceApiName.ifBlank { "current source" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = queryDraft,
                                    onValueChange = { queryDraft = it },
                                    placeholder = { Text("Novel title...") },
                                    singleLine = true,
                                    trailingIcon = {
                                        if (queryDraft.isNotEmpty()) {
                                            val clearInteraction = remember { MutableInteractionSource() }
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .padding(end = 6.dp)
                                                    .size(30.dp)
                                                    .glassPressScale(clearInteraction, pressedScale = 0.88f)
                                                    .clip(CircleShape)
                                                    .liquidGlass(shape = CircleShape)
                                                    .clickable(
                                                        interactionSource = clearInteraction,
                                                        indication = ripple(),
                                                        onClick = { queryDraft = "" },
                                                    ),
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.close_24px),
                                                    contentDescription = "Clear",
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier.weight(1f),
                                )
                                Button(
                                    onClick = {
                                        onAction(
                                            ResultPageAction.SearchMigrationCandidates(
                                                query = queryDraft,
                                                providerFilter = dialog.selectedProviderFilter,
                                            )
                                        )
                                    },
                                    enabled = !dialog.isSearching && !dialog.isMigrating && queryDraft.isNotBlank(),
                                    shape = CircleShape,
                                ) {
                                    Text("Search")
                                }
                            }

                            if (dialog.availableProviders.isNotEmpty()) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    item(key = "all") {
                                        FilterChip(
                                            selected = dialog.selectedProviderFilter == null,
                                            onClick = {
                                                onAction(
                                                    ResultPageAction.SearchMigrationCandidates(
                                                        query = queryDraft,
                                                        providerFilter = null,
                                                    )
                                                )
                                            },
                                            label = { Text("All sources", maxLines = 1) },
                                        )
                                    }
                                    items(
                                        items = dialog.availableProviders,
                                        key = { it },
                                        contentType = { "provider_filter_chip" },
                                    ) { providerName ->
                                        FilterChip(
                                            selected = dialog.selectedProviderFilter == providerName,
                                            onClick = {
                                                onAction(
                                                    ResultPageAction.SearchMigrationCandidates(
                                                        query = queryDraft,
                                                        providerFilter = providerName,
                                                    )
                                                )
                                            },
                                            label = { Text(providerName, maxLines = 1) },
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = !dialog.isMigrating) {
                                        onAction(
                                            ResultPageAction.ToggleMigrateRemoveOld(!dialog.removeOldSource)
                                        )
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = "Remove old source after migration",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = "Keeps progress, bookmarks, folders & history.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = dialog.removeOldSource,
                                    enabled = !dialog.isMigrating,
                                    onCheckedChange = {
                                        onAction(ResultPageAction.ToggleMigrateRemoveOld(it))
                                    },
                                )
                            }

                            if (!dialog.error.isNullOrBlank()) {
                                Text(
                                    text = dialog.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }

                            when {
                                dialog.isSearching -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                        Text(
                                            text = if (dialog.selectedProviderFilter != null) {
                                                "Searching ${dialog.selectedProviderFilter}..."
                                            } else {
                                                "Searching active providers..."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }

                                dialog.candidates.isEmpty() -> {
                                    Text(
                                        text = "Enter a title and tap Search to find matches across other providers.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 16.dp),
                                    )
                                }

                                else -> {
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f, fill = false),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        items(
                                            items = dialog.candidates,
                                            key = { "${it.apiName}|${it.url}" },
                                            contentType = { "migration_candidate" },
                                        ) { candidate ->
                                            val rowMigrating = dialog.isMigrating && dialog.migratingUrl == candidate.url
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(
                                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                                    )
                                                    .border(
                                                        width = 1.dp,
                                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                                        shape = RoundedCornerShape(14.dp),
                                                    )
                                                    .padding(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                AsyncImage(
                                                    model = candidate.posterUrl,
                                                    contentDescription = candidate.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(width = 40.dp, height = 56.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                                )
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                                ) {
                                                    Text(
                                                        text = candidate.title,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        text = "${candidate.apiName} · ${candidate.matchScore}% match",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                Button(
                                                    onClick = {
                                                        onAction(ResultPageAction.PerformMigration(candidate))
                                                    },
                                                    enabled = !dialog.isMigrating,
                                                    shape = RoundedCornerShape(12.dp),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                ) {
                                                    if (rowMigrating) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(16.dp),
                                                            strokeWidth = 2.dp,
                                                        )
                                                    } else {
                                                        Text("Migrate", maxLines = 1)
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
                        TextButton(
                            onClick = { onAction(DismissDialog) },
                            enabled = !dialog.isMigrating,
                        ) {
                            Text("Close")
                        }
                    },
                )
            }
        }
    }

    @Composable
    fun ResultScreenImpl(
        padding: PaddingValues, state: ResultState, onAction: (ResultPageAction) -> Unit
    ) {

        val response = state.response ?: return
        // val scrollState = rememberScrollState()
        val posterInteractionSource = remember { MutableInteractionSource() }
        val posterBigInteractionSource = remember { MutableInteractionSource() }

        val isPosterShown = remember { mutableStateOf(false) }

        val tabNames = persistentListOf(
            R.string.novel
        ).mutate { list ->
            if (!state.loadingResponse && state.api?.hasReviews == true) {
                list.add(R.string.reviews)
            }
            if (!response.loadData?.related.isNullOrEmpty()) {
                list.add(R.string.related)
            }
            if (state.chapters != null || (!response.isImported && !state.loadingResponse)) {
                list.add(R.string.chapters)
            }
        }
        val pagerState = rememberPagerState(
            initialPage = 0,
            pageCount = { tabNames.size }
        )
        LaunchedEffect(pagerState.currentPage) {
            /** If we scroll to a different page, then unselect stuff */
            if (tabNames.getOrNull(pagerState.currentPage) != R.string.chapters) {
                onAction(SelectChapters(BitSet()))
            }
        }

        val outerListState = rememberLazyListState()
        val novelScroll = rememberLazyListState()
        val reviewScroll = rememberLazyListState()
        val relatedScroll = rememberLazyGridState()
        val chapterScroll = rememberLazyListState()

        val scope = rememberCoroutineScope()

        // The back button is overridden to scroll up, or scroll to novel
        val backEnabled = remember {
            derivedStateOf(policy = structuralEqualityPolicy()) {
                pagerState.currentPage != 0 || outerListState.firstVisibleItemIndex > 0
            }
        }
        BackHandler(enabled = backEnabled.value) {
            scope.launch {
                // If we are on the wrong page, but full scrolled up, then scroll to the first page
                if (outerListState.firstVisibleItemIndex <= 0) {
                    pagerState.animateScrollToPage(0)
                    return@launch
                }
                // Otherwise scroll up
                outerListState.animateScrollToItem(0)
                // This is needed as otherwise you get weird nested scroll behavior
                when (tabNames.getOrNull(pagerState.currentPage)) {
                    R.string.novel -> {
                        novelScroll.animateScrollToItem(0)
                    }

                    R.string.reviews -> {
                        reviewScroll.animateScrollToItem(0)
                    }

                    R.string.related -> {
                        relatedScroll.animateScrollToItem(0)
                    }

                    R.string.chapters -> {
                        chapterScroll.animateScrollToItem(0)
                    }
                }
            }
        }

        val scrollAlpha = remember {
            derivedStateOf {
                if (outerListState.firstVisibleItemIndex != 0) {
                    1.0f
                } else {
                    (outerListState.firstVisibleItemScrollOffset.toFloat() / 200.toPx.toFloat()).coerceIn(
                        0.0f,
                        1.0f
                    )
                }
            } // (outerListState.value.toFloat() / 200.toPx.toFloat()).coerceIn(0.0f, 1.0f)
        }

        val glassStyle = LocalGlassStyle.current
        val auraEnabled = glassStyle.coverAuraGlow && !glassStyle.performanceMode
        val auraKey = remember(response.id, response.url, response.posterUrl) {
            response.posterUrl ?: "${response.apiName}:${response.name}"
        }
        var heroAura by remember(auraKey, auraEnabled) {
            mutableStateOf(
                if (auraEnabled) CoverAuraCache.get(auraKey) ?: Color.Unspecified
                else Color.Unspecified
            )
        }
        val bgColor = MaterialTheme.colorScheme.background
        val auraTint = if (heroAura != Color.Unspecified) heroAura else MaterialTheme.colorScheme.primary

        Box {
            Box(
                modifier = Modifier
                    .padding(
                        start = padding.calculateStartPadding(LocalLayoutDirection.current),
                        end = padding.calculateEndPadding(LocalLayoutDirection.current),
                        bottom = padding.calculateBottomPadding()
                    )
                    .fillMaxWidth()
                    .height(height = 246.dp + padding.calculateTopPadding())
                    .graphicsLayer {
                        alpha = 1.0f - scrollAlpha.value * 0.45f
                    }
            ) {
                // Full-bleed atmospheric blurred backdrop that melts seamlessly into the page surface
                AsyncImage(
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    model = response.blurImageRequest(),
                    contentDescription = stringResource(R.string.poster_descript),
                    alpha = 0.52f,
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val verticalFade = Brush.verticalGradient(
                                0.0f to bgColor.copy(alpha = 0.16f),
                                0.52f to bgColor.copy(alpha = 0.46f),
                                0.88f to bgColor.copy(alpha = 0.90f),
                                1.0f to bgColor,
                            )
                            val auraGlow = Brush.radialGradient(
                                colors = listOf(
                                    auraTint.copy(alpha = if (auraEnabled) 0.34f else 0.14f),
                                    Color.Transparent,
                                ),
                                center = Offset(size.width * 0.22f, size.height * 0.52f),
                                radius = size.maxDimension * 0.62f,
                            )
                            onDrawBehind {
                                drawRect(brush = auraGlow)
                                drawRect(brush = verticalFade)
                            }
                        }
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = padding.calculateTopPadding() + 14.dp, start = 16.dp, end = 16.dp, bottom = 24.dp)
                        .graphicsLayer {
                            val s = 1.0f - scrollAlpha.value * 0.05f
                            scaleX = s
                            scaleY = s
                        }
                ) {
                    val heroPosterShape = remember { RoundedCornerShape(20.dp) }
                    val heroPosterBorderBrush = remember(auraTint) {
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.46f),
                                auraTint.copy(alpha = 0.32f),
                                Color.White.copy(alpha = 0.12f),
                            )
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(width = 114.dp, height = 168.dp)
                            .glassPressScale(posterInteractionSource, pressedScale = 0.96f)
                            .clip(heroPosterShape)
                            .border(
                                width = 1.2.dp,
                                brush = heroPosterBorderBrush,
                                shape = heroPosterShape,
                            )
                            .indication(
                                interactionSource = posterInteractionSource,
                                indication = ripple()
                            )
                    ) {
                        AsyncImage(
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                            model = response.imageRequest(),
                            contentDescription = stringResource(R.string.poster_descript),
                            onSuccess = { resultState ->
                                if (auraEnabled && heroAura == Color.Unspecified) {
                                    val cached = CoverAuraCache.get(auraKey)
                                    if (cached != null) {
                                        heroAura = cached
                                    } else {
                                        val bmp = (resultState.result.image as? coil3.BitmapImage)?.bitmap
                                        if (bmp != null) {
                                            scope.launch {
                                                val resolved = CoverAuraCache.extract(bmp, auraKey)
                                                if (resolved != Color.Unspecified) {
                                                    heroAura = resolved
                                                }
                                            }
                                        }
                                    }
                                }
                            },
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Text(
                            text = response.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 42.dp),
                        )
                        Text(
                            text = (response.author?.takeIf { it.isNotBlank() }?.let { "$it · " } ?: "") + response.apiName,
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            response.loadData?.status?.let { status ->
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                                        .border(
                                            width = 0.8.dp,
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.44f),
                                            shape = CircleShape,
                                        )
                                        .padding(horizontal = 10.dp, vertical = 3.dp),
                                ) {
                                    Text(
                                        text = stringResource(status.resource),
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                    )
                                }
                            }
                            response.loadData?.chapters?.size?.takeIf { it > 0 }?.let { totalCh ->
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
                                        .border(
                                            width = 0.8.dp,
                                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.16f),
                                            shape = CircleShape,
                                        )
                                        .padding(horizontal = 10.dp, vertical = 3.dp),
                                ) {
                                    Text(
                                        text = "$totalCh ch",
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }

                        /** Unsure if we want to remove this due to spoilers */
                        response.loadData?.chapters?.lastOrNull()?.let { chapter ->
                            Text(
                                text = stringResource(R.string.latest_format, chapter.name),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            val parentFirstScrollConnection = remember {
                object : NestedScrollConnection {
                    override fun onPreScroll(
                        available: Offset,
                        source: NestedScrollSource
                    ): Offset {
                        val delta = available.y
                        return if (delta < 0 && outerListState.canScrollForward) {
                            val consumed = outerListState.dispatchRawDelta(-delta)
                            Offset(0f, -consumed)
                        } else {
                            Offset.Zero
                        }
                    }
                }
            }

            val copyContext = LocalContext.current
            val haptic = LocalHapticFeedback.current
            LazyColumn(modifier = Modifier.fillMaxSize(), state = outerListState) {
                item(key = "top spacer") {
                    Box(
                        Modifier
                            .height(210.dp + padding.calculateTopPadding())
                            .fillMaxWidth()
                    ) {
                        Box(
                            Modifier
                                .width(140.dp)
                                .fillMaxHeight()
                                .clickable(
                                    interactionSource = posterInteractionSource,
                                    indication = null,
                                    onClick = {
                                        isPosterShown.value = !isPosterShown.value
                                    }
                                )
                        )
                        // Interactive title + copy button layer sitting inside the LazyColumn item so
                        // taps and long-presses are never swallowed behind the scrolling container.
                        if (response.name.isNotBlank()) {
                            var showFullTitleDialog by remember(response.name) { mutableStateOf(false) }
                            val headerFade = (1.0f - scrollAlpha.value * 0.5f).coerceIn(0f, 1f)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = 144.dp,
                                        top = padding.calculateTopPadding() + 14.dp,
                                        end = 14.dp,
                                    )
                                    .graphicsLayer { alpha = headerFade },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(end = 44.dp)
                                        .height(54.dp)
                                        .combinedClickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = {
                                                showFullTitleDialog = true
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                com.lagradost.quicknovel.util.UIHelper.copyNovelTitle(
                                                    copyContext,
                                                    response.name,
                                                )
                                            },
                                        )
                                )
                            if (showFullTitleDialog) {
                                val glassStyle = LocalGlassStyle.current
                                val dialogShape = GlassCardShape()
                                EnableDialogWindowBlur()
                                AlertDialog(
                                    onDismissRequest = { showFullTitleDialog = false },
                                    containerColor = crystalDialogContainerColor(),
                                    shape = dialogShape,
                                    modifier = Modifier.liquidGlass(
                                        shape = dialogShape,
                                        borderAlpha = (glassStyle.borderAlpha * 1.15f).coerceAtLeast(0.16f),
                                        accentGlow = true,
                                    ),
                                    title = {
                                        Text(
                                            text = "Full Novel Title",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    },
                                    text = {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .verticalScroll(rememberScrollState()),
                                            verticalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            SelectionContainer {
                                                Text(
                                                    text = response.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                            }
                                            val subtitle = buildString {
                                                response.author?.takeIf { it.isNotBlank() }?.let {
                                                    append(it)
                                                    append(" · ")
                                                }
                                                append(response.apiName)
                                            }
                                            if (subtitle.isNotBlank()) {
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                                ) {
                                                    Text(
                                                        text = subtitle,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    confirmButton = {
                                        Button(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                com.lagradost.quicknovel.util.UIHelper.copyNovelTitle(
                                                    copyContext,
                                                    response.name,
                                                )
                                                showFullTitleDialog = false
                                            }
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_baseline_content_copy_24),
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(stringResource(R.string.copy_novel_name))
                                        }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { showFullTitleDialog = false }) {
                                            Text(stringResource(android.R.string.cancel))
                                        }
                                    },
                                )
                            }
                                val copyInteraction = remember { MutableInteractionSource() }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(38.dp)
                                        .glassPressScale(copyInteraction, pressedScale = 0.90f)
                                        .clip(CircleShape)
                                        .liquidGlass(
                                            shape = CircleShape,
                                            containerAlpha = 0.56f,
                                            borderAlpha = 0.24f,
                                        )
                                        .clickable(
                                            interactionSource = copyInteraction,
                                            indication = ripple(),
                                            role = Role.Button,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                com.lagradost.quicknovel.util.UIHelper.copyNovelTitle(
                                                    copyContext,
                                                    response.name,
                                                )
                                            },
                                        ),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_baseline_content_copy_24),
                                        contentDescription = stringResource(R.string.copy_novel_name),
                                        tint = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                item(key = "bookmark holder") {
                    val chaptersList = response.loadData?.chapters
                    val totalChaptersCount = chaptersList?.size ?: 0
                    val readCount = response.chaptersRead?.cardinality() ?: 0
                    val dlState = response.downloadState
                    val downloadedCount = dlState?.totalDownloadedAfterOffset ?: 0
                    val canStream = !chaptersList.isNullOrEmpty()
                    val canReadOffline = dlState != null && (
                        dlState.totalDownloadedAfterOffset > dlState.downloadOffset ||
                            (dlState.downloadStatus == BookDownloadStatus.Done && dlState.totalBytes > 0)
                        )
                    val primaryReadLabel = when {
                        readCount > 0 && totalChaptersCount > 0 -> "Continue ($readCount/$totalChaptersCount)"
                        canReadOffline -> stringResource(R.string.read_epub)
                        else -> stringResource(R.string.stream_read)
                    }

                    Column(
                        modifier = Modifier
                            .clip(
                                RoundedCornerShape(
                                    topStart = 28.dp,
                                    topEnd = 28.dp,
                                )
                            )
                            .background(color = MaterialTheme.colorScheme.background)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val responseError = state.responseError
                        if (responseError != null) {
                            val bannerContext = LocalContext.current
                            val cfChallengeBanner = remember(responseError) {
                                com.lagradost.quicknovel.network.CloudflareChallengeManager.findCloudflareChallenge(responseError)
                            }
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        0.75.dp,
                                        MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
                                        RoundedCornerShape(18.dp),
                                    ),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = throwableToMessage(responseError),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        TextButton(
                                            onClick = { onAction(Reload) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        ) {
                                            Text("Retry")
                                        }
                                        if (cfChallengeBanner != null) {
                                            TextButton(
                                                onClick = {
                                                    com.lagradost.quicknovel.network.CloudflareChallengeManager.launchVerification(
                                                        bannerContext,
                                                        cfChallengeBanner.url.ifBlank { response.url },
                                                    ) {
                                                        onAction(Reload)
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            ) {
                                                Text(stringResource(R.string.open_verification))
                                            }
                                        }
                                        Button(
                                            onClick = { onAction(ResultPageAction.OpenMigrate) },
                                            shape = CircleShape,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_baseline_swap_horiz_24),
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp),
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("Migrate")
                                        }
                                    }
                                }
                            }
                        }

                        if (canStream || canReadOffline || dlState != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val readInteraction = remember { MutableInteractionSource() }
                                val readOperation = if (canStream) {
                                    SearchResponseOperation.Stream
                                } else {
                                    SearchResponseOperation.Read
                                }
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .glassPressScale(readInteraction, pressedScale = 0.96f)
                                        .clip(PillShape())
                                        .liquidGlass(
                                            shape = PillShape(),
                                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                                            borderAlpha = maxOf(glassStyle.borderAlpha, 0.24f),
                                            accentGlow = true,
                                        )
                                        .clickable(
                                            enabled = canStream || canReadOffline,
                                            interactionSource = readInteraction,
                                            indication = ripple(),
                                            role = Role.Button,
                                            onClick = {
                                                onAction(
                                                    ResultAction(
                                                        SearchResponseAction(response, readOperation)
                                                    )
                                                )
                                            },
                                        )
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                                ) {
                                    Icon(
                                        painter = painterResource(
                                            if (canStream) R.drawable.netflix_play else R.drawable.book_2_24px
                                        ),
                                        contentDescription = primaryReadLabel,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = primaryReadLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                if (dlState != null && totalChaptersCount > 0) {
                                    val isActivelyDownloading =
                                        dlState.downloadStatus == BookDownloadStatus.Downloading ||
                                            dlState.downloadStatus == BookDownloadStatus.Pending
                                    val isPaused = dlState.downloadStatus == BookDownloadStatus.Paused
                                    val isFullyDownloaded = downloadedCount >= totalChaptersCount
                                    val quickDlOp = when {
                                        isActivelyDownloading -> SearchResponseOperation.Pause
                                        isPaused -> SearchResponseOperation.Resume
                                        isFullyDownloaded -> SearchResponseOperation.Read
                                        else -> SearchResponseOperation.Download
                                    }
                                    val quickDlLabel = when {
                                        isActivelyDownloading -> "${((response.downloadPercentage ?: 0f) * 100).toInt()}%"
                                        isPaused -> stringResource(R.string.resume)
                                        isFullyDownloaded -> "Offline"
                                        downloadedCount > 0 -> "$downloadedCount/$totalChaptersCount"
                                        else -> stringResource(R.string.download)
                                    }
                                    val quickDlIcon = when {
                                        isActivelyDownloading -> R.drawable.ic_baseline_pause_24
                                        isPaused -> R.drawable.play_arrow_24px
                                        isFullyDownloaded -> R.drawable.check_circle
                                        else -> R.drawable.arrow_circle_down_24px
                                    }
                                    val dlQuickInteraction = remember { MutableInteractionSource() }
                                    Row(
                                        modifier = Modifier
                                            .height(48.dp)
                                            .glassPressScale(dlQuickInteraction, pressedScale = 0.95f)
                                            .clip(PillShape())
                                            .liquidGlass(
                                                shape = PillShape(),
                                                tint = if (isFullyDownloaded || isActivelyDownloading) {
                                                    auraTint.copy(alpha = 0.14f)
                                                } else {
                                                    Color.Unspecified
                                                },
                                                borderAlpha = maxOf(glassStyle.borderAlpha, 0.18f),
                                                accentGlow = isActivelyDownloading,
                                            )
                                            .clickable(
                                                interactionSource = dlQuickInteraction,
                                                indication = ripple(),
                                                role = Role.Button,
                                                onClick = {
                                                    onAction(
                                                        ResultAction(
                                                            SearchResponseAction(response, quickDlOp)
                                                        )
                                                    )
                                                },
                                            )
                                            .padding(horizontal = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            painter = painterResource(quickDlIcon),
                                            contentDescription = quickDlLabel,
                                            tint = if (isFullyDownloaded || isActivelyDownloading) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onBackground
                                            },
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = quickDlLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(84.dp)
                                .liquidGlass(
                                    shape = PillShape(),
                                    tint = auraTint.copy(alpha = 0.08f),
                                    borderAlpha = maxOf(glassStyle.borderAlpha, 0.16f),
                                )
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            val isBookmarked = state.bookmark != ReadType.NONE
                            TextIcon(
                                text = stringResource(if (!isBookmarked) R.string.bookmark else state.bookmark.stringRes),
                                icon = if (!isBookmarked) R.drawable.ic_baseline_add_24 else R.drawable.ic_baseline_bookmark_24,
                                tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                            ) {
                                onAction(ResultPageAction.OpenBookmark)
                            }
                            if (!response.isImported) {
                                TextIcon(
                                    text = stringResource(if (state.isFollowed) R.string.following_updates else R.string.follow_updates),
                                    icon = if (state.isFollowed) R.drawable.ic_baseline_notifications_active_24 else R.drawable.notifications_active_24px,
                                    tint = if (state.isFollowed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                                ) {
                                    onAction(ResultPageAction.ToggleFollow)
                                }
                            }
                            if (!response.isImported) {
                                TextIcon(
                                    text = "Migrate",
                                    icon = R.drawable.ic_baseline_swap_horiz_24,
                                ) {
                                    onAction(ResultPageAction.OpenMigrate)
                                }
                            }
                            TextIcon(
                                stringResource(R.string.download_open_action),
                                R.drawable.ic_baseline_public_24,
                            ) {
                                openInBrowser(response.url)
                            }
                            TextIcon(
                                stringResource(R.string.result_share),
                                R.drawable.ic_outline_share_24,
                            ) {
                                safe {
                                    val i = Intent(Intent.ACTION_SEND)
                                    i.type = "text/plain"
                                    i.putExtra(Intent.EXTRA_SUBJECT, response.name)
                                    i.putExtra(Intent.EXTRA_TEXT, response.url)
                                    activity?.startActivity(Intent.createChooser(i, response.name))
                                }
                            }
                        }
                    }
                }
                if (tabNames.size > 1) {
                    item(key = "tab layout") {
                        HorizontalTab(
                            edgePadding = MaterialTheme.padding.medium,
                            pagerState = pagerState,
                            names = tabNames,
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    }
                }

                item(key = "content") {
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    val statusBarTopPx = with(density) { padding.calculateTopPadding().roundToPx() }
                    val contentTopInset by remember(statusBarTopPx) {
                        derivedStateOf {
                            val contentItem = outerListState.layoutInfo.visibleItemsInfo
                                .firstOrNull { it.key == "content" }
                            if (contentItem == null) {
                                0.dp
                            } else {
                                val overlapPx = (statusBarTopPx - contentItem.offset).coerceIn(0, statusBarTopPx)
                                with(density) { overlapPx.toDp() }
                            }
                        }
                    }

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillParentMaxHeight()
                            .background(MaterialTheme.colorScheme.background)
                            .padding(top = contentTopInset),
                        verticalAlignment = Alignment.Top
                    ) { page ->
                        when (tabNames[page]) {
                            R.string.novel -> {
                                NovelPage(state, onAction, novelScroll)
                            }

                            R.string.reviews -> {
                                ReviewsPage(
                                    loadingReviews = state.reviews.loading,
                                    reviews = state.reviews.items,
                                    nestedScrollConnection = parentFirstScrollConnection,
                                    onAction = onAction,
                                    innerListState = reviewScroll,
                                )
                            }

                            R.string.related -> {
                                RelatedPage(
                                    nestedScrollConnection = parentFirstScrollConnection,
                                    related = response.loadData?.related ?: persistentListOf(),
                                    onAction = onAction,
                                    innerListState = relatedScroll
                                )
                            }

                            R.string.chapters -> {
                                val chapters = state.chapters
                                if (chapters != null && chapters.data.isNotEmpty()) {
                                    ChapterPage(
                                        response = response,
                                        chapters = chapters,
                                        onAction = onAction,
                                        nestedScrollConnection = parentFirstScrollConnection,
                                        innerListState = chapterScroll
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 24.dp, vertical = 32.dp),
                                        contentAlignment = Alignment.TopCenter,
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Text(
                                                text = if (state.loadingResponse) {
                                                    "Loading chapters from ${response.apiName}..."
                                                } else {
                                                    "Chapters could not be loaded from ${response.apiName}"
                                                },
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                textAlign = TextAlign.Center,
                                            )
                                            if (!state.loadingResponse) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    OutlinedButton(
                                                        onClick = { onAction(Reload) },
                                                        shape = CircleShape,
                                                    ) {
                                                        Text("Retry")
                                                    }
                                                    Button(
                                                        onClick = { onAction(ResultPageAction.OpenMigrate) },
                                                        shape = CircleShape,
                                                    ) {
                                                        Text("Migrate")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            else -> {

                            }
                        }
                    }
                }
            }

            // Guard scrim behind the system status bar once the header collapses so scrolled
            // tabs, filter chips, and chapter rows never visually clash with the clock/icons.
            val statusGuardAlpha = ((scrollAlpha.value - 0.55f) / 0.35f).coerceIn(0f, 1f)
            if (statusGuardAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(padding.calculateTopPadding())
                        .align(Alignment.TopCenter)
                        .background(
                            MaterialTheme.colorScheme.background.copy(alpha = 0.96f * statusGuardAlpha)
                        )
                )
            }

            val animatedAlpha: Float by animateFloatAsState(
                if (isPosterShown.value) {
                    1f
                } else {
                    0f
                },
                label = "alpha",
                animationSpec = tween(durationMillis = 200),
            )

            BackHandler(enabled = isPosterShown.value) {
                isPosterShown.value = false
            }

            if (animatedAlpha > 0.0f) {
                AsyncImage(
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = animatedAlpha }
                        .background(color = MaterialTheme.colorScheme.background.copy(alpha = 0.8f))
                        .clickable(
                            onClick = {
                                isPosterShown.value = !isPosterShown.value
                            }),
                    model = response.fullImageRequest(),
                    contentDescription = stringResource(R.string.poster_descript),
                )
            }
        }
    }

    @Composable
    fun BoxScope.FloatingStreamRead(
        response: ImmutableSearchResponse,
        onAction: (ResultPageAction) -> Unit
    ) {
        val fabInteraction = remember { MutableInteractionSource() }
        val primaryColor = MaterialTheme.colorScheme.primary
        val fabBorderBrush = remember(primaryColor) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.36f),
                    primaryColor.copy(alpha = 0.25f),
                )
            )
        }
        ExtendedFloatingActionButton(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .glassPressScale(fabInteraction, pressedScale = 0.94f)
                .border(
                    width = 1.dp,
                    brush = fabBorderBrush,
                    shape = CircleShape,
                ),
            interactionSource = fabInteraction,
            shape = CircleShape,
            onClick = {
                onAction(
                    ResultPageAction.ResultAction(
                        SearchResponseAction(response, SearchResponseOperation.Stream)
                    )
                )
            },
            elevation = FloatingActionButtonDefaults.elevation(
                defaultElevation = 4.dp,
                pressedElevation = 8.dp,
                focusedElevation = 6.dp,
                hoveredElevation = 6.dp
            ),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            text = {
                Text(
                    text = stringResource(R.string.stream_read),
                    fontWeight = FontWeight.SemiBold,
                )
            },
            icon = {
                Icon(
                    modifier = Modifier.size(22.dp),
                    painter = painterResource(R.drawable.netflix_play),
                    contentDescription = stringResource(R.string.stream_read)
                )
            },
            expanded = true
        )
    }

    @Composable
    fun SortHeader(chapters: ImmutableChapterList, onAction: (ResultPageAction) -> Unit) {
        var selectSortingMethodDialog by remember { mutableStateOf(false) }

        if (selectSortingMethodDialog) {
            SinglePairSelectDialog(
                entries = chapterSortingMethods.associate {
                    (it.id to it.inverse) to stringResource(
                        it.name
                    )
                },
                selectedKey = chapters.sortingMethod,
                title = stringResource(R.string.filter_dialog_sort_by),
                confirmText = stringResource(R.string.sort_apply),
                dismissText = stringResource(R.string.sort_cancel),
                dismiss = {
                    selectSortingMethodDialog = false
                },
                confirm = { key ->
                    onAction(SetChapterSort(key))
                    selectSortingMethodDialog = false
                }
            )
        }

        val glassStyle = LocalGlassStyle.current
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
        ) {
            RootBaseSearchBar(
                windowInsets = WindowInsets(),
                onQueryChange = { query ->
                    onAction(SetChapterFilterQuery(query))
                }, onSearch = { query ->
                    onAction(SetChapterFilterQuery(query))
                },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.search_icon),
                        contentDescription = stringResource(R.string.search),
                        modifier = Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                },
                trailingIcon = {
                    val sortInteraction = remember { MutableInteractionSource() }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .glassPressScale(sortInteraction, pressedScale = 0.90f)
                            .clip(CircleShape)
                            .liquidGlass(
                                shape = CircleShape,
                                containerAlpha = (glassStyle.containerAlpha * 0.78f).coerceAtLeast(0.32f),
                                borderAlpha = maxOf(glassStyle.borderAlpha, 0.14f),
                            )
                            .clickable(
                                interactionSource = sortInteraction,
                                indication = ripple(),
                                role = Role.Button,
                                onClick = { selectSortingMethodDialog = true },
                            ),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sort_24dp),
                            tint = MaterialTheme.colorScheme.onBackground,
                            contentDescription = stringResource(R.string.mainpage_sort_by_button_text),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                },
                containerColor = Color.Transparent,
                placeholder = stringResource(R.string.search_chapters_hint)
            )
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun FilterHeader(chapters: ImmutableChapterList, onAction: (ResultPageAction) -> Unit) {
        val glassStyle = LocalGlassStyle.current
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(state = rememberScrollState())
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(modifier = Modifier.width(MaterialTheme.padding.small))
                SelectSingleButton(
                    name = R.string.all to R.string.all,
                    filterMethodType = ChapterFilterMethodType.All to ChapterFilterMethodType.All,
                    filtering = chapters.filtering.filterMethodType,
                    onAction = onAction
                )
                SelectSingleButton(
                    name = R.string.downloaded to R.string.not_downloaded,
                    filterMethodType = ChapterFilterMethodType.Downloaded to ChapterFilterMethodType.UnDownloaded,
                    filtering = chapters.filtering.filterMethodType,
                    onAction = onAction
                )
                SelectSingleButton(
                    name = R.string.has_read to R.string.not_read,
                    filterMethodType = ChapterFilterMethodType.Read to ChapterFilterMethodType.UnRead,
                    filtering = chapters.filtering.filterMethodType,
                    onAction = onAction
                )
                Spacer(modifier = Modifier.width(MaterialTheme.padding.small))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MaterialTheme.padding.medium),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
                modifier = Modifier.liquidGlass(
                    shape = CircleShape,
                    borderAlpha = maxOf(glassStyle.borderAlpha, 0.12f),
                ),
            ) {
                Text(
                    text = stringResource(
                        R.string.read_action_chapters_formatted,
                        if (chapters.filtered.size == chapters.data.size) {
                            chapters.filtered.size.toString()
                        } else {
                            "${chapters.filtered.size}/${chapters.data.size}"
                        }
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }

    @Composable
    fun ChapterPage(
        response: ImmutableSearchResponse,
        chapters: ImmutableChapterList,
        onAction: (ResultPageAction) -> Unit,
        nestedScrollConnection: NestedScrollConnection,
        innerListState: LazyListState,
    ) {
        LazyColumn(
            state = innerListState,
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(nestedScrollConnection)
                .background(MaterialTheme.colorScheme.background),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(
                top = 8.dp,
                bottom = 80.dp + MaterialTheme.padding.medium * 2 + 20.dp
            )
        ) {
            item(key = "sort header", contentType = "sort_header") {
                SortHeader(chapters = chapters, onAction = onAction)
            }
            item(key = "filter header", contentType = "filter_header") {
                FilterHeader(chapters = chapters, onAction = onAction)
                Spacer(Modifier.height(2.dp))
            }
            items(
                items = chapters.sorted,
                key = { index -> index },
                contentType = { "chapter_item" },
            ) { index ->
                ChapterItem(
                    response = response,
                    chapter = chapters.data[index]!!,
                    onAction = onAction,
                    modifier = Modifier.animateItem(),
                    selection = chapters.selected,
                    sortingMethodType = chapters.sortingMethod
                )
            }
        }
    }

    @Composable
    fun SelectSingleButton(
        name: Pair<Int, Int>,
        filtering: PersistentSet<ChapterFilterMethodType>,
        filterMethodType: Pair<ChapterFilterMethodType, ChapterFilterMethodType>,
        onAction: (ResultPageAction) -> Unit,
    ) {
        val (aName, bName) = name
        val (aFilter, bFilter) = filterMethodType
        val aSelected = filtering.contains(aFilter)
        val bSelected = filtering.contains(bFilter)

        WhiteFilterChip(
            selected = aSelected || bSelected,
            label = stringResource(if (bSelected) bName else aName)
        ) {
            if (aSelected) {
                onAction(SetChapterFilterMethod(persistentSetOf(bFilter)))
            } else {
                onAction(SetChapterFilterMethod(persistentSetOf(aFilter)))
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun ChapterItem(
        response: ImmutableSearchResponse,
        chapter: ImmutableChapterData,
        onAction: (ResultPageAction) -> Unit,
        selection: BitSet,
        modifier: Modifier,
        sortingMethodType: ChapterSortingMethodType
    ) {
        val isSelectingChapters = !selection.isEmpty
        val isSelected = selection.get(chapter.index)

        val toggleClick = {
            onAction(
                SelectChapters(
                    if (isSelected) {
                        selection.copy().apply {
                            clear(chapter.index)
                        }
                    } else {
                        selection.copy().apply {
                            set(chapter.index)
                        }
                    }
                )
            )
        }

        val isSpecialChapter =
            /** Offset = 0 is no partial download */
            chapter.index > 0 && response.downloadState?.downloadOffset == chapter.index

        if (isSpecialChapter && (
                    sortingMethodType == ChapterSortingMethodType.Default || sortingMethodType == ChapterSortingMethodType.Ascending
                    )
        ) {
            ChapterStroke((chapter.index + 1).toString())
        }

        val glassStyle = LocalGlassStyle.current
        val isRead = response.chaptersRead?.get(chapter.index) == true
        val downloadState = response.downloadState
        val isDownloaded = downloadState?.downloadedChapters?.get(chapter.index)
        val rowShape = OvalRowShape(28.dp)
        val rowInteractionSource = remember { MutableInteractionSource() }
        val rowContainerAlpha = when {
            isSelected -> 0.72f
            isRead -> (glassStyle.containerAlpha * 0.62f).coerceAtLeast(0.28f)
            else -> glassStyle.containerAlpha
        }
        val rowTint = when {
            isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            isDownloaded == true && !isRead -> MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
            else -> Color.Unspecified
        }

        val contentColor = MaterialTheme.colorScheme.onBackground

        CompositionLocalProvider(
            LocalContentColor provides contentColor,
            LocalMinimumInteractiveComponentSize provides 0.dp,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = MaterialTheme.padding.small, vertical = 2.dp)
                    .glassPressScale(rowInteractionSource, pressedScale = 0.98f)
                    .clip(rowShape)
                    .liquidGlass(
                        shape = rowShape,
                        containerAlpha = rowContainerAlpha,
                        tint = rowTint,
                        accentGlow = isSelected,
                        borderAlpha = maxOf(glassStyle.borderAlpha * if (isRead) 0.55f else 1.0f, 0.08f),
                    )
                    .combinedClickable(
                        interactionSource = rowInteractionSource,
                        indication = ripple(),
                        role = Role.Button,
                        onClick = if (isSelectingChapters) {
                            toggleClick
                        } else {
                            {
                                onAction(
                                    ChapterAction(
                                        response,
                                        chapter,
                                        ChapterOperation.Stream
                                    )
                                )
                            }
                        },
                        onClickLabel = if (isSelectingChapters) {
                            stringResource(R.string.select_chapter)
                        } else {
                            stringResource(R.string.stream_read)
                        },
                        onLongClick = toggleClick,
                        onLongClickLabel = stringResource(R.string.select_chapter)
                    )
                    .padding(horizontal = 14.dp, vertical = 11.dp)
            ) {
                if (isRead) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.check_24px),
                            contentDescription = stringResource(R.string.has_read),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(20.dp)
                            .clip(CircleShape)
                            .background(
                                if (isDownloaded == true) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                }
                            )
                    )
                }

                Spacer(Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1.0f)) {
                    Text(
                        text = chapter.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isRead) FontWeight.Normal else FontWeight.Medium,
                        color = LocalContentColor.current.copy(alpha = if (isRead) 0.62f else 1.0f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val displayDate = chapter.dateOfRelease?.trim()?.takeIf {
                        it.isNotEmpty() && !it.equals("null", ignoreCase = true) && !it.equals("undefined", ignoreCase = true)
                    }
                    if (displayDate != null) {
                        Text(
                            text = displayDate,
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalContentColor.current.copy(alpha = if (isRead) 0.50f else 0.70f)
                        )
                    }
                }

                Spacer(
                    Modifier
                        .width(MaterialTheme.padding.small)
                        .weight(0.01f)
                )

                val isDownloading = downloadState?.chapterProgress?.progress == chapter.index
                val isPending = downloadState?.pendingChapters?.get(chapter.index)

                when {
                    isDownloading -> null to null
                    isPending == true -> R.drawable.not_started to null
                    isDownloaded == true -> R.drawable.check_circle to null
                    isDownloaded == false -> R.drawable.arrow_circle_down_24px to ChapterOperation.Download
                    else -> null
                }?.let { (icon, action) ->
                    val dlInteraction = remember { MutableInteractionSource() }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .glassPressScale(dlInteraction, pressedScale = 0.90f)
                            .clip(CircleShape)
                            .liquidGlass(
                                shape = CircleShape,
                                containerAlpha = if (isDownloaded == true) {
                                    0.46f
                                } else {
                                    (glassStyle.containerAlpha * 0.74f).coerceAtLeast(0.28f)
                                },
                                accentGlow = isDownloaded == true,
                                borderAlpha = maxOf(glassStyle.borderAlpha, 0.14f),
                            )
                            .clickable(
                                enabled = action != null,
                                interactionSource = dlInteraction,
                                indication = ripple(),
                                role = Role.Button,
                                onClick = {
                                    if (action != null) {
                                        onAction(
                                            ChapterAction(
                                                response,
                                                chapter,
                                                action
                                            )
                                        )
                                    }
                                },
                            ),
                    ) {
                        if (icon != null) {
                            Icon(
                                painter = painterResource(icon),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = if (isDownloaded == true) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                            )
                        } else {
                            CircularProgressIndicator(
                                modifier = Modifier.size(19.dp),
                                color = LocalContentColor.current,
                                strokeWidth = 2.5.dp
                            )
                        }
                    }
                }
            }
        }

        if (isSpecialChapter && (sortingMethodType == ChapterSortingMethodType.RevAscending)) {
            ChapterStroke((chapter.index + 1).toString())
        }
    }

    @Composable
    fun ChapterStroke(
        name: String
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(MaterialTheme.padding.medium),
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StrokeLine(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1.0f)
            )
            Text(
                stringResource(R.string.download_from_chapter) + " $name +",
                color = MaterialTheme.colorScheme.primary
            )
            StrokeLine(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1.0f)
            )
        }
    }

    @Composable
    fun StrokeLine(
        dashWidth: Dp = 10.dp,
        gapWidth: Dp = 10.dp,
        dashHeight: Dp = 3.dp,
        color: Color,
        modifier: Modifier
    ) {
        Canvas(
            modifier = modifier.height(dashHeight)
        ) {
            val pathEffect = PathEffect.dashPathEffect(
                intervals = floatArrayOf(dashWidth.toPx(), gapWidth.toPx()),
                phase = 0f
            )

            drawLine(
                color = color,
                start = Offset(0f, 0f),
                end = Offset(size.width, 0f),
                pathEffect = pathEffect,
                strokeWidth = dashHeight.toPx()
            )
        }
    }

    @Composable
    fun ReviewsPage(
        loadingReviews: Boolean,
        reviews: PersistentList<ImmutableReview>,
        nestedScrollConnection: NestedScrollConnection,
        onAction: (ResultPageAction) -> Unit,
        innerListState: LazyListState,
    ) {
        LazyColumn(
            state = innerListState,
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(nestedScrollConnection)
                .background(MaterialTheme.colorScheme.background),
        ) {
            items(
                items = reviews,
                key = { item -> item.randomUuid },
                contentType = { "review_item" },
            ) { review ->
                ReviewItem(review, modifier = Modifier.animateItem(), onAction = onAction)
            }
            if (loadingReviews) {
                item(key = "loading more reviews", contentType = "loading_reviews") {
                    if (reviews.isEmpty()) {
                        Column {
                            ReviewLoadingItem()
                            ReviewLoadingItem()
                            ReviewLoadingItem()
                            ReviewLoadingItem()
                        }
                    } else {
                        ReviewLoadingItem()
                    }
                }
            }
        }

        val shouldLoadMore = remember {
            derivedStateOf {
                val lastVisibleIndex =
                    innerListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                val totalItems = innerListState.layoutInfo.totalItemsCount
                lastVisibleIndex >= totalItems - 5
            }
        }

        LaunchedEffect(shouldLoadMore.value) {
            if (shouldLoadMore.value && !loadingReviews) {
                onAction(ExpandReviews)
            }
        }
    }

    @Composable
    fun ReviewLoadingItem(
        modifier: Modifier = Modifier,
    ) {
        Column(
            modifier = modifier
                .padding(MaterialTheme.padding.medium),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .circle()
                        .loading()
                )

                Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small)) {
                    LoadingLine(0.8f)
                    LoadingLine(0.4f)
                }
            }

            LoadingLine()
            LoadingLine()
            LoadingLine()
            LoadingLine(0.7f)
        }
    }

    @Composable
    fun ReviewItem(
        review: ImmutableReview,
        modifier: Modifier,
        onAction: (ResultPageAction) -> Unit,
    ) {
        val expanded = rememberSaveable { mutableStateOf(false) }
        val showSpoiler = rememberSaveable { mutableStateOf(false) }

        val glassStyle = LocalGlassStyle.current
        val reviewShape = OvalRowShape(24.dp)
        Column(
            modifier = modifier
                .padding(horizontal = MaterialTheme.padding.small, vertical = 4.dp)
                .clip(reviewShape)
                .liquidGlass(
                    shape = reviewShape,
                    borderAlpha = maxOf(glassStyle.borderAlpha, 0.12f),
                )
                .padding(vertical = MaterialTheme.padding.medium),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = MaterialTheme.padding.medium),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium)
            ) {
                if (review.avatarUrl != null) {
                    AsyncImage(
                        contentScale = ContentScale.Crop,
                        model = review.imageRequest(),
                        contentDescription = stringResource(R.string.user_image_avatar),
                        modifier = Modifier
                            .size(40.dp)
                            .circle()
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f),
                                shape = CircleShape
                            )
                    )
                }

                Column {
                    if (!review.title.isNullOrBlank()) {
                        Text(
                            text = review.title,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(
                            MaterialTheme.padding.small
                        )
                    ) {
                        if (review.username != null) {
                            Text(
                                text = review.username,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        if (review.date != null) {
                            Text(
                                text = review.date,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }

            if (review.rating != null || review.ratings != null || review.containsSpoilers) {
                FlowRow(
                    modifier = Modifier
                        .padding(horizontal = MaterialTheme.padding.medium)
                        .padding(top = MaterialTheme.padding.small),
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                    verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                ) {
                    if (review.containsSpoilers) {
                        RatingChip(text = stringResource(R.string.spoilers), isWhite = true)
                    }
                    review.rating?.let {
                        RatingChip(
                            text = stringResource(R.string.overall) + " " + LocalContext.current.getRatingReview(
                                it
                            ), isWhite = true
                        )
                    }
                    review.ratings?.forEach { (rating, name) ->
                        RatingChip(
                            text = "$name " + LocalContext.current.getRatingReview(
                                rating
                            ), isWhite = false
                        )
                    }
                }
            }

            val isSpoilerActive = review.containsSpoilers && !showSpoiler.value

            Text(
                modifier = Modifier
                    .padding(horizontal = MaterialTheme.padding.small)
                    .fillMaxWidth()
                    .rounded()
                    .clickable(onClick = {
                        if (isSpoilerActive) {
                            showSpoiler.value = true
                        } else {
                            expanded.value = !expanded.value
                        }
                    })
                    .padding(MaterialTheme.padding.small)
                    .background(
                        if (isSpoilerActive) {
                            MaterialTheme.colorScheme.onBackground
                        } else {
                            Color.Transparent
                        }, shape = RoundedShape()
                    ),
                text = review.content.html(),
                color = if (isSpoilerActive) {
                    Color.Transparent
                } else {
                    MaterialTheme.colorScheme.onBackground
                },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = if (expanded.value) Int.MAX_VALUE else 8,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    @Composable
    fun RatingChip(text: String, isWhite: Boolean) {
        Text(
            modifier = Modifier
                .clip(CircleShape)
                .background(
                    color = if (isWhite) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                    } else {
                        MaterialTheme.colorScheme.onBackground.copy(alpha = 0.07f)
                    },
                    shape = CircleShape,
                )
                .border(
                    width = 0.75.dp,
                    color = if (isWhite) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.36f)
                    } else {
                        MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f)
                    },
                    shape = CircleShape,
                )
                .padding(horizontal = 11.dp, vertical = 5.dp),
            color = if (isWhite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
        )
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    fun NovelPage(
        state: ResultState,
        onAction: (ResultPageAction) -> Unit,
        innerListState: LazyListState,
    ) {
        val expanded = rememberSaveable { mutableStateOf(false) }
        val response = state.response ?: return

        LazyColumn(state = innerListState) {
            item(key = "infobar") {
                Row(
                    modifier = Modifier
                        .padding(horizontal = MaterialTheme.padding.medium, vertical = MaterialTheme.padding.small)
                        .fillMaxWidth()
                        .height(68.dp)
                        .liquidGlass(
                            shape = PillShape(),
                            borderAlpha = maxOf(LocalGlassStyle.current.borderAlpha, 0.14f),
                        )
                ) {
                    val isLoadingChapters = state.loadingResponse && response.loadData == null
                    TextInfo(
                        response.loadData?.views?.let(::humanReadableByteCountSI)
                            ?: if (isLoadingChapters) "..." else stringResource(R.string.no_data),
                        stringResource(R.string.views),
                    )
                    TextInfo(
                        response.rating?.let { LocalContext.current.getRating(it) }
                            ?: if (isLoadingChapters) "..." else stringResource(R.string.no_data),
                        response.loadData?.peopleVoted?.let {
                            stringResource(R.string.votes_format, it)
                        } ?: if (isLoadingChapters) "..." else stringResource(R.string.no_data),
                    )
                    TextInfo(
                        response.loadData?.chapters?.size?.toString()
                            ?: response.chapters?.takeIf { it > 0 }?.toString()
                            ?: if (isLoadingChapters) "..." else stringResource(R.string.no_data),
                        stringResource(R.string.chapters),
                    )
                }
            }

            if (state.loadingResponse && response.loadData == null) {
                item(key = "chapters_loading_banner") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = MaterialTheme.padding.medium, vertical = 4.dp)
                            .clip(OvalRowShape(18.dp))
                            .liquidGlass(shape = OvalRowShape(18.dp), borderAlpha = maxOf(LocalGlassStyle.current.borderAlpha, 0.14f))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Loading chapters from ${response.apiName}...",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            } else if (!state.loadingResponse && state.responseError == null && response.loadData?.chapters.isNullOrEmpty() && !response.isImported) {
                item(key = "chapters_empty_banner") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = MaterialTheme.padding.medium, vertical = 4.dp)
                            .clip(OvalRowShape(18.dp))
                            .liquidGlass(shape = OvalRowShape(18.dp), borderAlpha = maxOf(LocalGlassStyle.current.borderAlpha, 0.14f))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Chapters unavailable on ${response.apiName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = { onAction(Reload) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) { Text("Retry") }
                            TextButton(
                                onClick = { onAction(ResultPageAction.OpenMigrate) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) { Text("Migrate") }
                        }
                    }
                }
            }

            item(key = "spacer") {
                Box(
                    modifier = Modifier
                        .height(1.dp)
                        .padding(horizontal = MaterialTheme.padding.medium)
                        .fillMaxWidth()
                        .background(color = MaterialTheme.colorScheme.outlineVariant)
                )
            }

            if (!response.synopsis.isNullOrBlank()) {
                item(key = "synopsis") {
                    val glassStyle = LocalGlassStyle.current
                    val synopsisShape = OvalRowShape(22.dp)
                    val synopsisInteraction = remember { MutableInteractionSource() }
                    Spacer(modifier = Modifier.height(MaterialTheme.padding.small))
                    Column(
                        modifier = Modifier
                            .padding(horizontal = MaterialTheme.padding.medium)
                            .fillMaxWidth()
                            .glassPressScale(synopsisInteraction, pressedScale = 0.99f)
                            .clip(synopsisShape)
                            .liquidGlass(
                                shape = synopsisShape,
                                borderAlpha = maxOf(glassStyle.borderAlpha, 0.12f),
                            )
                            .clickable(
                                interactionSource = synopsisInteraction,
                                indication = ripple(),
                                onClick = { expanded.value = !expanded.value },
                            )
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "SYNOPSIS",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.2.sp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = if (expanded.value) "Tap to collapse" else "Tap to expand",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = response.synopsis.html(),
                            color = MaterialTheme.colorScheme.onBackground,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = if (expanded.value) Int.MAX_VALUE else 8,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.height(MaterialTheme.padding.small))
                }
            }

            item(key = "tags") {
                val tags = (response.tags ?: persistentListOf()).addingAll(
                    response.genre ?: persistentListOf()
                )
                if (tags.isNotEmpty() || !response.contentWarnings.isNullOrEmpty()) {
                    Tags(tags, response.contentWarnings ?: persistentListOf()) { name ->
                        val api = state.api ?: return@Tags
                        val tagIndex = api.tags.indexOfFirst { tag -> tag.first == name }
                        if (tagIndex == -1) return@Tags
                        activity?.navigate(
                            R.id.global_to_navigation_mainpage,
                            MainPageFragment.newInstance(
                                apiName = api.name,
                                tag = tagIndex
                            )
                        )
                    }
                }
            }

            item(key = "downloads") {
                if (response.downloadState != null && response.loadData != null) {
                    DownloadButtons(
                        response = response,
                        downloadState = response.downloadState,
                        loadData = response.loadData,
                        onAction = onAction
                    )
                }
            }
        }
    }


    /*
     */

    enum class LocalDownloadSelection {
        PartialDownload,
        Pause,
        Stop,
        Resume,
        Delete,
        Download,

    }

    @Composable
    @ReadOnlyComposable
    fun getDownloadOptions(
        downloadState: ImmutableDownloadState,
        loadData: ImmutableLoadData
    ): PersistentMap<LocalDownloadSelection, String> {
        val entries = mutableMapOf<LocalDownloadSelection, String>()

        val chapters = loadData.chapters
        if (!chapters.isNullOrEmpty()) {
            when (downloadState.downloadStatus) {
                BookDownloadStatus.Paused -> {
                    entries += LocalDownloadSelection.Resume to stringResource(R.string.resume)
                    entries += LocalDownloadSelection.Stop to stringResource(R.string.stop)
                }

                BookDownloadStatus.Stopped, BookDownloadStatus.Failed -> {
                    entries += LocalDownloadSelection.Download to stringResource(R.string.re_downloaded)
                }

                BookDownloadStatus.Pending, BookDownloadStatus.Downloading -> {
                    entries += LocalDownloadSelection.Stop to stringResource(R.string.stop)
                    entries += LocalDownloadSelection.Pause to stringResource(R.string.pause)
                }

                BookDownloadStatus.Idle, BookDownloadStatus.Done -> {
                    if (downloadState.totalDownloadedAfterOffset < loadData.chapters.size) {
                        entries += LocalDownloadSelection.Download to stringResource(R.string.download)
                    }
                }
            }

            when (downloadState.downloadStatus) {
                BookDownloadStatus.Idle, BookDownloadStatus.Done, BookDownloadStatus.Stopped, BookDownloadStatus.Failed -> {
                    if (downloadState.downloadOffset != 0 || downloadState.totalDownloadedAfterOffset < loadData.chapters.size) {
                        entries += LocalDownloadSelection.PartialDownload to stringResource(R.string.download_from_chapter)
                    }
                }

                else -> {}
            }


            if (!downloadState.downloadedChapters.isEmpty) {
                entries += LocalDownloadSelection.Delete to stringResource(R.string.delete)
            }
        } else if (downloadState.totalBytes > 0 || downloadState.downloadedBytes > 0 || !loadData.downloadLinks.isNullOrEmpty() || !loadData.downloadExtractLinks.isNullOrEmpty()) {
            when (downloadState.downloadStatus) {
                BookDownloadStatus.Paused -> {
                    entries += LocalDownloadSelection.Stop to stringResource(R.string.stop)
                    entries += LocalDownloadSelection.Resume to stringResource(R.string.resume)
                }

                BookDownloadStatus.Failed, BookDownloadStatus.Stopped -> {
                    entries += if (downloadState.downloadedBytes == 0L || downloadState.downloadedBytes < downloadState.totalBytes) {
                        LocalDownloadSelection.Download to stringResource(R.string.re_downloaded)
                    } else {
                        LocalDownloadSelection.Delete to stringResource(R.string.delete)
                    }
                }

                BookDownloadStatus.Pending, BookDownloadStatus.Downloading -> {
                    entries += LocalDownloadSelection.Stop to stringResource(R.string.stop)
                    entries += LocalDownloadSelection.Pause to stringResource(R.string.pause)
                }

                BookDownloadStatus.Idle, BookDownloadStatus.Done -> {
                    entries += if (downloadState.downloadedBytes == 0L || downloadState.downloadedBytes < downloadState.totalBytes) {
                        LocalDownloadSelection.Download to stringResource(R.string.download)
                    } else {
                        LocalDownloadSelection.Delete to stringResource(R.string.delete)
                    }
                }
            }
        }
        return entries.toPersistentMap()
    }

    @Composable
    fun DownloadFromChapter(
        response: ImmutableSearchResponse,
        downloadState: ImmutableDownloadState,
        loadData: ImmutableLoadData,
        onAction: (ResultPageAction) -> Unit,
        onDismissRequest: () -> Unit,
    ) {
        if (loadData.chapters.isNullOrEmpty()) {
            return
        }

        var localOffset by remember { mutableIntStateOf(downloadState.downloadOffset) }
        val glassStyle = LocalGlassStyle.current
        val dialogShape = GlassCardShape()
        EnableDialogWindowBlur()
        AlertDialog(
            containerColor = crystalDialogContainerColor(),
            shape = dialogShape,
            modifier = Modifier.liquidGlass(
                shape = dialogShape,
                borderAlpha = (glassStyle.borderAlpha * 1.15f).coerceAtLeast(0.16f),
                accentGlow = true,
            ),
            onDismissRequest = onDismissRequest,
            title = {
                Text(
                    text = stringResource(R.string.download_from_chapter),
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                var text by remember {
                    mutableStateOf("")
                }
                var dropdown by remember { mutableStateOf(persistentListOf<ImmutableChapterData>()) }

                Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small)) {
                    Text(text = "$localOffset ${stringResource(R.string.start_chapter)}")

                    BlackTextField(
                        value = text,
                        onValueChange = { newValue ->
                            text = newValue
                        },
                        placeHolder = stringResource(R.string.chapter),
                        keyboardOptions = KeyboardOptions.Default,
                        singleLine = true,
                        keyboardActions = KeyboardActions(onDone = {
                            dropdown =
                                loadData.chapters.map {
                                    it to maxOf(
                                        FuzzySearch.partialRatio(
                                            text,
                                            it.name
                                        ), FuzzySearch.partialRatio(
                                            text,
                                            (it.index + 1).toString()
                                        )
                                    )
                                }.sortedBy { -it.second }.map { it.first }.take(5)
                                    .toPersistentList()
                        })
                    )
                    /*dropdown.forEach { chapter ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    role = Role.Button,
                                    onClick = {
                                        text = chapter.name
                                    },
                                    onClickLabel = stringResource(R.string.start_chapter),
                                )
                        ) {
                            Text(
                                text = chapter.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val previewDate = chapter.dateOfRelease?.trim()?.takeIf {
                                it.isNotEmpty() && !it.equals("null", ignoreCase = true) && !it.equals("undefined", ignoreCase = true)
                            }
                            if (previewDate != null) {
                                Text(
                                    text = previewDate,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LocalContentColor.current.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }*/


                    Slider(
                        value = localOffset,
                        onValueChange = {
                            text = loadData.chapters[it].name
                            localOffset = it
                        },
                        colors = SliderDefaults.colors().copy(
                            activeTickColor = Color.Transparent,
                            inactiveTickColor = Color.Transparent,
                            disabledActiveTickColor = Color.Transparent,
                            disabledInactiveTickColor = Color.Transparent
                        ),
                        valueRange = loadData.chapters.indices,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                CrystalDropdownMenu(
                    expanded = dropdown.isNotEmpty(),
                    onDismissRequest = { dropdown = persistentListOf() },
                ) {
                    dropdown.forEach { item ->
                        DropdownMenuItem(text = {
                            Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.extraSmall)) {
                                Text(text = item.name, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = stringResource(
                                        R.string.chapter_format,
                                        (item.index + 1).toString()
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LocalContentColor.current.copy(alpha = 0.7f)
                                )
                            }
                        }, onClick = {
                            localOffset = item.index
                            text = item.name
                            dropdown = persistentListOf()
                        })
                    }
                }
            },
            confirmButton = {
                WhiteButton(text = stringResource(R.string.download), onClick = {
                    onAction(
                        ResultPageAction.DownloadOffset(
                            response = response,
                            offset = localOffset
                        )
                    )
                    onDismissRequest()
                })
            },
            dismissButton = {
                BlackButton(text = stringResource(R.string.cancel), onClick = onDismissRequest)
            }
        )
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    fun DownloadButtons(
        response: ImmutableSearchResponse,
        downloadState: ImmutableDownloadState,
        loadData: ImmutableLoadData,
        onAction: (ResultPageAction) -> Unit
    ) {
        var partialDownload by remember { mutableStateOf(false) }
        if (partialDownload) {
            DownloadFromChapter(
                response = response,
                downloadState = downloadState,
                loadData = loadData,
                onAction = onAction,
                onDismissRequest = {
                    partialDownload = false
                })
        }

        val onConfirm = { entry: LocalDownloadSelection ->
            when (entry) {
                LocalDownloadSelection.PartialDownload -> {
                    partialDownload = true
                }

                LocalDownloadSelection.Pause, LocalDownloadSelection.Stop,
                LocalDownloadSelection.Resume, LocalDownloadSelection.Delete,
                LocalDownloadSelection.Download -> onAction(
                    ResultAction(
                        SearchResponseAction(
                            response = response,
                            operation = when (entry) {
                                LocalDownloadSelection.Pause -> SearchResponseOperation.Pause
                                LocalDownloadSelection.Stop -> SearchResponseOperation.Stop
                                LocalDownloadSelection.Resume -> SearchResponseOperation.Resume
                                LocalDownloadSelection.Delete -> SearchResponseOperation.AskDelete
                                LocalDownloadSelection.Download -> SearchResponseOperation.Download
                            }
                        )
                    )
                )
            }
        }

        var downloadPopupEnabled by remember { mutableStateOf(false) }
        val options = getDownloadOptions(downloadState = downloadState, loadData = loadData)

        Row(Modifier.padding(horizontal = MaterialTheme.padding.medium)) {
            IconTextButton(
                modifier = Modifier
                    .weight(1.0f),
                onClick = {
                    onAction(
                        ResultAction(
                            SearchResponseAction(
                                response, SearchResponseOperation.Read
                            )
                        )
                    )
                },
                loading = response.generating,
                icon = painterResource(R.drawable.book_2_24px),
                text = stringResource(R.string.read_epub),
                isWhite = true,
                enabled = (downloadState.totalDownloadedAfterOffset > downloadState.downloadOffset) || (downloadState.downloadStatus == BookDownloadStatus.Done && downloadState.totalBytes > 0)
            )

            Spacer(Modifier.width(MaterialTheme.padding.small))

            // Overwrite nothing to done when we are finished
            val action =
                DownloadStateAction(
                    if (downloadState.downloadedChapters.length() >= (response.chapters
                            ?: 1) && downloadState.downloadStatus == BookDownloadStatus.Idle
                    ) BookDownloadStatus.Done else downloadState.downloadStatus
                )

            IconTextButton(
                modifier = Modifier.weight(1.0f),
                onClick = {
                    if (options.size == 1) {
                        onConfirm(options.keys.first())
                    } else {
                        downloadPopupEnabled = true
                    }
                    /*onAction(
                        ResultAction(
                            SearchResponseAction(
                                response, action.operation
                            )
                        )
                    )*/
                },
                content = {
                    CrystalDropdownMenu(
                        expanded = downloadPopupEnabled,
                        onDismissRequest = { downloadPopupEnabled = false }
                    ) {
                        options.entries.forEach { (key, value) ->
                            DropdownMenuItem(
                                text = { Text(value) },
                                onClick = {
                                    downloadPopupEnabled = false
                                    onConfirm(key)
                                }
                            )
                        }
                    }
                },
                loading = downloadState.downloadStatus == BookDownloadStatus.Pending,
                icon = action.iconBig?.let { icon -> painterResource(icon) },
                text = stringResource(action.operationName),
                isWhite = false,
                enabled = options.isNotEmpty()
            )


            /*TextButton(
                colors = whiteButtonColors,
                modifier = Modifier
                    .padding(2.dp)
                    .weight(1.0f),
                onClick = {
                    action(
                        ResultPageAction.ResultAction(
                            SearchResponseAction(
                                response, SearchResponseOperation.Read
                            )
                        )
                    )
                }) {
                Text(stringResource(R.string.read_epub))
            }*/
        }

        if (loadData.chapters != null) {
            IconTextButton(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MaterialTheme.padding.medium),
                onClick = {
                    onAction(
                        ResultAction(
                            SearchResponseAction(
                                response, SearchResponseOperation.Stream
                            )
                        )
                    )
                },
                icon = painterResource(R.drawable.play_arrow_24px),
                text = stringResource(R.string.stream_read),
                isWhite = true,
                enabled = loadData.chapters.isNotEmpty()
            )
        }

        val animatedProgress: Float by animateFloatAsState(
            response.downloadPercentage ?: 0.0f,
            label = "alpha",
            animationSpec = tween(durationMillis = 1000),
        )

        val animatedWavy: Float by animateFloatAsState(
            if (downloadState.downloadStatus != BookDownloadStatus.Pending) {
                0f
            } else {
                1f
            },
            label = "alpha",
            animationSpec = tween(durationMillis = 500),
        )
        val text = if (downloadState.totalBytes > 0) {
            val context = LocalContext.current
            "${
                formatFileSize(
                    context,
                    downloadState.downloadedBytes
                )
            } / ${formatFileSize(context, downloadState.totalBytes)}"
        } else if (downloadState.chapterProgress != null) {
            "${downloadState.chapterProgress.progress}/${downloadState.chapterProgress.total}"
        } else if (loadData.chapters != null) {
            "${downloadState.totalDownloadedAfterOffset}/${loadData.chapters.size}"
        } else {
            null
        }

        LinearWavyProgressIndicator(
            progress = { animatedProgress },
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = MaterialTheme.padding.medium,
                    vertical = MaterialTheme.padding.small
                ),
            amplitude = { animatedWavy },
            color = MaterialTheme.colorScheme.onBackground
        )
        if (text != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = MaterialTheme.padding.medium,
                        vertical = MaterialTheme.padding.small
                    ),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "$text ${stringResource(R.string.downloaded)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                downloadState.estimateDownloadTimeFormat?.let { eta ->
                    Text(
                        text = eta,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        Spacer(Modifier.height(60.dp))
    }

    @Composable
    fun IconTextButton(
        modifier: Modifier = Modifier,
        onClick: () -> Unit,
        loading: Boolean = false,
        icon: Painter?,
        text: String,
        isWhite: Boolean,
        enabled: Boolean = true,
        content: (@Composable () -> Unit)? = null
    ) {
        TextButton(
            shape = RoundedShape(),
            colors = if (isWhite) Colors.whiteButton else Colors.blackButton,
            modifier = modifier,
            onClick = onClick,
            enabled = enabled
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                content?.invoke()
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .size(24.dp),
                        color = if (isWhite) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onBackground,
                        strokeWidth = 3.0.dp
                    )
                } else {
                    if (icon != null) {
                        Icon(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(24.dp),
                            contentDescription = null,
                            painter = icon
                        )
                    }
                    Text(text = text)
                }
            }
        }
    }

    @Composable
    fun IconTextButton2(
        modifier: Modifier = Modifier,
        onClick: () -> Unit,
        icon: Painter,
        text: String,
        loading: Boolean = false,
    ) {
        val pillShape = PillShape()
        val interactionSource = remember { MutableInteractionSource() }
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp)
                .glassPressScale(interactionSource, pressedScale = 0.975f)
                .liquidGlass(
                    shape = pillShape,
                    borderAlpha = maxOf(LocalGlassStyle.current.borderAlpha, 0.14f),
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onClick = onClick,
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.5.dp
                    )
                } else {
                    Icon(
                        painter = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                painter = painterResource(R.drawable.ic_baseline_arrow_forward_24),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.size(16.dp),
            )
        }

        /*TextButton(
            shape = RoundedShape(),
            colors = if (isWhite) Colors.whiteButton else Colors.blackButton,
            modifier = modifier,
            onClick = onClick
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .size(24.dp),
                        color = MaterialTheme.colorScheme.onBackground,
                        strokeWidth = 3.0.dp
                    )
                } else {
                    Icon(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .size(24.dp),
                        contentDescription = null,
                        painter = icon
                    )
                    Text(text = text)
                }
            }
        }*/
    }

    @Composable
    fun LazyItemScope.Tags(
        tags: ImmutableList<String>,
        contentWarnings: ImmutableList<String>,
        onTagClicked: (String) -> Unit
    ) {
        val configuration = LocalConfiguration.current
        val orientation = configuration.orientation
        val minimumReveal = 4
        val defaultMaxTags = maxOf(
            0, when (orientation) {
                Configuration.ORIENTATION_LANDSCAPE -> 25
                else -> 7
            } - contentWarnings.size
        )

        /** We have a slight overflow to prevent the reaveal button from just showing 1 item */
        val maxTags = if (defaultMaxTags + minimumReveal >= tags.size) {
            tags.size
        } else {
            defaultMaxTags
        }

        var expandedTags by rememberSaveable { mutableStateOf(false) }
        val glassStyle = LocalGlassStyle.current
        FlowRow(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = MaterialTheme.padding.medium)
                .animateItem(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            contentWarnings.forEach { tag ->
                Text(
                    text = tag,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f))
                        .border(0.75.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.34f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            if (expandedTags) {
                tags
            } else {
                tags.subList(0, minOf(tags.size, maxTags))
            }.forEach { tag ->
                Text(
                    text = tag,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .clip(CircleShape)
                        .liquidGlass(
                            shape = CircleShape,
                            containerAlpha = (glassStyle.containerAlpha * 0.72f).coerceAtLeast(0.26f),
                            borderAlpha = maxOf(glassStyle.borderAlpha, 0.12f),
                        )
                        .clickable { onTagClicked(tag) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        if (tags.size > maxTags) {
            val expandInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MaterialTheme.padding.medium, vertical = 6.dp)
                    .animateItem(),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .glassPressScale(expandInteraction, pressedScale = 0.94f)
                        .clip(CircleShape)
                        .liquidGlass(
                            shape = CircleShape,
                            containerAlpha = (glassStyle.containerAlpha * 0.78f).coerceAtLeast(0.32f),
                            borderAlpha = maxOf(glassStyle.borderAlpha, 0.14f),
                        )
                        .clickable(
                            interactionSource = expandInteraction,
                            indication = ripple(),
                            role = Role.Button,
                            onClick = { expandedTags = !expandedTags },
                        )
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = if (expandedTags) "Show fewer" else "Show all ${tags.size} tags",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                    )
                    Icon(
                        painter = if (expandedTags) {
                            painterResource(R.drawable.keyboard_arrow_up)
                        } else {
                            painterResource(R.drawable.keyboard_arrow_down)
                        },
                        contentDescription = stringResource(R.string.tags),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }

    @Composable
    fun RelatedPage(
        nestedScrollConnection: NestedScrollConnection,
        related: ImmutableList<ImmutableSearchResponse>,
        onAction: (ResultPageAction) -> Unit,
        innerListState: LazyGridState
    ) {
        SearchList(
            lazyGridState = innerListState,
            isRow = false,
            items = related,
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(nestedScrollConnection)
                .background(MaterialTheme.colorScheme.background),
            searchAction = { value: SearchResponseAction ->
                onAction(ResultAction(value))
            })
    }


    @Composable
    fun RowScope.TextInfo(
        text: String, subText: String
    ) {
        Column(
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .weight(1.0f)
                .fillMaxHeight()
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subText,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(MaterialTheme.padding.extraSmall),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    @Composable
    fun RowScope.TextIcon(
        text: String,
        icon: Int,
        tint: Color = LocalContentColor.current,
        onClick: () -> Unit
    ) {
        val interactionSource = remember { MutableInteractionSource() }
        val isAccent = tint == MaterialTheme.colorScheme.primary
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .weight(1.0f)
                .fillMaxHeight()
                .glassPressScale(interactionSource, pressedScale = 0.90f)
                .clip(PillShape())
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onClick = onClick,
                )
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        if (isAccent) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                        else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.06f)
                    )
                    .border(
                        width = 0.8.dp,
                        color = if (isAccent) MaterialTheme.colorScheme.primary.copy(alpha = 0.40f)
                        else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.10f),
                        shape = CircleShape,
                    ),
            ) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = text,
                    tint = tint,
                    modifier = Modifier.size(19.dp),
                )
            }
            Text(
                text = text,
                color = tint,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (isAccent) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }

    @Composable
    fun LoadingScreen(modifier: Modifier) {
        Column(
            modifier = modifier.padding(MaterialTheme.padding.medium),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium)
            ) {
                LoadingPoster()
                Column(
                    verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium)
                ) {
                    LoadingLine()
                    LoadingLine(0.7f)
                }
            }
            LoadingLine()
            Row(horizontalArrangement = Arrangement.SpaceEvenly) {
                Spacer(Modifier.weight(0.3f))
                LoadingWeight()
                Spacer(Modifier.weight(0.3f))
                LoadingWeight()
                Spacer(Modifier.weight(0.3f))
            }
            Spacer(Modifier.height(20.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium)
            ) {
                LoadingWidth(100.dp)
                LoadingWidth(100.dp)
            }
            Spacer(Modifier.height(20.dp))
            LoadingLine()
            LoadingLine()
            LoadingLine(0.4f)
            Spacer(Modifier.height(20.dp))
            LoadingLine(0.3f)
            LoadingLine()
            LoadingLine()
            LoadingLine(0.4f)
            Spacer(Modifier.height(20.dp))
            LoadingLine()
            Row(
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium)
            ) {
                LoadingButton()
                LoadingButton()
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(35.dp)
                    .loading()
            )
        }
    }
}

/*
@PreviewLightDark
@Composable
fun LoadingPreview() {
    CloudStreamPreviewTheme {
        Surface {
            ResultScreen.ResultScreen(
                state = ResultState(
                    loadingResponse = false,
                    responseError = null,//Throwable("hello world"),
                    response = ImmutableSearchResponse.preview(),
                    api = APIRepository(RoyalRoadProvider())
                )
            ) { }
        }
    }
}*/

@PreviewLightDark
@Composable
fun ReviewPreview() {
    CloudStreamPreviewTheme {
        Surface {
            Column {
                ResultScreen.ReviewItem(
                    review = ImmutableReview(
                        content = "hello world",
                        title = "title",
                        username = "username",
                        date = "today",
                        avatarUrl = "https://www.royalroad.com/dist/img/anon.jpg",
                        avatarHeaders = persistentMapOf(),
                        rating = 1337,
                        ratings = persistentListOf()
                    ),
                    modifier = Modifier,
                    onAction = {}
                )
                ResultScreen.ReviewLoadingItem(Modifier)
            }

        }
    }
}

/*
@PreviewLightDark
@Composable
fun ReviewPreview() {
    CloudStreamPreviewTheme {
        Surface {
            ResultScreen.ReviewItem(
                review = ImmutableReview(
                    content = "hello world",
                    title = "title",
                    username = "username",
                    date = "today",
                    avatarUrl = "https://www.royalroad.com/dist/img/anon.jpg",
                    avatarHeaders = persistentMapOf(),
                    rating = 1337,
                    ratings = persistentListOf()
                ),
                modifier = Modifier.fillMaxSize(),
                onAction = {}
            )
        }
    }
}*/

/*
@PreviewLightDark
@Composable
fun ChapterPreview() {
    CloudStreamPreviewTheme {
        Surface {
            ResultScreen.ChapterItem(
                response = ImmutableSearchResponse.preview(),
                modifier = Modifier,
                onAction = {},
                selection = BitSet(),
                chapter = ImmutableChapterData(
                    name = "hello world",
                    url = "",
                    dateOfRelease = "date",
                    views = 123,
                    index = 2
                ),
                sortingMethodType = ChapterSortingMethodType.Default
            )
        }
    }
}*/