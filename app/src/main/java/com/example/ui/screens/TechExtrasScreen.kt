package com.example.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.DigitalDocumentCategory
import com.example.data.model.DigitalDocumentRecord
import com.example.data.model.StormAlertLevel
import com.example.ui.MainViewModel
import com.example.ui.NavigationDestination
import com.example.ui.components.TrainingAcademyTab
import com.example.util.TrainingAcademyEngine
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

private data class TruckCheckItem(
    val id: String,
    val title: String,
    val detail: String
)

private val TRUCK_PREFLIGHT_ITEMS = listOf(
    TruckCheckItem("ppe", "Chemical PPE Ready", "Splash goggles, acid-resistant gloves & closed-toe boots"),
    TruckCheckItem("eyewash", "Eyewash & Spill Kit", "2 potable eyewash bottles, baking soda neutralizer & absorbent pads"),
    TruckCheckItem("segregate", "Chlorine & Acid Segregated", "Liquid chlorine and muriatic acid strapped in separate ventilated bins"),
    TruckCheckItem("reagents", "Test Kit Reagents Fresh", "DPD #1/#2, phenol red, CYA & alkalinity reagents checked"),
    TruckCheckItem("pole_net", "Pole, Net & Brush Intact", "Leaf rake, wall brush & vacuum head secured on rack"),
    TruckCheckItem("orings", "Spare O-Rings & PTFE Lube", "Pump lid O-rings, union seals, drain plugs & Teflon tape"),
    TruckCheckItem("tools", "Hand Tools & Meter", "Multi-driver, channel locks, strap wrench & voltage tester"),
    TruckCheckItem("device", "Device Charged & Synced", "Phone/tablet battery >80%, route offline cache refreshed")
)

private const val TRUCK_PREF_NAME = "rp_tech_extras_pref"

