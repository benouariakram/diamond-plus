package com.diamondplus.player.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.diamondplus.player.ui.theme.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DiamondTopNavTab {
    HOME,
    LIVE_TV,
    MOVIES,
    SERIES,
    SPORTS
}

@Composable
fun DiamondTopNavBar(
    activeTab: DiamondTopNavTab,
    onSelectHome: () -> Unit,
    onSelectLiveTv: () -> Unit,
    onSelectMovies: () -> Unit,
    onSelectSeries: () -> Unit,
    onSelectSports: () -> Unit,
    onOpenSearch: (() -> Unit)? = null,
    onOpenPlaylists: (() -> Unit)? = null,
    onOpenSettings: (() -> Unit)? = null,
    onOpenAccountInfo: (() -> Unit)? = null,
    onOpenMultiScreen: (() -> Unit)? = null,
    onOpenRecordings: (() -> Unit)? = null,
    onOpenDownloads: (() -> Unit)? = null,
    onReload: (() -> Unit)? = null,
    onOpenUpgrade: (() -> Unit)? = null,
    statusLabel: String = "",
    isLifetime: Boolean = false,
    downloadsCount: Int = 0,
    recordingsCount: Int = 0,
    transparentOverlay: Boolean = false,
    modifier: Modifier = Modifier
) {
    val layoutClass = rememberDeviceLayoutClass()
    val isCompact = layoutClass == DeviceLayoutClass.COMPACT_PORTRAIT
    val appearance = LocalAppearancePrefs.current
    var showAccountPopup by remember { mutableStateOf(false) }

    var nowText by remember { mutableStateOf("") }
    LaunchedEffect(appearance.timeFormat) {
        val pattern = if (appearance.timeFormat.equals("12h", ignoreCase = true)) "hh:mm a" else "HH:mm"
        val formatter = SimpleDateFormat(pattern, Locale.getDefault())
        while (true) {
            nowText = formatter.format(Date())
            delay(15_000L)
        }
    }

    val barBackground = if (transparentOverlay) {
        Brush.verticalGradient(
            colors = listOf(
                DiamondProColors.BgMidnight.copy(alpha = 0.92f),
                DiamondProColors.BgMidnight.copy(alpha = 0.58f),
                Color.Transparent
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                DiamondProColors.BgDeepSlate.copy(alpha = 0.98f),
                DiamondProColors.BgMidnight.copy(alpha = 0.96f)
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(barBackground)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isCompact) 58.dp else 66.dp)
                .padding(horizontal = if (isCompact) 12.dp else 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: Brand Logo
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) {
                        if (activeTab != DiamondTopNavTab.HOME) onSelectHome()
                    }
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            ) {
                DiamondProLogo(
                    compact = true,
                    showProBadge = false,
                    showText = !isCompact
                )
            }

            // Center: Primary Navigation Tabs
            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(horizontal = if (isCompact) 6.dp else 16.dp)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isCompact) 4.dp else 10.dp)
            ) {
                TopNavTabItem(
                    label = tr("Home", "Accueil"),
                    icon = Icons.Rounded.Home,
                    selected = activeTab == DiamondTopNavTab.HOME,
                    compact = isCompact,
                    onClick = onSelectHome
                )
                TopNavTabItem(
                    label = tr("Live TV", "Live TV"),
                    icon = Icons.Rounded.LiveTv,
                    selected = activeTab == DiamondTopNavTab.LIVE_TV,
                    compact = isCompact,
                    onClick = onSelectLiveTv
                )
                TopNavTabItem(
                    label = tr("Movies", "Films"),
                    icon = Icons.Rounded.Movie,
                    selected = activeTab == DiamondTopNavTab.MOVIES,
                    compact = isCompact,
                    onClick = onSelectMovies
                )
                TopNavTabItem(
                    label = tr("Series", "Séries"),
                    icon = Icons.Rounded.Tv,
                    selected = activeTab == DiamondTopNavTab.SERIES,
                    compact = isCompact,
                    onClick = onSelectSeries
                )
                TopNavTabItem(
                    label = tr("Sports", "Sports"),
                    icon = Icons.Rounded.SportsSoccer,
                    selected = activeTab == DiamondTopNavTab.SPORTS,
                    compact = isCompact,
                    onClick = onSelectSports
                )
            }

            // Right: Search, Playlists, Live Clock, Account Menu
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isCompact) 6.dp else 10.dp)
            ) {
                if (onOpenSearch != null) {
                    TopBarIconCircle(
                        icon = Icons.Rounded.Search,
                        contentDescription = tr("Search", "Rechercher"),
                        onClick = onOpenSearch
                    )
                }
                if (onOpenPlaylists != null && !isCompact) {
                    TopBarIconCircle(
                        icon = Icons.Rounded.PlaylistPlay,
                        contentDescription = tr("My playlists", "Mes playlists"),
                        onClick = onOpenPlaylists
                    )
                }
                if (!isCompact && nowText.isNotEmpty()) {
                    Text(
                        text = nowText,
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
                TopBarIconCircle(
                    icon = Icons.Rounded.Person,
                    contentDescription = tr("Account menu", "Menu compte"),
                    highlighted = showAccountPopup,
                    onClick = { showAccountPopup = true }
                )
            }
        }

        if (!transparentOverlay) {
            HorizontalDivider(
                thickness = 1.dp,
                color = DiamondProColors.BorderSubtle.copy(alpha = 0.55f)
            )
        }
    }

    if (showAccountPopup) {
        DiamondFloatingAccountMenuDialog(
            statusLabel = statusLabel,
            isLifetime = isLifetime,
            downloadsCount = downloadsCount,
            recordingsCount = recordingsCount,
            onDismiss = { showAccountPopup = false },
            onReload = onReload,
            onOpenAccountInfo = onOpenAccountInfo,
            onOpenPlaylists = onOpenPlaylists,
            onOpenMultiScreen = onOpenMultiScreen,
            onOpenRecordings = onOpenRecordings,
            onOpenDownloads = onOpenDownloads,
            onOpenSettings = onOpenSettings,
            onOpenUpgrade = onOpenUpgrade
        )
    }
}

