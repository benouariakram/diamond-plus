package com.diamondplus.player.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.diamondplus.player.BuildConfig
import com.diamondplus.player.core.identity.DeviceCredentials
import com.diamondplus.player.data.local.DEFAULT_BOTTOM_BAR_ITEMS
import com.diamondplus.player.data.local.PlayerLocalSettings
import com.diamondplus.player.ui.theme.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun ExtraPaneHeader(title: String, subtitle: String, onClose: () -> Unit) {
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
internal fun SettingsSectionLabel(text: String) {
    Text(
        text = text.uppercase(Locale.US),
        color = DiamondProColors.TextMuted,
        fontSize = 12.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 1.2.sp,
        modifier = Modifier.padding(start = 2.dp, top = 10.dp, bottom = 8.dp)
    )
}

@Composable
internal fun SettingsActionCardRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    valueText: String = "",
    badgeText: String = "",
    trailingIcon: ImageVector = Icons.Rounded.ChevronRight,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(DiamondProColors.SurfaceCard)
            .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
            .tvFocusableClickable(shape = RoundedCornerShape(14.dp), onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(DiamondProColors.SurfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = DiamondProColors.TextSecondary, modifier = Modifier.size(20.dp))
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (badgeText.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(DiamondProColors.GoldTint)
                            .border(1.dp, DiamondProColors.GoldBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = badgeText,
                            color = DiamondProColors.GoldPrimary,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = DiamondProColors.TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (valueText.isNotBlank()) {
                Text(
                    text = valueText,
                    color = DiamondProColors.GoldPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = DiamondProColors.TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
internal fun SettingsSwitchCardRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(DiamondProColors.SurfaceCard)
            .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
            .tvFocusableClickable(shape = RoundedCornerShape(14.dp)) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(DiamondProColors.SurfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = DiamondProColors.TextSecondary, modifier = Modifier.size(20.dp))
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                color = DiamondProColors.TextSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = DiamondProColors.GoldPrimary,
                uncheckedThumbColor = DiamondProColors.TextSecondary,
                uncheckedTrackColor = DiamondProColors.BgMidnight
            )
        )
    }
}

@Composable
internal fun OptionPickerDialog(
    title: String,
    options: List<Triple<String, String, String>>, // key, label, subtitle
    selectedKey: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        ImmersiveDialogBars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(DiamondProColors.BgDeepPanel)
                .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(20.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                CloseCircleButton(onClick = onDismiss)
            }
            HorizontalDivider(color = DiamondProColors.BorderSubtle)
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                options.forEach { (key, label, sub) ->
                    val isSelected = key.equals(selectedKey, ignoreCase = true)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(13.dp))
                            .background(if (isSelected) DiamondProColors.GoldTint else DiamondProColors.SurfaceCard)
                            .border(
                                1.dp,
                                if (isSelected) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle,
                                RoundedCornerShape(13.dp)
                            )
                            .tvFocusableClickable(shape = RoundedCornerShape(13.dp)) {
                                onSelect(key)
                                onDismiss()
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = label,
                                color = if (isSelected) Color.White else DiamondProColors.TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (sub.isNotBlank()) {
                                Text(
                                    text = sub,
                                    color = DiamondProColors.TextSecondary,
                                    fontSize = 13.sp,
                                    lineHeight = 17.sp
                                )
                            }
                        }
                        Icon(
                            imageVector = if (isSelected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (isSelected) DiamondProColors.GoldPrimary else DiamondProColors.TextMuted,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// 1. APPEARANCE SETTINGS PANE (15 Themes, Visuals, Font, Text Size, Posters Only, Bottom Bar)
// ============================================================================
@Composable
fun AppearanceSettingsPane(
    settings: PlayerLocalSettings,
    onUpdateSettings: (PlayerLocalSettings) -> Unit,
    onClose: () -> Unit
) {
    var showVisualProfileDialog by remember { mutableStateOf(false) }
    var showFontDialog by remember { mutableStateOf(false) }
    var showFontWeightDialog by remember { mutableStateOf(false) }
    var showBottomBarDialog by remember { mutableStateOf(false) }

    val visualProfileLabel = when (settings.visualProfile) {
        "full" -> tr("Full", "Complet")
        "balanced" -> tr("Balanced", "Équilibré")
        "minimal" -> tr("Minimal", "Minimal")
        else -> tr("Auto", "Auto")
    }
    val fontLabel = when (settings.fontFamilyChoice) {
        "sans" -> "Sans-Serif"
        "serif" -> "Serif"
        "mono" -> "Monospace"
        else -> tr("Theme's font", "Police du thème")
    }
    val fontWeightLabel = when (settings.fontWeightChoice) {
        "light" -> tr("Light", "Fin")
        "bold" -> tr("Bold", "Gras")
        else -> tr("Regular", "Normal")
    }

    val allBottomBarSpecs = listOf(
        "live_tv" to tr("Live TV", "Live TV"),
        "movies" to tr("Movies", "Films"),
        "series" to tr("Series", "Séries"),
        "sports" to tr("Sports", "Sports"),
        "multi_screen" to tr("Multi-Screen", "Multi-Écran"),
        "recordings" to tr("Recordings", "Enregistrements"),
        "downloads" to tr("Downloads", "Téléchargements")
    )
    val activeNavSummary = remember(settings.bottomBarItems, allBottomBarSpecs) {
        val enabled = allBottomBarSpecs.filter { it.first in settings.bottomBarItems }.map { it.second }
        if (enabled.isEmpty()) "Home" else "Home, ${enabled.take(4).joinToString(", ")}"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ExtraPaneHeader(
            title = tr("Appearance", "Apparence"),
            subtitle = tr("Theme, font and bottom bar.", "Thème, police et barre de navigation."),
            onClose = onClose
        )

        SettingsSectionLabel(tr("Theme", "Thème"))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(DiamondProColors.SurfaceCard)
                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(16.dp))
        ) {
            DIAMOND_THEMES.forEachIndexed { idx, theme ->
                val selected = settings.appThemeId == theme.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (selected) DiamondProColors.GoldTint else Color.Transparent)
                        .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) {
                            DiamondProColors.applyTheme(theme.id)
                            onUpdateSettings(settings.copy(appThemeId = theme.id))
                        }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = theme.name,
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = tr(theme.descEn, theme.descFr),
                            color = DiamondProColors.TextSecondary,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        theme.swatches.forEach { swatch ->
                            val swatchShape = if (theme.isSquareSwatches) RoundedCornerShape(3.dp) else CircleShape
                            Box(
                                modifier = Modifier
                                    .size(13.dp)
                                    .clip(swatchShape)
                                    .background(swatch)
                                    .border(1.dp, Color.White.copy(alpha = 0.25f), swatchShape)
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = if (selected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (selected) DiamondProColors.GoldPrimary else DiamondProColors.TextMuted,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                if (idx < DIAMOND_THEMES.lastIndex) {
                    HorizontalDivider(color = DiamondProColors.BorderSubtle.copy(alpha = 0.6f))
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        SettingsSectionLabel(tr("Visuals", "Visuels"))

        SettingsActionCardRow(
            icon = Icons.Rounded.AutoAwesome,
            title = tr("Visual profile", "Profil visuel"),
            subtitle = tr("Choose how much visual detail Diamonds+ renders", "Choisissez le niveau de détail visuel affiché par Diamonds+"),
            valueText = visualProfileLabel,
            onClick = { showVisualProfileDialog = true }
        )

        SettingsActionCardRow(
            icon = Icons.Rounded.TextFields,
            title = tr("Font", "Police"),
            subtitle = tr("One font for every word in Diamonds+", "Une police uniforme pour toute l'application Diamonds+"),
            valueText = fontLabel,
            onClick = { showFontDialog = true }
        )

        SettingsActionCardRow(
            icon = Icons.Rounded.FormatBold,
            title = tr("Font weight", "Épaisseur de police"),
            subtitle = tr(
                "Regular and Light keep clean proportions. Bold gives headings and labels their full weight.",
                "Normal et Fin gardent des proportions légères. Gras renforce les titres et libellés."
            ),
            valueText = fontWeightLabel,
            onClick = { showFontWeightDialog = true }
        )

        // Text Size segmented control (Smaller / Reset / Larger)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(DiamondProColors.SurfaceCard)
                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(DiamondProColors.SurfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.FormatSize, contentDescription = null, tint = DiamondProColors.TextSecondary, modifier = Modifier.size(18.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tr("Text size", "Taille du texte"), color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "${settings.textSizeScale}% · ${tr("Android system text size", "Taille du texte système Android")}",
                    color = DiamondProColors.TextSecondary,
                    fontSize = 11.5.sp
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(DiamondProColors.BgMidnight)
                    .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(99.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (settings.textSizeScale < 100) DiamondProColors.GoldPrimary else Color.Transparent)
                        .tvFocusableClickable(shape = RoundedCornerShape(99.dp)) {
                            val next = (settings.textSizeScale - 5).coerceIn(85, 125)
                            onUpdateSettings(settings.copy(textSizeScale = next))
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = tr("Smaller", "Réduire"),
                        color = if (settings.textSizeScale < 100) Color(0xFF0A0D16) else DiamondProColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (settings.textSizeScale == 100) DiamondProColors.GoldPrimary else Color.Transparent)
                        .tvFocusableClickable(shape = RoundedCornerShape(99.dp)) {
                            onUpdateSettings(settings.copy(textSizeScale = 100))
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = tr("Reset", "Défaut"),
                        color = if (settings.textSizeScale == 100) Color(0xFF0A0D16) else DiamondProColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (settings.textSizeScale > 100) DiamondProColors.GoldPrimary else Color.Transparent)
                        .tvFocusableClickable(shape = RoundedCornerShape(99.dp)) {
                            val next = (settings.textSizeScale + 5).coerceIn(85, 125)
                            onUpdateSettings(settings.copy(textSizeScale = next))
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = tr("Larger", "Agrandir"),
                        color = if (settings.textSizeScale > 100) Color(0xFF0A0D16) else DiamondProColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        SettingsSwitchCardRow(
            icon = Icons.Rounded.GridView,
            title = tr("Posters only", "Affiches uniquement"),
            subtitle = tr(
                "Show movies and series as pictures alone, without names or ratings. Titles with no picture still show their name.",
                "Affiche les films et séries uniquement par leur affiche, sans titre ni note. Les titres sans affiche gardent leur nom."
            ),
            checked = settings.postersOnly,
            onCheckedChange = { onUpdateSettings(settings.copy(postersOnly = it)) }
        )

        Spacer(Modifier.height(4.dp))
        SettingsSectionLabel(tr("Navigation", "Navigation"))

        SettingsActionCardRow(
            icon = Icons.Rounded.ViewCarousel,
            title = tr("Bottom bar", "Barre de navigation"),
            subtitle = activeNavSummary,
            onClick = { showBottomBarDialog = true }
        )

        Spacer(Modifier.height(12.dp))
    }

    if (showVisualProfileDialog) {
        OptionPickerDialog(
            title = tr("Visual profile", "Profil visuel"),
            options = listOf(
                Triple("auto", tr("Auto", "Auto"), tr("Adapts automatically to TV or mobile hardware", "S'adapte automatiquement à votre TV ou mobile")),
                Triple("full", tr("Full", "Complet"), tr("Rich borders, gradients, and focus highlights", "Bordures riches, dégradés et effets de focus")),
                Triple("balanced", tr("Balanced", "Équilibré"), tr("Smooth performance with clean styling", "Performances fluides et style épuré")),
                Triple("minimal", tr("Minimal", "Minimal"), tr("Lightweight rendering for older TV boxes", "Rendu allégé pour les anciens boîtiers TV"))
            ),
            selectedKey = settings.visualProfile,
            onSelect = { onUpdateSettings(settings.copy(visualProfile = it)) },
            onDismiss = { showVisualProfileDialog = false }
        )
    }

    if (showFontDialog) {
        OptionPickerDialog(
            title = tr("Font", "Police"),
            options = listOf(
                Triple("theme", tr("Theme's font", "Police du thème"), tr("Default clean modern typeface", "Police moderne par défaut")),
                Triple("sans", "Sans-Serif", tr("Crisp geometric sans-serif font", "Police sans-serif nette")),
                Triple("serif", "Serif", tr("Editorial serif lettering", "Police serif élégante")),
                Triple("mono", "Monospace", tr("Fixed-width technical typeface", "Police monospace à chasse fixe"))
            ),
            selectedKey = settings.fontFamilyChoice,
            onSelect = { onUpdateSettings(settings.copy(fontFamilyChoice = it)) },
            onDismiss = { showFontDialog = false }
        )
    }

    if (showFontWeightDialog) {
        OptionPickerDialog(
            title = tr("Font weight", "Épaisseur de police"),
            options = listOf(
                Triple("light", tr("Light", "Fin"), tr("Thin, airy typography", "Typographie fine et aérée")),
                Triple("regular", tr("Regular", "Normal"), tr("Balanced everyday readability", "Lisibilité équilibrée au quotidien")),
                Triple("bold", tr("Bold", "Gras"), tr("Stronger contrast for TV viewing distance", "Contraste renforcé à distance sur TV"))
            ),
            selectedKey = settings.fontWeightChoice,
            onSelect = { onUpdateSettings(settings.copy(fontWeightChoice = it)) },
            onDismiss = { showFontWeightDialog = false }
        )
    }

    if (showBottomBarDialog) {
        Dialog(onDismissRequest = { showBottomBarDialog = false }) {
            ImmersiveDialogBars()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(DiamondProColors.BgDeepPanel)
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(18.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr("Bottom bar", "Barre de navigation"), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    CloseCircleButton(onClick = { showBottomBarDialog = false })
                }
                Text(
                    text = tr("Choose which sections appear on the navigation bar.", "Choisissez les sections affichées dans la barre de navigation."),
                    color = DiamondProColors.TextSecondary,
                    fontSize = 12.sp
                )
                HorizontalDivider(color = DiamondProColors.BorderSubtle)
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allBottomBarSpecs.forEach { (key, label) ->
                        val enabled = key in settings.bottomBarItems
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(DiamondProColors.SurfaceCard)
                                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(12.dp))
                                .tvFocusableClickable(shape = RoundedCornerShape(12.dp)) {
                                    val next = if (enabled) {
                                        (settings.bottomBarItems - key).ifEmpty { listOf(key) }
                                    } else {
                                        (settings.bottomBarItems + key).distinct()
                                    }
                                    onUpdateSettings(settings.copy(bottomBarItems = next))
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Checkbox(
                                checked = enabled,
                                onCheckedChange = { checked ->
                                    val next = if (!checked) {
                                        (settings.bottomBarItems - key).ifEmpty { listOf(key) }
                                    } else {
                                        (settings.bottomBarItems + key).distinct()
                                    }
                                    onUpdateSettings(settings.copy(bottomBarItems = next))
                                },
                                colors = CheckboxDefaults.colors(checkedColor = DiamondProColors.GoldPrimary)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = {
                        onUpdateSettings(settings.copy(bottomBarItems = DEFAULT_BOTTOM_BAR_ITEMS))
                    }) {
                        Text(tr("Reset", "Réinitialiser"), color = DiamondProColors.TextSecondary)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { showBottomBarDialog = false },
                        colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary)
                    ) {
                        Text(tr("Done", "Terminé"), color = Color(0xFF0A0D16), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// ============================================================================
// 2. RECORDINGS SETTINGS PANE (Storage, Exact Alarms, Wi-Fi Only, Padding, Quality)
// ============================================================================
@Composable
fun RecordingsSettingsPane(
    settings: PlayerLocalSettings,
    onUpdateSettings: (PlayerLocalSettings) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var showFolderDialog by remember { mutableStateOf(false) }
    var showNetworkFolderDialog by remember { mutableStateOf(false) }
    var showPaddingDialog by remember { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }

    val folderSavedToast = tr("Recording folder updated", "Dossier d'enregistrement mis à jour")
    val pickerUnavailableToast = tr("System folder picker unavailable on this device", "Sélecteur de dossier indisponible sur cet appareil")

    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(treeUri, flags)
            }
            val niceLabel = runCatching {
                Uri.decode(treeUri.lastPathSegment.orEmpty())
                    .substringAfterLast(':')
                    .ifBlank { treeUri.toString().takeLast(28) }
            }.getOrDefault("Custom folder")
            onUpdateSettings(
                settings.copy(
                    recordingFolderMode = "saf_tree",
                    recordingCustomTreeUri = treeUri.toString(),
                    recordingCustomFolderLabel = niceLabel
                )
            )
            Toast.makeText(context, folderSavedToast, Toast.LENGTH_SHORT).show()
            showFolderDialog = false
        }
    }

    val freeSpaceGb = remember {
        runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            val freeBytes = stat.availableBytes
            val gb = freeBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
            String.format(Locale.US, "%.1f GB", gb)
        }.getOrDefault("")
    }
    val freeSpaceLabel = if (freeSpaceGb.isNotBlank()) {
        "$freeSpaceGb ${tr("free", "libre")}"
    } else {
        tr("Device internal memory", "Mémoire interne de l'appareil")
    }

    val folderDisplay = when (settings.recordingFolderMode) {
        "internal_storage", "movies_public" -> tr("Internal storage", "Stockage interne")
        "downloads_public" -> "Downloads / DiamondsPlus"
        "network_folder" -> if (settings.recordingNetworkHost.isNotBlank()) {
            "smb://${settings.recordingNetworkHost}/${settings.recordingNetworkShare.trimStart('/')}"
        } else {
            tr("Network folder", "Dossier réseau")
        }
        "saf_tree" -> settings.recordingCustomFolderLabel.ifBlank { tr("Custom folder", "Dossier personnalisé") }
        else -> tr("App storage", "Stockage de l'application")
    }
    val paddingDisplay = if (settings.recordingPaddingMinutes <= 0) {
        tr("None", "Aucun")
    } else {
        "+/- ${settings.recordingPaddingMinutes} min"
    }
    val qualityDisplay = when (settings.recordingQuality.lowercase(Locale.US)) {
        "1080p" -> "1080p"
        "720p" -> "720p"
        "480p" -> "480p"
        else -> tr("Original", "Originale")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ExtraPaneHeader(
            title = tr("Recordings", "Enregistrements"),
            subtitle = tr("Storage, recording rules, and quality.", "Stockage, règles d'enregistrement et qualité."),
            onClose = onClose
        )

        SettingsSectionLabel(tr("Storage", "Stockage"))

        SettingsActionCardRow(
            icon = Icons.Rounded.Folder,
            title = tr("Recording folder", "Dossier d'enregistrement"),
            subtitle = "${tr("Saving to:", "Enregistrement dans :")} $folderDisplay",
            valueText = tr("Choose folder", "Choisir"),
            onClick = { showFolderDialog = true }
        )

        SettingsSwitchCardRow(
            icon = Icons.Rounded.Alarm,
            title = tr("Exact recording alarms", "Alarmes d'enregistrement précises"),
            subtitle = tr(
                "Starts recordings and program reminders on time, even while Diamonds+ is closed. If this is off or Android blocks it, they can run late, and a recording may only start while Diamonds+ is open.",
                "Démarre les enregistrements et rappels à l'heure exacte, même quand Diamonds+ est fermé."
            ),
            checked = settings.exactRecordingAlarms,
            onCheckedChange = { onUpdateSettings(settings.copy(exactRecordingAlarms = it)) }
        )

        SettingsSwitchCardRow(
            icon = Icons.Rounded.Wifi,
            title = tr("Wi-Fi only recordings", "Enregistrements Wi-Fi uniquement"),
            subtitle = tr(
                "Keep scheduled recordings on unmetered network conditions.",
                "Limiter les enregistrements aux réseaux Wi-Fi / Ethernet non limités."
            ),
            checked = settings.wifiOnlyRecordings,
            onCheckedChange = { onUpdateSettings(settings.copy(wifiOnlyRecordings = it)) }
        )

        Spacer(Modifier.height(4.dp))
        SettingsSectionLabel(tr("Rules", "Règles"))

        SettingsActionCardRow(
            icon = Icons.Rounded.UnfoldMore,
            title = tr("Recording padding", "Marge d'enregistrement"),
            subtitle = tr(
                "Extra time before / after scheduled EPG recordings",
                "Temps supplémentaire avant / après les enregistrements EPG programmés"
            ),
            valueText = paddingDisplay,
            onClick = { showPaddingDialog = true }
        )

        SettingsActionCardRow(
            icon = Icons.Rounded.HighQuality,
            title = tr("Recording quality", "Qualité d'enregistrement"),
            subtitle = tr(
                "Limit captured height when variants exist",
                "Limiter la résolution capturée lorsque plusieurs variantes HLS existent"
            ),
            valueText = qualityDisplay,
            onClick = { showQualityDialog = true }
        )

        Spacer(Modifier.height(12.dp))
    }

    if (showFolderDialog) {
        Dialog(onDismissRequest = { showFolderDialog = false }) {
            ImmersiveDialogBars()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(DiamondProColors.BgDeepPanel)
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(18.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(tr("Recording Folder", "Dossier d'enregistrement"), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                        Text(
                            text = tr("Choose where recordings are saved.", "Choisissez où enregistrer vos vidéos."),
                            color = DiamondProColors.TextSecondary,
                            fontSize = 11.5.sp
                        )
                    }
                    CloseCircleButton(onClick = { showFolderDialog = false })
                }
                HorizontalDivider(color = DiamondProColors.BorderSubtle)

                val folderOptions = listOf(
                    Triple("app_storage", tr("App storage", "Stockage de l'application"), ""),
                    Triple("internal_storage", tr("Internal storage", "Stockage interne"), freeSpaceLabel),
                    Triple(
                        "network_folder",
                        tr("Network folder...", "Dossier réseau..."),
                        if (settings.recordingNetworkHost.isNotBlank()) {
                            "smb://${settings.recordingNetworkHost}/${settings.recordingNetworkShare.trimStart('/')}"
                        } else {
                            tr("A shared folder on your NAS, router or computer.", "Un dossier partagé sur votre NAS, routeur ou ordinateur.")
                        }
                    ),
                    Triple(
                        "saf_tree",
                        tr("Browse with file manager...", "Parcourir avec le gestionnaire de fichiers..."),
                        if (settings.recordingCustomFolderLabel.isNotBlank()) {
                            settings.recordingCustomFolderLabel
                        } else {
                            tr("Use the system folder picker.", "Utiliser le sélecteur de dossier système.")
                        }
                    )
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(DiamondProColors.SurfaceCard)
                        .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                        .verticalScroll(rememberScrollState())
                ) {
                    folderOptions.forEachIndexed { idx, (key, label, sub) ->
                        val isSelected = when (key) {
                            "internal_storage" -> settings.recordingFolderMode == "internal_storage" || settings.recordingFolderMode == "movies_public"
                            else -> settings.recordingFolderMode == key
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isSelected) DiamondProColors.GoldTint else Color.Transparent)
                                .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) {
                                    when (key) {
                                        "network_folder" -> {
                                            showFolderDialog = false
                                            showNetworkFolderDialog = true
                                        }
                                        "saf_tree" -> {
                                            runCatching { safFolderLauncher.launch(null) }.onFailure {
                                                Toast.makeText(context, pickerUnavailableToast, Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                        else -> {
                                            onUpdateSettings(settings.copy(recordingFolderMode = key))
                                            Toast.makeText(context, folderSavedToast, Toast.LENGTH_SHORT).show()
                                            showFolderDialog = false
                                        }
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = if (isSelected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (isSelected) DiamondProColors.GoldPrimary else DiamondProColors.TextMuted,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = label,
                                    color = if (isSelected) Color.White else DiamondProColors.TextPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (sub.isNotBlank()) {
                                    Text(
                                        text = sub,
                                        color = DiamondProColors.TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                        if (idx < folderOptions.lastIndex) {
                            HorizontalDivider(color = DiamondProColors.BorderSubtle.copy(alpha = 0.6f))
                        }
                    }
                }
            }
        }
    }

    if (showNetworkFolderDialog) {
        var host by remember(settings.recordingNetworkHost) { mutableStateOf(settings.recordingNetworkHost) }
        var share by remember(settings.recordingNetworkShare) { mutableStateOf(settings.recordingNetworkShare) }
        var user by remember(settings.recordingNetworkUser) { mutableStateOf(settings.recordingNetworkUser) }
        var pass by remember(settings.recordingNetworkPass) { mutableStateOf(settings.recordingNetworkPass) }

        Dialog(onDismissRequest = { showNetworkFolderDialog = false }) {
            ImmersiveDialogBars()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(DiamondProColors.BgDeepPanel)
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(18.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr("Network folder", "Dossier réseau"), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    CloseCircleButton(onClick = { showNetworkFolderDialog = false })
                }
                Text(
                    text = tr("A shared folder on your NAS, router or computer.", "Un dossier partagé sur votre NAS, routeur ou ordinateur."),
                    color = DiamondProColors.TextSecondary,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text(tr("Server IP / Host (e.g. 192.168.1.10)", "IP / Hôte du serveur (ex: 192.168.1.10)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = share,
                    onValueChange = { share = it },
                    label = { Text(tr("Shared folder path (e.g. Recordings)", "Chemin du dossier partagé (ex: Recordings)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = user,
                    onValueChange = { user = it },
                    label = { Text(tr("Username (optional)", "Nom d'utilisateur (optionnel)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text(tr("Password (optional)", "Mot de passe (optionnel)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showNetworkFolderDialog = false }) {
                        Text(tr("Cancel", "Annuler"), color = DiamondProColors.TextSecondary)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (host.trim().isNotBlank()) {
                                onUpdateSettings(
                                    settings.copy(
                                        recordingFolderMode = "network_folder",
                                        recordingNetworkHost = host.trim(),
                                        recordingNetworkShare = share.trim().ifBlank { "Recordings" },
                                        recordingNetworkUser = user.trim(),
                                        recordingNetworkPass = pass
                                    )
                                )
                                Toast.makeText(context, folderSavedToast, Toast.LENGTH_SHORT).show()
                                showNetworkFolderDialog = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary)
                    ) {
                        Text(tr("Save", "Enregistrer"), color = Color(0xFF0A0D16), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showPaddingDialog) {
        OptionPickerDialog(
            title = tr("Recording padding", "Marge d'enregistrement"),
            options = listOf(
                Triple("0", tr("None", "Aucun"), tr("Start and stop at exact EPG times", "Début et fin aux horaires exacts de l'EPG")),
                Triple("2", "+/- 2 min", tr("Add 2 minutes before and after", "Ajoute 2 minutes avant et après")),
                Triple("5", "+/- 5 min", tr("Add 5 minutes before and after", "Ajoute 5 minutes avant et après")),
                Triple("10", "+/- 10 min", tr("Add 10 minutes before and after", "Ajoute 10 minutes avant et après")),
                Triple("15", "+/- 15 min", tr("Add 15 minutes before and after", "Ajoute 15 minutes avant et après"))
            ),
            selectedKey = settings.recordingPaddingMinutes.toString(),
            onSelect = { onUpdateSettings(settings.copy(recordingPaddingMinutes = it.toIntOrNull() ?: 0)) },
            onDismiss = { showPaddingDialog = false }
        )
    }

    if (showQualityDialog) {
        OptionPickerDialog(
            title = tr("Recording quality", "Qualité d'enregistrement"),
            options = listOf(
                Triple("original", tr("Original", "Originale"), tr("Best available source stream quality", "Meilleure qualité source disponible")),
                Triple("1080p", "1080p Full HD", tr("Cap HLS stream capture at 1080p", "Limiter la capture HLS à 1080p")),
                Triple("720p", "720p HD", tr("Balanced quality and smaller file size", "Qualité équilibrée et fichiers plus légers")),
                Triple("480p", "480p SD", tr("Smallest storage footprint", "Espace de stockage minimal"))
            ),
            selectedKey = settings.recordingQuality,
            onSelect = { onUpdateSettings(settings.copy(recordingQuality = it)) },
            onDismiss = { showQualityDialog = false }
        )
    }
}

// ============================================================================
// 3. CONNECTIONS SETTINGS PANE (Diamonds+ Sync, TV Remote, Trakt, OpenSubtitles, TMDB)
// ============================================================================
@Composable
fun ConnectionsSettingsPane(
    credentials: DeviceCredentials,
    settings: PlayerLocalSettings,
    onUpdateSettings: (PlayerLocalSettings) -> Unit,
    onUpdateTmdbKey: (String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var showSyncDialog by remember { mutableStateOf(false) }
    var showHowSyncDialog by remember { mutableStateOf(false) }
    var showTvRemoteDialog by remember { mutableStateOf(false) }
    var showTraktDialog by remember { mutableStateOf(false) }
    var showOpenSubDialog by remember { mutableStateOf(false) }
    var showTmdbKeyDialog by remember { mutableStateOf(false) }

    val savedToast = tr("Saved", "Enregistré")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ExtraPaneHeader(
            title = tr("Connections", "Connexions"),
            subtitle = tr("Diamonds+ Sync and connected services.", "Diamonds+ Sync et services connectés."),
            onClose = onClose
        )

        SettingsSectionLabel("DIAMONDS+ SYNC")

        SettingsActionCardRow(
            icon = Icons.Rounded.Sync,
            title = "Diamonds+ Sync",
            subtitle = tr("Your devices, and what syncs to this device.", "Vos appareils et ce qui se synchronise sur cet appareil."),
            valueText = if (settings.cloudSyncEnabled) tr("Active", "Actif") else tr("Paused", "En pause"),
            badgeText = "BETA",
            onClick = { showSyncDialog = true }
        )

        SettingsActionCardRow(
            icon = Icons.Rounded.PlayCircleOutline,
            title = tr("How Sync works", "Comment fonctionne Sync"),
            subtitle = tr(
                "A one-minute tour: linking devices, what syncs and what stays private.",
                "Un rapide aperçu : liaison des appareils, données synchronisées et vie privée."
            ),
            onClick = { showHowSyncDialog = true }
        )

        Spacer(Modifier.height(4.dp))
        SettingsSectionLabel(tr("TV Remote", "Télécommande TV"))

        SettingsActionCardRow(
            icon = Icons.Rounded.SettingsRemote,
            title = tr("TV Remote", "Télécommande TV"),
            subtitle = tr("Control Diamonds+ on your TV", "Contrôlez Diamonds+ sur votre TV"),
            valueText = if (settings.tvRemoteEnabled) tr("On", "Activé") else tr("Off", "Désactivé"),
            onClick = { showTvRemoteDialog = true }
        )

        Spacer(Modifier.height(4.dp))
        SettingsSectionLabel(tr("Connected Services", "Services connectés"))

        val connectLabel = tr("Connect", "Connecter")
        val signInLabel = tr("Sign in", "Connexion")

        SettingsActionCardRow(
            icon = Icons.Rounded.MovieFilter,
            title = "Trakt",
            subtitle = tr("Connect a Trakt account with device authorization.", "Connectez un compte Trakt pour suivre votre historique."),
            valueText = settings.traktUsername.ifBlank { connectLabel },
            onClick = { showTraktDialog = true }
        )

        SettingsActionCardRow(
            icon = Icons.Rounded.Subtitles,
            title = "OpenSubtitles",
            subtitle = tr(
                "An OpenSubtitles.com account is required to download. Search remains available without signing in.",
                "Un compte OpenSubtitles.com est requis pour télécharger des sous-titres."
            ),
            valueText = settings.openSubtitlesUsername.ifBlank { signInLabel },
            onClick = { showOpenSubDialog = true }
        )

        Spacer(Modifier.height(4.dp))
        SettingsSectionLabel(tr("Advanced", "Avancé"))

        SettingsSwitchCardRow(
            icon = Icons.Rounded.LocalMovies,
            title = tr("TMDb metadata", "Métadonnées TMDb"),
            subtitle = tr("Enable richer Movies and Series metadata.", "Activer les fiches enrichies pour Films et Séries."),
            checked = settings.tmdbMetadataEnabled,
            onCheckedChange = { onUpdateSettings(settings.copy(tmdbMetadataEnabled = it)) }
        )

        SettingsActionCardRow(
            icon = Icons.Rounded.VpnKey,
            title = tr("Your own TMDB key", "Votre propre clé TMDB"),
            subtitle = tr(
                "Optional. Use your own free TMDB API key for movie and series info, instead of the app's built-in service.",
                "Optionnel. Utilisez votre clé API TMDB gratuite au lieu du service intégré."
            ),
            valueText = if (settings.tmdbApiKey.isNotBlank()) tr("Configured", "Configurée") else tr("Not set", "Non définie"),
            trailingIcon = Icons.Rounded.Edit,
            onClick = { showTmdbKeyDialog = true }
        )

        Spacer(Modifier.height(12.dp))
    }

    if (showSyncDialog) {
        Dialog(onDismissRequest = { showSyncDialog = false }) {
            ImmersiveDialogBars()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(DiamondProColors.BgDeepPanel)
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(18.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Diamonds+ Sync", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    CloseCircleButton(onClick = { showSyncDialog = false })
                }
                HorizontalDivider(color = DiamondProColors.BorderSubtle)
                SettingsSwitchCardRow(
                    icon = Icons.Rounded.CloudSync,
                    title = tr("Automatic Cloud Sync", "Synchronisation Cloud automatique"),
                    subtitle = tr(
                        "Syncs playlists, favorites, and continue-watching across your linked devices.",
                        "Synchronise vos playlists, favoris et reprises de lecture entre vos appareils."
                    ),
                    checked = settings.cloudSyncEnabled,
                    onCheckedChange = { onUpdateSettings(settings.copy(cloudSyncEnabled = it)) }
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(DiamondProColors.BgMidnight)
                        .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("MAC: ${credentials.macAddress}", color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    Text("Device Key: ${credentials.deviceKey}", color = DiamondProColors.GoldPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
                Button(
                    onClick = {
                        copyToClipboard(context, "Sync ID", "${credentials.macAddress} / ${credentials.deviceKey}")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(tr("Copy Device Sync ID", "Copier l'ID de synchronisation"), color = Color(0xFF0A0D16), fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showHowSyncDialog) {
        Dialog(onDismissRequest = { showHowSyncDialog = false }) {
            ImmersiveDialogBars()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(DiamondProColors.BgDeepPanel)
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(18.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr("How Sync works", "Comment fonctionne Sync"), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    CloseCircleButton(onClick = { showHowSyncDialog = false })
                }
                HorizontalDivider(color = DiamondProColors.BorderSubtle)
                Text(
                    text = tr(
                        "1. Link your device on the Diamonds+ web portal using your MAC Address & Device Key.\n\n2. Playlists, favorite channels, favorite VODs, and playback progress sync automatically.\n\n3. Parental PIN, local recordings, and downloaded offline videos stay strictly private on this device.",
                        "1. Liez votre appareil sur le portail web Diamonds+ avec votre Adresse MAC et Device Key.\n\n2. Vos playlists, chaînes favorites, films/séries favoris et reprises de lecture se synchronisent automatiquement.\n\n3. Votre code PIN parental, vos enregistrements locaux et vos téléchargements hors-ligne restent strictement privés sur cet appareil."
                    ),
                    color = DiamondProColors.TextSecondary,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp
                )
                Button(
                    onClick = { showHowSyncDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(tr("Done", "Compris"), color = Color(0xFF0A0D16), fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showTvRemoteDialog) {
        Dialog(onDismissRequest = { showTvRemoteDialog = false }) {
            ImmersiveDialogBars()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(DiamondProColors.BgDeepPanel)
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(18.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr("TV Remote", "Télécommande TV"), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    CloseCircleButton(onClick = { showTvRemoteDialog = false })
                }
                HorizontalDivider(color = DiamondProColors.BorderSubtle)
                SettingsSwitchCardRow(
                    icon = Icons.Rounded.SettingsRemote,
                    title = tr("Enable TV Remote Control", "Activer le contrôle TV"),
                    subtitle = tr(
                        "Allow quick D-Pad shortcuts, channel zapping, and web portal pairing.",
                        "Autoriser les raccourcis télécommande TV, le zapping rapide et l'appairage web."
                    ),
                    checked = settings.tvRemoteEnabled,
                    onCheckedChange = { onUpdateSettings(settings.copy(tvRemoteEnabled = it)) }
                )
                QrCodeBitmapCard(
                    content = "https://diamondplus.ai.studio/playlist?mac=${credentials.macAddress}&key=${credentials.deviceKey}",
                    sizeDp = 136.dp
                )
                Text(
                    text = tr("Scan with your phone to manage playlists & pair with this TV.", "Scannez avec votre téléphone pour gérer vos playlists sur cette TV."),
                    color = DiamondProColors.TextSecondary,
                    fontSize = 11.5.sp
                )
            }
        }
    }

    if (showTraktDialog) {
        var draftUser by remember(settings.traktUsername) { mutableStateOf(settings.traktUsername) }
        Dialog(onDismissRequest = { showTraktDialog = false }) {
            ImmersiveDialogBars()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(DiamondProColors.BgDeepPanel)
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(18.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Trakt", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    CloseCircleButton(onClick = { showTraktDialog = false })
                }
                Text(
                    text = tr("Enter your Trakt username to link watch tracking.", "Entrez votre identifiant Trakt pour associer votre suivi de visionnage."),
                    color = DiamondProColors.TextSecondary,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = draftUser,
                    onValueChange = { draftUser = it },
                    label = { Text(tr("Trakt Username", "Identifiant Trakt")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (settings.traktUsername.isNotBlank()) {
                        TextButton(onClick = {
                            onUpdateSettings(settings.copy(traktUsername = ""))
                            showTraktDialog = false
                        }) {
                            Text(tr("Disconnect", "Déconnecter"), color = Color(0xFFFCA5A5))
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onUpdateSettings(settings.copy(traktUsername = draftUser.trim()))
                            Toast.makeText(context, savedToast, Toast.LENGTH_SHORT).show()
                            showTraktDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary)
                    ) {
                        Text(tr("Save", "Enregistrer"), color = Color(0xFF0A0D16), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showOpenSubDialog) {
        var draftUser by remember(settings.openSubtitlesUsername) { mutableStateOf(settings.openSubtitlesUsername) }
        var draftKey by remember(settings.openSubtitlesApiKey) { mutableStateOf(settings.openSubtitlesApiKey) }
        Dialog(onDismissRequest = { showOpenSubDialog = false }) {
            ImmersiveDialogBars()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(DiamondProColors.BgDeepPanel)
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(18.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("OpenSubtitles", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    CloseCircleButton(onClick = { showOpenSubDialog = false })
                }
                OutlinedTextField(
                    value = draftUser,
                    onValueChange = { draftUser = it },
                    label = { Text(tr("Username", "Identifiant")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = draftKey,
                    onValueChange = { draftKey = it },
                    label = { Text(tr("OpenSubtitles API Key", "Clé API OpenSubtitles")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (settings.openSubtitlesUsername.isNotBlank() || settings.openSubtitlesApiKey.isNotBlank()) {
                        TextButton(onClick = {
                            onUpdateSettings(settings.copy(openSubtitlesUsername = "", openSubtitlesApiKey = ""))
                            showOpenSubDialog = false
                        }) {
                            Text(tr("Sign out", "Déconnexion"), color = Color(0xFFFCA5A5))
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onUpdateSettings(
                                settings.copy(
                                    openSubtitlesUsername = draftUser.trim(),
                                    openSubtitlesApiKey = draftKey.trim()
                                )
                            )
                            Toast.makeText(context, savedToast, Toast.LENGTH_SHORT).show()
                            showOpenSubDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary)
                    ) {
                        Text(tr("Save", "Enregistrer"), color = Color(0xFF0A0D16), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showTmdbKeyDialog) {
        var draftKey by remember(settings.tmdbApiKey) { mutableStateOf(settings.tmdbApiKey) }
        Dialog(onDismissRequest = { showTmdbKeyDialog = false }) {
            ImmersiveDialogBars()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(DiamondProColors.BgDeepPanel)
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(18.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr("Your own TMDB key", "Votre propre clé TMDB"), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    CloseCircleButton(onClick = { showTmdbKeyDialog = false })
                }
                OutlinedTextField(
                    value = draftKey,
                    onValueChange = { draftKey = it },
                    label = { Text(tr("TMDB v3 API Key", "Clé API TMDB v3")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showTmdbKeyDialog = false }) {
                        Text(tr("Cancel", "Annuler"), color = DiamondProColors.TextSecondary)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onUpdateTmdbKey(draftKey.trim())
                            Toast.makeText(context, savedToast, Toast.LENGTH_SHORT).show()
                            showTmdbKeyDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary)
                    ) {
                        Text(tr("Save", "Enregistrer"), color = Color(0xFF0A0D16), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// ============================================================================
// 4. ABOUT SETTINGS PANE (Brand Header, Build Details, Playback Report Export, Licenses)
// ============================================================================
@Composable
fun AboutSettingsPane(
    settings: PlayerLocalSettings,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var showReportDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }

    val exportedToast = tr("Playback report saved to Downloads", "Rapport de lecture enregistré dans Téléchargements")

    val diagnosticReportText = remember(settings, showReportDialog) {
        val logs = PlaybackDiagnosticsLog.snapshot()
        buildString {
            appendLine("=== Diamonds+ Playback Diagnostic Report ===")
            appendLine("App Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Build Type: Release · Direct APK")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
            appendLine("Decoder: ${settings.preferredDecoder} | Format: ${settings.preferredStreamFormat.ifBlank { "auto" }}")
            appendLine("Theme: ${settings.appThemeId} | Language: ${settings.language}")
            appendLine("Recording Quality: ${settings.recordingQuality} | Wi-Fi Only: ${settings.wifiOnlyRecordings}")
            appendLine("--- Recent Playback Events (Privacy-Safe) ---")
            if (logs.isEmpty()) {
                appendLine("No recent playback failures recorded.")
            } else {
                logs.forEach { appendLine(it) }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ExtraPaneHeader(
            title = tr("About", "À propos"),
            subtitle = tr("App information, build details, and support.", "Informations sur l'application, version et support."),
            onClose = onClose
        )

        // App Brand Identity Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            DiamondProLogo(compact = false, showProBadge = false, showText = false)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = tr("IPTV made beautiful", "L'IPTV sublimée"),
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Direct APK · Release · Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    color = DiamondProColors.TextSecondary,
                    fontSize = 12.sp
                )
            }
        }

        SettingsSectionLabel(tr("Build", "Version"))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(DiamondProColors.SurfaceCard)
                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AboutKeyValRow(tr("Version", "Version"), "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            AboutKeyValRow(tr("Distribution", "Distribution"), "Direct APK")
            AboutKeyValRow(tr("Build", "Compilation"), "Release")
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.Info, contentDescription = null, tint = DiamondProColors.TextMuted, modifier = Modifier.size(16.dp))
            Text(
                text = tr(
                    "Diamonds+ plays your own playlists. It doesn't come with channels.",
                    "Diamonds+ lit vos propres playlists. Aucune chaîne n'est fournie."
                ),
                color = DiamondProColors.TextSecondary,
                fontSize = 11.5.sp
            )
        }

        Spacer(Modifier.height(4.dp))
        SettingsSectionLabel(tr("Support", "Support"))

        SettingsActionCardRow(
            icon = Icons.Rounded.Description,
            title = tr("Playback report", "Rapport de lecture"),
            subtitle = tr(
                "Export the latest privacy-safe playback failures for troubleshooting.",
                "Exporter les derniers journaux de lecture anonymisés pour le dépannage."
            ),
            valueText = tr("Export", "Exporter"),
            onClick = { showReportDialog = true }
        )

        SettingsActionCardRow(
            icon = Icons.Rounded.Article,
            title = tr("Open-source licenses", "Licences open-source"),
            subtitle = tr(
                "The licenses of the open-source software Diamonds+ is built with.",
                "Les licences des bibliothèques open-source utilisées par Diamonds+."
            ),
            onClick = { showLicensesDialog = true }
        )

        Spacer(Modifier.height(12.dp))
    }

    if (showReportDialog) {
        Dialog(onDismissRequest = { showReportDialog = false }) {
            ImmersiveDialogBars()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(DiamondProColors.BgDeepPanel)
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(18.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr("Playback report", "Rapport de lecture"), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    CloseCircleButton(onClick = { showReportDialog = false })
                }
                HorizontalDivider(color = DiamondProColors.BorderSubtle)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 260.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(DiamondProColors.BgMidnight)
                        .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(12.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp)
                ) {
                    Text(
                        text = diagnosticReportText,
                        color = DiamondProColors.TextSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 16.sp
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { copyToClipboard(context, "Playback report", diagnosticReportText) },
                        border = BorderStroke(1.dp, DiamondProColors.GoldBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(tr("Copy", "Copier"), color = DiamondProColors.GoldPrimary, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            runCatching {
                                val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                                val file = File(dir, "diamonds_playback_report_$stamp.txt")
                                file.writeText(diagnosticReportText)
                            }
                            Toast.makeText(context, exportedToast, Toast.LENGTH_SHORT).show()
                            showReportDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(tr("Export", "Exporter"), color = Color(0xFF0A0D16), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showLicensesDialog) {
        Dialog(onDismissRequest = { showLicensesDialog = false }) {
            ImmersiveDialogBars()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.76f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(DiamondProColors.BgDeepPanel)
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(18.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr("Open-source licenses", "Licences open-source"), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    CloseCircleButton(onClick = { showLicensesDialog = false })
                }
                HorizontalDivider(color = DiamondProColors.BorderSubtle)
                val libs = listOf(
                    "AndroidX Jetpack Compose & Material 3" to "Apache License 2.0",
                    "AndroidX Media3 (ExoPlayer)" to "Apache License 2.0",
                    "AndroidX Room & DataStore" to "Apache License 2.0",
                    "Dagger Hilt" to "Apache License 2.0",
                    "OkHttp" to "Apache License 2.0",
                    "Coil Compose Image Loader" to "Apache License 2.0",
                    "Kotlin Coroutines" to "Apache License 2.0",
                    "Google Gson" to "Apache License 2.0",
                    "ZXing Core (QR Code Generator)" to "Apache License 2.0"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    libs.forEach { (name, license) ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(DiamondProColors.SurfaceCard)
                                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(license, color = DiamondProColors.TextSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutKeyValRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = DiamondProColors.TextSecondary,
            fontSize = 12.5.sp,
            modifier = Modifier.width(120.dp)
        )
        Text(
            text = value,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
