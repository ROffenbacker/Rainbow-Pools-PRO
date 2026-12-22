package com.example.util

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class SmsTemplate(
    val id: String,
    val label: String,
    val audience: String, // "customer" or "tech"
    val body: String
)

data class SmsRecipient(
    val name: String,
    val phone: String,
    val type: String = "customer" // "customer" or "tech"
)

data class SmsDeliveryResult(
    val recipientName: String,
    val phone: String,
    val success: Boolean,
    val channel: String, // "twilio", "native_sms"
    val messageSid: String = "",
    val error: String = ""
)

data class SmsBulkResult(
    val totalAttempted: Int,
    val sentCount: Int,
    val failedCount: Int,
    val twilioConfigured: Boolean,
    val results: List<SmsDeliveryResult>
)

data class SmsHistoryEntry(
    val id: String,
    val timestamp: Long,
    val recipientName: String,
    val phone: String,
    val recipientType: String,
    val channel: String,
    val status: String, // "Sent", "Opened SMS App", "Failed"
    val preview: String,
    val error: String = ""
)

/**
 * Play-compliant SMS Alerts Engine supporting:
 * 1. Zero-permission Google Messages / native phone SMS composer (`smsto:`) handoff
 *    via [NotificationHelper.launchGoogleMessagesComposer] and [NotificationHelper.launchSmsComposer].
 * 2. Server-side automated carrier SMS via Firebase Cloud Function `dispatchCloudNotification`
 *    (private Twilio credentials are intentionally NOT bundled into the Android APK).
 */
object SmsAlertService {

    private const val PREFS_NAME = "sms_alerts_history_v1"
    private const val KEY_HISTORY = "recent_entries_json"
    private const val MAX_HISTORY = 60
    private const val SERVER_SIDE_SMS_GUIDANCE =
        "Direct Twilio credentials are kept server-side only for security. Use Google Messages on your phone or configure Cloud Function dispatchCloudNotification."

    val customerTemplates: List<SmsTemplate> = listOf(
        SmsTemplate(
            id = "on_my_way",
            label = "On My Way (ETA)",
            audience = "customer",
            body = "Hi {name}, this is {company}! Your pool technician is on the way and should arrive in ~15–20 minutes. Please make sure the gate is unlocked and pets are inside."
        ),
        SmsTemplate(
            id = "service_done",
            label = "Service Complete",
            audience = "customer",
            body = "Hi {name}, your pool service with {company} is complete! Water chemistry has been balanced and equipment checked. Have a great week!"
        ),
        SmsTemplate(
            id = "gate_locked",
            label = "Gate / Access Needed",
            audience = "customer",
            body = "Hi {name}, your {company} technician is at {address} for your scheduled service, but the gate appears locked. Please let us know how to access the pool area."
        ),
        SmsTemplate(
            id = "weather_delay",
            label = "Weather / Route Shift",
            audience = "customer",
            body = "Hi {name}, due to weather/schedule adjustments, {company} has shifted your {day} pool service window. We will keep you posted when your tech is headed your way!"
        ),
        SmsTemplate(
            id = "invoice_reminder",
            label = "Invoice Reminder",
            audience = "customer",
            body = "Hi {name}, friendly reminder from {company} that your recent pool service invoice is ready for payment. Reply or call our office if you have any questions!"
        ),
        SmsTemplate(
            id = "chem_notice",
            label = "Chemistry / Repair Alert",
            audience = "customer",
            body = "Hi {name}, {company} noticed an item on your pool equipment/water balance during service today. Please give us a quick call so we can review options with you."
        )
    )

