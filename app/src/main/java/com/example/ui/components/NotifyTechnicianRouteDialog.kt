package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.Customer
import com.example.data.model.Technician
import com.example.data.model.WeeklyProgressCalculator
import com.example.util.NotificationHelper
import com.example.util.SmsLaunchResult

private val QUICK_ROUTE_UPDATE_REASONS = listOf(
    "Stop order optimized",
    "New stop added",
    "Stop reassigned",
    "Schedule shift",
    "Gate / pet update"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotifyTechnicianRouteDialog(
    selectedDay: String,
    technicianName: String,
    technician: Technician?,
    stops: List<Customer>,
    companyName: String,
    availableTechnicians: List<Technician> = emptyList(),
    onDismiss: () -> Unit,
    onSendPush: (targetTechName: String, stopCount: Int, message: String, customNote: String) -> Unit,
    onSmsLaunched: (targetTechName: String, stopCount: Int, message: String, customNote: String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val selectableTechs = remember(availableTechnicians, technician, technicianName) {
        val list = availableTechnicians.filter { it.isActive }.toMutableList()
        if (technician != null && list.none { WeeklyProgressCalculator.matchesTechnician(it.name, technician.name) }) {
            list.add(0, technician)
        }
        list
    }

    var activeTechName by remember(selectedDay, technicianName) {
        mutableStateOf(technicianName.ifBlank { technician?.name ?: "Field Technician" })
    }
    val activeTechObj = remember(activeTechName, selectableTechs, technician) {
        selectableTechs.find { WeeklyProgressCalculator.matchesTechnician(it.name, activeTechName) }
            ?: technician?.takeIf { WeeklyProgressCalculator.matchesTechnician(it.name, activeTechName) }
    }
    val activeStops = remember(activeTechName, stops) {
        val matched = stops.filter { WeeklyProgressCalculator.matchesTechnician(it.assignedTechnician, activeTechName) }
        matched.ifEmpty { stops }
    }

    var phoneInput by remember(activeTechObj?.id, activeTechObj?.phone, activeTechName) {
        mutableStateOf(activeTechObj?.phone.orEmpty().trim())
    }
    var selectedReason by remember(selectedDay, technicianName) { mutableStateOf("") }
    var messageDraft by remember(selectedDay, activeTechName, activeStops) {
        mutableStateOf(
            NotificationHelper.buildRouteUpdateDispatchMessage(
                companyName = companyName,
                technicianName = activeTechName,
                dayOfWeek = selectedDay,
                stops = activeStops,
                customNote = selectedReason
            )
        )
    }

    fun resolvedMessage(): String {
        return messageDraft.trim().ifBlank {
            NotificationHelper.buildRouteUpdateDispatchMessage(
                companyName = companyName,
                technicianName = activeTechName,
                dayOfWeek = selectedDay,
                stops = activeStops,
                customNote = selectedReason
            )
        }
    }

    fun openSmsWithFallbacks(message: String, alsoLogSmsOnly: Boolean) {
        val result = NotificationHelper.launchSmsComposer(
            context = context,
            phone = phoneInput,
            message = message,
            chooserTitle = "$selectedDay Route Update — $activeTechName"
        )
        when (result) {
            SmsLaunchResult.OPENED_SMS -> {
                if (alsoLogSmsOnly) {
                    onSmsLaunched(activeTechName, activeStops.size, message, selectedReason)
                }
                onDismiss()
            }
            SmsLaunchResult.OPENED_SHARE_CHOOSER -> {
                if (alsoLogSmsOnly) {
                    onSmsLaunched(activeTechName, activeStops.size, message, selectedReason)
                }
                onDismiss()
            }
            SmsLaunchResult.NO_MESSAGING_APP -> {
                clipboard.setText(AnnotatedString(message))
                if (alsoLogSmsOnly) {
                    onSmsLaunched(activeTechName, activeStops.size, message, selectedReason)
                }
                Toast.makeText(
                    context,
                    "No messaging app found on this device. Route message copied to clipboard.",
                    Toast.LENGTH_LONG
                ).show()
                onDismiss()
            }
        }
    }

    var pendingPushAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        val action = pendingPushAction
        pendingPushAction = null
        // Always run dispatch so the route note syncs to field devices even if local heads-up permission was declined
        action?.invoke()
    }

    fun triggerPushWithPermissionCheck(openSmsAfter: Boolean) {
        val cleanedMsg = resolvedMessage()
        val runAction = {
            onSendPush(activeTechName, activeStops.size, cleanedMsg, selectedReason)
            if (openSmsAfter) {
                openSmsWithFallbacks(cleanedMsg, alsoLogSmsOnly = false)
            } else {
                onDismiss()
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingPushAction = runAction
            runCatching {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }.onFailure {
                pendingPushAction = null
                runAction()
            }
        } else {
            runAction()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("notify_tech_route_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Default.NotificationsActive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Notify Technician",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Technician & Route Summary Header Card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = activeTechName.ifBlank { "Assigned Technician" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Text(
                                    text = "$selectedDay • ${activeStops.size} stop${if (activeStops.size == 1) "" else "s"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (activeTechObj != null && (activeTechObj.truckNumber.isNotBlank() || activeTechObj.email.isNotBlank())) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DirectionsCar,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = listOfNotNull(
                                        activeTechObj.truckNumber.takeIf { it.isNotBlank() },
                                        activeTechObj.email.takeIf { it.isNotBlank() }
                                    ).joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Technician Picker Chips (when multiple active techs exist)
                if (selectableTechs.size > 1) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Recipient Technician",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            selectableTechs.forEach { tech ->
                                val isSelected = WeeklyProgressCalculator.matchesTechnician(tech.name, activeTechName)
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { activeTechName = tech.name },
                                    label = { Text(tech.name, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                                )
                            }
                        }
                    }
                }

                // Editable Phone Input for SMS
                OutlinedTextField(
                    value = phoneInput,
                    onValueChange = { phoneInput = it },
                    label = { Text("Technician Mobile (for SMS)") },
                    placeholder = { Text("e.g., 813-555-0192") },
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notify_tech_phone_input")
                )

                // Quick Update Reason Chips
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Quick Update Reason",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        QUICK_ROUTE_UPDATE_REASONS.forEach { reason ->
                            val isSelected = selectedReason == reason
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedReason = if (isSelected) "" else reason
                                    messageDraft = NotificationHelper.buildRouteUpdateDispatchMessage(
                                        companyName = companyName,
                                        technicianName = activeTechName,
                                        dayOfWeek = selectedDay,
                                        stops = activeStops,
                                        customNote = selectedReason
                                    )
                                },
                                label = { Text(reason, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                // Editable Dispatch Message
                OutlinedTextField(
                    value = messageDraft,
                    onValueChange = { messageDraft = it },
                    label = { Text("Route Update Message") },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(resolvedMessage()))
                                Toast.makeText(context, "Dispatch message copied", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy dispatch message"
                            )
                        }
                    },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 110.dp)
                        .testTag("notify_tech_message_input")
                )

                // Delivery Actions (48dp touch targets)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { triggerPushWithPermissionCheck(openSmsAfter = true) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("notify_tech_send_both_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Send Push + Open SMS", fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { triggerPushWithPermissionCheck(openSmsAfter = false) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("notify_tech_send_push_btn")
                        ) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Push Alert", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }

                        OutlinedButton(
                            onClick = { openSmsWithFallbacks(resolvedMessage(), alsoLogSmsOnly = true) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("notify_tech_send_sms_btn")
                        ) {
                            Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("SMS Text", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }

                Text(
                    text = "Push Alert triggers an Android notification & syncs live to the technician's device. SMS opens your messaging app pre-filled to send.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("notify_tech_cancel_btn")
            ) {
                Text("Close")
            }
        }
    )
}
