package com.diamondplus.player.ui.screens

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.diamondplus.player.BuildConfig
import com.diamondplus.player.R
import com.diamondplus.player.core.identity.DeviceCredentials
import com.diamondplus.player.data.local.CategoryEntity
import com.diamondplus.player.data.local.SavedPlaylistConfig
import com.diamondplus.player.data.local.VodEntity
import com.diamondplus.player.data.local.WatchProgressEntity
import com.diamondplus.player.data.remote.DiamondCloudSyncService
import com.diamondplus.player.data.remote.SportsMatchItem
import com.diamondplus.player.ui.components.DiamondTopNavBar
import com.diamondplus.player.ui.components.DiamondTopNavTab
import com.diamondplus.player.ui.theme.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ============================================================================
// SCREEN 1: PREPARING YOUR SPACE SPLASH LOADER (Refined High-Legibility UI)
// ============================================================================
@Composable
fun SettingUpSplitScreen(
    credentials: DeviceCredentials,
    planLabel: String,
    activePlaylistName: String?,
    progressPercent: Int,
    currentStepIndex: Int
) {
    val isCompact = rememberDeviceLayoutClass() == DeviceLayoutClass.COMPACT_PORTRAIT
    val steps = listOf(
        tr("Secure connection", "Connexion sécurisée"),
        tr("Home", "Accueil"),
        tr("Live TV", "Live TV"),
        tr("Movies & Series", "Films & Séries")
    )
    // Map existing 0..4 pipeline index onto our crisp 4-row checklist
    val mappedStep = when {
        currentStepIndex <= 0 -> 0
        currentStepIndex == 1 -> 1
        currentStepIndex == 2 -> 2
        else -> 3
    }

    val brandPane: @Composable (Modifier) -> Unit = { modifier ->
        Column(
            modifier = modifier.padding(horizontal = if (isCompact) 20.dp else 44.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_diamond_brand_full),
                contentDescription = "DIAMONDPlus",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(if (isCompact) 132.dp else 164.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .border(
                        width = 1.dp,
                        color = DiamondProColors.GoldPrimary.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(24.dp)
                    )
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = tr("Your cinema, ready in an instant.", "Votre cinéma, prêt en un instant."),
                color = DiamondProColors.TextSecondary,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(26.dp))
            Text(
                text = tr("Preparing your space", "Préparation de votre espace"),
                color = Color.White,
                fontSize = if (isCompact) 24.sp else 30.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
            if (!activePlaylistName.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = activePlaylistName,
                    color = DiamondProColors.GoldPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    val statusCardPane: @Composable (Modifier) -> Unit = { modifier ->
        Column(
            modifier = modifier.padding(horizontal = if (isCompact) 20.dp else 44.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(DiamondProColors.SurfaceCard.copy(alpha = 0.96f))
                    .border(1.dp, DiamondProColors.BorderLight.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 24.dp, vertical = 18.dp)
            ) {
                steps.forEachIndexed { index, stepTitle ->
                    val isDone = index < mappedStep || progressPercent >= 100
                    val isCurrent = index == mappedStep && progressPercent < 100
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            when {
                                isDone -> Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = DiamondProColors.SuccessGreen,
                                    modifier = Modifier.size(22.dp)
                                )
                                isCurrent -> CircularProgressIndicator(
                                    color = DiamondProColors.GoldPrimary,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                                else -> Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .border(1.5.dp, DiamondProColors.TextMuted, CircleShape)
                                )
                            }
                            Text(
                                text = stepTitle,
                                color = if (isDone || isCurrent) Color.White else DiamondProColors.TextSecondary,
                                fontSize = 16.sp,
                                fontWeight = if (isDone || isCurrent) FontWeight.Bold else FontWeight.Medium
                            )
                        }

                        Text(
                            text = when {
                                isDone -> tr("Ready", "Prêt")
                                isCurrent -> tr("Loading...", "Chargement...")
                                else -> tr("Queued", "En attente")
                            },
                            color = when {
                                isDone -> DiamondProColors.TextSecondary
                                isCurrent -> DiamondProColors.GoldPrimary
                                else -> DiamondProColors.TextMuted
                            },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (index < steps.lastIndex) {
                        HorizontalDivider(color = DiamondProColors.BorderSubtle.copy(alpha = 0.65f))
                    }
                }

                Spacer(Modifier.height(14.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(DiamondProColors.BgMidnight)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth((progressPercent / 100f).coerceIn(0.08f, 1f))
                            .clip(RoundedCornerShape(99.dp))
                            .background(DiamondProColors.GoldPrimary)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = tr(
                    "The rest of the catalog will keep loading in the background.",
                    "Le reste du catalogue continuera à se charger en arrière-plan."
                ),
                color = DiamondProColors.TextMuted,
                fontSize = 13.5.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 420.dp)
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DiamondProColors.BgMidnight)
    ) {
        // Subtle ambient accent glow in top-right corner
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            DiamondProColors.GoldPrimary.copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        radius = 950f
                    )
                )
        )

        Column(modifier = Modifier.fillMaxSize()) {
            if (isCompact) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    brandPane(Modifier.fillMaxWidth())
                    statusCardPane(Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    brandPane(Modifier.weight(0.50f).fillMaxHeight())
                    statusCardPane(Modifier.weight(0.50f).fillMaxHeight())
                }
            }

            // Bottom subtle status bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isCompact) 16.dp else 28.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FavoriteBorder,
                        contentDescription = null,
                        tint = DiamondProColors.TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = tr("Your favorites and settings are kept.", "Vos favoris et paramètres sont conservés."),
                        color = DiamondProColors.TextMuted,
                        fontSize = 13.sp
                    )
                }
                Text(
                    text = "${credentials.macAddress} · $planLabel",
                    color = DiamondProColors.TextMuted,
                    fontSize = 12.5.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
fun DeviceAccessCard(
    credentials: DeviceCredentials,
    planLabel: String,
    activePlaylistName: String? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(DiamondProColors.SurfaceCard)
            .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(16.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = tr("DEVICE ACCESS", "ACCÈS APPAREIL"),
                color = DiamondProColors.GoldPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(99.dp))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(tr("VERIFIED", "VÉRIFIÉ"), color = DiamondProColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(tr("MAC Address", "Adresse MAC"), color = DiamondProColors.TextSecondary, fontSize = 12.sp)
            Text(credentials.macAddress, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(tr("Access Key", "Clé d'accès"), color = DiamondProColors.TextSecondary, fontSize = 12.sp)
            Text(credentials.deviceKey, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(tr("Plan", "Offre"), color = DiamondProColors.TextSecondary, fontSize = 12.sp)
            Text(planLabel, color = DiamondProColors.GoldPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }

        if (activePlaylistName != null) {
            HorizontalDivider(color = DiamondProColors.BorderSubtle)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tr("ACTIVE PLAYLIST", "PLAYLIST ACTIVE"), color = DiamondProColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text(activePlaylistName, color = DiamondProColors.TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// ============================================================================
// SCREEN 2: HOME BROWSE HUB (Top Nav + Featured Hero Carousel + Poster Shelves)
// ============================================================================
@Composable
fun HomeBrowseScreen(
    credentials: DeviceCredentials,
    activePlaylist: SavedPlaylistConfig?,
    remainingDaysStatusLabel: String,
    isLifetime: Boolean,
    downloadsCount: Int,
    recordingsCount: Int = 0,
    continueWatching: List<WatchProgressEntity>,
    latestMovies: List<VodEntity> = emptyList(),
    latestSeries: List<VodEntity> = emptyList(),
    featuredSportsMatches: List<SportsMatchItem> = emptyList(),
    movieCategories: List<CategoryEntity> = emptyList(),
    seriesCategories: List<CategoryEntity> = emptyList(),
    loadStatusMessage: String?,
    onOpenDeviceUpgrade: () -> Unit,
    onReload: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAccountInfo: () -> Unit = {},
    onOpenPlaylists: () -> Unit,
    onOpenMultiScreen: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenRecordings: () -> Unit = {},
    onOpenLiveTv: () -> Unit,
    onOpenSports: () -> Unit = {},
    onOpenSportsMatch: (SportsMatchItem) -> Unit = {},
    onOpenMovies: () -> Unit,
    onOpenSeries: () -> Unit,
    onOpenSearch: () -> Unit = {},
    onOpenVodDetail: (VodEntity) -> Unit = {},
    onPlayFeaturedVod: (VodEntity) -> Unit = {},
    onResumeWatch: (WatchProgressEntity) -> Unit
) {
    val context = LocalContext.current
    val layoutClass = rememberDeviceLayoutClass()
    val isCompact = layoutClass == DeviceLayoutClass.COMPACT_PORTRAIT
    var showExitDialog by remember { mutableStateOf(false) }

    BackHandler {
        showExitDialog = true
    }

    val categoryNameById = remember(movieCategories, seriesCategories) {
        buildMap {
            movieCategories.forEach { put(it.id, it.name) }
            seriesCategories.forEach { put(it.id, it.name) }
        }
    }

    // Featured hero carousel strictly showcases English (EN) Movies only
    val featuredSlides = remember(latestMovies) {
        val moviesOnly = latestMovies.filter { !it.mediaType.equals("series", ignoreCase = true) }
        val moviesWithArt = moviesOnly.filter { it.backdropUrl.isNotBlank() || it.posterUrl.isNotBlank() }
        (moviesWithArt.ifEmpty { moviesOnly }).take(6)
    }

    var heroIndex by remember(featuredSlides.size) { mutableIntStateOf(0) }
    LaunchedEffect(featuredSlides.size) {
        if (featuredSlides.size > 1) {
            while (true) {
                delay(7_500L)
                heroIndex = (heroIndex + 1) % featuredSlides.size
            }
        }
    }

    val currentHero = featuredSlides.getOrNull(heroIndex)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DiamondProColors.BgMidnight)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 36.dp)
        ) {
            // ── FEATURED CINEMA HERO BANNER ─────────────────────────────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isCompact) 370.dp else 430.dp)
                    .background(DiamondProColors.BgDeepSlate)
            ) {
                if (currentHero != null) {
                    AsyncImage(
                        model = currentHero.backdropUrl.ifBlank { currentHero.posterUrl },
                        contentDescription = currentHero.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.card_movies),
                        contentDescription = "DIAMONDPlus",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Cinematic left + bottom scrim gradients for sharp high-contrast typography
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colorStops = arrayOf(
                                    0.0f to DiamondProColors.BgMidnight.copy(alpha = 0.96f),
                                    0.45f to DiamondProColors.BgMidnight.copy(alpha = 0.78f),
                                    0.80f to DiamondProColors.BgMidnight.copy(alpha = 0.30f),
                                    1.0f to DiamondProColors.BgMidnight.copy(alpha = 0.15f)
                                )
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to DiamondProColors.BgMidnight.copy(alpha = 0.65f),
                                    0.35f to Color.Transparent,
                                    0.72f to DiamondProColors.BgMidnight.copy(alpha = 0.62f),
                                    1.0f to DiamondProColors.BgMidnight
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(if (isCompact) 0.95f else 0.64f)
                        .padding(
                            start = if (isCompact) 18.dp else 32.dp,
                            end = if (isCompact) 18.dp else 24.dp,
                            bottom = 26.dp,
                            top = 74.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = tr("FEATURED", "À LA UNE"),
                        color = DiamondProColors.GoldPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.6.sp
                    )

                    if (currentHero != null) {
                        val heroIsSeries = currentHero.mediaType.equals("series", ignoreCase = true)
                        val heroCategoryName = categoryNameById[currentHero.categoryId].orEmpty()

                        Text(
                            text = currentHero.title,
                            color = Color.White,
                            fontSize = if (isCompact) 26.sp else 34.sp,
                            fontWeight = FontWeight.ExtraBold,
                            lineHeight = if (isCompact) 31.sp else 39.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val parts = buildList {
                                if (currentHero.releaseYear.isNotBlank()) add(currentHero.releaseYear)
                                if (currentHero.rating.isNotBlank() && currentHero.rating != "0") add("★ ${currentHero.rating}")
                                add(if (heroIsSeries) tr("Series", "Série") else tr("Movie", "Film"))
                                if (currentHero.genre.isNotBlank()) add(currentHero.genre.take(28))
                            }
                            Text(
                                text = parts.joinToString("  •  "),
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (heroCategoryName.isNotBlank()) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(DiamondProColors.SurfaceCard.copy(alpha = 0.72f))
                                    .border(1.dp, DiamondProColors.BorderLight.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    tint = DiamondProColors.GoldPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "${tr("Category", "Catégorie")}: $heroCategoryName",
                                    color = Color.White.copy(alpha = 0.9f),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (currentHero.synopsis.isNotBlank()) {
                            Text(
                                text = currentHero.synopsis,
                                color = Color.White.copy(alpha = 0.80f),
                                fontSize = 14.5.sp,
                                lineHeight = 20.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(Modifier.height(4.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(DiamondProColors.GoldPrimary)
                                    .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) {
                                        onPlayFeaturedVod(currentHero)
                                    }
                                    .padding(horizontal = 22.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color(0xFF0A0D14),
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = tr("Play", "Lire"),
                                    color = Color(0xFF0A0D14),
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(DiamondProColors.SurfaceCard.copy(alpha = 0.88f))
                                    .border(1.dp, DiamondProColors.BorderLight.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                                    .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) {
                                        onOpenVodDetail(currentHero)
                                    }
                                    .padding(horizontal = 20.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = tr("Details", "Détails"),
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (featuredSlides.size > 1) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(start = 6.dp)
                                ) {
                                    featuredSlides.forEachIndexed { idx, _ ->
                                        val active = idx == heroIndex
                                        Box(
                                            modifier = Modifier
                                                .width(if (active) 22.dp else 8.dp)
                                                .height(8.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (active) DiamondProColors.GoldPrimary
                                                    else Color.White.copy(alpha = 0.35f)
                                                )
                                                .clickable { heroIndex = idx }
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = activePlaylist?.name?.ifBlank { "DIAMONDPlus" } ?: "DIAMONDPlus",
                            color = Color.White,
                            fontSize = if (isCompact) 26.sp else 34.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = loadStatusMessage?.takeIf { it.isNotBlank() }
                                ?: tr("Live TV, Movies, Series & Live Sports in 4K HDR.", "Live TV, Films, Séries et Sports en direct en 4K HDR."),
                            color = Color.White.copy(alpha = 0.82f),
                            fontSize = 15.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(DiamondProColors.GoldPrimary)
                                    .tvFocusableClickable(shape = RoundedCornerShape(10.dp), onClick = onOpenLiveTv)
                                    .padding(horizontal = 22.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.LiveTv, contentDescription = null, tint = Color(0xFF0A0D14), modifier = Modifier.size(20.dp))
                                Text(tr("Watch Live TV", "Regarder Live TV"), color = Color(0xFF0A0D14), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            Row(
                                modifier = Modifier
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(DiamondProColors.SurfaceCard.copy(alpha = 0.88f))
                                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(10.dp))
                                    .tvFocusableClickable(shape = RoundedCornerShape(10.dp), onClick = onOpenPlaylists)
                                    .padding(horizontal = 20.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(tr("My playlists", "Mes playlists"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (!loadStatusMessage.isNullOrBlank()) {
                val isErr = loadStatusMessage.startsWith("Error", ignoreCase = true) ||
                    loadStatusMessage.startsWith("Erreur", ignoreCase = true)
                Text(
                    text = loadStatusMessage,
                    color = if (isErr) Color(0xFFFCA5A5) else DiamondProColors.GoldPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = if (isCompact) 18.dp else 32.dp, vertical = 6.dp)
                )
            }

            // ── CONTINUE WATCHING SHELF ─────────────────────────────────────
            if (continueWatching.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                HomeShelfHeader(
                    title = tr("Continue watching", "Reprendre la lecture"),
                    isCompact = isCompact
                )
                Spacer(Modifier.height(12.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = if (isCompact) 18.dp else 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(continueWatching, key = { it.contentId }) { item ->
                        val fraction = if (item.durationMs > 0L) {
                            (item.positionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0.05f, 1f)
                        } else 0.12f
                        Row(
                            modifier = Modifier
                                .width(if (isCompact) 260.dp else 300.dp)
                                .height(104.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(DiamondProColors.SurfaceCard)
                                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                                .tvFocusableClickable(shape = RoundedCornerShape(14.dp)) { onResumeWatch(item) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(62.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(DiamondProColors.BgMidnight),
                                contentAlignment = Alignment.Center
                            ) {
                                if (item.posterUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = item.posterUrl,
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(28.dp))
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = item.title,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val resumeMin = item.positionMs / 60000L
                                Text(
                                    text = item.subtitle.ifBlank { tr("Resume at $resumeMin min", "Reprendre à $resumeMin min") },
                                    color = DiamondProColors.TextSecondary,
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(DiamondProColors.BgMidnight)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(fraction)
                                            .background(DiamondProColors.GoldPrimary)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ── LIVE SPORTS SHELF: PREMIER LEAGUE & LA LIGA ─────────────────
            if (featuredSportsMatches.isNotEmpty()) {
                Spacer(Modifier.height(24.dp))
                HomeShelfHeader(
                    title = tr("Sports · Premier League & La Liga", "Sports · Premier League & La Liga"),
                    seeAllLabel = tr("See all", "Voir tout"),
                    onSeeAll = onOpenSports,
                    isCompact = isCompact
                )
                Spacer(Modifier.height(12.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = if (isCompact) 18.dp else 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(featuredSportsMatches, key = { "hsport_${it.id}" }) { match ->
                        HomeSportsMatchCard(
                            match = match,
                            cardWidth = if (isCompact) 256.dp else 284.dp,
                            onClick = { onOpenSportsMatch(match) }
                        )
                    }
                }
            }

            // ── LATEST MOVIES SHELF ─────────────────────────────────────────
            if (latestMovies.isNotEmpty()) {
                Spacer(Modifier.height(26.dp))
                HomeShelfHeader(
                    title = tr("Latest movies", "Derniers films"),
                    seeAllLabel = tr("See all", "Voir tout"),
                    onSeeAll = onOpenMovies,
                    isCompact = isCompact
                )
                Spacer(Modifier.height(14.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = if (isCompact) 18.dp else 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(latestMovies, key = { "hm_${it.id}" }) { movie ->
                        HomePosterCard(
                            vod = movie,
                            categoryLabel = categoryNameById[movie.categoryId].orEmpty(),
                            cardWidth = if (isCompact) 138.dp else 178.dp,
                            onClick = { onOpenVodDetail(movie) }
                        )
                    }
                }
            }

            // ── LATEST SERIES SHELF ─────────────────────────────────────────
            if (latestSeries.isNotEmpty()) {
                Spacer(Modifier.height(28.dp))
                HomeShelfHeader(
                    title = tr("Latest series", "Dernières séries"),
                    seeAllLabel = tr("See all", "Voir tout"),
                    onSeeAll = onOpenSeries,
                    isCompact = isCompact
                )
                Spacer(Modifier.height(14.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = if (isCompact) 18.dp else 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(latestSeries, key = { "hs_${it.id}" }) { series ->
                        HomePosterCard(
                            vod = series,
                            categoryLabel = categoryNameById[series.categoryId].orEmpty(),
                            cardWidth = if (isCompact) 138.dp else 178.dp,
                            onClick = { onOpenVodDetail(series) }
                        )
                    }
                }
            }

            // ── QUICK EXPLORE ROW ───────────────────────────────────────────
            Spacer(Modifier.height(28.dp))
            HomeShelfHeader(
                title = tr("Explore", "Explorer"),
                isCompact = isCompact
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isCompact) 18.dp else 32.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                BrowseHeroArtworkCard(
                    title = tr("Live TV", "Live TV"),
                    subtitle = tr("Live Channels", "Chaînes en direct"),
                    drawableResId = R.drawable.card_live_tv,
                    onClick = onOpenLiveTv,
                    modifier = Modifier
                        .weight(1f)
                        .height(if (isCompact) 130.dp else 168.dp)
                )
                BrowseHeroArtworkCard(
                    title = tr("Movies", "Films"),
                    subtitle = tr("Cinema & VOD", "Cinéma & VOD"),
                    drawableResId = R.drawable.card_movies,
                    onClick = onOpenMovies,
                    modifier = Modifier
                        .weight(1f)
                        .height(if (isCompact) 130.dp else 168.dp)
                )
                BrowseHeroArtworkCard(
                    title = tr("Series", "Séries"),
                    subtitle = tr("Seasons & Episodes", "Saisons & Épisodes"),
                    drawableResId = R.drawable.card_series,
                    onClick = onOpenSeries,
                    modifier = Modifier
                        .weight(1f)
                        .height(if (isCompact) 130.dp else 168.dp)
                )
            }
        }

        // Unified Top Navigation Bar overlaying top of Hero
        DiamondTopNavBar(
            activeTab = DiamondTopNavTab.HOME,
            onSelectHome = {},
            onSelectLiveTv = onOpenLiveTv,
            onSelectMovies = onOpenMovies,
            onSelectSeries = onOpenSeries,
            onSelectSports = onOpenSports,
            onOpenSearch = onOpenSearch,
            onOpenPlaylists = onOpenPlaylists,
            onOpenSettings = onOpenSettings,
            onOpenAccountInfo = onOpenAccountInfo,
            onOpenMultiScreen = onOpenMultiScreen,
            onOpenRecordings = onOpenRecordings,
            onOpenDownloads = onOpenDownloads,
            onReload = onReload,
            onOpenUpgrade = onOpenDeviceUpgrade,
            statusLabel = remainingDaysStatusLabel,
            isLifetime = isLifetime,
            downloadsCount = downloadsCount,
            recordingsCount = recordingsCount,
            transparentOverlay = true,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    // Exit Application Modal Dialog
    if (showExitDialog) {
        Dialog(onDismissRequest = { showExitDialog = false }) {
            ImmersiveDialogBars()
            Column(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(DiamondProColors.SurfaceCard)
                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(18.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DiamondProColors.BgDeepSlate)
                        .padding(horizontal = 22.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(DiamondProColors.GoldTint)
                            .border(1.dp, DiamondProColors.GoldBorder.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = null,
                            tint = DiamondProColors.GoldPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = tr("Exit Application", "Quitter l'application"),
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                HorizontalDivider(color = DiamondProColors.BorderSubtle)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    Text(
                        text = tr("Are you sure you want to quit?", "Voulez-vous vraiment quitter ?"),
                        color = Color(0xFFE2E8F0),
                        fontSize = 15.5.sp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(DiamondProColors.BgMidnight)
                                .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(10.dp))
                                .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) { showExitDialog = false }
                                .padding(horizontal = 22.dp, vertical = 11.dp)
                        ) {
                            Text(tr("Cancel", "Annuler"), color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(12.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(DiamondProColors.Crimson)
                                .border(1.dp, Color(0xFFFCA5A5).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                .tvFocusableClickable(shape = RoundedCornerShape(10.dp), focusedBorderColor = DiamondProColors.NeonCyan) {
                                    showExitDialog = false
                                    (context as? Activity)?.finish()
                                }
                                .padding(horizontal = 22.dp, vertical = 11.dp)
                        ) {
                            Text(tr("Confirm", "Confirmer"), color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeShelfHeader(
    title: String,
    seeAllLabel: String? = null,
    onSeeAll: (() -> Unit)? = null,
    isCompact: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (isCompact) 18.dp else 32.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = if (isCompact) 19.sp else 23.sp,
            fontWeight = FontWeight.ExtraBold
        )
        if (!seeAllLabel.isNullOrBlank() && onSeeAll != null) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .tvFocusableClickable(shape = RoundedCornerShape(8.dp), onClick = onSeeAll)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = seeAllLabel,
                    color = DiamondProColors.GoldPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = DiamondProColors.GoldPrimary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun HomePosterCard(
    vod: VodEntity,
    categoryLabel: String,
    cardWidth: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(cardWidth)
            .clip(RoundedCornerShape(12.dp))
            .tvFocusableClickable(shape = RoundedCornerShape(12.dp), onClick = onClick)
            .padding(2.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.67f)
                .clip(RoundedCornerShape(12.dp))
                .background(DiamondProColors.SurfaceCard)
                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (vod.posterUrl.isNotBlank()) {
                AsyncImage(
                    model = vod.posterUrl,
                    contentDescription = vod.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Movie,
                    contentDescription = null,
                    tint = DiamondProColors.TextMuted,
                    modifier = Modifier.size(36.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = vod.title,
                color = Color.White,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val meta = buildList {
                if (vod.releaseYear.isNotBlank()) add(vod.releaseYear)
                if (vod.rating.isNotBlank() && vod.rating != "0") add("★ ${vod.rating}")
            }.joinToString(" • ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    color = DiamondProColors.TextSecondary,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (categoryLabel.isNotBlank()) {
                Text(
                    text = categoryLabel,
                    color = DiamondProColors.GoldPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun HomeSportsMatchCard(
    match: SportsMatchItem,
    cardWidth: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit
) {
    val isPremierLeague = match.leagueSlug.equals("eng.1", ignoreCase = true) ||
        match.leagueName.contains("Premier League", ignoreCase = true)
    val leagueLabel = if (isPremierLeague) "Premier League" else "La Liga"
    val timeLabel = remember(match.startTimeUtcMs, match.statusState, match.statusDetail) {
        when {
            match.isLive -> match.statusDetail.ifBlank { "LIVE" }
            match.isFinished -> match.statusDetail.ifBlank { "FT" }
            match.startTimeUtcMs > 0L -> {
                val fmt = SimpleDateFormat("EEE · HH:mm", Locale.getDefault())
                fmt.format(Date(match.startTimeUtcMs))
            }
            else -> match.statusDetail.ifBlank { "Upcoming" }
        }
    }
    val showScores = match.isLive || match.isFinished

    Column(
        modifier = Modifier
            .width(cardWidth)
            .clip(RoundedCornerShape(14.dp))
            .background(DiamondProColors.SurfaceCard)
            .border(
                width = if (match.isLive) 1.5.dp else 1.dp,
                color = if (match.isLive) Color(0xCCEF4444) else DiamondProColors.BorderSubtle,
                shape = RoundedCornerShape(14.dp)
            )
            .tvFocusableClickable(shape = RoundedCornerShape(14.dp), onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        // Top strip: League badge + LIVE / Kickoff time
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(DiamondProColors.GoldPrimary.copy(alpha = 0.14f))
                    .border(0.8.dp, DiamondProColors.GoldPrimary.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SportsSoccer,
                    contentDescription = null,
                    tint = DiamondProColors.GoldPrimary,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = leagueLabel,
                    color = DiamondProColors.GoldPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            }

            if (match.isLive) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x33EF4444))
                        .border(0.8.dp, Color(0xFFEF4444), RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444))
                    )
                    Text(
                        text = "LIVE · $timeLabel",
                        color = Color(0xFFFCA5A5),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
            } else {
                Text(
                    text = timeLabel,
                    color = if (match.isFinished) DiamondProColors.TextMuted else Color.White.copy(alpha = 0.85f),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }

        // Home team row
        HomeSportsTeamRow(
            teamName = match.homeTeam,
            logoUrl = match.homeLogoUrl,
            score = if (showScores) match.homeScore.ifBlank { "0" } else "",
            isLive = match.isLive
        )

        // Away team row
        HomeSportsTeamRow(
            teamName = match.awayTeam,
            logoUrl = match.awayLogoUrl,
            score = if (showScores) match.awayScore.ifBlank { "0" } else "",
            isLive = match.isLive
        )

        HorizontalDivider(color = DiamondProColors.BorderSubtle.copy(alpha = 0.55f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (match.isLive) {
                    tr("Watch live channels", "Regarder en direct")
                } else {
                    tr("Match channels & details", "Chaînes et détails")
                },
                color = DiamondProColors.GoldPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = DiamondProColors.GoldPrimary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun HomeSportsTeamRow(
    teamName: String,
    logoUrl: String,
    score: String,
    isLive: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(DiamondProColors.BgMidnight)
                .border(0.8.dp, DiamondProColors.BorderSubtle, CircleShape)
                .padding(3.dp),
            contentAlignment = Alignment.Center
        ) {
            if (logoUrl.isNotBlank()) {
                AsyncImage(
                    model = logoUrl,
                    contentDescription = teamName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = DiamondProColors.TextMuted,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Text(
            text = teamName,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (score.isNotBlank()) {
            Text(
                text = score,
                color = if (isLive) DiamondProColors.GoldPrimary else Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
private fun RailNavItem(
    icon: ImageVector,
    label: String,
    badgeCount: Int = 0,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .tvFocusableClickable(
                shape = RoundedCornerShape(12.dp),
                focusedScale = 1.03f,
                focusedBorderWidth = 2.5.dp,
                focusedBorderColor = DiamondProColors.NeonCyan,
                onClick = onClick
            )
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (focused) DiamondProColors.GoldPrimary else Color.White,
                modifier = Modifier.size(19.dp)
            )
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .offset(x = 8.dp, y = (-4).dp)
                        .clip(CircleShape)
                        .background(DiamondProColors.GoldPrimary)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else "$badgeCount",
                        color = Color(0xFF14110B),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
        Text(
            text = label,
            color = if (focused) DiamondProColors.GoldPrimary else DiamondProColors.TextSecondary,
            fontSize = 10.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun BrowseHeroArtworkCard(
    title: String,
    subtitle: String,
    drawableResId: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val cardShape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .clip(cardShape)
            .background(DiamondProColors.SurfaceCard)
            .border(
                width = 1.dp,
                color = DiamondProColors.BorderSubtle,
                shape = cardShape
            )
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .tvFocusableClickable(
                shape = cardShape,
                focusedBorderWidth = 3.5.dp,
                focusedBorderColor = DiamondProColors.NeonCyan,
                onClick = onClick
            )
    ) {
        Image(
            painter = painterResource(id = drawableResId),
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Cinematic dark vignette gradient for crisp bottom text
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Black.copy(alpha = 0.12f),
                            0.55f to Color.Black.copy(alpha = 0.25f),
                            0.85f to Color(0xD9070B14),
                            1.0f to Color(0xF5070B14)
                        )
                    )
                )
        )

        // Top-right diagonal arrow circle badge
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(14.dp)
                .size(32.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.52f))
                .border(
                    width = if (isFocused) 1.5.dp else 1.dp,
                    color = if (isFocused) DiamondProColors.NeonCyan else Color.White.copy(alpha = 0.22f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.NorthEast,
                contentDescription = null,
                tint = if (isFocused) DiamondProColors.NeonCyan else Color.White,
                modifier = Modifier.size(16.dp)
            )
        }

        // Bottom Title & Subtitle
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = subtitle,
                color = DiamondProColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // Explicit top-layer Neon Cyan focus frame directly over artwork (never clipped)
        if (isFocused) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(3.5.dp, DiamondProColors.NeonCyan, cardShape)
            )
        }
    }
}

// ============================================================================
// SCREEN 3: MY PLAYLISTS / SCAN QR / THIS DEVICE (Refined Tablet & TV Layout)
// ============================================================================
private enum class PlaylistsSubView {
    MAIN_LIST,
    SCAN_QR,
    THIS_DEVICE
}

@Composable
fun PlaylistsQrSplitScreen(
    credentials: DeviceCredentials,
    planLabel: String,
    playlists: List<SavedPlaylistConfig>,
    autoLoadPlaylist: Boolean,
    onToggleAutoLoad: (Boolean) -> Unit,
    onAddPlaylist: (SavedPlaylistConfig) -> Unit,
    onEditPlaylist: (SavedPlaylistConfig) -> Unit = {},
    onSelectPlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onReloadPlaylists: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val isCompact = rememberDeviceLayoutClass() == DeviceLayoutClass.COMPACT_PORTRAIT
    val portalUrl = "${DiamondCloudSyncService.WEB_PORTAL_URL}?mac=${credentials.macAddress}&key=${credentials.deviceKey}"
    var showAddDialog by remember { mutableStateOf(false) }
    var editingPlaylist by remember { mutableStateOf<SavedPlaylistConfig?>(null) }
    var subView by remember { mutableStateOf(PlaylistsSubView.MAIN_LIST) }
    var showDeviceKey by remember { mutableStateOf(false) }

    BackHandler {
        if (subView != PlaylistsSubView.MAIN_LIST) {
            subView = PlaylistsSubView.MAIN_LIST
        } else {
            onClose()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DiamondProColors.BgMidnight)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DiamondProColors.BgDeepSlate)
                .padding(horizontal = if (isCompact) 16.dp else 28.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(DiamondProColors.SurfaceCard)
                        .border(1.dp, DiamondProColors.BorderLight.copy(alpha = 0.6f), CircleShape)
                        .tvFocusableClickable(shape = CircleShape) {
                            if (subView != PlaylistsSubView.MAIN_LIST) subView = PlaylistsSubView.MAIN_LIST else onClose()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowBack,
                        contentDescription = tr("Back", "Retour"),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column {
                    Text(
                        text = when (subView) {
                            PlaylistsSubView.MAIN_LIST -> tr("My playlists", "Mes playlists")
                            PlaylistsSubView.SCAN_QR -> tr("Scan and send from phone", "Scanner et envoyer depuis le téléphone")
                            PlaylistsSubView.THIS_DEVICE -> tr("This device", "Cet appareil")
                        },
                        color = Color.White,
                        fontSize = if (isCompact) 20.sp else 24.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    if (subView == PlaylistsSubView.MAIN_LIST) {
                        Text(
                            text = "${playlists.size} ${tr("on this device", "sur cet appareil")} · ${tr("Synced", "Synchronisé")}",
                            color = DiamondProColors.TextSecondary,
                            fontSize = 13.5.sp
                        )
                    }
                }
            }

            if (subView == PlaylistsSubView.MAIN_LIST) {
                Row(
                    modifier = Modifier
                        .height(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(DiamondProColors.SurfaceCard)
                        .border(1.dp, DiamondProColors.BorderLight.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                        .tvFocusableClickable(shape = RoundedCornerShape(10.dp), onClick = onReloadPlaylists)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(18.dp))
                    Text(tr("Sync", "Synchroniser"), color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        HorizontalDivider(color = DiamondProColors.BorderSubtle)

        when (subView) {
            PlaylistsSubView.MAIN_LIST -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = if (isCompact) 16.dp else 32.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(DiamondProColors.GoldPrimary)
                                .tvFocusableClickable(shape = RoundedCornerShape(12.dp)) { showAddDialog = true }
                                .padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = Color(0xFF0A0D14), modifier = Modifier.size(20.dp))
                            Text(tr("Add playlist", "Ajouter une playlist"), color = Color(0xFF0A0D14), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                        }

                        Row(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(DiamondProColors.SurfaceCard)
                                .border(1.dp, DiamondProColors.BorderLight.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                .tvFocusableClickable(shape = RoundedCornerShape(12.dp)) { subView = PlaylistsSubView.SCAN_QR }
                                .padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(20.dp))
                            Text(tr("Scan and send from phone", "Scanner depuis le téléphone"), color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                        }

                        Row(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(DiamondProColors.SurfaceCard)
                                .border(1.dp, DiamondProColors.BorderLight.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                .tvFocusableClickable(shape = RoundedCornerShape(12.dp)) { subView = PlaylistsSubView.THIS_DEVICE }
                                .padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Tv, contentDescription = null, tint = DiamondProColors.TextSecondary, modifier = Modifier.size(19.dp))
                            Text(tr("This device", "Cet appareil"), color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (playlists.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(DiamondProColors.SurfaceCard)
                                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(16.dp))
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
                        ) {
                            Icon(Icons.Rounded.PlaylistAdd, contentDescription = null, tint = DiamondProColors.GoldPrimary, modifier = Modifier.size(48.dp))
                            Text(
                                text = tr("No playlists added yet", "Aucune playlist ajoutée"),
                                color = Color.White,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = tr("Add an M3U or Xtream Codes playlist directly, or scan the QR code from your phone.", "Ajoutez une playlist M3U ou Xtream Codes directement, ou scannez le code QR depuis votre téléphone."),
                                color = DiamondProColors.TextSecondary,
                                fontSize = 14.5.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.widthIn(max = 460.dp)
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(playlists, key = { it.id }) { pl ->
                                val maskedTarget = if (pl.type.equals("xtream", true)) {
                                    "${pl.serverUrl.substringAfter("://").take(32)} · ${pl.username}"
                                } else {
                                    pl.m3uUrl.substringAfter("://").take(46)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(if (pl.isActive) DiamondProColors.GoldTint else DiamondProColors.SurfaceCard)
                                        .border(
                                            width = if (pl.isActive) 1.5.dp else 1.dp,
                                            color = if (pl.isActive) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle,
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                        .tvFocusableClickable(shape = RoundedCornerShape(16.dp)) { onSelectPlaylist(pl.id) }
                                        .padding(horizontal = 18.dp, vertical = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(if (pl.isActive) DiamondProColors.GoldPrimary else DiamondProColors.BgMidnight),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            tint = if (pl.isActive) Color(0xFF0A0D14) else Color.White,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = pl.name.ifBlank { tr("Playlist", "Playlist") },
                                                color = Color.White,
                                                fontSize = 17.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (pl.isActive) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(DiamondProColors.SuccessGreen.copy(alpha = 0.18f))
                                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = tr("ACTIVE", "ACTIVE"),
                                                        color = DiamondProColors.SuccessGreen,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.ExtraBold
                                                    )
                                                }
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(DiamondProColors.BgMidnight)
                                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = pl.type.uppercase(),
                                                    color = DiamondProColors.TextSecondary,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        Text(
                                            text = maskedTarget,
                                            color = DiamondProColors.TextSecondary,
                                            fontSize = 13.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(DiamondProColors.BgMidnight)
                                            .tvFocusableClickable(shape = CircleShape) { editingPlaylist = pl },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = tr("Edit", "Modifier"), tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(DiamondProColors.Crimson.copy(alpha = 0.18f))
                                            .tvFocusableClickable(shape = CircleShape) { onDeletePlaylist(pl.id) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("Delete", "Supprimer"), tint = Color(0xFFFCA5A5), modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(DiamondProColors.SurfaceCard)
                            .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(14.dp))
                            .tvFocusableClickable(shape = RoundedCornerShape(14.dp)) { onToggleAutoLoad(!autoLoadPlaylist) }
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("Auto-load active playlist on startup", "Charger automatiquement la playlist active au démarrage"),
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = tr("Open Home immediately with your last used playlist.", "Ouvre l'accueil immédiatement avec votre dernière playlist."),
                                color = DiamondProColors.TextSecondary,
                                fontSize = 13.sp
                            )
                        }
                        Switch(
                            checked = autoLoadPlaylist,
                            onCheckedChange = onToggleAutoLoad,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF0A0D14),
                                checkedTrackColor = DiamondProColors.GoldPrimary
                            )
                        )
                    }
                }
            }

            PlaylistsSubView.SCAN_QR -> {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = if (isCompact) 18.dp else 44.dp, vertical = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        QrCodeBitmapCard(content = portalUrl, sizeDp = if (isCompact) 180.dp else 220.dp)
                        Text(
                            text = tr("Scan with your phone camera", "Scannez avec l'appareil photo du téléphone"),
                            color = DiamondProColors.GoldPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (!isCompact) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 460.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(DiamondProColors.SurfaceCard)
                                .border(1.dp, DiamondProColors.BorderLight.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                                .padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = tr("Manage playlists from your phone or PC", "Gérez vos playlists depuis votre téléphone ou PC"),
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "1. ${tr("Scan the QR code or open the web portal.", "Scannez le QR code ou ouvrez le portail web.")}\n2. ${tr("Enter your M3U or Xtream Codes playlist.", "Entrez votre playlist M3U ou Xtream Codes.")}\n3. ${tr("Press Sync — it appears here automatically.", "Appuyez sur Synchroniser — elle apparaît ici automatiquement.")}",
                                color = DiamondProColors.TextSecondary,
                                fontSize = 15.sp,
                                lineHeight = 23.sp
                            )
                            HorizontalDivider(color = DiamondProColors.BorderSubtle)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("MAC ADDRESS", color = DiamondProColors.TextMuted, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    Text(credentials.macAddress, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("DEVICE KEY", color = DiamondProColors.TextMuted, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    Text(credentials.deviceKey, color = DiamondProColors.GoldPrimary, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(DiamondProColors.GoldPrimary)
                                        .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) {
                                            openWebPortal(context, portalUrl)
                                        }
                                        .padding(horizontal = 18.dp, vertical = 11.dp)
                                ) {
                                    Text(tr("Open Web Portal", "Ouvrir le Portail"), color = Color(0xFF0A0D14), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(DiamondProColors.BgMidnight)
                                        .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(10.dp))
                                        .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) {
                                            onReloadPlaylists()
                                            subView = PlaylistsSubView.MAIN_LIST
                                        }
                                        .padding(horizontal = 18.dp, vertical = 11.dp)
                                ) {
                                    Text(tr("Check & Sync", "Vérifier & Sync"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            PlaylistsSubView.THIS_DEVICE -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = if (isCompact) 18.dp else 44.dp, vertical = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(DiamondProColors.SurfaceCard)
                                .border(1.dp, DiamondProColors.BorderLight.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(tr("MAC Address", "Adresse MAC"), color = DiamondProColors.TextSecondary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                Text(credentials.macAddress, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(DiamondProColors.BgMidnight)
                                    .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(10.dp))
                                    .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) {
                                        copyToClipboard(context, "MAC Address", credentials.macAddress)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Text(tr("Copy", "Copier"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(DiamondProColors.SurfaceCard)
                                .border(1.dp, DiamondProColors.BorderLight.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(tr("Device Key", "Clé Appareil"), color = DiamondProColors.TextSecondary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = if (showDeviceKey) credentials.deviceKey else "••••••",
                                    color = DiamondProColors.GoldPrimary,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(DiamondProColors.BgMidnight)
                                        .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(10.dp))
                                        .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) { showDeviceKey = !showDeviceKey }
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = if (showDeviceKey) tr("Hide", "Masquer") else tr("Show", "Afficher"),
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(DiamondProColors.BgMidnight)
                                        .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(10.dp))
                                        .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) {
                                            copyToClipboard(context, "Device Key", credentials.deviceKey)
                                        }
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                ) {
                                    Text(tr("Copy", "Copier"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(DiamondProColors.SurfaceCard)
                                .border(1.dp, DiamondProColors.BorderSubtle, RoundedCornerShape(16.dp))
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(tr("Subscription Status", "Statut d'abonnement"), color = DiamondProColors.TextSecondary, fontSize = 13.5.sp)
                                Text(planLabel, color = DiamondProColors.SuccessGreen, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(tr("App Version", "Version"), color = DiamondProColors.TextSecondary, fontSize = 13.5.sp)
                                Text("DIAMONDPlus v${BuildConfig.VERSION_NAME}", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog || editingPlaylist != null) {
        val editing = editingPlaylist
        AddPlaylistDialog(
            initialPlaylist = editing,
            onDismiss = {
                showAddDialog = false
                editingPlaylist = null
            },
            onSave = { config ->
                if (editing != null) {
                    onEditPlaylist(config)
                    editingPlaylist = null
                } else {
                    onAddPlaylist(config)
                    showAddDialog = false
                }
            }
        )
    }
}

@Composable
private fun AddPlaylistDialog(
    initialPlaylist: SavedPlaylistConfig? = null,
    onDismiss: () -> Unit,
    onSave: (SavedPlaylistConfig) -> Unit
) {
    val context = LocalContext.current
    val appLanguage = LocalAppLanguage.current
    val isEditing = initialPlaylist != null
    var type by remember(initialPlaylist?.id) {
        mutableStateOf(
            if (initialPlaylist?.type.equals("xtream", ignoreCase = true)) "xtream" else "m3u"
        )
    }
    var name by remember(initialPlaylist?.id) { mutableStateOf(initialPlaylist?.name.orEmpty()) }
    var m3uUrl by remember(initialPlaylist?.id) { mutableStateOf(initialPlaylist?.m3uUrl.orEmpty()) }
    var epgUrl by remember(initialPlaylist?.id) { mutableStateOf(initialPlaylist?.epgUrl.orEmpty()) }
    var serverUrl by remember(initialPlaylist?.id) { mutableStateOf(initialPlaylist?.serverUrl.orEmpty()) }
    var username by remember(initialPlaylist?.id) { mutableStateOf(initialPlaylist?.username.orEmpty()) }
    var password by remember(initialPlaylist?.id) { mutableStateOf(initialPlaylist?.password.orEmpty()) }
    var showPassword by remember(initialPlaylist?.id) { mutableStateOf(isEditing) }

    fun withHttpScheme(raw: String): String {
        val cleaned = raw.trim()
        if (cleaned.isBlank()) return ""
        return if (cleaned.startsWith("http://", ignoreCase = true) ||
            cleaned.startsWith("https://", ignoreCase = true)
        ) {
            cleaned
        } else {
            "http://$cleaned"
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedBorderColor = DiamondProColors.NeonCyan,
        unfocusedBorderColor = DiamondProColors.BorderLight,
        focusedLabelColor = DiamondProColors.NeonCyan,
        unfocusedLabelColor = DiamondProColors.TextSecondary,
        cursorColor = DiamondProColors.NeonCyan
    )

    Dialog(onDismissRequest = onDismiss) {
        ImmersiveDialogBars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(DiamondProColors.SurfaceCard)
                .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(18.dp))
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (isEditing) tr("Edit Playlist", "Modifier la Playlist") else tr("Add Playlist", "Ajouter une Playlist"),
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                CloseCircleButton(onClick = onDismiss)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("m3u" to tr("M3U / M3U8 Link", "Lien M3U / M3U8"), "xtream" to "Xtream Codes").forEach { (id, label) ->
                    val active = type == id
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) DiamondProColors.GoldTint else DiamondProColors.BgMidnight)
                            .border(1.dp, if (active) DiamondProColors.GoldPrimary else DiamondProColors.BorderSubtle, RoundedCornerShape(10.dp))
                            .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) { type = id }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (active) DiamondProColors.GoldPrimary else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(tr("Playlist Name", "Nom de la playlist")) },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            if (type == "m3u") {
                OutlinedTextField(
                    value = m3uUrl,
                    onValueChange = { m3uUrl = it },
                    label = { Text(tr("M3U / M3U8 URL (http://...)", "URL M3U / M3U8 (http://...)")) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = epgUrl,
                    onValueChange = { epgUrl = it },
                    label = { Text(tr("XMLTV EPG URL (optional)", "URL EPG XMLTV (optionnelle)")) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text(tr("Host / Server URL (http://host:port)", "Hôte / URL Serveur (http://host:port)")) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(tr("Username", "Identifiant")) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(tr("Password", "Mot de passe")) },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(
                            onClick = { showPassword = !showPassword },
                            modifier = Modifier.size(30.dp).diamondFocusable(RoundedCornerShape(8.dp))
                        ) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = tr("Show/Hide password", "Afficher/Masquer"),
                                tint = DiamondProColors.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.diamondFocusable(RoundedCornerShape(10.dp))
                ) {
                    Text(tr("Cancel", "Annuler"), color = DiamondProColors.TextSecondary)
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        val safeName = name.trim().ifBlank { if (type == "m3u") "My M3U Playlist" else "Xtream Server" }
                        val normalizedM3u = withHttpScheme(m3uUrl)
                        val normalizedEpg = withHttpScheme(epgUrl)
                        val normalizedServer = withHttpScheme(serverUrl)
                        val valid = if (type == "m3u") {
                            normalizedM3u.isNotBlank() && normalizedM3u.contains(".")
                        } else {
                            normalizedServer.isNotBlank() && normalizedServer.contains(".") && username.isNotBlank()
                        }
                        if (valid) {
                            onSave(
                                SavedPlaylistConfig(
                                    id = initialPlaylist?.id ?: "pl_${System.currentTimeMillis()}",
                                    name = safeName,
                                    type = type,
                                    m3uUrl = if (type == "m3u") normalizedM3u else "",
                                    epgUrl = if (type == "m3u") normalizedEpg else "",
                                    serverUrl = if (type == "xtream") normalizedServer else "",
                                    username = if (type == "xtream") username.trim() else "",
                                    password = if (type == "xtream") password.trim() else "",
                                    isActive = initialPlaylist?.isActive ?: true
                                )
                            )
                        } else {
                            Toast.makeText(
                                context,
                                if (type == "m3u") {
                                    trLang(
                                        appLanguage,
                                        "Please enter a valid M3U URL.",
                                        "Veuillez saisir une URL M3U valide."
                                    )
                                } else {
                                    trLang(
                                        appLanguage,
                                        "Please enter Xtream server URL and username.",
                                        "Veuillez saisir l'URL serveur et l'identifiant Xtream."
                                    )
                                },
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DiamondProColors.GoldPrimary),
                    modifier = Modifier.diamondFocusable(RoundedCornerShape(10.dp))
                ) {
                    Text(tr("Save", "Enregistrer"), color = Color(0xFF14110B), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ============================================================================
// SCREEN 4: ACTIVATE / UPGRADE PLAN SCREEN ("Activate Diamond+")
// ============================================================================
@Composable
fun UpgradeActivateScreen(
    credentials: DeviceCredentials,
    isExpiredLocked: Boolean = false,
    onCheckAgain: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler {
        if (!isExpiredLocked) {
            onClose()
        }
    }
    val context = LocalContext.current
    val isCompact = rememberDeviceLayoutClass() == DeviceLayoutClass.COMPACT_PORTRAIT
    val isShortHeight = rememberIsShortHeightPhone()
    var selectedPlan by remember { mutableStateOf("lifetime") }
    var showContinueDialog by remember { mutableStateOf(false) }

    val planParam = if (selectedPlan == "yearly") "yearly" else "lifetime"
    val activateUrl = "${DiamondCloudSyncService.WEB_PORTAL_URL}?mac=${credentials.macAddress}&key=${credentials.deviceKey}&plan=$planParam"

    val slateText = Color(0xFF8E99AD)
    val hairlineBorder = Color(0xFF1A2333)
    val amberAccent = Color(0xFFF59E0B)

    val leftInfoPane: @Composable (Modifier) -> Unit = { modifier ->
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            Text(
                text = if (isExpiredLocked) {
                    tr("Your access has expired", "Votre accès a expiré")
                } else {
                    tr("Activate Diamond+", "Activer Diamond+")
                },
                color = Color.White,
                fontSize = if (isCompact) 24.sp else 27.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 32.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = tr("Per-device access. Not a subscription.", "Accès par appareil. Pas un abonnement."),
                color = slateText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Normal
            )

            Spacer(Modifier.height(22.dp))

            Text(
                text = tr("Linked to this device", "Lié à cet appareil"),
                color = DiamondProColors.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )

            Spacer(Modifier.height(8.dp))

            // MAC Address Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("MAC Address", "Adresse MAC"),
                        color = slateText,
                        fontSize = 12.sp,
                        modifier = Modifier.width(106.dp)
                    )
                    Text(
                        text = credentials.macAddress,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
                IconButton(
                    onClick = { copyToClipboard(context, "MAC Address", credentials.macAddress) },
                    modifier = Modifier
                        .size(28.dp)
                        .diamondFocusable(
                            shape = RoundedCornerShape(6.dp),
                            focusedOverlayColor = Color.Transparent,
                            showFocusGlow = false
                        )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy MAC",
                        tint = slateText,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            HorizontalDivider(color = hairlineBorder, thickness = 1.dp)

            // Device Key Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("Device Key", "Clé d'appareil"),
                        color = slateText,
                        fontSize = 12.sp,
                        modifier = Modifier.width(106.dp)
                    )
                    Text(
                        text = credentials.deviceKey,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
                IconButton(
                    onClick = { copyToClipboard(context, "Device Key", credentials.deviceKey) },
                    modifier = Modifier
                        .size(28.dp)
                        .diamondFocusable(
                            shape = RoundedCornerShape(6.dp),
                            focusedOverlayColor = Color.Transparent,
                            showFocusGlow = false
                        )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy Device Key",
                        tint = slateText,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            HorizontalDivider(color = hairlineBorder, thickness = 1.dp)

            Spacer(Modifier.height(14.dp))

            // Website link row
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .tvFocusableClickable(
                        shape = RoundedCornerShape(6.dp),
                        focusedOverlayColor = Color.Transparent,
                        showFocusGlow = false,
                        onClick = { openWebPortal(context, activateUrl) }
                    )
                    .padding(vertical = 3.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tr("Check our website ", "Visitez notre site web "),
                    color = slateText,
                    fontSize = 12.sp
                )
                Text(
                    text = DiamondCloudSyncService.WEB_PORTAL_DISPLAY,
                    color = amberAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(10.dp))

            // Underlined check again action
            Text(
                text = tr("Already activated? Check again", "Déjà activé ? Vérifier à nouveau"),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .tvFocusableClickable(
                        shape = RoundedCornerShape(6.dp),
                        focusedOverlayColor = Color.Transparent,
                        showFocusGlow = false,
                        onClick = onCheckAgain
                    )
                    .padding(vertical = 4.dp, horizontal = 2.dp)
            )
        }
    }

    val rightPlansPane: @Composable (Modifier) -> Unit = { modifier ->
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PlanChoiceCard(
                title = tr("1 Year", "1 An"),
                subtitle = tr("12 months of full access", "12 mois d'accès complet"),
                price = "4,00 $",
                selected = selectedPlan == "yearly",
                accentColor = amberAccent,
                onClick = { selectedPlan = "yearly" },
                modifier = Modifier.fillMaxWidth()
            )

            PlanChoiceCard(
                title = tr("Lifetime", "À vie"),
                subtitle = tr("One-time, permanent access", "Accès permanent en un seul paiement"),
                price = "10,00 $",
                selected = selectedPlan == "lifetime",
                accentColor = amberAccent,
                onClick = { selectedPlan = "lifetime" },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(2.dp))

            Button(
                onClick = { showContinueDialog = true },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = amberAccent,
                    contentColor = Color(0xFF111318)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .diamondFocusable(
                        shape = RoundedCornerShape(10.dp),
                        focusedOverlayColor = Color.Transparent,
                        showFocusGlow = false
                    )
            ) {
                Text(
                    text = if (selectedPlan == "yearly") {
                        tr("Continue with 1 Year", "Continuer avec 1 An")
                    } else {
                        tr("Continue with Lifetime", "Continuer avec À vie")
                    },
                    color = Color(0xFF111318),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = tr("One payment. No automatic renewal.", "Un seul paiement. Aucun renouvellement automatique."),
                color = DiamondProColors.TextMuted,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DiamondProColors.BgMidnight)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isCompact) 18.dp else 36.dp, vertical = if (isShortHeight) 10.dp else 20.dp)
                .then(if (isCompact || isShortHeight) Modifier.verticalScroll(rememberScrollState()) else Modifier),
            verticalArrangement = if (isCompact || isShortHeight) Arrangement.spacedBy(18.dp) else Arrangement.SpaceBetween
        ) {
            // Top bar: Minimal logo on top-left; Close button only when not locked by expiration
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DiamondProLogo(compact = true, showProBadge = false)
                if (!isExpiredLocked) {
                    CloseCircleButton(onClick = onClose)
                }
            }

            // Center 2-column split matching minimalist reference layout
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isCompact || isShortHeight) Modifier else Modifier.weight(1f)),
                contentAlignment = Alignment.Center
            ) {
                if (isCompact) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        leftInfoPane(Modifier.fillMaxWidth())
                        HorizontalDivider(color = hairlineBorder, thickness = 1.dp)
                        rightPlansPane(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 880.dp)
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(36.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        leftInfoPane(Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(250.dp)
                                .background(hairlineBorder)
                        )
                        rightPlansPane(Modifier.weight(1f))
                    }
                }
            }

            // Bottom subtle footer
            Text(
                text = tr(
                    "Diamond+ does not sell playlists. Activation only unlocks the player app on this device.",
                    "Diamond+ ne vend pas de playlists. L'activation débloque uniquement l'application sur cet appareil."
                ),
                color = DiamondProColors.TextMuted,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 2.dp)
            )
        }
    }

    // QR Code & Portal Checkout Dialog when user taps "Continue with ..."
    if (showContinueDialog) {
        val selectedLabel = if (selectedPlan == "yearly") {
            tr("1 Year — 4,00 $", "1 An — 4,00 $")
        } else {
            tr("Lifetime — 10,00 $", "À vie — 10,00 $")
        }
        Dialog(onDismissRequest = { showContinueDialog = false }) {
            ImmersiveDialogBars()
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF0C1220),
                border = BorderStroke(1.dp, DiamondProColors.BorderLight),
                modifier = Modifier.widthIn(max = 460.dp)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = tr("Activate $selectedLabel", "Activer $selectedLabel"),
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = tr(
                            "Scan this QR code with your phone or open the website below with your MAC & Device Key.",
                            "Scannez ce QR code avec votre téléphone ou ouvrez le site ci-dessous avec votre MAC et Clé d'appareil."
                        ),
                        color = slateText,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )

                    QrCodeBitmapCard(content = activateUrl, sizeDp = 148.dp)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF11192B))
                            .border(1.dp, hairlineBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("MAC", color = DiamondProColors.TextMuted, fontSize = 10.sp)
                            Text(credentials.macAddress, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Device Key", color = DiamondProColors.TextMuted, fontSize = 10.sp)
                            Text(credentials.deviceKey, color = amberAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                    }

                    Button(
                        onClick = { openWebPortal(context, activateUrl) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = amberAccent, contentColor = Color(0xFF111318)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .diamondFocusable(RoundedCornerShape(10.dp), focusedOverlayColor = Color.Transparent, showFocusGlow = false)
                    ) {
                        Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = DiamondCloudSyncService.WEB_PORTAL_DISPLAY,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showContinueDialog = false },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, DiamondProColors.BorderLight),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Transparent),
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .diamondFocusable(RoundedCornerShape(10.dp), focusedOverlayColor = Color.Transparent, showFocusGlow = false)
                        ) {
                            Text(tr("Close", "Fermer"), color = slateText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = {
                                showContinueDialog = false
                                onCheckAgain()
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, amberAccent),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Transparent),
                            modifier = Modifier
                                .weight(1.3f)
                                .height(40.dp)
                                .diamondFocusable(RoundedCornerShape(10.dp), focusedOverlayColor = Color.Transparent, showFocusGlow = false)
                        ) {
                            Text(tr("Check again", "Vérifier"), color = amberAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanChoiceCard(
    title: String,
    subtitle: String,
    price: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardFill = if (selected) Color(0xFF101726) else Color(0xFF0C121F)
    val borderColor = if (selected) accentColor else Color(0xFF1E293B)

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(cardFill)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(10.dp)
            )
            .tvFocusableClickable(
                shape = RoundedCornerShape(10.dp),
                focusedOverlayColor = Color.Transparent,
                showFocusGlow = false,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Custom radio indicator matching screenshot
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .border(
                        width = if (selected) 1.5.dp else 1.25.dp,
                        color = if (selected) accentColor else Color(0xFF475569),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    color = Color(0xFF8E99AD),
                    fontSize = 11.sp
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Text(
            text = price,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}
