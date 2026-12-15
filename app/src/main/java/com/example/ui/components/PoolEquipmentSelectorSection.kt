package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.util.PoolEquipmentCatalog

/**
 * Compact Equipment Pad Summary Card for Customer Add/Edit forms.
 * Keeps the Customer Edit form clean and launches a full configurable
 * Pool Equipment Configurator pop-up modal on tap.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PoolEquipmentSelectorSection(
    equipmentNotes: String,
    onEquipmentNotesChange: (String) -> Unit,
    testTagPrefix: String = "cust_equip",
    modifier: Modifier = Modifier
) {
    var showConfigPopup by remember { mutableStateOf(false) }
    val parsed = remember(equipmentNotes) { PoolEquipmentCatalog.parseEquipmentNotes(equipmentNotes) }

    val summaryChips = remember(parsed) {
        buildList {
            if (parsed.pump != PoolEquipmentCatalog.NONE_LABEL) add("Pump" to parsed.pump)
            if (parsed.filter != PoolEquipmentCatalog.NONE_LABEL) add("Filter" to parsed.filter)
            if (parsed.sanitizer != PoolEquipmentCatalog.NONE_LABEL) add("Sanitizer" to parsed.sanitizer)
            if (parsed.heater != PoolEquipmentCatalog.NONE_LABEL) add("Heater" to parsed.heater)
            if (parsed.automation != PoolEquipmentCatalog.NONE_LABEL) add("Auto" to parsed.automation)
            if (parsed.cleaner != PoolEquipmentCatalog.NONE_LABEL) add("Cleaner" to parsed.cleaner)
            if (parsed.boosterPump != PoolEquipmentCatalog.NONE_LABEL) add("Booster" to parsed.boosterPump)
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        onClick = { showConfigPopup = true },
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_summary_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        Icons.Default.Build,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "Pool Equipment Pad",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (parsed.configuredCount > 0) {
                                "${parsed.configuredCount} equipment item${if (parsed.configuredCount == 1) "" else "s"} configured"
                            } else if (equipmentNotes.isNotBlank()) {
                                "Custom equipment notes saved"
                            } else {
                                "Tap to configure pump, filter, heater, salt & parts"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FilledTonalButton(
                    onClick = { showConfigPopup = true },
                    modifier = Modifier.testTag("${testTagPrefix}_open_popup_btn")
                ) {
                    Icon(
                        Icons.Default.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (parsed.configuredCount > 0 || equipmentNotes.isNotBlank()) "Configure" else "Setup")
                }
            }

            if (summaryChips.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    summaryChips.take(4).forEach { (cat, model) ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = "$cat: $model",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (summaryChips.size > 4) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "+${summaryChips.size - 4} more",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            } else if (equipmentNotes.isNotBlank()) {
                Text(
                    text = equipmentNotes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (showConfigPopup) {
        PoolEquipmentConfigDialog(
            initialEquipmentNotes = equipmentNotes,
            testTagPrefix = testTagPrefix,
            onDismiss = { showConfigPopup = false },
            onSave = { formatted ->
                onEquipmentNotesChange(formatted)
                showConfigPopup = false
            }
        )
    }
}

/**
 * Full-screen/large configurable Equipment Pad pop-up dialog with 1-click brand ecosystem presets,
 * pre-programmed current industry dropdowns, replacement cartridge/part numbers, filter clean
 * schedules, install year, serial numbers, and custom equipment notes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PoolEquipmentConfigDialog(
    initialEquipmentNotes: String,
    testTagPrefix: String = "cust_equip",
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var draft by remember(initialEquipmentNotes) {
        mutableStateOf(PoolEquipmentCatalog.parseEquipmentNotes(initialEquipmentNotes))
    }
    val previewSummary = remember(draft) { PoolEquipmentCatalog.formatEquipmentNotes(draft) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            shadowElevation = 16.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f)
                .testTag("${testTagPrefix}_config_popup")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Equipment Pad Configurator",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Pre-programmed models, parts, schedules & serials",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("${testTagPrefix}_popup_close")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close equipment configurator")
                    }
                }
                HorizontalDivider()

                // Scrollable body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1-Click Brand Ecosystem Quick Presets
                    Text(
                        text = "QUICK BRAND ECOSYSTEM PRESETS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 0.8.sp
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(PoolEquipmentCatalog.presets, key = { it.id }) { preset ->
                            FilterChip(
                                selected = draft.pump == preset.config.pump && draft.filter == preset.config.filter,
                                onClick = {
                                    draft = preset.config.copy(
                                        filterPartNumber = draft.filterPartNumber,
                                        installYear = draft.installYear,
                                        serialNumbers = draft.serialNumbers,
                                        extraNotes = draft.extraNotes
                                    )
                                },
                                label = { Text(preset.label, fontSize = 12.sp) }
                            )
                        }
                        item(key = "clear_all") {
                            FilterChip(
                                selected = false,
                                onClick = { draft = PoolEquipmentCatalog.ParsedEquipment() },
                                label = { Text("Clear All", fontSize = 12.sp) }
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                    Text(
                        text = "CORE PAD EQUIPMENT",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 0.8.sp
                    )

                    EquipmentDropdownField(
                        label = "Pool Pump",
                        selected = draft.pump,
                        options = PoolEquipmentCatalog.pumps,
                        onSelected = { v -> draft = draft.copy(pump = v) },
                        testTag = "${testTagPrefix}_pump"
                    )

                    EquipmentDropdownField(
                        label = "Pool Filter",
                        selected = draft.filter,
                        options = PoolEquipmentCatalog.filters,
                        onSelected = { v -> draft = draft.copy(filter = v) },
                        testTag = "${testTagPrefix}_filter"
                    )

                    EquipmentDropdownField(
                        label = "Sanitizer / Salt System",
                        selected = draft.sanitizer,
                        options = PoolEquipmentCatalog.sanitizers,
                        onSelected = { v -> draft = draft.copy(sanitizer = v) },
                        testTag = "${testTagPrefix}_sanitizer"
                    )

                    EquipmentDropdownField(
                        label = "Heater / Heat Pump",
                        selected = draft.heater,
                        options = PoolEquipmentCatalog.heaters,
                        onSelected = { v -> draft = draft.copy(heater = v) },
                        testTag = "${testTagPrefix}_heater"
                    )

                    EquipmentDropdownField(
                        label = "Automation & Controls",
                        selected = draft.automation,
                        options = PoolEquipmentCatalog.automations,
                        onSelected = { v -> draft = draft.copy(automation = v) },
                        testTag = "${testTagPrefix}_automation"
                    )

                    EquipmentDropdownField(
                        label = "Pool Cleaner",
                        selected = draft.cleaner,
                        options = PoolEquipmentCatalog.cleaners,
                        onSelected = { v -> draft = draft.copy(cleaner = v) },
                        testTag = "${testTagPrefix}_cleaner"
                    )

                    EquipmentDropdownField(
                        label = "Cleaner Booster Pump (Optional)",
                        selected = draft.boosterPump,
                        options = PoolEquipmentCatalog.boosterPumps,
                        onSelected = { v -> draft = draft.copy(boosterPump = v) },
                        testTag = "${testTagPrefix}_booster"
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                    Text(
                        text = "PARTS, MAINTENANCE & SERIALS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 0.8.sp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = draft.filterPartNumber,
                            onValueChange = { draft = draft.copy(filterPartNumber = it) },
                            label = { Text("Cartridge / Grid Part #") },
                            placeholder = { Text("e.g. C-7471") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("${testTagPrefix}_part_number")
                        )
                        OutlinedTextField(
                            value = draft.installYear,
                            onValueChange = { draft = draft.copy(installYear = it.take(10)) },
                            label = { Text("Install Year") },
                            placeholder = { Text("2025") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.7f)
                                .testTag("${testTagPrefix}_install_year")
                        )
                    }

                    EquipmentDropdownField(
                        label = "Filter Clean / Backwash Schedule",
                        selected = draft.filterCleanInterval,
                        options = PoolEquipmentCatalog.filterCleanIntervals,
                        onSelected = { v -> draft = draft.copy(filterCleanInterval = v) },
                        testTag = "${testTagPrefix}_clean_interval"
                    )

                    OutlinedTextField(
                        value = draft.serialNumbers,
                        onValueChange = { draft = draft.copy(serialNumbers = it) },
                        label = { Text("Serial Numbers / Warranty Info") },
                        placeholder = { Text("e.g. Pump SN 12345, Cell SN 98765") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("${testTagPrefix}_serials")
                    )

                    OutlinedTextField(
                        value = draft.extraNotes,
                        onValueChange = { draft = draft.copy(extraNotes = it) },
                        label = { Text("Custom Pad Notes / Additional Hardware") },
                        placeholder = { Text("e.g. Variable speed runs 8am-4pm @ 2200 RPM, check valve on spa") },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("${testTagPrefix}_extra_notes")
                    )

                    if (previewSummary.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "SAVED EQUIPMENT PROFILE PREVIEW",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = previewSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()
                // Footer actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onSave(previewSummary) },
                        modifier = Modifier.testTag("${testTagPrefix}_popup_save")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Apply Equipment")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EquipmentDropdownField(
    label: String,
    selected: String,
    options: List<String>,
    onSelected: (String) -> Unit,
    testTag: String
) {
    var expanded by remember { mutableStateOf(false) }
    val displayOptions = remember(options, selected) {
        if (selected.isNotBlank() && selected != PoolEquipmentCatalog.NONE_LABEL && !options.contains(selected)) {
            listOf(PoolEquipmentCatalog.NONE_LABEL, selected) + options.drop(1)
        } else {
            options
        }
    }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded }
    ) {
        OutlinedTextField(
            value = selected,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                .fillMaxWidth()
                .testTag(testTag)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 320.dp)
        ) {
            displayOptions.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (option == selected) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    onClick = {
                        onSelected(option)
                        expanded = false
                    }
                )
            }
        }
    }
}
