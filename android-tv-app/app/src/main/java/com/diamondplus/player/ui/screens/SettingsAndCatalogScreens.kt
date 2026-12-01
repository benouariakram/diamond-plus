package com.diamondplus.player.ui.screens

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
import coil.compose.AsyncImage
import com.diamondplus.player.core.identity.DeviceCredentials
import com.diamondplus.player.data.local.CategoryEntity
import com.diamondplus.player.data.local.PlayerLocalSettings
import com.diamondplus.player.data.local.SavedPlaylistConfig
import com.diamondplus.player.data.local.VodEntity
import com.diamondplus.player.data.remote.DiamondCloudSyncService
import com.diamondplus.player.data.remote.SeriesEpisodeItem
import com.diamondplus.player.ui.theme.*
import kotlinx.coroutines.launch

private enum class SettingsTab(val title: String, val icon: ImageVector) {
    ACCOUNT("Account", Icons.Rounded.Person),
    LANGUAGE("Language", Icons.Rounded.Language),
    HIDE_CATEGORIES("Hide Categories", Icons.Rounded.VisibilityOff),
    PARENTAL("Parental Control", Icons.Rounded.Shield),
    CLEAR_DATA("Clear Data", Icons.Rounded.Delete)
}

private data class LanguageOption(
    val flag: String,
    val nativeName: String,
    val englishName: String
)

private val SUPPORTED_LANGUAGES = listOf(
    LanguageOption("🇬🇧", "English", "English"),
    LanguageOption("🇫🇷", "Français", "French"),
    LanguageOption("🇸🇦", "Arabic", "Arabic"),
    LanguageOption("🇪🇸", "Español", "Spanish"),
    LanguageOption("🇵🇹", "Português", "Portuguese"),
    LanguageOption("🇷🇺", "Russkiy", "Russian"),
    LanguageOption("🇮🇹", "Italiano", "Italian"),
    LanguageOption("🇬🇷", "Ellinika", "Greek")
)

