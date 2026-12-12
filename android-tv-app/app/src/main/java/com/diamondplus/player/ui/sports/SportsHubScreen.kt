package com.diamondplus.player.ui.sports

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.diamondplus.player.data.local.CategoryEntity
import com.diamondplus.player.data.local.ChannelEntity
import com.diamondplus.player.data.local.EpgProgramEntity
import com.diamondplus.player.data.remote.MatchedSportsChannel
import com.diamondplus.player.data.remote.SportCategory
import com.diamondplus.player.data.remote.SportsManager
import com.diamondplus.player.data.remote.SportsMatchDetail
import com.diamondplus.player.data.remote.SportsMatchItem
import com.diamondplus.player.data.remote.SportsStatRow
import com.diamondplus.player.ui.theme.DeviceLayoutClass
import com.diamondplus.player.ui.theme.DiamondProColors
import com.diamondplus.player.ui.theme.DiamondProLogo
import com.diamondplus.player.ui.theme.DiamondSearchBar
import com.diamondplus.player.ui.theme.rememberDeviceLayoutClass
import com.diamondplus.player.ui.theme.rememberIsShortHeightPhone
import com.diamondplus.player.ui.theme.tr
import com.diamondplus.player.ui.theme.tvFocusableClickable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

private enum class SportsTabFilter(val labelEn: String, val labelFr: String) {
    LIVE("Live Now", "En Direct"),
    ALL("Matchday", "Tous les Matchs"),
    FOOTBALL("Football", "Football"),
    NBA("NBA", "NBA"),
    TENNIS("Tennis", "Tennis"),
    COMBAT("Boxing & UFC", "Boxe & UFC")
}

private enum class MatchDetailSubTab(val labelEn: String, val labelFr: String) {
    CHANNELS("Channels & Info", "Chaînes & Infos"),
    STATS("Stats", "Statistiques")
}

