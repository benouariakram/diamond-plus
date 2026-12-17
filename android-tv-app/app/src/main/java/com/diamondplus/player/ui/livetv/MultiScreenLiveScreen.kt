package com.diamondplus.player.ui.livetv

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.diamondplus.player.R
import com.diamondplus.player.data.local.ChannelEntity
import com.diamondplus.player.ui.player.buildFastDiamondExoPlayer
import com.diamondplus.player.ui.theme.DeviceLayoutClass
import com.diamondplus.player.ui.theme.DiamondProColors
import com.diamondplus.player.ui.theme.DiamondSearchBar
import com.diamondplus.player.ui.theme.ImmersiveDialogBars
import com.diamondplus.player.ui.theme.diamondFocusable
import com.diamondplus.player.ui.theme.rememberDeviceLayoutClass
import com.diamondplus.player.ui.theme.tr
import com.diamondplus.player.ui.theme.tvFocusableClickable
import okhttp3.OkHttpClient

/**
 * Multi-Screen Split View (2 or 4 simultaneous Live TV streams).
 * Tap a screen to route audio to it (others auto-mute); double-tap to maximize fullscreen.
 */
@Composable
fun MultiScreenLiveScreen(
    allChannels: List<ChannelEntity>,
    initialChannel: ChannelEntity?,
    initialChannels: List<ChannelEntity> = emptyList(),
    okHttpClient: OkHttpClient,
    onOpenFullscreen: (ChannelEntity) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val layoutClass = rememberDeviceLayoutClass()
    var screenCount by remember { mutableIntStateOf(if (layoutClass == DeviceLayoutClass.COMPACT_PORTRAIT) 2 else 4) } // 2 or 4
    var activeAudioSlot by remember { mutableIntStateOf(0) }
    var pickingForSlot by remember { mutableStateOf<Int?>(null) }
    var pickerSearch by remember { mutableStateOf("") }

    var slotChannels by remember(initialChannels, initialChannel?.id) {
        mutableStateOf(
            if (initialChannels.isNotEmpty()) {
                listOf(
                    initialChannels.getOrNull(0) ?: initialChannel ?: allChannels.getOrNull(0),
                    initialChannels.getOrNull(1) ?: allChannels.getOrNull(1),
                    initialChannels.getOrNull(2) ?: allChannels.getOrNull(2),
                    initialChannels.getOrNull(3) ?: allChannels.getOrNull(3)
                )
            } else {
                listOf(
                    initialChannel ?: allChannels.getOrNull(0),
                    allChannels.getOrNull(1),
                    allChannels.getOrNull(2),
                    allChannels.getOrNull(3)
                )
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DiamondProColors.BgMidnight)
    ) {
        // Compact Top Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DiamondProColors.BgDeepPanel)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .tvFocusableClickable(shape = RoundedCornerShape(10.dp), onClick = onBack)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = tr("Back", "Retour"), tint = Color.White, modifier = Modifier.size(22.dp))
                Text(
                    text = tr("Multi-Screen Live TV", "Multi-Écran Live TV"),
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(2 to tr("2 Screens", "2 Écrans"), 4 to tr("4 Screens", "4 Écrans")).forEach { (count, label) ->
                    val active = screenCount == count
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) DiamondProColors.GoldTint else DiamondProColors.SurfaceCard)
                            .border(1.dp, if (active) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle, RoundedCornerShape(8.dp))
                            .tvFocusableClickable(shape = RoundedCornerShape(8.dp)) {
                                screenCount = count
                                if (activeAudioSlot >= count) activeAudioSlot = 0
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(label, color = if (active) DiamondProColors.GoldPrimary else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Video Grid (2 stacked on portrait mobile, 2 side-by-side or 2x2 on tablet/TV)
        if (screenCount == 2) {
            if (layoutClass == DeviceLayoutClass.COMPACT_PORTRAIT) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (slot in 0 until 2) {
                        MultiScreenTile(
                            slotIndex = slot,
                            channel = slotChannels[slot],
                            isAudioActive = activeAudioSlot == slot,
                            okHttpClient = okHttpClient,
                            onSelectAudio = { activeAudioSlot = slot },
                            onChangeChannel = { pickingForSlot = slot },
                            onMaximize = { slotChannels[slot]?.let(onOpenFullscreen) },
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxSize().padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (slot in 0 until 2) {
                        MultiScreenTile(
                            slotIndex = slot,
                            channel = slotChannels[slot],
                            isAudioActive = activeAudioSlot == slot,
                            okHttpClient = okHttpClient,
                            onSelectAudio = { activeAudioSlot = slot },
                            onChangeChannel = { pickingForSlot = slot },
                            onMaximize = { slotChannels[slot]?.let(onOpenFullscreen) },
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (row in 0 until 2) {
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (col in 0 until 2) {
                            val slot = row * 2 + col
                            MultiScreenTile(
                                slotIndex = slot,
                                channel = slotChannels[slot],
                                isAudioActive = activeAudioSlot == slot,
                                okHttpClient = okHttpClient,
                                onSelectAudio = { activeAudioSlot = slot },
                                onChangeChannel = { pickingForSlot = slot },
                                onMaximize = { slotChannels[slot]?.let(onOpenFullscreen) },
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                        }
                    }
                }
            }
        }
    }

    // Channel Picker Modal for selected Multi-Screen slot
    val targetSlot = pickingForSlot
    if (targetSlot != null) {
        val matches = remember(allChannels, pickerSearch) {
            val q = pickerSearch.trim()
            if (q.isBlank()) allChannels.take(150)
            else allChannels.filter { it.name.contains(q, ignoreCase = true) }.take(150)
        }
        Dialog(onDismissRequest = { pickingForSlot = null }) {
            ImmersiveDialogBars()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.84f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(DiamondProColors.SurfaceCard)
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = tr("Choose channel — Screen #${targetSlot + 1}", "Choisir la chaîne — Écran #${targetSlot + 1}"),
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Text(
                        text = tr("Close ✕", "Fermer ✕"),
                        color = DiamondProColors.TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .tvFocusableClickable(shape = RoundedCornerShape(8.dp)) { pickingForSlot = null }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                DiamondSearchBar(
                    query = pickerSearch,
                    onQueryChange = { pickerSearch = it },
                    placeholder = tr("Search channel...", "Filtrer par nom..."),
                    modifier = Modifier.fillMaxWidth(),
                    height = 40.dp
                )
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    items(matches, key = { it.id }) { ch ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(DiamondProColors.BgMidnight)
                                .tvFocusableClickable(shape = RoundedCornerShape(10.dp), focusedScale = 1.01f) {
                                    slotChannels = slotChannels.toMutableList().also { it[targetSlot] = ch }
                                    activeAudioSlot = targetSlot
                                    pickingForSlot = null
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = ch.name,
                                color = Color.White,
                                fontSize = 13.sp,
                                lineHeight = 17.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalFoundationApi::class)
@OptIn(UnstableApi::class)
@Composable
private fun MultiScreenTile(
    slotIndex: Int,
    channel: ChannelEntity?,
    isAudioActive: Boolean,
    okHttpClient: OkHttpClient,
    onSelectAudio: () -> Unit,
    onChangeChannel: () -> Unit,
    onMaximize: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val player = remember(slotIndex) {
        runCatching {
            buildFastDiamondExoPlayer(
                context = context,
                okHttpClient = okHttpClient,
                trackSelector = DefaultTrackSelector(context),
                useSoftwareDecoder = false,
                minBufferMs = 1500,
                maxBufferMs = 10000,
                bufferForPlaybackMs = 600,
                bufferForPlaybackAfterRebufferMs = 1000
            )
        }.getOrNull()
    }

    LaunchedEffect(channel?.streamUrl, player) {
        val p = player ?: return@LaunchedEffect
        val url = channel?.streamUrl.orEmpty().trim()
        runCatching {
            if (url.isNotBlank()) {
                val b = MediaItem.Builder().setUri(url)
                if (url.contains(".m3u8", ignoreCase = true)) b.setMimeType(MimeTypes.APPLICATION_M3U8)
                p.setMediaItem(b.build())
                p.prepare()
                p.playWhenReady = true
            } else {
                p.stop()
            }
        }
    }

    LaunchedEffect(isAudioActive, player) {
        runCatching {
            player?.volume = if (isAudioActive) 1f else 0f
        }
    }

    DisposableEffect(player) {
        val p = player ?: return@DisposableEffect onDispose {}
        onDispose { runCatching { p.release() } }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black)
            .border(
                width = if (isAudioActive) 2.dp else 1.dp,
                color = if (isAudioActive) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle,
                shape = RoundedCornerShape(12.dp)
            )
            .diamondFocusable(shape = RoundedCornerShape(12.dp), focusedScale = 1.01f)
            .combinedClickable(
                onClick = onSelectAudio,
                onDoubleClick = onMaximize
            )
    ) {
        if (channel != null) {
            AndroidView(
                factory = { ctx ->
                    val inflated = runCatching {
                        LayoutInflater.from(ctx).inflate(R.layout.view_media3_player, null, false) as PlayerView
                    }.getOrElse {
                        PlayerView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    }
                    inflated.apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        this.player = player
                        useController = false
                        isFocusable = false
                        isFocusableInTouchMode = false
                        descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                        keepScreenOn = true
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                    }
                },
                update = { view ->
                    if (view.player !== player) view.player = player
                    if (view.resizeMode != AspectRatioFrameLayout.RESIZE_MODE_FILL) {
                        view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                        view.requestLayout()
                    }
                    view.useController = false
                    view.isFocusable = false
                    view.isFocusableInTouchMode = false
                    view.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    view.keepScreenOn = true
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .tvFocusableClickable(shape = RoundedCornerShape(12.dp), onClick = onChangeChannel)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Rounded.AddCircleOutline, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(32.dp))
                Spacer(Modifier.height(6.dp))
                Text(tr("Add a channel", "Ajouter une chaîne"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // Bottom Strip: Channel Title + Audio Indicator + Swap + Fullscreen
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Color(0xAA080B12))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    if (isAudioActive) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                    contentDescription = null,
                    tint = if (isAudioActive) DiamondProColors.GoldPrimary else DiamondProColors.TextMuted,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = channel?.name ?: tr("Screen #${slotIndex + 1}", "Écran #${slotIndex + 1}"),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = tr("Change", "Changer"),
                    color = Color(0xFF38BDF8),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .tvFocusableClickable(shape = RoundedCornerShape(6.dp), onClick = onChangeChannel)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
                if (channel != null) {
                    Text(
                        text = "⛶",
                        color = DiamondProColors.GoldPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .tvFocusableClickable(shape = RoundedCornerShape(6.dp), onClick = onMaximize)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}
