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

private val ObsidianBg = Color(0xFF08090D)
private val CardSurface = Color(0xFF12151E)
private val SubtleBorder = Color(0xFF1F2433)
private val SapphireAccent = Color(0xFF2563EB)
private val DiamondCyanFocus = Color(0xFF38BDF8)

@Composable
fun LiveTvThreeColumnScreen(
    categories: List<CategoryEntity>,
    channels: List<ChannelEntity>,
    selectedCategoryId: String,
    previewChannel: ChannelEntity?,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onFocusChannel: (ChannelEntity) -> Unit,
    onOpenFullscreen: (ChannelEntity) -> Unit,
    miniPlayerContent: @Composable (ChannelEntity) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(20.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(0.24f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(14.dp))
                .background(CardSurface)
                .border(1.dp, SubtleBorder, RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Text("Catégories", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                singleLine = true,
                placeholder = { Text("Filtrer...", color = Color(0xFF94A3B8), fontSize = 13.sp) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                items(categories, key = { it.id }) { category ->
                    DiamondTvFocusableRow(
                        isSelected = category.id == selectedCategoryId,
                        onClick = { onSelectCategory(category.id) }
                    ) {
                        Text(category.name, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(0.34f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(14.dp))
                .background(CardSurface)
                .border(1.dp, SubtleBorder, RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Text("Chaînes (${channels.size})", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                items(channels, key = { it.id }) { channel ->
                    val isCurrent = previewChannel?.id == channel.id
                    DiamondTvFocusableRow(
                        isSelected = isCurrent,
                        onFocused = { onFocusChannel(channel) },
                        onClick = { if (isCurrent) onOpenFullscreen(channel) else onFocusChannel(channel) }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            AsyncImage(
                                model = channel.logoUrl,
                                contentDescription = channel.name,
                                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(ObsidianBg)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(channel.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(channel.currentProgramTitle.ifBlank { "Guide EPG indisponible" }, color = Color(0xFF94A3B8), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        Column(modifier = Modifier.weight(0.42f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black)
                    .border(1.dp, SubtleBorder, RoundedCornerShape(14.dp))
                    .clickable(enabled = previewChannel != null) { previewChannel?.let(onOpenFullscreen) },
                contentAlignment = Alignment.Center
            ) {
                if (previewChannel != null) miniPlayerContent(previewChannel)
                else Text("Sélectionnez une chaîne", color = Color(0xFF94A3B8))
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(CardSurface)
                    .border(1.dp, SubtleBorder, RoundedCornerShape(14.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(previewChannel?.name ?: "Guide EPG", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("En cours : ${previewChannel?.currentProgramTitle ?: "—"}", color = DiamondCyanFocus, fontSize = 14.sp)
                Text("À suivre : ${previewChannel?.nextProgramTitle ?: "—"}", color = Color(0xFF94A3B8), fontSize = 13.sp)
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
    val scale by animateFloatAsState(targetValue = if (isFocused) 1.05f else 1.0f, label = "dpad_focus")

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(RoundedCornerShape(10.dp))
            .background(when { isFocused -> SapphireAccent.copy(alpha = 0.24f); isSelected -> Color(0xFF1A2236); else -> Color.Transparent })
            .border(BorderStroke(if (isFocused) 2.dp else 1.dp, if (isFocused) DiamondCyanFocus else Color.Transparent), RoundedCornerShape(10.dp))
            .onFocusChanged { state -> isFocused = state.isFocused; if (state.isFocused) onFocused() }
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                val code = keyEvent.nativeKeyEvent.keyCode
                if (keyEvent.type == KeyEventType.KeyUp &&
                    (code == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                        code == android.view.KeyEvent.KEYCODE_ENTER ||
                        code == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER)
                ) {
                    onClick(); true
                } else false
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        content = content
    )
}
