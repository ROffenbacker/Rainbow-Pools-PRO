package com.example.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AutomationExecutionEntity
import com.example.data.model.AutomationRuleEntity
import com.example.data.model.IntegrationCategory
import com.example.data.model.IntegrationConnector
import com.example.data.model.IntegrationStatus
import com.example.data.model.StripeConfig
import com.example.data.model.TenantMembership
import com.example.data.model.TenantProfile
import com.example.data.model.TenantRole
import com.example.data.repository.SyncInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EnterpriseControlCenterAndCloudIndependenceTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("rainbow_platform_feature_flags", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun `FeatureFlagRegistry supports Phase 4 flags, release channels, tenant isolation, and reset`() {
        val snapA = FeatureFlagRegistry.loadForTenant(context, "tenant_alpha")
        assertEquals(ReleaseChannel.PRODUCTION, snapA.releaseChannel)
        assertTrue(snapA.isEnabled(PlatformFeatureFlag.PHASE4_ENTERPRISE_CONTROL_CENTER))
        assertTrue(snapA.isEnabled(PlatformFeatureFlag.PHASE4_CLOUD_INDEPENDENT_PORTAL))
        assertTrue(snapA.isEnabled(PlatformFeatureFlag.PHASE4_CLOUD_AUTOMATION_EXECUTOR))
        assertTrue(snapA.isEnabled(PlatformFeatureFlag.PHASE4_INTELLIGENT_ESTIMATOR))

        val updatedA = FeatureFlagRegistry.setReleaseChannel(context, "tenant_alpha", ReleaseChannel.BETA, "OpsAdmin")
        assertEquals(ReleaseChannel.BETA, updatedA.releaseChannel)
        assertEquals("OpsAdmin", updatedA.lastUpdatedBy)

        val toggledA = FeatureFlagRegistry.setFlag(
            context,
            "tenant_alpha",
            PlatformFeatureFlag.PHASE4_CLOUD_AUTOMATION_EXECUTOR,
            false,
            "OpsAdmin"
        )
        assertFalse(toggledA.isEnabled(PlatformFeatureFlag.PHASE4_CLOUD_AUTOMATION_EXECUTOR))
        val cloudPayload = toggledA.toCloudPayload()
        assertEquals("tenant_alpha", cloudPayload["tenantId"])
        assertEquals("BETA", cloudPayload["releaseChannel"])
        assertTrue((cloudPayload["flagsJson"] as String).contains("flag_phase4_cloud_automation"))

        // Tenant B remains completely isolated on PRODUCTION defaults
        val snapB = FeatureFlagRegistry.loadForTenant(context, "tenant_beta")
        assertEquals(ReleaseChannel.PRODUCTION, snapB.releaseChannel)
        assertTrue(snapB.isEnabled(PlatformFeatureFlag.PHASE4_CLOUD_AUTOMATION_EXECUTOR))

        // Reset restores defaults on Tenant A
        val resetA = FeatureFlagRegistry.resetDefaults(context, "tenant_alpha", "OpsAdmin")
        assertEquals(ReleaseChannel.PRODUCTION, resetA.releaseChannel)
        assertTrue(resetA.isEnabled(PlatformFeatureFlag.PHASE4_CLOUD_AUTOMATION_EXECUTOR))
    }

    @Test
    fun `EnterpriseControlCenterEngine assembles live real telemetry across all 9 pillars`() {
        val now = 1_765_380_000_000L
        val rules = listOf(
            AutomationRuleEntity(
                id = "rule_1",
                name = "Overdue Reminder",
                triggerType = "INVOICE_OVERDUE",
                actionType = "QUEUE_CUSTOMER_NOTIFICATION",
                isEnabled = true
            ),
            AutomationRuleEntity(
                id = "rule_2",
                name = "Disabled Rule",
                triggerType = "HIGH_FILTER_PSI",
                actionType = "CREATE_REPAIR_WORK_ORDER",
                isEnabled = false
            )
        )
        val executions = listOf(
            AutomationExecutionEntity(
                id = "ex_1",
                ruleId = "rule_1",
                ruleName = "Overdue Reminder",
                triggerType = "INVOICE_OVERDUE",
                actionType = "QUEUE_CUSTOMER_NOTIFICATION",
                targetEntityId = "inv_1",
                targetEntityName = "Smith",
                idempotencyKey = "k1",
                status = "AWAITING_APPROVAL",
                executionHost = "CLOUD_SCHEDULER"
            ),
            AutomationExecutionEntity(
                id = "ex_2",
                ruleId = "rule_1",
                ruleName = "Overdue Reminder",
                triggerType = "INVOICE_OVERDUE",
                actionType = "FLAG_ATTENTION",
                targetEntityId = "inv_2",
                targetEntityName = "Jones",
                idempotencyKey = "k2",
                status = "SUCCEEDED",
                executionHost = "CLOUD_FUNCTION"
            ),
            AutomationExecutionEntity(
                id = "ex_3",
                ruleId = "rule_1",
                ruleName = "Overdue Reminder",
                triggerType = "INVOICE_OVERDUE",
                actionType = "FLAG_ATTENTION",
                targetEntityId = "inv_3",
                targetEntityName = "Lee",
                idempotencyKey = "k3",
                status = "FAILED",
                executionHost = "ANDROID_WORKMANAGER"
            )
        )
        val connectors = listOf(
            IntegrationConnector(
                id = "int_stripe",
                name = "Stripe",
                category = IntegrationCategory.PAYMENTS,
                description = "Payments",
                capabilities = listOf("Checkout"),
                status = IntegrationStatus.CONNECTED,
                enabled = true
            ),
            IntegrationConnector(
                id = "int_qbo",
                name = "QuickBooks",
                category = IntegrationCategory.ACCOUNTING,
                description = "Accounting",
                capabilities = listOf("Invoices"),
                status = IntegrationStatus.ATTENTION,
                enabled = false
            ),
            IntegrationConnector(
                id = "int_poolcorp",
                name = "PoolCorp",
                category = IntegrationCategory.SUPPLIERS,
                description = "Wholesale",
                capabilities = listOf("Pricing"),
                status = IntegrationStatus.AVAILABLE,
                enabled = false
            )
        )

        val snapshot = EnterpriseControlCenterEngine.buildSnapshot(
            context = context,
            customersCount = 42,
            activeCustomersCount = 39,
            reportsCount = 120,
            invoicesCount = 85,
            equipmentCount = 60,
            workOrdersCount = 14,
            activeTechniciansCount = 3,
            syncInfo = SyncInfo(
                isOnline = true,
                lastSyncTimestamp = now - 300_000L, // 5 min ago
                pendingCount = 2,
                pendingReportsCount = 1,
                pendingPhotosCount = 1,
                pendingEmailsCount = 0,
                cachedDispatchStopsCount = 18,
                message = "Synced"
            ),
            stripeConfig = StripeConfig(
                companyName = "Rainbow Pools",
                masterPin = "8942",
                biometricLockEnabled = true
            ),
            localWebServerState = LocalWebServerState(
                isRunning = false,
                sslEnabled = true,
                requireTokenOnLan = true,
                totalRequestsServed = 12L
            ),
            aiPolicy = AiGatewayPolicyConfig(
                dailyCallLimit = 150,
                monthlySpendLimitUsd = 25.0,
                redactCustomerPii = true
            ),
            aiUsage = AiGatewayUsageSummary(
                todayCalls = 14,
                monthCalls = 90,
                monthEstimatedSpendUsd = 1.45,
                recentLogs = emptyList()
            ),
            automationRules = rules,
            automationExecutions = executions,
            automationScheduleIntervalHours = 6,
            integrations = connectors,
            featureFlags = FeatureFlagRegistry.loadForTenant(context, "tenant_rainbow_pools"),
            activeTenantProfile = TenantProfile(
                id = "tenant_rainbow_pools",
                name = "Rainbow Pools Unlimited",
                subscriptionTier = "COMMERCIAL_ENTERPRISE",
                subscriptionStatus = "ACTIVE"
            ),
            activeTenantRole = TenantRole.COMPANY_OWNER,
            memberships = listOf(
                TenantMembership(
                    tenantId = "tenant_rainbow_pools",
                    userId = "uid_1234567890abcdef",
                    companyName = "Rainbow Pools Unlimited",
                    role = TenantRole.COMPANY_OWNER.name
                )
            ),
            pendingInviteCount = 1,
            foundingTenantPathEnabled = true,
            foundingDualWriteEnabled = true,
            firebaseSignedIn = true,
            signedInEmail = "owner@rainbowpools.example",
            signedInUid = "uid_1234567890abcdef",
            lastBackupMessage = "Verified",
            nowMillis = now
        )

        // Pillar 1: System Health real counts
        assertEquals(42 + 120 + 85 + 60 + 14 + 3, snapshot.systemHealth.totalRoomRecords)
        assertTrue(snapshot.systemHealth.heapMaxMb >= 1L)
        assertEquals(4, snapshot.systemHealth.probes.size)

        // Pillar 2: Security Posture (all 5 checks pass -> 100%)
        assertEquals(100, snapshot.securityPosture.securityScorePercent)
        assertTrue(snapshot.securityPosture.hasCustomMasterPin)
        assertTrue(snapshot.securityPosture.recommendations.isEmpty())

        // Pillar 4: Backup & DR fresh RPO
        assertEquals(HealthSeverity.HEALTHY, snapshot.backupDr.drReadinessSeverity)
        assertTrue(snapshot.backupDr.rpoStatusLabel.contains("RPO < 1 hour"))

        // Pillar 6: Automation lifecycle & cloud vs device host split
        assertEquals(2, snapshot.automationHealth.totalRules)
        assertEquals(1, snapshot.automationHealth.enabledRules)
        assertEquals(1, snapshot.automationHealth.awaitingApprovalCount)
        assertEquals(1, snapshot.automationHealth.succeededCount)
        assertEquals(1, snapshot.automationHealth.failedCount)
        assertEquals(2, snapshot.automationHealth.cloudHostedExecutions)
        assertEquals(1, snapshot.automationHealth.deviceHostedExecutions)

        // Pillar 7: Integration counts
        assertEquals(3, snapshot.integrationHealth.totalConnectors)
        assertEquals(1, snapshot.integrationHealth.connectedCount)
        assertEquals(1, snapshot.integrationHealth.attentionCount)
        assertEquals(1, snapshot.integrationHealth.availableCount)

        // Pillar 9: Tenant governance
        assertEquals("tenant_rainbow_pools", snapshot.tenantGovernance.tenantId)
        assertEquals(39, snapshot.tenantGovernance.activeCustomers)
        assertEquals(3, snapshot.tenantGovernance.activeTechnicians)
    }

    @Test
    fun `Security posture flags default PIN and signed-out state accurately`() {
        val snapshot = EnterpriseControlCenterEngine.buildSnapshot(
            context = context,
            customersCount = 5,
            activeCustomersCount = 5,
            reportsCount = 0,
            invoicesCount = 0,
            equipmentCount = 0,
            workOrdersCount = 0,
            activeTechniciansCount = 1,
            syncInfo = SyncInfo(isOnline = false, lastSyncTimestamp = 0L),
            stripeConfig = StripeConfig(masterPin = "1234", biometricLockEnabled = false),
            localWebServerState = LocalWebServerState(isRunning = true, sslEnabled = false, requireTokenOnLan = true),
            aiPolicy = AiGatewayPolicyConfig(redactCustomerPii = false),
            aiUsage = AiGatewayUsageSummary(),
            automationRules = emptyList(),
            automationExecutions = emptyList(),
            automationScheduleIntervalHours = 12,
            integrations = emptyList(),
            featureFlags = FeatureFlagRegistry.loadForTenant(context, "tenant_default"),
            activeTenantProfile = TenantProfile(id = "tenant_default", name = "Test Pools"),
            activeTenantRole = TenantRole.COMPANY_OWNER,
            memberships = emptyList(),
            pendingInviteCount = 0,
            foundingTenantPathEnabled = false,
            foundingDualWriteEnabled = false,
            firebaseSignedIn = false,
            signedInEmail = "",
            signedInUid = "",
            lastBackupMessage = ""
        )

        assertFalse(snapshot.securityPosture.hasCustomMasterPin)
        assertEquals(20, snapshot.securityPosture.securityScorePercent) // only lanTokenProtected = true
        assertTrue(snapshot.securityPosture.recommendations.size >= 4)
        assertEquals(HealthSeverity.CRITICAL, snapshot.backupDr.drReadinessSeverity)
    }

    @Test
    fun `Cloud Independence audit matrix covers all core capabilities offline and includes cost tiers`() {
        val matrix = EnterpriseControlCenterEngine.LOCAL_SERVER_DEPENDENCY_MATRIX
        assertTrue(matrix.size >= 7)
        val cloudIndependentCount = matrix.count { it.worksWhenAndroidOffline }
        assertTrue("Expected at least 6 offline-Android cloud capabilities", cloudIndependentCount >= 6)
        assertTrue(matrix.any { it.disposition == CloudMigrationDisposition.OPTIONAL_LAN_ACCELERATOR })
        assertTrue(matrix.any { it.cloudReplacement.contains("customer-portal.html") })
        assertTrue(matrix.any { it.cloudReplacement.contains("scheduledTenantAutomationScan") })

        val costs = EnterpriseControlCenterEngine.CLOUD_COST_TIERS
        assertEquals(3, costs.size)
        assertTrue(costs.all { it.estimatedMonthlyUsdRange.contains("$") && it.breakdown.isNotBlank() })
    }
}
