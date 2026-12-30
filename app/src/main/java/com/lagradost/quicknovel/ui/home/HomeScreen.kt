package com.lagradost.quicknovel.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.lagradost.cloudstream4.compose.GlassCardShape
import com.lagradost.cloudstream4.compose.PillShape
import com.lagradost.cloudstream4.compose.Screen
import com.lagradost.cloudstream4.compose.glassPressScale
import com.lagradost.cloudstream4.compose.interactiveFrostTouch
import com.lagradost.cloudstream4.compose.liquidGlass
import com.lagradost.quicknovel.CommonActivity
import com.lagradost.quicknovel.MainAPI
import com.lagradost.quicknovel.MainActivity.Companion.navigate
import com.lagradost.quicknovel.R
import com.lagradost.quicknovel.compose.BaseSearchBar
import com.lagradost.quicknovel.compose.isLandscape
import com.lagradost.quicknovel.extensions.ExtensionMainAPI
import com.lagradost.quicknovel.extensions.ExtensionProviderRegistry
import com.lagradost.quicknovel.ui.mainpage.MainPageFragment
import com.lagradost.quicknovel.util.SubtitleHelper

object HomeScreen : Screen {
    @Composable
    override fun Content() {
        val viewModel = viewModel<HomeViewModel>()
        val apis by viewModel.homeApisState.collectAsStateWithLifecycle()
        val extensionRevision by ExtensionProviderRegistry.revision.collectAsStateWithLifecycle()

        LaunchedEffect(extensionRevision) {
            viewModel.refreshApis()
        }

        HomeScreenContent(
            apis = apis,
            onOpenProvider = { api ->
                CommonActivity.activity?.navigate(
                    R.id.global_to_navigation_mainpage,
                    MainPageFragment.newInstance(api.name),
                )
            },
            onOpenSettings = {
                CommonActivity.activity?.navigate(R.id.navigation_settings)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreenContent(
    apis: List<MainAPI>,
    onOpenProvider: (MainAPI) -> Unit,
    onOpenSettings: () -> Unit,
) {
    var filterQuery by rememberSaveable { mutableStateOf("") }
    var selectedLang by rememberSaveable { mutableStateOf("all") }
    var selectedKind by rememberSaveable { mutableStateOf("all") }

    val availableLangs = remember(apis) {
        apis.map { it.lang.lowercase() }
            .distinct()
            .sorted()
    }

    val effectiveSelectedLang = if (selectedLang != "all" && selectedLang !in availableLangs) {
        "all"
    } else {
        selectedLang
    }

    val hasExtensions = remember(apis) { apis.any { it is ExtensionMainAPI } }
    val filteredApis = remember(apis, filterQuery, effectiveSelectedLang, selectedKind) {
        val q = filterQuery.trim()
        apis.filter { api ->
            val matchesLang = effectiveSelectedLang == "all" ||
                api.lang.equals(effectiveSelectedLang, ignoreCase = true)
            val matchesKind = when (selectedKind) {
                "builtin" -> api !is ExtensionMainAPI
                "extension" -> api is ExtensionMainAPI
                else -> true
            }
            val matchesQuery = q.isBlank() ||
                api.name.contains(q, ignoreCase = true) ||
                api.lang.contains(q, ignoreCase = true)
            matchesLang && matchesKind && matchesQuery
        }
    }

    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(snapAnimationSpec = null)
    val hasWallpaper = com.lagradost.cloudstream4.compose.LocalGlassStyle.current.hasWallpaper

    Scaffold(
        containerColor = if (hasWallpaper) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            BaseSearchBar(
                placeholder = stringResource(R.string.explore) + "…",
                onQueryChange = { filterQuery = it },
                onSearch = { filterQuery = it },
                scrollBehavior = scrollBehavior,
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.search_icon),
                        contentDescription = stringResource(R.string.search),
                        modifier = Modifier.size(24.dp),
                    )
                },
                trailingIcon = {
                    val extInteraction = remember { MutableInteractionSource() }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(34.dp)
                            .glassPressScale(extInteraction, pressedScale = 0.90f)
                            .liquidGlass(shape = CircleShape)
                            .interactiveFrostTouch(shape = CircleShape)
                            .clickable(
                                interactionSource = extInteraction,
                                indication = ripple(bounded = true),
                                onClick = onOpenSettings,
                            ),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.extension_24px),
                            contentDescription = stringResource(R.string.title_settings),
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                },
            ) {
                if (availableLangs.size > 1 || hasExtensions) {
                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (hasExtensions) {
                                val kindItems = listOf(
                                    "all" to "All (${apis.size})",
                                    "builtin" to "Built-in",
                                    "extension" to "Extensions",
                                )
                                items(kindItems, key = { "kind_${it.first}" }, contentType = { "filter_pill" }) { (kindKey, kindLabel) ->
                                    ExploreFilterPill(
                                        label = kindLabel,
                                        selected = selectedKind == kindKey,
                                        onClick = { selectedKind = kindKey },
                                    )
                                }
                            }
                            if (availableLangs.size > 1) {
                                item(key = "all") {
                                    ExploreFilterPill(
                                        label = "All langs",
                                        selected = effectiveSelectedLang == "all",
                                        onClick = { selectedLang = "all" },
                                    )
                                }
                                items(availableLangs, key = { it }, contentType = { "filter_pill" }) { lang ->
                                    val flag = SubtitleHelper.getFlagFromIso(lang) ?: "🌐"
                                    val label = SubtitleHelper.fromTwoLettersToLanguage(lang) ?: lang.uppercase()
                                    ExploreFilterPill(
                                        label = "$flag $label",
                                        selected = effectiveSelectedLang == lang,
                                        onClick = {
                                            selectedLang = if (effectiveSelectedLang == lang) "all" else lang
                                        },
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
        },
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = innerPadding.calculateStartPadding(LocalLayoutDirection.current),
                    end = innerPadding.calculateEndPadding(LocalLayoutDirection.current),
                    top = innerPadding.calculateTopPadding(),
                )
                .clipToBounds(),
        ) {
            if (filteredApis.isEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                        .liquidGlass(shape = GlassCardShape(), accentGlow = true)
                        .interactiveFrostTouch(shape = GlassCardShape())
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(60.dp)
                            .liquidGlass(
                                shape = CircleShape,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                borderAlpha = 0.28f,
                            ),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.extension_24px),
                            contentDescription = null,
                            modifier = Modifier.size(30.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = if (apis.isEmpty()) {
                            "No sources enabled for the selected languages."
                        } else {
                            "No sources match the active filters."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (filterQuery.isNotBlank() || effectiveSelectedLang != "all" || selectedKind != "all") {
                            Button(
                                shape = CircleShape,
                                onClick = {
                                    filterQuery = ""
                                    selectedLang = "all"
                                    selectedKind = "all"
                                },
                            ) {
                                Text("Reset filters")
                            }
                        } else {
                            Button(
                                shape = CircleShape,
                                onClick = onOpenSettings,
                            ) {
                                Text("Manage sources")
                            }
                        }
                    }
                }
            } else {
                val quickAccessApis = remember(filteredApis, filterQuery, effectiveSelectedLang, selectedKind) {
                    if (filterQuery.isBlank() && effectiveSelectedLang == "all" && selectedKind == "all" && filteredApis.size > 4) {
                        filteredApis.take(6)
                    } else {
                        emptyList()
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(if (isLandscape) 4 else 2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 108.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (quickAccessApis.isNotEmpty()) {
                        item(key = "quick_access_deck", span = { GridItemSpan(maxLineSpan) }) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(bottom = 6.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "QUICK ACCESS",
                                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.3.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = "${quickAccessApis.size} spotlight",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    items(quickAccessApis, key = { "quick_${it.name}" }, contentType = { "spotlight_tile" }) { api ->
                                        HomeSpotlightTile(
                                            api = api,
                                            onClick = { onOpenProvider(api) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item(key = "sources_header", contentType = "header", span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "ALL SOURCES",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.3.sp),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                                    .padding(horizontal = 9.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = "${filteredApis.size} available",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                    items(filteredApis, key = { it.name }, contentType = { "provider_card" }) { api ->
                        HomeProviderCard(
                            api = api,
                            onClick = { onOpenProvider(api) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExploreFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val glassStyle = com.lagradost.cloudstream4.compose.LocalGlassStyle.current
    Box(
        contentAlignment = Alignment.Center,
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
            .padding(horizontal = 13.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun HomeSpotlightTile(
    api: MainAPI,
    onClick: () -> Unit,
) {
    val cardShape = RoundedCornerShape(24.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val accent = MaterialTheme.colorScheme.primary
    val subtleTint = remember(api.name, accent) {
        val huePalette = listOf(
            Color(0xFF60A5FA),
            Color(0xFF38BDF8),
            Color(0xFF2DD4BF),
            Color(0xFFA78BFA),
            Color(0xFFF472B6),
            Color(0xFF34D399),
            Color(0xFFFBBF24),
            Color(0xFF818CF8),
        )
        val pick = huePalette[(api.name.hashCode() and Int.MAX_VALUE) % huePalette.size]
        lerp(pick, accent, 0.36f)
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
        modifier = Modifier
            .width(96.dp)
            .glassPressScale(interactionSource, pressedScale = 0.95f)
            .liquidGlass(
                shape = cardShape,
                borderAlpha = 0.20f,
                tint = subtleTint.copy(alpha = 0.14f),
            )
            .interactiveFrostTouch(spotlightColor = subtleTint, shape = cardShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 12.dp),
    ) {
        com.lagradost.quicknovel.ui.common.ProviderIcon(
            iconId = api.iconId,
            iconUrl = api.iconUrl,
            iconBackgroundId = api.iconBackgroundId,
            contentDescription = api.name,
            containerSize = 44.dp,
            iconSize = 28.dp,
            cornerRadius = 22.dp,
            highlightBorder = true,
            highlightColor = subtleTint,
            circular = true,
        )
        Text(
            text = api.name,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HomeProviderCard(
    api: MainAPI,
    onClick: () -> Unit,
) {
    val cardShape = PillShape()
    val interactionSource = remember { MutableInteractionSource() }
    val accent = MaterialTheme.colorScheme.primary
    val subtleTint = remember(api.name, accent) {
        val huePalette = listOf(
            Color(0xFF60A5FA),
            Color(0xFF38BDF8),
            Color(0xFF2DD4BF),
            Color(0xFFA78BFA),
            Color(0xFFF472B6),
            Color(0xFF34D399),
            Color(0xFFFBBF24),
            Color(0xFF818CF8),
        )
        val pick = huePalette[(api.name.hashCode() and Int.MAX_VALUE) % huePalette.size]
        lerp(pick, accent, 0.38f)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .glassPressScale(interactionSource, pressedScale = 0.962f)
            .liquidGlass(
                shape = cardShape,
                borderAlpha = maxOf(com.lagradost.cloudstream4.compose.LocalGlassStyle.current.borderAlpha, 0.16f),
                tint = subtleTint.copy(alpha = 0.12f),
            )
            .interactiveFrostTouch(spotlightColor = subtleTint, shape = cardShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            com.lagradost.quicknovel.ui.common.ProviderIcon(
                iconId = api.iconId,
                iconUrl = api.iconUrl,
                iconBackgroundId = api.iconBackgroundId,
                contentDescription = api.name,
                containerSize = 44.dp,
                iconSize = 30.dp,
                cornerRadius = 22.dp,
                circular = true,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = api.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val flag = SubtitleHelper.getFlagFromIso(api.lang) ?: "🌐"
                val kind = if (api is ExtensionMainAPI) "Extension" else "Built-in"
                Text(
                    text = "$flag ${api.lang.uppercase()} · $kind",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.06f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.arrow_forward_24px),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
