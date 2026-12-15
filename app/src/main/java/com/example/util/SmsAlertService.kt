package com.example.util

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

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
 * 1. Direct carrier SMS & bulk broadcasts via Twilio REST API (HTTPS over OkHttp, zero SMS permissions).
 *    Credentials are read securely from BuildConfig via AI Studio Secrets (.env).
 * 2. Zero-permission native phone SMS composer (`smsto:`) fallback via [NotificationHelper.launchSmsComposer].
 */
object SmsAlertService {

    private const val TAG = "SmsAlertService"
    private const val PREFS_NAME = "sms_alerts_history_v1"
    private const val KEY_HISTORY = "recent_entries_json"
    private const val MAX_HISTORY = 60

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }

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

    private fun isRealSecret(value: String, placeholderPrefix: String): Boolean {
        val t = value.trim()
        return t.isNotBlank() &&
            !t.startsWith(placeholderPrefix, ignoreCase = true) &&
            !t.startsWith("YOUR_", ignoreCase = true) &&
            !t.equals("UNCONFIGURED", ignoreCase = true)
    }

    fun resolveTwilioAccountSid(): String =
        BuildConfig.TWILIO_ACCOUNT_SID.trim().takeIf { isRealSecret(it, "MY_TWILIO") && it.startsWith("AC") } ?: ""

    fun resolveTwilioAuthToken(): String =
        BuildConfig.TWILIO_AUTH_TOKEN.trim().takeIf { isRealSecret(it, "MY_TWILIO") } ?: ""

    fun resolveTwilioFromNumber(): String =
        formatToE164(BuildConfig.TWILIO_FROM_NUMBER.trim().takeIf { isRealSecret(it, "MY_TWILIO") } ?: "")

    fun isTwilioConfigured(): Boolean {
        return resolveTwilioAccountSid().isNotBlank() &&
            resolveTwilioAuthToken().isNotBlank() &&
            resolveTwilioFromNumber().isNotBlank()
    }

    fun getMaskedFromNumber(): String {
        val from = resolveTwilioFromNumber()
        if (from.length < 7) return ""
        return "${from.take(2)}•••${from.takeLast(4)}"
    }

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
     * Sends a single carrier SMS directly via Twilio REST API.
     */
    suspend fun sendDirectSms(
        context: Context,
        recipient: SmsRecipient,
        message: String
    ): SmsDeliveryResult = withContext(Dispatchers.IO) {
        val trimmedBody = message.trim()
        val formattedTo = formatToE164(recipient.phone)
        if (trimmedBody.isEmpty()) {
            return@withContext SmsDeliveryResult(
                recipientName = recipient.name,
                phone = recipient.phone,
                success = false,
                channel = "twilio",
                error = "Message text is empty"
            )
        }
        if (formattedTo.isEmpty()) {
            return@withContext SmsDeliveryResult(
                recipientName = recipient.name,
                phone = recipient.phone,
                success = false,
                channel = "twilio",
                error = "Invalid or missing mobile number"
            )
        }
        val sid = resolveTwilioAccountSid()
        val token = resolveTwilioAuthToken()
        val from = resolveTwilioFromNumber()
        if (sid.isBlank() || token.isBlank() || from.isBlank()) {
            return@withContext SmsDeliveryResult(
                recipientName = recipient.name,
                phone = recipient.phone,
                success = false,
                channel = "twilio",
                error = "Twilio SMS secrets not configured in AI Studio Secrets"
            )
        }

        val result = runCatching {
            val url = "https://api.twilio.com/2010-04-01/Accounts/$sid/Messages.json"
            val form = FormBody.Builder()
                .add("To", formattedTo)
                .add("From", from)
                .add("Body", trimmedBody.take(1500))
                .build()
            val req = Request.Builder()
                .url(url)
                .header("Authorization", Credentials.basic(sid, token))
                .post(form)
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val respText = resp.body?.string().orEmpty()
                val json = runCatching { JSONObject(respText) }.getOrNull()
                if (resp.isSuccessful) {
                    SmsDeliveryResult(
                        recipientName = recipient.name,
                        phone = formattedTo,
                        success = true,
                        channel = "twilio",
                        messageSid = json?.optString("sid").orEmpty()
                    )
                } else {
                    val errMsg = json?.optString("message")?.takeIf { it.isNotBlank() }
                        ?: "Twilio HTTP ${resp.code}"
                    SmsDeliveryResult(
                        recipientName = recipient.name,
                        phone = formattedTo,
                        success = false,
                        channel = "twilio",
                        error = errMsg
                    )
                }
            }
        }.getOrElse { e ->
            Log.w(TAG, "Twilio SMS failed for ${recipient.name}: ${e.message}")
            SmsDeliveryResult(
                recipientName = recipient.name,
                phone = formattedTo,
                success = false,
                channel = "twilio",
                error = e.localizedMessage ?: "Network error"
            )
        }

        recordHistory(
            context = context,
            entry = SmsHistoryEntry(
                id = "sms_${System.currentTimeMillis()}_${(Math.random() * 10000).toInt()}",
                timestamp = System.currentTimeMillis(),
                recipientName = recipient.name.ifBlank { formattedTo },
                phone = formattedTo,
                recipientType = recipient.type,
                channel = "Twilio SMS",
                status = if (result.success) "Sent" else "Failed",
                preview = trimmedBody.take(120),
                error = result.error
            )
        )
        result
    }

    /**
     * Sends direct carrier SMS messages to multiple recipients via Twilio REST API,
     * personalizing `{name}` per recipient when present.
     */
    suspend fun sendBulkDirectSms(
        context: Context,
        recipients: List<SmsRecipient>,
        messageTemplate: String,
        companyName: String = "Rainbow Pools",
        dayOfWeek: String = ""
    ): SmsBulkResult = withContext(Dispatchers.IO) {
        val configured = isTwilioConfigured()
        if (!configured) {
            return@withContext SmsBulkResult(
                totalAttempted = recipients.size,
                sentCount = 0,
                failedCount = recipients.size,
                twilioConfigured = false,
                results = recipients.map {
                    SmsDeliveryResult(
                        recipientName = it.name,
                        phone = it.phone,
                        success = false,
                        channel = "twilio",
                        error = "Add TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN, and TWILIO_FROM_NUMBER in AI Studio Secrets"
                    )
                }
            )
        }
        val results = mutableListOf<SmsDeliveryResult>()
        for (r in recipients) {
            val personalized = interpolateTemplate(
                template = messageTemplate,
                recipientName = r.name,
                companyName = companyName,
                dayOfWeek = dayOfWeek
            )
            results.add(sendDirectSms(context, r, personalized))
        }
        val sent = results.count { it.success }
        SmsBulkResult(
            totalAttempted = results.size,
            sentCount = sent,
            failedCount = results.size - sent,
            twilioConfigured = true,
            results = results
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
