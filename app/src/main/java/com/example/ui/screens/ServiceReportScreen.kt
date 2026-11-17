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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BlurOn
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import com.example.ui.MainViewModel
import com.example.ui.NavigationDestination
import com.example.ui.components.ChemistryHistoryChartCard
import com.example.util.ChemLevelStatus
import com.example.util.ChemicalCalculator
import com.example.util.ChemicalDosagePlan
import com.example.util.ReportShareHelper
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
    val filterBackwash by viewModel.filterBackwashed.collectAsState()
    val notes by viewModel.techNotes.collectAsState()

    val liquidChlorine by viewModel.liquidChlorineOz.collectAsState()
    val muriaticAcid by viewModel.muriaticAcidOz.collectAsState()
    val tabs by viewModel.trichlorTabs.collectAsState()
    val shock by viewModel.shockLbs.collectAsState()
    val bicarb by viewModel.bakingSodaLbs.collectAsState()
    val saltLbs by viewModel.saltLbs.collectAsState()
    val companyParams by viewModel.companyParameters.collectAsState()
    val emailConfig by viewModel.emailConfig.collectAsState()
    val isSendingEmail by viewModel.isSendingEmail.collectAsState()
    val currentTech by viewModel.currentTechnician.collectAsState()

    var showUnitSettingsDialog by remember { mutableStateOf(false) }
    var showSwitchPoolDialog by remember { mutableStateOf(false) }
    var showPreviewDialog by remember { mutableStateOf(false) }
    var pendingEmailFallbackReport by remember { mutableStateOf<ServiceReport?>(null) }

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

    val scopedCustomer = customer?.takeIf { c ->
        hasAdminAccess || allCustomers.any { it.id == c.id }
    }

    if (scopedCustomer == null) {
        NoPoolSelectedHub(
            allCustomers = allCustomers,
            onSelectCustomer = { chosen ->
                viewModel.startServiceForCustomer(chosen)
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

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. EXECUTIVE COMMAND CENTER HERO + SESSION TELEMETRY STRIP
            item {
                ServiceCommandCenterHero(
                    customer = currentCustomer,
                    isBalanced = dosagePlan.isWaterBalanced,
                    lsiValue = lsiValue,
                    dosedCount = dosedChemCount,
                    completedTasks = completedCount,
                    totalTasks = checklistItems.size,
                    hasPhoto = !currentPhotoUri.isNullOrBlank(),
                    onSwitchPoolClick = { showSwitchPoolDialog = true },
                    onNavigateClick = {
                        val gmmIntentUri = Uri.parse("geo:0,0?q=${Uri.encode(currentCustomer.address)}")
                        val mapIntent = Intent(Intent.ACTION_VIEW, gmmIntentUri).apply {
                            setPackage("com.google.android.apps.maps")
                        }
                        if (mapIntent.resolveActivity(context.packageManager) != null) {
                            context.startActivity(mapIntent)
                        } else {
                            val browserIntent = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://www.google.com/maps/search/?api=1&query=${Uri.encode(currentCustomer.address)}")
                            )
                            context.startActivity(browserIntent)
                        }
                    }
                )
            }

            // 1b. PAST 4 WEEKS CHEMICAL READINGS CHART (pH, Free Chlorine, Total Alkalinity)
            item {
                ChemistryHistoryChartCard(
                    customerId = currentCustomer.id,
                    customerName = currentCustomer.name,
                    serviceReports = allReports,
                    waterReadings = allWaterReadings,
                    onOpenWaterLab = { viewModel.openWaterChemistryForCustomer(currentCustomer) }
                )
            }

            // 2. DIGITAL PHOTOMETER LAB: WATER CHEMISTRY + SPECTRUM GAUGES + LSI + SECONDARY TESTS
            item {
                ChemistryLabCard(
                    fc = fc,
                    ph = ph,
                    alk = alk,
                    calciumHardness = calciumHardness,
                    cyanuricAcid = cyanuricAcid,
                    salt = salt,
                    lsiValue = lsiValue,
                    clarity = clarity,
                    filterPsi = filterPsi,
                    filterBackwash = filterBackwash,
                    isSaltwater = isSaltwater,
                    onFcChange = { viewModel.freeChlorine.value = it },
                    onPhChange = { viewModel.phLevel.value = it },
                    onAlkChange = { viewModel.alkalinity.value = it },
                    onCalciumChange = { viewModel.calciumHardness.value = it },
                    onCyaChange = { viewModel.cyanuricAcid.value = it },
                    onSaltChange = { viewModel.saltPpm.value = it },
                    onClarityChange = { viewModel.waterClarity.value = it },
                    onFilterPsiChange = { viewModel.filterPsi.value = it },
                    onBackwashToggle = { viewModel.filterBackwashed.value = !filterBackwash }
                )
            }

            // 3. SMART DOSAGE RX & GEMINI AI CLINICAL TREATMENT PLAN
            item {
                AiWaterDoctorCard(
                    customer = currentCustomer,
                    dosagePlan = dosagePlan,
                    fc = fc,
                    ph = ph,
                    alk = alk,
                    salt = salt,
                    companyParams = companyParams,
                    viewModel = viewModel,
                    onApplyRecommendedDoses = { recChlorineOz, recAcidOz, recBicarbLbs, recSaltLbs ->
                        var appliedCount = 0
                        if (recChlorineOz > 0.0) {
                            viewModel.liquidChlorineOz.value = recChlorineOz
                            appliedCount++
                        }
                        if (recAcidOz > 0.0) {
                            viewModel.muriaticAcidOz.value = recAcidOz
                            appliedCount++
                        }
                        if (recBicarbLbs > 0.0) {
                            viewModel.bakingSodaLbs.value = recBicarbLbs
                            appliedCount++
                        }
                        if (recSaltLbs > 0.0) {
                            viewModel.saltLbs.value = recSaltLbs
                            appliedCount++
                        }
                        val msg = if (appliedCount > 0) {
                            "Applied $appliedCount recommended chemical dose(s) below."
                        } else {
                            "Water is already within target balance range."
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                )
            }

            // 4. INTERACTIVE CHEMICAL DOSING STATION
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
                    showUnitSettingsButton = hasAdminAccess,
                    onOpenUnitSettings = { showUnitSettingsDialog = true },
                    onIncrementChlorine = { viewModel.incrementLiquidChlorine() },
                    onDecrementChlorine = { viewModel.decrementLiquidChlorine() },
                    onQuickAddChlorine = { ozToAdd -> viewModel.liquidChlorineOz.value += ozToAdd },
                    onClearChlorine = { viewModel.liquidChlorineOz.value = 0.0 },
                    onIncrementAcid = { viewModel.incrementMuriaticAcid() },
                    onDecrementAcid = { viewModel.decrementMuriaticAcid() },
                    onQuickAddAcid = { ozToAdd -> viewModel.muriaticAcidOz.value += ozToAdd },
                    onClearAcid = { viewModel.muriaticAcidOz.value = 0.0 },
                    onIncrementTabs = { viewModel.incrementTrichlorTabs() },
                    onDecrementTabs = { viewModel.decrementTrichlorTabs() },
                    onQuickAddTabs = { count -> viewModel.trichlorTabs.value += count },
                    onClearTabs = { viewModel.trichlorTabs.value = 0 },
                    onIncrementShock = { viewModel.incrementShock() },
                    onDecrementShock = { viewModel.decrementShock() },
                    onQuickAddShock = { lbs -> viewModel.shockLbs.value += lbs },
                    onClearShock = { viewModel.shockLbs.value = 0.0 },
                    onIncrementBicarb = { viewModel.incrementBakingSoda() },
                    onDecrementBicarb = { viewModel.decrementBakingSoda() },
                    onQuickAddBicarb = { lbs -> viewModel.bakingSodaLbs.value += lbs },
                    onClearBicarb = { viewModel.bakingSodaLbs.value = 0.0 },
                    onIncrementSalt = { viewModel.incrementSalt() },
                    onDecrementSalt = { viewModel.decrementSalt() },
                    onQuickAddSalt = { lbs -> viewModel.saltLbs.value += lbs },
                    onClearSalt = { viewModel.saltLbs.value = 0.0 }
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
                    filterPsi = filterPsi,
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

            // 7. TECHNICIAN NOTES & GEMINI DRAFTER
            item {
                TechNotesStudioCard(
                    notes = notes,
                    customer = currentCustomer,
                    viewModel = viewModel,
                    onNotesChange = { viewModel.techNotes.value = it }
                )
            }

            // 8. PREVIEW & COMPLETE / EMAIL SERVICE REPORT
            item {
                FinishServiceCtaCard(
                    customer = currentCustomer,
                    completedTasks = completedCount,
                    totalTasks = checklistItems.size,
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
    }

    if (showSwitchPoolDialog) {
        SwitchActivePoolDialog(
            customers = allCustomers,
            currentCustomerId = currentCustomer.id,
            onDismiss = { showSwitchPoolDialog = false },
            onSelect = { selected ->
                viewModel.startServiceForCustomer(selected)
                showSwitchPoolDialog = false
            }
        )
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

    if (showPreviewDialog) {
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
            notes = notes,
            companyParams = companyParams,
            senderEmail = emailConfig.senderEmail,
            senderName = emailConfig.senderName,
            technicianName = currentTech.name,
            directEmailReady = emailConfig.isConfiguredForDirectSend,
            isSendingEmail = isSendingEmail,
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
    onSwitchPoolClick: () -> Unit,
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
                        colors = listOf(
                            Color(0xFF0B1F4D),
                            Color(0xFF0369A1),
                            Color(0xFF0084C7)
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

                    OutlinedButton(
                        onClick = onSwitchPoolClick,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.65f)),
                        shape = RoundedCornerShape(20.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Switch Pool",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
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
    clarity: String,
    filterPsi: Int,
    filterBackwash: Boolean,
    isSaltwater: Boolean,
    onFcChange: (Double) -> Unit,
    onPhChange: (Double) -> Unit,
    onAlkChange: (Int) -> Unit,
    onCalciumChange: (Int) -> Unit,
    onCyaChange: (Int) -> Unit,
    onSaltChange: (Int) -> Unit,
    onClarityChange: (String) -> Unit,
    onFilterPsiChange: (Int) -> Unit,
    onBackwashToggle: () -> Unit
) {
    var showSecondaryReadings by remember { mutableStateOf(false) }

    val lsiBalanced = lsiValue in -0.30..0.30
    val lsiLabel = when {
        lsiValue < -0.30 -> "LSI ${String.format(Locale.US, "%+.2f", lsiValue)} • Corrosive"
        lsiValue > 0.30 -> "LSI ${String.format(Locale.US, "%+.2f", lsiValue)} • Scale Risk"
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
        Column(modifier = Modifier.padding(16.dp)) {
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
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFE0F2FE)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Science,
                            contentDescription = null,
                            tint = Color(0xFF0284C7),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Water Chemistry Lab",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Digital Photometer & LSI Balance",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (lsiBalanced) Color(0xFFECFDF5) else Color(0xFFFEF3C7),
                    border = BorderStroke(1.dp, if (lsiBalanced) Color(0xFFA7F3D0) else Color(0xFFFDE68A))
                ) {
                    Text(
                        text = lsiLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.ExtraBold,
                        color = if (lsiBalanced) Color(0xFF059669) else Color(0xFFB45309),
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 1. Free Chlorine (FC)
            ChemistryMeterRow(
                label = "Free Chlorine (FC)",
                currentValue = fc,
                valueDisplay = "$fc ppm",
                status = ChemicalCalculator.getChlorineStatus(fc),
                idealText = "Ideal: 2.0 - 4.0 ppm",
                minRange = 0.0,
                maxRange = 6.0,
                idealStart = 2.0,
                idealEnd = 4.0,
                quickPresets = listOf(1.0, 2.0, 3.0, 4.0, 5.0),
                onQuickSelect = { onFcChange(it) },
                onDecrement = { onFcChange(maxOf(0.0, String.format(Locale.US, "%.1f", fc - 0.5).toDouble())) },
                onIncrement = { onFcChange(String.format(Locale.US, "%.1f", fc + 0.5).toDouble()) }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // 2. pH Level
            ChemistryMeterRow(
                label = "pH Level",
                currentValue = ph,
                valueDisplay = "$ph",
                status = ChemicalCalculator.getPhStatus(ph),
                idealText = "Ideal: 7.2 - 7.6",
                minRange = 6.8,
                maxRange = 8.2,
                idealStart = 7.2,
                idealEnd = 7.6,
                quickPresets = listOf(7.0, 7.2, 7.4, 7.6, 7.8),
                onQuickSelect = { onPhChange(it) },
                onDecrement = { onPhChange(maxOf(6.8, String.format(Locale.US, "%.1f", ph - 0.1).toDouble())) },
                onIncrement = { onPhChange(minOf(8.4, String.format(Locale.US, "%.1f", ph + 0.1).toDouble())) }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // 3. Total Alkalinity (TA)
            ChemistryMeterRow(
                label = "Total Alkalinity (TA)",
                currentValue = alk.toDouble(),
                valueDisplay = "$alk ppm",
                status = ChemicalCalculator.getAlkalinityStatus(alk),
                idealText = "Ideal: 80 - 120 ppm",
                minRange = 40.0,
                maxRange = 160.0,
                idealStart = 80.0,
                idealEnd = 120.0,
                quickPresets = listOf(60.0, 80.0, 100.0, 120.0, 140.0),
                onQuickSelect = { onAlkChange(it.toInt()) },
                onDecrement = { onAlkChange(maxOf(40, alk - 10)) },
                onIncrement = { onAlkChange(alk + 10) }
            )

            // 4. Salt Level (Saltwater pools)
            if (isSaltwater) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ChemistryMeterRow(
                    label = "Solar Pool Salt",
                    currentValue = salt.toDouble(),
                    valueDisplay = "$salt ppm",
                    status = ChemicalCalculator.getSaltStatus(salt),
                    idealText = "Ideal: 2700 - 3400 ppm",
                    minRange = 2000.0,
                    maxRange = 4000.0,
                    idealStart = 2700.0,
                    idealEnd = 3400.0,
                    quickPresets = listOf(2500.0, 2800.0, 3100.0, 3400.0, 3700.0),
                    onQuickSelect = { onSaltChange(it.toInt()) },
                    onDecrement = { onSaltChange(maxOf(1000, salt - 100)) },
                    onIncrement = { onSaltChange(salt + 100) }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Expandable Secondary Chemistry (Calcium Hardness & CYA Stabilizer)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showSecondaryReadings = !showSecondaryReadings }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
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
                Column(modifier = Modifier.padding(top = 12.dp)) {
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
                        onIncrement = { onCalciumChange(minOf(600, calciumHardness + 25)) }
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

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
                        onIncrement = { onCyaChange(minOf(120, cyanuricAcid + 10)) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Water Clarity Visual Selector (2x2 Grid prevents crowding)
            Text(
                text = "Water Clarity Visual Status",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))

            val clarityOptions = listOf(
                Triple("Crystal Clear", "Crystal Clear", Icons.Default.WaterDrop),
                Triple("Slightly Hazy", "Slightly Hazy", Icons.Default.BlurOn),
                Triple("Cloudy", "Cloudy", Icons.Default.Cloud),
                Triple("Algae Visible", "Algae Visible", Icons.Default.Warning)
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                clarityOptions.chunked(2).forEach { rowPair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowPair.forEach { (key, label, iconVec) ->
                            val isSelected = clarity.equals(key, ignoreCase = true)
                            val activeColor = when (key) {
                                "Crystal Clear" -> Color(0xFF0284C7)
                                "Slightly Hazy" -> Color(0xFFD97706)
                                "Cloudy" -> Color(0xFF475569)
                                else -> Color(0xFFDC2626)
                            }
                            Surface(
                                onClick = { onClarityChange(key) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) activeColor else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) activeColor else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = iconVec,
                                        contentDescription = null,
                                        tint = if (isSelected) Color.White else activeColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Filter PSI & Backwash Control Card
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(
                    1.dp,
                    if (filterPsi > 20) Color(0xFFFCA5A5) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Default.Speed,
                                contentDescription = null,
                                tint = if (filterPsi > 20) Color(0xFFDC2626) else Color(0xFF0284C7),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Filter Pressure: $filterPsi PSI",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                                Text(
                                    text = if (filterPsi > 20) "High PSI — Backwash Recommended" else "Clean Operating Range (8-18 PSI)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = if (filterPsi > 20) Color(0xFFDC2626) else MaterialTheme.colorScheme.onSurfaceVariant,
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
                            IconButton(
                                onClick = { onFilterPsiChange(maxOf(4, filterPsi - 1)) },
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surface)
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease PSI", modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = { onFilterPsiChange(filterPsi + 1) },
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surface)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Increase PSI", modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    FilterChip(
                        selected = filterBackwash,
                        onClick = onBackwashToggle,
                        leadingIcon = {
                            if (filterBackwash) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                            }
                        },
                        label = {
                            Text(
                                text = if (filterBackwash) "Filter Backwashed & Rinsed" else "Mark Filter Backwashed / Rinsed",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF059669),
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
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
    onIncrement: () -> Unit
) {
    val span = (maxRange - minRange).coerceAtLeast(0.01)
    val rawFraction = ((currentValue - minRange) / span).toFloat().coerceIn(0f, 1f)
    val animatedPos by animateFloatAsState(targetValue = rawFraction, label = "chemMeterPos")
    val idealStartFrac = ((idealStart - minRange) / span).toFloat().coerceIn(0f, 1f)
    val idealEndFrac = ((idealEnd - minRange) / span).toFloat().coerceIn(0f, 1f)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = when (status) {
                            ChemLevelStatus.BALANCED -> Color(0xFFDCFCE7)
                            ChemLevelStatus.LOW -> Color(0xFFFEF3C7)
                            ChemLevelStatus.HIGH -> Color(0xFFFEE2E2)
                        }
                    ) {
                        Text(
                            text = when (status) {
                                ChemLevelStatus.BALANCED -> "BALANCED"
                                ChemLevelStatus.LOW -> "LOW"
                                ChemLevelStatus.HIGH -> "HIGH"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = when (status) {
                                ChemLevelStatus.BALANCED -> Color(0xFF15803D)
                                ChemLevelStatus.LOW -> Color(0xFFB45309)
                                ChemLevelStatus.HIGH -> Color(0xFFB91C1C)
                            },
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = idealText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onDecrement,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "Decrease", modifier = Modifier.size(16.dp))
                }
                Text(
                    text = valueDisplay,
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .widthIn(min = 72.dp)
                        .padding(horizontal = 6.dp)
                )
                IconButton(
                    onClick = onIncrement,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Increase", modifier = Modifier.size(16.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Photometer Color Spectrum Bar with Ideal Zone & Position Indicator
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
        ) {
            val barHeight = 6.dp.toPx()
            val barTop = (size.height - barHeight) / 2f
            val corner = CornerRadius(barHeight / 2f, barHeight / 2f)

            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFFF59E0B),
                        Color(0xFF10B981),
                        Color(0xFF10B981),
                        Color(0xFFEF4444)
                    )
                ),
                topLeft = Offset(0f, barTop),
                size = Size(size.width, barHeight),
                cornerRadius = corner
            )

            // Ideal zone highlight frame
            val zoneLeft = size.width * idealStartFrac
            val zoneRight = size.width * idealEndFrac
            drawRoundRect(
                color = Color(0xFF047857).copy(alpha = 0.25f),
                topLeft = Offset(zoneLeft, barTop - 2.dp.toPx()),
                size = Size((zoneRight - zoneLeft).coerceAtLeast(4f), barHeight + 4.dp.toPx()),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )

            // Needle pin
            val indicatorX = (size.width * animatedPos).coerceIn(6.dp.toPx(), size.width - 6.dp.toPx())
            val centerY = size.height / 2f
            drawCircle(
                color = Color(0xFF0B2562),
                radius = 6.dp.toPx(),
                center = Offset(indicatorX, centerY)
            )
            drawCircle(
                color = Color.White,
                radius = 3.dp.toPx(),
                center = Offset(indicatorX, centerY)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Quick Preset Chips (Active value highlighted)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            quickPresets.forEach { preset ->
                val isSelectedPreset = kotlin.math.abs(currentValue - preset) < 0.05
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = if (isSelectedPreset) Color(0xFF0284C7) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onQuickSelect(preset) }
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
                        modifier = Modifier.padding(vertical = 5.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun AiWaterDoctorCard(
    customer: Customer,
    dosagePlan: ChemicalDosagePlan,
    fc: Double,
    ph: Double,
    alk: Int,
    salt: Int,
    companyParams: CompanyChemicalParameters,
    viewModel: MainViewModel,
    onApplyRecommendedDoses: (chlorineOz: Double, acidOz: Double, bicarbLbs: Double, saltLbs: Double) -> Unit
) {
    val aiDiagnosis by viewModel.aiChemistryDiagnosis.collectAsState()
    val isDiagnosing by viewModel.isDiagnosingAiChemistry.collectAsState()
    val gallons = customer.poolGallons
    val isSaltwater = customer.poolType.contains("Salt", ignoreCase = true)

    // Pre-calculate exact recommended values for 1-Tap Apply
    val chlorineGap = companyParams.targetChlorine - fc
    val recChlorineOz = if (chlorineGap > 0.3) {
        ((chlorineGap * (gallons / 10000.0) * 10.7) / 8.0).roundToInt() * 8.0
    } else 0.0

    val phExcess = ph - companyParams.targetPh
    val recAcidOz = if (phExcess > 0.15) {
        ((phExcess * 5.0 * (gallons / 10000.0) * 12.0) / 8.0).roundToInt() * 8.0
    } else 0.0

    val alkDeficit = companyParams.targetAlkalinity - alk
    val recBicarbLbs = if (alkDeficit > 15) {
        ((alkDeficit / 10.0) * 1.5 * (gallons / 10000.0)).roundToInt().toDouble().coerceAtLeast(1.0)
    } else 0.0

    val saltDeficit = companyParams.targetSalt - salt
    val recSaltLbs = if (isSaltwater && saltDeficit > 300) {
        val raw = (saltDeficit / 360.0) * 30.0 * (gallons / 10000.0)
        ((raw / 40.0).roundToInt().coerceAtLeast(1) * 40).toDouble()
    } else 0.0

    val hasRecommendedDose = recChlorineOz > 0 || recAcidOz > 0 || recBicarbLbs > 0 || recSaltLbs > 0

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (dosagePlan.isWaterBalanced) Color(0xFFF0FDF4) else Color(0xFFFFFBEB)
        ),
        border = BorderStroke(
            1.5.dp,
            if (dosagePlan.isWaterBalanced) Color(0xFF86EFAC) else Color(0xFFFDE68A)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dosage_calculator_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = if (dosagePlan.isWaterBalanced) Color(0xFF15803D) else Color(0xFFD97706),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Smart Dosage Rx (${gallons / 1000}k Gal)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (dosagePlan.isWaterBalanced) Color(0xFFDCFCE7) else Color(0xFFFEF3C7)
                ) {
                    Text(
                        text = if (dosagePlan.isWaterBalanced) "Balanced" else "Adjust Water",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.ExtraBold,
                        color = if (dosagePlan.isWaterBalanced) Color(0xFF15803D) else Color(0xFFB45309),
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = dosagePlan.summary,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1E293B)
            )

            Spacer(modifier = Modifier.height(8.dp))

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                RxAdviceLine(dosagePlan.chlorineAdvice)
                RxAdviceLine(dosagePlan.acidAdvice)
                RxAdviceLine(dosagePlan.alkalinityAdvice)
                if (isSaltwater) {
                    RxAdviceLine(dosagePlan.saltAdvice)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (hasRecommendedDose) {
                FilledTonalButton(
                    onClick = {
                        onApplyRecommendedDoses(recChlorineOz, recAcidOz, recBicarbLbs, recSaltLbs)
                    },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .testTag("apply_rx_doses_button")
                ) {
                    Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Apply Recommended Rx Doses Below",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            Button(
                onClick = { viewModel.diagnosePoolWithGemini(customer) },
                enabled = !isDiagnosing,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .testTag("gemini_ai_diagnosis_btn")
            ) {
                if (isDiagnosing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Gemini AI Analyzing Water...", fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                } else {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Gemini AI Rx Treatment Plan",
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            if (!aiDiagnosis.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Clinical Water Prescription",
                                fontWeight = FontWeight.ExtraBold,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color(0xFF0F172A)
                            )
                            IconButton(
                                onClick = { viewModel.clearAiChemistryDiagnosis() },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.Gray, modifier = Modifier.size(16.dp))
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = aiDiagnosis!!,
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                            color = Color(0xFF1E293B)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RxAdviceLine(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = Color(0xFF0284C7),
            modifier = Modifier
                .padding(top = 2.dp)
                .size(13.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF334155)
        )
    }
}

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
    showUnitSettingsButton: Boolean = true,
    onOpenUnitSettings: () -> Unit,
    onIncrementChlorine: () -> Unit,
    onDecrementChlorine: () -> Unit,
    onQuickAddChlorine: (Double) -> Unit,
    onClearChlorine: () -> Unit,
    onIncrementAcid: () -> Unit,
    onDecrementAcid: () -> Unit,
    onQuickAddAcid: (Double) -> Unit,
    onClearAcid: () -> Unit,
    onIncrementTabs: () -> Unit,
    onDecrementTabs: () -> Unit,
    onQuickAddTabs: (Int) -> Unit,
    onClearTabs: () -> Unit,
    onIncrementShock: () -> Unit,
    onDecrementShock: () -> Unit,
    onQuickAddShock: (Double) -> Unit,
    onClearShock: () -> Unit,
    onIncrementBicarb: () -> Unit,
    onDecrementBicarb: () -> Unit,
    onQuickAddBicarb: (Double) -> Unit,
    onClearBicarb: () -> Unit,
    onIncrementSalt: () -> Unit,
    onDecrementSalt: () -> Unit,
    onQuickAddSalt: (Double) -> Unit,
    onClearSalt: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, Color(0xFF0284C7).copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Chemical Dosing Station",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFFE0F2FE)
                    ) {
                        Text(
                            text = "Units: ${companyParams.liquidChlorineUnit.uppercase()} / ${companyParams.muriaticAcidUnit.uppercase()}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0369A1),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }

                if (showUnitSettingsButton) {
                    Spacer(modifier = Modifier.width(8.dp))

                    OutlinedButton(
                        onClick = onOpenUnitSettings,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(36.dp)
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

            Spacer(modifier = Modifier.height(14.dp))

            val (chlorineText, chlorineDetail) = companyParams.formatLiquidChlorineWithDetail(liquidChlorine)
            DosingChemicalItem(
                label = "Liquid Chlorine 10.5%",
                amount = chlorineText,
                subDetail = chlorineDetail,
                isDosed = liquidChlorine > 0.0,
                accentColor = Color(0xFFEAB308),
                quickAddOptions = if (companyParams.liquidChlorineUnit.equals("gal", ignoreCase = true)) {
                    listOf(32.0 to "+¼ gal", 64.0 to "+½ gal", 128.0 to "+1 gal")
                } else {
                    listOf(16.0 to "+16 oz", 32.0 to "+32 oz", 64.0 to "+64 oz")
                },
                onQuickAdd = onQuickAddChlorine,
                onClear = onClearChlorine,
                onDecrement = onDecrementChlorine,
                onIncrement = onIncrementChlorine
            )

            Spacer(modifier = Modifier.height(10.dp))

            val (acidText, acidDetail) = companyParams.formatMuriaticAcidWithDetail(muriaticAcid)
            DosingChemicalItem(
                label = "Muriatic Acid 31.45%",
                amount = acidText,
                subDetail = acidDetail,
                isDosed = muriaticAcid > 0.0,
                accentColor = Color(0xFFA855F7),
                quickAddOptions = if (companyParams.muriaticAcidUnit.equals("gal", ignoreCase = true)) {
                    listOf(32.0 to "+¼ gal", 64.0 to "+½ gal", 128.0 to "+1 gal")
                } else {
                    listOf(8.0 to "+8 oz", 16.0 to "+16 oz", 32.0 to "+32 oz")
                },
                onQuickAdd = onQuickAddAcid,
                onClear = onClearAcid,
                onDecrement = onDecrementAcid,
                onIncrement = onIncrementAcid
            )

            Spacer(modifier = Modifier.height(10.dp))

            DosingChemicalItem(
                label = "3\" Trichlor Tabs",
                amount = "$tabs tabs",
                subDetail = "Slow dissolve erosion feeder",
                isDosed = tabs > 0,
                accentColor = Color(0xFF06B6D4),
                quickAddOptions = listOf(1.0 to "+1 tab", 2.0 to "+2 tabs", 3.0 to "+3 tabs"),
                onQuickAdd = { onQuickAddTabs(it.toInt()) },
                onClear = onClearTabs,
                onDecrement = onDecrementTabs,
                onIncrement = onIncrementTabs
            )

            Spacer(modifier = Modifier.height(10.dp))

            DosingChemicalItem(
                label = "Cal-Hypo Shock",
                amount = companyParams.formatShock(shock),
                subDetail = "Fast sanitizer boost",
                isDosed = shock > 0.0,
                accentColor = Color(0xFF10B981),
                quickAddOptions = listOf(1.0 to "+1 lb", 2.0 to "+2 lbs"),
                onQuickAdd = onQuickAddShock,
                onClear = onClearShock,
                onDecrement = onDecrementShock,
                onIncrement = onIncrementShock
            )

            Spacer(modifier = Modifier.height(10.dp))

            DosingChemicalItem(
                label = "Sodium Bicarbonate",
                amount = companyParams.formatBakingSoda(bicarb),
                subDetail = "Alkalinity buffer",
                isDosed = bicarb > 0.0,
                accentColor = Color(0xFF64748B),
                quickAddOptions = listOf(2.0 to "+2 lbs", 5.0 to "+5 lbs"),
                onQuickAdd = onQuickAddBicarb,
                onClear = onClearBicarb,
                onDecrement = onDecrementBicarb,
                onIncrement = onIncrementBicarb
            )

            if (isSaltwater) {
                Spacer(modifier = Modifier.height(10.dp))
                DosingChemicalItem(
                    label = "Solar Pool Salt",
                    amount = companyParams.formatSalt(saltLbs),
                    subDetail = "Salt chlorinator cell",
                    isDosed = saltLbs > 0.0,
                    accentColor = Color(0xFF38BDF8),
                    quickAddOptions = listOf(40.0 to "+40 lb bag", 80.0 to "+80 lbs"),
                    onQuickAdd = onQuickAddSalt,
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
    onIncrement: () -> Unit
) {
    val containerColor by animateColorAsState(
        targetValue = if (isDosed) accentColor.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
        label = "dosingContainer"
    )
    val borderColor = if (isDosed) accentColor.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isDosed) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = Color(0xFF059669)
                                ) {
                                    Text(
                                        text = "DOSED",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        if (subDetail.isNotBlank()) {
                            Text(
                                text = subDetail,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onDecrement,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Decrease", modifier = Modifier.size(15.dp))
                    }
                    Text(
                        text = amount,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.widthIn(min = 66.dp),
                        textAlign = TextAlign.Center,
                        color = if (isDosed) Color(0xFF0369A1) else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    IconButton(
                        onClick = onIncrement,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Increase", modifier = Modifier.size(15.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                quickAddOptions.forEach { (delta, buttonText) ->
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp)
                            .clickable { onQuickAdd(delta) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = buttonText,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onClear,
                    enabled = isDosed,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = "Reset dosage to zero",
                        tint = if (isDosed) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.size(16.dp)
                    )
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
    filterPsi: Int,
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
        Column(modifier = Modifier.padding(16.dp)) {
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
                            modifier = Modifier.size(20.dp)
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
                    onClick = { onToggleAll(completedCount != totalCount) },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(36.dp)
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

            Spacer(modifier = Modifier.height(10.dp))

            LinearProgressIndicator(
                progress = { progressFraction },
                color = if (completedCount == totalCount) Color(0xFF10B981) else Color(0xFF0284C7),
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )

            Spacer(modifier = Modifier.height(12.dp))

            SpicedChecklistItem("Skimmer basket(s) emptied & cleaned", skimmers, onSkimmersChange)
            SpicedChecklistItem("Pump strainer basket cleared of leaves", pumpBasket, onPumpBasketChange)
            SpicedChecklistItem("Surface debris netted & skimmed", surfaceSkimmed, onSurfaceSkimmedChange)
            SpicedChecklistItem("Walls, steps, benches & tile line brushed", wallsBrushed, onWallsBrushedChange)
            SpicedChecklistItem("Bottom vacuumed / robotic cleaner checked", vacuumChecked, onVacuumCheckedChange)
            SpicedChecklistItem("Equipment inspected (Leaks, PSI: $filterPsi)", equipmentInspected, onEquipmentInspectedChange)
            SpicedChecklistItem("Filter backwashed / grids rinsed", filterBackwash, onFilterBackwashChange)

            Spacer(modifier = Modifier.height(6.dp))

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (gateLocked) Color(0xFFECFDF5) else Color(0xFFFFFBEB),
                border = BorderStroke(1.dp, if (gateLocked) Color(0xFF34D399) else Color(0xFFFBBF24)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onGateLockedChange(!gateLocked) }
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (gateLocked) Icons.Default.CheckCircle else Icons.Default.Lock,
                        contentDescription = null,
                        tint = if (gateLocked) Color(0xFF059669) else Color(0xFFD97706),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Yard gate securely latched & locked",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (gateLocked) Color(0xFF065F46) else Color(0xFF92400E)
                        )
                        Text(
                            text = "Safety Critical: Prevents child & pet pool access",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = if (gateLocked) Color(0xFF047857) else Color(0xFFB45309)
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
fun SpicedChecklistItem(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (checked) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f) else Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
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
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .testTag("retake_photo_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Retake", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = onChooseGallery,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .testTag("replace_gallery_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Gallery", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                    }

                    IconButton(
                        onClick = onRemovePhoto,
                        modifier = Modifier
                            .size(42.dp)
                            .testTag("remove_photo_btn")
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
    notes: String,
    customer: Customer,
    viewModel: MainViewModel,
    onNotesChange: (String) -> Unit
) {
    val isDrafting by viewModel.isDraftingAiReport.collectAsState()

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
                    .height(42.dp)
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
fun FinishServiceCtaCard(
    customer: Customer,
    completedTasks: Int,
    totalTasks: Int,
    onPreviewReport: () -> Unit,
    onSaveAndSend: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
            onClick = onPreviewReport,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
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
                            listOf(Color(0xFF0B1F4D), Color(0xFF0284C7), Color(0xFF0EA5E9))
                        )
                    )
                    .clickable { onSaveAndSend() }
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
                            Icon(Icons.Default.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Complete & Email Report",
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
                                text = "FINISH",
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
    technicianName: String = "Robert Offenbacker",
    directEmailReady: Boolean = false,
    isSendingEmail: Boolean = false
) {
    val context = LocalContext.current
    var showRenderedEmail by remember { mutableStateOf(true) }

    val previewHtml = remember(
        customer.id, fc, ph, alk, calciumHardness, cyanuricAcid, salt,
        clarity, filterPsi, liquidChlorineOz, muriaticAcidOz, tabs,
        shockLbs, bicarbLbs, saltLbs, gateLocked, photoUri, notes, companyParams,
        senderEmail, senderName, technicianName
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
            gateLockedOnDeparture = gateLocked,
            technicianNotes = notes,
            photoUri = photoUri
        )
        ReportShareHelper.formatHtmlReport(
            report = sampleReport,
            context = context,
            companyName = senderName,
            parameters = companyParams,
            senderEmail = senderEmail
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
                        .height(400.dp)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = false
                                settings.loadWithOverviewMode = true
                                settings.useWideViewPort = true
                            }
                        },
                        update = { webView ->
                            webView.loadDataWithBaseURL(null, previewHtml, "text/html", "UTF-8", null)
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
                            color = Color(0xFF0B1F4D),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(customer.name, fontWeight = FontWeight.ExtraBold, color = Color.White, style = MaterialTheme.typography.titleSmall)
                                Text(customer.address, color = Color(0xFFBAE6FD), style = MaterialTheme.typography.bodySmall)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Clarity: $clarity • PSI: $filterPsi • LSI: ${String.format(Locale.US, "%+.2f", lsiValue)}",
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
    onSelectCustomer: (Customer) -> Unit,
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
                                listOf(Color(0xFF0B1F4D), Color(0xFF0284C7))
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

@Composable
fun SwitchActivePoolDialog(
    customers: List<Customer>,
    currentCustomerId: String,
    onDismiss: () -> Unit,
    onSelect: (Customer) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Switch Active Pool Account", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(customers) { c ->
                    val isCurrent = c.id == currentCustomerId
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = if (isCurrent) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(c) }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(c.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                Text(c.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (isCurrent) {
                                Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.primary) {
                                    Text("Active", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChemicalUnitSettingsDialog(
    currentParams: CompanyChemicalParameters,
    onDismiss: () -> Unit,
    onSave: (CompanyChemicalParameters) -> Unit,
    onSelectPreset: (String) -> Unit
) {
    var chlorineUnit by remember { mutableStateOf(currentParams.liquidChlorineUnit) }
    var acidUnit by remember { mutableStateOf(currentParams.muriaticAcidUnit) }
    var chlorineStepGal by remember { mutableStateOf(currentParams.chlorineStepGal) }
    var chlorineStepOz by remember { mutableStateOf(currentParams.chlorineStepOz) }
    var acidStepGal by remember { mutableStateOf(currentParams.acidStepGal) }
    var saltUnit by remember { mutableStateOf(currentParams.saltUnit) }
    var shockUnit by remember { mutableStateOf(currentParams.shockUnit) }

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
