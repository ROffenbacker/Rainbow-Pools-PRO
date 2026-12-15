package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CompanyChemicalParameters
import com.example.data.model.ServiceReport
import com.example.ui.MainViewModel
import com.example.ui.components.PortalBillingAndEstimatesSection
import com.example.ui.components.PortalCommercialComplianceSection
import com.example.ui.components.PortalEquipmentAndRecommendationsSection
import com.example.ui.components.PortalLatestSparklingReportCard
import com.example.ui.components.PortalSelfServiceControlsSection
import com.example.ui.components.PortalServicePhotosGalleryCard
import com.example.ui.components.PortalTechnicianEtaCard
import com.example.util.CustomerPortalEngine
import com.example.util.CustomerPortalExporter
import com.example.util.ReportShareHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CustomerPortalScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val allCustomers by viewModel.allCustomers.collectAsState()
    val activeCustomer by viewModel.activePortalCustomer.collectAsState()
    val allReports by viewModel.allReports.collectAsState()
    val allInvoices by viewModel.allInvoices.collectAsState()
    val allWorkOrders by viewModel.allWorkOrders.collectAsState()
    val allTechnicians by viewModel.allTechnicians.collectAsState()
    val allPoolEquipment by viewModel.allPoolEquipment.collectAsState()
    val allBodiesOfWater by viewModel.allBodiesOfWater.collectAsState()
    val companyParams by viewModel.companyParameters.collectAsState()
    val emailConfig by viewModel.emailConfig.collectAsState()
    val activeBranding by viewModel.activeBranding.collectAsState()
    val hasAdminAccess by viewModel.hasAdminAccess.collectAsState()

    var customerDropdownExpanded by remember { mutableStateOf(false) }
    var selectedPortalTab by remember { mutableIntStateOf(0) }
    var pendingShareReport by remember { mutableStateOf<ServiceReport?>(null) }
    var prefillRequestCategory by remember { mutableStateOf("") }
    var prefillRequestDetails by remember { mutableStateOf("") }
    var prefsVersion by remember { mutableIntStateOf(0) }

    val customer = activeCustomer ?: allCustomers.firstOrNull()

    if (customer == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("No customer accounts available. Add customers in the Accounts tab.")
        }
        return
    }

    val brandName = activeBranding.companyName.ifBlank { "Rainbow Pools" }
    val supportPhone = activeBranding.supportPhone.ifBlank { "(555) 438-7665" }
    val supportEmail = activeBranding.supportEmail.ifBlank { emailConfig.senderEmail }

    val customerReports = remember(allReports, customer.id) {
        allReports.filter { it.customerId == customer.id }.sortedByDescending { it.serviceTimestamp }
    }
    val customerInvoices = remember(allInvoices, customer.id) {
        allInvoices.filter { it.customerId == customer.id }
    }
    val customerWorkOrders = remember(allWorkOrders, customer.id) {
        allWorkOrders.filter { it.customerId == customer.id }
    }
    val customerEquipment = remember(allPoolEquipment, customer.id) {
        allPoolEquipment.filter { it.customerId == customer.id }
    }
    val customerBodies = remember(allBodiesOfWater, customer.id) {
        allBodiesOfWater.filter { it.customerId == customer.id }
    }
    val latestReport = customerReports.firstOrNull()

    val pendingTotal = remember(customerInvoices) {
        customerInvoices.filter { !it.status.equals("PAID", ignoreCase = true) }.sumOf { it.amount }
    }
    val awaitingEstimatesCount = remember(customerWorkOrders) {
        customerWorkOrders.count {
            !it.status.equals("ARCHIVED", ignoreCase = true) &&
                CustomerPortalEngine.resolveEstimatePortalStatus(it) == com.example.util.PortalEstimateStatus.AWAITING_APPROVAL
        }
    }

    val arrivalEstimate = remember(customer, allCustomers, allTechnicians, allReports) {
        CustomerPortalEngine.computeCustomerArrivalEstimate(
            customer = customer,
            allCustomers = allCustomers,
            allTechnicians = allTechnicians,
            allReports = allReports
        )
    }

    val maintenanceRecommendations = remember(customer, customerReports, customerEquipment, companyParams) {
        CustomerPortalEngine.buildMaintenanceRecommendations(
            customer = customer,
            reports = customerReports,
            equipmentList = customerEquipment,
            companyParams = companyParams
        )
    }

    val managedProperties = remember(customer, allCustomers) {
        CustomerPortalEngine.findManagedProperties(customer, allCustomers)
    }
    val isCommercialPortal = remember(customer, customerBodies, managedProperties) {
        CustomerPortalEngine.isCommercialAccount(customer, customerBodies) || managedProperties.size > 1
    }
    val complianceSummary = remember(customer, customerReports, customerBodies) {
        CustomerPortalEngine.evaluateCommercialCompliance(
            customer = customer,
            reports = customerReports,
            bodiesOfWater = customerBodies
        )
    }

    val vacationNotice = remember(customer.id, prefsVersion) {
        CustomerPortalEngine.loadVacationNotice(context, customer.id)
    }
    val autopaySettings = remember(customer.id, prefsVersion) {
        CustomerPortalEngine.loadAutopaySettings(context, customer.id)
    }

    val tabs = remember(customerReports.size, customerEquipment.size, pendingTotal, awaitingEstimatesCount, isCommercialPortal) {
        buildList {
            add("Pool & Visits (${customerReports.size})")
            add("Equipment (${customerEquipment.size})")
            val billingLabel = if (awaitingEstimatesCount > 0) {
                "Billing • $awaitingEstimatesCount Est."
            } else {
                "Billing ($${pendingTotal.toInt()})"
            }
            add(billingLabel)
            add("Requests & Access")
            if (isCommercialPortal) {
                add("Commercial")
            }
        }
    }
    val safeTabIndex = selectedPortalTab.coerceIn(0, tabs.lastIndex)

    fun exportAndShareServiceReportPdf(report: ServiceReport) {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                CustomerPortalExporter.exportBrandedServiceReportPdf(
                    context = context,
                    customer = customer,
                    report = report,
                    branding = activeBranding,
                    companyParams = companyParams
                )
            }
            result.onSuccess { uri ->
                CustomerPortalExporter.shareExportedDocument(
                    context = context,
                    uri = uri,
                    mimeType = "application/pdf",
                    subject = "$brandName Pool Service Report — ${customer.name}",
                    chooserTitle = "Download or Share Branded Pool Service Report"
                )
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    "Unable to generate PDF report: ${err.localizedMessage ?: "Storage error"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Branded Portal Hero Banner
        item(key = "portal_hero") {
            val portalHeroColors = com.example.ui.theme.resolveCardHeroGradientColors(
                com.example.ui.theme.LocalAppThemeMode.current,
                com.example.ui.theme.LocalIsDarkTheme.current
            )
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = portalHeroColors.first(),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rainbow_portal_hero")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(portalHeroColors))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isCommercialPortal) Icons.Default.Apartment else Icons.Default.WaterDrop,
                                    contentDescription = brandName,
                                    tint = Color(0xFF00E5FF),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = brandName.uppercase(Locale.US),
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.5.sp
                                )
                                Text(
                                    text = activeBranding.customerPortalTitle.ifBlank { "Premium Customer Service & Water Quality Portal" },
                                    color = Color.White.copy(alpha = 0.85f),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }

                        if (isCommercialPortal) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.White.copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = "COMMERCIAL AQUATIC ACCOUNT • ${managedProperties.size} PROPERT${if (managedProperties.size == 1) "Y" else "IES"}",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Customer Switcher
                        Box {
                            Surface(
                                onClick = { customerDropdownExpanded = true },
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White.copy(alpha = 0.2f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Viewing as: ${customer.commercialFacilityName.ifBlank { customer.name }}",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = if (customerDropdownExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = "Switch customer",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = customerDropdownExpanded,
                                onDismissRequest = { customerDropdownExpanded = false },
                                modifier = Modifier.widthIn(min = 240.dp)
                            ) {
                                allCustomers.forEach { c ->
                                    val isCurrent = c.id == customer.id
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(
                                                    text = c.name,
                                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                )
                                                if (c.propertyType.equals("COMMERCIAL", ignoreCase = true) || c.commercialFacilityName.isNotBlank()) {
                                                    Text(
                                                        text = "Commercial • ${c.commercialFacilityName.ifBlank { c.address }}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        },
                                        trailingIcon = if (isCurrent) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = "Selected",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        } else null,
                                        onClick = {
                                            viewModel.setPortalCustomer(c)
                                            customerDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Portal Navigation Tabs
        item(key = "portal_tabs") {
            ScrollableTabRow(
                selectedTabIndex = safeTabIndex,
                edgePadding = 4.dp,
                containerColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .testTag("portal_tab_row")
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = safeTabIndex == index,
                        onClick = { selectedPortalTab = index },
                        text = {
                            Text(
                                text = title,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }
        }

        when (safeTabIndex) {
            // Tab 0: Pool Health, Sparkling Report + Chemistry Gauges, Arrival ETA, Photos & Visit History
            0 -> {
                item(key = "eta_card") {
                    PortalTechnicianEtaCard(
                        arrival = arrivalEstimate,
                        vacationNotice = vacationNotice
                    )
                }

                item(key = "sparkling_report") {
                    PortalLatestSparklingReportCard(
                        customer = customer,
                        latestReport = latestReport,
                        branding = activeBranding,
                        companyParams = companyParams,
                        onDownloadPdf = { report -> exportAndShareServiceReportPdf(report) },
                        onShareReport = { report ->
                            viewModel.dispatchServiceReportEmail(
                                context = context,
                                report = report,
                                customerEmail = customer.email,
                                onNeedsCredentials = { pendingShareReport = report }
                            )
                        }
                    )
                }

                item(key = "service_photos_gallery") {
                    PortalServicePhotosGalleryCard(
                        reports = customerReports,
                        equipmentList = customerEquipment
                    )
                }

                item(key = "history_heading") {
                    Text(
                        text = "Chemistry & Visit History (${customerReports.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                if (customerReports.isEmpty()) {
                    item(key = "empty_reports") {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(38.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("No service visits logged yet", fontWeight = FontWeight.Bold)
                                Text(
                                    text = "When $brandName services your pool, full chemistry readings, checklists, photos, and downloadable PDFs will appear here.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                } else {
                    items(customerReports, key = { it.id }) { report ->
                        PortalServiceReportCard(
                            report = report,
                            onDownloadPdf = { exportAndShareServiceReportPdf(report) },
                            onShare = {
                                viewModel.dispatchServiceReportEmail(
                                    context = context,
                                    report = report,
                                    customerEmail = customer.email,
                                    onNeedsCredentials = { pendingShareReport = report }
                                )
                            },
                            companyParams = companyParams,
                            modifier = Modifier.testTag("portal_report_card_${report.id}")
                        )
                    }
                }
            }

            // Tab 1: Equipment System & Maintenance Recommendations
            1 -> {
                item(key = "equipment_and_recs") {
                    PortalEquipmentAndRecommendationsSection(
                        customer = customer,
                        equipmentList = customerEquipment,
                        recommendations = maintenanceRecommendations,
                        onRequestRecommendedService = { rec ->
                            prefillRequestCategory = rec.suggestedRequestCategory
                            prefillRequestDetails = "Regarding recommendation: ${rec.title} — ${rec.detail}"
                            selectedPortalTab = 3
                        }
                    )
                }
            }

            // Tab 2: Billing, Invoices, Repair Estimates & Digital Approval + Autopay
            2 -> {
                item(key = "billing_inbox") {
                    PortalBillingAndEstimatesSection(
                        customer = customer,
                        invoices = customerInvoices,
                        workOrders = customerWorkOrders,
                        autopaySettings = autopaySettings,
                        onPayInvoice = { inv ->
                            val url = ReportShareHelper.sanitizeHttpUrl(
                                inv?.stripeCheckoutUrl,
                                "https://checkout.stripe.com/"
                            )
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        },
                        onApproveEstimate = { wo, signerName, signatureStrokeData ->
                            viewModel.approveRepairEstimateFromPortal(wo, signerName, signatureStrokeData)
                        },
                        onRequestEstimateChanges = { wo, reason ->
                            viewModel.requestEstimateChangesFromPortal(wo, reason)
                        },
                        onSaveAutopay = { settings ->
                            viewModel.saveCustomerAutopaySettings(customer.id, settings)
                            prefsVersion++
                        }
                    )
                }
            }

            // Tab 3: Service Requests, Gate-Access Updates & Vacation Notifications + Direct Office Contact
            3 -> {
                item(key = "self_service_controls") {
                    PortalSelfServiceControlsSection(
                        customer = customer,
                        vacationNotice = vacationNotice,
                        prefillRequestCategory = prefillRequestCategory,
                        prefillRequestDetails = prefillRequestDetails,
                        brandName = brandName,
                        onSubmitServiceRequest = { cat, prefDate, details ->
                            viewModel.submitStructuredPortalServiceRequest(
                                customerId = customer.id,
                                category = cat,
                                preferredDate = prefDate,
                                details = details
                            )
                            prefillRequestCategory = ""
                            prefillRequestDetails = ""
                        },
                        onUpdateGateAccess = { code, accessNotes, pet ->
                            viewModel.updateCustomerGateAccessFromPortal(
                                customerId = customer.id,
                                gateCode = code,
                                accessNotes = accessNotes,
                                petWarning = pet
                            )
                        },
                        onSaveVacationNotice = { notice ->
                            viewModel.saveCustomerVacationNotice(customer.id, notice)
                            prefsVersion++
                        }
                    )
                }

                item(key = "direct_contact_row") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { com.example.util.IntentSafety.safeDialPhone(context, supportPhone) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Call Office", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
                        }

                        OutlinedButton(
                            onClick = { com.example.util.IntentSafety.safeSendEmail(context, supportEmail) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Email Us", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Tab 4 (Commercial): Multi-Property Management & Downloadable Compliance Records
            4 -> {
                item(key = "commercial_suite") {
                    PortalCommercialComplianceSection(
                        activeCustomer = customer,
                        managedProperties = managedProperties,
                        bodiesOfWater = customerBodies,
                        complianceSummary = complianceSummary,
                        onSelectProperty = { prop -> viewModel.setPortalCustomer(prop) },
                        onDownloadCompliancePdf = {
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    CustomerPortalExporter.exportCommercialCompliancePdf(
                                        context = context,
                                        customer = customer,
                                        summary = complianceSummary,
                                        bodiesOfWater = customerBodies,
                                        branding = activeBranding
                                    )
                                }
                                res.onSuccess { uri ->
                                    CustomerPortalExporter.shareExportedDocument(
                                        context = context,
                                        uri = uri,
                                        mimeType = "application/pdf",
                                        subject = "Commercial Aquatic Compliance Log — ${complianceSummary.facilityName}",
                                        chooserTitle = "Download or Share Compliance PDF"
                                    )
                                }.onFailure { err ->
                                    Toast.makeText(context, "Compliance PDF error: ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        onDownloadComplianceCsv = {
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    CustomerPortalExporter.exportCommercialComplianceCsv(
                                        context = context,
                                        summary = complianceSummary
                                    )
                                }
                                res.onSuccess { uri ->
                                    CustomerPortalExporter.shareExportedDocument(
                                        context = context,
                                        uri = uri,
                                        mimeType = "text/csv",
                                        subject = "Commercial Aquatic Compliance CSV — ${complianceSummary.facilityName}",
                                        chooserTitle = "Export Compliance CSV"
                                    )
                                }.onFailure { err ->
                                    Toast.makeText(context, "Compliance CSV error: ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    pendingShareReport?.let { fallbackReport ->
        DirectEmailSetupPromptDialog(
            senderEmail = emailConfig.senderEmail,
            hasAdminAccess = hasAdminAccess,
            onDismiss = { pendingShareReport = null },
            onOpenSettings = {
                pendingShareReport = null
                viewModel.navigateTo(com.example.ui.NavigationDestination.SETTINGS)
            },
            onUseShareChooser = {
                pendingShareReport = null
                ReportShareHelper.shareReport(
                    context = context,
                    report = fallbackReport,
                    companyName = brandName,
                    customerEmail = customer.email,
                    parameters = companyParams,
                    senderEmail = emailConfig.senderEmail
                )
            }
        )
    }
}

@Composable
fun PortalServiceReportCard(
    report: ServiceReport,
    onDownloadPdf: () -> Unit,
    onShare: () -> Unit,
    companyParams: CompanyChemicalParameters = CompanyChemicalParameters(),
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val dateFormat = remember { SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault()) }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = dateFormat.format(Date(report.serviceTimestamp)),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Serviced by: ${report.technicianName}${if (report.bodyOfWaterName.isNotBlank()) " • ${report.bodyOfWaterName}" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xFFE8F5E9)
                ) {
                    Text(
                        text = report.waterClarity,
                        color = Color(0xFF2E7D32),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .padding(10.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    ChemMetric("Chlorine", "${report.freeChlorine} ppm")
                    ChemMetric("pH", "${report.pH}")
                    ChemMetric("Alk", "${report.totalAlkalinity}")
                    ChemMetric("CYA", "${report.cyanuricAcid}")
                    ChemMetric("PSI", "${report.filterPressurePsi}")
                }
            }

            if (report.technicianNotes.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Technician Notes: \"${report.technicianNotes}\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    Text(
                        text = "Chemicals Added:",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelMedium
                    )
                    val chems = buildList {
                        if (report.liquidChlorineOz > 0) add("${companyParams.formatLiquidChlorine(report.liquidChlorineOz)} Liquid Chlorine")
                        if (report.muriaticAcidOz > 0) add("${companyParams.formatMuriaticAcid(report.muriaticAcidOz)} Muriatic Acid")
                        if (report.trichlorTabsCount > 0) add("${report.trichlorTabsCount} Trichlor Tabs")
                        if (report.shockLbs > 0) add("${companyParams.formatShock(report.shockLbs)} Cal-Hypo Shock")
                        if (report.bakingSodaLbs > 0) add("${companyParams.formatBakingSoda(report.bakingSodaLbs)} Sodium Bicarbonate")
                        if (report.saltLbs > 0) add("${companyParams.formatSalt(report.saltLbs)} Solar Pool Salt")
                        if (isEmpty()) add("Water in balance — routine sanitation only")
                    }
                    chems.forEach { Text(text = "• $it", style = MaterialTheme.typography.bodySmall) }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Completed Checklist:",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val checks = buildList {
                        if (report.skimmerBasketsEmptied) add("Skimmer baskets emptied")
                        if (report.pumpBasketEmptied) add("Pump strainer basket cleared")
                        if (report.surfaceSkimmed) add("Pool surface netted & skimmed")
                        if (report.wallsBrushed) add("Walls & tile brushed")
                        if (report.vacuumedOrRoboticChecked) add("Floor vacuumed / cleaner inspected")
                        if (report.equipmentInspected) add("Equipment inspected for leaks")
                        if (report.gateLockedOnDeparture) add("Yard gate securely latched & locked")
                    }
                    checks.forEach { checkLabel ->
                        Row(
                            modifier = Modifier.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF16A34A),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(checkLabel, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "Show Less" else "Checklist & Chemicals")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDownloadPdf) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Download Branded PDF Report",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onShare) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share Report",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ChemMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
    }
}
