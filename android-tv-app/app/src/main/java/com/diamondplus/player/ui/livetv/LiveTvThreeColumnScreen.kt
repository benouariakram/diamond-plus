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
import com.diamondplus.player.data.local.formatRecordingDuration
import com.diamondplus.player.data.remote.EpgNowNext
import com.diamondplus.player.data.remote.EpgProgramSlot
import com.diamondplus.player.ui.player.Media3InlineMiniPlayer
import com.diamondplus.player.ui.screens.CategoryVisibilityEditorScreen
import com.diamondplus.player.ui.theme.DeviceLayoutClass
import com.diamondplus.player.ui.theme.DiamondProColors
import com.diamondplus.player.ui.theme.DiamondProLogo
import com.diamondplus.player.ui.theme.DiamondSearchBar
import com.diamondplus.player.ui.theme.ImmersiveDialogBars
import com.diamondplus.player.ui.theme.diamondFocusable
import com.diamondplus.player.ui.theme.rememberDeviceLayoutClass
import com.diamondplus.player.ui.theme.rememberIsShortHeightPhone
import com.diamondplus.player.ui.theme.tvFocusableClickable
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun safeReplayDayDiff(epochMs: Long): Int? = runCatching {
    if (epochMs <= 0L) return@runCatching null
    val todayCal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val slotCal = Calendar.getInstance().apply {
        timeInMillis = epochMs
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val diffMs = todayCal.timeInMillis - slotCal.timeInMillis
    kotlin.math.round(diffMs.toDouble() / 86_400_000.0).toInt()
}.getOrNull()

private fun safeFormatReplayDayOffset(offset: Int): String = runCatching {
    val cal = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, -offset)
    }
    SimpleDateFormat("EEE dd", Locale.getDefault()).format(Date(cal.timeInMillis))
}.getOrDefault("-${offset}j")

