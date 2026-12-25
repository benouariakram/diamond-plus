package com.diamondplus.player.auto

import android.content.Intent
import android.graphics.Rect
import android.view.Surface
import androidx.annotation.OptIn
import androidx.car.app.AppManager
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.validation.HostValidator
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.diamondplus.player.R
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.session.MediaSession
import com.diamondplus.player.data.local.CategoryEntity
import com.diamondplus.player.data.local.ChannelEntity
import com.diamondplus.player.data.local.DiamondMediaDao
import com.diamondplus.player.data.local.LocalPlaylistStore
import com.diamondplus.player.data.local.VodEntity
import com.diamondplus.player.data.remote.M3uParser
import com.diamondplus.player.data.remote.SeriesEpisodeItem
import com.diamondplus.player.ui.player.buildFastDiamondExoPlayer
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import javax.inject.Inject

/**
 * Playable entry queued inside the Android Auto Full-Screen Car Video Player.
 */
data class CarPlayableItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val streamUrl: String,
    val isLive: Boolean
)

/**
 * Full-Screen Android Auto Video App Service for Diamonds+.
 *
 * Uses Jetpack Car App Library's NavigationTemplate + SurfaceCallback to render real
 * hardware-accelerated Media3 ExoPlayer video directly onto the full Android Auto car
 * display surface for Live TV channels, Movies, and Series episodes.
 */
@AndroidEntryPoint
class DiamondAutoCarAppService : CarAppService() {

    @Inject
    lateinit var okHttpClient: OkHttpClient

    @Inject
    lateinit var mediaDao: DiamondMediaDao

    @Inject
    lateinit var localPlaylistStore: LocalPlaylistStore

    @Inject
    lateinit var m3uParser: M3uParser

    override fun createHostValidator(): HostValidator {
        return HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    }

    override fun onCreateSession(): Session {
        return DiamondCarSession(
            okHttpClient = okHttpClient,
            mediaDao = mediaDao,
            localPlaylistStore = localPlaylistStore,
            m3uParser = m3uParser
        )
    }
}

/**
 * Session controller that owns the car display Surface, Media3 ExoPlayer (with video enabled),
 * playback queue, and safe lifecycle cleanup.
 */
