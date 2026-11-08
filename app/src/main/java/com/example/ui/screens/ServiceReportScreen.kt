package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Customer
import com.example.ui.MainViewModel
import com.example.util.ChemLevelStatus
import com.example.util.ChemicalCalculator
import com.example.util.ReportShareHelper

@Composable
fun ServiceReportScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val customer by viewModel.activeReportCustomer.collectAsState()
    val dosagePlan by viewModel.currentDosagePlan.collectAsState()

    val fc by viewModel.freeChlorine.collectAsState()
    val ph by viewModel.phLevel.collectAsState()
    val alk by viewModel.alkalinity.collectAsState()
    val salt by viewModel.saltPpm.collectAsState()
    val clarity by viewModel.waterClarity.collectAsState()
    val filterPsi by viewModel.filterPsi.collectAsState()
    val filterBackwash by viewModel.filterBackwashed.collectAsState()
    val notes by viewModel.techNotes.collectAsState()

    val liquidChlorine by viewModel.liquidChlorineOz.collectAsState()
    val muriaticAcid by viewModel.muriaticAcidOz.collectAsState()
    val tabs by viewModel.trichlorTabs.collectAsState()
    val shock by viewModel.shockLbs.collectAsState()
    val bicarb by viewModel.bakingSodaLbs.collectAsState()

    val skimmers by viewModel.skimmersChecked.collectAsState()
    val pumpBasket by viewModel.pumpBasketChecked.collectAsState()
    val surfaceSkimmed by viewModel.surfaceSkimmed.collectAsState()
    val wallsBrushed by viewModel.wallsBrushed.collectAsState()
    val vacuumChecked by viewModel.vacuumChecked.collectAsState()
    val equipmentInspected by viewModel.equipmentInspected.collectAsState()
    val gateLocked by viewModel.gateLocked.collectAsState()

    if (customer == null) {
        Box(
            modifier = modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Default.Description,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "No Active Pool Selected",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Select an account from Today's Route or Customers to begin logging water chemistry.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val currentCustomer = customer!!

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            // Active Account Header
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("service_customer_header")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "ON-ROUTE SERVICE REPORT",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = currentCustomer.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = currentCustomer.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Text(
                                text = "${currentCustomer.poolType} • %,d gal".format(currentCustomer.poolGallons),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }

                        if (currentCustomer.gateCode.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                Text(
                                    text = "Gate: ${currentCustomer.gateCode}",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section: Water Chemistry Test Readings
        item {
            ElevatedCard(
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("water_chemistry_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Water Chemistry Readings",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.Default.Science,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Free Chlorine
                    ReadingAdjuster(
                        label = "Free Chlorine (FC)",
                        valueText = "$fc ppm",
                        idealRangeText = "Ideal: 2.0 - 4.0 ppm",
                        status = ChemicalCalculator.getChlorineStatus(fc),
                        onDecrement = {
                            val next = maxOf(0.0, fc - 0.5)
                            viewModel.freeChlorine.value = String.format("%.1f", next).toDouble()
                        },
                        onIncrement = {
                            val next = fc + 0.5
                            viewModel.freeChlorine.value = String.format("%.1f", next).toDouble()
                        }
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // pH
                    ReadingAdjuster(
                        label = "pH Level",
                        valueText = "$ph",
                        idealRangeText = "Ideal: 7.2 - 7.6",
                        status = ChemicalCalculator.getPhStatus(ph),
                        onDecrement = {
                            val next = maxOf(6.8, ph - 0.1)
                            viewModel.phLevel.value = String.format("%.1f", next).toDouble()
                        },
                        onIncrement = {
                            val next = minOf(8.4, ph + 0.1)
                            viewModel.phLevel.value = String.format("%.1f", next).toDouble()
                        }
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Total Alkalinity
                    ReadingAdjuster(
                        label = "Total Alkalinity (TA)",
                        valueText = "$alk ppm",
                        idealRangeText = "Ideal: 80 - 120 ppm",
                        status = ChemicalCalculator.getAlkalinityStatus(alk),
                        onDecrement = {
                            viewModel.alkalinity.value = maxOf(40, alk - 10)
                        },
                        onIncrement = {
                            viewModel.alkalinity.value = alk + 10
                        }
                    )

                    if (currentCustomer.poolType.contains("Salt", ignoreCase = true)) {
                        Spacer(modifier = Modifier.height(8.dp))
                        ReadingAdjuster(
                            label = "Salt Level",
                            valueText = "$salt ppm",
                            idealRangeText = "Ideal: 2700 - 3400 ppm",
                            status = ChemicalCalculator.getSaltStatus(salt),
                            onDecrement = {
                                viewModel.saltPpm.value = maxOf(1000, salt - 100)
                            },
                            onIncrement = {
                                viewModel.saltPpm.value = salt + 100
                            }
                        )
                    }
                }
            }
        }

        // Section: Chemical Dosage Calculator
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (dosagePlan.isWaterBalanced) Color(0xFFE8F5E9) else Color(0xFFFFF8E1)
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("dosage_calculator_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = if (dosagePlan.isWaterBalanced) Color(0xFF2E7D32) else Color(0xFFF57F17),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Smart Dosage Calculator (${currentCustomer.poolGallons / 1000}k Gal)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (dosagePlan.isWaterBalanced) Color(0xFF1B5E20) else Color(0xFFE65100)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = dosagePlan.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = "• ${dosagePlan.chlorineAdvice}", style = MaterialTheme.typography.bodySmall)
                    Text(text = "• ${dosagePlan.acidAdvice}", style = MaterialTheme.typography.bodySmall)
                    Text(text = "• ${dosagePlan.alkalinityAdvice}", style = MaterialTheme.typography.bodySmall)
                    if (currentCustomer.poolType.contains("Salt", ignoreCase = true)) {
                        Text(text = "• ${dosagePlan.saltAdvice}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        // Section: Chemicals Added Today
        item {
            ElevatedCard(
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Chemicals Added (Dosed Today)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    ChemicalCounterRow(
                        label = "Liquid Chlorine 10%",
                        amount = "${liquidChlorine.toInt()} fl oz",
                        onDecrement = { viewModel.liquidChlorineOz.value = maxOf(0.0, liquidChlorine - 16.0) },
                        onIncrement = { viewModel.liquidChlorineOz.value = liquidChlorine + 16.0 }
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    ChemicalCounterRow(
                        label = "Muriatic Acid 31.45%",
                        amount = "${muriaticAcid.toInt()} fl oz",
                        onDecrement = { viewModel.muriaticAcidOz.value = maxOf(0.0, muriaticAcid - 8.0) },
                        onIncrement = { viewModel.muriaticAcidOz.value = muriaticAcid + 8.0 }
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    ChemicalCounterRow(
                        label = "3\" Trichlor Chlorine Tabs",
                        amount = "$tabs tabs",
                        onDecrement = { viewModel.trichlorTabs.value = maxOf(0, tabs - 1) },
                        onIncrement = { viewModel.trichlorTabs.value = tabs + 1 }
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    ChemicalCounterRow(
                        label = "Cal-Hypo Shock",
                        amount = "$shock lbs",
                        onDecrement = { viewModel.shockLbs.value = maxOf(0.0, shock - 1.0) },
                        onIncrement = { viewModel.shockLbs.value = shock + 1.0 }
                    )
                }
            }
        }

        // Section: Route Service Checklist
        item {
            ElevatedCard(
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Pool Service Checklist",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    ChecklistRow("Skimmer basket(s) emptied", skimmers) { viewModel.skimmersChecked.value = it }
                    ChecklistRow("Pump strainer basket cleared", pumpBasket) { viewModel.pumpBasketChecked.value = it }
                    ChecklistRow("Surface debris skimmed & netted", surfaceSkimmed) { viewModel.surfaceSkimmed.value = it }
                    ChecklistRow("Walls, benches & tile line brushed", wallsBrushed) { viewModel.wallsBrushed.value = it }
                    ChecklistRow("Bottom vacuumed / robotic cleaner checked", vacuumChecked) { viewModel.vacuumChecked.value = it }
                    ChecklistRow("Equipment inspected (Filter PSI: $filterPsi)", equipmentInspected) { viewModel.equipmentInspected.value = it }
                    ChecklistRow("Filter backwashed / grids rinsed", filterBackwash) { viewModel.filterBackwashed.value = it }
                    ChecklistRow("Yard gate securely latched & locked", gateLocked) { viewModel.gateLocked.value = it }
                }
            }
        }

        // Section: Technician Observations
        item {
            ElevatedCard(
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Technician Notes & Observations",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { viewModel.techNotes.value = it },
                        placeholder = { Text("e.g. Water level was 2 inches low; turned on auto-fill. Salt cell cleaned. Friendly dog.") },
                        modifier = Modifier.fillMaxWidth().height(100.dp).testTag("technician_notes_input")
                    )
                }
            }
        }

        // Save & Share Button
        item {
            Button(
                onClick = {
                    viewModel.saveServiceReport { report ->
                        ReportShareHelper.shareReport(context, report)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_and_send_report_button")
            ) {
                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Save & Send Report to Customer", fontWeight = FontWeight.Bold)
            }
        }

        item {
            Spacer(modifier = Modifier.height(88.dp))
        }
    }
}

@Composable
fun ReadingAdjuster(
    label: String,
    valueText: String,
    idealRangeText: String,
    status: ChemLevelStatus,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = label, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = when (status) {
                        ChemLevelStatus.BALANCED -> Color(0xFFE8F5E9)
                        ChemLevelStatus.LOW -> Color(0xFFFFF3E0)
                        ChemLevelStatus.HIGH -> Color(0xFFFFEBEE)
                    }
                ) {
                    Text(
                        text = status.name,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = when (status) {
                            ChemLevelStatus.BALANCED -> Color(0xFF2E7D32)
                            ChemLevelStatus.LOW -> Color(0xFFE65100)
                            ChemLevelStatus.HIGH -> Color(0xFFC62828)
                        },
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(text = idealRangeText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDecrement, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Remove, contentDescription = "Decrease")
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            IconButton(onClick = onIncrement, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Add, contentDescription = "Increase")
            }
        }
    }
}

@Composable
fun ChemicalCounterRow(
    label: String,
    amount: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDecrement, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Remove, contentDescription = "Decrease")
            }
            Text(
                text = amount,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(64.dp),
                color = MaterialTheme.colorScheme.primary
            )
            IconButton(onClick = onIncrement, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Add, contentDescription = "Increase")
            }
        }
    }
}

@Composable
fun ChecklistRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
    }
}
