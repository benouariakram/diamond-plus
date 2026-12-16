package com.diamondplus.player.ui.screens

import android.net.Uri
import android.os.Environment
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.diamondplus.player.data.local.BackupCryptoManager
import com.diamondplus.player.data.local.BackupInspectResult
import com.diamondplus.player.data.local.PlayerLocalSettings
import com.diamondplus.player.ui.theme.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ============================================================================
// GENERAL SETTINGS PANE (Language & Time, Network, JSON & Encrypted Backups)
// ============================================================================
@Composable
fun GeneralSettingsPane(
    settings: PlayerLocalSettings,
    onSelectLanguage: (String) -> Unit,
    onUpdateSettings: (PlayerLocalSettings) -> Unit,
    onRestoreBackup: (PlayerLocalSettings) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showTimeFormatDialog by remember { mutableStateOf(false) }
    var showProxyDialog by remember { mutableStateOf(false) }
    var showDohDialog by remember { mutableStateOf(false) }
    var showMobileQualityDialog by remember { mutableStateOf(false) }
    var showExportPlainDialog by remember { mutableStateOf(false) }
    var showExportEncryptedDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var exportedFileSummary by remember { mutableStateOf("") }
    var exportedPayloadText by remember { mutableStateOf("") }

    var importRawText by remember { mutableStateOf("") }
    var importPassphrase by remember { mutableStateOf("") }
    var importPreview by remember { mutableStateOf<BackupInspectResult?>(null) }

    val savedToast = tr("Saved", "Enregistré")
    val backupExportedToast = tr("Backup saved to Downloads", "Sauvegarde enregistrée dans Téléchargements")
    val backupRestoredToast = tr("Backup restored successfully", "Sauvegarde restaurée avec succès")
    val fileReadErrorToast = tr("Unable to read selected file", "Impossible de lire le fichier sélectionné")

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()
            if (!content.isNullOrBlank()) {
                importRawText = content
                importPassphrase = ""
                importPreview = BackupCryptoManager.inspectAndDecode(content)
                showImportDialog = true
            } else {
                Toast.makeText(context, fileReadErrorToast, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val timeFormatLabel = when (settings.timeFormat.lowercase(Locale.US)) {
        "24h" -> tr("24-hour", "24 heures")
        "12h" -> tr("12-hour", "12 heures")
        else -> tr("Auto", "Auto")
    }
    val proxyLabel = if (settings.httpProxyHost.isBlank()) tr("Off", "Désactivé") else settings.httpProxyHost
    val dohLabel = when (settings.dnsOverHttps.lowercase(Locale.US)) {
        "cloudflare" -> "Cloudflare"
        "google" -> "Google"
        "quad9" -> "Quad9"
        "adguard" -> "AdGuard"
        else -> tr("Off", "Désactivé")
    }
    val mobileQualityLabel = when (settings.mobileDataQuality.lowercase(Locale.US)) {
        "1080p" -> "1080p"
        "720p" -> "720p"
        "480p" -> "480p"
        "lowest" -> tr("Lowest", "Minimale")
        else -> tr("Auto", "Auto")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ExtraPaneHeader(
            title = tr("General", "Général"),
            subtitle = tr("Language, time, network, and backup.", "Langue, heure, réseau et sauvegarde."),
            onClose = onClose
        )

        SettingsSectionLabel(tr("Language & Time", "Langue et heure"))

        SettingsActionCardRow(
            icon = Icons.Rounded.Language,
            title = tr("App language", "Langue de l'application"),
            subtitle = "${tr("Always use selected language in Diamonds+.", "Toujours utiliser la langue choisie dans Diamonds+.")} (${settings.language})",
            valueText = settings.language,
            onClick = { showLanguageDialog = true }
        )

        SettingsActionCardRow(
            icon = Icons.Rounded.Schedule,
            title = tr("Time format", "Format de l'heure"),
            subtitle = tr("Used across guide, player, home, and recordings", "Utilisé dans le guide, le lecteur, l'accueil et les enregistrements"),
            valueText = timeFormatLabel,
            onClick = { showTimeFormatDialog = true }
        )

        Spacer(Modifier.height(4.dp))
        SettingsSectionLabel(tr("Network", "Réseau"))

        SettingsActionCardRow(
            icon = Icons.Rounded.Lan,
            title = tr("HTTP proxy", "Proxy HTTP"),
            subtitle = tr("Sends your playlists, or all of Diamonds+'s traffic, through one proxy.", "Achemine vos playlists ou tout le trafic de Diamonds+ via un proxy."),
            valueText = proxyLabel,
            onClick = { showProxyDialog = true }
        )

        SettingsActionCardRow(
            icon = Icons.Rounded.Dns,
            title = tr("DNS over HTTPS", "DNS sur HTTPS"),
            subtitle = tr("Use encrypted DNS for public OkHttp names", "Utiliser un DNS chiffré pour les requêtes réseau publiques"),
            valueText = dohLabel,
            onClick = { showDohDialog = true }
        )

        SettingsSwitchCardRow(
            icon = Icons.Rounded.SignalCellularAlt,
            title = tr("Mobile data warning", "Avertissement données mobiles"),
            subtitle = tr("Say once per session when video is playing on mobile data.", "Prévenir une fois par session lors de la lecture sur données mobiles."),
            checked = settings.mobileDataWarning,
            onCheckedChange = { onUpdateSettings(settings.copy(mobileDataWarning = it)) }
        )

        SettingsActionCardRow(
            icon = Icons.Rounded.DataUsage,
            title = tr("Video quality on mobile data", "Qualité vidéo sur données mobiles"),
            subtitle = tr(
                "For streams that offer more than one quality, use a lower one on mobile data. Streams with only one quality can't be reduced.",
                "Pour les flux multi-qualités, utilise une résolution plus basse sur données mobiles."
            ),
            valueText = mobileQualityLabel,
            onClick = { showMobileQualityDialog = true }
        )

        SettingsSwitchCardRow(
            icon = Icons.Rounded.Sync,
            title = tr("Background refresh on mobile data", "Actualisation en arrière-plan sur données mobiles"),
            subtitle = tr(
                "Let scheduled playlist, guide, and catalog updates use mobile data. Manual refreshes always run.",
                "Autoriser les mises à jour automatiques sur données mobiles. Les actualisations manuelles fonctionnent toujours."
            ),
            checked = settings.backgroundRefreshMobileData,
            onCheckedChange = { onUpdateSettings(settings.copy(backgroundRefreshMobileData = it)) }
        )

        Spacer(Modifier.height(4.dp))
        SettingsSectionLabel(tr("Backup", "Sauvegarde"))

        SettingsActionCardRow(
            icon = Icons.Rounded.FileUpload,
            title = tr("Export backup", "Exporter une sauvegarde"),
            subtitle = tr("Playlists, favorites, recordings, and reminders as JSON", "Playlists, favoris, enregistrements et rappels au format JSON"),
            onClick = {
                val json = BackupCryptoManager.exportPlainJson(settings, includeCredentials = true)
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val file = File(dir, "diamonds_backup_$stamp.json")
                runCatching { file.writeText(json, Charsets.UTF_8) }
                exportedFileSummary = file.name
                exportedPayloadText = json
                Toast.makeText(context, backupExportedToast, Toast.LENGTH_SHORT).show()
                showExportPlainDialog = true
            }
        )

        SettingsActionCardRow(
            icon = Icons.Rounded.EnhancedEncryption,
            title = tr("Encrypted portable backup", "Sauvegarde portable chiffrée"),
            subtitle = tr("Include playlist and provider credentials inside a passphrase-protected file", "Inclut vos playlists et identifiants dans un fichier protégé par mot de passe"),
            onClick = { showExportEncryptedDialog = true }
        )

        SettingsActionCardRow(
            icon = Icons.Rounded.FileDownload,
            title = tr("Import backup", "Importer une sauvegarde"),
            subtitle = tr("Preview JSON or encrypted .dpb backups before applying", "Prévisualiser une sauvegarde JSON ou chiffrée .dpb avant de l'appliquer"),
            onClick = {
                importRawText = ""
                importPassphrase = ""
                importPreview = null
                showImportDialog = true
            }
        )

        Spacer(Modifier.height(12.dp))
    }

    if (showLanguageDialog) {
        OptionPickerDialog(
            title = tr("App language", "Langue de l'application"),
            options = listOf(
                Triple("English", "🇬🇧 English", "English (Default)"),
                Triple("Français", "🇫🇷 Français", "French"),
                Triple("العربية", "🇸🇦 العربية", "Arabic"),
                Triple("Español", "🇪🇸 Español", "Spanish"),
                Triple("Português", "🇵🇹 Português", "Portuguese"),
                Triple("Italiano", "🇮🇹 Italiano", "Italian"),
                Triple("Русский", "🇷🇺 Русский", "Russian"),
                Triple("Ελληνικά", "🇬🇷 Ελληνικά", "Greek")
            ),
            selectedKey = settings.language,
            onSelect = { lang -> onSelectLanguage(lang) },
            onDismiss = { showLanguageDialog = false }
        )
    }

    if (showTimeFormatDialog) {
        OptionPickerDialog(
            title = tr("Time format", "Format de l'heure"),
            options = listOf(
                Triple("auto", tr("Auto", "Auto"), tr("Follow Android system clock", "Suivre l'horloge du système Android")),
                Triple("24h", tr("24-hour", "24 heures"), "14:30, 21:00"),
                Triple("12h", tr("12-hour", "12 heures"), "2:30 PM, 9:00 PM")
            ),
            selectedKey = settings.timeFormat,
            onSelect = { onUpdateSettings(settings.copy(timeFormat = it)) },
            onDismiss = { showTimeFormatDialog = false }
        )
    }

    if (showProxyDialog) {
        var draftHost by remember(settings.httpProxyHost) { mutableStateOf(settings.httpProxyHost) }
        var draftScope by remember(settings.httpProxyScope) { mutableStateOf(settings.httpProxyScope) }
        Dialog(onDismissRequest = { showProxyDialog = false }) {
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
                    Text(tr("HTTP proxy", "Proxy HTTP"), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    CloseCircleButton(onClick = { showProxyDialog = false })
                }
                OutlinedTextField(
                    value = draftHost,
                    onValueChange = { draftHost = it },
                    label = { Text(tr("Proxy address (host:port)", "Adresse proxy (hôte:port)")) },
                    placeholder = { Text("192.168.1.50:8080") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(
                        "playlists" to tr("Playlists only", "Playlists uniquement"),
                        "all" to tr("All traffic", "Tout le trafic")
                    ).forEach { (key, label) ->
                        val active = draftScope == key
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) DiamondProColors.GoldTint else DiamondProColors.SurfaceCard)
                                .border(1.dp, if (active) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
                                .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) { draftScope = key }
                                .padding(vertical = 10.dp, horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, color = if (active) Color.White else DiamondProColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (settings.httpProxyHost.isNotBlank()) {
                        TextButton(onClick = {
                            onUpdateSettings(settings.copy(httpProxyHost = ""))
                            Toast.makeText(context, savedToast, Toast.LENGTH_SHORT).show()
                            showProxyDialog = false
                        }) {
                            Text(tr("Turn off", "Désactiver"), color = Color(0xFFFCA5A5))
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onUpdateSettings(settings.copy(httpProxyHost = draftHost.trim(), httpProxyScope = draftScope))
                            Toast.makeText(context, savedToast, Toast.LENGTH_SHORT).show()
                            showProxyDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary)
                    ) {
                        Text(tr("Save", "Enregistrer"), color = Color(0xFF0A0D16), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showDohDialog) {
        OptionPickerDialog(
            title = tr("DNS over HTTPS", "DNS sur HTTPS"),
            options = listOf(
                Triple("off", tr("Off", "Désactivé"), tr("Use device default DNS", "Utiliser le DNS par défaut de l'appareil")),
                Triple("cloudflare", "Cloudflare (1.1.1.1)", "https://cloudflare-dns.com/dns-query"),
                Triple("google", "Google (8.8.8.8)", "https://dns.google/dns-query"),
                Triple("quad9", "Quad9 (9.9.9.9)", "https://dns.quad9.net/dns-query"),
                Triple("adguard", "AdGuard DNS", "https://dns.adguard-dns.com/dns-query")
            ),
            selectedKey = settings.dnsOverHttps,
            onSelect = { onUpdateSettings(settings.copy(dnsOverHttps = it)) },
            onDismiss = { showDohDialog = false }
        )
    }

    if (showMobileQualityDialog) {
        OptionPickerDialog(
            title = tr("Video quality on mobile data", "Qualité vidéo sur données mobiles"),
            options = listOf(
                Triple("auto", tr("Auto", "Auto"), tr("Adaptive streaming bitrate", "Débit adaptatif automatique")),
                Triple("1080p", "1080p Full HD", tr("Cap mobile playback at 1080p", "Limiter la lecture mobile à 1080p")),
                Triple("720p", "720p HD", tr("Save cellular data with crisp HD", "Économiser les données en HD")),
                Triple("480p", "480p SD", tr("Low mobile data consumption", "Faible consommation de données")),
                Triple("lowest", tr("Lowest", "Minimale"), tr("Always select lowest available variant", "Toujours choisir la plus petite variante"))
            ),
            selectedKey = settings.mobileDataQuality,
            onSelect = { onUpdateSettings(settings.copy(mobileDataQuality = it)) },
            onDismiss = { showMobileQualityDialog = false }
        )
    }

    if (showExportPlainDialog) {
        Dialog(onDismissRequest = { showExportPlainDialog = false }) {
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
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Export backup", "Exporter une sauvegarde"), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    CloseCircleButton(onClick = { showExportPlainDialog = false })
                }
                HorizontalDivider(color = DiamondProColors.BorderSubtle)
                Text(
                    text = "${tr("Saved file:", "Fichier enregistré :")} $exportedFileSummary",
                    color = DiamondProColors.GoldPrimary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "${settings.playlists.size} ${tr("playlists", "playlists")} · ${settings.favoriteChannelIds.size + settings.favoriteVodIds.size} ${tr("favorites", "favoris")}",
                    color = DiamondProColors.TextSecondary,
                    fontSize = 12.sp
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { copyToClipboard(context, "Backup JSON", exportedPayloadText) },
                        border = BorderStroke(1.dp, DiamondProColors.GoldBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(tr("Copy JSON", "Copier JSON"), color = DiamondProColors.GoldPrimary, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { showExportPlainDialog = false },
                        colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(tr("Done", "Terminé"), color = Color(0xFF0A0D16), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showExportEncryptedDialog) {
        var pass1 by remember { mutableStateOf("") }
        var pass2 by remember { mutableStateOf("") }
        var errText by remember { mutableStateOf("") }
        val mismatchErr = tr("Passphrases do not match", "Les mots de passe ne correspondent pas")
        val shortErr = tr("Enter at least 4 characters", "Entrez au moins 4 caractères")

        Dialog(onDismissRequest = { showExportEncryptedDialog = false }) {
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
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Encrypted portable backup", "Sauvegarde portable chiffrée"), color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold)
                    CloseCircleButton(onClick = { showExportEncryptedDialog = false })
                }
                Text(
                    text = tr("Protect your backup with AES-256 encryption before exporting.", "Protégez votre sauvegarde avec un chiffrement AES-256 avant l'export."),
                    color = DiamondProColors.TextSecondary,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = pass1,
                    onValueChange = { pass1 = it; errText = "" },
                    label = { Text(tr("Passphrase", "Mot de passe")) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pass2,
                    onValueChange = { pass2 = it; errText = "" },
                    label = { Text(tr("Confirm passphrase", "Confirmer le mot de passe")) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errText.isNotBlank()) {
                    Text(errText, color = Color(0xFFFCA5A5), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = {
                        when {
                            pass1.length < 4 -> errText = shortErr
                            pass1 != pass2 -> errText = mismatchErr
                            else -> {
                                val encrypted = BackupCryptoManager.exportEncryptedBackup(settings, pass1)
                                val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                                val file = File(dir, "diamonds_backup_$stamp.dpb")
                                runCatching { file.writeText(encrypted, Charsets.UTF_8) }
                                exportedFileSummary = file.name
                                exportedPayloadText = encrypted
                                Toast.makeText(context, backupExportedToast, Toast.LENGTH_SHORT).show()
                                showExportEncryptedDialog = false
                                showExportPlainDialog = true
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(tr("Encrypt & Export", "Chiffrer & Exporter"), color = Color(0xFF0A0D16), fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showImportDialog) {
        val wrongPassLabel = tr("Wrong passphrase or invalid backup file", "Mot de passe incorrect ou fichier invalide")
        Dialog(onDismissRequest = { showImportDialog = false }) {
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
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Import backup", "Importer une sauvegarde"), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    CloseCircleButton(onClick = { showImportDialog = false })
                }
                HorizontalDivider(color = DiamondProColors.BorderSubtle)
                OutlinedButton(
                    onClick = {
                        runCatching { importFileLauncher.launch(arrayOf("*/*")) }
                            .onFailure { Toast.makeText(context, fileReadErrorToast, Toast.LENGTH_SHORT).show() }
                    },
                    border = BorderStroke(1.dp, DiamondProColors.GoldBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Pick backup file (.json / .dpb)", "Choisir un fichier (.json / .dpb)"), color = DiamondProColors.GoldPrimary, fontWeight = FontWeight.Bold)
                }
                OutlinedTextField(
                    value = importRawText,
                    onValueChange = {
                        importRawText = it
                        importPreview = if (it.isBlank()) null else BackupCryptoManager.inspectAndDecode(it, importPassphrase)
                    },
                    label = { Text(tr("Or paste backup JSON / encrypted text", "Ou coller le contenu JSON / chiffré")) },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                val isEncryptedInput = importRawText.isNotBlank() && BackupCryptoManager.isEncryptedBackupText(importRawText)
                if (isEncryptedInput) {
                    OutlinedTextField(
                        value = importPassphrase,
                        onValueChange = {
                            importPassphrase = it
                            importPreview = BackupCryptoManager.inspectAndDecode(importRawText, it)
                        },
                        label = { Text(tr("Backup passphrase", "Mot de passe de la sauvegarde")) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                val preview = importPreview
                if (preview != null) {
                    if (preview.restoredSettings != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(DiamondProColors.BgMidnight)
                                .border(1.dp, DiamondProColors.EmeraldBorder, RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(tr("Backup preview ready", "Aperçu de la sauvegarde prêt"), color = DiamondProColors.Emerald, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                            Text("${tr("Playlists", "Playlists")}: ${preview.playlistsCount}", color = Color.White, fontSize = 12.sp)
                            Text("${tr("Favorites", "Favoris")}: ${preview.favoritesCount}", color = Color.White, fontSize = 12.sp)
                            Text("${tr("Language", "Langue")}: ${preview.language}", color = DiamondProColors.TextSecondary, fontSize = 11.5.sp)
                        }
                    } else if (!isEncryptedInput || importPassphrase.isNotBlank()) {
                        Text(wrongPassLabel, color = Color(0xFFFCA5A5), fontSize = 11.5.sp)
                    }
                }
                Button(
                    onClick = {
                        val decoded = BackupCryptoManager.inspectAndDecode(importRawText, importPassphrase)
                        val restored = decoded.restoredSettings
                        if (restored != null) {
                            onRestoreBackup(restored)
                            Toast.makeText(context, backupRestoredToast, Toast.LENGTH_SHORT).show()
                            showImportDialog = false
                        } else {
                            importPreview = decoded
                        }
                    },
                    enabled = importPreview?.restoredSettings != null,
                    colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(tr("Apply backup", "Appliquer la sauvegarde"), color = Color(0xFF0A0D16), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ============================================================================
// LIVE TV SETTINGS PANE (Layout Cards, Channel Grouping, Quality Tags, Guide, Browse, Reminders)
// ============================================================================
@Composable
fun LiveTvSettingsPane(
    settings: PlayerLocalSettings,
    onUpdateSettings: (PlayerLocalSettings) -> Unit,
    onClose: () -> Unit
) {
    var showPlayLastStartDialog by remember { mutableStateOf(false) }
    var showFutureGuideDialog by remember { mutableStateOf(false) }
    var showDefaultCategoryDialog by remember { mutableStateOf(false) }
    var showCategorySortDialog by remember { mutableStateOf(false) }
    var showRemindLeadDialog by remember { mutableStateOf(false) }
    var showRemindActionDialog by remember { mutableStateOf(false) }

    val playLastStartLabel = when (settings.playLastChannelOnStart) {
        "live_tv" -> tr("Open Live TV", "Ouvrir Live TV")
        "fullscreen" -> tr("Play Fullscreen", "Plein écran")
        else -> tr("Off", "Désactivé")
    }
    val shiftMin = settings.guideTimeShiftMinutes
    val shiftDisplay = when {
        shiftMin == 0 -> tr("No shift", "Aucun")
        shiftMin > 0 -> {
            val h = shiftMin / 60
            val m = shiftMin % 60
            if (h > 0 && m > 0) "+${h}h${m}m" else if (h > 0) "+${h}h" else "+${m}m"
        }
        else -> {
            val absM = -shiftMin
            val h = absM / 60
            val m = absM % 60
            if (h > 0 && m > 0) "-${h}h${m}m" else if (h > 0) "-${h}h" else "-${m}m"
        }
    }
    val futureGuideLabel = if (settings.futureGuideDays == 1) {
        "1 ${tr("day", "jour")}"
    } else {
        "${settings.futureGuideDays} ${tr("days", "jours")}"
    }
    val defaultCatLabel = when (settings.defaultLiveCategory) {
        "ALL" -> tr("All Channels", "Toutes les chaînes")
        "FAV" -> tr("Favorites", "Favoris")
        "RECENT" -> tr("Recently Watching", "Récemment regardées")
        else -> tr("Last used", "Dernière utilisée")
    }
    val catSortLabel = when (settings.categorySortOrder) {
        "az" -> "A–Z"
        "za" -> "Z–A"
        "most_items" -> tr("Most items", "Plus remplie")
        else -> tr("Provider Default", "Par défaut (fournisseur)")
    }
    val remindLeadLabel = if (settings.reminderLeadMinutes <= 0) {
        tr("At start", "Au début")
    } else {
        "${settings.reminderLeadMinutes} ${tr("min before", "min avant")}"
    }
    val remindActionLabel = when (settings.reminderDueAction) {
        "switch" -> tr("Switch to channel", "Basculer sur la chaîne")
        else -> tr("Notify me", "Me notifier")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ExtraPaneHeader(
            title = tr("Live TV", "Live TV"),
            subtitle = tr("Channels, guide, categories, and reminders.", "Chaînes, guide, catégories et rappels."),
            onClose = onClose
        )

        SettingsSectionLabel(tr("Layout", "Disposition"))

        // Visual Live TV Layout Card Selector (TV guide vs Channel list)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(DiamondProColors.SurfaceCard)
                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tr("Live TV layout", "Disposition Live TV"), color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                Text(tr("How Live TV shows your channels.", "Comment Live TV affiche vos chaînes."), color = DiamondProColors.TextSecondary, fontSize = 11.5.sp)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LiveTvLayoutPreviewCard(
                    title = tr("TV guide", "Guide TV"),
                    subtitle = tr("What's on over the next few hours", "Ce qui passe dans les prochaines heures"),
                    isGuideStyle = true,
                    selected = settings.liveTvLayout != "channel_list",
                    onClick = { onUpdateSettings(settings.copy(liveTvLayout = "tv_guide")) },
                    modifier = Modifier.weight(1f)
                )
                LiveTvLayoutPreviewCard(
                    title = tr("Channel list", "Liste des chaînes"),
                    subtitle = tr("What's on now and next, channel by channel", "En cours et à suivre, chaîne par chaîne"),
                    isGuideStyle = false,
                    selected = settings.liveTvLayout == "channel_list",
                    onClick = { onUpdateSettings(settings.copy(liveTvLayout = "channel_list")) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        SettingsSectionLabel(tr("General", "Général"))

        SettingsSwitchCardRow(
            icon = Icons.Rounded.Image,
            title = tr("Program artwork", "Affiches de programmes"),
            subtitle = tr("Show TMDB and TVMaze artwork for programs on Home's channel rows.", "Afficher les visuels TMDB et TVMaze sur les rangées de chaînes."),
            checked = settings.programArtwork,
            onCheckedChange = { onUpdateSettings(settings.copy(programArtwork = it)) }
        )

        SettingsSwitchCardRow(
            icon = Icons.Rounded.Wallpaper,
            title = tr("Program artwork backgrounds", "Arrière-plans de programmes"),
            subtitle = tr("Slide the selected program's artwork in behind the Live TV details and the Home page.", "Afficher l'affiche du programme sélectionné en arrière-plan."),
            checked = settings.programArtworkBackgrounds,
            onCheckedChange = { onUpdateSettings(settings.copy(programArtworkBackgrounds = it)) }
        )

        SettingsSwitchCardRow(
            icon = Icons.Rounded.Layers,
            title = tr("Group channel versions", "Regrouper les versions d'une chaîne"),
            subtitle = tr(
                "One row for a channel's 4K, FHD, HD, SD and codec versions, in every playlist. A playlist's own settings can set it differently.",
                "Une seule ligne pour les versions 4K, FHD, HD, SD et HEVC d'une même chaîne."
            ),
            checked = settings.groupChannelVersions,
            onCheckedChange = { onUpdateSettings(settings.copy(groupChannelVersions = it)) }
        )

        SettingsSwitchCardRow(
            icon = Icons.Rounded.FilterNone,
            title = tr("Show version count", "Afficher le nombre de versions"),
            subtitle = tr("Show how many versions a grouped channel has after its name.", "Indiquer le nombre de variantes disponibles après le nom de la chaîne."),
            checked = settings.showVersionCount,
            onCheckedChange = { onUpdateSettings(settings.copy(showVersionCount = it)) }
        )

        SettingsSwitchCardRow(
            icon = Icons.Rounded.Hd,
            title = tr("Channel quality tags", "Badges de qualité des chaînes"),
            subtitle = tr(
                "Show each channel's picture quality (FHD 50, 4K) after its name. Channels learn it when they play or when you check a category.",
                "Afficher la qualité vidéo (FHD 50, 4K, HEVC) à côté du nom de chaque chaîne."
            ),
            checked = settings.channelQualityTags,
            onCheckedChange = { onUpdateSettings(settings.copy(channelQualityTags = it)) }
        )

        SettingsActionCardRow(
            icon = Icons.Rounded.PlayCircleOutline,
            title = tr("Play last channel on app start", "Lire la dernière chaîne au démarrage"),
            subtitle = tr("Choose whether the most recently played live channel starts when Diamonds+ opens.", "Lancer automatiquement la dernière chaîne regardée à l'ouverture de Diamonds+."),
            valueText = playLastStartLabel,
            onClick = { showPlayLastStartDialog = true }
        )

        SettingsSwitchCardRow(
            icon = Icons.Rounded.History,
            title = tr("Resume last channel", "Reprendre la dernière chaîne"),
            subtitle = tr("Automatically tune the last watched channel when you open Live TV.", "Sélectionner automatiquement la dernière chaîne en ouvrant Live TV."),
            checked = settings.resumeLastChannel,
            onCheckedChange = { onUpdateSettings(settings.copy(resumeLastChannel = it)) }
        )

        SettingsSwitchCardRow(
            icon = Icons.Rounded.AltRoute,
            title = tr("Backup streams", "Flux de secours"),
            subtitle = tr("When a channel stops working, try its other versions first, then another copy of it.", "Si un flux échoue, basculer automatiquement vers une autre variante disponible."),
            checked = settings.backupStreamsEnabled,
            onCheckedChange = { onUpdateSettings(settings.copy(backupStreamsEnabled = it)) }
        )

        Spacer(Modifier.height(4.dp))
        SettingsSectionLabel(tr("Guide", "Guide"))

        // Guide time shift segmented control (-15m / No shift / +15m)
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
                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = DiamondProColors.TextSecondary, modifier = Modifier.size(18.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tr("Guide time shift", "Décalage horaire du guide"), color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                Text(tr("Move program times when the XMLTV feed clock is wrong", "Décaler les horaires si l'horloge du flux XMLTV est inexacte"), color = DiamondProColors.TextSecondary, fontSize = 11.5.sp)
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
                        .background(if (shiftMin < 0) DiamondProColors.GoldPrimary else Color.Transparent)
                        .tvFocusableClickable(shape = RoundedCornerShape(99.dp)) {
                            val next = (shiftMin - 15).coerceIn(-720, 720)
                            onUpdateSettings(settings.copy(guideTimeShiftMinutes = next, epgTimeOffsetHours = next / 60))
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("-15m", color = if (shiftMin < 0) Color(0xFF0A0D16) else DiamondProColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (shiftMin == 0) DiamondProColors.GoldPrimary else Color.Transparent)
                        .tvFocusableClickable(shape = RoundedCornerShape(99.dp)) {
                            onUpdateSettings(settings.copy(guideTimeShiftMinutes = 0, epgTimeOffsetHours = 0))
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(shiftDisplay, color = if (shiftMin == 0) Color(0xFF0A0D16) else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (shiftMin > 0) DiamondProColors.GoldPrimary else Color.Transparent)
                        .tvFocusableClickable(shape = RoundedCornerShape(99.dp)) {
                            val next = (shiftMin + 15).coerceIn(-720, 720)
                            onUpdateSettings(settings.copy(guideTimeShiftMinutes = next, epgTimeOffsetHours = next / 60))
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("+15m", color = if (shiftMin > 0) Color(0xFF0A0D16) else DiamondProColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        SettingsActionCardRow(
            icon = Icons.Rounded.CalendarMonth,
            title = tr("Future guide", "Guide à venir"),
            subtitle = tr("Import upcoming programs on the next guide refresh; longer windows use more storage.", "Importer les programmes futurs lors de l'actualisation ; une durée plus longue utilise plus d'espace."),
            valueText = futureGuideLabel,
            onClick = { showFutureGuideDialog = true }
        )

        Spacer(Modifier.height(4.dp))
        SettingsSectionLabel(tr("Browse", "Navigation"))

        SettingsActionCardRow(
            icon = Icons.Rounded.Category,
            title = tr("Default category", "Catégorie par défaut"),
            subtitle = tr("Where Live TV opens without a launch request", "Catégorie ouverte par défaut au lancement de Live TV"),
            valueText = defaultCatLabel,
            onClick = { showDefaultCategoryDialog = true }
        )

        SettingsActionCardRow(
            icon = Icons.Rounded.Sort,
            title = tr("Category sort", "Tri des catégories"),
            subtitle = tr("Applies to Live TV, Movies, and Series", "S'applique à Live TV, Films et Séries"),
            valueText = catSortLabel,
            onClick = { showCategorySortDialog = true }
        )

        Spacer(Modifier.height(4.dp))
        SettingsSectionLabel(tr("Reminders", "Rappels"))

        SettingsActionCardRow(
            icon = Icons.Rounded.NotificationsNone,
            title = tr("Remind me", "Me rappeler"),
            subtitle = tr("How long before a program starts. Reminders already set keep theirs.", "Combien de temps avant le début d'un programme."),
            valueText = remindLeadLabel,
            onClick = { showRemindLeadDialog = true }
        )

        SettingsActionCardRow(
            icon = Icons.Rounded.NotificationsActive,
            title = tr("When a reminder is due", "À l'heure du rappel"),
            subtitle = tr(
                "While Diamonds+ is open, reminders show on screen instead of as a notification. Switch to the channel plays it after 10 seconds unless you dismiss it.",
                "Lorsque Diamonds+ est ouvert, les rappels s'affichent à l'écran. Le mode bascule lance la chaîne après 10 secondes."
            ),
            valueText = remindActionLabel,
            onClick = { showRemindActionDialog = true }
        )

        Spacer(Modifier.height(12.dp))
    }

    if (showPlayLastStartDialog) {
        OptionPickerDialog(
            title = tr("Play last channel on app start", "Lire la dernière chaîne au démarrage"),
            options = listOf(
                Triple("off", tr("Off", "Désactivé"), tr("Start normally on Home screen", "Démarrer normalement sur l'écran d'accueil")),
                Triple("live_tv", tr("Open Live TV", "Ouvrir Live TV"), tr("Open Live TV tuned to your last channel", "Ouvrir Live TV sur la dernière chaîne")),
                Triple("fullscreen", tr("Play Fullscreen", "Plein écran"), tr("Launch directly into fullscreen playback", "Lancer directement la chaîne en plein écran"))
            ),
            selectedKey = settings.playLastChannelOnStart,
            onSelect = { onUpdateSettings(settings.copy(playLastChannelOnStart = it)) },
            onDismiss = { showPlayLastStartDialog = false }
        )
    }

    if (showFutureGuideDialog) {
        OptionPickerDialog(
            title = tr("Future guide", "Guide à venir"),
            options = listOf(
                Triple("1", "1 ${tr("day", "jour")}", tr("Fastest sync, minimal storage", "Synchronisation rapide, stockage minimal")),
                Triple("2", "2 ${tr("days", "jours")}", tr("Recommended balance", "Équilibre recommandé")),
                Triple("3", "3 ${tr("days", "jours")}", tr("Weekend look-ahead", "Aperçu sur 3 jours")),
                Triple("5", "5 ${tr("days", "jours")}", tr("Extended TV schedule", "Programme étendu")),
                Triple("7", "7 ${tr("days", "jours")}", tr("Full week TV guide", "Guide TV sur une semaine complète"))
            ),
            selectedKey = settings.futureGuideDays.toString(),
            onSelect = { onUpdateSettings(settings.copy(futureGuideDays = it.toIntOrNull() ?: 2)) },
            onDismiss = { showFutureGuideDialog = false }
        )
    }

    if (showDefaultCategoryDialog) {
        OptionPickerDialog(
            title = tr("Default category", "Catégorie par défaut"),
            options = listOf(
                Triple("last_used", tr("Last used", "Dernière utilisée"), tr("Return to the category you were browsing", "Revenir à la dernière catégorie consultée")),
                Triple("ALL", tr("All Channels", "Toutes les chaînes"), tr("Start with the complete channel directory", "Afficher toutes les chaînes")),
                Triple("FAV", tr("Favorites", "Favoris"), tr("Jump straight into your favorite channels", "Ouvrir directement vos chaînes favorites")),
                Triple("RECENT", tr("Recently Watching", "Récemment regardées"), tr("Start with your recently watched channels", "Ouvrir vos chaînes récentes"))
            ),
            selectedKey = settings.defaultLiveCategory,
            onSelect = { onUpdateSettings(settings.copy(defaultLiveCategory = it)) },
            onDismiss = { showDefaultCategoryDialog = false }
        )
    }

    if (showCategorySortDialog) {
        OptionPickerDialog(
            title = tr("Category sort", "Tri des catégories"),
            options = listOf(
                Triple("provider", tr("Provider Default", "Par défaut (fournisseur)"), tr("Original order from your playlist", "Ordre d'origine de votre playlist")),
                Triple("az", "A–Z", tr("Alphabetical ascending", "Ordre alphabétique croissant")),
                Triple("za", "Z–A", tr("Alphabetical descending", "Ordre alphabétique décroissant")),
                Triple("most_items", tr("Most items", "Plus remplie"), tr("Largest categories first", "Catégories les plus remplies en premier"))
            ),
            selectedKey = settings.categorySortOrder,
            onSelect = { onUpdateSettings(settings.copy(categorySortOrder = it)) },
            onDismiss = { showCategorySortDialog = false }
        )
    }

    if (showRemindLeadDialog) {
        OptionPickerDialog(
            title = tr("Remind me", "Me rappeler"),
            options = listOf(
                Triple("0", tr("At start", "Au début"), tr("Notify right when the program begins", "Notifier au début exact du programme")),
                Triple("5", "5 ${tr("min before", "min avant")}", tr("Recommended lead time", "Délai recommandé")),
                Triple("10", "10 ${tr("min before", "min avant")}", ""),
                Triple("15", "15 ${tr("min before", "min avant")}", ""),
                Triple("30", "30 ${tr("min before", "min avant")}", "")
            ),
            selectedKey = settings.reminderLeadMinutes.toString(),
            onSelect = { onUpdateSettings(settings.copy(reminderLeadMinutes = it.toIntOrNull() ?: 5)) },
            onDismiss = { showRemindLeadDialog = false }
        )
    }

    if (showRemindActionDialog) {
        OptionPickerDialog(
            title = tr("When a reminder is due", "À l'heure du rappel"),
            options = listOf(
                Triple("notify", tr("Notify me", "Me notifier"), tr("Show an on-screen alert with a Watch button", "Afficher une alerte à l'écran avec bouton Regarder")),
                Triple("switch", tr("Switch to channel", "Basculer sur la chaîne"), tr("Auto-tune after a 10-second countdown", "Lancer automatiquement la chaîne après 10 secondes"))
            ),
            selectedKey = settings.reminderDueAction,
            onSelect = { onUpdateSettings(settings.copy(reminderDueAction = it)) },
            onDismiss = { showRemindActionDialog = false }
        )
    }
}

@Composable
private fun LiveTvLayoutPreviewCard(
    title: String,
    subtitle: String,
    isGuideStyle: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) DiamondProColors.GoldTint else DiamondProColors.BgMidnight)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle,
                shape = RoundedCornerShape(14.dp)
            )
            .tvFocusableClickable(shape = RoundedCornerShape(14.dp), onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(DiamondProColors.BgDeepPanel)
                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
                .padding(8.dp)
        ) {
            if (isGuideStyle) {
                // Mini TV Guide grid wireframe with vertical live indicator bar
                Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxSize()) {
                    repeat(4) { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(12.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(DiamondProColors.SurfaceElevated)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(if (row % 2 == 0) 0.48f else 0.34f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (row == 1) DiamondProColors.GoldPrimary.copy(alpha = 0.35f) else DiamondProColors.SurfaceElevated)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(if (row % 2 == 0) 0.52f else 0.66f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(DiamondProColors.SurfaceCard)
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 34.dp)
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(DiamondProColors.GoldPrimary)
                )
            } else {
                // Mini Channel List wireframe
                Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxSize()) {
                    repeat(4) { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (row == 1) DiamondProColors.GoldPrimary.copy(alpha = 0.25f) else Color.Transparent)
                                .padding(horizontal = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(DiamondProColors.SurfaceElevated)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(if (row == 1) Color.White.copy(alpha = 0.7f) else DiamondProColors.TextMuted.copy(alpha = 0.5f))
                            )
                        }
                    }
                }
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(DiamondProColors.GoldPrimary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color(0xFF0A0D16), modifier = Modifier.size(13.dp))
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = DiamondProColors.TextSecondary, fontSize = 10.5.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