@OptIn(UnstableApi::class)
class DiamondCarSession(
    private val okHttpClient: OkHttpClient,
    val mediaDao: DiamondMediaDao,
    val localPlaylistStore: LocalPlaylistStore,
    val m3uParser: M3uParser
) : Session(), DefaultLifecycleObserver {

    val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var exoPlayer: ExoPlayer? = null
    private var carMediaSession: MediaSession? = null
    private var activeSurface: Surface? = null
    private var attachedSurface: Surface? = null
    private var queue: List<CarPlayableItem> = emptyList()
    private var currentIndex: Int = -1
    private var isZoomFill: Boolean = true
    private var useSoftwareDecoder: Boolean = false
    private var hasRenderedVideoFrame: Boolean = false
    private var videoFrameWatchdogJob: Job? = null
    private var lastSwappedId: String? = null
    private var retriedSoftwareId: String? = null
    private var playerScreenListener: (() -> Unit)? = null

    val currentItem: CarPlayableItem?
        get() = queue.getOrNull(currentIndex)

    val isPlayingNow: Boolean
        get() = exoPlayer?.isPlaying == true || exoPlayer?.playWhenReady == true

    val isFillMode: Boolean
        get() = isZoomFill

    fun reattachVideoSurface(force: Boolean = false) {
        val surface = activeSurface ?: return
        val player = exoPlayer ?: return
        if (!surface.isValid) return
        runCatching {
            player.videoScalingMode = if (isZoomFill) {
                C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
            } else {
                C.VIDEO_SCALING_MODE_SCALE_TO_FIT
            }
            if (force || attachedSurface !== surface) {
                player.setVideoSurface(surface)
                attachedSurface = surface
            }
        }
    }

    private fun scheduleVideoFrameWatchdog() {
        videoFrameWatchdogJob?.cancel()
        if (useSoftwareDecoder || hasRenderedVideoFrame) return
        val active = currentItem ?: return
        if (retriedSoftwareId == active.id) return
        videoFrameWatchdogJob = sessionScope.launch {
            delay(3500L)
            val player = exoPlayer ?: return@launch
            val nowActive = currentItem ?: return@launch
            if (nowActive.id != active.id || hasRenderedVideoFrame || useSoftwareDecoder) return@launch
            val surface = activeSurface ?: return@launch
            if (!surface.isValid) return@launch
            val hasVideoTrack = player.currentTracks.containsType(C.TRACK_TYPE_VIDEO)
            if (hasVideoTrack && (player.isPlaying || player.playbackState == Player.STATE_READY)) {
                retriedSoftwareId = nowActive.id
                useSoftwareDecoder = true
                releasePlayerAndSession()
                startStreamUrl(nowActive)
            }
        }
    }

    private val surfaceCallback = object : SurfaceCallback {
        override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
            sessionScope.launch(Dispatchers.Main.immediate) {
                val incoming = surfaceContainer.surface
                if (incoming != null && incoming.isValid) {
                    activeSurface = incoming
                    attachedSurface = null
                    reattachVideoSurface(force = true)
                    scheduleVideoFrameWatchdog()
                }
            }
        }

        override fun onVisibleAreaChanged(visibleArea: Rect) {
            sessionScope.launch(Dispatchers.Main.immediate) {
                reattachVideoSurface(force = false)
            }
        }

        override fun onStableAreaChanged(stableArea: Rect) {
            sessionScope.launch(Dispatchers.Main.immediate) {
                reattachVideoSurface(force = false)
            }
        }

        override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
            sessionScope.launch(Dispatchers.Main.immediate) {
                videoFrameWatchdogJob?.cancel()
                if (activeSurface === surfaceContainer.surface) {
                    activeSurface = null
                }
                attachedSurface = null
                runCatching { exoPlayer?.setVideoSurface(null) }
            }
        }
    }

    init {
        lifecycle.addObserver(this)
    }

    override fun onCreateScreen(intent: Intent): Screen {
        runCatching {
            carContext.getCarService(AppManager::class.java).setSurfaceCallback(surfaceCallback)
        }
        return CarHomeScreen(carContext, this)
    }

    private fun releasePlayerAndSession() {
        videoFrameWatchdogJob?.cancel()
        videoFrameWatchdogJob = null
        attachedSurface = null
        hasRenderedVideoFrame = false
        runCatching { carMediaSession?.release() }
        carMediaSession = null
        runCatching {
            exoPlayer?.setVideoSurface(null)
            exoPlayer?.stop()
            exoPlayer?.release()
        }
        exoPlayer = null
    }

    override fun onDestroy(owner: LifecycleOwner) {
        playerScreenListener = null
        activeSurface = null
        releasePlayerAndSession()
        sessionScope.cancel()
        super.onDestroy(owner)
    }

    fun setPlayerScreenListener(listener: (() -> Unit)?) {
        playerScreenListener = listener
    }

    fun maxListItems(): Int {
        return if (carContext.carAppApiLevel >= 2) {
            runCatching {
                carContext.getCarService(ConstraintManager::class.java)
                    .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
            }.getOrDefault(6).coerceIn(5, 12)
        } else {
            6
        }
    }

    private fun swapLiveExtension(url: String): String? {
        val clean = url.trim()
        return when {
            clean.endsWith(".ts", ignoreCase = true) -> clean.dropLast(3) + ".m3u8"
            clean.endsWith(".m3u8", ignoreCase = true) -> clean.dropLast(5) + ".ts"
            else -> null
        }
    }

    private fun isDecoderError(error: PlaybackException): Boolean {
        return error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES
    }

    private fun ensurePlayer(): ExoPlayer {
        exoPlayer?.let { return it }

        val trackSelector = DefaultTrackSelector(carContext).apply {
            setParameters(
                buildUponParameters()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                    .setAllowVideoMixedMimeTypeAdaptiveness(true)
                    .setAllowVideoNonSeamlessAdaptiveness(true)
                    .setMaxVideoSize(1920, 1080)
                    .setForceHighestSupportedBitrate(false)
            )
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val created = buildFastDiamondExoPlayer(
            context = carContext,
            okHttpClient = okHttpClient,
            trackSelector = trackSelector,
            useSoftwareDecoder = useSoftwareDecoder,
            minBufferMs = 1500,
            maxBufferMs = 18000,
            bufferForPlaybackMs = 500,
            bufferForPlaybackAfterRebufferMs = 1000
        ).apply {
            setAudioAttributes(audioAttributes, true)
            setHandleAudioBecomingNoisy(true)
            setWakeMode(C.WAKE_MODE_NETWORK)
            videoChangeFrameRateStrategy = C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF
            videoScalingMode = if (isZoomFill) {
                C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
            } else {
                C.VIDEO_SCALING_MODE_SCALE_TO_FIT
            }
            addListener(object : Player.Listener {
                override fun onRenderedFirstFrame() {
                    hasRenderedVideoFrame = true
                    videoFrameWatchdogJob?.cancel()
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (isPlaying) {
                        reattachVideoSurface(force = false)
                        if (!hasRenderedVideoFrame) scheduleVideoFrameWatchdog()
                    }
                    playerScreenListener?.invoke()
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) {
                        reattachVideoSurface(force = false)
                        if (!hasRenderedVideoFrame) scheduleVideoFrameWatchdog()
                    }
                    playerScreenListener?.invoke()
                }

                override fun onPlayerError(error: PlaybackException) {
                    val active = currentItem ?: return
                    if (isDecoderError(error) && !useSoftwareDecoder && retriedSoftwareId != active.id) {
                        retriedSoftwareId = active.id
                        useSoftwareDecoder = true
                        releasePlayerAndSession()
                        startStreamUrl(active)
                        return
                    }
                    val altUrl = swapLiveExtension(active.streamUrl)
                    if (altUrl != null && lastSwappedId != active.id) {
                        lastSwappedId = active.id
                        startStreamUrl(active.copy(streamUrl = altUrl))
                    } else {
                        runCatching {
                            CarToast.makeText(
                                carContext,
                                "Stream error: ${active.title}",
                                CarToast.LENGTH_SHORT
                            ).show()
                        }
                        playerScreenListener?.invoke()
                    }
                }
            })
        }

        carMediaSession = runCatching {
            MediaSession.Builder(carContext, created)
                .setId("diamond_car_video_session")
                .build()
        }.getOrNull()

        exoPlayer = created
        reattachVideoSurface(force = true)
        return created
    }

    private fun startStreamUrl(item: CarPlayableItem) {
        val cleanUrl = item.streamUrl.trim()
        if (cleanUrl.isBlank()) return
        hasRenderedVideoFrame = false
        videoFrameWatchdogJob?.cancel()
        val player = ensurePlayer()
        val metadata = MediaMetadata.Builder()
            .setTitle(item.title)
            .setSubtitle(item.subtitle)
            .build()
        val builder = MediaItem.Builder()
            .setMediaId(item.id)
            .setUri(cleanUrl)
            .setMediaMetadata(metadata)
        if (cleanUrl.contains(".m3u8", ignoreCase = true)) {
            builder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        reattachVideoSurface(force = false)
        player.setMediaItem(builder.build())
        player.prepare()
        player.playWhenReady = true
        playerScreenListener?.invoke()
    }

    fun playQueue(items: List<CarPlayableItem>, startIndex: Int, hostScreen: Screen) {
        if (items.isEmpty()) return
        queue = items
        currentIndex = startIndex.coerceIn(0, items.lastIndex)
        lastSwappedId = null
        retriedSoftwareId = null
        val target = items[currentIndex]
        openOrRefreshVideoScreen(hostScreen)
        startStreamUrl(target)
        runCatching {
            CarToast.makeText(carContext, target.title, CarToast.LENGTH_SHORT).show()
        }
    }

    fun openOrRefreshVideoScreen(hostScreen: Screen) {
        val manager = hostScreen.screenManager
        if (manager.top is CarVideoPlayerScreen) {
            (manager.top as? CarVideoPlayerScreen)?.invalidate()
        } else {
            manager.push(CarVideoPlayerScreen(carContext, this))
        }
    }

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        if (player.isPlaying || player.playWhenReady) {
            player.pause()
        } else {
            player.play()
        }
        playerScreenListener?.invoke()
    }

    fun playPreviousOrRewind() {
        val player = exoPlayer ?: return
        val active = currentItem ?: return
        if (!active.isLive && queue.size <= 1) {
            val targetPos = (player.currentPosition - 30_000L).coerceAtLeast(0L)
            player.seekTo(targetPos)
            return
        }
        if (queue.size > 1) {
            currentIndex = if (currentIndex > 0) currentIndex - 1 else queue.lastIndex
            lastSwappedId = null
            val next = queue[currentIndex]
            startStreamUrl(next)
            runCatching {
                CarToast.makeText(carContext, next.title, CarToast.LENGTH_SHORT).show()
            }
        }
    }

    fun playNextOrForward() {
        val player = exoPlayer ?: return
        val active = currentItem ?: return
        if (!active.isLive && queue.size <= 1) {
            val dur = player.duration
            val targetPos = player.currentPosition + 30_000L
            player.seekTo(if (dur > 0) targetPos.coerceAtMost(dur) else targetPos)
            return
        }
        if (queue.size > 1) {
            currentIndex = (currentIndex + 1) % queue.size
            lastSwappedId = null
            val next = queue[currentIndex]
            startStreamUrl(next)
            runCatching {
                CarToast.makeText(carContext, next.title, CarToast.LENGTH_SHORT).show()
            }
        }
    }

    fun toggleScalingMode() {
        isZoomFill = !isZoomFill
        exoPlayer?.videoScalingMode = if (isZoomFill) {
            C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
        } else {
            C.VIDEO_SCALING_MODE_SCALE_TO_FIT
        }
        runCatching {
            CarToast.makeText(
                carContext,
                if (isZoomFill) "Full Screen" else "Original Ratio",
                CarToast.LENGTH_SHORT
            ).show()
        }
        playerScreenListener?.invoke()
    }

    suspend fun getVisibleCategories(type: String): List<CategoryEntity> = withContext(Dispatchers.IO) {
        val settings = runCatching { localPlaylistStore.loadSettings() }.getOrNull()
        val hidden = settings?.hiddenCategories.orEmpty()
        mediaDao.getCategories(type).filter { cat ->
            cat.id != "ALL" &&
                cat.id != "FAV" &&
                cat.id != "VOD_ALL" &&
                cat.id != "VOD_FAV" &&
                cat.id != "SER_ALL" &&
                cat.id != "SER_FAV" &&
                cat.id !in hidden &&
                !cat.isAdultLocked
        }
    }
}