@Composable
fun SportsHubScreen(
    sportsManager: SportsManager,
    allChannels: List<ChannelEntity>,
    categories: List<CategoryEntity>,
    epgPrograms: List<EpgProgramEntity>,
    onWatchChannel: (ChannelEntity) -> Unit,
    onOpenMultiScreenWithChannels: (List<ChannelEntity>) -> Unit,
    onBack: () -> Unit
) {
    val layoutClass = rememberDeviceLayoutClass()
    val isCompact = layoutClass == DeviceLayoutClass.COMPACT_PORTRAIT
    val isShortHeight = rememberIsShortHeightPhone()

    var activeFilter by remember { mutableStateOf(SportsTabFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var channelFilterQuery by remember { mutableStateOf("") }
    var refreshNonce by remember { mutableIntStateOf(0) }

    var isLoadingMatches by remember { mutableStateOf(true) }
    var matches by remember { mutableStateOf<List<SportsMatchItem>>(emptyList()) }
    var bestChannelByMatchId by remember { mutableStateOf<Map<String, MatchedSportsChannel>>(emptyMap()) }
    var selectedMatch by remember { mutableStateOf<SportsMatchItem?>(null) }
    var mobileShowDetail by remember { mutableStateOf(false) }

    var detailTab by remember { mutableStateOf(MatchDetailSubTab.CHANNELS) }
    var isLoadingDetail by remember { mutableStateOf(false) }
    var matchDetail by remember { mutableStateOf<SportsMatchDetail?>(null) }
    var matchedChannels by remember { mutableStateOf<List<MatchedSportsChannel>>(emptyList()) }

    BackHandler {
        if (isCompact && mobileShowDetail) {
            mobileShowDetail = false
        } else {
            onBack()
        }
    }

    // Load live & today's matches across Football, NBA, Tennis, Boxing/UFC
    LaunchedEffect(refreshNonce) {
        isLoadingMatches = true
        val loaded = runCatching { sportsManager.fetchLiveAndTodayMatches() }.getOrDefault(emptyList())
        matches = loaded

        // Pre-compute top matched channel for quick badges on cards (cap to first 35 matches for speed)
        val previewMap = HashMap<String, MatchedSportsChannel>()
        if (allChannels.isNotEmpty()) {
            for (m in loaded.take(35)) {
                val top = runCatching {
                    sportsManager.findMatchingChannelsForMatch(
                        match = m,
                        detail = null,
                        allChannels = allChannels,
                        categories = categories,
                        epgPrograms = epgPrograms
                    ).firstOrNull()
                }.getOrNull()
                if (top != null) {
                    previewMap[m.id] = top
                }
            }
        }
        bestChannelByMatchId = previewMap

        val currentSel = selectedMatch
        if (currentSel == null || loaded.none { it.id == currentSel.id }) {
            selectedMatch = loaded.firstOrNull { it.isLive } ?: loaded.firstOrNull()
        } else {
            selectedMatch = loaded.firstOrNull { it.id == currentSel.id } ?: loaded.firstOrNull()
        }
        isLoadingMatches = false
    }

    // Fetch rich match stats + full matched playlist channels whenever selectedMatch changes
    LaunchedEffect(selectedMatch?.id, allChannels.size, epgPrograms.size) {
        val target = selectedMatch ?: run {
            matchDetail = null
            matchedChannels = emptyList()
            return@LaunchedEffect
        }
        isLoadingDetail = true
        channelFilterQuery = ""
        coroutineScope {
            val detailDeferred = async { runCatching { sportsManager.fetchMatchDetail(target) }.getOrNull() }
            val detailRes = detailDeferred.await()
            matchDetail = detailRes
            matchedChannels = runCatching {
                sportsManager.findMatchingChannelsForMatch(
                    match = target,
                    detail = detailRes,
                    allChannels = allChannels,
                    categories = categories,
                    epgPrograms = epgPrograms
                )
            }.getOrDefault(emptyList())
        }
        isLoadingDetail = false
    }

    val liveCount = remember(matches) { matches.count { it.isLive } }

    val filteredMatches = remember(matches, activeFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        matches.filter { m ->
            val tabOk = when (activeFilter) {
                SportsTabFilter.LIVE -> m.isLive
                SportsTabFilter.ALL -> true
                SportsTabFilter.FOOTBALL -> m.sportCategory == SportCategory.FOOTBALL
                SportsTabFilter.NBA -> m.sportCategory == SportCategory.NBA
                SportsTabFilter.TENNIS -> m.sportCategory == SportCategory.TENNIS
                SportsTabFilter.COMBAT -> m.sportCategory == SportCategory.COMBAT
            }
            val searchOk = q.isEmpty() ||
                m.homeTeam.lowercase().contains(q) ||
                m.awayTeam.lowercase().contains(q) ||
                m.leagueName.lowercase().contains(q) ||
                m.listedBroadcasters.any { it.lowercase().contains(q) }
            tabOk && searchOk
        }
    }

    val liveMultiscreenChannels = remember(matches, bestChannelByMatchId) {
        matches
            .filter { it.isLive }
            .mapNotNull { bestChannelByMatchId[it.id]?.channel }
            .distinctBy { it.id }
            .take(4)
    }

    val displayedChannelsForMatch = remember(matchedChannels, allChannels, channelFilterQuery) {
        val q = channelFilterQuery.trim().lowercase()
        if (q.isEmpty()) {
            matchedChannels
        } else {
            val matchedIds = matchedChannels.map { it.channel.id }.toHashSet()
            val filteredMatched = matchedChannels.filter {
                it.channel.name.lowercase().contains(q) || it.epgProgramTitle.lowercase().contains(q)
            }
            val extraFromAll = allChannels
                .asSequence()
                .filter { it.id !in matchedIds && (it.name.lowercase().contains(q) || it.currentProgramTitle.lowercase().contains(q)) }
                .take(25)
                .map {
                    MatchedSportsChannel(
                        channel = it,
                        matchReason = "Playlist Search",
                        epgProgramTitle = it.currentProgramTitle
                    )
                }
                .toList()
            filteredMatched + extraFromAll
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DiamondProColors.BgMidnight)
    ) {
        // Top Header & Filter Strip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(DiamondProColors.BgDeepPanel)
                .border(BorderStroke(1.dp, DiamondProColors.BorderSubtle.copy(alpha = 0.6f)))
                .padding(horizontal = if (isCompact) 12.dp else 18.dp, vertical = if (isShortHeight) 8.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) {
                            if (isCompact && mobileShowDetail) {
                                mobileShowDetail = false
                            } else {
                                onBack()
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = tr("Back", "Retour"), tint = DiamondProColors.NeonCyan, modifier = Modifier.size(22.dp))
                    Text(
                        text = if (isCompact && mobileShowDetail) tr("Matches", "Matchs") else "Sports",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                if (!isCompact) {
                    DiamondProLogo(compact = true, showProBadge = false, showText = false)
                }

                DiamondSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = tr("Search team, fighter, league...", "Rechercher équipe, combat, ligue..."),
                    modifier = Modifier.weight(1f),
                    height = 40.dp
                )

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(DiamondProColors.SurfaceCard)
                        .border(1.dp, DiamondProColors.GoldBorder.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                        .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) { refreshNonce++ },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = tr("Refresh", "Actualiser"), tint = DiamondProColors.NeonCyan, modifier = Modifier.size(18.dp))
                }
            }

            // Sport Category Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SportsTabFilter.entries.forEach { tab ->
                    val isSelected = activeFilter == tab
                    val labelBase = tr(tab.labelEn, tab.labelFr)
                    val label = if (tab == SportsTabFilter.LIVE && liveCount > 0) {
                        "$labelBase ($liveCount)"
                    } else {
                        labelBase
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(
                                if (isSelected) {
                                    if (tab == SportsTabFilter.LIVE) DiamondProColors.CrimsonDark else DiamondProColors.NeonCyan
                                } else {
                                    DiamondProColors.SurfaceCard
                                }
                            )
                            .border(
                                width = 1.dp,
                                color = if (isSelected) Color.Transparent else DiamondProColors.BorderSubtle,
                                shape = RoundedCornerShape(99.dp)
                            )
                            .tvFocusableClickable(shape = RoundedCornerShape(99.dp)) {
                                activeFilter = tab
                                if (isCompact) mobileShowDetail = false
                            }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = when (tab) {
                                SportsTabFilter.LIVE -> Icons.Rounded.Sensors
                                SportsTabFilter.ALL -> Icons.Rounded.Event
                                SportsTabFilter.FOOTBALL -> Icons.Rounded.SportsSoccer
                                SportsTabFilter.NBA -> Icons.Rounded.SportsBasketball
                                SportsTabFilter.TENNIS -> Icons.Rounded.SportsTennis
                                SportsTabFilter.COMBAT -> Icons.Rounded.SportsMma
                            },
                            contentDescription = null,
                            tint = if (isSelected) {
                                if (tab == SportsTabFilter.LIVE) Color.White else Color(0xFF070B14)
                            } else {
                                DiamondProColors.TextSecondary
                            },
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = label,
                            color = if (isSelected) {
                                if (tab == SportsTabFilter.LIVE) Color.White else Color(0xFF070B14)
                            } else {
                                Color.White
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Main Split Content (TV/Tablet 2-Column OR Compact Phone Toggle)
        if (isCompact) {
            if (mobileShowDetail && selectedMatch != null) {
                SportsMatchDetailPane(
                    match = selectedMatch!!,
                    detail = matchDetail,
                    isLoadingDetail = isLoadingDetail,
                    displayedChannels = displayedChannelsForMatch,
                    channelFilterQuery = channelFilterQuery,
                    onChannelFilterChange = { channelFilterQuery = it },
                    activeTab = detailTab,
                    onSelectTab = { detailTab = it },
                    onWatchChannel = onWatchChannel,
                    modifier = Modifier.fillMaxSize().padding(12.dp)
                )
            } else {
                SportsMatchesListPane(
                    matches = filteredMatches,
                    isLoading = isLoadingMatches,
                    selectedMatchId = selectedMatch?.id,
                    bestChannelByMatchId = bestChannelByMatchId,
                    liveMultiscreenChannels = liveMultiscreenChannels,
                    onSelectMatch = { m ->
                        selectedMatch = m
                        mobileShowDetail = true
                    },
                    onWatchChannel = onWatchChannel,
                    onOpenMultiScreen = { onOpenMultiScreenWithChannels(liveMultiscreenChannels) },
                    onRefresh = { refreshNonce++ },
                    modifier = Modifier.fillMaxSize().padding(12.dp)
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                SportsMatchesListPane(
                    matches = filteredMatches,
                    isLoading = isLoadingMatches,
                    selectedMatchId = selectedMatch?.id,
                    bestChannelByMatchId = bestChannelByMatchId,
                    liveMultiscreenChannels = liveMultiscreenChannels,
                    onSelectMatch = { m -> selectedMatch = m },
                    onWatchChannel = onWatchChannel,
                    onOpenMultiScreen = { onOpenMultiScreenWithChannels(liveMultiscreenChannels) },
                    onRefresh = { refreshNonce++ },
                    modifier = Modifier.weight(0.45f).fillMaxHeight()
                )

                val current = selectedMatch
                if (current != null) {
                    SportsMatchDetailPane(
                        match = current,
                        detail = matchDetail,
                        isLoadingDetail = isLoadingDetail,
                        displayedChannels = displayedChannelsForMatch,
                        channelFilterQuery = channelFilterQuery,
                        onChannelFilterChange = { channelFilterQuery = it },
                        activeTab = detailTab,
                        onSelectTab = { detailTab = it },
                        onWatchChannel = onWatchChannel,
                        modifier = Modifier.weight(0.55f).fillMaxHeight()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .weight(0.55f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(16.dp))
                            .background(DiamondProColors.SurfaceCard)
                            .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.SportsSoccer, contentDescription = null, tint = DiamondProColors.TextMuted, modifier = Modifier.size(36.dp))
                            Text(
                                text = tr("Select a match to view scores & TV channels", "Sélectionnez un match pour voir les scores et les chaînes TV"),
                                color = DiamondProColors.TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SportsMatchesListPane(
    matches: List<SportsMatchItem>,
    isLoading: Boolean,
    selectedMatchId: String?,
    bestChannelByMatchId: Map<String, MatchedSportsChannel>,
    liveMultiscreenChannels: List<ChannelEntity>,
    onSelectMatch: (SportsMatchItem) -> Unit,
    onWatchChannel: (ChannelEntity) -> Unit,
    onOpenMultiScreen: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (liveMultiscreenChannels.size >= 2) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(DiamondProColors.SurfaceCard)
                    .border(1.dp, DiamondProColors.NeonPurple.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .tvFocusableClickable(shape = RoundedCornerShape(12.dp), onClick = onOpenMultiScreen)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.GridView, contentDescription = null, tint = DiamondProColors.NeonCyan, modifier = Modifier.size(20.dp))
                    Column {
                        Text(
                            text = tr(
                                "Watch ${liveMultiscreenChannels.size} Live Matches in Multi-Screen",
                                "Regarder ${liveMultiscreenChannels.size} matchs en Multi-Écran"
                            ),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = tr("Each on its matched playlist channel", "Chaque match sur sa chaîne"),
                            color = DiamondProColors.TextSecondary,
                            fontSize = 10.sp
                        )
                    }
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = DiamondProColors.NeonCyan, modifier = Modifier.size(18.dp))
            }
        }

        if (isLoading && matches.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(DiamondProColors.SurfaceCard)
                    .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(color = DiamondProColors.NeonCyan, modifier = Modifier.size(30.dp), strokeWidth = 3.dp)
                    Text(
                        text = tr("Loading live sports scores...", "Chargement des scores en direct..."),
                        color = DiamondProColors.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        } else if (matches.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(DiamondProColors.SurfaceCard)
                    .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(Icons.Rounded.EventBusy, contentDescription = null, tint = DiamondProColors.TextMuted, modifier = Modifier.size(34.dp))
                    Text(
                        text = tr("No matches found for this filter.", "Aucun match trouvé pour ce filtre."),
                        color = DiamondProColors.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = onRefresh,
                        colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.NeonCyan),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(tr("Refresh", "Actualiser"), color = Color(0xFF070B14), fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(matches, key = { it.id }) { match ->
                    val isSelected = match.id == selectedMatchId
                    val bestCh = bestChannelByMatchId[match.id]
                    SportsMatchListCard(
                        match = match,
                        isSelected = isSelected,
                        bestChannel = bestCh,
                        onSelect = { onSelectMatch(match) },
                        onWatchBest = { bestCh?.let { onWatchChannel(it.channel) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun SportsMatchListCard(
    match: SportsMatchItem,
    isSelected: Boolean,
    bestChannel: MatchedSportsChannel?,
    onSelect: () -> Unit,
    onWatchBest: () -> Unit
) {
    val cardShape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(if (isSelected) Color(0xFF13203A) else DiamondProColors.SurfaceCard)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) DiamondProColors.NeonCyan else DiamondProColors.BorderSubtle,
                shape = cardShape
            )
            .tvFocusableClickable(shape = cardShape, onClick = onSelect)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // League & Status Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = match.leagueName,
                color = DiamondProColors.TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (match.isLive) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(DiamondProColors.CrimsonDark)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text("LIVE", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
                Text(
                    text = match.statusDetail,
                    color = if (match.isLive) Color(0xFFFDA4AF) else if (match.isFinished) DiamondProColors.Emerald else DiamondProColors.NeonCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Teams + Score Rows
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TeamScoreLine(
                name = match.homeTeam,
                logoUrl = match.homeLogoUrl,
                score = match.homeScore,
                isWinnerHighlight = match.isLive || match.isFinished
            )
            TeamScoreLine(
                name = match.awayTeam,
                logoUrl = match.awayLogoUrl,
                score = match.awayScore,
                isWinnerHighlight = match.isLive || match.isFinished
            )
        }

        HorizontalDivider(color = DiamondProColors.BorderSubtle.copy(alpha = 0.7f))

        // Channel Broadcast Footer
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (bestChannel != null) {
                Text(
                    text = "${tr("On", "Sur")} ${bestChannel.channel.name}",
                    color = DiamondProColors.NeonCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(DiamondProColors.CrimsonDark)
                        .tvFocusableClickable(shape = RoundedCornerShape(8.dp), onClick = onWatchBest)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Text(tr("Watch", "Regarder"), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                Text(
                    text = match.listedBroadcasters.firstOrNull()?.let { "${tr("TV:", "TV :")} $it" }
                        ?: tr("Tap to view channels & results", "Appuyez pour voir chaînes et résultats"),
                    color = DiamondProColors.TextMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Text(
                    text = tr("Channels →", "Chaînes →"),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun TeamScoreLine(
    name: String,
    logoUrl: String,
    score: String,
    isWinnerHighlight: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        ) {
            TeamCrestAvatar(name = name, logoUrl = logoUrl, size = 24.dp)
            Text(
                text = name,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = score.ifBlank { "-" },
            color = if (isWinnerHighlight && score.isNotBlank()) Color.White else DiamondProColors.TextMuted,
            fontSize = 16.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@Composable
private fun TeamCrestAvatar(
    name: String,
    logoUrl: String,
    size: Dp
) {
    val initials = remember(name) {
        name.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "S" }
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(DiamondProColors.BgMidnight)
            .border(1.dp, DiamondProColors.BorderLight, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (logoUrl.isNotBlank()) {
            AsyncImage(
                model = logoUrl,
                contentDescription = name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(2.dp)
            )
        } else {
            Text(
                text = initials,
                color = DiamondProColors.NeonCyan,
                fontSize = (size.value * 0.38f).sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
private fun SportsMatchDetailPane(
    match: SportsMatchItem,
    detail: SportsMatchDetail?,
    isLoadingDetail: Boolean,
    displayedChannels: List<MatchedSportsChannel>,
    channelFilterQuery: String,
    onChannelFilterChange: (String) -> Unit,
    activeTab: MatchDetailSubTab,
    onSelectTab: (MatchDetailSubTab) -> Unit,
    onWatchChannel: (ChannelEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(DiamondProColors.SurfaceCard)
            .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(16.dp))
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Scoreboard Banner Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(DiamondProColors.BgMidnight.copy(alpha = 0.75f))
                .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(14.dp))
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val venueTxt = detail?.venueFull?.takeIf { it.isNotBlank() } ?: match.venueName
            Text(
                text = listOf(match.leagueName, venueTxt).filter { it.isNotBlank() }.joinToString(" · "),
                color = DiamondProColors.TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TeamCrestAvatar(name = match.homeTeam, logoUrl = match.homeLogoUrl, size = 48.dp)
                    Text(
                        text = match.homeTeam,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (match.homeRecord.isNotBlank()) {
                        Text(match.homeRecord, color = DiamondProColors.TextMuted, fontSize = 10.sp)
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 12.dp)
                ) {
                    val hasScores = match.homeScore.isNotBlank() || match.awayScore.isNotBlank()
                    Text(
                        text = if (hasScores) "${match.homeScore.ifBlank { "0" }}  -  ${match.awayScore.ifBlank { "0" }}" else "VS",
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (match.isLive) DiamondProColors.CrimsonDark
                                else if (match.isFinished) DiamondProColors.EmeraldTint
                                else DiamondProColors.BgDeepPanel
                            )
                            .border(
                                1.dp,
                                if (match.isLive) Color.Transparent
                                else if (match.isFinished) DiamondProColors.EmeraldBorder
                                else DiamondProColors.BorderLight,
                                RoundedCornerShape(6.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (match.isLive) "LIVE · ${match.statusDetail}" else match.statusDetail,
                            color = if (match.isLive) Color.White else if (match.isFinished) DiamondProColors.Emerald else DiamondProColors.NeonCyan,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TeamCrestAvatar(name = match.awayTeam, logoUrl = match.awayLogoUrl, size = 48.dp)
                    Text(
                        text = match.awayTeam,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (match.awayRecord.isNotBlank()) {
                        Text(match.awayRecord, color = DiamondProColors.TextMuted, fontSize = 10.sp)
                    }
                }
            }

            // Key Scoring / Highlight Lines
            val highlights = (detail?.eventsSummary.orEmpty().ifEmpty { match.keyHighlights }).take(4)
            if (highlights.isNotEmpty()) {
                HorizontalDivider(color = DiamondProColors.BorderSubtle.copy(alpha = 0.6f))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    highlights.forEach { hl ->
                        Text(
                            text = hl,
                            color = DiamondProColors.TextSecondary,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 2. Detail Sub-Tabs (Channels & Info vs Stats)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MatchDetailSubTab.entries.forEach { tab ->
                val selected = activeTab == tab
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (selected) DiamondProColors.CrimsonDark else DiamondProColors.BgMidnight)
                        .border(1.dp, if (selected) Color.Transparent else DiamondProColors.BorderSubtle, RoundedCornerShape(99.dp))
                        .tvFocusableClickable(shape = RoundedCornerShape(99.dp)) { onSelectTab(tab) }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = tr(tab.labelEn, tab.labelFr),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            if (isLoadingDetail) {
                CircularProgressIndicator(
                    color = DiamondProColors.NeonCyan,
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp
                )
            }
        }

        if (activeTab == MatchDetailSubTab.CHANNELS) {
            // Listed Broadcasters Metadata Line
            val broadcasters = (detail?.broadcasters.orEmpty() + match.listedBroadcasters).distinct()
            if (broadcasters.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(DiamondProColors.BgMidnight.copy(alpha = 0.6f))
                        .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Tv, contentDescription = null, tint = DiamondProColors.NeonCyan, modifier = Modifier.size(16.dp))
                    Text(
                        text = "${tr("Official TV:", "Diffuseurs TV :")} ${broadcasters.joinToString(" · ")}",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // ALL PLAYLIST CHANNELS SHOWING THIS MATCH
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tr(
                        "Playlist Channels Having This Match (${displayedChannels.size})",
                        "Chaînes de votre playlist pour ce match (${displayedChannels.size})"
                    ),
                    color = DiamondProColors.NeonCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            DiamondSearchBar(
                query = channelFilterQuery,
                onQueryChange = onChannelFilterChange,
                placeholder = tr("Search any channel (beIN, Sky, DAZN, Canal...)...", "Chercher une chaîne (beIN, Canal, DAZN, RMC...)..."),
                modifier = Modifier.fillMaxWidth(),
                height = 38.dp
            )

            if (displayedChannels.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(DiamondProColors.BgMidnight.copy(alpha = 0.5f))
                        .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(12.dp))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tr(
                            "No automatic channel match found. Type a channel name above (e.g. beIN, Sky, DAZN, Canal) to search your full playlist.",
                            "Aucune correspondance automatique trouvée. Tapez un nom de chaîne ci-dessus (ex: beIN, Canal, DAZN, Sky) pour chercher dans votre playlist."
                        ),
                        color = DiamondProColors.TextSecondary,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    displayedChannels.forEach { matched ->
                        MatchedSportsChannelRow(
                            matched = matched,
                            onWatch = { onWatchChannel(matched.channel) }
                        )
                    }
                }
            }
        } else {
            // Match Stats Tab (Dual comparison bars like screenshot)
            val statsList = detail?.stats.orEmpty()
            if (statsList.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(DiamondProColors.BgMidnight.copy(alpha = 0.5f))
                        .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(12.dp))
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tr(
                            "Detailed live statistics appear once the match starts or when available from the feed.",
                            "Les statistiques détaillées s'affichent dès le coup d'envoi ou lorsqu'elles sont disponibles."
                        ),
                        color = DiamondProColors.TextSecondary,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    statsList.forEach { row ->
                        SportsStatComparisonBar(row = row)
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchedSportsChannelRow(
    matched: MatchedSportsChannel,
    onWatch: () -> Unit
) {
    val ch = matched.channel
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(DiamondProColors.BgMidnight.copy(alpha = 0.7f))
            .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(12.dp))
            .tvFocusableClickable(shape = RoundedCornerShape(12.dp), onClick = onWatch)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(DiamondProColors.SurfaceCard)
                .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (ch.logoUrl.isNotBlank()) {
                AsyncImage(
                    model = ch.logoUrl,
                    contentDescription = ch.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(3.dp)
                )
            } else {
                Icon(Icons.Rounded.Tv, contentDescription = null, tint = DiamondProColors.NeonCyan, modifier = Modifier.size(18.dp))
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = ch.name,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (matched.epgProgramTitle.isNotBlank()) {
                    "${matched.matchReason} · ${matched.epgProgramTitle}"
                } else {
                    matched.matchReason
                },
                color = if (matched.matchReason.startsWith("EPG")) DiamondProColors.Emerald else DiamondProColors.TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(DiamondProColors.CrimsonDark)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
            Text(tr("Watch", "Regarder"), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SportsStatComparisonBar(row: SportsStatRow) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(row.homeValue, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(row.label, color = DiamondProColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Text(row.awayValue, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(DiamondProColors.BgMidnight),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .weight(row.homeFraction.coerceIn(0.05f, 0.95f))
                    .background(DiamondProColors.NeonCyan)
            )
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .weight((1f - row.homeFraction).coerceIn(0.05f, 0.95f))
                    .background(DiamondProColors.CrimsonDark)
            )
        }
    }
}
