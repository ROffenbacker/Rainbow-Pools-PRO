package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.example.data.model.Customer
import com.example.data.model.EquipmentCategory
import com.example.data.model.PoolEquipment
import com.example.data.model.SyncStatus
import com.example.util.CustomerSitePhoto
import com.example.util.EquipmentProfileEngine
import com.example.util.ReportShareHelper
import com.example.util.SitePhotoCategory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class SitePhotoFilter(val label: String) {
    ALL("All"),
    LOCATION("Location & Access"),
    EQUIPMENT("Equipment & Pad")
}

/**
 * Dedicated permanent reference gallery for customer property location, gate access, and equipment pad photos.
 * Strictly separated from weekly service report photos so office staff can inspect property details immediately.
 * Uses Android's zero-permission Photo Picker (`PickVisualMedia`) — no broad media/storage permissions required.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerSitePhotoGalleryCard(
    customer: Customer,
    equipmentList: List<PoolEquipment>,
    currentTechnicianName: String,
    onSaveEquipment: (PoolEquipment) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val existingRecord = remember(equipmentList, customer.id) {
        equipmentList.firstOrNull {
            it.id == EquipmentCategory.sitePhotoRecordId(customer.id) ||
                EquipmentCategory.isSitePhotoRecord(it)
        }
    }
    val allPhotos = remember(existingRecord?.photoUrisJson) {
        EquipmentProfileEngine.parseSitePhotos(existingRecord?.photoUrisJson.orEmpty())
    }

    var activeFilter by remember { mutableStateOf(SitePhotoFilter.ALL) }
    var pendingPhotoUri by remember { mutableStateOf("") }
    var pendingThumbDataUrl by remember { mutableStateOf("") }
    var pendingCategory by remember { mutableStateOf(SitePhotoCategory.EQUIPMENT_PAD) }
    var pendingCaption by remember { mutableStateOf("") }
    var showMetadataDialog by remember { mutableStateOf(false) }
    var lightboxPhoto by remember { mutableStateOf<CustomerSitePhoto?>(null) }
    var deleteConfirmPhoto by remember { mutableStateOf<CustomerSitePhoto?>(null) }

    val filteredPhotos = remember(allPhotos, activeFilter) {
        when (activeFilter) {
            SitePhotoFilter.ALL -> allPhotos
            SitePhotoFilter.LOCATION -> allPhotos.filter { it.category.isLocationGroup }
            SitePhotoFilter.EQUIPMENT -> allPhotos.filterNot { it.category.isLocationGroup }
        }
    }

    val locationCount = remember(allPhotos) { allPhotos.count { it.category.isLocationGroup } }
    val equipmentCount = remember(allPhotos) { allPhotos.count { !it.category.isLocationGroup } }

    fun persistPhotos(updatedPhotos: List<CustomerSitePhoto>) {
        val recordId = existingRecord?.id ?: EquipmentCategory.sitePhotoRecordId(customer.id)
        val record = (existingRecord ?: PoolEquipment(
            id = recordId,
            tenantId = customer.tenantId,
            customerId = customer.id,
            category = EquipmentCategory.SITE_LOCATION_PHOTO,
            notes = "Customer location & equipment reference photo gallery"
        )).copy(
            category = EquipmentCategory.SITE_LOCATION_PHOTO,
            photoUrisJson = EquipmentProfileEngine.serializeSitePhotos(updatedPhotos),
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = System.currentTimeMillis()
        )
        onSaveEquipment(record)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val savedUri = ReportShareHelper.copyUriToInternalStorage(context, uri)
            val thumb = ReportShareHelper.uriToCompactDataUrl(context, savedUri, maxDim = 260).orEmpty()
            pendingPhotoUri = savedUri.toString()
            pendingThumbDataUrl = thumb
            pendingCaption = ""
            showMetadataDialog = true
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            val savedUri = ReportShareHelper.saveBitmapToInternalStorage(context, bitmap)
            val thumb = ReportShareHelper.bitmapToCompactDataUrl(bitmap, maxDim = 260)
            pendingPhotoUri = savedUri.toString()
            pendingThumbDataUrl = thumb
            pendingCaption = ""
            showMetadataDialog = true
        }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.25.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("customer_site_photos_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = "Location and equipment reference photos",
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Location & Equipment Photos",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (allPhotos.isEmpty()) {
                            "Reference photos separate from weekly service reports"
                        } else {
                            "$locationCount location • $equipmentCount equipment • Office ready"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Explicit separation callout banner
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Permanent property, gate & equipment pad photos — kept separate from weekly service visit reports for easy office viewing.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 15.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }

            // Action Buttons (48dp touch targets)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { cameraLauncher.launch(null) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("site_photo_take_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Take Photo", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                }
                FilledTonalButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("site_photo_pick_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Photo", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                }
            }

            // Filter Chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SitePhotoFilter.entries.forEach { filter ->
                    val count = when (filter) {
                        SitePhotoFilter.ALL -> allPhotos.size
                        SitePhotoFilter.LOCATION -> locationCount
                        SitePhotoFilter.EQUIPMENT -> equipmentCount
                    }
                    FilterChip(
                        selected = activeFilter == filter,
                        onClick = { activeFilter = filter },
                        label = { Text("${filter.label} ($count)", maxLines = 1) },
                        modifier = Modifier.testTag("site_photo_filter_${filter.name.lowercase()}")
                    )
                }
            }

            // Photo Grid (2 columns)
            if (filteredPhotos.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(18.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = if (allPhotos.isEmpty()) "No location or equipment photos yet" else "No photos in this filter",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Add gate codes/entry views, equipment pad layouts, pumps, filters, or chemical storage areas.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    filteredPhotos.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { photo ->
                                SitePhotoTile(
                                    photo = photo,
                                    onClick = { lightboxPhoto = photo },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMetadataDialog) {
        AlertDialog(
            onDismissRequest = { showMetadataDialog = false },
            title = { Text("Categorize Reference Photo", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val previewModel = remember(pendingPhotoUri, pendingThumbDataUrl) {
                        ReportShareHelper.decodePhotoModelForCompose(pendingPhotoUri.ifBlank { pendingThumbDataUrl })
                    }
                    if (previewModel != null) {
                        AsyncImage(
                            model = previewModel,
                            contentDescription = "Selected site reference photo preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                    Text(
                        text = "Photo Category",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SitePhotoCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = pendingCategory == cat,
                                onClick = { pendingCategory = cat },
                                label = { Text(cat.label, fontSize = 11.5.sp) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = pendingCaption,
                        onValueChange = { pendingCaption = it.take(140) },
                        label = { Text("Caption / Location Note (optional)") },
                        placeholder = { Text("e.g., Side gate left of garage, Pentair pump pad") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("site_photo_caption_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val newPhoto = CustomerSitePhoto(
                            id = "sph_${System.currentTimeMillis()}",
                            uri = pendingPhotoUri,
                            thumbDataUrl = pendingThumbDataUrl,
                            category = pendingCategory,
                            caption = pendingCaption.trim().ifBlank { pendingCategory.label },
                            takenAtMillis = System.currentTimeMillis(),
                            uploadedBy = currentTechnicianName.ifBlank { "Office" }
                        )
                        persistPhotos(listOf(newPhoto) + allPhotos)
                        showMetadataDialog = false
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("site_photo_save_btn")
                ) {
                    Text("Save Photo")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showMetadataDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    lightboxPhoto?.let { photo ->
        Dialog(
            onDismissRequest = { lightboxPhoto = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.94f),
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = photo.category.label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = formatSitePhotoTimestamp(photo.takenAtMillis) +
                                    if (photo.uploadedBy.isNotBlank()) " • ${photo.uploadedBy}" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                        IconButton(onClick = { lightboxPhoto = null }) {
                            Icon(Icons.Default.Close, contentDescription = "Close photo viewer", tint = Color.White)
                        }
                    }

                    val model = remember(photo.uri, photo.thumbDataUrl) {
                        ReportShareHelper.decodePhotoModelForCompose(photo.displaySource)
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                    ) {
                        if (model != null) {
                            AsyncImage(
                                model = model,
                                contentDescription = photo.caption.ifBlank { photo.category.label },
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(14.dp))
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (photo.caption.isNotBlank()) {
                            Text(
                                text = photo.caption,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    lightboxPhoto = null
                                    deleteConfirmPhoto = photo
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("site_photo_delete_btn")
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Remove Photo")
                            }
                            Button(
                                onClick = { lightboxPhoto = null },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("Done")
                            }
                        }
                    }
                }
            }
        }
    }

    deleteConfirmPhoto?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteConfirmPhoto = null },
            title = { Text("Remove Reference Photo?", fontWeight = FontWeight.Bold) },
            text = { Text("This removes \"${target.caption.ifBlank { target.category.label }}\" from this customer's location & equipment gallery.") },
            confirmButton = {
                Button(
                    onClick = {
                        persistPhotos(allPhotos.filterNot { it.id == target.id })
                        deleteConfirmPhoto = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deleteConfirmPhoto = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SitePhotoTile(
    photo: CustomerSitePhoto,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val model = remember(photo.uri, photo.thumbDataUrl) {
        ReportShareHelper.decodePhotoModelForCompose(photo.displaySource)
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("site_photo_tile_${photo.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                if (model != null) {
                    AsyncImage(
                        model = model,
                        contentDescription = photo.caption.ifBlank { photo.category.label },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))))
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (photo.category.isLocationGroup) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = if (photo.category.isLocationGroup) Icons.Default.LocationOn else Icons.Default.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(10.dp),
                            tint = if (photo.category.isLocationGroup) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            }
                        )
                        Text(
                            text = photo.category.label,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (photo.category.isLocationGroup) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            maxLines = 1
                        )
                    }
                }
            }
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                Text(
                    text = photo.caption.ifBlank { photo.category.label },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatSitePhotoTimestamp(photo.takenAtMillis),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }
        }
    }
}

private fun formatSitePhotoTimestamp(millis: Long): String {
    if (millis <= 0L) return "Saved"
    val fmt = SimpleDateFormat("MMM d, yyyy", Locale.US)
    return fmt.format(Date(millis))
}