private fun buildCarIcon(carContext: CarContext, drawableRes: Int): CarIcon {
    return CarIcon.Builder(IconCompat.createWithResource(carContext, drawableRes)).build()
}

private enum class CarSectionType(val label: String) {
    LIVE("Live TV"),
    MOVIES("Movies"),
    SERIES("Series"),
    FAVORITES("Favorites"),
    RECENT("Recent")
}

/**
 * Root Android Auto Menu Screen: Live TV, Movies, Series, Favorites, Recent + Search & Now Playing.
 */
private class CarHomeScreen(
    carContext: CarContext,
    private val session: DiamondCarSession
) : Screen(carContext), DefaultLifecycleObserver {

    private var lastActiveId: String? = null

    init {
        lifecycle.addObserver(this)
    }

    override fun onStart(owner: LifecycleOwner) {
        val currentId = session.currentItem?.id
        if (currentId != lastActiveId) {
            lastActiveId = currentId
            invalidate()
        }
    }

    override fun onGetTemplate(): Template {
        lastActiveId = session.currentItem?.id
        val listBuilder = ItemList.Builder()
            .setNoItemsMessage("Open Diamonds+ on your phone to load a playlist")

        val active = session.currentItem
        if (active != null) {
            listBuilder.addItem(
                Row.Builder()
                    .setTitle("▶ ${active.title}")
                    .addText("Return to Full-Screen Video")
                    .setBrowsable(true)
                    .setOnClickListener {
                        session.openOrRefreshVideoScreen(this)
                    }
                    .build()
            )
        }

        listBuilder.addItem(
            Row.Builder()
                .setTitle("Live TV")
                .addText("Live channels & sports video")
                .setBrowsable(true)
                .setOnClickListener {
                    screenManager.push(CarCategoryListScreen(carContext, session, CarSectionType.LIVE))
                }
                .build()
        )

        listBuilder.addItem(
            Row.Builder()
                .setTitle("Movies")
                .addText("Full-screen VOD movies")
                .setBrowsable(true)
                .setOnClickListener {
                    screenManager.push(CarCategoryListScreen(carContext, session, CarSectionType.MOVIES))
                }
                .build()
        )

        listBuilder.addItem(
            Row.Builder()
                .setTitle("Series")
                .addText("TV shows & episodes")
                .setBrowsable(true)
                .setOnClickListener {
                    screenManager.push(CarCategoryListScreen(carContext, session, CarSectionType.SERIES))
                }
                .build()
        )

        listBuilder.addItem(
            Row.Builder()
                .setTitle("Favorites")
                .addText("Starred channels & movies")
                .setBrowsable(true)
                .setOnClickListener {
                    screenManager.push(
                        CarMediaListScreen(
                            carContext = carContext,
                            session = session,
                            section = CarSectionType.FAVORITES,
                            categoryId = "FAV",
                            title = "Favorites"
                        )
                    )
                }
                .build()
        )

        if (active == null) {
            listBuilder.addItem(
                Row.Builder()
                    .setTitle("Recent")
                    .addText("Recently watched channels")
                    .setBrowsable(true)
                    .setOnClickListener {
                        screenManager.push(
                            CarMediaListScreen(
                                carContext = carContext,
                                session = session,
                                section = CarSectionType.RECENT,
                                categoryId = "RECENT",
                                title = "Recent"
                            )
                        )
                    }
                    .build()
            )
        }

        val actionStrip = ActionStrip.Builder()
            .addAction(
                Action.Builder()
                    .setIcon(buildCarIcon(carContext, R.drawable.ic_car_search))
                    .setOnClickListener {
                        screenManager.push(CarSearchScreen(carContext, session))
                    }
                    .build()
            )
            .build()

        return ListTemplate.Builder()
            .setTitle("Diamonds+")
            .setHeaderAction(Action.APP_ICON)
            .setActionStrip(actionStrip)
            .setSingleList(listBuilder.build())
            .build()
    }
}

