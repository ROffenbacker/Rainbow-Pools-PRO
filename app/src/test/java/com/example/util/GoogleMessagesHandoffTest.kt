package com.example.util

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GoogleMessagesHandoffTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("rainbow_pools_sms_history_v1", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun sanitizeSmsPhones_preservesMultipleRecipientsAndDeduplicates() {
        val cleaned = NotificationHelper.sanitizeSmsPhones(
            listOf("(813) 555-0101", "+1 (813) 555-0102, 813-555-0103; (813) 555-0101", "   ")
        )
        assertEquals(listOf("8135550101", "+18135550102", "8135550103"), cleaned)
    }

    @Test
    fun buildGoogleMessagesIntent_targetsGoogleMessagesWithSemicolonUri() {
        val intent = NotificationHelper.buildGoogleMessagesIntent(
            phones = listOf("+1 (813) 555-0101", "+1 (813) 555-0102"),
            message = "Pool tech is on the way!",
            preferGoogleMessages = true
        )

        assertEquals(Intent.ACTION_SENDTO, intent.action)
        assertEquals("smsto:+18135550101;+18135550102", intent.dataString)
        assertEquals(NotificationHelper.GOOGLE_MESSAGES_PACKAGE, intent.`package`)
        assertEquals("Pool tech is on the way!", intent.getStringExtra("sms_body"))
        assertEquals("Pool tech is on the way!", intent.getStringExtra(Intent.EXTRA_TEXT))
    }

    @Test
    fun buildSmsIntent_doesNotMergeCommaSeparatedNumbersIntoOne() {
        val intent = NotificationHelper.buildSmsIntent(
            phone = "+18135550101,+18135550102",
            message = "Weather delay notice"
        )

        assertEquals(Intent.ACTION_SENDTO, intent.action)
        assertEquals("smsto:+18135550101;+18135550102", intent.dataString)
        assertNull(intent.`package`)
        assertEquals("Weather delay notice", intent.getStringExtra("sms_body"))
    }

    @Test
    fun recordGoogleMessagesHandoff_persistsWifiDirectAndPhoneEntries() {
        SmsAlertService.recordGoogleMessagesHandoff(
            context = context,
            recipientName = "Marcus & Elena",
            phone = "813-555-0142",
            recipientType = "customer",
            message = "Hi Marcus & Elena, your Rainbow Pools tech is on the way!",
            viaWifiDirect = true
        )

        val history = SmsAlertService.loadHistory(context)
        assertTrue(history.isNotEmpty())
        val latest = history.first()
        assertEquals("Marcus & Elena", latest.recipientName)
        assertEquals("+18135550142", latest.phone)
        assertEquals("Google Messages (Wi-Fi Direct)", latest.channel)
        assertEquals("Opened Google Messages", latest.status)
        assertTrue(latest.preview.contains("Rainbow Pools"))
    }
}
