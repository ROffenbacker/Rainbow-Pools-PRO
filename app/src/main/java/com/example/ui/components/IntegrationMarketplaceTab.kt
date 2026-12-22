package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.IntegrationCategory
import com.example.data.model.IntegrationConnector
import com.example.data.model.IntegrationStatus

private val IntGreen = Color(0xFF059669)
private val IntAmber = Color(0xFFD97706)
private val IntBlue = Color(0xFF0284C7)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IntegrationMarketplaceTab(
    connectors: List<IntegrationConnector>,
    hasAdminAccess: Boolean,
    onToggleConnector: (String, Boolean) -> Unit,
    onUpdateConnectorConfig: (String, String, String) -> Unit,
    onRunHealthCheck: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableStateOf<IntegrationCategory?>(null) }
    var configuringConnector by remember { mutableStateOf<IntegrationConnector?>(null) }

    val connectedCount = connectors.count { it.enabled && it.status == IntegrationStatus.CONNECTED }
    val filtered = remember(connectors, selectedCategory) {
        if (selectedCategory == null) connectors else connectors.filter { it.category == selectedCategory }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("integration_marketplace_tab")
    ) {
        // Marketplace Header
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            border = BorderStroke(1.25.dp, IntBlue.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Extension, contentDescription = null, tint = IntBlue, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("Integration Marketplace", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                            Text(
                                text = "Standardized connector framework • $connectedCount/${connectors.size} active",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(shape = RoundedCornerShape(8.dp), color = IntGreen.copy(alpha = 0.14f)) {
                        Text(
                            text = "$connectedCount Live",
                            fontWeight = FontWeight.Black,
                            color = IntGreen,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All (${connectors.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                    IntegrationCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.label, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                }
            }
        }

        // Connector Cards
        filtered.forEach { conn ->
            val badgeColor = when (conn.status) {
                IntegrationStatus.CONNECTED -> IntGreen
                IntegrationStatus.CONFIGURED -> IntBlue
                IntegrationStatus.ATTENTION -> IntAmber
                IntegrationStatus.AVAILABLE -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, if (conn.enabled) badgeColor.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().testTag("integration_card_${conn.id}")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(conn.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                                Surface(shape = RoundedCornerShape(6.dp), color = badgeColor.copy(alpha = 0.14f)) {
                                    Text(
                                        text = conn.status.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = badgeColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${conn.category.label} • ${conn.syncMode}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = conn.enabled,
                            enabled = hasAdminAccess,
                            onCheckedChange = { onToggleConnector(conn.id, it) }
                        )
                    }
                    Text(conn.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        conn.capabilities.forEach { cap ->
                            Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                                Text(
                                    text = cap,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "Health: ${conn.lastHealthMessage}${if (conn.endpointOrAccountLabel.isNotBlank()) " • ${conn.endpointOrAccountLabel}" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { onRunHealthCheck(conn.id) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 42.dp).testTag("integration_test_${conn.id}")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Test Health", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        if (hasAdminAccess) {
                            OutlinedButton(
                                onClick = { configuringConnector = conn },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 42.dp)
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Configure", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    configuringConnector?.let { conn ->
        var syncMode by remember(conn.id) { mutableStateOf(conn.syncMode) }
        var accountLabel by remember(conn.id) { mutableStateOf(conn.endpointOrAccountLabel) }
        AlertDialog(
            onDismissRequest = { configuringConnector = null },
            title = { Text("Configure ${conn.name}", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(conn.description, style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = syncMode,
                        onValueChange = { syncMode = it },
                        label = { Text("Sync Mode / Cadence") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = accountLabel,
                        onValueChange = { accountLabel = it },
                        label = { Text("Account / Mapping Label (No raw secrets)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateConnectorConfig(conn.id, syncMode, accountLabel)
                        configuringConnector = null
                    }
                ) { Text("Save & Connect", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { configuringConnector = null }) { Text("Cancel") }
            }
        )
    }
}
