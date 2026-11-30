package com.diamondplus.player

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.diamondplus.player.core.identity.DeviceCredentials
import com.diamondplus.player.data.local.CategoryEntity
import com.diamondplus.player.data.local.ChannelEntity
import com.diamondplus.player.data.local.LocalPlaylistStore
import com.diamondplus.player.data.local.PlayerLocalSettings
import com.diamondplus.player.data.local.SavedPlaylistConfig
import com.diamondplus.player.data.local.VodEntity
import com.diamondplus.player.data.remote.M3uParser
import com.diamondplus.player.ui.livetv.LiveTvThreeColumnScreen
import com.diamondplus.player.ui.player.Media3FullscreenPlayer
import com.diamondplus.player.ui.screens.*
import com.diamondplus.player.ui.splash.AppStartupState
import com.diamondplus.player.ui.splash.DiamondMainViewModel
import com.diamondplus.player.ui.splash.LicenseStatus
import com.diamondplus.player.ui.theme.DiamondProColors
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

private enum class ProRoute {
    SPLASH_SETUP,
    HOME,
    PLAYLISTS,
    UPGRADE,
    SETTINGS,
    LIVE_TV,
    REPLAY,
    MOVIES,
    SERIES,
    FULLSCREEN
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var okHttpClient: OkHttpClient

    @Inject
    lateinit var m3uParser: M3uParser

    @Inject
    lateinit var localPlaylistStore: LocalPlaylistStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = DiamondProColors.BgMidnight,
                    surface = DiamondProColors.SurfaceCard,
                    primary = DiamondProColors.GoldPrimary,
                    secondary = Color(0xFF38BDF8)
                )
            ) {
                DiamondProRootHost(
                    okHttpClient = okHttpClient,
                    m3uParser = m3uParser,
                    localPlaylistStore = localPlaylistStore
                )
            }
        }
    }
}

