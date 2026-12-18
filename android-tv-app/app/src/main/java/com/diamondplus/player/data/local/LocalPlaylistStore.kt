package com.diamondplus.player.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

private val Context.playerPrefsDataStore by preferencesDataStore(name = "diamond_player_prefs_v3")

data class SavedPlaylistConfig(
    val id: String,
    val name: String,
    val type: String, // "m3u" or "xtream"
    val m3uUrl: String = "",
    val epgUrl: String = "",
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val isActive: Boolean = false
)

data class SavedFavoriteClub(
    val teamId: String,
    val name: String,
    val shortName: String = "",
    val logoUrl: String = "",
    val espnSportPath: String = "soccer/eng.1",
    val leagueName: String = "",
    val sportType: String = "FOOTBALL" // FOOTBALL, NBA, US_PRO
)

val DEFAULT_BOTTOM_BAR_ITEMS = listOf("live_tv", "movies", "series", "sports", "multi_screen", "recordings", "downloads")

data class PlayerLocalSettings(
    val playlists: List<SavedPlaylistConfig> = emptyList(),
    val autoLoadPlaylist: Boolean = true,
    val language: String = "English",
    val parentalEnabled: Boolean = false,
    val parentalPin: String = "0000",
    val epgTimeOffsetHours: Int = 0, // -12 to +12
    val preferredStreamFormat: String = "",
    val preferredDecoder: String = "auto", // "auto", "hw", "sw"
    val tmdbApiKey: String = "",
    val tmdbMetadataEnabled: Boolean = true,
    val hiddenCategories: Set<String> = emptySet(),
    val lockedCategories: Set<String> = emptySet(),
    val favoriteChannelIds: Set<String> = emptySet(),
    val recentChannelIds: List<String> = emptyList(),
    val favoriteVodIds: Set<String> = emptySet(),
    val recentVodIds: List<String> = emptyList(),
    val watchProgressMs: Map<String, Long> = emptyMap(),
    val showRecentlyWatching: Boolean = true,
    val showFavoritesPinned: Boolean = true,
    val cachedPlaylistSignature: String = "",
    val lastCatalogSyncEpochMs: Long = 0L,
    val lastRemoteCacheClearedAt: String = "",
    val favoriteSportsTeams: Set<String> = emptySet(),
    val favoriteSportsLeagues: Set<String> = emptySet(),
    val favoriteClub: SavedFavoriteClub? = null,
    // Appearance settings
    val appThemeId: String = "diamond_neon",
    val visualProfile: String = "auto", // "auto", "full", "balanced", "minimal"
    val fontFamilyChoice: String = "theme", // "theme", "sans", "serif", "mono"
    val fontWeightChoice: String = "regular", // "light", "regular", "bold"
    val textSizeScale: Int = 100, // 85..125
    val postersOnly: Boolean = false,
    val bottomBarItems: List<String> = DEFAULT_BOTTOM_BAR_ITEMS,
    // Recordings settings
    val recordingFolderMode: String = "app_storage", // "app_storage", "internal_storage", "network_folder", "saf_tree"
    val recordingCustomTreeUri: String = "",
    val recordingCustomFolderLabel: String = "",
    val recordingNetworkHost: String = "",
    val recordingNetworkShare: String = "",
    val recordingNetworkUser: String = "",
    val recordingNetworkPass: String = "",
    val exactRecordingAlarms: Boolean = true,
    val wifiOnlyRecordings: Boolean = false,
    val recordingPaddingMinutes: Int = 0, // 0, 2, 5, 10, 15
    val recordingQuality: String = "original", // "original", "1080p", "720p", "480p"
    // Connections settings
    val cloudSyncEnabled: Boolean = true,
    val tvRemoteEnabled: Boolean = true,
    val traktUsername: String = "",
    val openSubtitlesUsername: String = "",
    val openSubtitlesApiKey: String = "",
    // General settings
    val timeFormat: String = "auto", // "auto", "24h", "12h"
    val httpProxyHost: String = "",
    val httpProxyScope: String = "playlists", // "playlists", "all"
    val dnsOverHttps: String = "off", // "off", "cloudflare", "google", "quad9", "adguard"
    val mobileDataWarning: Boolean = true,
    val mobileDataQuality: String = "auto", // "auto", "1080p", "720p", "480p", "lowest"
    val backgroundRefreshMobileData: Boolean = false,
    // Live TV settings
    val liveTvLayout: String = "tv_guide", // "tv_guide", "channel_list"
    val programArtwork: Boolean = true,
    val programArtworkBackgrounds: Boolean = true,
    val groupChannelVersions: Boolean = false,
    val showVersionCount: Boolean = true,
    val channelQualityTags: Boolean = true,
    val playLastChannelOnStart: String = "off", // "off", "live_tv", "fullscreen"
    val resumeLastChannel: Boolean = true,
    val backupStreamsEnabled: Boolean = true,
    val guideTimeShiftMinutes: Int = 0, // -720..+720 in 15m steps
    val futureGuideDays: Int = 2, // 1, 2, 3, 5, 7
    val defaultLiveCategory: String = "last_used", // "last_used", "ALL", "FAV", "RECENT"
    val categorySortOrder: String = "provider", // "provider", "az", "za", "most_items"
    val reminderLeadMinutes: Int = 5, // 0, 5, 10, 15, 30
    val reminderDueAction: String = "notify" // "notify", "switch"
)

