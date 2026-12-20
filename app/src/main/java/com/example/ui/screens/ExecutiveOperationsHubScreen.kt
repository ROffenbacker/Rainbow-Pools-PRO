package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.QaReviewStatus
import com.example.data.model.WorkOrder
import com.example.ui.MainViewModel
import com.example.ui.NavigationDestination
import com.example.ui.components.AiGatewayAndFlagsTabContent
import com.example.ui.components.ElevateEnterpriseCard
import com.example.ui.components.ElevateKpiTile
import com.example.ui.components.ElevateSectionHeader
import com.example.ui.components.ElevateStatusTone
import com.example.ui.components.ElevateTokens
import com.example.ui.components.EnterpriseControlCenterTab
import com.example.ui.components.EstimatingPortfolioScorecardCard
import com.example.ui.components.ExecutiveBiDashboardTab
import com.example.ui.components.JobActualProfitabilityDialog
import com.example.ui.components.NotificationCenterTab
import com.example.ui.components.OfflineSyncBanner
import com.example.ui.components.OperationalAutomationTabContent
import com.example.ui.components.ServiceQaTabContent
import com.example.util.EnterpriseControlCenterEngine
import com.example.util.IntelligentEstimatingEngine
import com.example.util.NotificationCategory
import com.example.util.NotificationCenterEngine
import com.example.util.PlatformFeatureFlag

/**
 * Admin-only Executive Operations Hub & Phase 4 Enterprise Control Center:
 * - Tab 0: Enterprise Control Center (Real System Health, Security, Sync, DR, AI Spend, Automation, Integrations, Flags, Tenants & Cloud Independence)
 * - Tab 1: Business Intelligence (MRR, expenses, retention, invoice aging, profitability targets)
 * - Tab 2: Service QA (checklists, exception queue, non-punitive Admin review)
 * - Tab 3: Automation (rules, approval queue, execution history, audit log)
 * - Tab 4: AI Gateway & Feature Flags (model routing, spend limits, PII redaction, staged rollout)
 */
