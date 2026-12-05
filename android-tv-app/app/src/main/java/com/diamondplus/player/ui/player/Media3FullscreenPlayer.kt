package com.diamondplus.player.ui.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.diamondplus.player.R
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.diamondplus.player.data.local.CategoryEntity
import com.diamondplus.player.data.local.ChannelEntity
import com.diamondplus.player.data.remote.EpgNowNext
import com.diamondplus.player.ui.theme.DiamondProColors
import com.diamondplus.player.ui.theme.DiamondSearchBar
import com.diamondplus.player.ui.theme.ImmersiveDialogBars
import com.diamondplus.player.ui.theme.diamondFocusable
import com.diamondplus.player.ui.theme.tvFocusableClickable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

private fun swapLiveExtension(url: String): String? {
    val clean = url.trim()
    return when {
        clean.endsWith(".ts", ignoreCase = true) -> clean.dropLast(3) + ".m3u8"
        clean.endsWith(".m3u8", ignoreCase = true) -> clean.dropLast(5) + ".ts"
        else -> null
    }
}

private enum class AspectMode(val label: String, val resizeMode: Int) {
    FIT("Fit", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    FILL("Fill", AspectRatioFrameLayout.RESIZE_MODE_FILL),
    ZOOM("Zoom 16:9", AspectRatioFrameLayout.RESIZE_MODE_ZOOM)
}

private data class TrackOption(
    val label: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val isSelected: Boolean,
    val trackGroup: Tracks.Group
)

/**
 * Shared ultra-fast Media3 ExoPlayer builder (< 1.5s channel start) supporting
 * local offline files (`file://`), HTTP/HTTPS HLS/TS/MP4/MKV, constant-bitrate seeking,
 * and hardware/software decoder fallback.
 */
@OptIn(UnstableApi::class)
fun buildFastDiamondExoPlayer(
    context: Context,
    okHttpClient: OkHttpClient,
    trackSelector: DefaultTrackSelector,
    useSoftwareDecoder: Boolean,
    minBufferMs: Int = 1500,
    maxBufferMs: Int = 15000,
    bufferForPlaybackMs: Int = 500,
    bufferForPlaybackAfterRebufferMs: Int = 1000
): ExoPlayer {
    val renderersFactory = DefaultRenderersFactory(context).apply {
        setExtensionRendererMode(
            if (useSoftwareDecoder) DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
            else DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
        )
        setEnableDecoderFallback(true)
    }

    val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            minBufferMs,
            maxBufferMs,
            bufferForPlaybackMs,
            bufferForPlaybackAfterRebufferMs
        )
        .setPrioritizeTimeOverSizeThresholds(true)
        .build()

    val httpFactory = OkHttpDataSource.Factory(okHttpClient)
        .setUserAgent("VLC/3.0.20 LibVLC/3.0.20")

    // DefaultDataSource wraps httpFactory so BOTH remote HTTP/HTTPS AND offline file:// work seamlessly
    val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)

    val extractorsFactory = DefaultExtractorsFactory()
        .setConstantBitrateSeekingEnabled(true)

    return ExoPlayer.Builder(context, renderersFactory)
        .setTrackSelector(trackSelector)
        .setLoadControl(loadControl)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory))
        .build()
}

/**
 * Live Inline Mini-Player embedded in Column 3 of Live TV (single click starts live playback immediately,
 * double click opens Fullscreen!).
 */
