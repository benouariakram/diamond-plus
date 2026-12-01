package com.diamondplus.player.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
import com.diamondplus.player.data.local.DownloadItemEntity
import com.diamondplus.player.ui.theme.DiamondProColors
import com.diamondplus.player.ui.theme.DiamondProLogo
import java.io.File

private fun formatMegabytes(bytes: Long): String {
    if (bytes <= 0L) return "0 Mo"
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return if (mb >= 1024.0) String.format("%.2f Go", mb / 1024.0) else String.format("%.1f Mo", mb)
}

private fun formatSpeed(bytesPerSec: Long): String {
    if (bytesPerSec <= 0L) return "0.0 Mo/s"
    val mbps = bytesPerSec.toDouble() / (1024.0 * 1024.0)
    return String.format("%.2f Mo/s", mbps)
}

@Composable
fun DownloadsOfflineScreen(
    downloads: List<DownloadItemEntity>,
    onPlayOffline: (DownloadItemEntity) -> Unit,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DiamondProColors.BgMidnight)
    ) {
        // Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DiamondProColors.BgDeepPanel)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.clickable(onClick = onBack)
            ) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Retour", tint = Color.White)
                Text("Mes Téléchargements", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                DiamondProLogo(compact = true, showProBadge = true)
            }

            val completedCount = downloads.count { it.status == "COMPLETED" }
            Text(
                text = "$completedCount prêt(s) hors-ligne · ${downloads.size} total",
                color = DiamondProColors.GoldPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }

        HorizontalDivider(color = DiamondProColors.BorderSubtle)

        if (downloads.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    Icons.Rounded.DownloadForOffline,
                    contentDescription = null,
                    tint = DiamondProColors.TextMuted,
                    modifier = Modifier.size(54.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Aucun téléchargement hors-ligne",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Ouvrez n’importe quel Film ou Épisode de Série puis cliquez sur « Télécharger » pour le regarder sans connexion Internet.",
                    color = DiamondProColors.TextSecondary,
                    fontSize = 12.sp
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(downloads, key = { it.id }) { item ->
                    val isCompleted = item.status == "COMPLETED" && File(item.localFilePath).exists()
                    val isDownloading = item.status == "DOWNLOADING" || item.status == "QUEUED"
                    val isPaused = item.status == "PAUSED" || item.status == "FAILED"

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(DiamondProColors.SurfaceCard)
                            .border(
                                1.dp,
                                if (isCompleted) DiamondProColors.EmeraldBorder else DiamondProColors.BorderSubtle,
                                RoundedCornerShape(14.dp)
                            )
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        AsyncImage(
                            model = item.posterUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(64.dp)
                                .height(88.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(DiamondProColors.SurfaceElevated)
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = item.title,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.subtitle.ifBlank { if (item.mediaType == "episode") "Épisode hors-ligne" else "Film hors-ligne" },
                                color = DiamondProColors.TextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            if (!isCompleted) {
                                LinearProgressIndicator(
                                    progress = { (item.progressPercent / 100f).coerceIn(0f, 1f) },
                                    color = if (item.status == "FAILED") DiamondProColors.Crimson else DiamondProColors.GoldPrimary,
                                    trackColor = DiamondProColors.BgMidnight,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(99.dp))
                                )
                            }

                            val statusLine = when {
                                isCompleted -> "Téléchargé · ${formatMegabytes(item.downloadedBytes)} · Prêt sans Internet"
                                item.status == "DOWNLOADING" ->
                                    "${item.progressPercent}% · ${formatSpeed(item.speedBytesPerSec)} · ${formatMegabytes(item.downloadedBytes)} / ${formatMegabytes(item.totalBytes)}"
                                item.status == "QUEUED" -> "En file d’attente..."
                                item.status == "PAUSED" -> "En pause (${item.progressPercent}% · ${formatMegabytes(item.downloadedBytes)})"
                                else -> "Erreur de téléchargement — Cliquez sur Reprendre"
                            }
                            Text(
                                text = statusLine,
                                color = when {
                                    isCompleted -> DiamondProColors.Emerald
                                    item.status == "FAILED" -> Color(0xFFFCA5A5)
                                    else -> DiamondProColors.GoldPrimary
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (isCompleted) {
                                Button(
                                    onClick = { onPlayOffline(item) },
                                    colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xFF14110B), modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Regarder", color = Color(0xFF14110B), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            } else if (isDownloading) {
                                Button(
                                    onClick = { onPause(item.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F2433))
                                ) {
                                    Icon(Icons.Rounded.Pause, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Pause", color = Color.White, fontSize = 12.sp)
                                }
                            } else if (isPaused) {
                                Button(
                                    onClick = { onResume(item.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xFF14110B), modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reprendre", color = Color(0xFF14110B), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }

                            IconButton(onClick = { onDelete(item.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Supprimer", tint = DiamondProColors.Crimson)
                            }
                        }
                    }
                }
            }
        }
    }
}