@Singleton
class LocalPlaylistStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val gson = Gson()

    private object Keys {
        val PLAYLISTS_JSON = stringPreferencesKey("saved_playlists_json")
        val AUTO_LOAD = booleanPreferencesKey("auto_load_playlist")
        val LANGUAGE = stringPreferencesKey("app_language_v2")
        val PARENTAL_ENABLED = booleanPreferencesKey("parental_enabled")
        val PARENTAL_PIN = stringPreferencesKey("parental_pin")
        val EPG_TIME_SHIFT = intPreferencesKey("epg_time_shift_hours")
        val PREFERRED_STREAM_FORMAT = stringPreferencesKey("preferred_stream_format")
        val PREFERRED_DECODER = stringPreferencesKey("preferred_decoder")
        val TMDB_API_KEY = stringPreferencesKey("tmdb_api_key")
        val TMDB_METADATA_ENABLED = booleanPreferencesKey("tmdb_metadata_enabled")
        val HIDDEN_CATS = stringPreferencesKey("hidden_categories_json")
        val LOCKED_CATS = stringPreferencesKey("locked_categories_json")
        val FAVORITES = stringPreferencesKey("favorite_channels_json")
        val RECENTS = stringPreferencesKey("recent_channels_json")
        val FAVORITE_VOD = stringPreferencesKey("favorite_vod_json")
        val RECENT_VOD = stringPreferencesKey("recent_vod_json")
        val WATCH_PROGRESS = stringPreferencesKey("watch_progress_ms_json")
        val SHOW_RECENT = booleanPreferencesKey("show_recently_watching")
        val SHOW_FAV_PINNED = booleanPreferencesKey("show_favorites_pinned")
        val CACHED_PLAYLIST_SIG = stringPreferencesKey("cached_playlist_signature")
        val LAST_CATALOG_SYNC_MS = stringPreferencesKey("last_catalog_sync_epoch_ms")
        val LAST_REMOTE_CACHE_CLEARED_AT = stringPreferencesKey("last_remote_cache_cleared_at")
        val FAVORITE_SPORTS_TEAMS = stringPreferencesKey("favorite_sports_teams_json")
        val FAVORITE_SPORTS_LEAGUES = stringPreferencesKey("favorite_sports_leagues_json")
        val FAVORITE_CLUB = stringPreferencesKey("favorite_club_json")
        // Appearance
        val APP_THEME_ID = stringPreferencesKey("app_theme_id")
        val VISUAL_PROFILE = stringPreferencesKey("visual_profile")
        val FONT_FAMILY_CHOICE = stringPreferencesKey("font_family_choice")
        val FONT_WEIGHT_CHOICE = stringPreferencesKey("font_weight_choice")
        val TEXT_SIZE_SCALE = intPreferencesKey("text_size_scale")
        val POSTERS_ONLY = booleanPreferencesKey("posters_only")
        val BOTTOM_BAR_ITEMS = stringPreferencesKey("bottom_bar_items_json")
        // Recordings
        val RECORDING_FOLDER_MODE = stringPreferencesKey("recording_folder_mode")
        val RECORDING_CUSTOM_TREE_URI = stringPreferencesKey("recording_custom_tree_uri")
        val RECORDING_CUSTOM_FOLDER_LABEL = stringPreferencesKey("recording_custom_folder_label")
        val RECORDING_NETWORK_HOST = stringPreferencesKey("recording_network_host")
        val RECORDING_NETWORK_SHARE = stringPreferencesKey("recording_network_share")
        val RECORDING_NETWORK_USER = stringPreferencesKey("recording_network_user")
        val RECORDING_NETWORK_PASS = stringPreferencesKey("recording_network_pass")
        val EXACT_RECORDING_ALARMS = booleanPreferencesKey("exact_recording_alarms")
        val WIFI_ONLY_RECORDINGS = booleanPreferencesKey("wifi_only_recordings")
        val RECORDING_PADDING_MIN = intPreferencesKey("recording_padding_minutes")
        val RECORDING_QUALITY = stringPreferencesKey("recording_quality")
        // Connections
        val CLOUD_SYNC_ENABLED = booleanPreferencesKey("cloud_sync_enabled")
        val TV_REMOTE_ENABLED = booleanPreferencesKey("tv_remote_enabled")
        val TRAKT_USERNAME = stringPreferencesKey("trakt_username")
        val OPENSUBTITLES_USERNAME = stringPreferencesKey("opensubtitles_username")
        val OPENSUBTITLES_API_KEY = stringPreferencesKey("opensubtitles_api_key")
        // General
        val TIME_FORMAT = stringPreferencesKey("time_format")
        val HTTP_PROXY_HOST = stringPreferencesKey("http_proxy_host")
        val HTTP_PROXY_SCOPE = stringPreferencesKey("http_proxy_scope")
        val DNS_OVER_HTTPS = stringPreferencesKey("dns_over_https")
        val MOBILE_DATA_WARNING = booleanPreferencesKey("mobile_data_warning")
        val MOBILE_DATA_QUALITY = stringPreferencesKey("mobile_data_quality")
        val BG_REFRESH_MOBILE_DATA = booleanPreferencesKey("bg_refresh_mobile_data")
        // Live TV
        val LIVE_TV_LAYOUT = stringPreferencesKey("live_tv_layout")
        val PROGRAM_ARTWORK = booleanPreferencesKey("program_artwork")
        val PROGRAM_ARTWORK_BG = booleanPreferencesKey("program_artwork_backgrounds")
        val GROUP_CHANNEL_VERSIONS = booleanPreferencesKey("group_channel_versions_v2")
        val SHOW_VERSION_COUNT = booleanPreferencesKey("show_version_count")
        val CHANNEL_QUALITY_TAGS = booleanPreferencesKey("channel_quality_tags")
        val PLAY_LAST_CHANNEL_START = stringPreferencesKey("play_last_channel_on_start")
        val RESUME_LAST_CHANNEL = booleanPreferencesKey("resume_last_channel")
        val BACKUP_STREAMS_ENABLED = booleanPreferencesKey("backup_streams_enabled")
        val GUIDE_TIME_SHIFT_MIN = intPreferencesKey("guide_time_shift_minutes")
        val FUTURE_GUIDE_DAYS = intPreferencesKey("future_guide_days")
        val DEFAULT_LIVE_CATEGORY = stringPreferencesKey("default_live_category")
        val CATEGORY_SORT_ORDER = stringPreferencesKey("category_sort_order")
        val REMINDER_LEAD_MIN = intPreferencesKey("reminder_lead_minutes")
        val REMINDER_DUE_ACTION = stringPreferencesKey("reminder_due_action")
    }

    suspend fun loadSettings(): PlayerLocalSettings {
        val prefs = context.playerPrefsDataStore.data.first()
        val playlists: List<SavedPlaylistConfig> = runCatching {
            val raw = prefs[Keys.PLAYLISTS_JSON] ?: "[]"
            val type = object : TypeToken<List<SavedPlaylistConfig>>() {}.type
            gson.fromJson<List<SavedPlaylistConfig>>(raw, type) ?: emptyList()
        }.getOrDefault(emptyList())

        val hidden: Set<String> = runCatching {
            val raw = prefs[Keys.HIDDEN_CATS] ?: "[]"
            val type = object : TypeToken<Set<String>>() {}.type
            gson.fromJson<Set<String>>(raw, type) ?: emptySet()
        }.getOrDefault(emptySet())

        val locked: Set<String> = runCatching {
            val raw = prefs[Keys.LOCKED_CATS] ?: "[]"
            val type = object : TypeToken<Set<String>>() {}.type
            gson.fromJson<Set<String>>(raw, type) ?: emptySet()
        }.getOrDefault(emptySet())

        val favs: Set<String> = runCatching {
            val raw = prefs[Keys.FAVORITES] ?: "[]"
            val type = object : TypeToken<Set<String>>() {}.type
            gson.fromJson<Set<String>>(raw, type) ?: emptySet()
        }.getOrDefault(emptySet())

        val recents: List<String> = runCatching {
            val raw = prefs[Keys.RECENTS] ?: "[]"
            val type = object : TypeToken<List<String>>() {}.type
            gson.fromJson<List<String>>(raw, type) ?: emptyList()
        }.getOrDefault(emptyList())

        val favVod: Set<String> = runCatching {
            val raw = prefs[Keys.FAVORITE_VOD] ?: "[]"
            val type = object : TypeToken<Set<String>>() {}.type
            gson.fromJson<Set<String>>(raw, type) ?: emptySet()
        }.getOrDefault(emptySet())

        val recentVod: List<String> = runCatching {
            val raw = prefs[Keys.RECENT_VOD] ?: "[]"
            val type = object : TypeToken<List<String>>() {}.type
            gson.fromJson<List<String>>(raw, type) ?: emptyList()
        }.getOrDefault(emptyList())

        val progressMap: Map<String, Long> = runCatching {
            val raw = prefs[Keys.WATCH_PROGRESS] ?: "{}"
            val type = object : TypeToken<Map<String, Long>>() {}.type
            gson.fromJson<Map<String, Long>>(raw, type) ?: emptyMap()
        }.getOrDefault(emptyMap())

        val favSportsTeams: Set<String> = runCatching {
            val raw = prefs[Keys.FAVORITE_SPORTS_TEAMS] ?: "[]"
            val type = object : TypeToken<Set<String>>() {}.type
            gson.fromJson<Set<String>>(raw, type) ?: emptySet()
        }.getOrDefault(emptySet())

        val favSportsLeagues: Set<String> = runCatching {
            val raw = prefs[Keys.FAVORITE_SPORTS_LEAGUES] ?: "[]"
            val type = object : TypeToken<Set<String>>() {}.type
            gson.fromJson<Set<String>>(raw, type) ?: emptySet()
        }.getOrDefault(emptySet())

        val favClub: SavedFavoriteClub? = runCatching {
            val raw = prefs[Keys.FAVORITE_CLUB]?.trim().orEmpty()
            if (raw.isBlank()) null else gson.fromJson(raw, SavedFavoriteClub::class.java)
        }.getOrNull()

        val bottomBar: List<String> = runCatching {
            val raw = prefs[Keys.BOTTOM_BAR_ITEMS]
            if (raw.isNullOrBlank()) DEFAULT_BOTTOM_BAR_ITEMS
            else {
                val type = object : TypeToken<List<String>>() {}.type
                (gson.fromJson<List<String>>(raw, type) ?: DEFAULT_BOTTOM_BAR_ITEMS)
                    .ifEmpty { DEFAULT_BOTTOM_BAR_ITEMS }
            }
        }.getOrDefault(DEFAULT_BOTTOM_BAR_ITEMS)

        return PlayerLocalSettings(
            playlists = playlists,
            autoLoadPlaylist = prefs[Keys.AUTO_LOAD] ?: true,
            language = prefs[Keys.LANGUAGE] ?: "English",
            parentalEnabled = prefs[Keys.PARENTAL_ENABLED] ?: false,
            parentalPin = prefs[Keys.PARENTAL_PIN] ?: "0000",
            epgTimeOffsetHours = (prefs[Keys.EPG_TIME_SHIFT] ?: 0).coerceIn(-12, 12),
            preferredStreamFormat = prefs[Keys.PREFERRED_STREAM_FORMAT] ?: "",
            preferredDecoder = prefs[Keys.PREFERRED_DECODER] ?: "auto",
            tmdbApiKey = prefs[Keys.TMDB_API_KEY] ?: "",
            tmdbMetadataEnabled = prefs[Keys.TMDB_METADATA_ENABLED] ?: true,
            hiddenCategories = hidden,
            lockedCategories = locked,
            favoriteChannelIds = favs,
            recentChannelIds = recents,
            favoriteVodIds = favVod,
            recentVodIds = recentVod,
            watchProgressMs = progressMap,
            showRecentlyWatching = prefs[Keys.SHOW_RECENT] ?: true,
            showFavoritesPinned = prefs[Keys.SHOW_FAV_PINNED] ?: true,
            cachedPlaylistSignature = prefs[Keys.CACHED_PLAYLIST_SIG] ?: "",
            lastCatalogSyncEpochMs = prefs[Keys.LAST_CATALOG_SYNC_MS]?.toLongOrNull() ?: 0L,
            lastRemoteCacheClearedAt = prefs[Keys.LAST_REMOTE_CACHE_CLEARED_AT] ?: "",
            favoriteSportsTeams = favSportsTeams,
            favoriteSportsLeagues = favSportsLeagues,
            favoriteClub = favClub,
            appThemeId = prefs[Keys.APP_THEME_ID] ?: "diamond_neon",
            visualProfile = prefs[Keys.VISUAL_PROFILE] ?: "auto",
            fontFamilyChoice = prefs[Keys.FONT_FAMILY_CHOICE] ?: "theme",
            fontWeightChoice = prefs[Keys.FONT_WEIGHT_CHOICE] ?: "regular",
            textSizeScale = (prefs[Keys.TEXT_SIZE_SCALE] ?: 100).coerceIn(85, 125),
            postersOnly = prefs[Keys.POSTERS_ONLY] ?: false,
            bottomBarItems = bottomBar,
            recordingFolderMode = prefs[Keys.RECORDING_FOLDER_MODE] ?: "app_storage",
            recordingCustomTreeUri = prefs[Keys.RECORDING_CUSTOM_TREE_URI] ?: "",
            recordingCustomFolderLabel = prefs[Keys.RECORDING_CUSTOM_FOLDER_LABEL] ?: "",
            recordingNetworkHost = prefs[Keys.RECORDING_NETWORK_HOST] ?: "",
            recordingNetworkShare = prefs[Keys.RECORDING_NETWORK_SHARE] ?: "",
            recordingNetworkUser = prefs[Keys.RECORDING_NETWORK_USER] ?: "",
            recordingNetworkPass = prefs[Keys.RECORDING_NETWORK_PASS] ?: "",
            exactRecordingAlarms = prefs[Keys.EXACT_RECORDING_ALARMS] ?: true,
            wifiOnlyRecordings = prefs[Keys.WIFI_ONLY_RECORDINGS] ?: false,
            recordingPaddingMinutes = (prefs[Keys.RECORDING_PADDING_MIN] ?: 0).coerceIn(0, 30),
            recordingQuality = prefs[Keys.RECORDING_QUALITY] ?: "original",
            cloudSyncEnabled = prefs[Keys.CLOUD_SYNC_ENABLED] ?: true,
            tvRemoteEnabled = prefs[Keys.TV_REMOTE_ENABLED] ?: true,
            traktUsername = prefs[Keys.TRAKT_USERNAME] ?: "",
            openSubtitlesUsername = prefs[Keys.OPENSUBTITLES_USERNAME] ?: "",
            openSubtitlesApiKey = prefs[Keys.OPENSUBTITLES_API_KEY] ?: "",
            timeFormat = prefs[Keys.TIME_FORMAT] ?: "auto",
            httpProxyHost = prefs[Keys.HTTP_PROXY_HOST] ?: "",
            httpProxyScope = prefs[Keys.HTTP_PROXY_SCOPE] ?: "playlists",
            dnsOverHttps = prefs[Keys.DNS_OVER_HTTPS] ?: "off",
            mobileDataWarning = prefs[Keys.MOBILE_DATA_WARNING] ?: true,
            mobileDataQuality = prefs[Keys.MOBILE_DATA_QUALITY] ?: "auto",
            backgroundRefreshMobileData = prefs[Keys.BG_REFRESH_MOBILE_DATA] ?: false,
            liveTvLayout = prefs[Keys.LIVE_TV_LAYOUT] ?: "tv_guide",
            programArtwork = prefs[Keys.PROGRAM_ARTWORK] ?: true,
            programArtworkBackgrounds = prefs[Keys.PROGRAM_ARTWORK_BG] ?: true,
            groupChannelVersions = prefs[Keys.GROUP_CHANNEL_VERSIONS] ?: false,
            showVersionCount = prefs[Keys.SHOW_VERSION_COUNT] ?: true,
            channelQualityTags = prefs[Keys.CHANNEL_QUALITY_TAGS] ?: true,
            playLastChannelOnStart = prefs[Keys.PLAY_LAST_CHANNEL_START] ?: "off",
            resumeLastChannel = prefs[Keys.RESUME_LAST_CHANNEL] ?: true,
            backupStreamsEnabled = prefs[Keys.BACKUP_STREAMS_ENABLED] ?: true,
            guideTimeShiftMinutes = (prefs[Keys.GUIDE_TIME_SHIFT_MIN] ?: ((prefs[Keys.EPG_TIME_SHIFT] ?: 0) * 60)).coerceIn(-720, 720),
            futureGuideDays = (prefs[Keys.FUTURE_GUIDE_DAYS] ?: 2).coerceIn(1, 7),
            defaultLiveCategory = prefs[Keys.DEFAULT_LIVE_CATEGORY] ?: "last_used",
            categorySortOrder = prefs[Keys.CATEGORY_SORT_ORDER] ?: "provider",
            reminderLeadMinutes = (prefs[Keys.REMINDER_LEAD_MIN] ?: 5).coerceIn(0, 60),
            reminderDueAction = prefs[Keys.REMINDER_DUE_ACTION] ?: "notify"
        )
    }

    suspend fun saveSettings(settings: PlayerLocalSettings) {
        context.playerPrefsDataStore.edit { prefs ->
            prefs[Keys.PLAYLISTS_JSON] = gson.toJson(settings.playlists)
            prefs[Keys.AUTO_LOAD] = settings.autoLoadPlaylist
            prefs[Keys.LANGUAGE] = settings.language
            prefs[Keys.PARENTAL_ENABLED] = settings.parentalEnabled
            prefs[Keys.PARENTAL_PIN] = settings.parentalPin
            prefs[Keys.EPG_TIME_SHIFT] = settings.epgTimeOffsetHours.coerceIn(-12, 12)
            prefs[Keys.PREFERRED_STREAM_FORMAT] = settings.preferredStreamFormat
            prefs[Keys.PREFERRED_DECODER] = settings.preferredDecoder
            prefs[Keys.TMDB_API_KEY] = settings.tmdbApiKey
            prefs[Keys.TMDB_METADATA_ENABLED] = settings.tmdbMetadataEnabled
            prefs[Keys.HIDDEN_CATS] = gson.toJson(settings.hiddenCategories)
            prefs[Keys.LOCKED_CATS] = gson.toJson(settings.lockedCategories)
            prefs[Keys.FAVORITES] = gson.toJson(settings.favoriteChannelIds)
            prefs[Keys.RECENTS] = gson.toJson(settings.recentChannelIds)
            prefs[Keys.FAVORITE_VOD] = gson.toJson(settings.favoriteVodIds)
            prefs[Keys.RECENT_VOD] = gson.toJson(settings.recentVodIds)
            prefs[Keys.WATCH_PROGRESS] = gson.toJson(settings.watchProgressMs)
            prefs[Keys.SHOW_RECENT] = settings.showRecentlyWatching
            prefs[Keys.SHOW_FAV_PINNED] = settings.showFavoritesPinned
            prefs[Keys.CACHED_PLAYLIST_SIG] = settings.cachedPlaylistSignature
            prefs[Keys.LAST_CATALOG_SYNC_MS] = settings.lastCatalogSyncEpochMs.toString()
            prefs[Keys.LAST_REMOTE_CACHE_CLEARED_AT] = settings.lastRemoteCacheClearedAt
            prefs[Keys.FAVORITE_SPORTS_TEAMS] = gson.toJson(settings.favoriteSportsTeams)
            prefs[Keys.FAVORITE_SPORTS_LEAGUES] = gson.toJson(settings.favoriteSportsLeagues)
            prefs[Keys.FAVORITE_CLUB] = if (settings.favoriteClub != null) gson.toJson(settings.favoriteClub) else ""
            // Appearance
            prefs[Keys.APP_THEME_ID] = settings.appThemeId
            prefs[Keys.VISUAL_PROFILE] = settings.visualProfile
            prefs[Keys.FONT_FAMILY_CHOICE] = settings.fontFamilyChoice
            prefs[Keys.FONT_WEIGHT_CHOICE] = settings.fontWeightChoice
            prefs[Keys.TEXT_SIZE_SCALE] = settings.textSizeScale.coerceIn(85, 125)
            prefs[Keys.POSTERS_ONLY] = settings.postersOnly
            prefs[Keys.BOTTOM_BAR_ITEMS] = gson.toJson(settings.bottomBarItems)
            // Recordings
            prefs[Keys.RECORDING_FOLDER_MODE] = settings.recordingFolderMode
            prefs[Keys.RECORDING_CUSTOM_TREE_URI] = settings.recordingCustomTreeUri
            prefs[Keys.RECORDING_CUSTOM_FOLDER_LABEL] = settings.recordingCustomFolderLabel
            prefs[Keys.RECORDING_NETWORK_HOST] = settings.recordingNetworkHost
            prefs[Keys.RECORDING_NETWORK_SHARE] = settings.recordingNetworkShare
            prefs[Keys.RECORDING_NETWORK_USER] = settings.recordingNetworkUser
            prefs[Keys.RECORDING_NETWORK_PASS] = settings.recordingNetworkPass
            prefs[Keys.EXACT_RECORDING_ALARMS] = settings.exactRecordingAlarms
            prefs[Keys.WIFI_ONLY_RECORDINGS] = settings.wifiOnlyRecordings
            prefs[Keys.RECORDING_PADDING_MIN] = settings.recordingPaddingMinutes.coerceIn(0, 30)
            prefs[Keys.RECORDING_QUALITY] = settings.recordingQuality
            // Connections
            prefs[Keys.CLOUD_SYNC_ENABLED] = settings.cloudSyncEnabled
            prefs[Keys.TV_REMOTE_ENABLED] = settings.tvRemoteEnabled
            prefs[Keys.TRAKT_USERNAME] = settings.traktUsername
            prefs[Keys.OPENSUBTITLES_USERNAME] = settings.openSubtitlesUsername
            prefs[Keys.OPENSUBTITLES_API_KEY] = settings.openSubtitlesApiKey
            // General
            prefs[Keys.TIME_FORMAT] = settings.timeFormat
            prefs[Keys.HTTP_PROXY_HOST] = settings.httpProxyHost
            prefs[Keys.HTTP_PROXY_SCOPE] = settings.httpProxyScope
            prefs[Keys.DNS_OVER_HTTPS] = settings.dnsOverHttps
            prefs[Keys.MOBILE_DATA_WARNING] = settings.mobileDataWarning
            prefs[Keys.MOBILE_DATA_QUALITY] = settings.mobileDataQuality
            prefs[Keys.BG_REFRESH_MOBILE_DATA] = settings.backgroundRefreshMobileData
            // Live TV
            prefs[Keys.LIVE_TV_LAYOUT] = settings.liveTvLayout
            prefs[Keys.PROGRAM_ARTWORK] = settings.programArtwork
            prefs[Keys.PROGRAM_ARTWORK_BG] = settings.programArtworkBackgrounds
            prefs[Keys.GROUP_CHANNEL_VERSIONS] = settings.groupChannelVersions
            prefs[Keys.SHOW_VERSION_COUNT] = settings.showVersionCount
            prefs[Keys.CHANNEL_QUALITY_TAGS] = settings.channelQualityTags
            prefs[Keys.PLAY_LAST_CHANNEL_START] = settings.playLastChannelOnStart
            prefs[Keys.RESUME_LAST_CHANNEL] = settings.resumeLastChannel
            prefs[Keys.BACKUP_STREAMS_ENABLED] = settings.backupStreamsEnabled
            prefs[Keys.GUIDE_TIME_SHIFT_MIN] = settings.guideTimeShiftMinutes.coerceIn(-720, 720)
            prefs[Keys.FUTURE_GUIDE_DAYS] = settings.futureGuideDays.coerceIn(1, 7)
            prefs[Keys.DEFAULT_LIVE_CATEGORY] = settings.defaultLiveCategory
            prefs[Keys.CATEGORY_SORT_ORDER] = settings.categorySortOrder
            prefs[Keys.REMINDER_LEAD_MIN] = settings.reminderLeadMinutes.coerceIn(0, 60)
            prefs[Keys.REMINDER_DUE_ACTION] = settings.reminderDueAction
        }
    }
}
