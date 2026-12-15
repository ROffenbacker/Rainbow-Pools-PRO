package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/**
 * Crash-safe external Intent helpers that validate contact/URL payloads and guard
 * against ActivityNotFoundException on tablets, ChromeOS, or devices lacking dialer/SMS/mail apps.
 */
object IntentSafety {

    fun safeDialPhone(context: Context, rawPhone: String) {
        val cleaned = rawPhone.trim()
        if (cleaned.isBlank()) {
            Toast.makeText(context, "No phone number saved for this contact.", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(cleaned)}"))
        launchSafely(context, intent, "No phone dialer app available on this device.")
    }

    fun safeSendSms(context: Context, rawPhone: String) {
        val cleaned = rawPhone.trim()
        if (cleaned.isBlank()) {
            Toast.makeText(context, "No phone number saved for texting.", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(cleaned)}"))
        launchSafely(context, intent, "No messaging app available on this device.")
    }

    fun safeSendSmsWithBody(context: Context, rawPhone: String, body: String) {
        val cleaned = rawPhone.trim()
        if (cleaned.isBlank()) {
            Toast.makeText(context, "No phone number saved for texting.", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(cleaned)}")).apply {
            if (body.isNotBlank()) {
                putExtra("sms_body", body)
            }
        }
        launchSafely(context, intent, "No messaging app available on this device.")
    }

    fun safeSendEmail(context: Context, rawEmail: String) {
        val cleaned = rawEmail.trim()
        if (cleaned.isBlank()) {
            Toast.makeText(context, "No email address saved for this contact.", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(cleaned)}"))
        launchSafely(context, intent, "No email app available on this device.")
    }

    fun safeOpenUrl(context: Context, rawUrl: String, fallbackUrl: String = "") {
        val validated = sanitizeExternalHttpUrl(rawUrl).ifBlank { sanitizeExternalHttpUrl(fallbackUrl) }
        if (validated.isBlank()) {
            Toast.makeText(context, "Invalid or unsupported link.", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(validated))
        launchSafely(context, intent, "No web browser available to open this link.")
    }

    fun safeOpenMapsQuery(context: Context, rawAddress: String) {
        val query = rawAddress.trim()
        if (query.isBlank()) {
            Toast.makeText(context, "No address available for navigation.", Toast.LENGTH_SHORT).show()
            return
        }
        val encoded = Uri.encode(query)
        val mapsIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded")).apply {
            setPackage("com.google.android.apps.maps")
        }
        try {
            context.startActivity(mapsIntent)
            return
        } catch (_: Exception) {
        }
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded")))
            return
        } catch (_: Exception) {
        }
        safeOpenUrl(context, "https://www.google.com/maps/search/?api=1&query=$encoded")
    }

    fun safeShareText(context: Context, chooserTitle: String, text: String, subject: String? = null) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            if (!subject.isNullOrBlank()) {
                putExtra(Intent.EXTRA_SUBJECT, subject)
            }
            putExtra(Intent.EXTRA_TEXT, text)
        }
        launchSafely(context, Intent.createChooser(shareIntent, chooserTitle), "No app available to share.")
    }

    fun sanitizeExternalHttpUrl(rawUrl: String?): String {
        val candidate = rawUrl?.trim().orEmpty()
        if (candidate.isBlank()) return ""
        val uri = try {
            Uri.parse(candidate)
        } catch (_: Exception) {
            return ""
        }
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "https" && scheme != "http") return ""
        if (uri.host.isNullOrBlank()) return ""
        return candidate
    }

    private fun launchSafely(context: Context, intent: Intent, fallbackMessage: String) {
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, fallbackMessage, Toast.LENGTH_SHORT).show()
        }
    }
}
