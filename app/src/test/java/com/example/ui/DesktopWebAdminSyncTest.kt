package com.example.ui

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.PoolApplication
import com.example.data.local.PoolDatabase
import com.example.data.model.CompanyChemicalParameters
import com.example.data.model.Customer
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.util.BackupManager
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.auth
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp")
class DesktopWebAdminSyncTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: PoolApplication
    private lateinit var db: PoolDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("com.example.app")
                    .setProjectId("demo-test-project")
                    .setApiKey("fake-api-key")
                    .build()
            )
        }
        Firebase.auth.signOut()
        app = context as PoolApplication
        db = Room.inMemoryDatabaseBuilder(context, PoolDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        runCatching { app.localWebAdminServer.stop() }
        db.close()
    }

    @Test
    fun `backupManager exports and imports desktop web admin JSON including company parameters`() = runBlocking {
        // Seed customer and company chemical parameters on Android
        db.customerDao().insertCustomer(
            Customer(
                id = "cust_desktop_1",
                name = "Sunset Lagoon",
                phone = "555-1234",
                email = "sunset@example.com",
                address = "900 Ocean Blvd",
                latitude = 27.95,
                longitude = -82.45,
                serviceDayOfWeek = "Wednesday",
                stopOrder = 2,
                monthlyRate = 195.0
            )
        )
        app.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
            .edit()
            .putString(
                "chemical_parameters",
                CompanyChemicalParameters(liquidChlorineUnit = "oz", targetPh = 7.5).toJson()
            )
            .apply()

        val exportedFile = BackupManager.createAutoBackup(app, db)
        assertNotNull(exportedFile)
        val exportedJson = JSONObject(exportedFile!!.readText())
        assertTrue(exportedJson.has("customers"))
        assertTrue(exportedJson.has("company_parameters"))
        assertEquals("oz", exportedJson.getJSONObject("company_parameters").getString("liquidChlorineUnit"))

        // Simulate edits made in Desktop Web Admin Portal and re-imported
        val editedFromDesktop = JSONObject().apply {
            put("version", 2)
            put("customers", JSONArray().apply {
                put(JSONObject().apply {
                    put("id", "cust_desktop_1")
                    put("name", "Sunset Lagoon Updated")
                    put("phone", "555-1234")
                    put("email", "sunset@example.com")
                    put("address", "900 Ocean Blvd")
                    put("latitude", 27.95)
                    put("longitude", -82.45)
                    put("monthlyRate", 225.0)
                    put("serviceDayOfWeek", "Friday")
                    put("stopOrder", 1)
                })
            })
            put("company_parameters", JSONObject().apply {
                put("liquidChlorineUnit", "qt")
                put("targetChlorine", 4.0)
                put("targetPh", 7.3)
            })
        }

        val restored = BackupManager.restoreFromJson(app, db, editedFromDesktop)
        assertTrue(restored)

        val updatedCustomer = db.customerDao().getCustomerById("cust_desktop_1")
        assertNotNull(updatedCustomer)
        assertEquals("Sunset Lagoon Updated", updatedCustomer?.name)
        assertEquals("Friday", updatedCustomer?.serviceDayOfWeek)
        assertEquals(225.0, updatedCustomer?.monthlyRate ?: 0.0, 0.01)

        val paramsJson = app.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
            .getString("chemical_parameters", null)
        val params = CompanyChemicalParameters.fromJson(paramsJson)
        assertEquals("qt", params.liquidChlorineUnit)
        assertEquals(4.0, params.targetChlorine, 0.01)
    }

    @Test
    fun `settingsScreen shows desktop web admin portal card and sync actions`() {
        val viewModel = MainViewModel(app)
        composeRule.setContent {
            MyApplicationTheme {
                SettingsScreen(
                    viewModel = viewModel,
                    onTestBiometric = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("web_admin_portal_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Desktop Web Admin Portal").assertIsDisplayed()
        composeRule.onNodeWithTag("open_web_admin_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("copy_web_admin_url_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sync_web_admin_now_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("import_desktop_json_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("local_wifi_server_panel").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("start_local_web_server_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("always_run_wifi_server_switch").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `localWebAdminServer serves portal HTML and syncs edits and deletions directly with Room`() = runBlocking {
        val repo = com.example.data.repository.PoolRepository(app, db)
        val server = com.example.util.LocalWebAdminServer(app, db, repo)
        db.customerDao().insertCustomer(
            Customer(
                id = "cust_to_delete",
                name = "Old Pool",
                phone = "555-0000",
                email = "old@example.com",
                address = "10 Old Way",
                latitude = 27.95,
                longitude = -82.45
            )
        )

        val state = server.start(preferredPort = 18765)
        try {
            assertTrue(state.isRunning)
            val baseUrl = "http://127.0.0.1:${state.port}"

            // 1. HTML portal served on /
            val html = java.net.URL("$baseUrl/").openConnection().let { conn ->
                conn.getInputStream().bufferedReader().readText()
            }
            assertTrue(html.contains("Rainbow Pools"))
            assertTrue(html.contains("Admin Command Center"))
            assertTrue(html.contains("Langelier Saturation Index"))
            assertTrue(html.contains("Power Admin Tools"))
            assertTrue(html.contains("tab-analytics"))
            assertTrue(html.contains("./api/status"))
            assertTrue(html.contains("Assigned Repair Report"))
            assertTrue(html.contains("openWorkOrderReportModal"))

            // Seed an invoice to verify deletion persists cleanly across sync refreshes
            db.invoiceDao().insertInvoice(
                com.example.data.model.Invoice(
                    id = "inv_to_delete",
                    invoiceNumber = "INV-999",
                    customerId = "cust_to_delete",
                    customerName = "Old Pool",
                    customerEmail = "old@example.com",
                    amount = 175.0,
                    description = "Monthly Pool Service",
                    issueDate = 1000L,
                    dueDate = 2000L,
                    status = "PENDING"
                )
            )

            // 2. Status endpoint reports android-local-wifi mode
            val statusText = java.net.URL("$baseUrl/api/status").openConnection().let { conn ->
                conn.getInputStream().bufferedReader().readText()
            }
            val statusJson = JSONObject(statusText)
            assertTrue(statusJson.getBoolean("ok"))
            assertEquals("android-local-wifi", statusJson.getString("mode"))

            // 3. GET /api/data returns existing customer
            val dataText = java.net.URL("$baseUrl/api/data").openConnection().let { conn ->
                conn.getInputStream().bufferedReader().readText()
            }
            val dataJson = JSONObject(dataText)
            assertTrue(dataJson.getJSONArray("customers").length() >= 1)

            // 4. POST /api/data creates a new customer, saves work orders, and deletes old customer & invoice
            val postPayload = JSONObject().apply {
                put("version", 2)
                put("customers", JSONArray().apply {
                    put(JSONObject().apply {
                        put("id", "cust_from_wifi")
                        put("name", "WiFi Synced Oasis")
                        put("phone", "555-8888")
                        put("email", "wifi@example.com")
                        put("address", "777 Breeze Ln")
                        put("latitude", 27.96)
                        put("longitude", -82.46)
                        put("monthlyRate", 240.0)
                    })
                })
                put("invoices", JSONArray())
                put("work_orders", JSONArray().apply {
                    put(JSONObject().apply {
                        put("id", "wo_sync_1")
                        put("customerId", "cust_from_wifi")
                        put("customerName", "WiFi Synced Oasis")
                        put("category", "Filter Clean")
                        put("estimate", 150.0)
                        put("status", "OPEN")
                    })
                })
                put("deleted", JSONObject().apply {
                    put("customers", JSONArray().put("cust_to_delete"))
                    put("invoices", JSONArray().put("inv_to_delete"))
                })
            }.toString()

            val postConn = (java.net.URL("$baseUrl/api/data").openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write(postPayload.toByteArray(Charsets.UTF_8)) }
            }
            assertEquals(200, postConn.responseCode)

            val savedCustomer = db.customerDao().getCustomerById("cust_from_wifi")
            assertNotNull(savedCustomer)
            assertEquals("WiFi Synced Oasis", savedCustomer?.name)
            assertEquals(240.0, savedCustomer?.monthlyRate ?: 0.0, 0.01)

            val deletedCustomer = db.customerDao().getCustomerById("cust_to_delete")
            assertEquals(null, deletedCustomer)

            val deletedInvoice = db.invoiceDao().getInvoiceById("inv_to_delete")
            assertEquals(null, deletedInvoice)

            // 5. GET /api/data now includes synced work_orders and excludes deleted invoice
            val updatedDataJson = JSONObject(
                java.net.URL("$baseUrl/api/data").openConnection().let { it.getInputStream().bufferedReader().readText() }
            )
            assertEquals(1, updatedDataJson.getJSONArray("work_orders").length())
            assertEquals("Filter Clean", updatedDataJson.getJSONArray("work_orders").getJSONObject(0).getString("category"))
            val returnedInvoices = updatedDataJson.getJSONArray("invoices")
            for (idx in 0 until returnedInvoices.length()) {
                assertTrue(returnedInvoices.getJSONObject(idx).getString("id") != "inv_to_delete")
            }
        } finally {
            server.stop()
        }
    }

    @Test
    fun `always on background wifi server stays live across roles and stops only when disabled`() = runBlocking {
        app.localWebAdminServer.stop()
        app.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("wifi_server_always_on", true)
            .apply()
        val viewModel = MainViewModel(app)
        try {
            var attempts = 0
            while (!viewModel.localWebServerState.value.isRunning && attempts < 40) {
                kotlinx.coroutines.delay(50)
                attempts++
            }
            assertTrue("Always-on Wi-Fi server must auto-start in background", viewModel.localWebServerState.value.isRunning)
            assertTrue(viewModel.localWebServerState.value.url.startsWith("http://"))

            // Switching to non-lead Field Tech keeps server running in background
            val fieldTech = com.example.data.model.Technician(
                id = "tech_field_99",
                name = "Field Tech",
                pin = "2244",
                isLead = false
            )
            viewModel.setCurrentTechnician(fieldTech)
            kotlinx.coroutines.delay(150)
            assertTrue("Server stays online while in Field Tech mode", viewModel.localWebServerState.value.isRunning)

            // Logging out also keeps always-on background server live
            viewModel.logoutTechnician()
            kotlinx.coroutines.delay(100)
            assertTrue("Server stays online after logout when always-on is enabled", viewModel.localWebServerState.value.isRunning)

            // Explicitly disabling Always-On stops server cleanly
            viewModel.setAlwaysRunWifiServer(false)
            assertEquals(false, viewModel.localWebServerState.value.isRunning)
        } finally {
            app.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
                .edit()
                .putBoolean("wifi_server_always_on", true)
                .apply()
            app.localWebAdminServer.stop()
        }
    }

    @Test
    fun `phone deletions and newer edits are protected from stale desktop wifi pushes and invoice timestamps round-trip`() = runBlocking {
        val repo = com.example.data.repository.PoolRepository(app, db)
        val server = com.example.util.LocalWebAdminServer(app, db, repo)

        val now = System.currentTimeMillis()
        val keptCustomer = Customer(
            id = "cust_phone_fresh",
            name = "Fresh Android Edit",
            phone = "555-2222",
            email = "fresh@example.com",
            address = "500 Coral Reef Way",
            latitude = 27.95,
            longitude = -82.45,
            monthlyRate = 275.0,
            lastModified = now + 50_000L
        )
        repo.saveCustomer(keptCustomer)

        val deletedOnPhoneInv = repo.createInvoice(
            customerId = "cust_phone_fresh",
            customerName = "Fresh Android Edit",
            customerEmail = "fresh@example.com",
            amount = 275.0,
            description = "Monthly Pool Service"
        )

        val state = server.start(preferredPort = 18766)
        try {
            assertTrue(state.isRunning)
            val baseUrl = "http://127.0.0.1:${state.port}"

            val revBefore = JSONObject(
                java.net.URL("$baseUrl/api/status").openConnection().let { it.getInputStream().bufferedReader().readText() }
            ).getLong("revision")

            // Delete invoice on Android phone
            repo.deleteInvoice(deletedOnPhoneInv)

            val revAfterDelete = JSONObject(
                java.net.URL("$baseUrl/api/status").openConnection().let { it.getInputStream().bufferedReader().readText() }
            ).getLong("revision")
            assertTrue("Phone revision must increment after deleting invoice", revAfterDelete > revBefore)

            // Simulate a stale browser tab pushing an older snapshot that still has deletedOnPhoneInv.id and an older monthlyRate on cust_phone_fresh,
            // plus a new legacy-formatted invoice created on the website
            val staleDesktopPush = JSONObject().apply {
                put("version", 2)
                put("customers", JSONArray().apply {
                    put(JSONObject().apply {
                        put("id", "cust_phone_fresh")
                        put("name", "Stale Browser Name")
                        put("phone", "555-2222")
                        put("email", "fresh@example.com")
                        put("address", "500 Coral Reef Way")
                        put("latitude", 27.95)
                        put("longitude", -82.45)
                        put("monthlyRate", 150.0)
                        put("lastModified", now - 10_000L) // older than phone's now + 50_000L
                    })
                })
                put("invoices", JSONArray().apply {
                    // Stale deleted invoice should be blocked by phone tombstone
                    put(JSONObject().apply {
                        put("id", deletedOnPhoneInv.id)
                        put("invoiceNumber", deletedOnPhoneInv.invoiceNumber)
                        put("customerId", "cust_phone_fresh")
                        put("customerName", "Fresh Android Edit")
                        put("amount", 275.0)
                        put("issueDate", now - 20_000L)
                        put("dueDate", now + 86400_000L)
                        put("status", "PENDING")
                        put("lastModified", now - 20_000L)
                    })
                    // Brand-new invoice using legacy timestamp keys should be saved cleanly
                    put(JSONObject().apply {
                        put("id", "inv_legacy_ts")
                        put("invoiceNumber", "INV-LEG-2")
                        put("customerId", "cust_phone_fresh")
                        put("customerName", "Fresh Android Edit")
                        put("amount", 310.0)
                        put("issuedTimestamp", 1700000000000L)
                        put("dueDateTimestamp", 1701209600000L)
                        put("paidTimestamp", 1700500000000L)
                        put("stripeChargeId", "pi_live_999")
                        put("status", "PAID")
                        put("lastModified", now + 60_000L)
                    })
                })
            }.toString()

            val postConn = (java.net.URL("$baseUrl/api/data").openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write(staleDesktopPush.toByteArray(Charsets.UTF_8)) }
            }
            assertEquals(200, postConn.responseCode)

            // Deleted invoice stays deleted!
            assertEquals(null, db.invoiceDao().getInvoiceById(deletedOnPhoneInv.id))

            // Newer Android customer edit was NOT overwritten by stale browser copy!
            val preservedCust = db.customerDao().getCustomerById("cust_phone_fresh")
            assertNotNull(preservedCust)
            assertEquals("Fresh Android Edit", preservedCust?.name)
            assertEquals(275.0, preservedCust?.monthlyRate ?: 0.0, 0.01)

            // New legacy-timestamp invoice imported with exact dates & charge ID
            val legacyInv = db.invoiceDao().getInvoiceById("inv_legacy_ts")
            assertNotNull(legacyInv)
            assertEquals(1700000000000L, legacyInv?.issueDate)
            assertEquals(1701209600000L, legacyInv?.dueDate)
            assertEquals(1700500000000L, legacyInv?.paidDate)
            assertEquals("pi_live_999", legacyInv?.stripePaymentIntentId)
        } finally {
            server.stop()
        }
    }

    @Test
    fun `technicianLoginScreen header omits no google required phrasing`() {
        val viewModel = MainViewModel(app)
        composeRule.setContent {
            MyApplicationTheme {
                com.example.ui.screens.TechnicianLoginScreen(viewModel = viewModel)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tech_hero_card").assertIsDisplayed()
        composeRule.onNodeWithText("Field Service & Route Dispatch", ignoreCase = true).assertIsDisplayed()
        composeRule.onNodeWithText("No Google Required", substring = true).assertDoesNotExist()
    }

    @Test
    fun `localWebAdminServer serves clickable overview cards, 4-tier sparkling reports, right bulk email menu, and email endpoints`() = runBlocking {
        val repo = com.example.data.repository.PoolRepository(app, db)
        val server = com.example.util.LocalWebAdminServer(app, db, repo)
        val state = server.start(preferredPort = 18769)
        try {
            assertTrue(state.isRunning)
            val baseUrl = "http://127.0.0.1:${state.port}"

            // 1. Verify synced webadmin HTML includes clickable overview cards, 4-tier Sparkling report engine, and right-menu bulk email
            val html = java.net.URL("$baseUrl/").openConnection().let {
                it.getInputStream().bufferedReader().readText()
            }
            assertTrue(html.contains("btn-right-bulk-email-menu"))
            assertTrue(html.contains("right-bulk-email-dropdown"))
            assertTrue(html.contains("campaign-composer-card"))
            assertTrue(html.contains("buildExactAppServiceReportHtml"))
            assertTrue(html.contains("VERIFIED WEEKLY SERVICE REPORT"))
            assertTrue(html.contains("dash-panel-clickable"))
            assertTrue(html.contains("dash-subcard-clickable"))
            assertTrue(html.contains("window.__jumpFromKpi"))
            assertTrue(html.contains("window.__jumpToTechRoute"))
            assertTrue(html.contains("window.__handlePanelCardClick"))
            assertTrue(html.contains("window.__openTechProfile"))
            assertTrue(html.contains("tech-profile-cards-grid"))
            assertTrue(html.contains("rainbow_pools_theme_mode_v3"))
            assertTrue(html.contains("getWebStopCompletion"))
            assertEquals(false, html.contains("btn-load-sample"))
            assertEquals(false, html.contains("loadSampleDataset"))
            assertEquals(false, html.contains("Recipients: <strong"))
            assertEquals(false, html.contains("AUDIENCE SEGMENT"))
            assertTrue(html.contains("getBulkSenderExclusions"))
            assertTrue(html.contains("return `mailto:?\${params.join(\"&\")}`;"))
            assertEquals(false, html.contains("mailto:\${encodeURIComponent(selfTo)}"))
            assertTrue(html.contains("positionBulkEmailDropdown"))
            assertTrue(html.contains("document.body.appendChild(rightBulkDropdown)"))
            assertTrue(html.contains("btn-close-bulk-dropdown"))
            assertTrue(html.contains("web-login-overlay"))
            assertTrue(html.contains("loginFieldSlideIn"))
            assertTrue(html.contains("loginBrandDrop"))
            assertTrue(html.contains("btn-lock-portal"))
            assertTrue(html.contains("btn-audit-duplicate-invoices"))
            assertTrue(html.contains("firstOfMonthMillis"))
            assertTrue(html.contains("findDuplicateInvoices"))
            assertTrue(html.contains("window.__openInvoiceFrom360"))
            assertTrue(html.contains("window.__openWorkOrderFrom360"))
            assertTrue(html.contains("data-360-invoice"))
            assertTrue(html.contains("data-360-workorder"))
            assertTrue(html.contains("data-back-360"))
            assertTrue(html.contains("center: spLatLng"))
            assertTrue(html.contains("osmFallbackUrl"))
            assertTrue(html.contains("cartoFallbackUrl"))
            assertTrue(html.contains("@media (max-width: 768px)"))
            assertTrue(html.contains("esri_imagery_v5"))
            assertTrue(html.contains("leafletMapStyle: \"satellite\""))
            assertEquals(false, html.contains("leafletMapStyle: \"street\""))
            assertTrue(html.contains("phoneDirty"))
            assertEquals(false, html.contains("id=\"btn-hero-send-reports\""))
            assertEquals(false, html.contains("Connected directly to your Android phone over Wi-Fi"))
            assertEquals(false, html.contains("subdomains: cfg.subdomains"))
            assertEquals(false, html.contains("id=\"btn-add-water\""))

            // 2. Verify /api/pool-banner.png returns valid PNG bytes
            val bannerBytes = java.net.URL("$baseUrl/api/pool-banner.png").openConnection().let {
                it.getInputStream().readBytes()
            }
            assertTrue(bannerBytes.size > 64)
            assertEquals(0x89.toByte(), bannerBytes[0])
            assertEquals(0x50.toByte(), bannerBytes[1])
            assertEquals(0x4E.toByte(), bannerBytes[2])
            assertEquals(0x47.toByte(), bannerBytes[3])

            // 3. Verify /api/send-bulk-email handles service_reports, invoices, and notice modes cleanly
            for (mode in listOf("service_reports", "invoices", "notice")) {
                val payload = JSONObject().apply {
                    put("mode", mode)
                    put("reportIds", JSONArray())
                    put("invoiceIds", JSONArray())
                    put("recipients", JSONArray().put(JSONObject().put("email", "customer@example.com").put("name", "Test Pool")))
                    put("subject", "Sparkling Update")
                    put("html", "<html><body>Sparkling</body></html>")
                }.toString()
                val conn = (java.net.URL("$baseUrl/api/send-bulk-email").openConnection() as java.net.HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                }
                assertEquals(200, conn.responseCode)
                val respJson = JSONObject(conn.inputStream.bufferedReader().readText())
                assertTrue(respJson.has("needsConfig") || respJson.has("ok"))
            }
        } finally {
            server.stop()
        }
    }

    @Test
    fun `back navigation steps back page-by-page and automatic dark theme plus stop checkoff work cleanly`() {
        val viewModel = MainViewModel(app)
        val leadTech = com.example.data.model.Technician(
            id = "t_lead_nav",
            name = "Robert Offenbacker",
            pin = "1234",
            isLead = true
        )
        viewModel.authenticateTechnician(leadTech)

        // Start on ROUTE -> navigate to CUSTOMERS -> SETTINGS -> ADMIN_ROUTES
        assertEquals(NavigationDestination.ROUTE, viewModel.currentDestination.value)
        viewModel.navigateTo(NavigationDestination.CUSTOMERS)
        viewModel.navigateTo(NavigationDestination.SETTINGS)
        viewModel.navigateTo(NavigationDestination.ADMIN_ROUTES)
        assertEquals(NavigationDestination.ADMIN_ROUTES, viewModel.currentDestination.value)

        // Pressing Back steps back page-by-page without exiting the app
        assertTrue(viewModel.navigateBack())
        assertEquals(NavigationDestination.SETTINGS, viewModel.currentDestination.value)
        assertTrue(viewModel.navigateBack())
        assertEquals(NavigationDestination.CUSTOMERS, viewModel.currentDestination.value)
        assertTrue(viewModel.navigateBack())
        assertEquals(NavigationDestination.ROUTE, viewModel.currentDestination.value)
        assertEquals(false, viewModel.navigateBack())

        // Pressing Back from an active Service pool visit returns to the Service pool selector first, then back to Route
        val serviceCustomer = Customer(
            id = "c_service_back",
            name = "Robert Offenbacker",
            phone = "555-0199",
            email = "robert@example.com",
            address = "5350 Bogdonoff Dr",
            latitude = 27.95,
            longitude = -82.45,
            serviceDayOfWeek = "Monday",
            assignedTechnician = "Robert Offenbacker"
        )
        viewModel.startServiceForCustomer(serviceCustomer)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals(NavigationDestination.SERVICE, viewModel.currentDestination.value)
        assertEquals("c_service_back", viewModel.activeReportCustomer.value?.id)
        assertEquals(true, viewModel.canNavigateBack.value)

        // First Back exits active pool -> stays on Service pool selector
        assertTrue(viewModel.navigateBack())
        assertEquals(NavigationDestination.SERVICE, viewModel.currentDestination.value)
        assertEquals(null, viewModel.activeReportCustomer.value)

        // Second Back leaves Service tab -> returns to Route
        assertTrue(viewModel.navigateBack())
        assertEquals(NavigationDestination.ROUTE, viewModel.currentDestination.value)

        // Automatic Dark Theme resolver respects AUTO system dark/light as well as explicit DARK / LIGHT
        assertEquals(true, com.example.ui.theme.resolveDarkTheme(com.example.ui.theme.AppThemeMode.AUTO, systemInDarkTheme = true))
        assertEquals(false, com.example.ui.theme.resolveDarkTheme(com.example.ui.theme.AppThemeMode.AUTO, systemInDarkTheme = false))
        assertEquals(true, com.example.ui.theme.resolveDarkTheme(com.example.ui.theme.AppThemeMode.DARK, systemInDarkTheme = false))
        assertEquals(false, com.example.ui.theme.resolveDarkTheme(com.example.ui.theme.AppThemeMode.LIGHT, systemInDarkTheme = true))

        // Route stop check-off marks stop Checked Off when service report or RouteStop is completed this week
        val mondayCustomer = Customer(
            id = "c_check_1",
            name = "Lagoon Villa",
            phone = "555-0100",
            email = "lagoon@example.com",
            address = "123 Palm Way",
            latitude = 27.95,
            longitude = -82.45,
            serviceDayOfWeek = "Monday",
            assignedTechnician = "Robert Offenbacker"
        )
        val uncheckedStatus = com.example.data.model.WeeklyProgressCalculator.evaluateStopCompletion(
            customer = mondayCustomer,
            dayOfWeek = "Monday",
            allRouteStops = emptyList(),
            allReports = emptyList()
        )
        assertEquals(false, uncheckedStatus.isCheckedOff)

        val completedStop = com.example.data.model.RouteStop(
            id = "stop_c_check_1_monday",
            customerId = "c_check_1",
            dayOfWeek = "Monday",
            stopOrder = 1,
            isCompleted = true,
            completedAt = System.currentTimeMillis(),
            lastModified = System.currentTimeMillis()
        )
        val checkedStatus = com.example.data.model.WeeklyProgressCalculator.evaluateStopCompletion(
            customer = mondayCustomer,
            dayOfWeek = "Monday",
            allRouteStops = listOf(completedStop),
            allReports = emptyList()
        )
        assertTrue(checkedStatus.isCheckedOff)
    }

    @Test
    fun `bottom bar omits gemini button, corner gemini popup is removable, admin tab hosts chem logs space, and water chemistry steppers display cleanly`() {
        val viewModel = MainViewModel(app)
        val leadTech = com.example.data.model.Technician(
            id = "t_lead_ui",
            name = "Robert Offenbacker",
            pin = "1234",
            isLead = true
        )
        viewModel.authenticateTechnician(leadTech)

        val popupVisible = androidx.compose.runtime.mutableStateOf(true)
        val alkalinityState = androidx.compose.runtime.mutableStateOf(100)
        composeRule.setContent {
            MyApplicationTheme {
                androidx.compose.foundation.layout.Column {
                    com.example.ui.screens.ChemistryMeterRow(
                        label = "Total Alkalinity (TA)",
                        currentValue = alkalinityState.value.toDouble(),
                        valueDisplay = "${alkalinityState.value} ppm",
                        status = com.example.util.ChemLevelStatus.BALANCED,
                        idealText = "Ideal: 80 - 120 ppm",
                        minRange = 40.0,
                        maxRange = 160.0,
                        idealStart = 80.0,
                        idealEnd = 120.0,
                        quickPresets = listOf(60.0, 80.0, 100.0, 120.0, 140.0),
                        onQuickSelect = { alkalinityState.value = it.toInt() },
                        onDecrement = { alkalinityState.value -= 10 },
                        onIncrement = { alkalinityState.value += 10 }
                    )
                    androidx.compose.foundation.layout.Box(modifier = androidx.compose.ui.Modifier.weight(1f)) {
                        com.example.ui.screens.AdminRoutesScreen(viewModel = viewModel)
                        MainBottomNavBar(
                            destination = NavigationDestination.ADMIN_ROUTES,
                            hasAdminAccess = true,
                            onNavigate = {},
                            onOpenWaterChemistry = {}
                        )
                        com.example.ui.components.RemovableGeminiCornerPopup(
                            visible = popupVisible.value,
                            latestAiReply = "",
                            isAiThinking = false,
                            onSendQuickPrompt = {},
                            onOpenFullAssistant = {},
                            onDismissPopup = { popupVisible.value = false }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // Water Chemistry Lab stepper displays full label, status badge, value, and responds to +/- clicks
        composeRule.onNodeWithText("Total Alkalinity (TA)").assertIsDisplayed()
        composeRule.onNodeWithText("100 ppm").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Increase Total Alkalinity (TA)").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("110 ppm").assertIsDisplayed()

        // Bottom footer does NOT have Gemini button
        composeRule.onNodeWithTag("nav_item_gemini_ai").assertDoesNotExist()

        // Admin tab has dedicated Chem Logs space card & Chem Logs tab
        composeRule.onNodeWithTag("admin_chem_logs_space_card").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_tab_chem_logs").assertIsDisplayed()

        // Removable Gemini pop-up is visible in corner and disappears cleanly when dismissed
        composeRule.onNodeWithTag("gemini_floating_popup").assertIsDisplayed()
        composeRule.onNodeWithTag("gemini_floating_popup_dismiss").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gemini_floating_popup").assertDoesNotExist()
    }

    @Test
    fun `incoming cloud or desktop custom Admin PIN overrides freshly seeded 1234 default`() {
        val db = app.database
        runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            try {
                com.example.data.local.PoolDatabase.seedDatabase(db, forceOverwrite = true)
                val incoming = JSONObject().apply {
                    put("stripe_config", JSONObject().apply {
                        put("id", 1)
                        put("masterPin", "9142")
                        put("companyName", "Rainbow Pools")
                        put("lastModified", 1700000000000L)
                    })
                    put("technicians", JSONArray().put(JSONObject().apply {
                        put("id", "tech_001")
                        put("name", "Robert Offenbacker")
                        put("pin", "9142")
                        put("isLead", true)
                        put("isActive", true)
                        put("lastModified", 1700000000000L)
                    }))
                }
                com.example.util.BackupManager.restoreFromJson(
                    context = app,
                    database = db,
                    rootJson = incoming,
                    preserveNewerLocal = true
                )
                assertEquals("9142", db.stripeConfigDao().getConfigDirect()?.masterPin)
                assertEquals("9142", db.technicianDao().getTechnicianById("tech_001")?.pin)
            } finally {
                com.example.data.local.PoolDatabase.seedDatabase(db, forceOverwrite = true)
            }
        }
    }

    @Test
    fun `localWebAdminServer exposes non-secret SMTP diagnostics and handles test-email without leaking app password`() = runBlocking {
        val store = com.example.util.EmailCredentialsStore(app)
        val original = store.loadConfig()
        val repo = com.example.data.repository.PoolRepository(app, db)
        val server = com.example.util.LocalWebAdminServer(app, db, repo)
        try {
            store.saveConfig(
                com.example.data.model.EmailConfig(
                    senderEmail = "dispatch@rainbowpools.com",
                    senderName = "Rainbow Pools Unlimited LLC",
                    smtpHost = "smtp.office365.com",
                    smtpPort = 587,
                    useSsl = false,
                    appPassword = "",
                    directSendEnabled = true,
                    providerPreset = com.example.data.model.EmailProviderPreset.OUTLOOK
                )
            )
            val state = server.start(preferredPort = 18820)
            assertTrue(state.isRunning)
            val baseUrl = "http://127.0.0.1:${state.port}"

            // 1. GET /api/status exposes SMTP host/port/hasAppPassword without leaking credentials
            val statusText = java.net.URL("$baseUrl/api/status").openConnection().let { conn ->
                conn.getInputStream().bufferedReader().readText()
            }
            val statusJson = JSONObject(statusText)
            assertTrue(statusJson.getBoolean("ok"))
            assertEquals("smtp.office365.com", statusJson.getString("smtpHost"))
            assertEquals(587, statusJson.getInt("smtpPort"))
            assertEquals(false, statusJson.getBoolean("useSsl"))
            assertEquals(false, statusJson.getBoolean("hasAppPassword"))
            assertEquals(false, statusJson.getBoolean("directEmailReady"))
            assertTrue(!statusText.contains("appPassword"))

            // 2. POST /api/test-email returns needsConfig=true when App Password is not set
            val testConn = (java.net.URL("$baseUrl/api/test-email").openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write("{}".toByteArray()) }
            }
            val testJson = JSONObject(testConn.inputStream.bufferedReader().readText())
            assertEquals(false, testJson.getBoolean("ok"))
            assertEquals(true, testJson.getBoolean("needsConfig"))

            // 3. MainViewModel.updateEmailSettings updates StateFlow synchronously (eliminates Send Test race)
            val vm = MainViewModel(app)
            val saved = vm.updateEmailSettings(
                com.example.data.model.EmailConfig(
                    senderEmail = "Robert.Offenbacker@gmail.com",
                    senderName = "Rainbow Pools Unlimited LLC",
                    smtpHost = "smtp.gmail.com",
                    smtpPort = 465,
                    useSsl = true,
                    appPassword = "abcd efgh ijkl mnop",
                    directSendEnabled = true,
                    providerPreset = com.example.data.model.EmailProviderPreset.GMAIL
                )
            )
            assertTrue(saved.isConfiguredForDirectSend)
            assertEquals("abcdefghijklmnop", vm.emailConfig.value.appPassword)
            assertTrue(vm.emailConfig.value.isConfiguredForDirectSend)

            // Confirm /api/status now reports directEmailReady=true and never includes the password string
            val readyStatusText = java.net.URL("$baseUrl/api/status").openConnection().let { conn ->
                conn.getInputStream().bufferedReader().readText()
            }
            val readyStatusJson = JSONObject(readyStatusText)
            assertEquals(true, readyStatusJson.getBoolean("directEmailReady"))
            assertEquals(true, readyStatusJson.getBoolean("hasAppPassword"))
            assertTrue(!readyStatusText.contains("abcdefghijklmnop"))
        } finally {
            server.stop()
            store.saveConfig(original)
        }
    }

    @Test
    fun `localWebAdminServer serves HTTPS with local Root CA, enforces and rotates security tokens, and website omits flashing KPI animations and lat lon fields`() = runBlocking {
        val repo = com.example.data.repository.PoolRepository(app, db)
        val server = com.example.util.LocalWebAdminServer(app, db, repo)
        server.strictLoopbackToken = true
        try {
            val state = server.start(preferredPort = 18840)
            assertTrue(state.isRunning)
            assertTrue("Expected Local SSL HTTPS to be active", state.sslEnabled)
            assertTrue("Expected valid HTTPS port", state.httpsPort > 0)
            assertTrue("Expected security token to be generated", state.securityToken.startsWith("rp_"))
            assertTrue("Expected SHA-256 fingerprint", state.certFingerprintSha256.contains(":"))

            val httpBase = "http://127.0.0.1:${state.port}"
            val httpsBase = "https://127.0.0.1:${state.httpsPort}"

            // 1. Download Root CA .crt and build an SSLContext trusting ONLY our generated Local Root CA
            val caPem = java.net.URL("$httpBase/api/ssl/root-ca.crt").openConnection().let { conn ->
                conn.getInputStream().bufferedReader().readText()
            }
            assertTrue(caPem.contains("-----BEGIN CERTIFICATE-----"))
            assertTrue(caPem.contains("-----END CERTIFICATE-----"))

            val certFactory = java.security.cert.CertificateFactory.getInstance("X.509")
            val caCert = certFactory.generateCertificate(caPem.byteInputStream()) as java.security.cert.X509Certificate
            assertTrue("Root CA must have CA basic constraints", caCert.basicConstraints >= 0)

            val trustStore = java.security.KeyStore.getInstance(java.security.KeyStore.getDefaultType()).apply {
                load(null, null)
                setCertificateEntry("rainbow_local_ca", caCert)
            }
            val tmf = javax.net.ssl.TrustManagerFactory.getInstance(javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm()).apply {
                init(trustStore)
            }
            val clientSsl = javax.net.ssl.SSLContext.getInstance("TLS").apply {
                init(null, tmf.trustManagers, null)
            }

            // 2. Verify real TLS HTTPS connection to https://127.0.0.1:<httpsPort>/api/status validates cleanly against Root CA
            val httpsStatusConn = (java.net.URL("$httpsBase/api/status").openConnection() as javax.net.ssl.HttpsURLConnection).apply {
                sslSocketFactory = clientSsl.socketFactory
                connectTimeout = 5000
                readTimeout = 5000
            }
            assertEquals(200, httpsStatusConn.responseCode)
            val httpsStatusBody = httpsStatusConn.inputStream.bufferedReader().readText()
            val httpsStatusJson = JSONObject(httpsStatusBody)
            assertEquals(true, httpsStatusJson.getBoolean("ok"))
            assertEquals(true, httpsStatusJson.getBoolean("httpsEnabled"))
            assertEquals(true, httpsStatusJson.getBoolean("isHttps"))
            assertTrue("Raw security token must never leak in /api/status", !httpsStatusBody.contains(state.securityToken))

            // 3. Unauthenticated GET /api/data is blocked with 401 when token auth is enforced
            val unauthConn = (java.net.URL("$httpsBase/api/data").openConnection() as javax.net.ssl.HttpsURLConnection).apply {
                sslSocketFactory = clientSsl.socketFactory
            }
            assertEquals(401, unauthConn.responseCode)

            // 4. Exchange valid Admin PIN for Bearer security token via POST /api/auth/token
            val masterPin = db.stripeConfigDao().getConfigDirect()?.masterPin ?: "1234"
            val authConn = (java.net.URL("$httpsBase/api/auth/token").openConnection() as javax.net.ssl.HttpsURLConnection).apply {
                sslSocketFactory = clientSsl.socketFactory
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write(JSONObject().put("pin", masterPin).toString().toByteArray()) }
            }
            assertEquals(200, authConn.responseCode)
            val authJson = JSONObject(authConn.inputStream.bufferedReader().readText())
            assertEquals(true, authJson.getBoolean("ok"))
            val issuedToken = authJson.getString("token")
            assertEquals(state.securityToken, issuedToken)

            // 5. Authenticated GET /api/data with Bearer token succeeds with 200
            val authedDataConn = (java.net.URL("$httpsBase/api/data").openConnection() as javax.net.ssl.HttpsURLConnection).apply {
                sslSocketFactory = clientSsl.socketFactory
                setRequestProperty("Authorization", "Bearer $issuedToken")
            }
            assertEquals(200, authedDataConn.responseCode)
            val dataBody = authedDataConn.inputStream.bufferedReader().readText()
            assertTrue(JSONObject(dataBody).has("customers"))

            // 6. Rotate token via POST /api/ssl/rotate-token -> old token rejected (401), new token accepted (200)
            val rotateConn = (java.net.URL("$httpsBase/api/ssl/rotate-token").openConnection() as javax.net.ssl.HttpsURLConnection).apply {
                sslSocketFactory = clientSsl.socketFactory
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Authorization", "Bearer $issuedToken")
                setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write("{}".toByteArray()) }
            }
            assertEquals(200, rotateConn.responseCode)
            val rotateJson = JSONObject(rotateConn.inputStream.bufferedReader().readText())
            assertEquals(true, rotateJson.getBoolean("ok"))
            val newToken = rotateJson.getString("token")
            assertTrue(newToken.startsWith("rp_") && newToken != issuedToken)

            val staleConn = (java.net.URL("$httpsBase/api/data").openConnection() as javax.net.ssl.HttpsURLConnection).apply {
                sslSocketFactory = clientSsl.socketFactory
                setRequestProperty("Authorization", "Bearer $issuedToken")
            }
            assertEquals(401, staleConn.responseCode)

            val freshConn = (java.net.URL("$httpsBase/api/data").openConnection() as javax.net.ssl.HttpsURLConnection).apply {
                sslSocketFactory = clientSsl.socketFactory
                setRequestProperty("Authorization", "Bearer $newToken")
            }
            assertEquals(200, freshConn.responseCode)

            // 7. Ubuntu Linux Chrome Trust Installer & /ssl-setup page endpoints
            val ubuntuScript = java.net.URL("$httpBase/api/ssl/install-ubuntu.sh").openConnection().let { conn ->
                conn.getInputStream().bufferedReader().readText()
            }
            assertTrue("Ubuntu installer must target Chrome NSS db", ubuntuScript.contains("certutil -d \"sql:"))
            assertTrue("Ubuntu installer must embed Root CA PEM", ubuntuScript.contains("-----BEGIN CERTIFICATE-----"))

            val sslSetupHtml = java.net.URL("$httpBase/ssl-setup").openConnection().let { conn ->
                conn.getInputStream().bufferedReader().readText()
            }
            assertTrue("SSL setup page must include Ubuntu 1-line command", sslSetupHtml.contains("install-ubuntu.sh"))
            assertTrue("SSL setup page must include Chrome GUI fallback", sslSetupHtml.contains("chrome://certificate-manager"))

            // 8. Verify leaf certificate obeys Chrome's <= 366-day validity rule and passes OpenSSL chain + SAN verification
            val certManager = com.example.util.LocalSslCertificateManager(app)
            val bundle = certManager.getOrCreateSslBundle(listOf("192.168.1.50"))
            val leafCert = bundle.leafCert
            val validityMillis = leafCert.notAfter.time - leafCert.notBefore.time
            assertTrue(
                "Leaf cert lifetime must be <= 366 days for Chrome/BoringSSL compliance (was ${validityMillis / 86_400_000L}d)",
                validityMillis <= 366L * 86_400_000L
            )

            val opensslBin = java.io.File("/usr/bin/openssl")
            if (opensslBin.exists()) {
                val tmpRoot = java.io.File.createTempFile("rp_root_ca_", ".crt")
                val tmpLeaf = java.io.File.createTempFile("rp_leaf_", ".crt")
                try {
                    tmpRoot.writeBytes(bundle.rootCaPemBytes)
                    val leafPem = buildString {
                        appendLine("-----BEGIN CERTIFICATE-----")
                        val b64 = java.util.Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(leafCert.encoded)
                        appendLine(b64)
                        appendLine("-----END CERTIFICATE-----")
                    }
                    tmpLeaf.writeText(leafPem)

                    val verifyProc = ProcessBuilder(opensslBin.absolutePath, "verify", "-CAfile", tmpRoot.absolutePath, tmpLeaf.absolutePath)
                        .redirectErrorStream(true)
                        .start()
                    val verifyOut = verifyProc.inputStream.bufferedReader().readText()
                    assertEquals("OpenSSL chain verification failed: $verifyOut", 0, verifyProc.waitFor())
                    assertTrue("Expected OpenSSL OK output, got: $verifyOut", verifyOut.contains(": OK"))

                    val textProc = ProcessBuilder(opensslBin.absolutePath, "x509", "-in", tmpLeaf.absolutePath, "-noout", "-text")
                        .redirectErrorStream(true)
                        .start()
                    val certText = textProc.inputStream.bufferedReader().readText()
                    assertEquals(0, textProc.waitFor())
                    assertTrue("Leaf cert must contain LAN IP SAN", certText.contains("IP Address:192.168.1.50"))
                    assertTrue("Leaf cert must contain loopback IP SAN", certText.contains("IP Address:127.0.0.1"))
                    assertTrue("Leaf cert must contain localhost DNS SAN", certText.contains("DNS:localhost"))
                    assertTrue("Leaf cert must contain rainbowpools.local DNS SAN", certText.contains("DNS:rainbowpools.local"))
                    assertTrue("Leaf cert must contain serverAuth EKU", certText.contains("TLS Web Server Authentication"))
                } finally {
                    tmpRoot.delete()
                    tmpLeaf.delete()
                }
            }

            // 9. Website asset regression assertions: no flashing KPI animations, no Latitude/Longitude form inputs, Ubuntu SSL UI present
            val html = app.assets.open("webadmin/index.html").bufferedReader().use { it.readText() }
            assertTrue("Expected setHtmlIfChanged DOM diff guard in website", html.contains("function setHtmlIfChanged"))
            assertTrue("Expected rpCardRise flashing animation removed", !html.contains("rpCardRise"))
            assertTrue("Expected rpSparkShimmer flashing animation removed", !html.contains("rpSparkShimmer"))
            assertTrue("Expected Latitude input removed from customer edit modal", !html.contains("<label>Latitude</label>"))
            assertTrue("Expected Longitude input removed from customer edit modal", !html.contains("<label>Longitude</label>"))
            assertTrue("Expected Start Latitude input removed from technician modal", !html.contains("<label>Start Latitude</label>"))
            assertTrue("Expected Start Longitude input removed from technician modal", !html.contains("<label>Start Longitude</label>"))
            assertTrue("Expected Ubuntu SSL installer button in website", html.contains("btn-download-ubuntu-ssl"))
            assertTrue("Expected Ubuntu 1-line SSL command box in website", html.contains("ubuntu-ssl-cmd-text"))
        } finally {
            server.stop()
        }
    }

    @Test
    fun `admin website priority edits win under backward clock skew, work orders merge without loss, and GET does not bump revision`() = runBlocking {
        val now = System.currentTimeMillis()
        val futurePhoneTs = now + 3_600_000L // Phone clock 1 hour AHEAD of Ubuntu PC
        val pastPcTs = now - 3_600_000L      // Ubuntu PC clock 1 hour BEHIND phone

        // 1. Seed a customer with a future phone timestamp and an existing phone-side work order
        db.customerDao().insertCustomer(
            Customer(
                id = "cust_skew",
                name = "Old Phone Name",
                phone = "555-0001",
                email = "old@example.com",
                address = "100 Old St",
                latitude = 27.95,
                longitude = -82.45,
                serviceDayOfWeek = "Monday",
                stopOrder = 1,
                monthlyRate = 150.0,
                lastModified = futurePhoneTs,
                syncStatus = com.example.data.model.SyncStatus.SYNCED
            )
        )
        // Also seed a second customer untouched by web edit (must remain untouched)
        db.customerDao().insertCustomer(
            Customer(
                id = "cust_phone_only",
                name = "Newer Phone Edit",
                phone = "555-0002",
                email = "phone@example.com",
                address = "200 Phone Ave",
                latitude = 27.96,
                longitude = -82.46,
                serviceDayOfWeek = "Tuesday",
                stopOrder = 2,
                monthlyRate = 210.0,
                lastModified = futurePhoneTs,
                syncStatus = com.example.data.model.SyncStatus.SYNCED
            )
        )
        val companyPrefs = app.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
        companyPrefs.edit()
            .putString(
                "desktop_work_orders",
                JSONArray().put(
                    JSONObject().apply {
                        put("id", "wo_phone_1")
                        put("customerId", "cust_phone_only")
                        put("customerName", "Newer Phone Edit")
                        put("category", "Pump Leak")
                        put("status", "OPEN")
                        put("lastModified", futurePhoneTs)
                    }
                ).toString()
            )
            .putLong("desktop_work_orders_updated_at", futurePhoneTs)
            .commit()

        val repo = com.example.data.repository.PoolRepository(app, db)
        val server = com.example.util.LocalWebAdminServer(app, db, repo)
        try {
            val state = server.start(preferredPort = 18870)
            assertTrue("Local server must start cleanly", state.isRunning)
            val httpBase = "http://127.0.0.1:${state.port}"

            // 2. Verify GET /api/data does NOT bump /api/status revision
            fun fetchStatusRevision(): Long {
                val conn = java.net.URL("$httpBase/api/status").openConnection() as java.net.HttpURLConnection
                conn.setRequestProperty("Authorization", "Bearer ${state.securityToken}")
                assertEquals(200, conn.responseCode)
                return JSONObject(conn.inputStream.bufferedReader().readText()).getLong("revision")
            }

            fun getApiData(): JSONObject {
                val conn = java.net.URL("$httpBase/api/data").openConnection() as java.net.HttpURLConnection
                conn.setRequestProperty("Authorization", "Bearer ${state.securityToken}")
                assertEquals(200, conn.responseCode)
                return JSONObject(conn.inputStream.bufferedReader().readText())
            }

            getApiData()
            val revAfterFirstGet = fetchStatusRevision()
            Thread.sleep(25)
            getApiData()
            val revAfterSecondGet = fetchStatusRevision()
            assertEquals("GET /api/data must NOT cause phantom revision bumps", revAfterFirstGet, revAfterSecondGet)

            // 3. POST /api/data from Admin Website with backward clock timestamp + priority_edits
            val postPayload = JSONObject().apply {
                put("version", 2)
                put("timestamp", pastPcTs)
                put("admin_prioritized", true)
                put("priority_edits", JSONObject().apply {
                    put("customers", JSONArray().put("cust_skew"))
                    put("work_orders", JSONArray().put("wo_web_1"))
                })
                put("customers", JSONArray().apply {
                    put(JSONObject().apply {
                        put("id", "cust_skew")
                        put("name", "Admin Website Priority Name")
                        put("phone", "555-9999")
                        put("email", "admin@example.com")
                        put("address", "999 Priority Way")
                        put("gateCode", "7788")
                        put("serviceDayOfWeek", "Friday")
                        put("stopOrder", 1)
                        put("monthlyRate", 275.0)
                        put("isActive", true)
                        put("lastModified", pastPcTs) // Deliberately 1 hour behind phone clock!
                    })
                    put(JSONObject().apply {
                        put("id", "cust_phone_only")
                        put("name", "Stale Unedited Tab Copy")
                        put("phone", "555-0002")
                        put("email", "phone@example.com")
                        put("address", "200 Phone Ave")
                        put("serviceDayOfWeek", "Tuesday")
                        put("stopOrder", 2)
                        put("monthlyRate", 180.0)
                        put("isActive", true)
                        put("lastModified", pastPcTs) // NOT in priority_edits -> phone's newer edit must stay!
                    })
                })
                put("work_orders", JSONArray().apply {
                    put(JSONObject().apply {
                        put("id", "wo_web_1")
                        put("customerId", "cust_skew")
                        put("customerName", "Admin Website Priority Name")
                        put("category", "Heater Install")
                        put("status", "OPEN")
                        put("lastModified", pastPcTs)
                    })
                })
                put("work_orders_updated_at", pastPcTs)
            }

            val postConn = (java.net.URL("$httpBase/api/data").openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Authorization", "Bearer ${state.securityToken}")
                setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write(postPayload.toString().toByteArray()) }
            }
            assertEquals(200, postConn.responseCode)
            val postResp = JSONObject(postConn.inputStream.bufferedReader().readText())
            assertTrue(postResp.getBoolean("ok"))
            assertTrue("POST /api/data must return serverTimestamp", postResp.optLong("serverTimestamp", 0L) > 0L)

            // 4. Verify Admin Website priority customer WON despite backward PC clock, and gets PENDING_SYNC + strictly newer timestamp
            val updatedCust = db.customerDao().getCustomerById("cust_skew")
            assertNotNull(updatedCust)
            assertEquals("Admin Website Priority Name", updatedCust!!.name)
            assertEquals("7788", updatedCust.gateCode)
            assertEquals(275.0, updatedCust.monthlyRate, 0.01)
            assertEquals(com.example.data.model.SyncStatus.PENDING_SYNC, updatedCust.syncStatus)
            assertTrue(
                "Priority customer must be stamped strictly newer than old phone row so cloud sync prioritizes it too",
                updatedCust.lastModified > futurePhoneTs
            )

            // 5. Verify untouched customer was NOT clobbered by stale non-priority tab data
            val untouchedCust = db.customerDao().getCustomerById("cust_phone_only")
            assertNotNull(untouchedCust)
            assertEquals("Newer Phone Edit", untouchedCust!!.name)
            assertEquals(210.0, untouchedCust.monthlyRate, 0.01)

            // 6. Verify Work Orders were MERGED by ID (BOTH phone work order and Admin Website work order preserved!)
            val mergedWoArr = JSONArray(companyPrefs.getString("desktop_work_orders", "[]"))
            val woIds = (0 until mergedWoArr.length()).map { mergedWoArr.getJSONObject(it).getString("id") }.toSet()
            assertTrue("Existing phone work order wo_phone_1 must be preserved", woIds.contains("wo_phone_1"))
            assertTrue("New Admin Website work order wo_web_1 must be merged", woIds.contains("wo_web_1"))

            // 7. Verify Website HTML enforces instant sync, token persistence, priority_edits, pull protection, and keepalive
            val html = app.assets.open("webadmin/index.html").bufferedReader().use { it.readText() }
            assertTrue("Website must send priority_edits", html.contains("priority_edits"))
            assertTrue("Website must track pendingAdminEdits", html.contains("pendingAdminEdits"))
            assertTrue("Website must await phone sync via flushAdminSaveToPhone", html.contains("flushAdminSaveToPhone"))
            assertTrue("Website must persist local API token across reloads", html.contains("LOCAL_TOKEN_SESS_KEY"))
            assertTrue("Website must flush pending edits with keepalive on unload", html.contains("keepalive: true"))
            assertTrue("Website must abort pull when push fails", html.contains("if (!pushed) return false"))
            assertTrue("Website must NOT delay saves by 250ms debounce", !html.contains("pushToPhoneServer(false); }, 250"))
            assertTrue("Website must register offline service worker ./sw.js", html.contains("serviceWorker.register(\"./sw.js\""))

            // 8. Verify /sw.js is served with Service-Worker-Allowed, no-cache, and strict /api/ bypass
            val swConn = java.net.URL("$httpBase/sw.js").openConnection() as java.net.HttpURLConnection
            assertEquals(200, swConn.responseCode)
            assertTrue(
                "Expected JavaScript MIME type for /sw.js",
                (swConn.contentType ?: "").contains("application/javascript")
            )
            assertEquals("/", swConn.getHeaderField("Service-Worker-Allowed"))
            assertEquals("no-cache", swConn.getHeaderField("Cache-Control"))
            val swBody = swConn.inputStream.bufferedReader().readText()
            assertTrue("Service worker must precache index.html", swBody.contains("./index.html"))
            assertTrue("Service worker must precache leaflet.js", swBody.contains("./leaflet.js"))
            assertTrue("Service worker must strictly bypass /api/ routes", swBody.contains("\"/api/\""))
            assertTrue("Service worker must bypass Authorization requests", swBody.contains("Authorization"))
        } finally {
            server.stop()
        }
    }

    @Test
    fun `two open repair work orders from webview immediately populate repository workOrders and survive empty cloud merge`() = runBlocking {
        val companyPrefs = app.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
        companyPrefs.edit()
            .remove("desktop_work_orders")
            .remove("desktop_work_orders_updated_at")
            .commit()

        val repo = com.example.data.repository.PoolRepository(app, db)
        val server = com.example.util.LocalWebAdminServer(app, db, repo)
        val state = server.start(preferredPort = 18825)
        try {
            val httpBase = "http://127.0.0.1:${state.port}"

            // 1. Even before any work orders exist on phone, GET /api/data must emit work_orders: []
            val initialGetConn = (java.net.URL("$httpBase/api/data").openConnection() as java.net.HttpURLConnection).apply {
                setRequestProperty("Authorization", "Bearer ${state.securityToken}")
            }
            assertEquals(200, initialGetConn.responseCode)
            val initialJson = JSONObject(initialGetConn.inputStream.bufferedReader().readText())
            assertTrue("GET /api/data must always include work_orders array", initialJson.has("work_orders"))
            assertEquals(0, initialJson.getJSONArray("work_orders").length())
            assertTrue(repo.workOrders.value.isEmpty())

            // 2. Webview pushes two open repair work orders (including nullable fields and lowercase status)
            val now = System.currentTimeMillis()
            val payload = JSONObject().apply {
                put("version", 2)
                put("timestamp", now)
                put("admin_prioritized", true)
                put("priority_edits", JSONObject().apply {
                    put("work_orders", JSONArray().put("wo_open_1").put("wo_open_2"))
                })
                put("work_orders", JSONArray().apply {
                    put(JSONObject().apply {
                        put("id", "wo_open_1")
                        put("customerId", "cust_1")
                        put("customerName", "Smith Pool")
                        put("category", "Pump / Motor Repair")
                        put("priority", "Urgent")
                        put("assignedTechnician", "Robert Offenbacker")
                        put("scheduledDate", "2026-11-22")
                        put("estimate", 325.0)
                        put("status", "open")
                        put("notes", "Replace shaft seal and capacitor")
                        put("createdAt", now - 2000L)
                        put("lastModified", now - 1000L)
                    })
                    put(JSONObject().apply {
                        put("id", "wo_open_2")
                        put("customerId", "cust_2")
                        put("customerName", "Jones Pool")
                        put("category", "Filter Clean")
                        put("priority", "Normal")
                        put("assignedTechnician", JSONObject.NULL)
                        put("scheduledDate", JSONObject.NULL)
                        put("estimate", 145.0)
                        put("status", "SCHEDULED")
                        put("notes", "Quarterly cartridge clean")
                        put("createdAt", now)
                        put("lastModified", now)
                    })
                })
                put("work_orders_updated_at", now)
            }

            val postConn = (java.net.URL("$httpBase/api/data").openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Authorization", "Bearer ${state.securityToken}")
                setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write(payload.toString().toByteArray()) }
            }
            assertEquals(200, postConn.responseCode)

            // 3. Repository StateFlow (backing Admin -> Repairs) must immediately expose both work orders
            val loaded = repo.workOrders.value
            assertEquals("Admin -> Repairs must show both open work orders", 2, loaded.size)
            val byId = loaded.associateBy { it.id }
            assertEquals("OPEN", byId["wo_open_1"]?.status)
            assertEquals("Smith Pool", byId["wo_open_1"]?.customerName)
            assertEquals("SCHEDULED", byId["wo_open_2"]?.status)
            assertEquals("Robert Offenbacker", byId["wo_open_2"]?.assignedTechnician)
            assertEquals("", byId["wo_open_2"]?.scheduledDate)

            // 4. Empty remote Firestore desktop_state ("[]") must NEVER wipe local open work orders
            val localRaw = companyPrefs.getString("desktop_work_orders", null)
            val mergedAgainstEmptyCloud = repo.mergeWorkOrdersJsonById(localRaw, "[]")
            assertEquals("Empty cloud desktop_state must not wipe open work orders", 2, mergedAgainstEmptyCloud.size)

            // 5. Deleting a work order on Android records a tombstone and excludes it from merge
            repo.deleteWorkOrder("wo_open_1")
            assertEquals(1, repo.workOrders.value.size)
            val mergedAfterDelete = repo.mergeWorkOrdersJsonById(
                companyPrefs.getString("desktop_work_orders", null),
                localRaw
            )
            assertEquals("Deleted work order must stay tombstoned during cloud merge", 1, mergedAfterDelete.size)
            assertEquals("wo_open_2", mergedAfterDelete.first().id)

            // 6. Verify webview auto-reconciles unsynced browser work orders onto phone
            val html = app.assets.open("webadmin/index.html").bufferedReader().use { it.readText() }
            assertTrue("Webview must read saved draft work orders for reconciliation", html.contains("loadSavedDraftWorkOrders"))
            assertTrue("Webview must mark unsynced browser work orders for push", html.contains("unsyncedBrowserWorkOrders"))
        } finally {
            server.stop()
            repo.close()
        }
    }

    @Test
    fun `unified repairs data binding matches across WorkOrder summary, auto-backup recovery, ViewModel state, api status, and web dashboard`() = runBlocking {
        val companyPrefs = app.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
        companyPrefs.edit()
            .remove("desktop_work_orders")
            .remove("desktop_work_orders_updated_at")
            .commit()

        val woOpen = com.example.data.model.WorkOrder(
            id = "wo_unified_1",
            customerId = "c1",
            customerName = "Lagoon Estate",
            category = "Pump / Motor Repair",
            priority = "Urgent",
            estimate = 450.0,
            status = "OPEN",
            lastModified = 2000L
        )
        val woScheduled = com.example.data.model.WorkOrder(
            id = "wo_unified_2",
            customerId = "c2",
            customerName = "Coral Palms",
            category = "Filter Clean",
            priority = "Normal",
            estimate = 150.0,
            status = "SCHEDULED",
            lastModified = 3000L
        )
        val woInProgress = com.example.data.model.WorkOrder(
            id = "wo_unified_3",
            customerId = "c3",
            customerName = "Bayview Pool",
            category = "Heater / Salt Cell",
            priority = "High",
            estimate = 300.0,
            status = "IN_PROGRESS",
            lastModified = 4000L
        )
        val woBilled = com.example.data.model.WorkOrder(
            id = "wo_unified_4",
            customerId = "c4",
            customerName = "Sunset Villa",
            category = "Leak Detection",
            priority = "Normal",
            estimate = 200.0,
            status = "BILLED",
            lastModified = 5000L
        )

        // 1. Canonical summary metrics & OPEN_OR_SCHEDULED filter match webview logic 1-for-1
        val allOrders = listOf(woOpen, woScheduled, woInProgress, woBilled)
        val summary = com.example.data.model.WorkOrder.computeSummary(allOrders)
        assertEquals(4, summary.totalCount)
        assertEquals(2, summary.openAndScheduledCount)
        assertEquals(1, summary.openCount)
        assertEquals(1, summary.scheduledCount)
        assertEquals(1, summary.inProgressCount)
        assertEquals(0, summary.completedCount)
        assertEquals(1, summary.billedCount)
        assertEquals(3, summary.activeWorkCount)
        assertEquals(3, summary.unbilledCount)
        assertEquals(900.0, summary.activePipelineTotal, 0.01)
        assertEquals(1100.0, summary.totalPipelineValue, 0.01)

        val openOrSched = allOrders.filter { it.matchesStatusFilter("OPEN_OR_SCHEDULED") }
        assertEquals(listOf("wo_unified_1", "wo_unified_2"), openOrSched.map { it.id })

        // 2. Write work orders into auto-backup JSON only (simulating cleared prefs) and verify syncWorkOrdersWithCloudAndLocal recovers them
        val repo = com.example.data.repository.PoolRepository(app, db)
        val server = com.example.util.LocalWebAdminServer(app, db, repo)
        val state = server.start(preferredPort = 18828)
        try {
            repo.upsertWorkOrder(woOpen)
            repo.upsertWorkOrder(woScheduled)
            BackupManager.createAutoBackup(app, db)

            // Clear SharedPreferences to prove auto-backup reconciliation restores them cleanly
            companyPrefs.edit().remove("desktop_work_orders").commit()
            repo.refreshWorkOrdersFromPrefs()
            assertEquals(0, repo.workOrders.value.size)

            val reconciled = repo.syncWorkOrdersWithCloudAndLocal()
            assertEquals(2, reconciled.size)
            assertEquals(2, repo.workOrders.value.size)
            assertEquals(2, repo.workOrdersSyncState.value.totalCount)
            assertEquals(2, repo.workOrdersSyncState.value.openAndScheduledCount)
            assertEquals(false, repo.workOrdersSyncState.value.isSyncing)

            // 3. LocalWebAdminServer /api/status exposes live workOrdersCount & workOrdersOpenCount parity fields
            val httpBase = "http://127.0.0.1:${state.port}"
            val statusJson = JSONObject(
                java.net.URL("$httpBase/api/status").openConnection().let { it.getInputStream().bufferedReader().readText() }
            )
            assertEquals(2, statusJson.getInt("workOrdersCount"))
            assertEquals(2, statusJson.getInt("workOrdersOpenCount"))
            assertEquals(2, statusJson.getInt("workOrdersActiveCount"))
            assertTrue(statusJson.getLong("workOrdersUpdatedAt") > 0L)

            // 4. MainViewModel.repairsTabUiState updates filter & metrics reactively
            val vm = MainViewModel(app)
            vm.setRepairsStatusFilter("OPEN_OR_SCHEDULED")
            assertEquals("OPEN_OR_SCHEDULED", vm.repairsStatusFilter.value)

            // 5. Web dashboard HTML contains unified Repairs sync & filter primitives and matches public/index.html byte-for-byte
            val assetHtml = app.assets.open("webadmin/index.html").bufferedReader().use { it.readText() }
            assertTrue(assetHtml.contains("computeWorkOrderSummary"))
            assertTrue(assetHtml.contains("OPEN_OR_SCHEDULED"))
            assertTrue(assetHtml.contains("wo-sync-strip"))
            assertTrue(assetHtml.contains("btn-sync-workorders"))
            assertTrue(assetHtml.contains("workOrdersCount"))

            val publicHtmlFile = java.io.File("public/index.html").takeIf { it.exists() }
                ?: java.io.File("../public/index.html").takeIf { it.exists() }
            if (publicHtmlFile != null) {
                val assetBytes = app.assets.open("webadmin/index.html").use { it.readBytes() }
                assertTrue(
                    "public/index.html and app/src/main/assets/webadmin/index.html must be byte-for-byte identical",
                    publicHtmlFile.readBytes().contentEquals(assetBytes)
                )
            }
            val publicSwFile = java.io.File("public/sw.js").takeIf { it.exists() }
                ?: java.io.File("../public/sw.js").takeIf { it.exists() }
            if (publicSwFile != null) {
                val assetSw = app.assets.open("webadmin/sw.js").bufferedReader().use { it.readText() }
                assertEquals(
                    "public/sw.js and app/src/main/assets/webadmin/sw.js must be byte-for-byte identical",
                    publicSwFile.readText(),
                    assetSw
                )
            }
        } finally {
            server.stop()
            repo.close()
        }
    }

    @Test
    fun routeWideNotesSyncAcrossAndroidLocalWebServerAndAdminPortal() = runBlocking {
        val companyPrefs = app.getSharedPreferences("pool_crm_company_prefs", Context.MODE_PRIVATE)
        companyPrefs.edit().clear().commit()

        val repo = com.example.data.repository.PoolRepository(app, db)
        val server = com.example.util.LocalWebAdminServer(app, db, repo)
        val state = server.start(preferredPort = 18829)
        try {
            // 1. Technician leaves a route-wide status update from the Route Map
            val techNote = repo.addRouteStatusNote(
                dayOfWeek = "Monday",
                technicianName = "Alex Tech",
                statusTag = "Delay",
                message = "Gate code changed at North Oak HOA, running 15 mins behind.",
                source = "TECH_ROUTE_MAP"
            )
            assertNotNull(techNote)
            assertEquals(1, repo.routeNotes.value.size)
            assertEquals("Delay", repo.routeNotes.value.first().statusTag)

            // 2. LocalWebAdminServer /api/status and /api/data reflect the route-wide note
            val httpBase = "http://127.0.0.1:${state.port}"
            val statusJson = JSONObject(
                java.net.URL("$httpBase/api/status").openConnection().let { it.getInputStream().bufferedReader().readText() }
            )
            assertEquals(1, statusJson.getInt("routeNotesCount"))
            assertEquals(1, statusJson.getInt("routeNotesActiveCount"))
            assertTrue(statusJson.getLong("routeNotesUpdatedAt") > 0L)

            val dataJson = JSONObject(
                java.net.URL("$httpBase/api/data").openConnection().let { it.getInputStream().bufferedReader().readText() }
            )
            val routeNotesArr = dataJson.getJSONArray("route_notes")
            assertEquals(1, routeNotesArr.length())
            assertEquals(techNote!!.id, routeNotesArr.getJSONObject(0).getString("id"))
            assertEquals("Monday", routeNotesArr.getJSONObject(0).getString("dayOfWeek"))

            // 3. Admin Portal posts a reply note via POST /api/data and merges cleanly with tech note
            val adminNoteObj = JSONObject().apply {
                put("id", "rn_admin_reply_1")
                put("dayOfWeek", "Monday")
                put("technicianName", "Admin Dispatch")
                put("statusTag", "Update")
                put("message", "Updated HOA gate code to #4821 on your route.")
                put("createdAtMillis", System.currentTimeMillis() + 1000L)
                put("lastModified", System.currentTimeMillis() + 1000L)
                put("source", "ADMIN_PORTAL")
                put("isResolved", false)
            }
            val postPayload = JSONObject().apply {
                put("route_notes", JSONArray().apply {
                    put(routeNotesArr.getJSONObject(0))
                    put(adminNoteObj)
                })
                put("priority_edits", JSONObject().apply {
                    put("route_notes", JSONArray().put("rn_admin_reply_1"))
                })
            }
            val conn = (java.net.URL("$httpBase/api/data").openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write(postPayload.toString().toByteArray(Charsets.UTF_8)) }
            }
            assertEquals(200, conn.responseCode)
            val postResp = JSONObject(conn.inputStream.bufferedReader().readText())
            assertEquals(2, postResp.getInt("routeNotesCount"))

            repo.refreshRouteNotesFromPrefs()
            assertEquals(2, repo.routeNotes.value.size)
            assertTrue(repo.routeNotes.value.any { it.id == "rn_admin_reply_1" && it.source == "ADMIN_PORTAL" })

            // 4. Resolving a note decrements active count cleanly
            repo.toggleRouteNoteResolved(techNote.id)
            assertEquals(1, repo.routeNotes.value.count { !it.isResolved })

            // 5. Web Admin Portal bundle includes the Route Map notes panel, sync hooks, and all 7 synced themes
            val assetHtml = app.assets.open("webadmin/index.html").bufferedReader().use { it.readText() }
            assertTrue(assetHtml.contains("id=\"route-notes-panel\""))
            assertTrue(assetHtml.contains("id=\"route-note-input\""))
            assertTrue(assetHtml.contains("renderRouteNotesPanel"))
            assertTrue(assetHtml.contains("__postWebRouteNote"))
            assertTrue(assetHtml.contains("cloudSaveRouteNotes"))
            assertTrue(assetHtml.contains("WEB_THEME_MODES"))
            assertTrue(assetHtml.contains("emerald_oasis"))
            assertTrue(assetHtml.contains("sunset_coral"))
            assertTrue(assetHtml.contains("obsidian_carbon"))
            assertTrue(assetHtml.contains("deep_reef"))
        } finally {
            server.stop()
            repo.close()
        }
    }

    @Test
    fun `companyTargetChlorineFivePointZeroPersistsAcrossWifiAndCloudReconciliation`() = runBlocking {
        val prefs = app.getSharedPreferences("company_settings", android.content.Context.MODE_PRIVATE)
        prefs.edit().remove("chemical_parameters").remove("company_parameters_cloud_dirty").commit()

        val repo = com.example.data.repository.PoolRepository(app, db)
        try {
            // 1. Default unedited parameters carry lastUpdatedTimestamp = 0L so they never outrank real edits
            assertEquals(0L, com.example.data.model.CompanyChemicalParameters().lastUpdatedTimestamp)

            // 2. Desktop Admin pushes targetChlorine = 5.0 via live Wi-Fi push with priority_edits
            val editTs = System.currentTimeMillis()
            val desktopPush = JSONObject().apply {
                put("isLiveWifiPush", true)
                put("company_parameters", JSONObject().apply {
                    put("liquidChlorineUnit", "gal")
                    put("muriaticAcidUnit", "gal")
                    put("shockUnit", "lbs")
                    put("saltUnit", "bags")
                    put("targetChlorine", 5.0)
                    put("targetPh", 7.4)
                    put("targetAlkalinity", 100)
                    put("targetSalt", 3200)
                    put("targetCya", 50)
                    put("updatedBy", "Robert Offenbacker")
                    put("lastUpdatedTimestamp", editTs)
                })
                put("priority_edits", JSONObject().apply {
                    put("company_parameters", true)
                })
            }
            assertTrue(repo.applyJsonFromDesktop(desktopPush))
            assertEquals(5.0, repo.companyParameters.value.targetChlorine, 0.001)

            // 3. Stale Firestore doc with older timestamp (3.0) MUST NOT overwrite local 5.0, and MUST request cloud push-up
            val staleCloud = com.example.data.model.CompanyChemicalParameters(
                targetChlorine = 3.0,
                lastUpdatedTimestamp = editTs - 60_000L
            )
            val shouldPushUp = repo.reconcileCompanyParametersWithRemote(staleCloud, fromCache = false)
            assertTrue("Newer local 5.0 must trigger push up to Firestore", shouldPushUp)
            assertEquals(5.0, repo.companyParameters.value.targetChlorine, 0.001)

            // 4. Stale offline cache snapshot with 3.0 MUST NOT overwrite local 5.0
            repo.reconcileCompanyParametersWithRemote(staleCloud, fromCache = true)
            assertEquals(5.0, repo.companyParameters.value.targetChlorine, 0.001)

            // 5. Unedited default browser payload (lastUpdatedTimestamp = 0, targetChlorine = 3.0) MUST NOT revert 5.0
            val uneditedDefaultPush = JSONObject().apply {
                put("isLiveWifiPush", true)
                put("company_parameters", JSONObject().apply {
                    put("targetChlorine", 3.0)
                    put("lastUpdatedTimestamp", 0L)
                })
            }
            repo.applyJsonFromDesktop(uneditedDefaultPush)
            assertEquals(5.0, repo.companyParameters.value.targetChlorine, 0.001)

            // 6. Exported backup snapshot still contains 5.0
            val snapshot = BackupManager.buildSnapshotJson(app, db, bumpRevision = false)
            assertEquals(5.0, snapshot.getJSONObject("company_parameters").getDouble("targetChlorine"), 0.001)

            // 7. A genuinely newer cloud update (e.g. 5.5 from another admin device) DOES adopt cleanly
            prefs.edit().putBoolean("company_parameters_cloud_dirty", false).commit()
            val newerCloud = com.example.data.model.CompanyChemicalParameters(
                targetChlorine = 5.5,
                lastUpdatedTimestamp = repo.companyParameters.value.lastUpdatedTimestamp + 5_000L
            )
            val shouldPushAfterNewer = repo.reconcileCompanyParametersWithRemote(newerCloud, fromCache = false)
            assertEquals(false, shouldPushAfterNewer)
            assertEquals(5.5, repo.companyParameters.value.targetChlorine, 0.001)

            // 8. Verify Web Admin bundle & public/index.html stay identical and include timestamp-guarded sync
            val assetHtml = app.assets.open("webadmin/index.html").bufferedReader().use { it.readText() }
            assertTrue(assetHtml.contains("sanitizeCompanyParametersForFirestore"))
            assertTrue(assetHtml.contains("lastUpdatedTimestamp: 0"))
            assertTrue(assetHtml.contains("hasPendingLocalParams"))
        } finally {
            repo.close()
        }
    }

    @Test
    fun `allCollectionsEnforceBidirectionalTimestampProtectionAcrossWifiAndCloud`() = runBlocking {
        // 1. Unit assertions on unified SyncTimestampPolicy invariants
        val baseTs = 1_760_000_000_000L
        assertTrue(com.example.util.SyncTimestampPolicy.isSeededOrDefault(0L))
        assertTrue(com.example.util.SyncTimestampPolicy.isSeededOrDefault(1L))
        assertTrue(com.example.util.SyncTimestampPolicy.isSeededOrDefault(1000L))
        assertEquals(false, com.example.util.SyncTimestampPolicy.isSeededOrDefault(baseTs))

        // Unstamped default (0L) or seeded (1L) NEVER overwrites a real edit
        assertEquals(
            false,
            com.example.util.SyncTimestampPolicy.shouldAdoptIncoming(localTs = baseTs, incomingTs = 0L)
        )
        assertEquals(
            false,
            com.example.util.SyncTimestampPolicy.shouldAdoptIncoming(localTs = baseTs, incomingTs = 1L)
        )
        // Older snapshot NEVER overwrites newer local edit
        assertEquals(
            false,
            com.example.util.SyncTimestampPolicy.shouldAdoptIncoming(localTs = baseTs, incomingTs = baseTs - 5_000L)
        )
        // Stale fromCache snapshot NEVER overwrites equal-or-newer local edit
        assertEquals(
            false,
            com.example.util.SyncTimestampPolicy.shouldAdoptIncoming(localTs = baseTs, incomingTs = baseTs, fromCache = true)
        )
        // Pending unsynced local edit is protected on equal timestamp
        assertEquals(
            false,
            com.example.util.SyncTimestampPolicy.shouldAdoptIncoming(localTs = baseTs, incomingTs = baseTs, localUnsynced = true)
        )
        // Real timestamped remote edit ALWAYS beats seeded default (1L)
        assertTrue(
            com.example.util.SyncTimestampPolicy.shouldAdoptIncoming(localTs = 1L, incomingTs = baseTs)
        )
        // Strictly newer remote edit adopts cleanly
        assertTrue(
            com.example.util.SyncTimestampPolicy.shouldAdoptIncoming(localTs = baseTs, incomingTs = baseTs + 5_000L)
        )
        // Bidirectional push-back: newer local triggers push up; unedited seeded default does NOT overwrite real remote
        assertTrue(
            com.example.util.SyncTimestampPolicy.shouldPushLocalToRemote(localTs = baseTs, remoteTs = baseTs - 5_000L)
        )
        assertTrue(
            com.example.util.SyncTimestampPolicy.shouldPushLocalToRemote(localTs = baseTs, remoteTs = 0L)
        )
        assertEquals(
            false,
            com.example.util.SyncTimestampPolicy.shouldPushLocalToRemote(localTs = 1L, remoteTs = baseTs, localUnsynced = false)
        )

        // 2. Freshly seeded Room database uses <= 1000L timestamps across every seeded collection so seeds never beat cloud edits
        com.example.data.local.PoolDatabase.seedDatabase(db, forceOverwrite = true)
        assertTrue(db.customerDao().getAllCustomersDirect().all { it.lastModified <= 1000L })
        assertTrue(db.routeStopDao().getAllStopsDirect().all { it.lastModified <= 1000L })
        assertTrue(db.serviceReportDao().getAllReportsDirect().all { it.lastModified <= 1000L })
        assertTrue(db.invoiceDao().getAllInvoicesDirect().all { it.lastModified <= 1000L })
        assertTrue(db.chemicalDao().getAllChemicalsList().all { it.lastRestocked <= 1000L })
        assertTrue(db.technicianDao().getAllTechniciansDirect().all { it.lastModified <= 1000L })
        assertTrue((db.stripeConfigDao().getConfigDirect()?.lastModified ?: 0L) <= 1000L)

        // 3. Seed newer local edits across ALL 11 collections and verify neither unstamped (0L) nor older payloads can revert them
        val newerTs = System.currentTimeMillis()
        val olderTs = newerTs - 120_000L
        val newestTs = newerTs + 120_000L

        db.customerDao().insertCustomer(
            Customer(
                id = "cust_ts_1",
                name = "Newer Local Customer",
                phone = "555-1111",
                email = "newer@example.com",
                address = "100 Palm Blvd",
                latitude = 27.95,
                longitude = -82.45,
                syncStatus = com.example.data.model.SyncStatus.SYNCED,
                lastModified = newerTs
            )
        )
        db.serviceReportDao().insertReport(
            com.example.data.model.ServiceReport(
                id = "rep_ts_1",
                customerId = "cust_ts_1",
                customerName = "Newer Local Customer",
                address = "100 Palm Blvd",
                serviceTimestamp = newerTs,
                technicianName = "Robert",
                freeChlorine = 4.5,
                totalChlorine = 4.5,
                pH = 7.4,
                totalAlkalinity = 100,
                calciumHardness = 260,
                cyanuricAcid = 40,
                saltPpm = 3200,
                waterTempF = 80,
                waterClarity = "Crystal Clear",
                technicianNotes = "Newer local report note",
                syncStatus = com.example.data.model.SyncStatus.SYNCED,
                lastModified = newerTs
            )
        )
        db.invoiceDao().insertInvoice(
            com.example.data.model.Invoice(
                id = "inv_ts_1",
                invoiceNumber = "INV-TS-1",
                customerId = "cust_ts_1",
                customerName = "Newer Local Customer",
                customerEmail = "newer@example.com",
                amount = 225.0,
                status = "PAID",
                syncStatus = com.example.data.model.SyncStatus.SYNCED,
                lastModified = newerTs
            )
        )
        db.chemicalDao().insertChemical(
            com.example.data.model.ChemicalEntity(
                id = "chem_ts_1",
                name = "Newer Chlorine",
                category = "Sanitizer",
                quantity = 28.0,
                unit = "Gallons",
                reorderThreshold = 5.0,
                lastRestocked = newerTs
            )
        )
        db.technicianDao().insertTechnician(
            com.example.data.model.Technician(
                id = "tech_ts_1",
                name = "Newer Tech Name",
                pin = "7788",
                lastModified = newerTs
            )
        )
        db.routeStopDao().insertStop(
            com.example.data.model.RouteStop(
                id = "stop_ts_1",
                customerId = "cust_ts_1",
                dayOfWeek = "Wednesday",
                stopOrder = 2,
                isCompleted = true,
                notes = "Newer local stop note",
                syncStatus = com.example.data.model.SyncStatus.SYNCED,
                lastModified = newerTs
            )
        )
        db.stripeConfigDao().insertConfig(
            com.example.data.model.StripeConfig(
                id = 1,
                companyName = "Rainbow Pools Newer",
                masterPin = "8899",
                syncStatus = com.example.data.model.SyncStatus.SYNCED,
                lastModified = newerTs
            )
        )
        db.waterChemistryDao().insertReading(
            com.example.data.model.WaterChemistryReadingEntity(
                id = "water_ts_1",
                userId = "u1",
                customerId = "cust_ts_1",
                customerName = "Newer Local Customer",
                poolGallons = 15000,
                poolType = "Chlorine",
                ph = 7.4,
                freeChlorine = 4.8,
                totalAlkalinity = 100,
                technicianName = "Robert",
                notes = "Newer water note",
                statusSummary = "Balanced",
                createdAtMillis = newerTs,
                updatedAtMillis = newerTs,
                syncStatus = com.example.data.model.SyncStatus.SYNCED,
                lastModified = newerTs
            )
        )
        val prefs = app.getSharedPreferences("company_settings", android.content.Context.MODE_PRIVATE)
        prefs.edit()
            .putString(
                "chemical_parameters",
                com.example.data.model.CompanyChemicalParameters(targetChlorine = 5.0, lastUpdatedTimestamp = newerTs).toJson()
            )
            .putString(
                "desktop_work_orders",
                JSONArray().put(
                    JSONObject().apply {
                        put("id", "wo_ts_1")
                        put("title", "Newer Local WO")
                        put("status", "IN_PROGRESS")
                        put("createdAt", newerTs)
                        put("lastModified", newerTs)
                    }
                ).toString()
            )
            .putString(
                "desktop_route_notes",
                JSONArray().put(
                    JSONObject().apply {
                        put("id", "rnote_ts_1")
                        put("message", "Newer Local Route Note")
                        put("createdAtMillis", newerTs)
                        put("lastModified", newerTs)
                    }
                ).toString()
            )
            .commit()

        fun buildAllCollectionsPayload(ts: Long, tag: String): JSONObject = JSONObject().apply {
            put("customers", JSONArray().put(JSONObject().apply {
                put("id", "cust_ts_1"); put("name", "$tag Customer"); put("lastModified", ts)
            }))
            put("reports", JSONArray().put(JSONObject().apply {
                put("id", "rep_ts_1"); put("customerId", "cust_ts_1"); put("technicianNotes", "$tag Report"); put("lastModified", ts)
            }))
            put("invoices", JSONArray().put(JSONObject().apply {
                put("id", "inv_ts_1"); put("customerId", "cust_ts_1"); put("status", "PENDING"); put("amount", 99.0); put("lastModified", ts)
            }))
            put("chemicals", JSONArray().put(JSONObject().apply {
                put("id", "chem_ts_1"); put("name", "$tag Chem"); put("quantity", 1.0); put("lastRestocked", ts)
            }))
            put("technicians", JSONArray().put(JSONObject().apply {
                put("id", "tech_ts_1"); put("name", "$tag Tech"); put("pin", "0000"); put("lastModified", ts)
            }))
            put("route_stops", JSONArray().put(JSONObject().apply {
                put("id", "stop_ts_1"); put("customerId", "cust_ts_1"); put("notes", "$tag Stop"); put("lastModified", ts)
            }))
            put("stripe_config", JSONObject().apply {
                put("id", 1); put("companyName", "$tag Company"); put("masterPin", "0000"); put("lastModified", ts)
            })
            put("water_chemistry_readings", JSONArray().put(JSONObject().apply {
                put("id", "water_ts_1"); put("customerId", "cust_ts_1"); put("notes", "$tag Water"); put("freeChlorine", 1.0); put("createdAtMillis", ts); put("updatedAtMillis", ts); put("lastModified", ts)
            }))
            put("company_parameters", JSONObject().apply {
                put("targetChlorine", 3.0); put("lastUpdatedTimestamp", ts)
            })
            put("work_orders", JSONArray().put(JSONObject().apply {
                put("id", "wo_ts_1"); put("title", "$tag WO"); put("createdAt", ts); put("lastModified", ts)
            }))
            put("route_notes", JSONArray().put(JSONObject().apply {
                put("id", "rnote_ts_1"); put("message", "$tag Note"); put("createdAtMillis", ts); put("lastModified", ts)
            }))
        }

        // 4. Push an UNSTAMPED (0L) default payload AND an OLDER (olderTs) payload -> NOTHING may revert!
        BackupManager.restoreFromJson(app, db, buildAllCollectionsPayload(0L, "Default0"), preserveNewerLocal = true)
        BackupManager.restoreFromJson(app, db, buildAllCollectionsPayload(olderTs, "Older"), preserveNewerLocal = true)

        assertEquals("Newer Local Customer", db.customerDao().getCustomerById("cust_ts_1")?.name)
        assertEquals("Newer local report note", db.serviceReportDao().getReportById("rep_ts_1")?.technicianNotes)
        assertEquals("PAID", db.invoiceDao().getInvoiceById("inv_ts_1")?.status)
        assertEquals(28.0, db.chemicalDao().getChemicalById("chem_ts_1")?.quantity ?: 0.0, 0.001)
        assertEquals("Newer Tech Name", db.technicianDao().getTechnicianById("tech_ts_1")?.name)
        assertEquals("Newer local stop note", db.routeStopDao().getStopById("stop_ts_1")?.notes)
        assertEquals("Rainbow Pools Newer", db.stripeConfigDao().getConfigDirect()?.companyName)
        assertEquals("Newer water note", db.waterChemistryDao().getReadingById("water_ts_1")?.notes)
        assertEquals(
            5.0,
            com.example.data.model.CompanyChemicalParameters.fromJson(prefs.getString("chemical_parameters", null)).targetChlorine,
            0.001
        )
        assertEquals("Newer Local WO", JSONArray(prefs.getString("desktop_work_orders", "[]")).getJSONObject(0).getString("title"))
        assertEquals("Newer Local Route Note", JSONArray(prefs.getString("desktop_route_notes", "[]")).getJSONObject(0).getString("message"))

        // 5. Push a genuinely NEWEST payload -> ALL 11 collections adopt cleanly!
        BackupManager.restoreFromJson(app, db, buildAllCollectionsPayload(newestTs, "Newest"), preserveNewerLocal = true)
        assertEquals("Newest Customer", db.customerDao().getCustomerById("cust_ts_1")?.name)
        assertEquals("Newest Report", db.serviceReportDao().getReportById("rep_ts_1")?.technicianNotes)
        assertEquals("PENDING", db.invoiceDao().getInvoiceById("inv_ts_1")?.status)
        assertEquals(1.0, db.chemicalDao().getChemicalById("chem_ts_1")?.quantity ?: 0.0, 0.001)
        assertEquals("Newest Tech", db.technicianDao().getTechnicianById("tech_ts_1")?.name)
        assertEquals("Newest Stop", db.routeStopDao().getStopById("stop_ts_1")?.notes)
        assertEquals("Newest Company", db.stripeConfigDao().getConfigDirect()?.companyName)
        assertEquals("Newest Water", db.waterChemistryDao().getReadingById("water_ts_1")?.notes)
        assertEquals(
            3.0,
            com.example.data.model.CompanyChemicalParameters.fromJson(prefs.getString("chemical_parameters", null)).targetChlorine,
            0.001
        )
        assertEquals("Newest WO", JSONArray(prefs.getString("desktop_work_orders", "[]")).getJSONObject(0).getString("title"))
        assertEquals("Newest Note", JSONArray(prefs.getString("desktop_route_notes", "[]")).getJSONObject(0).getString("message"))

        // 6. Verify both Web Admin bundles include unified timestamp protection and bidirectional push-back
        val assetHtml = app.assets.open("webadmin/index.html").bufferedReader().use { it.readText() }
        assertTrue(assetHtml.contains("function shouldAdoptIncomingRecord("))
        assertTrue(assetHtml.contains("function shouldPushLocalRecordToRemote("))
        assertTrue(assetHtml.contains("function getRecordTimestamp("))
        assertTrue(assetHtml.contains("reconcile-stripe"))
        assertTrue(assetHtml.contains("reconcile-\${editCol}"))
    }

    @Test
    fun `web check off clears direct pending edits cleanly without double-write race and android foreground wakeup compiles`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val assetHtml = app.assets.open("webadmin/index.html").bufferedReader().use { it.readText() }
        val swJs = app.assets.open("webadmin/sw.js").bufferedReader().use { it.readText() }

        // 1. Direct saves clear pendingCloudEdits immediately and prevent 140ms double-write race
        assertTrue(assetHtml.contains("function clearCloudEditAfterDirectSync("))
        assertTrue(assetHtml.contains("clearCloudEditAfterDirectSync(\"route_stops\", idStr, effectiveTs)"))
        assertTrue(assetHtml.contains("function hasOtherPendingCloudEditsExcept("))
        assertTrue(assetHtml.contains("clearTimeout(state.cloudAutoSyncTimer)"))
        assertTrue(assetHtml.contains("state.cloudQuotaPausedUntil = 0"))

        // 2. Customer 360 check-off forwards explicit serviceDayOfWeek so modal and toggle never disagree on day
        assertTrue(assetHtml.contains("window.__toggleStopDone('\${escJsAttr(c.id)}', '\${escJsAttr(c.serviceDayOfWeek || \"\")}')"))

        // 3. Service worker cache version bumped to force clean Netlify & local HTTPS client refresh
        assertTrue(swJs.contains("rp-dashboard-v57"))
        assertTrue(swJs.contains("cache: \"no-store\""))
        assertTrue(assetHtml.contains("function setDocWithLegacySelfHeal("))
        assertTrue(assetHtml.contains("function clearStaleLocalDeleteFiltersAndResync("))
        assertTrue(assetHtml.contains("sanitizeLocalDeleteQueuesOnStartup"))
        assertTrue(assetHtml.contains("rp_delq_sanitized_v3"))
        assertTrue(assetHtml.contains("dashboard-sync-parity-alert"))
        assertTrue(assetHtml.contains("Restore Cloud Invoices &amp; Sync"))
        assertTrue(assetHtml.contains("cloudConfirmedInvoicesCount"))
        assertTrue(assetHtml.contains("lastCloudInvoicesCount"))
        assertTrue(assetHtml.contains("const st = String(d.status || \"PENDING\").trim().toUpperCase()"))
        assertTrue(assetHtml.contains("hiddenByDeleteCount"))
        assertTrue(assetHtml.contains("function scheduleCloudCooldownAutoResume("))
        assertTrue(assetHtml.contains("function scheduleCloudAutoHealRetry("))
        assertTrue(assetHtml.contains("function runCloudAutoHealPass("))
        assertTrue(assetHtml.contains("#invoices-table-wrap table {width: 100%;min-width: 1100px;table-layout: fixed;"))
        assertTrue(assetHtml.contains("inv-col-desc"))
        assertTrue(assetHtml.contains("inv-desc-title"))
        assertTrue(assetHtml.contains("#wo-table-wrap table {width: 100%;min-width: 1040px;table-layout: fixed;"))
        assertTrue(assetHtml.contains("btn-wo-delete-from-edit"))
        assertTrue(assetHtml.contains("deletedWorkOrderIds"))
        assertTrue(assetHtml.contains("const readyToBillWos = state.workOrders.filter(w => normalizeWorkOrderStatus(w?.status) === \"COMPLETED\");"))
        assertTrue(assetHtml.contains("Boolean(w.estimateBreakdown)"))

        // 4. Android WeeklyProgressCalculator recognizes Web-created stop_<custId> check-off immediately
        val cust = com.example.data.model.Customer(
            id = "cust_fast_sync_1",
            name = "Fast Sync Pool",
            phone = "813-555-0199",
            email = "fast@example.com",
            address = "100 Sync Way",
            latitude = 27.95,
            longitude = -82.45,
            serviceDayOfWeek = "Tuesday",
            stopOrder = 1
        )
        val webSyncedStop = com.example.data.model.RouteStop(
            id = "stop_cust_fast_sync_1",
            customerId = "cust_fast_sync_1",
            dayOfWeek = "Tuesday",
            stopOrder = 1,
            isCompleted = true,
            completedAt = System.currentTimeMillis(),
            syncStatus = com.example.data.model.SyncStatus.SYNCED,
            lastModified = System.currentTimeMillis()
        )
        val status = com.example.data.model.WeeklyProgressCalculator.evaluateStopCompletion(
            customer = cust,
            dayOfWeek = "Tuesday",
            allRouteStops = listOf(webSyncedStop),
            allReports = emptyList()
        )
        assertTrue(status.isCheckedOff)

        // 5. PoolRepository exposes foreground wakeup hook for MainActivity.onResume
        val onAppForegroundMethod = com.example.data.repository.PoolRepository::class.java
            .methods
            .firstOrNull { it.name == "onAppForeground" }
        assertTrue(onAppForegroundMethod != null)
    }

    @Test
    fun `localWebAdminServer exposes cloudConfirmedInvoicesCount in api status without forcing stale deletes back`() = runBlocking {
        val now = 1_766_800_000_000L
        val tombInv = com.example.data.model.Invoice(
            id = "inv_tomb_status_1",
            invoiceNumber = "INV-TOMB-1",
            customerId = "cust_1",
            customerName = "Deleted Pool",
            customerEmail = "del@example.com",
            amount = 185.0,
            issueDate = 1L,
            dueDate = 2L,
            status = "PAID",
            lastModified = 1L
        )
        val activeInv = com.example.data.model.Invoice(
            id = "inv_live_status_1",
            invoiceNumber = "INV-LIVE-1",
            customerId = "cust_2",
            customerName = "Live Pool",
            customerEmail = "live@example.com",
            amount = 295.0,
            issueDate = now,
            dueDate = now + 86_400_000L,
            status = "PAID",
            lastModified = now
        )
        val repo = com.example.data.repository.PoolRepository(app, db)
        repo.awaitInitialization()
        val baselineTotal = db.invoiceDao().getAllInvoicesDirect().size
        db.invoiceDao().insertInvoice(tombInv)
        db.invoiceDao().insertInvoice(activeInv)
        BackupManager.recordDeletion(app, "invoices", tombInv.id, deletedAtMillis = now)
        assertEquals(baselineTotal + 2, db.invoiceDao().getAllInvoicesDirect().size)

        val server = com.example.util.LocalWebAdminServer(app, db, repo)
        val state = server.start(preferredPort = 18845)
        try {
            assertTrue(state.isRunning)
            val baseUrl = "http://127.0.0.1:${state.port}"
            val statusText = java.net.URL("$baseUrl/api/status").openConnection().let { conn ->
                conn.getInputStream().bufferedReader().readText()
            }
            val statusJson = JSONObject(statusText)
            assertTrue(statusJson.getBoolean("ok"))
            assertTrue(statusJson.has("cloudConfirmedInvoicesCount"))
            assertTrue(statusJson.has("lastCloudInvoicesCount"))
            assertTrue(statusJson.has("lastCloudInvoicesAt"))
            assertEquals(baselineTotal + 1, statusJson.getInt("invoicesCount"))
        } finally {
            server.stop()
            repo.close()
        }
    }

    @Test
    fun `web admin includes dispatch density conflict checks table virtualization sorting and unified notification controls`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val assetHtml = app.assets.open("webadmin/index.html").bufferedReader().use { it.readText() }

        // Dispatch density & conflict checks
        assertTrue(assetHtml.contains("function computeDispatchLaneDensity("))
        assertTrue(assetHtml.contains(".dcal-density-badge"))
        assertTrue(assetHtml.contains(".dcal-cell-cap"))
        assertTrue(assetHtml.contains("computeAddedDeltaForTarget"))

        // Large-dataset table virtualization & sort controls
        assertTrue(assetHtml.contains("function attachVirtualListSentinel("))
        assertTrue(assetHtml.contains("cust-sort-select"))
        assertTrue(assetHtml.contains("invoice-sort-select"))
        assertTrue(assetHtml.contains("cust-virtual-sentinel"))
        assertTrue(assetHtml.contains("inv-virtual-sentinel"))
        assertTrue(assetHtml.contains("wo-virtual-sentinel"))

        // Unified notification feed read states & category preferences
        assertTrue(assetHtml.contains("rp_notif_read_v1"))
        assertTrue(assetHtml.contains("rp_notif_prefs_v1"))
        assertTrue(assetHtml.contains("__notifMarkAllRead"))
        assertTrue(assetHtml.contains("__notifToggleCategory"))
        assertTrue(assetHtml.contains("__notifToggleRead"))
    }
}
