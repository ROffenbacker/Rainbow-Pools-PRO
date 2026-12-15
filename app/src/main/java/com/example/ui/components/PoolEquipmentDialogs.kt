package com.example.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.model.EquipmentCategory
import com.example.data.model.PoolEquipment
import com.example.data.model.WorkOrder
import com.example.util.EquipmentDataPlateScanResult
import com.example.util.EquipmentMaintenanceLog
import com.example.util.EquipmentPhotoEntry
import com.example.util.EquipmentPhotoHelper
import com.example.util.EquipmentProfileEngine
import com.example.util.EquipmentReplacementPart
import com.example.util.WarrantyStatusLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Add / Edit Pool Equipment dialog featuring live AI Camera Data-Plate Identification.
 * Technicians snap or pick a photo of a pump/filter/heater data plate, Gemini AI extracts
 * manufacturer, model, serial number, voltage, capacity, and replacement parts, and the
 * technician confirms and saves the digital equipment record.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEditEquipmentDialog(
    customerId: String,
    existingEquipment: PoolEquipment?,
    autoLaunchCameraScan: Boolean,
    onDismiss: () -> Unit,
    onSave: (PoolEquipment) -> Unit,
    onScanDataPlate: suspend (Bitmap) -> Result<EquipmentDataPlateScanResult>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var category by remember(existingEquipment?.id) {
        mutableStateOf(existingEquipment?.category?.ifBlank { EquipmentCategory.PUMP } ?: EquipmentCategory.PUMP)
    }
    var manufacturer by remember(existingEquipment?.id) { mutableStateOf(existingEquipment?.manufacturer.orEmpty()) }
    var modelNumber by remember(existingEquipment?.id) { mutableStateOf(existingEquipment?.modelNumber.orEmpty()) }
    var serialNumber by remember(existingEquipment?.id) { mutableStateOf(existingEquipment?.serialNumber.orEmpty()) }
    var voltage by remember(existingEquipment?.id) { mutableStateOf(existingEquipment?.voltage.orEmpty()) }
    var horsepowerOrCapacity by remember(existingEquipment?.id) { mutableStateOf(existingEquipment?.horsepowerOrCapacity.orEmpty()) }
    var additionalSpecs by remember(existingEquipment?.id) { mutableStateOf(existingEquipment?.additionalSpecs.orEmpty()) }
    var installDateIso by remember(existingEquipment?.id) {
        mutableStateOf(EquipmentProfileEngine.formatIsoDate(existingEquipment?.installDateMillis))
    }
    var warrantyDateIso by remember(existingEquipment?.id) {
        mutableStateOf(EquipmentProfileEngine.formatIsoDate(existingEquipment?.warrantyExpirationMillis))
    }
    var notes by remember(existingEquipment?.id) { mutableStateOf(existingEquipment?.notes.orEmpty()) }
    var aiScanned by remember(existingEquipment?.id) { mutableStateOf(existingEquipment?.aiScannedDataPlate ?: false) }

    var photos by remember(existingEquipment?.id) {
        mutableStateOf(EquipmentProfileEngine.parsePhotos(existingEquipment?.photoUrisJson.orEmpty()))
    }
    var replacementParts by remember(existingEquipment?.id) {
        mutableStateOf(EquipmentProfileEngine.parseReplacementParts(existingEquipment?.replacementPartsJson.orEmpty()))
    }

    var isScanningPlate by remember { mutableStateOf(false) }
    var aiConfidenceMessage by remember { mutableStateOf<String?>(null) }
    var aiScanError by remember { mutableStateOf<String?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    fun processPlateUriForAi(uri: Uri) {
        scope.launch {
            isScanningPlate = true
            aiScanError = null
            aiConfidenceMessage = null

            val bitmap = withContext(Dispatchers.IO) {
                EquipmentPhotoHelper.decodeScaledBitmap(context, uri, maxDimensionPx = 1600)
            }
            if (bitmap == null) {
                isScanningPlate = false
                aiScanError = "Could not read photo image. Please try snapping the data plate again."
                return@launch
            }

            // Attach data-plate photo to visual history immediately
            val uriString = uri.toString()
            if (photos.none { it.uri == uriString }) {
                photos = listOf(
                    EquipmentPhotoEntry(
                        uri = uriString,
                        caption = "Data Plate Scan",
                        takenAtMillis = System.currentTimeMillis(),
                        isDataPlate = true
                    )
                ) + photos
            }

            val result = onScanDataPlate(bitmap)
            isScanningPlate = false
            result.onSuccess { extracted ->
                category = extracted.category
                if (extracted.manufacturer.isNotBlank()) manufacturer = extracted.manufacturer
                if (extracted.modelNumber.isNotBlank()) modelNumber = extracted.modelNumber
                if (extracted.serialNumber.isNotBlank()) serialNumber = extracted.serialNumber
                if (extracted.voltage.isNotBlank()) voltage = extracted.voltage
                if (extracted.horsepowerOrCapacity.isNotBlank()) horsepowerOrCapacity = extracted.horsepowerOrCapacity
                if (extracted.additionalSpecs.isNotBlank()) additionalSpecs = extracted.additionalSpecs
                if (installDateIso.isBlank() && extracted.manufactureOrInstallYear.length == 4 &&
                    extracted.manufactureOrInstallYear.all { it.isDigit() }
                ) {
                    installDateIso = "${extracted.manufactureOrInstallYear}-01-01"
                }
                if (extracted.suggestedReplacementParts.isNotEmpty() && replacementParts.isEmpty()) {
                    replacementParts = extracted.suggestedReplacementParts
                }
                aiScanned = true
                aiConfidenceMessage = extracted.confidenceNote
            }.onFailure { err ->
                aiScanError = err.localizedMessage ?: "AI data-plate scan failed. Check connection and try again."
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val capturedUri = pendingCameraUri
        if (success && capturedUri != null) {
            processPlateUriForAi(capturedUri)
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { pickedUri ->
        if (pickedUri != null) {
            scope.launch {
                val persisted = withContext(Dispatchers.IO) {
                    EquipmentPhotoHelper.persistPickedPhotoToEquipmentDir(context, pickedUri, prefix = "plate")
                } ?: pickedUri
                processPlateUriForAi(persisted)
            }
        }
    }

    fun launchCameraScan() {
        runCatching {
            val (uri, _) = EquipmentPhotoHelper.createEquipmentPhotoCaptureUri(context, prefix = "plate")
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        }.onFailure { e ->
            aiScanError = "Unable to launch camera: ${e.localizedMessage ?: "Camera app unavailable"}"
        }
    }

    LaunchedEffect(autoLaunchCameraScan) {
        if (autoLaunchCameraScan && existingEquipment == null) {
            launchCameraScan()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.90f)
                .testTag("add_edit_equipment_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Dialog Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (existingEquipment == null) "Add Pool Equipment" else "Edit Equipment Profile",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Snap a data plate or enter specifications below",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close equipment form")
                    }
                }
                HorizontalDivider()

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // AI Camera Data-Plate Identification Card
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = "AI Equipment Identification",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "AI Data-Plate Scanner",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "Photograph a pump, heater, filter, or chlorinator data plate to auto-fill manufacturer, model, serial #, voltage, and common wear parts for confirmation.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { launchCameraScan() },
                                    enabled = !isScanningPlate,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("equipment_camera_scan_btn")
                                ) {
                                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Camera Scan", fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        galleryLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    enabled = !isScanningPlate,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("equipment_gallery_scan_btn")
                                ) {
                                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Pick Photo", fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }

                            if (isScanningPlate) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(top = 4.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                                    Text(
                                        text = "Reading equipment data plate with Gemini AI...",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            aiConfidenceMessage?.let { msg ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFF15803D).copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, Color(0xFF15803D).copy(alpha = 0.4f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "AI extracted",
                                            tint = Color(0xFF15803D),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "AI Extracted (Confirm Below): $msg",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            aiScanError?.let { err ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.errorContainer
                                ) {
                                    Text(
                                        text = err,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Category Selector
                    Text(
                        text = "Equipment Category",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        EquipmentCategory.ALL.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat, fontSize = 12.sp) }
                            )
                        }
                    }

                    // Identification & Specs Fields
                    OutlinedTextField(
                        value = manufacturer,
                        onValueChange = { manufacturer = it },
                        label = { Text("Manufacturer (e.g., Pentair, Hayward, Jandy)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("equipment_manufacturer_input")
                    )
                    OutlinedTextField(
                        value = modelNumber,
                        onValueChange = { modelNumber = it },
                        label = { Text("Model Number / Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("equipment_model_input")
                    )
                    OutlinedTextField(
                        value = serialNumber,
                        onValueChange = { serialNumber = it },
                        label = { Text("Serial Number (for Warranty Tracking)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("equipment_serial_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = voltage,
                            onValueChange = { voltage = it },
                            label = { Text("Voltage") },
                            placeholder = { Text("230V") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("equipment_voltage_input")
                        )
                        OutlinedTextField(
                            value = horsepowerOrCapacity,
                            onValueChange = { horsepowerOrCapacity = it },
                            label = { Text("HP / Capacity") },
                            placeholder = { Text("3.0 HP / 420 sq ft") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("equipment_capacity_input")
                        )
                    }

                    OutlinedTextField(
                        value = additionalSpecs,
                        onValueChange = { additionalSpecs = it },
                        label = { Text("Additional Specs (Amps, Phase, Max PSI, Gas Type)") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Installation Date & Warranty Expiration
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = installDateIso,
                            onValueChange = { installDateIso = it },
                            label = { Text("Install Date (YYYY-MM-DD)") },
                            placeholder = { Text("2024-05-15") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("equipment_install_date_input")
                        )
                        TextButton(
                            onClick = {
                                installDateIso = EquipmentProfileEngine.formatIsoDate(System.currentTimeMillis())
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Today", fontWeight = FontWeight.Bold)
                        }
                    }

                    OutlinedTextField(
                        value = warrantyDateIso,
                        onValueChange = { warrantyDateIso = it },
                        label = { Text("Warranty Expiration (YYYY-MM-DD)") },
                        placeholder = { Text("2027-05-15") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("equipment_warranty_date_input")
                    )

                    // Quick Warranty Duration Presets
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Quick Warranty:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        listOf(1, 2, 3).forEach { yrs ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val base = EquipmentProfileEngine.parseIsoDateToMillis(installDateIso)
                                        ?: System.currentTimeMillis()
                                    warrantyDateIso = EquipmentProfileEngine.formatIsoDate(
                                        EquipmentProfileEngine.addYearsToDateMillis(base, yrs)
                                    )
                                },
                                label = { Text("+${yrs} yr", fontSize = 11.sp) }
                            )
                        }
                    }

                    if (replacementParts.isNotEmpty()) {
                        Text(
                            text = "Replacement Parts (${replacementParts.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            replacementParts.forEach { part ->
                                EquipmentMiniPill(
                                    text = if (part.partNumber.isNotBlank()) "${part.partName} (${part.partNumber})" else part.partName,
                                    tint = MaterialTheme.colorScheme.primary,
                                    bg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Technician Notes & Pad Location") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Cancel", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            val record = (existingEquipment ?: PoolEquipment(
                                id = "",
                                customerId = customerId
                            )).copy(
                                customerId = customerId,
                                category = category,
                                manufacturer = manufacturer.trim(),
                                modelNumber = modelNumber.trim(),
                                serialNumber = serialNumber.trim(),
                                voltage = voltage.trim(),
                                horsepowerOrCapacity = horsepowerOrCapacity.trim(),
                                additionalSpecs = additionalSpecs.trim(),
                                installDateMillis = EquipmentProfileEngine.parseIsoDateToMillis(installDateIso),
                                warrantyExpirationMillis = EquipmentProfileEngine.parseIsoDateToMillis(warrantyDateIso),
                                photoUrisJson = EquipmentProfileEngine.serializePhotos(photos),
                                replacementPartsJson = EquipmentProfileEngine.serializeReplacementParts(replacementParts),
                                aiScannedDataPlate = aiScanned,
                                notes = notes.trim()
                            )
                            onSave(record)
                        },
                        enabled = manufacturer.isNotBlank() || modelNumber.isNotBlank() || category.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.4f)
                            .heightIn(min = 48.dp)
                            .testTag("equipment_save_btn")
                    ) {
                        Text(
                            text = if (existingEquipment == null) "Save Equipment" else "Update Equipment",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Detailed equipment asset inspection dialog with:
 * - Full specs, equipment age, and warranty tracking
 * - Visual photo service history (Camera + Photo Picker)
 * - Replacement parts catalog (repair preparation)
 * - Preventive maintenance history log with next due-date reminders
 */
@Composable
fun EquipmentDetailDialog(
    equipment: PoolEquipment,
    currentTechnicianName: String,
    hasAdminAccess: Boolean,
    linkedWorkOrders: List<WorkOrder> = emptyList(),
    onCreateWorkOrder: ((String) -> Unit)? = null,
    onBuildEstimate: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSaveUpdated: (PoolEquipment) -> Unit,
    onEditFullRecord: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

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

    var showAddPartForm by remember { mutableStateOf(false) }
    var newPartName by remember { mutableStateOf("") }
    var newPartNumber by remember { mutableStateOf("") }

    var showAddMaintForm by remember { mutableStateOf(false) }
    var newMaintTask by remember { mutableStateOf("") }
    var newMaintNotes by remember { mutableStateOf("") }
    var newMaintNextDueIso by remember { mutableStateOf("") }

    var showCreateWorkOrderForm by remember { mutableStateOf(false) }
    var newWorkOrderIssue by remember { mutableStateOf("") }

    var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }

    val addCameraPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingPhotoUri
        if (success && uri != null) {
            val updatedPhotos = listOf(
                EquipmentPhotoEntry(
                    uri = uri.toString(),
                    caption = "Inspection Photo",
                    takenAtMillis = System.currentTimeMillis()
                )
            ) + photos
            onSaveUpdated(equipment.copy(photoUrisJson = EquipmentProfileEngine.serializePhotos(updatedPhotos)))
        }
    }

    val addGalleryPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { picked ->
        if (picked != null) {
            scope.launch {
                val persisted = withContext(Dispatchers.IO) {
                    EquipmentPhotoHelper.persistPickedPhotoToEquipmentDir(context, picked, prefix = "hist")
                } ?: picked
                val updatedPhotos = listOf(
                    EquipmentPhotoEntry(
                        uri = persisted.toString(),
                        caption = "Service Photo",
                        takenAtMillis = System.currentTimeMillis()
                    )
                ) + photos
                onSaveUpdated(equipment.copy(photoUrisJson = EquipmentProfileEngine.serializePhotos(updatedPhotos)))
            }
        }
    }

    val warrantyColor = when (warranty.level) {
        WarrantyStatusLevel.ACTIVE -> Color(0xFF15803D)
        WarrantyStatusLevel.EXPIRING_SOON -> Color(0xFFD97706)
        WarrantyStatusLevel.EXPIRED -> MaterialTheme.colorScheme.error
        WarrantyStatusLevel.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.90f)
                .testTag("equipment_detail_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = EquipmentProfileEngine.formatDisplayTitle(equipment),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = listOfNotNull(
                                equipment.serialNumber.takeIf { it.isNotBlank() }?.let { "S/N: $it" },
                                age?.formattedAge
                            ).joinToString(" • ").ifBlank { equipment.category },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onEditFullRecord, modifier = Modifier.testTag("equipment_detail_edit_btn")) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit equipment")
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close equipment detail")
                    }
                }
                HorizontalDivider()

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Specifications & Warranty Card
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, warrantyColor.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Specifications & Warranty", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
                                EquipmentMiniPill(
                                    text = warranty.statusLabel,
                                    tint = warrantyColor,
                                    bg = warrantyColor.copy(alpha = 0.14f),
                                    icon = if (warranty.level == WarrantyStatusLevel.ACTIVE) Icons.Default.VerifiedUser else Icons.Default.Warning
                                )
                            }
                            SpecRow("Manufacturer", equipment.manufacturer.ifBlank { "—" })
                            SpecRow("Model", equipment.modelNumber.ifBlank { "—" })
                            SpecRow("Serial Number", equipment.serialNumber.ifBlank { "—" })
                            if (equipment.voltage.isNotBlank()) SpecRow("Voltage", equipment.voltage)
                            if (equipment.horsepowerOrCapacity.isNotBlank()) SpecRow("Rating / Capacity", equipment.horsepowerOrCapacity)
                            if (equipment.additionalSpecs.isNotBlank()) SpecRow("Additional Specs", equipment.additionalSpecs)
                            SpecRow(
                                "Installed",
                                if (equipment.installDateMillis != null) {
                                    "${EquipmentProfileEngine.formatShortDate(equipment.installDateMillis)} (${age?.formattedAge.orEmpty()})"
                                } else "Not recorded"
                            )
                            SpecRow(
                                "Warranty Expires",
                                EquipmentProfileEngine.formatShortDate(equipment.warrantyExpirationMillis)
                            )
                            warranty.reminderMessage?.let { msg ->
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = warrantyColor
                                )
                            }
                            if (equipment.notes.isNotBlank()) {
                                SpecRow("Notes", equipment.notes)
                            }
                        }
                    }

                    // Visual Service History (Equipment Photographs)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Visual Photo History (${photos.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(
                                    onClick = {
                                        runCatching {
                                            val (uri, _) = EquipmentPhotoHelper.createEquipmentPhotoCaptureUri(context, prefix = "hist")
                                            pendingPhotoUri = uri
                                            addCameraPhotoLauncher.launch(uri)
                                        }
                                    },
                                    modifier = Modifier.testTag("equipment_add_camera_photo_btn")
                                ) {
                                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Camera", fontWeight = FontWeight.Bold)
                                }
                                TextButton(
                                    onClick = {
                                        addGalleryPhotoLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.testTag("equipment_add_gallery_photo_btn")
                                ) {
                                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Gallery", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        if (photos.isEmpty()) {
                            Text(
                                text = "No photos yet. Snap equipment pad or data-plate photos to build a visual service history.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                photos.forEach { entry ->
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.width(104.dp)
                                    ) {
                                        AsyncImage(
                                            model = entry.uri,
                                            contentDescription = entry.caption,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(104.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = entry.caption,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    // Replacement Parts (Repair Preparation)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Replacement Parts (${parts.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold
                            )
                            TextButton(
                                onClick = { showAddPartForm = !showAddPartForm },
                                modifier = Modifier.testTag("equipment_add_part_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add Part", fontWeight = FontWeight.Bold)
                            }
                        }

                        if (showAddPartForm) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = newPartName,
                                        onValueChange = { newPartName = it },
                                        label = { Text("Part Name (e.g., Shaft Seal Kit, Cartridge Set)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = newPartNumber,
                                        onValueChange = { newPartNumber = it },
                                        label = { Text("OEM Part # (optional)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        onClick = {
                                            if (newPartName.isNotBlank()) {
                                                val updated = parts + EquipmentReplacementPart(
                                                    partName = newPartName.trim(),
                                                    partNumber = newPartNumber.trim()
                                                )
                                                onSaveUpdated(
                                                    equipment.copy(
                                                        replacementPartsJson = EquipmentProfileEngine.serializeReplacementParts(updated)
                                                    )
                                                )
                                                newPartName = ""
                                                newPartNumber = ""
                                                showAddPartForm = false
                                            }
                                        },
                                        enabled = newPartName.isNotBlank(),
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    ) {
                                        Text("Save Replacement Part", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        if (parts.isEmpty()) {
                            Text(
                                text = "No replacement parts listed yet. Store seal kits, O-rings, or filter cartridges for fast repair prep.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            parts.forEachIndexed { idx, part ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(part.partName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                            if (part.partNumber.isNotBlank()) {
                                                Text(
                                                    text = "Part #: ${part.partNumber}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                val updated = parts.filterIndexed { i, _ -> i != idx }
                                                onSaveUpdated(
                                                    equipment.copy(
                                                        replacementPartsJson = EquipmentProfileEngine.serializeReplacementParts(updated)
                                                    )
                                                )
                                            }
                                        ) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "Remove part",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    // Preventive Maintenance History
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Preventive Maintenance (${logs.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold
                            )
                            TextButton(
                                onClick = { showAddMaintForm = !showAddMaintForm },
                                modifier = Modifier.testTag("equipment_log_maintenance_btn")
                            ) {
                                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Log Service", fontWeight = FontWeight.Bold)
                            }
                        }

                        if (showAddMaintForm) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = newMaintTask,
                                        onValueChange = { newMaintTask = it },
                                        label = { Text("Task Performed (e.g., Replaced cartridges, Acid-washed salt cell)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = newMaintNextDueIso,
                                        onValueChange = { newMaintNextDueIso = it },
                                        label = { Text("Next Preventive Service Due (YYYY-MM-DD, optional)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(3 to "+3 mos", 6 to "+6 mos", 12 to "+1 yr").forEach { (months, label) ->
                                            FilterChip(
                                                selected = false,
                                                onClick = {
                                                    newMaintNextDueIso = EquipmentProfileEngine.formatIsoDate(
                                                        EquipmentProfileEngine.addMonthsToDateMillis(System.currentTimeMillis(), months)
                                                    )
                                                },
                                                label = { Text(label, fontSize = 11.sp) }
                                            )
                                        }
                                    }
                                    OutlinedTextField(
                                        value = newMaintNotes,
                                        onValueChange = { newMaintNotes = it },
                                        label = { Text("Service Notes (optional)") },
                                        maxLines = 2,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        onClick = {
                                            if (newMaintTask.isNotBlank()) {
                                                val newEntry = EquipmentMaintenanceLog(
                                                    id = "mnt_${System.currentTimeMillis()}",
                                                    dateMillis = System.currentTimeMillis(),
                                                    technicianName = currentTechnicianName.ifBlank { "Technician" },
                                                    taskSummary = newMaintTask.trim(),
                                                    nextDueDateMillis = EquipmentProfileEngine.parseIsoDateToMillis(newMaintNextDueIso),
                                                    notes = newMaintNotes.trim()
                                                )
                                                val updatedLogs = listOf(newEntry) + logs
                                                onSaveUpdated(
                                                    equipment.copy(
                                                        maintenanceHistoryJson = EquipmentProfileEngine.serializeMaintenanceHistory(updatedLogs)
                                                    )
                                                )
                                                newMaintTask = ""
                                                newMaintNotes = ""
                                                newMaintNextDueIso = ""
                                                showAddMaintForm = false
                                            }
                                        },
                                        enabled = newMaintTask.isNotBlank(),
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    ) {
                                        Text("Record Maintenance Entry", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        if (logs.isEmpty()) {
                            Text(
                                text = "No preventive maintenance logged yet. Log filter cleans, shaft seal swaps, or salt cell acid washes with automatic next-due reminders.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            logs.forEach { log ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = log.taskSummary,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = EquipmentProfileEngine.formatShortDate(log.dateMillis),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (log.technicianName.isNotBlank()) {
                                            Text(
                                                text = "Tech: ${log.technicianName}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (log.nextDueDateMillis != null) {
                                            Text(
                                                text = "Next Preventive Service: ${EquipmentProfileEngine.formatShortDate(log.nextDueDateMillis)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        if (log.notes.isNotBlank()) {
                                            Text(
                                                text = log.notes,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    // Linked Repair Work Orders (Module B — Equipment <-> Work Order Integration)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Linked Repair Work Orders (${linkedWorkOrders.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (onBuildEstimate != null) {
                                    FilledTonalButton(
                                        onClick = onBuildEstimate,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .heightIn(min = 36.dp)
                                            .testTag("equipment_build_estimate_btn")
                                    ) {
                                        Text("Estimate", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                    }
                                }
                                if (onCreateWorkOrder != null) {
                                    TextButton(
                                        onClick = { showCreateWorkOrderForm = !showCreateWorkOrderForm },
                                        modifier = Modifier.testTag("equipment_create_work_order_btn")
                                    ) {
                                        Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("New Repair", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        if (showCreateWorkOrderForm && onCreateWorkOrder != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Category: ${WorkOrder.suggestCategoryForEquipment(equipment.category)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    OutlinedTextField(
                                        value = newWorkOrderIssue,
                                        onValueChange = { newWorkOrderIssue = it },
                                        label = { Text("Repair issue / preventive work description") },
                                        placeholder = { Text("e.g., Shaft seal leaking, loud bearings, replace O-rings") },
                                        maxLines = 3,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("equipment_work_order_issue_input")
                                    )
                                    Button(
                                        onClick = {
                                            if (newWorkOrderIssue.isNotBlank()) {
                                                onCreateWorkOrder(newWorkOrderIssue.trim())
                                                newWorkOrderIssue = ""
                                                showCreateWorkOrderForm = false
                                            }
                                        },
                                        enabled = newWorkOrderIssue.isNotBlank(),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("equipment_submit_work_order_btn")
                                    ) {
                                        Text("Create Linked Work Order", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        if (linkedWorkOrders.isEmpty()) {
                            Text(
                                text = "No repair work orders linked to this asset yet. Completed linked repairs automatically log to preventive maintenance history.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            linkedWorkOrders.forEach { order ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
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
                                                text = order.category.ifBlank { "Equipment Repair" },
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            EquipmentMiniPill(
                                                text = order.status,
                                                tint = MaterialTheme.colorScheme.primary,
                                                bg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                            )
                                        }
                                        if (order.notes.isNotBlank()) {
                                            Text(
                                                text = order.notes,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (order.estimate > 0.0) {
                                            Text(
                                                text = "Est. Cost: $${String.format(java.util.Locale.US, "%.2f", order.estimate)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (hasAdminAccess) {
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = onDelete,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("equipment_delete_btn")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Remove Equipment Profile", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpecRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
