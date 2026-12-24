package com.lagradost.cloudstream4.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusRequester.Companion.FocusRequesterFactory.component1
import androidx.compose.ui.focus.FocusRequester.Companion.FocusRequesterFactory.component2
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.lagradost.quicknovel.R
import com.mihon.material.padding

@Composable
fun ActionDialog(
    title: String,
    text: String,
    icon: Painter? = null,

    confirmText: String,
    dismissText: String,

    dismiss: () -> Unit,
    confirm: () -> Unit
) {
    val dialogShape = GlassCardShape()
    val glassStyle = LocalGlassStyle.current
    EnableDialogWindowBlur()
    AlertDialog(
        containerColor = crystalDialogContainerColor(),
        shape = dialogShape,
        modifier = Modifier.liquidGlass(
            shape = dialogShape,
            borderAlpha = maxOf(glassStyle.borderAlpha * 1.15f, 0.16f),
            accentGlow = true,
        ),
        onDismissRequest = dismiss,
        title = {
            if (icon == null) {
                Text(text = title, fontWeight = FontWeight.Bold)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = icon,
                            modifier = Modifier.size(22.dp),
                            tint = MaterialTheme.colorScheme.primary,
                            contentDescription = null,
                        )
                    }
                    Spacer(modifier = Modifier.size(MaterialTheme.padding.medium))
                    Text(text = title, fontWeight = FontWeight.Bold)
                }
            }
        },
        text = { Text(text = text) },
        confirmButton = {
            WhiteButton(text = confirmText, onClick = confirm)
        },
        dismissButton = {
            BlackButton(text = dismissText, onClick = dismiss)
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SingleSelectDialog(
    modifier: Modifier = Modifier,
    shape: Shape = GlassCardShape(),
    containerColor: Color = crystalDialogContainerColor(),
    iconContentColor: Color = AlertDialogDefaults.iconContentColor,
    tonalElevation: Dp = 0.dp,
    icon: @Composable (() -> Unit)? = null,
    title: String? = null,
    properties: DialogProperties = DialogProperties(),
    /* visual */
    entries: List<String>,
    /* Selected keys used in entries */
    selectedIndex: Int,
    confirmText: String? = null,
    dismissText: String? = null,
    dismiss: () -> Unit,
    confirm: (Int) -> Unit
) {
    SingleSelectDialog(
        modifier = modifier,
        shape = shape,
        containerColor = containerColor,
        iconContentColor = iconContentColor,
        tonalElevation = tonalElevation,
        icon = icon,
        title = title,
        properties = properties,
        entries = entries.mapIndexed { index, string -> index to string }.associate { it },
        selectedKey = selectedIndex,
        confirmText = confirmText,
        dismissText = dismissText,
        dismiss = dismiss,
        confirm = confirm,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> SingleSelectDialog(
    modifier: Modifier = Modifier,
    shape: Shape = GlassCardShape(),
    containerColor: Color = crystalDialogContainerColor(),
    iconContentColor: Color = AlertDialogDefaults.iconContentColor,
    tonalElevation: Dp = 0.dp,
    icon: @Composable (() -> Unit)? = null,
    title: String? = null,
    properties: DialogProperties = DialogProperties(),
    /* key - visual */
    entries: Map<out T, String>,
    /* Selected keys used in entries */
    selectedKey: T,
    confirmText: String? = null,
    dismissText: String? = null,
    dismiss: () -> Unit,
    confirm: (T) -> Unit,
    iconProvider: (@Composable (key: T, value: String) -> Unit)? = null
) {
    var selected by remember { mutableStateOf(selectedKey) }
    val selectedPainter = painterResource(R.drawable.check_24px)
    val (dismissFocus, confirmFocus) = remember { FocusRequester.createRefs() }
    val glassStyle = LocalGlassStyle.current

    EnableDialogWindowBlur()
    AlertDialog(
        properties = properties,
        tonalElevation = tonalElevation,
        modifier = modifier.liquidGlass(
            shape = shape,
            borderAlpha = maxOf(glassStyle.borderAlpha * 1.15f, 0.16f),
            accentGlow = true,
        ),
        icon = icon,
        shape = shape,
        iconContentColor = iconContentColor,
        containerColor = containerColor,
        onDismissRequest = dismiss,
        title = title?.let { { Text(text = it, fontWeight = FontWeight.Bold) } },
        text = {
            LazyColumn(
                contentPadding = PaddingValues(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                entries.forEach { (key, value) ->
                    item(key = key) {
                        val isSelected = selected == key
                        SingleSelectionItem(
                            isSelected = isSelected,
                            key = key,
                            text = value,
                            iconProvider = iconProvider,
                            selectedPainter = selectedPainter,
                            modifier = Modifier.focusProperties {
                                start = dismissFocus
                                end = confirmFocus
                            }) {
                            if (confirmText == null) {
                                confirm(key)
                            } else {
                                selected = key
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (confirmText != null) {
                WhiteButton(
                    text = confirmText,
                    onClick = { confirm(selected) },
                    modifier = Modifier.focusRequester(confirmFocus)
                )
            }
        },
        dismissButton = {
            if (dismissText != null) {
                BlackButton(
                    text = dismissText,
                    onClick = dismiss,
                    modifier = Modifier.focusRequester(dismissFocus)
                )
            }
        }
    )
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> SinglePairSelectDialog(
    modifier: Modifier = Modifier,
    shape: Shape = GlassCardShape(),
    containerColor: Color = crystalDialogContainerColor(),
    iconContentColor: Color = AlertDialogDefaults.iconContentColor,
    tonalElevation: Dp = 0.dp,
    icon: @Composable (() -> Unit)? = null,
    title: String? = null,
    properties: DialogProperties = DialogProperties(),
    /* key - visual */
    entries: Map<Pair<T, T>, String>,
    /* Selected keys used in entries */
    selectedKey: T,
    confirmText: String? = null,
    dismissText: String? = null,
    dismiss: () -> Unit,
    confirm: (T) -> Unit,
    iconProvider: (@Composable (key: T, value: String) -> Unit)? = null
) {
    val selected = remember { mutableStateOf(selectedKey) }
    val glassStyle = LocalGlassStyle.current

    EnableDialogWindowBlur()
    AlertDialog(
        properties = properties,
        tonalElevation = tonalElevation,
        modifier = modifier.liquidGlass(
            shape = shape,
            borderAlpha = maxOf(glassStyle.borderAlpha * 1.15f, 0.16f),
            accentGlow = true,
        ),
        icon = icon,
        shape = shape,
        iconContentColor = iconContentColor,
        containerColor = containerColor,
        onDismissRequest = dismiss,
        title = title?.let { { Text(text = it, fontWeight = FontWeight.Bold) } },
        text = {
            LazyColumn(
                contentPadding = PaddingValues(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                entries.forEach { (keyPair, value) ->
                    item(key = keyPair) {
                        val (a, b) = keyPair
                        val isSelected = selected.value == a || selected.value == b

                        val painter = if (a == b) {
                            R.drawable.ic_baseline_check_24_listview
                        } else if (selected.value == a) {
                            R.drawable.ic_baseline_arrow_downward_24
                        } else {
                            R.drawable.ic_baseline_arrow_upward_24
                        }

                        val nextKey = if (selected.value != a) a else b
                        SingleSelectionItem(
                            isSelected = isSelected,
                            key = nextKey,
                            text = value,
                            iconProvider = iconProvider,
                            selectedPainter = painterResource(painter)
                        ) {
                            if (confirmText == null) {
                                confirm(nextKey)
                            } else {
                                selected.value = nextKey
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (confirmText != null) {
                WhiteButton(
                    onClick = {
                        confirm(selected.value)
                    },
                    text = confirmText,
                )
            }
        },
        dismissButton = {
            if (dismissText != null) {
                BlackButton(
                    text = dismissText,
                    onClick = dismiss
                )
            }
        }
    )
}

@Composable
fun <T> SingleSelectionItem(
    isSelected: Boolean,
    key: T,
    text: String,
    modifier: Modifier = Modifier,
    iconProvider: (@Composable (key: T, value: String) -> Unit)? = null,
    selectedPainter: Painter,
    onClick: () -> Unit,
) {
    val pillShape = OvalRowShape(22.dp)
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .glassPressScale(interactionSource, pressedScale = 0.975f)
            .liquidGlass(
                shape = pillShape,
                containerAlpha = if (isSelected) 0.28f else 0.56f,
                borderAlpha = if (isSelected) 0.42f else maxOf(LocalGlassStyle.current.borderAlpha, 0.12f),
                accentGlow = isSelected,
            )
            .background(
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                } else {
                    Color.Transparent
                },
                shape = pillShape,
            )
            .interactiveFrostTouch(shape = pillShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(
                    if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                    else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.06f)
                )
                .border(
                    width = 0.75.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.48f)
                    else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.10f),
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (isSelected) {
                Icon(
                    painter = selectedPainter,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        iconProvider?.invoke(key, text)
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (isSelected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> MultiSelectDialog(
    modifier: Modifier = Modifier,
    shape: Shape = GlassCardShape(),
    containerColor: Color = crystalDialogContainerColor(),
    iconContentColor: Color = AlertDialogDefaults.iconContentColor,
    tonalElevation: Dp = 0.dp,
    icon: @Composable (() -> Unit)? = null,
    title: String? = null,
    properties: DialogProperties = DialogProperties(),
    /* key - visual */
    entries: Map<out T, String>,
    /* Selected keys used in entries */
    selectedKeys: Set<T>,
    confirmText: String? = null,
    dismissText: String? = null,
    dismiss: () -> Unit,
    confirm: (Set<T>) -> Unit,
    iconProvider: (@Composable (key: T, value: String) -> Unit)? = null
) {
    val selected = remember {
        entries.keys
            .filter { selectedKeys.contains(it) }
            .toMutableStateList()
    }

    val selectedPainter = painterResource(R.drawable.check_24px)
    val (dismissFocus, confirmFocus) = remember { FocusRequester.createRefs() }
    val glassStyle = LocalGlassStyle.current

    EnableDialogWindowBlur()
    AlertDialog(
        properties = properties,
        tonalElevation = tonalElevation,
        modifier = modifier.liquidGlass(
            shape = shape,
            borderAlpha = maxOf(glassStyle.borderAlpha * 1.15f, 0.16f),
            accentGlow = true,
        ),
        icon = icon,
        shape = shape,
        iconContentColor = iconContentColor,
        containerColor = containerColor,
        onDismissRequest = {
            if (confirmText == null) {
                confirm(selected.toSet())
            } else {
                dismiss()
            }
        },
        title = title?.let { { Text(text = it, fontWeight = FontWeight.Bold) } },
        text = {
            LazyColumn(
                contentPadding = PaddingValues(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                entries.forEach { (key, value) ->
                    item(key = key) {
                        val isSelected = selected.contains(key)
                        SingleSelectionItem(
                            isSelected = isSelected,
                            key = key,
                            text = value,
                            iconProvider = iconProvider,
                            selectedPainter = selectedPainter,
                            modifier = Modifier.focusProperties {
                                start = dismissFocus
                                end = confirmFocus
                            }
                        ) {
                            if (isSelected) {
                                selected.remove(key)
                            } else {
                                selected.add(key)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (confirmText != null) {
                WhiteButton(
                    onClick = {
                        confirm(selected.toSet())
                    },
                    text = confirmText,
                    modifier = Modifier.focusRequester(confirmFocus)
                )
            }
        },
        dismissButton = {
            if (dismissText != null) {
                BlackButton(
                    onClick = dismiss,
                    text = dismissText,
                    modifier = Modifier.focusRequester(dismissFocus)
                )
            }
        }
    )
}