package com.diamondplus.player.auto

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
import com.diamondplus.player.data.local.DiamondMediaDao
import com.diamondplus.player.data.local.LocalPlaylistStore
import com.diamondplus.player.data.remote.M3uParser
import com.diamondplus.player.ui.player.buildFastDiamondExoPlayer
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

/**
 * Always-visible Android Auto MediaLibraryService for Diamonds+.
 *
 * Ensures Diamonds+ ALWAYS appears in the Android Auto car launcher (even on sideloaded APKs
 * where Android Auto restricts standalone CarAppService templates) with full browsing and
 * search for Live TV, Movies, Series, Favorites, and Recent channels.
 */
@OptIn(UnstableApi::class)
@AndroidEntryPoint
class DiamondAutoMediaService : MediaLibraryService() {

    companion object {
        private const val ROOT_ID = "diamond_auto_root"
        private const val TAB_LIVE = "diamond_tab_live"
        private const val TAB_MOVIES = "diamond_tab_movies"
        private const val TAB_SERIES = "diamond_tab_series"
        private const val TAB_FAVORITES = "diamond_tab_favorites"
        private const val TAB_RECENT = "diamond_tab_recent"

        private const val PREFIX_LIVE_CAT = "live_cat:"
        private const val PREFIX_MOVIE_CAT = "movie_cat:"
        private const val PREFIX_SERIES_CAT = "series_cat:"
        private const val PREFIX_SERIES_ITEM = "series_item:"
        private const val PREFIX_CHANNEL = "ch:"
        private const val PREFIX_VOD = "vod:"
        private const val PREFIX_EPISODE = "ep:"
    }

    @Inject
    lateinit var okHttpClient: OkHttpClient

    @Inject
    lateinit var mediaDao: DiamondMediaDao

    @Inject
    lateinit var localPlaylistStore: LocalPlaylistStore

    @Inject
    lateinit var m3uParser: M3uParser

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaLibrarySession: MediaLibrarySession? = null
    private var exoPlayer: ExoPlayer? = null
    private var lastSwappedId: String? = null
    private val resolvedEpisodeCache = ConcurrentHashMap<String, MediaItem>()

