package com.diamondplus.player.ui.player

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.diamondplus.player.R
import com.diamondplus.player.data.local.CategoryEntity
import com.diamondplus.player.data.local.ChannelEntity
import com.diamondplus.player.data.local.formatRecordingDuration
import com.diamondplus.player.data.remote.EpgNowNext
import com.diamondplus.player.ui.theme.AppTranslations
import com.diamondplus.player.ui.theme.DiamondProColors
import com.diamondplus.player.ui.theme.DiamondSearchBar
import com.diamondplus.player.ui.theme.ImmersiveDialogBars
import com.diamondplus.player.ui.theme.LocalAppLanguage
import com.diamondplus.player.ui.theme.LocalAppearancePrefs
import com.diamondplus.player.ui.theme.applyImmersiveStickyBars
import com.diamondplus.player.ui.theme.tr
import com.diamondplus.player.ui.theme.trLang
import com.diamondplus.player.ui.theme.tvFocusableClickable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun swapLiveExtension(url: String): String? {
    val clean = url.trim()
    return when {
        clean.endsWith(".ts", ignoreCase = true) -> clean.dropLast(3) + ".m3u8"
        clean.endsWith(".m3u8", ignoreCase = true) -> clean.dropLast(5) + ".ts"
        else -> null
    }
}

private enum class AspectMode(val label: String, val resizeMode: Int, val scalingMode: Int) {
    FILL("Full Screen", AspectRatioFrameLayout.RESIZE_MODE_FILL, C.VIDEO_SCALING_MODE_SCALE_TO_FIT),
    ZOOM("Zoom 16:9", AspectRatioFrameLayout.RESIZE_MODE_ZOOM, C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING),
    FIT("Fit", AspectRatioFrameLayout.RESIZE_MODE_FIT, C.VIDEO_SCALING_MODE_SCALE_TO_FIT)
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
        if (useSoftwareDecoder) {
            setMediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
                val all = MediaCodecSelector.DEFAULT.getDecoderInfos(
                    mimeType,
                    requiresSecureDecoder,
                    requiresTunnelingDecoder
                )
                if (mimeType.startsWith("video/", ignoreCase = true)) {
                    val sw = all.filter { info ->
                        info.softwareOnly ||
                            info.name.startsWith("c2.android.", ignoreCase = true) ||
                            info.name.startsWith("OMX.google.", ignoreCase = true)
                    }
                    if (sw.isNotEmpty()) sw + all.filterNot { it in sw } else all
                } else {
                    all
                }
            }
        }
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

    val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)

    val extractorsFactory = DefaultExtractorsFactory()
        .setConstantBitrateSeekingEnabled(true)

    val audioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()

    return ExoPlayer.Builder(context, renderersFactory)
        .setTrackSelector(trackSelector)
        .setLoadControl(loadControl)
        .setAudioAttributes(audioAttributes, true)
        .setHandleAudioBecomingNoisy(true)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory))
        .build()
}

