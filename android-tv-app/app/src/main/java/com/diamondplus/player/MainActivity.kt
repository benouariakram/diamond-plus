package com.diamondplus.player

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import com.diamondplus.player.core.identity.DeviceCredentials
import com.diamondplus.player.data.download.OfflineDownloadManager
import com.diamondplus.player.data.local.*
import com.diamondplus.player.data.remote.EpgManager
import com.diamondplus.player.data.remote.EpgNowNext
import com.diamondplus.player.data.remote.M3uParser
import com.diamondplus.player.ui.livetv.LiveTvThreeColumnScreen
import com.diamondplus.player.ui.livetv.MultiScreenLiveScreen
import com.diamondplus.player.ui.player.Media3FullscreenPlayer
import com.diamondplus.player.ui.player.Media3InlineMiniPlayer
import com.diamondplus.player.ui.screens.*
import com.diamondplus.player.ui.splash.AppStartupState
import com.diamondplus.player.ui.splash.DiamondMainViewModel
import com.diamondplus.player.ui.splash.LicenseStatus
import com.diamondplus.player.ui.theme.DiamondProColors
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import javax.inject.Inject

private enum class ProRoute {
    SPLASH_SETUP,
    HOME,
    PLAYLISTS,
    UPGRADE,
    SETTINGS,
    LIVE_TV,
    MULTI_SCREEN,
    DOWNLOADS,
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
    lateinit var epgManager: EpgManager

    @Inject
    lateinit var mediaDao: DiamondMediaDao

    @Inject
    lateinit var offlineDownloadManager: OfflineDownloadManager

    @Inject
    lateinit var localPlaylistStore: LocalPlaylistStore

    private var isInPipModeState by mutableStateOf(false)
    private var isFullscreenPlaying = false