@kotlin.OptIn(ExperimentalFoundationApi::class)
@OptIn(UnstableApi::class)
@Composable
fun Media3InlineMiniPlayer(
    streamUrl: String,
    channelName: String,
    okHttpClient: OkHttpClient,
    useSoftwareDecoder: Boolean,
    onDoubleClickFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var activeUrl by remember(streamUrl) { mutableStateOf(streamUrl) }
    var autoSwapped by remember(streamUrl) { mutableStateOf(false) }
    var buffering by remember(streamUrl) { mutableStateOf(true) }
    var errorMsg by remember(streamUrl) { mutableStateOf<String?>(null) }

    val trackSelector = remember { DefaultTrackSelector(context) }
    val miniPlayer = remember(useSoftwareDecoder) {
        buildFastDiamondExoPlayer(
            context = context,
            okHttpClient = okHttpClient,
            trackSelector = trackSelector,
            useSoftwareDecoder = useSoftwareDecoder,
            minBufferMs = 1200,
            maxBufferMs = 10000,
            bufferForPlaybackMs = 450,
            bufferForPlaybackAfterRebufferMs = 900
        )
    }

    LaunchedEffect(activeUrl, miniPlayer) {
        errorMsg = null
        buffering = true
        val builder = MediaItem.Builder().setUri(activeUrl)
        if (activeUrl.contains(".m3u8", ignoreCase = true)) {
            builder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        miniPlayer.setMediaItem(builder.build())
        miniPlayer.prepare()
        miniPlayer.playWhenReady = true
    }

    DisposableEffect(miniPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) errorMsg = null
            }

            override fun onPlayerError(error: PlaybackException) {
                buffering = false
                val alt = swapLiveExtension(activeUrl)
                if (!autoSwapped && alt != null) {
                    autoSwapped = true
                    activeUrl = alt
                } else {
                    errorMsg = "Erreur flux (${error.errorCodeName})"
                }
            }
        }
        miniPlayer.addListener(listener)
        onDispose {
            miniPlayer.removeListener(listener)
            miniPlayer.release()
        }
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .combinedClickable(
                onClick = { onDoubleClickFullscreen() },
                onDoubleClick = { onDoubleClickFullscreen() }
            )
    ) {
        AndroidView(
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.view_media3_player, null, false) as PlayerView).apply {
                    player = miniPlayer
                    useController = false
                    keepScreenOn = true
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
            },
            update = { view ->
                if (view.player !== miniPlayer) view.player = miniPlayer
                view.keepScreenOn = true
            },
            modifier = Modifier.fillMaxSize()
        )

        if (buffering && errorMsg == null) {
            CircularProgressIndicator(
                color = DiamondProColors.GoldPrimary,
                strokeWidth = 2.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(26.dp)
            )
        }

        if (errorMsg != null) {
            Text(
                text = errorMsg.orEmpty(),
                color = Color(0xFFFCA5A5),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color(0xCC0D101B), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "● LIVE · $channelName",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Plein écran ⛶",
                color = DiamondProColors.GoldPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Full-Featured Commercial Media3 Fullscreen Player:
 * - OK / Enter opens transparent Categories & Channels Quick-Zap Overlay without leaving video
 * - Back closes Quick-Zap Overlay or exits fullscreen directly back to Categories / Channels
 * - Audio Track selector + Built-in & External (.srt) Subtitle importer
 * - Aspect Ratio switcher (Fit / Fill / Zoom 16:9)
 * - Picture-in-Picture (PiP) trigger
 * - External Player launcher (VLC / MX Player)
 * - Auto-saves Continue Watching position & resumes seamlessly
 * - Real-time EPG overlay bar
 */
@OptIn(UnstableApi::class)
@Composable
fun Media3FullscreenPlayer(
    title: String,
    epgSubtitle: String,
    streamUrl: String,
    isLiveTv: Boolean = true,
    initialPositionMs: Long = 0L,
    useSoftwareDecoder: Boolean,
    okHttpClient: OkHttpClient,
    liveCategories: List<CategoryEntity> = emptyList(),
    liveChannels: List<ChannelEntity> = emptyList(),
    currentCategoryId: String = "ALL",
    zapSearchQuery: String = "",
    onZapCategoryChange: ((String) -> Unit)? = null,
    onZapSearchChange: ((String) -> Unit)? = null,
    epgNowNext: EpgNowNext? = null,
    isInPipMode: Boolean = false,
    onSelectChannelFromDrawer: (ChannelEntity) -> Unit = {},
    onProgressUpdate: (positionMs: Long) -> Unit = {},
    onRequestPip: () -> Unit = {},
    onChannelUp: () -> Unit,
    onChannelDown: () -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var osdVisible by remember { mutableStateOf(true) }
    var showQuickZap by remember { mutableStateOf(false) }
    var showTrackDialog by remember { mutableStateOf(false) }
    var controlsLocked by remember { mutableStateOf(false) }
    var localZapCategoryId by remember(currentCategoryId) { mutableStateOf(currentCategoryId) }
    var localZapSearch by remember(zapSearchQuery) { mutableStateOf(zapSearchQuery) }
    val activeZapCategoryId = if (onZapCategoryChange != null) currentCategoryId else localZapCategoryId
    val activeZapSearch = if (onZapSearchChange != null) zapSearchQuery else localZapSearch
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var activeUrl by remember(streamUrl) { mutableStateOf(streamUrl) }
    var externalSubtitleUri by remember(streamUrl) { mutableStateOf<Uri?>(null) }
    var softwareMode by remember(streamUrl, useSoftwareDecoder) { mutableStateOf(useSoftwareDecoder) }
    var aspectMode by remember { mutableStateOf(AspectMode.FIT) }
    var autoTriedSwap by remember(streamUrl) { mutableStateOf(false) }
    var autoTriedSw by remember(streamUrl) { mutableStateOf(false) }
    var retryCounter by remember(streamUrl) { mutableIntStateOf(0) }
    var playbackError by remember(streamUrl) { mutableStateOf<String?>(null) }
    var currentPosMs by remember { mutableLongStateOf(initialPositionMs) }
    var totalDurMs by remember { mutableLongStateOf(0L) }

    // External .srt subtitle picker
    val subtitlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            externalSubtitleUri = uri
            Toast.makeText(context, "Sous-titres externes (.srt) chargés", Toast.LENGTH_SHORT).show()
        }
    }

    val trackSelector = remember {
        DefaultTrackSelector(context).apply {
            setParameters(
                buildUponParameters()
                    .setPreferredAudioLanguage("fr")
                    .setPreferredTextLanguage("fr")
            )
        }
    }

    val exoPlayer = remember(softwareMode) {
        buildFastDiamondExoPlayer(context, okHttpClient, trackSelector, softwareMode)
    }

    // Intercept Android system Back button so it never exits the app
    BackHandler {
        when {
            controlsLocked -> controlsLocked = false
            showTrackDialog -> showTrackDialog = false
            showQuickZap -> showQuickZap = false
            else -> {
                if (!isLiveTv && exoPlayer.duration > 0L) {
                    onProgressUpdate(exoPlayer.currentPosition)
                }
                onExit()
            }
        }
    }

    LaunchedEffect(activeUrl, externalSubtitleUri, exoPlayer, retryCounter) {
        playbackError = null
        isBuffering = true
        val mediaItemBuilder = MediaItem.Builder().setUri(activeUrl)
        if (activeUrl.contains(".m3u8", ignoreCase = true)) {
            mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        externalSubtitleUri?.let { subUri ->
            val subConfig = MediaItem.SubtitleConfiguration.Builder(subUri)
                .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                .setLanguage("fr")
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            mediaItemBuilder.setSubtitleConfigurations(listOf(subConfig))
        }
        exoPlayer.setMediaItem(mediaItemBuilder.build())
        if (!isLiveTv && initialPositionMs > 2000L) {
            exoPlayer.seekTo(initialPositionMs)
        }
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    // Periodic progress tracker + Continue Watching auto-save
    LaunchedEffect(exoPlayer, streamUrl, isLiveTv) {
        while (true) {
            delay(2_000)
            currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            totalDurMs = exoPlayer.duration.coerceAtLeast(0L)
            if (!isLiveTv && totalDurMs > 30_000L && currentPosMs > 5_000L) {
                onProgressUpdate(currentPosMs)
            }
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) {
                    isBuffering = false
                    playbackError = null
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    playbackError = null
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                val swapped = swapLiveExtension(activeUrl)
                if (!autoTriedSwap && swapped != null) {
                    autoTriedSwap = true
                    activeUrl = swapped
                    return
                }
                if (!autoTriedSw && !softwareMode) {
                    autoTriedSw = true
                    softwareMode = true
                    return
                }
                playbackError = "Flux indisponible (${error.errorCodeName})"
                osdVisible = true
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            if (!isLiveTv && exoPlayer.duration > 30_000L && exoPlayer.currentPosition > 5_000L) {
                onProgressUpdate(exoPlayer.currentPosition)
            }
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(osdVisible, playbackError, showQuickZap, showTrackDialog, controlsLocked) {
        if (osdVisible && playbackError == null && !showQuickZap && !showTrackDialog && !controlsLocked) {
            delay(5_500)
            osdVisible = false
        }
    }

    fun launchExternalPlayer() {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(activeUrl), "video/*")
                putExtra("title", title)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Ouvrir avec VLC / MX Player"))
        }.onFailure {
            Toast.makeText(context, "Aucun lecteur externe (VLC/MX) trouvé.", Toast.LENGTH_SHORT).show()
        }
    }

    val rootFocusRequester = remember { FocusRequester() }
    val quickZapCategoryFocusRequester = remember { FocusRequester() }
    val quickZapChannelFocusRequester = remember { FocusRequester() }
    val catListState = rememberLazyListState()
    val chanListState = rememberLazyListState()
    var rootHasFocus by remember { mutableStateOf(false) }

    val drawerCategories = remember(liveCategories) {
        val base = liveCategories.filter { it.id != "RECENT" }.toMutableList()
        if (base.none { it.id == "FAV" }) {
            base.add(0, CategoryEntity(id = "FAV", name = "★ Favoris", type = "live"))
        }
        if (base.none { it.id == "ALL" }) {
            base.add(0, CategoryEntity(id = "ALL", name = "Toutes les chaînes", type = "live"))
        }
        base.distinctBy { it.id }
    }

    val filteredZapChannels = remember(liveChannels, activeZapCategoryId, activeZapSearch, onZapCategoryChange) {
        val q = activeZapSearch.trim()
        if (onZapCategoryChange != null) {
            liveChannels.filter { ch ->
                q.isBlank() || ch.name.contains(q, ignoreCase = true)
            }.take(400)
        } else {
            liveChannels.filter { ch ->
                val catOk = activeZapCategoryId == "ALL" ||
                    (activeZapCategoryId == "FAV" && ch.isFavorite) ||
                    ch.categoryId == activeZapCategoryId
                val qOk = q.isBlank() || ch.name.contains(q, ignoreCase = true)
                catOk && qOk
            }.take(400)
        }
    }

    LaunchedEffect(Unit) {
        delay(80)
        if (!showQuickZap && !showTrackDialog) {
            runCatching { rootFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(showQuickZap) {
        if (showQuickZap) {
            val catIdx = drawerCategories.indexOfFirst { it.id == activeZapCategoryId }.coerceAtLeast(0)
            val chanIdx = filteredZapChannels.indexOfFirst { it.streamUrl == streamUrl }.coerceAtLeast(0)
            if (drawerCategories.isNotEmpty()) {
                runCatching { catListState.scrollToItem(catIdx) }
            }
            if (filteredZapChannels.isNotEmpty()) {
                runCatching { chanListState.scrollToItem(chanIdx) }
            }
            delay(80)
            val focused = if (filteredZapChannels.isNotEmpty()) {
                runCatching { quickZapChannelFocusRequester.requestFocus() }.isSuccess
            } else {
                false
            }
            if (!focused && drawerCategories.isNotEmpty()) {
                runCatching { quickZapCategoryFocusRequester.requestFocus() }
            }
            // Secondary focus pass for slower Android TV boxes
            delay(100)
            if (showQuickZap) {
                if (filteredZapChannels.isNotEmpty()) {
                    runCatching { quickZapChannelFocusRequester.requestFocus() }
                } else if (drawerCategories.isNotEmpty()) {
                    runCatching { quickZapCategoryFocusRequester.requestFocus() }
                }
            }
        } else {
            delay(60)
            runCatching { rootFocusRequester.requestFocus() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocusRequester)
            .onFocusChanged { rootHasFocus = it.isFocused }
            .focusable(enabled = !showQuickZap && !showTrackDialog)
            .onPreviewKeyEvent { event ->
                val code = event.nativeKeyEvent.keyCode
                // When Quick-Zap drawer or Audio/Subtitle dialog is open, ONLY intercept Back/Escape
                // so D-Pad Up/Down/Left/Right and OK/Enter go directly to the focused drawer items!
                if (showTrackDialog || showQuickZap) {
                    val isBackKey = code == android.view.KeyEvent.KEYCODE_BACK ||
                        code == android.view.KeyEvent.KEYCODE_ESCAPE
                    when {
                        isBackKey && event.type == KeyEventType.KeyDown -> true
                        isBackKey && event.type == KeyEventType.KeyUp -> {
                            if (showTrackDialog) {
                                showTrackDialog = false
                            } else {
                                showQuickZap = false
                            }
                            true
                        }
                        else -> false
                    }
                } else {
                    val isSelectKey = code == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                        code == android.view.KeyEvent.KEYCODE_ENTER ||
                        code == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
                    val isBackKey = code == android.view.KeyEvent.KEYCODE_BACK ||
                        code == android.view.KeyEvent.KEYCODE_ESCAPE
                    val isSideKey = code == android.view.KeyEvent.KEYCODE_DPAD_LEFT ||
                        code == android.view.KeyEvent.KEYCODE_DPAD_RIGHT
                    val isChannelUpKey = code == android.view.KeyEvent.KEYCODE_DPAD_UP ||
                        code == android.view.KeyEvent.KEYCODE_CHANNEL_UP
                    val isChannelDownKey = code == android.view.KeyEvent.KEYCODE_DPAD_DOWN ||
                        code == android.view.KeyEvent.KEYCODE_CHANNEL_DOWN
                    val isMenuKey = code == android.view.KeyEvent.KEYCODE_MENU ||
                        code == android.view.KeyEvent.KEYCODE_GUIDE ||
                        code == android.view.KeyEvent.KEYCODE_INFO

                    if (event.type == KeyEventType.KeyDown) {
                        when {
                            isBackKey -> true
                            isMenuKey -> true
                            isSelectKey && (controlsLocked || !osdVisible || rootHasFocus) -> true
                            !controlsLocked && !osdVisible && (isSideKey || isChannelUpKey || isChannelDownKey) -> true
                            else -> false
                        }
                    } else if (event.type == KeyEventType.KeyUp) {
                        when {
                            isBackKey -> {
                                if (osdVisible) {
                                    osdVisible = false
                                } else {
                                    onExit()
                                }
                                true
                            }
                            isSelectKey -> {
                                when {
                                    controlsLocked -> {
                                        controlsLocked = false
                                        osdVisible = true
                                        true
                                    }
                                    // If user is focused on the video surface (or OSD is hidden), OK opens Quick-Zap directly on Live TV!
                                    isLiveTv && (!osdVisible || rootHasFocus) -> {
                                        showQuickZap = true
                                        osdVisible = false
                                        true
                                    }
                                    !osdVisible -> {
                                        osdVisible = true
                                        true
                                    }
                                    rootHasFocus -> {
                                        osdVisible = false
                                        true
                                    }
                                    else -> {
                                        // Let focused OSD button handle OK
                                        false
                                    }
                                }
                            }
                            isMenuKey -> {
                                if (isLiveTv) {
                                    showQuickZap = !showQuickZap
                                    osdVisible = false
                                } else {
                                    osdVisible = !osdVisible
                                }
                                true
                            }
                            isChannelUpKey -> {
                                if (!controlsLocked && !osdVisible) {
                                    osdVisible = true
                                    onChannelUp()
                                    true
                                } else false
                            }
                            isChannelDownKey -> {
                                if (!controlsLocked && !osdVisible) {
                                    osdVisible = true
                                    onChannelDown()
                                    true
                                } else false
                            }
                            isSideKey -> {
                                if (!controlsLocked && !osdVisible) {
                                    if (isLiveTv) {
                                        showQuickZap = true
                                        osdVisible = false
                                    } else {
                                        osdVisible = true
                                    }
                                    true
                                } else false
                            }
                            code == android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ||
                                code == android.view.KeyEvent.KEYCODE_SPACE -> {
                                if (!controlsLocked) {
                                    osdVisible = true
                                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                }
                                true
                            }
                            else -> false
                        }
                    } else false
                }
            }
            .pointerInput(controlsLocked, showQuickZap) {
                detectTapGestures {
                    if (controlsLocked) {
                        osdVisible = !osdVisible
                    } else if (showQuickZap) {
                        showQuickZap = false
                    } else {
                        osdVisible = !osdVisible
                    }
                }
            }
    ) {
        AndroidView(
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.view_media3_player, null, false) as PlayerView).apply {
                    player = exoPlayer
                    useController = false
                    keepScreenOn = true
                    isFocusable = false
                    isFocusableInTouchMode = false
                    descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    resizeMode = aspectMode.resizeMode
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) view.player = exoPlayer
                if (view.resizeMode != aspectMode.resizeMode) {
                    view.resizeMode = aspectMode.resizeMode
                }
                view.isFocusable = false
                view.isFocusableInTouchMode = false
                view.keepScreenOn = true
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isBuffering && playbackError == null && !isInPipMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xBB0D101B))
                    .padding(horizontal = 22.dp, vertical = 14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        color = DiamondProColors.GoldPrimary,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Chargement rapide...",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (playbackError != null && !isInPipMode) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xE80D101B))
                    .border(1.dp, Color(0x66FCA5A5), RoundedCornerShape(16.dp))
                    .padding(horizontal = 26.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = playbackError.orEmpty(),
                    color = Color(0xFFFCA5A5),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            playbackError = null
                            retryCounter += 1
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary)
                    ) {
                        Text("Réessayer", color = Color(0xFF14110B), fontWeight = FontWeight.Bold)
                    }
                    val altUrl = swapLiveExtension(activeUrl)
                    if (altUrl != null) {
                        Button(
                            onClick = {
                                playbackError = null
                                activeUrl = altUrl
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F2433))
                        ) {
                            Text(if (altUrl.endsWith(".m3u8")) "HLS (.m3u8)" else "TS (.ts)", color = Color.White)
                        }
                    }
                    Button(
                        onClick = { launchExternalPlayer() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F2433))
                    ) {
                        Text("VLC / MX", color = Color.White)
                    }
                }
            }
        }

        // TRANSPARENT QUICK-ZAP OVERLAY (OK / Enter during Live Fullscreen)
        if (showQuickZap && !isInPipMode && !controlsLocked) {
            val focusCatIndex by remember(drawerCategories, activeZapCategoryId) {
                derivedStateOf {
                    val visible = catListState.layoutInfo.visibleItemsInfo
                    val activeIdx = drawerCategories.indexOfFirst { it.id == activeZapCategoryId }
                    when {
                        activeIdx >= 0 && (visible.isEmpty() || visible.any { it.index == activeIdx }) -> activeIdx
                        visible.isNotEmpty() -> visible.first().index
                        else -> 0
                    }
                }
            }
            val focusChanIndex by remember(filteredZapChannels, streamUrl) {
                derivedStateOf {
                    val visible = chanListState.layoutInfo.visibleItemsInfo
                    val activeIdx = filteredZapChannels.indexOfFirst { it.streamUrl == streamUrl }
                    when {
                        activeIdx >= 0 && (visible.isEmpty() || visible.any { it.index == activeIdx }) -> activeIdx
                        visible.isNotEmpty() -> visible.first().index
                        else -> 0
                    }
                }
            }

            Row(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(0.68f)
                        .background(Color(0xEB0A0D16))
                        .border(1.dp, DiamondProColors.GoldBorder.copy(alpha = 0.45f))
                        .pointerInput(Unit) { detectTapGestures { /* absorb taps inside drawer */ } }
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Quick Categories Column (Left)
                    Column(modifier = Modifier.weight(0.40f).fillMaxHeight()) {
                        Text(
                            "CATÉGORIES",
                            color = DiamondProColors.GoldPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        LazyColumn(
                            state = catListState,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(drawerCategories, key = { _, cat -> cat.id }) { idx, cat ->
                                val selected = cat.id == activeZapCategoryId
                                val isFocusEntry = idx == focusCatIndex
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(if (isFocusEntry) Modifier.focusRequester(quickZapCategoryFocusRequester) else Modifier)
                                        .focusProperties {
                                            if (filteredZapChannels.isNotEmpty()) {
                                                right = quickZapChannelFocusRequester
                                            }
                                        }
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) DiamondProColors.GoldTint else Color(0x66161B29))
                                        .border(
                                            1.5.dp,
                                            if (selected) DiamondProColors.GoldPrimary else Color.Transparent,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .tvFocusableClickable(
                                            shape = RoundedCornerShape(8.dp),
                                            focusedScale = 1.02f
                                        ) {
                                            if (onZapCategoryChange != null) {
                                                onZapCategoryChange(cat.id)
                                            } else {
                                                localZapCategoryId = cat.id
                                            }
                                            coroutineScope.launch {
                                                runCatching { chanListState.scrollToItem(0) }
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 9.dp)
                                ) {
                                    Text(
                                        text = cat.name,
                                        color = if (selected) DiamondProColors.GoldPrimary else Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Quick Channels + Search Column (Right)
                    Column(
                        modifier = Modifier.weight(0.60f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "ZAPPING RAPIDE (${filteredZapChannels.size})",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .focusProperties {
                                        if (drawerCategories.isNotEmpty()) {
                                            left = quickZapCategoryFocusRequester
                                        }
                                    }
                                    .tvFocusableClickable(
                                        shape = RoundedCornerShape(6.dp),
                                        focusedScale = 1.02f
                                    ) { showQuickZap = false }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    "Fermer ✕",
                                    color = DiamondProColors.TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        DiamondSearchBar(
                            query = activeZapSearch,
                            onQueryChange = { q ->
                                if (onZapSearchChange != null) {
                                    onZapSearchChange(q)
                                } else {
                                    localZapSearch = q
                                }
                            },
                            placeholder = "Rechercher une chaîne...",
                            modifier = Modifier.fillMaxWidth(),
                            height = 40.dp
                        )
                        if (filteredZapChannels.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Aucune chaîne dans cette catégorie.\nUtilisez ◀ pour changer de catégorie.",
                                    color = DiamondProColors.TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        } else {
                            LazyColumn(
                                state = chanListState,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                itemsIndexed(filteredZapChannels, key = { _, ch -> ch.id }) { idx, ch ->
                                    val active = ch.streamUrl == streamUrl
                                    val isFocusEntry = idx == focusChanIndex
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(if (isFocusEntry) Modifier.focusRequester(quickZapChannelFocusRequester) else Modifier)
                                            .focusProperties {
                                                if (drawerCategories.isNotEmpty()) {
                                                    left = quickZapCategoryFocusRequester
                                                }
                                            }
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (active) DiamondProColors.GoldTint else Color(0x66161B29))
                                            .border(
                                                1.5.dp,
                                                if (active) DiamondProColors.GoldPrimary else Color.Transparent,
                                                RoundedCornerShape(8.dp)
                                            )
                                            .tvFocusableClickable(
                                                shape = RoundedCornerShape(8.dp),
                                                focusedScale = 1.02f
                                            ) {
                                                onSelectChannelFromDrawer(ch)
                                                showQuickZap = false
                                            }
                                            .padding(horizontal = 10.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = ch.name,
                                            color = if (active) DiamondProColors.GoldPrimary else Color.White,
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f).padding(end = 6.dp)
                                        )
                                        if (active) {
                                            Icon(
                                                Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                tint = DiamondProColors.GoldPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Tapping the dimmed video area on the right closes the Quick-Zap drawer
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(Color(0x44000000))
                        .pointerInput(Unit) {
                            detectTapGestures { showQuickZap = false }
                        }
                )
            }
        }

        // SCREEN LOCK UNLOCK CHIP
        if (controlsLocked && osdVisible && !isInPipMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 24.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xDD0A0D16))
                    .border(1.dp, DiamondProColors.GoldPrimary, RoundedCornerShape(12.dp))
                    .clickable { controlsLocked = false }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.LockOpen, contentDescription = "Déverrouiller", tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(18.dp))
                    Text("Déverrouiller l'écran", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // MAIN TRANSPARENT OSD OVERLAY (Hidden automatically in PiP mode or when locked)
        AnimatedVisibility(
            visible = osdVisible && !showQuickZap && !isInPipMode && !controlsLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.78f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.90f)
                            )
                        )
                    )
                    .padding(horizontal = 24.dp, vertical = 18.dp)
            ) {
                // Top Info + EPG Bar
                Row(
                    modifier = Modifier.align(Alignment.TopStart).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val epgTitle = epgNowNext?.currentTitle?.takeIf { it.isNotBlank() } ?: epgSubtitle
                        val timeRange = epgNowNext?.currentTimeRange.orEmpty()
                        Text(
                            text = listOfNotNull(
                                epgTitle.takeIf { it.isNotBlank() },
                                timeRange.takeIf { it.isNotBlank() },
                                if (softwareMode) "SW" else "HW",
                                aspectMode.label
                            ).joinToString(" · "),
                            color = DiamondProColors.GoldPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (epgNowNext != null && epgNowNext.progressFraction > 0f) {
                            LinearProgressIndicator(
                                progress = { epgNowNext.progressFraction },
                                color = DiamondProColors.GoldPrimary,
                                trackColor = Color.White.copy(alpha = 0.2f),
                                modifier = Modifier.fillMaxWidth(0.55f).height(4.dp).clip(RoundedCornerShape(99.dp))
                            )
                            if (epgNowNext.nextTitle.isNotBlank()) {
                                Text(
                                    text = "À suivre (${epgNowNext.nextStartTime}) : ${epgNowNext.nextTitle}",
                                    color = DiamondProColors.TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isLiveTv) {
                            OsdChipButton(
                                icon = Icons.Rounded.List,
                                label = "Chaînes (OK)",
                                onClick = {
                                    showQuickZap = true
                                    osdVisible = false
                                }
                            )
                        }
                        OsdChipButton(
                            icon = Icons.Rounded.Lock,
                            label = "Verrou",
                            onClick = { controlsLocked = true }
                        )
                        OsdChipButton(
                            icon = Icons.Rounded.PictureInPictureAlt,
                            label = "PiP",
                            onClick = onRequestPip
                        )
                    }
                }

                // Bottom Controls + VOD Seekbar
                Column(
                    modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!isLiveTv && totalDurMs > 0L) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(formatDurationMs(currentPosMs), color = Color.White, fontSize = 11.sp)
                            Slider(
                                value = currentPosMs.toFloat().coerceIn(0f, totalDurMs.toFloat()),
                                valueRange = 0f..totalDurMs.toFloat().coerceAtLeast(1f),
                                onValueChange = { pos ->
                                    currentPosMs = pos.toLong()
                                    exoPlayer.seekTo(currentPosMs)
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = DiamondProColors.GoldPrimary,
                                    activeTrackColor = DiamondProColors.GoldPrimary
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Text(formatDurationMs(totalDurMs), color = DiamondProColors.TextSecondary, fontSize = 11.sp)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                            colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary)
                        ) {
                            Icon(
                                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color(0xFF14110B),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (isPlaying) "Pause" else "Lecture", color = Color(0xFF14110B), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        if (!isLiveTv) {
                            OsdChipButton(
                                icon = Icons.Rounded.Replay10,
                                label = "-10s",
                                onClick = { exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)) }
                            )
                            OsdChipButton(
                                icon = Icons.Rounded.Forward10,
                                label = "+10s",
                                onClick = { exoPlayer.seekTo(exoPlayer.currentPosition + 10_000L) }
                            )
                        }

                        OsdChipButton(
                            icon = Icons.Rounded.Subtitles,
                            label = "Audio / Sous-titres",
                            onClick = { showTrackDialog = true }
                        )

                        OsdChipButton(
                            icon = Icons.Rounded.AspectRatio,
                            label = aspectMode.label,
                            onClick = {
                                val entries = AspectMode.entries
                                aspectMode = entries[(entries.indexOf(aspectMode) + 1) % entries.size]
                            }
                        )

                        OsdChipButton(
                            icon = Icons.Rounded.OpenInNew,
                            label = "VLC / MX",
                            onClick = { launchExternalPlayer() }
                        )

                        val altUrl = swapLiveExtension(activeUrl)
                        if (altUrl != null) {
                            OsdChipButton(
                                icon = Icons.Rounded.SwapHoriz,
                                label = if (altUrl.endsWith(".m3u8")) "HLS" else "TS",
                                onClick = { activeUrl = altUrl }
                            )
                        }

                        OsdChipButton(
                            icon = Icons.Rounded.Memory,
                            label = if (softwareMode) "HW" else "SW",
                            onClick = { softwareMode = !softwareMode }
                        )

                        Button(
                            onClick = onExit,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F2433))
                        ) {
                            Text("Retour", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // AUDIO TRACKS + SUBTITLES + EXTERNAL .SRT SELECTOR DIALOG
        if (showTrackDialog) {
            AudioSubtitleTrackDialog(
                exoPlayer = exoPlayer,
                trackSelector = trackSelector,
                onPickExternalSrt = {
                    subtitlePicker.launch(arrayOf("application/x-subrip", "text/plain", "*/*"))
                },
                onDismiss = { showTrackDialog = false }
            )
        }
    }
}

@Composable
private fun OsdChipButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xCC161B29))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
            .tvFocusableClickable(shape = RoundedCornerShape(10.dp), onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun AudioSubtitleTrackDialog(
    exoPlayer: ExoPlayer,
    trackSelector: DefaultTrackSelector,
    onPickExternalSrt: () -> Unit,
    onDismiss: () -> Unit
) {
    val tracks = exoPlayer.currentTracks
    val audioTracks = remember(tracks) {
        val list = ArrayList<TrackOption>()
        tracks.groups.forEachIndexed { gIdx, group ->
            if (group.type == C.TRACK_TYPE_AUDIO) {
                for (tIdx in 0 until group.length) {
                    val fmt = group.getTrackFormat(tIdx)
                    val lang = fmt.language?.uppercase() ?: "UND"
                    val label = fmt.label?.takeIf { it.isNotBlank() } ?: "Audio $lang (${fmt.channelCount}ch)"
                    list.add(TrackOption(label, gIdx, tIdx, group.isTrackSelected(tIdx), group))
                }
            }
        }
        list
    }

    val subtitleTracks = remember(tracks) {
        val list = ArrayList<TrackOption>()
        tracks.groups.forEachIndexed { gIdx, group ->
            if (group.type == C.TRACK_TYPE_TEXT) {
                for (tIdx in 0 until group.length) {
                    val fmt = group.getTrackFormat(tIdx)
                    val lang = fmt.language?.uppercase() ?: "UND"
                    val label = fmt.label?.takeIf { it.isNotBlank() } ?: "Sous-titres $lang"
                    list.add(TrackOption(label, gIdx, tIdx, group.isTrackSelected(tIdx), group))
                }
            }
        }
        list
    }

    Dialog(onDismissRequest = onDismiss) {
        ImmersiveDialogBars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(DiamondProColors.SurfaceCard)
                .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(18.dp))
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Audio & Sous-titres", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("Fermer ✕", color = DiamondProColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.clickable(onClick = onDismiss))
            }

            Text("PISTES AUDIO", color = DiamondProColors.GoldPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            if (audioTracks.isEmpty()) {
                Text("Piste audio par défaut active", color = DiamondProColors.TextSecondary, fontSize = 12.sp)
            } else {
                audioTracks.forEach { opt ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (opt.isSelected) DiamondProColors.GoldTint else DiamondProColors.BgMidnight)
                            .border(1.dp, if (opt.isSelected) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
                            .clickable {
                                trackSelector.setParameters(
                                    trackSelector.buildUponParameters()
                                        .setOverrideForType(TrackSelectionOverride(opt.trackGroup.mediaTrackGroup, opt.trackIndex))
                                )
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(opt.label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        if (opt.isSelected) Icon(Icons.Rounded.Check, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(16.dp))
                    }
                }
            }

            HorizontalDivider(color = DiamondProColors.BorderSubtle)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("SOUS-TITRES", color = DiamondProColors.GoldPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(
                    "+ Importer .srt",
                    color = Color(0xFF38BDF8),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable {
                        onDismiss()
                        onPickExternalSrt()
                    }
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(DiamondProColors.BgMidnight)
                    .clickable {
                        trackSelector.setParameters(
                            trackSelector.buildUponParameters().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        )
                        onDismiss()
                    }
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Text("Désactiver les sous-titres", color = DiamondProColors.TextSecondary, fontSize = 12.sp)
            }

            subtitleTracks.forEach { opt ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (opt.isSelected) DiamondProColors.GoldTint else DiamondProColors.BgMidnight)
                        .border(1.dp, if (opt.isSelected) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
                        .clickable {
                            trackSelector.setParameters(
                                trackSelector.buildUponParameters()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                    .setOverrideForType(TrackSelectionOverride(opt.trackGroup.mediaTrackGroup, opt.trackIndex))
                            )
                            onDismiss()
                        }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(opt.label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    if (opt.isSelected) Icon(Icons.Rounded.Check, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
}