/**
 * Paginated Category Browser for Live TV, Movies, and Series.
 */
private class CarCategoryListScreen(
    carContext: CarContext,
    private val session: DiamondCarSession,
    private val section: CarSectionType
) : Screen(carContext) {

    private var loading = true
    private var categories: List<CategoryEntity> = emptyList()
    private var pageIndex = 0

    init {
        session.sessionScope.launch {
            val typeKey = when (section) {
                CarSectionType.LIVE -> "live"
                CarSectionType.MOVIES -> "vod"
                CarSectionType.SERIES -> "series"
                else -> "live"
            }
            categories = session.getVisibleCategories(typeKey)
            loading = false
            invalidate()
        }
    }

    override fun onGetTemplate(): Template {
        val builder = ListTemplate.Builder()
            .setTitle(section.label)
            .setHeaderAction(Action.BACK)

        if (loading) {
            return builder.setLoading(true).build()
        }

        val pageSize = session.maxListItems()
        val totalPages = ((categories.size + pageSize - 1) / pageSize).coerceAtLeast(1)
        val safePage = pageIndex.coerceIn(0, totalPages - 1)
        pageIndex = safePage
        val pageSlice = categories.drop(safePage * pageSize).take(pageSize)

        val itemList = ItemList.Builder()
            .setNoItemsMessage("No categories found. Load a playlist in Diamonds+ on your phone.")

        pageSlice.forEach { cat ->
            val cleanName = cat.name.trim().ifBlank { "Category" }
            itemList.addItem(
                Row.Builder()
                    .setTitle(cleanName)
                    .setBrowsable(true)
                    .setOnClickListener {
                        screenManager.push(
                            CarMediaListScreen(
                                carContext = carContext,
                                session = session,
                                section = section,
                                categoryId = cat.id,
                                title = cleanName
                            )
                        )
                    }
                    .build()
            )
        }

        if (totalPages > 1) {
            val strip = ActionStrip.Builder()
            if (safePage > 0) {
                strip.addAction(
                    Action.Builder()
                        .setIcon(buildCarIcon(carContext, R.drawable.ic_car_prev))
                        .setOnClickListener {
                            pageIndex = (pageIndex - 1).coerceAtLeast(0)
                            invalidate()
                        }
                        .build()
                )
            }
            if (safePage < totalPages - 1) {
                strip.addAction(
                    Action.Builder()
                        .setIcon(buildCarIcon(carContext, R.drawable.ic_car_next))
                        .setOnClickListener {
                            pageIndex = (pageIndex + 1).coerceAtMost(totalPages - 1)
                            invalidate()
                        }
                        .build()
                )
            }
            builder.setActionStrip(strip.build())
            builder.setTitle("${section.label} (${safePage + 1}/$totalPages)")
        }

        return builder.setSingleList(itemList.build()).build()
    }
}

