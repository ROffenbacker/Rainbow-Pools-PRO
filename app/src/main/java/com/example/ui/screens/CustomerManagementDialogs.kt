package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.FirestoreCustomer
import com.example.data.model.Technician
import com.example.ui.components.PoolEquipmentSelectorSection

private val ROUTE_DAYS = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
private val POOL_SYSTEMS = listOf("Chlorine", "Saltwater", "Mineral")
private val SURFACE_MATERIALS = listOf("Plaster", "Pebble", "Fiberglass", "Vinyl")

@Composable
fun AdminCustomerFormDialog(
    initialCustomer: FirestoreCustomer?,
    technicians: List<Technician>,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (FirestoreCustomer) -> Unit
) {
    val isEditing = initialCustomer != null
    var name by rememberSaveable(initialCustomer?.id) { mutableStateOf(initialCustomer?.name ?: "") }
    var address by rememberSaveable(initialCustomer?.id) { mutableStateOf(initialCustomer?.address ?: "") }
    var phone by rememberSaveable(initialCustomer?.id) { mutableStateOf(initialCustomer?.phone ?: "") }
    var email by rememberSaveable(initialCustomer?.id) { mutableStateOf(initialCustomer?.email ?: "") }
    var gallonsText by rememberSaveable(initialCustomer?.id) {
        mutableStateOf((initialCustomer?.poolGallons ?: 15000).toString())
    }
    var monthlyRateText by rememberSaveable(initialCustomer?.id) {
        mutableStateOf((initialCustomer?.monthlyRate ?: 165.0).toInt().toString())
    }
    var serviceDay by rememberSaveable(initialCustomer?.id) {
        mutableStateOf(initialCustomer?.serviceDayOfWeek?.ifBlank { "Monday" } ?: "Monday")
    }
    var poolType by rememberSaveable(initialCustomer?.id) {
        mutableStateOf(initialCustomer?.poolType?.ifBlank { "Chlorine" } ?: "Chlorine")
    }
    var surfaceType by rememberSaveable(initialCustomer?.id) {
        mutableStateOf(initialCustomer?.surfaceType?.ifBlank { "Plaster" } ?: "Plaster")
    }
    var assignedTechnician by rememberSaveable(initialCustomer?.id) {
        mutableStateOf(
            initialCustomer?.assignedTechnician?.ifBlank {
                technicians.firstOrNull()?.name ?: "Robert Offenbacker"
            } ?: technicians.firstOrNull()?.name ?: "Robert Offenbacker"
        )
    }
    var gateCode by rememberSaveable(initialCustomer?.id) { mutableStateOf(initialCustomer?.gateCode ?: "") }
    var petWarning by rememberSaveable(initialCustomer?.id) { mutableStateOf(initialCustomer?.petWarning ?: "") }
    var equipmentNotes by rememberSaveable(initialCustomer?.id) {
        mutableStateOf(initialCustomer?.equipmentNotes ?: "Hayward VS Pump, Cartridge Filter")
    }
    var notes by rememberSaveable(initialCustomer?.id) { mutableStateOf(initialCustomer?.notes ?: "") }
    var isActive by rememberSaveable(initialCustomer?.id) { mutableStateOf(initialCustomer?.isActive ?: true) }
    var resolvedLat by remember(initialCustomer?.id) {
        mutableStateOf(
            initialCustomer?.latitude?.takeIf {
                !com.example.util.AddressAutocompleteService.isMissingOrDefaultCoordinate(it, initialCustomer.longitude)
            }
        )
    }
    var resolvedLon by remember(initialCustomer?.id) {
        mutableStateOf(
            initialCustomer?.longitude?.takeIf {
                !com.example.util.AddressAutocompleteService.isMissingOrDefaultCoordinate(initialCustomer.latitude, it)
            }
        )
    }
    var resolvedSource by remember(initialCustomer?.id) { mutableStateOf<String?>(null) }

    var techMenuExpanded by remember { mutableStateOf(false) }

    val parsedGallons = gallonsText.toIntOrNull()
    val parsedRate = monthlyRateText.toDoubleOrNull()
    val nameError = if (name.isBlank()) "Client name is required" else null
    val addressError = if (address.isBlank()) "Service address is required" else null
    val gallonsError = if (gallonsText.isNotBlank() && (parsedGallons == null || parsedGallons !in 0..500000)) {
        "0 – 500,000 gal"
    } else null
    val rateError = if (monthlyRateText.isNotBlank() && (parsedRate == null || parsedRate !in 0.0..100000.0)) {
        "Valid rate required"
    } else null

    val isFormValid = nameError == null && addressError == null && gallonsError == null && rateError == null

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 520.dp)
                .heightIn(max = 640.dp)
                .testTag("admin_customer_form_dialog")
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PersonAdd,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (isEditing) {
                            stringResource(R.string.cust_mgmt_edit_title)
                        } else {
                            stringResource(R.string.cust_mgmt_add_title)
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Client Name *") },
                        singleLine = true,
                        isError = nameError != null && name.isNotEmpty(),
                        supportingText = nameError?.let { { Text(it) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_cust_input_name")
                    )
                    com.example.ui.components.AddressAutocompleteField(
                        address = address,
                        onAddressChange = { next ->
                            address = next
                            resolvedLat = null
                            resolvedLon = null
                            resolvedSource = null
                        },
                        onLocationResolved = { formatted, lat, lon, source ->
                            address = formatted
                            resolvedLat = lat
                            resolvedLon = lon
                            resolvedSource = source
                        },
                        label = "Service Address *",
                        isError = addressError != null && address.isNotEmpty(),
                        errorText = addressError,
                        verifiedLatitude = resolvedLat,
                        verifiedLongitude = resolvedLon,
                        verifiedSource = resolvedSource,
                        testTag = "admin_cust_input_address"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text("Phone") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_cust_input_phone")
                        )
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("Email") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_cust_input_email")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = gallonsText,
                            onValueChange = { gallonsText = it },
                            label = { Text("Gallons") },
                            singleLine = true,
                            isError = gallonsError != null,
                            supportingText = gallonsError?.let { { Text(it) } },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_cust_input_gallons")
                        )
                        OutlinedTextField(
                            value = monthlyRateText,
                            onValueChange = { monthlyRateText = it },
                            label = { Text("Rate ($/mo)") },
                            singleLine = true,
                            isError = rateError != null,
                            supportingText = rateError?.let { { Text(it) } },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_cust_input_rate")
                        )
                    }

                    Text(
                        text = "Service Route Day",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ROUTE_DAYS.forEach { d ->
                            FilterChip(
                                selected = serviceDay.equals(d, ignoreCase = true),
                                onClick = { serviceDay = d },
                                label = { Text(d.take(3)) }
                            )
                        }
                    }

                    Text(
                        text = "Pool System",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        POOL_SYSTEMS.forEach { sys ->
                            FilterChip(
                                selected = poolType.equals(sys, ignoreCase = true),
                                onClick = { poolType = sys },
                                label = { Text(sys) }
                            )
                        }
                    }

                    Text(
                        text = "Surface Material",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SURFACE_MATERIALS.forEach { surf ->
                            FilterChip(
                                selected = surfaceType.equals(surf, ignoreCase = true),
                                onClick = { surfaceType = surf },
                                label = { Text(surf) }
                            )
                        }
                    }

                    val techNames = remember(technicians) {
                        technicians.map { it.name }.ifEmpty { listOf("Robert Offenbacker") }
                    }
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { techMenuExpanded = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_cust_input_tech")
                        ) {
                            Text(
                                text = "Tech: $assignedTechnician",
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = "Select technician")
                        }
                        DropdownMenu(
                            expanded = techMenuExpanded,
                            onDismissRequest = { techMenuExpanded = false }
                        ) {
                            techNames.forEach { techName ->
                                DropdownMenuItem(
                                    text = { Text(techName) },
                                    onClick = {
                                        assignedTechnician = techName
                                        techMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = gateCode,
                            onValueChange = { gateCode = it },
                            label = { Text("Gate Code") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_cust_input_gate")
                        )
                        OutlinedTextField(
                            value = petWarning,
                            onValueChange = { petWarning = it },
                            label = { Text("Pet Alert") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_cust_input_pet")
                        )
                    }
                    PoolEquipmentSelectorSection(
                        equipmentNotes = equipmentNotes,
                        onEquipmentNotesChange = { equipmentNotes = it },
                        testTagPrefix = "admin_cust_equip"
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Admin & Route Notes") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_cust_input_notes")
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Active Route Service",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (isActive) "Included in weekly schedule" else "Paused / Seasonal hold",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = isActive,
                                onCheckedChange = { isActive = it },
                                modifier = Modifier.testTag("admin_cust_switch_active")
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isSaving,
                        modifier = Modifier.testTag("admin_customer_cancel_btn")
                    ) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val cleanAddress = com.example.util.AddressAutocompleteService.sanitizeAddress(address)
                            val addressChanged = initialCustomer != null &&
                                !com.example.util.AddressAutocompleteService.sanitizeAddress(initialCustomer.address)
                                    .equals(cleanAddress, ignoreCase = true)
                            val saveLat = resolvedLat ?: if (addressChanged) 0.0 else (initialCustomer?.latitude ?: 0.0)
                            val saveLon = resolvedLon ?: if (addressChanged) 0.0 else (initialCustomer?.longitude ?: 0.0)
                            val base = initialCustomer ?: FirestoreCustomer(
                                latitude = saveLat,
                                longitude = saveLon
                            )
                            onSave(
                                base.copy(
                                    name = name.trim(),
                                    address = cleanAddress,
                                    latitude = saveLat,
                                    longitude = saveLon,
                                    phone = phone.trim(),
                                    email = email.trim(),
                                    poolGallons = parsedGallons ?: 15000,
                                    monthlyRate = parsedRate ?: 165.0,
                                    serviceDayOfWeek = serviceDay,
                                    poolType = poolType,
                                    surfaceType = surfaceType,
                                    assignedTechnician = assignedTechnician,
                                    gateCode = gateCode.trim(),
                                    petWarning = petWarning.trim(),
                                    equipmentNotes = equipmentNotes.trim(),
                                    notes = notes.trim(),
                                    isActive = isActive
                                )
                            )
                        },
                        enabled = isFormValid && !isSaving,
                        modifier = Modifier.testTag("admin_customer_save_btn")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(if (isEditing) "Update Profile" else "Add Client")
                    }
                }
            }
        }
    }
}

@Composable
fun AdminDeleteCustomerDialog(
    customer: FirestoreCustomer,
    isDeleting: Boolean,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isDeleting) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Default.DeleteForever,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = stringResource(R.string.cust_mgmt_delete_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Permanently delete ${customer.name} from Cloud Firestore?",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Address: ${customer.address}. This removes their profile from the admin directory and synced routes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                enabled = !isDeleting,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("admin_customer_confirm_delete_btn")
            ) {
                if (isDeleting) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                        color = MaterialTheme.colorScheme.onError
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text("Delete Client")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isDeleting,
                modifier = Modifier.testTag("admin_customer_cancel_delete_btn")
            ) {
                Text("Keep Client")
            }
        }
    )
}
