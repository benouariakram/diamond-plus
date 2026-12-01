package com.diamondplus.player.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import com.diamondplus.player.data.local.CategoryEntity
import com.diamondplus.player.data.local.DownloadItemEntity
import com.diamondplus.player.data.local.PlayerLocalSettings
import com.diamondplus.player.data.local.SavedPlaylistConfig
import com.diamondplus.player.data.local.VodEntity
import com.diamondplus.player.data.remote.DiamondCloudSyncService
import com.diamondplus.player.data.remote.SeriesEpisodeItem
import com.diamondplus.player.data.remote.SeriesFullDetails
import com.diamondplus.player.ui.theme.*
import kotlinx.coroutines.launch
import java.time.ZoneId

private enum class SettingsTab(val title: String, val icon: ImageVector) {
    ACCOUNT("Compte & Licence", Icons.Rounded.Person),
    EPG_TMDB("EPG & TMDB", Icons.Rounded.Schedule),
    LANGUAGE("Langue", Icons.Rounded.Language),
    HIDE_CATEGORIES("Catégories", Icons.Rounded.VisibilityOff),
    PARENTAL("Contrôle Parental", Icons.Rounded.Shield),
    CLEAR_DATA("Données & Cache", Icons.Rounded.Delete)
}

private data class LanguageOption(
    val flag: String,
    val nativeName: String,
    val englishName: String
)

