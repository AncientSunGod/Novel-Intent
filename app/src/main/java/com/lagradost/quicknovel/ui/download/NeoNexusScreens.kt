package com.lagradost.quicknovel.ui.download

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as lazyListItems
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed as lazyListItemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.lagradost.cloudstream4.compose.ActionDialog
import com.lagradost.cloudstream4.compose.CrystalDropdownMenu
import com.lagradost.cloudstream4.compose.EnableDialogWindowBlur
import com.lagradost.cloudstream4.compose.GlassCardShape
import com.lagradost.cloudstream4.compose.LocalGlassStyle
import com.lagradost.cloudstream4.compose.OvalRowShape
import com.lagradost.cloudstream4.compose.crystalDialogContainerColor
import com.lagradost.cloudstream4.compose.glassPressScale
import com.lagradost.cloudstream4.compose.liquidGlass
import com.lagradost.quicknovel.R
import com.lagradost.quicknovel.ui.ReadType
import com.lagradost.quicknovel.ui.common.ImmutableSearchResponse
import kotlinx.collections.immutable.toPersistentMap

private val PACK_CARD_SCRIM_BRUSH = Brush.verticalGradient(
    0.0f to Color.Black.copy(alpha = 0.08f),
    0.52f to Color.Transparent,
    0.76f to Color.Black.copy(alpha = 0.55f),
    1.0f to Color.Black.copy(alpha = 0.88f),
)

private val PACK_DETAIL_TOP_BAR_SCRIM_BRUSH = Brush.verticalGradient(
    listOf(
        Color.Black.copy(alpha = 0.65f),
        Color.Transparent,
    )
)

private val NOVEL_CARD_SCRIM_BRUSH = Brush.verticalGradient(
    0.0f to Color.Black.copy(alpha = 0.24f),
    0.45f to Color.Transparent,
    0.72f to Color.Black.copy(alpha = 0.58f),
    1.0f to Color.Black.copy(alpha = 0.92f),
)

@Composable
private fun rememberNeoNexusResponse(entry: CategoryPackNovel): ImmutableSearchResponse {
    val canonicalId = remember(entry.id, entry.apiName, entry.source) {
        NeoNexusPackEngine.canonicalNovelId(entry)
    }
    val readBitSet = remember(canonicalId, entry.readChapters, entry.readChaptersCount, entry.lastChaptersRead) {
        val explicit = entry.readChapters?.takeIf { it.isNotEmpty() }
        when {
            explicit != null -> CategoryPackHelper.indicesToBitSet(explicit)
            entry.lastChaptersRead > 0 -> CategoryPackHelper.indicesToBitSet((0 until entry.lastChaptersRead).toList())
            else -> null
        }
    }
    return remember(
        canonicalId,
        entry.poster,
        entry.posterHeaders,
        entry.name,
        entry.apiName,
        entry.source,
        entry.totalChapters,
        entry.lastChaptersRead,
        readBitSet,
        entry.isRead,
    ) {
        ImmutableSearchResponse(
            name = entry.name,
            url = entry.source,
            posterUrl = entry.poster,
            posterHeaders = entry.posterHeaders?.toPersistentMap(),
            apiName = entry.apiName,
            id = canonicalId,
            rating = entry.rating,
            author = entry.author,
            synopsis = entry.synopsis,
            visualTotalChapters = entry.totalChapters.takeIf { it > 0 },
            timeOfCached = entry.cachedTime,
            lastChaptersRead = entry.lastChaptersRead,
            chaptersRead = readBitSet,
        )
    }
}

