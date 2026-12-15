package com.example.util

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.data.model.EmailConfig
import com.example.data.model.EmailProviderPreset
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores direct email sender configuration locally on-device.
 * App passwords are encrypted with Android Keystore AES-256-GCM when available
 * and never uploaded to Firestore or JSON cloud backups.
 */
class EmailCredentialsStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    data class EmailStatusMetadata(
        val senderEmail: String,
        val senderName: String,
        val smtpHost: String,
        val smtpPort: Int,
        val useSsl: Boolean,
        val directSendEnabled: Boolean,
        val allowAdminEmailInBulk: Boolean,
        val providerPreset: EmailProviderPreset,
        val hasAppPassword: Boolean
    ) {
        val isConfiguredForDirectSend: Boolean
            get() = directSendEnabled &&
                senderEmail.contains("@") &&
                smtpHost.isNotBlank() &&
                smtpPort in 1..65535 &&
                hasAppPassword
    }

    /**
     * Reads non-secret SMTP settings and checks whether an encrypted password is stored
     * without invoking AndroidKeyStore decryption (ideal for frequent status heartbeats).
     */
    fun loadStatusMetadata(): EmailStatusMetadata {
        val senderEmail = prefs.getString(KEY_SENDER_EMAIL, EmailConfig.DEFAULT_SENDER_EMAIL)
            ?.ifBlank { EmailConfig.DEFAULT_SENDER_EMAIL }
            ?: EmailConfig.DEFAULT_SENDER_EMAIL
        val senderName = prefs.getString(KEY_SENDER_NAME, EmailConfig.DEFAULT_SENDER_NAME)
            ?.ifBlank { EmailConfig.DEFAULT_SENDER_NAME }
            ?: EmailConfig.DEFAULT_SENDER_NAME
        val presetName = prefs.getString(KEY_PRESET, EmailProviderPreset.GMAIL.name)
        val preset = runCatching { EmailProviderPreset.valueOf(presetName ?: EmailProviderPreset.GMAIL.name) }
            .getOrDefault(EmailProviderPreset.detectFromEmail(senderEmail))
        val smtpHost = prefs.getString(KEY_SMTP_HOST, preset.defaultHost)
            ?.ifBlank { preset.defaultHost.ifBlank { "smtp.gmail.com" } }
            ?: "smtp.gmail.com"
        val smtpPort = prefs.getInt(KEY_SMTP_PORT, preset.defaultPort.takeIf { it > 0 } ?: 465)
        val useSsl = prefs.getBoolean(KEY_USE_SSL, preset.defaultUseSsl)
        val directEnabled = prefs.getBoolean(KEY_DIRECT_ENABLED, true)
        val allowAdminInBulk = prefs.getBoolean(KEY_ALLOW_ADMIN_BULK, false)
        val encryptedPwd = prefs.getString(KEY_ENCRYPTED_PASSWORD, "").orEmpty()
        val hasPassword = encryptedPwd.startsWith(PREFIX_GCM) || encryptedPwd.startsWith(PREFIX_PLAIN)

        return EmailStatusMetadata(
            senderEmail = senderEmail.trim(),
            senderName = senderName.trim(),
            smtpHost = smtpHost.trim(),
            smtpPort = smtpPort,
            useSsl = useSsl,
            directSendEnabled = directEnabled,
            allowAdminEmailInBulk = allowAdminInBulk,
            providerPreset = preset,
            hasAppPassword = hasPassword
        )
    }

    fun loadConfig(): EmailConfig {
        val senderEmail = prefs.getString(KEY_SENDER_EMAIL, EmailConfig.DEFAULT_SENDER_EMAIL)
            ?.ifBlank { EmailConfig.DEFAULT_SENDER_EMAIL }
            ?: EmailConfig.DEFAULT_SENDER_EMAIL
        val senderName = prefs.getString(KEY_SENDER_NAME, EmailConfig.DEFAULT_SENDER_NAME)
            ?.ifBlank { EmailConfig.DEFAULT_SENDER_NAME }
            ?: EmailConfig.DEFAULT_SENDER_NAME
        val replyTo = prefs.getString(KEY_REPLY_TO, senderEmail)?.ifBlank { senderEmail } ?: senderEmail
        val presetName = prefs.getString(KEY_PRESET, EmailProviderPreset.GMAIL.name)
        val preset = runCatching { EmailProviderPreset.valueOf(presetName ?: EmailProviderPreset.GMAIL.name) }
            .getOrDefault(EmailProviderPreset.detectFromEmail(senderEmail))
        val smtpHost = prefs.getString(KEY_SMTP_HOST, preset.defaultHost)
            ?.ifBlank { preset.defaultHost.ifBlank { "smtp.gmail.com" } }
            ?: "smtp.gmail.com"
        val smtpPort = prefs.getInt(KEY_SMTP_PORT, preset.defaultPort.takeIf { it > 0 } ?: 465)
        val useSsl = prefs.getBoolean(KEY_USE_SSL, preset.defaultUseSsl)
        val directEnabled = prefs.getBoolean(KEY_DIRECT_ENABLED, true)
        val allowAdminInBulk = prefs.getBoolean(KEY_ALLOW_ADMIN_BULK, false)
        val encryptedPwd = prefs.getString(KEY_ENCRYPTED_PASSWORD, "").orEmpty()
        val appPassword = decryptSecret(encryptedPwd)

        return EmailConfig(
            senderEmail = senderEmail.trim(),
            senderName = senderName.trim(),
            replyToEmail = replyTo.trim(),
            smtpHost = smtpHost.trim(),
            smtpPort = smtpPort,
            useSsl = useSsl,
            appPassword = appPassword,
            directSendEnabled = directEnabled,
            providerPreset = preset,
            allowAdminEmailInBulk = allowAdminInBulk
        )
    }

    fun saveConfig(config: EmailConfig) {
        val cleanedPassword = config.appPassword.replace(" ", "").trim()
        val encrypted = if (cleanedPassword.isNotBlank()) encryptSecret(cleanedPassword) else ""
        prefs.edit()
            .putString(KEY_SENDER_EMAIL, config.senderEmail.trim())
            .putString(KEY_SENDER_NAME, config.senderName.trim().ifBlank { EmailConfig.DEFAULT_SENDER_NAME })
            .putString(KEY_REPLY_TO, config.replyToEmail.trim().ifBlank { config.senderEmail.trim() })
            .putString(KEY_SMTP_HOST, config.smtpHost.trim())
            .putInt(KEY_SMTP_PORT, config.smtpPort)
            .putBoolean(KEY_USE_SSL, config.useSsl)
            .putBoolean(KEY_DIRECT_ENABLED, config.directSendEnabled)
            .putBoolean(KEY_ALLOW_ADMIN_BULK, config.allowAdminEmailInBulk)
            .putString(KEY_PRESET, config.providerPreset.name)
            .putString(KEY_ENCRYPTED_PASSWORD, encrypted)
            .apply()
    }

    private fun getOrCreateAesKey(): SecretKey? {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return existing

            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                ANDROID_KEYSTORE
            )
            keyGenerator.init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            keyGenerator.generateKey()
        } catch (_: Exception) {
            null
        }
    }

    private fun encryptSecret(plainText: String): String {
        val key = getOrCreateAesKey()
        if (key != null) {
            try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, key)
                val iv = cipher.iv
                val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
                val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
                val dataB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
                return "$PREFIX_GCM$ivB64:$dataB64"
            } catch (_: Exception) {
                // Fall back to encoded local storage if keystore cipher unavailable
            }
        }
        return "$PREFIX_PLAIN${Base64.encodeToString(plainText.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)}"
    }

    private fun decryptSecret(stored: String): String {
        if (stored.isBlank()) return ""
        return when {
            stored.startsWith(PREFIX_GCM) -> {
                try {
                    val payload = stored.removePrefix(PREFIX_GCM)
                    val parts = payload.split(":", limit = 2)
                    if (parts.size != 2) return ""
                    val iv = Base64.decode(parts[0], Base64.NO_WRAP)
                    val encrypted = Base64.decode(parts[1], Base64.NO_WRAP)
                    val key = getOrCreateAesKey() ?: return ""
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                    String(cipher.doFinal(encrypted), Charsets.UTF_8)
                } catch (_: Exception) {
                    ""
                }
            }
            stored.startsWith(PREFIX_PLAIN) -> {
                try {
                    val decoded = Base64.decode(stored.removePrefix(PREFIX_PLAIN), Base64.NO_WRAP)
                    String(decoded, Charsets.UTF_8)
                } catch (_: Exception) {
                    ""
                }
            }
            else -> ""
        }
    }

    companion object {
        private const val PREFS_NAME = "rainbow_email_prefs"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "rainbow_pools_smtp_key_v1"
        private const val PREFIX_GCM = "gcm1:"
        private const val PREFIX_PLAIN = "b64:"

        private const val KEY_SENDER_EMAIL = "sender_email"
        private const val KEY_SENDER_NAME = "sender_name"
        private const val KEY_REPLY_TO = "reply_to_email"
        private const val KEY_SMTP_HOST = "smtp_host"
        private const val KEY_SMTP_PORT = "smtp_port"
        private const val KEY_USE_SSL = "use_ssl"
        private const val KEY_DIRECT_ENABLED = "direct_send_enabled"
        private const val KEY_ALLOW_ADMIN_BULK = "allow_admin_email_in_bulk"
        private const val KEY_PRESET = "provider_preset"
        private const val KEY_ENCRYPTED_PASSWORD = "encrypted_password"
    }
}