    override fun onCreate() {
        super.onCreate()

        val trackSelector = DefaultTrackSelector(this).apply {
            setParameters(
                buildUponParameters()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                    .setForceHighestSupportedBitrate(false)
            )
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val player = buildFastDiamondExoPlayer(
            context = this,
            okHttpClient = okHttpClient,
            trackSelector = trackSelector,
            useSoftwareDecoder = false,
            minBufferMs = 1500,
            maxBufferMs = 15000,
            bufferForPlaybackMs = 500,
            bufferForPlaybackAfterRebufferMs = 1000
        ).apply {
            setAudioAttributes(audioAttributes, true)
            setHandleAudioBecomingNoisy(true)
            setWakeMode(C.WAKE_MODE_NETWORK)
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    val current = currentMediaItem ?: return
                    val currentUri = current.localConfiguration?.uri?.toString().orEmpty()
                    val altUrl = swapLiveExtension(currentUri)
                    if (altUrl != null && lastSwappedId != current.mediaId) {
                        lastSwappedId = current.mediaId
                        val replacement = current.buildUpon()
                            .setUri(altUrl)
                            .setMimeType(if (altUrl.contains(".m3u8", true)) MimeTypes.APPLICATION_M3U8 else null)
                            .build()
                        setMediaItem(replacement)
                        prepare()
                        playWhenReady = true
                    }
                }
            })
        }
        exoPlayer = player

        mediaLibrarySession = MediaLibrarySession.Builder(this, player, DiamondLibraryCallback())
            .setId("diamond_auto_media_session")
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaLibrarySession
    }

    override fun onDestroy() {
        mediaLibrarySession?.release()
        mediaLibrarySession = null
        runCatching {
            exoPlayer?.stop()
            exoPlayer?.release()
        }
        exoPlayer = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun swapLiveExtension(url: String): String? {
        val clean = url.trim()
        return when {
            clean.endsWith(".ts", ignoreCase = true) -> clean.dropLast(3) + ".m3u8"
            clean.endsWith(".m3u8", ignoreCase = true) -> clean.dropLast(5) + ".ts"
            else -> null
        }
    }

    private fun buildFolderItem(id: String, title: String, subtitle: String = ""): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
            .build()
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun buildPlayableItem(
        id: String,
        title: String,
        subtitle: String,
        streamUrl: String,
        artworkUrl: String = ""
    ): MediaItem {
        val metaBuilder = MediaMetadata.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setArtist(subtitle)
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_VIDEO)
        if (artworkUrl.startsWith("http://", true) || artworkUrl.startsWith("https://", true)) {
            metaBuilder.setArtworkUri(Uri.parse(artworkUrl))
        }
        val itemBuilder = MediaItem.Builder()
            .setMediaId(id)
            .setUri(streamUrl.trim())
            .setMediaMetadata(metaBuilder.build())
        if (streamUrl.contains(".m3u8", ignoreCase = true)) {
            itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        return itemBuilder.build()
    }

    private suspend fun getVisibleCategories(type: String) = withContext(Dispatchers.IO) {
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

    private suspend fun resolveSingleMediaItem(item: MediaItem): MediaItem {
        val existingUri = item.localConfiguration?.uri?.toString().orEmpty()
        if (existingUri.startsWith("http://", true) || existingUri.startsWith("https://", true)) {
            return item
        }
        val id = item.mediaId
        resolvedEpisodeCache[id]?.let { return it }

        return withContext(Dispatchers.IO) {
            when {
                id.startsWith(PREFIX_CHANNEL) -> {
                    val chId = id.removePrefix(PREFIX_CHANNEL)
                    val ch = mediaDao.getChannelById(chId)
                    if (ch != null && ch.streamUrl.isNotBlank()) {
                        buildPlayableItem(
                            id = id,
                            title = ch.name.ifBlank { "Live TV" },
                            subtitle = ch.currentProgramTitle.ifBlank { "Live TV" },
                            streamUrl = ch.streamUrl,
                            artworkUrl = ch.logoUrl
                        )
                    } else item
                }
                id.startsWith(PREFIX_VOD) -> {
                    val vodId = id.removePrefix(PREFIX_VOD)
                    val vod = mediaDao.getVodById(vodId)
                    if (vod != null && (vod.streamUrl.startsWith("http://", true) || vod.streamUrl.startsWith("https://", true))) {
                        buildPlayableItem(
                            id = id,
                            title = vod.title.ifBlank { "Movie" },
                            subtitle = vod.releaseYear.ifBlank { "Movies" },
                            streamUrl = vod.streamUrl,
                            artworkUrl = vod.posterUrl
                        )
                    } else item
                }
                else -> item
            }
        }
    }

    private inner class DiamondLibraryCallback : MediaLibrarySession.Callback {

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> = serviceScope.future {
            val extras = Bundle().apply {
                putBoolean("android.media.browse.SEARCH_SUPPORTED", true)
            }
            val rootParams = LibraryParams.Builder()
                .setExtras(extras)
                .build()
            LibraryResult.ofItem(buildFolderItem(ROOT_ID, "Diamonds+"), rootParams)
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = serviceScope.future {
            val items: List<MediaItem> = withContext(Dispatchers.IO) {
                when {
                    parentId == ROOT_ID -> listOf(
                        buildFolderItem(TAB_LIVE, "Live TV", "Live channels & sports"),
                        buildFolderItem(TAB_MOVIES, "Movies", "VOD movies"),
                        buildFolderItem(TAB_SERIES, "Series", "TV shows & episodes"),
                        buildFolderItem(TAB_FAVORITES, "Favorites", "Starred channels & movies"),
                        buildFolderItem(TAB_RECENT, "Recent", "Recently watched")
                    )

                    parentId == TAB_LIVE -> getVisibleCategories("live").map { cat ->
                        buildFolderItem("$PREFIX_LIVE_CAT${cat.id}", cat.name.ifBlank { "Live TV" })
                    }

                    parentId == TAB_MOVIES -> getVisibleCategories("vod").map { cat ->
                        buildFolderItem("$PREFIX_MOVIE_CAT${cat.id}", cat.name.ifBlank { "Movies" })
                    }

                    parentId == TAB_SERIES -> getVisibleCategories("series").map { cat ->
                        buildFolderItem("$PREFIX_SERIES_CAT${cat.id}", cat.name.ifBlank { "Series" })
                    }

                    parentId.startsWith(PREFIX_LIVE_CAT) -> {
                        val catId = parentId.removePrefix(PREFIX_LIVE_CAT)
                        mediaDao.getChannelsByCategoryOnce(catId, limit = 150).map { ch ->
                            buildPlayableItem(
                                id = "$PREFIX_CHANNEL${ch.id}",
                                title = ch.name.ifBlank { "Live Channel" },
                                subtitle = ch.currentProgramTitle.ifBlank { "Live TV" },
                                streamUrl = ch.streamUrl,
                                artworkUrl = ch.logoUrl
                            )
                        }
                    }

                    parentId.startsWith(PREFIX_MOVIE_CAT) -> {
                        val catId = parentId.removePrefix(PREFIX_MOVIE_CAT)
                        mediaDao.getVodByCategoryOnce("movie", catId, limit = 120)
                            .filter { it.streamUrl.startsWith("http://", true) || it.streamUrl.startsWith("https://", true) }
                            .map { vod ->
                                buildPlayableItem(
                                    id = "$PREFIX_VOD${vod.id}",
                                    title = vod.title.ifBlank { "Movie" },
                                    subtitle = vod.releaseYear.ifBlank { "Movies" },
                                    streamUrl = vod.streamUrl,
                                    artworkUrl = vod.posterUrl
                                )
                            }
                    }

                    parentId.startsWith(PREFIX_SERIES_CAT) -> {
                        val catId = parentId.removePrefix(PREFIX_SERIES_CAT)
                        mediaDao.getVodByCategoryOnce("series", catId, limit = 120).map { vod ->
                            if (vod.streamUrl.startsWith("xtream_series://")) {
                                buildFolderItem(
                                    id = "$PREFIX_SERIES_ITEM${vod.id}",
                                    title = vod.title.ifBlank { "Series" },
                                    subtitle = vod.releaseYear.ifBlank { "Series" }
                                )
                            } else {
                                buildPlayableItem(
                                    id = "$PREFIX_VOD${vod.id}",
                                    title = vod.title.ifBlank { "Series" },
                                    subtitle = vod.releaseYear.ifBlank { "Series" },
                                    streamUrl = vod.streamUrl,
                                    artworkUrl = vod.posterUrl
                                )
                            }
                        }
                    }

                    parentId.startsWith(PREFIX_SERIES_ITEM) -> {
                        val vodId = parentId.removePrefix(PREFIX_SERIES_ITEM)
                        val series = mediaDao.getVodById(vodId)
                        if (series != null) {
                            val details = runCatching { m3uParser.fetchSeriesFullDetails(series) }.getOrNull()
                            details?.episodes.orEmpty().map { ep ->
                                val epId = "$PREFIX_EPISODE${series.id}:${ep.id}"
                                val item = buildPlayableItem(
                                    id = epId,
                                    title = "S${ep.seasonNumber} E${ep.episodeNum} · ${ep.title.ifBlank { "Episode ${ep.episodeNum}" }}",
                                    subtitle = series.title.ifBlank { "Series" },
                                    streamUrl = ep.streamUrl,
                                    artworkUrl = series.posterUrl
                                )
                                resolvedEpisodeCache[epId] = item
                                item
                            }
                        } else emptyList()
                    }

                    parentId == TAB_FAVORITES -> {
                        val chItems = mediaDao.getFavoriteChannelsOnce(limit = 100).map { ch ->
                            buildPlayableItem(
                                id = "$PREFIX_CHANNEL${ch.id}",
                                title = ch.name.ifBlank { "Live Channel" },
                                subtitle = ch.currentProgramTitle.ifBlank { "Favorites" },
                                streamUrl = ch.streamUrl,
                                artworkUrl = ch.logoUrl
                            )
                        }
                        val vodItems = mediaDao.getFavoriteVodOnce(limit = 60)
                            .filter { it.streamUrl.startsWith("http://", true) || it.streamUrl.startsWith("https://", true) }
                            .map { vod ->
                                buildPlayableItem(
                                    id = "$PREFIX_VOD${vod.id}",
                                    title = vod.title.ifBlank { "Movie" },
                                    subtitle = vod.releaseYear.ifBlank { "Favorites" },
                                    streamUrl = vod.streamUrl,
                                    artworkUrl = vod.posterUrl
                                )
                            }
                        chItems + vodItems
                    }

                    parentId == TAB_RECENT -> {
                        val settings = runCatching { localPlaylistStore.loadSettings() }.getOrNull()
                        val ids = settings?.recentChannelIds.orEmpty().take(50)
                        val recentChannels = if (ids.isNotEmpty()) {
                            val byId = mediaDao.getChannelsByIds(ids).associateBy { it.id }
                            ids.mapNotNull { byId[it] }
                        } else {
                            mediaDao.getSampleChannels(40)
                        }
                        recentChannels.map { ch ->
                            buildPlayableItem(
                                id = "$PREFIX_CHANNEL${ch.id}",
                                title = ch.name.ifBlank { "Live Channel" },
                                subtitle = ch.currentProgramTitle.ifBlank { "Recent" },
                                streamUrl = ch.streamUrl,
                                artworkUrl = ch.logoUrl
                            )
                        }
                    }

                    else -> emptyList()
                }
            }

            val safePage = page.coerceAtLeast(0)
            val safeSize = pageSize.coerceAtLeast(1)
            val sliced = items.drop(safePage * safeSize).take(safeSize)
            LibraryResult.ofItemList(ImmutableList.copyOf(sliced), params)
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> = serviceScope.future {
            val resolved = resolveSingleMediaItem(MediaItem.Builder().setMediaId(mediaId).build())
            LibraryResult.ofItem(resolved, null)
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> = serviceScope.future {
            lastSwappedId = null
            mediaItems.map { resolveSingleMediaItem(it) }.toMutableList()
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> = serviceScope.future {
            val clean = query.trim()
            val count = withContext(Dispatchers.IO) {
                if (clean.length < 2) 0
                else mediaDao.searchChannelsOnce(clean, 25).size + mediaDao.searchVodOnce(clean, 25).size
            }
            session.notifySearchResultChanged(browser, query, count, params)
            LibraryResult.ofVoid(params)
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = serviceScope.future {
            val clean = query.trim()
            val results = withContext(Dispatchers.IO) {
                if (clean.length < 2) return@withContext emptyList<MediaItem>()
                val chs = mediaDao.searchChannelsOnce(clean, 30).map { ch ->
                    buildPlayableItem(
                        id = "$PREFIX_CHANNEL${ch.id}",
                        title = ch.name.ifBlank { "Live TV" },
                        subtitle = ch.currentProgramTitle.ifBlank { "Live TV" },
                        streamUrl = ch.streamUrl,
                        artworkUrl = ch.logoUrl
                    )
                }
                val vods = mediaDao.searchVodOnce(clean, 30).mapNotNull { vod ->
                    if (vod.mediaType == "series" && vod.streamUrl.startsWith("xtream_series://")) {
                        buildFolderItem(
                            id = "$PREFIX_SERIES_ITEM${vod.id}",
                            title = vod.title.ifBlank { "Series" },
                            subtitle = vod.releaseYear.ifBlank { "Series" }
                        )
                    } else if (vod.streamUrl.startsWith("http://", true) || vod.streamUrl.startsWith("https://", true)) {
                        buildPlayableItem(
                            id = "$PREFIX_VOD${vod.id}",
                            title = vod.title.ifBlank { "Movie" },
                            subtitle = vod.releaseYear.ifBlank { "Movies" },
                            streamUrl = vod.streamUrl,
                            artworkUrl = vod.posterUrl
                        )
                    } else null
                }
                chs + vods
            }
            val safePage = page.coerceAtLeast(0)
            val safeSize = pageSize.coerceAtLeast(1)
            val sliced = results.drop(safePage * safeSize).take(safeSize)
            LibraryResult.ofItemList(ImmutableList.copyOf(sliced), params)
        }
    }
}
