package com.diamondplus.player.ui.livetv

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.diamondplus.player.data.local.CategoryEntity
import com.diamondplus.player.data.local.ChannelEntity
import com.diamondplus.player.data.local.LiveRecordingItem
import com.diamondplus.player.data.local.RecordingStatus
import com.diamondplus.player.data.local.VodEntity
import com.diamondplus.player.data.local.formatRecordingDuration
import com.diamondplus.player.data.remote.EpgNowNext
import com.diamondplus.player.data.remote.EpgProgramSlot
import com.diamondplus.player.ui.components.DiamondTopNavBar
import com.diamondplus.player.ui.components.DiamondTopNavTab
import com.diamondplus.player.ui.player.Media3InlineMiniPlayer
import com.diamondplus.player.ui.screens.CategoryVisibilityEditorScreen
import com.diamondplus.player.ui.screens.UniversalSearchResultsPanel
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

@Composable
fun LiveTvThreeColumnScreen(
    categories: List<CategoryEntity>,
    allChannels: List<ChannelEntity>,
    channelCountsMap: Map<String, Int> = emptyMap(),
    recentChannelsList: List<ChannelEntity> = emptyList(),
    hiddenCategories: Set<String>,
    favoriteChannelIds: Set<String>,
    recentChannelIds: List<String>,
    showRecentlyWatching: Boolean,
    showFavoritesPinned: Boolean,
    epgTimeOffsetHours: Int,
    selectedCategoryId: String,
    previewChannel: ChannelEntity?,
    searchQuery: String,
    okHttpClient: OkHttpClient,
    useSoftwareDecoder: Boolean,
    parentalEnabled: Boolean = false,
    parentalPin: String = "0000",
    unlockedCategoryIds: Set<String> = emptySet(),
    onUnlockCategory: (String) -> Unit = {},
    onLoadChannelEpg: suspend (ChannelEntity) -> EpgNowNext,
    onBack: () -> Unit,
    onSwitchToMovies: () -> Unit,
    onSwitchToSeries: () -> Unit,
    onOpenSports: () -> Unit = {},
    onOpenMultiScreen: () -> Unit = {},
    onReload: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onToggleFavoriteChannel: (String) -> Unit,
    onToggleHideCategory: (String) -> Unit,
    onToggleHideGroupPrefix: (String, List<String>) -> Unit,
    onToggleShowRecent: (Boolean) -> Unit,
    onToggleShowFavorites: (Boolean) -> Unit,
    onResetHiddenCategories: () -> Unit,
    onAdjustEpgOffset: (Int) -> Unit,
    onStartPreviewChannel: (ChannelEntity) -> Unit,
    onOpenFullscreen: (ChannelEntity) -> Unit,
    recordings: List<LiveRecordingItem> = emptyList(),
    onToggleRecordChannel: (ChannelEntity, String) -> Unit = { _, _ -> },
    onOpenRecordings: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onOpenPlaylists: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenAccountInfo: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    onOpenUpgrade: () -> Unit = {},
    remainingDaysStatusLabel: String = "",
    isLifetime: Boolean = false,
    downloadsCount: Int = 0,
    universalLiveResults: List<ChannelEntity> = emptyList(),
    universalMovieResults: List<VodEntity> = emptyList(),
    universalSeriesResults: List<VodEntity> = emptyList(),
    favoriteVodIds: Set<String> = emptySet(),
    onSelectSearchMovie: (VodEntity) -> Unit = {},
    onSelectSearchSeries: (VodEntity) -> Unit = {}
) {
    BackHandler {
        if (searchQuery.isNotBlank()) {
            onSearchChange("")
        } else {
            onBack()
        }
    }

    val layoutClass = rememberDeviceLayoutClass()
    val isCompact = layoutClass == DeviceLayoutClass.COMPACT_PORTRAIT
    val isShortHeight = rememberIsShortHeightPhone()

    val activeRecordings = remember(recordings) {
        recordings.filter { it.status == RecordingStatus.RECORDING }
    }
    val activeRecordingChannelIds = remember(activeRecordings) {
        activeRecordings.map { it.channelId }.toSet()
    }
    val activePreviewRecording = remember(activeRecordings, previewChannel?.id) {
        previewChannel?.let { ch -> activeRecordings.firstOrNull { it.channelId == ch.id } }
    }
    var recTickMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(activeRecordings.isNotEmpty()) {
        while (activeRecordings.isNotEmpty()) {
            recTickMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    var isEditCategories by remember { mutableStateOf(false) }
    var pendingPinCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }

    // Fetch live EPG (current + up to 10 upcoming) for currently previewed channel
    var previewEpg by remember(previewChannel?.id, epgTimeOffsetHours) { mutableStateOf<EpgNowNext?>(null) }
    var isLoadingPreviewEpg by remember(previewChannel?.id, epgTimeOffsetHours) {
        mutableStateOf(previewChannel != null)
    }
    LaunchedEffect(previewChannel?.id, epgTimeOffsetHours) {
        if (previewChannel != null) {
            isLoadingPreviewEpg = true
            previewEpg = runCatching { onLoadChannelEpg(previewChannel) }.getOrNull()
            isLoadingPreviewEpg = false
        } else {
            previewEpg = null
            isLoadingPreviewEpg = false
        }
    }

    if (isEditCategories) {
        CategoryVisibilityEditorScreen(
            headerTitle = "Live TV Categories",
            categories = categories.filter { it.id != "ALL" && it.id != "FAV" },
            hiddenCategories = hiddenCategories,
            showRecentlyWatching = showRecentlyWatching,
            showFavoritesPinned = showFavoritesPinned,
            onToggleShowRecent = onToggleShowRecent,
            onToggleShowFavorites = onToggleShowFavorites,
            onToggleHideCategory = onToggleHideCategory,
            onToggleHideGroupPrefix = onToggleHideGroupPrefix,
            onResetAll = onResetHiddenCategories,
            onBack = { isEditCategories = false }
        )
        return
    }

    // O(1) SQL-backed category count map so 50,000+ channels switch instantly
    val channelCountsByCat = remember(allChannels, channelCountsMap) {
        if (channelCountsMap.isNotEmpty()) {
            channelCountsMap
        } else {
            val map = HashMap<String, Int>(256)
            allChannels.forEach { ch ->
                map[ch.categoryId] = (map[ch.categoryId] ?: 0) + 1
            }
            map
        }
    }

    val livePrefs = LocalAppearancePrefs.current

    val visibleCategories = remember(
        categories,
        hiddenCategories,
        showFavoritesPinned,
        showRecentlyWatching,
        favoriteChannelIds,
        recentChannelIds,
        livePrefs.categorySortOrder,
        channelCountsByCat
    ) {
        val pinned = ArrayList<CategoryEntity>(3)
        if (showRecentlyWatching && recentChannelIds.isNotEmpty()) {
            pinned.add(CategoryEntity("RECENT", "⏱ Recently Watching", "live", false))
        }
        if (showFavoritesPinned) {
            pinned.add(CategoryEntity("FAV", "★ Favorites (${favoriteChannelIds.size})", "live", false))
        }
        val regular = categories.filter { cat ->
            cat.id != "FAV" && cat.id != "RECENT" && cat.id !in hiddenCategories
        }
        val allEntry = regular.firstOrNull { it.id == "ALL" }
        val sortable = regular.filterNot { it.id == "ALL" }
        val sortedRegular = when (livePrefs.categorySortOrder) {
            "az" -> sortable.sortedBy { it.name.lowercase() }
            "za" -> sortable.sortedByDescending { it.name.lowercase() }
            "most_items" -> sortable.sortedByDescending { channelCountsByCat[it.id] ?: 0 }
            else -> sortable
        }
        val result = ArrayList<CategoryEntity>(pinned.size + sortedRegular.size + 1)
        result.addAll(pinned)
        if (allEntry != null) result.add(allEntry)
        result.addAll(sortedRegular)
        result.distinctBy { it.id }
    }

    val rawFilteredChannels = remember(
        allChannels,
        recentChannelsList,
        selectedCategoryId,
        searchQuery,
        favoriteChannelIds,
        recentChannelIds
    ) {
        val q = searchQuery.trim()
        val base = when {
            q.isNotBlank() -> allChannels
            selectedCategoryId == "FAV" -> allChannels.filter { it.id in favoriteChannelIds || it.isFavorite }
            selectedCategoryId == "RECENT" -> {
                val distinctRecentIds = recentChannelIds.distinct()
                if (recentChannelsList.isNotEmpty()) {
                    val byId = recentChannelsList.associateBy { it.id }
                    distinctRecentIds.mapNotNull { byId[it] }
                } else {
                    val byId = allChannels.associateBy { it.id }
                    distinctRecentIds.mapNotNull { byId[it] }
                }
            }
            else -> allChannels
        }
        base.distinctBy { it.id }
    }

    val groupedResult = remember(rawFilteredChannels, livePrefs.groupChannelVersions) {
        if (!livePrefs.groupChannelVersions || rawFilteredChannels.size <= 1) {
            rawFilteredChannels to emptyMap<String, Int>()
        } else {
            val grouped = LinkedHashMap<String, MutableList<ChannelEntity>>()
            for (ch in rawFilteredChannels) {
                val baseKey = normalizeChannelVersionKey(ch.name)
                if (baseKey.length < 3) {
                    grouped[ch.id] = mutableListOf(ch)
                } else {
                    grouped.getOrPut(baseKey) { mutableListOf() }.add(ch)
                }
            }
            val reps = ArrayList<ChannelEntity>(grouped.size)
            val counts = HashMap<String, Int>(grouped.size)
            for ((_, versions) in grouped) {
                val best = versions.maxByOrNull { qualityPriorityScore(it.name) } ?: versions.first()
                reps.add(best)
                if (versions.size > 1) {
                    counts[best.id] = versions.size
                }
            }
            reps to counts
        }
    }
    val filteredChannels = groupedResult.first
    val versionCountByChannelId = groupedResult.second

    var lastClickedChannelId by remember { mutableStateOf<String?>(null) }
    var lastClickTimeMs by remember { mutableLongStateOf(0L) }

    fun handleCategoryTap(cat: CategoryEntity) {
        val isLocked = parentalEnabled && cat.isAdultLocked && cat.id !in unlockedCategoryIds
        if (isLocked) {
            pendingPinCategory = cat
            pinInput = ""
            pinError = false
        } else {
            onSelectCategory(cat.id)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DiamondProColors.BgMidnight)
    ) {
        // Header Bar (Responsive: aligns navigation pills & DiamondSearchBar cleanly without clipping)
        DiamondTopNavBar(
            activeTab = DiamondTopNavTab.LIVE_TV,
            onSelectHome = {
                onSearchChange("")
                onBack()
            },
            onSelectLiveTv = {},
            onSelectMovies = {
                onSearchChange("")
                onSwitchToMovies()
            },
            onSelectSeries = {
                onSearchChange("")
                onSwitchToSeries()
            },
            onSelectSports = {
                onSearchChange("")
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
            downloadsCount = downloadsCount,
            recordingsCount = recordings.size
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
                    query = searchQuery,
                    onQueryChange = onSearchChange,
                    placeholder = tr("Search...", "Rechercher..."),
                    height = 42.dp,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (searchQuery.isNotBlank()) {
            UniversalSearchResultsPanel(
                query = searchQuery.trim(),
                liveResults = universalLiveResults.ifEmpty { filteredChannels },
                movieResults = universalMovieResults,
                seriesResults = universalSeriesResults,
                favoriteChannelIds = favoriteChannelIds,
                favoriteVodIds = favoriteVodIds,
                onClearSearch = { onSearchChange("") },
                onSelectLiveChannel = { ch ->
                    onSearchChange("")
                    onOpenFullscreen(ch)
                },
                onSelectMovie = { movie ->
                    onSearchChange("")
                    onSelectSearchMovie(movie)
                },
                onSelectSeries = { series ->
                    onSearchChange("")
                    onSelectSearchSeries(series)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        } else if (isCompact) {
            // MOBILE PORTRAIT STACKED LAYOUT: Inline Player + EPG -> Category Strip -> Channels List
            Column(modifier = Modifier.fillMaxWidth().weight(1f)) {
                if (previewChannel != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(204.dp)
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        Media3InlineMiniPlayer(
                            streamUrl = previewChannel.streamUrl,
                            channelName = previewChannel.name,
                            okHttpClient = okHttpClient,
                            useSoftwareDecoder = useSoftwareDecoder,
                            onDoubleClickFullscreen = { onOpenFullscreen(previewChannel) },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    val compactProgramTitle = previewEpg?.currentTitle?.takeIf { it.isNotBlank() }
                        ?: previewChannel.currentProgramTitle
                    EpgCompactBar(
                        channel = previewChannel,
                        epg = previewEpg,
                        isFavorite = previewChannel.id in favoriteChannelIds || previewChannel.isFavorite,
                        isRecording = activePreviewRecording != null,
                        recordingDurationText = activePreviewRecording?.let {
                            formatRecordingDuration((recTickMs - it.startedAtMs).coerceAtLeast(it.durationMs))
                        }.orEmpty(),
                        epgOffsetHours = epgTimeOffsetHours,
                        onAdjustEpgOffset = onAdjustEpgOffset,
                        onToggleFavorite = { onToggleFavoriteChannel(previewChannel.id) },
                        onToggleRecord = { onToggleRecordChannel(previewChannel, compactProgramTitle) },
                        onWatchFullscreen = { onOpenFullscreen(previewChannel) }
                    )
                }

                // Horizontal Category Strip + Edit button
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        Row(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(DiamondProColors.SurfaceCard)
                                .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(10.dp))
                                .clickable { isEditCategories = true }
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(14.dp))
                            Text(tr("Edit", "Éditer"), color = DiamondProColors.GoldPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    items(visibleCategories, key = { it.id }) { cat ->
                        val active = cat.id == selectedCategoryId
                        Box(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) DiamondProColors.GoldTint else DiamondProColors.SurfaceCard)
                                .border(1.dp, if (active) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
                                .clickable { handleCategoryTap(cat) }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = cat.name,
                                color = if (active) DiamondProColors.GoldPrimary else Color.White,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Channels List
                ChannelsColumnList(
                    channels = filteredChannels,
                    previewChannel = previewChannel,
                    previewEpg = previewEpg,
                    favoriteChannelIds = favoriteChannelIds,
                    recordingChannelIds = activeRecordingChannelIds,
                    versionCountByChannelId = versionCountByChannelId,
                    showVersionCount = livePrefs.showVersionCount,
                    showQualityTags = livePrefs.channelQualityTags,
                    lastClickedChannelId = lastClickedChannelId,
                    lastClickTimeMs = lastClickTimeMs,
                    onClickStateUpdate = { id, ts ->
                        lastClickedChannelId = id
                        lastClickTimeMs = ts
                    },
                    onSelectChannelPlay = onStartPreviewChannel,
                    onToggleFavorite = onToggleFavoriteChannel,
                    onOpenFullscreen = onOpenFullscreen,
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp)
                )
            }
        } else {
            // TABLET & ANDROID TV / FIRE TV 3-COLUMN LAYOUT
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                // Column 1: SEARCH + CATEGORIES (Clean Reference Sidebar)
                Column(
                    modifier = Modifier
                        .weight(if (isShortHeight) 0.28f else 0.24f)
                        .fillMaxHeight()
                        .background(DiamondProColors.BgDeepSlate.copy(alpha = 0.55f))
                        .padding(
                            horizontal = if (isShortHeight) 7.dp else 12.dp,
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
                            query = searchQuery,
                            onQueryChange = onSearchChange,
                            placeholder = tr("Search", "Rechercher"),
                            height = if (isShortHeight) 36.dp else 44.dp,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .size(if (isShortHeight) 36.dp else 44.dp)
                                .clip(CircleShape)
                                .background(DiamondProColors.SurfaceCard)
                                .border(1.dp, DiamondProColors.BorderLight.copy(alpha = 0.5f), CircleShape)
                                .tvFocusableClickable(shape = CircleShape) { isEditCategories = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = tr("Edit categories", "Gérer les catégories"),
                                tint = DiamondProColors.TextSecondary,
                                modifier = Modifier.size(if (isShortHeight) 16.dp else 19.dp)
                            )
                        }
                    }

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(if (isShortHeight) 2.dp else 4.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(visibleCategories, key = { it.id }) { category ->
                            val isSelected = category.id == selectedCategoryId
                            val isLocked = parentalEnabled && category.isAdultLocked && category.id !in unlockedCategoryIds
                            val countLabel = when (category.id) {
                                "ALL" -> allChannels.size.toString()
                                "FAV" -> favoriteChannelIds.size.toString()
                                "RECENT" -> recentChannelIds.size.toString()
                                else -> (channelCountsByCat[category.id] ?: 0).toString()
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(if (isShortHeight) 9.dp else 12.dp))
                                    .background(
                                        if (isSelected) DiamondProColors.GoldPrimary.copy(alpha = 0.14f)
                                        else Color.Transparent
                                    )
                                    .tvFocusableClickable(shape = RoundedCornerShape(if (isShortHeight) 9.dp else 12.dp)) {
                                        handleCategoryTap(category)
                                    }
                                    .padding(
                                        horizontal = if (isShortHeight) 7.dp else 10.dp,
                                        vertical = if (isShortHeight) 7.dp else 11.dp
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(if (isShortHeight) 5.dp else 8.dp)
                            ) {
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .height(if (isShortHeight) 16.dp else 20.dp)
                                            .clip(RoundedCornerShape(99.dp))
                                            .background(DiamondProColors.GoldPrimary)
                                    )
                                }
                                Text(
                                    text = category.name,
                                    color = if (isSelected) DiamondProColors.GoldPrimary else Color.White.copy(alpha = 0.90f),
                                    fontSize = if (isShortHeight) 12.5.sp else 14.5.sp,
                                    lineHeight = if (isShortHeight) 15.5.sp else 19.sp,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isLocked) {
                                    Icon(
                                        Icons.Rounded.Lock,
                                        contentDescription = tr("Locked", "Verrouillé"),
                                        tint = DiamondProColors.Crimson,
                                        modifier = Modifier.size(if (isShortHeight) 14.dp else 16.dp)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(
                                                if (isSelected) DiamondProColors.GoldPrimary.copy(alpha = 0.22f)
                                                else DiamondProColors.SurfaceCard
                                            )
                                            .padding(
                                                horizontal = if (isShortHeight) 6.dp else 8.dp,
                                                vertical = if (isShortHeight) 2.dp else 3.dp
                                            )
                                    ) {
                                        Text(
                                            text = countLabel,
                                            color = if (isSelected) DiamondProColors.GoldPrimary else DiamondProColors.TextSecondary,
                                            fontSize = if (isShortHeight) 10.5.sp else 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(DiamondProColors.BorderSubtle))

                // Column 2: CHANNELS
                val activeCatName = visibleCategories.firstOrNull { it.id == selectedCategoryId }?.name
                    ?: tr("All channels", "Toutes les chaînes")
                val currentIdxInList = remember(filteredChannels, previewChannel?.id) {
                    val idx = filteredChannels.indexOfFirst { it.id == previewChannel?.id }
                    if (idx >= 0) idx + 1 else if (filteredChannels.isNotEmpty()) 1 else 0
                }
                Column(
                    modifier = Modifier
                        .weight(if (isShortHeight) 0.40f else 0.36f)
                        .fillMaxHeight()
                        .background(DiamondProColors.BgMidnight)
                        .padding(
                            horizontal = if (isShortHeight) 8.dp else 14.dp,
                            vertical = if (isShortHeight) 8.dp else 14.dp
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                bottom = if (isShortHeight) 7.dp else 12.dp,
                                start = 4.dp,
                                end = 4.dp
                            ),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = activeCatName,
                            color = Color.White,
                            fontSize = if (isShortHeight) 14.5.sp else 17.5.sp,
                            lineHeight = if (isShortHeight) 18.sp else 21.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = if (isShortHeight) 2 else 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Text(
                            text = "$currentIdxInList / ${filteredChannels.size}",
                            color = DiamondProColors.TextSecondary,
                            fontSize = if (isShortHeight) 12.sp else 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    ChannelsColumnList(
                        channels = filteredChannels,
                        previewChannel = previewChannel,
                        previewEpg = previewEpg,
                        favoriteChannelIds = favoriteChannelIds,
                        recordingChannelIds = activeRecordingChannelIds,
                        versionCountByChannelId = versionCountByChannelId,
                        showVersionCount = livePrefs.showVersionCount,
                        showQualityTags = livePrefs.channelQualityTags,
                        compactPhoneLandscape = isShortHeight,
                        lastClickedChannelId = lastClickedChannelId,
                        lastClickTimeMs = lastClickTimeMs,
                        onClickStateUpdate = { id, ts ->
                            lastClickedChannelId = id
                            lastClickTimeMs = ts
                        },
                        onSelectChannelPlay = onStartPreviewChannel,
                        onToggleFavorite = onToggleFavoriteChannel,
                        onOpenFullscreen = onOpenFullscreen,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(DiamondProColors.BorderSubtle))

                // Column 3: LIVE INLINE MINI-PLAYER + LOCALIZED EPG GUIDE
                Column(
                    modifier = Modifier
                        .weight(if (isShortHeight) 0.32f else 0.40f)
                        .fillMaxHeight()
                        .background(DiamondProColors.BgMidnight)
                        .then(if (isShortHeight) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                        .padding(if (isShortHeight) 8.dp else 16.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isShortHeight) 8.dp else 12.dp)
                ) {
                    if (previewChannel == null) {
                        Column(
                            modifier = if (isShortHeight) {
                                Modifier.fillMaxWidth().heightIn(min = 220.dp)
                            } else {
                                Modifier.fillMaxSize()
                            },
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Rounded.Tv, contentDescription = null, tint = DiamondProColors.TextMuted.copy(alpha = 0.6f), modifier = Modifier.size(44.dp))
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = tr("Select a channel to play", "Sélectionnez une chaîne pour lire"),
                                color = DiamondProColors.TextMuted,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .heightIn(max = 248.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.Black)
                                .border(
                                    width = if (activePreviewRecording != null) 2.dp else 1.dp,
                                    color = if (activePreviewRecording != null) Color(0xFFEF4444) else DiamondProColors.BorderLight.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(16.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Media3InlineMiniPlayer(
                                streamUrl = previewChannel.streamUrl,
                                channelName = previewChannel.name,
                                okHttpClient = okHttpClient,
                                useSoftwareDecoder = useSoftwareDecoder,
                                onDoubleClickFullscreen = { onOpenFullscreen(previewChannel) },
                                modifier = Modifier.fillMaxSize()
                            )
                            if (activePreviewRecording != null) {
                                val elapsedTxt = formatRecordingDuration(
                                    (recTickMs - activePreviewRecording.startedAtMs).coerceAtLeast(activePreviewRecording.durationMs)
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(10.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xE6DC2626))
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "● REC $elapsedTxt",
                                        color = Color.White,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(10.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xE6DC2626))
                                        .padding(horizontal = 9.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "● LIVE",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.5.sp
                                    )
                                }
                            }
                        }

                        val isFav = previewChannel.id in favoriteChannelIds || previewChannel.isFavorite
                        val hasEpgOk = previewEpg?.hasEpgData == true || !previewEpg?.currentTimeRange.isNullOrBlank()
                        val upNextFallback = tr("Up Next", "À suivre")
                        val upcomingList = remember(previewEpg, previewChannel.id, previewChannel.nextProgramTitle, upNextFallback) {
                            val fromEpg = previewEpg?.upcomingPrograms.orEmpty()
                            if (fromEpg.isNotEmpty()) {
                                fromEpg
                            } else if (previewChannel.nextProgramTitle.isNotBlank()) {
                                listOf(
                                    EpgProgramSlot(
                                        id = "fallback_next_${previewChannel.id}",
                                        title = previewChannel.nextProgramTitle,
                                        startTimeLabel = "--:--",
                                        endTimeLabel = "--:--",
                                        timeRange = previewEpg?.nextStartTime?.takeIf { it.isNotBlank() } ?: upNextFallback,
                                        startUtcMillis = 0L,
                                        endUtcMillis = 0L
                                    )
                                )
                            } else {
                                emptyList()
                            }
                        }
                        val liveStreamFallback = tr("Live stream", "Flux en direct")
                        val currentProgramName = previewEpg?.currentTitle?.takeIf { it.isNotBlank() }
                            ?: previewChannel.currentProgramTitle.ifBlank { liveStreamFallback }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (isShortHeight) Modifier else Modifier.weight(1f))
                                .clip(RoundedCornerShape(16.dp))
                                .background(DiamondProColors.SurfaceCard)
                                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(16.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // 1. Channel Name + EPG OK + Time Shift
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = previewChannel.name,
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (hasEpgOk) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .border(1.dp, DiamondProColors.GoldPrimary.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = "EPG",
                                                color = DiamondProColors.GoldPrimary,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${if (epgTimeOffsetHours >= 0) "+$epgTimeOffsetHours" else "$epgTimeOffsetHours"}h",
                                        color = DiamondProColors.TextSecondary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(DiamondProColors.BgMidnight)
                                            .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(6.dp))
                                            .tvFocusableClickable(shape = RoundedCornerShape(6.dp)) {
                                                val nextDelta = if (epgTimeOffsetHours >= 12) -12 else 1
                                                onAdjustEpgOffset(nextDelta)
                                            }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            // 2. Highlighted Current Program ("NOW") + Accent Progress Bar
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(DiamondProColors.BgMidnight.copy(alpha = 0.7f))
                                    .border(1.dp, DiamondProColors.BorderLight.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = tr("NOW", "EN COURS"),
                                        color = DiamondProColors.GoldPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 1.sp
                                    )
                                    if (!previewEpg?.currentTimeRange.isNullOrBlank()) {
                                        Text(
                                            text = previewEpg?.currentTimeRange.orEmpty(),
                                            color = DiamondProColors.TextSecondary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                Text(
                                    text = currentProgramName,
                                    color = Color.White,
                                    fontSize = 15.5.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val rawProgress = previewEpg?.progressFraction ?: 0f
                                val progress = if (rawProgress.isNaN()) 0f else rawProgress.coerceIn(0f, 1f)
                                if (progress > 0f || hasEpgOk) {
                                    LinearProgressIndicator(
                                        progress = { progress.coerceIn(0.03f, 1f) },
                                        color = DiamondProColors.GoldPrimary,
                                        trackColor = Color(0xFF1E293B),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(99.dp))
                                    )
                                }
                            }

                            // 3. Section Header "UP NEXT"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = tr("UP NEXT", "À SUIVRE"),
                                    color = DiamondProColors.TextSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.sp
                                )
                                if (upcomingList.isNotEmpty()) {
                                    Text(
                                        text = "${upcomingList.size} ${if (upcomingList.size == 1) tr("program", "programme") else tr("programs", "programmes")}",
                                        color = DiamondProColors.TextMuted,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            // 4. Scrollable Upcoming EPG List (fills remaining vertical space above Watch CTA)
                            if (isLoadingPreviewEpg && upcomingList.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(if (isShortHeight) Modifier.height(64.dp) else Modifier.weight(1f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = tr("Loading EPG guide...", "Chargement du guide EPG..."),
                                        color = DiamondProColors.TextMuted,
                                        fontSize = 11.sp
                                    )
                                }
                            } else if (upcomingList.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(if (isShortHeight) Modifier.height(56.dp) else Modifier.weight(1f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = tr("No upcoming programs", "Aucun programme à venir"),
                                        color = DiamondProColors.TextMuted,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            } else if (isShortHeight) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(0.dp)
                                ) {
                                    upcomingList.forEachIndexed { index, slot ->
                                        UpcomingEpgProgramRow(
                                            slot = slot,
                                            showDivider = index < upcomingList.lastIndex
                                        )
                                    }
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    contentPadding = PaddingValues(vertical = 2.dp)
                                ) {
                                    itemsIndexed(
                                        items = upcomingList,
                                        key = { index, slot -> "${slot.id}_$index" }
                                    ) { index, slot ->
                                        UpcomingEpgProgramRow(
                                            slot = slot,
                                            showDivider = index < upcomingList.lastIndex
                                        )
                                    }
                                }
                            }

                            // 5. Watch, Record & Favorite CTA Row
                            val isChannelRec = activePreviewRecording != null
                            val recElapsedLabel = activePreviewRecording?.let {
                                formatRecordingDuration((recTickMs - it.startedAtMs).coerceAtLeast(it.durationMs))
                            }.orEmpty()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { onOpenFullscreen(previewChannel) },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary),
                                    modifier = Modifier.weight(1f).diamondFocusable(RoundedCornerShape(10.dp))
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xFF14110B), modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Watch", color = Color(0xFF14110B), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                                }
                                Row(
                                    modifier = Modifier
                                        .height(42.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isChannelRec) Color(0x33EF4444) else DiamondProColors.BgMidnight)
                                        .border(
                                            width = 1.dp,
                                            color = if (isChannelRec) Color(0xFFEF4444) else DiamondProColors.BorderLight,
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) {
                                            onToggleRecordChannel(previewChannel, currentProgramName)
                                        }
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isChannelRec) Icons.Rounded.Stop else Icons.Rounded.RadioButtonChecked,
                                        contentDescription = if (isChannelRec) "Stop Recording" else "Record",
                                        tint = Color(0xFFEF4444),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isChannelRec) "Stop $recElapsedLabel" else "Rec",
                                        color = if (isChannelRec) Color(0xFFFCA5A5) else Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isFav) Color(0x33FB7185) else DiamondProColors.BgMidnight)
                                        .border(1.dp, if (isFav) Color(0xFFFB7185) else DiamondProColors.BorderLight, RoundedCornerShape(10.dp))
                                        .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) { onToggleFavoriteChannel(previewChannel.id) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = "Favorite",
                                        tint = if (isFav) Color(0xFFFB7185) else Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Custom 3x4 Keypad Parental PIN Unlock Dialog
    if (pendingPinCategory != null) {
        Dialog(onDismissRequest = { pendingPinCategory = null }) {
            ImmersiveDialogBars()
            Column(
                modifier = Modifier
                    .widthIn(max = 340.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(DiamondProColors.SurfaceCard)
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(18.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(tr("Parental Control", "Contrôle Parental"), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(
                    tr("Enter PIN for \"${pendingPinCategory?.name}\"", "Saisissez le PIN pour « ${pendingPinCategory?.name} »"),
                    color = DiamondProColors.TextSecondary,
                    fontSize = 12.sp
                )

                // 4 PIN Dots
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (i in 0 until 4) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(
                                    if (i < pinInput.length) DiamondProColors.GoldPrimary
                                    else DiamondProColors.BgMidnight
                                )
                                .border(1.dp, DiamondProColors.BorderLight, CircleShape)
                        )
                    }
                }

                if (pinError) {
                    Text(tr("Incorrect PIN code.", "Code PIN incorrect."), color = Color(0xFFFCA5A5), fontSize = 12.sp)
                }

                // 3x4 Keypad
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("⌫", "0", "✓")
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEach { rowKeys ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            rowKeys.forEach { key ->
                                Box(
                                    modifier = Modifier
                                        .size(width = 74.dp, height = 46.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (key == "✓") DiamondProColors.GoldPrimary else DiamondProColors.BgMidnight)
                                        .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
                                        .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) {
                                            pinError = false
                                            when (key) {
                                                "⌫" -> if (pinInput.isNotEmpty()) pinInput = pinInput.dropLast(1)
                                                "✓" -> {
                                                    val target = pendingPinCategory
                                                    if (target != null && pinInput == parentalPin) {
                                                        onUnlockCategory(target.id)
                                                        onSelectCategory(target.id)
                                                        pendingPinCategory = null
                                                    } else {
                                                        pinError = true
                                                        pinInput = ""
                                                    }
                                                }
                                                else -> if (pinInput.length < 4) {
                                                    pinInput += key
                                                    if (pinInput.length == 4) {
                                                        val target = pendingPinCategory
                                                        if (target != null && pinInput == parentalPin) {
                                                            onUnlockCategory(target.id)
                                                            onSelectCategory(target.id)
                                                            pendingPinCategory = null
                                                        } else {
                                                            pinError = true
                                                            pinInput = ""
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = key,
                                        color = if (key == "✓") Color(0xFF14110B) else Color.White,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                TextButton(
                    onClick = { pendingPinCategory = null },
                    modifier = Modifier.diamondFocusable(RoundedCornerShape(10.dp))
                ) {
                    Text(tr("Cancel", "Annuler"), color = DiamondProColors.TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun HeaderPillBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    height: androidx.compose.ui.unit.Dp = 38.dp
) {
    Row(
        modifier = Modifier
            .height(height)
            .clip(RoundedCornerShape(10.dp))
            .background(DiamondProColors.SurfaceCard)
            .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(10.dp))
            .tvFocusableClickable(shape = RoundedCornerShape(10.dp), onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun EpgCompactBar(
    channel: ChannelEntity,
    epg: EpgNowNext?,
    isFavorite: Boolean,
    isRecording: Boolean = false,
    recordingDurationText: String = "",
    epgOffsetHours: Int,
    onAdjustEpgOffset: (Int) -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleRecord: () -> Unit = {},
    onWatchFullscreen: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(DiamondProColors.SurfaceCard)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = channel.name,
                color = Color.White,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (isRecording) {
                    "● REC $recordingDurationText · ${epg?.currentTitle?.takeIf { it.isNotBlank() } ?: channel.currentProgramTitle.ifBlank { "Live" }}"
                } else {
                    listOfNotNull(
                        epg?.currentTimeRange?.takeIf { it.isNotBlank() },
                        epg?.currentTitle?.takeIf { it.isNotBlank() } ?: channel.currentProgramTitle.ifBlank { "Live" }
                    ).joinToString(" · ")
                },
                color = if (isRecording) Color(0xFFFCA5A5) else DiamondProColors.GoldPrimary,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${if (epgOffsetHours >= 0) "+$epgOffsetHours" else "$epgOffsetHours"}h",
                color = DiamondProColors.TextSecondary,
                fontSize = 11.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(DiamondProColors.BgMidnight)
                    .tvFocusableClickable(shape = RoundedCornerShape(8.dp)) {
                        onAdjustEpgOffset(if (epgOffsetHours >= 12) -12 else 1)
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (isRecording) Color(0x33EF4444) else DiamondProColors.BgMidnight)
                    .border(1.dp, if (isRecording) Color(0xFFEF4444) else DiamondProColors.BorderSubtle, CircleShape)
                    .tvFocusableClickable(shape = CircleShape, onClick = onToggleRecord),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.RadioButtonChecked,
                    contentDescription = if (isRecording) "Stop Recording" else "Record",
                    tint = Color(0xFFEF4444),
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.size(34.dp).diamondFocusable(CircleShape)
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (isFavorite) Color(0xFFFB7185) else Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            Button(
                onClick = onWatchFullscreen,
                colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.diamondFocusable(RoundedCornerShape(10.dp))
            ) {
                Text("Watch", color = Color(0xFF14110B), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun UpcomingEpgProgramRow(
    slot: EpgProgramSlot,
    showDivider: Boolean
) {
    var isFocused by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Transparent)
                .border(
                    width = if (isFocused) 1.dp else 0.dp,
                    color = if (isFocused) Color(0xAA00E5FF) else Color.Transparent,
                    shape = RoundedCornerShape(8.dp)
                )
                .onFocusChanged { isFocused = it.isFocused }
                .focusable()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = slot.timeRange,
                color = if (isFocused) DiamondProColors.GoldPrimary else DiamondProColors.TextSecondary,
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(92.dp)
            )
            Text(
                text = slot.title,
                color = if (isFocused) Color.White else Color(0xFFE2E8F0),
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .height(1.dp)
                    .background(DiamondProColors.BorderSubtle.copy(alpha = 0.55f))
            )
        }
    }
}

private fun normalizeChannelVersionKey(rawName: String): String {
    return rawName.lowercase()
        .replace(Regex("""\b(4k|uhd|fhd|full\s*hd|hd|sd|hevc|h\.?265|h\.?264|raw|vip|backup|bak|low|50fps|60fps|50|60)\b"""), " ")
        .replace(Regex("""[^a-z0-9\u0600-\u06FF]+"""), " ")
        .trim()
}

private fun qualityPriorityScore(rawName: String): Int {
    val u = rawName.uppercase()
    return when {
        "4K" in u || "UHD" in u -> 5
        "FHD" in u || "1080" in u -> 4
        "HEVC" in u || "H265" in u -> 3
        "HD" in u || "720" in u -> 2
        else -> 1
    }
}

private fun extractChannelQualityTag(rawName: String): String? {
    val u = rawName.uppercase()
    return when {
        Regex("""\b(4K|UHD|2160P?)\b""").containsMatchIn(u) -> "4K"
        Regex("""\b(FHD|1080P?)\b""").containsMatchIn(u) -> if ("50" in u) "FHD 50" else "FHD"
        Regex("""\b(HEVC|H\.?265)\b""").containsMatchIn(u) -> "HEVC"
        Regex("""\b(HD|720P?)\b""").containsMatchIn(u) -> "HD"
        Regex("""\bSD\b""").containsMatchIn(u) -> "SD"
        else -> null
    }
}

@Composable
private fun ChannelsColumnList(
    channels: List<ChannelEntity>,
    previewChannel: ChannelEntity?,
    previewEpg: EpgNowNext?,
    favoriteChannelIds: Set<String>,
    recordingChannelIds: Set<String> = emptySet(),
    versionCountByChannelId: Map<String, Int> = emptyMap(),
    showVersionCount: Boolean = true,
    showQualityTags: Boolean = true,
    compactPhoneLandscape: Boolean = false,
    lastClickedChannelId: String?,
    lastClickTimeMs: Long,
    onClickStateUpdate: (String?, Long) -> Unit,
    onSelectChannelPlay: (ChannelEntity) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenFullscreen: (ChannelEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val curLang = LocalAppLanguage.current
    if (channels.isEmpty()) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Rounded.Tv, contentDescription = null, tint = DiamondProColors.TextMuted.copy(alpha = 0.6f), modifier = Modifier.size(38.dp))
            Spacer(Modifier.height(10.dp))
            Text(tr("No channels", "Aucune chaîne"), color = DiamondProColors.TextMuted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    } else {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(if (compactPhoneLandscape) 4.dp else 6.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
            modifier = modifier
        ) {
            itemsIndexed(channels, key = { _, ch -> ch.id }) { index, channel ->
                val isCurrent = previewChannel?.id == channel.id
                val isFav = channel.id in favoriteChannelIds || channel.isFavorite
                val isRec = channel.id in recordingChannelIds
                DiamondTvFocusableRow(
                    isSelected = isCurrent,
                    onClick = {
                        val now = System.currentTimeMillis()
                        if (isCurrent || lastClickedChannelId == channel.id) {
                            onClickStateUpdate(channel.id, now)
                            onOpenFullscreen(channel)
                        } else {
                            onClickStateUpdate(channel.id, now)
                            onSelectChannelPlay(channel)
                        }
                    },
                    onLongHold3s = {
                        onToggleFavorite(channel.id)
                        val msg = if (isFav) {
                            "${channel.name} — ${trLang(curLang, "Removed from favorites", "retiré des favoris")}"
                        } else {
                            "★ ${channel.name} — ${trLang(curLang, "Added to favorites", "ajouté aux favoris")}"
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (compactPhoneLandscape) 7.dp else 10.dp)
                    ) {
                        Text(
                            text = "${index + 1}",
                            color = if (isCurrent) DiamondProColors.GoldPrimary else DiamondProColors.TextMuted,
                            fontSize = if (compactPhoneLandscape) 11.5.sp else 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.widthIn(min = if (compactPhoneLandscape) 18.dp else 24.dp)
                        )
                        Box(
                            modifier = Modifier
                                .size(
                                    width = if (compactPhoneLandscape) 36.dp else 48.dp,
                                    height = if (compactPhoneLandscape) 28.dp else 38.dp
                                )
                                .clip(RoundedCornerShape(if (compactPhoneLandscape) 7.dp else 9.dp))
                                .background(DiamondProColors.SurfaceElevated)
                                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(if (compactPhoneLandscape) 7.dp else 9.dp))
                                .padding(if (compactPhoneLandscape) 3.dp else 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (channel.logoUrl.isNotBlank()) {
                                AsyncImage(
                                    model = channel.logoUrl,
                                    contentDescription = channel.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Tv,
                                    contentDescription = null,
                                    tint = DiamondProColors.TextSecondary,
                                    modifier = Modifier.size(if (compactPhoneLandscape) 16.dp else 20.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(if (compactPhoneLandscape) 2.dp else 3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = channel.name,
                                    color = if (isCurrent) DiamondProColors.GoldPrimary else Color.White,
                                    fontSize = if (compactPhoneLandscape) 13.sp else 15.sp,
                                    lineHeight = if (compactPhoneLandscape) 16.sp else 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                val qTag = if (showQualityTags && !compactPhoneLandscape) extractChannelQualityTag(channel.name) else null
                                if (qTag != null) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(DiamondProColors.GoldTint)
                                            .border(1.dp, DiamondProColors.GoldBorder.copy(alpha = 0.6f), RoundedCornerShape(5.dp))
                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = qTag,
                                            color = DiamondProColors.GoldPrimary,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                                val vCount = versionCountByChannelId[channel.id] ?: 1
                                if (showVersionCount && vCount > 1) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(DiamondProColors.SurfaceElevated)
                                            .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(5.dp))
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = "×$vCount",
                                            color = DiamondProColors.TextSecondary,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                if (isRec) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(Color(0x33EF4444))
                                            .border(1.dp, Color(0xFFEF4444), RoundedCornerShape(5.dp))
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = "● REC",
                                            color = Color(0xFFFCA5A5),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                            val subtitle = if (isCurrent && !previewEpg?.currentTitle.isNullOrBlank()) {
                                listOfNotNull(
                                    previewEpg?.currentTimeRange?.takeIf { it.isNotBlank() },
                                    previewEpg?.currentTitle
                                ).joinToString(" · ")
                            } else {
                                channel.currentProgramTitle.ifBlank { "Live · HD / 4K" }
                            }
                            Text(
                                text = subtitle,
                                color = DiamondProColors.TextSecondary,
                                fontSize = if (compactPhoneLandscape) 11.sp else 12.5.sp,
                                lineHeight = if (compactPhoneLandscape) 14.sp else 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val rowProgress = (previewEpg?.progressFraction ?: 0f)
                                .let { if (it.isNaN()) 0f else it.coerceIn(0f, 1f) }
                            if (isCurrent && rowProgress > 0f) {
                                Spacer(Modifier.height(2.dp))
                                LinearProgressIndicator(
                                    progress = { rowProgress },
                                    color = DiamondProColors.GoldPrimary,
                                    trackColor = DiamondProColors.BorderSubtle,
                                    modifier = Modifier.fillMaxWidth().height(3.5.dp).clip(RoundedCornerShape(99.dp))
                                )
                            }
                        }
                        if (isCurrent) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = DiamondProColors.GoldPrimary,
                                modifier = Modifier.size(if (compactPhoneLandscape) 16.dp else 19.dp)
                            )
                        }
                        if (compactPhoneLandscape) {
                            if (isFav) {
                                Icon(
                                    imageVector = Icons.Rounded.Favorite,
                                    contentDescription = tr("Favorites", "Favoris"),
                                    tint = Color(0xFFFB7185),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        } else {
                            IconButton(
                                onClick = { onToggleFavorite(channel.id) },
                                modifier = Modifier.size(34.dp).diamondFocusable(CircleShape)
                            ) {
                                Icon(
                                    imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = tr("Favorites", "Favoris"),
                                    tint = if (isFav) Color(0xFFFB7185) else DiamondProColors.TextMuted,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(DiamondProColors.GoldTint)
                                    .border(1.dp, DiamondProColors.GoldBorder, RoundedCornerShape(9.dp))
                                    .tvFocusableClickable(shape = RoundedCornerShape(9.dp)) { onOpenFullscreen(channel) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Fullscreen,
                                    contentDescription = tr("Fullscreen", "Plein écran"),
                                    tint = DiamondProColors.GoldPrimary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DiamondTvFocusableRow(
    isSelected: Boolean,
    onFocused: () -> Unit = {},
    onClick: () -> Unit,
    onDoubleClick: (() -> Unit)? = null,
    onLongHold3s: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(targetValue = if (isFocused) 1.02f else 1.0f, label = "dpad_focus")
    val scope = rememberCoroutineScope()
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongHold3s by rememberUpdatedState(onLongHold3s)
    var holdJob by remember { mutableStateOf<Job?>(null) }
    var longHoldFired by remember { mutableStateOf(false) }
    var holdProgress by remember { mutableFloatStateOf(0f) }

    fun cancelHoldTimer() {
        holdJob?.cancel()
        holdJob = null
        holdProgress = 0f
    }

    fun startHoldTimer() {
        val holdAction = currentOnLongHold3s ?: return
        if (holdJob != null) return
        longHoldFired = false
        holdProgress = 0.05f
        holdJob = scope.launch {
            val steps = 30
            for (step in 1..steps) {
                delay(100L)
                holdProgress = step.toFloat() / steps.toFloat()
            }
            longHoldFired = true
            holdProgress = 0f
            holdJob = null
            holdAction()
        }
    }

    DisposableEffect(Unit) {
        onDispose { cancelHoldTimer() }
    }

    val interactionModifier = if (onLongHold3s != null) {
        Modifier
            .focusable()
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        startHoldTimer()
                        val released = tryAwaitRelease()
                        val alreadyTriggered = longHoldFired
                        cancelHoldTimer()
                        longHoldFired = false
                        if (released && !alreadyTriggered) {
                            currentOnClick()
                        }
                    }
                )
            }
    } else {
        Modifier.combinedClickable(
            onClick = { currentOnClick() },
            onDoubleClick = onDoubleClick
        )
    }

    val rowShape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(rowShape)
            .background(
                when {
                    isFocused -> DiamondProColors.FocusOverlay
                    isSelected -> DiamondProColors.GoldTint
                    else -> Color.Transparent
                }
            )
            .border(
                BorderStroke(
                    if (isSelected && !isFocused) 1.5.dp else 0.dp,
                    if (isSelected && !isFocused) DiamondProColors.GoldBorder else Color.Transparent
                ),
                rowShape
            )
            .drawWithContent {
                drawContent()
                if (isFocused) {
                    val strokePx = 2.5.dp.toPx()
                    val halfStroke = strokePx / 2f
                    val insetW = (size.width - strokePx).coerceAtLeast(1f)
                    val insetH = (size.height - strokePx).coerceAtLeast(1f)
                    val outline = rowShape.createOutline(
                        size = Size(insetW, insetH),
                        layoutDirection = layoutDirection,
                        density = this
                    )
                    translate(left = halfStroke, top = halfStroke) {
                        drawOutline(
                            outline = outline,
                            color = DiamondProColors.NeonCyan,
                            style = Stroke(width = strokePx)
                        )
                    }
                }
            }
            .onFocusChanged { state ->
                isFocused = state.isFocused
                if (state.isFocused) {
                    onFocused()
                } else {
                    cancelHoldTimer()
                    longHoldFired = false
                }
            }
            .onPreviewKeyEvent { keyEvent ->
                val code = keyEvent.nativeKeyEvent.keyCode
                val isSelectKey = code == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                    code == android.view.KeyEvent.KEYCODE_ENTER ||
                    code == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
                if (!isSelectKey) return@onPreviewKeyEvent false

                when (keyEvent.type) {
                    KeyEventType.KeyDown -> {
                        if (keyEvent.nativeKeyEvent.repeatCount == 0) {
                            if (currentOnLongHold3s != null) {
                                startHoldTimer()
                            } else {
                                longHoldFired = false
                            }
                        }
                        true
                    }
                    KeyEventType.KeyUp -> {
                        val alreadyTriggered = longHoldFired
                        cancelHoldTimer()
                        longHoldFired = false
                        if (!alreadyTriggered) {
                            currentOnClick()
                        }
                        true
                    }
                    else -> false
                }
            }
            .then(interactionModifier)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 9.dp),
            content = content
        )
        if (holdProgress > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(holdProgress.coerceIn(0.02f, 1f))
                    .height(3.dp)
                    .background(DiamondProColors.GoldPrimary)
            )
        }
    }
}
