package com.example.util

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.data.model.Customer

enum class SmsLaunchResult {
    OPENED_SMS,
    OPENED_SHARE_CHOOSER,
    NO_MESSAGING_APP
}

class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_APPOINTMENTS = "pool_appointments_channel"
        const val CHANNEL_SCHEDULE = "pool_schedule_channel"
        const val CHANNEL_ROUTE_DISPATCH = "pool_route_dispatch_channel"
        const val ROUTE_DISPATCH_TAG = "Route Update"
        const val ROUTE_DISPATCH_SOURCE = "ROUTE_DISPATCH_ALERT"
        const val GOOGLE_MESSAGES_PACKAGE = "com.google.android.apps.messaging"

        data class PendingSmsHandoff(
            val phones: List<String>,
            val message: String,
            val chooserTitle: String,
            val queuedAtMs: Long = System.currentTimeMillis()
        )

        @Volatile
        private var foregroundActivityRef: java.lang.ref.WeakReference<Activity>? = null

        @Volatile
        private var pendingSmsHandoff: PendingSmsHandoff? = null

        fun setForegroundActivity(activity: Activity) {
            foregroundActivityRef = java.lang.ref.WeakReference(activity)
            val queued = pendingSmsHandoff
            if (queued != null && (System.currentTimeMillis() - queued.queuedAtMs) <= 5 * 60_000L) {
                pendingSmsHandoff = null
                activity.runOnUiThread {
                    launchGoogleMessagesComposer(
                        context = activity,
                        phones = queued.phones,
                        message = queued.message,
                        chooserTitle = queued.chooserTitle
                    )
                }
            }
        }

        fun clearForegroundActivity(activity: Activity) {
            if (foregroundActivityRef?.get() === activity) {
                foregroundActivityRef = null
            }
        }

        fun isGoogleMessagesInstalled(context: Context): Boolean {
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.packageManager.getPackageInfo(
                        GOOGLE_MESSAGES_PACKAGE,
                        PackageManager.PackageInfoFlags.of(0)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageInfo(GOOGLE_MESSAGES_PACKAGE, 0)
                }
                true
            } catch (_: Exception) {
                false
            }
        }

        fun sanitizeSmsPhone(rawPhone: String): String {
            val trimmed = rawPhone.trim()
            if (trimmed.isEmpty()) return ""
            val hasPlus = trimmed.startsWith("+")
            val digits = trimmed.filter { it.isDigit() }
            return if (hasPlus && digits.isNotEmpty()) "+$digits" else digits
        }

        /**
         * Sanitizes one or more phone numbers (also splitting any comma/semicolon delimited entries)
         * without merging multiple numbers together.
         */
        fun sanitizeSmsPhones(phones: List<String>): List<String> {
            return phones
                .flatMap { it.split(',', ';') }
                .map { sanitizeSmsPhone(it) }
                .filter { it.isNotEmpty() }
                .distinct()
        }

        /**
         * Creates a zero-permission native SMS composer Intent using ACTION_SENDTO (`smsto:`).
         * Supports single or semicolon-separated multi-recipient drafts and optionally targets
         * Google Messages directly (`com.google.android.apps.messaging`).
         * Complies with Google Play Creator Program rules (no SEND_SMS permission required).
         */
        fun buildGoogleMessagesIntent(
            phones: List<String>,
            message: String,
            preferGoogleMessages: Boolean = true
        ): Intent {
            val cleanPhones = sanitizeSmsPhones(phones)
            val joined = cleanPhones.joinToString(";")
            val uri = if (joined.isNotEmpty()) Uri.parse("smsto:$joined") else Uri.parse("smsto:")
            return Intent(Intent.ACTION_SENDTO, uri).apply {
                if (joined.isNotEmpty()) {
                    putExtra("address", joined)
                }
                putExtra("sms_body", message)
                putExtra(Intent.EXTRA_TEXT, message)
                if (preferGoogleMessages) {
                    setPackage(GOOGLE_MESSAGES_PACKAGE)
                }
            }
        }

        /**
         * Creates a zero-permission native SMS composer Intent using ACTION_SENDTO (`smsto:`).
         * Preserves comma/semicolon-separated multi-recipient phone lists cleanly.
         */
        fun buildSmsIntent(phone: String, message: String): Intent {
            return buildGoogleMessagesIntent(
                phones = listOf(phone),
                message = message,
                preferGoogleMessages = false
            )
        }

        /**
         * Launches Google Messages pre-filled with recipient(s) and message text, with clean fallbacks:
         * 1. Google Messages (`com.google.android.apps.messaging`) via ACTION_SENDTO (`smsto:`)
         * 2. Default SMS app via ACTION_SENDTO (`smsto:`)
         * 3. ACTION_VIEW (`sms:`) for OEM messaging apps that don't handle `smsto:`
         * 4. ACTION_SEND (`text/plain`) share chooser for tablets or devices without an SMS app
         */
        fun launchGoogleMessagesComposer(
            context: Context,
            phones: List<String>,
            message: String,
            chooserTitle: String = "Send via Google Messages"
        ): SmsLaunchResult {
            val activeActivity = (context as? Activity) ?: foregroundActivityRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }
            val launchCtx: Context = activeActivity ?: context
            val cleanPhones = sanitizeSmsPhones(phones)
            val joined = cleanPhones.joinToString(";")
            val pm = launchCtx.packageManager

            if (activeActivity == null) {
                pendingSmsHandoff = PendingSmsHandoff(
                    phones = cleanPhones,
                    message = message,
                    chooserTitle = chooserTitle
                )
            } else {
                pendingSmsHandoff = null
            }

            fun Intent.withSafeContextFlags(): Intent {
                if (launchCtx !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                return this
            }

            fun tryLaunch(intent: Intent): Boolean {
                val prepared = intent.withSafeContextFlags()
                return try {
                    launchCtx.startActivity(prepared)
                    true
                } catch (_: Exception) {
                    false
                }
            }

            // 1. Primary: Google Messages directly when installed or resolvable
            val gmIntent = buildGoogleMessagesIntent(cleanPhones, message, preferGoogleMessages = true)
            if (isGoogleMessagesInstalled(context) || gmIntent.resolveActivity(pm) != null) {
                if (cleanPhones.isNotEmpty() || gmIntent.resolveActivity(pm) != null) {
                    if (tryLaunch(gmIntent)) return SmsLaunchResult.OPENED_SMS
                }
            }

            // 2. Secondary: Generic ACTION_SENDTO smsto: (user's default SMS app)
            val primarySms = buildGoogleMessagesIntent(cleanPhones, message, preferGoogleMessages = false)
            if (cleanPhones.isNotEmpty()) {
                if (tryLaunch(primarySms)) return SmsLaunchResult.OPENED_SMS
            } else if (primarySms.resolveActivity(pm) != null) {
                if (tryLaunch(primarySms)) return SmsLaunchResult.OPENED_SMS
            }

            // 3. Tertiary: ACTION_VIEW sms: URI fallback
            val viewSmsUri = if (joined.isNotEmpty()) Uri.parse("sms:$joined") else Uri.parse("sms:")
            val viewSmsIntent = Intent(Intent.ACTION_VIEW, viewSmsUri).apply {
                putExtra("sms_body", message)
                putExtra(Intent.EXTRA_TEXT, message)
            }
            if (viewSmsIntent.resolveActivity(pm) != null && tryLaunch(viewSmsIntent)) {
                return SmsLaunchResult.OPENED_SMS
            }

            // 4. Fallback: Generic text share sheet (e.g. tablets, WhatsApp, Google Voice, Email)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, chooserTitle)
                putExtra(Intent.EXTRA_TEXT, message)
            }
            val chooser = Intent.createChooser(shareIntent, chooserTitle).withSafeContextFlags()
            if (tryLaunch(chooser)) {
                return SmsLaunchResult.OPENED_SHARE_CHOOSER
            }
            return SmsLaunchResult.NO_MESSAGING_APP
        }

        /**
         * Launches the device's native SMS composer (preferring Google Messages when installed)
         * with clean fallbacks to default SMS app and text share chooser.
         */
        fun launchSmsComposer(
            context: Context,
            phone: String,
            message: String,
            chooserTitle: String = "Send via Google Messages"
        ): SmsLaunchResult {
            return launchGoogleMessagesComposer(
                context = context,
                phones = listOf(phone),
                message = message,
                chooserTitle = chooserTitle
            )
        }

        /**
         * Builds a structured, editable route update summary for SMS or push notifications.
         */
        fun buildRouteUpdateDispatchMessage(
            companyName: String,
            technicianName: String,
            dayOfWeek: String,
            stops: List<Customer>,
            customNote: String = ""
        ): String {
            val safeCompany = companyName.trim().ifBlank { "Rainbow Pools" }
            val safeTech = technicianName.trim().ifBlank { "Field Technician" }
            val safeDay = dayOfWeek.trim().ifBlank { "Today" }
            val sb = StringBuilder()
            sb.append("[$safeCompany] $safeDay Route Update for $safeTech (${stops.size} stop")
            if (stops.size != 1) sb.append("s")
            sb.append(")")
            val trimmedNote = customNote.trim()
            if (trimmedNote.isNotEmpty()) {
                sb.append("\nNote: ").append(trimmedNote)
            }
            if (stops.isNotEmpty()) {
                sb.append("\nUpdated Stop Order:")
                val maxListed = 10
                stops.take(maxListed).forEachIndexed { idx, customer ->
                    val shortAddr = customer.address.substringBefore(",").trim().ifBlank { customer.address.trim() }
                    sb.append("\n${idx + 1}. ${customer.name.trim()}")
                    if (shortAddr.isNotEmpty()) {
                        sb.append(" — ").append(shortAddr)
                    }
                }
                if (stops.size > maxListed) {
                    sb.append("\n+ ${stops.size - maxListed} more stops")
                }
            } else {
                sb.append("\nNo stops currently assigned for $safeDay.")
            }
            sb.append("\nOpen $safeCompany app for full gate codes & route map.")
            return sb.toString()
        }
    }

    fun isRuntimeNotificationPermissionGranted(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun areSystemNotificationsEnabled(): Boolean {
        return try {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        } catch (_: Exception) {
            true
        }
    }

    fun hasNotificationPermission(): Boolean {
        return isRuntimeNotificationPermissionGranted() && areSystemNotificationsEnabled()
    }

    fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val appointmentChannel = NotificationChannel(
                CHANNEL_APPOINTMENTS,
                "Appointment Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Reminders for scheduled pool visits and customer arrivals"
                enableVibration(true)
            }

            val scheduleChannel = NotificationChannel(
                CHANNEL_SCHEDULE,
                "Schedule & Route Updates",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts regarding route optimizations, delays, and weather changes"
            }

            val dispatchChannel = NotificationChannel(
                CHANNEL_ROUTE_DISPATCH,
                "Technician Route Dispatch Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Instant push alerts when an assigned daily pool route is updated"
                enableVibration(true)
            }

            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            manager.createNotificationChannel(appointmentChannel)
            manager.createNotificationChannel(scheduleChannel)
            manager.createNotificationChannel(dispatchChannel)
        }
    }

    fun showRouteUpdatedNotification(
        technicianName: String,
        dayOfWeek: String,
        stopCount: Int,
        summary: String,
        customNote: String = ""
    ): Boolean {
        if (!hasNotificationPermission()) {
            return false
        }
        return try {
            createNotificationChannels()
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("extra_route_update_day", dayOfWeek)
                putExtra("extra_route_update_tech", technicianName)
            }
            val requestCode = (dayOfWeek.hashCode() and 0x7FFF) + 200
            val pendingIntent = PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val safeTech = technicianName.trim().ifBlank { "Field Technician" }
            val safeDay = dayOfWeek.trim().ifBlank { "Daily" }
            val stopSuffix = if (stopCount > 0) " ($stopCount stop${if (stopCount == 1) "" else "s"})" else ""
            val title = "$safeDay Route Updated — $safeTech"
            val shortText = customNote.trim().ifBlank {
                "Your $safeDay pool route$stopSuffix has been updated. Tap to view."
            }
            val expandedText = summary.trim().ifBlank { shortText }

            val notification = NotificationCompat.Builder(context, CHANNEL_ROUTE_DISPATCH)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(shortText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(expandedText))
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()

            val notifId = ((System.currentTimeMillis() and 0x3FFFFFFFL).toInt()).coerceAtLeast(1000)
            NotificationManagerCompat.from(context).notify(notifId, notification)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    fun sendAppointmentReminder(customerName: String, address: String, timeSlot: String = "Today's Route"): Boolean {
        if (!hasNotificationPermission()) return false
        return try {
            createNotificationChannels()
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_APPOINTMENTS)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Next Stop: $customerName")
                .setContentText("Service address: $address ($timeSlot)")
                .setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText("Next Stop: $customerName\nAddress: $address\nRemember to verify gate code and check pet warning before entering.")
                )
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()

            val notifId = ((System.currentTimeMillis() and 0x3FFFFFFFL).toInt()).coerceAtLeast(100)
            NotificationManagerCompat.from(context).notify(notifId, notification)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    fun sendScheduleChangeAlert(title: String, message: String): Boolean {
        if (!hasNotificationPermission()) return false
        return try {
            createNotificationChannels()
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                1,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_SCHEDULE)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()

            val notifId = (((System.currentTimeMillis() + 1) and 0x3FFFFFFFL).toInt()).coerceAtLeast(101)
            NotificationManagerCompat.from(context).notify(notifId, notification)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Posts a high-priority 1-tap notification that opens Google Messages pre-filled
     * with the target recipient(s) and message text. Ensures reliable handoff from the
     * Wi-Fi Direct portal even if Android 10+ background activity launch restrictions apply.
     */
    fun showGoogleMessagesHandoffNotification(
        recipientLabel: String,
        message: String,
        phones: List<String>
    ): Boolean {
        if (!hasNotificationPermission()) return false
        val cleanPhones = sanitizeSmsPhones(phones)
        if (cleanPhones.isEmpty()) return false
        return try {
            createNotificationChannels()
            val gmInstalled = isGoogleMessagesInstalled(context)
            val smsIntent = buildGoogleMessagesIntent(
                phones = cleanPhones,
                message = message,
                preferGoogleMessages = gmInstalled
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val requestCode = ((System.currentTimeMillis() and 0x7FFF).toInt()) + 500
            val pendingIntent = PendingIntent.getActivity(
                context,
                requestCode,
                smsIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val safeLabel = recipientLabel.trim().ifBlank { cleanPhones.first() }
            val appLabel = if (gmInstalled) "Google Messages" else "Phone SMS"
            val title = "Send via $appLabel — $safeLabel"
            val shortText = message.trim().ifBlank { "Tap to open pre-filled text message." }
            val phoneLine = if (cleanPhones.size == 1) cleanPhones[0] else "${cleanPhones.size} recipients"
            val expandedText = "To: $phoneLine\n$shortText"

            val notification = NotificationCompat.Builder(context, CHANNEL_ROUTE_DISPATCH)
                .setSmallIcon(android.R.drawable.sym_action_chat)
                .setContentTitle(title)
                .setContentText(shortText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(expandedText))
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setContentIntent(pendingIntent)
                .addAction(
                    android.R.drawable.ic_menu_send,
                    "Open $appLabel",
                    pendingIntent
                )
                .setAutoCancel(true)
                .build()

            val notifId = ((System.currentTimeMillis() and 0x3FFFFFFFL).toInt()).coerceAtLeast(2000)
            NotificationManagerCompat.from(context).notify(notifId, notification)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }
}
