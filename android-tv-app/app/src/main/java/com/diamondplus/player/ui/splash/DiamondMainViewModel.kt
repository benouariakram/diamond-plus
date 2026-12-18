package com.diamondplus.player.ui.splash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diamondplus.player.core.identity.DeviceCredentials
import com.diamondplus.player.core.identity.DeviceIdentityManager
import com.diamondplus.player.data.local.SavedPlaylistConfig
import com.diamondplus.player.data.remote.CloudSyncResult
import com.diamondplus.player.data.remote.CloudUserState
import com.diamondplus.player.data.remote.DiamondCloudSyncService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class LicenseStatus {
    TRIAL_7_DAYS, ACTIVE_YEARLY, ACTIVE_LIFETIME, EXPIRED
}

sealed interface AppStartupState {
    data object Loading : AppStartupState
    data class Expired(val credentials: DeviceCredentials, val activationUrl: String) : AppStartupState
    data class Ready(
        val credentials: DeviceCredentials,
        val licenseStatus: LicenseStatus,
        val expiresAt: String,
        val parentalPin: String,
        val playlists: List<SavedPlaylistConfig>,
        val cloudSynced: Boolean = false,
        val syncMessage: String = ""
    ) : AppStartupState
}

@HiltViewModel
class DiamondMainViewModel @Inject constructor(
    private val identityManager: DeviceIdentityManager,
    private val cloudSyncService: DiamondCloudSyncService
) : ViewModel() {

    private val _startupState = MutableStateFlow<AppStartupState>(AppStartupState.Loading)
    val startupState: StateFlow<AppStartupState> = _startupState.asStateFlow()

    init {
        syncDeviceWithBackend()
    }

    suspend fun syncNow(): Pair<DeviceCredentials, CloudSyncResult> {
        val credentials = identityManager.getOrCreateCredentials()
        val sync = cloudSyncService.fetchDeviceSync(credentials)

        val isDateExpired = runCatching {
            val raw = sync.expiresAt.trim()
            if (sync.licenseStatus == LicenseStatus.ACTIVE_LIFETIME) {
                false
            } else if (raw.contains("T")) {
                java.time.Instant.parse(raw).toEpochMilli() <= System.currentTimeMillis()
            } else {
                false
            }
        }.getOrDefault(false)

        if (sync.synced && (sync.licenseStatus == LicenseStatus.EXPIRED || isDateExpired)) {
            _startupState.value = AppStartupState.Expired(
                credentials = credentials,
                activationUrl = "${DiamondCloudSyncService.WEB_PORTAL_URL}?mac=${credentials.macAddress}&key=${credentials.deviceKey}"
            )
        } else {
            _startupState.value = AppStartupState.Ready(
                credentials = credentials,
                licenseStatus = if (sync.synced) sync.licenseStatus else LicenseStatus.TRIAL_7_DAYS,
                expiresAt = if (sync.synced) sync.expiresAt else "15-Day Trial",
                parentalPin = if (sync.synced) sync.parentalPin else "0000",
                playlists = sync.playlists,
                cloudSynced = sync.synced,
                syncMessage = sync.statusNote
            )
        }
        return credentials to sync
    }

    fun syncDeviceWithBackend() {
        viewModelScope.launch {
            syncNow()
        }
    }

    suspend fun pushPlaylistsToCloud(playlists: List<SavedPlaylistConfig>): Boolean {
        val credentials = identityManager.getOrCreateCredentials()
        return cloudSyncService.pushPlaylistsToCloud(credentials, playlists)
    }

    suspend fun pushUserStateToCloud(userState: CloudUserState): Boolean {
        val credentials = identityManager.getOrCreateCredentials()
        return cloudSyncService.pushUserStateToCloud(credentials, userState)
    }

    suspend fun pushRemoteSettingsToCloud(
        parentalEnabled: Boolean? = null,
        parentalPin: String? = null,
        theme: String? = null,
        language: String? = null,
        streamFormat: String? = null,
        playerEngine: String? = null,
        cacheClearedAt: String? = null
    ): Boolean {
        val credentials = identityManager.getOrCreateCredentials()
        return cloudSyncService.pushRemoteSettingsToCloud(
            credentials = credentials,
            parentalEnabled = parentalEnabled,
            parentalPin = parentalPin,
            theme = theme,
            language = language,
            streamFormat = streamFormat,
            playerEngine = playerEngine,
            cacheClearedAt = cacheClearedAt
        )
    }
}
