package com.diamondplus.player.ui.sports

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.diamondplus.player.data.local.CategoryEntity
import com.diamondplus.player.data.local.ChannelEntity
import com.diamondplus.player.data.local.EpgProgramEntity
import com.diamondplus.player.data.local.SavedPlaylistConfig
import com.diamondplus.player.data.remote.AudioLanguagePriority
import com.diamondplus.player.data.remote.MatchedSportsChannel
import com.diamondplus.player.data.remote.SportCategory
import com.diamondplus.player.data.remote.SportsDayOption
import com.diamondplus.player.data.remote.SportsLeagueSummary
import com.diamondplus.player.data.remote.SportsManager
import com.diamondplus.player.data.remote.SportsMatchDetail
import com.diamondplus.player.data.remote.SportsMatchItem
import com.diamondplus.player.data.remote.SportsStatRow
import com.diamondplus.player.ui.theme.DeviceLayoutClass
import com.diamondplus.player.ui.theme.DiamondProColors
import com.diamondplus.player.ui.theme.DiamondProLogo
import com.diamondplus.player.ui.theme.DiamondSearchBar
import com.diamondplus.player.ui.theme.ImmersiveDialogBars
import com.diamondplus.player.ui.theme.rememberDeviceLayoutClass
import com.diamondplus.player.ui.theme.rememberIsShortHeightPhone
import com.diamondplus.player.ui.theme.tr
import com.diamondplus.player.ui.theme.tvFocusableClickable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

