package com.example.util

import com.example.data.model.EmailConfig
import kotlinx.coroutines.Dispatchers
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
import javax.mail.Session
import javax.mail.Transport
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeBodyPart
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeMultipart
import javax.mail.util.ByteArrayDataSource

data class InlineImageAttachment(
    val contentId: String,
    val bytes: ByteArray,
    val mimeType: String,
    val fileName: String
)

sealed class EmailDispatchResult {
    data class Success(val recipient: String, val sender: String) : EmailDispatchResult()
    data class Failure(val userMessage: String, val technicalDetails: String = "") : EmailDispatchResult()
}

/**
 * Dispatches full-CSS/HTML service reports & invoices directly through the user's configured
 * SMTP account (Gmail, Outlook, Yahoo, or Custom SMTP) using MIME multipart/related so inline
 * graphics and embedded pool proof photos render natively in customer inboxes.
 */
object DirectEmailSender {

    private fun ensureMailcapHandlers() {
        val mailcap = CommandMap.getDefaultCommandMap() as? MailcapCommandMap ?: MailcapCommandMap()
        mailcap.addMailcap("text/html;; x-java-content-handler=com.sun.mail.handlers.text_html")
        mailcap.addMailcap("text/plain;; x-java-content-handler=com.sun.mail.handlers.text_plain")
        mailcap.addMailcap("text/xml;; x-java-content-handler=com.sun.mail.handlers.text_xml")
        mailcap.addMailcap("multipart/*;; x-java-content-handler=com.sun.mail.handlers.multipart_mixed")
        mailcap.addMailcap("message/rfc822;; x-java-content-handler=com.sun.mail.handlers.message_rfc822")
        mailcap.addMailcap("image/jpeg;; x-java-content-handler=com.sun.mail.handlers.image_jpeg")
        mailcap.addMailcap("image/png;; x-java-content-handler=com.sun.mail.handlers.image_gif")
        CommandMap.setDefaultCommandMap(mailcap)
    }

    internal fun buildSmtpProperties(config: EmailConfig): Properties {
        return Properties().apply {
            put("mail.smtp.auth", "true")
            put("mail.smtp.host", config.smtpHost.trim())
            put("mail.smtp.port", config.smtpPort.toString())
            put("mail.smtp.connectiontimeout", "15000")
            put("mail.smtp.timeout", "15000")
            put("mail.smtp.writetimeout", "15000")
            if (config.useSsl || config.smtpPort == 465) {
                put("mail.smtp.ssl.enable", "true")
                put("mail.smtp.socketFactory.port", config.smtpPort.toString())
                put("mail.smtp.socketFactory.class", "javax.net.ssl.SSLSocketFactory")
                put("mail.smtp.socketFactory.fallback", "false")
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
        val fromAddress = if (config.senderName.isNotBlank()) {
            InternetAddress(config.senderEmail.trim(), config.senderName.trim(), Charsets.UTF_8.name())
        } else {
            InternetAddress(config.senderEmail.trim())
        }
        message.setFrom(fromAddress)
        if (config.replyToEmail.isNotBlank()) {
            message.replyTo = arrayOf(InternetAddress(config.replyToEmail.trim()))
        }
        message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(toEmail.trim(), false))
        message.setSubject(subject, Charsets.UTF_8.name())

        // multipart/alternative: text/plain + text/html
        val alternativePart = MimeMultipart("alternative").apply {
            addBodyPart(MimeBodyPart().apply {
                setText(plainText, Charsets.UTF_8.name(), "plain")
            })
            addBodyPart(MimeBodyPart().apply {
                setContent(htmlBody, "text/html; charset=UTF-8")
            })
        }

        if (inlineImages.isEmpty()) {
            message.setContent(alternativePart)
        } else {
            val relatedPart = MimeMultipart("related").apply {
                addBodyPart(MimeBodyPart().apply {
                    setContent(alternativePart)
                })
                inlineImages.forEach { image ->
                    val imagePart = MimeBodyPart().apply {
                        dataHandler = DataHandler(ByteArrayDataSource(image.bytes, image.mimeType))
                        setHeader("Content-ID", "<${image.contentId}>")
                        disposition = Part.INLINE
                        fileName = image.fileName
                    }
                    addBodyPart(imagePart)
                }
            }
            message.setContent(relatedPart)
        }
        message.saveChanges()
        return message
    }

    suspend fun sendHtmlEmail(
        config: EmailConfig,
        toEmail: String,
        subject: String,
        plainText: String,
        htmlBody: String,
        inlineImages: List<InlineImageAttachment> = emptyList()
    ): EmailDispatchResult = withContext(Dispatchers.IO) {
        val trimmedTo = toEmail.trim()
        if (!trimmedTo.contains("@")) {
            return@withContext EmailDispatchResult.Failure(
                "Please enter a valid customer email address before sending."
            )
        }
        if (!config.isConfiguredForDirectSend) {
            return@withContext EmailDispatchResult.Failure(
                "Email App Password is not configured in Settings yet."
            )
        }

        try {
            ensureMailcapHandlers()
            val props = buildSmtpProperties(config)
            val session = Session.getInstance(
                props,
                object : Authenticator() {
                    override fun getPasswordAuthentication(): PasswordAuthentication {
                        return PasswordAuthentication(config.senderEmail.trim(), config.appPassword)
                    }
                }
            )
            val mimeMessage = buildMimeMessage(
                session = session,
                config = config,
                toEmail = trimmedTo,
                subject = subject,
                plainText = plainText,
                htmlBody = htmlBody,
                inlineImages = inlineImages
            )
            Transport.send(mimeMessage)
            EmailDispatchResult.Success(recipient = trimmedTo, sender = config.senderEmail.trim())
        } catch (authEx: AuthenticationFailedException) {
            EmailDispatchResult.Failure(
                userMessage = "Email sign-in rejected by ${config.smtpHost}. For Gmail, create a 16-character App Password in Google Account → Security → App Passwords.",
                technicalDetails = authEx.message.orEmpty()
            )
        } catch (hostEx: UnknownHostException) {
            EmailDispatchResult.Failure(
                userMessage = "No internet connection or unrecognized mail server (${config.smtpHost}).",
                technicalDetails = hostEx.message.orEmpty()
            )
        } catch (msgEx: MessagingException) {
            EmailDispatchResult.Failure(
                userMessage = "Could not send email via ${config.smtpHost}:${config.smtpPort}: ${msgEx.localizedMessage ?: "SMTP connection error"}",
                technicalDetails = msgEx.toString()
            )
        } catch (e: Exception) {
            EmailDispatchResult.Failure(
                userMessage = "Unexpected email error: ${e.localizedMessage ?: "Unknown failure"}",
                technicalDetails = e.toString()
            )
        }
    }
}
