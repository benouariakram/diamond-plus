package com.diamondplus.player.auto

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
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
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionError
import com.diamondplus.player.MainActivity
import com.diamondplus.player.data.local.CategoryEntity
import com.diamondplus.player.data.local.ChannelEntity
import com.diamondplus.player.data.local.DiamondMediaDao
import com.diamondplus.player.data.local.LocalPlaylistStore
import com.diamondplus.player.data.local.VodEntity
import com.diamondplus.player.ui.player.buildFastDiamondExoPlayer
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.guava.future
import okhttp3.OkHttpClient
import javax.inject.Inject

/**
 * Official Android Auto & Android Automotive OS MediaLibraryService for Diamonds+.
 *
 * Works seamlessly both while the car is driving (steering-wheel & head-unit audio streaming)
 * and while stopped/parked:
 * - Browses the user's real Room IPTV catalog (Favorites, Live TV categories & channels, Movies, Series)
 * - Disables video decoding in headless car audio mode for ultra-fast, low-data 4G/5G streaming
 * - Supports Google Assistant voice search ("Hey Google, play ... on Diamonds+")
 * - Expands the selected channel's category into the queue so steering-wheel Next/Prev zaps channels
 * - Automatically resumes the last played channel when reconnecting to the car
 * - Handles car navigation audio focus ducking/pause & Bluetooth/USB disconnect auto-pause
 */
@OptIn(UnstableApi::class)
@AndroidEntryPoint
class DiamondAutoMediaService : MediaLibraryService() {

    @Inject
    lateinit var okHttpClient: OkHttpClient

    @Inject
    lateinit var mediaDao: DiamondMediaDao

    @Inject
    lateinit var localPlaylistStore: LocalPlaylistStore

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var exoPlayer: ExoPlayer? = null
    private var mediaLibrarySession: MediaLibrarySession? = null

    private companion object {
        const val ROOT_ID = "diamond_auto_root"
        const val NODE_FAVORITES = "diamond_auto_favorites"
        const val NODE_RECENT = "diamond_auto_recent"
        const val NODE_LIVE_TV = "diamond_auto_live"
        const val NODE_MOVIES = "diamond_auto_movies"
        const val NODE_SERIES = "diamond_auto_series"

        const val PREFIX_LIVE_CAT = "auto_live_cat:"
        const val PREFIX_MOVIE_CAT = "auto_movie_cat:"
        const val PREFIX_SERIES_CAT = "auto_series_cat:"
        const val PREFIX_CHANNEL = "auto_ch:"
        const val PREFIX_VOD = "auto_vod:"

        const val EXTRA_CONTENT_STYLE_BROWSABLE = "android.media.browse.CONTENT_STYLE_BROWSABLE_HINT"
        const val EXTRA_CONTENT_STYLE_PLAYABLE = "android.media.browse.CONTENT_STYLE_PLAYABLE_HINT"
        const val CONTENT_STYLE_LIST = 1
        const val CONTENT_STYLE_GRID = 2
    }

    private fun swapLiveExtension(url: String): String? {
        val clean = url.trim()
        return when {
            clean.endsWith(".ts", ignoreCase = true) -> clean.dropLast(3) + ".m3u8"
            clean.endsWith(".m3u8", ignoreCase = true) -> clean.dropLast(5) + ".ts"
            else -> null
        }
    }

