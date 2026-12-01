package com.diamondplus.player.core.identity

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.io.File
import java.net.NetworkInterface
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

        val androidId = getStableAndroidId()
        val hardwareMac = resolveHardwareMacAddress()
        val resolvedMac = hardwareMac ?: generateDeterministicVirtualMac(androidId)
        val generatedKey = generateDeterministicSixDigitKey("$androidId:$resolvedMac")

        context.identityDataStore.edit { mutablePrefs ->
            mutablePrefs[Keys.VIRTUAL_MAC] = resolvedMac
            mutablePrefs[Keys.DEVICE_KEY] = generatedKey
        }

        return DeviceCredentials(
            macAddress = resolvedMac,
            deviceKey = generatedKey,
            documentId = resolvedMac.replace(":", "_")
        )
    }

    /**
     * Reads the genuine hardware MAC from wlan0 / eth0 when exposed by the TV/box kernel,
     * rejecting Android's 02:00:00:00:00:00 privacy placeholder so it stays 100% consistent
     * between the OS network screen and Diamond+. Falls back deterministically to ANDROID_ID.
     */
    private fun resolveHardwareMacAddress(): String? {
        val macRegex = Regex("^([0-9A-F]{2}:){5}[0-9A-F]{2}$")
        val invalidSet = setOf("02:00:00:00:00:00", "00:00:00:00:00:00", "FF:FF:FF:FF:FF:FF")

        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .sortedBy { iface ->
                    when {
                        iface.name.equals("eth0", ignoreCase = true) -> 0
                        iface.name.equals("wlan0", ignoreCase = true) -> 1
                        else -> 2
                    }
                }
            for (iface in interfaces) {
                val hw = iface.hardwareAddress ?: continue
                if (hw.size == 6) {
                    val formatted = hw.joinToString(":") { b -> "%02X".format(b.toInt() and 0xFF) }
                    if (macRegex.matches(formatted) && formatted !in invalidSet) {
                        return formatted
                    }
                }
            }
        }

        for (ifacePath in listOf("/sys/class/net/eth0/address", "/sys/class/net/wlan0/address")) {
            val candidate = runCatching {
                File(ifacePath).takeIf { it.exists() && it.canRead() }
                    ?.readText(Charsets.UTF_8)
                    ?.trim()
                    ?.uppercase()
            }.getOrNull()
            if (candidate != null && macRegex.matches(candidate) && candidate !in invalidSet) {
                return candidate
            }
        }
        return null
    }

    @SuppressLint("HardwareIds")
    private fun getStableAndroidId(): String {
        return Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID
        ) ?: "diamond_fallback_device"
    }

    private fun generateDeterministicVirtualMac(androidId: String): String {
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
