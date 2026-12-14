package com.diamondplus.player.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import com.diamondplus.player.data.local.DownloadStatus
import com.diamondplus.player.data.local.OfflineDownloadItem
import com.diamondplus.player.ui.theme.DeviceLayoutClass
import com.diamondplus.player.ui.theme.DiamondProColors
import com.diamondplus.player.ui.theme.diamondFocusable
import com.diamondplus.player.ui.theme.rememberDeviceLayoutClass
import com.diamondplus.player.ui.theme.rememberIsShortHeightPhone
import com.diamondplus.player.ui.theme.tr
import com.diamondplus.player.ui.theme.tvFocusableClickable
import java.io.File
import java.util.Locale

private enum class DownloadFilter(val labelEn: String, val labelFr: String) {
    ALL("All", "Tous"),
    ACTIVE("Active", "Actifs"),
    SAVED("Saved", "Sauvegardés"),
    MOVIES("Movies", "Films"),
    SERIES("Series", "Séries"),
    ATTENTION("Failed", "Échecs")
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(Locale.US, "%.2f GB", mb / 1024.0)
    } else {
        String.format(Locale.US, "%.1f MB", mb)
    }
}

@Composable
fun DownloadsProScreen(
    downloads: List<OfflineDownloadItem>,
    onBack: () -> Unit,
    onPlayOffline: (title: String, subtitle: String, localFileUri: String, itemId: String) -> Unit,
    onRetry: (String) -> Unit,
    onCancel: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    BackHandler { onBack() }
    val layoutClass = rememberDeviceLayoutClass()
    val isCompact = layoutClass == DeviceLayoutClass.COMPACT_PORTRAIT
    val isShortHeight = rememberIsShortHeightPhone()
    var activeFilter by remember { mutableStateOf(DownloadFilter.ALL) }

    val counts = remember(downloads) {
        mapOf(
            DownloadFilter.ALL to downloads.size,
            DownloadFilter.ACTIVE to downloads.count { it.status == DownloadStatus.DOWNLOADING },
            DownloadFilter.SAVED to downloads.count { it.status == DownloadStatus.COMPLETED },
            DownloadFilter.MOVIES to downloads.count { it.mediaType.equals("movie", true) },
            DownloadFilter.SERIES to downloads.count { it.mediaType.equals("series", true) },
            DownloadFilter.ATTENTION to downloads.count {
                it.status == DownloadStatus.FAILED || it.status == DownloadStatus.PAUSED
            }
        )
    }

    val filtered = remember(downloads, activeFilter) {
        when (activeFilter) {
            DownloadFilter.ALL -> downloads
            DownloadFilter.ACTIVE -> downloads.filter { it.status == DownloadStatus.DOWNLOADING }
            DownloadFilter.SAVED -> downloads.filter { it.status == DownloadStatus.COMPLETED }
            DownloadFilter.MOVIES -> downloads.filter { it.mediaType.equals("movie", true) }
            DownloadFilter.SERIES -> downloads.filter { it.mediaType.equals("series", true) }
            DownloadFilter.ATTENTION -> downloads.filter {
                it.status == DownloadStatus.FAILED || it.status == DownloadStatus.PAUSED
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DiamondProColors.BgMidnight)
    ) {
        // Header matching Reference Screenshot 6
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

            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = DiamondProColors.GoldPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = tr("Downloads", "Téléchargements"),
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Text(
                    text = tr("Offline library · Movies & Series", "Bibliothèque hors-ligne · Films & Séries"),
                    color = DiamondProColors.TextSecondary,
                    fontSize = 11.sp
                )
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
            items(DownloadFilter.entries) { filter ->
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
                    imageVector = Icons.Rounded.Inbox,
                    contentDescription = null,
                    tint = DiamondProColors.TextMuted.copy(alpha = 0.65f),
                    modifier = Modifier.size(48.dp)
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "No downloads yet",
                    color = DiamondProColors.TextSecondary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Tap the Download button on any movie or episode to save it for offline viewing.",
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
                    val actionsBlock: @Composable () -> Unit = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (item.status == DownloadStatus.COMPLETED) {
                                val offlineLabel = tr("Play offline", "Lecture hors-ligne")
                                OutlinedButton(
                                    onClick = {
                                        val fileUri = File(item.localFilePath).toURI().toString()
                                        onPlayOffline(item.title, offlineLabel, fileUri, item.id)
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
                                    Text(tr("Play", "Lire"), color = DiamondProColors.GoldPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            } else if (item.status == DownloadStatus.DOWNLOADING) {
                                OutlinedButton(
                                    onClick = { onCancel(item.id) },
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Transparent),
                                    border = BorderStroke(1.dp, DiamondProColors.BorderLight),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.diamondFocusable(
                                        shape = RoundedCornerShape(10.dp),
                                        focusedOverlayColor = Color.Transparent,
                                        showFocusGlow = false
                                    )
                                ) {
                                    Text("Pause", color = Color.White, fontSize = 12.sp)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onRetry(item.id) },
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
                                    Text(tr("Retry", "Réessayer"), color = DiamondProColors.GoldPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }

                            IconButton(
                                onClick = { onDelete(item.id) },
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
                            .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                            .padding(if (isCompact) 12.dp else 14.dp),
                        verticalAlignment = if (isCompact) Alignment.Top else Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AsyncImage(
                            model = item.posterUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(if (isCompact) 60.dp else 66.dp)
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(DiamondProColors.BgMidnight)
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = item.title,
                                    color = Color.White,
                                    fontSize = if (isCompact) 14.sp else 15.sp,
                                    lineHeight = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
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
                                                DownloadStatus.COMPLETED -> DiamondProColors.Emerald
                                                DownloadStatus.DOWNLOADING -> DiamondProColors.GoldPrimary
                                                else -> DiamondProColors.CrimsonBorder
                                            },
                                            shape = RoundedCornerShape(6.dp)
                                        )
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = when (item.status) {
                                            DownloadStatus.COMPLETED -> "Saved"
                                            DownloadStatus.DOWNLOADING -> "${item.progressPercent}%"
                                            DownloadStatus.PAUSED -> "Paused"
                                            DownloadStatus.FAILED -> "Failed"
                                        },
                                        color = when (item.status) {
                                            DownloadStatus.COMPLETED -> DiamondProColors.Emerald
                                            DownloadStatus.DOWNLOADING -> DiamondProColors.GoldPrimary
                                            else -> Color(0xFFFCA5A5)
                                        },
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Text(
                                text = item.subtitle.ifBlank { if (item.mediaType == "series") "Series Episode" else "Movie" },
                                color = DiamondProColors.TextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            if (item.status == DownloadStatus.DOWNLOADING) {
                                LinearProgressIndicator(
                                    progress = { (item.progressPercent / 100f).coerceIn(0f, 1f) },
                                    color = DiamondProColors.GoldPrimary,
                                    trackColor = DiamondProColors.BgMidnight,
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp))
                                )
                                val speedStr = when {
                                    item.speedBytesPerSec >= 1024L * 1024L ->
                                        String.format(Locale.US, "%.1f MB/s", item.speedBytesPerSec / (1024.0 * 1024.0))
                                    item.speedBytesPerSec > 0L ->
                                        String.format(Locale.US, "%d KB/s", item.speedBytesPerSec / 1024L)
                                    else -> ""
                                }
                                val sizeStr = if (item.totalBytes > 0L) {
                                    "${formatFileSize(item.downloadedBytes)} / ${formatFileSize(item.totalBytes)}"
                                } else {
                                    "${tr("Downloading...", "Téléchargement...")} ${formatFileSize(item.downloadedBytes)}"
                                }
                                Text(
                                    text = listOfNotNull(sizeStr, speedStr.takeIf { it.isNotBlank() }).joinToString(" · "),
                                    color = DiamondProColors.TextMuted,
                                    fontSize = 11.sp
                                )
                            } else if (item.status == DownloadStatus.COMPLETED) {
                                Text(
                                    text = "${tr("Ready offline", "Prêt hors-ligne")} · ${formatFileSize(item.downloadedBytes)}",
                                    color = DiamondProColors.Emerald,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            } else if (item.errorMessage.isNotBlank()) {
                                Text(
                                    text = item.errorMessage,
                                    color = Color(0xFFFCA5A5),
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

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
