package com.example.data.model

enum class EmailProviderPreset(
    val displayName: String,
    val defaultHost: String,
    val defaultPort: Int,
    val defaultUseSsl: Boolean,
    val helpUrl: String? = null
) {
    GMAIL(
        displayName = "Gmail",
        defaultHost = "smtp.gmail.com",
        defaultPort = 465,
        defaultUseSsl = true,
        helpUrl = "https://myaccount.google.com/apppasswords"
    ),
    OUTLOOK(
        displayName = "Outlook / 365",
        defaultHost = "smtp.office365.com",
        defaultPort = 587,
        defaultUseSsl = false,
        helpUrl = "https://account.live.com/proofs/manage/additional"
    ),
    YAHOO(
        displayName = "Yahoo Mail",
        defaultHost = "smtp.mail.yahoo.com",
        defaultPort = 465,
        defaultUseSsl = true,
        helpUrl = "https://login.yahoo.com/account/security"
    ),
    CUSTOM(
        displayName = "Custom SMTP",
        defaultHost = "",
        defaultPort = 587,
        defaultUseSsl = false
    );

    companion object {
        fun detectFromEmail(email: String): EmailProviderPreset {
            val lower = email.trim().lowercase()
            return when {
                lower.endsWith("@gmail.com") || lower.endsWith("@googlemail.com") -> GMAIL
                lower.endsWith("@outlook.com") || lower.endsWith("@hotmail.com") || lower.endsWith("@live.com") -> OUTLOOK
                lower.endsWith("@yahoo.com") || lower.endsWith("@ymail.com") -> YAHOO
                else -> CUSTOM
            }
        }
    }
}

data class EmailConfig(
    val senderEmail: String = DEFAULT_SENDER_EMAIL,
    val senderName: String = DEFAULT_SENDER_NAME,
    val replyToEmail: String = DEFAULT_SENDER_EMAIL,
    val smtpHost: String = EmailProviderPreset.GMAIL.defaultHost,
    val smtpPort: Int = EmailProviderPreset.GMAIL.defaultPort,
    val useSsl: Boolean = EmailProviderPreset.GMAIL.defaultUseSsl,
    val appPassword: String = "",
    val directSendEnabled: Boolean = true,
    val providerPreset: EmailProviderPreset = EmailProviderPreset.GMAIL,
    val allowAdminEmailInBulk: Boolean = false
) {
    val isConfiguredForDirectSend: Boolean
        get() {
            val cleanSender = senderEmail.trim()
            val atIdx = cleanSender.indexOf('@')
            val dotAfterAt = if (atIdx > 0) cleanSender.indexOf('.', atIdx + 1) else -1
            val validSender = atIdx > 0 &&
                dotAfterAt > atIdx + 1 &&
                dotAfterAt < cleanSender.length - 1 &&
                !cleanSender.any { it.isWhitespace() }
            return directSendEnabled &&
                validSender &&
                appPassword.replace(" ", "").isNotBlank() &&
                smtpHost.trim().isNotBlank() &&
                smtpPort in 1..65535
        }

    companion object {
        const val DEFAULT_SENDER_EMAIL = "Robert.Offenbacker@gmail.com"
        const val DEFAULT_SENDER_NAME = "Rainbow Pools Unlimited LLC"
    }
}
