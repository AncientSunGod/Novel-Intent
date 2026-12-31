package com.lagradost.quicknovel.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.edit
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.EnableDialogWindowBlur
import com.lagradost.cloudstream4.compose.GlassCardShape
import com.lagradost.cloudstream4.compose.LocalGlassStyle
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.compose.circle
import com.lagradost.cloudstream4.compose.crystalDialogContainerColor
import com.lagradost.cloudstream4.compose.glassPressScale
import com.lagradost.cloudstream4.compose.interactiveFrostTouch
import com.lagradost.cloudstream4.compose.liquidGlass
import com.lagradost.cloudstream4.compose.rounded
import com.lagradost.cloudstream4.UIPreferences
import com.lagradost.cloudstream4.rememberAppSettings
import com.lagradost.cloudstream4.theme.CloudStreamPreviewTheme
import com.lagradost.cloudstream4.theme.CloudStreamPrimaryColor
import com.lagradost.cloudstream4.theme.modeToTheme
import com.lagradost.cloudstream4.theme.perfToColor
import com.lagradost.cloudstream4.theme.perfToMode
import com.lagradost.quicknovel.APIRepository
import com.lagradost.quicknovel.BuildConfig
import com.lagradost.quicknovel.CommonActivity.activity
import com.lagradost.quicknovel.CommonActivity.showToast
import com.lagradost.quicknovel.CrashLog
import com.lagradost.quicknovel.DataStore.getKey
import com.lagradost.quicknovel.DataStore.getSharedPrefs
import com.lagradost.quicknovel.DataStore.removeKey
import com.lagradost.quicknovel.DataStore.setKey
import com.lagradost.quicknovel.EPUB_EXACT_RESUME
import com.lagradost.quicknovel.EPUB_KEEP_SCREEN_ACTIVE
import com.lagradost.quicknovel.EPUB_PROGRESS_WHOLE_BOOK
import com.lagradost.quicknovel.EPUB_SCROLL_VOL
import com.lagradost.quicknovel.EPUB_SHOW_READER_PROGRESS
import com.lagradost.quicknovel.EPUB_TEXT_BIONIC
import com.lagradost.quicknovel.EPUB_TTS_LOCK
import com.lagradost.quicknovel.ErrorLoadingException
import com.lagradost.quicknovel.FileHelper
import com.lagradost.quicknovel.FileStorage
import com.lagradost.quicknovel.MainActivity.Companion.navigate
import com.lagradost.quicknovel.R
import com.lagradost.quicknovel.TOTAL_READING_TIME_MS
import com.lagradost.quicknovel.extensions.ExtensionProviderRegistry
import com.lagradost.quicknovel.extensions.ExtensionRepositoryManager
import com.lagradost.quicknovel.extensions.ExtensionSetting
import com.lagradost.quicknovel.extensions.ExtensionSettingsManager
import com.lagradost.quicknovel.extensions.InstalledExtension
import com.lagradost.quicknovel.mvvm.logError
import com.lagradost.quicknovel.ui.txt
import com.lagradost.quicknovel.updates.UpdateCenterStore
import com.lagradost.quicknovel.updates.UpdatesWorkScheduler
import com.lagradost.quicknovel.util.Apis.Companion.apis
import com.lagradost.quicknovel.util.Apis.Companion.getApiSettings
import com.lagradost.quicknovel.util.Apis.Companion.getInstalledExtensionProviderInfo
import com.lagradost.quicknovel.util.AppUtils.openInBrowser
import com.lagradost.quicknovel.util.BackupUtils
import com.lagradost.quicknovel.util.InAppUpdater
import com.lagradost.quicknovel.util.InAppUpdater.Companion.checkUpdateStatus
import com.lagradost.quicknovel.util.InAppUpdater.Companion.runAutoUpdate
import com.lagradost.quicknovel.util.SubtitleHelper
import com.lagradost.quicknovel.util.TelegramBackupHelper
import com.lagradost.quicknovel.util.UIHelper.clipboardHelper
import com.mihon.common.preference.AndroidPreferenceStore
import com.mihon.common.preference.PreferenceData
import com.mihon.presentation.settings.Preference
import com.mihon.presentation.settings.PreferenceScaffold
import com.mihon.presentation.settings.SearchableSettings
import com.mihon.presentation.settings.SettingSearchResults
import com.mihon.presentation.settings.SettingsData
import com.mihon.presentation.settings.collectAsState
import com.mihon.presentation.settings.widget.TextPreferenceWidget
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.collections.immutable.toPersistentMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class SettingCategory(
    val id: String,
    val title: String,
    val subtitle: String,
    val iconRes: Int,
) {
    Appearance(
        id = "appearance",
        title = "Appearance",
        subtitle = "Themes, custom colors, Crystal Glass, wallpaper & dock",
        iconRes = R.drawable.palette_24px,
    ),
    Reader(
        id = "reader",
        title = "Reader",
        subtitle = "TTS playback, bionic text, volume scroll & translation",
        iconRes = R.drawable.ic_baseline_menu_book_24,
    ),
    Sources(
        id = "sources",
        title = "Sources",
        subtitle = "Provider languages, enabled sources, LNReader & Cloudflare",
        iconRes = R.drawable.extension_24px,
    ),
    Storage(
        id = "storage",
        title = "Storage",
        subtitle = "Download paths, backup location & cache cleaner",
        iconRes = R.drawable.folder_24px,
    ),
    BackupAndUpdates(
        id = "backup_updates",
        title = "Backup & Updates",
        subtitle = "Chapter update schedule, app updates, backup & language",
        iconRes = R.drawable.mobile_arrow_down_24px,
    ),
    Advanced(
        id = "advanced",
        title = "Advanced",
        subtitle = "Live Logcat viewer, crash reports & community links",
        iconRes = R.drawable.article_24px,
    );

    companion object {
        fun fromId(id: String?): SettingCategory? = entries.firstOrNull { it.id == id }
    }
}

object SettingScreen : SearchableSettings {
    @Composable
    override fun getTitleRes(): String = stringResource(R.string.title_settings)

