package com.example.util

import com.example.data.model.EmailConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.UnknownHostException
import java.util.Properties
import javax.activation.CommandMap
import javax.activation.DataHandler
import javax.activation.MailcapCommandMap
import javax.mail.AuthenticationFailedException
import javax.mail.Authenticator
import javax.mail.Message
import javax.mail.MessagingException
import javax.mail.Part
import javax.mail.PasswordAuthentication
import javax.mail.SendFailedException
import javax.mail.Session
import javax.mail.Transport
import javax.mail.internet.AddressException
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeBodyPart
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeMultipart
import javax.mail.util.ByteArrayDataSource
import javax.net.ssl.SSLContext

data class InlineImageAttachment(
    val contentId: String,
    val bytes: ByteArray,
    val mimeType: String,
    val fileName: String
)

data class BulkEmailItem(
    val id: String = "",
    val recipientEmail: String,
    val recipientName: String = "",
    val subject: String,
    val plainText: String,
    val htmlBody: String,
    val inlineImages: List<InlineImageAttachment> = emptyList()
)

data class BatchEmailFailure(
    val id: String = "",
    val recipientEmail: String,
    val recipientName: String = "",
    val reason: String
)

data class BatchEmailDispatchResult(
    val sentIds: List<String> = emptyList(),
    val sentRecipients: List<String> = emptyList(),
    val failedItems: List<BatchEmailFailure> = emptyList(),
    val skippedItems: List<BatchEmailFailure> = emptyList(),
    val authFailed: Boolean = false,
    val fatalError: String = ""
) {
    val sentCount: Int get() = sentRecipients.size
    val failedCount: Int get() = failedItems.size
    val skippedCount: Int get() = skippedItems.size
    val firstError: String
        get() = fatalError.ifBlank {
            failedItems.firstOrNull()?.reason
                ?: skippedItems.firstOrNull()?.reason
                ?: ""
        }
}

sealed class EmailDispatchResult {
    data class Success(val recipient: String, val sender: String) : EmailDispatchResult()
    data class Failure(val userMessage: String, val technicalDetails: String = "") : EmailDispatchResult()
}

/**
 * Dispatches full-CSS/HTML service reports, invoices, and bulk customer notices directly through
 * the user's configured SMTP account (Gmail, Outlook, Yahoo, or Custom SMTP) using MIME
 * multipart/related so inline graphics and embedded pool proof photos render natively in inboxes.
 *
 * For bulk sends, reuses a single persistent authenticated SMTP transport with gentle pacing
 * and automatic reconnect so Gmail/Outlook/Yahoo rate limits are never triggered.
 */
object DirectEmailSender {

    private val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")
    private const val RECONNECT_EVERY_N_MESSAGES = 20

    private fun ensureMailcapHandlers() {
        // Register only core text/multipart MIME handlers on Android.
        // Do NOT bind image/png or image/jpeg to com.sun.mail.handlers.image_gif/image_jpeg
        // because those handlers depend on java.awt.Image which is absent on Android.
        // ByteArrayDataSource binary attachments stream cleanly without AWT handlers.
        val mailcap = CommandMap.getDefaultCommandMap() as? MailcapCommandMap ?: MailcapCommandMap()
        mailcap.addMailcap("text/html;; x-java-content-handler=com.sun.mail.handlers.text_html")
        mailcap.addMailcap("text/plain;; x-java-content-handler=com.sun.mail.handlers.text_plain")
        mailcap.addMailcap("text/xml;; x-java-content-handler=com.sun.mail.handlers.text_xml")
        mailcap.addMailcap("multipart/*;; x-java-content-handler=com.sun.mail.handlers.multipart_mixed")
        mailcap.addMailcap("message/rfc822;; x-java-content-handler=com.sun.mail.handlers.message_rfc822")
        CommandMap.setDefaultCommandMap(mailcap)
    }

    internal fun sanitizeHeaderValue(value: String): String =
        value.replace("\r", " ").replace("\n", " ").replace("\u0000", "").trim()

    fun isValidEmailAddress(rawEmail: String): Boolean {
        val cleaned = sanitizeHeaderValue(rawEmail).trim()
        if (cleaned.isEmpty() || cleaned.length > 254) return false
        if (!EMAIL_REGEX.matches(cleaned)) return false
        return try {
            val addr = InternetAddress(cleaned, true)
            addr.validate()
            true
        } catch (_: AddressException) {
            false
        }
    }

