package com.diamondplus.player.ui.livetv

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.diamondplus.player.data.local.CategoryEntity
import com.diamondplus.player.data.local.ChannelEntity
import com.diamondplus.player.data.remote.EpgNowNext
import com.diamondplus.player.ui.theme.DiamondProColors
import com.diamondplus.player.ui.theme.DiamondProLogo

@Composable
fun LiveTvThreeColumnScreen(
    screenTitle: String = "Live TV",
    categories: List<CategoryEntity>,
    channels: List<ChannelEntity>,
    selectedCategoryId: String,
    previewChannel: ChannelEntity?,
    previewEpg: EpgNowNext?,
    searchQuery: String,
    parentalEnabled: Boolean,
    parentalPin: String,
    unlockedCategoryIds: Set<String>,
    onUnlockCategory: (String) -> Unit,
    onBack: () -> Unit,
    onReload: () -> Unit,
    onOpenMultiScreen: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onSelectChannelPlay: (ChannelEntity) -> Unit,
    onToggleFavorite: (ChannelEntity) -> Unit,
    onOpenFullscreen: (ChannelEntity) -> Unit,
    miniPlayerContent: @Composable (ChannelEntity) -> Unit
) {
    BackHandler { onBack() }

    var pendingPinCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }

    // Rapid double-click detector on channel rows (single click -> plays immediately in mini-player, double click -> fullscreen)
    var lastClickedChannelId by remember { mutableStateOf<String?>(null) }
    var lastClickTimeMs by remember { mutableLongStateOf(0L) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DiamondProColors.BgMidnight)
    ) {
        // Top Header Bar (< Live TV | Logo | Search | Multi-Screen | Reload)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DiamondProColors.BgDeepPanel)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .focusable()
                    .clickable(onClick = onBack)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(22.dp))
                Text(screenTitle, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            }

            DiamondProLogo(compact = true, showProBadge = true)

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                singleLine = true,
                placeholder = {
                    Text("Rechercher une chaîne...", color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = DiamondProColors.TextSecondary, modifier = Modifier.size(18.dp))
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            )

            // Multi-Screen (2–4 Live Channels)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(DiamondProColors.SurfaceCard)
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(10.dp))
                    .focusable()
                    .clickable(onClick = onOpenMultiScreen)
                    .padding(horizontal = 11.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.GridView, contentDescription = "Multi-Screen", tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                Text("Multi-Écran", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            // Visible 1-Click Reload / Actualiser Button
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(DiamondProColors.GoldTint)
                    .border(1.dp, DiamondProColors.GoldPrimary, RoundedCornerShape(10.dp))
                    .focusable()
                    .clickable(onClick = onReload)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Actualiser", tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(16.dp))
                Text("Reload", color = DiamondProColors.GoldPrimary, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(DiamondProColors.BorderSubtle))

        // 3 Clean Divided Columns
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            // Column 1: CATEGORIES
            Column(
                modifier = Modifier
                    .weight(0.26f)
                    .fillMaxHeight()
                    .background(DiamondProColors.BgMidnight)
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "CATÉGORIES (${categories.size})",
                        color = DiamondProColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    )
                    Icon(Icons.Rounded.Layers, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(16.dp))
                }

                LazyColumn(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxSize()) {
                    items(categories, key = { it.id }) { category ->
                        val isLocked = parentalEnabled && category.isAdultLocked && category.id !in unlockedCategoryIds
                        DiamondTvFocusableRow(
                            isSelected = category.id == selectedCategoryId,
                            onClick = {
                                if (isLocked) {
                                    pendingPinCategory = category
                                    pinInput = ""
                                    pinError = false
                                } else {
                                    onSelectCategory(category.id)
                                }
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = category.name,
                                    color = if (category.id == selectedCategoryId) DiamondProColors.GoldPrimary else Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = if (category.id == selectedCategoryId) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isLocked) {
                                    Icon(
                                        Icons.Rounded.Lock,
                                        contentDescription = "Verrouillé",
                                        tint = DiamondProColors.Crimson,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(DiamondProColors.BorderSubtle))

            // Column 2: CHANNELS
            Column(
                modifier = Modifier
                    .weight(0.35f)
                    .fillMaxHeight()
                    .background(DiamondProColors.BgMidnight)
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "CHAÎNES (${channels.size})",
                        color = DiamondProColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    )
                    Text(
                        text = "1x Lire · 2x Plein écran",
                        color = DiamondProColors.TextMuted,
                        fontSize = 10.sp
                    )
                }

                if (channels.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Rounded.Tv, contentDescription = null, tint = DiamondProColors.TextMuted.copy(alpha = 0.6f), modifier = Modifier.size(38.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("Aucune chaîne", color = DiamondProColors.TextMuted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxSize()) {
                        items(channels, key = { it.id }) { channel ->
                            val isCurrent = previewChannel?.id == channel.id
                            DiamondTvFocusableRow(
                                isSelected = isCurrent,
                                onClick = {
                                    val now = System.currentTimeMillis()
                                    if (lastClickedChannelId == channel.id && (now - lastClickTimeMs) <= 450L) {
                                        lastClickedChannelId = null
                                        onOpenFullscreen(channel)
                                    } else {
                                        lastClickedChannelId = channel.id
                                        lastClickTimeMs = now
                                        onSelectChannelPlay(channel)
                                    }
                                },
                                onDoubleClick = {
                                    onSelectChannelPlay(channel)
                                    onOpenFullscreen(channel)
                                }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                                ) {
                                    AsyncImage(
                                        model = channel.logoUrl,
                                        contentDescription = channel.name,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(DiamondProColors.SurfaceElevated)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = channel.name,
                                            color = if (isCurrent) DiamondProColors.GoldPrimary else Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val subtitle = if (isCurrent && !previewEpg?.currentTitle.isNullOrBlank()) {
                                            listOfNotNull(
                                                previewEpg?.currentTimeRange?.takeIf { it.isNotBlank() },
                                                previewEpg?.currentTitle
                                            ).joinToString(" · ")
                                        } else {
                                            channel.currentProgramTitle.ifBlank { "Live · HD / 4K" }
                                        }
                                        Text(
                                            text = subtitle,
                                            color = DiamondProColors.TextSecondary,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (isCurrent && (previewEpg?.progressFraction ?: 0f) > 0f) {
                                            Spacer(Modifier.height(3.dp))
                                            LinearProgressIndicator(
                                                progress = { previewEpg?.progressFraction ?: 0f },
                                                color = DiamondProColors.GoldPrimary,
                                                trackColor = DiamondProColors.BorderSubtle,
                                                modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(99.dp))
                                            )
                                        }
                                    }
                                    // Favorite Star Toggle
                                    IconButton(
                                        onClick = { onToggleFavorite(channel) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (channel.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                            contentDescription = "Favori",
                                            tint = if (channel.isFavorite) DiamondProColors.GoldPrimary else DiamondProColors.TextMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    // Direct Fullscreen Button
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(DiamondProColors.GoldTint)
                                            .border(1.dp, DiamondProColors.GoldBorder, RoundedCornerShape(8.dp))
                                            .clickable { onOpenFullscreen(channel) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Fullscreen,
                                            contentDescription = "Plein écran",
                                            tint = DiamondProColors.GoldPrimary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(DiamondProColors.BorderSubtle))

            // Column 3: LIVE INLINE MINI-PLAYER + LOCALIZED EPG GUIDE
            Column(
                modifier = Modifier
                    .weight(0.39f)
                    .fillMaxHeight()
                    .background(DiamondProColors.BgMidnight)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (previewChannel == null) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Rounded.Tv, contentDescription = null, tint = DiamondProColors.TextMuted.copy(alpha = 0.6f), modifier = Modifier.size(38.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("Sélectionnez une chaîne pour lire", color = DiamondProColors.TextMuted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black)
                            .border(1.dp, DiamondProColors.GoldBorder.copy(alpha = 0.55f), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        miniPlayerContent(previewChannel)
                    }

                    // EPG Detail Card with Time Range & Live Progress Bar
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(DiamondProColors.SurfaceCard)
                            .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = previewChannel.name,
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (!previewEpg?.currentTimeRange.isNullOrBlank()) {
                                    Text(
                                        text = previewEpg?.currentTimeRange.orEmpty(),
                                        color = DiamondProColors.GoldPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Text(
                                text = "En cours : ${previewEpg?.currentTitle?.takeIf { it.isNotBlank() } ?: previewChannel.currentProgramTitle.ifBlank { "Flux en direct" }}",
                                color = DiamondProColors.GoldPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            if ((previewEpg?.progressFraction ?: 0f) > 0f) {
                                LinearProgressIndicator(
                                    progress = { previewEpg?.progressFraction ?: 0f },
                                    color = DiamondProColors.GoldPrimary,
                                    trackColor = DiamondProColors.BgMidnight,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(99.dp))
                                )
                            }

                            val nextLine = if (!previewEpg?.nextTitle.isNullOrBlank()) {
                                "À suivre (${previewEpg?.nextStartTime.orEmpty()}) : ${previewEpg?.nextTitle}"
                            } else {
                                "À suivre : ${previewChannel.nextProgramTitle.ifBlank { "Programme suivant" }}"
                            }
                            Text(
                                text = nextLine,
                                color = DiamondProColors.TextSecondary,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = { onOpenFullscreen(previewChannel) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Fullscreen, contentDescription = null, tint = Color(0xFF14110B), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Plein écran (Double-clic)", color = Color(0xFF14110B), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    // Parental PIN Unlock Dialog
    if (pendingPinCategory != null) {
        Dialog(onDismissRequest = { pendingPinCategory = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(DiamondProColors.SurfaceCard)
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(16.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Contrôle Parental", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Saisissez votre code PIN à 4 chiffres pour ouvrir « ${pendingPinCategory?.name} ».",
                    color = DiamondProColors.TextSecondary,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = {
                        pinInput = it.filter(Char::isDigit).take(4)
                        pinError = false
                    },
                    label = { Text("Code PIN (4 chiffres)") },
                    isError = pinError,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (pinError) {
                    Text("Code PIN incorrect.", color = Color(0xFFFCA5A5), fontSize = 12.sp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { pendingPinCategory = null }) {
                        Text("Annuler", color = DiamondProColors.TextSecondary)
                    }
                    Button(
                        onClick = {
                            val target = pendingPinCategory ?: return@Button
                            if (pinInput == parentalPin) {
                                onUnlockCategory(target.id)
                                onSelectCategory(target.id)
                                pendingPinCategory = null
                            } else {
                                pinError = true
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary)
                    ) {
                        Text("Déverrouiller", color = Color(0xFF14110B), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DiamondTvFocusableRow(
    isSelected: Boolean,
    onFocused: () -> Unit = {},
    onClick: () -> Unit,
    onDoubleClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(targetValue = if (isFocused) 1.02f else 1.0f, label = "dpad_focus")

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    isFocused -> DiamondProColors.GoldTint
                    isSelected -> DiamondProColors.SurfaceCard
                    else -> Color.Transparent
                }
            )
            .border(
                BorderStroke(
                    if (isFocused || isSelected) 1.dp else 0.dp,
                    when {
                        isFocused -> DiamondProColors.GoldPrimary
                        isSelected -> DiamondProColors.GoldBorder
                        else -> Color.Transparent
                    }
                ),
                RoundedCornerShape(10.dp)
            )
            .onFocusChanged { state ->
                isFocused = state.isFocused
                if (state.isFocused) onFocused()
            }
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                val code = keyEvent.nativeKeyEvent.keyCode
                if (keyEvent.type == KeyEventType.KeyUp &&
                    (code == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                        code == android.view.KeyEvent.KEYCODE_ENTER ||
                        code == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER)
                ) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .combinedClickable(
                onClick = onClick,
                onDoubleClick = onDoubleClick
            )
            .padding(horizontal = 11.dp, vertical = 9.dp),
        content = content
    )
}
