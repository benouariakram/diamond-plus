export interface AndroidCodeFile {
  id: string;
  path: string;
  name: string;
  language: 'kotlin' | 'xml' | 'gradle' | 'text';
  category: 'Architecture' | 'Configuration' | 'Identité & Sync' | 'Données & API' | 'UI Jetpack Compose TV' | 'Lecteur Media3';
  summary: string;
  content: string;
}

export const ANDROID_KOTLIN_FILES: AndroidCodeFile[] = [
  {
    id: 'project-structure',
    path: 'PROJECT_STRUCTURE.txt',
    name: 'Structure du projet',
    language: 'text',
    category: 'Architecture',
    summary: 'Arborescence complète MVVM + Clean Architecture pour Android Mobile, Tablette et Android TV (Leanback / Compose TV).',
    content: `diamondplus-android/
├── build.gradle.kts                          # Configuration Gradle racine (Kotlin 2.0, KSP, Hilt, Google Services)
├── settings.gradle.kts                       # Modules du projet
├── gradle/libs.versions.toml                 # Version Catalog centralisé (Media3, Compose TV, Room, Retrofit)
└── app/
    ├── build.gradle.kts                      # Dépendances AndroidX Media3, Compose TV, Room, Retrofit, Firebase
    ├── google-services.json                  # Configuration Firebase Firestore
    └── src/main/
        ├── AndroidManifest.xml               # Leanback, bannière TV, permissions réseau & lecture média
        ├── res/
        │   ├── drawable/
        │   │   ├── tv_banner_diamondplus.png # Bannière 320x180dp pour le launcher Android TV
        │   │   └── ic_diamond_logo.xml       # Logo vectoriel Diamond+
        │   └── values/
        │       ├── strings.xml               # Traductions FR (valeurs par défaut)
        │       └── themes.xml                # Thème sombre #08090D sans ActionBar
        │   └── values-en / values-ar / values-es/
        └── java/com/diamondplus/player/
            ├── DiamondPlusApp.kt             # Application Hilt + initialisation ExoPlayer Cache
            ├── MainActivity.kt               # Point d'entrée unique Mobile/Tablette + Android TV (D-Pad)
            ├── core/
            │   ├── identity/
            │   │   └── DeviceIdentityManager.kt   # Générateur MAC virtuelle (ANDROID_ID) & Device Key 6 chiffres
            │   ├── theme/
            │   │   ├── DiamondTheme.kt            # Palette #08090D / #12151E / #2563EB / #38BDF8
            │   │   └── TvFocusModifiers.kt        # Modificateur focus D-Pad cyan #38BDF8 + scale(1.05f)
            │   └── util/
            │       └── QrCodeGenerator.kt         # Génération Bitmap QR Code (ZXing) vers le portail web
            ├── data/
            │   ├── local/
            │   │   ├── DiamondRoomDatabase.kt     # Room DB + Entities (Channel, Category, Vod, Series, Favorite)
            │   │   ├── ChannelDao.kt              # Requêtes Flow haute vitesse + recherche plein texte
            │   │   └── PreferencesStore.kt        # DataStore (PIN parental, langue, format ts/m3u8, décodeur HW/SW)
            │   ├── remote/
            │   │   ├── M3uParser.kt               # Parseur streaming M3U/M3U8 (#EXTINF, tvg-logo, group-title)
            │   │   ├── XtreamApiService.kt        # Retrofit2 API Xtream Codes (Live, VOD, Séries, EPG)
            │   │   └── FirestoreSyncService.kt    # Sync temps réel licence, playlists et PIN via (mac, deviceKey)
            │   └── repository/
            │       └── MediaRepositoryImpl.kt     # Implémentation Clean Architecture (Room + Remote)
            ├── domain/
            │   ├── model/
            │   │   ├── DeviceLicense.kt           # trial_7_days, active_yearly, active_lifetime, expired
            │   │   ├── PlaylistConfig.kt          # M3U ou Xtream Codes
            │   │   └── MediaModels.kt             # LiveChannel, EpgProgram, VodMovie, SeriesItem
            │   └── usecase/
            │       ├── VerifyLicenseUseCase.kt
            │       └── SyncPlaylistsUseCase.kt
            └── ui/
                ├── navigation/
                │   └── DiamondNavGraph.kt         # Routes: Splash, ExpiredLock, HomeHub, LiveTv, Vod, Series, Settings
                ├── splash/
                │   ├── SplashLicenseScreen.kt     # Splash animé + vérification licence + chargement playlists
                │   └── ExpiredLockScreen.kt       # Écran de blocage élégant avec MAC, Device Key & QR Code
                ├── home/
                │   └── HomeHubScreen.kt           # 4 grandes tuiles D-Pad (Live TV, Films, Séries, Paramètres)
                ├── livetv/
                │   ├── LiveTvThreeColumnScreen.kt # 3 colonnes IBO Player + Mini-Player PiP + EPG + OK plein écran
                │   └── LiveTvViewModel.kt         # StateFlow catégories, chaînes, EPG et chaîne sélectionnée
                ├── vod/
                │   ├── VodCatalogScreen.kt        # Grille affiches HD Films & Séries + filtres + recherche
                │   └── VodDetailScreen.kt         # Synopsis, note, casting, saisons/épisodes, Lire & Favoris
                ├── player/
                │   ├── Media3FullscreenPlayer.kt  # ExoPlayer Media3 plein écran + OSD D-Pad + pistes Audio/Sous-titres
                │   └── PlayerController.kt        # Gestion décodeur HW/SW, HLS/TS/MKV/MP4 et sélection de pistes
                └── settings/
                    └── SettingsScreen.kt          # Playlists, Reload Portal, PIN parental, HW/SW, ts/m3u8, FR/EN/AR/ES`,
  },
  {
    id: 'android-manifest',
    path: 'app/src/main/AndroidManifest.xml',
    name: 'AndroidManifest.xml',
    language: 'xml',
    category: 'Configuration',
    summary: 'Déclaration Leanback Android TV, bannière TV, compatibilité tactile Mobile/Tablette et permissions réseau/lecture.',
    content: `<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools">

    <!-- Permissions réseau et lecture multimédia -->
    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
    <uses-permission android:name="android.permission.ACCESS_WIFI_STATE" />
    <uses-permission android:name="android.permission.WAKE_LOCK" />

    <!-- Compatibilité hybride : Android TV (Leanback) + Mobile / Tablette -->
    <uses-feature
        android:name="android.software.leanback"
        android:required="false" />
    <uses-feature
        android:name="android.hardware.touchscreen"
        android:required="false" />

    <application
        android:name=".DiamondPlusApp"
        android:allowBackup="false"
        android:banner="@drawable/tv_banner_diamondplus"
        android:icon="@mipmap/ic_launcher"
        android:label="Diamond+"
        android:roundIcon="@mipmap/ic_launcher_round"
        android:supportsRtl="true"
        android:theme="@style/Theme.DiamondPlus"
        android:usesCleartextTraffic="true"
        android:largeHeap="true"
        tools:targetApi="34">

        <!-- Activité principale compatible Mobile, Tablette et Android TV -->
        <activity
            android:name=".MainActivity"
            android:configChanges="keyboard|keyboardHidden|navigation|orientation|screenSize|screenLayout|smallestScreenSize|uiMode"
            android:exported="true"
            android:launchMode="singleTask"
            android:resizeableActivity="true"
            android:supportsPictureInPicture="true"
            android:theme="@style/Theme.DiamondPlus">

            <!-- Lanceur standard Mobile / Tablette -->
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>

            <!-- Lanceur Android TV / Google TV / Fire TV / Nvidia Shield -->
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LEANBACK_LAUNCHER" />
            </intent-filter>
        </activity>

    </application>

</manifest>`,
  },
  {
    id: 'build-gradle',
    path: 'app/build.gradle.kts',
    name: 'build.gradle.kts',
    language: 'gradle',
    category: 'Configuration',
    summary: 'Configuration Gradle complète avec Jetpack Compose for TV, AndroidX Media3 ExoPlayer, Room, Retrofit2, OkHttp3, Firebase et ZXing.',
    content: `plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
    id("com.google.gms.google-services")
}

android {
    namespace = "com.diamondplus.player"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.diamondplus.player"
        minSdk = 24
        targetSdk = 35
        versionCode = 261
        versionName = "2.6.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    // Core & Coroutines
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

    // Jetpack Compose (Mobile / Tablette)
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.8.5")

    // Jetpack Compose for TV (Leanback D-Pad Focus & Navigation)
    implementation("androidx.tv:tv-foundation:1.0.0-alpha11")
    implementation("androidx.tv:tv-material:1.0.0")

    // AndroidX Media3 (ExoPlayer HLS, MPEG-TS, MP4, MKV, Audio/Subtitles)
    val media3Version = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    implementation("androidx.media3:media3-exoplayer-dash:$media3Version")
    implementation("androidx.media3:media3-exoplayer-rtsp:$media3Version")
    implementation("androidx.media3:media3-datasource-okhttp:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")
    implementation("androidx.media3:media3-common:$media3Version")

    // Room Database (Cache local rapide chaînes, catégories, VOD, séries, favoris)
    val roomVersion = "2.6.1"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    // DataStore Preferences (Persistance MAC, Device Key, PIN & réglages)
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // Réseau : Retrofit2 + OkHttp3 + Gson
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")

    // Firebase Firestore (Synchronisation licence, playlists & PIN à distance)
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-firestore-ktx")

    // Images (Logos chaînes & affiches VOD/Séries)
    implementation("io.coil-kt:coil-compose:2.7.0")

    // QR Code pour l'écran de licence expirée
    implementation("com.google.zxing:core:3.5.3")

    // Injection de dépendances Hilt
    implementation("com.google.dagger:hilt-android:2.52")
    ksp("com.google.dagger:hilt-compiler:2.52")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")
}`,
  },
  {
    id: 'device-identity-manager',
    path: 'app/src/main/java/com/diamondplus/player/core/identity/DeviceIdentityManager.kt',
    name: 'DeviceIdentityManager.kt',
    language: 'kotlin',
    category: 'Identité & Sync',
    summary: 'Génère et persiste de manière déterministe une Adresse MAC virtuelle liée à l’Android ID et une Device Key à 6 chiffres.',
    content: `package com.diamondplus.player.core.identity

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.security.MessageDigest
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

private val Context.identityDataStore by preferencesDataStore(name = "diamond_identity_prefs")

data class DeviceCredentials(
    val macAddress: String, // Format XX:XX:XX:XX:XX:XX
    val deviceKey: String,  // Code numérique à 6 chiffres
    val documentId: String  // Format XX_XX_XX_XX_XX_XX pour Firestore
)

@Singleton
class DeviceIdentityManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val VIRTUAL_MAC = stringPreferencesKey("virtual_mac_address")
        val DEVICE_KEY = stringPreferencesKey("device_pairing_key")
    }

    /**
     * Retourne l'identité persistante de l'appareil.
     * Au premier lancement, dérive une MAC virtuelle unique depuis ANDROID_ID
     * (préfixe OUI localement administré 02:D1:A0:...) et génère une Device Key à 6 chiffres.
     */
    suspend fun getOrCreateCredentials(): DeviceCredentials {
        val prefs = context.identityDataStore.data.first()
        val storedMac = prefs[Keys.VIRTUAL_MAC]
        val storedKey = prefs[Keys.DEVICE_KEY]

        if (!storedMac.isNullOrBlank() && !storedKey.isNullOrBlank()) {
            return DeviceCredentials(
                macAddress = storedMac,
                deviceKey = storedKey,
                documentId = storedMac.replace(":", "_")
            )
        }

        val generatedMac = generateDeterministicVirtualMac()
        val generatedKey = generateSixDigitKey()

        context.identityDataStore.edit { mutablePrefs ->
            mutablePrefs[Keys.VIRTUAL_MAC] = generatedMac
            mutablePrefs[Keys.DEVICE_KEY] = generatedKey
        }

        return DeviceCredentials(
            macAddress = generatedMac,
            deviceKey = generatedKey,
            documentId = generatedMac.replace(":", "_")
        )
    }

    @SuppressLint("HardwareIds")
    private fun generateDeterministicVirtualMac(): String {
        val androidId = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID
        ) ?: "diamond_fallback_\${System.currentTimeMillis()}"

        val digest = MessageDigest.getInstance("SHA-256")
            .digest("DIAMOND_PLUS_V1:\$androidId".toByteArray(Charsets.UTF_8))

        // Force le bit unicast / localement administré sur le 1er octet (ex: 02:xx:xx:xx:xx:xx)
        val macBytes = ByteArray(6)
        macBytes[0] = ((digest[0].toInt() and 0xFE) or 0x02).toByte()
        for (i in 1..5) {
            macBytes[i] = digest[i]
        }

        return macBytes.joinToString(":") { byte ->
            "%02X".format(byte.toInt() and 0xFF)
        }
    }

    private fun generateSixDigitKey(): String {
        val secureRandom = SecureRandom()
        val number = 100000 + secureRandom.nextInt(900000)
        return number.toString()
    }
}`,
  },
  {
    id: 'm3u-xtream-api',
    path: 'app/src/main/java/com/diamondplus/player/data/remote/M3uParserAndXtreamApi.kt',
    name: 'M3uParserAndXtreamApi.kt',
    language: 'kotlin',
    category: 'Données & API',
    summary: 'Parseur streaming M3U/M3U8 ultra-rapide (BufferedReader pour listes > 50 000 chaînes) + client Retrofit2 Xtream Codes API complet.',
    content: `package com.diamondplus.player.data.remote

import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.Url
import java.io.BufferedReader
import java.io.InputStreamReader
import javax.inject.Inject
import javax.inject.Singleton

data class ParsedM3uChannel(
    val tvgId: String,
    val name: String,
    val logoUrl: String,
    val groupTitle: String,
    val streamUrl: String
)

/**
 * Parseur M3U / M3U8 en streaming (faible empreinte RAM même pour 80 000+ entrées).
 */
@Singleton
class M3uParser @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    private val tvgIdRegex = Regex("""tvg-id="([^"]*)"""")
    private val tvgLogoRegex = Regex("""tvg-logo="([^"]*)"""")
    private val groupTitleRegex = Regex("""group-title="([^"]*)"""")

    suspend fun fetchAndParse(m3uUrl: String): List<ParsedM3uChannel> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(m3uUrl)
            .header("User-Agent", "DiamondPlus/2.4 (AndroidTV; Media3)")
            .build()

        val channels = ArrayList<ParsedM3uChannel>(4096)

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Erreur chargement M3U: HTTP \${response.code}")
            }
            val bodyStream = response.body?.byteStream() ?: return@withContext emptyList()
            BufferedReader(InputStreamReader(bodyStream, Charsets.UTF_8), 32 * 1024).use { reader ->
                var pendingTvgId = ""
                var pendingLogo = ""
                var pendingGroup = "Général"
                var pendingName = ""
                var hasExtInf = false

                var line: String? = reader.readLine()
                while (line != null) {
                    val trimmed = line.trim()
                    when {
                        trimmed.startsWith("#EXTINF:") -> {
                            pendingTvgId = tvgIdRegex.find(trimmed)?.groupValues?.get(1).orEmpty()
                            pendingLogo = tvgLogoRegex.find(trimmed)?.groupValues?.get(1).orEmpty()
                            pendingGroup = groupTitleRegex.find(trimmed)?.groupValues?.get(1)
                                ?.takeIf { it.isNotBlank() } ?: "Général"
                            pendingName = trimmed.substringAfterLast(",", "Chaîne sans nom").trim()
                            hasExtInf = true
                        }
                        hasExtInf && trimmed.isNotEmpty() && !trimmed.startsWith("#") -> {
                            channels.add(
                                ParsedM3uChannel(
                                    tvgId = pendingTvgId,
                                    name = pendingName,
                                    logoUrl = pendingLogo,
                                    groupTitle = pendingGroup,
                                    streamUrl = trimmed
                                )
                            )
                            hasExtInf = false
                        }
                    }
                    line = reader.readLine()
                }
            }
        }
        channels
    }
}

// ============================================================================
// Client Retrofit2 — Xtream Codes API (player_api.php)
// ============================================================================

interface XtreamApiService {
    @GET
    suspend fun authenticate(
        @Url fullApiUrl: String,
        @Query("username") username: String,
        @Query("password") password: String
    ): XtreamAuthResponse

    @GET
    suspend fun getLiveCategories(
        @Url fullApiUrl: String,
        @Query("username") username: String,
        @Query("password") password: String,
        @Query("action") action: String = "get_live_categories"
    ): List<XtreamCategoryDto>

    @GET
    suspend fun getLiveStreams(
        @Url fullApiUrl: String,
        @Query("username") username: String,
        @Query("password") password: String,
        @Query("action") action: String = "get_live_streams",
        @Query("category_id") categoryId: String? = null
    ): List<XtreamLiveStreamDto>

    @GET
    suspend fun getVodStreams(
        @Url fullApiUrl: String,
        @Query("username") username: String,
        @Query("password") password: String,
        @Query("action") action: String = "get_vod_streams"
    ): List<XtreamVodDto>

    @GET
    suspend fun getSeries(
        @Url fullApiUrl: String,
        @Query("username") username: String,
        @Query("password") password: String,
        @Query("action") action: String = "get_series"
    ): List<XtreamSeriesDto>

    @GET
    suspend fun getShortEpg(
        @Url fullApiUrl: String,
        @Query("username") username: String,
        @Query("password") password: String,
        @Query("action") action: String = "get_short_epg",
        @Query("stream_id") streamId: Int,
        @Query("limit") limit: Int = 4
    ): XtreamEpgResponse
}

data class XtreamAuthResponse(
    @SerializedName("user_info") val userInfo: XtreamUserInfo?
)

data class XtreamUserInfo(
    val username: String?,
    val status: String?,
    @SerializedName("exp_date") val expDate: String?,
    @SerializedName("max_connections") val maxConnections: String?
)

data class XtreamCategoryDto(
    @SerializedName("category_id") val categoryId: String,
    @SerializedName("category_name") val categoryName: String
)

data class XtreamLiveStreamDto(
    @SerializedName("stream_id") val streamId: Int,
    val name: String,
    @SerializedName("stream_icon") val streamIcon: String?,
    @SerializedName("epg_channel_id") val epgChannelId: String?,
    @SerializedName("category_id") val categoryId: String?
) {
    fun buildStreamUrl(serverUrl: String, user: String, pass: String, extension: String): String {
        val base = serverUrl.trimEnd('/')
        return "\$base/live/\$user/\$pass/\$streamId.\$extension"
    }
}

data class XtreamVodDto(
    @SerializedName("stream_id") val streamId: Int,
    val name: String,
    @SerializedName("stream_icon") val coverUrl: String?,
    val rating: String?,
    @SerializedName("category_id") val categoryId: String?,
    @SerializedName("container_extension") val containerExtension: String?
)

data class XtreamSeriesDto(
    @SerializedName("series_id") val seriesId: Int,
    val name: String,
    val cover: String?,
    val plot: String?,
    val cast: String?,
    val rating: String?,
    @SerializedName("category_id") val categoryId: String?
)

data class XtreamEpgResponse(
    @SerializedName("epg_listings") val listings: List<XtreamEpgListing> = emptyList()
)

data class XtreamEpgListing(
    val title: String, // Encodé en Base64 par Xtream API
    val description: String?,
    val start: String,
    val end: String
)`,
  },
  {
    id: 'room-database',
    path: 'app/src/main/java/com/diamondplus/player/data/local/DiamondRoomDatabase.kt',
    name: 'DiamondRoomDatabase.kt',
    language: 'kotlin',
    category: 'Données & API',
    summary: 'Base locale Room Database pour la mise en cache instantanée des chaînes Live, catégories, films VOD, séries et favoris + Sync Firestore.',
    content: `package com.diamondplus.player.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "categories", indices = [Index("type")])
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String, // "live" | "vod" | "series"
    val isAdultLocked: Boolean = false
)

@Entity(tableName = "channels", indices = [Index("categoryId"), Index("isFavorite")])
data class ChannelEntity(
    @PrimaryKey val id: String,
    val name: String,
    val categoryId: String,
    val logoUrl: String,
    val streamUrl: String,
    val epgChannelId: String,
    val currentProgramTitle: String = "",
    val nextProgramTitle: String = "",
    val isFavorite: Boolean = false
)

@Entity(tableName = "vod_items", indices = [Index("categoryId"), Index("mediaType")])
data class VodEntity(
    @PrimaryKey val id: String,
    val title: String,
    val mediaType: String, // "movie" | "series"
    val categoryId: String,
    val posterUrl: String,
    val synopsis: String,
    val rating: String,
    val cast: String,
    val streamUrl: String,
    val isFavorite: Boolean = false
)

@Dao
interface DiamondMediaDao {
    @Query("SELECT * FROM categories WHERE type = :type ORDER BY name ASC")
    fun observeCategories(type: String): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM channels WHERE (:categoryId = 'ALL' OR categoryId = :categoryId) AND name LIKE '%' || :query || '%' ORDER BY name ASC")
    fun observeChannels(categoryId: String, query: String): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE isFavorite = 1 ORDER BY name ASC")
    fun observeFavoriteChannels(): Flow<List<ChannelEntity>>

    @Query("UPDATE channels SET isFavorite = :favorite WHERE id = :channelId")
    suspend fun setChannelFavorite(channelId: String, favorite: Boolean)

    @Query("SELECT * FROM vod_items WHERE mediaType = :mediaType AND (:categoryId = 'ALL' OR categoryId = :categoryId) AND title LIKE '%' || :query || '%' ORDER BY title ASC")
    fun observeVodItems(mediaType: String, categoryId: String, query: String): Flow<List<VodEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(categories: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChannels(channels: List<ChannelEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVodItems(items: List<VodEntity>)

    @Query("DELETE FROM channels")
    suspend fun clearChannels()

    @Query("DELETE FROM categories")
    suspend fun clearCategories()
}

@Database(
    entities = [CategoryEntity::class, ChannelEntity::class, VodEntity::class],
    version = 1,
    exportSchema = false
)
abstract class DiamondRoomDatabase : RoomDatabase() {
    abstract fun mediaDao(): DiamondMediaDao
}`,
  },
  {
    id: 'live-tv-screen',
    path: 'app/src/main/java/com/diamondplus/player/ui/livetv/LiveTvThreeColumnScreen.kt',
    name: 'LiveTvThreeColumnScreen.kt',
    language: 'kotlin',
    category: 'UI Jetpack Compose TV',
    summary: 'Écran Live TV 3 colonnes style IBO Player avec focus D-Pad cyan #38BDF8 + scale(1.05f), Mini-lecteur PiP intégré, Guide EPG et passage en plein écran sur OK.',
    content: `package com.diamondplus.player.ui.livetv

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
        // =====================================================================
        // COLONNE 1 : Catégories + Recherche rapide (22% largeur)
        // =====================================================================
        Column(
            modifier = Modifier
                .weight(0.24f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(14.dp))
                .background(CardSurface)
                .border(1.dp, SubtleBorder, RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Text(
                text = "Catégories",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                singleLine = true,
                placeholder = { Text("Filtrer...", color = Color(0xFF94A3B8), fontSize = 13.sp) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(categories, key = { it.id }) { category ->
                    DiamondTvFocusableRow(
                        isSelected = category.id == selectedCategoryId,
                        onClick = { onSelectCategory(category.id) }
                    ) {
                        Text(
                            text = category.name,
                            color = Color.White,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // =====================================================================
        // COLONNE 2 : Liste des chaînes avec logo & EPG en cours (34% largeur)
        // =====================================================================
        Column(
            modifier = Modifier
                .weight(0.34f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(14.dp))
                .background(CardSurface)
                .border(1.dp, SubtleBorder, RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Text(
                text = "Chaînes (\${channels.size})",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(channels, key = { it.id }) { channel ->
                    val isCurrent = previewChannel?.id == channel.id
                    DiamondTvFocusableRow(
                        isSelected = isCurrent,
                        onFocused = { onFocusChannel(channel) },
                        onClick = {
                            // 1er clic = aperçu PiP, 2ème clic (OK) = Plein écran
                            if (isCurrent) onOpenFullscreen(channel) else onFocusChannel(channel)
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            AsyncImage(
                                model = channel.logoUrl,
                                contentDescription = channel.name,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ObsidianBg)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = channel.name,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = channel.currentProgramTitle.ifBlank { "Guide EPG indisponible" },
                                    color = Color(0xFF94A3B8),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // =====================================================================
        // COLONNE 3 : Mini-lecteur PiP en direct + Guide EPG (42% largeur)
        // =====================================================================
        Column(
            modifier = Modifier
                .weight(0.42f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Aperçu vidéo PiP (clic OK -> Plein écran)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black)
                    .border(1.dp, SubtleBorder, RoundedCornerShape(14.dp))
                    .clickable(enabled = previewChannel != null) {
                        previewChannel?.let(onOpenFullscreen)
                    },
                contentAlignment = Alignment.Center
            ) {
                if (previewChannel != null) {
                    miniPlayerContent(previewChannel)
                } else {
                    Text("Sélectionnez une chaîne", color = Color(0xFF94A3B8))
                }
            }

            // Carte Guide EPG (Programme actuel et suivant)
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
                Text(
                    text = previewChannel?.name ?: "Guide des programmes (EPG)",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "En cours : \${previewChannel?.currentProgramTitle ?: "—"}",
                    color = DiamondCyanFocus,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "À suivre : \${previewChannel?.nextProgramTitle ?: "—"}",
                    color = Color(0xFF94A3B8),
                    fontSize = 13.sp
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "Appuyez sur OK / Entrée pour basculer en plein écran",
                    color = Color(0xFF64748B),
                    fontSize = 12.sp
                )
            }
        }
    }
}

/**
 * Élément focusable D-Pad Android TV avec contour lumineux cyan #38BDF8 et scale 1.05f.
 */
@Composable
fun DiamondTvFocusableRow(
    isSelected: Boolean,
    onFocused: () -> Unit = {},
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1.0f,
        label = "dpad_focus_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    isFocused -> SapphireAccent.copy(alpha = 0.24f)
                    isSelected -> Color(0xFF1A2236)
                    else -> Color.Transparent
                }
            )
            .border(
                BorderStroke(
                    width = if (isFocused) 2.dp else 1.dp,
                    color = if (isFocused) DiamondCyanFocus else Color.Transparent
                ),
                RoundedCornerShape(10.dp)
            )
            .onFocusChanged { state ->
                isFocused = state.isFocused
                if (state.isFocused) onFocused()
            }
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyUp &&
                    (keyEvent.key == Key.DirectionCenter || keyEvent.key == Key.Enter)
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
}`,
  },
  {
    id: 'media3-player',
    path: 'app/src/main/java/com/diamondplus/player/ui/player/Media3FullscreenPlayer.kt',
    name: 'Media3FullscreenPlayer.kt',
    language: 'kotlin',
    category: 'Lecteur Media3',
    summary: 'Lecteur plein écran AndroidX Media3 (ExoPlayer) supportant HLS, MPEG-TS, MP4, MKV, décodage HW/SW, sélection pistes audio/sous-titres et OSD D-Pad.',
    content: `package com.diamondplus.player.ui.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient

@OptIn(UnstableApi::class)
@Composable
fun Media3FullscreenPlayer(
    title: String,
    epgSubtitle: String,
    streamUrl: String,
    useSoftwareDecoder: Boolean,
    okHttpClient: OkHttpClient,
    onChannelUp: () -> Unit,
    onChannelDown: () -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    var osdVisible by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(true) }
    var showTracksModal by remember { mutableStateOf(false) }
    var audioTracks by remember { mutableStateOf<List<Pair<String, TrackSelectionOverride>>>(emptyList()) }
    var subtitleTracks by remember { mutableStateOf<List<Pair<String, TrackSelectionOverride?>>>(emptyList()) }

    val trackSelector = remember {
        DefaultTrackSelector(context).apply {
            setParameters(
                buildUponParameters()
                    .setPreferredAudioLanguage("fr")
                    .setPreferredTextLanguage("fr")
            )
        }
    }

    val exoPlayer = remember(useSoftwareDecoder) {
        buildDiamondExoPlayer(context, okHttpClient, trackSelector, useSoftwareDecoder)
    }

    // Chargement du flux (HLS .m3u8, MPEG-TS .ts, MP4, MKV)
    LaunchedEffect(streamUrl, exoPlayer) {
        val mediaItem = MediaItem.Builder()
            .setUri(streamUrl)
            .build()
        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    // Écoute des pistes audio et sous-titres disponibles
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                val foundAudio = mutableListOf<Pair<String, TrackSelectionOverride>>()
                val foundSubs = mutableListOf<Pair<String, TrackSelectionOverride?>>()
                foundSubs.add("Désactivés" to null)

                for (group in tracks.groups) {
                    when (group.type) {
                        C.TRACK_TYPE_AUDIO -> {
                            for (i in 0 until group.length) {
                                val fmt = group.getTrackFormat(i)
                                val label = fmt.label ?: fmt.language?.uppercase() ?: "Piste audio \${i + 1}"
                                foundAudio.add(label to TrackSelectionOverride(group.mediaTrackGroup, i))
                            }
                        }
                        C.TRACK_TYPE_TEXT -> {
                            for (i in 0 until group.length) {
                                val fmt = group.getTrackFormat(i)
                                val label = fmt.label ?: fmt.language?.uppercase() ?: "Sous-titres \${i + 1}"
                                foundSubs.add(label to TrackSelectionOverride(group.mediaTrackGroup, i))
                            }
                        }
                    }
                }
                audioTracks = foundAudio
                subtitleTracks = foundSubs
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Masquage automatique de l'OSD après 5 secondes d'inactivité
    LaunchedEffect(osdVisible, showTracksModal) {
        if (osdVisible && !showTracksModal) {
            delay(5_000)
            osdVisible = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp) {
                    osdVisible = true
                    when (event.key) {
                        Key.Back, Key.Escape -> {
                            if (showTracksModal) showTracksModal = false else onExit()
                            true
                        }
                        Key.DirectionUp, Key.ChannelUp -> {
                            onChannelUp(); true
                        }
                        Key.DirectionDown, Key.ChannelDown -> {
                            onChannelDown(); true
                        }
                        Key.MediaPlayPause, Key.Spacebar -> {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            true
                        }
                        else -> false
                    }
                } else false
            }
            .clickable { osdVisible = !osdVisible }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // OSD (Contrôles à l'écran)
        AnimatedVisibility(
            visible = osdVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.75f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.88f)
                            )
                        )
                    )
                    .padding(32.dp)
            ) {
                // Barre supérieure
                Row(
                    modifier = Modifier.align(Alignment.TopStart).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Text(epgSubtitle, color = Color(0xFF38BDF8), fontSize = 14.sp)
                    }
                    Text(
                        text = if (useSoftwareDecoder) "Décodeur Logiciel" else "Décodeur Matériel 4K",
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp
                    )
                }

                // Barre inférieure de contrôles
                Row(
                    modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                    ) {
                        Text(if (isPlaying) "Pause" else "Lecture")
                    }
                    Button(
                        onClick = { showTracksModal = !showTracksModal },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF12151E))
                    ) {
                        Text("Audio & Sous-titres (\${audioTracks.size}/\${subtitleTracks.size})")
                    }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = onExit,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F2433))
                    ) {
                        Text("Quitter")
                    }
                }
            }
        }

        // Panneau sélection pistes Audio / Sous-titres
        if (showTracksModal) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(340.dp)
                    .fillMaxHeight()
                    .background(Color(0xFF12151E))
                    .border(1.dp, Color(0xFF1F2433), RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp))
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Pistes Audio", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                audioTracks.forEach { (label, override) ->
                    Text(
                        text = label,
                        color = Color(0xFF38BDF8),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                trackSelector.setParameters(
                                    trackSelector.buildUponParameters().setOverrideForType(override)
                                )
                                showTracksModal = false
                            }
                            .padding(vertical = 8.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text("Sous-titres", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                subtitleTracks.forEach { (label, override) ->
                    Text(
                        text = label,
                        color = Color.White,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val builder = trackSelector.buildUponParameters()
                                if (override == null) {
                                    builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                } else {
                                    builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                        .setOverrideForType(override)
                                }
                                trackSelector.setParameters(builder)
                                showTracksModal = false
                            }
                            .padding(vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
private fun buildDiamondExoPlayer(
    context: Context,
    okHttpClient: OkHttpClient,
    trackSelector: DefaultTrackSelector,
    useSoftwareDecoder: Boolean
): ExoPlayer {
    val renderersFactory = DefaultRenderersFactory(context).apply {
        setExtensionRendererMode(
            if (useSoftwareDecoder) {
                DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
            } else {
                DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            }
        )
        setEnableDecoderFallback(true)
    }

    val dataSourceFactory = OkHttpDataSource.Factory(okHttpClient)
        .setUserAgent("DiamondPlus/2.4 (AndroidTV; ExoPlayer)")

    return ExoPlayer.Builder(context, renderersFactory)
        .setTrackSelector(trackSelector)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
        .build()
}`,
  },
  {
    id: 'firestore-sync-viewmodel',
    path: 'app/src/main/java/com/diamondplus/player/ui/splash/DiamondMainViewModel.kt',
    name: 'DiamondMainViewModel.kt',
    language: 'kotlin',
    category: 'Identité & Sync',
    summary: 'ViewModel MVVM synchronisant licence, playlists M3U/Xtream et réinitialisation PIN depuis Firebase Firestore via (mac_address, device_key).',
    content: `package com.diamondplus.player.ui.splash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diamondplus.player.core.identity.DeviceCredentials
import com.diamondplus.player.core.identity.DeviceIdentityManager
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

enum class LicenseStatus {
    TRIAL_7_DAYS, ACTIVE_YEARLY, ACTIVE_LIFETIME, EXPIRED
}

data class RemotePlaylistDto(
    val id: String = "",
    val name: String = "",
    val type: String = "m3u",
    val m3uUrl: String = "",
    val epgUrl: String = "",
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val isPinProtected: Boolean = false,
    val isDefault: Boolean = false
)

sealed interface AppStartupState {
    data object Loading : AppStartupState
    data class Expired(val credentials: DeviceCredentials, val activationUrl: String) : AppStartupState
    data class Ready(
        val credentials: DeviceCredentials,
        val licenseStatus: LicenseStatus,
        val expiresAt: String,
        val parentalPin: String,
        val playlists: List<RemotePlaylistDto>
    ) : AppStartupState
}

@HiltViewModel
class DiamondMainViewModel @Inject constructor(
    private val identityManager: DeviceIdentityManager,
    private val firestore: FirebaseFirestore
) : ViewModel() {

    private val _startupState = MutableStateFlow<AppStartupState>(AppStartupState.Loading)
    val startupState: StateFlow<AppStartupState> = _startupState.asStateFlow()

    init {
        syncDeviceWithBackend()
    }

    fun syncDeviceWithBackend() {
        viewModelScope.launch {
            _startupState.value = AppStartupState.Loading
            val credentials = identityManager.getOrCreateCredentials()
            try {
                val deviceRef = firestore.collection("devices").document(credentials.documentId)
                val snapshot = deviceRef.get().await()

                val licenseStr = snapshot.getString("licenseType") ?: "trial_7_days"
                val expiresAt = snapshot.getString("expiresAt") ?: "7 jours"
                val parentalPin = snapshot.getString("parentalPin") ?: "0000"

                val status = when (licenseStr) {
                    "active_yearly" -> LicenseStatus.ACTIVE_YEARLY
                    "active_lifetime" -> LicenseStatus.ACTIVE_LIFETIME
                    "expired" -> LicenseStatus.EXPIRED
                    else -> LicenseStatus.TRIAL_7_DAYS
                }

                if (status == LicenseStatus.EXPIRED) {
                    _startupState.value = AppStartupState.Expired(
                        credentials = credentials,
                        activationUrl = "https://diamondplus.app/activate?mac=\${credentials.macAddress}"
                    )
                    return@launch
                }

                // Téléchargement automatique des playlists ajoutées sur le portail web Diamond+
                val playlistsSnap = deviceRef.collection("playlists").get().await()
                val playlists = playlistsSnap.documents.map { doc ->
                    RemotePlaylistDto(
                        id = doc.id,
                        name = doc.getString("name").orEmpty(),
                        type = doc.getString("type") ?: "m3u",
                        m3uUrl = doc.getString("m3uUrl").orEmpty(),
                        epgUrl = doc.getString("epgUrl").orEmpty(),
                        serverUrl = doc.getString("serverUrl").orEmpty(),
                        username = doc.getString("username").orEmpty(),
                        password = doc.getString("password").orEmpty(),
                        isPinProtected = doc.getBoolean("isPinProtected") ?: false,
                        isDefault = doc.getBoolean("isDefault") ?: false
                    )
                }

                _startupState.value = AppStartupState.Ready(
                    credentials = credentials,
                    licenseStatus = status,
                    expiresAt = expiresAt,
                    parentalPin = parentalPin,
                    playlists = playlists
                )
            } catch (_: Exception) {
                // Fallback hors-ligne sur la période d'essai locale
                _startupState.value = AppStartupState.Ready(
                    credentials = credentials,
                    licenseStatus = LicenseStatus.TRIAL_7_DAYS,
                    expiresAt = "Mode hors-ligne",
                    parentalPin = "0000",
                    playlists = emptyList()
                )
            }
        }
    }
}`,
  },
  {
    id: 'github-actions-apk',
    path: '.github/workflows/build-apk.yml',
    name: 'build-apk.yml (CI APK)',
    language: 'text',
    category: 'Configuration',
    summary: 'Workflow GitHub Actions prêt à l’emploi qui compile et publie automatiquement le fichier app-debug.apk téléchargeable sans installer Android Studio.',
    content: `name: Build Diamond+ Android APK

on:
  push:
    branches: [ main ]
    tags: [ 'v*' ]
  workflow_dispatch:

permissions:
  contents: write

jobs:
  build-apk:
    runs-on: ubuntu-latest
    defaults:
      run:
        working-directory: android-tv-app

    steps:
      - name: Checkout repository
        uses: actions/checkout@v5

      - name: Setup JDK 17
        uses: actions/setup-java@v5
        with:
          distribution: temurin
          java-version: 17

      - name: Setup Gradle
        uses: gradle/actions/setup-gradle@v6
        with:
          gradle-version: 8.13

      - name: Compile Debug APK (prêt à installer sur Android & Android TV)
        run: |
          gradle assembleDebug --stacktrace
          cp app/build/outputs/apk/debug/app-debug.apk app/build/outputs/apk/debug/DiamondPlus-v2.6.1.apk

      - name: Upload DiamondPlus APK Artifact
        uses: actions/upload-artifact@v6
        with:
          name: DiamondPlus-v2.6.1-debug-apk
          path: android-tv-app/app/build/outputs/apk/debug/DiamondPlus-v2.6.1.apk`,
  },
];

