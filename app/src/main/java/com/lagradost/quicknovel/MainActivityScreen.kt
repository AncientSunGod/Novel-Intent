package com.lagradost.quicknovel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.compose.editorialCard
import com.lagradost.cloudstream4.compose.glassPressScale
import com.lagradost.cloudstream4.compose.recessedTrack
import com.lagradost.cloudstream4.compose.rounded
import com.lagradost.cloudstream4.theme.CloudStreamPreviewTheme
import com.lagradost.quicknovel.MainActivity.Companion.loadResult
import com.lagradost.quicknovel.MainActivityScreen.InnerContent
import com.lagradost.quicknovel.downloader.BookDownloadStatus
import com.lagradost.quicknovel.providers.RoyalRoadProvider
import com.lagradost.quicknovel.ui.ReadType
import com.lagradost.quicknovel.ui.common.ImmutableSearchResponse
import com.lagradost.quicknovel.ui.common.LoadingButton
import com.lagradost.quicknovel.ui.common.LoadingLine
import com.lagradost.quicknovel.ui.common.SearchResponseAction
import com.lagradost.quicknovel.ui.common.SearchResponseOperation
import com.lagradost.quicknovel.ui.common.html
import com.lagradost.quicknovel.ui.common.loading
import com.lagradost.quicknovel.ui.result.ResultPageAction
import com.lagradost.quicknovel.ui.result.ResultScreen
import com.lagradost.quicknovel.ui.result.ResultScreen.IconTextButton2
import com.lagradost.quicknovel.ui.result.ResultState
import com.lagradost.quicknovel.ui.txt
import com.lagradost.quicknovel.util.AppUtils.openInBrowser
import com.lagradost.quicknovel.util.SettingsHelper.getRating
import com.lagradost.quicknovel.util.UIHelper.clipboardHelper
import com.mihon.material.padding
import kotlinx.coroutines.launch

private fun Throwable.getStackTracePretty(showMessage: Boolean = true): String {
    val prefix = if (showMessage) this.message?.let { "$it\n" } ?: "" else ""
    return prefix + this.stackTraceToString()
        .lines()
        .mapNotNull { line ->
            val trimmed = line.trim()
            if (!trimmed.startsWith("at ")) return@mapNotNull null
            Regex("""\(([^)]+)\)$""").find(trimmed)?.groupValues?.get(1)
                ?.replace(":", " ")
        }
        .joinToString("\n")
}

