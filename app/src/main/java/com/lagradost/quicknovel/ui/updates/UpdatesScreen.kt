package com.lagradost.quicknovel.ui.updates

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateUtils
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.core.content.ContextCompat
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.error
import androidx.compose.ui.draw.shadow
import com.lagradost.cloudstream4.compose.CrystalDropdownMenu
import com.lagradost.cloudstream4.compose.EnableDialogWindowBlur
import com.lagradost.cloudstream4.compose.GlassCardShape
import com.lagradost.cloudstream4.compose.LocalGlassStyle
import com.lagradost.cloudstream4.compose.OvalRowShape
import com.lagradost.cloudstream4.compose.PillShape
import com.lagradost.cloudstream4.compose.Screen
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.compose.crystalDialogContainerColor
import com.lagradost.cloudstream4.compose.crystalDragHighlight
import com.lagradost.cloudstream4.compose.crystalSiblingDepth
import com.lagradost.cloudstream4.compose.glassPressScale
import com.lagradost.cloudstream4.compose.interactiveFrostTouch
import com.lagradost.cloudstream4.compose.liquidGlass
import com.lagradost.cloudstream4.rememberAppSettings
import com.lagradost.quicknovel.CommonActivity.showToast
import com.lagradost.quicknovel.MainActivity
import com.lagradost.quicknovel.R
import com.lagradost.quicknovel.updates.ChapterUpdateEntry
import com.lagradost.quicknovel.updates.FollowedNovel
import com.lagradost.quicknovel.updates.UpdateCenterStore
import com.lagradost.quicknovel.updates.UpdateCheckStatus
import com.lagradost.quicknovel.updates.UpdatesWorkScheduler
import com.mihon.presentation.settings.collectAsState as collectPrefAsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class UpdatesTab(val label: String) {
    Unread("New Updates"),
    All("All Updates"),
    Read("Read"),
    Followed("Followed"),
    Errors("Errors"),
}

private enum class UpdatesSort(val label: String) {
    Newest("Newest first"),
    MostAdded("Most chapters"),
    TitleAsc("Title A–Z"),
}

object UpdatesScreen : Screen {
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val settings = rememberAppSettings()
        val snapshot by UpdateCenterStore.state.collectAsState()
        val hasWallpaper = LocalGlassStyle.current.hasWallpaper

