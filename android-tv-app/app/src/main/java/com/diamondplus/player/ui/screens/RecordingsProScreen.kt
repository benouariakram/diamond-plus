package com.diamondplus.player.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.diamondplus.player.data.local.LiveRecordingItem
import com.diamondplus.player.data.local.RecordingStatus
import com.diamondplus.player.data.local.formatRecordingDuration
import com.diamondplus.player.ui.theme.AppTranslations
import com.diamondplus.player.ui.theme.DeviceLayoutClass
import com.diamondplus.player.ui.theme.DiamondProColors
import com.diamondplus.player.ui.theme.LocalAppLanguage
import com.diamondplus.player.ui.theme.diamondFocusable
import com.diamondplus.player.ui.theme.rememberDeviceLayoutClass
import com.diamondplus.player.ui.theme.rememberIsShortHeightPhone
import com.diamondplus.player.ui.theme.tr
import com.diamondplus.player.ui.theme.tvFocusableClickable
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class RecordingFilter(val labelEn: String, val labelFr: String) {
    ALL("All", "Tous"),
    RECORDING("Recording", "En cours"),
    SAVED("Saved", "Sauvegardés"),
    FAILED("Failed", "Échecs")
}

private fun formatRecordingSize(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(Locale.US, "%.2f GB", mb / 1024.0)
    } else {
        String.format(Locale.US, "%.1f MB", mb)
    }
}

