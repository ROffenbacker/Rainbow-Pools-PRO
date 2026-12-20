package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.data.model.CompanyChemicalParameters
import com.example.data.model.Customer
import com.example.data.model.ServiceReport
import com.example.data.model.WorkOrder
import com.example.ui.MainViewModel
import com.example.ui.NavigationDestination
import com.example.ui.components.AssignedRepairsQuickBanner
import com.example.ui.components.ChemistryHistoryChartCard
import com.example.ui.components.ElevateDataProvenance
import com.example.ui.components.ElevateProvenanceBadge
import com.example.ui.components.InteractiveDosageSlider
import com.example.ui.components.InteractiveSpectrumSlider
import com.example.ui.components.RepairServiceReportDialog
import com.example.ui.components.elevateTweenSpec
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalReducedMotion
import com.example.util.ChemLevelStatus
import com.example.util.ChemicalCalculator
import com.example.util.ChemicalDosagePlan
import com.example.util.ReportShareHelper
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.log10
import kotlin.math.roundToInt

/**
 * Calculates the Langelier Saturation Index (LSI) at typical 82 F Florida pool water temperature
 * with CYA-corrected carbonate alkalinity.
 * Ideal range: -0.30 to +0.30.
 */
private fun calculatePoolLsi(
    ph: Double,
    alkalinity: Int,
    calciumHardness: Int,
    cyanuricAcid: Int
): Double {
    val carbonateAlk = (alkalinity - (cyanuricAcid / 3.0)).coerceAtLeast(10.0)
    val tf = 0.65 // ~82 F
    val cf = log10(calciumHardness.coerceAtLeast(25).toDouble()) - 0.40
    val af = log10(carbonateAlk)
    val tdsFactor = 12.14
    return ((ph + tf + cf + af - tdsFactor) * 100.0).roundToInt() / 100.0
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServiceReportScreen(
    viewModel: MainViewModel,
    hasAdminAccess: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val customer by viewModel.activeReportCustomer.collectAsState()
    val allCustomers by viewModel.visibleCustomers.collectAsState()
    val allReports by viewModel.visibleReports.collectAsState()
    val allWaterReadings by viewModel.allWaterReadings.collectAsState()
    val dosagePlan by viewModel.currentDosagePlan.collectAsState()

    val fc by viewModel.freeChlorine.collectAsState()
    val ph by viewModel.phLevel.collectAsState()
    val alk by viewModel.alkalinity.collectAsState()
    val calciumHardness by viewModel.calciumHardness.collectAsState()
    val cyanuricAcid by viewModel.cyanuricAcid.collectAsState()
    val salt by viewModel.saltPpm.collectAsState()
    val clarity by viewModel.waterClarity.collectAsState()
    val filterPsi by viewModel.filterPsi.collectAsState()
    val flowRateGpm by viewModel.flowRateGpm.collectAsState()
    val activeBodyOfWaterId by viewModel.activeBodyOfWaterId.collectAsState()
    val allBodiesOfWater by viewModel.allBodiesOfWater.collectAsState()
    val filterBackwash by viewModel.filterBackwashed.collectAsState()

    val liquidChlorine by viewModel.liquidChlorineOz.collectAsState()
    val muriaticAcid by viewModel.muriaticAcidOz.collectAsState()
    val tabs by viewModel.trichlorTabs.collectAsState()
    val shock by viewModel.shockLbs.collectAsState()
    val bicarb by viewModel.bakingSodaLbs.collectAsState()
    val saltLbs by viewModel.saltLbs.collectAsState()
    val companyParams by viewModel.companyParameters.collectAsState()
    val emailConfig by viewModel.emailConfig.collectAsState()
    val isSendingEmail by viewModel.isSendingEmail.collectAsState()
    val isSavingReport by viewModel.isSavingServiceReport.collectAsState()
    val syncInfo by viewModel.syncInfo.collectAsState()
    val currentTech by viewModel.currentTechnician.collectAsState()
    val visibleWorkOrders by viewModel.visibleWorkOrders.collectAsState()
    val draftSavedAtMillis by viewModel.activeDraftSavedAtMillis.collectAsState()
    val draftRestored by viewModel.activeDraftRestored.collectAsState()

    var showUnitSettingsDialog by remember { mutableStateOf(false) }
    var showPreviewDialog by remember { mutableStateOf(false) }
    var showAddBodyDialog by remember { mutableStateOf(false) }
    var pendingEmailFallbackReport by remember { mutableStateOf<ServiceReport?>(null) }
    var activeRepairForReport by remember { mutableStateOf<WorkOrder?>(null) }

    val skimmers by viewModel.skimmersChecked.collectAsState()
    val pumpBasket by viewModel.pumpBasketChecked.collectAsState()
    val surfaceSkimmed by viewModel.surfaceSkimmed.collectAsState()
    val wallsBrushed by viewModel.wallsBrushed.collectAsState()
    val vacuumChecked by viewModel.vacuumChecked.collectAsState()
    val equipmentInspected by viewModel.equipmentInspected.collectAsState()
    val gateLocked by viewModel.gateLocked.collectAsState()
    val currentPhotoUri by viewModel.servicePhotoUri.collectAsState()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val internalUri = ReportShareHelper.copyUriToInternalStorage(context, uri)
                viewModel.setServicePhotoUri(internalUri.toString())
            } catch (e: Exception) {
                viewModel.setServicePhotoUri(uri.toString())
            }
        }
    }

    val takePhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            try {
                val internalUri = ReportShareHelper.saveBitmapToInternalStorage(context, bitmap)
                viewModel.setServicePhotoUri(internalUri.toString())
            } catch (_: Exception) {
            }
        }
    }

    activeRepairForReport?.let { wo ->
        RepairServiceReportDialog(
            workOrder = wo,
            defaultTechName = currentTech.name,
            onDismiss = { activeRepairForReport = null },
            onSaveDraft = { report ->
                viewModel.saveRepairServiceReport(wo.id, report, markComplete = false) {
                    activeRepairForReport = null
                }
            },
            onCompleteRepair = { report ->
                viewModel.saveRepairServiceReport(wo.id, report, markComplete = true) {
                    activeRepairForReport = null
                }
            },
            onEmailRepairReport = { updatedWo ->
                viewModel.emailRepairServiceReport(
                    context = context,
                    workOrder = updatedWo,
                    onNeedsCredentials = {
                        Toast.makeText(
                            context,
                            "Configure SMTP sender credentials in Settings to send emails directly.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                )
            }
        )
    }

    val scopedCustomer = customer?.takeIf { c ->
        hasAdminAccess || allCustomers.any { it.id == c.id }
    }

    if (scopedCustomer == null) {
        NoPoolSelectedHub(
            allCustomers = allCustomers,
            visibleWorkOrders = visibleWorkOrders,
            onSelectCustomer = { chosen ->
                viewModel.startServiceForCustomer(chosen)
            },
            onOpenRepairReport = { wo ->
                activeRepairForReport = wo
            },
            modifier = modifier
        )
        return
    }

    val currentCustomer = scopedCustomer
    val isSaltwater = currentCustomer.poolType.contains("Salt", ignoreCase = true)

    val checklistItems = listOf(
        skimmers,
        pumpBasket,
        surfaceSkimmed,
        wallsBrushed,
        vacuumChecked,
        equipmentInspected,
        filterBackwash,
        gateLocked
    )
    val completedCount = checklistItems.count { it }
    val progressFraction = completedCount.toFloat() / checklistItems.size.toFloat()

    val lsiValue = remember(ph, alk, calciumHardness, cyanuricAcid) {
        calculatePoolLsi(ph, alk, calciumHardness, cyanuricAcid)
    }

    val dosedChemCount = remember(liquidChlorine, muriaticAcid, tabs, shock, bicarb, saltLbs) {
        listOf(
            liquidChlorine > 0.0,
            muriaticAcid > 0.0,
            tabs > 0,
            shock > 0.0,
            bicarb > 0.0,
            saltLbs > 0.0
        ).count { it }
    }

    val customerOpenRepairs = remember(visibleWorkOrders, currentCustomer.id) {
        visibleWorkOrders.filter {
            val st = it.status.trim().uppercase()
            it.customerId == currentCustomer.id &&
                st != "COMPLETED" && st != "BILLED" && st != "ARCHIVED" && st != "CANCELLED"
        }
    }
    val customerBodies = remember(allBodiesOfWater, currentCustomer.id) {
        allBodiesOfWater.filter { it.customerId == currentCustomer.id }
    }
    val isCommercialProperty = remember(currentCustomer.propertyType, customerBodies.size) {
        currentCustomer.propertyType.equals("COMMERCIAL", ignoreCase = true) || customerBodies.isNotEmpty()
    }
    val selectedBody = remember(customerBodies, activeBodyOfWaterId) {
        customerBodies.firstOrNull { it.id == activeBodyOfWaterId } ?: customerBodies.firstOrNull()
    }
    val customerReports = remember(allReports, currentCustomer.id) {
        allReports.filter { it.customerId == currentCustomer.id }
    }
    var showFlagIssueDialog by remember { mutableStateOf(false) }
    val lastVisitSnapshot = remember(currentCustomer, allReports) {
        com.example.util.FieldTechWorkflowHelper.buildLastVisitSnapshot(
            customer = currentCustomer,
            allReports = allReports
        )
    }

    if (showFlagIssueDialog) {
        com.example.ui.components.FlagEquipmentIssueDialog(
            customer = currentCustomer,
            onDismiss = { showFlagIssueDialog = false },
            onSubmitIssue = { category, priority, notes, photoUri ->
                viewModel.flagFieldEquipmentIssue(
                    customer = currentCustomer,
                    category = category,
                    priority = priority,
                    notes = notes,
                    photoUri = photoUri
                ) { success ->
                    if (success) {
                        showFlagIssueDialog = false
                    }
                }
            }
        )
    }

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val hasOfflineBanner = !syncInfo.isOnline || syncInfo.pendingCount > 0
    val hasOpenRepairs = customerOpenRepairs.isNotEmpty()
    val commercialItemsCount = if (isCommercialProperty) 3 else 0
    val baseBeforeChemIdx = 3 +
        (if (hasOfflineBanner) 1 else 0) +
        commercialItemsCount +
        (if (hasOpenRepairs) 1 else 0)
    val chemSectionIdx = baseBeforeChemIdx
    val dosingSectionIdx = baseBeforeChemIdx + 1
    val checklistSectionIdx = baseBeforeChemIdx + 2
    val photoSectionIdx = baseBeforeChemIdx + 3
    val notesSectionIdx = baseBeforeChemIdx + 4
    val historySectionIdx = baseBeforeChemIdx + 5
    val finishSectionIdx = baseBeforeChemIdx + 7

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. EXECUTIVE COMMAND CENTER HERO + SESSION TELEMETRY STRIP + OFFLINE DRAFT TELEMETRY
            item(key = "service_hero") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ServiceCommandCenterHero(
                        customer = currentCustomer,
                        isBalanced = dosagePlan.isWaterBalanced,
                        lsiValue = lsiValue,
                        dosedCount = dosedChemCount,
                        completedTasks = completedCount,
                        totalTasks = checklistItems.size,
                        hasPhoto = !currentPhotoUri.isNullOrBlank(),
                        onNavigateClick = {
                            com.example.util.IntentSafety.safeOpenMapsQuery(context, currentCustomer.address)
                        }
                    )
                    if (draftSavedAtMillis > 0L) {
                        OfflineDraftTelemetryBanner(
                            savedAtMillis = draftSavedAtMillis,
                            wasRestored = draftRestored,
                            onDiscardDraft = { viewModel.discardActiveServiceDraft() }
                        )
                    }
                }
            }

            // 1-nav. WORKFLOW QUICK-JUMP STEP RAIL (1-tap jump across report steps)
            item(key = "service_workflow_step_rail") {
                ServiceWorkflowStepStrip(
                    isBalanced = dosagePlan.isWaterBalanced,
                    dosedCount = dosedChemCount,
                    completedTasks = completedCount,
                    totalTasks = checklistItems.size,
                    hasPhoto = !currentPhotoUri.isNullOrBlank(),
                    onJumpToWater = { coroutineScope.launch { listState.animateScrollToItem(chemSectionIdx) } },
                    onJumpToDosing = { coroutineScope.launch { listState.animateScrollToItem(dosingSectionIdx) } },
                    onJumpToChecklist = { coroutineScope.launch { listState.animateScrollToItem(checklistSectionIdx) } },
                    onJumpToPhotoNotes = { coroutineScope.launch { listState.animateScrollToItem(photoSectionIdx) } },
                    onJumpToTrend = { coroutineScope.launch { listState.animateScrollToItem(historySectionIdx) } },
                    onJumpToFinish = { coroutineScope.launch { listState.animateScrollToItem(finishSectionIdx) } }
                )
            }

            // 1a. OFFLINE / QUEUED SYNC STATUS BANNER (reassures tech that report, readings & photos save locally)
            if (hasOfflineBanner) {
                item(key = "service_report_offline_banner") {
                    com.example.ui.components.OfflineSyncBanner(
                        syncInfo = syncInfo,
                        onSyncNow = { viewModel.syncCloudNow() }
                    )
                }
            }

            // 1a-snapshot. LAST VISIT SNAPSHOT + ONE-TAP FLAG EQUIPMENT ISSUE
            item(key = "last_visit_snapshot_strip") {
                com.example.ui.components.LastVisitSnapshotCard(
                    customer = currentCustomer,
                    snapshot = lastVisitSnapshot,
                    onFlagIssueClick = { showFlagIssueDialog = true }
                )
            }

            // 1a-commercial. COMMERCIAL MULTI-BODY SWITCHER, FLOW GPM / FILTER PSI TELEMETRY & DAILY COMPLIANCE LOG
            if (isCommercialProperty) {
                item(key = "commercial_body_switcher") {
                    com.example.ui.components.CommercialBodySwitcherStrip(
                        customer = currentCustomer,
                        bodiesOfWater = customerBodies,
                        selectedBodyId = selectedBody?.id.orEmpty(),
                        onSelectBody = { body -> viewModel.selectBodyOfWater(body) },
                        onAddBodyClick = if (hasAdminAccess) {
                            { showAddBodyDialog = true }
                        } else null
                    )
                }
                item(key = "commercial_telemetry_compliance") {
                    com.example.ui.components.CommercialTelemetryComplianceCard(
                        selectedBody = selectedBody,
                        flowRateGpm = flowRateGpm,
                        filterPressurePsi = filterPsi,
                        onFlowRateChange = { viewModel.flowRateGpm.value = it },
                        onFilterPsiChange = { viewModel.filterPsi.value = it }
                    )
                }
                item(key = "commercial_daily_compliance_log") {
                    com.example.ui.components.DailyComplianceLogCard(
                        reports = customerReports,
                        bodiesOfWater = customerBodies,
                        selectedBodyId = selectedBody?.id.orEmpty()
                    )
                }
            }

            // 1b. SEPARATE ASSIGNED REPAIR / WORK ORDER SERVICE REPORTS FOR THIS ACCOUNT
            if (hasOpenRepairs) {
                item(key = "open_repairs_banner") {
                    AssignedRepairsQuickBanner(
                        workOrders = customerOpenRepairs,
                        onOpenRepairReport = { wo -> activeRepairForReport = wo },
                        onQuickStartWorkOrder = { wo ->
                            viewModel.startAssignedWorkOrder(wo)
                        }
                    )
                }
            }

            // 2. DIGITAL PHOTOMETER LAB: WATER CHEMISTRY + SPECTRUM GAUGES + SECONDARY TESTS
            item(key = "water_chemistry_lab") {
                ChemistryLabCard(
                    fc = fc,
                    ph = ph,
                    alk = alk,
                    calciumHardness = calciumHardness,
                    cyanuricAcid = cyanuricAcid,
                    salt = salt,
                    lsiValue = lsiValue,
                    isSaltwater = isSaltwater,
                    companyParams = companyParams,
                    onFcChange = { viewModel.freeChlorine.value = it },
                    onPhChange = { viewModel.phLevel.value = it },
                    onAlkChange = { viewModel.alkalinity.value = it },
                    onCalciumChange = { viewModel.calciumHardness.value = it },
                    onCyaChange = { viewModel.cyanuricAcid.value = it },
                    onSaltChange = { viewModel.saltPpm.value = it }
                )
            }

            // 3. INTERACTIVE CHEMICAL DOSING STATION
            item {
                ChemicalDosingStation(
                    companyParams = companyParams,
                    liquidChlorine = liquidChlorine,
                    muriaticAcid = muriaticAcid,
                    tabs = tabs,
                    shock = shock,
                    bicarb = bicarb,
                    saltLbs = saltLbs,
                    isSaltwater = isSaltwater,
                    poolGallons = currentCustomer.poolGallons,
                    dosagePlan = dosagePlan,
                    showUnitSettingsButton = hasAdminAccess,
                    onOpenUnitSettings = { showUnitSettingsDialog = true },
                    onIncrementChlorine = { viewModel.incrementLiquidChlorine() },
                    onDecrementChlorine = { viewModel.decrementLiquidChlorine() },
                    onQuickAddChlorine = { ozToAdd -> viewModel.liquidChlorineOz.value += ozToAdd },
                    onSetChlorine = { viewModel.liquidChlorineOz.value = it },
                    onClearChlorine = { viewModel.liquidChlorineOz.value = 0.0 },
                    onIncrementAcid = { viewModel.incrementMuriaticAcid() },
                    onDecrementAcid = { viewModel.decrementMuriaticAcid() },
                    onQuickAddAcid = { ozToAdd -> viewModel.muriaticAcidOz.value += ozToAdd },
                    onSetAcid = { viewModel.muriaticAcidOz.value = it },
                    onClearAcid = { viewModel.muriaticAcidOz.value = 0.0 },
                    onIncrementTabs = { viewModel.incrementTrichlorTabs() },
                    onDecrementTabs = { viewModel.decrementTrichlorTabs() },
                    onQuickAddTabs = { count -> viewModel.trichlorTabs.value += count },
                    onSetTabs = { viewModel.trichlorTabs.value = it },
                    onClearTabs = { viewModel.trichlorTabs.value = 0 },
                    onIncrementShock = { viewModel.incrementShock() },
                    onDecrementShock = { viewModel.decrementShock() },
                    onQuickAddShock = { lbs -> viewModel.shockLbs.value += lbs },
                    onSetShock = { viewModel.shockLbs.value = it },
                    onClearShock = { viewModel.shockLbs.value = 0.0 },
                    onIncrementBicarb = { viewModel.incrementBakingSoda() },
                    onDecrementBicarb = { viewModel.decrementBakingSoda() },
                    onQuickAddBicarb = { lbs -> viewModel.bakingSodaLbs.value += lbs },
                    onSetBicarb = { viewModel.bakingSodaLbs.value = it },
                    onClearBicarb = { viewModel.bakingSodaLbs.value = 0.0 },
                    onIncrementSalt = { viewModel.incrementSalt() },
                    onDecrementSalt = { viewModel.decrementSalt() },
                    onQuickAddSalt = { lbs -> viewModel.saltLbs.value += lbs },
                    onSetSalt = { viewModel.saltLbs.value = it },
                    onClearSalt = { viewModel.saltLbs.value = 0.0 },
                    onClearAllDoses = {
                        viewModel.liquidChlorineOz.value = 0.0
                        viewModel.muriaticAcidOz.value = 0.0
                        viewModel.trichlorTabs.value = 0
                        viewModel.shockLbs.value = 0.0
                        viewModel.bakingSodaLbs.value = 0.0
                        viewModel.saltLbs.value = 0.0
                    },
                    onApplySuggestedDoses = {
                        if (dosagePlan.recommendedChlorineOz > 0.0) {
                            viewModel.liquidChlorineOz.value = dosagePlan.recommendedChlorineOz
                        }
                        if (dosagePlan.recommendedAcidOz > 0.0) {
                            viewModel.muriaticAcidOz.value = dosagePlan.recommendedAcidOz
                        }
                        if (dosagePlan.recommendedBicarbLbs > 0.0) {
                            viewModel.bakingSodaLbs.value = dosagePlan.recommendedBicarbLbs
                        }
                        if (isSaltwater && dosagePlan.recommendedSaltLbs > 0.0) {
                            viewModel.saltLbs.value = dosagePlan.recommendedSaltLbs
                        }
                    }
                )
            }

            // 5. ROUTE SERVICE CHECKLIST
            item {
                RouteServiceChecklistCard(
                    completedCount = completedCount,
                    totalCount = checklistItems.size,
                    progressFraction = progressFraction,
                    skimmers = skimmers,
                    pumpBasket = pumpBasket,
                    surfaceSkimmed = surfaceSkimmed,
                    wallsBrushed = wallsBrushed,
                    vacuumChecked = vacuumChecked,
                    equipmentInspected = equipmentInspected,
                    filterBackwash = filterBackwash,
                    gateLocked = gateLocked,
                    onToggleAll = { shouldCheckAll ->
                        viewModel.skimmersChecked.value = shouldCheckAll
                        viewModel.pumpBasketChecked.value = shouldCheckAll
                        viewModel.surfaceSkimmed.value = shouldCheckAll
                        viewModel.wallsBrushed.value = shouldCheckAll
                        viewModel.vacuumChecked.value = shouldCheckAll
                        viewModel.equipmentInspected.value = shouldCheckAll
                        viewModel.filterBackwashed.value = shouldCheckAll
                        viewModel.gateLocked.value = shouldCheckAll
                    },
                    onSkimmersChange = { viewModel.skimmersChecked.value = it },
                    onPumpBasketChange = { viewModel.pumpBasketChecked.value = it },
                    onSurfaceSkimmedChange = { viewModel.surfaceSkimmed.value = it },
                    onWallsBrushedChange = { viewModel.wallsBrushed.value = it },
                    onVacuumCheckedChange = { viewModel.vacuumChecked.value = it },
                    onEquipmentInspectedChange = { viewModel.equipmentInspected.value = it },
                    onFilterBackwashChange = { viewModel.filterBackwashed.value = it },
                    onGateLockedChange = { viewModel.gateLocked.value = it }
                )
            }

            // 6. PHOTO PROOF STUDIO
            item {
                PhotoProofStudioCard(
                    photoUri = currentPhotoUri,
                    customerName = currentCustomer.name,
                    onTakePhoto = { takePhotoLauncher.launch(null) },
                    onChooseGallery = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onRemovePhoto = { viewModel.setServicePhotoUri(null) }
                )
            }

            // 7. TECHNICIAN NOTES & GEMINI DRAFTER (isolated state scope to prevent full-screen recomposition while typing)
            item(key = "tech_notes_card") {
                TechNotesStudioCard(
                    customer = currentCustomer,
                    viewModel = viewModel
                )
            }

            // 7a. PAST 4 WEEKS CHEMICAL READINGS TREND (accessible anytime without blocking initial water testing)
            item(key = "chemistry_history_chart") {
                ChemistryHistoryChartCard(
                    customerId = currentCustomer.id,
                    customerName = currentCustomer.name,
                    serviceReports = allReports,
                    waterReadings = allWaterReadings,
                    companyParams = companyParams,
                    onOpenWaterLab = { viewModel.openWaterChemistryForCustomer(currentCustomer) }
                )
            }

            // 7b. PREDICTIVE SERVICE DURATION & VISIT TIME LOGGER
            item(key = "visit_duration_learning_card") {
                val visitDurationMins by viewModel.serviceDurationMinutes.collectAsState()
                val visitStartMillis by viewModel.activeServiceVisitStartMillis.collectAsState()
                val allTechs by viewModel.allTechnicians.collectAsState()
                val durationPrediction = remember(currentCustomer, allReports, allTechs) {
                    com.example.util.RouteOptimizer.predictStopServiceDuration(
                        customer = currentCustomer,
                        historicalReports = allReports,
                        allTechnicians = allTechs
                    )
                }
                ElevatedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("visit_duration_learning_card"),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Service Visit Duration & Historical Learning",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "Standard: ${durationPrediction.standardEstimateMinutes} min (${durationPrediction.poolTierLabel}) • Learned: ${durationPrediction.learnedEstimateMinutes} min",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "$visitDurationMins min",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                        .testTag("visit_duration_minutes_badge")
                                )
                            }
                        }

                        if (durationPrediction.factorBreakdownLabel.isNotBlank()) {
                            Text(
                                text = "Learning factors: ${durationPrediction.factorBreakdownLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.serviceDurationMinutes.value =
                                        (visitDurationMins - 5).coerceAtLeast(com.example.util.RouteOptimizer.MIN_VALID_SERVICE_MINUTES)
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(38.dp)
                                    .testTag("visit_duration_minus_5_btn")
                            ) {
                                Text("-5m", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            listOf(18, 25, 35, 45, 60).forEach { preset ->
                                val isSelected = visitDurationMins == preset
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { viewModel.serviceDurationMinutes.value = preset },
                                    label = {
                                        Text("${preset}m", fontSize = 11.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                                    },
                                    modifier = Modifier.testTag("visit_duration_chip_$preset")
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel.serviceDurationMinutes.value =
                                        (visitDurationMins + 5).coerceAtMost(com.example.util.RouteOptimizer.MAX_VALID_SERVICE_MINUTES)
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(38.dp)
                                    .testTag("visit_duration_plus_5_btn")
                            ) {
                                Text("+5m", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }

                        if (visitStartMillis > 0L) {
                            TextButton(
                                onClick = {
                                    val elapsedMins = ((System.currentTimeMillis() - visitStartMillis) / 60_000L).toInt()
                                        .coerceIn(
                                            com.example.util.RouteOptimizer.MIN_VALID_SERVICE_MINUTES,
                                            com.example.util.RouteOptimizer.MAX_VALID_SERVICE_MINUTES
                                        )
                                    viewModel.serviceDurationMinutes.value = elapsedMins
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("visit_duration_use_elapsed_btn")
                            ) {
                                Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Use Elapsed On-Site Timer", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // 8. PREVIEW & COMPLETE / EMAIL SERVICE REPORT
            item {
                FinishServiceCtaCard(
                    customer = currentCustomer,
                    completedTasks = completedCount,
                    totalTasks = checklistItems.size,
                    isSaving = isSavingReport,
                    onPreviewReport = { showPreviewDialog = true },
                    onSaveAndSend = {
                        viewModel.saveServiceReport { report ->
                            viewModel.markReportSent(report.id)
                            viewModel.dispatchServiceReportEmail(
                                context = context,
                                report = report,
                                customerEmail = currentCustomer.email,
                                onNeedsCredentials = {
                                    pendingEmailFallbackReport = report
                                }
                            )
                        }
                    }
                )
            }
        }

        // Sticky Thumb-Zone Action Bar for zero-friction one-handed mobile field service
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("service_thumb_zone_bar"),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
            tonalElevation = 4.dp,
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Quick Camera / Photo Proof (full 48dp accessible touch target)
                FilledTonalIconButton(
                    onClick = {
                        takePhotoLauncher.launch(null)
                    },
                    modifier = Modifier.testTag("thumb_zone_camera_btn")
                ) {
                    Icon(
                        imageVector = if (currentPhotoUri.isNullOrBlank()) Icons.Default.CameraAlt else Icons.Default.CheckCircle,
                        contentDescription = "Quick photo proof",
                        tint = if (currentPhotoUri.isNullOrBlank()) MaterialTheme.colorScheme.primary else Color(0xFF10B981),
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Quick Preview (full 48dp accessible touch target)
                FilledTonalIconButton(
                    onClick = { showPreviewDialog = true },
                    modifier = Modifier.testTag("thumb_zone_preview_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Visibility,
                        contentDescription = "Preview Report",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Primary Finish & Send Button (Fill available width)
                Button(
                    onClick = {
                        viewModel.saveServiceReport { report ->
                            viewModel.markReportSent(report.id)
                            viewModel.dispatchServiceReportEmail(
                                context = context,
                                report = report,
                                customerEmail = currentCustomer.email,
                                onNeedsCredentials = {
                                    pendingEmailFallbackReport = report
                                }
                            )
                        }
                    },
                    enabled = !isSavingReport,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .testTag("thumb_zone_finish_btn")
                ) {
                    if (isSavingReport) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Send,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isSavingReport) "Saving Report..." else "Complete & Send ($completedCount/${checklistItems.size})",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    if (hasAdminAccess && showUnitSettingsDialog) {
        ChemicalUnitSettingsDialog(
            currentParams = companyParams,
            onDismiss = { showUnitSettingsDialog = false },
            onSave = { updatedParams ->
                viewModel.updateCompanyParameters(updatedParams)
                showUnitSettingsDialog = false
            },
            onSelectPreset = { preset ->
                viewModel.setQuickUnitPreset(preset)
                showUnitSettingsDialog = false
            }
        )
    }

    if (hasAdminAccess && showAddBodyDialog) {
        com.example.ui.components.AddEditBodyOfWaterDialog(
            customerId = currentCustomer.id,
            tenantId = currentCustomer.tenantId,
            existingBody = null,
            onDismiss = { showAddBodyDialog = false },
            onSave = { newBody ->
                viewModel.saveBodyOfWater(newBody)
                viewModel.selectBodyOfWater(newBody)
                showAddBodyDialog = false
            }
        )
    }

    if (showPreviewDialog) {
        val previewNotes by viewModel.techNotes.collectAsState()
        val activeBranding by viewModel.activeBranding.collectAsState()
        val stripeCfg by viewModel.stripeConfig.collectAsState()
        val resolvedBrandPhone = activeBranding.supportPhone.ifBlank {
            stripeCfg?.companyPhone.orEmpty().ifBlank { "(813) 701-4485" }
        }
        val resolvedBrandName = activeBranding.companyName.ifBlank {
            emailConfig.senderName.ifBlank { stripeCfg?.companyName.orEmpty().ifBlank { "Rainbow Pools Unlimited LLC" } }
        }
        ServiceReportPreviewDialog(
            customer = currentCustomer,
            fc = fc,
            ph = ph,
            alk = alk,
            calciumHardness = calciumHardness,
            cyanuricAcid = cyanuricAcid,
            salt = salt,
            lsiValue = lsiValue,
            clarity = clarity,
            filterPsi = filterPsi,
            flowRateGpm = flowRateGpm,
            bodyOfWaterId = selectedBody?.id.orEmpty(),
            bodyOfWaterName = selectedBody?.name.orEmpty(),
            liquidChlorineOz = liquidChlorine,
            muriaticAcidOz = muriaticAcid,
            tabs = tabs,
            shockLbs = shock,
            bicarbLbs = bicarb,
            saltLbs = saltLbs,
            completedTasks = completedCount,
            totalTasks = checklistItems.size,
            gateLocked = gateLocked,
            hasPhoto = !currentPhotoUri.isNullOrBlank(),
            photoUri = currentPhotoUri.orEmpty(),
            notes = previewNotes,
            companyParams = companyParams,
            senderEmail = activeBranding.supportEmail.ifBlank { emailConfig.senderEmail },
            senderName = resolvedBrandName,
            companyPhone = resolvedBrandPhone,
            branding = activeBranding,
            technicianName = currentTech.name,
            directEmailReady = emailConfig.isConfiguredForDirectSend,
            isSendingEmail = isSendingEmail || isSavingReport,
            onDismiss = { showPreviewDialog = false },
            onSendNow = {
                showPreviewDialog = false
                viewModel.saveServiceReport { report ->
                    viewModel.markReportSent(report.id)
                    viewModel.dispatchServiceReportEmail(
                        context = context,
                        report = report,
                        customerEmail = currentCustomer.email,
                        onNeedsCredentials = {
                            pendingEmailFallbackReport = report
                        }
                    )
                }
            }
        )
    }

    pendingEmailFallbackReport?.let { fallbackReport ->
        DirectEmailSetupPromptDialog(
            senderEmail = emailConfig.senderEmail,
            hasAdminAccess = hasAdminAccess,
            onDismiss = { pendingEmailFallbackReport = null },
            onOpenSettings = {
                pendingEmailFallbackReport = null
                viewModel.navigateTo(NavigationDestination.SETTINGS)
            },
            onUseShareChooser = {
                pendingEmailFallbackReport = null
                ReportShareHelper.shareReport(
                    context = context,
                    report = fallbackReport,
                    companyName = emailConfig.senderName,
                    customerEmail = currentCustomer.email,
                    parameters = companyParams,
                    senderEmail = emailConfig.senderEmail
                )
            }
        )
    }
}

// -------------------------------------------------------------
// COMPOSABLES: SUB-SECTIONS
// -------------------------------------------------------------

@Composable
fun ServiceWorkflowStepStrip(
    isBalanced: Boolean,
    dosedCount: Int,
    completedTasks: Int,
    totalTasks: Int,
    hasPhoto: Boolean,
    onJumpToWater: () -> Unit,
    onJumpToDosing: () -> Unit,
    onJumpToChecklist: () -> Unit,
    onJumpToPhotoNotes: () -> Unit,
    onJumpToTrend: () -> Unit,
    onJumpToFinish: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val haptic = LocalHapticFeedback.current
    val checklistComplete = completedTasks >= totalTasks && totalTasks > 0

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("service_workflow_step_strip")
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                WorkflowJumpChip(
                    stepNum = "1",
                    label = "Water Lab",
                    done = isBalanced,
                    isDark = isDark,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onJumpToWater()
                    }
                )
            }
            item {
                WorkflowJumpChip(
                    stepNum = "2",
                    label = if (dosedCount > 0) "Dose ($dosedCount)" else "Dosing",
                    done = dosedCount > 0,
                    isDark = isDark,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onJumpToDosing()
                    }
                )
            }
            item {
                WorkflowJumpChip(
                    stepNum = "3",
                    label = "Tasks $completedTasks/$totalTasks",
                    done = checklistComplete,
                    isDark = isDark,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onJumpToChecklist()
                    }
                )
            }
            item {
                WorkflowJumpChip(
                    stepNum = "4",
                    label = if (hasPhoto) "Photo ✓" else "Photo & Notes",
                    done = hasPhoto,
                    isDark = isDark,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onJumpToPhotoNotes()
                    }
                )
            }
            item {
                WorkflowJumpChip(
                    stepNum = "5",
                    label = "4-Wk Trend",
                    done = false,
                    isDark = isDark,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onJumpToTrend()
                    }
                )
            }
            item {
                WorkflowJumpChip(
                    stepNum = "6",
                    label = "Send",
                    done = checklistComplete && hasPhoto,
                    isDark = isDark,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onJumpToFinish()
                    }
                )
            }
        }
    }
}

@Composable
private fun WorkflowJumpChip(
    stepNum: String,
    label: String,
    done: Boolean,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val bgColor = if (done) {
        if (isDark) Color(0xFF064E3B).copy(alpha = 0.55f) else Color(0xFFECFDF5)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    }
    val borderColor = if (done) {
        Color(0xFF10B981).copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val textColor = if (done) {
        if (isDark) Color(0xFF6EE7B7) else Color(0xFF047857)
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(34.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color.Transparent,
            border = BorderStroke(0.8.dp, borderColor)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(
                            if (done) Color(0xFF10B981) else MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        )
                ) {
                    if (done) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(11.dp)
                        )
                    } else {
                        Text(
                            text = stepNum,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    fontWeight = FontWeight.Bold,
                    color = textColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServiceCommandCenterHero(
    customer: Customer,
    isBalanced: Boolean,
    lsiValue: Double,
    dosedCount: Int,
    completedTasks: Int,
    totalTasks: Int,
    hasPhoto: Boolean,
    onNavigateClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("service_customer_header")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = com.example.ui.theme.resolveCardHeroGradientColors(
                            com.example.ui.theme.LocalAppThemeMode.current,
                            com.example.ui.theme.LocalIsDarkTheme.current
                        )
                    )
                )
                .padding(16.dp)
        ) {
            Column {
                // Top Meta Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF10B981).copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, Color(0xFF34D399))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF34D399))
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "ACTIVE FIELD VISIT",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Customer Name & Address
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF38BDF8), Color(0xFF0284C7))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Pool,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = customer.name,
                            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { onNavigateClick() }
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = Color(0xFF7DD3FC),
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = customer.address,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                color = Color(0xFFE0F2FE),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.White.copy(alpha = 0.22f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Default.Navigation, contentDescription = null, tint = Color.White, modifier = Modifier.size(10.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = "Maps",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Pool Specs FlowRow (prevents overflow with long gate codes)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White.copy(alpha = 0.16f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.WaterDrop, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "%,d gal".format(customer.poolGallons),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "${customer.poolType} • ${customer.surfaceType}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    if (customer.gateCode.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFFEF3C7)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Default.Key, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Gate: ${customer.gateCode}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF92400E),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                if (customer.petWarning.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFFFFBEB),
                        border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Icon(Icons.Default.Pets, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Pet Alert: ${customer.petWarning}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF92400E)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 4-Tile Live Session Telemetry Strip
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        HeroTelemetryCell(
                            label = "Water State",
                            value = if (isBalanced) "Balanced" else "Adjust",
                            valueColor = if (isBalanced) Color(0xFF6EE7B7) else Color(0xFFFCD34D),
                            modifier = Modifier.weight(1f)
                        )
                        HeroTelemetryCell(
                            label = "LSI Index",
                            value = String.format(Locale.US, "%+.2f", lsiValue),
                            valueColor = if (lsiValue in -0.30..0.30) Color(0xFF6EE7B7) else Color(0xFFFCD34D),
                            modifier = Modifier.weight(1f)
                        )
                        HeroTelemetryCell(
                            label = "Chemicals",
                            value = "$dosedCount dosed",
                            valueColor = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        HeroTelemetryCell(
                            label = "Checklist",
                            value = if (hasPhoto) "$completedTasks/$totalTasks +Pic" else "$completedTasks/$totalTasks",
                            valueColor = if (completedTasks == totalTasks) Color(0xFF6EE7B7) else Color.White,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroTelemetryCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = Color(0xFFBAE6FD),
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontFeatureSettings = "tnum"
            ),
            fontWeight = FontWeight.ExtraBold,
            color = valueColor,
            maxLines = 1
        )
    }
}

@Composable
fun ChemistryLabCard(
    fc: Double,
    ph: Double,
    alk: Int,
    calciumHardness: Int,
    cyanuricAcid: Int,
    salt: Int,
    lsiValue: Double,
    isSaltwater: Boolean,
    companyParams: CompanyChemicalParameters = CompanyChemicalParameters(),
    onFcChange: (Double) -> Unit,
    onPhChange: (Double) -> Unit,
    onAlkChange: (Int) -> Unit,
    onCalciumChange: (Int) -> Unit,
    onCyaChange: (Int) -> Unit,
    onSaltChange: (Int) -> Unit
) {
    var showSecondaryReadings by remember { mutableStateOf(false) }
    val isDark = LocalIsDarkTheme.current

    val lsiBalanced = lsiValue in -0.30..0.30
    val lsiLabel = when {
        lsiValue < -0.30 -> "LSI ${String.format(Locale.US, "%+.2f", lsiValue)} • Corrosive"
        lsiValue > 0.30 -> "LSI ${String.format(Locale.US, "%+.2f", lsiValue)} • Scale"
        else -> "LSI ${String.format(Locale.US, "%+.2f", lsiValue)} • Ideal"
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("water_chemistry_card")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (isDark) Color(0xFF0C4A6E) else Color(0xFFE0F2FE)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Science,
                            contentDescription = null,
                            tint = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Water Chemistry Lab",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Fast Tap & Photometer LSI Balance",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = when {
                        lsiBalanced && isDark -> Color(0xFF064E3B).copy(alpha = 0.65f)
                        lsiBalanced -> Color(0xFFECFDF5)
                        isDark -> Color(0xFF78350F).copy(alpha = 0.65f)
                        else -> Color(0xFFFEF3C7)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (lsiBalanced) Color(0xFF34D399).copy(alpha = 0.55f) else Color(0xFFFBBF24).copy(alpha = 0.55f)
                    )
                ) {
                    Text(
                        text = lsiLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.ExtraBold,
                        color = when {
                            lsiBalanced && isDark -> Color(0xFF6EE7B7)
                            lsiBalanced -> Color(0xFF059669)
                            isDark -> Color(0xFFFDE68A)
                            else -> Color(0xFFB45309)
                        },
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ElevateProvenanceBadge(
                    provenance = ElevateDataProvenance.MEASURED,
                    labelOverride = "Measured Readings",
                    modifier = Modifier.testTag("chemistry_lab_measured_badge")
                )
                ElevateProvenanceBadge(
                    provenance = ElevateDataProvenance.CALCULATED,
                    labelOverride = "Calculated LSI",
                    modifier = Modifier.testTag("chemistry_lab_lsi_calculated_badge")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 1. Free Chlorine (FC) — respects synced Company Target
            val fcTarget = companyParams.targetChlorine.coerceIn(0.5, 15.0)
            val fcIdealMin = maxOf(1.5, fcTarget - 1.0)
            val fcIdealMax = fcTarget + 1.5
            ChemistryMeterRow(
                label = "Free Chlorine (FC)",
                currentValue = fc,
                valueDisplay = "$fc ppm",
                status = ChemicalCalculator.getChlorineStatus(fc, fcTarget),
                idealText = "Company Target: ${String.format(Locale.US, "%.1f", fcTarget)} ppm (${String.format(Locale.US, "%.1f", fcIdealMin)}–${String.format(Locale.US, "%.1f", fcIdealMax)})",
                minRange = 0.0,
                maxRange = maxOf(10.0, fcIdealMax + 2.0),
                idealStart = fcIdealMin,
                idealEnd = fcIdealMax,
                quickPresets = listOf(0.0, 2.0, 3.0, 5.0, 8.0, 10.0),
                onQuickSelect = { onFcChange(it.coerceIn(0.0, 12.0)) },
                onDecrement = { onFcChange(maxOf(0.0, String.format(Locale.US, "%.1f", fc - 0.5).toDouble())) },
                onIncrement = { onFcChange(minOf(12.0, String.format(Locale.US, "%.1f", fc + 0.5).toDouble())) },
                step = 0.5,
                sliderTestTag = "chem_slider_fc"
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 7.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // 2. pH Level
            val phTarget = companyParams.targetPh.coerceIn(6.8, 8.2)
            val phIdealMin = maxOf(7.0, phTarget - 0.2)
            val phIdealMax = minOf(8.0, phTarget + 0.25)
            ChemistryMeterRow(
                label = "pH Level",
                currentValue = ph,
                valueDisplay = "$ph",
                status = ChemicalCalculator.getPhStatus(ph, phTarget),
                idealText = "Target: ${String.format(Locale.US, "%.1f", phTarget)} (${String.format(Locale.US, "%.1f", phIdealMin)}–${String.format(Locale.US, "%.1f", phIdealMax)})",
                minRange = 6.8,
                maxRange = 8.2,
                idealStart = phIdealMin,
                idealEnd = phIdealMax,
                quickPresets = listOf(7.0, 7.2, 7.4, 7.6, 7.8),
                onQuickSelect = { onPhChange(it) },
                onDecrement = { onPhChange(maxOf(6.8, String.format(Locale.US, "%.1f", ph - 0.1).toDouble())) },
                onIncrement = { onPhChange(minOf(8.4, String.format(Locale.US, "%.1f", ph + 0.1).toDouble())) },
                step = 0.1,
                sliderTestTag = "chem_slider_ph"
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 7.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // 3. Total Alkalinity (TA)
            val alkTarget = companyParams.targetAlkalinity.coerceIn(60, 160)
            val alkIdealMin = maxOf(70, alkTarget - 20)
            val alkIdealMax = alkTarget + 25
            ChemistryMeterRow(
                label = "Total Alkalinity (TA)",
                currentValue = alk.toDouble(),
                valueDisplay = "$alk ppm",
                status = ChemicalCalculator.getAlkalinityStatus(alk, alkTarget),
                idealText = "Target: $alkTarget ppm ($alkIdealMin–$alkIdealMax)",
                minRange = 40.0,
                maxRange = maxOf(160.0, alkIdealMax + 35.0),
                idealStart = alkIdealMin.toDouble(),
                idealEnd = alkIdealMax.toDouble(),
                quickPresets = listOf(60.0, 80.0, 100.0, 120.0, 140.0),
                onQuickSelect = { onAlkChange(it.toInt()) },
                onDecrement = { onAlkChange(maxOf(40, alk - 10)) },
                onIncrement = { onAlkChange(alk + 10) },
                step = 10.0,
                sliderTestTag = "chem_slider_ta"
            )

            // 4. Salt Level (Saltwater pools)
            if (isSaltwater) {
                val saltTarget = companyParams.targetSalt.coerceIn(2500, 4500)
                val saltIdealMin = maxOf(2500, saltTarget - 400)
                val saltIdealMax = saltTarget + 400
                HorizontalDivider(modifier = Modifier.padding(vertical = 7.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ChemistryMeterRow(
                    label = "Solar Pool Salt",
                    currentValue = salt.toDouble(),
                    valueDisplay = "$salt ppm",
                    status = ChemicalCalculator.getSaltStatus(salt, saltTarget),
                    idealText = "Target: $saltTarget ppm ($saltIdealMin–$saltIdealMax)",
                    minRange = 2000.0,
                    maxRange = maxOf(4000.0, saltIdealMax + 400.0),
                    idealStart = saltIdealMin.toDouble(),
                    idealEnd = saltIdealMax.toDouble(),
                    quickPresets = listOf(2500.0, 2800.0, 3100.0, 3400.0, 3700.0),
                    onQuickSelect = { onSaltChange(it.toInt()) },
                    onDecrement = { onSaltChange(maxOf(1000, salt - 100)) },
                    onIncrement = { onSaltChange(salt + 100) },
                    step = 100.0,
                    sliderTestTag = "chem_slider_salt"
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Expandable Secondary Chemistry (Calcium Hardness & CYA Stabilizer)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .clickable { showSecondaryReadings = !showSecondaryReadings }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Calcium ($calciumHardness ppm) & CYA ($cyanuricAcid ppm)",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = if (showSecondaryReadings) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (showSecondaryReadings) "Collapse" else "Expand",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = showSecondaryReadings,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    val chStatus = when {
                        calciumHardness < 200 -> ChemLevelStatus.LOW
                        calciumHardness > 400 -> ChemLevelStatus.HIGH
                        else -> ChemLevelStatus.BALANCED
                    }
                    ChemistryMeterRow(
                        label = "Calcium Hardness (CH)",
                        currentValue = calciumHardness.toDouble(),
                        valueDisplay = "$calciumHardness ppm",
                        status = chStatus,
                        idealText = "Ideal: 200 - 400 ppm",
                        minRange = 100.0,
                        maxRange = 500.0,
                        idealStart = 200.0,
                        idealEnd = 400.0,
                        quickPresets = listOf(150.0, 250.0, 300.0, 350.0, 450.0),
                        onQuickSelect = { onCalciumChange(it.toInt()) },
                        onDecrement = { onCalciumChange(maxOf(50, calciumHardness - 25)) },
                        onIncrement = { onCalciumChange(minOf(600, calciumHardness + 25)) },
                        step = 25.0,
                        sliderTestTag = "chem_slider_ch"
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 7.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    val cyaStatus = when {
                        cyanuricAcid < 30 -> ChemLevelStatus.LOW
                        cyanuricAcid > 70 -> ChemLevelStatus.HIGH
                        else -> ChemLevelStatus.BALANCED
                    }
                    ChemistryMeterRow(
                        label = "Cyanuric Acid (CYA)",
                        currentValue = cyanuricAcid.toDouble(),
                        valueDisplay = "$cyanuricAcid ppm",
                        status = cyaStatus,
                        idealText = "Ideal: 30 - 50 ppm",
                        minRange = 0.0,
                        maxRange = 100.0,
                        idealStart = 30.0,
                        idealEnd = 50.0,
                        quickPresets = listOf(20.0, 30.0, 40.0, 50.0, 70.0),
                        onQuickSelect = { onCyaChange(it.toInt()) },
                        onDecrement = { onCyaChange(maxOf(0, cyanuricAcid - 10)) },
                        onIncrement = { onCyaChange(minOf(120, cyanuricAcid + 10)) },
                        step = 10.0,
                        sliderTestTag = "chem_slider_cya"
                    )
                }
            }
        }
    }
}

@Composable
fun ChemistryMeterRow(
    label: String,
    currentValue: Double,
    valueDisplay: String,
    status: ChemLevelStatus,
    idealText: String,
    minRange: Double,
    maxRange: Double,
    idealStart: Double,
    idealEnd: Double,
    quickPresets: List<Double>,
    onQuickSelect: (Double) -> Unit,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    step: Double = 0.0,
    sliderTestTag: String? = null
) {
    val isDark = LocalIsDarkTheme.current

    val badgeBg = when (status) {
        ChemLevelStatus.BALANCED -> if (isDark) Color(0xFF064E3B).copy(alpha = 0.65f) else Color(0xFFDCFCE7)
        ChemLevelStatus.LOW -> if (isDark) Color(0xFF78350F).copy(alpha = 0.65f) else Color(0xFFFEF3C7)
        ChemLevelStatus.HIGH -> if (isDark) Color(0xFF7F1D1D).copy(alpha = 0.65f) else Color(0xFFFEE2E2)
    }
    val badgeFg = when (status) {
        ChemLevelStatus.BALANCED -> if (isDark) Color(0xFF6EE7B7) else Color(0xFF15803D)
        ChemLevelStatus.LOW -> if (isDark) Color(0xFFFDE68A) else Color(0xFFB45309)
        ChemLevelStatus.HIGH -> if (isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C)
    }

    val minCaption = if (minRange % 1.0 == 0.0) "${minRange.toInt()}" else String.format(Locale.US, "%.1f", minRange)
    val maxCaption = if (maxRange % 1.0 == 0.0) "${maxRange.toInt()}" else String.format(Locale.US, "%.1f", maxRange)

    Column(modifier = Modifier.fillMaxWidth()) {
        // Tier 1: Parameter Title, Target & Status Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = idealText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Surface(
                shape = RoundedCornerShape(6.dp),
                color = badgeBg
            ) {
                Text(
                    text = when (status) {
                        ChemLevelStatus.BALANCED -> "BALANCED"
                        ChemLevelStatus.LOW -> "LOW"
                        ChemLevelStatus.HIGH -> "HIGH"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontWeight = FontWeight.ExtraBold,
                    color = badgeFg,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Tier 2: Compact Stepper Bar with Full 48dp Accessible Touch Targets
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.42f else 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable(onClick = onDecrement)
                ) {
                    Icon(
                        Icons.Default.Remove,
                        contentDescription = "Decrease $label",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Text(
                    text = valueDisplay,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable(onClick = onIncrement)
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = "Increase $label",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        // Tier 3: Interactive Slideable Photometer Spectrum Bar with Ideal Zone & Haptic Ticks
        InteractiveSpectrumSlider(
            value = currentValue,
            minRange = minRange,
            maxRange = maxRange,
            idealStart = idealStart,
            idealEnd = idealEnd,
            step = step,
            status = status,
            onValueChange = onQuickSelect,
            minLabel = minCaption,
            maxLabel = maxCaption,
            sliderTestTag = sliderTestTag
        )

        Spacer(modifier = Modifier.height(3.dp))

        // Tier 4: Compact Quick Preset Chips (Full 48dp touch area via minimumInteractiveComponentSize)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            quickPresets.forEach { preset ->
                val isSelectedPreset = kotlin.math.abs(currentValue - preset) < 0.05
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .height(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            if (isSelectedPreset) Color(0xFF0284C7) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        )
                        .clickable { onQuickSelect(preset) }
                        .padding(horizontal = 2.dp)
                ) {
                    Text(
                        text = if (preset % 1.0 == 0.0) "${preset.toInt()}" else "$preset",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = if (isSelectedPreset) Color.White else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChemicalDosingStation(
    companyParams: CompanyChemicalParameters,
    liquidChlorine: Double,
    muriaticAcid: Double,
    tabs: Int,
    shock: Double,
    bicarb: Double,
    saltLbs: Double,
    isSaltwater: Boolean,
    poolGallons: Int = 15000,
    dosagePlan: ChemicalDosagePlan? = null,
    showUnitSettingsButton: Boolean = true,
    onOpenUnitSettings: () -> Unit,
    onIncrementChlorine: () -> Unit,
    onDecrementChlorine: () -> Unit,
    onQuickAddChlorine: (Double) -> Unit,
    onSetChlorine: (Double) -> Unit = {},
    onClearChlorine: () -> Unit,
    onIncrementAcid: () -> Unit,
    onDecrementAcid: () -> Unit,
    onQuickAddAcid: (Double) -> Unit,
    onSetAcid: (Double) -> Unit = {},
    onClearAcid: () -> Unit,
    onIncrementTabs: () -> Unit,
    onDecrementTabs: () -> Unit,
    onQuickAddTabs: (Int) -> Unit,
    onSetTabs: (Int) -> Unit = {},
    onClearTabs: () -> Unit,
    onIncrementShock: () -> Unit,
    onDecrementShock: () -> Unit,
    onQuickAddShock: (Double) -> Unit,
    onSetShock: (Double) -> Unit = {},
    onClearShock: () -> Unit,
    onIncrementBicarb: () -> Unit,
    onDecrementBicarb: () -> Unit,
    onQuickAddBicarb: (Double) -> Unit,
    onSetBicarb: (Double) -> Unit = {},
    onClearBicarb: () -> Unit,
    onIncrementSalt: () -> Unit,
    onDecrementSalt: () -> Unit,
    onQuickAddSalt: (Double) -> Unit,
    onSetSalt: (Double) -> Unit = {},
    onClearSalt: () -> Unit,
    onClearAllDoses: () -> Unit = {
        onClearChlorine()
        onClearAcid()
        onClearTabs()
        onClearShock()
        onClearBicarb()
        onClearSalt()
    },
    onApplySuggestedDoses: () -> Unit = {}
) {
    val isDark = LocalIsDarkTheme.current
    val haptic = LocalHapticFeedback.current
    var showOnlyNeededOrDosed by remember { mutableStateOf(false) }

    val activeDoses = buildList {
        if (liquidChlorine > 0.0) add("Chlorine ${companyParams.formatLiquidChlorine(liquidChlorine)}" to Color(0xFFEAB308))
        if (muriaticAcid > 0.0) add("Acid ${companyParams.formatMuriaticAcid(muriaticAcid)}" to Color(0xFFA855F7))
        if (tabs > 0) add("Tabs $tabs" to Color(0xFF06B6D4))
        if (shock > 0.0) add("Shock ${companyParams.formatShock(shock)}" to Color(0xFF10B981))
        if (bicarb > 0.0) add("Bicarb ${companyParams.formatBakingSoda(bicarb)}" to Color(0xFF64748B))
        if (isSaltwater && saltLbs > 0.0) add("Salt ${companyParams.formatSalt(saltLbs)}" to Color(0xFF38BDF8))
    }
    val dosedCount = activeDoses.size

    val recChlorineOz = dosagePlan?.recommendedChlorineOz ?: 0.0
    val recAcidOz = dosagePlan?.recommendedAcidOz ?: 0.0
    val recBicarbLbs = dosagePlan?.recommendedBicarbLbs ?: 0.0
    val recSaltLbs = dosagePlan?.recommendedSaltLbs ?: 0.0

    val showChlorineItem = !showOnlyNeededOrDosed || liquidChlorine > 0.0 || recChlorineOz > 0.0
    val showAcidItem = !showOnlyNeededOrDosed || muriaticAcid > 0.0 || recAcidOz > 0.0
    val showTabsItem = !showOnlyNeededOrDosed || tabs > 0
    val showShockItem = !showOnlyNeededOrDosed || shock > 0.0
    val showBicarbItem = !showOnlyNeededOrDosed || bicarb > 0.0 || recBicarbLbs > 0.0
    val showSaltItem = isSaltwater && (!showOnlyNeededOrDosed || saltLbs > 0.0 || recSaltLbs > 0.0)
    val neededOrActiveCount = listOf(
        liquidChlorine > 0.0 || recChlorineOz > 0.0,
        muriaticAcid > 0.0 || recAcidOz > 0.0,
        tabs > 0,
        shock > 0.0,
        bicarb > 0.0 || recBicarbLbs > 0.0,
        isSaltwater && (saltLbs > 0.0 || recSaltLbs > 0.0)
    ).count { it }
    val totalChemCount = if (isSaltwater) 6 else 5

    val recommendedChips = buildList {
        if (dosagePlan != null) {
            if (dosagePlan.recommendedChlorineOz > 0.0) {
                add("Chlorine ${companyParams.formatLiquidChlorine(dosagePlan.recommendedChlorineOz)}" to Color(0xFFEAB308))
            }
            if (dosagePlan.recommendedAcidOz > 0.0) {
                add("Acid ${companyParams.formatMuriaticAcid(dosagePlan.recommendedAcidOz)}" to Color(0xFFA855F7))
            }
            if (dosagePlan.recommendedBicarbLbs > 0.0) {
                add("Bicarb ${companyParams.formatBakingSoda(dosagePlan.recommendedBicarbLbs)}" to Color(0xFF64748B))
            }
            if (isSaltwater && dosagePlan.recommendedSaltLbs > 0.0) {
                add("Salt ${companyParams.formatSalt(dosagePlan.recommendedSaltLbs)}" to Color(0xFF38BDF8))
            }
        }
    }

    val chlorineSliderStep = remember(companyParams) {
        when {
            companyParams.liquidChlorineUnit.equals("gal", ignoreCase = true) ->
                (companyParams.chlorineStepGal * 128.0).coerceAtLeast(16.0)
            companyParams.liquidChlorineUnit.equals("qt", ignoreCase = true) -> 16.0
            else -> companyParams.chlorineStepOz.coerceAtLeast(8.0)
        }
    }
    val acidSliderStep = remember(companyParams) {
        when {
            companyParams.muriaticAcidUnit.equals("gal", ignoreCase = true) ->
                (companyParams.acidStepGal * 128.0).coerceAtLeast(16.0)
            companyParams.muriaticAcidUnit.equals("qt", ignoreCase = true) -> 16.0
            else -> companyParams.acidStepOz.coerceAtLeast(8.0)
        }
    }
    val saltSliderStep = remember(companyParams) {
        if (companyParams.saltUnit.equals("bags", ignoreCase = true)) {
            (companyParams.saltStepBags * companyParams.saltBagWeightLbs).coerceAtLeast(20.0)
        } else {
            10.0
        }
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (dosedCount > 0) {
                Color(0xFF0284C7).copy(alpha = 0.45f)
            } else {
                Color(0xFF0284C7).copy(alpha = 0.24f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dosing_station_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Pro Station Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Color(0xFF0284C7), Color(0xFF0EA5E9))
                                )
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Science,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Chemical Dosing Station",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${String.format(Locale.US, "%,d", poolGallons)} gal • ${companyParams.liquidChlorineUnit.uppercase()} / ${companyParams.muriaticAcidUnit.uppercase()}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (dosedCount > 0) {
                            if (isDark) Color(0xFF064E3B).copy(alpha = 0.72f) else Color(0xFFDCFCE7)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
                        }
                    ) {
                        Text(
                            text = if (dosedCount > 0) "$dosedCount Dosed" else "Ready",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = if (dosedCount > 0) {
                                if (isDark) Color(0xFF6EE7B7) else Color(0xFF15803D)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }

                    if (showUnitSettingsButton) {
                        OutlinedButton(
                            onClick = onOpenUnitSettings,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("tune_chemical_units_button")
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Units",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Smart Dosage Guide Banner (live-synced with Chemistry Lab readings above)
            if (recommendedChips.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isDark) Color(0xFF0C4A6E).copy(alpha = 0.34f) else Color(0xFFF0F9FF),
                    border = BorderStroke(1.dp, Color(0xFF0284C7).copy(alpha = if (isDark) 0.45f else 0.32f)),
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Smart Dosage Guide",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isDark) Color(0xFF7DD3FC) else Color(0xFF0369A1),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                ElevateProvenanceBadge(
                                    provenance = ElevateDataProvenance.CALCULATED,
                                    modifier = Modifier.testTag("dosage_guide_calculated_badge")
                                )
                            }

                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onApplySuggestedDoses()
                                },
                                shape = RoundedCornerShape(9.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF0284C7),
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("apply_suggested_dosing_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DoneAll,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "Apply All",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            recommendedChips.forEach { (chipLabel, dotColor) ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.72f else 0.95f),
                                    border = BorderStroke(1.dp, dotColor.copy(alpha = 0.45f))
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(dotColor)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = chipLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 11.sp,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            } else if (dosagePlan?.isWaterBalanced == true) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isDark) Color(0xFF064E3B).copy(alpha = 0.35f) else Color(0xFFECFDF5),
                    border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF10B981),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Water balanced — slide or tap below for maintenance doses",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isDark) Color(0xFFA7F3D0) else Color(0xFF047857)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Quick Filter Toggle: All Chemicals vs Needed / Dosed Only
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(
                            if (!showOnlyNeededOrDosed) Color(0xFF0284C7) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        )
                        .clickable { showOnlyNeededOrDosed = false }
                        .testTag("dosing_filter_all_btn")
                ) {
                    Text(
                        text = "All Chemicals ($totalChemCount)",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = if (!showOnlyNeededOrDosed) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(
                            if (showOnlyNeededOrDosed) Color(0xFF0284C7) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        )
                        .clickable { showOnlyNeededOrDosed = true }
                        .testTag("dosing_filter_needed_btn")
                ) {
                    Text(
                        text = "Needed / Dosed ($neededOrActiveCount)",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = if (showOnlyNeededOrDosed) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            // Active Dosed Summary Tray with 1-Tap Clear All
            AnimatedVisibility(
                visible = dosedCount > 0,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.38f else 0.50f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Logged This Visit",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onClearAllDoses()
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("clear_all_doses_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.RestartAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Clear All",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            activeDoses.forEach { (pillText, pillAccent) ->
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = pillAccent.copy(alpha = if (isDark) 0.22f else 0.14f),
                                    border = BorderStroke(1.dp, pillAccent.copy(alpha = 0.5f))
                                ) {
                                    Text(
                                        text = pillText,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showOnlyNeededOrDosed && neededOrActiveCount == 0) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "No chemicals needed or logged yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { showOnlyNeededOrDosed = false }) {
                            Text("Show All", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 1. Liquid Chlorine 10.5%
            if (showChlorineItem) {
                val (chlorineText, chlorineDetail) = companyParams.formatLiquidChlorineWithDetail(liquidChlorine)
                val isChlorineGallons = companyParams.liquidChlorineUnit.equals("gal", ignoreCase = true)
                DosingChemicalItem(
                    label = "Liquid Chlorine 10.5%",
                    amount = chlorineText,
                    subDetail = chlorineDetail,
                    currentValue = liquidChlorine,
                    maxSliderValue = 640.0,
                    sliderStep = chlorineSliderStep,
                    maxSliderLabel = companyParams.formatLiquidChlorine(maxOf(640.0, liquidChlorine)),
                    isDosed = liquidChlorine > 0.0,
                    accentColor = Color(0xFFEAB308),
                    icon = Icons.Default.WaterDrop,
                    suggestedValue = recChlorineOz.takeIf { it > 0.0 },
                    suggestedLabel = recChlorineOz.takeIf { it > 0.0 }?.let { companyParams.formatLiquidChlorine(it) },
                    presetValueOptions = if (isChlorineGallons) {
                        listOf(
                            128.0 to "1 gal",
                            192.0 to "1.5 gal",
                            256.0 to "2 gal",
                            320.0 to "2.5 gal",
                            448.0 to "3.5 gal",
                            640.0 to "5 gal"
                        )
                    } else {
                        emptyList()
                    },
                    quickAddOptions = if (isChlorineGallons) {
                        emptyList()
                    } else {
                        listOf(16.0 to "+16 oz", 32.0 to "+32 oz", 64.0 to "+64 oz")
                    },
                    sliderTestTag = "dose_slider_chlorine",
                    onSlideChange = onSetChlorine,
                    onQuickAdd = onQuickAddChlorine,
                    onApplySuggested = { if (recChlorineOz > 0.0) onSetChlorine(recChlorineOz) },
                    onClear = onClearChlorine,
                    onDecrement = onDecrementChlorine,
                    onIncrement = onIncrementChlorine
                )
            }

            // 2. Muriatic Acid 31.45%
            if (showAcidItem) {
                if (showChlorineItem) Spacer(modifier = Modifier.height(8.dp))
                val (acidText, acidDetail) = companyParams.formatMuriaticAcidWithDetail(muriaticAcid)
                DosingChemicalItem(
                    label = "Muriatic Acid 31.45%",
                    amount = acidText,
                    subDetail = acidDetail,
                    currentValue = muriaticAcid,
                    maxSliderValue = 128.0,
                    sliderStep = acidSliderStep,
                    maxSliderLabel = companyParams.formatMuriaticAcid(maxOf(128.0, muriaticAcid)),
                    isDosed = muriaticAcid > 0.0,
                    accentColor = Color(0xFFA855F7),
                    icon = Icons.Default.Science,
                    suggestedValue = recAcidOz.takeIf { it > 0.0 },
                    suggestedLabel = recAcidOz.takeIf { it > 0.0 }?.let { companyParams.formatMuriaticAcid(it) },
                    quickAddOptions = if (companyParams.muriaticAcidUnit.equals("gal", ignoreCase = true)) {
                        listOf(32.0 to "+¼ gal", 64.0 to "+½ gal", 128.0 to "+1 gal")
                    } else {
                        listOf(8.0 to "+8 oz", 16.0 to "+16 oz", 32.0 to "+32 oz")
                    },
                    sliderTestTag = "dose_slider_acid",
                    onSlideChange = onSetAcid,
                    onQuickAdd = onQuickAddAcid,
                    onApplySuggested = { if (recAcidOz > 0.0) onSetAcid(recAcidOz) },
                    onClear = onClearAcid,
                    onDecrement = onDecrementAcid,
                    onIncrement = onIncrementAcid
                )
            }

            // 3. 3" Trichlor Tabs
            if (showTabsItem) {
                if (showChlorineItem || showAcidItem) Spacer(modifier = Modifier.height(8.dp))
                DosingChemicalItem(
                    label = "3\" Trichlor Tabs",
                    amount = "$tabs tabs",
                    subDetail = "Slow dissolve erosion feeder",
                    currentValue = tabs.toDouble(),
                    maxSliderValue = 8.0,
                    sliderStep = 1.0,
                    maxSliderLabel = "${maxOf(8, tabs)} tabs",
                    isDosed = tabs > 0,
                    accentColor = Color(0xFF06B6D4),
                    icon = Icons.Default.BlurOn,
                    quickAddOptions = listOf(1.0 to "+1 tab", 2.0 to "+2 tabs", 3.0 to "+3 tabs"),
                    sliderTestTag = "dose_slider_tabs",
                    onSlideChange = { onSetTabs(it.roundToInt()) },
                    onQuickAdd = { onQuickAddTabs(it.toInt()) },
                    onClear = onClearTabs,
                    onDecrement = onDecrementTabs,
                    onIncrement = onIncrementTabs
                )
            }

            // 4. Cal-Hypo Shock
            if (showShockItem) {
                if (showChlorineItem || showAcidItem || showTabsItem) Spacer(modifier = Modifier.height(8.dp))
                DosingChemicalItem(
                    label = "Cal-Hypo Shock",
                    amount = companyParams.formatShock(shock),
                    subDetail = "Fast sanitizer boost",
                    currentValue = shock,
                    maxSliderValue = 6.0,
                    sliderStep = companyParams.shockStepLbs.coerceAtLeast(0.5),
                    maxSliderLabel = companyParams.formatShock(maxOf(6.0, shock)),
                    isDosed = shock > 0.0,
                    accentColor = Color(0xFF10B981),
                    icon = Icons.Default.Bolt,
                    quickAddOptions = listOf(1.0 to "+1 lb", 2.0 to "+2 lbs", 4.0 to "+4 lbs"),
                    sliderTestTag = "dose_slider_shock",
                    onSlideChange = onSetShock,
                    onQuickAdd = onQuickAddShock,
                    onClear = onClearShock,
                    onDecrement = onDecrementShock,
                    onIncrement = onIncrementShock
                )
            }

            // 5. Sodium Bicarbonate
            if (showBicarbItem) {
                if (showChlorineItem || showAcidItem || showTabsItem || showShockItem) Spacer(modifier = Modifier.height(8.dp))
                DosingChemicalItem(
                    label = "Sodium Bicarbonate",
                    amount = companyParams.formatBakingSoda(bicarb),
                    subDetail = "Alkalinity buffer",
                    currentValue = bicarb,
                    maxSliderValue = 15.0,
                    sliderStep = companyParams.bakingSodaStepLbs.coerceAtLeast(0.5),
                    maxSliderLabel = companyParams.formatBakingSoda(maxOf(15.0, bicarb)),
                    isDosed = bicarb > 0.0,
                    accentColor = Color(0xFF64748B),
                    icon = Icons.Default.Speed,
                    suggestedValue = recBicarbLbs.takeIf { it > 0.0 },
                    suggestedLabel = recBicarbLbs.takeIf { it > 0.0 }?.let { companyParams.formatBakingSoda(it) },
                    quickAddOptions = listOf(2.0 to "+2 lbs", 5.0 to "+5 lbs", 10.0 to "+10 lbs"),
                    sliderTestTag = "dose_slider_bicarb",
                    onSlideChange = onSetBicarb,
                    onQuickAdd = onQuickAddBicarb,
                    onApplySuggested = { if (recBicarbLbs > 0.0) onSetBicarb(recBicarbLbs) },
                    onClear = onClearBicarb,
                    onDecrement = onDecrementBicarb,
                    onIncrement = onIncrementBicarb
                )
            }

            // 6. Solar Pool Salt (Saltwater pools)
            if (showSaltItem) {
                if (showChlorineItem || showAcidItem || showTabsItem || showShockItem || showBicarbItem) {
                    Spacer(modifier = Modifier.height(8.dp))
                }
                DosingChemicalItem(
                    label = "Solar Pool Salt",
                    amount = companyParams.formatSalt(saltLbs),
                    subDetail = "Salt chlorinator cell",
                    currentValue = saltLbs,
                    maxSliderValue = 200.0,
                    sliderStep = saltSliderStep,
                    maxSliderLabel = companyParams.formatSalt(maxOf(200.0, saltLbs)),
                    isDosed = saltLbs > 0.0,
                    accentColor = Color(0xFF38BDF8),
                    icon = Icons.Default.Waves,
                    suggestedValue = recSaltLbs.takeIf { it > 0.0 },
                    suggestedLabel = recSaltLbs.takeIf { it > 0.0 }?.let { companyParams.formatSalt(it) },
                    quickAddOptions = listOf(40.0 to "+1 bag", 80.0 to "+2 bags", 120.0 to "+3 bags"),
                    sliderTestTag = "dose_slider_salt",
                    onSlideChange = onSetSalt,
                    onQuickAdd = onQuickAddSalt,
                    onApplySuggested = { if (recSaltLbs > 0.0) onSetSalt(recSaltLbs) },
                    onClear = onClearSalt,
                    onDecrement = onDecrementSalt,
                    onIncrement = onIncrementSalt
                )
            }
        }
    }
}

@Composable
fun DosingChemicalItem(
    label: String,
    amount: String,
    subDetail: String,
    isDosed: Boolean,
    accentColor: Color,
    quickAddOptions: List<Pair<Double, String>>,
    onQuickAdd: (Double) -> Unit,
    onClear: () -> Unit,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    currentValue: Double = 0.0,
    maxSliderValue: Double = 100.0,
    sliderStep: Double = 1.0,
    maxSliderLabel: String = "",
    icon: ImageVector = Icons.Default.Science,
    suggestedValue: Double? = null,
    suggestedLabel: String? = null,
    presetValueOptions: List<Pair<Double, String>> = emptyList(),
    sliderTestTag: String? = null,
    onSlideChange: (Double) -> Unit = {},
    onApplySuggested: () -> Unit = {}
) {
    val isDark = LocalIsDarkTheme.current
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    val containerColor by animateColorAsState(
        targetValue = if (isDosed) {
            accentColor.copy(alpha = if (isDark) 0.16f else 0.08f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.28f else 0.34f)
        },
        animationSpec = elevateTweenSpec(reducedMotion, durationMillis = 180),
        label = "dosingContainer"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isDosed) {
            accentColor.copy(alpha = 0.68f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.48f)
        },
        animationSpec = elevateTweenSpec(reducedMotion, durationMillis = 180),
        label = "dosingBorder"
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(if (isDosed) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            // Header Row: Icon Badge + Name/SubDetail + Prominent Dosage Readout Pill + Clear button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(
                                accentColor.copy(alpha = if (isDosed) 0.24f else if (isDark) 0.16f else 0.12f)
                            )
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (subDetail.isNotBlank()) {
                            Text(
                                text = subDetail,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (isDosed) {
                            accentColor.copy(alpha = if (isDark) 0.26f else 0.18f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isDosed) accentColor.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        )
                    ) {
                        Text(
                            text = amount,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFeatureSettings = "tnum",
                                fontSize = 13.sp
                            ),
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isDosed) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }

                    if (isDosed) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(30.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onClear()
                                }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Reset dosage to zero",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }

            // Optional 1-tap Recommended Target Pill for this specific chemical
            if (suggestedLabel != null) {
                Spacer(modifier = Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (isDark) Color(0xFF0C4A6E).copy(alpha = 0.45f) else Color(0xFFE0F2FE))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onApplySuggested()
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Suggested: $suggestedLabel • Tap to apply",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) Color(0xFF7DD3FC) else Color(0xFF0369A1),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Interactive Slideable Dosage Bar
            InteractiveDosageSlider(
                value = currentValue,
                maxRange = maxSliderValue,
                step = sliderStep,
                accentColor = accentColor,
                suggestedValue = suggestedValue,
                zeroLabel = "0",
                maxLabel = maxSliderLabel,
                sliderTestTag = sliderTestTag,
                onValueChange = onSlideChange
            )

            Spacer(modifier = Modifier.height(6.dp))

            if (presetValueOptions.isNotEmpty()) {
                // Balanced 3-column preset grid (e.g., 1 gal, 1.5 gal, 2 gal / 2.5 gal, 3.5 gal, 5 gal)
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    presetValueOptions.chunked(3).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            rowItems.forEach { (targetValue, buttonText) ->
                                val isSelected = kotlin.math.abs(currentValue - targetValue) < 1.0
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(
                                            if (isSelected) accentColor else MaterialTheme.colorScheme.surface
                                        )
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSlideChange(targetValue)
                                        }
                                        .padding(horizontal = 4.dp)
                                ) {
                                    Text(
                                        text = buttonText,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isSelected) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Fine-adjust [-] / [+] step row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDecrement()
                            },
                            shape = RoundedCornerShape(9.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                Icons.Default.Remove,
                                contentDescription = "Decrease $label",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Less",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        FilledTonalButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onIncrement()
                            },
                            shape = RoundedCornerShape(9.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = accentColor.copy(alpha = if (isDark) 0.25f else 0.16f),
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = "Increase $label",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "More",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            } else {
                // Unified Crisp Action Row: [-] + Quick-Add Chips + [+]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDecrement()
                            }
                    ) {
                        Icon(
                            Icons.Default.Remove,
                            contentDescription = "Decrease $label",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    quickAddOptions.forEach { (delta, buttonText) ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .height(36.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onQuickAdd(delta)
                                }
                                .padding(horizontal = 4.dp)
                        ) {
                            Text(
                                text = buttonText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = if (isDark) 0.25f else 0.16f))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onIncrement()
                            }
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = "Increase $label",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RouteServiceChecklistCard(
    completedCount: Int,
    totalCount: Int,
    progressFraction: Float,
    skimmers: Boolean,
    pumpBasket: Boolean,
    surfaceSkimmed: Boolean,
    wallsBrushed: Boolean,
    vacuumChecked: Boolean,
    equipmentInspected: Boolean,
    filterBackwash: Boolean,
    gateLocked: Boolean,
    onToggleAll: (Boolean) -> Unit,
    onSkimmersChange: (Boolean) -> Unit,
    onPumpBasketChange: (Boolean) -> Unit,
    onSurfaceSkimmedChange: (Boolean) -> Unit,
    onWallsBrushedChange: (Boolean) -> Unit,
    onVacuumCheckedChange: (Boolean) -> Unit,
    onEquipmentInspectedChange: (Boolean) -> Unit,
    onFilterBackwashChange: (Boolean) -> Unit,
    onGateLockedChange: (Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val isDark = LocalIsDarkTheme.current
    val checklistGridItems = listOf(
        Triple("Skimmers", skimmers, onSkimmersChange),
        Triple("Pump Basket", pumpBasket, onPumpBasketChange),
        Triple("Surface Net", surfaceSkimmed, onSurfaceSkimmedChange),
        Triple("Brush Walls", wallsBrushed, onWallsBrushedChange),
        Triple("Vacuum / Bot", vacuumChecked, onVacuumCheckedChange),
        Triple("Equip Check", equipmentInspected, onEquipmentInspectedChange),
        Triple("Filter Rinse", filterBackwash, onFilterBackwashChange)
    )

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(
            1.dp,
            if (completedCount == totalCount) Color(0xFF10B981) else Color(0xFF0284C7).copy(alpha = 0.25f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (completedCount == totalCount) Icons.Default.CheckCircle else Icons.Default.Assignment,
                            contentDescription = null,
                            tint = if (completedCount == totalCount) Color(0xFF10B981) else Color(0xFF0284C7),
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Pool Service Checklist",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "$completedCount of $totalCount Tasks Verified (${(progressFraction * 100).toInt()}%)",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (completedCount == totalCount) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (completedCount == totalCount) FontWeight.Bold else FontWeight.Normal
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                FilledTonalButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onToggleAll(completedCount != totalCount)
                    },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = if (completedCount == totalCount) Icons.Default.RestartAlt else Icons.Default.DoneAll,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (completedCount == totalCount) "Reset" else "All Done",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            LinearProgressIndicator(
                progress = { progressFraction },
                color = if (completedCount == totalCount) Color(0xFF10B981) else Color(0xFF0284C7),
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )

            Spacer(modifier = Modifier.height(10.dp))

            // 2-Column Quick-Tap Task Grid for rapid one-thumb field verification
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                checklistGridItems.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        pair.forEach { (title, isChecked, onChanged) ->
                            ChecklistGridTile(
                                title = title,
                                checked = isChecked,
                                onCheckedChange = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onChanged(it)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        when {
                            gateLocked && isDark -> Color(0xFF064E3B).copy(alpha = 0.45f)
                            gateLocked -> Color(0xFFECFDF5)
                            isDark -> Color(0xFF78350F).copy(alpha = 0.45f)
                            else -> Color(0xFFFFFBEB)
                        }
                    )
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onGateLockedChange(!gateLocked)
                    }
            ) {
                Row(
                    modifier = Modifier.padding(11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (gateLocked) Icons.Default.CheckCircle else Icons.Default.Lock,
                        contentDescription = null,
                        tint = if (gateLocked) Color(0xFF10B981) else Color(0xFFF59E0B),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Yard gate securely latched & locked",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                gateLocked && isDark -> Color(0xFF6EE7B7)
                                gateLocked -> Color(0xFF065F46)
                                isDark -> Color(0xFFFDE68A)
                                else -> Color(0xFF92400E)
                            }
                        )
                        Text(
                            text = "Safety Critical: Prevents child & pet pool access",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = when {
                                gateLocked && isDark -> Color(0xFFA7F3D0)
                                gateLocked -> Color(0xFF047857)
                                isDark -> Color(0xFFFDE68A).copy(alpha = 0.85f)
                                else -> Color(0xFFB45309)
                            }
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (gateLocked) Color(0xFF10B981) else Color(0xFFF59E0B)
                    ) {
                        Text(
                            text = if (gateLocked) "LOCKED" else "CONFIRM",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ChecklistGridTile(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val reducedMotion = LocalReducedMotion.current
    val bg by animateColorAsState(
        targetValue = when {
            checked && isDark -> Color(0xFF064E3B).copy(alpha = 0.50f)
            checked -> Color(0xFFECFDF5)
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.32f else 0.48f)
        },
        animationSpec = elevateTweenSpec(reducedMotion, durationMillis = 180),
        label = "checklistTileBg"
    )
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 10.dp, vertical = 9.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = if (checked) Icons.Default.CheckCircle else Icons.Default.CheckCircleOutline,
                contentDescription = null,
                tint = if (checked) Color(0xFF10B981) else MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (checked) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = when {
                    checked && isDark -> Color(0xFF6EE7B7)
                    checked -> Color(0xFF065F46)
                    else -> MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun SpicedChecklistItem(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .background(if (checked) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f) else Color.Transparent)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (checked) Icons.Default.CheckCircle else Icons.Default.CheckCircleOutline,
                contentDescription = null,
                tint = if (checked) Color(0xFF10B981) else MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                color = if (checked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun PhotoProofStudioCard(
    photoUri: String?,
    customerName: String,
    onTakePhoto: () -> Unit,
    onChooseGallery: () -> Unit,
    onRemovePhoto: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, Color(0xFF0284C7).copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("service_photo_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFE0F2FE)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Service Photo Proof",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Featured inline in customer email dispatch",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (!photoUri.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0F172A)),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = Uri.parse(photoUri),
                        contentDescription = "Captured pool service photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )

                    Surface(
                        color = Color(0xCC000000),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Verified Clean • $customerName",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onTakePhoto,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("retake_photo_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Retake", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = onChooseGallery,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("replace_gallery_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Gallery", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                    }

                    IconButton(
                        onClick = onRemovePhoto,
                        modifier = Modifier.testTag("remove_photo_btn")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove photo", tint = MaterialTheme.colorScheme.error)
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onTakePhoto,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("take_service_photo_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Take Photo",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    FilledTonalButton(
                        onClick = onChooseGallery,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("choose_photo_gallery_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Gallery",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TechNotesStudioCard(
    customer: Customer,
    viewModel: MainViewModel
) {
    val notes by viewModel.techNotes.collectAsState()
    val isDrafting by viewModel.isDraftingAiReport.collectAsState()
    val onNotesChange: (String) -> Unit = remember(viewModel) {
        { next -> viewModel.techNotes.value = next }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, Color(0xFF0284C7).copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Technician Notes & Observations",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "Formatted into customer email summary",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "Water crystal clear",
                    "Topped off water level",
                    "Heavy leaf debris emptied",
                    "Chemicals balanced",
                    "Gate locked behind me"
                ).forEach { phrase ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.clickable {
                            val newNote = if (notes.isBlank()) phrase else "$notes. $phrase"
                            onNotesChange(newNote)
                        }
                    ) {
                        Text(
                            text = "+ $phrase",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = notes,
                onValueChange = onNotesChange,
                placeholder = {
                    Text(
                        text = "e.g. Water looking great; emptied skimmer & pump baskets. Balanced chemistry.",
                        style = MaterialTheme.typography.bodySmall
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .testTag("technician_notes_input"),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "AI Customer Summary Assistant",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                ElevateProvenanceBadge(
                    provenance = ElevateDataProvenance.AI_SUGGESTED,
                    modifier = Modifier.testTag("notes_ai_suggested_badge")
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            FilledTonalButton(
                onClick = {
                    viewModel.draftAiServiceReportNote(customer) { generatedNote ->
                        onNotesChange(generatedNote)
                    }
                },
                enabled = !isDrafting,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("gemini_draft_note_button"),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isDrafting) "Gemini is Drafting Note..." else "Gemini: Draft Customer Summary Note",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun OfflineDraftTelemetryBanner(
    savedAtMillis: Long,
    wasRestored: Boolean,
    onDiscardDraft: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val timeText = remember(savedAtMillis) {
        SimpleDateFormat("h:mm:ss a", Locale.US).format(Date(savedAtMillis))
    }
    val containerColor = if (wasRestored) {
        if (isDark) Color(0xFF064E3B).copy(alpha = 0.48f) else Color(0xFFECFDF5)
    } else {
        if (isDark) Color(0xFF0C3B66).copy(alpha = 0.45f) else Color(0xFFF0F9FF)
    }
    val borderColor = if (wasRestored) {
        Color(0xFF10B981).copy(alpha = 0.55f)
    } else {
        Color(0xFF0284C7).copy(alpha = 0.35f)
    }
    val accentColor = if (wasRestored) {
        if (isDark) Color(0xFF6EE7B7) else Color(0xFF047857)
    } else {
        if (isDark) Color(0xFF7DD3FC) else Color(0xFF0369A1)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("service_draft_telemetry_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (wasRestored) Icons.Default.Refresh else Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (wasRestored) "Resumed interrupted field draft" else "Offline draft auto-saved",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Protected locally • Last checkpoint $timeText",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            TextButton(
                onClick = onDiscardDraft,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("discard_service_draft_btn")
            ) {
                Text(
                    text = "Reset",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
fun FinishServiceCtaCard(
    customer: Customer,
    completedTasks: Int,
    totalTasks: Int,
    isSaving: Boolean = false,
    onPreviewReport: () -> Unit,
    onSaveAndSend: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
            onClick = onPreviewReport,
            enabled = !isSaving,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("preview_service_report_button")
        ) {
            Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Preview Customer Service Report",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }

        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("save_and_send_report_button")
        ) {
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
                    .clickable(enabled = !isSaving) { onSaveAndSend() }
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.5.dp,
                                    color = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Icon(Icons.Default.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = if (isSaving) "Saving Service Report..." else "Complete & Email Report",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "To: ${customer.email.ifBlank { "Customer on file" }} • $completedTasks/$totalTasks verified",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = Color(0xFFE0F2FE),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Send, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isSaving) "SAVING" else "FINISH",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0284C7),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ServiceReportPreviewDialog(
    customer: Customer,
    fc: Double,
    ph: Double,
    alk: Int,
    calciumHardness: Int,
    cyanuricAcid: Int,
    salt: Int,
    lsiValue: Double,
    clarity: String,
    filterPsi: Int,
    flowRateGpm: Double = 0.0,
    bodyOfWaterId: String = "",
    bodyOfWaterName: String = "",
    liquidChlorineOz: Double,
    muriaticAcidOz: Double,
    tabs: Int,
    shockLbs: Double,
    bicarbLbs: Double,
    saltLbs: Double,
    completedTasks: Int,
    totalTasks: Int,
    gateLocked: Boolean,
    hasPhoto: Boolean,
    notes: String,
    companyParams: CompanyChemicalParameters,
    onDismiss: () -> Unit,
    onSendNow: () -> Unit,
    photoUri: String = "",
    senderEmail: String = com.example.data.model.EmailConfig.DEFAULT_SENDER_EMAIL,
    senderName: String = com.example.data.model.EmailConfig.DEFAULT_SENDER_NAME,
    companyPhone: String = "(813) 701-4485",
    branding: com.example.data.model.CompanyBranding = com.example.data.model.CompanyBranding(),
    technicianName: String = "Robert Offenbacker",
    directEmailReady: Boolean = false,
    isSendingEmail: Boolean = false
) {
    val context = LocalContext.current
    var showRenderedEmail by remember { mutableStateOf(true) }

    val previewHtml = remember(
        customer.id, fc, ph, alk, calciumHardness, cyanuricAcid, salt,
        clarity, filterPsi, flowRateGpm, bodyOfWaterId, bodyOfWaterName,
        liquidChlorineOz, muriaticAcidOz, tabs,
        shockLbs, bicarbLbs, saltLbs, gateLocked, photoUri, notes, companyParams,
        senderEmail, senderName, companyPhone, branding, technicianName
    ) {
        val sampleReport = ServiceReport(
            id = "preview",
            customerId = customer.id,
            customerName = customer.name,
            address = customer.address,
            technicianName = technicianName.ifBlank { "Robert Offenbacker" },
            freeChlorine = fc,
            totalChlorine = fc,
            pH = ph,
            totalAlkalinity = alk,
            calciumHardness = calciumHardness,
            cyanuricAcid = cyanuricAcid,
            saltPpm = salt,
            waterClarity = clarity,
            liquidChlorineOz = liquidChlorineOz,
            muriaticAcidOz = muriaticAcidOz,
            trichlorTabsCount = tabs,
            shockLbs = shockLbs,
            bakingSodaLbs = bicarbLbs,
            saltLbs = saltLbs,
            filterPressurePsi = filterPsi,
            flowRateGpm = flowRateGpm,
            bodyOfWaterId = bodyOfWaterId,
            bodyOfWaterName = bodyOfWaterName,
            gateLockedOnDeparture = gateLocked,
            technicianNotes = notes,
            photoUri = photoUri
        )
        ReportShareHelper.formatHtmlReport(
            report = sampleReport,
            context = context,
            companyName = senderName,
            parameters = companyParams,
            senderEmail = senderEmail,
            companyPhone = companyPhone,
            branding = branding
        )
    }

    val chemsSummary = buildList {
        if (liquidChlorineOz > 0) add("Liquid Chlorine: ${companyParams.formatLiquidChlorine(liquidChlorineOz)}")
        if (muriaticAcidOz > 0) add("Muriatic Acid: ${companyParams.formatMuriaticAcid(muriaticAcidOz)}")
        if (tabs > 0) add("Trichlor 3\" Tabs: $tabs")
        if (shockLbs > 0) add("Cal-Hypo Shock: ${companyParams.formatShock(shockLbs)}")
        if (bicarbLbs > 0) add("Sodium Bicarb: ${companyParams.formatBakingSoda(bicarbLbs)}")
        if (saltLbs > 0) add("Pool Salt: ${companyParams.formatSalt(saltLbs)}")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Visibility, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Report Dispatch Preview", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = "From: $senderEmail → To: ${customer.email.ifBlank { "No customer email" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (directEmailReady) Color(0xFFE8F5E9) else Color(0xFFFFF3E0)
                ) {
                    Text(
                        text = if (directEmailReady) "Direct Full-Graphics HTML Send Active" else "Add App Password in Settings for Direct HTML Send",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (directEmailReady) Color(0xFF2E7D32) else Color(0xFFE65100),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = showRenderedEmail,
                        onClick = { showRenderedEmail = true },
                        label = { Text("CSS Email Preview", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                    FilterChip(
                        selected = !showRenderedEmail,
                        onClick = { showRenderedEmail = false },
                        label = { Text("Quick Summary", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                }
            }
        },
        text = {
            if (showRenderedEmail) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 200.dp, max = 400.dp)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = false
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                settings.loadWithOverviewMode = true
                                settings.useWideViewPort = true
                            }
                        },
                        update = { webView ->
                            if (webView.tag != previewHtml) {
                                webView.tag = previewHtml
                                webView.loadDataWithBaseURL(null, previewHtml, "text/html", "UTF-8", null)
                            }
                        },
                        onRelease = { webView ->
                            webView.stopLoading()
                            webView.destroy()
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = com.example.ui.theme.resolveCardHeroGradientColors(
                                com.example.ui.theme.LocalAppThemeMode.current,
                                com.example.ui.theme.LocalIsDarkTheme.current
                            ).first(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(customer.name, fontWeight = FontWeight.ExtraBold, color = Color.White, style = MaterialTheme.typography.titleSmall)
                                Text(customer.address, color = Color(0xFFBAE6FD), style = MaterialTheme.typography.bodySmall)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "LSI: ${String.format(Locale.US, "%+.2f", lsiValue)} • FC: $fc ppm • pH: $ph",
                                    color = Color(0xFF6EE7B7),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    item {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Water Readings", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text("Free Chlorine: $fc ppm  |  pH: $ph  |  TA: $alk ppm", style = MaterialTheme.typography.bodySmall)
                                Text("Calcium: $calciumHardness ppm  |  CYA: $cyanuricAcid ppm${if (salt > 0) "  |  Salt: $salt ppm" else ""}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    item {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Chemicals Applied", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                if (chemsSummary.isEmpty()) {
                                    Text("Routine maintenance only — no chemical additions.", style = MaterialTheme.typography.bodySmall)
                                } else {
                                    chemsSummary.forEach { Text(it, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium) }
                                }
                            }
                        }
                    }

                    item {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Checklist & Notes", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text("Tasks Completed: $completedTasks / $totalTasks • Gate Locked: ${if (gateLocked) "Yes" else "Pending"}", style = MaterialTheme.typography.bodySmall)
                                Text("Service Photo Proof: ${if (hasPhoto) "Attached inline" else "Sparkling Pool Graphic PNG"}", style = MaterialTheme.typography.bodySmall)
                                if (notes.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("\"$notes\"", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                }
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
                        com.example.util.BrandedPrintHelper.printBrandedHtml(
                            context = context,
                            jobName = "${senderName.ifBlank { "Pool Service" }} - Service Report - ${customer.name}",
                            htmlDocument = previewHtml
                        )
                    },
                    modifier = Modifier.testTag("print_pdf_report_button")
                ) {
                    Icon(Icons.Default.Print, contentDescription = "Print or Save Branded PDF", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Print / PDF", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onSendNow,
                    enabled = !isSendingEmail,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                    modifier = Modifier.testTag("preview_save_and_email_button")
                ) {
                    Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isSendingEmail) "Sending..." else "Save & Email", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Back to Edit") }
        }
    )
}

@Composable
fun DirectEmailSetupPromptDialog(
    senderEmail: String,
    hasAdminAccess: Boolean,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onUseShareChooser: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Send With Full Graphics?", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Android's built-in email chooser strips HTML cards, gradients, and images when opening Gmail/Mail apps.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = if (hasAdminAccess) {
                        "Connect your App Password for $senderEmail in Settings so every report is sent automatically with the full visual preview graphics."
                    } else {
                        "Direct graphic SMTP isn't configured on this device yet. You can still send via your device's email app below."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            if (hasAdminAccess) {
                Button(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("prompt_open_email_settings_button")
                ) {
                    Text("Connect Email in Settings", fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = onUseShareChooser,
                    modifier = Modifier.testTag("prompt_share_fallback_button")
                ) {
                    Text("Use Device Email App")
                }
            }
        },
        dismissButton = {
            if (hasAdminAccess) {
                TextButton(
                    onClick = onUseShareChooser,
                    modifier = Modifier.testTag("prompt_share_fallback_button")
                ) {
                    Text("Use Device App Anyway")
                }
            } else {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
fun NoPoolSelectedHub(
    allCustomers: List<Customer>,
    visibleWorkOrders: List<WorkOrder> = emptyList(),
    onSelectCustomer: (Customer) -> Unit,
    onOpenRepairReport: (WorkOrder) -> Unit = {},
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                com.example.ui.theme.resolveCardHeroGradientColors(
                                    com.example.ui.theme.LocalAppThemeMode.current,
                                    com.example.ui.theme.LocalIsDarkTheme.current
                                )
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Icon(
                            imageVector = Icons.Default.Pool,
                            contentDescription = null,
                            modifier = Modifier.size(52.dp),
                            tint = Color(0xFF38BDF8)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Service Pool Launchpad",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Select an account to start digital chemistry testing and route logging:",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFE0F2FE),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        val activeBannerOrders = visibleWorkOrders.filter {
            val st = it.status.trim().uppercase()
            st != "ARCHIVED" && st != "CANCELLED"
        }
        if (activeBannerOrders.any {
                val st = it.status.trim().uppercase()
                st != "COMPLETED" && st != "BILLED"
            }
        ) {
            item {
                AssignedRepairsQuickBanner(
                    workOrders = activeBannerOrders,
                    onOpenRepairReport = onOpenRepairReport
                )
            }
        }

        item {
            Text(
                text = if (allCustomers.isEmpty()) "No Assigned Accounts" else "Your Assigned Accounts (${allCustomers.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            if (allCustomers.isEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "No pool accounts are currently assigned to you. Contact an Admin to assign pools to your route.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items(allCustomers) { cust ->
            ElevatedCard(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("service_hub_customer_${cust.id}")
                    .clickable { onSelectCustomer(cust) }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(cust.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(cust.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                Text("${cust.poolGallons / 1000}k gal", fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                            if (cust.gateCode.isNotBlank()) {
                                Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFFEF3C7)) {
                                    Text("Gate: ${cust.gateCode}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB45309), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Button(
                        onClick = { onSelectCustomer(cust) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        modifier = Modifier.height(38.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Service", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChemicalUnitSettingsDialog(
    currentParams: CompanyChemicalParameters,
    onDismiss: () -> Unit,
    onSave: (CompanyChemicalParameters) -> Unit,
    onSelectPreset: (String) -> Unit
) {
    var chlorineUnit by remember(currentParams.lastUpdatedTimestamp) { mutableStateOf(currentParams.liquidChlorineUnit) }
    var acidUnit by remember(currentParams.lastUpdatedTimestamp) { mutableStateOf(currentParams.muriaticAcidUnit) }
    var chlorineStepGal by remember(currentParams.lastUpdatedTimestamp) { mutableStateOf(currentParams.chlorineStepGal) }
    var chlorineStepOz by remember(currentParams.lastUpdatedTimestamp) { mutableStateOf(currentParams.chlorineStepOz) }
    var acidStepGal by remember(currentParams.lastUpdatedTimestamp) { mutableStateOf(currentParams.acidStepGal) }
    var saltUnit by remember(currentParams.lastUpdatedTimestamp) { mutableStateOf(currentParams.saltUnit) }
    var shockUnit by remember(currentParams.lastUpdatedTimestamp) { mutableStateOf(currentParams.shockUnit) }
    var targetChlorine by remember(currentParams.lastUpdatedTimestamp) { mutableStateOf(currentParams.targetChlorine) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("Chemical Dosage Units", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("Fleet-Wide Variables & Increments", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Text(
                        text = "1-Tap Quick Presets:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = chlorineUnit.equals("gal", ignoreCase = true) && acidUnit.equals("gal", ignoreCase = true),
                            onClick = {
                                chlorineUnit = "gal"
                                acidUnit = "gal"
                                chlorineStepGal = 0.25
                                acidStepGal = 0.25
                                saltUnit = "bags"
                                shockUnit = "lbs"
                            },
                            label = { Text("Florida Gallons", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                        )
                        FilterChip(
                            selected = chlorineUnit.equals("oz", ignoreCase = true),
                            onClick = {
                                chlorineUnit = "oz"
                                acidUnit = "oz"
                                chlorineStepOz = 16.0
                                saltUnit = "lbs"
                                shockUnit = "lbs"
                            },
                            label = { Text("Ounces", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                        )
                    }
                }

                item { HorizontalDivider() }

                item {
                    Text(
                        text = "Liquid Chlorine 10.5% Unit:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("gal" to "Gallons (gal)", "qt" to "Quarts (qt)", "oz" to "Ounces (oz)").forEach { (u, label) ->
                            FilterChip(
                                selected = chlorineUnit.equals(u, ignoreCase = true),
                                onClick = { chlorineUnit = u },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                            )
                        }
                    }
                    if (chlorineUnit.equals("gal", ignoreCase = true)) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Chlorine Step Increment (+/-):", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0.25 to "0.25 gal", 0.5 to "0.5 gal", 1.0 to "1.0 gal").forEach { (step, label) ->
                                FilterChip(
                                    selected = chlorineStepGal == step,
                                    onClick = { chlorineStepGal = step },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                                )
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = "Muriatic Acid 31.45% Unit:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("gal" to "Gallons (gal)", "qt" to "Quarts (qt)", "oz" to "Ounces (oz)").forEach { (u, label) ->
                            FilterChip(
                                selected = acidUnit.equals(u, ignoreCase = true),
                                onClick = { acidUnit = u },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                            )
                        }
                    }
                }

                item {
                    Text(
                        text = "Solar Pool Salt Unit:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("bags" to "40-lb Bags", "lbs" to "Pounds (lbs)").forEach { (u, label) ->
                            FilterChip(
                                selected = saltUnit.equals(u, ignoreCase = true),
                                onClick = { saltUnit = u },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                            )
                        }
                    }
                }

                item {
                    HorizontalDivider()
                }

                item {
                    Text(
                        text = "Company Target Free Chlorine: ${String.format(Locale.US, "%.1f", targetChlorine)} ppm",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(2.5, 3.0, 4.0, 5.0, 6.0).forEach { targetVal ->
                            FilterChip(
                                selected = kotlin.math.abs(targetChlorine - targetVal) < 0.05,
                                onClick = { targetChlorine = targetVal },
                                label = {
                                    Text(
                                        "${String.format(Locale.US, "%.1f", targetVal)} ppm",
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Saving updates the company standard and automatically syncs to all technician devices.",
                                style = MaterialTheme.typography.bodySmall,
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
                    onSave(
                        currentParams.copy(
                            liquidChlorineUnit = chlorineUnit,
                            muriaticAcidUnit = acidUnit,
                            chlorineStepGal = chlorineStepGal,
                            chlorineStepOz = chlorineStepOz,
                            acidStepGal = acidStepGal,
                            saltUnit = saltUnit,
                            shockUnit = shockUnit,
                            targetChlorine = targetChlorine,
                            lastUpdatedTimestamp = System.currentTimeMillis()
                        )
                    )
                }
            ) {
                Text("Save & Apply to Fleet", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
