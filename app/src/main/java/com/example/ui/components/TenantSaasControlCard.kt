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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.SubscriptionStatus
import com.example.data.model.TenantConstants
import com.example.data.model.TenantInvitation
import com.example.data.model.TenantProfile
import com.example.data.model.TenantRole
import com.example.util.SubscriptionEntitlementEvaluator
import com.example.util.TenantFirestoreRouter

/**
 * Admin-only SaaS Plan Entitlements, Team Invitations, and Rainbow Pools Zero-Downtime
 * Tenant Migration Control Card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TenantSaasControlCard(
    profile: TenantProfile,
    activeCustomerCount: Int,
    activeTechnicianCount: Int,
    invitations: List<TenantInvitation>,
    foundingTenantPathEnabled: Boolean,
    foundingDualWriteEnabled: Boolean,
    isRunningBackfill: Boolean,
    backfillReport: TenantFirestoreRouter.FoundingBackfillReport?,
    onRefreshInvitations: () -> Unit,
    onCreateInvitation: (email: String, role: TenantRole) -> Unit,
    onRevokeInvitation: (inviteId: String) -> Unit,
    onAcceptInvitation: (inviteCode: String) -> Unit,
    onRunBackfill: (dryRun: Boolean) -> Unit,
    onToggleDualWrite: (Boolean) -> Unit,
    onToggleFoundingTenantPath: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val isFounding = SubscriptionEntitlementEvaluator.isFoundingGrandfathered(profile)
    val tier = profile.resolvedTier()
    val status = profile.resolvedStatus()
    val limits = SubscriptionEntitlementEvaluator.effectiveLimits(profile)

    var inviteEmail by remember { mutableStateOf("") }
    var inviteRole by remember { mutableStateOf(TenantRole.FIELD_TECHNICIAN) }
    var joinCode by remember { mutableStateOf("") }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("tenant_saas_control_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Default.WorkspacePremium,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Subscription & Team Governance",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isFounding) {
                                "Founding Tenant • Rainbow Pools Grandfathered"
                            } else {
                                "${SubscriptionEntitlementEvaluator.tierLabel(tier)} • ${status.name}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = when {
                        isFounding -> MaterialTheme.colorScheme.primaryContainer
                        status == SubscriptionStatus.SUSPENDED -> MaterialTheme.colorScheme.errorContainer
                        status == SubscriptionStatus.PAST_DUE -> MaterialTheme.colorScheme.tertiaryContainer
                        else -> MaterialTheme.colorScheme.secondaryContainer
                    }
                ) {
                    Text(
                        text = if (isFounding) "FOUNDING" else status.name,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            isFounding -> MaterialTheme.colorScheme.onPrimaryContainer
                            status == SubscriptionStatus.SUSPENDED -> MaterialTheme.colorScheme.onErrorContainer
                            status == SubscriptionStatus.PAST_DUE -> MaterialTheme.colorScheme.onTertiaryContainer
                            else -> MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Status Banner for Grace Period or Suspension
            if (!isFounding && (status == SubscriptionStatus.PAST_DUE || status == SubscriptionStatus.SUSPENDED)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (status == SubscriptionStatus.SUSPENDED) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer
                    },
                    modifier = Modifier.fillMaxWidth().testTag("subscription_status_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Subscription alert",
                            tint = if (status == SubscriptionStatus.SUSPENDED) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            },
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (status == SubscriptionStatus.SUSPENDED) {
                                "Workspace is in read-only mode. Historical data export remains available until reactivated."
                            } else {
                                "Grace period active: field technicians can continue routes without interruption."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (status == SubscriptionStatus.SUSPENDED) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            }
                        )
                    }
                }
            }

            // Quota Meters
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val custCapLabel = if (isFounding) "Unlimited" else "${limits.maxCustomers}"
                val techCapLabel = if (isFounding) "Unlimited" else "${limits.maxTechnicians}"

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Active Pools / Customers",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$activeCustomerCount / $custCapLabel",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                LinearProgressIndicator(
                    progress = {
                        if (isFounding || limits.maxCustomers <= 0) 0.15f
                        else (activeCustomerCount.toFloat() / limits.maxCustomers.toFloat()).coerceIn(0f, 1f)
                    },
                    modifier = Modifier.fillMaxWidth().height(6.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Active Technician Seats",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$activeTechnicianCount / $techCapLabel",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                LinearProgressIndicator(
                    progress = {
                        if (isFounding || limits.maxTechnicians <= 0) 0.15f
                        else (activeTechnicianCount.toFloat() / limits.maxTechnicians.toFloat()).coerceIn(0f, 1f)
                    },
                    modifier = Modifier.fillMaxWidth().height(6.dp)
                )
            }

            // Feature Entitlement Chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                EntitlementFeatureBadge("Commercial Multi-Body", limits.allowCommercialPools)
                EntitlementFeatureBadge("Gemini AI Assistant", limits.allowGeminiAi)
                EntitlementFeatureBadge("Direct Client Email", limits.allowDirectEmail)
            }

            HorizontalDivider()

            // Team Invitations (Multi-Device Google Auth Onboarding)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.GroupAdd,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Team Member Invitations",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                TextButton(
                    onClick = onRefreshInvitations,
                    modifier = Modifier.testTag("refresh_invitations_button")
                ) {
                    Text("Refresh")
                }
            }

            OutlinedTextField(
                value = inviteEmail,
                onValueChange = { inviteEmail = it },
                label = { Text("Staff Google Email (optional for open code)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("invite_email_input")
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    TenantRole.COMPANY_ADMIN to "Admin",
                    TenantRole.COMPANY_MANAGER to "Manager",
                    TenantRole.LEAD_TECHNICIAN to "Lead Tech",
                    TenantRole.FIELD_TECHNICIAN to "Field Tech"
                ).forEach { (role, label) ->
                    FilterChip(
                        selected = inviteRole == role,
                        onClick = { inviteRole = role },
                        label = { Text(label) }
                    )
                }
            }

            Button(
                onClick = {
                    onCreateInvitation(inviteEmail, inviteRole)
                    inviteEmail = ""
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_invitation_button")
            ) {
                Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Generate Team Invite Code")
            }

            if (invitations.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    invitations.take(4).forEach { inv ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = inv.email.ifBlank { "Open Team Invite" } + " • ${inv.role}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${inv.inviteCode} (${inv.status})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (inv.status.equals("PENDING", ignoreCase = true)) {
                                    TextButton(onClick = { onRevokeInvitation(inv.id) }) {
                                        Text("Revoke", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Join Existing Workspace by Invite Code
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = joinCode,
                    onValueChange = { joinCode = it },
                    label = { Text("Join with Invite Code") },
                    placeholder = { Text("tenant_id:inv_xxx") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("accept_invite_code_input")
                )
                FilledTonalButton(
                    onClick = {
                        if (joinCode.isNotBlank()) {
                            onAcceptInvitation(joinCode)
                            joinCode = ""
                        }
                    },
                    enabled = joinCode.isNotBlank(),
                    modifier = Modifier.testTag("accept_invite_button")
                ) {
                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Join")
                }
            }

            // Founding Tenant Zero-Downtime Migration Panel (Rainbow Pools only)
            if (profile.id == TenantConstants.FOUNDING_TENANT_ID) {
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CloudSync,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Rainbow Pools Cloud Tenant Migration",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = "Legacy /users/{uid} production records remain untouched. Verify counts or mirror idempotently into /tenants/tenant_rainbow_pools with instant rollback.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onRunBackfill(true) },
                        enabled = !isRunningBackfill,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("verify_founding_backfill_button")
                    ) {
                        Text("Verify Checksum")
                    }
                    Button(
                        onClick = { onRunBackfill(false) },
                        enabled = !isRunningBackfill,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("run_founding_backfill_button")
                    ) {
                        if (isRunningBackfill) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Backfill Cloud")
                        }
                    }
                }

                backfillReport?.let { report ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (report.errorMessage != null) {
                                    "Status: ${report.errorMessage}"
                                } else if (report.dryRun) {
                                    "Dry-Run Checksum: ${if (report.allMatched) "All Matched ✓" else "Mirror Needed"}"
                                } else {
                                    "Backfill Complete: ${report.totalCopied} records mirrored ✓"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            report.collections.forEach { c ->
                                Text(
                                    text = "• ${c.collection}: legacy=${c.sourceCount}, tenant=${c.targetCount}" +
                                        if (c.copiedCount > 0) " (+${c.copiedCount})" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Dual-Write Shadow Mirror", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            "Mirror every Rainbow Pools save to both legacy & tenant paths",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = foundingDualWriteEnabled,
                        onCheckedChange = onToggleDualWrite,
                        modifier = Modifier.testTag("toggle_founding_dual_write")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Primary Tenant Path Cutover", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            "Read/write /tenants/tenant_rainbow_pools directly (toggle off for instant rollback)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = foundingTenantPathEnabled,
                        onCheckedChange = onToggleFoundingTenantPath,
                        modifier = Modifier.testTag("toggle_founding_tenant_path")
                    )
                }
            }
        }
    }
}

@Composable
private fun EntitlementFeatureBadge(label: String, enabled: Boolean) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (enabled) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.VerifiedUser,
                contentDescription = null,
                tint = if (enabled) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (enabled) "$label ✓" else "$label (Upgrade)",
                style = MaterialTheme.typography.labelSmall,
                color = if (enabled) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