    @Composable
    override fun Content() {
        var selectedCategoryId by rememberSaveable { mutableStateOf<String?>(null) }
        val selectedCategory = SettingCategory.fromId(selectedCategoryId)
        var searchQuery by rememberSaveable { mutableStateOf("") }

        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val settings = rememberAppSettings()

        var cacheBytes by remember { mutableLongStateOf(0L) }
        var clearingCache by remember { mutableStateOf(false) }
        var installedExtCount by remember { mutableIntStateOf(0) }
        var totalReadMs by remember { mutableLongStateOf(0L) }
        var updateCheck by remember { mutableStateOf(InAppUpdater.cachedUpdateCheck) }
        var checkingUpdates by remember { mutableStateOf(false) }
        val updateSnapshot by UpdateCenterStore.state.collectAsState()
        val extensionRevision by ExtensionProviderRegistry.revision.collectAsState()

        LaunchedEffect(Unit) {
            withContext(Dispatchers.IO) {
                UpdateCenterStore.ensureLoaded(context)
                cacheBytes = calculateAppCacheBytes(context)
                installedExtCount = ExtensionRepositoryManager.getInstalledExtensions(context).size
                totalReadMs = context.getKey(TOTAL_READING_TIME_MS, Long::class.java) ?: 0L
            }
        }

        LaunchedEffect(extensionRevision, selectedCategoryId) {
            if (selectedCategoryId == null || selectedCategoryId == SettingCategory.Storage.id) {
                withContext(Dispatchers.IO) {
                    installedExtCount = ExtensionRepositoryManager.getInstalledExtensions(context).size
                    totalReadMs = context.getKey(TOTAL_READING_TIME_MS, Long::class.java) ?: 0L
                    if (selectedCategoryId == SettingCategory.Storage.id) {
                        cacheBytes = calculateAppCacheBytes(context)
                    }
                }
            }
        }

        val groupedPreferences = buildPreferencesByCategory(
            cacheBytes = cacheBytes,
            clearingCache = clearingCache,
            onClearCache = {
                if (!clearingCache) {
                    clearingCache = true
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            clearAppCacheSafe(context)
                            cacheBytes = calculateAppCacheBytes(context)
                        }
                        clearingCache = false
                        showToast("Cleared image & temp cache", Toast.LENGTH_SHORT)
                    }
                }
            },
            totalReadMs = totalReadMs,
            updateCheck = updateCheck,
        )

        AnimatedContent(
            targetState = selectedCategory,
            transitionSpec = {
                if (targetState != null && initialState == null) {
                    (slideInHorizontally(tween(240)) { width -> width / 5 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(200)) { width -> -width / 10 } + fadeOut(tween(160)))
                } else {
                    (slideInHorizontally(tween(240)) { width -> -width / 10 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(200)) { width -> width / 5 } + fadeOut(tween(160)))
                }
            },
            label = "settings_category_transition",
        ) { activeCategory ->
            if (activeCategory != null) {
                BackHandler {
                    selectedCategoryId = null
                }
                PreferenceScaffold(
                    title = activeCategory.title,
                    onBackPressed = { selectedCategoryId = null },
                    actions = { AppBarAction() },
                    itemsProvider = { groupedPreferences[activeCategory].orEmpty() },
                )
            } else {
                SettingsHubContent(
                    title = getTitleRes(),
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    groupedPreferences = groupedPreferences,
                    installedExtCount = installedExtCount,
                    totalReadMs = totalReadMs,
                    cacheBytes = cacheBytes,
                    clearingCache = clearingCache,
                    updateCheck = updateCheck,
                    checkingUpdates = checkingUpdates,
                    updateSnapshot = updateSnapshot,
                    onCheckUpdates = {
                        if (!checkingUpdates) {
                            checkingUpdates = true
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    activity?.checkUpdateStatus(force = true)
                                }
                                updateCheck = result
                                checkingUpdates = false
                                if (result?.shouldUpdate == true) {
                                    withContext(Dispatchers.IO) {
                                        activity?.runAutoUpdate(false)
                                    }
                                } else {
                                    showToast(R.string.no_update_found, Toast.LENGTH_SHORT)
                                }
                            }
                        }
                    },
                    onClearCache = {
                        if (!clearingCache) {
                            clearingCache = true
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    clearAppCacheSafe(context)
                                    cacheBytes = calculateAppCacheBytes(context)
                                }
                                clearingCache = false
                                showToast("Cleared image & temp cache", Toast.LENGTH_SHORT)
                            }
                        }
                    },
                    onSelectCategory = { selectedCategoryId = it.id },
                    onSelectSearchItem = { item ->
                        SearchableSettings.highlightKey = item.highlightKey
                        selectedCategoryId = item.navigation.id
                        searchQuery = ""
                    },
                )
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun SettingsHubContent(
        title: String,
        searchQuery: String,
        onSearchQueryChange: (String) -> Unit,
        groupedPreferences: Map<SettingCategory, List<Preference>>,
        installedExtCount: Int,
        totalReadMs: Long,
        cacheBytes: Long,
        clearingCache: Boolean,
        updateCheck: InAppUpdater.Companion.Update?,
        checkingUpdates: Boolean,
        updateSnapshot: com.lagradost.quicknovel.updates.UpdateCenterSnapshot,
        onCheckUpdates: () -> Unit,
        onClearCache: () -> Unit,
        onSelectCategory: (SettingCategory) -> Unit,
        onSelectSearchItem: (com.mihon.presentation.settings.SearchResultItem<SettingCategory>) -> Unit,
    ) {
        val context = LocalContext.current
        val settings = rememberAppSettings()
        val glassStyle = LocalGlassStyle.current
        val useTransparentBackdrop = glassStyle.hasWallpaper || (!glassStyle.performanceMode && glassStyle.glassBlurPercent > 0)
        val focusManager = LocalFocusManager.current
        val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(rememberTopAppBarState())

        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = if (useTransparentBackdrop) {
                Color.Transparent
            } else {
                MaterialTheme.colorScheme.background
            },
            contentColor = MaterialTheme.colorScheme.onBackground,
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val searchShape = CircleShape
                    val searchAlpha = if (glassStyle.hasWallpaper) {
                        (glassStyle.containerAlpha * 0.60f).coerceIn(0.32f, 0.72f)
                    } else {
                        (glassStyle.containerAlpha * 0.86f).coerceIn(0.45f, 0.92f)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .liquidGlass(
                                shape = searchShape,
                                containerAlpha = searchAlpha,
                                borderAlpha = maxOf(glassStyle.borderAlpha, 0.16f),
                            )
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.search_icon),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Search settings, glass, TTS, backup…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onBackground,
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = { focusManager.clearFocus() }
                                ),
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            val clearInteraction = remember { MutableInteractionSource() }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(30.dp)
                                    .glassPressScale(clearInteraction, pressedScale = 0.88f)
                                    .clip(CircleShape)
                                    .liquidGlass(shape = CircleShape)
                                    .interactiveFrostTouch(shape = CircleShape)
                                    .clickable(
                                        interactionSource = clearInteraction,
                                        indication = ripple(),
                                        role = Role.Button,
                                        onClick = { onSearchQueryChange("") },
                                    ),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.close_24px),
                                    contentDescription = stringResource(R.string.clear_history),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                                    .border(
                                        0.75.dp,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.30f),
                                        CircleShape,
                                    )
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = "v${BuildConfig.VERSION_NAME}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            if (searchQuery.isNotBlank()) {
                val searchSections = remember(groupedPreferences) {
                    SettingCategory.entries.map { category ->
                        SettingsData(
                            title = category.title,
                            contents = groupedPreferences[category].orEmpty(),
                            navigation = category,
                        )
                    }.toPersistentList()
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            top = innerPadding.calculateTopPadding(),
                            start = 16.dp,
                            end = 16.dp,
                        )
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 112.dp)
                        .navigationBarsPadding(),
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(shape = GlassCardShape()),
                        color = Color.Transparent,
                    ) {
                        SettingSearchResults(
                            searchKey = searchQuery.trim(),
                            onItemClick = onSelectSearchItem,
                            deferredItems = { searchSections },
                            nestedScrollConnection = scrollBehavior.nestedScrollConnection,
                            empty = {},
                        )
                    }
                }
            } else {
                val presets = UIPreferences.APPEARANCE_PRESETS

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val columns = if (maxWidth >= 600.dp) 3 else 2
                    val rows = remember(SettingCategory.entries, columns) {
                        SettingCategory.entries.chunked(columns)
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = innerPadding.calculateTopPadding() + 2.dp,
                            bottom = innerPadding.calculateBottomPadding() + 112.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        item(key = "hero_control_card") {
                            HeroControlCard(
                                title = title,
                                installedExtCount = installedExtCount,
                                totalReadMs = totalReadMs,
                                cacheBytes = cacheBytes,
                                updateCheck = updateCheck,
                                checkingUpdates = checkingUpdates,
                                onCheckUpdates = onCheckUpdates,
                                onOpenCategory = onSelectCategory,
                            )
                        }

                        item(key = "chapter_updates_banner") {
                            val chapterUpdatesEnabled by settings.updates.chapterUpdatesEnabled.collectAsState()
                            val chapterIntervalHours by settings.updates.chapterUpdateIntervalHours.collectAsState()
                            ChapterUpdatesQuickCard(
                                followedCount = updateSnapshot.followed.size,
                                unreadCount = updateSnapshot.unreadCount,
                                backgroundEnabled = chapterUpdatesEnabled,
                                intervalHours = chapterIntervalHours,
                                onOpenUpdateCentre = {
                                    activity?.navigate(R.id.navigation_updates)
                                },
                                onOpenScheduleSettings = {
                                    onSelectCategory(SettingCategory.BackupAndUpdates)
                                },
                            )
                        }

                        item(key = "quick_presets_strip") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                items(presets, key = { it.id }, contentType = { "preset_chip" }) { preset ->
                                    AppearancePresetChip(
                                        preset = preset,
                                        onClick = {
                                            settings.ui.applyAppearancePreset(preset.id)
                                            showToast("Applied ${preset.label} preset", Toast.LENGTH_SHORT)
                                        },
                                    )
                                }
                                item(key = "quick_clear_cache") {
                                    Box(
                                        modifier = Modifier
                                            .liquidGlass(
                                                shape = CircleShape,
                                                borderAlpha = maxOf(glassStyle.borderAlpha, 0.16f),
                                                accentGlow = true,
                                            )
                                            .interactiveFrostTouch(shape = CircleShape)
                                            .clickable(enabled = !clearingCache, onClick = onClearCache)
                                            .padding(horizontal = 14.dp, vertical = 8.dp),
                                    ) {
                                        Text(
                                            text = if (clearingCache) "Clearing…" else "Clear Cache · ${formatByteSize(cacheBytes)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }

                        items(
                            items = rows,
                            key = { row -> row.joinToString("_") { it.id } },
                            contentType = { "category_row" },
                        ) { rowCategories ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Max),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                rowCategories.forEach { category ->
                                    val groups = groupedPreferences[category].orEmpty()
                                    val totalItems = groups.sumOf { pref ->
                                        when (pref) {
                                            is Preference.PreferenceGroup -> pref.preferenceItems.size
                                            is Preference.PreferenceItem<*, *> -> 1
                                        }
                                    }
                                    val badgeText = when (category) {
                                        SettingCategory.Sources -> "$installedExtCount plugins"
                                        SettingCategory.Storage -> formatByteSize(cacheBytes)
                                        SettingCategory.BackupAndUpdates ->
                                            updateCheck?.takeIf { it.shouldUpdate }?.updateVersion?.let { "v$it ↑" }
                                                ?: if (updateSnapshot.unreadCount > 0) {
                                                    "${updateSnapshot.unreadCount} new ch"
                                                } else {
                                                    "v${BuildConfig.VERSION_NAME}"
                                                }
                                        SettingCategory.Reader ->
                                            if (totalReadMs > 0L) formatReadingDuration(totalReadMs) else "$totalItems options"
                                        SettingCategory.Appearance -> "${UIPreferences.APPEARANCE_PRESETS.size} presets"
                                        SettingCategory.Advanced -> "$totalItems tools"
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                    ) {
                                        SettingCategoryFolderCard(
                                            category = category,
                                            itemCount = totalItems,
                                            statusBadge = badgeText,
                                            onClick = { onSelectCategory(category) },
                                            modifier = Modifier.fillMaxHeight(),
                                        )
                                    }
                                }
                                repeat(columns - rowCategories.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }

                        item(key = "community_footer_bar") {
                            CommunityProjectLinksBar(
                                onOpenGitHub = {
                                    openInBrowser("https://github.com/AncientSunGod/Novel-Intent")
                                },
                                onOpenDiscord = {
                                    openInBrowser("https://discord.gg/5Hus6fM")
                                },
                                onOpenNotices = {
                                    openInBrowser("https://github.com/AncientSunGod/Novel-Intent/blob/main/NOTICE.md")
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    fun getFilePreference(
        storage: FileStorage,
        store: AndroidPreferenceStore,
        name: String,
    ): Preference.PreferenceItem.ListPreference<String> {
        val context = LocalContext.current
        val epubPathStore = storage.toPreference(context, store)

        val pathPicker =
            rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
                // It lies, it can be null if file manager quits.
                if (uri == null) return@rememberLauncherForActivityResult
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                } catch (t: Throwable) {
                    // remote shit can throw
                    logError(t)
                }
                storage.setLocation(context, uri)
            }
        return Preference.PreferenceItem.ListPreference(
            title = name,
            icon = painterResource(R.drawable.folder_24px),
            preference = epubPathStore,
            subtitleProvider = { _, _ ->
                storage.getVisualLocation(context)
            },
            entries =
                persistentMapOf(
                    storage.defaultLocation to storage.defaultLocation,
                    "Custom" to stringResource(R.string.select_location)
                ).toPersistentMap(),
            onValueChanged = { value ->
                when (value) {
                    "Custom" -> {
                        try {
                            pathPicker.launch(Uri.EMPTY)
                        } catch (t: Throwable) {
                            logError(t)
                            showToast(t.toString())
                        }
                    }

                    else -> storage.setLocation(context, null)
                }
                return@ListPreference false
            }
        )
    }

    @Composable
    override fun getPreferences(): List<Preference> {
        val grouped = buildPreferencesByCategory()
        return SettingCategory.entries.flatMap { grouped[it].orEmpty() }
    }

    @Composable
    private fun buildPreferencesByCategory(
        cacheBytes: Long = 0L,
        clearingCache: Boolean = false,
        onClearCache: () -> Unit = {},
        totalReadMs: Long = 0L,
        updateCheck: InAppUpdater.Companion.Update? = InAppUpdater.cachedUpdateCheck,
    ): Map<SettingCategory, List<Preference>> {
        val context = LocalContext.current
        val store = remember(context) { AndroidPreferenceStore(context) }
        val scope = rememberCoroutineScope()
        val settings = rememberAppSettings()
        val extensionRevision by ExtensionProviderRegistry.revision.collectAsState()
        val logcat =
            getFilePreference(FileHelper.logcat, store, stringResource(R.string.log_cat_location))
        val backup =
            getFilePreference(FileHelper.backup, store, stringResource(R.string.backup_location))
        val downloads =
            getFilePreference(FileHelper.epub, store, stringResource(R.string.download_path_pref))

        val syncBookmarksEnabled by settings.sync.syncBookmarks.collectAsState()
        val syncSettingsEnabled by settings.sync.syncSettings.collectAsState()
        val syncProgressEnabled by settings.sync.syncProgress.collectAsState()
        val currentBackupScope = remember(syncBookmarksEnabled, syncSettingsEnabled, syncProgressEnabled) {
            BackupUtils.BackupScope(
                includeBookmarks = syncBookmarksEnabled,
                includeSettings = syncSettingsEnabled,
                includeProgress = syncProgressEnabled,
            )
        }
        var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
        var pendingRestoreSummary by remember { mutableStateOf<BackupUtils.BackupSummary?>(null) }

        val restoreFileSelector =
            rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                scope.launch {
                    BackupUtils.inspectBackup(context, uri).onFailure { error ->
                        logError(error)
                        showToast(
                            txt(R.string.restore_failed_format, error.message ?: error.toString())
                        )
                    }.onSuccess { summary ->
                        pendingRestoreUri = uri
                        pendingRestoreSummary = summary
                    }
                }
            }

        if (pendingRestoreUri != null && pendingRestoreSummary != null) {
            val summary = pendingRestoreSummary!!
            val targetUri = pendingRestoreUri!!
            val glassStyle = LocalGlassStyle.current
            val dialogShape = GlassCardShape()
            val formattedDate = remember(summary.createdAt) {
                if (summary.createdAt > 0L) {
                    SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault()).format(Date(summary.createdAt))
                } else {
                    "Unknown date"
                }
            }
            EnableDialogWindowBlur()
            AlertDialog(
                onDismissRequest = {
                    pendingRestoreUri = null
                    pendingRestoreSummary = null
                },
                containerColor = crystalDialogContainerColor(),
                shape = dialogShape,
                modifier = Modifier.liquidGlass(
                    shape = dialogShape,
                    borderAlpha = (glassStyle.borderAlpha * 1.15f).coerceAtLeast(0.16f),
                    accentGlow = true,
                ),
                title = {
                    Text(
                        text = "Restore Backup Preview",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "${summary.appName} · v${summary.schemaVersion} · $formattedDate",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(shape = RoundedCornerShape(14.dp)),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text("Bookmarks: ${summary.bookmarkCount}", style = MaterialTheme.typography.bodyMedium)
                                Text("Downloaded novels: ${summary.downloadCount}", style = MaterialTheme.typography.bodyMedium)
                                Text("Custom folders: ${summary.customCategoryCount}", style = MaterialTheme.typography.bodyMedium)
                                if (summary.collectionPackCount > 0) {
                                    Text(
                                        "Collection files: ${summary.collectionPackCount} (${summary.collectionNovelCount} books)",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                                Text("App & reader settings: ${summary.settingsCount}", style = MaterialTheme.typography.bodyMedium)
                                if (summary.extensionCount > 0 || summary.extensionRepoCount > 0) {
                                    Text(
                                        "LNReader extensions: ${summary.extensionCount} (${summary.extensionRepoCount} repos)",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                                Text("Progress & history entries: ${summary.progressCount}", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        Text(
                            text = "Safe Merge keeps existing novel covers, merges custom folders, and respects your Cloud Sync toggles.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                confirmButton = {
                    Button(
                        shape = RoundedCornerShape(14.dp),
                        onClick = {
                            pendingRestoreUri = null
                            pendingRestoreSummary = null
                            scope.launch {
                                BackupUtils.restoreFromUri(
                                    context = context,
                                    uri = targetUri,
                                    scope = currentBackupScope,
                                    mergeExisting = true,
                                ).onFailure { error ->
                                    logError(error)
                                    showToast(txt(R.string.restore_failed_format, error.message ?: error.toString()))
                                }.onSuccess {
                                    showToast(R.string.restore_success, Toast.LENGTH_LONG)
                                    activity?.recreate()
                                }
                            }
                        }
                    ) {
                        Text("Safe Merge")
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(
                            onClick = {
                                pendingRestoreUri = null
                                pendingRestoreSummary = null
                                scope.launch {
                                    BackupUtils.restoreFromUri(
                                        context = context,
                                        uri = targetUri,
                                        scope = currentBackupScope,
                                        mergeExisting = false,
                                    ).onFailure { error ->
                                        logError(error)
                                        showToast(txt(R.string.restore_failed_format, error.message ?: error.toString()))
                                    }.onSuccess {
                                        showToast(R.string.restore_success, Toast.LENGTH_LONG)
                                        activity?.recreate()
                                    }
                                }
                            }
                        ) {
                            Text("Replace")
                        }
                        TextButton(
                            onClick = {
                                pendingRestoreUri = null
                                pendingRestoreSummary = null
                            }
                        ) {
                            Text(stringResource(R.string.cancel))
                        }
                    }
                },
            )
        }

        val wallpaperPicker =
            rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                } catch (t: Throwable) {
                    logError(t)
                }
                settings.ui.wallpaperUri.set(uri.toString())
                showToast("Wallpaper updated", Toast.LENGTH_SHORT)
            }

        val localeEntries = remember {
            arrayListOf(
                /* begin language list */
                ("en" to "English"),
                ("tr" to "Türkçe"),
                ("es" to "Español"),
                ("ru" to "Русский"),
                /* end language list */
            ).sortedBy { it.second.lowercase() }.map { (code, name) ->
                val flag = SubtitleHelper.getFlagFromIso(code) ?: "🌐"
                code to "$flag $name"
            }.associate { it }.toPersistentMap()
        }

        val languageGroup = Preference.PreferenceGroup(
            title = stringResource(R.string.general_settings),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    icon = painterResource(R.drawable.language_korean_latin_24px),
                    title = stringResource(R.string.locale_settings),
                    preference = settings.ui.locale,
                    entries = localeEntries,
                ),
            ),
        )

        val providerLangEntries = remember(extensionRevision) {
            apis.map { api ->
                val lang = api.lang
                val langName = SubtitleHelper.fromTwoLettersToLanguage(lang) ?: lang.uppercase()
                lang to langName
            }.sortedBy { it.second.lowercase() }.map { (code, name) ->
                val flag = SubtitleHelper.getFlagFromIso(code) ?: "🌐"
                code to "$flag $name"
            }.associate { it }.toPersistentMap()
        }

        val providerEntries = remember(extensionRevision) {
            apis.associate { it.name to "${SubtitleHelper.getFlagFromIso(it.lang) ?: "🌐"} ${it.name}" }
                .toPersistentMap()
        }

        val sourcesGroup = Preference.PreferenceGroup(
            title = "Built-in & Active Sources",
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.MultiSelectListPreference(
                    icon = painterResource(R.drawable.plugin_lang),
                    title = stringResource(R.string.provider_lang_settings),
                    preference = settings.provider.searchLangList,
                    entries = providerLangEntries,
                ),
                Preference.PreferenceItem.MultiSelectListPreference(
                    icon = painterResource(R.drawable.extension_24px),
                    title = stringResource(R.string.search_providers),
                    preference = settings.provider.searchProvidersList,
                    entries = providerEntries,
                    subtitleProvider = { v, _ ->
                        stringResource(R.string.active_providers, v.size)
                    }),
                Preference.PreferenceItem.CustomPreference(
                    title = "Provider Diagnostics",
                    content = {
                        var diagnosticsOpen by remember { mutableStateOf(false) }
                        TextPreferenceWidget(
                            title = "Provider Diagnostics",
                            subtitle = "Test active providers and LNReader extensions for search, chapter loading, latency, and Cloudflare blocks.",
                            icon = painterResource(R.drawable.ic_baseline_tune_24),
                            onPreferenceClick = { diagnosticsOpen = true },
                        )
                        if (diagnosticsOpen) {
                            ProviderDiagnosticsDialog(
                                onDismiss = { diagnosticsOpen = false },
                            )
                        }
                    },
                ),
                Preference.PreferenceItem.CustomPreference(
                    title = "Show hidden / legacy providers",
                    content = {
                        var showLegacy by remember {
                            mutableStateOf(
                                com.lagradost.quicknovel.util.Apis
                                    .isShowHiddenLegacyProvidersEnabled(context)
                            )
                        }
                        val hiddenNames = remember {
                            com.lagradost.quicknovel.util.Apis.hiddenLegacyProviderNames()
                        }
                        fun applyToggle(newValue: Boolean) {
                            showLegacy = newValue
                            val legacySet = hiddenNames.toSet()
                            val current = settings.provider.searchProvidersList.get()
                            settings.provider.searchProvidersList.set(
                                if (newValue) current + legacySet else current - legacySet
                            )
                            com.lagradost.quicknovel.util.Apis
                                .setShowHiddenLegacyProvidersEnabled(context, newValue)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { applyToggle(!showLegacy) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "Show hidden / legacy providers",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = if (hiddenNames.isNotEmpty()) {
                                        "Hidden by default (${hiddenNames.joinToString(", ")}). Toggle on to show them in Search & Providers anytime."
                                    } else {
                                        "Show archived or currently offline built-in providers in Search & Providers."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = showLegacy,
                                onCheckedChange = { applyToggle(it) },
                            )
                        }
                    },
                ),
            )
        )

        val extensionsGroup = Preference.PreferenceGroup(
            title = "Extensions",
            preferenceItems = persistentListOf(
                    Preference.PreferenceItem.CustomPreference(
                        title = "Cloudflare verification helper",
                        content = {
                            var enabled by remember {
                                mutableStateOf(
                                    com.lagradost.quicknovel.extensions.ExtensionHttpClient
                                        .isCloudflareRecoveryEnabled()
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Retry blocked LNReader requests in the in-app browser",
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 12.dp),
                                    )
                                    Switch(
                                        checked = enabled,
                                        onCheckedChange = { value ->
                                            enabled = value
                                            com.lagradost.quicknovel.extensions.ExtensionHttpClient
                                                .setCloudflareRecoveryEnabled(value)
                                        },
                                    )
                                }
                                Text(
                                    "When a site returns a browser-verification response, Novel Intent can open its browser session once and retry with the site's returned cookies. The site still controls access.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                    ),
                    Preference.PreferenceItem.CustomPreference(
                        title = "Extension repositories",
                        content = {
                            var repositoryDialogOpen by remember { mutableStateOf(false) }
                            var repositoryUrlInput by remember { mutableStateOf("") }
                            var extensionRepositories by remember { mutableStateOf(emptyList<String>()) }
                            var extensionListings by remember { mutableStateOf(emptyList<com.lagradost.quicknovel.extensions.ExtensionListing>()) }
                            var installedExtensions by remember { mutableStateOf(emptyList<InstalledExtension>()) }
                            LaunchedEffect(extensionRevision) {
                                withContext(Dispatchers.IO) {
                                    extensionRepositories = com.lagradost.quicknovel.extensions.ExtensionRepositoryManager.getRepositories(context)
                                    installedExtensions = com.lagradost.quicknovel.extensions.ExtensionRepositoryManager.getInstalledExtensions(context)
                                }
                            }
                            var repositoryStatus by remember { mutableStateOf("Add an LNReader-compatible repository manifest URL.") }
                            var repositoryRefreshing by remember { mutableStateOf(false) }
                            var extensionSearchQuery by remember { mutableStateOf("") }
                            var selectedLanguageFilter by remember { mutableStateOf("All") }
                            var pendingExtensionInstall by remember { mutableStateOf<com.lagradost.quicknovel.extensions.ExtensionListing?>(null) }
                            var pendingExtensionUpdateAll by remember { mutableStateOf<List<com.lagradost.quicknovel.extensions.ExtensionListing>?>(null) }
                            var updatingAllExtensions by remember { mutableStateOf(false) }
                            var pendingExtensionSettings by remember { mutableStateOf<InstalledExtension?>(null) }
                            var pluginSettings by remember { mutableStateOf(emptyList<ExtensionSetting>()) }
                            var pluginSettingsLoading by remember { mutableStateOf(false) }
                            var pluginSettingsSaving by remember { mutableStateOf(false) }
                            var pluginSettingsStatus by remember { mutableStateOf("") }
                            val availableLanguages = remember(extensionListings) {
                                listOf("All") + extensionListings
                                    .mapNotNull { it.language.trim().takeIf(String::isNotEmpty) }
                                    .distinct()
                                    .sorted()
                            }
                            val outdatedUpdatesById = remember(installedExtensions, extensionListings) {
                                buildMap<String, com.lagradost.quicknovel.extensions.ExtensionListing> {
                                    for (installed in installedExtensions) {
                                        val candidates = extensionListings.filter { it.id == installed.id }
                                        val preferred = candidates.firstOrNull {
                                            it.repositoryUrl == installed.repositoryUrl
                                        } ?: candidates.firstOrNull()
                                        if (preferred != null && preferred.version != installed.version) {
                                            put(installed.id, preferred)
                                        }
                                    }
                                }
                            }
                            val outdatedUpdateListings = remember(outdatedUpdatesById) {
                                outdatedUpdatesById.values.toList()
                            }
                            val filteredExtensionListings = remember(extensionListings, selectedLanguageFilter, extensionSearchQuery) {
                                val query = extensionSearchQuery.trim()
                                extensionListings.filter { entry ->
                                    val matchesLanguage = selectedLanguageFilter == "All" ||
                                        entry.language.equals(selectedLanguageFilter, ignoreCase = true)
                                    val matchesQuery = query.isBlank() ||
                                        entry.name.contains(query, ignoreCase = true) ||
                                        entry.site.contains(query, ignoreCase = true) ||
                                        entry.language.contains(query, ignoreCase = true) ||
                                        entry.id.contains(query, ignoreCase = true)
                                    matchesLanguage && matchesQuery
                                }
                            }

                            fun syncInstalledExtensionProviders() {
                                val extensionProviders = getInstalledExtensionProviderInfo(context)
                                settings.provider.searchProvidersList.set(
                                    settings.provider.searchProvidersList.get() + extensionProviders.map { it.name }
                                )
                                settings.provider.searchLangList.set(
                                    settings.provider.searchLangList.get() + extensionProviders.map { it.lang }
                                )
                                APIRepository.providersActive = context.getApiSettings()
                                com.lagradost.quicknovel.extensions.ExtensionProviderRegistry.notifyChanged()
                            }

                            fun updateAllExtensions(targets: List<com.lagradost.quicknovel.extensions.ExtensionListing>) {
                                if (targets.isEmpty() || updatingAllExtensions) return
                                updatingAllExtensions = true
                                repositoryStatus = "Updating ${targets.size} extension(s)…"
                                scope.launch {
                                    var updatedCount = 0
                                    var failedCount = 0
                                    withContext(Dispatchers.IO) {
                                        targets.forEach { entry ->
                                            val result = com.lagradost.quicknovel.extensions.ExtensionRepositoryManager.install(context, entry)
                                            if (result.isSuccess) {
                                                updatedCount++
                                            } else {
                                                failedCount++
                                            }
                                        }
                                    }
                                    installedExtensions = com.lagradost.quicknovel.extensions.ExtensionRepositoryManager.getInstalledExtensions(context)
                                    syncInstalledExtensionProviders()
                                    updatingAllExtensions = false
                                    repositoryStatus = buildString {
                                        append("Updated $updatedCount extension(s)")
                                        if (failedCount > 0) append(" ($failedCount failed)")
                                        append(". Providers refreshed.")
                                    }
                                }
                            }

                            fun openPluginSettings(extension: InstalledExtension) {
                                pendingExtensionSettings = extension
                                pluginSettings = emptyList()
                                pluginSettingsStatus = ""
                                pluginSettingsLoading = true
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        ExtensionSettingsManager.getSettings(context, extension)
                                    }
                                    result.onSuccess { entries ->
                                        pluginSettings = entries
                                        if (entries.isEmpty()) {
                                            pluginSettingsStatus = "This extension does not declare configurable settings."
                                        }
                                    }.onFailure { error ->
                                        pluginSettingsStatus = error.message ?: "Could not load extension settings."
                                    }
                                    pluginSettingsLoading = false
                                }
                            }

                            fun updatePluginSetting(key: String, value: Any?) {
                                pluginSettings = pluginSettings.map { setting ->
                                    if (setting.key == key) setting.copy(value = value) else setting
                                }
                            }

                            fun refreshExtensionCatalog() {
                                repositoryRefreshing = true
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        ExtensionRepositoryManager.refresh(context)
                                    }
                                    result.onSuccess { entries ->
                                        extensionListings = entries
                                        val warning = ExtensionRepositoryManager.lastRefreshWarning
                                        repositoryStatus = if (warning == null) {
                                            "Loaded ${entries.size} extension listings."
                                        } else {
                                            "Loaded ${entries.size} extension listings, with warning: $warning"
                                        }
                                    }.onFailure { error ->
                                        repositoryStatus = error.message ?: "Could not refresh repositories."
                                    }
                                    repositoryRefreshing = false
                                    extensionRepositories = ExtensionRepositoryManager.getRepositories(context)
                                    installedExtensions = ExtensionRepositoryManager.getInstalledExtensions(context)
                                }
                            }

                            val extensionsWidgetSubtitle = when {
                                outdatedUpdateListings.isNotEmpty() ->
                                    "${installedExtensions.size} installed · ${outdatedUpdateListings.size} update(s) available"
                                installedExtensions.isNotEmpty() ->
                                    "${installedExtensions.size} installed · Add LNReader repositories, filter by language, and update sources."
                                else ->
                                    "Add LNReader repositories, filter by language, and install sources."
                            }
                            TextPreferenceWidget(
                                title = "Extension repositories",
                                subtitle = extensionsWidgetSubtitle,
                                icon = painterResource(R.drawable.extension_24px),
                                onPreferenceClick = {
                                    extensionRepositories = ExtensionRepositoryManager.getRepositories(context)
                                    installedExtensions = ExtensionRepositoryManager.getInstalledExtensions(context)
                                    repositoryDialogOpen = true
                                    if (extensionRepositories.isNotEmpty() && extensionListings.isEmpty() && !repositoryRefreshing) {
                                        refreshExtensionCatalog()
                                    }
                                }
                            )
                            if (repositoryDialogOpen) {
                                val officialAdded = extensionRepositories.any {
                                    it.equals(ExtensionRepositoryManager.OFFICIAL_LNREADER_REPO_URL, ignoreCase = true)
                                }
                                ExtensionsManagerDialog(
                                    officialAdded = officialAdded,
                                    extensionRepositories = extensionRepositories,
                                    extensionListings = extensionListings,
                                    filteredExtensionListings = filteredExtensionListings,
                                    installedExtensions = installedExtensions,
                                    outdatedUpdatesById = outdatedUpdatesById,
                                    updatingAllExtensions = updatingAllExtensions,
                                    availableLanguages = availableLanguages,
                                    selectedLanguageFilter = selectedLanguageFilter,
                                    onSelectLanguageFilter = { selectedLanguageFilter = it },
                                    extensionSearchQuery = extensionSearchQuery,
                                    onExtensionSearchQueryChange = { extensionSearchQuery = it },
                                    repositoryUrlInput = repositoryUrlInput,
                                    onRepositoryUrlInputChange = { repositoryUrlInput = it },
                                    repositoryStatus = repositoryStatus,
                                    repositoryRefreshing = repositoryRefreshing,
                                    onAddOfficialRepo = {
                                        ExtensionRepositoryManager.addRepository(
                                            context,
                                            ExtensionRepositoryManager.OFFICIAL_LNREADER_REPO_URL,
                                        ).onSuccess { updated ->
                                            extensionRepositories = updated
                                            refreshExtensionCatalog()
                                        }.onFailure { error ->
                                            repositoryStatus = error.message ?: "Could not add official LNReader repo."
                                        }
                                    },
                                    onAddCustomRepo = {
                                        ExtensionRepositoryManager.addRepository(context, repositoryUrlInput)
                                            .onSuccess { updated ->
                                                extensionRepositories = updated
                                                repositoryUrlInput = ""
                                                refreshExtensionCatalog()
                                            }.onFailure { error ->
                                                repositoryStatus = error.message ?: "Could not add repository."
                                            }
                                    },
                                    onRemoveRepo = { repository ->
                                        extensionRepositories = ExtensionRepositoryManager.removeRepository(context, repository)
                                        extensionListings = extensionListings.filterNot { it.repositoryUrl == repository }
                                        repositoryStatus = "Repository removed."
                                    },
                                    onRefreshCatalog = { refreshExtensionCatalog() },
                                    onInstallExtension = { entry -> pendingExtensionInstall = entry },
                                    onUpdateAllExtensions = {
                                        if (outdatedUpdateListings.isNotEmpty()) {
                                            pendingExtensionUpdateAll = outdatedUpdateListings
                                        }
                                    },
                                    onOpenExtensionSettings = { installed -> openPluginSettings(installed) },
                                    onUninstallExtension = { installed ->
                                        val removedProvider = getInstalledExtensionProviderInfo(context)
                                            .firstOrNull { it.id == installed.id }
                                        val removed = ExtensionRepositoryManager.uninstall(context, installed.id)
                                        installedExtensions = ExtensionRepositoryManager.getInstalledExtensions(context)
                                        if (removed) {
                                            removedProvider?.let { provider ->
                                                settings.provider.searchProvidersList.set(
                                                    settings.provider.searchProvidersList.get() - provider.name
                                                )
                                            }
                                            APIRepository.providersActive = context.getApiSettings()
                                            com.lagradost.quicknovel.extensions.ExtensionProviderRegistry.notifyChanged()
                                            repositoryStatus = "${installed.name} uninstalled. Providers refreshed."
                                        } else {
                                            repositoryStatus = "Could not uninstall ${installed.name}."
                                        }
                                    },
                                    onDismiss = { repositoryDialogOpen = false },
                                )
                            }
                            if (pendingExtensionSettings != null) {
                                val settingsExtension = pendingExtensionSettings!!
                                val dialogStyle = LocalGlassStyle.current
                                val dialogShape = GlassCardShape()
                                EnableDialogWindowBlur()
                                AlertDialog(
                                    onDismissRequest = {
                                        if (!pluginSettingsSaving) pendingExtensionSettings = null
                                    },
                                    containerColor = crystalDialogContainerColor(),
                                    shape = dialogShape,
                                    modifier = Modifier.liquidGlass(
                                        shape = dialogShape,
                                        borderAlpha = (dialogStyle.borderAlpha * 1.15f).coerceAtLeast(0.16f),
                                        accentGlow = true,
                                    ),
                                    title = { Text("${settingsExtension.name} settings", fontWeight = FontWeight.Bold) },
                                    text = {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            when {
                                                pluginSettingsLoading -> Text("Loading plugin settings…")
                                                pluginSettings.isEmpty() -> Text(pluginSettingsStatus.ifBlank { "No settings are declared by this extension." })
                                                else -> LazyColumn(
                                                    modifier = Modifier.fillMaxWidth().height(360.dp),
                                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    items(pluginSettings, key = { it.key }, contentType = { "plugin_setting" }) { setting ->
                                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                            Text(setting.label, style = MaterialTheme.typography.titleSmall)
                                                            when (setting.type) {
                                                                "Switch" -> Row(
                                                                    modifier = Modifier.fillMaxWidth(),
                                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                                ) {
                                                                    Text(if (setting.value == true) "Enabled" else "Disabled")
                                                                    Switch(
                                                                        checked = setting.value == true,
                                                                        onCheckedChange = { value -> updatePluginSetting(setting.key, value) }
                                                                    )
                                                                }
                                                                "Select" -> {
                                                                    if (setting.options.isEmpty()) {
                                                                        Text("No options are available for this setting.")
                                                                    } else {
                                                                        setting.options.forEach { option ->
                                                                            Row(
                                                                                modifier = Modifier.fillMaxWidth(),
                                                                                horizontalArrangement = Arrangement.Start
                                                                            ) {
                                                                                RadioButton(
                                                                                    selected = setting.value == option.value,
                                                                                    onClick = { updatePluginSetting(setting.key, option.value) }
                                                                                )
                                                                                Text(option.label, modifier = Modifier.padding(top = 12.dp))
                                                                            }
                                                                        }
                                                                    }
                                                                }
                                                                "CheckboxGroup" -> {
                                                                    val selected = (setting.value as? List<*>)
                                                                        ?.filterIsInstance<String>().orEmpty()
                                                                    if (setting.options.isEmpty()) {
                                                                        Text("No options are available for this setting.")
                                                                    } else {
                                                                        setting.options.forEach { option ->
                                                                            Row(
                                                                                modifier = Modifier.fillMaxWidth(),
                                                                                horizontalArrangement = Arrangement.Start
                                                                            ) {
                                                                                Checkbox(
                                                                                    checked = option.value in selected,
                                                                                    onCheckedChange = { checked ->
                                                                                        val updated = if (checked) {
                                                                                            (selected + option.value).distinct()
                                                                                        } else {
                                                                                            selected - option.value
                                                                                        }
                                                                                        updatePluginSetting(setting.key, updated)
                                                                                    }
                                                                                )
                                                                                Text(option.label, modifier = Modifier.padding(top = 12.dp))
                                                                            }
                                                                        }
                                                                    }
                                                                }
                                                                else -> OutlinedTextField(
                                                                    value = setting.value as? String ?: "",
                                                                    onValueChange = { value -> updatePluginSetting(setting.key, value) },
                                                                    label = { Text(setting.label) },
                                                                    singleLine = true,
                                                                    modifier = Modifier.fillMaxWidth()
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            if (pluginSettingsStatus.isNotBlank() && pluginSettings.isNotEmpty()) {
                                                Text(pluginSettingsStatus, style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                    },
                                    confirmButton = {
                                        TextButton(
                                            enabled = !pluginSettingsLoading && !pluginSettingsSaving && pluginSettings.isNotEmpty(),
                                            onClick = {
                                                pluginSettingsSaving = true
                                                pluginSettingsStatus = ""
                                                scope.launch {
                                                    val result = withContext(Dispatchers.IO) {
                                                        ExtensionSettingsManager.saveSettings(
                                                            context,
                                                            settingsExtension,
                                                            pluginSettings
                                                        )
                                                    }
                                                    result.onSuccess {
                                                        pendingExtensionSettings = null
                                                        pluginSettingsStatus = ""
                                                    }.onFailure { error ->
                                                        pluginSettingsStatus = error.message ?: "Could not save extension settings."
                                                    }
                                                    pluginSettingsSaving = false
                                                }
                                            }
                                        ) { Text(if (pluginSettingsSaving) "Saving…" else "Save") }
                                    },
                                    dismissButton = {
                                        TextButton(
                                            enabled = !pluginSettingsSaving,
                                            onClick = { pendingExtensionSettings = null }
                                        ) { Text("Cancel") }
                                    }
                                )
                            }
                            if (pendingExtensionInstall != null) {
                                val entry = pendingExtensionInstall!!
                                val isUpdate = installedExtensions.any { it.id == entry.id }
                                val dialogStyle = LocalGlassStyle.current
                                val dialogShape = GlassCardShape()
                                EnableDialogWindowBlur()
                                AlertDialog(
                                    onDismissRequest = { pendingExtensionInstall = null },
                                    containerColor = crystalDialogContainerColor(),
                                    shape = dialogShape,
                                    modifier = Modifier.liquidGlass(
                                        shape = dialogShape,
                                        borderAlpha = (dialogStyle.borderAlpha * 1.15f).coerceAtLeast(0.16f),
                                        accentGlow = true,
                                    ),
                                    title = { Text(if (isUpdate) "Update ${entry.name}?" else "Install ${entry.name}?", fontWeight = FontWeight.Bold) },
                                    text = {
                                        Text(
                                            "Extensions are third-party JavaScript. This compatibility runtime is partial and currently executes extension code inside Novel Intent's app process. Only install from a source you trust."
                                        )
                                    },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            pendingExtensionInstall = null
                                            repositoryStatus = if (isUpdate) "Updating ${entry.name}…" else "Downloading ${entry.name}…"
                                            scope.launch {
                                                val result = withContext(Dispatchers.IO) {
                                                    com.lagradost.quicknovel.extensions.ExtensionRepositoryManager.install(context, entry)
                                                }
                                                result.onSuccess {
                                                    installedExtensions = com.lagradost.quicknovel.extensions.ExtensionRepositoryManager.getInstalledExtensions(context)
                                                    val extensionProviders = getInstalledExtensionProviderInfo(context)
                                                    settings.provider.searchProvidersList.set(
                                                        settings.provider.searchProvidersList.get() + extensionProviders.map { it.name }
                                                    )
                                                    settings.provider.searchLangList.set(
                                                        settings.provider.searchLangList.get() + extensionProviders.map { it.lang }
                                                    )
                                                    APIRepository.providersActive = context.getApiSettings()
                                                    com.lagradost.quicknovel.extensions.ExtensionProviderRegistry.notifyChanged()
                                                    repositoryStatus = "${entry.name} installed. Providers refreshed."
                                                }.onFailure { error ->
                                                    repositoryStatus = error.message ?: "Could not install ${entry.name}."
                                                }
                                            }
                                        }) { Text(if (isUpdate) "Update anyway" else "Install anyway") }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { pendingExtensionInstall = null }) { Text("Cancel") }
                                    }
                                )
                            }
                            if (pendingExtensionUpdateAll != null) {
                                val targets = pendingExtensionUpdateAll!!
                                val dialogStyle = LocalGlassStyle.current
                                val dialogShape = GlassCardShape()
                                EnableDialogWindowBlur()
                                AlertDialog(
                                    onDismissRequest = { pendingExtensionUpdateAll = null },
                                    containerColor = crystalDialogContainerColor(),
                                    shape = dialogShape,
                                    modifier = Modifier.liquidGlass(
                                        shape = dialogShape,
                                        borderAlpha = (dialogStyle.borderAlpha * 1.15f).coerceAtLeast(0.16f),
                                        accentGlow = true,
                                    ),
                                    title = { Text("Update ${targets.size} extension(s)?", fontWeight = FontWeight.Bold) },
                                    text = {
                                        Text(
                                            "Updates will download the latest extension bundles (${targets.joinToString { it.name }}). Extensions execute JavaScript inside Novel Intent's process."
                                        )
                                    },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            pendingExtensionUpdateAll = null
                                            updateAllExtensions(targets)
                                        }) { Text("Update All") }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { pendingExtensionUpdateAll = null }) { Text("Cancel") }
                                    }
                                )
                            }
                        }
                    )
                )
        )

        val themeNameValues = stringArrayResource(R.array.themes_names_values)
        val themeNames = stringArrayResource(R.array.themes_names)
        val themeEntries = remember(themeNameValues, themeNames) {
            themeNameValues.zip(themeNames).associate { it }.toPersistentMap().let { mapping ->
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) { // remove monet on android 11 and less
                    mapping.removing("Monet")
                } else {
                    mapping
                }
            }
        }
        val overlayValues = stringArrayResource(R.array.themes_overlay_names_values)
        val overlayNames = stringArrayResource(R.array.themes_overlay_names)
        val primaryColorEntries = remember(overlayValues, overlayNames) {
            overlayValues.zip(overlayNames).associate { it }.toPersistentMap().let { mapping ->
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) { // remove monet on android 11 and less
                    mapping.removing("Monet").removing("Monet2")
                } else {
                    mapping
                }
            }
        }
        val ratingValues = stringArrayResource(R.array.RatingFormatData)
        val ratingNames = stringArrayResource(R.array.RatingFormat)
        val ratingEntries = remember(ratingValues, ratingNames) {
            ratingValues.zip(ratingNames).associate { it }.toPersistentMap()
        }

        val themeGroup = Preference.PreferenceGroup(
                title = stringResource(R.string.theme),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.ListPreference(
                        icon = painterResource(R.drawable.palette_24px),
                        title = stringResource(R.string.theme),
                        preference = settings.ui.theme,
                        entries = themeEntries,
                        iconProvider = { k, _ ->
                            val theme = modeToTheme(perfToMode(k), CloudStreamPrimaryColor.NORMAL)
                            RoundColor(theme.background)
                        }
                    ),
                    Preference.PreferenceItem.ListPreference(
                        icon = painterResource(R.drawable.colors_24px),
                        title = stringResource(R.string.primary_color_settings),
                        preference = settings.ui.primaryColor,
                        entries = primaryColorEntries,
                        iconProvider = { k, _ ->
                            val color = perfToColor(k)
                            RoundColor(color.color)
                        }
                    ),
                    Preference.PreferenceItem.ListPreference(
                        icon = painterResource(R.drawable.star_24px),
                        title = stringResource(R.string.rating_format),
                        preference = settings.ui.ratingFormat,
                        entries = ratingEntries,
                    ),
                )
        )

        val presetsGroup = Preference.PreferenceGroup(
                title = "Appearance & Presets",
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.CustomPreference(
                        title = "Live Theme & Glass Preview",
                        content = {
                            val opacity by settings.ui.glassOpacity.collectAsState()
                            val blurPercent by settings.ui.glassBlurPercent.collectAsState()
                            val border by settings.ui.glassBorderIntensity.collectAsState()
                            val radius by settings.ui.glassCornerRadius.collectAsState()
                            val glow by settings.ui.glassAccentGlow.collectAsState()
                            val compact by settings.ui.compactDensity.collectAsState()
                            val borderStyle by settings.ui.cardBorderStyle.collectAsState()
                            val fontScale by settings.ui.appFontScalePercent.collectAsState()
                            val perfMode by settings.ui.performanceMode.collectAsState()
                            val accentGradient by settings.ui.accentGradientEnabled.collectAsState()
                            val accentEndColor by settings.ui.accentGradientEndColor.collectAsState()

                            val primaryColor = MaterialTheme.colorScheme.primary
                            val accentBrush = remember(accentGradient, primaryColor, accentEndColor) {
                                if (accentGradient) {
                                    Brush.horizontalGradient(
                                        listOf(
                                            primaryColor,
                                            Color(accentEndColor),
                                        )
                                    )
                                } else {
                                    SolidColor(primaryColor)
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .liquidGlass(shape = GlassCardShape(), accentGlow = true)
                                        .padding(if (compact) 10.dp else 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Text(
                                            text = "Live Appearance Preview",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onBackground,
                                        )
                                        Text(
                                            text = "${borderStyle.replaceFirstChar { it.uppercase() }} · ${radius}dp · Opacity ${opacity}% · Blur ${blurPercent}% · Font ${fontScale}%${if (perfMode) " · Perf" else ""}${if (glow) " · Glow" else ""}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .padding(start = 10.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(brush = accentBrush)
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                    ) {
                                        Text(
                                            text = if (accentGradient) "Gradient" else "Accent",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }

                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    items(
                                        items = UIPreferences.APPEARANCE_PRESETS,
                                        key = { it.id },
                                        contentType = { "preset_chip" },
                                    ) { preset ->
                                        AppearancePresetChip(
                                            preset = preset,
                                            onClick = {
                                                settings.ui.applyAppearancePreset(preset.id)
                                                showToast("Applied ${preset.label} preset", Toast.LENGTH_SHORT)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    ),
                    Preference.PreferenceItem.TextPreference(
                        icon = painterResource(R.drawable.restore_page_24px),
                        title = "Reset ALL appearance settings to defaults",
                        subtitle = "Restore theme, colors, glass, wallpaper & layout (keeps TTS & reader voice prefs)",
                        onClick = {
                            settings.ui.resetAppearanceToDefaults()
                            showToast("All appearance settings reset", Toast.LENGTH_SHORT)
                        }
                    ),
                )
        )

        val colorsGroup = Preference.PreferenceGroup(
                title = "Colors & Palettes",
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.colors_24px),
                        title = "Use custom accent color",
                        subtitle = "Override the preset primary accent tint",
                        preference = settings.ui.customAccentEnabled,
                    ),
                    Preference.PreferenceItem.ColorPreference(
                        icon = painterResource(R.drawable.colors_24px),
                        title = "Custom accent color",
                        subtitle = "Tap to pick a custom accent color",
                        enabled = settings.ui.customAccentEnabled.collectAsState().value,
                        preference = settings.ui.customAccentColor,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.colors_24px),
                        title = "Accent gradient highlights",
                        subtitle = "Blend primary accent with a secondary highlight color",
                        preference = settings.ui.accentGradientEnabled,
                    ),
                    Preference.PreferenceItem.ColorPreference(
                        icon = painterResource(R.drawable.colors_24px),
                        title = "Accent gradient end color",
                        subtitle = "Tap to pick the secondary gradient color",
                        enabled = settings.ui.accentGradientEnabled.collectAsState().value,
                        preference = settings.ui.accentGradientEndColor,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.colors_24px),
                        title = "Custom navigation bar selection color",
                        subtitle = "Customize active tab highlight independently of accent",
                        preference = settings.ui.customNavSelectedEnabled,
                    ),
                    Preference.PreferenceItem.ColorPreference(
                        icon = painterResource(R.drawable.colors_24px),
                        title = "Navigation selection color",
                        subtitle = "Tap to pick active tab icon & pill indicator color",
                        enabled = settings.ui.customNavSelectedEnabled.collectAsState().value,
                        preference = settings.ui.customNavSelectedColor,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.palette_24px),
                        title = "Use custom background color",
                        subtitle = "Override screen canvas background color",
                        preference = settings.ui.customBackgroundEnabled,
                    ),
                    Preference.PreferenceItem.ColorPreference(
                        icon = painterResource(R.drawable.palette_24px),
                        title = "Custom background color",
                        subtitle = "Tap to pick a custom background color",
                        enabled = settings.ui.customBackgroundEnabled.collectAsState().value,
                        preference = settings.ui.customBackgroundColor,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.palette_24px),
                        title = "Use custom card & surface color",
                        subtitle = "Override card, sheet, and surface container fill",
                        preference = settings.ui.customSurfaceEnabled,
                    ),
                    Preference.PreferenceItem.ColorPreference(
                        icon = painterResource(R.drawable.palette_24px),
                        title = "Custom card & surface color",
                        subtitle = "Tap to pick a custom card surface color",
                        enabled = settings.ui.customSurfaceEnabled.collectAsState().value,
                        preference = settings.ui.customSurfaceColor,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.article_24px),
                        title = "Use custom text color",
                        subtitle = "Override primary and muted body text colors",
                        preference = settings.ui.customTextEnabled,
                    ),
                    Preference.PreferenceItem.ColorPreference(
                        icon = painterResource(R.drawable.article_24px),
                        title = "Custom text color",
                        subtitle = "Tap to pick a custom text color",
                        enabled = settings.ui.customTextEnabled.collectAsState().value,
                        preference = settings.ui.customTextColor,
                    ),
                    Preference.PreferenceItem.SliderPreference(
                        icon = painterResource(R.drawable.palette_24px),
                        title = "Light theme anti-glare dim (%)",
                        subtitle = "Softens bright white surfaces in light themes",
                        valueString = "${settings.ui.lightGlareDim.collectAsState().value}%",
                        valueRange = 0..25,
                        steps = 0,
                        preference = settings.ui.lightGlareDim,
                    ),
                    Preference.PreferenceItem.TextPreference(
                        icon = painterResource(R.drawable.restore_page_24px),
                        title = "Reset colors to defaults",
                        subtitle = "Clear custom accent, background, surface, text & nav color overrides",
                        onClick = {
                            settings.ui.resetColorsToDefaults()
                            showToast("Color overrides reset", Toast.LENGTH_SHORT)
                        }
                    ),
                )
        )

        val glassGroup = Preference.PreferenceGroup(
                title = "Crystal Glass & Visual Effects",
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.ListPreference(
                        icon = painterResource(R.drawable.palette_24px),
                        title = "Card border style",
                        preference = settings.ui.cardBorderStyle,
                        entries = persistentMapOf(
                            "none" to "None (Borderless)",
                            "subtle" to "Subtle Glass Edge",
                            "glow" to "Accent Edge Glow",
                            "gradient" to "Accent Gradient Stroke",
                            "neon" to "Crisp Neon Accent",
                        ),
                    ),
                    Preference.PreferenceItem.SliderPreference(
                        icon = painterResource(R.drawable.palette_24px),
                        title = "Crystal Glass opacity (%)",
                        subtitle = "Transparency of cards and floating containers",
                        valueString = "${settings.ui.glassOpacity.collectAsState().value}%",
                        valueRange = 40..98,
                        steps = 0,
                        preference = settings.ui.glassOpacity,
                    ),
                    Preference.PreferenceItem.SliderPreference(
                        icon = painterResource(R.drawable.palette_24px),
                        title = stringResource(R.string.glass_blur_percent),
                        subtitle = "Optical frost, aurora depth & backdrop blur intensity",
                        valueString = "${settings.ui.glassBlurPercent.collectAsState().value}%",
                        valueRange = 0..100,
                        steps = 0,
                        preference = settings.ui.glassBlurPercent,
                    ),
                    Preference.PreferenceItem.SliderPreference(
                        icon = painterResource(R.drawable.palette_24px),
                        title = "Glass border intensity (%)",
                        subtitle = "Edge highlight visibility on glass surfaces",
                        valueString = "${settings.ui.glassBorderIntensity.collectAsState().value}%",
                        valueRange = 0..40,
                        steps = 0,
                        preference = settings.ui.glassBorderIntensity,
                    ),
                    Preference.PreferenceItem.SliderPreference(
                        icon = painterResource(R.drawable.palette_24px),
                        title = "Card corner radius (dp)",
                        subtitle = "Roundness of glass cards and containers",
                        valueString = "${settings.ui.glassCornerRadius.collectAsState().value}dp",
                        valueRange = 8..28,
                        steps = 0,
                        preference = settings.ui.glassCornerRadius,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.colors_24px),
                        title = "Accent glass glow",
                        subtitle = "Add subtle accent sheen to glass edges",
                        preference = settings.ui.glassAccentGlow,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.colors_24px),
                        title = "Cover aura glow",
                        subtitle = "Soft color aura extracted from novel covers in Library",
                        preference = settings.ui.coverAuraGlow,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.mobile_arrow_down_24px),
                        title = "Performance mode (60fps)",
                        subtitle = "Simplify glass gradients, aura glows & grid animations for smoother scrolling",
                        preference = settings.ui.performanceMode,
                    ),
                    Preference.PreferenceItem.TextPreference(
                        icon = painterResource(R.drawable.restore_page_24px),
                        title = "Reset glass & effects to defaults",
                        subtitle = "Restore default Crystal Glass opacity, blur, border style, radius & effects",
                        onClick = {
                            settings.ui.resetGlassToDefaults()
                            showToast("Glass & visual effects reset", Toast.LENGTH_SHORT)
                        }
                    ),
                )
        )

        val wallpaperGroup = Preference.PreferenceGroup(
                title = "Wallpaper & Backdrop",
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.TextPreference(
                        icon = painterResource(R.drawable.palette_24px),
                        title = "Select custom background wallpaper",
                        subtitle = if (settings.ui.wallpaperUri.collectAsState().value.isNotBlank()) {
                            "Custom wallpaper active — tap to replace"
                        } else {
                            "Pick an image to display behind Library, Search, History & Settings"
                        },
                        onClick = {
                            try {
                                wallpaperPicker.launch(arrayOf("image/*"))
                            } catch (t: Throwable) {
                                logError(t)
                                showToast(t.message ?: "Unable to open image picker")
                            }
                        }
                    ),
                    Preference.PreferenceItem.SliderPreference(
                        icon = painterResource(R.drawable.palette_24px),
                        title = "Background blur (Android 12+)",
                        subtitle = "Soften wallpaper behind glass surfaces",
                        valueString = "${settings.ui.wallpaperBlur.collectAsState().value}dp",
                        valueRange = 0..25,
                        steps = 0,
                        preference = settings.ui.wallpaperBlur,
                    ),
                    Preference.PreferenceItem.SliderPreference(
                        icon = painterResource(R.drawable.palette_24px),
                        title = "Background dim (%)",
                        subtitle = "Darken wallpaper for easier card & text legibility",
                        valueString = "${settings.ui.wallpaperDim.collectAsState().value}%",
                        valueRange = 0..90,
                        steps = 0,
                        preference = settings.ui.wallpaperDim,
                    ),
                    Preference.PreferenceItem.SliderPreference(
                        icon = painterResource(R.drawable.palette_24px),
                        title = "Background vignette (%)",
                        subtitle = "Radial edge shading around screen borders",
                        valueString = "${settings.ui.wallpaperVignette.collectAsState().value}%",
                        valueRange = 0..100,
                        steps = 0,
                        preference = settings.ui.wallpaperVignette,
                    ),
                    Preference.PreferenceItem.SliderPreference(
                        icon = painterResource(R.drawable.palette_24px),
                        title = "Film grain texture (%)",
                        subtitle = "Subtle tactile grain overlay over custom wallpaper",
                        valueString = "${settings.ui.wallpaperGrain.collectAsState().value}%",
                        valueRange = 0..60,
                        steps = 0,
                        preference = settings.ui.wallpaperGrain,
                    ),
                    Preference.PreferenceItem.TextPreference(
                        icon = painterResource(R.drawable.restore_page_24px),
                        title = "Clear wallpaper & reset backdrop",
                        subtitle = "Remove wallpaper image and reset blur/dim/vignette sliders",
                        onClick = {
                            settings.ui.resetWallpaperToDefaults()
                            showToast("Wallpaper backdrop cleared", Toast.LENGTH_SHORT)
                        }
                    ),
                )
        )

        val layoutGroup = Preference.PreferenceGroup(
                title = "Navigation & Layout",
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.ListPreference(
                        icon = painterResource(R.drawable.article_24px),
                        title = "Navigation bar drag style",
                        preference = settings.ui.navBarStyle,
                        entries = persistentMapOf(
                            "pill" to "Expanding Pill (Drag Pill)",
                            "lens" to "Transparent Glass Lens",
                            "combined" to "Combined (Pill + Glass Lens)",
                            "classic" to "Classic Single Pill (Previous Bar)",
                        ),
                    ),
                    Preference.PreferenceItem.SliderPreference(
                        icon = painterResource(R.drawable.article_24px),
                        title = "Floating navigation bar width (dp)",
                        subtitle = "420dp uses full screen width; smaller values center a compact pill dock",
                        valueString = "${settings.ui.navbarWidthDp.collectAsState().value}dp",
                        valueRange = 240..420,
                        steps = 0,
                        preference = settings.ui.navbarWidthDp,
                    ),
                    Preference.PreferenceItem.SliderPreference(
                        icon = painterResource(R.drawable.article_24px),
                        title = "Interface font scale (%)",
                        subtitle = "Scale app UI typography independently of reader font size",
                        valueString = "${settings.ui.appFontScalePercent.collectAsState().value}%",
                        valueRange = 85..125,
                        steps = 0,
                        preference = settings.ui.appFontScalePercent,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.article_24px),
                        title = "Compact layout density",
                        subtitle = "Tighten card padding and spacing",
                        preference = settings.ui.compactDensity,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.article_24px),
                        title = "Tactile haptic response",
                        subtitle = "Subtle vibration feedback on library long-press & actions",
                        preference = settings.ui.tactileResponse,
                    ),
                    Preference.PreferenceItem.TextPreference(
                        icon = painterResource(R.drawable.restore_page_24px),
                        title = "Reset layout & navigation to defaults",
                        subtitle = "Restore default drag style, navbar width, font scale, density & haptics",
                        onClick = {
                            settings.ui.resetLayoutToDefaults()
                            showToast("Layout & navigation reset", Toast.LENGTH_SHORT)
                        }
                    ),
                )
        )

        val updateSubtitle = when {
            updateCheck?.shouldUpdate == true ->
                "Current v${BuildConfig.VERSION_NAME} · Novel Intent v${updateCheck.updateVersion} ready!"
            updateCheck != null ->
                "Current v${BuildConfig.VERSION_NAME} · Up to date (Novel Intent releases)"
            else ->
                "Current v${BuildConfig.VERSION_NAME} · Checks Novel Intent GitHub releases"
        }

        val appSettingsGroup = Preference.PreferenceGroup(
                title = stringResource(R.string.app_settings),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.TextPreference(
                        icon = painterResource(R.drawable.mobile_arrow_down_24px),
                        title = stringResource(R.string.check_for_update),
                        subtitle = updateSubtitle,
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    if (true != activity?.runAutoUpdate(false)) {
                                        showToast(R.string.no_update_found, Toast.LENGTH_SHORT)
                                    }
                                }
                            }
                        }
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.notifications_active_24px),
                        title = stringResource(R.string.show_app_updates),
                        subtitle = stringResource(R.string.show_app_updates_desc),
                        preference = settings.download.autoUpdate,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.notifications_active_24px),
                        title = stringResource(R.string.dont_disturb_updates),
                        subtitle = stringResource(R.string.dont_disturb_updates_desc),
                        preference = settings.updates.dontDisturbUpdates,
                    ),
                    Preference.PreferenceItem.TextPreference(
                        icon = painterResource(R.drawable.save_as_24px),
                        title = stringResource(R.string.backup_settings),
                        subtitle = null,
                        onClick = {
                            scope.launch {
                                BackupUtils.createBackupFile(context, activity, currentBackupScope)
                                    .onFailure { error ->
                                        logError(error)
                                        if (error.message != null) {
                                            showToast(
                                                txt(
                                                    R.string.backup_failed_error_format,
                                                    error.message
                                                ),
                                                Toast.LENGTH_LONG
                                            )
                                        } else {
                                            showToast(
                                                R.string.backup_failed,
                                                Toast.LENGTH_LONG
                                            )
                                        }
                                    }
                                    .onSuccess { location ->
                                        showToast(
                                            txt(R.string.backup_success, location),
                                            Toast.LENGTH_LONG
                                        )
                                    }
                            }
                        }
                    ),
                    Preference.PreferenceItem.TextPreference(
                        icon = painterResource(R.drawable.restore_page_24px),
                        title = stringResource(R.string.restore_settings),
                        onClick = {
                            try {
                                restoreFileSelector.launch(
                                    arrayOf(
                                        "application/json",
                                        "text/plain",
                                        "application/octet-stream",
                                        "text/str",
                                        "text/x-unknown",
                                        "unknown/unknown",
                                        "content/unknown",
                                        "*/*",
                                    )
                                )
                            } catch (t: Throwable) {
                                logError(t)
                                showToast(t.message)
                            }
                        }
                    ),
                )
            )

        val chapterUpdateIntervals = remember {
            persistentMapOf(
                3 to "Every 3 hours",
                6 to "Every 6 hours",
                12 to "Every 12 hours",
                24 to "Daily (every 24 hours)",
            )
        }

        val chapterUpdatesGroup = Preference.PreferenceGroup(
            title = "Chapter Update Notifications",
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.TextPreference(
                    icon = painterResource(R.drawable.notifications_active_24px),
                    title = stringResource(R.string.title_updates),
                    subtitle = "Open followed novel updates feed and check chapters manually",
                    onClick = {
                        activity?.navigate(R.id.navigation_updates)
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    icon = painterResource(R.drawable.notifications_active_24px),
                    title = "Background chapter checks",
                    subtitle = "Periodically check followed novels for new chapters in the background",
                    preference = settings.updates.chapterUpdatesEnabled,
                    onValueChanged = { enabled ->
                        UpdatesWorkScheduler.schedulePeriodicCheck(
                            context = context,
                            enabled = enabled,
                            intervalHours = settings.updates.chapterUpdateIntervalHours.get(),
                            wifiOnly = settings.updates.chapterUpdatesWifiOnly.get(),
                        )
                        true
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    icon = painterResource(R.drawable.ic_baseline_history_24),
                    title = "Check interval",
                    preference = settings.updates.chapterUpdateIntervalHours,
                    entries = chapterUpdateIntervals,
                    enabled = settings.updates.chapterUpdatesEnabled.collectAsState().value,
                    onValueChanged = { hours ->
                        UpdatesWorkScheduler.schedulePeriodicCheck(
                            context = context,
                            enabled = settings.updates.chapterUpdatesEnabled.get(),
                            intervalHours = hours,
                            wifiOnly = settings.updates.chapterUpdatesWifiOnly.get(),
                        )
                        true
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    icon = painterResource(R.drawable.mobile_arrow_down_24px),
                    title = "Wi-Fi only",
                    subtitle = "Wait for an unmetered Wi-Fi connection before checking updates",
                    preference = settings.updates.chapterUpdatesWifiOnly,
                    enabled = settings.updates.chapterUpdatesEnabled.collectAsState().value,
                    onValueChanged = { wifiOnly ->
                        UpdatesWorkScheduler.schedulePeriodicCheck(
                            context = context,
                            enabled = settings.updates.chapterUpdatesEnabled.get(),
                            intervalHours = settings.updates.chapterUpdateIntervalHours.get(),
                            wifiOnly = wifiOnly,
                        )
                        true
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    icon = painterResource(R.drawable.notifications_active_24px),
                    title = "New chapter system notifications",
                    subtitle = "Post a grouped summary notification when new chapters arrive",
                    preference = settings.updates.chapterUpdatesNotifications,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    icon = painterResource(R.drawable.ic_baseline_menu_book_24),
                    title = "Auto-follow bookmarked novels",
                    subtitle = "Automatically track bookmarked and downloaded novels unless unfollowed",
                    preference = settings.updates.autoFollowBookmarked,
                ),
            )
        )

        val ttsLockPref = remember(context) { ReaderDataStoreBooleanPreference(context, EPUB_TTS_LOCK, true) }
        val ttsDragClampPref = remember(context) {
            ReaderDataStoreBooleanPreference(context, com.lagradost.quicknovel.EPUB_TTS_DRAG_CLAMP, true)
        }
        val exactResumePref = remember(context) { ReaderDataStoreBooleanPreference(context, EPUB_EXACT_RESUME, true) }
        val bionicPref = remember(context) { ReaderDataStoreBooleanPreference(context, EPUB_TEXT_BIONIC, false) }
        val volumeScrollPref = remember(context) { ReaderDataStoreBooleanPreference(context, EPUB_SCROLL_VOL, true) }
        val showProgressPref = remember(context) { ReaderDataStoreBooleanPreference(context, EPUB_SHOW_READER_PROGRESS, true) }
        val wholeBookProgressPref = remember(context) { ReaderDataStoreBooleanPreference(context, EPUB_PROGRESS_WHOLE_BOOK, false) }
        val keepScreenAwakePref = remember(context) { ReaderDataStoreBooleanPreference(context, EPUB_KEEP_SCREEN_ACTIVE, false) }

        val readerGroup = Preference.PreferenceGroup(
                title = stringResource(R.string.reader_settings),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.ic_baseline_menu_book_24),
                        title = stringResource(R.string.external_reader),
                        subtitle = stringResource(R.string.external_reader_desc),
                        preference = settings.reader.externalReader,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.article_24px),
                        title = stringResource(R.string.show_authors_notes),
                        preference = settings.reader.authorNotes,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.article_24px),
                        title = "Reader cleaner mode",
                        subtitle = "Strip promo banners, ads, and stray navigation links from chapters",
                        preference = settings.reader.cleanerMode,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.ic_baseline_history_24),
                        title = stringResource(R.string.exact_paragraph_resume),
                        subtitle = stringResource(R.string.exact_paragraph_resume_desc),
                        preference = exactResumePref,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.ic_baseline_volume_up_24),
                        title = stringResource(R.string.lock_tts),
                        subtitle = "Auto-follow spoken sentences during TTS playback",
                        preference = ttsLockPref,
                    ),
                    Preference.PreferenceItem.ListPreference(
                        icon = painterResource(R.drawable.swipe_vertical_24px),
                        title = stringResource(R.string.tts_scroll_mode),
                        subtitle = stringResource(R.string.tts_scroll_mode_desc),
                        preference = settings.reader.ttsScrollMode,
                        entries = persistentMapOf(
                            com.lagradost.quicknovel.TtsScrollMode.CLASSIC_TOP.prefValue to
                                stringResource(R.string.tts_scroll_classic_top),
                            com.lagradost.quicknovel.TtsScrollMode.STICKY_LOCK.prefValue to
                                stringResource(R.string.tts_scroll_sticky_lock),
                            com.lagradost.quicknovel.TtsScrollMode.MANUAL.prefValue to
                                stringResource(R.string.tts_scroll_manual),
                        ),
                        onValueChanged = { selected ->
                            context.setKey(com.lagradost.quicknovel.EPUB_TTS_SCROLL_MODE, selected)
                            context.setKey(
                                EPUB_TTS_LOCK,
                                selected != com.lagradost.quicknovel.TtsScrollMode.MANUAL.prefValue,
                            )
                            true
                        },
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.swipe_vertical_24px),
                        title = stringResource(R.string.tts_drag_clamp),
                        subtitle = stringResource(R.string.tts_drag_clamp_desc),
                        preference = ttsDragClampPref,
                    ),
                    Preference.PreferenceItem.ListPreference(
                        icon = painterResource(R.drawable.ic_baseline_pause_24),
                        title = "When TTS is paused",
                        subtitle = "Choose whether scrolling stays locked while TTS is paused",
                        preference = settings.reader.ttsPauseScrollMode,
                        entries = persistentMapOf(
                            com.lagradost.quicknovel.TtsPauseScrollMode.MATCH_ACTIVE.prefValue to
                                com.lagradost.quicknovel.TtsPauseScrollMode.MATCH_ACTIVE.label,
                            com.lagradost.quicknovel.TtsPauseScrollMode.STRICT_LOCK.prefValue to
                                com.lagradost.quicknovel.TtsPauseScrollMode.STRICT_LOCK.label,
                            com.lagradost.quicknovel.TtsPauseScrollMode.FREE_SCROLL.prefValue to
                                com.lagradost.quicknovel.TtsPauseScrollMode.FREE_SCROLL.label,
                        ),
                        onValueChanged = { selected ->
                            context.setKey(com.lagradost.quicknovel.EPUB_TTS_PAUSE_SCROLL_MODE, selected)
                            true
                        },
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.ic_baseline_menu_book_24),
                        title = "Lock scrolling within chapter during TTS",
                        subtitle = "Prevent accidental infinite scrolling across adjacent chapters while TTS is active or paused",
                        preference = settings.reader.ttsChapterLock,
                        onValueChanged = { enabled ->
                            context.setKey(com.lagradost.quicknovel.EPUB_TTS_CHAPTER_LOCK, enabled)
                            true
                        },
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.article_24px),
                        title = stringResource(R.string.bionic_reading),
                        subtitle = "Highlight word beginnings to boost reading speed",
                        preference = bionicPref,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.ic_baseline_volume_up_24),
                        title = stringResource(R.string.scroll_with_volume_keys),
                        subtitle = "Turn pages or scroll text with hardware volume buttons",
                        preference = volumeScrollPref,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.article_24px),
                        title = stringResource(R.string.show_reading_progress),
                        subtitle = "Display reading progress bar along the reader margin",
                        preference = showProgressPref,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.ic_baseline_menu_book_24),
                        title = stringResource(R.string.progress_whole_book),
                        subtitle = "Track progress across the entire novel instead of the current chapter",
                        preference = wholeBookProgressPref,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        icon = painterResource(R.drawable.article_24px),
                        title = stringResource(R.string.keep_screen_active),
                        subtitle = "Prevent screen sleep while reading chapters",
                        preference = keepScreenAwakePref,
                    ),
                    Preference.PreferenceItem.ListPreference(
                        icon = painterResource(R.drawable.translate_24px),
                        title = stringResource(R.string.translation_engine_mode),
                        preference = settings.reader.translationEngineMode,
                        entries = persistentMapOf(
                            com.lagradost.quicknovel.util.translation.models.TranslationEngineMode.ORIGINAL.prefValue to
                                stringResource(R.string.translation_engine_original),
                            com.lagradost.quicknovel.util.translation.models.TranslationEngineMode.IMPROVED.prefValue to
                                stringResource(R.string.translation_engine_improved),
                        ),
                    ),
                    Preference.PreferenceItem.TextPreference(
                        icon = painterResource(R.drawable.ic_baseline_history_24),
                        title = "Total reading time",
                        subtitle = if (totalReadMs > 0L) {
                            "${formatReadingDuration(totalReadMs)} recorded across all novels"
                        } else {
                            "No reading session recorded yet"
                        },
                    ),
                )
            )

        val storageGroup = Preference.PreferenceGroup(
                title = "Backup & Storage Locations",
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.CustomPreference(
                        title = "Cloud Sync & Preferences",
                        content = {
                            CloudSyncCrystalCard(
                                settings = settings,
                                backupScope = currentBackupScope,
                                onRestored = { activity?.recreate() },
                            )
                        },
                    ),
                    Preference.PreferenceItem.CustomPreference(
                        title = "Telegram Cloud Backup",
                        content = {
                            TelegramBackupCrystalCard(
                                settings = settings,
                                backupScope = currentBackupScope,
                            )
                        },
                    ),
                    downloads,
                    backup,
                    logcat,
                    Preference.PreferenceItem.TextPreference(
                        icon = painterResource(R.drawable.delete_24px),
                        title = stringResource(R.string.clear_cache),
                        subtitle = if (clearingCache) {
                            "Clearing cached images and temporary files…"
                        } else {
                            "${formatByteSize(cacheBytes)} used · Keeps downloaded books, extensions & settings"
                        },
                        onClick = onClearCache,
                    ),
                )
            )

        val infoGroup = Preference.PreferenceGroup(
                title = stringResource(R.string.info),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.CustomPreference(
                        title = stringResource(R.string.show_log_cat),
                        content = {
                            var showDialog by remember { mutableStateOf(false) }
                            TextPreferenceWidget(
                                title = stringResource(R.string.show_log_cat),
                                subtitle = null,
                                icon = painterResource(R.drawable.article_24px),
                                onPreferenceClick = {
                                    showDialog = true
                                },
                            )
                            if (showDialog) {
                                LogcatDialog {
                                    showDialog = false
                                }
                            }
                        }
                    ),
                    Preference.PreferenceItem.TextPreference(
                        icon = painterResource(R.drawable.ic_github_logo),
                        title = "Novel Intent source code",
                        subtitle = "https://github.com/AncientSunGod/Novel-Intent",
                        onClick = {
                            openInBrowser("https://github.com/AncientSunGod/Novel-Intent")
                        }
                    ),
                    Preference.PreferenceItem.TextPreference(
                        icon = painterResource(R.drawable.ic_github_logo),
                        title = "Original QuickNovel project",
                        subtitle = "Created by LagradOst · GPL-3.0",
                        onClick = {
                            openInBrowser("https://github.com/LagradOst/QuickNovel")
                        }
                    ),
                    Preference.PreferenceItem.TextPreference(
                        icon = painterResource(R.drawable.article_24px),
                        title = "Open-source licences & credits",
                        subtitle = "Upstream attribution, GPL-3.0 and third-party notices",
                        onClick = {
                            openInBrowser("https://github.com/AncientSunGod/Novel-Intent/blob/main/NOTICE.md")
                        }
                    ),
                    Preference.PreferenceItem.TextPreference(
                        icon = painterResource(R.drawable.cs3_cloud),
                        title = "Anime and Movie app by the same devs",
                        subtitle = "https://github.com/recloudstream/cloudstream",
                        onClick = {
                            openInBrowser("https://github.com/recloudstream/cloudstream")
                        }
                    ),
                    Preference.PreferenceItem.TextPreference(
                        icon = painterResource(R.drawable.ic_baseline_discord_24),
                        title = "Join Discord",
                        subtitle = "https://discord.gg/5Hus6fM",
                        onClick = {
                            openInBrowser("https://discord.gg/5Hus6fM")
                        }
                    ),
                )
            )

        return mapOf(
            SettingCategory.Appearance to persistentListOf(
                themeGroup,
                presetsGroup,
                colorsGroup,
                glassGroup,
                wallpaperGroup,
                layoutGroup,
            ),
            SettingCategory.Reader to persistentListOf(readerGroup),
            SettingCategory.Sources to persistentListOf(sourcesGroup, extensionsGroup),
            SettingCategory.Storage to persistentListOf(storageGroup),
            SettingCategory.BackupAndUpdates to persistentListOf(chapterUpdatesGroup, appSettingsGroup, languageGroup),
            SettingCategory.Advanced to persistentListOf(infoGroup),
        )
    }
}