object MainActivityScreen {
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun Content(
        state: ResultState,
        onAction: (ResultPageAction) -> Unit,
        onDismissRequest: () -> Unit = {},
    ) {
        val sheetState = rememberModalBottomSheetState()
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onBackground,
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp, bottom = 4.dp)
                        .size(width = 38.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f))
                )
            },
            sheetState = sheetState,
        ) {
            val scope = rememberCoroutineScope()
            InnerContent(state = state, onAction = onAction, onDismissRequest = {
                scope.launch {
                    sheetState.hide()
                    onDismissRequest()
                }
            })
        }
    }

    @Composable
    fun InnerContent(
        state: ResultState,
        onAction: (ResultPageAction) -> Unit,
        onDismissRequest: () -> Unit = {},
    ) {
        val innerPadding = PaddingValues(
            all = MaterialTheme.padding.large
        )
        if (state.loadingResponse) {
            LoadingScreen(
                innerPadding = innerPadding
            )
        } else if (state.responseError != null) {
            ErrorScreen(
                error = state.responseError,
                innerPadding = innerPadding,
                onAction = onAction,
                url = state.loadUrl
            )
        } else {
            ResultScreenImpl(
                state = state,
                onAction = onAction,
                onDismissRequest = onDismissRequest
            )
        }
    }

    @Composable
    fun ErrorScreen(
        innerPadding: PaddingValues,
        error: Throwable,
        onAction: (ResultPageAction) -> Unit,
        url: String,
    ) {
        var descriptionDialogShown by remember { mutableStateOf(false) }

        val message = error.getStackTracePretty()
        val title = error.message ?: stringResource(R.string.error_loading)
        if (descriptionDialogShown) {
            AlertDialog(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, onDismissRequest = {
                descriptionDialogShown = false
            }, title = {
                Text(text = title)
            }, text = {
                Text(
                    text = error.getStackTracePretty(),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
            }, confirmButton = {
                WhiteButton(text = stringResource(R.string.copylog), onClick = {
                    clipboardHelper(
                        txt("Logcat"), message
                    )
                })
            }, dismissButton = {
                BlackButton(text = stringResource(R.string.close), onClick = {
                    descriptionDialogShown = false
                })
            })
        }

        Column(
            modifier = Modifier
                .padding(top = 8.dp, bottom = 18.dp)
                .navigationBarsPadding(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium),
                modifier = Modifier.padding(horizontal = MaterialTheme.padding.large)
            ) {
                Icon(painter = painterResource(R.drawable.warning), contentDescription = null)
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 2
                )
            }

            Spacer(modifier = Modifier.height(MaterialTheme.padding.medium))

            val context = LocalContext.current
            val cfChallenge = remember(error) {
                com.lagradost.quicknovel.network.CloudflareChallengeManager.findCloudflareChallenge(error)
            }
            val modifier = Modifier.padding(horizontal = MaterialTheme.padding.medium)

            if (cfChallenge != null) {
                IconTextButton2(
                    modifier = modifier,
                    onClick = {
                        com.lagradost.quicknovel.network.CloudflareChallengeManager.launchVerification(
                            context,
                            cfChallenge.url.ifBlank { url },
                        ) {
                            onAction(ResultPageAction.Reload)
                        }
                    },
                    icon = painterResource(R.drawable.ic_baseline_public_24),
                    text = stringResource(R.string.open_verification),
                )
            }
            IconTextButton2(
                modifier = modifier,
                onClick = {
                    openInBrowser(url)
                },
                icon = painterResource(R.drawable.ic_baseline_public_24),
                text = stringResource(R.string.open_in_browser),
            )
            IconTextButton2(
                modifier = modifier,
                onClick = {
                    onAction(ResultPageAction.Reload)
                },
                icon = painterResource(R.drawable.refresh),
                text = stringResource(R.string.reload_error),
            )
            IconTextButton2(
                modifier = modifier,
                onClick = {
                    descriptionDialogShown = true
                },
                icon = painterResource(R.drawable.info_24px),
                text = stringResource(R.string.more_info),
            )
        }
    }

    @Composable
    fun LoadingScreen(innerPadding: PaddingValues) {
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 66.dp, height = 98.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .loading()
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(
                        space = MaterialTheme.padding.small,
                        alignment = Alignment.CenterVertically
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LoadingLine()
                    LoadingLine(0.65f)
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium)
            ) {
                LoadingLine()
                LoadingLine()
                LoadingLine(0.7f)

                LoadingButton()
                LoadingButton()
            }
        }
    }

    @Composable
    fun ResultScreenImpl(
        state: ResultState,
        onAction: (ResultPageAction) -> Unit,
        onDismissRequest: () -> Unit
    ) {
        state.dialog?.let { dialog ->
            ResultScreen.ResultScreenDialog(dialog = dialog, onAction = onAction)
        }
        val response = state.response ?: return

        var descriptionDialogShown by remember { mutableStateOf(false) }
        if (descriptionDialogShown && response.synopsis != null) {
            AlertDialog(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                properties = DialogProperties(usePlatformDefaultWidth = false),
                onDismissRequest = {
                    descriptionDialogShown = false
                },
                title = {
                    Text(text = response.name, fontWeight = FontWeight.Bold)
                },
                text = {
                    Text(
                        color = MaterialTheme.colorScheme.onSurface,
                        text = response.synopsis.html(),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    )
                },
                confirmButton = {},
                dismissButton = {})
        }

        val copyContext = LocalContext.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row: poster + editorial title + inline badges + copy button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                val posterShape = RoundedCornerShape(12.dp)
                AsyncImage(
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 68.dp, height = 102.dp)
                        .clip(posterShape)
                        .border(
                            0.8.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                            posterShape,
                        )
                        .clickable {
                            loadResult(url = response.url, apiName = response.apiName)
                            onDismissRequest()
                        },
                    model = response.imageRequest(),
                    contentDescription = stringResource(R.string.poster_descript),
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 90.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = {
                            loadResult(url = response.url, apiName = response.apiName)
                            onDismissRequest()
                        })
                        .padding(vertical = 4.dp),
                ) {
                    Text(
                        text = response.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        overflow = TextOverflow.Ellipsis,
                        maxLines = 2
                    )
                    Text(
                        text = (response.author?.takeIf { it.isNotBlank() }?.let { "$it · " } ?: "") + response.apiName,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    val chapters = response.chapters
                    val showChapters = chapters != null && chapters > 1
                    if (response.rating != null || showChapters) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (response.rating != null) {
                                Text(
                                    text = copyContext.getRating(response.rating),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .recessedTrack(CircleShape)
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                            if (showChapters) {
                                Text(
                                    text = "$chapters " + stringResource(R.string.chapters),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .recessedTrack(CircleShape)
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .recessedTrack(CircleShape)
                        .clickable {
                            com.lagradost.quicknovel.util.UIHelper.copyNovelTitle(
                                copyContext,
                                response.name,
                            )
                        },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_baseline_content_copy_24),
                        contentDescription = stringResource(R.string.copy_novel_name),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }

            if (!response.synopsis.isNullOrBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .editorialCard(shape = RoundedCornerShape(18.dp), tone = 1)
                        .clickable { descriptionDialogShown = true }
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "SYNOPSIS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.1.sp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = response.synopsis.html(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Primary Reading CTA
            Button(
                onClick = {
                    onAction(
                        ResultPageAction.ResultAction(
                            SearchResponseAction(
                                response = response,
                                operation = SearchResponseOperation.Stream
                            )
                        )
                    )
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                if (response.generating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.play_circle),
                        contentDescription = null,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (response.isImported) stringResource(R.string.read) else stringResource(R.string.stream_read),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            // Grouped secondary action bar
            val dlInfo = when {
                response.downloadState != null && (!response.downloadState.downloadedChapters.isEmpty || response.downloadState.downloadStatus != BookDownloadStatus.Idle) -> {
                    Triple(
                        SearchResponseOperation.AskDelete,
                        R.string.delete,
                        R.drawable.delete_sweep
                    )
                }

                else -> {
                    Triple(
                        SearchResponseOperation.Download,
                        R.string.download,
                        R.drawable.arrow_circle_down_24px
                    )
                }
            }
            val isDownloading = response.downloadState?.downloadStatus == BookDownloadStatus.Pending
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .editorialCard(shape = RoundedCornerShape(18.dp), tone = 1)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            ) {
                val isBookmarked = state.bookmark != ReadType.NONE
                SheetUtilityAction(
                    icon = if (!isBookmarked) R.drawable.bookmark_add else R.drawable.bookmark_added,
                    label = stringResource(if (!isBookmarked) R.string.bookmark else state.bookmark.stringRes),
                    isAccent = isBookmarked,
                    onClick = { onAction(ResultPageAction.OpenBookmark) },
                    modifier = Modifier.weight(1f),
                )
                if (!response.isImported) {
                    SheetUtilityAction(
                        icon = R.drawable.info_24px,
                        label = stringResource(R.string.more_info),
                        isAccent = false,
                        onClick = {
                            loadResult(url = response.url, apiName = response.apiName)
                            onDismissRequest()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                SheetUtilityAction(
                    icon = dlInfo.third,
                    label = if (isDownloading) stringResource(R.string.loading) else stringResource(dlInfo.second),
                    isAccent = false,
                    onClick = {
                        onAction(
                            ResultPageAction.ResultAction(
                                SearchResponseAction(
                                    response = response,
                                    operation = dlInfo.first
                                )
                            )
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    @Composable
    private fun SheetUtilityAction(
        icon: Int,
        label: String,
        isAccent: Boolean,
        onClick: () -> Unit,
        modifier: Modifier = Modifier,
    ) {
        val interaction = remember { MutableInteractionSource() }
        val tint = if (isAccent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        Column(
            modifier = modifier
                .fillMaxHeight()
                .glassPressScale(interaction, pressedScale = 0.92f)
                .clip(RoundedCornerShape(12.dp))
                .clickable(
                    interactionSource = interaction,
                    indication = ripple(),
                    role = Role.Button,
                    onClick = onClick,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(19.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (isAccent) FontWeight.SemiBold else FontWeight.Medium,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}


@Composable
@PreviewLightDark
fun Preview() {
    CloudStreamPreviewTheme {
        Surface(
            contentColor = MaterialTheme.colorScheme.onBackground,
            color = MaterialTheme.colorScheme.background
        ) {
            InnerContent(
                state = ResultState(
                    loadingResponse = false,
                    responseError = null,//Throwable("Hello world"),
                    response = ImmutableSearchResponse.preview,
                    api = APIRepository(RoyalRoadProvider)
                ), onAction = { }, onDismissRequest = {})
        }
    }
}