package com.example.util

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.EmailConfig
import com.example.data.model.EmailProviderPreset
import com.example.data.model.Invoice
import com.example.data.model.ServiceReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import javax.mail.Session

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DirectEmailGraphicsTest {

    private val sampleReport = ServiceReport(
        id = "rep_test_1",
        customerId = "cust_1",
        customerName = "Elena Vance",
        address = "1420 Bayshore Blvd, Tampa, FL 33606",
        technicianName = "Robert Offenbacker",
        freeChlorine = 3.2,
        totalChlorine = 3.2,
        pH = 7.4,
        totalAlkalinity = 100,
        calciumHardness = 260,
        cyanuricAcid = 45,
        saltPpm = 3100,
        waterClarity = "Crystal Clear",
        liquidChlorineOz = 32.0,
        muriaticAcidOz = 16.0,
        filterPressurePsi = 14,
        technicianNotes = "Pool brushed and skimmed to perfection."
    )

    @Test
    fun formatHtmlReport_usesEmailSafeTables_noSvg_andDynamicSenderEmail() {
        val previewHtml = ReportShareHelper.formatHtmlReport(
            report = sampleReport,
            senderEmail = "Robert.Offenbacker@gmail.com",
            inlineCidId = null
        )
        assertFalse("Should not emit <svg> which email clients strip", previewHtml.contains("<svg"))
        assertFalse("Should not use display:flex in chem cards", previewHtml.contains("display:flex"))
        assertTrue("Preview uses base64 PNG fallback", previewHtml.contains("data:image/png;base64,"))
        assertTrue("Footer uses configured sender email", previewHtml.contains("mailto:Robert.Offenbacker@gmail.com"))
        assertTrue("Includes verified header", previewHtml.contains("Your Pool Is Now<br>Sparkling Clean!"))

        val cidHtml = ReportShareHelper.formatHtmlReport(
            report = sampleReport,
            senderEmail = "custom.dispatch@rainbowpools.com",
            inlineCidId = ReportShareHelper.POOL_PROOF_CID
        )
        assertTrue("Direct MIME mode embeds cid reference", cidHtml.contains("src=\"cid:${ReportShareHelper.POOL_PROOF_CID}\""))
        assertTrue("Custom sender email appears dynamically in footer", cidHtml.contains("mailto:custom.dispatch@rainbowpools.com"))
    }

    @Test
    fun buildReportInlineAttachment_generatesCrispPngProofWhenNoPhoto() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val attachment = ReportShareHelper.buildReportInlineAttachment(context, sampleReport)
        assertEquals(ReportShareHelper.POOL_PROOF_CID, attachment.contentId)
        assertEquals("image/png", attachment.mimeType)
        assertTrue("Rendered PNG proof should be non-empty", attachment.bytes.size > 1000)
    }

    @Test
    fun formatHtmlInvoice_rendersRainbowPoolsStylingAndPayCta() {
        val invoice = Invoice(
            id = "inv_1",
            invoiceNumber = "INV-2045",
            customerId = "cust_1",
            customerName = "Elena Vance",
            customerEmail = "elena@example.com",
            amount = 165.00,
            status = "PENDING",
            stripeCheckoutUrl = "https://checkout.stripe.com/pay/cs_test_123"
        )
        val html = ReportShareHelper.formatHtmlInvoice(
            invoice = invoice,
            senderEmail = "Robert.Offenbacker@gmail.com"
        )
        assertTrue(html.contains("INV-2045"))
        assertTrue(html.contains("$165.00"))
        assertTrue(html.contains("Zelle") && html.contains("Cash App"))
        assertTrue(html.contains("mailto:Robert.Offenbacker@gmail.com"))
    }

    @Test
    fun directEmailSender_convertsInlineBase64CompanyLogoToMimeCidAttachment() {
        val props = java.util.Properties()
        val session = javax.mail.Session.getInstance(props)
        val tinyPngBase64 = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
        val html = """<html><body><img src="data:image/png;base64,$tinyPngBase64" alt="Company Logo" /></body></html>"""
        val config = EmailConfig(
            senderEmail = "Robert.Offenbacker@gmail.com",
            senderName = "Rainbow Pools Unlimited LLC",
            replyToEmail = "Robert.Offenbacker@gmail.com",
            smtpHost = "smtp.gmail.com",
            smtpPort = 465,
            useSsl = true,
            appPassword = "abcdefghijklmnop",
            directSendEnabled = true,
            providerPreset = EmailProviderPreset.GMAIL
        )
        val mime = DirectEmailSender.buildMimeMessage(
            session = session,
            config = config,
            toEmail = "customer@example.com",
            subject = "Branded Logo Test",
            plainText = "Branded logo test",
            htmlBody = html,
            inlineImages = emptyList()
        )
        val raw = java.io.ByteArrayOutputStream().also { mime.writeTo(it) }.toString("UTF-8")
        assertTrue("Expected multipart/related for inline logo CID", raw.contains("multipart/related"))
        assertTrue("Expected cid:inline_brand_img_1 rewrite in HTML", raw.contains("cid:inline_brand_img_1"))
        assertTrue("Expected Content-ID header for inline logo", raw.contains("<inline_brand_img_1>"))
    }

    @Test
    fun emailProviderPresetAndCredentialsStore_roundTripsConfigCleanly() {
        assertEquals(EmailProviderPreset.GMAIL, EmailProviderPreset.detectFromEmail("Robert.Offenbacker@gmail.com"))
        assertEquals(EmailProviderPreset.OUTLOOK, EmailProviderPreset.detectFromEmail("office@outlook.com"))
        assertEquals(EmailProviderPreset.YAHOO, EmailProviderPreset.detectFromEmail("pool@yahoo.com"))
        assertEquals(EmailProviderPreset.CUSTOM, EmailProviderPreset.detectFromEmail("info@rainbowpools.com"))

        val context = ApplicationProvider.getApplicationContext<Application>()
        val saved = EmailConfig(
            senderEmail = "Robert.Offenbacker@gmail.com",
            senderName = "Rainbow Pools Unlimited LLC",
            replyToEmail = "Robert.Offenbacker@gmail.com",
            smtpHost = "smtp.gmail.com",
            smtpPort = 465,
            useSsl = true,
            appPassword = "abcd efgh ijkl mnop",
            directSendEnabled = true,
            providerPreset = EmailProviderPreset.GMAIL
        )

        // Default constructor must fail closed without Android Keystore (never write reversible Base64 plaintext)
        val prodStore = EmailCredentialsStore(context)
        var threwSecurityException = false
        try {
            prodStore.saveConfig(saved)
        } catch (_: SecurityException) {
            threwSecurityException = true
        }
        assertTrue("Expected SecurityException when Android Keystore is unavailable", threwSecurityException)

        // With an AES-256-GCM key supplied, credentials round-trip encrypted under gcm1:
        val testKey = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val store = EmailCredentialsStore(context) { testKey }
        store.saveConfig(saved)
        val rawStored = context.getSharedPreferences("rainbow_email_prefs", android.content.Context.MODE_PRIVATE)
            .getString("encrypted_password", "")
            .orEmpty()
        assertTrue("Expected AES-GCM prefix gcm1:", rawStored.startsWith("gcm1:"))
        assertFalse("Plaintext password must never be persisted", rawStored.contains("abcdefghijklmnop"))
        val reloaded = store.loadConfig()
        assertEquals("Robert.Offenbacker@gmail.com", reloaded.senderEmail)
        assertEquals("abcdefghijklmnop", reloaded.appPassword)
        assertTrue(reloaded.isConfiguredForDirectSend)
    }

    @Test
    fun directEmailSender_buildsValidMultipartRelatedMimeMessage() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val config = EmailConfig(
            senderEmail = "Robert.Offenbacker@gmail.com",
            senderName = "Rainbow Pools Unlimited LLC",
            appPassword = "testapppassword16"
        )
        val props = DirectEmailSender.buildSmtpProperties(config)
        assertEquals("smtp.gmail.com", props.getProperty("mail.smtp.host"))
        assertEquals("true", props.getProperty("mail.smtp.ssl.enable"))

        val session = Session.getInstance(props)
        val attachment = ReportShareHelper.buildReportInlineAttachment(context, sampleReport)
        val html = ReportShareHelper.formatHtmlReport(
            report = sampleReport,
            senderEmail = config.senderEmail,
            inlineCidId = ReportShareHelper.POOL_PROOF_CID
        )
        val plain = ReportShareHelper.formatReportText(sampleReport, senderEmail = config.senderEmail)

        val mime = DirectEmailSender.buildMimeMessage(
            session = session,
            config = config,
            toEmail = "elena@example.com",
            subject = "Your Pool Is Now Sparkling Clean!",
            plainText = plain,
            htmlBody = html,
            inlineImages = listOf(attachment)
        )
        val rawOutput = ByteArrayOutputStream().use { out ->
            mime.writeTo(out)
            out.toString(Charsets.UTF_8.name())
        }
        assertTrue("Contains multipart/related", rawOutput.contains("multipart/related"))
        assertTrue("Contains multipart/alternative", rawOutput.contains("multipart/alternative"))
        assertTrue("Contains Content-ID for inline graphic", rawOutput.contains("Content-ID: <${ReportShareHelper.POOL_PROOF_CID}>"))
        assertTrue("Contains base64 transfer encoding for inline PNG", rawOutput.contains("Content-Transfer-Encoding: base64"))
        assertTrue("Contains sender From header", rawOutput.contains("Robert.Offenbacker@gmail.com"))
        assertTrue("Contains To header", rawOutput.contains("elena@example.com"))
        assertEquals(null, props.getProperty("mail.smtp.socketFactory.class"))
        assertEquals("false", props.getProperty("mail.smtp.quitwait"))
    }

    @Test
    fun directEmailSender_validatesRecipientsAndReportsSkippedBulkAddresses() {
        assertTrue(DirectEmailSender.isValidEmailAddress("customer@example.com"))
        assertTrue(DirectEmailSender.isValidEmailAddress("first.last+pool@sub.domain.co"))
        assertFalse(DirectEmailSender.isValidEmailAddress(""))
        assertFalse(DirectEmailSender.isValidEmailAddress("bad@"))
        assertFalse(DirectEmailSender.isValidEmailAddress("missingtld@gmail"))
        assertFalse(DirectEmailSender.isValidEmailAddress("has space@gmail.com"))

        val parsed = DirectEmailSender.parseValidRecipients("alice@example.com; Jane Doe <bob@example.com>, bad@, alice@example.com")
        assertEquals(2, parsed.size)
        assertEquals("alice@example.com", parsed[0].address)
        assertEquals("bob@example.com", parsed[1].address)

        val extracted = DirectEmailSender.extractValidEmailStrings("\"Pool Owner\" <owner@tampa.org>; spouse@tampa.org.")
        assertEquals(listOf("owner@tampa.org", "spouse@tampa.org"), extracted)

        assertFalse(
            "Sender email without domain TLD must not be considered ready",
            EmailConfig(senderEmail = "bad@gmail", appPassword = "abcd efgh ijkl mnop").isConfiguredForDirectSend
        )
        assertFalse(
            "Whitespace-only app password must not be considered ready",
            EmailConfig(senderEmail = "owner@gmail.com", appPassword = "    ").isConfiguredForDirectSend
        )
        assertFalse(
            "Disabled direct send must not be considered ready",
            EmailConfig(senderEmail = "owner@gmail.com", appPassword = "abcdefghijklmnop", directSendEnabled = false).isConfiguredForDirectSend
        )

        val config = EmailConfig(
            senderEmail = "Robert.Offenbacker@gmail.com",
            senderName = "Rainbow Pools Unlimited LLC",
            appPassword = "abcd efgh ijkl mnop",
            directSendEnabled = true
        )
        val batchResult = kotlinx.coroutines.runBlocking {
            DirectEmailSender.sendBatchHtmlEmails(
                config = config,
                items = listOf(
                    BulkEmailItem(
                        id = "bad_1",
                        recipientEmail = "not-an-email@",
                        recipientName = "Bad Address Pool",
                        subject = "Notice",
                        plainText = "Hello",
                        htmlBody = "<p>Hello</p>"
                    )
                ),
                pacingDelayMs = 0L
            )
        }
        assertEquals(0, batchResult.sentCount)
        assertEquals(0, batchResult.failedCount)
        assertEquals(1, batchResult.skippedCount)
        assertTrue(batchResult.firstError.contains("Invalid email format"))
    }
}
