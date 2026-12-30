package com.lagradost.quicknovel.compose

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateTo
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarColors
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarDefaults.inputFieldColors
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.TopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ripple
import com.lagradost.cloudstream4.compose.glassPressScale
import com.lagradost.cloudstream4.compose.liquidGlass
import com.lagradost.quicknovel.R
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BaseSearchBar(
    modifier: Modifier = Modifier,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    textFieldState: TextFieldState = rememberTextFieldState(),
    trailingIcon: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    scrollBehavior: TopAppBarScrollBehavior,
    placeholder: String = stringResource(R.string.search_hint),
    content: @Composable ColumnScope.() -> Unit,
) {

    val glassStyle = com.lagradost.cloudstream4.compose.LocalGlassStyle.current
    val hasWallpaper = glassStyle.hasWallpaper
    val blurBoost = (glassStyle.glassBlurPercent.coerceIn(0, 100) / 100f) * 0.05f
    val headerWashAlpha = if (hasWallpaper) {
        (glassStyle.containerAlpha * 0.16f + blurBoost).coerceIn(0.08f, 0.24f)
    } else {
        (glassStyle.containerAlpha * 0.56f + blurBoost * 0.5f).coerceIn(0.32f, 0.68f)
    }
    val headerWashColor = MaterialTheme.colorScheme.background.copy(alpha = headerWashAlpha)
    CustomFlexibleTopAppBar(
        scrollBehavior = scrollBehavior,
        containerColor = headerWashColor,
    ) {
        Column(
            modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .padding(top = 6.dp)
                .semantics { isTraversalGroup = true },
        ) {
            RootBaseSearchBar(
                onQueryChange = onQueryChange,
                onSearch = onSearch,
                textFieldState = textFieldState,
                trailingIcon = trailingIcon,
                leadingIcon = leadingIcon,
                placeholder = placeholder,
                windowInsets = WindowInsets(0),
            )
            Spacer(modifier = Modifier.height(6.dp))
            content()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.onBackground.copy(
                                    alpha = if (hasWallpaper) maxOf(glassStyle.borderAlpha * 0.70f, 0.10f) else 0.10f
                                ),
                                Color.Transparent,
                            )
                        )
                    )
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RootBaseSearchBar(
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    textFieldState: TextFieldState = rememberTextFieldState(),
    trailingIcon: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    containerColor: Color = Color.Transparent,
    placeholder: String = stringResource(R.string.search_hint),
    windowInsets: WindowInsets = SearchBarDefaults.windowInsets,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val glassStyle = com.lagradost.cloudstream4.compose.LocalGlassStyle.current
    val searchShape = CircleShape
    val blurBoost = (glassStyle.glassBlurPercent.coerceIn(0, 100) / 100f) * 0.04f
    val glassAlpha = if (glassStyle.hasWallpaper) {
        (glassStyle.containerAlpha * 0.34f + blurBoost).coerceIn(0.16f, 0.42f)
    } else {
        (glassStyle.containerAlpha * 0.52f + blurBoost * 0.5f).coerceIn(0.28f, 0.62f)
    }
    SearchBar(
        windowInsets = windowInsets,
        shape = searchShape,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .semantics { traversalIndex = 0f },
        colors = SearchBarColors(
            containerColor = if (containerColor == Color.Transparent) {
                Color.Transparent
            } else {
                containerColor
            },
            dividerColor = Color.Transparent,
            inputFieldColors = inputFieldColors(
                focusedTextColor = MaterialTheme.colorScheme.onBackground,
                unfocusedTextColor = MaterialTheme.colorScheme.onBackground,
                cursorColor = MaterialTheme.colorScheme.primary,
                focusedLeadingIconColor = MaterialTheme.colorScheme.primary,
                unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                focusedTrailingIconColor = MaterialTheme.colorScheme.onBackground,
                unfocusedTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        ),
        inputField = {
            val currentQuery = textFieldState.text.toString()
            SearchBarDefaults.InputField(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(
                        shape = searchShape,
                        containerAlpha = glassAlpha,
                        borderAlpha = maxOf(glassStyle.borderAlpha, 0.20f),
                    ),
                query = currentQuery,
                onQueryChange = {
                    textFieldState.edit { replace(0, length, it) }
                    onQueryChange(textFieldState.text.toString())
                },
                onSearch = {
                    onSearch(textFieldState.text.toString())
                    expanded = false
                },
                expanded = false,
                onExpandedChange = { },
                placeholder = {
                    Text(
                        text = placeholder,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = leadingIcon,
                trailingIcon = if (currentQuery.isNotEmpty() || trailingIcon != null) {
                    {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (currentQuery.isNotEmpty()) {
                                val clearInteraction = remember { MutableInteractionSource() }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .padding(end = 4.dp)
                                        .size(32.dp)
                                        .glassPressScale(clearInteraction, pressedScale = 0.90f)
                                        .liquidGlass(shape = CircleShape)
                                        .clickable(
                                            interactionSource = clearInteraction,
                                            indication = ripple(bounded = true),
                                            onClick = {
                                                textFieldState.edit { replace(0, length, "") }
                                                onQueryChange("")
                                            },
                                        ),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.close_24px),
                                        contentDescription = "Clear search",
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            trailingIcon?.invoke()
                        }
                    }
                } else {
                    null
                }
            )
        },
        expanded = expanded,
        onExpandedChange = { expanded = it },
        content = { },
    )
}

@ExperimentalMaterial3Api
@Composable
fun CustomFlexibleTopAppBar(
    modifier: Modifier = Modifier,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    containerColor: Color = Color.Transparent,
    pinStatusBar: Boolean = true,
    content: @Composable () -> Unit,
) {
    val measuredHeightLimitRef = remember { floatArrayOf(0f) }
    SideEffect {
        val target = measuredHeightLimitRef[0]
        if (scrollBehavior != null) {
            if (scrollBehavior.state.heightOffsetLimit != target) {
                scrollBehavior.state.heightOffsetLimit = target
            }
            if (scrollBehavior.state.heightOffset < target) {
                scrollBehavior.state.heightOffset = target
            } else if (scrollBehavior.state.heightOffset > 0f) {
                scrollBehavior.state.heightOffset = 0f
            }
        }
    }

    // Set up support for resizing the top app bar when vertically dragging the bar itself.
    val appBarDragModifier = if (scrollBehavior != null && !scrollBehavior.isPinned) {
        Modifier.draggable(
            orientation = Orientation.Vertical,
            state = rememberDraggableState { delta ->
                scrollBehavior.state.heightOffset += delta
            },
            onDragStopped = { velocity ->
                settleAppBar(
                    scrollBehavior.state,
                    velocity,
                    scrollBehavior.flingAnimationSpec,
                    scrollBehavior.snapAnimationSpec
                )
            }
        )
    } else {
        Modifier
    }

    // Keep the status bar inset fixed outside the clipped collapsible layout so collapsing
    // the header never pushes search bars or chips underneath system status bar icons.
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (containerColor != Color.Transparent) Modifier.background(containerColor) else Modifier)
            .then(if (pinStatusBar) Modifier.statusBarsPadding() else Modifier)
            .clipToBounds()
            .then(appBarDragModifier),
    ) {
        Layout(
            content = content,
            modifier = Modifier
                .fillMaxWidth()
                .clipToBounds(),
            measurePolicy = { measurables, constraints ->
                val placeable = measurables.firstOrNull()?.measure(constraints.copy(minWidth = 0))
                if (placeable == null) {
                    measuredHeightLimitRef[0] = 0f
                    layout(constraints.maxWidth, 0) {}
                } else {
                    val limit = placeable.height.toFloat() * -1f
                    measuredHeightLimitRef[0] = limit
                    val rawOffset = (scrollBehavior?.state?.heightOffset ?: 0f).takeIf { it.isFinite() } ?: 0f
                    val scrollOffset = rawOffset.coerceIn(limit, 0f)
                    val height = placeable.height.toFloat() + scrollOffset
                    val layoutHeight = if (height.isFinite()) maxOf(0, height.roundToInt()) else placeable.height
                    layout(constraints.maxWidth, layoutHeight) {
                        placeable.place(0, scrollOffset.roundToInt())
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private suspend fun settleAppBar(
    state: TopAppBarState,
    velocity: Float,
    flingAnimationSpec: DecayAnimationSpec<Float>?,
    snapAnimationSpec: AnimationSpec<Float>?
): Velocity {
    // Check if the app bar is completely collapsed/expanded. If so, no need to settle the app bar,
    // and just return Zero Velocity.
    // Note that we don't check for 0f due to float precision with the collapsedFraction
    // calculation.
    if (state.collapsedFraction < 0.01f || state.collapsedFraction == 1f) {
        return Velocity.Zero
    }
    var remainingVelocity = velocity
    // In case there is an initial velocity that was left after a previous user fling, animate to
    // continue the motion to expand or collapse the app bar.
    if (flingAnimationSpec != null && abs(velocity) > 1f) {
        var lastValue = 0f
        AnimationState(
            initialValue = 0f,
            initialVelocity = velocity,
        )
            .animateDecay(flingAnimationSpec) {
                val delta = value - lastValue
                val initialHeightOffset = state.heightOffset
                state.heightOffset = initialHeightOffset + delta
                val consumed = abs(initialHeightOffset - state.heightOffset)
                lastValue = value
                remainingVelocity = this.velocity
                // avoid rounding errors and stop if anything is unconsumed
                if (abs(delta - consumed) > 0.5f) this.cancelAnimation()
            }
    }
    // Snap if animation specs were provided.
    if (snapAnimationSpec != null) {
        if (state.heightOffset < 0 &&
            state.heightOffset > state.heightOffsetLimit
        ) {
            AnimationState(initialValue = state.heightOffset).animateTo(
                if (state.collapsedFraction < 0.5f) {
                    0f
                } else {
                    state.heightOffsetLimit
                },
                animationSpec = snapAnimationSpec
            ) { state.heightOffset = value }
        }
    }

    return Velocity(0f, remainingVelocity)
}