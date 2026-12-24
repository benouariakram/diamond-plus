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
import com.diamondplus.player.BuildConfig
import com.diamondplus.player.core.identity.DeviceCredentials
import com.diamondplus.player.data.local.PlayerLocalSettings
import com.diamondplus.player.data.local.SavedPlaylistConfig
import com.diamondplus.player.data.remote.DiamondCloudSyncService
import com.diamondplus.player.data.remote.XtreamServerAccountInfo
import com.diamondplus.player.ui.theme.*
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class SettingsTab(val titleEn: String, val titleFr: String, val icon: ImageVector) {
    ACCOUNT("Account & License", "Compte & Licence", Icons.Rounded.Person),
    GENERAL("General", "Général", Icons.Rounded.Tune),
    LIVE_TV("Live TV", "Live TV", Icons.Rounded.LiveTv),
    APPEARANCE("Appearance", "Apparence", Icons.Rounded.Palette),
    RECORDINGS("Recordings", "Enregistrements", Icons.Rounded.Folder),
    CONNECTIONS("Connections", "Connexions", Icons.Rounded.Link),
    EPG_TMDB("EPG & TMDB", "EPG & TMDB", Icons.Rounded.Schedule),
    LANGUAGE("Language", "Langue", Icons.Rounded.Language),
    HIDE_CATEGORIES("Categories", "Catégories", Icons.Rounded.VisibilityOff),
    PARENTAL("Parental Control", "Contrôle Parental", Icons.Rounded.Shield),
    CLEAR_DATA("Data & Cache", "Données & Cache", Icons.Rounded.Delete),
    ABOUT("About", "À propos", Icons.Rounded.Info)
}

private data class LanguageOption(
    val flag: String,
    val nativeName: String,
    val englishName: String
)

