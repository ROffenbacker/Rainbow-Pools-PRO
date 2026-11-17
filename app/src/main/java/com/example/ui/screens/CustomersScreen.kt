package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Note
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Water
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.filled.MoreVert
import com.example.data.model.Customer
import com.example.data.model.ServiceReport
import com.example.ui.MainViewModel
import com.example.ui.NavigationDestination
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomersScreen(
    viewModel: MainViewModel,
    onStartService: (Customer) -> Unit,
    hasAdminAccess: Boolean = true,
    modifier: Modifier = Modifier
) {
    val allCustomers by viewModel.visibleCustomers.collectAsState()
    val allReports by viewModel.visibleReports.collectAsState()
    val allTechnicians by viewModel.allTechnicians.collectAsState()
    val aiFleetAudit by viewModel.aiFleetAudit.collectAsState()
    val isAuditingFleet by viewModel.isAuditingFleet.collectAsState()
    var searchQuery by remember { mutableStateOf("") }
    var selectedDayFilter by remember { mutableStateOf("ALL") }

    var showAddDialog by remember { mutableStateOf(false) }
    var customerToEdit by remember { mutableStateOf<Customer?>(null) }
    var customerToDelete by remember { mutableStateOf<Customer?>(null) }
    var selectedProfileCustomer by remember { mutableStateOf<Customer?>(null) }
    val pendingEditCustomer by viewModel.pendingEditCustomer.collectAsState()

    androidx.compose.runtime.LaunchedEffect(pendingEditCustomer) {
        if (pendingEditCustomer != null) {
            customerToEdit = pendingEditCustomer
            viewModel.clearPendingEditCustomer()
        }
    }

    val daysOfWeek = listOf("ALL", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

    val filteredCustomers = allCustomers.filter { customer ->
        val matchesSearch = customer.name.contains(searchQuery, ignoreCase = true) ||
                customer.address.contains(searchQuery, ignoreCase = true) ||
                customer.notes.contains(searchQuery, ignoreCase = true) ||
                customer.phone.contains(searchQuery, ignoreCase = true)

        val matchesDay = selectedDayFilter == "ALL" || customer.serviceDayOfWeek.equals(selectedDayFilter, ignoreCase = true)

        matchesSearch && matchesDay
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                // Compact Search Bar (streamlined height, lightweight styling)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .testTag("customer_search_field")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp)
                    ) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = "Search",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp
                            ),
                            decorationBox = { innerTextField ->
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        "Search accounts, address, gate...",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    )
                                }
                                innerTextField()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Clear",
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Route Day Filters
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().testTag("customer_day_filter_row")
                ) {
                    items(daysOfWeek) { day ->
                        FilterChip(
                            selected = selectedDayFilter == day,
                            onClick = { selectedDayFilter = day },
                            label = { Text(day) },
                            modifier = Modifier.testTag("cust_filter_chip_$day")
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Pool Accounts (${filteredCustomers.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    if (hasAdminAccess) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.navigateTo(NavigationDestination.CUSTOMER_MANAGEMENT) },
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(34.dp).testTag("open_admin_customer_management_btn")
                            ) {
                                Icon(Icons.Default.ManageAccounts, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Admin CRM", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }

                            FilledTonalButton(
                                onClick = { viewModel.auditFleetWithAi() },
                                enabled = !isAuditingFleet,
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(34.dp).testTag("ai_fleet_audit_btn")
                            ) {
                                if (isAuditingFleet) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Auditing...", style = MaterialTheme.typography.labelSmall)
                                } else {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("AI Audit", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // AI Fleet Operations Audit Card
            if (aiFleetAudit != null) {
                item {
                    ElevatedCard(
                        modifier = Modifier.fillMaxWidth().testTag("ai_fleet_audit_card"),
                        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Gemini AI Fleet Chemistry Audit", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                }
                                IconButton(onClick = { viewModel.clearFleetAudit() }, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = "Close", modifier = Modifier.size(16.dp))
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = aiFleetAudit ?: "",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            if (filteredCustomers.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp).testTag("empty_customers_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudSync,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("No Pool Customers Found", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            if (hasAdminAccess) {
                                Text(
                                    "Did your app update or reset? Easily recover your backed up pool accounts below:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { viewModel.restoreAllDataFromCloud() },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier.weight(1f).height(44.dp).testTag("empty_restore_cloud_btn"),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("From Cloud", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                    }

                                    FilledTonalButton(
                                        onClick = { viewModel.restoreLocalAutoBackup() },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier.weight(1f).height(44.dp).testTag("empty_restore_backup_btn"),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Auto-Backup", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                OutlinedButton(
                                    onClick = { viewModel.resetToSampleData() },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier.fillMaxWidth().height(42.dp).testTag("empty_load_sample_btn"),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Restore Standard Sample Accounts & Routes", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            } else {
                                Text(
                                    "No matching pool stops found for this filter.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    }
                }
            } else {
                items(filteredCustomers, key = { it.id }) { customer ->
                    val customerReports = allReports.filter { it.customerId == customer.id }
                    CustomerManageCard(
                        customer = customer,
                        serviceReports = customerReports,
                        hasAdminAccess = hasAdminAccess,
                        onCardClick = { selectedProfileCustomer = customer },
                        onStartService = { onStartService(customer) },
                        onOpenPortal = { viewModel.openCustomerPortal(customer) },
                        onEdit = { customerToEdit = customer },
                        onDelete = { customerToDelete = customer },
                        onLogWaterChemistry = { viewModel.openWaterChemistryForCustomer(customer) },
                        onCreateInvoice = {
                            viewModel.createInvoice(
                                customerId = customer.id,
                                customerName = customer.name,
                                customerEmail = customer.email,
                                amount = customer.monthlyRate,
                                description = "Monthly Pool Maintenance & Chemical Service"
                            )
                        },
                        modifier = Modifier.testTag("customer_card_${customer.id}")
                    )
                }
            }
        }

        // Add Customer FAB (Admin only)
        if (hasAdminAccess) {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 16.dp, end = 16.dp)
                    .testTag("add_customer_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Customer")
            }
        }
    }

    // Add Customer Dialog
    if (hasAdminAccess && showAddDialog) {
        CustomerEditDialog(
            customer = null,
            title = "Add Rainbow Pools Customer",
            technicians = allTechnicians,
            onDismiss = { showAddDialog = false },
            onSave = { updated ->
                viewModel.createNewCustomer(
                    name = updated.name,
                    phone = updated.phone,
                    email = updated.email,
                    address = updated.address,
                    gallons = updated.poolGallons,
                    poolType = updated.poolType,
                    surfaceType = updated.surfaceType,
                    rate = updated.monthlyRate,
                    day = updated.serviceDayOfWeek,
                    gateCode = updated.gateCode,
                    petWarning = updated.petWarning,
                    notes = updated.notes,
                    assignedTech = updated.assignedTechnician,
                    equipmentNotes = updated.equipmentNotes
                )
                showAddDialog = false
            }
        )
    }

    // Edit Customer Dialog
    if (hasAdminAccess && customerToEdit != null) {
        CustomerEditDialog(
            customer = customerToEdit,
            title = "Edit Customer Account",
            technicians = allTechnicians,
            onDismiss = { customerToEdit = null },
            onSave = { updated ->
                viewModel.updateCustomer(updated)
                customerToEdit = null
            }
        )
    }

    // Delete Confirmation Dialog
    if (hasAdminAccess && customerToDelete != null) {
        val cust = customerToDelete!!
        AlertDialog(
            onDismissRequest = { customerToDelete = null },
            title = { Text("Delete Customer Record", fontWeight = FontWeight.Bold) },
            text = {
                Text("Are you sure you want to delete ${cust.name}? This will remove their service route stops and profile from the Rainbow Pools platform.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteCustomer(cust)
                        customerToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete Customer")
                }
            },
            dismissButton = {
                TextButton(onClick = { customerToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Customer Full Profile Dialog
    if (selectedProfileCustomer != null) {
        val selectedCustomer = selectedProfileCustomer!!
        CustomerProfileDialog(
            customer = selectedCustomer,
            serviceReports = allReports.filter { it.customerId == selectedCustomer.id },
            technicians = allTechnicians,
            hasAdminAccess = hasAdminAccess,
            onDismiss = { selectedProfileCustomer = null },
            onStartService = {
                val c = selectedCustomer
                selectedProfileCustomer = null
                onStartService(c)
            },
            onEdit = {
                customerToEdit = selectedCustomer
                selectedProfileCustomer = null
            },
            onOpenPortal = {
                val c = selectedCustomer
                selectedProfileCustomer = null
                viewModel.openCustomerPortal(c)
            },
            onAssignTechnician = { techName ->
                viewModel.assignTechnicianToCustomer(selectedCustomer.id, techName)
                selectedProfileCustomer = selectedCustomer.copy(assignedTechnician = techName)
            },
            onReassignDay = { newDay ->
                viewModel.reassignCustomerDay(selectedCustomer.id, newDay)
                selectedProfileCustomer = selectedCustomer.copy(serviceDayOfWeek = newDay)
            },
            onLogWaterChemistry = {
                val c = selectedCustomer
                selectedProfileCustomer = null
                viewModel.openWaterChemistryForCustomer(c)
            }
        )
    }
}

data class CustomerVisualTheme(
    val variantId: String,
    val primaryColor: Color,
    val secondaryColor: Color,
    val gradient: Brush,
    val cardTint: Color,
    val lightContainer: Color,
    val onContainer: Color,
    val accentBadgeBg: Color,
    val poolIcon: androidx.compose.ui.graphics.vector.ImageVector,
    val poolTypeLabel: String
)

fun getCustomerVisualTheme(customer: Customer): CustomerVisualTheme {
    return buildCustomerVisualTheme(
        keySeed = customer.id.ifBlank { "${customer.name}_${customer.address}" },
        poolType = customer.poolType,
        surfaceType = customer.surfaceType,
        poolGallons = customer.poolGallons
    )
}

fun buildCustomerVisualTheme(
    keySeed: String,
    poolType: String,
    surfaceType: String,
    poolGallons: Int
): CustomerVisualTheme {
    val labelAndIcon = when {
        poolType.contains("Salt", ignoreCase = true) -> Icons.Default.Water to "Saltwater"
        poolType.contains("Mineral", ignoreCase = true) -> Icons.Default.Spa to "Mineral"
        poolGallons >= 20000 -> Icons.Default.Pool to "Estate Pool"
        surfaceType.contains("Pebble", ignoreCase = true) -> Icons.Default.Waves to "Pebble"
        else -> Icons.Default.WaterDrop to "Chlorine"
    }

    // Deterministic per-customer palette index combined with pool specialty so adjacent cards pop cleanly
    val rawHash = kotlin.math.abs(keySeed.hashCode())
    val traitOffset = when {
        poolType.contains("Salt", ignoreCase = true) -> 0
        poolType.contains("Mineral", ignoreCase = true) -> 3
        poolGallons >= 20000 -> 2
        surfaceType.contains("Pebble", ignoreCase = true) -> 4
        else -> 1
    }
    val paletteIndex = (rawHash + traitOffset) % 6

    return when (paletteIndex) {
        0 -> CustomerVisualTheme(
            variantId = "ocean_cerulean",
            primaryColor = Color(0xFF016FB9),
            secondaryColor = Color(0xFF00B4D8),
            gradient = Brush.linearGradient(listOf(Color(0xFF01579B), Color(0xFF0288D1), Color(0xFF00ACC1))),
            cardTint = Color(0xFFF0F9FF),
            lightContainer = Color(0xFFD8F3FF),
            onContainer = Color(0xFF003B5C),
            accentBadgeBg = Color(0xFF00E5FF),
            poolIcon = labelAndIcon.first,
            poolTypeLabel = labelAndIcon.second
        )
        1 -> CustomerVisualTheme(
            variantId = "lagoon_teal",
            primaryColor = Color(0xFF00796B),
            secondaryColor = Color(0xFF26A69A),
            gradient = Brush.linearGradient(listOf(Color(0xFF004D40), Color(0xFF00796B), Color(0xFF0097A7))),
            cardTint = Color(0xFFEEFAF8),
            lightContainer = Color(0xFFD4F5F0),
            onContainer = Color(0xFF003D33),
            accentBadgeBg = Color(0xFF64FFDA),
            poolIcon = labelAndIcon.first,
            poolTypeLabel = labelAndIcon.second
        )
        2 -> CustomerVisualTheme(
            variantId = "royal_sapphire",
            primaryColor = Color(0xFF1546A0),
            secondaryColor = Color(0xFF2979FF),
            gradient = Brush.linearGradient(listOf(Color(0xFF0B2562), Color(0xFF1546A0), Color(0xFF0277BD))),
            cardTint = Color(0xFFF1F5FF),
            lightContainer = Color(0xFFDDE7FF),
            onContainer = Color(0xFF0A2463),
            accentBadgeBg = Color(0xFF82B1FF),
            poolIcon = labelAndIcon.first,
            poolTypeLabel = labelAndIcon.second
        )
        3 -> CustomerVisualTheme(
            variantId = "tropical_cyan",
            primaryColor = Color(0xFF00838F),
            secondaryColor = Color(0xFF00ACC1),
            gradient = Brush.linearGradient(listOf(Color(0xFF006064), Color(0xFF00838F), Color(0xFF00B8D4))),
            cardTint = Color(0xFFEDFAFC),
            lightContainer = Color(0xFFCFF4FA),
            onContainer = Color(0xFF00474F),
            accentBadgeBg = Color(0xFF18FFFF),
            poolIcon = labelAndIcon.first,
            poolTypeLabel = labelAndIcon.second
        )
        4 -> CustomerVisualTheme(
            variantId = "reef_indigo",
            primaryColor = Color(0xFF283593),
            secondaryColor = Color(0xFF0288D1),
            gradient = Brush.linearGradient(listOf(Color(0xFF1A237E), Color(0xFF283593), Color(0xFF0288D1))),
            cardTint = Color(0xFFF2F3FF),
            lightContainer = Color(0xFFE0E4FF),
            onContainer = Color(0xFF1A237E),
            accentBadgeBg = Color(0xFF8C9EFF),
            poolIcon = labelAndIcon.first,
            poolTypeLabel = labelAndIcon.second
        )
        else -> CustomerVisualTheme(
            variantId = "coastal_cobalt",
            primaryColor = Color(0xFF026AA7),
            secondaryColor = Color(0xFF00897B),
            gradient = Brush.linearGradient(listOf(Color(0xFF014474), Color(0xFF026AA7), Color(0xFF00897B))),
            cardTint = Color(0xFFEFF8FC),
            lightContainer = Color(0xFFD7EEFA),
            onContainer = Color(0xFF003657),
            accentBadgeBg = Color(0xFF4FC3F7),
            poolIcon = labelAndIcon.first,
            poolTypeLabel = labelAndIcon.second
        )
    }
}

fun getCustomerInitials(name: String): String {
    val parts = name.trim().split(" ").filter { it.isNotBlank() }
    return when {
        parts.size >= 2 -> "${parts[0].first().uppercase()}${parts[1].first().uppercase()}"
        parts.isNotEmpty() -> parts[0].take(2).uppercase()
        else -> "RP"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerManageCard(
    customer: Customer,
    serviceReports: List<ServiceReport>,
    hasAdminAccess: Boolean = true,
    onCardClick: () -> Unit = {},
    onStartService: () -> Unit,
    onOpenPortal: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onLogWaterChemistry: () -> Unit = {},
    onCreateInvoice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val theme = remember(customer.id, customer.name, customer.poolType, customer.surfaceType, customer.poolGallons) {
        getCustomerVisualTheme(customer)
    }
    val initials = getCustomerInitials(customer.name)
    var expanded by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }

    val dateFormat = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        border = BorderStroke(2.dp, theme.primaryColor.copy(alpha = 0.7f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("customer_card_${customer.id}")
    ) {
        Column(
            modifier = Modifier.background(
                Brush.verticalGradient(
                    listOf(
                        theme.cardTint,
                        MaterialTheme.colorScheme.surface
                    )
                )
            )
        ) {
            // Signature Jewel-Toned Aquatic Gradient Header Band
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(theme.gradient)
                    .clickable { onCardClick() }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Double-ringed Customer Initials Crest
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.2f),
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f)),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = initials,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Black,
                                color = Color.White
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = customer.name,
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = "View Profile",
                                tint = Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.size(15.dp)
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.88f),
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = customer.address,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                                color = Color.White.copy(alpha = 0.92f),
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Column(horizontalAlignment = Alignment.End) {
                        if (hasAdminAccess) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White.copy(alpha = 0.94f)
                            ) {
                                Text(
                                    text = "$${customer.monthlyRate.toInt()}/mo",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Black,
                                    color = Color(0xFF1B5E20),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Black.copy(alpha = 0.24f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = theme.poolIcon,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${theme.poolTypeLabel} • ${customer.poolGallons / 1000}k",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            Column(modifier = Modifier.padding(12.dp)) {
                // Elevated Inner Technical Spec Strip
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, theme.primaryColor.copy(alpha = 0.24f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Route & Stop Chip
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = theme.lightContainer
                        ) {
                            Text(
                                text = "${customer.serviceDayOfWeek.take(3)} • Stop #${customer.stopOrder}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                fontWeight = FontWeight.ExtraBold,
                                color = theme.onContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }

                        // Surface Type Chip
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
                        ) {
                            Text(
                                text = "${customer.surfaceType} • ${"%,d".format(customer.poolGallons)} gal",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }

                        // Gate Code Pill
                        if (customer.gateCode.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = Color(0xFFFEF3C7),
                                border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Key,
                                        contentDescription = null,
                                        tint = Color(0xFFB45309),
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = customer.gateCode,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF92400E),
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Assigned Tech Badge
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = theme.cardTint,
                            border = BorderStroke(1.dp, theme.primaryColor.copy(alpha = 0.3f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Badge,
                                    contentDescription = null,
                                    tint = theme.primaryColor,
                                    modifier = Modifier.size(11.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = customer.assignedTechnician.split(" ").firstOrNull() ?: "Tech",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = theme.primaryColor
                                )
                            }
                        }
                    }
                }

                // Pet Warning Alert Box
                if (customer.petWarning.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFFFF3E0),
                        border = BorderStroke(1.dp, Color(0xFFFF9800).copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Pets,
                                contentDescription = "Pet Warning",
                                tint = Color(0xFFE65100),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = customer.petWarning,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFBF360C),
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Tactile Action Bar (>= 48dp touch height on primary buttons)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onStartService,
                        colors = ButtonDefaults.buttonColors(containerColor = theme.primaryColor),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp)
                            .testTag("service_customer_button_${customer.id}"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Assignment,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Service Pool",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    FilledTonalButton(
                        onClick = onCardClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("view_profile_btn_${customer.id}"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Profile",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    // Quick Call Button
                    IconButton(
                        onClick = {
                            val callIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${customer.phone}"))
                            context.startActivity(callIntent)
                        },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Phone,
                            contentDescription = "Call Customer",
                            tint = theme.primaryColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (hasAdminAccess) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.size(44.dp).testTag("edit_customer_button_${customer.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Edit Customer",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onLogWaterChemistry,
                        modifier = Modifier.size(44.dp).testTag("water_chemistry_customer_btn_${customer.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.WaterDrop,
                            contentDescription = "Log Water Chemistry",
                            tint = Color(0xFF0288D1),
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (hasAdminAccess) {
                        IconButton(
                            onClick = onCreateInvoice,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Paid,
                                contentDescription = "Create Invoice",
                                tint = Color(0xFF2E7D32),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.size(44.dp).testTag("delete_customer_button_${customer.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete Customer",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = expanded) {
                    Column(modifier = Modifier.padding(top = 10.dp)) {
                        Text(
                            text = "Equipment: ${customer.equipmentNotes}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedButton(
                            onClick = { showHistory = !showHistory },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .testTag("toggle_history_button_${customer.id}"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (showHistory) "Hide Visit History" else "View Visit History (${serviceReports.size} visits)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        // Service History Timeline
                        AnimatedVisibility(visible = showHistory) {
                            Column(modifier = Modifier.padding(top = 10.dp)) {
                                Text(
                                    text = "Service Report History (${serviceReports.size} visits)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )

                                if (serviceReports.isEmpty()) {
                                    Text(
                                        text = "No past service reports recorded yet for this pool.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    )
                                } else {
                                    serviceReports.take(3).forEach { rep ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = dateFormat.format(Date(rep.serviceTimestamp)),
                                                        fontWeight = FontWeight.Bold,
                                                        style = MaterialTheme.typography.bodyMedium
                                                    )
                                                    Text(
                                                        text = rep.waterClarity,
                                                        color = Color(0xFF2E7D32),
                                                        fontWeight = FontWeight.Bold,
                                                        style = MaterialTheme.typography.bodySmall
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = "FC: ${rep.freeChlorine} ppm • pH: ${rep.pH} • TA: ${rep.totalAlkalinity} ppm • PSI: ${rep.filterPressurePsi}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (rep.technicianNotes.isNotBlank()) {
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Text(
                                                        text = "\"${rep.technicianNotes}\"",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expanded = !expanded }
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (expanded) "Hide details & history" else "View equipment & history",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerEditDialog(
    customer: Customer?,
    title: String,
    technicians: List<com.example.data.model.Technician> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (Customer) -> Unit
) {
    var name by remember { mutableStateOf(customer?.name ?: "") }
    var phone by remember { mutableStateOf(customer?.phone ?: "") }
    var email by remember { mutableStateOf(customer?.email ?: "") }
    var address by remember { mutableStateOf(customer?.address ?: "") }
    var notes by remember { mutableStateOf(customer?.notes ?: "") }
    var gallonsText by remember { mutableStateOf((customer?.poolGallons ?: 15000).toString()) }
    var poolType by remember { mutableStateOf(customer?.poolType ?: "Chlorine") }
    var surfaceType by remember { mutableStateOf(customer?.surfaceType ?: "Plaster") }
    var equipmentNotes by remember { mutableStateOf(customer?.equipmentNotes ?: "Hayward pump, Cartridge filter") }
    var rateText by remember { mutableStateOf((customer?.monthlyRate ?: 165.0).toString()) }
    var day by remember { mutableStateOf(customer?.serviceDayOfWeek ?: "Monday") }
    var assignedTech by remember { mutableStateOf(customer?.assignedTechnician ?: "Robert Offenbacker") }
    var gateCode by remember { mutableStateOf(customer?.gateCode ?: "") }
    var petWarning by remember { mutableStateOf(customer?.petWarning ?: "") }

    val days = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    val poolTypes = listOf("Chlorine", "Saltwater", "Mineral")
    val surfaceTypes = listOf("Plaster", "Pebble", "Fiberglass", "Vinyl")

    var dayExpanded by remember { mutableStateOf(false) }
    var poolTypeExpanded by remember { mutableStateOf(false) }
    var surfaceExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Customer Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("cust_input_name")
                    )
                }
                item {
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("Service Address *") },
                        modifier = Modifier.fillMaxWidth().testTag("cust_input_address")
                    )
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text("Phone Number") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.weight(1f).testTag("cust_input_phone")
                        )
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("Email") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier.weight(1f).testTag("cust_input_email")
                        )
                    }
                }
                item {
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Customer Notes & Instructions") },
                        placeholder = { Text("e.g. Leave hose wrapped, knock before entry") },
                        modifier = Modifier.fillMaxWidth().testTag("cust_input_notes")
                    )
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = gallonsText,
                            onValueChange = { gallonsText = it },
                            label = { Text("Pool Gallons") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f).testTag("cust_input_gallons")
                        )
                        OutlinedTextField(
                            value = rateText,
                            onValueChange = { rateText = it },
                            label = { Text("Rate ($/mo)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f).testTag("cust_input_rate")
                        )
                    }
                }
                item {
                    // Day Picker
                    ExposedDropdownMenuBox(
                        expanded = dayExpanded,
                        onExpandedChange = { dayExpanded = !dayExpanded }
                    ) {
                        OutlinedTextField(
                            value = day,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Service Route Day") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dayExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth().testTag("cust_input_day")
                        )
                        ExposedDropdownMenu(
                            expanded = dayExpanded,
                            onDismissRequest = { dayExpanded = false }
                        ) {
                            days.forEach { d ->
                                DropdownMenuItem(
                                    text = { Text(d) },
                                    onClick = {
                                        day = d
                                        dayExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                item {
                    // Pool Type
                    ExposedDropdownMenuBox(
                        expanded = poolTypeExpanded,
                        onExpandedChange = { poolTypeExpanded = !poolTypeExpanded }
                    ) {
                        OutlinedTextField(
                            value = poolType,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Pool System") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = poolTypeExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = poolTypeExpanded,
                            onDismissRequest = { poolTypeExpanded = false }
                        ) {
                            poolTypes.forEach { pt ->
                                DropdownMenuItem(
                                    text = { Text(pt) },
                                    onClick = {
                                        poolType = pt
                                        poolTypeExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                item {
                    // Surface Type
                    ExposedDropdownMenuBox(
                        expanded = surfaceExpanded,
                        onExpandedChange = { surfaceExpanded = !surfaceExpanded }
                    ) {
                        OutlinedTextField(
                            value = surfaceType,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Pool Surface Type") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = surfaceExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth().testTag("cust_input_surface")
                        )
                        ExposedDropdownMenu(
                            expanded = surfaceExpanded,
                            onDismissRequest = { surfaceExpanded = false }
                        ) {
                            surfaceTypes.forEach { st ->
                                DropdownMenuItem(
                                    text = { Text(st) },
                                    onClick = {
                                        surfaceType = st
                                        surfaceExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                item {
                    // Assigned Technician
                    var techPickerExpanded by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(
                        expanded = techPickerExpanded,
                        onExpandedChange = { techPickerExpanded = !techPickerExpanded }
                    ) {
                        OutlinedTextField(
                            value = assignedTech,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Assigned Field Technician") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = techPickerExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth().testTag("cust_input_tech")
                        )
                        ExposedDropdownMenu(
                            expanded = techPickerExpanded,
                            onDismissRequest = { techPickerExpanded = false }
                        ) {
                            technicians.forEach { tech ->
                                DropdownMenuItem(
                                    text = { Text("${tech.name} (${tech.truckNumber})") },
                                    onClick = {
                                        assignedTech = tech.name
                                        techPickerExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = equipmentNotes,
                        onValueChange = { equipmentNotes = it },
                        label = { Text("Equipment Specs (Pump, Filter, Salt Cell)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = gateCode,
                        onValueChange = { gateCode = it },
                        label = { Text("Gate Access / Code") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = petWarning,
                        onValueChange = { petWarning = it },
                        label = { Text("Pet Warnings") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val gallons = gallonsText.toIntOrNull() ?: 15000
                    val rate = rateText.toDoubleOrNull() ?: 165.0
                    val updated = (customer ?: Customer(
                        id = "cust_${System.currentTimeMillis()}",
                        name = name,
                        phone = phone,
                        email = email,
                        address = address,
                        latitude = 27.9897 + (Math.random() - 0.5) * 0.06,
                        longitude = -82.2789 + (Math.random() - 0.5) * 0.06
                    )).copy(
                        name = name,
                        phone = phone,
                        email = email,
                        address = address,
                        notes = notes,
                        poolGallons = gallons,
                        poolType = poolType,
                        surfaceType = surfaceType,
                        equipmentNotes = equipmentNotes,
                        monthlyRate = rate,
                        serviceDayOfWeek = day,
                        assignedTechnician = assignedTech,
                        gateCode = gateCode,
                        petWarning = petWarning
                    )
                    onSave(updated)
                },
                enabled = name.isNotBlank() && address.isNotBlank(),
                modifier = Modifier.testTag("save_customer_submit_btn")
            ) {
                Text("Save Account")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerProfileDialog(
    customer: Customer,
    serviceReports: List<ServiceReport>,
    technicians: List<com.example.data.model.Technician>,
    onDismiss: () -> Unit,
    onStartService: () -> Unit,
    onEdit: () -> Unit,
    onOpenPortal: () -> Unit,
    onAssignTechnician: (String) -> Unit,
    onReassignDay: (String) -> Unit,
    onLogWaterChemistry: () -> Unit = {},
    hasAdminAccess: Boolean = true
) {
    val context = LocalContext.current
    var techDropdownExpanded by remember { mutableStateOf(false) }
    var dayDropdownExpanded by remember { mutableStateOf(false) }
    val daysOfWeek = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    val dateFormat = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault())

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.88f)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Pinned Header
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = customer.name,
                                style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Rainbow Pools Account Profile",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        if (hasAdminAccess) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("profile_rate_badge")
                            ) {
                                Text(
                                    text = "$${customer.monthlyRate.toInt()}/mo",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Scrollable Content
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Quick Action Bar
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onStartService,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.weight(1.1f).height(44.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Assignment, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Service", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false)
                            }
                            FilledTonalButton(
                                onClick = {
                                    val callIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${customer.phone}"))
                                    context.startActivity(callIntent)
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.weight(0.95f).height(44.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Call", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false)
                            }
                            if (hasAdminAccess) {
                                OutlinedButton(
                                    onClick = onEdit,
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    modifier = Modifier.weight(0.95f).height(44.dp).testTag("profile_edit_btn"),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Edit", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }

                    item {
                        FilledTonalButton(
                            onClick = onLogWaterChemistry,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("dialog_water_chemistry_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.WaterDrop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Log Water Chemistry (pH, Chlorine, Alkalinity)",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                // Service Address & Navigation
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "Service Location",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = customer.address,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Contact: ${customer.phone} • ${customer.email}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    val uri = Uri.parse("google.navigation:q=${customer.latitude},${customer.longitude}")
                                    val mapIntent = Intent(Intent.ACTION_VIEW, uri)
                                    mapIntent.setPackage("com.google.android.apps.maps")
                                    try {
                                        context.startActivity(mapIntent)
                                    } catch (e: Exception) {
                                        val fallback = Uri.parse("geo:${customer.latitude},${customer.longitude}?q=${Uri.encode(customer.address)}")
                                        context.startActivity(Intent(Intent.ACTION_VIEW, fallback))
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(38.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Navigate to Pool in Google Maps", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                // Gate Code & Alerts (Prominent Box)
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (customer.gateCode.isNotBlank()) Color(0xFFFFF9C4) else MaterialTheme.colorScheme.surfaceVariant
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Key,
                                    contentDescription = null,
                                    tint = if (customer.gateCode.isNotBlank()) Color(0xFFF57F17) else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Gate & Backyard Access",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (customer.gateCode.isNotBlank()) Color(0xFFE65100) else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (customer.gateCode.isNotBlank()) "Gate Code: ${customer.gateCode}" else "No gate code registered (standard latch access)",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (customer.gateCode.isNotBlank()) Color(0xFF212121) else MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (customer.petWarning.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                    color = Color(0xFFFFEBEE),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Pets, contentDescription = null, tint = Color(0xFFC62828), modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Pet Alert: ${customer.petWarning}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFC62828)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Pool Specifications & System
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "Pool Specifications & System",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Pool Volume:", style = MaterialTheme.typography.bodyMedium)
                                Text("${"%,d".format(customer.poolGallons)} Gallons", fontWeight = FontWeight.Bold)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Sanitation System:", style = MaterialTheme.typography.bodyMedium)
                                Text(customer.poolType, fontWeight = FontWeight.Bold)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Interior Surface:", style = MaterialTheme.typography.bodyMedium)
                                Text(customer.surfaceType, fontWeight = FontWeight.Bold)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Equipment Specs:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = customer.equipmentNotes.ifBlank { "Standard pump and cartridge filter" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // Assigned Route & Technician Management (Admin only)
                if (hasAdminAccess) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("profile_admin_assignment_card")
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "Technician & Route Assignment",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(8.dp))

                                // Assigned Technician Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Assigned Tech:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = customer.assignedTechnician.ifBlank { "Robert Offenbacker" },
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    ExposedDropdownMenuBox(
                                        expanded = techDropdownExpanded,
                                        onExpandedChange = { techDropdownExpanded = !techDropdownExpanded }
                                    ) {
                                        OutlinedButton(
                                            onClick = { techDropdownExpanded = true },
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                            modifier = Modifier.height(38.dp).menuAnchor()
                                        ) {
                                            Text("Reassign", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                                        }
                                        ExposedDropdownMenu(
                                            expanded = techDropdownExpanded,
                                            onDismissRequest = { techDropdownExpanded = false }
                                        ) {
                                            technicians.forEach { tech ->
                                                DropdownMenuItem(
                                                    text = { Text("${tech.name} (${tech.truckNumber})") },
                                                    onClick = {
                                                        onAssignTechnician(tech.name)
                                                        techDropdownExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                // Service Route Day Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Route Day:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = "${customer.serviceDayOfWeek} Route (Stop #${customer.stopOrder})",
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    ExposedDropdownMenuBox(
                                        expanded = dayDropdownExpanded,
                                        onExpandedChange = { dayDropdownExpanded = !dayDropdownExpanded }
                                    ) {
                                        OutlinedButton(
                                            onClick = { dayDropdownExpanded = true },
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                            modifier = Modifier.height(38.dp).menuAnchor()
                                        ) {
                                            Text("Change Day", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                                        }
                                        ExposedDropdownMenu(
                                            expanded = dayDropdownExpanded,
                                            onDismissRequest = { dayDropdownExpanded = false }
                                        ) {
                                            daysOfWeek.forEach { day ->
                                                DropdownMenuItem(
                                                    text = { Text(day) },
                                                    onClick = {
                                                        onReassignDay(day)
                                                        dayDropdownExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Customer Notes
                if (customer.notes.isNotBlank()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Customer Notes & Directives", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(customer.notes, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }

                // Recent Service Visit History
                item {
                    Text(
                        text = "Recent Service Reports (${serviceReports.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (serviceReports.isEmpty()) {
                    item {
                        Text(
                            text = "No service visits recorded yet for this pool account.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(serviceReports.take(5)) { report ->
                        Card(
                            shape = RoundedCornerShape(8.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = dateFormat.format(Date(report.serviceTimestamp)),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = report.technicianName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Cl: ${report.freeChlorine} ppm • pH: ${report.pH} • Alk: ${report.totalAlkalinity} ppm • Filter: ${report.filterPressurePsi} PSI",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                }

                // Sticky, Pinned Bottom Action Bar (Service Pool button is permanently visible & never cut off)
                Surface(
                    tonalElevation = 8.dp,
                    shadowElevation = 8.dp,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Close", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }

                        Button(
                            onClick = onStartService,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1.5f)
                                .height(48.dp)
                                .testTag("dialog_service_pool_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Assignment, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Service Pool", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}
