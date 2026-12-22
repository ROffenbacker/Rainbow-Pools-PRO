package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.util.AiGatewayPolicyConfig
import com.example.util.AiGatewayUsageSummary
import com.example.util.AiTaskType
import com.example.util.CentralAiGateway
import com.example.util.FeatureFlagSnapshot
import com.example.util.PlatformFeatureFlag
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiGatewayAndFlagsTabContent(
    policy: AiGatewayPolicyConfig,
    usage: AiGatewayUsageSummary,
    featureFlags: FeatureFlagSnapshot,
    onUpdatePolicy: (AiGatewayPolicyConfig) -> Unit,
    onUpdateTaskRoute: (AiTaskType, String, String) -> Unit,
    onToggleFeatureFlag: (PlatformFeatureFlag, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var dailyCapInput by remember(policy.dailyCallLimit) { mutableStateOf(policy.dailyCallLimit.toString()) }
    var spendCapInput by remember(policy.monthlySpendLimitUsd) {
        mutableStateOf(String.format(Locale.US, "%.2f", policy.monthlySpendLimitUsd))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ai_gateway_and_flags_tab"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Security & Deterministic Guardrail Card
        val activeProvider = remember(policy.activeProviderId) {
            CentralAiGateway.activeProvider(policy.activeProviderId)
        }
        val availableModels = remember(policy.activeProviderId) {
            CentralAiGateway.supportedModelsForActiveProvider(policy.activeProviderId)
        }
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF15803D).copy(alpha = 0.08f),
            border = BorderStroke(1.dp, Color(0xFF15803D).copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(Icons.Default.Security, contentDescription = null, tint = Color(0xFF15803D), modifier = Modifier.size(22.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Central AI Gateway (Extensible Provider Interface)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF15803D)
                    )
                    Text(
                        text = "Active Provider (1 configured): ${activeProvider?.displayName ?: "Firebase AI Logic"}. Limits and cumulative counters sync per company via Firestore. Financial math and chemical dosing remain strictly deterministic.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        // Live Usage Monitoring & Quota Progress
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Cumulative Gateway Counters & Spend Guardrails", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Calls Today", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${usage.todayCalls} / ${policy.dailyCallLimit}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Month Spend", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = String.format(Locale.US, "$%.3f / $%.2f", usage.monthEstimatedSpendUsd, policy.monthlySpendLimitUsd),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Fallbacks / PII Scrubs", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${usage.fallbackCount} / ${usage.totalPiiRedactions}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                    }
                }
                Text(
                    text = "Tokens (Month): ${usage.monthInputTokens} in / ${usage.monthOutputTokens} out • Actual token-metered calls: ${usage.actualTokenTrackedCalls} • Photo guardrails: ${usage.photoPrivacyGuardrailCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Redact Customer PII (Email, Phone, Codes, Addresses, SSN, Cards)", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(
                        checked = policy.redactCustomerPii,
                        onCheckedChange = { onUpdatePolicy(policy.copy(redactCustomerPii = it)) },
                        modifier = Modifier.testTag("ai_gateway_pii_switch")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Photo Privacy Guardrail (Strip EXIF & Ignore Faces/House #s)", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(
                        checked = policy.enforcePhotoPiiGuardrail,
                        onCheckedChange = { onUpdatePolicy(policy.copy(enforcePhotoPiiGuardrail = it)) },
                        modifier = Modifier.testTag("ai_gateway_photo_pii_switch")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Deterministic Math Guardrail (No LLM Billing/Dosing)", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(
                        checked = policy.enforceDeterministicFinancialAndChemGuardrail,
                        onCheckedChange = { onUpdatePolicy(policy.copy(enforceDeterministicFinancialAndChemGuardrail = it)) },
                        modifier = Modifier.testTag("ai_gateway_deterministic_switch")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dailyCapInput,
                        onValueChange = { dailyCapInput = it },
                        label = { Text("Daily Call Cap") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("ai_daily_cap_input")
                    )
                    OutlinedTextField(
                        value = spendCapInput,
                        onValueChange = { spendCapInput = it },
                        label = { Text("Monthly Cap ($)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("ai_spend_cap_input")
                    )
                }
                Button(
                    onClick = {
                        onUpdatePolicy(
                            policy.copy(
                                dailyCallLimit = dailyCapInput.toIntOrNull()?.coerceIn(5, 5000) ?: policy.dailyCallLimit,
                                monthlySpendLimitUsd = spendCapInput.toDoubleOrNull()?.coerceIn(1.0, 1000.0) ?: policy.monthlySpendLimitUsd
                            )
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("ai_save_limits_btn")
                ) {
                    Text("Save Gateway Limits", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Task-Specific Model Routing (Validated Against Active Provider)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Task-Specific Model Routing (Provider-Validated)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                AiTaskType.entries.forEach { task ->
                    val route = policy.taskRoutes[task]
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = task.label,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            availableModels.forEach { modelId ->
                                FilterChip(
                                    selected = route?.primaryModel == modelId,
                                    onClick = {
                                        val fallback = availableModels.firstOrNull { it != modelId }
                                            ?: modelId
                                        onUpdateTaskRoute(task, modelId, fallback)
                                    },
                                    label = { Text(modelId, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Feature Flags — Staged Rollout & Instant Rollback
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.Flag, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text("Per-Tenant Feature Flags & Rollback Controls", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                }
                Text(
                    text = "Disable any module independently for safe staged rollouts or instant rollback without impacting core route service or billing.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PlatformFeatureFlag.entries.forEach { flag ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${flag.moduleCode}: ${flag.displayName}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                            Text(flag.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                        }
                        Switch(
                            checked = featureFlags.isEnabled(flag),
                            onCheckedChange = { onToggleFeatureFlag(flag, it) },
                            modifier = Modifier.testTag("feature_flag_${flag.key}")
                        )
                    }
                }
            }
        }
    }
}
