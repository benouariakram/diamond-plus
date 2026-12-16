package com.diamondplus.player.data.local

import android.util.Base64
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class DiamondBackupPayload(
    val format: String = "DIAMONDPLUS_BACKUP",
    val version: Int = 1,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val settings: PlayerLocalSettings = PlayerLocalSettings()
)

data class BackupInspectResult(
    val isValid: Boolean,
    val isEncrypted: Boolean = false,
    val playlistsCount: Int = 0,
    val favoritesCount: Int = 0,
    val language: String = "English",
    val themeId: String = "diamond_neon",
    val restoredSettings: PlayerLocalSettings? = null,
    val errorMessage: String = ""
)

object BackupCryptoManager {
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()
    private const val ENCRYPTED_MAGIC = "DIAMONDPLUS_ENCRYPTED_BACKUP"
    private const val PBKDF2_ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    private const val GCM_TAG_BITS = 128

    fun exportPlainJson(settings: PlayerLocalSettings, includeCredentials: Boolean = true): String {
        val safeSettings = if (includeCredentials) {
            settings
        } else {
            settings.copy(
                playlists = settings.playlists.map { pl ->
                    pl.copy(password = "", m3uUrl = pl.m3uUrl)
                },
                openSubtitlesApiKey = "",
                tmdbApiKey = ""
            )
        }
        return gson.toJson(
            DiamondBackupPayload(
                exportedAtMs = System.currentTimeMillis(),
                settings = safeSettings
            )
        )
    }

    fun exportEncryptedBackup(settings: PlayerLocalSettings, passphrase: String): String {
        val plainBytes = exportPlainJson(settings, includeCredentials = true).toByteArray(Charsets.UTF_8)
        val rng = SecureRandom()
        val salt = ByteArray(16).also { rng.nextBytes(it) }
        val iv = ByteArray(12).also { rng.nextBytes(it) }
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plainBytes)

        val envelope = JsonObject().apply {
            addProperty("format", ENCRYPTED_MAGIC)
            addProperty("version", 1)
            addProperty("exportedAtMs", System.currentTimeMillis())
            addProperty("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            addProperty("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            addProperty("payload", Base64.encodeToString(cipherBytes, Base64.NO_WRAP))
        }
        return gson.toJson(envelope)
    }

    fun isEncryptedBackupText(raw: String): Boolean {
        return runCatching {
            val obj = JsonParser.parseString(raw.trim()).asJsonObject
            obj.get("format")?.asString == ENCRYPTED_MAGIC
        }.getOrDefault(false)
    }

    fun inspectAndDecode(raw: String, passphrase: String = ""): BackupInspectResult {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) {
            return BackupInspectResult(isValid = false, errorMessage = "Empty backup file")
        }
        return runCatching {
            val root = JsonParser.parseString(trimmed).asJsonObject
            val format = root.get("format")?.asString.orEmpty()
            if (format == ENCRYPTED_MAGIC) {
                if (passphrase.isBlank()) {
                    return BackupInspectResult(
                        isValid = true,
                        isEncrypted = true,
                        errorMessage = "Passphrase required"
                    )
                }
                val salt = Base64.decode(root.get("salt").asString, Base64.DEFAULT)
                val iv = Base64.decode(root.get("iv").asString, Base64.DEFAULT)
                val payload = Base64.decode(root.get("payload").asString, Base64.DEFAULT)
                val key = deriveKey(passphrase, salt)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
                val plainJson = String(cipher.doFinal(payload), Charsets.UTF_8)
                parsePlainBackup(plainJson, wasEncrypted = true)
            } else {
                parsePlainBackup(trimmed, wasEncrypted = false)
            }
        }.getOrElse { err ->
            BackupInspectResult(
                isValid = false,
                isEncrypted = isEncryptedBackupText(trimmed),
                errorMessage = err.message ?: "Invalid backup or wrong passphrase"
            )
        }
    }

    private fun parsePlainBackup(plainJson: String, wasEncrypted: Boolean): BackupInspectResult {
        val parsed = gson.fromJson(plainJson, DiamondBackupPayload::class.java)
            ?: return BackupInspectResult(isValid = false, errorMessage = "Unrecognized backup structure")
        val s = parsed.settings
        return BackupInspectResult(
            isValid = true,
            isEncrypted = wasEncrypted,
            playlistsCount = s.playlists.size,
            favoritesCount = s.favoriteChannelIds.size + s.favoriteVodIds.size,
            language = s.language.ifBlank { "English" },
            themeId = s.appThemeId.ifBlank { "diamond_neon" },
            restoredSettings = s
        )
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val encoded = factory.generateSecret(spec).encoded
        return SecretKeySpec(encoded, "AES")
    }
}
