package com.diamondplus.player.ui.livetv

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import coil.compose.AsyncImage
import com.diamondplus.player.data.local.CategoryEntity
import com.diamondplus.player.data.local.ChannelEntity
import com.diamondplus.player.ui.theme.DiamondProColors
import com.diamondplus.player.ui.theme.DiamondProLogo

@Composable
fun LiveTvThreeColumnScreen(
    screenTitle: String = "Live TV",
    categories: List<CategoryEntity>,
    channels: List<ChannelEntity>,
    selectedCategoryId: String,
    previewChannel: ChannelEntity?,
    searchQuery: String,
    onBack: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onFocusChannel: (ChannelEntity) -> Unit,
    onOpenFullscreen: (ChannelEntity) -> Unit,
    miniPlayerContent: @Composable (ChannelEntity) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DiamondProColors.BgMidnight)
    ) {
        // Sleek Reference-Matched Top Header Bar (< Live TV / Replay | Logo | Search | Tune)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DiamondProColors.BgDeepPanel)
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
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
                Text(screenTitle, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
            }

            DiamondProLogo(compact = true, showProBadge = true)

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                singleLine = true,
                placeholder = {
                    Text("Search channels...", color = DiamondProColors.TextSecondary, fontSize = 13.sp)
                },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = DiamondProColors.TextSecondary, modifier = Modifier.size(18.dp))
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            )

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(DiamondProColors.SurfaceCard)
                    .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = "Filter", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }

        // Top hairline divider
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(DiamondProColors.BorderSubtle))

        // 3 Clean Divided Columns matching Screenshot 1
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            // Column 1: CATEGORIES
            Column(
                modifier = Modifier
                    .weight(0.28f)
                    .fillMaxHeight()
                    .background(DiamondProColors.BgMidnight)
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "CATEGORIES",
                        color = DiamondProColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp
                    )
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(DiamondProColors.GoldTint)
                            .border(1.dp, DiamondProColors.GoldBorder, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Layers, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(16.dp))
                    }
                }

                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                    items(categories, key = { it.id }) { category ->
                        DiamondTvFocusableRow(
                            isSelected = category.id == selectedCategoryId,
                            onClick = { onSelectCategory(category.id) }
                        ) {
                            Text(
                                text = category.name,
                                color = if (category.id == selectedCategoryId) DiamondProColors.GoldPrimary else Color.White,
                                fontSize = 13.sp,
                                fontWeight = if (category.id == selectedCategoryId) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Column Divider 1
            Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(DiamondProColors.BorderSubtle))

            // Column 2: CHANNELS
            Column(
                modifier = Modifier
                    .weight(0.34f)
                    .fillMaxHeight()
                    .background(DiamondProColors.BgMidnight)
                    .padding(14.dp)
            ) {
                if (channels.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Rounded.Tv, contentDescription = null, tint = DiamondProColors.TextMuted.copy(alpha = 0.6f), modifier = Modifier.size(38.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("No channels", color = DiamondProColors.TextMuted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                        items(channels, key = { it.id }) { channel ->
                            val isCurrent = previewChannel?.id == channel.id
                            DiamondTvFocusableRow(
                                isSelected = isCurrent,
                                onFocused = { onFocusChannel(channel) },
                                onClick = { if (isCurrent) onOpenFullscreen(channel) else onFocusChannel(channel) }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AsyncImage(
                                        model = channel.logoUrl,
                                        contentDescription = channel.name,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(DiamondProColors.SurfaceElevated)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = channel.name,
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = channel.currentProgramTitle.ifBlank { "Live · 4K HDR" },
                                            color = DiamondProColors.TextSecondary,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(DiamondProColors.GoldTint)
                                            .border(1.dp, DiamondProColors.GoldBorder, RoundedCornerShape(8.dp))
                                            .clickable { onOpenFullscreen(channel) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = "Lire ${channel.name}",
                                            tint = DiamondProColors.GoldPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Column Divider 2
            Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(DiamondProColors.BorderSubtle))

            // Column 3: MINI-PLAYER & EPG
            Column(
                modifier = Modifier
                    .weight(0.38f)
                    .fillMaxHeight()
                    .background(DiamondProColors.BgMidnight)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (previewChannel == null) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Rounded.Tv, contentDescription = null, tint = DiamondProColors.TextMuted.copy(alpha = 0.6f), modifier = Modifier.size(38.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("Select a channel", color = DiamondProColors.TextMuted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black)
                            .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(14.dp))
                            .clickable { onOpenFullscreen(previewChannel) },
                        contentAlignment = Alignment.Center
                    ) {
                        miniPlayerContent(previewChannel)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(DiamondProColors.SurfaceCard)
                            .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(previewChannel.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text("En cours : ${previewChannel.currentProgramTitle.ifBlank { "Flux en direct" }}", color = DiamondProColors.GoldPrimary, fontSize = 12.sp)
                            Text("À suivre : ${previewChannel.nextProgramTitle.ifBlank { "Programme suivant" }}", color = DiamondProColors.TextSecondary, fontSize = 12.sp)
                        }
                        Button(
                            onClick = { onOpenFullscreen(previewChannel) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xFF14110B), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Lire en plein écran", color = Color(0xFF14110B), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DiamondTvFocusableRow(
    isSelected: Boolean,
    onFocused: () -> Unit = {},
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(targetValue = if (isFocused) 1.03f else 1.0f, label = "dpad_focus")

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
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        content = content
    )
}
