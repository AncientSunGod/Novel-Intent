package com.lagradost.cloudstream4.compose

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class GroupedActionSlot(
    val iconRes: Int,
    val contentDescription: String,
    val onClick: () -> Unit,
    val active: Boolean = false,
    val activeDot: Boolean = false,
    val badgeText: String? = null,
    val tint: Color = Color.Unspecified,
    val overlay: @Composable (BoxScope.() -> Unit)? = null,
)

/**
 * Unified frosted action capsule replacing crowded rows of separate header icon circles.
 * Each action lives inside one clean stadium capsule divided by subtle vertical hairlines.
 */
@Composable
fun GroupedActionBar(
    actions: List<GroupedActionSlot>,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    slotWidth: Dp = 40.dp,
    frosted: Boolean = true,
) {
    if (actions.isEmpty()) return
    val glassStyle = LocalGlassStyle.current
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val capsuleModifier = if (frosted || glassStyle.hasWallpaper) {
        val alpha = if (glassStyle.hasWallpaper) {
            (glassStyle.containerAlpha * 0.60f).coerceIn(0.32f, 0.66f)
        } else {
            0.88f
        }
        Modifier.liquidGlass(
            shape = CircleShape,
            containerAlpha = alpha,
            borderAlpha = maxOf(glassStyle.borderAlpha, if (isLight) 0.14f else 0.16f),
            accentGlow = false,
        )
    } else {
        Modifier.editorialCard(shape = CircleShape, tone = 1, borderAlpha = 0.12f)
    }

    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        Row(
            modifier = modifier
                .height(height)
                .then(capsuleModifier)
                .padding(horizontal = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            actions.forEachIndexed { index, slot ->
                val interaction = remember(index, slot.contentDescription) { MutableInteractionSource() }
                val resolvedTint = when {
                    slot.tint != Color.Unspecified -> slot.tint
                    slot.active -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.84f)
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(slotWidth)
                        .fillMaxHeight()
                        .padding(vertical = 3.dp)
                        .clip(CircleShape)
                        .then(
                            if (slot.active) {
                                Modifier.background(
                                    MaterialTheme.colorScheme.primary.copy(alpha = if (isLight) 0.14f else 0.18f),
                                    CircleShape,
                                )
                            } else {
                                Modifier
                            }
                        )
                        .glassPressScale(interaction, pressedScale = 0.90f)
                        .clickable(
                            interactionSource = interaction,
                            indication = ripple(bounded = true),
                            onClick = slot.onClick,
                        ),
                ) {
                    Icon(
                        painter = painterResource(slot.iconRes),
                        contentDescription = slot.contentDescription,
                        tint = resolvedTint,
                        modifier = Modifier.size(19.dp),
                    )
                    if (slot.activeDot && slot.badgeText == null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 5.dp, end = 6.dp)
                                .size(6.5.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    } else if (!slot.badgeText.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 3.dp, end = 3.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 4.dp, vertical = 0.5.dp),
                        ) {
                            Text(
                                text = slot.badgeText,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontSize = 8.5.sp,
                                lineHeight = 9.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    slot.overlay?.invoke(this)
                }
                if (index < actions.lastIndex) {
                    Box(
                        modifier = Modifier
                            .width(0.6.dp)
                            .height(18.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)),
                    )
                }
            }
        }
    }
}

data class SegmentOption<T>(
    val value: T,
    val label: String,
    val iconRes: Int? = null,
    val badgeCount: Int? = null,
)

/**
 * Shared sliding segmented capsule control with smooth spring thumb transitions.
 * Fits cleanly inline without loose fragmented filter pills or overflowing edges.
 */