@Composable
private fun DiamondProRootHost(
    okHttpClient: OkHttpClient,
    m3uParser: M3uParser,
    localPlaylistStore: LocalPlaylistStore,
    viewModel: DiamondMainViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val startupState by viewModel.startupState.collectAsState()

    var route by remember { mutableStateOf(ProRoute.SPLASH_SETUP) }
    var returnRoute by remember { mutableStateOf(ProRoute.LIVE_TV) }
    var setupProgress by remember { mutableIntStateOf(20) }
    var setupStep by remember { mutableIntStateOf(1) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    var localSettings by remember { mutableStateOf(PlayerLocalSettings()) }
    var categories by remember {
        mutableStateOf(
            listOf(
                CategoryEntity("ALL", "All Channels", "live"),
                CategoryEntity("SPORTS", "Sports 4K", "live"),
                CategoryEntity("CINEMA", "Cinema & Movies", "live")
            )
        )
    }
    var channels by remember {
        mutableStateOf(
            listOf(
                ChannelEntity(
                    id = "demo_hls_1",
                    name = "Diamond+ Demo 4K (HLS)",
                    categoryId = "SPORTS",
                    logoUrl = "",
                    streamUrl = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
                    epgChannelId = "epg_1",
                    currentProgramTitle = "Live Technical 4K Stream Test",
                    nextProgramTitle = "Add your M3U or Xtream playlist in Playlists"
                )
            )
        )
    }
    var vodMovies by remember {
        mutableStateOf(
            listOf(
                VodEntity(
                    id = "vod_demo_1",
                    title = "Diamond+ 4K Showcase",
                    mediaType = "movie",
                    categoryId = "CINEMA",
                    posterUrl = "",
                    synopsis = "Demo Media3 ExoPlayer 4K HDR playback stream.",
                    rating = "9.2",
                    cast = "Media3 Engine",
                    streamUrl = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"
                )
            )
        )
    }
    var vodSeries by remember { mutableStateOf<List<VodEntity>>(emptyList()) }

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf("ALL") }
    var activeChannel by remember { mutableStateOf<ChannelEntity?>(channels.firstOrNull()) }
    var playingTitle by remember { mutableStateOf("") }
    var playingSubtitle by remember { mutableStateOf("") }
    var playingUrl by remember { mutableStateOf("") }

    fun persistSettings(updated: PlayerLocalSettings) {
        localSettings = updated
        scope.launch { localPlaylistStore.saveSettings(updated) }
    }

    suspend fun loadActivePlaylistIntoMemory(active: SavedPlaylistConfig?) {
        if (active == null) return
        if (active.type == "m3u" && active.m3uUrl.startsWith("http")) {
            runCatching {
                val parsed = m3uParser.fetchAndParse(active.m3uUrl)
                if (parsed.isNotEmpty()) {
                    val groups = parsed.map { it.groupTitle }.distinct()
                    val catList = listOf(CategoryEntity("ALL", "All Channels (${parsed.size})", "live")) +
                        groups.map { g -> CategoryEntity(g, g, "live") }
                    val chList = parsed.take(1500).mapIndexed { idx, item ->
                        ChannelEntity(
                            id = "m3u_$idx",
                            name = item.name,
                            categoryId = item.groupTitle,
                            logoUrl = item.logoUrl,
                            streamUrl = item.streamUrl,
                            epgChannelId = item.tvgId,
                            currentProgramTitle = item.groupTitle,
                            nextProgramTitle = active.name
                        )
                    }
                    categories = catList
                    channels = chList
                    activeChannel = chList.firstOrNull()
                }
            }
        }
    }

    // Animated Splash Setup + Local DataStore & Playlist Loading
    LaunchedEffect(reloadNonce) {
        route = ProRoute.SPLASH_SETUP
        setupStep = 1
        setupProgress = 20
        val loaded = localPlaylistStore.loadSettings()
        localSettings = loaded
        delay(350)

        setupStep = 2
        setupProgress = 48
        val activePl = loaded.playlists.firstOrNull { it.isActive } ?: loaded.playlists.firstOrNull()
        loadActivePlaylistIntoMemory(activePl)
        delay(300)

        setupStep = 3
        setupProgress = 72
        delay(220)

        setupStep = 4
        setupProgress = 90
        delay(220)

        setupStep = 5
        setupProgress = 100
        delay(180)
        route = ProRoute.HOME
    }

    val credentials = when (val s = startupState) {
        is AppStartupState.Ready -> s.credentials
        is AppStartupState.Expired -> s.credentials
        else -> DeviceCredentials("00:1A:79:00:00:00", "000000", "00_1A_79_00_00_00")
    }

    val planLabel = when (val s = startupState) {
        is AppStartupState.Ready -> when (s.licenseStatus) {
            LicenseStatus.ACTIVE_LIFETIME -> "Lifetime"
            LicenseStatus.ACTIVE_YEARLY -> "1 Year Active"
            LicenseStatus.TRIAL_7_DAYS -> "Free Trial"
            LicenseStatus.EXPIRED -> "Expired"
        }
        is AppStartupState.Expired -> "Expired"
        else -> "Free Trial"
    }

    val planDaysLabel = when (val s = startupState) {
        is AppStartupState.Ready -> when (s.licenseStatus) {
            LicenseStatus.ACTIVE_LIFETIME -> "Lifetime"
            LicenseStatus.ACTIVE_YEARLY -> "1 Year"
            else -> "7d"
        }
        else -> "7d"
    }

    val activePlaylist = localSettings.playlists.firstOrNull { it.isActive } ?: localSettings.playlists.firstOrNull()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DiamondProColors.BgMidnight)
    ) {
        when (route) {
            ProRoute.SPLASH_SETUP -> {
                SettingUpSplitScreen(
                    credentials = credentials,
                    planLabel = planLabel,
                    activePlaylistName = activePlaylist?.name,
                    progressPercent = setupProgress,
                    currentStepIndex = setupStep
                )
            }

            ProRoute.HOME -> {
                HomeBrowseScreen(
                    activePlaylist = activePlaylist,
                    planDaysLabel = planDaysLabel,
                    channelsCount = channels.size,
                    onOpenDeviceUpgrade = { route = ProRoute.UPGRADE },
                    onReload = {
                        viewModel.syncDeviceWithBackend()
                        reloadNonce += 1
                    },
                    onOpenSettings = { route = ProRoute.SETTINGS },
                    onOpenPlaylists = { route = ProRoute.PLAYLISTS },
                    onOpenReplay = { route = ProRoute.REPLAY },
                    onOpenLiveTv = { route = ProRoute.LIVE_TV },
                    onOpenMovies = { route = ProRoute.MOVIES },
                    onOpenSeries = { route = ProRoute.SERIES }
                )
            }

            ProRoute.PLAYLISTS -> {
                PlaylistsQrSplitScreen(
                    credentials = credentials,
                    planLabel = planLabel,
                    playlists = localSettings.playlists,
                    autoLoadPlaylist = localSettings.autoLoadPlaylist,
                    onToggleAutoLoad = { enabled ->
                        persistSettings(localSettings.copy(autoLoadPlaylist = enabled))
                    },
                    onAddPlaylist = { newPl ->
                        val updatedList = localSettings.playlists.map { it.copy(isActive = false) } + newPl
                        persistSettings(localSettings.copy(playlists = updatedList))
                        Toast.makeText(context, "Playlist ajoutée — chargement...", Toast.LENGTH_SHORT).show()
                        reloadNonce += 1
                    },
                    onSelectPlaylist = { targetId ->
                        val updatedList = localSettings.playlists.map { it.copy(isActive = it.id == targetId) }
                        persistSettings(localSettings.copy(playlists = updatedList))
                        reloadNonce += 1
                    },
                    onDeletePlaylist = { targetId ->
                        val updatedList = localSettings.playlists.filterNot { it.id == targetId }
                        persistSettings(localSettings.copy(playlists = updatedList))
                    },
                    onReloadPlaylists = {
                        viewModel.syncDeviceWithBackend()
                        reloadNonce += 1
                    },
                    onClose = { route = ProRoute.HOME }
                )
            }

            ProRoute.UPGRADE -> {
                UpgradeActivateScreen(
                    credentials = credentials,
                    onCheckAgain = {
                        viewModel.syncDeviceWithBackend()
                        Toast.makeText(context, "Vérification de la licence...", Toast.LENGTH_SHORT).show()
                    },
                    onClose = { route = ProRoute.HOME }
                )
            }

            ProRoute.SETTINGS -> {
                SettingsProScreen(
                    credentials = credentials,
                    planLabel = planLabel,
                    expiryDaysLabel = planDaysLabel,
                    activePlaylist = activePlaylist,
                    settings = localSettings,
                    liveCategoriesCount = categories.size,
                    moviesCategoriesCount = if (vodMovies.isEmpty()) 0 else 1,
                    seriesCategoriesCount = if (vodSeries.isEmpty()) 0 else 1,
                    onSelectLanguage = { lang ->
                        persistSettings(localSettings.copy(language = lang))
                    },
                    onUpdateParental = { enabled, pin ->
                        persistSettings(localSettings.copy(parentalEnabled = enabled, parentalPin = pin))
                    },
                    onClearRecentlyWatched = {
                        persistSettings(localSettings.copy(recentChannelIds = emptyList()))
                        Toast.makeText(context, "Historique effacé", Toast.LENGTH_SHORT).show()
                    },
                    onClearFavorites = {
                        persistSettings(localSettings.copy(favoriteChannelIds = emptySet()))
                        Toast.makeText(context, "Favoris effacés", Toast.LENGTH_SHORT).show()
                    },
                    onClearWatchProgress = {
                        Toast.makeText(context, "Progression réinitialisée", Toast.LENGTH_SHORT).show()
                    },
                    onClearAllPlaylistsData = {
                        persistSettings(
                            localSettings.copy(
                                playlists = emptyList(),
                                favoriteChannelIds = emptySet(),
                                recentChannelIds = emptyList()
                            )
                        )
                        Toast.makeText(context, "Données réinitialisées", Toast.LENGTH_SHORT).show()
                    },
                    onClose = { route = ProRoute.HOME }
                )
            }

            ProRoute.LIVE_TV, ProRoute.REPLAY -> {
                val isReplay = route == ProRoute.REPLAY
                val displayChannels = if (isReplay && activePlaylist == null) {
                    emptyList()
                } else {
                    channels.filter { ch ->
                        (selectedCategoryId == "ALL" || ch.categoryId == selectedCategoryId) &&
                            (searchQuery.isBlank() || ch.name.contains(searchQuery, ignoreCase = true))
                    }
                }
                LiveTvThreeColumnScreen(
                    screenTitle = if (isReplay) "Replay" else "Live TV",
                    categories = if (isReplay && activePlaylist == null) emptyList() else categories,
                    channels = displayChannels,
                    selectedCategoryId = selectedCategoryId,
                    previewChannel = if (displayChannels.isEmpty()) null else activeChannel,
                    searchQuery = searchQuery,
                    onBack = { route = ProRoute.HOME },
                    onSearchChange = { searchQuery = it },
                    onSelectCategory = { selectedCategoryId = it },
                    onFocusChannel = { activeChannel = it },
                    onOpenFullscreen = { ch ->
                        activeChannel = ch
                        playingTitle = ch.name
                        playingSubtitle = ch.currentProgramTitle
                        playingUrl = ch.streamUrl
                        returnRoute = route
                        route = ProRoute.FULLSCREEN
                    },
                    miniPlayerContent = { ch ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(ch.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Spacer(Modifier.height(4.dp))
                            Text("Appuyer pour ouvrir Media3 4K", color = DiamondProColors.GoldPrimary, fontSize = 11.sp)
                        }
                    }
                )
            }

            ProRoute.MOVIES -> {
                VodCatalogProScreen(
                    title = "Movies",
                    items = vodMovies,
                    onBack = { route = ProRoute.HOME },
                    onOpenPlaylists = { route = ProRoute.PLAYLISTS },
                    onPlayItem = { item ->
                        playingTitle = item.title
                        playingSubtitle = item.synopsis
                        playingUrl = item.streamUrl
                        returnRoute = ProRoute.MOVIES
                        route = ProRoute.FULLSCREEN
                    }
                )
            }

            ProRoute.SERIES -> {
                VodCatalogProScreen(
                    title = "Series",
                    items = vodSeries,
                    onBack = { route = ProRoute.HOME },
                    onOpenPlaylists = { route = ProRoute.PLAYLISTS },
                    onPlayItem = { item ->
                        playingTitle = item.title
                        playingSubtitle = item.synopsis
                        playingUrl = item.streamUrl
                        returnRoute = ProRoute.SERIES
                        route = ProRoute.FULLSCREEN
                    }
                )
            }

            ProRoute.FULLSCREEN -> {
                Media3FullscreenPlayer(
                    title = playingTitle,
                    epgSubtitle = playingSubtitle,
                    streamUrl = playingUrl,
                    useSoftwareDecoder = false,
                    okHttpClient = okHttpClient,
                    onChannelUp = {
                        if (channels.isNotEmpty()) {
                            val idx = channels.indexOfFirst { it.id == activeChannel?.id }.coerceAtLeast(0)
                            val next = channels[(idx + 1) % channels.size]
                            activeChannel = next
                            playingTitle = next.name
                            playingSubtitle = next.currentProgramTitle
                            playingUrl = next.streamUrl
                        }
                    },
                    onChannelDown = {
                        if (channels.isNotEmpty()) {
                            val idx = channels.indexOfFirst { it.id == activeChannel?.id }.coerceAtLeast(0)
                            val prev = channels[(idx - 1 + channels.size) % channels.size]
                            activeChannel = prev
                            playingTitle = prev.name
                            playingSubtitle = prev.currentProgramTitle
                            playingUrl = prev.streamUrl
                        }
                    },
                    onExit = { route = returnRoute }
                )
            }
        }
    }
}
