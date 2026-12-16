package com.diamondplus.player.ui.screens

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.diamondplus.player.BuildConfig
import com.diamondplus.player.R
import com.diamondplus.player.core.identity.DeviceCredentials
import com.diamondplus.player.data.local.SavedPlaylistConfig
import com.diamondplus.player.data.local.WatchProgressEntity
import com.diamondplus.player.data.remote.DiamondCloudSyncService
import com.diamondplus.player.ui.theme.*

// ============================================================================
// SCREEN 1: SPLIT-SCREEN SETUP LOADER ("Setting things up")
// ============================================================================
@Composable
fun SettingUpSplitScreen(
    credentials: DeviceCredentials,
    planLabel: String,
    activePlaylistName: String?,
    progressPercent: Int,
    currentStepIndex: Int
) {
    val isCompact = rememberDeviceLayoutClass() == DeviceLayoutClass.COMPACT_PORTRAIT
    val isShortHeight = rememberIsShortHeightPhone()
    val steps = listOf(
        tr("Verifying Device Access", "Vérification de l'appareil"),
        tr("Authenticating Playlist", "Authentification de la playlist"),
        tr("Loading Live TV", "Chargement Live TV"),
        tr("Loading Movies", "Chargement des Films"),
        tr("Loading Series", "Chargement des Séries")
    )

    val midnightBrandPane: @Composable (Modifier) -> Unit = { modifier ->
        Column(
            modifier = modifier
                .background(DiamondProColors.BgMidnight)
                .padding(horizontal = if (isCompact) 18.dp else 28.dp, vertical = if (isCompact) 20.dp else 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (isCompact) 16.dp else 20.dp, Alignment.CenterVertically)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DiamondProLogo(compact = isCompact, showProBadge = true)
                Text(
                    text = tr("Watch anywhere · anytime · any device", "Regardez partout · à tout moment · sur tous vos appareils"),
                    color = DiamondProColors.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            DeviceAccessCard(
                credentials = credentials,
                planLabel = planLabel,
                activePlaylistName = activePlaylistName ?: tr("Loading playlist...", "Chargement de la playlist...")
            )
        }
    }

    val goldProgressPane: @Composable (Modifier) -> Unit = { modifier ->
        Column(
            modifier = modifier
                .background(DiamondProColors.GoldPanelBrush)
                .padding(horizontal = if (isCompact) 18.dp else 36.dp, vertical = if (isCompact) 22.dp else 28.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = tr("Setting things up", "Configuration en cours"),
                color = Color.White,
                fontSize = if (isCompact) 24.sp else 30.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = tr("Connecting to server...", "Connexion au serveur..."),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )

            Spacer(Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color.White.copy(alpha = 0.25f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth((progressPercent / 100f).coerceIn(0.05f, 1f))
                            .clip(RoundedCornerShape(99.dp))
                            .background(Color.White)
                    )
                }
                Text(
                    text = "$progressPercent%",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Spacer(Modifier.height(22.dp))

            // Dark Floating Checklist Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(DiamondProColors.BgMidnight)
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                steps.forEachIndexed { index, stepTitle ->
                    val isDone = index < currentStepIndex
                    val isCurrent = index == currentStepIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            when {
                                isDone -> Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = DiamondProColors.Emerald,
                                    modifier = Modifier.size(18.dp)
                                )
                                isCurrent -> CircularProgressIndicator(
                                    color = DiamondProColors.GoldPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                else -> Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .border(1.5.dp, DiamondProColors.TextMuted, CircleShape)
                                )
                            }
                            Text(
                                text = stepTitle,
                                color = when {
                                    isDone -> DiamondProColors.Emerald
                                    isCurrent -> Color.White
                                    else -> DiamondProColors.TextMuted
                                },
                                fontSize = 13.sp,
                                fontWeight = if (isDone || isCurrent) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }

                        if (isDone) {
                            Text(tr("Done", "Terminé"), color = DiamondProColors.Emerald, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        } else if (isCurrent) {
                            Text(tr("Loading...", "Chargement..."), color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                        }
                    }
                    if (index < steps.lastIndex) {
                        HorizontalDivider(color = DiamondProColors.BorderSubtle.copy(alpha = 0.6f))
                    }
                }
            }
        }
    }

    if (isCompact) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(DiamondProColors.BgMidnight)
                .verticalScroll(rememberScrollState())
        ) {
            midnightBrandPane(Modifier.fillMaxWidth())
            goldProgressPane(Modifier.fillMaxWidth())
        }
    } else {
        Row(modifier = Modifier.fillMaxSize()) {
            midnightBrandPane(
                Modifier
                    .weight(0.43f)
                    .fillMaxHeight()
                    .then(if (isShortHeight) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            )
            goldProgressPane(
                Modifier
                    .weight(0.57f)
                    .fillMaxHeight()
                    .then(if (isShortHeight) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            )
        }
    }
}

@Composable
fun DeviceAccessCard(
    credentials: DeviceCredentials,
    planLabel: String,
    activePlaylistName: String? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(DiamondProColors.SurfaceCard)
            .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(16.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = tr("DEVICE ACCESS", "ACCÈS APPAREIL"),
                color = DiamondProColors.GoldPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(99.dp))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(tr("VERIFIED", "VÉRIFIÉ"), color = DiamondProColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(tr("MAC Address", "Adresse MAC"), color = DiamondProColors.TextSecondary, fontSize = 12.sp)
            Text(credentials.macAddress, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(tr("Access Key", "Clé d'accès"), color = DiamondProColors.TextSecondary, fontSize = 12.sp)
            Text(credentials.deviceKey, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(tr("Plan", "Offre"), color = DiamondProColors.TextSecondary, fontSize = 12.sp)
            Text(planLabel, color = DiamondProColors.GoldPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }

        if (activePlaylistName != null) {
            HorizontalDivider(color = DiamondProColors.BorderSubtle)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tr("ACTIVE PLAYLIST", "PLAYLIST ACTIVE"), color = DiamondProColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text(activePlaylistName, color = DiamondProColors.TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// ============================================================================
// SCREEN 2: HOME BROWSE HUB (Slim Left Rail + Top Status Bar + 3 Artwork Cards)
// ============================================================================
@Composable
fun HomeBrowseScreen(
    credentials: DeviceCredentials,
    activePlaylist: SavedPlaylistConfig?,
    remainingDaysStatusLabel: String,
    isLifetime: Boolean,
    downloadsCount: Int,
    recordingsCount: Int = 0,
    continueWatching: List<WatchProgressEntity>,
    loadStatusMessage: String?,
    onOpenDeviceUpgrade: () -> Unit,
    onReload: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAccountInfo: () -> Unit = {},
    onOpenPlaylists: () -> Unit,
    onOpenMultiScreen: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenRecordings: () -> Unit = {},
    onOpenLiveTv: () -> Unit,
    onOpenSports: () -> Unit = {},
    onOpenMovies: () -> Unit,
    onOpenSeries: () -> Unit,
    onOpenSearch: () -> Unit = {},
    onResumeWatch: (WatchProgressEntity) -> Unit
) {
    val context = LocalContext.current
    val layoutClass = rememberDeviceLayoutClass()
    val isCompact = layoutClass == DeviceLayoutClass.COMPACT_PORTRAIT
    val isShortHeight = rememberIsShortHeightPhone()
    val isExpired = remainingDaysStatusLabel.equals("Expiré", ignoreCase = true) ||
        remainingDaysStatusLabel.equals("Expired", ignoreCase = true)
    var showExitDialog by remember { mutableStateOf(false) }

    BackHandler {
        showExitDialog = true
    }

    val continueWatchingSection: @Composable () -> Unit = {
        if (continueWatching.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = tr("CONTINUE WATCHING", "REPRENDRE LA LECTURE"),
                color = DiamondProColors.GoldPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp
            )
            Spacer(Modifier.height(6.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().height(72.dp)
            ) {
                items(continueWatching, key = { it.contentId }) { item ->
                    val fraction = if (item.durationMs > 0L) {
                        (item.positionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0.04f, 1f)
                    } else 0.1f
                    Row(
                        modifier = Modifier
                            .width(235.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(12.dp))
                            .background(DiamondProColors.SurfaceCard)
                            .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(12.dp))
                            .tvFocusableClickable(shape = RoundedCornerShape(12.dp)) { onResumeWatch(item) }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(42.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(8.dp))
                                .background(DiamondProColors.BgMidnight),
                            contentAlignment = Alignment.Center
                        ) {
                            if (item.posterUrl.isNotBlank()) {
                                AsyncImage(
                                    model = item.posterUrl,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = DiamondProColors.GoldPrimary)
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = item.title,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val resumeMin = item.positionMs / 60000L
                            val resumeFallback = tr("Resume at $resumeMin min", "Reprendre à $resumeMin min")
                            Text(
                                text = item.subtitle.ifBlank { resumeFallback },
                                color = DiamondProColors.TextSecondary,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(DiamondProColors.BgMidnight)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(fraction)
                                        .background(DiamondProColors.GoldPrimary)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (isCompact) {
        // MOBILE PORTRAIT HOME LAYOUT
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(DiamondProColors.BgMidnight)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DiamondProLogo(compact = true, showProBadge = false, showText = false)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!isLifetime) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(DiamondProColors.CrimsonDark)
                                    .tvFocusableClickable(shape = RoundedCornerShape(99.dp), onClick = onOpenDeviceUpgrade)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(tr("Upgrade", "Activer"), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(DiamondProColors.SurfaceCard)
                                .border(1.dp, DiamondProColors.NeonCyan.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                                .tvFocusableClickable(shape = RoundedCornerShape(10.dp), onClick = onOpenSearch),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = tr("Search", "Rechercher"), tint = DiamondProColors.NeonCyan, modifier = Modifier.size(17.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Transparent)
                                .border(1.dp, DiamondProColors.GoldBorder, RoundedCornerShape(10.dp))
                                .tvFocusableClickable(shape = RoundedCornerShape(10.dp), onClick = onReload),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = tr("Refresh", "Actualiser"), tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(17.dp))
                        }
                    }
                }

                // Active Status Card (Clean: displays ONLY remaining days before expiration, no channel/movie/series counts)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(DiamondProColors.SurfaceCard)
                        .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                        .tvFocusableClickable(shape = RoundedCornerShape(14.dp), onClick = onOpenPlaylists)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(DiamondProColors.BgMidnight)
                                .border(1.dp, DiamondProColors.BorderLight, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = activePlaylist?.name ?: tr("No playlist", "Aucune playlist"),
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 19.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (isExpired) DiamondProColors.Crimson else DiamondProColors.Emerald)
                                )
                                Text(
                                    text = remainingDaysStatusLabel,
                                    color = if (isExpired) Color(0xFFFCA5A5) else DiamondProColors.Emerald,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Playlists",
                        tint = DiamondProColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                if (!loadStatusMessage.isNullOrBlank()) {
                    val isErr = loadStatusMessage.startsWith("Error", ignoreCase = true) ||
                        loadStatusMessage.startsWith("Erreur", ignoreCase = true)
                    Text(
                        text = loadStatusMessage,
                        color = if (isErr) Color(0xFFFCA5A5) else DiamondProColors.GoldPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 15.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = tr("EXPLORE", "EXPLORER"),
                    color = DiamondProColors.TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp
                )

                // Stacked Hero Cards for Portrait Phone (no channel/movie/series counts)
                BrowseHeroArtworkCard(
                    title = "Live TV",
                    subtitle = tr("Live Channels", "Chaînes en direct"),
                    drawableResId = R.drawable.card_live_tv,
                    onClick = onOpenLiveTv,
                    modifier = Modifier.fillMaxWidth().height(134.dp)
                )
                BrowseHeroArtworkCard(
                    title = tr("Movies (VOD)", "Films (VOD)"),
                    subtitle = tr("New Releases & Hits", "Nouveautés & Hits"),
                    drawableResId = R.drawable.card_movies,
                    onClick = onOpenMovies,
                    modifier = Modifier.fillMaxWidth().height(134.dp)
                )
                BrowseHeroArtworkCard(
                    title = tr("Series", "Séries"),
                    subtitle = tr("Seasons & Episodes", "Saisons & Épisodes"),
                    drawableResId = R.drawable.card_series,
                    onClick = onOpenSeries,
                    modifier = Modifier.fillMaxWidth().height(134.dp)
                )

                continueWatchingSection()
            }

            // Bottom Navigation Bar for Portrait Mobile
            val navItems = LocalAppearancePrefs.current.bottomBarItems
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DiamondProColors.BgDeepPanel)
                    .border(BorderStroke(1.dp, DiamondProColors.BorderSubtle))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (!isLifetime) {
                    RailNavItem(icon = Icons.Rounded.Tv, label = tr("Activate", "Activer"), onClick = onOpenDeviceUpgrade, modifier = Modifier.width(68.dp))
                }
                if ("sports" in navItems) {
                    RailNavItem(icon = Icons.Rounded.SportsSoccer, label = tr("Sports", "Sports"), onClick = onOpenSports, modifier = Modifier.width(64.dp))
                }
                if ("multi_screen" in navItems) {
                    RailNavItem(icon = Icons.Rounded.GridView, label = "Multi", onClick = onOpenMultiScreen, modifier = Modifier.width(64.dp))
                }
                if ("recordings" in navItems) {
                    RailNavItem(icon = Icons.Rounded.RadioButtonChecked, label = tr("Recordings", "Enreg."), badgeCount = recordingsCount, onClick = onOpenRecordings, modifier = Modifier.width(64.dp))
                }
                if ("downloads" in navItems) {
                    RailNavItem(icon = Icons.Rounded.DownloadForOffline, label = tr("Downloads", "Téléch."), badgeCount = downloadsCount, onClick = onOpenDownloads, modifier = Modifier.width(64.dp))
                }
                RailNavItem(icon = Icons.Rounded.Menu, label = tr("Playlists", "Playlists"), onClick = onOpenPlaylists, modifier = Modifier.width(64.dp))
                RailNavItem(icon = Icons.Rounded.AccountCircle, label = tr("Account Info", "Compte"), onClick = onOpenAccountInfo, modifier = Modifier.width(72.dp))
                RailNavItem(icon = Icons.Rounded.Settings, label = tr("Settings", "Réglages"), onClick = onOpenSettings, modifier = Modifier.width(66.dp))
            }
        }
    } else {
        // TABLET / LANDSCAPE PHONE / ANDROID TV / FIRE TV LAYOUT (Inspired by Reference Screenshot 2)
        val navItems = LocalAppearancePrefs.current.bottomBarItems
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(DiamondProColors.BgMidnight)
        ) {
            // Slim Left Navigation Rail
            Column(
                modifier = Modifier
                    .width(if (isShortHeight) 88.dp else 108.dp)
                    .fillMaxHeight()
                    .background(DiamondProColors.BgDeepPanel)
                    .border(BorderStroke(1.dp, DiamondProColors.BorderSubtle.copy(alpha = 0.5f)))
                    .padding(horizontal = if (isShortHeight) 8.dp else 10.dp, vertical = if (isShortHeight) 8.dp else 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (isShortHeight) 6.dp else 10.dp)
            ) {
                DiamondProLogo(compact = true, showProBadge = false, showText = false)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(DiamondProColors.SurfaceCard)
                        .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(16.dp))
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (!isLifetime) {
                        RailNavItem(icon = Icons.Rounded.Tv, label = tr("Activate", "Activer"), onClick = onOpenDeviceUpgrade)
                        HorizontalDivider(color = DiamondProColors.BorderSubtle.copy(alpha = 0.7f))
                    }
                    RailNavItem(icon = Icons.Rounded.Search, label = tr("Search", "Rechercher"), onClick = onOpenSearch)
                    HorizontalDivider(color = DiamondProColors.BorderSubtle.copy(alpha = 0.7f))
                    RailNavItem(icon = Icons.Rounded.Refresh, label = tr("Refresh", "Actualiser"), onClick = onReload)
                    HorizontalDivider(color = DiamondProColors.BorderSubtle.copy(alpha = 0.7f))
                    if ("sports" in navItems) {
                        RailNavItem(icon = Icons.Rounded.SportsSoccer, label = tr("Sports", "Sports"), onClick = onOpenSports)
                        HorizontalDivider(color = DiamondProColors.BorderSubtle.copy(alpha = 0.7f))
                    }
                    if ("multi_screen" in navItems) {
                        RailNavItem(icon = Icons.Rounded.GridView, label = tr("Multi-Screen", "Multi-Écran"), onClick = onOpenMultiScreen)
                        HorizontalDivider(color = DiamondProColors.BorderSubtle.copy(alpha = 0.7f))
                    }
                    if ("recordings" in navItems) {
                        RailNavItem(
                            icon = Icons.Rounded.RadioButtonChecked,
                            label = tr("Recordings", "Enreg."),
                            badgeCount = recordingsCount,
                            onClick = onOpenRecordings
                        )
                        HorizontalDivider(color = DiamondProColors.BorderSubtle.copy(alpha = 0.7f))
                    }
                    if ("downloads" in navItems) {
                        RailNavItem(
                            icon = Icons.Rounded.DownloadForOffline,
                            label = tr("Downloads", "Téléch."),
                            badgeCount = downloadsCount,
                            onClick = onOpenDownloads
                        )
                        HorizontalDivider(color = DiamondProColors.BorderSubtle.copy(alpha = 0.7f))
                    }
                    RailNavItem(icon = Icons.Rounded.Menu, label = tr("Playlists", "Playlists"), onClick = onOpenPlaylists)
                    HorizontalDivider(color = DiamondProColors.BorderSubtle.copy(alpha = 0.7f))
                    RailNavItem(icon = Icons.Rounded.AccountCircle, label = tr("Account Info", "Mon Compte"), onClick = onOpenAccountInfo)
                    HorizontalDivider(color = DiamondProColors.BorderSubtle.copy(alpha = 0.7f))
                    RailNavItem(icon = Icons.Rounded.Settings, label = tr("Settings", "Paramètres"), onClick = onOpenSettings)
                }

                Text(
                    text = "v${BuildConfig.VERSION_NAME}",
                    color = DiamondProColors.TextMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            // Main Right Content Area
            val useRightScroll = isShortHeight && continueWatching.isNotEmpty()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(if (useRightScroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(horizontal = if (isShortHeight) 14.dp else 20.dp, vertical = if (isShortHeight) 10.dp else 14.dp)
            ) {
                // Top Status & Actions Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Playlist Profile & Active Remaining Days Status (MAC & Key hidden on Home Page)
                    val profileShape = RoundedCornerShape(14.dp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .wrapContentWidth()
                            .widthIn(max = 340.dp)
                            .clip(profileShape)
                            .border(1.dp, DiamondProColors.GoldBorder, profileShape)
                            .tvFocusableClickable(
                                shape = profileShape,
                                focusedScale = 1.02f,
                                focusedBorderColor = DiamondProColors.NeonCyan,
                                focusedOverlayColor = Color.Transparent,
                                focusedBorderWidth = 1.5.dp,
                                showFocusGlow = false,
                                onClick = onOpenPlaylists
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (isShortHeight) 36.dp else 40.dp)
                                .clip(CircleShape)
                                .background(DiamondProColors.BgMidnight)
                                .border(1.dp, DiamondProColors.BorderLight, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = activePlaylist?.name ?: tr("No playlist", "Aucune playlist"),
                                color = Color.White,
                                fontSize = if (isShortHeight) 16.sp else 18.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (isExpired) DiamondProColors.Crimson else DiamondProColors.Emerald)
                                )
                                Text(
                                    text = remainingDaysStatusLabel,
                                    color = if (isExpired) Color(0xFFFCA5A5) else DiamondProColors.Emerald,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(Modifier.weight(1f))

                    // Right Quick Action Pills
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(DiamondProColors.SurfaceCard)
                                .border(1.dp, DiamondProColors.NeonCyan.copy(alpha = 0.65f), RoundedCornerShape(99.dp))
                                .tvFocusableClickable(
                                    shape = RoundedCornerShape(99.dp),
                                    focusedOverlayColor = Color.Transparent,
                                    showFocusGlow = false,
                                    onClick = onOpenSearch
                                )
                                .padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = tr("Search", "Rechercher"), tint = DiamondProColors.NeonCyan, modifier = Modifier.size(15.dp))
                            Text(tr("Search", "Rechercher"), color = DiamondProColors.NeonCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(Color.Transparent)
                                .border(1.dp, DiamondProColors.GoldBorder, RoundedCornerShape(99.dp))
                                .tvFocusableClickable(
                                    shape = RoundedCornerShape(99.dp),
                                    focusedOverlayColor = Color.Transparent,
                                    showFocusGlow = false,
                                    onClick = onReload
                                )
                                .padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = tr("Refresh", "Actualiser"), tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(15.dp))
                            Text(tr("Refresh", "Actualiser"), color = DiamondProColors.GoldPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        if (!isLifetime) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(DiamondProColors.CrimsonDark)
                                    .tvFocusableClickable(shape = RoundedCornerShape(99.dp), onClick = onOpenDeviceUpgrade)
                                    .padding(horizontal = 13.dp, vertical = 7.dp)
                            ) {
                                Text(tr("Upgrade Plan", "Activer licence"), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(Color.Transparent)
                                .border(1.dp, DiamondProColors.NeonCyan.copy(alpha = 0.75f), RoundedCornerShape(99.dp))
                                .tvFocusableClickable(
                                    shape = RoundedCornerShape(99.dp),
                                    focusedOverlayColor = Color.Transparent,
                                    showFocusGlow = false,
                                    onClick = onOpenSports
                                )
                                .padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Rounded.SportsSoccer, contentDescription = tr("Sports", "Sports"), tint = DiamondProColors.NeonCyan, modifier = Modifier.size(15.dp))
                            Text(tr("Sports", "Sports"), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(Color.Transparent)
                                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(99.dp))
                                .tvFocusableClickable(
                                    shape = RoundedCornerShape(99.dp),
                                    focusedOverlayColor = Color.Transparent,
                                    showFocusGlow = false,
                                    onClick = onOpenDownloads
                                )
                                .padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Rounded.DownloadDone, contentDescription = null, tint = DiamondProColors.Emerald, modifier = Modifier.size(15.dp))
                            Text("${tr("Downloads", "Téléch.")} ($downloadsCount)", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Spacer(Modifier.height(if (isShortHeight) 8.dp else 10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("EXPLORE", "EXPLORER"),
                        color = DiamondProColors.TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.8.sp
                    )
                    if (!loadStatusMessage.isNullOrBlank()) {
                        val isErr = loadStatusMessage.startsWith("Error", ignoreCase = true) ||
                            loadStatusMessage.startsWith("Erreur", ignoreCase = true)
                        Text(
                            text = loadStatusMessage,
                            color = if (isErr) Color(0xFFFCA5A5) else DiamondProColors.GoldPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    }
                }

                Spacer(Modifier.height(if (isShortHeight) 8.dp else 10.dp))

                // 3 Cinematic Tall Browse Cards (clean descriptive subtitles, no counts)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (useRightScroll) Modifier.height(190.dp) else Modifier.weight(1f)),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BrowseHeroArtworkCard(
                        title = tr("Live TV", "Live TV"),
                        subtitle = tr("Live Channels", "Chaînes en direct"),
                        drawableResId = R.drawable.card_live_tv,
                        onClick = onOpenLiveTv,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    BrowseHeroArtworkCard(
                        title = tr("Movies (VOD)", "Films (VOD)"),
                        subtitle = tr("New Releases & Hits", "Nouveautés & Hits"),
                        drawableResId = R.drawable.card_movies,
                        onClick = onOpenMovies,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    BrowseHeroArtworkCard(
                        title = tr("Series", "Séries"),
                        subtitle = tr("Seasons & Episodes", "Saisons & Épisodes"),
                        drawableResId = R.drawable.card_series,
                        onClick = onOpenSeries,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }

                continueWatchingSection()
            }
        }
    }

    // Exit Application Modal Dialog matching Reference Screenshot #2
    if (showExitDialog) {
        Dialog(onDismissRequest = { showExitDialog = false }) {
            ImmersiveDialogBars()
            Column(
                modifier = Modifier
                    .widthIn(max = 380.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(DiamondProColors.SurfaceCard)
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(18.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1A1210))
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(DiamondProColors.GoldTint)
                            .border(1.dp, DiamondProColors.GoldBorder.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = null,
                            tint = DiamondProColors.GoldPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = tr("Exit Application", "Quitter l'application"),
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                HorizontalDivider(color = DiamondProColors.BorderSubtle)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Text(
                        text = tr("Are you sure you want to quit?", "Voulez-vous vraiment quitter ?"),
                        color = Color(0xFFE2E8F0),
                        fontSize = 14.sp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(DiamondProColors.BgMidnight)
                                .border(1.dp, DiamondProColors.GoldBorder, RoundedCornerShape(10.dp))
                                .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) { showExitDialog = false }
                                .padding(horizontal = 20.dp, vertical = 10.dp)
                        ) {
                            Text(tr("Cancel", "Annuler"), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(DiamondProColors.Crimson)
                                .border(1.dp, Color(0xFFFCA5A5).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                .tvFocusableClickable(shape = RoundedCornerShape(10.dp), focusedBorderColor = DiamondProColors.NeonCyan) {
                                    showExitDialog = false
                                    (context as? Activity)?.finish()
                                }
                                .padding(horizontal = 20.dp, vertical = 10.dp)
                        ) {
                            Text(tr("Confirm", "Confirmer"), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RailNavItem(
    icon: ImageVector,
    label: String,
    badgeCount: Int = 0,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .tvFocusableClickable(
                shape = RoundedCornerShape(12.dp),
                focusedScale = 1.03f,
                focusedBorderWidth = 2.5.dp,
                focusedBorderColor = DiamondProColors.NeonCyan,
                onClick = onClick
            )
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (focused) DiamondProColors.GoldPrimary else Color.White,
                modifier = Modifier.size(19.dp)
            )
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .offset(x = 8.dp, y = (-4).dp)
                        .clip(CircleShape)
                        .background(DiamondProColors.GoldPrimary)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else "$badgeCount",
                        color = Color(0xFF14110B),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
        Text(
            text = label,
            color = if (focused) DiamondProColors.GoldPrimary else DiamondProColors.TextSecondary,
            fontSize = 10.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun BrowseHeroArtworkCard(
    title: String,
    subtitle: String,
    drawableResId: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val cardShape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .clip(cardShape)
            .background(DiamondProColors.SurfaceCard)
            .border(
                width = 1.dp,
                color = DiamondProColors.BorderSubtle,
                shape = cardShape
            )
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .tvFocusableClickable(
                shape = cardShape,
                focusedBorderWidth = 3.5.dp,
                focusedBorderColor = DiamondProColors.NeonCyan,
                onClick = onClick
            )
    ) {
        Image(
            painter = painterResource(id = drawableResId),
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Cinematic dark vignette gradient for crisp bottom text
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Black.copy(alpha = 0.12f),
                            0.55f to Color.Black.copy(alpha = 0.25f),
                            0.85f to Color(0xD9070B14),
                            1.0f to Color(0xF5070B14)
                        )
                    )
                )
        )

        // Top-right diagonal arrow circle badge
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(14.dp)
                .size(32.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.52f))
                .border(
                    width = if (isFocused) 1.5.dp else 1.dp,
                    color = if (isFocused) DiamondProColors.NeonCyan else Color.White.copy(alpha = 0.22f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.NorthEast,
                contentDescription = null,
                tint = if (isFocused) DiamondProColors.NeonCyan else Color.White,
                modifier = Modifier.size(16.dp)
            )
        }

        // Bottom Title & Subtitle
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = subtitle,
                color = DiamondProColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // Explicit top-layer Neon Cyan focus frame directly over artwork (never clipped)
        if (isFocused) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(3.5.dp, DiamondProColors.NeonCyan, cardShape)
            )
        }
    }
}

// ============================================================================
// SCREEN 3: GET STARTED / PLAYLISTS & QR SPLIT SCREEN
// ============================================================================
@Composable
fun PlaylistsQrSplitScreen(
    credentials: DeviceCredentials,
    planLabel: String,
    playlists: List<SavedPlaylistConfig>,
    autoLoadPlaylist: Boolean,
    onToggleAutoLoad: (Boolean) -> Unit,
    onAddPlaylist: (SavedPlaylistConfig) -> Unit,
    onEditPlaylist: (SavedPlaylistConfig) -> Unit = {},
    onSelectPlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onReloadPlaylists: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler { onClose() }
    val context = LocalContext.current
    val isCompact = rememberDeviceLayoutClass() == DeviceLayoutClass.COMPACT_PORTRAIT
    val isShortHeight = rememberIsShortHeightPhone()
    val portalUrl = "${DiamondCloudSyncService.WEB_PORTAL_URL}?mac=${credentials.macAddress}&key=${credentials.deviceKey}"
    var showAddDialog by remember { mutableStateOf(false) }
    var editingPlaylist by remember { mutableStateOf<SavedPlaylistConfig?>(null) }

    val goldQrPane: @Composable (Modifier) -> Unit = { modifier ->
        Column(
            modifier = modifier
                .background(DiamondProColors.GoldPanelBrush)
                .padding(horizontal = if (isCompact) 18.dp else 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (isCompact) Arrangement.spacedBy(14.dp) else Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QrCodeBitmapCard(content = portalUrl, sizeDp = 132.dp)
                Text(
                    text = tr("Scan or visit https://diamondplus.ai.studio/playlist", "Scannez ou visitez https://diamondplus.ai.studio/playlist"),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            DeviceAccessCard(
                credentials = credentials,
                planLabel = planLabel
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(DiamondProColors.BgMidnight)
                            .tvFocusableClickable(shape = RoundedCornerShape(12.dp)) { openWebPortal(context, portalUrl) }
                            .padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("https://diamondplus.ai.studio/playlist", color = DiamondProColors.GoldPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1A1408))
                            .tvFocusableClickable(shape = RoundedCornerShape(12.dp)) { copyToClipboard(context, "Web Portal", portalUrl) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy URL", tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(17.dp))
                    }
                }
                Text(
                    text = tr("Diamond+ doesn't sell or provide playlists.", "Diamond+ ne vend ni ne fournit de playlists."),
                    color = Color(0xFF5A3B05),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }

    val darkGetStartedPane: @Composable (Modifier) -> Unit = { modifier ->
        Column(
            modifier = modifier
                .background(DiamondProColors.BgMidnight)
                .padding(horizontal = if (isCompact) 16.dp else 28.dp, vertical = 18.dp),
            verticalArrangement = if (isCompact) Arrangement.spacedBy(14.dp) else Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DiamondProLogo(compact = true, showProBadge = true)
                    CloseCircleButton(onClick = onClose)
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(tr("Get Started", "Commencer"), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                    Text(tr("Scan the QR or visit https://diamondplus.ai.studio/playlist", "Scannez le QR ou visitez https://diamondplus.ai.studio/playlist"), color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                }

                // Add Playlist + Saved Playlists List
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 96.dp, max = 148.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Dashed "+ Add Playlist" Tile
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .tvFocusableClickable(shape = RoundedCornerShape(14.dp)) { showAddDialog = true }
                            .padding(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(66.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(DiamondProColors.SurfaceCard)
                                .border(1.5.dp, DiamondProColors.BorderLight, RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = tr("Add Playlist", "Ajouter une Playlist"), tint = Color.White, modifier = Modifier.size(26.dp))
                        }
                        Text(tr("Add Playlist", "Ajouter Playlist"), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }

                    if (playlists.isEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(tr("No playlists available", "Aucune playlist disponible"), color = DiamondProColors.TextSecondary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(tr("Scan the QR or click + Add Playlist to get started", "Scannez le QR ou cliquez sur + Ajouter Playlist pour commencer"), color = DiamondProColors.TextMuted, fontSize = 12.sp)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(playlists, key = { it.id }) { pl ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (pl.isActive) DiamondProColors.GoldTint else DiamondProColors.SurfaceCard)
                                        .border(
                                            1.dp,
                                            if (pl.isActive) DiamondProColors.GoldBorder else DiamondProColors.BorderSubtle,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .tvFocusableClickable(shape = RoundedCornerShape(8.dp)) { onSelectPlaylist(pl.id) }
                                            .padding(horizontal = 6.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = pl.name,
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (pl.type == "xtream") "Xtream · ${pl.username}" else "M3U Playlist",
                                            color = if (pl.isActive) DiamondProColors.GoldPrimary else DiamondProColors.TextSecondary,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { editingPlaylist = pl },
                                        modifier = Modifier.size(32.dp).diamondFocusable(RoundedCornerShape(8.dp))
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = tr("Edit", "Modifier"),
                                            tint = DiamondProColors.NeonCyan,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeletePlaylist(pl.id) },
                                        modifier = Modifier.size(32.dp).diamondFocusable(RoundedCornerShape(8.dp))
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Delete,
                                            contentDescription = tr("Delete", "Supprimer"),
                                            tint = DiamondProColors.Crimson,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(DiamondProColors.SurfaceCard)
                        .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr("Auto load playlist", "Charger la playlist automatiquement"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Switch(
                        checked = autoLoadPlaylist,
                        onCheckedChange = onToggleAutoLoad,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = DiamondProColors.GoldPrimary,
                            uncheckedThumbColor = DiamondProColors.TextSecondary,
                            uncheckedTrackColor = DiamondProColors.SurfaceElevated
                        )
                    )
                }

                Button(
                    onClick = onReloadPlaylists,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary),
                    modifier = Modifier.fillMaxWidth().height(48.dp).diamondFocusable(RoundedCornerShape(14.dp))
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color(0xFF14110B), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Reload Playlists", "Recharger les Playlists"), color = Color(0xFF14110B), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }

    if (isCompact) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(DiamondProColors.BgMidnight)
                .verticalScroll(rememberScrollState())
        ) {
            darkGetStartedPane(Modifier.fillMaxWidth())
            goldQrPane(Modifier.fillMaxWidth())
        }
    } else {
        Row(modifier = Modifier.fillMaxSize()) {
            goldQrPane(
                Modifier
                    .weight(0.43f)
                    .fillMaxHeight()
                    .then(if (isShortHeight) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            )
            darkGetStartedPane(
                Modifier
                    .weight(0.57f)
                    .fillMaxHeight()
                    .then(if (isShortHeight) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            )
        }
    }

    if (showAddDialog || editingPlaylist != null) {
        val editing = editingPlaylist
        AddPlaylistDialog(
            initialPlaylist = editing,
            onDismiss = {
                showAddDialog = false
                editingPlaylist = null
            },
            onSave = { config ->
                if (editing != null) {
                    onEditPlaylist(config)
                    editingPlaylist = null
                } else {
                    onAddPlaylist(config)
                    showAddDialog = false
                }
            }
        )
    }
}

@Composable
private fun AddPlaylistDialog(
    initialPlaylist: SavedPlaylistConfig? = null,
    onDismiss: () -> Unit,
    onSave: (SavedPlaylistConfig) -> Unit
) {
    val context = LocalContext.current
    val appLanguage = LocalAppLanguage.current
    val isEditing = initialPlaylist != null
    var type by remember(initialPlaylist?.id) {
        mutableStateOf(
            if (initialPlaylist?.type.equals("xtream", ignoreCase = true)) "xtream" else "m3u"
        )
    }
    var name by remember(initialPlaylist?.id) { mutableStateOf(initialPlaylist?.name.orEmpty()) }
    var m3uUrl by remember(initialPlaylist?.id) { mutableStateOf(initialPlaylist?.m3uUrl.orEmpty()) }
    var epgUrl by remember(initialPlaylist?.id) { mutableStateOf(initialPlaylist?.epgUrl.orEmpty()) }
    var serverUrl by remember(initialPlaylist?.id) { mutableStateOf(initialPlaylist?.serverUrl.orEmpty()) }
    var username by remember(initialPlaylist?.id) { mutableStateOf(initialPlaylist?.username.orEmpty()) }
    var password by remember(initialPlaylist?.id) { mutableStateOf(initialPlaylist?.password.orEmpty()) }
    var showPassword by remember(initialPlaylist?.id) { mutableStateOf(isEditing) }

    fun withHttpScheme(raw: String): String {
        val cleaned = raw.trim()
        if (cleaned.isBlank()) return ""
        return if (cleaned.startsWith("http://", ignoreCase = true) ||
            cleaned.startsWith("https://", ignoreCase = true)
        ) {
            cleaned
        } else {
            "http://$cleaned"
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedBorderColor = DiamondProColors.NeonCyan,
        unfocusedBorderColor = DiamondProColors.BorderLight,
        focusedLabelColor = DiamondProColors.NeonCyan,
        unfocusedLabelColor = DiamondProColors.TextSecondary,
        cursorColor = DiamondProColors.NeonCyan
    )

    Dialog(onDismissRequest = onDismiss) {
        ImmersiveDialogBars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(DiamondProColors.SurfaceCard)
                .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(18.dp))
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (isEditing) tr("Edit Playlist", "Modifier la Playlist") else tr("Add Playlist", "Ajouter une Playlist"),
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                CloseCircleButton(onClick = onDismiss)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("m3u" to tr("M3U / M3U8 Link", "Lien M3U / M3U8"), "xtream" to "Xtream Codes").forEach { (id, label) ->
                    val active = type == id
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) DiamondProColors.GoldTint else DiamondProColors.BgMidnight)
                            .border(1.dp, if (active) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
                            .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) { type = id }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (active) DiamondProColors.GoldPrimary else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(tr("Playlist Name", "Nom de la playlist")) },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            if (type == "m3u") {
                OutlinedTextField(
                    value = m3uUrl,
                    onValueChange = { m3uUrl = it },
                    label = { Text(tr("M3U / M3U8 URL (http://...)", "URL M3U / M3U8 (http://...)")) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = epgUrl,
                    onValueChange = { epgUrl = it },
                    label = { Text(tr("XMLTV EPG URL (optional)", "URL EPG XMLTV (optionnelle)")) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text(tr("Host / Server URL (http://host:port)", "Hôte / URL Serveur (http://host:port)")) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(tr("Username", "Identifiant")) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(tr("Password", "Mot de passe")) },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(
                            onClick = { showPassword = !showPassword },
                            modifier = Modifier.size(30.dp).diamondFocusable(RoundedCornerShape(8.dp))
                        ) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = tr("Show/Hide password", "Afficher/Masquer"),
                                tint = DiamondProColors.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.diamondFocusable(RoundedCornerShape(10.dp))
                ) {
                    Text(tr("Cancel", "Annuler"), color = DiamondProColors.TextSecondary)
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        val safeName = name.trim().ifBlank { if (type == "m3u") "My M3U Playlist" else "Xtream Server" }
                        val normalizedM3u = withHttpScheme(m3uUrl)
                        val normalizedEpg = withHttpScheme(epgUrl)
                        val normalizedServer = withHttpScheme(serverUrl)
                        val valid = if (type == "m3u") {
                            normalizedM3u.isNotBlank() && normalizedM3u.contains(".")
                        } else {
                            normalizedServer.isNotBlank() && normalizedServer.contains(".") && username.isNotBlank()
                        }
                        if (valid) {
                            onSave(
                                SavedPlaylistConfig(
                                    id = initialPlaylist?.id ?: "pl_${System.currentTimeMillis()}",
                                    name = safeName,
                                    type = type,
                                    m3uUrl = if (type == "m3u") normalizedM3u else "",
                                    epgUrl = if (type == "m3u") normalizedEpg else "",
                                    serverUrl = if (type == "xtream") normalizedServer else "",
                                    username = if (type == "xtream") username.trim() else "",
                                    password = if (type == "xtream") password.trim() else "",
                                    isActive = initialPlaylist?.isActive ?: true
                                )
                            )
                        } else {
                            Toast.makeText(
                                context,
                                if (type == "m3u") {
                                    trLang(
                                        appLanguage,
                                        "Please enter a valid M3U URL.",
                                        "Veuillez saisir une URL M3U valide."
                                    )
                                } else {
                                    trLang(
                                        appLanguage,
                                        "Please enter Xtream server URL and username.",
                                        "Veuillez saisir l'URL serveur et l'identifiant Xtream."
                                    )
                                },
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary),
                    modifier = Modifier.diamondFocusable(RoundedCornerShape(10.dp))
                ) {
                    Text(tr("Save", "Enregistrer"), color = Color(0xFF14110B), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ============================================================================
// SCREEN 4: ACTIVATE / UPGRADE PLAN SCREEN ("Activate Diamond+")
// ============================================================================
@Composable
fun UpgradeActivateScreen(
    credentials: DeviceCredentials,
    isExpiredLocked: Boolean = false,
    onCheckAgain: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler {
        if (!isExpiredLocked) {
            onClose()
        }
    }
    val context = LocalContext.current
    val isCompact = rememberDeviceLayoutClass() == DeviceLayoutClass.COMPACT_PORTRAIT
    val isShortHeight = rememberIsShortHeightPhone()
    var selectedPlan by remember { mutableStateOf("lifetime") }
    var showContinueDialog by remember { mutableStateOf(false) }

    val planParam = if (selectedPlan == "yearly") "yearly" else "lifetime"
    val activateUrl = "${DiamondCloudSyncService.WEB_PORTAL_URL}?mac=${credentials.macAddress}&key=${credentials.deviceKey}&plan=$planParam"

    val slateText = Color(0xFF8E99AD)
    val hairlineBorder = Color(0xFF1A2333)
    val amberAccent = Color(0xFFF59E0B)

    val leftInfoPane: @Composable (Modifier) -> Unit = { modifier ->
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            Text(
                text = if (isExpiredLocked) {
                    tr("Your access has expired", "Votre accès a expiré")
                } else {
                    tr("Activate Diamond+", "Activer Diamond+")
                },
                color = Color.White,
                fontSize = if (isCompact) 24.sp else 27.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 32.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = tr("Per-device access. Not a subscription.", "Accès par appareil. Pas un abonnement."),
                color = slateText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Normal
            )

            Spacer(Modifier.height(22.dp))

            Text(
                text = tr("Linked to this device", "Lié à cet appareil"),
                color = DiamondProColors.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )

            Spacer(Modifier.height(8.dp))

            // MAC Address Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("MAC Address", "Adresse MAC"),
                        color = slateText,
                        fontSize = 12.sp,
                        modifier = Modifier.width(106.dp)
                    )
                    Text(
                        text = credentials.macAddress,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
                IconButton(
                    onClick = { copyToClipboard(context, "MAC Address", credentials.macAddress) },
                    modifier = Modifier
                        .size(28.dp)
                        .diamondFocusable(
                            shape = RoundedCornerShape(6.dp),
                            focusedOverlayColor = Color.Transparent,
                            showFocusGlow = false
                        )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy MAC",
                        tint = slateText,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            HorizontalDivider(color = hairlineBorder, thickness = 1.dp)

            // Device Key Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("Device Key", "Clé d'appareil"),
                        color = slateText,
                        fontSize = 12.sp,
                        modifier = Modifier.width(106.dp)
                    )
                    Text(
                        text = credentials.deviceKey,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
                IconButton(
                    onClick = { copyToClipboard(context, "Device Key", credentials.deviceKey) },
                    modifier = Modifier
                        .size(28.dp)
                        .diamondFocusable(
                            shape = RoundedCornerShape(6.dp),
                            focusedOverlayColor = Color.Transparent,
                            showFocusGlow = false
                        )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy Device Key",
                        tint = slateText,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            HorizontalDivider(color = hairlineBorder, thickness = 1.dp)

            Spacer(Modifier.height(14.dp))

            // Website link row
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .tvFocusableClickable(
                        shape = RoundedCornerShape(6.dp),
                        focusedOverlayColor = Color.Transparent,
                        showFocusGlow = false,
                        onClick = { openWebPortal(context, activateUrl) }
                    )
                    .padding(vertical = 3.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tr("Check our website ", "Visitez notre site web "),
                    color = slateText,
                    fontSize = 12.sp
                )
                Text(
                    text = DiamondCloudSyncService.WEB_PORTAL_DISPLAY,
                    color = amberAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(10.dp))

            // Underlined check again action
            Text(
                text = tr("Already activated? Check again", "Déjà activé ? Vérifier à nouveau"),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .tvFocusableClickable(
                        shape = RoundedCornerShape(6.dp),
                        focusedOverlayColor = Color.Transparent,
                        showFocusGlow = false,
                        onClick = onCheckAgain
                    )
                    .padding(vertical = 4.dp, horizontal = 2.dp)
            )
        }
    }

    val rightPlansPane: @Composable (Modifier) -> Unit = { modifier ->
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PlanChoiceCard(
                title = tr("1 Year", "1 An"),
                subtitle = tr("12 months of full access", "12 mois d'accès complet"),
                price = "4,00 $",
                selected = selectedPlan == "yearly",
                accentColor = amberAccent,
                onClick = { selectedPlan = "yearly" },
                modifier = Modifier.fillMaxWidth()
            )

            PlanChoiceCard(
                title = tr("Lifetime", "À vie"),
                subtitle = tr("One-time, permanent access", "Accès permanent en un seul paiement"),
                price = "10,00 $",
                selected = selectedPlan == "lifetime",
                accentColor = amberAccent,
                onClick = { selectedPlan = "lifetime" },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(2.dp))

            Button(
                onClick = { showContinueDialog = true },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = amberAccent,
                    contentColor = Color(0xFF111318)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .diamondFocusable(
                        shape = RoundedCornerShape(10.dp),
                        focusedOverlayColor = Color.Transparent,
                        showFocusGlow = false
                    )
            ) {
                Text(
                    text = if (selectedPlan == "yearly") {
                        tr("Continue with 1 Year", "Continuer avec 1 An")
                    } else {
                        tr("Continue with Lifetime", "Continuer avec À vie")
                    },
                    color = Color(0xFF111318),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = tr("One payment. No automatic renewal.", "Un seul paiement. Aucun renouvellement automatique."),
                color = DiamondProColors.TextMuted,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DiamondProColors.BgMidnight)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isCompact) 18.dp else 36.dp, vertical = if (isShortHeight) 10.dp else 20.dp)
                .then(if (isCompact || isShortHeight) Modifier.verticalScroll(rememberScrollState()) else Modifier),
            verticalArrangement = if (isCompact || isShortHeight) Arrangement.spacedBy(18.dp) else Arrangement.SpaceBetween
        ) {
            // Top bar: Minimal logo on top-left; Close button only when not locked by expiration
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DiamondProLogo(compact = true, showProBadge = false)
                if (!isExpiredLocked) {
                    CloseCircleButton(onClick = onClose)
                }
            }

            // Center 2-column split matching minimalist reference layout
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isCompact || isShortHeight) Modifier else Modifier.weight(1f)),
                contentAlignment = Alignment.Center
            ) {
                if (isCompact) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        leftInfoPane(Modifier.fillMaxWidth())
                        HorizontalDivider(color = hairlineBorder, thickness = 1.dp)
                        rightPlansPane(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 880.dp)
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(36.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        leftInfoPane(Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(250.dp)
                                .background(hairlineBorder)
                        )
                        rightPlansPane(Modifier.weight(1f))
                    }
                }
            }

            // Bottom subtle footer
            Text(
                text = tr(
                    "Diamond+ does not sell playlists. Activation only unlocks the player app on this device.",
                    "Diamond+ ne vend pas de playlists. L'activation débloque uniquement l'application sur cet appareil."
                ),
                color = DiamondProColors.TextMuted,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 2.dp)
            )
        }
    }

    // QR Code & Portal Checkout Dialog when user taps "Continue with ..."
    if (showContinueDialog) {
        val selectedLabel = if (selectedPlan == "yearly") {
            tr("1 Year — 4,00 $", "1 An — 4,00 $")
        } else {
            tr("Lifetime — 10,00 $", "À vie — 10,00 $")
        }
        Dialog(onDismissRequest = { showContinueDialog = false }) {
            ImmersiveDialogBars()
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF0C1220),
                border = BorderStroke(1.dp, DiamondProColors.BorderLight),
                modifier = Modifier.widthIn(max = 460.dp)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = tr("Activate $selectedLabel", "Activer $selectedLabel"),
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = tr(
                            "Scan this QR code with your phone or open the website below with your MAC & Device Key.",
                            "Scannez ce QR code avec votre téléphone ou ouvrez le site ci-dessous avec votre MAC et Clé d'appareil."
                        ),
                        color = slateText,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )

                    QrCodeBitmapCard(content = activateUrl, sizeDp = 148.dp)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF11192B))
                            .border(1.dp, hairlineBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("MAC", color = DiamondProColors.TextMuted, fontSize = 10.sp)
                            Text(credentials.macAddress, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Device Key", color = DiamondProColors.TextMuted, fontSize = 10.sp)
                            Text(credentials.deviceKey, color = amberAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                    }

                    Button(
                        onClick = { openWebPortal(context, activateUrl) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = amberAccent, contentColor = Color(0xFF111318)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .diamondFocusable(RoundedCornerShape(10.dp), focusedOverlayColor = Color.Transparent, showFocusGlow = false)
                    ) {
                        Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = DiamondCloudSyncService.WEB_PORTAL_DISPLAY,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showContinueDialog = false },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, DiamondProColors.BorderLight),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Transparent),
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .diamondFocusable(RoundedCornerShape(10.dp), focusedOverlayColor = Color.Transparent, showFocusGlow = false)
                        ) {
                            Text(tr("Close", "Fermer"), color = slateText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = {
                                showContinueDialog = false
                                onCheckAgain()
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, amberAccent),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Transparent),
                            modifier = Modifier
                                .weight(1.3f)
                                .height(40.dp)
                                .diamondFocusable(RoundedCornerShape(10.dp), focusedOverlayColor = Color.Transparent, showFocusGlow = false)
                        ) {
                            Text(tr("Check again", "Vérifier"), color = amberAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanChoiceCard(
    title: String,
    subtitle: String,
    price: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardFill = if (selected) Color(0xFF101726) else Color(0xFF0C121F)
    val borderColor = if (selected) accentColor else Color(0xFF1E293B)

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(cardFill)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(10.dp)
            )
            .tvFocusableClickable(
                shape = RoundedCornerShape(10.dp),
                focusedOverlayColor = Color.Transparent,
                showFocusGlow = false,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Custom radio indicator matching screenshot
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .border(
                        width = if (selected) 1.5.dp else 1.25.dp,
                        color = if (selected) accentColor else Color(0xFF475569),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    color = Color(0xFF8E99AD),
                    fontSize = 11.sp
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Text(
            text = price,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}
