package com.example.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity

class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_APPOINTMENTS = "pool_appointments_channel"
        const val CHANNEL_SCHEDULE = "pool_schedule_channel"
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

            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(appointmentChannel)
            manager.createNotificationChannel(scheduleChannel)
        }
    }

    fun sendAppointmentReminder(customerName: String, address: String, timeSlot: String = "Today's Route") {
        try {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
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

            NotificationManagerCompat.from(context).notify(System.currentTimeMillis().toInt(), notification)
        } catch (e: SecurityException) {
            // Android 13+ permission may need user grant
        }
    }

    fun sendScheduleChangeAlert(title: String, message: String) {
        try {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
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

            NotificationManagerCompat.from(context).notify((System.currentTimeMillis() + 1).toInt(), notification)
        } catch (e: SecurityException) {
            // Android 13+ permission check
        }
    }
}
