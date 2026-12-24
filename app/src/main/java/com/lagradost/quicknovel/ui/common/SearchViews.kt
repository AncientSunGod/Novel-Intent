package com.lagradost.quicknovel.ui.common

import android.text.format.Formatter.formatFileSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalGridApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import coil3.compose.AsyncImage
import com.lagradost.cloudstream4.compose.GlassCardShape
import com.lagradost.cloudstream4.compose.PillShape
import com.lagradost.cloudstream4.compose.PosterShape
import com.lagradost.cloudstream4.compose.RoundedShape
import com.lagradost.cloudstream4.compose.circle
import com.lagradost.cloudstream4.compose.glassPressScale
import com.lagradost.cloudstream4.compose.liquidGlass
import com.lagradost.cloudstream4.compose.rounded
import com.lagradost.cloudstream4.theme.CloudStreamPreviewTheme
import com.lagradost.quicknovel.downloader.BookDownloadStatus
import com.lagradost.quicknovel.R
import com.lagradost.quicknovel.SlopStatus
import com.lagradost.quicknovel.compose.animatedOutline
import com.lagradost.quicknovel.compose.isLandscape
import com.mihon.material.padding
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun SearchList(
    isRow: Boolean,
    lazyGridState: LazyGridState = rememberLazyGridState(),
    modifier: Modifier,
    state: ImmutableSearchList,
    searchAction: (SearchResponseAction) -> Unit,
    footer: @Composable (() -> Unit)? = null,
    header: @Composable (() -> Unit)? = null,
    compactGrid: Boolean = false,
    selectionMode: Boolean = false,
    selectedIds: Set<Int> = emptySet(),
    onToggleSelect: ((ImmutableSearchResponse) -> Unit)? = null,
    onLongPressSelect: ((ImmutableSearchResponse) -> Unit)? = null,
    bottomContentPadding: androidx.compose.ui.unit.Dp = 104.dp,
) {
    if (isRow) {
        SearchListRow(
            lazyState = lazyGridState,
            modifier = modifier,
            state = state,
            searchAction = searchAction,
            footer = footer,
            header = header,
            selectionMode = selectionMode,
            selectedIds = selectedIds,
            onToggleSelect = onToggleSelect,
            onLongPressSelect = onLongPressSelect,
            bottomContentPadding = bottomContentPadding,
        )
    } else {
        SearchResponseGrid(
            listState = lazyGridState,
            modifier = modifier,
            state = state,
            searchAction = searchAction,
            footer = footer,
            header = header,
            compactGrid = compactGrid,
            selectionMode = selectionMode,
            selectedIds = selectedIds,
            onToggleSelect = onToggleSelect,
            onLongPressSelect = onLongPressSelect,
            bottomContentPadding = bottomContentPadding,
        )
    }
}

@Composable
fun SearchList(
    isRow: Boolean,
    lazyGridState: LazyGridState = rememberLazyGridState(),
    modifier: Modifier,
    items: ImmutableList<ImmutableSearchResponse>,
    searchAction: (SearchResponseAction) -> Unit,
    bottomContentPadding: androidx.compose.ui.unit.Dp = 104.dp,
) {
    if (isRow) {
        SearchListRow(
            lazyState = lazyGridState,
            modifier = modifier,
            items = items,
            searchAction = searchAction,
            bottomContentPadding = bottomContentPadding,
        )
    } else {
        SearchResponseGrid(
            listState = lazyGridState,
            modifier = modifier,
            items = items,
            searchAction = searchAction,
            bottomContentPadding = bottomContentPadding,
        )
    }
}

@Composable
fun SearchListRow(
    lazyState: LazyGridState = rememberLazyGridState(),
    modifier: Modifier,
    items: ImmutableList<ImmutableSearchResponse>,
    searchAction: (SearchResponseAction) -> Unit,
    bottomContentPadding: androidx.compose.ui.unit.Dp = 104.dp,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(if (isLandscape) 2 else 1),
        state = lazyState,
        modifier = modifier,
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(
            items = items, key = { item ->
                item.randomUuid
            }) { item ->
            SearchResponseRow(
                response = item, action = searchAction, modifier = Modifier.animateItem()
            )
        }
    }
}

