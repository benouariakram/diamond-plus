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
import com.diamondplus.player.ui.splash.AppStartupState
import com.diamondplus.player.ui.splash.DiamondMainViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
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
                DiamondRootHost()
            }
        }
    }
}

@Composable
private fun DiamondRootHost(viewModel: DiamondMainViewModel = hiltViewModel()) {
    val state by viewModel.startupState.collectAsState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF08090D))
            .padding(28.dp)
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
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Diamond+", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = "MAC ${current.credentials.macAddress}  ·  Key ${current.credentials.deviceKey}  ·  ${current.licenseStatus.name}",
                            color = Color(0xFF94A3B8),
                            fontSize = 13.sp
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        listOf("Live TV", "Films (VOD)", "Séries", "Paramètres").forEach { title ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(180.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFF12151E))
                                    .border(1.dp, Color(0xFF1F2433), RoundedCornerShape(16.dp))
                                    .focusable()
                                    .clickable { }
                                    .padding(20.dp),
                                contentAlignment = Alignment.BottomStart
                            ) {
                                Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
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
        }
    }
}
