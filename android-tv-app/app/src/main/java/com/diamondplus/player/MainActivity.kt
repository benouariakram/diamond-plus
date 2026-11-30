package com.diamondplus.player

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.diamondplus.player.data.local.CategoryEntity
import com.diamondplus.player.data.local.ChannelEntity
import com.diamondplus.player.ui.livetv.LiveTvThreeColumnScreen
import com.diamondplus.player.ui.player.Media3FullscreenPlayer
import com.diamondplus.player.ui.splash.AppStartupState
import com.diamondplus.player.ui.splash.DiamondMainViewModel
import dagger.hilt.android.AndroidEntryPoint
import okhttp3.OkHttpClient
import javax.inject.Inject

private enum class ActiveTvTab {
    HOME, LIVE_TV, FULLSCREEN, MOVIES, SERIES, SETTINGS
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var okHttpClient: OkHttpClient

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Color(0xFF08090D),
                    surface = Color(0xFF12151E),
                    primary = Color(0xFF2563EB),
                    secondary = Color(0xFF38BDF8)
                )
            ) {
                DiamondRootHost(okHttpClient = okHttpClient)
            }
        }
    }
}

@Composable
private fun DiamondRootHost(
    okHttpClient: OkHttpClient,
    viewModel: DiamondMainViewModel = hiltViewModel()
) {
    val state by viewModel.startupState.collectAsState()
    var activeTab by remember { mutableStateOf(ActiveTvTab.HOME) }
    var useSoftwareDecoder by remember { mutableStateOf(false) }
    var streamFormat by remember { mutableStateOf("m3u8") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("ALL") }

    val demoCategories = remember {
        listOf(
            CategoryEntity("ALL", "Toutes les catégories", "live"),
            CategoryEntity("SPORTS", "Sports 4K", "live"),
            CategoryEntity("CINEMA", "Cinéma", "live"),
            CategoryEntity("DOCS", "Documentaires", "live")
        )
    }

    val demoChannels = remember {
        listOf(
            ChannelEntity(
                id = "demo_1",
                name = "Diamond+ Test 4K (HLS)",
                categoryId = "SPORTS",
                logoUrl = "",
                streamUrl = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
                epgChannelId = "epg_1",
                currentProgramTitle = "Flux de démonstration technique HLS",
                nextProgramTitle = "Ajoutez votre playlist M3U / Xtream sur le portail web"
            ),
            ChannelEntity(
                id = "demo_2",
                name = "Cinéma Aperçu HD",
                categoryId = "CINEMA",
                logoUrl = "",
                streamUrl = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
                epgChannelId = "epg_2",
                currentProgramTitle = "Test lecteur AndroidX Media3 ExoPlayer",
                nextProgramTitle = "Support 4K HDR / Multi-Audio / Sous-titres"
            )
        )
    }

    var activeChannel by remember { mutableStateOf(demoChannels.first()) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF08090D))
    ) {
        when (val current = state) {
            is AppStartupState.Loading -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Diamond+", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                    CircularProgressIndicator(color = Color(0xFF38BDF8))
                    Text("Vérification de la licence...", color = Color(0xFF94A3B8), fontSize = 14.sp)
                }
            }

            is AppStartupState.Expired -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF12151E))
                        .border(1.dp, Color(0xFF1F2433), RoundedCornerShape(16.dp))
                        .padding(32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Licence expirée", color = Color(0xFFF59E0B), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Adresse MAC : ${current.credentials.macAddress}", color = Color.White, fontSize = 16.sp)
                    Text("Device Key : ${current.credentials.deviceKey}", color = Color(0xFF38BDF8), fontSize = 16.sp)
                    Text("Activez votre appareil sur : ${current.activationUrl}", color = Color(0xFF94A3B8), fontSize = 13.sp)
                }
            }

            is AppStartupState.Ready -> {
                when (activeTab) {
                    ActiveTvTab.HOME -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(28.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Diamond+", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "MAC ${current.credentials.macAddress}  ·  Key ${current.credentials.deviceKey}",
                                    color = Color(0xFF38BDF8),
                                    fontSize = 13.sp
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                listOf(
                                    "Live TV" to ActiveTvTab.LIVE_TV,
                                    "Films (VOD)" to ActiveTvTab.MOVIES,
                                    "Séries" to ActiveTvTab.SERIES,
                                    "Paramètres" to ActiveTvTab.SETTINGS
                                ).forEach { (title, target) ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(175.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(Color(0xFF12151E))
                                            .border(1.dp, Color(0xFF1F2433), RoundedCornerShape(16.dp))
                                            .focusable()
                                            .clickable { activeTab = target }
                                            .padding(20.dp),
                                        contentAlignment = Alignment.BottomStart
                                    ) {
                                        Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }

                            Text(
                                text = "Diamond+ est uniquement un lecteur multimédia et ne fournit aucun contenu.",
                                color = Color(0xFF64748B),
                                fontSize = 12.sp
                            )
                        }
                    }

                    ActiveTvTab.LIVE_TV -> {
                        val filtered = demoChannels.filter { ch ->
                            (selectedCategory == "ALL" || ch.categoryId == selectedCategory) &&
                                (searchQuery.isBlank() || ch.name.contains(searchQuery, ignoreCase = true))
                        }
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { activeTab = ActiveTvTab.HOME },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF12151E))
                                ) { Text("← Accueil", color = Color.White) }
                                Text("Live TV · 3 Colonnes", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            LiveTvThreeColumnScreen(
                                categories = demoCategories,
                                channels = filtered,
                                selectedCategoryId = selectedCategory,
                                previewChannel = activeChannel,
                                searchQuery = searchQuery,
                                onSearchChange = { searchQuery = it },
                                onSelectCategory = { selectedCategory = it },
                                onFocusChannel = { activeChannel = it },
                                onOpenFullscreen = {
                                    activeChannel = it
                                    activeTab = ActiveTvTab.FULLSCREEN
                                },
                                miniPlayerContent = { ch ->
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(ch.name, color = Color.White, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.height(6.dp))
                                        Text("Cliquer / OK pour plein écran Media3", color = Color(0xFF38BDF8), fontSize = 12.sp)
                                    }
                                }
                            )
                        }
                    }

                    ActiveTvTab.FULLSCREEN -> {
                        Media3FullscreenPlayer(
                            title = activeChannel.name,
                            epgSubtitle = activeChannel.currentProgramTitle,
                            streamUrl = activeChannel.streamUrl,
                            useSoftwareDecoder = useSoftwareDecoder,
                            okHttpClient = okHttpClient,
                            onChannelUp = {
                                val idx = demoChannels.indexOfFirst { it.id == activeChannel.id }
                                activeChannel = demoChannels[(idx + 1) % demoChannels.size]
                            },
                            onChannelDown = {
                                val idx = demoChannels.indexOfFirst { it.id == activeChannel.id }
                                activeChannel = demoChannels[(idx - 1 + demoChannels.size) % demoChannels.size]
                            },
                            onExit = { activeTab = ActiveTvTab.LIVE_TV }
                        )
                    }

                    ActiveTvTab.MOVIES, ActiveTvTab.SERIES -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(28.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Button(
                                onClick = { activeTab = ActiveTvTab.HOME },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF12151E))
                            ) { Text("← Retour Accueil", color = Color.White) }
                            Text(
                                text = if (activeTab == ActiveTvTab.MOVIES) "Catalogue Films (VOD)" else "Catalogue Séries",
                                color = Color.White,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Connectez votre adresse MAC (${current.credentials.macAddress}) et Device Key (${current.credentials.deviceKey}) sur le portail web Diamond+ pour synchroniser vos playlists M3U ou Xtream Codes.",
                                color = Color(0xFF94A3B8),
                                fontSize = 14.sp
                            )
                        }
                    }

                    ActiveTvTab.SETTINGS -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(28.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Button(
                                onClick = { activeTab = ActiveTvTab.HOME },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF12151E))
                            ) { Text("← Retour Accueil", color = Color.White) }

                            Text("Paramètres Diamond+", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Text("Adresse MAC : ${current.credentials.macAddress}", color = Color.White, fontSize = 15.sp)
                            Text("Device Key : ${current.credentials.deviceKey}", color = Color(0xFF38BDF8), fontSize = 15.sp)
                            Text("Licence : ${current.licenseStatus.name} (${current.expiresAt})", color = Color(0xFF94A3B8), fontSize = 14.sp)
                            Text("Code PIN parental : ${current.parentalPin}", color = Color(0xFF94A3B8), fontSize = 14.sp)

                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(
                                    onClick = { useSoftwareDecoder = !useSoftwareDecoder },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                                ) {
                                    Text(if (useSoftwareDecoder) "Décodeur : Software" else "Décodeur : Hardware 4K")
                                }
                                Button(
                                    onClick = { streamFormat = if (streamFormat == "m3u8") "ts" else "m3u8" },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF12151E))
                                ) {
                                    Text("Format : ${streamFormat.uppercase()}")
                                }
                                Button(
                                    onClick = { viewModel.syncDeviceWithBackend() },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF12151E))
                                ) {
                                    Text("Reload Portal")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