    val techTemplates: List<SmsTemplate> = listOf(
        SmsTemplate(
            id = "route_updated",
            label = "Route Updated",
            audience = "tech",
            body = "[{company}] Hi {name}, your {day} pool route has been updated by Dispatch. Refresh the app to see the latest stop order and notes."
        ),
        SmsTemplate(
            id = "urgent_repair",
            label = "Urgent Repair Added",
            audience = "tech",
            body = "[{company}] Urgent work order assigned to you, {name}. Check the Work Orders tab for customer gate code, equipment details, and priority notes."
        ),
        SmsTemplate(
            id = "gate_pet_alert",
            label = "Gate / Pet Update",
            audience = "tech",
            body = "[{company}] Heads up {name}: gate code or pet access instructions changed on your {day} route. Check customer notes before entering."
        ),
        SmsTemplate(
            id = "call_office",
            label = "Call Dispatch",
            audience = "tech",
            body = "[{company}] Hi {name}, please give Dispatch a quick call when you finish your current stop."
        )
    )

    fun interpolateTemplate(
        template: String,
        recipientName: String,
        companyName: String = "Rainbow Pools",
        dayOfWeek: String = "today's",
        address: String = "your property"
    ): String {
        val firstName = recipientName.trim().substringBefore(" ").ifBlank { "there" }
        val safeCompany = companyName.trim().ifBlank { "Rainbow Pools" }
        val safeDay = dayOfWeek.trim().ifBlank { "scheduled" }
        val safeAddress = address.trim().ifBlank { "your property" }
        return template
            .replace("{name}", firstName)
            .replace("{fullName}", recipientName.trim().ifBlank { "Customer" })
            .replace("{company}", safeCompany)
            .replace("{day}", safeDay)
            .replace("{address}", safeAddress)
    }

    /**
     * Private Twilio credentials are intentionally excluded from the Android APK.
     * Automated carrier SMS must be dispatched server-side via Firebase Cloud Function
     * `dispatchCloudNotification` using Firebase Functions Secrets.
     */
    fun resolveTwilioAccountSid(): String = ""

    fun resolveTwilioAuthToken(): String = ""

    fun resolveTwilioFromNumber(): String = ""

    fun isTwilioConfigured(): Boolean = false

    fun getMaskedFromNumber(): String = ""

    /**
     * Normalizes US / international phone numbers to E.164 format (e.g. `(813) 555-0192` -> `+18135550192`).
     * Returns empty string when invalid.
     */
    fun formatToE164(rawPhone: String): String {
        val trimmed = rawPhone.trim()
        if (trimmed.isEmpty()) return ""
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        return when {
            trimmed.startsWith("+") && digits.length in 10..15 -> "+$digits"
            digits.length == 10 -> "+1$digits"
            digits.length == 11 && digits.startsWith("1") -> "+$digits"
            digits.length in 11..15 -> "+$digits"
            else -> ""
        }
    }

    fun calculateSmsSegments(message: String): Pair<Int, Int> {
        val len = message.length
        if (len == 0) return 0 to 0
        val segments = if (len <= 160) 1 else ((len + 152) / 153)
        return len to segments
    }

    /**
     * Client-side direct Twilio REST calls have been retired so private Twilio auth tokens
     * are never bundled in the Android APK. Callers automatically fall back to the
     * zero-permission Google Messages composer on-device; automated carrier SMS runs
     * server-side via Cloud Function `dispatchCloudNotification`.
     */
    @Suppress("UNUSED_PARAMETER")
    suspend fun sendDirectSms(
        context: Context,
        recipient: SmsRecipient,
        message: String
    ): SmsDeliveryResult {
        val trimmedBody = message.trim()
        val formattedTo = formatToE164(recipient.phone)
        if (trimmedBody.isEmpty()) {
            return SmsDeliveryResult(
                recipientName = recipient.name,
                phone = recipient.phone,
                success = false,
                channel = "twilio",
                error = "Message text is empty"
            )
        }
        if (formattedTo.isEmpty()) {
            return SmsDeliveryResult(
                recipientName = recipient.name,
                phone = recipient.phone,
                success = false,
                channel = "twilio",
                error = "Invalid or missing mobile number"
            )
        }
        return SmsDeliveryResult(
            recipientName = recipient.name,
            phone = formattedTo,
            success = false,
            channel = "cloud_sms_required",
            error = SERVER_SIDE_SMS_GUIDANCE
        )
    }

