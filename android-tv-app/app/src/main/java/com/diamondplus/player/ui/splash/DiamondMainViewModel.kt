package com.diamondplus.player.ui.splash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diamondplus.player.core.di.OptionalFirestore
import com.diamondplus.player.core.identity.DeviceCredentials
import com.diamondplus.player.core.identity.DeviceIdentityManager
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
    private val optionalFirestore: OptionalFirestore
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
            val db = optionalFirestore.instance
            if (db == null) {
                _startupState.value = AppStartupState.Ready(
                    credentials = credentials,
                    licenseStatus = LicenseStatus.TRIAL_7_DAYS,
                    expiresAt = "Essai 7 jours",
                    parentalPin = "0000",
                    playlists = emptyList()
                )
                return@launch
            }
            try {
                val deviceRef = db.collection("devices").document(credentials.documentId)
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
                        activationUrl = "https://diamondplus.app/activate?mac=${credentials.macAddress}"
                    )
                    return@launch
                }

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
}