@Composable
fun NeoNexusTabGrid(
    packs: List<NeoNexusPack>,
    columns: Int,
    tabName: String,
    onRenameTab: (String) -> Unit,
    onSetColumns: (Int) -> Unit,
    query: String,
    onOpenPack: (String) -> Unit,
    onRenamePack: (String, String) -> Unit,
    onToggleLockPack: (String) -> Unit,
    onExportPack: (String) -> Unit,
    onDeletePack: (String) -> Unit,
    onConvertToCategory: (packId: String, removeCollection: Boolean) -> Unit,
    onBulkMigratePack: (String) -> Unit,
    onImportPack: () -> Unit,
    onConvertCategory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cols = NeoNexusPackEngine.clampColumns(columns)
    val gridSpacing = when (cols) {
        4 -> 7.dp
        3 -> 9.dp
        else -> 12.dp
    }
    val trimmedQuery = query.trim()
    val visiblePacks = remember(packs, trimmedQuery) {
        if (trimmedQuery.isBlank()) {
            packs
        } else {
            packs.filter { pack ->
                pack.name.contains(trimmedQuery, ignoreCase = true) ||
                    pack.author.contains(trimmedQuery, ignoreCase = true) ||
                    pack.novels.any { it.name.contains(trimmedQuery, ignoreCase = true) }
            }
        }
    }

    var showRenameTabDialog by remember { mutableStateOf(false) }
    var renameTargetPack by remember { mutableStateOf<NeoNexusPack?>(null) }
    var deleteTargetPack by remember { mutableStateOf<NeoNexusPack?>(null) }
    var convertTargetPack by remember { mutableStateOf<NeoNexusPack?>(null) }

    if (showRenameTabDialog) {
        RenameTabDialog(
            currentName = tabName,
            onDismiss = { showRenameTabDialog = false },
            onSave = { nextName ->
                onRenameTab(nextName)
                showRenameTabDialog = false
            },
        )
    }

    renameTargetPack?.let { target ->
        RenameCollectionDialog(
            currentName = target.name,
            onDismiss = { renameTargetPack = null },
            onSave = { nextName ->
                onRenamePack(target.id, nextName)
                renameTargetPack = null
            },
        )
    }

    deleteTargetPack?.let { target ->
        ActionDialog(
            title = "Delete '${target.name}'?",
            text = "Removes this collection folder. Your regular bookmarks and downloads stay safe.",
            confirmText = "Delete",
            dismissText = "Cancel",
            dismiss = { deleteTargetPack = null },
            confirm = {
                deleteTargetPack = null
                onDeletePack(target.id)
            },
        )
    }

    convertTargetPack?.let { target ->
        ConvertCollectionToCategoryDialog(
            pack = target,
            onDismiss = { convertTargetPack = null },
            onConfirm = { removeAfter ->
                convertTargetPack = null
                onConvertToCategory(target.id, removeAfter)
            },
        )
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(cols),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 160.dp),
        horizontalArrangement = Arrangement.spacedBy(gridSpacing),
        verticalArrangement = Arrangement.spacedBy(gridSpacing),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "neonexus_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(CircleShape)
                            .clickable { showRenameTabDialog = true }
                            .padding(end = 6.dp, top = 2.dp, bottom = 2.dp),
                    ) {
                        Text(
                            text = if (packs.isEmpty()) {
                                tabName
                            } else {
                                "$tabName · ${packs.size}"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Icon(
                            painter = painterResource(R.drawable.ic_baseline_edit_24),
                            contentDescription = "Rename tab",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    NeoNexusActionPill(
                        label = "Import",
                        iconRes = R.drawable.restore_page_24px,
                        accent = true,
                        onClick = onImportPack,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Per row",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    NeoNexusColumnSelector(
                        selectedColumns = cols,
                        onSelect = onSetColumns,
                    )
                }
            }
        }

        if (visiblePacks.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "neonexus_empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 36.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(shape = RoundedCornerShape(22.dp))
                            .padding(horizontal = 22.dp, vertical = 28.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_baseline_collections_bookmark_24),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        Text(
                            text = if (trimmedQuery.isBlank()) "No folders in $tabName" else "No matching collections",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = if (trimmedQuery.isBlank()) {
                                "Convert any category (like Good Ones) into a folder here, or import a .json collection file."
                            } else {
                                "Try a different title or clear your search filter."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        if (trimmedQuery.isBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = onConvertCategory,
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Text("Convert Category")
                                }
                                TextButton(onClick = onImportPack) {
                                    Text("Import File")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            items(visiblePacks, key = { it.id }, contentType = { "nexus_pack" }) { pack ->
                NeoNexusPackCard(
                    pack = pack,
                    columns = cols,
                    onClick = { onOpenPack(pack.id) },
                    onRename = { renameTargetPack = pack },
                    onBulkMigrate = { onBulkMigratePack(pack.id) },
                    onConvertToCategory = { convertTargetPack = pack },
                    onExport = { onExportPack(pack.id) },
                    onToggleLock = { onToggleLockPack(pack.id) },
                    onDelete = { deleteTargetPack = pack },
                )
            }
        }
    }
}

@Composable
private fun RenameTabDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var draft by remember(currentName) { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = crystalDialogContainerColor(0.94f),
        shape = GlassCardShape(),
        title = {
            EnableDialogWindowBlur()
            Text("Rename Collections tab", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(NeoNexusPackEngine.MAX_TAB_NAME_LENGTH) },
                    label = { Text("Tab name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!currentName.equals(NeoNexusPackEngine.DEFAULT_TAB_NAME, ignoreCase = false)) {
                    TextButton(
                        onClick = { draft = NeoNexusPackEngine.DEFAULT_TAB_NAME },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    ) {
                        Text("Reset to '${NeoNexusPackEngine.DEFAULT_TAB_NAME}'")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = draft.isNotBlank(),
                onClick = { onSave(draft) },
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun RenameCollectionDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var draft by remember(currentName) { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = crystalDialogContainerColor(0.94f),
        shape = GlassCardShape(),
        title = {
            EnableDialogWindowBlur()
            Text("Rename collection", fontWeight = FontWeight.Bold)
        },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(NeoNexusPackEngine.MAX_PACK_NAME_LENGTH) },
                label = { Text("Collection name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                enabled = draft.isNotBlank(),
                onClick = { onSave(draft) },
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun ConvertCollectionToCategoryDialog(
    pack: NeoNexusPack,
    onDismiss: () -> Unit,
    onConfirm: (removeCollection: Boolean) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = crystalDialogContainerColor(0.94f),
        shape = GlassCardShape(),
        title = {
            EnableDialogWindowBlur()
            Text("Convert to Bookmark Category", fontWeight = FontWeight.Bold)
        },
        text = {
            Text(
                text = buildString {
                    append("Moves all ${pack.novels.size} book(s) from '${pack.name}' (with covers & reading progress) into a Bookmark Category named '${pack.name}' and removes this Collection folder.")
                    if (pack.isLocked) {
                        append("\n\nThis locked folder will be unlocked so only one copy exists.")
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(true) },
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Convert")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun NeoNexusColumnSelector(
    selectedColumns: Int,
    onSelect: (Int) -> Unit,
) {
    val options = listOf(2, 3, 4)
    Row(
        modifier = Modifier
            .liquidGlass(shape = CircleShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { count ->
            val selected = selectedColumns == count
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            Color.Transparent
                        }
                    )
                    .clickable { onSelect(count) }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = count.toString(),
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun NeoNexusActionPill(
    label: String,
    iconRes: Int,
    accent: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .glassPressScale(interaction, pressedScale = 0.94f)
            .liquidGlass(
                shape = CircleShape,
                accentGlow = accent,
                tint = if (accent) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else Color.Unspecified,
            )
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = true),
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun NeoNexusPackCard(
    pack: NeoNexusPack,
    columns: Int,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onBulkMigrate: () -> Unit,
    onConvertToCategory: () -> Unit,
    onExport: () -> Unit,
    onToggleLock: () -> Unit,
    onDelete: () -> Unit,
) {
    val isCompact = columns >= 3
    val isTight = columns >= 4
    val corner = when (columns) {
        4 -> 12.dp
        3 -> 15.dp
        else -> 18.dp
    }
    val shape = RoundedCornerShape(corner)
    val interaction = remember(pack.id) { MutableInteractionSource() }
    val previews = remember(pack.novels) { pack.novels.take(4) }
    var cardMenuExpanded by remember { mutableStateOf(false) }
    val countLabel = if (isCompact) {
        "${pack.novels.size}"
    } else {
        "${pack.novels.size} book${if (pack.novels.size == 1) "" else "s"}"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(if (isTight) 0.72f else 0.78f)
            .glassPressScale(interaction, pressedScale = 0.96f)
            .clip(shape)
            .background(Color(0xFF15171A))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.14f),
                shape = shape,
            )
            .combinedClickable(
                interactionSource = interaction,
                indication = ripple(bounded = true),
                onClick = onClick,
                onLongClick = { cardMenuExpanded = true },
            ),
    ) {
        // 2x2 collage grid of up to 4 covers (matches the NeoNexus showcase video)
        if (previews.size == 1) {
            NeoNexusCollageTile(entry = previews[0], modifier = Modifier.fillMaxSize())
        } else if (previews.isNotEmpty()) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    NeoNexusCollageTile(
                        entry = previews.getOrNull(0),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    NeoNexusCollageTile(
                        entry = previews.getOrNull(1),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    NeoNexusCollageTile(
                        entry = previews.getOrNull(2),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    NeoNexusCollageTile(
                        entry = previews.getOrNull(3),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_baseline_collections_bookmark_24),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.25f),
                    modifier = Modifier.size(36.dp),
                )
            }
        }

        // Bottom dark scrim for crisp title & count pill readability
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(PACK_CARD_SCRIM_BRUSH)
        )

        // Optional lock badge in top-right corner
        if (pack.isLocked) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(if (isCompact) 6.dp else 9.dp)
                    .size(if (isCompact) 22.dp else 26.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.58f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_outline_lock_24),
                    contentDescription = "Locked collection",
                    tint = Color.White,
                    modifier = Modifier.size(if (isCompact) 12.dp else 14.dp),
                )
            }
        }

        // Bottom metadata row: pack name left, accent pill right
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(
                    horizontal = when (columns) {
                        4 -> 6.dp
                        3 -> 8.dp
                        else -> 11.dp
                    },
                    vertical = when (columns) {
                        4 -> 7.dp
                        3 -> 9.dp
                        else -> 11.dp
                    },
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = pack.name,
                color = Color.White,
                fontSize = when (columns) {
                    4 -> 11.sp
                    3 -> 13.sp
                    else -> 15.sp
                },
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = if (isCompact) 4.dp else 8.dp),
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
            ) {
                Text(
                    text = countLabel,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontSize = if (isTight) 9.sp else if (isCompact) 10.sp else 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(
                        horizontal = if (isTight) 5.dp else if (isCompact) 7.dp else 9.dp,
                        vertical = if (isCompact) 2.dp else 4.dp,
                    ),
                )
            }
        }

        CrystalDropdownMenu(
            expanded = cardMenuExpanded,
            onDismissRequest = { cardMenuExpanded = false },
        ) {
            DropdownMenuItem(
                text = { Text("Multi-Migrate novels") },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_baseline_swap_horiz_24),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    cardMenuExpanded = false
                    onBulkMigrate()
                },
            )
            DropdownMenuItem(
                text = { Text("Convert to Bookmark Category") },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.folder_24px),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    cardMenuExpanded = false
                    onConvertToCategory()
                },
            )
            DropdownMenuItem(
                text = { Text("Export & share") },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_outline_share_24),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    cardMenuExpanded = false
                    onExport()
                },
            )
            DropdownMenuItem(
                text = { Text(if (pack.isLocked) "Unlock collection" else "Lock collection") },
                leadingIcon = {
                    Icon(
                        painter = painterResource(
                            if (pack.isLocked) R.drawable.ic_outline_lock_open_24 else R.drawable.ic_outline_lock_24
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    cardMenuExpanded = false
                    onToggleLock()
                },
            )
            HorizontalDivider()
            DropdownMenuItem(
                enabled = !pack.isLocked,
                text = { Text("Rename collection") },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_baseline_edit_24),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    cardMenuExpanded = false
                    onRename()
                },
            )
            DropdownMenuItem(
                enabled = !pack.isLocked,
                text = {
                    Text(
                        text = "Delete collection",
                        color = if (pack.isLocked) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.delete_24px),
                        contentDescription = null,
                        tint = if (pack.isLocked) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    cardMenuExpanded = false
                    onDelete()
                },
            )
        }
    }
}