/**
 * Paginated Media Browser for Live TV Channels, Movies, Series, Favorites, and Recent.
 */
private class CarMediaListScreen(
    carContext: CarContext,
    private val session: DiamondCarSession,
    private val section: CarSectionType,
    private val categoryId: String,
    private val title: String
) : Screen(carContext) {

    private var loading = true
    private var channels: List<ChannelEntity> = emptyList()
    private var vodItems: List<VodEntity> = emptyList()
    private var pageIndex = 0

    init {
        session.sessionScope.launch {
            withContext(Dispatchers.IO) {
                when (section) {
                    CarSectionType.LIVE -> {
                        channels = session.mediaDao.getChannelsByCategoryOnce(categoryId, limit = 250)
                    }
                    CarSectionType.MOVIES -> {
                        vodItems = session.mediaDao.getVodByCategoryOnce("movie", categoryId, limit = 200)
                    }
                    CarSectionType.SERIES -> {
                        vodItems = session.mediaDao.getVodByCategoryOnce("series", categoryId, limit = 200)
                    }
                    CarSectionType.FAVORITES -> {
                        channels = session.mediaDao.getFavoriteChannelsOnce(limit = 150)
                        vodItems = session.mediaDao.getFavoriteVodOnce(limit = 80)
                    }
                    CarSectionType.RECENT -> {
                        val settings = runCatching { session.localPlaylistStore.loadSettings() }.getOrNull()
                        val ids = settings?.recentChannelIds.orEmpty().take(50)
                        channels = if (ids.isNotEmpty()) {
                            val byId = session.mediaDao.getChannelsByIds(ids).associateBy { it.id }
                            ids.mapNotNull { byId[it] }
                        } else {
                            session.mediaDao.getSampleChannels(40)
                        }
                    }
                }
            }
            loading = false
            invalidate()
        }
    }

    override fun onGetTemplate(): Template {
        val builder = ListTemplate.Builder()
            .setTitle(title.ifBlank { section.label })
            .setHeaderAction(Action.BACK)

        if (loading) {
            return builder.setLoading(true).build()
        }

        data class ListEntry(
            val label: String,
            val sub: String,
            val onClick: () -> Unit
        )

        val entries = mutableListOf<ListEntry>()

        if (channels.isNotEmpty()) {
            val playableQueue = channels.map { ch ->
                CarPlayableItem(
                    id = "ch:${ch.id}",
                    title = ch.name.ifBlank { "Live Channel" },
                    subtitle = ch.currentProgramTitle.ifBlank { "Live TV" },
                    streamUrl = ch.streamUrl,
                    isLive = true
                )
            }
            channels.forEachIndexed { idx, ch ->
                entries.add(
                    ListEntry(
                        label = ch.name.ifBlank { "Live Channel" },
                        sub = ch.currentProgramTitle.ifBlank { "Live TV" },
                        onClick = { session.playQueue(playableQueue, idx, this) }
                    )
                )
            }
        }

        if (vodItems.isNotEmpty()) {
            vodItems.forEach { vod ->
                val cleanTitle = vod.title.ifBlank { "Video" }
                val sub = listOf(vod.releaseYear, vod.genre)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                    .ifBlank { if (vod.mediaType == "series") "Series" else "Movie" }

                if (vod.mediaType == "series" && vod.streamUrl.startsWith("xtream_series://")) {
                    entries.add(
                        ListEntry(
                            label = cleanTitle,
                            sub = sub,
                            onClick = {
                                screenManager.push(CarSeriesEpisodesScreen(carContext, session, vod))
                            }
                        )
                    )
                } else if (vod.streamUrl.startsWith("http://", true) || vod.streamUrl.startsWith("https://", true)) {
                    val playable = CarPlayableItem(
                        id = "vod:${vod.id}",
                        title = cleanTitle,
                        subtitle = sub,
                        streamUrl = vod.streamUrl,
                        isLive = false
                    )
                    entries.add(
                        ListEntry(
                            label = cleanTitle,
                            sub = sub,
                            onClick = { session.playQueue(listOf(playable), 0, this) }
                        )
                    )
                }
            }
        }

        val pageSize = session.maxListItems()
        val totalPages = ((entries.size + pageSize - 1) / pageSize).coerceAtLeast(1)
        val safePage = pageIndex.coerceIn(0, totalPages - 1)
        pageIndex = safePage
        val slice = entries.drop(safePage * pageSize).take(pageSize)

        val itemList = ItemList.Builder()
            .setNoItemsMessage("No items available in this section")

        slice.forEach { entry ->
            itemList.addItem(
                Row.Builder()
                    .setTitle(entry.label)
                    .addText(entry.sub)
                    .setBrowsable(true)
                    .setOnClickListener { entry.onClick() }
                    .build()
            )
        }

        if (totalPages > 1) {
            val strip = ActionStrip.Builder()
            if (safePage > 0) {
                strip.addAction(
                    Action.Builder()
                        .setIcon(buildCarIcon(carContext, R.drawable.ic_car_prev))
                        .setOnClickListener {
                            pageIndex = (pageIndex - 1).coerceAtLeast(0)
                            invalidate()
                        }
                        .build()
                )
            }
            if (safePage < totalPages - 1) {
                strip.addAction(
                    Action.Builder()
                        .setIcon(buildCarIcon(carContext, R.drawable.ic_car_next))
                        .setOnClickListener {
                            pageIndex = (pageIndex + 1).coerceAtMost(totalPages - 1)
                            invalidate()
                        }
                        .build()
                )
            }
            builder.setActionStrip(strip.build())
            builder.setTitle("${title.take(18)} (${safePage + 1}/$totalPages)")
        }

        return builder.setSingleList(itemList.build()).build()
    }
}