// ============================================================================
// SCREEN 5: 2-PANE SETTINGS MODAL (All 5 Tabs matching Reference Screenshots)
// ============================================================================
@Composable
fun SettingsProScreen(
    credentials: DeviceCredentials,
    planLabel: String,
    expiryDaysLabel: String,
    activePlaylist: SavedPlaylistConfig?,
    settings: PlayerLocalSettings,
    liveCategoriesCount: Int,
    moviesCategoriesCount: Int,
    seriesCategoriesCount: Int,
    onSelectLanguage: (String) -> Unit,
    onUpdateParental: (enabled: Boolean, pin: String) -> Unit,
    onClearRecentlyWatched: () -> Unit,
    onClearFavorites: () -> Unit,
    onClearWatchProgress: () -> Unit,
    onClearAllPlaylistsData: () -> Unit,
    onClose: () -> Unit
) {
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
                Text("Settings", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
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
                    activePlaylist = activePlaylist,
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
            Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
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
    activePlaylist: SavedPlaylistConfig?,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SettingsPaneHeader("Account Info", "Manage your device and playlist access", onClose)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Device Info Card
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
                    Text("Device Info", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }

                CopyValueRow(
                    label = "MAC",
                    value = credentials.macAddress,
                    onCopy = { copyToClipboard(context, "MAC", credentials.macAddress) }
                )
                CopyValueRow(
                    label = "Device Key",
                    value = credentials.deviceKey,
                    onCopy = { copyToClipboard(context, "Device Key", credentials.deviceKey) }
                )
            }

            // Playlist Info Card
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
                    Text("Playlist Info", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Username", color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                    Text(activePlaylist?.username?.ifBlank { activePlaylist.name } ?: "demo", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Status", color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                    Text(
                        text = if (activePlaylist != null) "Active" else "Demo",
                        color = DiamondProColors.Emerald,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Expires In", color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                    Text("Unlimited", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // App Info Status Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(DiamondProColors.SurfaceCard)
                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(18.dp))
                Text("App Info Status", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Status", color = DiamondProColors.TextSecondary, fontSize = 12.sp)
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
                Text("Expiry Date", color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                Text(expiryDaysLabel, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Website", color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                Text(
                    text = "Open Diamond+ Web Portal",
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
                Text("Copy", color = DiamondProColors.TextSecondary, fontSize = 11.sp)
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
        SettingsPaneHeader("Language", "Select your preferred language", onClose)

        // Current Language Gold Card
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
                    Text("CURRENT LANGUAGE", color = DiamondProColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(activeOpt.nativeName, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            Icon(Icons.Rounded.Check, contentDescription = null, tint = DiamondProColors.GoldPrimary)
        }

        Spacer(Modifier.height(14.dp))

        // 2-Column Grid of Languages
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
        SettingsPaneHeader("Hide Categories", "Open a category manager to show, hide, and reorder categories", onClose)

        val rows = listOf(
            Triple("Live TV", "Show, hide, and reorder live TV categories", liveCount),
            Triple("Movies", "Show, hide, and reorder movie categories", moviesCount),
            Triple("Series", "Show, hide, and reorder series categories", seriesCount)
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

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(DiamondProColors.GoldTint)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("$count categories", color = DiamondProColors.GoldPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = DiamondProColors.TextSecondary)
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
        SettingsPaneHeader("Parental Control", "Lock adult categories and streams behind a PIN", onClose)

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
                        Text("PARENTAL LOCK", color = DiamondProColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(if (enabled) "Enabled (PIN: ••••)" else "Disabled", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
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
                        Text("Setup Parental PIN", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text("Choose a PIN to secure adult streams", color = DiamondProColors.TextSecondary, fontSize = 12.sp)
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
    onClearRecent: () -> Unit,
    onClearFavorites: () -> Unit,
    onClearProgress: () -> Unit,
    onClearAll: () -> Unit,
    onClose: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SettingsPaneHeader("Clear Data", "Remove cached data from your device. This action cannot be undone.", onClose)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ClearMetricCard(
                title = "Recently Watching",
                description = "Clear your recently watched history for Live TV, Movies, and Series",
                buttonText = if (recentCount > 0) "Clear ($recentCount)" else "No Data",
                onClick = onClearRecent,
                modifier = Modifier.weight(1f)
            )
            ClearMetricCard(
                title = "Favorites",
                description = "Remove all saved favorites from Live TV, Movies, and Series",
                buttonText = if (favoritesCount > 0) "Clear ($favoritesCount)" else "No Data",
                onClick = onClearFavorites,
                modifier = Modifier.weight(1f)
            )
            ClearMetricCard(
                title = "Watch Progress",
                description = "Clear saved playback positions for Movies and Series episodes",
                buttonText = "No Data",
                onClick = onClearProgress,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(14.dp))

        // Crimson Danger Bottom Card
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
                    Text("Clear All Playlists Data", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text("Wipes favorites, history and progress across every playlist, not just this one", color = DiamondProColors.TextSecondary, fontSize = 11.sp)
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
                Text("Clear All", color = Color(0xFFFCA5A5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
// SCREEN 6: VOD MOVIES & SERIES CATALOG SCREEN (With Posters, Categories & Episodes)
// ============================================================================
@Composable
fun VodCatalogProScreen(
    title: String,
    categories: List<CategoryEntity>,
    items: List<VodEntity>,
    onBack: () -> Unit,
    onOpenPlaylists: () -> Unit,
    onLoadSeriesEpisodes: suspend (String) -> List<SeriesEpisodeItem>,
    onPlayStream: (title: String, subtitle: String, streamUrl: String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var search by remember { mutableStateOf("") }
    var selectedCatId by remember { mutableStateOf("ALL") }

    var selectedSeriesForEpisodes by remember { mutableStateOf<VodEntity?>(null) }
    var episodesLoading by remember { mutableStateOf(false) }
    var seriesEpisodes by remember { mutableStateOf<List<SeriesEpisodeItem>>(emptyList()) }

    val filtered = remember(items, selectedCatId, search) {
        items.filter { item ->
            (selectedCatId == "ALL" || item.categoryId == selectedCatId) &&
                (search.isBlank() || item.title.contains(search, ignoreCase = true))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DiamondProColors.BgMidnight)
    ) {
        // Sleek Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DiamondProColors.BgDeepPanel)
                .border(1.dp, DiamondProColors.BorderSubtle)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable(onClick = onBack)
            ) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Back", tint = Color.White)
                Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            }
            DiamondProLogo(compact = true, showProBadge = true)
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                singleLine = true,
                placeholder = { Text("Search ${title.lowercase()}...", color = DiamondProColors.TextSecondary, fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = DiamondProColors.TextSecondary, modifier = Modifier.size(16.dp)) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(48.dp)
            )
        }

        // Horizontal Category Filter Strip
        if (categories.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                lazyItems(categories, key = { it.id }) { cat ->
                    val active = cat.id == selectedCatId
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
                            .clickable { selectedCatId = cat.id }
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

        if (filtered.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Rounded.Movie, contentDescription = null, tint = DiamondProColors.TextMuted, modifier = Modifier.size(44.dp))
                Spacer(Modifier.height(10.dp))
                Text("No $title available", color = DiamondProColors.TextSecondary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onOpenPlaylists,
                    colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary)
                ) {
                    Text("Add Playlist", color = Color(0xFF14110B), fontWeight = FontWeight.Bold)
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(152.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered, key = { it.id }) { item ->
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(DiamondProColors.SurfaceCard)
                            .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                            .focusable()
                            .clickable {
                                if (item.streamUrl.startsWith("xtream_series://")) {
                                    selectedSeriesForEpisodes = item
                                    episodesLoading = true
                                    seriesEpisodes = emptyList()
                                    scope.launch {
                                        seriesEpisodes = onLoadSeriesEpisodes(item.streamUrl)
                                        episodesLoading = false
                                    }
                                } else {
                                    onPlayStream(item.title, item.synopsis, item.streamUrl)
                                }
                            }
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(132.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(DiamondProColors.SurfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            if (item.posterUrl.startsWith("http")) {
                                AsyncImage(
                                    model = item.posterUrl,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(34.dp))
                            }
                        }
                        Text(item.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("★ ${item.rating} · ${item.mediaType.uppercase()}", color = DiamondProColors.GoldPrimary, fontSize = 10.sp)
                    }
                }
            }
        }
    }

    selectedSeriesForEpisodes?.let { series ->
        Dialog(onDismissRequest = { selectedSeriesForEpisodes = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(DiamondProColors.SurfaceCard)
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(18.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = series.title,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    CloseCircleButton(onClick = { selectedSeriesForEpisodes = null })
                }

                when {
                    episodesLoading -> {
                        Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = DiamondProColors.GoldPrimary)
                        }
                    }
                    seriesEpisodes.isEmpty() -> {
                        Text(
                            text = "Aucun épisode retourné par le serveur Xtream pour cette série.",
                            color = DiamondProColors.TextSecondary,
                            fontSize = 13.sp
                        )
                    }
                    else -> {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            lazyItems(seriesEpisodes, key = { it.id }) { ep ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(DiamondProColors.BgMidnight)
                                        .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
                                        .clickable {
                                            selectedSeriesForEpisodes = null
                                            onPlayStream("${series.title} — S${ep.seasonNumber}E${ep.episodeNum}", ep.title, ep.streamUrl)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "S${ep.seasonNumber} · Ep ${ep.episodeNum}",
                                            color = DiamondProColors.GoldPrimary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = ep.title,
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = DiamondProColors.GoldPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