@Composable
private fun NeoNexusCollageTile(
    entry: CategoryPackNovel?,
    modifier: Modifier = Modifier,
) {
    if (entry == null) {
        Box(modifier = modifier.background(Color(0xFF1E2126)))
        return
    }
    val response = rememberNeoNexusResponse(entry)
    Box(modifier = modifier.background(Color(0xFF1C1E23))) {
        AsyncImage(
            model = response.imageRequest(),
            contentDescription = entry.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
fun NeoNexusPackDetailOverlay(
    pack: NeoNexusPack,
    columns: Int,
    customCategories: List<LibraryCategory>,
    allPacks: List<NeoNexusPack>,
    collectionsTabName: String,
    onSetColumns: (Int) -> Unit,
    onBack: () -> Unit,
    onOpenNovel: (CategoryPackNovel) -> Unit,
    onOpenNovelInfo: (CategoryPackNovel) -> Unit,
    onToggleLock: () -> Unit,
    onExport: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onRemoveNovel: (Int) -> Unit,
    onMoveNovel: (CategoryPackNovel, MoveTarget) -> Unit,
    onBulkMigrate: () -> Unit,
    onConvertToCategory: (removeCollection: Boolean) -> Unit,
) {
    BackHandler(onBack = onBack)
    val cols = NeoNexusPackEngine.clampColumns(columns)
    val gridSpacing = when (cols) {
        4 -> 7.dp
        3 -> 9.dp
        else -> 12.dp
    }
    val novelRows = remember(pack.novels, cols) { pack.novels.chunked(cols) }

    var menuExpanded by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showConvertDialog by remember { mutableStateOf(false) }
    var pendingRemoveNovel by remember { mutableStateOf<CategoryPackNovel?>(null) }
    var pendingMoveNovel by remember { mutableStateOf<CategoryPackNovel?>(null) }

    val glassStyle = LocalGlassStyle.current
    val firstNovel = pack.novels.firstOrNull()
    val heroResponse = firstNovel?.let { rememberNeoNexusResponse(it) }
    val activeCount = remember(pack.novels) { NeoNexusPackEngine.activeNovelCount(pack) }
    val dateLabel = remember(pack.isImported, pack.importedAtMs, pack.createdAtMs) {
        val prefix = if (pack.isImported) "Imported" else "Created"
        val stamp = if (pack.isImported && pack.importedAtMs > 0L) pack.importedAtMs else pack.createdAtMs
        "$prefix: ${NeoNexusPackEngine.formatPackDate(stamp)}"
    }
    val backgroundColor = MaterialTheme.colorScheme.background

    if (showRenameDialog) {
        RenameCollectionDialog(
            currentName = pack.name,
            onDismiss = { showRenameDialog = false },
            onSave = { nextName ->
                onRename(nextName)
                showRenameDialog = false
            },
        )
    }

    if (showConvertDialog) {
        ConvertCollectionToCategoryDialog(
            pack = pack,
            onDismiss = { showConvertDialog = false },
            onConfirm = { removeAfter ->
                showConvertDialog = false
                onConvertToCategory(removeAfter)
            },
        )
    }

    if (showDeleteConfirm) {
        ActionDialog(
            title = "Delete '${pack.name}'?",
            text = "Removes this collection folder. Your regular bookmarks and downloads stay safe.",
            confirmText = "Delete",
            dismissText = "Cancel",
            dismiss = { showDeleteConfirm = false },
            confirm = {
                showDeleteConfirm = false
                onDelete()
            },
        )
    }

    pendingRemoveNovel?.let { novel ->
        ActionDialog(
            title = "Remove novel?",
            text = "Remove '${novel.name}' from '${pack.name}'?",
            confirmText = "Remove",
            dismissText = "Cancel",
            dismiss = { pendingRemoveNovel = null },
            confirm = {
                val id = NeoNexusPackEngine.canonicalNovelId(novel)
                pendingRemoveNovel = null
                onRemoveNovel(id)
            },
        )
    }

    pendingMoveNovel?.let { novel ->
        MoveCollectionNovelDialog(
            novel = novel,
            currentPack = pack,
            otherPacks = remember(allPacks, pack.id) { allPacks.filter { it.id != pack.id } },
            customCategories = customCategories,
            collectionsTabName = collectionsTabName,
            onDismiss = { pendingMoveNovel = null },
            onSelectTarget = { target ->
                pendingMoveNovel = null
                onMoveNovel(novel, target)
            },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 42.dp),
            verticalArrangement = Arrangement.spacedBy(gridSpacing),
        ) {
            item(key = "hero_header", contentType = "hero_header") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(276.dp),
                ) {
                    // Full-bleed blurred hero backdrop decoded once via blurImageRequest()
                    if (heroResponse != null) {
                        AsyncImage(
                            model = heroResponse.blurImageRequest(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        val fallbackPrimary = MaterialTheme.colorScheme.primary
                        val fallbackHeaderBrush = remember(fallbackPrimary, backgroundColor) {
                            Brush.verticalGradient(
                                listOf(
                                    fallbackPrimary.copy(alpha = 0.25f),
                                    backgroundColor,
                                )
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(fallbackHeaderBrush)
                        )
                    }

                    // Smooth dark scrim top (for status bar/top bar) + bottom fade into background
                    val headerScrimBrush = remember(backgroundColor) {
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.62f),
                            0.35f to Color.Black.copy(alpha = 0.28f),
                            0.72f to backgroundColor.copy(alpha = 0.72f),
                            1.0f to backgroundColor,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(headerScrimBrush)
                    )

                    // Floating translucent info card anchored cleanly above the 2-column grid
                    val cardShape = RoundedCornerShape(20.dp)
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp)
                            .clip(cardShape)
                            .background(
                                if (glassStyle.hasWallpaper) {
                                    Color.Black.copy(alpha = 0.42f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.80f)
                                }
                            )
                            .border(
                                width = 1.dp,
                                color = Color.White.copy(alpha = 0.14f),
                                shape = cardShape,
                            )
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = pack.name,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (pack.isLocked) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_outline_lock_24),
                                    contentDescription = "Locked",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            NeoNexusColumnSelector(
                                selectedColumns = cols,
                                onSelect = onSetColumns,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${pack.novels.size} book${if (pack.novels.size == 1) "" else "s"} • $activeCount active",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = dateLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "by ${pack.author}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }

                        if (pack.novels.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                NeoNexusActionPill(
                                    label = "Multi-Migrate",
                                    iconRes = R.drawable.ic_baseline_swap_horiz_24,
                                    accent = true,
                                    onClick = onBulkMigrate,
                                )
                                NeoNexusActionPill(
                                    label = "To Category",
                                    iconRes = R.drawable.folder_24px,
                                    accent = false,
                                    onClick = { showConvertDialog = true },
                                )
                            }
                        }
                    }
                }
            }

            if (pack.novels.isEmpty()) {
                item(key = "empty_pack") {
                    Text(
                        text = "This collection has no novels left.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 48.dp),
                    )
                }
            } else {
                lazyListItemsIndexed(
                    items = novelRows,
                    key = { rowIndex, row ->
                        "row_${rowIndex}_${row.joinToString("_") { "${it.apiName}|${it.source}" }}"
                    },
                ) { _, row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(gridSpacing),
                    ) {
                        for (entry in row) {
                            Box(modifier = Modifier.weight(1f)) {
                                NeoNexusNovelCard(
                                    entry = entry,
                                    columns = cols,
                                    canRemove = !pack.isLocked,
                                    onClick = { onOpenNovel(entry) },
                                    onMoreInfo = { onOpenNovelInfo(entry) },
                                    onMoveTo = { pendingMoveNovel = entry },
                                    onRemove = { pendingRemoveNovel = entry },
                                )
                            }
                        }
                        repeat((cols - row.size).coerceAtLeast(0)) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Fixed top bar layered cleanly above the blurred hero backdrop
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(PACK_DETAIL_TOP_BAR_SCRIM_BRUSH)
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onBack),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_baseline_arrow_back_24),
                    contentDescription = "Back",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = pack.name,
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable { menuExpanded = true },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_baseline_more_vert_24),
                        contentDescription = "Collection options",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
                CrystalDropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Multi-Migrate novels") },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_baseline_swap_horiz_24),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onBulkMigrate()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Convert to Bookmark Category") },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.folder_24px),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            showConvertDialog = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Export & share collection") },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_outline_share_24),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onExport()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(if (pack.isLocked) "Unlock collection" else "Lock collection") },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(
                                    if (pack.isLocked) R.drawable.ic_outline_lock_open_24 else R.drawable.ic_outline_lock_24
                                ),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onToggleLock()
                        },
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        enabled = !pack.isLocked,
                        text = { Text("Rename collection") },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_baseline_edit_24),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            showRenameDialog = true
                        },
                    )
                    DropdownMenuItem(
                        enabled = !pack.isLocked,
                        text = {
                            Text(
                                text = "Delete collection",
                                color = if (pack.isLocked) {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                            )
                        },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.delete_24px),
                                contentDescription = null,
                                tint = if (pack.isLocked) {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            showDeleteConfirm = true
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun NeoNexusNovelCard(
    entry: CategoryPackNovel,
    columns: Int,
    canRemove: Boolean,
    onClick: () -> Unit,
    onMoreInfo: () -> Unit,
    onMoveTo: () -> Unit,
    onRemove: () -> Unit,
) {
    val isCompact = columns >= 3
    val isTight = columns >= 4
    val corner = when (columns) {
        4 -> 11.dp
        3 -> 13.dp
        else -> 16.dp
    }
    val shape = RoundedCornerShape(corner)
    val interaction = remember(entry.source, entry.apiName) { MutableInteractionSource() }
    val response = rememberNeoNexusResponse(entry)
    var novelMenuExpanded by remember { mutableStateOf(false) }
    val progressLabel = remember(
        entry.isRead,
        entry.lastChaptersRead,
        entry.readChaptersCount,
        entry.totalChapters,
        isTight,
    ) {
        val readCount = maxOf(entry.lastChaptersRead, entry.readChaptersCount)
        when {
            entry.isRead && !isTight && entry.totalChapters > 0 -> "Read · ${entry.totalChapters}"
            entry.isRead -> "Read"
            entry.lastChaptersRead > 0 && !isTight && entry.totalChapters > 0 -> "Ch ${entry.lastChaptersRead}/${entry.totalChapters}"
            entry.lastChaptersRead > 0 -> "Ch ${entry.lastChaptersRead}"
            readCount > 0 && !isTight && entry.totalChapters > 0 -> "$readCount/${entry.totalChapters} read"
            readCount > 0 -> "$readCount read"
            else -> null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.68f)
            .glassPressScale(interaction, pressedScale = 0.96f)
            .clip(shape)
            .background(Color(0xFF1A1C21))
            .border(
                width = 0.75.dp,
                color = Color.White.copy(alpha = 0.12f),
                shape = shape,
            )
            .combinedClickable(
                interactionSource = interaction,
                indication = ripple(bounded = true),
                onClick = onClick,
                onLongClick = { novelMenuExpanded = true },
            ),
    ) {
        AsyncImage(
            model = response.imageRequest(),
            contentDescription = entry.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        // Bottom dark gradient scrim for novel title readability
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(NOVEL_CARD_SCRIM_BRUSH)
        )

        // Top badges row: provider source on left (hidden in ultra-tight 4-col), progress badge on right
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(if (isCompact) 5.dp else 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!isTight && entry.apiName.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = 4.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.72f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        .padding(
                            horizontal = if (isCompact) 6.dp else 9.dp,
                            vertical = if (isCompact) 2.dp else 4.dp,
                        ),
                ) {
                    Text(
                        text = entry.apiName,
                        color = Color.White,
                        fontSize = if (isCompact) 9.sp else 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(1.dp))
            }

            if (progressLabel != null) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (entry.isRead) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color.Black.copy(alpha = 0.76f)
                            }
                        )
                        .border(
                            0.75.dp,
                            if (entry.isRead) Color.Transparent else MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                            CircleShape,
                        )
                        .padding(
                            horizontal = if (isTight) 5.dp else if (isCompact) 6.dp else 8.dp,
                            vertical = if (isCompact) 2.dp else 3.dp,
                        ),
                ) {
                    Text(
                        text = progressLabel,
                        color = if (entry.isRead) MaterialTheme.colorScheme.onPrimary else Color.White,
                        fontSize = if (isTight) 8.sp else if (isCompact) 9.sp else 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }

        // Bottom novel title
        Text(
            text = entry.name,
            color = Color.White,
            fontSize = when (columns) {
                4 -> 10.sp
                3 -> 12.sp
                else -> 14.sp
            },
            fontWeight = FontWeight.Bold,
            lineHeight = when (columns) {
                4 -> 13.sp
                3 -> 15.sp
                else -> 18.sp
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(
                    horizontal = when (columns) {
                        4 -> 6.dp
                        3 -> 8.dp
                        else -> 11.dp
                    },
                    vertical = when (columns) {
                        4 -> 6.dp
                        3 -> 8.dp
                        else -> 11.dp
                    },
                ),
        )

        CrystalDropdownMenu(
            expanded = novelMenuExpanded,
            onDismissRequest = { novelMenuExpanded = false },
        ) {
            DropdownMenuItem(
                text = { Text("Open novel") },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_baseline_menu_book_24),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    novelMenuExpanded = false
                    onClick()
                },
            )
            DropdownMenuItem(
                text = { Text("More info") },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.info_24px),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    novelMenuExpanded = false
                    onMoreInfo()
                },
            )
            if (canRemove) {
                DropdownMenuItem(
                    text = { Text("Move to...") },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.folder_24px),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    onClick = {
                        novelMenuExpanded = false
                        onMoveTo()
                    },
                )
                HorizontalDivider()
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Remove from collection",
                            color = MaterialTheme.colorScheme.error,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.delete_24px),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    onClick = {
                        novelMenuExpanded = false
                        onRemove()
                    },
                )
            }
        }
    }
}