/**
 * Loads Series Episodes from Xtream API and launches any episode into Full-Screen Car Video.
 */
private class CarSeriesEpisodesScreen(
    carContext: CarContext,
    private val session: DiamondCarSession,
    private val series: VodEntity
) : Screen(carContext) {

    private var loading = true
    private var episodes: List<SeriesEpisodeItem> = emptyList()
    private var pageIndex = 0

    init {
        session.sessionScope.launch {
            val details = runCatching {
                session.m3uParser.fetchSeriesFullDetails(series)
            }.getOrNull()
            episodes = details?.episodes.orEmpty()
            loading = false
            invalidate()
        }
    }

    override fun onGetTemplate(): Template {
        val cleanSeriesTitle = series.title.ifBlank { "Series" }
        val builder = ListTemplate.Builder()
            .setTitle(cleanSeriesTitle)
            .setHeaderAction(Action.BACK)

        if (loading) {
            return builder.setLoading(true).build()
        }

        val queue = episodes.map { ep ->
            val label = "S${ep.seasonNumber} E${ep.episodeNum} · ${ep.title.ifBlank { "Episode ${ep.episodeNum}" }}"
            CarPlayableItem(
                id = "ep:${series.id}:${ep.id}",
                title = label,
                subtitle = cleanSeriesTitle,
                streamUrl = ep.streamUrl,
                isLive = false
            )
        }

        val pageSize = session.maxListItems()
        val totalPages = ((episodes.size + pageSize - 1) / pageSize).coerceAtLeast(1)
        val safePage = pageIndex.coerceIn(0, totalPages - 1)
        pageIndex = safePage
        val startOffset = safePage * pageSize
        val slice = episodes.drop(startOffset).take(pageSize)

        val itemList = ItemList.Builder()
            .setNoItemsMessage("No episodes found for this series")

        slice.forEachIndexed { localIdx, ep ->
            val globalIdx = startOffset + localIdx
            val epLabel = "S${ep.seasonNumber} E${ep.episodeNum} · ${ep.title.ifBlank { "Episode ${ep.episodeNum}" }}"
            itemList.addItem(
                Row.Builder()
                    .setTitle(epLabel)
                    .addText(ep.duration.ifBlank { cleanSeriesTitle })
                    .setBrowsable(true)
                    .setOnClickListener {
                        session.playQueue(queue, globalIdx, this)
                    }
                    .build()
            )
        }

        if (totalPages > 1) {
            val strip = ActionStrip.Builder()
            if (safePage > 0) {
                strip.addAction(
                    Action.Builder()
                        .setIcon(buildCarIcon(carContext, R.drawable.ic_car_prev))
                        .setOnClickListener {
                            pageIndex = (pageIndex - 1).coerceAtLeast(0)
                            invalidate()
                        }
                        .build()
                )
            }
            if (safePage < totalPages - 1) {
                strip.addAction(
                    Action.Builder()
                        .setIcon(buildCarIcon(carContext, R.drawable.ic_car_next))
                        .setOnClickListener {
                            pageIndex = (pageIndex + 1).coerceAtMost(totalPages - 1)
                            invalidate()
                        }
                        .build()
                )
            }
            builder.setActionStrip(strip.build())
            builder.setTitle("${cleanSeriesTitle.take(18)} (${safePage + 1}/$totalPages)")
        }

        return builder.setSingleList(itemList.build()).build()
    }
}