private enum class SportsTabFilter(val labelEn: String, val labelFr: String) {
    ALL("All Matches", "Tous"),
    LIVE("Live Now", "En Direct"),
    FAVORITES("My Favorites", "Mes Favoris"),
    FOOTBALL("Football", "Football"),
    NBA("NBA", "NBA"),
    TENNIS("Tennis", "Tennis"),
    COMBAT("Boxing & UFC", "Boxe & UFC"),
    US_PRO("NFL & NHL", "NFL & NHL")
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
    activePlaylist: SavedPlaylistConfig? = null,
    favoriteTeams: Set<String> = emptySet(),
    favoriteLeagues: Set<String> = emptySet(),
    onToggleFavoriteTeam: (String) -> Unit = {},
    onToggleFavoriteLeague: (String) -> Unit = {},
    onWatchChannel: (ChannelEntity) -> Unit,
    onOpenMultiScreenWithChannels: (List<ChannelEntity>) -> Unit,
    onBack: () -> Unit
) {
    val layoutClass = rememberDeviceLayoutClass()
    val isCompact = layoutClass == DeviceLayoutClass.COMPACT_PORTRAIT
    val isShortHeight = rememberIsShortHeightPhone()

    val calendarDays = remember { sportsManager.buildCalendarDays(daysBefore = 3, daysAfter = 5) }
    var selectedDay by remember {
        mutableStateOf(calendarDays.firstOrNull { it.offsetDays == 0 } ?: calendarDays.first())
    }

    var activeFilter by remember { mutableStateOf(SportsTabFilter.ALL) }
    var selectedLeagueFilter by remember { mutableStateOf<String?>(null) } // null = All Leagues
    var searchQuery by remember { mutableStateOf("") }
    var leagueSearchQuery by remember { mutableStateOf("") }
    var channelFilterQuery by remember { mutableStateOf("") }
    var refreshNonce by remember { mutableIntStateOf(0) }
    var showMobileLeaguesModal by remember { mutableStateOf(false) }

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
        when {
            showMobileLeaguesModal -> showMobileLeaguesModal = false
            isCompact && mobileShowDetail -> mobileShowDetail = false
            else -> onBack()
        }
    }

    // Fetch ALL matches for the chosen calendar day
    LaunchedEffect(selectedDay.espnDateParam, refreshNonce) {
        isLoadingMatches = true
        val loaded = runCatching {
            sportsManager.fetchMatchesForDate(
                espnDateParam = selectedDay.espnDateParam,
                isToday = selectedDay.offsetDays == 0
            )
        }.getOrDefault(emptyList())
        matches = loaded

        // Reset league selection if that league has zero matches on the newly picked day
        if (selectedLeagueFilter != null && loaded.none { it.leagueName == selectedLeagueFilter }) {
            selectedLeagueFilter = null
        }

        // Pre-compute top matched channel for visible cards
        val previewMap = HashMap<String, MatchedSportsChannel>()
        if (allChannels.isNotEmpty()) {
            val priorityCards = loaded.filter {
                it.isLive || it.homeTeam in favoriteTeams || it.awayTeam in favoriteTeams || it.leagueName in favoriteLeagues
            } + loaded.filterNot { it.isLive }
            for (m in priorityCards.distinctBy { it.id }.take(55)) {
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

    // Fetch rich match stats + strictly verified EPG Guide & PPV channels (sorted EN -> AR -> FR -> ES)
    LaunchedEffect(selectedMatch?.id, allChannels.size, epgPrograms.size, activePlaylist?.id) {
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
                    epgPrograms = epgPrograms,
                    activePlaylist = activePlaylist,
                    allowLiveEpgProbe = true
                )
            }.getOrDefault(emptyList())
        }
        isLoadingDetail = false
    }

    val liveCount = remember(matches) { matches.count { it.isLive } }
    val favoritesMatchCount = remember(matches, favoriteTeams, favoriteLeagues) {
        matches.count { m ->
            m.homeTeam in favoriteTeams || m.awayTeam in favoriteTeams || m.leagueName in favoriteLeagues
        }
    }

    // Build sorted Leagues List (Favorite Leagues pinned at top, then Live/Count)
    val allLeaguesSummary = remember(matches, favoriteLeagues, activeFilter, leagueSearchQuery) {
        val sportFiltered = when (activeFilter) {
            SportsTabFilter.FOOTBALL -> matches.filter { it.sportCategory == SportCategory.FOOTBALL }
            SportsTabFilter.NBA -> matches.filter { it.sportCategory == SportCategory.NBA }
            SportsTabFilter.TENNIS -> matches.filter { it.sportCategory == SportCategory.TENNIS }
            SportsTabFilter.COMBAT -> matches.filter { it.sportCategory == SportCategory.COMBAT }
            SportsTabFilter.US_PRO -> matches.filter { it.sportCategory == SportCategory.US_PRO }
            SportsTabFilter.LIVE -> matches.filter { it.isLive }
            else -> matches
        }
        val q = leagueSearchQuery.trim().lowercase()
        sportsManager.extractLeaguesSummary(sportFiltered)
            .filter { q.isEmpty() || it.leagueName.lowercase().contains(q) }
            .sortedWith(
                compareByDescending<SportsLeagueSummary> { it.leagueName in favoriteLeagues }
                    .thenByDescending { it.liveCount }
                    .thenByDescending { it.matchCount }
                    .thenBy { it.leagueName }
            )
    }

    val filteredMatches = remember(matches, activeFilter, selectedLeagueFilter, searchQuery, favoriteTeams, favoriteLeagues) {
        val q = searchQuery.trim().lowercase()
        matches.filter { m ->
            val tabOk = when (activeFilter) {
                SportsTabFilter.ALL -> true
                SportsTabFilter.LIVE -> m.isLive
                SportsTabFilter.FAVORITES ->
                    m.homeTeam in favoriteTeams || m.awayTeam in favoriteTeams || m.leagueName in favoriteLeagues
                SportsTabFilter.FOOTBALL -> m.sportCategory == SportCategory.FOOTBALL
                SportsTabFilter.NBA -> m.sportCategory == SportCategory.NBA
                SportsTabFilter.TENNIS -> m.sportCategory == SportCategory.TENNIS
                SportsTabFilter.COMBAT -> m.sportCategory == SportCategory.COMBAT
                SportsTabFilter.US_PRO -> m.sportCategory == SportCategory.US_PRO
            }
            val leagueOk = selectedLeagueFilter == null || m.leagueName == selectedLeagueFilter
            val searchOk = q.isEmpty() ||
                m.homeTeam.lowercase().contains(q) ||
                m.awayTeam.lowercase().contains(q) ||
                m.leagueName.lowercase().contains(q) ||
                m.listedBroadcasters.any { it.lowercase().contains(q) }
            tabOk && leagueOk && searchOk
        }.sortedWith(
            compareByDescending<SportsMatchItem> {
                it.homeTeam in favoriteTeams || it.awayTeam in favoriteTeams || it.leagueName in favoriteLeagues
            }
                .thenBy { when (it.statusState) { "in" -> 0; "pre" -> 1; else -> 2 } }
                .thenBy { it.startTimeUtcMs }
        )
    }

    LaunchedEffect(filteredMatches) {
        val cur = selectedMatch
        if (filteredMatches.isNotEmpty() && (cur == null || filteredMatches.none { it.id == cur.id })) {
            selectedMatch = filteredMatches.firstOrNull { it.isLive } ?: filteredMatches.first()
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
                .map { ch ->
                    val catName = categories.firstOrNull { c -> c.id == ch.categoryId }?.name.orEmpty()
                    MatchedSportsChannel(
                        channel = ch,
                        matchReason = "Playlist Search",
                        epgProgramTitle = ch.currentProgramTitle,
                        audioLanguage = sportsManager.detectAudioLanguage(ch.name, catName),
                        isPpv = "ppv" in ch.name.lowercase() || "ppv" in catName.lowercase()
                    )
                }
                .sortedBy { it.audioLanguage.rank }
                .toList()
            filteredMatched + extraFromAll
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DiamondProColors.BgMidnight)
    ) {
        // Top Header + Sport Filters + Calendar Days Strip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(DiamondProColors.BgDeepPanel)
                .border(BorderStroke(1.dp, DiamondProColors.BorderSubtle.copy(alpha = 0.6f)))
                .padding(horizontal = if (isCompact) 12.dp else 18.dp, vertical = if (isShortHeight) 8.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    height = 38.dp
                )

                if (isCompact) {
                    Row(
                        modifier = Modifier
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(DiamondProColors.SurfaceCard)
                            .border(1.dp, DiamondProColors.GoldBorder, RoundedCornerShape(10.dp))
                            .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) { showMobileLeaguesModal = true }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.EmojiEvents, contentDescription = "Leagues", tint = DiamondProColors.NeonCyan, modifier = Modifier.size(16.dp))
                        Text(
                            text = selectedLeagueFilter?.take(10) ?: tr("Leagues", "Ligues"),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(DiamondProColors.SurfaceCard)
                        .border(1.dp, DiamondProColors.GoldBorder.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                        .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) { refreshNonce++ },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = tr("Refresh", "Actualiser"), tint = DiamondProColors.NeonCyan, modifier = Modifier.size(18.dp))
                }
            }

            // Sport Category Tabs + My Favorites
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SportsTabFilter.entries.forEach { tab ->
                    val isSelected = activeFilter == tab
                    val labelBase = tr(tab.labelEn, tab.labelFr)
                    val label = when (tab) {
                        SportsTabFilter.ALL -> "$labelBase (${matches.size})"
                        SportsTabFilter.LIVE -> if (liveCount > 0) "$labelBase ($liveCount)" else labelBase
                        SportsTabFilter.FAVORITES -> if (favoritesMatchCount > 0) "$labelBase ($favoritesMatchCount)" else labelBase
                        else -> labelBase
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(
                                when {
                                    isSelected && tab == SportsTabFilter.LIVE -> DiamondProColors.CrimsonDark
                                    isSelected && tab == SportsTabFilter.FAVORITES -> Color(0xFFF59E0B)
                                    isSelected -> DiamondProColors.NeonCyan
                                    else -> DiamondProColors.SurfaceCard
                                }
                            )
                            .border(
                                width = 1.dp,
                                color = if (isSelected) Color.Transparent else DiamondProColors.BorderSubtle,
                                shape = RoundedCornerShape(99.dp)
                            )
                            .tvFocusableClickable(shape = RoundedCornerShape(99.dp)) {
                                if (activeFilter != tab) {
                                    activeFilter = tab
                                    selectedLeagueFilter = null
                                }
                                if (isCompact) mobileShowDetail = false
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = when (tab) {
                                SportsTabFilter.ALL -> Icons.Rounded.Event
                                SportsTabFilter.LIVE -> Icons.Rounded.Sensors
                                SportsTabFilter.FAVORITES -> Icons.Rounded.Star
                                SportsTabFilter.FOOTBALL -> Icons.Rounded.SportsSoccer
                                SportsTabFilter.NBA -> Icons.Rounded.SportsBasketball
                                SportsTabFilter.TENNIS -> Icons.Rounded.SportsTennis
                                SportsTabFilter.COMBAT -> Icons.Rounded.SportsMma
                                SportsTabFilter.US_PRO -> Icons.Rounded.SportsFootball
                            },
                            contentDescription = null,
                            tint = when {
                                isSelected && tab == SportsTabFilter.LIVE -> Color.White
                                isSelected -> Color(0xFF070B14)
                                tab == SportsTabFilter.FAVORITES -> Color(0xFFFBBF24)
                                else -> DiamondProColors.TextSecondary
                            },
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = label,
                            color = when {
                                isSelected && tab == SportsTabFilter.LIVE -> Color.White
                                isSelected -> Color(0xFF070B14)
                                else -> Color.White
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            // Calendar Days Selector (-3 days .. Today .. +5 days)
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(calendarDays, key = { it.espnDateParam }) { dayOpt ->
                    val isDaySelected = dayOpt.espnDateParam == selectedDay.espnDateParam
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isDaySelected) Color(0xFF13203A) else DiamondProColors.BgMidnight)
                            .border(
                                width = if (isDaySelected) 1.5.dp else 1.dp,
                                color = if (isDaySelected) DiamondProColors.NeonCyan else DiamondProColors.BorderSubtle,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) {
                                selectedDay = dayOpt
                                if (isCompact) mobileShowDetail = false
                            }
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = when (dayOpt.offsetDays) {
                                -1 -> tr("Yesterday", "Hier")
                                0 -> tr("Today", "Aujourd'hui")
                                1 -> tr("Tomorrow", "Demain")
                                else -> dayOpt.dayShort
                            },
                            color = if (isDaySelected) DiamondProColors.NeonCyan else Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = dayOpt.dateShort,
                            color = if (isDaySelected) Color.White else DiamondProColors.TextMuted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // Main Body: Mobile Compact OR 3-Column TV/Tablet (Leagues | Matches | Match Detail & Channels)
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
                    favoriteTeams = favoriteTeams,
                    favoriteLeagues = favoriteLeagues,
                    onToggleFavoriteTeam = onToggleFavoriteTeam,
                    onToggleFavoriteLeague = onToggleFavoriteLeague,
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
                    favoriteTeams = favoriteTeams,
                    favoriteLeagues = favoriteLeagues,
                    onToggleFavoriteTeam = onToggleFavoriteTeam,
                    onToggleFavoriteLeague = onToggleFavoriteLeague,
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
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // COLUMN 1: LEAGUES DIRECTORY + FAVORITE LEAGUES
                SportsLeaguesColumnPane(
                    leagues = allLeaguesSummary,
                    totalMatchesCount = matches.size,
                    selectedLeague = selectedLeagueFilter,
                    isFavoritesTabActive = activeFilter == SportsTabFilter.FAVORITES,
                    favoriteLeagues = favoriteLeagues,
                    favoriteTeamsCount = favoriteTeams.size,
                    leagueSearchQuery = leagueSearchQuery,
                    onLeagueSearchChange = { leagueSearchQuery = it },
                    onSelectAllLeagues = {
                        selectedLeagueFilter = null
                        if (activeFilter == SportsTabFilter.FAVORITES) activeFilter = SportsTabFilter.ALL
                    },
                    onSelectFavoritesFilter = {
                        selectedLeagueFilter = null
                        activeFilter = SportsTabFilter.FAVORITES
                    },
                    onSelectLeague = { lgName ->
                        if (activeFilter == SportsTabFilter.FAVORITES) activeFilter = SportsTabFilter.ALL
                        selectedLeagueFilter = lgName
                    },
                    onToggleFavoriteLeague = onToggleFavoriteLeague,
                    modifier = Modifier.weight(0.24f).fillMaxHeight()
                )

                // COLUMN 2: ALL MATCHES FOR SELECTED DAY / LEAGUE
                SportsMatchesListPane(
                    matches = filteredMatches,
                    isLoading = isLoadingMatches,
                    selectedMatchId = selectedMatch?.id,
                    bestChannelByMatchId = bestChannelByMatchId,
                    liveMultiscreenChannels = liveMultiscreenChannels,
                    favoriteTeams = favoriteTeams,
                    favoriteLeagues = favoriteLeagues,
                    onToggleFavoriteTeam = onToggleFavoriteTeam,
                    onToggleFavoriteLeague = onToggleFavoriteLeague,
                    onSelectMatch = { m -> selectedMatch = m },
                    onWatchChannel = onWatchChannel,
                    onOpenMultiScreen = { onOpenMultiScreenWithChannels(liveMultiscreenChannels) },
                    onRefresh = { refreshNonce++ },
                    modifier = Modifier.weight(0.35f).fillMaxHeight()
                )

                // COLUMN 3: MATCH DETAIL + ALL CHANNELS BROADCASTING THIS MATCH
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
                        favoriteTeams = favoriteTeams,
                        favoriteLeagues = favoriteLeagues,
                        onToggleFavoriteTeam = onToggleFavoriteTeam,
                        onToggleFavoriteLeague = onToggleFavoriteLeague,
                        onWatchChannel = onWatchChannel,
                        modifier = Modifier.weight(0.41f).fillMaxHeight()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .weight(0.41f)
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

    // Mobile Leagues Drawer Modal
    if (showMobileLeaguesModal) {
        Dialog(onDismissRequest = { showMobileLeaguesModal = false }) {
            ImmersiveDialogBars()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.82f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(DiamondProColors.BgDeepPanel)
                    .border(1.dp, DiamondProColors.GoldBorder, RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("Leagues & Favorites", "Ligues & Favoris"),
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    IconButton(onClick = { showMobileLeaguesModal = false }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
                SportsLeaguesColumnPane(
                    leagues = allLeaguesSummary,
                    totalMatchesCount = matches.size,
                    selectedLeague = selectedLeagueFilter,
                    isFavoritesTabActive = activeFilter == SportsTabFilter.FAVORITES,
                    favoriteLeagues = favoriteLeagues,
                    favoriteTeamsCount = favoriteTeams.size,
                    leagueSearchQuery = leagueSearchQuery,
                    onLeagueSearchChange = { leagueSearchQuery = it },
                    onSelectAllLeagues = {
                        selectedLeagueFilter = null
                        if (activeFilter == SportsTabFilter.FAVORITES) activeFilter = SportsTabFilter.ALL
                        showMobileLeaguesModal = false
                    },
                    onSelectFavoritesFilter = {
                        selectedLeagueFilter = null
                        activeFilter = SportsTabFilter.FAVORITES
                        showMobileLeaguesModal = false
                    },
                    onSelectLeague = { lgName ->
                        if (activeFilter == SportsTabFilter.FAVORITES) activeFilter = SportsTabFilter.ALL
                        selectedLeagueFilter = lgName
                        showMobileLeaguesModal = false
                    },
                    onToggleFavoriteLeague = onToggleFavoriteLeague,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun SportsLeaguesColumnPane(
    leagues: List<SportsLeagueSummary>,
    totalMatchesCount: Int,
    selectedLeague: String?,
    isFavoritesTabActive: Boolean,
    favoriteLeagues: Set<String>,
    favoriteTeamsCount: Int,
    leagueSearchQuery: String,
    onLeagueSearchChange: (String) -> Unit,
    onSelectAllLeagues: () -> Unit,
    onSelectFavoritesFilter: () -> Unit,
    onSelectLeague: (String) -> Unit,
    onToggleFavoriteLeague: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(DiamondProColors.SurfaceCard)
            .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(16.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = tr("LEAGUES (${leagues.size})", "LIGUES (${leagues.size})"),
            color = DiamondProColors.NeonCyan,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.sp
        )

        DiamondSearchBar(
            query = leagueSearchQuery,
            onQueryChange = onLeagueSearchChange,
            placeholder = tr("Filter league...", "Filtrer ligue..."),
            modifier = Modifier.fillMaxWidth(),
            height = 36.dp
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            contentPadding = PaddingValues(bottom = 8.dp)
        ) {
            item(key = "ALL_LEAGUES") {
                val selected = selectedLeague == null && !isFavoritesTabActive
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) Color(0xFF13203A) else DiamondProColors.BgMidnight)
                        .border(1.dp, if (selected) DiamondProColors.NeonCyan else DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
                        .tvFocusableClickable(shape = RoundedCornerShape(10.dp), onClick = onSelectAllLeagues)
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("All Leagues", "Toutes les Ligues"),
                        color = if (selected) DiamondProColors.NeonCyan else Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = totalMatchesCount.toString(),
                        color = DiamondProColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            item(key = "FAV_LEAGUES_TEAMS") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isFavoritesTabActive) Color(0xFF2B210B) else DiamondProColors.BgMidnight)
                        .border(1.dp, if (isFavoritesTabActive) Color(0xFFFBBF24) else DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
                        .tvFocusableClickable(shape = RoundedCornerShape(10.dp), onClick = onSelectFavoritesFilter)
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Star, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(14.dp))
                        Text(
                            text = tr("My Favorites", "Mes Favoris"),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "${favoriteLeagues.size}L / ${favoriteTeamsCount}T",
                        color = Color(0xFFFBBF24),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            items(leagues, key = { it.leagueKey }) { lg ->
                val isSelected = selectedLeague == lg.leagueName && !isFavoritesTabActive
                val isFavLeague = lg.leagueName in favoriteLeagues
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) Color(0xFF13203A) else DiamondProColors.BgMidnight.copy(alpha = 0.7f))
                        .border(1.dp, if (isSelected) DiamondProColors.NeonCyan else DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
                        .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) { onSelectLeague(lg.leagueName) }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .tvFocusableClickable(shape = CircleShape) { onToggleFavoriteLeague(lg.leagueName) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isFavLeague) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = "Favorite League",
                            tint = if (isFavLeague) Color(0xFFFBBF24) else DiamondProColors.TextMuted,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    Text(
                        text = lg.leagueName,
                        color = if (isSelected) DiamondProColors.NeonCyan else Color.White,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected || isFavLeague) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Text(
                        text = if (lg.liveCount > 0) "${lg.liveCount}•${lg.matchCount}" else lg.matchCount.toString(),
                        color = if (lg.liveCount > 0) Color(0xFFFDA4AF) else DiamondProColors.TextMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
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
    favoriteTeams: Set<String>,
    favoriteLeagues: Set<String>,
    onToggleFavoriteTeam: (String) -> Unit,
    onToggleFavoriteLeague: (String) -> Unit,
    onSelectMatch: (SportsMatchItem) -> Unit,
    onWatchChannel: (ChannelEntity) -> Unit,
    onOpenMultiScreen: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (liveMultiscreenChannels.size >= 2) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(DiamondProColors.SurfaceCard)
                    .border(1.dp, DiamondProColors.NeonPurple.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .tvFocusableClickable(shape = RoundedCornerShape(12.dp), onClick = onOpenMultiScreen)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.GridView, contentDescription = null, tint = DiamondProColors.NeonCyan, modifier = Modifier.size(18.dp))
                    Text(
                        text = tr(
                            "Watch ${liveMultiscreenChannels.size} Live in Multi-Screen",
                            "Voir ${liveMultiscreenChannels.size} matchs en Multi-Écran"
                        ),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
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
                        text = tr("Loading all matches & leagues...", "Chargement de tous les matchs et ligues..."),
                        color = DiamondProColors.TextSecondary,
                        fontSize = 12.sp,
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
                        text = tr("No matches found for this filter or date.", "Aucun match trouvé pour ce filtre ou cette date."),
                        color = DiamondProColors.TextSecondary,
                        fontSize = 12.sp,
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
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(matches, key = { it.id }) { match ->
                    val isSelected = match.id == selectedMatchId
                    val bestCh = bestChannelByMatchId[match.id]
                    SportsMatchListCard(
                        match = match,
                        isSelected = isSelected,
                        bestChannel = bestCh,
                        isLeagueFav = match.leagueName in favoriteLeagues,
                        isHomeFav = match.homeTeam in favoriteTeams,
                        isAwayFav = match.awayTeam in favoriteTeams,
                        onToggleLeagueFav = { onToggleFavoriteLeague(match.leagueName) },
                        onToggleHomeFav = { onToggleFavoriteTeam(match.homeTeam) },
                        onToggleAwayFav = { onToggleFavoriteTeam(match.awayTeam) },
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
    isLeagueFav: Boolean,
    isHomeFav: Boolean,
    isAwayFav: Boolean,
    onToggleLeagueFav: () -> Unit,
    onToggleHomeFav: () -> Unit,
    onToggleAwayFav: () -> Unit,
    onSelect: () -> Unit,
    onWatchBest: () -> Unit
) {
    val cardShape = RoundedCornerShape(14.dp)
    val isAnyFav = isLeagueFav || isHomeFav || isAwayFav
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(if (isSelected) Color(0xFF13203A) else DiamondProColors.SurfaceCard)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = when {
                    isSelected -> DiamondProColors.NeonCyan
                    isAnyFav -> Color(0x88FBBF24)
                    else -> DiamondProColors.BorderSubtle
                },
                shape = cardShape
            )
            .tvFocusableClickable(shape = cardShape, onClick = onSelect)
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        // League & Star & Status Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.weight(1f).padding(end = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .tvFocusableClickable(shape = CircleShape, onClick = onToggleLeagueFav),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isLeagueFav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = "Favorite League",
                        tint = if (isLeagueFav) Color(0xFFFBBF24) else DiamondProColors.TextMuted,
                        modifier = Modifier.size(13.dp)
                    )
                }
                Text(
                    text = match.leagueName,
                    color = if (isLeagueFav) Color(0xFFFDE68A) else DiamondProColors.TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (match.isLive) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(DiamondProColors.CrimsonDark)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text("LIVE", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
                Text(
                    text = match.statusDetail,
                    color = if (match.isLive) Color(0xFFFDA4AF) else if (match.isFinished) DiamondProColors.Emerald else DiamondProColors.NeonCyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Teams + Score Rows with favorite star toggle
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            TeamScoreLine(
                name = match.homeTeam,
                logoUrl = match.homeLogoUrl,
                score = match.homeScore,
                isFavorite = isHomeFav,
                onToggleFavorite = onToggleHomeFav,
                isWinnerHighlight = match.isLive || match.isFinished
            )
            TeamScoreLine(
                name = match.awayTeam,
                logoUrl = match.awayLogoUrl,
                score = match.awayScore,
                isFavorite = isAwayFav,
                onToggleFavorite = onToggleAwayFav,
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
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(DiamondProColors.CrimsonDark)
                        .tvFocusableClickable(shape = RoundedCornerShape(7.dp), onClick = onWatchBest)
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                    Text(tr("Watch", "Voir"), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                val tvPrefix = tr("TV:", "TV :")
                val tapForChannelsFallback = tr("Tap for channels & results", "Voir chaînes et résultats")
                Text(
                    text = match.listedBroadcasters.firstOrNull()?.let { "$tvPrefix $it" }
                        ?: tapForChannelsFallback,
                    color = DiamondProColors.TextMuted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Text(
                    text = tr("Channels →", "Chaînes →"),
                    color = Color.White,
                    fontSize = 10.sp,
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
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    isWinnerHighlight: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f).padding(end = 6.dp)
        ) {
            TeamCrestAvatar(name = name, logoUrl = logoUrl, size = 22.dp)
            Text(
                text = name,
                color = if (isFavorite) Color(0xFFFDE68A) else Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .tvFocusableClickable(shape = CircleShape, onClick = onToggleFavorite),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = "Favorite Team",
                    tint = if (isFavorite) Color(0xFFFBBF24) else DiamondProColors.TextMuted.copy(alpha = 0.7f),
                    modifier = Modifier.size(13.dp)
                )
            }
        }
        Text(
            text = score.ifBlank { "-" },
            color = if (isWinnerHighlight && score.isNotBlank()) Color.White else DiamondProColors.TextMuted,
            fontSize = 15.sp,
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
    favoriteTeams: Set<String>,
    favoriteLeagues: Set<String>,
    onToggleFavoriteTeam: (String) -> Unit,
    onToggleFavoriteLeague: (String) -> Unit,
    onWatchChannel: (ChannelEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val isLeagueFav = match.leagueName in favoriteLeagues
    val isHomeFav = match.homeTeam in favoriteTeams
    val isAwayFav = match.awayTeam in favoriteTeams

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(DiamondProColors.SurfaceCard)
            .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(16.dp))
            .verticalScroll(scrollState)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Scoreboard Banner Header with League & Team Favorite Buttons
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(DiamondProColors.BgMidnight.copy(alpha = 0.75f))
                .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(14.dp))
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val venueTxt = detail?.venueFull?.takeIf { it.isNotBlank() } ?: match.venueName
                Text(
                    text = listOf(match.leagueName, venueTxt).filter { it.isNotBlank() }.joinToString(" · "),
                    color = DiamondProColors.TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(6.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (isLeagueFav) Color(0x33FBBF24) else DiamondProColors.SurfaceCard)
                        .border(1.dp, if (isLeagueFav) Color(0xFFFBBF24) else DiamondProColors.BorderSubtle, RoundedCornerShape(99.dp))
                        .tvFocusableClickable(shape = RoundedCornerShape(99.dp)) { onToggleFavoriteLeague(match.leagueName) }
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = if (isLeagueFav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = "Favorite League",
                        tint = if (isLeagueFav) Color(0xFFFBBF24) else DiamondProColors.TextMuted,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = tr("League", "Ligue"),
                        color = if (isLeagueFav) Color(0xFFFDE68A) else DiamondProColors.TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    TeamCrestAvatar(name = match.homeTeam, logoUrl = match.homeLogoUrl, size = 44.dp)
                    Text(
                        text = match.homeTeam,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (isHomeFav) Color(0x33FBBF24) else DiamondProColors.SurfaceCard)
                            .border(1.dp, if (isHomeFav) Color(0xFFFBBF24) else DiamondProColors.BorderSubtle, RoundedCornerShape(99.dp))
                            .tvFocusableClickable(shape = RoundedCornerShape(99.dp)) { onToggleFavoriteTeam(match.homeTeam) }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = if (isHomeFav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = "Favorite Team",
                            tint = if (isHomeFav) Color(0xFFFBBF24) else DiamondProColors.TextMuted,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (isHomeFav) tr("Following", "Suivi") else tr("Follow", "Suivre"),
                            color = if (isHomeFav) Color(0xFFFDE68A) else DiamondProColors.TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 10.dp)
                ) {
                    val hasScores = match.homeScore.isNotBlank() || match.awayScore.isNotBlank()
                    Text(
                        text = if (hasScores) "${match.homeScore.ifBlank { "0" }} - ${match.awayScore.ifBlank { "0" }}" else "VS",
                        color = Color.White,
                        fontSize = 24.sp,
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
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    TeamCrestAvatar(name = match.awayTeam, logoUrl = match.awayLogoUrl, size = 44.dp)
                    Text(
                        text = match.awayTeam,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (isAwayFav) Color(0x33FBBF24) else DiamondProColors.SurfaceCard)
                            .border(1.dp, if (isAwayFav) Color(0xFFFBBF24) else DiamondProColors.BorderSubtle, RoundedCornerShape(99.dp))
                            .tvFocusableClickable(shape = RoundedCornerShape(99.dp)) { onToggleFavoriteTeam(match.awayTeam) }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = if (isAwayFav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = "Favorite Team",
                            tint = if (isAwayFav) Color(0xFFFBBF24) else DiamondProColors.TextMuted,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (isAwayFav) tr("Following", "Suivi") else tr("Follow", "Suivre"),
                            color = if (isAwayFav) Color(0xFFFDE68A) else DiamondProColors.TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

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
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = tr(
                        "Verified EPG Guide & PPV Channels (${displayedChannels.size})",
                        "Chaînes vérifiées Guide EPG & PPV (${displayedChannels.size})"
                    ),
                    color = DiamondProColors.NeonCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = if (isLoadingDetail) {
                        tr("Scanning TV Guide (EPG) & PPV channels...", "Analyse du Guide TV (EPG) et des chaînes PPV...")
                    } else {
                        tr("Audio Order: 1. EN · 2. AR · 3. FR · 4. ES", "Ordre Audio : 1. EN · 2. AR · 3. FR · 4. ES")
                    },
                    color = DiamondProColors.TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            DiamondSearchBar(
                query = channelFilterQuery,
                onQueryChange = onChannelFilterChange,
                placeholder = tr("Search any channel (PPV, Sky, beIN, Canal, DAZN)...", "Chercher une chaîne (PPV, Sky, beIN, Canal, DAZN)..."),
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
                        text = if (isLoadingDetail) {
                            tr(
                                "Searching your TV Guide (EPG) and PPV channels for this match...",
                                "Recherche de ce match dans votre Guide TV (EPG) et vos chaînes PPV..."
                            )
                        } else {
                            tr(
                                "No channel confirmed in your EPG Guide or PPV list for this match yet. Type a channel name above to search manually.",
                                "Aucune chaîne confirmée dans votre Guide EPG ou liste PPV pour ce match. Tapez un nom de chaîne ci-dessus pour rechercher manuellement."
                            )
                        },
                        color = DiamondProColors.TextSecondary,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    displayedChannels.forEach { matched ->
                        MatchedSportsChannelRow(
                            matched = matched,
                            onWatch = { onWatchChannel(matched.channel) }
                        )
                    }
                }
            }
        } else {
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
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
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
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                val (badgeBg, badgeTxt) = when (matched.audioLanguage) {
                    AudioLanguagePriority.ENGLISH -> Color(0x2E00E5FF) to DiamondProColors.NeonCyan
                    AudioLanguagePriority.ARABIC -> Color(0x2E10B981) to DiamondProColors.Emerald
                    AudioLanguagePriority.FRENCH -> Color(0x2E818CF8) to Color(0xFFA5B4FC)
                    AudioLanguagePriority.SPANISH -> Color(0x2EF59E0B) to Color(0xFFFCD34D)
                    AudioLanguagePriority.OTHER -> DiamondProColors.SurfaceCard to DiamondProColors.TextSecondary
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(badgeBg)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = matched.audioLanguage.code,
                        color = badgeTxt,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                if (matched.isPpv) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0x33EC4899))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "PPV",
                            color = Color(0xFFF9A8D4),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
                Text(
                    text = ch.name,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            Text(
                text = if (matched.epgProgramTitle.isNotBlank()) {
                    "${matched.matchReason} · ${matched.epgProgramTitle}"
                } else {
                    matched.matchReason
                },
                color = if ("EPG" in matched.matchReason || "Guide" in matched.matchReason) DiamondProColors.Emerald else DiamondProColors.TextSecondary,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(DiamondProColors.CrimsonDark)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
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
