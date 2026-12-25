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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Sync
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
import androidx.compose.runtime.mutableLongStateOf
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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

private val EOD_CLOSEOUT_ITEMS = listOf(
    TruckCheckItem("eod_caps", "Chemical Caps & Bins Locked", "All acid & chlorine carboys capped tight and strapped"),
    TruckCheckItem("eod_trash", "Empty Containers & Debris Cleared", "No leaking jugs, spent tabs, or skimmer waste left on bed"),
    TruckCheckItem("eod_reports", "All Route Stops & Photos Logged", "Pending water readings, chemical doses, and photos submitted"),
    TruckCheckItem("eod_sync", "Device Synced Before Leaving", "Offline queue drained on Wi-Fi or strong LTE signal"),
    TruckCheckItem("eod_keys", "Customer Keys & Gate Codes Secured", "All lockboxes closed and truck doors locked for overnight")
)

/**
 * Priority 3 — Advanced Technician Resources / More & Extras Hub.
 * Integrates directly with existing TrainingAcademyEngine, ChemicalCalculator,
 * chemicalInventory, WorkOrder flagging, Team Chat, and SyncInfo without duplication.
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
    val chemicals by viewModel.chemicalInventory.collectAsStateWithLifecycle()
    val companyParams by viewModel.companyParameters.collectAsStateWithLifecycle()
    val visibleCustomers by viewModel.visibleCustomers.collectAsStateWithLifecycle()
    val allReports by viewModel.allReports.collectAsStateWithLifecycle()
    val allWorkOrders by viewModel.allWorkOrders.collectAsStateWithLifecycle()
    val syncInfo by viewModel.syncInfo.collectAsStateWithLifecycle()
    val chatChannels by viewModel.chatChannels.collectAsStateWithLifecycle()
    val activeChatId by viewModel.activeChatChannelId.collectAsStateWithLifecycle()

    val activeTenantId by viewModel.activeTenantId.collectAsStateWithLifecycle()
    val linkedFirebaseUid by viewModel.linkedFirebaseUid.collectAsStateWithLifecycle()
    val techName = currentTech.name.ifBlank { "Technician" }
    val techId = currentTech.id
    val techKey = remember(techId, techName) { sanitizeKeyPart(techId.ifBlank { techName }) }
    val todayKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val prefs = remember(context) { context.getSharedPreferences(EXTRAS_PREF_FILE, Context.MODE_PRIVATE) }

    val readinessPct = remember(techName, techId, activeTenantId, linkedFirebaseUid, suiteState.trainingProgress) {
        TrainingAcademyEngine.calculateTechnicianReadinessPercent(techName, suiteState.trainingProgress, techId, activeTenantId, linkedFirebaseUid)
    }
    val passedModulesCount = remember(techName, techId, activeTenantId, linkedFirebaseUid, suiteState.trainingProgress) {
        suiteState.trainingProgress.count {
            TrainingAcademyEngine.matchesTechnician(it, techName, techId, activeTenantId, linkedFirebaseUid) &&
                TrainingAcademyEngine.isAuthoritativelyCertified(it)
        }
    }
    val safetyAckCount = remember(techName, techId, activeTenantId, linkedFirebaseUid, suiteState.safetyAcknowledgments) {
        TrainingAcademyEngine.CHEMICAL_SAFETY_PROCEDURES.count { proc ->
            TrainingAcademyEngine.hasSafetyAck(suiteState.safetyAcknowledgments, proc.id, techName, techId, activeTenantId, linkedFirebaseUid)
        }
    }
    val storm = suiteState.stormEvent
    val stormOpenCount = storm.checklists.count { !it.completed }
    val unreadChatCount = viewModel.totalChatUnreadCount()
    val targetChatChannelId = remember(activeChatId, chatChannels) {
        activeChatId.ifBlank { chatChannels.firstOrNull()?.id ?: "company_general" }
    }

    // Persistent Opening & Closing checklists per tech & date
    val prefOpeningKey = remember(techKey, todayKey) { "preflight_${techKey}_$todayKey" }
    val prefClosingKey = remember(techKey, todayKey) { "closeout_${techKey}_$todayKey" }
    var checkedTruckIds by remember(prefOpeningKey) {
        mutableStateOf((prefs.getStringSet(prefOpeningKey, emptySet()) ?: emptySet()).toSet())
    }
    var checkedCloseoutIds by remember(prefClosingKey) {
        mutableStateOf((prefs.getStringSet(prefClosingKey, emptySet()) ?: emptySet()).toSet())
    }
    val toggleOpening: (String) -> Unit = { id ->
        val next = if (id in checkedTruckIds) checkedTruckIds - id else checkedTruckIds + id
        checkedTruckIds = next
        prefs.edit().putStringSet(prefOpeningKey, next).apply()
    }
    val toggleCloseout: (String) -> Unit = { id ->
        val next = if (id in checkedCloseoutIds) checkedCloseoutIds - id else checkedCloseoutIds + id
        checkedCloseoutIds = next
        prefs.edit().putStringSet(prefClosingKey, next).apply()
    }

    // Persistent Shift Clock state per tech
    var activeClockInMs by remember(techKey) { mutableLongStateOf(prefs.getLong("shift_in_$techKey", 0L)) }
    var activeBreakStartMs by remember(techKey) { mutableLongStateOf(prefs.getLong("shift_break_start_$techKey", 0L)) }
    var accumulatedBreakMs by remember(techKey) { mutableLongStateOf(prefs.getLong("shift_break_acc_$techKey", 0L)) }
    var shiftHistory by remember(techKey) { mutableStateOf(loadShiftHistory(context, techName)) }

    // Persistent Field Notebook per tech
    var notebookEntries by remember(techKey) { mutableStateOf(loadNotebookEntries(context, techName)) }

    // Strict RBAC: field techs only view SDS & employee handbooks here
    val techDocs = remember(suiteState.documents, hasAdminAccess) {
        suiteState.documents.filter { doc ->
            doc.category == DigitalDocumentCategory.SAFETY_DATA_SHEET ||
                doc.category == DigitalDocumentCategory.EMPLOYEE_DOCUMENT ||
                (hasAdminAccess && doc.category == DigitalDocumentCategory.WARRANTY)
        }
    }

    // Navigation inside Extras Hub (5 clean focused tabs)
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var academyInitialSubTab by rememberSaveable { mutableStateOf("MODULES") }
    var prefillIssueNote by rememberSaveable { mutableStateOf("") }
    var prefillIssueCategory by rememberSaveable { mutableStateOf("Equipment Fault") }
    var readerDoc by remember { mutableStateOf<DigitalDocumentRecord?>(null) }

    val lowStockCount = remember(chemicals) { chemicals.count { it.quantity <= it.reorderThreshold } }
    val tabs = listOf(
        "Hub",
        "Shift & Stock",
        "Tools & Fix",
        "Academy",
        "Safety & Sync"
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
                            text = "Priority 3 Technician Resources • Live Field Hub",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (syncInfo.isOnline) Color(0xFF059669).copy(alpha = 0.14f) else Color(0xFFD97706).copy(alpha = 0.16f),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { selectedTab = 4 }
                            .heightIn(min = 36.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = if (syncInfo.isOnline) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                                contentDescription = "Sync status",
                                tint = if (syncInfo.isOnline) Color(0xFF059669) else Color(0xFFD97706),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (!syncInfo.isOnline) "Offline" else if (syncInfo.pendingCount > 0) "${syncInfo.pendingCount} pending" else "Synced",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                fontWeight = FontWeight.ExtraBold,
                                color = if (syncInfo.isOnline) Color(0xFF047857) else Color(0xFFB45309)
                            )
                        }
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
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp)
                .align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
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
                    unreadChatCount = unreadChatCount,
                    isOnShift = activeClockInMs > 0L,
                    stormAlertLevel = storm.alertLevel,
                    onStartTraining = { academyInitialSubTab = "MODULES"; selectedTab = 3 },
                    onOpenShift = { selectedTab = 1 },
                    onOpenChat = { onNavigateTo(NavigationDestination.TEAM_CHAT) }
                )
            }

            when (selectedTab) {
                0 -> {
                    item {
                        GroupSectionLabel("Field Operations")
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ExtraActionTile(
                                icon = Icons.Filled.Schedule,
                                title = "Shift & Daily Check",
                                subtitle = if (activeClockInMs > 0L) "On Shift • ${checkedTruckIds.size}/${TRUCK_PREFLIGHT_ITEMS.size} pre-flight" else "Clock in • ${checkedTruckIds.size}/${TRUCK_PREFLIGHT_ITEMS.size} ready",
                                accent = Color(0xFF059669),
                                tag = "tech_extras_card_truck",
                                onClick = { selectedTab = 1 }
                            )
                            ExtraActionTile(
                                icon = Icons.Filled.Inventory2,
                                title = "Truck Stock & Parts",
                                subtitle = if (lowStockCount > 0) "$lowStockCount low stock • Request parts" else "${chemicals.size} live SKUs • Request parts",
                                accent = if (lowStockCount > 0) Color(0xFFD97706) else Color(0xFF0284C7),
                                tag = "tech_extras_card_inventory",
                                onClick = { selectedTab = 1 }
                            )
                            ExtraActionTile(
                                icon = Icons.Filled.Calculate,
                                title = "Validated Calculators",
                                subtitle = "Dose, LSI, CYA/FC & turnover",
                                accent = Color(0xFF0891B2),
                                tag = "tech_extras_card_calc",
                                onClick = { selectedTab = 2 }
                            )
                            ExtraActionTile(
                                icon = Icons.Filled.Build,
                                title = "Troubleshoot & Codes",
                                subtitle = "${TrainingAcademyEngine.TROUBLESHOOTING_GUIDES.size} guides • ${TrainingAcademyEngine.EQUIPMENT_ERROR_CODES.size} fault codes",
                                accent = Color(0xFF4F46E5),
                                tag = "tech_extras_card_troubleshoot",
                                onClick = { selectedTab = 2 }
                            )
                        }
                    }

                    item {
                        GroupSectionLabel("Learn, Grow & Notes")
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ExtraActionTile(
                                icon = Icons.Filled.School,
                                title = "Training & Exams",
                                subtitle = "$readinessPct% certified • 4 Core + 4 Adv",
                                accent = MaterialTheme.colorScheme.primary,
                                tag = "tech_extras_card_training",
                                onClick = { academyInitialSubTab = "MODULES"; selectedTab = 3 }
                            )
                            ExtraActionTile(
                                icon = Icons.Filled.PlayArrow,
                                title = "Video Library",
                                subtitle = "${TrainingAcademyEngine.TRAINING_VIDEOS.size} pro pool & repair videos",
                                accent = Color(0xFFDC2626),
                                tag = "tech_extras_card_videos",
                                onClick = { academyInitialSubTab = "VIDEOS"; selectedTab = 3 }
                            )
                            ExtraActionTile(
                                icon = Icons.Filled.Style,
                                title = "Study Flashcards",
                                subtitle = "${TrainingAcademyEngine.STUDY_FLASHCARDS.size} flip cards for exam prep",
                                accent = Color(0xFF7C3AED),
                                tag = "tech_extras_card_flashcards",
                                onClick = { academyInitialSubTab = "FLASHCARDS"; selectedTab = 3 }
                            )
                            ExtraActionTile(
                                icon = Icons.Filled.Bookmark,
                                title = "Notes & Playbooks",
                                subtitle = "${notebookEntries.size} saved notes • 4 SOPs",
                                accent = Color(0xFF6366F1),
                                tag = "tech_extras_card_notebook",
                                onClick = { selectedTab = 3 }
                            )
                        }
                    }

                    item {
                        GroupSectionLabel("Safety, Support & Offline Recovery")
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ExtraActionTile(
                                icon = Icons.Filled.ReportProblem,
                                title = "Report Issue",
                                subtitle = "Flag fault or hazard to Dispatch",
                                accent = Color(0xFFDC2626),
                                tag = "tech_extras_card_report_issue",
                                onClick = { selectedTab = 4 }
                            )
                            ExtraActionTile(
                                icon = Icons.Filled.HealthAndSafety,
                                title = "Safety & SDS Library",
                                subtitle = "${techDocs.size} sheets • $safetyAckCount ack'd",
                                accent = Color(0xFFB91C1C),
                                tag = "tech_extras_card_safety",
                                onClick = { selectedTab = 4 }
                            )
                            ExtraActionTile(
                                icon = Icons.Filled.Chat,
                                title = "Team Chat & Assist",
                                subtitle = if (unreadChatCount > 0) "$unreadChatCount unread • Ping crew" else "Quick help from dispatch",
                                accent = Color(0xFF059669),
                                tag = "tech_extras_card_chat",
                                onClick = { onNavigateTo(NavigationDestination.TEAM_CHAT) }
                            )
                            ExtraActionTile(
                                icon = Icons.Filled.Sync,
                                title = "Sync & Recovery",
                                subtitle = if (syncInfo.pendingCount > 0) "${syncInfo.pendingCount} pending uploads" else "Offline cache healthy",
                                accent = Color(0xFF0284C7),
                                tag = "tech_extras_card_sync",
                                onClick = { selectedTab = 4 }
                            )
                            ExtraActionTile(
                                icon = Icons.Filled.Science,
                                title = "Water Chemistry Lab",
                                subtitle = "Full interactive testing console",
                                accent = Color(0xFF0E7490),
                                tag = "tech_extras_card_chemistry",
                                onClick = onOpenWaterChemistry
                            )
                            ExtraActionTile(
                                icon = Icons.Filled.Person,
                                title = "Switch Technician",
                                subtitle = "Active: $techName",
                                accent = Color(0xFF475569),
                                tag = "tech_extras_card_switch_tech",
                                onClick = { onNavigateTo(NavigationDestination.TECH_LOGIN) }
                            )
                        }
                    }

                    item {
                        val nextModule = remember(techName, techId, activeTenantId, linkedFirebaseUid, suiteState.trainingProgress) {
                            TrainingAcademyEngine.MODULES.firstOrNull { mod ->
                                suiteState.trainingProgress.none {
                                    TrainingAcademyEngine.matchesTechnician(it, techName, techId, activeTenantId, linkedFirebaseUid) &&
                                        it.moduleId == mod.id && TrainingAcademyEngine.isAuthoritativelyCertified(it)
                                }
                            }
                        }
                        if (nextModule != null) {
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f)),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(Icons.Filled.EmojiEvents, contentDescription = "Up Next", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("UP NEXT IN ACADEMY", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp), fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                                        Text(nextModule.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.ExtraBold)
                                        Text("${nextModule.category} • ~${nextModule.durationMinutes} min • Self-paced quiz", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    OutlinedButton(
                                        onClick = { academyInitialSubTab = "MODULES"; selectedTab = 3 },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("tech_extras_open_next_module_btn")
                                    ) {
                                        Text("Start", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        } else {
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF059669).copy(alpha = 0.12f)),
                                border = BorderStroke(1.dp, Color(0xFF059669).copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(Icons.Filled.Verified, contentDescription = "All Certified", tint = Color(0xFF059669), modifier = Modifier.size(28.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("100% Academy Certified!", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.ExtraBold, color = Color(0xFF047857))
                                        Text("Every Core & Advanced certification complete. Review playbooks or assist crew anytime.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        ShiftClockCard(
                            techName = techName,
                            activeClockInMs = activeClockInMs,
                            activeBreakStartMs = activeBreakStartMs,
                            accumulatedBreakMs = accumulatedBreakMs,
                            shiftHistory = shiftHistory,
                            onClockIn = {
                                val now = System.currentTimeMillis()
                                activeClockInMs = now
                                activeBreakStartMs = 0L
                                accumulatedBreakMs = 0L
                                prefs.edit()
                                    .putLong("shift_in_$techKey", now)
                                    .putLong("shift_break_start_$techKey", 0L)
                                    .putLong("shift_break_acc_$techKey", 0L)
                                    .apply()
                            },
                            onToggleBreak = {
                                val now = System.currentTimeMillis()
                                if (activeBreakStartMs > 0L) {
                                    val delta = (now - activeBreakStartMs).coerceAtLeast(0L)
                                    accumulatedBreakMs += delta
                                    activeBreakStartMs = 0L
                                    prefs.edit()
                                        .putLong("shift_break_start_$techKey", 0L)
                                        .putLong("shift_break_acc_$techKey", accumulatedBreakMs)
                                        .apply()
                                } else {
                                    activeBreakStartMs = now
                                    prefs.edit().putLong("shift_break_start_$techKey", now).apply()
                                }
                            },
                            onClockOut = {
                                val now = System.currentTimeMillis()
                                val extraBreak = if (activeBreakStartMs > 0L) (now - activeBreakStartMs).coerceAtLeast(0L) else 0L
                                val totalBreakMin = ((accumulatedBreakMs + extraBreak) / 60_000L).toInt()
                                if (activeClockInMs > 0L) {
                                    val entry = ShiftEntry(
                                        id = "shift_$now",
                                        dateKey = todayKey,
                                        clockInMs = activeClockInMs,
                                        clockOutMs = now,
                                        breakMinutes = totalBreakMin
                                    )
                                    val updated = listOf(entry) + shiftHistory
                                    shiftHistory = updated.take(14)
                                    saveShiftHistory(context, techName, shiftHistory)
                                }
                                activeClockInMs = 0L
                                activeBreakStartMs = 0L
                                accumulatedBreakMs = 0L
                                prefs.edit()
                                    .putLong("shift_in_$techKey", 0L)
                                    .putLong("shift_break_start_$techKey", 0L)
                                    .putLong("shift_break_acc_$techKey", 0L)
                                    .apply()
                            }
                        )
                    }
                    item {
                        DailyChecklistsCard(
                            techName = techName,
                            todayKey = todayKey,
                            openingCheckedIds = checkedTruckIds,
                            closingCheckedIds = checkedCloseoutIds,
                            onToggleOpening = toggleOpening,
                            onToggleClosing = toggleCloseout,
                            onResetOpening = {
                                checkedTruckIds = emptySet()
                                prefs.edit().remove(prefOpeningKey).apply()
                            },
                            onResetClosing = {
                                checkedCloseoutIds = emptySet()
                                prefs.edit().remove(prefClosingKey).apply()
                            }
                        )
                    }
                    item {
                        TruckInventoryAndPartsCard(
                            chemicals = chemicals,
                            onRestockChemical = { chem -> viewModel.restockChemical(chem.id, 1.0) },
                            onRequestPartToChat = { item, qty, notes ->
                                val notePart = if (notes.isNotBlank()) " • $notes" else ""
                                viewModel.sendCompanyChatMessage(
                                    channelId = targetChatChannelId,
                                    text = "[PARTS REQUEST] $techName needs $qty × $item$notePart"
                                )
                            }
                        )
                    }
                }

                2 -> {
                    item {
                        ValidatedCalculatorsSuiteCard(
                            companyParameters = companyParams,
                            onOpenFullWaterLab = onOpenWaterChemistry
                        )
                    }
                    item {
                        TroubleshootingKnowledgeBaseCard(
                            onEscalateIssue = { category, summary ->
                                prefillIssueCategory = category
                                prefillIssueNote = summary
                                selectedTab = 4
                            }
                        )
                    }
                }

                3 -> {
                    item {
                        TechnicianAchievementsCard(
                            techName = techName,
                            progressList = suiteState.trainingProgress,
                            safetyAckCount = safetyAckCount,
                            truckChecksDone = checkedTruckIds.size,
                            truckChecksTotal = TRUCK_PREFLIGHT_ITEMS.size,
                            shiftsLoggedCount = shiftHistory.size,
                            notesCount = notebookEntries.size,
                            techId = techId,
                            tenantId = activeTenantId,
                            linkedAuthUid = linkedFirebaseUid
                        )
                    }
                    item {
                        TrainingAcademyTab(
                            currentTechnicianName = techName,
                            technicians = technicians,
                            progressList = suiteState.trainingProgress,
                            safetyAcknowledgments = suiteState.safetyAcknowledgments,
                            onSubmitQuiz = { mod, ans -> viewModel.submitTrainingQuiz(mod, ans) },
                            onAcknowledgeSafety = { id, title -> viewModel.acknowledgeChemicalSafetyProcedure(id, title) },
                            initialSubTab = academyInitialSubTab,
                            currentTechnicianId = techId,
                            tenantId = activeTenantId,
                            linkedFirebaseUid = linkedFirebaseUid
                        )
                    }
                    item {
                        FieldNotebookAndPlaybooksCard(
                            notes = notebookEntries,
                            onAddNote = { tag, title, body ->
                                val entry = TechNotebookEntry(
                                    id = "note_${System.currentTimeMillis()}",
                                    tag = tag,
                                    title = title,
                                    body = body,
                                    createdAtMs = System.currentTimeMillis()
                                )
                                val updated = listOf(entry) + notebookEntries
                                notebookEntries = updated.take(40)
                                saveNotebookEntries(context, techName, notebookEntries)
                            },
                            onDeleteNote = { id ->
                                val updated = notebookEntries.filterNot { it.id == id }
                                notebookEntries = updated
                                saveNotebookEntries(context, techName, updated)
                            },
                            onShareNoteToChat = { note ->
                                viewModel.sendCompanyChatMessage(
                                    channelId = targetChatChannelId,
                                    text = "[FIELD NOTE • ${note.tag}] ${note.title}: ${note.body}"
                                )
                            }
                        )
                    }
                }

                4 -> {
                    item {
                        PersonalSyncRecoveryCard(
                            syncInfo = syncInfo,
                            cachedCustomersCount = visibleCustomers.size,
                            cachedReportsCount = allReports.size,
                            cachedWorkOrdersCount = allWorkOrders.size,
                            onSyncNow = { viewModel.backupAllDataToCloud(forceFullSync = true) }
                        )
                    }
                    item {
                        QuickIssueReportCard(
                            customers = visibleCustomers,
                            prefillIssueNote = prefillIssueNote,
                            prefillCategory = prefillIssueCategory,
                            onSubmitIssue = { cust, cat, prio, details, alertChat ->
                                viewModel.flagFieldEquipmentIssue(
                                    customer = cust,
                                    category = cat,
                                    priority = prio,
                                    notes = details
                                )
                                if (alertChat) {
                                    val prefix = if (cat.contains("Safety", true) || prio == "Urgent") "[SAFETY ALERT]" else "[ISSUE FLAGGED]"
                                    viewModel.sendCompanyChatMessage(
                                        channelId = targetChatChannelId,
                                        text = "$prefix ${cust.name} — $cat ($prio): $details"
                                    )
                                }
                                prefillIssueNote = ""
                            }
                        )
                    }
                    item {
                        TeamAssistQuickCard(
                            unreadCount = unreadChatCount,
                            onSendQuickPing = { msg ->
                                viewModel.sendCompanyChatMessage(
                                    channelId = targetChatChannelId,
                                    text = msg
                                )
                            },
                            onOpenFullChat = { onNavigateTo(NavigationDestination.TEAM_CHAT) }
                        )
                    }
                    item {
                        SafetyAndSdsLibraryCard(
                            techDocs = techDocs,
                            safetyAckCount = safetyAckCount,
                            onOpenDoc = { readerDoc = it },
                            onOpenSafetyAck = { academyInitialSubTab = "SAFETY"; selectedTab = 3 }
                        )
                    }
                    item {
                        ExtrasSectionCard(
                            icon = Icons.Filled.Thunderstorm,
                            title = "Florida Storm Preparedness",
                            subtitle = if (storm.stormName.isNotBlank()) "${storm.stormName} • ${storm.alertLevel.label}" else storm.alertLevel.label,
                            accent = if (storm.alertLevel == StormAlertLevel.ALL_CLEAR) MaterialTheme.colorScheme.primary else Color(0xFFEA580C)
                        ) {
                            storm.checklists.forEach { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { viewModel.toggleStormChecklistItem(item.id) }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = item.completed,
                                        onCheckedChange = { viewModel.toggleStormChecklistItem(item.id) }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text("${item.phase.replace('_', ' ')} • ${item.guidance}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }

    readerDoc?.let { doc ->
        AlertDialog(
            onDismissRequest = { readerDoc = null },
            title = { Text(doc.title, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${doc.category.label} • Version ${doc.version}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    if (doc.summary.isNotBlank()) {
                        Text(doc.summary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    }
                    Text(doc.bodyContent.ifBlank { "No additional document details." }, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { readerDoc = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun GroupSectionLabel(text: String) {
    Text(
        text = text.uppercase(Locale.US),
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.0.sp),
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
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
    unreadChatCount: Int,
    isOnShift: Boolean,
    stormAlertLevel: StormAlertLevel,
    onStartTraining: () -> Unit,
    onOpenShift: () -> Unit,
    onOpenChat: () -> Unit
) {
    val gradient = Brush.linearGradient(
        colors = listOf(Color(0xFF06253A), Color(0xFF0B466C), Color(0xFF0284C7))
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(gradient)
            .padding(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "FIELD TECH HUB",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.3.sp),
                        color = Color(0xFF7DD3FC),
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Welcome, ${techName.substringBefore(" ")}",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isOnShift) Color(0xFF10B981).copy(alpha = 0.28f) else Color.White.copy(alpha = 0.14f),
                        modifier = Modifier.clickable { onOpenShift() }
                    ) {
                        Text(
                            text = if (isOnShift) "ON SHIFT" else "OFF SHIFT",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = if (isOnShift) Color(0xFF6EE7B7) else Color(0xFFE0F2FE),
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (stormAlertLevel == StormAlertLevel.ALL_CLEAR) "BLUE SKY" else stormAlertLevel.badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = if (stormAlertLevel == StormAlertLevel.ALL_CLEAR) Color(0xFF6EE7B7) else Color(0xFFFDE047),
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Academy Certification Progress",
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
                HeroStatChip("Truck Check", "$truckDoneCount/$truckTotalCount", Modifier.weight(1f).clickable { onOpenShift() })
                HeroStatChip("Safety Ack", "$safetyAckCount/$totalSafetyCount", Modifier.weight(1f).clickable { onStartTraining() })
                HeroStatChip(
                    "Team Chat",
                    if (unreadChatCount > 0) "$unreadChatCount new" else "Ready",
                    Modifier.weight(1f).clickable { onOpenChat() }
                )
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
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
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
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.62f)),
        modifier = Modifier
            .widthIn(min = 152.dp, max = 355.dp)
            .heightIn(min = 102.dp)
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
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
private fun DailyChecklistsCard(
    techName: String,
    todayKey: String,
    openingCheckedIds: Set<String>,
    closingCheckedIds: Set<String>,
    onToggleOpening: (String) -> Unit,
    onToggleClosing: (String) -> Unit,
    onResetOpening: () -> Unit,
    onResetClosing: () -> Unit
) {
    var mode by rememberSaveable { mutableIntStateOf(0) } // 0=Opening, 1=Closing
    val items = if (mode == 0) TRUCK_PREFLIGHT_ITEMS else EOD_CLOSEOUT_ITEMS
    val checked = if (mode == 0) openingCheckedIds else closingCheckedIds
    val onToggle = if (mode == 0) onToggleOpening else onToggleClosing
    val onReset = if (mode == 0) onResetOpening else onResetClosing
    val pct = if (items.isEmpty()) 0 else (checked.size * 100) / items.size

    ExtrasSectionCard(
        icon = if (pct == 100) Icons.Filled.CheckCircle else Icons.Filled.LocalShipping,
        title = "Daily Truck Checklists",
        subtitle = "$techName • $todayKey • ${checked.size}/${items.size} ($pct%)",
        accent = if (pct == 100) Color(0xFF059669) else MaterialTheme.colorScheme.primary,
        tag = "tech_extras_truck_card",
        trailing = {
            TextButton(onClick = onReset, modifier = Modifier.heightIn(min = 48.dp).testTag("truck_check_reset_btn")) {
                Text("Reset")
            }
        }
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = mode == 0,
                onClick = { mode = 0 },
                label = { Text("Opening (${openingCheckedIds.size}/${TRUCK_PREFLIGHT_ITEMS.size})", fontWeight = FontWeight.Bold) }
            )
            FilterChip(
                selected = mode == 1,
                onClick = { mode = 1 },
                label = { Text("End-of-Day (${closingCheckedIds.size}/${EOD_CLOSEOUT_ITEMS.size})", fontWeight = FontWeight.Bold) }
            )
        }
        LinearProgressIndicator(
            progress = { (pct / 100f).coerceIn(0f, 1f) },
            color = if (pct == 100) Color(0xFF059669) else MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp))
        )
        items.forEach { item ->
            val isChecked = item.id in checked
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
                Checkbox(checked = isChecked, onCheckedChange = { onToggle(item.id) })
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(item.detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TroubleshootingKnowledgeBaseCard(
    onEscalateIssue: (category: String, summary: String) -> Unit
) {
    var mode by rememberSaveable { mutableIntStateOf(0) } // 0=Symptom Guides, 1=Error Codes
    var query by rememberSaveable { mutableStateOf("") }
    var brandFilter by rememberSaveable { mutableStateOf("All") }

    val filteredGuides = remember(query) {
        TrainingAcademyEngine.TROUBLESHOOTING_GUIDES.filter { g ->
            query.isBlank() || "${g.symptomTitle} ${g.equipmentCategory} ${g.diagnosticSteps.joinToString(" ")}".contains(query, true)
        }
    }
    val filteredCodes = remember(query, brandFilter) {
        TrainingAcademyEngine.EQUIPMENT_ERROR_CODES.filter { item ->
            (brandFilter == "All" || item.brand.equals(brandFilter, true)) &&
                (query.isBlank() || "${item.brand} ${item.code} ${item.equipment} ${item.meaning}".contains(query, true))
        }
    }

    ExtrasSectionCard(
        icon = Icons.Filled.Build,
        title = "Equipment Troubleshooting KB",
        subtitle = "Step-by-step field diagnostics & Pentair / Hayward / Jandy codes",
        accent = Color(0xFF4F46E5),
        tag = "equipment_error_codes_card"
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { Text("Guides (${filteredGuides.size})", fontWeight = FontWeight.Bold) })
            FilterChip(selected = mode == 1, onClick = { mode = 1 }, label = { Text("Error Codes (${filteredCodes.size})", fontWeight = FontWeight.Bold) })
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(if (mode == 0) "Search pump prime, heater, salt cell, algae..." else "Search HLS, AFS, LO, IF, NO FLOW, 170...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (mode == 0) {
            filteredGuides.forEach { g ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${g.symptomTitle} • ${g.equipmentCategory}", fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.bodySmall)
                        g.diagnosticSteps.take(3).forEachIndexed { idx, s ->
                            Text("${idx + 1}. $s", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (g.fieldFixes.isNotEmpty()) {
                            Text("Quick Fix: ${g.fieldFixes.first()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = { onEscalateIssue("Equipment Fault", "${g.equipmentCategory}: ${g.symptomTitle}") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Escalate to Work Order →", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("All", "Pentair", "Hayward", "Jandy").forEach { b ->
                    FilterChip(selected = brandFilter == b, onClick = { brandFilter = b }, label = { Text(b, fontSize = 11.sp, fontWeight = FontWeight.Bold) })
                }
            }
            filteredCodes.forEach { ref ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("${ref.brand} • ${ref.code} — ${ref.equipment}", fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.bodySmall)
                        Text(ref.meaning, style = MaterialTheme.typography.labelSmall, color = Color(0xFFD97706), fontWeight = FontWeight.SemiBold)
                        Text("Fix: ${ref.quickFix}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(
                            onClick = { onEscalateIssue("Equipment Fault", "${ref.brand} ${ref.code} (${ref.equipment}): ${ref.meaning}") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Report This Fault →", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SafetyAndSdsLibraryCard(
    techDocs: List<DigitalDocumentRecord>,
    safetyAckCount: Int,
    onOpenDoc: (DigitalDocumentRecord) -> Unit,
    onOpenSafetyAck: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var categoryFilter by rememberSaveable { mutableStateOf("ALL") }
    val filtered = remember(techDocs, query, categoryFilter) {
        techDocs.filter { doc ->
            val catOk = when (categoryFilter) {
                "SDS" -> doc.category == DigitalDocumentCategory.SAFETY_DATA_SHEET
                "EMP" -> doc.category == DigitalDocumentCategory.EMPLOYEE_DOCUMENT
                else -> true
            }
            catOk && (query.isBlank() || "${doc.title} ${doc.summary} ${doc.bodyContent}".contains(query, true))
        }
    }

    ExtrasSectionCard(
        icon = Icons.Filled.Description,
        title = "Safety Procedures & SDS Library",
        subtitle = "$safetyAckCount/${TrainingAcademyEngine.CHEMICAL_SAFETY_PROCEDURES.size} procedures acknowledged • ${techDocs.size} sheets",
        accent = Color(0xFFDC2626),
        trailing = {
            OutlinedButton(onClick = onOpenSafetyAck, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Sign Off", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFFDC2626).copy(alpha = 0.10f),
            border = BorderStroke(1.dp, Color(0xFFDC2626).copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Emergency: Call 911 for chlorine/acid gas exposure • Poison Control: 1-800-222-1222 • Never mix muriatic acid and chlorine.",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFB91C1C),
                modifier = Modifier.padding(10.dp)
            )
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search SDS sheets or handbooks...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("ALL" to "All (${techDocs.size})", "SDS" to "SDS Sheets", "EMP" to "Handbooks").forEach { (k, label) ->
                FilterChip(selected = categoryFilter == k, onClick = { categoryFilter = k }, label = { Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) })
            }
        }
        if (filtered.isEmpty()) {
            Text("No matching Safety Data Sheets or reference documents.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            filtered.forEach { doc ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable { onOpenDoc(doc) }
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
                            tint = if (doc.category == DigitalDocumentCategory.SAFETY_DATA_SHEET) Color(0xFFDC2626) else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(doc.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            Text("${doc.category.label} • v${doc.version}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("View", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
