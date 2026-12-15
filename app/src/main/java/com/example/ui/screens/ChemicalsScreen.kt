package com.example.ui.screens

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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Switch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.example.data.model.CompanyChemicalParameters
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.ChemicalInventoryItem
import com.example.ui.MainViewModel
import com.example.ui.components.ChemicalProductThumbnail
import com.example.ui.theme.LocalIsDarkTheme
import com.example.util.IntentSafety
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

private enum class ChemicalsTab(
    val label: String,
    val testTag: String
) {
    STOCK("Stock", "chem_tab_stock"),
    USAGE("Usage", "chem_tab_usage"),
    UNITS("Units", "chem_tab_units"),
    FORMULAS("Formulas", "chem_tab_formulas")
}

@Composable
fun ChemicalsScreen(
    viewModel: MainViewModel,
    hasAdminAccess: Boolean = true,
    modifier: Modifier = Modifier
) {
    val chemicalInventory by viewModel.chemicalInventory.collectAsState()
    val allReports by viewModel.allReports.collectAsState()
    val companyParams by viewModel.companyParameters.collectAsState()
    val technicians by viewModel.allTechnicians.collectAsState()

    ChemicalsScreenContent(
        chemicalInventory = chemicalInventory,
        allReports = allReports,
        companyParams = companyParams,
        hasAdminAccess = hasAdminAccess,
        onUpdateChemicalStock = { id, newQuantity -> viewModel.updateChemicalStock(id, newQuantity) },
        onRestockChemical = { id, amount -> viewModel.restockChemical(id, amount) },
        onSelectUnitPreset = { preset -> viewModel.setQuickUnitPreset(preset) },
        onUpdateCompanyParameters = { params -> viewModel.updateCompanyParameters(params) },
        technicians = technicians,
        onSaveChemical = { chem -> viewModel.saveChemical(chem) },
        onDeleteChemical = { chem -> viewModel.deleteChemical(chem) },
        onStockTruck = { truck -> viewModel.stockTruckWithStandardLoadout(truck) },
        onApplyInvoicePrices = { invoices, includeTax, restockLoc ->
            viewModel.applySupplierInvoicePrices(
                invoices = invoices,
                includeTax = includeTax,
                addPurchasedQtyToLocation = restockLoc
            )
        },
        modifier = modifier
    )
}

