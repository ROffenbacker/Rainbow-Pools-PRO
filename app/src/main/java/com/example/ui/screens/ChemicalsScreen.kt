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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.ChemicalInventoryItem
import com.example.ui.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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

    ChemicalsScreenContent(
        chemicalInventory = chemicalInventory,
        allReports = allReports,
        companyParams = companyParams,
        hasAdminAccess = hasAdminAccess,
        onUpdateChemicalStock = { id, newQuantity -> viewModel.updateChemicalStock(id, newQuantity) },
        onRestockChemical = { id, amount -> viewModel.restockChemical(id, amount) },
        onSelectUnitPreset = { preset -> viewModel.setQuickUnitPreset(preset) },
        onUpdateCompanyParameters = { params -> viewModel.updateCompanyParameters(params) },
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

    var itemToRestock by remember { mutableStateOf<com.example.data.model.ChemicalEntity?>(null) }
    var restockAmountText by remember { mutableStateOf("5") }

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
            // Inventory Tab
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Truck & Depot Chemical Stock",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Track on-hand sanitizers, acids, and balancers",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            items(chemicalInventory, key = { it.id }) { item ->
                val isLow = item.quantity <= item.reorderThreshold
                val maxLevel = (item.reorderThreshold * 2.5).coerceAtLeast(1.0)
                val stockFraction = (item.quantity / maxLevel).toFloat().coerceIn(0f, 1f)
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isLow) Color(0xFFFFF7ED) else MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (isLow) Color(0xFFFB923C) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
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
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isLow) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            color = Color(0xFFD84315),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = "LOW",
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "${item.category} • ${item.location}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            // Stock Quantity Badge on Top Right
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${if (item.quantity % 1.0 == 0.0) item.quantity.toInt().toString() else item.quantity.toString()} ${item.unit}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isLow) Color(0xFFC62828) else MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Reorder: ${item.reorderThreshold.toInt()} ${item.unit}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        LinearProgressIndicator(
                            progress = { stockFraction },
                            color = if (isLow) Color(0xFFD84315) else Color(0xFF0284C7),
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // Compact Action Row: Quick adjust (-1, +1) and Restock Button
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
                                    .height(36.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease Stock", modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("-1", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = {
                                    onUpdateChemicalStock(item.id, item.quantity + 1.0)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Add 1 Stock", modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("+1", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }

                            Button(
                                onClick = {
                                    itemToRestock = item
                                    restockAmountText = "5"
                                },
                                modifier = Modifier
                                    .weight(1.3f)
                                    .height(36.dp)
                                    .testTag("restock_button_${item.id}"),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isLow) Color(0xFFD84315) else MaterialTheme.colorScheme.primary
                                )
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Restock", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                }
            }
        } else if (resolvedTab == ChemicalsTab.USAGE) {
            // Usage Reports Tab
            val totalLiquidChlorineOz = allReports.sumOf { it.liquidChlorineOz }
            val totalMuriaticAcidOz = allReports.sumOf { it.muriaticAcidOz }
            val totalTrichlorTabs = allReports.sumOf { it.trichlorTabsCount }
            val totalShockLbs = allReports.sumOf { it.shockLbs }
            val totalBicarbLbs = allReports.sumOf { it.bakingSodaLbs }
            val totalSaltLbs = allReports.sumOf { it.saltLbs }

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
                                        listOf(Color(0xFF0B1F4D), Color(0xFF0284C7))
                                    )
                                )
                                .padding(14.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Assessment, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Fleet Chemical Usage Summary",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }

                        Column(modifier = Modifier.padding(14.dp)) {
                            val summaryRows = listOf(
                                "10% Liquid Chlorine" to companyParams.formatLiquidChlorine(totalLiquidChlorineOz),
                                "31.45% Muriatic Acid" to companyParams.formatMuriaticAcid(totalMuriaticAcidOz),
                                "3\" Trichlor Tabs" to "$totalTrichlorTabs tabs",
                                "Cal-Hypo Shock" to companyParams.formatShock(totalShockLbs),
                                "Sodium Bicarbonate" to companyParams.formatBakingSoda(totalBicarbLbs),
                                "Solar Pool Salt" to companyParams.formatSalt(totalSaltLbs)
                            )

                            summaryRows.forEachIndexed { idx, (name, total) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        total,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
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

            item {
                Text(
                    text = "Recent Chemical Application Log",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            val dateFormat = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
            items(allReports.take(15)) { rep ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(rep.customerName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
                            Text(dateFormat.format(Date(rep.serviceTimestamp)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        val chems = mutableListOf<String>()
                        if (rep.liquidChlorineOz > 0) chems.add(companyParams.formatLiquidChlorine(rep.liquidChlorineOz) + " Chlorine")
                        if (rep.muriaticAcidOz > 0) chems.add(companyParams.formatMuriaticAcid(rep.muriaticAcidOz) + " Acid")
                        if (rep.trichlorTabsCount > 0) chems.add("${rep.trichlorTabsCount} Tabs")
                        if (rep.shockLbs > 0) chems.add(companyParams.formatShock(rep.shockLbs) + " Shock")
                        if (rep.saltLbs > 0) chems.add(companyParams.formatSalt(rep.saltLbs) + " Salt")

                        Text(
                            text = if (chems.isNotEmpty()) "Added: " + chems.joinToString(", ") else "Pool was balanced; no chemicals added.",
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
                            color = Color(0xFFE8F5E9),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF2E7D32), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Synchronized fleetwide via Firebase Firestore to all field technicians",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF1B5E20)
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
    if (itemToRestock != null) {
        val item = itemToRestock!!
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
}
