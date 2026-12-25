package com.example.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Permanent anti-drift contract guard ensuring the Local Wi-Fi Web Admin Portal
 * (`app/src/main/assets/webadmin/{index.html,sw.js}`) never falls out of sync with:
 * 1. The mirrored hosted asset bundle (`public/{index.html,sw.js}`)
 * 2. The Android server routes in [LocalWebAdminEnterpriseHandler] & [LocalWebAdminEnterpriseOpsHandler]
 * 3. Required Enterprise Control Center & Suite sub-tabs and critical action controls
 * 4. Automatic Enterprise Overview loading on phone probe and Admin PIN unlock
 */
class PortalParityContractTest {

    private fun projectFile(relativePath: String): File {
        val candidates = listOf(
            File(relativePath),
            File("../$relativePath"),
            File(System.getProperty("user.dir") ?: ".", relativePath)
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate project file: $relativePath (cwd=${System.getProperty("user.dir")})")
    }

    @Test
    fun webadmin_assets_and_public_mirror_are_byte_identical() {
        val androidHtml = projectFile("app/src/main/assets/webadmin/index.html").readBytes()
        val publicHtml = projectFile("public/index.html").readBytes()
        assertEquals("index.html drifted between app/src/main/assets/webadmin and public/", androidHtml.size, publicHtml.size)
        assertTrue("index.html contents differ between Android assets and public/", androidHtml.contentEquals(publicHtml))

        val androidSw = projectFile("app/src/main/assets/webadmin/sw.js").readBytes()
        val publicSw = projectFile("public/sw.js").readBytes()
        assertTrue("sw.js contents differ between Android assets and public/", androidSw.contentEquals(publicSw))
    }

    @Test
    fun every_admin_api_path_called_by_portal_has_server_handler() {
        val html = projectFile("app/src/main/assets/webadmin/index.html").readText()
        val handlerSources = listOf(
            projectFile("app/src/main/java/com/example/util/LocalWebAdminEnterpriseHandler.kt").readText(),
            projectFile("app/src/main/java/com/example/util/LocalWebAdminEnterpriseOpsHandler.kt").readText(),
            projectFile("app/src/main/java/com/example/util/LocalWebAdminServer.kt").readText()
        ).joinToString("\n")

        val pathRegex = Regex("""["'`](/api/admin/[a-zA-Z0-9/_-]+)["'`]""")
        val calledPaths = pathRegex.findAll(html).map { it.groupValues[1] }.toSortedSet()
        assertTrue("Expected portal to call /api/admin/* endpoints", calledPaths.size >= 20)

        val missing = calledPaths.filterNot { path -> handlerSources.contains("\"$path\"") }
        assertTrue(
            "Web Admin Portal calls /api/admin/* routes with no Kotlin server handler: $missing",
            missing.isEmpty()
        )
    }

    @Test
    fun required_enterprise_subtabs_and_critical_controls_exist_in_portal() {
        val html = projectFile("app/src/main/assets/webadmin/index.html").readText()

        val requiredTokens = listOf(
            // Enterprise Control Center sub-tabs (all 6)
            """["health", "Health & Recovery Vault"]""",
            """["bi", "Business BI & Variance"]""",
            """["automation", `Automation & QA""",
            """["ai", "AI Gateway & Flags"]""",
            """["security", "Security & SaaS Governance"]""",
            """["alerts", `Notification Center""",
            // Enterprise Operations Suite sub-tabs (all 6)
            """["storm", "Storm Command"]""",
            """["compliance", `Commercial 64E-9""",
            """["academy", "Training Academy"]""",
            """["comms", `Unified Comms""",
            """["integrations", "Integrations"]""",
            """["documents", `Documents & SDS""",
            // Wave 9 parity controls
            "btn-ent-force-sync",
            "btn-ent-export-backup",
            "btn-ent-restore-backup",
            "btn-ent-run-all-checks",
            "data-ent-exec-retry",
            "data-ent-qa-advisory",
            "data-ent-ai-task",
            "btn-notif-mark-all",
            "btn-notif-reset-read",
            "data-notif-cat",
            "data-integ-cfg-save",
            // Full 11-field Commercial 64E-9 policy editor
            "name=\"spaFreeChlorineMax\"",
            "name=\"maxCombinedChlorinePpm\"",
            "name=\"requiredDailyChecksPerDay\"",
            "name=\"requireSafetyEquipmentAudit\"",
            "name=\"requireVgbDrainVerification\""
        )
        val missing = requiredTokens.filterNot { html.contains(it) }
        assertTrue(
            "Missing required Enterprise portal parity controls/sub-tabs: $missing",
            missing.isEmpty()
        )
    }

    @Test
    fun enterprise_overview_autoload_fires_on_phone_probe_and_admin_pin_unlock() {
        val html = projectFile("app/src/main/assets/webadmin/index.html").readText()
        val occurrences = Regex("""window\.__refreshEnterpriseOverview\(""").findAll(html).count()
        assertTrue(
            "Expected window.__refreshEnterpriseOverview(...) to be called on phone probe AND Admin PIN unlock (found $occurrences calls)",
            occurrences >= 2
        )
        val clearCalls = Regex("""window\.__clearEnterpriseState\(""").findAll(html).count()
        assertTrue(
            "Expected window.__clearEnterpriseState() to be called on portal lock AND tenant switch (found $clearCalls calls)",
            clearCalls >= 2
        )
    }

    @Test
    fun hosted_portal_enforces_fail_closed_rbac_and_authoritative_academy_contract() {
        val html = projectFile("app/src/main/assets/webadmin/index.html").readText()

        // 1. Hosted mode must NEVER grant admin privileges via client email allowlist or fallback
        val resolveFnRegex = Regex("""function resolveGoogleUserRole\([\s\S]*?\n\}""")
        val resolveFn = resolveFnRegex.find(html)?.value ?: error("resolveGoogleUserRole not found in portal HTML")
        assertTrue(
            "resolveGoogleUserRole must not hardcode isAdmin: true in client JS",
            !resolveFn.contains("isAdmin: true") && !resolveFn.contains("robert.offenbacker")
        )

        // 2. Fail-closed cloud membership verification & monotonic reconciliation sequence must be present
        val requiredHardeningMarkers = listOf(
            "function getLocalApiToken()",
            "authMode: \"LAN_PROVISIONED\"",
            "let cloudRoleReconcileSeq = 0;",
            "state.session.membershipVerified = false;",
            "state.session.membershipVerified = true;",
            "state.session.authMode = \"FIREBASE_CLOUD\";",
            "\"LAN_PROVISIONED\"",
            "function isAuthoritativelyCertifiedProgress(",
            "CONFIRMED_FIREBASE",
            "PRACTICE_COMPLETED",
            "CLOUD_VERIFICATION_FAILED",
            "Confirmed by Firebase",
            "Pending cloud verification",
            "Practice assessment completed",
            "Cloud verification failed",
            "operationId"
        )
        val missing = requiredHardeningMarkers.filterNot { html.contains(it) }
        assertTrue("Missing v179 hosted RBAC / Academy hardening markers in portal HTML: $missing", missing.isEmpty())
    }
}
