package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.Invoice
import com.example.ui.MainViewModel
import com.example.ui.theme.LocalIsDarkTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvoicesScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val allInvoices by viewModel.allInvoices.collectAsState()
    val historyWindowDays by viewModel.historyWindowDays.collectAsState()
    val totalInvoiceCount by viewModel.totalInvoiceCount.collectAsState()
    val stripeConfig by viewModel.stripeConfig.collectAsState()
    val directFunding by viewModel.directFundingConfig.collectAsState()
    val activeBranding by viewModel.activeBranding.collectAsState()
    val activeTenantId by viewModel.activeTenantId.collectAsState()
    val customers by viewModel.allCustomers.collectAsState()

    val isDark = LocalIsDarkTheme.current
    var selectedFilter by remember { mutableStateOf("ALL") } // ALL, PENDING, PAID, OVERDUE
    var invoiceSearchQuery by remember { mutableStateOf("") }
    var showCreateInvoiceDialog by remember { mutableStateOf(false) }
    var showMonthlyBillingDialog by remember { mutableStateOf(false) }
    var showFundingSettingsDialog by remember { mutableStateOf(false) }
    var selectedQrInvoice by remember { mutableStateOf<Invoice?>(null) }
    var selectedMarkPaidInvoice by remember { mutableStateOf<Invoice?>(null) }
    var selectedDeleteInvoice by remember { mutableStateOf<Invoice?>(null) }
    var selectedPreviewInvoice by remember { mutableStateOf<Invoice?>(null) }
    var showOverdueBlastConfirm by remember { mutableStateOf(false) }

    val activeCompanyName = activeBranding.companyName.ifBlank {
        stripeConfig?.companyName.orEmpty().ifBlank { "Rainbow Pools Unlimited LLC" }
    }

    LaunchedEffect(activeTenantId) {
        viewModel.refreshDirectFundingConfig()
    }

    val monthlyPreview = remember(customers, allInvoices) {
        com.example.util.MonthlyBillingPlanner.buildPreview(customers, allInvoices)
    }
    val duplicateInvoices = remember(customers, allInvoices) {
        com.example.util.MonthlyBillingPlanner.findDuplicateInvoices(allInvoices, customers)
    }
    val formattedBillingFirst = remember(monthlyPreview.billingDateMillis) {
        SimpleDateFormat("MMM 1, yyyy", Locale.US).format(Date(monthlyPreview.billingDateMillis))
    }

    LaunchedEffect(customers.size) {
        viewModel.deduplicateDuplicateInvoices(silent = true)
    }

    val filteredInvoices = remember(allInvoices, selectedFilter, invoiceSearchQuery) {
        val q = invoiceSearchQuery.trim()
        allInvoices.filter { inv ->
            val matchesFilter = when (selectedFilter) {
                "PENDING" -> inv.status.equals("PENDING", ignoreCase = true)
                "PAID" -> inv.status.equals("PAID", ignoreCase = true)
                "OVERDUE" -> inv.status.equals("OVERDUE", ignoreCase = true)
                else -> true
            }
            val matchesSearch = q.isEmpty() ||
                inv.customerName.contains(q, ignoreCase = true) ||
                inv.invoiceNumber.contains(q, ignoreCase = true) ||
                inv.description.contains(q, ignoreCase = true)
            matchesFilter && matchesSearch
        }
    }

    val totalCollected = allInvoices.filter { it.status.equals("PAID", ignoreCase = true) }.sumOf { it.amount }
    val totalPending = allInvoices.filter { !it.status.equals("PAID", ignoreCase = true) }.sumOf { it.amount }
    val totalBilled = totalCollected + totalPending
    val collectionFraction = if (totalBilled > 0.0) (totalCollected / totalBilled).toFloat().coerceIn(0f, 1f) else 0f
    val collectionPct = (collectionFraction * 100f).toInt()
    val pendingCount = allInvoices.count { it.status.equals("PENDING", ignoreCase = true) }
    val paidCount = allInvoices.count { it.status.equals("PAID", ignoreCase = true) }
    val overdueInvoices = allInvoices.filter { it.status.equals("OVERDUE", ignoreCase = true) }
    val overdueTotal = overdueInvoices.sumOf { it.amount }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            // Stripe Integration Header Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("stripe_integration_card")
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    com.example.ui.theme.resolveCardHeroGradientColors(
                                        com.example.ui.theme.LocalAppThemeMode.current,
                                        com.example.ui.theme.LocalIsDarkTheme.current
                                    )
                                )
                            )
                            .padding(14.dp)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        imageVector = Icons.Default.Paid,
                                        contentDescription = null,
                                        tint = Color(0xFF4ADE80),
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Zelle & Cash App Funding",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFF10B981)
                                ) {
                                    Text(
                                        text = "DEFAULT",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = directFunding.summaryLine(),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.92f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Temporary zero-fee funding active • Stripe preserved in Settings",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Column(modifier = Modifier.padding(14.dp)) {
                        // Dark-theme-adaptive Revenue Metrics Tiles
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isDark) Color(0xFF062C1E) else Color(0xFFF0FDF4),
                                border = BorderStroke(1.dp, if (isDark) Color(0xFF059669).copy(alpha = 0.55f) else Color(0xFFBBF7D0)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "Total Collected",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isDark) Color(0xFF6EE7B7) else Color(0xFF166534)
                                    )
                                    Text(
                                        text = "$%,.2f".format(totalCollected),
                                        style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isDark) Color(0xFF34D399) else Color(0xFF15803D)
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isDark) Color(0xFF381A09) else Color(0xFFFFF7ED),
                                border = BorderStroke(1.dp, if (isDark) Color(0xFFEA580C).copy(alpha = 0.55f) else Color(0xFFFED7AA)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "Receivables Due",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isDark) Color(0xFFFDBA74) else Color(0xFF9A3412)
                                    )
                                    Text(
                                        text = "$%,.2f".format(totalPending),
                                        style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isDark) Color(0xFFFB923C) else Color(0xFFC2410C)
                                    )
                                }
                            }
                        }

                        if (allInvoices.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Collection Rate",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "$collectionPct% collected ($paidCount/${allInvoices.size} paid)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = if (collectionPct >= 80) {
                                        if (isDark) Color(0xFF34D399) else Color(0xFF059669)
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                )
                            }
                            Spacer(modifier = Modifier.height(5.dp))
                            LinearProgressIndicator(
                                progress = { collectionFraction },
                                color = if (collectionPct >= 80) Color(0xFF10B981) else MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                gapSize = 0.dp,
                                drawStopIndicator = {},
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .testTag("invoice_collection_rate_bar")
                            )
                        }

                        if (overdueInvoices.isNotEmpty()) {
                            val nowMs = System.currentTimeMillis()
                            val aging30PlusCount = overdueInvoices.count { ((nowMs - it.dueDate) / 86_400_000L) > 30 }
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                onClick = { selectedFilter = if (selectedFilter == "OVERDUE") "ALL" else "OVERDUE" },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isDark) Color(0xFF450A14) else Color(0xFFFFF1F2),
                                border = BorderStroke(1.dp, Color(0xFFE11D48).copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("invoice_overdue_callout")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${overdueInvoices.size} Overdue • $%,.2f past due".format(overdueTotal),
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isDark) Color(0xFFFDA4AF) else Color(0xFFBE123C)
                                        )
                                        Text(
                                            text = buildString {
                                                if (aging30PlusCount > 0) append("$aging30PlusCount aged 30+d • ")
                                                append(if (selectedFilter == "OVERDUE") "Showing overdue • Tap to reset" else "Tap to filter ledger")
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = if (isDark) Color(0xFFFDA4AF).copy(alpha = 0.8f) else Color(0xFF9F1239)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    FilledTonalButton(
                                        onClick = { showOverdueBlastConfirm = true },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.height(34.dp).testTag("email_all_overdue_button")
                                    ) {
                                        Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Remind All", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }

                        if (showOverdueBlastConfirm) {
                            AlertDialog(
                                onDismissRequest = { showOverdueBlastConfirm = false },
                                title = { Text("Email Overdue Reminders?", fontWeight = FontWeight.Bold) },
                                text = {
                                    Text(
                                        "Send styled past-due balance reminders with direct funding details to ${overdueInvoices.size} overdue customer(s) ($%,.2f total)?".format(overdueTotal)
                                    )
                                },
                                confirmButton = {
                                    Button(
                                        onClick = {
                                            showOverdueBlastConfirm = false
                                            viewModel.dispatchOverdueInvoiceReminders(
                                                context = context,
                                                overdueInvoices = overdueInvoices,
                                                onNeedsCredentials = {
                                                    Toast.makeText(
                                                        context,
                                                        "Configure Direct Email in Settings to send batch reminders.",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                }
                                            )
                                        },
                                        modifier = Modifier.testTag("confirm_email_all_overdue_button")
                                    ) {
                                        Text("Send Reminders", fontWeight = FontWeight.Bold)
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showOverdueBlastConfirm = false }) {
                                        Text("Cancel")
                                    }
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showCreateInvoiceDialog = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(44.dp).testTag("create_new_invoice_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("New Invoice", maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = { showFundingSettingsDialog = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(44.dp).testTag("edit_funding_settings_button")
                            ) {
                                Icon(Icons.Default.Paid, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Zelle / Cash App", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        FilledTonalButton(
                            onClick = { showMonthlyBillingDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("bill_monthly_invoices_button")
                        ) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (monthlyPreview.customersDue.isNotEmpty()) {
                                    "Bill ${monthlyPreview.monthLabel} (${monthlyPreview.customersDue.size} due • $${"%,.0f".format(monthlyPreview.totalAmount)})"
                                } else {
                                    "All Active Customers Billed (${monthlyPreview.monthLabel})"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = "1st-of-month billing active ($formattedBillingFirst) • Strictly 1x/month per active pool.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("monthly_billing_rule_note")
                        )

                        if (duplicateInvoices.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().testTag("duplicate_invoices_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "${duplicateInvoices.size} duplicate invoice(s) detected",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(
                                        onClick = { viewModel.deduplicateDuplicateInvoices(silent = false) },
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier.height(36.dp).testTag("clean_duplicate_invoices_button")
                                    ) {
                                        Text("Clean Up", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Live Invoice Search Bar
        item {
            OutlinedTextField(
                value = invoiceSearchQuery,
                onValueChange = { invoiceSearchQuery = it },
                placeholder = { Text("Search customer, invoice #, or service...") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search Invoices",
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (invoiceSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { invoiceSearchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear Search",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("invoice_search_field")
            )
        }

        // Filter Chips with Live Counts
        item {
            val filterChips = listOf(
                "ALL" to "ALL (${allInvoices.size})",
                "PENDING" to "PENDING ($pendingCount)",
                "OVERDUE" to "OVERDUE (${overdueInvoices.size})",
                "PAID" to "PAID ($paidCount)"
            )
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filterChips, key = { it.first }) { (filter, label) ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = if (selectedFilter == filter) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        modifier = Modifier.testTag("filter_chip_$filter")
                    )
                }
                if (historyWindowDays > 0 && totalInvoiceCount > allInvoices.size) {
                    item(key = "archive_expand") {
                        FilterChip(
                            selected = false,
                            onClick = { viewModel.loadFullHistoryArchive() },
                            label = {
                                Text(
                                    text = "90d • Load All ($totalInvoiceCount)",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            modifier = Modifier.testTag("invoices_load_archive_chip")
                        )
                    }
                } else if (historyWindowDays == 0 && totalInvoiceCount > 25) {
                    item(key = "archive_collapse") {
                        FilterChip(
                            selected = true,
                            onClick = { viewModel.setHistoryWindowDays(com.example.util.DatabaseScalingHelper.DEFAULT_HISTORY_WINDOW_DAYS) },
                            label = {
                                Text(
                                    text = "All History • 90d",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            modifier = Modifier.testTag("invoices_window_90d_chip")
                        )
                    }
                }
            }
        }

        // Invoices List
        if (filteredInvoices.isEmpty()) {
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
                            imageVector = Icons.Default.Receipt,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("No $selectedFilter invoices found", fontWeight = FontWeight.Bold)
                        Text(
                            "Tap 'New Invoice' above to bill a pool customer.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredInvoices, key = { it.id }) { invoice ->
                InvoiceCard(
                    invoice = invoice,
                    onOpenCustomer = {
                        val match = customers.firstOrNull { it.id == invoice.customerId }
                            ?: customers.firstOrNull { it.name.equals(invoice.customerName, ignoreCase = true) }
                        if (match != null) {
                            viewModel.openCustomerProfile(match)
                        }
                    },
                    onEmailGraphicInvoice = {
                        viewModel.dispatchInvoiceEmail(
                            context = context,
                            invoice = invoice,
                            onNeedsCredentials = {
                                viewModel.notifyCustomerManagementMessage(
                                    "Add your App Password in Settings to send graphic invoices directly.",
                                    isError = true
                                )
                            }
                        )
                    },
                    onSharePaymentLink = {
                        com.example.util.IntentSafety.safeShareText(
                            context = context,
                            chooserTitle = "Share Zelle & Cash App Invoice",
                            text = com.example.util.DirectFundingPreferences.buildSharePaymentMessage(
                                invoice = invoice,
                                companyName = activeCompanyName,
                                fundingConfig = directFunding
                            )
                        )
                    },
                    onShowQr = { selectedQrInvoice = invoice },
                    onMarkPaid = { selectedMarkPaidInvoice = invoice },
                    onDeleteInvoice = { selectedDeleteInvoice = invoice },
                    onPreviewStatement = { selectedPreviewInvoice = invoice },
                    modifier = Modifier.testTag("invoice_card_${invoice.id}")
                )
            }
        }
    }

    selectedPreviewInvoice?.let { inv ->
        InvoiceStatementPreviewDialog(
            invoice = inv,
            companyName = activeCompanyName,
            fundingConfig = directFunding,
            onDismiss = { selectedPreviewInvoice = null },
            onEmail = {
                selectedPreviewInvoice = null
                viewModel.dispatchInvoiceEmail(
                    context = context,
                    invoice = inv,
                    onNeedsCredentials = {
                        viewModel.notifyCustomerManagementMessage(
                            "Add your App Password in Settings to send graphic invoices directly.",
                            isError = true
                        )
                    }
                )
            },
            onShareLink = {
                com.example.util.IntentSafety.safeShareText(
                    context = context,
                    chooserTitle = "Share Zelle & Cash App Invoice",
                    text = com.example.util.DirectFundingPreferences.buildSharePaymentMessage(
                        invoice = inv,
                        companyName = activeCompanyName,
                        fundingConfig = directFunding
                    )
                )
            },
            onShowQr = {
                selectedPreviewInvoice = null
                selectedQrInvoice = inv
            },
            onMarkPaid = {
                selectedPreviewInvoice = null
                selectedMarkPaidInvoice = inv
            },
            onPrintPdf = {
                val resolvedEmail = activeBranding.supportEmail.ifBlank {
                    stripeConfig?.companyEmail.orEmpty().ifBlank { com.example.data.model.EmailConfig.DEFAULT_SENDER_EMAIL }
                }
                val resolvedPhone = activeBranding.supportPhone.ifBlank {
                    stripeConfig?.companyPhone.orEmpty().ifBlank { "(813) 701-4485" }
                }
                com.example.util.BrandedPrintHelper.printInvoice(
                    context = context,
                    invoice = inv,
                    companyName = activeCompanyName,
                    senderEmail = resolvedEmail,
                    companyPhone = resolvedPhone,
                    branding = activeBranding,
                    fundingConfig = directFunding
                )
            }
        )
    }

    selectedDeleteInvoice?.let { inv ->
        AlertDialog(
            onDismissRequest = { selectedDeleteInvoice = null },
            title = { Text("Delete Invoice?", fontWeight = FontWeight.Bold) },
            text = {
                Text("Permanently remove ${inv.invoiceNumber} for ${inv.customerName} ($${"%.2f".format(inv.amount)}) from app, Wi-Fi portal, and cloud?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteInvoice(inv)
                        selectedDeleteInvoice = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_invoice_button")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedDeleteInvoice = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Create Invoice Dialog
    if (showCreateInvoiceDialog) {
        CreateInvoiceDialog(
            customers = customers,
            onDismiss = { showCreateInvoiceDialog = false },
            onConfirm = { custId, custName, custEmail, amount, desc ->
                viewModel.createInvoice(custId, custName, custEmail, amount, desc)
                showCreateInvoiceDialog = false
            }
        )
    }

    // Monthly Batch Billing Confirmation Dialog
    if (showMonthlyBillingDialog) {
        AlertDialog(
            onDismissRequest = { showMonthlyBillingDialog = false },
            modifier = Modifier.testTag("monthly_billing_dialog"),
            title = {
                Text(
                    text = "Bill ${monthlyPreview.monthLabel}",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Customers are billed strictly once per month on the 1st ($formattedBillingFirst) — service reports never create extra invoices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Invoice Date: $formattedBillingFirst (1st of Month)",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Ready to bill: ${monthlyPreview.customersDue.size} active pool(s)",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "Batch Total: $${"%,.2f".format(monthlyPreview.totalAmount)}",
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (monthlyPreview.alreadyBilledCount > 0) {
                                Text(
                                    text = "Already billed this month (skipped): ${monthlyPreview.alreadyBilledCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.generateMonthlyInvoicesForCurrentMonth()
                        showMonthlyBillingDialog = false
                    },
                    enabled = monthlyPreview.customersDue.isNotEmpty(),
                    modifier = Modifier.testTag("confirm_bill_monthly_button")
                ) {
                    Text("Issue ${monthlyPreview.customersDue.size} Invoice(s)")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMonthlyBillingDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Quick Edit Zelle & Cash App Direct Funding Dialog
    if (showFundingSettingsDialog) {
        var zelleInput by remember(directFunding.zelleHandle) { mutableStateOf(directFunding.zelleHandle) }
        var cashAppInput by remember(directFunding.cashAppTag) { mutableStateOf(directFunding.cashAppTag) }
        AlertDialog(
            onDismissRequest = { showFundingSettingsDialog = false },
            modifier = Modifier.testTag("direct_funding_settings_dialog"),
            title = { Text("Zelle & Cash App Funding", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Invoices temporarily default to Zelle & Cash App for zero-fee direct funding. Your Stripe settings remain safely preserved in Settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = zelleInput,
                        onValueChange = { zelleInput = it },
                        label = { Text("Zelle Email or Phone") },
                        placeholder = { Text("(813) 701-4485 or name@email.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("zelle_handle_dialog_input")
                    )
                    OutlinedTextField(
                        value = cashAppInput,
                        onValueChange = { cashAppInput = it },
                        label = { Text("Cash App \$Cashtag") },
                        placeholder = { Text("\$YourPoolBusiness") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("cashapp_tag_dialog_input")
                    )
                    TextButton(
                        onClick = {
                            com.example.util.IntentSafety.safeOpenUrl(context, "https://dashboard.stripe.com/")
                        },
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Icon(Icons.Default.Launch, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Stripe Hub (Secondary)", style = MaterialTheme.typography.labelMedium)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateDirectFundingSettings(zelleInput, cashAppInput)
                        showFundingSettingsDialog = false
                    },
                    modifier = Modifier.testTag("save_funding_dialog_button")
                ) {
                    Text("Save Funding Info")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFundingSettingsDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Zelle & Cash App Direct Pay / Scan Dialog
    selectedQrInvoice?.let { inv ->
        AlertDialog(
            onDismissRequest = { selectedQrInvoice = null },
            title = { Text("Zelle & Cash App Pay Info", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "$${"%.2f".format(Locale.US, inv.amount)}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${inv.customerName} • ${inv.invoiceNumber}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Zelle Recipient",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = directFunding.effectiveZelleHandle,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Text(
                                text = "Cash App",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF16A34A)
                            )
                            Text(
                                text = directFunding.normalizedCashAppTag.ifBlank { "Tap 'Zelle / Cash App' to add your \$Cashtag" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (directFunding.cashAppPayUrl.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                com.example.util.IntentSafety.safeOpenUrl(context, directFunding.cashAppPayUrl)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Launch, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Cash App (${directFunding.normalizedCashAppTag})")
                        }
                    }

                    Text(
                        text = "Ask customer to include ${inv.invoiceNumber} in their Zelle or Cash App memo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = { selectedQrInvoice = null }) {
                    Text("Done")
                }
            }
        )
    }

    // Mark Paid Dialog
    selectedMarkPaidInvoice?.let { inv ->
        var paymentMethod by remember(inv.id) {
            mutableStateOf(com.example.util.DirectFundingConfig.DEFAULT_MARK_PAID_METHOD)
        }
        AlertDialog(
            onDismissRequest = { selectedMarkPaidInvoice = null },
            title = { Text("Record Customer Payment", fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text("Invoice: ${inv.invoiceNumber} - $${"%.2f".format(Locale.US, inv.amount)}")
                    Text("Customer: ${inv.customerName}", style = MaterialTheme.typography.bodySmall)

                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Select Payment Method:", fontWeight = FontWeight.SemiBold)

                    com.example.util.DirectFundingPreferences.PAYMENT_METHOD_OPTIONS.forEach { method ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { paymentMethod = method }
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = paymentMethod == method,
                                onClick = { paymentMethod = method }
                            )
                            Text(
                                text = method,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (paymentMethod == method) FontWeight.Bold else FontWeight.Normal,
                                color = if (paymentMethod == method) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.markInvoicePaid(inv.id, paymentMethod)
                        selectedMarkPaidInvoice = null
                    },
                    modifier = Modifier.testTag("confirm_mark_paid_button")
                ) {
                    Text("Confirm Payment")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedMarkPaidInvoice = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

private data class InvoicePresetTemplate(
    val label: String,
    val description: String,
    val amount: Double? // null = use customer's monthly rate
)

private val INVOICE_PRESETS = listOf(
    InvoicePresetTemplate("Monthly Plan", "Monthly Weekly Pool Maintenance & Chemical Service", null),
    InvoicePresetTemplate("Filter Clean • $145", "Full Cartridge / DE Filter Disassembly & Deep Clean", 145.0),
    InvoicePresetTemplate("Salt Cell • $95", "Salt Chlorinator Cell Descaling & Acid Wash Service", 95.0),
    InvoicePresetTemplate("Pump Repair • $285", "Pool Pump / Motor Diagnostic, Seal & Repair Service", 285.0),
    InvoicePresetTemplate("Green-to-Clean • $325", "Algae Remediation, Heavy Shock & Multi-Pass Vacuum Recovery", 325.0)
)

private fun invoiceCustomerInitials(name: String): String {
    val parts = name.trim().split(" ").filter { it.isNotBlank() && it.any(Char::isLetterOrDigit) }
    return when {
        parts.size >= 2 -> "${parts[0].first().uppercase()}${parts[1].first().uppercase()}"
        parts.isNotEmpty() -> parts[0].take(2).uppercase()
        else -> "RP"
    }
}

private fun invoiceDueCountdown(invoice: Invoice): Pair<String, Color> {
    if (invoice.status.equals("PAID", ignoreCase = true)) {
        return "Settled ✓" to Color(0xFF059669)
    }
    val now = System.currentTimeMillis()
    val diffDays = ((invoice.dueDate - now) / 86_400_000L).toInt()
    return when {
        invoice.status.equals("OVERDUE", ignoreCase = true) || diffDays < 0 ->
            "${abs(diffDays).coerceAtLeast(1)}d Overdue" to Color(0xFFDC2626)
        diffDays == 0 -> "Due Today" to Color(0xFFD97706)
        diffDays <= 4 -> "Due in ${diffDays}d" to Color(0xFFD97706)
        else -> "Due in ${diffDays}d" to Color(0xFF0284C7)
    }
}

@Composable
fun InvoiceCard(
    invoice: Invoice,
    onEmailGraphicInvoice: () -> Unit,
    onSharePaymentLink: () -> Unit,
    onShowQr: () -> Unit,
    onMarkPaid: () -> Unit,
    onDeleteInvoice: () -> Unit,
    onPreviewStatement: () -> Unit = {},
    onOpenCustomer: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val themeMode = com.example.ui.theme.LocalAppThemeMode.current
    val dateFormat = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }
    val dueDateStr = remember(invoice.dueDate) { dateFormat.format(Date(invoice.dueDate)) }
    val statusUpper = invoice.status.uppercase()
    val isPaid = statusUpper == "PAID"
    val isOverdue = statusUpper == "OVERDUE" || (!isPaid && invoice.dueDate < System.currentTimeMillis())

    val accentColors = when {
        isPaid -> listOf(Color(0xFF059669), Color(0xFF10B981), Color(0xFF34D399))
        isOverdue -> listOf(Color(0xFFDC2626), Color(0xFFF43F5E), Color(0xFFFB7185))
        else -> com.example.ui.theme.resolveCardHeroGradientColors(themeMode, isDark)
    }
    val primaryAccent = accentColors[1]
    val (duePillText, duePillColor) = remember(invoice.status, invoice.dueDate) {
        invoiceDueCountdown(invoice)
    }
    val initials = remember(invoice.customerName) { invoiceCustomerInitials(invoice.customerName) }

    ElevatedCard(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 3.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable { onPreviewStatement() }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Bold Status-Matched Top Gradient Ribbon
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .background(Brush.horizontalGradient(accentColors))
            )

            Column(modifier = Modifier.padding(14.dp)) {
                // Header: Customer Medallion + Invoice Number + Status Seal + Delete
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .let { base ->
                                if (onOpenCustomer != null) {
                                    base.clickable { onOpenCustomer() }
                                } else base
                            }
                            .padding(end = 6.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(accentColors.take(2)))
                        ) {
                            Text(
                                text = initials,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Black,
                                color = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = invoice.customerName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (onOpenCustomer != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = invoice.invoiceNumber,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.5.sp
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = "Due $dueDateStr",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = primaryAccent.copy(alpha = if (isDark) 0.22f else 0.13f),
                            border = BorderStroke(1.dp, primaryAccent.copy(alpha = 0.45f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPaid) Icons.Default.Verified else Icons.Default.Schedule,
                                    contentDescription = null,
                                    tint = primaryAccent,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isOverdue) "OVERDUE" else statusUpper,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                    fontWeight = FontWeight.Black,
                                    color = primaryAccent,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        IconButton(
                            onClick = onDeleteInvoice,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("delete_invoice_${invoice.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Delete Invoice",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Hero Financial Ticket Strip
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isDark) primaryAccent.copy(alpha = 0.12f) else primaryAccent.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, primaryAccent.copy(alpha = 0.22f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = if (isPaid) "AMOUNT COLLECTED" else "BALANCE DUE",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        letterSpacing = 0.8.sp
                                    ),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "$${"%.2f".format(Locale.US, invoice.amount)}",
                                    style = MaterialTheme.typography.headlineSmall.copy(fontSize = 25.sp),
                                    fontWeight = FontWeight.Black,
                                    color = primaryAccent
                                )
                            }

                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = duePillColor.copy(alpha = if (isDark) 0.24f else 0.14f)
                                ) {
                                    Text(
                                        text = duePillText,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = duePillColor,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                if (invoice.paymentMethod.isNotBlank()) {
                                    Text(
                                        text = invoice.paymentMethod,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (invoice.description.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            HorizontalDivider(color = primaryAccent.copy(alpha = 0.14f))
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = invoice.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "View ›",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = primaryAccent
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Action Rail (Balanced 2x2 when unpaid, roomy 3-button row when paid)
                if (!isPaid) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onEmailGraphicInvoice,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("email_invoice_${invoice.id}")
                            ) {
                                Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Email", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }

                            Button(
                                onClick = onMarkPaid,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("mark_paid_button_${invoice.id}")
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Mark Paid", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onSharePaymentLink,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("share_stripe_link_${invoice.id}")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Share Link", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }

                            OutlinedButton(
                                onClick = onShowQr,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("qr_invoice_${invoice.id}")
                            ) {
                                Icon(Icons.Default.QrCode, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("QR Scan", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onEmailGraphicInvoice,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .testTag("email_invoice_${invoice.id}")
                        ) {
                            Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Email", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }

                        OutlinedButton(
                            onClick = onSharePaymentLink,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .testTag("share_stripe_link_${invoice.id}")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Link", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }

                        OutlinedButton(
                            onClick = onShowQr,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .testTag("qr_invoice_${invoice.id}")
                        ) {
                            Icon(Icons.Default.QrCode, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Scan", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InvoiceStatementPreviewDialog(
    invoice: Invoice,
    companyName: String,
    fundingConfig: com.example.util.DirectFundingConfig,
    onDismiss: () -> Unit,
    onEmail: () -> Unit,
    onShareLink: () -> Unit,
    onShowQr: () -> Unit,
    onMarkPaid: () -> Unit,
    onPrintPdf: () -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy", Locale.US) }
    val issueStr = remember(invoice.issueDate) { dateFmt.format(Date(invoice.issueDate)) }
    val dueStr = remember(invoice.dueDate) { dateFmt.format(Date(invoice.dueDate)) }
    val isPaid = invoice.status.equals("PAID", ignoreCase = true)
    val isOverdue = invoice.status.equals("OVERDUE", ignoreCase = true) || (!isPaid && invoice.dueDate < System.currentTimeMillis())

    val headerGradient = when {
        isPaid -> Brush.linearGradient(listOf(Color(0xFF064E3B), Color(0xFF059669), Color(0xFF10B981)))
        isOverdue -> Brush.linearGradient(listOf(Color(0xFF7F1D1D), Color(0xFFB91C1C), Color(0xFFE11D48)))
        else -> Brush.linearGradient(
            com.example.ui.theme.resolveCardHeroGradientColors(
                com.example.ui.theme.LocalAppThemeMode.current,
                com.example.ui.theme.LocalIsDarkTheme.current
            )
        )
    }
    val statusBadgeText = if (isPaid) "PAID IN FULL" else if (isOverdue) "PAST DUE" else "PAYMENT DUE"

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            shadowElevation = 12.dp,
            modifier = Modifier
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .fillMaxWidth(0.94f)
                .widthIn(max = 560.dp)
                .fillMaxHeight(0.90f)
                .testTag("invoice_statement_preview_dialog")
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                // Branded Executive Statement Banner (Pinned at top so badge & close button never clip)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerGradient)
                        .padding(horizontal = 18.dp, vertical = 16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.White.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = statusBadgeText,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        letterSpacing = 0.9.sp
                                    ),
                                    fontWeight = FontWeight.Black,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close Statement",
                                    tint = Color.White
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = companyName,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFBAE6FD)
                                )
                                Text(
                                    text = invoice.invoiceNumber,
                                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace),
                                    fontWeight = FontWeight.Black,
                                    color = Color.White
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (isPaid) "PAID" else "TOTAL DUE",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                                Text(
                                    text = "$${"%.2f".format(Locale.US, invoice.amount)}",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                // Statement Body (Scrollable independently below pinned header)
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Bill To + Dates Grid
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "BILL TO",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = invoice.customerName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    if (invoice.customerEmail.isNotBlank()) {
                                        Text(
                                            text = invoice.customerEmail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "ISSUED / DUE",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = issueStr,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Due $dueStr",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isOverdue) Color(0xFFDC2626) else MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    // Line Item Table
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "SERVICE DESCRIPTION",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "AMOUNT",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = invoice.description.ifBlank { "Pool Maintenance Service" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "$${"%.2f".format(Locale.US, invoice.amount)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Payment Rail: ${invoice.paymentMethod.ifBlank { com.example.util.DirectFundingConfig.DEFAULT_PAYMENT_METHOD }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Total $${"%.2f".format(Locale.US, invoice.amount)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    if (!isPaid) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "PREFERRED FUNDING: ZELLE & CASH APP",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Zelle: ${fundingConfig.effectiveZelleHandle}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (fundingConfig.normalizedCashAppTag.isNotEmpty()) {
                                        "Cash App: ${fundingConfig.normalizedCashAppTag}"
                                    } else {
                                        "Cash App: Accepted (add your \$Cashtag in Funding Info)"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    // Statement Actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onEmail,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Email Invoice",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        FilledTonalButton(
                            onClick = onShowQr,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.QrCode, contentDescription = "Show QR", modifier = Modifier.size(19.dp))
                        }
                        OutlinedButton(
                            onClick = onShareLink,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share Link", modifier = Modifier.size(19.dp))
                        }
                    }

                    OutlinedButton(
                        onClick = onPrintPdf,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("print_pdf_invoice_button")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = "Print or Save Branded PDF", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Print / Save Branded PDF", fontWeight = FontWeight.Bold)
                    }

                    if (!isPaid) {
                        FilledTonalButton(
                            onClick = onMarkPaid,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = Color(0xFFDCFCE7),
                                contentColor = Color(0xFF065F46)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Record Payment / Mark Paid", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateInvoiceDialog(
    customers: List<com.example.data.model.Customer>,
    onDismiss: () -> Unit,
    onConfirm: (customerId: String, customerName: String, customerEmail: String, amount: Double, desc: String) -> Unit
) {
    var selectedCustomer by remember { mutableStateOf(customers.firstOrNull()) }
    var customerDropdownExpanded by remember { mutableStateOf(false) }
    var amountText by remember { mutableStateOf(selectedCustomer?.monthlyRate?.toString() ?: "165.00") }
    var description by remember { mutableStateOf("Monthly Pool Maintenance & Chemical Service") }

    val previewAmount = amountText.toDoubleOrNull() ?: selectedCustomer?.monthlyRate ?: 0.0
    val previewInvoiceNo = remember { "INV-${(System.currentTimeMillis() % 1_000_000L).toString().padStart(6, '0')}" }
    val previewDueStr = remember {
        SimpleDateFormat("MMM d", Locale.US).format(Date(System.currentTimeMillis() + 14L * 86_400_000L))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            shadowElevation = 12.dp,
            modifier = Modifier
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .fillMaxWidth(0.94f)
                .widthIn(max = 560.dp)
                .fillMaxHeight(0.90f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // Branded Ocean Gradient Studio Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF040D21), Color(0xFF0B2562), Color(0xFF0284C7))
                            )
                        )
                        .padding(horizontal = 18.dp, vertical = 16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFF38BDF8).copy(alpha = 0.22f),
                                    border = BorderStroke(1.dp, Color(0xFF7DD3FC).copy(alpha = 0.45f)),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Receipt,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Create Customer Invoice",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "Zelle & Cash App Funding • Branded Receipt",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFBAE6FD)
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                            }
                        }

                        // Live Invoice Ticket Preview
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "$previewInvoiceNo • Due $previewDueStr",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp
                                        ),
                                        color = Color(0xFF7DD3FC),
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = selectedCustomer?.name ?: "Select a Pool Customer",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = description.ifBlank { "Pool Maintenance Service" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.8f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "$${"%.2f".format(Locale.US, previewAmount)}",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Black,
                                        color = Color(0xFF6EE7B7)
                                    )
                                    Text(
                                        text = "Zelle / Cash App",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                        color = Color(0xFFBAE6FD),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // Form Body
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Quick-Fill Service Presets
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Quick-Fill Service Presets",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(INVOICE_PRESETS) { preset ->
                                Surface(
                                    onClick = {
                                        description = preset.description
                                        val nextAmt = preset.amount ?: selectedCustomer?.monthlyRate ?: 165.0
                                        amountText = "%.2f".format(Locale.US, nextAmt)
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                                ) {
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Customer selector
                    ExposedDropdownMenuBox(
                        expanded = customerDropdownExpanded,
                        onExpandedChange = { customerDropdownExpanded = !customerDropdownExpanded }
                    ) {
                        OutlinedTextField(
                            value = selectedCustomer?.name ?: "Select Customer",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Customer") },
                            supportingText = selectedCustomer?.email?.takeIf { it.isNotBlank() }?.let { email ->
                                { Text("Receipt email: $email", fontSize = 11.sp) }
                            },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = customerDropdownExpanded) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .menuAnchor()
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = customerDropdownExpanded,
                            onDismissRequest = { customerDropdownExpanded = false }
                        ) {
                            customers.forEach { c ->
                                DropdownMenuItem(
                                    text = { Text("${c.name} ($${c.monthlyRate.toInt()}/mo)") },
                                    onClick = {
                                        selectedCustomer = c
                                        amountText = "%.2f".format(Locale.US, c.monthlyRate)
                                        customerDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Invoice Amount ($)") },
                        prefix = { Text("$", fontWeight = FontWeight.Bold) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("invoice_amount_input")
                    )

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Service Description") },
                        minLines = 2,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("invoice_description_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(0.8f)
                                .height(48.dp)
                        ) {
                            Text("Cancel", fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = {
                                val c = selectedCustomer ?: return@Button
                                val amt = amountText.toDoubleOrNull() ?: c.monthlyRate
                                onConfirm(c.id, c.name, c.email, amt, description)
                            },
                            enabled = selectedCustomer != null && amountText.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                                .testTag("submit_create_invoice_button")
                        ) {
                            Icon(Icons.Default.CreditCard, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Generate & Issue", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }
}