@Composable
fun SearchListRow(
    lazyState: LazyGridState = rememberLazyGridState(),
    modifier: Modifier,
    state: ImmutableSearchList,
    searchAction: (SearchResponseAction) -> Unit,
    footer: @Composable (() -> Unit)? = null,
    header: @Composable (() -> Unit)? = null,
    selectionMode: Boolean = false,
    selectedIds: Set<Int> = emptySet(),
    onToggleSelect: ((ImmutableSearchResponse) -> Unit)? = null,
    onLongPressSelect: ((ImmutableSearchResponse) -> Unit)? = null,
    bottomContentPadding: androidx.compose.ui.unit.Dp = 104.dp,
) {
    val perfMode = com.lagradost.cloudstream4.compose.LocalGlassStyle.current.performanceMode
    LazyVerticalGrid(
        columns = GridCells.Fixed(if (isLandscape) 2 else 1),
        state = lazyState,
        modifier = modifier,
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (header != null) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                header()
            }
        }
        items(
            state.sorted, key = { id -> id }) { id ->
            val item = state.data[id] ?: return@items
            SearchResponseRow(
                response = item,
                action = searchAction,
                modifier = if (perfMode) Modifier else Modifier.animateItem(),
                selectionMode = selectionMode,
                isSelected = item.id != null && item.id in selectedIds,
                onToggleSelect = onToggleSelect,
                onLongPressSelect = onLongPressSelect,
            )
        }
        if (footer != null) {
            item(key = "footer") {
                footer()
            }
        }
    }
}