@Composable
fun <T> SegmentedControl(
    options: List<SegmentOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = false,
    height: Dp = 38.dp,
    frosted: Boolean = false,
) {
    if (options.isEmpty()) return
    val glassStyle = LocalGlassStyle.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f

    val trackMod = if (frosted || glassStyle.hasWallpaper) {
        Modifier.liquidGlass(
            shape = CircleShape,
            containerAlpha = if (glassStyle.hasWallpaper) 0.52f else 0.82f,
            borderAlpha = maxOf(glassStyle.borderAlpha, 0.14f),
            accentGlow = false,
        )
    } else {
        Modifier.recessedTrack(shape = CircleShape)
    }

    val thumbColor = if (isLight) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val thumbBorderColor = if (isLight) {
        MaterialTheme.colorScheme.onBackground.copy(alpha = 0.09f)
    } else {
        Color.White.copy(alpha = 0.16f)
    }

    if (!scrollable) {
        val selectedIdx = options.indexOfFirst { it.value == selected }.coerceAtLeast(0)
        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth()
                .height(height)
                .then(trackMod)
                .padding(3.dp),
        ) {
            val slotWidth = maxWidth / options.size.coerceAtLeast(1)
            val thumbOffset by animateDpAsState(
                targetValue = slotWidth * selectedIdx,
                animationSpec = if (glassStyle.performanceMode) {
                    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh)
                } else {
                    spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)
                },
                label = "SegmentThumbOffset",
            )
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .width(slotWidth)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(thumbColor, CircleShape)
                    .border(0.75.dp, thumbBorderColor, CircleShape),
            )
            Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                options.forEach { option ->
                    val isSelected = option.value == selected
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.onBackground
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        label = "SegmentTextColor",
                    )
                    val interaction = remember(option.label) { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                            ) {
                                if (!isSelected) {
                                    if (glassStyle.tactileResponse) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onSelect(option.value)
                                }
                            }
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        if (option.iconRes != null) {
                            Icon(
                                painter = painterResource(option.iconRes),
                                contentDescription = null,
                                tint = if (isSelected) MaterialTheme.colorScheme.primary else textColor,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = textColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (option.badgeCount != null && option.badgeCount > 0) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                        else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
                                    )
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = option.badgeCount.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else textColor,
                                )
                            }
                        }
                    }
                }
            }
        }
    } else {
        val scrollState = rememberScrollState()
        val bounds = remember(options.size) { mutableStateMapOf<Int, Pair<Float, Float>>() }
        val selectedIdx = options.indexOfFirst { it.value == selected }.coerceAtLeast(0)
        val activeBounds = bounds[selectedIdx]
        val animX by animateDpAsState(
            targetValue = with(density) { (activeBounds?.first ?: 0f).toDp() },
            animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium),
            label = "ScrollSegmentX",
        )
        val animW by animateDpAsState(
            targetValue = with(density) { (activeBounds?.second ?: 0f).toDp() },
            animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium),
            label = "ScrollSegmentW",
        )

        Box(
            modifier = modifier
                .height(height)
                .then(trackMod)
                .horizontalScroll(scrollState)
                .padding(3.dp),
        ) {
            if (activeBounds != null && animW > 0.dp) {
                Box(
                    modifier = Modifier
                        .offset(x = animX)
                        .width(animW)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(thumbColor, CircleShape)
                        .border(0.75.dp, thumbBorderColor, CircleShape),
                )
            }
            Row(
                modifier = Modifier.fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                options.forEachIndexed { idx, option ->
                    val isSelected = option.value == selected
                    val textColor = if (isSelected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
                    val interaction = remember(option.label) { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .fillMaxHeight()
                            .onGloballyPositioned { coords ->
                                bounds[idx] = coords.positionInParent().x to coords.size.width.toFloat()
                            }
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                            ) {
                                if (!isSelected) {
                                    if (glassStyle.tactileResponse) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onSelect(option.value)
                                }
                            }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (option.iconRes != null) {
                            Icon(
                                painter = painterResource(option.iconRes),
                                contentDescription = null,
                                tint = if (isSelected) MaterialTheme.colorScheme.primary else textColor,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = textColor,
                            maxLines = 1,
                            softWrap = false,
                        )
                        if (option.badgeCount != null && option.badgeCount > 0) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                        else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
                                    )
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = option.badgeCount.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else textColor,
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
fun EditorialSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    kicker: String? = null,
    countBadge: String? = null,
    trailingActionLabel: String? = null,
    onTrailingAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (!kicker.isNullOrBlank()) {
                Text(
                    text = kicker.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 1.1.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (!countBadge.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.07f))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = countBadge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (!trailingActionLabel.isNullOrBlank() && onTrailingAction != null) {
            Text(
                text = trailingActionLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onTrailingAction)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
fun GroupedInsetCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    tone: Int = 0,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .editorialCard(shape = shape, tone = tone, borderAlpha = 0.085f),
        content = content,
    )
}

@Composable
fun HairlineDivider(
    modifier: Modifier = Modifier,
    horizontalInset: Dp = 0.dp,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalInset)
            .height(0.6.dp)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f),
                        Color.Transparent,
                    )
                )
            ),
    )
}