@Composable
private fun MoveCollectionNovelDialog(
    novel: CategoryPackNovel,
    currentPack: NeoNexusPack,
    otherPacks: List<NeoNexusPack>,
    customCategories: List<LibraryCategory>,
    collectionsTabName: String,
    onDismiss: () -> Unit,
    onSelectTarget: (MoveTarget) -> Unit,
) {
    var newCategoryName by remember { mutableStateOf("") }
    var newPackName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = crystalDialogContainerColor(0.94f),
        shape = GlassCardShape(),
        title = {
            EnableDialogWindowBlur()
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Move '${novel.name}'", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = "Moves out of '${currentPack.name}' to your chosen destination",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = "hdr_packs", contentType = "section_header") {
                    Text(
                        text = collectionsTabName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                item(key = "new_pack", contentType = "new_pack_input") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = newPackName,
                            onValueChange = { newPackName = it.take(NeoNexusPackEngine.MAX_PACK_NAME_LENGTH) },
                            label = { Text("New collection folder") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            enabled = newPackName.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            onClick = { onSelectTarget(MoveTarget.NewCollectionPack(newPackName)) },
                        ) { Text("Move") }
                    }
                }
                lazyListItems(otherPacks, key = { "other_pack_${it.id}" }) { pack ->
                    val enabled = !pack.isLocked
                    MoveCollectionDestinationRow(
                        iconRes = if (pack.isLocked) R.drawable.ic_outline_lock_24 else R.drawable.ic_baseline_collections_bookmark_24,
                        title = pack.name,
                        subtitle = if (pack.isLocked) "Locked collection" else "${pack.novels.size} book${if (pack.novels.size == 1) "" else "s"}",
                        enabled = enabled,
                        onClick = { onSelectTarget(MoveTarget.CollectionPack(pack.id, pack.name)) },
                    )
                }

                item(key = "hdr_cats") {
                    Text(
                        text = "Bookmark Categories",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                item(key = "new_cat") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = newCategoryName,
                            onValueChange = { newCategoryName = it.take(36) },
                            label = { Text("New bookmark category") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            enabled = newCategoryName.isNotBlank() &&
                                customCategories.size < LibraryCategoryDefaults.MAX_CUSTOM_CATEGORIES,
                            shape = RoundedCornerShape(14.dp),
                            onClick = { onSelectTarget(MoveTarget.NewCustomCategory(newCategoryName)) },
                        ) { Text("Move") }
                    }
                }
                lazyListItems(customCategories, key = { "cat_${it.id}" }) { cat ->
                    MoveCollectionDestinationRow(
                        iconRes = R.drawable.folder_24px,
                        title = cat.name,
                        subtitle = "Bookmark category",
                        onClick = { onSelectTarget(MoveTarget.CustomCategory(cat.id, cat.name)) },
                    )
                }

                item(key = "hdr_status") {
                    Text(
                        text = "Reading Status",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                lazyListItems(DownloadViewModel2.readList, key = { "status_${it.prefValue}" }) { readType ->
                    MoveCollectionDestinationRow(
                        iconRes = R.drawable.ic_baseline_bookmark_24,
                        title = stringResource(readType.stringRes),
                        subtitle = "Built-in bookmark tab",
                        onClick = { onSelectTarget(MoveTarget.BookmarkStatus(readType)) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun MoveCollectionDestinationRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val rowShape = OvalRowShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .liquidGlass(shape = rowShape, borderAlpha = if (enabled) 0.18f else 0.08f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            modifier = Modifier.size(18.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 0.85f else 0.45f),
                maxLines = 1,
            )
        }
    }
}
