package com.lagradost.quicknovel.ui.common

import android.text.format.Formatter.formatFileSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.indication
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import coil3.compose.AsyncImage
import com.lagradost.cloudstream4.compose.CrystalDropdownMenu
import com.lagradost.cloudstream4.compose.GlassCardShape
import com.lagradost.cloudstream4.compose.OvalRowShape
import com.lagradost.cloudstream4.compose.PillShape
import com.lagradost.cloudstream4.compose.PosterShape
import com.lagradost.cloudstream4.compose.RoundedShape
import com.lagradost.cloudstream4.compose.circle
import com.lagradost.cloudstream4.compose.crystalDragHighlight
import com.lagradost.cloudstream4.compose.crystalSiblingDepth
import com.lagradost.cloudstream4.compose.editorialCard
import com.lagradost.cloudstream4.compose.glassPressScale
import com.lagradost.cloudstream4.compose.interactiveFrostTouch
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
    onSwipeOpen: ((ImmutableSearchResponse) -> Unit)? = null,
    onSwipeDelete: ((ImmutableSearchResponse) -> Unit)? = null,
    bottomContentPadding: androidx.compose.ui.unit.Dp = 156.dp,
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
            onSwipeOpen = onSwipeOpen,
            onSwipeDelete = onSwipeDelete,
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
    bottomContentPadding: androidx.compose.ui.unit.Dp = 156.dp,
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
    bottomContentPadding: androidx.compose.ui.unit.Dp = 156.dp,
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
    onSwipeOpen: ((ImmutableSearchResponse) -> Unit)? = null,
    onSwipeDelete: ((ImmutableSearchResponse) -> Unit)? = null,
    bottomContentPadding: androidx.compose.ui.unit.Dp = 156.dp,
) {
    val perfMode = com.lagradost.cloudstream4.compose.LocalGlassStyle.current.performanceMode
    var activeDragKey by remember { mutableStateOf<Any?>(null) }
    var activeDragProgress by remember { mutableFloatStateOf(0f) }

    LazyVerticalGrid(
        columns = GridCells.Fixed(if (isLandscape) 2 else 1),
        state = lazyState,
        modifier = modifier,
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(9.dp),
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
            val siblingBlur = if (activeDragKey != null && activeDragKey != id) activeDragProgress else 0f
            SearchResponseRow(
                response = item,
                action = searchAction,
                modifier = (if (perfMode) Modifier else Modifier.animateItem())
                    .crystalSiblingDepth(siblingBlur),
                selectionMode = selectionMode,
                isSelected = item.id != null && item.id in selectedIds,
                onToggleSelect = onToggleSelect,
                onLongPressSelect = onLongPressSelect,
                onSwipeOpen = onSwipeOpen,
                onSwipeDelete = onSwipeDelete,
                onDragProgressChanged = { progress ->
                    if (progress > 0.02f) {
                        activeDragKey = id
                        activeDragProgress = progress
                    } else if (activeDragKey == id) {
                        activeDragKey = null
                        activeDragProgress = 0f
                    }
                },
            )
        }
        if (footer != null) {
            item(key = "footer") {
                footer()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchResponseRow(
    response: ImmutableSearchResponse,
    action: (SearchResponseAction) -> Unit,
    modifier: Modifier = Modifier,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: ((ImmutableSearchResponse) -> Unit)? = null,
    onLongPressSelect: ((ImmutableSearchResponse) -> Unit)? = null,
    onSwipeOpen: ((ImmutableSearchResponse) -> Unit)? = null,
    onSwipeDelete: ((ImmutableSearchResponse) -> Unit)? = null,
    onDragProgressChanged: ((Float) -> Unit)? = null,
) {
    val imageRequest = response.imageRequest()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val glassStyle = com.lagradost.cloudstream4.compose.LocalGlassStyle.current

    val rowShape = OvalRowShape(26.dp)
    val rowInteractionSource = remember { MutableInteractionSource() }
    val coverShape = RoundedCornerShape(12.dp)
    val hasNewChaptersBorder = !response.generating &&
        response.downloadState != null &&
        response.downloadState.downloadedChapters.length() > (response.chapters ?: 1) &&
        (response.downloadState.downloadStatus == BookDownloadStatus.Idle ||
            response.downloadState.downloadStatus == BookDownloadStatus.Done)
    val effectiveDownloadStatus = if (response.generating) BookDownloadStatus.Downloading else response.downloadState?.downloadStatus
    val hasActiveDownloadOutline = effectiveDownloadStatus == BookDownloadStatus.Downloading ||
        effectiveDownloadStatus == BookDownloadStatus.Paused ||
        effectiveDownloadStatus == BookDownloadStatus.Failed
    val hasStatusRing = isSelected || hasNewChaptersBorder || hasActiveDownloadOutline

    val enableSwipe = (onSwipeOpen != null || onSwipeDelete != null) && !selectionMode
    val density = LocalDensity.current
    val swipeScope = androidx.compose.runtime.rememberCoroutineScope()
    val swipeOffsetX = remember { Animatable(0f) }
    val maxSwipePx = remember(density) { with(density) { 104.dp.toPx() } }
    val thresholdPx = remember(density) { with(density) { 74.dp.toPx() } }
    var crossedThreshold by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(rowShape),
    ) {
        if (enableSwipe) {
            val dx = swipeOffsetX.value
            if (abs(dx) > 4f) {
                val reveal = (abs(dx) / thresholdPx).coerceIn(0f, 1f)
                val isOpen = dx > 0f
                val railColor = if (isOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(rowShape)
                        .background(
                            Brush.horizontalGradient(
                                colors = if (isOpen) {
                                    listOf(
                                        railColor.copy(alpha = 0.22f + 0.18f * reveal),
                                        railColor.copy(alpha = 0.08f + 0.08f * reveal),
                                    )
                                } else {
                                    listOf(
                                        railColor.copy(alpha = 0.08f + 0.08f * reveal),
                                        railColor.copy(alpha = 0.22f + 0.18f * reveal),
                                    )
                                }
                            )
                        )
                        .border(
                            width = 0.85.dp,
                            color = railColor.copy(alpha = 0.22f + 0.30f * reveal),
                            shape = rowShape,
                        )
                        .padding(horizontal = 16.dp),
                    contentAlignment = if (isOpen) Alignment.CenterStart else Alignment.CenterEnd,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .graphicsLayer {
                                alpha = 0.42f + 0.58f * reveal
                                val over = if (abs(dx) >= thresholdPx) 1.08f else 1f
                                val s = (0.88f + 0.12f * reveal) * over
                                scaleX = s
                                scaleY = s
                            }
                            .clip(CircleShape)
                            .background(railColor.copy(alpha = 0.18f))
                            .border(0.75.dp, railColor.copy(alpha = 0.45f), CircleShape)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Icon(
                            painter = painterResource(
                                if (isOpen) R.drawable.ic_baseline_play_arrow_24 else R.drawable.close_24px
                            ),
                            contentDescription = null,
                            tint = railColor,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (isOpen) "Read" else "Remove",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = railColor,
                        )
                    }
                }
            }
        }

    val activeSwipeProgress = if (enableSwipe) (abs(swipeOffsetX.value) / thresholdPx).coerceIn(0f, 1f) else 0f
    val activeSwipeAccent = if (swipeOffsetX.value >= 0f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    LaunchedEffect(activeSwipeProgress) {
        onDragProgressChanged?.invoke(activeSwipeProgress)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
        modifier = Modifier
            .fillMaxWidth()
            .let { base ->
                if (enableSwipe) {
                    base
                        .offset { IntOffset(swipeOffsetX.value.roundToInt(), 0) }
                        .graphicsLayer {
                            val dragRatio = (swipeOffsetX.value / maxSwipePx).coerceIn(-1f, 1f)
                            val lift = 1f + abs(dragRatio) * 0.022f
                            scaleX = lift
                            scaleY = lift
                            rotationZ = dragRatio * 0.65f
                            shadowElevation = abs(dragRatio) * 18f
                            ambientShadowColor = Color.Black.copy(alpha = 0.45f)
                            spotShadowColor = activeSwipeAccent.copy(alpha = 0.38f)
                        }
                        .pointerInput(response.id, response.url, onSwipeOpen, onSwipeDelete) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    crossedThreshold = false
                                    val current = swipeOffsetX.value
                                    swipeScope.launch {
                                        when {
                                            current >= thresholdPx && onSwipeOpen != null -> {
                                                onSwipeOpen(response)
                                                swipeOffsetX.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium))
                                            }
                                            current <= -thresholdPx && onSwipeDelete != null -> {
                                                onSwipeDelete(response)
                                                swipeOffsetX.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium))
                                            }
                                            else -> {
                                                swipeOffsetX.animateTo(0f, spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMedium))
                                            }
                                        }
                                    }
                                },
                                onDragCancel = {
                                    crossedThreshold = false
                                    swipeScope.launch {
                                        swipeOffsetX.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium))
                                    }
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    val maxPos = if (onSwipeOpen != null) maxSwipePx else 0f
                                    val maxNeg = if (onSwipeDelete != null) -maxSwipePx * 1.1f else 0f
                                    val next = (swipeOffsetX.value + dragAmount * 0.88f).coerceIn(maxNeg, maxPos)
                                    val nowCrossed = abs(next) >= thresholdPx
                                    if (nowCrossed && !crossedThreshold && glassStyle.tactileResponse) {
                                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                    }
                                    crossedThreshold = nowCrossed
                                    swipeScope.launch { swipeOffsetX.snapTo(next) }
                                },
                            )
                        }
                } else {
                    base
                }
            }
            .heightIn(min = if (glassStyle.compactDensity) 84.dp else 94.dp)
            .glassPressScale(rowInteractionSource, pressedScale = 0.976f)
            .let { mod ->
                if (activeSwipeProgress > 0.02f) {
                    mod
                        .liquidGlass(
                            shape = rowShape,
                            containerAlpha = 0.72f,
                            borderAlpha = maxOf(glassStyle.borderAlpha * 1.35f, 0.28f),
                            accentGlow = true,
                            tint = activeSwipeAccent.copy(alpha = 0.14f * activeSwipeProgress),
                            drawBorder = !hasStatusRing,
                        )
                        .crystalDragHighlight(
                            dragProgress = activeSwipeProgress,
                            accentColor = activeSwipeAccent,
                            shape = rowShape,
                            dragDirection = if (swipeOffsetX.value >= 0f) 1f else -1f,
                        )
                } else {
                    mod.editorialCard(
                        shape = rowShape,
                        tone = 0,
                        borderAlpha = if (hasStatusRing) 0f else 0.10f,
                    )
                }
            }
            .interactiveFrostTouch(shape = rowShape)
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
                        width = 1.75.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = rowShape
                    )
                    hasNewChaptersBorder -> {
                        baseMod.border(
                            width = 1.35.dp,
                            color = MaterialTheme.colorScheme.primary,
                            shape = rowShape
                        )
                    }
                    hasActiveDownloadOutline -> {
                        baseMod.downloadOutline(
                            downloadState = effectiveDownloadStatus,
                            shape = rowShape
                        )
                    }
                    else -> baseMod
                }
            }
            .padding(start = 10.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
    ) {
        Box(
            contentAlignment = Alignment.TopStart, modifier = Modifier
                .width(if (glassStyle.compactDensity) 52.dp else 58.dp)
                .height(if (glassStyle.compactDensity) 72.dp else 82.dp)
                .clip(coverShape)
                .border(
                    width = 0.75.dp,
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
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        drawContent()
                        // Subtle tactile book-spine shadow on the left edge
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.24f),
                                    Color.White.copy(alpha = 0.12f),
                                    Color.Transparent,
                                ),
                                startX = 0f,
                                endX = (size.width * 0.18f).coerceAtLeast(8f),
                            )
                        )
                        // Fine optical top-edge glass highlight
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.22f),
                                    Color.Transparent,
                                ),
                                startY = 0f,
                                endY = (size.height * 0.18f).coerceAtLeast(10f),
                            )
                        )
                    }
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
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                response.name,
                maxLines = 2,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.titleSmall,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )

            val chaptersEnding = stringResource(
                if (response.chapters == 1) R.string.chapter else R.string.chapters
            )

            val detailPart = if (response.downloadState != null) {
                val downloadState = response.downloadState
                when {
                    downloadState.chapterProgress != null ->
                        "${downloadState.chapterProgress.progress}/${downloadState.chapterProgress.total} $chaptersEnding"
                    downloadState.downloadedBytes != downloadState.totalBytes ->
                        "${formatFileSize(copyContext, downloadState.downloadedBytes)} / ${formatFileSize(copyContext, downloadState.totalBytes)}"
                    !response.isImported && response.chapters != null -> {
                        val downloaded = downloadState.totalDownloadedAfterOffset
                        val chapters = response.chapters
                        if (downloaded != chapters) "$downloaded/$chapters $chaptersEnding"
                        else "$chapters $chaptersEnding"
                    }
                    else -> null
                }
            } else if (response.chapters != null) {
                "${response.lastChaptersRead}/${response.chapters} $chaptersEnding"
            } else {
                response.latestChapterName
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

            val secondaryLine = remember(response.apiName, detailPart, response.downloadState?.estimateDownloadTimeFormat) {
                listOfNotNull(
                    response.apiName.takeIf { it.isNotBlank() },
                    detailPart?.takeIf { it.isNotBlank() },
                    response.downloadState?.estimateDownloadTimeFormat?.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
            }

            if (secondaryLine.isNotEmpty()) {
                Text(
                    text = secondaryLine,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (rowProgress != null && rowProgress > 0f) {
                Spacer(modifier = Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(rowProgress)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }

        val addedCount = if (response.downloadState != null && response.epubSize != null) {
            (response.downloadState.totalDownloadedAfterOffset - response.epubSize).takeIf { it > 0 }
        } else null
        val isActiveDownload = response.downloadState?.downloadStatus?.let { status ->
            status == BookDownloadStatus.Downloading ||
                status == BookDownloadStatus.Pending ||
                status == BookDownloadStatus.Paused ||
                status == BookDownloadStatus.Failed
        } == true

        if (!selectionMode) {
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (addedCount != null) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                                .padding(vertical = 2.dp, horizontal = 7.dp)
                        ) {
                            Text(
                                text = "+$addedCount",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    if (isActiveDownload && response.downloadState != null && !response.isImported) {
                        RefreshButton(response, action)
                    }

                    var menuExpanded by remember { mutableStateOf(false) }
                    val menuInteraction = remember { MutableInteractionSource() }
                    Box {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = menuInteraction,
                                    indication = ripple(bounded = true),
                                    onClick = { menuExpanded = true },
                                ),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_baseline_more_vert_24),
                                contentDescription = "More actions",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        CrystalDropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(
                                            if (response.downloadState != null) R.drawable.book_2_24px
                                            else R.drawable.play_arrow_24px
                                        ),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                text = {
                                    Text(
                                        text = if (response.downloadState != null) {
                                            stringResource(R.string.read_epub)
                                        } else {
                                            stringResource(R.string.stream_read)
                                        },
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    action(
                                        SearchResponseAction(
                                            response,
                                            if (response.downloadState != null) SearchResponseOperation.Read
                                            else SearchResponseOperation.Stream,
                                        )
                                    )
                                },
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_baseline_menu_book_24),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                text = { Text("Details") },
                                onClick = {
                                    menuExpanded = false
                                    action(SearchResponseAction(response, SearchResponseOperation.Open))
                                },
                            )
                            if (response.downloadState != null && !response.isImported) {
                                val dlAction = response.downloadState.action
                                DropdownMenuItem(
                                    leadingIcon = dlAction.icon?.let { iconRes ->
                                        {
                                            Icon(
                                                painter = painterResource(iconRes),
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    },
                                    text = { Text(stringResource(R.string.refresh)) },
                                    onClick = {
                                        menuExpanded = false
                                        action(SearchResponseAction(response, dlAction.operation))
                                    },
                                )
                            }
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_baseline_content_copy_24),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                text = { Text(stringResource(R.string.copy_novel_name)) },
                                onClick = {
                                    menuExpanded = false
                                    com.lagradost.quicknovel.util.UIHelper.copyNovelTitle(
                                        copyContext,
                                        response.name,
                                    )
                                },
                            )
                            if (onLongPressSelect != null) {
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_baseline_check_24),
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    text = { Text("Select") },
                                    onClick = {
                                        menuExpanded = false
                                        onLongPressSelect(response)
                                    },
                                )
                            }
                            if (response.id != null) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            painter = painterResource(R.drawable.delete_24px),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    text = {
                                        Text(
                                            text = if (response.downloadState != null) "Delete" else stringResource(R.string.remove_history),
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        action(SearchResponseAction(response, SearchResponseOperation.AskDelete))
                                    },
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

@Composable
fun RefreshButton(
    response: ImmutableSearchResponse,
    action: (SearchResponseAction) -> Unit,
) {
    require(response.downloadState != null)
    if (response.isImported) {
        return
    }

    val dlAction = response.downloadState.action
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(38.dp)
            .glassPressScale(interactionSource, pressedScale = 0.90f)
            .liquidGlass(
                shape = CircleShape,
                containerAlpha = 0.42f,
                borderAlpha = 0.40f,
                accentGlow = true,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
            )
            .interactiveFrostTouch(shape = CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                onClick = {
                    action(
                        SearchResponseAction(
                            response, dlAction.operation
                        )
                    )
                },
            ),
    ) {
        dlAction.icon?.let { icon ->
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
            .interactiveFrostTouch(
                spotlightColor = auraColor.takeIf { it != Color.Unspecified } ?: Color.Unspecified,
                shape = PosterShape(),
            )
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
                    val gridCopyInteraction = remember { MutableInteractionSource() }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(5.dp)
                            .size(30.dp)
                            .glassPressScale(gridCopyInteraction, pressedScale = 0.90f)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.56f))
                            .border(
                                width = 0.85.dp,
                                color = Color.White.copy(alpha = 0.28f),
                                shape = CircleShape,
                            )
                            .clickable(
                                interactionSource = gridCopyInteraction,
                                indication = ripple(bounded = true),
                                onClick = {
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
    bottomContentPadding: androidx.compose.ui.unit.Dp = 156.dp,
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

@Composable
fun SearchResponseGrid(
    listState: LazyGridState = rememberLazyGridState(),
    items: ImmutableList<ImmutableSearchResponse>,
    searchAction: (SearchResponseAction) -> Unit,
    modifier: Modifier,
    bottomContentPadding: androidx.compose.ui.unit.Dp = 156.dp,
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