@Composable
fun SearchResponseRow(
    response: ImmutableSearchResponse,
    action: (SearchResponseAction) -> Unit,
    modifier: Modifier = Modifier,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: ((ImmutableSearchResponse) -> Unit)? = null,
    onLongPressSelect: ((ImmutableSearchResponse) -> Unit)? = null,
) {
    val imageRequest = response.imageRequest()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val glassStyle = com.lagradost.cloudstream4.compose.LocalGlassStyle.current

    val rowShape = PillShape()
    val rowInteractionSource = remember { MutableInteractionSource() }
    val coverShape = CircleShape

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (glassStyle.compactDensity) 86.dp else 96.dp)
            .glassPressScale(rowInteractionSource, pressedScale = 0.976f)
            .liquidGlass(
                shape = rowShape,
                borderAlpha = maxOf(glassStyle.borderAlpha, 0.16f),
            )
            .combinedClickable(
                interactionSource = rowInteractionSource,
                indication = ripple(),
                onClick = {
                    if (selectionMode && onToggleSelect != null) {
                        onToggleSelect(response)
                    } else {
                        action(
                            SearchResponseAction(
                                response, if (response.downloadState != null) {
                                    SearchResponseOperation.Read
                                } else {
                                    SearchResponseOperation.Open
                                }
                            )
                        )
                    }
                },
                onLongClick = {
                    if (glassStyle.tactileResponse) {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    }
                    if (onLongPressSelect != null) {
                        onLongPressSelect(response)
                    } else {
                        action(SearchResponseAction(response, SearchResponseOperation.Metadata))
                    }
                },
            ).let { baseMod ->
                when {
                    isSelected -> baseMod.border(
                        width = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = rowShape
                    )
                    !response.generating
                        && response.downloadState != null
                        && response.downloadState.downloadedChapters.length() > (response.chapters ?: 1)
                        && (response.downloadState.downloadStatus == BookDownloadStatus.Idle || response.downloadState.downloadStatus == BookDownloadStatus.Done) -> {
                        baseMod.border(
                            width = 1.5.dp,
                            color = MaterialTheme.colorScheme.primary,
                            shape = rowShape
                        )
                    }
                    else -> {
                        baseMod.downloadOutline(
                            downloadState = if (response.generating) BookDownloadStatus.Downloading else response.downloadState?.downloadStatus,
                            shape = rowShape
                        )
                    }
                }
            }
            .padding(start = 10.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
    ) {
        Box(
            contentAlignment = Alignment.TopStart, modifier = Modifier
                .width(if (glassStyle.compactDensity) 50.dp else 56.dp)
                .height(if (glassStyle.compactDensity) 68.dp else 76.dp)
                .clip(coverShape)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.14f),
                    shape = coverShape,
                )
                .combinedClickable(
                    onClick = {
                        action(SearchResponseAction(response, SearchResponseOperation.Open))
                    },
                    onLongClick = {
                        action(SearchResponseAction(response, SearchResponseOperation.Metadata))
                    })
        ) {
            AsyncImage(
                contentScale = ContentScale.Crop,
                model = imageRequest,
                contentDescription = response.name,
                modifier = Modifier.fillMaxSize()
            )
            when (response.slopStatus) {
                SlopStatus.AiAssisted, SlopStatus.AiGenerated -> {
                    Text(
                        text = "AI",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.background,
                        modifier = Modifier
                            .padding(MaterialTheme.padding.extraSmall)
                            .rounded()
                            .background(color = MaterialTheme.colorScheme.onBackground)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }

                else -> {

                }
            }
            if (selectionMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .size(22.dp)
                        .circle()
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else Color.Black.copy(alpha = 0.62f)
                        )
                        .border(
                            width = 1.5.dp,
                            color = Color.White,
                            shape = androidx.compose.foundation.shape.CircleShape
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Icon(
                            painter = painterResource(R.drawable.ic_baseline_check_24),
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }

        val copyContext = LocalContext.current
        Column(
            modifier = Modifier
                .wrapContentHeight()
                .align(Alignment.CenterVertically)
                .padding(horizontal = 12.dp)
                .weight(1.0f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                response.name,
                maxLines = 2,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.bodyMedium,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )

            val chaptersEnding = stringResource(
                if (response.chapters == 1) {
                    R.string.chapter
                } else {
                    R.string.chapters
                }
            )

            val text = if (response.downloadState != null) {
                val downloadState = response.downloadState

                if (downloadState.chapterProgress != null) {
                    "${downloadState.chapterProgress.progress}/${downloadState.chapterProgress.total} $chaptersEnding"
                } else if (downloadState.downloadedBytes != downloadState.totalBytes) {
                    val prefixText = "${
                        formatFileSize(
                            LocalContext.current,
                            downloadState.downloadedBytes
                        )
                    } / ${formatFileSize(LocalContext.current, downloadState.totalBytes)}"
                    "$prefixText $chaptersEnding"
                } else if (!response.isImported) {
                    val downloaded = downloadState.totalDownloadedAfterOffset
                    val chapters = response.chapters
                    if (chapters != null) {
                        if (downloaded != chapters) {
                            "$downloaded/$chapters $chaptersEnding"
                        } else {
                            "$chapters $chaptersEnding"
                        }
                    } else {
                        null
                    }
                } else {
                    null
                }
            } else if (response.chapters != null) {
                "${response.lastChaptersRead}/${response.chapters} $chaptersEnding"
            } else {
                response.latestChapterName
            }

            if (text != null) {
                Text(
                    text = text,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            response.downloadState?.estimateDownloadTimeFormat?.let { text ->
                Text(
                    text = text,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            val rowProgress = remember(response.downloadPercentage, response.chapters, response.lastChaptersRead, response.id, response.downloadState) {
                val raw = when {
                    response.downloadState != null -> response.downloadPercentage
                    response.id != null && (response.chapters ?: 0) > 0 && response.lastChaptersRead > 0 ->
                        response.lastChaptersRead.toFloat() / response.chapters!!.toFloat()
                    else -> null
                }
                raw?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
            }
            if (rowProgress != null && rowProgress > 0f) {
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(rowProgress)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }

        Spacer(
            Modifier
                .width(5.dp)
                .weight(0.01f)
        )

        if (response.downloadState != null && response.epubSize != null) {
            val afterOffset = response.downloadState.totalDownloadedAfterOffset
            val added = afterOffset - response.epubSize
            if (added > 0) {
                Box(
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(vertical = 3.dp, horizontal = 9.dp)
                ) {
                    Text(
                        text = "+$added",
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // Clean circular glass action cluster on the trailing curve of the oval row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconButton(
                onClick = {
                    com.lagradost.quicknovel.util.UIHelper.copyNovelTitle(
                        copyContext,
                        response.name,
                    )
                },
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.06f)),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_baseline_content_copy_24),
                    contentDescription = stringResource(R.string.copy_novel_name),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }

            if (response.downloadState != null) {
                RefreshButton(response, action)
            } else {
                if (response.id != null) {
                    IconButton(
                        onClick = {
                            action(
                                SearchResponseAction(
                                    response, SearchResponseOperation.AskDelete
                                )
                            )
                        },
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.06f)),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.delete_24px),
                            contentDescription = stringResource(R.string.remove_history),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                IconButton(
                    onClick = {
                        action(SearchResponseAction(response, SearchResponseOperation.Stream))
                    },
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.34f),
                            shape = CircleShape,
                        ),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.play_arrow_24px),
                        contentDescription = stringResource(R.string.stream_read),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun RefreshButton(
    response: ImmutableSearchResponse,
    action: (SearchResponseAction) -> Unit,
) {
    require(response.downloadState != null)
    if (response.isImported) {
        return
    }

    /*if (response.downloadState.downloadStatus == BookDownloadStatus.Pending) {
        Spacer(Modifier.width(54.dp))
        return
    }*/

    val action = response.downloadState.action

    IconButton(
        onClick = {
            action(
                SearchResponseAction(
                    response, action.operation
                )
            )
        },
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.30f),
                shape = CircleShape,
            ),
    ) {
        action.icon?.let { icon ->
            Icon(
                painter = painterResource(icon),
                contentDescription = stringResource(R.string.download),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}


@Composable
fun Modifier.downloadOutline(
    downloadState: BookDownloadStatus?,
    shape: Shape = RoundedShape()
): Modifier {
    if (downloadState == null || downloadState == BookDownloadStatus.Idle) {
        return this
    }
    if (downloadState == BookDownloadStatus.Paused) {
        return border(
            width = 1.5.dp,
            color = MaterialTheme.colorScheme.onBackground,
            shape = shape
        )
    }
    if (downloadState == BookDownloadStatus.Failed) {
        return border(
            width = 1.5.dp,
            color = Color.Red,
            shape = shape
        )
    }

    val perfMode = com.lagradost.cloudstream4.compose.LocalGlassStyle.current.performanceMode
    if (perfMode) {
        return when (downloadState) {
            BookDownloadStatus.Downloading, BookDownloadStatus.Pending -> border(
                width = 1.5.dp,
                color = MaterialTheme.colorScheme.primary,
                shape = shape
            )
            else -> this
        }
    }

    var targetAlpha by remember { mutableFloatStateOf(0f) }
    val alpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 700),
        label = "BorderWidthAnimation"
    )

    return when (downloadState) {
        BookDownloadStatus.Downloading, BookDownloadStatus.Pending -> {
            LaunchedEffect(downloadState) {
                targetAlpha = 1f
            }
            animatedOutline(
                defaultPalette = listOf(
                    Color.Transparent,
                    MaterialTheme.colorScheme.primary.copy(alpha = alpha),
                    Color.Transparent,
                    MaterialTheme.colorScheme.primary.copy(alpha = alpha),
                )
            )
        }

        BookDownloadStatus.Done -> {
            LaunchedEffect(downloadState) {
                delay(700.milliseconds)
                targetAlpha = 0f
            }
            if (alpha > 0f) {
                border(
                    width = 1.5.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = alpha),
                    shape = shape
                )
            } else {
                this
            }
        }

        else -> this
    }
}

@Composable
fun SearchResponseItem(
    response: ImmutableSearchResponse,
    action: (SearchResponseAction) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: ((ImmutableSearchResponse) -> Unit)? = null,
    onLongPressSelect: ((ImmutableSearchResponse) -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val imageRequest = response.imageRequest()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val glassStyle = com.lagradost.cloudstream4.compose.LocalGlassStyle.current
    val auraEnabled = glassStyle.coverAuraGlow && !glassStyle.performanceMode
    val auraCacheKey = remember(response.id, response.url, response.posterUrl) {
        response.posterUrl ?: "${response.apiName}:${response.name}"
    }
    var auraColor by remember(auraCacheKey, auraEnabled) {
        mutableStateOf(
            if (auraEnabled) {
                com.lagradost.cloudstream4.compose.CoverAuraCache.get(auraCacheKey) ?: Color.Unspecified
            } else {
                Color.Unspecified
            }
        )
    }

    val auraModifier = if (auraEnabled && auraColor != Color.Unspecified) {
        Modifier.drawWithCache {
            val glowBrush = Brush.radialGradient(
                colors = listOf(auraColor.copy(alpha = 0.45f), Color.Transparent),
                center = androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height * 0.5f),
                radius = size.maxDimension * 0.65f,
            )
            onDrawBehind {
                drawRect(brush = glowBrush)
            }
        }
    } else {
        Modifier
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .then(auraModifier)
            .glassPressScale(interactionSource, pressedScale = 0.95f)
            .combinedClickable(interactionSource = interactionSource, indication = null, onClick = {
                if (selectionMode && onToggleSelect != null) {
                    onToggleSelect(response)
                } else {
                    action(
                        SearchResponseAction(
                            response, if (response.downloadState != null) {
                                SearchResponseOperation.Read
                            } else {
                                SearchResponseOperation.Open
                            }
                        )
                    )
                }
            }, onLongClick = {
                if (glassStyle.tactileResponse) {
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                }
                if (onLongPressSelect != null) {
                    onLongPressSelect(response)
                } else {
                    action(SearchResponseAction(response, SearchResponseOperation.Metadata))
                }
            })
            .clip(PosterShape())
    ) {
        val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
        val posterShape = PosterShape()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.68f)
                .clip(posterShape)
                .border(
                    width = if (isSelected) 2.5.dp else 1.dp,
                    brush = if (isSelected) {
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.28f),
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                Color.White.copy(alpha = 0.08f),
                            )
                        )
                    },
                    shape = posterShape,
                )
                // We do the funny and assign generating = downloading
                .downloadOutline(
                    downloadState = if (response.generating) BookDownloadStatus.Downloading else response.downloadState?.downloadStatus,
                    shape = posterShape,
                )
                .indication(interactionSource = interactionSource, indication = ripple()),
            contentAlignment = Alignment.BottomStart
        ) {
            val copyContext = LocalContext.current
            Box {
                AsyncImage(
                    contentScale = ContentScale.Crop,
                    model = imageRequest,
                    contentDescription = response.name,
                    onSuccess = { state ->
                        if (auraEnabled && auraColor == Color.Unspecified) {
                            val bmp = (state.result.image as? coil3.BitmapImage)?.bitmap
                            if (bmp != null) {
                                coroutineScope.launch {
                                    val resolved = com.lagradost.cloudstream4.compose.CoverAuraCache.extract(bmp, auraCacheKey)
                                    if (resolved != Color.Unspecified) {
                                        auraColor = resolved
                                    }
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                when (response.slopStatus) {
                    SlopStatus.AiAssisted, SlopStatus.AiGenerated -> {
                        Text(
                            text = "AI",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.background,
                            modifier = Modifier
                                .padding(MaterialTheme.padding.extraSmall)
                                .rounded()
                                .background(color = MaterialTheme.colorScheme.onBackground)
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }

                    else -> {

                    }
                }

                if (selectionMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(5.dp)
                            .size(26.dp)
                            .circle()
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primary
                                else Color.Black.copy(alpha = 0.58f)
                            )
                            .border(
                                width = 1.5.dp,
                                color = Color.White,
                                shape = androidx.compose.foundation.shape.CircleShape
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected) {
                            Icon(
                                painter = painterResource(R.drawable.ic_baseline_check_24),
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                } else if (!compact) {
                    IconButton(
                        onClick = {
                            com.lagradost.quicknovel.util.UIHelper.copyNovelTitle(
                                copyContext,
                                response.name,
                            )
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(5.dp)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.56f))
                            .border(
                                width = 0.8.dp,
                                color = Color.White.copy(alpha = 0.24f),
                                shape = CircleShape,
                            ),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_baseline_content_copy_24),
                            contentDescription = stringResource(R.string.copy_novel_name),
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            val gridProgress = remember(response.downloadPercentage, response.chapters, response.lastChaptersRead, response.id, response.downloadState) {
                val raw = when {
                    response.downloadState != null -> response.downloadPercentage
                    response.id != null && (response.chapters ?: 0) > 0 && response.lastChaptersRead > 0 ->
                        response.lastChaptersRead.toFloat() / response.chapters!!.toFloat()
                    else -> null
                }
                raw?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
            }

            // Soft bottom gradient scrim so badges and progress bars stay crisp over any cover art
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.38f)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.56f),
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (response.id != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val chapters = response.chapters
                        if (chapters != null && chapters > 1) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.58f))
                                    .border(
                                        width = 0.7.dp,
                                        color = Color.White.copy(alpha = 0.24f),
                                        shape = CircleShape,
                                    )
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "${response.lastChaptersRead}/${chapters}",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }

                        if (response.downloadState != null && response.epubSize != null) {
                            val afterOffset = response.downloadState.totalDownloadedAfterOffset
                            val added = afterOffset - response.epubSize
                            if (added > 0) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                        .border(
                                            width = 0.7.dp,
                                            color = Color.White.copy(alpha = 0.28f),
                                            shape = CircleShape,
                                        )
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "+$added",
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }
                if (gridProgress != null && gridProgress > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.24f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(gridProgress)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 36.dp else 46.dp)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = response.name,
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}


@Composable
fun SearchResponseGrid(
    listState: LazyGridState = rememberLazyGridState(),
    state: ImmutableSearchList,
    searchAction: (SearchResponseAction) -> Unit,
    modifier: Modifier,
    footer: @Composable (() -> Unit)? = null,
    header: @Composable (() -> Unit)? = null,
    compactGrid: Boolean = false,
    selectionMode: Boolean = false,
    selectedIds: Set<Int> = emptySet(),
    onToggleSelect: ((ImmutableSearchResponse) -> Unit)? = null,
    onLongPressSelect: ((ImmutableSearchResponse) -> Unit)? = null,
    bottomContentPadding: androidx.compose.ui.unit.Dp = 104.dp,
) {
    val columns = when {
        compactGrid && isLandscape -> 7
        compactGrid -> 4
        isLandscape -> 6
        else -> 3
    }
    val spacing = if (compactGrid) 6.dp else 8.dp
    val perfMode = com.lagradost.cloudstream4.compose.LocalGlassStyle.current.performanceMode
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(start = if (compactGrid) 8.dp else 12.dp, end = if (compactGrid) 8.dp else 12.dp, top = 8.dp, bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(spacing),
        horizontalArrangement = Arrangement.spacedBy(spacing),
    ) {
        if (header != null) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                header()
            }
        }
        items(
            items = state.sorted,
            key = { id -> id },
        ) { id ->
            val item = state.data[id] ?: return@items
            SearchResponseItem(
                response = item,
                action = searchAction,
                compact = compactGrid,
                selectionMode = selectionMode,
                isSelected = item.id != null && item.id in selectedIds,
                onToggleSelect = onToggleSelect,
                onLongPressSelect = onLongPressSelect,
                modifier = Modifier
                    .let { if (perfMode) it else it.animateItem() }
                    .fillMaxWidth()
                    .wrapContentHeight()
            )
        }
        if (footer != null) {
            item(key = "footer") {
                footer()
            }
        }
    }
}

@OptIn(ExperimentalGridApi::class)
@Composable
fun SearchResponseGrid(
    listState: LazyGridState = rememberLazyGridState(),
    items: ImmutableList<ImmutableSearchResponse>,
    searchAction: (SearchResponseAction) -> Unit,
    modifier: Modifier,
    bottomContentPadding: androidx.compose.ui.unit.Dp = 104.dp,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(if (isLandscape) 6 else 3),
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 4.dp, bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(
            items = items, key = { item ->
                item.randomUuid
            }) { response ->
            SearchResponseItem(
                response = response,
                action = searchAction,
                modifier = Modifier
                    .animateItem()
                    .fillMaxWidth()
                    .wrapContentHeight()
            )
        }
    }

}

@PreviewLightDark
@Composable
private fun RowPreview() {
    CloudStreamPreviewTheme {
        SearchResponseRow(response = ImmutableSearchResponse.preview, action = {})
    }
}

@PreviewLightDark
@Composable
private fun GridPreview() {
    CloudStreamPreviewTheme {
        SearchResponseItem(response = ImmutableSearchResponse.preview, action = {})
    }
}