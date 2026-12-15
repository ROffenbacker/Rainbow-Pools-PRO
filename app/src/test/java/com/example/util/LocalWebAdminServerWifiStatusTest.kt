package com.example.util

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PoolDatabase
import com.example.data.model.Customer
import com.example.data.repository.PoolRepository
import com.example.service.LocalWebServerService
import com.example.ui.screens.buildCustomerSearchHaystack
import com.example.ui.screens.matchesSearchTokens
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
class LocalWebAdminServerWifiStatusTest {

    private lateinit var context: Context
    private lateinit var db: PoolDatabase
    private lateinit var repo: PoolRepository
    private var server: LocalWebAdminServer? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, PoolDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = PoolRepository(context, db)
    }

    @After
    fun tearDown() {
        runCatching { server?.stop() }
        db.close()
    }

    @Test
    fun notificationCopy_showsStandbyWhenWifiDisconnected_neverStaleIp() {
        val standbyState = LocalWebServerState(
            isRunning = true,
            isWifiConnected = false,
            activeWifiIp = "",
            url = "",
            httpsUrl = "",
            sslEnabled = true
        )
        val (title, subtitle) = LocalWebServerService.formatNotificationCopy(standbyState)
        assertTrue("Expected Standby title, got: $title", title.contains("Standby", ignoreCase = true))
        assertTrue("Expected No Wi-Fi indicator, got: $title", title.contains("No Wi-Fi", ignoreCase = true))
        assertFalse("Standby subtitle must never display a stale IP", subtitle.contains("192.168."))

        val liveState = LocalWebServerState(
            isRunning = true,
            isWifiConnected = true,
            activeWifiIp = "192.168.4.206",
            url = "http://192.168.4.206:8765",
            httpsUrl = "https://192.168.4.206:8766",
            sslEnabled = true
        )
        val (liveTitle, liveSubtitle) = LocalWebServerService.formatNotificationCopy(liveState)
        assertTrue("Expected LIVE title, got: $liveTitle", liveTitle.contains("LIVE"))
        assertTrue("Expected live HTTPS URL, got: $liveSubtitle", liveSubtitle.contains("https://192.168.4.206:8766"))
    }

    @Test
    fun updateWifiNetworkState_clearsStaleLanUrlsOnDisconnect_andRestoresOnReconnect() {
        val srv = LocalWebAdminServer(context, db, repo)
        server = srv
        val started = srv.start(preferredPort = 18765)
        assertTrue(started.isRunning)

        // Simulate connecting to office Wi-Fi
        val live = srv.updateWifiNetworkState(
            wifiConnectedOverride = true,
            wifiIpsOverride = listOf("192.168.4.206")
        )
        assertTrue(live.isLiveOnWifi)
        assertEquals("192.168.4.206", live.activeWifiIp)
        assertTrue(live.url.startsWith("http://192.168.4.206:"))
        assertTrue(live.preferredUrl.contains("192.168.4.206"))

        // Simulate leaving Wi-Fi (switching to 5G cellular)
        val standby = srv.updateWifiNetworkState(
            wifiConnectedOverride = false,
            wifiIpsOverride = emptyList()
        )
        assertTrue(standby.isRunning)
        assertFalse(standby.isWifiConnected)
        assertFalse(standby.isLiveOnWifi)
        assertEquals("", standby.activeWifiIp)
        assertTrue("Loopback stays bound for local device WebView", standby.url.startsWith("http://127.0.0.1:"))
        assertFalse("Standby URL must never retain stale LAN IP", standby.url.contains("192.168."))
        assertEquals("", standby.httpsUrl)
        assertEquals("", standby.preferredUrl)
        assertTrue(standby.networkStatusLabel.contains("Standby", ignoreCase = true))

        // Simulate reconnecting to a different Wi-Fi network
        val reconnected = srv.updateWifiNetworkState(
            wifiConnectedOverride = true,
            wifiIpsOverride = listOf("10.0.0.44")
        )
        assertTrue(reconnected.isLiveOnWifi)
        assertEquals("10.0.0.44", reconnected.activeWifiIp)
        assertTrue(reconnected.preferredUrl.contains("10.0.0.44"))
    }

    @Test
    fun hostedDeployZipBundle_containsPublicSiteAndHostingConfigs() {
        val zipBytes = LocalWebAdminServer.buildHostedDeployZipBytes(context)
        assertTrue("ZIP bundle should be non-empty", zipBytes.size > 1000)
        val entries = mutableSetOf<String>()
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries.add(entry.name)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        assertTrue("Missing root index.html", "index.html" in entries)
        assertTrue("Missing root _redirects", "_redirects" in entries)
        assertTrue("Missing public/index.html", "public/index.html" in entries)
        assertTrue("Missing public/_redirects", "public/_redirects" in entries)
        assertTrue("Missing firebase.json", "firebase.json" in entries)
        assertTrue("Missing netlify.toml", "netlify.toml" in entries)
        assertTrue("Missing HOSTING_QUICKSTART.txt", "HOSTING_QUICKSTART.txt" in entries)
    }

    @Test
    fun customerSearchIndex_supportsFastMultiTokenMatching() {
        val sample = Customer(
            id = "c1",
            name = "Robert Offenbacker",
            phone = "813-555-0192",
            email = "robert@example.com",
            address = "5350 Bogdonoff Dr, Seffner, FL",
            latitude = 27.98,
            longitude = -82.27,
            gateCode = "#4489",
            poolType = "Saltwater",
            assignedTechnician = "Alex Martinez",
            notes = "Dog in backyard, check skimmer basket"
        )
        val haystack = buildCustomerSearchHaystack(sample)
        assertTrue(matchesSearchTokens(haystack, listOf("robert", "salt")))
        assertTrue(matchesSearchTokens(haystack, listOf("4489", "seffner")))
        assertTrue(matchesSearchTokens(haystack, listOf("alex", "skimmer")))
        assertFalse(matchesSearchTokens(haystack, listOf("robert", "chlorine")))
    }
}