    /**
     * Extracts one or more clean, valid email addresses from raw customer input.
     * Supports single emails, comma/semicolon-separated lists ("a@b.com; c@d.com"),
     * and display-name formats ("Jane Doe <jane@example.com>").
     */
    fun extractValidEmailStrings(rawToEmail: String): List<String> {
        val normalized = sanitizeHeaderValue(rawToEmail).replace(';', ',')
        return normalized.split(',')
            .map { token ->
                val trimmed = token.trim().trim('"', '\'', '.')
                val lt = trimmed.indexOf('<')
                val gt = trimmed.indexOf('>', startIndex = if (lt >= 0) lt + 1 else 0)
                if (lt >= 0 && gt > lt + 1) {
                    trimmed.substring(lt + 1, gt).trim()
                } else {
                    trimmed
                }
            }
            .filter { isValidEmailAddress(it) }
            .distinctBy { it.lowercase() }
    }

    internal fun parseValidRecipients(rawToEmail: String): List<InternetAddress> {
        return extractValidEmailStrings(rawToEmail).map { InternetAddress(it, true) }
    }

    internal fun resolveSupportedTlsProtocols(): String {
        val supported = runCatching {
            SSLContext.getDefault().supportedSSLParameters.protocols.toSet()
        }.getOrDefault(emptySet())
        val preferred = listOf("TLSv1.2", "TLSv1.3").filter { it in supported }
        return if (preferred.isNotEmpty()) preferred.joinToString(" ") else "TLSv1.2"
    }

    internal fun buildSmtpProperties(config: EmailConfig): Properties {
        return Properties().apply {
            put("mail.smtp.auth", "true")
            put("mail.smtp.host", sanitizeHeaderValue(config.smtpHost))
            put("mail.smtp.port", config.smtpPort.toString())
            put("mail.smtp.connectiontimeout", "20000")
            put("mail.smtp.timeout", "20000")
            put("mail.smtp.writetimeout", "20000")
            put("mail.smtp.quitwait", "false")
            put("mail.smtp.ssl.checkserveridentity", "true")
            put("mail.smtp.ssl.protocols", resolveSupportedTlsProtocols())
            if (config.useSsl || config.smtpPort == 465) {
                // Use native JavaMail SSL mode without overriding socketFactory.class
                // so TLS hostname verification and protocol negotiation work reliably on Android.
                put("mail.smtp.ssl.enable", "true")
            } else {
                put("mail.smtp.starttls.enable", "true")
                put("mail.smtp.starttls.required", "true")
            }
        }
    }

