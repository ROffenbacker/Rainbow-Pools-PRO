package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbIncandescent
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.Customer
import com.example.data.model.EquipmentCategory
import com.example.data.model.PoolEquipment
import com.example.util.EquipmentDataPlateScanResult
import com.example.util.EquipmentProfileEngine
import com.example.util.EquipmentReminderType
import com.example.util.WarrantyStatusLevel

/**
 * Digital Pool Equipment Profiles section embedded inside CustomerProfileDialog.
 * Gives both field technicians and administrators instant access to every piece of pool hardware,
 * AI camera data-plate scanning, equipment age, warranty expiration reminders, visual photo history,
 * replacement parts, and preventive maintenance logs.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerEquipmentProfilesSection(
    customer: Customer,
    equipmentList: List<PoolEquipment>,
    currentTechnicianName: String,
    hasAdminAccess: Boolean,
    onSaveEquipment: (PoolEquipment) -> Unit,
    onDeleteEquipment: (PoolEquipment) -> Unit,
    onScanDataPlate: suspend (Bitmap) -> Result<EquipmentDataPlateScanResult>,
    linkedWorkOrders: List<com.example.data.model.WorkOrder> = emptyList(),
    onCreateWorkOrderForEquipment: ((PoolEquipment, String) -> Unit)? = null,
    onBuildEstimateForEquipment: ((PoolEquipment) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var autoLaunchCameraOnAdd by remember { mutableStateOf(false) }
    var editingEquipment by remember { mutableStateOf<PoolEquipment?>(null) }
    var inspectingEquipmentId by remember { mutableStateOf<String?>(null) }

    val hardwareOnly = remember(equipmentList) {
        equipmentList.filterNot { EquipmentCategory.isSitePhotoRecord(it) }
    }

    val inspectingEquipment = remember(hardwareOnly, inspectingEquipmentId) {
        hardwareOnly.firstOrNull { it.id == inspectingEquipmentId }
    }

    val reminders = remember(hardwareOnly, customer.name) {
        EquipmentProfileEngine.evaluateRemindersForEquipment(
            equipmentList = hardwareOnly,
            customerNamesById = mapOf(customer.id to customer.name)
        )
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("customer_equipment_profiles_section")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Build,
                            contentDescription = "Pool equipment profiles",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Digital Pool Equipment Profile",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (hardwareOnly.isEmpty()) {
                            "Track pumps, filters, heaters, parts & warranties"
                        } else {
                            "${hardwareOnly.size} system asset${if (hardwareOnly.size == 1) "" else "s"} tracked • AI data-plate ready"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "${equipmentList.size} Assets",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            // Automatic Warranty & Preventive Maintenance Reminders Banner
            if (reminders.isNotEmpty()) {
                val hasUrgent = reminders.any { it.isUrgent || it.type == EquipmentReminderType.WARRANTY_EXPIRED }
                val alertColor = if (hasUrgent) Color(0xFFB45309) else MaterialTheme.colorScheme.primary
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = alertColor.copy(alpha = 0.11f),
                    border = BorderStroke(1.dp, alertColor.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("equipment_reminders_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = "Automatic equipment reminder",
                                tint = alertColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Automatic Reminders (${reminders.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = alertColor
                            )
                        }
                        reminders.take(3).forEach { alert ->
                            Text(
                                text = "• ${alert.equipmentTitle}: ${alert.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 1-Tap AI Camera Scan & Manual Add Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        autoLaunchCameraOnAdd = true
                        editingEquipment = null
                        showAddDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1.25f)
                        .heightIn(min = 48.dp)
                        .testTag("equipment_ai_scan_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "AI Scan Plate",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FilledTonalButton(
                    onClick = {
                        autoLaunchCameraOnAdd = false
                        editingEquipment = null
                        showAddDialog = true
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("equipment_add_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Add Item",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Equipment Cards or Empty State
            if (hardwareOnly.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "No pool equipment logged yet",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Tap AI Scan Plate to photograph a pump, filter, heater, or salt cell data plate. Gemini AI will extract manufacturer, model, serial number, voltage, and common replacement parts for your confirmation.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    hardwareOnly.forEach { eq ->
                        EquipmentAssetRowCard(
                            equipment = eq,
                            onClick = { inspectingEquipmentId = eq.id }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddEditEquipmentDialog(
            customerId = customer.id,
            existingEquipment = editingEquipment,
            autoLaunchCameraScan = autoLaunchCameraOnAdd,
            onDismiss = {
                showAddDialog = false
                editingEquipment = null
                autoLaunchCameraOnAdd = false
            },
            onSave = { saved ->
                onSaveEquipment(saved)
                showAddDialog = false
                editingEquipment = null
                autoLaunchCameraOnAdd = false
            },
            onScanDataPlate = onScanDataPlate
        )
    }

    inspectingEquipment?.let { eq ->
        val equipmentOrders = remember(linkedWorkOrders, eq.id) {
            linkedWorkOrders.filter { it.equipmentId == eq.id }
        }
        EquipmentDetailDialog(
            equipment = eq,
            currentTechnicianName = currentTechnicianName,
            hasAdminAccess = hasAdminAccess,
            linkedWorkOrders = equipmentOrders,
            onCreateWorkOrder = onCreateWorkOrderForEquipment?.let { callback ->
                { notes -> callback(eq, notes) }
            },
            onBuildEstimate = onBuildEstimateForEquipment?.let { callback ->
                {
                    inspectingEquipmentId = null
                    callback(eq)
                }
            },
            onDismiss = { inspectingEquipmentId = null },
            onSaveUpdated = { updated -> onSaveEquipment(updated) },
            onEditFullRecord = {
                inspectingEquipmentId = null
                editingEquipment = eq
                autoLaunchCameraOnAdd = false
                showAddDialog = true
            },
            onDelete = {
                inspectingEquipmentId = null
                onDeleteEquipment(eq)
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EquipmentAssetRowCard(
    equipment: PoolEquipment,
    onClick: () -> Unit
) {
    val age = remember(equipment.installDateMillis) {
        EquipmentProfileEngine.calculateEquipmentAge(equipment.installDateMillis)
    }
    val warranty = remember(equipment.warrantyExpirationMillis) {
        EquipmentProfileEngine.evaluateWarrantyStatus(equipment.warrantyExpirationMillis)
    }
    val photos = remember(equipment.photoUrisJson) {
        EquipmentProfileEngine.parsePhotos(equipment.photoUrisJson)
    }
    val parts = remember(equipment.replacementPartsJson) {
        EquipmentProfileEngine.parseReplacementParts(equipment.replacementPartsJson)
    }
    val logs = remember(equipment.maintenanceHistoryJson) {
        EquipmentProfileEngine.parseMaintenanceHistory(equipment.maintenanceHistoryJson)
    }

    val warrantyColor = when (warranty.level) {
        WarrantyStatusLevel.ACTIVE -> Color(0xFF15803D)
        WarrantyStatusLevel.EXPIRING_SOON -> Color(0xFFD97706)
        WarrantyStatusLevel.EXPIRED -> MaterialTheme.colorScheme.error
        WarrantyStatusLevel.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("equipment_card_${equipment.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Thumbnail or Category Icon
                val firstPhoto = photos.firstOrNull()
                if (firstPhoto != null) {
                    AsyncImage(
                        model = firstPhoto.uri,
                        contentDescription = "${equipment.category} photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = equipmentCategoryIcon(equipment.category),
                                contentDescription = equipment.category,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = EquipmentProfileEngine.formatDisplayTitle(equipment),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (equipment.aiScannedDataPlate) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = "AI Scanned",
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Text(
                                        text = "AI",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                        }
                    }

                    val specsLine = listOfNotNull(
                        equipment.serialNumber.takeIf { it.isNotBlank() }?.let { "S/N: $it" },
                        equipment.voltage.takeIf { it.isNotBlank() },
                        equipment.horsepowerOrCapacity.takeIf { it.isNotBlank() }
                    ).joinToString(" • ")

                    if (specsLine.isNotEmpty()) {
                        Text(
                            text = specsLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = "Open equipment details",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Status Chips Row (Age, Warranty, Photos, Parts, Logs)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (age != null) {
                    EquipmentMiniPill(
                        text = age.formattedAge,
                        tint = if (age.isAgingAsset) Color(0xFFD97706) else MaterialTheme.colorScheme.onSurfaceVariant,
                        bg = if (age.isAgingAsset) Color(0xFFD97706).copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant
                    )
                }
                if (warranty.level != WarrantyStatusLevel.UNKNOWN) {
                    EquipmentMiniPill(
                        text = warranty.statusLabel,
                        tint = warrantyColor,
                        bg = warrantyColor.copy(alpha = 0.12f),
                        icon = if (warranty.level == WarrantyStatusLevel.ACTIVE) Icons.Default.VerifiedUser else Icons.Default.Warning
                    )
                }
                if (parts.isNotEmpty()) {
                    EquipmentMiniPill(
                        text = "${parts.size} part${if (parts.size == 1) "" else "s"}",
                        tint = MaterialTheme.colorScheme.primary,
                        bg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    )
                }
                if (logs.isNotEmpty()) {
                    EquipmentMiniPill(
                        text = "${logs.size} maint log${if (logs.size == 1) "" else "s"}",
                        tint = MaterialTheme.colorScheme.secondary,
                        bg = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        icon = Icons.Default.History
                    )
                }
                if (photos.isNotEmpty()) {
                    EquipmentMiniPill(
                        text = "${photos.size} photo${if (photos.size == 1) "" else "s"}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        bg = MaterialTheme.colorScheme.surfaceVariant,
                        icon = Icons.Default.PhotoLibrary
                    )
                }
            }
        }
    }
}

@Composable
internal fun EquipmentMiniPill(
    text: String,
    tint: Color,
    bg: Color,
    icon: ImageVector? = null
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(12.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                fontWeight = FontWeight.SemiBold,
                color = tint
            )
        }
    }
}

internal fun equipmentCategoryIcon(category: String): ImageVector = when (category) {
    EquipmentCategory.PUMP -> Icons.Default.Settings
    EquipmentCategory.FILTER -> Icons.Default.FilterAlt
    EquipmentCategory.HEATER -> Icons.Default.LocalFireDepartment
    EquipmentCategory.SALT_CHLORINATOR -> Icons.Default.WaterDrop
    EquipmentCategory.AUTOMATION -> Icons.Default.Memory
    EquipmentCategory.LIGHTING -> Icons.Default.WbIncandescent
    EquipmentCategory.CHEMICAL_FEEDER -> Icons.Default.ElectricBolt
    else -> Icons.Default.Build
}
