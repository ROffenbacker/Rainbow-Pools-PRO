package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Note
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.unit.dp
import com.example.data.model.Customer
import com.example.data.model.ServiceReport
import com.example.ui.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomersScreen(
    viewModel: MainViewModel,
    onStartService: (Customer) -> Unit,
    modifier: Modifier = Modifier
) {
    val allCustomers by viewModel.allCustomers.collectAsState()
    val allReports by viewModel.allReports.collectAsState()
    var searchQuery by remember { mutableStateOf("") }
    var selectedDayFilter by remember { mutableStateOf("ALL") }

    var showAddDialog by remember { mutableStateOf(false) }
    var customerToEdit by remember { mutableStateOf<Customer?>(null) }
    var customerToDelete by remember { mutableStateOf<Customer?>(null) }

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
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
                // Search Field
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search customer name, address, notes, phone...") },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = "Search")
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("customer_search_field")
                )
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
                }
            }

            if (filteredCustomers.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("No pool customers found", fontWeight = FontWeight.Bold)
                            Text(
                                "Tap the + button below to add your first Rainbow Pools customer account.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredCustomers, key = { it.id }) { customer ->
                    val customerReports = allReports.filter { it.customerId == customer.id }
                    CustomerManageCard(
                        customer = customer,
                        serviceReports = customerReports,
                        onStartService = { onStartService(customer) },
                        onOpenPortal = { viewModel.openCustomerPortal(customer) },
                        onEdit = { customerToEdit = customer },
                        onDelete = { customerToDelete = customer },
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

            item {
                Spacer(modifier = Modifier.height(88.dp))
            }
        }

        // Add Customer FAB
        FloatingActionButton(
            onClick = { showAddDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 80.dp, end = 20.dp)
                .testTag("add_customer_fab")
        ) {
            Icon(Icons.Default.Add, contentDescription = "Add Customer")
        }
    }

    // Add Customer Dialog
    if (showAddDialog) {
        CustomerEditDialog(
            customer = null,
            title = "Add Rainbow Pools Customer",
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
                    notes = updated.notes
                )
                showAddDialog = false
            }
        )
    }

    // Edit Customer Dialog
    if (customerToEdit != null) {
        CustomerEditDialog(
            customer = customerToEdit,
            title = "Edit Customer Account",
            onDismiss = { customerToEdit = null },
            onSave = { updated ->
                viewModel.updateCustomer(updated)
                customerToEdit = null
            }
        )
    }

    // Delete Confirmation Dialog
    if (customerToDelete != null) {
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
}

@Composable
fun CustomerManageCard(
    customer: Customer,
    serviceReports: List<ServiceReport>,
    onStartService: () -> Unit,
    onOpenPortal: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onCreateInvoice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }

    val dateFormat = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = customer.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = customer.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${customer.phone} • ${customer.email}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "$${customer.monthlyRate.toInt()}/mo",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Specs badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "${customer.poolType} • %,d gal".format(customer.poolGallons),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = "${customer.surfaceType} • ${customer.serviceDayOfWeek}s",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }

            // Customer notes (if present)
            if (customer.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Note, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = customer.notes,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Gate / pet warnings
            if (customer.gateCode.isNotBlank() || customer.petWarning.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (customer.gateCode.isNotBlank()) {
                        Text(
                            text = "Gate: ${customer.gateCode}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (customer.petWarning.isNotBlank()) {
                        Text(
                            text = "Alert: ${customer.petWarning}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFD84315),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Primary Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Customer Portal Button
                FilledTonalButton(
                    onClick = onOpenPortal,
                    modifier = Modifier.weight(1.3f).height(40.dp).testTag("customer_portal_btn_${customer.id}")
                ) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Portal", style = MaterialTheme.typography.labelSmall)
                }

                // Service Pool Button
                Button(
                    onClick = onStartService,
                    modifier = Modifier.weight(1.3f).height(40.dp).testTag("service_customer_button_${customer.id}")
                ) {
                    Icon(Icons.Default.Assignment, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Service", style = MaterialTheme.typography.labelSmall)
                }

                // Edit Button
                OutlinedButton(
                    onClick = onEdit,
                    modifier = Modifier.weight(1f).height(40.dp).testTag("edit_customer_button_${customer.id}")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("Edit", style = MaterialTheme.typography.labelSmall)
                }

                // Delete Button
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(40.dp).testTag("delete_customer_button_${customer.id}")
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete Customer", tint = MaterialTheme.colorScheme.error)
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    Text(
                        text = "Equipment: ${customer.equipmentNotes}",
                        style = MaterialTheme.typography.bodySmall
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val callIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${customer.phone}"))
                                context.startActivity(callIntent)
                            },
                            modifier = Modifier.weight(1f).height(38.dp)
                        ) {
                            Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Call", style = MaterialTheme.typography.labelSmall)
                        }

                        OutlinedButton(
                            onClick = onCreateInvoice,
                            modifier = Modifier.weight(1f).height(38.dp)
                        ) {
                            Icon(Icons.Default.Paid, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Bill $", style = MaterialTheme.typography.labelSmall)
                        }

                        OutlinedButton(
                            onClick = { showHistory = !showHistory },
                            modifier = Modifier.weight(1.2f).height(38.dp).testTag("toggle_history_button_${customer.id}")
                        ) {
                            Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("History", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    // Service History Timeline
                    AnimatedVisibility(visible = showHistory) {
                        Column(modifier = Modifier.padding(top = 10.dp)) {
                            Text(
                                text = "Service Report History (${serviceReports.size} visits)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )

                            if (serviceReports.isEmpty()) {
                                Text(
                                    text = "No past service reports recorded yet for this pool.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            } else {
                                serviceReports.take(3).forEach { rep ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = dateFormat.format(Date(rep.serviceTimestamp)),
                                                    fontWeight = FontWeight.Bold,
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                                Text(
                                                    text = rep.waterClarity,
                                                    color = Color(0xFF2E7D32),
                                                    fontWeight = FontWeight.SemiBold,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                            Text(
                                                text = "FC: ${rep.freeChlorine} ppm • pH: ${rep.pH} • TA: ${rep.totalAlkalinity} ppm • PSI: ${rep.filterPressurePsi}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (rep.technicianNotes.isNotBlank()) {
                                                Text(
                                                    text = "\"${rep.technicianNotes}\"",
                                                    style = MaterialTheme.typography.labelSmall,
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
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (expanded) "Hide details & history" else "View equipment, billing & history",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerEditDialog(
    customer: Customer?,
    title: String,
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
                        latitude = 33.4500 + (Math.random() - 0.5) * 0.1,
                        longitude = -112.0700 + (Math.random() - 0.5) * 0.1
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