    internal fun buildMimeMessage(
        session: Session,
        config: EmailConfig,
        toEmail: String,
        subject: String,
        plainText: String,
        htmlBody: String,
        inlineImages: List<InlineImageAttachment>
    ): MimeMessage {
        val message = MimeMessage(session)
        val safeSenderEmail = sanitizeHeaderValue(config.senderEmail)
        val safeSenderName = sanitizeHeaderValue(config.senderName)
        val safeReplyTo = sanitizeHeaderValue(config.replyToEmail)
        val safeSubject = sanitizeHeaderValue(subject)
        val parsedRecipients = parseValidRecipients(toEmail)
        if (parsedRecipients.isEmpty()) {
            throw AddressException("Invalid recipient email address: $toEmail")
        }

        val fromAddress = if (safeSenderName.isNotBlank()) {
            InternetAddress(safeSenderEmail, safeSenderName, Charsets.UTF_8.name())
        } else {
            InternetAddress(safeSenderEmail)
        }
        message.setFrom(fromAddress)
        if (safeReplyTo.isNotBlank() && isValidEmailAddress(safeReplyTo)) {
            message.replyTo = arrayOf(InternetAddress(safeReplyTo))
        }
        message.setRecipients(Message.RecipientType.TO, parsedRecipients.toTypedArray())
        message.setRecipients(Message.RecipientType.CC, null as Array<InternetAddress>?)
        message.setRecipients(Message.RecipientType.BCC, null as Array<InternetAddress>?)
        message.setSubject(safeSubject, Charsets.UTF_8.name())

        val effectivePlain = plainText.ifBlank {
            htmlBody.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
                .ifBlank { safeSubject }
        }
        val rawHtml = htmlBody.ifBlank {
            "<html><body><p>${effectivePlain.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br/>")}</p></body></html>"
        }

        // Gmail, Apple Mail, and Outlook strip base64 data:image URIs in <img> tags.
        // Automatically promote inline raster data:image URIs (such as company logos) to
        // standards-compliant MIME inline Content-ID (cid:) attachments so logos always render.
        val resolvedInlineImages = inlineImages.toMutableList()
        val dataUriToCid = linkedMapOf<String, String>()
        var autoCidIndex = 1
        val dataImgRegex = Regex(
            """data:image/(png|jpeg|jpg|webp|gif);base64,([A-Za-z0-9+/=\s]+)""",
            RegexOption.IGNORE_CASE
        )
        val effectiveHtml = dataImgRegex.replace(rawHtml) { match ->
            val fullUri = match.value
            dataUriToCid[fullUri]?.let { existingCid ->
                return@replace "cid:$existingCid"
            }
            val subtypeRaw = match.groupValues[1].lowercase()
            val mimeSubtype = if (subtypeRaw == "jpg") "jpeg" else subtypeRaw
            val b64Payload = match.groupValues[2].replace(Regex("\\s+"), "")
            val decoded = runCatching {
                android.util.Base64.decode(b64Payload, android.util.Base64.DEFAULT)
            }.getOrNull()
            if (decoded == null || decoded.isEmpty() || decoded.size > 2 * 1024 * 1024) {
                fullUri
            } else {
                val cid = "inline_brand_img_${autoCidIndex++}"
                val ext = if (mimeSubtype == "jpeg") "jpg" else mimeSubtype
                resolvedInlineImages.add(
                    InlineImageAttachment(
                        contentId = cid,
                        bytes = decoded,
                        mimeType = "image/$mimeSubtype",
                        fileName = "$cid.$ext"
                    )
                )
                dataUriToCid[fullUri] = cid
                "cid:$cid"
            }
        }

        // multipart/alternative: text/plain + text/html
        val alternativePart = MimeMultipart("alternative").apply {
            addBodyPart(MimeBodyPart().apply {
                setText(effectivePlain, Charsets.UTF_8.name(), "plain")
            })
            addBodyPart(MimeBodyPart().apply {
                setContent(effectiveHtml, "text/html; charset=UTF-8")
            })
        }

        if (resolvedInlineImages.isEmpty()) {
            message.setContent(alternativePart)
        } else {
            val relatedPart = MimeMultipart("related").apply {
                addBodyPart(MimeBodyPart().apply {
                    setContent(alternativePart)
                })
                resolvedInlineImages.forEach { image ->
                    if (image.bytes.isEmpty()) return@forEach
                    val safeCid = sanitizeHeaderValue(image.contentId).replace("<", "").replace(">", "")
                    val safeFileName = sanitizeHeaderValue(image.fileName)
                    val safeMime = sanitizeHeaderValue(image.mimeType).ifBlank { "application/octet-stream" }
                    val imagePart = MimeBodyPart().apply {
                        dataHandler = DataHandler(ByteArrayDataSource(image.bytes, safeMime))
                        setHeader("Content-ID", "<$safeCid>")
                        setHeader("Content-Transfer-Encoding", "base64")
                        disposition = Part.INLINE
                        fileName = safeFileName
                    }
                    addBodyPart(imagePart)
                }
            }
            message.setContent(relatedPart)
        }
        message.saveChanges()
        return message
    }

    private fun createSession(config: EmailConfig): Session {
        ensureMailcapHandlers()
        val props = buildSmtpProperties(config)
        val cleanPassword = config.appPassword.replace(" ", "").trim()
        val cleanUser = sanitizeHeaderValue(config.senderEmail)
        return Session.getInstance(
            props,
            object : Authenticator() {
                override fun getPasswordAuthentication(): PasswordAuthentication {
                    return PasswordAuthentication(cleanUser, cleanPassword)
                }
            }
        )
    }

    private fun describeException(config: EmailConfig, ex: Throwable): String {
        val cause = ex.cause
        return when {
            ex is AuthenticationFailedException || cause is AuthenticationFailedException ->
                "Email sign-in rejected by ${config.smtpHost}. For Gmail, create a 16-character App Password in Google Account → Security → App Passwords."
            ex is UnknownHostException || cause is UnknownHostException ->
                "No internet connection or unrecognized mail server (${config.smtpHost})."
            ex is AddressException ->
                "Invalid email address format (${ex.localizedMessage ?: "bad address"})."
            ex is SendFailedException -> {
                val invalid = ex.invalidAddresses?.joinToString(", ") { it.toString() }.orEmpty()
                if (invalid.isNotBlank()) {
                    "Rejected recipient address ($invalid): ${ex.localizedMessage ?: "SMTP rejected address"}"
                } else {
                    "SMTP rejected message via ${config.smtpHost}:${config.smtpPort}: ${ex.localizedMessage ?: "send failed"}"
                }
            }
            ex is MessagingException ->
                "Could not send via ${config.smtpHost}:${config.smtpPort}: ${ex.localizedMessage ?: cause?.localizedMessage ?: "SMTP connection error"}"
            else ->
                "Unexpected email error: ${ex.localizedMessage ?: ex.javaClass.simpleName}"
        }
    }

    private fun isTransientSmtpError(ex: Throwable): Boolean {
        if (ex is AuthenticationFailedException || ex is AddressException) return false
        val text = "${ex.message.orEmpty()} ${ex.cause?.message.orEmpty()}".lowercase()
        return text.contains("421") ||
            text.contains("450") ||
            text.contains("451") ||
            text.contains("454") ||
            text.contains("timed out") ||
            text.contains("timeout") ||
            text.contains("connection reset") ||
            text.contains("broken pipe") ||
            text.contains("eof") ||
            text.contains("not connected") ||
            text.contains("closed")
    }

    suspend fun sendHtmlEmail(
        config: EmailConfig,
        toEmail: String,
        subject: String,
        plainText: String,
        htmlBody: String,
        inlineImages: List<InlineImageAttachment> = emptyList()
    ): EmailDispatchResult = withContext(Dispatchers.IO) {
        val parsedRecipients = parseValidRecipients(toEmail)
        if (parsedRecipients.isEmpty()) {
            return@withContext EmailDispatchResult.Failure(
                "Please enter a valid customer email address before sending."
            )
        }
        if (!config.isConfiguredForDirectSend) {
            return@withContext EmailDispatchResult.Failure(
                "Email App Password is not configured in Settings yet."
            )
        }

        val batch = sendBatchHtmlEmails(
            config = config,
            items = listOf(
                BulkEmailItem(
                    recipientEmail = toEmail.trim(),
                    subject = subject,
                    plainText = plainText,
                    htmlBody = htmlBody,
                    inlineImages = inlineImages
                )
            ),
            pacingDelayMs = 0L
        )
        if (batch.sentCount > 0) {
            EmailDispatchResult.Success(
                recipient = parsedRecipients.joinToString(", ") { it.address },
                sender = config.senderEmail.trim()
            )
        } else {
            EmailDispatchResult.Failure(
                userMessage = batch.firstError.ifBlank { "Could not send email via ${config.smtpHost}." },
                technicalDetails = batch.firstError
            )
        }
    }

    /**
     * Sends multiple personalized HTML emails over a single persistent authenticated SMTP
     * transport (reconnecting cleanly if dropped) with gentle pacing to avoid Gmail/Outlook
     * per-second login throttles.
     */
    suspend fun sendBatchHtmlEmails(
        config: EmailConfig,
        items: List<BulkEmailItem>,
        pacingDelayMs: Long = 200L
    ): BatchEmailDispatchResult = withContext(Dispatchers.IO) {
        if (!config.isConfiguredForDirectSend) {
            return@withContext BatchEmailDispatchResult(
                fatalError = "Email App Password is not configured in Settings yet."
            )
        }
        if (items.isEmpty()) {
            return@withContext BatchEmailDispatchResult()
        }

        val sentIds = mutableListOf<String>()
        val sentRecipients = mutableListOf<String>()
        val failedItems = mutableListOf<BatchEmailFailure>()
        val skippedItems = mutableListOf<BatchEmailFailure>()

        val validQueue = mutableListOf<BulkEmailItem>()
        for (item in items) {
            if (parseValidRecipients(item.recipientEmail).isEmpty()) {
                skippedItems.add(
                    BatchEmailFailure(
                        id = item.id,
                        recipientEmail = item.recipientEmail,
                        recipientName = item.recipientName,
                        reason = "Invalid email format: '${item.recipientEmail.ifBlank { "(empty)" }}'"
                    )
                )
            } else {
                validQueue.add(item)
            }
        }

        if (validQueue.isEmpty()) {
            return@withContext BatchEmailDispatchResult(
                skippedItems = skippedItems,
                fatalError = skippedItems.firstOrNull()?.reason ?: "No valid customer email addresses to send."
            )
        }

        val session = createSession(config)
        val cleanHost = sanitizeHeaderValue(config.smtpHost)
        val cleanUser = sanitizeHeaderValue(config.senderEmail)
        val cleanPassword = config.appPassword.replace(" ", "").trim()

        var transport: Transport? = null
        var sentOnCurrentConnection = 0

        fun closeTransportQuietly() {
            runCatching { transport?.close() }
            transport = null
            sentOnCurrentConnection = 0
        }

        fun ensureConnected(): Transport {
            val current = transport
            if (current != null && current.isConnected && sentOnCurrentConnection < RECONNECT_EVERY_N_MESSAGES) {
                return current
            }
            closeTransportQuietly()
            val fresh = session.getTransport("smtp")
            fresh.connect(cleanHost, config.smtpPort, cleanUser, cleanPassword)
            transport = fresh
            sentOnCurrentConnection = 0
            return fresh
        }

        try {
            // Establish connection once up front so bad credentials or offline status fail fast.
            try {
                ensureConnected()
            } catch (authEx: AuthenticationFailedException) {
                val msg = describeException(config, authEx)
                validQueue.forEach { item ->
                    failedItems.add(
                        BatchEmailFailure(
                            id = item.id,
                            recipientEmail = item.recipientEmail,
                            recipientName = item.recipientName,
                            reason = msg
                        )
                    )
                }
                return@withContext BatchEmailDispatchResult(
                    failedItems = failedItems,
                    skippedItems = skippedItems,
                    authFailed = true,
                    fatalError = msg
                )
            } catch (connectEx: Exception) {
                val msg = describeException(config, connectEx)
                validQueue.forEach { item ->
                    failedItems.add(
                        BatchEmailFailure(
                            id = item.id,
                            recipientEmail = item.recipientEmail,
                            recipientName = item.recipientName,
                            reason = msg
                        )
                    )
                }
                return@withContext BatchEmailDispatchResult(
                    failedItems = failedItems,
                    skippedItems = skippedItems,
                    authFailed = false,
                    fatalError = msg
                )
            }

            for ((index, item) in validQueue.withIndex()) {
                if (index > 0 && pacingDelayMs > 0L) {
                    delay(pacingDelayMs)
                }

                val mimeMessage = try {
                    buildMimeMessage(
                        session = session,
                        config = config,
                        toEmail = item.recipientEmail,
                        subject = item.subject,
                        plainText = item.plainText,
                        htmlBody = item.htmlBody,
                        inlineImages = item.inlineImages
                    )
                } catch (buildEx: Exception) {
                    failedItems.add(
                        BatchEmailFailure(
                            id = item.id,
                            recipientEmail = item.recipientEmail,
                            recipientName = item.recipientName,
                            reason = describeException(config, buildEx)
                        )
                    )
                    continue
                }

                var delivered = false
                var lastErr: Exception? = null

                for (attempt in 0..1) {
                    try {
                        val activeTransport = ensureConnected()
                        activeTransport.sendMessage(mimeMessage, mimeMessage.allRecipients)
                        sentOnCurrentConnection++
                        delivered = true
                        break
                    } catch (authEx: AuthenticationFailedException) {
                        val msg = describeException(config, authEx)
                        for (remaining in validQueue.subList(index, validQueue.size)) {
                            failedItems.add(
                                BatchEmailFailure(
                                    id = remaining.id,
                                    recipientEmail = remaining.recipientEmail,
                                    recipientName = remaining.recipientName,
                                    reason = msg
                                )
                            )
                        }
                        return@withContext BatchEmailDispatchResult(
                            sentIds = sentIds,
                            sentRecipients = sentRecipients,
                            failedItems = failedItems,
                            skippedItems = skippedItems,
                            authFailed = true,
                            fatalError = msg
                        )
                    } catch (sendEx: Exception) {
                        lastErr = sendEx
                        if (attempt == 0 && isTransientSmtpError(sendEx)) {
                            closeTransportQuietly()
                            delay(450L)
                        } else {
                            if (isTransientSmtpError(sendEx)) {
                                closeTransportQuietly()
                            }
                            break
                        }
                    }
                }

                if (delivered) {
                    if (item.id.isNotBlank()) sentIds.add(item.id)
                    sentRecipients.add(item.recipientEmail.trim())
                } else {
                    failedItems.add(
                        BatchEmailFailure(
                            id = item.id,
                            recipientEmail = item.recipientEmail,
                            recipientName = item.recipientName,
                            reason = describeException(config, lastErr ?: MessagingException("Unknown SMTP error"))
                        )
                    )
                }
            }
        } finally {
            closeTransportQuietly()
        }

        BatchEmailDispatchResult(
            sentIds = sentIds,
            sentRecipients = sentRecipients,
            failedItems = failedItems,
            skippedItems = skippedItems,
            authFailed = false
        )
    }
}
