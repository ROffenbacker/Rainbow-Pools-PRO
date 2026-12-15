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

    private data class HttpResponse(val statusCode: Int, val body: String)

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

            var line: String?
            var contentLength = -1
            while (reader.readLine().also { line = it } != null) {
                if (line!!.isEmpty()) break
                val lower = line!!.lowercase()
                if (lower.startsWith("content-length:")) {
                    contentLength = lower.removePrefix("content-length:").trim().toIntOrNull() ?: -1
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
            return HttpResponse(code, bodyBuilder.toString().trim())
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
}
