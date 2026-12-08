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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    private val identityMutex = Mutex()

    @Volatile
    private var cachedCredentials: DeviceCredentials? = null

    private object Keys {
        val VIRTUAL_MAC = stringPreferencesKey("virtual_mac_address")
        val DEVICE_KEY = stringPreferencesKey("device_pairing_key")
    }

    companion object {
        private const val BACKUP_PREFS_NAME = "diamond_permanent_identity_v1"
        private const val BACKUP_MAC_KEY = "permanent_mac_address"
        private const val BACKUP_DEVICE_KEY = "permanent_device_key"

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
     * Returns a permanent, immutable MAC Address and 6-digit Device Key for this device:
     * 1. In-memory cache + dual local persistence (DataStore + synchronous SharedPreferences
     *    included in Android Auto Backup) guarantee credentials NEVER change across app updates.
     * 2. On first install — or after full uninstall/reinstall with the same permanent signing key —
     *    it resolves a non-randomized factory hardware MAC (`wlan0`/`eth0`), or falls back to a
     *    100% deterministic hardware fingerprint (`ANDROID_ID` + Widevine DRM Device Unique ID),
     *    producing the exact same MAC address and 6-digit Device Key every time.
     */
    suspend fun getOrCreateCredentials(): DeviceCredentials {
        cachedCredentials?.let { return it }

        return identityMutex.withLock {
            cachedCredentials?.let { return@withLock it }

            val backupPrefs = context.getSharedPreferences(BACKUP_PREFS_NAME, Context.MODE_PRIVATE)
            val dataStorePrefs = runCatching { context.identityDataStore.data.first() }.getOrNull()

            // 1. Check DataStore primary persistence first
            val dsMac = dataStorePrefs?.get(Keys.VIRTUAL_MAC)?.trim()?.uppercase(Locale.US)
            val dsKey = dataStorePrefs?.get(Keys.DEVICE_KEY)?.trim()
            if (isValidSavedMac(dsMac) && dsKey != null && KEY_REGEX.matches(dsKey)) {
                backupPrefs.edit()
                    .putString(BACKUP_MAC_KEY, dsMac)
                    .putString(BACKUP_DEVICE_KEY, dsKey)
                    .commit()
                return@withLock buildAndCache(dsMac!!, dsKey)
            }

            // 2. Check synchronous SharedPreferences backup (survives DataStore hiccups & Android Auto Backup)
            val spMac = backupPrefs.getString(BACKUP_MAC_KEY, null)?.trim()?.uppercase(Locale.US)
            val spKey = backupPrefs.getString(BACKUP_DEVICE_KEY, null)?.trim()
            if (isValidSavedMac(spMac) && spKey != null && KEY_REGEX.matches(spKey)) {
                runCatching {
                    context.identityDataStore.edit { mutablePrefs ->
                        mutablePrefs[Keys.VIRTUAL_MAC] = spMac!!
                        mutablePrefs[Keys.DEVICE_KEY] = spKey
                    }
                }
                return@withLock buildAndCache(spMac!!, spKey)
            }

            // 3. Deterministic hardware derivation (identical before & after uninstall/reinstall)
            val stableSeed = getStableHardwareSeed()
            val factoryMac = resolvePermanentFactoryMacAddress()
            val permanentMac = factoryMac ?: generateDeterministicVirtualMac(stableSeed)
            val permanentKey = generateDeterministicSixDigitKey("$stableSeed:$permanentMac")

            // Persist synchronously in SharedPreferences AND asynchronously in DataStore
            backupPrefs.edit()
                .putString(BACKUP_MAC_KEY, permanentMac)
                .putString(BACKUP_DEVICE_KEY, permanentKey)
                .commit()

            runCatching {
                context.identityDataStore.edit { mutablePrefs ->
                    mutablePrefs[Keys.VIRTUAL_MAC] = permanentMac
                    mutablePrefs[Keys.DEVICE_KEY] = permanentKey
                }
            }

            buildAndCache(permanentMac, permanentKey)
        }
    }

    private fun buildAndCache(mac: String, key: String): DeviceCredentials {
        val creds = DeviceCredentials(
            macAddress = mac,
            deviceKey = key,
            documentId = mac.replace(":", "_")
        )
        cachedCredentials = creds
        return creds
    }

    private fun isValidSavedMac(mac: String?): Boolean {
        if (mac.isNullOrBlank()) return false
        val upper = mac.trim().uppercase(Locale.US)
        return MAC_REGEX.matches(upper) && upper !in INVALID_MACS
    }

    /**
     * Validates that a network interface MAC is a permanent burned-in factory address:
     * - Rejects placeholder/invalid MACs (02:00:00:00:00:00, 00:00:00:00:00:00, FF:FF:FF:FF:FF:FF)
     * - Rejects Android 10+ randomized per-SSID Wi-Fi MACs (locally-administered bit 0x02 set)
     *   and multicast MACs (bit 0x01 set), which change when switching Wi-Fi networks!
     */
    private fun isPermanentFactoryMac(mac: String?): Boolean {
        if (!isValidSavedMac(mac)) return false
        val upper = mac!!.trim().uppercase(Locale.US)
        val firstOctet = upper.substring(0, 2).toIntOrNull(16) ?: return false
        val isMulticast = (firstOctet and 0x01) != 0
        val isLocallyAdministeredRandomized = (firstOctet and 0x02) != 0
        return !isMulticast && !isLocallyAdministeredRandomized
    }

    /**
     * Reads the device's permanent factory Wi-Fi (`wlan0`) or Ethernet (`eth0`) MAC address
     * only if exposed by the firmware and NOT randomized per Wi-Fi network.
     */
    @SuppressLint("HardwareIds", "MissingPermission")
    @Suppress("DEPRECATION")
    private fun resolvePermanentFactoryMacAddress(): String? {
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
        if (isPermanentFactoryMac(wlan0NetMac)) return wlan0NetMac!!.uppercase(Locale.US)

        // 2. Secondary: Wi-Fi sysfs /sys/class/net/wlan0/address
        val wlan0SysMac = runCatching {
            File("/sys/class/net/wlan0/address")
                .takeIf { it.exists() && it.canRead() }
                ?.readText(Charsets.UTF_8)
                ?.trim()
                ?.uppercase(Locale.US)
        }.getOrNull()
        if (isPermanentFactoryMac(wlan0SysMac)) return wlan0SysMac!!

        // 3. Tertiary: WifiManager connectionInfo MAC (only if factory burned-in)
        val wifiMgrMac = runCatching {
            val wifiManager =
                context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            wifiManager?.connectionInfo?.macAddress?.trim()?.uppercase(Locale.US)
        }.getOrNull()
        if (isPermanentFactoryMac(wifiMgrMac)) return wifiMgrMac!!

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
        if (isPermanentFactoryMac(eth0NetMac)) return eth0NetMac!!.uppercase(Locale.US)

        val eth0SysMac = runCatching {
            File("/sys/class/net/eth0/address")
                .takeIf { it.exists() && it.canRead() }
                ?.readText(Charsets.UTF_8)
                ?.trim()
                ?.uppercase(Locale.US)
        }.getOrNull()
        if (isPermanentFactoryMac(eth0SysMac)) return eth0SysMac!!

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