@Composable
private fun AppearancePresetChip(
    preset: UIPreferences.AppearancePreset,
    onClick: () -> Unit,
) {
    val glassStyle = LocalGlassStyle.current
    val bgColor = remember(preset.backgroundColor) { Color(preset.backgroundColor) }
    val accentStart = remember(preset.accentColor) { Color(preset.accentColor) }
    val accentEnd = remember(preset.gradientEndColor, preset.accentColor) {
        Color(preset.gradientEndColor ?: preset.accentColor)
    }
    val chipBgBrush = remember(accentStart) {
        Brush.horizontalGradient(
            colors = listOf(
                accentStart.copy(alpha = 0.12f),
                Color.Transparent,
            )
        )
    }
    val accentGradientBrush = remember(accentStart, accentEnd) {
        Brush.linearGradient(colors = listOf(accentStart, accentEnd))
    }

    Row(
        modifier = Modifier
            .liquidGlass(
                shape = CircleShape,
                borderAlpha = maxOf(glassStyle.borderAlpha, 0.16f),
            )
            .background(chipBgBrush, CircleShape)
            .interactiveFrostTouch(spotlightColor = accentStart, shape = CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(bgColor)
                .border(
                    width = 1.4.dp,
                    brush = accentGradientBrush,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accentGradientBrush)
            )
        }
        Text(
            text = preset.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
        )
    }
}

