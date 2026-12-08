package com.diamondplus.player.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.diamondplus.player.core.identity.DeviceCredentials
import com.diamondplus.player.data.local.PlayerLocalSettings
import com.diamondplus.player.data.local.SavedPlaylistConfig
import com.diamondplus.player.data.remote.DiamondCloudSyncService
import com.diamondplus.player.data.remote.XtreamServerAccountInfo
import com.diamondplus.player.ui.theme.*
import kotlinx.coroutines.launch
import java.time.ZoneId

private enum class SettingsTab(val titleEn: String, val titleFr: String, val icon: ImageVector) {
    ACCOUNT("Account & License", "Compte & Licence", Icons.Rounded.Person),
    EPG_TMDB("EPG & TMDB", "EPG & TMDB", Icons.Rounded.Schedule),
    LANGUAGE("Language", "Langue", Icons.Rounded.Language),
    HIDE_CATEGORIES("Categories", "Catégories", Icons.Rounded.VisibilityOff),
    PARENTAL("Parental Control", "Contrôle Parental", Icons.Rounded.Shield),
    CLEAR_DATA("Data & Cache", "Données & Cache", Icons.Rounded.Delete)
}

private data class LanguageOption(
    val flag: String,
    val nativeName: String,
    val englishName: String
)

private val SUPPORTED_LANGUAGES = listOf(
    LanguageOption("🇬🇧", "English", "English (Default)"),
    LanguageOption("🇫🇷", "Français", "French"),
    LanguageOption("🇸🇦", "Arabic", "Arabic"),
    LanguageOption("🇪🇸", "Español", "Spanish"),
    LanguageOption("🇵🇹", "Português", "Portuguese"),
    LanguageOption("🇮🇹", "Italiano", "Italian"),
    LanguageOption("🇷🇺", "Russkiy", "Russian"),
    LanguageOption("🇬🇷", "Ellinika", "Greek")
)

