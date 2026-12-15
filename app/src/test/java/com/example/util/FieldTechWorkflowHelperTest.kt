package com.example.util

import com.example.data.model.ChatChannel
import com.example.data.model.ChatMessage
import com.example.data.model.Customer
import com.example.data.model.RouteStop
import com.example.data.model.ServiceReport
import com.example.data.model.WeeklyProgressCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FieldTechWorkflowHelperTest {

    @Test
    fun skipStopNote_roundTripPreservesFieldsAndSanitizesDelimiters() {
        val now = 1_750_000_000_000L
        val encoded = FieldTechWorkflowHelper.encodeSkipStopNote(
            reason = "Locked Gate",
            note = "Padlock changed | back gate\nCall homeowner",
            photoUri = "content://com.example/proof_1.jpg",
            skippedAtMillis = now,
            skippedByTech = "Jake Miller"
        )

        assertTrue(FieldTechWorkflowHelper.isSkipStopNote(encoded))
        val parsed = FieldTechWorkflowHelper.parseSkipStopNote(encoded)
        assertNotNull(parsed)
        assertEquals("Locked Gate", parsed?.reason)
        assertEquals(now, parsed?.skippedAtMillis)
        assertEquals("Jake Miller", parsed?.skippedByTech)
        assertEquals("content://com.example/proof_1.jpg", parsed?.photoUri)
        assertFalse(parsed?.note.orEmpty().contains("|"))
        assertFalse(parsed?.note.orEmpty().contains("\n"))
        assertTrue(parsed?.note.orEmpty().contains("Padlock changed"))
    }

    @Test
    fun weeklyProgressCalculator_detectsSkippedStopAndClearsWhenCompleted() {
        val now = System.currentTimeMillis()
        val customer = Customer(
            id = "cust_skip_1",
            name = "Marcus Vance",
            phone = "813-555-0101",
            email = "marcus@example.com",
            address = "111 N Albany Ave",
            latitude = 27.95,
            longitude = -82.46,
            serviceDayOfWeek = "Monday",
            assignedTechnician = "Jake Miller"
        )
        val skipNote = FieldTechWorkflowHelper.encodeSkipStopNote(
            reason = "Dog / Pet Out",
            note = "Two shepherds in backyard",
            photoUri = "file:///proof.jpg",
            skippedAtMillis = now,
            skippedByTech = "Jake Miller"
        )
        val skippedStop = RouteStop(
            id = "stop_1",
            customerId = customer.id,
            dayOfWeek = "Monday",
            stopOrder = 1,
            isCompleted = false,
            completedAt = null,
            notes = skipNote
        )

        val skippedStatus = WeeklyProgressCalculator.evaluateStopCompletion(
            customer = customer,
            dayOfWeek = "Monday",
            allRouteStops = listOf(skippedStop),
            allReports = emptyList(),
            referenceTimeMillis = now
        )
        assertFalse(skippedStatus.isCheckedOff)
        assertTrue(skippedStatus.isSkipped)
        assertEquals("Dog / Pet Out", skippedStatus.skipReason)
        assertEquals("file:///proof.jpg", skippedStatus.skipPhotoUri)

        // Once serviced later, checked-off takes precedence
        val servicedStop = skippedStop.copy(
            isCompleted = true,
            completedAt = now + 60_000L,
            notes = ""
        )
        val completedStatus = WeeklyProgressCalculator.evaluateStopCompletion(
            customer = customer,
            dayOfWeek = "Monday",
            allRouteStops = listOf(servicedStop),
            allReports = emptyList(),
            referenceTimeMillis = now
        )
        assertTrue(completedStatus.isCheckedOff)
        assertFalse(completedStatus.isSkipped)
    }

    @Test
    fun buildLastVisitSnapshot_picksPriorDayReportOverTodayDraft() {
        val now = 1_750_000_000_000L
        val sevenDaysAgo = now - (7L * 24L * 60L * 60L * 1000L)
        val customer = Customer(
            id = "cust_snap_1",
            name = "Elena Vance",
            phone = "813-555-0102",
            email = "elena@example.com",
            address = "111 N Albany Ave",
            latitude = 27.95,
            longitude = -82.46,
            poolGallons = 15000,
            poolType = "Saltwater"
        )
        val todayReport = ServiceReport(
            id = "rep_today",
            customerId = customer.id,
            customerName = customer.name,
            address = customer.address,
            serviceTimestamp = now - 60_000L,
            pH = 7.2,
            freeChlorine = 4.0,
            totalAlkalinity = 95,
            technicianNotes = "Today draft"
        )
        val lastWeekReport = ServiceReport(
            id = "rep_last_week",
            customerId = customer.id,
            customerName = customer.name,
            address = customer.address,
            serviceTimestamp = sevenDaysAgo,
            pH = 7.8,
            freeChlorine = 1.5,
            totalAlkalinity = 100,
            cyanuricAcid = 50,
            saltPpm = 3100,
            filterPressurePsi = 24,
            liquidChlorineOz = 192.0, // 1.5 gal
            muriaticAcidOz = 16.0,
            technicianNotes = "Skimmer basket cracked, monitor next week"
        )

        val snapshot = FieldTechWorkflowHelper.buildLastVisitSnapshot(
            customer = customer,
            allReports = listOf(todayReport, lastWeekReport),
            nowMillis = now
        )
        assertNotNull(snapshot)
        assertEquals("7 days ago", snapshot?.relativeDateLabel)
        assertEquals(7.8, snapshot?.report?.pH ?: 0.0, 0.001)
        assertEquals(1.5, snapshot?.report?.freeChlorine ?: 0.0, 0.001)
        assertTrue(snapshot?.chemicalsSummary.orEmpty().contains("1.5 gal Cl"))
        assertTrue(snapshot?.chemicalsSummary.orEmpty().contains("16 oz Acid"))
        assertTrue(snapshot?.report?.technicianNotes.orEmpty().contains("Skimmer basket cracked"))

        val emptySnapshot = FieldTechWorkflowHelper.buildLastVisitSnapshot(
            customer = customer,
            allReports = emptyList(),
            nowMillis = now
        )
        assertNull(emptySnapshot)
    }

    @Test
    fun chatModels_roundTripUpgradedDedicatedPageFields() {
        val ch = ChatChannel(
            id = "ch_dispatch",
            name = "# Dispatch",
            isPinned = true
        )
        val chParsed = ChatChannel.fromJson(ch.toJson())
        assertNotNull(chParsed)
        assertTrue(chParsed?.isPinned == true)

        val msg = ChatMessage(
            id = "msg_1",
            channelId = "ch_dispatch",
            senderId = "tech_1",
            senderName = "Jake",
            text = "Pump leaking at Marcus Vance",
            attachmentUri = "file:///pump.jpg",
            attachmentType = "IMAGE",
            linkedCustomerId = "cust_1",
            linkedCustomerName = "Marcus Vance",
            linkedWorkOrderId = "wo_123",
            priority = ChatMessage.PRIORITY_URGENT,
            isPinned = true
        )
        val msgParsed = ChatMessage.fromJson(msg.toJson())
        assertNotNull(msgParsed)
        assertEquals("file:///pump.jpg", msgParsed?.attachmentUri)
        assertEquals("wo_123", msgParsed?.linkedWorkOrderId)
        assertEquals(ChatMessage.PRIORITY_URGENT, msgParsed?.priority)
        assertTrue(msgParsed?.isPinned == true)
    }
}
