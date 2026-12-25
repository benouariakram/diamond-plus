package com.diamondplus.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.diamondplus.player.core.identity.DeviceCredentials
import com.diamondplus.player.data.local.*
import com.diamondplus.player.data.remote.CloudUserState
import com.diamondplus.player.data.remote.CloudWatchProgress
import com.diamondplus.player.data.remote.DiamondCloudSyncService
import com.diamondplus.player.data.remote.EpgManager
import com.diamondplus.player.data.remote.EpgNowNext
import com.diamondplus.player.data.remote.M3uParser
import com.diamondplus.player.data.remote.SeriesRichDetail
import com.diamondplus.player.data.remote.SportsManager
import com.diamondplus.player.data.remote.SportsMatchItem
import com.diamondplus.player.data.remote.VodRichDetail
import com.diamondplus.player.data.remote.XtreamServerAccountInfo
import com.diamondplus.player.ui.livetv.LiveTvThreeColumnScreen
import com.diamondplus.player.ui.livetv.MultiScreenLiveScreen
import com.diamondplus.player.ui.player.Media3FullscreenPlayer
import com.diamondplus.player.ui.screens.*
import com.diamondplus.player.ui.sports.SportsHubScreen
import com.diamondplus.player.ui.sports.SportsHubSessionState
import com.diamondplus.player.ui.splash.AppStartupState
import com.diamondplus.player.ui.splash.DiamondMainViewModel
import com.diamondplus.player.ui.splash.LicenseStatus
import coil.Coil
import com.diamondplus.player.ui.theme.DIAMOND_THEMES
import com.diamondplus.player.ui.theme.DiamondAppearancePrefs
import com.diamondplus.player.ui.theme.DiamondProColors
import com.diamondplus.player.ui.theme.LocalAppLanguage
import com.diamondplus.player.ui.theme.LocalAppearancePrefs
import com.diamondplus.player.ui.theme.applyImmersiveStickyBars
import com.diamondplus.player.ui.theme.buildDiamondTypography
import com.diamondplus.player.ui.theme.isCarDevice
import com.diamondplus.player.ui.theme.isTvDevice
import com.diamondplus.player.ui.theme.trLang
import com.diamondplus.player.ui.theme.tvOverscanSafePadding
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlin.math.ceil

private enum class ProRoute {
    SPLASH_SETUP,
    HOME,
    SEARCH,
    VOD_DETAIL,
    PLAYLISTS,
    UPGRADE,
    SETTINGS,
    ACCOUNT_INFO,
    LIVE_TV,
    SPORTS,
    MULTI_SCREEN,
    DOWNLOADS,
    RECORDINGS,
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
    lateinit var liveRecordingManager: LiveRecordingManager

    @Inject
    lateinit var localPlaylistStore: LocalPlaylistStore

    @Inject
    lateinit var sportsManager: SportsManager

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
                Toast.makeText(this, "PiP mode unavailable on this device", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, "PiP requires Android 8.0+", Toast.LENGTH_SHORT).show()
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
        if (!isInPictureInPictureMode) {
            applyImmersiveStickyBars(window)
        }
    }

    override fun onResume() {
        super.onResume()
        applyImmersiveStickyBars(window)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyImmersiveStickyBars(window)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyImmersiveStickyBars(window)
        if (isTvDevice(this) || isCarDevice(this)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        setContent {
            SideEffect {
                applyImmersiveStickyBars(window)
            }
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
                    liveRecordingManager = liveRecordingManager,
                    localPlaylistStore = localPlaylistStore,
                    sportsManager = sportsManager,
                    isInPipMode = isInPipModeState,
                    onFullscreenActiveChange = { active -> isFullscreenPlaying = active },
                    onRequestPip = { requestPipMode() }
                )
            }
        }
        applyImmersiveStickyBars(window)
    }
}

private fun mergeCloudAndLocalPlaylists(
    local: List<SavedPlaylistConfig>,
    cloud: List<SavedPlaylistConfig>,
    cloudSynced: Boolean
): List<SavedPlaylistConfig> {
    if (!cloudSynced) return local
    if (local.isEmpty()) return cloud
    if (cloud.isEmpty()) return local

    fun keyOf(p: SavedPlaylistConfig) =
        "${p.type.lowercase()}|${p.m3uUrl.trim()}|${p.serverUrl.trim()}|${p.username.trim()}"

    val cloudKeys = cloud.map { keyOf(it) }.toSet()
    val localUnpushed = local.filterNot { keyOf(it) in cloudKeys }
    val combined = cloud + localUnpushed
    if (combined.isEmpty()) return emptyList()
    val hasActive = combined.any { it.isActive }
    return if (hasActive) {
        combined
    } else {
        combined.mapIndexed { idx, item -> item.copy(isActive = idx == 0) }
    }
}

private fun playlistListSignature(list: List<SavedPlaylistConfig>): String =
    list.joinToString(";") { "${it.id}:${it.name}:${it.type}:${it.m3uUrl}:${it.serverUrl}:${it.username}:${it.password}:${it.isActive}" }

private fun normalizeCloudThemeId(raw: String): String? {
    val clean = raw.trim().lowercase()
    if (clean.isBlank()) return null
    val mapped = when (clean) {
        "sapphire_dark" -> "diamond_neon"
        "obsidian_pro" -> "diamond_oled"
        "midnight_cinema" -> "diamond_navy"
        else -> clean
    }
    return if (DIAMOND_THEMES.any { it.id == mapped }) mapped else null
}

private fun cloudLanguageCodeToDisplay(code: String): String? = when (code.trim().lowercase()) {
    "en" -> "English"
    "fr" -> "Français"
    "ar" -> "العربية"
    "es" -> "Español"
    "pt" -> "Português"
    "it" -> "Italiano"
    "ru" -> "Русский"
    "el" -> "Ελληνικά"
    else -> null
}

private fun displayLanguageToCloudCode(display: String): String = when (display.trim()) {
    "Français", "French", "fr" -> "fr"
    "العربية", "Arabic", "ar" -> "ar"
    "Español", "Spanish", "es" -> "es"
    "Português", "Portuguese", "pt" -> "pt"
    "Italiano", "Italian", "it" -> "it"
    "Русский", "Russian", "ru" -> "ru"
    "Ελληνικά", "Greek", "el" -> "el"
    else -> "en"
}

private fun localDecoderToCloudEngine(decoder: String): String =
    if (decoder.equals("sw", ignoreCase = true)) "exoplayer_sw" else "exoplayer_hw"

private fun buildCloudUserState(
    settings: PlayerLocalSettings,
    progressList: List<WatchProgressEntity>,
    updatedAtMs: Long = System.currentTimeMillis()
): CloudUserState {
    val byId = LinkedHashMap<String, CloudWatchProgress>()
    progressList.forEach { wp ->
        byId[wp.contentId] = CloudWatchProgress(
            contentId = wp.contentId,
            contentType = wp.contentType,
            seriesId = wp.seriesId,
            title = wp.title,
            subtitle = wp.subtitle,
            posterUrl = wp.posterUrl,
            streamUrl = wp.streamUrl,
            positionMs = wp.positionMs,
            durationMs = wp.durationMs,
            isCompleted = wp.isCompleted,
            lastUpdated = wp.lastUpdated
        )
    }
    settings.watchProgressMs.forEach { (id, posMs) ->
        if (posMs > 5_000L && id !in byId) {
            byId[id] = CloudWatchProgress(
                contentId = id,
                contentType = if (id.startsWith("ep_")) "EPISODE" else "MOVIE",
                positionMs = posMs,
                lastUpdated = updatedAtMs
            )
        }
    }
    return CloudUserState(
        favoriteChannelIds = settings.favoriteChannelIds.toList(),
        favoriteVodIds = settings.favoriteVodIds.toList(),
        recentChannelIds = settings.recentChannelIds.distinct().take(30),
        recentVodIds = settings.recentVodIds.distinct().take(30),
        watchProgress = byId.values.sortedByDescending { it.lastUpdated }.take(80),
        updatedAtMs = updatedAtMs
    )
}

private data class MergedUserStateResult(
    val settings: PlayerLocalSettings,
    val progressList: List<WatchProgressEntity>,
    val changedLocal: Boolean,
    val shouldPushToCloud: Boolean
)

private fun mergeCloudAndLocalUserState(
    localSettings: PlayerLocalSettings,
    localProgress: List<WatchProgressEntity>,
    cloudState: CloudUserState?,
    cloudSynced: Boolean
): MergedUserStateResult {
    if (!cloudSynced || cloudState == null) {
        return MergedUserStateResult(
            settings = localSettings,
            progressList = localProgress,
            changedLocal = false,
            shouldPushToCloud = cloudSynced && (
                localSettings.favoriteChannelIds.isNotEmpty() ||
                    localSettings.favoriteVodIds.isNotEmpty() ||
                    localSettings.recentChannelIds.isNotEmpty() ||
                    localSettings.recentVodIds.isNotEmpty() ||
                    localProgress.isNotEmpty() ||
                    localSettings.watchProgressMs.isNotEmpty()
                )
        )
    }

    val mergedFavCh = (localSettings.favoriteChannelIds + cloudState.favoriteChannelIds)
    val mergedFavVod = (localSettings.favoriteVodIds + cloudState.favoriteVodIds)
    val mergedRecCh = (localSettings.recentChannelIds + cloudState.recentChannelIds).distinct().take(30)
    val mergedRecVod = (localSettings.recentVodIds + cloudState.recentVodIds).distinct().take(30)

    val mergedProgressMap = LinkedHashMap<String, WatchProgressEntity>()
    localProgress.forEach { wp -> mergedProgressMap[wp.contentId] = wp }
    cloudState.watchProgress.forEach { cp ->
        val existing = mergedProgressMap[cp.contentId]
        val incoming = WatchProgressEntity(
            contentId = cp.contentId,
            contentType = cp.contentType.ifBlank { "MOVIE" },
            seriesId = cp.seriesId,
            title = cp.title,
            subtitle = cp.subtitle,
            posterUrl = cp.posterUrl,
            streamUrl = cp.streamUrl,
            positionMs = cp.positionMs,
            durationMs = cp.durationMs,
            isCompleted = cp.isCompleted,
            lastUpdated = cp.lastUpdated
        )
        if (existing == null || incoming.lastUpdated > existing.lastUpdated) {
            mergedProgressMap[cp.contentId] = incoming
        }
    }
    val mergedProgressList = mergedProgressMap.values.sortedByDescending { it.lastUpdated }

    val mergedWatchMs = LinkedHashMap<String, Long>()
    mergedProgressList.forEach { wp ->
        if (!wp.isCompleted && wp.positionMs > 5_000L) {
            mergedWatchMs[wp.contentId] = wp.positionMs
        }
    }
    localSettings.watchProgressMs.forEach { (id, pos) ->
        val prog = mergedProgressMap[id]
        if (pos > 5_000L && prog?.isCompleted != true && id !in mergedWatchMs) {
            mergedWatchMs[id] = pos
        }
    }

    val mergedSettings = localSettings.copy(
        favoriteChannelIds = mergedFavCh,
        favoriteVodIds = mergedFavVod,
        recentChannelIds = mergedRecCh,
        recentVodIds = mergedRecVod,
        watchProgressMs = mergedWatchMs
    )

    val localProgressMap = localProgress.associateBy { it.contentId }
    val roomChanged = mergedProgressList.any { mp ->
        val lp = localProgressMap[mp.contentId]
        lp == null || lp.lastUpdated != mp.lastUpdated || lp.positionMs != mp.positionMs || lp.isCompleted != mp.isCompleted
    }
    val changedLocal = mergedSettings != localSettings || roomChanged

    val cloudProgressMap = cloudState.watchProgress.associateBy { it.contentId }
    val cloudMissingOrStaleProgress = localProgress.any { lp ->
        val cp = cloudProgressMap[lp.contentId]
        cp == null || lp.lastUpdated > cp.lastUpdated
    }
    val shouldPushToCloud = mergedFavCh != cloudState.favoriteChannelIds.toSet() ||
        mergedFavVod != cloudState.favoriteVodIds.toSet() ||
        mergedRecCh != cloudState.recentChannelIds.distinct().take(30) ||
        mergedRecVod != cloudState.recentVodIds.distinct().take(30) ||
        cloudMissingOrStaleProgress

    return MergedUserStateResult(
        settings = mergedSettings,
        progressList = mergedProgressList,
        changedLocal = changedLocal,
        shouldPushToCloud = shouldPushToCloud
    )
}

private suspend fun applyRestoredStateToRoom(
    mediaDao: DiamondMediaDao,
    favChannelIds: Set<String>,
    favVodIds: Set<String>,
    progressList: List<WatchProgressEntity>
) = withContext(Dispatchers.IO) {
    if (progressList.isNotEmpty()) {
        progressList.chunked(500).forEach { chunk ->
            mediaDao.upsertWatchProgressList(chunk)
        }
    }
    mediaDao.clearAllChannelFavorites()
    if (favChannelIds.isNotEmpty()) {
        favChannelIds.toList().chunked(500).forEach { chunk ->
            mediaDao.setChannelsFavoriteByIds(chunk)
        }
    }
    mediaDao.clearAllVodFavorites()
    if (favVodIds.isNotEmpty()) {
        favVodIds.toList().chunked(500).forEach { chunk ->
            mediaDao.setVodsFavoriteByIds(chunk)
        }
    }
}

