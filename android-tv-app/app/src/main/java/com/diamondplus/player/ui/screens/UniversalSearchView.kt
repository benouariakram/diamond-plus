package com.diamondplus.player.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.diamondplus.player.data.local.ChannelEntity
import com.diamondplus.player.data.local.VodEntity
import com.diamondplus.player.ui.theme.DeviceLayoutClass
import com.diamondplus.player.ui.theme.DiamondProColors
import com.diamondplus.player.ui.theme.DiamondProLogo
import com.diamondplus.player.ui.theme.DiamondSearchBar
import com.diamondplus.player.ui.theme.diamondFocusable
import com.diamondplus.player.ui.theme.rememberDeviceLayoutClass
import com.diamondplus.player.ui.theme.rememberIsShortHeightPhone
import com.diamondplus.player.ui.theme.tr
import com.diamondplus.player.ui.theme.tvFocusableClickable

private enum class UniversalSearchTab {
    ALL,
    LIVE,
    MOVIES,
    SERIES
}

/**
 * Full-screen Universal Search route accessible from Home.
 * Searches across all Live TV channels, Movies, and Series simultaneously.
 */
@Composable
fun UniversalSearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    liveResults: List<ChannelEntity>,
    movieResults: List<VodEntity>,
    seriesResults: List<VodEntity>,
    favoriteChannelIds: Set<String>,
    favoriteVodIds: Set<String>,
    totalLiveCount: Int = 0,
    totalMoviesCount: Int = 0,
    totalSeriesCount: Int = 0,
    onSelectLiveChannel: (ChannelEntity) -> Unit,
    onSelectMovie: (VodEntity) -> Unit,
    onSelectSeries: (VodEntity) -> Unit,
    onBack: () -> Unit
) {
    val layoutClass = rememberDeviceLayoutClass()
    val isCompact = layoutClass == DeviceLayoutClass.COMPACT_PORTRAIT
    val isShortHeight = rememberIsShortHeightPhone()

    BackHandler {
        if (query.isNotBlank()) {
            onQueryChange("")
        } else {
            onBack()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DiamondProColors.BgMidnight)
    ) {
        // Header Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(DiamondProColors.BgDeepPanel)
                .padding(horizontal = if (isCompact) 12.dp else 18.dp, vertical = if (isShortHeight) 8.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .tvFocusableClickable(RoundedCornerShape(10.dp)) {
                            onQueryChange("")
                            onBack()
                        }
                        .padding(horizontal = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = tr("Back", "Retour"),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = tr("Search", "Rechercher"),
                        color = Color.White,
                        fontSize = if (isCompact) 16.sp else 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }

                if (!isCompact) {
                    DiamondProLogo(compact = true, showProBadge = !isShortHeight)
                    DiamondSearchBar(
                        query = query,
                        onQueryChange = onQueryChange,
                        placeholder = tr("Search Live TV, Movies & Series...", "Rechercher Live TV, Films & Séries..."),
                        height = 42.dp,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
            }

            if (isCompact) {
                DiamondSearchBar(
                    query = query,
                    onQueryChange = onQueryChange,
                    placeholder = tr("Search Live TV, Movies & Series...", "Rechercher Live TV, Films & Séries..."),
                    height = 42.dp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(DiamondProColors.BorderSubtle))

        if (query.isBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(DiamondProColors.SurfaceCard)
                        .border(1.dp, DiamondProColors.GoldBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = DiamondProColors.GoldPrimary,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = tr("Search Everything", "Tout rechercher"),
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = tr(
                        "Type to search across all Live TV channels, Movies, and Series at once.",
                        "Tapez pour rechercher dans toutes les chaînes Live TV, Films et Séries à la fois."
                    ),
                    color = DiamondProColors.TextSecondary,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    SearchStatChip(Icons.Rounded.Tv, tr("Live TV", "Live TV"), totalLiveCount)
                    SearchStatChip(Icons.Rounded.Movie, tr("Movies", "Films"), totalMoviesCount)
                    SearchStatChip(Icons.Rounded.VideoLibrary, tr("Series", "Séries"), totalSeriesCount)
                }
            }
        } else {
            UniversalSearchResultsPanel(
                query = query,
                liveResults = liveResults,
                movieResults = movieResults,
                seriesResults = seriesResults,
                favoriteChannelIds = favoriteChannelIds,
                favoriteVodIds = favoriteVodIds,
                onClearSearch = { onQueryChange("") },
                onSelectLiveChannel = onSelectLiveChannel,
                onSelectMovie = onSelectMovie,
                onSelectSeries = onSelectSeries,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Reusable Universal Search Results panel embedded directly inside Live TV, Movies, Series,
 * and the standalone Search screen whenever the user enters a search query.
 * Searches across ALL categories of Live TV, Movies, and Series regardless of where the user is.
 */
@Composable
fun UniversalSearchResultsPanel(
    query: String,
    liveResults: List<ChannelEntity>,
    movieResults: List<VodEntity>,
    seriesResults: List<VodEntity>,
    favoriteChannelIds: Set<String>,
    favoriteVodIds: Set<String>,
    onClearSearch: () -> Unit,
    onSelectLiveChannel: (ChannelEntity) -> Unit,
    onSelectMovie: (VodEntity) -> Unit,
    onSelectSeries: (VodEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val layoutClass = rememberDeviceLayoutClass()
    val isCompact = layoutClass == DeviceLayoutClass.COMPACT_PORTRAIT
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var activeTab by remember(query) { mutableStateOf(UniversalSearchTab.ALL) }

    val totalCount = liveResults.size + movieResults.size + seriesResults.size
    val showLive = (activeTab == UniversalSearchTab.ALL || activeTab == UniversalSearchTab.LIVE) && liveResults.isNotEmpty()
    val showMovies = (activeTab == UniversalSearchTab.ALL || activeTab == UniversalSearchTab.MOVIES) && movieResults.isNotEmpty()
    val showSeries = (activeTab == UniversalSearchTab.ALL || activeTab == UniversalSearchTab.SERIES) && seriesResults.isNotEmpty()

    fun dismissImeAndRun(action: () -> Unit) {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
        action()
    }

    Column(
        modifier = modifier
            .background(DiamondProColors.BgMidnight)
            .padding(horizontal = if (isCompact) 12.dp else 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Filter tabs row + Clear button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UniversalScopeChip(
                    label = "${tr("All Results", "Tous les résultats")} ($totalCount)",
                    icon = Icons.Rounded.Apps,
                    selected = activeTab == UniversalSearchTab.ALL,
                    onClick = { activeTab = UniversalSearchTab.ALL }
                )
                UniversalScopeChip(
                    label = "${tr("Live TV", "Live TV")} (${liveResults.size})",
                    icon = Icons.Rounded.Tv,
                    selected = activeTab == UniversalSearchTab.LIVE,
                    onClick = { activeTab = UniversalSearchTab.LIVE }
                )
                UniversalScopeChip(
                    label = "${tr("Movies", "Films")} (${movieResults.size})",
                    icon = Icons.Rounded.Movie,
                    selected = activeTab == UniversalSearchTab.MOVIES,
                    onClick = { activeTab = UniversalSearchTab.MOVIES }
                )
                UniversalScopeChip(
                    label = "${tr("Series", "Séries")} (${seriesResults.size})",
                    icon = Icons.Rounded.VideoLibrary,
                    selected = activeTab == UniversalSearchTab.SERIES,
                    onClick = { activeTab = UniversalSearchTab.SERIES }
                )
            }

            Row(
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(DiamondProColors.SurfaceCard)
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(10.dp))
                    .tvFocusableClickable(RoundedCornerShape(10.dp)) {
                        dismissImeAndRun(onClearSearch)
                    }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = null, tint = DiamondProColors.NeonCyan, modifier = Modifier.size(14.dp))
                Text(
                    text = tr("Clear", "Effacer"),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (totalCount == 0 || (!showLive && !showMovies && !showSeries)) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.SearchOff,
                    contentDescription = null,
                    tint = DiamondProColors.TextMuted,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "${tr("No results found", "Aucun résultat trouvé")}: \"$query\"",
                    color = DiamondProColors.TextSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { dismissImeAndRun(onClearSearch) },
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Transparent),
                    border = BorderStroke(1.25.dp, DiamondProColors.NeonCyan),
                    modifier = Modifier.diamondFocusable(RoundedCornerShape(24.dp))
                ) {
                    Text(tr("Clear Search", "Effacer la recherche"), color = DiamondProColors.NeonCyan, fontWeight = FontWeight.Bold)
                }
            }
        } else {
            val liveSlice = if (activeTab == UniversalSearchTab.ALL) liveResults.take(24) else liveResults
            val liveCols = if (isCompact) 1 else 2
            val liveRows = remember(liveSlice, liveCols) { liveSlice.chunked(liveCols) }

            val vodCols = if (isCompact) 3 else 5
            val movieGridRows = remember(movieResults, vodCols, activeTab) {
                if (activeTab == UniversalSearchTab.MOVIES) movieResults.chunked(vodCols) else emptyList()
            }
            val seriesGridRows = remember(seriesResults, vodCols, activeTab) {
                if (activeTab == UniversalSearchTab.SERIES) seriesResults.chunked(vodCols) else emptyList()
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 18.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // 1. LIVE TV SECTION
                if (showLive) {
                    item(key = "hdr_live") {
                        UniversalSectionHeader(
                            icon = Icons.Rounded.Tv,
                            title = "${tr("Live TV", "Live TV")} (${liveResults.size})",
                            accent = DiamondProColors.NeonCyan,
                            showSeeAll = activeTab == UniversalSearchTab.ALL && liveResults.size > liveSlice.size,
                            onSeeAll = { activeTab = UniversalSearchTab.LIVE }
                        )
                    }
                    items(liveRows, key = { row -> "live_row_${row.first().id}" }) { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { ch ->
                                UniversalLiveChannelCard(
                                    channel = ch,
                                    isFavorite = ch.id in favoriteChannelIds || ch.isFavorite,
                                    onClick = { dismissImeAndRun { onSelectLiveChannel(ch) } },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowItems.size < liveCols) {
                                repeat(liveCols - rowItems.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                // 2. MOVIES SECTION
                if (showMovies) {
                    item(key = "hdr_movies") {
                        UniversalSectionHeader(
                            icon = Icons.Rounded.Movie,
                            title = "${tr("Movies", "Films")} (${movieResults.size})",
                            accent = DiamondProColors.GoldPrimary,
                            showSeeAll = activeTab == UniversalSearchTab.ALL && movieResults.size > 20,
                            onSeeAll = { activeTab = UniversalSearchTab.MOVIES }
                        )
                    }
                    if (activeTab == UniversalSearchTab.ALL) {
                        item(key = "row_movies") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(movieResults.take(40), key = { "m_${it.id}" }) { movie ->
                                    UniversalVodPosterCard(
                                        vod = movie,
                                        isFavorite = movie.id in favoriteVodIds || movie.isFavorite,
                                        typeTag = tr("Movie", "Film"),
                                        onClick = { dismissImeAndRun { onSelectMovie(movie) } },
                                        modifier = Modifier.width(if (isCompact) 108.dp else 128.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        items(movieGridRows, key = { row -> "m_grid_${row.first().id}" }) { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEach { movie ->
                                    UniversalVodPosterCard(
                                        vod = movie,
                                        isFavorite = movie.id in favoriteVodIds || movie.isFavorite,
                                        typeTag = tr("Movie", "Film"),
                                        onClick = { dismissImeAndRun { onSelectMovie(movie) } },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (rowItems.size < vodCols) {
                                    repeat(vodCols - rowItems.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. SERIES SECTION
                if (showSeries) {
                    item(key = "hdr_series") {
                        UniversalSectionHeader(
                            icon = Icons.Rounded.VideoLibrary,
                            title = "${tr("Series", "Séries")} (${seriesResults.size})",
                            accent = Color(0xFFA78BFA),
                            showSeeAll = activeTab == UniversalSearchTab.ALL && seriesResults.size > 20,
                            onSeeAll = { activeTab = UniversalSearchTab.SERIES }
                        )
                    }
                    if (activeTab == UniversalSearchTab.ALL) {
                        item(key = "row_series") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(seriesResults.take(40), key = { "s_${it.id}" }) { series ->
                                    UniversalVodPosterCard(
                                        vod = series,
                                        isFavorite = series.id in favoriteVodIds || series.isFavorite,
                                        typeTag = tr("Series", "Série"),
                                        onClick = { dismissImeAndRun { onSelectSeries(series) } },
                                        modifier = Modifier.width(if (isCompact) 108.dp else 128.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        items(seriesGridRows, key = { row -> "s_grid_${row.first().id}" }) { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEach { series ->
                                    UniversalVodPosterCard(
                                        vod = series,
                                        isFavorite = series.id in favoriteVodIds || series.isFavorite,
                                        typeTag = tr("Series", "Série"),
                                        onClick = { dismissImeAndRun { onSelectSeries(series) } },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (rowItems.size < vodCols) {
                                    repeat(vodCols - rowItems.size) {
                                        Spacer(Modifier.weight(1f))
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
private fun SearchStatChip(
    icon: ImageVector,
    label: String,
    count: Int
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(DiamondProColors.SurfaceCard)
            .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(15.dp))
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        if (count > 0) {
            Text("($count)", color = DiamondProColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun UniversalScopeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) DiamondProColors.GoldTint else DiamondProColors.SurfaceCard)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle,
                shape = RoundedCornerShape(10.dp)
            )
            .tvFocusableClickable(RoundedCornerShape(10.dp), onClick = onClick)
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) DiamondProColors.GoldPrimary else DiamondProColors.TextSecondary,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            color = if (selected) DiamondProColors.GoldPrimary else Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun UniversalSectionHeader(
    icon: ImageVector,
    title: String,
    accent: Color,
    showSeeAll: Boolean,
    onSeeAll: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            Text(
                text = title,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.6.sp
            )
        }
        if (showSeeAll) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .tvFocusableClickable(RoundedCornerShape(8.dp), onClick = onSeeAll)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = tr("See all", "Tout voir"),
                    color = accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun UniversalLiveChannelCard(
    channel: ChannelEntity,
    isFavorite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .height(60.dp)
            .clip(shape)
            .background(DiamondProColors.SurfaceCard)
            .border(1.dp, DiamondProColors.BorderSubtle, shape)
            .tvFocusableClickable(
                shape = shape,
                focusedBorderWidth = 2.dp,
                focusedBorderColor = DiamondProColors.NeonCyan,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(DiamondProColors.BgMidnight)
                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (channel.logoUrl.isNotBlank()) {
                AsyncImage(
                    model = channel.logoUrl,
                    contentDescription = channel.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(4.dp)
                )
            } else {
                Icon(Icons.Rounded.Tv, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(20.dp))
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = channel.name,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = channel.currentProgramTitle.ifBlank { tr("Live stream", "Flux en direct") },
                color = DiamondProColors.TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isFavorite) {
            Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = null,
                tint = DiamondProColors.GoldPrimary,
                modifier = Modifier.size(15.dp)
            )
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0x2222D3EE))
                .border(1.dp, DiamondProColors.NeonCyan.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                text = "LIVE",
                color = DiamondProColors.NeonCyan,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
private fun UniversalVodPosterCard(
    vod: VodEntity,
    isFavorite: Boolean,
    typeTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(DiamondProColors.SurfaceCard)
            .border(1.dp, DiamondProColors.BorderSubtle, shape)
            .tvFocusableClickable(
                shape = shape,
                focusedBorderWidth = 2.5.dp,
                focusedBorderColor = DiamondProColors.NeonCyan,
                onClick = onClick
            ),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .background(DiamondProColors.BgMidnight),
            contentAlignment = Alignment.Center
        ) {
            if (vod.posterUrl.isNotBlank()) {
                AsyncImage(
                    model = vod.posterUrl,
                    contentDescription = vod.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = if (vod.mediaType.equals("series", true)) Icons.Rounded.VideoLibrary else Icons.Rounded.Movie,
                    contentDescription = null,
                    tint = DiamondProColors.TextMuted,
                    modifier = Modifier.size(28.dp)
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xCC0B1120))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = typeTag,
                    color = DiamondProColors.GoldPrimary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            if (vod.rating.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xCC0B1120))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "★ ${vod.rating.take(4)}",
                        color = Color(0xFFFBBF24),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else if (isFavorite) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = Color(0xFFFB7185),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(14.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = vod.title,
                color = Color.White,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (vod.releaseYear.isNotBlank()) {
                Text(
                    text = vod.releaseYear,
                    color = DiamondProColors.TextMuted,
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }
        }
    }
}