/**
 * Field Technician "More & Extras" hub replacing Estimating in the tech bottom bar.
 * Surfaces self-paced Training Academy, Pool Volume & Dosing Quick-Calc, Truck Pre-Flight
 * Checklist, Chemical Safety & SDS Reader, Live Storm Checklist, Team Chat, and Profile switching.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TechExtrasScreen(
    viewModel: MainViewModel,
    onNavigateTo: (NavigationDestination) -> Unit,
    onOpenWaterChemistry: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onNavigateBack() }
    val context = LocalContext.current

    val suiteState by viewModel.platformUpgradesState.collectAsStateWithLifecycle()
    val technicians by viewModel.allTechnicians.collectAsStateWithLifecycle()
    val currentTech by viewModel.currentTechnician.collectAsStateWithLifecycle()
    val hasAdminAccess by viewModel.hasAdminAccess.collectAsStateWithLifecycle()

    val techName = currentTech.name.ifBlank { "Technician" }
    val readinessPct = remember(techName, suiteState.trainingProgress) {
        TrainingAcademyEngine.calculateTechnicianReadinessPercent(techName, suiteState.trainingProgress)
    }
    val passedModulesCount = remember(techName, suiteState.trainingProgress) {
        suiteState.trainingProgress.count {
            it.technicianName.equals(techName, ignoreCase = true) && it.passed
        }
    }
    val safetyAckCount = remember(techName, suiteState.safetyAcknowledgments) {
        TrainingAcademyEngine.CHEMICAL_SAFETY_PROCEDURES.count { proc ->
            suiteState.safetyAcknowledgments.containsKey("$techName::${proc.id}")
        }
    }
    val storm = suiteState.stormEvent
    val stormOpenCount = storm.checklists.count { !it.completed }

    // Daily persistent truck pre-flight checklist keyed per technician & date
    val todayKey = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }
    val prefs = remember(context) {
        context.getSharedPreferences(TRUCK_PREF_NAME, Context.MODE_PRIVATE)
    }
    val prefStorageKey = remember(techName, todayKey) {
        "preflight_${techName.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_")}_$todayKey"
    }
    var checkedTruckIds by remember(prefStorageKey) {
        val raw = prefs.getStringSet(prefStorageKey, emptySet()) ?: emptySet()
        mutableStateOf(raw.toSet())
    }
    val toggleTruckItem: (String) -> Unit = { itemId ->
        val next = if (checkedTruckIds.contains(itemId)) {
            checkedTruckIds - itemId
        } else {
            checkedTruckIds + itemId
        }
        checkedTruckIds = next
        prefs.edit().putStringSet(prefStorageKey, next).apply()
    }
    val resetTruckChecklist: () -> Unit = {
        checkedTruckIds = emptySet()
        prefs.edit().remove(prefStorageKey).apply()
    }

    // Strict RBAC: field techs only view SDS & employee reference docs here (never customer contracts)
    val techDocs = remember(suiteState.documents, hasAdminAccess) {
        suiteState.documents.filter { doc ->
            doc.category == DigitalDocumentCategory.SAFETY_DATA_SHEET ||
                doc.category == DigitalDocumentCategory.EMPLOYEE_DOCUMENT ||
                (hasAdminAccess && doc.category == DigitalDocumentCategory.WARRANTY)
        }
    }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var readerDoc by remember { mutableStateOf<DigitalDocumentRecord?>(null) }

    val tabs = listOf(
        "Extras Hub",
        "Training ($passedModulesCount/${TrainingAcademyEngine.MODULES.size})",
        "Field Tools",
        "Safety & Storm"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("tech_extras_screen")
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("tech_extras_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "More & Tech Extras",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Self-paced Training • Calculators • Truck Check • Safety & SDS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    edgePadding = 12.dp,
                    divider = {}
                ) {
                    tabs.forEachIndexed { idx, label ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = {
                                Text(
                                    text = label,
                                    fontWeight = if (selectedTab == idx) FontWeight.ExtraBold else FontWeight.Medium
                                )
                            },
                            modifier = Modifier.testTag("tech_extras_tab_$idx")
                        )
                    }
                }
                HorizontalDivider(
                    thickness = 0.8.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero readiness card
            item {
                TechExtrasHeroCard(
                    techName = techName,
                    readinessPct = readinessPct,
                    passedModulesCount = passedModulesCount,
                    totalModulesCount = TrainingAcademyEngine.MODULES.size,
                    safetyAckCount = safetyAckCount,
                    totalSafetyCount = TrainingAcademyEngine.CHEMICAL_SAFETY_PROCEDURES.size,
                    truckDoneCount = checkedTruckIds.size,
                    truckTotalCount = TRUCK_PREFLIGHT_ITEMS.size,
                    stormAlertLevel = storm.alertLevel,
                    onStartTraining = { selectedTab = 1 }
                )
            }

            when (selectedTab) {
                0 -> {
                    item {
                        Text(
                            text = "Quick Tech Resources",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    item {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ExtraActionTile(
                                icon = Icons.Filled.School,
                                title = "Training Academy",
                                subtitle = "$readinessPct% certified • Learn at your own pace",
                                accent = MaterialTheme.colorScheme.primary,
                                tag = "tech_extras_card_training",
                                onClick = { selectedTab = 1 }
                            )
                            ExtraActionTile(
                                icon = Icons.Filled.Science,
                                title = "Water Chemistry Lab",
                                subtitle = "LSI calculator & dosing formulas",
                                accent = Color(0xFF0284C7),
                                tag = "tech_extras_card_chemistry",
                                onClick = onOpenWaterChemistry
                            )
                            ExtraActionTile(
                                icon = Icons.Filled.Chat,
                                title = "Team Chat",
                                subtitle = "Message dispatch & crew",
                                accent = Color(0xFF059669),
                                tag = "tech_extras_card_chat",
                                onClick = { onNavigateTo(NavigationDestination.TEAM_CHAT) }
                            )
                            ExtraActionTile(
                                icon = Icons.Filled.Calculate,
                                title = "Volume & Dose Calc",
                                subtitle = "Gallons, chlorine, acid & salt",
                                accent = Color(0xFF0891B2),
                                tag = "tech_extras_card_calc",
                                onClick = { selectedTab = 2 }
                            )
                            ExtraActionTile(
                                icon = Icons.Filled.LocalShipping,
                                title = "Truck Pre-Flight",
                                subtitle = "${checkedTruckIds.size}/${TRUCK_PREFLIGHT_ITEMS.size} daily checks done",
                                accent = Color(0xFFD97706),
                                tag = "tech_extras_card_truck",
                                onClick = { selectedTab = 2 }
                            )
                            ExtraActionTile(
                                icon = Icons.Filled.HealthAndSafety,
                                title = "Safety & SDS Sheets",
                                subtitle = "${techDocs.size} reference sheets • $safetyAckCount ack'd",
                                accent = Color(0xFFDC2626),
                                tag = "tech_extras_card_safety",
                                onClick = { selectedTab = 3 }
                            )
                            ExtraActionTile(
                                icon = Icons.Filled.Thunderstorm,
                                title = "Storm Prep List",
                                subtitle = if (storm.alertLevel == StormAlertLevel.ALL_CLEAR) "All Clear • $stormOpenCount items" else "${storm.alertLevel.badgeText} • $stormOpenCount open",
                                accent = if (storm.alertLevel == StormAlertLevel.ALL_CLEAR) Color(0xFF475569) else Color(0xFFEA580C),
                                tag = "tech_extras_card_storm",
                                onClick = { selectedTab = 3 }
                            )
                            ExtraActionTile(
                                icon = Icons.Filled.Person,
                                title = "Switch Technician",
                                subtitle = "Signed in as $techName",
                                accent = Color(0xFF6366F1),
                                tag = "tech_extras_card_switch_tech",
                                onClick = { onNavigateTo(NavigationDestination.TECH_LOGIN) }
                            )
                        }
                    }

                    // Featured mini progress banner toward next uncertified course
                    item {
                        val nextModule = remember(techName, suiteState.trainingProgress) {
                            TrainingAcademyEngine.MODULES.firstOrNull { mod ->
                                suiteState.trainingProgress.none {
                                    it.technicianName.equals(techName, ignoreCase = true) &&
                                        it.moduleId == mod.id && it.passed
                                }
                            }
                        }
                        if (nextModule != null) {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Build,
                                        contentDescription = "Next Training Module",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Up Next in Your Training",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = nextModule.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${nextModule.category} • ~${nextModule.durationMinutes} min • Self-paced quiz",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { selectedTab = 1 },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("tech_extras_open_next_module_btn")
                                    ) {
                                        Text("Start")
                                    }
                                }
                            }
                        } else {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF059669).copy(alpha = 0.12f)),
                                border = BorderStroke(1.dp, Color(0xFF059669).copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Verified,
                                        contentDescription = "All Certified",
                                        tint = Color(0xFF059669),
                                        modifier = Modifier.size(26.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "100% Academy Certified!",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF047857)
                                        )
                                        Text(
                                            text = "All core modules completed. Use Troubleshooting & Safety sheets anytime.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        TrainingAcademyTab(
                            currentTechnicianName = techName,
                            technicians = technicians,
                            progressList = suiteState.trainingProgress,
                            safetyAcknowledgments = suiteState.safetyAcknowledgments,
                            onSubmitQuiz = { mod, ans -> viewModel.submitTrainingQuiz(mod, ans) },
                            onAcknowledgeSafety = { id, title -> viewModel.acknowledgeChemicalSafetyProcedure(id, title) }
                        )
                    }
                }

                2 -> {
                    item {
                        PoolVolumeAndDoseCalculatorCard()
                    }
                    item {
                        TruckPreflightChecklistCard(
                            techName = techName,
                            todayKey = todayKey,
                            checkedIds = checkedTruckIds,
                            onToggle = toggleTruckItem,
                            onReset = resetTruckChecklist
                        )
                    }
                }

                3 -> {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Thunderstorm,
                                        contentDescription = "Storm Status",
                                        tint = if (storm.alertLevel == StormAlertLevel.ALL_CLEAR) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            Color(0xFFEA580C)
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Florida Storm Preparedness",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = if (storm.stormName.isNotBlank()) {
                                                "${storm.stormName} • ${storm.alertLevel.label}"
                                            } else {
                                                storm.alertLevel.label
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                HorizontalDivider(thickness = 0.7.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                storm.checklists.forEach { item ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { viewModel.toggleStormChecklistItem(item.id) }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = item.completed,
                                            onCheckedChange = { viewModel.toggleStormChecklistItem(item.id) }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "${item.phase.replace('_', ' ')} • ${item.guidance}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Description,
                                        contentDescription = "Safety Data Sheets",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "SDS & Field Reference Docs (${techDocs.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                if (techDocs.isEmpty()) {
                                    Text(
                                        text = "No Safety Data Sheets or Employee Docs published yet.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    techDocs.forEach { doc ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 52.dp)
                                                .clickable { readerDoc = doc }
                                                .testTag("tech_extras_doc_${doc.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.HealthAndSafety,
                                                    contentDescription = doc.category.label,
                                                    tint = if (doc.category == DigitalDocumentCategory.SAFETY_DATA_SHEET) {
                                                        Color(0xFFDC2626)
                                                    } else {
                                                        MaterialTheme.colorScheme.primary
                                                    },
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = doc.title,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    Text(
                                                        text = "${doc.category.label} • v${doc.version}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Text(
                                                    text = "View",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    readerDoc?.let { doc ->
        AlertDialog(
            onDismissRequest = { readerDoc = null },
            title = {
                Text(
                    text = doc.title,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${doc.category.label} • Version ${doc.version}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (doc.summary.isNotBlank()) {
                        Text(text = doc.summary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    }
                    Text(text = doc.bodyContent.ifBlank { "No additional document details." }, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { readerDoc = null }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun TechExtrasHeroCard(
    techName: String,
    readinessPct: Int,
    passedModulesCount: Int,
    totalModulesCount: Int,
    safetyAckCount: Int,
    totalSafetyCount: Int,
    truckDoneCount: Int,
    truckTotalCount: Int,
    stormAlertLevel: StormAlertLevel,
    onStartTraining: () -> Unit
) {
    val gradient = Brush.linearGradient(
        colors = listOf(Color(0xFF06253A), Color(0xFF0B466C), Color(0xFF0284C7))
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(gradient)
            .padding(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "FIELD TECH HUB",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                        color = Color(0xFF7DD3FC),
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Welcome, ${techName.substringBefore(" ")}",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = if (stormAlertLevel == StormAlertLevel.ALL_CLEAR) "BLUE SKY" else stormAlertLevel.badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (stormAlertLevel == StormAlertLevel.ALL_CLEAR) Color(0xFF6EE7B7) else Color(0xFFFDE047),
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Training Certification Progress",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFE0F2FE)
                    )
                    Text(
                        text = "$passedModulesCount / $totalModulesCount ($readinessPct%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                LinearProgressIndicator(
                    progress = { (readinessPct / 100f).coerceIn(0f, 1f) },
                    color = Color(0xFF34D399),
                    trackColor = Color.White.copy(alpha = 0.22f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeroStatChip("Truck Check", "$truckDoneCount/$truckTotalCount", Modifier.weight(1f))
                HeroStatChip("Safety Ack", "$safetyAckCount/$totalSafetyCount", Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable { onStartTraining() }
                        .testTag("tech_extras_hero_training_btn")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Text(
                            text = if (passedModulesCount < totalModulesCount) "Continue" else "Review",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0B2562)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroStatChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = 0.14f),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = Color(0xFFBAE6FD))
            Text(text = value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = Color.White)
        }
    }
}

@Composable
private fun ExtraActionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = Modifier
            .widthIn(min = 152.dp, max = 350.dp)
            .heightIn(min = 104.dp)
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PoolVolumeAndDoseCalculatorCard() {
    var shape by rememberSaveable { mutableStateOf("RECT") }
    var lengthText by rememberSaveable { mutableStateOf("30") }
    var widthText by rememberSaveable { mutableStateOf("15") }
    var depthText by rememberSaveable { mutableStateOf("5") }
    var saltDeltaText by rememberSaveable { mutableStateOf("500") }

    val factor = when (shape) {
        "OVAL" -> 6.7
        "KIDNEY" -> 7.0
        else -> 7.5
    }
    val l = lengthText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val w = widthText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val d = depthText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val saltDelta = saltDeltaText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

    val gallons = (l * w * d * factor).toInt()
    val gal10k = gallons / 10_000.0
    val liquidClOzFor2Ppm = (gal10k * 25.6).toInt()
    val acidOzForPhDrop = (gal10k * 12.0).toInt()
    val bicarbOzFor10PpmTa = (gal10k * 24.0).toInt()
    val saltLbs = ceil(gallons * (saltDelta / 1_000_000.0) * 8.34).toInt()
    val saltBags40 = if (saltLbs > 0) ceil(saltLbs / 40.0).toInt() else 0
    val nf = remember { NumberFormat.getIntegerInstance(Locale.US) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tech_extras_calc_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Calculate, contentDescription = "Pool Calculator", tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text("Pool Volume & Quick-Dose Calculator", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                    Text("Estimated gallons & field dosing rules-of-thumb", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = shape == "RECT",
                    onClick = { shape = "RECT" },
                    label = { Text("Rectangular (7.5)") },
                    modifier = Modifier.testTag("calc_shape_rect")
                )
                FilterChip(
                    selected = shape == "KIDNEY",
                    onClick = { shape = "KIDNEY" },
                    label = { Text("Kidney (7.0)") },
                    modifier = Modifier.testTag("calc_shape_kidney")
                )
                FilterChip(
                    selected = shape == "OVAL",
                    onClick = { shape = "OVAL" },
                    label = { Text("Oval (6.7)") },
                    modifier = Modifier.testTag("calc_shape_oval")
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = lengthText,
                    onValueChange = { lengthText = it },
                    label = { Text("Length (ft)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = widthText,
                    onValueChange = { widthText = it },
                    label = { Text("Width (ft)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = depthText,
                    onValueChange = { depthText = it },
                    label = { Text("Avg Depth") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = saltDeltaText,
                onValueChange = { saltDeltaText = it },
                label = { Text("Desired Salt Boost (ppm)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Est. Volume: ${nf.format(gallons)} gal",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "• +2 ppm Free Chlorine (10% liquid): ~$liquidClOzFor2Ppm fl oz",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "• −0.2 pH (31.45% muriatic acid, avg TA): ~$acidOzForPhDrop fl oz",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "• +10 ppm Alkalinity (baking soda): ~$bicarbOzFor10PpmTa oz by weight",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "• +${saltDelta.toInt()} ppm Salt: ~$saltLbs lbs (~$saltBags40 × 40-lb bags)",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun TruckPreflightChecklistCard(
    techName: String,
    todayKey: String,
    checkedIds: Set<String>,
    onToggle: (String) -> Unit,
    onReset: () -> Unit
) {
    val pct = if (TRUCK_PREFLIGHT_ITEMS.isEmpty()) 0 else (checkedIds.size * 100) / TRUCK_PREFLIGHT_ITEMS.size
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tech_extras_truck_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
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
                        imageVector = if (pct == 100) Icons.Filled.CheckCircle else Icons.Filled.LocalShipping,
                        contentDescription = "Truck Checklist",
                        tint = if (pct == 100) Color(0xFF059669) else MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "Morning Truck Pre-Flight",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "$techName • $todayKey • ${checkedIds.size}/${TRUCK_PREFLIGHT_ITEMS.size} ($pct%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TextButton(
                    onClick = onReset,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("truck_check_reset_btn")
                ) {
                    Text("Reset")
                }
            }
            LinearProgressIndicator(
                progress = { (pct / 100f).coerceIn(0f, 1f) },
                color = if (pct == 100) Color(0xFF059669) else MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
            )
            TRUCK_PREFLIGHT_ITEMS.forEach { item ->
                val checked = checkedIds.contains(item.id)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onToggle(item.id) }
                        .padding(vertical = 2.dp)
                        .testTag("truck_check_${item.id}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { onToggle(item.id) }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = item.detail,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
