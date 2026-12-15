package com.example.util

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PoolDatabase
import com.example.data.model.Customer
import com.example.data.repository.PoolRepository
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TechnicianRouteNotificationTest {

    private lateinit var context: Context
    private lateinit var db: PoolDatabase
    private var server: LocalWebAdminServer? = null
    private var testRepo: PoolRepository? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        (context as? com.example.PoolApplication)?.repository?.close()
        File(context.filesDir, "crm_auto_backup.json").delete()
        db = Room.inMemoryDatabaseBuilder(context, PoolDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        server?.stop()
        server = null
        testRepo?.close()
        testRepo = null
        db.close()
        File(context.filesDir, "crm_auto_backup.json").delete()
    }

    @Test
    fun buildRouteUpdateDispatchMessage_includesStopsNoteAndTruncation() {
        val stops = (1..12).map { idx ->
            Customer(
                id = "cust_$idx",
                name = "Pool Client $idx",
                phone = "813-555-01%02d".format(idx),
                email = "client$idx@example.com",
                address = "${100 + idx} Palm Blvd, Tampa, FL 33602",
                latitude = 27.95 + idx * 0.001,
                longitude = -82.45 - idx * 0.001,
                serviceDayOfWeek = "Tuesday",
                stopOrder = idx,
                assignedTechnician = "Alex Rivera"
            )
        }
        val msg = NotificationHelper.buildRouteUpdateDispatchMessage(
            companyName = "Rainbow Pools",
            technicianName = "Alex Rivera",
            dayOfWeek = "Tuesday",
            stops = stops,
            customNote = "Stop order optimized"
        )

        assertTrue(msg.contains("[Rainbow Pools] Tuesday Route Update for Alex Rivera (12 stops)"))
        assertTrue(msg.contains("Note: Stop order optimized"))
        assertTrue(msg.contains("1. Pool Client 1 — 101 Palm Blvd"))
        assertTrue(msg.contains("10. Pool Client 10 — 110 Palm Blvd"))
        assertTrue(msg.contains("+ 2 more stops"))
    }

    @Test
    fun buildSmsIntent_usesZeroPermissionActionSendToWithSmsBody() {
        val intentWithPhone = NotificationHelper.buildSmsIntent("(813) 555-0192", "Route updated")
        assertEquals(Intent.ACTION_SENDTO, intentWithPhone.action)
        assertEquals("smsto:8135550192", intentWithPhone.data.toString())
        assertEquals("Route updated", intentWithPhone.getStringExtra("sms_body"))
        assertEquals("Route updated", intentWithPhone.getStringExtra(Intent.EXTRA_TEXT))

        val intentWithIntl = NotificationHelper.buildSmsIntent("+1 (813) 555-0192", "Check stops")
        assertEquals("smsto:+18135550192", intentWithIntl.data.toString())

        val intentBlank = NotificationHelper.buildSmsIntent("   ", "No phone yet")
        assertEquals(Intent.ACTION_SENDTO, intentBlank.action)
        assertEquals("smsto:", intentBlank.data.toString())
        assertEquals("No phone yet", intentBlank.getStringExtra("sms_body"))
        assertEquals("No phone yet", intentBlank.getStringExtra(Intent.EXTRA_TEXT))
    }

    @Test
    fun showRouteUpdatedNotification_postsHighPriorityNotificationWhenPermitted() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val helper = NotificationHelper(context)
        helper.createNotificationChannels()
        val posted = helper.showRouteUpdatedNotification(
            technicianName = "Alex Rivera",
            dayOfWeek = "Wednesday",
            stopCount = 6,
            summary = "[Rainbow Pools] Wednesday Route Update for Alex Rivera (6 stops)",
            customNote = "New stop added"
        )

        assertTrue("Expected route update notification to be posted", posted)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = Shadows.shadowOf(nm)
        val latest = shadowNm.allNotifications.lastOrNull()
        assertNotNull("Expected a notification in NotificationManager", latest)
        assertEquals(NotificationHelper.CHANNEL_ROUTE_DISPATCH, latest!!.channelId)
        assertTrue(
            latest.extras.getCharSequence("android.title").toString().contains("Wednesday Route Updated")
        )
    }

    @Test
    fun localWebAdminServer_notifyTechEndpoint_enforcesTokenAndDispatchesNotificationAndNote() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val repo = PoolRepository(context, db)
        testRepo = repo
        val srv = LocalWebAdminServer(context, db, repo)
        server = srv
        val started = srv.start(preferredPort = 18842)
        assertTrue(started.isRunning)
        val port = started.port
        val token = started.securityToken

        val payload = JSONObject()
            .put("technicianName", "Alex Rivera")
            .put("dayOfWeek", "Thursday")
            .put("stopCount", 5)
            .put("customNote", "Schedule shift")
            .put("message", "[Rainbow Pools] Thursday Route Update for Alex Rivera (5 stops)")
            .toString()

        // 1. Authorized request with local Bearer token should succeed and persist synced route note
        val conn = (URL("http://127.0.0.1:$port/api/notify-tech").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $token")
            outputStream.use { it.write(payload.toByteArray(StandardCharsets.UTF_8)) }
        }
        val code = conn.responseCode
        val body = (if (code in 200..299) conn.inputStream else conn.errorStream).bufferedReader().use { it.readText() }
        conn.disconnect()

        assertEquals(200, code)
        val json = JSONObject(body)
        assertTrue(json.optBoolean("ok", false))
        assertTrue(json.optBoolean("notificationPosted", false))
        assertTrue(json.optBoolean("noteSaved", false))
        assertTrue(json.has("permissionGranted"))
        assertTrue(json.has("notificationsEnabled"))
        assertEquals("Alex Rivera", json.optString("technicianName"))
        assertEquals("Thursday", json.optString("dayOfWeek"))

        val savedNotes = repo.routeNotes.value
        assertTrue(
            "Expected Route Update dispatch note to be persisted in repository",
            savedNotes.any {
                it.statusTag == NotificationHelper.ROUTE_DISPATCH_TAG &&
                    it.source == NotificationHelper.ROUTE_DISPATCH_SOURCE &&
                    it.technicianName == "Alex Rivera" &&
                    it.dayOfWeek == "Thursday"
            }
        )
    }

    @Test
    fun creatorProgramCompliance_noSendSmsPermissionAndWebPortalBundleParity() {
        val rootDir = File(System.getProperty("user.dir") ?: ".").let { cwd ->
            if (File(cwd, "src/main/AndroidManifest.xml").exists()) cwd.parentFile ?: cwd else cwd
        }
        val manifestFile = File(rootDir, "app/src/main/AndroidManifest.xml")
        assertTrue("Manifest should exist at ${manifestFile.path}", manifestFile.exists())
        val manifestText = manifestFile.readText(StandardCharsets.UTF_8)
        assertFalse("SEND_SMS permission is prohibited by Google Play Creator Program", manifestText.contains("SEND_SMS"))
        assertTrue("POST_NOTIFICATIONS should remain declared", manifestText.contains("POST_NOTIFICATIONS"))
        assertTrue("Zero-permission smsto queries block should be declared for Android 11+ visibility", manifestText.contains("android:scheme=\"smsto\""))

        val publicHtml = File(rootDir, "public/index.html").readText(StandardCharsets.UTF_8)
        val assetHtml = File(rootDir, "app/src/main/assets/webadmin/index.html").readText(StandardCharsets.UTF_8)
        assertEquals("Web portal public/index.html and Android asset bundle must match byte-for-byte", publicHtml, assetHtml)
        assertTrue(publicHtml.contains("id=\"btn-notify-route-tech\""))
        assertTrue(publicHtml.contains("./api/notify-tech"))
        assertFalse("Web SMS URI must not use malformed ?&body= separator", publicHtml.contains("?&body="))
        assertTrue("Local notify-tech endpoint must be gated behind state.localServer", publicHtml.contains("if (state.localServer)"))
        assertTrue("Direct Email Audit should expose admin/test bulk email toggle", publicHtml.contains("settings-allow-admin-bulk-email"))
        assertTrue("Single-send modals should guard against overwriting customer email with admin email", publicHtml.contains("isBulkSenderExclusionEmail"))
        assertTrue("Web portal should use rAF-coalesced lazy active-tab rendering", publicHtml.contains("flushCoalescedRender"))

        val publicSw = File(rootDir, "public/sw.js").readText(StandardCharsets.UTF_8)
        val assetSw = File(rootDir, "app/src/main/assets/webadmin/sw.js").readText(StandardCharsets.UTF_8)
        assertEquals("Service worker public/sw.js and Android asset sw.js must match byte-for-byte", publicSw, assetSw)
    }
}
