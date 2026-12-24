package com.mihon.presentation.settings.widget

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.EnableDialogWindowBlur
import com.lagradost.cloudstream4.compose.GlassCardShape
import com.lagradost.cloudstream4.compose.LocalGlassStyle
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.compose.crystalDialogContainerColor
import com.lagradost.cloudstream4.compose.glassPressScale
import com.lagradost.cloudstream4.compose.interactiveFrostTouch
import com.lagradost.cloudstream4.compose.liquidGlass
import com.lagradost.quicknovel.R
import kotlinx.coroutines.launch

@Composable
fun EditTextPreferenceWidget(
    title: String,
    subtitle: String?,
    icon: Painter?,
    value: String,
    onConfirm: suspend (String) -> Boolean,
) {
    var isDialogShown by remember { mutableStateOf(false) }

    TextPreferenceWidget(
        title = title,
        subtitle = subtitle?.format(value),
        icon = icon,
        onPreferenceClick = { isDialogShown = true },
    )

    if (isDialogShown) {
        val scope = rememberCoroutineScope()
        val onDismissRequest = { isDialogShown = false }
        var textFieldValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
            mutableStateOf(TextFieldValue(value))
        }
        val glassStyle = LocalGlassStyle.current
        val dialogShape = GlassCardShape()
        EnableDialogWindowBlur()
        AlertDialog(
            onDismissRequest = onDismissRequest,
            containerColor = crystalDialogContainerColor(),
            shape = dialogShape,
            modifier = Modifier.liquidGlass(
                shape = dialogShape,
                borderAlpha = (glassStyle.borderAlpha * 1.15f).coerceAtLeast(0.16f),
                accentGlow = true,
            ),
            title = { Text(text = title, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = textFieldValue,
                    onValueChange = { textFieldValue = it },
                    shape = CircleShape,
                    trailingIcon = {
                        if (textFieldValue.text.isBlank()) {
                            Icon(painter = painterResource(R.drawable.error_24px), contentDescription = null)
                        } else {
                            val clearInteraction = remember { MutableInteractionSource() }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .size(30.dp)
                                    .glassPressScale(clearInteraction, pressedScale = 0.88f)
                                    .clip(CircleShape)
                                    .liquidGlass(shape = CircleShape)
                                    .interactiveFrostTouch(shape = CircleShape)
                                    .clickable(
                                        interactionSource = clearInteraction,
                                        indication = ripple(),
                                        onClick = { textFieldValue = TextFieldValue("") },
                                    ),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.cancel_24px),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    },
                    isError = textFieldValue.text.isBlank(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            properties = DialogProperties(
                usePlatformDefaultWidth = true,
            ),
            confirmButton = {
                if (textFieldValue.text != value && textFieldValue.text.isNotBlank()) {
                    WhiteButton(
                        text = stringResource(R.string.ok),
                        onClick = {
                            scope.launch {
                                if (onConfirm(textFieldValue.text)) {
                                    onDismissRequest()
                                }
                            }
                        },
                    )
                }
            },
            dismissButton = {
                BlackButton(
                    text = stringResource(R.string.cancel),
                    onClick = onDismissRequest,
                )
            },
        )
    }
}