@Composable
fun RecordingsProScreen(
    recordings: List<LiveRecordingItem>,
    onBack: () -> Unit,
    onPlayRecording: (title: String, subtitle: String, localFileUri: String, posterUrl: String, itemId: String) -> Unit,
    onStopRecording: (String) -> Unit,
    onDeleteRecording: (String) -> Unit
) {
    BackHandler { onBack() }
    val layoutClass = rememberDeviceLayoutClass()
    val isCompact = layoutClass == DeviceLayoutClass.COMPACT_PORTRAIT
    val isShortHeight = rememberIsShortHeightPhone()
    var activeFilter by remember { mutableStateOf(RecordingFilter.ALL) }

    val hasActiveRecording = remember(recordings) {
        recordings.any { it.status == RecordingStatus.RECORDING }
    }
    var nowTickMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(hasActiveRecording) {
        while (hasActiveRecording) {
            nowTickMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    val counts = remember(recordings) {
        mapOf(
            RecordingFilter.ALL to recordings.size,
            RecordingFilter.RECORDING to recordings.count { it.status == RecordingStatus.RECORDING },
            RecordingFilter.SAVED to recordings.count { it.status == RecordingStatus.COMPLETED },
            RecordingFilter.FAILED to recordings.count { it.status == RecordingStatus.FAILED }
        )
    }

    val filtered = remember(recordings, activeFilter) {
        when (activeFilter) {
            RecordingFilter.ALL -> recordings
            RecordingFilter.RECORDING -> recordings.filter { it.status == RecordingStatus.RECORDING }
            RecordingFilter.SAVED -> recordings.filter { it.status == RecordingStatus.COMPLETED }
            RecordingFilter.FAILED -> recordings.filter { it.status == RecordingStatus.FAILED }
        }
    }

    val curLang = LocalAppLanguage.current
    val dateFormatter = remember(curLang) {
        SimpleDateFormat("dd MMM · HH:mm", AppTranslations.localeFor(curLang))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DiamondProColors.BgMidnight)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DiamondProColors.BgMidnight)
                .padding(horizontal = if (isCompact) 14.dp else 20.dp, vertical = if (isShortHeight) 10.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.Transparent)
                    .border(1.dp, DiamondProColors.BorderSubtle, CircleShape)
                    .tvFocusableClickable(
                        shape = CircleShape,
                        focusedOverlayColor = Color.Transparent,
                        showFocusGlow = false,
                        onClick = onBack
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(18.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RadioButtonChecked,
                        contentDescription = null,
                        tint = if (hasActiveRecording) Color(0xFFEF4444) else DiamondProColors.GoldPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = tr("Live TV Recordings", "Enregistrements TV"),
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Text(
                    text = tr(
                        "DVR Library · Recorded Live TV channels stored locally",
                        "DVR · Chaînes Live TV enregistrées hors-ligne"
                    ),
                    color = DiamondProColors.TextSecondary,
                    fontSize = 11.sp
                )
            }

            val activeCount = counts[RecordingFilter.RECORDING] ?: 0
            if (activeCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x26EF4444))
                        .border(1.dp, Color(0xFFEF4444), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "● REC ($activeCount)",
                        color = Color(0xFFFCA5A5),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        // Filter Chips Strip
        LazyRow(
            contentPadding = PaddingValues(horizontal = if (isCompact) 14.dp else 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            item {
                Icon(
                    imageVector = Icons.Rounded.FilterList,
                    contentDescription = null,
                    tint = DiamondProColors.TextSecondary,
                    modifier = Modifier.size(16.dp).padding(end = 2.dp)
                )
            }
            items(RecordingFilter.entries) { filter ->
                val selected = filter == activeFilter
                val count = counts[filter] ?: 0
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Transparent)
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .tvFocusableClickable(
                            shape = RoundedCornerShape(10.dp),
                            focusedOverlayColor = Color.Transparent,
                            showFocusGlow = false
                        ) { activeFilter = filter }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = tr(filter.labelEn, filter.labelFr),
                        color = if (selected) DiamondProColors.GoldPrimary else DiamondProColors.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Transparent)
                            .border(
                                width = 1.dp,
                                color = if (selected) DiamondProColors.GoldPrimary.copy(alpha = 0.6f) else DiamondProColors.BorderSubtle,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = count.toString(),
                            color = if (selected) DiamondProColors.GoldPrimary else DiamondProColors.TextMuted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = DiamondProColors.BorderSubtle)

        if (filtered.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.RadioButtonChecked,
                    contentDescription = null,
                    tint = DiamondProColors.TextMuted.copy(alpha = 0.65f),
                    modifier = Modifier.size(48.dp)
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = tr("No recordings yet", "Aucun enregistrement pour le moment"),
                    color = DiamondProColors.TextSecondary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = tr(
                        "Tap Record on any Live TV channel or inside the Live TV player to start recording.",
                        "Appuyez sur Enregistrer sur une chaîne Live TV ou dans le lecteur plein écran pour enregistrer."
                    ),
                    color = DiamondProColors.TextMuted,
                    fontSize = 12.sp
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = if (isCompact) 14.dp else 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered, key = { it.id }) { item ->
                    val isLiveRec = item.status == RecordingStatus.RECORDING
                    val liveDurationMs = if (isLiveRec) {
                        (nowTickMs - item.startedAtMs).coerceAtLeast(item.durationMs)
                    } else {
                        item.durationMs
                    }
                    val durationText = formatRecordingDuration(liveDurationMs)
                    val dateText = remember(item.startedAtMs) {
                        dateFormatter.format(Date(item.startedAtMs))
                    }

                    val actionsBlock: @Composable () -> Unit = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isLiveRec) {
                                OutlinedButton(
                                    onClick = { onStopRecording(item.id) },
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Transparent),
                                    border = BorderStroke(1.25.dp, Color(0xFFEF4444)),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.diamondFocusable(
                                        shape = RoundedCornerShape(10.dp),
                                        focusedOverlayColor = Color.Transparent,
                                        showFocusGlow = false
                                    )
                                ) {
                                    Icon(Icons.Rounded.Stop, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = tr("Stop", "Arrêter"),
                                        color = Color(0xFFFCA5A5),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                            } else if (item.status == RecordingStatus.COMPLETED) {
                                OutlinedButton(
                                    onClick = {
                                        val fileUri = File(item.localFilePath).toURI().toString()
                                        onPlayRecording(
                                            item.channelName,
                                            "${item.programTitle} · $dateText",
                                            fileUri,
                                            item.logoUrl,
                                            item.id
                                        )
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Transparent),
                                    border = BorderStroke(1.25.dp, DiamondProColors.GoldPrimary),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.diamondFocusable(
                                        shape = RoundedCornerShape(10.dp),
                                        focusedOverlayColor = Color.Transparent,
                                        showFocusGlow = false
                                    )
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = tr("Watch", "Lire"),
                                        color = DiamondProColors.GoldPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            IconButton(
                                onClick = { onDeleteRecording(item.id) },
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.Transparent)
                                    .border(1.dp, DiamondProColors.CrimsonBorder, RoundedCornerShape(10.dp))
                                    .diamondFocusable(
                                        shape = RoundedCornerShape(10.dp),
                                        focusedOverlayColor = Color.Transparent,
                                        showFocusGlow = false
                                    )
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = tr("Delete", "Supprimer"), tint = Color(0xFFFCA5A5), modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Transparent)
                            .border(
                                width = if (isLiveRec) 1.5.dp else 1.dp,
                                color = if (isLiveRec) Color(0x88EF4444) else DiamondProColors.BorderSubtle,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .padding(if (isCompact) 12.dp else 14.dp),
                        verticalAlignment = if (isCompact) Alignment.Top else Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (isCompact) 54.dp else 62.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(DiamondProColors.SurfaceElevated)
                                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
                                .padding(6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (item.logoUrl.isNotBlank()) {
                                AsyncImage(
                                    model = item.logoUrl,
                                    contentDescription = item.channelName,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Tv,
                                    contentDescription = null,
                                    tint = DiamondProColors.GoldPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = item.channelName,
                                    color = Color.White,
                                    fontSize = if (isCompact) 14.sp else 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.Transparent)
                                        .border(
                                            width = 1.dp,
                                            color = when (item.status) {
                                                RecordingStatus.RECORDING -> Color(0xFFEF4444)
                                                RecordingStatus.COMPLETED -> DiamondProColors.Emerald
                                                RecordingStatus.FAILED -> DiamondProColors.CrimsonBorder
                                            },
                                            shape = RoundedCornerShape(6.dp)
                                        )
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = when (item.status) {
                                            RecordingStatus.RECORDING -> "● REC $durationText"
                                            RecordingStatus.COMPLETED -> tr("Saved", "Sauvegardé")
                                            RecordingStatus.FAILED -> tr("Failed", "Échec")
                                        },
                                        color = when (item.status) {
                                            RecordingStatus.RECORDING -> Color(0xFFEF4444)
                                            RecordingStatus.COMPLETED -> DiamondProColors.Emerald
                                            RecordingStatus.FAILED -> Color(0xFFFCA5A5)
                                        },
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            val liveBroadcastFallback = tr("Live broadcast", "Émission en direct")
                            Text(
                                text = item.programTitle.ifBlank { liveBroadcastFallback },
                                color = DiamondProColors.TextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            val recordingLabel = tr("Recording", "Enregistrement")
                            val recordingFailedLabel = tr("Recording failed", "Échec d'enregistrement")
                            val metaText = when (item.status) {
                                RecordingStatus.RECORDING ->
                                    "$recordingLabel · $durationText · ${formatRecordingSize(item.recordedBytes)}"
                                RecordingStatus.COMPLETED ->
                                    "$dateText · $durationText · ${formatRecordingSize(item.recordedBytes)}"
                                RecordingStatus.FAILED ->
                                    item.errorMessage.ifBlank { "$dateText · $recordingFailedLabel" }
                            }
                            Text(
                                text = metaText,
                                color = when (item.status) {
                                    RecordingStatus.RECORDING -> Color(0xFFFCA5A5)
                                    RecordingStatus.COMPLETED -> DiamondProColors.Emerald
                                    RecordingStatus.FAILED -> Color(0xFFFCA5A5)
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            if (isCompact) {
                                Spacer(Modifier.height(2.dp))
                                actionsBlock()
                            }
                        }

                        if (!isCompact) {
                            actionsBlock()
                        }
                    }
                }
            }
        }
    }
}
