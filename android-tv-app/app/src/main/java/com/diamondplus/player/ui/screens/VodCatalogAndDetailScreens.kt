package com.diamondplus.player.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.view.KeyEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.diamondplus.player.data.local.CategoryEntity
import com.diamondplus.player.data.local.ChannelEntity
import com.diamondplus.player.data.local.DownloadStatus
import com.diamondplus.player.data.local.OfflineDownloadItem
import com.diamondplus.player.data.local.VodEntity
import com.diamondplus.player.data.local.WatchProgressEntity
import com.diamondplus.player.data.remote.SeriesEpisodeItem
import com.diamondplus.player.data.remote.SeriesRichDetail
import com.diamondplus.player.data.remote.VodRichDetail
import com.diamondplus.player.ui.player.formatDurationMs
import com.diamondplus.player.ui.components.DiamondTopNavBar
import com.diamondplus.player.ui.components.DiamondTopNavTab
import com.diamondplus.player.ui.theme.DeviceLayoutClass
import com.diamondplus.player.ui.theme.DiamondProColors
import com.diamondplus.player.ui.theme.DiamondProLogo
import com.diamondplus.player.ui.theme.DiamondSearchBar
import com.diamondplus.player.ui.theme.ImmersiveDialogBars
import com.diamondplus.player.ui.theme.LocalAppLanguage
import com.diamondplus.player.ui.theme.LocalAppearancePrefs
import com.diamondplus.player.ui.theme.diamondFocusable
import com.diamondplus.player.ui.theme.rememberDeviceLayoutClass
import com.diamondplus.player.ui.theme.rememberIsShortHeightPhone
import com.diamondplus.player.ui.theme.tr
import com.diamondplus.player.ui.theme.trLang
import com.diamondplus.player.ui.theme.tvFocusableClickable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

data class EpisodePlaybackItem(
    val itemId: String,
    val title: String,
    val subtitle: String,
    val streamUrl: String,
    val posterUrl: String,
    val seriesId: String
)

/**
 * Persistent UI state hoisted above route transitions so navigating into a Movie/Series detail
 * screen, launching Fullscreen playback, or switching tabs NEVER resets the user's category
 * scroll offset, poster grid scroll position, open detail item, or selected season.
 */
@Stable
class VodCatalogSessionState {
    val categoryListState = LazyListState()
    val compactCategoryListState = LazyListState()
    val posterGridState = LazyGridState()
    var selectedItemForDetail by mutableStateOf<VodEntity?>(null)
    var sortModeName by mutableStateOf("DEFAULT")
    val selectedSeasonBySeriesId = mutableStateMapOf<String, String>()
}

private enum class VodSortMode(val label: String) {
    DEFAULT("Default"),
    CONTINUE_WATCHING("Continue Watching"),
    RATING("★ Rating"),
    AZ("A–Z")
}

