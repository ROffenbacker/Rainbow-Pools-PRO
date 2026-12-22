package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.Customer
import com.example.data.model.Technician
import com.example.util.NotificationHelper
import com.example.util.SmsAlertService
import com.example.util.SmsLaunchResult
import com.example.util.SmsRecipient
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class SmsTargetMode {
    SINGLE_CONTACT,
    ROUTE_DAY_CUSTOMERS,
    ALL_ACTIVE_CUSTOMERS,
    ALL_ACTIVE_TECHS
}

/**
 * Full-featured, Google Play Creator Program compliant SMS Alerts composer.
 *
 * - Uses Google Messages (zero-permission `smsto:` intent) as the free default via the
 *   user's phone plan, including a guided 1-by-1 personalized queue & multi-recipient group draft.
 * - Automated carrier SMS runs server-side via Firebase Cloud Function `dispatchCloudNotification`
 *   (no private Twilio credentials are bundled in the Android APK).
 */
@Composable
fun SmsAlertComposerDialog(
    initialRecipientName: String = "",
    initialRecipientPhone: String = "",
    initialAudience: String = "customer", // "customer" or "tech"
    initialDayOfWeek: String = "Monday",
    initialAddress: String = "",
    companyName: String = "Rainbow Pools",
    customers: List<Customer> = emptyList(),
    technicians: List<Technician> = emptyList(),
    allowBulkModes: Boolean = true,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val googleMessagesReady = remember { NotificationHelper.isGoogleMessagesInstalled(context) }
    val smsAppLabel = if (googleMessagesReady) "Google Messages" else "Phone SMS"
    val twilioReady = remember { SmsAlertService.isTwilioConfigured() }
    val maskedFrom = remember { SmsAlertService.getMaskedFromNumber() }

    val hasPreselected = initialRecipientName.isNotBlank() || initialRecipientPhone.isNotBlank()
    var targetMode by remember {
        mutableStateOf(
            if (hasPreselected || !allowBulkModes) SmsTargetMode.SINGLE_CONTACT
            else if (initialAudience == "tech") SmsTargetMode.ALL_ACTIVE_TECHS
            else SmsTargetMode.ROUTE_DAY_CUSTOMERS
        )
    }
    var audience by remember { mutableStateOf(initialAudience) }
    var recipientName by remember { mutableStateOf(initialRecipientName) }
    var recipientPhone by remember { mutableStateOf(initialRecipientPhone) }
    var selectedDay by remember { mutableStateOf(initialDayOfWeek.ifBlank { "Monday" }) }

    val templates = if (audience == "tech") SmsAlertService.techTemplates else SmsAlertService.customerTemplates
    var selectedTemplateId by remember { mutableStateOf(templates.firstOrNull()?.id ?: "") }
    var messageBody by remember {
        val defaultTpl = templates.firstOrNull()?.body.orEmpty()
        mutableStateOf(
            if (hasPreselected) {
                SmsAlertService.interpolateTemplate(
                    template = defaultTpl,
                    recipientName = initialRecipientName,
                    companyName = companyName,
                    dayOfWeek = initialDayOfWeek,
                    address = initialAddress
                )
            } else {
                defaultTpl
            }
        )
    }

    var isSending by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var history by remember { mutableStateOf(SmsAlertService.loadHistory(context).take(6)) }

    val resolvedRecipients: List<SmsRecipient> = remember(
        targetMode, recipientName, recipientPhone, audience, selectedDay, customers, technicians
    ) {
        when (targetMode) {
            SmsTargetMode.SINGLE_CONTACT -> {
                if (recipientPhone.isBlank()) emptyList()
                else listOf(SmsRecipient(recipientName.ifBlank { recipientPhone }, recipientPhone, audience))
            }
            SmsTargetMode.ROUTE_DAY_CUSTOMERS -> {
                customers.filter {
                    it.isActive &&
                        it.serviceDayOfWeek.equals(selectedDay, ignoreCase = true) &&
                        SmsAlertService.formatToE164(it.phone).isNotBlank()
                }.map { SmsRecipient(it.name, it.phone, "customer") }
            }
            SmsTargetMode.ALL_ACTIVE_CUSTOMERS -> {
                customers.filter {
                    it.isActive && SmsAlertService.formatToE164(it.phone).isNotBlank()
                }.map { SmsRecipient(it.name, it.phone, "customer") }
            }
            SmsTargetMode.ALL_ACTIVE_TECHS -> {
                technicians.filter {
                    it.isActive && SmsAlertService.formatToE164(it.phone).isNotBlank()
                }.map { SmsRecipient(it.name, it.phone, "tech") }
            }
        }
    }

    val (charCount, segmentCount) = SmsAlertService.calculateSmsSegments(messageBody)
    val days = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    var queueIndex by remember(resolvedRecipients) { mutableIntStateOf(0) }
    var queueSentCount by remember(resolvedRecipients) { mutableIntStateOf(0) }
    var queueSkippedCount by remember(resolvedRecipients) { mutableIntStateOf(0) }

    Dialog(
        onDismissRequest = { if (!isSending) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 700.dp)
                .testTag("sms_alert_composer_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sms,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "SMS Text Alerts",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = when {
                                    twilioReady -> "$smsAppLabel (Free) • Twilio ($maskedFrom)"
                                    googleMessagesReady -> "Google Messages Ready (Free — Phone Plan)"
                                    else -> "Phone SMS Ready (Free — Carrier Plan)"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF10B981),
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(onClick = { if (!isSending) onDismiss() }) {
                        Icon(Icons.Default.Close, contentDescription = "Close SMS dialog")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (allowBulkModes) {
                        Text(
                            text = "Recipients",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = targetMode == SmsTargetMode.SINGLE_CONTACT,
                                onClick = { targetMode = SmsTargetMode.SINGLE_CONTACT },
                                label = { Text("Single Contact") }
                            )
                            FilterChip(
                                selected = targetMode == SmsTargetMode.ROUTE_DAY_CUSTOMERS,
                                onClick = {
                                    targetMode = SmsTargetMode.ROUTE_DAY_CUSTOMERS
                                    audience = "customer"
                                },
                                label = { Text("Route Day") }
                            )
                            FilterChip(
                                selected = targetMode == SmsTargetMode.ALL_ACTIVE_CUSTOMERS,
                                onClick = {
                                    targetMode = SmsTargetMode.ALL_ACTIVE_CUSTOMERS
                                    audience = "customer"
                                },
                                label = { Text("All Customers") }
                            )
                            FilterChip(
                                selected = targetMode == SmsTargetMode.ALL_ACTIVE_TECHS,
                                onClick = {
                                    targetMode = SmsTargetMode.ALL_ACTIVE_TECHS
                                    audience = "tech"
                                },
                                label = { Text("All Techs") }
                            )
                        }
                    }

                    if (targetMode == SmsTargetMode.SINGLE_CONTACT) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = audience == "customer",
                                onClick = { audience = "customer" },
                                label = { Text("Customer Alert") },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = audience == "tech",
                                onClick = { audience = "tech" },
                                label = { Text("Technician Alert") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = recipientName,
                                onValueChange = { recipientName = it },
                                label = { Text("Recipient Name") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sms_recipient_name_input")
                            )
                            OutlinedTextField(
                                value = recipientPhone,
                                onValueChange = { recipientPhone = it },
                                label = { Text("Mobile Number *") },
                                placeholder = { Text("813-555-0192") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sms_recipient_phone_input")
                            )
                        }
                    } else if (targetMode == SmsTargetMode.ROUTE_DAY_CUSTOMERS) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            days.forEach { d ->
                                FilterChip(
                                    selected = selectedDay.equals(d, ignoreCase = true),
                                    onClick = { selectedDay = d },
                                    label = { Text(d.take(3)) }
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (resolvedRecipients.isEmpty()) {
                                "No valid mobile numbers matched for this target."
                            } else if (resolvedRecipients.size == 1) {
                                "Target: ${resolvedRecipients[0].name} (${resolvedRecipients[0].phone})"
                            } else {
                                "Bulk Broadcast: ${resolvedRecipients.size} contact(s) with valid mobile numbers"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }

                    Text(
                        text = "Quick Templates",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        templates.forEach { tpl ->
                            FilterChip(
                                selected = selectedTemplateId == tpl.id,
                                onClick = {
                                    selectedTemplateId = tpl.id
                                    messageBody = if (targetMode == SmsTargetMode.SINGLE_CONTACT) {
                                        SmsAlertService.interpolateTemplate(
                                            template = tpl.body,
                                            recipientName = recipientName,
                                            companyName = companyName,
                                            dayOfWeek = selectedDay,
                                            address = initialAddress
                                        )
                                    } else {
                                        tpl.body
                                    }
                                },
                                label = { Text(tpl.label) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = messageBody,
                        onValueChange = { messageBody = it },
                        label = { Text("Text Message *") },
                        supportingText = {
                            Text(
                                "$charCount chars • $segmentCount SMS segment${if (segmentCount == 1) "" else "s"}" +
                                    if (resolvedRecipients.size > 1) " • Use {name} to personalize each text" else ""
                            )
                        },
                        minLines = 4,
                        maxLines = 7,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sms_message_body_input")
                    )

                    if (resolvedRecipients.size > 1) {
                        val totalInQueue = resolvedRecipients.size
                        val doneCount = (queueSentCount + queueSkippedCount).coerceAtMost(totalInQueue)
                        val activeRecipient = resolvedRecipients.getOrNull(queueIndex)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sms_guided_queue_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Guided $smsAppLabel Queue",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFF10B981).copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = "$doneCount/$totalInQueue done",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF10B981),
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                if (activeRecipient != null) {
                                    val personalizedPreview = SmsAlertService.interpolateTemplate(
                                        template = messageBody,
                                        recipientName = activeRecipient.name,
                                        companyName = companyName,
                                        dayOfWeek = selectedDay,
                                        address = initialAddress
                                    )
                                    Text(
                                        text = "Next (#${queueIndex + 1} of $totalInQueue): ${activeRecipient.name} • ${activeRecipient.phone}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (personalizedPreview.isNotBlank()) {
                                        Text(
                                            text = personalizedPreview,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Button(
                                            onClick = {
                                                val launched = NotificationHelper.launchGoogleMessagesComposer(
                                                    context = context,
                                                    phones = listOf(activeRecipient.phone),
                                                    message = personalizedPreview,
                                                    chooserTitle = "Send via $smsAppLabel"
                                                )
                                                if (launched != SmsLaunchResult.NO_MESSAGING_APP) {
                                                    SmsAlertService.recordGoogleMessagesHandoff(
                                                        context = context,
                                                        recipientName = activeRecipient.name,
                                                        phone = activeRecipient.phone,
                                                        recipientType = activeRecipient.type,
                                                        message = personalizedPreview,
                                                        viaWifiDirect = false
                                                    )
                                                    history = SmsAlertService.loadHistory(context).take(6)
                                                    queueSentCount += 1
                                                    queueIndex += 1
                                                    statusBanner = true to "Opened $smsAppLabel for ${activeRecipient.name} (${queueSentCount}/$totalInQueue) — tap Send, then come back for the next stop."
                                                } else {
                                                    statusBanner = false to "No SMS app found on this device."
                                                }
                                            },
                                            enabled = !isSending && messageBody.isNotBlank(),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("sms_queue_next_gm_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Send,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Open #${queueIndex + 1} in $smsAppLabel",
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                queueSkippedCount += 1
                                                queueIndex += 1
                                            },
                                            enabled = !isSending,
                                            modifier = Modifier.testTag("sms_queue_skip_btn")
                                        ) {
                                            Text("Skip", maxLines = 1, softWrap = false)
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Queue complete ($queueSentCount opened, $queueSkippedCount skipped).",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF10B981),
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = {
                                                queueIndex = 0
                                                queueSentCount = 0
                                                queueSkippedCount = 0
                                            },
                                            modifier = Modifier.testTag("sms_queue_reset_btn")
                                        ) {
                                            Text("Restart", maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    statusBanner?.let { (ok, msg) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (ok) Color(0xFF10B981).copy(alpha = 0.14f) else Color(0xFFEF4444).copy(alpha = 0.14f),
                            border = BorderStroke(
                                1.dp,
                                if (ok) Color(0xFF10B981).copy(alpha = 0.4f) else Color(0xFFEF4444).copy(alpha = 0.4f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (ok) Color(0xFF10B981) else Color(0xFFEF4444),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    if (history.isNotEmpty()) {
                        Text(
                            text = "Recent SMS Alerts",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        val fmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.US) }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                history.take(4).forEach { entry ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${entry.recipientName} • ${entry.status}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = entry.preview,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = fmt.format(Date(entry.timestamp)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isSending
                    ) {
                        Text("Close")
                    }
                    Spacer(modifier = Modifier.weight(1f))

                    if (resolvedRecipients.size <= 1) {
                        Button(
                            onClick = {
                                val target = resolvedRecipients.firstOrNull()
                                val phone = target?.phone ?: recipientPhone.trim()
                                val finalMsg = SmsAlertService.interpolateTemplate(
                                    template = messageBody,
                                    recipientName = target?.name ?: recipientName,
                                    companyName = companyName,
                                    dayOfWeek = selectedDay,
                                    address = initialAddress
                                )
                                val launched = NotificationHelper.launchGoogleMessagesComposer(
                                    context = context,
                                    phones = listOf(phone),
                                    message = finalMsg,
                                    chooserTitle = "Send via $smsAppLabel"
                                )
                                if (launched != SmsLaunchResult.NO_MESSAGING_APP) {
                                    SmsAlertService.recordGoogleMessagesHandoff(
                                        context = context,
                                        recipientName = target?.name ?: recipientName,
                                        phone = phone,
                                        recipientType = audience,
                                        message = finalMsg,
                                        viaWifiDirect = false
                                    )
                                    history = SmsAlertService.loadHistory(context).take(6)
                                    statusBanner = true to "Opened $smsAppLabel with message pre-filled — tap Send."
                                } else {
                                    statusBanner = false to "No SMS app found on this device."
                                }
                            },
                            enabled = !isSending && messageBody.isNotBlank(),
                            modifier = Modifier.testTag("sms_open_phone_app_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Open in $smsAppLabel",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                val genericName = if (audience == "tech") "team" else "valued customer"
                                val groupMsg = SmsAlertService.interpolateTemplate(
                                    template = messageBody,
                                    recipientName = genericName,
                                    companyName = companyName,
                                    dayOfWeek = selectedDay,
                                    address = initialAddress
                                )
                                val launched = NotificationHelper.launchGoogleMessagesComposer(
                                    context = context,
                                    phones = resolvedRecipients.map { it.phone },
                                    message = groupMsg,
                                    chooserTitle = "Send Group Draft via $smsAppLabel"
                                )
                                if (launched != SmsLaunchResult.NO_MESSAGING_APP) {
                                    SmsAlertService.recordGoogleMessagesHandoff(
                                        context = context,
                                        recipientName = "${resolvedRecipients.size} Contacts (Group Draft)",
                                        phone = "${resolvedRecipients.size} numbers",
                                        recipientType = audience,
                                        message = groupMsg,
                                        viaWifiDirect = false
                                    )
                                    history = SmsAlertService.loadHistory(context).take(6)
                                    statusBanner = true to "Opened $smsAppLabel group draft for ${resolvedRecipients.size} contacts — tap Send."
                                } else {
                                    statusBanner = false to "No SMS app found on this device."
                                }
                            },
                            enabled = !isSending && resolvedRecipients.isNotEmpty() && messageBody.isNotBlank(),
                            modifier = Modifier.testTag("sms_open_group_btn")
                        ) {
                            Text(
                                text = "Group Draft (${resolvedRecipients.size})",
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    if (twilioReady) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    isSending = true
                                    statusBanner = null
                                    val bulk = SmsAlertService.sendBulkDirectSms(
                                        context = context,
                                        recipients = resolvedRecipients,
                                        messageTemplate = messageBody,
                                        companyName = companyName,
                                        dayOfWeek = selectedDay
                                    )
                                    isSending = false
                                    history = SmsAlertService.loadHistory(context).take(6)
                                    if (bulk.sentCount > 0) {
                                        val msg = "Sent ${bulk.sentCount}/${bulk.totalAttempted} SMS alert(s) via Twilio."
                                        statusBanner = true to msg
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    } else {
                                        val firstErr = bulk.results.firstOrNull()?.error.orEmpty().ifBlank { "Delivery failed" }
                                        statusBanner = false to "SMS failed: $firstErr"
                                    }
                                }
                            },
                            enabled = !isSending && resolvedRecipients.isNotEmpty() && messageBody.isNotBlank(),
                            modifier = Modifier.testTag("sms_send_direct_btn")
                        ) {
                            if (isSending) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Text(
                                    text = if (resolvedRecipients.size > 1) "Twilio (${resolvedRecipients.size})" else "Twilio",
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