    override fun onCreate() {
        super.onCreate()

        val trackSelector = DefaultTrackSelector(this).apply {
            setParameters(
                buildUponParameters()
                    // Car audio playback skips video decoding for instant start & reliable cellular streaming
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            )
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = buildFastDiamondExoPlayer(
            context = this,
            okHttpClient = okHttpClient,
            trackSelector = trackSelector,
            useSoftwareDecoder = false,
            minBufferMs = 2000,
            maxBufferMs = 20000,
            bufferForPlaybackMs = 600,
            bufferForPlaybackAfterRebufferMs = 1200
        ).apply {
            setAudioAttributes(audioAttributes, true)
            setHandleAudioBecomingNoisy(true)
            setWakeMode(C.WAKE_MODE_NETWORK)
        }

        // Auto-fallback between .ts and .m3u8 if an IPTV stream fails in the car
        var lastSwappedMediaId: String? = null
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val current = player.currentMediaItem ?: return
                val rawUrl = current.localConfiguration?.uri?.toString().orEmpty()
                val altUrl = swapLiveExtension(rawUrl) ?: return
                if (lastSwappedMediaId == current.mediaId) return
                lastSwappedMediaId = current.mediaId
                val idx = player.currentMediaItemIndex
                val replacement = current.buildUpon()
                    .setUri(altUrl)
                    .setMimeType(if (altUrl.contains(".m3u8", true)) MimeTypes.APPLICATION_M3U8 else null)
                    .build()
                runCatching {
                    player.replaceMediaItem(idx, replacement)
                    player.prepare()
                    player.play()
                }
            }
        })

        exoPlayer = player

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            1001,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaLibrarySession = MediaLibrarySession.Builder(this, player, DiamondAutoLibraryCallback())
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaLibrarySession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaLibrarySession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 ||
            player.playbackState == Player.STATE_ENDED
        ) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaLibrarySession?.run {
            player.release()
            release()
        }
        mediaLibrarySession = null
        exoPlayer = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun safeArtUri(url: String?): Uri? {
        val clean = url?.trim().orEmpty()
        return if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) {
            runCatching { Uri.parse(clean) }.getOrNull()
        } else {
            null
        }
    }

    private fun buildFolderItem(
        id: String,
        title: String,
        subtitle: String = "",
        mediaType: Int = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
        playableStyle: Int = CONTENT_STYLE_LIST
    ): MediaItem {
        val extras = Bundle().apply {
            putInt(EXTRA_CONTENT_STYLE_BROWSABLE, CONTENT_STYLE_LIST)
            putInt(EXTRA_CONTENT_STYLE_PLAYABLE, playableStyle)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setSubtitle(subtitle.ifBlank { null })
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(mediaType)
            .setExtras(extras)
            .build()
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun buildChannelMediaItem(ch: ChannelEntity): MediaItem {
        val cleanUrl = ch.streamUrl.trim()
        val metadata = MediaMetadata.Builder()
            .setTitle(ch.name)
            .setSubtitle(ch.currentProgramTitle.ifBlank { "Live TV" })
            .setArtist(ch.currentProgramTitle.ifBlank { "Diamonds+ Live TV" })
            .setArtworkUri(safeArtUri(ch.logoUrl))
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
            .build()
        val builder = MediaItem.Builder()
            .setMediaId("$PREFIX_CHANNEL${ch.id}")
            .setUri(cleanUrl)
            .setMediaMetadata(metadata)
        if (cleanUrl.contains(".m3u8", ignoreCase = true)) {
            builder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        return builder.build()
    }

    private fun buildVodMediaItem(vod: VodEntity): MediaItem {
        val cleanUrl = vod.streamUrl.trim()
        val isPlayableDirect = cleanUrl.startsWith("http://", true) ||
            cleanUrl.startsWith("https://", true) ||
            cleanUrl.startsWith("file://", true)
        val metadata = MediaMetadata.Builder()
            .setTitle(vod.title)
            .setSubtitle(
                listOf(vod.releaseYear, vod.genre)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                    .ifBlank { if (vod.mediaType == "series") "Series" else "Movie" }
            )
            .setArtist(vod.genre.ifBlank { "Diamonds+" })
            .setArtworkUri(safeArtUri(vod.posterUrl))
            .setIsBrowsable(false)
            .setIsPlayable(isPlayableDirect)
            .setMediaType(
                if (vod.mediaType == "series") MediaMetadata.MEDIA_TYPE_TV_SHOW
                else MediaMetadata.MEDIA_TYPE_MOVIE
            )
            .build()
        val builder = MediaItem.Builder()
            .setMediaId("$PREFIX_VOD${vod.id}")
            .setMediaMetadata(metadata)
        if (isPlayableDirect) {
            builder.setUri(cleanUrl)
            if (cleanUrl.contains(".m3u8", ignoreCase = true)) {
                builder.setMimeType(MimeTypes.APPLICATION_M3U8)
            }
        }
        return builder.build()
    }

    private fun <T> paginate(list: List<T>, page: Int, pageSize: Int): ImmutableList<T> {
        if (list.isEmpty()) return ImmutableList.of()
        val safePage = page.coerceAtLeast(0)
        val safeSize = if (pageSize <= 0 || pageSize == Int.MAX_VALUE) 100 else pageSize.coerceAtMost(200)
        val from = (safePage * safeSize).coerceAtMost(list.size)
        val to = (from + safeSize).coerceAtMost(list.size)
        return ImmutableList.copyOf(list.subList(from, to))
    }

    private suspend fun getVisibleCategories(type: String): List<CategoryEntity> {
        val settings = runCatching { localPlaylistStore.loadSettings() }.getOrNull()
        val hidden = settings?.hiddenCategories.orEmpty()
        return mediaDao.getCategories(type).filter { cat ->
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

    private suspend fun resolveSingleMediaItem(rawItem: MediaItem): MediaItem? {
        val id = rawItem.mediaId
        if (rawItem.localConfiguration?.uri != null &&
            rawItem.localConfiguration?.uri.toString().isNotBlank()
        ) {
            return rawItem
        }
        return when {
            id.startsWith(PREFIX_CHANNEL) -> {
                val chId = id.removePrefix(PREFIX_CHANNEL)
                mediaDao.getChannelById(chId)?.let { buildChannelMediaItem(it) }
            }
            id.startsWith(PREFIX_VOD) -> {
                val vodId = id.removePrefix(PREFIX_VOD)
                mediaDao.getVodById(vodId)?.let { buildVodMediaItem(it) }
            }
            else -> null
        }
    }

    private suspend fun resolveQueueForSelection(selectedItem: MediaItem): MediaSession.MediaItemsWithStartPosition? {
        val id = selectedItem.mediaId
        if (id.startsWith(PREFIX_CHANNEL)) {
            val chId = id.removePrefix(PREFIX_CHANNEL)
            val target = mediaDao.getChannelById(chId) ?: return null
            // Queue siblings from the same category so steering-wheel Next / Prev zaps channels!
            val siblings = mediaDao.getChannelsByCategoryOnce(target.categoryId, limit = 120)
                .ifEmpty { listOf(target) }
            val startIdx = siblings.indexOfFirst { it.id == target.id }.let { if (it >= 0) it else 0 }
            val queue = siblings.map { buildChannelMediaItem(it) }
            return MediaSession.MediaItemsWithStartPosition(queue, startIdx, C.TIME_UNSET)
        }
        val resolved = resolveSingleMediaItem(selectedItem) ?: return null
        return MediaSession.MediaItemsWithStartPosition(listOf(resolved), 0, C.TIME_UNSET)
    }

    private suspend fun searchCatalog(query: String): List<MediaItem> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        val liveMatches = mediaDao.searchChannelsOnce(clean, limit = 40).map { buildChannelMediaItem(it) }
        val vodMatches = mediaDao.searchVodOnce(clean, limit = 30)
            .filter { it.streamUrl.startsWith("http://", true) || it.streamUrl.startsWith("https://", true) }
            .map { buildVodMediaItem(it) }
        return liveMatches + vodMatches
    }

    private inner class DiamondAutoLibraryCallback : MediaLibrarySession.Callback {

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> = serviceScope.future(Dispatchers.IO) {
            val rootExtras = Bundle().apply {
                putInt(EXTRA_CONTENT_STYLE_BROWSABLE, CONTENT_STYLE_LIST)
                putInt(EXTRA_CONTENT_STYLE_PLAYABLE, CONTENT_STYLE_LIST)
                putBoolean("android.media.browse.SEARCH_SUPPORTED", true)
            }
            val rootItem = MediaItem.Builder()
                .setMediaId(ROOT_ID)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle("Diamonds+")
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                        .setExtras(rootExtras)
                        .build()
                )
                .build()
            val resultParams = LibraryParams.Builder()
                .setExtras(rootExtras)
                .build()
            LibraryResult.ofItem(rootItem, resultParams)
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = serviceScope.future(Dispatchers.IO) {
            val items: List<MediaItem> = when {
                parentId == ROOT_ID -> listOf(
                    buildFolderItem(
                        id = NODE_FAVORITES,
                        title = "Favorites",
                        subtitle = "Starred channels & streams",
                        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
                    ),
                    buildFolderItem(
                        id = NODE_LIVE_TV,
                        title = "Live TV",
                        subtitle = "Live channels & sports audio",
                        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS
                    ),
                    buildFolderItem(
                        id = NODE_RECENT,
                        title = "Recent",
                        subtitle = "Recently played channels",
                        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
                    ),
                    buildFolderItem(
                        id = NODE_MOVIES,
                        title = "Movies",
                        subtitle = "Movie catalog",
                        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MOVIES,
                        playableStyle = CONTENT_STYLE_GRID
                    )
                )

                parentId == NODE_FAVORITES -> {
                    val favChannels = mediaDao.getFavoriteChannelsOnce(limit = 150)
                        .map { buildChannelMediaItem(it) }
                    val favVod = mediaDao.getFavoriteVodOnce(limit = 50)
                        .filter { it.streamUrl.startsWith("http://", true) || it.streamUrl.startsWith("https://", true) }
                        .map { buildVodMediaItem(it) }
                    (favChannels + favVod).ifEmpty {
                        mediaDao.getSampleChannels(40).map { buildChannelMediaItem(it) }
                    }
                }

                parentId == NODE_RECENT -> {
                    val settings = runCatching { localPlaylistStore.loadSettings() }.getOrNull()
                    val recentIds = settings?.recentChannelIds.orEmpty().take(50)
                    if (recentIds.isNotEmpty()) {
                        val byId = mediaDao.getChannelsByIds(recentIds).associateBy { it.id }
                        recentIds.mapNotNull { byId[it]?.let { ch -> buildChannelMediaItem(ch) } }
                    } else {
                        mediaDao.getSampleChannels(40).map { buildChannelMediaItem(it) }
                    }
                }

                parentId == NODE_LIVE_TV -> {
                    val cats = getVisibleCategories("live")
                    if (cats.isNotEmpty()) {
                        cats.map { cat ->
                            buildFolderItem(
                                id = "$PREFIX_LIVE_CAT${cat.id}",
                                title = cat.name,
                                mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS
                            )
                        }
                    } else {
                        mediaDao.getSampleChannels(80).map { buildChannelMediaItem(it) }
                    }
                }

                parentId.startsWith(PREFIX_LIVE_CAT) -> {
                    val catId = parentId.removePrefix(PREFIX_LIVE_CAT)
                    mediaDao.getChannelsByCategoryOnce(catId, limit = 250)
                        .map { buildChannelMediaItem(it) }
                }

                parentId == NODE_MOVIES -> {
                    val cats = getVisibleCategories("vod")
                    if (cats.isNotEmpty()) {
                        cats.map { cat ->
                            buildFolderItem(
                                id = "$PREFIX_MOVIE_CAT${cat.id}",
                                title = cat.name,
                                mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MOVIES,
                                playableStyle = CONTENT_STYLE_GRID
                            )
                        }
                    } else {
                        mediaDao.getSampleVodByType("movie", limit = 80).map { buildVodMediaItem(it) }
                    }
                }

                parentId.startsWith(PREFIX_MOVIE_CAT) -> {
                    val catId = parentId.removePrefix(PREFIX_MOVIE_CAT)
                    mediaDao.getVodByCategoryOnce("movie", catId, limit = 200)
                        .map { buildVodMediaItem(it) }
                }

                parentId == NODE_SERIES -> {
                    val cats = getVisibleCategories("series")
                    cats.map { cat ->
                        buildFolderItem(
                            id = "$PREFIX_SERIES_CAT${cat.id}",
                            title = cat.name,
                            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_TV_SHOWS,
                            playableStyle = CONTENT_STYLE_GRID
                        )
                    }
                }

                parentId.startsWith(PREFIX_SERIES_CAT) -> {
                    val catId = parentId.removePrefix(PREFIX_SERIES_CAT)
                    mediaDao.getVodByCategoryOnce("series", catId, limit = 200)
                        .filter { it.streamUrl.startsWith("http://", true) || it.streamUrl.startsWith("https://", true) }
                        .map { buildVodMediaItem(it) }
                }

                else -> emptyList()
            }
            LibraryResult.ofItemList(paginate(items, page, pageSize), params)
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> = serviceScope.future(Dispatchers.IO) {
            val resolved = resolveSingleMediaItem(MediaItem.Builder().setMediaId(mediaId).build())
            if (resolved != null) {
                LibraryResult.ofItem(resolved, null)
            } else {
                LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            }
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> = serviceScope.future(Dispatchers.IO) {
            val matches = searchCatalog(query)
            session.notifySearchResultChanged(browser, query, matches.size, params)
            LibraryResult.ofVoid(params)
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = serviceScope.future(Dispatchers.IO) {
            val matches = searchCatalog(query)
            LibraryResult.ofItemList(paginate(matches, page, pageSize), params)
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>
        ): ListenableFuture<List<MediaItem>> = serviceScope.future(Dispatchers.IO) {
            mediaItems.mapNotNull { item ->
                val searchQuery = item.requestMetadata.searchQuery
                if (!searchQuery.isNullOrBlank()) {
                    searchCatalog(searchQuery).firstOrNull()
                } else {
                    resolveSingleMediaItem(item)
                }
            }
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = serviceScope.future(Dispatchers.IO) {
            if (mediaItems.size == 1) {
                val single = mediaItems.first()
                val voiceQuery = single.requestMetadata.searchQuery
                if (!voiceQuery.isNullOrBlank()) {
                    val matches = searchCatalog(voiceQuery)
                    if (matches.isNotEmpty()) {
                        return@future MediaSession.MediaItemsWithStartPosition(matches, 0, C.TIME_UNSET)
                    }
                }
                resolveQueueForSelection(single)?.let { return@future it }
            }
            val resolved = mediaItems.mapNotNull { resolveSingleMediaItem(it) }
            val safeIdx = startIndex.coerceIn(0, (resolved.size - 1).coerceAtLeast(0))
            MediaSession.MediaItemsWithStartPosition(resolved, safeIdx, startPositionMs)
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = serviceScope.future(Dispatchers.IO) {
            val settings = runCatching { localPlaylistStore.loadSettings() }.getOrNull()
            val recentIds = settings?.recentChannelIds.orEmpty().take(30)
            val channels = if (recentIds.isNotEmpty()) {
                val byId = mediaDao.getChannelsByIds(recentIds).associateBy { it.id }
                recentIds.mapNotNull { byId[it] }
            } else {
                mediaDao.getFavoriteChannelsOnce(limit = 30)
            }.ifEmpty {
                mediaDao.getSampleChannels(30)
            }
            val items = channels.map { buildChannelMediaItem(it) }
            MediaSession.MediaItemsWithStartPosition(items, 0, C.TIME_UNSET)
        }
    }
}
