package com.example

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.TweenSpec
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
        com.example.util.DailyDispatchCacheManager.enqueueOfflineEmail(
            context = context,
            reportId = "rep_diag_fail_1",
            customerEmail = "private.customer@example.com",
            customerName = "Private Customer"
        )
        com.example.util.DailyDispatchCacheManager.markOfflineEmailFailed(
            context = context,
            reportId = "rep_diag_fail_1",
            reason = "Report missing"
        )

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
        assertEquals(1, parsed.getJSONObject("syncAndConnectivity").getInt("failedOfflineEmailsCount"))
        assertEquals(0, parsed.getJSONObject("syncAndConnectivity").getInt("dispatchConflictsCount"))
        assertEquals("COUNT_TELEMETRY_ONLY", parsed.getJSONObject("syncAndConnectivity").getString("cloudScheduleKind"))
        assertTrue(parsed.getJSONObject("securityPosture").getBoolean("firebaseSignedIn"))
        assertTrue(parsed.getJSONObject("securityPosture").getBoolean("lanSslEnabled"))

        // Strict redaction guarantees
        assertFalse("Email must never appear in exported diagnostics", jsonText.contains(secretEmail))
        assertFalse("Customer email must never appear in exported diagnostics", jsonText.contains("private.customer@example.com"))
        assertFalse("Customer name must never appear in exported diagnostics", jsonText.contains("Private Customer"))
        assertFalse("Firebase UID must never appear in exported diagnostics", jsonText.contains(secretUid))
        assertFalse("UID prefix must never appear in exported diagnostics", jsonText.contains(secretUid.take(10)))
        assertFalse("LAN bearer token must never appear in exported diagnostics", jsonText.contains(secretToken))
        assertFalse("Cert fingerprint must never appear in exported diagnostics", jsonText.contains(secretFingerprint))
        assertFalse("Master PIN must never appear in exported diagnostics", jsonText.contains(secretPin))
        com.example.util.DailyDispatchCacheManager.clearFailedOfflineEmail(context, "rep_diag_fail_1")
    }

    @Test
    fun `NotificationCenterEngine consolidates operational alerts with priority sorting read tracking and category mutes`() {
        val now = 1_767_000_000_000L
        val tenantId = "tenant_notif_test"
        com.example.util.NotificationCenterEngine.clearAllReadMarks(context, tenantId)
        com.example.util.NotificationCategory.entries.forEach {
            com.example.util.NotificationCenterEngine.setCategoryEnabled(context, tenantId, it, true)
        }

        val invoices = listOf(
            com.example.data.model.Invoice(
                id = "inv_overdue_20d",
                invoiceNumber = "INV-901",
                customerId = "cust_1",
                customerName = "Lagoon Estates",
                customerEmail = "lagoon@example.com",
                amount = 240.0,
                issueDate = now - (30L * 86_400_000L),
                dueDate = now - (20L * 86_400_000L),
                status = "OVERDUE"
            ),
            com.example.data.model.Invoice(
                id = "inv_paid_ok",
                invoiceNumber = "INV-902",
                customerId = "cust_2",
                customerName = "Paid Client",
                customerEmail = "paid@example.com",
                amount = 180.0,
                issueDate = now - (10L * 86_400_000L),
                dueDate = now - (2L * 86_400_000L),
                status = "PAID"
            )
        )
        val workOrders = listOf(
            com.example.data.model.WorkOrder(
                id = "wo_urg_1",
                customerId = "cust_1",
                customerName = "Lagoon Estates",
                category = "Pump / Motor Repair",
                priority = "Urgent",
                assignedTechnician = "Rob",
                status = "OPEN",
                createdAt = now - 3_600_000L
            ),
            com.example.data.model.WorkOrder(
                id = "wo_done_1",
                customerId = "cust_3",
                customerName = "Palm Villa",
                category = "Filter Clean",
                priority = "Normal",
                status = "COMPLETED",
                estimate = 150.0,
                lastModified = now - 1_800_000L
            )
        )
        val chemicals = listOf(
            com.example.data.model.ChemicalEntity(
                id = "chem_low_1",
                name = "Liquid Chlorine",
                category = "Sanitizer",
                quantity = 2.0,
                unit = "gal",
                reorderThreshold = 5.0,
                location = "Truck #1",
                lastRestocked = now - 7_200_000L
            )
        )
        val qaReviews = listOf(
            com.example.data.model.ServiceQaReviewEntity(
                id = "qa_pending_1",
                tenantId = tenantId,
                reportId = "rep_1",
                customerId = "cust_4",
                customerName = "Bayfront Pool",
                technicianName = "Mike",
                serviceTimestamp = now - 900_000L,
                severity = com.example.data.model.QaSeverity.WARNING,
                checklistCompletionPercent = 70,
                photoVerified = false,
                reviewStatus = com.example.data.model.QaReviewStatus.PENDING_REVIEW
            )
        )
        val automations = listOf(
            com.example.data.model.AutomationExecutionEntity(
                id = "auto_wait_1",
                tenantId = tenantId,
                ruleId = "rule_1",
                ruleName = "Low Chem Reorder",
                triggerType = "INVENTORY",
                actionType = "CREATE_PO",
                targetEntityName = "Liquid Chlorine",
                idempotencyKey = "idem_1",
                status = com.example.data.model.AutomationExecutionStatus.AWAITING_APPROVAL,
                createdAtMillis = now - 600_000L
            )
        )
        val routeNotes = listOf(
            com.example.data.model.RouteStatusNote(
                id = "note_open_1",
                dayOfWeek = "Monday",
                technicianName = "Rob",
                statusTag = com.example.util.NotificationHelper.ROUTE_DISPATCH_TAG,
                message = "Gate code updated to 4412",
                createdAtMillis = now - 300_000L,
                isResolved = false
            ),
            com.example.data.model.RouteStatusNote(
                id = "note_resolved_ignored",
                dayOfWeek = "Monday",
                message = "Already resolved",
                isResolved = true
            )
        )
        val syncInfo = com.example.data.repository.SyncInfo(isOnline = false, pendingCount = 2)

        val initial = com.example.util.NotificationCenterEngine.buildConsolidatedFeed(
            context = context,
            tenantId = tenantId,
            invoices = invoices,
            workOrders = workOrders,
            chemicals = chemicals,
            qaReviews = qaReviews,
            automationExecutions = automations,
            routeNotes = routeNotes,
            syncInfo = syncInfo,
            nowMillis = now
        )

        // 1 overdue invoice + 2 work orders + 1 low chem + 1 QA + 1 automation + 1 sync + 1 open note = 8
        assertEquals(8, initial.totalActiveCount)
        assertEquals(8, initial.unreadCount)
        assertEquals(2, initial.urgentUnreadCount)
        // Urgent items sort before High/Normal unread items
        assertEquals(com.example.util.NotificationPriority.URGENT, initial.items.first().priority)

        // Mark urgent repair read -> moves after unread items, unread counts decrement
        val urgentWoNotifId = initial.items.first { it.id.contains("wo_urg_1") }.id
        com.example.util.NotificationCenterEngine.markRead(context, tenantId, urgentWoNotifId, read = true)
        val afterOneRead = com.example.util.NotificationCenterEngine.buildConsolidatedFeed(
            context = context,
            tenantId = tenantId,
            invoices = invoices,
            workOrders = workOrders,
            chemicals = chemicals,
            qaReviews = qaReviews,
            automationExecutions = automations,
            routeNotes = routeNotes,
            syncInfo = syncInfo,
            nowMillis = now
        )
        assertEquals(8, afterOneRead.totalActiveCount)
        assertEquals(7, afterOneRead.unreadCount)
        assertEquals(1, afterOneRead.urgentUnreadCount)
        assertTrue(afterOneRead.items.last().isRead)
        assertEquals(urgentWoNotifId, afterOneRead.items.last().id)

        // Disable LOW_CHEMICAL category -> removes low chemical alert while preserving others
        com.example.util.NotificationCenterEngine.setCategoryEnabled(
            context,
            tenantId,
            com.example.util.NotificationCategory.LOW_CHEMICAL,
            enabled = false
        )
        val afterCategoryMute = com.example.util.NotificationCenterEngine.buildConsolidatedFeed(
            context = context,
            tenantId = tenantId,
            invoices = invoices,
            workOrders = workOrders,
            chemicals = chemicals,
            qaReviews = qaReviews,
            automationExecutions = automations,
            routeNotes = routeNotes,
            syncInfo = syncInfo,
            nowMillis = now
        )
        assertEquals(7, afterCategoryMute.totalActiveCount)
        assertFalse(afterCategoryMute.items.any { it.category == com.example.util.NotificationCategory.LOW_CHEMICAL })

        // Mark all read & verify unread drops to 0, then reset
        com.example.util.NotificationCenterEngine.markAllRead(
            context,
            tenantId,
            afterCategoryMute.items.map { it.id }
        )
        val allRead = com.example.util.NotificationCenterEngine.buildConsolidatedFeed(
            context = context,
            tenantId = tenantId,
            invoices = invoices,
            workOrders = workOrders,
            chemicals = chemicals,
            qaReviews = qaReviews,
            automationExecutions = automations,
            routeNotes = routeNotes,
            syncInfo = syncInfo,
            nowMillis = now
        )
        assertEquals(0, allRead.unreadCount)

        com.example.util.NotificationCenterEngine.clearAllReadMarks(context, tenantId)
        val afterReset = com.example.util.NotificationCenterEngine.buildConsolidatedFeed(
            context = context,
            tenantId = tenantId,
            invoices = invoices,
            workOrders = workOrders,
            chemicals = chemicals,
            qaReviews = qaReviews,
            automationExecutions = automations,
            routeNotes = routeNotes,
            syncInfo = syncInfo,
            nowMillis = now
        )
        assertEquals(7, afterReset.unreadCount)
    }

    @Test
    fun `ServiceDraftManager isolates drafts per tenant restores fields and expires stale drafts after 24h`() {
        val now = 1_767_050_000_000L
        val draftA = com.example.util.ServiceReportDraft(
            customerId = "cust_alpha",
            tenantId = "tenant_alpha",
            freeChlorine = 4.5,
            phLevel = 7.6,
            alkalinity = 90,
            liquidChlorineOz = 64.0,
            trichlorTabs = 2,
            gateLocked = false,
            filterBackwashed = true,
            techNotes = "Replaced skimmer basket and balanced acid",
            servicePhotoUri = "file:///data/user/0/test/photo_alpha.jpg",
            serviceDurationMinutes = 35,
            savedAtMillis = now
        )
        val savedTs = com.example.util.ServiceDraftManager.saveDraft(context, draftA)
        assertEquals(now, savedTs)

        val restored = com.example.util.ServiceDraftManager.loadDraft(
            context = context,
            tenantId = "tenant_alpha",
            customerId = "cust_alpha",
            nowMillis = now + 60_000L
        )
        assertTrue(restored != null)
        assertEquals(4.5, restored!!.freeChlorine, 0.001)
        assertEquals(7.6, restored.phLevel, 0.001)
        assertEquals(64.0, restored.liquidChlorineOz, 0.001)
        assertEquals(2, restored.trichlorTabs)
        assertFalse(restored.gateLocked)
        assertTrue(restored.filterBackwashed)
        assertEquals("Replaced skimmer basket and balanced acid", restored.techNotes)
        assertEquals("file:///data/user/0/test/photo_alpha.jpg", restored.servicePhotoUri)
        assertEquals(setOf("cust_alpha"), com.example.util.ServiceDraftManager.listDraftCustomerIds(context, "tenant_alpha", now + 60_000L))

        // Different tenant must never see tenant_alpha's draft
        assertEquals(
            null,
            com.example.util.ServiceDraftManager.loadDraft(
                context = context,
                tenantId = "tenant_beta",
                customerId = "cust_alpha",
                nowMillis = now + 60_000L
            )
        )

        // Past 24h TTL -> expires automatically and returns null
        assertEquals(
            null,
            com.example.util.ServiceDraftManager.loadDraft(
                context = context,
                tenantId = "tenant_alpha",
                customerId = "cust_alpha",
                nowMillis = now + com.example.util.ServiceDraftManager.DRAFT_MAX_AGE_MILLIS + 1L
            )
        )
        assertTrue(
            com.example.util.ServiceDraftManager.listDraftCustomerIds(
                context,
                "tenant_alpha",
                now + com.example.util.ServiceDraftManager.DRAFT_MAX_AGE_MILLIS + 1L
            ).isEmpty()
        )
    }

    @Test
    fun `elevateTweenSpec and resolveSystemReducedMotion honor system animator duration scale`() {
        val snapSpec = com.example.ui.components.elevateTweenSpec<Float>(reducedMotion = true, durationMillis = 200)
        val tweenSpec = com.example.ui.components.elevateTweenSpec<Float>(reducedMotion = false, durationMillis = 200)
        assertTrue(snapSpec is SnapSpec)
        assertTrue(tweenSpec is TweenSpec)

        assertEquals("Measured", com.example.ui.components.ElevateDataProvenance.MEASURED.label)
        assertEquals("Calculated", com.example.ui.components.ElevateDataProvenance.CALCULATED.label)
        assertEquals("AI Suggested", com.example.ui.components.ElevateDataProvenance.AI_SUGGESTED.label)

        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        assertTrue(com.example.ui.theme.resolveSystemReducedMotion(context))
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        assertFalse(com.example.ui.theme.resolveSystemReducedMotion(context))
    }
}
