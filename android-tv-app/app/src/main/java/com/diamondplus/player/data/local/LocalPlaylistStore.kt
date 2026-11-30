package com.diamondplus.player.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

private val Context.playerPrefsDataStore by preferencesDataStore(name = "diamond_player_prefs_v2")

data class SavedPlaylistConfig(
    val id: String,
    val name: String,
    val type: String, // "m3u" or "xtream"
    val m3uUrl: String = "",
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val isActive: Boolean = false
)

data class PlayerLocalSettings(
    val playlists: List<SavedPlaylistConfig> = emptyList(),
    val autoLoadPlaylist: Boolean = true,
    val language: String = "Français",
    val parentalEnabled: Boolean = false,
    val parentalPin: String = "0000",
    val hiddenCategories: Set<String> = emptySet(),
    val favoriteChannelIds: Set<String> = emptySet(),
    val recentChannelIds: List<String> = emptyList()
)

@Singleton
class LocalPlaylistStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val gson = Gson()

    private object Keys {
        val PLAYLISTS_JSON = stringPreferencesKey("saved_playlists_json")
        val AUTO_LOAD = booleanPreferencesKey("auto_load_playlist")
        val LANGUAGE = stringPreferencesKey("app_language")
        val PARENTAL_ENABLED = booleanPreferencesKey("parental_enabled")
        val PARENTAL_PIN = stringPreferencesKey("parental_pin")
        val HIDDEN_CATS = stringPreferencesKey("hidden_categories_json")
        val FAVORITES = stringPreferencesKey("favorite_channels_json")
        val RECENTS = stringPreferencesKey("recent_channels_json")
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

        return PlayerLocalSettings(
            playlists = playlists,
            autoLoadPlaylist = prefs[Keys.AUTO_LOAD] ?: true,
            language = prefs[Keys.LANGUAGE] ?: "Français",
            parentalEnabled = prefs[Keys.PARENTAL_ENABLED] ?: false,
            parentalPin = prefs[Keys.PARENTAL_PIN] ?: "0000",
            hiddenCategories = hidden,
            favoriteChannelIds = favs,
            recentChannelIds = recents
        )
    }

    suspend fun saveSettings(settings: PlayerLocalSettings) {
        context.playerPrefsDataStore.edit { prefs ->
            prefs[Keys.PLAYLISTS_JSON] = gson.toJson(settings.playlists)
            prefs[Keys.AUTO_LOAD] = settings.autoLoadPlaylist
            prefs[Keys.LANGUAGE] = settings.language
            prefs[Keys.PARENTAL_ENABLED] = settings.parentalEnabled
            prefs[Keys.PARENTAL_PIN] = settings.parentalPin
            prefs[Keys.HIDDEN_CATS] = gson.toJson(settings.hiddenCategories)
            prefs[Keys.FAVORITES] = gson.toJson(settings.favoriteChannelIds)
            prefs[Keys.RECENTS] = gson.toJson(settings.recentChannelIds)
        }
    }
}