// ============================================================================
// MOVIES & SERIES PRO CATALOG (Matches Screenshots 8 & 9 + Full Detail Screen)
// ============================================================================
@Composable
fun VodCatalogProScreen(
    title: String, // "Movies" or "Series"
    categories: List<CategoryEntity>,
    items: List<VodEntity>,
    categoryCountsMap: Map<String, Int> = emptyMap(),
    totalCatalogCount: Int = items.size,
    selectedCategoryId: String = "ALL",
    searchQuery: String = "",
    onSelectCategory: ((String) -> Unit)? = null,
    onSearchChange: ((String) -> Unit)? = null,
    hiddenCategories: Set<String>,
    favoriteVodIds: Set<String>,
    watchProgressMs: Map<String, Long>,
    watchProgressMap: Map<String, WatchProgressEntity> = emptyMap(),
    continueWatchingItems: List<VodEntity> = emptyList(),
    downloads: List<OfflineDownloadItem>,
    onBack: () -> Unit,
    onSwitchToLiveTv: () -> Unit,
    onSwitchToOtherVod: () -> Unit,
    onOpenDownloads: () -> Unit,
    onReload: () -> Unit,
    onOpenPlaylists: () -> Unit,
    onToggleFavoriteVod: (String) -> Unit,
    onToggleHideCategory: (String) -> Unit,
    onResetHiddenCategories: () -> Unit,
    onLoadVodDetail: suspend (VodEntity) -> VodRichDetail,
    onLoadSeriesDetail: suspend (VodEntity) -> SeriesRichDetail,
    onStartDownload: (id: String, title: String, subtitle: String, mediaType: String, posterUrl: String, streamUrl: String) -> Boolean,
    onSetEpisodeQueue: (queue: List<EpisodePlaybackItem>, currentIndex: Int) -> Unit = { _, _ -> },
    onPlayStream: (title: String, subtitle: String, streamUrl: String, itemId: String, resumeMs: Long, seriesId: String?, posterUrl: String) -> Unit,
    universalLiveResults: List<ChannelEntity> = emptyList(),
    universalMovieResults: List<VodEntity> = emptyList(),
    universalSeriesResults: List<VodEntity> = emptyList(),
    favoriteChannelIds: Set<String> = emptySet(),
    onSelectSearchChannel: (ChannelEntity) -> Unit = {},
    onSelectSearchOtherVod: (VodEntity) -> Unit = {},
    onOpenSports: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenAccountInfo: () -> Unit = {},
    onOpenMultiScreen: () -> Unit = {},
    onOpenRecordings: () -> Unit = {},
    onOpenUpgrade: () -> Unit = {},
    remainingDaysStatusLabel: String = "",
    isLifetime: Boolean = false,
    recordingsCount: Int = 0,
    sessionState: VodCatalogSessionState = remember { VodCatalogSessionState() }
) {
    val isSeriesScreen = title.equals("Series", ignoreCase = true)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layoutClass = rememberDeviceLayoutClass()
    val isCompact = layoutClass == DeviceLayoutClass.COMPACT_PORTRAIT
    val isShortHeight = rememberIsShortHeightPhone()
    var localSearch by remember { mutableStateOf("") }
    val search = if (onSearchChange != null) searchQuery else localSearch
    val updateSearch: (String) -> Unit = { q ->
        if (onSearchChange != null) onSearchChange(q) else localSearch = q
    }

    BackHandler {
        if (search.isNotBlank()) {
            updateSearch("")
        } else {
            onBack()
        }
    }

    val sortMode = remember(sessionState.sortModeName) {
        VodSortMode.entries.find { it.name == sessionState.sortModeName } ?: VodSortMode.DEFAULT
    }
    val updateSortMode: (VodSortMode) -> Unit = { mode ->
        sessionState.sortModeName = mode.name
    }
    var isEditMode by remember { mutableStateOf(false) }
    var localSelectedCatId by remember(categories) {
        mutableStateOf(
            categories.firstOrNull { it.id !in hiddenCategories }?.id ?: "ALL"
        )
    }
    val selectedCatId = if (onSelectCategory != null) selectedCategoryId else localSelectedCatId
    val updateSelectedCat: (String) -> Unit = { catId ->
        if (sortMode == VodSortMode.CONTINUE_WATCHING) {
            updateSortMode(VodSortMode.DEFAULT)
        }
        val changed = catId != selectedCatId
        if (onSelectCategory != null) onSelectCategory(catId) else localSelectedCatId = catId
        if (changed) {
            scope.launch { sessionState.posterGridState.scrollToItem(0) }
        }
    }

    // Map each Series ID to its most recently updated episode progress (for poster progress bar & Continue Watching)
    val latestSeriesProgressMap = remember(watchProgressMap) {
        watchProgressMap.values
            .filter { !it.seriesId.isNullOrBlank() && (it.positionMs > 15_000L || it.isCompleted) }
            .groupBy { it.seriesId!! }
            .mapValues { (_, list) ->
                list.filter { !it.isCompleted && it.positionMs > 15_000L }
                    .maxByOrNull { it.lastUpdated }
                    ?: list.maxByOrNull { it.lastUpdated }!!
            }
    }

    // Use SQL-grouped category counts when provided, falling back to O(N) pass over current slice
    val categoryCounts = remember(items, categoryCountsMap) {
        if (categoryCountsMap.isNotEmpty()) {
            categoryCountsMap
        } else {
            val map = HashMap<String, Int>(256)
            items.forEach { item ->
                map[item.categoryId] = (map[item.categoryId] ?: 0) + 1
            }
            map
        }
    }

    val categorySortOrder = LocalAppearancePrefs.current.categorySortOrder
    val visibleCategories = remember(categories, hiddenCategories, categoryCounts, categorySortOrder) {
        val base = categories.filter { cat ->
            cat.id != "ALL" &&
                cat.id != "VOD_ALL" &&
                cat.id != "SER_ALL" &&
                cat.id != "FAV" &&
                cat.id != "VOD_FAV" &&
                cat.id != "SER_FAV" &&
                cat.id !in hiddenCategories &&
                (categoryCounts.isEmpty() || (categoryCounts[cat.id] ?: 0) > 0)
        }
        when (categorySortOrder) {
            "az" -> base.sortedBy { it.name.lowercase() }
            "za" -> base.sortedByDescending { it.name.lowercase() }
            "most_items" -> base.sortedByDescending { categoryCounts[it.id] ?: 0 }
            else -> base
        }
    }

    // Ensure selectedCatId stays valid once categories are loaded (never reset during transient empty remount frame)
    LaunchedEffect(visibleCategories) {
        if (visibleCategories.isNotEmpty() &&
            selectedCatId != "FAVORITES" &&
            selectedCatId != "ALL" &&
            visibleCategories.none { it.id == selectedCatId }
        ) {
            updateSelectedCat("ALL")
        }
    }

    val resolvedContinueWatching = remember(
        continueWatchingItems,
        items,
        isSeriesScreen,
        watchProgressMap,
        watchProgressMs,
        latestSeriesProgressMap
    ) {
        if (continueWatchingItems.isNotEmpty()) {
            continueWatchingItems
        } else if (isSeriesScreen) {
            items.filter { it.id in latestSeriesProgressMap }
                .sortedByDescending { latestSeriesProgressMap[it.id]?.lastUpdated ?: 0L }
        } else {
            items.filter { item ->
                val prog = watchProgressMap[item.id]
                val pos = prog?.positionMs ?: (watchProgressMs[item.id] ?: 0L)
                prog?.isCompleted != true && pos > 15_000L
            }.sortedByDescending { watchProgressMap[it.id]?.lastUpdated ?: 0L }
        }
    }

    val filtered = remember(
        items,
        resolvedContinueWatching,
        selectedCatId,
        search,
        sortMode,
        favoriteVodIds,
        onSelectCategory
    ) {
        if (sortMode == VodSortMode.CONTINUE_WATCHING) {
            if (search.isNotBlank()) {
                resolvedContinueWatching.filter { it.title.contains(search, ignoreCase = true) }
            } else {
                resolvedContinueWatching
            }
        } else {
            val base = if (onSelectCategory != null) {
                // Already filtered at SQL Room layer for the selected category and search query
                when {
                    selectedCatId == "FAVORITES" -> items.filter { it.id in favoriteVodIds || it.isFavorite }
                    else -> items
                }
            } else {
                when {
                    search.isNotBlank() -> items.filter { it.title.contains(search, ignoreCase = true) }
                    selectedCatId == "FAVORITES" -> items.filter { it.id in favoriteVodIds }
                    selectedCatId == "ALL" -> items
                    else -> items.filter { it.categoryId == selectedCatId }
                }
            }
            when (sortMode) {
                VodSortMode.DEFAULT -> base
                VodSortMode.CONTINUE_WATCHING -> resolvedContinueWatching
                VodSortMode.RATING -> base.sortedByDescending { it.rating.toDoubleOrNull() ?: 0.0 }
                VodSortMode.AZ -> base.sortedBy { it.title.lowercase() }
            }
        }
    }

    val curLang = LocalAppLanguage.current
    val displaySectionTitle = if (isSeriesScreen) tr("Series", "Séries") else tr("Movies", "Films")
    val selectedCatLabel = remember(selectedCatId, visibleCategories, search, filtered.size, sortMode, curLang, displaySectionTitle) {
        when {
            sortMode == VodSortMode.CONTINUE_WATCHING && search.isNotBlank() ->
                "${trLang(curLang, "Continue Watching", "Continuer à regarder")} · \"$search\" (${filtered.size})"
            sortMode == VodSortMode.CONTINUE_WATCHING ->
                "${trLang(curLang, "Continue Watching", "Continuer à regarder")} (${filtered.size})"
            search.isNotBlank() -> "${trLang(curLang, "Results for", "Résultats pour")} \"$search\" (${filtered.size})"
            selectedCatId == "FAVORITES" -> trLang(curLang, "Favorites", "Favoris")
            selectedCatId == "ALL" -> "${trLang(curLang, "All", "Tout")} $displaySectionTitle"
            else -> visibleCategories.find { it.id == selectedCatId }?.name ?: displaySectionTitle
        }
    }

    // Full-Screen Whalefall-Style Detail Overlay when an item is clicked!
    val detailTarget = sessionState.selectedItemForDetail
    if (detailTarget != null) {
        VodFullDetailScreen(
            vod = detailTarget,
            isSeries = isSeriesScreen || detailTarget.mediaType.equals("series", true),
            isFavorite = detailTarget.id in favoriteVodIds,
            watchProgressMs = watchProgressMs,
            watchProgressMap = watchProgressMap,
            downloads = downloads,
            onBack = { sessionState.selectedItemForDetail = null },
            onToggleFavorite = { onToggleFavoriteVod(detailTarget.id) },
            onOpenDownloads = onOpenDownloads,
            onLoadVodDetail = { onLoadVodDetail(detailTarget) },
            onLoadSeriesDetail = { onLoadSeriesDetail(detailTarget) },
            onStartDownload = onStartDownload,
            onSetEpisodeQueue = onSetEpisodeQueue,
            onPlayStream = onPlayStream,
            initialSelectedSeason = sessionState.selectedSeasonBySeriesId[detailTarget.id],
            onSelectedSeasonChange = { s -> sessionState.selectedSeasonBySeriesId[detailTarget.id] = s }
        )
        return
    }

    // Category Visibility Editor Overlay (Edit button)
    if (isEditMode) {
        CategoryVisibilityEditorScreen(
            headerTitle = "$title Categories",
            categories = categories,
            hiddenCategories = hiddenCategories,
            onToggleHideCategory = onToggleHideCategory,
            onResetAll = onResetHiddenCategories,
            onBack = { isEditMode = false }
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DiamondProColors.BgMidnight)
    ) {
        // Unified Top Navigation Bar matching DIAMONDPlus Pro Tablet/TV design
        DiamondTopNavBar(
            activeTab = if (isSeriesScreen) DiamondTopNavTab.SERIES else DiamondTopNavTab.MOVIES,
            onSelectHome = {
                updateSearch("")
                onBack()
            },
            onSelectLiveTv = {
                updateSearch("")
                onSwitchToLiveTv()
            },
            onSelectMovies = {
                if (isSeriesScreen) {
                    updateSearch("")
                    onSwitchToOtherVod()
                }
            },
            onSelectSeries = {
                if (!isSeriesScreen) {
                    updateSearch("")
                    onSwitchToOtherVod()
                }
            },
            onSelectSports = {
                updateSearch("")
                onOpenSports()
            },
            onOpenSearch = onOpenSearch,
            onOpenPlaylists = onOpenPlaylists,
            onOpenSettings = onOpenSettings,
            onOpenAccountInfo = onOpenAccountInfo,
            onOpenMultiScreen = onOpenMultiScreen,
            onOpenRecordings = onOpenRecordings,
            onOpenDownloads = onOpenDownloads,
            onReload = onReload,
            onOpenUpgrade = onOpenUpgrade,
            statusLabel = remainingDaysStatusLabel,
            isLifetime = isLifetime,
            downloadsCount = downloads.size,
            recordingsCount = recordingsCount
        )

        if (isCompact) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DiamondProColors.BgDeepPanel)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DiamondSearchBar(
                    query = search,
                    onQueryChange = updateSearch,
                    placeholder = tr("Search Live TV, Movies & Series...", "Rechercher Live TV, Films & Séries..."),
                    modifier = Modifier.weight(1f),
                    height = 44.dp
                )
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(DiamondProColors.SurfaceCard)
                        .border(1.dp, DiamondProColors.BorderSubtle, CircleShape)
                        .tvFocusableClickable(CircleShape) { isEditMode = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = tr("Edit", "Éditer"), tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }

        if (search.isNotBlank()) {
            UniversalSearchResultsPanel(
                query = search.trim(),
                liveResults = universalLiveResults,
                movieResults = if (!isSeriesScreen) universalMovieResults.ifEmpty { filtered } else universalMovieResults,
                seriesResults = if (isSeriesScreen) universalSeriesResults.ifEmpty { filtered } else universalSeriesResults,
                favoriteChannelIds = favoriteChannelIds,
                favoriteVodIds = favoriteVodIds,
                onClearSearch = { updateSearch("") },
                onSelectLiveChannel = { ch ->
                    updateSearch("")
                    onSelectSearchChannel(ch)
                },
                onSelectMovie = { movie ->
                    updateSearch("")
                    if (!isSeriesScreen) {
                        sessionState.selectedItemForDetail = movie
                    } else {
                        onSelectSearchOtherVod(movie)
                    }
                },
                onSelectSeries = { series ->
                    updateSearch("")
                    if (isSeriesScreen) {
                        sessionState.selectedItemForDetail = series
                    } else {
                        onSelectSearchOtherVod(series)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        } else {
            if (isCompact) {
                // Compact portrait category chips above poster grid
                LazyRow(
                    state = sessionState.compactCategoryListState,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        val isFav = selectedCatId == "FAVORITES"
                        Row(
                            modifier = Modifier
                                .height(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isFav) DiamondProColors.GoldTint else DiamondProColors.SurfaceCard)
                                .border(1.dp, if (isFav) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle, RoundedCornerShape(12.dp))
                                .clickable { updateSelectedCat("FAVORITES") }
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Favorite, contentDescription = null, tint = Color(0xFFFB7185), modifier = Modifier.size(15.dp))
                            Text(tr("Favorites", "Favoris"), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    item {
                        Box(
                            modifier = Modifier
                                .height(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selectedCatId == "ALL") DiamondProColors.GoldTint else DiamondProColors.SurfaceCard)
                                .border(1.dp, if (selectedCatId == "ALL") DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle, RoundedCornerShape(12.dp))
                                .clickable { updateSelectedCat("ALL") }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${tr("All", "Tout")} ($totalCatalogCount)", color = if (selectedCatId == "ALL") DiamondProColors.GoldPrimary else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    items(visibleCategories, key = { it.id }) { cat ->
                        val active = cat.id == selectedCatId
                        Box(
                            modifier = Modifier
                                .height(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) DiamondProColors.GoldTint else DiamondProColors.SurfaceCard)
                                .border(1.dp, if (active) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle, RoundedCornerShape(12.dp))
                                .clickable { updateSelectedCat(cat.id) }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(cat.name, color = if (active) DiamondProColors.GoldPrimary else Color.White, fontSize = 13.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            // Main Split: Left Categories Sidebar (on Tablet/TV/Landscape Phone) + Clean Poster Wall
            Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                if (!isCompact) {
                    // Left Categories Rail (wider & cleaner on landscape phones so category names never cut off)
                    Column(
                        modifier = Modifier
                            .weight(if (isShortHeight) 0.28f else 0.22f)
                            .fillMaxHeight()
                            .background(DiamondProColors.BgDeepSlate.copy(alpha = 0.6f))
                            .padding(
                                horizontal = if (isShortHeight) 7.dp else 14.dp,
                                vertical = if (isShortHeight) 8.dp else 14.dp
                            ),
                        verticalArrangement = Arrangement.spacedBy(if (isShortHeight) 6.dp else 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(if (isShortHeight) 5.dp else 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DiamondSearchBar(
                                query = search,
                                onQueryChange = updateSearch,
                                placeholder = tr("Search...", "Rechercher..."),
                                modifier = Modifier.weight(1f),
                                height = if (isShortHeight) 36.dp else 44.dp
                            )
                            Box(
                                modifier = Modifier
                                    .size(if (isShortHeight) 36.dp else 44.dp)
                                    .clip(CircleShape)
                                    .background(DiamondProColors.SurfaceCard)
                                    .border(1.dp, DiamondProColors.BorderLight.copy(alpha = 0.6f), CircleShape)
                                    .tvFocusableClickable(CircleShape) { isEditMode = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = tr("Edit Categories", "Gérer les catégories"),
                                    tint = Color.White,
                                    modifier = Modifier.size(if (isShortHeight) 16.dp else 20.dp)
                                )
                            }
                        }

                        // Categories List with accent left bar & count badges (preserves scroll position on Back)
                        val favCount = favoriteVodIds.size
                        LazyColumn(
                            state = sessionState.categoryListState,
                            verticalArrangement = Arrangement.spacedBy(if (isShortHeight) 2.dp else 4.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            item(key = "ALL_CAT") {
                                val isAll = selectedCatId == "ALL" && sortMode != VodSortMode.CONTINUE_WATCHING
                                VodSidebarCategoryRow(
                                    label = "${tr("All", "Tout")} $displaySectionTitle",
                                    count = totalCatalogCount,
                                    selected = isAll,
                                    compactPhoneLandscape = isShortHeight,
                                    onClick = { updateSelectedCat("ALL") }
                                )
                            }

                            item(key = "FAV_CAT") {
                                val isFav = selectedCatId == "FAVORITES" && sortMode != VodSortMode.CONTINUE_WATCHING
                                VodSidebarCategoryRow(
                                    label = tr("Favorites", "Favoris"),
                                    count = favCount,
                                    selected = isFav,
                                    leadingIcon = Icons.Rounded.Favorite,
                                    leadingIconTint = Color(0xFFFB7185),
                                    compactPhoneLandscape = isShortHeight,
                                    onClick = { updateSelectedCat("FAVORITES") }
                                )
                            }

                            if (resolvedContinueWatching.isNotEmpty()) {
                                item(key = "CONTINUE_CAT") {
                                    val isCont = sortMode == VodSortMode.CONTINUE_WATCHING
                                    VodSidebarCategoryRow(
                                        label = tr("Continue Watching", "Continuer"),
                                        count = resolvedContinueWatching.size,
                                        selected = isCont,
                                        leadingIcon = Icons.Rounded.History,
                                        leadingIconTint = DiamondProColors.GoldPrimary,
                                        compactPhoneLandscape = isShortHeight,
                                        onClick = { updateSortMode(VodSortMode.CONTINUE_WATCHING) }
                                    )
                                }
                            }

                            item(key = "CAT_DIVIDER") {
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = if (isShortHeight) 4.dp else 6.dp),
                                    color = DiamondProColors.BorderSubtle.copy(alpha = 0.55f)
                                )
                            }

                            items(visibleCategories, key = { it.id }) { cat ->
                                val selected = cat.id == selectedCatId && sortMode != VodSortMode.CONTINUE_WATCHING
                                val count = categoryCounts[cat.id] ?: 0
                                VodSidebarCategoryRow(
                                    label = cat.name,
                                    count = count,
                                    selected = selected,
                                    compactPhoneLandscape = isShortHeight,
                                    onClick = { updateSelectedCat(cat.id) }
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(DiamondProColors.BorderSubtle.copy(alpha = 0.65f)))
                }

                // Right Poster Wall Area
                Column(
                    modifier = Modifier
                        .weight(
                            when {
                                isCompact -> 1f
                                isShortHeight -> 0.72f
                                else -> 0.78f
                            }
                        )
                        .fillMaxHeight()
                        .background(DiamondProColors.BgMidnight)
                ) {
                    // Subheader: Bold Category Title + Count on left, Sort controls on right
                    val continueCount = resolvedContinueWatching.size
                    val sortPillsRow: @Composable () -> Unit = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            VodSortMode.entries.forEach { mode ->
                                val active = sortMode == mode
                                val pillText = if (mode == VodSortMode.CONTINUE_WATCHING && continueCount > 0) {
                                    "${mode.label} ($continueCount)"
                                } else {
                                    mode.label
                                }
                                Row(
                                    modifier = Modifier
                                        .height(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (active) DiamondProColors.GoldPrimary.copy(alpha = 0.16f) else DiamondProColors.SurfaceCard)
                                        .border(
                                            width = if (active) 1.5.dp else 1.dp,
                                            color = if (active) DiamondProColors.GoldPrimary else DiamondProColors.BorderLight.copy(alpha = 0.55f),
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .tvFocusableClickable(RoundedCornerShape(10.dp)) { updateSortMode(mode) }
                                        .padding(horizontal = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (mode == VodSortMode.DEFAULT) {
                                        Icon(
                                            imageVector = Icons.Rounded.Sort,
                                            contentDescription = null,
                                            tint = if (active) DiamondProColors.GoldPrimary else DiamondProColors.TextSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Text(
                                        text = pillText,
                                        color = if (active) DiamondProColors.GoldPrimary else Color.White.copy(alpha = 0.88f),
                                        fontSize = 13.sp,
                                        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    if (isCompact) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = selectedCatLabel,
                                    color = Color.White,
                                    fontSize = 20.sp,
                                    lineHeight = 24.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Text(
                                    text = "${filtered.size} ${tr("titles", "titres")}",
                                    color = DiamondProColors.TextMuted,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            sortPillsRow()
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = if (isShortHeight) 14.dp else 24.dp,
                                    vertical = if (isShortHeight) 10.dp else 16.dp
                                ),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f).padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = selectedCatLabel,
                                    color = Color.White,
                                    fontSize = if (isShortHeight) 18.sp else 25.sp,
                                    lineHeight = if (isShortHeight) 22.sp else 30.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${filtered.size} ${tr("titles", "titres")}",
                                    color = DiamondProColors.TextSecondary,
                                    fontSize = if (isShortHeight) 12.sp else 13.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            sortPillsRow()
                        }
                    }

                    if (filtered.isEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = if (sortMode == VodSortMode.CONTINUE_WATCHING) Icons.Rounded.History else Icons.Rounded.Movie,
                                contentDescription = null,
                                tint = DiamondProColors.TextMuted,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = if (sortMode == VodSortMode.CONTINUE_WATCHING) {
                                    tr("No $title in Continue Watching yet", "Aucun contenu en cours")
                                } else {
                                    tr("No $title available", "Aucun contenu disponible")
                                },
                                color = DiamondProColors.TextSecondary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(14.dp))
                            if (sortMode == VodSortMode.CONTINUE_WATCHING) {
                                OutlinedButton(
                                    onClick = { updateSortMode(VodSortMode.DEFAULT) },
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Transparent),
                                    border = BorderStroke(1.25.dp, DiamondProColors.GoldPrimary),
                                    modifier = Modifier.diamondFocusable(RoundedCornerShape(24.dp))
                                ) {
                                    Text(tr("Browse All $title", "Tout parcourir"), color = DiamondProColors.GoldPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                            } else {
                                Button(
                                    onClick = onOpenPlaylists,
                                    colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary),
                                    modifier = Modifier.diamondFocusable(RoundedCornerShape(24.dp))
                                ) {
                                    Text(tr("Manage Playlists", "Gérer mes playlists"), color = Color(0xFF0A0D14), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                            }
                        }
                    } else {
                        val gridCols = when (layoutClass) {
                            DeviceLayoutClass.TV_EXPANDED -> 5
                            DeviceLayoutClass.TABLET_MEDIUM -> 4
                            DeviceLayoutClass.COMPACT_PORTRAIT -> 3
                        }
                        val postersOnly = LocalAppearancePrefs.current.postersOnly

                        LazyVerticalGrid(
                            state = sessionState.posterGridState,
                            columns = GridCells.Fixed(gridCols),
                            contentPadding = PaddingValues(
                                horizontal = if (isCompact) 12.dp else 24.dp,
                                vertical = 8.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 10.dp else 16.dp),
                            verticalArrangement = Arrangement.spacedBy(if (isCompact) 14.dp else 20.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filtered, key = { it.id }) { item ->
                                val isFav = item.id in favoriteVodIds
                                val isSavedOffline = downloads.any {
                                    it.id == item.id && it.status == DownloadStatus.COMPLETED
                                }
                                val progress = if (isSeriesScreen) {
                                    latestSeriesProgressMap[item.id] ?: watchProgressMap[item.id]
                                } else {
                                    watchProgressMap[item.id]
                                }
                                val isWatched = !isSeriesScreen && progress?.isCompleted == true
                                val watchedPosMs = progress?.positionMs ?: (watchProgressMs[item.id] ?: 0L)
                                val watchedDurMs = progress?.durationMs ?: 0L
                                val showPartialBar = !isWatched && watchedPosMs > 15_000L
                                val progressFraction = if (watchedDurMs > 0L) {
                                    (watchedPosMs.toFloat() / watchedDurMs.toFloat()).coerceIn(0.05f, 1f)
                                } else 0.25f

                                var isPosterFocused by remember { mutableStateOf(false) }
                                val cardShape = RoundedCornerShape(14.dp)
                                val posterShape = RoundedCornerShape(12.dp)
                                val posterRequest = remember(item.posterUrl) {
                                    ImageRequest.Builder(context)
                                        .data(item.posterUrl)
                                        .size(300, 450)
                                        .allowRgb565(true)
                                        .crossfade(false)
                                        .build()
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(cardShape)
                                        .onFocusChanged { isPosterFocused = it.isFocused || it.hasFocus }
                                        .tvFocusableClickable(
                                            shape = cardShape,
                                            focusedScale = 1.03f,
                                            focusedBorderWidth = 2.5.dp,
                                            focusedBorderColor = DiamondProColors.GoldPrimary,
                                            focusedOverlayColor = Color.Transparent,
                                            onClick = { sessionState.selectedItemForDetail = item }
                                        ),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(0.67f)
                                            .clip(posterShape)
                                            .background(DiamondProColors.SurfaceCard)
                                            .border(
                                                width = if (isPosterFocused) 2.5.dp else 1.dp,
                                                color = if (isPosterFocused) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle.copy(alpha = 0.7f),
                                                shape = posterShape
                                            )
                                    ) {
                                        AsyncImage(
                                            model = posterRequest,
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )

                                        // Subtle fallback icon when no poster image exists
                                        if (item.posterUrl.isBlank()) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(DiamondProColors.SurfaceElevated),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = if (isSeriesScreen) Icons.Rounded.Tv else Icons.Rounded.Movie,
                                                    contentDescription = null,
                                                    tint = DiamondProColors.TextMuted.copy(alpha = 0.55f),
                                                    modifier = Modifier.size(34.dp)
                                                )
                                            }
                                        }

                                        // Bottom thin progress bar (only when partially watched)
                                        if (showPartialBar) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomCenter)
                                                    .fillMaxWidth()
                                                    .height(4.dp)
                                                    .background(Color.Black.copy(alpha = 0.65f))
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxHeight()
                                                        .fillMaxWidth(progressFraction)
                                                        .background(DiamondProColors.GoldPrimary)
                                                )
                                            }
                                        }

                                        // Clean minimal status dots top-right (only when Watched / Downloaded / Favorite)
                                        if (isWatched || isFav || isSavedOffline) {
                                            Row(
                                                modifier = Modifier.align(Alignment.TopEnd).padding(7.dp),
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                if (isWatched) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(22.dp)
                                                            .clip(CircleShape)
                                                            .background(DiamondProColors.Emerald)
                                                            .border(1.dp, Color.White, CircleShape),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(Icons.Rounded.Check, contentDescription = "Watched", tint = Color(0xFF070B14), modifier = Modifier.size(13.dp))
                                                    }
                                                }
                                                if (isSavedOffline) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(22.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(0xDD0A1F18)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(Icons.Rounded.DownloadDone, contentDescription = null, tint = DiamondProColors.Emerald, modifier = Modifier.size(13.dp))
                                                    }
                                                }
                                                if (isFav) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(22.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(0xDD240A12)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(Icons.Rounded.Favorite, contentDescription = null, tint = Color(0xFFFB7185), modifier = Modifier.size(13.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Clean Title & Metadata BELOW the poster (matching tablet reference screenshots)
                                    if (!postersOnly) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 2.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = item.title,
                                                color = if (isPosterFocused) DiamondProColors.GoldPrimary else Color.White,
                                                fontSize = if (isCompact) 13.sp else 14.5.sp,
                                                lineHeight = if (isCompact) 17.sp else 18.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val hasYear = item.releaseYear.isNotBlank() && item.releaseYear != "0"
                                            val hasRating = item.rating.isNotBlank() && item.rating != "0" && item.rating != "0.0"
                                            if (hasYear || hasRating) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    if (hasYear) {
                                                        Text(
                                                            text = item.releaseYear.take(4),
                                                            color = DiamondProColors.TextMuted,
                                                            fontSize = 12.5.sp,
                                                            fontWeight = FontWeight.Medium
                                                        )
                                                    }
                                                    if (hasYear && hasRating) {
                                                        Text("•", color = DiamondProColors.TextMuted, fontSize = 12.sp)
                                                    }
                                                    if (hasRating) {
                                                        Text(
                                                            text = "★ ${item.rating.take(4)}",
                                                            color = DiamondProColors.GoldPrimary,
                                                            fontSize = 12.5.sp,
                                                            fontWeight = FontWeight.Bold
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
            }
        }
    }
}

@Composable
private fun VodSidebarCategoryRow(
    label: String,
    count: Int,
    selected: Boolean,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    leadingIconTint: Color = DiamondProColors.GoldPrimary,
    compactPhoneLandscape: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (compactPhoneLandscape) 9.dp else 12.dp))
            .background(
                if (selected) DiamondProColors.GoldPrimary.copy(alpha = 0.14f)
                else Color.Transparent
            )
            .border(
                width = 1.dp,
                color = if (selected) DiamondProColors.GoldPrimary.copy(alpha = 0.45f) else Color.Transparent,
                shape = RoundedCornerShape(if (compactPhoneLandscape) 9.dp else 12.dp)
            )
            .tvFocusableClickable(RoundedCornerShape(if (compactPhoneLandscape) 9.dp else 12.dp), focusedScale = 1.02f, onClick = onClick)
            .padding(
                vertical = if (compactPhoneLandscape) 7.dp else 11.dp,
                horizontal = if (compactPhoneLandscape) 7.dp else 10.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compactPhoneLandscape) 6.dp else 10.dp)
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .width(if (compactPhoneLandscape) 3.dp else 3.5.dp)
                    .height(if (compactPhoneLandscape) 16.dp else 20.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(DiamondProColors.GoldPrimary)
            )
        }
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = leadingIconTint,
                modifier = Modifier.size(if (compactPhoneLandscape) 15.dp else 17.dp)
            )
        }
        Text(
            text = label,
            color = if (selected) DiamondProColors.GoldPrimary else Color.White.copy(alpha = 0.85f),
            fontSize = if (compactPhoneLandscape) 12.5.sp else 14.5.sp,
            lineHeight = if (compactPhoneLandscape) 15.5.sp else 19.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (count > 0) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (selected) DiamondProColors.GoldPrimary.copy(alpha = 0.22f)
                        else DiamondProColors.SurfaceCard
                    )
                    .padding(
                        horizontal = if (compactPhoneLandscape) 6.dp else 8.dp,
                        vertical = if (compactPhoneLandscape) 2.dp else 3.dp
                    )
            ) {
                Text(
                    text = count.toString(),
                    color = if (selected) DiamondProColors.GoldPrimary else DiamondProColors.TextMuted,
                    fontSize = if (compactPhoneLandscape) 10.5.sp else 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

// ============================================================================
// FULL-SCREEN CINEMATIC MOVIE & SERIES DETAIL SCREEN (Matches Screenshot 3!)
// ============================================================================
private data class PendingPlayRequest(
    val title: String,
    val subtitle: String,
    val streamUrl: String,
    val itemId: String,
    val seriesId: String?,
    val posterUrl: String,
    val savedPositionMs: Long,
    val savedDurationMs: Long
)

@Composable
fun VodFullDetailScreen(
    vod: VodEntity,
    isSeries: Boolean,
    isFavorite: Boolean,
    watchProgressMs: Map<String, Long>,
    watchProgressMap: Map<String, WatchProgressEntity> = emptyMap(),
    downloads: List<OfflineDownloadItem>,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenDownloads: () -> Unit,
    onLoadVodDetail: suspend () -> VodRichDetail,
    onLoadSeriesDetail: suspend () -> SeriesRichDetail,
    onStartDownload: (id: String, title: String, subtitle: String, mediaType: String, posterUrl: String, streamUrl: String) -> Boolean,
    onSetEpisodeQueue: (queue: List<EpisodePlaybackItem>, currentIndex: Int) -> Unit = { _, _ -> },
    onPlayStream: (title: String, subtitle: String, streamUrl: String, itemId: String, resumeMs: Long, seriesId: String?, posterUrl: String) -> Unit,
    initialSelectedSeason: String? = null,
    onSelectedSeasonChange: (String) -> Unit = {}
) {
    var pendingResumeRequest by remember { mutableStateOf<PendingPlayRequest?>(null) }

    BackHandler {
        if (pendingResumeRequest != null) {
            pendingResumeRequest = null
        } else {
            onBack()
        }
    }
    val context = LocalContext.current
    val isCompact = rememberDeviceLayoutClass() == DeviceLayoutClass.COMPACT_PORTRAIT
    val isShortHeight = rememberIsShortHeightPhone()
    var loading by remember(vod.id) { mutableStateOf(true) }
    var vodDetail by remember(vod.id) { mutableStateOf<VodRichDetail?>(null) }
    var seriesDetail by remember(vod.id) { mutableStateOf<SeriesRichDetail?>(null) }
    var expandSynopsis by remember(vod.id) { mutableStateOf(false) }
    var synopsisHasOverflow by remember(vod.id) { mutableStateOf(false) }
    var selectedSeason by remember(vod.id) {
        mutableStateOf(initialSelectedSeason?.takeIf { it.isNotBlank() } ?: "1")
    }
    var visibleEpisodesCap by remember(vod.id, selectedSeason) { mutableIntStateOf(40) }

    LaunchedEffect(vod.id) {
        loading = true
        if (isSeries) {
            val res = runCatching { onLoadSeriesDetail() }.getOrElse { SeriesRichDetail(title = vod.title) }
            seriesDetail = res
            val seasons = res.episodes.map { it.seasonNumber }.distinct().sortedBy { it.toIntOrNull() ?: 999 }
            val resolvedSeason = initialSelectedSeason?.takeIf { it in seasons } ?: seasons.firstOrNull()
            if (resolvedSeason != null) {
                selectedSeason = resolvedSeason
                onSelectedSeasonChange(resolvedSeason)
            }
        } else {
            vodDetail = runCatching { onLoadVodDetail() }.getOrElse { VodRichDetail(title = vod.title, streamUrl = vod.streamUrl) }
        }
        loading = false
    }

    val title = seriesDetail?.title ?: vodDetail?.title ?: vod.title
    val synopsis = seriesDetail?.synopsis ?: vodDetail?.synopsis ?: vod.synopsis
    val posterUrl = seriesDetail?.posterUrl ?: vodDetail?.posterUrl ?: vod.posterUrl
    val backdropUrl = (seriesDetail?.backdropUrl ?: vodDetail?.backdropUrl ?: vod.backdropUrl).ifBlank { posterUrl }
    val rating = seriesDetail?.rating ?: vodDetail?.rating ?: vod.rating
    val year = seriesDetail?.releaseYear ?: vodDetail?.releaseYear ?: vod.releaseYear
    val duration = vodDetail?.duration ?: vod.duration
    val genre = seriesDetail?.genre ?: vodDetail?.genre ?: vod.genre
    val director = seriesDetail?.director ?: vodDetail?.director ?: vod.director
    val cast = seriesDetail?.cast ?: vodDetail?.cast ?: vod.cast
    val country = vodDetail?.country.orEmpty()
    val qualityInfo = vodDetail?.qualityInfo.orEmpty()
    val trailerId = seriesDetail?.trailerYoutubeId?.ifBlank { vod.trailerUrl }
        ?: vodDetail?.trailerYoutubeId?.ifBlank { vod.trailerUrl }
        ?: vod.trailerUrl
    val movieStreamUrl = vodDetail?.streamUrl ?: vod.streamUrl

    val currentDownload = downloads.find { it.id == vod.id }
    val movieProgress = watchProgressMap[vod.id]
    val movieIsWatched = movieProgress?.isCompleted == true
    val savedResumeMs = movieProgress?.positionMs ?: (watchProgressMs[vod.id] ?: 0L)

    // Helper: shows Resume/Start Over dialog whenever saved progress > 15s and not completed
    fun requestPlayWithResumeCheck(
        playTitle: String,
        playSubtitle: String,
        playUrl: String,
        itemId: String,
        seriesId: String?,
        itemPosterUrl: String
    ) {
        val progress = watchProgressMap[itemId]
        val posMs = progress?.positionMs ?: (watchProgressMs[itemId] ?: 0L)
        val durMs = progress?.durationMs ?: 0L
        val completed = progress?.isCompleted == true
        if (posMs > 15_000L && !completed) {
            pendingResumeRequest = PendingPlayRequest(
                title = playTitle,
                subtitle = playSubtitle,
                streamUrl = playUrl,
                itemId = itemId,
                seriesId = seriesId,
                posterUrl = itemPosterUrl,
                savedPositionMs = posMs,
                savedDurationMs = durMs
            )
        } else {
            onPlayStream(playTitle, playSubtitle, playUrl, itemId, 0L, seriesId, itemPosterUrl)
        }
    }

    // Smart Series Episode Resolver:
    // 1. Most recently watched unfinished episode ("Continue S1 E4")
    // 2. Next unwatched episode right after the last completed episode ("Play Next · S1 E5")
    // 3. Fallback to first episode ("Play S1 E1")
    val sortedAllEpisodes = remember(seriesDetail) {
        seriesDetail?.episodes.orEmpty().sortedWith(
            compareBy<SeriesEpisodeItem>(
                { it.seasonNumber.toIntOrNull() ?: 999 },
                { it.episodeNum.toIntOrNull() ?: 999 }
            )
        )
    }

    fun syncEpisodeQueueForItem(selectedItemId: String) {
        if (!isSeries || sortedAllEpisodes.isEmpty()) {
            onSetEpisodeQueue(emptyList(), -1)
            return
        }
        val queue = sortedAllEpisodes.map { ep ->
            val epId = "ep_${ep.id}"
            val offlineUri = downloads.find {
                it.id == epId && it.status == DownloadStatus.COMPLETED
            }?.let { File(it.localFilePath).toURI().toString() }
            EpisodePlaybackItem(
                itemId = epId,
                title = "$title · S${ep.seasonNumber}E${ep.episodeNum}",
                subtitle = ep.title,
                streamUrl = offlineUri ?: ep.streamUrl,
                posterUrl = ep.thumbnailUrl.ifBlank { posterUrl },
                seriesId = vod.id
            )
        }
        val currentIdx = queue.indexOfFirst { it.itemId == selectedItemId }
        onSetEpisodeQueue(queue, currentIdx)
    }

    val smartSeriesAction = remember(sortedAllEpisodes, watchProgressMap, watchProgressMs) {
        if (sortedAllEpisodes.isEmpty()) {
            null
        } else {
            // 1. Most recently updated unfinished episode (> 15s)
            val inProgressEp = sortedAllEpisodes
                .mapNotNull { ep ->
                    val epId = "ep_${ep.id}"
                    val prog = watchProgressMap[epId]
                    val pos = prog?.positionMs ?: (watchProgressMs[epId] ?: 0L)
                    val completed = prog?.isCompleted == true
                    if (!completed && pos > 15_000L) ep to (prog?.lastUpdated ?: 1L) else null
                }
                .maxByOrNull { it.second }
                ?.first

            if (inProgressEp != null) {
                inProgressEp to "Continue S${inProgressEp.seasonNumber} E${inProgressEp.episodeNum}"
            } else {
                // 2. Next unwatched episode after the last completed episode
                val lastCompletedIdx = sortedAllEpisodes.indexOfLast { ep ->
                    watchProgressMap["ep_${ep.id}"]?.isCompleted == true
                }
                if (lastCompletedIdx >= 0) {
                    val nextUnwatched = sortedAllEpisodes
                        .drop(lastCompletedIdx + 1)
                        .firstOrNull { ep -> watchProgressMap["ep_${ep.id}"]?.isCompleted != true }
                        ?: sortedAllEpisodes.firstOrNull { ep -> watchProgressMap["ep_${ep.id}"]?.isCompleted != true }
                    if (nextUnwatched != null) {
                        nextUnwatched to "Play Next · S${nextUnwatched.seasonNumber} E${nextUnwatched.episodeNum}"
                    } else {
                        val firstEp = sortedAllEpisodes.first()
                        firstEp to "Rewatch S${firstEp.seasonNumber} E${firstEp.episodeNum}"
                    }
                } else {
                    val firstEp = sortedAllEpisodes.first()
                    firstEp to "Play S${firstEp.seasonNumber} E${firstEp.episodeNum}"
                }
            }
        }
    }

    val detailLang = LocalAppLanguage.current
    val triggerPrimaryPlay: () -> Unit = {
        if (isSeries) {
            val targetEp = smartSeriesAction?.first ?: sortedAllEpisodes.firstOrNull()
            if (targetEp != null) {
                val epDownloadId = "ep_${targetEp.id}"
                val offlineUri = downloads.find {
                    it.id == epDownloadId && it.status == DownloadStatus.COMPLETED
                }?.let { File(it.localFilePath).toURI().toString() }
                syncEpisodeQueueForItem(epDownloadId)
                requestPlayWithResumeCheck(
                    playTitle = "$title · S${targetEp.seasonNumber}E${targetEp.episodeNum}",
                    playSubtitle = targetEp.title,
                    playUrl = offlineUri ?: targetEp.streamUrl,
                    itemId = epDownloadId,
                    seriesId = vod.id,
                    itemPosterUrl = targetEp.thumbnailUrl.ifBlank { posterUrl }
                )
            } else {
                Toast.makeText(
                    context,
                    trLang(detailLang, "Loading episodes...", "Chargement des épisodes..."),
                    Toast.LENGTH_SHORT
                ).show()
            }
        } else {
            val offlineUri = currentDownload?.takeIf { it.status == DownloadStatus.COMPLETED }
                ?.let { File(it.localFilePath).toURI().toString() }
            requestPlayWithResumeCheck(
                playTitle = title,
                playSubtitle = genre.ifBlank { trLang(detailLang, "Movie", "Film VOD") },
                playUrl = offlineUri ?: movieStreamUrl,
                itemId = vod.id,
                seriesId = null,
                itemPosterUrl = posterUrl
            )
        }
    }

    val triggerPrimaryDownload: () -> Unit = {
        if (currentDownload?.status == DownloadStatus.COMPLETED) {
            onOpenDownloads()
        } else if (isSeries) {
            val firstEp = seriesDetail?.episodes?.firstOrNull()
            if (firstEp != null) {
                val started = onStartDownload(
                    "ep_${firstEp.id}",
                    "$title - S${firstEp.seasonNumber}E${firstEp.episodeNum}",
                    firstEp.title,
                    "series",
                    posterUrl,
                    firstEp.streamUrl
                )
                Toast.makeText(
                    context,
                    if (started) trLang(detailLang, "Download started (see Downloads)", "Téléchargement lancé (voir Downloads)")
                    else trLang(detailLang, "Already downloading or saved", "Déjà en cours ou téléchargé"),
                    Toast.LENGTH_SHORT
                ).show()
            }
        } else {
            val started = onStartDownload(
                vod.id,
                title,
                genre.ifBlank { "Movie" },
                "movie",
                posterUrl,
                movieStreamUrl
            )
            Toast.makeText(
                context,
                if (started) "${trLang(detailLang, "Download started", "Téléchargement lancé")}: $title"
                else trLang(detailLang, "Already downloading or saved", "Déjà téléchargé ou en cours"),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val launchTrailer: () -> Unit = {
        val ytUrl = if (trailerId.isNotBlank()) {
            if (trailerId.startsWith("http")) trailerId else "https://www.youtube.com/watch?v=$trailerId"
        } else {
            "https://www.youtube.com/results?search_query=${Uri.encode("$title official trailer")}"
        }
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(ytUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF05070E))
    ) {
        // Full-Bleed Cinematic Backdrop Artwork
        AsyncImage(
            model = backdropUrl,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Rich Cinematic Scrim Overlay
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0.0f to Color(0xF504060C),
                            0.45f to Color(0xCC04060C),
                            0.78f to Color(0x6604060C),
                            1.0f to Color(0xB304060C)
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color(0x7704060C),
                            0.55f to Color(0x3304060C),
                            1.0f to Color(0xFA04060C)
                        )
                    )
                )
        )

        val metadataBlock: @Composable (Modifier) -> Unit = { modifier ->
            Column(
                modifier = modifier,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = if (isCompact) 24.sp else 34.sp,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = if (isCompact) 30.sp else 40.sp
                )

                // Scrollable Metadata Chips Row
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (rating.isNotBlank() && rating != "0") {
                        item {
                            DetailMetaPill(
                                text = "★ ${rating.take(4)}",
                                bg = DiamondProColors.GoldTint,
                                fg = DiamondProColors.GoldPrimary
                            )
                        }
                    }
                    if (year.isNotBlank()) {
                        item { DetailMetaPill(text = year) }
                    }
                    if (duration.isNotBlank()) {
                        item { DetailMetaPill(text = "⏱ $duration") }
                    }
                    if (genre.isNotBlank()) {
                        item { DetailMetaPill(text = genre.split(",").firstOrNull()?.trim().orEmpty()) }
                    }
                    if (qualityInfo.isNotBlank()) {
                        item {
                            DetailMetaPill(
                                text = qualityInfo,
                                bg = DiamondProColors.GoldPrimary.copy(alpha = 0.16f),
                                fg = DiamondProColors.GoldPrimary
                            )
                        }
                    }
                }

                // Prominent Action Buttons Row (Solid Accent Play + Trailer + Favorite + Download)
                val primaryPlayLabel = if (!isSeries) {
                    when {
                        !movieIsWatched && savedResumeMs > 15_000L -> "${tr("Resume", "Reprendre")} (${formatDurationMs(savedResumeMs)})"
                        movieIsWatched -> tr("Watch Again", "Revoir")
                        else -> tr("Play", "Lire")
                    }
                } else {
                    smartSeriesAction?.second ?: tr("Play", "Lire")
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!isSeries && movieIsWatched) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(DiamondProColors.EmeraldTint)
                                .border(1.dp, DiamondProColors.Emerald, RoundedCornerShape(99.dp))
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = DiamondProColors.Emerald, modifier = Modifier.size(15.dp))
                            Text(tr("Watched", "Vu"), color = DiamondProColors.Emerald, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    } else if (!isSeries && savedResumeMs > 15_000L) {
                        val durMs = movieProgress?.durationMs ?: 0L
                        val stoppedLabel = if (durMs > 0L) {
                            "${tr("Stopped at", "Arrêté à")} ${formatDurationMs(savedResumeMs)} / ${formatDurationMs(durMs)}"
                        } else {
                            "${tr("Stopped at", "Arrêté à")} ${formatDurationMs(savedResumeMs)}"
                        }
                        Text(
                            text = stoppedLabel,
                            color = DiamondProColors.GoldPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    } else if (isSeries) {
                        val watchedCount = sortedAllEpisodes.count { watchProgressMap["ep_${it.id}"]?.isCompleted == true }
                        if (watchedCount > 0) {
                            Text(
                                text = "$watchedCount / ${sortedAllEpisodes.size} ${tr("episodes watched", "épisodes vus")}",
                                color = DiamondProColors.Emerald,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        // Solid Gold Primary Play CTA
                        Button(
                            onClick = triggerPrimaryPlay,
                            colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .diamondFocusable(RoundedCornerShape(12.dp), focusedBorderColor = Color.White)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xFF0A0D14), modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = primaryPlayLabel,
                                color = Color(0xFF0A0D14),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                maxLines = 1
                            )
                        }

                        // Trailer Button
                        OutlinedButton(
                            onClick = launchTrailer,
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xCC161B26)),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .diamondFocusable(RoundedCornerShape(12.dp))
                        ) {
                            Icon(Icons.Rounded.SmartDisplay, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(7.dp))
                            Text(tr("Trailer", "Bande-annonce"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }

                        // Favorite Button
                        OutlinedButton(
                            onClick = onToggleFavorite,
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (isFavorite) Color(0x44FB7185) else Color(0xCC161B26)
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (isFavorite) Color(0xFFFB7185) else Color.White.copy(alpha = 0.22f)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .diamondFocusable(RoundedCornerShape(12.dp))
                        ) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = null,
                                tint = if (isFavorite) Color(0xFFFB7185) else Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = if (isFavorite) tr("Saved", "Favori") else tr("Favorite", "Favori"),
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // Download Button
                        OutlinedButton(
                            onClick = triggerPrimaryDownload,
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = when (currentDownload?.status) {
                                    DownloadStatus.COMPLETED -> DiamondProColors.EmeraldTint
                                    DownloadStatus.DOWNLOADING -> DiamondProColors.GoldTint
                                    else -> Color(0xCC161B26)
                                }
                            ),
                            border = BorderStroke(
                                1.dp,
                                when (currentDownload?.status) {
                                    DownloadStatus.COMPLETED -> DiamondProColors.Emerald
                                    DownloadStatus.DOWNLOADING -> DiamondProColors.GoldPrimary
                                    else -> Color.White.copy(alpha = 0.22f)
                                }
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .diamondFocusable(RoundedCornerShape(12.dp))
                        ) {
                            Icon(
                                imageVector = if (currentDownload?.status == DownloadStatus.COMPLETED) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                                contentDescription = null,
                                tint = if (currentDownload?.status == DownloadStatus.COMPLETED) DiamondProColors.Emerald else Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = when (currentDownload?.status) {
                                    DownloadStatus.COMPLETED -> tr("Offline", "Hors-ligne")
                                    DownloadStatus.DOWNLOADING -> "${currentDownload?.progressPercent ?: 0}%"
                                    else -> tr("Download", "Télécharger")
                                },
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (loading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            color = DiamondProColors.GoldPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(tr("Loading full details...", "Chargement des informations complètes..."), color = DiamondProColors.TextSecondary, fontSize = 13.5.sp)
                    }
                }

                if (synopsis.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = synopsis,
                            color = Color(0xFFE2E8F0),
                            fontSize = 15.sp,
                            lineHeight = 23.sp,
                            maxLines = if (expandSynopsis) Int.MAX_VALUE else 4,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { result ->
                                if (!expandSynopsis) {
                                    synopsisHasOverflow = result.hasVisualOverflow
                                }
                            }
                        )
                        if (synopsisHasOverflow || expandSynopsis || synopsis.length > 140) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { expandSynopsis = !expandSynopsis }
                                    .padding(vertical = 2.dp, horizontal = 2.dp)
                            ) {
                                Text(
                                    text = if (expandSynopsis) tr("Show less", "Voir moins") else tr("Show more", "Voir plus"),
                                    color = DiamondProColors.GoldPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Icon(
                                    imageVector = if (expandSynopsis) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = DiamondProColors.GoldPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (director.isNotBlank()) DetailKeyValueLine(tr("Director", "Réalisateur"), director)
                    if (cast.isNotBlank()) DetailKeyValueLine(tr("Cast", "Casting"), cast)
                    if (genre.contains(",")) DetailKeyValueLine(tr("Genres", "Genres"), genre)
                    if (country.isNotBlank()) DetailKeyValueLine(tr("Country", "Pays"), country)
                }
            }
        }

        val posterColumn: @Composable (Boolean) -> Unit = { compactMode ->
            Box(
                modifier = if (compactMode) Modifier.fillMaxWidth() else Modifier.width(if (isShortHeight) 150.dp else 205.dp),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = posterUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(if (compactMode) 160.dp else if (isShortHeight) 146.dp else 200.dp)
                        .aspectRatio(2f / 3f)
                        .shadow(20.dp, RoundedCornerShape(16.dp))
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
                        .background(DiamondProColors.SurfaceCard)
                )
            }
        }

        val seriesEpisodesSection: @Composable () -> Unit = {
            if (isSeries) {
                val allEpisodes = seriesDetail?.episodes.orEmpty()
                val seasons = remember(allEpisodes) {
                    allEpisodes.map { it.seasonNumber }.distinct().sortedBy { it.toIntOrNull() ?: 999 }
                }
                val seasonEpisodes = remember(allEpisodes, selectedSeason) {
                    allEpisodes.filter { it.seasonNumber == selectedSeason }
                        .sortedBy { it.episodeNum.toIntOrNull() ?: 999 }
                }

                if (seasons.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(seasons) { s ->
                                val active = s == selectedSeason
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (active) DiamondProColors.GoldPrimary else Color(0xCC111827))
                                        .border(
                                            width = if (active) 0.dp else 1.dp,
                                            color = if (active) Color.Transparent else DiamondProColors.BorderLight.copy(alpha = 0.5f),
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .tvFocusableClickable(
                                            shape = RoundedCornerShape(12.dp),
                                            focusedBorderColor = DiamondProColors.GoldPrimary,
                                            onClick = {
                                                selectedSeason = s
                                                onSelectedSeasonChange(s)
                                            }
                                        )
                                        .padding(horizontal = 20.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = "${tr("Season", "Saison")} $s",
                                        color = if (active) Color(0xFF0A0D14) else Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }

                        val displayedEpisodes = remember(seasonEpisodes, visibleEpisodesCap) {
                            seasonEpisodes.take(visibleEpisodesCap)
                        }

                        displayedEpisodes.forEach { ep ->
                            val epDownloadId = "ep_${ep.id}"
                            val epDownload = downloads.find { it.id == epDownloadId }
                            val epProgress = watchProgressMap[epDownloadId]
                            val epFallbackResume = watchProgressMs[epDownloadId] ?: 0L
                            EpisodeCardRow(
                                seriesTitle = title,
                                episode = ep,
                                posterFallback = posterUrl,
                                downloadState = epDownload,
                                watchProgress = epProgress,
                                fallbackResumeMs = epFallbackResume,
                                isCompact = isCompact,
                                onPlay = {
                                    val offlineUri = epDownload?.takeIf { it.status == DownloadStatus.COMPLETED }
                                        ?.let { File(it.localFilePath).toURI().toString() }
                                    syncEpisodeQueueForItem(epDownloadId)
                                    requestPlayWithResumeCheck(
                                        playTitle = "$title · S${ep.seasonNumber}E${ep.episodeNum}",
                                        playSubtitle = ep.title,
                                        playUrl = offlineUri ?: ep.streamUrl,
                                        itemId = epDownloadId,
                                        seriesId = vod.id,
                                        itemPosterUrl = ep.thumbnailUrl.ifBlank { posterUrl }
                                    )
                                },
                                onDownload = {
                                    if (epDownload?.status == DownloadStatus.COMPLETED) {
                                        onOpenDownloads()
                                    } else {
                                        val started = onStartDownload(
                                            epDownloadId,
                                            "$title - S${ep.seasonNumber}E${ep.episodeNum}",
                                            ep.title,
                                            "series",
                                            ep.thumbnailUrl.ifBlank { posterUrl },
                                            ep.streamUrl
                                        )
                                        Toast.makeText(
                                            context,
                                            if (started) "${trLang(detailLang, "Download started", "Téléchargement démarré")} S${ep.seasonNumber}E${ep.episodeNum}"
                                            else trLang(detailLang, "Already downloading or saved", "Déjà en cours ou téléchargé"),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            )
                        }

                        if (seasonEpisodes.size > visibleEpisodesCap) {
                            Button(
                                onClick = { visibleEpisodesCap += 50 },
                                colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.SurfaceCard),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().diamondFocusable(RoundedCornerShape(12.dp))
                            ) {
                                Text(
                                    text = tr(
                                        "Show more episodes (${seasonEpisodes.size - visibleEpisodesCap} remaining)",
                                        "Afficher plus d'épisodes (${seasonEpisodes.size - visibleEpisodesCap} restants)"
                                    ),
                                    color = DiamondProColors.GoldPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                } else if (!loading) {
                    Text(
                        text = tr("No episodes found on server for this series.", "Aucun épisode trouvé sur le serveur pour cette série."),
                        color = DiamondProColors.TextSecondary,
                        fontSize = 14.sp
                    )
                }
            }
        }

        // Clean full-bleed scrollable detail canvas with top-left circular Back button
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isCompact) 14.dp else 28.dp, vertical = if (isShortHeight) 10.dp else 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0xCC111827))
                        .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                        .tvFocusableClickable(shape = CircleShape, focusedScale = 1.08f, onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = tr("Back", "Retour"), tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Text(
                    text = tr("Back", "Retour"),
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(onClick = onBack)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        horizontal = if (isCompact) 16.dp else 36.dp,
                        vertical = if (isShortHeight) 8.dp else 12.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                if (isCompact) {
                    posterColumn(true)
                    metadataBlock(Modifier.fillMaxWidth())
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(32.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        posterColumn(false)
                        metadataBlock(Modifier.weight(1f))
                    }
                }
                seriesEpisodesSection()
                Spacer(Modifier.height(24.dp))
            }
        }
        // Resume or Start Over Dialog (Dark Cyan UI + TV/Fire TV auto-focus)
        val resumeReq = pendingResumeRequest
        if (resumeReq != null) {
            ResumeOrStartOverDialog(
                title = resumeReq.title,
                positionMs = resumeReq.savedPositionMs,
                durationMs = resumeReq.savedDurationMs,
                onResume = {
                    pendingResumeRequest = null
                    onPlayStream(
                        resumeReq.title,
                        resumeReq.subtitle,
                        resumeReq.streamUrl,
                        resumeReq.itemId,
                        resumeReq.savedPositionMs,
                        resumeReq.seriesId,
                        resumeReq.posterUrl
                    )
                },
                onStartOver = {
                    pendingResumeRequest = null
                    onPlayStream(
                        resumeReq.title,
                        resumeReq.subtitle,
                        resumeReq.streamUrl,
                        resumeReq.itemId,
                        0L,
                        resumeReq.seriesId,
                        resumeReq.posterUrl
                    )
                },
                onDismiss = { pendingResumeRequest = null }
            )
        }
    }
}

@Composable
private fun ResumeOrStartOverDialog(
    title: String,
    positionMs: Long,
    durationMs: Long,
    onResume: () -> Unit,
    onStartOver: () -> Unit,
    onDismiss: () -> Unit
) {
    val resumeFocusRequester = remember { FocusRequester() }
    val startOverFocusRequester = remember { FocusRequester() }

    var resumeFocused by remember { mutableStateOf(false) }
    var startOverFocused by remember { mutableStateOf(false) }

    val resumeScale by animateFloatAsState(if (resumeFocused) 1.05f else 1f, label = "resumeScale")
    val startOverScale by animateFloatAsState(if (startOverFocused) 1.05f else 1f, label = "startOverScale")

    val stoppedTimestamp = formatDurationMs(positionMs)
    val subtitleText = if (durationMs > 0L) {
        "Stopped at $stoppedTimestamp / ${formatDurationMs(durationMs)}"
    } else {
        "Stopped at $stoppedTimestamp"
    }
    val progressFraction = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0.05f, 1f)
    } else 0.25f

    LaunchedEffect(Unit) {
        delay(70L)
        runCatching { resumeFocusRequester.requestFocus() }
    }

    Dialog(onDismissRequest = onDismiss) {
        ImmersiveDialogBars()
        BackHandler { onDismiss() }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xF50F172A))
                .border(1.5.dp, DiamondProColors.NeonCyan.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "RESUME PLAYBACK",
                    color = DiamondProColors.NeonCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.4.sp
                )
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitleText,
                    color = DiamondProColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Visual Progress Preview Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(Color.White.copy(alpha = 0.16f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progressFraction)
                        .background(DiamondProColors.NeonCyan)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Button 1 (Primary, Cyan): Resume from HH:MM:SS
                val primaryShape = RoundedCornerShape(12.dp)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .scale(resumeScale)
                        .then(
                            if (resumeFocused) {
                                Modifier.shadow(14.dp, primaryShape, ambientColor = DiamondProColors.NeonCyan, spotColor = DiamondProColors.NeonCyan)
                            } else Modifier
                        )
                        .clip(primaryShape)
                        .background(Color(0xFF070B14))
                        .border(
                            width = if (resumeFocused) 2.5.dp else 1.25.dp,
                            color = DiamondProColors.NeonCyan,
                            shape = primaryShape
                        )
                        .focusRequester(resumeFocusRequester)
                        .focusProperties { right = startOverFocusRequester }
                        .onFocusChanged { resumeFocused = it.isFocused }
                        .onPreviewKeyEvent { event ->
                            val code = event.nativeKeyEvent.keyCode
                            val isSelect = code == KeyEvent.KEYCODE_DPAD_CENTER ||
                                code == KeyEvent.KEYCODE_ENTER ||
                                code == KeyEvent.KEYCODE_NUMPAD_ENTER
                            when {
                                isSelect && event.type == KeyEventType.KeyDown -> {
                                    onResume()
                                    true
                                }
                                isSelect && event.type == KeyEventType.KeyUp -> true
                                else -> false
                            }
                        }
                        .clickable(onClick = onResume)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = DiamondProColors.NeonCyan, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Resume from $stoppedTimestamp",
                        color = DiamondProColors.NeonCyan,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Button 2 (Secondary, Outlined): Start from Beginning
                val secondaryShape = RoundedCornerShape(12.dp)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .scale(startOverScale)
                        .then(
                            if (startOverFocused) {
                                Modifier.shadow(12.dp, secondaryShape, ambientColor = DiamondProColors.NeonCyan, spotColor = DiamondProColors.NeonCyan)
                            } else Modifier
                        )
                        .clip(secondaryShape)
                        .background(Color(0xFF070B14))
                        .border(
                            width = if (startOverFocused) 2.5.dp else 1.2.dp,
                            color = if (startOverFocused) DiamondProColors.NeonCyan else DiamondProColors.BorderLight,
                            shape = secondaryShape
                        )
                        .focusRequester(startOverFocusRequester)
                        .focusProperties { left = resumeFocusRequester }
                        .onFocusChanged { startOverFocused = it.isFocused }
                        .onPreviewKeyEvent { event ->
                            val code = event.nativeKeyEvent.keyCode
                            val isSelect = code == KeyEvent.KEYCODE_DPAD_CENTER ||
                                code == KeyEvent.KEYCODE_ENTER ||
                                code == KeyEvent.KEYCODE_NUMPAD_ENTER
                            when {
                                isSelect && event.type == KeyEventType.KeyDown -> {
                                    onStartOver()
                                    true
                                }
                                isSelect && event.type == KeyEventType.KeyUp -> true
                                else -> false
                            }
                        }
                        .clickable(onClick = onStartOver)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Rounded.Replay,
                        contentDescription = null,
                        tint = if (startOverFocused) DiamondProColors.NeonCyan else Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Start from Beginning",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodeCardRow(
    seriesTitle: String,
    episode: SeriesEpisodeItem,
    posterFallback: String,
    downloadState: OfflineDownloadItem?,
    watchProgress: WatchProgressEntity? = null,
    fallbackResumeMs: Long = 0L,
    isCompact: Boolean = false,
    onPlay: () -> Unit,
    onDownload: () -> Unit
) {
    val isWatched = watchProgress?.isCompleted == true
    val savedPosMs = watchProgress?.positionMs ?: fallbackResumeMs
    val savedDurMs = watchProgress?.durationMs ?: 0L
    val isPartiallyWatched = !isWatched && savedPosMs > 15_000L
    val progressFraction = if (savedDurMs > 0L) {
        (savedPosMs.toFloat() / savedDurMs.toFloat()).coerceIn(0.05f, 1f)
    } else 0.25f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xCC0F172A))
            .border(
                1.dp,
                if (isWatched) DiamondProColors.Emerald.copy(alpha = 0.45f) else DiamondProColors.BorderSubtle,
                RoundedCornerShape(12.dp)
            )
            .tvFocusableClickable(
                shape = RoundedCornerShape(12.dp),
                focusedScale = 1.02f,
                onClick = onPlay
            )
            .padding(if (isCompact) 10.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (isCompact) 10.dp else 12.dp)
    ) {
        // Episode Thumbnail + Watched Badge OR Thin Cyan Progress Bar
        Box(
            modifier = Modifier
                .width(if (isCompact) 96.dp else 122.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(DiamondProColors.SurfaceElevated)
        ) {
            AsyncImage(
                model = episode.thumbnailUrl.ifBlank { posterFallback },
                contentDescription = episode.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            if (isWatched) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(DiamondProColors.Emerald)
                        .border(1.5.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Watched",
                        tint = Color(0xFF070B14),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            if (isPartiallyWatched) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.5.dp)
                        .background(Color.Black.copy(alpha = 0.65f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progressFraction)
                            .background(DiamondProColors.NeonCyan)
                    )
                }
            }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "E${episode.episodeNum} · ${episode.title}",
                    color = Color.White,
                    fontSize = if (isCompact) 12.5.sp else 13.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isWatched) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(DiamondProColors.EmeraldTint)
                            .border(1.dp, DiamondProColors.Emerald, RoundedCornerShape(99.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = DiamondProColors.Emerald, modifier = Modifier.size(11.dp))
                        Text("Watched", color = DiamondProColors.Emerald, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (episode.duration.isNotBlank()) {
                    Text(
                        text = episode.duration,
                        color = DiamondProColors.NeonCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (isPartiallyWatched) {
                    Text(
                        text = "Stopped at ${formatDurationMs(savedPosMs)}",
                        color = DiamondProColors.NeonCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (episode.plot.isNotBlank()) {
                Text(
                    text = episode.plot,
                    color = DiamondProColors.TextSecondary,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Text(
                    text = "$seriesTitle · ${tr("Season", "Saison")} ${episode.seasonNumber}",
                    color = DiamondProColors.TextMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        when (downloadState?.status) {
                            DownloadStatus.COMPLETED -> DiamondProColors.EmeraldTint
                            DownloadStatus.DOWNLOADING -> DiamondProColors.GoldTint
                            else -> DiamondProColors.SurfaceCard
                        }
                    )
                    .border(1.dp, DiamondProColors.BorderLight, CircleShape)
                    .tvFocusableClickable(CircleShape, onClick = onDownload),
                contentAlignment = Alignment.Center
            ) {
                when (downloadState?.status) {
                    DownloadStatus.COMPLETED -> Icon(Icons.Rounded.DownloadDone, contentDescription = "Saved", tint = DiamondProColors.Emerald, modifier = Modifier.size(16.dp))
                    DownloadStatus.DOWNLOADING -> Text("${downloadState?.progressPercent ?: 0}%", color = DiamondProColors.NeonCyan, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    else -> Icon(Icons.Rounded.Download, contentDescription = "Download", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }

            OutlinedButton(
                onClick = onPlay,
                colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Transparent),
                border = BorderStroke(1.25.dp, DiamondProColors.NeonCyan),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = if (isCompact) 9.dp else 12.dp, vertical = 6.dp),
                modifier = Modifier.diamondFocusable(RoundedCornerShape(10.dp), focusedBorderColor = DiamondProColors.NeonCyan)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = DiamondProColors.NeonCyan, modifier = Modifier.size(15.dp))
                if (!isCompact) {
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = when {
                            isPartiallyWatched -> "Resume"
                            isWatched -> "Rewatch"
                            else -> "Play"
                        },
                        color = DiamondProColors.NeonCyan,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailMetaPill(
    text: String,
    bg: Color = Color(0xCC161C2B),
    fg: Color = Color(0xFFE2E8F0)
) {
    if (text.isBlank()) return
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(text = text, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun DetailKeyValueLine(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$label :", color = DiamondProColors.GoldPrimary, fontSize = 13.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
        Text(value, color = DiamondProColors.TextSecondary, fontSize = 13.5.sp, lineHeight = 20.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun TopQuickNavPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    height: Dp = 38.dp
) {
    Row(
        modifier = Modifier
            .height(height)
            .clip(RoundedCornerShape(10.dp))
            .background(DiamondProColors.SurfaceCard)
            .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
            .tvFocusableClickable(RoundedCornerShape(10.dp), onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

// ============================================================================
// SHARED CATEGORY VISIBILITY MANAGER (Matches Screenshot 2!)
// ============================================================================
@Composable
fun CategoryVisibilityEditorScreen(
    headerTitle: String,
    categories: List<CategoryEntity>,
    hiddenCategories: Set<String>,
    showRecentlyWatching: Boolean? = null,
    showFavoritesPinned: Boolean? = null,
    onToggleShowRecent: ((Boolean) -> Unit)? = null,
    onToggleShowFavorites: ((Boolean) -> Unit)? = null,
    onToggleHideCategory: (String) -> Unit,
    onToggleHideGroupPrefix: ((String, List<String>) -> Unit)? = null,
    onResetAll: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val countryGroups = remember(categories) {
        val grouped = LinkedHashMap<String, MutableList<CategoryEntity>>()
        categories.forEach { cat ->
            val prefix = extractCountryPrefix(cat.name)
            grouped.getOrPut(prefix) { mutableListOf() }.add(cat)
        }
        grouped
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DiamondProColors.BgMidnight)
    ) {
        // Header matching Screenshot 2
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DiamondProColors.BgDeepPanel)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .tvFocusableClickable(shape = RoundedCornerShape(10.dp), onClick = onBack)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(22.dp))
                Text(headerTitle, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(DiamondProColors.SurfaceCard)
                    .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
                    .tvFocusableClickable(shape = RoundedCornerShape(10.dp), onClick = onResetAll)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = DiamondProColors.TextSecondary, modifier = Modifier.size(15.dp))
                Text("Reset", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        HorizontalDivider(color = DiamondProColors.BorderSubtle)

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (showRecentlyWatching != null && onToggleShowRecent != null && showFavoritesPinned != null && onToggleShowFavorites != null) {
                item {
                    Text("PINNED", color = DiamondProColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                }
                item {
                    CategoryToggleRow(
                        label = "Recently Watching",
                        checked = showRecentlyWatching,
                        badge = "PINNED",
                        onToggle = { onToggleShowRecent(!showRecentlyWatching) }
                    )
                }
                item {
                    CategoryToggleRow(
                        label = "Favorites",
                        checked = showFavoritesPinned,
                        badge = "PINNED",
                        onToggle = { onToggleShowFavorites(!showFavoritesPinned) }
                    )
                }
            }

            if (countryGroups.size > 1 && onToggleHideGroupPrefix != null) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("GROUPS", color = DiamondProColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                        Text("tap to show / hide", color = DiamondProColors.TextMuted, fontSize = 10.sp)
                    }
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(countryGroups.entries.toList(), key = { it.key }) { (prefix, cats) ->
                            val allHidden = cats.all { it.id in hiddenCategories }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(if (allHidden) DiamondProColors.SurfaceCard else DiamondProColors.GoldTint)
                                    .border(
                                        1.dp,
                                        if (allHidden) DiamondProColors.BorderSubtle else DiamondProColors.GoldBorder,
                                        RoundedCornerShape(99.dp)
                                    )
                                    .tvFocusableClickable(shape = RoundedCornerShape(99.dp)) {
                                        onToggleHideGroupPrefix(prefix, cats.map { it.id })
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (allHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = null,
                                    tint = if (allHidden) DiamondProColors.TextMuted else DiamondProColors.GoldPrimary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = prefix,
                                    color = if (allHidden) DiamondProColors.TextMuted else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = cats.size.toString(),
                                    color = DiamondProColors.TextSecondary,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "CATEGORIES (${categories.size})",
                    color = DiamondProColors.TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            items(categories, key = { it.id }) { cat ->
                val isVisible = cat.id !in hiddenCategories
                CategoryToggleRow(
                    label = cat.name,
                    checked = isVisible,
                    badge = null,
                    onToggle = { onToggleHideCategory(cat.id) }
                )
            }
        }
    }
}

@Composable
private fun CategoryToggleRow(
    label: String,
    checked: Boolean,
    badge: String?,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(DiamondProColors.SurfaceCard)
            .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(12.dp))
            .tvFocusableClickable(shape = RoundedCornerShape(12.dp), focusedScale = 1.01f, onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Rounded.DragIndicator, contentDescription = null, tint = DiamondProColors.TextMuted, modifier = Modifier.size(16.dp))
            Text(
                text = label,
                color = if (checked) Color.White else DiamondProColors.TextMuted,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (badge != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(DiamondProColors.BgMidnight)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(badge, color = DiamondProColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            Switch(
                checked = checked,
                onCheckedChange = { onToggle() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = DiamondProColors.GoldPrimary
                )
            )
        }
    }
}

fun extractCountryPrefix(categoryName: String): String {
    val clean = categoryName.trim()
    val match = Regex("""^([A-Za-z]{2,3})\s*[\|\-:\[\(]""").find(clean)
    if (match != null) return match.groupValues[1].uppercase()
    val spacePrefix = Regex("""^([A-Za-z]{2})\s+""").find(clean)
    if (spacePrefix != null) return spacePrefix.groupValues[1].uppercase()
    return "Other"
}
