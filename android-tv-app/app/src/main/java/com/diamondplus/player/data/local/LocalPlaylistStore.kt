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
    val favoriteSportsTeams: Set<String> = emptySet(),
    val favoriteSportsLeagues: Set<String> = emptySet(),
    val favoriteClub: SavedFavoriteClub? = null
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
        val FAVORITE_SPORTS_TEAMS = stringPreferencesKey("favorite_sports_teams_json")
        val FAVORITE_SPORTS_LEAGUES = stringPreferencesKey("favorite_sports_leagues_json")
        val FAVORITE_CLUB = stringPreferencesKey("favorite_club_json")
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
            favoriteSportsTeams = favSportsTeams,
            favoriteSportsLeagues = favSportsLeagues,
            favoriteClub = favClub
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
            prefs[Keys.FAVORITE_SPORTS_TEAMS] = gson.toJson(settings.favoriteSportsTeams)
            prefs[Keys.FAVORITE_SPORTS_LEAGUES] = gson.toJson(settings.favoriteSportsLeagues)
            prefs[Keys.FAVORITE_CLUB] = if (settings.favoriteClub != null) gson.toJson(settings.favoriteClub) else ""
        }
    }
}