    fun requestPipMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            }.onFailure {
                Toast.makeText(this, "Mode PiP indisponible sur cet appareil", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, "PiP nécessite Android 8.0+", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isFullscreenPlaying && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState = isInPictureInPictureMode
    }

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
                    epgManager = epgManager,
                    mediaDao = mediaDao,
                    offlineDownloadManager = offlineDownloadManager,
                    localPlaylistStore = localPlaylistStore,
                    isInPipMode = isInPipModeState,
                    onFullscreenActiveChange = { active -> isFullscreenPlaying = active },
                    onRequestPip = { requestPipMode() }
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
    epgManager: EpgManager,
    mediaDao: DiamondMediaDao,
    offlineDownloadManager: OfflineDownloadManager,
    localPlaylistStore: LocalPlaylistStore,
    isInPipMode: Boolean,
    onFullscreenActiveChange: (Boolean) -> Unit,
    onRequestPip: () -> Unit,
    viewModel: DiamondMainViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val startupState by viewModel.startupState.collectAsState()

    var route by remember { mutableStateOf(ProRoute.SPLASH_SETUP) }
    var returnRoute by remember { mutableStateOf(ProRoute.LIVE_TV) }
    var setupProgress by remember { mutableIntStateOf(10) }
    var setupStep by remember { mutableIntStateOf(0) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    var localSettings by remember { mutableStateOf(PlayerLocalSettings()) }
    var loadStatusMessage by remember { mutableStateOf<String?>(null) }
    var syncedStreamFormat by remember { mutableStateOf("ts") }
    var syncedUseSwDecoder by remember { mutableStateOf(false) }

    // Filter state (directly driving Room SQLite reactive queries for 50,000+ streams with zero freeze)
    var selectedLiveCategoryId by remember { mutableStateOf("ALL") }
    var liveSearchQuery by remember { mutableStateOf("") }
    var selectedMovieCategoryId by remember { mutableStateOf("ALL") }
    var movieSearchQuery by remember { mutableStateOf("") }
    var selectedSeriesCategoryId by remember { mutableStateOf("ALL") }
    var seriesSearchQuery by remember { mutableStateOf("") }
    var unlockedCategoryIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    // Room reactive Flows
    val liveCategories by mediaDao.observeCategories("live").collectAsState(initial = emptyList())
    val liveChannels by remember(selectedLiveCategoryId, liveSearchQuery) {
        mediaDao.observeChannels(selectedLiveCategoryId, liveSearchQuery)
    }.collectAsState(initial = emptyList())

    val movieCategories by mediaDao.observeCategories("vod").collectAsState(initial = emptyList())
    val vodMovies by remember(selectedMovieCategoryId, movieSearchQuery) {
        mediaDao.observeVodItems("movie", selectedMovieCategoryId, movieSearchQuery)
    }.collectAsState(initial = emptyList())

    val seriesCategories by mediaDao.observeCategories("series").collectAsState(initial = emptyList())
    val vodSeries by remember(selectedSeriesCategoryId, seriesSearchQuery) {
        mediaDao.observeVodItems("series", selectedSeriesCategoryId, seriesSearchQuery)
    }.collectAsState(initial = emptyList())

    val channelsCount by mediaDao.observeChannelsCount().collectAsState(initial = 0)
    val moviesCount by mediaDao.observeVodCount("movie").collectAsState(initial = 0)
    val seriesCount by mediaDao.observeVodCount("series").collectAsState(initial = 0)
    val continueWatching by mediaDao.observeContinueWatching().collectAsState(initial = emptyList())
    val downloads by offlineDownloadManager.observeDownloads().collectAsState(initial = emptyList())

    // Active playback state
    var activeChannel by remember { mutableStateOf<ChannelEntity?>(null) }
    var activeChannelEpg by remember { mutableStateOf<EpgNowNext?>(null) }
    var playingMediaId by remember { mutableStateOf("") }
    var playingTitle by remember { mutableStateOf("") }
    var playingSubtitle by remember { mutableStateOf("") }
    var playingPosterUrl by remember { mutableStateOf("") }
    var playingUrl by remember { mutableStateOf("") }
    var playingIsLive by remember { mutableStateOf(true) }
    var playingStartPositionMs by remember { mutableLongStateOf(0L) }

    // Keep Activity informed whether Fullscreen video is active (for Auto-PiP on Home press)
    LaunchedEffect(route) {
        onFullscreenActiveChange(route == ProRoute.FULLSCREEN)
    }

    // Automatically select the first live channel when channels load
    LaunchedEffect(liveChannels) {
        if (activeChannel == null && liveChannels.isNotEmpty()) {
            activeChannel = liveChannels.first()
        }
    }

    val activePlaylist = localSettings.playlists.firstOrNull { it.isActive }
        ?: localSettings.playlists.firstOrNull()

    // Real-time Localized EPG resolver (Room XMLTV + Xtream Short EPG fallback + Time Shift)
    LaunchedEffect(activeChannel?.id, localSettings.epgTimeShiftHours, activePlaylist?.id) {
        val ch = activeChannel
        if (ch == null) {
            activeChannelEpg = null
        } else {
            activeChannelEpg = runCatching {
                epgManager.resolveNowNext(ch, activePlaylist, localSettings.epgTimeShiftHours)
            }.getOrNull()
        }
    }

    fun persistSettingsOnly(updated: PlayerLocalSettings) {
        localSettings = updated
        scope.launch { localPlaylistStore.saveSettings(updated) }
    }

    fun persistSettingsAndReload(updated: PlayerLocalSettings) {
        localSettings = updated
        scope.launch {
            localPlaylistStore.saveSettings(updated)
            reloadNonce += 1
        }
    }

    fun launchVodOrOfflinePlayback(
        mediaId: String,
        title: String,
        subtitle: String,
        posterUrl: String,
        streamUrl: String,
        originRoute: ProRoute,
        explicitStartMs: Long? = null
    ) {
        scope.launch {
            val resumeMs = explicitStartMs
                ?: mediaDao.getWatchProgress(mediaId)?.positionMs
                ?: 0L
            playingMediaId = mediaId
            playingTitle = title
            playingSubtitle = subtitle
            playingPosterUrl = posterUrl
            playingUrl = streamUrl
            playingIsLive = false
            playingStartPositionMs = resumeMs
            returnRoute = originRoute
            route = ProRoute.FULLSCREEN
        }
    }

    // Full Startup & Unlimited Streaming Reload Pipeline
    LaunchedEffect(reloadNonce) {
        route = ProRoute.SPLASH_SETUP
        setupStep = 0
        setupProgress = 12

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
        setupProgress = 26

        val activePl = effectiveSettings.playlists.firstOrNull { it.isActive }
            ?: effectiveSettings.playlists.firstOrNull()

        if (activePl != null) {
            val importAttempt = runCatching {
                m3uParser.syncPlaylistIntoRoom(
                    config = activePl,
                    preferredStreamFormat = syncedStreamFormat,
                    favoriteChannelIds = effectiveSettings.favoriteChannelIds,
                    onProgress = { stepIdx, pct, msg ->
                        setupStep = stepIdx
                        setupProgress = pct
                        loadStatusMessage = msg
                    }
                )
            }

            importAttempt.onSuccess { summary ->
                selectedLiveCategoryId = "ALL"
                selectedMovieCategoryId = "ALL"
                selectedSeriesCategoryId = "ALL"
                activeChannel = mediaDao.getSampleChannels(1).firstOrNull()
                loadStatusMessage = "Prêt : ${summary.summary}"
                Toast.makeText(context, "Catalogue chargé : ${summary.summary}", Toast.LENGTH_LONG).show()

                // Sync XMLTV EPG silently in background so Home opens immediately
                if (summary.detectedEpgUrl.isNotBlank()) {
                    scope.launch(Dispatchers.IO) {
                        runCatching { epgManager.syncXmltvIntoRoom(summary.detectedEpgUrl) }
                    }
                }
            }.onFailure { err ->
                val reason = err.message ?: "Impossible de charger la playlist"
                loadStatusMessage = "Erreur : $reason"
                Toast.makeText(context, "Erreur playlist : $reason", Toast.LENGTH_LONG).show()
            }
        } else {
            // Seed 1 demo stream into Room if no playlist is configured yet
            mediaDao.clearCatalogTables()
            mediaDao.upsertCategories(
                listOf(
                    CategoryEntity("ALL", "Demo Channel (1)", "live"),
                    CategoryEntity("FAV", "★ Favoris", "live")
                )
            )
            val demoChannel = ChannelEntity(
                id = "demo_hls_1",
                name = "Diamond+ Demo 4K (HLS)",
                categoryId = "ALL",
                logoUrl = "",
                streamUrl = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
                epgChannelId = "epg_1",
                currentProgramTitle = "Ajoutez votre lien M3U ou Xtream dans Playlists",
                nextProgramTitle = "Portail Web ou + Add Playlist"
            )
            mediaDao.upsertChannels(listOf(demoChannel))
            activeChannel = demoChannel
            loadStatusMessage = if (cloudResult.synced) {
                "Cloud synchronisé · Ajoutez une playlist"
            } else {
                "Ajoutez votre playlist M3U / Xtream"
            }
            delay(200)
        }

        setupStep = 5
        setupProgress = 100
        delay(150)
        route = ProRoute.HOME
    }

    val credentials = when (val s = startupState) {
        is AppStartupState.Ready -> s.credentials
        is AppStartupState.Expired -> s.credentials
        else -> DeviceCredentials("00:1A:79:00:00:00", "000000", "00_1A_79_00_00_00")
    }

    val isLifetime = (startupState as? AppStartupState.Ready)?.licenseStatus == LicenseStatus.ACTIVE_LIFETIME

    // Safety guard: never allow UPGRADE route when user has an Active Lifetime License
    LaunchedEffect(isLifetime, route) {
        if (isLifetime && route == ProRoute.UPGRADE) {
            route = ProRoute.HOME
        }
    }

    val planLabel = when (val s = startupState) {
        is AppStartupState.Ready -> when (s.licenseStatus) {
            LicenseStatus.ACTIVE_LIFETIME -> "Licence à vie (Active)"
            LicenseStatus.ACTIVE_YEARLY -> "1 Year Active"
            LicenseStatus.TRIAL_7_DAYS -> "Essai gratuit 7 jours"
            LicenseStatus.EXPIRED -> "Expiré"
        }
        is AppStartupState.Expired -> "Expiré"
        else -> "Essai gratuit"
    }

    val planDaysLabel = when (val s = startupState) {
        is AppStartupState.Ready -> when (s.licenseStatus) {
            LicenseStatus.ACTIVE_LIFETIME -> "Lifetime"
            LicenseStatus.ACTIVE_YEARLY -> "1 Year"
            LicenseStatus.EXPIRED -> "Expiré"
            else -> "7j"
        }
        is AppStartupState.Expired -> "Expiré"
        else -> "7j"
    }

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
                    isLifetime = isLifetime,
                    channelsCount = channelsCount,
                    moviesCount = moviesCount,
                    seriesCount = seriesCount,
                    downloadsCount = downloads.size,
                    continueWatching = continueWatching,
                    loadStatusMessage = loadStatusMessage,
                    onOpenDeviceUpgrade = { if (!isLifetime) route = ProRoute.UPGRADE },
                    onReload = { reloadNonce += 1 },
                    onOpenSettings = { route = ProRoute.SETTINGS },
                    onOpenPlaylists = { route = ProRoute.PLAYLISTS },
                    onOpenMultiScreen = { route = ProRoute.MULTI_SCREEN },
                    onOpenDownloads = { route = ProRoute.DOWNLOADS },
                    onOpenReplay = { route = ProRoute.REPLAY },
                    onOpenLiveTv = { route = ProRoute.LIVE_TV },
                    onOpenMovies = { route = ProRoute.MOVIES },
                    onOpenSeries = { route = ProRoute.SERIES },
                    onResumeWatch = { item ->
                        launchVodOrOfflinePlayback(
                            mediaId = item.mediaId,
                            title = item.title,
                            subtitle = item.subtitle,
                            posterUrl = item.posterUrl,
                            streamUrl = item.streamUrl,
                            originRoute = ProRoute.HOME,
                            explicitStartMs = item.positionMs
                        )
                    }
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
                        Toast.makeText(context, "Playlist ajoutée — chargement illimité en cours...", Toast.LENGTH_SHORT).show()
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
                                    "Statut : Licence à vie (Active) !"
                                sync.synced && sync.licenseStatus == LicenseStatus.ACTIVE_YEARLY ->
                                    "Licence 1 An activée !"
                                sync.synced -> "Synchronisé (${sync.statusNote})"
                                else -> sync.statusNote.ifBlank { "Aucune activation détectée pour cette MAC/Key" }
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            if (sync.synced && sync.licenseStatus == LicenseStatus.ACTIVE_LIFETIME) {
                                route = ProRoute.HOME
                            }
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
                    isLifetime = isLifetime,
                    activePlaylist = activePlaylist,
                    settings = localSettings,
                    liveCategoriesCount = liveCategories.size,
                    moviesCategoriesCount = movieCategories.size,
                    seriesCategoriesCount = seriesCategories.size,
                    watchProgressCount = continueWatching.size,
                    onSelectLanguage = { lang ->
                        persistSettingsOnly(localSettings.copy(language = lang))
                    },
                    onUpdateEpgShift = { shift ->
                        persistSettingsOnly(localSettings.copy(epgTimeShiftHours = shift.coerceIn(-12, 12)))
                    },
                    onUpdateTmdbKey = { key ->
                        persistSettingsOnly(localSettings.copy(tmdbApiKey = key.trim()))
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
                        scope.launch(Dispatchers.IO) {
                            liveChannels.filter { it.isFavorite }.forEach { mediaDao.setChannelFavorite(it.id, false) }
                        }
                        Toast.makeText(context, "Favoris effacés", Toast.LENGTH_SHORT).show()
                    },
                    onClearWatchProgress = {
                        scope.launch(Dispatchers.IO) { mediaDao.clearWatchProgress() }
                        Toast.makeText(context, "Progression réinitialisée", Toast.LENGTH_SHORT).show()
                    },
                    onClearAllPlaylistsData = {
                        scope.launch(Dispatchers.IO) {
                            mediaDao.clearCatalogTables()
                            mediaDao.clearEpg()
                            mediaDao.clearWatchProgress()
                        }
                        persistSettingsAndReload(
                            localSettings.copy(
                                playlists = emptyList(),
                                favoriteChannelIds = emptySet(),
                                recentChannelIds = emptyList()
                            )
                        )
                        Toast.makeText(context, "Toutes les données ont été réinitialisées", Toast.LENGTH_SHORT).show()
                    },
                    onClose = { route = ProRoute.HOME }
                )
            }

            ProRoute.LIVE_TV, ProRoute.REPLAY -> {
                val isReplay = route == ProRoute.REPLAY
                val displayChannels = if (isReplay && activePlaylist == null) emptyList() else liveChannels
                val currentPreview = activeChannel?.takeIf { displayChannels.isNotEmpty() }
                    ?: displayChannels.firstOrNull()

                LiveTvThreeColumnScreen(
                    screenTitle = if (isReplay) "Replay" else "Live TV",
                    categories = if (isReplay && activePlaylist == null) emptyList() else liveCategories,
                    channels = displayChannels,
                    selectedCategoryId = selectedLiveCategoryId,
                    previewChannel = currentPreview,
                    previewEpg = activeChannelEpg,
                    searchQuery = liveSearchQuery,
                    parentalEnabled = localSettings.parentalEnabled,
                    parentalPin = localSettings.parentalPin,
                    unlockedCategoryIds = unlockedCategoryIds,
                    onUnlockCategory = { catId -> unlockedCategoryIds = unlockedCategoryIds + catId },
                    onBack = { route = ProRoute.HOME },
                    onReload = { reloadNonce += 1 },
                    onOpenMultiScreen = { route = ProRoute.MULTI_SCREEN },
                    onSearchChange = { liveSearchQuery = it },
                    onSelectCategory = { selectedLiveCategoryId = it },
                    onSelectChannelPlay = { ch ->
                        // 1 single click -> plays immediately inside inline Mini-Player
                        activeChannel = ch
                    },
                    onToggleFavorite = { ch ->
                        val nextFav = !ch.isFavorite
                        val updatedFavs = if (nextFav) {
                            localSettings.favoriteChannelIds + ch.id
                        } else {
                            localSettings.favoriteChannelIds - ch.id
                        }
                        persistSettingsOnly(localSettings.copy(favoriteChannelIds = updatedFavs))
                        scope.launch(Dispatchers.IO) { mediaDao.setChannelFavorite(ch.id, nextFav) }
                        if (activeChannel?.id == ch.id) {
                            activeChannel = ch.copy(isFavorite = nextFav)
                        }
                    },
                    onOpenFullscreen = { ch ->
                        // Double click -> opens Fullscreen immediately
                        activeChannel = ch
                        playingMediaId = ch.id
                        playingTitle = ch.name
                        playingSubtitle = activeChannelEpg?.currentTitle?.ifBlank { ch.currentProgramTitle }
                            ?: ch.currentProgramTitle
                        playingPosterUrl = ch.logoUrl
                        playingUrl = ch.streamUrl
                        playingIsLive = true
                        playingStartPositionMs = 0L
                        returnRoute = route
                        route = ProRoute.FULLSCREEN
                    },
                    miniPlayerContent = { ch ->
                        Media3InlineMiniPlayer(
                            streamUrl = ch.streamUrl,
                            channelName = ch.name,
                            okHttpClient = okHttpClient,
                            useSoftwareDecoder = syncedUseSwDecoder,
                            onDoubleClickFullscreen = {
                                activeChannel = ch
                                playingMediaId = ch.id
                                playingTitle = ch.name
                                playingSubtitle = activeChannelEpg?.currentTitle?.ifBlank { ch.currentProgramTitle }
                                    ?: ch.currentProgramTitle
                                playingPosterUrl = ch.logoUrl
                                playingUrl = ch.streamUrl
                                playingIsLive = true
                                playingStartPositionMs = 0L
                                returnRoute = route
                                route = ProRoute.FULLSCREEN
                            }
                        )
                    }
                )
            }

            ProRoute.MULTI_SCREEN -> {
                MultiScreenLiveScreen(
                    allChannels = liveChannels,
                    initialChannel = activeChannel,
                    okHttpClient = okHttpClient,
                    onOpenFullscreen = { ch ->
                        activeChannel = ch
                        playingMediaId = ch.id
                        playingTitle = ch.name
                        playingSubtitle = ch.currentProgramTitle
                        playingPosterUrl = ch.logoUrl
                        playingUrl = ch.streamUrl
                        playingIsLive = true
                        playingStartPositionMs = 0L
                        returnRoute = ProRoute.MULTI_SCREEN
                        route = ProRoute.FULLSCREEN
                    },
                    onBack = { route = ProRoute.LIVE_TV }
                )
            }

            ProRoute.DOWNLOADS -> {
                DownloadsOfflineScreen(
                    downloads = downloads,
                    onPlayOffline = { item ->
                        val localFile = File(item.localFilePath)
                        if (localFile.exists()) {
                            launchVodOrOfflinePlayback(
                                mediaId = item.id,
                                title = item.title,
                                subtitle = "Hors-ligne · ${item.subtitle}",
                                posterUrl = item.posterUrl,
                                streamUrl = Uri.fromFile(localFile).toString(),
                                originRoute = ProRoute.DOWNLOADS
                            )
                        } else {
                            Toast.makeText(context, "Fichier local introuvable", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onPause = { id -> scope.launch { offlineDownloadManager.pauseDownload(id) } },
                    onResume = { id -> scope.launch { offlineDownloadManager.resumeDownload(id) } },
                    onDelete = { id -> scope.launch { offlineDownloadManager.cancelAndDeleteDownload(id) } },
                    onBack = { route = ProRoute.HOME }
                )
            }

            ProRoute.MOVIES -> {
                VodCatalogProScreen(
                    title = "Films",
                    isSeriesCatalog = false,
                    categories = movieCategories,
                    items = vodMovies,
                    downloads = downloads,
                    selectedCategoryId = selectedMovieCategoryId,
                    searchQuery = movieSearchQuery,
                    onSelectCategory = { selectedMovieCategoryId = it },
                    onSearchChange = { movieSearchQuery = it },
                    onReload = { reloadNonce += 1 },
                    onBack = { route = ProRoute.HOME },
                    onOpenPlaylists = { route = ProRoute.PLAYLISTS },
                    onToggleFavorite = { vod ->
                        scope.launch(Dispatchers.IO) { mediaDao.setVodFavorite(vod.id, !vod.isFavorite) }
                    },
                    onLoadMovieDetails = { vod ->
                        m3uParser.fetchVodFullDetails(vod, activePlaylist, localSettings.tmdbApiKey)
                    },
                    onLoadSeriesDetails = {
                        com.diamondplus.player.data.remote.SeriesFullDetails()
                    },
                    onDownloadItem = { id, title, subtitle, mediaType, posterUrl, streamUrl ->
                        scope.launch {
                            offlineDownloadManager.enqueueDownload(
                                id = id,
                                title = title,
                                subtitle = subtitle,
                                mediaType = mediaType,
                                posterUrl = posterUrl,
                                streamUrl = streamUrl
                            )
                        }
                    },
                    onPlayStream = { mediaId, title, subtitle, posterUrl, streamUrl ->
                        launchVodOrOfflinePlayback(
                            mediaId = mediaId,
                            title = title,
                            subtitle = subtitle,
                            posterUrl = posterUrl,
                            streamUrl = streamUrl,
                            originRoute = ProRoute.MOVIES
                        )
                    }
                )
            }

            ProRoute.SERIES -> {
                VodCatalogProScreen(
                    title = "Séries",
                    isSeriesCatalog = true,
                    categories = seriesCategories,
                    items = vodSeries,
                    downloads = downloads,
                    selectedCategoryId = selectedSeriesCategoryId,
                    searchQuery = seriesSearchQuery,
                    onSelectCategory = { selectedSeriesCategoryId = it },
                    onSearchChange = { seriesSearchQuery = it },
                    onReload = { reloadNonce += 1 },
                    onBack = { route = ProRoute.HOME },
                    onOpenPlaylists = { route = ProRoute.PLAYLISTS },
                    onToggleFavorite = { vod ->
                        scope.launch(Dispatchers.IO) { mediaDao.setVodFavorite(vod.id, !vod.isFavorite) }
                    },
                    onLoadMovieDetails = { vod -> vod },
                    onLoadSeriesDetails = { series ->
                        m3uParser.fetchSeriesFullDetails(series, localSettings.tmdbApiKey)
                    },
                    onDownloadItem = { id, title, subtitle, mediaType, posterUrl, streamUrl ->
                        scope.launch {
                            offlineDownloadManager.enqueueDownload(
                                id = id,
                                title = title,
                                subtitle = subtitle,
                                mediaType = mediaType,
                                posterUrl = posterUrl,
                                streamUrl = streamUrl
                            )
                        }
                    },
                    onPlayStream = { mediaId, title, subtitle, posterUrl, streamUrl ->
                        launchVodOrOfflinePlayback(
                            mediaId = mediaId,
                            title = title,
                            subtitle = subtitle,
                            posterUrl = posterUrl,
                            streamUrl = streamUrl,
                            originRoute = ProRoute.SERIES
                        )
                    }
                )
            }

            ProRoute.FULLSCREEN -> {
                Media3FullscreenPlayer(
                    mediaId = playingMediaId,
                    title = playingTitle,
                    epgSubtitle = playingSubtitle,
                    epgNowNext = if (playingIsLive) activeChannelEpg else null,
                    streamUrl = playingUrl,
                    startPositionMs = playingStartPositionMs,
                    isLiveStream = playingIsLive,
                    isInPipMode = isInPipMode,
                    useSoftwareDecoder = syncedUseSwDecoder,
                    okHttpClient = okHttpClient,
                    quickZapCategories = liveCategories,
                    quickZapChannels = liveChannels,
                    selectedZapCategoryId = selectedLiveCategoryId,
                    onSelectZapCategory = { selectedLiveCategoryId = it },
                    onSelectZapChannel = { ch ->
                        activeChannel = ch
                        playingMediaId = ch.id
                        playingTitle = ch.name
                        playingSubtitle = ch.currentProgramTitle
                        playingPosterUrl = ch.logoUrl
                        playingUrl = ch.streamUrl
                        playingIsLive = true
                        playingStartPositionMs = 0L
                    },
                    onSaveProgress = { posMs, durMs ->
                        if (!playingIsLive && playingMediaId.isNotBlank()) {
                            scope.launch(Dispatchers.IO) {
                                mediaDao.upsertWatchProgress(
                                    WatchProgressEntity(
                                        mediaId = playingMediaId,
                                        title = playingTitle,
                                        subtitle = playingSubtitle,
                                        mediaType = if (returnRoute == ProRoute.SERIES) "episode" else "movie",
                                        posterUrl = playingPosterUrl,
                                        streamUrl = playingUrl,
                                        positionMs = posMs,
                                        durationMs = durMs,
                                        updatedAt = System.currentTimeMillis()
                                    )
                                )
                            }
                        }
                    },
                    onRequestPip = onRequestPip,
                    onChannelUp = {
                        if (playingIsLive && liveChannels.isNotEmpty()) {
                            val idx = liveChannels.indexOfFirst { it.id == activeChannel?.id }.coerceAtLeast(0)
                            val next = liveChannels[(idx + 1) % liveChannels.size]
                            activeChannel = next
                            playingMediaId = next.id
                            playingTitle = next.name
                            playingSubtitle = next.currentProgramTitle
                            playingPosterUrl = next.logoUrl
                            playingUrl = next.streamUrl
                        }
                    },
                    onChannelDown = {
                        if (playingIsLive && liveChannels.isNotEmpty()) {
                            val idx = liveChannels.indexOfFirst { it.id == activeChannel?.id }.coerceAtLeast(0)
                            val prev = liveChannels[(idx - 1 + liveChannels.size) % liveChannels.size]
                            activeChannel = prev
                            playingMediaId = prev.id
                            playingTitle = prev.name
                            playingSubtitle = prev.currentProgramTitle
                            playingPosterUrl = prev.logoUrl
                            playingUrl = prev.streamUrl
                        }
                    },
                    onExit = { route = returnRoute }
                )
            }
        }
    }
}
