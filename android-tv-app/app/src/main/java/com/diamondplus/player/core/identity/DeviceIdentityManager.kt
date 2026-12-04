package com.diamondplus.player.core.identity

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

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

    /**
     * Generates a 100% deterministic, hardware-bound MAC Address and 6-digit Device Key.
     * Even if the client uninstalls the application and reinstalls it later, `getStableHardwareSeed()`
     * returns the exact same device identifier (`Settings.Secure.ANDROID_ID` + hardware eth0/board seed),
     * producing the exact same MAC address and 6-digit Device Key so all cloud playlists and
     * license activations are automatically recovered on reinstall.
     */
    suspend fun getOrCreateCredentials(): DeviceCredentials {
        val stableSeed = getStableHardwareSeed()
        val fixedEth0Mac = resolveStaticEth0MacAddress()
        val deterministicMac = fixedEth0Mac ?: generateDeterministicVirtualMac(stableSeed)
        val deterministicKey = generateDeterministicSixDigitKey("$stableSeed:$deterministicMac")

        val prefs = context.identityDataStore.data.first()
        val storedMac = prefs[Keys.VIRTUAL_MAC]
        val storedKey = prefs[Keys.DEVICE_KEY]

        if (storedMac != deterministicMac || storedKey != deterministicKey) {
            context.identityDataStore.edit { mutablePrefs ->
                mutablePrefs[Keys.VIRTUAL_MAC] = deterministicMac
                mutablePrefs[Keys.DEVICE_KEY] = deterministicKey
            }
        }

        return DeviceCredentials(
            macAddress = deterministicMac,
            deviceKey = deterministicKey,
            documentId = deterministicMac.replace(":", "_")
        )
    }

    /**
     * Reads only the fixed physical Ethernet MAC (`/sys/class/net/eth0/address`) if permanently
     * exposed by the Android TV box kernel. Avoids volatile/randomized Wi-Fi interfaces so the MAC
     * never changes between Wi-Fi/Ethernet switches or app reinstalls.
     */
    private fun resolveStaticEth0MacAddress(): String? {
        val macRegex = Regex("^([0-9A-F]{2}:){5}[0-9A-F]{2}$")
        val invalidSet = setOf("02:00:00:00:00:00", "00:00:00:00:00:00", "FF:FF:FF:FF:FF:FF")

        val candidate = runCatching {
            File("/sys/class/net/eth0/address")
                .takeIf { it.exists() && it.canRead() }
                ?.readText(Charsets.UTF_8)
                ?.trim()
                ?.uppercase()
        }.getOrNull()

        return if (candidate != null && macRegex.matches(candidate) && candidate !in invalidSet) {
            candidate
        } else {
            null
        }
    }

    @SuppressLint("HardwareIds")
    private fun getStableHardwareSeed(): String {
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()?.trim().orEmpty()

        if (androidId.isNotBlank() && androidId != "9774d56d682e549c") {
            return androidId
        }

        return "${Build.BOARD}:${Build.BRAND}:${Build.DEVICE}:${Build.HARDWARE}:${Build.MODEL}"
    }

    private fun generateDeterministicVirtualMac(seed: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("DIAMOND_PLUS_V1:$seed".toByteArray(Charsets.UTF_8))

        val macBytes = ByteArray(6)
        macBytes[0] = ((digest[0].toInt() and 0xFE) or 0x02).toByte()
        for (i in 1..5) {
            macBytes[i] = digest[i]
        }

        return macBytes.joinToString(":") { byte ->
            "%02X".format(byte.toInt() and 0xFF)
        }
    }

    private fun generateDeterministicSixDigitKey(seed: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("DIAMOND_PLUS_KEY_V1:$seed".toByteArray(Charsets.UTF_8))
        val value = ((digest[0].toInt() and 0xFF) shl 24) or
            ((digest[1].toInt() and 0xFF) shl 16) or
            ((digest[2].toInt() and 0xFF) shl 8) or
            (digest[3].toInt() and 0xFF)
        val sixDigit = 100000 + (abs(value.toLong()) % 900000L).toInt()
        return sixDigit.toString()
    }
}
