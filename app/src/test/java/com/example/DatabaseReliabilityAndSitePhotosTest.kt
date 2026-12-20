package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PoolDatabase
import com.example.data.model.CompanyBranding
import com.example.data.model.Customer
import com.example.data.model.EquipmentCategory
import com.example.data.model.PoolEquipment
import com.example.util.BackupManager
import com.example.util.CustomerSitePhoto
import com.example.util.EquipmentProfileEngine
import com.example.util.SitePhotoCategory
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class DatabaseReliabilityAndSitePhotosTest {

    @Test
    fun companyBranding_roundTripsEnterpriseFields_andHandlesLegacyJson() {
        val modern = CompanyBranding(
            companyName = "Rainbow Pools Unlimited",
            primaryColorHex = "#0891B2",
            secondaryColorHex = "#081D38",
            accentColorHex = "#F5BD02",
            tagline = "Certified Residential & Commercial Pool Care",
            licenseNumber = "CPC1459821",
            websiteUrl = "https://rainbowpoolsunlimited.com",
            officeAddress = "5350 Bogdonoff Drive, Seffner FL 33584",
            isCustomThemeEnabled = true
        )
        val parsed = CompanyBranding.fromJson(modern.toJson())
        assertEquals(modern.tagline, parsed.tagline)
        assertEquals(modern.licenseNumber, parsed.licenseNumber)
        assertEquals(modern.websiteUrl, parsed.websiteUrl)
        assertEquals(modern.officeAddress, parsed.officeAddress)
        assertTrue(parsed.isCustomThemeEnabled)

        val legacyJson = JSONObject().apply {
            put("companyName", "Legacy Pools")
            put("primaryColorHex", "#0284C7")
        }
        val legacyParsed = CompanyBranding.fromJson(legacyJson)
        assertEquals("Legacy Pools", legacyParsed.companyName)
        assertEquals("", legacyParsed.tagline)
        assertEquals("", legacyParsed.licenseNumber)
        assertEquals("", legacyParsed.websiteUrl)
        assertEquals("", legacyParsed.officeAddress)
    }

    @Test
    fun siteLocationPhotos_areSeparatedFromHardwareEquipmentAndReminders() {
        val cust = Customer(
            id = "cust_alpha",
            name = "Alpha Pool",
            email = "alpha@example.com",
            phone = "5551234567",
            address = "100 Main St",
            latitude = 0.0,
            longitude = 0.0
        )
        val siteRecord = PoolEquipment(
            id = EquipmentCategory.sitePhotoRecordId(cust.id),
            customerId = cust.id,
            category = EquipmentCategory.SITE_LOCATION_PHOTO,
            warrantyExpirationMillis = System.currentTimeMillis() - 86_400_000L, // Should still be ignored!
            photoUrisJson = EquipmentProfileEngine.serializeSitePhotos(
                listOf(
                    CustomerSitePhoto(
                        id = "sph_1",
                        uri = "content://com.example.fileprovider/photos/gate.jpg",
                        thumbDataUrl = "data:image/jpeg;base64,/9j/4AAQ",
                        category = SitePhotoCategory.GATE_ENTRY,
                        caption = "Side gate keypad left of garage",
                        takenAtMillis = 1_700_000_000_000L,
                        uploadedBy = "Office"
                    ),
                    CustomerSitePhoto(
                        id = "sph_2",
                        uri = "content://com.example.fileprovider/photos/pad.jpg",
                        category = SitePhotoCategory.EQUIPMENT_PAD,
                        caption = "Main Pentair equipment pad",
                        takenAtMillis = 1_700_000_100_000L,
                        uploadedBy = "Robert"
                    )
                )
            )
        )
        val pump = PoolEquipment(
            id = "eq_pump_1",
            customerId = cust.id,
            category = EquipmentCategory.PUMP,
            manufacturer = "Pentair",
            modelNumber = "IntelliFlo3"
        )

        assertTrue(EquipmentCategory.isSitePhotoRecord(siteRecord))
        assertFalse(EquipmentCategory.isSitePhotoRecord(pump))

        val parsedPhotos = EquipmentProfileEngine.parseSitePhotos(siteRecord.photoUrisJson)
        assertEquals(2, parsedPhotos.size)
        assertEquals("Main Pentair equipment pad", parsedPhotos.first().caption)
        assertEquals(SitePhotoCategory.EQUIPMENT_PAD, parsedPhotos.first().category)
        assertFalse(parsedPhotos.first().category.isLocationGroup)
        assertTrue(parsedPhotos.last().category.isLocationGroup)

        val reminders = EquipmentProfileEngine.evaluateRemindersForEquipment(
            listOf(siteRecord, pump),
            mapOf(cust.id to cust.name)
        )
        assertEquals(0, reminders.size)

        val summary = EquipmentProfileEngine.evaluatePortfolioEquipmentIntelligence(
            listOf(siteRecord, pump),
            listOf(cust)
        )
        assertEquals(1, summary.totalEquipmentCount)

        val notes = EquipmentProfileEngine.synthesizeEquipmentNotes(listOf(siteRecord, pump))
        assertTrue(notes.contains("Pentair IntelliFlo3"))
        assertFalse(notes.contains("SITE_LOCATION_PHOTO"))
    }

    @Test
    fun backupManager_verifiesSha256Integrity_blocksShrink_andFallsBackToRollingSlot(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, PoolDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            assertTrue(PoolDatabase.verifyDatabaseIntegrity(db))

            // 1. Checksum detects tampering
            val healthyJson = JSONObject().apply {
                put("customers", JSONArray().put(JSONObject().put("id", "c1")).put(JSONObject().put("id", "c2")).put(JSONObject().put("id", "c3")))
                put("invoices", JSONArray().put(JSONObject().put("id", "i1")).put(JSONObject().put("id", "i2")))
                put("reports", JSONArray())
            }
            BackupManager.attachIntegrityEnvelope(healthyJson, nowMillis = 123456L)
            assertTrue(BackupManager.verifyBackupIntegrity(healthyJson))

            val tampered = JSONObject(healthyJson.toString())
            tampered.getJSONArray("customers").remove(0)
            assertFalse(BackupManager.verifyBackupIntegrity(tampered))

            // 2. Anti-shrink guard blocks >50% drop
            val shrunkCandidate = JSONObject().apply {
                put("customers", JSONArray().put(JSONObject().put("id", "c1")))
                put("invoices", JSONArray().put(JSONObject().put("id", "i1")).put(JSONObject().put("id", "i2")))
                put("reports", JSONArray())
            }
            assertTrue(BackupManager.isSuspiciousShrink(healthyJson, shrunkCandidate))
            assertFalse(BackupManager.isSuspiciousShrink(healthyJson, healthyJson))

            // 3. Fallback read uses rolling slot when primary backup is corrupted
            val primaryFile = File(context.filesDir, "crm_auto_backup.json")
            val backupDir = File(context.filesDir, "backups").apply { mkdirs() }
            val slot1 = File(backupDir, "crm_backup_slot_1.json")
            primaryFile.writeText("{CORRUPT_JSON!!!")
            val fallbackPayload = JSONObject().apply {
                put("customers", JSONArray().put(JSONObject().put("id", "c1")))
                put("work_orders", JSONArray().put(JSONObject().put("id", "wo_recovered")))
            }
            BackupManager.attachIntegrityEnvelope(fallbackPayload)
            slot1.writeText(fallbackPayload.toString())

            val recoveredWo = BackupManager.readAutoBackupWorkOrdersJson(context)
            assertNotNull(recoveredWo)
            assertTrue(recoveredWo!!.contains("wo_recovered"))

            primaryFile.delete()
            slot1.delete()
        } finally {
            db.close()
        }
    }
}