        var activeTab by remember { mutableStateOf(UpdatesTab.Unread) }
        var sourceFilter by remember { mutableStateOf<String?>(null) }
        var sortMode by remember { mutableStateOf(UpdatesSort.Newest) }
        var showSettingsDialog by remember { mutableStateOf(false) }
        var isPullRefreshing by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            withContext(Dispatchers.IO) {
                UpdateCenterStore.ensureLoaded(context)
                if (settings.updates.autoFollowBookmarked.get()) {
                    UpdateCenterStore.syncBookmarkedAndDownloadedSeed(context, forceSyncAll = false)
                }
            }
        }

        if (showSettingsDialog) {
            UpdateScheduleDialog(
                onDismiss = { showSettingsDialog = false },
            )
        }

        val visibleSources = remember(snapshot.entries, snapshot.followed) {
            (snapshot.entries.map { it.apiName } + snapshot.followed.map { it.apiName })
                .filter { it.isNotBlank() }
                .distinct()
                .sorted()
        }

        val filteredEntries = remember(snapshot.entries, activeTab, sourceFilter, sortMode) {
            val base = snapshot.entries.filter { !it.isDismissed }.filter { entry ->
                when (activeTab) {
                    UpdatesTab.Unread -> !entry.isRead
                    UpdatesTab.Read -> entry.isRead
                    UpdatesTab.All -> true
                    UpdatesTab.Followed, UpdatesTab.Errors -> false
                }
            }.filter { entry ->
                sourceFilter == null || entry.apiName == sourceFilter
            }

            when (sortMode) {
                UpdatesSort.Newest -> base.sortedByDescending { it.detectedAtMs }
                UpdatesSort.MostAdded -> base.sortedWith(
                    compareByDescending<ChapterUpdateEntry> { it.addedCount }
                        .thenByDescending { it.detectedAtMs }
                )
                UpdatesSort.TitleAsc -> base.sortedBy { it.novelName.lowercase() }
            }
        }

        val filteredFollowed = remember(snapshot.followed, activeTab, sourceFilter, sortMode) {
            val base = snapshot.followed.filter { novel ->
                when (activeTab) {
                    UpdatesTab.Followed -> true
                    UpdatesTab.Errors -> !novel.lastError.isNullOrBlank()
                    else -> false
                }
            }.filter { novel ->
                sourceFilter == null || novel.apiName == sourceFilter
            }

            when (sortMode) {
                UpdatesSort.Newest -> base.sortedByDescending { it.lastUpdatedAtMs ?: it.lastCheckedAtMs ?: it.addedAtMs }
                UpdatesSort.MostAdded -> base.sortedByDescending { it.lastKnownChapterCount }
                UpdatesSort.TitleAsc -> base.sortedBy { it.name.lowercase() }
            }
        }

        Scaffold(
            containerColor = if (hasWallpaper) Color.Transparent else MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            topBar = {
                val topBarSurface = MaterialTheme.colorScheme.background
                val dividerColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
                val topBarBrush = remember(topBarSurface, hasWallpaper) {
                    Brush.verticalGradient(
                        colors = listOf(
                            topBarSurface.copy(alpha = if (hasWallpaper) 0.78f else 0.96f),
                            topBarSurface.copy(alpha = if (hasWallpaper) 0.64f else 0.92f),
                            topBarSurface.copy(alpha = if (hasWallpaper) 0.28f else 0.84f),
                        )
                    )
                }
                val topBarDividerBrush = remember(dividerColor) {
                    Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, dividerColor, Color.Transparent)
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(topBarBrush)
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.title_updates),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            if (snapshot.unreadCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f))
                                        .padding(horizontal = 10.dp, vertical = 3.dp),
                                ) {
                                    Text(
                                        text = "${snapshot.unreadCount} new",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }

                        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val refreshInteraction = remember { MutableInteractionSource() }
                            val refreshEnabled = !snapshot.status.isRunning
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(38.dp)
                                    .glassPressScale(refreshInteraction, pressedScale = 0.92f)
                                    .liquidGlass(shape = CircleShape)
                                    .interactiveFrostTouch(enabled = refreshEnabled, shape = CircleShape)
                                    .clickable(
                                        enabled = refreshEnabled,
                                        interactionSource = refreshInteraction,
                                        indication = ripple(bounded = true),
                                        onClick = {
                                            UpdatesWorkScheduler.enqueueManualCheckNow(context)
                                            showToast("Checking followed novels for new chapters…")
                                        },
                                    ),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.refresh),
                                    contentDescription = stringResource(R.string.updates_check_now),
                                    tint = if (refreshEnabled) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }

                            if (snapshot.unreadCount > 0) {
                                val markAllInteraction = remember { MutableInteractionSource() }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .glassPressScale(markAllInteraction, pressedScale = 0.92f)
                                        .liquidGlass(shape = CircleShape)
                                        .interactiveFrostTouch(shape = CircleShape)
                                        .clickable(
                                            interactionSource = markAllInteraction,
                                            indication = ripple(bounded = true),
                                            onClick = { UpdateCenterStore.markAllRead(context) },
                                        ),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.done_all),
                                        contentDescription = stringResource(R.string.updates_mark_all_read),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }

                            var sortMenuOpen by remember { mutableStateOf(false) }
                            Box {
                                val sortInteraction = remember { MutableInteractionSource() }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .glassPressScale(sortInteraction, pressedScale = 0.92f)
                                        .liquidGlass(shape = CircleShape)
                                        .interactiveFrostTouch(shape = CircleShape)
                                        .clickable(
                                            interactionSource = sortInteraction,
                                            indication = ripple(bounded = true),
                                            onClick = { sortMenuOpen = true },
                                        ),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_sort_24dp),
                                        contentDescription = stringResource(R.string.filter_dialog_sort_by),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                CrystalDropdownMenu(
                                    expanded = sortMenuOpen,
                                    onDismissRequest = { sortMenuOpen = false },
                                ) {
                                    UpdatesSort.entries.forEach { option ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = if (option == sortMode) "✓ ${option.label}" else option.label
                                                )
                                            },
                                            onClick = {
                                                sortMode = option
                                                sortMenuOpen = false
                                            },
                                        )
                                    }
                                    if (snapshot.entries.any { it.isRead }) {
                                        DropdownMenuItem(
                                            text = { Text("Clear read updates") },
                                            onClick = {
                                                sortMenuOpen = false
                                                UpdateCenterStore.clearReadEntries(context)
                                            },
                                        )
                                    }
                                }
                            }

                            val tuneInteraction = remember { MutableInteractionSource() }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(38.dp)
                                    .glassPressScale(tuneInteraction, pressedScale = 0.92f)
                                    .liquidGlass(shape = CircleShape)
                                    .interactiveFrostTouch(shape = CircleShape)
                                    .clickable(
                                        interactionSource = tuneInteraction,
                                        indication = ripple(bounded = true),
                                        onClick = { showSettingsDialog = true },
                                    ),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_baseline_tune_24),
                                    contentDescription = "Update schedule & notification settings",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        }
                    }

                    UpdateStatusBanner(
                        status = snapshot.status,
                        followedCount = snapshot.followed.size,
                        unreadCount = snapshot.unreadCount,
                        onCheckNow = {
                            UpdatesWorkScheduler.enqueueManualCheckNow(context)
                            showToast("Checking followed novels for new chapters…")
                        },
                    )

                    val (unreadBadge, allBadge, readBadge, followedBadge, errorBadge) = remember(snapshot.entries, snapshot.followed) {
                        var unread = 0
                        var all = 0
                        var read = 0
                        for (e in snapshot.entries) {
                            if (!e.isDismissed) {
                                all++
                                if (e.isRead) read++ else unread++
                            }
                        }
                        var errors = 0
                        for (f in snapshot.followed) {
                            if (!f.lastError.isNullOrBlank()) errors++
                        }
                        listOf(unread, all, read, snapshot.followed.size, errors)
                    }
                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(end = 8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            items(UpdatesTab.entries, key = { it.name }, contentType = { "updates_tab_pill" }) { tab ->
                                val badge = when (tab) {
                                    UpdatesTab.Unread -> unreadBadge
                                    UpdatesTab.All -> allBadge
                                    UpdatesTab.Read -> readBadge
                                    UpdatesTab.Followed -> followedBadge
                                    UpdatesTab.Errors -> errorBadge
                                }
                                UpdatesFilterPill(
                                    label = tab.label,
                                    count = badge.takeIf { it > 0 },
                                    selected = activeTab == tab,
                                    onClick = { activeTab = tab },
                                )
                            }

                            if (visibleSources.isNotEmpty()) {
                                item(key = "source_filter") {
                                    var sourceMenuExpanded by remember { mutableStateOf(false) }
                                    Box {
                                        UpdatesFilterPill(
                                            label = sourceFilter ?: "All sources",
                                            count = null,
                                            selected = sourceFilter != null,
                                            onClick = { sourceMenuExpanded = true },
                                        )
                                        CrystalDropdownMenu(
                                            expanded = sourceMenuExpanded,
                                            onDismissRequest = { sourceMenuExpanded = false },
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("All sources") },
                                                onClick = {
                                                    sourceFilter = null
                                                    sourceMenuExpanded = false
                                                },
                                            )
                                            visibleSources.forEach { src ->
                                                DropdownMenuItem(
                                                    text = { Text(src) },
                                                    onClick = {
                                                        sourceFilter = src
                                                        sourceMenuExpanded = false
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.75.dp)
                            .background(topBarDividerBrush)
                    )
                }
            },
        ) { innerPadding ->
            PullToRefreshBox(
                isRefreshing = isPullRefreshing || snapshot.status.isRunning,
                onRefresh = {
                    isPullRefreshing = true
                    UpdatesWorkScheduler.enqueueManualCheckNow(context)
                    scope.launch {
                        delay(500)
                        isPullRefreshing = false
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .clipToBounds(),
            ) {
                val showFollowedList = activeTab == UpdatesTab.Followed || activeTab == UpdatesTab.Errors
                val isEmpty = if (showFollowedList) filteredFollowed.isEmpty() else filteredEntries.isEmpty()

                if (isEmpty) {
                    UpdatesEmptyState(
                        activeTab = activeTab,
                        followedCount = snapshot.followed.size,
                        onSyncBookmarks = {
                            scope.launch(Dispatchers.IO) {
                                UpdateCenterStore.syncBookmarkedAndDownloadedSeed(context, forceSyncAll = true)
                            }
                            showToast("Synced followed novels from Library & Bookmarks")
                        },
                        onCheckNow = {
                            UpdatesWorkScheduler.enqueueManualCheckNow(context)
                            showToast("Checking followed novels for new chapters…")
                        },
                    )
                } else {
                    var activeDragKey by remember { mutableStateOf<Any?>(null) }
                    var activeDragProgress by remember { mutableFloatStateOf(0f) }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 14.dp,
                            end = 14.dp,
                            top = 6.dp,
                            bottom = 112.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (showFollowedList) {
                            items(filteredFollowed, key = { it.key }, contentType = { "followed_novel" }) { novel ->
                                FollowedNovelCard(
                                    novel = novel,
                                    onOpen = {
                                        MainActivity.loadResult(novel.url, novel.apiName)
                                    },
                                    onToggleMute = {
                                        UpdateCenterStore.setMuted(context, novel.key, !novel.isMuted)
                                    },
                                    onUnfollow = {
                                        UpdateCenterStore.unfollowNovelByKey(context, novel.key)
                                    },
                                )
                            }
                        } else {
                            items(filteredEntries, key = { it.id }, contentType = { "update_entry" }) { entry ->
                                val siblingBlur = if (activeDragKey != null && activeDragKey != entry.id) activeDragProgress else 0f
                                UpdateEntryCard(
                                    entry = entry,
                                    modifier = Modifier.crystalSiblingDepth(siblingBlur),
                                    onOpen = {
                                        UpdateCenterStore.markRead(context, entry.id)
                                        MainActivity.loadResult(entry.novelUrl, entry.apiName)
                                    },
                                    onMarkRead = {
                                        UpdateCenterStore.markRead(context, entry.id)
                                    },
                                    onDismiss = {
                                        UpdateCenterStore.dismissEntry(context, entry.id)
                                    },
                                    onDragProgressChanged = { progress ->
                                        if (progress > 0.02f) {
                                            activeDragKey = entry.id
                                            activeDragProgress = progress
                                        } else if (activeDragKey == entry.id) {
                                            activeDragKey = null
                                            activeDragProgress = 0f
                                        }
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

@Composable
private fun UpdatesFilterPill(
    label: String,
    count: Int?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val glassStyle = LocalGlassStyle.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .glassPressScale(interactionSource, pressedScale = 0.94f)
            .liquidGlass(
                shape = CircleShape,
                containerAlpha = if (selected) 0.56f else 0.42f,
                borderAlpha = if (selected) 0.44f else maxOf(glassStyle.borderAlpha, 0.16f),
                accentGlow = selected,
                tint = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.24f) else Color.Unspecified,
            )
            .interactiveFrostTouch(shape = CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                onClick = onClick,
            )
            .padding(horizontal = 13.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
        )
        if (count != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
                    )
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun UpdateStatusBanner(
    status: UpdateCheckStatus,
    followedCount: Int,
    unreadCount: Int,
    onCheckNow: () -> Unit,
) {
    val context = LocalContext.current
    val notifMissing = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(shape = RoundedCornerShape(24.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .liquidGlass(
                            shape = CircleShape,
                            containerAlpha = 0.48f,
                            borderAlpha = 0.28f,
                            tint = if (unreadCount > 0 || status.isRunning) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                            } else {
                                Color.Unspecified
                            },
                        ),
                ) {
                    Icon(
                        painter = painterResource(
                            if (status.isRunning) R.drawable.refresh
                            else if (unreadCount > 0) R.drawable.notifications_active_24px
                            else R.drawable.done_all
                        ),
                        contentDescription = null,
                        tint = if (unreadCount > 0 || status.isRunning) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(17.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    val statusLabel = when {
                        status.isRunning -> "Checking ${status.totalChecked} / $followedCount followed…"
                        status.lastCompletedAtMs != null -> {
                            val rel = DateUtils.getRelativeTimeSpanString(
                                status.lastCompletedAtMs,
                                System.currentTimeMillis(),
                                DateUtils.MINUTE_IN_MILLIS,
                            )
                            "Updated $rel"
                        }
                        else -> "Tracking $followedCount followed novel${if (followedCount == 1) "" else "s"}"
                    }
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val detailLine = when {
                        notifMissing -> "Notifications off · updates appear here"
                        status.isRunning -> "Scanning sources for new chapters"
                        status.lastCompletedAtMs != null ->
                            "$followedCount tracked · ${status.succeededCount} ok" +
                                if (status.failedCount > 0) " · ${status.failedCount} failed" else ""
                        else -> if (unreadCount > 0) "$unreadCount unread chapter drop${if (unreadCount == 1) "" else "s"}" else "Swipe rows right to mark read, left to dismiss"
                    }
                    Text(
                        text = detailLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (notifMissing) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            val checkActionEnabled = !status.isRunning && followedCount > 0
            Surface(
                shape = CircleShape,
                color = if (checkActionEnabled) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                },
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(enabled = checkActionEnabled, onClick = onCheckNow),
            ) {
                Text(
                    text = if (status.isRunning) "Checking…" else stringResource(R.string.updates_check_now),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (checkActionEnabled) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                    },
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                )
            }
        }
        if (status.isRunning) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp)),
            )
        }
    }
}

@Composable
private fun UpdateEntryCard(
    entry: ChapterUpdateEntry,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
    onMarkRead: () -> Unit,
    onDismiss: () -> Unit,
    onDragProgressChanged: ((Float) -> Unit)? = null,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val glassStyle = LocalGlassStyle.current
    val imageRequest = remember(context, entry.posterUrl) {
        ImageRequest.Builder(context)
            .data(entry.posterUrl)
            .size(160, 240)
            .error(R.drawable.error_poster)
            .crossfade(true)
            .build()
    }
    val relativeDetected = remember(entry.detectedAtMs) {
        DateUtils.getRelativeTimeSpanString(
            entry.detectedAtMs,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS,
        ).toString()
    }

    val cardShape = OvalRowShape(26.dp)
    val coverShape = RoundedCornerShape(12.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val density = LocalDensity.current
    val swipeScope = rememberCoroutineScope()
    val offsetX = remember(entry.id) { Animatable(0f) }
    val maxSwipePx = remember(density) { with(density) { 104.dp.toPx() } }
    val thresholdPx = remember(density) { with(density) { 74.dp.toPx() } }
    val revealProgress = (abs(offsetX.value) / thresholdPx).coerceIn(0f, 1f)
    val railColor = if (offsetX.value >= 0f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    var crossedThreshold by remember { mutableStateOf(false) }

    LaunchedEffect(revealProgress) {
        onDragProgressChanged?.invoke(revealProgress)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape),
    ) {
        // Frosted action rail revealed cleanly when swiping right (Mark Read) or left (Dismiss)
        val dx = offsetX.value
        if (abs(dx) > 4f) {
            val isMarkRead = dx > 0f
            val pillTint = if (isMarkRead) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(cardShape)
                    .background(
                        Brush.horizontalGradient(
                            if (isMarkRead) listOf(
                                pillTint.copy(alpha = 0.22f + 0.14f * revealProgress),
                                pillTint.copy(alpha = 0.08f + 0.08f * revealProgress),
                            ) else listOf(
                                pillTint.copy(alpha = 0.08f + 0.08f * revealProgress),
                                pillTint.copy(alpha = 0.22f + 0.14f * revealProgress),
                            )
                        )
                    )
                    .border(
                        width = 0.75.dp,
                        color = pillTint.copy(alpha = 0.24f + 0.28f * revealProgress),
                        shape = cardShape,
                    )
                    .padding(horizontal = 16.dp),
                contentAlignment = if (isMarkRead) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .graphicsLayer {
                            alpha = (0.35f + 0.65f * revealProgress)
                            val s = 0.88f + 0.12f * revealProgress
                            scaleX = s
                            scaleY = s
                        }
                        .clip(CircleShape)
                        .background(pillTint.copy(alpha = 0.18f))
                        .border(0.75.dp, pillTint.copy(alpha = 0.42f), CircleShape)
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                ) {
                    Icon(
                        painter = painterResource(
                            if (isMarkRead) R.drawable.done_all else R.drawable.close_24px
                        ),
                        contentDescription = null,
                        tint = pillTint,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (isMarkRead) (if (entry.isRead) "Read" else "Mark read") else "Dismiss",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = pillTint,
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .graphicsLayer {
                    val dragRatio = (offsetX.value / maxSwipePx).coerceIn(-1f, 1f)
                    val lift = 1f + abs(dragRatio) * 0.022f
                    scaleX = lift
                    scaleY = lift
                    rotationZ = dragRatio * 0.65f
                }
                .pointerInput(entry.id, entry.isRead) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            crossedThreshold = false
                            val current = offsetX.value
                            swipeScope.launch {
                                when {
                                    current >= thresholdPx -> {
                                        if (!entry.isRead) onMarkRead()
                                        offsetX.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium))
                                    }
                                    current <= -thresholdPx -> {
                                        offsetX.animateTo(-maxSwipePx * 1.4f, spring(stiffness = Spring.StiffnessMedium))
                                        onDismiss()
                                        offsetX.snapTo(0f)
                                    }
                                    else -> {
                                        offsetX.animateTo(0f, spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMedium))
                                    }
                                }
                            }
                        },
                        onDragCancel = {
                            crossedThreshold = false
                            swipeScope.launch {
                                offsetX.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium))
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val next = (offsetX.value + dragAmount * 0.88f)
                                .coerceIn(-maxSwipePx * 1.15f, if (entry.isRead) maxSwipePx * 0.25f else maxSwipePx)
                            val nowCrossed = abs(next) >= thresholdPx
                            if (nowCrossed && !crossedThreshold && glassStyle.tactileResponse) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            crossedThreshold = nowCrossed
                            swipeScope.launch { offsetX.snapTo(next) }
                        },
                    )
                }
                .shadow(
                    elevation = if (revealProgress > 0.02f) (4.dp + 12.dp * revealProgress) else 0.dp,
                    shape = cardShape,
                    clip = false,
                    ambientColor = railColor.copy(alpha = 0.24f),
                    spotColor = railColor.copy(alpha = 0.34f),
                )
                .glassPressScale(interactionSource, pressedScale = 0.976f)
                .liquidGlass(
                    shape = cardShape,
                    borderAlpha = if (!entry.isRead) maxOf(LocalGlassStyle.current.borderAlpha * 1.25f, 0.22f)
                    else maxOf(LocalGlassStyle.current.borderAlpha, 0.14f),
                    accentGlow = !entry.isRead || revealProgress > 0.05f,
                )
                .crystalDragHighlight(
                    dragProgress = revealProgress,
                    accentColor = railColor,
                    shape = cardShape,
                    dragDirection = if (offsetX.value >= 0f) 1f else -1f,
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onClick = onOpen,
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = imageRequest,
                contentDescription = entry.novelName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(52.dp)
                    .height(72.dp)
                    .clip(coverShape)
                    .border(
                        width = 0.75.dp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.14f),
                        shape = coverShape,
                    ),
            )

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
                        .background(
                            if (entry.isRead) MaterialTheme.colorScheme.surfaceVariant
                            else MaterialTheme.colorScheme.primaryContainer
                        )
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "+${entry.addedCount} ch · Total ${entry.newCount}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (entry.isRead) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Text(
                    text = entry.apiName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Text(
                text = entry.novelName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (entry.isRead) FontWeight.Medium else FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            val latestLine = entry.latestChapterName?.takeIf { it.isNotBlank() }
                ?: "Chapters ${entry.previousCount} → ${entry.newCount}"
            Text(
                text = latestLine,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                text = relativeDetected,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
            )
        }

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (!entry.isRead) {
                val readBtnInteraction = remember { MutableInteractionSource() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .glassPressScale(readBtnInteraction, pressedScale = 0.90f)
                        .liquidGlass(
                            shape = CircleShape,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            borderAlpha = 0.28f,
                        )
                        .interactiveFrostTouch(shape = CircleShape)
                        .clickable(
                            interactionSource = readBtnInteraction,
                            indication = ripple(bounded = true),
                            onClick = onMarkRead,
                        ),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_baseline_check_24),
                        contentDescription = "Mark as read",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            val dismissInteraction = remember { MutableInteractionSource() }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .glassPressScale(dismissInteraction, pressedScale = 0.90f)
                    .liquidGlass(shape = CircleShape)
                    .interactiveFrostTouch(shape = CircleShape)
                    .clickable(
                        interactionSource = dismissInteraction,
                        indication = ripple(bounded = true),
                        onClick = onDismiss,
                    ),
            ) {
                Icon(
                    painter = painterResource(R.drawable.close_24px),
                    contentDescription = "Dismiss update",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        }
    }
}

@Composable
private fun FollowedNovelCard(
    novel: FollowedNovel,
    onOpen: () -> Unit,
    onToggleMute: () -> Unit,
    onUnfollow: () -> Unit,
) {
    val context = LocalContext.current
    val imageRequest = remember(context, novel.posterUrl) {
        ImageRequest.Builder(context)
            .data(novel.posterUrl)
            .size(144, 216)
            .error(R.drawable.error_poster)
            .crossfade(true)
            .build()
    }

    val cardShape = OvalRowShape(24.dp)
    val coverShape = RoundedCornerShape(12.dp)
    val rowInteraction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glassPressScale(rowInteraction, pressedScale = 0.976f)
            .liquidGlass(
                shape = cardShape,
                borderAlpha = maxOf(LocalGlassStyle.current.borderAlpha, 0.15f),
            )
            .clickable(
                interactionSource = rowInteraction,
                indication = ripple(),
                onClick = onOpen,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = novel.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .width(48.dp)
                .height(66.dp)
                .clip(coverShape)
                .border(
                    width = 0.75.dp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.14f),
                    shape = coverShape,
                ),
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = novel.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${novel.apiName} · ${novel.lastKnownChapterCount} chapters",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!novel.lastError.isNullOrBlank()) {
                Text(
                    text = "Last check error: ${novel.lastError}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            } else if (!novel.lastKnownLatestChapter.isNullOrBlank()) {
                Text(
                    text = "Latest: ${novel.lastKnownLatestChapter}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val muteInteraction = remember { MutableInteractionSource() }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .glassPressScale(muteInteraction, pressedScale = 0.90f)
                    .liquidGlass(
                        shape = CircleShape,
                        tint = if (novel.isMuted) Color.Transparent else MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                        borderAlpha = if (novel.isMuted) 0.16f else 0.30f,
                    )
                    .interactiveFrostTouch(shape = CircleShape)
                    .clickable(
                        interactionSource = muteInteraction,
                        indication = ripple(bounded = true),
                        onClick = onToggleMute,
                    ),
            ) {
                Icon(
                    painter = painterResource(
                        if (novel.isMuted) R.drawable.notifications_active_24px
                        else R.drawable.ic_baseline_notifications_active_24
                    ),
                    contentDescription = if (novel.isMuted) "Unmute updates" else "Mute updates",
                    tint = if (novel.isMuted) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(17.dp),
                )
            }
            val unfollowInteraction = remember { MutableInteractionSource() }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .glassPressScale(unfollowInteraction, pressedScale = 0.90f)
                    .liquidGlass(shape = CircleShape)
                    .interactiveFrostTouch(shape = CircleShape)
                    .clickable(
                        interactionSource = unfollowInteraction,
                        indication = ripple(bounded = true),
                        onClick = onUnfollow,
                    ),
            ) {
                Icon(
                    painter = painterResource(R.drawable.close_24px),
                    contentDescription = "Stop following",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun UpdatesEmptyState(
    activeTab: UpdatesTab,
    followedCount: Int,
    onSyncBookmarks: () -> Unit,
    onCheckNow: () -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = maxHeight)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 112.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .liquidGlass(shape = GlassCardShape(), accentGlow = true)
                .padding(horizontal = 28.dp, vertical = 26.dp),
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
                        if (activeTab == UpdatesTab.Errors) R.drawable.error_24px
                        else R.drawable.notifications_active_24px
                    ),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp),
                )
            }
            val title = when (activeTab) {
                UpdatesTab.Unread -> "You're all caught up"
                UpdatesTab.All -> "No chapter updates recorded yet"
                UpdatesTab.Read -> "No read updates yet"
                UpdatesTab.Followed -> "No followed novels yet"
                UpdatesTab.Errors -> "No failed checks"
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            val subtitle = when (activeTab) {
                UpdatesTab.Errors -> "All followed novels checked without errors."
                UpdatesTab.Followed -> "Tap Follow on any novel page or sync your bookmarks."
                else -> "Follow novels or run a check to see newly released chapters here."
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (followedCount == 0 || activeTab == UpdatesTab.Followed) {
                    OutlinedButton(
                        onClick = onSyncBookmarks,
                        shape = CircleShape,
                    ) {
                        Text("Sync bookmarks")
                    }
                }
                if (followedCount > 0 && activeTab != UpdatesTab.Errors) {
                    Button(
                        onClick = onCheckNow,
                        shape = CircleShape,
                    ) {
                        Text(stringResource(R.string.updates_check_now))
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun UpdateScheduleDialog(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val settings = rememberAppSettings().updates
    val enabled by settings.chapterUpdatesEnabled.collectPrefAsState()
    val intervalHours by settings.chapterUpdateIntervalHours.collectPrefAsState()
    val wifiOnly by settings.chapterUpdatesWifiOnly.collectPrefAsState()
    val notificationsEnabled by settings.chapterUpdatesNotifications.collectPrefAsState()
    val autoFollow by settings.autoFollowBookmarked.collectPrefAsState()

    val intervalOptions = listOf(3, 6, 12, 24)
    val dialogShape = GlassCardShape()

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = dialogShape,
        containerColor = crystalDialogContainerColor(0.92f),
        title = {
            EnableDialogWindowBlur()
            Text(
                text = "Chapter Update Settings",
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingSwitchRow(
                    title = "Background chapter checks",
                    subtitle = "Periodically check followed novels using WorkManager",
                    checked = enabled,
                    onCheckedChange = {
                        settings.chapterUpdatesEnabled.set(it)
                        UpdatesWorkScheduler.schedulePeriodicCheck(
                            context = context,
                            intervalHours = intervalHours,
                            wifiOnly = wifiOnly,
                            enabled = it,
                        )
                    },
                )
                SettingSwitchRow(
                    title = "Post chapter notifications",
                    subtitle = "Notify when new chapters are detected",
                    checked = notificationsEnabled,
                    onCheckedChange = { settings.chapterUpdatesNotifications.set(it) },
                )
                SettingSwitchRow(
                    title = "Wi-Fi only",
                    subtitle = "Run background checks only on unmetered networks",
                    checked = wifiOnly,
                    onCheckedChange = {
                        settings.chapterUpdatesWifiOnly.set(it)
                        UpdatesWorkScheduler.schedulePeriodicCheck(
                            context = context,
                            intervalHours = intervalHours,
                            wifiOnly = it,
                            enabled = enabled,
                        )
                    },
                )
                SettingSwitchRow(
                    title = "Auto-follow bookmarked novels",
                    subtitle = "Track reading & library novels automatically",
                    checked = autoFollow,
                    onCheckedChange = { settings.autoFollowBookmarked.set(it) },
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Check interval",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        intervalOptions.forEach { hours ->
                            val selected = intervalHours == hours
                            Surface(
                                shape = PillShape(),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(PillShape())
                                    .clickable {
                                        settings.chapterUpdateIntervalHours.set(hours)
                                        UpdatesWorkScheduler.schedulePeriodicCheck(
                                            context = context,
                                            intervalHours = hours,
                                            wifiOnly = wifiOnly,
                                            enabled = enabled,
                                        )
                                    },
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(vertical = 8.dp),
                                ) {
                                    Text(
                                        text = "${hours}h",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            WhiteButton(
                text = stringResource(R.string.done),
                onClick = onDismiss,
            )
        },
    )
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}