// ============================================================================
// SCREEN 5: 2-PANE SETTINGS MODAL (Includes Lifetime Badge, EPG Time Shift & TMDB)
// ============================================================================
@Composable
fun SettingsProScreen(
    credentials: DeviceCredentials,
    planLabel: String,
    expiryDaysLabel: String,
    isLifetime: Boolean,
    activePlaylist: SavedPlaylistConfig?,
    accountInfo: XtreamServerAccountInfo? = null,
    settings: PlayerLocalSettings,
    liveCategoriesCount: Int,
    moviesCategoriesCount: Int,
    seriesCategoriesCount: Int,
    watchProgressCount: Int = settings.watchProgressMs.size,
    onSelectLanguage: (String) -> Unit,
    onOpenCategoryManager: (String) -> Unit = {},
    onAdjustEpgOffset: (Int) -> Unit,
    onUpdateDecoder: (String) -> Unit = {},
    onUpdateStreamFormat: (String) -> Unit = {},
    onTestServerSpeed: suspend () -> Long = { -1L },
    onUpdateTmdbKey: (String) -> Unit = {},
    onUpdateParental: (enabled: Boolean, pin: String) -> Unit,
    onClearRecentlyWatched: () -> Unit,
    onClearFavorites: () -> Unit,
    onClearWatchProgress: () -> Unit,
    onClearAllPlaylistsData: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler { onClose() }
    val layoutClass = rememberDeviceLayoutClass()
    val isCompact = layoutClass == DeviceLayoutClass.COMPACT_PORTRAIT
    val isShortHeight = rememberIsShortHeightPhone()
    var activeTab by remember { mutableStateOf(SettingsTab.ACCOUNT) }

    val detailPaneContent: @Composable () -> Unit = {
        when (activeTab) {
            SettingsTab.ACCOUNT -> AccountSettingsPane(
                credentials = credentials,
                planLabel = planLabel,
                expiryDaysLabel = expiryDaysLabel,
                isLifetime = isLifetime,
                activePlaylist = activePlaylist,
                accountInfo = accountInfo,
                onClose = onClose
            )
            SettingsTab.EPG_TMDB -> EpgAndTmdbSettingsPane(
                epgShiftHours = settings.epgTimeOffsetHours,
                preferredDecoder = settings.preferredDecoder,
                preferredStreamFormat = settings.preferredStreamFormat.ifBlank { "ts" },
                tmdbApiKey = settings.tmdbApiKey,
                onAdjustEpgOffset = onAdjustEpgOffset,
                onUpdateDecoder = onUpdateDecoder,
                onUpdateStreamFormat = onUpdateStreamFormat,
                onTestServerSpeed = onTestServerSpeed,
                onUpdateTmdbKey = onUpdateTmdbKey,
                onClose = onClose
            )
            SettingsTab.LANGUAGE -> LanguageSettingsPane(
                currentLanguage = settings.language,
                onSelectLanguage = onSelectLanguage,
                onClose = onClose
            )
            SettingsTab.HIDE_CATEGORIES -> HideCategoriesPane(
                liveCount = liveCategoriesCount,
                moviesCount = moviesCategoriesCount,
                seriesCount = seriesCategoriesCount,
                onOpenCategoryManager = onOpenCategoryManager,
                onClose = onClose
            )
            SettingsTab.PARENTAL -> ParentalControlPane(
                enabled = settings.parentalEnabled,
                pin = settings.parentalPin,
                onUpdateParental = onUpdateParental,
                onClose = onClose
            )
            SettingsTab.CLEAR_DATA -> ClearDataPane(
                recentCount = settings.recentChannelIds.size,
                favoritesCount = settings.favoriteChannelIds.size,
                watchProgressCount = watchProgressCount,
                onClearRecent = onClearRecentlyWatched,
                onClearFavorites = onClearFavorites,
                onClearProgress = onClearWatchProgress,
                onClearAll = onClearAllPlaylistsData,
                onClose = onClose
            )
        }
    }

    if (isCompact) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(DiamondProColors.BgMidnight)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(DiamondProColors.BgDeepPanel)
                    .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(20.dp))
                    Text(tr("Settings", "Paramètres"), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                }
                CloseCircleButton(onClick = onClose)
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                lazyItems(SettingsTab.entries) { tab ->
                    val selected = tab == activeTab
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) DiamondProColors.GoldTint else DiamondProColors.SurfaceCard)
                            .border(
                                1.dp,
                                if (selected) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { activeTab = tab }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = if (selected) DiamondProColors.GoldPrimary else DiamondProColors.TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = tr(tab.titleEn, tab.titleFr),
                            color = if (selected) Color.White else DiamondProColors.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(DiamondProColors.BgDeepPanel)
                    .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(16.dp))
                    .padding(14.dp)
            ) {
                detailPaneContent()
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(DiamondProColors.BgMidnight)
                .padding(if (isShortHeight) 12.dp else 20.dp),
            horizontalArrangement = Arrangement.spacedBy(if (isShortHeight) 12.dp else 16.dp)
        ) {
            // Left Sidebar Menu Card
            Column(
                modifier = Modifier
                    .weight(if (isShortHeight) 0.34f else 0.32f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(18.dp))
                    .background(DiamondProColors.BgDeepPanel)
                    .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(18.dp))
                    .padding(if (isShortHeight) 10.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(DiamondProColors.GoldTint)
                            .border(1.dp, DiamondProColors.GoldBorder.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(17.dp))
                    }
                    Text(
                        text = tr("Settings", "Paramètres"),
                        color = Color.White,
                        fontSize = if (isShortHeight) 16.sp else 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                HorizontalDivider(color = DiamondProColors.BorderSubtle)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingsTab.entries.forEach { tab ->
                        val selected = tab == activeTab
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) DiamondProColors.GoldTint else DiamondProColors.SurfaceCard)
                                .border(
                                    width = 1.dp,
                                    color = if (selected) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .tvFocusableClickable(shape = RoundedCornerShape(12.dp)) { activeTab = tab }
                                .padding(vertical = 11.dp, horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(20.dp)
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(DiamondProColors.GoldPrimary)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) DiamondProColors.GoldPrimary.copy(alpha = 0.2f) else DiamondProColors.SurfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = null,
                                    tint = if (selected) DiamondProColors.GoldPrimary else DiamondProColors.TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = tr(tab.titleEn, tab.titleFr),
                                color = if (selected) Color.White else DiamondProColors.TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Right Detail Content Card
            Column(
                modifier = Modifier
                    .weight(if (isShortHeight) 0.66f else 0.68f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(18.dp))
                    .background(DiamondProColors.BgDeepPanel)
                    .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(18.dp))
                    .padding(if (isShortHeight) 14.dp else 22.dp)
            ) {
                detailPaneContent()
            }
        }
    }
}

