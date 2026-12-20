package com.example.util

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PoolDatabase
import com.example.data.model.EmailConfig
import com.example.data.model.Invoice
import com.example.data.model.StripeConfig
import com.example.data.repository.PoolRepository
import com.example.ui.MainViewModel
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import javax.mail.Message
import javax.mail.Session

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SecurityAuditRegressionTest {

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

    private data class RawHttpResp(
        val statusCode: Int,
        val headers: Map<String, String>,
        val body: String
    )

    private fun sendRawHttp(
        port: Int,
        method: String,
        path: String,
        headers: Map<String, String> = emptyMap(),
        body: String = ""
    ): RawHttpResp {
        java.net.Socket("127.0.0.1", port).use { socket ->
            socket.soTimeout = 5000
            val bodyBytes = body.toByteArray(StandardCharsets.UTF_8)
            val req = buildString {
                append("$method $path HTTP/1.1\r\n")
                append("Host: 127.0.0.1:$port\r\n")
                headers.forEach { (k, v) -> append("$k: $v\r\n") }
                if (bodyBytes.isNotEmpty() || method == "POST") {
                    append("Content-Length: ${bodyBytes.size}\r\n")
                }
                append("Connection: close\r\n\r\n")
            }
            val out = socket.getOutputStream()
            out.write(req.toByteArray(StandardCharsets.US_ASCII))
            if (bodyBytes.isNotEmpty()) out.write(bodyBytes)
            out.flush()

            val raw = socket.getInputStream().readBytes().toString(StandardCharsets.UTF_8)
            val splitIdx = raw.indexOf("\r\n\r\n")
            val headerPart = if (splitIdx >= 0) raw.substring(0, splitIdx) else raw
            val bodyPart = if (splitIdx >= 0) raw.substring(splitIdx + 4) else ""
            val lines = headerPart.split("\r\n")
            val statusCode = lines.firstOrNull()?.split(" ")?.getOrNull(1)?.toIntOrNull() ?: 0
            val respHeaders = mutableMapOf<String, String>()
            for (line in lines.drop(1)) {
                val colon = line.indexOf(':')
                if (colon > 0) {
                    respHeaders[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
                }
            }
            return RawHttpResp(statusCode, respHeaders, bodyPart)
        }
    }

    @Test
    fun localWebAdminServerBlocksCrossOriginAndRedactsSecretKey() = runBlocking {
        db.stripeConfigDao().insertConfig(
            StripeConfig(
                id = 1,
                publishableKey = "pk_live_public_ok",
                secretKey = "sk_live_must_never_leak_over_lan",
                companyName = "Rainbow Pools Unlimited LLC"
            )
        )

        val repo = PoolRepository(context, db)
        testRepo = repo
        val localServer = LocalWebAdminServer(context, db, repo)
        server = localServer
        val state = localServer.start(preferredPort = 18820)
        assertTrue(state.isRunning)
        val port = state.port

        // 1. Direct local GET /api/data succeeds, includes security headers, has NO wildcard CORS, and redacts secretKey
        val directResp = sendRawHttp(port, "GET", "/api/data")
        assertEquals(200, directResp.statusCode)
        assertNotEquals("*", directResp.headers["access-control-allow-origin"])
        assertEquals("nosniff", directResp.headers["x-content-type-options"])
        assertEquals("SAMEORIGIN", directResp.headers["x-frame-options"])
        assertEquals("no-referrer", directResp.headers["referrer-policy"])
        assertEquals("none", directResp.headers["x-permitted-cross-domain-policies"])
        assertEquals("camera=(), microphone=(), payment=()", directResp.headers["permissions-policy"])
        assertFalse("Stripe secretKey must never be exposed over /api/data", directResp.body.contains("sk_live_must_never_leak_over_lan"))
        val parsed = JSONObject(directResp.body)
        assertEquals("", parsed.getJSONObject("stripe_config").optString("secretKey"))

        // 2. Cross-origin browser request with malicious Origin header is rejected with 403 Forbidden
        val evilResp = sendRawHttp(port, "GET", "/api/data", headers = mapOf("Origin" to "https://evil.example"))
        assertEquals(403, evilResp.statusCode)
        assertNull(evilResp.headers["access-control-allow-origin"])

        // 3. Cross-site Sec-Fetch-Site request to /api/send-bulk-email is rejected with 403 Forbidden
        val bulkResp = sendRawHttp(
            port = port,
            method = "POST",
            path = "/api/send-bulk-email",
            headers = mapOf(
                "Content-Type" to "application/json",
                "Sec-Fetch-Site" to "cross-site"
            ),
            body = """{"mode":"notice","recipients":[]}"""
        )
        assertEquals(403, bulkResp.statusCode)

        // 4. Same-origin browser request succeeds and reflects only its own validated origin
        val sameOriginResp = sendRawHttp(
            port = port,
            method = "GET",
            path = "/api/status",
            headers = mapOf(
                "Origin" to "http://127.0.0.1:$port",
                "Sec-Fetch-Site" to "same-origin"
            )
        )
        assertEquals(200, sameOriginResp.statusCode)
        assertEquals("http://127.0.0.1:$port", sameOriginResp.headers["access-control-allow-origin"])

        // 5. Malformed JSON on POST /api/data returns clean 400 Bad Request
        val badJsonResp = sendRawHttp(
            port = port,
            method = "POST",
            path = "/api/data",
            headers = mapOf("Content-Type" to "application/json"),
            body = "{not-valid-json"
        )
        assertEquals(400, badJsonResp.statusCode)
    }

    @Test
    fun `reportShareHelper blocks javascript and data checkout URLs and preserves valid https links`() {
        val maliciousInvoice = Invoice(
            id = "inv_xss",
            invoiceNumber = "INV-9001",
            customerId = "cust_1",
            customerName = "Test Owner",
            customerEmail = "owner@example.com",
            amount = 175.0,
            status = "PENDING",
            stripeCheckoutUrl = "javascript:alert(document.cookie)"
        )
        val html = ReportShareHelper.formatHtmlInvoice(maliciousInvoice)
        assertFalse(html.contains("javascript:", ignoreCase = true))
        assertTrue(html.contains("Zelle", ignoreCase = true))

        val plain = ReportShareHelper.formatInvoiceText(maliciousInvoice)
        assertFalse(plain.contains("javascript:", ignoreCase = true))
        assertTrue(plain.contains("Zelle", ignoreCase = true))

        assertEquals(
            "https://checkout.stripe.com/",
            ReportShareHelper.sanitizeHttpUrl("javascript:alert(document.cookie)")
        )
        assertEquals(
            "https://checkout.stripe.com/c/pay/cs_valid_123",
            ReportShareHelper.sanitizeHttpUrl("https://checkout.stripe.com/c/pay/cs_valid_123")
        )
        assertEquals(
            "https://checkout.stripe.com/",
            ReportShareHelper.sanitizeHttpUrl("data:text/html,<script>alert(1)</script>")
        )
    }

    @Test
    fun `directEmailSender strips CRLF header injection and enables TLS server identity verification`() {
        val cfg = EmailConfig(
            senderEmail = "service@rainbowpools.com",
            senderName = "Rainbow Pools\r\nX-Injected: evil",
            smtpHost = "smtp.gmail.com",
            smtpPort = 465,
            useSsl = true,
            appPassword = "abcd efgh ijkl mnop",
            directSendEnabled = true
        )
        val props = DirectEmailSender.buildSmtpProperties(cfg)
        assertEquals("true", props.getProperty("mail.smtp.ssl.checkserveridentity"))
        assertEquals("TLSv1.2 TLSv1.3", props.getProperty("mail.smtp.ssl.protocols"))

        val session = Session.getInstance(props)
        val mime = DirectEmailSender.buildMimeMessage(
            session = session,
            config = cfg,
            toEmail = "customer@example.com",
            subject = "Weekly Report\r\nBcc: attacker@evil.example",
            plainText = "Pool clean",
            htmlBody = "<p>Pool clean</p>",
            inlineImages = emptyList()
        )
        assertFalse(mime.subject.contains("\r"))
        assertFalse(mime.subject.contains("\n"))
        assertNull(mime.getRecipients(Message.RecipientType.BCC))
    }

    @Test
    fun backupManagerOmitsSecretKeyAndPreservesLocalSecretOnRestore() = runBlocking {
        db.stripeConfigDao().insertConfig(
            StripeConfig(
                id = 1,
                publishableKey = "pk_live_123",
                secretKey = "sk_live_device_only_999",
                companyName = "Rainbow Pools Unlimited LLC",
                masterPin = "9142",
                lastModified = 10_000L
            )
        )

        val backupFile = BackupManager.createAutoBackup(context, db)
        assertTrue(backupFile != null && backupFile.exists())
        val backupText = backupFile!!.readText(StandardCharsets.UTF_8)
        assertFalse("Backup JSON must not contain Stripe secretKey", backupText.contains("sk_live_device_only_999"))

        // Syncing a desktop payload with blank secretKey preserves the device-local secretKey
        val incoming = JSONObject(backupText)
        incoming.getJSONObject("stripe_config").put("companyName", "Rainbow Pools Updated")
        incoming.getJSONObject("stripe_config").put("lastModified", 20_000L)
        BackupManager.restoreFromJson(context, db, incoming, preserveNewerLocal = true)

        val afterRestore = db.stripeConfigDao().getConfigDirect()!!
        assertEquals("Rainbow Pools Updated", afterRestore.companyName)
        assertEquals("sk_live_device_only_999", afterRestore.secretKey)
        assertEquals("9142", afterRestore.masterPin)
    }

    @Test
    fun webAdminPortalBundlesMatchAndEnforceSecurityDefenses() {
        val projectRoot = File(System.getProperty("user.dir") ?: ".").let { dir ->
            if (File(dir, "public/index.html").exists()) dir else dir.parentFile ?: dir
        }
        val publicHtml = File(projectRoot, "public/index.html")
        val assetHtml = File(projectRoot, "app/src/main/assets/webadmin/index.html")
        assertTrue("public/index.html should exist", publicHtml.exists())
        assertTrue("assets/webadmin/index.html should exist", assetHtml.exists())

        val publicText = publicHtml.readText(StandardCharsets.UTF_8)
        val assetText = assetHtml.readText(StandardCharsets.UTF_8)
        assertEquals("public/index.html and Android asset bundle must remain byte-for-byte identical", publicText, assetText)

        assertTrue("escJsAttr helper must be defined", publicText.contains("function escJsAttr("))
        assertTrue("safeHttpUrl helper must be defined", publicText.contains("function safeHttpUrl("))
        assertTrue("safeImageSrc helper must be defined", publicText.contains("function safeImageSrc("))
        assertTrue("PIN lockout protection must be present", publicText.contains("pinLockoutUntilMs"))
        assertTrue("CSV formula injection guard must be present", publicText.contains("[=+\\-@]"))
        assertFalse(
            "No inline single-quoted JS string arguments should use raw esc() instead of escJsAttr()",
            publicText.contains("'\${esc(")
        )
        assertFalse(
            "Broken cloudSaveTechnician reference must not exist in web portal",
            publicText.contains("cloudSaveTechnician(")
        )
        assertFalse(
            "Broken syncWorkOrdersToCloud reference must not exist in web portal",
            publicText.contains("syncWorkOrdersToCloud(")
        )
        assertTrue(
            "Web portal manual cloud push must include cloudSaveRouteNotes()",
            publicText.contains("await cloudSaveRouteNotes();")
        )
        assertTrue(
            "Web portal route map must dynamically plot all active customer markers with valid coordinates",
            publicText.contains("plottedActiveMarkers") && publicText.contains("const hasValidCoord =")
        )
        assertTrue(
            "Web portal route map marker popups must display Service Day and Stop Number",
            publicText.contains("<strong>Service Day:</strong>") && publicText.contains("Stop #\${stopNumber}")
        )
        assertTrue(
            "Web portal must configure Firestore persistentLocalCache (IndexedDB) for offline-first mode",
            publicText.contains("persistentLocalCache") && publicText.contains("OfflineIndexedDbStore")
        )
        assertTrue(
            "Web portal UI must explicitly show Offline-First IndexedDB badge and banner",
            publicText.contains("id=\"offline-idb-badge\"") &&
                publicText.contains("id=\"offline-idb-banner\"") &&
                publicText.contains("Offline-First • IndexedDB")
        )
        assertTrue(
            "Web portal topbar must include Last Successful Sync Time status indicator and offline/online listeners",
            publicText.contains("id=\"topbar-last-sync-pill\"") &&
                publicText.contains("function recordSuccessfulSync(") &&
                publicText.contains("window.addEventListener(\"offline\"")
        )
        assertTrue(
            "Web portal must wire Repair Work Order completion email dispatch, Gmail Web compose fallback, and inline invoice dispatch",
            publicText.contains("async function sendWorkOrderRepairReportEmail(") &&
                publicText.contains("function openRepairEmailDeliveryModal(") &&
                publicText.contains("function buildGmailComposeUrl(") &&
                publicText.contains("mode: \"repair_report\"") &&
                publicText.contains("invoice: inv,") &&
                publicText.contains("window.__remindInvoice(inv.id, returnOpts)")
        )
        assertTrue(
            "Web portal must guard against empty Firestore cache/initial snapshots wiping local or phone-synced customers",
            publicText.contains("state.cloudHydratedKeys") &&
                publicText.contains("if (!fromServer && incoming.length === 0 && currentLen > 0)") &&
                publicText.contains("if (incoming.length === 0 && currentLen > 0 && !state.cloudHydratedKeys.has(hydrateKey))")
        )
        assertTrue(
            "Web portal must detect private LAN IP hostnames, format Firebase auth errors clearly, and auto-unlock verified tokenized HTTPS sessions",
            publicText.contains("function isPrivateLanHostname(") &&
                publicText.contains("function formatFirebaseAuthError(") &&
                publicText.contains("if (info.tokenVerified || !info.tokenRequired)")
        )
        assertTrue(
            "Web portal must enforce Field Technician vs Admin/Manager RBAC with structured session metadata",
            publicText.contains("FIELD_TECH_ALLOWED_TABS") &&
                publicText.contains("function applyPortalRoleAccess(") &&
                publicText.contains("function isWebAdminSession(") &&
                publicText.contains("function requireAdminAccess(") &&
                publicText.contains("function findMatchingTechnicianForLogin(") &&
                publicText.contains("WEB_LOGIN_SESSION_META_KEY")
        )
        val publicSw = File(projectRoot, "public/sw.js").readText(StandardCharsets.UTF_8)
        val assetSw = File(projectRoot, "app/src/main/assets/webadmin/sw.js").readText(StandardCharsets.UTF_8)
        assertEquals("public/sw.js and embedded webadmin/sw.js must remain identical", publicSw, assetSw)
        val swVersionNum = Regex("""rp-dashboard-v(\d+)""").find(publicSw)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        assertTrue("Service worker must be bumped to rp-dashboard-v25 or higher (was v$swVersionNum)", swVersionNum >= 25)
        assertTrue(
            "Admin website must include Executive Operations Pulse, Billing Command Strip, Invoice Cards/Table toggle, Report Quick Filters, and quota-safe local draft fallback",
            publicText.contains("id=\"dashboard-ops-pulse\"") &&
                publicText.contains("id=\"invoice-command-strip\"") &&
                publicText.contains("id=\"invoices-cards-grid\"") &&
                publicText.contains("id=\"invoice-search\"") &&
                publicText.contains("id=\"btn-inv-view-cards\"") &&
                publicText.contains("id=\"btn-inv-remind-overdue\"") &&
                publicText.contains("id=\"reports-quick-filters\"") &&
                publicText.contains("class=\"rep-clickable-row\"") &&
                publicText.contains("inv-clickable-row") &&
                publicText.contains("function buildQuotaSafeLocalDraft(")
        )
        assertTrue(
            "Admin website flagship upgrades must include Command Palette, Action Center Drawer, Collapsible Sidebar Rail, Executive Briefing, Chemical Health/LSI Gauge, and Analytics P&L Donut",
            publicText.contains("id=\"cmd-palette-backdrop\"") &&
                publicText.contains("id=\"btn-open-cmd-palette\"") &&
                publicText.contains("id=\"notif-drawer-backdrop\"") &&
                publicText.contains("id=\"btn-notif-center\"") &&
                publicText.contains("id=\"btn-sidebar-collapse\"") &&
                publicText.contains("id=\"qa-exec-briefing\"") &&
                publicText.contains("id=\"chem-health-strip\"") &&
                publicText.contains("lsi-spectrum-needle") &&
                publicText.contains("pnl-visual-grid") &&
                publicText.contains("window.__openExecutiveBriefing") &&
                publicText.contains("window.__openChemReorderSheet")
        )
        assertTrue(
            "Client-side admin invoice and profile handlers must enforce requireAdminAccess guards",
            publicText.contains("requireAdminAccess(\"Marking invoices paid\")") &&
                publicText.contains("requireAdminAccess(\"Reopening invoices\")") &&
                publicText.contains("requireAdminAccess(\"Deleting invoices\")") &&
                publicText.contains("requireAdminAccess(\"Viewing or emailing invoices\")") &&
                publicText.contains("requireAdminAccess(\"Viewing technician profiles\")") &&
                publicText.contains("requireAdminAccess(\"Scheduling filter clean work orders\")")
        )
        assertTrue(
            "Work orders portal must provide Dispatch Command hero, Cards, Drag-and-Drop Kanban Board, Table views, Lightbox, and Batch Billing",
            publicText.contains("id=\"wo-command-hero\"") &&
                publicText.contains("id=\"wo-tech-workload-strip\"") &&
                publicText.contains("id=\"wo-cards-grid\"") &&
                publicText.contains("id=\"wo-kanban-board\"") &&
                publicText.contains("id=\"btn-wo-view-cards\"") &&
                publicText.contains("window.__quickStartWorkOrder") &&
                publicText.contains("window.__woDropOnColumn") &&
                publicText.contains("window.__openWoPhotoLightbox") &&
                publicText.contains("window.__billAllReadyWorkOrders")
        )
        assertTrue(
            "Customer portal cards and rows must be directly clickable with Cards/Table view toggle",
            publicText.contains("id=\"customers-cards-grid\"") &&
                publicText.contains("class=\"customer-card ") &&
                publicText.contains("class=\"customer-row-clickable\"") &&
                publicText.contains("id=\"btn-cust-view-cards\"")
        )
        assertTrue(
            "Routes & Maps must include the Dispatch & Scheduling Calendar sub-page with drag-and-drop, recurring weekly stops, route optimization, emergency requests, and automatic technician notifications",
            publicText.contains("id=\"routes-view-toggle\"") &&
                publicText.contains("id=\"btn-routes-view-map\"") &&
                publicText.contains("id=\"btn-routes-view-calendar\"") &&
                publicText.contains("id=\"routes-calendar-subview\"") &&
                publicText.contains("dcalDragEngineBound") &&
                publicText.contains("dcalActiveDrag") &&
                publicText.contains("window.__dcalOptimizeDay") &&
                publicText.contains("window.__dcalOptimizeWeek") &&
                publicText.contains("window.__openEmergencyDispatchModal") &&
                publicText.contains("async function autoNotifyTechForDispatch(") &&
                publicText.contains("id=\"btn-dcal-autonotify\"") &&
                publicText.contains("window.closeModal = closeModal;")
        )
        assertFalse(
            "Web portal must avoid unguarded CSS.escape calls for WebView compatibility",
            publicText.contains("CSS.escape(")
        )
        assertEquals(
            "https://dashboard.stripe.com/",
            IntentSafety.sanitizeExternalHttpUrl("https://dashboard.stripe.com/")
        )
        assertEquals("", IntentSafety.sanitizeExternalHttpUrl("javascript:alert(1)"))
        assertEquals("", IntentSafety.sanitizeExternalHttpUrl("file:///etc/passwd"))
        assertEquals("", IntentSafety.sanitizeExternalHttpUrl("   "))
        assertTrue(
            "Radar overlay HUD must include subtle toggle animations, critical alert pulse, and reduced-motion safeguards",
            publicText.contains("radarHudCriticalPulse") &&
                publicText.contains("hud-level-critical") &&
                publicText.contains("radar-weather-hud-alert")
        )
        assertTrue(
            "Web portal sync status badge must debounce transient background syncs and poll blips",
            publicText.contains("function beginSyncBadgeActivity(") &&
                publicText.contains("state.phonePollFailStreak >= 3") &&
                publicText.contains("state.lastCountReconcileSig")
        )
        assertTrue(
            "Route map container must include interactive legend key for stops and technician start markers",
            publicText.contains("function buildRouteMapLegendHtml(") &&
                publicText.contains("window.__toggleRouteMapLegendFilter") &&
                publicText.contains("window.__toggleRouteMapLegendDay") &&
                publicText.contains("window.__focusRouteMapStartMarker")
        )

        val poolRepoText = File(projectRoot, "app/src/main/java/com/example/data/repository/PoolRepository.kt")
            .readText(StandardCharsets.UTF_8)
        assertTrue(
            "Android Firestore realtime listeners must never mass-delete local records on an empty unremoved snapshot",
            poolRepoText.contains("if (isAuthoritativeSnapshot)") &&
                poolRepoText.contains("(remoteIds.isNotEmpty() || hasExplicitRemoved)")
        )
        assertTrue(
            "Chemicals Firestore listener must compare tombstone deletion time against remoteMod",
            poolRepoText.contains("val delTs = BackupManager.getDeletedTimestamp(context, \"chemicals\", id)")
        )
        // Verify no hardcoded Stripe key literals remain in production Kotlin sources
        val javaRoot = File(projectRoot, "app/src/main/java")
        val hardcodedStripeKeyFiles = javaRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { f ->
                val txt = f.readText(StandardCharsets.UTF_8)
                txt.contains("sk_live_51Mz") || txt.contains("pk_live_51Mz") || txt.contains("pk_test_51Mz")
            }
            .map { it.name }
            .toList()
        assertTrue(
            "Production Kotlin sources must not contain hardcoded Stripe API keys: $hardcodedStripeKeyFiles",
            hardcodedStripeKeyFiles.isEmpty()
        )
    }

    @Test
    fun androidBackupRulesExcludeLocalTlsKeysAndApiTokens() {
        val projectRoot = File(System.getProperty("user.dir") ?: ".").let { dir ->
            if (File(dir, "app/src/main/res/xml/backup_rules.xml").exists()) dir else dir.parentFile ?: dir
        }
        val backupRules = File(projectRoot, "app/src/main/res/xml/backup_rules.xml").readText(StandardCharsets.UTF_8)
        val extractionRules = File(projectRoot, "app/src/main/res/xml/data_extraction_rules.xml").readText(StandardCharsets.UTF_8)

        for (requiredExclusion in listOf(
            """path="local_ssl"""",
            """path="rainbow_email_prefs.xml"""",
            """path="rainbow_local_ssl_tokens_enc.xml"""",
            """path="rainbow_local_ssl_tokens_priv.xml"""",
            """path="crm_auto_backup.json""""
        )) {
            assertTrue("backup_rules.xml must exclude $requiredExclusion", backupRules.contains(requiredExclusion))
            assertTrue("data_extraction_rules.xml must exclude $requiredExclusion", extractionRules.contains(requiredExclusion))
        }
    }

    @Test
    fun cloudSyncCodeNeverUploadsStripeSecretKey() {
        val projectRoot = File(System.getProperty("user.dir") ?: ".").let { dir ->
            if (File(dir, "app/src/main/java/com/example/util/BackupManager.kt").exists()) dir else dir.parentFile ?: dir
        }
        val backupMgr = File(projectRoot, "app/src/main/java/com/example/util/BackupManager.kt").readText(StandardCharsets.UTF_8)
        val poolRepo = File(projectRoot, "app/src/main/java/com/example/data/repository/PoolRepository.kt").readText(StandardCharsets.UTF_8)

        assertFalse("BackupManager cloud backup must not upload stripeConfig.secretKey", backupMgr.contains(""""secretKey" to stripeConfig.secretKey"""))
        assertFalse("PoolRepository Firestore map must not upload config.secretKey", poolRepo.contains(""""secretKey" to config.secretKey"""))
    }

    @Test
    fun immediateFirestoreAutoSyncIsWiredAcrossWebPortalAndAndroid() = runBlocking {
        val projectRoot = File(System.getProperty("user.dir") ?: ".").let { dir ->
            if (File(dir, "public/index.html").exists()) dir else dir.parentFile ?: dir
        }
        val publicText = File(projectRoot, "public/index.html").readText(StandardCharsets.UTF_8)

        assertTrue("mergeWithPendingAdmin must be hoisted to top-level scope", publicText.contains("function mergeWithPendingAdmin("))
        assertTrue("Web portal must define scheduleImmediateCloudAutoSync", publicText.contains("function scheduleImmediateCloudAutoSync("))
        assertTrue("Web portal must define flushImmediateCloudAutoSync", publicText.contains("async function flushImmediateCloudAutoSync("))
        assertTrue("Web portal must define reconcileWorkOrdersAndNotesWithCloud", publicText.contains("async function reconcileWorkOrdersAndNotesWithCloud("))
        assertTrue("saveDraftToLocal must trigger immediate Firestore auto-sync", publicText.contains("scheduleImmediateCloudAutoSync(\"edit\""))
        assertTrue("cloudSaveWorkOrders must immediately refresh Work Orders Data State", publicText.contains("markCloudSyncCompleted({ includesWorkOrders: true })"))
        assertFalse(
            "Firebase Auth listener must NOT be gated off when local Wi-Fi server is active",
            publicText.contains("if (auth && !state.localServer)")
        )

        // Verify Android PoolRepository persists dirty flag for deferred Work Order cloud sync and updates live state
        val repo = PoolRepository(context, db)
        testRepo = repo
        val wo = com.example.data.model.WorkOrder(
            id = "wo_autosync_test",
            customerId = "cust_1",
            customerName = "AutoSync Pool",
            category = "Filter Clean",
            priority = "High",
            notes = "Immediate Firestore sync test",
            status = "OPEN"
        )
        repo.saveWorkOrdersList(listOf(wo))
        val prefs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
        assertTrue(
            "Offline/unauthenticated Work Order save must persist cloud-dirty flag for automatic retry on reconnect",
            prefs.getBoolean("desktop_work_orders_cloud_dirty", false)
        )
        assertEquals(1, repo.workOrdersSyncState.value.totalCount)
        assertTrue(repo.workOrdersSyncState.value.lastSyncedAtMillis > 0L)

        repo.addRouteStatusNote(
            dayOfWeek = "Monday",
            technicianName = "Lead Tech",
            statusTag = "Update",
            message = "Auto-sync route status check"
        )
        assertTrue(
            "Offline/unauthenticated Route Note save must persist cloud-dirty flag for automatic retry on reconnect",
            prefs.getBoolean("desktop_route_notes_cloud_dirty", false)
        )
    }

    @Test
    fun repairReportBuildsCidPhotoAttachmentsAndLocalServerAcceptsInlineInvoiceAndRepairPayloads() = runBlocking {
        // 1x1 transparent PNG data URI
        val tinyPng = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII="
        val wo = com.example.data.model.WorkOrder(
            id = "wo_email_test",
            customerId = "cust_repair_1",
            customerName = "Crystal Pool Owner",
            category = "Pump / Motor Repair",
            priority = "High",
            assignedTechnician = "Robert Offenbacker",
            estimate = 325.0,
            status = "COMPLETED",
            serviceReport = com.example.data.model.WorkOrderServiceReport(
                id = "worep_email_test",
                workOrderId = "wo_email_test",
                customerId = "cust_repair_1",
                customerName = "Crystal Pool Owner",
                category = "Pump / Motor Repair",
                technicianName = "Robert Offenbacker",
                workPerformed = "Replaced shaft seal and tested pump housing.",
                partsReplaced = "PS-201 Seal Kit",
                equipmentTested = true,
                photos = listOf(tinyPng)
            )
        )
        val inlinePhotos = ReportShareHelper.buildRepairReportInlineAttachments(wo)
        assertEquals(1, inlinePhotos.size)
        assertEquals("repair_photo_1", inlinePhotos.first().contentId)
        assertEquals("image/png", inlinePhotos.first().mimeType)
        assertTrue(inlinePhotos.first().bytes.isNotEmpty())

        val cidHtml = ReportShareHelper.formatRepairReportHtml(wo, useCidPhotos = true)
        assertTrue("Repair HTML email should reference CID photo attachment", cidHtml.contains("""src="cid:repair_photo_1""""))
        assertFalse("CID repair HTML should not embed raw data URI when useCidPhotos=true", cidHtml.contains("data:image/png;base64"))

        val plain = ReportShareHelper.formatRepairReportPlainText(wo)
        assertTrue(plain.contains("Crystal Pool Owner"))
        assertTrue(plain.contains("Replaced shaft seal"))
        assertTrue(plain.contains("PS-201 Seal Kit"))

        // Verify LocalWebAdminServer cleanly responds with needsConfig when SMTP is not yet set for both repair_report and inline invoice
        val repo = PoolRepository(context, db)
        testRepo = repo
        val localServer = LocalWebAdminServer(context, db, repo)
        server = localServer
        val state = localServer.start(preferredPort = 18824)
        assertTrue(state.isRunning)

        val repairResp = sendRawHttp(
            port = state.port,
            method = "POST",
            path = "/api/send-bulk-email",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"mode":"repair_report","workOrderId":"wo_email_test","toEmail":"owner@example.com"}"""
        )
        assertEquals(200, repairResp.statusCode)
        val repairJson = JSONObject(repairResp.body)
        assertTrue("Unconfigured SMTP should cleanly return needsConfig=true", repairJson.optBoolean("needsConfig"))

        val invResp = sendRawHttp(
            port = state.port,
            method = "POST",
            path = "/api/send-bulk-email",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"mode":"invoices","invoiceIds":["inv_inline_1"],"toEmail":"owner@example.com","invoice":{"id":"inv_inline_1","invoiceNumber":"INV-888111","customerId":"cust_repair_1","customerName":"Crystal Pool Owner","customerEmail":"owner@example.com","amount":325.0,"status":"PENDING","description":"Pump Repair"}}"""
        )
        assertEquals(200, invResp.statusCode)
        val invJson = JSONObject(invResp.body)
        assertTrue("Unconfigured SMTP should cleanly return needsConfig=true for inline invoice", invJson.optBoolean("needsConfig"))
    }

    @Test
    fun fieldTechnicianWebLoginIsScopedAndCannotEscalateToAdmin() = runBlocking {
        db.stripeConfigDao().insertConfig(
            StripeConfig(
                id = 1,
                companyName = "Rainbow Pools Unlimited",
                masterPin = "1234",
                publishableKey = "pk_live_test_123",
                secretKey = "sk_live_secret_999"
            )
        )
        db.technicianDao().insertTechnician(
            com.example.data.model.Technician(
                id = "tech_001",
                name = "Robert Offenbacker",
                pin = "1234",
                isLead = true,
                isActive = true
            )
        )
        db.technicianDao().insertTechnician(
            com.example.data.model.Technician(
                id = "tech_002",
                name = "Alex Martinez",
                pin = "1234", // Intentionally matches masterPin to verify zero privilege escalation!
                isLead = false,
                isActive = true
            )
        )
        db.customerDao().insertCustomer(
            com.example.data.model.Customer(
                id = "cust_alex",
                name = "Alex Assigned Pool",
                address = "101 Palm Ln",
                phone = "813-555-0101",
                email = "alex.client@example.com",
                latitude = 27.99,
                longitude = -82.28,
                assignedTechnician = "Alex Martinez",
                monthlyRate = 195.0,
                serviceDayOfWeek = "Monday"
            )
        )
        db.customerDao().insertCustomer(
            com.example.data.model.Customer(
                id = "cust_other",
                name = "Admin Only VIP Pool",
                address = "202 Executive Blvd",
                phone = "813-555-0202",
                email = "vip@example.com",
                latitude = 27.98,
                longitude = -82.29,
                assignedTechnician = "Robert Offenbacker",
                monthlyRate = 450.0,
                serviceDayOfWeek = "Monday"
            )
        )
        db.invoiceDao().insertInvoice(
            com.example.data.model.Invoice(
                id = "inv_secret_1",
                invoiceNumber = "INV-1001",
                customerId = "cust_other",
                customerName = "Admin Only VIP Pool",
                customerEmail = "vip@example.com",
                amount = 450.0,
                description = "Monthly Service",
                status = "PENDING"
            )
        )
        db.serviceReportDao().insertReport(
            com.example.data.model.ServiceReport(
                id = "rep_alex_1",
                customerId = "cust_alex",
                customerName = "Alex Assigned Pool",
                address = "101 Palm Ln",
                technicianName = "Alex Martinez",
                technicianNotes = "Alex weekly pool check"
            )
        )
        db.serviceReportDao().insertReport(
            com.example.data.model.ServiceReport(
                id = "rep_vip_secret",
                customerId = "cust_other",
                customerName = "Admin Only VIP Pool",
                address = "202 Executive Blvd",
                technicianName = "Robert Offenbacker",
                technicianNotes = "VIP private gate notes"
            )
        )

        val repo = PoolRepository(context, db)
        testRepo = repo
        val localServer = LocalWebAdminServer(context, db, repo)
        server = localServer
        val state = localServer.start(preferredPort = 18829)
        assertTrue(state.isRunning)

        // 1. Typo "alex martiniez" with PIN "1234" MUST match Alex Martinez as Field Technician (NEVER Admin!)
        val typoAuth = sendRawHttp(
            port = state.port,
            method = "POST",
            path = "/api/auth/token",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"operator":"alex martiniez","pin":"1234"}"""
        )
        assertEquals(200, typoAuth.statusCode)
        val typoJson = JSONObject(typoAuth.body)
        assertTrue(typoJson.optBoolean("ok"))
        assertFalse("Regular cleaning tech must NEVER receive admin privileges", typoJson.optBoolean("isAdmin", true))
        val techToken = typoJson.optString("token")
        assertTrue("Field tech must receive scoped rp_tech_ token", techToken.startsWith("rp_tech_"))
        assertEquals("Alex Martinez", typoJson.optString("operator"))

        // 2. Unrecognized operator with master PIN MUST fail closed (401) — never escalate to Admin
        val unknownAuth = sendRawHttp(
            port = state.port,
            method = "POST",
            path = "/api/auth/token",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"operator":"random stranger","pin":"1234"}"""
        )
        assertEquals(401, unknownAuth.statusCode)

        // 3. Field tech token MUST get 403 Forbidden on Admin-only endpoints
        val techHeaders = mapOf(
            "Authorization" to "Bearer $techToken",
            "Content-Type" to "application/json"
        )
        for (adminPath in listOf("/api/send-bulk-email", "/api/ssl/rotate-token", "/api/email-prefs", "/api/notify-tech")) {
            val resp = sendRawHttp(
                port = state.port,
                method = "POST",
                path = adminPath,
                headers = techHeaders,
                body = "{}"
            )
            assertEquals("Field tech must be blocked from $adminPath", 403, resp.statusCode)
        }

        // 4. Scoped GET /api/data returns ONLY Alex's customer (zeroed rate), 0 invoices, scrubbed config, no other tech PINs
        val techDataResp = sendRawHttp(
            port = state.port,
            method = "GET",
            path = "/api/data",
            headers = mapOf("Authorization" to "Bearer $techToken")
        )
        assertEquals(200, techDataResp.statusCode)
        val techData = JSONObject(techDataResp.body)
        val techCustomers = techData.getJSONArray("customers")
        assertEquals(1, techCustomers.length())
        assertEquals("cust_alex", techCustomers.getJSONObject(0).getString("id"))
        assertEquals(0.0, techCustomers.getJSONObject(0).getDouble("monthlyRate"), 0.001)
        assertEquals(0, techData.getJSONArray("invoices").length())
        val techReports = techData.getJSONArray("reports")
        assertEquals("Field tech GET /api/data must only include assigned customer's reports", 1, techReports.length())
        assertEquals("rep_alex_1", techReports.getJSONObject(0).getString("id"))
        assertFalse("Field tech payload must not expose other tech's customer", techDataResp.body.contains("Admin Only VIP Pool"))
        assertFalse("Field tech payload must not expose other tech's service report notes", techDataResp.body.contains("VIP private gate notes"))
        assertFalse("Field tech payload must not expose Stripe keys", techDataResp.body.contains("pk_live_test_123"))

        // 5. Scoped POST /api/data with injected fake customer/invoice/config MUST NOT mutate admin data in Room,
        //    AND valid Field Tech reports for assigned customers MUST persist while spoofed reports for other customers are rejected
        val tamperedPayload = JSONObject().apply {
            put("customers", org.json.JSONArray().put(JSONObject().apply {
                put("id", "cust_injected")
                put("name", "Injected Pool")
                put("monthlyRate", 9999.0)
            }))
            put("invoices", org.json.JSONArray())
            put("reports", org.json.JSONArray()
                .put(JSONObject().apply {
                    put("id", "rep_alex_synced")
                    put("customerId", "cust_alex")
                    put("customerName", "Alex Assigned Pool")
                    put("address", "101 Palm Ln")
                    put("technicianName", "Alex Martinez")
                    put("technicianNotes", "Synced from field portal")
                    put("lastModified", System.currentTimeMillis())
                })
                .put(JSONObject().apply {
                    put("id", "rep_vip_spoof")
                    put("customerId", "cust_other")
                    put("customerName", "Admin Only VIP Pool")
                    put("address", "202 Executive Blvd")
                    put("technicianName", "Alex Martinez")
                    put("technicianNotes", "Unauthorized report")
                    put("lastModified", System.currentTimeMillis())
                })
            )
            put("stripe_config", JSONObject().apply {
                put("companyName", "Hacked Pools")
                put("masterPin", "0000")
            })
        }
        val techPost = sendRawHttp(
            port = state.port,
            method = "POST",
            path = "/api/data",
            headers = techHeaders,
            body = tamperedPayload.toString()
        )
        assertEquals(200, techPost.statusCode)
        assertEquals("Rainbow Pools Unlimited", db.stripeConfigDao().getConfigDirect()?.companyName)
        assertEquals("1234", db.stripeConfigDao().getConfigDirect()?.masterPin)
        assertEquals(2, db.customerDao().getAllCustomersDirect().size)
        assertEquals(1, db.invoiceDao().getAllInvoicesDirect().size)
        val allReportIds = db.serviceReportDao().getAllReportsDirect().map { it.id }.toSet()
        assertTrue("Assigned customer's report pushed by Field Tech must persist", allReportIds.contains("rep_alex_synced"))
        assertFalse("Unassigned customer's spoofed report pushed by Field Tech must be blocked", allReportIds.contains("rep_vip_spoof"))

        // 6. Admin / Manager login ("Robert Offenbacker") still gets full access
        val adminAuth = sendRawHttp(
            port = state.port,
            method = "POST",
            path = "/api/auth/token",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"operator":"Robert Offenbacker","pin":"1234"}"""
        )
        assertEquals(200, adminAuth.statusCode)
        val adminJson = JSONObject(adminAuth.body)
        assertTrue("Lead Admin / Manager must receive isAdmin=true", adminJson.optBoolean("isAdmin"))
        val adminToken = adminJson.optString("token")
        assertFalse("Admin token must not be a scoped tech token", adminToken.startsWith("rp_tech_"))

        val adminDataResp = sendRawHttp(
            port = state.port,
            method = "GET",
            path = "/api/data",
            headers = mapOf("Authorization" to "Bearer $adminToken")
        )
        assertEquals(200, adminDataResp.statusCode)
        val adminData = JSONObject(adminDataResp.body)
        assertEquals(2, adminData.getJSONArray("customers").length())
        assertEquals(1, adminData.getJSONArray("invoices").length())

        // 7. Expired Field Tech session MUST be rejected immediately on /api/data (401)
        localServer.expireFieldTechSessionForTest(techToken)
        val expiredTechResp = sendRawHttp(
            port = state.port,
            method = "GET",
            path = "/api/data",
            headers = mapOf("Authorization" to "Bearer $techToken")
        )
        assertEquals("Expired Field Tech token must fail with 401", 401, expiredTechResp.statusCode)
    }

    @Test
    fun repairPhotoSanitizerBlocksSvgAndAttributeBreakoutsAndPoolBannerCachesBytes() {
        val validTinyPng = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII="
        val maliciousSvg = "data:image/svg+xml;base64,PHN2ZyBvbmxvYWQ9YWxlcnQoMSk+PC9zdmc+"
        val quoteBreakout = """data:image/png;base64,AAAA" onerror="alert(1)"""

        assertNull("SVG data URIs must be rejected", ReportShareHelper.sanitizeRasterDataImageUri(maliciousSvg))
        assertNull("Quote breakout payloads must be rejected", ReportShareHelper.sanitizeRasterDataImageUri(quoteBreakout))
        assertEquals(validTinyPng, ReportShareHelper.sanitizeRasterDataImageUri(validTinyPng))

        val wo = com.example.data.model.WorkOrder(
            id = "wo_svg_block",
            customerId = "cust_1",
            customerName = "Safe Pool",
            category = "Filter Clean",
            status = "COMPLETED",
            serviceReport = com.example.data.model.WorkOrderServiceReport(
                id = "rep_svg_block",
                workOrderId = "wo_svg_block",
                customerId = "cust_1",
                customerName = "Safe Pool",
                category = "Filter Clean",
                technicianName = "Alex Tech",
                workPerformed = "Cleaned cartridges",
                photos = listOf(maliciousSvg, quoteBreakout, validTinyPng)
            )
        )
        val inlineAttachments = ReportShareHelper.buildRepairReportInlineAttachments(wo)
        assertEquals("Only the single safe raster PNG should become an inline attachment", 1, inlineAttachments.size)
        assertEquals("image/png", inlineAttachments.first().mimeType)

        val rawHtml = ReportShareHelper.formatRepairReportHtml(wo, useCidPhotos = false)
        assertFalse("SVG payload must never appear in repair report HTML", rawHtml.contains("svg+xml", ignoreCase = true))
        assertFalse("Injected onerror attribute must never appear in repair report HTML", rawHtml.contains("onerror", ignoreCase = true))
        assertTrue("Safe raster PNG must remain in repair report HTML", rawHtml.contains(validTinyPng))

        val firstBanner = ReportShareHelper.getPoolProofPngBytes()
        val secondBanner = ReportShareHelper.getPoolProofPngBytes()
        assertTrue("Pool banner PNG should be non-empty", firstBanner.isNotEmpty())
        assertTrue("Pool banner PNG should return cached byte array instance", firstBanner === secondBanner)
    }

    @Test
    fun localWebAdminServerSupportsGzipEtag304AndFastEmailStatusMetadata(): Unit = runBlocking {
        val repo = PoolRepository(context, db)
        testRepo = repo
        val localServer = LocalWebAdminServer(context, db, repo)
        server = localServer
        val state = localServer.start(preferredPort = 18833)
        assertTrue(state.isRunning)

        // 1. Static asset request with Accept-Encoding: gzip returns gzipped payload + ETag
        val gzResp = sendRawHttp(
            port = state.port,
            method = "GET",
            path = "/",
            headers = mapOf("Accept-Encoding" to "gzip, deflate")
        )
        assertEquals(200, gzResp.statusCode)
        assertEquals("gzip", gzResp.headers["content-encoding"])
        val etag = gzResp.headers["etag"]
        assertTrue("Static HTML should include an ETag header", !etag.isNullOrBlank())

        // 2. Conditional GET with matching If-None-Match returns 304 Not Modified with empty body
        val notModResp = sendRawHttp(
            port = state.port,
            method = "GET",
            path = "/",
            headers = mapOf("If-None-Match" to etag!!)
        )
        assertEquals(304, notModResp.statusCode)
        assertEquals("", notModResp.body)

        // 3. EmailCredentialsStore.loadStatusMetadata() reflects state without triggering Keystore decryption failures
        val testKey = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val prodEmailStore = EmailCredentialsStore(context)
        var blockedWithoutKeystore = false
        try {
            prodEmailStore.saveConfig(EmailConfig(appPassword = "test-app-password-1234"))
        } catch (_: SecurityException) {
            blockedWithoutKeystore = true
        }
        assertTrue("Expected SecurityException when saving SMTP password without Android Keystore", blockedWithoutKeystore)

        val emailStore = EmailCredentialsStore(context) { testKey }
        emailStore.saveConfig(EmailConfig(appPassword = ""))
        val emptyMeta = emailStore.loadStatusMetadata()
        assertFalse(emptyMeta.hasAppPassword)
        assertFalse(emptyMeta.isConfiguredForDirectSend)

        emailStore.saveConfig(
            EmailConfig(
                senderEmail = "ops@rainbowpools.com",
                senderName = "Rainbow Pools",
                smtpHost = "smtp.gmail.com",
                smtpPort = 465,
                useSsl = true,
                appPassword = "test-app-password-1234",
                directSendEnabled = true
            )
        )
        val configuredMeta = emailStore.loadStatusMetadata()
        assertTrue(configuredMeta.hasAppPassword)
        assertTrue(configuredMeta.isConfiguredForDirectSend)
        assertEquals("ops@rainbowpools.com", configuredMeta.senderEmail)
        emailStore.saveConfig(EmailConfig(appPassword = ""))
    }

    @Test
    fun wifiRestoreOfWorkOrdersAndRouteNotesMarksCloudDirtyFlags() = runBlocking {
        val prefs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean("desktop_work_orders_cloud_dirty", false)
            .putBoolean("desktop_route_notes_cloud_dirty", false)
            .commit()

        val payload = JSONObject().apply {
            put("version", 2)
            put("timestamp", System.currentTimeMillis())
            put("work_orders", org.json.JSONArray().put(JSONObject().apply {
                put("id", "wo_wifi_dirty_1")
                put("customerId", "cust_1")
                put("customerName", "Dirty Sync Pool")
                put("category", "Pump Repair")
                put("status", "OPEN")
                put("lastModified", System.currentTimeMillis())
            }))
            put("route_notes", org.json.JSONArray().put(JSONObject().apply {
                put("id", "rnote_wifi_dirty_1")
                put("dayOfWeek", "Tuesday")
                put("technicianName", "Robert Offenbacker")
                put("message", "Gate code updated")
                put("lastModified", System.currentTimeMillis())
            }))
        }

        val restored = BackupManager.restoreFromJson(context, db, payload, preserveNewerLocal = true)
        assertTrue("Restore should report changes", restored)
        assertTrue(
            "Wi-Fi push of work orders must mark desktop_work_orders_cloud_dirty for offline cloud reconciliation",
            prefs.getBoolean("desktop_work_orders_cloud_dirty", false)
        )
        assertTrue(
            "Wi-Fi push of route notes must mark desktop_route_notes_cloud_dirty for offline cloud reconciliation",
            prefs.getBoolean("desktop_route_notes_cloud_dirty", false)
        )
    }

    @Test
    fun geminiFlashStreamingAndInputSecurityBounds() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<com.example.PoolApplication>()
        val vm = MainViewModel(app)

        // 1. Initial greeting present and non-empty
        val initialMessages = vm.aiChatMessages.value
        assertTrue("Initial chat messages should contain greeting", initialMessages.isNotEmpty())
        assertEquals("model", initialMessages.first().first)
        assertTrue(initialMessages.first().second.contains("AI", ignoreCase = true))

        // 2. Blank prompt is safely rejected
        vm.askGeminiAssistant("   ")
        assertEquals(initialMessages.size, vm.aiChatMessages.value.size)

        // 3. Clear chat resets history
        vm.clearAiChat()
        assertEquals(1, vm.aiChatMessages.value.size)
        assertTrue(vm.aiChatMessages.value.first().second.contains("Chat history cleared"))

        // 4. Memory bounds: Chat history must never exceed 40 messages
        for (i in 1..25) {
            vm.askGeminiAssistant("Question $i")
        }
        assertTrue(
            "Chat history must be capped to 40 items to prevent unbounded memory growth, actual: ${vm.aiChatMessages.value.size}",
            vm.aiChatMessages.value.size <= 40
        )
    }
}
