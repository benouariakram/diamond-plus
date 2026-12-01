package com.diamondplus.player

import android.os.Bundle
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
import com.diamondplus.player.data.local.CategoryEntity
import com.diamondplus.player.data.local.ChannelEntity
import com.diamondplus.player.data.local.LocalPlaylistStore
import com.diamondplus.player.data.local.OfflineDownloadManager
import com.diamondplus.player.data.local.PlayerLocalSettings
import com.diamondplus.player.data.local.SavedPlaylistConfig
import com.diamondplus.player.data.local.VodEntity
import com.diamondplus.player.data.remote.M3uParser
import com.diamondplus.player.data.remote.XtreamServerAccountInfo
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
    CATEGORY_MANAGER,
    DOWNLOADS,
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

    @Inject
    lateinit var downloadManager: OfflineDownloadManager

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
                    localPlaylistStore = localPlaylistStore,
                    downloadManager = downloadManager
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
    downloadManager: OfflineDownloadManager,
    viewModel: DiamondMainViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val startupState by viewModel.startupState.collectAsState()
    val downloads by downloadManager.downloads.collectAsState()

    var route by remember { mutableStateOf(ProRoute.SPLASH_SETUP) }
    var returnRoute by remember { mutableStateOf(ProRoute.LIVE_TV) }
    var postReloadRoute by remember { mutableStateOf(ProRoute.HOME) }
    var categoryManagerTarget by remember { mutableStateOf("live") }
    var setupProgress by remember { mutableIntStateOf(15) }
    var setupStep by remember { mutableIntStateOf(0) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    var localSettings by remember { mutableStateOf(PlayerLocalSettings()) }
    var serverAccountInfo by remember { mutableStateOf<XtreamServerAccountInfo?>(null) }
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
    var playingIsLiveTv by remember { mutableStateOf(true) }
    var playingItemId by remember { mutableStateOf("") }
    var playingInitialPosMs by remember { mutableLongStateOf(0L) }

    fun persistSettingsOnly(updated: PlayerLocalSettings) {
        localSettings = updated
        scope.launch { localPlaylistStore.saveSettings(updated) }
    }

    fun persistSettingsAndReload(updated: PlayerLocalSettings, targetAfterReload: ProRoute = ProRoute.HOME) {
        localSettings = updated
        postReloadRoute = targetAfterReload
        scope.launch {
            localPlaylistStore.saveSettings(updated)
            reloadNonce += 1
        }
    }

    fun triggerReload(targetAfterReload: ProRoute) {
        postReloadRoute = targetAfterReload
        reloadNonce += 1
    }

    fun recordRecentChannel(channelId: String) {
        val updated = (listOf(channelId) + localSettings.recentChannelIds.filterNot { it == channelId }).take(40)
        persistSettingsOnly(localSettings.copy(recentChannelIds = updated))
    }

    fun recordRecentVod(vodId: String) {
        if (vodId.isBlank()) return
        val updated = (listOf(vodId) + localSettings.recentVodIds.filterNot { it == vodId }).take(40)
        persistSettingsOnly(localSettings.copy(recentVodIds = updated))
    }

    fun toggleHiddenCategory(catId: String) {
        val next = localSettings.hiddenCategories.toMutableSet().apply {
            if (!add(catId)) remove(catId)
        }
        persistSettingsOnly(localSettings.copy(hiddenCategories = next))
    }

    fun toggleHiddenGroupPrefix(catIds: List<String>) {
        val allHidden = catIds.isNotEmpty() && catIds.all { it in localSettings.hiddenCategories }
        val next = localSettings.hiddenCategories.toMutableSet().apply {
            if (allHidden) removeAll(catIds.toSet()) else addAll(catIds)
        }
        persistSettingsOnly(localSettings.copy(hiddenCategories = next))
    }

    fun adjustEpgOffset(delta: Int) {
        val clamped = (localSettings.epgTimeOffsetHours + delta).coerceIn(-12, 12)
        persistSettingsOnly(localSettings.copy(epgTimeOffsetHours = clamped))
    }

    // Full Startup & Reload Pipeline: Cloud Sync -> Merge Playlists -> Fast Unlimited Streaming Parse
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

        val chosenFormat = effectiveSettings.preferredStreamFormat.ifBlank { syncedStreamFormat }

        if (activePl != null) {
            setupStep = 2
            setupProgress = 36
            val loadAttempt = runCatching {
                m3uParser.loadPlaylistBundle(
                    config = activePl,
                    preferredStreamFormat = chosenFormat,
                    onProgress = { step, pct ->
                        setupStep = step
                        setupProgress = pct
                    }
                )
            }
            loadAttempt.onSuccess { bundle ->
                categories = bundle.liveCategories
                channels = bundle.liveChannels
                selectedCategoryId = "ALL"
                if (activeChannel == null || bundle.liveChannels.none { it.id == activeChannel?.id }) {
                    activeChannel = bundle.liveChannels.firstOrNull()
                }
                movieCategories = bundle.movieCategories
                vodMovies = bundle.movies
                seriesCategories = bundle.seriesCategories
                vodSeries = bundle.series
                serverAccountInfo = bundle.accountInfo

                loadStatusMessage = "Prêt : ${bundle.summary}"
                Toast.makeText(context, "Playlist chargée : ${bundle.summary}", Toast.LENGTH_LONG).show()
            }.onFailure { err ->
                val reason = err.message ?: "Impossible de charger la playlist"
                loadStatusMessage = "Erreur : $reason"
                Toast.makeText(context, "Erreur playlist : $reason", Toast.LENGTH_LONG).show()
            }
        } else {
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
            serverAccountInfo = null
            activeChannel = channels.firstOrNull()
            loadStatusMessage = if (cloudResult.synced) {
                "Cloud synchronisé · Ajoutez une playlist"
            } else {
                "Ajoutez votre playlist M3U / Xtream"
            }
            delay(220)
        }

        setupStep = 5
        setupProgress = 100
        delay(150)
        route = postReloadRoute
        postReloadRoute = ProRoute.HOME
    }

    val credentials = when (val s = startupState) {
        is AppStartupState.Ready -> s.credentials
        is AppStartupState.Expired -> s.credentials
        else -> DeviceCredentials("00:1A:79:00:00:00", "000000", "00_1A_79_00_00_00")
    }

    val isLifetime = (startupState as? AppStartupState.Ready)?.licenseStatus == LicenseStatus.ACTIVE_LIFETIME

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

    val effectiveSwDecoder = when (localSettings.preferredDecoder.lowercase()) {
        "sw" -> true
        "hw" -> false
        else -> syncedUseSwDecoder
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
                    accountInfo = serverAccountInfo,
                    planDaysLabel = planDaysLabel,
                    isLifetime = isLifetime,
                    channelsCount = channels.size,
                    moviesCount = vodMovies.size,
                    seriesCount = vodSeries.size,
                    downloadsCount = downloads.size,
                    loadStatusMessage = loadStatusMessage,
                    onOpenDeviceUpgrade = {
                        if (isLifetime) {
                            Toast.makeText(context, "Licence Lifetime Active — accès illimité activé !", Toast.LENGTH_SHORT).show()
                        } else {
                            route = ProRoute.UPGRADE
                        }
                    },
                    onReload = { triggerReload(ProRoute.HOME) },
                    onOpenSettings = { route = ProRoute.SETTINGS },
                    onOpenPlaylists = { route = ProRoute.PLAYLISTS },
                    onOpenReplay = { route = ProRoute.REPLAY },
                    onOpenDownloads = { route = ProRoute.DOWNLOADS },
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
                    onReloadPlaylists = { triggerReload(ProRoute.HOME) },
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
                            if (sync.synced && sync.licenseStatus == LicenseStatus.ACTIVE_LIFETIME) {
                                route = ProRoute.HOME
                            }
                            if (sync.synced && sync.playlists.isNotEmpty()) {
                                triggerReload(ProRoute.HOME)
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
                    accountInfo = serverAccountInfo,
                    settings = localSettings,
                    liveCategoriesCount = categories.size,
                    moviesCategoriesCount = movieCategories.size,
                    seriesCategoriesCount = seriesCategories.size,
                    onSelectLanguage = { lang ->
                        persistSettingsOnly(localSettings.copy(language = lang))
                    },
                    onOpenCategoryManager = { target ->
                        categoryManagerTarget = target
                        route = ProRoute.CATEGORY_MANAGER
                    },
                    onAdjustEpgOffset = { delta -> adjustEpgOffset(delta) },
                    onUpdateDecoder = { mode ->
                        persistSettingsOnly(localSettings.copy(preferredDecoder = mode))
                        Toast.makeText(context, "Décodeur réglé sur : ${mode.uppercase()}", Toast.LENGTH_SHORT).show()
                    },
                    onUpdateStreamFormat = { fmt ->
                        persistSettingsAndReload(
                            localSettings.copy(preferredStreamFormat = fmt),
                            targetAfterReload = ProRoute.SETTINGS
                        )
                    },
                    onTestServerSpeed = {
                        val urlToPing = serverAccountInfo?.serverBaseUrl?.ifBlank { null }
                            ?: activePlaylist?.serverUrl?.ifBlank { null }
                            ?: activePlaylist?.m3uUrl.orEmpty()
                        m3uParser.measureServerLatencyMs(urlToPing)
                    },
                    onUpdateParental = { enabled, pin ->
                        persistSettingsOnly(localSettings.copy(parentalEnabled = enabled, parentalPin = pin))
                    },
                    onClearRecentlyWatched = {
                        persistSettingsOnly(localSettings.copy(recentChannelIds = emptyList(), recentVodIds = emptyList()))
                        Toast.makeText(context, "Historique effacé", Toast.LENGTH_SHORT).show()
                    },
                    onClearFavorites = {
                        persistSettingsOnly(localSettings.copy(favoriteChannelIds = emptySet(), favoriteVodIds = emptySet()))
                        Toast.makeText(context, "Favoris effacés", Toast.LENGTH_SHORT).show()
                    },
                    onClearWatchProgress = {
                        persistSettingsOnly(localSettings.copy(watchProgressMs = emptyMap()))
                        Toast.makeText(context, "Progression réinitialisée", Toast.LENGTH_SHORT).show()
                    },
                    onClearAllPlaylistsData = {
                        persistSettingsAndReload(
                            localSettings.copy(
                                playlists = emptyList(),
                                favoriteChannelIds = emptySet(),
                                recentChannelIds = emptyList(),
                                favoriteVodIds = emptySet(),
                                recentVodIds = emptyList(),
                                watchProgressMs = emptyMap(),
                                hiddenCategories = emptySet()
                            )
                        )
                        Toast.makeText(context, "Données réinitialisées", Toast.LENGTH_SHORT).show()
                    },
                    onClose = { route = ProRoute.HOME }
                )
            }

            ProRoute.CATEGORY_MANAGER -> {
                val (header, targetCats) = when (categoryManagerTarget) {
                    "movies" -> "Movies Categories" to movieCategories
                    "series" -> "Series Categories" to seriesCategories
                    else -> "Live TV Categories" to categories
                }
                CategoryVisibilityEditorScreen(
                    headerTitle = header,
                    categories = targetCats.filter { it.id != "ALL" },
                    hiddenCategories = localSettings.hiddenCategories,
                    showRecentlyWatching = if (categoryManagerTarget == "live") localSettings.showRecentlyWatching else null,
                    showFavoritesPinned = if (categoryManagerTarget == "live") localSettings.showFavoritesPinned else null,
                    onToggleShowRecent = { enabled ->
                        persistSettingsOnly(localSettings.copy(showRecentlyWatching = enabled))
                    },
                    onToggleShowFavorites = { enabled ->
                        persistSettingsOnly(localSettings.copy(showFavoritesPinned = enabled))
                    },
                    onToggleHideCategory = { catId -> toggleHiddenCategory(catId) },
                    onToggleHideGroupPrefix = { _, catIds -> toggleHiddenGroupPrefix(catIds) },
                    onResetAll = {
                        val idsToClear = targetCats.map { it.id }.toSet()
                        persistSettingsOnly(
                            localSettings.copy(hiddenCategories = localSettings.hiddenCategories - idsToClear)
                        )
                    },
                    onBack = { route = ProRoute.SETTINGS }
                )
            }

            ProRoute.DOWNLOADS -> {
                DownloadsProScreen(
                    downloads = downloads,
                    onBack = { route = ProRoute.HOME },
                    onPlayOffline = { title, subtitle, localUri, itemId ->
                        playingTitle = title
                        playingSubtitle = subtitle
                        playingUrl = localUri
                        playingIsLiveTv = false
                        playingItemId = itemId
                        playingInitialPosMs = localSettings.watchProgressMs[itemId] ?: 0L
                        returnRoute = ProRoute.DOWNLOADS
                        route = ProRoute.FULLSCREEN
                    },
                    onRetry = { id -> downloadManager.retryDownload(id) },
                    onCancel = { id -> downloadManager.cancelDownload(id) },
                    onDelete = { id -> downloadManager.deleteDownload(id) }
                )
            }

            ProRoute.LIVE_TV, ProRoute.REPLAY -> {
                val isReplay = route == ProRoute.REPLAY
                val effectiveCategories = if (isReplay && activePlaylist == null) emptyList() else categories
                val effectiveChannels = if (isReplay && activePlaylist == null) emptyList() else channels

                LiveTvThreeColumnScreen(
                    screenTitle = if (isReplay) "Replay" else "Live TV",
                    categories = effectiveCategories,
                    allChannels = effectiveChannels,
                    hiddenCategories = localSettings.hiddenCategories,
                    favoriteChannelIds = localSettings.favoriteChannelIds,
                    recentChannelIds = localSettings.recentChannelIds,
                    showRecentlyWatching = localSettings.showRecentlyWatching,
                    showFavoritesPinned = localSettings.showFavoritesPinned,
                    epgTimeOffsetHours = localSettings.epgTimeOffsetHours,
                    selectedCategoryId = selectedCategoryId,
                    previewChannel = if (effectiveChannels.isEmpty()) null else activeChannel,
                    searchQuery = searchQuery,
                    okHttpClient = okHttpClient,
                    useSoftwareDecoder = effectiveSwDecoder,
                    onLoadChannelEpg = { ch ->
                        m3uParser.fetchChannelEpg(
                            channel = ch,
                            accountInfo = serverAccountInfo,
                            epgOffsetHours = localSettings.epgTimeOffsetHours
                        )
                    },
                    onBack = { route = ProRoute.HOME },
                    onSwitchToMovies = { route = ProRoute.MOVIES },
                    onSwitchToSeries = { route = ProRoute.SERIES },
                    onReload = {
                        Toast.makeText(context, "Actualisation des chaînes & liens...", Toast.LENGTH_SHORT).show()
                        triggerReload(route)
                    },
                    onSearchChange = { searchQuery = it },
                    onSelectCategory = { selectedCategoryId = it },
                    onToggleFavoriteChannel = { channelId ->
                        val next = localSettings.favoriteChannelIds.toMutableSet().apply {
                            if (!add(channelId)) remove(channelId)
                        }
                        persistSettingsOnly(localSettings.copy(favoriteChannelIds = next))
                    },
                    onToggleHideCategory = { catId -> toggleHiddenCategory(catId) },
                    onToggleHideGroupPrefix = { _, catIds -> toggleHiddenGroupPrefix(catIds) },
                    onToggleShowRecent = { enabled ->
                        persistSettingsOnly(localSettings.copy(showRecentlyWatching = enabled))
                    },
                    onToggleShowFavorites = { enabled ->
                        persistSettingsOnly(localSettings.copy(showFavoritesPinned = enabled))
                    },
                    onResetHiddenCategories = {
                        val liveIds = categories.map { it.id }.toSet()
                        persistSettingsOnly(
                            localSettings.copy(hiddenCategories = localSettings.hiddenCategories - liveIds)
                        )
                    },
                    onAdjustEpgOffset = { delta -> adjustEpgOffset(delta) },
                    onStartPreviewChannel = { ch ->
                        activeChannel = ch
                        recordRecentChannel(ch.id)
                    },
                    onOpenFullscreen = { ch ->
                        activeChannel = ch
                        recordRecentChannel(ch.id)
                        playingTitle = ch.name
                        playingSubtitle = ch.currentProgramTitle
                        playingUrl = ch.streamUrl
                        playingIsLiveTv = true
                        playingItemId = ch.id
                        playingInitialPosMs = 0L
                        returnRoute = route
                        route = ProRoute.FULLSCREEN
                    }
                )
            }

            ProRoute.MOVIES -> {
                VodCatalogProScreen(
                    title = "Movies",
                    categories = movieCategories,
                    items = vodMovies,
                    hiddenCategories = localSettings.hiddenCategories,
                    favoriteVodIds = localSettings.favoriteVodIds,
                    watchProgressMs = localSettings.watchProgressMs,
                    downloads = downloads,
                    onBack = { route = ProRoute.HOME },
                    onSwitchToLiveTv = { route = ProRoute.LIVE_TV },
                    onSwitchToOtherVod = { route = ProRoute.SERIES },
                    onOpenDownloads = { route = ProRoute.DOWNLOADS },
                    onReload = {
                        Toast.makeText(context, "Actualisation des films...", Toast.LENGTH_SHORT).show()
                        triggerReload(ProRoute.MOVIES)
                    },
                    onOpenPlaylists = { route = ProRoute.PLAYLISTS },
                    onToggleFavoriteVod = { vodId ->
                        val next = localSettings.favoriteVodIds.toMutableSet().apply {
                            if (!add(vodId)) remove(vodId)
                        }
                        persistSettingsOnly(localSettings.copy(favoriteVodIds = next))
                    },
                    onToggleHideCategory = { catId -> toggleHiddenCategory(catId) },
                    onResetHiddenCategories = {
                        val movieCatIds = movieCategories.map { it.id }.toSet()
                        persistSettingsOnly(
                            localSettings.copy(hiddenCategories = localSettings.hiddenCategories - movieCatIds)
                        )
                    },
                    onLoadVodDetail = { vod ->
                        m3uParser.fetchXtreamVodDetail(vod = vod, accountInfo = serverAccountInfo)
                    },
                    onLoadSeriesDetail = { vod ->
                        m3uParser.fetchXtreamSeriesDetail(vod)
                    },
                    onStartDownload = { id, title, subtitle, mediaType, posterUrl, streamUrl ->
                        downloadManager.startDownload(
                            id = id,
                            title = title,
                            subtitle = subtitle,
                            mediaType = mediaType,
                            posterUrl = posterUrl,
                            streamUrl = streamUrl
                        )
                    },
                    onPlayStream = { title, subtitle, streamUrl, itemId, resumeMs ->
                        recordRecentVod(itemId)
                        playingTitle = title
                        playingSubtitle = subtitle
                        playingUrl = streamUrl
                        playingIsLiveTv = false
                        playingItemId = itemId
                        playingInitialPosMs = resumeMs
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
                    hiddenCategories = localSettings.hiddenCategories,
                    favoriteVodIds = localSettings.favoriteVodIds,
                    watchProgressMs = localSettings.watchProgressMs,
                    downloads = downloads,
                    onBack = { route = ProRoute.HOME },
                    onSwitchToLiveTv = { route = ProRoute.LIVE_TV },
                    onSwitchToOtherVod = { route = ProRoute.MOVIES },
                    onOpenDownloads = { route = ProRoute.DOWNLOADS },
                    onReload = {
                        Toast.makeText(context, "Actualisation des séries...", Toast.LENGTH_SHORT).show()
                        triggerReload(ProRoute.SERIES)
                    },
                    onOpenPlaylists = { route = ProRoute.PLAYLISTS },
                    onToggleFavoriteVod = { vodId ->
                        val next = localSettings.favoriteVodIds.toMutableSet().apply {
                            if (!add(vodId)) remove(vodId)
                        }
                        persistSettingsOnly(localSettings.copy(favoriteVodIds = next))
                    },
                    onToggleHideCategory = { catId -> toggleHiddenCategory(catId) },
                    onResetHiddenCategories = {
                        val seriesCatIds = seriesCategories.map { it.id }.toSet()
                        persistSettingsOnly(
                            localSettings.copy(hiddenCategories = localSettings.hiddenCategories - seriesCatIds)
                        )
                    },
                    onLoadVodDetail = { vod ->
                        m3uParser.fetchXtreamVodDetail(vod = vod, accountInfo = serverAccountInfo)
                    },
                    onLoadSeriesDetail = { vod ->
                        m3uParser.fetchXtreamSeriesDetail(vod)
                    },
                    onStartDownload = { id, title, subtitle, mediaType, posterUrl, streamUrl ->
                        downloadManager.startDownload(
                            id = id,
                            title = title,
                            subtitle = subtitle,
                            mediaType = mediaType,
                            posterUrl = posterUrl,
                            streamUrl = streamUrl
                        )
                    },
                    onPlayStream = { title, subtitle, streamUrl, itemId, resumeMs ->
                        recordRecentVod(itemId)
                        playingTitle = title
                        playingSubtitle = subtitle
                        playingUrl = streamUrl
                        playingIsLiveTv = false
                        playingItemId = itemId
                        playingInitialPosMs = resumeMs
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
                    isLiveTv = playingIsLiveTv,
                    initialPositionMs = playingInitialPosMs,
                    useSoftwareDecoder = effectiveSwDecoder,
                    okHttpClient = okHttpClient,
                    liveCategories = categories.filter { it.id !in localSettings.hiddenCategories },
                    liveChannels = channels,
                    currentCategoryId = selectedCategoryId,
                    onSelectChannelFromDrawer = { ch ->
                        activeChannel = ch
                        recordRecentChannel(ch.id)
                        playingTitle = ch.name
                        playingSubtitle = ch.currentProgramTitle
                        playingUrl = ch.streamUrl
                        playingIsLiveTv = true
                        playingItemId = ch.id
                        playingInitialPosMs = 0L
                    },
                    onProgressUpdate = { posMs ->
                        if (!playingIsLiveTv && playingItemId.isNotBlank() && posMs > 5_000L) {
                            val updatedProgress = localSettings.watchProgressMs.toMutableMap().apply {
                                put(playingItemId, posMs)
                            }
                            persistSettingsOnly(localSettings.copy(watchProgressMs = updatedProgress))
                        }
                    },
                    onChannelUp = {
                        if (playingIsLiveTv && channels.isNotEmpty()) {
                            val idx = channels.indexOfFirst { it.id == activeChannel?.id }.coerceAtLeast(0)
                            val next = channels[(idx + 1) % channels.size]
                            activeChannel = next
                            recordRecentChannel(next.id)
                            playingTitle = next.name
                            playingSubtitle = next.currentProgramTitle
                            playingUrl = next.streamUrl
                        }
                    },
                    onChannelDown = {
                        if (playingIsLiveTv && channels.isNotEmpty()) {
                            val idx = channels.indexOfFirst { it.id == activeChannel?.id }.coerceAtLeast(0)
                            val prev = channels[(idx - 1 + channels.size) % channels.size]
                            activeChannel = prev
                            recordRecentChannel(prev.id)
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