/**
 * Global Search across Live TV, Movies, and Series directly from Android Auto.
 */
private class CarSearchScreen(
    carContext: CarContext,
    private val session: DiamondCarSession
) : Screen(carContext) {

    private var searchJob: Job? = null
    private var results: List<Pair<String, () -> Unit>> = emptyList()
    private var lastQuery = ""

    private fun runSearch(query: String) {
        val clean = query.trim()
        lastQuery = clean
        searchJob?.cancel()
        if (clean.length < 2) {
            results = emptyList()
            invalidate()
            return
        }
        searchJob = session.sessionScope.launch {
            val limit = session.maxListItems()
            val found = withContext(Dispatchers.IO) {
                val out = mutableListOf<Pair<String, () -> Unit>>()
                val chs = session.mediaDao.searchChannelsOnce(clean, limit = limit)
                val chQueue = chs.map { ch ->
                    CarPlayableItem(
                        id = "ch:${ch.id}",
                        title = ch.name.ifBlank { "Live TV" },
                        subtitle = ch.currentProgramTitle.ifBlank { "Live TV" },
                        streamUrl = ch.streamUrl,
                        isLive = true
                    )
                }
                chs.forEachIndexed { idx, ch ->
                    out.add("LIVE · ${ch.name}" to { session.playQueue(chQueue, idx, this@CarSearchScreen) })
                }

                val remaining = (limit - out.size).coerceAtLeast(0)
                if (remaining > 0) {
                    val vods = session.mediaDao.searchVodOnce(clean, limit = remaining)
                    vods.forEach { vod ->
                        if (vod.mediaType == "series" && vod.streamUrl.startsWith("xtream_series://")) {
                            out.add(
                                "SERIES · ${vod.title}" to {
                                    screenManager.push(CarSeriesEpisodesScreen(carContext, session, vod))
                                }
                            )
                        } else if (vod.streamUrl.startsWith("http://", true) || vod.streamUrl.startsWith("https://", true)) {
                            val item = CarPlayableItem(
                                id = "vod:${vod.id}",
                                title = vod.title.ifBlank { "Movie" },
                                subtitle = vod.releaseYear.ifBlank { "Movie" },
                                streamUrl = vod.streamUrl,
                                isLive = false
                            )
                            out.add("MOVIE · ${vod.title}" to { session.playQueue(listOf(item), 0, this@CarSearchScreen) })
                        }
                    }
                }
                out.take(limit)
            }
            results = found
            invalidate()
        }
    }

    override fun onGetTemplate(): Template {
        val itemList = ItemList.Builder()
            .setNoItemsMessage(
                if (lastQuery.length < 2) "Type to search Live TV, Movies & Series"
                else "No results for \"$lastQuery\""
            )

        results.forEach { (label, action) ->
            itemList.addItem(
                Row.Builder()
                    .setTitle(label.ifBlank { "Result" })
                    .setBrowsable(true)
                    .setOnClickListener { action() }
                    .build()
            )
        }

        val callback = object : SearchTemplate.SearchCallback {
            override fun onSearchTextChanged(searchText: String) {
                runSearch(searchText)
            }

            override fun onSearchSubmitted(searchText: String) {
                runSearch(searchText)
            }
        }

        return SearchTemplate.Builder(callback)
            .setHeaderAction(Action.BACK)
            .setSearchHint("Live TV, Movies, Series...")
            .setShowKeyboardByDefault(true)
            .setItemList(itemList.build())
            .build()
    }
}