@Composable
fun ChemicalsScreenContent(
    chemicalInventory: List<com.example.data.model.ChemicalEntity>,
    allReports: List<com.example.data.model.ServiceReport>,
    companyParams: CompanyChemicalParameters,
    hasAdminAccess: Boolean,
    onUpdateChemicalStock: (String, Double) -> Unit,
    onRestockChemical: (String, Double) -> Unit,
    onSelectUnitPreset: (String) -> Unit,
    onUpdateCompanyParameters: (CompanyChemicalParameters) -> Unit,
    technicians: List<com.example.data.model.Technician> = emptyList(),
    onSaveChemical: (com.example.data.model.ChemicalEntity) -> Unit = {},
    onDeleteChemical: (com.example.data.model.ChemicalEntity) -> Unit = {},
    onStockTruck: (String) -> Unit = {},
    onApplyInvoicePrices: (
        invoices: List<com.example.util.ParsedSupplierInvoice>,
        includeTax: Boolean,
        addPurchasedQtyToLocation: String?
    ) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val visibleTabs = remember(hasAdminAccess) {
        if (hasAdminAccess) {
            listOf(ChemicalsTab.STOCK, ChemicalsTab.USAGE, ChemicalsTab.UNITS, ChemicalsTab.FORMULAS)
        } else {
            listOf(ChemicalsTab.STOCK, ChemicalsTab.FORMULAS)
        }
    }
    var activeTab by remember { mutableStateOf(ChemicalsTab.STOCK) }
    val resolvedTab = if (activeTab in visibleTabs) activeTab else ChemicalsTab.STOCK
    val selectedTabIndex = visibleTabs.indexOf(resolvedTab).coerceAtLeast(0)

    val isDark = LocalIsDarkTheme.current
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    var itemToRestock by remember { mutableStateOf<com.example.data.model.ChemicalEntity?>(null) }
    var restockAmountText by remember { mutableStateOf("5") }
    var itemToEdit by remember { mutableStateOf<com.example.data.model.ChemicalEntity?>(null) }
    var showAddChemicalDialog by remember { mutableStateOf(false) }
    var showStockTruckDialog by remember { mutableStateOf(false) }
    var showInvoicePricingDialog by remember { mutableStateOf(false) }
    var loadedSupplierInvoices by remember {
        mutableStateOf(com.example.util.SupplierInvoicePriceParser.BUNDLED_SCP_INVOICES)
    }
    var invoiceParseMessage by remember { mutableStateOf<String?>(null) }
    var invoiceAutoEnableRestock by remember { mutableStateOf(false) }
    var stockFilter by remember { mutableStateOf("ALL") } // ALL, LOW, or a location string
    var showReorderSheetDialog by remember { mutableStateOf(false) }

    val invoicePdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes == null || bytes.isEmpty()) {
                    invoiceParseMessage = "Could not read selected file."
                } else {
                    val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "Supplier Invoice.pdf"
                    val parsed = com.example.util.SupplierInvoicePriceParser.parsePdfInvoice(bytes, fileName)
                        ?: com.example.util.SupplierInvoicePriceParser.parsePlainTextInvoice(
                            String(bytes, Charsets.UTF_8),
                            fileName
                        )
                    if (parsed != null && parsed.lineItems.isNotEmpty()) {
                        loadedSupplierInvoices = loadedSupplierInvoices
                            .filterNot { it.invoiceNumber.equals(parsed.invoiceNumber, ignoreCase = true) } + parsed
                        invoiceAutoEnableRestock = true
                        invoiceParseMessage = "Imported #${parsed.invoiceNumber} (${parsed.lineItems.size} SKU(s)) — select destination truck below to add stock & update prices."
                    } else {
                        invoiceParseMessage = "No chemical prices detected in $fileName. Use an SCP/PoolCorp PDF or text invoice."
                    }
                }
            }.onFailure { err ->
                invoiceParseMessage = "Import failed: ${err.localizedMessage ?: "unreadable PDF"}"
            }
        }
    }

    val lowStockItems = remember(chemicalInventory) {
        chemicalInventory.filter { it.quantity <= it.reorderThreshold }
    }
    val healthyStockCount = (chemicalInventory.size - lowStockItems.size).coerceAtLeast(0)
    val stockLocations = remember(chemicalInventory) {
        chemicalInventory.map { it.location.trim() }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val knownTrucks = remember(technicians, stockLocations) {
        (technicians.map { it.truckNumber.trim() }.filter { it.isNotBlank() } + stockLocations + listOf("Truck #1", "Warehouse"))
            .distinct()
            .sorted()
    }
    val filteredInventory = remember(chemicalInventory, stockFilter) {
        when (stockFilter) {
            "ALL" -> chemicalInventory
            "LOW" -> chemicalInventory.filter { it.quantity <= it.reorderThreshold }
            else -> chemicalInventory.filter { it.location.trim().equals(stockFilter, ignoreCase = true) }
        }
    }
    val filteredOnHandValue = remember(filteredInventory) {
        com.example.util.ChemicalInventoryDeductionEngine.computeTotalInventoryValue(filteredInventory)
    }
    val truckBreakdowns = remember(allReports, chemicalInventory, technicians, companyParams.saltBagWeightLbs) {
        com.example.util.ChemicalInventoryDeductionEngine.computeTruckUsageBreakdown(
            reports = allReports,
            inventory = chemicalInventory,
            technicians = technicians,
            saltBagWeightLbs = companyParams.saltBagWeightLbs
        )
    }
    val totalChemSpend = remember(truckBreakdowns) {
        com.example.util.ChemicalInventoryDeductionEngine.round2(truckBreakdowns.sumOf { it.totalChemicalCost })
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("chemicals_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            // Section Tabs
            TabRow(
                selectedTabIndex = selectedTabIndex,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).testTag("chemicals_tab_row")
            ) {
                visibleTabs.forEach { tab ->
                    Tab(
                        selected = resolvedTab == tab,
                        onClick = { activeTab = tab },
                        modifier = Modifier.testTag(tab.testTag),
                        text = {
                            Text(
                                tab.label,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }
        }

        if (resolvedTab == ChemicalsTab.STOCK) {
            // Inventory Header + Reorder / Add / Stock Truck CTAs
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Chemicals & Inventory",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Auto-deducted on service reports • Track truck stock & costs",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (lowStockItems.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = { showReorderSheetDialog = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isDark) Color(0xFFEA580C) else Color(0xFFD84315)
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .height(42.dp)
                                    .testTag("chem_reorder_sheet_button")
                            ) {
                                Icon(Icons.Default.ShoppingCart, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Reorder (${lowStockItems.size})", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                    if (hasAdminAccess) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    invoiceParseMessage = null
                                    showInvoicePricingDialog = true
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1.1f)
                                    .height(40.dp)
                                    .testTag("import_invoice_prices_button")
                            ) {
                                Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Invoices", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { showStockTruckDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .testTag("stock_truck_button")
                            ) {
                                Icon(Icons.Default.Inventory, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Stock Truck", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                            Button(
                                onClick = { showAddChemicalDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .testTag("add_chem_sku_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add SKU", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Stock Health & Value Summary Strip
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chem_stock_health_strip"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = { stockFilter = "ALL" },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
                            Text("On-Hand Value", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = com.example.util.ChemicalInventoryDeductionEngine.formatCurrency(filteredOnHandValue),
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                        }
                    }
                    Surface(
                        onClick = { stockFilter = "ALL" },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isDark) Color(0xFF062C1E) else Color(0xFFF0FDF4),
                        border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = if (isDark) 0.45f else 0.35f)),
                        modifier = Modifier.weight(0.75f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
                            Text("Healthy", style = MaterialTheme.typography.labelSmall, color = if (isDark) Color(0xFF6EE7B7) else Color(0xFF166534))
                            Text(
                                text = "$healthyStockCount/${chemicalInventory.size}",
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isDark) Color(0xFF34D399) else Color(0xFF15803D)
                            )
                        }
                    }
                    Surface(
                        onClick = { stockFilter = if (stockFilter == "LOW") "ALL" else "LOW" },
                        shape = RoundedCornerShape(12.dp),
                        color = if (lowStockItems.isNotEmpty()) {
                            if (isDark) Color(0xFF3D1908) else Color(0xFFFFF7ED)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            1.dp,
                            if (lowStockItems.isNotEmpty()) Color(0xFFFB923C).copy(alpha = 0.65f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier.weight(0.75f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
                            Text(
                                text = "Low Stock",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (lowStockItems.isNotEmpty()) {
                                    if (isDark) Color(0xFFFDBA74) else Color(0xFF9A3412)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Text(
                                text = "${lowStockItems.size}",
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.ExtraBold,
                                color = if (lowStockItems.isNotEmpty()) {
                                    if (isDark) Color(0xFFFB923C) else Color(0xFFD84315)
                                } else {
                                    if (isDark) Color(0xFF34D399) else Color(0xFF15803D)
                                }
                            )
                        }
                    }
                }
            }

            // Location & Status Filter Chips
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chem_location_filter_row")
                ) {
                    item(key = "filter_all") {
                        FilterChip(
                            selected = stockFilter == "ALL",
                            onClick = { stockFilter = "ALL" },
                            label = { Text("All (${chemicalInventory.size})", maxLines = 1) }
                        )
                    }
                    item(key = "filter_low") {
                        FilterChip(
                            selected = stockFilter == "LOW",
                            onClick = { stockFilter = "LOW" },
                            label = { Text("Low Stock (${lowStockItems.size})", maxLines = 1) }
                        )
                    }
                    items(stockLocations, key = { "loc_$it" }) { loc ->
                        FilterChip(
                            selected = stockFilter.equals(loc, ignoreCase = true),
                            onClick = { stockFilter = loc },
                            label = { Text(loc, maxLines = 1) }
                        )
                    }
                }
            }

            items(filteredInventory, key = { it.id }) { item ->
                val isLow = item.quantity <= item.reorderThreshold
                val maxLevel = (item.reorderThreshold * 2.5).coerceAtLeast(1.0)
                val stockFraction = (item.quantity / maxLevel).toFloat().coerceIn(0f, 1f)
                val unitCost = com.example.util.ChemicalInventoryDeductionEngine.effectiveUnitCost(item)
                val lineValue = com.example.util.ChemicalInventoryDeductionEngine.round2(maxOf(0.0, item.quantity) * unitCost)
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = when {
                            isLow && isDark -> Color(0xFF2E160A)
                            isLow -> Color(0xFFFFF7ED)
                            else -> MaterialTheme.colorScheme.surface
                        }
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (isLow) Color(0xFFFB923C).copy(alpha = if (isDark) 0.7f else 1f)
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth().testTag("chem_card_${item.id}")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            ChemicalProductThumbnail(
                                name = item.name,
                                category = item.category,
                                size = 42.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isLow) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            color = if (item.quantity <= 0.0) Color(0xFFDC2626) else Color(0xFFD84315),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = if (item.quantity <= 0.0) "OUT" else "LOW",
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (hasAdminAccess) {
                                        IconButton(
                                            onClick = { itemToEdit = item },
                                            modifier = Modifier.size(30.dp).testTag("edit_chem_btn_${item.id}")
                                        ) {
                                            Icon(
                                                Icons.Default.Edit,
                                                contentDescription = "Edit ${item.name}",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "${item.category} • ${item.location} • ${com.example.util.ChemicalInventoryDeductionEngine.formatCurrency(unitCost)}/${item.unit}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            // Stock Quantity & Value Badge on Top Right
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${com.example.util.ChemicalInventoryDeductionEngine.formatQuantity(item.quantity)} ${item.unit}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isLow) {
                                        if (isDark) Color(0xFFFB923C) else Color(0xFFC62828)
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                )
                                Text(
                                    text = "${com.example.util.ChemicalInventoryDeductionEngine.formatCurrency(lineValue)} • Reorder: ${com.example.util.ChemicalInventoryDeductionEngine.formatQuantity(item.reorderThreshold)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        LinearProgressIndicator(
                            progress = { stockFraction },
                            color = if (isLow) Color(0xFFFB923C) else Color(0xFF0284C7),
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            gapSize = 0.dp,
                            drawStopIndicator = {},
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // Action Row: Quick adjust (-1, +1) and Restock Button (44dp targets)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onUpdateChemicalStock(item.id, maxOf(0.0, item.quantity - 1.0))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease Stock", modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("-1", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = {
                                    onUpdateChemicalStock(item.id, item.quantity + 1.0)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Add 1 Stock", modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("+1", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }

                            Button(
                                onClick = {
                                    itemToRestock = item
                                    restockAmountText = "5"
                                },
                                modifier = Modifier
                                    .weight(1.3f)
                                    .height(44.dp)
                                    .testTag("restock_button_${item.id}"),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isLow) Color(0xFFD84315) else MaterialTheme.colorScheme.primary
                                )
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Restock", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                }
            }
        } else if (resolvedTab == ChemicalsTab.USAGE) {
            // Usage & Chemical Cost Reports Tab
            val totalLiquidChlorineOz = allReports.sumOf { it.liquidChlorineOz }
            val totalMuriaticAcidOz = allReports.sumOf { it.muriaticAcidOz }
            val totalTrichlorTabs = allReports.sumOf { it.trichlorTabsCount }
            val totalShockLbs = allReports.sumOf { it.shockLbs }
            val totalBicarbLbs = allReports.sumOf { it.bakingSodaLbs }
            val totalSaltLbs = allReports.sumOf { it.saltLbs }
            val totalAlgaecideOz = allReports.sumOf { it.algaecideOz }
            val avgCostPerVisit = if (allReports.isNotEmpty()) totalChemSpend / allReports.size else 0.0

            fun costForType(type: com.example.util.ServiceChemicalType, amount: Double): Double {
                if (amount <= 0.0) return 0.0
                val matched = com.example.util.ChemicalInventoryDeductionEngine.findBestInventoryItem(type, "Truck #1", chemicalInventory)
                val unit = matched?.unit ?: when (type) {
                    com.example.util.ServiceChemicalType.LIQUID_CHLORINE, com.example.util.ServiceChemicalType.MURIATIC_ACID -> "Gallons"
                    com.example.util.ServiceChemicalType.TRICHLOR_TABS -> "Tabs"
                    com.example.util.ServiceChemicalType.SALT -> "Bags (40lb)"
                    com.example.util.ServiceChemicalType.ALGAECIDE -> "Quarts"
                    else -> "Lbs"
                }
                val units = com.example.util.ChemicalInventoryDeductionEngine.convertReportAmountToInventoryUnits(
                    type, amount, unit, companyParams.saltBagWeightLbs
                )
                val unitCost = matched?.let { com.example.util.ChemicalInventoryDeductionEngine.effectiveUnitCost(it) }
                    ?: com.example.util.ChemicalInventoryDeductionEngine.defaultUnitCost(type.displayLabel, "", unit)
                return com.example.util.ChemicalInventoryDeductionEngine.round2(units * unitCost)
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.Assessment, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(22.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = "Fleet Chemical Usage & Costs",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Text(
                                            text = "${allReports.size} stops • Avg ${com.example.util.ChemicalInventoryDeductionEngine.formatCurrency(avgCostPerVisit)}/visit",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFF10B981).copy(alpha = 0.22f),
                                    border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.55f))
                                ) {
                                    Text(
                                        text = com.example.util.ChemicalInventoryDeductionEngine.formatCurrency(totalChemSpend),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF6EE7B7),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.padding(14.dp)) {
                            val summaryRows = listOf(
                                Triple("Liquid Chlorine", companyParams.formatLiquidChlorine(totalLiquidChlorineOz), costForType(com.example.util.ServiceChemicalType.LIQUID_CHLORINE, totalLiquidChlorineOz)),
                                Triple("31.45% Muriatic Acid", companyParams.formatMuriaticAcid(totalMuriaticAcidOz), costForType(com.example.util.ServiceChemicalType.MURIATIC_ACID, totalMuriaticAcidOz)),
                                Triple("3\" Trichlor Tabs", "$totalTrichlorTabs tabs", costForType(com.example.util.ServiceChemicalType.TRICHLOR_TABS, totalTrichlorTabs.toDouble())),
                                Triple("Cal-Hypo Shock", companyParams.formatShock(totalShockLbs), costForType(com.example.util.ServiceChemicalType.SHOCK, totalShockLbs)),
                                Triple("Sodium Bicarbonate", companyParams.formatBakingSoda(totalBicarbLbs), costForType(com.example.util.ServiceChemicalType.BAKING_SODA, totalBicarbLbs)),
                                Triple("Solar Pool Salt", companyParams.formatSalt(totalSaltLbs), costForType(com.example.util.ServiceChemicalType.SALT, totalSaltLbs)),
                                Triple("Poly Algaecide", "${com.example.util.ChemicalInventoryDeductionEngine.formatQuantity(totalAlgaecideOz)} oz", costForType(com.example.util.ServiceChemicalType.ALGAECIDE, totalAlgaecideOz))
                            )

                            summaryRows.forEachIndexed { idx, (name, total, cost) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                    Text(
                                        total,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        com.example.util.ChemicalInventoryDeductionEngine.formatCurrency(cost),
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isDark) Color(0xFF34D399) else Color(0xFF15803D)
                                    )
                                }
                                if (idx < summaryRows.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                }
                            }
                        }
                    }
                }
            }

            if (truckBreakdowns.isNotEmpty()) {
                item {
                    Text(
                        text = "Chemical Spend by Truck",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                items(truckBreakdowns, key = { "truck_cost_${it.truckLocation}" }) { tb ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tb.truckLocation,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    Text(
                                        text = "${tb.technicianNames.joinToString(", ").ifBlank { "Assigned Tech" }} • ${tb.reportCount} stop${if (tb.reportCount == 1) "" else "s"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = com.example.util.ChemicalInventoryDeductionEngine.formatCurrency(tb.totalChemicalCost),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isDark) Color(0xFF34D399) else Color(0xFF15803D)
                                    )
                                    Text(
                                        text = "${com.example.util.ChemicalInventoryDeductionEngine.formatCurrency(tb.averageCostPerVisit)}/stop",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            val truckChems = buildList {
                                if (tb.liquidChlorineGal > 0) add("${com.example.util.ChemicalInventoryDeductionEngine.formatQuantity(tb.liquidChlorineGal)} gal Cl")
                                if (tb.muriaticAcidGal > 0) add("${com.example.util.ChemicalInventoryDeductionEngine.formatQuantity(tb.muriaticAcidGal)} gal Acid")
                                if (tb.trichlorTabs > 0) add("${tb.trichlorTabs} Tabs")
                                if (tb.shockLbs > 0) add("${com.example.util.ChemicalInventoryDeductionEngine.formatQuantity(tb.shockLbs)} lb Shock")
                                if (tb.bakingSodaLbs > 0) add("${com.example.util.ChemicalInventoryDeductionEngine.formatQuantity(tb.bakingSodaLbs)} lb Bicarb")
                                if (tb.saltLbs > 0) add("${com.example.util.ChemicalInventoryDeductionEngine.formatQuantity(tb.saltLbs)} lb Salt")
                                if (tb.algaecideQt > 0) add("${com.example.util.ChemicalInventoryDeductionEngine.formatQuantity(tb.algaecideQt)} qt Alg")
                            }
                            Text(
                                text = if (truckChems.isNotEmpty()) truckChems.joinToString(" • ") else "No chemicals dispensed yet",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Recent Chemical Application Log",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            val dateFormat = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
            items(allReports.take(20)) { rep ->
                val repTruck = com.example.util.ChemicalInventoryDeductionEngine.resolveTechnicianTruck(rep.technicianName, technicians)
                val repCost = com.example.util.ChemicalInventoryDeductionEngine.computeReportChemicalCost(
                    report = rep,
                    inventory = chemicalInventory,
                    technicians = technicians,
                    saltBagWeightLbs = companyParams.saltBagWeightLbs
                )
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rep.customerName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "${rep.technicianName} ($repTruck) • ${dateFormat.format(Date(rep.serviceTimestamp))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (repCost > 0.0) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isDark) Color(0xFF062C1E) else Color(0xFFECFDF5)
                                ) {
                                    Text(
                                        text = com.example.util.ChemicalInventoryDeductionEngine.formatCurrency(repCost),
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isDark) Color(0xFF34D399) else Color(0xFF15803D),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        val chems = mutableListOf<String>()
                        if (rep.liquidChlorineOz > 0) chems.add(companyParams.formatLiquidChlorine(rep.liquidChlorineOz) + " Chlorine")
                        if (rep.muriaticAcidOz > 0) chems.add(companyParams.formatMuriaticAcid(rep.muriaticAcidOz) + " Acid")
                        if (rep.trichlorTabsCount > 0) chems.add("${rep.trichlorTabsCount} Tabs")
                        if (rep.shockLbs > 0) chems.add(companyParams.formatShock(rep.shockLbs) + " Shock")
                        if (rep.bakingSodaLbs > 0) chems.add(companyParams.formatBakingSoda(rep.bakingSodaLbs) + " Bicarb")
                        if (rep.saltLbs > 0) chems.add(companyParams.formatSalt(rep.saltLbs) + " Salt")
                        if (rep.algaecideOz > 0) chems.add("${com.example.util.ChemicalInventoryDeductionEngine.formatQuantity(rep.algaecideOz)} oz Algaecide")

                        Text(
                            text = if (chems.isNotEmpty()) "Deducted: " + chems.joinToString(", ") else "Pool was balanced; no chemicals added.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (chems.isNotEmpty()) MaterialTheme.colorScheme.primary else Color(0xFF2E7D32),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        } else if (resolvedTab == ChemicalsTab.UNITS) {
            // Fleet Units & Rules Tab
            item {
                ElevatedCard(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Fleet-Wide Chemical Units & Presets",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Changes apply across all technician tablets & emailed reports",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "Liquid Dosing Unit (Chlorine & Muriatic Acid)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = companyParams.preferredLiquidUnit == "gal",
                                onClick = { onSelectUnitPreset("gal") },
                                label = { Text("Gallons (gal)", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = companyParams.preferredLiquidUnit == "oz",
                                onClick = { onSelectUnitPreset("oz") },
                                label = { Text("Ounces (fl oz)", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "Gallons Stepping Increment",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0.25 to "¼ gal", 0.5 to "½ gal", 1.0 to "1 gal").forEach { (step, label) ->
                                val isSelected = companyParams.chlorineStepGal == step
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        onUpdateCompanyParameters(
                                            companyParams.copy(
                                                chlorineStepGal = step,
                                                acidStepGal = step,
                                                chlorineStepOz = step * 128.0,
                                                acidStepOz = step * 128.0
                                            )
                                        )
                                    },
                                    label = { Text(label, fontSize = 12.sp, maxLines = 1, softWrap = false) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "Dry & Salt Measurement Units",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = companyParams.shockUnit == "bags",
                                onClick = {
                                    onUpdateCompanyParameters(companyParams.copy(shockUnit = if (companyParams.shockUnit == "bags") "lbs" else "bags"))
                                },
                                label = {
                                    Text(
                                        "Shock: ${if (companyParams.shockUnit == "bags") "1lb Bag" else "lbs"}",
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = companyParams.saltUnit == "bags",
                                onClick = {
                                    onUpdateCompanyParameters(companyParams.copy(saltUnit = if (companyParams.saltUnit == "bags") "lbs" else "bags"))
                                },
                                label = {
                                    Text(
                                        "Salt: ${if (companyParams.saltUnit == "bags") "40lb Bag" else "lbs"}",
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isDark) Color(0xFF062C1E) else Color(0xFFE8F5E9),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = if (isDark) Color(0xFF34D399) else Color(0xFF2E7D32),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Synchronized fleetwide via Firebase Firestore to all field technicians",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isDark) Color(0xFF6EE7B7) else Color(0xFF1B5E20)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Tab 3: Dosage Formulas
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Standard Rainbow Pools Dosing Formulas",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        val rules = listOf(
                            "Free Chlorine" to "10.7 fl oz of 10% Liquid Chlorine raises 10,000 gal by +1.0 ppm.",
                            "pH Reduction (Acid)" to "10-12 fl oz of 31.45% Muriatic Acid drops pH by ~0.2 in 10,000 gal.",
                            "Total Alkalinity" to "1.5 lbs Sodium Bicarbonate raises 10,000 gal by +10 ppm.",
                            "Solar Salt" to "30 lbs Solar Salt raises 10,000 gal by ~360 ppm. Target: 3,200 ppm.",
                            "Calcium Hardness" to "1.2 lbs Calcium Chloride raises 10,000 gal by +10 ppm.",
                            "Cyanuric Acid (CYA)" to "13 oz granular CYA raises 10,000 gal by +10 ppm."
                        )

                        rules.forEachIndexed { idx, (title, rule) ->
                            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                                Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                                Text(rule, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (idx < rules.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            }
                        }
                    }
                }
            }
        }
    }

    // Restock Dialog
    itemToRestock?.let { item ->
        AlertDialog(
            onDismissRequest = { itemToRestock = null },
            title = { Text("Restock ${item.name}", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("Enter quantity of ${item.unit} added to truck inventory:")
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = restockAmountText,
                        onValueChange = { restockAmountText = it },
                        label = { Text("Amount (${item.unit})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amount = restockAmountText.toDoubleOrNull() ?: 0.0
                        if (amount > 0) {
                            onRestockChemical(item.id, amount)
                        }
                        itemToRestock = null
                    }
                ) {
                    Text("Add to Inventory")
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToRestock = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Supplier Reorder Sheet Dialog
    if (showReorderSheetDialog) {
        val dateHeader = SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date())
        val reorderSummaryText = buildString {
            appendLine("Rainbow Pools — Chemical Supplier Reorder Sheet ($dateHeader)")
            appendLine("------------------------------------------------")
            if (lowStockItems.isEmpty()) {
                appendLine("All chemical inventory items are currently above reorder thresholds.")
            } else {
                lowStockItems.forEach { chem ->
                    val targetQty = (chem.reorderThreshold * 2.5).coerceAtLeast(chem.reorderThreshold + 5.0)
                    val suggestedOrder = ceil((targetQty - chem.quantity).coerceAtLeast(1.0)).toInt()
                    val onHandStr = if (chem.quantity % 1.0 == 0.0) chem.quantity.toInt().toString() else chem.quantity.toString()
                    appendLine("• ${chem.name} (${chem.location}): Order $suggestedOrder ${chem.unit}  [On hand: $onHandStr ${chem.unit}]")
                }
            }
        }.trim()

        AlertDialog(
            onDismissRequest = { showReorderSheetDialog = false },
            modifier = Modifier.testTag("chem_reorder_sheet_dialog"),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.ShoppingCart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Supplier Reorder Sheet", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${lowStockItems.size} item(s) at or below reorder threshold ($dateHeader):",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    lowStockItems.forEach { chem ->
                        val targetQty = (chem.reorderThreshold * 2.5).coerceAtLeast(chem.reorderThreshold + 5.0)
                        val suggestedOrder = ceil((targetQty - chem.quantity).coerceAtLeast(1.0)).toInt()
                        val onHandStr = if (chem.quantity % 1.0 == 0.0) chem.quantity.toInt().toString() else chem.quantity.toString()
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ChemicalProductThumbnail(
                                    name = chem.name,
                                    category = chem.category,
                                    size = 34.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = chem.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${chem.location} • On hand: $onHandStr ${chem.unit}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isDark) Color(0xFF431A09) else Color(0xFFFFEDD5)
                                ) {
                                    Text(
                                        text = "+$suggestedOrder ${chem.unit}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isDark) Color(0xFFFDBA74) else Color(0xFFC2410C),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(reorderSummaryText))
                            android.widget.Toast.makeText(context, "Reorder sheet copied", android.widget.Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.testTag("chem_reorder_copy_btn")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copy")
                    }
                    Button(
                        onClick = {
                            IntentSafety.safeShareText(
                                context = context,
                                chooserTitle = "Share Chemical Reorder Sheet",
                                text = reorderSummaryText
                            )
                            showReorderSheetDialog = false
                        },
                        modifier = Modifier.testTag("chem_reorder_share_btn")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Share")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showReorderSheetDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    // Add / Edit Chemical SKU Dialog (with Unit Cost & Truck Location)
    if (showAddChemicalDialog || itemToEdit != null) {
        val editing = itemToEdit
        var nameText by remember(editing?.id) { mutableStateOf(editing?.name ?: "") }
        var categoryText by remember(editing?.id) { mutableStateOf(editing?.category ?: "Sanitizer") }
        var quantityText by remember(editing?.id) {
            mutableStateOf(
                if (editing != null) com.example.util.ChemicalInventoryDeductionEngine.formatQuantity(editing.quantity)
                else "10"
            )
        }
        var unitText by remember(editing?.id) { mutableStateOf(editing?.unit ?: "Gallons") }
        var unitCostText by remember(editing?.id) {
            mutableStateOf(
                if (editing != null) String.format(Locale.US, "%.2f", com.example.util.ChemicalInventoryDeductionEngine.effectiveUnitCost(editing))
                else "4.50"
            )
        }
        var reorderText by remember(editing?.id) {
            mutableStateOf(
                if (editing != null) com.example.util.ChemicalInventoryDeductionEngine.formatQuantity(editing.reorderThreshold)
                else "3"
            )
        }
        var locationText by remember(editing?.id) {
            mutableStateOf(editing?.location ?: knownTrucks.firstOrNull() ?: "Truck #1")
        }

        AlertDialog(
            onDismissRequest = {
                showAddChemicalDialog = false
                itemToEdit = null
            },
            title = { Text(if (editing != null) "Edit Chemical SKU" else "Add Chemical SKU", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nameText,
                        onValueChange = { nameText = it },
                        label = { Text("Chemical Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = quantityText,
                            onValueChange = { quantityText = it },
                            label = { Text("On Hand") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = unitText,
                            onValueChange = { unitText = it },
                            label = { Text("Unit") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = unitCostText,
                            onValueChange = { unitCostText = it },
                            label = { Text("Cost ($/unit)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = reorderText,
                            onValueChange = { reorderText = it },
                            label = { Text("Reorder At") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = categoryText,
                        onValueChange = { categoryText = it },
                        label = { Text("Category") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = locationText,
                        onValueChange = { locationText = it },
                        label = { Text("Truck / Storage Location") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(knownTrucks) { loc ->
                            FilterChip(
                                selected = locationText.equals(loc, ignoreCase = true),
                                onClick = { locationText = loc },
                                label = { Text(loc, fontSize = 11.sp, maxLines = 1) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanName = nameText.trim()
                        if (cleanName.isNotBlank()) {
                            val entity = (editing ?: com.example.data.model.ChemicalEntity(
                                id = "chem_${System.currentTimeMillis()}",
                                name = cleanName,
                                category = categoryText.trim().ifBlank { "General" },
                                quantity = 0.0,
                                unit = unitText.trim().ifBlank { "Gallons" },
                                reorderThreshold = 2.0
                            )).copy(
                                name = cleanName,
                                category = categoryText.trim().ifBlank { "General" },
                                quantity = (quantityText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0),
                                unit = unitText.trim().ifBlank { "Gallons" },
                                unitCost = (unitCostText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0),
                                reorderThreshold = (reorderText.toDoubleOrNull() ?: 2.0).coerceAtLeast(0.0),
                                location = locationText.trim().ifBlank { "Truck #1" }
                            )
                            onSaveChemical(entity)
                            showAddChemicalDialog = false
                            itemToEdit = null
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (editing != null) {
                        TextButton(
                            onClick = {
                                onDeleteChemical(editing)
                                itemToEdit = null
                            }
                        ) {
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(
                        onClick = {
                            showAddChemicalDialog = false
                            itemToEdit = null
                        }
                    ) {
                        Text("Cancel")
                    }
                }
            }
        )
    }

    // 1-Tap Stock Truck Dialog
    if (showStockTruckDialog) {
        var selectedTruck by remember { mutableStateOf(knownTrucks.firstOrNull { !it.equals("Warehouse", ignoreCase = true) } ?: "Truck #1") }
        AlertDialog(
            onDismissRequest = { showStockTruckDialog = false },
            title = { Text("Stock Truck Chemical Loadout", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Populate standard chemical SKUs (Chlorine, Acid, Tabs, Shock, Bicarb, Salt, Algaecide) onto a truck so its on-hand stock auto-deducts on every service report.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = selectedTruck,
                        onValueChange = { selectedTruck = it },
                        label = { Text("Truck / Location Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(knownTrucks) { loc ->
                            FilterChip(
                                selected = selectedTruck.equals(loc, ignoreCase = true),
                                onClick = { selectedTruck = loc },
                                label = { Text(loc, fontSize = 11.sp, maxLines = 1) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (selectedTruck.isNotBlank()) {
                            onStockTruck(selectedTruck.trim())
                            stockFilter = selectedTruck.trim()
                        }
                        showStockTruckDialog = false
                    }
                ) {
                    Text("Load Truck Stock")
                }
            },
            dismissButton = {
                TextButton(onClick = { showStockTruckDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Supplier Invoice Chemical Pricing & PDF Import Dialog
    if (showInvoicePricingDialog) {
        var includeSalesTax by remember { mutableStateOf(false) }
        var alsoRestockTruck by remember(invoiceAutoEnableRestock) { mutableStateOf(invoiceAutoEnableRestock) }
        var restockTruck by remember {
            mutableStateOf(knownTrucks.firstOrNull { !it.equals("Warehouse", ignoreCase = true) } ?: "Truck #1")
        }
        val activeInvoicesForPreview = if (alsoRestockTruck) {
            loadedSupplierInvoices.lastOrNull()?.let { listOf(it) }.orEmpty()
        } else {
            loadedSupplierInvoices
        }
        val consolidatedLines = remember(activeInvoicesForPreview) {
            com.example.util.SupplierInvoicePriceParser.consolidateLatestLineItems(activeInvoicesForPreview)
        }
        val effectiveTaxRate = activeInvoicesForPreview.lastOrNull { it.taxRate > 0.0 }?.taxRate
            ?: com.example.util.SupplierInvoicePriceParser.DEFAULT_FL_TAX_RATE

        AlertDialog(
            onDismissRequest = {
                showInvoicePricingDialog = false
                invoiceAutoEnableRestock = false
            },
            modifier = Modifier.testTag("supplier_invoice_pricing_dialog"),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("SCP Invoice Pricing & Truck Stock", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "${loadedSupplierInvoices.size} invoice(s) loaded (${loadedSupplierInvoices.joinToString(", ") { "#${it.invoiceNumber}" }}). Upload a new SCP PDF to auto-set prices & add stock directly to a truck.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedButton(
                        onClick = {
                            invoicePdfPickerLauncher.launch(arrayOf("application/pdf", "text/plain"))
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().testTag("upload_invoice_pdf_button")
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Upload SCP Invoice PDF", fontWeight = FontWeight.SemiBold)
                    }

                    invoiceParseMessage?.let { msg ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    // Prominent Truck Number & Stock Assignment Card
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Add Invoice Stock to Truck",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (alsoRestockTruck) {
                                            "Adds Inv #${loadedSupplierInvoices.lastOrNull()?.invoiceNumber ?: "latest"} quantities onto ${restockTruck.ifBlank { "Truck #1" }}"
                                        } else {
                                            "Prices only (turn ON to add purchased stock to a truck)"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = alsoRestockTruck,
                                    onCheckedChange = { alsoRestockTruck = it },
                                    modifier = Modifier.testTag("invoice_add_stock_switch")
                                )
                            }

                            OutlinedTextField(
                                value = restockTruck,
                                onValueChange = { restockTruck = it },
                                label = { Text("Destination Truck # / Storage") },
                                placeholder = { Text("e.g. Truck #1, Truck #2, Warehouse") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("invoice_destination_truck_input")
                            )

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(knownTrucks) { loc ->
                                    val techLabel = technicians.firstOrNull {
                                        it.truckNumber.trim().equals(loc, ignoreCase = true)
                                    }?.name?.split(" ")?.firstOrNull()
                                    val chipLabel = if (!techLabel.isNullOrBlank()) "$loc ($techLabel)" else loc
                                    FilterChip(
                                        selected = restockTruck.trim().equals(loc, ignoreCase = true),
                                        onClick = {
                                            restockTruck = loc
                                            alsoRestockTruck = true
                                        },
                                        label = { Text(chipLabel, fontSize = 11.sp, maxLines = 1) }
                                    )
                                }
                            }
                        }
                    }

                    consolidatedLines.forEach { line ->
                        val activePrice = line.effectiveUnitCost(includeSalesTax, effectiveTaxRate)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = line.defaultInventoryName,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val convDetail = if (line.inventoryUnitsPerInvoiceUnit != 1.0) {
                                        "${line.sku} • ${com.example.util.ChemicalInventoryDeductionEngine.formatCurrency(line.rawInvoiceUnitPrice)}/${line.invoiceUnit} ÷ ${com.example.util.ChemicalInventoryDeductionEngine.formatQuantity(line.inventoryUnitsPerInvoiceUnit)}"
                                    } else {
                                        "${line.sku} • ${com.example.util.ChemicalInventoryDeductionEngine.formatCurrency(line.rawInvoiceUnitPrice)}/${line.invoiceUnit}"
                                    }
                                    Text(
                                        text = convDetail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${com.example.util.ChemicalInventoryDeductionEngine.formatCurrency(activePrice)}/${line.inventoryUnit}",
                                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isDark) Color(0xFF34D399) else Color(0xFF15803D)
                                    )
                                    if (alsoRestockTruck) {
                                        Text(
                                            text = "+${com.example.util.ChemicalInventoryDeductionEngine.formatQuantity(line.purchasedInventoryQuantity())} ${line.inventoryUnit} → ${restockTruck.trim().ifBlank { "Truck #1" }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Include Sales Tax (${String.format(Locale.US, "%.1f", effectiveTaxRate * 100)}%)",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Use landed invoice cost incl. FL sales tax",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = includeSalesTax, onCheckedChange = { includeSalesTax = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val destTruck = restockTruck.trim().ifBlank { "Truck #1" }
                        onApplyInvoicePrices(
                            activeInvoicesForPreview,
                            includeSalesTax,
                            if (alsoRestockTruck) destTruck else null
                        )
                        if (alsoRestockTruck) {
                            stockFilter = destTruck
                        }
                        showInvoicePricingDialog = false
                        invoiceAutoEnableRestock = false
                    },
                    modifier = Modifier.testTag("apply_invoice_prices_confirm_btn")
                ) {
                    Text(if (alsoRestockTruck) "Apply & Stock ${restockTruck.trim().ifBlank { "Truck #1" }}" else "Apply Prices")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showInvoicePricingDialog = false
                    invoiceAutoEnableRestock = false
                }) {
                    Text("Close")
                }
            }
        )
    }
}