@Composable
private fun DiamondProRootHost(
    okHttpClient: OkHttpClient,
    m3uParser: M3uParser,
    epgManager: EpgManager,
    mediaDao: DiamondMediaDao,
    offlineDownloadManager: OfflineDownloadManager,
    liveRecordingManager: LiveRecordingManager,
    localPlaylistStore: LocalPlaylistStore,
    sportsManager: SportsManager,
    isInPipMode: Boolean,
    onFullscreenActiveChange: (Boolean) -> Unit,
    onRequestPip: () -> Unit,
    viewModel: DiamondMainViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val startupState by viewModel.startupState.collectAsState()

    var route by remember { mutableStateOf(ProRoute.SPLASH_SETUP) }
    var returnRoute by remember { mutableStateOf(ProRoute.LIVE_TV) }
    var multiScreenReturnRoute by remember { mutableStateOf(ProRoute.LIVE_TV) }
    var multiScreenSeedChannels by remember { mutableStateOf<List<ChannelEntity>>(emptyList()) }
    var setupProgress by remember { mutableIntStateOf(10) }
    var setupStep by remember { mutableIntStateOf(0) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var forceFullNetworkReload by remember { mutableStateOf(false) }
    var categoryManagerTarget by remember { mutableStateOf<String?>(null) }

    var localSettings by remember { mutableStateOf(PlayerLocalSettings()) }
    var accountInfo by remember { mutableStateOf<XtreamServerAccountInfo?>(null) }
    var loadStatusMessage by remember { mutableStateOf<String?>(null) }
    var syncedStreamFormat by remember { mutableStateOf("ts") }
    var syncedUseSwDecoder by remember { mutableStateOf(false) }
    var lastCloudSyncSignature by remember { mutableStateOf("") }
    var lastCloudPlaylistSignature by remember { mutableStateOf("") }
    var lastSyncedCloudUserStateSig by remember { mutableStateOf("") }
    var lastPushedUserStateJson by remember { mutableStateOf("") }
    var lastUserStatePushEpochMs by remember { mutableLongStateOf(0L) }
    var userStateDirtyPending by remember { mutableStateOf(false) }

    // Filter state (Live TV, Movies, Series, Universal Search) pushed directly to Room SQL queries so Mi Box TV never loads 150,000+ rows into heap
    var selectedLiveCategoryId by remember { mutableStateOf("ALL") }
    var liveSearchQuery by remember { mutableStateOf("") }
    var selectedMovieCategoryId by remember { mutableStateOf("ALL") }
    var movieSearchQuery by remember { mutableStateOf("") }
    var selectedSeriesCategoryId by remember { mutableStateOf("ALL") }
    var seriesSearchQuery by remember { mutableStateOf("") }
    var universalSearchQuery by remember { mutableStateOf("") }
    var activeDetailVod by remember { mutableStateOf<VodEntity?>(null) }
    var detailReturnRoute by remember { mutableStateOf(ProRoute.HOME) }
    val sportsSessionState = remember { SportsHubSessionState() }
    val moviesSessionState = remember { VodCatalogSessionState() }
    val seriesSessionState = remember { VodCatalogSessionState() }
    var unlockedCategoryIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    fun clearAllSearchQueries() {
        liveSearchQuery = ""
        movieSearchQuery = ""
        seriesSearchQuery = ""
        universalSearchQuery = ""
    }

    // Always auto-clear search queries whenever navigating away from a section or returning Home / Fullscreen
    LaunchedEffect(route) {
        if (route != ProRoute.LIVE_TV) liveSearchQuery = ""
        if (route != ProRoute.MOVIES) movieSearchQuery = ""
        if (route != ProRoute.SERIES) seriesSearchQuery = ""
        if (route != ProRoute.SEARCH) universalSearchQuery = ""
    }

    // Pause heavy catalog Room observers during SPLASH_SETUP so parallel bulk imports never contend for SQLite locks
    val isCatalogReady = route != ProRoute.SPLASH_SETUP

    // Lightweight Room reactive Flows using composite-indexed direct SQL queries for fast TV / Fire Stick loading
    val liveCategories by remember(isCatalogReady) {
        if (isCatalogReady) mediaDao.observeCategories("live") else flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    val totalLiveChannelsCount by remember(isCatalogReady) {
        if (isCatalogReady) mediaDao.observeChannelsCount() else flowOf(0)
    }.collectAsState(initial = 0)
    val liveChannelCountsRows by remember(isCatalogReady) {
        if (isCatalogReady) mediaDao.observeChannelCategoryCounts() else flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    val liveChannelCountsMap = remember(liveChannelCountsRows) {
        liveChannelCountsRows.associate { it.categoryId to it.count }
    }
    val effectiveLiveSqlCategory = if (selectedLiveCategoryId == "RECENT") "ALL" else selectedLiveCategoryId
    val allLiveChannels by remember(isCatalogReady, effectiveLiveSqlCategory, liveSearchQuery) {
        val q = liveSearchQuery.trim()
        when {
            !isCatalogReady -> flowOf(emptyList())
            q.isNotEmpty() -> mediaDao.searchChannelsGlobal(q, limit = 500)
            effectiveLiveSqlCategory == "ALL" -> mediaDao.observeAllChannels(limit = 2500)
            effectiveLiveSqlCategory == "FAV" -> mediaDao.observeFavoriteChannels()
            else -> mediaDao.observeChannelsByCategory(effectiveLiveSqlCategory, limit = 2500)
        }
    }.collectAsState(initial = emptyList())
    var recentChannelsList by remember { mutableStateOf<List<ChannelEntity>>(emptyList()) }
    LaunchedEffect(isCatalogReady, localSettings.recentChannelIds, allLiveChannels.size) {
        recentChannelsList = if (isCatalogReady && localSettings.recentChannelIds.isNotEmpty()) {
            runCatching {
                val byId = mediaDao.getChannelsByIds(localSettings.recentChannelIds.take(50))
                    .associateBy { it.id }
                localSettings.recentChannelIds.mapNotNull { id -> byId[id] }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
    }

    val movieCategories by remember(isCatalogReady) {
        if (isCatalogReady) mediaDao.observeCategories("vod") else flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    val totalMoviesCount by remember(isCatalogReady) {
        if (isCatalogReady) mediaDao.observeVodCount("movie") else flowOf(0)
    }.collectAsState(initial = 0)
    val movieCategoryCountsRows by remember(isCatalogReady) {
        if (isCatalogReady) mediaDao.observeVodCategoryCounts("movie") else flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    val movieCategoryCountsMap = remember(movieCategoryCountsRows) {
        movieCategoryCountsRows.associate { it.categoryId to it.count }
    }
    val allMovies by remember(isCatalogReady, selectedMovieCategoryId, movieSearchQuery) {
        val q = movieSearchQuery.trim()
        when {
            !isCatalogReady -> flowOf(emptyList())
            q.isNotEmpty() -> mediaDao.searchVodGlobal("movie", q, limit = 500)
            selectedMovieCategoryId == "ALL" || selectedMovieCategoryId == "VOD_ALL" ->
                mediaDao.observeAllVodByType("movie", limit = 1500)
            selectedMovieCategoryId == "FAVORITES" || selectedMovieCategoryId == "FAV" || selectedMovieCategoryId == "VOD_FAV" ->
                mediaDao.observeFavoriteVodByType("movie", limit = 1500)
            else -> mediaDao.observeVodByCategory("movie", selectedMovieCategoryId, limit = 1500)
        }
    }.collectAsState(initial = emptyList())

    val seriesCategories by remember(isCatalogReady) {
        if (isCatalogReady) mediaDao.observeCategories("series") else flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    val totalSeriesCount by remember(isCatalogReady) {
        if (isCatalogReady) mediaDao.observeVodCount("series") else flowOf(0)
    }.collectAsState(initial = 0)
    val seriesCategoryCountsRows by remember(isCatalogReady) {
        if (isCatalogReady) mediaDao.observeVodCategoryCounts("series") else flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    val seriesCategoryCountsMap = remember(seriesCategoryCountsRows) {
        seriesCategoryCountsRows.associate { it.categoryId to it.count }
    }
    val allSeries by remember(isCatalogReady, selectedSeriesCategoryId, seriesSearchQuery) {
        val q = seriesSearchQuery.trim()
        when {
            !isCatalogReady -> flowOf(emptyList())
            q.isNotEmpty() -> mediaDao.searchVodGlobal("series", q, limit = 500)
            selectedSeriesCategoryId == "ALL" || selectedSeriesCategoryId == "SER_ALL" ->
                mediaDao.observeAllVodByType("series", limit = 1500)
            selectedSeriesCategoryId == "FAVORITES" || selectedSeriesCategoryId == "FAV" || selectedSeriesCategoryId == "SER_FAV" ->
                mediaDao.observeFavoriteVodByType("series", limit = 1500)
            else -> mediaDao.observeVodByCategory("series", selectedSeriesCategoryId, limit = 1500)
        }
    }.collectAsState(initial = emptyList())

    // Strictly English (EN) shelves for Home Featured Movies, Latest Movies, and Latest Series
    val homeLatestMovies by produceState<List<VodEntity>>(
        initialValue = emptyList(),
        key1 = isCatalogReady,
        key2 = totalMoviesCount,
        key3 = movieCategories
    ) {
        if (!isCatalogReady) {
            value = emptyList()
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            val catMap = movieCategories.associate { it.id to it.name }
            val englishCatIds = movieCategories
                .filter { isEnglishCategoryNameForHome(it.name) }
                .map { it.id }
                .ifEmpty { listOf("__NONE__") }
            val candidates = runCatching {
                mediaDao.getEnglishVodForHome("movie", englishCatIds, limit = 160)
            }.getOrDefault(emptyList())
            val strictEnglish = candidates
                .filter { vod -> isEnglishVodItemForHome(vod, catMap[vod.categoryId].orEmpty()) }
                .distinctBy { it.id }
                .sortedByDescending { it.posterUrl.isNotBlank() }
                .take(24)
            if (strictEnglish.isNotEmpty()) {
                strictEnglish
            } else {
                val sample = runCatching { mediaDao.getSampleVodByType("movie", limit = 200) }.getOrDefault(emptyList())
                sample.filter { vod -> isEnglishVodItemForHome(vod, catMap[vod.categoryId].orEmpty()) }
                    .ifEmpty { sample }
                    .take(24)
            }
        }
    }

    val homeLatestSeries by produceState<List<VodEntity>>(
        initialValue = emptyList(),
        key1 = isCatalogReady,
        key2 = totalSeriesCount,
        key3 = seriesCategories
    ) {
        if (!isCatalogReady) {
            value = emptyList()
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            val catMap = seriesCategories.associate { it.id to it.name }
            val englishCatIds = seriesCategories
                .filter { isEnglishCategoryNameForHome(it.name) }
                .map { it.id }
                .ifEmpty { listOf("__NONE__") }
            val candidates = runCatching {
                mediaDao.getEnglishVodForHome("series", englishCatIds, limit = 160)
            }.getOrDefault(emptyList())
            val strictEnglish = candidates
                .filter { vod -> isEnglishVodItemForHome(vod, catMap[vod.categoryId].orEmpty()) }
                .distinctBy { it.id }
                .sortedByDescending { it.posterUrl.isNotBlank() }
                .take(24)
            if (strictEnglish.isNotEmpty()) {
                strictEnglish
            } else {
                val sample = runCatching { mediaDao.getSampleVodByType("series", limit = 200) }.getOrDefault(emptyList())
                sample.filter { vod -> isEnglishVodItemForHome(vod, catMap[vod.categoryId].orEmpty()) }
                    .ifEmpty { sample }
                    .take(24)
            }
        }
    }

    // Premier League & La Liga live/upcoming matches for Home Sports shelf
    var homeSportsMatches by remember { mutableStateOf<List<SportsMatchItem>>(emptyList()) }
    LaunchedEffect(isCatalogReady, reloadNonce) {
        if (isCatalogReady) {
            val loaded = runCatching { sportsManager.fetchFeaturedHomeFootballMatches() }
                .getOrDefault(emptyList())
            if (loaded.isNotEmpty()) {
                homeSportsMatches = loaded
            }
        }
    }

    // Universal cross-catalog search (searches Live TV + Movies + Series across ALL categories from anywhere)
    val activeAnySearchQuery = when (route) {
        ProRoute.LIVE_TV -> liveSearchQuery.trim()
        ProRoute.MOVIES -> movieSearchQuery.trim()
        ProRoute.SERIES -> seriesSearchQuery.trim()
        ProRoute.SEARCH -> universalSearchQuery.trim()
        else -> ""
    }
    val universalLiveResults by remember(activeAnySearchQuery) {
        if (activeAnySearchQuery.isNotEmpty()) {
            mediaDao.searchChannelsGlobal(activeAnySearchQuery, limit = 250)
        } else {
            flowOf(emptyList())
        }
    }.collectAsState(initial = emptyList())
    val universalMovieResults by remember(activeAnySearchQuery) {
        if (activeAnySearchQuery.isNotEmpty()) {
            mediaDao.searchVodGlobal("movie", activeAnySearchQuery, limit = 250)
        } else {
            flowOf(emptyList())
        }
    }.collectAsState(initial = emptyList())
    val universalSeriesResults by remember(activeAnySearchQuery) {
        if (activeAnySearchQuery.isNotEmpty()) {
            mediaDao.searchVodGlobal("series", activeAnySearchQuery, limit = 250)
        } else {
            flowOf(emptyList())
        }
    }.collectAsState(initial = emptyList())

    val continueWatching by mediaDao.observeContinueWatching().collectAsState(initial = emptyList())
    val allWatchProgress by mediaDao.observeAllWatchProgress().collectAsState(initial = emptyList())
    val watchProgressMap = remember(allWatchProgress) { allWatchProgress.associateBy { it.contentId } }

    val continueWatchingMovies by produceState<List<VodEntity>>(
        initialValue = emptyList(),
        key1 = allWatchProgress,
        key2 = localSettings.watchProgressMs,
        key3 = totalMoviesCount
    ) {
        value = withContext(Dispatchers.IO) {
            val roomEntries = allWatchProgress
                .filter { prog ->
                    !prog.isCompleted &&
                        prog.positionMs > 15_000L &&
                        (prog.contentType.equals("MOVIE", true) ||
                            (prog.seriesId.isNullOrBlank() && !prog.contentId.startsWith("ep_")))
                }
                .sortedByDescending { it.lastUpdated }
            val orderedIds = LinkedHashSet<String>()
            roomEntries.forEach { orderedIds.add(it.contentId) }
            localSettings.watchProgressMs.forEach { (id, posMs) ->
                val existing = watchProgressMap[id]
                if (posMs > 15_000L && !id.startsWith("ep_") && existing?.isCompleted != true) {
                    orderedIds.add(id)
                }
            }
            if (orderedIds.isEmpty()) return@withContext emptyList()
            val dbById = mediaDao.getVodItemsByIds(orderedIds.toList())
                .filter { it.mediaType.equals("movie", true) }
                .associateBy { it.id }
            val progressById = roomEntries.associateBy { it.contentId }
            orderedIds.mapNotNull { id ->
                dbById[id] ?: progressById[id]?.takeIf { it.streamUrl.isNotBlank() }?.let { prog ->
                    VodEntity(
                        id = prog.contentId,
                        title = prog.title.ifBlank { "Movie" },
                        mediaType = "movie",
                        categoryId = "ALL",
                        posterUrl = prog.posterUrl,
                        streamUrl = prog.streamUrl
                    )
                }
            }
        }
    }

    val continueWatchingSeries by produceState<List<VodEntity>>(
        initialValue = emptyList(),
        key1 = allWatchProgress,
        key2 = totalSeriesCount
    ) {
        value = withContext(Dispatchers.IO) {
            val seriesGroups = allWatchProgress
                .filter { prog ->
                    !prog.seriesId.isNullOrBlank() &&
                        (prog.positionMs > 15_000L || prog.isCompleted)
                }
                .groupBy { it.seriesId!! }
            if (seriesGroups.isEmpty()) return@withContext emptyList()
            val orderedSeriesIds = seriesGroups.entries
                .sortedByDescending { (_, entries) -> entries.maxOfOrNull { it.lastUpdated } ?: 0L }
                .map { it.key }
            val dbById = mediaDao.getVodItemsByIds(orderedSeriesIds)
                .filter { it.mediaType.equals("series", true) }
                .associateBy { it.id }
            orderedSeriesIds.mapNotNull { sid -> dbById[sid] }
        }
    }

    val downloads by offlineDownloadManager.downloads.collectAsState()
    val recordings by liveRecordingManager.recordings.collectAsState()

    // Active playback state
    var activeChannel by remember { mutableStateOf<ChannelEntity?>(null) }
    var activeChannelEpg by remember { mutableStateOf<EpgNowNext?>(null) }
    var playingMediaId by remember { mutableStateOf("") }
    var playingContentType by remember { mutableStateOf("MOVIE") }
    var playingSeriesId by remember { mutableStateOf<String?>(null) }
    var playingTitle by remember { mutableStateOf("") }
    var playingSubtitle by remember { mutableStateOf("") }
    var playingPosterUrl by remember { mutableStateOf("") }
    var playingUrl by remember { mutableStateOf("") }
    var playingIsLive by remember { mutableStateOf(true) }
    var playingStartPositionMs by remember { mutableLongStateOf(0L) }
    var playingEpisodeQueue by remember { mutableStateOf<List<EpisodePlaybackItem>>(emptyList()) }
    var playingEpisodeIndex by remember { mutableIntStateOf(-1) }

    // Programmatic Keep Screen On flag during video playback routes
    DisposableEffect(route) {
        val window = (context as? Activity)?.window
        val keepScreenOn = route == ProRoute.FULLSCREEN ||
            route == ProRoute.LIVE_TV ||
            route == ProRoute.MULTI_SCREEN
        if (keepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Keep Activity informed whether Fullscreen video is active (for Auto-PiP on Home press)
    LaunchedEffect(route) {
        onFullscreenActiveChange(route == ProRoute.FULLSCREEN)
    }

    // Automatically select the first live channel when channels load
    LaunchedEffect(allLiveChannels) {
        if (activeChannel == null && allLiveChannels.isNotEmpty()) {
            activeChannel = allLiveChannels.first()
        }
    }

    val activePlaylist = localSettings.playlists.firstOrNull { it.isActive }
        ?: localSettings.playlists.firstOrNull()

    val effectiveUseSwDecoder = when (localSettings.preferredDecoder.lowercase()) {
        "sw" -> true
        "hw" -> false
        else -> syncedUseSwDecoder
    }

    val effectiveStreamFormat = localSettings.preferredStreamFormat
        .ifBlank { syncedStreamFormat }
        .ifBlank { "ts" }

    // Real-time Localized EPG resolver (Room XMLTV + Xtream Short EPG fallback + Time Shift)
    LaunchedEffect(activeChannel?.id, localSettings.epgTimeOffsetHours, activePlaylist?.id) {
        val ch = activeChannel
        if (ch == null) {
            activeChannelEpg = null
        } else {
            activeChannelEpg = runCatching {
                epgManager.resolveNowNext(ch, activePlaylist, localSettings.epgTimeOffsetHours)
            }.getOrNull()
        }
    }

    fun persistSettingsOnly(updated: PlayerLocalSettings) {
        localSettings = updated
        scope.launch { localPlaylistStore.saveSettings(updated) }
    }

    fun persistSettingsAndReload(updated: PlayerLocalSettings, forceNetwork: Boolean = true) {
        localSettings = updated
        moviesSessionState.selectedItemForDetail = null
        seriesSessionState.selectedItemForDetail = null
        scope.launch {
            localPlaylistStore.saveSettings(updated)
            forceFullNetworkReload = forceNetwork
            reloadNonce += 1
        }
    }

    fun triggerManualRefresh() {
        moviesSessionState.selectedItemForDetail = null
        seriesSessionState.selectedItemForDetail = null
        forceFullNetworkReload = true
        reloadNonce += 1
    }

    fun toggleHideCategory(catId: String) {
        val next = if (catId in localSettings.hiddenCategories) {
            localSettings.hiddenCategories - catId
        } else {
            localSettings.hiddenCategories + catId
        }
        persistSettingsOnly(localSettings.copy(hiddenCategories = next))
    }

    fun toggleHideGroupPrefix(@Suppress("UNUSED_PARAMETER") prefix: String, catIds: List<String>) {
        val allHidden = catIds.all { it in localSettings.hiddenCategories }
        val next = if (allHidden) {
            localSettings.hiddenCategories - catIds.toSet()
        } else {
            localSettings.hiddenCategories + catIds.toSet()
        }
        persistSettingsOnly(localSettings.copy(hiddenCategories = next))
    }

    fun syncUserStateToCloud(
        settingsOverride: PlayerLocalSettings? = null,
        progressOverride: List<WatchProgressEntity>? = null,
        immediate: Boolean = false
    ) {
        val targetSettings = settingsOverride ?: localSettings
        val targetProgress = progressOverride ?: allWatchProgress
        val now = System.currentTimeMillis()
        if (!immediate && (now - lastUserStatePushEpochMs) < 15_000L) return

        val cloudState = buildCloudUserState(targetSettings, targetProgress, updatedAtMs = now)
        val contentSig = "${cloudState.favoriteChannelIds}|${cloudState.favoriteVodIds}|${cloudState.recentChannelIds}|${cloudState.recentVodIds}|${cloudState.watchProgress.joinToString(",") { "${it.contentId}:${it.positionMs}:${it.isCompleted}" }}"
        if (!immediate && contentSig == lastPushedUserStateJson) return

        lastPushedUserStateJson = contentSig
        lastUserStatePushEpochMs = now
        userStateDirtyPending = true
        scope.launch(Dispatchers.IO) {
            runCatching { viewModel.pushUserStateToCloud(cloudState) }
            userStateDirtyPending = false
        }
    }

    fun recordRecentChannel(channelId: String) {
        val nextRecents = (listOf(channelId) + localSettings.recentChannelIds.filterNot { it == channelId }).take(30)
        val updated = localSettings.copy(recentChannelIds = nextRecents)
        persistSettingsOnly(updated)
        syncUserStateToCloud(settingsOverride = updated, immediate = true)
    }

    fun recordRecentVod(mediaId: String, seriesId: String? = null) {
        val keyId = seriesId?.takeIf { it.isNotBlank() } ?: mediaId
        if (keyId.isBlank()) return
        val nextRecents = (listOf(keyId) + localSettings.recentVodIds.filterNot { it == keyId }).take(30)
        val updated = localSettings.copy(recentVodIds = nextRecents)
        persistSettingsOnly(updated)
        syncUserStateToCloud(settingsOverride = updated, immediate = true)
    }

    fun launchVodOrOfflinePlayback(
        mediaId: String,
        title: String,
        subtitle: String,
        posterUrl: String,
        streamUrl: String,
        originRoute: ProRoute,
        explicitStartMs: Long? = null,
        contentType: String = "MOVIE",
        seriesId: String? = null
    ) {
        recordRecentVod(mediaId = mediaId, seriesId = seriesId)
        scope.launch {
            val savedProgress = mediaDao.getWatchProgress(mediaId)
            val resumeMs = explicitStartMs
                ?: savedProgress?.takeIf { !it.isCompleted }?.positionMs
                ?: localSettings.watchProgressMs[mediaId]
                ?: 0L
            playingMediaId = mediaId
            playingContentType = contentType
            playingSeriesId = seriesId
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

    fun openLiveChannelFromSearch(ch: ChannelEntity, fromRoute: ProRoute) {
        clearAllSearchQueries()
        activeChannel = ch
        recordRecentChannel(ch.id)
        playingMediaId = ch.id
        playingTitle = ch.name
        playingSubtitle = ch.currentProgramTitle
        playingPosterUrl = ch.logoUrl
        playingUrl = ch.streamUrl
        playingIsLive = true
        playingStartPositionMs = 0L
        playingEpisodeQueue = emptyList()
        playingEpisodeIndex = -1
        returnRoute = if (fromRoute == ProRoute.SEARCH) ProRoute.LIVE_TV else fromRoute
        route = ProRoute.FULLSCREEN
    }

    fun openVodDetailFromSearch(vod: VodEntity, fromRoute: ProRoute) {
        clearAllSearchQueries()
        activeDetailVod = vod
        detailReturnRoute = if (fromRoute == ProRoute.SEARCH) ProRoute.HOME else fromRoute
        route = ProRoute.VOD_DETAIL
    }

    suspend fun clearAppCacheFilesAndEpg() = withContext(Dispatchers.IO) {
        runCatching {
            val loader = Coil.imageLoader(context)
            loader.memoryCache?.clear()
            loader.diskCache?.clear()
        }
        runCatching { okHttpClient.cache?.evictAll() }
        runCatching {
            context.cacheDir?.listFiles()?.forEach { file ->
                runCatching { file.deleteRecursively() }
            }
        }
        runCatching { mediaDao.clearEpg() }
    }

    // Helper for applying cloud sync state when Web Portal updates playlists, license, PIN, theme, language, or cache clear
    suspend fun applyCloudSyncCheck(showToastOnPlaylistChange: Boolean) {
        val (_, cloudResult) = viewModel.syncNow()
        if (!cloudResult.synced) return

        val incomingSig = cloudResult.syncSignature
        val incomingPlaylistSig = cloudResult.playlistOnlySignature
        val playlistSigChanged = incomingPlaylistSig.isNotBlank() &&
            lastCloudPlaylistSignature.isNotBlank() &&
            incomingPlaylistSig != lastCloudPlaylistSignature

        val mergedPlaylists = mergeCloudAndLocalPlaylists(
            local = localSettings.playlists,
            cloud = cloudResult.playlists,
            cloudSynced = cloudResult.synced
        )

        val playlistsChanged = playlistListSignature(mergedPlaylists) != playlistListSignature(localSettings.playlists)

        syncedStreamFormat = cloudResult.streamFormat
        syncedUseSwDecoder = cloudResult.playerEngine.equals("exoplayer_sw", ignoreCase = true)

        val resolvedParentalEnabled = cloudResult.parentalEnabled ?: localSettings.parentalEnabled
        val resolvedParentalPin = if (cloudResult.parentalPin.length == 4 && cloudResult.parentalPin.all { it.isDigit() }) {
            cloudResult.parentalPin
        } else {
            localSettings.parentalPin
        }
        val resolvedThemeId = normalizeCloudThemeId(cloudResult.theme) ?: localSettings.appThemeId
        val resolvedLanguage = cloudLanguageCodeToDisplay(cloudResult.language) ?: localSettings.language
        val resolvedStreamFormat = if (
            playlistSigChanged &&
            (cloudResult.streamFormat == "m3u8" || cloudResult.streamFormat == "ts")
        ) {
            cloudResult.streamFormat
        } else {
            localSettings.preferredStreamFormat
        }

        val remoteCacheClearTriggered = cloudResult.cacheClearedAt.isNotBlank() &&
            cloudResult.cacheClearedAt != localSettings.lastRemoteCacheClearedAt
        val parentalChanged = resolvedParentalEnabled != localSettings.parentalEnabled ||
            resolvedParentalPin != localSettings.parentalPin
        val themeChanged = resolvedThemeId != localSettings.appThemeId
        val languageChanged = resolvedLanguage != localSettings.language
        val uiRemoteChanged = parentalChanged || themeChanged || languageChanged

        if (parentalChanged) {
            unlockedCategoryIds = emptySet()
        }
        if (themeChanged) {
            DiamondProColors.applyTheme(resolvedThemeId)
        }

        var updatedSettings = localSettings.copy(
            playlists = mergedPlaylists,
            parentalEnabled = resolvedParentalEnabled,
            parentalPin = resolvedParentalPin,
            appThemeId = resolvedThemeId,
            language = resolvedLanguage,
            preferredStreamFormat = resolvedStreamFormat,
            cachedPlaylistSignature = if (remoteCacheClearTriggered) "" else localSettings.cachedPlaylistSignature,
            lastCatalogSyncEpochMs = if (remoteCacheClearTriggered) 0L else localSettings.lastCatalogSyncEpochMs,
            lastRemoteCacheClearedAt = if (remoteCacheClearTriggered) cloudResult.cacheClearedAt else localSettings.lastRemoteCacheClearedAt
        )

        // Restore or merge favorites, recents & watch progress from cloud if not mid-clear
        val cloudUser = cloudResult.userState
        val incomingUserSig = cloudUser?.let {
            "${it.updatedAtMs}|${it.favoriteChannelIds.size}|${it.favoriteVodIds.size}|${it.recentChannelIds}|${it.watchProgress.size}"
        }.orEmpty()
        if (!userStateDirtyPending && incomingUserSig.isNotBlank() && incomingUserSig != lastSyncedCloudUserStateSig) {
            val currentProgress = withContext(Dispatchers.IO) {
                mediaDao.getAllWatchProgress()
            }
            val mergedUser = mergeCloudAndLocalUserState(
                localSettings = updatedSettings,
                localProgress = currentProgress,
                cloudState = cloudUser,
                cloudSynced = true
            )
            if (mergedUser.changedLocal) {
                updatedSettings = mergedUser.settings
                applyRestoredStateToRoom(
                    mediaDao = mediaDao,
                    favChannelIds = updatedSettings.favoriteChannelIds,
                    favVodIds = updatedSettings.favoriteVodIds,
                    progressList = mergedUser.progressList
                )
            }
            lastSyncedCloudUserStateSig = incomingUserSig
            if (mergedUser.shouldPushToCloud) {
                syncUserStateToCloud(
                    settingsOverride = updatedSettings,
                    progressOverride = mergedUser.progressList,
                    immediate = true
                )
            }
        }

        if (updatedSettings != localSettings) {
            localSettings = updatedSettings
            localPlaylistStore.saveSettings(updatedSettings)
        }

        if (incomingSig.isNotBlank()) {
            lastCloudSyncSignature = incomingSig
        }
        if (incomingPlaylistSig.isNotBlank()) {
            lastCloudPlaylistSignature = incomingPlaylistSig
        }

        if (remoteCacheClearTriggered) {
            clearAppCacheFilesAndEpg()
            Toast.makeText(
                context,
                trLang(
                    updatedSettings.language,
                    "TV cache cleared from web portal — refreshing...",
                    "Cache TV vidé depuis le portail web — actualisation..."
                ),
                Toast.LENGTH_SHORT
            ).show()
            if (route != ProRoute.SPLASH_SETUP) {
                forceFullNetworkReload = true
                reloadNonce += 1
            }
        } else if ((playlistSigChanged || playlistsChanged) && route != ProRoute.SPLASH_SETUP && route != ProRoute.FULLSCREEN) {
            if (showToastOnPlaylistChange) {
                Toast.makeText(
                    context,
                    trLang(updatedSettings.language, "Web portal update detected — syncing...", "Mise à jour détectée depuis le portail web — synchronisation..."),
                    Toast.LENGTH_SHORT
                ).show()
            }
            forceFullNetworkReload = true
            reloadNonce += 1
        } else if (uiRemoteChanged && showToastOnPlaylistChange && route != ProRoute.SPLASH_SETUP) {
            val msg = when {
                themeChanged -> trLang(updatedSettings.language, "Appearance theme synced from web portal", "Apparence synchronisée depuis le portail web")
                languageChanged -> trLang(updatedSettings.language, "Language synced from web portal", "Langue synchronisée depuis le portail web")
                parentalChanged -> trLang(
                    updatedSettings.language,
                    if (resolvedParentalEnabled) "Parental PIN activated & synced" else "Parental PIN updated & synced",
                    if (resolvedParentalEnabled) "Code PIN parental activé et synchronisé" else "Code PIN parental mis à jour"
                )
                else -> trLang(updatedSettings.language, "Remote TV settings synced", "Réglages TV synchronisés")
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    // Lifecycle ON_RESUME / ON_STOP sync (web <-> app sync and immediate cloud save on backgrounding)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && route != ProRoute.SPLASH_SETUP) {
                scope.launch { runCatching { applyCloudSyncCheck(showToastOnPlaylistChange = true) } }
            } else if (event == Lifecycle.Event.ON_STOP && route != ProRoute.SPLASH_SETUP) {
                syncUserStateToCloud(immediate = true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Near real-time web -> app sync polling every 12s (non-intrusive during fullscreen playback)
    LaunchedEffect(Unit) {
        while (true) {
            delay(12_000L)
            if (route != ProRoute.SPLASH_SETUP && route != ProRoute.FULLSCREEN) {
                runCatching { applyCloudSyncCheck(showToastOnPlaylistChange = true) }
            }
        }
    }

    // Full Startup & Unlimited Streaming Reload Pipeline
    LaunchedEffect(reloadNonce) {
        val shouldForceNetwork = forceFullNetworkReload
        forceFullNetworkReload = false

        route = ProRoute.SPLASH_SETUP
        setupStep = 0
        setupProgress = 12

        val localLoaded = localPlaylistStore.loadSettings()
        val localRoomProgress = withContext(Dispatchers.IO) { mediaDao.getAllWatchProgress() }
        val (_, cloudResult) = viewModel.syncNow()

        val mergedPlaylists = mergeCloudAndLocalPlaylists(
            local = localLoaded.playlists,
            cloud = cloudResult.playlists,
            cloudSynced = cloudResult.synced
        )

        if (cloudResult.synced) {
            syncedStreamFormat = cloudResult.streamFormat
            syncedUseSwDecoder = cloudResult.playerEngine.equals("exoplayer_sw", ignoreCase = true)
            if (cloudResult.syncSignature.isNotBlank()) {
                lastCloudSyncSignature = cloudResult.syncSignature
            }
            if (cloudResult.playlistOnlySignature.isNotBlank()) {
                lastCloudPlaylistSignature = cloudResult.playlistOnlySignature
            }
        }

        val remoteCacheClearOnBoot = cloudResult.synced &&
            cloudResult.cacheClearedAt.isNotBlank() &&
            cloudResult.cacheClearedAt != localLoaded.lastRemoteCacheClearedAt
        if (remoteCacheClearOnBoot) {
            clearAppCacheFilesAndEpg()
        }

        val bootThemeId = if (cloudResult.synced) {
            normalizeCloudThemeId(cloudResult.theme) ?: localLoaded.appThemeId
        } else {
            localLoaded.appThemeId
        }
        val bootLanguage = if (cloudResult.synced) {
            cloudLanguageCodeToDisplay(cloudResult.language) ?: localLoaded.language
        } else {
            localLoaded.language
        }
        val bootParentalEnabled = if (cloudResult.synced && cloudResult.parentalEnabled != null) {
            cloudResult.parentalEnabled
        } else {
            localLoaded.parentalEnabled
        }
        val bootParentalPin = if (
            cloudResult.synced &&
            cloudResult.parentalPin.length == 4 &&
            cloudResult.parentalPin.all { it.isDigit() }
        ) {
            cloudResult.parentalPin
        } else {
            localLoaded.parentalPin
        }

        val baseSettings = localLoaded.copy(
            playlists = mergedPlaylists,
            parentalEnabled = bootParentalEnabled,
            parentalPin = bootParentalPin,
            appThemeId = bootThemeId,
            language = bootLanguage,
            cachedPlaylistSignature = if (remoteCacheClearOnBoot) "" else localLoaded.cachedPlaylistSignature,
            lastCatalogSyncEpochMs = if (remoteCacheClearOnBoot) 0L else localLoaded.lastCatalogSyncEpochMs,
            lastRemoteCacheClearedAt = if (remoteCacheClearOnBoot) cloudResult.cacheClearedAt else localLoaded.lastRemoteCacheClearedAt
        )

        // Restore or merge cloud favorites, recents & watch progress across updates / reinstalls
        val mergedUser = if (userStateDirtyPending) {
            MergedUserStateResult(baseSettings, localRoomProgress, changedLocal = false, shouldPushToCloud = false)
        } else {
            mergeCloudAndLocalUserState(
                localSettings = baseSettings,
                localProgress = localRoomProgress,
                cloudState = cloudResult.userState,
                cloudSynced = cloudResult.synced
            )
        }
        val effectiveSettings = mergedUser.settings
        DiamondProColors.applyTheme(effectiveSettings.appThemeId)
        localSettings = effectiveSettings
        localPlaylistStore.saveSettings(effectiveSettings)

        if (mergedUser.changedLocal || mergedUser.progressList.isNotEmpty() ||
            effectiveSettings.favoriteChannelIds.isNotEmpty() || effectiveSettings.favoriteVodIds.isNotEmpty()
        ) {
            applyRestoredStateToRoom(
                mediaDao = mediaDao,
                favChannelIds = effectiveSettings.favoriteChannelIds,
                favVodIds = effectiveSettings.favoriteVodIds,
                progressList = mergedUser.progressList
            )
        }

        cloudResult.userState?.let {
            lastSyncedCloudUserStateSig = "${it.updatedAtMs}|${it.favoriteChannelIds.size}|${it.favoriteVodIds.size}|${it.recentChannelIds}|${it.watchProgress.size}"
        }

        if (cloudResult.synced && playlistListSignature(mergedPlaylists) != playlistListSignature(cloudResult.playlists)) {
            runCatching { viewModel.pushPlaylistsToCloud(mergedPlaylists) }
        }
        if (cloudResult.synced && mergedUser.shouldPushToCloud) {
            syncUserStateToCloud(
                settingsOverride = effectiveSettings,
                progressOverride = mergedUser.progressList,
                immediate = true
            )
        }

        setupStep = 1
        setupProgress = 26

        val activePl = effectiveSettings.playlists.firstOrNull { it.isActive }
            ?: effectiveSettings.playlists.firstOrNull()

        val streamFmt = effectiveSettings.preferredStreamFormat
            .ifBlank { syncedStreamFormat }
            .ifBlank { "ts" }

        if (activePl != null) {
            val activeSig = "${activePl.id}|${activePl.type}|${activePl.m3uUrl}|${activePl.serverUrl}|${activePl.username}|${activePl.password}|$streamFmt"
            val canReuseRoomCache = !shouldForceNetwork &&
                effectiveSettings.cachedPlaylistSignature == activeSig &&
                (System.currentTimeMillis() - effectiveSettings.lastCatalogSyncEpochMs) < 24L * 3600L * 1000L

            val importAttempt = runCatching {
                m3uParser.loadPlaylistBundle(
                    config = activePl,
                    preferredStreamFormat = streamFmt,
                    tmdbApiKey = effectiveSettings.tmdbApiKey,
                    favoriteChannelIds = effectiveSettings.favoriteChannelIds,
                    favoriteVodIds = effectiveSettings.favoriteVodIds,
                    useCachedRoomIfAvailable = canReuseRoomCache,
                    onProgress = { stepIdx, pct ->
                        setupStep = stepIdx
                        setupProgress = pct
                    }
                )
            }

            importAttempt.onSuccess { bundle ->
                // Re-apply cloud/local favorites into Room after catalog import in case IDs matched
                applyRestoredStateToRoom(
                    mediaDao = mediaDao,
                    favChannelIds = effectiveSettings.favoriteChannelIds,
                    favVodIds = effectiveSettings.favoriteVodIds,
                    progressList = emptyList()
                )
                if (bundle.accountInfo != null) {
                    accountInfo = bundle.accountInfo
                } else {
                    scope.launch(Dispatchers.IO) {
                        runCatching { m3uParser.refreshXtreamAccountInfo(activePl) }
                            .getOrNull()
                            ?.let { fresh -> accountInfo = fresh }
                    }
                }
                selectedLiveCategoryId = when (effectiveSettings.defaultLiveCategory) {
                    "FAV" -> "FAV"
                    "RECENT" -> if (effectiveSettings.recentChannelIds.isNotEmpty()) "RECENT" else "ALL"
                    else -> "ALL"
                }
                selectedMovieCategoryId = "ALL"
                selectedSeriesCategoryId = "ALL"
                val resumedRecent = if (effectiveSettings.resumeLastChannel && effectiveSettings.recentChannelIds.isNotEmpty()) {
                    mediaDao.getChannelsByIds(listOf(effectiveSettings.recentChannelIds.first())).firstOrNull()
                } else null
                activeChannel = resumedRecent ?: bundle.firstLiveChannel ?: mediaDao.getSampleChannels(1).firstOrNull()
                loadStatusMessage = "${trLang(effectiveSettings.language, "Ready", "Prêt")}: ${bundle.summary}"
                val updatedWithCache = effectiveSettings.copy(
                    cachedPlaylistSignature = activeSig,
                    lastCatalogSyncEpochMs = if (canReuseRoomCache && effectiveSettings.lastCatalogSyncEpochMs > 0L) {
                        effectiveSettings.lastCatalogSyncEpochMs
                    } else {
                        System.currentTimeMillis()
                    }
                )
                localSettings = updatedWithCache
                localPlaylistStore.saveSettings(updatedWithCache)
                if (!canReuseRoomCache) {
                    Toast.makeText(
                        context,
                        "${trLang(effectiveSettings.language, "Catalog loaded", "Catalogue chargé")}: ${bundle.summary}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }.onFailure { err ->
                val reason = err.message ?: trLang(effectiveSettings.language, "Unable to load playlist", "Impossible de charger la playlist")
                loadStatusMessage = "${trLang(effectiveSettings.language, "Error", "Erreur")}: $reason"
                Toast.makeText(
                    context,
                    "${trLang(effectiveSettings.language, "Playlist error", "Erreur playlist")}: $reason",
                    Toast.LENGTH_LONG
                ).show()
            }
        } else {
            accountInfo = null
            mediaDao.clearCatalogTables()
            mediaDao.upsertCategories(
                listOf(
                    CategoryEntity("ALL", "Demo Channel (1)", "live"),
                    CategoryEntity("FAV", "★ Favorites", "live")
                )
            )
            val demoChannel = ChannelEntity(
                id = "demo_hls_1",
                name = "Diamond+ Demo 4K (HLS)",
                categoryId = "ALL",
                logoUrl = "",
                streamUrl = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
                epgChannelId = "epg_1",
                currentProgramTitle = trLang(effectiveSettings.language, "Add your M3U or Xtream link in Playlists", "Ajoutez votre lien M3U ou Xtream dans Playlists"),
                nextProgramTitle = trLang(effectiveSettings.language, "Web Portal or + Add Playlist", "Portail Web ou + Add Playlist")
            )
            mediaDao.upsertChannels(listOf(demoChannel))
            activeChannel = demoChannel
            loadStatusMessage = if (cloudResult.synced) {
                trLang(effectiveSettings.language, "Cloud synced · Add a playlist", "Cloud synchronisé · Ajoutez une playlist")
            } else {
                trLang(effectiveSettings.language, "Add your M3U / Xtream playlist", "Ajoutez votre playlist M3U / Xtream")
            }
            delay(200)
        }

        setupStep = 5
        setupProgress = 100
        delay(150)
        val latestStartup = viewModel.startupState.value
        val latestLabel = computeRemainingDaysStatusLabel(latestStartup, localSettings.language)
        val startChannel = activeChannel
        route = when {
            latestStartup is AppStartupState.Expired || latestLabel.equals("Expired", true) || latestLabel.equals("Expiré", true) -> ProRoute.UPGRADE
            localSettings.playLastChannelOnStart == "fullscreen" && startChannel != null && localSettings.recentChannelIds.isNotEmpty() -> {
                playingMediaId = startChannel.id
                playingContentType = "LIVE"
                playingSeriesId = null
                playingTitle = startChannel.name
                playingSubtitle = startChannel.currentProgramTitle
                playingPosterUrl = startChannel.logoUrl
                playingUrl = startChannel.streamUrl
                playingIsLive = true
                playingStartPositionMs = 0L
                returnRoute = ProRoute.LIVE_TV
                ProRoute.FULLSCREEN
            }
            localSettings.playLastChannelOnStart == "live_tv" && startChannel != null -> ProRoute.LIVE_TV
            else -> ProRoute.HOME
        }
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

    val lang = localSettings.language
    val planLabel = when (val s = startupState) {
        is AppStartupState.Ready -> when (s.licenseStatus) {
            LicenseStatus.ACTIVE_LIFETIME -> trLang(lang, "Lifetime License (Active)", "Licence à vie (Active)")
            LicenseStatus.ACTIVE_YEARLY -> trLang(lang, "1 Year Active", "Licence 1 An (Active)")
            LicenseStatus.TRIAL_7_DAYS -> trLang(lang, "15-Day Free Trial", "Essai gratuit 15 jours")
            LicenseStatus.EXPIRED -> trLang(lang, "Expired", "Expiré")
        }
        is AppStartupState.Expired -> trLang(lang, "Expired", "Expiré")
        else -> trLang(lang, "15-Day Free Trial", "Essai gratuit 15 jours")
    }

    val planDaysLabel = when (val s = startupState) {
        is AppStartupState.Ready -> when (s.licenseStatus) {
            LicenseStatus.ACTIVE_LIFETIME -> trLang(lang, "Lifetime", "À vie")
            LicenseStatus.ACTIVE_YEARLY -> trLang(lang, "1 Year", "1 An")
            LicenseStatus.EXPIRED -> trLang(lang, "Expired", "Expiré")
            else -> trLang(lang, "15d", "15j")
        }
        is AppStartupState.Expired -> trLang(lang, "Expired", "Expiré")
        else -> trLang(lang, "15d", "15j")
    }

    val remainingDaysStatusLabel = remember(startupState, lang) {
        computeRemainingDaysStatusLabel(startupState, lang)
    }

    val isLicenseExpired = startupState is AppStartupState.Expired ||
        remainingDaysStatusLabel.equals("Expired", ignoreCase = true) ||
        remainingDaysStatusLabel.equals("Expiré", ignoreCase = true)

    // Strict expiration lock: if 15-day trial or 1-year license is expired, lock onto UPGRADE activation screen
    LaunchedEffect(isLicenseExpired, route) {
        if (isLicenseExpired && route != ProRoute.SPLASH_SETUP && route != ProRoute.UPGRADE) {
            route = ProRoute.UPGRADE
        }
    }

    // Sync active theme, EPG preferences, recording rules, and mobile data notice
    var mobileDataWarnedThisSession by remember { mutableStateOf(false) }
    LaunchedEffect(route, localSettings.mobileDataWarning) {
        if (route == ProRoute.FULLSCREEN && localSettings.mobileDataWarning && !mobileDataWarnedThisSession) {
            val isCellular = runCatching {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
                caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                    !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                    !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            }.getOrDefault(false)
            if (isCellular) {
                mobileDataWarnedThisSession = true
                Toast.makeText(
                    context,
                    trLang(localSettings.language, "Playing on mobile data", "Lecture sur données mobiles"),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
    LaunchedEffect(localSettings.appThemeId) {
        DiamondProColors.applyTheme(localSettings.appThemeId)
    }
    LaunchedEffect(
        localSettings.timeFormat,
        localSettings.futureGuideDays,
        localSettings.guideTimeShiftMinutes
    ) {
        epgManager.updateEpgPreferences(
            timeFormat = localSettings.timeFormat,
            futureDays = localSettings.futureGuideDays,
            timeShiftMinutes = localSettings.guideTimeShiftMinutes
        )
    }
    LaunchedEffect(
        localSettings.recordingFolderMode,
        localSettings.exactRecordingAlarms,
        localSettings.wifiOnlyRecordings,
        localSettings.recordingPaddingMinutes,
        localSettings.recordingQuality
    ) {
        liveRecordingManager.updateRecordingConfig(
            folderMode = localSettings.recordingFolderMode,
            exactAlarms = localSettings.exactRecordingAlarms,
            wifiOnly = localSettings.wifiOnlyRecordings,
            paddingMinutes = localSettings.recordingPaddingMinutes,
            quality = localSettings.recordingQuality
        )
    }

    val baseDensity = LocalDensity.current
    val screenConfig = LocalConfiguration.current
    val isTvHost = remember(context) { isTvDevice(context) }
    val scaledDensity = remember(
        baseDensity,
        screenConfig.screenWidthDp,
        screenConfig.smallestScreenWidthDp,
        isTvHost,
        localSettings.textSizeScale
    ) {
        // Apply tablet boost ONLY on real tablets (smallestScreenWidthDp >= 600), NEVER on landscape phones
        val isTrueTablet = !isTvHost && screenConfig.smallestScreenWidthDp >= 600
        val tabletDensityBoost = if (isTrueTablet && screenConfig.screenWidthDp >= 900) {
            (screenConfig.screenWidthDp / 980f).coerceIn(1.06f, 1.32f)
        } else {
            1.0f
        }
        val tabletFontBoost = if (isTrueTablet) 1.04f else 1.0f
        Density(
            density = baseDensity.density * tabletDensityBoost,
            fontScale = baseDensity.fontScale * tabletFontBoost * (localSettings.textSizeScale.coerceIn(85, 125) / 100f)
        )
    }
    val dynamicTypography = remember(localSettings.fontFamilyChoice, localSettings.fontWeightChoice) {
        buildDiamondTypography(localSettings.fontFamilyChoice, localSettings.fontWeightChoice)
    }
    val appearancePrefs = remember(
        localSettings.appThemeId,
        localSettings.visualProfile,
        localSettings.fontFamilyChoice,
        localSettings.fontWeightChoice,
        localSettings.textSizeScale,
        localSettings.postersOnly,
        localSettings.bottomBarItems,
        localSettings.liveTvLayout,
        localSettings.programArtwork,
        localSettings.programArtworkBackgrounds,
        localSettings.groupChannelVersions,
        localSettings.showVersionCount,
        localSettings.channelQualityTags,
        localSettings.backupStreamsEnabled,
        localSettings.categorySortOrder,
        localSettings.timeFormat
    ) {
        DiamondAppearancePrefs(
            themeId = localSettings.appThemeId,
            visualProfile = localSettings.visualProfile,
            fontFamilyChoice = localSettings.fontFamilyChoice,
            fontWeightChoice = localSettings.fontWeightChoice,
            textSizeScale = localSettings.textSizeScale,
            postersOnly = localSettings.postersOnly,
            bottomBarItems = localSettings.bottomBarItems,
            liveTvLayout = localSettings.liveTvLayout,
            programArtwork = localSettings.programArtwork,
            programArtworkBackgrounds = localSettings.programArtworkBackgrounds,
            groupChannelVersions = localSettings.groupChannelVersions,
            showVersionCount = localSettings.showVersionCount,
            channelQualityTags = localSettings.channelQualityTags,
            backupStreamsEnabled = localSettings.backupStreamsEnabled,
            categorySortOrder = localSettings.categorySortOrder,
            timeFormat = localSettings.timeFormat
        )
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = DiamondProColors.BgMidnight,
            surface = DiamondProColors.SurfaceCard,
            primary = DiamondProColors.GoldPrimary,
            secondary = DiamondProColors.NeonIndigo
        ),
        typography = dynamicTypography
    ) {
    CompositionLocalProvider(
        LocalAppLanguage provides localSettings.language,
        LocalAppearancePrefs provides appearancePrefs,
        LocalDensity provides scaledDensity
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DiamondProColors.BgMidnight)
            .tvOverscanSafePadding(enabled = route != ProRoute.FULLSCREEN)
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
                    credentials = credentials,
                    activePlaylist = activePlaylist,
                    remainingDaysStatusLabel = remainingDaysStatusLabel,
                    isLifetime = isLifetime,
                    downloadsCount = downloads.size,
                    recordingsCount = recordings.size,
                    continueWatching = continueWatching,
                    latestMovies = homeLatestMovies,
                    latestSeries = homeLatestSeries,
                    featuredSportsMatches = homeSportsMatches,
                    movieCategories = movieCategories,
                    seriesCategories = seriesCategories,
                    loadStatusMessage = loadStatusMessage,
                    onOpenDeviceUpgrade = { if (!isLifetime) route = ProRoute.UPGRADE },
                    onReload = { triggerManualRefresh() },
                    onOpenSettings = { route = ProRoute.SETTINGS },
                    onOpenAccountInfo = { route = ProRoute.ACCOUNT_INFO },
                    onOpenPlaylists = { route = ProRoute.PLAYLISTS },
                    onOpenMultiScreen = {
                        multiScreenSeedChannels = emptyList()
                        multiScreenReturnRoute = ProRoute.HOME
                        route = ProRoute.MULTI_SCREEN
                    },
                    onOpenDownloads = { route = ProRoute.DOWNLOADS },
                    onOpenRecordings = { route = ProRoute.RECORDINGS },
                    onOpenLiveTv = { route = ProRoute.LIVE_TV },
                    onOpenSports = { route = ProRoute.SPORTS },
                    onOpenSportsMatch = { match ->
                        sportsSessionState.activeFilterName = "FOOTBALL"
                        sportsSessionState.selectedLeagueFilter = match.leagueName
                        sportsSessionState.selectedMatch = match
                        sportsSessionState.mobileShowDetail = true
                        if (match.startTimeUtcMs > 0L) {
                            sportsSessionState.selectedDayParam = SimpleDateFormat("yyyyMMdd", Locale.US)
                                .format(Date(match.startTimeUtcMs))
                        }
                        route = ProRoute.SPORTS
                    },
                    onOpenMovies = { route = ProRoute.MOVIES },
                    onOpenSeries = { route = ProRoute.SERIES },
                    onOpenSearch = {
                        clearAllSearchQueries()
                        route = ProRoute.SEARCH
                    },
                    onOpenVodDetail = { vod ->
                        activeDetailVod = vod
                        detailReturnRoute = ProRoute.HOME
                        route = ProRoute.VOD_DETAIL
                    },
                    onPlayFeaturedVod = { vod ->
                        if (vod.mediaType.equals("series", ignoreCase = true)) {
                            activeDetailVod = vod
                            detailReturnRoute = ProRoute.HOME
                            route = ProRoute.VOD_DETAIL
                        } else {
                            playingEpisodeQueue = emptyList()
                            playingEpisodeIndex = -1
                            launchVodOrOfflinePlayback(
                                mediaId = vod.id,
                                title = vod.title,
                                subtitle = vod.releaseYear.ifBlank { vod.genre },
                                posterUrl = vod.posterUrl,
                                streamUrl = vod.streamUrl,
                                originRoute = ProRoute.HOME,
                                contentType = "MOVIE",
                                seriesId = null
                            )
                        }
                    },
                    onResumeWatch = { item ->
                        launchVodOrOfflinePlayback(
                            mediaId = item.contentId,
                            title = item.title,
                            subtitle = item.subtitle,
                            posterUrl = item.posterUrl,
                            streamUrl = item.streamUrl,
                            originRoute = ProRoute.HOME,
                            explicitStartMs = item.positionMs,
                            contentType = item.contentType,
                            seriesId = item.seriesId
                        )
                    }
                )
            }

            ProRoute.SEARCH -> {
                UniversalSearchScreen(
                    query = universalSearchQuery,
                    onQueryChange = { universalSearchQuery = it },
                    liveResults = universalLiveResults,
                    movieResults = universalMovieResults,
                    seriesResults = universalSeriesResults,
                    favoriteChannelIds = localSettings.favoriteChannelIds,
                    favoriteVodIds = localSettings.favoriteVodIds,
                    totalLiveCount = totalLiveChannelsCount,
                    totalMoviesCount = totalMoviesCount,
                    totalSeriesCount = totalSeriesCount,
                    onSelectLiveChannel = { ch -> openLiveChannelFromSearch(ch, ProRoute.SEARCH) },
                    onSelectMovie = { movie -> openVodDetailFromSearch(movie, ProRoute.SEARCH) },
                    onSelectSeries = { series -> openVodDetailFromSearch(series, ProRoute.SEARCH) },
                    onBack = {
                        clearAllSearchQueries()
                        route = ProRoute.HOME
                    }
                )
            }

            ProRoute.VOD_DETAIL -> {
                val targetVod = activeDetailVod
                if (targetVod == null) {
                    LaunchedEffect(Unit) { route = detailReturnRoute }
                } else {
                    val targetIsSeries = targetVod.mediaType.equals("series", ignoreCase = true)
                    VodFullDetailScreen(
                        vod = targetVod,
                        isSeries = targetIsSeries,
                        isFavorite = targetVod.id in localSettings.favoriteVodIds || targetVod.isFavorite,
                        watchProgressMs = localSettings.watchProgressMs,
                        watchProgressMap = watchProgressMap,
                        downloads = downloads,
                        onBack = {
                            activeDetailVod = null
                            clearAllSearchQueries()
                            route = detailReturnRoute
                        },
                        onToggleFavorite = {
                            val vodId = targetVod.id
                            val nextFav = vodId !in localSettings.favoriteVodIds
                            val updatedFavs = if (nextFav) {
                                localSettings.favoriteVodIds + vodId
                            } else {
                                localSettings.favoriteVodIds - vodId
                            }
                            val updated = localSettings.copy(favoriteVodIds = updatedFavs)
                            persistSettingsOnly(updated)
                            scope.launch(Dispatchers.IO) { mediaDao.setVodFavorite(vodId, nextFav) }
                            syncUserStateToCloud(settingsOverride = updated, immediate = true)
                        },
                        onOpenDownloads = { route = ProRoute.DOWNLOADS },
                        onLoadVodDetail = {
                            if (targetIsSeries) {
                                VodRichDetail(title = targetVod.title, streamUrl = targetVod.streamUrl)
                            } else {
                                m3uParser.fetchXtreamVodDetail(
                                    vod = targetVod,
                                    accountInfo = accountInfo,
                                    activePlaylist = activePlaylist,
                                    tmdbApiKey = if (localSettings.tmdbMetadataEnabled) localSettings.tmdbApiKey else ""
                                )
                            }
                        },
                        onLoadSeriesDetail = {
                            if (targetIsSeries) {
                                m3uParser.fetchXtreamSeriesDetail(
                                    vod = targetVod,
                                    tmdbApiKey = if (localSettings.tmdbMetadataEnabled) localSettings.tmdbApiKey else ""
                                )
                            } else {
                                SeriesRichDetail(title = targetVod.title)
                            }
                        },
                        onStartDownload = { id, title, subtitle, mediaType, posterUrl, streamUrl ->
                            offlineDownloadManager.startDownload(
                                id = id,
                                title = title,
                                subtitle = subtitle,
                                mediaType = mediaType,
                                posterUrl = posterUrl,
                                streamUrl = streamUrl
                            )
                        },
                        onSetEpisodeQueue = { queue, currentIdx ->
                            playingEpisodeQueue = queue
                            playingEpisodeIndex = currentIdx
                        },
                        onPlayStream = { title, subtitle, streamUrl, itemId, resumeMs, seriesId, posterUrl ->
                            if (!targetIsSeries) {
                                playingEpisodeQueue = emptyList()
                                playingEpisodeIndex = -1
                            }
                            launchVodOrOfflinePlayback(
                                mediaId = itemId,
                                title = title,
                                subtitle = subtitle,
                                posterUrl = posterUrl.ifBlank { targetVod.posterUrl },
                                streamUrl = streamUrl,
                                originRoute = ProRoute.VOD_DETAIL,
                                explicitStartMs = resumeMs,
                                contentType = if (targetIsSeries) "EPISODE" else "MOVIE",
                                seriesId = seriesId
                            )
                        }
                    )
                }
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
                        Toast.makeText(
                            context,
                            trLang(localSettings.language, "Playlist added and synced with web portal...", "Playlist ajoutée et synchronisée avec le portail web..."),
                            Toast.LENGTH_SHORT
                        ).show()
                        scope.launch { runCatching { viewModel.pushPlaylistsToCloud(updatedList) } }
                        persistSettingsAndReload(localSettings.copy(playlists = updatedList, cachedPlaylistSignature = ""))
                    },
                    onEditPlaylist = { editedPl ->
                        val updatedList = localSettings.playlists.map {
                            if (it.id == editedPl.id) editedPl else it
                        }
                        Toast.makeText(
                            context,
                            trLang(localSettings.language, "Playlist updated and synced", "Playlist mise à jour et synchronisée"),
                            Toast.LENGTH_SHORT
                        ).show()
                        scope.launch { runCatching { viewModel.pushPlaylistsToCloud(updatedList) } }
                        if (editedPl.isActive || updatedList.size == 1) {
                            persistSettingsAndReload(localSettings.copy(playlists = updatedList, cachedPlaylistSignature = ""))
                        } else {
                            persistSettingsOnly(localSettings.copy(playlists = updatedList))
                        }
                    },
                    onSelectPlaylist = { targetId ->
                        val updatedList = localSettings.playlists.map { it.copy(isActive = it.id == targetId) }
                        scope.launch { runCatching { viewModel.pushPlaylistsToCloud(updatedList) } }
                        persistSettingsAndReload(localSettings.copy(playlists = updatedList))
                    },
                    onDeletePlaylist = { targetId ->
                        val updatedList = localSettings.playlists.filterNot { it.id == targetId }
                        scope.launch { runCatching { viewModel.pushPlaylistsToCloud(updatedList) } }
                        persistSettingsOnly(localSettings.copy(playlists = updatedList, cachedPlaylistSignature = ""))
                    },
                    onReloadPlaylists = { triggerManualRefresh() },
                    onClose = { route = ProRoute.HOME }
                )
            }

            ProRoute.UPGRADE -> {
                UpgradeActivateScreen(
                    credentials = credentials,
                    isExpiredLocked = isLicenseExpired,
                    onCheckAgain = {
                        scope.launch {
                            val (_, sync) = viewModel.syncNow()
                            val currentStartup = viewModel.startupState.value
                            val statusLbl = computeRemainingDaysStatusLabel(currentStartup, localSettings.language)
                            val nowUnlocked = currentStartup is AppStartupState.Ready &&
                                statusLbl != "Expiré" && statusLbl != "Expired"
                            val msg = when {
                                sync.synced && sync.licenseStatus == LicenseStatus.ACTIVE_LIFETIME ->
                                    trLang(localSettings.language, "Status: Lifetime License (Active)!", "Statut : Licence à vie (Active) !")
                                sync.synced && sync.licenseStatus == LicenseStatus.ACTIVE_YEARLY ->
                                    trLang(localSettings.language, "1-Year License activated!", "Licence 1 An activée !")
                                nowUnlocked -> "${trLang(localSettings.language, "Active license", "Licence active")} (${sync.statusNote})"
                                else -> trLang(
                                    localSettings.language,
                                    "Device still expired — please activate your MAC/Key on the website.",
                                    "Appareil toujours expiré — veuillez activer votre MAC/Key sur le site web."
                                )
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            if (nowUnlocked) {
                                route = ProRoute.HOME
                            }
                            if (sync.synced && sync.playlists.isNotEmpty()) {
                                triggerManualRefresh()
                            }
                        }
                    },
                    onClose = {
                        if (!isLicenseExpired) {
                            route = ProRoute.HOME
                        }
                    }
                )
            }

            ProRoute.SETTINGS -> {
                val mgrTarget = categoryManagerTarget
                if (mgrTarget != null) {
                    val (mgrTitle, mgrCats) = when (mgrTarget) {
                        "movies" -> trLang(localSettings.language, "Movies Categories", "Catégories Films") to movieCategories
                        "series" -> trLang(localSettings.language, "Series Categories", "Catégories Séries") to seriesCategories
                        else -> trLang(localSettings.language, "Live TV Categories", "Catégories Live TV") to liveCategories
                    }
                    CategoryVisibilityEditorScreen(
                        headerTitle = mgrTitle,
                        categories = mgrCats,
                        hiddenCategories = localSettings.hiddenCategories,
                        showRecentlyWatching = if (mgrTarget == "live") localSettings.showRecentlyWatching else null,
                        showFavoritesPinned = if (mgrTarget == "live") localSettings.showFavoritesPinned else null,
                        onToggleShowRecent = if (mgrTarget == "live") {
                            { enabled -> persistSettingsOnly(localSettings.copy(showRecentlyWatching = enabled)) }
                        } else null,
                        onToggleShowFavorites = if (mgrTarget == "live") {
                            { enabled -> persistSettingsOnly(localSettings.copy(showFavoritesPinned = enabled)) }
                        } else null,
                        onToggleHideCategory = { toggleHideCategory(it) },
                        onToggleHideGroupPrefix = { prefix, ids -> toggleHideGroupPrefix(prefix, ids) },
                        onResetAll = {
                            val catIds = mgrCats.map { it.id }.toSet()
                            persistSettingsOnly(localSettings.copy(hiddenCategories = localSettings.hiddenCategories - catIds))
                        },
                        onBack = { categoryManagerTarget = null }
                    )
                } else {
                    SettingsProScreen(
                        credentials = credentials,
                        planLabel = planLabel,
                        expiryDaysLabel = planDaysLabel,
                        isLifetime = isLifetime,
                        activePlaylist = activePlaylist,
                        accountInfo = accountInfo,
                        settings = localSettings,
                        liveCategoriesCount = liveCategories.size,
                        moviesCategoriesCount = movieCategories.size,
                        seriesCategoriesCount = seriesCategories.size,
                        watchProgressCount = allWatchProgress.size,
                        onSelectLanguage = { lang ->
                            persistSettingsOnly(localSettings.copy(language = lang))
                            scope.launch {
                                runCatching {
                                    viewModel.pushRemoteSettingsToCloud(
                                        language = displayLanguageToCloudCode(lang)
                                    )
                                }
                            }
                        },
                        onOpenCategoryManager = { target ->
                            categoryManagerTarget = target
                        },
                        onAdjustEpgOffset = { delta ->
                            persistSettingsOnly(
                                localSettings.copy(
                                    epgTimeOffsetHours = (localSettings.epgTimeOffsetHours + delta).coerceIn(-12, 12)
                                )
                            )
                        },
                        onUpdateDecoder = { decoder ->
                            persistSettingsOnly(localSettings.copy(preferredDecoder = decoder))
                            scope.launch {
                                runCatching {
                                    viewModel.pushRemoteSettingsToCloud(
                                        playerEngine = localDecoderToCloudEngine(decoder)
                                    )
                                }
                            }
                        },
                        onUpdateStreamFormat = { fmt ->
                            persistSettingsAndReload(localSettings.copy(preferredStreamFormat = fmt))
                            if (fmt == "m3u8" || fmt == "ts") {
                                scope.launch {
                                    runCatching {
                                        viewModel.pushRemoteSettingsToCloud(streamFormat = fmt)
                                    }
                                }
                            }
                        },
                        onTestServerSpeed = {
                            val targetUrl = activePlaylist?.let { it.serverUrl.ifBlank { it.m3uUrl } }.orEmpty()
                            m3uParser.measureServerLatencyMs(targetUrl)
                        },
                        onUpdateTmdbKey = { key ->
                            persistSettingsOnly(localSettings.copy(tmdbApiKey = key.trim()))
                        },
                        onUpdateParental = { enabled, pin ->
                            unlockedCategoryIds = emptySet()
                            persistSettingsOnly(localSettings.copy(parentalEnabled = enabled, parentalPin = pin))
                            scope.launch {
                                runCatching {
                                    viewModel.pushRemoteSettingsToCloud(
                                        parentalEnabled = enabled,
                                        parentalPin = pin
                                    )
                                }
                            }
                        },
                        onClearRecentlyWatched = {
                            val cleared = localSettings.copy(
                                recentChannelIds = emptyList(),
                                recentVodIds = emptyList()
                            )
                            persistSettingsOnly(cleared)
                            syncUserStateToCloud(settingsOverride = cleared, immediate = true)
                            Toast.makeText(context, trLang(localSettings.language, "History cleared", "Historique effacé"), Toast.LENGTH_SHORT).show()
                        },
                        onClearFavorites = {
                            val cleared = localSettings.copy(
                                favoriteChannelIds = emptySet(),
                                favoriteVodIds = emptySet()
                            )
                            persistSettingsOnly(cleared)
                            scope.launch(Dispatchers.IO) {
                                mediaDao.clearAllChannelFavorites()
                                mediaDao.clearAllVodFavorites()
                            }
                            syncUserStateToCloud(settingsOverride = cleared, immediate = true)
                            Toast.makeText(context, trLang(localSettings.language, "Favorites cleared", "Favoris effacés"), Toast.LENGTH_SHORT).show()
                        },
                        onClearWatchProgress = {
                            val cleared = localSettings.copy(watchProgressMs = emptyMap())
                            persistSettingsOnly(cleared)
                            scope.launch(Dispatchers.IO) { mediaDao.clearWatchProgress() }
                            syncUserStateToCloud(settingsOverride = cleared, progressOverride = emptyList(), immediate = true)
                            Toast.makeText(context, trLang(localSettings.language, "Playback progress reset", "Progression réinitialisée"), Toast.LENGTH_SHORT).show()
                        },
                        onClearAllPlaylistsData = {
                            accountInfo = null
                            val cleared = localSettings.copy(
                                playlists = emptyList(),
                                favoriteChannelIds = emptySet(),
                                favoriteVodIds = emptySet(),
                                recentChannelIds = emptyList(),
                                recentVodIds = emptyList(),
                                watchProgressMs = emptyMap(),
                                hiddenCategories = emptySet(),
                                cachedPlaylistSignature = "",
                                lastCatalogSyncEpochMs = 0L
                            )
                            scope.launch(Dispatchers.IO) {
                                mediaDao.clearCatalogTables()
                                mediaDao.clearEpg()
                                mediaDao.clearWatchProgress()
                                runCatching { viewModel.pushPlaylistsToCloud(emptyList()) }
                            }
                            syncUserStateToCloud(settingsOverride = cleared, progressOverride = emptyList(), immediate = true)
                            persistSettingsAndReload(cleared)
                            Toast.makeText(context, trLang(localSettings.language, "All data has been reset", "Toutes les données ont été réinitialisées"), Toast.LENGTH_SHORT).show()
                        },
                        onUpdateSettings = { updated ->
                            val themeChanged = updated.appThemeId != localSettings.appThemeId
                            DiamondProColors.applyTheme(updated.appThemeId)
                            persistSettingsOnly(updated)
                            if (themeChanged) {
                                scope.launch {
                                    runCatching {
                                        viewModel.pushRemoteSettingsToCloud(theme = updated.appThemeId)
                                    }
                                }
                            }
                        },
                        onRestoreBackup = { restored ->
                            DiamondProColors.applyTheme(restored.appThemeId)
                            persistSettingsAndReload(restored.copy(cachedPlaylistSignature = ""))
                        },
                        onClose = {
                            categoryManagerTarget = null
                            route = ProRoute.HOME
                        }
                    )
                }
            }

            ProRoute.ACCOUNT_INFO -> {
                val licenseExpiresAtRaw = (startupState as? AppStartupState.Ready)?.expiresAt.orEmpty()
                AccountInfoProScreen(
                    credentials = credentials,
                    planLabel = planLabel,
                    expiryDaysLabel = remainingDaysStatusLabel,
                    licenseExpiresAtRaw = licenseExpiresAtRaw,
                    isLifetime = isLifetime,
                    isExpired = isLicenseExpired,
                    activePlaylist = activePlaylist,
                    accountInfo = accountInfo,
                    onRefreshAccount = {
                        runCatching { viewModel.syncNow() }
                        val latest = activePlaylist?.let { m3uParser.refreshXtreamAccountInfo(it) }
                        if (latest != null) {
                            accountInfo = latest
                        }
                        Toast.makeText(
                            context,
                            trLang(localSettings.language, "Account info updated", "Informations du compte actualisées"),
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onOpenPlaylists = { route = ProRoute.PLAYLISTS },
                    onOpenUpgrade = { if (!isLifetime) route = ProRoute.UPGRADE },
                    onClose = { route = ProRoute.HOME }
                )
            }

            ProRoute.LIVE_TV -> {
                val currentPreview = activeChannel?.takeIf { allLiveChannels.isNotEmpty() }
                    ?: allLiveChannels.firstOrNull()

                LiveTvThreeColumnScreen(
                    categories = liveCategories,
                    allChannels = allLiveChannels,
                    channelCountsMap = liveChannelCountsMap,
                    recentChannelsList = recentChannelsList,
                    hiddenCategories = localSettings.hiddenCategories,
                    favoriteChannelIds = localSettings.favoriteChannelIds,
                    recentChannelIds = localSettings.recentChannelIds,
                    showRecentlyWatching = localSettings.showRecentlyWatching,
                    showFavoritesPinned = localSettings.showFavoritesPinned,
                    epgTimeOffsetHours = localSettings.epgTimeOffsetHours,
                    selectedCategoryId = selectedLiveCategoryId,
                    previewChannel = currentPreview,
                    searchQuery = liveSearchQuery,
                    okHttpClient = okHttpClient,
                    useSoftwareDecoder = effectiveUseSwDecoder,
                    parentalEnabled = localSettings.parentalEnabled,
                    parentalPin = localSettings.parentalPin,
                    unlockedCategoryIds = unlockedCategoryIds,
                    onUnlockCategory = { catId -> unlockedCategoryIds = unlockedCategoryIds + catId },
                    onLoadChannelEpg = { ch ->
                        m3uParser.fetchChannelEpg(
                            channel = ch,
                            accountInfo = accountInfo,
                            epgOffsetHours = localSettings.epgTimeOffsetHours,
                            activePlaylist = activePlaylist
                        )
                    },
                    onBack = { route = ProRoute.HOME },
                    onSwitchToMovies = { route = ProRoute.MOVIES },
                    onSwitchToSeries = { route = ProRoute.SERIES },
                    onOpenSports = { route = ProRoute.SPORTS },
                    onOpenMultiScreen = {
                        multiScreenSeedChannels = emptyList()
                        multiScreenReturnRoute = ProRoute.LIVE_TV
                        route = ProRoute.MULTI_SCREEN
                    },
                    onReload = { triggerManualRefresh() },
                    onSearchChange = { liveSearchQuery = it },
                    onSelectCategory = { selectedLiveCategoryId = it },
                    onToggleFavoriteChannel = { chId ->
                        val nextFav = chId !in localSettings.favoriteChannelIds
                        val updatedFavs = if (nextFav) {
                            localSettings.favoriteChannelIds + chId
                        } else {
                            localSettings.favoriteChannelIds - chId
                        }
                        val updated = localSettings.copy(favoriteChannelIds = updatedFavs)
                        persistSettingsOnly(updated)
                        scope.launch(Dispatchers.IO) { mediaDao.setChannelFavorite(chId, nextFav) }
                        syncUserStateToCloud(settingsOverride = updated, immediate = true)
                        if (activeChannel?.id == chId) {
                            activeChannel = activeChannel?.copy(isFavorite = nextFav)
                        }
                    },
                    onToggleHideCategory = { toggleHideCategory(it) },
                    onToggleHideGroupPrefix = { prefix, ids -> toggleHideGroupPrefix(prefix, ids) },
                    onToggleShowRecent = { enabled ->
                        persistSettingsOnly(localSettings.copy(showRecentlyWatching = enabled))
                    },
                    onToggleShowFavorites = { enabled ->
                        persistSettingsOnly(localSettings.copy(showFavoritesPinned = enabled))
                    },
                    onResetHiddenCategories = {
                        val liveIds = liveCategories.map { it.id }.toSet()
                        persistSettingsOnly(localSettings.copy(hiddenCategories = localSettings.hiddenCategories - liveIds))
                    },
                    onAdjustEpgOffset = { delta ->
                        persistSettingsOnly(
                            localSettings.copy(
                                epgTimeOffsetHours = (localSettings.epgTimeOffsetHours + delta).coerceIn(-12, 12)
                            )
                        )
                    },
                    onStartPreviewChannel = { ch ->
                        activeChannel = ch
                        recordRecentChannel(ch.id)
                    },
                    onOpenFullscreen = { ch ->
                        clearAllSearchQueries()
                        activeChannel = ch
                        recordRecentChannel(ch.id)
                        playingMediaId = ch.id
                        playingTitle = ch.name
                        playingSubtitle = activeChannelEpg?.currentTitle?.ifBlank { ch.currentProgramTitle }
                            ?: ch.currentProgramTitle
                        playingPosterUrl = ch.logoUrl
                        playingUrl = ch.streamUrl
                        playingIsLive = true
                        playingStartPositionMs = 0L
                        playingEpisodeQueue = emptyList()
                        playingEpisodeIndex = -1
                        returnRoute = route
                        route = ProRoute.FULLSCREEN
                    },
                    recordings = recordings,
                    onToggleRecordChannel = { ch, programTitle ->
                        val started = liveRecordingManager.toggleRecording(
                            channelId = ch.id,
                            channelName = ch.name,
                            programTitle = programTitle,
                            logoUrl = ch.logoUrl,
                            streamUrl = ch.streamUrl
                        )
                        val msg = if (started) {
                            trLang(localSettings.language, "Recording started: ${ch.name}", "Enregistrement démarré : ${ch.name}")
                        } else {
                            trLang(localSettings.language, "Recording saved: ${ch.name}", "Enregistrement sauvegardé : ${ch.name}")
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    },
                    onOpenRecordings = { route = ProRoute.RECORDINGS },
                    onOpenSearch = {
                        clearAllSearchQueries()
                        route = ProRoute.SEARCH
                    },
                    onOpenPlaylists = { route = ProRoute.PLAYLISTS },
                    onOpenSettings = { route = ProRoute.SETTINGS },
                    onOpenAccountInfo = { route = ProRoute.ACCOUNT_INFO },
                    onOpenDownloads = { route = ProRoute.DOWNLOADS },
                    onOpenUpgrade = { if (!isLifetime) route = ProRoute.UPGRADE },
                    remainingDaysStatusLabel = remainingDaysStatusLabel,
                    isLifetime = isLifetime,
                    downloadsCount = downloads.size,
                    universalLiveResults = universalLiveResults,
                    universalMovieResults = universalMovieResults,
                    universalSeriesResults = universalSeriesResults,
                    favoriteVodIds = localSettings.favoriteVodIds,
                    onSelectSearchMovie = { movie -> openVodDetailFromSearch(movie, ProRoute.LIVE_TV) },
                    onSelectSearchSeries = { series -> openVodDetailFromSearch(series, ProRoute.LIVE_TV) }
                )
            }

            ProRoute.SPORTS -> {
                LaunchedEffect(allLiveChannels.size, reloadNonce) {
                    val needsLoad = sportsSessionState.catalogChannels.isEmpty() ||
                        sportsSessionState.catalogReloadNonce != reloadNonce
                    if (needsLoad) {
                        val (loadedChs, loadedEpg) = withContext(Dispatchers.IO) {
                            val nowMs = System.currentTimeMillis()
                            val chs = runCatching { mediaDao.getAllChannels() }.getOrDefault(emptyList())
                            val epg = runCatching {
                                mediaDao.getActiveEpgPrograms(
                                    windowStartMs = nowMs - 4 * 3600_000L,
                                    windowEndMs = nowMs + 12 * 3600_000L,
                                    limit = 5000
                                )
                            }.getOrDefault(emptyList())
                            chs to epg
                        }
                        sportsSessionState.catalogChannels = loadedChs.ifEmpty { allLiveChannels }
                        sportsSessionState.catalogEpgPrograms = loadedEpg
                        sportsSessionState.catalogReloadNonce = reloadNonce
                    }
                }

                SportsHubScreen(
                    sportsManager = sportsManager,
                    allChannels = sportsSessionState.catalogChannels.ifEmpty { allLiveChannels },
                    categories = liveCategories,
                    epgPrograms = sportsSessionState.catalogEpgPrograms,
                    activePlaylist = activePlaylist,
                    favoriteClub = localSettings.favoriteClub,
                    onSaveFavoriteClub = { club ->
                        val updatedTeams = if (club != null) {
                            localSettings.favoriteSportsTeams + club.name
                        } else {
                            localSettings.favoriteSportsTeams
                        }
                        persistSettingsOnly(
                            localSettings.copy(
                                favoriteClub = club,
                                favoriteSportsTeams = updatedTeams
                            )
                        )
                    },
                    favoriteTeams = localSettings.favoriteSportsTeams,
                    favoriteLeagues = localSettings.favoriteSportsLeagues,
                    onToggleFavoriteTeam = { team ->
                        val next = if (team in localSettings.favoriteSportsTeams) {
                            localSettings.favoriteSportsTeams - team
                        } else {
                            localSettings.favoriteSportsTeams + team
                        }
                        persistSettingsOnly(localSettings.copy(favoriteSportsTeams = next))
                    },
                    onToggleFavoriteLeague = { league ->
                        val next = if (league in localSettings.favoriteSportsLeagues) {
                            localSettings.favoriteSportsLeagues - league
                        } else {
                            localSettings.favoriteSportsLeagues + league
                        }
                        persistSettingsOnly(localSettings.copy(favoriteSportsLeagues = next))
                    },
                    onWatchChannel = { ch ->
                        activeChannel = ch
                        recordRecentChannel(ch.id)
                        playingMediaId = ch.id
                        playingTitle = ch.name
                        playingSubtitle = ch.currentProgramTitle
                        playingPosterUrl = ch.logoUrl
                        playingUrl = ch.streamUrl
                        playingIsLive = true
                        playingStartPositionMs = 0L
                        playingEpisodeQueue = emptyList()
                        playingEpisodeIndex = -1
                        returnRoute = ProRoute.SPORTS
                        route = ProRoute.FULLSCREEN
                    },
                    onOpenMultiScreenWithChannels = { seedChannels ->
                        multiScreenSeedChannels = seedChannels
                        multiScreenReturnRoute = ProRoute.SPORTS
                        route = ProRoute.MULTI_SCREEN
                    },
                    onBack = { route = ProRoute.HOME },
                    sessionState = sportsSessionState
                )
            }

            ProRoute.MULTI_SCREEN -> {
                MultiScreenLiveScreen(
                    allChannels = allLiveChannels,
                    initialChannel = activeChannel,
                    initialChannels = multiScreenSeedChannels,
                    okHttpClient = okHttpClient,
                    onOpenFullscreen = { ch ->
                        activeChannel = ch
                        recordRecentChannel(ch.id)
                        playingMediaId = ch.id
                        playingTitle = ch.name
                        playingSubtitle = ch.currentProgramTitle
                        playingPosterUrl = ch.logoUrl
                        playingUrl = ch.streamUrl
                        playingIsLive = true
                        playingStartPositionMs = 0L
                        playingEpisodeQueue = emptyList()
                        playingEpisodeIndex = -1
                        returnRoute = ProRoute.MULTI_SCREEN
                        route = ProRoute.FULLSCREEN
                    },
                    onBack = { route = multiScreenReturnRoute }
                )
            }

            ProRoute.DOWNLOADS -> {
                DownloadsProScreen(
                    downloads = downloads,
                    onBack = { route = ProRoute.HOME },
                    onPlayOffline = { title, subtitle, localFileUri, itemId ->
                        val item = downloads.find { it.id == itemId }
                        playingEpisodeQueue = emptyList()
                        playingEpisodeIndex = -1
                        launchVodOrOfflinePlayback(
                            mediaId = itemId,
                            title = title,
                            subtitle = subtitle,
                            posterUrl = item?.posterUrl.orEmpty(),
                            streamUrl = localFileUri,
                            originRoute = ProRoute.DOWNLOADS
                        )
                    },
                    onRetry = { id -> offlineDownloadManager.retryDownload(id) },
                    onCancel = { id -> offlineDownloadManager.cancelDownload(id) },
                    onDelete = { id -> offlineDownloadManager.deleteDownload(id) }
                )
            }

            ProRoute.RECORDINGS -> {
                RecordingsProScreen(
                    recordings = recordings,
                    onBack = { route = ProRoute.HOME },
                    onPlayRecording = { title, subtitle, localFileUri, posterUrl, itemId ->
                        playingEpisodeQueue = emptyList()
                        playingEpisodeIndex = -1
                        launchVodOrOfflinePlayback(
                            mediaId = itemId,
                            title = title,
                            subtitle = subtitle,
                            posterUrl = posterUrl,
                            streamUrl = localFileUri,
                            originRoute = ProRoute.RECORDINGS
                        )
                    },
                    onStopRecording = { id ->
                        liveRecordingManager.stopRecording(id)
                        Toast.makeText(
                            context,
                            trLang(localSettings.language, "Recording stopped and saved.", "Enregistrement arrêté et sauvegardé."),
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onDeleteRecording = { id -> liveRecordingManager.deleteRecording(id) }
                )
            }

            ProRoute.MOVIES -> {
                VodCatalogProScreen(
                    title = "Movies",
                    categories = movieCategories,
                    items = allMovies,
                    categoryCountsMap = movieCategoryCountsMap,
                    totalCatalogCount = totalMoviesCount,
                    selectedCategoryId = selectedMovieCategoryId,
                    searchQuery = movieSearchQuery,
                    onSelectCategory = { selectedMovieCategoryId = it },
                    onSearchChange = { movieSearchQuery = it },
                    hiddenCategories = localSettings.hiddenCategories,
                    favoriteVodIds = localSettings.favoriteVodIds,
                    watchProgressMs = localSettings.watchProgressMs,
                    watchProgressMap = watchProgressMap,
                    continueWatchingItems = continueWatchingMovies,
                    downloads = downloads,
                    onBack = { route = ProRoute.HOME },
                    onSwitchToLiveTv = { route = ProRoute.LIVE_TV },
                    onSwitchToOtherVod = { route = ProRoute.SERIES },
                    onOpenDownloads = { route = ProRoute.DOWNLOADS },
                    onReload = { triggerManualRefresh() },
                    onOpenPlaylists = { route = ProRoute.PLAYLISTS },
                    onToggleFavoriteVod = { vodId ->
                        val nextFav = vodId !in localSettings.favoriteVodIds
                        val updatedFavs = if (nextFav) {
                            localSettings.favoriteVodIds + vodId
                        } else {
                            localSettings.favoriteVodIds - vodId
                        }
                        val updated = localSettings.copy(favoriteVodIds = updatedFavs)
                        persistSettingsOnly(updated)
                        scope.launch(Dispatchers.IO) { mediaDao.setVodFavorite(vodId, nextFav) }
                        syncUserStateToCloud(settingsOverride = updated, immediate = true)
                    },
                    onToggleHideCategory = { toggleHideCategory(it) },
                    onResetHiddenCategories = {
                        val movieIds = movieCategories.map { it.id }.toSet()
                        persistSettingsOnly(localSettings.copy(hiddenCategories = localSettings.hiddenCategories - movieIds))
                    },
                    onLoadVodDetail = { vod ->
                        m3uParser.fetchXtreamVodDetail(
                            vod = vod,
                            accountInfo = accountInfo,
                            activePlaylist = activePlaylist,
                            tmdbApiKey = if (localSettings.tmdbMetadataEnabled) localSettings.tmdbApiKey else ""
                        )
                    },
                    onLoadSeriesDetail = { vod ->
                        SeriesRichDetail(title = vod.title)
                    },
                    onStartDownload = { id, title, subtitle, mediaType, posterUrl, streamUrl ->
                        offlineDownloadManager.startDownload(
                            id = id,
                            title = title,
                            subtitle = subtitle,
                            mediaType = mediaType,
                            posterUrl = posterUrl,
                            streamUrl = streamUrl
                        )
                    },
                    onSetEpisodeQueue = { _, _ ->
                        playingEpisodeQueue = emptyList()
                        playingEpisodeIndex = -1
                    },
                    onPlayStream = { title, subtitle, streamUrl, itemId, resumeMs, seriesId, posterUrl ->
                        val matchedVod = allMovies.find { it.id == itemId }
                        playingEpisodeQueue = emptyList()
                        playingEpisodeIndex = -1
                        launchVodOrOfflinePlayback(
                            mediaId = itemId,
                            title = title,
                            subtitle = subtitle,
                            posterUrl = posterUrl.ifBlank { matchedVod?.posterUrl.orEmpty() },
                            streamUrl = streamUrl,
                            originRoute = ProRoute.MOVIES,
                            explicitStartMs = resumeMs,
                            contentType = "MOVIE",
                            seriesId = seriesId
                        )
                    },
                    universalLiveResults = universalLiveResults,
                    universalMovieResults = universalMovieResults,
                    universalSeriesResults = universalSeriesResults,
                    favoriteChannelIds = localSettings.favoriteChannelIds,
                    onSelectSearchChannel = { ch -> openLiveChannelFromSearch(ch, ProRoute.MOVIES) },
                    onSelectSearchOtherVod = { vod -> openVodDetailFromSearch(vod, ProRoute.MOVIES) },
                    onOpenSports = { route = ProRoute.SPORTS },
                    onOpenSearch = {
                        clearAllSearchQueries()
                        route = ProRoute.SEARCH
                    },
                    onOpenSettings = { route = ProRoute.SETTINGS },
                    onOpenAccountInfo = { route = ProRoute.ACCOUNT_INFO },
                    onOpenMultiScreen = {
                        multiScreenSeedChannels = emptyList()
                        multiScreenReturnRoute = ProRoute.MOVIES
                        route = ProRoute.MULTI_SCREEN
                    },
                    onOpenRecordings = { route = ProRoute.RECORDINGS },
                    onOpenUpgrade = { if (!isLifetime) route = ProRoute.UPGRADE },
                    remainingDaysStatusLabel = remainingDaysStatusLabel,
                    isLifetime = isLifetime,
                    recordingsCount = recordings.size,
                    sessionState = moviesSessionState
                )
            }

            ProRoute.SERIES -> {
                VodCatalogProScreen(
                    title = "Series",
                    categories = seriesCategories,
                    items = allSeries,
                    categoryCountsMap = seriesCategoryCountsMap,
                    totalCatalogCount = totalSeriesCount,
                    selectedCategoryId = selectedSeriesCategoryId,
                    searchQuery = seriesSearchQuery,
                    onSelectCategory = { selectedSeriesCategoryId = it },
                    onSearchChange = { seriesSearchQuery = it },
                    hiddenCategories = localSettings.hiddenCategories,
                    favoriteVodIds = localSettings.favoriteVodIds,
                    watchProgressMs = localSettings.watchProgressMs,
                    watchProgressMap = watchProgressMap,
                    continueWatchingItems = continueWatchingSeries,
                    downloads = downloads,
                    onBack = { route = ProRoute.HOME },
                    onSwitchToLiveTv = { route = ProRoute.LIVE_TV },
                    onSwitchToOtherVod = { route = ProRoute.MOVIES },
                    onOpenDownloads = { route = ProRoute.DOWNLOADS },
                    onReload = { triggerManualRefresh() },
                    onOpenPlaylists = { route = ProRoute.PLAYLISTS },
                    onToggleFavoriteVod = { vodId ->
                        val nextFav = vodId !in localSettings.favoriteVodIds
                        val updatedFavs = if (nextFav) {
                            localSettings.favoriteVodIds + vodId
                        } else {
                            localSettings.favoriteVodIds - vodId
                        }
                        val updated = localSettings.copy(favoriteVodIds = updatedFavs)
                        persistSettingsOnly(updated)
                        scope.launch(Dispatchers.IO) { mediaDao.setVodFavorite(vodId, nextFav) }
                        syncUserStateToCloud(settingsOverride = updated, immediate = true)
                    },
                    onToggleHideCategory = { toggleHideCategory(it) },
                    onResetHiddenCategories = {
                        val seriesIds = seriesCategories.map { it.id }.toSet()
                        persistSettingsOnly(localSettings.copy(hiddenCategories = localSettings.hiddenCategories - seriesIds))
                    },
                    onLoadVodDetail = { vod ->
                        VodRichDetail(title = vod.title, streamUrl = vod.streamUrl)
                    },
                    onLoadSeriesDetail = { series ->
                        m3uParser.fetchXtreamSeriesDetail(
                            vod = series,
                            tmdbApiKey = if (localSettings.tmdbMetadataEnabled) localSettings.tmdbApiKey else ""
                        )
                    },
                    onStartDownload = { id, title, subtitle, mediaType, posterUrl, streamUrl ->
                        offlineDownloadManager.startDownload(
                            id = id,
                            title = title,
                            subtitle = subtitle,
                            mediaType = mediaType,
                            posterUrl = posterUrl,
                            streamUrl = streamUrl
                        )
                    },
                    onSetEpisodeQueue = { queue, currentIdx ->
                        playingEpisodeQueue = queue
                        playingEpisodeIndex = currentIdx
                    },
                    onPlayStream = { title, subtitle, streamUrl, itemId, resumeMs, seriesId, posterUrl ->
                        val matchedSeries = seriesId?.let { sid -> allSeries.find { it.id == sid } }
                        launchVodOrOfflinePlayback(
                            mediaId = itemId,
                            title = title,
                            subtitle = subtitle,
                            posterUrl = posterUrl.ifBlank { matchedSeries?.posterUrl.orEmpty() },
                            streamUrl = streamUrl,
                            originRoute = ProRoute.SERIES,
                            explicitStartMs = resumeMs,
                            contentType = "EPISODE",
                            seriesId = seriesId
                        )
                    },
                    universalLiveResults = universalLiveResults,
                    universalMovieResults = universalMovieResults,
                    universalSeriesResults = universalSeriesResults,
                    favoriteChannelIds = localSettings.favoriteChannelIds,
                    onSelectSearchChannel = { ch -> openLiveChannelFromSearch(ch, ProRoute.SERIES) },
                    onSelectSearchOtherVod = { vod -> openVodDetailFromSearch(vod, ProRoute.SERIES) },
                    onOpenSports = { route = ProRoute.SPORTS },
                    onOpenSearch = {
                        clearAllSearchQueries()
                        route = ProRoute.SEARCH
                    },
                    onOpenSettings = { route = ProRoute.SETTINGS },
                    onOpenAccountInfo = { route = ProRoute.ACCOUNT_INFO },
                    onOpenMultiScreen = {
                        multiScreenSeedChannels = emptyList()
                        multiScreenReturnRoute = ProRoute.SERIES
                        route = ProRoute.MULTI_SCREEN
                    },
                    onOpenRecordings = { route = ProRoute.RECORDINGS },
                    onOpenUpgrade = { if (!isLifetime) route = ProRoute.UPGRADE },
                    remainingDaysStatusLabel = remainingDaysStatusLabel,
                    isLifetime = isLifetime,
                    recordingsCount = recordings.size,
                    sessionState = seriesSessionState
                )
            }

            ProRoute.FULLSCREEN -> {
                var fullscreenZapCategoryId by remember(selectedLiveCategoryId, route) {
                    mutableStateOf(if (selectedLiveCategoryId == "RECENT") "ALL" else selectedLiveCategoryId)
                }
                var fullscreenZapSearch by remember(route) { mutableStateOf("") }
                val fullscreenZapChannels by remember(fullscreenZapCategoryId, fullscreenZapSearch) {
                    val sqlCat = if (fullscreenZapCategoryId == "RECENT") "ALL" else fullscreenZapCategoryId
                    mediaDao.observeChannels(sqlCat, fullscreenZapSearch.trim(), limit = 500)
                }.collectAsState(initial = emptyList())
                val effectiveZapChannels = if (
                    fullscreenZapChannels.isNotEmpty() ||
                    fullscreenZapSearch.isNotBlank() ||
                    fullscreenZapCategoryId == "FAV"
                ) {
                    fullscreenZapChannels
                } else {
                    allLiveChannels
                }

                Media3FullscreenPlayer(
                    title = playingTitle,
                    epgSubtitle = playingSubtitle,
                    streamUrl = playingUrl,
                    isLiveTv = playingIsLive,
                    initialPositionMs = playingStartPositionMs,
                    useSoftwareDecoder = effectiveUseSwDecoder,
                    okHttpClient = okHttpClient,
                    liveCategories = liveCategories,
                    liveChannels = effectiveZapChannels,
                    currentCategoryId = fullscreenZapCategoryId,
                    zapSearchQuery = fullscreenZapSearch,
                    onZapCategoryChange = { newCatId -> fullscreenZapCategoryId = newCatId },
                    onZapSearchChange = { newQuery -> fullscreenZapSearch = newQuery },
                    epgNowNext = if (playingIsLive) activeChannelEpg else null,
                    isInPipMode = isInPipMode,
                    onSelectChannelFromDrawer = { ch ->
                        fullscreenZapSearch = ""
                        activeChannel = ch
                        recordRecentChannel(ch.id)
                        playingMediaId = ch.id
                        playingTitle = ch.name
                        playingSubtitle = ch.currentProgramTitle
                        playingPosterUrl = ch.logoUrl
                        playingUrl = ch.streamUrl
                        playingIsLive = true
                        playingStartPositionMs = 0L
                    },
                    onProgressUpdate = { posMs, durMs ->
                        val completed = computeIsWatchCompleted(posMs, durMs)
                        if (!playingIsLive && playingMediaId.isNotBlank() && (posMs > 5_000L || completed)) {
                            val updatedMap = if (completed) {
                                localSettings.watchProgressMs - playingMediaId
                            } else {
                                localSettings.watchProgressMs + (playingMediaId to posMs)
                            }
                            localSettings = localSettings.copy(watchProgressMs = updatedMap)
                            val savedSettingsSnapshot = localSettings
                            val mediaIdSnapshot = playingMediaId
                            val contentTypeSnapshot = playingContentType
                            val seriesIdSnapshot = playingSeriesId
                            val titleSnapshot = playingTitle
                            val subtitleSnapshot = playingSubtitle
                            val posterSnapshot = playingPosterUrl
                            val urlSnapshot = playingUrl
                            scope.launch(Dispatchers.IO) {
                                localPlaylistStore.saveSettings(savedSettingsSnapshot)
                                val entry = WatchProgressEntity(
                                    contentId = mediaIdSnapshot,
                                    contentType = contentTypeSnapshot,
                                    seriesId = seriesIdSnapshot,
                                    title = titleSnapshot,
                                    subtitle = subtitleSnapshot,
                                    posterUrl = posterSnapshot,
                                    streamUrl = urlSnapshot,
                                    positionMs = posMs,
                                    durationMs = durMs,
                                    isCompleted = completed,
                                    lastUpdated = System.currentTimeMillis()
                                )
                                mediaDao.upsertWatchProgress(entry)
                                val latestList = mediaDao.getAllWatchProgress()
                                syncUserStateToCloud(
                                    settingsOverride = savedSettingsSnapshot,
                                    progressOverride = latestList,
                                    immediate = completed
                                )
                            }
                        }
                    },
                    onRequestPip = onRequestPip,
                    nextEpisodeTitle = if (!playingIsLive && playingEpisodeIndex >= 0 && playingEpisodeIndex + 1 < playingEpisodeQueue.size) {
                        val nextEp = playingEpisodeQueue[playingEpisodeIndex + 1]
                        if (nextEp.subtitle.isNotBlank()) "${nextEp.title} · ${nextEp.subtitle}" else nextEp.title
                    } else {
                        null
                    },
                    onPlayNextEpisode = if (!playingIsLive && playingEpisodeIndex >= 0 && playingEpisodeIndex + 1 < playingEpisodeQueue.size) {
                        {
                            val nextIdx = playingEpisodeIndex + 1
                            val nextEp = playingEpisodeQueue.getOrNull(nextIdx)
                            if (nextEp != null) {
                                playingEpisodeIndex = nextIdx
                                playingMediaId = nextEp.itemId
                                playingContentType = "EPISODE"
                                playingSeriesId = nextEp.seriesId
                                playingTitle = nextEp.title
                                playingSubtitle = nextEp.subtitle
                                playingPosterUrl = nextEp.posterUrl
                                playingUrl = nextEp.streamUrl
                                playingIsLive = false
                                playingStartPositionMs = 0L
                                recordRecentVod(mediaId = nextEp.itemId, seriesId = nextEp.seriesId)
                                Toast.makeText(
                                    context,
                                    "${trLang(localSettings.language, "Up Next", "Lecture suivante")}: ${nextEp.title}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    } else {
                        null
                    },
                    isRecordingCurrentChannel = playingIsLive && recordings.any {
                        it.channelId == playingMediaId && it.status == RecordingStatus.RECORDING
                    },
                    recordingStartedAtMs = if (playingIsLive) {
                        recordings.firstOrNull {
                            it.channelId == playingMediaId && it.status == RecordingStatus.RECORDING
                        }?.startedAtMs ?: 0L
                    } else 0L,
                    onToggleRecordCurrentChannel = if (playingIsLive && playingMediaId.isNotBlank() && playingUrl.isNotBlank()) {
                        {
                            val currentProgram = activeChannelEpg?.currentTitle?.takeIf { it.isNotBlank() }
                                ?: playingSubtitle
                            val started = liveRecordingManager.toggleRecording(
                                channelId = playingMediaId,
                                channelName = playingTitle,
                                programTitle = currentProgram,
                                logoUrl = playingPosterUrl,
                                streamUrl = playingUrl
                            )
                            val msg = if (started) {
                                trLang(localSettings.language, "Recording started: $playingTitle", "Enregistrement démarré : $playingTitle")
                            } else {
                                trLang(localSettings.language, "Recording saved: $playingTitle", "Enregistrement sauvegardé : $playingTitle")
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        null
                    },
                    onChannelUp = {
                        val zapPool = effectiveZapChannels.ifEmpty { allLiveChannels }
                        if (playingIsLive && zapPool.isNotEmpty()) {
                            val idx = zapPool.indexOfFirst { it.id == activeChannel?.id }.coerceAtLeast(0)
                            val next = zapPool[(idx + 1) % zapPool.size]
                            activeChannel = next
                            recordRecentChannel(next.id)
                            playingMediaId = next.id
                            playingTitle = next.name
                            playingSubtitle = next.currentProgramTitle
                            playingPosterUrl = next.logoUrl
                            playingUrl = next.streamUrl
                        }
                    },
                    onChannelDown = {
                        val zapPool = effectiveZapChannels.ifEmpty { allLiveChannels }
                        if (playingIsLive && zapPool.isNotEmpty()) {
                            val idx = zapPool.indexOfFirst { it.id == activeChannel?.id }.coerceAtLeast(0)
                            val prev = zapPool[(idx - 1 + zapPool.size) % zapPool.size]
                            activeChannel = prev
                            recordRecentChannel(prev.id)
                            playingMediaId = prev.id
                            playingTitle = prev.name
                            playingSubtitle = prev.currentProgramTitle
                            playingPosterUrl = prev.logoUrl
                            playingUrl = prev.streamUrl
                        }
                    },
                    onExit = {
                        syncUserStateToCloud(immediate = true)
                        route = returnRoute
                    }
                )
            }
        }
    }
    }
    }
}

private fun computeRemainingDaysStatusLabel(startupState: AppStartupState, lang: String = "English"): String {
    return when (startupState) {
        is AppStartupState.Expired -> trLang(lang, "Expired", "Expiré")
        is AppStartupState.Loading -> trLang(lang, "Active — 15 days left", "Actif — 15 jours restants")
        is AppStartupState.Ready -> {
            when (startupState.licenseStatus) {
                LicenseStatus.ACTIVE_LIFETIME -> trLang(lang, "Active — Lifetime", "Actif — À vie")
                LicenseStatus.EXPIRED -> trLang(lang, "Expired", "Expiré")
                LicenseStatus.TRIAL_7_DAYS, LicenseStatus.ACTIVE_YEARLY -> {
                    val raw = startupState.expiresAt.trim()
                    val parsedDays = runCatching {
                        val targetInstant = if (raw.contains("T")) {
                            Instant.parse(raw)
                        } else {
                            LocalDate.parse(raw.take(10)).atStartOfDay(ZoneOffset.UTC).toInstant()
                        }
                        val diffMs = targetInstant.toEpochMilli() - System.currentTimeMillis()
                        if (diffMs <= 0L) 0L else ceil(diffMs / 86_400_000.0).toLong().coerceAtLeast(1L)
                    }.getOrNull() ?: Regex("""(\d+)""").find(raw)?.groupValues?.getOrNull(1)?.toLongOrNull()

                    val days = parsedDays ?: if (startupState.licenseStatus == LicenseStatus.ACTIVE_YEARLY) 365L else 15L
                    if (days <= 0L) {
                        trLang(lang, "Expired", "Expiré")
                    } else {
                        val unitEn = if (days == 1L) "day left" else "days left"
                        val unitFr = if (days == 1L) "jour restant" else "jours restants"
                        trLang(lang, "Active — $days $unitEn", "Actif — $days $unitFr")
                    }
                }
            }
        }
    }
}

private val NON_ENGLISH_PREFIX_REGEX = Regex(
    """^\s*[\[\(]?(FR|FRA|AR|ARB|DE|GER|GE|ES|ESP|SP|IT|ITA|PT|POR|BR|NL|NLD|TR|TUR|PL|POL|RU|RUS|RO|ROU|AL|ALB|GR|GRE|IN|IND|HI|LAT|LATAM|EX-YU|YU|SE|SWE|NO|NOR|DK|DAN|FI|FIN|CZ|HU|BG|HR|RS|UA|AF|BE|CH|QC|KU|FA|PK|CN|JP|KR|VN|TH|PH|MULTI)[\]\)]?\s*[:|\-/•]""",
    RegexOption.IGNORE_CASE
)

private val ENGLISH_TITLE_TAG_REGEX = Regex(
    """(^\s*[\[\(]?(EN|ENG|UK|US|USA)[\]\)]?\s*[:|\-/•])|([|\-/]\s*(EN|ENG)\s*[|\-/])|(\[(EN|ENG)\])""",
    RegexOption.IGNORE_CASE
)

private val NON_ENGLISH_CATEGORY_REGEX = Regex(
    """\b(FR|FRENCH|FRANCAIS|FRANÇAIS|AR|ARABIC|ARABE|DE|GERMAN|DEUTSCH|ES|SPANISH|ESPANOL|ESPAÑOL|IT|ITALIAN|ITALIANO|PT|PORTUGUESE|BR|BRAZIL|NL|DUTCH|TR|TURKISH|PL|POLISH|RU|RUSSIAN|RO|ROMANIAN|AL|ALBANIAN|GR|GREEK|IN|INDIAN|HINDI|BOLLYWOOD|LATINO|LATAM|EX-YU|SWEDISH|NORWEGIAN|DANISH|FINNISH|ARAB|MAGHREB|TURK|KURD|PERSIAN|MULTI-LANG|MULTILANG|VOSTFR)\b""",
    RegexOption.IGNORE_CASE
)

private val ENGLISH_CATEGORY_REGEX = Regex(
    """\b(EN|ENG|ENGLISH|UK|US|USA|AMERICAN|BRITISH|HOLLYWOOD)\b""",
    RegexOption.IGNORE_CASE
)

private fun isEnglishCategoryNameForHome(categoryName: String): Boolean {
    val clean = categoryName.trim()
    if (clean.isEmpty()) return false
    if (NON_ENGLISH_CATEGORY_REGEX.containsMatchIn(clean)) return false
    return ENGLISH_CATEGORY_REGEX.containsMatchIn(clean)
}

private fun isEnglishVodItemForHome(vod: VodEntity, categoryName: String): Boolean {
    val title = vod.title.trim()
    if (title.isEmpty()) return false
    // Reject non-Latin scripts (Arabic, Cyrillic, Greek, CJK, etc.)
    if (title.any { it in '\u0600'..'\u06FF' || it in '\u0400'..'\u04FF' || it in '\u0370'..'\u03FF' }) {
        return false
    }
    // Reject explicit non-English title prefixes like "FR - ...", "GE - ...", "AR - ..."
    if (NON_ENGLISH_PREFIX_REGEX.containsMatchIn(title)) return false
    // Accept explicit English title prefixes/tags like "EN - ...", "[EN]", "UK - ...", "US - ..."
    if (ENGLISH_TITLE_TAG_REGEX.containsMatchIn(title)) return true
    // Otherwise require an explicitly English category (and not a non-English/multi-lang category)
    return isEnglishCategoryNameForHome(categoryName)
}

