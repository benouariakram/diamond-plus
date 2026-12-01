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

private fun mergeCloudAndLocalPlaylists(
    local: List<SavedPlaylistConfig>,
    cloud: List<SavedPlaylistConfig>
): List<SavedPlaylistConfig> {
    if (cloud.isEmpty()) return local
    val cloudKeys = cloud.map { "${it.type}|${it.m3uUrl}|${it.serverUrl}|${it.username}" }.toSet()
    val localOnly = local.filterNot { "${it.type}|${it.m3uUrl}|${it.serverUrl}|${it.username}" in cloudKeys }
    val combined = cloud + localOnly
    val hasActive = combined.any { it.isActive }
    return if (hasActive) {
        combined
    } else {
        combined.mapIndexed { idx, item -> item.copy(isActive = idx == 0) }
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
    var setupProgress by remember { mutableIntStateOf(15) }
    var setupStep by remember { mutableIntStateOf(0) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    var localSettings by remember { mutableStateOf(PlayerLocalSettings()) }
    var loadStatusMessage by remember { mutableStateOf<String?>(null) }
    var syncedStreamFormat by remember { mutableStateOf("ts") }
    var syncedUseSwDecoder by remember { mutableStateOf(false) }

    var categories by remember { mutableStateOf<List<CategoryEntity>>(emptyList()) }
    var channels by remember { mutableStateOf<List<ChannelEntity>>(emptyList()) }
    var movieCategories by remember { mutableStateOf<List<CategoryEntity>>(emptyList()) }
    var vodMovies by remember { mutableStateOf<List<VodEntity>>(emptyList()) }
    var seriesCategories by remember { mutableStateOf<List<CategoryEntity>>(emptyList()) }
    var vodSeries by remember { mutableStateOf<List<VodEntity>>(emptyList()) }

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf("ALL") }
    var activeChannel by remember { mutableStateOf<ChannelEntity?>(null) }
    var playingTitle by remember { mutableStateOf("") }
    var playingSubtitle by remember { mutableStateOf("") }
    var playingUrl by remember { mutableStateOf("") }

    fun persistSettingsOnly(updated: PlayerLocalSettings) {
        localSettings = updated
        scope.launch { localPlaylistStore.saveSettings(updated) }
    }

    fun persistSettingsAndReload(updated: PlayerLocalSettings) {
        localSettings = updated
        scope.launch {
            // Await disk write BEFORE triggering reload so DataStore never races with LaunchedEffect
            localPlaylistStore.saveSettings(updated)
            reloadNonce += 1
        }
    }

    // Full Startup & Reload Pipeline: Cloud Sync (Firestore REST) -> Merge Playlists -> Load Live/Movies/Series
    LaunchedEffect(reloadNonce) {
        route = ProRoute.SPLASH_SETUP
        setupStep = 0
        setupProgress = 15

        // Step 1: Verify Device Access + Sync Cloud Playlists & License from Website
        val localLoaded = localPlaylistStore.loadSettings()
        val (_, cloudResult) = viewModel.syncNow()

        val mergedPlaylists = if (cloudResult.synced && cloudResult.playlists.isNotEmpty()) {
            mergeCloudAndLocalPlaylists(localLoaded.playlists, cloudResult.playlists)
        } else {
            localLoaded.playlists
        }

        if (cloudResult.synced) {
            syncedStreamFormat = cloudResult.streamFormat
            syncedUseSwDecoder = cloudResult.playerEngine.equals("exoplayer_sw", ignoreCase = true)
        }

        val effectiveSettings = localLoaded.copy(
            playlists = mergedPlaylists,
            parentalPin = if (cloudResult.synced && cloudResult.parentalPin.length == 4) {
                cloudResult.parentalPin
            } else {
                localLoaded.parentalPin
            }
        )
        localSettings = effectiveSettings
        localPlaylistStore.saveSettings(effectiveSettings)

        setupStep = 1
        setupProgress = 38

        // Step 2-5: Authenticate & Load Active Playlist (M3U or Xtream -> Live TV + Movies + Series)
        val activePl = effectiveSettings.playlists.firstOrNull { it.isActive }
            ?: effectiveSettings.playlists.firstOrNull()

        if (activePl != null) {
            setupStep = 2
            setupProgress = 58
            val loadAttempt = runCatching {
                m3uParser.loadPlaylistBundle(activePl, preferredStreamFormat = syncedStreamFormat)
            }
            loadAttempt.onSuccess { bundle ->
                categories = bundle.liveCategories
                channels = bundle.liveChannels
                selectedCategoryId = "ALL"
                activeChannel = bundle.liveChannels.firstOrNull()

                setupStep = 3
                setupProgress = 80
                movieCategories = bundle.movieCategories
                vodMovies = bundle.movies

                setupStep = 4
                setupProgress = 94
                seriesCategories = bundle.seriesCategories
                vodSeries = bundle.series

                loadStatusMessage = "Prêt : ${bundle.summary}"
                Toast.makeText(context, "Playlist chargée : ${bundle.summary}", Toast.LENGTH_LONG).show()
            }.onFailure { err ->
                val reason = err.message ?: "Impossible de charger la playlist"
                loadStatusMessage = "Erreur : $reason"
                Toast.makeText(context, "Erreur playlist : $reason", Toast.LENGTH_LONG).show()
            }
        } else {
            // Keep clean empty catalog + 1 demo test stream if user hasn't added a playlist yet
            categories = listOf(CategoryEntity("ALL", "Demo Channel (1)", "live"))
            channels = listOf(
                ChannelEntity(
                    id = "demo_hls_1",
                    name = "Diamond+ Demo 4K (HLS)",
                    categoryId = "ALL",
                    logoUrl = "",
                    streamUrl = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
                    epgChannelId = "epg_1",
                    currentProgramTitle = "Ajoutez votre lien M3U ou Xtream dans Playlists",
                    nextProgramTitle = "Portail Web ou + Add Playlist"
                )
            )
            movieCategories = emptyList()
            vodMovies = emptyList()
            seriesCategories = emptyList()
            vodSeries = emptyList()
            activeChannel = channels.firstOrNull()
            loadStatusMessage = if (cloudResult.synced) {
                "Cloud synchronisé · Ajoutez une playlist"
            } else {
                "Ajoutez votre playlist M3U / Xtream"
            }
            delay(250)
        }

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
            LicenseStatus.ACTIVE_LIFETIME -> "Lifetime Active"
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
            LicenseStatus.EXPIRED -> "Expired"
            else -> "7d"
        }
        is AppStartupState.Expired -> "Expired"
        else -> "7d"
    }

    val activePlaylist = localSettings.playlists.firstOrNull { it.isActive }
        ?: localSettings.playlists.firstOrNull()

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
                    moviesCount = vodMovies.size,
                    seriesCount = vodSeries.size,
                    loadStatusMessage = loadStatusMessage,
                    onOpenDeviceUpgrade = { route = ProRoute.UPGRADE },
                    onReload = { reloadNonce += 1 },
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
                        persistSettingsOnly(localSettings.copy(autoLoadPlaylist = enabled))
                    },
                    onAddPlaylist = { newPl ->
                        val updatedList = localSettings.playlists.map { it.copy(isActive = false) } + newPl
                        Toast.makeText(context, "Playlist ajoutée — chargement en cours...", Toast.LENGTH_SHORT).show()
                        persistSettingsAndReload(localSettings.copy(playlists = updatedList))
                    },
                    onSelectPlaylist = { targetId ->
                        val updatedList = localSettings.playlists.map { it.copy(isActive = it.id == targetId) }
                        persistSettingsAndReload(localSettings.copy(playlists = updatedList))
                    },
                    onDeletePlaylist = { targetId ->
                        val updatedList = localSettings.playlists.filterNot { it.id == targetId }
                        persistSettingsOnly(localSettings.copy(playlists = updatedList))
                    },
                    onReloadPlaylists = { reloadNonce += 1 },
                    onClose = { route = ProRoute.HOME }
                )
            }

            ProRoute.UPGRADE -> {
                UpgradeActivateScreen(
                    credentials = credentials,
                    onCheckAgain = {
                        scope.launch {
                            val (_, sync) = viewModel.syncNow()
                            val msg = when {
                                sync.synced && sync.licenseStatus == LicenseStatus.ACTIVE_LIFETIME ->
                                    "Licence Lifetime activée !"
                                sync.synced && sync.licenseStatus == LicenseStatus.ACTIVE_YEARLY ->
                                    "Licence 1 An activée !"
                                sync.synced -> "Synchronisé (${sync.statusNote})"
                                else -> sync.statusNote.ifBlank { "Aucune activation détectée pour cette MAC/Key" }
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            if (sync.synced && sync.playlists.isNotEmpty()) {
                                reloadNonce += 1
                            }
                        }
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
                    moviesCategoriesCount = movieCategories.size,
                    seriesCategoriesCount = seriesCategories.size,
                    onSelectLanguage = { lang ->
                        persistSettingsOnly(localSettings.copy(language = lang))
                    },
                    onUpdateParental = { enabled, pin ->
                        persistSettingsOnly(localSettings.copy(parentalEnabled = enabled, parentalPin = pin))
                    },
                    onClearRecentlyWatched = {
                        persistSettingsOnly(localSettings.copy(recentChannelIds = emptyList()))
                        Toast.makeText(context, "Historique effacé", Toast.LENGTH_SHORT).show()
                    },
                    onClearFavorites = {
                        persistSettingsOnly(localSettings.copy(favoriteChannelIds = emptySet()))
                        Toast.makeText(context, "Favoris effacés", Toast.LENGTH_SHORT).show()
                    },
                    onClearWatchProgress = {
                        Toast.makeText(context, "Progression réinitialisée", Toast.LENGTH_SHORT).show()
                    },
                    onClearAllPlaylistsData = {
                        persistSettingsAndReload(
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
                    categories = movieCategories,
                    items = vodMovies,
                    onBack = { route = ProRoute.HOME },
                    onOpenPlaylists = { route = ProRoute.PLAYLISTS },
                    onLoadSeriesEpisodes = { emptyList() },
                    onPlayStream = { title, subtitle, url ->
                        playingTitle = title
                        playingSubtitle = subtitle
                        playingUrl = url
                        returnRoute = ProRoute.MOVIES
                        route = ProRoute.FULLSCREEN
                    }
                )
            }

            ProRoute.SERIES -> {
                VodCatalogProScreen(
                    title = "Series",
                    categories = seriesCategories,
                    items = vodSeries,
                    onBack = { route = ProRoute.HOME },
                    onOpenPlaylists = { route = ProRoute.PLAYLISTS },
                    onLoadSeriesEpisodes = { uri -> m3uParser.fetchXtreamSeriesEpisodes(uri) },
                    onPlayStream = { title, subtitle, url ->
                        playingTitle = title
                        playingSubtitle = subtitle
                        playingUrl = url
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
                    useSoftwareDecoder = syncedUseSwDecoder,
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
