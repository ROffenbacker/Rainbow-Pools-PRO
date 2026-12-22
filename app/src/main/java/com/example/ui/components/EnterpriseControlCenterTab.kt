package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.PoolDatabase
import com.example.data.model.TenantMembership
import com.example.util.BackupManager
import com.example.util.CloudMigrationDisposition
import com.example.util.EnterpriseControlCenterSnapshot
import com.example.util.HealthSeverity
import com.example.util.PlatformFeatureFlag
import com.example.util.ReleaseChannel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val CtrlNavy = Color(0xFF0F2242)
private val CtrlGreen = Color(0xFF059669)
private val CtrlAmber = Color(0xFFD97706)
private val CtrlRed = Color(0xFFDC2626)
private val CtrlBlue = Color(0xFF0284C7)

/**
 * Module 1 — Centralized Enterprise Control Center & Module 2 Cloud Independence Monitor.
 * Every single metric originates from live Android runtime state, Room SQLite, Firestore SyncInfo,
 * CentralAiGateway cumulative counters, AutomationExecutionEntity records, and Tenant governance.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EnterpriseControlCenterTab(
    snapshot: EnterpriseControlCenterSnapshot,
    memberships: List<TenantMembership>,
    onRefreshDiagnostics: () -> Unit,
    onForceCloudSync: () -> Unit,
    onExportLocalBackup: () -> Unit,
    onRestoreLocalBackup: () -> Unit,
    onRotateLanToken: () -> Unit,
    onRunAutomationScan: () -> Unit,
    onRunAllIntegrationChecks: () -> Unit,
    onToggleFeatureFlag: (PlatformFeatureFlag, Boolean) -> Unit,
    onSelectReleaseChannel: (ReleaseChannel) -> Unit,
    onResetFeatureFlags: () -> Unit,
    onSwitchTenant: (String) -> Unit,
    onOpenAutomationTab: () -> Unit,
    onOpenAiTab: () -> Unit,
    onOpenIntegrationsSuite: () -> Unit,
    onExportDiagnostics: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tsFmt = remember { SimpleDateFormat("MMM d, h:mm:ss a", Locale.US) }
    var showCloudCostTiers by remember { mutableStateOf(false) }
    var showAllFeatureFlags by remember { mutableStateOf(false) }
    var dbHealthRefreshKey by remember { mutableIntStateOf(0) }
    var dbHealth by remember { mutableStateOf<BackupManager.DatabaseHealthSnapshot?>(null) }
    var isRunningVerifiedBackup by remember { mutableStateOf(false) }
    var backupActionMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(snapshot.generatedAtMillis, dbHealthRefreshKey) {
        dbHealth = runCatching {
            val db = PoolDatabase.getInstance(context)
            BackupManager.getDatabaseHealthSnapshot(context, db)
        }.getOrNull()
    }

    val overallColor = severityColor(snapshot.systemHealth.overallSeverity)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("enterprise_control_center_tab"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Executive Hero Status Strip
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = CtrlNavy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AdminPanelSettings,
                            contentDescription = "Enterprise Control Center",
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "Enterprise Control Center",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Text(
                                text = "v${snapshot.systemHealth.appVersionName} (${snapshot.systemHealth.appVersionCode}) • ${snapshot.featureFlags.releaseChannel.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFBAE6FD)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = overallColor.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, overallColor)
                    ) {
                        Text(
                            text = snapshot.systemHealth.overallSeverity.label.uppercase(Locale.US),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                // Live Real-Data KPI Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HeroStatChip(
                        label = "Security",
                        value = "${snapshot.securityPosture.securityScorePercent}%",
                        modifier = Modifier.weight(1f)
                    )
                    HeroStatChip(
                        label = "Sync Queue",
                        value = "${snapshot.syncInfo.pendingCount}",
                        modifier = Modifier.weight(1f)
                    )
                    HeroStatChip(
                        label = "AI Today",
                        value = "${snapshot.aiUsage.todayCalls}/${snapshot.aiPolicy.dailyCallLimit}",
                        modifier = Modifier.weight(1f)
                    )
                    HeroStatChip(
                        label = "Flags On",
                        value = "${snapshot.featureFlags.enabledCount()}/${PlatformFeatureFlag.entries.size}",
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sampled ${tsFmt.format(Date(snapshot.generatedAtMillis))} • Live system telemetry",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8)
                    )
                    TextButton(
                        onClick = onRefreshDiagnostics,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("control_center_refresh_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh Diagnostics",
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Run Probes", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }

        // 1. System Health & Diagnostics
        ControlCenterCard(
            title = "1. System Health & Diagnostics",
            subtitle = "Real JVM heap, Room SQLite footprint & active diagnostic probes",
            icon = Icons.Default.HealthAndSafety,
            accent = overallColor,
            testTag = "cc_card_system_health"
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricBox(
                    label = "JVM Heap",
                    value = "${snapshot.systemHealth.heapUsedMb}/${snapshot.systemHealth.heapMaxMb} MB",
                    sub = "${snapshot.systemHealth.heapUsagePercent}% used",
                    modifier = Modifier.weight(1f)
                )
                MetricBox(
                    label = "Room SQLite",
                    value = "${snapshot.systemHealth.roomDbSizeKb} KB",
                    sub = "${snapshot.systemHealth.totalRoomRecords} records",
                    modifier = Modifier.weight(1f)
                )
                MetricBox(
                    label = "Network",
                    value = snapshot.systemHealth.networkTransportLabel,
                    sub = if (snapshot.systemHealth.isNetworkConnected) "Reachable" else "Offline-First",
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = "Persisted Counts: ${snapshot.systemHealth.customersCount} customers • ${snapshot.systemHealth.reportsCount} reports • ${snapshot.systemHealth.invoicesCount} invoices • ${snapshot.systemHealth.equipmentCount} equipment • ${snapshot.systemHealth.workOrdersCount} work orders",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            snapshot.systemHealth.probes.forEach { probe ->
                val pColor = severityColor(probe.severity)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (probe.severity == HealthSeverity.HEALTHY) Icons.Default.CheckCircle else Icons.Default.Warning,
                        contentDescription = probe.severity.label,
                        tint = pColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(probe.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text(probe.detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (onExportDiagnostics != null) {
                OutlinedButton(
                    onClick = onExportDiagnostics,
                    shape = RoundedCornerShape(ElevateTokens.TileRadius),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("cc_export_diagnostics_btn")
                ) {
                    Icon(Icons.Default.Download, contentDescription = "Export Safe Diagnostics", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export Safe Diagnostics (Redacted JSON)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        // 1B. Database Durability & Zero-Data-Loss Vault
        val health = dbHealth
        val vaultHealthy = health != null && health.quickCheckOk && (health.primaryFileBytes == 0L || health.primaryChecksumValid)
        ControlCenterCard(
            title = "Database Durability & Recovery Vault",
            subtitle = "Zero-destructive migrations • WAL + FULL sync • SHA-256 checksums • 5 rolling slots",
            icon = Icons.Default.Security,
            accent = if (vaultHealthy) CtrlGreen else CtrlAmber,
            testTag = "cc_card_db_durability"
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricBox(
                    label = "SQLite Check",
                    value = when {
                        health == null -> "Checking…"
                        health.quickCheckOk -> "OK"
                        else -> "Attention"
                    },
                    sub = if (health?.walMode == true) "WAL • FULL Sync" else "FULL Sync",
                    modifier = Modifier.weight(1f)
                )
                MetricBox(
                    label = "Rolling Vault",
                    value = "${health?.rollingSnapshotCount ?: 0}/${BackupManager.MAX_ROLLING_BACKUP_SLOTS}",
                    sub = "Recovery slots",
                    modifier = Modifier.weight(1f)
                )
                MetricBox(
                    label = "Checksum",
                    value = when {
                        health == null || health.primaryFileBytes == 0L -> "Pending"
                        health.primaryChecksumValid -> "Verified"
                        else -> "Mismatch"
                    },
                    sub = if (!health?.primaryChecksumSha256.isNullOrBlank()) {
                        health?.primaryChecksumSha256?.take(8).orEmpty()
                    } else "SHA-256",
                    modifier = Modifier.weight(1f)
                )
            }
            val lastBackupText = if (health != null && health.lastVerifiedBackupMillis > 0L) {
                "Last verified snapshot: ${tsFmt.format(Date(health.lastVerifiedBackupMillis))} (${health.primaryCustomerCount} customers • ${health.primaryInvoiceCount} invoices • ${health.primaryReportCount} reports)"
            } else {
                "No verified snapshot recorded yet — run one now to protect your database."
            }
            Text(
                text = lastBackupText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            backupActionMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = CtrlGreen
                )
            }
            Button(
                onClick = {
                    if (!isRunningVerifiedBackup) {
                        isRunningVerifiedBackup = true
                        backupActionMessage = null
                        scope.launch {
                            val result = runCatching {
                                val db = PoolDatabase.getInstance(context)
                                BackupManager.createAutoBackup(context, db, bumpRevision = false)
                            }.getOrNull()
                            isRunningVerifiedBackup = false
                            backupActionMessage = if (result != null) {
                                "Verified backup saved (${result.length() / 1024} KB) with SHA-256 envelope."
                            } else {
                                "Backup could not complete — check available device storage."
                            }
                            dbHealthRefreshKey++
                        }
                    }
                },
                enabled = !isRunningVerifiedBackup,
                shape = RoundedCornerShape(ElevateTokens.TileRadius),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("cc_run_verified_backup_btn")
            ) {
                Icon(Icons.Default.Backup, contentDescription = "Run Verified Backup", modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isRunningVerifiedBackup) "Verifying & Saving Backup…" else "Run Verified Backup",
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // 2. Security & Access Management
        ControlCenterCard(
            title = "2. Security & Access Management",
            subtitle = "Zero-trust RBAC, Firebase Auth identity, PIN/biometrics & LAN TLS",
            icon = Icons.Default.Security,
            accent = if (snapshot.securityPosture.securityScorePercent >= 80) CtrlGreen else CtrlAmber,
            testTag = "cc_card_security"
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Hardening Score", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Text(
                    "${snapshot.securityPosture.securityScorePercent}%",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Black,
                    color = if (snapshot.securityPosture.securityScorePercent >= 80) CtrlGreen else CtrlAmber
                )
            }
            LinearProgressIndicator(
                progress = { snapshot.securityPosture.securityScorePercent / 100f },
                modifier = Modifier.fillMaxWidth()
            )
            KeyValueLine("Signed-In Identity", snapshot.securityPosture.signedInEmail)
            if (snapshot.securityPosture.signedInUidShort.isNotBlank()) {
                KeyValueLine("Auth UID", snapshot.securityPosture.signedInUidShort)
            }
            KeyValueLine("Active Role", snapshot.securityPosture.activeTenantRole.name)
            KeyValueLine(
                "Device Lock",
                "Biometric ${if (snapshot.securityPosture.biometricLockEnabled) "Enabled" else "Off"} • Master PIN ${if (snapshot.securityPosture.hasCustomMasterPin) "Custom" else "Default (Change Recommended)"}"
            )
            KeyValueLine(
                "LAN Server Auth",
                "Bearer Token ${if (snapshot.securityPosture.lanTokenProtected) "Enforced" else "Optional"} • TLS ${if (snapshot.securityPosture.lanSslEnabled) "Active" else "HTTP Only"}"
            )
            KeyValueLine(
                "Team Access",
                "${snapshot.securityPosture.activeTeamCount} active technician(s) • ${snapshot.securityPosture.pendingInviteCount} pending invite(s)"
            )
            snapshot.securityPosture.recommendations.forEach { rec ->
                Text("• $rec", style = MaterialTheme.typography.bodySmall, color = CtrlAmber)
            }
            OutlinedButton(
                onClick = onRotateLanToken,
                shape = RoundedCornerShape(ElevateTokens.TileRadius),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("cc_rotate_lan_token_btn")
            ) {
                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Rotate Local Wi-Fi Security Token", fontWeight = FontWeight.Bold)
            }
        }

        // 3. Firebase Connectivity & Synchronization
        ControlCenterCard(
            title = "3. Firebase Connectivity & Sync Queue",
            subtitle = "Named Firestore database & durable Room offline sync queue",
            icon = if (snapshot.syncInfo.isOnline) Icons.Default.CloudDone else Icons.Default.CloudOff,
            accent = if (snapshot.syncInfo.isOnline && snapshot.syncInfo.pendingCount == 0) CtrlGreen else CtrlBlue,
            testTag = "cc_card_firebase_sync"
        ) {
            KeyValueLine("Firestore Database", snapshot.firestoreDatabaseId.take(28) + if (snapshot.firestoreDatabaseId.length > 28) "…" else "")
            KeyValueLine("Sync Status", snapshot.syncInfo.message)
            KeyValueLine(
                "Last Cloud Sync",
                if (snapshot.syncInfo.lastSyncTimestamp > 0L) tsFmt.format(Date(snapshot.syncInfo.lastSyncTimestamp)) else "Not synced yet"
            )
            KeyValueLine(
                "Durable Queue",
                "${snapshot.syncInfo.pendingCount} total (${snapshot.syncInfo.pendingReportsCount} reports, ${snapshot.syncInfo.pendingPhotosCount} photos, ${snapshot.syncInfo.pendingEmailsCount} emails)"
            )
            KeyValueLine(
                "Offline Route Cache",
                "${snapshot.syncInfo.cachedDispatchStopsCount} stop(s) cached for ${snapshot.syncInfo.cachedDispatchDay.ifBlank { "today" }}"
            )
            KeyValueLine(
                "Queue Exceptions",
                if (snapshot.backupDr.failedOfflineEmailsCount == 0 && snapshot.backupDr.dispatchConflictsCount == 0) {
                    "None — all clear"
                } else {
                    "${snapshot.backupDr.failedOfflineEmailsCount} failed email(s) • ${snapshot.backupDr.dispatchConflictsCount} route conflict(s)"
                }
            )
            Button(
                onClick = onForceCloudSync,
                shape = RoundedCornerShape(ElevateTokens.TileRadius),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("cc_force_cloud_sync_btn")
            ) {
                Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Force Full Cloud Sync Now", fontWeight = FontWeight.Bold)
            }
        }

        // 4. Backup & Disaster Recovery
        ControlCenterCard(
            title = "4. Backup & Disaster Recovery",
            subtitle = snapshot.backupDr.rpoStatusLabel,
            icon = Icons.Default.Backup,
            accent = severityColor(snapshot.backupDr.drReadinessSeverity),
            testTag = "cc_card_backup_dr"
        ) {
            KeyValueLine(
                "Local Auto-Backup",
                if (snapshot.backupDr.localAutoBackupExists) {
                    "${snapshot.backupDr.localAutoBackupSizeKb} KB • ${tsFmt.format(Date(snapshot.backupDr.localAutoBackupTimestamp))}"
                } else {
                    "Not created yet"
                }
            )
            KeyValueLine("Local Revision", "#${snapshot.backupDr.localRevision}")
            KeyValueLine("Cloud Nightly Check", "Count telemetry only (02:00 ET) — not a restorable backup")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onExportLocalBackup,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cc_export_backup_btn")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Export JSON", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onRestoreLocalBackup,
                    enabled = snapshot.backupDr.localAutoBackupExists,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cc_restore_backup_btn")
                ) {
                    Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Restore Local", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 5. AI Usage & Spending
        ControlCenterCard(
            title = "5. AI Usage & Spending",
            subtitle = "Cumulative company counters (immune to 40-row log truncation)",
            icon = Icons.Default.AutoAwesome,
            accent = CtrlBlue,
            testTag = "cc_card_ai_usage"
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricBox(
                    label = "Daily Calls",
                    value = "${snapshot.aiUsage.todayCalls} / ${snapshot.aiPolicy.dailyCallLimit}",
                    sub = "${snapshot.aiUsage.monthCalls} this month",
                    modifier = Modifier.weight(1f)
                )
                MetricBox(
                    label = "Monthly Spend",
                    value = String.format(Locale.US, "$%.2f", snapshot.aiUsage.monthEstimatedSpendUsd),
                    sub = String.format(Locale.US, "Cap $%.2f", snapshot.aiPolicy.monthlySpendLimitUsd),
                    modifier = Modifier.weight(1f)
                )
            }
            KeyValueLine(
                "Actual Tokens (Month)",
                "${snapshot.aiUsage.monthInputTokens} in / ${snapshot.aiUsage.monthOutputTokens} out"
            )
            KeyValueLine(
                "Privacy Guardrails",
                "PII Redaction ${if (snapshot.aiPolicy.redactCustomerPii) "ON" else "OFF"} • Photo Scrub ${if (snapshot.aiPolicy.enforcePhotoPiiGuardrail) "ON" else "OFF"} • Deterministic Guard ${if (snapshot.aiPolicy.enforceDeterministicFinancialAndChemGuardrail) "ON" else "OFF"}"
            )
            TextButton(
                onClick = onOpenAiTab,
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("Manage Quotas & Model Routing →", fontWeight = FontWeight.Bold)
            }
        }

        // 6. Automation Execution History
        ControlCenterCard(
            title = "6. Automation Execution History",
            subtitle = "Explicit lifecycle tracking & Cloud vs Device execution split",
            icon = Icons.Default.Bolt,
            accent = if (snapshot.automationHealth.failedCount > 0) CtrlAmber else CtrlGreen,
            testTag = "cc_card_automation"
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusPill("Rules ${snapshot.automationHealth.enabledRules}/${snapshot.automationHealth.totalRules}", CtrlBlue)
                StatusPill("Succeeded ${snapshot.automationHealth.succeededCount}", CtrlGreen)
                StatusPill("Awaiting Approval ${snapshot.automationHealth.awaitingApprovalCount}", CtrlAmber)
                StatusPill("Queued/Running ${snapshot.automationHealth.queuedCount + snapshot.automationHealth.runningCount}", CtrlBlue)
                StatusPill("Retrying/Failed ${snapshot.automationHealth.retryingCount + snapshot.automationHealth.failedCount}", CtrlRed)
            }
            KeyValueLine(
                "Execution Host Split",
                "${snapshot.automationHealth.cloudHostedExecutions} Cloud Function • ${snapshot.automationHealth.deviceHostedExecutions} Android Device (every ${snapshot.automationHealth.scheduleIntervalHours}h)"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onRunAutomationScan,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cc_run_automation_scan_btn")
                ) {
                    Text("Run Scan Now", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onOpenAutomationTab,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("View Full History", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        // 7. Integration Management
        ControlCenterCard(
            title = "7. Integration Management",
            subtitle = "Live connectors for payments, email, suppliers, weather & AI",
            icon = Icons.Default.Extension,
            accent = CtrlBlue,
            testTag = "cc_card_integrations"
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricBox("Connected", "${snapshot.integrationHealth.connectedCount}", "Active", Modifier.weight(1f))
                MetricBox("Attention", "${snapshot.integrationHealth.attentionCount}", "Needs setup", Modifier.weight(1f))
                MetricBox("Available", "${snapshot.integrationHealth.availableCount}", "Catalog", Modifier.weight(1f))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onRunAllIntegrationChecks,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cc_run_integration_health_btn")
                ) {
                    Text("Check All Health", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onOpenIntegrationsSuite,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Open Marketplace", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        // 8. Feature Flags & Release Management
        ControlCenterCard(
            title = "8. Feature Flags & Release Management",
            subtitle = "Release v${snapshot.featureFlags.releaseVersion} • Instant per-tenant rollback controls",
            icon = Icons.Default.Flag,
            accent = Color(0xFF7C3AED),
            testTag = "cc_card_feature_flags"
        ) {
            Text("Release Channel", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ReleaseChannel.entries.forEach { ch ->
                    FilterChip(
                        selected = snapshot.featureFlags.releaseChannel == ch,
                        onClick = { onSelectReleaseChannel(ch) },
                        label = { Text(ch.label, fontSize = 11.sp) },
                        modifier = Modifier.testTag("cc_release_channel_${ch.name.lowercase(Locale.US)}")
                    )
                }
            }
            val displayedFlags = if (showAllFeatureFlags) {
                PlatformFeatureFlag.entries
            } else {
                PlatformFeatureFlag.entries.take(4)
            }
            displayedFlags.forEach { flag ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${flag.displayName} [${flag.releaseStage}]",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            flag.moduleCode,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = snapshot.featureFlags.isEnabled(flag),
                        onCheckedChange = { onToggleFeatureFlag(flag, it) },
                        modifier = Modifier.testTag("cc_flag_switch_${flag.key}")
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = { showAllFeatureFlags = !showAllFeatureFlags }) {
                    Text(if (showAllFeatureFlags) "Show Fewer Flags" else "Show All ${PlatformFeatureFlag.entries.size} Flags")
                }
                TextButton(
                    onClick = onResetFeatureFlags,
                    modifier = Modifier.testTag("cc_reset_flags_btn")
                ) {
                    Text("Reset Safe Defaults", color = CtrlAmber, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 9. Tenant Administration
        ControlCenterCard(
            title = "9. Tenant Administration",
            subtitle = "Multi-tenant entitlements, quota headroom & workspace switching",
            icon = Icons.Default.Business,
            accent = CtrlNavy,
            testTag = "cc_card_tenant_admin"
        ) {
            KeyValueLine("Active Company", "${snapshot.tenantGovernance.companyName} (${snapshot.tenantGovernance.tenantId})")
            KeyValueLine("Plan & Status", "${snapshot.tenantGovernance.subscriptionTier} • ${snapshot.tenantGovernance.subscriptionStatus}")
            KeyValueLine(
                "Customer Quota",
                "${snapshot.tenantGovernance.activeCustomers} / ${snapshot.tenantGovernance.maxCustomers} active"
            )
            KeyValueLine(
                "Technician Quota",
                "${snapshot.tenantGovernance.activeTechnicians} / ${snapshot.tenantGovernance.maxTechnicians} active"
            )
            KeyValueLine(
                "Firestore Routing",
                "Tenant Path ${if (snapshot.tenantGovernance.foundingTenantPathEnabled) "Active" else "Legacy"} • Dual-Write ${if (snapshot.tenantGovernance.foundingDualWriteEnabled) "Active" else "Off"}"
            )
            if (memberships.size > 1) {
                Text("Switch Authorized Workspace", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    memberships.forEach { m ->
                        FilterChip(
                            selected = m.tenantId == snapshot.tenantGovernance.tenantId,
                            onClick = { onSwitchTenant(m.tenantId) },
                            label = { Text("${m.companyName} (${m.role})", fontSize = 11.sp) }
                        )
                    }
                }
            }
        }

        // Module 2 — Cloud Independence Audit & Operating Cost Blueprint
        ControlCenterCard(
            title = "Cloud Independence & LAN Dependency Audit",
            subtitle = "Web Admin, Customer Portal & Automations run 24/7 even when Android is offline",
            icon = Icons.Default.CloudDone,
            accent = CtrlGreen,
            testTag = "cc_card_cloud_independence"
        ) {
            snapshot.cloudDependencies.forEach { dep ->
                val badgeColor = when (dep.disposition) {
                    CloudMigrationDisposition.CLOUD_INDEPENDENT -> CtrlGreen
                    CloudMigrationDisposition.CLOUD_FUNCTION_BACKED -> CtrlBlue
                    CloudMigrationDisposition.OPTIONAL_LAN_ACCELERATOR -> CtrlAmber
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                dep.capability,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            StatusPill(dep.disposition.label, badgeColor)
                        }
                        Text(
                            "Legacy/LAN: ${dep.localEndpoint}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Cloud: ${dep.cloudReplacement}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            TextButton(
                onClick = { showCloudCostTiers = !showCloudCostTiers },
                modifier = Modifier.testTag("cc_toggle_cloud_costs_btn")
            ) {
                Text(
                    if (showCloudCostTiers) "Hide Expected Cloud Operating Costs" else "View Expected Cloud Operating Costs (3 Tiers)",
                    fontWeight = FontWeight.Bold
                )
            }
            if (showCloudCostTiers) {
                snapshot.cloudCostTiers.forEach { tier ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = CtrlBlue.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, CtrlBlue.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(tier.tierName, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold)
                                Text(tier.estimatedMonthlyUsdRange, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Black, color = CtrlGreen)
                            }
                            Text(tier.scaleDescription, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(tier.breakdown, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlCenterCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(ElevateTokens.CardRadius),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(ElevateTokens.CardBorderWidth, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                    Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            content()
        }
    }
}

@Composable
private fun HeroStatChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White.copy(alpha = 0.08f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(label, fontSize = 10.sp, color = Color(0xFF94A3B8))
            Text(value, fontSize = 13.sp, fontWeight = FontWeight.Black, color = Color.White)
        }
    }
}

@Composable
private fun MetricBox(label: String, value: String, sub: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
        }
    }
}

@Composable
private fun KeyValueLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

@Composable
private fun StatusPill(label: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

private fun severityColor(severity: HealthSeverity): Color = when (severity) {
    HealthSeverity.HEALTHY -> CtrlGreen
    HealthSeverity.WARNING -> CtrlAmber
    HealthSeverity.CRITICAL -> CtrlRed
}