private val SUPPORTED_LANGUAGES = listOf(
    LanguageOption("🇬🇧", "English", "English (Default)"),
    LanguageOption("🇫🇷", "Français", "French"),
    LanguageOption("🇸🇦", "العربية", "Arabic"),
    LanguageOption("🇪🇸", "Español", "Spanish"),
    LanguageOption("🇵🇹", "Português", "Portuguese"),
    LanguageOption("🇮🇹", "Italiano", "Italian"),
    LanguageOption("🇷🇺", "Русский", "Russian"),
    LanguageOption("🇬🇷", "Ελληνικά", "Greek")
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
    onUpdateSettings: (PlayerLocalSettings) -> Unit = {},
    onRestoreBackup: (PlayerLocalSettings) -> Unit = {},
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
            SettingsTab.GENERAL -> GeneralSettingsPane(
                settings = settings,
                onSelectLanguage = onSelectLanguage,
                onUpdateSettings = onUpdateSettings,
                onRestoreBackup = onRestoreBackup,
                onClose = onClose
            )
            SettingsTab.LIVE_TV -> LiveTvSettingsPane(
                settings = settings,
                onUpdateSettings = onUpdateSettings,
                onClose = onClose
            )
            SettingsTab.APPEARANCE -> AppearanceSettingsPane(
                settings = settings,
                onUpdateSettings = onUpdateSettings,
                onClose = onClose
            )
            SettingsTab.RECORDINGS -> RecordingsSettingsPane(
                settings = settings,
                onUpdateSettings = onUpdateSettings,
                onClose = onClose
            )
            SettingsTab.CONNECTIONS -> ConnectionsSettingsPane(
                credentials = credentials,
                settings = settings,
                onUpdateSettings = onUpdateSettings,
                onUpdateTmdbKey = onUpdateTmdbKey,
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
            SettingsTab.ABOUT -> AboutSettingsPane(
                settings = settings,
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
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(22.dp))
                    Text(tr("Settings", "Paramètres"), color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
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
                            .background(if (selected) DiamondProColors.GoldPrimary else DiamondProColors.SurfaceCard)
                            .border(
                                1.dp,
                                if (selected) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { activeTab = tab }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = if (selected) Color(0xFF0A0D14) else DiamondProColors.TextSecondary,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = tr(tab.titleEn, tab.titleFr),
                            color = if (selected) Color(0xFF0A0D14) else Color.White.copy(alpha = 0.85f),
                            fontSize = 13.5.sp,
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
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
                    .padding(16.dp)
            ) {
                detailPaneContent()
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(DiamondProColors.BgMidnight)
        ) {
            // Crisp Top Header Bar: Back Circle + DIAMONDPlus + Settings + Active Playlist Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isShortHeight) 56.dp else 66.dp)
                    .background(DiamondProColors.BgDeepSlate.copy(alpha = 0.96f))
                    .padding(horizontal = if (isShortHeight) 16.dp else 26.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(DiamondProColors.SurfaceCard)
                            .border(1.dp, DiamondProColors.BorderLight.copy(alpha = 0.55f), CircleShape)
                            .tvFocusableClickable(CircleShape, onClick = onClose),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowBack,
                            contentDescription = tr("Back", "Retour"),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    DiamondProLogo(compact = true, showProBadge = false)
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(22.dp)
                            .background(DiamondProColors.BorderLight.copy(alpha = 0.45f))
                    )
                    Text(
                        text = tr("Settings", "Paramètres"),
                        color = Color.White,
                        fontSize = if (isShortHeight) 20.sp else 24.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                if (activePlaylist != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(DiamondProColors.SurfaceCard)
                            .border(1.dp, DiamondProColors.BorderLight.copy(alpha = 0.55f), RoundedCornerShape(99.dp))
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(DiamondProColors.SuccessGreen)
                        )
                        Text(
                            text = activePlaylist.name.ifBlank { tr("Active Playlist", "Playlist active") },
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HorizontalDivider(color = DiamondProColors.BorderSubtle.copy(alpha = 0.65f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(if (isShortHeight) 14.dp else 22.dp),
                horizontalArrangement = Arrangement.spacedBy(if (isShortHeight) 14.dp else 20.dp)
            ) {
                // Left Sidebar Menu Card with Solid Accent Active Tab
                Column(
                    modifier = Modifier
                        .weight(if (isShortHeight) 0.30f else 0.27f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(20.dp))
                        .background(DiamondProColors.BgDeepPanel)
                        .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(20.dp))
                        .padding(if (isShortHeight) 12.dp else 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SettingsTab.entries.forEach { tab ->
                            val selected = tab == activeTab
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (isShortHeight) 44.dp else 50.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(if (selected) DiamondProColors.GoldPrimary else Color.Transparent)
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) DiamondProColors.GoldPrimary else Color.Transparent,
                                        shape = RoundedCornerShape(13.dp)
                                    )
                                    .tvFocusableClickable(shape = RoundedCornerShape(13.dp)) { activeTab = tab }
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = null,
                                    tint = if (selected) Color(0xFF0A0D14) else DiamondProColors.TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = tr(tab.titleEn, tab.titleFr),
                                    color = if (selected) Color(0xFF0A0D14) else Color.White.copy(alpha = 0.85f),
                                    fontSize = 15.sp,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = DiamondProColors.BorderSubtle.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = DiamondProColors.TextMuted,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = tr("Changes are saved automatically.", "Modifications enregistrées automatiquement."),
                            color = DiamondProColors.TextMuted,
                            fontSize = 12.sp,
                            maxLines = 2,
                            lineHeight = 15.sp
                        )
                    }
                }

                // Right Detail Content Card
                Column(
                    modifier = Modifier
                        .weight(if (isShortHeight) 0.70f else 0.73f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(20.dp))
                        .background(DiamondProColors.BgDeepPanel)
                        .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(20.dp))
                        .padding(if (isShortHeight) 16.dp else 28.dp)
                ) {
                    detailPaneContent()
                }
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
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 25.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = DiamondProColors.TextSecondary,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        CloseCircleButton(onClick = onClose)
    }
    Spacer(Modifier.height(14.dp))
    HorizontalDivider(color = DiamondProColors.BorderSubtle.copy(alpha = 0.65f))
    Spacer(Modifier.height(18.dp))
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
                    val curLang = LocalAppLanguage.current
                    val expDateText = formatEpochSecDate(accountInfo.expDateEpochSec, curLang)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Username", "Identifiant"), color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = accountInfo.username.ifBlank { activePlaylist?.username.orEmpty() }.ifBlank { "-" },
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Connections", "Connexions"), color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "${accountInfo.activeConnections}/${accountInfo.maxConnections}",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Account Expires", "Expiration Compte"), color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "$expDateText (${accountInfo.expiresDisplay})",
                            color = DiamondProColors.GoldPrimary,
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
                Text(tr("App Version", "Version Application"), color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                Text("v${BuildConfig.VERSION_NAME}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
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

    val curLang = LocalAppLanguage.current
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingsPaneHeader(
            tr("TV Guide (EPG) & Media3 Player", "Guide TV (EPG) & Lecteur Media3"),
            tr("Local time sync, video decoder, and TMDB enrichment", "Synchronisation horaire locale, décodeur vidéo et enrichissement TMDB"),
            onClose
        )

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
                    Text(tr("Detected system timezone", "Fuseau horaire système détecté"), color = DiamondProColors.TextSecondary, fontSize = 11.sp)
                    Text(systemZone, color = DiamondProColors.Emerald, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(DiamondProColors.GoldTint)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    val sign = if (epgShiftHours > 0) "+" else ""
                    Text(
                        tr("Offset: ${sign}${epgShiftHours}h", "Décalage : ${sign}${epgShiftHours}h"),
                        color = DiamondProColors.GoldPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Text(
                tr("Manual EPG Time Shift (-12h to +12h)", "Décalage horaire manuel EPG (Time Shift : -12h à +12h)"),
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
            Text(tr("Video Decoder & Live TV Format", "Décodeur Vidéo & Format Live TV"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)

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
                    Text(
                        if (testingSpeed) tr("Testing...", "Test...") else tr("Test Server Latency", "Tester latence serveur"),
                        color = Color.White,
                        fontSize = 12.sp
                    )
                }
                val lat = latencyResult
                if (lat != null) {
                    Text(
                        text = if (lat >= 0) "Ping: ${lat} ms" else tr("Server unreachable", "Serveur injoignable"),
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
            Text(tr("Automatic TMDB Fallback (Optional)", "Fallback automatique TMDB (Optionnel)"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(
                tr(
                    "If an M3U server does not provide synopses, ratings or trailers, enter a TMDB v3 key to enrich Movies & Series automatically.",
                    "Si un serveur M3U ne fournit pas les synopsis, notes ou bandes-annonces, saisissez une clé TMDB v3 pour enrichir automatiquement les fiches Films & Séries."
                ),
                color = DiamondProColors.TextSecondary,
                fontSize = 11.sp
            )
            OutlinedTextField(
                value = tmdbDraft,
                onValueChange = { tmdbDraft = it },
                label = { Text(tr("TMDB v3 API Key", "Clé API TMDB v3")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = {
                    onUpdateTmdbKey(tmdbDraft.trim())
                    Toast.makeText(
                        context,
                        trLang(curLang, "TMDB configuration saved", "Configuration TMDB enregistrée"),
                        Toast.LENGTH_SHORT
                    ).show()
                },
                colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Transparent),
                border = BorderStroke(1.25.dp, DiamondProColors.NeonCyan),
                modifier = Modifier.diamondFocusable(RoundedCornerShape(24.dp))
            ) {
                Text(tr("Save TMDB Key", "Enregistrer la clé TMDB"), color = DiamondProColors.NeonCyan, fontWeight = FontWeight.Bold)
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
                Text(tr("Copy", "Copier"), color = DiamondProColors.TextSecondary, fontSize = 11.sp)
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
    val activeResolved = AppTranslations.resolveLang(currentLanguage)
    val activeOpt = SUPPORTED_LANGUAGES.find { AppTranslations.resolveLang(it.nativeName) == activeResolved } ?: SUPPORTED_LANGUAGES.first()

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
                    val selected = AppTranslations.resolveLang(lang.nativeName) == activeResolved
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
        SettingsPaneHeader(
            tr("Loaded Categories", "Catégories chargées"),
            tr("Tap a section to show or hide its categories", "Touchez une section pour afficher/masquer ses catégories"),
            onClose
        )

        val rows = listOf(
            Triple(
                "live",
                tr("Live TV · $liveCount categories", "Live TV · $liveCount catégories"),
                tr("Synced live channel categories", "Catégories de chaînes en direct synchronisées")
            ),
            Triple(
                "movies",
                tr("Movies (VOD) · $moviesCount categories", "Films (VOD) · $moviesCount catégories"),
                tr("Available movie categories", "Catégories de films disponibles sans limite")
            ),
            Triple(
                "series",
                tr("Series · $seriesCount categories", "Séries · $seriesCount catégories"),
                tr("Synced series and seasons categories", "Catégories de séries et saisons synchronisées")
            )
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
        SettingsPaneHeader(
            tr("Parental Control", "Contrôle Parental"),
            tr("Automatically lock adult and sensitive categories with a 4-digit PIN", "Verrouillez automatiquement les catégories adultes et sensibles par code PIN à 4 chiffres"),
            onClose
        )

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
                        Text(tr("PARENTAL LOCK", "VERROUILLAGE PARENTAL"), color = DiamondProColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(
                            if (enabled) tr("Enabled (PIN: ••••)", "Activé (PIN : ••••)") else tr("Disabled", "Désactivé"),
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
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
                        Text(tr("Configure PIN Code", "Configurer le Code PIN"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(tr("Set a 4-digit PIN code", "Définissez un code PIN à 4 chiffres"), color = DiamondProColors.TextSecondary, fontSize = 12.sp)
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
                Text(tr("Set PIN Code (4 digits)", "Définir le code PIN (4 chiffres)"), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = newPinInput,
                    onValueChange = { newPinInput = it.filter(Char::isDigit).take(4) },
                    label = { Text(tr("PIN Code", "Code PIN")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showPinDialog = false }) { Text(tr("Cancel", "Annuler"), color = DiamondProColors.TextSecondary) }
                    Button(
                        onClick = {
                            if (newPinInput.length == 4) {
                                onUpdateParental(true, newPinInput)
                                showPinDialog = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary)
                    ) {
                        Text(tr("Confirm", "Valider"), color = Color(0xFF14110B), fontWeight = FontWeight.Bold)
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
    val recentTitle = tr("Recent History", "Historique récent")
    val recentDesc = tr("Clears the list of recently watched channels", "Efface la liste des dernières chaînes regardées")
    val recentBtn = if (recentCount > 0) tr("Clear ($recentCount)", "Effacer ($recentCount)") else tr("Empty", "Vide")

    val favTitle = tr("Favorites", "Favoris")
    val favDesc = tr("Removes all Live TV, Movies, and Series favorites", "Supprime tous vos favoris Live TV, Films et Séries")
    val favBtn = if (favoritesCount > 0) tr("Clear ($favoritesCount)", "Effacer ($favoritesCount)") else tr("Empty", "Vide")

    val progTitle = tr("Resume Playback", "Reprendre la lecture")
    val progDesc = tr("Resets saved playback positions for Movies & Series", "Réinitialise les positions sauvegardées des Films & Séries")
    val progBtn = if (watchProgressCount > 0) tr("Clear ($watchProgressCount)", "Effacer ($watchProgressCount)") else tr("Empty", "Vide")

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SettingsPaneHeader(
            tr("Data & Cache", "Données & Cache"),
            tr("Clean your watch history, favorites, or local cache", "Nettoyez votre historique, vos favoris ou le cache local"),
            onClose
        )

        if (isCompactClear) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ClearMetricCard(
                    title = recentTitle,
                    description = recentDesc,
                    buttonText = recentBtn,
                    onClick = onClearRecent,
                    modifier = Modifier.fillMaxWidth()
                )
                ClearMetricCard(
                    title = favTitle,
                    description = favDesc,
                    buttonText = favBtn,
                    onClick = onClearFavorites,
                    modifier = Modifier.fillMaxWidth()
                )
                ClearMetricCard(
                    title = progTitle,
                    description = progDesc,
                    buttonText = progBtn,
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
                    title = recentTitle,
                    description = recentDesc,
                    buttonText = recentBtn,
                    onClick = onClearRecent,
                    modifier = Modifier.weight(1f)
                )
                ClearMetricCard(
                    title = favTitle,
                    description = favDesc,
                    buttonText = favBtn,
                    onClick = onClearFavorites,
                    modifier = Modifier.weight(1f)
                )
                ClearMetricCard(
                    title = progTitle,
                    description = progDesc,
                    buttonText = progBtn,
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
                        Text(tr("Reset Everything", "Tout réinitialiser"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = tr(
                                "Deletes local playlists, Room cache, favorites, and watch progress",
                                "Supprime playlists locales, cache Room, favoris et progression"
                            ),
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
                        Text(tr("Erase All", "Tout effacer"), color = Color(0xFFFCA5A5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                    Text(tr("Erase All", "Tout effacer"), color = Color(0xFFFCA5A5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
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

private fun formatEpochSecDate(epochSec: Long, rawLang: String): String {
    if (epochSec <= 0L) return trLang(rawLang, "Unlimited", "Illimitée")
    return runCatching {
        val locale = AppTranslations.localeFor(rawLang)
        val fmt = DateTimeFormatter.ofPattern("dd MMM yyyy · HH:mm", locale)
            .withZone(ZoneId.systemDefault())
        fmt.format(Instant.ofEpochSecond(epochSec))
    }.getOrElse {
        trLang(rawLang, "Unlimited", "Illimitée")
    }
}

private fun formatDeviceExpirationDate(rawExpiresAt: String, isLifetime: Boolean, rawLang: String): String {
    if (isLifetime) return trLang(rawLang, "Unlimited (Lifetime)", "Illimitée (À vie)")
    val cleaned = rawExpiresAt.trim()
    if (cleaned.isBlank()) return trLang(rawLang, "15-Day Trial", "Essai 15 jours")
    return runCatching {
        val locale = AppTranslations.localeFor(rawLang)
        val instant = if (cleaned.contains("T")) {
            Instant.parse(cleaned)
        } else {
            LocalDate.parse(cleaned.take(10)).atStartOfDay(ZoneOffset.UTC).toInstant()
        }
        DateTimeFormatter.ofPattern("dd MMM yyyy", locale)
            .withZone(ZoneId.systemDefault())
            .format(instant)
    }.getOrElse { cleaned }
}

@Composable
fun AccountInfoProScreen(
    credentials: DeviceCredentials,
    planLabel: String,
    expiryDaysLabel: String,
    licenseExpiresAtRaw: String,
    isLifetime: Boolean,
    isExpired: Boolean,
    activePlaylist: SavedPlaylistConfig?,
    accountInfo: XtreamServerAccountInfo?,
    onRefreshAccount: suspend () -> Unit = {},
    onOpenPlaylists: () -> Unit = {},
    onOpenUpgrade: () -> Unit = {},
    onClose: () -> Unit
) {
    BackHandler { onClose() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layoutClass = rememberDeviceLayoutClass()
    val isCompact = layoutClass == DeviceLayoutClass.COMPACT_PORTRAIT
    val isShortHeight = rememberIsShortHeightPhone()
    val curLang = LocalAppLanguage.current
    var refreshing by remember { mutableStateOf(false) }

    val defaultIptvStatus = if (activePlaylist != null) tr("Loaded", "Chargée") else tr("None", "Aucune")
    val iptvStatus = accountInfo?.status?.ifBlank { defaultIptvStatus } ?: defaultIptvStatus
    val isIptvExpired = accountInfo?.expiresDisplay.equals("Expired", ignoreCase = true) ||
        iptvStatus.equals("Expired", ignoreCase = true) ||
        iptvStatus.equals("Disabled", ignoreCase = true)
    val iptvExpiryDateText = if (accountInfo != null) {
        formatEpochSecDate(accountInfo.expDateEpochSec, curLang)
    } else if (activePlaylist?.type.equals("xtream", ignoreCase = true)) {
        tr("Tap Refresh to check server", "Cliquez sur Actualiser pour vérifier")
    } else if (activePlaylist != null) {
        tr("Managed by M3U provider", "Gérée par le fournisseur M3U")
    } else {
        tr("No active playlist", "Aucune playlist active")
    }

    val licenseExpiryDateText = formatDeviceExpirationDate(licenseExpiresAtRaw, isLifetime, curLang)

    @Composable
    fun InfoKeyValRow(label: String, value: String, valueColor: Color = Color.White) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = DiamondProColors.TextSecondary, fontSize = 12.sp)
            Spacer(Modifier.width(12.dp))
            Text(
                text = value,
                color = valueColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    val iptvAccountCard: @Composable (Modifier) -> Unit = { mod ->
        Column(
            modifier = mod
                .clip(RoundedCornerShape(18.dp))
                .background(DiamondProColors.BgDeepPanel)
                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(18.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(DiamondProColors.SurfaceElevated)
                            .border(1.dp, DiamondProColors.GoldBorder, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = DiamondProColors.NeonCyan, modifier = Modifier.size(19.dp))
                    }
                    Column {
                        Text(
                            text = tr("IPTV Account Details", "Détails du compte IPTV"),
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = tr("Active playlist & server expiration", "Playlist active et date d'expiration"),
                            color = DiamondProColors.TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isIptvExpired) DiamondProColors.CrimsonTint else DiamondProColors.EmeraldTint)
                        .border(
                            1.dp,
                            if (isIptvExpired) DiamondProColors.CrimsonBorder else DiamondProColors.EmeraldBorder,
                            RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = iptvStatus,
                        color = if (isIptvExpired) Color(0xFFFCA5A5) else DiamondProColors.Emerald,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            HorizontalDivider(color = DiamondProColors.BorderSubtle)

            InfoKeyValRow(
                label = tr("Playlist Name", "Nom de la playlist"),
                value = activePlaylist?.name ?: tr("None", "Aucune")
            )
            InfoKeyValRow(
                label = tr("Type", "Type"),
                value = when {
                    activePlaylist?.type.equals("xtream", true) -> "Xtream Codes API"
                    activePlaylist != null -> "M3U / M3U8"
                    else -> tr("Demo", "Démo")
                },
                valueColor = DiamondProColors.NeonCyan
            )
            val usernameDisplay = accountInfo?.username?.trim()?.ifBlank { null }
                ?: activePlaylist?.username?.trim()?.ifBlank { null }
                ?: "-"
            val hostDisplay = accountInfo?.serverBaseUrl?.trim()?.ifBlank { null }
                ?: activePlaylist?.serverUrl?.trim()?.ifBlank { null }
                ?: activePlaylist?.m3uUrl?.trim()?.ifBlank { null }
                ?: "-"
            InfoKeyValRow(
                label = tr("Username", "Identifiant"),
                value = usernameDisplay
            )
            InfoKeyValRow(
                label = tr("Host / Server", "Hôte / Serveur"),
                value = hostDisplay
            )
            if (accountInfo != null) {
                InfoKeyValRow(
                    label = tr("Connections", "Connexions actives / max"),
                    value = "${accountInfo.activeConnections} / ${accountInfo.maxConnections}"
                )
                if (accountInfo.createdAtEpochSec > 0L) {
                    InfoKeyValRow(
                        label = tr("Created Date", "Date de création"),
                        value = formatEpochSecDate(accountInfo.createdAtEpochSec, curLang)
                    )
                }
            }

            // Highlighted Account Expiration Date Box
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(DiamondProColors.BgMidnight)
                    .border(
                        1.dp,
                        if (isIptvExpired) DiamondProColors.CrimsonBorder else DiamondProColors.GoldBorder,
                        RoundedCornerShape(14.dp)
                    )
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = tr("ACCOUNT EXPIRATION DATE", "DATE D'EXPIRATION DU COMPTE"),
                    color = if (isIptvExpired) Color(0xFFFCA5A5) else DiamondProColors.NeonCyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = iptvExpiryDateText,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f)
                    )
                    if (accountInfo != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .border(
                                    1.dp,
                                    if (isIptvExpired) DiamondProColors.CrimsonBorder else DiamondProColors.EmeraldBorder,
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = accountInfo.expiresDisplay,
                                color = if (isIptvExpired) Color(0xFFFCA5A5) else DiamondProColors.Emerald,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        if (!refreshing) {
                            refreshing = true
                            scope.launch {
                                try {
                                    onRefreshAccount()
                                } finally {
                                    refreshing = false
                                }
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Transparent),
                    border = BorderStroke(1.25.dp, DiamondProColors.NeonCyan),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .diamondFocusable(RoundedCornerShape(12.dp))
                ) {
                    if (refreshing) {
                        CircularProgressIndicator(
                            color = DiamondProColors.NeonCyan,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = DiamondProColors.NeonCyan, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Refresh", "Actualiser"), color = DiamondProColors.NeonCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onOpenPlaylists,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Transparent),
                    border = BorderStroke(1.dp, DiamondProColors.BorderLight),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .diamondFocusable(RoundedCornerShape(12.dp))
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Edit Playlist", "Modifier"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    val deviceLicenseCard: @Composable (Modifier) -> Unit = { mod ->
        Column(
            modifier = mod
                .clip(RoundedCornerShape(18.dp))
                .background(DiamondProColors.BgDeepPanel)
                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(18.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(DiamondProColors.SurfaceElevated)
                            .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Verified, contentDescription = null, tint = DiamondProColors.Emerald, modifier = Modifier.size(18.dp))
                    }
                    Column {
                        Text(
                            text = tr("App License & Device", "Licence & Appareil"),
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "DIAMONDPlus v${BuildConfig.VERSION_NAME}",
                            color = DiamondProColors.NeonCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            HorizontalDivider(color = DiamondProColors.BorderSubtle)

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

            InfoKeyValRow(
                label = tr("License Plan", "Offre Licence"),
                value = planLabel,
                valueColor = if (isLifetime) DiamondProColors.Emerald else DiamondProColors.GoldPrimary
            )
            InfoKeyValRow(
                label = tr("Remaining Validity", "Validité restante"),
                value = expiryDaysLabel,
                valueColor = if (isExpired) Color(0xFFFCA5A5) else DiamondProColors.Emerald
            )
            InfoKeyValRow(
                label = tr("App Version", "Version App"),
                value = "v${BuildConfig.VERSION_NAME}"
            )

            // Highlighted Device License Expiration Date Box
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(DiamondProColors.BgMidnight)
                    .border(
                        1.dp,
                        if (isExpired) DiamondProColors.CrimsonBorder else DiamondProColors.EmeraldBorder,
                        RoundedCornerShape(14.dp)
                    )
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = tr("APP LICENSE EXPIRATION DATE", "DATE D'EXPIRATION DE LA LICENCE"),
                    color = if (isExpired) Color(0xFFFCA5A5) else DiamondProColors.Emerald,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = licenseExpiryDateText,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            if (!isLifetime) {
                OutlinedButton(
                    onClick = onOpenUpgrade,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Transparent),
                    border = BorderStroke(1.25.dp, DiamondProColors.NeonCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .diamondFocusable(RoundedCornerShape(12.dp))
                ) {
                    Icon(Icons.Rounded.Tv, contentDescription = null, tint = DiamondProColors.NeonCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = tr("Activate / Extend License", "Activer / Prolonger la licence"),
                        color = DiamondProColors.NeonCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DiamondProColors.BgMidnight)
            .padding(horizontal = if (isCompact) 14.dp else 24.dp, vertical = if (isShortHeight) 12.dp else 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DiamondProLogo(compact = true, showProBadge = true)
                Text(
                    text = tr("Account Info", "Informations du compte"),
                    color = Color.White,
                    fontSize = if (isCompact) 18.sp else 22.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            CloseCircleButton(onClick = onClose)
        }

        HorizontalDivider(color = DiamondProColors.BorderSubtle)

        if (isCompact || isShortHeight) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                iptvAccountCard(Modifier.fillMaxWidth())
                deviceLicenseCard(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top
            ) {
                iptvAccountCard(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                )
                deviceLicenseCard(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                )
            }
        }
    }
}