@Composable
fun ExecutiveOperationsHubScreen(
    viewModel: MainViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToDestination: ((NavigationDestination) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    BackHandler { onNavigateBack() }
    val context = LocalContext.current

    val featureFlags by viewModel.featureFlags.collectAsStateWithLifecycle()
    val biConfig by viewModel.biFinancialConfig.collectAsStateWithLifecycle()
    val biReport by viewModel.executiveBiReport.collectAsStateWithLifecycle()
    val qaReviews by viewModel.allServiceQaReviews.collectAsStateWithLifecycle()
    val qaTemplates by viewModel.qaChecklistTemplates.collectAsStateWithLifecycle()
    val automationRules by viewModel.allAutomationRules.collectAsStateWithLifecycle()
    val automationExecutions by viewModel.allAutomationExecutions.collectAsStateWithLifecycle()
    val automationIntervalHours by viewModel.automationScheduleIntervalHours.collectAsStateWithLifecycle()
    val aiPolicy by viewModel.aiGatewayPolicy.collectAsStateWithLifecycle()
    val aiUsage by viewModel.aiGatewayUsage.collectAsStateWithLifecycle()

    // Live reactive inputs for the Enterprise Control Center snapshot & Executive Command Strip
    val refreshTick by viewModel.controlCenterRefreshTick.collectAsStateWithLifecycle()
    val syncInfo by viewModel.syncInfo.collectAsStateWithLifecycle()
    val localServerState by viewModel.localWebServerState.collectAsStateWithLifecycle()
    val memberships by viewModel.availableTenantMemberships.collectAsStateWithLifecycle()
    val tenantProfile by viewModel.activeTenantProfile.collectAsStateWithLifecycle()
    val upgradesState by viewModel.platformUpgradesState.collectAsStateWithLifecycle()
    val lastBackupMessage by viewModel.lastBackupMessage.collectAsStateWithLifecycle()
    val allCustomers by viewModel.allCustomers.collectAsStateWithLifecycle()
    val allChemicals by viewModel.chemicalInventory.collectAsStateWithLifecycle()
    val allWorkOrders by viewModel.allWorkOrders.collectAsStateWithLifecycle()
    val allInvoices by viewModel.allInvoices.collectAsStateWithLifecycle()
    val allRouteNotes by viewModel.allRouteNotes.collectAsStateWithLifecycle()
    var notifStateVersion by remember { mutableIntStateOf(0) }

    val activeCustomersCount = remember(allCustomers) {
        allCustomers.count { it.isActive }
    }
    val activeRepairsCount = remember(allWorkOrders) {
        allWorkOrders.count { it.matchesStatusFilter("ACTIVE") }
    }
    val lowChemCount = remember(allChemicals) {
        allChemicals.count { it.quantity <= it.reorderThreshold }
    }
    val unpaidInvoicesCount = remember(allInvoices) {
        allInvoices.count { !it.status.equals("PAID", ignoreCase = true) }
    }
    val overdueInvoicesCount = remember(allInvoices) {
        val now = System.currentTimeMillis()
        allInvoices.count { inv ->
            inv.status.equals("OVERDUE", ignoreCase = true) ||
                (!inv.status.equals("PAID", ignoreCase = true) && inv.dueDate in 1 until now)
        }
    }
    val pendingQaCount = remember(qaReviews) {
        qaReviews.count { it.reviewStatus == QaReviewStatus.PENDING_REVIEW || it.reviewStatus == QaReviewStatus.FOLLOW_UP_NEEDED }
    }

    val estimatingPortfolioSummary = remember(allWorkOrders, allInvoices) {
        IntelligentEstimatingEngine.calculatePortfolioVariance(allWorkOrders, allInvoices)
    }
    var selectedVarianceWorkOrder by remember { mutableStateOf<WorkOrder?>(null) }

    val controlCenterSnapshot = remember(
        refreshTick,
        syncInfo,
        localServerState,
        featureFlags,
        aiPolicy,
        aiUsage,
        automationRules,
        automationExecutions,
        automationIntervalHours,
        tenantProfile,
        memberships,
        upgradesState.integrations,
        lastBackupMessage
    ) {
        viewModel.buildEnterpriseControlCenterSnapshot()
    }

    val notificationSnapshot = remember(
        notifStateVersion,
        tenantProfile.id,
        allInvoices,
        allWorkOrders,
        allChemicals,
        qaReviews,
        automationExecutions,
        allRouteNotes,
        syncInfo
    ) {
        NotificationCenterEngine.buildConsolidatedFeed(
            context = context,
            tenantId = tenantProfile.id,
            invoices = allInvoices,
            workOrders = allWorkOrders,
            chemicals = allChemicals,
            qaReviews = qaReviews,
            automationExecutions = automationExecutions,
            routeNotes = allRouteNotes,
            syncInfo = syncInfo
        )
    }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val alertsTabLabel = if (notificationSnapshot.unreadCount > 0) {
        "Alerts (${notificationSnapshot.unreadCount})"
    } else {
        "Alerts"
    }
    val tabs = listOf("Control Center", "Business BI", "Service QA", "Automation", "AI & Flags", alertsTabLabel)

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("executive_operations_hub_screen")
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("executive_hub_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Enterprise Control Center",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Diagnostics • Cloud Independence • BI • QA • Automation • Alerts",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { selectedTab = 5 },
                        modifier = Modifier.testTag("executive_hub_alerts_bell_btn")
                    ) {
                        BadgedBox(
                            badge = {
                                if (notificationSnapshot.unreadCount > 0) {
                                    Badge {
                                        Text(
                                            text = if (notificationSnapshot.unreadCount > 99) "99+" else "${notificationSnapshot.unreadCount}"
                                        )
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = "Open Unified Notification Center"
                            )
                        }
                    }
                }
                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    edgePadding = 12.dp,
                    divider = {}
                ) {
                    tabs.forEachIndexed { idx, title ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = { Text(title, fontWeight = if (selectedTab == idx) FontWeight.ExtraBold else FontWeight.Medium) },
                            modifier = Modifier.testTag("executive_hub_tab_$idx")
                        )
                    }
                }
                HorizontalDivider(
                    thickness = 0.8.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OfflineSyncBanner(
                    syncInfo = syncInfo,
                    onSyncNow = { viewModel.backupAllDataToCloud(forceFullSync = false) }
                )
            }

            if (onNavigateToDestination != null) {
                item {
                    ElevateEnterpriseCard(
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.testTag("exec_live_ops_strip")
                    ) {
                        ElevateSectionHeader(
                            title = "Live Operations Command",
                            subtitle = "Tap any metric to jump straight into that live workflow",
                            badgeLabel = if (overdueInvoicesCount > 0 || lowChemCount > 0) "Attention" else "On Track",
                            badgeTone = if (overdueInvoicesCount > 0 || lowChemCount > 0) ElevateStatusTone.WARNING else ElevateStatusTone.SUCCESS
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ElevateKpiTile(
                                label = "Pools",
                                value = "$activeCustomersCount",
                                supportingText = "${allCustomers.size} total",
                                tone = ElevateStatusTone.INFO,
                                icon = Icons.Default.Group,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(ElevateTokens.TileRadius))
                                    .clickable { onNavigateToDestination(NavigationDestination.CUSTOMERS) }
                                    .testTag("exec_kpi_pools")
                            )
                            ElevateKpiTile(
                                label = "Repairs",
                                value = "$activeRepairsCount",
                                supportingText = "Active queue",
                                tone = if (activeRepairsCount > 0) ElevateStatusTone.WARNING else ElevateStatusTone.SUCCESS,
                                icon = Icons.Default.Build,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(ElevateTokens.TileRadius))
                                    .clickable {
                                        viewModel.setRepairsStatusFilter("ACTIVE")
                                        onNavigateToDestination(NavigationDestination.ADMIN_ROUTES)
                                    }
                                    .testTag("exec_kpi_repairs")
                            )
                            ElevateKpiTile(
                                label = "Unpaid AR",
                                value = "$unpaidInvoicesCount",
                                supportingText = if (overdueInvoicesCount > 0) "$overdueInvoicesCount overdue" else "All current",
                                tone = if (overdueInvoicesCount > 0) ElevateStatusTone.CRITICAL else if (unpaidInvoicesCount > 0) ElevateStatusTone.WARNING else ElevateStatusTone.SUCCESS,
                                icon = Icons.Default.Paid,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(ElevateTokens.TileRadius))
                                    .clickable { onNavigateToDestination(NavigationDestination.INVOICES) }
                                    .testTag("exec_kpi_invoices")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ElevateKpiTile(
                                label = "Low Chem",
                                value = "$lowChemCount",
                                supportingText = if (lowChemCount > 0) "Reorder soon" else "Stock healthy",
                                tone = if (lowChemCount > 0) ElevateStatusTone.WARNING else ElevateStatusTone.SUCCESS,
                                icon = Icons.Default.Science,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(ElevateTokens.TileRadius))
                                    .clickable { onNavigateToDestination(NavigationDestination.CHEMICALS) }
                                    .testTag("exec_kpi_chemicals")
                            )
                            ElevateKpiTile(
                                label = "QA Review",
                                value = "$pendingQaCount",
                                supportingText = if (pendingQaCount > 0) "Open items" else "Queue clear",
                                tone = if (pendingQaCount > 0) ElevateStatusTone.INFO else ElevateStatusTone.SUCCESS,
                                icon = Icons.Default.FactCheck,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(ElevateTokens.TileRadius))
                                    .clickable { selectedTab = 2 }
                                    .testTag("exec_kpi_qa")
                            )
                        }
                    }
                }
            }

            item {
                when (selectedTab) {
                    0 -> {
                        if (featureFlags.isEnabled(PlatformFeatureFlag.PHASE4_ENTERPRISE_CONTROL_CENTER)) {
                            EnterpriseControlCenterTab(
                                snapshot = controlCenterSnapshot,
                                memberships = memberships,
                                onRefreshDiagnostics = { viewModel.refreshEnterpriseControlCenter() },
                                onForceCloudSync = { viewModel.backupAllDataToCloud(forceFullSync = true) },
                                onExportLocalBackup = { viewModel.exportLocalBackupFile(context) },
                                onRestoreLocalBackup = { viewModel.restoreLocalAutoBackup() },
                                onRotateLanToken = { viewModel.rotateLocalWebSecurityToken() },
                                onRunAutomationScan = { viewModel.runScheduledAutomationScan() },
                                onRunAllIntegrationChecks = { viewModel.runAllIntegrationHealthChecks() },
                                onToggleFeatureFlag = { flag, enabled -> viewModel.togglePlatformFeatureFlag(flag, enabled) },
                                onSelectReleaseChannel = { ch -> viewModel.setPlatformReleaseChannel(ch) },
                                onResetFeatureFlags = { viewModel.resetPlatformFeatureFlags() },
                                onSwitchTenant = { tid -> viewModel.switchActiveTenant(tid) },
                                onOpenAutomationTab = { selectedTab = 3 },
                                onOpenAiTab = { selectedTab = 4 },
                                onOpenIntegrationsSuite = { viewModel.openEnterpriseSuite(4) },
                                onExportDiagnostics = {
                                    EnterpriseControlCenterEngine.shareSafeDiagnosticReport(context, controlCenterSnapshot)
                                }
                            )
                        } else {
                            ModuleDisabledNotice("Phase 4 — Enterprise Control Center")
                        }
                    }
                    1 -> {
                        if (featureFlags.isEnabled(PlatformFeatureFlag.MODULE_A_BUSINESS_INTELLIGENCE)) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                ExecutiveBiDashboardTab(
                                    report = biReport,
                                    config = biConfig,
                                    onUpdateConfig = { viewModel.updateBiFinancialConfig(it) },
                                    onApplyRecommendedPrice = { customerId, rate ->
                                        viewModel.updateCustomerMonthlyRate(customerId, rate)
                                    },
                                    onOpenInvoices = onNavigateToDestination?.let { nav ->
                                        { nav(NavigationDestination.INVOICES) }
                                    }
                                )
                                EstimatingPortfolioScorecardCard(
                                    summary = estimatingPortfolioSummary,
                                    onOpenNewEstimate = { viewModel.openIntelligentEstimator() },
                                    onSelectJobVariance = { jv ->
                                        selectedVarianceWorkOrder = allWorkOrders.firstOrNull { it.id == jv.workOrderId }
                                    }
                                )
                            }
                        } else {
                            ModuleDisabledNotice("Module A — Business Intelligence")
                        }
                    }
                    2 -> {
                        if (featureFlags.isEnabled(PlatformFeatureFlag.MODULE_C_SERVICE_QA)) {
                            ServiceQaTabContent(
                                reviews = qaReviews,
                                checklistTemplates = qaTemplates,
                                aiQaAssistEnabled = featureFlags.isEnabled(PlatformFeatureFlag.MODULE_C_QA_AI_ASSIST),
                                onRunQaAuditScan = { viewModel.runServiceQaAuditScan() },
                                onUpdateReviewStatus = { review, status, notes ->
                                    viewModel.reviewServiceQaException(review, status, notes)
                                },
                                onRequestAiAdvisory = { review ->
                                    viewModel.requestAiQaAdvisorySummary(review)
                                },
                                onSaveChecklistTemplates = { updated ->
                                    viewModel.saveQaChecklistTemplates(updated)
                                }
                            )
                        } else {
                            ModuleDisabledNotice("Module C — Service Quality Assurance")
                        }
                    }
                    3 -> {
                        if (featureFlags.isEnabled(PlatformFeatureFlag.MODULE_D_OPERATIONAL_AUTOMATION)) {
                            OperationalAutomationTabContent(
                                rules = automationRules,
                                executions = automationExecutions,
                                onToggleRule = { rule, enabled ->
                                    viewModel.toggleAutomationRule(rule, enabled)
                                },
                                onRunScheduledScan = { viewModel.runScheduledAutomationScan() },
                                onApproveExecution = { exec -> viewModel.approveAutomationExecution(exec) },
                                onRejectExecution = { exec -> viewModel.rejectAutomationExecution(exec) },
                                onRetryExecution = { exec -> viewModel.retryAutomationExecution(exec) },
                                scheduleIntervalHours = automationIntervalHours,
                                onUpdateScheduleInterval = { hours -> viewModel.updateAutomationScheduleInterval(hours) }
                            )
                        } else {
                            ModuleDisabledNotice("Module D — Operational Automation")
                        }
                    }
                    4 -> {
                        AiGatewayAndFlagsTabContent(
                            policy = aiPolicy,
                            usage = aiUsage,
                            featureFlags = featureFlags,
                            onUpdatePolicy = { viewModel.updateAiGatewayPolicy(it) },
                            onUpdateTaskRoute = { task, primary, fallback ->
                                viewModel.updateAiTaskRoute(task, primary, fallback)
                            },
                            onToggleFeatureFlag = { flag, enabled ->
                                viewModel.togglePlatformFeatureFlag(flag, enabled)
                            }
                        )
                    }
                    else -> {
                        NotificationCenterTab(
                            snapshot = notificationSnapshot,
                            onMarkRead = { notifId, read ->
                                NotificationCenterEngine.markRead(context, tenantProfile.id, notifId, read)
                                notifStateVersion++
                            },
                            onMarkAllRead = { ids ->
                                NotificationCenterEngine.markAllRead(context, tenantProfile.id, ids)
                                notifStateVersion++
                            },
                            onResetReadMarks = {
                                NotificationCenterEngine.clearAllReadMarks(context, tenantProfile.id)
                                notifStateVersion++
                            },
                            onToggleCategoryPreference = { cat, enabled ->
                                NotificationCenterEngine.setCategoryEnabled(context, tenantProfile.id, cat, enabled)
                                notifStateVersion++
                            },
                            onTriggerItemAction = { item ->
                                when (item.category) {
                                    NotificationCategory.OVERDUE_INVOICE ->
                                        onNavigateToDestination?.invoke(NavigationDestination.INVOICES)
                                    NotificationCategory.REPAIR_DISPATCH -> {
                                        viewModel.setRepairsStatusFilter("ACTIVE")
                                        onNavigateToDestination?.invoke(NavigationDestination.ADMIN_ROUTES)
                                    }
                                    NotificationCategory.LOW_CHEMICAL ->
                                        onNavigateToDestination?.invoke(NavigationDestination.CHEMICALS)
                                    NotificationCategory.SERVICE_QA ->
                                        selectedTab = 2
                                    NotificationCategory.AUTOMATION ->
                                        selectedTab = 3
                                    NotificationCategory.SYNC_AND_ROUTE -> {
                                        if (item.id.startsWith("sync_")) {
                                            viewModel.backupAllDataToCloud(forceFullSync = false)
                                        } else {
                                            onNavigateToDestination?.invoke(NavigationDestination.ADMIN_ROUTES)
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    selectedVarianceWorkOrder?.let { wo ->
        JobActualProfitabilityDialog(
            workOrder = wo,
            invoices = allInvoices,
            onDismiss = { selectedVarianceWorkOrder = null },
            onSaveActuals = { actParts, actHours, actHourly, actExpenses, actRev, actNotes ->
                viewModel.recordActualJobProfitability(
                    workOrder = wo,
                    actualPartsCost = actParts,
                    actualLaborHours = actHours,
                    actualHourlyLaborCost = actHourly,
                    actualAdditionalExpenses = actExpenses,
                    actualBilledRevenue = actRev,
                    actualCostNotes = actNotes
                )
                selectedVarianceWorkOrder = null
            }
        )
    }
}

@Composable
private fun ModuleDisabledNotice(moduleTitle: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "$moduleTitle is Disabled",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Re-enable this module under the AI & Flags tab whenever you are ready to roll it out for this workspace.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
