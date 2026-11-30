package com.diamondplus.player.core.identity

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
    val macAddress: String,
    val deviceKey: String,
    val documentId: String
)

@Singleton
class DeviceIdentityManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val VIRTUAL_MAC = stringPreferencesKey("virtual_mac_address")
        val DEVICE_KEY = stringPreferencesKey("device_pairing_key")
    }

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
        ) ?: "diamond_fallback_${System.currentTimeMillis()}"

        val digest = MessageDigest.getInstance("SHA-256")
            .digest("DIAMOND_PLUS_V1:$androidId".toByteArray(Charsets.UTF_8))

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
        return (100000 + secureRandom.nextInt(900000)).toString()
    }
}