@Composable
private fun TopNavTabItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit
) {
    val activeColor = DiamondProColors.GoldPrimary
    val contentColor = if (selected) activeColor else Color.White.copy(alpha = 0.78f)
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) activeColor.copy(alpha = 0.10f) else Color.Transparent
            )
            .tvFocusableClickable(shape = RoundedCornerShape(10.dp), onClick = onClick)
            .padding(horizontal = if (compact) 8.dp else 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 7.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(if (compact) 17.dp else 19.dp)
            )
            Text(
                text = label,
                color = contentColor,
                fontSize = if (compact) 13.sp else 15.5.sp,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .width(if (selected) (if (compact) 26.dp else 40.dp) else 0.dp)
                .height(2.5.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(if (selected) activeColor else Color.Transparent)
        )
    }
}

@Composable
private fun TopBarIconCircle(
    icon: ImageVector,
    contentDescription: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(
                if (highlighted) DiamondProColors.GoldPrimary.copy(alpha = 0.22f)
                else DiamondProColors.SurfaceCard.copy(alpha = 0.85f)
            )
            .border(
                width = 1.dp,
                color = if (highlighted) DiamondProColors.GoldPrimary else DiamondProColors.BorderLight.copy(alpha = 0.6f),
                shape = CircleShape
            )
            .tvFocusableClickable(shape = CircleShape, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (highlighted) DiamondProColors.GoldPrimary else Color.White,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun DiamondFloatingAccountMenuDialog(
    statusLabel: String,
    isLifetime: Boolean,
    downloadsCount: Int,
    recordingsCount: Int,
    onDismiss: () -> Unit,
    onReload: (() -> Unit)?,
    onOpenAccountInfo: (() -> Unit)?,
    onOpenPlaylists: (() -> Unit)?,
    onOpenMultiScreen: (() -> Unit)?,
    onOpenRecordings: (() -> Unit)?,
    onOpenDownloads: (() -> Unit)?,
    onOpenSettings: (() -> Unit)?,
    onOpenUpgrade: (() -> Unit)?
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ImmersiveDialogBars()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x66000000))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .padding(top = 68.dp, end = 22.dp, bottom = 20.dp, start = 20.dp),
            contentAlignment = Alignment.TopEnd
        ) {
            Column(
                modifier = Modifier
                    .width(290.dp)
                    .shadow(24.dp, RoundedCornerShape(18.dp))
                    .clip(RoundedCornerShape(18.dp))
                    .background(DiamondProColors.BgDeepSlate.copy(alpha = 0.98f))
                    .border(
                        BorderStroke(1.dp, DiamondProColors.BorderLight.copy(alpha = 0.65f)),
                        RoundedCornerShape(18.dp)
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .padding(vertical = 12.dp)
            ) {
                // Account status header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(DiamondProColors.GoldPrimary.copy(alpha = 0.18f))
                            .border(1.dp, DiamondProColors.GoldPrimary.copy(alpha = 0.55f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = DiamondProColors.GoldPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("My account", "Mon compte"),
                            color = Color.White,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(DiamondProColors.SuccessGreen)
                            )
                            Text(
                                text = statusLabel.ifBlank {
                                    if (isLifetime) tr("Lifetime Active", "Actif à vie")
                                    else tr("Active", "Actif")
                                },
                                color = DiamondProColors.SuccessGreen,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (!isLifetime && onOpenUpgrade != null) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(DiamondProColors.GoldPrimary.copy(alpha = 0.16f))
                                .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) {
                                    onDismiss()
                                    onOpenUpgrade()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WorkspacePremium,
                                contentDescription = tr("Upgrade", "Activer"),
                                tint = DiamondProColors.GoldPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = DiamondProColors.BorderSubtle
                )

                if (onReload != null) {
                    AccountMenuRow(
                        icon = Icons.Rounded.Refresh,
                        label = tr("Refresh", "Actualiser"),
                        onClick = {
                            onDismiss()
                            onReload()
                        }
                    )
                }
                if (onOpenAccountInfo != null) {
                    AccountMenuRow(
                        icon = Icons.Rounded.Person,
                        label = tr("My account", "Mon compte"),
                        onClick = {
                            onDismiss()
                            onOpenAccountInfo()
                        }
                    )
                }
                if (onOpenPlaylists != null) {
                    AccountMenuRow(
                        icon = Icons.Rounded.PlaylistPlay,
                        label = tr("My playlists", "Mes playlists"),
                        onClick = {
                            onDismiss()
                            onOpenPlaylists()
                        }
                    )
                }
                if (onOpenMultiScreen != null) {
                    AccountMenuRow(
                        icon = Icons.Rounded.GridView,
                        label = tr("Multi-Screen", "Multi-Écran"),
                        onClick = {
                            onDismiss()
                            onOpenMultiScreen()
                        }
                    )
                }
                if (onOpenRecordings != null) {
                    AccountMenuRow(
                        icon = Icons.Rounded.FiberManualRecord,
                        label = tr("Recordings", "Enregistrements"),
                        badge = if (recordingsCount > 0) recordingsCount.toString() else null,
                        onClick = {
                            onDismiss()
                            onOpenRecordings()
                        }
                    )
                }
                if (onOpenDownloads != null) {
                    AccountMenuRow(
                        icon = Icons.Rounded.Download,
                        label = tr("Downloads", "Téléchargements"),
                        badge = if (downloadsCount > 0) downloadsCount.toString() else null,
                        onClick = {
                            onDismiss()
                            onOpenDownloads()
                        }
                    )
                }
                if (onOpenSettings != null) {
                    AccountMenuRow(
                        icon = Icons.Rounded.Settings,
                        label = tr("Settings", "Paramètres"),
                        onClick = {
                            onDismiss()
                            onOpenSettings()
                        }
                    )
                }
                if (!isLifetime && onOpenUpgrade != null) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 6.dp),
                        color = DiamondProColors.BorderSubtle
                    )
                    AccountMenuRow(
                        icon = Icons.Rounded.WorkspacePremium,
                        label = tr("Activate license", "Activer la licence"),
                        accentTint = DiamondProColors.GoldPrimary,
                        onClick = {
                            onDismiss()
                            onOpenUpgrade()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountMenuRow(
    icon: ImageVector,
    label: String,
    badge: String? = null,
    accentTint: Color? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(10.dp))
            .tvFocusableClickable(shape = RoundedCornerShape(10.dp), onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = accentTint ?: DiamondProColors.TextSecondary,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            color = accentTint ?: Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!badge.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(DiamondProColors.GoldPrimary.copy(alpha = 0.18f))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = badge,
                    color = DiamondProColors.GoldPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