private val SUPPORTED_LANGUAGES = listOf(
    LanguageOption("🇫🇷", "Français", "French"),
    LanguageOption("🇬🇧", "English", "English"),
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
    settings: PlayerLocalSettings,
    liveCategoriesCount: Int,
    moviesCategoriesCount: Int,
    seriesCategoriesCount: Int,
    watchProgressCount: Int,
    onSelectLanguage: (String) -> Unit,
    onUpdateEpgShift: (Int) -> Unit,
    onUpdateTmdbKey: (String) -> Unit,
    onUpdateParental: (enabled: Boolean, pin: String) -> Unit,
    onClearRecentlyWatched: () -> Unit,
    onClearFavorites: () -> Unit,
    onClearWatchProgress: () -> Unit,
    onClearAllPlaylistsData: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler { onClose() }
    var activeTab by remember { mutableStateOf(SettingsTab.ACCOUNT) }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(DiamondProColors.BgMidnight)
            .padding(20.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Left Sidebar Menu Card
        Column(
            modifier = Modifier
                .weight(0.32f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(18.dp))
                .background(DiamondProColors.BgDeepPanel)
                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(DiamondProColors.GoldTint)
                        .border(1.dp, DiamondProColors.GoldBorder.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(18.dp))
                }
                Text("Paramètres", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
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
                            .focusable()
                            .clickable { activeTab = tab }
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
                            text = tab.title,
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
                .weight(0.68f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(18.dp))
                .background(DiamondProColors.BgDeepPanel)
                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(18.dp))
                .padding(22.dp)
        ) {
            when (activeTab) {
                SettingsTab.ACCOUNT -> AccountSettingsPane(
                    credentials = credentials,
                    planLabel = planLabel,
                    expiryDaysLabel = expiryDaysLabel,
                    isLifetime = isLifetime,
                    activePlaylist = activePlaylist,
                    onClose = onClose
                )
                SettingsTab.EPG_TMDB -> EpgAndTmdbSettingsPane(
                    epgShiftHours = settings.epgTimeShiftHours,
                    tmdbApiKey = settings.tmdbApiKey,
                    onUpdateEpgShift = onUpdateEpgShift,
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
    }
}

@Composable
private fun SettingsPaneHeader(title: String, subtitle: String, onClose: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
            Text(subtitle, color = DiamondProColors.TextSecondary, fontSize = 12.sp)
        }
        CloseCircleButton(onClick = onClose)
    }
    Spacer(Modifier.height(12.dp))
    HorizontalDivider(color = DiamondProColors.BorderSubtle)
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun AccountSettingsPane(
    credentials: DeviceCredentials,
    planLabel: String,
    expiryDaysLabel: String,
    isLifetime: Boolean,
    activePlaylist: SavedPlaylistConfig?,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SettingsPaneHeader("Compte & Licence", "Informations de votre appareil Diamond+ et statut de licence", onClose)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(DiamondProColors.SurfaceCard)
                    .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Tv, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                    Text("Appareil", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }

                CopyValueRow(
                    label = "Adresse MAC",
                    value = credentials.macAddress,
                    onCopy = { copyToClipboard(context, "MAC", credentials.macAddress) }
                )
                CopyValueRow(
                    label = "Device Key",
                    value = credentials.deviceKey,
                    onCopy = { copyToClipboard(context, "Device Key", credentials.deviceKey) }
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(DiamondProColors.SurfaceCard)
                    .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Person, contentDescription = null, tint = DiamondProColors.Emerald, modifier = Modifier.size(18.dp))
                    Text("Playlist Active", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Nom", color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                    Text(activePlaylist?.name ?: "Aucune", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Type", color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                    Text(
                        text = if (activePlaylist?.type == "xtream") "Xtream Codes" else if (activePlaylist != null) "M3U / M3U8" else "Démo",
                        color = DiamondProColors.Emerald,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Importation", color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                    Text("Illimitée (Room DB)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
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
                Text("Statut de la Licence", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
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
                        text = "Statut : Licence à vie (Active)",
                        color = DiamondProColors.Emerald,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Statut", color = DiamondProColors.TextSecondary, fontSize = 12.sp)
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
                    Text("Validité", color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                    Text(expiryDaysLabel, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Portail Web", color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                Text(
                    text = "Ouvrir le portail Manage Playlist",
                    color = DiamondProColors.GoldPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier.clickable {
                        openWebPortal(
                            context,
                            "${DiamondCloudSyncService.WEB_PORTAL_URL}/?mac=${credentials.macAddress}&key=${credentials.deviceKey}"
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
    tmdbApiKey: String,
    onUpdateEpgShift: (Int) -> Unit,
    onUpdateTmdbKey: (String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var tmdbDraft by remember(tmdbApiKey) { mutableStateOf(tmdbApiKey) }
    val systemZone = remember { ZoneId.systemDefault().id }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingsPaneHeader("Guide TV (EPG) & Métadonnées TMDB", "Synchronisation horaire locale et enrichissement automatique des fiches Films/Séries", onClose)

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
                    onClick = { onUpdateEpgShift((epgShiftHours - 1).coerceAtLeast(-12)) },
                    colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.BgMidnight)
                ) { Text("-1h", color = Color.White, fontWeight = FontWeight.Bold) }

                Button(
                    onClick = { onUpdateEpgShift(0) },
                    colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.SurfaceElevated)
                ) { Text("Auto (0h)", color = DiamondProColors.GoldPrimary, fontWeight = FontWeight.Bold) }

                Button(
                    onClick = { onUpdateEpgShift((epgShiftHours + 1).coerceAtMost(12)) },
                    colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.BgMidnight)
                ) { Text("+1h", color = Color.White, fontWeight = FontWeight.Bold) }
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
            Button(
                onClick = {
                    onUpdateTmdbKey(tmdbDraft.trim())
                    Toast.makeText(context, "Configuration TMDB enregistrée", Toast.LENGTH_SHORT).show()
                },
                colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary)
            ) {
                Text("Enregistrer la clé TMDB", color = Color(0xFF14110B), fontWeight = FontWeight.Bold)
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
                .clickable(onClick = onCopy)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(value, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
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
        SettingsPaneHeader("Langue", "Choisissez la langue d’affichage de l’application", onClose)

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
                    Text("LANGUE ACTIVE", color = DiamondProColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(activeOpt.nativeName, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            Icon(Icons.Rounded.Check, contentDescription = null, tint = DiamondProColors.GoldPrimary)
        }

        Spacer(Modifier.height(14.dp))

        SUPPORTED_LANGUAGES.chunked(2).forEach { pair ->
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
                            .clickable { onSelectLanguage(lang.nativeName) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(lang.flag, fontSize = 18.sp)
                            Column {
                                Text(lang.nativeName, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text(lang.englishName, color = DiamondProColors.TextSecondary, fontSize = 11.sp)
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
    onClose: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SettingsPaneHeader("Catégories chargées", "Vue d’ensemble des catégories synchronisées en base Room", onClose)

        val rows = listOf(
            Triple("Live TV", "Catégories de chaînes en direct synchronisées", liveCount),
            Triple("Films (VOD)", "Catégories de films disponibles sans limite", moviesCount),
            Triple("Séries", "Catégories de séries et saisons synchronisées", seriesCount)
        )

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEachIndexed { idx, (title, subtitle, count) ->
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
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
                            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(subtitle, color = DiamondProColors.TextSecondary, fontSize = 11.sp)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(DiamondProColors.GoldTint)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("$count catégories", color = DiamondProColors.GoldPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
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
                    .clickable { showPinDialog = true }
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
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SettingsPaneHeader("Données & Cache", "Nettoyez votre historique, vos favoris ou le cache local", onClose)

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

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(DiamondProColors.CrimsonTint)
                .border(1.dp, DiamondProColors.CrimsonBorder, RoundedCornerShape(14.dp))
                .padding(16.dp),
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
                    Text("Supprime playlists locales, cache Room, favoris et progression", color = DiamondProColors.TextSecondary, fontSize = 11.sp)
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(DiamondProColors.Crimson.copy(alpha = 0.25f))
                    .border(1.dp, DiamondProColors.CrimsonBorder, RoundedCornerShape(8.dp))
                    .clickable(onClick = onClearAll)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text("Tout effacer", color = Color(0xFFFCA5A5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                .clickable(onClick = onClick)
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(buttonText, color = DiamondProColors.Emerald, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// ============================================================================
// SCREEN 6: VOD MOVIES & SERIES CATALOG + FULL HD METADATA & DOWNLOAD SHEETS
// ============================================================================
@Composable
fun VodCatalogProScreen(
    title: String,
    isSeriesCatalog: Boolean,
    categories: List<CategoryEntity>,
    items: List<VodEntity>,
    downloads: List<DownloadItemEntity>,
    selectedCategoryId: String,
    searchQuery: String,
    onSelectCategory: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onReload: () -> Unit,
    onBack: () -> Unit,
    onOpenPlaylists: () -> Unit,
    onToggleFavorite: (VodEntity) -> Unit,
    onLoadMovieDetails: suspend (VodEntity) -> VodEntity,
    onLoadSeriesDetails: suspend (VodEntity) -> SeriesFullDetails,
    onDownloadItem: (id: String, title: String, subtitle: String, mediaType: String, posterUrl: String, streamUrl: String) -> Unit,
    onPlayStream: (mediaId: String, title: String, subtitle: String, posterUrl: String, streamUrl: String) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedMovie by remember { mutableStateOf<VodEntity?>(null) }
    var movieDetailLoading by remember { mutableStateOf(false) }

    var selectedSeries by remember { mutableStateOf<VodEntity?>(null) }
    var seriesDetail by remember { mutableStateOf<SeriesFullDetails?>(null) }
    var seriesLoading by remember { mutableStateOf(false) }

    val downloadsById = remember(downloads) { downloads.associateBy { it.id } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DiamondProColors.BgMidnight)
    ) {
        // Header Bar with Search & 1-Click Reload
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DiamondProColors.BgDeepPanel)
                .border(1.dp, DiamondProColors.BorderSubtle)
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable(onClick = onBack)
            ) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Retour", tint = Color.White)
                Text("$title (${items.size})", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            }
            DiamondProLogo(compact = true, showProBadge = true)
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                singleLine = true,
                placeholder = { Text("Rechercher dans $title...", color = DiamondProColors.TextSecondary, fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = DiamondProColors.TextSecondary, modifier = Modifier.size(16.dp)) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(48.dp)
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(DiamondProColors.GoldTint)
                    .border(1.dp, DiamondProColors.GoldPrimary, RoundedCornerShape(10.dp))
                    .clickable(onClick = onReload)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Actualiser", tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(16.dp))
                Text("Reload", color = DiamondProColors.GoldPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Category Strip
        if (categories.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                lazyItems(categories, key = { it.id }) { cat ->
                    val normalizedTarget = when (cat.id) {
                        "VOD_ALL", "SER_ALL" -> "ALL"
                        "VOD_FAV", "SER_FAV" -> "FAV"
                        else -> cat.id
                    }
                    val active = normalizedTarget == selectedCategoryId
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) DiamondProColors.GoldTint else DiamondProColors.SurfaceCard)
                            .border(
                                1.dp,
                                if (active) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle,
                                RoundedCornerShape(10.dp)
                            )
                            .focusable()
                            .clickable { onSelectCategory(normalizedTarget) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = cat.name,
                            color = if (active) DiamondProColors.GoldPrimary else Color.White,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (items.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Rounded.Movie, contentDescription = null, tint = DiamondProColors.TextMuted, modifier = Modifier.size(44.dp))
                Spacer(Modifier.height(10.dp))
                Text("Aucun contenu dans $title", color = DiamondProColors.TextSecondary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onOpenPlaylists,
                    colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary)
                ) {
                    Text("Gérer mes Playlists", color = Color(0xFF14110B), fontWeight = FontWeight.Bold)
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(148.dp),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(items, key = { it.id }) { item ->
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(DiamondProColors.SurfaceCard)
                            .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                            .focusable()
                            .clickable {
                                if (isSeriesCatalog || item.streamUrl.startsWith("xtream_series://")) {
                                    selectedSeries = item
                                    seriesDetail = null
                                    seriesLoading = true
                                    scope.launch {
                                        seriesDetail = onLoadSeriesDetails(item)
                                        seriesLoading = false
                                    }
                                } else {
                                    selectedMovie = item
                                    movieDetailLoading = true
                                    scope.launch {
                                        selectedMovie = onLoadMovieDetails(item)
                                        movieDetailLoading = false
                                    }
                                }
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.68f)
                                .background(DiamondProColors.SurfaceElevated)
                        ) {
                            AsyncImage(
                                model = item.posterUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (item.rating.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xCC0D101B))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("★ ${item.rating}", color = DiamondProColors.GoldPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            if (item.releaseYear.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xCC0D101B))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(item.releaseYear, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = item.title,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.genre.ifBlank { item.synopsis }.ifBlank { title },
                                color = DiamondProColors.TextSecondary,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    // FULL MOVIE DETAIL SHEET (Backdrop + Poster + Synopsis + Rating + Year + Duration + Genre + Director + Cast + Trailer + Download)
    val movie = selectedMovie
    if (movie != null) {
        val dl = downloadsById[movie.id]
        Dialog(
            onDismissRequest = { selectedMovie = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.90f)
                    .fillMaxHeight(0.88f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(DiamondProColors.BgDeepPanel)
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(20.dp))
            ) {
                // Full HD Backdrop Banner behind top area
                if (movie.backdropUrl.isNotBlank()) {
                    AsyncImage(
                        model = movie.backdropUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(230.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0x5508090D), DiamondProColors.BgDeepPanel)
                                )
                            )
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            AsyncImage(
                                model = movie.posterUrl,
                                contentDescription = movie.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(135.dp)
                                    .height(198.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(DiamondProColors.SurfaceElevated)
                                    .border(1.dp, DiamondProColors.GoldBorder, RoundedCornerShape(14.dp))
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(movie.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)

                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (movie.rating.isNotBlank()) {
                                        MetaPill("★ ${movie.rating}", DiamondProColors.GoldPrimary, DiamondProColors.GoldTint)
                                    }
                                    if (movie.releaseYear.isNotBlank()) {
                                        MetaPill(movie.releaseYear, Color.White, DiamondProColors.SurfaceCard)
                                    }
                                    if (movie.duration.isNotBlank()) {
                                        MetaPill(movie.duration, Color(0xFF38BDF8), DiamondProColors.SurfaceCard)
                                    }
                                    if (movie.containerExtension.isNotBlank()) {
                                        MetaPill(movie.containerExtension.uppercase(), DiamondProColors.Emerald, DiamondProColors.EmeraldTint)
                                    }
                                }

                                if (movie.genre.isNotBlank()) {
                                    Text("Genre : ${movie.genre}", color = DiamondProColors.GoldPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }

                                if (movieDetailLoading) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        CircularProgressIndicator(color = DiamondProColors.GoldPrimary, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                        Text("Chargement des informations complètes...", color = DiamondProColors.TextSecondary, fontSize = 11.sp)
                                    }
                                }

                                Text(
                                    text = movie.synopsis.ifBlank { "Aucune description disponible pour ce film." },
                                    color = Color(0xFFE2E8F0),
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp
                                )

                                if (movie.director.isNotBlank()) {
                                    Text("Réalisateur : ${movie.director}", color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                                }
                                if (movie.cast.isNotBlank()) {
                                    Text("Casting : ${movie.cast}", color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                                }
                            }
                        }

                        CloseCircleButton(onClick = { selectedMovie = null })
                    }

                    // Primary Action Buttons Row: Play + Download + Trailer + Favorite
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = {
                                selectedMovie = null
                                onPlayStream(movie.id, movie.title, movie.genre, movie.posterUrl, movie.streamUrl)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xFF14110B), modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Regarder le Film", color = Color(0xFF14110B), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                        }

                        Button(
                            onClick = {
                                onDownloadItem(
                                    movie.id,
                                    movie.title,
                                    listOfNotNull(movie.releaseYear.takeIf { it.isNotBlank() }, movie.genre.takeIf { it.isNotBlank() }).joinToString(" · "),
                                    "movie",
                                    movie.posterUrl,
                                    movie.streamUrl
                                )
                                Toast.makeText(context, "Téléchargement démarré — voir « Mes Téléchargements »", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8))
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(5.dp))
                            val dlText = when (dl?.status) {
                                "COMPLETED" -> "Téléchargé ✓"
                                "DOWNLOADING" -> "En cours (${dl.progressPercent}%)"
                                else -> "Télécharger"
                            }
                            Text(dlText, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        if (movie.trailerUrl.isNotBlank()) {
                            Button(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(movie.trailerUrl)))
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.SurfaceCard)
                            ) {
                                Icon(Icons.Rounded.SmartDisplay, contentDescription = null, tint = DiamondProColors.Crimson, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Bande-annonce", color = Color.White, fontSize = 12.sp)
                            }
                        }

                        Button(
                            onClick = {
                                onToggleFavorite(movie)
                                selectedMovie = movie.copy(isFavorite = !movie.isFavorite)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.SurfaceCard)
                        ) {
                            Icon(
                                if (movie.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = null,
                                tint = DiamondProColors.GoldPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(if (movie.isFavorite) "Favori" else "Ajouter Favoris", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    // FULL SERIES DETAIL SHEET (Backdrop + Poster + Metadata + Seasons Tabs + Episodes with Thumbnail, Duration & Download)
    val series = selectedSeries
    if (series != null) {
        val det = seriesDetail
        val episodes = det?.episodes.orEmpty()
        val seasons = remember(episodes) { episodes.map { it.seasonNumber }.distinct() }
        var activeSeason by remember(seasons) { mutableStateOf(seasons.firstOrNull() ?: "1") }
        val seasonEpisodes = remember(episodes, activeSeason) {
            if (seasons.isEmpty()) emptyList() else episodes.filter { it.seasonNumber == activeSeason }
        }

        Dialog(
            onDismissRequest = { selectedSeries = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .fillMaxHeight(0.90f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(DiamondProColors.BgDeepPanel)
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(20.dp))
            ) {
                val backdrop = det?.backdropUrl?.ifBlank { series.backdropUrl }.orEmpty()
                if (backdrop.isNotBlank()) {
                    AsyncImage(
                        model = backdrop,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(200.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .background(Brush.verticalGradient(listOf(Color(0x5508090D), DiamondProColors.BgDeepPanel)))
                    )
                }

                Column(
                    modifier = Modifier.fillMaxSize().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Top Series Info Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            AsyncImage(
                                model = det?.posterUrl?.ifBlank { series.posterUrl } ?: series.posterUrl,
                                contentDescription = series.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(105.dp)
                                    .height(150.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(DiamondProColors.SurfaceElevated)
                            )

                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(series.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val rating = det?.rating?.ifBlank { series.rating }.orEmpty()
                                    val year = det?.releaseYear?.ifBlank { series.releaseYear }.orEmpty()
                                    val genre = det?.genre?.ifBlank { series.genre }.orEmpty()
                                    if (rating.isNotBlank()) MetaPill("★ $rating", DiamondProColors.GoldPrimary, DiamondProColors.GoldTint)
                                    if (year.isNotBlank()) MetaPill(year, Color.White, DiamondProColors.SurfaceCard)
                                    if (genre.isNotBlank()) MetaPill(genre, Color(0xFF38BDF8), DiamondProColors.SurfaceCard)
                                }
                                Text(
                                    text = det?.plot?.ifBlank { series.synopsis }?.ifBlank { "Sélectionnez une saison et un épisode ci-dessous." } ?: series.synopsis,
                                    color = Color(0xFFE2E8F0),
                                    fontSize = 12.sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val castText = det?.cast?.ifBlank { series.cast }.orEmpty()
                                val dirText = det?.director?.ifBlank { series.director }.orEmpty()
                                if (dirText.isNotBlank() || castText.isNotBlank()) {
                                    Text(
                                        text = listOfNotNull(
                                            dirText.takeIf { it.isNotBlank() }?.let { "Réal. : $it" },
                                            castText.takeIf { it.isNotBlank() }?.let { "Casting : $it" }
                                        ).joinToString(" · "),
                                        color = DiamondProColors.TextSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                val trailer = det?.trailerUrl?.ifBlank { series.trailerUrl }.orEmpty()
                                if (trailer.isNotBlank()) {
                                    Text(
                                        text = "▶ Voir la Bande-annonce",
                                        color = DiamondProColors.GoldPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable {
                                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(trailer))) }
                                        }
                                    )
                                }
                            }
                        }

                        CloseCircleButton(onClick = { selectedSeries = null })
                    }

                    // Season Selector Strip
                    if (seasons.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            lazyItems(seasons) { seasonNum ->
                                val selected = seasonNum == activeSeason
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) DiamondProColors.GoldTint else DiamondProColors.SurfaceCard)
                                        .border(1.dp, if (selected) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
                                        .clickable { activeSeason = seasonNum }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "Saison $seasonNum",
                                        color = if (selected) DiamondProColors.GoldPrimary else Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // Episodes List
                    if (seriesLoading) {
                        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = DiamondProColors.GoldPrimary)
                        }
                    } else if (seasonEpisodes.isEmpty()) {
                        // Direct M3U series item fallback
                        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Button(
                                onClick = {
                                    selectedSeries = null
                                    onPlayStream(series.id, series.title, series.genre, series.posterUrl, series.streamUrl)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary)
                            ) {
                                Text("Lire la vidéo", color = Color(0xFF14110B), fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().weight(1f)
                        ) {
                            lazyItems(seasonEpisodes, key = { "${it.seasonNumber}_${it.id}" }) { ep: SeriesEpisodeItem ->
                                val epDlId = "ep_${series.id}_${ep.id}"
                                val epDl = downloadsById[epDlId]
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(DiamondProColors.SurfaceCard)
                                        .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(12.dp))
                                        .clickable {
                                            selectedSeries = null
                                            onPlayStream(
                                                epDlId,
                                                "${series.title} — S${ep.seasonNumber}E${ep.episodeNum}",
                                                ep.title,
                                                ep.thumbnailUrl.ifBlank { series.posterUrl },
                                                ep.streamUrl
                                            )
                                        }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    AsyncImage(
                                        model = ep.thumbnailUrl.ifBlank { series.posterUrl },
                                        contentDescription = ep.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .width(92.dp)
                                            .height(56.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(DiamondProColors.SurfaceElevated)
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "S${ep.seasonNumber} · Épisode ${ep.episodeNum} — ${ep.title}",
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val meta = listOfNotNull(
                                            ep.duration.takeIf { it.isNotBlank() },
                                            ep.plot.takeIf { it.isNotBlank() }
                                        ).joinToString(" · ")
                                        if (meta.isNotBlank()) {
                                            Text(
                                                text = meta,
                                                color = DiamondProColors.TextSecondary,
                                                fontSize = 11.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    // Episode Download Button
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF1D4ED8))
                                            .clickable {
                                                onDownloadItem(
                                                    epDlId,
                                                    "${series.title} — S${ep.seasonNumber}E${ep.episodeNum}",
                                                    ep.title,
                                                    "episode",
                                                    ep.thumbnailUrl.ifBlank { series.posterUrl },
                                                    ep.streamUrl
                                                )
                                                Toast.makeText(context, "Téléchargement épisode démarré", Toast.LENGTH_SHORT).show()
                                            }
                                            .padding(horizontal = 10.dp, vertical = 7.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(Icons.Rounded.Download, contentDescription = "Télécharger", tint = Color.White, modifier = Modifier.size(14.dp))
                                            Text(
                                                text = when (epDl?.status) {
                                                    "COMPLETED" -> "Prêt ✓"
                                                    "DOWNLOADING" -> "${epDl.progressPercent}%"
                                                    else -> "Télécharger"
                                                },
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Lire", tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(22.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaPill(label: String, textColor: Color, bgColor: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(label, color = textColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}