/**
 * Live Inline Mini-Player embedded in Column 3 of Live TV (single click starts live playback immediately,
 * double click opens Fullscreen). PlayerView focus is strictly blocked so TV D-Pad stays in Compose.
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
    val curLang = LocalAppLanguage.current
    var activeUrl by remember(streamUrl) { mutableStateOf(streamUrl.trim()) }
    var autoSwapped by remember(streamUrl) { mutableStateOf(false) }
    var buffering by remember(streamUrl) { mutableStateOf(true) }
    var errorMsg by remember(streamUrl) { mutableStateOf<String?>(null) }

    val trackSelector = remember {
        runCatching { DefaultTrackSelector(context) }.getOrNull()
    }
    val miniPlayer: ExoPlayer? = remember(useSoftwareDecoder, trackSelector) {
        if (trackSelector == null) return@remember null
        runCatching {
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
        }.getOrNull()
    }

    LaunchedEffect(activeUrl, miniPlayer) {
        val player = miniPlayer
        val cleanUrl = activeUrl.trim()
        if (player == null) {
            buffering = false
            errorMsg = trLang(curLang, "Video player unavailable", "Lecteur vidéo indisponible")
            return@LaunchedEffect
        }
        if (cleanUrl.isBlank()) {
            buffering = false
            errorMsg = trLang(curLang, "Empty video stream", "Flux vidéo vide")
            runCatching { player.stop() }
            return@LaunchedEffect
        }
        errorMsg = null
        buffering = true
        runCatching {
            val builder = MediaItem.Builder().setUri(cleanUrl)
            if (cleanUrl.contains(".m3u8", ignoreCase = true)) {
                builder.setMimeType(MimeTypes.APPLICATION_M3U8)
            }
            player.setMediaItem(builder.build())
            player.prepare()
            player.playWhenReady = true
        }.onFailure { err ->
            buffering = false
            errorMsg = err.message?.takeIf { it.isNotBlank() } ?: trLang(curLang, "Stream playback error", "Erreur de chargement du flux")
        }
    }

    DisposableEffect(miniPlayer) {
        val player = miniPlayer ?: return@DisposableEffect onDispose {}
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
                    errorMsg = "${trLang(curLang, "Stream playback error", "Erreur flux")} (${error.errorCodeName})"
                }
            }
        }
        runCatching { player.addListener(listener) }
        onDispose {
            runCatching { player.removeListener(listener) }
            runCatching { player.release() }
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
                runCatching {
                    val inflated = LayoutInflater.from(ctx).inflate(R.layout.view_media3_inline_player, null, false) as PlayerView
                    inflated.apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        player = miniPlayer
                        useController = false
                        isFocusable = false
                        isFocusableInTouchMode = false
                        descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                        keepScreenOn = true
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                    }
                }.getOrElse {
                    PlayerView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        player = miniPlayer
                        useController = false
                        isFocusable = false
                        isFocusableInTouchMode = false
                        descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                        keepScreenOn = true
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                    }
                }
            },
            update = { view ->
                runCatching {
                    if (view.player !== miniPlayer) view.player = miniPlayer
                    if (view.resizeMode != AspectRatioFrameLayout.RESIZE_MODE_FILL) {
                        view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                        view.requestLayout()
                    }
                    view.useController = false
                    view.isFocusable = false
                    view.isFocusableInTouchMode = false
                    view.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    view.keepScreenOn = true
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (buffering && errorMsg == null) {
            CircularProgressIndicator(
                color = DiamondProColors.NeonCyan,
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
                    .background(Color(0xCC070B14), RoundedCornerShape(8.dp))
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
                text = tr("Fullscreen ⛶", "Plein écran ⛶"),
                color = DiamondProColors.NeonCyan,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Full-Featured Commercial Media3 Fullscreen Player optimized for Android TV & Amazon Fire TV remotes:
 * - PlayerView completely blocks native View focus (`FOCUS_BLOCK_DESCENDANTS`, non-focusable)
 * - Root key handler never swallows D-Pad events while controls are visible; processes KeyDown only
 * - Hidden controls: DPAD_CENTER / UP / DOWN opens OSD and auto-focuses Pause; DPAD_LEFT / RIGHT seeks -10s / +10s
 * - Hardware remote keys: MEDIA_PLAY_PAUSE, MEDIA_REWIND, MEDIA_FAST_FORWARD work anytime
 * - BackHandler hides controls first, then exits player when controls are already hidden
 * - Focus-safe custom TV Seekbar (DPAD_LEFT/RIGHT seeks -10s/+10s, DOWN -> Pause, UP -> Verrou/PiP)
 * - Verrou (Lock) locks D-pad exclusively to the Unlock button
 * - Auto-saves watch progress (positionMs & durationMs) every 10s, on Pause, on ON_STOP, on ENDED, and onDispose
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
    onProgressUpdate: (positionMs: Long, durationMs: Long) -> Unit = { _, _ -> },
    onRequestPip: () -> Unit = {},
    nextEpisodeTitle: String? = null,
    onPlayNextEpisode: (() -> Unit)? = null,
    isRecordingCurrentChannel: Boolean = false,
    recordingStartedAtMs: Long = 0L,
    onToggleRecordCurrentChannel: (() -> Unit)? = null,
    onChannelUp: () -> Unit,
    onChannelDown: () -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    SideEffect {
        applyImmersiveStickyBars((context as? Activity)?.window)
    }
    val curLang = LocalAppLanguage.current
    val preferredIsoLang = AppTranslations.resolveLang(curLang).code
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    var recClockMs by remember(isRecordingCurrentChannel, recordingStartedAtMs) {
        mutableLongStateOf(System.currentTimeMillis())
    }
    LaunchedEffect(isRecordingCurrentChannel, recordingStartedAtMs) {
        while (isRecordingCurrentChannel) {
            recClockMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    val recElapsedText = if (isRecordingCurrentChannel && recordingStartedAtMs > 0L) {
        formatRecordingDuration((recClockMs - recordingStartedAtMs).coerceAtLeast(0L))
    } else ""

    var controlsVisible by remember { mutableStateOf(true) }
    var lastInteractionTick by remember { mutableIntStateOf(0) }
    var seekFeedbackText by remember { mutableStateOf<String?>(null) }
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
    var aspectMode by remember { mutableStateOf(AspectMode.FILL) }
    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }
    var autoTriedSwap by remember(streamUrl) { mutableStateOf(false) }
    var autoTriedSw by remember(streamUrl) { mutableStateOf(false) }
    var retryCounter by remember(streamUrl) { mutableIntStateOf(0) }
    var playbackError by remember(streamUrl) { mutableStateOf<String?>(null) }
    var currentPosMs by remember(streamUrl) { mutableLongStateOf(initialPositionMs.coerceAtLeast(0L)) }
    var totalDurMs by remember(streamUrl) { mutableLongStateOf(0L) }
    var nextEpisodeCountdownSec by remember(streamUrl) { mutableStateOf<Int?>(null) }
    var episodeAutoNextTriggered by remember(streamUrl) { mutableStateOf(false) }

    val latestProgressCallback by rememberUpdatedState(onProgressUpdate)
    val latestIsLiveTv by rememberUpdatedState(isLiveTv)
    val latestOnPlayNextEpisode by rememberUpdatedState(onPlayNextEpisode)

    // External .srt subtitle picker
    val subtitlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            externalSubtitleUri = uri
            Toast.makeText(
                context,
                trLang(curLang, "External subtitles (.srt) loaded", "Sous-titres externes (.srt) chargés"),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val trackSelector = remember(preferredIsoLang) {
        DefaultTrackSelector(context).apply {
            setParameters(
                buildUponParameters()
                    .setPreferredAudioLanguage(preferredIsoLang)
                    .setPreferredTextLanguage(preferredIsoLang)
            )
        }
    }

    val exoPlayer: ExoPlayer? = remember(softwareMode) {
        runCatching {
            buildFastDiamondExoPlayer(context, okHttpClient, trackSelector, softwareMode)
        }.getOrNull()
    }

    fun saveProgressNow(forceCompleted: Boolean = false) {
        if (latestIsLiveTv) return
        val player = exoPlayer ?: return
        runCatching {
            val dur = player.duration.takeIf { it > 0L } ?: totalDurMs
            val rawPos = player.currentPosition.coerceAtLeast(0L)
            val pos = if (forceCompleted && dur > 0L) dur else rawPos
            if (pos > 0L || dur > 0L) {
                latestProgressCallback(pos, dur)
            }
        }
    }

    fun showSeekBadge(label: String) {
        seekFeedbackText = label
    }

    LaunchedEffect(seekFeedbackText) {
        if (seekFeedbackText != null) {
            delay(1_100)
            seekFeedbackText = null
        }
    }

    fun seekBy(deltaMs: Long) {
        val player = exoPlayer ?: return
        runCatching {
            val dur = player.duration.takeIf { it > 0L } ?: totalDurMs
            val current = player.currentPosition.coerceAtLeast(0L)
            val target = if (dur > 0L) {
                (current + deltaMs).coerceIn(0L, dur)
            } else {
                (current + deltaMs).coerceAtLeast(0L)
            }
            player.seekTo(target)
            currentPosMs = target
            lastInteractionTick += 1
            showSeekBadge(if (deltaMs < 0L) "-10s · ${formatDurationMs(target)}" else "+10s · ${formatDurationMs(target)}")
        }
    }

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        runCatching {
            if (player.isPlaying) {
                player.pause()
                saveProgressNow()
            } else {
                player.play()
            }
            lastInteractionTick += 1
        }
    }

    // Focus requesters for clean TV & Fire TV D-pad routing
    val rootFocusRequester = remember { FocusRequester() }
    val pauseFocusRequester = remember { FocusRequester() }
    val seekbarFocusRequester = remember { FocusRequester() }
    val lockFocusRequester = remember { FocusRequester() }
    val unlockFocusRequester = remember { FocusRequester() }
    val nextEpisodeFocusRequester = remember { FocusRequester() }
    val quickZapCategoryFocusRequester = remember { FocusRequester() }
    val quickZapChannelFocusRequester = remember { FocusRequester() }
    val catListState = rememberLazyListState()
    val chanListState = rememberLazyListState()

    // Auto-play countdown when a Series episode ends
    LaunchedEffect(nextEpisodeCountdownSec, streamUrl) {
        val sec = nextEpisodeCountdownSec ?: return@LaunchedEffect
        if (sec <= 0) {
            nextEpisodeCountdownSec = null
            latestOnPlayNextEpisode?.invoke()
        } else {
            if (sec == 3) {
                delay(60L)
                runCatching { nextEpisodeFocusRequester.requestFocus() }
                delay(940L)
            } else {
                delay(1_000L)
            }
            if (nextEpisodeCountdownSec == sec) {
                nextEpisodeCountdownSec = sec - 1
            }
        }
    }

    // BackHandler: cancel auto-next -> close dialogs/drawers -> hide controls -> exit player (saving progress)
    BackHandler {
        when {
            nextEpisodeCountdownSec != null -> {
                nextEpisodeCountdownSec = null
                controlsVisible = true
            }
            controlsLocked -> {
                controlsVisible = true
                runCatching { unlockFocusRequester.requestFocus() }
            }
            showTrackDialog -> showTrackDialog = false
            showQuickZap -> showQuickZap = false
            controlsVisible -> controlsVisible = false
            else -> {
                saveProgressNow()
                onExit()
            }
        }
    }

    // Load media item & seek to initialPositionMs (Resume or Start Over)
    LaunchedEffect(activeUrl, externalSubtitleUri, exoPlayer, retryCounter, initialPositionMs) {
        val player = exoPlayer
        val cleanUrl = activeUrl.trim()
        if (player == null) {
            isBuffering = false
            playbackError = trLang(curLang, "Video player unavailable", "Lecteur vidéo indisponible sur cet appareil")
            controlsVisible = true
            return@LaunchedEffect
        }
        if (cleanUrl.isBlank()) {
            isBuffering = false
            playbackError = trLang(curLang, "Empty video stream", "URL du flux vidéo vide ou invalide")
            controlsVisible = true
            return@LaunchedEffect
        }
        playbackError = null
        isBuffering = true
        runCatching {
            val mediaItemBuilder = MediaItem.Builder().setUri(cleanUrl)
            if (cleanUrl.contains(".m3u8", ignoreCase = true)) {
                mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
            }
            externalSubtitleUri?.let { subUri ->
                val subConfig = MediaItem.SubtitleConfiguration.Builder(subUri)
                    .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                    .setLanguage(preferredIsoLang)
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build()
                mediaItemBuilder.setSubtitleConfigurations(listOf(subConfig))
            }
            player.setMediaItem(mediaItemBuilder.build())
            if (!isLiveTv && initialPositionMs > 1_000L) {
                player.seekTo(initialPositionMs)
                currentPosMs = initialPositionMs
            } else {
                currentPosMs = 0L
            }
            player.prepare()
            player.playWhenReady = true
        }.onFailure { err ->
            isBuffering = false
            playbackError = err.message?.takeIf { it.isNotBlank() } ?: trLang(curLang, "Stream playback error", "Erreur de lecture du flux")
            controlsVisible = true
        }
    }

    // Smooth UI progress ticker (500ms) + Room save every 10 seconds while playing
    LaunchedEffect(exoPlayer, streamUrl, isLiveTv) {
        val player = exoPlayer ?: return@LaunchedEffect
        var elapsedSinceSaveMs = 0L
        while (true) {
            delay(500L)
            val pos = runCatching { player.currentPosition.coerceAtLeast(0L) }.getOrDefault(currentPosMs)
            val dur = runCatching { player.duration.coerceAtLeast(0L) }.getOrDefault(0L)
            currentPosMs = pos
            if (dur > 0L) totalDurMs = dur

            val currentlyPlaying = runCatching { player.isPlaying }.getOrDefault(false)
            if (!isLiveTv && currentlyPlaying) {
                elapsedSinceSaveMs += 500L
                if (elapsedSinceSaveMs >= 10_000L) {
                    elapsedSinceSaveMs = 0L
                    if (pos > 0L || dur > 0L) {
                        latestProgressCallback(pos, dur)
                    }
                }
            }
        }
    }

    // Save progress immediately when Activity stops (ON_STOP)
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                saveProgressNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // ExoPlayer state listener + save progress on Pause, STATE_ENDED, and onDispose
    DisposableEffect(exoPlayer) {
        val player = exoPlayer ?: return@DisposableEffect onDispose {}
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) {
                    isBuffering = false
                    playbackError = null
                } else {
                    saveProgressNow()
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                playerViewRef?.let { pv ->
                    pv.resizeMode = aspectMode.resizeMode
                    pv.requestLayout()
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    playbackError = null
                    val d = runCatching { player.duration }.getOrDefault(0L)
                    if (d > 0L) totalDurMs = d
                    playerViewRef?.let { pv ->
                        pv.resizeMode = aspectMode.resizeMode
                        pv.requestLayout()
                    }
                } else if (state == Player.STATE_ENDED) {
                    saveProgressNow(forceCompleted = true)
                    if (!latestIsLiveTv && latestOnPlayNextEpisode != null && !episodeAutoNextTriggered) {
                        episodeAutoNextTriggered = true
                        controlsVisible = false
                        nextEpisodeCountdownSec = 3
                    }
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
                com.diamondplus.player.ui.theme.PlaybackDiagnosticsLog.record(
                    "PlayerError: ${error.errorCodeName} (sw=$softwareMode, live=$isLiveTv)"
                )
                playbackError = "${trLang(curLang, "Stream playback error", "Flux indisponible")} (${error.errorCodeName})"
                controlsVisible = true
            }
        }
        runCatching { player.addListener(listener) }
        onDispose {
            saveProgressNow()
            runCatching { player.removeListener(listener) }
            runCatching { player.release() }
        }
    }

    // Auto-hide OSD controls after 5.5s of inactivity
    LaunchedEffect(controlsVisible, lastInteractionTick, playbackError, showQuickZap, showTrackDialog, controlsLocked, isPlaying) {
        if (controlsVisible && playbackError == null && !showQuickZap && !showTrackDialog && !controlsLocked && isPlaying) {
            delay(5_500L)
            controlsVisible = false
        }
    }

    // Automatic focus orchestration across states (controls visible -> Pause; hidden -> root; locked -> Unlock)
    LaunchedEffect(controlsVisible, controlsLocked, showQuickZap, showTrackDialog, isInPipMode) {
        if (isInPipMode || showTrackDialog) return@LaunchedEffect
        when {
            controlsLocked -> {
                delay(60L)
                runCatching { unlockFocusRequester.requestFocus() }
            }
            showQuickZap -> {
                // Handled by Quick-Zap LaunchedEffect below
            }
            controlsVisible -> {
                delay(60L)
                runCatching { pauseFocusRequester.requestFocus() }
            }
            else -> {
                delay(50L)
                runCatching { rootFocusRequester.requestFocus() }
            }
        }
    }

    fun launchExternalPlayer() {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(activeUrl), "video/*")
                putExtra("title", title)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(
                Intent.createChooser(intent, trLang(curLang, "Open with VLC / MX Player", "Ouvrir avec VLC / MX Player"))
            )
        }.onFailure {
            Toast.makeText(
                context,
                trLang(curLang, "No external player (VLC/MX) found.", "Aucun lecteur externe (VLC/MX) trouvé."),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val favCatLabel = tr("★ Favorites", "★ Favoris")
    val allCatLabel = tr("All Channels", "Toutes les chaînes")
    val drawerCategories = remember(liveCategories, favCatLabel, allCatLabel) {
        val base = liveCategories.filter { it.id != "RECENT" }.toMutableList()
        if (base.none { it.id == "FAV" }) {
            base.add(0, CategoryEntity(id = "FAV", name = favCatLabel, type = "live"))
        }
        if (base.none { it.id == "ALL" }) {
            base.add(0, CategoryEntity(id = "ALL", name = allCatLabel, type = "live"))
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
        }
    }

    val hasVodSeekbar = !isLiveTv && totalDurMs > 0L

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocusRequester)
            // Root is focusable ONLY when controls/overlays are hidden so it never steals focus from OSD buttons!
            .focusable(enabled = !controlsVisible && !showQuickZap && !showTrackDialog && !controlsLocked)
            .onPreviewKeyEvent { event ->
                // Strictly act on KeyDown only (never trigger actions on both KeyDown and KeyUp)
                if (event.type != KeyEventType.KeyDown) {
                    return@onPreviewKeyEvent false
                }
                val code = event.nativeKeyEvent.keyCode

                // 1. When Verrou (Lock) is active: block ALL D-pad navigation so focus stays locked on Unlock Verrou button
                if (controlsLocked) {
                    return@onPreviewKeyEvent when (code) {
                        KeyEvent.KEYCODE_DPAD_UP,
                        KeyEvent.KEYCODE_DPAD_DOWN,
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_DPAD_RIGHT,
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                        KeyEvent.KEYCODE_MEDIA_REWIND,
                        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                            controlsVisible = true
                            runCatching { unlockFocusRequester.requestFocus() }
                            true
                        }
                        else -> false
                    }
                }

                // 2. Hardware Fire TV & Android TV remote media buttons work ANYTIME
                when (code) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    KeyEvent.KEYCODE_SPACE -> {
                        togglePlayPause()
                        return@onPreviewKeyEvent true
                    }
                    KeyEvent.KEYCODE_MEDIA_REWIND -> {
                        seekBy(-10_000L)
                        return@onPreviewKeyEvent true
                    }
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        seekBy(10_000L)
                        return@onPreviewKeyEvent true
                    }
                    KeyEvent.KEYCODE_CHANNEL_UP -> {
                        if (isLiveTv && !showQuickZap && !showTrackDialog) {
                            onChannelUp()
                            return@onPreviewKeyEvent true
                        }
                    }
                    KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                        if (isLiveTv && !showQuickZap && !showTrackDialog) {
                            onChannelDown()
                            return@onPreviewKeyEvent true
                        }
                    }
                    KeyEvent.KEYCODE_MENU,
                    KeyEvent.KEYCODE_GUIDE,
                    KeyEvent.KEYCODE_INFO -> {
                        if (!showTrackDialog) {
                            if (isLiveTv) {
                                showQuickZap = !showQuickZap
                                controlsVisible = false
                            } else {
                                controlsVisible = !controlsVisible
                            }
                            return@onPreviewKeyEvent true
                        }
                    }
                    KeyEvent.KEYCODE_MEDIA_RECORD -> {
                        if (isLiveTv && onToggleRecordCurrentChannel != null) {
                            onToggleRecordCurrentChannel()
                            lastInteractionTick += 1
                            return@onPreviewKeyEvent true
                        }
                    }
                }

                // 3. When Quick-Zap drawer or Audio/Subtitle dialog is open, let Compose focus handle everything natively
                if (showTrackDialog || showQuickZap) {
                    return@onPreviewKeyEvent false
                }

                // 4. When controlsVisible == true: NEVER swallow DPAD_UP/DOWN/LEFT/RIGHT or DPAD_CENTER/ENTER!
                //    Reset the auto-hide timer and let Compose's native focus system handle all button navigation & clicks.
                if (controlsVisible) {
                    lastInteractionTick += 1
                    return@onPreviewKeyEvent false
                }

                // 5. When controlsVisible == false:
                //    - DPAD_CENTER / ENTER / DPAD_UP / DPAD_DOWN -> show controls and auto-focus Pause button
                //    - DPAD_LEFT / DPAD_RIGHT -> seek -10s / +10s directly
                when (code) {
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER,
                    KeyEvent.KEYCODE_DPAD_UP,
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        controlsVisible = true
                        lastInteractionTick += 1
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        seekBy(-10_000L)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        seekBy(10_000L)
                        true
                    }
                    else -> false
                }
            }
            // Touch-only tap gesture on background (never uses .clickable() so it cannot intercept D-pad focus!)
            .pointerInput(controlsLocked, showQuickZap) {
                detectTapGestures {
                    when {
                        controlsLocked -> {
                            controlsVisible = true
                            runCatching { unlockFocusRequester.requestFocus() }
                        }
                        showQuickZap -> showQuickZap = false
                        else -> {
                            controlsVisible = !controlsVisible
                            lastInteractionTick += 1
                        }
                    }
                }
            }
    ) {
        LaunchedEffect(aspectMode, exoPlayer) {
            runCatching { exoPlayer?.videoScalingMode = aspectMode.scalingMode }
            playerViewRef?.let { pv ->
                pv.resizeMode = aspectMode.resizeMode
                pv.requestLayout()
            }
        }

        // Video Surface: Completely non-focusable so ExoPlayer / PlayerView NEVER steals D-pad focus
        AndroidView(
            factory = { ctx ->
                val inflated = runCatching {
                    LayoutInflater.from(ctx).inflate(R.layout.view_media3_player, null, false) as PlayerView
                }.getOrElse {
                    PlayerView(ctx)
                }
                inflated.apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setBackgroundColor(android.graphics.Color.BLACK)
                    player = exoPlayer
                    useController = false
                    isFocusable = false
                    isFocusableInTouchMode = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    keepScreenOn = true
                    resizeMode = aspectMode.resizeMode
                    subtitleView?.setBottomPaddingFraction(if (controlsVisible) 0.22f else 0.08f)
                }.also { playerViewRef = it }
            },
            update = { view ->
                playerViewRef = view
                if (view.player !== exoPlayer) view.player = exoPlayer
                if (view.resizeMode != aspectMode.resizeMode) {
                    view.resizeMode = aspectMode.resizeMode
                    view.requestLayout()
                }
                view.subtitleView?.setBottomPaddingFraction(
                    if (controlsVisible && !isInPipMode) 0.22f else 0.08f
                )
                view.useController = false
                view.isFocusable = false
                view.isFocusableInTouchMode = false
                view.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                view.keepScreenOn = true
            },
            modifier = Modifier.fillMaxSize()
        )

        // Subtle Seek Feedback Badge (when seeking with DPAD_LEFT / RIGHT or REWIND / FAST_FORWARD)
        AnimatedVisibility(
            visible = seekFeedbackText != null && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 96.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xDD070B14))
                    .border(1.5.dp, DiamondProColors.NeonCyan, RoundedCornerShape(14.dp))
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text(
                    text = seekFeedbackText.orEmpty(),
                    color = DiamondProColors.NeonCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        // Subtle Live Recording Status Pill (visible even when OSD controls auto-hide)
        if (isLiveTv && isRecordingCurrentChannel && !controlsVisible && !showQuickZap && !isInPipMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 18.dp, end = 24.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xDD7F1D1D))
                    .border(1.dp, Color(0xFFEF4444), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (recElapsedText.isNotBlank()) "● REC $recElapsedText" else "● REC",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        // Buffering Indicator
        if (isBuffering && playbackError == null && !isInPipMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xCC070B14))
                    .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                    .padding(horizontal = 22.dp, vertical = 14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        color = DiamondProColors.NeonCyan,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = tr("Fast loading...", "Chargement rapide..."),
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Playback Error Overlay
        if (playbackError != null && !isInPipMode) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xEE070B14))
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
                    PlayerControlButton(
                        icon = Icons.Rounded.Refresh,
                        label = tr("Retry", "Réessayer"),
                        isPrimary = true,
                        onClick = {
                            playbackError = null
                            retryCounter += 1
                        }
                    )
                    val altUrl = swapLiveExtension(activeUrl)
                    if (altUrl != null) {
                        PlayerControlButton(
                            icon = Icons.Rounded.SwapHoriz,
                            label = if (altUrl.endsWith(".m3u8")) "HLS (.m3u8)" else "TS (.ts)",
                            onClick = {
                                playbackError = null
                                activeUrl = altUrl
                            }
                        )
                    }
                    PlayerControlButton(
                        icon = Icons.Rounded.OpenInNew,
                        label = "VLC / MX",
                        onClick = { launchExternalPlayer() }
                    )
                }
            }
        }

        // TRANSPARENT QUICK-ZAP OVERLAY (Live TV Categories & Channels)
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
            val activeChanOrdinal = remember(filteredZapChannels, streamUrl) {
                val idx = filteredZapChannels.indexOfFirst { it.streamUrl == streamUrl }
                if (idx >= 0) idx + 1 else 0
            }

            Row(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(0.70f)
                        .clip(RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp))
                        .background(Color(0xF2080B13))
                        .border(
                            1.dp,
                            DiamondProColors.BorderLight.copy(alpha = 0.6f),
                            RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp)
                        )
                        .pointerInput(Unit) { detectTapGestures { /* absorb taps inside drawer */ } }
                        .padding(horizontal = 18.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Quick Categories Column (Left)
                    Column(modifier = Modifier.weight(0.38f).fillMaxHeight()) {
                        Text(
                            tr("CATEGORIES", "CATÉGORIES"),
                            color = DiamondProColors.GoldPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.padding(bottom = 12.dp, start = 4.dp)
                        )
                        LazyColumn(
                            state = catListState,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(drawerCategories, key = { _, cat -> cat.id }) { idx, cat ->
                                val selected = cat.id == activeZapCategoryId
                                val isFocusEntry = idx == focusCatIndex
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(if (isFocusEntry) Modifier.focusRequester(quickZapCategoryFocusRequester) else Modifier)
                                        .focusProperties {
                                            if (filteredZapChannels.isNotEmpty()) {
                                                right = quickZapChannelFocusRequester
                                            }
                                        }
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) DiamondProColors.GoldPrimary.copy(alpha = 0.16f) else Color(0xCC111726))
                                        .border(
                                            1.dp,
                                            if (selected) DiamondProColors.GoldPrimary.copy(alpha = 0.65f) else Color.Transparent,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .tvFocusableClickable(
                                            shape = RoundedCornerShape(12.dp),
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
                                        .padding(horizontal = 10.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(3.5.dp)
                                            .height(18.dp)
                                            .clip(RoundedCornerShape(99.dp))
                                            .background(if (selected) DiamondProColors.GoldPrimary else Color.Transparent)
                                    )
                                    Text(
                                        text = cat.name,
                                        color = if (selected) Color.White else Color.White.copy(alpha = 0.82f),
                                        fontSize = 14.5.sp,
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(DiamondProColors.BorderSubtle.copy(alpha = 0.65f))
                    )

                    // Quick Channels + Search Column (Right)
                    Column(
                        modifier = Modifier.weight(0.62f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = drawerCategories.find { it.id == activeZapCategoryId }?.name
                                        ?: tr("Channels", "Chaînes"),
                                    color = Color.White,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (activeChanOrdinal > 0) "$activeChanOrdinal / ${filteredZapChannels.size}"
                                    else "${filteredZapChannels.size}",
                                    color = DiamondProColors.TextSecondary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xCC161E2E))
                                    .border(1.dp, DiamondProColors.BorderLight.copy(alpha = 0.5f), CircleShape)
                                    .focusProperties {
                                        if (drawerCategories.isNotEmpty()) {
                                            left = quickZapCategoryFocusRequester
                                        }
                                    }
                                    .tvFocusableClickable(
                                        shape = CircleShape,
                                        focusedScale = 1.06f
                                    ) { showQuickZap = false },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = tr("Close", "Fermer"),
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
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
                            placeholder = tr("Search channel...", "Rechercher une chaîne..."),
                            modifier = Modifier.fillMaxWidth(),
                            height = 44.dp
                        )
                        if (filteredZapChannels.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tr(
                                        "No channels in this category.\nUse ◀ to switch category.",
                                        "Aucune chaîne dans cette catégorie.\nUtilisez ◀ pour changer de catégorie."
                                    ),
                                    color = DiamondProColors.TextSecondary,
                                    fontSize = 14.sp
                                )
                            }
                        } else {
                            LazyColumn(
                                state = chanListState,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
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
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (active) DiamondProColors.GoldPrimary.copy(alpha = 0.16f) else Color(0xCC111726))
                                            .border(
                                                1.25.dp,
                                                if (active) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle.copy(alpha = 0.45f),
                                                RoundedCornerShape(12.dp)
                                            )
                                            .tvFocusableClickable(
                                                shape = RoundedCornerShape(12.dp),
                                                focusedScale = 1.02f
                                            ) {
                                                onSelectChannelFromDrawer(ch)
                                                showQuickZap = false
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "${idx + 1}",
                                            color = if (active) DiamondProColors.GoldPrimary else DiamondProColors.TextMuted,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.widthIn(min = 24.dp)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(width = 44.dp, height = 34.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFF0A0E17))
                                                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(8.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (ch.logoUrl.isNotBlank()) {
                                                AsyncImage(
                                                    model = ch.logoUrl,
                                                    contentDescription = ch.name,
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier.fillMaxSize().padding(3.dp)
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Rounded.LiveTv,
                                                    contentDescription = null,
                                                    tint = DiamondProColors.TextMuted,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = ch.name,
                                                color = if (active) DiamondProColors.GoldPrimary else Color.White,
                                                fontSize = 15.sp,
                                                lineHeight = 19.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (ch.currentProgramTitle.isNotBlank()) {
                                                Text(
                                                    text = ch.currentProgramTitle,
                                                    color = DiamondProColors.TextSecondary,
                                                    fontSize = 12.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (active) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.GraphicEq,
                                                    contentDescription = null,
                                                    tint = DiamondProColors.GoldPrimary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(Color(0xFFDC2626))
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text("LIVE", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                                }
                                            }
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
                        .background(Color(0x55000000))
                        .pointerInput(Unit) {
                            detectTapGestures { showQuickZap = false }
                        }
                )
            }
        }

        // SCREEN LOCK UNLOCK BUTTON (Only focusable control when Verrou is active)
        if (controlsLocked && !isInPipMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 20.dp, end = 24.dp)
            ) {
                PlayerControlButton(
                    icon = Icons.Rounded.LockOpen,
                    label = tr("Unlock", "Déverrouiller"),
                    isPrimary = true,
                    modifier = Modifier.focusRequester(unlockFocusRequester),
                    onClick = {
                        controlsLocked = false
                        controlsVisible = true
                        lastInteractionTick += 1
                    }
                )
            }
        }

        // Live OSD clock respecting user 12h / 24h preference
        val appearancePrefs = LocalAppearancePrefs.current
        var osdClockText by remember { mutableStateOf("") }
        LaunchedEffect(appearancePrefs.timeFormat, controlsVisible) {
            val pattern = if (appearancePrefs.timeFormat.equals("12h", ignoreCase = true)) "hh:mm a" else "HH:mm"
            val fmt = SimpleDateFormat(pattern, Locale.getDefault())
            while (controlsVisible) {
                osdClockText = fmt.format(Date())
                delay(15_000L)
            }
        }

        // MAIN TRANSPARENT OSD OVERLAY (Hidden automatically in PiP mode or when locked)
        AnimatedVisibility(
            visible = controlsVisible && !showQuickZap && !isInPipMode && !controlsLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color(0xD905070D),
                                0.28f to Color.Transparent,
                                0.62f to Color.Transparent,
                                1.0f to Color(0xEC05070D)
                            )
                        )
                    )
                    .padding(horizontal = 28.dp, vertical = 22.dp)
            ) {
                val topRowDownTarget = if (hasVodSeekbar) seekbarFocusRequester else pauseFocusRequester

                // TOP OSD BAR: Back circle + Title + LIVE/HW badge on left, Clock + Quick actions on right
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color(0xCC111726))
                                .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                .focusProperties { down = topRowDownTarget }
                                .tvFocusableClickable(CircleShape, focusedScale = 1.08f) {
                                    saveProgressNow()
                                    onExit()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowBack,
                                contentDescription = tr("Back", "Retour"),
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )

                        if (isLiveTv) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFFDC2626))
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                )
                                Text("LIVE", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xBB161E2E))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "${if (softwareMode) "SW" else "HW"} · ${aspectMode.label}",
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (osdClockText.isNotEmpty()) {
                            Text(
                                text = osdClockText,
                                color = Color.White.copy(alpha = 0.92f),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(end = 4.dp)
                            )
                        }
                        if (isLiveTv) {
                            PlayerControlButton(
                                icon = Icons.Rounded.List,
                                label = tr("Channels", "Chaînes"),
                                modifier = Modifier.focusProperties { down = topRowDownTarget },
                                onClick = {
                                    showQuickZap = true
                                    controlsVisible = false
                                }
                            )
                        }
                        PlayerControlButton(
                            icon = Icons.Rounded.Lock,
                            label = tr("Lock", "Verrou"),
                            modifier = Modifier
                                .focusRequester(lockFocusRequester)
                                .focusProperties { down = topRowDownTarget },
                            onClick = {
                                controlsLocked = true
                                controlsVisible = true
                            }
                        )
                        PlayerControlButton(
                            icon = Icons.Rounded.PictureInPictureAlt,
                            label = "PiP",
                            modifier = Modifier.focusProperties { down = topRowDownTarget },
                            onClick = onRequestPip
                        )
                    }
                }

                // BOTTOM OSD: Program EPG / Seekbar + Action Bar
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (isLiveTv) {
                        val epgTitle = epgNowNext?.currentTitle?.takeIf { it.isNotBlank() } ?: epgSubtitle
                        val timeRange = epgNowNext?.currentTimeRange.orEmpty()
                        if (epgTitle.isNotBlank() || timeRange.isNotBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    Text(
                                        text = epgTitle.ifBlank { title },
                                        color = Color.White,
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f).padding(end = 14.dp)
                                    )
                                    if (timeRange.isNotBlank()) {
                                        Text(
                                            text = timeRange,
                                            color = DiamondProColors.GoldPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                if (epgNowNext != null && epgNowNext.progressFraction > 0f) {
                                    LinearProgressIndicator(
                                        progress = { epgNowNext.progressFraction },
                                        color = DiamondProColors.GoldPrimary,
                                        trackColor = Color.White.copy(alpha = 0.22f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(99.dp))
                                    )
                                    if (epgNowNext.nextTitle.isNotBlank()) {
                                        Text(
                                            text = "${tr("Up Next", "À suivre")} (${epgNowNext.nextStartTime}): ${epgNowNext.nextTitle}",
                                            color = DiamondProColors.TextSecondary,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (hasVodSeekbar) {
                        TvPlayerSeekbar(
                            currentPositionMs = currentPosMs,
                            durationMs = totalDurMs,
                            seekbarFocusRequester = seekbarFocusRequester,
                            upFocusRequester = lockFocusRequester,
                            downFocusRequester = pauseFocusRequester,
                            onSeekTo = { targetMs ->
                                runCatching { exoPlayer?.seekTo(targetMs) }
                                currentPosMs = targetMs
                                lastInteractionTick += 1
                            },
                            onStepSeek = { deltaMs -> seekBy(deltaMs) },
                            onTogglePlayPause = { togglePlayPause() }
                        )
                    }

                    val bottomRowUpTarget = if (hasVodSeekbar) seekbarFocusRequester else lockFocusRequester

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlayerControlButton(
                            icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            label = if (isPlaying) "Pause" else tr("Play", "Lecture"),
                            isPrimary = true,
                            modifier = Modifier
                                .focusRequester(pauseFocusRequester)
                                .focusProperties { up = bottomRowUpTarget },
                            onClick = { togglePlayPause() }
                        )

                        if (!isLiveTv) {
                            PlayerControlButton(
                                icon = Icons.Rounded.Replay10,
                                label = "-10s",
                                modifier = Modifier.focusProperties { up = bottomRowUpTarget },
                                onClick = { seekBy(-10_000L) }
                            )
                            PlayerControlButton(
                                icon = Icons.Rounded.Forward10,
                                label = "+10s",
                                modifier = Modifier.focusProperties { up = bottomRowUpTarget },
                                onClick = { seekBy(10_000L) }
                            )
                            if (onPlayNextEpisode != null) {
                                PlayerControlButton(
                                    icon = Icons.Rounded.SkipNext,
                                    label = tr("Next Episode", "Épisode suivant"),
                                    modifier = Modifier.focusProperties { up = bottomRowUpTarget },
                                    onClick = {
                                        saveProgressNow(forceCompleted = true)
                                        nextEpisodeCountdownSec = null
                                        onPlayNextEpisode()
                                    }
                                )
                            }
                        }

                        if (isLiveTv && onToggleRecordCurrentChannel != null) {
                            PlayerControlButton(
                                icon = if (isRecordingCurrentChannel) Icons.Rounded.Stop else Icons.Rounded.RadioButtonChecked,
                                label = if (isRecordingCurrentChannel) {
                                    if (recElapsedText.isNotBlank()) "Stop REC ($recElapsedText)" else tr("Stop REC", "Arrêter REC")
                                } else {
                                    tr("Record", "Enregistrer")
                                },
                                accentHighlightColor = Color(0xFFEF4444),
                                isHighlighted = isRecordingCurrentChannel,
                                modifier = Modifier.focusProperties { up = bottomRowUpTarget },
                                onClick = {
                                    onToggleRecordCurrentChannel()
                                    lastInteractionTick += 1
                                }
                            )
                        }

                        PlayerControlButton(
                            icon = Icons.Rounded.Subtitles,
                            label = tr("Audio / Subtitles", "Audio / Sous-titres"),
                            modifier = Modifier.focusProperties { up = bottomRowUpTarget },
                            onClick = { showTrackDialog = true }
                        )

                        PlayerControlButton(
                            icon = Icons.Rounded.AspectRatio,
                            label = aspectMode.label,
                            modifier = Modifier.focusProperties { up = bottomRowUpTarget },
                            onClick = {
                                val entries = AspectMode.entries
                                aspectMode = entries[(entries.indexOf(aspectMode) + 1) % entries.size]
                                lastInteractionTick += 1
                            }
                        )

                        PlayerControlButton(
                            icon = Icons.Rounded.OpenInNew,
                            label = "VLC / MX",
                            modifier = Modifier.focusProperties { up = bottomRowUpTarget },
                            onClick = { launchExternalPlayer() }
                        )

                        val altUrl = swapLiveExtension(activeUrl)
                        if (altUrl != null) {
                            PlayerControlButton(
                                icon = Icons.Rounded.SwapHoriz,
                                label = if (altUrl.endsWith(".m3u8")) "HLS" else "TS",
                                modifier = Modifier.focusProperties { up = bottomRowUpTarget },
                                onClick = { activeUrl = altUrl }
                            )
                        }

                        PlayerControlButton(
                            icon = Icons.Rounded.Memory,
                            label = if (softwareMode) "HW" else "SW",
                            modifier = Modifier.focusProperties { up = bottomRowUpTarget },
                            onClick = {
                                softwareMode = !softwareMode
                                lastInteractionTick += 1
                            }
                        )
                    }
                }
            }
        }

        // AUTO-NEXT EPISODE COUNTDOWN OVERLAY (Starts next Series episode automatically)
        val countdownSec = nextEpisodeCountdownSec
        if (countdownSec != null && onPlayNextEpisode != null && !isInPipMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(horizontal = 28.dp, vertical = 28.dp)
                    .widthIn(min = 290.dp, max = 420.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xEE070B14))
                    .border(1.5.dp, DiamondProColors.NeonCyan, RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr("NEXT EPISODE IN ${countdownSec}S", "ÉPISODE SUIVANT DANS ${countdownSec}S"),
                            color = DiamondProColors.NeonCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp
                        )
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = null,
                            tint = DiamondProColors.NeonCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (!nextEpisodeTitle.isNullOrBlank()) {
                        Text(
                            text = nextEpisodeTitle,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PlayerControlButton(
                            icon = Icons.Rounded.PlayArrow,
                            label = tr("Play Now", "Lire maintenant"),
                            isPrimary = true,
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(nextEpisodeFocusRequester),
                            onClick = {
                                nextEpisodeCountdownSec = null
                                onPlayNextEpisode()
                            }
                        )
                        PlayerControlButton(
                            icon = Icons.Rounded.Close,
                            label = tr("Cancel", "Annuler"),
                            modifier = Modifier.weight(0.75f),
                            onClick = {
                                nextEpisodeCountdownSec = null
                                controlsVisible = true
                            }
                        )
                    }
                }
            }
        }

        // AUDIO TRACKS + SUBTITLES + EXTERNAL .SRT SELECTOR DIALOG
        if (showTrackDialog && exoPlayer != null) {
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

/**
 * TV & Fire TV Optimized Control Button:
 * - Handles DPAD_CENTER, ENTER, and NUMPAD_ENTER strictly on KeyDown (consuming KeyUp so clickable never double-fires)
 * - Touch click supported via clickable()
 * - Smooth animated scale + bright Neon Cyan (#00E5FF) border & glow when focused
 */
@Composable
private fun PlayerControlButton(
    icon: ImageVector,
    label: String,
    isPrimary: Boolean = false,
    isHighlighted: Boolean = false,
    accentHighlightColor: Color? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.08f else 1f,
        label = "playerBtnScale"
    )
    val shape = RoundedCornerShape(12.dp)
    val bgColor = when {
        isPrimary -> DiamondProColors.GoldPrimary
        isHighlighted && accentHighlightColor != null -> accentHighlightColor.copy(alpha = 0.24f)
        isFocused -> Color(0xEB151E30)
        else -> Color(0xCC101624)
    }
    val borderColor = when {
        isFocused -> DiamondProColors.GoldPrimary
        isPrimary -> DiamondProColors.GoldPrimary
        isHighlighted && accentHighlightColor != null -> accentHighlightColor
        else -> Color.White.copy(alpha = 0.20f)
    }
    val borderWidth = if (isFocused) 2.5.dp else if (isHighlighted) 1.5.dp else 1.dp
    val contentColor = if (isPrimary) Color(0xFF0A0D14) else Color.White
    val resolvedIconTint = when {
        isPrimary -> Color(0xFF0A0D14)
        accentHighlightColor != null -> accentHighlightColor
        isFocused -> DiamondProColors.GoldPrimary
        else -> Color.White
    }

    Row(
        modifier = modifier
            .height(44.dp)
            .scale(scale)
            .then(
                if (isFocused) {
                    Modifier.shadow(
                        elevation = 14.dp,
                        shape = shape,
                        ambientColor = DiamondProColors.GoldPrimary,
                        spotColor = DiamondProColors.GoldPrimary
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .background(bgColor)
            .border(borderWidth, borderColor, shape)
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .onPreviewKeyEvent { event ->
                val code = event.nativeKeyEvent.keyCode
                val isSelectKey = code == KeyEvent.KEYCODE_DPAD_CENTER ||
                    code == KeyEvent.KEYCODE_ENTER ||
                    code == KeyEvent.KEYCODE_NUMPAD_ENTER
                when {
                    isSelectKey && event.type == KeyEventType.KeyDown -> {
                        onClick()
                        true
                    }
                    // Consume matching KeyUp so Foundation clickable() does not fire a second time
                    isSelectKey && event.type == KeyEventType.KeyUp -> true
                    else -> false
                }
            }
            .clickable(onClick = onClick)
            .padding(horizontal = if (isPrimary) 18.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = resolvedIconTint,
            modifier = Modifier.size(if (isPrimary) 20.dp else 18.dp)
        )
        Text(
            text = label,
            color = contentColor,
            fontSize = 13.5.sp,
            fontWeight = if (isPrimary || isFocused || isHighlighted) FontWeight.ExtraBold else FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/**
 * Custom Focus-Safe TV Seekbar:
 * Never traps D-pad focus like Material Slider.
 * - DPAD_LEFT / DPAD_RIGHT seeks -10s / +10s
 * - DPAD_DOWN moves focus to Pause button
 * - DPAD_UP moves focus to Verrou / PiP top row
 * - Supports tap & drag scrubbing on touch screens
 */
@Composable
private fun TvPlayerSeekbar(
    currentPositionMs: Long,
    durationMs: Long,
    seekbarFocusRequester: FocusRequester,
    upFocusRequester: FocusRequester,
    downFocusRequester: FocusRequester,
    onSeekTo: (Long) -> Unit,
    onStepSeek: (Long) -> Unit,
    onTogglePlayPause: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    val fraction = if (durationMs > 0L) {
        (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = formatDurationMs(currentPositionMs),
            color = if (isFocused) DiamondProColors.GoldPrimary else Color.White,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .height(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isFocused) DiamondProColors.GoldPrimary.copy(alpha = 0.16f) else Color.Transparent)
                .border(
                    width = if (isFocused) 2.dp else 0.dp,
                    color = if (isFocused) DiamondProColors.GoldPrimary else Color.Transparent,
                    shape = RoundedCornerShape(10.dp)
                )
                .focusRequester(seekbarFocusRequester)
                .focusProperties {
                    down = downFocusRequester
                    up = upFocusRequester
                }
                .onFocusChanged { isFocused = it.isFocused }
                .focusable()
                .onPreviewKeyEvent { event ->
                    val code = event.nativeKeyEvent.keyCode
                    if (event.type != KeyEventType.KeyDown) {
                        return@onPreviewKeyEvent code == KeyEvent.KEYCODE_DPAD_CENTER ||
                            code == KeyEvent.KEYCODE_ENTER ||
                            code == KeyEvent.KEYCODE_NUMPAD_ENTER
                    }
                    when (code) {
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            onStepSeek(-10_000L)
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            onStepSeek(10_000L)
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            runCatching { downFocusRequester.requestFocus() }
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_UP -> {
                            runCatching { upFocusRequester.requestFocus() }
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                            onTogglePlayPause()
                            true
                        }
                        else -> false
                    }
                }
                .padding(horizontal = 8.dp)
                .onSizeChanged { size ->
                    trackWidthPx = size.width.toFloat().coerceAtLeast(1f)
                }
                .pointerInput(durationMs) {
                    detectTapGestures { offset ->
                        if (durationMs > 0L) {
                            val pct = (offset.x / trackWidthPx).coerceIn(0f, 1f)
                            onSeekTo((pct * durationMs).toLong())
                        }
                    }
                }
                .pointerInput(durationMs) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        if (durationMs > 0L) {
                            val pct = (change.position.x / trackWidthPx).coerceIn(0f, 1f)
                            onSeekTo((pct * durationMs).toLong())
                        }
                    }
                },
            contentAlignment = Alignment.CenterStart
        ) {
            // Background track
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isFocused) 7.dp else 5.5.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(Color.White.copy(alpha = 0.25f))
            ) {
                // Active accent filled progress bar
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraction)
                        .background(DiamondProColors.GoldPrimary)
                )
            }

            // Thumb dot positioned accurately along track
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val thumbSize = if (isFocused) 18.dp else 14.dp
                val offsetX = ((maxWidth - thumbSize) * fraction).coerceAtLeast(0.dp)
                Box(
                    modifier = Modifier
                        .offset(x = offsetX)
                        .size(thumbSize)
                        .shadow(if (isFocused) 10.dp else 4.dp, CircleShape, ambientColor = DiamondProColors.GoldPrimary, spotColor = DiamondProColors.GoldPrimary)
                        .clip(CircleShape)
                        .background(DiamondProColors.GoldPrimary)
                        .border(2.dp, Color.White, CircleShape)
                )
            }
        }

        Text(
            text = formatDurationMs(durationMs),
            color = DiamondProColors.TextSecondary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium
        )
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
    val tracks = runCatching { exoPlayer.currentTracks }.getOrDefault(Tracks.EMPTY)
    val audioTracks = remember(tracks) {
        val list = ArrayList<TrackOption>()
        runCatching {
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
        }
        list
    }

    val subtitlesPrefix = tr("Subtitles", "Sous-titres")
    val subtitleTracks = remember(tracks, subtitlesPrefix) {
        val list = ArrayList<TrackOption>()
        runCatching {
            tracks.groups.forEachIndexed { gIdx, group ->
                if (group.type == C.TRACK_TYPE_TEXT) {
                    for (tIdx in 0 until group.length) {
                        val fmt = group.getTrackFormat(tIdx)
                        val lang = fmt.language?.uppercase() ?: "UND"
                        val label = fmt.label?.takeIf { it.isNotBlank() } ?: "$subtitlesPrefix $lang"
                        list.add(TrackOption(label, gIdx, tIdx, group.isTrackSelected(tIdx), group))
                    }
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
                Text(tr("Audio & Subtitles", "Audio & Sous-titres"), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .tvFocusableClickable(RoundedCornerShape(8.dp), onClick = onDismiss)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(tr("Close ✕", "Fermer ✕"), color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                }
            }

            Text(tr("AUDIO TRACKS", "PISTES AUDIO"), color = DiamondProColors.NeonCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            if (audioTracks.isEmpty()) {
                Text(tr("Default audio track active", "Piste audio par défaut active"), color = DiamondProColors.TextSecondary, fontSize = 12.sp)
            } else {
                audioTracks.forEach { opt ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (opt.isSelected) DiamondProColors.GoldTint else DiamondProColors.BgMidnight)
                            .border(1.dp, if (opt.isSelected) DiamondProColors.NeonCyan else DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
                            .tvFocusableClickable(RoundedCornerShape(10.dp), focusedScale = 1.02f) {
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
                        if (opt.isSelected) Icon(Icons.Rounded.Check, contentDescription = null, tint = DiamondProColors.NeonCyan, modifier = Modifier.size(16.dp))
                    }
                }
            }

            HorizontalDivider(color = DiamondProColors.BorderSubtle)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(tr("SUBTITLES", "SOUS-TITRES"), color = DiamondProColors.NeonCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .tvFocusableClickable(RoundedCornerShape(8.dp)) {
                            onDismiss()
                            onPickExternalSrt()
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        tr("+ Import .srt", "+ Importer .srt"),
                        color = DiamondProColors.NeonCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(DiamondProColors.BgMidnight)
                    .tvFocusableClickable(RoundedCornerShape(10.dp), focusedScale = 1.02f) {
                        trackSelector.setParameters(
                            trackSelector.buildUponParameters().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        )
                        onDismiss()
                    }
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Text(tr("Disable subtitles", "Désactiver les sous-titres"), color = DiamondProColors.TextSecondary, fontSize = 12.sp)
            }

            subtitleTracks.forEach { opt ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (opt.isSelected) DiamondProColors.GoldTint else DiamondProColors.BgMidnight)
                        .border(1.dp, if (opt.isSelected) DiamondProColors.NeonCyan else DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
                        .tvFocusableClickable(RoundedCornerShape(10.dp), focusedScale = 1.02f) {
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
                    if (opt.isSelected) Icon(Icons.Rounded.Check, contentDescription = null, tint = DiamondProColors.NeonCyan, modifier = Modifier.size(16.dp))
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