/**
 * Full-Screen Video Playback Screen rendered directly onto Android Auto's SurfaceContainer
 * via NavigationTemplate (zero opaque turn/ETA cards so video fills 100% of the screen).
 */
private class CarVideoPlayerScreen(
    carContext: CarContext,
    private val session: DiamondCarSession
) : Screen(carContext), DefaultLifecycleObserver {

    private var lastRenderedPlaying: Boolean? = null

    init {
        lifecycle.addObserver(this)
    }

    override fun onStart(owner: LifecycleOwner) {
        session.reattachVideoSurface(force = false)
        session.setPlayerScreenListener {
            val nowPlaying = session.isPlayingNow
            if (nowPlaying != lastRenderedPlaying) {
                invalidate()
            }
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        session.setPlayerScreenListener(null)
    }

    override fun onGetTemplate(): Template {
        val playingNow = session.isPlayingNow
        lastRenderedPlaying = playingNow
        val playPauseIcon = if (playingNow) {
            buildCarIcon(carContext, R.drawable.ic_car_pause)
        } else {
            buildCarIcon(carContext, R.drawable.ic_car_play)
        }

        val actionStrip = ActionStrip.Builder()
            .addAction(
                Action.Builder()
                    .setIcon(buildCarIcon(carContext, R.drawable.ic_car_back))
                    .setOnClickListener { screenManager.pop() }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setIcon(buildCarIcon(carContext, R.drawable.ic_car_prev))
                    .setOnClickListener { session.playPreviousOrRewind() }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setIcon(playPauseIcon)
                    .setOnClickListener { session.togglePlayPause() }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setIcon(buildCarIcon(carContext, R.drawable.ic_car_next))
                    .setOnClickListener { session.playNextOrForward() }
                    .build()
            )
            .build()

        val navBuilder = NavigationTemplate.Builder()
            .setActionStrip(actionStrip)

        if (carContext.carAppApiLevel >= 2) {
            val mapActionStrip = ActionStrip.Builder()
                .addAction(
                    Action.Builder()
                        .setIcon(buildCarIcon(carContext, R.drawable.ic_car_zoom))
                        .setOnClickListener { session.toggleScalingMode() }
                        .build()
                )
                .build()
            navBuilder.setMapActionStrip(mapActionStrip)
        }

        return navBuilder.build()
    }
}
