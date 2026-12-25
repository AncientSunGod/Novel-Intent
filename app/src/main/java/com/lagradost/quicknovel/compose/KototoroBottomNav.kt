package com.lagradost.quicknovel.compose

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.lagradost.cloudstream4.compose.LocalGlassStyle
import com.lagradost.cloudstream4.compose.elevatedGlass
import com.lagradost.cloudstream4.compose.glassPressScale
import com.lagradost.cloudstream4.compose.interactiveFrostTouch
import com.lagradost.cloudstream4.compose.liquidGlass
import com.lagradost.cloudstream4.rememberAppSettings
import com.lagradost.quicknovel.BaseApplication.Companion.getKey
import com.lagradost.quicknovel.BaseApplication.Companion.getKeys
import com.lagradost.quicknovel.DOWNLOAD_EPUB_LAST_ACCESS
import com.lagradost.quicknovel.HISTORY_FOLDER
import com.lagradost.quicknovel.R
import com.lagradost.quicknovel.ui.common.ImmutableSearchResponse
import com.lagradost.quicknovel.util.ResultCached
import com.mihon.presentation.settings.collectAsState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.roundToInt

data class ActiveReadingSession(
    val cached: ResultCached,
    val lastChaptersRead: Int,
    val lastOpenedMs: Long,
) {
    val progressFraction: Float?
        get() {
            val total = cached.totalChapters
            return if (total > 0 && lastChaptersRead > 0) {
                (lastChaptersRead.toFloat() / total.toFloat()).coerceIn(0f, 1f)
            } else null
        }
}

object ActiveReadingSessionStore {
    private val _session = MutableStateFlow<ActiveReadingSession?>(null)
    val session: StateFlow<ActiveReadingSession?> = _session.asStateFlow()

    private val _dismissedId = MutableStateFlow<Int?>(null)
    val dismissedId: StateFlow<Int?> = _dismissedId.asStateFlow()

    fun refresh() {
        val keys = getKeys(HISTORY_FOLDER).orEmpty()
        var latest: ActiveReadingSession? = null
        for (key in keys) {
            val cached = runCatching { getKey<ResultCached>(key) }.getOrNull() ?: continue
            val openedAt = runCatching {
                getKey<Long>(DOWNLOAD_EPUB_LAST_ACCESS, cached.id.toString())
            }.getOrNull() ?: 0L
            val timestamp = maxOf(openedAt, cached.cachedTime)
            val chaptersRead = runCatching {
                ImmutableSearchResponse.lastChaptersRead(cached.name, cached.id)
            }.getOrDefault(0)
            if (latest == null || timestamp > latest.lastOpenedMs) {
                latest = ActiveReadingSession(
                    cached = cached,
                    lastChaptersRead = chaptersRead,
                    lastOpenedMs = timestamp,
                )
            }
        }
        val prevId = _session.value?.cached?.id
        _session.value = latest
        if (latest != null && latest.cached.id != prevId) {
            _dismissedId.value = null
        }
    }

    fun dismiss(id: Int) {
        _dismissedId.value = id
    }
}

data class KototoroNavItem(
    val destinationId: Int,
    val labelRes: Int,
    val iconRes: Int,
)

val KototoroNavDestinations: List<KototoroNavItem> = listOf(
    KototoroNavItem(
        destinationId = R.id.navigation_download,
        labelRes = R.string.title_download,
        iconRes = R.drawable.ic_baseline_collections_bookmark_24,
    ),
    KototoroNavItem(
        destinationId = R.id.navigation_search,
        labelRes = R.string.title_search,
        iconRes = R.drawable.search_icon,
    ),
    KototoroNavItem(
        destinationId = R.id.navigation_history,
        labelRes = R.string.title_history,
        iconRes = R.drawable.ic_baseline_history_24,
    ),
    KototoroNavItem(
        destinationId = R.id.navigation_updates,
        labelRes = R.string.title_updates,
        iconRes = R.drawable.notifications_active_24px,
    ),
    KototoroNavItem(
        destinationId = R.id.navigation_settings,
        labelRes = R.string.title_settings,
        iconRes = R.drawable.ic_outline_settings_24,
    ),
)

