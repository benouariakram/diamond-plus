package com.diamondplus.player.core.identity

import android.annotation.SuppressLint
import android.content.Context
import android.media.MediaDrm
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.io.File
import java.net.NetworkInterface
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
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

    companion object {
        private val MAC_REGEX = Regex("^([0-9A-F]{2}:){5}[0-9A-F]{2}$")
        private val KEY_REGEX = Regex("^[0-9]{6}$")
        private val INVALID_MACS = setOf(
            "02:00:00:00:00:00",
            "00:00:00:00:00:00",
            "FF:FF:FF:FF:FF:FF",
            "AA:BB:CC:11:22:33"
        )
        private val WIDEVINE_UUID: UUID = UUID.fromString("edef8ba9-79d6-4ace-a3c8-27dcd51d21ed")
    }

    /**
     * Returns a permanent MAC Address and 6-digit Device Key for this device:
     * 1. If a valid MAC and Device Key are already stored in DataStore, they are NEVER modified
     *    while the application is installed or updated.
     * 2. On first install — or after uninstalling and reinstalling the application — it resolves
     *    the device's real Wi-Fi MAC address (`wlan0`), falling back to Ethernet (`eth0`) or a
     *    100% deterministic hardware fingerprint (`ANDROID_ID` + Widevine DRM ID).
     *    This guarantees the exact same MAC address and 6-digit Device Key before and after
     *    reinstalling the application.
     */
    suspend fun getOrCreateCredentials(): DeviceCredentials {
        val prefs = context.identityDataStore.data.first()
        val storedMac = prefs[Keys.VIRTUAL_MAC]?.trim()?.uppercase(Locale.US)
        val storedKey = prefs[Keys.DEVICE_KEY]?.trim()

        // Never alter an already-saved valid MAC + Device Key on the installed app
        if (storedMac != null &&
            isValidHardwareMac(storedMac) &&
            storedKey != null &&
            KEY_REGEX.matches(storedKey)
        ) {
            return DeviceCredentials(
                macAddress = storedMac,
                deviceKey = storedKey,
                documentId = storedMac.replace(":", "_")
            )
        }

        val stableSeed = getStableHardwareSeed()
        val wifiOrEthMac = resolveDeviceWifiOrHardwareMacAddress()
        val permanentMac = wifiOrEthMac ?: generateDeterministicVirtualMac(stableSeed)
        val permanentKey = generateDeterministicSixDigitKey("$stableSeed:$permanentMac")

        context.identityDataStore.edit { mutablePrefs ->
            mutablePrefs[Keys.VIRTUAL_MAC] = permanentMac
            mutablePrefs[Keys.DEVICE_KEY] = permanentKey
        }

        return DeviceCredentials(
            macAddress = permanentMac,
            deviceKey = permanentKey,
            documentId = permanentMac.replace(":", "_")
        )
    }

    private fun isValidHardwareMac(mac: String?): Boolean {
        if (mac.isNullOrBlank()) return false
        val upper = mac.trim().uppercase(Locale.US)
        return MAC_REGEX.matches(upper) && upper !in INVALID_MACS
    }

    /**
     * Prioritizes the device's real Wi-Fi MAC address (`wlan0` via NetworkInterface, sysfs, or
     * WifiManager), then falls back to physical Ethernet (`eth0`).
     */
    @SuppressLint("HardwareIds", "MissingPermission")
    @Suppress("DEPRECATION")
    private fun resolveDeviceWifiOrHardwareMacAddress(): String? {
        // 1. Primary: Wi-Fi interface wlan0 via Java NetworkInterface
        val wlan0NetMac = runCatching {
            val nif = NetworkInterface.getByName("wlan0")
            val bytes = nif?.hardwareAddress
            if (bytes != null && bytes.size == 6) {
                bytes.joinToString(":") { b -> "%02X".format(Locale.US, b.toInt() and 0xFF) }
            } else {
                null
            }
        }.getOrNull()
        if (isValidHardwareMac(wlan0NetMac)) return wlan0NetMac!!.uppercase(Locale.US)

        // 2. Secondary: Wi-Fi sysfs /sys/class/net/wlan0/address
        val wlan0SysMac = runCatching {
            File("/sys/class/net/wlan0/address")
                .takeIf { it.exists() && it.canRead() }
                ?.readText(Charsets.UTF_8)
                ?.trim()
                ?.uppercase(Locale.US)
        }.getOrNull()
        if (isValidHardwareMac(wlan0SysMac)) return wlan0SysMac!!

        // 3. Tertiary: WifiManager connectionInfo MAC (when exposed by Android TV firmware)
        val wifiMgrMac = runCatching {
            val wifiManager =
                context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            wifiManager?.connectionInfo?.macAddress?.trim()?.uppercase(Locale.US)
        }.getOrNull()
        if (isValidHardwareMac(wifiMgrMac)) return wifiMgrMac!!

        // 4. Fallback: Physical Ethernet eth0 via NetworkInterface or sysfs
        val eth0NetMac = runCatching {
            val nif = NetworkInterface.getByName("eth0")
            val bytes = nif?.hardwareAddress
            if (bytes != null && bytes.size == 6) {
                bytes.joinToString(":") { b -> "%02X".format(Locale.US, b.toInt() and 0xFF) }
            } else {
                null
            }
        }.getOrNull()
        if (isValidHardwareMac(eth0NetMac)) return eth0NetMac!!.uppercase(Locale.US)

        val eth0SysMac = runCatching {
            File("/sys/class/net/eth0/address")
                .takeIf { it.exists() && it.canRead() }
                ?.readText(Charsets.UTF_8)
                ?.trim()
                ?.uppercase(Locale.US)
        }.getOrNull()
        if (isValidHardwareMac(eth0SysMac)) return eth0SysMac!!

        return null
    }

    @SuppressLint("HardwareIds")
    @Suppress("DEPRECATION")
    private fun getStableHardwareSeed(): String {
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()?.trim().orEmpty()

        val widevineId = runCatching {
            val drm = MediaDrm(WIDEVINE_UUID)
            try {
                val bytes = drm.getPropertyByteArray(MediaDrm.PROPERTY_DEVICE_UNIQUE_ID)
                bytes.joinToString("") { "%02x".format(Locale.US, it.toInt() and 0xFF) }
            } finally {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    drm.close()
                } else {
                    drm.release()
                }
            }
        }.getOrNull().orEmpty()

        if (androidId.isNotBlank() && androidId != "9774d56d682e549c") {
            return if (widevineId.isNotBlank()) "$androidId:$widevineId" else androidId
        }

        if (widevineId.isNotBlank()) {
            return widevineId
        }

        return "${Build.BOARD}:${Build.BRAND}:${Build.DEVICE}:${Build.HARDWARE}:${Build.MODEL}"
    }

    private fun generateDeterministicVirtualMac(seed: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("DIAMOND_PLUS_WIFI_MAC_V1:$seed".toByteArray(Charsets.UTF_8))

        val macBytes = ByteArray(6)
        macBytes[0] = 0x00.toByte()
        macBytes[1] = 0x1A.toByte()
        macBytes[2] = 0x79.toByte()
        macBytes[3] = digest[0]
        macBytes[4] = digest[1]
        macBytes[5] = digest[2]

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