@Composable
private fun HeroControlCard(
    title: String,
    installedExtCount: Int,
    totalReadMs: Long,
    cacheBytes: Long,
    updateCheck: InAppUpdater.Companion.Update?,
    checkingUpdates: Boolean,
    onCheckUpdates: () -> Unit,
    onOpenCategory: (SettingCategory) -> Unit,
) {
    val glassStyle = LocalGlassStyle.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(
                shape = GlassCardShape(),
                borderAlpha = maxOf(glassStyle.borderAlpha, 0.18f),
                accentGlow = true,
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0D111A))
                    .border(
                        width = 0.75.dp,
                        color = Color(0xFFA5D8F3).copy(alpha = 0.28f),
                        shape = RoundedCornerShape(14.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.novel_intent_brand_mark),
                    contentDescription = "Novel Intent logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Novel Intent · Crystal Glass Reader",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (updateCheck?.shouldUpdate == true) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                        }
                    )
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(12.dp),
                    )
                    .clickable(enabled = !checkingUpdates, onClick = onCheckUpdates)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = when {
                        checkingUpdates -> "Checking…"
                        updateCheck?.shouldUpdate == true -> "Update v${updateCheck.updateVersion}"
                        updateCheck != null -> "Up to date"
                        else -> "Check Updates"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (updateCheck?.shouldUpdate == true) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HeroStatTile(
                label = "Extensions",
                value = "$installedExtCount active",
                modifier = Modifier.weight(1f),
                onClick = { onOpenCategory(SettingCategory.Sources) },
            )
            HeroStatTile(
                label = "Read Time",
                value = if (totalReadMs > 0L) formatReadingDuration(totalReadMs) else "0m",
                modifier = Modifier.weight(1f),
                onClick = { onOpenCategory(SettingCategory.Reader) },
            )
            HeroStatTile(
                label = "Cache",
                value = formatByteSize(cacheBytes),
                modifier = Modifier.weight(1f),
                onClick = { onOpenCategory(SettingCategory.Storage) },
            )
        }

        val opacityPct = (glassStyle.containerAlpha * 100f).toInt().coerceIn(0, 100)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f))
                .border(
                    width = 0.75.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f),
                    shape = CircleShape,
                )
                .clickable { onOpenCategory(SettingCategory.Appearance) }
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
                Text(
                    text = "Crystal Glass · Blur ${glassStyle.glassBlurPercent}% · Frost $opacityPct%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "Studio",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun ChapterUpdatesQuickCard(
    followedCount: Int,
    unreadCount: Int,
    backgroundEnabled: Boolean,
    intervalHours: Int,
    onOpenUpdateCentre: () -> Unit,
    onOpenScheduleSettings: () -> Unit,
) {
    val glassStyle = LocalGlassStyle.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(
                shape = GlassCardShape(),
                borderAlpha = maxOf(glassStyle.borderAlpha, 0.16f),
                accentGlow = unreadCount > 0,
            )
            .interactiveFrostTouch(shape = GlassCardShape())
            .clickable(onClick = onOpenUpdateCentre)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.30f),
                    shape = RoundedCornerShape(12.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.notifications_active_24px),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = if (unreadCount > 0) {
                    "Update Centre · $unreadCount unread"
                } else {
                    "Update Centre"
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (backgroundEnabled) {
                    "$followedCount followed · Auto-checks every ${intervalHours}h"
                } else {
                    "$followedCount followed · Background checks paused"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                .clickable(onClick = onOpenScheduleSettings)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Text(
                text = "Schedule",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun CommunityProjectLinksBar(
    onOpenGitHub: () -> Unit,
    onOpenDiscord: () -> Unit,
    onOpenNotices: () -> Unit,
) {
    val glassStyle = LocalGlassStyle.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(
                shape = GlassCardShape(),
                borderAlpha = maxOf(glassStyle.borderAlpha, 0.16f),
            )
            .padding(vertical = 6.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CommunityFooterLinkButton(
            iconRes = R.drawable.ic_baseline_discord_24,
            label = "Discord",
            onClick = onOpenDiscord,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(22.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        )
        CommunityFooterLinkButton(
            iconRes = R.drawable.ic_github_logo,
            label = "GitHub",
            onClick = onOpenGitHub,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(22.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        )
        CommunityFooterLinkButton(
            iconRes = R.drawable.article_24px,
            label = "Notices",
            onClick = onOpenNotices,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun CommunityFooterLinkButton(
    iconRes: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .interactiveFrostTouch(shape = CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HeroStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f))
            .border(
                width = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f),
                shape = RoundedCornerShape(14.dp),
            )
            .interactiveFrostTouch(shape = RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun folderCardShape(cornerRadiusPx: Float, tabHeightPx: Float): Shape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val r = cornerRadiusPx.coerceIn(12f, minOf(w, h) * 0.2f)
    val tabH = tabHeightPx.coerceIn(6f, h * 0.16f)
    val tabW = (w * 0.44f).coerceAtLeast(r * 2.2f)
    val slope = tabH * 0.85f

    moveTo(0f, r)
    quadraticTo(0f, 0f, r, 0f)
    lineTo((tabW - slope).coerceAtLeast(r), 0f)
    quadraticTo(tabW, 0f, tabW + slope * 0.6f, tabH * 0.55f)
    lineTo(tabW + slope, tabH)
    lineTo(w - r, tabH)
    quadraticTo(w, tabH, w, tabH + r)
    lineTo(w, h - r)
    quadraticTo(w, h, w - r, h)
    lineTo(r, h)
    quadraticTo(0f, h, 0f, h - r)
    close()
}

@Composable
private fun SettingCategoryFolderCard(
    category: SettingCategory,
    itemCount: Int,
    statusBadge: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glassStyle = LocalGlassStyle.current
    val compact = glassStyle.compactDensity
    val cardRadius = (glassStyle.cornerRadiusDp + 4).coerceIn(18, 28).dp
    val cardShape = remember(cardRadius) { RoundedCornerShape(cardRadius) }

    val categoryAccent = when (category) {
        SettingCategory.Appearance -> MaterialTheme.colorScheme.primary
        SettingCategory.Reader -> Color(0xFF2DD4BF)
        SettingCategory.Sources -> Color(0xFF60A5FA)
        SettingCategory.Storage -> Color(0xFFF59E0B)
        SettingCategory.BackupAndUpdates -> Color(0xFFF472B6)
        SettingCategory.Advanced -> Color(0xFFA78BFA)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlass(
                shape = cardShape,
                tint = categoryAccent.copy(alpha = 0.12f),
                borderAlpha = maxOf(glassStyle.borderAlpha, 0.16f),
                accentGlow = glassStyle.accentGlow,
            )
            .clickable(onClick = onClick)
            .padding(if (compact) 14.dp else 16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(if (compact) 42.dp else 46.dp)
                        .clip(CircleShape)
                        .background(categoryAccent.copy(alpha = 0.18f))
                        .border(
                            width = 1.dp,
                            color = categoryAccent.copy(alpha = 0.36f),
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(category.iconRes),
                        contentDescription = null,
                        tint = categoryAccent,
                        modifier = Modifier.size(23.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = "$itemCount",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(if (compact) 12.dp else 16.dp))

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = category.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = statusBadge,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = categoryAccent.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private class ReaderDataStoreBooleanPreference(
    private val context: Context,
    private val key: String,
    private val defaultValue: Boolean,
) : PreferenceData<Boolean> {
    private val prefs: SharedPreferences = context.getSharedPrefs()

    override fun key(): String = key

    override fun get(): Boolean = context.getKey(key, Boolean::class.java) ?: defaultValue

    override fun set(value: Boolean) {
        context.setKey(key, value)
    }

    override fun isSet(): Boolean = prefs.contains(key)

    override fun delete() {
        context.removeKey(key)
    }

    override fun defaultValue(): Boolean = defaultValue

    override fun changes(): Flow<Boolean> = callbackFlow {
        trySend(get())
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
            if (changedKey == key || changedKey == null) {
                trySend(get())
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    override fun stateIn(scope: CoroutineScope): StateFlow<Boolean> =
        changes().stateIn(scope, SharingStarted.Eagerly, get())
}

internal fun formatByteSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < mb -> String.format(Locale.US, "%.1f KB", bytes / kb)
        bytes < gb -> String.format(Locale.US, "%.1f MB", bytes / mb)
        else -> String.format(Locale.US, "%.2f GB", bytes / gb)
    }
}

internal fun formatReadingDuration(totalMs: Long): String {
    if (totalMs <= 0L) return "0m"
    val totalMinutes = (totalMs / 60_000L).coerceAtLeast(1L)
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
        hours > 0L -> "${hours}h"
        else -> "${minutes}m"
    }
}

private fun directorySizeBytes(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    var total = 0L
    val stack = ArrayDeque<File>()
    stack.addLast(dir)
    while (stack.isNotEmpty()) {
        val current = stack.removeLast()
        if (current.isFile) {
            total += current.length()
        } else if (current.isDirectory) {
            current.listFiles()?.forEach { child -> stack.addLast(child) }
        }
    }
    return total
}

private fun calculateAppCacheBytes(context: Context): Long {
    return directorySizeBytes(context.cacheDir) + directorySizeBytes(context.externalCacheDir)
}

private fun clearAppCacheSafe(context: Context) {
    listOfNotNull(context.cacheDir, context.externalCacheDir).forEach { dir ->
        runCatching {
            dir.listFiles()?.forEach { child ->
                child.deleteRecursively()
            }
        }
    }
}


@Composable
fun LogcatDialog(dismiss: () -> Unit) {

    val list = remember { mutableStateOf(persistentListOf<LogcatItem>()) }
    LaunchedEffect(dismiss) {
        try {
            // https://developer.android.com/studio/command-line/logcat
            val process = Runtime.getRuntime().exec("logcat --binary -d")
            val items = arrayListOf<LogcatItem>()
            LogcatBinaryParser(process.inputStream).use { parser ->
                while (true) {
                    val item = parser.parseItem() ?: break
                    items.add(item)
                }
            }

            list.value = items.toPersistentList()
        } catch (e: Exception) {
            logError(e) // kinda ironic
        }
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var crashReport by remember { mutableStateOf("") }
    LaunchedEffect(context) {
        crashReport = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { CrashLog.latestReport(context)?.readText().orEmpty() }.getOrDefault("")
        }
    }
    val glassStyle = LocalGlassStyle.current
    val dialogShape = GlassCardShape()
    EnableDialogWindowBlur()
    AlertDialog(
        containerColor = crystalDialogContainerColor(),
        shape = dialogShape,
        modifier = Modifier
            .padding(12.dp)
            .liquidGlass(
                shape = dialogShape,
                borderAlpha = (glassStyle.borderAlpha * 1.15f).coerceAtLeast(0.16f),
                accentGlow = true,
            ),
        onDismissRequest = dismiss,
        title = {
            Text(
                text = stringResource(R.string.log_cat),
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            LazyColumn {
                if (crashReport.isNotBlank()) {
                    item {
                        Text(
                            text = "Saved crash report (copy this when reporting a reader crash):\\n\\n$crashReport",
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
                items(items = list.value, contentType = { "logcat_item" }) { item ->
                    LogcatItem(item)
                }
            }
        },
        confirmButton = {
            WhiteButton(
                text = stringResource(R.string.save),
                onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            try {
                                val date = SimpleDateFormat(
                                    "yyyy_MM_dd_HH_mm",
                                    Locale.getDefault()
                                ).format(
                                    Date(System.currentTimeMillis())
                                )

                                val file = FileHelper.logcat.createFile(context, "logcat_${date}")
                                    ?: throw ErrorLoadingException("Unable to create file")
                                val stream = file.openOutputStream(append = false)
                                    ?: throw ErrorLoadingException("Unable to create stream")

                                stream.bufferedWriter()
                                    .use { writer ->
                                        list.value.forEach {
                                            writer.write(it.toString())
                                            writer.write("\n\n")
                                        }
                                    }
                                dismiss()
                                showToast(
                                    txt(
                                        R.string.logcat_success,
                                        file.absolutePath ?: file.uri.toString()
                                    ),
                                    Toast.LENGTH_LONG
                                )
                            } catch (t: Throwable) {
                                logError(t)
                                showToast(t.message)
                            }
                        }
                    }
                }
            )
            if (crashReport.isNotBlank()) {
                WhiteButton(
                    text = "Copy crash report",
                    onClick = {
                        clipboardHelper(txt("Novel Intent crash report"), crashReport)
                    }
                )
            }
            WhiteButton(
                text = stringResource(R.string.copylog),
                onClick = {
                    clipboardHelper(
                        txt("Logcat"),
                        list.value.joinToString(separator = "\n\n") { it.toString() }
                    )
                }
            )
            WhiteButton(
                text = stringResource(R.string.clear),
                onClick = {
                    try {
                        Runtime.getRuntime().exec("logcat -c")
                    } catch (t: Throwable) {
                        logError(t)
                    }
                    dismiss()
                }
            )
        },
        dismissButton = {
            BlackButton(
                text = stringResource(R.string.close),
                onClick = dismiss,
            )
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    )
}


@Composable
fun LogcatItem(item: LogcatItem) {
    val color = when (item.level) {
        LogcatLevel.Fatal -> Color.Magenta
        LogcatLevel.Error -> Color.Red
        LogcatLevel.Warning -> Color.Yellow
        LogcatLevel.Info -> Color.White
        LogcatLevel.Debug -> Color.Green
        LogcatLevel.Verbose -> Color.Gray
        null -> Color.Transparent
    }

    Row(modifier = Modifier.fillMaxWidth()) {
        item.level?.identifier?.let { value ->
            Text(
                value,
                modifier = Modifier
                    .padding(2.dp)
                    .rounded()
                    .background(MaterialTheme.colorScheme.onBackground)
                    .padding(4.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            )
        }
        Text(
            item.date.toHumanReadable(),
            modifier = Modifier
                .padding(2.dp)
                .rounded()
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(4.dp),
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            item.tag,
            modifier = Modifier
                .padding(2.dp)
                .rounded()
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(4.dp),
            color = MaterialTheme.colorScheme.onBackground
        )
    }
    Row(
        modifier = Modifier
            .height(IntrinsicSize.Min)
            .fillMaxWidth()
            .clickable(
                onClick = {
                    clipboardHelper(txt("Logcat"), item.toString())
                })
            .rounded()
            .padding(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(4.dp)
                .circle()
                .background(color)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            item.message,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 14.sp,
            lineHeight = 15.sp,
        )
    }
}

@Composable
fun RoundColor(color: Color) {
    Box(
        modifier = Modifier
            .padding(start = 15.dp)
            .size(20.dp)
            .border(
                width = 1.5.dp,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.onBackground
            )
            .background(color, CircleShape)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExtensionsManagerDialog(
    officialAdded: Boolean,
    extensionRepositories: List<String>,
    extensionListings: List<com.lagradost.quicknovel.extensions.ExtensionListing>,
    filteredExtensionListings: List<com.lagradost.quicknovel.extensions.ExtensionListing>,
    installedExtensions: List<InstalledExtension>,
    outdatedUpdatesById: Map<String, com.lagradost.quicknovel.extensions.ExtensionListing>,
    updatingAllExtensions: Boolean,
    availableLanguages: List<String>,
    selectedLanguageFilter: String,
    onSelectLanguageFilter: (String) -> Unit,
    extensionSearchQuery: String,
    onExtensionSearchQueryChange: (String) -> Unit,
    repositoryUrlInput: String,
    onRepositoryUrlInputChange: (String) -> Unit,
    repositoryStatus: String,
    repositoryRefreshing: Boolean,
    onAddOfficialRepo: () -> Unit,
    onAddCustomRepo: () -> Unit,
    onRemoveRepo: (String) -> Unit,
    onRefreshCatalog: () -> Unit,
    onInstallExtension: (com.lagradost.quicknovel.extensions.ExtensionListing) -> Unit,
    onUpdateAllExtensions: () -> Unit,
    onOpenExtensionSettings: (InstalledExtension) -> Unit,
    onUninstallExtension: (InstalledExtension) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedTab by remember {
        mutableIntStateOf(
            when {
                extensionRepositories.isEmpty() -> 2
                installedExtensions.isNotEmpty() -> 1
                else -> 0
            }
        )
    }
    val outdatedCount = outdatedUpdatesById.size

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            Text(
                                text = "Extensions",
                                fontWeight = FontWeight.SemiBold,
                            )
                        },
                        navigationIcon = {
                            val backInteraction = remember { MutableInteractionSource() }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .padding(start = 8.dp, end = 4.dp)
                                    .size(38.dp)
                                    .glassPressScale(backInteraction, pressedScale = 0.90f)
                                    .clip(CircleShape)
                                    .liquidGlass(shape = CircleShape)
                                    .interactiveFrostTouch(shape = CircleShape)
                                    .clickable(
                                        interactionSource = backInteraction,
                                        indication = ripple(),
                                        role = Role.Button,
                                        onClick = onDismiss,
                                    ),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_baseline_arrow_back_24),
                                    contentDescription = stringResource(R.string.close),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        },
                        actions = {
                            val refreshEnabled = !repositoryRefreshing && !updatingAllExtensions && extensionRepositories.isNotEmpty()
                            val refreshInteraction = remember { MutableInteractionSource() }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .size(38.dp)
                                    .glassPressScale(refreshInteraction, pressedScale = 0.90f)
                                    .clip(CircleShape)
                                    .liquidGlass(shape = CircleShape)
                                    .interactiveFrostTouch(shape = CircleShape)
                                    .clickable(
                                        enabled = refreshEnabled,
                                        interactionSource = refreshInteraction,
                                        indication = ripple(),
                                        role = Role.Button,
                                        onClick = onRefreshCatalog,
                                    ),
                            ) {
                                if (repositoryRefreshing || updatingAllExtensions) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(R.drawable.refresh),
                                        contentDescription = "Refresh repositories",
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                        },
                    )
                    PrimaryTabRow(selectedTabIndex = selectedTab) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = {
                                Text(
                                    text = "Browse (${filteredExtensionListings.size})",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = {
                                Text(
                                    text = if (outdatedCount > 0) {
                                        "Installed (${installedExtensions.size} · ${outdatedCount}↑)"
                                    } else {
                                        "Installed (${installedExtensions.size})"
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                        Tab(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            text = {
                                Text(
                                    text = "Repos (${extensionRepositories.size})",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                    if (repositoryRefreshing || updatingAllExtensions) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    if (repositoryStatus.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = repositoryStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            when (selectedTab) {
                0 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        if (outdatedCount > 0) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                                    .liquidGlass(shape = RoundedCornerShape(16.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Updates available ($outdatedCount)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                Button(
                                    onClick = onUpdateAllExtensions,
                                    enabled = !repositoryRefreshing && !updatingAllExtensions,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                ) {
                                    Text(if (updatingAllExtensions) "Updating…" else "Update All ($outdatedCount)")
                                }
                            }
                        }
                        OutlinedTextField(
                            value = extensionSearchQuery,
                            onValueChange = onExtensionSearchQueryChange,
                            label = { Text("Search name, site, ID or language") },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(R.drawable.search_icon),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                        if (availableLanguages.size > 1) {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(availableLanguages, key = { it }, contentType = { "filter_chip" }) { language ->
                                    FilterChip(
                                        selected = selectedLanguageFilter == language,
                                        onClick = { onSelectLanguageFilter(language) },
                                        label = { Text(language) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        ),
                                    )
                                }
                            }
                        }
                        val installedById = remember(installedExtensions) {
                            installedExtensions.associateBy { it.id }
                        }
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (extensionRepositories.isEmpty()) {
                                item {
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(18.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Text(
                                                "No extension repositories configured",
                                                style = MaterialTheme.typography.titleMedium,
                                            )
                                            Text(
                                                "Add the official LNReader repository or a custom plugins.min.json URL to browse extensions.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            if (!officialAdded) {
                                                Button(
                                                    onClick = onAddOfficialRepo,
                                                    enabled = !repositoryRefreshing,
                                                    modifier = Modifier.fillMaxWidth(),
                                                ) {
                                                    Text("Add Official LNReader Repo (370+ sources)")
                                                }
                                            }
                                            OutlinedButton(
                                                onClick = { selectedTab = 2 },
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Text("Manage Repositories")
                                            }
                                        }
                                    }
                                }
                            }
                            items(filteredExtensionListings, key = { "${it.repositoryUrl}:${it.id}" }, contentType = { "extension_listing" }) { entry ->
                                val installed = installedById[entry.id]
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.82f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        com.lagradost.quicknovel.ui.common.ProviderIcon(
                                            iconId = R.drawable.extension_24px,
                                            iconUrl = entry.iconUrl,
                                            contentDescription = entry.name,
                                            containerSize = 40.dp,
                                            iconSize = 26.dp,
                                            cornerRadius = 11.dp,
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            Text(
                                                text = entry.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Text(
                                                text = "${entry.language} · v${entry.version} · ${entry.site}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Button(
                                            onClick = { onInstallExtension(entry) },
                                            enabled = !repositoryRefreshing && !updatingAllExtensions,
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                        ) {
                                            Text(
                                                text = when {
                                                    installed == null -> "Install"
                                                    installed.version != entry.version -> "Update"
                                                    else -> "Reinstall"
                                                },
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        }
                                    }
                                }
                            }
                            if (filteredExtensionListings.isEmpty() && extensionListings.isNotEmpty()) {
                                item {
                                    Text(
                                        "No extensions match this filter.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 12.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (outdatedCount > 0) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .liquidGlass(shape = RoundedCornerShape(16.dp))
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = "Updates available ($outdatedCount)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "Newer LNReader plugin versions are ready.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Button(
                                        onClick = onUpdateAllExtensions,
                                        enabled = !repositoryRefreshing && !updatingAllExtensions,
                                    ) {
                                        Text(if (updatingAllExtensions) "Updating…" else "Update All ($outdatedCount)")
                                    }
                                }
                            }
                        }
                        if (installedExtensions.isEmpty()) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            "No extensions installed",
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                        Text(
                                            "Browse available repositories to install LNReader sources.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Button(onClick = { selectedTab = 0 }) {
                                            Text("Browse Extensions")
                                        }
                                    }
                                }
                            }
                        }
                        items(installedExtensions, key = { "installed:${it.id}" }, contentType = { "installed_extension" }) { installed ->
                            val updateEntry = outdatedUpdatesById[installed.id]
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.82f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        com.lagradost.quicknovel.ui.common.ProviderIcon(
                                            iconId = R.drawable.extension_24px,
                                            iconUrl = com.lagradost.quicknovel.extensions.resolveExtensionIconUrl(installed),
                                            contentDescription = installed.name,
                                            containerSize = 40.dp,
                                            iconSize = 26.dp,
                                            cornerRadius = 11.dp,
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(
                                                text = installed.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Text(
                                                text = buildString {
                                                    append("${installed.language} · v${installed.version}")
                                                    if (updateEntry != null) {
                                                        append(" → v${updateEntry.version}")
                                                    }
                                                    append(" · ${installed.site}")
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (updateEntry != null) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (updateEntry != null) {
                                            Button(
                                                onClick = { onInstallExtension(updateEntry) },
                                                enabled = !repositoryRefreshing && !updatingAllExtensions,
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier.padding(end = 8.dp),
                                            ) {
                                                Text("Update")
                                            }
                                        }
                                        if (installed.hasSettings) {
                                            OutlinedButton(
                                                onClick = { onOpenExtensionSettings(installed) },
                                                modifier = Modifier.padding(end = 8.dp),
                                            ) {
                                                Text("Settings")
                                            }
                                        }
                                        TextButton(onClick = { onUninstallExtension(installed) }) {
                                            Text("Uninstall")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "Security: extension JavaScript runs inside the app process. Install only extensions from repositories you trust.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                        if (!officialAdded) {
                            item {
                                Button(
                                    onClick = onAddOfficialRepo,
                                    enabled = !repositoryRefreshing,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Add Official LNReader Repo (370+ sources)")
                                }
                            }
                        }
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = "Add repository",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    OutlinedTextField(
                                        value = repositoryUrlInput,
                                        onValueChange = onRepositoryUrlInputChange,
                                        label = { Text("Repository manifest URL (plugins.min.json)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Button(
                                            onClick = onAddCustomRepo,
                                            enabled = repositoryUrlInput.isNotBlank() && !repositoryRefreshing,
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text("Add URL")
                                        }
                                        OutlinedButton(
                                            onClick = onRefreshCatalog,
                                            enabled = !repositoryRefreshing && extensionRepositories.isNotEmpty(),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text(if (repositoryRefreshing) "Refreshing…" else "Refresh")
                                        }
                                    }
                                }
                            }
                        }
                        items(extensionRepositories, contentType = { "extension_repo" }) { repository ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.82f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = repository,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp),
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val removeInteraction = remember { MutableInteractionSource() }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .glassPressScale(removeInteraction, pressedScale = 0.90f)
                                            .clip(CircleShape)
                                            .liquidGlass(shape = CircleShape)
                                            .interactiveFrostTouch(shape = CircleShape)
                                            .clickable(
                                                interactionSource = removeInteraction,
                                                indication = ripple(),
                                                role = Role.Button,
                                                onClick = { onRemoveRepo(repository) },
                                            ),
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.delete_24px),
                                            contentDescription = "Remove repository",
                                            modifier = Modifier.size(18.dp),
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
}

@Composable
private fun ProviderDiagnosticsDialog(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allApis = remember { apis.sortedBy { it.name.lowercase() } }
    var probeQuery by remember { mutableStateOf("shadow") }
    var targetFilter by remember { mutableIntStateOf(0) } // 0 = Active, 1 = Extensions, 2 = Single, 3 = Catalog Compat
    var selectedProviderName by remember(allApis) {
        mutableStateOf(allApis.firstOrNull()?.name.orEmpty())
    }
    var deepCheck by remember { mutableStateOf(false) }
    var englishOnlyCatalog by remember { mutableStateOf(true) }
    var compatStatusFilter by remember { mutableIntStateOf(0) } // 0=All, 1=Bad, 2=CF, 3=Warn, 4=OK
    var running by remember { mutableStateOf(false) }
    var runToken by remember { mutableIntStateOf(0) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    var statusText by remember { mutableStateOf("") }
    var savedLogPath by remember { mutableStateOf<String?>(null) }
    var progressDone by remember { mutableIntStateOf(0) }
    var progressTotal by remember { mutableIntStateOf(0) }
    var results by remember {
        mutableStateOf<List<com.lagradost.quicknovel.providers.ProviderDiagnosticResult>>(emptyList())
    }
    var compatResults by remember {
        mutableStateOf<List<com.lagradost.quicknovel.providers.ExtensionCompatibilityResult>>(emptyList())
    }

    fun cancelRun() {
        runToken++
        activeJob?.cancel()
        activeJob = null
        running = false
        statusText = "Scan cancelled"
    }

    fun runDiagnostics() {
        if (running || activeJob?.isActive == true) return
        val currentRunToken = ++runToken
        savedLogPath = null
        if (targetFilter == 3) {
            running = true
            progressDone = 0
            progressTotal = 0
            compatResults = emptyList()
            statusText = "Loading LNReader catalog manifest…"
            activeJob = scope.launch {
                try {
                    val catalogResult = com.lagradost.quicknovel.providers.ExtensionCompatibilityScanner
                        .loadCatalogForScan(context)
                    val listings = catalogResult.getOrElse { error ->
                        statusText = error.message ?: "Failed to load extension catalog."
                        showToast(statusText)
                        return@launch
                    }.filter { listing ->
                        !englishOnlyCatalog ||
                            listing.language.contains("english", ignoreCase = true) ||
                            listing.language.equals("en", ignoreCase = true)
                    }
                    if (listings.isEmpty()) {
                        statusText = "No catalog plugins matched the selected filter."
                        return@launch
                    }
                    progressTotal = listings.size
                    statusText = "Inspecting ${listings.size} uninstalled plugin(s) in memory…"
                    val scanned = com.lagradost.quicknovel.providers.ExtensionCompatibilityScanner.scanCatalog(
                        listings = listings,
                        concurrency = 5,
                        onProgress = { done, total, latest ->
                            scope.launch(Dispatchers.Main) {
                                if (!running || runToken != currentRunToken) return@launch
                                progressDone = done
                                progressTotal = total
                                compatResults = (compatResults.filterNot {
                                    it.id == latest.id && it.name == latest.name
                                } + latest).sortedWith(
                                    compareBy<com.lagradost.quicknovel.providers.ExtensionCompatibilityResult> {
                                        when (it.status) {
                                            com.lagradost.quicknovel.providers.ExtensionCompatStatus.INCOMPATIBLE -> 0
                                            com.lagradost.quicknovel.providers.ExtensionCompatStatus.CLOUDFLARE -> 1
                                            com.lagradost.quicknovel.providers.ExtensionCompatStatus.WARNING -> 2
                                            com.lagradost.quicknovel.providers.ExtensionCompatStatus.COMPATIBLE -> 3
                                        }
                                    }.thenBy { it.name.lowercase() }
                                )
                            }
                        },
                    )
                    if (runToken != currentRunToken) return@launch
                    compatResults = scanned.distinctBy { "${it.id}:${it.name}" }.sortedWith(
                        compareBy<com.lagradost.quicknovel.providers.ExtensionCompatibilityResult> {
                            when (it.status) {
                                com.lagradost.quicknovel.providers.ExtensionCompatStatus.INCOMPATIBLE -> 0
                                com.lagradost.quicknovel.providers.ExtensionCompatStatus.CLOUDFLARE -> 1
                                com.lagradost.quicknovel.providers.ExtensionCompatStatus.WARNING -> 2
                                com.lagradost.quicknovel.providers.ExtensionCompatStatus.COMPATIBLE -> 3
                            }
                        }.thenBy { it.name.lowercase() }
                    )
                    val report = com.lagradost.quicknovel.providers.ExtensionCompatibilityScanner
                        .formatDiagnosticLogReport(
                            providerResults = results,
                            compatResults = compatResults,
                        )
                    val file = withContext(Dispatchers.IO) {
                        com.lagradost.quicknovel.providers.ExtensionCompatibilityScanner.writeReportFile(
                            context = context,
                            reportText = report,
                        )
                    }
                    savedLogPath = file.absolutePath
                    statusText = "Saved log: ${file.name}"
                } finally {
                    if (runToken == currentRunToken) {
                        running = false
                        activeJob = null
                    }
                }
            }
            return
        }

        val activeSet = context.getApiSettings()
        val targets = when (targetFilter) {
            0 -> allApis.filter { it.name in activeSet }
            1 -> allApis.filterIsInstance<com.lagradost.quicknovel.extensions.ExtensionMainAPI>()
            else -> allApis.filter { it.name == selectedProviderName }
        }.distinctBy { it.name }
        if (targets.isEmpty()) {
            showToast("No matching providers to test.")
            return
        }
        running = true
        progressDone = 0
        progressTotal = targets.size
        results = emptyList()
        statusText = "Testing ${targets.size} provider(s)…"
        activeJob = scope.launch {
            try {
                val collected = com.lagradost.quicknovel.providers.ProviderDiagnostics.diagnoseBatch(
                    apis = targets,
                    query = probeQuery,
                    deepCheck = deepCheck,
                    concurrency = if (targetFilter == 2) 1 else 4,
                    onProgress = { done, total, latest ->
                        scope.launch(Dispatchers.Main) {
                            if (!running || runToken != currentRunToken) return@launch
                            progressDone = done
                            progressTotal = total
                            results = (results.filterNot {
                                it.providerName == latest.providerName
                            } + latest).sortedBy { it.providerName.lowercase() }
                        }
                    },
                )
                if (runToken != currentRunToken) return@launch
                results = collected.distinctBy { it.providerName }.sortedWith(
                    compareBy<com.lagradost.quicknovel.providers.ProviderDiagnosticResult> {
                        when (it.status) {
                            com.lagradost.quicknovel.providers.DiagnosticStatus.ERROR -> 0
                            com.lagradost.quicknovel.providers.DiagnosticStatus.CLOUDFLARE -> 1
                            com.lagradost.quicknovel.providers.DiagnosticStatus.EMPTY -> 2
                            com.lagradost.quicknovel.providers.DiagnosticStatus.OK -> 3
                        }
                    }.thenBy { it.providerName.lowercase() }
                )
                val report = com.lagradost.quicknovel.providers.ExtensionCompatibilityScanner
                    .formatDiagnosticLogReport(
                        providerResults = results,
                        compatResults = compatResults,
                    )
                val file = withContext(Dispatchers.IO) {
                    com.lagradost.quicknovel.providers.ExtensionCompatibilityScanner.writeReportFile(
                        context = context,
                        reportText = report,
                    )
                }
                savedLogPath = file.absolutePath
                statusText = "Saved log: ${file.name}"
            } finally {
                if (runToken == currentRunToken) {
                    running = false
                    activeJob = null
                }
            }
        }
    }

    fun exportAndShareLog() {
        if (results.isEmpty() && compatResults.isEmpty()) {
            showToast("Run a diagnostic scan first.")
            return
        }
        scope.launch {
            val report = com.lagradost.quicknovel.providers.ExtensionCompatibilityScanner
                .formatDiagnosticLogReport(
                    providerResults = results,
                    compatResults = compatResults,
                )
            val file = withContext(Dispatchers.IO) {
                com.lagradost.quicknovel.providers.ExtensionCompatibilityScanner.writeReportFile(
                    context = context,
                    reportText = report,
                )
            }
            savedLogPath = file.absolutePath
            com.lagradost.quicknovel.providers.ExtensionCompatibilityScanner.shareReportFile(context, file)
                .onFailure { err -> showToast(err.message ?: "Could not open share sheet.") }
        }
    }

    fun copyReportToClipboard() {
        if (results.isEmpty() && compatResults.isEmpty()) {
            showToast("Run a diagnostic scan first.")
            return
        }
        val report = com.lagradost.quicknovel.providers.ExtensionCompatibilityScanner
            .formatDiagnosticLogReport(
                providerResults = results,
                compatResults = compatResults,
            )
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("Novel Intent Diagnostics", report))
        showToast("Diagnostic report copied to clipboard", Toast.LENGTH_SHORT)
    }

    Dialog(
        onDismissRequest = { if (!running) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.90f),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Provider Diagnostics",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (targetFilter == 3) {
                                "Check uninstalled LNReader plugins without installing them"
                            } else {
                                "Live connectivity check for built-in and LNReader providers"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { if (running) cancelRun() else onDismiss() }) {
                        Text(if (running) "Cancel" else "Close")
                    }
                }

                val modes = remember { listOf("Active", "Extensions", "Single", "Catalog Compat") }
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(modes.size, key = { modes[it] }, contentType = { "mode_chip" }) { idx ->
                        FilterChip(
                            selected = targetFilter == idx,
                            onClick = { if (!running) targetFilter = idx },
                            label = { Text(modes[idx]) },
                        )
                    }
                }

                if (targetFilter == 2 && allApis.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(allApis, key = { it.name }, contentType = { "filter_chip" }) { api ->
                            FilterChip(
                                selected = selectedProviderName == api.name,
                                onClick = { if (!running) selectedProviderName = api.name },
                                label = { Text(api.name, maxLines = 1) },
                            )
                        }
                    }
                }

                if (targetFilter == 3) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "English plugins only (faster scan)",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = englishOnlyCatalog,
                            onCheckedChange = { if (!running) englishOnlyCatalog = it },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = { runDiagnostics() },
                            enabled = !running,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(if (running) "Scanning $progressDone/$progressTotal" else "Scan Catalog")
                        }
                        OutlinedButton(
                            onClick = { exportAndShareLog() },
                            enabled = !running && (results.isNotEmpty() || compatResults.isNotEmpty()),
                        ) {
                            Text("Share Log")
                        }
                        OutlinedButton(
                            onClick = { copyReportToClipboard() },
                            enabled = !running && (results.isNotEmpty() || compatResults.isNotEmpty()),
                        ) {
                            Text("Copy")
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = probeQuery,
                            onValueChange = { probeQuery = it },
                            label = { Text("Search probe") },
                            singleLine = true,
                            enabled = !running,
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = { runDiagnostics() },
                            enabled = !running,
                        ) {
                            Text(if (running) "$progressDone/$progressTotal" else "Run Test")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Deep check (load novel & first chapter)",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = deepCheck,
                            onCheckedChange = { if (!running) deepCheck = it },
                        )
                    }

                    if (results.isNotEmpty() || compatResults.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { exportAndShareLog() },
                                enabled = !running,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Save & Share Log")
                            }
                            OutlinedButton(
                                onClick = { copyReportToClipboard() },
                                enabled = !running,
                            ) {
                                Text("Copy")
                            }
                        }
                    }
                }

                if (running) {
                    if (progressTotal > 0) {
                        LinearProgressIndicator(
                            progress = { progressDone.toFloat() / progressTotal.coerceAtLeast(1) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }

                if (statusText.isNotBlank()) {
                    Text(
                        text = savedLogPath?.let { "$statusText ($it)" } ?: statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (targetFilter == 3) {
                    if (compatResults.isNotEmpty()) {
                        val (okCount, warnCount, cfCount, badCount) = remember(compatResults) {
                            var ok = 0
                            var warn = 0
                            var cf = 0
                            var bad = 0
                            for (item in compatResults) {
                                when (item.status) {
                                    com.lagradost.quicknovel.providers.ExtensionCompatStatus.COMPATIBLE -> ok++
                                    com.lagradost.quicknovel.providers.ExtensionCompatStatus.WARNING -> warn++
                                    com.lagradost.quicknovel.providers.ExtensionCompatStatus.CLOUDFLARE -> cf++
                                    com.lagradost.quicknovel.providers.ExtensionCompatStatus.INCOMPATIBLE -> bad++
                                }
                            }
                            listOf(ok, warn, cf, bad)
                        }
                        Text(
                            text = "Compatible: $okCount · Warning: $warnCount · Cloudflare: $cfCount · Incompatible: $badCount",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val filters = remember { listOf("All", "Incompatible", "Cloudflare", "Warning", "Compatible") }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(filters.size, key = { filters[it] }, contentType = { "status_filter_chip" }) { idx ->
                                FilterChip(
                                    selected = compatStatusFilter == idx,
                                    onClick = { compatStatusFilter = idx },
                                    label = { Text(filters[idx]) },
                                )
                            }
                        }
                    }
                    val visibleCompat = remember(compatResults, compatStatusFilter) {
                        when (compatStatusFilter) {
                            1 -> compatResults.filter { it.status == com.lagradost.quicknovel.providers.ExtensionCompatStatus.INCOMPATIBLE }
                            2 -> compatResults.filter { it.status == com.lagradost.quicknovel.providers.ExtensionCompatStatus.CLOUDFLARE }
                            3 -> compatResults.filter { it.status == com.lagradost.quicknovel.providers.ExtensionCompatStatus.WARNING }
                            4 -> compatResults.filter { it.status == com.lagradost.quicknovel.providers.ExtensionCompatStatus.COMPATIBLE }
                            else -> compatResults
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(visibleCompat, key = { "${it.id}:${it.name}:${it.version}" }, contentType = { "compat_item" }) { item ->
                            val statusColor = when (item.status) {
                                com.lagradost.quicknovel.providers.ExtensionCompatStatus.COMPATIBLE -> Color(0xFF34D399)
                                com.lagradost.quicknovel.providers.ExtensionCompatStatus.WARNING -> Color(0xFFFBBF24)
                                com.lagradost.quicknovel.providers.ExtensionCompatStatus.CLOUDFLARE -> Color(0xFFFB923C)
                                com.lagradost.quicknovel.providers.ExtensionCompatStatus.INCOMPATIBLE -> Color(0xFFF87171)
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "${item.name} (${item.language}) · v${item.version}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = item.status.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = statusColor,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    Text(
                                        text = item.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 5,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    if (results.isNotEmpty()) {
                        val okCount = results.count { it.status == com.lagradost.quicknovel.providers.DiagnosticStatus.OK }
                        val cfCount = results.count { it.status == com.lagradost.quicknovel.providers.DiagnosticStatus.CLOUDFLARE }
                        val emptyCount = results.count { it.status == com.lagradost.quicknovel.providers.DiagnosticStatus.EMPTY }
                        val errCount = results.count { it.status == com.lagradost.quicknovel.providers.DiagnosticStatus.ERROR }
                        Text(
                            text = "OK: $okCount · Cloudflare: $cfCount · Empty: $emptyCount · Errors: $errCount",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(results, key = { "${it.providerName}:${it.lang}:${it.isExtension}" }, contentType = { "diagnostic_item" }) { item ->
                            val statusColor = when (item.status) {
                                com.lagradost.quicknovel.providers.DiagnosticStatus.OK -> Color(0xFF34D399)
                                com.lagradost.quicknovel.providers.DiagnosticStatus.CLOUDFLARE -> Color(0xFFFBBF24)
                                com.lagradost.quicknovel.providers.DiagnosticStatus.EMPTY -> Color(0xFF94A3B8)
                                com.lagradost.quicknovel.providers.DiagnosticStatus.ERROR -> Color(0xFFF87171)
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "${item.providerName} (${item.lang})${if (item.isExtension) " · Ext" else ""}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = "${item.status.name} · ${item.latencyMs}ms",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = statusColor,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    Text(
                                        text = item.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis,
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
private fun CloudSyncCrystalCard(
    settings: com.lagradost.cloudstream4.AppSettings,
    backupScope: BackupUtils.BackupScope,
    onRestored: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val glassStyle = LocalGlassStyle.current

    val syncBookmarks by settings.sync.syncBookmarks.collectAsState()
    val syncSettings by settings.sync.syncSettings.collectAsState()
    val syncProgress by settings.sync.syncProgress.collectAsState()
    val savedFolderUri by settings.sync.cloudFolderUri.collectAsState()
    val lastSyncMs by settings.sync.lastCloudSyncMs.collectAsState()

    var expanded by rememberSaveable { mutableStateOf(false) }
    var activeTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Cloud Folder, 1 = Preferences
    var busy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
        }
        settings.sync.cloudFolderUri.set(uri.toString())
        statusMessage = "Sync folder linked."
        showToast("Cloud sync folder linked", Toast.LENGTH_SHORT)
    }

    val lastSyncLabel = remember(lastSyncMs) {
        if (lastSyncMs > 0L) {
            "Last synced ${SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(lastSyncMs))}"
        } else {
            "Not synced yet"
        }
    }

    Surface(
        shape = GlassCardShape(),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(
            alpha = glassStyle.containerAlpha.coerceIn(0.68f, 0.94f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(GlassCardShape())
            .liquidGlass(shape = GlassCardShape(), accentGlow = expanded),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.cs3_cloud),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cloud Sync & Preferences",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (savedFolderUri.isNotBlank()) "Folder linked · $lastSyncLabel" else "Configure backup scope & cloud folder",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    painter = painterResource(R.drawable.ic_baseline_keyboard_arrow_down_24),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer { rotationZ = if (expanded) 180f else 0f },
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = activeTab == 0,
                            onClick = { activeTab = 0 },
                            label = { Text("Cloud Folder") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        FilterChip(
                            selected = activeTab == 1,
                            onClick = { activeTab = 1 },
                            label = { Text("Sync Scope") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (activeTab == 0) {
                        Text(
                            text = "Link any folder from Google Drive, Nextcloud, Dropbox, Syncthing, or local storage. Works without Play Services OAuth.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = { runCatching { folderPicker.launch(null) } },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.folder_24px),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (savedFolderUri.isBlank()) "Link Cloud / Drive Folder" else "Change Sync Folder")
                        }
                        if (savedFolderUri.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    enabled = !busy,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        val uri = runCatching { Uri.parse(savedFolderUri) }.getOrNull() ?: return@Button
                                        busy = true
                                        statusMessage = "Syncing to folder…"
                                        scope.launch {
                                            BackupUtils.syncToFolder(context, uri, backupScope)
                                                .onSuccess { name ->
                                                    settings.sync.lastCloudSyncMs.set(System.currentTimeMillis())
                                                    statusMessage = "Synced $name"
                                                    showToast("Synced $name", Toast.LENGTH_SHORT)
                                                }
                                                .onFailure { err ->
                                                    statusMessage = "Sync failed: ${err.message}"
                                                    showToast("Sync failed: ${err.message}", Toast.LENGTH_LONG)
                                                }
                                            busy = false
                                        }
                                    },
                                ) {
                                    Text("Sync Now")
                                }
                                OutlinedButton(
                                    enabled = !busy,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        val uri = runCatching { Uri.parse(savedFolderUri) }.getOrNull() ?: return@OutlinedButton
                                        busy = true
                                        statusMessage = "Restoring latest…"
                                        scope.launch {
                                            BackupUtils.restoreLatestFromFolder(
                                                context = context,
                                                folderUri = uri,
                                                scope = backupScope,
                                                mergeExisting = true,
                                            ).onSuccess { summary ->
                                                statusMessage = "Merged ${summary.bookmarkCount} bookmarks & ${summary.customCategoryCount} folders"
                                                showToast(R.string.restore_success, Toast.LENGTH_LONG)
                                                onRestored()
                                            }.onFailure { err ->
                                                statusMessage = "Restore failed: ${err.message}"
                                                showToast("Restore failed: ${err.message}", Toast.LENGTH_LONG)
                                            }
                                            busy = false
                                        }
                                    },
                                ) {
                                    Text("Restore Latest")
                                }
                            }
                        }
                        if (statusMessage != null) {
                            Text(
                                text = statusMessage!!,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SyncToggleRow(
                                title = "Sync Bookmarks & Library",
                                subtitle = "Default statuses, custom folders, covers & assignments",
                                checked = syncBookmarks,
                                onCheckedChange = { settings.sync.syncBookmarks.set(it) },
                            )
                            SyncToggleRow(
                                title = "Sync App Settings",
                                subtitle = "Appearance presets, reader preferences & layout (never includes bot tokens)",
                                checked = syncSettings,
                                onCheckedChange = { settings.sync.syncSettings.set(it) },
                            )
                            SyncToggleRow(
                                title = "Sync Progress & History",
                                subtitle = "Last read chapter, scroll position & reading time",
                                checked = syncProgress,
                                onCheckedChange = { settings.sync.syncProgress.set(it) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun TelegramBackupCrystalCard(
    settings: com.lagradost.cloudstream4.AppSettings,
    backupScope: BackupUtils.BackupScope,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val glassStyle = LocalGlassStyle.current

    // Always empty by default unless the user explicitly enters their own credentials.
    var botToken by remember { mutableStateOf(TelegramBackupHelper.getBotToken(context)) }
    var chatId by remember { mutableStateOf(TelegramBackupHelper.getChatId(context)) }
    var tokenVisible by remember { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var progressText by remember { mutableStateOf<String?>(null) }

    val deleteAfterUpload by settings.sync.tgDeleteLocalAfterUpload.collectAsState()
    val includeAppJson by settings.sync.tgIncludeAppBackupJson.collectAsState()
    val lastTgBackupMs = remember(busy) { TelegramBackupHelper.getLastBackupMs(context) }

    Surface(
        shape = GlassCardShape(),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(
            alpha = glassStyle.containerAlpha.coerceIn(0.68f, 0.94f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(GlassCardShape())
            .liquidGlass(shape = GlassCardShape(), accentGlow = expanded),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_outline_share_24),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Telegram Cloud Backup",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (lastTgBackupMs > 0L) {
                            "Last backup ${SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(lastTgBackupMs))}"
                        } else {
                            "Back up EPUBs & library JSON to your private Telegram bot"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(onClick = { showGuide = true }) {
                    Text("Guide")
                }
                Icon(
                    painter = painterResource(R.drawable.ic_baseline_keyboard_arrow_down_24),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer { rotationZ = if (expanded) 180f else 0f },
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = botToken,
                        onValueChange = { botToken = it },
                        label = { Text("Telegram Bot Token") },
                        placeholder = { Text("Paste token from @BotFather") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        visualTransformation = if (tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton(onClick = { tokenVisible = !tokenVisible }) {
                                Text(if (tokenVisible) "Hide" else "Show")
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = chatId,
                        onValueChange = { chatId = it },
                        label = { Text("Telegram Chat ID") },
                        placeholder = { Text("Your numeric ID or @channel") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SyncToggleRow(
                        title = "Include library & settings JSON",
                        subtitle = "Uploads a scoped backup alongside local EPUB files (excludes bot token)",
                        checked = includeAppJson,
                        onCheckedChange = { settings.sync.tgIncludeAppBackupJson.set(it) },
                    )
                    SyncToggleRow(
                        title = "Delete local EPUB after upload",
                        subtitle = "Frees device storage once each EPUB finishes uploading to Telegram",
                        checked = deleteAfterUpload,
                        onCheckedChange = { settings.sync.tgDeleteLocalAfterUpload.set(it) },
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            enabled = !busy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                            onClick = {
                                TelegramBackupHelper.saveCredentials(context, botToken, chatId)
                                busy = true
                                progressText = "Testing Telegram connection…"
                                scope.launch {
                                    TelegramBackupHelper.testConnection(botToken, chatId)
                                        .onSuccess { msg ->
                                            progressText = msg
                                            showToast(msg, Toast.LENGTH_SHORT)
                                        }
                                        .onFailure { err ->
                                            progressText = err.message
                                            showToast(err.message ?: "Connection failed", Toast.LENGTH_LONG)
                                        }
                                    busy = false
                                }
                            },
                        ) {
                            Text("Test")
                        }
                        Button(
                            enabled = !busy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1.6f),
                            onClick = {
                                TelegramBackupHelper.saveCredentials(context, botToken, chatId)
                                busy = true
                                progressText = "Starting Telegram backup…"
                                scope.launch {
                                    TelegramBackupHelper.backupAppDataAndEpubs(
                                        context = context,
                                        scope = backupScope,
                                        includeAppBackupJson = includeAppJson,
                                        deleteLocalEpubAfterUpload = deleteAfterUpload,
                                        onProgress = { msg -> progressText = msg },
                                    ).onSuccess { summary ->
                                        val detail = buildString {
                                            append("Uploaded ${summary.uploadedCount} file(s)")
                                            if (summary.skippedCount > 0) append(" · skipped ${summary.skippedCount} (>49 MB)")
                                            if (summary.deletedLocalCount > 0) append(" · freed ${summary.deletedLocalCount} local")
                                            if (summary.failedNames.isNotEmpty()) append(" · failed ${summary.failedNames.size}")
                                        }
                                        progressText = detail
                                        showToast(detail, Toast.LENGTH_LONG)
                                    }.onFailure { err ->
                                        progressText = err.message
                                        showToast(err.message ?: "Backup failed", Toast.LENGTH_LONG)
                                    }
                                    busy = false
                                }
                            },
                        ) {
                            Text(if (busy) "Backing up…" else "Backup Now")
                        }
                    }

                    if (busy) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    if (!progressText.isNullOrBlank()) {
                        Text(
                            text = progressText!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }

    if (showGuide) {
        val dialogShape = GlassCardShape()
        EnableDialogWindowBlur()
        AlertDialog(
            onDismissRequest = { showGuide = false },
            containerColor = crystalDialogContainerColor(),
            shape = dialogShape,
            modifier = Modifier.liquidGlass(
                shape = dialogShape,
                borderAlpha = (glassStyle.borderAlpha * 1.15f).coerceAtLeast(0.16f),
                accentGlow = true,
            ),
            title = { Text("Telegram Setup Guide", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1. Open Telegram and message @BotFather → /newbot to create your personal bot and copy the Bot Token.", style = MaterialTheme.typography.bodySmall)
                    Text("2. Send a message to your new bot (or add it as an admin to a private channel).", style = MaterialTheme.typography.bodySmall)
                    Text("3. Get your numeric Chat ID using @userinfobot (or use your @channel username).", style = MaterialTheme.typography.bodySmall)
                    Text("4. Paste both values here and tap Test. Credentials are stored privately on this device only and are never saved into exported backups.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            },
            confirmButton = {
                WhiteButton(
                    text = "Got it",
                    onClick = { showGuide = false },
                )
            },
        )
    }
}

@PreviewLightDark
@Composable
private fun SettingScreenPreview() {
    CloudStreamPreviewTheme {
        SettingScreen.Content()

    }
}