internal fun kototoroNavSelectedSlot(destinationId: Int?): Int {
    if (destinationId == null) return -1
    val direct = KototoroNavDestinations.indexOfFirst { it.destinationId == destinationId }
    if (direct >= 0) return direct
    return when (destinationId) {
        R.id.navigation_mainpage -> 1
        else -> -1
    }
}

internal fun kototoroNavFractionForOffset(
    offsetX: Float,
    totalWidthPx: Float,
    tabCount: Int,
): Float {
    if (tabCount <= 1 || totalWidthPx <= 0f) return 0f
    val slotWidth = totalWidthPx / tabCount.toFloat()
    val rawSlot = (offsetX / slotWidth) - 0.5f
    return rawSlot.coerceIn(0f, (tabCount - 1).toFloat())
}

internal fun kototoroNavSlotIndexForOffset(
    offsetX: Float,
    totalWidthPx: Float,
    tabCount: Int,
): Int {
    if (tabCount <= 1 || totalWidthPx <= 0f) return 0
    return kototoroNavFractionForOffset(offsetX, totalWidthPx, tabCount)
        .roundToInt()
        .coerceIn(0, tabCount - 1)
}

@Composable
fun KototoroBottomNav(
    activeDestinationId: Int?,
    onSelectDestination: (Int) -> Unit,
    modifier: Modifier = Modifier,
    unreadUpdatesCount: Int = 0,
    activeSession: ActiveReadingSession? = null,
    isMiniBarDismissed: Boolean = false,
    onDismissMiniBar: (Int) -> Unit = {},
    onOpenBook: (ActiveReadingSession) -> Unit = {},
    onResumeBook: (ActiveReadingSession) -> Unit = {},
) {
    val settings = rememberAppSettings()
    val glassStyle = LocalGlassStyle.current
    val navbarWidthDp by settings.ui.navbarWidthDp.collectAsState()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    val items = KototoroNavDestinations
    val settledSlot = kototoroNavSelectedSlot(activeDestinationId)
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f

    val activeColor = if (glassStyle.navSelectedColor != Color.Unspecified) {
        glassStyle.navSelectedColor
    } else {
        MaterialTheme.colorScheme.primary
    }
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f)

    val dockShape = CircleShape
    val pillShape = CircleShape

    val blurBoost = (glassStyle.glassBlurPercent.coerceIn(0, 100) / 100f) * 0.04f
    val dockAlpha = if (glassStyle.hasWallpaper) {
        (0.76f + glassStyle.containerAlpha * 0.14f + blurBoost).coerceIn(0.78f, 0.92f)
    } else {
        (0.90f + glassStyle.containerAlpha * 0.06f + blurBoost).coerceIn(0.92f, 0.97f)
    }
    val scrimColor = MaterialTheme.colorScheme.background

    val widthModifier = if (navbarWidthDp >= 415) {
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
    } else {
        Modifier
            .widthIn(max = navbarWidthDp.dp)
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
    }

    val showMiniBar = activeSession != null &&
        !isMiniBarDismissed &&
        activeDestinationId != R.id.navigation_settings

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        scrimColor.copy(alpha = if (glassStyle.hasWallpaper) 0.42f else 0.72f),
                        scrimColor.copy(alpha = if (glassStyle.hasWallpaper) 0.62f else 0.92f),
                    )
                )
            )
            .navigationBarsPadding()
            .padding(top = 12.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        AnimatedVisibility(
            visible = showMiniBar,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
        ) {
            if (activeSession != null) {
                CurrentlyReadingMiniBar(
                    session = activeSession,
                    accentColor = activeColor,
                    onOpen = { onOpenBook(activeSession) },
                    onResume = { onResumeBook(activeSession) },
                    onDismiss = { onDismissMiniBar(activeSession.cached.id) },
                    modifier = widthModifier,
                )
            }
        }

        BoxWithConstraints(
            modifier = widthModifier
                .height(60.dp)
                .liquidGlass(
                    shape = dockShape,
                    containerAlpha = dockAlpha,
                    tint = Color.Unspecified,
                    borderAlpha = maxOf(glassStyle.borderAlpha, if (isLight) 0.12f else 0.14f),
                    accentGlow = false,
                )
                .interactiveFrostTouch(shape = dockShape),
        ) {
            val totalWidthPx = with(density) { maxWidth.toPx() }
            val slotWidthDp = maxWidth / items.size
            val slotWidthPx = totalWidthPx / items.size

            var isDragging by remember { mutableStateOf(false) }
            var dragX by remember { mutableFloatStateOf(0f) }
            var dragFraction by remember { mutableFloatStateOf(settledSlot.coerceAtLeast(0).toFloat()) }
            var lastHapticSlot by remember { mutableIntStateOf(settledSlot.coerceAtLeast(0)) }

            val targetFraction = if (isDragging) {
                dragFraction
            } else {
                settledSlot.coerceAtLeast(0).toFloat()
            }

            val animatedFraction by animateFloatAsState(
                targetValue = targetFraction,
                animationSpec = if (isDragging || glassStyle.performanceMode) {
                    spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessHigh,
                    )
                } else {
                    spring(
                        dampingRatio = 0.80f,
                        stiffness = Spring.StiffnessMediumLow,
                    )
                },
                label = "KototoroNavPillFraction",
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(items.size, totalWidthPx, glassStyle.tactileResponse) {
                        detectHorizontalDragGestures(
                            onDragStart = { startOffset ->
                                dragX = startOffset.x.coerceIn(0f, totalWidthPx)
                                val nextFraction = kototoroNavFractionForOffset(
                                    offsetX = dragX,
                                    totalWidthPx = totalWidthPx,
                                    tabCount = items.size,
                                )
                                dragFraction = nextFraction
                                isDragging = true
                                val slot = nextFraction.roundToInt().coerceIn(0, items.lastIndex)
                                if (slot != lastHapticSlot) {
                                    lastHapticSlot = slot
                                    if (glassStyle.tactileResponse) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                dragX = (dragX + dragAmount).coerceIn(0f, totalWidthPx)
                                val nextFraction = kototoroNavFractionForOffset(
                                    offsetX = dragX,
                                    totalWidthPx = totalWidthPx,
                                    tabCount = items.size,
                                )
                                dragFraction = nextFraction
                                val slot = nextFraction.roundToInt().coerceIn(0, items.lastIndex)
                                if (slot != lastHapticSlot) {
                                    lastHapticSlot = slot
                                    if (glassStyle.tactileResponse) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            },
                            onDragEnd = {
                                val targetIndex = dragFraction.roundToInt().coerceIn(0, items.lastIndex)
                                isDragging = false
                                lastHapticSlot = targetIndex
                                onSelectDestination(items[targetIndex].destinationId)
                            },
                            onDragCancel = {
                                isDragging = false
                            },
                        )
                    },
            ) {
                if (isDragging || settledSlot >= 0) {
                    val horizontalInsetPx = with(density) { 4.dp.toPx() }
                    val pillLiftScale by animateFloatAsState(
                        targetValue = if (isDragging && !glassStyle.performanceMode) 1.04f else 1f,
                        animationSpec = spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMedium),
                        label = "KototoroNavPillLift",
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset {
                                IntOffset(
                                    x = (animatedFraction * slotWidthPx + horizontalInsetPx).roundToInt(),
                                    y = 0,
                                )
                            }
                            .width((slotWidthDp - 8.dp).coerceAtLeast(40.dp))
                            .height(48.dp)
                            .graphicsLayer {
                                scaleX = pillLiftScale
                                scaleY = pillLiftScale
                                translationY = if (isDragging && !glassStyle.performanceMode) -1.dp.toPx() else 0f
                            }
                            .clip(pillShape)
                            .background(
                                activeColor.copy(alpha = if (isDragging) 0.22f else if (isLight) 0.13f else 0.18f)
                            )
                            .border(
                                width = 0.75.dp,
                                color = if (isDragging) {
                                    activeColor.copy(alpha = 0.42f)
                                } else {
                                    Color.White.copy(alpha = if (isLight) 0.28f else 0.12f)
                                },
                                shape = pillShape,
                            ),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.forEachIndexed { index, item ->
                        val proximity = if (isDragging || settledSlot >= 0) {
                            (1f - abs(animatedFraction - index)).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        val tint = lerp(inactiveColor, activeColor, proximity)
                        val interactionSource = remember { MutableInteractionSource() }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                ) {
                                    if (glassStyle.tactileResponse) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    lastHapticSlot = index
                                    onSelectDestination(item.destinationId)
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(item.iconRes),
                                    contentDescription = stringResource(item.labelRes),
                                    tint = tint,
                                    modifier = Modifier
                                        .size(19.5.dp)
                                        .graphicsLayer {
                                            val s = 1f + 0.08f * proximity
                                            scaleX = s
                                            scaleY = s
                                            translationY = -1.dp.toPx() * proximity
                                        },
                                )
                                if (item.destinationId == R.id.navigation_updates && unreadUpdatesCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = 7.dp, y = (-3).dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.error)
                                            .border(
                                                width = 1.dp,
                                                color = MaterialTheme.colorScheme.surfaceContainer,
                                                shape = CircleShape,
                                            )
                                            .padding(horizontal = 4.dp, vertical = 0.5.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = if (unreadUpdatesCount > 99) "99+" else unreadUpdatesCount.toString(),
                                            color = MaterialTheme.colorScheme.onError,
                                            fontSize = 7.5.sp,
                                            lineHeight = 8.5.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(item.labelRes),
                                color = tint,
                                fontSize = 10.sp,
                                lineHeight = 11.5.sp,
                                fontWeight = if (proximity > 0.5f) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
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
private fun CurrentlyReadingMiniBar(
    session: ActiveReadingSession,
    accentColor: Color,
    onOpen: () -> Unit,
    onResume: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val openInteraction = remember { MutableInteractionSource() }
    val playInteraction = remember { MutableInteractionSource() }
    val closeInteraction = remember { MutableInteractionSource() }
    val barShape = RoundedCornerShape(18.dp)
    val posterUrl = session.cached.poster
    val progress = session.progressFraction

    val glassStyle = LocalGlassStyle.current
    val miniBarAlpha = if (glassStyle.hasWallpaper) 0.84f else 0.94f

    Row(
        modifier = modifier
            .height(50.dp)
            .glassPressScale(openInteraction, pressedScale = 0.985f)
            .liquidGlass(
                shape = barShape,
                containerAlpha = miniBarAlpha,
                borderAlpha = maxOf(glassStyle.borderAlpha, 0.12f),
                accentGlow = false,
            )
            .clickable(
                interactionSource = openInteraction,
                indication = ripple(bounded = true),
                onClick = onOpen,
            )
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(
            modifier = Modifier
                .size(width = 28.dp, height = 38.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .border(0.6.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(7.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (!posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = remember(posterUrl) {
                        ImageRequest.Builder(context)
                            .data(posterUrl)
                            .crossfade(true)
                            .build()
                    },
                    contentDescription = session.cached.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.book_2_24px),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = session.cached.name,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subText = buildString {
                if (session.lastChaptersRead > 0) {
                    append("Ch. ${session.lastChaptersRead}")
                    if (session.cached.totalChapters > 0) {
                        append("/${session.cached.totalChapters}")
                    }
                    append(" • ")
                }
                append(session.cached.apiName)
            }
            Text(
                text = subText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (progress != null && progress > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.10f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(accentColor),
                    )
                }
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(32.dp)
                .glassPressScale(playInteraction, pressedScale = 0.90f)
                .clip(CircleShape)
                .background(accentColor)
                .clickable(
                    interactionSource = playInteraction,
                    indication = ripple(bounded = true),
                    onClick = onResume,
                ),
        ) {
            Icon(
                painter = painterResource(R.drawable.play_arrow_24px),
                contentDescription = stringResource(R.string.resume_reading),
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(18.dp),
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(26.dp)
                .glassPressScale(closeInteraction, pressedScale = 0.90f)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.06f))
                .clickable(
                    interactionSource = closeInteraction,
                    indication = ripple(bounded = true),
                    onClick = onDismiss,
                ),
        ) {
            Icon(
                painter = painterResource(R.drawable.close_24px),
                contentDescription = stringResource(R.string.close),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}
