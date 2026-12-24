package com.lagradost.cloudstream4.compose

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.lagradost.quicknovel.R


@Composable
fun WhiteButton(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    BaseButton(
        text = text,
        onClick = onClick,
        buttonColors = Colors.whiteButton,
        modifier = modifier
    )
}

@Composable
fun BlackButton(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    BaseButton(
        text = text,
        onClick = onClick,
        buttonColors = Colors.blackButton,
        modifier = modifier
    )
}

@Composable
fun BaseButton(
    text: String, onClick: () -> Unit, buttonColors: ButtonColors,
    modifier: Modifier = Modifier,
) {
    var hasFocus by remember { mutableStateOf(false) }
    val canHaveFocus = LocalFocusOutlineDefault.current
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Button(
        onClick = onClick,
        colors = buttonColors,
        shape = PillShape(),
        interactionSource = interactionSource,
        modifier = modifier
            .glassPressScale(interactionSource, pressedScale = 0.955f)
            .onFocusChanged { newFocus ->
                hasFocus = canHaveFocus && newFocus.hasFocus
            },
        border = if (hasFocus) {
            BorderStroke(1.25.dp, MaterialTheme.colorScheme.onBackground)
        } else {
            BorderStroke(0.75.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.14f))
        }
    ) {
        AnimatedVisibility(hasFocus) {
            Icon(
                painter = painterResource(R.drawable.check_24px),
                modifier = Modifier.padding(end = 5.dp),
                contentDescription = null
            )
        }
        Text(text = text)
    }
}