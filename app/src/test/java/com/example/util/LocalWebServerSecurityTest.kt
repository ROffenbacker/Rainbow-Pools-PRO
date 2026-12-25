package com.example.util

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PoolDatabase
import com.example.data.model.Customer
import com.example.data.model.StripeConfig
import com.example.data.model.Technician
import com.example.data.repository.PoolRepository
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Socket
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocalWebServerSecurityTest {

    private lateinit var context: Context
    private lateinit var db: PoolDatabase
    private lateinit var repo: PoolRepository
    private var server: LocalWebAdminServer? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        java.io.File(context.filesDir, "crm_auto_backup.json").delete()
        db = Room.inMemoryDatabaseBuilder(context, PoolDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = PoolRepository(context, db)
        kotlinx.coroutines.runBlocking {
            repo.awaitInitialization()
        }
        db.clearAllTables()
    }

    @After
    fun tearDown() {
        runCatching { server?.stop() }
        runCatching { repo.close() }
        db.close()
    }

    private data class HttpResponse(
        val statusCode: Int,
        val body: String,
        val headers: Map<String, String> = emptyMap()
    )

    private fun sendRawHttp(
        port: Int,
        method: String,
        path: String,
        headers: Map<String, String> = emptyMap(),
        body: String = ""
    ): HttpResponse {
        Socket("127.0.0.1", port).use { socket ->
            socket.soTimeout = 5000
            val out = OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8)
            out.write("$method $path HTTP/1.1\r\n")
            out.write("Host: 127.0.0.1:$port\r\n")
            out.write("Connection: close\r\n")
            if (body.isNotEmpty() && !headers.containsKey("Content-Length")) {
                val len = body.toByteArray(StandardCharsets.UTF_8).size
                out.write("Content-Length: $len\r\n")
            }
            for ((k, v) in headers) {
                out.write("$k: $v\r\n")
            }
            out.write("\r\n")
            if (body.isNotEmpty()) {
                out.write(body)
            }
            out.flush()

            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))
            val statusLine = reader.readLine() ?: ""
            val parts = statusLine.split(" ")
            val code = if (parts.size >= 2) parts[1].toIntOrNull() ?: 0 else 0

            val responseHeaders = mutableMapOf<String, String>()
            var line: String?
            var contentLength = -1
            while (reader.readLine().also { line = it } != null) {
                if (line!!.isEmpty()) break
                val colonIdx = line!!.indexOf(':')
                if (colonIdx > 0) {
                    val key = line!!.substring(0, colonIdx).trim().lowercase()
                    val value = line!!.substring(colonIdx + 1).trim()
                    responseHeaders[key] = value
                    if (key == "content-length") {
                        contentLength = value.toIntOrNull() ?: -1
                    }
                }
            }

            val bodyBuilder = StringBuilder()
            if (contentLength > 0) {
                val buf = CharArray(contentLength)
                var readTotal = 0
                while (readTotal < contentLength) {
                    val r = reader.read(buf, readTotal, contentLength - readTotal)
                    if (r == -1) break
                    readTotal += r
                }
                bodyBuilder.append(buf, 0, readTotal)
            } else {
                while (reader.readLine().also { line = it } != null) {
                    bodyBuilder.append(line).append("\n")
                }
            }
            return HttpResponse(code, bodyBuilder.toString().trim(), responseHeaders)
        }
    }

    @Test
    fun `three consecutive failed auth attempts trigger progressive 30-second lockout`() {
        val srv = LocalWebAdminServer(context, db, repo)
        server = srv
        val state = srv.start(preferredPort = 18835)
        assertTrue(state.isRunning)

        // Attempt 1: Failed PIN
        val resp1 = sendRawHttp(
            port = state.port,
            method = "POST",
            path = "/api/auth/token",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"operator":"Unknown","pin":"0000"}"""
        )
        assertEquals(401, resp1.statusCode)

        // Attempt 2: Failed PIN
        val resp2 = sendRawHttp(
            port = state.port,
            method = "POST",
            path = "/api/auth/token",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"operator":"Unknown","pin":"0000"}"""
        )
        assertEquals(401, resp2.statusCode)

        // Attempt 3: Failed PIN
        val resp3 = sendRawHttp(
            port = state.port,
            method = "POST",
            path = "/api/auth/token",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"operator":"Unknown","pin":"0000"}"""
        )
        assertEquals(401, resp3.statusCode)

        // Attempt 4: Should now be locked out with HTTP 429 Too Many Requests
        val resp4 = sendRawHttp(
            port = state.port,
            method = "POST",
            path = "/api/auth/token",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"operator":"Unknown","pin":"0000"}"""
        )
        assertEquals(429, resp4.statusCode)
        assertTrue("Response should indicate lockout", resp4.body.contains("Too many failed attempts"))
    }

    @Test
    fun `field tech session receives 403 on admin-only endpoints while admin succeeds`() {
        val hashedLeadPin = CredentialHasher.hashPin("9142")
        val hashedTechPin = CredentialHasher.hashPin("2244")

        kotlinx.coroutines.runBlocking {
            db.technicianDao().insertTechnician(
                Technician(id = "lead_01", name = "Robert Lead", pin = hashedLeadPin, isLead = true, isActive = true)
            )
            db.technicianDao().insertTechnician(
                Technician(id = "tech_02", name = "Alex Tech", pin = hashedTechPin, isLead = false, isActive = true)
            )
            db.stripeConfigDao().insertConfig(
                StripeConfig(id = 1, masterPin = hashedLeadPin, companyName = "Rainbow Pools Security Test")
            )
        }

        val srv = LocalWebAdminServer(context, db, repo)
        server = srv
        val state = srv.start(preferredPort = 18836)
        assertTrue(state.isRunning)

        // Log in as Alex Tech
        val techAuth = sendRawHttp(
            port = state.port,
            method = "POST",
            path = "/api/auth/token",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"operator":"Alex Tech","pin":"2244"}"""
        )
        assertEquals(200, techAuth.statusCode)
        val techJson = JSONObject(techAuth.body)
        assertFalse(techJson.optBoolean("isAdmin"))
        val techToken = techJson.optString("token")
        assertTrue("Token must be a 256-bit secure session token", techToken.startsWith("rp_tech_") && techToken.length >= 70)

        // Log in as Robert Lead (Admin)
        val adminAuth = sendRawHttp(
            port = state.port,
            method = "POST",
            path = "/api/auth/token",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"operator":"Robert Lead","pin":"9142"}"""
        )
        assertEquals(200, adminAuth.statusCode)
        val adminJson = JSONObject(adminAuth.body)
        assertTrue(adminJson.optBoolean("isAdmin"))
        val adminToken = adminJson.optString("token")

        val techHeaders = mapOf("Authorization" to "Bearer $techToken")
        val adminHeaders = mapOf("Authorization" to "Bearer $adminToken")

        val adminOnlyEndpoints = listOf(
            "/api/billing",
            "/api/settings",
            "/api/export",
            "/api/technicians"
        )

        for (endpoint in adminOnlyEndpoints) {
            val techResp = sendRawHttp(port = state.port, method = "GET", path = endpoint, headers = techHeaders)
            assertEquals("Field tech must be rejected with 403 on $endpoint", 403, techResp.statusCode)

            val adminResp = sendRawHttp(port = state.port, method = "GET", path = endpoint, headers = adminHeaders)
            assertEquals("Admin must be allowed on $endpoint", 200, adminResp.statusCode)
        }

        // Test DELETE endpoint
        val techDelete = sendRawHttp(port = state.port, method = "DELETE", path = "/api/customer/cust_1", headers = techHeaders)
        assertEquals(403, techDelete.statusCode)

        val adminDelete = sendRawHttp(port = state.port, method = "DELETE", path = "/api/customer/cust_1", headers = adminHeaders)
        assertEquals(200, adminDelete.statusCode)
    }

    @Test
    fun `expired session token is rejected with 401`() {
        val hashedTechPin = CredentialHasher.hashPin("3355")
        kotlinx.coroutines.runBlocking {
            db.technicianDao().insertTechnician(
                Technician(id = "tech_03", name = "Jordan Field", pin = hashedTechPin, isLead = false, isActive = true)
            )
        }
        val srv = LocalWebAdminServer(context, db, repo)
        server = srv
        val state = srv.start(preferredPort = 18837)
        assertTrue(state.isRunning)

        val authResp = sendRawHttp(
            port = state.port,
            method = "POST",
            path = "/api/auth/token",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"operator":"Jordan Field","pin":"3355"}"""
        )
        assertEquals(200, authResp.statusCode)
        val token = JSONObject(authResp.body).optString("token")

        // Valid session can access /api/data
        val validResp = sendRawHttp(
            port = state.port,
            method = "GET",
            path = "/api/data",
            headers = mapOf("Authorization" to "Bearer $token")
        )
        assertEquals(200, validResp.statusCode)

        // Expire session (> 12 hours)
        srv.expireFieldTechSessionForTest(token)

        val expiredResp = sendRawHttp(
            port = state.port,
            method = "GET",
            path = "/api/data",
            headers = mapOf("Authorization" to "Bearer $token")
        )
        assertEquals(401, expiredResp.statusCode)
    }

    @Test
    fun `lead admin authenticates with hashed masterPin or custom lead PIN while rejecting stale 1234`() {
        val hashedMaster = CredentialHasher.hashPin("5588")
        val hashedLeadCustom = CredentialHasher.hashPin("9142")
        kotlinx.coroutines.runBlocking {
            db.stripeConfigDao().insertConfig(StripeConfig(masterPin = hashedMaster))
            db.technicianDao().insertTechnician(
                Technician(id = "tech_001", name = "Robert Offenbacker", pin = hashedLeadCustom, isLead = true, isActive = true)
            )
        }
        val srv = LocalWebAdminServer(context, db, repo)
        server = srv
        val state = srv.start(preferredPort = 18847)
        assertTrue(state.isRunning)
        assertTrue(srv.areSocketsHealthy())

        // 1. Custom lead PIN 9142 must succeed as Admin
        val leadResp = sendRawHttp(
            port = state.port,
            method = "POST",
            path = "/api/auth/token",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"operator":"Robert Offenbacker","pin":"9142"}"""
        )
        assertEquals("Lead PIN auth failed: ${leadResp.body}", 200, leadResp.statusCode)
        val leadJson = JSONObject(leadResp.body)
        assertTrue(leadJson.optBoolean("ok"))
        assertTrue(leadJson.optBoolean("isAdmin"))
        assertTrue(leadJson.optString("token").startsWith("rp_"))

        // 2. Master PIN 5588 must also succeed as Admin
        val masterResp = sendRawHttp(
            port = state.port,
            method = "POST",
            path = "/api/auth/token",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"operator":"Robert Offenbacker","pin":"5588"}"""
        )
        assertEquals(200, masterResp.statusCode)
        assertTrue(JSONObject(masterResp.body).optBoolean("isAdmin"))

        // 3. Stale default 1234 must be rejected with 401
        val staleResp = sendRawHttp(
            port = state.port,
            method = "POST",
            path = "/api/auth/token",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"operator":"Robert Offenbacker","pin":"1234"}"""
        )
        assertEquals(401, staleResp.statusCode)
    }

    @Test
    fun `photo endpoint requires auth, blocks arbitrary schemes and traversal, and returns private no-store headers`() {
        val hashedTechPin = CredentialHasher.hashPin("4477")
        kotlinx.coroutines.runBlocking {
            db.technicianDao().insertTechnician(
                Technician(id = "tech_photo", name = "Taylor Photo", pin = hashedTechPin, isLead = false, isActive = true)
            )
        }

        val equipDir = java.io.File(context.filesDir, "photos/equipment").apply { mkdirs() }
        val validPhoto = java.io.File(equipDir, "test_pump.jpg")
        val fakeJpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10)
        validPhoto.writeBytes(fakeJpegBytes)
        val outsideSecret = java.io.File(context.filesDir, "secret.jpg").apply { writeBytes(fakeJpegBytes) }

        val srv = LocalWebAdminServer(context, db, repo)
        srv.strictLoopbackToken = true
        server = srv
        val state = srv.start(preferredPort = 18848)
        assertTrue(state.isRunning)

        try {
            // Unauthenticated requests must receive 401 even on loopback when strictLoopbackToken is true
            assertEquals(401, sendRawHttp(state.port, "GET", "/api/photo?id=test_pump.jpg").statusCode)
            assertEquals(401, sendRawHttp(state.port, "GET", "/api/photo?uri=content://com.example/secret").statusCode)
            assertEquals(401, sendRawHttp(state.port, "GET", "/photos/test_pump.jpg").statusCode)

            // Obtain valid field tech token
            val authResp = sendRawHttp(
                port = state.port,
                method = "POST",
                path = "/api/auth/token",
                headers = mapOf("Content-Type" to "application/json"),
                body = """{"operator":"Taylor Photo","pin":"4477"}"""
            )
            assertEquals(200, authResp.statusCode)
            val token = JSONObject(authResp.body).optString("token")
            val authHeaders = mapOf("Authorization" to "Bearer $token")

            // Blocked arbitrary URI schemes and traversal attempts must return 400
            val blockedRefs = listOf(
                "/api/photo?uri=content://com.example/secret",
                "/api/photo?uri=file:///etc/passwd",
                "/api/photo?id=../../secret.jpg",
                "/photos/..%2fsecret.jpg",
                "/api/photo?id=../secret.jpg"
            )
            for (path in blockedRefs) {
                val resp = sendRawHttp(state.port, "GET", path, headers = authHeaders)
                assertEquals("Expected 400 for blocked photo path: $path", 400, resp.statusCode)
            }

            // Valid opaque filename under approved equipment directory returns 200 with private no-store cache headers
            val okResp = sendRawHttp(state.port, "GET", "/api/photo?id=test_pump.jpg", headers = authHeaders)
            assertEquals(200, okResp.statusCode)
            assertEquals("image/jpeg", okResp.headers["content-type"])
            val cacheControl = okResp.headers["cache-control"].orEmpty()
            assertTrue("Expected private no-store Cache-Control, got: $cacheControl", cacheControl.contains("private") && cacheControl.contains("no-store"))
            assertFalse("Cache-Control must not be public: $cacheControl", cacheControl.contains("public", ignoreCase = true))
            assertEquals("no-cache", okResp.headers["pragma"])
        } finally {
            validPhoto.delete()
            outsideSecret.delete()
        }
    }

    @Test
    fun `enterprise admin endpoints enforce RBAC honest telemetry forged signature block and url safety`() {
        val hashedLeadPin = CredentialHasher.hashPin("9142")
        val hashedTechPin = CredentialHasher.hashPin("2244")

        kotlinx.coroutines.runBlocking {
            db.technicianDao().insertTechnician(
                Technician(id = "lead_ent", name = "Robert Lead", pin = hashedLeadPin, isLead = true, isActive = true)
            )
            db.technicianDao().insertTechnician(
                Technician(id = "tech_ent", name = "Alex Tech", pin = hashedTechPin, isLead = false, isActive = true)
            )
            db.stripeConfigDao().insertConfig(
                StripeConfig(
                    id = 1,
                    masterPin = hashedLeadPin,
                    secretKey = "sk_live_enterprise_must_never_leak",
                    companyName = "Rainbow Pools Enterprise"
                )
            )
        }

        val srv = LocalWebAdminServer(context, db, repo)
        srv.strictLoopbackToken = true
        server = srv
        val state = srv.start(preferredPort = 18841)
        assertTrue(state.isRunning)

        // Unauthenticated and invalid-token callers must get 401
        assertEquals(401, sendRawHttp(state.port, "GET", "/api/admin/overview").statusCode)
        assertEquals(
            401,
            sendRawHttp(
                state.port,
                "GET",
                "/api/admin/overview",
                headers = mapOf("Authorization" to "Bearer rp_invalid_token_test")
            ).statusCode
        )

        val techAuth = sendRawHttp(
            state.port, "POST", "/api/auth/token",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"operator":"Alex Tech","pin":"2244"}"""
        )
        val techHeaders = mapOf("Authorization" to "Bearer ${JSONObject(techAuth.body).optString("token")}")

        val adminAuth = sendRawHttp(
            state.port, "POST", "/api/auth/token",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"operator":"Robert Lead","pin":"9142"}"""
        )
        val adminHeaders = mapOf("Authorization" to "Bearer ${JSONObject(adminAuth.body).optString("token")}")

        // Field tech must receive 403 on all /api/admin/* endpoints
        assertEquals(403, sendRawHttp(state.port, "GET", "/api/admin/overview", headers = techHeaders).statusCode)
        assertEquals(403, sendRawHttp(state.port, "GET", "/api/admin/diagnostics", headers = techHeaders).statusCode)
        assertEquals(403, sendRawHttp(
            state.port, "POST", "/api/admin/documents/save",
            headers = techHeaders + ("Content-Type" to "application/json"),
            body = """{"title":"Blocked","category":"SERVICE_AGREEMENT","bodyContent":"Test"}"""
        ).statusCode)

        // Admin receives full overview with honest cloud telemetry and zero secrets
        val overviewResp = sendRawHttp(state.port, "GET", "/api/admin/overview", headers = adminHeaders)
        assertEquals(200, overviewResp.statusCode)
        assertFalse(overviewResp.body.contains("sk_live_enterprise_must_never_leak"))
        val overview = JSONObject(overviewResp.body)
        assertTrue(overview.optBoolean("ok"))
        assertEquals("COUNT_TELEMETRY_ONLY", overview.getJSONObject("controlCenter").getJSONObject("backupDr").optString("cloudScheduleKind"))
        assertTrue(overview.has("platformUpgrades"))
        assertTrue(overview.has("trainingCatalog"))
        assertTrue(overview.has("branding"))

        // Safe diagnostics export excludes secret keys
        val diagResp = sendRawHttp(state.port, "GET", "/api/admin/diagnostics", headers = adminHeaders)
        assertEquals(200, diagResp.statusCode)
        assertFalse(diagResp.body.contains("sk_live_enterprise_must_never_leak"))
        assertEquals("project_elevate_safe_diagnostics_v1", JSONObject(diagResp.body).optString("schema"))

        // Admin cannot forge a customer signature via /api/admin/documents/save
        val saveDocResp = sendRawHttp(
            state.port, "POST", "/api/admin/documents/save",
            headers = adminHeaders + ("Content-Type" to "application/json"),
            body = """{"title":"Test Agreement","category":"SERVICE_AGREEMENT","bodyContent":"Weekly service terms","signedByName":"Forged Customer","signedAtMillis":1700000000000}"""
        )
        assertEquals(200, saveDocResp.statusCode)
        val savedDocs = JSONObject(saveDocResp.body).getJSONObject("platformUpgrades").getJSONArray("documents")
        val created = savedDocs.getJSONObject(0)
        assertEquals("Test Agreement", created.optString("title"))
        assertEquals("", created.optString("signedByName"))
        assertEquals(0L, created.optLong("signedAtMillis"))

        // Branding rejects javascript: website URLs
        val brandResp = sendRawHttp(
            state.port, "POST", "/api/admin/branding",
            headers = adminHeaders + ("Content-Type" to "application/json"),
            body = """{"tagline":"Crystal Clear","websiteUrl":"javascript:alert(1)","primaryColorHex":"#0284c7"}"""
        )
        assertEquals(200, brandResp.statusCode)
        val savedBrand = JSONObject(brandResp.body).getJSONObject("branding")
        assertEquals("Crystal Clear", savedBrand.optString("tagline"))
        assertFalse(savedBrand.optString("websiteUrl").contains("javascript", ignoreCase = true))
        assertEquals("#0284C7", savedBrand.optString("primaryColorHex"))
    }

    @Test
    fun `wave 8 enterprise ops enforce RBAC server-side quiz grading real WO conversion and BILL-01 rounding`() {
        // 1. BILL-01 exact decimal HALF_UP rounding eliminates binary floating-point drift on 1.005
        assertEquals(1.01, IntelligentEstimatingEngine.roundCents(1.005), 0.0)
        assertEquals(1.01, LocalWebAdminEnterpriseOpsHandler.roundHalfUp(1.005), 0.0)
        assertEquals(101L, LocalWebAdminEnterpriseOpsHandler.toMinorUnits(1.005))
        assertEquals(268L, LocalWebAdminEnterpriseOpsHandler.toMinorUnits(2.675))

        val hashedLeadPin = CredentialHasher.hashPin("9142")
        val hashedTechPin = CredentialHasher.hashPin("2244")
        kotlinx.coroutines.runBlocking {
            db.technicianDao().insertTechnician(
                Technician(id = "lead_w8", name = "Robert Lead", pin = hashedLeadPin, isLead = true, isActive = true)
            )
            db.technicianDao().insertTechnician(
                Technician(id = "tech_w8", name = "Alex Tech", pin = hashedTechPin, isLead = false, isActive = true)
            )
            db.stripeConfigDao().insertConfig(
                StripeConfig(id = 1, masterPin = hashedLeadPin, companyName = "Rainbow Pools Wave 8")
            )
            db.customerDao().insertCustomer(
                Customer(
                    id = "cust_w8",
                    name = "Sunrise Pool",
                    address = "100 Palm Blvd",
                    phone = "555-0108",
                    email = "sunrise@example.com",
                    latitude = 26.5,
                    longitude = -80.1,
                    monthlyRate = 185.0,
                    serviceDayOfWeek = "Monday"
                )
            )
        }

        val srv = LocalWebAdminServer(context, db, repo)
        srv.strictLoopbackToken = true
        server = srv
        val state = srv.start(preferredPort = 18842)
        assertTrue(state.isRunning)

        val techAuth = sendRawHttp(
            state.port, "POST", "/api/auth/token",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"operator":"Alex Tech","pin":"2244"}"""
        )
        val techHeaders = mapOf("Authorization" to "Bearer ${JSONObject(techAuth.body).optString("token")}")

        val adminAuth = sendRawHttp(
            state.port, "POST", "/api/auth/token",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"operator":"Robert Lead","pin":"9142"}"""
        )
        val adminHeaders = mapOf("Authorization" to "Bearer ${JSONObject(adminAuth.body).optString("token")}")

        // 2. Field tech blocked from Wave 8 admin endpoints
        assertEquals(403, sendRawHttp(state.port, "GET", "/api/admin/bi", headers = techHeaders).statusCode)
        assertEquals(
            403,
            sendRawHttp(
                state.port, "POST", "/api/admin/tenant/switch",
                headers = techHeaders + ("Content-Type" to "application/json"),
                body = """{"tenantId":"tenant_other"}"""
            ).statusCode
        )

        // 3. Admin BI endpoint returns minor-unit precision metadata
        val biResp = sendRawHttp(state.port, "GET", "/api/admin/bi", headers = adminHeaders)
        assertEquals(200, biResp.statusCode)
        val biJson = JSONObject(biResp.body)
        assertEquals("USD", biJson.optString("currency"))
        assertEquals("HALF_UP_MINOR_UNITS", biJson.optString("roundingMode"))
        assertTrue(biJson.has("realized"))
        assertTrue(biJson.has("projected"))

        // 4. Overview omits correctIndex from trainingQuizQuestions
        val overviewResp = sendRawHttp(state.port, "GET", "/api/admin/overview", headers = adminHeaders)
        assertEquals(200, overviewResp.statusCode)
        val overview = JSONObject(overviewResp.body)
        val quizObj = overview.getJSONObject("trainingQuizQuestions")
        assertTrue(quizObj.length() > 0)
        assertFalse("Quiz payload must not leak correctIndex", quizObj.toString().contains("correctIndex"))

        // 5. Academy quiz grading ignores spoofed scorePercent / certificateCode and grades server-side
        val firstModuleId = TrainingAcademyEngine.MODULES.first().id
        val firstModule = TrainingAcademyEngine.MODULES.first()
        val wrongAnswers = JSONObject().apply {
            firstModule.quiz.forEach { q -> put(q.id, (q.correctIndex + 1) % q.options.size) }
        }
        val quizResp = sendRawHttp(
            state.port, "POST", "/api/admin/platform-upgrades/academy/submit-quiz",
            headers = adminHeaders + ("Content-Type" to "application/json"),
            body = JSONObject()
                .put("moduleId", firstModuleId)
                .put("technicianName", "Robert Lead")
                .put("answers", wrongAnswers)
                .put("scorePercent", 100)
                .put("certificateCode", "FAKE-CERT-999")
                .toString()
        )
        assertEquals(200, quizResp.statusCode)
        val quizResult = JSONObject(quizResp.body)
        assertFalse(quizResult.optBoolean("passed"))
        assertEquals(0, quizResult.optInt("scorePercent"))
        assertFalse(quizResult.optString("certificateCode").contains("FAKE-CERT"))

        // 6. Unauthorized tenant switch fails closed with 403
        val switchResp = sendRawHttp(
            state.port, "POST", "/api/admin/tenant/switch",
            headers = adminHeaders + ("Content-Type" to "application/json"),
            body = """{"tenantId":"tenant_unauthorized_999"}"""
        )
        assertEquals(403, switchResp.statusCode)

        // 7. Rotate LAN token returns masked token only and invalidates prior sessions
        val rotateResp = sendRawHttp(
            state.port, "POST", "/api/admin/security/rotate-lan-token",
            headers = adminHeaders + ("Content-Type" to "application/json"),
            body = "{}"
        )
        assertEquals(200, rotateResp.statusCode)
        val maskedToken = JSONObject(rotateResp.body).optString("maskedToken")
        assertTrue(maskedToken.isNotBlank())
        assertFalse(rotateResp.body.contains("\"token\""))
        assertEquals(401, sendRawHttp(state.port, "GET", "/api/admin/bi", headers = adminHeaders).statusCode)

        // Re-authenticate after token rotation
        val freshAdminAuth = sendRawHttp(
            state.port, "POST", "/api/auth/token",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"operator":"Robert Lead","pin":"9142"}"""
        )
        assertEquals(200, freshAdminAuth.statusCode)
        val freshAdminHeaders = mapOf("Authorization" to "Bearer ${JSONObject(freshAdminAuth.body).optString("token")}")

        // 8. Unified Comms appointment request converts to a real SCHEDULED WorkOrder in Room
        val apptResp = sendRawHttp(
            state.port, "POST", "/api/admin/platform-upgrades/comms/create-appointment",
            headers = freshAdminHeaders + ("Content-Type" to "application/json"),
            body = """{"customerId":"cust_w8","requestType":"Pump Inspection","preferredDate":"2026-12-22","notes":"Check pressure gauge"}"""
        )
        assertEquals(200, apptResp.statusCode)
        val requestId = JSONObject(apptResp.body).optString("requestId")
        assertTrue(requestId.isNotBlank())

        val convResp = sendRawHttp(
            state.port, "POST", "/api/admin/platform-upgrades/comms/convert-to-wo",
            headers = freshAdminHeaders + ("Content-Type" to "application/json"),
            body = JSONObject().put("requestId", requestId).put("assignedTechnician", "Robert Lead").toString()
        )
        assertEquals(200, convResp.statusCode)
        val woId = JSONObject(convResp.body).optString("workOrderId")
        assertTrue(woId.isNotBlank())
        val persistedWo = repo.workOrders.value.firstOrNull { it.id == woId }
        assertEquals("SCHEDULED", persistedWo?.status)
        assertEquals("cust_w8", persistedWo?.customerId)
    }

    @Test
    fun `wave 9 enterprise parity routes enforce RBAC validate AI models and expose notifications`() {
        val hashedLeadPin = CredentialHasher.hashPin("9149")
        val hashedTechPin = CredentialHasher.hashPin("2249")
        kotlinx.coroutines.runBlocking {
            db.technicianDao().insertTechnician(
                Technician(id = "lead_w9", name = "Robert Lead", pin = hashedLeadPin, isLead = true, isActive = true)
            )
            db.technicianDao().insertTechnician(
                Technician(id = "tech_w9", name = "Alex Tech", pin = hashedTechPin, isLead = false, isActive = true)
            )
            db.stripeConfigDao().insertConfig(
                StripeConfig(id = 1, masterPin = hashedLeadPin, companyName = "Rainbow Pools Wave 9")
            )
        }

        val srv = LocalWebAdminServer(context, db, repo)
        srv.strictLoopbackToken = true
        server = srv
        val state = srv.start(preferredPort = 18849)
        assertTrue(state.isRunning)

        val techAuth = sendRawHttp(
            state.port, "POST", "/api/auth/token",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"operator":"Alex Tech","pin":"2249"}"""
        )
        val techHeaders = mapOf("Authorization" to "Bearer ${JSONObject(techAuth.body).optString("token")}")

        val adminAuth = sendRawHttp(
            state.port, "POST", "/api/auth/token",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"operator":"Robert Lead","pin":"9149"}"""
        )
        val adminHeaders = mapOf("Authorization" to "Bearer ${JSONObject(adminAuth.body).optString("token")}")

        // 1. Field technician blocked from Wave 9 admin routes
        assertEquals(403, sendRawHttp(state.port, "GET", "/api/admin/vault/export", headers = techHeaders).statusCode)
        assertEquals(403, sendRawHttp(
            state.port, "POST", "/api/admin/notifications/mark-all-read",
            headers = techHeaders + ("Content-Type" to "application/json"),
            body = "{}"
        ).statusCode)
        assertEquals(403, sendRawHttp(
            state.port, "POST", "/api/admin/ai-gateway/task-route",
            headers = techHeaders + ("Content-Type" to "application/json"),
            body = """{"taskType":"CHEMISTRY_DIAGNOSIS","primaryModel":"fake-model","fallbackModel":"fake-model"}"""
        ).statusCode)
        assertEquals(403, sendRawHttp(
            state.port, "POST", "/api/admin/platform-upgrades/integrations/config",
            headers = techHeaders + ("Content-Type" to "application/json"),
            body = """{"connectorId":"int_scp_poolcorp","syncMode":"Daily"}"""
        ).statusCode)

        // 2. Overview includes liveOps, notifications, syncInfo, integrationHealth, AI token counters & taskRoutes
        val ovResp = sendRawHttp(state.port, "GET", "/api/admin/overview", headers = adminHeaders)
        assertEquals(200, ovResp.statusCode)
        val ov = JSONObject(ovResp.body)
        assertTrue(ov.has("liveOps"))
        assertTrue(ov.has("notifications"))
        val cc = ov.getJSONObject("controlCenter")
        assertTrue(cc.has("syncInfo"))
        assertTrue(cc.has("integrationHealth"))
        assertTrue(cc.getJSONObject("aiPolicy").has("taskRoutes"))
        assertTrue(cc.getJSONObject("aiPolicy").has("supportedModels"))
        assertTrue(cc.getJSONObject("aiUsage").has("monthInputTokens"))

        // 3. Notification Center mark-read, category mute, mark-all-read, reset-read
        assertEquals(200, sendRawHttp(
            state.port, "POST", "/api/admin/notifications/mark-read",
            headers = adminHeaders + ("Content-Type" to "application/json"),
            body = """{"notificationId":"inv_test_1","read":true}"""
        ).statusCode)
        assertEquals(200, sendRawHttp(
            state.port, "POST", "/api/admin/notifications/category-pref",
            headers = adminHeaders + ("Content-Type" to "application/json"),
            body = """{"category":"LOW_CHEMICAL","enabled":false}"""
        ).statusCode)
        assertEquals(200, sendRawHttp(
            state.port, "POST", "/api/admin/notifications/mark-all-read",
            headers = adminHeaders + ("Content-Type" to "application/json"),
            body = "{}"
        ).statusCode)
        assertEquals(200, sendRawHttp(
            state.port, "POST", "/api/admin/notifications/reset-read",
            headers = adminHeaders + ("Content-Type" to "application/json"),
            body = "{}"
        ).statusCode)

        // 4. AI task route rejects unsupported model IDs with 400
        assertEquals(400, sendRawHttp(
            state.port, "POST", "/api/admin/ai-gateway/task-route",
            headers = adminHeaders + ("Content-Type" to "application/json"),
            body = """{"taskType":"CHEMISTRY_DIAGNOSIS","primaryModel":"unsupported-model-xyz","fallbackModel":"unsupported-model-xyz"}"""
        ).statusCode)

        // 5. Integration connector config update persists cleanly
        val cfgResp = sendRawHttp(
            state.port, "POST", "/api/admin/platform-upgrades/integrations/config",
            headers = adminHeaders + ("Content-Type" to "application/json"),
            body = """{"connectorId":"int_scp_poolcorp","syncMode":"Scheduled Daily","endpointOrAccountLabel":"Branch #42"}"""
        )
        assertEquals(200, cfgResp.statusCode)
    }

    @Test
    fun `v179 LAN academy endpoints stay provisional never mint authoritative certificates and block tech spoofing`() {
        val hashedLeadPin = CredentialHasher.hashPin("9159")
        val hashedTechPin = CredentialHasher.hashPin("4421")
        kotlinx.coroutines.runBlocking {
            db.technicianDao().insertTechnician(
                Technician(id = "lead_v179", name = "Robert Lead", pin = hashedLeadPin, isLead = true, isActive = true)
            )
            db.technicianDao().insertTechnician(
                Technician(id = "tech_v179", name = "Alex Tech", pin = hashedTechPin, isLead = false, isActive = true)
            )
            db.stripeConfigDao().insertConfig(
                StripeConfig(id = 1, masterPin = hashedLeadPin, companyName = "Rainbow Pools v179")
            )
        }

        val srv = LocalWebAdminServer(context, db, repo)
        srv.strictLoopbackToken = true
        server = srv
        val state = srv.start(preferredPort = 18859)
        assertTrue(state.isRunning)

        val techAuth = sendRawHttp(
            state.port, "POST", "/api/auth/token",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"operator":"Alex Tech","pin":"4421"}"""
        )
        assertEquals(200, techAuth.statusCode)
        val techHeaders = mapOf("Authorization" to "Bearer ${JSONObject(techAuth.body).optString("token")}")

        // 1. Even with 100% correct answers over LAN, local grading must NEVER mint an authoritative certificate
        val firstModule = TrainingAcademyEngine.MODULES.first()
        val correctAnswers = JSONObject().apply {
            firstModule.quiz.forEach { q -> put(q.id, q.correctIndex) }
        }
        val quizResp = sendRawHttp(
            state.port, "POST", "/api/tech/academy/submit-quiz",
            headers = techHeaders + ("Content-Type" to "application/json"),
            body = JSONObject()
                .put("moduleId", firstModule.id)
                .put("technicianId", "spoofed_other_tech")
                .put("technicianName", "Spoofed Admin")
                .put("answers", correctAnswers)
                .put("certificateCode", "FAKE-LAN-CERT-123")
                .toString()
        )
        assertEquals(200, quizResp.statusCode)
        val quizJson = JSONObject(quizResp.body)
        assertEquals("SAVED_LOCAL", quizJson.optString("syncStatus"))
        assertEquals("ANDROID_LAN", quizJson.optString("source"))
        assertFalse("LAN quiz must not claim authoritative=true", quizJson.optBoolean("authoritative"))
        assertTrue("LAN quiz must declare provisionalLan=true", quizJson.optBoolean("provisionalLan"))
        assertTrue("LAN practice score should reflect 100%", quizJson.optBoolean("practicePassed"))
        assertFalse("LAN quiz must NOT mark authoritative passed=true", quizJson.optBoolean("passed"))
        assertEquals(100, quizJson.optInt("scorePercent"))
        assertEquals("LAN quiz must NOT mint an authoritative certificate code", "", quizJson.optString("certificateCode"))
        assertEquals("Non-admin caller must be bound to authenticated session actor, not spoofed name", "Alex Tech", quizJson.optString("technicianName"))

        // 2. Safety ack over LAN must also be SAVED_LOCAL and non-authoritative
        val ackResp = sendRawHttp(
            state.port, "POST", "/api/tech/academy/ack-safety",
            headers = techHeaders + ("Content-Type" to "application/json"),
            body = JSONObject()
                .put("procedureId", "safe_muriatic_acid")
                .put("technicianName", "Spoofed Admin")
                .toString()
        )
        assertEquals(200, ackResp.statusCode)
        val ackJson = JSONObject(ackResp.body)
        assertEquals("SAVED_LOCAL", ackJson.optString("syncStatus"))
        assertEquals("ANDROID_LAN", ackJson.optString("source"))
        assertFalse("LAN safety ack must not claim authoritative=true", ackJson.optBoolean("authoritative"))
        assertTrue("LAN safety ack must declare provisionalLan=true", ackJson.optBoolean("provisionalLan"))
        assertEquals("Alex Tech", ackJson.optString("technicianName"))

        // 3. GET /api/tech/academy/state exposes provisionalLan=true and source=ANDROID_LAN
        val stateResp = sendRawHttp(state.port, "GET", "/api/tech/academy/state", headers = techHeaders)
        assertEquals(200, stateResp.statusCode)
        val stateJson = JSONObject(stateResp.body)
        assertEquals("ANDROID_LAN", stateJson.optString("source"))
        assertTrue(stateJson.optBoolean("provisionalLan"))
        assertFalse(stateJson.optBoolean("authoritative"))
    }
}