@Composable
fun LiveTvThreeColumnScreen(
    screenTitle: String = "Live TV",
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
    onLoadChannelCatchup: suspend (ChannelEntity) -> List<EpgProgramSlot> = { emptyList() },
    onPlayReplayProgram: (ChannelEntity, EpgProgramSlot) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    onSwitchToMovies: () -> Unit,
    onSwitchToSeries: () -> Unit,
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
    onOpenRecordings: () -> Unit = {}
) {
    BackHandler { onBack() }

    val layoutClass = rememberDeviceLayoutClass()
    val isCompact = layoutClass == DeviceLayoutClass.COMPACT_PORTRAIT
    val isShortHeight = rememberIsShortHeightPhone()
    val isReplayMode = screenTitle.equals("Replay", ignoreCase = true)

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
    var isReplayTabActive by remember(isReplayMode) { mutableStateOf(isReplayMode) }
    var onlyCatchupChannels by remember { mutableStateOf(false) }
    var selectedReplayDayOffset by remember { mutableIntStateOf(if (isReplayMode) 1 else 0) }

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

    // Fetch 1-to-7 day Catch-Up / Replay schedule when Replay tab is active
    var catchupSlots by remember(previewChannel?.id, epgTimeOffsetHours) {
        mutableStateOf<List<EpgProgramSlot>>(emptyList())
    }
    var isLoadingCatchup by remember(previewChannel?.id, epgTimeOffsetHours, isReplayTabActive) {
        mutableStateOf(isReplayTabActive && previewChannel != null)
    }
    LaunchedEffect(previewChannel?.id, epgTimeOffsetHours, isReplayTabActive) {
        val ch = previewChannel
        if (ch != null && isReplayTabActive) {
            isLoadingCatchup = true
            catchupSlots = runCatching { onLoadChannelCatchup(ch) }.getOrDefault(emptyList())
            isLoadingCatchup = false
        }
    }

    if (isEditCategories) {
        CategoryVisibilityEditorScreen(
            headerTitle = "$screenTitle Categories",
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

    val visibleCategories = remember(
        categories,
        hiddenCategories,
        showFavoritesPinned,
        showRecentlyWatching,
        favoriteChannelIds,
        recentChannelIds
    ) {
        val result = ArrayList<CategoryEntity>(categories.size + 2)
        if (showRecentlyWatching && recentChannelIds.isNotEmpty()) {
            result.add(CategoryEntity("RECENT", "⏱ Recently Watching", "live", false))
        }
        if (showFavoritesPinned) {
            result.add(CategoryEntity("FAV", "★ Favorites (${favoriteChannelIds.size})", "live", false))
        }
        categories.forEach { cat ->
            if (cat.id != "FAV" && cat.id != "RECENT" && cat.id !in hiddenCategories) {
                result.add(cat)
            }
        }
        result.distinctBy { it.id }
    }

    val hasAnyCatchupChannels = remember(allChannels) {
        allChannels.any { it.hasCatchup }
    }

    val filteredChannels = remember(
        allChannels,
        recentChannelsList,
        selectedCategoryId,
        searchQuery,
        favoriteChannelIds,
        recentChannelIds,
        onlyCatchupChannels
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
        val catchupFiltered = if (onlyCatchupChannels) base.filter { it.hasCatchup } else base
        catchupFiltered.distinctBy { it.id }
    }

    val replayCountByDayOffset = remember(catchupSlots) {
        val counts = HashMap<Int, Int>(8)
        catchupSlots.forEach { slot ->
            val diff = safeReplayDayDiff(slot.startUtcMillis)
            if (diff != null && diff in 0..7) {
                counts[diff] = (counts[diff] ?: 0) + 1
            }
        }
        counts
    }
    val replaySlotsForSelectedDay = remember(catchupSlots, selectedReplayDayOffset) {
        catchupSlots.filter { slot ->
            safeReplayDayDiff(slot.startUtcMillis) == selectedReplayDayOffset
        }
    }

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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(DiamondProColors.BgDeepPanel)
                .padding(horizontal = if (isCompact) 12.dp else 16.dp, vertical = if (isShortHeight) 8.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isShortHeight) 8.dp else 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .tvFocusableClickable(shape = RoundedCornerShape(10.dp), onClick = onBack)
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(22.dp))
                    Text(
                        text = screenTitle,
                        color = Color.White,
                        fontSize = if (isCompact) 16.sp else 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }

                if (!isCompact) {
                    DiamondProLogo(compact = true, showProBadge = !isShortHeight)
                } else {
                    Spacer(Modifier.weight(1f))
                }

                // Order requested: Movies -> Series -> Multi-Écran -> Reload -> Search (at the end)
                HeaderPillBtn(
                    icon = Icons.Rounded.Movie,
                    label = if (isCompact) "Films" else "Movies",
                    tint = Color.White,
                    onClick = onSwitchToMovies
                )
                HeaderPillBtn(
                    icon = Icons.Rounded.VideoLibrary,
                    label = if (isCompact) "Séries" else "Series",
                    tint = Color.White,
                    onClick = onSwitchToSeries
                )
                if (!isCompact) {
                    HeaderPillBtn(
                        icon = Icons.Rounded.GridView,
                        label = if (isShortHeight) "Multi" else "Multi-Écran",
                        tint = Color(0xFF38BDF8),
                        onClick = onOpenMultiScreen
                    )
                    val recCountLabel = when {
                        activeRecordings.isNotEmpty() -> "REC (${activeRecordings.size})"
                        recordings.isNotEmpty() -> if (isShortHeight) "Rec (${recordings.size})" else "Enreg. (${recordings.size})"
                        else -> if (isShortHeight) "Rec" else "Enreg."
                    }
                    HeaderPillBtn(
                        icon = Icons.Rounded.RadioButtonChecked,
                        label = recCountLabel,
                        tint = if (activeRecordings.isNotEmpty()) Color(0xFFEF4444) else DiamondProColors.GoldPrimary,
                        onClick = onOpenRecordings
                    )
                }
                Row(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(DiamondProColors.GoldTint)
                        .border(1.dp, DiamondProColors.GoldPrimary, RoundedCornerShape(10.dp))
                        .tvFocusableClickable(shape = RoundedCornerShape(10.dp), onClick = onReload)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reload", tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(16.dp))
                    if (!isCompact && !isShortHeight) {
                        Text("Reload", color = DiamondProColors.GoldPrimary, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
                if (!isCompact) {
                    DiamondSearchBar(
                        query = searchQuery,
                        onQueryChange = onSearchChange,
                        placeholder = "Rechercher...",
                        height = if (isShortHeight) 38.dp else 40.dp,
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(min = 140.dp)
                    )
                }
            }

            if (isCompact) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HeaderPillBtn(
                        icon = Icons.Rounded.GridView,
                        label = "Multi",
                        tint = Color(0xFF38BDF8),
                        onClick = onOpenMultiScreen,
                        height = 42.dp
                    )
                    HeaderPillBtn(
                        icon = Icons.Rounded.RadioButtonChecked,
                        label = if (activeRecordings.isNotEmpty()) "REC" else "Enreg.",
                        tint = if (activeRecordings.isNotEmpty()) Color(0xFFEF4444) else DiamondProColors.GoldPrimary,
                        onClick = onOpenRecordings,
                        height = 42.dp
                    )
                    DiamondSearchBar(
                        query = searchQuery,
                        onQueryChange = onSearchChange,
                        placeholder = "Rechercher une chaîne...",
                        height = 42.dp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(DiamondProColors.BorderSubtle))

        if (isCompact) {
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
                        isReplayActive = isReplayTabActive,
                        onToggleReplay = { isReplayTabActive = !isReplayTabActive },
                        onAdjustEpgOffset = onAdjustEpgOffset,
                        onToggleFavorite = { onToggleFavoriteChannel(previewChannel.id) },
                        onToggleRecord = { onToggleRecordChannel(previewChannel, compactProgramTitle) },
                        onWatchFullscreen = { onOpenFullscreen(previewChannel) }
                    )
                    if (isReplayTabActive) {
                        ReplayScheduleCompactPanel(
                            channel = previewChannel,
                            selectedDayOffset = selectedReplayDayOffset,
                            countByDayOffset = replayCountByDayOffset,
                            programs = replaySlotsForSelectedDay,
                            isLoading = isLoadingCatchup,
                            onSelectDayOffset = { selectedReplayDayOffset = it },
                            onPlayProgram = { slot -> onPlayReplayProgram(previewChannel, slot) }
                        )
                    }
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
                            Text("Éditer", color = DiamondProColors.GoldPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
                // Column 1: CATEGORIES + Group / Edit controls
                Column(
                    modifier = Modifier
                        .weight(0.25f)
                        .fillMaxHeight()
                        .background(DiamondProColors.BgMidnight)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(DiamondProColors.GoldTint)
                                .border(1.dp, DiamondProColors.GoldBorder, RoundedCornerShape(10.dp))
                                .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) { onSelectCategory("ALL") }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Layers, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Group", color = DiamondProColors.GoldPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(DiamondProColors.SurfaceCard)
                                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
                                .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) { isEditCategories = true }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Edit", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    LazyColumn(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxSize()) {
                        items(visibleCategories, key = { it.id }) { category ->
                            val isLocked = parentalEnabled && category.isAdultLocked && category.id !in unlockedCategoryIds
                            val countLabel = when (category.id) {
                                "ALL" -> allChannels.size.toString()
                                "FAV" -> favoriteChannelIds.size.toString()
                                "RECENT" -> recentChannelIds.size.toString()
                                else -> (channelCountsByCat[category.id] ?: 0).toString()
                            }
                            DiamondTvFocusableRow(
                                isSelected = category.id == selectedCategoryId,
                                onClick = { handleCategoryTap(category) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = category.name,
                                        color = if (category.id == selectedCategoryId) DiamondProColors.GoldPrimary else Color.White,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        fontWeight = if (category.id == selectedCategoryId) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f).padding(end = 6.dp)
                                    )
                                    if (isLocked) {
                                        Icon(
                                            Icons.Rounded.Lock,
                                            contentDescription = "Verrouillé",
                                            tint = DiamondProColors.Crimson,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    } else {
                                        Text(
                                            text = countLabel,
                                            color = if (category.id == selectedCategoryId) DiamondProColors.GoldPrimary else DiamondProColors.TextMuted,
                                            fontSize = 11.sp,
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
                Column(
                    modifier = Modifier
                        .weight(0.36f)
                        .fillMaxHeight()
                        .background(DiamondProColors.BgMidnight)
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "CHAÎNES (${filteredChannels.size})",
                            color = DiamondProColors.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (hasAnyCatchupChannels) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.Transparent)
                                        .border(
                                            1.dp,
                                            if (onlyCatchupChannels) DiamondProColors.NeonCyan else DiamondProColors.BorderSubtle,
                                            RoundedCornerShape(6.dp)
                                        )
                                        .tvFocusableClickable(shape = RoundedCornerShape(6.dp)) {
                                            onlyCatchupChannels = !onlyCatchupChannels
                                        }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (onlyCatchupChannels) "✓ Catch-Up" else "Catch-Up",
                                        color = if (onlyCatchupChannels) DiamondProColors.NeonCyan else DiamondProColors.TextMuted,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Text(
                                text = "1x Aperçu · 2x Plein écran",
                                color = DiamondProColors.TextMuted,
                                fontSize = 10.sp
                            )
                        }
                    }

                    ChannelsColumnList(
                        channels = filteredChannels,
                        previewChannel = previewChannel,
                        previewEpg = previewEpg,
                        favoriteChannelIds = favoriteChannelIds,
                        recordingChannelIds = activeRecordingChannelIds,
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

                // Column 3: LIVE INLINE MINI-PLAYER + LOCALIZED EPG GUIDE + REPLAY DAYS
                Column(
                    modifier = Modifier
                        .weight(0.39f)
                        .fillMaxHeight()
                        .background(DiamondProColors.BgMidnight)
                        .then(if (isShortHeight) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                        .padding(if (isShortHeight) 10.dp else 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            Icon(Icons.Rounded.Tv, contentDescription = null, tint = DiamondProColors.TextMuted.copy(alpha = 0.6f), modifier = Modifier.size(38.dp))
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = if (isReplayMode) "Aucun programme Replay disponible" else "Sélectionnez une chaîne pour lire",
                                color = DiamondProColors.TextMuted,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.Black)
                                .border(
                                    width = if (activePreviewRecording != null) 1.5.dp else 1.dp,
                                    color = if (activePreviewRecording != null) Color(0xFFEF4444) else DiamondProColors.GoldBorder.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(14.dp)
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
                                        .padding(8.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xDD7F1D1D))
                                        .border(1.dp, Color(0xFFEF4444), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "● REC $elapsedTxt",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }

                        // Mode Switcher: Live / À suivre vs Replay (1-7 jours)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(false to "Live / À suivre", true to "Replay (1-7j)").forEach { (replayTab, tabLabel) ->
                                val active = isReplayTabActive == replayTab
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (active) DiamondProColors.SurfaceElevated else Color.Transparent)
                                        .border(
                                            1.dp,
                                            if (active) DiamondProColors.NeonCyan else DiamondProColors.BorderSubtle,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .tvFocusableClickable(shape = RoundedCornerShape(8.dp)) {
                                            isReplayTabActive = replayTab
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (replayTab) Icons.Rounded.History else Icons.Rounded.LiveTv,
                                        contentDescription = null,
                                        tint = if (active) DiamondProColors.NeonCyan else DiamondProColors.TextSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = tabLabel,
                                        color = if (active) Color.White else DiamondProColors.TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        if (isReplayTabActive) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items((0..7).toList(), key = { it }) { offset ->
                                    val count = replayCountByDayOffset[offset] ?: 0
                                    val baseLabel = when (offset) {
                                        0 -> "Aujourd'hui"
                                        1 -> "Hier (-1j)"
                                        else -> "-${offset}j (${safeFormatReplayDayOffset(offset)})"
                                    }
                                    val label = if (count > 0) "$baseLabel ($count)" else baseLabel
                                    val active = selectedReplayDayOffset == offset
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(DiamondProColors.SurfaceCard)
                                            .border(
                                                1.2.dp,
                                                if (active) DiamondProColors.NeonCyan else DiamondProColors.BorderSubtle,
                                                RoundedCornerShape(8.dp)
                                            )
                                            .tvFocusableClickable(shape = RoundedCornerShape(8.dp)) {
                                                selectedReplayDayOffset = offset
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (active) DiamondProColors.NeonCyan else Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        // EPG Detail Card: Header + EPG OK + En cours + Scrollable À suivre OR Replay 1-7j + Watch CTA
                        val isFav = previewChannel.id in favoriteChannelIds || previewChannel.isFavorite
                        val hasEpgOk = previewEpg?.hasEpgData == true || !previewEpg?.currentTimeRange.isNullOrBlank()
                        val upcomingList = remember(previewEpg, previewChannel.id, previewChannel.nextProgramTitle) {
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
                                        timeRange = previewEpg?.nextStartTime?.takeIf { it.isNotBlank() } ?: "À suivre",
                                        startUtcMillis = 0L,
                                        endUtcMillis = 0L
                                    )
                                )
                            } else {
                                emptyList()
                            }
                        }
                        val currentProgramName = previewEpg?.currentTitle?.takeIf { it.isNotBlank() }
                            ?: previewChannel.currentProgramTitle.ifBlank { "Flux en direct" }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (isShortHeight) Modifier else Modifier.weight(1f))
                                .clip(RoundedCornerShape(14.dp))
                                .background(DiamondProColors.SurfaceCard)
                                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // 1. Channel Name + EPG OK / Catch-Up badge + Time Shift
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = previewChannel.name,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (previewChannel.hasCatchup) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color.Transparent)
                                                .border(1.dp, DiamondProColors.EmeraldBorder, RoundedCornerShape(6.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "REPLAY ${previewChannel.catchupDays.coerceIn(1, 7)}J",
                                                color = DiamondProColors.Emerald,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }
                                    if (hasEpgOk) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color.Transparent)
                                                .border(1.dp, Color(0x8800E5FF), RoundedCornerShape(6.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "EPG OK",
                                                color = Color(0xFF00E5FF),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = 0.5.sp
                                            )
                                        }
                                    }
                                    Text(
                                        text = "EPG ${if (epgTimeOffsetHours >= 0) "+$epgTimeOffsetHours" else "$epgTimeOffsetHours"}h",
                                        color = DiamondProColors.TextSecondary,
                                        fontSize = 10.sp,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(DiamondProColors.BgMidnight)
                                            .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(6.dp))
                                            .tvFocusableClickable(shape = RoundedCornerShape(6.dp)) {
                                                val nextDelta = if (epgTimeOffsetHours >= 12) -12 else 1
                                                onAdjustEpgOffset(nextDelta)
                                            }
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            if (isReplayTabActive) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (selectedReplayDayOffset == 0) {
                                            "REPLAY · AUJOURD'HUI"
                                        } else {
                                            "REPLAY · IL Y A $selectedReplayDayOffset JOUR${if (selectedReplayDayOffset > 1) "S" else ""}"
                                        },
                                        color = Color(0xFF00E5FF),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.9.sp
                                    )
                                    Text(
                                        text = "${replaySlotsForSelectedDay.size} émission(s)",
                                        color = Color(0xFF64748B),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                if (isLoadingCatchup && replaySlotsForSelectedDay.isEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(if (isShortHeight) Modifier.height(76.dp) else Modifier.weight(1f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Chargement des émissions passées...",
                                            color = DiamondProColors.TextMuted,
                                            fontSize = 11.sp
                                        )
                                    }
                                } else if (replaySlotsForSelectedDay.isEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(if (isShortHeight) Modifier.height(76.dp) else Modifier.weight(1f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (catchupSlots.isEmpty()) {
                                                "Aucun programme Replay disponible pour cette chaîne"
                                            } else {
                                                "Aucune émission enregistrée à cette date — essayez un autre jour (-1j à -7j)"
                                            },
                                            color = DiamondProColors.TextMuted,
                                            fontSize = 11.sp
                                        )
                                    }
                                } else if (isShortHeight) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        replaySlotsForSelectedDay.forEachIndexed { idx, slot ->
                                            CatchupReplayProgramRow(
                                                slot = slot,
                                                showDivider = idx < replaySlotsForSelectedDay.lastIndex,
                                                onClick = { onPlayReplayProgram(previewChannel, slot) }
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
                                            items = replaySlotsForSelectedDay,
                                            key = { idx, slot -> "rep_${slot.id}_$idx" }
                                        ) { idx, slot ->
                                            CatchupReplayProgramRow(
                                                slot = slot,
                                                showDivider = idx < replaySlotsForSelectedDay.lastIndex,
                                                onClick = { onPlayReplayProgram(previewChannel, slot) }
                                            )
                                        }
                                    }
                                }
                            } else {
                                // 2. Highlighted Current Program ("En cours") + Cyan Progress Bar
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.Transparent)
                                        .border(1.dp, Color(0x6600E5FF), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "EN COURS",
                                            color = Color(0xFF00E5FF),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 0.9.sp
                                        )
                                        if (!previewEpg?.currentTimeRange.isNullOrBlank()) {
                                            Text(
                                                text = previewEpg?.currentTimeRange.orEmpty(),
                                                color = Color(0xFF00E5FF),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Text(
                                        text = currentProgramName,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        lineHeight = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val rawProgress = previewEpg?.progressFraction ?: 0f
                                    val progress = if (rawProgress.isNaN()) 0f else rawProgress.coerceIn(0f, 1f)
                                    if (progress > 0f || hasEpgOk) {
                                        LinearProgressIndicator(
                                            progress = { progress.coerceIn(0.02f, 1f) },
                                            color = Color(0xFF00E5FF),
                                            trackColor = Color(0xFF1E293B),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(99.dp))
                                        )
                                    }
                                }

                                // 3. Section Header "À suivre"
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "À SUIVRE",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 1.sp
                                    )
                                    if (upcomingList.isNotEmpty()) {
                                        Text(
                                            text = "${upcomingList.size} ${if (upcomingList.size == 1) "programme" else "programmes"}",
                                            color = Color(0xFF64748B),
                                            fontSize = 10.sp,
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
                                            text = "Chargement du guide EPG...",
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
                                            text = "Aucun programme à venir",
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
                Text("Contrôle Parental", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Saisissez le PIN pour « ${pendingPinCategory?.name} »",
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
                    Text("Code PIN incorrect.", color = Color(0xFFFCA5A5), fontSize = 12.sp)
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
                    Text("Annuler", color = DiamondProColors.TextSecondary)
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
    isReplayActive: Boolean = false,
    onToggleReplay: () -> Unit = {},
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
                text = "Replay",
                color = if (isReplayActive) DiamondProColors.NeonCyan else Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(DiamondProColors.BgMidnight)
                    .border(
                        1.dp,
                        if (isReplayActive) DiamondProColors.NeonCyan else DiamondProColors.BorderSubtle,
                        RoundedCornerShape(8.dp)
                    )
                    .tvFocusableClickable(shape = RoundedCornerShape(8.dp), onClick = onToggleReplay)
                    .padding(horizontal = 7.dp, vertical = 6.dp)
            )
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
private fun ReplayScheduleCompactPanel(
    channel: ChannelEntity,
    selectedDayOffset: Int,
    countByDayOffset: Map<Int, Int>,
    programs: List<EpgProgramSlot>,
    isLoading: Boolean,
    onSelectDayOffset: (Int) -> Unit,
    onPlayProgram: (EpgProgramSlot) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(DiamondProColors.BgDeepPanel)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items((0..7).toList(), key = { it }) { offset ->
                val count = countByDayOffset[offset] ?: 0
                val baseLabel = when (offset) {
                    0 -> "Aujourd'hui"
                    1 -> "Hier (-1j)"
                    else -> "-${offset}j (${safeFormatReplayDayOffset(offset)})"
                }
                val label = if (count > 0) "$baseLabel ($count)" else baseLabel
                val active = selectedDayOffset == offset
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(DiamondProColors.SurfaceCard)
                        .border(
                            1.2.dp,
                            if (active) DiamondProColors.NeonCyan else DiamondProColors.BorderSubtle,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { onSelectDayOffset(offset) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = label,
                        color = if (active) DiamondProColors.NeonCyan else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (isLoading && programs.isEmpty()) {
            Text(
                text = "Chargement du Replay pour ${channel.name}...",
                color = DiamondProColors.TextMuted,
                fontSize = 11.sp
            )
        } else if (programs.isEmpty()) {
            Text(
                text = "Aucune émission passée trouvée pour cette date.",
                color = DiamondProColors.TextMuted,
                fontSize = 11.sp
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(
                    items = programs,
                    key = { idx, slot -> "cre_${slot.id}_$idx" }
                ) { idx, slot ->
                    CatchupReplayProgramRow(
                        slot = slot,
                        showDivider = idx < programs.lastIndex,
                        onClick = { onPlayProgram(slot) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CatchupReplayProgramRow(
    slot: EpgProgramSlot,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Transparent)
                .tvFocusableClickable(
                    shape = RoundedCornerShape(8.dp),
                    focusedOverlayColor = Color.Transparent,
                    showFocusGlow = false,
                    onClick = onClick
                )
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.History,
                contentDescription = "Replay",
                tint = Color(0xFF00E5FF),
                modifier = Modifier.size(15.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = slot.title,
                    color = Color.White,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${slot.timeRange} · ${slot.durationMinutes.coerceAtLeast(1)} min",
                    color = Color(0xFF38BDF8),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Transparent)
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = if (slot.isPast) "Replay" else "Début",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }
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
                color = if (isFocused) Color(0xFF00E5FF) else Color(0xFF38BDF8),
                fontSize = 11.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(82.dp)
            )
            Text(
                text = slot.title,
                color = if (isFocused) Color.White else Color(0xFFE2E8F0),
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontWeight = if (isFocused) FontWeight.SemiBold else FontWeight.Normal,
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

@Composable
private fun ChannelsColumnList(
    channels: List<ChannelEntity>,
    previewChannel: ChannelEntity?,
    previewEpg: EpgNowNext?,
    favoriteChannelIds: Set<String>,
    recordingChannelIds: Set<String> = emptySet(),
    lastClickedChannelId: String?,
    lastClickTimeMs: Long,
    onClickStateUpdate: (String?, Long) -> Unit,
    onSelectChannelPlay: (ChannelEntity) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenFullscreen: (ChannelEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    if (channels.isEmpty()) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Rounded.Tv, contentDescription = null, tint = DiamondProColors.TextMuted.copy(alpha = 0.6f), modifier = Modifier.size(38.dp))
            Spacer(Modifier.height(10.dp))
            Text("Aucune chaîne", color = DiamondProColors.TextMuted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    } else {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(bottom = 12.dp),
            modifier = modifier
        ) {
            items(channels, key = { it.id }) { channel ->
                val isCurrent = previewChannel?.id == channel.id
                val isFav = channel.id in favoriteChannelIds || channel.isFavorite
                val isRec = channel.id in recordingChannelIds
                DiamondTvFocusableRow(
                    isSelected = isCurrent,
                    onClick = {
                        val now = System.currentTimeMillis()
                        // 1st click plays channel in preview; 2nd click on the previewed channel opens fullscreen!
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
                            "${channel.name} retiré des favoris"
                        } else {
                            "★ ${channel.name} ajouté aux favoris"
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(DiamondProColors.SurfaceElevated)
                                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
                                .padding(4.dp),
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
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = channel.name,
                                    color = if (isCurrent) DiamondProColors.GoldPrimary else Color.White,
                                    fontSize = 13.sp,
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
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
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                } else if (channel.hasCatchup) {
                                    Icon(
                                        imageVector = Icons.Rounded.History,
                                        contentDescription = "Replay",
                                        tint = Color(0xFF38BDF8),
                                        modifier = Modifier.size(13.dp)
                                    )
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
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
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
                                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(99.dp))
                                )
                            }
                        }
                        IconButton(
                            onClick = { onToggleFavorite(channel.id) },
                            modifier = Modifier.size(30.dp).diamondFocusable(CircleShape)
                        ) {
                            Icon(
                                imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Favori",
                                tint = if (isFav) Color(0xFFFB7185) else DiamondProColors.TextMuted,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(DiamondProColors.GoldTint)
                                .border(1.dp, DiamondProColors.GoldBorder, RoundedCornerShape(8.dp))
                                .tvFocusableClickable(shape = RoundedCornerShape(8.dp)) { onOpenFullscreen(channel) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fullscreen,
                                contentDescription = "Plein écran",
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
