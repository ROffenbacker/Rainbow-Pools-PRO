package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PoolDatabase
import com.example.data.model.CompanyBranding
import com.example.data.model.SubscriptionStatus
import com.example.data.model.SubscriptionTier
import com.example.data.model.TenantConstants
import com.example.data.model.TenantLimits
import com.example.data.model.TenantProfile
import com.example.data.repository.PoolRepository
import com.example.util.CredentialHasher
import com.example.util.EntitlementAction
import com.example.util.EntitlementDecision
import com.example.util.LocalWebAdminServer
import com.example.util.QuotaUsageSnapshot
import com.example.util.SubscriptionEntitlementEvaluator
import com.example.util.TenantContextManager
import com.example.util.TenantFirestoreRouter
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase4And5SaasPlatformTest {

    private lateinit var context: Context
    private lateinit var db: PoolDatabase
    private lateinit var repo: PoolRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("tenant_context_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("tenant_routing_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, PoolDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = PoolRepository(context, db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `TenantFirestoreRouter keeps Rainbow Pools on legacy path until cutover while routing new tenants to tenant hierarchy`() {
        val uid = "owner_uid_1"
        val foundingPathLegacy = TenantFirestoreRouter.operationalDocPath(
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            uid = uid,
            collection = "customers",
            docId = "cust_001",
            useTenantPathForFounding = false
        )
        assertEquals("users/owner_uid_1/customers/cust_001", foundingPathLegacy)

        val foundingPathCutover = TenantFirestoreRouter.operationalDocPath(
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            uid = uid,
            collection = "customers",
            docId = "cust_001",
            useTenantPathForFounding = true
        )
        assertEquals("tenants/tenant_rainbow_pools/customers/cust_001", foundingPathCutover)

        val newCompanyPath = TenantFirestoreRouter.operationalDocPath(
            tenantId = "tenant_suncoast_99a1",
            uid = uid,
            collection = "customers",
            docId = "cust_sc_1",
            useTenantPathForFounding = false
        )
        assertEquals("tenants/tenant_suncoast_99a1/customers/cust_sc_1", newCompanyPath)
    }

    @Test
    fun `SubscriptionEntitlementEvaluator grandfathers founding Rainbow Pools tenant unconditionally`() {
        val founding = TenantProfile.foundingDefault().copy(
            subscriptionStatus = SubscriptionStatus.SUSPENDED.name,
            limits = TenantLimits.forTier(SubscriptionTier.SOLO)
        )
        val highUsage = QuotaUsageSnapshot(activeCustomerCount = 5000, activeTechnicianCount = 250)

        assertEquals(
            EntitlementDecision.Allowed,
            SubscriptionEntitlementEvaluator.evaluate(founding, EntitlementAction.ADD_CUSTOMER, highUsage)
        )
        assertEquals(
            EntitlementDecision.Allowed,
            SubscriptionEntitlementEvaluator.evaluate(founding, EntitlementAction.MANAGE_COMMERCIAL_POOLS, highUsage)
        )
        assertEquals(
            EntitlementDecision.Allowed,
            SubscriptionEntitlementEvaluator.evaluate(founding, EntitlementAction.USE_GEMINI_AI, highUsage)
        )
    }

    @Test
    fun `SubscriptionEntitlementEvaluator enforces SOLO quotas, PAST_DUE grace period, and SUSPENDED read-only export mode`() {
        val soloProfile = TenantProfile.trialDefaultFor(
            tenantId = "tenant_solo_pools",
            companyName = "Solo Pools"
        )

        // Within SOLO cap -> allowed
        assertTrue(
            SubscriptionEntitlementEvaluator.evaluate(
                soloProfile,
                EntitlementAction.ADD_CUSTOMER,
                QuotaUsageSnapshot(activeCustomerCount = 79, activeTechnicianCount = 1)
            ) is EntitlementDecision.Allowed
        )

        // At SOLO customer cap (80) -> denied with GROWTH upgrade recommendation
        val custDenied = SubscriptionEntitlementEvaluator.evaluate(
            soloProfile,
            EntitlementAction.ADD_CUSTOMER,
            QuotaUsageSnapshot(activeCustomerCount = 80, activeTechnicianCount = 1)
        ) as EntitlementDecision.Denied
        assertEquals(SubscriptionTier.GROWTH, custDenied.recommendedTier)

        // SOLO commercial pools -> denied with COMMERCIAL_ENTERPRISE recommendation
        val commDenied = SubscriptionEntitlementEvaluator.evaluate(
            soloProfile,
            EntitlementAction.MANAGE_COMMERCIAL_POOLS
        ) as EntitlementDecision.Denied
        assertEquals(SubscriptionTier.COMMERCIAL_ENTERPRISE, commDenied.recommendedTier)

        // PAST_DUE -> allows field service report submission with non-blocking grace banner
        val pastDueProfile = soloProfile.copy(subscriptionStatus = SubscriptionStatus.PAST_DUE.name)
        val graceDecision = SubscriptionEntitlementEvaluator.evaluate(
            pastDueProfile,
            EntitlementAction.SUBMIT_FIELD_SERVICE_REPORT
        )
        assertTrue(graceDecision is EntitlementDecision.AllowedWithBanner)

        // SUSPENDED -> blocks mutating actions but ALWAYS preserves data export portability
        val suspendedProfile = soloProfile.copy(subscriptionStatus = SubscriptionStatus.SUSPENDED.name)
        assertTrue(
            SubscriptionEntitlementEvaluator.evaluate(
                suspendedProfile,
                EntitlementAction.SUBMIT_FIELD_SERVICE_REPORT
            ) is EntitlementDecision.Denied
        )
        assertEquals(
            EntitlementDecision.Allowed,
            SubscriptionEntitlementEvaluator.evaluate(
                suspendedProfile,
                EntitlementAction.EXPORT_TENANT_DATA
            )
        )
    }

    @Test
    fun `TenantContextManager persists activeTenantProfile independently per company workspace`() {
        val manager = TenantContextManager(context)
        assertEquals(TenantConstants.FOUNDING_TENANT_ID, manager.activeTenantProfile.value.id)
        assertTrue(manager.activeTenantProfile.value.isFoundingTenant)

        val growthProfile = TenantProfile(
            id = "tenant_clearwater",
            name = "Clearwater Aquatics",
            subscriptionTier = SubscriptionTier.GROWTH.name,
            subscriptionStatus = SubscriptionStatus.ACTIVE.name,
            isFoundingTenant = false,
            branding = CompanyBranding(companyName = "Clearwater Aquatics", isCustomThemeEnabled = true),
            limits = TenantLimits.forTier(SubscriptionTier.GROWTH)
        )
        manager.switchTenant(
            tenantId = "tenant_clearwater",
            branding = growthProfile.branding,
            profile = growthProfile
        )

        val reloaded = TenantContextManager(context)
        assertEquals("tenant_clearwater", reloaded.activeTenantProfile.value.id)
        assertEquals(SubscriptionTier.GROWTH, reloaded.activeTenantProfile.value.resolvedTier())
        assertFalse(reloaded.activeTenantProfile.value.isFoundingTenant)
        assertEquals(350, reloaded.activeTenantProfile.value.limits.maxCustomers)
    }

    @Test
    fun `LocalWebAdminServer field tech tokens are strictly scoped to active tenant and invalidated on tenant switch`() {
        val server = LocalWebAdminServer(context, db, repo)
        val token = server.createFieldTechSessionForTest(
            technicianId = "tech_field_1",
            technicianName = "Alex Tech",
            tenantId = TenantConstants.FOUNDING_TENANT_ID
        )
        assertTrue(server.isFieldTechSessionValidForTest(token))

        // Register & switch to a second company workspace -> founding tenant field token must no longer validate
        repo.registerCompanyTenant(companyName = "Suncoast Commercial Pools")
        assertFalse(server.isFieldTechSessionValidForTest(token))

        // Switch back -> original tenant token is scoped cleanly
        repo.switchActiveTenant(TenantConstants.FOUNDING_TENANT_ID)
        assertTrue(server.isFieldTechSessionValidForTest(token))
    }

    @Test
    fun `CredentialHasher verifies legacy plaintext PIN and upgrades cleanly to salted PBKDF2`() {
        assertFalse(CredentialHasher.isHashed("4821"))
        assertTrue(CredentialHasher.verifyPin("4821", "4821"))
        val upgraded = CredentialHasher.hashPin("4821")
        assertTrue(CredentialHasher.isHashed(upgraded))
        assertTrue(CredentialHasher.verifyPin("4821", upgraded))
        assertFalse(CredentialHasher.verifyPin("9999", upgraded))
    }

    @Test
    fun `EnterpriseControlCenterEngine buildSafeDiagnosticReportJson redacts secrets emails UIDs and tokens`() {
        val secretEmail = "owner-private@rainbowpoolstest.com"
        val secretUid = "uid_super_secret_987654321"
        val secretToken = "lan_bearer_token_ABCDEF123456"
        val secretPin = "9876"
        val secretFingerprint = "AA:BB:CC:DD:EE:FF:11:22"

        val snapshot = com.example.util.EnterpriseControlCenterEngine.buildSnapshot(
            context = context,
            customersCount = 13,
            activeCustomersCount = 13,
            reportsCount = 22,
            invoicesCount = 2,
            equipmentCount = 9,
            workOrdersCount = 3,
            activeTechniciansCount = 2,
            syncInfo = com.example.data.repository.SyncInfo(
                isOnline = true,
                pendingCount = 0,
                lastSyncTimestamp = 1_766_900_000_000L
            ),
            stripeConfig = com.example.data.model.StripeConfig(masterPin = secretPin),
            localWebServerState = com.example.util.LocalWebServerState(
                isRunning = true,
                securityToken = secretToken,
                certFingerprintSha256 = secretFingerprint,
                sslEnabled = true
            ),
            aiPolicy = com.example.util.AiGatewayPolicyConfig(),
            aiUsage = com.example.util.AiGatewayUsageSummary(),
            automationRules = emptyList(),
            automationExecutions = emptyList(),
            automationScheduleIntervalHours = 12,
            integrations = emptyList(),
            featureFlags = com.example.util.FeatureFlagSnapshot(
                tenantId = TenantProfile.foundingDefault().id,
                flags = emptyMap()
            ),
            activeTenantProfile = TenantProfile.foundingDefault(),
            activeTenantRole = com.example.data.model.TenantRole.COMPANY_OWNER,
            memberships = emptyList(),
            pendingInviteCount = 0,
            foundingTenantPathEnabled = false,
            foundingDualWriteEnabled = false,
            firebaseSignedIn = true,
            signedInEmail = secretEmail,
            signedInUid = secretUid,
            lastBackupMessage = "OK"
        )

        val jsonText = com.example.util.EnterpriseControlCenterEngine.buildSafeDiagnosticReportJson(snapshot)
        val parsed = org.json.JSONObject(jsonText)
        assertEquals("project_elevate_safe_diagnostics_v1", parsed.getString("schema"))
        assertEquals(13, parsed.getJSONObject("systemHealth").getInt("customersCount"))
        assertEquals(2, parsed.getJSONObject("systemHealth").getInt("invoicesCount"))
        assertTrue(parsed.getJSONObject("securityPosture").getBoolean("firebaseSignedIn"))
        assertTrue(parsed.getJSONObject("securityPosture").getBoolean("lanSslEnabled"))

        // Strict redaction guarantees
        assertFalse("Email must never appear in exported diagnostics", jsonText.contains(secretEmail))
        assertFalse("Firebase UID must never appear in exported diagnostics", jsonText.contains(secretUid))
        assertFalse("UID prefix must never appear in exported diagnostics", jsonText.contains(secretUid.take(10)))
        assertFalse("LAN bearer token must never appear in exported diagnostics", jsonText.contains(secretToken))
        assertFalse("Cert fingerprint must never appear in exported diagnostics", jsonText.contains(secretFingerprint))
        assertFalse("Master PIN must never appear in exported diagnostics", jsonText.contains(secretPin))
    }
}