@Composable
private fun SettingsPaneHeader(title: String, subtitle: String, onClose: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 19.sp,
                lineHeight = 23.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = DiamondProColors.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        CloseCircleButton(onClick = onClose)
    }
    Spacer(Modifier.height(10.dp))
    HorizontalDivider(color = DiamondProColors.BorderSubtle)
    Spacer(Modifier.height(14.dp))
}

@Composable
private fun AccountSettingsPane(
    credentials: DeviceCredentials,
    planLabel: String,
    expiryDaysLabel: String,
    isLifetime: Boolean,
    activePlaylist: SavedPlaylistConfig?,
    accountInfo: XtreamServerAccountInfo?,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val isCompact = rememberDeviceLayoutClass() == DeviceLayoutClass.COMPACT_PORTRAIT
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SettingsPaneHeader(
            tr("Account & License", "Compte & Licence"),
            tr("Diamond+ device information and license status", "Informations de votre appareil Diamond+ et statut de licence"),
            onClose
        )

        val deviceCard: @Composable (Modifier) -> Unit = { mod ->
            Column(
                modifier = mod
                    .clip(RoundedCornerShape(14.dp))
                    .background(DiamondProColors.SurfaceCard)
                    .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Tv, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                    Text(tr("Device", "Appareil"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }

                CopyValueRow(
                    label = tr("MAC Address", "Adresse MAC"),
                    value = credentials.macAddress,
                    onCopy = { copyToClipboard(context, "MAC", credentials.macAddress) }
                )
                CopyValueRow(
                    label = "Device Key",
                    value = credentials.deviceKey,
                    onCopy = { copyToClipboard(context, "Device Key", credentials.deviceKey) }
                )
            }
        }

        val playlistCard: @Composable (Modifier) -> Unit = { mod ->
            Column(
                modifier = mod
                    .clip(RoundedCornerShape(14.dp))
                    .background(DiamondProColors.SurfaceCard)
                    .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Person, contentDescription = null, tint = DiamondProColors.Emerald, modifier = Modifier.size(18.dp))
                    Text(tr("Active Playlist", "Playlist Active"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Name", "Nom"), color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = activePlaylist?.name ?: tr("None", "Aucune"),
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Type", color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                    Text(
                        text = if (activePlaylist?.type == "xtream") "Xtream Codes" else if (activePlaylist != null) "M3U / M3U8" else tr("Demo", "Démo"),
                        color = DiamondProColors.Emerald,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (accountInfo != null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Connections", "Connexions"), color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "${accountInfo.activeConnections}/${accountInfo.maxConnections} · ${accountInfo.expiresDisplay}",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Import", "Importation"), color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                        Text(tr("Unlimited (Room DB)", "Illimitée (Room DB)"), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (isCompact) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                deviceCard(Modifier.fillMaxWidth())
                playlistCard(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                deviceCard(Modifier.weight(1f))
                playlistCard(Modifier.weight(1f))
            }
        }

        Spacer(Modifier.height(12.dp))

        // License Status Card — Clean Lifetime Active Badge when Lifetime
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(if (isLifetime) Color(0xFF0A1B16) else DiamondProColors.SurfaceCard)
                .border(
                    1.dp,
                    if (isLifetime) DiamondProColors.EmeraldBorder else DiamondProColors.BorderSubtle,
                    RoundedCornerShape(14.dp)
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    Icons.Rounded.Verified,
                    contentDescription = null,
                    tint = if (isLifetime) DiamondProColors.Emerald else DiamondProColors.GoldPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Text(tr("License Status", "Statut de la Licence"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }

            if (isLifetime) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(DiamondProColors.EmeraldTint)
                        .border(1.dp, DiamondProColors.EmeraldBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = tr("Status: Lifetime License (Active)", "Statut : Licence à vie (Active)"),
                        color = DiamondProColors.Emerald,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Status", "Statut"), color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(DiamondProColors.GoldTint)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(planLabel, color = DiamondProColors.GoldPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(tr("Validity", "Validité"), color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                    Text(expiryDaysLabel, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(tr("Web Portal", "Portail Web"), color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                Text(
                    text = "https://diamondplus.ai.studio/playlist",
                    color = DiamondProColors.GoldPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier.clickable {
                        openWebPortal(
                            context,
                            "${DiamondCloudSyncService.WEB_PORTAL_URL}?mac=${credentials.macAddress}&key=${credentials.deviceKey}"
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun EpgAndTmdbSettingsPane(
    epgShiftHours: Int,
    preferredDecoder: String,
    preferredStreamFormat: String,
    tmdbApiKey: String,
    onAdjustEpgOffset: (Int) -> Unit,
    onUpdateDecoder: (String) -> Unit,
    onUpdateStreamFormat: (String) -> Unit,
    onTestServerSpeed: suspend () -> Long,
    onUpdateTmdbKey: (String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tmdbDraft by remember(tmdbApiKey) { mutableStateOf(tmdbApiKey) }
    var latencyResult by remember { mutableStateOf<Long?>(null) }
    var testingSpeed by remember { mutableStateOf(false) }
    val systemZone = remember { ZoneId.systemDefault().id }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingsPaneHeader("Guide TV (EPG) & Lecteur Media3", "Synchronisation horaire locale, décodeur vidéo et enrichissement TMDB", onClose)

        // EPG Time Shift Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(DiamondProColors.SurfaceCard)
                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Fuseau horaire système détecté", color = DiamondProColors.TextSecondary, fontSize = 11.sp)
                    Text(systemZone, color = DiamondProColors.Emerald, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(DiamondProColors.GoldTint)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    val sign = if (epgShiftHours > 0) "+" else ""
                    Text("Décalage : ${sign}${epgShiftHours}h", color = DiamondProColors.GoldPrimary, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                }
            }

            Text(
                "Décalage horaire manuel EPG (Time Shift : -12h à +12h)",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { if (epgShiftHours > -12) onAdjustEpgOffset(-1) },
                    colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.BgMidnight),
                    modifier = Modifier.diamondFocusable(RoundedCornerShape(24.dp))
                ) { Text("-1h", color = Color.White, fontWeight = FontWeight.Bold) }

                Button(
                    onClick = { if (epgShiftHours != 0) onAdjustEpgOffset(-epgShiftHours) },
                    colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.SurfaceElevated),
                    modifier = Modifier.diamondFocusable(RoundedCornerShape(24.dp))
                ) { Text("Auto (0h)", color = DiamondProColors.GoldPrimary, fontWeight = FontWeight.Bold) }

                Button(
                    onClick = { if (epgShiftHours < 12) onAdjustEpgOffset(1) },
                    colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.BgMidnight),
                    modifier = Modifier.diamondFocusable(RoundedCornerShape(24.dp))
                ) { Text("+1h", color = Color.White, fontWeight = FontWeight.Bold) }
            }
        }

        // Decoder & Stream Format + Speed Test Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(DiamondProColors.SurfaceCard)
                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Décodeur Vidéo & Format Live TV", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("auto" to "Auto", "hw" to "Hardware (HW)", "sw" to "Software (SW)").forEach { (id, lbl) ->
                    val selected = preferredDecoder.equals(id, true)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) DiamondProColors.GoldTint else DiamondProColors.BgMidnight)
                            .border(1.dp, if (selected) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
                            .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) { onUpdateDecoder(id) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(lbl, color = if (selected) DiamondProColors.GoldPrimary else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("ts" to "MPEG-TS (.ts)", "m3u8" to "HLS (.m3u8)").forEach { (id, lbl) ->
                    val selected = preferredStreamFormat.equals(id, true)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) DiamondProColors.GoldTint else DiamondProColors.BgMidnight)
                            .border(1.dp, if (selected) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
                            .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) { onUpdateStreamFormat(id) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(lbl, color = if (selected) DiamondProColors.GoldPrimary else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        testingSpeed = true
                        scope.launch {
                            latencyResult = onTestServerSpeed()
                            testingSpeed = false
                        }
                    },
                    enabled = !testingSpeed,
                    colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.SurfaceElevated),
                    modifier = Modifier.diamondFocusable(RoundedCornerShape(24.dp))
                ) {
                    Text(if (testingSpeed) "Test..." else "Tester latence serveur", color = Color.White, fontSize = 12.sp)
                }
                val lat = latencyResult
                if (lat != null) {
                    Text(
                        text = if (lat >= 0) "Ping : ${lat} ms" else "Serveur injoignable",
                        color = if (lat >= 0) DiamondProColors.Emerald else Color(0xFFFCA5A5),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // TMDB Fallback API Key Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(DiamondProColors.SurfaceCard)
                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Fallback automatique TMDB (Optionnel)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(
                "Si un serveur M3U ne fournit pas les synopsis, notes ou bandes-annonces, saisissez une clé TMDB v3 pour enrichir automatiquement les fiches Films & Séries.",
                color = DiamondProColors.TextSecondary,
                fontSize = 11.sp
            )
            OutlinedTextField(
                value = tmdbDraft,
                onValueChange = { tmdbDraft = it },
                label = { Text("Clé API TMDB v3") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = {
                    onUpdateTmdbKey(tmdbDraft.trim())
                    Toast.makeText(context, "Configuration TMDB enregistrée", Toast.LENGTH_SHORT).show()
                },
                colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Transparent),
                border = BorderStroke(1.25.dp, DiamondProColors.NeonCyan),
                modifier = Modifier.diamondFocusable(RoundedCornerShape(24.dp))
            ) {
                Text("Enregistrer la clé TMDB", color = DiamondProColors.NeonCyan, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun CopyValueRow(label: String, value: String, onCopy: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = DiamondProColors.TextSecondary, fontSize = 11.sp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(DiamondProColors.BgMidnight)
                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
                .tvFocusableClickable(shape = RoundedCornerShape(10.dp), onClick = onCopy)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = value,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = DiamondProColors.TextSecondary, modifier = Modifier.size(13.dp))
                Text("Copier", color = DiamondProColors.TextSecondary, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun LanguageSettingsPane(
    currentLanguage: String,
    onSelectLanguage: (String) -> Unit,
    onClose: () -> Unit
) {
    val activeOpt = SUPPORTED_LANGUAGES.find { it.nativeName == currentLanguage } ?: SUPPORTED_LANGUAGES.first()

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SettingsPaneHeader(
            tr("Language", "Langue"),
            tr("Choose your application display language (English is default)", "Choisissez la langue d’affichage de l’application"),
            onClose
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(DiamondProColors.GoldTint)
                .border(1.dp, DiamondProColors.GoldBorder, RoundedCornerShape(14.dp))
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(activeOpt.flag, fontSize = 22.sp)
                Column {
                    Text(tr("ACTIVE LANGUAGE", "LANGUE ACTIVE"), color = DiamondProColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(activeOpt.nativeName, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            Icon(Icons.Rounded.Check, contentDescription = null, tint = DiamondProColors.GoldPrimary)
        }

        Spacer(Modifier.height(14.dp))

        val isCompactLang = rememberDeviceLayoutClass() == DeviceLayoutClass.COMPACT_PORTRAIT
        val columnsPerRow = if (isCompactLang) 1 else 2
        SUPPORTED_LANGUAGES.chunked(columnsPerRow).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { lang ->
                    val selected = lang.nativeName == currentLanguage
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) DiamondProColors.GoldTint else DiamondProColors.SurfaceCard)
                            .border(
                                1.dp,
                                if (selected) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle,
                                RoundedCornerShape(12.dp)
                            )
                            .tvFocusableClickable(shape = RoundedCornerShape(12.dp)) { onSelectLanguage(lang.nativeName) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(lang.flag, fontSize = 18.sp)
                            Column {
                                Text(lang.nativeName, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(lang.englishName, color = DiamondProColors.TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (selected) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(18.dp))
                        } else {
                            Box(modifier = Modifier.size(16.dp).border(1.dp, DiamondProColors.BorderLight, CircleShape))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HideCategoriesPane(
    liveCount: Int,
    moviesCount: Int,
    seriesCount: Int,
    onOpenCategoryManager: (String) -> Unit,
    onClose: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SettingsPaneHeader("Catégories chargées", "Touchez une section pour afficher/masquer ses catégories", onClose)

        val rows = listOf(
            Triple("live", "Live TV · $liveCount catégories", "Catégories de chaînes en direct synchronisées"),
            Triple("movies", "Films (VOD) · $moviesCount catégories", "Catégories de films disponibles sans limite"),
            Triple("series", "Séries · $seriesCount catégories", "Catégories de séries et saisons synchronisées")
        )

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEachIndexed { idx, (target, title, subtitle) ->
                val icon = when (idx) {
                    0 -> Icons.Rounded.Tv
                    1 -> Icons.Rounded.Movie
                    else -> Icons.Rounded.PlayArrow
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(DiamondProColors.SurfaceCard)
                        .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                        .tvFocusableClickable(shape = RoundedCornerShape(14.dp)) { onOpenCategoryManager(target) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(DiamondProColors.SurfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                        Column {
                            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(subtitle, color = DiamondProColors.TextSecondary, fontSize = 11.sp)
                        }
                    }

                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = DiamondProColors.GoldPrimary)
                }
            }
        }
    }
}

@Composable
private fun ParentalControlPane(
    enabled: Boolean,
    pin: String,
    onUpdateParental: (Boolean, String) -> Unit,
    onClose: () -> Unit
) {
    var showPinDialog by remember { mutableStateOf(false) }
    var newPinInput by remember { mutableStateOf(pin) }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SettingsPaneHeader("Contrôle Parental", "Verrouillez automatiquement les catégories adultes et sensibles par code PIN à 4 chiffres", onClose)

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(DiamondProColors.SurfaceCard)
                    .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(DiamondProColors.SurfaceElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = if (enabled) DiamondProColors.Emerald else DiamondProColors.TextSecondary, modifier = Modifier.size(18.dp))
                    }
                    Column {
                        Text("VERROUILLAGE PARENTAL", color = DiamondProColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(if (enabled) "Activé (PIN : ••••)" else "Désactivé", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { onUpdateParental(it, pin) },
                    colors = SwitchDefaults.colors(checkedTrackColor = DiamondProColors.GoldPrimary)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(DiamondProColors.SurfaceCard)
                    .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                    .tvFocusableClickable(shape = RoundedCornerShape(14.dp)) { showPinDialog = true }
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(DiamondProColors.GoldTint),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(18.dp))
                    }
                    Column {
                        Text("Configurer le Code PIN", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text("Définissez un code PIN à 4 chiffres", color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                    }
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = DiamondProColors.TextSecondary)
            }
        }
    }

    if (showPinDialog) {
        Dialog(onDismissRequest = { showPinDialog = false }) {
            ImmersiveDialogBars()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(DiamondProColors.SurfaceCard)
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(16.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Définir le code PIN (4 chiffres)", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = newPinInput,
                    onValueChange = { newPinInput = it.filter(Char::isDigit).take(4) },
                    label = { Text("Code PIN") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showPinDialog = false }) { Text("Annuler", color = DiamondProColors.TextSecondary) }
                    Button(
                        onClick = {
                            if (newPinInput.length == 4) {
                                onUpdateParental(true, newPinInput)
                                showPinDialog = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary)
                    ) {
                        Text("Valider", color = Color(0xFF14110B), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ClearDataPane(
    recentCount: Int,
    favoritesCount: Int,
    watchProgressCount: Int,
    onClearRecent: () -> Unit,
    onClearFavorites: () -> Unit,
    onClearProgress: () -> Unit,
    onClearAll: () -> Unit,
    onClose: () -> Unit
) {
    val isCompactClear = rememberDeviceLayoutClass() == DeviceLayoutClass.COMPACT_PORTRAIT
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SettingsPaneHeader("Données & Cache", "Nettoyez votre historique, vos favoris ou le cache local", onClose)

        if (isCompactClear) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ClearMetricCard(
                    title = "Historique récent",
                    description = "Efface la liste des dernières chaînes regardées",
                    buttonText = if (recentCount > 0) "Effacer ($recentCount)" else "Vide",
                    onClick = onClearRecent,
                    modifier = Modifier.fillMaxWidth()
                )
                ClearMetricCard(
                    title = "Favoris",
                    description = "Supprime tous vos favoris Live TV, Films et Séries",
                    buttonText = if (favoritesCount > 0) "Effacer ($favoritesCount)" else "Vide",
                    onClick = onClearFavorites,
                    modifier = Modifier.fillMaxWidth()
                )
                ClearMetricCard(
                    title = "Reprendre la lecture",
                    description = "Réinitialise les positions sauvegardées des Films & Séries",
                    buttonText = if (watchProgressCount > 0) "Effacer ($watchProgressCount)" else "Vide",
                    onClick = onClearProgress,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ClearMetricCard(
                    title = "Historique récent",
                    description = "Efface la liste des dernières chaînes regardées",
                    buttonText = if (recentCount > 0) "Effacer ($recentCount)" else "Vide",
                    onClick = onClearRecent,
                    modifier = Modifier.weight(1f)
                )
                ClearMetricCard(
                    title = "Favoris",
                    description = "Supprime tous vos favoris Live TV, Films et Séries",
                    buttonText = if (favoritesCount > 0) "Effacer ($favoritesCount)" else "Vide",
                    onClick = onClearFavorites,
                    modifier = Modifier.weight(1f)
                )
                ClearMetricCard(
                    title = "Reprendre la lecture",
                    description = "Réinitialise les positions sauvegardées des Films & Séries",
                    buttonText = if (watchProgressCount > 0) "Effacer ($watchProgressCount)" else "Vide",
                    onClick = onClearProgress,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(DiamondProColors.CrimsonTint)
                .border(1.dp, DiamondProColors.CrimsonBorder, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(DiamondProColors.Crimson.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, tint = DiamondProColors.Crimson, modifier = Modifier.size(18.dp))
                    }
                    Column {
                        Text("Tout réinitialiser", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Supprime playlists locales, cache Room, favoris et progression",
                            color = DiamondProColors.TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }
                if (!isCompactClear) {
                    Spacer(Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(DiamondProColors.Crimson.copy(alpha = 0.25f))
                            .border(1.dp, DiamondProColors.CrimsonBorder, RoundedCornerShape(8.dp))
                            .tvFocusableClickable(shape = RoundedCornerShape(8.dp), onClick = onClearAll)
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text("Tout effacer", color = Color(0xFFFCA5A5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (isCompactClear) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(DiamondProColors.Crimson.copy(alpha = 0.25f))
                        .border(1.dp, DiamondProColors.CrimsonBorder, RoundedCornerShape(8.dp))
                        .tvFocusableClickable(shape = RoundedCornerShape(8.dp), onClick = onClearAll)
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Tout effacer", color = Color(0xFFFCA5A5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ClearMetricCard(
    title: String,
    description: String,
    buttonText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0A1614))
            .border(1.dp, DiamondProColors.EmeraldBorder, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(DiamondProColors.EmeraldTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = DiamondProColors.Emerald, modifier = Modifier.size(16.dp))
            }
            Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(description, color = DiamondProColors.TextSecondary, fontSize = 11.sp, lineHeight = 14.sp)
        }
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(DiamondProColors.EmeraldTint)
                .tvFocusableClickable(shape = RoundedCornerShape(8.dp), onClick = onClick)
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(buttonText, color = DiamondProColors.Emerald, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