    /**
     * Client-side bulk Twilio REST calls are retired; returns `twilioConfigured = false`
     * so callers route cleanly to Google Messages handoff without embedding Twilio secrets.
     */
    @Suppress("UNUSED_PARAMETER")
    suspend fun sendBulkDirectSms(
        context: Context,
        recipients: List<SmsRecipient>,
        messageTemplate: String,
        companyName: String = "Rainbow Pools",
        dayOfWeek: String = ""
    ): SmsBulkResult {
        return SmsBulkResult(
            totalAttempted = recipients.size,
            sentCount = 0,
            failedCount = recipients.size,
            twilioConfigured = false,
            results = recipients.map {
                SmsDeliveryResult(
                    recipientName = it.name,
                    phone = it.phone,
                    success = false,
                    channel = "cloud_sms_required",
                    error = SERVER_SIDE_SMS_GUIDANCE
                )
            }
        )
    }

    fun recordNativeSmsOpened(
        context: Context,
        recipientName: String,
        phone: String,
        recipientType: String,
        message: String
    ) {
        recordHistory(
            context = context,
            entry = SmsHistoryEntry(
                id = "sms_${System.currentTimeMillis()}_${(Math.random() * 10000).toInt()}",
                timestamp = System.currentTimeMillis(),
                recipientName = recipientName.ifBlank { phone.ifBlank { "Contact" } },
                phone = formatToE164(phone).ifBlank { phone.trim() },
                recipientType = recipientType,
                channel = "Phone SMS App",
                status = "Opened SMS App",
                preview = message.trim().take(120)
            )
        )
    }

    fun recordGoogleMessagesHandoff(
        context: Context,
        recipientName: String,
        phone: String,
        recipientType: String,
        message: String,
        viaWifiDirect: Boolean = false
    ) {
        recordHistory(
            context = context,
            entry = SmsHistoryEntry(
                id = "gm_${System.currentTimeMillis()}_${(Math.random() * 10000).toInt()}",
                timestamp = System.currentTimeMillis(),
                recipientName = recipientName.ifBlank { phone.ifBlank { "Contact" } },
                phone = formatToE164(phone).ifBlank { phone.trim() },
                recipientType = recipientType,
                channel = if (viaWifiDirect) "Google Messages (Wi-Fi Direct)" else "Google Messages (Phone)",
                status = "Opened Google Messages",
                preview = message.trim().take(120)
            )
        )
    }

    fun recordHistory(context: Context, entry: SmsHistoryEntry) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val existing = loadHistory(context).toMutableList()
            existing.add(0, entry)
            val trimmed = existing.take(MAX_HISTORY)
            val arr = JSONArray()
            trimmed.forEach { item ->
                arr.put(
                    JSONObject()
                        .put("id", item.id)
                        .put("timestamp", item.timestamp)
                        .put("recipientName", item.recipientName)
                        .put("phone", item.phone)
                        .put("recipientType", item.recipientType)
                        .put("channel", item.channel)
                        .put("status", item.status)
                        .put("preview", item.preview)
                        .put("error", item.error)
                )
            }
            prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
        }
    }

    fun loadHistory(context: Context): List<SmsHistoryEntry> {
        return runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_HISTORY, null).orEmpty()
            if (raw.isBlank()) return emptyList()
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        SmsHistoryEntry(
                            id = o.optString("id"),
                            timestamp = o.optLong("timestamp"),
                            recipientName = o.optString("recipientName"),
                            phone = o.optString("phone"),
                            recipientType = o.optString("recipientType", "customer"),
                            channel = o.optString("channel", "SMS"),
                            status = o.optString("status", "Sent"),
                            preview = o.optString("preview"),
                            error = o.optString("error")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
