package com.diamondplus.player.ui.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient

private fun swapLiveExtension(url: String): String? {
    val clean = url.trim()
    return when {
        clean.endsWith(".ts", ignoreCase = true) -> clean.dropLast(3) + ".m3u8"
        clean.endsWith(".m3u8", ignoreCase = true) -> clean.dropLast(5) + ".ts"
        else -> null
    }
}

@OptIn(UnstableApi::class)
@Composable
fun Media3FullscreenPlayer(
    title: String,
    epgSubtitle: String,
    streamUrl: String,
    useSoftwareDecoder: Boolean,
    okHttpClient: OkHttpClient,
    onChannelUp: () -> Unit,
    onChannelDown: () -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    var osdVisible by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var activeUrl by remember(streamUrl) { mutableStateOf(streamUrl) }
    var softwareMode by remember(streamUrl, useSoftwareDecoder) { mutableStateOf(useSoftwareDecoder) }
    var autoTriedSwap by remember(streamUrl) { mutableStateOf(false) }
    var autoTriedSw by remember(streamUrl) { mutableStateOf(false) }
    var retryCounter by remember(streamUrl) { mutableIntStateOf(0) }
    var playbackError by remember(streamUrl) { mutableStateOf<String?>(null) }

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
        buildDiamondExoPlayer(context, okHttpClient, trackSelector, softwareMode)
    }

    LaunchedEffect(activeUrl, exoPlayer, retryCounter) {
        playbackError = null
        isBuffering = true
        val mediaItemBuilder = MediaItem.Builder().setUri(activeUrl)
        if (activeUrl.contains(".m3u8", ignoreCase = true)) {
            mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        exoPlayer.setMediaItem(mediaItemBuilder.build())
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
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
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(osdVisible, playbackError) {
        if (osdVisible && playbackError == null) {
            delay(5_000)
            osdVisible = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp) {
                    osdVisible = true
                    when (event.nativeKeyEvent.keyCode) {
                        android.view.KeyEvent.KEYCODE_BACK,
                        android.view.KeyEvent.KEYCODE_ESCAPE -> {
                            onExit(); true
                        }
                        android.view.KeyEvent.KEYCODE_DPAD_UP,
                        android.view.KeyEvent.KEYCODE_CHANNEL_UP -> {
                            onChannelUp(); true
                        }
                        android.view.KeyEvent.KEYCODE_DPAD_DOWN,
                        android.view.KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                            onChannelDown(); true
                        }
                        android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                        android.view.KeyEvent.KEYCODE_SPACE -> {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            true
                        }
                        else -> false
                    }
                } else false
            }
            .clickable { osdVisible = !osdVisible }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isBuffering && playbackError == null) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xBB0D101B))
                    .padding(horizontal = 22.dp, vertical = 16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        color = Color(0xFFF5A623),
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Chargement du flux...",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (playbackError != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xE60D101B))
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
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF5A623))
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
                            Text(
                                if (altUrl.endsWith(".m3u8")) "Tester HLS (.m3u8)" else "Tester TS (.ts)",
                                color = Color.White
                            )
                        }
                    }
                    Button(
                        onClick = {
                            playbackError = null
                            softwareMode = !softwareMode
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F2433))
                    ) {
                        Text(if (softwareMode) "Décodeur HW" else "Décodeur SW", color = Color.White)
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = osdVisible,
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
                                Color.Black.copy(alpha = 0.75f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.88f)
                            )
                        )
                    )
                    .padding(32.dp)
            ) {
                Column(modifier = Modifier.align(Alignment.TopStart)) {
                    Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "$epgSubtitle · ${if (softwareMode) "SW" else "HW"}",
                        color = Color(0xFFF5A623),
                        fontSize = 14.sp
                    )
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF5A623))
                    ) {
                        Text(
                            if (isPlaying) "Pause" else "Lecture",
                            color = Color(0xFF14110B),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    val altUrl = swapLiveExtension(activeUrl)
                    if (altUrl != null) {
                        Button(
                            onClick = { activeUrl = altUrl },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F2433))
                        ) {
                            Text(
                                if (altUrl.endsWith(".m3u8")) "HLS" else "TS",
                                color = Color.White
                            )
                        }
                    }
                    Button(
                        onClick = { softwareMode = !softwareMode },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F2433))
                    ) {
                        Text(if (softwareMode) "Mode HW" else "Mode SW", color = Color.White)
                    }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = onExit,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F2433))
                    ) {
                        Text("Quitter", color = Color.White)
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
private fun buildDiamondExoPlayer(
    context: Context,
    okHttpClient: OkHttpClient,
    trackSelector: DefaultTrackSelector,
    useSoftwareDecoder: Boolean
): ExoPlayer {
    val renderersFactory = DefaultRenderersFactory(context).apply {
        setExtensionRendererMode(
            if (useSoftwareDecoder) DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
            else DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
        )
        setEnableDecoderFallback(true)
    }

    val dataSourceFactory = OkHttpDataSource.Factory(okHttpClient)
        .setUserAgent("VLC/3.0.20 LibVLC/3.0.20")

    val extractorsFactory = DefaultExtractorsFactory()
        .setConstantBitrateSeekingEnabled(true)

    return ExoPlayer.Builder(context, renderersFactory)
        .setTrackSelector(trackSelector)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory))
        .build()
}
